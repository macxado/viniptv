package es.macxado.viniptv

import es.macxado.viniptv.data.*
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.Base64

const val DEMO = "demo"
fun demoList() = Playlist(DEMO, "xtream", "Casa", "http://ejemplo.invalid:8080", "u", "p")
/** Proveedor inventado: responde como un panel Xtream, sin salir a la red. */
class DemoNet(var fail: Int = 0) : Net {
    override suspend fun part(url: String, ua: String, from: Long, max: Int) = Mkv.film().let { if (from >= it.size) ByteArray(0) else it.copyOfRange(from.toInt(), minOf(it.size, from.toInt() + max)) }
    val asked = java.util.Collections.synchronizedList(ArrayList<Pair<String, String>>())
    override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (InputStream) -> T): T {
        asked += url to ua; if (fail > 0) throw NetError("El servidor rechazó el acceso (HTTP $fail)", fail)
        return read(ByteArrayInputStream(body(url).toByteArray()))
    }
    private fun body(u: String): String {
        val act = Regex("action=(\\w+)").find(u)?.groupValues?.get(1).orEmpty(); fun q(k: String) = Regex("$k=(\\w+)").find(u)?.groupValues?.get(1)
        fun cats(l: List<String>, b: Int) = l.mapIndexed { i, n -> """{"category_id":"${b + i}","category_name":"$n"}""" }.joinToString(",", "[", "]")
        return when (act) {
            "" -> if ("player_api" in u) """{"user_info":{"auth":1,"status":"Active","exp_date":"1830000000","max_connections":"2","active_cons":1,"allowed_output_formats":["m3u8","ts"]},"server_info":{"timestamp_now":1700000000,"time_now":"2023-11-14 23:13:20"}}""" else ""
            "get_live_categories" -> cats(listOf("Generalistas", "Deportes", "Cine", "Infantil", "Documentales", "Música", "Noticias"), 10)
            "get_live_streams" -> (0 until 84).joinToString(",", "<br>Aviso de PHP\n[", "]") { i -> """{"num":${i + 1},"name":"${NAMES[i % 12]}${if (i > 11) " ${i / 12 + 1}" else ""}","stream_id":${1000 + i},"stream_icon":"${if (i % 7 != 5) "http://x/logo/${i % 12}.png" else ""}","epg_channel_id":null,"category_id":"${10 + i % 7}","tv_archive":${if (i % 3 == 0) 1 else 0},"tv_archive_duration":"7","custom":{"a":[1]}}""" }
            "get_short_epg" -> epg(q("stream_id")!!.toInt() - 1000); "get_simple_data_table" -> epg(q("stream_id")!!.toInt() - 1000, 4)
            "get_vod_categories" -> cats(listOf("Estrenos", "Drama", "Aventura", "Comedia"), 30)
            "get_vod_streams" -> (0 until 24).joinToString(",", "[", "]") { i -> """{"stream_id":${5000 + i},"name":"${FILMS[i % 12]}${if (i > 11) " II" else ""}","stream_icon":"http://x/poster/$i.jpg","category_id":"${30 + i % 3}","rating":"${5 + i % 5}.${i % 10}","year":"${2010 + i % 15}","container_extension":"mkv","added":"${System.currentTimeMillis() / 1000 - (i * 5 % 24) * 7 * 86_400L - 3600}"}""" }
            "get_series_categories" -> cats(listOf("Suspense", "Costa"), 50)
            "get_series" -> (0 until 9).joinToString(",", "[", "]") { i -> """{"series_id":${700 + i},"name":"${listOf("Costa Norte", "El Archivo", "Guardianes del puerto", "Marea baja", "La lonja", "Bruma", "Sal", "Ría abajo", "Faro 9")[i]}","cover":"http://x/poster/${40 + i}.jpg","category_id":"${50 + i % 2}","rating":"8.1","releaseDate":"2023-02-01","last_modified":"${System.currentTimeMillis() / 1000 - (i * 4 % 9) * 11 * 86_400L - 7200}"}""" }
            "get_vod_info" -> """{"info":{"plot":"Cuando el último barco de la temporada no vuelve a puerto, la hija del patrón revisa sus cuadernos y descubre que llevaba años señalando un lugar que no aparece en ninguna carta náutica.","genre":"Drama, Misterio","cast":"Carme Outeiro, Xoán Prieto, Lola Baamonde","director":"Marta Rial","youtube_trailer":"https://www.youtube.com/watch?v=abcdefghijk","releasedate":"2024-05-02","duration_secs":6840,"backdrop_path":["http://x/fondo/1.jpg"]},"movie_data":{"container_extension":"mp4"}}""".let { t -> if (q("vod_id") == "5006") t.replace("\"plot\":\"", "\"plot\":\"" + "La costa guarda más historias de las que caben en un cuaderno, y cada una empieza con la misma luz en el horizonte. ".repeat(6)) else t }
            "get_series_info" -> """{"info":{"plot":"Una patrulla costera investiga los naufragios que nadie quiere recordar.","genre":"Suspense","backdrop_path":"http://x/fondo/2.jpg"},"episodes":{${(1..3).joinToString(",") { s -> "\"$s\":" + (1..8).joinToString(",", "[", "]") { e -> """{"id":"${s * 100 + e}","episode_num":$e,"season":$s,"title":"Costa Norte - S0${s}E0$e - ${EPIS[(e + s) % 8]}","container_extension":"mkv","info":{"duration_secs":${2700 + e * 60},"plot":"Un hallazgo en la playa obliga a reabrir el caso."}}""" } }}}}"""
            else -> "[]"
        }
    }
    /** TMDB, OMDb y OpenSubtitles inventados. Con [keys] falso no aceptan ninguna clave. */
    var keys = true
    override suspend fun ask(url: String, headers: Map<String, String>, body: String?): String { asked += url to (body ?: ""); if (!keys) throw NetError("El servicio respondió HTTP 401", 401)
        fun film(i: Int) = """{"id":${900 + i},"title":"${FILMS[i]}","original_title":"${FILMS[i]}","release_date":"${2010 + i % 15}-05-01","media_type":"movie","popularity":${50 - i}}"""
        fun show(n: String) = """{"id":950,"name":"$n","original_name":"$n","first_air_date":"","media_type":"tv","popularity":9}"""
        val q = Regex("query=([^&]*)").find(url)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }.orEmpty()
        if ("espn.com" in url) return DemoFoot.reply(url)
        if ("wikidata.org" in url || "wikimedia.org" in url) return DemoFoot.photo(url)
        return when { "opensubtitles" in url && body != null -> """{"link":"https://x.invalid/s.srt","remaining":19}"""; "x.invalid" in url -> SRT
            "opensubtitles" in url -> """{"data":[{"attributes":{"language":"en","download_count":9000,"release":"El.relojero.1080p","files":[{"file_id":1}]}},{"attributes":{"language":"es","download_count":120,"release":"El.relojero.720p.WEB","files":[{"file_id":2}]}},{"attributes":{"language":"es","download_count":840,"release":"El.relojero.1080p.BluRay","hearing_impaired":true,"files":[{"file_id":3}]}}]}"""
            "omdbapi" in url -> """{"imdbRating":"8.1","Ratings":[{"Source":"Internet Movie Database","Value":"8.1/10"},{"Source":"Rotten Tomatoes","Value":"91%"}],"Response":"True"}"""
            "/configuration" in url -> "{}"; "/search/movie" in url -> FILMS.indices.filter { norm(FILMS[it]) == norm(q) }.joinToString(",", """{"results":[""", "]}") { film(it) }
            "/search/tv" in url -> """{"results":[${show(q)}]}"""; "/trending/movie" in url -> if ("page=1" in url) (0 until 12).joinToString(",", """{"results":[{"id":1,"title":"Estreno que nadie tiene","release_date":"2026-01-01"},""", "]}") { film((it * 5) % 12) } else """{"results":[]}"""
            "/trending/tv" in url -> if ("page=1" in url) """{"results":[${listOf("Bruma", "Sal", "Marea baja", "La lonja").joinToString(",") { show(it) }}]}""" else """{"results":[]}"""
            "combined_credits" in url -> """{"cast":[${film(1)},${film(4)},${film(7)},{"id":7,"title":"No está en la lista","release_date":"1999-01-01","media_type":"movie","popularity":99}],"crew":[]}"""
            "/movie/" in url || "/tv/" in url -> """{"id":900,"title":"x","overview":"Sinopsis de TMDB.","release_date":"2012-05-01","runtime":112,"vote_average":7.4,"backdrop_path":"/fondo.jpg","poster_path":"/poster/4.jpg","genres":[{"name":"Drama"},{"name":"Misterio"}],"external_ids":{"imdb_id":"tt0000001"},"videos":{"results":[{"site":"YouTube","type":"Trailer","iso_639_1":"en","key":"enenenenene"},{"site":"YouTube","type":"Trailer","iso_639_1":"es","key":"eseseseseses"}]},"credits":{"cast":[${CAST.withIndex().joinToString(",") { (i, n) -> """{"id":${70 + i},"name":"$n","character":"${listOf("Marta", "Inspector Rey", "Brais", "La jueza")[i % 4]}","profile_path":${if (i % 3 == 2) "null" else "\"/poster/$i.jpg\""}}""" }}],"crew":[{"job":"Director","name":"Iria Lago"}]},"recommendations":{"results":[${(5..9).joinToString(",") { film(it) }}]}}"""
            else -> "{}" } }
    /** Con partidos: los canales de deportes los llevan en la guía. */
    var foot = false
    private fun epg(id: Int, past: Int = 0): String {
        if (foot) DemoFoot.guide(id)?.let { l -> return l.joinToString(",", """{"epg_listings":[""", "]}") { (a, z, t) -> """{"start_timestamp":"${a / 1000}","stop_timestamp":"${z / 1000}","title":"${b(t)}","description":""}""" } }
        val h = 1800; val now = System.currentTimeMillis() / 1000; var t = now / h * h - h * 8 - id % 3 * 600 - past * 86_400
        return (0 until 40 + past * 28).joinToString(",", """{"epg_listings":[""", "]}") { i -> val d = listOf(h, 2 * h, 3 * h / 2, 3 * h)[(i * 7 + id) % 4]; val s = t; t += d
            """{"start_timestamp":"$s","stop_timestamp":"$t","title":"${b(PROGS[(i * 5 + id * 3) % PROGS.size])}","description":"${b("Un recorrido por la costa y sus oficios, con quienes siguen saliendo al mar cada madrugada. Hoy, los últimos carpinteros de ribera.")}"}""" }
    }
    private fun b(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
    companion object {
        val NAMES = listOf("Aurora Uno", "Balea TV", "Costa Deportes", "Duna Cine", "Estela Kids", "Faro Música", "Galaxia Docs", "Horizonte 24h", "Isla Cocina", "Jara Natura", "Kilómetro", "Lúa Galega")
        val FILMS = listOf("La última marea", "Niebla en Fisterra", "El relojero", "Ciudad sin mapas", "Verano del 89", "Bajo el faro", "Nueve días", "Tres hombres y un mapa", "Los balleneros", "Aguas negras", "Cartas a Terranova", "El temporal")
        val EPIS = listOf("La red vacía", "Viento del oeste", "El cuaderno", "Nadie en cubierta", "Bajamar", "Los de enfrente", "Señales", "La subasta")
        val CAST = listOf("Marta Souto", "Xoel Vidal", "Antía Rey", "Paco Lema", "Nerea Castro", "Breixo Pena", "Sabela Ríos", "Tomás Neira")
        const val SRT = "\uFEFF1\r\n00:00:01,000 --> 00:00:04,500\r\n<i>¿Quién anda ahí?</i>\r\n\r\n2\r\n00:41:58,000 --> 00:42:40,000\r\n—El barco no volvió.\r\n—Entonces iremos a buscarlo.\r\n"
        val PROGS = listOf("Informativo de la tarde", "Puertos del norte", "Tres hombres y un mapa", "El taller", "Los balleneros de Terranova", "Mercado central", "Noche de estrenos", "Faros de la Costa da Morte", "Liga: Costa contra Ribeira", "La cocina de Uxía", "Concierto en el muelle")
    }
}

