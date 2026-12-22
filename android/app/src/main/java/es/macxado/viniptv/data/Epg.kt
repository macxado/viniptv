package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

data class EpgState(val busy: Boolean = false, val t: Long = 0, val n: Int = 0, val err: String = "")

/**
 * Guía de programación. Dos orígenes: «api» (Xtream, canal a canal según se ven) y «xmltv» (fichero completo, admite .gz).
 * [version] cambia cada vez que llegan datos: quien la lea en composición se repinta.
 */
class Epg(private val store: Store, private val src: Source, private val net: Net, private val scope: CoroutineScope) {
    var version by mutableIntStateOf(0); private set
    var state by mutableStateOf(EpgState()); private set
    private var map = ConcurrentHashMap<String, List<Programme>>(); private var alias: Map<String, String> = emptyMap()
    private val asked = ConcurrentHashMap<String, Long>(); private var gate = Semaphore(4)
    private var jobs = Job(); private var pending: Job? = null

    val perChannel get() = src.playlist?.let { it.xtream && store.settings.epgSource == "api" && it.epgUrl.isEmpty() } ?: false
    private val off get() = store.settings.epgOffset * 3_600_000L
    private fun changed() { if (pending?.isActive != true) pending = scope.launch { delay(120); version++ } }

    private fun urls(srv: String = src.playlist?.server.orEmpty()): List<String> { val p = src.playlist ?: return emptyList(); return when {
        p.epgUrl.isNotEmpty() -> p.epgUrl.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        p.xtream -> listOf(srv + "/xmltv.php?username=" + java.net.URLEncoder.encode(p.user, "UTF-8") + "&password=" + java.net.URLEncoder.encode(p.pass, "UTF-8"))
        else -> src.live?.epg.orEmpty()
    } }

    fun reset() {
        jobs.cancel(); jobs = Job(); map = ConcurrentHashMap(); alias = emptyMap(); asked.clear(); gate = Semaphore(4); state = EpgState(); version++
        val p = src.playlist ?: return; if (perChannel) return
        scope.launch(jobs) {
            val key = urls().joinToString(","); val d = store.get(p.id + "-guia", Saved.serializer()); val ok = d != null && d.days == store.settings.epgDays && d.src == key
            if (ok) { map = ConcurrentHashMap(d.map); alias = d.alias; state = EpgState(t = d.t, n = d.n); changed() }
            if (!ok || src.old(store.settings.epgHours, d.t, true)) load(p, key)
        }
    }
    /** Con la app abierta. Si falla, espera media hora para volver a probar. */
    fun auto() { val p = src.playlist ?: return; val n = System.currentTimeMillis(); if (perChannel || state.busy || n - tried < 1_800_000 || !src.old(store.settings.epgHours, state.t)) return; scope.launch(jobs) { load(p, urls().joinToString(",")) } }
    private var tried = 0L
    suspend fun restart() { src.playlist?.let { store.del(it.id + "-guia") }; reset() }

    fun of(ch: Channel): List<Programme> = (if (perChannel) map[ch.k] else ch.e.lowercase().takeIf { it.isNotEmpty() }?.let { map[it] } ?: alias[chanKey(ch.n)]?.let { map[it] }).orEmpty()
    fun at(ch: Channel, ms: Long) = of(ch).firstOrNull { it.start <= ms && it.end > ms }
    fun next(ch: Channel, ms: Long) = of(ch).firstOrNull { it.start > ms }

