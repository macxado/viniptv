// Copyright (C) 2026 VesperTV contributors
// SPDX-License-Identifier: GPL-3.0-only
//
// Adaptado para VINIPTV desde WireGuardEngine.kt y StreamTunnel.java de VesperTV
// (https://github.com/NoXqc/VesperTV, 1700a86): los dos en uno, en Kotlin, con
// el motor arrancado por la primera conexión y cerrado cuando no se usa.
package es.macxado.viniptv.data

import kotlinx.serialization.json.JsonObject
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import kotlin.concurrent.thread

/**
 * Un túnel WireGuard en marcha. El motor es un programa aparte (`tunel/main.go`) que lo lleva en espacio de usuario: no pide permiso de VPN.
 * Por cada servidor abre un puerto en 127.0.0.1, y [client] conecta ahí en lugar de al servidor.
 */
class Tunnel(private val exe: File?, private val text: String, http: OkHttpClient) {
    private class Run(val p: Process, val port: Int, val key: String, val proxy: Int) { val ports = ConcurrentHashMap<String, Int>(); @Volatile var good = 0L }
    @Volatile private var run: Run? = null; @Volatile private var used = now(); private var bad = 0L; private var why = ""; private var opening: FutureTask<Run>? = null
    private val local = http.newBuilder().proxy(Proxy.NO_PROXY).connectTimeout(3, TimeUnit.SECONDS).readTimeout(17, TimeUnit.SECONDS).build()
    val running get() = run?.p?.isAlive == true

    fun client(http: OkHttpClient): OkHttpClient = http.newBuilder().proxy(Proxy.NO_PROXY).dns(TAG).socketFactory(Sockets()).connectionPool(ConnectionPool(5, 1, TimeUnit.MINUTES)).build()

