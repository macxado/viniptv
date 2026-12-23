package es.macxado.viniptv.data

import es.macxado.viniptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedTrustManager

/* La parte de Chromecast que toca la red del sistema. La de iPhone está en ios/. */

/** Búsqueda en la red local. La respuesta llega directa a este puerto, así que no hace falta escuchar en multidifusión. */
object CastFinder {
    private val ASK = byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) + "_googlecast._tcp.local".split('.').fold(ByteArray(0)) { a, x -> a + x.length.toByte() + x.toByteArray() } + byteArrayOf(0, 0, 12, 0x80.toByte(), 1)
    /** Avisa de cada dispositivo nuevo durante [ms]. */
    suspend fun find(ms: Long, each: (CastDevice) -> Unit) = withContext(Dispatchers.IO) {
        BuildConfig.RECEPTOR.takeIf { it.isNotEmpty() }?.let { each(CastDevice(it, "Receptor de pruebas", "", it.substringBefore(':'), it.substringAfter(':').toInt())) }
        val nets = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { n -> runCatching { n.isUp && !n.isLoopback && n.supportsMulticast() }.getOrDefault(false) && n.inetAddresses.toList().any { it is Inet4Address } } }.getOrDefault(emptyList())
        val socks = nets.mapNotNull { n -> runCatching { MulticastSocket(InetSocketAddress(n.inetAddresses.toList().first { it is Inet4Address }, 0)).apply { networkInterface = n; timeToLive = 4; soTimeout = 150 } }.getOrNull() }
        if (socks.isEmpty()) return@withContext; val to = InetSocketAddress(InetAddress.getByAddress(byteArrayOf(224.toByte(), 0, 0, 251.toByte())), 5353); val seen = HashSet<String>(); val end = System.currentTimeMillis() + ms; var next = 0L; val b = ByteArray(9000)
        try { while (isActive && System.currentTimeMillis() < end) {
            if (System.currentTimeMillis() >= next) { next = System.currentTimeMillis() + 1000; socks.forEach { runCatching { it.send(DatagramPacket(ASK, ASK.size, to)) } } }
            for (s in socks) { val p = DatagramPacket(b, b.size); try { s.receive(p) } catch (e: SocketTimeoutException) { continue } catch (e: IOException) { delay(50); continue }
                runCatching { read(b, p.length, p.address.hostAddress.orEmpty()) }.getOrDefault(emptyList()).forEach { d -> if (seen.add(d.id)) each(d) } }
        } } finally { socks.forEach { it.close() } }
    }
    /** Respuesta DNS. [from] vale de dirección si no la trae. Los altavoces no salen: no tienen pantalla. */
    fun read(b: ByteArray, n: Int, from: String): List<CastDevice> {
        var o = 12; fun u8() = b[o++].toInt() and 255
        fun u16() = (u8() shl 8) or u8()
        fun name(): String { val s = StringBuilder(); var back = -1; var hops = 0; while (true) { val l = u8(); if (l == 0) break; if (l and 0xC0 == 0xC0) { val t = (l and 63 shl 8) or u8(); if (back < 0) back = o; o = t; if (++hops > 20) throw IOException("bucle"); continue }; s.append(String(b, o, l, Charsets.UTF_8)).append('.'); o += l }; if (back >= 0) o = back; return s.toString().lowercase() }
        val h = o; o = 4; val qs = u16(); val rs = u16() + u16() + u16(); o = h; repeat(qs) { name(); o += 4 }
        val srv = HashMap<String, Pair<String, Int>>(); val txt = HashMap<String, Map<String, String>>(); val ip = HashMap<String, String>()
        repeat(rs) { if (o + 10 > n) return@repeat; val k = name(); val t = u16(); o += 6; val l = u16(); val end = o + l
            when (t) { 33 -> { o += 4; val p = u16(); srv[k] = name() to p }
                16 -> { val m = HashMap<String, String>(); while (o < end) { val z = u8(); val s = String(b, o, z, Charsets.UTF_8); o += z; m[s.substringBefore('=').lowercase()] = s.substringAfter('=', "") }; txt[k] = m }
                1 -> if (l == 4) ip[k] = (0..3).joinToString(".") { "${b[o + it].toInt() and 255}" } }
            o = end }
        return srv.filterKeys { "_googlecast." in it }.mapNotNull { (k, s) -> val t = txt[k].orEmpty(); val ca = t["ca"]?.toIntOrNull(); if (ca != null && ca and 1 == 0) return@mapNotNull null
            CastDevice(t["id"]?.ifEmpty { null } ?: k, t["fn"]?.ifEmpty { null } ?: t["md"] ?: "Chromecast", t["md"].orEmpty(), ip[s.first] ?: from, s.second) }
    }
}

// El certificado de cada Chromecast lo firma él mismo: no hay autoridad con la que compararlo. Solo se usa para esta conexión.
private val TLS by lazy { SSLContext.getInstance("TLS").apply { init(null, arrayOf(object : X509ExtendedTrustManager() {
    override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}; override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
    override fun checkClientTrusted(c: Array<X509Certificate>, a: String, s: Socket) {}; override fun checkServerTrusted(c: Array<X509Certificate>, a: String, s: Socket) {}
    override fun checkClientTrusted(c: Array<X509Certificate>, a: String, e: SSLEngine) {}; override fun checkServerTrusted(c: Array<X509Certificate>, a: String, e: SSLEngine) {}
    override fun getAcceptedIssuers() = emptyArray<X509Certificate>() }), null) } }
/** Conexión cifrada con un Chromecast. Falla si no contesta en cinco segundos. */
fun castSocket(host: String, port: Int): Socket { val raw = Socket(); return try { raw.connect(InetSocketAddress(host, port), 5000); raw.soTimeout = 15_000; raw.tcpNoDelay = true; (TLS.socketFactory.createSocket(raw, host, port, true) as SSLSocket).apply { startHandshake() } } catch (e: Exception) { raw.close(); throw e } }
