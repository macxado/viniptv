package es.macxado.viniptv

import androidx.compose.runtime.CompositionLocalProvider
import android.view.KeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.github.takahirom.roborazzi.captureScreenRoboImage
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

internal const val TV = "w960dp-h540dp-land-television-xhdpi"

/** Interfaz de tele: capturas y recorridos con las flechas del mando. */
abstract class TvBase : Shots() {
    protected fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() } }
    protected lateinit var m: AppModel
    protected fun idle(n: Int = 6) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    /** Como en una TV de verdad: sin pantalla táctil y diciendo que es una TV. Con eso, Compose desplaza las listas de otra manera. */
    @org.junit.Before fun esTele() { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(false); org.robolectric.Shadows.shadowOf(app.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK, true) }
    protected fun open(list: Playlist? = demoList(), act: AppModel.() -> Unit = {}) { m = demoModel(app, list = list); m.store.update { it.copy(tv = "on") }; shot("tv-tmp", m, TV, ticks = 25, act = act) }
    protected fun keys(vararg k: Int) = k.map { Key(it) }.forEach { x -> val r = rule.onAllNodes(isRoot()); r[r.fetchSemanticsNodes().size - 1].performKeyInput { pressKey(x) }; idle() }
    protected fun snap(n: String) { idle(12); captureScreenRoboImage("build/capturas/$n.png") }
}
private const val U = KeyEvent.KEYCODE_DPAD_UP; private const val D = KeyEvent.KEYCODE_DPAD_DOWN; private const val L = KeyEvent.KEYCODE_DPAD_LEFT; private const val R = KeyEvent.KEYCODE_DPAD_RIGHT; private const val OK = KeyEvent.KEYCODE_DPAD_CENTER