    /** El motor, abierto y con respuesta del servidor. Lo abre un hilo propio: quien cancela deja de esperar, pero no lo corta para los demás. */
    private fun up(): Run { used = now(); run?.let { if (it.p.isAlive && now() - it.good < 15_000) return it }
        val f = synchronized(this) { opening?.takeIf { !it.isDone } ?: FutureTask { look() }.also { opening = it; thread(isDaemon = true, name = "tunel") { it.run() } } }
        return try { f.get() } catch (e: InterruptedException) { throw InterruptedIOException() } catch (e: ExecutionException) { throw (e.cause as? WireDown)?.let { WireDown(it.message!!) } ?: WireDown(SILENT).also { it.initCause(e.cause) } } }
    private fun look(): Run {
        run?.let { r -> if (r.p.isAlive && runCatching { fresh(r) }.getOrDefault(false)) { r.good = now(); return r } }; close()       // se abre de nuevo: el servidor puede haber cambiado de dirección
        if (why.isNotEmpty() && now() - bad < 5_000) throw WireDown(why)
        return try { open().also { why = "" } } catch (e: WireDown) { close(); bad = now(); why = e.message!!; Log.add("WireGuard: $why"); throw e } }
    private fun open(): Run {
        val conf = try { WgFile.read(text) } catch (e: IllegalArgumentException) { throw WireDown(e.message!!) }
        val say = conf.json { h -> try { address(h) } catch (e: IOException) { throw WireDown("No se encuentra el servidor de WireGuard. Comprueba la conexión") } }
        val p = try { ProcessBuilder((exe ?: throw IOException("sin motor")).path).apply { environment()["GODEBUG"] = "madvdontneed=1" }.start() } catch (e: IOException) { Log.add("Motor de WireGuard", e); throw WireDown("No se pudo abrir WireGuard en este dispositivo") }
        thread(isDaemon = true, name = "tunel-avisos") { runCatching { p.errorStream.bufferedReader().forEachLine { Log.add("WireGuard: " + it.take(200)) } } }       // sin claves ni nombres de servidores
        val first = FutureTask { p.inputStream.bufferedReader().readLine() }; thread(isDaemon = true, name = "tunel-inicio") { first.run() }
        val l = try { p.outputStream.run { write((say + "\n").toByteArray()); flush() }; first.get(10, TimeUnit.SECONDS).orEmpty() } catch (e: Exception) { "" }.split(' ')
        val r = l.getOrNull(1)?.toIntOrNull()?.takeIf { l[0] == "READY" && l.size > 2 }?.let { Run(p, it, l[2], l.getOrNull(4)?.toIntOrNull() ?: 0) } ?: run { p.end(); throw WireDown("WireGuard no admite este archivo") }
        run = r; val end = now() + 8_000
        while (true) { if (runCatching { fresh(r) }.getOrDefault(false)) { r.good = now(); return r }; if (now() > end || !r.p.isAlive) throw WireDown(SILENT); Thread.sleep(80) }
    }
    /** El servidor ha contestado hace poco: con el túnel vivo lo hace cada dos minutos. */
    private fun fresh(r: Run) = System.currentTimeMillis() / 1000 - (num(ask(r, "/status"), "handshake")) < 190
    private fun ask(r: Run, path: String, vararg q: Pair<String, String>): JsonObject { val u = okhttp3.HttpUrl.Builder().scheme("http").host("127.0.0.1").port(r.port).encodedPath(path).apply { q.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        return local.newCall(Request.Builder().url(u).header("X-Tunel", r.key).header("Connection", "close").build()).execute().use { if (!it.isSuccessful) throw IOException("El motor respondió ${it.code}"); json.parseToJsonElement(it.body.string()).obj() ?: throw IOException("respuesta vacía") } }
    private fun num(o: JsonObject, k: String) = o.str(k).toLongOrNull() ?: 0L

    /** El puerto de aquí que lleva a ese servidor. */
    private fun port(host: String, port: Int): Int { val r = up(); val k = "$host|$port"; r.ports[k]?.let { return it }
        try { val o = named(r, "/forward", host, port); return num(o, "port").toInt().also { if (it !in 1..65535) throw IOException(o.str("error")); r.ports[k] = it } }
        catch (e: WireDown) { throw e } catch (e: InterruptedIOException) { throw e } catch (e: IOException) { Log.add("Puerto del túnel", e); throw WireDown(SILENT) } }
    /** Un túnel sin DNS no sabe buscar nombres: se buscan aquí y la conexión va por él. */
    private fun named(r: Run, path: String, host: String, port: Int): JsonObject { val go = { h: String -> ask(r, path, "host" to h, "port" to "$port") }; val o = go(host); return if (o.str("error") == "no_dns") go(try { address(host) } catch (e: IOException) { throw WireDown("No se encuentra el servidor de la lista") }) else o }
    fun check(host: String, port: Int): Long { val r = up(); val o = try { named(r, "/check", host, port) } catch (e: WireDown) { throw e } catch (e: InterruptedIOException) { throw e } catch (e: IOException) { throw WireDown(SILENT) }
        if (o.str("ok") != "true") throw WireDown("WireGuard funciona, pero no llega al servidor de la lista"); return num(o, "ms") }

    /** El proxy del motor, para quien abre sus propias conexiones. */
    fun proxy(): Int = up().proxy
    fun touch() { used = now() }
    fun told(): String { val r = run ?: return "sin conectar" + if (why.isEmpty()) "" else " ($why)"; val o = ask(r, "/status"); val h = num(o, "handshake"); if (h == 0L) return "sin conectar: su servidor no ha contestado"
        return "conectado, su servidor contestó hace ${Trail.ago(System.currentTimeMillis() - h * 1000)}, ${num(o, "rx") / 1024} KB recibidos y ${num(o, "tx") / 1024} KB enviados" }
    /** Lleva dos minutos sin que nadie lo use. */
    fun idle(): Boolean { val r = run ?: return false; return now() - used > 120_000 && runCatching { num(ask(r, "/status"), "active") == 0L }.getOrDefault(true) }
    fun close() { val r = run ?: return; run = null; r.p.end() }
    /** Se cierra solo al cerrarle la entrada; si no, se corta. */
    private fun Process.end() { runCatching { outputStream.close() }; if (!runCatching { waitFor(2, TimeUnit.SECONDS) }.getOrDefault(false)) destroy() }

    private inner class Sockets : SocketFactory() {
        override fun createSocket(): Socket = Through()
        override fun createSocket(h: String, p: Int): Socket = Through().apply { connect(InetSocketAddress.createUnresolved(h, p)) }
        override fun createSocket(h: String, p: Int, l: InetAddress?, lp: Int) = createSocket(h, p)
        override fun createSocket(a: InetAddress, p: Int): Socket = Through().apply { connect(InetSocketAddress(a, p)) }
        override fun createSocket(a: InetAddress, p: Int, l: InetAddress?, lp: Int) = createSocket(a, p)
    }
    private inner class Through : Socket() {
        override fun connect(to: SocketAddress) = connect(to, 0)
        override fun connect(to: SocketAddress, timeout: Int) { val t = to as InetSocketAddress; val h = if (t.isUnresolved) t.hostString else host(t.address)
            // Lo que está en este mismo aparato no tiene que ir a ninguna parte.
            super.connect(InetSocketAddress(HOME, if (h == "localhost" || LOOP.matches(h) || h == "::1" || h == "0:0:0:0:0:0:0:1") t.port else port(h, t.port)), timeout) }
    }
    internal companion object {
        private const val SILENT = "El servidor de WireGuard no responde"
        private val LOOP = Regex("""127(\.\d{1,3}){3}""")
        private val HOME = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        private fun now() = System.nanoTime() / 1_000_000
        /** Los nombres no se buscan aquí: viajan en una dirección de mentira y los busca el túnel. */
        val TAG = object : Dns { override fun lookup(hostname: String) = listOf(InetAddress.getByAddress(hostname, byteArrayOf(127, 0, 0, 1))) }
        /** «nombre/127.0.0.1» o «/10.0.0.1»: así no se busca nada. */
        fun host(a: InetAddress) = a.toString().substringBefore('/').ifEmpty { a.hostAddress.orEmpty() }
        private fun address(h: String) = InetAddress.getAllByName(h).let { l -> l.firstOrNull { it is Inet4Address } ?: l[0] }.hostAddress!!
    }
}
