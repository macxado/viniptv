package es.macxado.viniptv.data

import androidx.compose.runtime.Immutable
import es.macxado.viniptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder
import kotlin.math.abs

@Immutable @Serializable data class Person(val id: Int, val n: String, val role: String = "", val pic: String = "")
/** Título de TMDB, con su nombre en español y el original. */
@Immutable @Serializable data class TmTitle(val n: String, val o: String = "", val y: String = "")
/** Lo que TMDB y OMDb saben de una película o serie. [id] 0: no se encontró. */
@Immutable @Serializable data class Info(
    val id: Int = 0, val imdb: String = "", val plot: String = "", val genre: String = "", val dir: String = "", val y: String = "", val dur: Long = 0, val back: String = "", val pic: String = "", val yt: String = "", val r: Float = 0f,
    val cast: List<Person> = emptyList(), val like: List<TmTitle> = emptyList(), /** Notas de IMDb y Rotten Tomatoes, ya escritas. */ val im: String = "", val rt: String = "", val t: Long = 0,
)
@Immutable data class Shelf(val title: String, val items: List<VodItem>, val ranked: Boolean = false)
@Immutable data class SubHit(val id: Long, val lang: String, val name: String, val n: Int, val deaf: Boolean, val auto: Boolean)
@Immutable data class SubLine(val from: Long, val to: Long, val text: String)

/** «ES: El hoyo (2019) [4K]» → «El hoyo», «2019». Sin paréntesis, un año al final es parte del título. */
fun bareTitle(s0: String): Pair<String, String> { val s = titleOf(s0); val y = YEAR.find(s)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }.orEmpty()
    val n = NOISE.replace(LEADS.replace(NOISE.replace(s, " ").trim(), ""), " ").trim().replace(QUAL, "").replace(DASHY, "").replace(Regex("\\s+"), " ").trim(); return n.ifEmpty { s } to y }
private val YEAR = Regex("[(\\[]((?:19|20)\\d\\d)[)\\]]|\\s-\\s((?:19|20)\\d\\d)\\s*$")
private val NOISE = Regex("[(\\[][^)\\]]*[)\\]]"); private val DASHY = Regex("\\s-\\s(?:19|20)\\d\\d\\s*$")
/** Calidad suelta al final: «Dune (2021) 4K». */
private val QUAL = Regex("(\\s+(4K|UHD|FHD|HDR|HEVC|2160p|1080p|720p))+$", RegexOption.IGNORE_CASE)
private val LEADS = Regex("^\\s*[A-Z]{2,3}\\s*[:|\\-]\\s+")
private val NOKEY = Regex("[^\\p{L}\\p{N}]")
/** Clave para casar un título de la lista con uno de TMDB. */
fun titleKey(s: String) = norm(bareTitle(s).first).replace(NOKEY, "")
private fun near(a: String, b: String): Boolean { val x = a.toIntOrNull(); val y = b.toIntOrNull(); return x == null || y == null || abs(x - y) <= 1 }

/** El catálogo, para encontrar en él los títulos de TMDB. */
class Finder(l: List<VodItem>) {
    private val by = HashMap<String, ArrayList<VodItem>>(l.size * 2).also { m -> l.forEach { x -> titleKey(x.n).let { if (it.isNotEmpty()) m.getOrPut(it) { ArrayList(1) } += x } } }
    fun find(t: TmTitle): VodItem? = listOf(t.n, t.o).filter { it.isNotEmpty() }.map(::titleKey).distinct().firstNotNullOfOrNull { k -> by[k]?.filter { near(it.y.ifEmpty { bareTitle(it.n).second }, t.y) }?.minByOrNull { if (it.y == t.y) 0 else 1 } }
}

/** SubRip: tiempos y texto, sin etiquetas. */
fun readSrt(s: String): List<SubLine> { val out = ArrayList<SubLine>(); var at: Pair<Long, Long>? = null; val b = StringBuilder()
    fun end() { val t = at; if (t != null && b.isNotBlank()) out += SubLine(t.first, t.second, b.toString().trim()); at = null; b.clear() }
    s.removePrefix("\uFEFF").lineSequence().forEach { l0 -> val l = l0.trim(); val m = TIMES.find(l)
        if (m != null) { val g = m.groupValues.drop(1).map { it.ifEmpty { "0" }.toLong() }; if (at != null) { val w = b.toString().substringBeforeLast('\n', ""); if (b.toString().substringAfterLast('\n').all { it.isDigit() }) { b.clear(); b.append(w) }; end() }; at = (g[0] * 3_600_000 + g[1] * 60_000 + g[2] * 1000 + g[3]) to (g[4] * 3_600_000 + g[5] * 60_000 + g[6] * 1000 + g[7]) }
        else if (l.isEmpty()) end() else if (at != null) b.append(if (b.isEmpty()) "" else "\n").append(unent(TAGS.replace(l, ""))) }
    end(); return out.sortedBy { it.from } }
