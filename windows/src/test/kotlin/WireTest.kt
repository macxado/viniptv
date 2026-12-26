package es.macxado.viniptv

import es.macxado.viniptv.data.Attempt
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.data.Store
import es.macxado.viniptv.data.Wire
import es.macxado.viniptv.data.Wires
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.readOpen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** mpv por el túnel de una lista, contra un servidor WireGuard de verdad en este equipo (`android/tunel/construir.sh prueba`). Lo que sirve solo existe dentro: si se ve, ha ido por él. */
class WireTest {
    private val ui = Dispatchers.Default.limitedParallelism(1); private val built = File("../android/tunel/build")
    private fun <T> on(f: () -> T): T = runBlocking { withContext(ui) { f() } }
    private fun until(what: String, ms: Long = 20_000, f: () -> Boolean) { val t = System.currentTimeMillis(); while (!on(f)) { if (System.currentTimeMillis() - t > ms) fail("no llega: $what"); Thread.sleep(30) } }

    @Test fun video() {
        assumeTrue("falta tunel/build", File(built, "servidor").canExecute()); val dir = Files.createTempDirectory("tunel").toFile(); System.setProperty("viniptv.tunel", File(built, "libviniptv_wg.so").path)
        ProcessBuilder("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "testsrc=s=320x180:r=25:d=8", "-f", "lavfi", "-i", "sine=d=8", "-c:v", "libx264", "-preset", "ultrafast", "-g", "25", "-c:a", "aac", "-y", File(dir, "test.ts").path).inheritIO().start().waitFor()
        val server = ProcessBuilder(File(built, "servidor").path, "-dir", dir.path, "-listen", "51941", "-seconds", "8").redirectErrorStream(true).redirectOutput(File(dir, "log")).start()
        try { val scope = CoroutineScope(ui); val host = Host(dir); val store = Store(File(dir, "datos"), scope); assertNotNull(host.tunnel); val http = OkHttpClient(); val wires = Wires(store, host.tunnel, http, scope); val pb = on { Playback(host, store, http, scope) }
            on { pb.cast.route = wires::client; pb.cast.proxy = wires::proxy; pb.cast.using = wires::using }
            val conf = File(dir, "client.conf"); until("el servidor") { conf.exists() && "Endpoint" in conf.readText() }
            val p = Playlist("p1", "m3u", "Casa"); on { store.savePlaylist(p) }; fun play(mode: Mode, u: String) = Play(mode, p, "Prueba", "", listOf(Attempt(u)), "Prueba/1", vod = if (mode == Mode.VOD) VodPlay("v", "Prueba", "", "movie", es.macxado.viniptv.data.VodItem("v", "Prueba")) else null)
            try {
                on { pb.start(play(Mode.VOD, "http://tv.wg.test/movie/test.ts")) }; until("sin túnel no se llega") { pb.state == PState.ERROR }; assertEquals("No se puede conectar con tu proveedor", on { pb.error })
                // El archivo, leído como al elegirlo.
                var w: Wire? = null; readOpen(conf, { fail(it) }) { n, t -> w = Wire.of(n, t) }; on { wires.put("p1", w) }; assertEquals("client", w!!.name)
                on { pb.start(play(Mode.VOD, "http://tv.wg.test/movie/test.ts")) }; until("una película") { pb.state == PState.PLAYING && pb.frame != null && pb.position > 300 }; on { assertTrue(("Conexión" to "WireGuard") in pb.facts()); pb.seek(5_000) }; until("salto") { pb.position in 5_100..7_900 }
                on { pb.start(play(Mode.LIVE, "http://tv.wg.test/live/test.ts")) }; until("un directo") { pb.state == PState.PLAYING && pb.play?.mode == Mode.LIVE && pb.shown }
                on { pb.start(play(Mode.LIVE, "rtmp://tv.wg.test/x")) }; until("lo que no es HTTP no sale") { pb.state == PState.ERROR }; assertEquals("Este tipo de enlace no puede ir por WireGuard", on { pb.error })
                assertNotNull(wires.image("http://logos.ejemplo.es/1.png".toHttpUrl(), "p1"))
                // Otra lista, por su camino de siempre.
                assertNull(wires.client("otra")); assertNull(runBlocking { wires.proxy("otra") })
                // Sin servidor se dice, y no se sale por la conexión normal.
                server.destroy(); server.waitFor(); on { pb.stop(); wires.renew() }; Thread.sleep(2500)
                on { pb.start(play(Mode.VOD, "http://tv.wg.test/movie/test.ts")) }; until("avisa", 40_000) { pb.state == PState.ERROR }; assertEquals("El servidor de WireGuard no responde", on { pb.error })
            } finally { on { pb.release(); wires.put("p1", null) }; Thread.sleep(300) }
        } finally { server.destroy(); System.clearProperty("viniptv.tunel"); dir.deleteRecursively() }
    }
}
