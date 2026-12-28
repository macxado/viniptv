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
import es.macxado.viniptv.data.COMPS
import es.macxado.viniptv.data.Comp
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
    private interface Scene { fun until(what: String, ok: () -> Boolean) }
    private fun ui(f: () -> Unit) = java.awt.EventQueue.invokeAndWait(f)
    private fun open(name: String, w: Int, h: Int, d: Float, act: Scene.(AppModel, (Float, Float) -> Unit) -> Unit) {
        val dir = Files.createTempDirectory("futbol").toFile(); val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Swing); lateinit var m: AppModel; lateinit var scene: ImageComposeScene; var t = 0L
        fun run(n: Int = 40) { repeat(n) { ui { t += 16_000_000; scene.render(t) }; Thread.sleep(4) } }
        fun wait(what: String, ok: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!ok()) { run(4); assertTrue("no llegó: $what", System.currentTimeMillis() < end) } }
        ui { m = AppModel(Host(dir), File(dir, "datos"), OkHttpClient(), DemoNet().apply { foot = true }, scope); m.intro = false
            m.store.savePlaylist(Playlist("a", "xtream", "Casa", server = "http://x", user = "u", pass = "p")); m.store.update { it.copy(football = true) }; m.start()
            scene = ImageComposeScene(w, h, Density(d)) { ViniTheme(m.store.settings) { Surface(Modifier.fillMaxSize().page(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { Root(m) } } } }
        try { wait("la lista") { m.src.live != null }; ui { m.tab = Tab.FOOTBALL }; wait("los partidos y su canal") { m.foot.on.size >= 3 }; run()
            object : Scene { override fun until(what: String, ok: () -> Boolean) = wait(what, ok) }.act(m) { x, y -> val at = Offset(x * d, y * d); ui { scene.sendPointerEvent(PointerEventType.Move, at); scene.sendPointerEvent(PointerEventType.Press, at) }; run(4); ui { scene.sendPointerEvent(PointerEventType.Release, at) }; run() }
            run(); ui { t += 16_000_000; File("build/capturas").mkdirs(); File("build/capturas/$name.png").writeBytes(scene.render(t).encodeToData()!!.bytes) } } finally { ui { scene.close() }; scope.cancel(); dir.deleteRecursively() }
    }
    @Test fun partidos() = open("futbol", 1280, 800, 1f) { m, _ -> assertTrue(Tab.FOOTBALL in m.tabs); assertTrue(m.foot.on["1"]!![0].ch.n.startsWith("Costa Deportes")) }
    /** Los mandos del reproductor caben en cualquier ventana: el de pantalla completa está a la vista y, en las estrechas, lo demás va en «Más opciones». */
    private fun mandos(w: Int) = open("reproductor-$w", w, 800, 1f) { m, click -> ui { m.tune(m.src.live!!.chans.first { it.a > 0 }); m.full = true }; var n = 0; until("el reproductor, ya pintado") { m.pb.play != null && n++ > 12 }
        if (w <= 1040) { click(w - 24f - 96f - 24f, 800f - 24f - 28f); assertEquals("Más opciones", m.sheet?.title); assertTrue(m.sheet!!.options.any { it.label == "Temporizador" }); ui { m.sheet = null }; n = 0; until("el panel, cerrado") { n++ > 25 } }
        assertTrue(!m.host.filled); click(w - 24f - 24f, 800f - 24f - 28f); assertTrue("el botón de pantalla completa no está en su sitio", m.host.filled)
        // Un mpv sin cerrar se queda con los mensajes de FFmpeg y PlaybackTest no los recibe
        ui { m.pb.release() } }
    @Test fun mandosAnchos() = mandos(1280)
    @Test fun mandosMedios() = mandos(1000)
    @Test fun mandosEstrechos() = mandos(660)
    @Test fun mandosMinimos() = mandos(610)
    @Test fun ancho() = open("futbol-ancho", 3440, 1440, 1.35f) { _, _ -> }
    @Test fun estrecho() = open("futbol-estrecho", 520, 800, 1f) { _, _ -> }
    private fun club(m: AppModel, i: Int) = Page.Club(m.foot.list!!.flatMap { listOf(it.home, it.away) }.first { it.id == "${100 + i}" }, COMPS[0])
    @Test fun club() = open("club", 1280, 800, 1f) { m, _ -> ui { m.pages += club(m, 10) }; until("la ficha") { (m.pages.last() as Page.Club).ready } }
    @Test fun alineacion() = open("club-alineacion", 1280, 800, 1f) { m, _ -> ui { m.pages += club(m, 10).also { it.tab = 1 } }; until("la ficha") { (m.pages.last() as Page.Club).ready } }
    @Test fun clubAncho() = open("club-ancho", 3440, 1440, 1.35f) { m, _ -> ui { m.pages += club(m, 10).also { it.tab = 2 } }; until("la ficha") { (m.pages.last() as Page.Club).ready } }
    /** Un clic en un hueco de la ficha no llega a lo que hay debajo: ahí está «Mis equipos». */
    @Test fun huecos() = open("club-hueco", 1280, 800, 1f) { m, click -> ui { m.pages += club(m, 10) }; until("la ficha") { (m.pages.last() as Page.Club).ready }; repeat(2) { click(248f, 160f); assertEquals("al entrar y ya quieta: ${m.pages.last()}", 1, m.pages.size) }; assertTrue(m.pages.last() is Page.Club) }
    /** Del buscador a la ficha del jugador y a toda su carrera, con el ratón. */
    @Test fun buscar() { open("futbol-buscar", 1280, 800, 1f) { m, _ -> ui { m.pages += Page.Find().also { it.q = "la" } }; until("lo encontrado") { (m.pages.last() as Page.Find).men.isNotEmpty() } }
        open("jugador-carrera", 1280, 800, 1f) { m, _ -> ui { m.pages += Page.Find().also { it.q = "la" } }; until("lo encontrado") { (m.pages.last() as Page.Find).men.isNotEmpty() }; val x = (m.pages.last() as Page.Find).men[0]
            ui { m.pages += Page.Star(x.who, Page.Club(x.team, Comp("", "", ""), true), true).also { it.tab = 1 } }; until("la carrera") { (m.pages.last() as Page.Star).life != null }; assertEquals(230, (m.pages.last() as Page.Star).life!!.all["appearances"]) } }
    /** El aviso, con la app abierta. */
    @Test fun aviso() { val r = Ringer(); val rang = CountDownLatch(1); r.ring = { rang.countDown() }; r.wake(System.currentTimeMillis() + 300, false, emptyList()); assertFalse("sin nada de lo que avisar", rang.await(700, TimeUnit.MILLISECONDS)); r.wake(System.currentTimeMillis() + 300, true, emptyList()); assertTrue(rang.await(5, TimeUnit.SECONDS)) }
    @Test fun empieza() = open("futbol-aviso", 1280, 800, 1f) { m, _ -> val x: Match = m.foot.list!!.first { it.id == "2" }; ui { m.bell.set(x, true, "DAZN"); m.kickoff(m.bell.coming()) }; assertEquals(1, m.bell.later().size); assertEquals("Ver el partido", m.sheet!!.options[0].label) }
}
