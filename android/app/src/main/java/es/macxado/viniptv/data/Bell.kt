package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.sys.Ringer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/* Avisos de cuándo empieza un partido. Funciona con la app cerrada: no necesita la lista ni los ajustes, solo su propio archivo.
   El sistema despierta a la app a la hora justa ([Ringer]) y, dos veces al día, para mirar si ha cambiado algún horario.
   En iPhone los avisos se dejan puestos de antemano y los da el sistema; en Windows y en la TV, con la app abierta. */

/** Un partido del que avisar. [h] y [v]: números de los dos equipos. [since]: desde cuándo se sabe; no se avisa de lo que ya había pasado. [ch]: canal, si se ha encontrado. */
@Serializable data class Kick(val id: String, val at: Long, val home: String, val away: String, val comp: String = "", val slug: String = "", val h: String = "", val v: String = "", val since: Long = 0, val ch: String = "",
    /** Si es un programa: su canal ([k]), de qué lista ([list]) y qué perfil lo ha pedido ([pid]). Entonces [home] es el título. */
    val list: String = "", val k: String = "", val pid: String = "") {
    val show get() = k.isNotEmpty()
    val names get() = if (show) home else "$home – $away" }
/** [teams]: equipos de los que se avisa siempre; [mute], sus partidos de los que no. [hand]: partidos sueltos. [told]: lo ya avisado.
    [hand] y [mute] son del perfil [pid]; los de los demás, en [rest]. */
@Serializable data class BellData(val live: Boolean = true, val teams: Set<String> = emptySet(), val lead: Int = 0, val hide: Set<String> = emptySet(), val auto: List<Kick> = emptyList(), val hand: List<Kick> = emptyList(), val mute: List<String> = emptyList(), val told: List<String> = emptyList(), val seen: Long = 0, val pid: String = "", val rest: Map<String, Hand> = emptyMap(),
    /** Programas sueltos de la guía, de todos los perfiles: solo se avisa de los del abierto. No necesitan que Fútbol esté activado ni se sincronizan. */
    val shows: List<Kick> = emptyList())
/** Lo que ha elegido un perfil partido a partido: se sincroniza con la cuenta ([Sync]). */
@Serializable data class Hand(val hand: List<Kick> = emptyList(), val mute: List<String> = emptyList())

private const val MIN = 60_000L; private const val DAY = 86_400_000L
/** Lo tarde que puede llegar un aviso y seguir sirviendo. */
private const val LATE = 20 * MIN

class Bell(dir: File, private val net: Net, val ringer: Ringer?, private val scope: CoroutineScope) {
    private val file = File(dir, "avisos-futbol.json"); private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    var d by mutableStateOf(if (file.exists()) runCatching { json.decodeFromString(BellData.serializer(), file.readText()) }.getOrElse { Log.add("Avisos de fútbol", it); BellData() } else BellData()); private set
    /** Ha cambiado algo que se sincroniza. */
    var dirty: () -> Unit = {}
    private fun put(n: BellData) { if (n == d) return; val own = n.hand != d.hand || n.mute != d.mute || n.rest != d.rest; d = n
        runCatching { file.parentFile?.mkdirs(); val t = File(file.path + ".tmp"); t.writeText(json.encodeToString(BellData.serializer(), n)); if (!t.renameTo(file)) { file.delete(); t.renameTo(file) } }.onFailure { Log.add("Avisos de fútbol", it) }; if (own) dirty() }

    /** Pasa a los avisos de otro perfil. */
    fun turn(pid: String) { if (pid == d.pid) return; val to = d.rest[pid]; put(if (d.pid.isEmpty()) d.copy(pid = pid) else d.copy(pid = pid, hand = to?.hand.orEmpty(), mute = to?.mute.orEmpty(), rest = d.rest - pid + (d.pid to Hand(d.hand, d.mute)))) }
    fun of(pid: String): Hand = if (pid == d.pid) Hand(d.hand, d.mute) else d.rest[pid] ?: Hand()
    /** Lo recibido de la cuenta. */
    fun take(l: Map<String, Hand>) { var n = d; l.forEach { (p, h) -> val m = h.mute.takeLast(100); n = if (p == n.pid) n.copy(hand = h.hand, mute = m) else n.copy(rest = n.rest + (p to Hand(h.hand, m))) }; put(n); arm() }

