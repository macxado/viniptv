package es.macxado.viniptv.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/* La ficha de un club: plantilla, estadísticas, calendario y alineaciones, con los datos públicos de ESPN. */

enum class Role(private val men: String, private val women: String, private val man: String, private val woman: String) {
    GOAL("Porteros", "Porteras", "Portero", "Portera"), BACK("Defensas", "Defensas", "Defensa", "Defensa"), MID("Centrocampistas", "Centrocampistas", "Centrocampista", "Centrocampista"), FRONT("Delanteros", "Delanteras", "Delantero", "Delantera");
    fun all(w: Boolean) = if (w) women else men; fun one(w: Boolean) = if (w) woman else man }
/** [st]: lo que lleva esta temporada en la competición; nulo si ESPN no lo sabe. */
class Player(val id: String, val n: String, val s: String, val num: String, val role: Role, val age: Int, val land: String, val flag: String, private val st: Map<String, Int>?) {
    val known get() = st != null; operator fun get(k: String) = st?.get(k) ?: 0 }
/** [year]: cómo llama ESPN a la temporada; [season], como se lee: «2026-27». */
class Squad(val year: String, val season: String, val l: List<Player>)
/** Un jugador en un partido. [swap]: por quién entró o quién entró por él. */
class Man(val id: String, val n: String, val num: String, val pos: String, val starter: Boolean, val came: Boolean, val left: Boolean, val swap: String, val goals: Int, val yellow: Boolean, val red: Boolean) {
    /** En el campo solo cabe el apellido. */
    val short get() = n.substringAfter(". ") }
class Lineup(val form: String, val men: List<Man>) {
    /** Los titulares por líneas, del portero a los delanteros, y cada una de izquierda a derecha. */
    val rows: List<List<Man>> by lazy { rows(form, men.filter { it.starter }) }
    val came get() = men.filter { it.came }; val bench get() = men.filter { !it.starter && !it.came }
    companion object {
        private fun depth(p: String) = when (p.substringBefore('-')) { "G" -> 0; "SW" -> 9; "CD", "D" -> 10; "LB", "RB" -> 12; "LWB", "RWB" -> 18; "DM", "LDM", "RDM" -> 20; "AM", "LAM", "RAM" -> 40; "LCF", "RCF", "SS" -> 45; "LF", "RF", "LW", "RW" -> 47; "F", "CF", "S", "ST" -> 50; else -> 30 }
        private fun side(p: String) = when { p.endsWith("-L") -> -1; p.endsWith("-R") -> 1; p.startsWith("L") -> -2; p.startsWith("R") -> 2; else -> 0 }
        /** El dibujo dice cuántos hay en cada línea; la posición de cada uno, en cuál va. Si no cuadran, manda la posición. */
        fun rows(form: String, l: List<Man>): List<List<Man>> { val k = l.sortedBy { depth(it.pos) }; val (g, out) = k.partition { it.pos == "G" }; val n = form.split('-').mapNotNull { it.trim().toIntOrNull() }
            val r = if (n.isNotEmpty() && n.sum() == out.size) { var i = 0; n.map { c -> out.subList(i, i + c).also { i += c } } } else out.groupBy { (depth(it.pos) + 4) / 10 }.values.toList()
            return (listOf(g) + r).filter { it.isNotEmpty() }.map { x -> x.sortedBy { side(it.pos) } } } }
}
/** [done], lo último primero; [next], lo más cercano primero. */
class Games(val done: List<Match>, val next: List<Match>) {
    /** Los partidos cuya alineación puede interesar: el que se juega o está a punto, y los últimos. */
    fun shown(now: Long): List<Match> = next.filter { it.state == When.LIVE || it.state == When.NEXT && !it.off && it.at - now in -3 * 3_600_000L..75 * 60_000L }.take(1) + done.filter { !it.off && it.score != null }.take(8) }

/** Cómo le fue a un equipo: 1 ganó, 0 empató, -1 perdió. En los penaltis gana quien los gana. */
fun Match.result(id: String): Int? { val s = score ?: return null; val k = if (home.id == id) 1 else -1; val d = { p: Pair<Int, Int> -> (p.first - p.second) * k }
    val x = d(s).let { if (it == 0) pens?.let(d) ?: 0 else it }; return if (x > 0) 1 else if (x < 0) -1 else 0 }
fun Match.rival(id: String) = if (home.id == id) away else home

