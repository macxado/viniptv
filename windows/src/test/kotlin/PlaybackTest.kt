package es.macxado.viniptv

import es.macxado.viniptv.data.Attempt
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.data.Store
import es.macxado.viniptv.data.VodItem
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.Mpv
import es.macxado.viniptv.sys.MpvEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.junit.AfterClass
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** El reproductor con el mpv de verdad y vídeos hechos con ffmpeg, servidos por un servidor local que también falla y se corta. */
class PlaybackTest {
    private val ui = Dispatchers.Default.limitedParallelism(1)
    private fun <T> on(f: () -> T): T = runBlocking { withContext(ui) { f() } }
    private fun player(use: (Playback) -> Unit) { val scope = CoroutineScope(ui); val dir = Files.createTempDirectory("repro").toFile(); val pb = on { Playback(Host(dir), Store(dir, scope), OkHttpClient(), scope) }; try { use(pb) } finally { on { pb.release() }; dir.deleteRecursively() } }
    private fun until(what: String, ms: Long = 12_000, f: () -> Boolean) { val t = System.currentTimeMillis(); while (!on(f)) { if (System.currentTimeMillis() - t > ms) fail("no llega: $what"); Thread.sleep(30) } }
    private fun play(mode: Mode, vararg u: String, start: Long = 0) = Play(mode, Playlist("1", "m3u"), "Prueba", "", u.map { Attempt("$base/$it") }, "Prueba/1", start = start, vod = if (mode == Mode.VOD) VodPlay("v", "Prueba", "", "movie", VodItem("v", "Prueba")) else null)

    /** Con la memoria removida a propósito: aquí se veía el fallo de los punteros que Java liberaba antes de tiempo. */
    @Test fun arrancaSiempre() { val gc = thread(isDaemon = true) { while (!Thread.currentThread().isInterrupted) { System.gc(); ByteArray(4_000_000) } }
        try { repeat(40) { Mpv(object : MpvEvents {}) {}.close() } } finally { gc.interrupt() } }

    @Test fun pelicula() = player { pb ->
        val done = CopyOnWriteArrayList<Long>(); on { pb.onSave = { _, t, _, end -> if (end) done += t }; pb.start(play(Mode.VOD, "peli.mkv")) }
        until("imagen") { pb.state == PState.PLAYING && pb.frame != null && pb.fps > 0 }
        on { assertEquals(320, pb.size.width); assertEquals(180, pb.size.height); assertEquals(25f, pb.fps); assertEquals(20_000.0, pb.duration.toDouble(), 200.0)
            assertEquals(listOf("Español", "Inglés"), pb.list(AUDIO).map { it.label }); assertEquals(1, pb.list(TEXT).size); assertTrue(pb.brief(), "H.264" in pb.brief()) }
        on { pb.seek(12_000) }; until("salto") { pb.position in 12_200..15_000 }
        on { pb.toggle() }; until("pausa") { pb.state == PState.PAUSED }; val at = on { pb.position }; Thread.sleep(700); on { assertEquals(at.toDouble(), pb.position.toDouble(), 120.0); pb.toggle() }
        on { pb.select(pb.list(AUDIO)[1]); pb.select(pb.list(TEXT)[0]) }; until("pistas elegidas") { pb.list(AUDIO)[1].on && pb.list(TEXT)[0].on && pb.subsOn }
        on { pb.subsOff() }; until("sin subtítulos") { !pb.list(TEXT)[0].on }
        on { pb.seek(19_000) }; until("final") { pb.state == PState.ENDED }; assertEquals(1, done.size)
    }

    @Test fun reanuda() = player { pb -> on { pb.start(play(Mode.VOD, "peli.mkv", start = 9_000)) }; until("posición guardada") { pb.state == PState.PLAYING && pb.position in 9_100..11_500 } }

    @Test fun otroFormato() = player { pb -> val ok = CopyOnWriteArrayList<Attempt>(); on { pb.onWorked = { _, a -> ok += a }; pb.start(play(Mode.LIVE, "no-existe.m3u8", "vivo.ts")) }
        until("la segunda dirección") { pb.state == PState.PLAYING && pb.frame != null }; assertEquals("$base/vivo.ts", ok.single().url) }

