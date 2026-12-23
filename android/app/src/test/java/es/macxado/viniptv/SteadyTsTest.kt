package es.macxado.viniptv

import es.macxado.viniptv.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = android.app.Application::class)
class SteadyTsTest {
    /** Un corte a media emisión: el servidor repite 2 s al reconectar y no debe notarse ni faltar nada. */
    @Test fun cortes() {
        fun pkt(n: Int, start: Boolean): ByteArray { val b = ByteArray(188) { (n % 251).toByte() }; b[0] = 0x47; b[1] = (if (start) 0x41 else 0x01).toByte(); b[2] = 0; b[3] = 0x10
            if (start) { val t = n / 4 * 3600L + 900_000; byteArrayOf(0, 0, 1, 0xE0.toByte(), 0, 0, 0x80.toByte(), 0x80.toByte(), 5, (0x21 or ((t shr 29).toInt() and 14)).toByte(), (t shr 22).toByte(), ((t shr 14).toInt() or 1).toByte(), (t shr 7).toByte(), ((t shl 1).toInt() or 1).toByte()).copyInto(b, 4) }; return b }
        val all = (0 until 2000).map { pkt(it, it % 4 == 0) }
        class Up(val parts: List<Pair<Int, Int>>, val bad: Int = 0) : androidx.media3.datasource.BaseDataSource(true) { var o = -1; var fails = bad; var i = 0; var data = ByteArray(0)
            override fun open(d: androidx.media3.datasource.DataSpec): Long { if (o >= 0 && fails-- > 0) throw java.io.IOException("caído"); o++; val (a, b) = parts.getOrNull(o) ?: throw java.io.IOException("fin"); data = all.subList(a, b).flatMap { it.asList() }.toByteArray().let { if (o == 0) it.copyOf(it.size - 100) else it }; i = 0; return -1 }
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (i >= data.size) return -1; val n = minOf(len, 1000, data.size - i); data.copyInto(b, off, i, i + n); i += n; return n }
            override fun getUri() = null; override fun close() {} }
        fun run(up: Up): Pair<List<Int>, Int> { var c = 0; val s = SteadyTs(up, longArrayOf(0, 0, 0)) { c++ }; s.open(androidx.media3.datasource.DataSpec(android.net.Uri.parse("http://h/x"))); val out = java.io.ByteArrayOutputStream(); val b = ByteArray(4096)
            try { while (true) { val n = s.read(b, 0, b.size); if (n < 0) break; out.write(b, 0, n) } } catch (e: java.io.IOException) {}
            val r = out.toByteArray(); assertEquals(0, r.size % 188); return (r.indices step 188).map { assertEquals(0x47, r[it].toInt()); r[it + 100].toInt() and 255 } to c }
        val (x, c) = run(Up(listOf(0 to 1000, 800 to 1500, 1500 to 2000), 1)); assertEquals(3, c)
        // Sigue desde el fotograma que quedó a medias (el 996) y, tras el segundo corte, sin repetir ni saltarse nada.
        assertEquals((0 until 999).map { it % 251 } + (996 until 2000).map { it % 251 }, x.filterIndexed { i, _ -> i !in 999 + 504 until 999 + 504 })
        assertEquals(60, run(Up(listOf(0 to 60, 0 to 0))).first.size + 1)
    }
    @Test fun noEsTs() { val txt = "#EXTM3U\n".repeat(400).toByteArray(); val up = androidx.media3.datasource.ByteArrayDataSource(txt); val s = SteadyTs(up); s.open(androidx.media3.datasource.DataSpec(android.net.Uri.parse("x:y"))); val b = ByteArray(9000); var n = 0; while (true) { val k = s.read(b, n, b.size - n); if (k < 0) break; n += k }; assertArrayEquals(txt, b.copyOf(n)) }
}
