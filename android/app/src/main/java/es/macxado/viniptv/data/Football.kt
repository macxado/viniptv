package es.macxado.viniptv.data

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.sys.IOS
import es.macxado.viniptv.sys.PC
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/* Zona de fútbol: los partidos del día y en qué canal de la lista se ve cada uno.
   Los datos son los públicos de ESPN, sin clave: solo se le pide el día o la competición, nunca nada de la lista. */

/** [apart]: ESPN no la incluye en «todas» y hay que pedirla sola. [logo]: número de su logo; no todas tienen. */
class Comp(val slug: String, val id: String, val n: String, val table: Boolean = false, val apart: Boolean = false, val women: Boolean = false, val logo: Int = 0) {
    /** [dark]: el que va sobre fondo oscuro; si no lo hay, vale el otro. */
    fun mark(dark: Boolean) = if (logo == 0) "" else "https://a.espncdn.com/combiner/i?img=/i/leaguelogos/soccer/500${if (dark) "-dark" else ""}/$logo.png&w=80&h=80" }
/** Las que se enseñan, en orden de importancia. */
val COMPS = listOf(
    Comp("esp.1", "740", "LaLiga", true, logo = 15), Comp("uefa.champions", "775", "Champions League", true, logo = 2), Comp("esp.copa_del_rey", "3951", "Copa del Rey", logo = 80), Comp("esp.super_cup", "8102", "Supercopa de España", logo = 431),
    Comp("fifa.world", "606", "Mundial", true, logo = 4), Comp("uefa.euro", "781", "Eurocopa", true, logo = 74), Comp("uefa.nations", "2395", "Liga de Naciones", true, true, logo = 2395),
    Comp("uefa.europa", "776", "Europa League", true, logo = 2310), Comp("uefa.europa.conf", "20296", "Conference League", true, true, logo = 20296), Comp("uefa.super_cup", "5462", "Supercopa de Europa", logo = 1272),
    Comp("esp.2", "3921", "LaLiga 2", true, true, logo = 107), Comp("eng.1", "700", "Premier League", true, logo = 23), Comp("ita.1", "730", "Serie A", true, logo = 12), Comp("ger.1", "720", "Bundesliga", true, logo = 10), Comp("fra.1", "710", "Ligue 1", true, logo = 9),
    Comp("fifa.worldq.uefa", "786", "Clasificación Mundial, Europa", true, logo = 67), Comp("uefa.euroq", "3947", "Clasificación Eurocopa", true, logo = 56), Comp("fifa.worldq.conmebol", "787", "Clasificación Mundial, Sudamérica", true, logo = 65),
    Comp("conmebol.america", "780", "Copa América", true, logo = 83), Comp("fifa.cwc", "5501", "Mundial de Clubes", true, logo = 1932), Comp("fifa.intercontinental_cup", "22902", "Intercontinental"),
    Comp("esp.w.1", "20956", "Liga F", true, true, true), Comp("uefa.wchampions", "19483", "Champions femenina", true, true, true, logo = 2408), Comp("fifa.wwc", "795", "Mundial femenino", true, women = true, logo = 60),
    Comp("eng.fa", "3918", "FA Cup", logo = 40), Comp("eng.league_cup", "3920", "Copa de la Liga inglesa", logo = 41), Comp("ita.coppa_italia", "3956", "Copa de Italia", logo = 2192), Comp("ger.dfb_pokal", "3954", "Copa de Alemania", logo = 2061), Comp("fra.coupe_de_france", "3952", "Copa de Francia", logo = 182),
    Comp("por.1", "715", "Liga portuguesa", true, logo = 14), Comp("ned.1", "725", "Liga neerlandesa", true, logo = 11), Comp("conmebol.libertadores", "783", "Libertadores", true, logo = 58), Comp("conmebol.sudamericana", "5454", "Sudamericana", true, logo = 1208),
    Comp("arg.1", "745", "Liga argentina", true, logo = 1), Comp("bra.1", "630", "Liga brasileña", true, logo = 85), Comp("bra.copa_do_brazil", "8306", "Copa de Brasil", logo = 528), Comp("mex.1", "760", "Liga MX", true, logo = 22), Comp("usa.1", "770", "MLS", true, logo = 19),
    Comp("eng.2", "3914", "Championship", true, logo = 24), Comp("sco.1", "735", "Liga escocesa", true, logo = 45), Comp("tur.1", "3946", "Liga turca", true, true, logo = 18), Comp("ksa.1", "21231", "Liga saudí", true, true, logo = 2488),
    Comp("fifa.friendly", "3922", "Amistosos de selecciones", logo = 53), Comp("club.friendly", "19834", "Amistosos de clubes", apart = true))
private val BY_ID = COMPS.associateBy { it.id }; private val RANK = COMPS.withIndex().associate { it.value to it.index }
val Comp.rank get() = RANK[this] ?: 99
private val LANDS = setOf("fifa.world", "uefa.euro", "uefa.nations", "fifa.worldq.uefa", "uefa.euroq", "fifa.worldq.conmebol", "conmebol.america", "fifa.friendly")
/** Apartado en el que se elige. */
val Comp.zone get() = when { women -> "Femenino"; slug in LANDS -> "Selecciones"; slug.startsWith("esp.") -> "España"; slug.startsWith("uefa.") -> "Europa"; slug.startsWith("conmebol.") || slug.take(4) in setOf("arg.", "bra.", "mex.", "usa.") -> "América"; slug.startsWith("fifa.") || slug.startsWith("club.") || slug.startsWith("ksa.") -> "Otras"; else -> "Otras ligas europeas" }
val ZONES = listOf("España", "Europa", "Selecciones", "Otras ligas europeas", "América", "Femenino", "Otras")
/** Ligas por las que se buscan equipos. */
val LEAGUES = COMPS.filter { it.table && !it.slug.startsWith("fifa.worldq") && it.slug != "uefa.euroq" }

/** [n], nombre entero; [s], el corto. [c] y [alt]: sus colores, en hexadecimal. */
@Serializable data class Team(val id: String, val n: String, val s: String, val logo: String, val c: String = "", val alt: String = "")
enum class When { NEXT, LIVE, DONE }
/** Un gol o una expulsión. [home]: del equipo de casa, también en propia puerta (cuenta para quien lo marca en el marcador). */
data class Goal(val min: String, val who: String, val home: Boolean, val red: Boolean = false)
/** [clock]: minuto o «Descanso». [note]: «Aplazado», «Penaltis»… [pens]: tanda de penaltis. */
data class Match(val id: String, val comp: Comp, val at: Long, val home: Team, val away: Team, val state: When, val score: Pair<Int, Int>? = null, val clock: String = "", val note: String = "", val pens: Pair<Int, Int>? = null, val goals: List<Goal> = emptyList(), val timed: Boolean = true) {
    val off get() = note in OFF
    /** Está a punto de empezar o debería haber empezado ya. */
    fun soon(now: Long) = state == When.NEXT && !off && at - now in -3 * HOUR..10 * 60_000L
}
private val OFF = setOf("Aplazado", "Cancelado", "Suspendido"); private const val HOUR = 3_600_000L
/** Un canal de la lista que da el partido y, si se sabe, su programa. */
class Shown(val ch: Channel, val pr: Programme? = null)
data class Standing(val rank: Int, val team: Team, val pj: Int, val w: Int, val d: Int, val l: Int, val dg: Int, val pts: Int, val tint: Long?, val zone: String)