    @Test fun noExiste() = player { pb -> on { pb.start(play(Mode.VOD, "no-existe.mkv")) }; until("aviso") { pb.state == PState.ERROR }; on { assertEquals("Tu proveedor ya no tiene esta emisión", pb.error); assertFalse(pb.shown) } }
    @Test fun rechazada() = player { pb -> on { pb.start(play(Mode.VOD, "prohibido.mkv")) }; until("aviso") { pb.state == PState.ERROR }; on { assertTrue(pb.error, "no permite verlo ahora" in pb.error); assertTrue(("Último fallo" to "HTTP 403") in pb.facts()) } }

    /** Un directo que el servidor corta: tiene que seguir solo. */
    @Test fun corte() = player { pb -> cuts.set(0); on { pb.start(play(Mode.LIVE, "corta.ts")) }; until("imagen") { pb.state == PState.PLAYING }
        until("vuelve a conectar", 20_000) { cuts.get() >= 3 }; until("sigue") { pb.state == PState.PLAYING }; val a = on { pb.frame }; until("la imagen avanza") { pb.frame !== a } }

    /** De 1080p a 1080i y vuelta: miden lo mismo, así que mpv puede no avisar del tamaño. Sin él, solo se oiría. */
    @Test fun mismoTamano() = player { pb -> repeat(8) { i -> val f = if (i % 2 == 0) "progresivo.ts" else "entrelazado.ts"; on { pb.start(play(Mode.LIVE, f)) }; until("$i: sonido, $f") { pb.state == PState.PLAYING }
        until("$i: tamaño, $f", 5_000) { pb.size == VideoSize(1920, 1080) }; val a = on { pb.frame }; until("$i: imagen en marcha, $f", 5_000) { pb.shown && pb.frame !== a && pb.frame?.isClosed == false } } }
    /** Cada fotograma tiene su propia memoria: la pantalla puede estar leyendo uno mientras mpv pinta el siguiente o cambia de tamaño. */
    @Test fun fotogramaPropio() { val seen = CopyOnWriteArrayList<Pair<org.jetbrains.skia.Image, Int>>(); fun sum(i: org.jetbrains.skia.Image) = org.jetbrains.skia.Bitmap.makeFromImage(i).use { it.readPixels()!!.contentHashCode() }
        val m = Mpv(object : MpvEvents {}) { i -> if (seen.size < 24) seen += i to sum(i) }
        try { m.load("$base/peli.mkv", emptyMap()); val t = System.currentTimeMillis(); var n = 0
            while (seen.size < 24) { m.view(120 + n * 8 % 200, 90 + n * 4 % 90); n++; Thread.sleep(40); if (System.currentTimeMillis() - t > 12_000) fail("no llegan fotogramas: ${seen.size}") }
            Thread.sleep(300); assertTrue("todos iguales: no prueba nada", seen.map { it.second }.distinct().size > 5); seen.forEachIndexed { i, (f, s) -> assertEquals("el fotograma $i ha cambiado", s, sum(f)) }
        } finally { m.close() } }
    /** Al salir, el proveedor ve cerrada la conexión en el acto, también si en ese momento no manda nada. */
    @Test fun alSalirSeSuelta() { val open = AtomicInteger(); val s = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1")); val ts = File(dir, "vivo.ts").readBytes()
        thread(isDaemon = true) { while (!s.isClosed) { val c = runCatching { s.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { c.use { val i = it.getInputStream(); val r = i.bufferedReader(); while (!r.readLine().isNullOrEmpty()) { /* cabeceras */ }
            open.incrementAndGet(); try { val o = it.getOutputStream(); o.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nConnection: close\r\n\r\n".toByteArray()); o.write(ts, 0, ts.size / 2); o.flush(); runCatching { while (i.read() >= 0) { /* hasta que cuelgue */ } } } finally { open.decrementAndGet() } } } } } }
        fun live() = Play(Mode.LIVE, Playlist("1", "m3u"), "Prueba", "", listOf(Attempt("http://127.0.0.1:${s.localPort}/x.ts")), "Prueba/1")
        try { player { pb -> on { pb.start(live()) }; until("imagen") { pb.state == PState.PLAYING && open.get() == 1 }; on { pb.park() }; until("suelta al aparcar", 1000) { open.get() == 0 }
            on { pb.unpark() }; until("vuelve") { open.get() == 1 }; until("imagen otra vez") { pb.state == PState.PLAYING }; val t = System.currentTimeMillis(); on { pb.release() }; until("suelta al cerrar", 300) { open.get() == 0 }; println("cerrado en ${System.currentTimeMillis() - t} ms") } } finally { s.close() } }

    @Test fun cambiosRapidos() = player { pb -> repeat(12) { i -> on { pb.start(play(if (i % 2 == 0) Mode.LIVE else Mode.VOD, if (i % 2 == 0) "vivo.ts" else "peli.mkv")) }; Thread.sleep(60L * (i % 4)) }
        until("el último") { pb.state == PState.PLAYING && pb.duration > 15_000 }; on { pb.stop(); assertEquals(PState.IDLE, pb.state); assertNull(pb.play) } }

    companion object {
        private lateinit var dir: File; private lateinit var server: ServerSocket; private val base get() = "http://127.0.0.1:${server.localPort}"; private val cuts = AtomicInteger()
        private fun ff(vararg a: String) { val p = ProcessBuilder("ffmpeg", "-v", "error", "-y", *a).directory(dir).redirectErrorStream(true).start(); val t = p.inputStream.bufferedReader().readText(); check(p.waitFor() == 0) { t } }

        @BeforeClass @JvmStatic fun up() {
            dir = Files.createTempDirectory("videos").toFile(); File(dir, "s.srt").writeText("1\n00:00:00,000 --> 00:00:19,000\nHola\n")
            ff("-f", "lavfi", "-i", "testsrc=s=320x180:r=25:d=20", "-f", "lavfi", "-i", "sine=d=20", "-f", "lavfi", "-i", "sine=f=300:d=20", "-i", "s.srt", "-map", "0", "-map", "1", "-map", "2", "-map", "3", "-c:v", "libx264", "-preset", "ultrafast", "-g", "25", "-pix_fmt", "yuv420p", "-c:a", "aac", "-c:s", "srt",
                "-metadata:s:a:0", "language=spa", "-metadata:s:a:1", "language=eng", "-metadata:s:s:0", "language=spa", "peli.mkv")
            ff("-i", "peli.mkv", "-map", "0:v", "-map", "0:a:0", "-c", "copy", "-f", "mpegts", "vivo.ts"); ff("-i", "vivo.ts", "-t", "3", "-c", "copy", "-f", "mpegts", "corto.ts")
            for ((n, r, x) in listOf(Triple("progresivo.ts", "25", emptyList()), Triple("entrelazado.ts", "50", listOf("-vf", "interlace,setfield=tff", "-flags", "+ilme+ildct", "-x264-params", "tff=1"))))
                ff("-f", "lavfi", "-i", "testsrc=s=1920x1080:r=$r:d=12", "-f", "lavfi", "-i", "sine=d=12", *x.toTypedArray(), "-c:v", "libx264", "-preset", "ultrafast", "-g", "25", "-pix_fmt", "yuv420p", "-c:a", "aac", "-f", "mpegts", n)
            server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            thread(isDaemon = true) { while (!server.isClosed) { val c = runCatching { server.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { c.use { s -> val r = s.getInputStream().bufferedReader(); val path = r.readLine().split(' ')[1].drop(1); var from = 0L
                while (true) { val l = r.readLine(); if (l.isNullOrEmpty()) break; if (l.startsWith("Range: bytes=", true)) from = l.substringAfter('=').substringBefore('-').toLong() }
                val o = s.getOutputStream(); val cut = path == "corta.ts"; val f = File(dir, if (cut) "corto.ts" else path); if (cut) cuts.incrementAndGet()
                if (path == "prohibido.mkv") o.write("HTTP/1.1 403 No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()) else if (!f.exists()) o.write("HTTP/1.1 404 No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                else { val b = f.readBytes(); val vod = path.endsWith(".mkv"); if (vod) o.write("HTTP/1.1 206 OK\r\nAccept-Ranges: bytes\r\nContent-Range: bytes $from-${b.size - 1}/${b.size}\r\nContent-Length: ${b.size - from}\r\nConnection: close\r\n\r\n".toByteArray()) else { from = 0; o.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nConnection: close\r\n\r\n".toByteArray()) }
                    o.write(b, from.toInt(), b.size - from.toInt()) }; o.flush() } } } } }
        }
        @AfterClass @JvmStatic fun down() { server.close(); dir.deleteRecursively() }
    }
}
