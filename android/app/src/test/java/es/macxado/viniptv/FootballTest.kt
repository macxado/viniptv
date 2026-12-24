package es.macxado.viniptv

import android.view.KeyEvent
import androidx.compose.ui.test.*
import com.github.takahirom.roborazzi.captureScreenRoboImage
import es.macxado.viniptv.data.*
import es.macxado.viniptv.data.When
import es.macxado.viniptv.ui.*
import org.junit.Assert.*
import org.junit.Test

/** Fechas, lectura de ESPN y búsqueda de los partidos en la guía. */
class FootballDataTest {
    /** Encima de la tarjeta se escribe en blanco: el color de cualquier equipo tiene que dejar leerlo, y los dos lados tienen que distinguirse. */
    @Test fun colores() {
        fun f(v: Float): Double = if (v <= 0.04045f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        fun lum(c: androidx.compose.ui.graphics.Color): Double = 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
        val l = listOf("ffffff", "000000", "0000fa", "FFCD00", "99c5ea", "f42727", "091453", "00FFFF", "6C1D45", "ffff00", "F5F2DC", "1a1a1a", "007066", "", "zz"); fun t(a: String, b: String) = Team("1", "x", "x", "", a, b)
        for (a in l) for (b in l) { val (p, q) = kits(t(a, b), t(b, a)); for (c in listOf(p, q)) assertTrue("$a $b ${lum(c)}", 1.05 / (lum(c) + .05) >= 4.5); if (a.length == 6 && b.length == 6 && a != b && setOf(a, b) != setOf("000000", "1a1a1a") && setOf(a, b) != setOf("ffffff", "F5F2DC")) { val (x, y) = kits(t(a, b), t(a, b)); assertNotEquals("$a $b", x, y) } } }
    private fun t(s: String) = java.time.Instant.parse(s).toEpochMilli()
    @Test fun fechas() { for (s in listOf("2026-12-24T20:00:00Z", "2024-02-29T23:59:00Z", "2027-01-01T00:00:00Z", "2027-03-01T05:30:00Z")) assertEquals(t(s), Espn.date(s.take(16) + "Z"))
        var d = t("2023-12-30T12:00:00Z"); val f = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd").withZone(java.time.ZoneOffset.UTC); repeat(1200) { assertEquals(f.format(java.time.Instant.ofEpochMilli(d)), Espn.ymd(d)); d += 86_400_000 }
        // Un día en España son dos en Nueva York, también con el cambio de hora de por medio.
        assertEquals(listOf("20261223", "20261224"), Espn.span(t("2026-12-23T23:00:00Z"), t("2026-12-24T23:00:00Z"))); assertEquals(listOf("20260630", "20260701"), Espn.span(t("2026-06-30T22:00:00Z"), t("2026-07-01T22:00:00Z"))); assertEquals(0L, Espn.date("mañana")) }
    private val all = DemoFoot.list.map { DemoFoot.at(it) }.flatMap { Espn.span(it, it + 1) }.distinct().flatMap { d -> listOf("all", "esp.2").flatMap { Espn.matches(DemoFoot.reply(Espn.day(it, d))) } }.distinctBy { it.id }.associateBy { it.id }
    @Test fun partidos() { assertFalse("solo las competiciones de la tabla", "9" in all); assertEquals(8, all.size)
        val a = all["1"]!!; assertEquals(When.LIVE, a.state); assertEquals(2 to 1, a.score); assertEquals("67'", a.clock); assertEquals("LaLiga", a.comp.n); assertEquals(listOf("I. Couto", "S. Rial", "B. Lema (pen.)", "T. Neira"), a.goals.map { it.who }); assertTrue(a.goals[3].red); assertFalse(a.goals[1].home)
        assertNull("antes de empezar no hay marcador", all["2"]!!.score); assertEquals("Descanso", all["4"]!!.clock); assertEquals(4 to 2, all["5"]!!.pens); assertEquals("Penaltis", all["5"]!!.note); assertTrue(all["7"]!!.off)
        assertTrue(Espn.matches("{}").isEmpty()); assertTrue(Espn.matches("""{"events":[{"uid":"s:600~l:740~e:1"},{"x":1}]}""").isEmpty()) }
    @Test fun clasificacion() { val (_, l) = Espn.standings(DemoFoot.reply(Espn.table("esp.1"))).single(); assertEquals((1..12).toList(), l.map { it.rank }); assertEquals("Champions League", l[0].zone); assertEquals("Descenso", l.last().zone); assertEquals(0xFF7F84L, l.last().tint); assertNull(l[5].tint) }

    private fun team(n: String, s: String = n) = Team("$n!", n, s, "")
    private val kick = 1_800_000_000_000L; private fun game(a: Team, b: Team, c: String = "esp.1") = Match("m", COMPS.first { it.slug == c }, kick, a, b, When.NEXT)
    private fun ch(n: String, k: String = n) = Channel(k, n)
    private fun hits(x: Match, title: String, desc: String = "", from: Int = -5, len: Int = 120, name: String = "Canal 1") = Football.finder(listOf(x), listOf(ch(name)), { listOf(Programme(kick + from * 60_000L, kick + (from + len) * 60_000L, title, desc)) }, now = kick).isNotEmpty()
    /** Cómo escriben los partidos las guías de aquí. */
    @Test fun guia() { val rm = team("Real Madrid"); val fcb = team("Barcelona"); val atm = team("Atlético Madrid", "Atlético"); val ath = team("Athletic Club", "Athletic"); val rso = team("Real Sociedad", "R Sociedad"); val bet = team("Real Betis", "Betis"); val psg = team("Paris Saint-Germain", "PSG"); val inter = team("Internazionale", "Inter"); val mil = team("AC Milan", "Milan"); val city = team("Manchester City", "Man City"); val utd = team("Manchester United", "Man Utd")
        for ((x, l) in listOf(game(rm, fcb) to listOf("LaLiga EA Sports: Real Madrid - Barcelona", "Fútbol: R. Madrid-FC Barcelona", "Barça vs. Real Madrid", "LIGA J17 | REAL MADRID CF – F.C. BARCELONA"), game(atm, ath) to listOf("At. Madrid - Athletic", "Atlético de Madrid-Athletic Club", "Atleti - Ath. Bilbao"), game(rso, bet) to listOf("Real Sociedad - Real Betis", "La Real - Betis"),
            game(psg, inter, "uefa.champions") to listOf("Champions: PSG - Inter", "París Saint-Germain – Inter de Milán"), game(inter, mil, "ita.1") to listOf("Serie A: Inter - Milan"), game(city, utd, "eng.1") to listOf("Man. City v Man. United", "Manchester City - Manchester Utd"))) for (t in l) assertTrue(t, hits(x, t))
        val x = game(rm, fcb)
        for (t in listOf("Resumen: Real Madrid - Barcelona", "Real Madrid - Barcelona (repetición)", "Euroliga: Real Madrid - Barcelona", "Liga F: Real Madrid - Barcelona", "Real Madrid - Sevilla", "Previa Real Madrid - Barcelona", "Juvenil: Real Madrid - Barcelona")) assertFalse(t, hits(x, t))
        assertFalse("«Inter» no es «Internacional»", hits(game(inter, mil, "ita.1"), "Copa Internacional: Milan")); assertFalse("otra hora", hits(x, "Real Madrid - Barcelona", from = 200)); assertFalse("dura muy poco", hits(x, "Real Madrid - Barcelona", len = 30)); assertTrue("la previa va dentro", hits(x, "Real Madrid - Barcelona", from = -60, len = 180))
        assertTrue(hits(x, "LaLiga", "Jornada 17. Real Madrid - Barcelona.")); assertFalse("una tertulia que nombra a los dos", hits(x, "Tertulia", "El Barcelona ficha y el Real Madrid responde."))
        val w = game(team("Real Madrid Femenino"), team("Barcelona Femenino"), "esp.w.1"); assertTrue(hits(w, "Liga F: Real Madrid - Barcelona")); assertTrue(hits(w, "Fútbol femenino", "Real Madrid - Barcelona")); assertFalse(hits(w, "LaLiga: Real Madrid - Barcelona")) }
    /** Dos canales con el mismo nombre en países distintos no son copias; y una copia con guía propia responde por sí misma. */
    @Test fun copias() { val x = game(team("Fulham"), team("Brighton & Hove Albion", "Brighton")); val yes = Programme(kick, kick + 7_200_000, "Fulham x Brighton"); val no = Programme(kick, kick + 7_200_000, "Tottenham - Bournemouth")
        val l = listOf(ch("PT | DAZN 2", "p"), ch("PT | DAZN 2 HD", "q"), ch("DAZN 2", "e"), ch("ES: DAZN 2 HD", "f"), ch("PT | DAZN 2 SD", "r")); fun find(g: Map<String, Programme>) = Football.finder(listOf(x), l, { listOfNotNull(g[it.k]) }, now = kick)["m"].orEmpty().map { it.ch.k }.sorted()
        assertEquals(listOf("p", "q"), find(mapOf("p" to yes, "r" to no))); assertEquals(listOf("e", "f"), find(mapOf("e" to yes))) }
    @Test fun orden() { val x = game(team("Real Madrid"), team("Barcelona")); val l = listOf(ch("UK: Sky Sport", "a"), ch("ES: DAZN 1 SD", "b"), ch("ES: DAZN 1 FHD", "c"), ch("Real Madrid vs Barcelona 21:00", "d"), ch("Cine", "e")); val p = listOf(Programme(kick, kick + 7_200_000, "Real Madrid - Barcelona"))
        fun find(pick: Map<String, String> = emptyMap(), fav: Set<String> = emptySet()) = Football.finder(listOf(x), l, { if (it.k in "ab") p else emptyList() }, pick, fav, now = kick)["m"].orEmpty().map { it.ch.k }
        assertEquals("primero los de aquí y los de más calidad; la copia sin guía también cuenta", listOf("c", "b", "d", "a"), find()); assertEquals("b", find(fav = setOf("b"))[0]); assertEquals(listOf("e", "c"), find(mapOf("m" to "e")).take(2)); assertTrue(Football.finder(listOf(x), l, { emptyList() }, mapOf("m" to "ya no está"), now = kick + 90_000_000).isEmpty()) }
}

/** Cuándo se avisa de un partido. */
class BellTest {
    private val min = 60_000L; private val now = System.currentTimeMillis(); private val dir = java.io.File.createTempFile("bell", "").apply { delete() }
    private class Plan : Net { var on = true; val plan = HashMap<String, List<Match>>(); override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (java.io.InputStream) -> T): T = throw NetError("no")
        override suspend fun ask(url: String, headers: Map<String, String>, body: String?): String { if (!on) throw NetError("Sin conexión"); val f = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(java.time.ZoneOffset.UTC)
            return plan[url.substringAfter("/teams/").substringBefore('/')].orEmpty().joinToString(",", """{"events":[""", "]}") { x -> """{"id":"${x.id}","date":"${f.format(java.time.Instant.ofEpochMilli(x.at))}","league":{"id":"${x.comp.id}"},"competitions":[{"timeValid":${x.timed},"status":{"type":{"state":"pre","name":"STATUS_${if (x.off) "POSTPONED" else "SCHEDULED"}"}},"competitors":[{"homeAway":"home","team":{"id":"${x.home.id}","displayName":"${x.home.n}"}},{"homeAway":"away","team":{"id":"${x.away.id}","displayName":"${x.away.n}"}}]}]}""" } } }
    private val net = Plan(); private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined); private fun bell() = Bell(dir, net, null, scope)
    private fun t(i: String) = Team(i, "Equipo $i", "Equipo $i", ""); private fun x(id: String, inMin: Int, h: String = "1", v: String = "2", c: String = "esp.1", timed: Boolean = true, note: String = "") = Match(id, COMPS.first { it.slug == c }, (now + inMin * min) / 1000 * 1000, t(h), t(v), When.NEXT, timed = timed, note = note)
    private fun cfg(teams: String, lead: Int = 0, kick: Boolean = true, hide: String = "", on: Boolean = true) = Settings(football = on, teams = teams, kick = kick, kickMin = lead, noComps = hide)
    private fun go(f: suspend () -> Unit) = kotlinx.coroutines.runBlocking { f() }

    @Test fun equipos() { val b = bell(); net.plan["1"] = listOf(x("a", 60), x("b", 3000), x("sin hora", 500, timed = false), x("aplazado", 400, note = "Aplazado")); net.plan["7"] = listOf(x("c", 90, "8", "7", "uefa.champions")); b.follow(cfg("1,7", 15)); go { b.refresh() }
        assertEquals(listOf("a", "c", "b"), b.coming(now).map { it.id }); assertEquals(x("a", 60).at - 15 * min, b.next(now)); assertTrue(b.due(now).isEmpty())
        val at = x("a", 46).at; assertEquals(listOf("a"), b.ring(at).map { it.id }); assertTrue("una sola vez", b.ring(at + min).isEmpty()); assertEquals("se guarda", b.d, bell().d); assertEquals(x("c", 90).at - 15 * min, bell().next(at + min))
        b.follow(cfg("1,7", 15, hide = "uefa.champions")); assertEquals("una liga oculta no avisa", listOf("a", "b"), b.coming(now).map { it.id }); b.follow(cfg("1", 15, on = false)); assertNull("sin la sección, nada", b.next(now)); assertFalse(b.wants); b.follow(cfg("1", kick = false)); assertFalse(b.wants) }
    @Test fun sueltos() { val b = bell(); val s = x("s", 120, "5", "6"); assertFalse(b.has(s)); b.set(s, true, "DAZN 1"); assertTrue(b.has(s) && b.wants); assertEquals("DAZN 1", b.coming(now)[0].ch); b.set(s, false); assertFalse(b.has(s) || b.wants)
        net.plan["1"] = listOf(x("a", 60)); b.follow(cfg("1")); go { b.refresh() }; val a = x("a", 60); assertTrue(b.has(a)); b.set(a, false); assertFalse("se puede callar uno de mis equipos", b.has(a)); assertNull(b.next(now)); go { b.refresh() }; assertFalse(b.has(a)); b.set(a, true); assertTrue(b.has(a)); assertTrue("sin duplicarlo", b.d.hand.isEmpty()); b.drop(b.coming(now)[0]); assertFalse(b.has(a)) }
    /** Cambia la hora, se aplaza o no hay conexión. */
    @Test fun cambios() { val b = bell(); net.plan["1"] = listOf(x("a", 60)); b.follow(cfg("1")); go { b.refresh() }; b.set(x("s", 50, "5", "6"), true)
        net.on = false; go { assertFalse(b.refresh()) }; assertEquals("sin red se conserva lo sabido", 2, b.coming(now).size); net.on = true
        net.plan["1"] = listOf(x("a", 200)); net.plan["5"] = listOf(x("s", 300, "5", "6")); go { assertTrue(b.refresh()) }; assertEquals(x("a", 200).at, b.next(now))
        b.learn(listOf(x("a", 100), x("s", 300, "5", "6", note = "Aplazado"))); assertEquals(listOf("a"), b.coming(now).map { it.id }); assertEquals(x("a", 100).at, b.next(now))
        assertEquals("avisado, y luego lo mueven: se avisa otra vez", 1, b.ring(x("a", 100).at).size); b.learn(listOf(x("a", 180))); assertEquals(1, b.ring(x("a", 180).at).size) }
    @Test fun horas() { val b = bell(); b.follow(cfg("", 60, kick = false)); b.set(x("s", 20), true); assertEquals("la hora de antes ya pasó: se avisa al empezar", x("s", 20).at, b.next(now)); assertTrue(b.due(now).isEmpty())
        assertTrue("con el dispositivo apagado media hora ya no sirve", b.due(x("s", 20).at + 30 * min).isEmpty()); assertEquals(1, b.due(x("s", 20).at + 10 * min).size)
        val k = b.coming(now)[0].copy(ch = "La 1"); assertEquals("Empieza a las ${time(k.at)} en La 1", Bell.text(k, now)); assertEquals("Empieza ahora en La 1", Bell.text(k, k.at)); assertEquals("Ha empezado a las ${time(k.at)}", Bell.text(k.copy(ch = ""), k.at + 9 * min)) }
}