/* ---- Leer lo que manda ESPN ---- */
object Espn {
    private const val API = "https://site.api.espn.com/apis"; private const val ES = "lang=es&region=es"
    fun day(slug: String, d: String) = "$API/site/v2/sports/soccer/$slug/scoreboard?dates=$d&limit=400&$ES"
    fun table(slug: String) = "$API/v2/sports/soccer/$slug/standings?$ES"
    fun teams(slug: String) = "$API/site/v2/sports/soccer/$slug/teams?limit=200&$ES"
    fun team(id: String) = "$API/site/v2/sports/soccer/all/teams/$id?$ES"
    /** Los próximos partidos de un equipo, en todas las competiciones. */
    fun plan(id: String) = "$API/site/v2/sports/soccer/all/teams/$id/schedule?fixture=true&$ES"
    fun seek(q: String) = "https://site.web.api.espn.com/apis/common/v3/search?query=${java.net.URLEncoder.encode(q, "UTF-8")}&type=team&sport=soccer&limit=30&$ES"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    /** Equipos de una liga, uno suelto o los que ha encontrado el buscador, con la liga en la que juegan. */
    fun teamsIn(t: String): List<Team> = json.parseToJsonElement(t).obj()?.get("sports").items().firstOrNull().obj()?.get("leagues").items().firstOrNull().obj()?.get("teams").items().map { team(it.obj()?.get("team")) }.filter { it.id.isNotEmpty() }.sortedBy { norm(it.n) }
    fun label(t: String) = json.parseToJsonElement(t).str("displayName", "name")
    fun oneTeam(t: String): Team? = json.parseToJsonElement(t).obj()?.get("team")?.let(::team)?.takeIf { it.id.isNotEmpty() }
    fun found(t: String): List<Pair<Team, String>> = json.parseToJsonElement(t).obj()?.get("items").items().filter { it.str("sport") == "soccer" }.map { val s = it.str("defaultLeagueSlug"); team(it) to (COMPS.firstOrNull { c -> c.slug == s }?.n ?: if (WOMAN.containsMatchIn(s)) "Femenino" else "") }.filter { it.first.id.isNotEmpty() }.distinctBy { it.first.id }
    fun women(slug: String) = WOMAN.containsMatchIn(slug)
    /** La liga en la que juega un equipo. */
    fun homeOf(t: String): Comp? = json.parseToJsonElement(t).obj()?.get("team").obj()?.get("defaultLeague").let { l -> val s = l.str("slug"); if (s.isEmpty()) null else COMPS.firstOrNull { it.slug == s } ?: Comp(s, l.str("id"), EspnPast.name(s) ?: EspnClub.compName(s, l.str("name")), women = women(s)) }
    private val WOMAN = Regex("\\.w\\.|reina|wchampions|women|wwc|nwsl")
    private val ISO = Regex("(\\d{4})-(\\d\\d)-(\\d\\d)T(\\d\\d):(\\d\\d)(?::(\\d\\d))?.*")
    /** Días desde 1970 de una fecha, y al revés: así no depende de la zona horaria del dispositivo. */
    private fun days(y0: Int, m: Int, d: Int): Long { val y = if (m <= 2) y0 - 1 else y0; val era = y.floorDiv(400); val yoe = y - era * 400; val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1; return era * 146_097L + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468 }
    fun ymd(ms: Long): String { val z = ms.floorDiv(86_400_000L) + 719_468; val era = z.floorDiv(146_097L); val doe = z - era * 146_097; val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365; val doy = doe - (365 * yoe + yoe / 4 - yoe / 100); val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1; val m = if (mp < 10) mp + 3 else mp - 9; val y = yoe + era * 400 + if (m <= 2) 1 else 0; return "$y" + "$m".padStart(2, '0') + "$d".padStart(2, '0') }
    fun date(s: String): Long = ISO.matchEntire(s)?.groupValues?.let { g -> (days(g[1].toInt(), g[2].toInt(), g[3].toInt()) * 86_400 + g[4].toInt() * 3600 + g[5].toInt() * 60 + (g[6].toIntOrNull() ?: 0)) * 1000 } ?: 0
    /** Días por los que preguntar: ESPN los cuenta con la hora de Nueva York, que va 4 o 5 horas por detrás. */
    fun span(lo: Long, hi: Long): List<String> { val out = LinkedHashSet<String>(); var t = lo - 5 * HOUR; while (t < hi - 4 * HOUR) { out += ymd(t); t += 6 * HOUR }; out += ymd(hi - 1 - 4 * HOUR); return out.toList() }
    /** Un escudo a la medida justa: el original pesa diez veces más. */
    private fun crest(u: String) = if ("/i/teamlogos/" in u) "https://a.espncdn.com/combiner/i?img=/i/teamlogos/" + u.substringAfter("/i/teamlogos/").substringBefore('?') + "&w=120&h=120" else u
    internal fun team(t: JsonElement?): Team { val n = t.str("displayName", "name"); return Team(t.str("id"), n, t.str("shortDisplayName").ifEmpty { n }, crest(t.str("logo").ifEmpty { t.obj()?.get("logos").items().firstOrNull().str("href") }), t.str("color"), t.str("alternateColor")) }

    fun matches(t: String): List<Match> = json.parseToJsonElement(t).obj()?.get("events").items().mapNotNull { runCatching { match(it) }.getOrNull() }
    private fun match(e: JsonElement): Match? {
        val comp = BY_ID[e.str("uid").substringAfter("~l:", "").substringBefore('~')] ?: BY_ID[e.obj()?.get("league").str("id")] ?: return null; val c = e.obj()?.get("competitions").items().firstOrNull()?.obj() ?: return null
        val two = c["competitors"].items(); val h = two.firstOrNull { it.str("homeAway") == "home" } ?: return null; val a = two.firstOrNull { it.str("homeAway") == "away" } ?: return null
        val st = (c["status"] ?: e.obj()?.get("status")).obj(); val ty = st?.get("type"); val name = ty.str("name").removePrefix("STATUS_"); val at = date(e.str("date")); if (at == 0L) return null
        val note = when { "POSTPONED" in name -> "Aplazado"; "CANCEL" in name -> "Cancelado"; "ABANDON" in name || "SUSPEND" in name || "FORFEIT" in name -> "Suspendido"; "DELAY" in name -> "Retrasado"; "PEN" in name -> "Penaltis"; "AET" in name || "EXTRA" in name || "OVERTIME" in name -> "Prórroga"; else -> "" }
        val state = when (ty.str("state")) { "in" -> When.LIVE; "post" -> When.DONE; else -> When.NEXT }
        // En el calendario de un equipo el marcador viene en un objeto, con los penaltis dentro.
        fun one(t: JsonElement, k: String) = t.str(k).ifEmpty { t.obj()?.get("score").str(if (k == "score") "value" else k) }.toDoubleOrNull()?.toInt()
        fun both(k: String): Pair<Int, Int>? { return (one(h, k) ?: return null) to (one(a, k) ?: return null) }
        val home = team(h.obj()?.get("team")); val away = team(a.obj()?.get("team"))
        val goals = c["details"].items().mapNotNull { d -> val yes = { k: String -> d.str(k) == "true" }
            if (yes("shootout") || !yes("scoringPlay") && !yes("redCard")) return@mapNotNull null
            val who = d.obj()?.get("athletesInvolved").items().firstOrNull().str("shortName", "displayName"); Goal(d.obj()?.get("clock").str("displayValue").trimEnd('\''), who + if (yes("ownGoal")) " (p. p.)" else if (yes("penaltyKick")) " (pen.)" else "", d.obj()?.get("team").str("id") == home.id, yes("redCard")) }
        return Match(e.str("id"), comp, at, home, away, state, if (state == When.NEXT || note in OFF) null else both("score"), if (state != When.LIVE) "" else if ("HALFTIME" in name) "Descanso" else st.str("displayClock"), note, both("shootoutScore")?.takeIf { it.first + it.second > 0 }, goals, c["timeValid"]?.let { it.toString() != "false" } ?: true)
    }

