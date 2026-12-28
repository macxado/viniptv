package es.macxado.viniptv.data

import android.util.JsonReader
import android.util.JsonToken
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.InputStream
import java.io.PushbackInputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Calendar
import java.util.TimeZone

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
private fun web(s: String?) = if (s != null && s.startsWith("http", true)) s else ""

/* JSON tolerante: los paneles mezclan números y textos, y listas con objetos. */
fun JsonElement?.obj() = this as? JsonObject
fun JsonElement?.items(): List<JsonElement> = when (this) { is JsonArray -> this; is JsonObject -> values.toList(); else -> emptyList() }
fun JsonElement?.str(vararg k: String): String { val o = obj() ?: return ""; return k.firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotEmpty() } }.orEmpty() }

data class Attempt(val url: String, val hls: Boolean = false, val srv: String = "")
/** El mismo canal en otra calidad o en otra lista. */
data class Copy(val list: Playlist, val ch: Channel)

/** Origen de datos: la misma interfaz para Xtream Codes y M3U. */
class Source(private val store: Store, private val net: Net, val guard: Parental = Parental(store)) {
    var playlist by mutableStateOf<Playlist?>(null); private set
    var live by mutableStateOf<LiveData?>(null); private set
    var byKey = emptyMap<String, Channel>(); private set
    private var raw by mutableStateOf(emptyList<Group>()); val rawGroups get() = raw
    /** Grupos de canales con los nombres y el orden elegidos, ocultos incluidos. */
    val groups by derivedStateOf(structuralEqualityPolicy()) { dress(LIVE, raw) }
    /** Clave de un grupo en favoritos, ocultos y nombres. En una M3U el número del grupo cambia al actualizar: vale el nombre. */
    fun gkey(kind: String, g: Group) = if (kind == LIVE) g.id else kind + "/" + if (playlist?.xtream == true) g.id else g.o.ifEmpty { g.n }
    fun dress(kind: String, l: List<Group>): List<Group> { val u = store.user; if (u.names.isEmpty() && u.pins.isEmpty()) return l
        val pin = u.pins.withIndex().associate { (i, k) -> k to i }; return l.sortedBy { pin[gkey(kind, it)] ?: Int.MAX_VALUE }.map { g -> u.names[gkey(kind, g)]?.let { g.copy(n = it, o = g.n) } ?: g } }
    /** Guarda el orden elegido. Solo se anota el principio de la lista: desde donde coincide con el del proveedor no hace falta. */
    fun sort(kind: String, order: List<Group>, base: List<Group> = raw): Boolean {
        val at = base.withIndex().associate { (i, g) -> gkey(kind, g) to i }; val ks = order.map { gkey(kind, it) }.filter { it in at }
        val pins = store.user.pins.filter { it !in at } + head(ks, at); if (pins.sumOf { it.toByteArray().size + 4 } > 60_000) return false
        store.updateUser { it.copy(pins = pins) }; return true
    }
    /** Lo que hay que anotar de [ks] para recordar su orden: el resto ya va como en [at]. */
    private fun head(ks: List<String>, at: Map<String, Int>): List<String> { var n = ks.size - 1; while (n > 0 && at.getValue(ks[n - 1]) < at.getValue(ks[n])) n--; return ks.take(maxOf(n, 0)) }
    /** Guarda el orden de los canales de un grupo. Los que lleguen nuevos quedan detrás, como los mande el proveedor. */
    fun sortIn(gid: String, order: List<String>): Boolean {
        val at = HashMap<String, Int>(); live?.chans.orEmpty().forEach { if (it.g == gid) at.putIfAbsent(it.k, at.size) }; val l = head(order.filter { it in at }.distinct(), at); if (l.sumOf { it.toByteArray().size + 4 } > 60_000) return false
        store.updateUser { it.copy(order = if (l.isEmpty()) it.order - gid else it.order + (gid to l)) }; return true
    }
    private val turns by derivedStateOf(structuralEqualityPolicy()) { store.user.order }; private val rank by derivedStateOf(structuralEqualityPolicy()) { groups.map { it.id } }
    /** Todos los canales, grupo a grupo y en el orden elegido. El proveedor puede mandarlos mezclados. */
    private val laid by derivedStateOf { val by = live?.chans.orEmpty().groupByTo(LinkedHashMap()) { it.g }; val out = ArrayList<Channel>(live?.chans?.size ?: 0)
        (rank + rank.toHashSet().let { r -> by.keys.filter { it !in r } }).forEach { g -> val l = by[g] ?: return@forEach; val o = turns[g]; if (o == null) out += l else { val ix = HashMap<String, Int>(); o.forEachIndexed { i, k -> ix.putIfAbsent(k, i) }; out += l.sortedBy { ix[it.k] ?: Int.MAX_VALUE } } }; out }
    /* Los canales por grupos y los que se pueden ver: se calculan una vez y se rehacen solo si cambia algo de eso. Antes se recorría la lista entera con cada pulsación del mando. */
    private val parts by derivedStateOf { laid.groupBy { it.g } }
    /** [open]: el PIN está abierto. Va por separado porque caduca con el reloj, que no avisa: se mira cada vez que se piden los canales. */
    private inner class Cut(open: Boolean) {
        val shut by derivedStateOf(structuralEqualityPolicy()) { val see = sight(); val l = if (open) emptySet() else locks; if (see == null && l.isEmpty()) emptySet() else { val ok = guard.grants; raw.mapNotNullTo(HashSet<String>()) { g -> g.id.takeIf { see != null && !see(it) || l.isNotEmpty() && "g/$it".let { k -> k in l && k !in ok } } } } }
        val all by derivedStateOf { val no = shut; if (no.isEmpty()) laid else laid.filter { it.g !in no } }
        val past by derivedStateOf { all.filter { it.a > 0 } }
    }
    private val cuts = arrayOf(Cut(false), Cut(true)); private val cut get() = cuts[if (guard.open) 1 else 0]
    fun shown(kind: String, l: List<Group>): List<Group> { val see = sight() ?: return l; return l.filter { see(gkey(kind, it)) } }
    /** [sees] y [locked] para muchos grupos de una vez, sin releer los ajustes con cada uno. Nulo si se ve todo. */
    private fun sight(): ((String) -> Boolean)? { val no = store.user.hidden; if (!kid) return if (no.isEmpty()) null else { k -> k !in no }; val a = allow; return { k -> k in a && k !in no } }
    fun lockedOnes(): (String) -> Boolean { val l = locks; return if (l.isEmpty()) { _ -> false } else { k -> "g/$k" in l } }

