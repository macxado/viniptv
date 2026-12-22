package es.macxado.viniptv

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.MainScope
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class)
class DownloadsTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val film = ByteArray(3_000_000) { (it * 31 + it / 977).toByte() }.also { it[0] = 0x1A; it[1] = 0x45 }
    private val dir by lazy { File(app.cacheDir, "d" + System.nanoTime()) }
    private val store by lazy { Store(dir, MainScope()).also { s -> s.savePlaylist(Playlist("L", "xtream", "Casa", "http://127.0.0.1:${sock.localPort}", "usuario", "clave", ua = "Mi-UA", info = Account(max = 1))); s.update { it.copy(dlWifi = false) } } }
    private fun new(s: Store = store) = Downloads(Host(app), s, Source(s, DemoNet()), OkHttpClient(), MainScope(), File(dir, "descargas"))
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())
    /** Cuántas veces más se corta la conexión a medias. */
    @Volatile private var cuts = 0; @Volatile private var slow = false; @Volatile private var ranges = true; @Volatile private var html = false
    private val sock = ServerSocket(0, 9, InetAddress.getByName("127.0.0.1"))
    private val key = ByteArray(16) { it.toByte() }
    private fun lock(b: ByteArray, n: Int) = Cipher.getInstance("AES/CBC/PKCS5Padding").run { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(ByteArray(16).also { it[15] = n.toByte() })); doFinal(b) }
    init { thread(isDaemon = true) { runCatching { while (true) { val c = sock.accept(); thread(isDaemon = true) { runCatching { c.use {
        val r = c.getInputStream().bufferedReader(); val path = r.readLine().split(' ')[1]; var from = 0; var ua = ""; while (true) { val l = r.readLine(); if (l.isEmpty()) break; if (l.startsWith("Range:", true)) from = l.substringAfter("bytes=").substringBefore('-').toInt(); if (l.startsWith("User-Agent:", true)) ua = l.substringAfter(": ") }
        asked += "$path $from $ua"; val o = c.getOutputStream(); val part = film.size / 3
        fun send(b: ByteArray, code: String = "200 OK", more: String = "", stop: Int = b.size) { o.write("HTTP/1.1 $code\r\nContent-Length: ${b.size}\r\n${more}Connection: close\r\n\r\n".toByteArray()); var i = 0; while (i < stop) { val n = minOf(65536, stop - i); o.write(b, i, n); i += n; if (slow) Thread.sleep(40) }; o.flush() }
        when { html -> send("<html>Bloqueado</html>".toByteArray())
            "poster" in path -> send(byteArrayOf(9, 9, 9)); "nada" in path -> send(ByteArray(0), "404 No")
            path.endsWith("todo.m3u8") -> send("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=100\nbaja.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=900,CODECS=\"a,b\"\nalta.m3u8\n".toByteArray())
            path.endsWith("alta.m3u8") -> send("#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:5\n#EXT-X-KEY:METHOD=AES-128,URI=\"clave.bin\"\n#EXTINF:10,\nt0.ts\n#EXTINF:10,\nt1.ts\n#EXT-X-KEY:METHOD=NONE\n#EXTINF:10,\nt2.ts\n#EXT-X-ENDLIST\n".toByteArray())
            path.endsWith("directo.m3u8") -> send("#EXTM3U\n#EXTINF:10,\nt0.ts\n".toByteArray()); path.endsWith("clave.bin") -> send(key)
            path.endsWith("t1.ts") && cuts > 0 -> { cuts--; send(lock(film.copyOfRange(part, 2 * part), 6), stop = 90_000) }
            path.endsWith("t0.ts") -> send(lock(film.copyOfRange(0, part), 5)); path.endsWith("t1.ts") -> send(lock(film.copyOfRange(part, 2 * part), 6)); path.endsWith("t2.ts") -> send(film.copyOfRange(2 * part, film.size))
            else -> { val at = if (ranges) from else 0; val b = film.copyOfRange(at, film.size); val stop = if (cuts > 0) { cuts--; 700_000 } else b.size; if (at > 0) send(b, "206 Partial", "Content-Range: bytes $at-${film.size - 1}/${film.size}\r\n", minOf(stop, b.size)) else send(b, stop = stop) }
        } } } } } } } }
    private fun movie(id: String = "7", from: String = "movie/7.mkv") = Download("L", id, MOVIE, VodItem(id, "La última marea (2024)", l = "http://127.0.0.1:${sock.localPort}/poster/1.jpg"), from = from)
    /** El reloj de Android está parado en las pruebas: se adelanta para que pasen las esperas entre reintentos. */
    private fun until(ms: Long = 15_000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!ok()) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30)); Thread.sleep(5); check(System.currentTimeMillis() < end) { "No llegó a tiempo" } } }
    private fun Downloads.wait(id: String = "7", s: DlState = DlState.DONE, ms: Long = 20_000) = until(ms) { of("L", MOVIE, id)?.state == s }

    @Test fun entera() { val d = new(); assertEquals(1, d.add(listOf(movie()))); d.wait(); val x = d.of("L", MOVIE, "7")!!
        assertArrayEquals(film, File(d.path(x)!!).readBytes()); assertEquals(film.size.toLong(), x.size); assertArrayEquals(byteArrayOf(9, 9, 9), File(d.item(x).l).readBytes()); assertTrue(asked.any { it == "/movie/usuario/clave/7.mkv 0 Mi-UA" })
        assertFalse("el nombre no dice nada de la cuenta", "usuario" in x.file || "clave" in x.file); assertTrue(x.file.endsWith(".mkv")); assertEquals(0, d.add(listOf(movie()))); assertNull(d.of("L", SERIES, "7"))
        // Sigue ahí al volver a abrir la app, y al borrarla no queda nada en el disco.
        until { File(dir, "descargas.json").exists() && "DONE" in File(dir, "descargas.json").readText() }; val e = new(Store(dir, MainScope())); assertNotNull(e.path(e.of("L", MOVIE, "7")))
        e.remove(listOf(x.id)); assertTrue(e.all.isEmpty()); until { File(dir, "descargas").list()!!.isEmpty() } }

    @Test fun cortes() { cuts = 2; val d = new(); d.add(listOf(movie())); d.wait(ms = 30_000); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes())
        val at = asked.filter { "/movie/" in it }.map { it.split(' ')[1].toInt() }; assertEquals("se retoma donde quedó: $at", listOf(0, 700_000, 1_400_000), at) }

    @Test fun sinReanudar() { ranges = false; cuts = 1; val d = new(); d.add(listOf(movie())); d.wait(ms = 30_000); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes()) }

    @Test fun pausa() { slow = true; val d = new(); d.add(listOf(movie(), movie("8", "movie/8.mkv"))); until { (d.run?.got ?: 0) > 300_000 }; val a = d.of("L", MOVIE, "7")!!.id; d.pause(listOf(a)); assertNull(d.run)
        until { d.run?.id == d.of("L", MOVIE, "8")!!.id }; d.remove(listOf(d.of("L", MOVIE, "8")!!.id)); assertNull(d.run); slow = false; d.resume(listOf(a)); d.wait(); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes())
        assertTrue(asked.count { "/7.mkv" in it } == 2 && asked.last { "/7.mkv" in it }.split(' ')[1].toInt() > 0); until { File(dir, "descargas").list()!!.none { "-8" in it } } }

    /** Borrar una descarga justo cuando empieza no deja archivos sueltos: ni el vídeo a medias ni la carátula. Se borra en muchos instantes, con el equipo ocupado. */
    @Test fun borrarAlEmpezar() { slow = true; val d = new(); val f = File(dir, "descargas"); var busy = true; val load = List(6) { thread { while (busy) Math.sqrt(Math.random()) } }; val main = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        repeat(200) { i -> val id = "9$i"; d.add(listOf(movie(id, "movie/$id.mkv"))); while (d.run == null) main.idle(); val end = System.nanoTime() + i % 50 * 200_000L; while (System.nanoTime() < end) Thread.onSpinWait(); d.remove(listOf(d.of("L", MOVIE, id)!!.id)); assertNull(d.run) }
        busy = false; load.forEach { it.join() }; repeat(60) { main.idleFor(java.time.Duration.ofMillis(100)); Thread.sleep(10) }; assertEquals(emptyList<String>(), f.list().orEmpty().toList()) }

    /** Borrarla y volver a añadirla enseguida: la nueva se baja entera. */
    @Test fun borrarYRepetir() { slow = true; val d = new(); d.add(listOf(movie())); until { (d.run?.got ?: 0) > 100_000 }; d.remove(listOf(d.of("L", MOVIE, "7")!!.id)); slow = false; d.add(listOf(movie())); d.wait(); Thread.sleep(300); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes()) }

    /** Con una sola conexión, reproducir algo del proveedor corta la descarga; al terminar, continúa. */
    @Test fun cede() { slow = true; val d = new(); d.add(listOf(movie())); until { (d.run?.got ?: 0) > 200_000 }; assertTrue(d.hold(true)); assertNull(d.run); until { d.waiting.isNotEmpty() }; assertEquals(DlState.QUEUED, d.of("L", MOVIE, "7")!!.state)
        slow = false; d.hold(false); d.wait(); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes()) }

    @Test fun trozos() { cuts = 1; val d = new(); d.add(listOf(movie(from = "http://127.0.0.1:${sock.localPort}/v/todo.m3u8"))); d.wait(ms = 30_000); assertArrayEquals(film, File(d.path(d.of("L", MOVIE, "7"))!!).readBytes())
        assertEquals("los trozos ya guardados no se repiten", 1, asked.count { "t0.ts" in it }); assertTrue(d.of("L", MOVIE, "7")!!.file.endsWith(".mp4")) }

    @Test fun imposibles() { val d = new(); val b = "http://127.0.0.1:${sock.localPort}/"; d.add(listOf(movie("1", b + "nada.mkv"), movie("2", b + "directo.m3u8"), movie("3", "javascript:1").copy(list = "X"))); d.wait("1", DlState.ERROR); d.wait("2", DlState.ERROR)
        assertEquals("El servidor no encuentra este vídeo", d.of("L", MOVIE, "1")!!.err); assertTrue("directo" in d.of("L", MOVIE, "2")!!.err); until { d.of("X", MOVIE, "3")?.state == DlState.ERROR }; assertTrue(File(dir, "descargas").list()!!.none { it.endsWith(Downloads.PART) && File(File(dir, "descargas"), it).length() > 0 }) }

    /** Las series se agrupan y su ficha se puede montar sin conexión. */
    @Test fun serie() { val d = new(); val s = VodItem("50", "Costa"); d.add((1..3).map { Download("L", "e$it", SERIES, s, if (it == 3) 2 else 1, it, "Episodio $it", from = "series/e$it.mkv") }); until(30_000) { d.all.size == 3 && d.all.all { it.done } }
        val x = d.detail("L", SERIES, "50")!!; assertEquals(listOf(2, 1), x.seasons.map { it.eps.size }); assertTrue(File(x.seasons[0].eps[0].u).exists()); assertEquals(3L * film.size, d.used); d.remove(d.episodes("L", "50").map { it.id }); assertEquals(0L, d.used); assertNull(d.detail("L", SERIES, "50")) }

    @Test fun esperaWifi() { store.update { it.copy(dlWifi = true) }; val d = new(); d.add(listOf(movie())); until { d.stuck }; assertTrue(asked.isEmpty()); store.update { it.copy(dlWifi = false) }; d.wait() }

    @Test fun bloqueo() { html = true; val d = new(); d.add(listOf(movie())); until { d.waiting.isNotEmpty() }; assertEquals("lo que no es vídeo no se guarda", 0L, File(File(dir, "descargas"), d.all[0].file + Downloads.PART).length()); html = false; d.wait() }
}
