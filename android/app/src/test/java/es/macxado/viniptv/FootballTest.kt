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

    /* La ficha de un club */
    private val me = Team("100", "Costa CF", "Costa CF", "")
    @Test fun club() { val q = EspnClub.squad(DemoFoot.reply(EspnClub.roster("esp.1", "100"))); assertEquals("2026", q.year); assertEquals("2026-27", q.season); assertEquals(20, q.l.size); assertEquals(listOf(Role.GOAL, Role.GOAL, Role.BACK), q.l.take(3).map { it.role }); assertEquals("1", q.l[0].num); assertEquals(40, q.l[0]["saves"]); assertFalse("sin datos no son ceros", q.l.last { it.num == "20" }.known)
        val l = Espn.matches(DemoFoot.reply(EspnClub.games("100", "2026", false))); assertEquals(6, l.size); assertEquals(listOf(1, 0, 1, -1, 1, 1), l.map { it.result("100") }); assertEquals("en casa y fuera", listOf(1 to 3, 0 to 0, 1 to 1), l.take(3).map { it.score }); assertEquals(4 to 5, l[2].pens); assertEquals("100", l[0].away.id); assertEquals(-1, l[0].result(l[0].home.id))
        val f = figures(EspnClub.stats(DemoFoot.reply(EspnClub.stats("esp.1", "100", "2026")))).toMap(); assertEquals(listOf("Ataque", "Juego", "Defensa", "Disciplina"), f.keys.toList()); fun v(g: String, n: String) = f[g]!!.first { it.n == n }.let { "${it.v}|${it.note}" }
        assertEquals("31|1,8 por partido", v("Ataque", "Goles")); assertEquals("41,1 %|88 de 214", v("Ataque", "Tiros a puerta")); assertEquals("54,3 %|", v("Juego", "Posesión")); assertEquals("85 %|6.904 de 8.120", v("Juego", "Pases acertados")); assertEquals("3 de 4|", v("Ataque", "Penaltis marcados")); assertEquals("6|", v("Defensa", "Porterías a cero"))
        assertTrue(figures(emptyMap()).isEmpty()); assertTrue("antes de la primera jornada", figures(mapOf("appearances" to 0.0, "totalGoals" to 0.0)).isEmpty()); assertTrue(EspnClub.squad("{}").l.isEmpty()); assertNull(EspnClub.lineup("{}", "1")) }
    @Test fun buscador() { fun f(n: String): Found { return Found(Player(n, n, n, "", Role.MID, 0, "", "", null), me, false) }; assertEquals(listOf("Rodri", "Bruno Rodrigues", "Otro"), listOf(f("Otro"), f("Bruno Rodrigues"), f("Rodri")).best("rodri").map { it.who.n }); assertEquals("Lionel Messi", listOf(f("Bruno Gomes"), f("Lionel Messi")).best("mes")[0].who.n)
        val l = EspnClub.men(DemoFoot.reply(EspnClub.seek("pazos"))); assertEquals(listOf("Xoán Pazos" to true), l.map { it.who.n to it.women }); assertEquals("Cabo Vela", l[0].team.n); val (w, t) = EspnClub.whole(DemoFoot.reply(EspnClub.personOf("1110")), l[0].who); assertEquals("111", t); assertEquals("Pedro Souto", w.n); assertEquals("esp.1", Espn.homeOf(DemoFoot.reply(Espn.team("111")))!!.slug); assertNull(Espn.homeOf("{}")) }
    @Test fun jugador() { val c = EspnClub.career(DemoFoot.reply(EspnClub.careerOf("esp.1", "10")), "100"); assertEquals("primero, su club", listOf("LaLiga|", "Champions femenina|", "Liga de Naciones|España"), c.splits.map { "${it.n}|${it.team}" }); assertEquals(8, c.splits[0]["totalGoals"])
        assertEquals(5, c.last.size); assertTrue(c.last.zipWithNext().all { (a, b) -> a.at > b.at }); assertEquals(listOf(-1, 0, 0, 1, 1), c.last.map { it.res }); assertEquals("3–1", c.last[0].score); assertTrue(c.last[0].started); assertFalse(c.last[3].started); assertFalse(c.last[0].home); assertEquals(1, c.last[0]["totalGoals"])
        assertEquals("Desde 2024", EspnClub.years("2024 - ACTUAL")); assertEquals("2014–2022, 2024–2026", EspnClub.years("2014-2017, 2016-2018, 2019-2021, 2022-2022, 2024-2026")); assertEquals("2020–2021, desde 2026", EspnClub.years("2020-2021, 2026 - ACTUAL")); assertEquals("", EspnClub.years(""))
        val b = EspnClub.person(DemoFoot.reply(EspnClub.personOf("10"))); assertEquals("20 dic 1998", b.born); assertEquals("1,78 m", b.tall); assertEquals(4, EspnClub.past(DemoFoot.reply(EspnClub.pastOf("esp.1", "10"))).size)
        val f = figures(EspnClub.stats(DemoFoot.reply(EspnClub.numbers("esp.1", "10", "2026"))), Role.FRONT).toMap(); assertEquals(listOf("Ataque", "Juego", "Defensa", "Disciplina"), f.keys.toList()); assertEquals("Uno cada 165 minutos", f["Ataque"]!![0].note); assertTrue("lo que está a cero no se enseña", f["Defensa"]!!.none { it.n == "Intercepciones" })
        assertEquals("1 de 2", figures(EspnClub.stats(DemoFoot.reply(EspnClub.numbers("esp.1", "0", "2026"))), Role.GOAL).toMap()["Portería"]!!.last().v); assertTrue(EspnClub.career("{}", "1").last.isEmpty()); assertTrue(EspnClub.past("{}").isEmpty())
        val h = """{"teamHistory":[{"id":"1","displayName":"Francia","logo":"https://a/countries/500/fra.png","seasons":"2014-2017"},{"id":"2","displayName":"France U19","logo":"https://a/countries/500/fra.png","seasons":"2015-2016"},{"id":"3","displayName":"Costa CF","logo":"https://a/soccer/500/3.png","seasons":"2017-2017"}]}"""; assertEquals(listOf("Francia 2014–2017", "Francia sub-19 2015–2016", "Costa CF 2017"), EspnClub.past(h).map { it.team.n + " " + it.years })
        val names = listOf("LALIGA" to "LaLiga", "2026-27 LALIGA 2" to "LaLiga 2", "Segunda División de España" to "LaLiga 2", "Spanish Liga F" to "Liga F", "UEFA Champions League" to "Champions League", "UEFA Women's Champions League" to "Champions femenina", "FIFA Women's World Cup Qualifying - UEFA" to "Clasificación Mundial femenino", "2027 WWC Qual - UEFA" to "Clasificación Mundial femenino", "2026 FIFA World Cup" to "Mundial", "2026 International Friendly" to "Amistosos", "Liga Europa de la UEFA" to "Europa League", "2026-27 English Premier League" to "Premier League", "Liga Premier" to "Premier League", "Major League Soccer de EE.UU." to "MLS", "2026 U.S. Open Cup" to "US Open Cup", "Serie B de Italia" to "Serie B", "2026-27 Italian Serie A" to "Serie A", "Under-21 International Friendly" to "Amistosos sub-21", "Campeonato europeo sub-19" to "Eurocopa sub-19", "FIFA Intercontinental Cup" to "Intercontinental", "2026 Copa Chile" to "Copa Chile", "2027 AFCON Qualifying" to "Clasificación Copa África")
        for ((a, b) in names) assertEquals(b, EspnClub.career("""{"statistics":{"splits":[{"displayName":"$a","leagueSlug":"","teamId":"1","stats":[]}]}}""", "1").splits[0].n) }
    @Test fun fotos() { val ids = listOf("300", "301", "302", "303"); val f = Commons.files(DemoFoot.photo(Commons.find(ids + "x\"y"))); assertEquals(mapOf("300" to "Jugador n.º 300.jpg", "302" to "Jugador n.º 302.jpg", "303" to "Jugador n.º 303.jpg"), f)
        val p = Commons.photos(DemoFoot.photo(Commons.info(f.values.toList()))); assertEquals("sin autor no se usa", setOf("Jugador n.º 300.jpg", "Jugador n.º 302.jpg"), p.keys); p["Jugador n.º 300.jpg"]!!.let { assertEquals("https://x/poster/0.png", it.url); assertEquals("Ana & Uxía, CC BY-SA 4.0", it.by) }
        assertTrue(Commons.files("{}").isEmpty()); assertTrue(Commons.photos("{}").isEmpty()) }
    @Test fun alineaciones() { val a = EspnClub.lineup(DemoFoot.reply(EspnClub.match("9001")), "100")!!; assertEquals("4-2-3-1", a.form); assertEquals(listOf("1", "2,3,4,5", "6,7", "8,9,10", "11"), a.rows.map { r -> r.joinToString(",") { it.num } }); assertEquals(listOf("15", "16", "17"), a.came.map { it.num }.sorted()); assertEquals("Dário Nogueira", a.men.first { it.num == "15" }.swap); assertEquals("Couto", a.men.first { it.num == "1" }.short)
        assertNull("aún sin publicar", EspnClub.lineup(DemoFoot.reply(EspnClub.match("9002")), "100")); assertNull(EspnClub.lineup(DemoFoot.reply(EspnClub.match("9001")), "777"))
        // Como las manda ESPN con cada dibujo: por líneas y de izquierda a derecha.
        for ((form, want) in listOf("4-4-2" to "G/LB CD-L CD-R RB/LM CM-L CM-R RM/CF-L CF-R", "4-3-3" to "G/LB CD-L CD-R RB/LM CM RM/LF F RF", "3-5-2" to "G/CD-L CD CD-R/LM CM-L AM CM-R RM/CF-L CF-R", "5-3-2" to "G/LB CD-L CD CD-R RB/CM-L CM CM-R/CF-L CF-R", "3-4-3" to "G/CD-L CD CD-R/LM CM-L CM-R RM/CF-L F CF-R", "4-1-4-1" to "G/LB CD-L CD-R RB/DM/LM CM-L CM-R RM/F", "4-4-1-1" to "G/LB CD-L CD-R RB/LM CM-L CM-R RM/RCF/F", "4-5-1" to "G/LB CD-L CD-R RB/LM CM-L AM CM-R RM/F", "5-4-1" to "G/LB CD-L CD CD-R RB/LM CM-L CM-R RM/F", "" to "G/LB CD-L CD-R RB/LM CM RM/LF F RF")) {
            val l = want.split('/', ' ').reversed().map { Man(it, it, "", it, true, false, false, "", 0, false, false) }; assertEquals(form, want, Lineup(form, l).rows.joinToString("/") { r -> r.joinToString(" ") { it.pos } }) } }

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
    @Test fun porPerfil() { val b = bell(); fun s(pid: String, teams: String = "") = Settings(football = true, teams = teams, kick = true, pid = pid, profs = listOf(Profile("p1", "A", 0), Profile("p2", "B", 1)))
        b.follow(s("p1")); val x = x("s", 120, "5", "6"); b.set(x, true); b.follow(s("p2")); assertFalse(b.has(x)); assertEquals(listOf("s"), b.of("p1").hand.map { it.id }); b.set(x("t", 90, "8", "9"), true); b.follow(s("p1")); assertTrue(b.has(x)); assertEquals(listOf("s"), b.d.hand.map { it.id }); assertEquals(listOf("t"), b.of("p2").hand.map { it.id })
        assertEquals("se guarda", listOf("t"), bell().of("p2").hand.map { it.id }); b.follow(s("p1").copy(profs = listOf(Profile("p1", "A", 0)))); assertTrue("el perfil eliminado no deja nada", b.d.rest.isEmpty()) }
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
        rule.onNodeWithText("Ribeira").performClick(); wait(); assertEquals("Costa CF 2–1 Ribeira", m.sheet?.title); captureScreenRoboImage("build/capturas/f2-partido.png"); assertEquals("Ver el partido", m.sheet!!.options[0].label); assertTrue(m.sheet!!.options.any { it.label == "Costa Deportes" && it.art != null })
        val o = m.sheet!!.options.first { it.label == "Ribeira" }; assertEquals("Seguir", o.value); rule.runOnUiThread { m.sheet = null; o.act() }; wait(); assertEquals(setOf("101"), m.foot.teams); rule.onNodeWithText("Mis equipos").performClick(); wait(); captureScreenRoboImage("build/capturas/f3-mis-equipos.png")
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
    /** En directo, por jugar o terminado, con canal o sin él: todas las tarjetas miden lo mismo. */
    @Test fun mismaAltura() { go(); val seen = HashMap<String, Int>(); fun look() = m.foot.list!!.forEach { x -> rule.onAllNodes(hasContentDescription("${x.home.n}, ${x.away.n}. ")).fetchSemanticsNodes().forEach { seen[x.id] = it.size.height } }
        look(); repeat(8) { keys(KeyEvent.KEYCODE_DPAD_DOWN); look() }; val l = m.foot.list!!.filter { it.id in seen }; assertTrue("falta ver alguno terminado y alguno sin terminar", l.any { it.state == When.DONE } && l.any { it.state != When.DONE }); assertEquals("$seen", 1, seen.values.toSet().size) }
    @Test fun tele() { go(); snap("f10-tv-futbol"); assertEquals("1", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_RIGHT); assertEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertTrue(m.full); assertEquals(m.foot.on["4"]!![0].ch.n, m.pb.play?.name)
        rule.runOnUiThread { m.back() }; idle(20); assertFalse(m.full); assertEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_DOWN); snap("f11-tv-futbol-abajo"); assertNotEquals("4", m.foot.last); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertNotNull(m.sheet); snap("f12-tv-partido") }
    @Test fun dias() { go { store.update { it.copy(theme = "glass", teams = "100") } }; keys(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP); snap("f13-tv-dias"); keys(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER); idle(20); assertEquals(1, m.foot.day); snap("f14-tv-manana") }
    @Test fun tabla() { go(); rule.runOnUiThread { m.pages += Page.Table(COMPS[0]) }; until { step(); rule.onAllNodesWithText("PJ").fetchSemanticsNodes().isNotEmpty() }; idle(); keys(KeyEvent.KEYCODE_DPAD_DOWN); snap("f15-tv-clasificacion") }
}

