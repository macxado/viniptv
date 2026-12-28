package es.macxado.viniptv

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.IOS
import es.macxado.viniptv.sys.PC
import es.macxado.viniptv.ui.LOG_NOTICE
import es.macxado.viniptv.ui.ViewArt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

enum class Tab(val label: String) { HOME("Inicio"), LIVE("Directo"), MOVIES("Películas"), SERIES("Series"), FOOTBALL("Fútbol"), SEARCH("Buscar"), SETTINGS("Ajustes") }

/** Pantallas que se apilan sobre las pestañas. */
/** Apartados de Ajustes, en el orden en que se ven. */
enum class Part(val label: String, val about: String) {
    LISTS("Listas", "Añadir, actualizar, grupos y User-Agent"), HOME("Inicio", "Lo que ves al abrir la app"), LIVE("Directo y guía", "Vistas, días de guía y horario"), VOD("Películas y series", "Vista, episodios y claves de API"), FOOTBALL("Fútbol", "Tus equipos, ligas y avisos de partidos"), DOWNLOADS("Descargas", "Lo guardado en este dispositivo"),
    PROFILES("Perfiles", "Favoritos y progreso de cada persona"), PARENTAL("Control parental", "PIN, grupos y canales bloqueados"), ACCOUNT("Cuenta", "Lo mismo en todos tus dispositivos"),
    PLAYBACK("Reproducción", "Imagen, audio y conexión"), LOOK("Aspecto", "Tema, color, animaciones y reloj"), ABOUT("Acerca de", "Versión, privacidad y errores") }

sealed interface Page {
    /** Un apartado de Ajustes, en el móvil. */
    data class Set(val part: Part) : Page
    data class Info(val kind: String, val item: VodItem) : Page
    data class Form(val list: Playlist, val isNew: Boolean) : Page
    /** Alta desde el móvil con un QR (solo en la tele). [list] es la que se edita, si la hay. */
    data class Pair(val list: Playlist?, /** Solo para su WireGuard. */ val wire: Boolean = false) : Page
    /** El WireGuard de una lista. */
    data class Tunnel(val id: String) : Page
    /** Conectar este aparato a la cuenta. */
    data object Link : Page
    /** Ocultar, ordenar y renombrar grupos. Con [who], los que puede ver ese perfil infantil; con [lock], los bloqueados con PIN. */
    data class Groups(val kind: String, val who: String = "", val lock: Boolean = false, /** Los grupos en los que se buscan los partidos. */ val foot: Boolean = false) : Page
    /** Claves de TMDB, OMDb y OpenSubtitles. */
    data object Keys : Page
    /** Lo que hay en la lista de un actor o director. */
    class Cast(val who: Person) : Page { var hits by mutableStateOf<List<Fav>?>(null); var last = "" }
    /** TV a la carta: canales con programas anteriores, por grupos. [back]: se vuelve de un canal y hay que dejar el foco en él. */
    class Carta : Page { var cat by mutableStateOf(Source.ALL); var last by mutableStateOf(""); var back = false; val grid = androidx.compose.foundation.lazy.grid.LazyGridState() }
    /** Programas anteriores de un canal. [back]: cuántos días atrás. Recuerda dónde estaba al volver del reproductor ([play]). */
    class Past(val ch: Channel) : Page { var back by mutableStateOf(0); var list by mutableStateOf<List<Programme>?>(null); var last by mutableStateOf(0L); var play = false }
    data object Downloads : Page
    /** Clasificación de una competición de fútbol. */
    /** [at]: la que se está viendo; [last], el club que se ha abierto. Aquí, para encontrarlas igual al volver. */
    class Table(val comp: Comp) : Page { var at by mutableStateOf(comp); var last = ""; val lists = HashMap<String, androidx.compose.foundation.lazy.LazyListState>() }
    /** La ficha de un club, abierta desde [comp]. */
    class Club(team: Team, comp: Comp, /** Aún no se sabe en qué liga juega. */ var loose: Boolean = false) : Page { var comp by mutableStateOf(comp); var team by mutableStateOf(team); var tab by mutableStateOf(0); var squad by mutableStateOf<Squad?>(null); var figs by mutableStateOf<Map<String, Double>?>(null); var games by mutableStateOf<Games?>(null); var place by mutableStateOf<kotlin.Pair<String, Standing>?>(null); var err by mutableStateOf(""); var ready by mutableStateOf(false); /** Las fotos de los jugadores que tienen. */ var faces by mutableStateOf<Map<String, Photo>>(emptyMap())
        /** Partido del que se enseña la alineación; vacío, el último que la tenga. */ var match by mutableStateOf(""); val lists = HashMap<Int, androidx.compose.foundation.lazy.LazyListState>() }
    /** La ficha de un jugador, abierta desde la de su club. */
    class Star(who: Player, club: Club, /** Viene del buscador: falta su club. */ var loose: Boolean = false) : Page { var who by mutableStateOf(who); var club by mutableStateOf(club); /** 0, esta temporada; 1, toda su carrera. */ var tab by mutableStateOf(0); var life by mutableStateOf<History?>(null); val lifeList = androidx.compose.foundation.lazy.LazyListState(); var figs by mutableStateOf<Map<String, Double>?>(null); var career by mutableStateOf<Career?>(null); var past by mutableStateOf<List<Stint>>(emptyList()); var bio by mutableStateOf<Bio?>(null); var photo by mutableStateOf(club.faces[who.id]); var ready by mutableStateOf(false); val list = androidx.compose.foundation.lazy.LazyListState() }
    /** Buscar clubes y jugadores. [seen]: lo que se buscó para lo que hay en pantalla. */
    class Find : Page { var q by mutableStateOf(""); var seen by mutableStateOf(""); var teams by mutableStateOf<List<kotlin.Pair<Team, String>>>(emptyList()); var men by mutableStateOf<List<Found>>(emptyList()); var faces by mutableStateOf<Map<String, Photo>>(emptyMap()); var last = ""; val grid = androidx.compose.foundation.lazy.grid.LazyGridState() }
    /** Fútbol: equipos que se siguen y ligas que se enseñan. */
    /** Ordenar los canales favoritos. */
    data object Favs : Page
    /** Ordenar los canales de un grupo. */
    data class Chans(val gid: String) : Page
    /** El buscador, en el móvil con la pantalla de inicio: allí no está en la barra. */
    data object Search : Page
    data object Teams : Page
    data object Comps : Page
}
val CH_VIEWS = listOf("guide" to "Guía por horas", "list" to "Lista", "grid" to "Cuadrícula"); val CA_VIEWS = listOf("" to "Como en directo", "list" to "Lista", "grid" to "Cuadrícula"); val VOD_VIEWS = listOf("posters" to "Carátulas", "small" to "Carátulas pequeñas", "list" to "Lista")
/** [art]: dibujo o logo que va encima del nombre en una cuadrícula; [part]: su apartado; [wide]: allí, botón a todo lo ancho. */
data class Option(val label: String, val value: String = "", val on: Boolean = false, val danger: Boolean = false, val main: Boolean = false, val icon: ImageVector? = null, val art: (@Composable () -> Unit)? = null, val part: String = "", val wide: Boolean = main, val act: () -> Unit = {})
/** Hoja inferior con opciones. Una sola pieza para elegir, confirmar y ver detalles. Nunca es texto suelto: [deeds], pocas acciones, como botones a todo lo ancho; [grid], un menú de acciones con icono (o dibujo), en cuadrícula; si no, una lista para elegir, con cada opción en su pieza. [demo]: muestra de cómo queda la opción de ese número; con ella, en el móvil se puede ir probando y el panel no se cierra al elegir. */
data class Sheet(val title: String, val options: List<Option> = emptyList(), val sub: String = "", val body: String = "", val facts: List<Pair<String, String>> = emptyList(), /** Dirección para abrir en el móvil: solo en la TV. */ val qr: String = "",
    val deeds: Boolean = options.isNotEmpty() && options.none { it.on } && options.all { it.value.isEmpty() || it.main }.let { bare -> body.isNotEmpty() && (options.any { it.main || it.danger } || bare && options.size <= 4) || bare && options.size <= 2 },
    val grid: Boolean = options.any { it.art != null } || !deeds && options.size > 1 && options.none { it.on } && options.all { it.icon != null || it.wide }, val demo: (@Composable (Int) -> Unit)? = null)

/** El PIN que se está pidiendo o, con [fresh], creando. [still]: sigue haciendo falta; puede dejar de hacerla mientras se pide, al llegar los cambios de la cuenta. */
class PinAsk(val key: String, val why: String, val fresh: Boolean, val still: () -> Boolean = { true }, val then: () -> Unit)
/** Subtítulos bajados de internet para lo que se está viendo ([vid]). [shift]: milisegundos que se retrasan. */
class NetSub(val vid: String, val hit: SubHit, val lines: List<SubLine>) { var shift by mutableStateOf(0L); fun at(ms: Long): String { val t = ms - shift; val i = lines.binarySearchBy(t) { it.from }.let { if (it < 0) -it - 2 else it }; return (i downTo maxOf(0, i - 2)).mapNotNull { lines.getOrNull(it)?.takeIf { l -> t < l.to } }.reversed().joinToString("\n") { it.text } } }