private val TIMES = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[,.](\\d{3})\\s*-->\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{1,2})[,.](\\d{3})"); private val TAGS = Regex("<[^>]*>|\\{\\\\[^}]*\\}")

/**
 * Datos y subtítulos de internet con las claves gratuitas de cada uno: TMDB, OMDb y OpenSubtitles. Mismas reglas que `app/js/extra.js`.
 * Lo del proveedor manda; esto solo completa. A estos servicios solo se les envía el título, nunca nada de la lista ni de la cuenta. Las claves no se escriben en el registro.
 */
class Extra(private val store: Store, private val src: Source, private val net: Net) {
    private val s get() = store.settings
    val tmdb get() = s.tmdb.isNotEmpty(); val omdb get() = s.omdb.isNotEmpty(); val osub get() = s.osub.isNotEmpty()

    @Serializable private class Kept(val info: Map<String, Info> = emptyMap(), val top: Map<String, List<TmTitle>> = emptyMap(), val at: Long = 0)
    private val kept by lazy { store.load("extra", Kept.serializer()) ?: Kept() }
    private val info by lazy { LinkedHashMap(kept.info) }; private val top by lazy { HashMap(kept.top) }; private var topAt = 0L
    private fun keep() { val i = info.entries.toList().takeLast(150).associate { it.key to it.value }; store.save("extra", Kept.serializer(), Kept(i, top.toMap(), topAt)) }
    private fun now() = System.currentTimeMillis()

    private suspend fun tm(path: String, key: String = s.tmdb): JsonElement { val v4 = key.startsWith("ey")
        return withContext(Dispatchers.Default) { json.parseToJsonElement(net.ask("https://api.themoviedb.org/3/$path" + (if ('?' in path) "&" else "?") + "language=es-ES" + if (v4) "" else "&api_key=" + enc(key), if (v4) mapOf("Authorization" to "Bearer $key") else emptyMap())) } }
    private suspend fun om(id: String, key: String = s.omdb) = json.parseToJsonElement(net.ask("https://www.omdbapi.com/?apikey=${enc(key)}&i=$id"))
    private suspend fun os(path: String, body: String? = null, key: String = s.osub) = json.parseToJsonElement(net.ask("https://api.opensubtitles.com/api/v1/$path", mapOf("Api-Key" to key, "User-Agent" to "VINIPTV v" + BuildConfig.VERSION_NAME, "Accept" to "application/json"), body))

    /** Prueba una clave: vacío, si vale; si no, el motivo. */
    suspend fun check(which: Int, key: String): String = try { when (which) { 0 -> tm("configuration", key); 1 -> om("tt0111161", key).let { if (it.str("Response") == "False") throw NetError("", 401) }; else -> os("subtitles?imdb_id=111161&languages=es", key = key) }; "" }
        catch (e: NetError) { if (e.status == 401 || e.status == 403) "El servicio no acepta esta clave." else if (e.status == 429) "Demasiadas consultas. Prueba más tarde." else e.message.orEmpty() + "." } catch (e: kotlinx.serialization.SerializationException) { "El servicio no respondió bien." }

