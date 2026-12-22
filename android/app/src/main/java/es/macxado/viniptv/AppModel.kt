package es.macxado.viniptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.PC
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File

enum class Tab(val label: String) { LIVE("Directo"), MOVIES("Películas"), SERIES("Series"), SEARCH("Buscar"), SETTINGS("Ajustes") }

/** Pantallas que se apilan sobre las pestañas. */
sealed interface Page {
    data class Info(val kind: String, val item: VodItem) : Page
    data class Form(val list: Playlist, val isNew: Boolean) : Page
    /** Alta desde el móvil con un QR (solo en la tele). [list] es la que se edita, si la hay. */
    data class Pair(val list: Playlist?) : Page
    /** Conectar este aparato a la cuenta. */
    data object Link : Page
    /** Ocultar, ordenar y renombrar grupos. */
    data class Groups(val kind: String) : Page
}
val CH_VIEWS = listOf("guide" to "Guía por horas", "list" to "Lista", "grid" to "Cuadrícula"); val VOD_VIEWS = listOf("posters" to "Carátulas", "small" to "Carátulas pequeñas", "list" to "Lista")
data class Option(val label: String, val value: String = "", val on: Boolean = false, val danger: Boolean = false, val main: Boolean = false, val act: () -> Unit = {})
/** Hoja inferior con opciones. Una sola pieza para elegir, confirmar y ver detalles. */
data class Sheet(val title: String, val options: List<Option> = emptyList(), val sub: String = "", val body: String = "", val facts: List<Pair<String, String>> = emptyList())