class AppModel(val host: Host, dir: File, private val http: OkHttpClient, net: Net = HttpNet(http), val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), val bell: Bell = Bell(dir, net, host.ringer, scope)) {
    val store = Store(dir, scope); val guard = Parental(store, scope); val src = Source(store, net, guard); val extra = Extra(store, src, net); val epg = Epg(store, src, net, scope)
    /** El WireGuard de cada lista que lo tenga. */
    val wires = Wires(store, host.tunnel, http, scope).also { w -> (net as? HttpNet)?.route = w::client }
    val foot = Football(store, src, epg, net, bell)
    /** La app no está a la vista: nada de pedir datos. */
    var away by mutableStateOf(false)
    private val gate = (net as? HttpNet)?.gate ?: Gate(); private var gone = false
    /**
     * Se sale de la app: en el acto se cierra todo lo abierto con los proveedores, sin esperar a nada. Muchas cuentas admiten una sola conexión y la
     * que quede colgada impide verla en otro sitio. Solo sigue lo que se ha pedido que siga: Chromecast y las descargas.
     */
    fun leave(why: String) { if (gone) return; gone = true
        val on = pb.play != null; val cast = pb.cast.on && on; val dlOn = dl.run?.let { r -> dl.all.firstOrNull { it.id == r.id } }; pb.park(); trail.flush(); if (cast) return Log.add("$why. Sigue en el Chromecast")
        val n = gate.shut(); wires.leave(dlOn?.list); scope.launch(Dispatchers.IO) { repeat(2) { http.connectionPool.evictAll(); delay(1500) } }
        Log.add("$why — " + (if (on) "vídeo cerrado" else "sin vídeo") + (if (n > 0) ", $n consulta${if (n > 1) "s" else ""} cortada${if (n > 1) "s" else ""}" else "") + if (dlOn != null) ". Sigue la descarga en marcha" else ". No queda nada abierto con el proveedor"); scope.launch(Dispatchers.IO) { Log.save() } }
    fun comeback() { if (!gone) return; gone = false; gate.open(); Log.add("Se vuelve a la app"); pb.unpark() }
    val trail by lazy { Trail(src, net, wires, http, scope, { host.link }, { host.vpn }, gate, { store.settings.playlists }) { sync.telling } }
    val pb = Playback(host, store, http, scope)
    val dl = Downloads(host, store, src, http, scope, File(dir, "descargas"))

    val sync = Sync(store, src, http, scope, device = host.device, bell = bell, wires = wires) { did -> if (did.open) reopen() else if (did.epg && src.playlist != null) scope.launch { epg.restart() } }.also { s -> wires.linked = { s.on } }
    val update = Update(host, http, scope, { if (PC) "Windows" else if (IOS) "iPhone" else if (tv) "Android TV" else "Android" })
    /** «¿Quién está viendo?» a la vista. */
    var choosing by mutableStateOf(false)
    /** La sección en la que se abre la app y a la que lleva Atrás. */
    val first get() = if (store.settings.home) Tab.HOME else Tab.LIVE
    private var tabNow by mutableStateOf(first)
    /** Al cambiar de sección se cierra lo abierto con el PIN. */
    var tab: Tab get() = tabNow; set(v) { if (v == tabNow) return; if (kid && tabNow == Tab.SETTINGS) guard.lock() else guard.leave(); tabNow = v; if (src.closed(gidNow)) gidNow = Source.ALL }
    /** Secciones de la lista en uso. */
    val tabs: List<Tab> get() { val k = src.live; return Tab.entries.filter { (it != Tab.HOME || store.settings.home) && (it != Tab.MOVIES || k?.movie != false) && (it != Tab.SERIES || k?.series != false) && (it != Tab.FOOTBALL || store.settings.football) } }
    /** Apartado de Ajustes a la vista cuando el menú va al lado. */
    var part by mutableStateOf(Part.LISTS)
    val pages = mutableStateListOf<Page>()
    var full by mutableStateOf(false); var pipMode by mutableStateOf(false)
    /** Dónde está el vídeo en la ventana: de ahí sale la ventana flotante. */
    var videoAt by mutableStateOf<IntRect?>(null)
    /** Animación de entrada: una vez por arranque. */
    var intro by mutableStateOf(true)
    var sheet by mutableStateOf<Sheet?>(null); var toast by mutableStateOf<String?>(null)
    /** Texto de carga a pantalla completa; nulo si no hay nada en marcha. */
    var busy by mutableStateOf<String?>(null); var problem by mutableStateOf(""); private set
    var updating by mutableStateOf(false); private set
    private var job: Job? = null
    private val tvDevice = host.isTv
    /** Interfaz de mando a distancia en lugar de la táctil. */
    val tv get() = when (store.settings.tv) { "on" -> true; "off" -> false; else -> tvDevice }

    /* Grupo sobre el que se cambia de canal; lo comparten la guía y el reproductor. */
    private var gidNow by mutableStateOf(Source.ALL)
    var gid: String get() = gidNow; set(v) { if (v != gidNow) { guard.leave("g/$v"); gidNow = v } }
    val zap get() = src.channels(gid)

    /** El dispositivo y los ajustes que influyen en cómo va, para el registro. */
    fun aboutLog() { val s = store.settings; Log.note("Dispositivo: VINIPTV ${BuildConfig.VERSION_NAME}, ${host.about}, red: ${host.link.ifEmpty { "desconocida" }}${if (host.vpn) ", con una VPN en el dispositivo" else ""}, interfaz ${if (tv) "de TV" else "táctil"}")
        Log.note("Ajustes: ${s.playlists.size} ${if (s.playlists.size == 1) "lista" else "listas"}, actualizar cada ${s.refreshHours} h, búfer ${s.buffer} s, emisión alternativa: ${s.backup}, User-Agent general: ${trail.ua(null)}, tema ${s.theme}, ${if (s.blur) "con" else "sin"} desenfoque, ventana flotante ${if (s.pip) "activada" else "desactivada"}") }
    private fun screen() = when (val p = if (full) null else pages.lastOrNull()) { null -> if (full) "reproductor" else tab.label; is Page.Set -> "Ajustes"; is Page.Info -> "ficha"; is Page.Form -> "editar lista"; is Page.Pair -> "alta con el móvil"; is Page.Tunnel -> "WireGuard"; Page.Link -> "conectar la cuenta"; is Page.Groups -> "grupos"; Page.Keys -> "claves de API"; is Page.Carta -> "TV a la carta"; is Page.Past -> "programas anteriores"; Page.Downloads -> "descargas"; Page.Search -> "Búsqueda"; else -> "otra" }
    init {
        Log.open(File(dir, "registro.json")); (net as? HttpNet)?.gate?.heard = { u, r, n -> trail.heard(u, r, n) }; host.ended.let { if (it.isNotEmpty()) Log.note("La vez anterior: $it") }; aboutLog()
        scope.launch { snapshotFlow { screen() }.collect { Log.note("Pantalla: $it") } }
        pb.trail = { trail }; pb.cast.route = wires::client; pb.cast.proxy = wires::proxy; pb.cast.using = wires::using; dl.route = wires::client; val moved = store.renamed; store.renamed = { a, b -> wires.rename(a, b); moved(a, b) }; tidyWires()
        pb.onWorked = { p, a -> val f = if (a.hls) "m3u8" else "ts"; src.worked(p, a.srv); if (p.xtream) store.playlist(p.id)?.let { if (it.okFmt != f || it.okSrv.ifEmpty { it.server } != a.srv) src.touch(it.copy(okFmt = f, okSrv = a.srv)) } }
        pb.findCopies = { p -> copies(p) }
        pb.onCopy = { p -> p.via?.let { say("Emisión alternativa: " + it.ch.n + if (it.list.id != p.list.id) " (${it.list.name})" else "") } }
        pb.onSave = ::saveProgress
        pb.onEnded = { p -> val n = p.vod?.next; if (nap == 0L) sleep() else if (p.mode == Mode.ARCHIVE && store.settings.autoNext) { if (!nextProgramme()) exitFull() } else if (n != null && store.settings.autoNext) playEpisode(p.vod.item, p.vod.queue, p.vod.qi + 1, 0, p.list) else if (n == null) { full = false; pb.stop() } }
        dl.onDone = { d -> say("Descarga terminada: ${if (d.kind == SERIES) d.n else d.title}") }
        // Se espera un poco antes de seguir descargando: el servidor tarda en dar por libre la conexión.
        scope.launch { snapshotFlow { watchingOnline }.collectLatest { on -> if (!on) delay(3000); dl.hold(on) } }
        scope.launch { delay(5000); dl.start() }
        scope.launch { snapshotFlow { store.settings.let { s -> listOf(s.football, s.kick, s.kickMin, s.teams, s.noComps, s.pid, s.profs) } }.collect { bell.follow(store.settings); if (tab == Tab.FOOTBALL && !store.settings.football) tab = first } }
        scope.launch { snapshotFlow { tab == Tab.HOME && !store.settings.home }.collect { if (it) tab = first } }
    }

    fun say(t: String) { toast = t }

