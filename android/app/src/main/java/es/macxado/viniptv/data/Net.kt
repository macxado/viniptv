package es.macxado.viniptv.data

import es.macxado.viniptv.sys.IOS
import es.macxado.viniptv.sys.PC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Request
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

open class NetError(message: String, val status: Int = 0) : IOException(message)

/** Vía única a la red, para poder probar la app con un panel inventado. */
interface Net {
    /** La misma red por donde va una lista: su WireGuard, si lo tiene. */
    fun via(list: String): Net = this
    /** Entrega el cuerpo como flujo; [prog] recibe bytes leídos y total (0 si no se sabe). */
    suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)? = null, read: (InputStream) -> T): T
    /** Un trozo de un archivo, sin descargar el resto. Vacío si el servidor no sabe servir trozos. */
    suspend fun part(url: String, ua: String, from: Long, max: Int): ByteArray = ByteArray(0)
    /** Consulta a un servicio con sus cabeceras; con [body], como POST de JSON. */
    suspend fun ask(url: String, headers: Map<String, String> = emptyMap(), body: String? = null): String = throw NetError("Sin conexión")
}
suspend fun Net.text(url: String, ua: String) = stream(url, ua) { it.readBytes().toString(Charsets.UTF_8) }

/** El «Predeterminado» de los ajustes. Sin la palabra «Windows»: los cortafuegos de algunos proveedores la rechazan con un 403, como si fuera un navegador. */
val DEFAULT_UA = if (PC || IOS) "VINIPTV/1.0" else "VINIPTV/1.0 (Android)"

class HttpNet(client: OkHttpClient, val gate: Gate = Gate()) : Net {
    var route: (String) -> OkHttpClient? = { null }; private val made = java.util.concurrent.ConcurrentHashMap<String, Pair<OkHttpClient, HttpNet>>()
    override fun via(list: String): Net { val c = route(list) ?: return this; return (made[list]?.takeIf { it.first === c } ?: (c to HttpNet(c, gate)).also { made[list] = it }).second }
    private val http = client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val ask = client.newBuilder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    private val quick = client.newBuilder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()

    override suspend fun part(url: String, ua: String, from: Long, max: Int): ByteArray = gate.stay { runInterruptible(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", ua.ifEmpty { DEFAULT_UA }).header("Range", "bytes=$from-${from + max - 1}").build()
        val call = quick.newCall(req)
        try {
            gate.hold(call) { call.execute() }.use { r ->
                if (!r.isSuccessful || from > 0 && r.code != 206) return@use ByteArray(0)
                val out = ByteArray(max); var n = 0; val s = r.body.byteStream()
                while (n < max) { if (Thread.interrupted()) throw InterruptedIOException(); val k = s.read(out, n, max - n); if (k < 0) break; n += k }
                call.cancel()                                   // si el servidor manda el archivo entero, no se espera al resto
                out.copyOf(n)
            }
        } catch (e: InterruptedIOException) { call.cancel(); throw e }
    } }

    override suspend fun ask(url: String, headers: Map<String, String>, body: String?): String = runInterruptible(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) }; if (body != null) post(body.toRequestBody("application/json".toMediaType())) }.build()
        try { ask.newCall(req).execute().use { r -> val t = r.body.string(); if (!r.isSuccessful) throw NetError("El servicio respondió HTTP ${r.code}", r.code); t } }
        catch (e: NetError) { throw e } catch (e: java.net.SocketTimeoutException) { throw NetError("El servicio no respondió a tiempo", -1) } catch (e: InterruptedIOException) { throw e } catch (e: IOException) { throw NetError("No se pudo conectar") }
    }

    override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (InputStream) -> T): T = gate.stay { runInterruptible(Dispatchers.IO) {
        val t = System.currentTimeMillis(); fun told(why: String, code: Int = 0, type: String = "", by: String = "", text: String = "", got: Long = 0) { if (!gate.off) gate.heard?.invoke(url, Reply(code, System.currentTimeMillis() - t, type, by, text = text, why = why), got) }
        fun no(e: NetError): NetError { told(e.message.orEmpty()); return e }
        var bytes = 0L
        val req = try { Request.Builder().url(url).header("User-Agent", ua.ifEmpty { DEFAULT_UA }).build() } catch (e: IllegalArgumentException) { throw NetError("La dirección no es válida") }
        try {
            gate.hold(http.newCall(req)) { it.execute().use { r ->
                val type = r.header("Content-Type").orEmpty().substringBefore(';').trim(); val by = r.header("Server").orEmpty().take(40)
                if (!r.isSuccessful) told("", r.code, type, by, runCatching { r.peekBody(2000).string() }.getOrDefault(""))
                if (!r.isSuccessful) throw NetError(
                    when (r.code) { 401, 403 -> "El servidor rechazó el acceso (HTTP ${r.code})"; 404 -> "Dirección no encontrada (HTTP 404)"; else -> "El servidor respondió HTTP ${r.code}" }, r.code)
                val total = r.body.contentLength().coerceAtLeast(0)
                read(object : FilterInputStream(r.body.byteStream()) {
                    var got = 0L; var said = 0L
                    override fun read(b: ByteArray, o: Int, l: Int): Int {
                        if (Thread.interrupted()) throw InterruptedIOException()
                        val n = super.read(b, o, l)
                        if (n > 0) { got += n; bytes = got; if (got - said > 200_000) { said = got; prog?.invoke(got, total) } }
                        return n
                    }
                }).also { told("", r.code, type, by, got = bytes) }
            } }
        } catch (e: NetError) { throw e
        } catch (e: java.net.SocketTimeoutException) { throw no(NetError("El servidor no respondió a tiempo", -1))
        } catch (e: java.net.UnknownHostException) { throw no(NetError("Servidor no encontrado. Comprueba la dirección y la conexión"))
        } catch (e: javax.net.ssl.SSLException) { throw no(NetError("El certificado del servidor no es válido. Prueba con http://"))
        } catch (e: InterruptedIOException) { throw e
        } catch (e: java.net.SocketException) { throw no(NetError("No se pudo conectar con el servidor")) }
    } }
}