private fun footModel(app: android.app.Application) = demoModel(app, DemoNet().apply { foot = true }).apply { store.update { it.copy(football = true) } }
/** Avanza el reloj de Compose y el del sistema: la guía usa los dos. */
private fun Shots.step() { rule.mainClock.advanceTimeBy(200); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)) }

class FootballPhoneTest : Shots() {
    private fun wait(n: Int = 10) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    private fun go(n: String, w: String = PHONE, a: AppModel.() -> Unit = {}): AppModel { val m = footModel(app); shot("tmp-$n", m, w) { a(); tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.on.size >= 3 }; wait(); captureScreenRoboImage("build/capturas/$n.png"); return m }
    @Test fun movil() { val m = go("f1-futbol"); assertEquals(setOf("1", "2", "4"), m.foot.on.keys); assertEquals("Costa Deportes", m.foot.on["1"]!![0].ch.n)
        rule.onNodeWithText("Ribeira").performClick(); wait(); assertEquals("Costa CF 2–1 Ribeira", m.sheet?.title); captureScreenRoboImage("build/capturas/f2-partido.png"); assertEquals("Ver en Costa Deportes", m.sheet!!.options[0].label)
        val o = m.sheet!!.options.first { it.label == "Seguir: Ribeira" }; rule.runOnUiThread { m.sheet = null; o.act() }; wait(); assertEquals(setOf("101"), m.foot.teams); rule.onNodeWithText("Mis equipos").performClick(); wait(); captureScreenRoboImage("build/capturas/f3-mis-equipos.png")
        rule.onAllNodesWithContentDescription("Ver en Costa Deportes")[0].performClick(); wait(); assertEquals("Costa Deportes", m.pb.play?.name); assertTrue(m.full) }
    @Test fun cristal() { go("f4-futbol-cristal") { store.update { it.copy(theme = "glass", teams = "100,103") } } }
    @Test fun claro() { go("f5-futbol-claro") { store.update { it.copy(mode = "light") } } }
    @Test fun tablet() { go("f6-futbol-tablet", "w1280dp-h800dp-land-xhdpi") }
    @Test fun tabla() { val m = footModel(app); shot("f7-clasificacion", m, PHONE) { pages += Page.Table(COMPS[0]) } ; until { step(); rule.onAllNodesWithText("PJ").fetchSemanticsNodes().isNotEmpty() }; wait(); captureScreenRoboImage("build/capturas/f7-clasificacion.png")
        rule.onNode(hasText("Champions League") and hasClickAction()).performClick(); until { step(); m.foot.table == "uefa.champions" && rule.onAllNodesWithText("PJ").fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { m.back(); m.tab = Tab.FOOTBALL }; wait(); rule.onNodeWithText("Clasificación").performClick(); wait(); assertEquals("se abre la última vista", "uefa.champions", (m.pages.last() as Page.Table).comp.slug) }
    @Test fun elegir() { val m = go("f8-elegir"); val x = m.foot.list!!.first { it.id == "3" }; assertNull(m.foot.on["3"]); val c = m.foot.sports()[1]; rule.runOnUiThread { m.foot.pick(x, c) }; wait(); assertEquals(c.k, m.foot.on["3"]!![0].ch.k); assertEquals(c.k, m.foot.picked(x)); rule.runOnUiThread { m.foot.pick(x, null) }; assertNull(m.foot.picked(x)) }
    /** Sin partidos ese día, se ofrece el próximo que tenga; aquí no hay más. */
    @Test fun proximo() { val m = go("f9-tmp"); rule.runOnUiThread { m.foot.day = 5 }; until { step(); m.foot.list?.isEmpty() == true }; wait(); captureScreenRoboImage("build/capturas/f9-sin-partidos.png"); rule.runOnUiThread { m.foot.day = 0; m.later { m.foot.ahead() } }; until { step(); m.foot.day == 1 } }
    /** Viene desactivada: quien la quiera la activa. */
    @Test fun sinSeccion() { val m = demoModel(app); assertFalse(Tab.FOOTBALL in m.tabs); assertFalse(m.bell.wants); m.store.update { it.copy(football = true) }; assertTrue(Tab.FOOTBALL in m.tabs) }
}
class FootballTvTest : TvBase() {
    private fun go(a: AppModel.() -> Unit = {}) { m = footModel(app); m.store.update { it.copy(tv = "on") }; shot("tv-tmp", m, TV, ticks = 25) { a(); tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.on.size >= 3 }; idle(12) }
    /** El foco empieza en el primer partido, OK lo pone y al volver sigue en él. */
    @Test fun tele() { go(); snap("f10-tv-futbol"); assertEquals("1", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_RIGHT); assertEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertTrue(m.full); assertEquals(m.foot.on["4"]!![0].ch.n, m.pb.play?.name)
        rule.runOnUiThread { m.back() }; idle(20); assertFalse(m.full); assertEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_DOWN); snap("f11-tv-futbol-abajo"); assertNotEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertNotNull(m.sheet); snap("f12-tv-partido") }
    @Test fun dias() { go { store.update { it.copy(theme = "glass", teams = "100") } }; keys(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP); snap("f13-tv-dias"); keys(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER); idle(20); assertEquals(1, m.foot.day); snap("f14-tv-manana") }
    @Test fun tabla() { go(); rule.runOnUiThread { m.pages += Page.Table(COMPS[0]) }; until { step(); rule.onAllNodesWithText("PJ").fetchSemanticsNodes().isNotEmpty() }; idle(); keys(KeyEvent.KEYCODE_DPAD_DOWN); snap("f15-tv-clasificacion") }
}