    /** Clasificación por grupos; en una liga, uno solo. */
    fun standings(t: String): List<Pair<String, List<Standing>>> = json.parseToJsonElement(t).obj()?.get("children").items().map { g -> g.str("name").replace(Regex("^Group\\b"), "Grupo") to g.obj()?.get("standings").obj()?.get("entries").items().map { e ->
        val st = e.obj()?.get("stats").items().associate { it.str("name") to (it.str("value").toDoubleOrNull()?.toInt() ?: 0) }; val v = { k: String -> st[k] ?: 0 }; val note = e.obj()?.get("note")
        Standing(v("rank"), team(e.obj()?.get("team")), v("gamesPlayed"), v("wins"), v("ties"), v("losses"), v("pointDifferential"), v("points"), note.str("color").trimStart('#').takeIf { it.length == 6 }?.toLongOrNull(16), zone(note.str("description"))) }
        .let { l -> if (l.all { it.rank > 0 }) l.sortedBy { it.rank } else l.sortedWith(compareByDescending<Standing> { it.pts }.thenByDescending { it.dg }).mapIndexed { i, s -> Standing(i + 1, s.team, s.pj, s.w, s.d, s.l, s.dg, s.pts, s.tint, s.zone) } } }.filter { it.second.isNotEmpty() }
    /** ESPN mezcla idiomas. Lo que no se reconoce se queda sin explicar, solo con su color. */
    private fun zone(s: String): String { val t = s.lowercase(); return when { t.isEmpty() -> ""
        "relegation play" in t -> "Promoción de descenso"; "relegation" in t || t.startsWith("desc") -> "Descenso"; "promotion play" in t -> "Promoción de ascenso"; "promotion" in t || t.startsWith("asc") -> "Ascenso"
        "unseeded" in t -> "Eliminatoria previa"; "seeded" in t -> "Eliminatoria previa, cabeza de serie"
        "champions" in t -> if ("qualif" in t || "clasif" in t) "Previa de la Champions" else "Champions League"; "conference" in t -> if ("qualif" in t || "clasif" in t) "Previa de la Conference" else "Conference League"; "europa" in t -> if ("qualif" in t || "clasif" in t) "Previa de la Europa League" else "Europa League"
        "octavos" in t || "round of 16" in t -> "Octavos de final"; "eliminad" in t || "eliminated" in t -> "Eliminado"; "mejor" in t -> "Pasa si está entre los mejores"; t.startsWith("califica") || t.startsWith("avanza") || "advance" in t || "qualif" in t -> "Se clasifica"; else -> "" } }
}

