package es.macxado.viniptv.data

import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private val DAYS = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
private fun p2(n: Int) = n.toString().padStart(2, '0')
private fun cal(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms }

/** Lo fija [Store] al cargar o cambiar los ajustes. */
@Volatile var use12h = false

fun time(ms: Long): String {
    val c = cal(ms); val h = c[Calendar.HOUR_OF_DAY]; val m = p2(c[Calendar.MINUTE])
    return if (use12h) "${if (h % 12 == 0) 12 else h % 12}:$m ${if (h < 12) "a. m." else "p. m."}" else "${p2(h)}:$m"
}
fun dayName(ms: Long, now: Long = System.currentTimeMillis()): String {
    fun midnight(t: Long) = cal(t).apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    return when (((midnight(ms) - midnight(now)) / 864e5).roundToInt()) {
        0 -> "Hoy"; 1 -> "Mañana"; -1 -> "Ayer"
        else -> cal(ms).let { DAYS[it[Calendar.DAY_OF_WEEK] - 1] + " " + it[Calendar.DAY_OF_MONTH] }
    }
}
private val MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
/** «20 dic»: para lo que no cae en estos días. */
fun dayMonth(ms: Long) = cal(ms).let { "${it[Calendar.DAY_OF_MONTH]} ${MONTHS[it[Calendar.MONTH]]}" }
/** «20 dic 1998», de una fecha como «1998-12-20». */
fun longDate(s: String): String { val p = s.take(10).split('-').mapNotNull { it.toIntOrNull() }; return if (p.size == 3 && p[1] in 1..12) "${p[2]} ${MONTHS[p[1] - 1]} ${p[0]}" else "" }
fun date(ms: Long) = cal(ms).let { "${p2(it[Calendar.DAY_OF_MONTH])}/${p2(it[Calendar.MONTH] + 1)}/${it[Calendar.YEAR]}" }
fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0); val h = s / 3600; val m = (s / 60 % 60).toInt(); val x = p2((s % 60).toInt())
    return if (h > 0) "$h:${p2(m)}:$x" else "$m:$x"
}
fun mins(ms: Long): String { val m = (ms / 60000).toInt(); return if (m >= 60) "${m / 60} h" + (if (m % 60 > 0) " ${m % 60} min" else "") else "$m min" }
fun num(n: Int) = String.format(Locale.GERMANY, "%,d", n)
private val YT = Regex("(?:v=|youtu\\.be/|embed/|shorts/)([\\w-]{11})"); private val YTID = Regex("[\\w-]{11}")
/** Los paneles mandan el identificador o la dirección entera. */
fun ytId(s: String) = s.trim().let { if (YTID.matches(it)) it else YT.find(it)?.groupValues?.get(1).orEmpty() }
fun many(n: Int, one: String, more: String) = num(n) + " " + if (n == 1) one else more
fun rating(r: Float) = String.format(Locale.GERMANY, "%.1f", r)

private val MARKS = Regex("[\\u0300-\\u036f]")
fun norm(s: String): String {
    val l = s.lowercase()
    return if (l.all { it.code < 128 }) l else MARKS.replace(Normalizer.normalize(l, Normalizer.Form.NFD), "")
}
private val PREFIX = Regex("^\\s*[a-z]{2,3}\\s*[:|\\-]\\s*")
private val QUALITY = Regex("\\b(full ?hd|ultra ?hd|fhd|uhd|hd|sd|4k|8k|hevc|h\\.?26[45]|hdr|raw|hq|lq|backup|1080[pi]?|720p?|[56]0 ?fps)\\b")
private val NOKEY = Regex("[^a-z0-9\\u0400-\\u04ff\\u0600-\\u06ff+]")
/** Clave para casar nombres de canal entre la lista y el XMLTV. */
fun chanKey(s: String) = norm(s).replace(PREFIX, "").replace(QUALITY, "").replace(NOKEY, "")

private val LAND = Regex("^\\s*([a-z]{2,3})\\s*[:|\\-]\\s*")
internal fun land(s: String) = LAND.find(norm(s))?.groupValues?.get(1).orEmpty()
/** ¿Es el mismo canal en otra calidad o en otra lista? «ES: La 1 FHD» y «La 1 HD» sí; «ES: Discovery» y «UK: Discovery» no. */
fun sameChan(a: String): (String) -> Boolean { val k = chanKey(a); val c = land(a); return { b -> k.length >= 2 && chanKey(b) == k && land(b).let { c.isEmpty() || it.isEmpty() || c == it } } }
private val Q4 = Regex("\\b(4k|uhd|ultra ?hd|8k)\\b"); private val Q3 = Regex("\\b(fhd|full ?hd|1080[pi]?)\\b"); private val Q1 = Regex("\\b(sd|lq)\\b")
fun grade(n: String): Int { val s = norm(n); return if (Q4.containsMatchIn(s)) 4 else if (Q3.containsMatchIn(s)) 3 else if (Q1.containsMatchIn(s)) 1 else 2 }