    /** Pide la guía de un canal si falta o ha envejecido. La llama cada fila mientras está en pantalla. */
    suspend fun want(ch: Channel) {
        val p = src.playlist ?: return; if (!perChannel || ch.i.isEmpty()) return
        val now = System.currentTimeMillis(); if (now - (asked[ch.k] ?: 0) < (if (store.settings.epgHours == 1) 1 else 2) * 3_600_000L) return
        delay(150)                                        // al pasar deprisa no se pide cada canal
        gate.withPermit {
            asked[ch.k] = now
            try {
                val l = conv(src.api(p, "get_short_epg", "&stream_id=${ch.i}&limit=" + if (store.settings.epgDays > 1) 60 else 24))
                if (src.playlist?.id == p.id) { if (l.isNotEmpty()) map[ch.k] = l; changed() }
            } catch (e: CancellationException) { asked.remove(ch.k); throw e
            } catch (e: Exception) { if (state.err.isEmpty()) { state = state.copy(err = e.message.orEmpty()); Log.add("Guía por canal", e) } }
        }
    }
    private fun conv(r: kotlinx.serialization.json.JsonElement) = r.obj()?.get("epg_listings").items().mapNotNull { p ->
        val a = p.str("start_timestamp").toLongOrNull() ?: 0; val b = p.str("stop_timestamp", "end_timestamp").toLongOrNull() ?: 0
        if (a <= 0 || b <= a) null else Programme(a * 1000 + off, b * 1000 + off, tidy(b64(p.str("title"))).ifEmpty { "Sin título" }, tidy(b64(p.str("description"))))
    }.sortedBy { it.start }

    /** Programación con días pasados, para el archivo. */
    suspend fun full(ch: Channel): List<Programme> {
        val p = src.playlist ?: return emptyList(); if (!p.xtream || ch.i.isEmpty()) return of(ch)
        return try { conv(src.api(p, "get_simple_data_table", "&stream_id=" + ch.i)) } catch (e: NetError) { of(ch).ifEmpty { throw e } }
    }
    fun search(q: String, max: Int, now: Long = System.currentTimeMillis()): List<Pair<Channel, Programme>> = src.live?.chans.orEmpty().asSequence().mapNotNull { c ->
        of(c).firstOrNull { it.end > now && it.start < now + 86_400_000L && norm(it.title).contains(q) }?.let { c to it }
    }.take(max).toList()

    @Serializable private class Saved(val t: Long, val n: Int, val days: Int, val src: String, val map: Map<String, List<Programme>>, val alias: Map<String, String>)

    private suspend fun load(p: Playlist, key: String) {
        val list = urls(src.base(p)); val days = store.settings.epgDays
        if (list.isEmpty()) { state = state.copy(err = "La lista no indica ninguna guía"); return }
        state = state.copy(busy = true, err = ""); tried = System.currentTimeMillis()
        val m = HashMap<String, List<Programme>>(); val al = HashMap<String, String>(); var n = 0; var err: Throwable? = null
        for (u in list) try {
            val x = net.stream(u, src.ua(p)) { Xmltv(src.live?.chans.orEmpty(), days, off).read(it) }
            n += x.n; x.map.forEach { (k, v) -> m.putIfAbsent(k, v) }; x.alias.forEach { (k, v) -> if (v in x.map) al.putIfAbsent(k, v) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e; Log.add("Guía XMLTV", e) }
        if (n > 0) {
            map = ConcurrentHashMap(m); alias = al; state = EpgState(t = System.currentTimeMillis(), n = n, err = err?.message.orEmpty()); changed()
            withContext(Dispatchers.IO) { store.put(p.id + "-guia", Saved.serializer(), Saved(state.t, n, days, key, m, al)) }
        } else state = state.copy(busy = false, err = err?.message ?: "La guía no contiene programas para estos canales")
    }
}

/** Lector XMLTV por flujo. Tolera ficheros mal formados, que un analizador XML estricto rechazaría. */
class Xmltv(chans: List<Channel>, days: Int, private val off: Long, now: Long = System.currentTimeMillis()) {
    val map = HashMap<String, List<Programme>>(); val alias = HashMap<String, String>(); var n = 0
    private val raw = HashMap<String, ArrayList<Programme>>()
    private val want = chans.mapNotNullTo(HashSet()) { c -> c.e.lowercase().ifEmpty { null } }; private val names = chans.mapTo(HashSet()) { chanKey(it.n) }
    private val lo = now - maxOf(3 * 3_600_000L, chans.maxOfOrNull { minOf(it.a, 3) * 86_400_000L } ?: 0); private val hi = now + days * 86_400_000L + 6 * 3_600_000L