/** Equipos, ligas y avisos: todo se elige en Ajustes › Fútbol. */
class FootballSettingsTest : Shots() {
    private fun wait(n: Int = 10) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    private fun snap(n: String) { wait(); captureScreenRoboImage("build/capturas/$n.png") }
    private fun go(n: String, w: String = PHONE, a: AppModel.() -> Unit) = footModel(app).also { shot("tmp-$n", it, w) { a() } }
    @Test fun ajustes() { val m = go("g1") { tab = Tab.SETTINGS; pages += Page.Set(Part.FOOTBALL); store.update { it.copy(teams = "100,103", kick = true, noComps = "usa.1,mex.1") } }; until { wait(1); m.bell.d.seen > 0 }; snap("g1-ajustes-futbol"); assertEquals(1, m.bell.coming().size)
        rule.onNodeWithText("Próximos avisos").performClick(); snap("g2-avisos"); assertEquals("Real Fisterra – Atlético Marea", m.sheet!!.options[0].label); val o = m.sheet!!.options[0]; rule.runOnUiThread { o.act(); m.sheet!!.options[0].act() }; assertTrue(m.bell.coming().isEmpty())
        rule.runOnUiThread { m.sheet = null }; wait(); rule.onNodeWithText("Sección de fútbol").performClick(); wait(); rule.onNodeWithText("Mis equipos").assertDoesNotExist(); assertFalse(Tab.FOOTBALL in m.tabs) }
    @Test fun equipos() { val m = go("g3") { pages += Page.Teams }; until { wait(1); rule.onAllNodesWithText("Costa CF").fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithText("Costa CF").performClick(); wait(); assertEquals(setOf("100"), m.foot.teams); assertEquals(listOf("Costa CF"), m.foot.followed.map { it.n }); snap("g3-equipos")
        rule.onNode(hasSetTextAction()).performTextInput("dep"); until { step(); rule.onAllNodesWithText("Deportivo Bruma").fetchSemanticsNodes().isNotEmpty() }; snap("g4-equipos-buscar"); rule.onNodeWithText("Deportivo Bruma").performClick(); wait(); assertEquals(setOf("100", "104"), m.foot.teams)
        rule.onNode(hasSetTextAction()).performTextReplacement("zzz"); until { step(); rule.onAllNodesWithText("Sin resultados").fetchSemanticsNodes().isNotEmpty() } }
    /** Los que ya se seguían sin saber su nombre se preguntan. */
    @Test fun mios() { val m = go("g5") { store.update { it.copy(teams = "102") }; pages += Page.Teams }; until { wait(1); rule.onAllNodesWithText("Real Fisterra").fetchSemanticsNodes().isNotEmpty() }; rule.onNodeWithText("Real Fisterra").performClick(); snap("g5-equipos-mios"); assertTrue(m.foot.teams.isEmpty()); rule.onNodeWithText("Real Fisterra").assertExists() }
    @Test fun ligas() { val m = go("g6") { pages += Page.Comps }; rule.onNodeWithText("LaLiga").performClick(); snap("g6-ligas"); assertEquals(setOf("esp.1"), m.foot.hidden); rule.runOnUiThread { m.pages.clear(); m.tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.list != null }; assertTrue(m.foot.list!!.isNotEmpty() && m.foot.list!!.none { it.comp.slug == "esp.1" })
        rule.runOnUiThread { m.foot.show(COMPS, false) }; until { step(); m.foot.list?.isEmpty() == true }; snap("g7-ninguna"); rule.onNodeWithText("Elegir ligas").performClick(); wait(); assertEquals(Page.Comps, m.pages.last()); rule.onNodeWithText("Todas").performClick(); wait(); assertTrue(m.foot.hidden.isEmpty()) }
    /** Desde el partido: avisar, y tocar el aviso lo abre. */
    @Test fun avisarme() { val m = go("g8") { tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.on.size >= 3 }; wait(); val x = m.foot.list!!.first { it.id == "2" }; rule.onNodeWithText("Real Fisterra").performClick(); wait(); val o = m.sheet!!.options.first { it.label == "Avisarme" }; captureScreenRoboImage("build/capturas/g8-avisarme.png"); rule.runOnUiThread { m.sheet = null; o.act() }; assertTrue(m.bell.has(x)); snap("g9-con-aviso")
        assertTrue("con el canal", m.bell.coming()[0].ch.isNotEmpty()); val am = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.AlarmManager::class.java)); assertEquals(x.at, am.scheduledAlarms.single().triggerAtMs)
        rule.runOnUiThread { m.tab = Tab.LIVE; m.openMatch(x.id, x.at) }; until(20_000) { step(); m.sheet != null }; assertEquals("Real Fisterra – Atlético Marea", m.sheet!!.title); assertNull(m.wantMatch)
        rule.runOnUiThread { m.sheet = null; m.bell.set(x, false) }; assertTrue(am.scheduledAlarms.isEmpty()) }
}
/** Con la app de verdad, no la de las capturas. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class) @org.robolectric.annotation.Config(sdk = [35], application = App::class)
class BellAlarmTest {
    /** El aviso del sistema, sin que la app esté abierta. */
    @Test fun alarma() { val a = androidx.test.core.app.ApplicationProvider.getApplicationContext<App>(); val x = Match("77", COMPS[0], System.currentTimeMillis() + 3_000, Team("1", "Costa CF", "Costa CF", ""), Team("2", "Ribeira", "Ribeira", ""), When.NEXT); a.bell.set(x, true, "Costa Deportes"); es.macxado.viniptv.sys.KickReceiver().onReceive(a, android.content.Intent(es.macxado.viniptv.sys.Ringer.RING))
        val n = org.robolectric.Shadows.shadowOf(a.getSystemService(android.app.NotificationManager::class.java)).allNotifications.single(); assertEquals("Costa CF – Ribeira", n.extras.getString("android.title")); assertEquals("Empieza ahora en Costa Deportes", n.extras.getString("android.text")); assertEquals("partidos", n.channelId)
        assertTrue(a.getSystemService(android.app.job.JobScheduler::class.java).allPendingJobs.single().isPersisted) }
}
class FootballSettingsTvTest : TvBase() {
    private fun go(a: AppModel.() -> Unit) { m = footModel(app); m.store.update { it.copy(tv = "on") }; shot("tv-tmp", m, TV, ticks = 25) { a() } }
    @Test fun ajustes() { go { part = Part.FOOTBALL; tab = Tab.SETTINGS; store.update { it.copy(teams = "100", kick = true) } }; keys(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN); snap("g10-tv-ajustes"); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertEquals(Page.Teams, m.pages.lastOrNull()) }
    @Test fun equipos() { go { pages += Page.Teams }; until { idle(1); rule.onAllNodesWithText("Costa CF").fetchSemanticsNodes().isNotEmpty() }; keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN); snap("g11-tv-equipos"); keys(KeyEvent.KEYCODE_DPAD_CENTER); assertEquals(1, m.foot.teams.size); snap("g12-tv-equipos-seguido") }
    @Test fun ligas() { go { pages += Page.Comps }; keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER); snap("g13-tv-ligas"); assertEquals(1, m.foot.hidden.size) }
    /** Con la app a la vista, el aviso es suyo: en una TV los del sistema no se ven. */
    @Test fun empieza() { go { watch(0, full = true) }; val k = Kick("2", DemoFoot.at(DemoFoot.list[1]), "Real Fisterra", "Atlético Marea", ch = "Costa Deportes"); rule.runOnUiThread { m.kickoff(listOf(k)) }; idle(); snap("g14-tv-empieza"); assertEquals("Ver el partido", m.sheet!!.options[0].label)
        keys(KeyEvent.KEYCODE_DPAD_CENTER); until(20_000) { step(); m.sheet?.options?.any { it.label == "Quitar el aviso" || it.label == "Avisarme" } == true }; assertFalse(m.full); assertEquals(Tab.FOOTBALL, m.tab); snap("g15-tv-empieza-partido") }
}