/** Lo que hizo un jugador en una competición. [team]: con quién, si no es el equipo de la ficha. */
class Split(val n: String, val team: String, private val st: Map<String, Int>) { operator fun get(k: String) = st[k] ?: 0 }
/** Un partido de un jugador. [res]: 1 ganó su equipo, 0 empató, -1 perdió. */
class Outing(val id: String, val at: Long, val comp: String, val rival: Team, val home: Boolean, val score: String, val res: Int, val started: Boolean, private val st: Map<String, Int>) { operator fun get(k: String) = st[k] ?: 0; fun named(t: Team) = Outing(id, at, comp, t, home, score, res, started, st) }
/** Es una selección. */
val Team.land get() = "/countries/" in logo
/** Un equipo de su carrera y los años que estuvo. */
class Stint(val team: Team, val years: String)
class Career(val splits: List<Split>, val last: List<Outing>)
class Bio(val n: String, val born: String, val tall: String, val weight: String)

/** Foto libre de un jugador. [by]: autor y licencia, que hay que citar siempre. */
class Photo(val url: String, val by: String, val page: String)
/** Las fotos son de Wikimedia Commons; Wikidata dice cuál es la de cada jugador de ESPN. No todos tienen. */
object Commons {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }; private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    fun find(ids: List<String>) = "https://query.wikidata.org/sparql?format=json&query=" + enc("SELECT ?e ?i WHERE { VALUES ?e { ${ids.filter { x -> x.all { it.isDigit() } }.joinToString(" ") { "\"$it\"" }} } ?p wdt:P3681 ?e ; wdt:P18 ?i }")
    fun info(files: List<String>) = "https://commons.wikimedia.org/w/api.php?action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=500&iiextmetadatafilter=Artist%7CLicenseShortName&titles=" + files.joinToString("%7C") { "File:" + enc(it) }
    /** Jugador → archivo. */
    fun files(t: String): Map<String, String> = json.parseToJsonElement(t).obj()?.get("results").obj()?.get("bindings").items().mapNotNull { b -> val e = b.obj()?.get("e").str("value"); val f = b.obj()?.get("i").str("value").substringAfterLast('/')
        if (e.isEmpty() || f.isEmpty()) null else e to java.net.URLDecoder.decode(f.replace("+", "%2B"), "UTF-8").replace('_', ' ') }.reversed().toMap()
    private val TAG = Regex("<[^>]*>"); private val SPACE = Regex("\\s+")
    private fun plain(s: String) = s.replace(TAG, "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#039;", "'").replace("&nbsp;", " ").replace(SPACE, " ").trim()
    /** Archivo → foto. Sin autor o licencia no se puede usar. */
    fun photos(t: String): Map<String, Photo> = json.parseToJsonElement(t).obj()?.get("query").obj()?.get("pages").items().mapNotNull { p -> val i = p.obj()?.get("imageinfo").items().firstOrNull(); val x = i.obj()?.get("extmetadata")
        val u = i.str("thumburl").substringBefore('?'); val by = plain(x.obj()?.get("Artist").str("value")).take(60); val lic = plain(x.obj()?.get("LicenseShortName").str("value"))
        if (!u.startsWith("https://") || by.isEmpty() || lic.isEmpty()) null else p.str("title").substringAfter(':') to Photo(u, "$by, $lic", i.str("descriptionurl")) }.toMap()
}