fun initials(n: String): String {
    val w = n.replace(Regex("^[A-Za-z]{2,3}\\s*[:|]\\s*"), "").replace(Regex("[^\\w\\u00c0-\\u024f ]"), " ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return ((w.getOrNull(0)?.take(1) ?: "?") + (w.getOrNull(1)?.take(1) ?: "")).uppercase()
}

private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#\\d+|\\w+);")
private val CDATA = Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>")
fun unent(s0: String): String {
    val s = if ("<![CDATA[" in s0) CDATA.replace(s0) { it.groupValues[1] } else s0
    if ('&' !in s) return s
    return ENTITY.replace(s) { m ->
        val e = m.groupValues[1]
        if (e[0] == '#') {
            val c = if (e[1] == 'x' || e[1] == 'X') e.drop(2).toIntOrNull(16) else e.drop(1).toIntOrNull()
            if (c != null && c > 0 && Character.isValidCodePoint(c)) Character.toChars(c).concatToString() else ""
        } else when (e) { "amp" -> "&"; "lt" -> "<"; "gt" -> ">"; "quot" -> "\""; "apos" -> "'"; "nbsp" -> " "; else -> m.value }
    }
}
fun b64(s: String): String = if (s.isBlank()) "" else runCatching {
    String(java.util.Base64.getMimeDecoder().decode(s), Charsets.UTF_8)
}.getOrDefault(s)

private val TIDY = Regex("^[\\s|\\-\\u2022]+|[\\s|]+$")
fun tidy(s: String) = TIDY.replace(s, "")

private val LANG = mapOf(
    "Español" to "spa es esp cas", "Inglés" to "eng en", "Portugués" to "por pt", "Gallego" to "glg gl", "Catalán" to "cat ca",
    "Euskera" to "eus baq eu", "Francés" to "fra fre fr", "Alemán" to "deu ger de", "Italiano" to "ita it", "Japonés" to "jpn ja",
    "Rumano" to "ron rum ro", "Neerlandés" to "nld dut nl", "Sueco" to "swe sv", "Noruego" to "nor nob no", "Danés" to "dan da", "Finés" to "fin fi", "Polaco" to "pol pl", "Ruso" to "rus ru", "Ucraniano" to "ukr uk", "Checo" to "ces cze cs", "Húngaro" to "hun hu", "Griego" to "ell gre el", "Turco" to "tur tr", "Árabe" to "ara ar", "Hebreo" to "heb he", "Hindi" to "hin hi", "Chino" to "zho chi zh", "Coreano" to "kor ko", "Tailandés" to "tha th", "Vietnamita" to "vie vi", "Indonesio" to "ind id", "Búlgaro" to "bul bg", "Croata" to "hrv hr", "Eslovaco" to "slk slo sk", "Islandés" to "isl ice is",
    "Versión original" to "qaa", "Varios idiomas" to "mul",
).flatMap { (n, c) -> c.split(' ').map { it to n } }.toMap()
fun langName(c: String?): String { val x = c.orEmpty().lowercase().substringBefore('-'); return LANG[x] ?: if (x.isEmpty() || x == "und") "" else x }

/** Registro de errores para Ajustes. Nunca guarda credenciales. */
object Log {
    /** [n]: número de orden, para saber qué falta por enviar a la cuenta (`Sync`). [soft]: contexto, no un fallo. */
    class Line(val n: Long, val t: Long, val s: String, val soft: Boolean = false)
    private val lines = ArrayDeque<Line>(); private var count = 0L
    /** Se llama con cada línea nueva, desde cualquier hilo. */
    @Volatile var heard: (() -> Unit)? = null
    private val HIDE = listOf(
        Regex("(username|password|api_key|apikey)=[^&\\s]*", RegexOption.IGNORE_CASE) to "$1=…",
        Regex("/(live|movie|series|timeshift)/[^/\\s]+/[^/\\s]+/") to "/$1/…/…/",
        Regex("(https?://[^/\\s]+)/[^/\\s]+/[^/\\s]+/(\\d+)") to "$1/…/…/$2",
    )
    fun clean(s: String) = HIDE.fold(s) { a, (r, w) -> r.replace(a, w) }
    fun add(what: String, e: Throwable? = null) { put(what + (e?.let { " — " + (it.message ?: it.javaClass.simpleName) } ?: ""), false); heard?.invoke() }
    /** Contexto: qué se abre, por dónde y cuándo. Solo sale del dispositivo si después falla algo, para saber qué pasaba justo antes. */
    fun note(what: String) = put(what, true)
    private fun put(what: String, soft: Boolean) { synchronized(this) {
        val s = clean(what); lines.addFirst(Line(++count, System.currentTimeMillis(), s, soft))
        while (lines.size > 200) lines.removeLast()
        android.util.Log.i("viniptv", s) } }
    fun all() = synchronized(this) { lines.map { time(it.t) + "  " + it.s } }
    /** Lo apuntado después de la línea [n], de más antiguo a más nuevo. El contexto, solo el del cuarto de hora anterior a un fallo. */
    fun after(n: Long): List<Line> = synchronized(this) { var hard: Line? = null; val out = ArrayList<Line>()
        for (x in lines) { if (x.n <= n) break; if (!x.soft) hard = x; val h = hard ?: continue; if (!x.soft || h.t - x.t < 900_000) out += x }; out.reversed() }
}