    /* Qué deja ver el perfil infantil y qué está bloqueado con PIN. Las claves de grupo son las de [gkey]. */
    val kid get() = store.settings.run { pid in kids }
    private val allow get() = store.settings.run { allowed(pid, playlist?.id.orEmpty()) }
    private val locks get() = if (guard.on) store.settings.locks[playlist?.id].orEmpty() else emptySet()
    /** Ni oculto ni fuera de lo permitido en un perfil infantil. */
    fun sees(key: String) = key !in store.user.hidden && (!kid || key in allow)
    fun locked(key: String) = "g/$key" in locks
    /** Bloqueado y sin abrir con el PIN: lo que hay dentro no sale en ninguna otra parte. */
    fun closed(key: String) = locked(key) && !guard.free("g/$key")
    /** El bloqueo que hay que abrir para ver el canal, o nulo. */
    fun lockOf(c: Channel): String? = locks.let { l -> if (l.isEmpty()) null else ("c/" + c.k).takeIf { it in l } ?: ("g/" + c.g).takeIf { it in l } }
    /** Canal que se puede poner sin preguntar nada. */
    fun free(c: Channel) = (!kid || c.g in allow) && lockOf(c)?.let(guard::free) != false
    /** Cambia con todo lo anterior: sirve de clave para rehacer las listas. */
    val view: Any by derivedStateOf { listOf(rank, turns, store.user.foot, store.user.hidden, if (kid) allow else null, locks, guard.open, guard.grants) }
    private val places = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>(); private var placed by mutableIntStateOf(0)
    private val sorts get() = kid || locks.isNotEmpty()
    /** Grupo de una película o serie. Lo que llega de otros dispositivos no lo trae: se busca en el catálogo, solo si hace falta para saber si se puede ver. */
    suspend fun place(kind: String, x: VodItem): String { if (x.g.isNotEmpty() || !sorts) return x.g; val p = playlist ?: return ""
        val m = places[kind] ?: try { vodItems(kind, null).let { l -> withContext(Dispatchers.Default) { l.associate { it.id to it.g } } } } catch (e: java.io.IOException) { return "" }
        if (playlist?.id == p.id && !places.containsKey(kind)) { places[kind] = m; placed++ }; return m[x.id].orEmpty() }
    /** Favoritos, a medias y descargas en un perfil infantil: solo lo que está en un grupo permitido. Mientras no se sepa, no se enseña. */
    fun seesItem(kind: String, x: VodItem): Boolean { if (!kid) return true; placed; return "$kind/" + x.g.ifEmpty { places[kind]?.get(x.id).orEmpty() } in allow }
    /** Está en un grupo bloqueado, o aún no se sabe en cuál está habiendo grupos bloqueados. */
    fun lockedItem(kind: String, x: VodItem): Boolean { if (locks.none { it.startsWith("g/$kind/") }) return false; placed; val g = x.g.ifEmpty { places[kind]?.get(x.id).orEmpty() }; return g.isEmpty() || locked("$kind/$g") }
    /** Se puede enseñar fuera de su grupo: ni lo tapa el perfil infantil ni está bloqueado sin abrir. */
    fun openItem(kind: String, x: VodItem): Boolean = seesItem(kind, x) && (!lockedItem(kind, x) || (x.g.ifEmpty { places[kind]?.get(x.id).orEmpty() }).let { it.isNotEmpty() && !closed("$kind/$it") })
    /** Hace falta saber el grupo de cada título ([place]) para decidir lo anterior, y todavía no se sabe. */
    val unsure: Boolean get() { placed; return listOf(MOVIE, SERIES).any { k -> (kid || locks.any { it.startsWith("g/$k/") }) && !places.containsKey(k) } }
    private val mem = HashMap<String, List<VodItem>>()

    fun ua(p: Playlist?) = p?.ua?.ifEmpty { null } ?: store.settings.ua.ifEmpty { DEFAULT_UA }