    /* ---- Ficha ---- */
    /** Lo que ya se sabe, sin preguntar. */
    fun known(kind: String, x: VodItem): Info? = info[keyOf(kind, x)]?.takeIf { it.id > 0 }
    private fun keyOf(kind: String, x: VodItem) = bareTitle(x.n).let { (_, y) -> "$kind/${titleKey(x.n)}/${x.y.ifEmpty { y }}" }
    /** [id]: el de TMDB, si lo da el proveedor. */
    suspend fun of(kind: String, x: VodItem, id: String = ""): Info? {
        if (!tmdb) return null; val key = keyOf(kind, x); info[key]?.let { val old = now() - it.t; val days = if (it.id == 0) 2 else if (omdb && it.imdb.isNotEmpty() && (it.im + it.rt).isEmpty()) 1 else 7; if (old in 0L..(days * 86_400_000L)) return it.takeIf { i -> i.id > 0 } }
        val n = id.toIntOrNull()?.takeIf { it > 0 } ?: search(kind, x); var i = if (n == null) Info(t = now()) else full(kind, n)
        if (omdb && i.imdb.isNotEmpty()) i = scores(i)
        info.remove(key); info[key] = i; keep(); return i.takeIf { it.id > 0 }
    }
    private suspend fun scores(i: Info): Info = try { val o = om(i.imdb); fun ok(v: String) = v.takeIf { it.isNotEmpty() && it != "N/A" }.orEmpty()
        i.copy(im = ok(o.str("imdbRating")).replace('.', ','), rt = ok(o.obj()?.get("Ratings").items().firstOrNull { it.str("Source") == "Rotten Tomatoes" }.str("Value"))) } catch (e: java.io.IOException) { Log.add("OMDb", e); i } catch (e: kotlinx.serialization.SerializationException) { i }
    private suspend fun search(kind: String, x: VodItem): Int? {
        val (n, y0) = bareTitle(x.n); val y = x.y.ifEmpty { y0 }; val raw = titleOf(x.n)
        for (q in listOf(n, raw).distinct()) { val k = norm(q).replace(NOKEY, ""); val l = tm("search/${path(kind)}?query=" + enc(q)).obj()?.get("results").items().map { it.str("id").toIntOrNull() to titleOf(it, kind) }
            // Sin el mismo nombre no se da por bueno: mejor sin datos que con los de otra película.
            l.filter { (_, t) -> near(y, t.y) && (norm(t.n).replace(NOKEY, "") == k || norm(t.o).replace(NOKEY, "") == k) }.let { ok -> ok.firstOrNull { it.second.y == y } ?: ok.firstOrNull() }?.let { return it.first } }
        return null }
    private suspend fun full(kind: String, id: Int): Info { val o = tm("${path(kind)}/$id?include_video_language=es,en&append_to_response=credits,external_ids,videos,recommendations")
        fun names(l: JsonElement?) = l.items().map { it.str("name") }.filter { it.isNotEmpty() }
        val cr = o.obj()?.get("credits").obj()
        val dir = if (kind == MOVIE) names(kotlinx.serialization.json.JsonArray(cr?.get("crew").items().filter { it.str("job") == "Director" })) else names(o.obj()?.get("created_by"))
        val vid = o.obj()?.get("videos").obj()?.get("results").items().filter { it.str("site") == "YouTube" && it.str("type") == "Trailer" }.let { v -> v.firstOrNull { it.str("iso_639_1") == "es" } ?: v.firstOrNull() }
        val mins = o.str("runtime").toLongOrNull() ?: 0
        return Info(id, o.obj()?.get("external_ids").str("imdb_id"), o.str("overview"), names(o.obj()?.get("genres")).joinToString(", "), dir.take(3).joinToString(", "), o.str("release_date", "first_air_date").take(4), mins * 60_000, pic(o.str("backdrop_path"), "w1280"), pic(o.str("poster_path"), "w500"),
            vid.str("key"), o.str("vote_average").toFloatOrNull() ?: 0f, cr?.get("cast").items().take(16).mapNotNull { c -> c.str("id").toIntOrNull()?.let { Person(it, c.str("name"), c.str("character"), pic(c.str("profile_path"), "w185")) } },
            o.obj()?.get("recommendations").obj()?.get("results").items().map { titleOf(it, kind) }, t = now()) }
    private fun titleOf(o: JsonElement, kind: String) = if (kind == MOVIE) TmTitle(o.str("title"), o.str("original_title"), o.str("release_date").take(4)) else TmTitle(o.str("name"), o.str("original_name"), o.str("first_air_date").take(4))
    private fun path(kind: String) = if (kind == MOVIE) "movie" else "tv"
    private fun pic(p: String, size: String) = if (p.isEmpty()) "" else "https://image.tmdb.org/t/p/$size$p"