    /* ---- Control parental ---- */
    val kid get() = src.kid
    var ask by mutableStateOf<PinAsk?>(null)
    /** Hace [then] ya o, si [key] está cerrado, cuando se escriba el PIN. */
    fun asPin(key: String = "", why: String = "", still: () -> Boolean = { true }, then: () -> Unit) { if (!guard.on || guard.free(key)) then() else ask = PinAsk(key, why, false, still, then) }
    fun newPin(then: () -> Unit = {}) { ask = PinAsk("", "", true, then = then) }
    /** El bloqueo [key] sigue puesto en la lista [list]. */
    private fun held(key: String, list: String? = src.playlist?.id) = key in store.settings.locks[list].orEmpty()
    /** Al abrir hay que elegir perfil o escribir su PIN. */
    private val mustChoose get() = store.settings.let { s -> store.active != null && s.many && (s.askWho || guard.on && s.pid in s.shut) }
    /** Se está eligiendo perfil porque la app lo ha pedido, no porque se haya querido cambiar. */
    private var told = false
    /** Ajustes está cerrado: en un perfil infantil siempre; en los demás, si se ha elegido. */
    val settingsShut get() = guard.on && (kid || store.settings.pinSet) && !guard.free(AJUSTES)
    fun openSettings() = asPin(AJUSTES, "Ajustes está protegido.", { settingsShut }) {}
    /** Elige un grupo de canales; si está bloqueado, con el PIN. */
    fun pickGid(id: String, then: () -> Unit = {}) { if (!src.locked(id)) { gid = id; then() } else asPin("g/$id", "Este grupo está bloqueado.", { held("g/$id") }) { gid = id; then() } }
    /** Lo mismo con una categoría de películas o series. */
    fun openCat(key: String, then: () -> Unit) { guard.leave("g/$key"); if (src.locked(key)) asPin("g/$key", "Este grupo está bloqueado.", { held("g/$key") }, then) else then() }
    fun openInfo(kind: String, x: VodItem) = passItem(kind, x) { pages += Page.Info(kind, x) }
    private fun passItem(kind: String, x: VodItem, then: () -> Unit) { scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { val g = src.place(kind, x); val k = "$kind/$g"; if (kid && !src.seesItem(kind, x)) return@launch say("Este perfil no puede ver «${titleOf(x.n)}»")
        if (src.locked(k)) asPin("g/$k", "«${titleOf(x.n)}» está en un grupo bloqueado.", { held("g/$k") }, then) else then() } }
    private fun pass(c: Channel, then: () -> Unit) { if (kid && !src.sees(c.g)) return; val k = src.lockOf(c); if (k == null || pb.play?.channel?.k == c.k) then() else asPin(k, "«${c.n}» está bloqueado.", { held(k) }, then) }
    fun lockChannel(c: Channel) { val id = src.playlist?.id ?: return; val on = guard.on && "c/${c.k}" in store.settings.locks[id].orEmpty(); setLock(listOf("c/${c.k}"), !on, if (on) "Canal desbloqueado" else "Canal bloqueado") }
    fun lockGroup(key: String) { val id = src.playlist?.id ?: return; val on = src.locked(key); setLock(listOf("g/$key"), !on, if (on) "Grupo desbloqueado" else "Grupo bloqueado") }
    /** Cambiar algo del control parental: fuera de Ajustes, el PIN vale para esa vez. */
    private fun adult(why: String = "", then: () -> Unit) = asPin(if (tab == Tab.SETTINGS) AJUSTES else "", why, then = then)
    /** Bloquear también pide el PIN; si aún no hay, se crea. */
    private fun setLock(keys: List<String>, on: Boolean, done: String) { val id = src.playlist?.id ?: return; val go = { store.update { it.locking(id, keys, on) }; if (src.closed(gidNow)) gidNow = Source.ALL; say(done) }; if (!guard.on) newPin(go) else adult("", go) }
    fun makeKid(id: String, on: Boolean) { val go = { store.update { it.copy(kids = if (on) it.kids + id else it.kids - id, shut = if (on) it.shut - id else it.shut) }; if (on) pages += Page.Groups(LIVE, id) }
        if (on && !guard.on) newPin(go) else asPin(AJUSTES, "", then = go) }
    fun shutProfile(id: String, on: Boolean) { val go = { store.update { it.copy(shut = if (on) it.shut + id else it.shut - id) } }; if (on && !guard.on) newPin(go) else asPin(AJUSTES, "", then = go) }
    /** Desactiva los perfiles en este dispositivo. Si el abierto es infantil, se pasa al primero que no lo sea. */
    fun useProfiles(on: Boolean) { store.update { it.copy(useProfs = on) }; val s = store.settings; if (!on && kid) s.profs.firstOrNull { it.id !in s.kids }?.let { p -> guard.lock(); store.useProfile(p.id); reopen() } }