    private fun covers(slug: String, h: String, v: String) = (h in d.teams || v in d.teams) && slug !in d.hide
    /** Hay algo de lo que avisar: hace falta el permiso. */
    val wants get() = games || d.shows.isNotEmpty()
    /** Hay partidos de los que avisar. */
    private val games get() = d.live && (d.teams.isNotEmpty() || d.hand.isNotEmpty())
    fun has(x: Match) = d.live && (d.hand.any { it.id == x.id } || covers(x.comp.slug, x.home.id, x.away.id) && x.id !in d.mute)
    /** Lo que viene, en orden. */
    fun coming(now: Long = System.currentTimeMillis()): List<Kick> = matches(now) + shows(now)
    /** Los partidos. */
    fun matches(now: Long = System.currentTimeMillis()): List<Kick> = if (!d.live) emptyList() else (d.hand + d.auto.filter { covers(it.slug, it.h, it.v) && it.id !in d.mute }).distinctBy { it.id }.filter { it.at > now - LATE && it.at >= it.since }.sortedBy { it.at }
    /** Los programas que ha elegido este perfil. */
    fun shows(now: Long = System.currentTimeMillis()): List<Kick> = d.shows.filter { it.pid == d.pid && it.at > now - LATE }.sortedBy { it.at }
    private fun idOf(list: String, c: Channel, p: Programme) = "tv/$list/${c.k}/${p.start}"
    fun has(list: String, c: Channel, p: Programme) = idOf(list, c, p).let { i -> d.shows.any { it.id == i && it.pid == d.pid } }
    fun set(list: String, c: Channel, p: Programme, yes: Boolean) { val i = idOf(list, c, p); put(d.copy(shows = d.shows.filterNot { it.id == i && it.pid == d.pid } + if (yes) listOf(Kick(i, p.start, p.title, "", since = System.currentTimeMillis(), ch = c.n, list = list, k = c.k, pid = d.pid)) else emptyList())); arm() }
    private fun tag(k: Kick) = "${k.id}@${k.at}"
    /** Si los minutos de antelación ya habían pasado al saberlo, se avisa al empezar. */
    private fun whenOf(k: Kick) = if (k.show) k.at else (k.at - d.lead * MIN).let { if (it < k.since) k.at else it }
    fun due(now: Long = System.currentTimeMillis()) = coming(now).filter { tag(it) !in d.told && whenOf(it) <= now + 5_000 }
    fun next(now: Long = System.currentTimeMillis()): Long? = if (due(now).isNotEmpty()) now + 1_000 else coming(now).filter { tag(it) !in d.told }.minOfOrNull(::whenOf)
    /** Los que quedan por dar, con su hora: iOS los da él solo. */
    fun later(now: Long = System.currentTimeMillis()) = coming(now).filter { tag(it) !in d.told && whenOf(it) > now }.map { whenOf(it) to it }.sortedBy { it.first }
    fun arm() { ringer?.wake(next(), wants, later()) }

    /** Los ajustes del perfil abierto. */
    fun follow(s: Settings) { turn(s.pid); val was = d; put(d.copy(rest = d.rest.filterKeys { k -> s.profs.any { it.id == k } }, shows = d.shows.filter { k -> s.profs.any { it.id == k.pid } && s.playlists.any { it.id == k.list } && k.at > System.currentTimeMillis() - LATE }, live = s.football, teams = if (s.kick) s.teams.split(',').filterTo(LinkedHashSet()) { it.isNotEmpty() } else emptySet(), lead = s.kickMin, hide = s.noComps.split(',').filterTo(LinkedHashSet()) { it.isNotEmpty() }))
        arm(); if (d.live && !was.teams.containsAll(d.teams)) scope.launch { refresh() } }
    fun set(x: Match, yes: Boolean, ch: String = "") { val now = System.currentTimeMillis(); val auto = covers(x.comp.slug, x.home.id, x.away.id)
        put(d.copy(hand = d.hand.filter { it.id != x.id } + if (yes && !auto) listOf(kick(x, now).copy(ch = ch)) else emptyList(), mute = if (yes || !auto) d.mute - x.id else (d.mute + x.id).distinct().takeLast(100))); arm() }
    fun drop(k: Kick) { if (k.show) put(d.copy(shows = d.shows.filter { it.id != k.id || it.pid != k.pid })) else put(d.copy(hand = d.hand.filter { it.id != k.id }, mute = if (covers(k.slug, k.h, k.v)) (d.mute + k.id).distinct().takeLast(100) else d.mute)); arm() }
    private fun kick(x: Match, now: Long) = Kick(x.id, x.at, x.home.s, x.away.s, x.comp.n, x.comp.slug, x.home.id, x.away.id, now)

