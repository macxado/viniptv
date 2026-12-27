package es.macxado.viniptv

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

/**
 * Directo MPEG-TS que sobrevive a los cortes del servidor. Si la conexión se cae a media emisión, la vuelve a abrir por debajo mientras el
 * reproductor vive del búfer. El servidor suele repetir los últimos segundos al reconectar: se descartan hasta el punto en que se cortó.
 * Solo actúa si lo que llega es TS sin final conocido; con cualquier otra cosa deja pasar los datos tal cual.
 */
@OptIn(UnstableApi::class)
class SteadyTs(private val up: DataSource, private val pauses: LongArray = longArrayOf(0, 500, 1000, 2000, 3000, 4000), private val alive: () -> Boolean = { true }, private val onCut: () -> Unit = {}) : DataSource {
    private lateinit var spec: DataSpec
    private val buf = ByteArray(P * 200); private var have = 0; private var pos = 0; private var end = 0
    private var ts: Boolean? = null; private var endless = false; private var tries = 0; private var since = 0L; private var over = false
    private val last = LongArray(8192) { -1 }; private val hold = BooleanArray(8192); private var holding = 0; private var dropped = 0L

    override fun open(d: DataSpec): Long { spec = d; have = 0; pos = 0; end = 0; ts = null; tries = 0; over = false; holding = 0; last.fill(-1); hold.fill(false)
        return up.open(d).also { endless = it == C.LENGTH_UNSET.toLong(); since = System.nanoTime() } }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (!endless || (ts == false && pos == end)) return up.read(b, off, len)
        while (pos == end) if (!fill()) return C.RESULT_END_OF_INPUT
        val n = minOf(len, end - pos); System.arraycopy(buf, pos, b, off, n); pos += n
        if (pos == end) { System.arraycopy(buf, end, buf, 0, have - end); have -= end; pos = 0; end = 0 }     // lo que sobra es un paquete a medias
        return n
    }

    private fun fill(): Boolean {
        if (over) return false
        val n = try { up.read(buf, have, buf.size - have) } catch (e: IOException) { if (!alive() || stopped(e) || ts != true) throw e; again(e); return true }
        if (n < 0) { if (ts == true) { again(null); return !over }; over = true; end = have; return have > 0 }
        have += n
        if (ts == null) { if (have < P * 3) return true; ts = sync(0) >= 0; if (ts == false) { end = have; return true } }
        if (tries > 0 && System.nanoTime() - since > 10_000_000_000) tries = 0
        // Paquetes enteros, sin los repetidos.
        var i = sync(0); if (i < 0) { have = 0; return true }
        var o = 0; while (i + P <= have) { if (buf[i] != SYNC) { val j = sync(i); if (j < 0) { i = have; break }; i = j; continue }
            if (keep(i)) { if (o != i) System.arraycopy(buf, i, buf, o, P); o += P }; i += P }
        val rest = have - i; System.arraycopy(buf, i, buf, o, rest); have = o + rest; end = o
        return true
    }
    /** Primer paquete desde [from]: dos marcas seguidas a la distancia justa, o una sola si no hay más datos. */
    private fun sync(from: Int): Int { for (i in from until have) if (buf[i] == SYNC && (i + P >= have || buf[i + P] == SYNC)) return i; return -1 }

    private fun again(why: IOException?) {
        onCut(); have = 0; var e: IOException? = why
        while (tries < pauses.size && alive()) {
            try { Thread.sleep(pauses[tries++]) } catch (x: InterruptedException) { throw InterruptedIOException() }
            runCatching { up.close() }
            try { up.open(spec); since = System.nanoTime(); holding = 0; for (i in last.indices) { hold[i] = last[i] >= 0; if (hold[i]) holding++ }; dropped = 0; return } catch (x: IOException) { if (stopped(x)) throw x; e = x }
        }
        over = true; if (e != null) throw e
    }
    private fun stopped(e: IOException): Boolean { var c: Throwable? = e; while (c != null) { if (c is InterruptedIOException && c !is SocketTimeoutException) return true; c = c.cause }; return Thread.currentThread().isInterrupted }

    private fun u(i: Int) = buf[i].toInt() and 255
    private fun keep(i: Int): Boolean {
        val pid = (u(i + 1) and 31 shl 8) or u(i + 2); val first = u(i + 1) and 64 != 0; val t = if (first) stamp(i) else -1L
        if (hold[pid]) {
            val ahead = if (t >= 0) (t - last[pid]) and MASK else -1L; val back = if (ahead > HALF) MASK + 1 - ahead else 0L
            // Se retoma en el mismo fotograma que quedó a medias. Si el reloj es otro, no hay nada que comparar.
            if ((t >= 0 && (back == 0L || back > 30 * 90_000)) || dropped > 32_000_000) { hold[pid] = false; holding-- } else { dropped += P; return false }
        }
        if (t >= 0) last[pid] = t
        return true
    }
    /** Marca de decodificación del PES que empieza en este paquete, o -1. */
    private fun stamp(i: Int): Long {
        var p = i + 4; val af = u(i + 3) shr 4 and 3; if (af and 1 == 0) return -1; if (af and 2 != 0) p += 1 + u(p)
        if (p + 19 > i + P || u(p) != 0 || u(p + 1) != 0 || u(p + 2) != 1) return -1
        val id = u(p + 3); if (id !in 0xC0..0xEF && id != 0xBD && id != 0xFD) return -1
        val f = u(p + 7) shr 6; if (f and 2 == 0) return -1; val q = p + if (f == 3) 14 else 9
        return (u(q) shr 1 and 7).toLong().shl(30) or (u(q + 1).toLong() shl 22) or ((u(q + 2) shr 1).toLong() shl 15) or (u(q + 3).toLong() shl 7) or (u(q + 4) shr 1).toLong()
    }

    override fun addTransferListener(l: TransferListener) = up.addTransferListener(l)
    override fun getUri(): Uri? = up.uri
    override fun getResponseHeaders() = up.responseHeaders
    override fun close() = up.close()
    private companion object { const val P = 188; const val SYNC: Byte = 0x47; const val MASK = (1L shl 33) - 1; const val HALF = 1L shl 32 }
}
