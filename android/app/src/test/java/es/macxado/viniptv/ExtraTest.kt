package es.macxado.viniptv

import android.app.Application
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.with
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** PIN, perfiles infantiles, bloqueos, TMDB y subtítulos, sin pantalla. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class)
class ExtraTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private fun AppModel.kidOf(vararg keys: String): String { val p = store.addProfile("Uxía"); store.update { it.copy(kids = it.kids + p.id).allowing(p.id, DEMO, keys.toList(), true) }; return p.id }

    @Test fun pin() { var t = 1_000_000L; val st = Store(java.io.File(app.cacheDir, "pin" + System.nanoTime()), kotlinx.coroutines.MainScope()); val g = Parental(st) { t }
        assertTrue("sin PIN todo está abierto", g.free("g/1")); g.set("1234"); g.word(" Fáro "); assertFalse(g.open); assertFalse("no se guarda a la vista", "1234" in st.settings.pin)
        assertFalse(g.enter("0000", "g/1")); assertTrue(g.enter("1234", "g/1")); assertTrue(g.free("g/1")); assertFalse("solo lo que se pidió", g.free("g/2")); g.leave(); assertFalse(g.free("g/1"))
        repeat(5) { assertFalse(g.enter("9999", "")) }; assertTrue(g.wait > 0); assertFalse("tras cinco fallos hay que esperar", g.enter("1234", "")); t += Parental.PAUSE; assertTrue(g.enter("1234", ""))
        st.update { it.copy(pinFor = 15) }; g.enter("1234", ""); assertTrue(g.open); t += 16 * 60_000; g.lock(); assertFalse(g.open)
        assertFalse(g.recover("mar")); assertTrue("sin mirar tildes ni mayúsculas", g.recover("FARO")); assertFalse(g.on) }

    @Test fun infantil() = runBlocking { val m = demoModel(app); val s = m.src; val kids = m.kidOf("13", "movie/30"); val me = m.store.settings.pid; m.guard.set("1234")
        m.profile(kids); until { m.src.live != null && m.busy == null }; assertTrue(m.kid)
        assertEquals("grupos: " + s.groups.map { it.id } + " ocultos: " + s.closedGroups(), setOf("13"), s.channels(Source.ALL).map { it.g }.toSet()); assertEquals(listOf("13"), s.shown(LIVE, s.groups).map { it.id }); assertEquals(setOf("30"), s.findable(MOVIE).map { it.g }.toSet()); assertTrue(s.findable(SERIES).isEmpty())
        val out = s.live!!.chans.first { it.g == "10" }; m.tune(out); assertNotEquals("no puede poner un canal de fuera", out.k, m.pb.play?.channel?.k)
        val drama = s.vodItems(MOVIE, null).first { it.g == "31" }; m.openInfo(MOVIE, drama.copy(g = "")); until { m.toast != null }; assertTrue("ni una ficha guardada sin su grupo", m.pages.isEmpty())
        m.profile(me); assertNotNull("salir pide el PIN", m.ask); assertEquals(kids, m.store.settings.pid); assertTrue(m.settingsShut)
        assertTrue(m.guard.enter("1234", m.ask!!.key)); m.ask!!.then(); assertEquals(me, m.store.settings.pid); assertFalse(m.kid); assertFalse(m.settingsShut) }

    @Test fun bloqueos() = runBlocking { val m = demoModel(app); val s = m.src; m.guard.set("1234"); val all = s.channels(Source.ALL).size; val c = s.live!!.chans.first { it.g == "11" }; val x = s.vodItems(MOVIE, "32")[0]
        m.store.update { it.locking(DEMO, listOf("g/11", "g/movie/32", "c/" + s.live!!.chans.first { it.g == "10" }.k), true) }
        assertTrue(s.channels(Source.ALL).size < all); assertTrue("cerrado, ni desde su grupo", s.channels("11").isEmpty()); assertTrue(s.findable(MOVIE).none { it.g == "32" })
        m.tune(c); assertNull(m.pb.play); assertNotNull(m.ask); m.guard.enter("1234", m.ask!!.key); m.ask!!.then(); m.ask = null; assertEquals(c.k, m.pb.play?.channel?.k)
        m.openInfo(MOVIE, x); until { m.ask != null }; assertTrue(m.pages.isEmpty()); m.ask = null
        m.guard.leave(); m.pickGid("11"); assertNotEquals("11", m.gid); m.guard.enter("1234", m.ask!!.key); m.ask!!.then(); m.ask = null; assertEquals("11", m.gid); assertTrue(s.channels("11").isNotEmpty())
        m.tab = Tab.MOVIES; assertTrue("al salir se vuelve a cerrar", s.channels("11").isEmpty()); assertEquals(Source.ALL, m.gid)
        val l = s.live!!.chans; val i = l.indexOfFirst { !s.free(it) }; assertTrue("al cambiar de canal se salta los bloqueados", s.free(m.nextFree(l, (i - 1 + l.size) % l.size, 1)!!)) }

    /** Los canales a la vista se calculan una sola vez, pero el PIN caduca con el reloj: nada avisa y aun así se tiene que cerrar. */
    @Test fun caducaElPin() = runBlocking { var t = 1_000_000L; val st = Store(java.io.File(app.cacheDir, "cad"), kotlinx.coroutines.MainScope()); val g = Parental(st, null) { t }; val s = Source(st, DemoNet(), g)
        val l = listOf(Channel("a", "A", g = "1", a = 2), Channel("b", "B", g = "2", a = 2), Channel("c", "C", g = "1")); s.use(Playlist("p", "xtream", "p"), LiveData(l, listOf(Group("1", "Uno"), Group("2", "Dos"))))
        fun ks(gid: String): String { return s.channels(gid).joinToString("") { it.k } }
        assertEquals("acb", ks(Source.ALL)); assertEquals("ab", ks(Source.PAST)); assertEquals("ac", ks("1")); assertTrue("no se vuelven a calcular", s.channels(Source.ALL) === s.channels(Source.ALL))
        g.set("1234"); st.update { it.locking("p", listOf("g/1"), true).copy(pinFor = 15) }; assertEquals("b", ks(Source.ALL)); assertEquals("b", ks(Source.PAST)); assertEquals("", ks("1")); assertEquals(setOf("1"), s.closedGroups())
        g.enter("1234", ""); assertEquals("acb", ks(Source.ALL)); assertEquals("ac", ks("1")); t += 15 * 60_000 + 1; assertEquals("b", ks(Source.ALL)); assertEquals("b", ks(Source.PAST)); assertEquals("", ks("1")); assertEquals(setOf("1"), s.closedGroups())
        g.enter("1234", "g/1"); t += 16 * 60_000; assertEquals("lo que se está viendo sigue abierto", "acb", ks(Source.ALL)); g.leave(); assertEquals("b", ks(Source.ALL))
        st.updateUser { it.copy(hidden = setOf("2")) }; assertEquals("", ks(Source.ALL)); assertEquals("b", ks("2")); st.updateUser { it.copy(hidden = emptySet()) }; g.drop(); assertEquals("acb", ks(Source.ALL)) }

    /** Quien aceptó el aviso del registro en una versión anterior no lo vuelve a ver; a quien no se le ha avisado, no se le da por avisado. */
    @Test fun avisoAlActualizar() { assertTrue(Settings(logTold = true).settled().logSaid); assertFalse(Settings().settled().logSaid); assertFalse(Settings(logTold = true, sendLog = false).settled().sendLog) }
    /** Vienen desactivados; quien ya usaba varios en este dispositivo los conserva y quien los quitó, también sigue sin ellos. */
    @Test fun perfilesDeSerie() { val two = listOf(Profile("p1", "Principal"), Profile("p2", "Uxía")); assertFalse(Settings().settled().people); assertTrue(Settings(profs = two).settled().many); assertFalse(Settings(profs = two, useProfs = false).settled().people); assertTrue(Settings(useProfs = true).settled().people)
        val m = demoModel(app); assertFalse(m.store.settings.people); m.store.addProfile("Uxía"); assertFalse("un perfil llegado de la cuenta no los activa", m.store.settings.many); m.useProfiles(true); assertTrue(m.store.settings.many) }
    @Test fun sinPerfiles() { val m = demoModel(app); val k = m.kidOf("13"); val me = m.store.settings.pid; m.store.useProfile(k); assertTrue(m.kid); m.useProfiles(false); assertEquals("pasa a uno que no es infantil", me, m.store.settings.pid); assertFalse(m.store.settings.many) }

    @Test fun borrarYRenombrar() { val m = demoModel(app); val k = m.kidOf("13"); m.store.update { it.locking(DEMO, listOf("g/11"), true) }; assertEquals(setOf("13"), m.store.settings.allowed(k, DEMO)); m.store.dropProfile(k); assertTrue(m.store.settings.allow.isEmpty() && m.store.settings.kids.isEmpty()); runBlocking { m.store.removePlaylist(DEMO) }; assertTrue(m.store.settings.locks.isEmpty()) }

    @Test fun titulos() { assertEquals("El hoyo" to "2019", bareTitle("ES: El hoyo (2019) [4K]")); assertEquals("1917" to "2019", bareTitle("1917 (2019)")); assertEquals("Verano del 89" to "", bareTitle("Verano del 89")); assertEquals(titleKey("Spider-Man: Lejos de casa"), titleKey("Spider Man Lejos de Casa (2019)")); assertEquals("Blade Runner 2049" to "2017", bareTitle("Blade Runner 2049 - 2017"))
        val f = Finder(listOf(VodItem("1", "Dune (1984)"), VodItem("2", "Dune (2021) 4K"), VodItem("3", "Verano del 89"))); assertEquals("2", f.find(TmTitle("Dune", "", "2021"))?.id); assertNull(f.find(TmTitle("Dune", "", "2000"))); assertEquals("sin año en la lista se acepta", "3", f.find(TmTitle("Verano del 89", "", "2015"))?.id) }

    @Test fun ficha() = runBlocking { val net = DemoNet(); val m = demoModel(app, net); val x = m.src.vodItems(MOVIE, null).first { it.n == "El relojero" }; assertNull("sin clave no se pregunta", m.extra.of(MOVIE, x)); assertTrue(net.asked.none { "tmdb" in it.first })
        m.store.update { it.copy(tmdb = "clave", omdb = "otra", osub = "mas") }; val i = m.extra.of(MOVIE, x)!!; assertEquals("8,1", i.im); assertEquals("91%", i.rt); assertEquals("en español si lo hay", "eseseseseses", i.yt); assertEquals("Iria Lago", i.dir); assertEquals(8, i.cast.size)
        val n = net.asked.size; m.extra.of(MOVIE, x); assertEquals("lo sabido no se vuelve a pedir", n, net.asked.size); assertTrue("fuera no sale nada de la lista", net.asked.filter { "tmdb" in it.first || "omdb" in it.first }.none { "ejemplo.invalid" in it.first })
        val d = m.src.detail(MOVIE, x).with(i); assertTrue("manda lo del proveedor", d.plot.startsWith("Cuando")); assertEquals("Sinopsis de TMDB.", Detail().with(i).plot)
        val l = m.extra.forYou(MOVIE); assertEquals("Top 10 de hoy", l[0].title); assertEquals(10, l[0].items.size); assertTrue(l[0].items.none { "nadie" in it.n })
        assertEquals(3, m.extra.with(i.cast[0]).size)
        val s = m.extra.subs(MOVIE, x, 0, 0); assertEquals("primero en español y los más bajados", listOf(3L, 2L, 1L), s.map { it.id }); val t = m.extra.sub(s[0]); assertEquals("¿Quién anda ahí?", t[0].text); assertEquals(2, t[1].text.lines().size)
        assertEquals("", m.extra.check(0, "x")); net.keys = false; assertTrue(m.extra.check(0, "x").startsWith("El servicio no acepta")) }

    @Test fun subtitulos() { val s = NetSub("v", SubHit(1, "es", "x", 1, false, false), listOf(SubLine(1000, 2000, "uno"), SubLine(1500, 2500, "dos"), SubLine(4000, 5000, "tres"))); assertEquals("", s.at(500)); assertEquals("uno", s.at(1200)); assertEquals("uno\ndos", s.at(1700)); assertEquals("dos", s.at(2200)); assertEquals("", s.at(3000)); s.shift = 500; assertEquals("tres", s.at(5400)) }
    @Test fun registroSinClaves() { Log.add("x", Exception("https://api.themoviedb.org/3/a?language=es&api_key=secreta1 y https://www.omdbapi.com/?apikey=secreta2&i=1")); assertTrue(Log.all().none { "secreta" in it }) }

    /** Lo nuevo viaja por la cuenta, y un dispositivo recién actualizado no pisa con vacíos lo que ya hay. */
    @Test fun claves() { val a = Settings(tmdb = "k", pin = "s.h", pinFor = 15, pinSet = true); assertEquals(a, Sync.EXTRA.fold(Settings()) { s, k -> s.withAj(k, a.aj(k)!!) }); assertEquals(JsonPrimitive(""), Settings().aj("tmdb")) }
}
class ExtraShots : Shots() {
    private fun AppModel.keys() = store.update { it.copy(tmdb = "clave", omdb = "otra", osub = "mas") }
    private fun AppModel.film(i: Int = 2) = runBlocking { src.vodItems(MOVIE, null) }.first { it.n == DemoNet.FILMS[i] }
    @Test fun pin() = shot("a1-pin", demoModel(app)) { watch(); guard.set("1234"); store.update { it.locking(DEMO, listOf("g/11"), true) }; pickGid("11") }
    @Test fun pinNuevo() = shot("a2-pin-nuevo", demoModel(app), glass = true) { tab = Tab.SETTINGS; newPin() }
    @Test fun pinApaisado() = shot("a2-pin-apaisado", demoModel(app), "w891dp-h411dp-land-xhdpi") { guard.set("1234"); watch(); full = true; openSettings() }
    @Test fun bloqueado() = shot("a3-bloqueado", demoModel(app)) { watch(); guard.set("1234"); store.update { it.locking(DEMO, listOf("g/11", "c/" + src.live!!.chans[2].k), true).copy(vch = "list") } }
    @Test fun ajustes() = shot("a4-ajustes-parental", demoModel(app), "w411dp-h1100dp-xhdpi") { family(); guard.set("1234"); store.update { it.copy(kids = setOf(it.profs[1].id)).locking(DEMO, listOf("g/11"), true) }; tab = Tab.SETTINGS; pages += Page.Set(Part.PARENTAL) }
    @Test fun ajustesCerrados() = shot("a5-ajustes-cerrados", demoModel(app)) { family(); guard.set("1234"); store.update { it.copy(kids = setOf(it.pid)) }; tab = Tab.SETTINGS; ask = null }
    @Test fun infantil() = shot("a6-elegir-grupos", demoModel(app)) { family(); val p = store.settings.profs[1].id; store.update { it.copy(kids = setOf(p)).allowing(p, DEMO, listOf("13", "14"), true) }; pages += Page.Groups(LIVE, p) }
    @Test fun claves() = shot("a7-claves", demoModel(app)) { keys(); pages += Page.Keys }
    @Test fun paraTi() = shot("a8-para-ti", demoModel(app)) { keys(); halfway(); tab = Tab.MOVIES }
    @Test fun paraTiTablet() = shot("a8-para-ti-tablet", demoModel(app), TABLET, glass = true) { keys(); halfway(); tab = Tab.MOVIES }
    @Test fun ficha() = shot("a9-ficha", demoModel(app), "w411dp-h1100dp-xhdpi") { keys(); openInfo(MOVIE, film()) }
    @Test fun fichaTablet() = shot("a9-ficha-tablet", demoModel(app), TABLET) { keys(); openInfo(MOVIE, film()) }
    @Test fun reparto() = shot("b1-actor", demoModel(app)) { keys(); pages += Page.Cast(Person(70, "Marta Souto", "Marta", "https://x/poster/1.jpg")) }
    @Test fun subtitulos() = shot("b2-subtitulos", demoModel(app), "w891dp-h411dp-land-xhdpi", ticks = 60) { keys(); val x = film(); pb.fake(Play(Mode.VOD, src.playlist!!, x.n, "", listOf(Attempt("u")), "", vod = VodPlay(x.id, x.n, "2012 · Drama", MOVIE, x)), PState.PLAYING, 2_520_000, 6_840_000); full = true; netSub = NetSub(x.id, SubHit(1, "es", "x", 1, false, false), readSrt(DemoNet.SRT)) }
    @Test fun quien() = shot("b3-quien", demoModel(app)) { family(); guard.set("1234"); store.update { it.copy(shut = setOf(it.pid)) }; choosing = true }
}
class ExtraTvTest : TvBase() {
    private val U = android.view.KeyEvent.KEYCODE_DPAD_UP
    private val D = android.view.KeyEvent.KEYCODE_DPAD_DOWN; private val R = android.view.KeyEvent.KEYCODE_DPAD_RIGHT; private val OK = android.view.KeyEvent.KEYCODE_DPAD_CENTER; private val L = android.view.KeyEvent.KEYCODE_DPAD_LEFT
    /** El PIN con las cifras del mando y también eligiendo en pantalla. */
    @Test fun pin() { open { watch(); guard.set("1255"); store.update { it.locking(DEMO, listOf("g/11"), true) } }; keys(L); snap("c1-tv-grupos-candado"); keys(D, D, D, D, D, OK); idle(); assertNotNull(m.ask); snap("c2-tv-pin")
        keys(android.view.KeyEvent.KEYCODE_1, android.view.KeyEvent.KEYCODE_2, OK, OK); idle(12); assertNull("se acepta", m.ask); assertEquals("11", m.gid) }
    @Test fun ajustesCerrados() { open { guard.set("1234"); store.update { it.copy(pinSet = true) }; tab = Tab.SETTINGS }; idle(12); assertNotNull(m.ask); back(); idle(); m.ask = null; idle(); snap("c3-tv-ajustes-cerrados") }
    @Test fun paraTi() { open { store.update { it.copy(tmdb = "k", omdb = "k") }; halfway(); tab = Tab.MOVIES }; idle(20); snap("c4-tv-para-ti"); fun top(t: String) = rule.onAllNodesWithText(t)[0].getUnclippedBoundsInRoot().top.value
        keys(D, R); snap("c5-tv-para-ti-foco"); assertTrue("la cabecera sigue entera", top("Continuar viendo") > 50f); keys(D); snap("c5-tv-para-ti-abajo"); keys(U, U); idle(12); assertTrue("al volver arriba, también", top("Continuar viendo") > 50f); keys(D, R)
        keys(OK); idle(20); assertTrue(m.pages.last() is Page.Info); snap("c6-tv-ficha"); val y = top("Reproducir"); assertTrue("se ve desde la carátula", y > 230f); keys(D, D); snap("c7-tv-ficha-reparto"); keys(U, U); idle(12); assertEquals(y, top("Reproducir"), 1f) }
    @Test fun claves() { open { store.update { it.copy(tmdb = "k") }; pages += Page.Keys }; snap("c8-tv-claves") }
}