class AppModel(val host: Host, dir: File, http: OkHttpClient, net: Net = HttpNet(http), val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
    val store = Store(dir, scope); val src = Source(store, net); val epg = Epg(store, src, net, scope)
    val pb = Playback(host, store, http, scope)

    val sync = Sync(store, src, http, scope) { did -> if (did.open) reopen() else if (did.epg && src.playlist != null) scope.launch { epg.restart() } }
    val update = Update(host, http, scope)
    /** «¿Quién está viendo?» a la vista. */
    var choosing by mutableStateOf(false)
    var tab by mutableStateOf(Tab.LIVE); val pages = mutableStateListOf<Page>()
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
    var gid by mutableStateOf(Source.ALL)
    val zap get() = src.channels(gid)

    init {
        pb.onWorked = { p, a -> val f = if (a.hls) "m3u8" else "ts"; src.worked(p, a.srv); if (p.xtream) store.playlist(p.id)?.let { if (it.okFmt != f || it.okSrv.ifEmpty { it.server } != a.srv) src.touch(it.copy(okFmt = f, okSrv = a.srv)) } }
        pb.findCopies = { p -> copies(p) }
        pb.onCopy = { p -> p.via?.let { say("Emisión alternativa: " + it.ch.n + if (it.list.id != p.list.id) " (${it.list.name})" else "") } }
        pb.onSave = ::saveProgress
        pb.onEnded = { p -> val n = p.vod?.next; if (n != null && store.settings.autoNext) playEpisode(p.vod.item, p.vod.queue, p.vod.qi + 1, 0) else if (n == null) { full = false; pb.stop() } }
    }

    fun say(t: String) { toast = t }
    fun boot() { if (store.active != null && store.settings.askWho && store.settings.profs.size > 1) choosing = true else start() }
    /** La lista o el perfil cambiaron: se vuelve a abrir desde cero. */
    fun reopen() { pb.stop(); full = false; job?.cancel(); busy = null; src.close(); epg.reset(); if (!choosing) start() }
    fun profile(id: String) { choosing = false; pages.clear(); store.useProfile(id); tab = Tab.LIVE; reopen() }
    fun dropProfile(id: String) { val on = store.settings.pid == id; store.dropProfile(id); if (on) reopen() }
    fun joined(mail: String) { say("Conectado como $mail"); pages.clear(); tab = Tab.LIVE; choosing = store.active != null && store.settings.profs.size > 1; reopen() }
    fun start() {
        val p = store.active ?: return; job?.cancel(); problem = ""; busy = "Abriendo «${p.name}»…"
        job = scope.launch {
            try {
                val old = src.open(p) { t -> scope.launch { if (busy != null) busy = t } }
                busy = null; opened(); if (old) quietRefresh()
            } catch (e: CancellationException) { throw e } catch (e: Exception) { busy = null; problem = e.message ?: "No se pudo abrir la lista"; Log.add("Abrir lista", e) }
        }
    }
    private fun opened() {
        epg.reset(); gid = Source.ALL; val p = src.playlist ?: return
        val c = store.settings.lastCh[ukey(p.id, store.settings.pid)]?.let { src.byKey[it] }
        if (c != null && store.settings.resumeLast && pb.play == null) tune(c)
    }
    /** Se llama cada pocos minutos con la app abierta. A pantalla completa no se descarga nada. */
    fun auto() { news(); val d = src.live ?: return; if (full || updating || busy != null) return
        if (System.currentTimeMillis() - tried > 1_800_000 && src.old(store.settings.refreshHours, d.t)) scope.launch { quietRefresh() } else epg.auto() }
    private var tried = 0L
    /** Busca una versión nueva dos veces al día y la ofrece, sin interrumpir lo que se esté viendo. */
    fun news() { val s = store.settings; if (!s.autoUp || full || pipMode || System.currentTimeMillis() - update.checked < 43_200_000 || System.currentTimeMillis() - asked < 3_600_000) return; asked = System.currentTimeMillis()
        update.check { r -> val t = store.settings; if (sheet == null && !full && pages.isEmpty() && !choosing && !(t.upSeen == r.v && System.currentTimeMillis() - t.upAt < 259_200_000)) offer(r) } }
    private var asked = 0L
    fun offer(r: Release) { sheet = Sheet("Versión ${r.v} disponible", listOf(Option("Descargar e instalar", main = true) { update.install() }, Option("Más tarde") { store.update { it.copy(upSeen = r.v, upAt = System.currentTimeMillis()) } }),
        "Versión instalada: ${BuildConfig.VERSION_NAME}" + if (r.size > 0) " · ${(r.size + 524_288) / 1_048_576} MB" else "", r.notes) }
    private suspend fun quietRefresh() {
        val p = src.playlist ?: return; updating = true; tried = System.currentTimeMillis()
        try { src.refresh(p); epg.reset(); say("Lista actualizada") } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Actualización automática", e) } finally { updating = false }
    }
    fun refresh(p: Playlist) { if (updating) return; updating = true; scope.launch {
        try { val d = src.refresh(p); if (src.playlist?.id == p.id) epg.reset(); say("Lista actualizada: " + many(d.chans.size, "canal", "canales")) } catch (e: CancellationException) { throw e } catch (e: Exception) { say(e.message ?: "No se pudo actualizar") } finally { updating = false }
    } }
    fun use(p: Playlist) { pb.stop(); full = false; store.update { it.copy(active = p.id) }; start() }
    fun remove(p: Playlist) { scope.launch {
        val on = src.playlist?.id == p.id; if (on) { pb.stop(); src.close(); epg.reset() }
        store.removePlaylist(p.id); if (on) { tab = Tab.LIVE; pages.clear(); start() }
    } }
    /** Alta o cambio de una lista. [done] recibe el motivo si falla. */
    fun save(p: Playlist, status: (String) -> Unit, done: (String?, Int) -> Unit) = scope.launch {
        try {
            src.refresh(p) { t -> scope.launch { status(t) } }
            pb.stop(); store.update { it.copy(active = p.id) }; pages.clear(); tab = Tab.LIVE; done(null, 0); start()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Alta de lista", e); done(e.message ?: "No se pudo conectar", (e as? NetError)?.status ?: 0) }
    }

    /* ---- Directo ---- */
    fun tune(c: Channel) {
        val p = src.playlist ?: return; if (pb.play?.mode == Mode.LIVE && pb.play?.channel?.k == c.k && pb.play?.via == null && pb.state != PState.ERROR && pb.state != PState.IDLE) return
        pb.start(Play(Mode.LIVE, p, c.n, c.l, src.liveUrls(p, c), c.ua.ifEmpty { src.ua(p) }, c.ck, c))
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
        pb.cast.dev?.let { d -> sheet = Sheet("Transmitiendo en ${d.name}", listOf(Option(if (PC) "Continuar en este ordenador" else "Continuar en este dispositivo", main = true) { pb.castEnd(true) }, Option("Detener la transmisión", danger = true) { full = false; pb.castEnd(false) })); return }
        seek?.cancel(); val found = nearby.toMutableList(); var mine: Sheet? = null
        fun show(more: Boolean) { val s = Sheet("Transmitir a un dispositivo", found.map { d -> Option(d.name, d.model.takeIf { it != d.name }.orEmpty()) { pb.castTo(d) } } + listOf(Option("Buscar de nuevo") { scope.launch { delay(50); castMenu() } }),
            if (more) "Buscando dispositivos…" else if (found.isEmpty()) "No se han encontrado dispositivos." else "Seleccione dónde reproducir.", if (more || found.isNotEmpty()) "" else "Compruebe que el Chromecast o la TV con Google Cast están encendidos y en la misma red."); if (mine == null || sheet === mine) { mine = s; sheet = s } }
        show(true); seek = scope.launch { val got = HashSet<String>()
            CastFinder.find(6000) { d -> scope.launch { got += d.id; val i = found.indexOfFirst { it.id == d.id }; if (i >= 0) found[i] = d else { found += d; show(true) } } }
            found.retainAll { it.id in got }; nearby = found.toList(); show(false) }
    }
    private var seek: Job? = null; private var nearby = emptyList<CastDevice>()
    fun step(d: Int) {
        val c = pb.play?.channel ?: return; var l = zap; var i = l.indexOfFirst { it.k == c.k }
        // En «Recientes» el orden cambia con cada canal: se recorre la lista completa.
        if (i < 0 || gid == Source.RECENT) { l = src.channels(Source.ALL); i = l.indexOfFirst { it.k == c.k } }
        if (l.isNotEmpty()) tune(l[(i + d + l.size) % l.size])
    }
    fun playArchive(c: Channel, pr: Programme) { val p = src.playlist ?: return
        pb.start(Play(Mode.ARCHIVE, p, c.n, c.l, src.archiveUrls(p, c, pr).map { Attempt(it, ".m3u8" in it) }, c.ua.ifEmpty { src.ua(p) }, c.ck, c, pr)); full = true }
    fun isFav(c: Channel) = c.k in store.user.fav
    fun toggleFav(c: Channel) { val on = isFav(c); store.updateUser { it.copy(fav = if (on) it.fav - c.k else it.fav + c.k) }; say(if (on) "Quitado de favoritos" else "Añadido a favoritos") }

    fun showProgramme(c: Channel, p: Programme) {
        val now = System.currentTimeMillis(); val live = p.start <= now && p.end > now
        sheet = Sheet(p.title, buildList {
            if (live) add(Option("Ver ahora", main = true) { tune(c); full = true })
            if (src.canArchive(c, p)) add(Option(if (live) "Ver desde el principio" else "Ver programa") { playArchive(c, p) })
        }, "${c.n} · ${dayName(p.start)}, ${time(p.start)}–${time(p.end)}", p.desc)
    }
    /** Sinopsis entera de un episodio. */
    fun showEpisode(e: Episode, play: () -> Unit) { val g = store.user.prog[e.id]; val t = e.tech ?: src.tech[e.id]
        sheet = Sheet(e.n, listOf(Option(if (g != null && !g.done && g.t > 0) "Continuar en ${clock(g.t)}" else "Reproducir", main = true, act = play)),
            listOf("Temporada ${e.s}, episodio ${e.e}", if (e.dur > 0) mins(e.dur) else "", t?.badges().orEmpty().joinToString(" ")).filter { it.isNotEmpty() }.joinToString(" · "), e.plot.ifEmpty { "Sin sinopsis." }) }
    fun listUa(id: String, v: String) { store.playlist(id)?.let { src.touch(it.copy(ua = v)) } }
    /** [timeline] es el ajuste anterior a que hubiera tres vistas. */
    fun chView(tv: Boolean) = store.settings.run { vch.ifEmpty { if (tv || timeline) "guide" else "list" } }
    fun chooseChView(tv: Boolean) { val v = chView(tv); sheet = Sheet("Vista de los canales", CH_VIEWS.map { (k, n) -> Option(n, on = k == v) { store.update { it.copy(vch = k) } } }) }
    fun chooseVodView() { val v = store.settings.vvod; sheet = Sheet("Vista", VOD_VIEWS.map { (k, n) -> Option(n, on = k == v) { store.update { it.copy(vvod = k) } } }) }
    fun showChannel(c: Channel, tv: Boolean = false) { sheet = Sheet(c.n, buildList {
        add(Option(if (isFav(c)) "Quitar de favoritos" else "Añadir a favoritos") { toggleFav(c) })
        epg.at(c, System.currentTimeMillis())?.let { p -> add(Option("Detalles del programa", p.title) { showProgramme(c, p) }) }
        if (c.a > 0) add(Option("Programas anteriores", "${c.a} días") { showArchive(c) })
        add(Option("Cambiar la vista", CH_VIEWS.first { it.first == chView(tv) }.second) { chooseChView(tv) })
        src.groups.firstOrNull { it.id == c.g }?.let { g -> add(Option("Ocultar el grupo", g.n) { store.updateUser { it.copy(hidden = it.hidden + g.id) }; if (gid == g.id) gid = Source.ALL; say("Grupo oculto. Puede mostrarlo en Ajustes") }) }
    }) }
    fun showArchive(c: Channel) { scope.launch {
        try {
            val l = epg.full(c).filter { src.canArchive(c, it) }.asReversed().take(300)
            if (l.isEmpty()) say("Este canal no tiene programas anteriores")
            else sheet = Sheet("Programas anteriores", l.map { p -> Option(p.title, "${dayName(p.start)} ${time(p.start)}") { playArchive(c, p) } }, c.n)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { say(e.message ?: "No se pudo cargar") }
    } }

    /* ---- Películas y series ---- */
    fun isFav(kind: String, x: VodItem) = store.user.vfav.any { it.kind == kind && it.it.id == x.id }
    fun toggleFav(kind: String, x: VodItem) { val on = isFav(kind, x)
        store.updateUser { u -> u.copy(vfav = if (on) u.vfav.filterNot { it.kind == kind && it.it.id == x.id } else listOf(Fav(kind, x.copy(eps = emptyList()))) + u.vfav) }; say(if (on) "Quitado de favoritos" else "Añadido a favoritos") }
    fun goingOn(kind: String) = store.user.prog.values.filter { it.kind == kind && !it.done }.sortedByDescending { it.at }.distinctBy { it.it.id }
    fun forget(kind: String, x: VodItem) = store.updateUser { u -> u.copy(prog = u.prog.filterValues { !(it.kind == kind && it.it.id == x.id) }) }

    /** Abre el tráiler en YouTube; si el servidor no lo indica, lo busca. */
    fun trailer(x: VodItem, d: Detail?) {
        val u = if (d?.yt.isNullOrEmpty()) "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(titleOf(x.n) + " tráiler", "UTF-8") else "https://www.youtube.com/watch?v=" + d.yt
        if (!host.open(u)) say("No hay ninguna aplicación para abrir YouTube")
    }
    fun hide(keys: Collection<String>, on: Boolean) = store.updateUser { it.copy(hidden = if (on) it.hidden + keys else it.hidden - keys.toSet()) }
    fun nameGroup(key: String, n: String) = store.updateUser { it.copy(names = if (n.isEmpty()) it.names - key else it.names + (key to n)) }
    /** Lista completa de grupos, para saltar a uno. */
    fun pickGroup(kind: String, l: List<Group>, now: String, go: (String) -> Unit) { sheet = Sheet("Grupos", listOf(Option("Gestionar grupos", main = true) { pages += Page.Groups(kind) }) + l.map { g -> Option(g.n, if (g.c > 0) num(g.c) else "", g.id == now) { go(g.id) } }) }
    fun res(x: VodItem) = titleRes(x.n).ifEmpty { src.tech[x.id]?.res.orEmpty() }
    suspend fun probe(x: VodItem, d: Detail?, e: Episode?) { val p = src.playlist ?: return
        if (e != null) src.probe(e.id, e.u, e.ua.ifEmpty { src.ua(p) }, x.id) else src.probe(x.id, src.movieUrl(p, x, d?.x.orEmpty()), x.ua.ifEmpty { src.ua(p) }) }
    /** Recuento de cada lista, primero el de la abierta. Solo al entrar en Ajustes: en algunos servidores son muchos datos. */
    suspend fun tally() { for (p in store.settings.playlists.sortedByDescending { it.id == src.playlist?.id }) try { src.tally(p) } catch (e: java.io.IOException) { Log.add("Recuento", e) } }
    /** «Continuar» con lo que ya suena en la TV: solo se abren sus controles. */
    private fun onTv(id: String, start: Long) = pb.cast.on && start > 0 && pb.play?.vod?.id == id && (pb.state == PState.PLAYING || pb.state == PState.PAUSED || pb.state == PState.BUFFERING).also { if (it) full = true }
    fun playMovie(x: VodItem, d: Detail?, start: Long) { val p = src.playlist ?: return; if (onTv(x.id, start)) return
        pb.start(Play(Mode.VOD, p, titleOf(x.n), x.l, listOf(Attempt(src.movieUrl(p, x, d?.x.orEmpty()))), x.ua.ifEmpty { src.ua(p) }, x.ck,
            vod = VodPlay(x.id, titleOf(x.n), listOf(d?.y.orEmpty(), d?.genre.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · "), MOVIE, x, d?.dur ?: 0), start = start)); full = true }
    fun playEpisode(x: VodItem, q: List<Episode>, i: Int, start: Long) { val p = src.playlist ?: return; val e = q[i]; if (onTv(e.id, start)) return
        pb.start(Play(Mode.VOD, p, e.n, e.l.ifEmpty { x.l }, listOf(Attempt(e.u, ".m3u8" in e.u)), e.ua.ifEmpty { src.ua(p) }, vod = VodPlay(e.id, e.n, "${titleOf(x.n)} · T${e.s} E${e.e}", SERIES, x, e.dur, q, i), start = start)); full = true }
    fun nextEpisode() { val v = pb.play?.vod ?: return; if (v.next != null) playEpisode(v.item, v.queue, v.qi + 1, 0) }

    private fun saveProgress(p: Play, t: Long, d: Long, ended: Boolean) {
        val v = p.vod ?: return; if (!ended && (t < 15_000 || d <= 0)) return
        val done = ended || t.toDouble() / d > 0.94; val now = System.currentTimeMillis(); val it = v.item.copy(eps = emptyList())
        store.updateUser { u ->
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
        choosing && src.playlist != null -> { choosing = false; true }
        pages.isNotEmpty() -> { pages.removeAt(pages.lastIndex); true }
        tab != Tab.LIVE && src.playlist != null -> { tab = Tab.LIVE; true }
        else -> false
    }
    fun exitFull() { full = false; if (!pb.cast.on && (pb.play?.mode != Mode.LIVE || tv && tab != Tab.LIVE)) pb.stop() }
    fun go(t: Tab) { pages.clear(); if (tv && t != tab) { if (t != Tab.LIVE) pb.stop() else if (pb.play == null) resume() }; tab = t }
    /** En la tele el directo se corta al ir a otra sección, porque allí no se ve; al volver se retoma. */
    private fun resume() { val c = store.settings.lastCh[ukey(src.playlist?.id.orEmpty(), store.settings.pid)]?.let { src.byKey[it] }; if (c != null && store.settings.resumeLast) tune(c) }
}