    /* ---- Subtítulos de internet ---- */
    fun later(f: suspend () -> Unit) { scope.launch { f() } }
    var netSub by mutableStateOf<NetSub?>(null)
    val subOn get() = netSub.let { it != null && it.vid == pb.play?.vod?.id }
    fun findSubs() { val v = pb.play?.vod ?: return; say("Buscando subtítulos…"); scope.launch {
        val l = try { extra.subs(v.kind, v.item, v.ep?.s ?: 0, v.ep?.e ?: 0) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Subtítulos", e); return@launch say(if ((e as? NetError)?.status in setOf(401, 403)) "OpenSubtitles no acepta la clave" else e.message ?: "No se pudo buscar") }
        if (pb.play?.vod?.id != v.id) return@launch; toast = null; if (l.isEmpty()) return@launch say("No hay subtítulos para este título")
        sheet = Sheet("Subtítulos de internet", l.map { h -> Option(langName(h.lang).ifEmpty { h.lang } + if (h.deaf) " (para sordos)" else "", h.name, netSub?.takeIf { subOn }?.hit?.id == h.id) { getSub(v.id, h) } }, body = "Elige el que más se parezca al nombre del archivo.") } }
    private fun getSub(vid: String, h: SubHit) { say("Descargando subtítulos…"); scope.launch {
        try { val l = extra.sub(h); if (pb.play?.vod?.id == vid) { pb.subsOff(); netSub = NetSub(vid, h, l); toast = null } } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Subtítulos", e); say(e.message ?: "No se pudieron descargar") } } }
    /** El código que ya se estaba confirmando en la web, si no ha caducado. */
    fun linkWait() = store.load("enlace", LinkWait.serializer())?.takeIf { System.currentTimeMillis() - it.at in 0..840_000 }?.code
    fun keepLink(c: LinkCode?) = store.save("enlace", LinkWait.serializer(), LinkWait(c, if (c == null) 0 else System.currentTimeMillis()))
    /** La app vuelve a estar a la vista: se pregunta ya, sin esperar al siguiente turno. */
    val seen = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    fun boot() { if (!sync.on && linkWait() != null) pages += Page.Link; if (mustChoose) { told = true; choosing = true } else start() }
    /** La lista o el perfil cambiaron: se vuelve a abrir desde cero. */
    fun reopen() { calm(); sleepAt(null); pb.stop(); full = false; job?.cancel(); busy = null; src.close(); epg.reset(); if (!choosing) start() }
    /** El perfil en uso ya se abrió esta vez, con su PIN si lo pide. */
    private var entered = false
    /** Pide el PIN para salir de un perfil infantil y para entrar en los que lo tienen. */
    fun profile(id: String) { val s = store.settings; val go = { if (store.settings.profs.any { it.id == id }) { guard.lock(); choosing = false; pages.clear(); store.useProfile(id); tab = first; entered = true; reopen() } }
        fun closed() = store.settings.let { n -> id != n.pid && kid || id in n.shut && !(id == n.pid && entered) }
        if (closed()) { guard.lock(); asPin("", if (id != s.pid && kid) "Para salir de un perfil infantil." else "Este perfil está protegido.", ::closed, go) } else go() }
    fun addProfile(n: String) { val go = { profile(store.addProfile(n).id) }; if (kid) adult("Para añadir un perfil.", go) else go() }
    fun dropProfile(id: String) { val on = store.settings.pid == id; store.dropProfile(id); if (on) reopen() }
    fun joined(mail: String) { say("Conectado como $mail"); pages.clear(); tab = first; choosing = store.active != null && store.settings.many; told = choosing; entered = false; reopen() }
    fun start() {
        val p = store.active ?: return; job?.cancel(); problem = ""; busy = "Abriendo «${p.name}»…"
        job = scope.launch {
            try {
                val old = src.open(p) { t -> scope.launch { if (busy != null) busy = t } }
                busy = null; opened(); if (!timed) { timed = true; Log.note("Lista abierta a los %.1f s de abrir la app".format(java.util.Locale.GERMANY, (System.currentTimeMillis() - born) / 1000.0)) }
                if (old) { val t = src.live?.t; delay(20_000); if (src.live?.t == t && !updating) quietRefresh() }          // primero, que se vea algo
            } catch (e: CancellationException) { throw e } catch (e: Exception) { busy = null; Log.add("Abrir lista " + trail.way(p.id), e); trail.failed(p, (e as? NetError)?.let { Reply(it.status.coerceAtLeast(0), why = if (it.status > 0) "" else it.message.orEmpty()) }, down = (e as? WireDown)?.message.orEmpty()); val why = (e.message ?: "No se pudo conectar") + Trail.hint((e as? NetError)?.status ?: 0).let { if (it.isEmpty()) "" else ".$it" }; val was = src.playlist
                // Con otra lista abierta, se sigue en ella y se dice qué ha pasado: si no, parecería que el botón no hace nada.
                if (was == null || was.id == p.id) problem = why else { pend = null; store.update { it.copy(active = was.id) }; failed(p, why) } }
        }
    }
    private fun failed(p: Playlist, why: String) { val wire = wires.able && wires.on(p.id)
        sheet = Sheet("No se pudo abrir «${p.name}»", buildList { add(Option("Reintentar", main = true) { use(p) }); if (wire) add(Option("Revisar WireGuard") { pages += Page.Tunnel(p.id) }); add(Option("Cerrar")) },
            body = why.trimEnd('.') + "." + if (wire) "\n\nEsta lista va por WireGuard. Si otro dispositivo usa el mismo archivo a la vez, se cortan entre ellos." else "") }
    /** La lista que se está abriendo, mientras sigue a la vista la anterior. */
    val entering get() = if (busy == null) null else store.settings.active.takeIf { it != src.playlist?.id }
    private fun opened() {
        epg.reset(); gid = Source.ALL; val p = src.playlist ?: return
        Log.note("Lista abierta: ${if (p.xtream) "Xtream" else "M3U"}, ${trail.host(p)}" + (if (p.alts.isNotEmpty()) ", ${p.alts.size} de reserva" else "") + ", ${src.live?.chans?.size ?: 0} canales" + (if (p.updated > 0) ", guardada hace ${Trail.ago(System.currentTimeMillis() - p.updated)}" else "") + p.info?.let { i -> ", cuenta con ${i.max} ${if (i.max == 1) "conexión" else "conexiones"}" + if (i.exp > 0) ", caduca el ${date(i.exp * 1000)}" else "" }.orEmpty() + ", " + trail.way(p.id))
        val c = store.settings.lastCh[ukey(p.id, store.settings.pid)]?.let { src.byKey[it] }?.takeIf(src::free)
        if (tab !in tabs) tab = first
        // Fuera de Directo no se empieza a reproducir: se ha cambiado de lista desde otra sección.
        if (c != null && store.settings.resumeLast && pb.play == null && tab == Tab.LIVE && pend == null) tune(c)
        flush()
    }
    /** Algo que se ha pedido desde fuera, con un aviso o desde la pantalla de inicio de la TV: espera a que esté abierta su lista. */
    private var pend: Pair<String, () -> Unit>? = null
    private fun onList(id: String, act: () -> Unit) { val p = store.playlist(id) ?: return say("Esa lista ya no está en la app"); sheet = null
        val go = { pend = id to act; if (src.playlist?.id == id) flush() else if (store.active?.id != id) use(p) else if (busy == null && !choosing) start() }
        if (kid && src.playlist.let { it != null && it.id != id }) adult("Para cambiar de lista.", go) else go() }
    private fun flush() { val w = pend ?: return; if (choosing || src.playlist?.id != w.first) return; pend = null; w.second() }
    /** Vuelve a haber red. Al encender la TV, la app puede abrirse antes de que la haya. */
    fun online() { pb.online(); dl.online(); if (problem.isNotEmpty() && busy == null) start() }
    /** Se llama cada pocos minutos con la app abierta. A pantalla completa no se descarga nada. */
    fun auto() { news(); if (dl.run == null) dl.online(); val d = src.live ?: return; if (full || updating || busy != null) return
        if (System.currentTimeMillis() - tried > 1_800_000 && src.old(store.settings.refreshHours, d.t)) scope.launch { quietRefresh() } else epg.auto() }
    private var tried = 0L; private val born = System.currentTimeMillis(); private var timed = false
    /** Busca una versión nueva al instante al abrir la app ([open]) y dos veces al día si sigue abierta. Sin conexión, se repite a los pocos minutos. GitHub admite 60 consultas por hora. */
    fun news(open: Boolean = false) { val t = System.currentTimeMillis(); val failed = update.state == Update.S.ERROR
        if (!store.settings.autoUp || t - asked < (if (failed) 60_000 else 600_000) || !open && !failed && t - update.checked < 43_200_000) return; asked = t
        update.check { r -> val s = store.settings; if (!(s.upSeen == r.v && System.currentTimeMillis() - s.upAt < 259_200_000)) fresh = r } }
    private var asked = 0L
    /** Versión nueva por ofrecer. Espera a que no haya nada delante ni un vídeo a pantalla completa (lo mira `Root`). */
    var fresh by mutableStateOf<Release?>(null)
    val free get() = sheet == null && ask == null && !full && !pipMode && pages.isEmpty() && !choosing
    fun offer(r: Release) { sheet = Sheet("Versión ${r.v} disponible", listOf(Option(if (IOS) "Descargar" else "Descargar e instalar", main = true) { update.install() }, Option("Más tarde") { store.update { it.copy(upSeen = r.v, upAt = System.currentTimeMillis()) } }),
        "Versión instalada: ${BuildConfig.VERSION_NAME}" + if (r.size > 0) " · ${(r.size + 524_288) / 1_048_576} MB" else "", r.notes) }
    /** «Enviar registro» viene encendido: se dice una vez en cada dispositivo. Hasta entonces no sale nada. */
    fun tellLog() { sheet = Sheet("Envío del registro", listOf(Option("Entendido", main = true) { store.update { it.copy(logSaid = true) }; aboutLog() }, Option("No enviar") { store.update { it.copy(sendLog = false, logSaid = true) }; say("No se enviará el registro") }), body = LOG_NOTICE) }
    private suspend fun quietRefresh() {
        val p = src.playlist ?: return; updating = true; tried = System.currentTimeMillis()
        // Si han llegado los mismos canales, la guía cargada sigue valiendo.
        try { val was = src.live?.since; if (src.refresh(p).since != was) epg.reset(); say("Lista actualizada") } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Actualización automática", e) } finally { updating = false }
    }
    fun refresh(p: Playlist) { if (updating) return; updating = true; scope.launch {
        try { val d = src.refresh(p); if (src.playlist?.id == p.id) epg.reset(); say("Lista actualizada: " + many(d.chans.size, "canal", "canales")) } catch (e: CancellationException) { throw e } catch (e: Exception) { say(e.message ?: "No se pudo actualizar") } finally { updating = false }
    } }
    /** Con una sola lista no hay nada que cambiar: el logo queda como adorno. */
    val lists get() = store.settings.playlists.size > 1
    /** Panel para cambiar de lista, desde el logo o el título de una sección. Se sigue en la misma sección. */
    fun pickList() { val go = { sheet = Sheet("Cambiar de lista", store.settings.playlists.map { p -> val on = p.id == src.playlist?.id; Option(p.name, on = on) { if (!on) use(p) } } + Option("Gestionar listas", icon = Icons.AutoMirrored.Rounded.List) { openPart(Part.LISTS) }) }
        if (kid) adult("Para cambiar de lista.", go) else go() }
    /** Apartado de Ajustes por abrir: en el móvil es una página, y hay que esperar a que Ajustes esté a la vista. */
    var wantPart by mutableStateOf<Part?>(null)
    fun openPart(p: Part) { go(Tab.SETTINGS); part = p; wantPart = p }
    fun use(p: Playlist) { pb.stop(); full = false; store.update { it.copy(active = p.id) }; start() }
    fun remove(p: Playlist) { scope.launch {
        val on = src.playlist?.id == p.id; if (on) { pb.stop(); src.close(); epg.reset() }
        store.removePlaylist(p.id); tidyWires(); if (on) { tab = first; pages.clear(); start() }
    } }
    /** Una descarga a medias de una lista que ya no está sigue necesitando su túnel. */
    private fun tidyWires() = wires.tidy(store.settings.playlists.mapTo(HashSet()) { it.id } + dl.all.filter { !it.done }.map { it.list })
    /** Pone, cambia o quita el WireGuard de una lista. Lo que esté en marcha se corta: seguiría por la conexión de antes. */
    fun setWire(p: Playlist, w: Wire?) { val old = wires.of(p.id); wires.put(p.id, w); if (old?.on == true == (w?.on == true) && old?.text == w?.text) return
        if (pb.play?.let { (it.via?.list ?: it.list).id == p.id } == true) { full = false; pb.stop() }; dl.run?.id?.takeIf { r -> dl.all.any { it.id == r && it.list == p.id } }?.let { dl.pause(listOf(it)); dl.resume(listOf(it)) }
        if (store.active?.id == p.id && problem.isNotEmpty()) start() }
    /** Alta o cambio de una lista. [done] recibe el motivo si falla. */
    fun save(p: Playlist, status: (String) -> Unit, wire: Wire? = wires.of(p.id), /** Que el WireGuard vaya a la cuenta. */ share: Boolean = wires.everywhere(p.id), done: (String?, Int) -> Unit) = scope.launch {
        val was = wires.of(p.id); wires.put(p.id, wire)
        try {
            src.refresh(p) { t -> scope.launch { status(t) } }
            wires.share(p.id, share); pb.stop(); store.update { it.copy(active = p.id) }; pages.clear(); tab = first; done(null, 0); start()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { wires.put(p.id, was); Log.add("Alta de lista", e); done(e.message ?: "No se pudo conectar", (e as? NetError)?.status ?: 0) }
    }

    /* ---- Directo ---- */
    /** Se está viendo algo que viene del proveedor. */
    private val watchingOnline get() = pb.play?.let { it.urls[0].url.startsWith("http", true) } == true && !pb.parked
    /** La conexión del proveedor está ocupada: muchas cuentas admiten una sola. */
    val lineBusy get() = pb.play != null && !pb.parked || dl.run != null
    private var opening: Job? = null
    private fun calm() { if (opening?.isActive == true) { opening?.cancel(); dl.hold(false) }; opening = null; carrying?.cancel(); carrying = null }
    /** Abre el reproductor. Si una descarga ocupa la única conexión, primero se suelta. */
    private fun begin(p: Play) { if (p.mode == Mode.LIVE && nap == 0L) sleepAt(null); val net = p.urls[0].url.startsWith("http", true); val was = opening?.isActive == true; opening?.cancel(); opening = null
        if (net && (dl.hold(true) || was)) { say("Descarga en pausa durante la reproducción"); opening = scope.launch { delay(1200); opening = null; pb.start(p) } } else pb.start(p) }
    /** [big]: además, a pantalla completa. */
    fun tune(c: Channel, big: Boolean = false) = pass(c) { put(c); if (big) full = true }
    /** A toda pantalla y dentro de su grupo: al cambiar de canal salen los de al lado. */
    fun watch(c: Channel) { val g = c.g.takeIf { g -> src.groups.any { it.id == g } } ?: Source.ALL; if (g == Source.ALL || !src.locked(g)) { gid = g; tune(c, true) } else pass(c) { gid = if (src.closed(g)) Source.ALL else g; put(c); full = true } }
    fun groupOf(c: Channel) = src.groups.firstOrNull { it.id == c.g }?.n.orEmpty()
    /** Ordenar los canales de un grupo. En la TV el directo se corta: detrás de la página no se vería. */
    fun sortChans(id: String) = pickGid(id) { if (tv) pb.stop(); full = false; pages += Page.Chans(id) }
    private fun put(c: Channel) {
        val p = src.playlist ?: return; if (pb.play?.mode == Mode.LIVE && pb.play?.channel?.k == c.k && pb.play?.via == null && pb.state != PState.ERROR && pb.state != PState.IDLE) return
        begin(Play(Mode.LIVE, p, c.n, c.l, src.liveUrls(p, c), c.ua.ifEmpty { src.ua(p) }, c.ck, c))
        store.updateUser { u -> u.copy(recent = (listOf(c.k) + (u.recent - c.k)).take(40)) }
        store.update { it.copy(lastCh = it.lastCh + (ukey(p.id, it.pid) to c.k)) }
    }
    private suspend fun copies(p: Play) = p.channel?.let { c -> src.copies(p.list, c).map { x -> p.copy(urls = src.liveUrls(x.list, x.ch), ua = x.ch.ua.ifEmpty { src.ua(x.list) }, cookie = x.ch.ck, via = x) } }.orEmpty()
    fun chooseCopy() { val p = pb.play ?: return; val c = p.channel ?: return
        scope.launch { val l = copies(p.copy(via = null)); if (pb.play?.channel?.k != c.k) return@launch
            if (l.isEmpty()) return@launch say("No hay emisiones alternativas para este canal")
            sheet = Sheet("Emisiones alternativas", listOf(Option(c.n, "Principal", p.via == null) { pb.useCopy(null) }) + l.map { x -> Option(x.via!!.ch.n, if (x.via.list.id != p.list.id) x.via.list.name else "", p.via == x.via) { pb.useCopy(x) } }, body = "Si la emisión falla, se cambia automáticamente.") } }
    /** Dispositivos de la red, que van saliendo según responden; o, si ya se transmite, cómo dejarlo. */
    fun castMenu() {
        pb.cast.dev?.let { d -> sheet = Sheet("Transmitiendo en ${d.name}", listOf(Option(if (PC) "Continuar en este ordenador" else "Continuar en este dispositivo", main = true, icon = Icons.Rounded.Devices) { pb.castEnd(true) }, Option("Detener la transmisión", danger = true, icon = Icons.Rounded.Stop) { full = false; pb.castEnd(false) })); return }
        seek?.cancel(); val found = nearby.toMutableList(); var mine: Sheet? = null
        fun show(more: Boolean) { val s = Sheet("Transmitir a un dispositivo", found.map { d -> Option(d.name, d.model.takeIf { it != d.name }.orEmpty(), icon = Icons.Rounded.Cast) { pb.castTo(d) } } + listOf(Option("Buscar de nuevo", icon = Icons.Rounded.Refresh) { scope.launch { delay(50); castMenu() } }),
            if (more) "Buscando dispositivos…" else if (found.isEmpty()) "No se han encontrado dispositivos." else "Elige dónde reproducir.", if (more || found.isNotEmpty()) "" else "Comprueba que el Chromecast o la TV con Google Cast están encendidos y en la misma red."); if (mine == null || sheet === mine) { mine = s; sheet = s } }
        show(true); seek = scope.launch { val got = HashSet<String>()
            CastFinder.find(6000) { d -> scope.launch { got += d.id; val i = found.indexOfFirst { it.id == d.id }; if (i >= 0) found[i] = d else { found += d; show(true) } } }
            found.retainAll { it.id in got }; nearby = found.toList(); show(false) }
    }
    private var seek: Job? = null; private var nearby = emptyList<CastDevice>()
    fun step(d: Int) {
        val c = pb.play?.channel ?: return; var l = zap; var i = l.indexOfFirst { it.k == c.k }
        // En «Recientes» el orden cambia con cada canal: se recorre la lista completa.
        if (i < 0 || gid == Source.RECENT) { l = src.channels(Source.ALL); i = l.indexOfFirst { it.k == c.k } }
        nextFree(l, i, d)?.let { tune(it) }
    }
    /** El canal siguiente que se puede poner sin PIN: al cambiar de canal no se para en los bloqueados. */
    fun nextFree(l: List<Channel>, i: Int, d: Int): Channel? { if (l.isEmpty()) return null; var k = i; repeat(l.size) { k = (k + d).mod(l.size); if (src.free(l[k])) return l[k] }; return null }
    fun playArchive(c: Channel, pr: Programme, start: Long = 0) = pass(c) { src.playlist?.let { p ->
        begin(Play(Mode.ARCHIVE, p, c.n, c.l, src.archiveUrls(p, c, pr), c.ua.ifEmpty { src.ua(p) }, c.ck, c, pr, start = start)); full = true } }
    /** El programa que sigue al que se está viendo. Al llegar al presente se pasa al directo. */
    fun nextProgramme(): Boolean { val p = pb.play ?: return false; val c = p.channel ?: return false; val pr = p.prog ?: return false; val now = System.currentTimeMillis()
        if (pr.end > now - 60_000) { tune(c, true); return true }
        // Lo pedido lleva unos minutos de más por si el programa se retrasó: el siguiente empieza donde quedó este.
        val over = (pb.position - (pr.end - pr.start)).takeIf { pb.state == PState.ENDED && it in 1..600_000 } ?: 0
        playArchive(c, epg.after(c, pr), over); return true }
    fun isFav(c: Channel) = c.k in store.user.fav
    fun toggleFav(c: Channel) { val on = isFav(c); store.updateUser { it.copy(fav = if (on) it.fav - c.k else it.fav + c.k) }; say(if (on) "Quitado de favoritos" else "Añadido a favoritos") }

    fun showProgramme(c: Channel, p: Programme) {
        val now = System.currentTimeMillis(); val live = p.start <= now && p.end > now
        sheet = Sheet(p.title, buildList {
            if (live) add(Option("Ver ahora", main = true, icon = Icons.Rounded.PlayArrow) { tune(c, true) })
            if (src.canArchive(c, p)) add(Option(if (live) "Ver desde el principio" else "Ver programa", main = !live, icon = if (live) Icons.Rounded.Replay else Icons.Rounded.PlayArrow) { playArchive(c, p) })
            if (p.start > now) src.playlist?.id?.let { l -> val on = bell.has(l, c, p); add(Option(if (on) "Quitar el aviso" else "Avisarme cuando empiece", main = !on, icon = if (on) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive) { bell.set(l, c, p, !on); say(if (on) "Aviso quitado" else if (tv || PC) "Aviso activado. La app tiene que estar abierta" else "Aviso activado") }) }
            if (c.a > 0 && (pages.lastOrNull() as? Page.Past)?.ch?.k != c.k) add(Option("Programas anteriores", daysText(c), icon = Icons.Rounded.History) { showArchive(c) })
        }, "${c.n} · ${dayName(p.start)}, ${time(p.start)}–${time(p.end)}", p.desc, deeds = true)
    }
    /** Sinopsis entera de un episodio. */
    fun showEpisode(e: Episode, x: VodItem, d: Detail?, play: () -> Unit) { val all = d?.seasons?.flatMap { it.eps }.orEmpty(); val sea = d?.seasons?.firstOrNull { e in it.eps }; val seen = seen(e.id); val whole = sea?.eps.orEmpty().all { seen(it.id) }
        val own = dl.of(src.playlist?.id, SERIES, e.id); val g = store.user.prog[e.id]; val t = e.tech ?: src.tech[e.id]
        sheet = Sheet(e.n, listOfNotNull(Option(if (g != null && !g.done && g.t > 0) "Continuar en ${clock(g.t)}" else "Reproducir", main = true, icon = Icons.Rounded.PlayArrow, act = play), if (own != null) Option(if (own.done) "Descargado" else "Descarga", dlText(own), icon = if (own.done) Icons.Rounded.DownloadDone else Icons.Rounded.Downloading) { showDownload(own) } else Option("Descargar", icon = Icons.Rounded.Download) { downloadEpisodes(x, d, listOf(e)) },
            Option(if (seen) "Marcar como no visto" else "Marcar como visto", icon = if (seen) Icons.Rounded.RemoveDone else Icons.Rounded.Check) { mark(x, listOf(e), !seen, all) },
            if (sea == null || sea.eps.size < 2) null else Option(if (whole) "Marcar la temporada como no vista" else "Marcar la temporada como vista", icon = if (whole) Icons.Rounded.RemoveDone else Icons.Rounded.DoneAll) { mark(x, sea.eps, !whole, all) }),
            listOf("Temporada ${e.s}, episodio ${e.e}", if (e.dur > 0) mins(e.dur) else "", t?.badges().orEmpty().joinToString(" ")).filter { it.isNotEmpty() }.joinToString(" · "), e.plot.ifEmpty { "Sin sinopsis." }) }
    fun listUa(id: String, v: String) { store.playlist(id)?.let { src.touch(it.copy(ua = v)) } }
    /** [timeline] es el ajuste anterior a que hubiera tres vistas. */
    fun chView(tv: Boolean) = store.settings.run { vch.ifEmpty { if (tv || timeline) "guide" else "list" } }
    fun chooseChView(tv: Boolean) { val v = chView(tv); sheet = Sheet("Vista de los canales", CH_VIEWS.map { (k, n) -> Option(n, on = k == v, art = { ViewArt(k) }) { store.update { it.copy(vch = k) } } }) }
    /** Vista de TV a la carta. Sin elegir ninguna, la de directo; la guía por horas aquí es una lista. */
    fun caView(tv: Boolean) = store.settings.vca.ifEmpty { if (chView(tv) == "grid") "grid" else "list" }
    /** La miniatura de cada vista de TV a la carta: «Como en directo» se ve como la de directo. */
    fun caArt(k: String) = k.ifEmpty { if (chView(tv) == "grid") "grid" else "list" }
    fun chooseCaView() { val v = store.settings.vca; sheet = Sheet("Vista de TV a la carta", CA_VIEWS.map { (k, n) -> Option(n, on = k == v, art = { ViewArt(caArt(k)) }) { store.update { it.copy(vca = k) } } }) }
    fun vodArt(k: String) = if (k == "list") "rows" else k
    fun chooseVodView() { val v = store.settings.vvod; sheet = Sheet("Vista", VOD_VIEWS.map { (k, n) -> Option(n, on = k == v, art = { ViewArt(vodArt(k)) }) { store.update { it.copy(vvod = k) } } }) }
    fun showChannel(c: Channel, tv: Boolean = false) { sheet = Sheet(c.n, buildList {
        add(Option(if (isFav(c)) "Quitar de favoritos" else "Añadir a favoritos", icon = if (isFav(c)) Icons.Rounded.Star else Icons.Rounded.StarBorder) { toggleFav(c) })
        if (isFav(c) && store.user.fav.size > 1) add(Option("Ordenar favoritos", icon = Icons.Rounded.SwapVert) { if (tv) pb.stop(); full = false; pages += Page.Favs })
        if (!kid && gid != Source.FAV) src.groups.firstOrNull { it.id == c.g && it.c > 1 }?.let { g -> add(Option("Ordenar el grupo", g.n, icon = Icons.Rounded.SwapVert) { sortChans(g.id) }) }
        epg.at(c, System.currentTimeMillis())?.let { p -> add(Option("Detalles del programa", p.title, icon = Icons.Rounded.Info) { showProgramme(c, p) }) }
        if (c.a > 0) add(Option("Programas anteriores", daysText(c), icon = Icons.Rounded.History) { showArchive(c) })
        add(Option("Cambiar la vista", CH_VIEWS.first { it.first == chView(tv) }.second, icon = Icons.Rounded.GridView) { chooseChView(tv) })
        if (!kid) add(Option(if (guard.on && "c/${c.k}" in store.settings.locks[src.playlist?.id].orEmpty()) "Desbloquear el canal" else "Bloquear con PIN", icon = if (guard.on && "c/${c.k}" in store.settings.locks[src.playlist?.id].orEmpty()) Icons.Rounded.LockOpen else Icons.Rounded.Lock) { lockChannel(c) })
        if (lists && !tv && pb.play?.channel?.k == c.k) add(Option("Cambiar de lista", src.playlist?.name.orEmpty(), icon = Icons.Rounded.SwapHoriz) { pickList() })
        if (!kid) src.groups.firstOrNull { it.id == c.g }?.let { g -> add(Option("Ocultar el grupo", g.n, icon = Icons.Rounded.VisibilityOff) { store.updateUser { it.copy(hidden = it.hidden + g.id) }; if (gid == g.id) gid = Source.ALL; say("Grupo oculto. Puedes mostrarlo en Ajustes") }) }
    }) }
    /** Programas anteriores, por días. En la tele el directo se corta: detrás de la página no se vería. */
    fun showArchive(c: Channel) { if (tv) pb.stop(); full = false; pages.removeAll { it is Page.Past }; pages += Page.Past(c) }
    fun openCarta() { if (tv) pb.stop(); full = false; pages.clear(); pages += Page.Carta() }
    fun watchLive(c: Channel) { pages.clear(); go(Tab.LIVE); tune(c) }
    fun daysText(c: Channel) = if (c.a == 1) "Último día" else "Últimos ${c.a} días"
    /* ---- Películas y series ---- */
    fun isFav(kind: String, x: VodItem) = store.user.vfav.any { it.kind == kind && it.it.id == x.id }
    fun toggleFav(kind: String, x: VodItem) { val on = isFav(kind, x)
        store.updateUser { u -> u.copy(vfav = if (on) u.vfav.filterNot { it.kind == kind && it.it.id == x.id } else listOf(Fav(kind, x.copy(eps = emptyList()))) + u.vfav) }; say(if (on) "Quitado de favoritos" else "Añadido a favoritos") }
    fun goingOn(kind: String) = store.user.prog.values.filter { it.kind == kind && !it.done && src.seesItem(kind, it.it) }
    /** Películas y series a medias, de lo último a lo más antiguo; de cada serie, solo el episodio que toca. */
    fun goingOn(): List<Pair<String, Progress>> = store.user.prog.entries.filter { (_, p) -> !p.done && src.seesItem(p.kind, p.it) && (src.live?.let { if (p.kind == MOVIE) it.movie else it.series } != false) }.sortedByDescending { it.value.at }.distinctBy { it.value.kind + it.value.it.id }.map { it.key to it.value }
    /** Lo mismo para la pantalla de inicio: sin lo que está en grupos bloqueados con PIN. */
    fun goingHome() = goingOn().filter { (_, g) -> src.openItem(g.kind, g.it) }
    /** Sigue donde se dejó, sin pasar por la ficha. Si no se puede, abre la ficha. */
    fun carryOn(id: String, g: Progress) = passItem(g.kind, g.it) { if (g.kind == MOVIE) playMovie(g.it, null, g.t) else { carrying?.cancel(); say("Abriendo «${titleOf(g.it.n)}»…"); carrying = scope.launch {
        val q = try { src.detail(SERIES, g.it).seasons.flatMap { it.eps } } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Continuar", e); emptyList() }
        toast = null; val i = q.indexOfFirst { it.id == id }; if (i >= 0) playEpisode(g.it, q, i, g.t) else pages += Page.Info(SERIES, g.it) } } }
    private var carrying: Job? = null
    /** Se ha elegido en la fila «Continuar viendo» de la pantalla de inicio de la TV. */
    fun openGoing(list: String, pid: String, id: String) = onList(list) { val g = store.user.prog[id]; if (pid == store.settings.pid && g != null) { if (full) exitFull(); pages.clear(); carryOn(id, g) } }

    /* Marcar como visto */
    fun seen(id: String) = store.user.prog[id]?.done == true
    fun mark(x: VodItem, on: Boolean) { val it = x.copy(eps = emptyList()); store.updateUser { u -> u.copy(prog = if (on) u.prog + (x.id to Progress(0, u.prog[x.id]?.d ?: 0, System.currentTimeMillis(), true, MOVIE, it)) else u.prog - x.id) }; say(if (on) "Marcada como vista" else "Marcada como no vista") }
    /** Episodios de [x]; [all], todos los de la serie. Si no hay ninguno a medias, el siguiente pasa a «Continuar viendo», igual que al terminar de verlos. */
    fun mark(x: VodItem, l: List<Episode>, on: Boolean, all: List<Episode>) { val it = x.copy(eps = emptyList()); val now = System.currentTimeMillis(); val ids = l.mapTo(HashSet()) { e -> e.id }
        store.updateUser { u -> if (!on) u.copy(prog = u.prog - ids) else { var m = u.prog + l.mapIndexed { i, e -> e.id to Progress(0, u.prog[e.id]?.d ?: e.dur, now - l.size + i, true, SERIES, it, e.s, e.e) }
            val n = all.getOrNull(all.indexOfFirst { e -> e.id == l.last().id } + 1); if (n != null && n.id !in m && m.values.none { p -> !p.done && p.kind == SERIES && p.it.id == x.id }) m = m + (n.id to Progress(0, 0, now + 1, false, SERIES, it, n.s, n.e)); u.copy(prog = m) } }
        say(if (l.size == 1) (if (on) "Marcado como visto" else "Marcado como no visto") else if (on) "Temporada marcada como vista" else "Temporada marcada como no vista") }

    /* ---- Temporizador ---- */
    /** Cuándo se para la reproducción: nulo, nunca; 0, al terminar lo que se está viendo. [napMin]: los minutos elegidos. */
    var nap by mutableStateOf<Long?>(null); private set; private var napMin = 0; private var napJob: Job? = null
    /** Queda un minuto o menos. */
    var napSoon by mutableStateOf(false); private set
    private fun napLeft(): Long? = when (val n = nap) { null -> null; 0L -> pb.play?.let { p -> (p.prog?.takeIf { p.mode == Mode.ARCHIVE }?.let { it.end - it.start } ?: pb.duration).takeIf { it > 0 }?.minus(pb.position) }; else -> n - System.currentTimeMillis() }
    fun sleepAt(at: Long?, min: Int = 0) { napJob?.cancel(); nap = at; napMin = min; napSoon = false; if (at == null) return
        napJob = scope.launch { while (true) { val left = napLeft(); if (at > 0 && left != null && left <= 0) { sleep(); break }; napSoon = pb.play != null && left != null && left <= 60_000; delay(if (left == null) 5_000 else if (left > 61_000) (left - 60_000).coerceAtMost(20_000) else 1_000) } } }
    private fun sleep() { val on = pb.play != null; sleepAt(null); if (!on) return; calm(); full = false; if (pb.cast.on) pb.castEnd(false) else pb.stop(); say("Reproducción parada por el temporizador") }
    fun stayAwake() { sleepAt(null); say("Temporizador desactivado") }
    fun napText() = when (val n = nap) { null -> "Desactivado"; 0L -> "Al terminar"; else -> "Quedan ${mins((n - System.currentTimeMillis()).coerceAtLeast(0) + 59_000)}" }
    fun chooseNap() { val p = pb.play ?: return; val now = System.currentTimeMillis(); val live = if (p.mode == Mode.LIVE) p.channel?.let { epg.at(it, now) } else null
        sheet = Sheet("Temporizador", listOf(Option("Desactivado", on = nap == null) { sleepAt(null) }) + listOf(30, 60, 90).map { n -> Option("$n minutos", "A las ${time(now + n * 60_000L)}", napMin == n) { sleepAt(System.currentTimeMillis() + n * 60_000L, n); say("La reproducción se parará en $n minutos") } } +
            (if (p.mode == Mode.LIVE) listOfNotNull(live?.let { l -> Option("Al terminar el programa", "A las ${time(l.end)}", napMin == -1) { sleepAt(l.end, -1); say("La reproducción se parará a las ${time(l.end)}") } })
            else listOf(Option(if (p.mode == Mode.ARCHIVE) "Al terminar el programa" else if (p.vod?.kind == SERIES) "Al terminar el episodio" else "Al terminar la película", on = nap == 0L) { sleepAt(0L); say("La reproducción se parará al terminar") })),
            if (nap == null) "" else napText()) }

    /** Las descargas que puede ver este perfil. */
    val downloads get() = if (!kid) dl.all else dl.all.filter { d -> d.list == store.active?.id && "${d.kind}/${d.it.g}" in store.settings.allowed(store.settings.pid, d.list) }.sortedByDescending { it.at }.distinctBy { it.it.id }
    fun forget(kind: String, x: VodItem) = store.updateUser { u -> u.copy(prog = u.prog.filterValues { !(it.kind == kind && it.it.id == x.id) }) }

    /** Abre el tráiler en YouTube; si el servidor no lo indica, lo busca. */
    fun trailer(x: VodItem, d: Detail?) {
        val u = if (d?.yt.isNullOrEmpty()) "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(titleOf(x.n) + " tráiler", "UTF-8") else "https://www.youtube.com/watch?v=" + d.yt
        if (!host.open(u)) say("No hay ninguna aplicación para abrir YouTube")
    }
    /** Busca un club o un jugador en Transfermarkt: valor de mercado, fichajes y lesiones. No hay API, así que se abre su web; en la TV, con un QR. */
    fun market(n: String) { val u = "https://www.transfermarkt.es/schnellsuche/ergebnis/schnellsuche?query=" + java.net.URLEncoder.encode(n, "UTF-8")
        if (tv) sheet = Sheet(n, sub = "Escanea el código para verlo en Transfermarkt desde el móvil.", qr = u) else if (!host.open(u)) say("No hay ningún navegador instalado") }
    fun hide(keys: Collection<String>, on: Boolean) = store.updateUser { it.copy(hidden = if (on) it.hidden + keys else it.hidden - keys.toSet()) }
    fun nameGroup(key: String, n: String) = store.updateUser { it.copy(names = if (n.isEmpty()) it.names - key else it.names + (key to n)) }
    /** Lista completa de grupos, para saltar a uno. */
    fun pickGroup(kind: String, l: List<Group>, now: String, go: (String) -> Unit) { sheet = Sheet("Grupos", (if (kid) emptyList() else listOf(Option("Gestionar grupos", main = true, icon = Icons.Rounded.Tune) { pages += Page.Groups(kind) })) + l.map { g -> Option(g.n, if (g.c > 0) num(g.c) else "", g.id == now) { go(g.id) } }) }
    fun res(x: VodItem) = titleRes(x.n).ifEmpty { src.tech[x.id]?.res.orEmpty() }
    suspend fun probe(x: VodItem, d: Detail?, e: Episode?) { val p = src.playlist ?: return
        if (e != null) src.probe(e.id, e.u, e.ua.ifEmpty { src.ua(p) }, x.id) else src.probe(x.id, src.movieUrl(p, x, d?.x.orEmpty()), x.ua.ifEmpty { src.ua(p) }) }
    /** Recuento de cada lista, primero el de la abierta. Solo al entrar en Ajustes: en algunos servidores son muchos datos. */
    suspend fun tally() { for (p in store.settings.playlists.sortedByDescending { it.id == src.playlist?.id }) try { src.tally(p) } catch (e: java.io.IOException) { Log.add("Recuento", e) } }
    /** «Continuar» con lo que ya suena en la TV: solo se abren sus controles. */
    private fun onTv(id: String, start: Long) = pb.cast.on && start > 0 && pb.play?.vod?.id == id && (pb.state == PState.PLAYING || pb.state == PState.PAUSED || pb.state == PState.BUFFERING).also { if (it) full = true }
    fun playMovie(x: VodItem, d: Detail?, start: Long, list: Playlist? = src.playlist) { val p = list ?: return; if (onTv(x.id, start)) return
        begin(Play(Mode.VOD, p, titleOf(x.n), x.l, listOf(Attempt(dl.path(dl.of(p.id, MOVIE, x.id)) ?: src.movieUrl(p, x, d?.x.orEmpty()))), x.ua.ifEmpty { src.ua(p) }, x.ck,
            vod = VodPlay(x.id, titleOf(x.n), listOf(d?.y.orEmpty(), d?.genre.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), MOVIE, x, d?.dur ?: 0), start = start)); full = true }
    fun playEpisode(x: VodItem, q: List<Episode>, i: Int, start: Long, list: Playlist? = src.playlist) { val p = list ?: return; val e = q[i]; if (onTv(e.id, start)) return
        val f = dl.path(dl.of(p.id, SERIES, e.id)); begin(Play(Mode.VOD, p, e.n, e.l.ifEmpty { x.l }, listOf(Attempt(f ?: e.u, f == null && ".m3u8" in e.u)), e.ua.ifEmpty { src.ua(p) }, vod = VodPlay(e.id, e.n, "${titleOf(x.n)} · T${e.s} E${e.e}", SERIES, x, e.dur, q, i), start = start)); full = true }
    fun nextEpisode() { val v = pb.play?.vod ?: return; if (v.next != null) playEpisode(v.item, v.queue, v.qi + 1, 0, pb.play?.list) }

    /* ---- Descargas ---- */
    /** Lo que se puede ver aunque la lista no abra. */
    fun offline(): Pair<String, () -> Unit>? = if (downloads.isEmpty()) store.active?.takeIf { !kid }?.let { p -> "Editar la lista" to { adult { pages += Page.Form(p, false) } } } else "Ver las descargas" to { pages += Page.Downloads }
    private fun download(l: List<Download>) { val n = dl.add(l); say(if (n == 0) "Ya está en Descargas" else if (l.size == 1) "Descarga añadida" else many(n, "episodio añadido", "episodios añadidos")) }
    fun downloadMovie(x: VodItem, d: Detail?) { val p = src.playlist ?: return; val u = src.movieUrl(p, x, d?.x.orEmpty())
        download(listOf(Download(p.id, x.id, MOVIE, x.copy(l = x.l.ifEmpty { d?.l.orEmpty() }), plot = d?.plot.orEmpty(), dur = d?.dur ?: 0, y = d?.y?.ifEmpty { null } ?: x.y, genre = d?.genre.orEmpty(), from = if (p.xtream) "movie/" + u.substringAfterLast('/') else u, ua = x.ua, ck = x.ck))) }
    fun downloadEpisodes(x: VodItem, d: Detail?, l: List<Episode>) { val p = src.playlist ?: return
        download(l.filter { it.u.startsWith("http", true) || dl.of(p.id, SERIES, it.id) != null }.map { e -> Download(p.id, e.id, SERIES, x.copy(l = x.l.ifEmpty { d?.l.orEmpty() }), e.s, e.e, e.n, e.plot, e.dur, d?.y.orEmpty(), d?.genre.orEmpty(), if (p.xtream) "series/" + e.u.substringAfterLast('/') else e.u, e.ua) }) }
    /** Qué bajar de una serie: lo que toca ver, una temporada o todo. */
    fun chooseDownload(x: VodItem, d: Detail, next: Episode?, sea: Season?) { val p = src.playlist ?: return; val all = d.seasons.flatMap { it.eps }; fun left(l: List<Episode>) = l.filter { dl.of(p.id, SERIES, it.id) == null }
        val have = dl.episodes(p.id, x.id)
        sheet = Sheet("Descargar", buildList {
            next?.takeIf { dl.of(p.id, SERIES, it.id) == null }?.let { e -> add(Option("Temporada ${e.s}, episodio ${e.e}", main = true, icon = Icons.Rounded.Download) { downloadEpisodes(x, d, listOf(e)) }) }
            sea?.let { s -> left(s.eps).let { l -> if (l.isNotEmpty()) add(Option("${s.n} completa", many(l.size, "episodio", "episodios"), icon = Icons.Rounded.Download) { downloadEpisodes(x, d, l) }) } }
            if (d.seasons.size > 1) left(all).let { l -> if (l.isNotEmpty()) add(Option("Todas las temporadas", many(l.size, "episodio", "episodios"), icon = Icons.Rounded.VideoLibrary) { downloadEpisodes(x, d, l) }) }
            if (have.isNotEmpty()) { add(Option("Ver las descargas", many(have.size, "episodio", "episodios"), icon = Icons.Rounded.DownloadDone) { pages += Page.Downloads }); add(Option("Eliminar del dispositivo", bytes(have.sumOf { it.size }), danger = true, icon = Icons.Rounded.Delete) { askRemove(have) }) }
        }, titleOf(x.n)) }
    /** Progreso de una descarga en su propia lista, que quizá no sea la abierta. */
    fun progOf(d: Download): Progress? = if (d.list == src.playlist?.id) store.user.prog[d.vid] else if (store.playlist(d.list) != null) store.userOf(d.list, store.settings.pid).prog[d.vid] else if (d.pos > 0) Progress(d.pos, d.dur, 0, kind = d.kind, it = d.it) else null
    fun playDownload(d: Download, again: Boolean = false) { val k = "g/${d.kind}/${d.it.g}"; if (k in store.settings.locks[d.list].orEmpty()) asPin(k, "«${d.title}» está en un grupo bloqueado.", { held(k, d.list) }) { openDownload(d, again) } else openDownload(d, again) }
    private fun openDownload(d: Download, again: Boolean) { if (dl.path(d) == null) return say("El archivo ya no está en el dispositivo"); val p = store.playlist(d.list) ?: Playlist(d.list, "m3u", "Descargas"); val at = progOf(d)?.takeIf { !it.done && !again }?.t ?: 0; val x = d.it
        if (d.kind == MOVIE) playMovie(x, dl.detail(d.list, MOVIE, d.vid), at, p) else { val q = dl.episodes(d.list, d.it.id).filter { it.done }; playEpisode(x, q.map(dl::episode), q.indexOfFirst { it.vid == d.vid }.coerceAtLeast(0), at, p) } }
    fun dlText(d: Download): String { val r = dl.run?.takeIf { it.id == d.id }; val part = if (d.size > 0 && d.got > 0) "${d.got * 100 / d.size} %" else ""; return when {
        d.done -> bytes(d.size)
        r != null -> listOf(if (r.size > 0) "${(r.part * 100).toInt()} %" else "", if (r.size > 0) "${bytes(r.got)} de ${bytes(r.size)}" else if (r.got > 0) bytes(r.got) else "Conectando…", if (r.speed > 0) "${bytes(r.speed)}/s" else "", if (r.left > 60_000) "quedan ${mins(r.left)}" else "").filter { it.isNotEmpty() }.joinToString("  ·  ")
        d.state == DlState.ERROR -> d.err
        d.state == DlState.PAUSED -> listOf("En pausa", part).filter { it.isNotEmpty() }.joinToString("  ·  ")
        else -> dl.waiting.takeIf { w -> w.isNotEmpty() && dl.all.first { it.state == DlState.QUEUED }.id == d.id } ?: "En cola" } }
    fun dlName(d: Download) = if (d.kind == SERIES) "${d.title} · T${d.s} E${d.e}" else d.title
    fun showDownload(d: Download) { val g = progOf(d)?.takeIf { !it.done && it.t > 0 }; val page = pages.lastOrNull(); sheet = Sheet(if (d.kind == SERIES) d.n.ifEmpty { d.title } else d.title, buildList {
        if (d.done) { add(Option(if (g != null) "Continuar en ${clock(g.t)}" else "Reproducir", main = true, icon = Icons.Rounded.PlayArrow) { playDownload(d) }); if (g != null) add(Option("Reproducir desde el principio", icon = Icons.Rounded.Replay) { playDownload(d, true) }) }
        else if (d.state == DlState.QUEUED) add(Option("Pausar la descarga", icon = Icons.Rounded.Pause) { dl.pause(listOf(d.id)) }) else add(Option(if (d.state == DlState.ERROR) "Reintentar" else "Reanudar la descarga", main = true, icon = if (d.state == DlState.ERROR) Icons.Rounded.Refresh else Icons.Rounded.Download) { dl.resume(listOf(d.id)) })
        if (d.list == src.playlist?.id && !(page is Page.Info && page.item.id == d.it.id)) add(Option("Ver la ficha", icon = Icons.Rounded.Info) { openInfo(d.kind, d.it) })
        if (page != Page.Downloads) add(Option("Ver todas las descargas", icon = Icons.AutoMirrored.Rounded.List) { pages += Page.Downloads })
        add(Option(if (d.done) "Eliminar del dispositivo" else "Cancelar y eliminar", danger = true, icon = Icons.Rounded.Delete) { removeDownloads(listOf(d)) })
    }, listOf(if (d.kind == SERIES) dlName(d) else d.y, dlText(d)).filter { it.isNotEmpty() }.joinToString("  ·  "), d.plot, deeds = true) }
    fun askRemove(l: List<Download>) { val size = l.sumOf { if (it.done) it.size else it.got }
        sheet = Sheet("¿Eliminar ${many(l.size, "descarga", "descargas")}?", listOf(Option("Eliminar", danger = true) { removeDownloads(l) }, Option("Cancelar")), body = "Se liberarán ${bytes(size)}. Los títulos seguirán disponibles con conexión.") }
    fun removeDownloads(l: List<Download>) { val paths = l.mapNotNull(dl::path); val size = l.sumOf { if (it.done) it.size else it.got }
        if (pb.play?.urls?.firstOrNull()?.url in paths) { full = false; pb.stop() }
        dl.remove(l.map { it.id }); say(if (size > 0) "Eliminado. ${bytes(size)} liberados" else "Descarga eliminada") }

    private fun saveProgress(p: Play, t: Long, d: Long, ended: Boolean) {
        val v = p.vod ?: return; if (!ended && (t < 15_000 || d <= 0)) return
        val done = ended || t.toDouble() / d > 0.94; val now = System.currentTimeMillis(); val it = v.item.copy(eps = emptyList())
        if (store.playlist(p.list.id) == null) { dl.of(p.list.id, v.kind, v.id)?.let { dl.mark(it, if (done) 0 else t) }; return }
        store.updateUserOf(p.list.id) { u ->
            var m = u.prog + (v.id to Progress(if (done) 0 else t, d, now, done, v.kind, it, v.ep?.s ?: 0, v.ep?.e ?: 0))
            val n = v.next; if (done && n != null && n.id !in m) m = m + (n.id to Progress(0, 0, now + 1, false, v.kind, it, n.s, n.e))
            u.copy(prog = m)
        }
    }

    /** Atrás dentro de la app. Devuelve false si ya no queda nada que cerrar. */
    /** Algo a medias que Atrás cancela antes que nada: un grupo que se está moviendo. */
    var drop: (() -> Unit)? = null
    fun back(): Boolean = when {
        drop != null -> { drop?.invoke(); true }
        full -> { exitFull(); true }
        choosing && src.playlist != null -> { choosing = false; flush(); true }
        pages.isNotEmpty() -> { pages.removeAt(pages.lastIndex); if (tv && pages.isEmpty() && tab == Tab.LIVE && pb.play == null) resume(); true }
        tab != first && src.playlist != null -> { if (tv && first == Tab.HOME) go(first) else tab = first; true }
        else -> false
    }
    /** Partido que hay que abrir en cuanto se carguen los de su día: se ha tocado su aviso. */
    var wantMatch by mutableStateOf<String?>(null)
    fun openMatch(id: String, at: Long) { if (!store.settings.football) return; sheet = null; if (full) exitFull(); if (choosing) tab = Tab.FOOTBALL else go(Tab.FOOTBALL)
        foot.comp = ""; (-1..Football.DAYS).firstOrNull { at in foot.lo(it) until foot.lo(it + 1) }?.let { foot.day = it; wantMatch = id } }
    /** Se ha tocado el aviso de un partido o de un programa. */
    fun openKick(k: Kick) { if (!k.show) return openMatch(k.id, k.at)
        onList(k.list) { val c = src.byKey[k.k]; if (c == null) say("Ese canal ya no está en la lista") else { calm(); pages.clear(); wantPart = null; tab = Tab.LIVE; watch(c) } } }
    /** Empieza un partido o un programa y la app está a la vista. Si hay algo abierto, solo se dice. */
    fun kickoff(l0: List<Kick>) { val l = l0.filter { !it.show || pb.play?.let { p -> p.mode == Mode.LIVE && p.channel?.k == it.k } != true }.ifEmpty { return say("Empieza «${l0[0].names}»") }; val no = Option("Ahora no"); if (sheet != null || choosing || ask != null || drop != null) return say("${l[0].names}: ${Bell.text(l[0]).replaceFirstChar { it.lowercase() }}")
        sheet = if (l.size == 1) l[0].let { k -> Sheet(k.names, listOf(Option(if (k.show) "Ver ahora" else "Ver el partido", main = true) { openKick(k) }, no), Bell.text(k)) } else Sheet(if (l.none { it.show }) "Tus partidos" else "Tus avisos", l.map { k -> Option(k.names, Bell.text(k)) { openKick(k) } } + no) }
    fun exitFull() { calm(); full = false; if (!pb.cast.on && (pb.play?.mode != Mode.LIVE || tv && tab != Tab.LIVE)) pb.stop() }
    fun go(t: Tab) { calm(); pages.clear(); wantPart = null; if (tv && t != tab) { if (t != Tab.LIVE) pb.stop() else if (pb.play == null) resume() }; tab = t }
    /** En la tele el directo se corta al ir a otra sección, porque allí no se ve; al volver se retoma. */
    private fun resume() { val c = store.settings.lastCh[ukey(src.playlist?.id.orEmpty(), store.settings.pid)]?.let { src.byKey[it] }?.takeIf(src::free); if (c != null && store.settings.resumeLast) tune(c) }

    // Al final: lo que miran tiene que existir ya.
    init {
        // Lo que se protegía ha dejado de estarlo (casi siempre, porque otro dispositivo ha quitado el PIN): se deja pasar.
        scope.launch { snapshotFlow { ask?.takeIf { !it.fresh && (!guard.on || !it.still()) } }.collect { a -> if (a != null && ask === a) { ask = null; a.then() } } }
        scope.launch { snapshotFlow { choosing && told && ask == null && !mustChoose }.collect { on -> if (on) { told = false; choosing = false; entered = true; if (src.playlist == null) start() else flush() } } }
    }
}