class TvLiveTest : TvBase() {
    @Test fun guia() { open { watch() }; snap("30-tv-guia"); keys(D, R, R); snap("31-tv-guia-programa"); keys(OK); assertNotNull(m.sheet); snap("32-tv-panel-programa") }
    /** Del panel de grupos a un programa y vuelta, solo con las flechas y OK. */
    @Test fun carta() { open { watch(0); store.update { it.copy(vca = "grid") } }; keys(L, D, D, D, OK); assertTrue(m.pages.last() is Page.Carta); assertEquals(Source.ALL, m.gid); snap("79-tv-carta"); val g = m.pages.last() as Page.Carta
        keys(D, D); assertEquals("11", g.cat); keys(R, R); val k = g.last; assertNotEquals("", k); snap("86-tv-carta-canal"); keys(L); assertEquals("11", g.cat); keys(R); assertEquals(k, g.last); keys(OK); idle(12)
        val p = m.pages.last() as Page.Past; assertEquals(k, p.ch.k); snap("80-tv-anteriores"); keys(D); assertEquals(1, p.back); keys(R, D, D); assertTrue(p.last > 0); snap("81-tv-anteriores-ayer"); val at = p.last
        keys(OK); assertEquals(Mode.ARCHIVE, m.pb.play?.mode); val a = m.pb.play!!.prog!!; assertEquals(at, a.start); m.pb.fake(m.pb.play!!, PState.PLAYING, 600_000, 1_800_000); idle(); keys(D); snap("82-tv-anteriores-reproductor"); assertTrue(m.nextProgramme()); assertTrue(m.pb.play!!.prog!!.start >= a.end - 60_000)
        rule.runOnUiThread { m.back() }; idle(12); assertSame(p, m.pages.last()); snap("83-tv-anteriores-vuelta"); keys(D, U); assertEquals(at, p.last)
        rule.runOnUiThread { m.back() }; idle(12); assertSame(g, m.pages.last()); keys(OK); idle(12); assertEquals(k, (m.pages.last() as Page.Past).ch.k)
        rule.runOnUiThread { m.back(); m.back() }; idle(); assertTrue(m.pages.isEmpty()) }
    /** Mantener OK abre las opciones y soltarlo no elige ninguna; la siguiente pulsación sí. */
    @Test fun mantenerOk() { fun key(a: Int, rep: Int = 0) { val r = rule.onAllNodes(isRoot()); val t = android.os.SystemClock.uptimeMillis(); r[r.fetchSemanticsNodes().size - 1].performKeyPress(androidx.compose.ui.input.key.KeyEvent(KeyEvent(t, t, a, OK, rep))) }
        open { store.update { it.copy(vca = "list") }; openCarta() }; keys(R, D); rule.onAllNodes(isRoot())[0].performKeyInput { keyDown(Key(OK)); advanceEventTime(900) }; idle(); assertNotNull("mantener abre las opciones", m.sheet); snap("65-tv-carta-opciones")
        key(KeyEvent.ACTION_DOWN, 3); idle(); key(KeyEvent.ACTION_UP); idle(); assertNotNull("soltar no elige", m.sheet); assertTrue(m.pages.last() is Page.Carta); keys(OK); assertNull(m.sheet); assertTrue(m.pages.last() is Page.Past) }
    /** El logo se ve igual enfocado y se adapta al modo claro. */
    @Test fun logosFoco() { open { store.update { it.copy(vca = "grid") }; openCarta() }; keys(R, R, R); assertEquals("Galaxia Docs 4", m.src.byKey[(m.pages.last() as Page.Carta).last]!!.n); snap("65-tv-logo-foco"); rule.runOnUiThread { m.store.update { it.copy(mode = "light") } }; snap("66-tv-logo-claro") }
    /** Sin elegir vista, la de directo; al cambiarla, el foco sigue en el mismo canal. */
    @Test fun cartaVista() { open { openCarta() }; assertEquals("list", m.caView(true)); val g = m.pages.last() as Page.Carta; keys(R, D, D); val k = g.last; assertNotEquals("", k); snap("89-tv-carta-lista")
        for (v in listOf("grid", "list")) { rule.runOnUiThread { m.chooseCaView() }; idle(6); rule.runOnUiThread { val o = m.sheet!!.options[if (v == "grid") 2 else 1]; m.sheet = null; o.act() }; idle(12); assertEquals(v, m.caView(true)); assertEquals(k, g.last)
            keys(OK); idle(12); assertEquals(k, (m.pages.last() as Page.Past).ch.k); rule.runOnUiThread { m.back() }; idle(12) } }
    @Test fun descargas() { open { saved(); pages += Page.Downloads }; idle(8); snap("84-tv-descargas"); keys(D, D, OK); assertNotNull(m.sheet); snap("85-tv-descargas-opciones") }
    @Test fun grupos() { open { watch(2) }; keys(L); snap("33-tv-grupos"); keys(D, D, D, D, OK); assertEquals("10", m.gid); keys(L, L); snap("34-tv-menu") }
    /** Del panel de grupos al menú principal y vuelta: el fondo sigue desenfocado y los grupos esperan donde estaban. */
    @Test fun entreMenus() { open { store.update { it.copy(theme = "glass") }; watch(2) }; keys(L); snap("33-tv-grupos-cristal"); keys(D)
        rule.onAllNodes(isRoot())[0].performKeyInput { pressKey(Key(L)) }
        repeat(6) { rule.mainClock.advanceTimeBy(48); captureScreenRoboImage("build/capturas/33-tv-entre-menus-$it.png") }
        idle(); snap("34-tv-menu-cristal"); rule.onNodeWithText("Ajustes").assertExists(); keys(R); idle(); rule.onNodeWithText("Recientes").assertExists(); snap("33-tv-grupos-vuelta"); val g = m.gid; keys(D); assertEquals("solo se movió el foco", g, m.gid); keys(R); assertNotEquals("la derecha elige el grupo", g, m.gid) }
    @Test fun sinDesenfoque() { open { store.update { it.copy(theme = "glass", blur = false) }; watch(2) }; keys(L); snap("33-tv-grupos-sin-desenfoque"); keys(L); snap("34-tv-menu-sin-desenfoque") }
    @Test fun guiaCristal() { open { store.update { it.copy(theme = "glass") }; watch() }; keys(D); snap("35-tv-guia-cristal") }
    @Test fun reloj12() { open { store.update { it.copy(h12 = true) }; watch() }; keys(R, R); snap("38-tv-guia-12h"); m.full = true; idle(); keys(OK); snap("46-tv-reproductor-12h") }
    @Test fun canalNuevo() { open(); val c = m.zap[2]; keys(D, D, OK); assertEquals(c.k, m.pb.play?.channel?.k) }
    @Test fun numero() { open(); keys(KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2); snap("36-tv-numero"); idle(20); assertEquals(12, m.pb.play?.channel?.num) }
    @Test fun salir() { open { watch() }; assertNull(m.sheet); m.tab = Tab.LIVE; keys(L, L); back(); idle(); assertEquals("¿Salir de VINIPTV?", m.sheet?.title); snap("37-tv-salir") }
}
class TvPlayerTest : TvBase() {
    @Test fun mandos() { open { watch(0, true) }; snap("40-tv-reproductor"); keys(OK); snap("41-tv-reproductor-mandos"); keys(R, R, OK); assertFalse("«Lista» abre el panel", m.sheet != null) }
    @Test fun lista() { open { watch(3, true) }; keys(L); snap("42-tv-lista"); val c = m.zap[m.zap.indexOfFirst { it.k == m.pb.play!!.channel!!.k } + 1]; keys(D, OK); assertEquals(c.k, m.pb.play?.channel?.k) }
    @Test fun canalSiguiente() { open { watch(3, true) }; val c = m.zap[m.zap.indexOfFirst { it.k == m.pb.play!!.channel!!.k } + 2]; keys(U, U); idle(); idle(6); assertEquals(c.k, m.pb.play?.channel?.k) }
    @Test fun error() { open { watch(0, true, PState.ERROR, "El servidor no encuentra esta emisión") }; snap("43-tv-error") }
    @Test fun pelicula() { open { val x = runBlocking { src.vodItems(MOVIE, "30") }[0]; pb.fake(Play(Mode.VOD, src.playlist!!, x.n, x.l, listOf(Attempt("u")), "", vod = VodPlay(x.id, x.n, "2024 · Drama", MOVIE, x)), PState.PAUSED, 2_520_000, 6_840_000); full = true }; keys(R, R); snap("44-tv-pelicula"); keys(D); snap("45-tv-pelicula-mandos") }
}
class TvLibraryTest : TvBase() {
    @Test fun vistaLista() { open { watch(); store.update { it.copy(vch = "list") } }; val c = m.zap[m.zap.indexOfFirst { it.k == m.pb.play!!.channel!!.k } + 1]; keys(D); snap("94-tv-lista-canales"); keys(OK); assertEquals(c.k, m.pb.play!!.channel!!.k) }
    /** Cinco columnas: abajo salta cinco canales; izquierda en la primera columna abre los grupos. */
    @Test fun vistaCuadricula() { open { store.update { it.copy(vch = "grid") } }; keys(D, R, R); snap("95-tv-cuadricula"); keys(OK); assertEquals(m.zap[7].k, m.pb.play!!.channel!!.k); keys(L, L, L); snap("96-tv-cuadricula-grupos"); keys(R, D, D, D, D, D, D); snap("97-tv-cuadricula-abajo") }
    @Test fun peliculasLista() { open { store.update { it.copy(vvod = "list") }; tab = Tab.MOVIES }; keys(D, D); snap("98-tv-peliculas-lista"); keys(OK); assertTrue(m.pages.last() is Page.Info) }
    @Test fun peliculasPequenas() { open { store.update { it.copy(vvod = "small", theme = "glass") }; tab = Tab.MOVIES }; keys(D); snap("99-tv-peliculas-pequenas") }
    @Test fun peliculas() { open { halfway(); tab = Tab.MOVIES }; snap("50-tv-peliculas"); val y = rule.onNodeWithText("Continuar viendo").getUnclippedBoundsInRoot().top; keys(D, R); snap("51-tv-peliculas-foco"); assertEquals("cabe todo: no se mueve", y, rule.onNodeWithText("Continuar viendo").getUnclippedBoundsInRoot().top); keys(OK); assertTrue(m.pages.last() is Page.Info); snap("52-tv-ficha") }
    /** Como en Directo: izquierda abre las categorías y otra vez izquierda, el menú; al volver de él, siguen abiertas. */
    @Test fun categorias() { open { store.update { it.copy(theme = "glass") }; tab = Tab.MOVIES }; idle(12)
        val cats = runBlocking { m.src.vodCats(MOVIE) }; keys(L); idle(); snap("47-tv-categorias"); keys(D, OK); idle(12); assertTrue(m.pages.isEmpty()); snap("48-tv-categoria-elegida")
        val want = runBlocking { m.src.vodItems(MOVIE, cats[1].id) }[0]; keys(OK); assertEquals("el foco pasa al primer título", want.id, (m.pages.last() as Page.Info).item.id); back(); idle(12)
        keys(L); idle(); keys(L); idle(); snap("49-tv-categorias-menu"); keys(R); idle(); snap("49-tv-categorias-vuelta"); keys(U, U, OK); idle(); assertEquals("Descargas", Page.Downloads, m.pages.last()); back(); idle(12)
        keys(L, U, U, U, U, OK); idle(12); keys(L); idle(); snap("49-tv-categorias-favoritos"); assertTrue(m.pages.isEmpty()); back(); idle(); back(); idle(); assertNotNull("en el menú, Atrás pregunta si salir", m.sheet) }
    @Test fun categoriasSeries() { open { tab = Tab.SERIES }; idle(12); keys(L); idle()
        val n = m.src.shown(SERIES, runBlocking { m.src.vodCats(SERIES) }).size; rule.onAllNodes(isRoot())[0].performKeyInput { keyDown(Key(OK)); advanceEventTime(900); keyUp(Key(OK)) }; idle(); assertNotNull(m.sheet); assertEquals("Gestionar grupos", m.sheet!!.options[0].label)
        m.sheet!!.options.first { it.label.startsWith("Ocultar") }.act(); m.sheet = null; idle(12); assertEquals(n - 1, m.src.shown(SERIES, runBlocking { m.src.vodCats(SERIES) }).size) }
    /** Una sinopsis larga se corta en la ficha y se abre entera con el mando. */
    @Test fun sinopsisLarga() { open { pages += Page.Info(MOVIE, runBlocking { src.vodItems(MOVIE, null) }.first { it.id.endsWith("5006") }) }; idle(10); snap("59-tv-sinopsis"); keys(D, OK); idle(); assertTrue(m.sheet!!.body.length > 500); snap("59-tv-sinopsis-abierta") }
    @Test fun serie() { open { halfway(); pages += Page.Info(SERIES, runBlocking { src.vodItems(SERIES, "50") }[0]) }; keys(R, D, D); snap("53-tv-serie") }
    @Test fun buscar() { open { tab = Tab.SEARCH }; snap("54-tv-buscar") }
    /** Desde la búsqueda a un canal y vuelta: sigue el texto, el foco cae en la misma fila y el canal no se queda sonando. */
    @Test fun buscarYVolver() { open { tab = Tab.SEARCH }; val c = m.src.live!!.chans[7]; rule.onNode(hasSetTextAction()).performTextInput(c.n); idle(12); snap("57-tv-buscar-resultados")
        val row = hasText(c.n) and hasClickAction() and hasSetTextAction().not(); rule.onAllNodes(row)[0].performClick(); m.pb.fake(m.pb.play!!, PState.PLAYING); idle(12); assertTrue(m.full); back(); idle(12)
        assertFalse(m.full); assertNull(m.pb.play); rule.onNode(hasSetTextAction()).assertTextContains(c.n); rule.onAllNodes(row)[0].assertIsFocused(); snap("58-tv-buscar-vuelta") }
    @Test fun moverGrupo() { open { pages += Page.Groups(LIVE) }; idle(8); val ids = m.src.groups.map { it.id }; keys(D, D); val hold = { rule.onAllNodes(isRoot())[0].performKeyInput { keyDown(Key(OK)); advanceEventTime(900); keyUp(Key(OK)) }; idle() }
        hold(); snap("57-tv-grupos-mover"); keys(D, D); assertEquals("no se guarda hasta soltar", ids, m.src.groups.map { it.id }); snap("57-tv-grupos-movido"); back(); idle(); assertEquals(ids, m.src.groups.map { it.id }); assertTrue(m.pages.isNotEmpty())
        hold(); keys(D, D, OK); assertEquals(listOf(ids[1], ids[2], ids[0]), m.src.groups.take(3).map { it.id }); assertTrue(m.store.user.hidden.isEmpty()); keys(U, OK); assertEquals("el foco sigue en el grupo movido", setOf(ids[2]), m.store.user.hidden); keys(R); assertNotNull(m.sheet); snap("57-tv-grupos-opciones"); m.sheet = null; idle(12)
        val now = m.src.groups.map { it.id }; hold(); keys(D, D, D, D, D, D, D); idle(12); snap("57-tv-grupos-final"); keys(OK); assertEquals(now.filter { it != now[1] } + now[1], m.src.groups.map { it.id }) }
    @Test fun grupos() { open { pages += Page.Groups(MOVIE) }; idle(8); snap("55-tv-grupos"); keys(D, D, D, OK); idle(); assertEquals(1, m.store.user.hidden.size); snap("56-tv-grupos-oculto") }
}
class TvSetupTest : TvBase() {
    @Test fun bienvenida() { open(null); snap("60-tv-bienvenida"); keys(OK); assertEquals("lo primero es iniciar sesión", Page.Link, m.pages.last()); back(); idle(); assertTrue(m.pages.isEmpty()); keys(D, D, OK); assertEquals("xtream", (m.pages.last() as Page.Form).list.type); snap("61-tv-alta")
        // Con el mando se recorre el formulario entero, también desde dentro de un campo.
        keys(D, D, D, D, OK); assertEquals("User-Agent", m.sheet?.title) }
    @Test fun ajustes() { open { tab = Tab.SETTINGS }; snap("62-tv-ajustes"); assertEquals(Part.LISTS, m.part); keys(D); assertEquals(Part.HOME, m.part); keys(D); assertEquals("al recorrer el menú se ve cada apartado", Part.LIVE, m.part); keys(R, D, D); snap("63-tv-ajustes-foco"); keys(OK); assertEquals("Vista de los canales", m.sheet?.title); snap("64-tv-panel"); m.sheet = null; idle(12)
        keys(L); keys(D); assertEquals("izquierda vuelve al mismo apartado", Part.VOD, m.part); keys(R, D); back(); idle(); keys(U); assertEquals("Atrás, también", Part.LIVE, m.part); keys(D, D, D, D, D, D, D, D, D, D); assertEquals(Part.ABOUT, m.part); snap("63-tv-ajustes-acerca") }
    /** Al volver de una página abierta desde un apartado, el menú sigue en él. */
    @Test fun ajustesVuelta() { open { tab = Tab.SETTINGS }; keys(D, D, D, R, D, D, OK); idle(); assertEquals(Page.Keys, m.pages.lastOrNull()); back(); idle(12); assertEquals(Part.VOD, m.part); keys(L); idle(); snap("63-tv-ajustes-menu"); keys(R); keys(D); assertEquals(Part.FOOTBALL, m.part) }
    @Test fun ajustesCristal() { open { store.update { it.copy(theme = "glass") }; part = Part.LOOK; tab = Tab.SETTINGS }; keys(R); snap("65-tv-ajustes-cristal") }
    @Test fun privacidad() { open { sheet = Sheet("Privacidad", listOf(Option("Cerrar", main = true) {}), body = es.macxado.viniptv.ui.PRIVACY) }; snap("70-tv-privacidad"); keys(OK); assertNull(m.sheet) }
    /** Unas novedades larguísimas: se leen enteras y los dos botones siguen a mano. */
    @Test fun textoLargo() { var hit = ""; open { sheet = Sheet("Versión nueva", listOf(Option("Instalar", main = true) { hit = "a" }, Option("Más tarde") { hit = "b" }), body = List(40) { "Línea $it de las novedades, con algo de texto." }.joinToString("\n")) }; snap("70-tv-texto-largo"); repeat(20) { keys(D); idle(6) }; snap("70-tv-texto-final"); keys(OK); assertNull(m.sheet); assertEquals("b", hit) }
    @Test fun novedades() { open { offer(release("Android TV")) }; snap("69-tv-novedades") }
    @Test fun perfilesFoto() { open { family(); store.savePhoto(store.settings.pid, FOTO); store.savePhoto(store.settings.profs[1].id, FOTO); choosing = true }; snap("67-tv-perfiles-foto"); keys(OK, L, L); snap("68-tv-menu-perfil-foto") }
    @Test fun perfiles() { open { family(); choosing = true }; snap("67-tv-perfiles"); keys(R, OK); assertEquals("Uxía", m.store.settings.profile.n); assertFalse(m.choosing); keys(L, L); snap("68-tv-menu-perfil"); keys(D, D, D, D, D, OK); idle(); assertTrue(m.choosing); back(); idle(); assertFalse(m.choosing) }
    @Test fun qr() { open(null) { pages += Page.Pair(null) }; Thread.sleep(300); snap("66-tv-qr") }
}
/** Aspecto en la tele. */
class LookTvTest : TvBase() {
    private fun look(t: String, m: String, c: String, a: AppModel.() -> Unit = {}) = open { store.update { it.copy(theme = t, mode = m, tint = c) }; watch(); a() }
    @Test fun guia() { look("glass", "dark", ""); keys(D); snap("80-tv-cristal"); keys(L); snap("81-tv-cristal-grupos"); keys(L); snap("82-tv-cristal-menu") }
    @Test fun temas() { look("graphite", "dark", ""); keys(D); snap("87-tv-grafito"); keys(L, L); snap("88-tv-grafito-menu") }
    @Test fun burdeos() { look("wine", "dark", ""); keys(D); snap("89-tv-burdeos") }
    @Test fun guiaClara() { look("night", "light", ""); keys(D); snap("83-tv-claro") }
    @Test fun cristalClaro() { look("glass", "light", "#2f74a8"); keys(D); snap("84-tv-cristal-claro"); keys(L, L); snap("85-tv-cristal-claro-menu") }
    @Test fun ajustes() { look("glass", "dark", "#1f8a8a") { tab = Tab.SETTINGS }; snap("86-tv-ajustes") }
}
