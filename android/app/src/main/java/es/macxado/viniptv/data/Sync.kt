package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel as Queue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

@Serializable data class Seat(val token: String = "", val mail: String = "", val off: Long = 0, /** 2: ya sabe recibir las fotos de perfil; 3: las claves de API y el control parental; 4: el fútbol */ val v: Int = 0)
@Serializable data class Mark(val h: Long, val t: Long)
@Serializable data class Shadow(val rev: Long = 0, val m: Map<String, Mark> = emptyMap(), val p: Set<String> = emptySet())
@Serializable data class Change(val k: String, val v: JsonElement = JsonNull, val t: Long)
@Serializable private data class Push(val desde: Long, val cambios: List<Change>, val ahora: Long, val espera: Int = 0, val equipo: String = "")
@Serializable data class Pull(val rev: Long, val cambios: List<Change>, val ahora: Long)
@Serializable data class LinkCode(val codigo: String, val secreto: String, val url: String, val web: String)
/** Huella de un dato que no debe salir del equipo. */
fun digest(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(("viniptv " + s).toByteArray()).joinToString("") { "%02x".format(it) }
/** Código a la espera de que se confirme en la web. Se guarda: Android puede cerrar la app mientras se está en el navegador. */
@Serializable data class LinkWait(val code: LinkCode? = null, val at: Long = 0)
@Serializable data class LinkState(val estado: String, val token: String = "", val correo: String = "")

/** Qué cambió al recibir datos, para refrescar solo eso. */
data class Did(val open: Boolean = false, val epg: Boolean = false)

/**
 * Cuenta, perfiles y sincronización con el servidor propio (carpeta servidor/).
 * Lo que se comparte se aplana en claves; se guarda una huella con fecha de cada una y se envían las que cambian. Gana el cambio más reciente.
 * La tele Samsung usa las mismas claves (app/js/sync.js, donde está la lista): si cambias una, cambia la otra.
 */
class Sync(private val store: Store, private val src: Source, http: OkHttpClient, private val scope: CoroutineScope, private val base: String = BuildConfig.CUENTA, private val device: String = "", private val bell: Bell? = null, private val wires: Wires? = null, private val show: (Did) -> Unit) {
    private val http = http.newBuilder().readTimeout(45, TimeUnit.SECONDS).build()
    private var seat by mutableStateOf(store.load("cuenta", Seat.serializer()) ?: Seat())
    private var sh = store.load("sombra", Shadow.serializer()) ?: Shadow()
    val on get() = seat.token.isNotEmpty(); val mail get() = seat.mail
    var err by mutableStateOf(""); private set
    var at by mutableStateOf(0L); private set
    private val kick = Queue<Unit>(Queue.CONFLATED); private var job: Job? = null; private var soon: Job? = null; private var awake = false
    private var tale: Job? = null; private var due = 0L; private var rest = 0L; private var sending = false
    init {
        // 7: «Enviar errores» pasa a venir encendido. Con fecha cero, manda lo que haya en la cuenta: quien lo desactivó sigue así.
        if (on && seat.v < 7) store.update { it.copy(sendLog = true) }
        store.dirty = ::touched; bell?.dirty = ::touched; Log.heard = { scope.launch { tell() } }
        // Las versiones anteriores daban por recibido lo que no conocían: se pide otra vez, una sola.
        if (on && seat.v < V) { keep(sh.copy(rev = 0, m = sh.m.filterKeys { k -> !(seat.v < 2 && k.startsWith("foto/") || seat.v < 3 && (NEW3.any { k.startsWith(it) } || k.removePrefix("aj/") in EXTRA) || seat.v < 5 && (ball(k) || k.startsWith("wg/")) || seat.v < 8 && k.startsWith("d/") && k.split('/').getOrNull(3).let { it == "co" || it == "fg" }) }.let { m -> if (seat.v < 7) m + (SL to Mark(hash(JsonPrimitive(true)), 0)) else m }, p = if (seat.v < 7) sh.p - SL else sh.p)); keepSeat(seat.copy(v = V)) } }

    private fun now() = System.currentTimeMillis() + seat.off
    private fun keep(s: Shadow) { if (s != sh) { sh = s; store.save("sombra", Shadow.serializer(), s) } }
    private fun keepSeat(s: Seat) { if (s != seat) { seat = s; store.save("cuenta", Seat.serializer(), s) } }
    private fun clock(r: Pull) { val d = r.ahora - System.currentTimeMillis(); keepSeat(seat.copy(off = if (abs(d) > 3000) d else 0)) }

    /* ---- Estado local <-> claves ---- */
    private fun thin(x: VodItem) = buildJsonObject { fun s(k: String, v: String) { if (v.isNotEmpty()) put(k, v) }
        s("id", x.id); s("n", x.n); s("i", x.i); s("l", x.l); if (x.r > 0f) put("r", x.r); s("x", x.x); s("y", x.y); s("u", x.u); s("ua", x.ua); s("ck", x.ck) }
    internal fun flat(all: Boolean): Map<String, JsonElement> {
        val o = LinkedHashMap<String, JsonElement>(); val s = store.settings; fun out(k: String, v: JsonElement?) { if (k.length <= MAX && v != null) o[k] = v }; val one = JsonPrimitive(1)
        s.profs.forEach { out("perfil/${it.id}", buildJsonObject { put("n", it.n); put("c", it.c) }); out("foto/${it.id}", store.photos[it.id]?.let(::JsonPrimitive)) }
        s.playlists.forEach { p -> out("lista/${p.id}", buildJsonObject { LISTA.forEach { (k, get) -> get(p).let { v -> if (v.isNotEmpty()) put(k, v) } } }) }
        // Aparte de la lista: las versiones que no lo conocen la reescriben sin él.
        s.playlists.forEach { p -> wires?.house?.get(p.id)?.let { w -> out("wg/${p.id}", buildJsonObject { put("n", w.name); put("t", w.text); if (!w.on) put("off", 1) }) } }
        HOUSE.forEach { out("aj/$it", s.aj(it)) }
        // Solo si no están vacíos: un dispositivo recién actualizado no debe pisar con vacíos lo que ya haya en la cuenta.
        EXTRA.forEach { k -> s.aj(k).takeIf { it != PLAIN.aj(k) || k == "sendLog" }?.let { out("aj/$k", it) } }
        s.kids.forEach { out("kid/$it", one) }; s.shut.forEach { out("pide/$it", one) }; s.allow.forEach { (p, l) -> l.forEach { out("k/$p/$it", one) } }; s.locks.forEach { (p, l) -> l.forEach { out("b/$p/$it", one) } }
        bell?.turn(s.pid); val stale = now() - 6 * 3_600_000L
        s.profs.forEach { p -> if (all || p.id == s.pid) { val b = "aj/${p.id}/"
            // Lo del fútbol, solo lo que no es lo de serie. Equipos, ligas ocultas y avisos van uno a uno: así se suman los de dos dispositivos.
            BALL.forEach { k -> s.of(p.id, k)?.takeIf { it != PLAIN.aj(k) }?.let { out(b + k, it) } }; SETS.forEach { (n, k) -> s.of(p.id, k).list().forEach { out("$b$n/$it", one) } }
            bell?.of(p.id)?.let { h -> h.hand.forEach { k -> if (k.at > stale) out(b + "av/" + k.id, buildJsonObject { put("at", k.at); put("home", k.home); put("away", k.away); put("comp", k.comp); put("slug", k.slug); put("h", k.h); put("v", k.v) }) }; h.mute.forEach { out(b + "no/" + it, one) } }
            PERF.forEach { k -> out("aj/${p.id}/$k", if (p.id == s.pid) s.aj(k) else s.perf[p.id]?.get(k)) }
            s.playlists.forEach { l -> val u = store.userOf(l.id, p.id); val b = "d/${p.id}/${l.id}/"; fun strs(v: List<String>) = if (v.isEmpty()) null else JsonArray(v.map(::JsonPrimitive))
                u.fav.forEach { out(b + "f/" + it, one) }; out(b + "fo", strs(u.fav)); out(b + "r", strs(u.recent)); out(b + "c", s.lastCh[ukey(l.id, p.id)]?.let(::JsonPrimitive)); u.hidden.forEach { out(b + "h/" + it, one) }; u.names.forEach { (g, n) -> out(b + "g/" + g, JsonPrimitive(n)) }; out(b + "go", strs(u.pins)); u.order.forEach { (g, l) -> out(b + "co/" + g, strs(l)) }; out(b + "fg", strs(u.foot.sorted()))
                u.vfav.forEach { out(b + "v/${it.kind}/${it.it.id}", thin(it.it)) }; out(b + "vo", strs(u.vfav.map { "${it.kind}/${it.it.id}" }))
                u.prog.forEach { (i, g) -> out(b + "p/" + i, buildJsonObject { put("t", g.t); put("d", g.d); put("at", g.at); put("done", if (g.done) 1 else 0); put("k", g.kind); put("it", thin(g.it)); put("s", g.s); put("e", g.e) }) }
            }
        } }
        return o
    }
    /** Lo de los demás perfiles no se toca desde aquí, así que tampoco se compara. */
    private fun mine(k: String): Boolean { val a = k.split('/'); val p = store.settings.pid; return !(a[0] == "d" && a.getOrNull(1) != p || a[0] == "aj" && a.size > 2 && a[1] != p) }
    private fun diff(all: Boolean = false): Map<String, JsonElement> {
        val f = flat(all); val t = now(); val m = HashMap(sh.m); val p = HashSet(sh.p); var n = 0
        f.forEach { (k, v) -> val h = hash(v); if (m[k]?.h != h) { m[k] = Mark(h, t); p += k; n++ } }
        sh.m.forEach { (k, x) -> if (x.h != 0L && k !in f && (all || mine(k))) { m[k] = Mark(0, t); p += k; n++ } }
        if (n > 0) keep(sh.copy(m = m, p = p))
        return f
    }

    internal fun apply(l: List<Change>): Did {
        var s = store.settings; val cur = src.playlist?.id; var open = false; var epg = false; var all = false; val users = LinkedHashMap<String, UserData>(); val fo = HashMap<String, JsonElement>(); val vo = HashMap<String, JsonElement>(); val gone = ArrayList<String>(); val stale = ArrayList<String>(); val pics = LinkedHashMap<String, String>(); val hands = LinkedHashMap<String, Hand>(); bell?.turn(s.pid)
        fun one(k: String, v: JsonElement?) { val a = k.split('/')
            when {
                a[0] == "perfil" -> if (v != null) { val p = Profile(a[1], v.str("n"), v.int("c")); s = s.copy(profs = if (s.profs.any { it.id == p.id }) s.profs.map { if (it.id == p.id) p else it } else s.profs + p) }
                    else if (s.profs.size > 1 && s.profs.any { it.id == a[1] }) { if (s.pid == a[1]) { s = s.swap(s.profs.first { it.id != a[1] }.id); open = true }; s.playlists.forEach { gone += ukey(it.id, a[1]) }; s = s.withoutProfile(a[1]) }
                a[0] == "foto" -> if (s.profs.any { it.id == a[1] }) pics[a[1]] = (v as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("/9j/") }.orEmpty()
                a[0] == "lista" -> { val was = s.playlists.firstOrNull { it.id == a[1] }
                    if (v == null) { if (was != null) { s = s.withoutList(was.id).copy(playlists = s.playlists - was, active = if (s.active == was.id) s.playlists.firstOrNull { it.id != was.id }?.id.orEmpty() else s.active); s.profs.forEach { gone += ukey(was.id, it.id) }; stale += was.id; if (cur == was.id) open = true } }
                    else { val n = (was ?: Playlist(a[1], "xtream")).copy(type = v.str("type").ifEmpty { "xtream" }, name = v.str("name"), server = v.str("server"), user = v.str("user"), pass = v.str("pass"), url = v.str("url"), epgUrl = v.str("epgUrl"), ua = v.str("ua"), fmt = v.str("fmt"), alt = v.str("alt"))
                        s = s.copy(playlists = if (was != null) s.playlists.map { if (it.id == n.id) n else it } else s.playlists + n, active = s.active.ifEmpty { n.id })
                        if (cur == null) { if (s.playlists.size == 1) open = true } else if (cur == n.id && was != null && !same(was, n)) { open = true; stale += n.id } } }
                // Si la lista se va también, su túnel se queda hasta que no lo use ninguna descarga.
                a[0] == "wg" -> if (v != null || s.playlists.any { it.id == a[1] }) { if (wires?.take(a[1], v.str("n"), v?.str("t"), v.int("off") == 0) == true && cur == a[1]) open = true }
                a[0] == "aj" && a.size == 2 && a[1] in HOUSE -> if (v is JsonPrimitive) { val n = s.withAj(a[1], v); if (n != s && a[1].startsWith("epg")) epg = true; s = n }
                a[0] == "aj" && a.size == 2 -> if (a[1] in EXTRA) s = s.withAj(a[1], v as? JsonPrimitive ?: if (a[1] == "sendLog") JsonPrimitive(false) else PLAIN.aj(a[1])!!)
                a[0] == "kid" -> s = s.copy(kids = if (v == null || s.profs.none { it.id == a[1] }) s.kids - a[1] else s.kids + a[1])
                a[0] == "pide" -> s = s.copy(shut = if (v == null || s.profs.none { it.id == a[1] }) s.shut - a[1] else s.shut + a[1])
                a[0] == "k" -> if (v == null || s.profs.any { it.id == a[1] } && s.playlists.any { it.id == a[2] }) s = s.allowing(a[1], a[2], listOf(k.substring("k/${a[1]}/${a[2]}/".length)), v != null)
                a[0] == "b" -> if (v == null || s.playlists.any { it.id == a[1] }) s = s.locking(a[1], listOf(k.substring("b/${a[1]}/".length)), v != null)
                a[0] == "aj" && ball(k) -> if (s.profs.any { it.id == a[1] }) { val id = a.drop(3).joinToString("/"); if (a[1] != s.pid) all = true
                    when (a[2]) {
                        in BALL -> s = s.with(a[1], a[2], v as? JsonPrimitive ?: PLAIN.aj(a[2])!!)
                        in SETS -> { val f = SETS.getValue(a[2]); val l = s.of(a[1], f).list(); s = s.with(a[1], f, JsonPrimitive((if (v == null) l - id else (l + id).distinct()).joinToString(","))) }
                        else -> if (bell != null) { val h = hands[a[1]] ?: bell.of(a[1]); hands[a[1]] = if (a[2] == "no") h.copy(mute = h.mute - id + if (v == null) emptyList() else listOf(id)) else { val was = h.hand.firstOrNull { it.id == id }
                            // El canal lo busca cada dispositivo en su lista. Y no se avisa de lo que empezó antes de saberlo.
                            h.copy(hand = h.hand.filter { it.id != id } + if (v == null) emptyList() else listOf(Kick(id, v.long("at"), v.str("home"), v.str("away"), v.str("comp"), v.str("slug"), v.str("h"), v.str("v"), was?.since ?: System.currentTimeMillis(), was?.ch.orEmpty()))) } }
                    } }
                a[0] == "aj" -> if (v is JsonPrimitive && a[2] in PERF && s.profs.any { it.id == a[1] }) { if (a[1] == s.pid) s = s.withAj(a[2], v) else { s = s.copy(perf = s.perf + (a[1] to s.perf[a[1]].orEmpty() + (a[2] to v))); all = true } }
                a[0] == "d" && s.playlists.any { it.id == a[2] } && s.profs.any { it.id == a[1] } -> {
                    if (a[1] != s.pid) all = true; val b = "d/${a[1]}/${a[2]}/"; val r = k.substring(b.length); val id = r.substringAfter('/', ""); val key = ukey(a[2], a[1]); val u = users[key] ?: store.userOf(a[2], a[1])
                    users[key] = when (a[3]) {
                        "f" -> if (v == null) u.copy(fav = u.fav - id) else if (id in u.fav) u else u.copy(fav = u.fav + id)
                        "fo" -> { fo[key] = v ?: JsonNull; u }; "vo" -> { vo[key] = v ?: JsonNull; u }
                        "r" -> u.copy(recent = v.strs().take(40))
                        "c" -> { s = s.copy(lastCh = if (v is JsonPrimitive) s.lastCh + (key to v.content) else s.lastCh - key); u }
                        "g" -> u.copy(names = if (v is JsonPrimitive) u.names + (id to v.content) else u.names - id); "go" -> u.copy(pins = v.strs())
                        "co" -> u.copy(order = v.strs().let { if (it.isEmpty()) u.order - id else u.order + (id to it) }); "fg" -> u.copy(foot = v.strs().toSet())
                        "h" -> u.copy(hidden = if (v == null) u.hidden - id else u.hidden + id)
                        "v" -> { val kind = id.substringBefore('/'); val x = id.substringAfter('/'); val i = u.vfav.indexOfFirst { it.kind == kind && it.it.id == x }; val n = v?.let { Fav(kind, json.decodeFromJsonElement(VodItem.serializer(), it)) }
                            u.copy(vfav = if (n == null) u.vfav.filterIndexed { j, _ -> j != i } else if (i < 0) u.vfav + n else u.vfav.mapIndexed { j, y -> if (j == i) n else y }) }
                        "p" -> { val it = v.obj()?.get("it"); if (it == null) u.copy(prog = u.prog - id) else u.copy(prog = u.prog + (id to Progress(v.long("t"), v.long("d"), v.long("at"), v.int("done") != 0, v.str("k"), json.decodeFromJsonElement(VodItem.serializer(), it), v.int("s"), v.int("e")))) }
                        else -> u
                    }
                }
            }
        }
        l.sortedBy { if (it.k.startsWith("perfil/")) 0 else if (it.k.startsWith("wg/") && it.v != JsonNull) 1 else if (it.k.startsWith("lista/")) 2 else 3 }.forEach { x -> runCatching { one(x.k, x.v.takeIf { it != JsonNull }) }.onFailure { Log.add("Dato sincronizado", it) } }
        fun <T> List<T>.by(o: JsonElement?, id: (T) -> String): List<T> { val ix = o.strs().withIndex().associate { (i, k) -> k to i }; return sortedBy { ix[id(it)] ?: Int.MAX_VALUE } }
        users.keys.toList().forEach { k -> var u = users[k]!!; fo[k]?.let { o -> u = u.copy(fav = u.fav.by(o) { it }) }; vo[k]?.let { o -> u = u.copy(vfav = u.vfav.by(o) { "${it.kind}/${it.it.id}" }) }; users[k] = u }
        store.commit(s.copy(lastCh = s.lastCh - gone.toSet()), users - gone.toSet(), gone, stale)
        pics.forEach { (k, v) -> store.savePhoto(k, v) }; store.photos.keys.filter { k -> s.profs.none { it.id == k } }.forEach { store.savePhoto(it, "") }
        if (hands.isNotEmpty()) bell?.take(hands.filterKeys { k -> s.profs.any { it.id == k } })
        src.playlist?.let { p -> store.playlist(p.id)?.let { if (it != p && !open) src.touch(it) } }
        val f = flat(all); val m = HashMap(sh.m); l.forEach { m[it.k] = Mark(f[it.k]?.let(::hash) ?: 0, it.t) }
        keep(sh.copy(m = m, p = sh.p - l.mapTo(HashSet()) { it.k }))
        return Did(open, epg)
    }

    /* ---- Red ---- */
    private suspend fun post(path: String, body: String): String {
        val r = Request.Builder().url(base + path).post(body.toRequestBody("application/json".toMediaType())).apply { if (on) header("Authorization", "Bearer " + seat.token) }.build(); val c = http.newCall(r)
        return suspendCancellableCoroutine { k -> k.invokeOnCancellation { c.cancel() }
            c.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { if (k.isActive) k.resumeWithException(NetError("No se pudo conectar con el servidor de la cuenta")) }
                override fun onResponse(call: Call, response: Response) { val res = runCatching { response.use { x -> val t = x.body.string(); if (!x.isSuccessful) throw NetError(runCatching { json.parseToJsonElement(t).str("error") }.getOrDefault("").ifEmpty { "El servidor respondió HTTP ${x.code}" }, x.code); t } }
                    if (k.isActive) res.fold({ k.resume(it) }, { k.resumeWithException(if (it is NetError) it else NetError("No se pudo conectar con el servidor de la cuenta")) }) }
            }) }
    }
    private suspend fun sync(p: Push): Pull { val b = withContext(Dispatchers.Default) { json.encodeToString(Push.serializer(), p) }; val t = post("/api/sync", b); return withContext(Dispatchers.Default) { json.decodeFromString(Pull.serializer(), t) } }

    private fun batch(f: Map<String, JsonElement>): List<Change> { var full: Map<String, JsonElement>? = null; var size = 0; val out = ArrayList<Change>()
        for (k in sh.p) { val x = sh.m[k] ?: continue; val v = if (x.h == 0L) JsonNull else f[k] ?: (full ?: flat(true).also { full = it })[k] ?: JsonNull; size += v.toString().length + k.length + 40; if (size > 1_000_000 || out.size >= 500) break; out += Change(k, v, x.t) }
        return out }
    private suspend fun loop() { var fails = 0
        while (on) {
            val send = batch(diff()); if (send.isEmpty() && !awake) return
            val push = Push(sh.rev, send, now(), if (send.isEmpty()) 25 else 0, device)
            val r = try {
                if (send.isNotEmpty()) sync(push) else coroutineScope { val poll = async { runCatching { sync(push) } }; select { poll.onAwait { it }; kick.onReceive { null } }.also { poll.cancel() } }?.getOrThrow() ?: continue
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                err = e.message.orEmpty(); if ((e as? NetError)?.status == 401) { lost(); return show(Did()) }
                if (fails++ == 0) Log.add("Sincronizar", e); if (!awake) return
                val ms = minOf(60_000L, 4000L shl fails.coerceAtMost(5)); coroutineScope { val w = async { delay(ms) }; select { w.onAwait {}; kick.onReceive {} }; w.cancel() }; continue
            }
            fails = 0; err = ""; at = System.currentTimeMillis(); clock(r)
            keep(sh.copy(p = sh.p - send.filter { sh.m[it.k]?.t == it.t }.mapTo(HashSet()) { it.k }))
            diff()                                     // lo que haya cambiado aquí mientras tanto lleva su propia fecha
            val news = r.cambios.filter { (sh.m[it.k]?.t ?: -1) < it.t }; val did = if (news.isEmpty()) null else apply(news)
            keep(sh.copy(rev = r.rev, m = if (sh.m[SL]?.t == 0L) sh.m - SL else sh.m)); if (did != null) show(did)      // la cuenta no decía nada de «Enviar errores»: se le dice
        }
    }
    private fun run() { if (!on) return; if (job?.isActive == true) kick.trySend(Unit) else job = scope.launch { loop() } }
    /** Cuántos datos quedan por enviar. */
    fun changed(): Int { diff(); return sh.p.size }
    internal fun pending() = sh.p.toString().take(600)
    /**
     * Registro: con «Enviar registro», que viene encendido, y una vez avisado, lo nuevo se manda a la cuenta en grupos; los fallos, enseguida, y el contexto, cada minuto.
     * Un envío fallido no se apunta: se llamaría a sí mismo. Lo que se apunta sin cuenta o con el envío desactivado no se manda después.
     */
    private fun tell() {
        if (!on || !store.settings.sendLog) { Log.told = Log.last; return }; if (sending || !telling) return; val l = Log.after(Log.told); if (l.isEmpty()) return
        val now = System.currentTimeMillis(); val at = maxOf(now + if (l.all { it.soft }) 60_000 else 5000, rest); if (tale?.isActive == true && at >= due) return
        tale?.cancel(); due = at; tale = scope.launch { delay(at - now); push() }
    }
    private suspend fun push() { if (sending) return; sending = true
        try { while (true) { val l = if (telling) Log.after(Log.told).take(200) else emptyList(); if (l.isEmpty()) break
            post("/api/registro", buildJsonObject { put("version", BuildConfig.VERSION_NAME); put("ahora", System.currentTimeMillis()); put("lineas", JsonArray(l.map { JsonArray(listOf(JsonPrimitive(it.t), JsonPrimitive(it.s))) })) }.toString()); Log.told = l.last().n }; rest = 0 }
        catch (e: CancellationException) { throw e } catch (e: Exception) { rest = System.currentTimeMillis() + 300_000; scope.launch { delay(1000); tell() } } finally { sending = false } }
    /** Los errores se envían. */
    val telling get() = on && store.settings.let { it.sendLog && it.logSaid }
    /** Falta avisar de que se envían: solo al conectar la cuenta, nunca al actualizar. Espera a saber si en la cuenta ya se había desactivado. */
    val untold get() = on && at > 0 && store.settings.let { it.sendLog && it.logAsk && !it.logSaid }
    private fun touched() { if (!on) return; tell(); soon?.cancel(); soon = scope.launch { delay(900); diff(); if (sh.p.isNotEmpty()) run() } }
    /** Con la app a la vista se escucha al servidor; al salir se envía lo pendiente y se para. */
    fun wake() { awake = true; run(); tell() }
    fun rest() { awake = false; run(); if (!sending && telling) { tale?.cancel(); tale = scope.launch { push() } } }

    suspend fun code(name: String, kind: String) = json.decodeFromString(LinkCode.serializer(), post("/api/enlace", buildJsonObject { put("nombre", name); put("tipo", kind); put("equipo", device); put("listas", store.settings.playlists.size) }.toString()))
    suspend fun state(secret: String) = json.decodeFromString(LinkState.serializer(), post("/api/enlace/estado", buildJsonObject { put("secreto", secret) }.toString()))

    /** Primer enlace: manda lo que ya haya en la cuenta y lo de este dispositivo se suma. */
    suspend fun join(token: String, mail: String) {
        job?.cancel(); seat = Seat(token, mail, v = V); sh = Shadow()
        val r = try { sync(Push(0, emptyList(), System.currentTimeMillis(), equipo = device)) } catch (e: Exception) { seat = Seat(); throw e }
        clock(r); val had = r.cambios.associate { it.k to it.v }
        store.settings.playlists.forEach { p -> if (had["lista/${p.id}"].let { it == null || it == JsonNull }) had.entries.firstOrNull { (k, v) -> k.startsWith("lista/") && v is JsonObject && store.playlist(k.substring(6)) == null && same(p, Playlist("", v.str("type"), server = v.str("server"), user = v.str("user"), pass = v.str("pass"), url = v.str("url"))) }?.let { if ("lista/${p.id}" !in had) store.renamePlaylist(p.id, it.key.substring(6)) } }
        if (!store.settings.logSaid) store.update { it.copy(logAsk = true) }
        val f = flat(true)
        apply(r.cambios.mapNotNull { x -> val a = x.k.split('/'); val m = f[x.k]
            if (a[0] != "d" || m == null || x.v == JsonNull) x else when (a[3]) { "p" -> if (m.long("at") > x.v.long("at")) null else x; "r" -> x.copy(v = JsonArray((x.v.strs() + m.strs()).distinct().take(40).map(::JsonPrimitive))); else -> x } })
        wires?.join(); diff(true); keep(sh.copy(rev = r.rev)); store.save("cuenta", Seat.serializer(), seat); at = System.currentTimeMillis(); err = ""; run()
    }
    private fun lost() { wires?.leave(); keepSeat(Seat()); keep(Shadow()); at = 0 }
    fun leave() { job?.cancel(); val t = seat; scope.launch { runCatching { post("/api/salir", "{}") }; if (seat == t) lost() } }

    companion object {
        private const val MAX = 600
        /** Ajustes de cada perfil y de toda la casa. Los demás son de cada aparato. */
        val PERF = listOf("theme", "mode", "tint", "seed", "h12", "audioLang", "resumeLast", "autoNext", "seekStep")
        /** Del perfil, pero solo en este dispositivo: no se sincroniza. */
        val OWN = listOf("vch", "vca", "vvod", "aspect", "pip", "noBar", "listName", "home", "noScore", "subSize", "finds")
        /** Lo que un perfil no hereda del que estaba abierto: acabaría en la cuenta como si lo hubiera elegido él, o enseñaría lo que ha buscado otro. */
        val FRESH get() = BALL + SETS.values + "finds"
        /** Fútbol, de cada perfil y sincronizado. [SETS]: listas separadas por comas, que viajan elemento a elemento. Además, «av/» partidos con aviso y «no/» los que no avisan. */
        val BALL = listOf("football", "kick", "kickMin"); val SETS = mapOf("eq" to "teams", "liga" to "noComps")
        private fun ball(k: String) = k.split('/').let { it.size > 2 && it[0] == "aj" && (it.size == 3 && it[2] in BALL || it.size > 3 && (it[2] in SETS || it[2] == "av" || it[2] == "no")) }
        val HOUSE = listOf("ua", "refreshHours", "epgHours", "backup", "epgSource", "epgOffset")
        /** De toda la casa también, pero solo se envían si tienen valor. */
        val EXTRA = listOf("tmdb", "omdb", "osub", "pin", "pinWord", "pinFor", "pinSet", "sendLog")
        private const val V = 8; private const val SL = "aj/sendLog"; private val NEW3 = listOf("kid/", "pide/", "k/", "b/"); private val PLAIN = Settings()
        private val LISTA = listOf<Pair<String, (Playlist) -> String>>("type" to { it.type }, "name" to { it.name }, "server" to { it.server }, "user" to { it.user }, "pass" to { it.pass }, "url" to { it.url }, "epgUrl" to { it.epgUrl }, "ua" to { it.ua }, "fmt" to { it.fmt }, "alt" to { it.alt })
        private fun same(a: Playlist, b: Playlist) = a.type == b.type && (if (a.xtream) a.server == b.server && a.user == b.user && a.pass == b.pass else a.url == b.url)
        private fun hash(v: JsonElement): Long { var a = -0x340d631b7bdddcdbL; for (c in v.toString()) { a = a xor c.code.toLong(); a *= 0x100000001b3L }; return if (a == 0L) 1 else a }
        private fun JsonElement?.long(k: String) = str(k).toDoubleOrNull()?.toLong() ?: 0L
        private fun JsonElement?.int(k: String) = long(k).toInt()
        private fun JsonElement?.strs() = (this as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
    }
}