    /* ---- Xtream ---- */
    /** Servidores de la lista, primero el último que funcionó. El principal se vuelve a probar en cada actualización. */
    fun bases(p: Playlist): List<String> { val l = listOf(p.server) + p.alts; val g = good[p.id] ?: p.okSrv; return if (g in l) listOf(g) + (l - g) else l }
    fun base(p: Playlist) = bases(p)[0]
    private val good = java.util.concurrent.ConcurrentHashMap<String, String>()
    /** Prueba [f] con cada dirección hasta que alguna conteste. */
    private suspend fun <T> any(l: List<String>, note: (String) -> Unit = {}, f: suspend (String) -> T): T {
        l.dropLast(1).forEach { b -> try { return f(b).also { note(b) } } catch (e: NetError) { Log.add("Servidor de reserva", e) } }
        return f(l.last()).also { note(l.last()) }
    }
    /** La emisión o el panel han contestado en [srv]. */
    fun worked(p: Playlist, srv: String) { if (srv.isNotEmpty()) good[p.id] = srv }
    private fun apiUrl(p: Playlist, srv: String, action: String, extra: String = "") =
        srv + "/player_api.php?username=" + enc(p.user) + "&password=" + enc(p.pass) + (if (action.isEmpty()) "" else "&action=$action") + extra

    suspend fun api(p: Playlist, action: String, extra: String = ""): JsonElement {
        val t = any(bases(p), { worked(p, it) }) { net.via(p.id).text(apiUrl(p, it, action, extra), ua(p)) }
        if (t.isBlank()) throw NetError("El servidor devolvió una respuesta vacía")
        return runCatching { json.parseToJsonElement(t) }.recoverCatching {
            json.parseToJsonElement(t.substring(t.indexOfFirst { it == '[' || it == '{' }))      // paneles que anteponen avisos de PHP
        }.getOrElse { throw NetError("El servidor no devolvió datos válidos") }
    }

    /** Listas largas: se leen por flujo y solo se guardan los campos que hacen falta. */
    private suspend fun <T> rows(p: Playlist, action: String, extra: String = "", make: (Map<String, String>, Int) -> T?): List<T> =
        any(bases(p), { worked(p, it) }) { b -> net.via(p.id).stream(apiUrl(p, b, action, extra), ua(p)) { readRows(it, make) } }

    private fun <T> readRows(s0: InputStream, make: (Map<String, String>, Int) -> T?): List<T> {
        val s = PushbackInputStream(s0.buffered(), 1); var b: Int; var skipped = 0
        do { b = s.read(); skipped++ } while (b != -1 && b != '['.code && b != '{'.code && skipped < 65536)
        if (b == -1) throw NetError("El servidor devolvió una respuesta vacía")
        s.unread(b)
        val out = ArrayList<T>(); val r = JsonReader(s.reader()); r.isLenient = true
        val row = HashMap<String, String>()
        fun one() {
            if (r.peek() != JsonToken.BEGIN_OBJECT) return r.skipValue()
            row.clear(); r.beginObject()
            while (r.hasNext()) { val k = r.nextName(); when (r.peek()) { JsonToken.STRING, JsonToken.NUMBER -> row[k] = r.nextString(); else -> r.skipValue() } }
            r.endObject(); make(row, out.size)?.let { out += it }
        }
        try {
            if (r.peek() == JsonToken.BEGIN_ARRAY) { r.beginArray(); while (r.hasNext()) one(); r.endArray() }
            else { r.beginObject(); while (r.hasNext()) { r.nextName(); one() }; r.endObject() }
        } catch (e: java.io.IOException) { if (e is NetError || out.isEmpty()) throw NetError("El servidor no devolvió datos válidos") else Log.add("Lista cortada", e) }
        return out
    }