/* ---- Reconocer un partido en la guía ---- */
object Fixture {
    /** Solo palabras, separadas por un espacio y con uno a cada lado: así «inter» no aparece dentro de «internacional». */
    fun words(s: String): String { val t = norm(s); val o = StringBuilder(t.length + 2).append(' ')
        for (c in t) if (c in 'a'..'z' || c in '0'..'9') o.append(c) else if (o[o.length - 1] != ' ') o.append(' ')
        if (o[o.length - 1] != ' ' || o.length == 1) o.append(' '); return o.toString() }
    private val CLUB = Regex(" (fc|cf|cd|ud|sd|rcd|rc|ac|as|ss|ssc|sc|afc|sv|vfb|vfl|tsg|fsv|sk|fk|ca|cp|club|de futbol) (?=.)")
    /** Solos no dicen de qué equipo se habla. */
    private val VAGUE = setOf("real", "city", "united", "club", "town", "county", "rovers", "madrid", "milan ac", "fc", "cf", "de")
    /** Cómo los escriben las guías, además de como los llama ESPN. */
    private val ALSO = listOf("real madrid" to "r madrid|rmadrid", "barcelona" to "barca|fcb", "atletico madrid|atletico de madrid" to "atletico|at madrid|atl madrid|atleti|atco madrid|at de madrid", "athletic club|athletic bilbao" to "athletic|ath bilbao|ath club|at bilbao|athletic de bilbao",
        "real sociedad" to "r sociedad|la real", "real betis" to "betis|r betis", "celta vigo|celta de vigo" to "celta", "rayo vallecano" to "rayo", "deportivo alaves" to "alaves", "deportivo la coruna|deportivo de la coruna" to "deportivo|dep coruna|depor", "real oviedo" to "oviedo", "real valladolid" to "valladolid|r valladolid", "real zaragoza" to "zaragoza|r zaragoza", "racing santander|racing de santander" to "racing", "sporting gijon|sporting de gijon" to "sporting", "espanyol" to "espanol",
        "paris saint germain" to "psg|paris sg|paris", "bayern munich" to "bayern|bayern de munich|bayern munchen", "borussia dortmund" to "dortmund|b dortmund|bvb", "bayer leverkusen" to "leverkusen", "borussia monchengladbach" to "gladbach|monchengladbach|b monchengladbach", "eintracht frankfurt" to "eintracht|frankfurt|eintracht de francfort", "rb leipzig" to "leipzig",
        "manchester city" to "man city|m city", "manchester united" to "man united|man utd|manchester utd|m united", "tottenham hotspur" to "tottenham|spurs", "newcastle united" to "newcastle", "west ham united" to "west ham", "wolverhampton wanderers" to "wolves|wolverhampton", "brighton hove albion" to "brighton", "nottingham forest" to "nottingham|nottm forest", "leeds united" to "leeds", "leicester city" to "leicester",
        "internazionale" to "inter|inter de milan|inter milan", "ac milan" to "milan", "juventus" to "juve", "as roma" to "roma", "napoli" to "napoles", "marseille" to "marsella|olympique de marsella|olympique marsella", "lyon" to "olympique de lyon|ol lyon", "monaco" to "as monaco", "sporting cp" to "sporting|sporting de portugal|sporting de lisboa|sporting lisboa", "fc porto" to "porto|oporto", "psv eindhoven" to "psv",
        "estados unidos" to "eeuu|ee uu|usa", "paises bajos" to "holanda", "chequia" to "republica checa", "turquia" to "turkiye", "arabia saudita" to "arabia saudi", "costa de marfil" to "c de marfil", "bosnia herzegovina" to "bosnia").flatMap { (k, v) -> k.split('|').map { " $it " to v.split('|').map { a -> " $a " } } }
    val WOMEN = Regex(" (femenin[oa]s?|femeni|fem|women|womens|liga f|wsl|w) ")
    fun names(t: Team): List<String> { val out = LinkedHashSet<String>()
        for (n in listOf(t.n, t.s)) { val w = words(n).replace(WOMEN, " "); out += w; var x = w; repeat(3) { x = x.replace(CLUB, " ") }; out += x; if (x.trimEnd().endsWith(" cf") || x.trimEnd().endsWith(" fc") || x.trimEnd().endsWith(" cp")) out += x.trimEnd().dropLast(3).trimEnd() + " " }
        for ((k, v) in ALSO) if (out.any { k in it }) out += v
        return out.filter { it.trim().length >= 3 && it.trim() !in VAGUE } }
    private val LINK = setOf("", "vs", "v", "x", "contra", "frente a", "frente al", "ante", "cf", "fc", "cf vs", "fc vs", "cf contra", "fc contra")
    /** [near]: los dos nombres tienen que ir seguidos, «A - B»; en una sinopsis se nombra a muchos equipos. */
    fun both(t: String, a: List<String>, b: List<String>, near: Boolean = false): Boolean {
        for (x in a) { val i = t.indexOf(x); if (i < 0) continue
            for (y in b) { val j = t.indexOf(y); if (j < 0) continue; val p = if (i < j) i else j; val pe = p + (if (i < j) x else y).length - 1; val q = if (i < j) j else i
                if (q < pe) continue; if (!near || t.substring(pe, q + 1).trim() in LINK) return true } }
        return false
    }
    private val REPLAY = Regex(" (resumen|resumenes|repeticion|redifusion|diferido|highlights|previa|postpartido|prepartido|rueda de prensa|baloncesto|basket|acb|euroliga|euroleague|futbol sala|balonmano|juvenil|youth|sub \\d\\d|u ?1\\d|u ?2\\d|mejores momentos|historic[oa]s?|clasicos?) ")
    /** ¿Es [p] este partido? Empieza poco antes y dura al menos hasta la hora de juego. */
    fun fits(x: Match, p: Programme) = p.start >= x.at - 100 * 60_000L && p.start <= x.at + 25 * 60_000L && p.end >= x.at + 60 * 60_000L
    /** En directo, no un resumen, y del fútbol que toca. [more]: dónde más puede decir que es femenino. */
    fun good(x: Match, t: String, more: String = "") = !REPLAY.containsMatchIn(t) && WOMEN.containsMatchIn(t + more) == x.comp.women
}

/** Estado y datos de la zona. Vive por encima de la pantalla: al volver de un canal todo sigue donde estaba. */
class Football(private val store: Store, private val src: Source, private val epg: Epg, private val net: Net, private val bell: Bell) {
    /** Día elegido, contando desde hoy, y competición: vacía, todas; [MINE], mis equipos. */
    var day by mutableStateOf(0); var comp by mutableStateOf("")
    /** Partidos del día elegido; nulo mientras llegan. */
    var list by mutableStateOf<List<Match>?>(null); private set
    var err by mutableStateOf(""); private set
    /** Canales de cada partido. [seeking]: aún se está mirando la guía. */
    var on by mutableStateOf<Map<String, List<Shown>>>(emptyMap()); private set
    var seeking by mutableStateOf(false); private set; private var looked by mutableStateOf(false)
    val searching get() = seeking || !looked || epg.state.busy
    val grid = LazyGridState(); /** Partido con el foco en la TV. */ var last = ""; var jump = true
    /** Última clasificación vista. */ var table = ""
    /** La que se abre con el botón: la de la competición elegida o, si no, la última vista o la primera del día. */
    fun tableFor(): Comp { val l = tables(); return l.firstOrNull { it.slug == comp } ?: l.firstOrNull { it.slug == table } ?: list.orEmpty().map { it.comp }.filter { it in l }.minByOrNull { it.rank } ?: l.first() }
    fun tables(): List<Comp> { val h = hidden; return LEAGUES.filter { it.slug !in h }.ifEmpty { LEAGUES } }

    private class Got(val at: Long, val l: List<Match>)
    private val got = HashMap<String, Got>(); private var stop = 0L; private var pause = 0L; private val gate = Semaphore(4)

    fun lo(d: Int, now: Long = System.currentTimeMillis()) = dayStart(-d, now)
    /** Cuánto vale lo ya pedido: un minuto si algo se está jugando. */
    private fun old(g: Got, now: Long, d: String): Boolean { val hot = g.l.any { it.state == When.LIVE || it.soon(now) }
        return now - g.at > if (hot) 55_000L else if (d < Espn.ymd(now - 34 * HOUR)) 6 * HOUR else if (g.l.isEmpty()) 2 * HOUR else 10 * 60_000L }
    private suspend fun ask(url: String): String { val now = System.currentTimeMillis(); if (now < stop) throw NetError("ESPN no responde ahora mismo. Prueba en unos minutos")
        try { return net.ask(url).also { pause = 0 } } catch (e: NetError) { if (e.status == 429 || e.status == 403) { pause = (pause * 2).coerceIn(90_000L, 15 * 60_000L); stop = now + pause }; throw e } }
    private suspend fun part(slug: String, d: String): List<Match> { val k = "$slug/$d"; val now = System.currentTimeMillis(); val g = got[k]; if (g != null && !old(g, now, d)) return g.l
        return gate.withPermit { try { val t = ask(Espn.day(slug, d)); val l = withContext(Dispatchers.Default) { Espn.matches(t) }; got[k] = Got(System.currentTimeMillis(), l); l } catch (e: NetError) { g?.l ?: throw e } } }