/* ---- Perfiles sobre los ajustes ---- */
/** El primer perfil conserva los ficheros de siempre. */
fun ukey(list: String, pid: String) = if (pid == "p1") list else "$list@$pid"
fun Settings.aj(k: String): JsonPrimitive? = when (k) {
    "theme" -> JsonPrimitive(theme); "mode" -> JsonPrimitive(mode); "tint" -> JsonPrimitive(tint); "seed" -> JsonPrimitive(seed); "h12" -> JsonPrimitive(h12); "audioLang" -> JsonPrimitive(audioLang); "resumeLast" -> JsonPrimitive(resumeLast); "autoNext" -> JsonPrimitive(autoNext); "seekStep" -> JsonPrimitive(seekStep)
    "ua" -> JsonPrimitive(ua); "refreshHours" -> JsonPrimitive(refreshHours); "epgHours" -> JsonPrimitive(epgHours); "backup" -> JsonPrimitive(backup); "epgSource" -> JsonPrimitive(epgSource); "epgOffset" -> JsonPrimitive(epgOffset)
    "tmdb" -> JsonPrimitive(tmdb); "omdb" -> JsonPrimitive(omdb); "osub" -> JsonPrimitive(osub); "pin" -> JsonPrimitive(pin); "pinWord" -> JsonPrimitive(pinWord); "pinFor" -> JsonPrimitive(pinFor); "pinSet" -> JsonPrimitive(pinSet); "sendLog" -> JsonPrimitive(sendLog)
    "vch" -> JsonPrimitive(vch); "vca" -> JsonPrimitive(vca); "vvod" -> JsonPrimitive(vvod); "aspect" -> JsonPrimitive(aspect); "pip" -> JsonPrimitive(pip); "noBar" -> JsonPrimitive(noBar); "listName" -> JsonPrimitive(listName); "home" -> JsonPrimitive(home); "noScore" -> JsonPrimitive(noScore); "subSize" -> JsonPrimitive(subSize); "finds" -> JsonPrimitive(finds); "football" -> JsonPrimitive(football); "teams" -> JsonPrimitive(teams); "noComps" -> JsonPrimitive(noComps); "kick" -> JsonPrimitive(kick); "kickMin" -> JsonPrimitive(kickMin); else -> null
}
fun Settings.withAj(k: String, v: JsonPrimitive): Settings = when (k) {
    "theme" -> copy(theme = v.content); "mode" -> copy(mode = v.content); "tint" -> copy(tint = v.content); "seed" -> copy(seed = v.content); "h12" -> copy(h12 = v.booleanOrNull ?: h12); "audioLang" -> copy(audioLang = v.content); "resumeLast" -> copy(resumeLast = v.booleanOrNull ?: resumeLast); "autoNext" -> copy(autoNext = v.booleanOrNull ?: autoNext); "seekStep" -> copy(seekStep = v.intOrNull ?: seekStep)
    "ua" -> copy(ua = v.content); "refreshHours" -> copy(refreshHours = v.intOrNull ?: refreshHours); "epgHours" -> copy(epgHours = v.intOrNull ?: epgHours); "backup" -> copy(backup = v.content); "epgSource" -> copy(epgSource = v.content); "epgOffset" -> copy(epgOffset = v.intOrNull ?: epgOffset)
    "tmdb" -> copy(tmdb = v.content); "omdb" -> copy(omdb = v.content); "osub" -> copy(osub = v.content); "pin" -> copy(pin = v.content); "pinWord" -> copy(pinWord = v.content); "pinFor" -> copy(pinFor = v.intOrNull ?: pinFor); "sendLog" -> copy(sendLog = v.booleanOrNull ?: sendLog); "pinSet" -> copy(pinSet = v.booleanOrNull ?: pinSet)
    "vch" -> copy(vch = v.content); "vca" -> copy(vca = v.content); "vvod" -> copy(vvod = v.content); "aspect" -> copy(aspect = v.content); "pip" -> copy(pip = v.booleanOrNull ?: pip); "noBar" -> copy(noBar = v.booleanOrNull ?: noBar); "listName" -> copy(listName = v.booleanOrNull ?: listName); "home" -> copy(home = v.booleanOrNull ?: home); "noScore" -> copy(noScore = v.booleanOrNull ?: noScore); "subSize" -> copy(subSize = v.intOrNull ?: subSize); "finds" -> copy(finds = v.content); "football" -> copy(football = v.booleanOrNull ?: football); "teams" -> copy(teams = v.content); "noComps" -> copy(noComps = v.content); "kick" -> copy(kick = v.booleanOrNull ?: kick); "kickMin" -> copy(kickMin = v.intOrNull ?: kickMin); else -> this
}
/** Un ajuste de un perfil cualquiera. */
private fun Settings.of(p: String, k: String): JsonPrimitive? = if (p == pid) aj(k) else perf[p]?.get(k)
private fun Settings.with(p: String, k: String, v: JsonPrimitive): Settings = if (p == pid) withAj(k, v) else copy(perf = perf + (p to perf[p].orEmpty() + (k to v)))
private fun JsonPrimitive?.list() = this?.content.orEmpty().split(',').filter { it.isNotEmpty() }
/** Cambia de perfil: guarda los ajustes del que sale y pone los del que entra. */
fun Settings.swap(to: String): Settings = if (to == pid) this else (Sync.FRESH.associateWith { Settings().aj(it)!! } + perf[to].orEmpty()).entries.fold(copy(pid = to, perf = perf - to + (pid to (Sync.PERF + Sync.OWN + Sync.BALL + Sync.SETS.values).mapNotNull { k -> aj(k)?.let { k to it } }.toMap()))) { s, (k, v) -> s.withAj(k, v) }
val Settings.profile get() = profs.firstOrNull { it.id == pid } ?: profs.first()
