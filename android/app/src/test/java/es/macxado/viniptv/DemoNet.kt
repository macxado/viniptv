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
            "get_vod_streams" -> (0 until 24).joinToString(",", "[", "]") { i -> """{"stream_id":${5000 + i},"name":"${FILMS[i % 12]}${if (i > 11) " II" else ""}","stream_icon":"http://x/poster/$i.jpg","category_id":"${30 + i % 3}","rating":"${5 + i % 5}.${i % 10}","year":"${2010 + i % 15}","container_extension":"mkv"}""" }
            "get_series_categories" -> cats(listOf("Suspense", "Costa"), 50)
            "get_series" -> (0 until 9).joinToString(",", "[", "]") { i -> """{"series_id":${700 + i},"name":"${listOf("Costa Norte", "El Archivo", "Guardianes del puerto", "Marea baja", "La lonja", "Bruma", "Sal", "Ría abajo", "Faro 9")[i]}","cover":"http://x/poster/${40 + i}.jpg","category_id":"${50 + i % 2}","rating":"8.1","releaseDate":"2023-02-01"}""" }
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
        if ("/search?" in u) { val q = norm(java.net.URLDecoder.decode(u.substringAfter("query=").substringBefore('&'), "UTF-8")); return TEAMS.indices.filter { q in norm(TEAMS[it]) }.joinToString(",", """{"items":[""", "]}") { team(it).dropLast(1) + ""","sport":"soccer","defaultLeagueSlug":"${if (it < 6) "esp.1" else "eng.w.1"}"}""" } }
        if ("/schedule" in u) { val i = u.substringAfter("/teams/").substringBefore('/').toInt() - 100; return list.filter { it.state == "pre" && (it.who.first == i || it.who.second == i) }.joinToString(",", """{"events":[""", "]}") { g -> event(g).replace("\"uid\":\"s:600~l:${g.comp}~e:${g.id}\"", "\"league\":{\"id\":\"${g.comp}\"}") } }
        if (u.substringAfter("/teams", "").startsWith("?")) return TEAMS.indices.joinToString(",", """{"sports":[{"leagues":[{"teams":[""", "]}]}]}") { """{"team":${team(it)}}""" }
        if ("/teams/" in u) return """{"team":${team(u.substringAfter("/teams/").substringBefore('?').toInt() - 100)}}"""
        val d = u.substringAfter("dates=").take(8)
        return list.filter { g -> Espn.ymd(at(g) - 300 * MIN) == d && (if (slug == "all") g.comp !in APART.values else APART[slug] == g.comp) }.joinToString(",", """{"events":[""", "]}") { event(it) } }
    private fun event(g: G) =
            """{"id":"${g.id}","uid":"s:600~l:${g.comp}~e:${g.id}","date":"${iso(at(g))}","competitions":[{"timeValid":true,"status":{"displayClock":"${g.clock}","type":{"state":"${g.state}","name":"STATUS_${g.name}"}},"competitors":[${side(g, true)},${side(g, false)}],"details":[${g.det}]}]}"""
    /** «Costa Deportes» y sus copias, y un par del grupo «Deportes». */
    fun guide(id: Int): List<Triple<Long, Long, String>>? { val (g, t) = when (id) { 2, 14 -> list[0] to "LaLiga: Costa - Ribeira"; 26 -> list[1] to "Fútbol: R. Fisterra vs At. Marea (Real Fisterra - Atlético Marea)"; 38 -> list[3] to "Premier: Faro - Sporting Duna"; else -> return null }
        val k = at(g); return listOf(Triple(k - 190 * MIN, k - 10 * MIN, "Previa: ${TEAMS[g.who.first]} y ${TEAMS[g.who.second]}"), Triple(k - 10 * MIN, k + 115 * MIN, t), Triple(k + 115 * MIN, k + 200 * MIN, "Informativo de la tarde")) }
}
