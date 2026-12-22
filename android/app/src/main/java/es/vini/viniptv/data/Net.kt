package es.vini.viniptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

class NetError(message: String, val status: Int = 0) : IOException(message)

/** Vía única a la red, para poder probar la app con un panel inventado. */
interface Net {
    /** Entrega el cuerpo como flujo; [prog] recibe bytes leídos y total (0 si no se sabe). */
    suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)? = null, read: (InputStream) -> T): T
}
suspend fun Net.text(url: String, ua: String) = stream(url, ua) { it.readBytes().toString(Charsets.UTF_8) }

const val DEFAULT_UA = "VINIPTV/1.0 (Android)"

class HttpNet(client: OkHttpClient) : Net {
    private val http = client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (InputStream) -> T): T = runInterruptible(Dispatchers.IO) {
        val req = try { Request.Builder().url(url).header("User-Agent", ua.ifEmpty { DEFAULT_UA }).build() } catch (e: IllegalArgumentException) { throw NetError("La dirección no es válida") }
        try {
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw NetError(
                    when (r.code) { 401, 403 -> "El servidor rechazó el acceso (HTTP ${r.code})"; 404 -> "Dirección no encontrada (HTTP 404)"; else -> "El servidor respondió HTTP ${r.code}" }, r.code)
                val total = r.body.contentLength().coerceAtLeast(0)
                read(object : FilterInputStream(r.body.byteStream()) {
                    var got = 0L; var said = 0L
                    override fun read(b: ByteArray, o: Int, l: Int): Int {
                        if (Thread.interrupted()) throw InterruptedIOException()
                        val n = super.read(b, o, l)
                        if (n > 0) { got += n; if (got - said > 200_000) { said = got; prog?.invoke(got, total) } }
                        return n
                    }
                })
            }
        } catch (e: NetError) { throw e
        } catch (e: java.net.SocketTimeoutException) { throw NetError("El servidor no respondió a tiempo", -1)
        } catch (e: java.net.UnknownHostException) { throw NetError("Servidor no encontrado. Compruebe la dirección y la conexión")
        } catch (e: javax.net.ssl.SSLException) { throw NetError("El certificado del servidor no es válido. Pruebe con http://")
        } catch (e: InterruptedIOException) { throw e
        } catch (e: java.net.SocketException) { throw NetError("No se pudo conectar con el servidor") }
    }
}