object EspnClub {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }; private const val SITE = "https://site.api.espn.com/apis/site/v2/sports/soccer"; private const val ES = "lang=es&region=es"
    fun roster(slug: String, id: String) = "$SITE/$slug/teams/$id/roster?$ES"
    /** Sin el año, de algunas ligas no llega nada. */
    fun games(id: String, year: String, next: Boolean) = "$SITE/all/teams/$id/schedule?" + (if (year.isEmpty()) "" else "season=$year&") + (if (next) "fixture=true&" else "") + ES
    fun stats(slug: String, id: String, year: String) = "https://sports.core.api.espn.com/v2/sports/soccer/leagues/$slug/seasons/$year/types/1/teams/$id/statistics"
    /** Sin idioma: en español cambian las siglas de las posiciones. */
    fun match(id: String) = "$SITE/all/summary?event=$id"

    private const val WEB = "https://site.web.api.espn.com/apis/common/v3/sports/soccer"; private const val CORE = "https://sports.core.api.espn.com/v2/sports/soccer"
    fun careerOf(slug: String, id: String) = "$WEB/$slug/athletes/$id/overview?$ES"
    fun pastOf(slug: String, id: String) = "$WEB/$slug/athletes/$id/bio?$ES"
    fun personOf(id: String) = "$CORE/athletes/$id?$ES"
    fun numbers(slug: String, id: String, year: String) = "$CORE/leagues/$slug/seasons/$year/types/1/athletes/$id/statistics"

    private val YEAR = Regex("^\\d{4}(-\\d{2,4})? "); private val SPAN = Regex("(\\d{4})-(\\d{4}|[A-Z]+)")
    /** ESPN mezcla idiomas y a veces se equivoca de identificador, así que manda el nombre. */
    private val COMP = listOf("women.*champions" to "Champions femenina", "women.*europa" to "Europa Cup femenina", "wwc qual|women.*world cup qual" to "Clasificación Mundial femenino", "women.*world cup" to "Mundial femenino", "women.*(friendly|nations)|amistoso.*femenino" to "Selección femenina", "(under-|u-?|sub-)21.*(friendly|amistoso)|amistoso.*sub-21" to "Amistosos sub-21",
        "euro.* (u|sub-)19" to "Eurocopa sub-19", "euro.* (u|sub-)21" to "Eurocopa sub-21", "(copa mundial|world cup).* ?(u-?|sub-)(17|20)" to "Mundial juvenil", "u20 intercontinental" to "Intercontinental sub-20", "intercontinental" to "Intercontinental", "^(uefa )?champions league$" to "Champions League", "^(uefa )?europa league$|liga europa" to "Europa League", "conference league" to "Conference League", "^(uefa )?nations league$|liga de naciones" to "Liga de Naciones",
        "world cup qual|clasificación.*mundial" to "Clasificación Mundial", "club world cup|mundial de clubes" to "Mundial de Clubes", "fifa world cup|^copa mundial" to "Mundial", "friendly|amistoso" to "Amistosos", "uefa super cup|supercopa de (la uefa|europa)" to "Supercopa de Europa", "laliga 2|segunda división de españa" to "LaLiga 2", "laliga" to "LaLiga", "spanish liga f|^liga f$" to "Liga F", "copa de la reina" to "Copa de la Reina", "copa del rey" to "Copa del Rey", "spanish super|supercopa de españa" to "Supercopa de España",
        "english premier|liga premier|^premier league$" to "Premier League", "carabao" to "Copa de la Liga inglesa", "community shield" to "Community Shield", "italian serie a|^serie a$" to "Serie A", "(italian|^) ?serie b|serie b de italia" to "Serie B", "coppa italia" to "Copa de Italia", "supercoppa|supercopa de italia" to "Supercopa de Italia", "2\\. bundesliga" to "2. Bundesliga", "bundesliga" to "Bundesliga", "german cup" to "Copa de Alemania", "german super" to "Supercopa de Alemania", "ligue 1" to "Ligue 1", "ligue 2" to "Ligue 2", "coupe de france" to "Copa de Francia", "french super" to "Supercopa de Francia",
        "liga portugal|portuguese (primeira )?liga" to "Liga portuguesa", "eredivisie" to "Liga neerlandesa", "^mls$|major league soccer" to "MLS", "open cup" to "US Open Cup", "brasil.* b$" to "Serie B de Brasil", "copa do bra" to "Copa de Brasil", "afcon qual|africa cup.*qual" to "Clasificación Copa África", "africa cup" to "Copa África").map { (k, v) -> Regex(k) to v }
    internal fun compName(slug: String, n: String): String { val x = n.replace(YEAR, ""); val low = x.lowercase(); return COMP.firstOrNull { it.first.containsMatchIn(low) }?.second ?: COMPS.firstOrNull { it.slug == slug }?.n ?: x }
    private fun pairs(names: List<String>, v: JsonElement?) = names.zip(v.items().map { it.text() }).mapNotNull { (n, x) -> x.toIntOrNull()?.let { n to it } }.toMap()
    fun career(t: String, team: String): Career { val o = json.parseToJsonElement(t).obj(); val s = o?.get("statistics"); val names = s.obj()?.get("names").items().map { it.text() }
        val teams = s.obj()?.get("filters").items().firstOrNull { it.str("name") == "team" }.obj()?.get("options").items().associate { it.str("value") to it.str("displayValue") }
        val splits = s.obj()?.get("splits").items().map { x -> val i = x.str("teamId"); (i == team) to Split(compName(x.str("leagueSlug"), x.str("displayName")), if (i == team) "" else teams[i].orEmpty(), pairs(names, x.obj()?.get("stats"))) }
        val g = o?.get("gameLog"); val ev = g.obj()?.get("events").obj()
        val last = g.obj()?.get("statistics").items().flatMap { b -> val k = b.obj()?.get("names").items().map { it.text() }; b.obj()?.get("events").items().mapNotNull { e -> val x = ev?.get(e.str("eventId")) ?: return@mapNotNull null
            val h = x.str("homeTeamId") == x.obj()?.get("team").str("id"); val r = when (x.str("gameResult").uppercase()) { "G", "W" -> 1; "P", "L" -> -1; else -> 0 }; val st = e.obj()?.get("stats")
            Outing(x.str("id"), Espn.date(x.str("gameDate")), compName("", x.str("leagueName", "leagueShortName")), Espn.team(x.obj()?.get("opponent")), h, x.str("homeTeamScore") + "–" + x.str("awayTeamScore"), r, st.items().firstOrNull()?.text().orEmpty().let { it.startsWith("Tit") || it.startsWith("Sta") }, pairs(k, st)) } }
        return Career(splits.sortedByDescending { it.first }.map { it.second }, last.distinctBy { it.id }.sortedByDescending { it.at }) }
    /** Los años llegan por temporadas sueltas: las seguidas se juntan. */
    fun years(s: String): String { val r = ArrayList<IntArray>(); SPAN.findAll(s.replace(" ", "")).map { m -> intArrayOf(m.groupValues[1].toInt(), m.groupValues[2].toIntOrNull() ?: 9999) }.sortedBy { it[0] }.forEach { x -> val l = r.lastOrNull(); if (l != null && x[0] <= l[1] + 1) l[1] = maxOf(l[1], x[1]) else r += x }
        return r.joinToString(", ") { (a, b) -> if (b == 9999) "desde $a" else if (a == b) "$a" else "$a–$b" }.replaceFirstChar { it.uppercase() } }
    private val YOUTH = Regex(" (?:U|Sub[ -]?)(\\d\\d)$")
    /** Las selecciones juveniles llegan en inglés: toman el nombre de la absoluta, que lleva la misma bandera. */
    fun past(t: String): List<Stint> { val l = json.parseToJsonElement(t).obj()?.get("teamHistory").items().map { Espn.team(it) to years(it.str("seasons")) }.filter { it.first.n.isNotEmpty() }
        return l.map { (x, y) -> val u = YOUTH.find(x.n); Stint(if (u == null) x else x.copy(n = (l.firstOrNull { x.land && it.first.logo == x.logo && YOUTH.find(it.first.n) == null }?.first?.n ?: x.n.substring(0, u.range.first)) + " sub-" + u.groupValues[1]), y) } }
    fun person(t: String): Bio { val o = json.parseToJsonElement(t); return Bio(o.str("displayName"), longDate(o.str("dateOfBirth")), o.str("displayHeight").replace('.', ','), o.str("displayWeight")) }

    private fun JsonElement?.text() = (this as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
    private fun JsonElement?.int(k: String) = str(k).toDoubleOrNull()?.toInt() ?: 0
    private fun numbers(e: JsonElement?) = e.obj()?.get("splits").obj()?.get("categories").items().flatMap { it.obj()?.get("stats").items() }.mapNotNull { s -> s.str("value").toDoubleOrNull()?.let { s.str("name") to it } }.toMap()
    private val SEASON = Regex("^\\d{4}(-\\d\\d)?")
    private fun role(a: JsonElement?) = when (a.obj()?.get("position").str("name")) { "Goalkeeper" -> Role.GOAL; "Defender" -> Role.BACK; "Midfielder" -> Role.MID; else -> Role.FRONT }
    private fun land(a: JsonElement?) = a.str("citizenship").let { if (it == "USA") "Estados Unidos" else it }
    private fun flag(a: JsonElement?) = a.obj()?.get("flag").str("href").let { if ("/i/teamlogos/" in it) "https://a.espncdn.com/combiner/i?img=/i/teamlogos/" + it.substringAfter("/i/teamlogos/").substringBefore('?') + "&w=60&h=60" else it }
    fun seek(q: String) = Espn.seek(q).replace("type=team", "type=player")
    fun men(t: String): List<Found> = json.parseToJsonElement(t).obj()?.get("items").items().filter { it.str("sport") == "soccer" && it.str("type") == "player" }.mapNotNull { a -> val n = a.str("displayName"); val m = Espn.team(a.obj()?.get("teamRelationships").items().firstOrNull().obj()?.get("core")); if (n.isEmpty() || m.id.isEmpty()) null
        else Found(Player(a.str("id"), n, a.str("shortName").ifEmpty { n }, a.str("jersey"), role(a), 0, "", flag(a), null), m, Espn.women(a.str("defaultLeagueSlug").lowercase())) }.distinctBy { it.who.id }
    private val TEAM = Regex("/teams/(\\d+)")
    /** El jugador con lo que dice su propia ficha, y el número de su club: el buscador a veces da la selección. */
    fun whole(t: String, x: Player): Pair<Player, String> { val a = json.parseToJsonElement(t); return Player(x.id, a.str("displayName").ifEmpty { x.n }, a.str("shortName").ifEmpty { x.s }, a.str("jersey").ifEmpty { x.num }, role(a), a.int("age"), land(a), flag(a).ifEmpty { x.flag }, null) to TEAM.find(a.obj()?.get("defaultTeam").str("\$ref"))?.groupValues?.get(1).orEmpty() }
    fun squad(t: String): Squad { val o = json.parseToJsonElement(t).obj(); val s = o?.get("season")
        return Squad(s.str("year"), SEASON.find(s.str("displayName", "name"))?.value ?: s.str("year"), o?.get("athletes").items().mapNotNull { a -> val n = a.str("displayName"); if (n.isEmpty()) return@mapNotNull null
            
            Player(a.str("id"), n, a.str("shortName").ifEmpty { n }, a.str("jersey"), role(a), a.int("age"), land(a), flag(a),
                numbers(a.obj()?.get("statistics")).takeIf { it.isNotEmpty() }?.mapValues { it.value.toInt() }) }
            .sortedWith(compareBy({ it.role }, { it.num.toIntOrNull() ?: 999 }))) }
    fun stats(t: String): Map<String, Double> = numbers(json.parseToJsonElement(t))
    /** La alineación de un equipo en un partido; nula si aún no se sabe. */
    fun lineup(t: String, team: String): Lineup? { val r = json.parseToJsonElement(t).obj()?.get("rosters").items().firstOrNull { it.obj()?.get("team").str("id") == team } ?: return null
        val men = r.obj()?.get("roster").items().mapNotNull { p -> val a = p.obj()?.get("athlete"); val n = a.str("shortName", "displayName"); if (n.isEmpty()) return@mapNotNull null
            val st = p.obj()?.get("stats").items().associate { it.str("name") to it.int("value") }; val yes = { k: String -> p.str(k) == "true" }
            Man(a.str("id"), n, p.str("jersey"), p.obj()?.get("position").str("abbreviation"), yes("starter"), yes("subbedIn"), yes("subbedOut"), p.obj()?.get(if (yes("subbedIn")) "subbedInFor" else "subbedOutFor").obj()?.get("athlete").str("displayName"), st["totalGoals"] ?: 0, (st["yellowCards"] ?: 0) > 0, (st["redCards"] ?: 0) > 0) }
        return Lineup(r.str("formation"), men).takeIf { l -> l.men.count { it.starter } >= 7 } }
}