    /** Partidos de un día, en la hora del dispositivo, y lo que haya fallado. */
    private suspend fun fetch(d: Int): Pair<List<Match>, Exception?> { val a = lo(d); val b = lo(d + 1); var bad: Exception? = null
        val h = hidden; if (COMPS.all { it.slug in h }) return emptyList<Match>() to null
        val l = coroutineScope { Espn.span(a, b).flatMap { x -> (listOf("all") + APART.filter { it !in h }).map { s -> async { try { part(s, x) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (s == "all") bad = e; emptyList() } } } }.awaitAll() }
        return l.flatten().distinctBy { it.id }.filter { it.at in a until b && it.comp.slug !in h }.sortedWith(compareBy({ it.at }, { it.comp.rank })) to bad }
    /** Trae los partidos del día elegido. Si algo falla, se queda lo último que se supo. */
    suspend fun load() { val d = day; val k = Espn.ymd(lo(d) + 12 * HOUR); if (shownDay != k) { list = null; on = emptyMap(); looked = false; err = "" }
        val (all, bad) = fetch(d); if (d != day) return
        if (bad != null) { Log.add("Fútbol", bad); if (all.isEmpty()) { if (list == null) err = bad.message ?: "No se pudo cargar"; return } }
        err = ""; shownDay = k; if (all != list) list = all; bell.learn(all) }
    /** Pasa al próximo día con partidos; con «Mis equipos», al próximo en que juegue alguno. Falso si no lo hay en [DAYS] días. */
    suspend fun ahead(): Boolean { val mine = comp == MINE; val from = day; for (d in from + 1..DAYS) { val l = fetch(d).first; if (day != from) return true; if (if (mine) l.any { mine(it) } else l.isNotEmpty()) { day = d; return true } }; return false }
    private var shownDay = ""
    /** Cuánto esperar para volver a preguntar. */
    fun wait(now: Long = System.currentTimeMillis()): Long { val l = list ?: return 30_000; if (l.any { it.state == When.LIVE || it.soon(now) }) return 60_000
        return l.filter { it.state == When.NEXT && it.at > now }.minOfOrNull { it.at - now - 9 * 60_000L }?.coerceIn(60_000L, 300_000L) ?: 300_000L }

    private val ranks = HashMap<String, Pair<Long, List<Pair<String, List<Standing>>>>>()
    suspend fun table(c: Comp): List<Pair<String, List<Standing>>> { ranks[c.slug]?.let { if (System.currentTimeMillis() - it.first < 10 * 60_000L) return it.second }
        // La clasificación no trae los colores de los equipos, y la ficha de cada club los necesita.
        val (t, all) = coroutineScope { val q = async { try { withTimeoutOrNull(4000) { teamsOf(c) }.orEmpty() } catch (e: NetError) { emptyList() } }; ask(Espn.table(c.slug)) to q.await() }; val dye = all.associateBy { it.id }
        return withContext(Dispatchers.Default) { Espn.standings(t).map { (n, l) -> n to l.map { s -> dye[s.team.id]?.let { s.copy(team = s.team.copy(c = it.c, alt = it.alt)) } ?: s } } }.also { ranks[c.slug] = System.currentTimeMillis() to it } }

    /* ---- La ficha de un club ---- */
    private val kept = LinkedHashMap<String, Pair<Long, Any>>()
    /** Lo pedido vale [ms]; si al volver a pedirlo falla, se queda lo que había. */
    @Suppress("UNCHECKED_CAST") private suspend fun <T : Any> once(url: String, ms: Long, key: String = url, read: (String) -> T): T { val old = kept[key]; if (old != null && System.currentTimeMillis() - old.first < ms) return old.second as T
        val v = try { val t = gate.withPermit { ask(url) }; withContext(Dispatchers.Default) { read(t) } } catch (e: NetError) { return old?.second as T? ?: throw e }
        kept.remove(key); kept[key] = System.currentTimeMillis() to v; while (kept.size > 200) kept.remove(kept.keys.first()); return v }
    suspend fun squad(t: Team, c: Comp): Squad = once(EspnClub.roster(c.slug, t.id), HOUR) { EspnClub.squad(it) }
    suspend fun numbers(t: Team, c: Comp, year: String): Map<String, Double> = once(EspnClub.stats(c.slug, t.id, year), HOUR) { EspnClub.stats(it) }
    suspend fun games(t: Team, year: String): Games = coroutineScope { val (a, b) = listOf(false, true).map { n -> async { once(EspnClub.games(t.id, year, n), 55_000L) { Espn.matches(it) } } }.awaitAll(); val l = (a + b).distinctBy { it.id }
        val next = l.filter { it.state != When.DONE }.sortedBy { it.at }.toMutableList(); val i = next.indexOfFirst { !it.off }; if (i >= 0) next[i] = next[i].let { x -> val h = async { dyed(x.home) }; val o = async { dyed(x.away) }; x.copy(home = h.await(), away = o.await()) }
        Games(l.filter { it.state == When.DONE }.sortedByDescending { it.at }, next) }
    /** El mismo equipo con sus colores, que ni el calendario ni la clasificación traen. */
    suspend fun dyed(t: Team): Team = if (t.c.isNotEmpty()) t else try { once(Espn.team(t.id), 24 * HOUR) { listOfNotNull(Espn.oneTeam(it)) }.firstOrNull()?.let { t.copy(c = it.c, alt = it.alt) } ?: t } catch (e: NetError) { t }
    /* Un jugador */
    suspend fun numbers(x: Player, c: Comp, year: String): Map<String, Double> = once(EspnClub.numbers(c.slug, x.id, year), HOUR) { EspnClub.stats(it) }
    suspend fun career(x: Player, t: Team, c: Comp): Career = once(EspnClub.careerOf(c.slug.ifEmpty { "all" }, x.id), 10 * 60_000L, "${x.id}/${t.id}/${c.slug}") { EspnClub.career(it, t.id) }.let { k -> coroutineScope { // Aquí las selecciones vienen en inglés.
        Career(k.splits, k.last.map { g -> async { if (!g.rival.land) g else try { once(Espn.team(g.rival.id), 24 * HOUR) { listOfNotNull(Espn.oneTeam(it)) }.firstOrNull()?.let { g.named(it.copy(logo = g.rival.logo)) } ?: g } catch (e: NetError) { g } } }.awaitAll()) } }
    suspend fun past(x: Player, c: Comp): List<Stint> = once(EspnClub.pastOf(c.slug.ifEmpty { "all" }, x.id), 24 * HOUR) { EspnClub.past(it) }
    /** Toda su carrera. Si falta un trozo falla entera: unos totales a medias engañarían. */
    suspend fun history(x: Player, c: Comp): History = coroutineScope { val old = 6 * HOUR; val stints = async { try { past(x, c) } catch (e: NetError) { emptyList() } }
        suspend fun <T> firm(go: suspend () -> T): T = try { go() } catch (e: NetError) { delay(700); go() }
        val legs = firm { once(EspnPast.log(x.id), old) { EspnPast.parts(it) } }.groupBy { it.slug }.map { (slug, l) -> async { val years = firm { once(EspnPast.seasons(slug, x.id), old) { EspnPast.years(it) } }
            l.groupBy { it.year }.flatMap { (y, p) -> val st = years[y]; if (st != null && p.size == 1) listOf(Leg(slug, y, p[0].team, st)) else p.map { k -> async { Leg(slug, y, k.team, firm { once(EspnPast.part(k, x.id), old) { EspnPast.ints(EspnClub.stats(it)) } }) } }.awaitAll() } } }.awaitAll().flatten()
        val names = legs.map { it.slug }.distinct().filter { EspnPast.name(it) == null }.map { s -> async { try { once(EspnPast.league(s), 24 * HOUR) { EspnClub.compName(s, Espn.label(it)) }.let { s to it } } catch (e: NetError) { null } } }
        val had = stints.await(); val more = legs.map { it.team }.distinct().filter { id -> had.none { it.team.id == id } }.map { id -> async { whole(id) } }
        EspnPast.build(legs, had, more.awaitAll().filterNotNull(), names.awaitAll().filterNotNull().filter { it.second.isNotEmpty() }.toMap()) }
    private suspend fun whole(id: String): Team? = try { once(Espn.team(id), 24 * HOUR) { listOfNotNull(Espn.oneTeam(it)) }.firstOrNull() } catch (e: NetError) { null }
    suspend fun homeOf(id: String): Comp? = once(Espn.team(id), 24 * HOUR, "liga/$id") { listOfNotNull(Espn.homeOf(it)) }.firstOrNull()
    suspend fun men(q: String): List<Found> = ask(EspnClub.seek(q)).let { t -> withContext(Dispatchers.Default) { EspnClub.men(t).best(q) } }
    /** De un jugador del buscador, su ficha, su club y la liga; nulo si no tiene. */
    suspend fun locate(x: Player): Triple<Player, Team, Comp>? { val (w, id) = once(EspnClub.personOf(x.id), 24 * HOUR, "sitio/${x.id}") { EspnClub.whole(it, x) }; if (id.isEmpty()) return null; return Triple(w, whole(id) ?: return null, homeOf(id) ?: return null) }
    suspend fun person(x: Player): Bio = once(EspnClub.personOf(x.id), 24 * HOUR) { EspnClub.person(it) }
    /** Foto de cada jugador ya buscado; nula si no tiene. */
    private val faces = HashMap<String, Photo?>()
    /** Las fotos libres que haya. Si Wikimedia no responde, se queda sin ellas y se vuelve a intentar la próxima vez. */
    suspend fun photos(ids: List<String>): Map<String, Photo> { val new = ids.filter { it !in faces }; val who = mapOf("User-Agent" to DEFAULT_UA)
        if (new.isNotEmpty()) try { val files = Commons.files(net.ask(Commons.find(new), who)); val got = coroutineScope { files.values.distinct().chunked(20).map { async { Commons.photos(net.ask(Commons.info(it), who)) } }.awaitAll() }.fold(emptyMap<String, Photo>()) { a, b -> a + b }; new.forEach { faces[it] = files[it]?.let { f -> got[f] } } }
            catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Fotos de jugadores", e) }
        return ids.mapNotNull { i -> faces[i]?.let { i to it } }.toMap() }

