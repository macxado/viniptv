package es.macxado.viniptv

import android.app.Application
import androidx.compose.foundation.Image
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureScreenRoboImage
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.LocalClockStill
import es.macxado.viniptv.ui.LocalVideo
import es.macxado.viniptv.ui.Root
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PHONE = "w411dp-h891dp-xhdpi"; private const val LAND = "w891dp-h411dp-land-xhdpi"; internal const val TABLET = "w1180dp-h800dp-land-hdpi"

/** Capturas de cada pantalla en app/build/capturas. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = PHONE, application = Application::class)
abstract class Shots {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()
    protected val app get() = ApplicationProvider.getApplicationContext<Application>()
    protected fun shot(name: String, m: AppModel, q: String = PHONE, glass: Boolean = false, ticks: Int = 40, act: AppModel.() -> Unit = {}) {
        RuntimeEnvironment.setQualifiers("+$q"); LocalClockStill = true
        if (glass) m.store.update { it.copy(theme = "glass") }
        m.act(); rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalVideo provides { _, mod, _ -> val b = remember { scene(960, 540, 4) }; Image(b.asImageBitmap(), null, mod, contentScale = ContentScale.Crop) }) { Root(m) } }
        repeat(ticks) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(8) }
        captureScreenRoboImage("build/capturas/$name.png")
    }
    protected fun AppModel.watch(i: Int = 7, full: Boolean = false, s: PState = PState.PLAYING, err: String = "") { val c = src.live!!.chans[i]
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { epg.want(c) }; pb.fake(Play(Mode.LIVE, src.playlist!!, c.n, c.l, src.liveUrls(src.playlist!!, c), "", channel = c), s, err = err); this.full = full }
    protected fun AppModel.halfway() { val it = kotlinx.coroutines.runBlocking { src.vodItems(MOVIE, "30") }; val s = kotlinx.coroutines.runBlocking { src.vodItems(SERIES, "50") }; val now = System.currentTimeMillis()
        store.updateUser { u -> u.copy(prog = mapOf("x5002" to Progress(2_520_000, 6_840_000, now, it = it[2]), "x5004" to Progress(5_000_000, 6_000_000, now - 1, it = it[4]), "e101" to Progress(0, 0, now - 9, true, SERIES, s[0], 1, 1), "e102" to Progress(1_200_000, 2_820_000, now, false, SERIES, s[0], 1, 2)), vfav = listOf(Fav(MOVIE, it[5]))) } }
}
class LiveShots : Shots() {
    @Test fun directo() = shot("01-directo", demoModel(app)) { watch() }
    @Test fun guia() = shot("02-guia", demoModel(app)) { watch(); store.update { it.copy(timeline = true) } }
    @Test fun directoCristal() = shot("03-directo-cristal", demoModel(app), glass = true) { watch() }
    @Test fun guiaCristal() = shot("04-guia-cristal", demoModel(app), glass = true) { watch(); store.update { it.copy(timeline = true) } }
    @Test fun sinCanal() = shot("05-sin-canal", demoModel(app))
    @Test fun favoritosVacio() = shot("06-favoritos-vacio", demoModel(app)) { gid = Source.FAV }
    @Test fun guia12h() = shot("17-guia-12h", demoModel(app)) { watch(); store.update { it.copy(timeline = true, h12 = true) } }
    @Test fun directo12h() = shot("18-directo-12h", demoModel(app)) { watch(); store.update { it.copy(h12 = true) } }
    @Test fun programa() = shot("07-programa", demoModel(app)) { watch(0); val c = src.live!!.chans[0]; showProgramme(c, epg.at(c, System.currentTimeMillis())!!) }
}
class WideShots : Shots() {
    @Test fun tablet() = shot("20-tablet-guia", demoModel(app), TABLET) { watch(); store.update { it.copy(timeline = true) } }
    @Test fun tabletFicha() = shot("21-tablet-ficha", demoModel(app), TABLET) { halfway(); pages += Page.Info(SERIES, kotlinx.coroutines.runBlocking { src.vodItems(SERIES, "50") }[0]) }
    @Test fun reproductor() = shot("22-reproductor", demoModel(app), LAND, ticks = 22) { watch(0, true) }
    @Test fun reproductorPeli() = shot("23-reproductor-peli", demoModel(app), LAND, ticks = 22) { val x = kotlinx.coroutines.runBlocking { src.vodItems(MOVIE, "30") }[0]; pb.fake(Play(Mode.VOD, src.playlist!!, x.n, x.l, listOf(Attempt("u")), "", vod = VodPlay(x.id, x.n, "2024 · Drama", MOVIE, x)), PState.PAUSED, 2_520_000, 6_840_000); full = true }
    @Test fun reproductorError() = shot("24-reproductor-error", demoModel(app), LAND, ticks = 22) { watch(0, true, PState.ERROR, "El servidor rechaza la reproducción (HTTP 403). Compruebe el límite de conexiones y el User-Agent") }
    @Test fun bienvenidaApaisada() = shot("25-bienvenida-tablet", demoModel(app, list = null), TABLET)
}
class LibraryShots : Shots() {
    @Test fun peliculas() = shot("08-peliculas", demoModel(app)) { halfway(); watch(); tab = Tab.MOVIES }
    @Test fun ficha() = shot("09-ficha", demoModel(app)) { halfway(); pages += Page.Info(MOVIE, kotlinx.coroutines.runBlocking { src.vodItems(MOVIE, "30") }[2]) }
    @Test fun serie() = shot("10-serie", demoModel(app)) { halfway(); pages += Page.Info(SERIES, kotlinx.coroutines.runBlocking { src.vodItems(SERIES, "50") }[0]) }
    /** La sinopsis de un episodio se corta en la lista: el botón la abre entera. */
    @Test fun sinopsisEpisodio() { val m = demoModel(app); shot("31-serie-sinopsis", m) { pages += Page.Info(SERIES, kotlinx.coroutines.runBlocking { src.vodItems(SERIES, "50") }[0]) }
        rule.onNode(hasScrollAction() and hasAnyDescendant(hasText("Reproducir", substring = true))).performScrollToNode(hasContentDescription("Sinopsis de", substring = true)); rule.onAllNodes(hasContentDescription("Sinopsis de", substring = true))[0].performClick()
        repeat(12) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(8) }
        org.junit.Assert.assertTrue(m.sheet!!.body.length > 20); captureScreenRoboImage("build/capturas/31-serie-sinopsis.png") }
    @Test fun buscar() = shot("11-buscar", demoModel(app)) { tab = Tab.SEARCH }
    /** La barra a medio cambio: lo que tapa la marca y lo que no, siempre legible. */
    @Test fun barraAMedias() { val m = demoModel(app); shot("29-barra-tmp", m) { tab = Tab.MOVIES }; val root = rule.onAllNodes(isRoot())[0]
        for (th in listOf("night", "graphite", "glass")) for (mode in listOf("dark", "light")) { rule.runOnUiThread { m.store.update { it.copy(theme = th, mode = mode) }; m.go(Tab.MOVIES) }; rule.mainClock.advanceTimeBy(1500)
            root.performTouchInput { down(Offset(width * .8f, height * .6f)) }; repeat(8) { root.performTouchInput { moveBy(Offset(-width * .06f, 0f)) }; rule.mainClock.advanceTimeBy(32) }; rule.mainClock.advanceTimeBy(300); captureScreenRoboImage("build/capturas/29-barra-$th-$mode.png"); root.performTouchInput { up() }; rule.mainClock.advanceTimeBy(900) } }
    /** Abrir un canal desde la búsqueda y volver: el texto, los resultados y la posición siguen ahí. */
    @Test fun buscarYVolver() { val m = demoModel(app); shot("29-buscar-canales", m) { tab = Tab.SEARCH }
        fun wait() = repeat(12) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(8) }
        val n = m.src.live!!.chans[7].n; rule.onNode(hasSetTextAction()).performTextInput(n); wait(); rule.onNode(hasText("Canales") and hasClickAction()).performClick(); wait()
        captureScreenRoboImage("build/capturas/29-buscar-canales.png"); rule.onAllNodes(hasText(n) and hasClickAction() and hasSetTextAction().not())[0].performClick(); m.pb.fake(m.pb.play!!, PState.PLAYING); wait(); org.junit.Assert.assertTrue(m.full)
        m.back(); wait(); rule.onNode(hasSetTextAction()).assertTextContains(n); org.junit.Assert.assertTrue(rule.onAllNodes(hasText(n) and hasClickAction()).fetchSemanticsNodes().size > 1); captureScreenRoboImage("build/capturas/30-buscar-vuelta.png") }
    @Test fun grupos() = shot("26-grupos", demoModel(app)) { hide(listOf(src.groups[1].id), true); store.updateUser { it.copy(pins = listOf(src.groups[2].id)) }; pages += Page.Groups(LIVE) }
    @Test fun arrastrarGrupo() { val m = demoModel(app); shot("28-grupos", m) { pages += Page.Groups(LIVE) }; val g = m.src.groups; val root = rule.onAllNodes(isRoot())[0]
        for (glass in listOf(false, true)) for (asa in listOf(true, false)) { rule.runOnUiThread { m.store.updateUser { it.copy(pins = emptyList()) }; m.store.update { it.copy(theme = if (glass) "glass" else "night") } }; repeat(12) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
            fun top(i: Int) = rule.onNodeWithText(g[i].n, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val row = top(0); val step = top(1).top - row.top
            root.performTouchInput { down(Offset(if (asa) width - 70f else row.left + 20, row.center.y)) }; rule.mainClock.advanceTimeBy(700)
            repeat(12) { root.performTouchInput { moveBy(Offset(0f, step * 2.2f / 12)) }; rule.mainClock.advanceTimeBy(48) }
            val tag = if (glass) "-cristal" else ""; captureScreenRoboImage("build/capturas/28-grupos-arrastrar$tag.png"); root.performTouchInput { up() }; rule.mainClock.advanceTimeBy(900)
            org.junit.Assert.assertEquals("cristal $glass, asa $asa", listOf(g[1].id, g[2].id, g[0].id), m.src.groups.take(3).map { it.id }); org.junit.Assert.assertTrue(m.store.user.hidden.isEmpty()); org.junit.Assert.assertNull(m.sheet) } }
    /** Con el dedo parado en el borde, la lista avanza sola hasta el final. */
    @Test fun arrastrarHastaElFinal() { val m = demoModel(app); shot("28-grupos-bajo", m, q = LAND) { pages += Page.Groups(LIVE) }; val g = m.src.groups.map { it.id }; val root = rule.onAllNodes(isRoot())[0]
        val row = rule.onNodeWithText(m.src.groups[0].n, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot; val end = root.fetchSemanticsNode().size.height - 20f; val right = rule.onAllNodesWithContentDescription("Opciones de", substring = true, useUnmergedTree = true)[0].fetchSemanticsNode().boundsInRoot.right + 40
        root.performTouchInput { down(Offset(right, row.center.y)) }; rule.mainClock.advanceTimeBy(100); repeat(6) { root.performTouchInput { moveBy(Offset(0f, (end - row.center.y) / 6)) }; rule.mainClock.advanceTimeBy(48) }; rule.mainClock.advanceTimeBy(4000)
        captureScreenRoboImage("build/capturas/28-grupos-final.png"); root.performTouchInput { up() }; rule.mainClock.advanceTimeBy(900); org.junit.Assert.assertEquals(g.drop(1) + g[0], m.src.groups.map { it.id }) }
    @Test fun buscarPorVoz() { val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH); val c = android.content.ComponentName("voz", "voz.Dictado"); val pm = org.robolectric.Shadows.shadowOf(app.packageManager)
        pm.addActivityIfNotPresent(c); pm.addIntentFilterForActivity(c, android.content.IntentFilter(i.action).apply { addCategory(android.content.Intent.CATEGORY_DEFAULT) })
        val m = demoModel(app); shot("30-buscar-voz", m) { tab = Tab.SEARCH }; rule.onNodeWithContentDescription("Buscar por voz").performClick(); rule.mainClock.advanceTimeBy(300)
        val a = org.robolectric.Shadows.shadowOf(rule.activity); val go = a.nextStartedActivityForResult; org.junit.Assert.assertEquals(i.action, go.intent.action)
        val name = m.src.live!!.chans[7].n; rule.runOnUiThread { a.receiveResult(go.intent, android.app.Activity.RESULT_OK, android.content.Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, arrayListOf(name))) }
        repeat(15) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(8) }; captureScreenRoboImage("build/capturas/30-buscar-voz-resultado.png"); rule.onNode(hasSetTextAction()).assertTextContains(name) }
    @Test fun gruposCristal() = shot("27-grupos-cristal", demoModel(app), glass = true) { pages += Page.Groups(MOVIE) }
    @Test fun fichaCristal() = shot("28-ficha-cristal", demoModel(app), glass = true) { pages += Page.Info(MOVIE, kotlinx.coroutines.runBlocking { src.vodItems(MOVIE, "30") }[1]) }
}
class SetupShots : Shots() {
    @Test fun bienvenida() = shot("12-bienvenida", demoModel(app, list = null))
    @Test fun alta() = shot("13-alta", demoModel(app, list = null)) { pages += Page.Form(Playlist("n", "xtream"), true) }
    @Test fun directoCuadricula() = shot("90-directo-cuadricula", demoModel(app)) { watch(); store.update { it.copy(vch = "grid") } }
    @Test fun directoCuadriculaCristal() = shot("91-directo-cuadricula-cristal", demoModel(app), glass = true) { watch(); store.update { it.copy(vch = "grid") } }
    @Test fun peliculasPequenas() = shot("92-peliculas-pequenas", demoModel(app)) { store.update { it.copy(vvod = "small") }; tab = Tab.MOVIES }
    @Test fun peliculasLista() = shot("93-peliculas-lista", demoModel(app)) { store.update { it.copy(vvod = "list") }; tab = Tab.MOVIES }
    @Test fun ajustes() = shot("14-ajustes", demoModel(app)) { tab = Tab.SETTINGS }
    @Test fun ajustesCristal() = shot("15-ajustes-cristal", demoModel(app), glass = true) { tab = Tab.SETTINGS }
    @Test fun perfiles() = shot("19-perfiles", demoModel(app)) { family(); choosing = true }
    @Test fun ajustesPerfiles() = shot("19b-ajustes-perfiles", demoModel(app), "w411dp-h1700dp-xhdpi") { family(); tab = Tab.SETTINGS }
    @Test fun problema() = shot("16-problema", demoModel(app, DemoNet(403)))
}