/** La ficha de un club, desde la clasificación. */
class ClubTest : Shots() {
    private fun wait(n: Int = 12) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    private fun snap(n: String) { wait(); captureScreenRoboImage("build/capturas/$n.png") }
    private fun has(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun go(n: String, w: String = PHONE, a: AppModel.() -> Unit = {}): AppModel { val m = footModel(app); shot("tmp-$n", m, w) { a(); pages += Page.Table(COMPS[0]) }; until { step(); has("PJ") }; wait(); rule.onNodeWithText("Cabo Vela").performClick(); until { step(); has("Goleadores") || has("Últimos partidos") }; wait(); return m }
    private fun tab(t: String, then: String) { rule.onNode(hasText(t) and hasClickAction()).performScrollTo().performClick(); until { step(); has(then) } }
    @Test fun ficha() { val m = go("h0"); snap("h1-club-resumen"); val p = m.pages.last() as Page.Club; assertEquals("Cabo Vela", p.team.n); assertEquals(1, p.place!!.second.rank)
        tab("Alineación", "4-2-3-1"); snap("h2-club-alineacion"); tab("Plantilla", "Porteros"); snap("h3-club-plantilla"); rule.onNodeWithText("Brais Lema").performClick(); until { step(); has("Por competición") }; snap("h4-club-jugador"); val s = m.pages.last() as Page.Star; assertEquals("Brais Lema", s.who.n); val opened = { org.robolectric.Shadows.shadowOf(app).nextStartedActivity?.data.toString() }; opened(); rule.onNodeWithText("Ver en Transfermarkt").performScrollTo().performClick(); wait(); assertEquals("https://www.transfermarkt.es/schnellsuche/ergebnis/schnellsuche?query=Brais+Lema", opened()); rule.runOnUiThread { s.list.requestScrollToItem(99) }; snap("h15-club-jugador-abajo"); rule.onNodeWithText("Carrera").performClick(); until { step(); has("Toda su carrera") }; snap("h18-club-jugador-carrera"); rule.runOnUiThread { s.lifeList.requestScrollToItem(99) }; snap("h19-club-jugador-carrera-abajo"); rule.runOnUiThread { m.back() }; wait(); assertSame("vuelve al club", p, m.pages.last()); assertTrue(has("Porteros"))
        rule.runOnUiThread { p.tab = 3 }; until { step(); has("Resultados") }; snap("h5-club-partidos"); rule.runOnUiThread { p.tab = 4 }; until { step(); has("Ataque") }; snap("h6-club-estadisticas")
        rule.onNodeWithContentDescription("Seguir").performClick(); wait(); assertEquals(setOf("111"), m.foot.teams); rule.runOnUiThread { m.back() }; wait(); assertTrue("vuelve a la clasificación", has("PJ")) }
    @Test fun jugadores() { val m = go("h16") { store.update { it.copy(theme = "glass") } }; val p = m.pages.last() as Page.Club; fun open(n: String) { rule.runOnUiThread { while (m.pages.last() !== p) m.back(); m.pages += Page.Star(p.squad!!.l.first { it.n == n }, p) }; until { step(); has("Por competición") }; wait() }
        open("Iago Couto"); snap("h16-club-portero"); assertTrue(has("Paradas")); val x = p.squad!!.l.first { it.id !in p.faces }; open(x.n); snap("h17-club-sin-foto"); assertNull((m.pages.last() as Page.Star).photo) }
    /** Un amistoso de club no cuenta, la sub-19 va aparte y un cambio de equipo a mitad de temporada se reparte. */
    @Test fun carrera() { val id = "1110"; val l = EspnPast.parts(DemoFoot.reply(EspnPast.log(id))); assertEquals(11, l.size); assertTrue(l.none { it.slug == "club.friendly" }); val y = EspnPast.years(DemoFoot.reply(EspnPast.seasons("esp.1", id))); assertEquals(setOf(2022, 2023, 2024, 2025, 2026), y.keys); assertEquals(26, y[2026]!!["appearances"]); assertFalse("winPct" in y[2026]!!)
        val m = footModel(app); val h = kotlinx.coroutines.runBlocking { m.foot.history(Player(id, "Pedro Souto", "P. Souto", "11", Role.FRONT, 0, "", "", null), COMPS[0]) }
        assertEquals("22 de 2022, 17 y 17 de 2023, 24, 25 y 26, la Champions, la copa y la selección", 22 + 34 + 75 + 25 + 24 + 24 + 26, h.all["appearances"]); assertEquals(listOf("Cabo Vela|Desde 2024", "España|2014–2022, 2024–2026", "Galerna|2019–2024", "España sub-19|2017–2018"), h.teams.map { it.first.n + "|" + it.second }); assertEquals(listOf(141, 50, 39, 18), h.teams.map { it.first["appearances"] })
        assertEquals(listOf("2026-27 Cabo Vela 26", "2025-26 Cabo Vela 50", "2024-25 Cabo Vela 48", "2023-24 Cabo Vela 17", "2023-24 Galerna 17", "2022-23 Galerna 22"), h.seasons.map { "${it.n} ${it.team!!.n} ${it["appearances"]}" })
        assertEquals(listOf("LaLiga", "Mundial", "Champions League", "Copa del Atlántico", "Amistosos"), h.comps.map { it.n }); assertTrue(EspnPast.build(emptyList(), emptyList()).empty); assertTrue(EspnPast.parts("{}").isEmpty())
        val usa = EspnPast.build(listOf(Leg("usa.1", 2025, "7", mapOf("appearances" to 3)), Leg("concacaf.champions", 2026, "7", mapOf("appearances" to 1))), emptyList(), listOf(Team("7", "Faro FC", "Faro", ""))); assertEquals("año natural", listOf("2026", "2025"), usa.seasons.map { it.n }) }
    /** Desde Fútbol, sin pasar por la clasificación. */
    @Test fun buscar() { val m = footModel(app); shot("tmp-h30", m, PHONE) { tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.list != null }; snap("h30-futbol-lupa"); rule.onNodeWithContentDescription("Buscar un club o un jugador").performClick(); wait(); snap("h31-buscar-vacio"); val p = m.pages.last() as Page.Find
        rule.onNode(hasSetTextAction()).performTextInput("so"); until { step(); p.seen == "so" }; wait(); assertTrue(has("Pedro Souto")); rule.onNode(hasSetTextAction()).performTextReplacement("ve"); until { step(); p.seen == "ve" && has("Cabo Vela") }; snap("h32-buscar"); rule.onNodeWithText("Noel Vilar").assertDoesNotExist()
        rule.onAllNodesWithText("Cabo Vela").onFirst().performClick(); until { step(); has("Goleadores") }; val c = m.pages.last() as Page.Club; assertEquals("esp.1", c.comp.slug); assertFalse(c.loose); rule.runOnUiThread { m.back() }; wait(); assertSame(p, m.pages.last()); assertTrue("lo buscado sigue ahí", has("Cabo Vela"))
        rule.onNode(hasSetTextAction()).performTextReplacement("souto"); until { step(); has("Pedro Souto") }; rule.onNodeWithText("Pedro Souto").performClick(); until { step(); has("Últimos partidos") }; val s = m.pages.last() as Page.Star; assertEquals("LaLiga", s.club.comp.n); assertTrue("con lo de la plantilla", s.who.known); snap("h33-buscar-jugador")
        rule.onNodeWithText("Carrera").performClick(); until { step(); has("Equipos") }; rule.onNode(hasText("Galerna") and hasClickAction()).performScrollTo().performClick(); until { step(); has("Goleadores") }; assertEquals("104", (m.pages.last() as Page.Club).team.id); rule.runOnUiThread { while (m.pages.last() !== p) m.back() }
        wait(); rule.onNode(hasSetTextAction()).performTextReplacement("zzz"); until { step(); has("Sin resultados") } }
    @Test fun estrecho() { val m = footModel(app); shot("tmp-h34", m, "w320dp-h640dp-xhdpi") { tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.list != null }; snap("h34-futbol-estrecho"); rule.onAllNodesWithText("Fútbol").onFirst().assertIsDisplayed(); rule.onNodeWithContentDescription("Ajustes de fútbol").assertIsDisplayed() }
    /** Entrar y salir de una ficha mientras llega otra búsqueda. */
    @Test fun buscarSinParar() { val m = footModel(app); val p = Page.Find(); shot("tmp-h35", m, PHONE) { pages += p }
        for (i in 0 until 90) { val q = listOf("so", "ve", "zzz", "la", "ar")[i % 5]; rule.runOnUiThread { while (m.pages.last() !== p) m.back(); p.q = q }; repeat(i % 7) { rule.mainClock.advanceTimeBy(60); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60)) }; if (i % 2 == 0) until { step(); p.seen == q }
            p.men.firstOrNull()?.let { x -> rule.runOnUiThread { m.pages += Page.Star(x.who, Page.Club(x.team, COMPS[0], true), true) }; repeat(i % 4) { step() } } } }
    /** Un partido sin alineación no se elige solo, pero si lo pide el usuario se dice. */
    @Test fun alineacion() { val m = go("h7"); val p = m.pages.last() as Page.Club; rule.runOnUiThread { p.match = p.games!!.done[1].id; p.tab = 1 }; until { step(); has("ESPN no tiene la alineación de este partido.") }; snap("h7-club-sin-alineacion") }
    @Test fun bajar() { go("h8"); rule.onNode(hasScrollToIndexAction() and hasAnyDescendant(hasText("Últimos partidos"))).performTouchInput { swipeUp() }; snap("h8-club-recogida") }
    @Test fun cristal() { go("h9") { store.update { it.copy(theme = "glass") } }; snap("h9-club-cristal") }
    @Test fun claro() { go("h10") { store.update { it.copy(mode = "light") } }; snap("h10-club-claro"); tab("Alineación", "4-2-3-1"); snap("h11-club-claro-alineacion") }
    @Test fun tablet() { go("h12", TABLET); snap("h12-club-tablet"); tab("Alineación", "4-2-3-1"); snap("h13-club-tablet-alineacion"); tab("Estadísticas", "Ataque"); snap("h14-club-tablet-estadisticas") }
}
class ClubTvTest : TvBase() {
    private fun has(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    @Test fun buscar() { m = footModel(app); m.store.update { it.copy(tv = "on", teams = "100") }; shot("tv-tmp", m, TV, ticks = 25) { tab = Tab.FOOTBALL }; until(20_000) { step(); m.foot.list != null }; idle(); snap("h40-tv-futbol"); val p = Page.Find(); rule.runOnUiThread { m.pages += p }; idle(); snap("h41-tv-buscar-vacio")
        rule.runOnUiThread { p.q = "la" }; until { step(); p.seen == "la" }; idle(); keys(KeyEvent.KEYCODE_DPAD_DOWN); idle(); snap("h42-tv-buscar"); keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER); until { step(); m.pages.last() !== p }; val k = p.last; assertTrue(k.isNotEmpty()); until { step(); has("Últimos partidos") }; rule.runOnUiThread { m.back() }; idle(20); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertNotSame("al volver, el foco sigue en él", p, m.pages.last()); assertEquals(k, p.last) }
    @Test fun tele() { m = footModel(app); m.store.update { it.copy(tv = "on") }; shot("tv-tmp", m, TV, ticks = 25) { pages += Page.Table(COMPS[0]) }; until { step(); has("PJ") }; idle(); val t = m.pages.last() as Page.Table
        keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER); until { step(); has("Últimos partidos") }; idle(); val p = m.pages.last() as Page.Club; assertEquals("Puerto Norte", p.team.n); snap("h20-tv-club"); rule.runOnUiThread { m.market("Puerto Norte") }; idle(); snap("h25-tv-club-qr"); assertTrue(m.sheet!!.qr.endsWith("query=Puerto+Norte")); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertNull("OK cierra el código", m.sheet)
        keys(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER); assertEquals(1, p.tab); until { step(); has("4-2-3-1") }; idle(); snap("h21-tv-club-alineacion"); keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN); snap("h22-tv-club-campo"); keys(KeyEvent.KEYCODE_DPAD_CENTER); until { step(); has("Últimos partidos") }; idle(); assertTrue(m.pages.last() is Page.Star); snap("h23-tv-club-jugador"); keys(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN); snap("h26-tv-club-jugador-abajo"); val s = m.pages.last() as Page.Star; rule.runOnUiThread { s.tab = 1 }; until { step(); has("Toda su carrera") }; idle(); snap("h27-tv-jugador-carrera"); rule.runOnUiThread { m.back() }; idle(); assertSame(p, m.pages.last())
        rule.runOnUiThread { p.tab = 4 }; until { step(); has("Ataque") }; idle(); snap("h24-tv-club-estadisticas"); rule.runOnUiThread { m.back() }; idle(20); assertSame(t, m.pages.last()); assertEquals("110", t.last); keys(KeyEvent.KEYCODE_DPAD_CENTER); idle(); assertEquals("al volver, el foco sigue en el club", "110", (m.pages.last() as? Page.Club)?.team?.id) }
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
    @Test fun alarma() { val a = androidx.test.core.app.ApplicationProvider.getApplicationContext<App>(); a.bell /* crearla tarda, y con el equipo ocupado el partido ya habría empezado */; val x = Match("77", COMPS[0], System.currentTimeMillis() + 3_000, Team("1", "Costa CF", "Costa CF", ""), Team("2", "Ribeira", "Ribeira", ""), When.NEXT); a.bell.set(x, true, "Costa Deportes"); es.macxado.viniptv.sys.KickReceiver().onReceive(a, android.content.Intent(es.macxado.viniptv.sys.Ringer.RING))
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