    /** Nula si el partido no la tiene o aún no se ha publicado. */
    suspend fun lineup(x: Match, t: Team): Lineup? = once(EspnClub.match(x.id), if (x.state == When.DONE) 6 * HOUR else 55_000L, "${x.id}/${t.id}") { listOfNotNull(EspnClub.lineup(it, t.id)) }.firstOrNull()

    /* ---- Mis equipos ---- */
    val teams get() = store.settings.teams.split(',').filterTo(LinkedHashSet()) { it.isNotEmpty() }
    fun follow(t: Team) { val l = teams; if (l.add(t.id)) keep(listOf(t)) else l.remove(t.id); store.update { it.copy(teams = l.joinToString(",")) } }
    /** Nombre y escudo de los equipos que se siguen: en los ajustes solo va su número. */
    @Serializable private class Known(val l: List<Team> = emptyList())
    private var known by mutableStateOf(store.load("futbol-equipos", Known.serializer())?.l.orEmpty().associateBy { it.id })
    private fun keep(l: List<Team>) { val n = known + l.associateBy { it.id }; if (n == known) return; known = n; store.save("futbol-equipos", Known.serializer(), Known(n.values.toList().takeLast(200))) }
    /** Los que se siguen. Los que no se conocen se preguntan antes con [names]. */
    val followed get() = teams.mapNotNull { known[it] }.sortedBy { norm(it.n) }
    suspend fun names() { val l = teams.filter { it !in known }; if (l.isNotEmpty()) keep(coroutineScope { l.map { id -> async { try { gate.withPermit { Espn.oneTeam(ask(Espn.team(id))) } } catch (e: NetError) { null } } }.awaitAll().filterNotNull() }) }
    private val squads = HashMap<String, List<Team>>()
    suspend fun teamsOf(c: Comp): List<Team> = squads[c.slug] ?: ask(Espn.teams(c.slug)).let { t -> withContext(Dispatchers.Default) { Espn.teamsIn(t) } }.also { if (it.isNotEmpty()) squads[c.slug] = it }
    suspend fun seek(q: String): List<Pair<Team, String>> = ask(Espn.seek(q)).let { t -> withContext(Dispatchers.Default) { Espn.found(t) } }

    /* ---- Ligas que se enseñan ---- */
    val hidden get() = store.settings.noComps.split(',').filterTo(HashSet()) { it.isNotEmpty() }
    fun show(l: List<Comp>, yes: Boolean) { val h = hidden; l.forEach { if (yes) h.remove(it.slug) else h.add(it.slug) }; store.update { s -> s.copy(noComps = COMPS.filter { it.slug in h }.joinToString(",") { it.slug }) } }
    fun mine(x: Match, l: Set<String> = teams) = x.home.id in l || x.away.id in l

    /* ---- En qué canal se ve ---- */
    @Serializable private class Picks(val m: Map<String, String> = emptyMap())
    private var mem: Pair<String, Map<String, String>>? = null
    private fun key() = "futbol-" + src.playlist?.id; private fun picks(): Map<String, String> { val k = key(); mem?.let { if (it.first == k) return it.second }; return store.load(k, Picks.serializer())?.m.orEmpty().also { mem = k to it } }
    fun picked(x: Match) = picks()[x.id]
    /** Elegir a mano el canal de un partido; nulo, dejar de hacerlo. */
    fun pick(x: Match, c: Channel?) { val l = LinkedHashMap(picks()); l.remove(x.id); if (c != null) l[x.id] = c.k; val keep = l.entries.toList().takeLast(80).associate { it.key to it.value }; mem = key() to keep; store.save(key(), Picks.serializer(), Picks(keep))
        val now = on[x.id].orEmpty(); on = on + (x.id to if (c == null) now else listOf(now.firstOrNull { it.ch.k == c.k } ?: Shown(c)) + now.filter { it.ch.k != c.k }); list?.let { bell.learn(it, on) } }

    fun sporty(g: Group) = SPORT.containsMatchIn(Fixture.words(g.n + " " + g.o))
    /** Canales de deportes de la lista: los de los grupos elegidos, los de España y los demás. */
    fun sports(): List<Channel> = sports(src.channels(Source.ALL), src.groups, src.lands(), store.user.foot)
    private fun sports(l: List<Channel>, groups: List<Group>, from: Map<String, Int>, my: Set<String>): List<Channel> { val loud = groups.filter { SPORT.containsMatchIn(Fixture.words(it.n)) }.mapTo(HashSet()) { it.id }
        return l.mapNotNull { c -> val t = c.g in loud; if (!t && c.g !in my && !HINT.containsMatchIn(c.n)) return@mapNotNull null; val n = Fixture.words(c.n); val s = SPORT.containsMatchIn(n); if (!s && !t && c.g !in my && !OPEN.containsMatchIn(n)) null
            else c to (if (c.g in my) 0 else 6 - 3 * place(c.n, from[c.g] ?: 0)) + (if (FOOT.containsMatchIn(n)) 0 else if (s) 1 else 2) }.sortedBy { it.second }.map { it.first } }