/** Una cifra. [part]: de 0 a 1, para las que son un porcentaje. */
class Figure(val n: String, val v: String, val note: String = "", val part: Float? = null)
/** [some]: callar lo que esté a cero, que en muchas ligas es que no se sabe. */
private class Sums(val m: Map<String, Double>, val some: Boolean) { val pj = m["appearances"] ?: 0.0
    fun i(k: String) = m[k]?.toInt()?.takeIf { !some || it > 0 }
    fun pc(a: Double) = Figure("", rating((a * 100).toFloat()).removeSuffix(",0") + " %", part = a.toFloat())
    fun total(n: String, k: String, each: Boolean = true) = i(k)?.let { Figure(n, num(it), if (each && it > 0) rating((it / pj).toFloat()) + " por partido" else "") }
    fun part(n: String, a: String, b: String) = m[b]?.takeIf { it > 0 }?.let { all -> m[a]?.let { x -> pc((x / all).coerceIn(0.0, 1.0)).let { Figure(n, it.v, "${num(x.toInt())} de ${num(all.toInt())}", it.part) } } }
    val penalties get() = m["penaltyKickShots"]?.toInt()?.takeIf { it > 0 }?.let { Figure("Penaltis marcados", "${m["penaltyKickGoals"]?.toInt() ?: 0} de $it") } }