    /* ---- Para ti ---- */
    private var finders = HashMap<String, Pair<Any, Finder>>()
    private suspend fun finder(kind: String): Finder { val now = System.identityHashCode(src.live) to src.view; finders[kind]?.let { if (it.first == now) return it.second }; val l = src.findable(kind); val f = withContext(Dispatchers.Default) { Finder(l) }; finders[kind] = now to f; return f }
    private suspend fun trending(kind: String, f: Finder): List<VodItem> { if (now() - topAt.let { if (it == 0L) kept.at else it } > 6 * 3_600_000L) { top.clear(); topAt = now() } else if (topAt == 0L) topAt = kept.at
        // Entre lo más visto hay estrenos que ninguna lista tiene: se pide más hasta completar los diez.
        val l = LinkedHashSet<TmTitle>(top[kind].orEmpty()); fun hits() = l.mapNotNull(f::find).distinctBy { titleKey(it.n) }
        var page = l.size / 20 + 1
        while (hits().size < 10 && page <= 8) { val got = tm("trending/${path(kind)}/day?page=$page").obj()?.get("results").items().map { titleOf(it, kind) }; if (got.isEmpty()) break; l += got; page++; top[kind] = l.toList() }
        keep(); return hits().take(10) }
    /** «Top 10 de hoy» y «Porque has visto…», solo con títulos de la lista. */
    suspend fun forYou(kind: String): List<Shelf> = coroutineScope { val f = finder(kind); val out = ArrayList<Shelf>(); val hot = async { trending(kind, f) }
        val seen = store.user.prog.values.filter { it.kind == kind }.sortedByDescending { it.at }.map { it.it }.filter { src.seesItem(kind, it) }.distinctBy { it.id }; val old = seen.mapTo(HashSet()) { titleKey(it.n) }; val used = HashSet<String>()
        val like = seen.take(4).map { x -> async { x to try { of(kind, x)?.like.orEmpty() } catch (e: java.io.IOException) { emptyList() } } }
        hot.await().let { if (it.size >= 3) out += Shelf("Top 10 de hoy", it, true) }
        for (d in like) { val (x, l) = d.await(); val hits = l.mapNotNull(f::find).filter { titleKey(it.n).let { k -> k !in old && used.add(k) } }; if (hits.size >= 3 && out.size < 3) out += Shelf("Porque has visto «${bareTitle(x.n).first}»", hits) }
        out }
    /** Lo que hay en la lista de una persona, lo más conocido primero. */
    suspend fun with(p: Person): List<Fav> { val l = tm("person/${p.id}/combined_credits").obj().let { o -> o?.get("cast").items() + o?.get("crew").items().filter { it.str("job") in setOf("Director", "Creator") } }.sortedByDescending { it.str("popularity").toDoubleOrNull() ?: 0.0 }
        val kinds = listOfNotNull(MOVIE.takeIf { src.live?.movie == true }, SERIES.takeIf { src.live?.series == true }).associateWith { finder(it) }
        return l.mapNotNull { c -> val k = if (c.str("media_type") == "tv") SERIES else MOVIE; kinds[k]?.find(titleOf(c, k))?.let { Fav(k, it) } }.distinctBy { it.kind + it.it.id } }

    /* ---- Subtítulos ---- */
    /** Primero en español y los más descargados. */
    suspend fun subs(kind: String, x: VodItem, s: Int, e: Int): List<SubHit> { val i = try { of(kind, x) } catch (e: java.io.IOException) { null }; val (n, y) = bareTitle(x.n)
        // El servicio pide los parámetros en minúsculas y por orden alfabético.
        val q = mutableMapOf("languages" to "en,es"); if (kind == SERIES) { q["season_number"] = "$s"; q["episode_number"] = "$e" }
        if (i != null) q[if (kind == SERIES) "parent_tmdb_id" else "tmdb_id"] = "${i.id}" else { q["query"] = enc(n.lowercase()); if (kind == MOVIE) x.y.ifEmpty { y }.let { if (it.isNotEmpty()) q["year"] = it } }
        return os("subtitles?" + q.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }).obj()?.get("data").items().mapNotNull { d -> val a = d.obj()?.get("attributes"); val f = a.obj()?.get("files").items().singleOrNull() ?: return@mapNotNull null; fun on(k: String) = (a.obj()?.get(k) as? JsonPrimitive)?.contentOrNull == "true"
            SubHit(f.str("file_id").toLongOrNull() ?: return@mapNotNull null, a.str("language"), a.str("release").ifEmpty { f.str("file_name") }, a.str("download_count").toIntOrNull() ?: 0, on("hearing_impaired"), on("ai_translated") || on("machine_translated")) }
            .sortedWith(compareBy({ it.lang != "es" }, { it.auto }, { -it.n })).take(20) }
    suspend fun sub(h: SubHit): List<SubLine> { val o = try { os("download", """{"file_id":${h.id},"sub_format":"srt"}""") } catch (e: NetError) { throw if (e.status == 406 || e.status == 429) NetError("Has gastado las descargas de hoy en OpenSubtitles", e.status) else e }
        val u = o.str("link"); if (!u.startsWith("https://")) throw NetError("OpenSubtitles no dio el archivo"); val t = net.ask(u, mapOf("User-Agent" to "VINIPTV v" + BuildConfig.VERSION_NAME))
        return withContext(Dispatchers.Default) { readSrt(t) }.ifEmpty { throw NetError("El archivo de subtítulos no es válido") } }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