    fun read(s0: InputStream): Xmltv {
        val s = PushbackInputStream(s0, 2); val b = ByteArray(2); val got = s.read(b).coerceAtLeast(0); s.unread(b, 0, got)
        val gz = got == 2 && b[0] == 0x1f.toByte() && b[1] == 0x8b.toByte()
        val r = (if (gz) GZIPInputStream(s, 65536) else s).reader(Charsets.UTF_8); val buf = StringBuilder(); val c = CharArray(65536)
        while (true) { val k = r.read(c); if (k < 0) break; buf.append(c, 0, k); scan(buf) }
        raw.forEach { (k, l) -> map[k] = close(l) }
        return this
    }
    private fun scan(buf: StringBuilder) {
        var pos = 0
        while (true) {
            val a = buf.indexOf("<programme", pos); val c = buf.indexOf("<channel", pos)
            val at = if (a < 0) c else if (c < 0) a else minOf(a, c)
            if (at < 0) { buf.delete(0, maxOf(pos, buf.length - 12)); return }
            val prog = at == a; val end = if (prog) "</programme>" else "</channel>"; val e = buf.indexOf(end, at)
            if (e < 0) { buf.delete(0, at); if (buf.length > 4_000_000) buf.setLength(0); return }
            pos = e + end.length; val x = buf.substring(at, e)
            if (prog) programme(x) else channel(x)
        }
    }
    private fun programme(x: String) {
        val gt = x.indexOf('>'); if (gt < 0 || n >= 400_000) return
        val head = x.substring(0, gt); val id = unent(attr(head, "channel")).lowercase(); if (id !in want) return
        val s = stamp(attr(head, "start")); if (s == 0L) return; val f = stamp(attr(head, "stop")).let { if (it > 0) it + off else 0 }
        if (s + off >= hi || (if (f > 0) f else s + off + 3_600_000) <= lo) return
        raw.getOrPut(id) { ArrayList() } += Programme(s + off, if (f > s + off) f else 0, tidy(tag(x, "title")).ifEmpty { "Sin título" }, tidy(tag(x, "desc")).take(600)); n++
    }
    private fun channel(x: String) {
        val id = unent(attr(x, "id")).lowercase()
        NAME.findAll(x).forEach { val k = chanKey(unent(it.groupValues[1])); if (k.isNotEmpty() && k in names) { want += id; alias.putIfAbsent(k, id) } }
    }
    /** Ordena, completa los finales que faltan y recorta los solapes. */
    private fun close(l: List<Programme>): List<Programme> {
        val s = l.sortedBy { it.start }.distinctBy { it.start }
        return s.mapIndexed { i, p -> val nx = s.getOrNull(i + 1)?.start; val e = if (p.end == 0L) nx ?: (p.start + 3_600_000) else p.end; p.copy(end = if (nx != null && e > nx) nx else e) }
    }
    companion object {
        private val NAME = Regex("<display-name[^>]*>([\\s\\S]*?)</display-name>")
        private val STAMP = Regex("^(\\d{4})(\\d\\d)(\\d\\d)(\\d\\d)(\\d\\d)(\\d\\d)?\\s*([+\\-]\\d{4}|Z)?")
        fun stamp(s: String): Long {
            val g = STAMP.find(s)?.groupValues ?: return 0; val z = g[7]
            val o = if (z.length == 5) (if (z[0] == '-') -1 else 1) * (z.substring(1, 3).toInt() * 60 + z.substring(3).toInt()) else 0
            return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(g[1].toInt(), g[2].toInt() - 1, g[3].toInt(), g[4].toInt(), g[5].toInt(), g[6].toIntOrNull() ?: 0) }.timeInMillis - o * 60_000L
        }
        private fun tag(x: String, t: String): String { val o = x.indexOf("<$t"); if (o < 0) return ""; val a = x.indexOf('>', o) + 1; val b = x.indexOf("</$t", a); return if (a <= 0 || b < 0) "" else unent(x.substring(a, b)).trim() }
        private fun attr(x: String, n: String): String {
            var q = '"'; var a = x.indexOf(" $n=\""); if (a < 0) { a = x.indexOf(" $n='"); q = '\'' }; if (a < 0) return ""
            a += n.length + 3; val b = x.indexOf(q, a); return if (b < 0) "" else x.substring(a, b)
        }
    }
}
