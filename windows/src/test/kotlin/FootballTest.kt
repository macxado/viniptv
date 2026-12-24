package es.macxado.viniptv

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import es.macxado.viniptv.data.Match
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.Ringer
import es.macxado.viniptv.ui.Root
import es.macxado.viniptv.ui.ViniTheme
import es.macxado.viniptv.ui.page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.swing.Swing
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** La zona de fútbol con ratón, y los avisos con la app abierta. Capturas en build/capturas. */
class FootballTest {
    private fun ui(f: () -> Unit) = java.awt.EventQueue.invokeAndWait(f)
    private fun open(name: String, w: Int, h: Int, d: Float, act: (AppModel, (Float, Float) -> Unit) -> Unit) {
        val dir = Files.createTempDirectory("futbol").toFile(); val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Swing); lateinit var m: AppModel; lateinit var scene: ImageComposeScene; var t = 0L
        fun run(n: Int = 40) { repeat(n) { ui { t += 16_000_000; scene.render(t) }; Thread.sleep(4) } }
        fun until(what: String, ok: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!ok()) { run(4); assertTrue("no llegó: $what", System.currentTimeMillis() < end) } }
        ui { m = AppModel(Host(dir), File(dir, "datos"), OkHttpClient(), DemoNet().apply { foot = true }, scope); m.intro = false
            m.store.savePlaylist(Playlist("a", "xtream", "Casa", server = "http://x", user = "u", pass = "p")); m.store.update { it.copy(football = true) }; m.start()
            scene = ImageComposeScene(w, h, Density(d)) { ViniTheme(m.store.settings) { Surface(Modifier.fillMaxSize().page(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { Root(m) } } } }
        try { until("la lista") { m.src.live != null }; ui { m.tab = Tab.FOOTBALL }; until("los partidos y su canal") { m.foot.on.size >= 3 }; run()
            act(m) { x, y -> val at = Offset(x * d, y * d); ui { scene.sendPointerEvent(PointerEventType.Move, at); scene.sendPointerEvent(PointerEventType.Press, at) }; run(4); ui { scene.sendPointerEvent(PointerEventType.Release, at) }; run() }
            run(); ui { t += 16_000_000; File("build/capturas").mkdirs(); File("build/capturas/$name.png").writeBytes(scene.render(t).encodeToData()!!.bytes) } } finally { ui { scene.close() }; scope.cancel(); dir.deleteRecursively() }
    }
    @Test fun partidos() = open("futbol", 1280, 800, 1f) { m, _ -> assertTrue(Tab.FOOTBALL in m.tabs); assertEquals("Costa Deportes", m.foot.on["1"]!![0].ch.n) }
    @Test fun ancho() = open("futbol-ancho", 3440, 1440, 1.35f) { _, _ -> }
    @Test fun estrecho() = open("futbol-estrecho", 520, 800, 1f) { _, _ -> }
    /** El aviso, con la app abierta. */
    @Test fun aviso() { val r = Ringer(); val rang = CountDownLatch(1); r.ring = { rang.countDown() }; r.wake(System.currentTimeMillis() + 300, false, emptyList()); assertFalse("sin nada de lo que avisar", rang.await(700, TimeUnit.MILLISECONDS)); r.wake(System.currentTimeMillis() + 300, true, emptyList()); assertTrue(rang.await(5, TimeUnit.SECONDS)) }
    @Test fun empieza() = open("futbol-aviso", 1280, 800, 1f) { m, _ -> val x: Match = m.foot.list!!.first { it.id == "2" }; ui { m.bell.set(x, true, "DAZN"); m.kickoff(m.bell.coming()) }; assertEquals(1, m.bell.later().size); assertEquals("Ver el partido", m.sheet!!.options[0].label) }
}