/** Las estadísticas de un equipo por apartados, con solo lo que se sabe. */
fun figures(m: Map<String, Double>): List<Pair<String, List<Figure>>> { val s = Sums(m, false); if (s.pj < 1) return emptyList()
    return with(s) { listOf(
        "Ataque" to listOfNotNull(total("Goles", "totalGoals"), m["avgExpectedGoals"]?.takeIf { it > 0 }?.let { Figure("Goles esperados", rating(it.toFloat()), "por partido") }, total("Tiros", "totalShots"), part("Tiros a puerta", "shotsOnTarget", "totalShots"), total("Ocasiones claras", "bigChanceCreated"), total("Asistencias", "goalAssists", false), total("Goles de cabeza", "headedGoals", false), penalties, total("Tiros al palo", "shotsOnPost", false)),
        "Juego" to listOfNotNull(m["possessionPct"]?.takeIf { it > 0 }?.let { pc(it / 100).let { x -> Figure("Posesión", x.v, part = x.part) } }, part("Pases acertados", "accuratePasses", "totalPasses"), part("Balones largos acertados", "accurateLongBalls", "totalLongBalls"), part("Centros acertados", "accurateCrosses", "totalCrosses"), total("Córners", "wonCorners")),
        "Defensa" to listOfNotNull(total("Goles en contra", "goalsConceded"), total("Porterías a cero", "cleanSheet", false), total("Paradas", "saves"), part("Entradas ganadas", "effectiveTackles", "totalTackles"), part("Duelos ganados", "duelsWon", "duels"), total("Intercepciones", "interceptions"), total("Despejes", "totalClearance"), total("Recuperaciones", "recoveries")),
        "Disciplina" to listOfNotNull(total("Faltas", "foulsCommitted"), total("Tarjetas amarillas", "yellowCards"), total("Tarjetas rojas", "redCards", false), total("Fueras de juego", "offsides"))).filter { it.second.isNotEmpty() } } }