/** Cabecera Matroska mínima, para probar el lector sin archivos de verdad. */
object Mkv {
    fun el(id: Long, vararg body: ByteArray): ByteArray { val b = body.fold(ByteArray(0)) { a, x -> a + x }; val i = num(id); return i + byteArrayOf(0x08, 0, 0, 0, 0).also { for (k in 0..3) it[4 - k] = (b.size shr (8 * k)).toByte() } + b }
    fun num(v: Long): ByteArray { var n = 1; while (n < 8 && v shr (8 * n) != 0L) n++; return ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() } }
    private fun t(s: String) = s.toByteArray()
    val tracks = el(0x1654AE6B,
        el(0xAE, el(0x83, num(1)), el(0x86, t("V_MPEGH/ISO/HEVC")), el(0x23E383, num(41_708_333)), el(0xE0, el(0xB0, num(3840)), el(0xBA, num(1600)), el(0x55B0, el(0x55BA, num(16))))),
        el(0xAE, el(0x83, num(2)), el(0x86, t("A_EAC3")), el(0x22B59C, t("spa")), el(0xE1, el(0x9F, num(6)))), el(0xAE, el(0x83, num(2)), el(0x86, t("A_AAC")), el(0x22B59C, t("spa")), el(0x536E, t("Latino")), el(0xE1, el(0x9F, num(2)))),
        el(0xAE, el(0x83, num(17)), el(0x86, t("S_TEXT/UTF8")), el(0x22B59D, t("es-ES"))), el(0xAE, el(0x83, num(17)), el(0x86, t("S_TEXT/UTF8")), el(0x22B59C, t("eng"))))
    fun film(gap: Int = 0): ByteArray { val head = el(0x1A45DFA3, el(0x4282, t("matroska")))
        fun index(p: Long) = el(0x114D9B74, el(0x4DBB, el(0x53AB, num(0x1654AE6B)), el(0x53AC, num(p or 0x1000000))))
        if (gap == 0) return head + el(0x18538067, tracks)
        val ix = index(0).size; val pad = 0x1000000 - ix - 6                                        // las pistas, a 16 MB del principio
        return head + el(0x18538067, index(0), el(0xEC, ByteArray(pad)), tracks) }
}