/** Cambiar de lista desde el logo. */
private fun AppModel.lists(name: Boolean = true, theme: String = "night") = store.update { val c = it.playlists.first(); it.copy(active = c.id, theme = theme, listName = name, playlists = listOf(c, c.copy(id = "z1", name = "Casa de la playa"))) }
class ListPhoneTest : Shots() {
    private fun wait(n: Int = 10) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    @Test fun movil() { val m = demoModel(app); shot("l1-lista-movil", m, PHONE) { lists() }; rule.onNodeWithText("Casa").performClick(); wait(); assertEquals("Cambiar de lista", m.sheet?.title); captureScreenRoboImage("build/capturas/l2-lista-panel.png"); assertTrue(m.sheet!!.options[0].on)
        val o = m.sheet!!.options; rule.runOnUiThread { m.sheet = null; m.tab = Tab.MOVIES; o[1].act() }; until { m.busy == null && m.src.playlist?.id == "z1" }; wait(); assertEquals("se sigue en la misma sección", Tab.MOVIES, m.tab); captureScreenRoboImage("build/capturas/l3-lista-peliculas.png")
        rule.runOnUiThread { o.last().act() }; wait(); assertEquals(Tab.SETTINGS, m.tab); assertEquals(Page.Set(Part.LISTS), m.pages.lastOrNull()) }
    /** En Fútbol no se cambia de lista. */
    @Test fun futbol() { val m = footModel(app); shot("l8-lista-futbol", m, PHONE) { lists(); tab = Tab.FOOTBALL }; rule.onAllNodesWithText("Casa").assertCountEquals(0); rule.onAllNodesWithText("Fútbol")[0].assertHasNoClickAction() }
    @Test fun una() { val m = demoModel(app); shot("l4-lista-una", m, PHONE) { store.update { it.copy(listName = true) } }; rule.onAllNodesWithText("Casa").assertCountEquals(0); assertFalse(m.lists) }
    @Test fun limpio() { shot("l5-lista-limpio", demoModel(app), PHONE) { lists(false) } }
    @Test fun tablet() { shot("l6-lista-tablet", demoModel(app), "w1280dp-h800dp-land-xhdpi") { lists(); watch(0) } }
    @Test fun infantil() { val m = demoModel(app); shot("l7-lista-infantil", m, PHONE) { lists(); store.update { it.copy(pin = "x.y", kids = setOf("p1"), useProfs = true) } }; rule.runOnUiThread { m.pickList() }; assertNull(m.sheet); assertEquals("Para cambiar de lista.", m.ask?.why) }
}
class ListTvTest : TvBase() {
    @Test fun tele() { open { lists(theme = "glass"); watch(0) }; keys(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP); snap("l10-tv-lista"); keys(KeyEvent.KEYCODE_DPAD_UP); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertEquals("Cambiar de lista", m.sheet?.title); snap("l11-tv-lista-panel")
        keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER); until { m.busy == null && m.src.playlist?.id == "z1" }; idle(20); assertEquals(Tab.LIVE, m.tab); snap("l12-tv-lista-cambiada") }
    @Test fun una() { open { store.update { it.copy(listName = true) }; watch(0) }; keys(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertNull(m.sheet) }
}