internal fun AppModel.family() { store.addProfile("Uxía"); store.addProfile("Peques") }
/** Deslizar pasa a la pestaña de al lado; en la fila de grupos, no. En su propia clase: detrás de las otras, el entorno de pruebas la hacía fallar. */
class SwipeShots : Shots() {
    @Test fun deslizar() { val m = demoModel(app); shot("32-deslizar", m) { tab = Tab.MOVIES }
        fun wait() = repeat(16) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(8) }
        fun swipe(y: Float, left: Boolean) { rule.onAllNodes(isRoot())[0].performTouchInput { val a = Offset(width * .8f, height * y); val b = Offset(width * .15f, height * y); if (left) swipe(a, b, 200) else swipe(b, a, 200) }; wait() }
        swipe(.6f, true); org.junit.Assert.assertEquals(Tab.SERIES, m.tab); swipe(.6f, true); org.junit.Assert.assertEquals(Tab.SEARCH, m.tab); swipe(.6f, true); org.junit.Assert.assertEquals(Tab.SETTINGS, m.tab)
        swipe(.6f, false); org.junit.Assert.assertEquals(Tab.SEARCH, m.tab); m.go(Tab.MOVIES); wait(); org.junit.Assert.assertEquals(Tab.MOVIES, m.tab)
        val y = rule.onNode(hasText("Estrenos") and hasClickAction()).fetchSemanticsNode().boundsInRoot.center.y / rule.onAllNodes(isRoot())[0].fetchSemanticsNode().size.height
        repeat(3) { swipe(y, true) }; org.junit.Assert.assertEquals(Tab.MOVIES, m.tab); captureScreenRoboImage("build/capturas/32-deslizar.png") }
}