/** Partidos inventados con el formato de ESPN. */
object DemoFoot {
    private val now = System.currentTimeMillis() / 300_000 * 300_000; private const val MIN = 60_000L
    val TEAMS = listOf("Costa CF", "Ribeira", "Real Fisterra", "Atlético Marea", "Deportivo Bruma", "Unión Ría", "Faro FC", "Sporting Duna", "Galerna", "Racing Isla", "Puerto Norte", "Cabo Vela")
    private val KIT = listOf("ffffff", "1D428A", "C8142F", "99c5ea", "0000fa", "FFCD00", "6C1D45", "007066", "f28800", "000000", "091453", "ED1A3B")
    /** [who]: posición de los dos equipos; [min]: minutos que faltan (o que hace) para empezar. */
    class G(val id: Int, val comp: String, val who: Pair<Int, Int>, val min: Int, val state: String, val name: String, val score: Pair<Int, Int> = 0 to 0, val clock: String = "", val det: String = "", val pens: Pair<Int, Int>? = null)
    val list = listOf(
        G(1, "740", 0 to 1, -70, "in", "SECOND_HALF", 2 to 1, "67'", listOf(goal(0, "I. Couto", 12), goal(1, "S. Rial", 41), goal(0, "B. Lema", 55, "penaltyKick"), goal(1, "T. Neira", 60, "redCard")).joinToString(",")),
        G(2, "740", 2 to 3, 95, "pre", "SCHEDULED"), G(3, "775", 4 to 5, 95, "pre", "SCHEDULED"), G(4, "700", 6 to 7, -50, "in", "HALFTIME", 0 to 0, "45'"),
        G(5, "3951", 8 to 9, -200, "post", "FINAL_PEN", 1 to 1, det = goal(8, "A. Rey", 30), pens = 4 to 2), G(6, "740", 10 to 11, -190, "post", "FULL_TIME", 0 to 3), G(7, "3921", 9 to 4, 155, "pre", "POSTPONED"), G(8, "730", 7 to 10, 1440, "pre", "SCHEDULED"), G(9, "99999", 1 to 2, 10, "pre", "SCHEDULED"))
    private fun goal(t: Int, who: String, m: Int, k: String = "") = """{"clock":{"displayValue":"$m'"},"team":{"id":"${100 + t}"},"scoringPlay":${k != "redCard"},"redCard":${k == "redCard"},"penaltyKick":${k == "penaltyKick"},"athletesInvolved":[{"shortName":"$who"}]}"""
    fun at(g: G) = now + g.min * MIN
    private fun iso(ms: Long) = Espn.ymd(ms).let { d -> val m = ms / MIN % 1440; "${d.take(4)}-${d.substring(4, 6)}-${d.drop(6)}T${"${m / 60}".padStart(2, '0')}:${"${m % 60}".padStart(2, '0')}Z" }     // sin java.time: también se compila para el iPhone
    private fun team(i: Int) = """{"id":"${100 + i}","displayName":"${TEAMS[i]}","shortDisplayName":"${TEAMS[i]}","logo":"http://x/logo/${i % 12}.png","color":"${KIT[i]}","alternateColor":"${KIT[(i + 5) % 12]}"}"""
    private fun side(g: G, home: Boolean) = """{"homeAway":"${if (home) "home" else "away"}","score":"${if (home) g.score.first else g.score.second}",${g.pens?.let { "\"shootoutScore\":${if (home) it.first else it.second}," } ?: ""}"team":${team(if (home) g.who.first else g.who.second)}}"""
    private val APART = COMPS.filter { it.apart }.associate { it.slug to it.id }
    fun reply(u: String): String { val slug = u.substringAfter("/soccer/").substringBefore('/')
        if ("/standings" in u) return """{"children":[{"name":"Liga","standings":{"entries":[${TEAMS.indices.joinToString(",") { i -> val r = TEAMS.size - i; """{"team":${team(i)},${if (r <= 3) "\"note\":{\"color\":\"#81D6AC\",\"description\":\"Champions League\"}," else if (r > 10) "\"note\":{\"color\":\"##FF7F84\",\"description\":\"Relegation\"}," else ""}"stats":[${listOf("rank" to r, "gamesPlayed" to 17, "wins" to 12 - r / 2, "ties" to 2, "losses" to 3 + r / 2, "pointDifferential" to 14 - r * 2, "points" to 38 - r * 2).joinToString(",") { (k, v) -> """{"name":"$k","value":$v}""" }}]}""" }}]}}]}"""
        if ("/search?" in u) { val q = norm(java.net.URLDecoder.decode(u.substringAfter("query=").substringBefore('&'), "UTF-8"))
            if ("type=player" in u) return MEN.indices.filter { q in norm(MEN[it]) }.joinToString(",", """{"items":[""", "]}") { k -> val gk = k == 0 || k == 11; """{"id":"${1100 + k}","type":"player","sport":"soccer","displayName":"${MEN[k]}","shortName":"${abbr(MEN[k])}","jersey":"${k + 1}","defaultLeagueSlug":"${if (k == 3) "FIFA.WWC" else "ESP.1"}","flag":{"href":"http://x/logo/${k % 12}.png"},"position":{"name":"${if (gk) "Goalkeeper" else "Forward"}"},"teamRelationships":[{"core":${team(11)}}]}""" }
            return TEAMS.indices.filter { q in norm(TEAMS[it]) }.joinToString(",", """{"items":[""", "]}") { team(it).dropLast(1) + ""","sport":"soccer","defaultLeagueSlug":"${if (it < 6) "esp.1" else "eng.w.1"}"}""" } }
        if ("/leagues/" in u && "/athletes/" !in u && "/teams/" !in u) return """{"displayName":"Copa del Atlántico"}"""
        if ("/athletes/" in u) return athlete(u, u.substringAfter("/athletes/").takeWhile { it.isDigit() }.toInt())
        if ("/roster" in u) return roster(u.substringAfter("/teams/").substringBefore('/').toInt() - 100)
        if ("/statistics" in u) return """{"splits":{"categories":[{"stats":[${listOf("appearances" to 17, "totalGoals" to 31, "avgExpectedGoals" to 1.74, "totalShots" to 214, "shotsOnTarget" to 88, "bigChanceCreated" to 39, "goalAssists" to 22, "headedGoals" to 6, "penaltyKickGoals" to 3, "penaltyKickShots" to 4, "shotsOnPost" to 5, "possessionPct" to 54.3, "accuratePasses" to 6904, "totalPasses" to 8120, "accurateLongBalls" to 430, "totalLongBalls" to 812, "accurateCrosses" to 71, "totalCrosses" to 288, "wonCorners" to 96).joinToString(",") { (k, v) -> """{"name":"$k","value":$v}""" }}]},{"stats":[${listOf("goalsConceded" to 15, "cleanSheet" to 6, "saves" to 48, "effectiveTackles" to 170, "totalTackles" to 262, "duelsWon" to 812, "duels" to 1490, "interceptions" to 141, "totalClearance" to 330, "recoveries" to 790, "foulsCommitted" to 188, "yellowCards" to 36, "redCards" to 2, "offsides" to 29).joinToString(",") { (k, v) -> """{"name":"$k","value":$v}""" }}]}]}}"""
        if ("/summary?" in u) return summary(u.substringAfter("event=").substringBefore('&'))
        if ("/schedule" in u && "fixture=true" !in u) { val i = u.substringAfter("/teams/").substringBefore('/').toInt() - 100; return (1..6).joinToString(",", """{"events":[""", "]}") { n -> val o = (i + n * 2 + 1) % 12; val h = n % 2 == 0; val s = RES[n - 1]; val c = if (n == 3) "3951" else "740"
            fun cs(home: Boolean) = """{"homeAway":"${if (home) "home" else "away"}","score":{"value":${if (home == h) s.first else s.second}.0${if (n == 3) ",\"shootoutScore\":${if (home == h) 5 else 4}.0" else ""}},"team":${team(if (home == h) i else o)}}"""
            """{"id":"${9000 + i * 10 + n}","date":"${iso(now - (n * 5 + 1) * 1440 * MIN)}","league":{"id":"$c"},"competitions":[{"timeValid":true,"status":{"type":{"state":"post","name":"STATUS_${if (n == 3) "FINAL_PEN" else "FULL_TIME"}"}},"competitors":[${cs(true)},${cs(false)}]}]}""" } }
        if ("/schedule" in u) { val i = u.substringAfter("/teams/").substringBefore('/').toInt() - 100; return list.filter { it.state == "pre" && (it.who.first == i || it.who.second == i) }.joinToString(",", """{"events":[""", "]}") { g -> event(g).replace("\"uid\":\"s:600~l:${g.comp}~e:${g.id}\"", "\"league\":{\"id\":\"${g.comp}\"}") } }
        if (u.substringAfter("/teams", "").startsWith("?")) return TEAMS.indices.joinToString(",", """{"sports":[{"leagues":[{"teams":[""", "]}]}]}") { """{"team":${team(it)}}""" }
        if ("/teams/" in u) return """{"team":${team(u.substringAfter("/teams/").substringBefore('?').toInt() - 100).dropLast(1)},"defaultLeague":{"slug":"esp.1","id":"740","name":"LALIGA"}}}"""
        val d = u.substringAfter("dates=").take(8)
        return list.filter { g -> Espn.ymd(at(g) - 300 * MIN) == d && (if (slug == "all") g.comp !in APART.values else APART[slug] == g.comp) }.joinToString(",", """{"events":[""", "]}") { event(it) } }
    private fun event(g: G) =
            """{"id":"${g.id}","uid":"s:600~l:${g.comp}~e:${g.id}","date":"${iso(at(g))}","competitions":[{"timeValid":true,"status":{"displayClock":"${g.clock}","type":{"state":"${g.state}","name":"STATUS_${g.name}"}},"competitors":[${side(g, true)},${side(g, false)}],"details":[${g.det}]}]}"""
    private val RES = listOf(3 to 1, 0 to 0, 1 to 1, 1 to 2, 2 to 0, 4 to 1)
    private val MEN = "Iago Couto|Brais Lema|Noel Vilar|Xoán Pazos|Antón Rey|Martín Seoane|Uxío Barreiro|Dário Nogueira|Leo Castro|Teo Fontán|Pedro Souto|Sabela Rial|Luca Moretti|Joel Ameneiro|Hugo Varela|Roi Doval|Nico Prado|Alan Piñeiro|Óscar Figueiras|Eloi Taboada".split('|')
    private fun abbr(n: String) = n.take(1) + ". " + n.substringAfter(' ')
    private fun roster(i: Int) = """{"season":{"year":2026,"displayName":"2026-27 Spanish LALIGA"},"athletes":[${MEN.indices.joinToString(",") { k -> val pos = if (k in listOf(0, 11)) "Goalkeeper" else if (k < 6 || k in 12..13) "Defender" else if (k < 9 || k in 14..16) "Midfielder" else "Forward"
        """{"id":"${i * 100 + k}","displayName":"${MEN[k]}","shortName":"${abbr(MEN[k])}","jersey":"${k + 1}","age":${19 + k * 7 % 16},"citizenship":"${if (k % 5 == 4) "Portugal" else "España"}","flag":{"href":"http://x/logo/${k % 12}.png"},"position":{"name":"$pos"}${if (k == 19) "" else ""","statistics":{"splits":{"categories":[{"stats":[${listOf("appearances" to 17 - k % 9, "subIns" to if (k > 10) 5 else 0, "totalGoals" to if (pos == "Forward") 12 - k / 2 else k % 3, "goalAssists" to k * 3 % 7, "totalShots" to k * 3, "shotsOnTarget" to k, "yellowCards" to k % 5, "redCards" to if (k == 4) 1 else 0, "foulsCommitted" to k * 2, "saves" to if (pos == "Goalkeeper") 40 - k else 0, "goalsConceded" to if (pos == "Goalkeeper") 12 - k else 0).joinToString(",") { (a, v) -> """{"name":"$a","value":$v.0}""" }}]}]}}"""}}""" }}]}"""
    private fun list(l: List<Any>) = l.joinToString(",") { "\"$it\"" }
    /** Su carrera: en 2023 cambió de equipo a mitad de temporada. */
    private fun life(i: Int) = listOf(Triple("uefa.euro.u19", 2018, 901), Triple("esp.1", 2022, 104), Triple("esp.1", 2023, 104), Triple("esp.1", 2023, 100 + i), Triple("esp.1", 2024, 100 + i), Triple("esp.1", 2025, 100 + i), Triple("esp.1", 2026, 100 + i), Triple("uefa.champions", 2025, 100 + i), Triple("atl.cup", 2024, 100 + i), Triple("club.friendly", 2025, 100 + i), Triple("fifa.friendly", 2024, 900), Triple("fifa.world", 2026, 900))
    private fun athlete(u: String, id: Int): String { val k = id % 100; val i = id / 100; val gk = k == 0 || k == 11; val now = System.currentTimeMillis()
        if ("/statisticslog" in u && "enable=" !in u) return """{"entries":[${life(i).joinToString(",") { (s, y, t) -> """{"statistics":[{"type":"total","statistics":{"${'$'}ref":"http://x/leagues/$s/seasons/$y/types/1/athletes/$id/statistics/1"}},{"type":"team","statistics":{"${'$'}ref":"http://x/leagues/$s/seasons/$y/types/1/teams/$t/athletes/$id/statistics/1?lang=en"}}]}""" }}]}"""
        if ("/statisticslog" in u) { val s = u.substringAfter("/v3/sports/soccer/").substringBefore('/'); return """{"items":[${life(i).filter { it.first == s }.map { it.second }.distinct().joinToString(",") { y -> """{"id":"$y","statistics":{"total":{"general":{"appearances":{"value":${y % 100}.0},"starts":{"value":${y % 100 - 2}.0},"minutes":{"value":${y % 100 * 81}.0},"yellowCards":{"value":3.0},"winPct":{"value":0.5}},"offensive":{"totalGoals":{"value":${if (gk) 0 else y % 10}.0},"goalAssists":{"value":2.0}},"goalKeeping":{"saves":{"value":${if (gk) 40 else 0}.0},"goalsConceded":{"value":9.0},"cleanSheet":{"value":5.0}}}}}""" }}]}""" }
        if ("/overview" in u) { val extra = if (gk) listOf("saves", "goalsConceded") else emptyList(); fun split(n: String, slug: String, t: Int, vararg v: Int) = """{"displayName":"$n","leagueSlug":"$slug","teamId":"$t","stats":[${list(v.toList() + if (gk) listOf(21, 7) else emptyList())}]}"""
            return """{"statistics":{"names":[${list(listOf("starts", "totalGoals", "goalAssists") + extra)}],"filters":[{"name":"team","options":[{"value":"900","displayValue":"España"},{"value":"${100 + i}","displayValue":"${DemoNet.NAMES[0]}"}]}],"splits":[${split("2026-27 UEFA Nations League", "uefa.nations", 900, 4, 1, 0)},${split("2026-27 LALIGA", "esp.1", 100 + i, 15, 8, 4)},${split("2026-27 UEFA Women's Champions League", "esp.w.1", 100 + i, 6, 3, 1)}]},
                "gameLog":{"statistics":[{"names":[${list(listOf("appearances", "totalGoals", "goalAssists") + extra)}],"events":[${(1..5).joinToString(",") { n -> """{"eventId":"$n","stats":[${list(listOf(if (n == 4) "Suplente" else "Titular", n % 3, n % 2) + if (gk) listOf(n, n % 2) else emptyList<Any>())}]}""" }}]}],
                "events":{${(1..5).joinToString(",") { n -> val o = (i + n * 2 + 1) % 12; """"$n":{"id":"$n","gameDate":"${iso(now - (n * 5 + 1) * 1440 * MIN).replace("Z", ":00.000+00:00")}","homeTeamId":"${if (n % 2 == 0) 100 + i else 100 + o}","homeTeamScore":"${RES[n - 1].first}","awayTeamScore":"${RES[n - 1].second}","gameResult":"${"PEEGG"[n - 1]}","leagueName":"LaLiga","team":{"id":"${100 + i}"},"opponent":${team(o)}}""" }}}}}""" }
        if ("/bio" in u) return """{"teamHistory":[{"id":"${100 + i}","displayName":"Cabo Vela","logo":"http://x/logo/$i.png","seasons":"2024 - ACTUAL"},{"id":"900","displayName":"España","logo":"http://x/logo/9.png?/countries/","seasons":"2014-2017, 2016-2018, 2019-2021, 2022-2022, 2024-2026"},{"id":"104","displayName":"Galerna","logo":"http://x/logo/4.png","seasons":"2019-2024"},{"id":"901","displayName":"España U19","logo":"http://x/logo/9.png?/countries/","seasons":"2017-2018"}]}"""
        if ("/statistics" in u) return """{"splits":{"categories":[{"stats":[${(listOf("appearances" to 17, "starts" to 15, "minutes" to 1322, "duelsWon" to 75, "duels" to 158, "accuratePasses" to 476, "totalPasses" to 548, "recoveries" to 24, "interceptions" to 0, "foulsCommitted" to 13, "foulsSuffered" to 30, "yellowCards" to 4, "touches" to 917) + if (gk) listOf("saves" to 40, "goalsConceded" to 12, "cleanSheet" to 6, "penaltyKicksFaced" to 2, "penaltyKicksSaved" to 1) else listOf("totalGoals" to 8, "goalAssists" to 5, "totalShots" to 60, "shotsOnTarget" to 27, "shotAssists" to 33, "penaltyKickShots" to 2, "penaltyKickGoals" to 2, "offsides" to 11)).joinToString(",") { (a, v) -> """{"name":"$a","value":$v.0}""" }}]}]}}"""
        return """{"id":"$id","displayName":"${MEN[k]}","dateOfBirth":"1998-12-20T08:00Z","displayHeight":"1.78 m","displayWeight":"73 kg","age":27,"citizenship":"España","jersey":"${k + 1}","position":{"name":"${if (gk) "Goalkeeper" else "Forward"}"},"defaultTeam":{"${'$'}ref":"http://x/soccer/teams/${100 + i}?lang=es"}}""" }
    /** Dos de cada tres jugadores tienen foto; a una le falta el autor y no se puede usar. */
    fun photo(u: String): String { val t = java.net.URLDecoder.decode(u, "UTF-8")
        if ("wikidata.org" in u) return """{"results":{"bindings":[${Regex("\"(\\d+)\"").findAll(t).map { it.groupValues[1] }.filter { it.toInt() % 3 != 1 }.joinToString(",") { """{"e":{"value":"$it"},"i":{"value":"http://commons.wikimedia.org/wiki/Special:FilePath/Jugador%20n.%C2%BA%20$it.jpg"}}""" }}]}}"""
        return """{"query":{"pages":[${t.substringAfter("titles=").split('|').joinToString(",") { f -> val n = f.substringAfterLast(' ').substringBefore('.').toInt(); """{"title":"$f","imageinfo":[{"thumburl":"https://x/poster/${n % 12}.png?utm_source=x","descriptionurl":"https://commons.wikimedia.org/wiki/$n","extmetadata":{"Artist":{"value":"${if (n % 100 == 3) "" else "<a href='//x'>Ana &amp; Uxía</a>"}"},"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]}""" }}]}}""" }
    private val POS = "G|LB|CD-L|CD-R|RB|LM|RM|AM-L|AM|AM-R|F".split('|')
    /** El segundo partido no tiene alineación. */
    private fun summary(e: String): String { val i = (e.toInt() - 9000) / 10; if (e.toInt() % 10 == 2) return """{"rosters":[{"team":{"id":"${100 + i}"},"roster":[]}]}"""
        // Llegan desordenados, como los manda ESPN.
        return """{"rosters":[{"team":{"id":"1"},"roster":[]},{"team":{"id":"${100 + i}"},"formation":"4-2-3-1","roster":[${MEN.indices.sortedBy { it * 7 % 20 }.joinToString(",") { k -> val on = k < 11; val out = k in listOf(7, 9, 10); val came = k in 14..16
            """{"starter":$on,"jersey":"${k + 1}","athlete":{"id":"${i * 100 + k}","shortName":"${abbr(MEN[k])}","displayName":"${MEN[k]}"},"position":{"abbreviation":"${if (on) POS[k] else "SUB"}"},"subbedIn":$came,"subbedOut":$out${if (came) ""","subbedInFor":{"athlete":{"displayName":"${MEN[listOf(7, 9, 10)[k - 14]]}"}}""" else ""},"stats":[{"name":"totalGoals","value":${if (k == 10) 2 else if (k == 15) 1 else 0}.0},{"name":"yellowCards","value":${if (k == 2 || k == 14) 1 else 0}.0},{"name":"redCards","value":${if (k == 6) 1 else 0}.0}]}""" }}]}]}""" }
    /** «Costa Deportes» y sus copias, y un par del grupo «Deportes». */
    fun guide(id: Int): List<Triple<Long, Long, String>>? { val (g, t) = when (id) { 2, 14 -> list[0] to "LaLiga: Costa - Ribeira"; 26 -> list[1] to "Fútbol: R. Fisterra vs At. Marea (Real Fisterra - Atlético Marea)"; 38 -> list[3] to "Premier: Faro - Sporting Duna"; else -> return null }
        val k = at(g); return listOf(Triple(k - 190 * MIN, k - 10 * MIN, "Previa: ${TEAMS[g.who.first]} y ${TEAMS[g.who.second]}"), Triple(k - 10 * MIN, k + 115 * MIN, t), Triple(k + 115 * MIN, k + 200 * MIN, "Informativo de la tarde")) }
}