    /** Con la guía canal a canal hay que pedirla: solo la de los canales de deportes, y una vez por canal aunque esté en varias calidades. */
    suspend fun ask() { if (!epg.perChannel) return; seeking = true
        try { val chans = src.channels(Source.ALL); val groups = src.groups; val my = store.user.foot; val key = listOf<Any>(chans, groups, my); val from = src.lands()
            val l = asked?.takeIf { a -> a.first.indices.all { a.first[it] === key[it] } }?.second ?: withContext(Dispatchers.Default) { sports(chans, groups, from, my).distinctBy { home(it.n) + chanKey(it.n) }.take(90) }.also { asked = key to it }
            // Lo que ya cubre la guía de reserva no se le pide al proveedor.
            coroutineScope { l.filter { !epg.covers(it) }.forEach { c -> launch { epg.want(c) } } } } finally { seeking = false } }
    private var asked: Pair<List<Any>, List<Channel>>? = null; private var memo: Memo? = null

    /** Busca cada partido en la guía y en los nombres de los canales. */
    suspend fun find() { val from = src.lands(); val my = store.user.foot; val l = list ?: return; val id = src.playlist?.id; val chans = src.channels(Source.ALL); val mine = picks(); val fav = store.user.fav.toSet(); val rec = store.user.recent.take(40)
        val old = memo?.takeIf { it.fits(l, chans) } ?: withContext(Dispatchers.Default) { Memo(l, chans) }.also { memo = it }
        val r = withContext(Dispatchers.Default) { finder(l, chans, epg::of, mine, fav, rec, lands = from, my = my, memo = old) }
        if (list === l && src.playlist?.id == id) { on = r; looked = true; bell.learn(l, r) } }