/** Las de un jugador. Lo que está a cero no se enseña. */
fun figures(m: Map<String, Double>, role: Role): List<Pair<String, List<Figure>>> { val s = Sums(m, true); if (s.pj < 1) return emptyList(); val gk = role == Role.GOAL
    return with(s) { val goals = i("totalGoals"); val mins = i("minutes"); listOf(
        "Portería" to if (!gk) emptyList() else listOfNotNull(total("Paradas", "saves"), total("Goles en contra", "goalsConceded"), total("Porterías a cero", "cleanSheet", false), m["penaltyKicksFaced"]?.toInt()?.takeIf { it > 0 }?.let { Figure("Penaltis parados", "${m["penaltyKicksSaved"]?.toInt() ?: 0} de $it") }),
        "Ataque" to listOfNotNull(goals?.let { Figure("Goles", num(it), if (mins != null) "Uno cada ${num(mins / it)} minutos" else "") }, total("Asistencias", "goalAssists", false), total("Tiros", "totalShots"), part("Tiros a puerta", "shotsOnTarget", "totalShots"), total("Toques en el área rival", "touchesInOppBox"), total("Goles de cabeza", "headedGoals", false), penalties, total("Tiros al palo", "shotsOnPost", false)),
        "Juego" to listOfNotNull(total("Toques", "touches"), part("Pases acertados", "accuratePasses", "totalPasses"), total("Pases que acaban en tiro", "shotAssists"), total("Ocasiones claras creadas", "bigChanceCreated", false), part("Balones largos acertados", "accurateLongBalls", "totalLongBalls"), part("Centros acertados", "accurateCrosses", "totalCrosses")),
        "Defensa" to listOfNotNull(part("Duelos ganados", "duelsWon", "duels"), part("Entradas ganadas", "effectiveTackles", "totalTackles"), total("Intercepciones", "interceptions"), total("Despejes", "totalClearance"), total("Recuperaciones", "recoveries")),
        "Disciplina" to listOfNotNull(total("Faltas cometidas", "foulsCommitted"), total("Faltas recibidas", "foulsSuffered"), total("Tarjetas amarillas", "yellowCards", false), total("Tarjetas rojas", "redCards", false), total("Fueras de juego", "offsides"))).filter { it.second.isNotEmpty() } } }