    suspend fun login(p: Playlist): Playlist {
        val r = api(p, ""); val u = r.obj()?.get("user_info").obj()
        if (u == null || u.str("auth") == "0") throw NetError("Usuario o contraseña incorrectos")
        Log.note("Cuenta del proveedor: " + Trail.read(r, -1).text)
        val st = u.str("status").lowercase()
        if (st.isNotEmpty() && st != "active" && st != "trial") throw NetError("La cuenta está " + (mapOf("expired" to "caducada", "banned" to "bloqueada", "disabled" to "desactivada")[st] ?: st))
        val si = r.obj()?.get("server_info"); var off = 0L
        val m = Regex("(\\d+)-(\\d+)-(\\d+) (\\d+):(\\d+):(\\d+)").find(si.str("time_now")); val ts = si.str("timestamp_now").toLongOrNull()
        if (m != null && ts != null) {
            val (y, mo, d, h, mi, s) = m.destructured
            val local = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toInt()) }.timeInMillis / 1000
            off = Math.round((local - ts) / 900.0) * 900
        }
        return p.copy(info = Account(u.str("exp_date").toLongOrNull() ?: 0, u.str("max_connections").toIntOrNull() ?: 0, u.str("active_cons").toIntOrNull() ?: 0,
            u["allowed_output_formats"].items().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, off))
    }

    /* ---- Descarga de la lista ---- */
    suspend fun refresh(p0: Playlist, prog: (String) -> Unit = {}): LiveData {
        val (p1, d0) = if (p0.xtream) refreshX(p0, prog) else p0 to refreshM(p0, prog)
        // Un panel con problemas puede contestar bien, pero sin canales: no se cambia una lista buena por nada.
        if (p0.xtream && d0.chans.isEmpty() && p0.count > 0) throw NetError("El servidor no ha enviado ningún canal. Se conserva la lista anterior")
        val d = d0.copy(t = System.currentTimeMillis()).let { n -> val o = live?.takeIf { playlist?.id == p0.id }; if (o != null && withContext(Dispatchers.Default) { n.same(o) }) n.copy(chans = o.chans, groups = o.groups, epg = o.epg, rev = o.since) else n.copy(rev = n.t) }
        // Los ajustes pueden haber cambiado mientras se descargaba (por ejemplo, el formato que funciona).
        val p = p1.copy(updated = d.t, count = d.chans.size, okFmt = store.playlist(p1.id)?.okFmt ?: p1.okFmt).let { if (it.xtream) it else it.copy(movies = d.mc.sumOf { g -> g.c }, shows = d.sc.sumOf { g -> g.c }, counted = d.t) }
        store.put(p.id + "-directo", LiveData.serializer(), d)
        withContext(Dispatchers.Main) { store.savePlaylist(p); if (playlist?.id == p.id) use(p, d) }
        return d
    }

    private suspend fun refreshX(p0: Playlist, prog: (String) -> Unit): Pair<Playlist, LiveData> {
        prog("Comprobando la cuenta…"); good[p0.id] = p0.server; val p = login(p0)
        prog("Descargando grupos…")
        val cats = rows(p, "get_live_categories") { r, _ -> Group(r["category_id"].orEmpty(), r["category_name"]?.ifBlank { null } ?: "Sin nombre") }
        prog("Descargando canales…")
        val known = cats.mapTo(HashSet()) { it.id }; val seen = HashSet<String>(); var other = false
        val chans = rows(p, "get_live_streams") { r, i ->
            val id = r["stream_id"].orEmpty()
            if (id.isEmpty() || !seen.add(id)) null else {
                var g = r["category_id"].orEmpty(); if (g !in known) { g = "?"; other = true }
                val a = if ((r["tv_archive"]?.toIntOrNull() ?: 0) > 0) r["tv_archive_duration"]?.toIntOrNull()?.takeIf { it > 0 } ?: 1 else 0
                Channel("x$id", r["name"]?.trim()?.ifEmpty { null } ?: "Canal $id", web(r["stream_icon"]), g, r["epg_channel_id"].orEmpty(), r["num"]?.toIntOrNull() ?: (i + 1), i = id, a = a, ct = if (a > 0) "xtream" else "")
            }
        }
        if (chans.isNotEmpty()) { store.clear(p.id + "-vod"); mem.clear() }
        return p to LiveData(chans, if (other) cats + Group("?", "Sin grupo") else cats, movie = true, series = true)
    }

    private suspend fun refreshM(p: Playlist, prog: (String) -> Unit): LiveData {
        prog("Descargando la lista…")
        var m = M3u()
        any(listOf(p.url) + p.alts) { url -> m = M3u(); net.via(p.id).stream(url, ua(p), { got, total -> prog("Descargando la lista… " + if (total > 0) "${got * 100 / total} %" else "${got / 1048576} MB") }) { s0 ->
            val s = s0.buffered(); s.mark(2048); val head = ByteArray(1024); val n = s.read(head); s.reset()
            if ((0 until n).any { head[it] == 0.toByte() }) throw NetError("La dirección corresponde a un vídeo, no a una lista M3U")
            s.bufferedReader().forEachLine { m.line(it) } } }
        if (!m.ok || (m.chans.isEmpty() && m.movies.isEmpty() && m.series.isEmpty())) throw NetError("La dirección no contiene una lista M3U válida")
        prog("Guardando…"); store.clear(p.id + "-vod"); mem.clear()
        suspend fun save(kind: String, map: Map<String, List<VodItem>>) = map.entries.mapIndexed { i, (g, l) ->
            store.put(vodKey(p, kind, "$i"), VodCache.serializer(), VodCache(System.currentTimeMillis(), l)); Group("$i", g, l.size)
        }
        val mc = save(MOVIE, m.movies); val sc = save(SERIES, m.series)
        return LiveData(m.chans, m.groups, m.epg, mc.isNotEmpty(), sc.isNotEmpty(), mc, sc)
    }

    internal fun use(p: Playlist, d: LiveData) {
        val cnt = d.chans.groupingBy { it.g }.eachCount()
        byKey = d.chans.associateBy { it.k }
        raw = d.groups.mapNotNull { g -> cnt[g.id]?.let { g.copy(c = it) } }
        if (playlist?.id != p.id) tech = store.load(p.id + "-tecnica", techs).orEmpty()
        store.openUser(p.id); playlist = p; live = d; mem.clear(); places.clear()
    }

    /** Abre lo guardado; devuelve si toca actualizar. */
    suspend fun open(p: Playlist, prog: (String) -> Unit): Boolean {
        val d = store.get(p.id + "-directo", LiveData.serializer())
        if (d == null) { val n = refresh(p, prog); withContext(Dispatchers.Main) { use(store.playlist(p.id) ?: p, n) }; return false }
        withContext(Dispatchers.Main) { use(p, d) }
        return old(store.settings.refreshHours, d.t, true)
    }
    /** [h]: horas; -1, al abrir la app; 0, solo a mano. */
    /** De dónde es cada grupo, como en [Football.place]. Si se le ha cambiado el nombre, también cuenta el del proveedor. */
    fun lands(): Map<String, Int> = landed
    private val landed by derivedStateOf { lands(groups) }
    fun old(h: Int, t: Long, opening: Boolean = false) = if (h < 0) opening else h > 0 && System.currentTimeMillis() - t > h * 3_600_000L
    /** La lista tiene canales con programas anteriores. */
    val hasPast by derivedStateOf { live?.chans.orEmpty().any { it.a > 0 && (!kid || it.g in allow) } }
    fun close() { playlist = null; live = null; raw = emptyList(); byKey = emptyMap() }
    /** La lista guardada cambió sin volver a descargarla (por ejemplo, el formato que funciona). */
    fun touch(p: Playlist) { if (playlist?.id == p.id) playlist = p; store.savePlaylist(p) }

    fun channels(gid: String): List<Channel> {
        val u = store.user
        return when (gid) {
            ALL -> cut.all
            FAV -> mine(u.fav); RECENT -> mine(u.recent)
            PAST -> cut.past
            else -> if (closed(gid) || kid && gid !in allow) emptyList() else parts[gid].orEmpty()
        }
    }

    private fun mine(l: List<String>) = l.mapNotNull { byKey[it]?.takeIf { c -> !kid || c.g in allow } }
    /** Grupos de canales que no salen en «Todos»: ocultos, no permitidos o bloqueados. */
    fun closedGroups(): Set<String> = cut.shut

    /* ---- Direcciones ---- */
    private fun path(p: Playlist, kind: String, rest: String, srv: String = base(p)) = srv + "/" + kind + "/" + enc(p.user) + "/" + enc(p.pass) + "/" + rest
    fun liveUrls(p: Playlist, ch: Channel): List<Attempt> {
        if (ch.u.isNotEmpty()) return if (ch.u.contains(".m3u8", true)) listOf(Attempt(ch.u, true)) else listOf(Attempt(ch.u), Attempt(ch.u, true))
        val f = p.fmt.ifEmpty { store.settings.fmt }; val fm = p.info?.fm.orEmpty()
        val order = when {
            f == "ts" || f == "m3u8" -> listOf(f)
            else -> (if (fm.isNotEmpty() && "m3u8" !in fm) listOf("ts", "m3u8") else listOf("m3u8", "ts")).let { if (p.okFmt.isNotEmpty() && p.okFmt != it[0]) it.reversed() else it }
        }
        fun one(b: String, f: String) = Attempt(path(p, "live", ch.i + "." + f, b), f == "m3u8", b)
        // Si ya se sabe qué formato funciona, antes se cambia de servidor que de formato.
        return if (p.okFmt.isNotEmpty()) order.flatMap { f -> bases(p).map { one(it, f) } } else bases(p).flatMap { b -> order.map { one(b, it) } }
    }
    /** El mismo canal en esta lista (primero la calidad más parecida) y en las demás ya descargadas. */
    suspend fun copies(p: Playlist, ch: Channel): List<Copy> { val here = live?.chans.orEmpty(); val how = store.settings.backup; val lists = store.settings.playlists
        return withContext(Dispatchers.Default) { val same = sameChan(ch.n); val q = grade(ch.n)
            fun pick(o: Playlist, l: List<Channel>) = l.filter { (o.id != p.id || it.k != ch.k) && same(it.n) }.sortedWith(compareBy({ kotlin.math.abs(grade(it.n) - q) }, { -grade(it.n) })).take(4).map { Copy(o, it) }
            (pick(p, here) + (if (how == "list") emptyList() else lists.filter { it.id != p.id }.flatMap { o -> store.get(o.id + "-directo", LiveData.serializer())?.let { pick(o, it.chans) }.orEmpty() })).take(8) } }
    fun canArchive(ch: Channel, p: Programme, now: Long = System.currentTimeMillis()) = ch.a > 0 && p.start < now && p.start > now - ch.a * 86_400_000L

    /** Direcciones para ver un programa ya emitido, por orden de preferencia. Un panel Xtream acepta una, dos o las tres. */
    fun archiveUrls(p: Playlist, ch: Channel, pr: Programme, now: Long = System.currentTimeMillis() / 1000): List<Attempt> {
        val s = pr.start / 1000; val e = pr.end / 1000; val mins = (e - s + 59) / 60 + 5
        fun panel(h: String, u: String, w: String, id: String, off: Long): List<Attempt> {
            val at = Calendar.getInstance(TimeZone.getTimeZone("UTC")).run { timeInMillis = (s + off) * 1000; String.format(java.util.Locale.ROOT, "%tF:%<tH-%<tM", this) }
            return listOf(Attempt("$h/timeshift/$u/$w/$mins/$at/$id.ts"), Attempt("$h/timeshift/$u/$w/$mins/$at/$id.m3u8", true), Attempt("$h/streaming/timeshift.php?username=$u&password=$w&stream=$id&start=$at&duration=$mins"))
        }
        if (ch.ct == "xtream") return panel(base(p), enc(p.user), enc(p.pass), ch.i, p.info?.off ?: 0)
        // Una M3U sacada de un panel Xtream se reconoce por sus direcciones, aunque no diga cómo es su archivo.
        if (ch.ct == "xc" || ch.cs.isEmpty() && ch.ct in PLAIN) XC.find(ch.u)?.destructured?.let { (h, u, w, id) -> return panel(h, u, w, id, TimeZone.getDefault().getOffset(pr.start) / 1000L) }
        val url = when {
            (ch.ct.startsWith("flussonic") || ch.ct.startsWith("fs")) && ".m3u8" in ch.u -> ch.u.replace(Regex("/([^/.]+)\\.m3u8")) { "/${it.groupValues[1]}-$s-${e - s}.m3u8" }
            (ch.ct.startsWith("flussonic") || ch.ct.startsWith("fs")) && Regex("/mpegts(\\?|$)").containsMatchIn(ch.u) -> ch.u.replace(Regex("/mpegts(?=\\?|$)"), "/timeshift_abs-$s.ts")
            ch.cs.isNotEmpty() -> fill(ch.cs, s, e, now).let { if (it.startsWith("http", true)) it else if (it.startsWith("?") && '?' in ch.u) ch.u + "&" + it.drop(1) else ch.u + it }
            else -> ch.u + (if ('?' in ch.u) "&" else "?") + "utc=$s&lutc=$now"
        }
        return listOf(Attempt(url, ".m3u8" in url))
    }
    /** Variables de las listas M3U: {utc}, ${start}, {duration:60}, {utc:Y-m-d:H-M}… */
    private fun fill(t: String, s: Long, e: Long, now: Long): String {
        fun date(at: Long, f: String) = Calendar.getInstance().run { timeInMillis = at * 1000; f.map { c -> if (c in "YmdHMS") String.format(java.util.Locale.ROOT, "%t$c", this) else "$c" }.joinToString("") }
        val v = mapOf("utc" to s, "start" to s, "utcend" to e, "end" to e, "lutc" to now, "now" to now, "timestamp" to now, "duration" to e - s, "offset" to now - s)
        return Regex("\\$?\\{(\\w+)(?::([^}]+))?\\}").replace(t) { m -> val k = m.groupValues[1]; val f = m.groupValues[2]; val x = v[k]; val div = f.toLongOrNull()
            if (k.length == 1 && k in "YmdHMS") date(s, k) else if (x == null) m.value else if (f.isEmpty()) "$x" else if (k == "duration" || k == "offset") "${if (div != null && div > 0) x / div else x}" else date(x, f) }
    }
    /** Dirección de una descarga; [n] va cambiando de servidor en cada intento. */
    fun fileUrl(p: Playlist, from: String, n: Int) = bases(p).let { path(p, from.substringBefore('/'), from.substringAfter('/'), it[n % it.size]) }
    fun movieUrl(p: Playlist, m: VodItem, ext: String = "") = m.u.ifEmpty { path(p, "movie", m.i + "." + ext.ifEmpty { m.x.ifEmpty { "mp4" } }) }

    /* ---- Películas y series ---- */
    private fun vodKey(p: Playlist, kind: String, cat: String) = "${p.id}-vod-$kind-$cat"
    @Serializable private class VodCache(val t: Long, val d: List<VodItem>)
    @Serializable private class CatCache(val t: Long, val d: List<Group>)

    suspend fun vodCats(kind: String): List<Group> {
        val p = playlist ?: return emptyList()
        if (!p.xtream) return (if (kind == MOVIE) live?.mc else live?.sc).orEmpty()
        val key = vodKey(p, kind, "grupos")
        store.get(key, CatCache.serializer())?.takeIf { fresh(it.t) }?.let { return it.d }
        return rows(p, if (kind == MOVIE) "get_vod_categories" else "get_series_categories") { r, _ -> Group(r["category_id"].orEmpty(), r["category_name"]?.ifBlank { null } ?: "Sin nombre") }
            .also { store.put(key, CatCache.serializer(), CatCache(System.currentTimeMillis(), it)) }
    }
    /** Mismo plazo que los canales; al actualizar la lista se vacía. */
    private fun fresh(t: Long) = !old(store.settings.refreshHours, t)

    /** [cat] nulo = catálogo entero, solo para buscar. */
    suspend fun vodItems(kind: String, cat: String?): List<VodItem> {
        val p = playlist ?: return emptyList()
        if (cat == null && !p.xtream) return vodCats(kind).flatMap { vodItems(kind, it.id) }
        val key = vodKey(p, kind, if (cat == null) "todo3" else "c$cat".takeIf { p.xtream } ?: cat)
        synchronized(mem) { mem[key] }?.let { return it }
        val hit = store.get(key, VodCache.serializer())
        val l = if (hit != null && (!p.xtream || fresh(hit.t))) (if (p.xtream) hit.d else vodCats(kind).firstOrNull { it.id == cat }?.n.orEmpty().let { n -> hit.d.map { it.copy(g = n) } }) else {       // en una M3U el grupo es su nombre
            if (!p.xtream) return emptyList()
            rows(p, if (kind == MOVIE) "get_vod_streams" else "get_series", if (cat == null) "" else "&category_id=" + enc(cat)) { r, _ -> slim(kind, r, cat) }
                .also { store.put(key, VodCache.serializer(), VodCache(System.currentTimeMillis(), it)) }
        }
        synchronized(mem) { mem[key] = l }
        return l
    }
    /** El catálogo entero ya está en el dispositivo: usarlo no descarga nada. */
    suspend fun hasAll(kind: String): Boolean { val p = playlist ?: return false; if (!p.xtream) return true; val key = vodKey(p, kind, "todo3"); return synchronized(mem) { key in mem } || store.dated(key)?.let(::fresh) == true }
    /** Lo último que ha añadido el proveedor, si lo dice: un título por nombre, aunque esté en varias calidades. */
    suspend fun newest(kind: String, max: Int = 24, days: Int = 60): List<VodItem> { val from = System.currentTimeMillis() / 1000 - days * 86_400L; val l = findable(kind)
        return withContext(Dispatchers.Default) { l.filter { it.ad > from }.sortedByDescending { it.ad }.asSequence().distinctBy { titleKey(it.n) }.take(max).toList() } }
    /** Catálogo entero sin los grupos ocultos, para buscar. */
    suspend fun findable(kind: String): List<VodItem> { val all = vodItems(kind, null)
        if (!kid && (store.user.hidden + locks.map { it.removePrefix("g/") }).none { it.startsWith("$kind/") }) return all
        val ok = HashMap<String, Boolean>(); return all.filter { x -> ok.getOrPut(x.g) { "$kind/${x.g}".let { sees(it) && !closed(it) } } } }
    /** [cat]: la categoría por la que se ha preguntado; un título puede estar en varias. */
    private fun slim(kind: String, r: Map<String, String>, cat: String?): VodItem? {
        val id = r[if (kind == MOVIE) "stream_id" else "series_id"]?.ifEmpty { null } ?: return null
        val y = if (kind == MOVIE) r["year"] else r["releaseDate"] ?: r["release_date"]
        return VodItem("x$id", r["name"].orEmpty().trim(), id, web(r[if (kind == MOVIE) "stream_icon" else "cover"]), r["rating"]?.toFloatOrNull() ?: 0f, if (kind == MOVIE) r["container_extension"]?.ifEmpty { null } ?: "mp4" else "", y.orEmpty().take(4), g = cat ?: r["category_id"].orEmpty(), ad = r[if (kind == MOVIE) "added" else "last_modified"]?.toLongOrNull()?.takeIf { it > 0 } ?: 0)
    }

    suspend fun detail(kind: String, it: VodItem): Detail {
        val p = playlist ?: return Detail()
        if (!p.xtream) {
            if (kind == MOVIE) return Detail()
            // Los favoritos y «Continuar» se guardan sin episodios: se recuperan del catálogo.
            val full = if (it.eps.isEmpty()) vodItems(SERIES, null).firstOrNull { x -> x.id == it.id } ?: it else it
            return Detail(seasons = seasons(full.eps.map { e -> Episode("${it.id}:${e.s}x${e.e}", e.s, e.e, e.n.ifEmpty { "Episodio ${e.e}" }, e.u, ua = it.ua) }))
        }
        fun back(x: JsonElement?) = web(((if (x is JsonArray) x.firstOrNull() else x) as? JsonPrimitive)?.contentOrNull)
        if (kind == MOVIE) {
            val r = api(p, "get_vod_info", "&vod_id=" + it.i).obj(); val f = r?.get("info").obj(); val d = r?.get("movie_data")
            return Detail(f.str("plot", "description"), f.str("genre"), f.str("cast", "actors"), f.str("director"), f.str("releasedate", "release_date").ifEmpty { it.y }.take(4),
                (f.str("duration_secs").toLongOrNull() ?: 0) * 1000, back(f?.get("backdrop_path")), web(f.str("movie_image")).ifEmpty { it.l }, d.str("container_extension"), f.str("rating").toFloatOrNull() ?: it.r, tech = told(f), yt = ytId(f.str("youtube_trailer", "trailer")), tmdb = f.str("tmdb_id", "tmdb"))
        }
        val r = api(p, "get_series_info", "&series_id=" + it.i).obj(); val f = r?.get("info").obj(); val eps = ArrayList<Episode>()
        r?.get("episodes").items().forEach { l ->
            l.items().forEach { e ->
                val s = e.str("season").toIntOrNull() ?: 1; val n = e.str("episode_num").toIntOrNull() ?: (eps.count { x -> x.s == s } + 1); val inf = e.obj()?.get("info").obj()
                val t = e.str("title").replace(Regex("^.*?S\\d+\\s*E\\d+\\s*[-–:.]*\\s*", RegexOption.IGNORE_CASE), "").trim()
                eps += Episode("e" + e.str("id"), s, n, t.ifEmpty { "Episodio $n" }, path(p, "series", e.str("id") + "." + e.str("container_extension").ifEmpty { "mp4" }), inf.str("plot"), web(inf.str("movie_image")), (inf.str("duration_secs").toLongOrNull() ?: 0) * 1000, tech = told(inf))
            }
        }
        return Detail(f.str("plot"), f.str("genre"), f.str("cast"), "", f.str("releaseDate", "release_date").ifEmpty { it.y }.take(4), 0, back(f?.get("backdrop_path")), web(f.str("cover")).ifEmpty { it.l }, "", f.str("rating").toFloatOrNull() ?: it.r, seasons(eps), yt = ytId(f.str("youtube_trailer", "trailer")), tmdb = f.str("tmdb_id", "tmdb"))
    }
    /** Datos técnicos que da el panel; muchos no dan ninguno. */
    private fun told(i: JsonObject?): Tech? {
        val v = i?.get("video").obj() ?: return null; val a = i?.get("audio").obj(); val w = v.str("width").toIntOrNull() ?: 0; val h = v.str("height").toIntOrNull() ?: 0; if (h <= 0) return null
        val f = v.str("avg_frame_rate", "r_frame_rate").split('/').mapNotNull { it.toDoubleOrNull() }
        return Tech(w, h, codecName(v.str("codec_name")), when (v.str("color_transfer")) { "smpte2084" -> "HDR"; "arib-std-b67" -> "HLG"; else -> "" }, if (f.size == 2 && f[1] > 0) fpsOf(f[0] / f[1]) else 0f,
            if (a == null) emptyList() else listOf(Snd(tongue(a["tags"].str("language")), codecName(a.str("codec_name")), a.str("channels").toIntOrNull() ?: 0)))
    }

    /* ---- Calidad de películas y series ---- */
    /** Lo ya averiguado en esta lista, por título. */
    var tech by mutableStateOf<Map<String, Tech>>(emptyMap()); private set
    private val techs = MapSerializer(String.serializer(), Tech.serializer())
    /** Lee la cabecera del archivo, unos 128 KB, y la recuerda. [also]: la serie a la que pertenece el episodio. */
    suspend fun probe(id: String, url: String, ua: String, also: String = "") {
        val p = playlist ?: return; if (id in tech || ".m3u8" in url) return
        val t = try { readHeader { from, max -> net.via(p.id).part(url, ua, from, max) } } catch (e: java.io.IOException) { Log.add("Datos del vídeo", e); null } ?: return
        withContext(Dispatchers.Main) { if (playlist?.id != p.id) return@withContext
            val l = (tech - id - also).entries.toList().takeLast(800).associateTo(LinkedHashMap()) { it.key to it.value }; l[id] = t; if (also.isNotEmpty()) l[also] = t
            tech = l; store.save(p.id + "-tecnica", techs, l) }
    }
    /** Cuántas películas y series tiene la lista. Se cuenta una vez por actualización y sin guardar el catálogo. */
    suspend fun tally(p: Playlist) {
        if (!p.xtream || p.updated == 0L || p.counted >= p.updated) return
        suspend fun n(action: String, key: String): Int { val ids = HashSet<String>(); try { rows(p, action) { r, _ -> r[key]?.let { ids += it }; null as Unit? } } catch (e: NetError) { if (ids.isEmpty() && e.status != 0) throw e }; return ids.size }
        val m = n("get_vod_streams", "stream_id"); val s = n("get_series", "series_id")
        withContext(Dispatchers.Main) { store.playlist(p.id)?.let { val q = it.copy(movies = m, shows = s, counted = p.updated); if (playlist?.id == p.id) playlist = q; store.savePlaylist(q) } }
    }

    private fun seasons(l: List<Episode>) = l.groupBy { it.s }.toList().sortedBy { (s, _) -> if (s == 0) 999 else s }.map { (s, e) -> Season(s, e.sortedBy { it.e }) }

    companion object {
        fun lands(l: List<Group>): Map<String, Int> = l.associate { g -> g.id to Football.land(g.n, 0, true).let { if (it == 0 && g.o.isNotEmpty()) Football.land(g.o, 0, true) else it } }
        private val XC = Regex("^(https?://[^/]+)/(?:live/)?([^/]+)/([^/]+)/(\\d+)(?:\\.\\w+)?$"); private val PLAIN = setOf("", "1", "true", "default", "append", "timeshift")
        const val ALL = "*"; const val FAV = "fav"; const val RECENT = "recent"
        /** Canales con programas anteriores. */
        const val PAST = "past"

        /** Acepta «servidor:puerto», direcciones con /c/, player_api.php o un get.php completo. */
        fun parseServer(s0: String): String {
            var s = s0.trim(); if (s.isEmpty()) return ""
            if (!Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(s)) s = "http://$s"
            return s.replace(Regex("[?#].*$"), "").replace(Regex("/(player_api|get|xmltv|panel_api)\\.php$", RegexOption.IGNORE_CASE), "").replace(Regex("/c/?$", RegexOption.IGNORE_CASE), "").trimEnd('/')
        }
        fun xtreamFromUrl(u: String): Triple<String, String, String>? {
            val m = Regex("^(https?://.+?)/(?:get|player_api|xmltv)\\.php\\?(.*)$", RegexOption.IGNORE_CASE).find(u.trim()) ?: return null
            val q = m.groupValues[2].split('&').associate { it.substringBefore('=') to runCatching { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }.getOrDefault("") }
            val a = q["username"].orEmpty(); val b = q["password"].orEmpty()
            return if (a.isEmpty() || b.isEmpty()) null else Triple(m.groupValues[1], a, b)
        }
        /** Normaliza y valida. Devuelve la lista lista para usar, o lanza el motivo. */
        fun check(p0: Playlist): Playlist {
            var p = p0
            if (p.xtream) {
                xtreamFromUrl(p.server)?.let { (s, u, w) -> p = p.copy(server = s, user = u, pass = w) }
                p = p.copy(server = parseServer(p.server))
                require(p.server.isNotEmpty() && p.user.isNotEmpty() && p.pass.isNotEmpty()) { "Escribe el servidor, el usuario y la contraseña" }
            } else {
                require(p.url.isNotEmpty()) { "Escribe la dirección de la lista" }
                if (!p.url.startsWith("http", true)) p = p.copy(url = "http://" + p.url)
            }
            val main = if (p.xtream) p.server else p.url
            p = p.copy(alt = p.alt.split(Regex("[,;\\s]+")).filter { it.isNotEmpty() }.map { if (p.xtream) parseServer(it) else if (it.startsWith("http", true)) it else "http://$it" }.distinct().filter { it != main }.joinToString(", "))
            if (p.name.isEmpty()) p = p.copy(name = Regex("^https?://([^/:]+)", RegexOption.IGNORE_CASE).find(p.server.ifEmpty { p.url })?.groupValues?.get(1) ?: "Mi lista")
            return p
        }
    }
}