    companion object { const val MINE = "*"; const val DAYS = 7; private val APART = COMPS.filter { it.apart }.map { it.slug }
        private val SPORT = Regex(" (deportes?|sports?|futbol|football|soccer|liga|laliga|dazn|champions|gol|golf|eurosport|movistar|teledeporte|tdp|bein|espn|esport3|esports3|premier|ppv|vamos|hypermotion|copa) |^ m (laliga|deportes|liga|vamos)")
        /** Lo que lleva cualquier nombre que cumpla [SPORT] u [OPEN], sin separarlo en palabras: descarta casi toda la lista en un momento. */
        private val HINT = Regex("deport|sport|f[uú]tbol|football|soccer|liga|dazn|champions|gol|movistar|teledep|tdp|bein|espn|premier|ppv|vamos|hypermotion|copa|la\\W*(1|2|uno)|tve|cuatro|telecinco|antena|tv3|sur|telemadrid|etb|tvg|punt|arag|be\\W*mad", RegexOption.IGNORE_CASE)
        private val FOOT = Regex(" (futbol|football|liga|laliga|dazn|champions|hypermotion|copa|gol) "); private val SPAIN = Regex(" (es|esp|spain|espana|laliga|movistar) |^ m ")
        private val ABROAD = Regex("^\\s*[a-z]{2,3}\\s*[:|]")
        /** País que lleva el nombre delante; vacío si es de aquí o no lo dice. */
        private fun home(n: String) = land(n).let { if (it == "es" || it == "esp") "" else it }
        /** En abierto también dan partidos. */
        private val OPEN = Regex("^( (es|esp|spain))? (la 1|la 2|tve|la uno|cuatro|telecinco|antena 3|tv3|canal sur|telemadrid|etb ?\\d?|tvg|apunt|a punt|aragon tv|be mad) ")

        /** Siglas de otros países, delante del nombre. Las que también son palabras ([ALSO]) solo valen seguidas de un signo. */
        private val AWAY = ("pt ar au uk gb us usa ca mx br fr it de at ch nl be pl tr gr ro bg hr rs ba bih si al mk xk cz sk hu ua ru se no dk fi is ie il ir iq sa ksa ae uae qa kw eg ma tn dz in pk bd cn jp kr th vn ph id my sg za ng gh ke cl co pe uy py bo ec ve cr pa cu pr gt hn sv ni afr ara arg aus ven col chi per uru par bol ecu bra por ger ita fra eng sco tur gre rou cro srb alb pol swe nor den ned bel sui aut can mex lat latam").split(' ').toSet()
        private val ALSO = setOf("de", "al", "si", "no", "me", "in", "is", "co", "be", "pa", "ve", "ni", "at", "it", "us", "my", "id", "per", "par", "por", "can", "den", "sui", "se", "eg", "sa", "ma", "col", "chi")
        private val SIGN = Regex("^[^a-z0-9]*([a-z]{2,5})\\s*[^a-z0-9\\s]"); private val HERE = Regex(" (es|esp|spain|espana|espanol|espanoles) ")
        private val ABOARD = Regex(" (portugal|argentina|australia|reino unido|united kingdom|england|inglaterra|estados unidos|united states|usa|canada|mexico|brasil|brazil|francia|france|italia|italy|alemania|germany|deutschland|austria|suiza|switzerland|holanda|netherlands|nederland|belgica|belgium|polonia|poland|polska|turquia|turkey|turkiye|grecia|greece|rumania|romania|bulgaria|croacia|croatia|serbia|bosnia|eslovenia|slovenia|albania|macedonia|hungria|hungary|ucrania|ukraine|rusia|russia|suecia|sweden|noruega|norway|dinamarca|denmark|finlandia|finland|irlanda|ireland|israel|iran|arabia|arabes|arabic|arab|qatar|marruecos|morocco|egipto|egypt|argelia|tunez|africa|asia|india|pakistan|china|japon|japan|corea|korea|vietnam|tailandia|thailand|indonesia|malasia|malaysia|chile|colombia|peru|uruguay|paraguay|bolivia|ecuador|venezuela|costa rica|panama|cuba|guatemala|honduras|el salvador|nicaragua|latino|latinos|latina|latam|latinoamerica|sudamerica|exyu|ex yu|balkan|nordic|scandinavia) ")
        /** De dónde es un canal o un [group]: 1, de España; -1, de otro país; 0, no se sabe. [of] es lo que dice su grupo. */
        internal fun land(name: String, of: Int, group: Boolean): Int { val w = Fixture.words(name); val sign = SIGN.find(norm(name))?.groupValues?.get(1).orEmpty(); val first = w.trim().substringBefore(' ')
            return if (sign in AWAY || group && first in AWAY && first !in ALSO) -1 else if (sign == "es" || sign == "esp" || HERE.containsMatchIn(w) && (group || of >= 0)) 1 else if (of != 0) of else if (group && ABOARD.containsMatchIn(w)) -1 else if (SPAIN.containsMatchIn(w)) 1 else 0 }
        internal fun place(name: String, of: Int) = land(name, of, false)

        /** Lo ya mirado, para no repetirlo cada vez que llega un trozo de guía. Vale mientras no cambien los partidos ni la lista. */
        class Memo(private val l: List<Match>, private val chans: List<Channel>) {
            internal class Want(val x: Match) { val a = Fixture.names(x.home); val b = Fixture.names(x.away) }
            internal val open = l.map(::Want); internal val seen = java.util.IdentityHashMap<List<Programme>, List<Pair<Int, Programme>>>(); internal var named: Map<String, List<Int>>? = null
            internal val byKey by lazy { chans.groupBy { chanKey(it.n) } }
            /** Antes de mirar un texto a fondo: ¿lleva la palabra más larga de alguno de los locales y de alguno de los visitantes? De una pasada y sin crear nada: por aquí pasa la guía entera.
             *  Cada palabra se reconoce por su huella ([mark]); si dos coinciden, solo se mira un texto de más. */
            private val mark = ByteArray(4096).also { m -> fun put(names: List<String>, bit: Int) { for (n in names) { val w = n.trim().split(' ').maxByOrNull { it.length }.orEmpty(); if (w.isNotEmpty()) { val h = w.hashCode() and 4095; m[h] = (m[h].toInt() or bit).toByte() } } }
                for (w in open) { put(w.a, 1); put(w.b, 2) } }
            internal fun maybe(s: String) = look(s, false)
            private fun look(s: String, plain: Boolean): Boolean { var h = 0; var n = 0; var got = 0
                for (i in 0..s.length) { var c = if (i < s.length) s[i] else ' '
                    if (c.code > 127) { if (!plain) return look(norm(s), true); c = ' ' }
                    if (c in 'A'..'Z') c += 32
                    if (c in 'a'..'z' || c in '0'..'9') { h = 31 * h + c.code; n++ } else if (n > 0) { got = got or mark[h and 4095].toInt(); if (got == 3) return true; h = 0; n = 0 } }
                return false }
            internal fun fits(m: List<Match>, c: List<Channel>) = c === chans && m.size == l.size && m.indices.all { val a = m[it]; val b = l[it]; a.id == b.id && a.at == b.at && a.home.n == b.home.n && a.home.s == b.home.s && a.away.n == b.away.n && a.away.s == b.away.s && a.comp == b.comp }
        }
        /** Lo elegido a mano va primero; luego, los grupos elegidos ([my]), los canales de España y los demás. Dentro de cada parte, los favoritos, los que se usan y, a igualdad, el de más calidad. */
        fun finder(l: List<Match>, chans: List<Channel>, guide: (Channel) -> List<Programme>, picks: Map<String, String> = emptyMap(), fav: Set<String> = emptySet(), rec: List<String> = emptyList(), now: Long = System.currentTimeMillis(), lands: Map<String, Int> = emptyMap(), my: Set<String> = emptySet(), memo: Memo = Memo(l, chans)): Map<String, List<Shown>> {
            if (l.isEmpty()) return emptyMap(); val open = memo.open; val from = l.minOf { it.at } - 100 * 60_000L; val to = l.maxOf { it.at } + 25 * 60_000L; val hits = HashMap<String, LinkedHashMap<String, Shown>>()
            fun add(x: Match, c: Channel, p: Programme?) { hits.getOrPut(x.id) { LinkedHashMap() }.let { h -> if (h[c.k]?.pr == null) h[c.k] = Shown(c, p) } }
            // La misma programación se repite en cada calidad del canal: el texto se mira una sola vez.
            fun scan(g: List<Programme>, c: Channel): List<Pair<Int, Programme>> = memo.seen.getOrPut(g) { val out = ArrayList<Pair<Int, Programme>>()
                for (p in g) { if (p.start < from) continue; if (p.start > to) break
                    var near: ArrayList<Int>? = null; for (i in open.indices) if (Fixture.fits(open[i].x, p)) { val o = near ?: ArrayList<Int>().also { near = it }; o += i }
                    val some = near ?: continue; val desc = p.desc.take(300); if (!memo.maybe(p.title) && !memo.maybe(desc)) continue
                    val t = Fixture.words(p.title); val d = Fixture.words(desc); val name = Fixture.words(c.n)
                    for (i in some) { val w = open[i]; if ((Fixture.both(t, w.a, w.b) || Fixture.both(d, w.a, w.b, true)) && Fixture.good(w.x, t, if (w.x.comp.women) d + name else name)) out += i to p } }
                out }
            // Canales de un solo partido: «Real Madrid vs Betis 21:00».
            val named = memo.named ?: chans.mapNotNull { c -> if (c.n.length <= 9 || !memo.maybe(c.n)) null else { val n = Fixture.words(c.n); open.indices.filter { Fixture.both(n, open[it].a, open[it].b) && Fixture.good(open[it].x, n) }.takeIf { it.isNotEmpty() }?.let { c.k to it } } }.toMap().also { memo.named = it }
            for (c in chans) { val g = guide(c); if (g.isNotEmpty()) for ((i, p) in scan(g, c)) add(l[i], c, p)
                named[c.k]?.forEach { i -> if (l[i].at - now in -4 * HOUR..30 * HOUR) add(l[i], c, null) } }
            // Las demás calidades del mismo canal, si no tienen guía propia. «DAZN 1» y «PT | DAZN 1» no son el mismo.
            for (h in hits.values) for (s in h.values.toList()) if (s.pr != null) chanKey(s.ch.n).takeIf { it.length >= 3 }?.let { k -> memo.byKey[k]?.forEach { c -> if (c.k !in h && home(c.n) == home(s.ch.n) && guide(c).isEmpty()) h[c.k] = Shown(c, s.pr) } }
            val all = if (l.any { it.id in picks }) chans.associateBy { it.k } else emptyMap()
            // Un canal de otro país nunca pasa por delante de uno de aquí, aunque sea el último que se vio.
            fun part(c: Channel) = if (c.g in my) 0 else place(c.n, lands[c.g] ?: 0).let { if (it > 0 || it == 0 && c.k in fav) 1000 else if (it == 0) 2000 else 3000 }
            fun rank(c: Channel) = part(c) + (if (c.k in fav) 0 else if (c.k in rec) 100 else 200) + (if (SPAIN.containsMatchIn(Fixture.words(c.n))) 0 else if (ABROAD.containsMatchIn(norm(c.n))) 20 else 10) + (if (SPORT.containsMatchIn(Fixture.words(c.n))) 0 else 5) + 4 - grade(c.n)
            return l.mapNotNull { x -> val h = hits[x.id].orEmpty(); val my = picks[x.id]?.let { all[it] }?.let { h[it.k] ?: Shown(it) }; val rest = h.values.filter { it.ch.k != my?.ch?.k }.sortedBy { rank(it.ch) }; val r = listOfNotNull(my) + rest; if (r.isEmpty()) null else x.id to r.take(12) }.toMap()
        }
    }
}
