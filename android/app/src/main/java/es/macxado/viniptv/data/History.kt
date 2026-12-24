package es.macxado.viniptv.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/* Lo que ha hecho un jugador en toda su carrera. ESPN lo da en trozos: una competición, una temporada y un equipo. */

/** Lo de una temporada de una competición con un equipo. */
class Leg(val slug: String, val year: Int, val team: String, val st: Map<String, Int>)
/** Una fila de la carrera. [known] es falso si ESPN no tiene sus números. */
class Tally(val n: String, val team: Team?, private val st: Map<String, Int>?) { val known get() = st != null; operator fun get(k: String) = st?.get(k) ?: 0 }
/** [all]: clubes y selección absoluta; sin amistosos de club ni categorías inferiores. [teams] lleva los años y también las inferiores. */
class History(val all: Tally, val teams: List<Pair<Tally, String>>, val seasons: List<Tally>, val comps: List<Tally>) { val empty get() = all["appearances"] == 0 && teams.none { it.first["appearances"] > 0 } }

object EspnPast {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }; private const val CORE = "https://sports.core.api.espn.com"
    /** Qué competiciones, temporadas y equipos hay. */
    fun log(id: String) = "$CORE/v2/sports/soccer/athletes/$id/statisticslog"
    /** Todas las temporadas de una competición de una vez. Si una tiene varias fases (la MLS) o cambió de equipo a mitad, solo trae la última: entonces, [part]. */
    fun seasons(slug: String, id: String) = "$CORE/v3/sports/soccer/$slug/athletes/$id/statisticslog?enable=statistics&limit=100"
    fun part(p: Part, id: String) = "$CORE/v2/sports/soccer/leagues/${p.slug}/seasons/${p.year}/types/${p.type}/teams/${p.team}/athletes/$id/statistics/1"
    fun league(slug: String) = "$CORE/v2/sports/soccer/leagues/$slug?lang=es&region=es"

    data class Part(val slug: String, val year: Int, val type: String, val team: String)
    private val REF = Regex("leagues/([^/]+)/seasons/(\\d+)/types/(\\d+)/teams/(\\d+)/athletes/")
    fun parts(t: String): List<Part> = json.parseToJsonElement(t).obj()?.get("entries").items().flatMap { it.obj()?.get("statistics").items() }.filter { it.str("type") == "team" }
        .mapNotNull { REF.find(it.obj()?.get("statistics").str("\$ref"))?.destructured?.let { (s, y, k, m) -> Part(s, y.toInt(), k, m) } }.distinct().filter { !FUN.containsMatchIn(it.slug) }
    private val KEYS = setOf("appearances", "starts", "minutes", "totalGoals", "goalAssists", "yellowCards", "redCards", "saves", "goalsConceded", "cleanSheet")
    fun years(t: String): Map<Int, Map<String, Int>> = json.parseToJsonElement(t).obj()?.get("items").items().mapNotNull { x -> val y = x.str("id").toIntOrNull() ?: return@mapNotNull null
        val m = HashMap<String, Int>(); x.obj()?.get("statistics").obj()?.get("total").obj()?.values?.forEach { g -> g.obj()?.forEach { (k, v) -> if (k in KEYS) v.str("value").toDoubleOrNull()?.let { m[k] = it.toInt() } } }; if (m.isEmpty()) null else y to m }.toMap()
    fun ints(m: Map<String, Double>) = m.filterKeys { it in KEYS }.mapValues { it.value.toInt() }

    /** Amistosos y trofeos de verano: no cuentan. */
    private val FUN = Regex("^club\\.friendly|^friendly\\.|^nonfifa|gamper|world_challenge|champs_cup|football_challenge|club_challenge|u20\\.intercontinental")
    private val YOUNG = Regex("u1[5-9]|u2[0-3]|toulon"); private val SUB = Regex(" sub-\\d\\d$")
    /** Ligas que van con el año natural. */
    private val NATURAL = setOf("usa.", "bra.", "arg.", "chi.", "uru.", "par.", "per.", "col.", "ven.", "ecu.", "bol.", "nor.", "swe.", "jpn.", "chn.", "can.", "kor.", "fin.", "irl.")
    private val NAMES = listOf("^fifa\\.worldq|^fifa\\.wcq" to "Clasificación Mundial", "^fifa\\.wworldq|^fifa\\.wwcq" to "Clasificación Mundial femenino", "^fifa\\.friendly" to "Amistosos", "olympicsq" to "Preolímpico", "olympics" to "Juegos Olímpicos", "^fifa\\.confed" to "Copa Confederaciones", "^fifa\\.intercontinental" to "Intercontinental", "shebelieves" to "SheBelieves Cup", "arnold" to "Arnold Clark Cup", "finalissima" to "Finalissima",
        "^uefa\\.euroq" to "Clasificación Eurocopa", "^uefa\\.weuroq" to "Clasificación Eurocopa femenina", "^uefa\\.weuro" to "Eurocopa femenina", "^uefa\\.w\\.nations" to "Liga de Naciones femenina", "^uefa\\.w\\.europa" to "Europa Cup femenina", "^uefa\\.uefa" to "Copa de la UEFA", "^uefa\\.champions_qual" to "Previa de Champions", "^uefa\\.wchampions_qual" to "Previa de Champions femenina", "^uefa\\.europa_qual" to "Previa de Europa League", "^uefa\\.europa\\.conf_qual" to "Previa de Conference League",
        "^esp\\.copa_de_la_reina" to "Copa de la Reina", "^eng\\.charity" to "Community Shield", "^eng\\.trophy" to "EFL Trophy", "^eng\\.3" to "League One", "^eng\\.4" to "League Two", "^eng\\.5" to "National League", "^eng\\.w\\.1" to "Liga inglesa femenina", "^eng\\.w\\.fa" to "FA Cup femenina", "^eng\\.w\\.league" to "Copa de la Liga femenina", "^fra\\.2" to "Ligue 2", "^fra\\.w\\.1" to "Liga francesa femenina", "coupe_de_la_ligue" to "Copa de la Liga francesa", "^fra\\.super" to "Supercopa de Francia", "^ita\\.2" to "Serie B", "^ita\\.super" to "Supercopa de Italia", "^ger\\.2$" to "2. Bundesliga", "^ger\\.super" to "Supercopa de Alemania",
        "^por\\.taca" to "Copa de Portugal", "^ned\\.2" to "Segunda neerlandesa", "^ned\\.cup" to "Copa neerlandesa", "^ned\\.super" to "Supercopa neerlandesa", "^bel\\.1" to "Liga belga", "^gre\\.1" to "Liga griega", "^sui\\.1" to "Liga suiza", "^aut\\.1" to "Liga austriaca", "^den\\.1" to "Liga danesa", "^swe\\.1$" to "Liga sueca", "^nor\\.1$" to "Liga noruega", "^rus\\.1$" to "Liga rusa", "^cyp\\.1" to "Liga chipriota", "promotion|playoff" to "Promoción",
        "^usa\\.open" to "US Open Cup", "^usa\\.nwsl$" to "NWSL", "^concacaf\\.leagues\\.cup" to "Leagues Cup", "^campeones" to "Campeones Cup", "^concacaf\\.champions" to "Champions de la Concacaf", "^concacaf\\.gold" to "Copa Oro", "^conmebol\\.recopa" to "Recopa Sudamericana", "^arg\\.copa" to "Copa argentina", "^chi\\.1$" to "Liga chilena", "^col\\.1$" to "Liga colombiana", "^uru\\.1$" to "Liga uruguaya", "^par\\.1$" to "Liga paraguaya", "^per\\.1$" to "Liga peruana", "^ecu\\.1$" to "Liga ecuatoriana", "^ven\\.1$" to "Liga venezolana", "^bol\\.1$" to "Liga boliviana", "^bra\\.2" to "Serie B de Brasil", "camp\\.paulista" to "Campeonato Paulista", "camp\\.carioca" to "Campeonato Carioca", "camp\\.gaucho" to "Campeonato Gaúcho", "camp\\.mineiro" to "Campeonato Mineiro",
        "^caf\\.nations_qual" to "Clasificación Copa África", "^caf\\.nations" to "Copa África", "^afc\\.asian" to "Copa Asia", "^afc\\.champions" to "Champions asiática", "^ksa\\.kings" to "Copa saudí", "^jpn\\.1" to "Liga japonesa", "^aus\\.1" to "Liga australiana").map { (k, v) -> Regex(k) to v }
    /** Nulo si hay que preguntarlo. */
    fun name(slug: String): String? = NAMES.firstOrNull { it.first.containsMatchIn(slug) }?.second ?: COMPS.firstOrNull { it.slug == slug }?.n

    /** [names]: las competiciones que [name] no conoce. [more]: equipos que faltan en [past]. */
    fun build(legs: List<Leg>, past: List<Stint>, more: List<Team> = emptyList(), names: Map<String, String> = emptyMap()): History {
        val teams = (past.map { it.team } + more).distinctBy { it.id }; val order = teams.withIndex().associate { it.value.id to it.index }; val who = teams.associateBy { it.id }; val years = past.associate { it.team.id to it.years }
        fun sum(l: List<Leg>): Map<String, Int> { val m = HashMap<String, Int>(); l.forEach { g -> g.st.forEach { (k, v) -> m[k] = (m[k] ?: 0) + v } }; return m }
        fun young(g: Leg) = YOUNG.containsMatchIn(g.slug) || who[g.team]?.let { SUB.containsMatchIn(it.n) } == true
        val by = legs.groupBy { it.team }; val top = legs.filter { !young(it) }; val natural = by.filterValues { l -> l.any { it.slug.take(4) in NATURAL } }.keys
        // En las selecciones, el año que da ESPN es el de la competición, no el del partido: no valdría como temporada.
        val clubs = top.filter { who[it.team]?.land != true }.groupBy { it.year to it.team }.toList().sortedWith(compareByDescending<Pair<Pair<Int, String>, List<Leg>>> { it.first.first }.thenBy { order[it.first.second] ?: 99 })
        return History(Tally("", null, sum(top)), teams.map { t -> Tally(t.n, t, by[t.id]?.let(::sum)) to years[t.id].orEmpty() },
            clubs.map { (k, l) -> val (y, t) = k; Tally(if (t in natural) "$y" else "$y-${"${(y + 1) % 100}".padStart(2, '0')}", who[t], sum(l)) }.filter { it["appearances"] > 0 },
            top.groupBy { name(it.slug) ?: names[it.slug] ?: "Otras" }.map { (n, l) -> Tally(n, null, sum(l)) }.filter { it["appearances"] > 0 }.sortedByDescending { it["appearances"] }) }
}

/** Un jugador encontrado en el buscador. [women]: juega en un equipo femenino, que se llama igual que el masculino. */
class Found(val who: Player, val team: Team, val women: Boolean)
/** Los que mejor casan con lo escrito, los primeros: la palabra entera, luego como empieza. */
internal fun List<Found>.best(q: String): List<Found> { val ask = norm(q).split(' ').filter { it.isNotEmpty() }
    return sortedBy { f -> val w = norm(f.who.n).split(' ', '-', '\''); ask.maxOfOrNull { a -> if (a in w) 0 else if (w.any { it.startsWith(a) }) 1 else if (w.any { a in it }) 2 else 3 } ?: 3 } }