    /** Lo que se acaba de saber de unos partidos: otra hora, aplazados y, con [on], en qué canal se ven. */
    fun learn(l: List<Match>, on: Map<String, List<Shown>> = emptyMap()) { if (d.hand.isEmpty() && d.auto.isEmpty()) return; val by = l.associateBy { it.id }
        fun fix(k: Kick): Kick? { val x = by[k.id] ?: return k; if (x.off) return null; val c = on[k.id]?.firstOrNull()?.ch?.n; return k.copy(at = if (x.timed) x.at else k.at, ch = c ?: k.ch) }
        val was = d; put(d.copy(hand = d.hand.mapNotNull(::fix), auto = d.auto.mapNotNull(::fix))); if (d != was) arm() }

    private val one = Mutex(); private val gate = Semaphore(4)
    /** Pregunta por los próximos partidos de cada equipo. Falso si algo ha fallado: se conserva lo que se sabía. */
    suspend fun refresh(): Boolean = one.withLock { look() }
    private suspend fun look(): Boolean { if (!games && d.shows.isNotEmpty()) return true; val ids = (d.teams + d.hand.map { it.h }).filter { it.isNotEmpty() }.distinct().take(40); var ok = true
            val all = coroutineScope { ids.map { id -> async { gate.withPermit { try { val t = net.ask(Espn.plan(id)); withContext(Dispatchers.Default) { Espn.matches(t) } } catch (e: CancellationException) { throw e } catch (e: Exception) { if (ok) Log.add("Avisos de fútbol", e); ok = false; emptyList() } } } }.awaitAll() }.flatten().distinctBy { it.id }
            val now = System.currentTimeMillis(); val by = all.associateBy { it.id }; val old = d.auto.associateBy { it.id }
            val new = all.filter { it.state != When.DONE && !it.off && it.timed && it.at in now - LATE..now + 30 * DAY && (it.home.id in d.teams || it.away.id in d.teams) }.map { x -> kick(x, now).let { k -> old[k.id]?.let { o -> k.copy(since = o.since, ch = o.ch) } ?: k } }
            val hand = d.hand.filter { it.at > now - 6 * 60 * MIN }.mapNotNull { k -> val x = by[k.id]; if (x == null) k else if (x.off) null else if (x.timed) k.copy(at = x.at) else k }
            put(d.copy(auto = (new + if (ok) emptyList() else d.auto.filter { it.id !in by && it.at > now - LATE }).sortedBy { it.at }, hand = hand, seen = if (ok) now else d.seen)); arm(); return ok }
    /** Al abrir la app, si hace rato que no se mira. */
    fun fresh() { if (games && System.currentTimeMillis() - d.seen > 6 * 60 * MIN) scope.launch { refresh() } }

    /** Los que tocan ahora. Se dan por avisados. */
    fun ring(now: Long = System.currentTimeMillis()): List<Kick> { val l = due(now); if (l.isNotEmpty()) put(d.copy(told = (d.told + l.map(::tag)).takeLast(80), hand = d.hand.filter { it.at > now - 6 * 60 * MIN }, shows = d.shows.filter { it.at > now - LATE && it !in l })); arm(); return l }
    companion object {
        fun text(k: Kick, now: Long = System.currentTimeMillis()) = (if (k.at - now > 90_000) "Empieza a las ${time(k.at)}" else if (now - k.at > 3 * MIN) "Ha empezado a las ${time(k.at)}" else "Empieza ahora") + if (k.ch.isEmpty()) "" else " en ${k.ch}"
        /** Con cuánta antelación. */
        val LEADS = listOf(0 to "Al empezar", 5 to "5 minutos antes", 15 to "15 minutos antes", 30 to "30 minutos antes", 60 to "1 hora antes")
    }
}
