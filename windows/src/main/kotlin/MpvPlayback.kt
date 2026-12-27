package es.macxado.viniptv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.data.Attempt
import es.macxado.viniptv.data.Cast
import es.macxado.viniptv.data.CastDevice
import es.macxado.viniptv.data.CastEvents
import es.macxado.viniptv.data.Log
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.data.Fall
import es.macxado.viniptv.data.Reply
import es.macxado.viniptv.data.Stops
import es.macxado.viniptv.data.Trail
import es.macxado.viniptv.data.Store
import es.macxado.viniptv.data.WireDown
import es.macxado.viniptv.data.langName
import es.macxado.viniptv.sys.GPU
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.Mpv
import es.macxado.viniptv.sys.MpvEvents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.jetbrains.skia.Image

/** Tamaño del vídeo tal como se ve, ya con la forma de sus píxeles aplicada. */
data class VideoSize(val width: Int, val height: Int) { val pixelWidthHeightRatio get() = 1f; companion object { val UNKNOWN = VideoSize(0, 0) } }
data class Track(val label: String, val info: String, val on: Boolean, val type: Int, val id: String)

/**
 * El reproductor de Windows y iPhone: mpv con la lógica de VINIPTV. Formatos alternativos, reintentos, copias del canal y avance guardado siguen las mismas
 * reglas que Playback.kt de Android y app/js/player.js: si cambia una, revisa las otras.
 */
class Playback(private val host: Host, private val store: Store, http: OkHttpClient, private val scope: CoroutineScope) {
    var play by mutableStateOf<Play?>(null); private set
    private var stops = Stops(); private var stateNow by mutableStateOf(PState.IDLE)
    var state: PState get() = stateNow; private set(v) { val was = stateNow; if (v != was) { stateNow = v; stops.moved(was, v) } }
    var error by mutableStateOf(""); private set
    /** Detalle para el registro de errores. */
    var trail: () -> Trail? = { null }
    private var since = 0L; private var looked: Play? = null
    /** Lo que ha contestado el servidor al fallar, para «Información de la emisión». */
    private var code = 0
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var size by mutableStateOf(VideoSize.UNKNOWN); private set
    /** Cambia con cada pista que aparece o se elige. */
    var tracks by mutableStateOf(emptyList<Track>()); private set
    var fps by mutableFloatStateOf(0f); private set
    var shown by mutableStateOf(false); private set
    var subsOn by mutableStateOf(false); private set
    var aspect by mutableStateOf<String?>(null)
    var lagging by mutableStateOf(false); private set
    var tries by mutableIntStateOf(0); private set
    val maxTries get() = when { play?.mode == Mode.LIVE -> (play?.urls?.size ?: 1).let { if (spare.isNullOrEmpty()) maxOf(5, it + 1) else maxOf(2, it) }; (play?.urls?.size ?: 1) > 1 -> 3; else -> 2 }

    /** Último fotograma. Lo dibuja VideoBox y vale a la vez para la ventana y para la flotante. */
    var frame by mutableStateOf<Image?>(null); private set
    private var own by mutableFloatStateOf(host.prefs.volume); private var ownMute by mutableStateOf(host.prefs.mute)
    /** Al transmitir, el del otro dispositivo. */
    val volume get() = if (cast.on) cast.volume else own; val mute get() = if (cast.on) cast.mute else ownMute

    var onWorked: (Playlist, Attempt) -> Unit = { _, _ -> }
    var findCopies: suspend (Play) -> List<Play> = { emptyList() }
    var onCopy: (Play) -> Unit = {}
    private var orig: Play? = null; private var spare: List<Play>? = null; private val cuts = ArrayDeque<Long>(); private var revived = 0
    var onSave: (Play, Long, Long, Boolean) -> Unit = { _, _, _, _ -> }
    var onEnded: (Play) -> Unit = {}

    /** Chromecast: si hay dispositivo elegido, lo que se abre va allí y no a mpv. */
    val cast = Cast(http, scope, host.cache) { store.settings.audioLang }.also { it.events = object : CastEvents {
        override fun ready() { watch?.cancel(); if (!started) first() }
        override fun state(s: PState) { if (!started || state == PState.ENDED) return; if (state == PState.PAUSED && s == PState.PLAYING && play?.mode == Mode.LIVE) return toLive(); if (s == PState.BUFFERING) { if (state != PState.PAUSED) { if (state != s) guard(30_000); state = s } } else { watch?.cancel(); if (s == PState.PAUSED && play?.mode == Mode.LIVE) lagging = true; state = s } }
        override fun length(ms: Long) { duration = ms }
        override fun ended() { watch?.cancel(); val p = play ?: return; if (p.mode == Mode.LIVE) fail("La emisión se ha interrumpido", null) else { position = duration; savePoint(true); state = PState.ENDED; onEnded(p) } }
        override fun failed(why: String) = fail(why, null)
        override fun gone(why: String?) { val p = play ?: return; if (p.vod != null && started) onSave(p, position, duration, false); quiet(); if (play?.mode != Mode.LIVE) resumeAt = position; started = false; shown = false; error = why.orEmpty(); state = if (why == null) PState.IDLE else PState.ERROR; if (why == null) stop() }
    } }
    fun castTo(d: CastDevice) { Log.note("Se pasa a un Chromecast"); savePoint(); if (started && play?.mode != Mode.LIVE) resumeAt = position; quiet(); turn++; mpv?.command("stop"); cast.join(d); if (play != null) { tries = 0; open() } }
    /** Deja de transmitir; con [here] sigue en este aparato, en el mismo punto. */
    fun castEnd(here: Boolean) { Log.note("Se deja de transmitir"); savePoint(); if (started && play?.mode != Mode.LIVE) resumeAt = position; quiet(); started = false; shown = false; cast.leave(false); if (here && play != null) { tries = 0; lagging = false; open() } else stop() }
    private var mpv: Mpv? = null; private var dead = false; @Volatile private var turn = 0
    private var ui = 0; private var started = false; private var paused = false; private var resumeAt = 0L; var parked by mutableStateOf(false); private set
    private var retry: Job? = null; private var watch: Job? = null; private var tick: Job? = null; private var okSince = 0L; private var speed = 0L; private var declared = 0f

    private fun engine(): Mpv? = mpv ?: if (dead) null else try { Mpv(events, ::draw).also { mpv = it; it.set("volume", (own * 100).toString()); it.set("mute", if (ownMute) "yes" else "no") } } catch (e: Throwable) { dead = e is LinkageError; Log.add("Motor de vídeo", e); null }

    /* Los fotogramas ocupan memoria que Java no ve: se sueltan a mano, dejando unos cuantos por si alguno se está dibujando. */
    private val old = ArrayDeque<Image>()
    private fun draw(i: Image) { frame = i; synchronized(old) { old += i; while (old.size > 4) old.removeFirst().close() }; if (!shown && started) shown = true }
    /** Tamaño en píxeles con que se está viendo. */
    fun view(w: Int, h: Int) { mpv?.view(w, h) }

    fun start(p: Play) {
        bye("Se cambia de emisión"); savePoint(); play = p; orig = p; spare = null; cuts.clear(); revived = 0; ui = 0; tries = 0; error = ""; aspect = null; lagging = false; subsOn = false; shown = false
        resumeAt = p.start; position = p.start; duration = p.vod?.dur ?: p.prog?.let { it.end - it.start } ?: 0
        size = VideoSize.UNKNOWN; tracks = emptyList(); open()
    }

    private fun open() {
        val p = play ?: return; val a = p.urls[ui]; retry?.cancel(); parked = false; turn++
        started = false; paused = false; state = PState.OPENING; fps = 0f; declared = 0f; okSince = 0; since = System.currentTimeMillis()
        stops = Stops(); Log.note("Abre " + (when (p.mode) { Mode.LIVE -> "un canal"; Mode.ARCHIVE -> "un programa anterior"; else -> "una película o capítulo" }) + ": " + (if (a.hls) "HLS" else a.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "ts").uppercase().take(5)) + ", intento ${tries + 1}, " + (if ("://" !in a.url) "descarga" else trail()?.way((p.via?.list ?: p.list).id).orEmpty()) + (if (p.ua != trail()?.agent(p.via?.list ?: p.list)) ", con el User-Agent del propio canal" else "") + (if (resumeAt > 0) ", desde el min ${resumeAt / 60_000}" else "") + if (cast.on) ", en Chromecast" else "")
        // Lo que no es HTTP no sabe ir por el túnel, y por fuera no puede salir.
        val id = (p.via?.list ?: p.list).id; val wire = "://" in a.url && cast.route(id) != null; if (wire && !a.url.startsWith("http", true)) { tries = maxTries; return fail("Este tipo de enlace no puede ir por WireGuard", null) }
        if (cast.on) { mpv?.command("stop"); tracks = emptyList(); size = VideoSize.UNKNOWN; guard(75_000); ticker(); return cast.load(p, a, resumeAt, duration) }
        val e = engine() ?: run { tries = maxTries; return fail("No se pudo iniciar el reproductor", null) }
        if (!wire) return go(e, p, a, 0)
        val t = turn; guard(30_000); ticker()
        retry = scope.launch { val px = try { cast.proxy(id) ?: 0 } catch (x: WireDown) { if (t == turn) { code = 0; fail(x.message!!, null, x.message!!) }; return@launch }
            if (t == turn) if (px > 0 && System.getenv("no_proxy").isNullOrEmpty()) go(e, p, a, px) else fail("WireGuard no se puede usar en este dispositivo", null) }      // con «no_proxy», mpv se saltaría el túnel
    }
    /** [px]: puerto del proxy por el que tiene que ir, o 0. */
    private fun go(e: Mpv, p: Play, a: Attempt, px: Int) {
        val live = p.mode == Mode.LIVE; val b = store.settings.buffer; subK = store.settings.subSize
        e.load(a.url, mapOf(
            "http-proxy" to if (px > 0) "http://127.0.0.1:$px" else "", "sub-scale" to scale(), "pause" to "no", "start" to if (resumeAt > 0) (resumeAt / 1000.0).toString() else "none", "user-agent" to p.ua, "http-header-fields" to if (p.cookie.isEmpty()) "" else "Cookie: " + p.cookie,
            "alang" to store.settings.audioLang, "aid" to "auto", "sid" to if (subsOn) "auto" else "no",
            "cache-pause-initial" to if (b > 0) "yes" else "no", "cache-pause-wait" to if (b > 0) "$b" else "1", "demuxer-readahead-secs" to maxOf(if (live) 10 else 30, b + 5).toString(),
            // Un directo MPEG-TS cortado se reabre por debajo, sin que se note. En HLS no: allí el final de la lista es normal.
            "stream-lavf-o" to if (live && !a.hls) "reconnect=1,reconnect_streamed=1,reconnect_at_eof=1,reconnect_delay_max=2" else "",
        ))
        guard(if (live && (p.urls.size > 1 || !spare.isNullOrEmpty())) 15_000L + b * 1000 else 25_000); ticker()
    }
    private var subK = 0; private fun scale() = (if (subK > 0) subK / 100.0 else 1.0).toString()
    private fun guard(ms: Long) { watch?.cancel(); watch = scope.launch { delay(ms); code = 0; fail("Tu proveedor tarda demasiado en responder", null) } }
    private fun num(k: String) = mpv?.get(k)?.toDoubleOrNull()
    /** mpv solo avisa del tamaño si cambia: entre dos canales iguales puede no decir nada, y sin tamaño no hay imagen. Se le pregunta hasta saberlo. */
    private fun measure() { if (size != VideoSize.UNKNOWN) return; val w = num("dwidth")?.toInt() ?: return; val h = num("dheight")?.toInt() ?: return; if (w > 0 && h > 0) size = VideoSize(w, h) }

    private fun ticker() {
        tick?.cancel(); tick = scope.launch {
            var saved = System.currentTimeMillis()
            while (isActive) {
                play?.let { cast.using((it.via?.list ?: it.list).id) }; if (subK != store.settings.subSize) { subK = store.settings.subSize; mpv?.set("sub-scale", scale()) }
                if (cast.on) { if (started) position = cast.position.let { if (duration > 0) it.coerceIn(0, duration) else it }; if (state == PState.PLAYING) { if (okSince == 0L) okSince = System.currentTimeMillis() else if (System.currentTimeMillis() - okSince > 15_000) tries = 0 } }
                else if (started) {
                    measure()
                    num("time-pos")?.let { position = (it * 1000).toLong().coerceAtLeast(0) }; if (play?.mode != Mode.LIVE) num("duration")?.takeIf { it > 0 }?.let { duration = (it * 1000).toLong() }
                    num("cache-speed")?.toLong()?.let { if (it > 0) speed = if (speed == 0L) it else (speed * 3 + it) / 4 }
                    if (state == PState.PLAYING) { if (okSince == 0L) okSince = System.currentTimeMillis() else if (System.currentTimeMillis() - okSince > 15_000) tries = 0; rate() }
                }
                val n = System.currentTimeMillis(); if (n - saved > 10_000) { saved = n; if (state == PState.PLAYING) savePoint() }
                delay(500)
            }
        }
    }
    /** El valor que declara el vídeo si es creíble; si no, el medido, ajustado a la frecuencia normal más cercana. */
    private fun rate() {
        val f = declared.takeIf { it in 10f..121f }?.toDouble() ?: if (System.currentTimeMillis() - okSince > 2000) num("estimated-vf-fps") ?: return else return
        fps = (RATES.minBy { kotlin.math.abs(it - f) }.takeIf { kotlin.math.abs(it - f) / f < .02 } ?: (Math.round(f * 10) / 10.0)).toFloat()
    }
    private fun savePoint(done: Boolean = false) { val p = play ?: return; if (p.vod != null && (started || done)) onSave(p, position, duration, done) }

    private val events = object : MpvEvents {
        // Vienen de otro hilo: se atienden en el de la pantalla, y solo si siguen siendo de esta apertura.
        private fun ui(f: () -> Unit) { val t = turn; scope.launch { if (t == turn && play != null) f() } }
        override fun ready() = ui { watch?.cancel(); if (!started) first(); sync(); measure() }
        override fun ended(error: Boolean, why: String) = ui { watch?.cancel(); val p = play ?: return@ui
            if (error) fail(say(why), why) else if (p.mode == Mode.LIVE) fail("La emisión se ha interrumpido", null)
            else { position = duration; savePoint(true); state = PState.ENDED; onEnded(p) } }
        override fun changed(name: String, value: String?) = when (name) {
            "dwidth", "dheight" -> ui { val m = mpv ?: return@ui; if (m.videoW > 0 && m.videoH > 0) size = VideoSize(m.videoW, m.videoH) }
            "paused-for-cache" -> ui { if (started && !paused) { if (value == "yes") { state = PState.BUFFERING; guard(30_000) } else { watch?.cancel(); sync() } } }
            "track-list/count", "aid", "sid" -> ui { readTracks() }
            "container-fps" -> ui { declared = value?.toFloatOrNull() ?: 0f }
            else -> Unit
        }
    }
    private fun sync() { if (started) state = if (paused) PState.PAUSED else PState.PLAYING }
    private fun first() { started = true; error = ""; val p = play ?: return; shown = true; readTracks()
        val t = Trail.secs(System.currentTimeMillis() - since); if (tries > 0) Log.add("Se ve al intento ${tries + 1}, en $t") else Log.note("Se ve en $t"); trail()?.fine(p.via?.list ?: p.list); since = System.currentTimeMillis(); val mine = stops; scope.launch { delay(10_000); if (mine === stops && started && !cast.on) tech() }
        if (p.mode == Mode.LIVE && p.urls.size > 1) onWorked(p.via?.list ?: p.list, p.urls[ui]) }
    private fun say(w: String): String { val c = Regex("HTTP error (\\d{3})").find(w)?.groupValues?.get(1)?.toInt() ?: 0; code = c; val t = w.lowercase(); return when {
        c == 404 -> "Tu proveedor ya no tiene esta emisión"
        c == 401 || c == 403 -> "Tu proveedor no permite verlo ahora. Quizá ya se esté usando la lista en otro dispositivo"
        c != 0 -> "Tu proveedor tiene un fallo ahora mismo"
        "timed out" in t || "timeout" in t -> "Tu proveedor tarda demasiado en responder"
        "resolve" in t || "refused" in t || "unreachable" in t || "i/o" in t || "loading failed" in t || "failed to open http" in t -> "No se puede conectar con tu proveedor"
        "format" in t || "recogni" in t || "invalid data" in t -> "El formato de esta emisión no es válido"
        else -> "No se pudo reproducir" } }

    private fun fail(msg: String, cause: String?, down: String = "") {
        val p = play ?: return; watch?.cancel(); turn++
        val from = p.via?.list ?: p.list; val u = p.urls[ui].url; val web = !cast.on && u.startsWith("http", true); val how = if (started) Fall.CUT else if (cause == null) Fall.SLOW else Fall.OPEN
        Log.add((if (cast.route(from.id) != null) "Reproducción por WireGuard: " else "Reproducción: ") + u + (if (started) stops.text(since) else "") + " — " + msg + if (cause.isNullOrEmpty()) "" else " ($cause)")
        if (p.mode != Mode.LIVE && started) resumeAt = position
        mpv?.command("stop"); error = msg; tries++
        val live = p.mode == Mode.LIVE; val now = System.currentTimeMillis(); val was = started; started = false; retry?.cancel()
        if (live && was) { cuts += now; while (now - cuts.first() > 120_000) cuts.removeFirst() }
        // mpv no dice qué ha contestado el proveedor: al primer fallo se le pregunta y luego se sigue. Si da el vídeo, se espera a que cierre esa conexión: puede admitir solo una.
        val t = trail(); val ask = t != null && web && t.asks && looked !== p && !was && down.isEmpty(); if (ask) looked = p
        if (web && !ask) t?.failed(from, if (code > 0) Reply(code) else null, how, down)
        suspend fun peek() { if (!ask) return; val r = try { t!!.look(from, u, p.ua) } catch (x: WireDown) { t!!.failed(from, null, how, x.message.orEmpty()); return }; t.failed(from, r, how); if (r.code in 200..299) delay(1500) }
        if (!live) { if (!ask) return next(p, false, was); state = PState.RETRY; retry = scope.launch { peek(); next(p, false, was) }; return }
        state = PState.RETRY
        retry = scope.launch { peek(); if (spare == null) spare = if (store.settings.backup == "off") emptyList() else findCopies(orig ?: p); next(p, true, was) }
    }
    private fun next(p: Play, live: Boolean, was: Boolean) {
        val c = spare?.firstOrNull(); val i = ui
        if (live && c != null && (tries >= maxTries || cuts.size > 2)) { spare = spare!!.drop(1); Log.note("Se pasa a otra copia del canal" + c.via?.list?.takeIf { it.id != p.list.id }?.let { ", de otra lista (${trail()?.host(it)})" }.orEmpty()); play = c; ui = 0; tries = 0; cuts.clear(); onCopy(c) }
        else if (tries >= maxTries) { state = PState.ERROR; shown = false
            if (live && !dead && revived++ < 30) retry = scope.launch { delay(30_000); if (state == PState.ERROR) revive() }
            return }
        else if (p.urls.size > 1 && !was) ui = (ui + 1) % p.urls.size
        state = PState.RETRY
        retry = scope.launch { delay(if (tries < 2 || ui != i) 400 else 1500L * tries); open() }
    }
    private fun revive() { orig?.let { play = it }; spare = null; cuts.clear(); tries = 0; ui = 0; lagging = false; open() }
    fun online() { if (play?.mode == Mode.LIVE && !parked && (state == PState.ERROR || state == PState.RETRY)) revive() }
    fun useCopy(c: Play?) { quiet(); turn++; spare = null; cuts.clear(); revived = 0; play = c ?: orig ?: return; tries = 0; ui = 0; shown = false; open() }
    fun again() { if (play != null) { revived = 0; if (play?.mode == Mode.LIVE) revive() else { tries = 0; ui = 0; lagging = false; open() } } }
    fun toLive() { if (play?.mode == Mode.LIVE) { tries = 0; ui = 0; lagging = false; open() } }

    private fun castToggle() { when (state) { PState.ERROR -> again(); PState.ENDED -> { resumeAt = 0; again() }; PState.PAUSED -> if (play?.mode == Mode.LIVE) toLive() else cast.resume(); PState.PLAYING, PState.BUFFERING -> { cast.pause(); state = PState.PAUSED; if (play?.mode == Mode.LIVE) lagging = true; watch?.cancel(); savePoint() }; else -> {} } }
    fun toggle() { if (cast.on) return castToggle(); when (state) { PState.ERROR -> again(); PState.ENDED -> { resumeAt = 0; again() }; PState.IDLE -> {}
        else -> { paused = !paused; mpv?.set("pause", if (paused) "yes" else "no"); if (paused) { watch?.cancel(); savePoint(); if (play?.mode == Mode.LIVE && started) lagging = true }; if (started) sync() } } }
    fun seek(ms: Long) {
        val to = ms.coerceIn(0, (duration - 2000).coerceAtLeast(0)); if (play == null) return; position = to
        if (cast.on) { if (state == PState.ENDED || !cast.seek(to)) { resumeAt = to; if (state == PState.ENDED || started) again() }; return }
        if (state == PState.ENDED) { resumeAt = to; again() } else if (started) mpv?.command("seek", (to / 1000.0).toString(), "absolute") else resumeAt = to
    }
    fun skip(dir: Int) = seek(position + dir * store.settings.seekStep * 1000L)
    /** De 0 a 1. Cambiarlo quita el silencio. */
    fun loud(v: Float) { if (cast.on) return cast.loud(v); own = v.coerceIn(0f, 1f); if (ownMute) hush(false); mpv?.set("volume", (own * 100).toString()); host.prefs.keep { it.volume = own } }
    fun hush(on: Boolean = !mute) { if (cast.on) return cast.hush(on); ownMute = on; mpv?.set("mute", if (on) "yes" else "no"); host.prefs.keep { it.mute = on } }

    val watching get() = !cast.on && play != null && (state == PState.PLAYING || state == PState.BUFFERING || state == PState.OPENING)
    private fun bye(why: String) { if (play != null) Log.note(why + if (started) stops.text(since) else "") }
    fun park() { if (cast.on || play == null || parked || state == PState.IDLE) return; bye("La app pasa a segundo plano: se suelta la conexión"); savePoint(); parked = true; if (play?.mode != Mode.LIVE) resumeAt = position; quiet(); turn++; mpv?.command("stop") }
    fun unpark() { if (parked) { tries = 0; open() } }
    private fun quiet() { retry?.cancel(); watch?.cancel(); tick?.cancel() }
    fun stop() { bye("Cerrado"); savePoint(); quiet(); turn++; if (cast.on) cast.halt(); parked = false; play = null; started = false; mpv?.command("stop"); state = PState.IDLE; error = ""; tracks = emptyList(); size = VideoSize.UNKNOWN; shown = false }
    fun release() { stop(); cast.leave(true); mpv?.close(); mpv = null }

    /* ---- Pistas ---- */
    private fun readTracks() { val m = mpv ?: return; val n = m.get("track-list/count")?.toIntOrNull() ?: return
        tracks = (0 until n).mapNotNull { i -> fun g(k: String) = m.get("track-list/$i/$k").orEmpty()
            val t = when (g("type")) { "audio" -> AUDIO; "sub" -> TEXT; else -> return@mapNotNull null }; val ch = g("demux-channel-count").toIntOrNull() ?: 0
            Track(langName(g("lang")).ifEmpty { g("title") }, if (t == TEXT) "" else listOf(codec(g("codec")), if (ch > 2) "$ch canales" else "").filter { it.isNotEmpty() }.joinToString(", "), g("selected") == "yes", t, g("id")) } }
    fun list(type: Int) = tracks.filter { it.type == type }.mapIndexed { i, t -> if (t.label.isEmpty()) t.copy(label = "Pista ${i + 1}") else t }
    fun select(t: Track) { if (t.type == TEXT) { subsOn = true; mpv?.set("sid", t.id) } else mpv?.set("aid", t.id) }
    fun exact(): Long = if (cast.on) position else mpv?.get("time-pos")?.toDoubleOrNull()?.let { (it * 1000).toLong() } ?: position
    fun subsOff() { subsOn = false; mpv?.set("sid", "no") }

    /** Al registro: qué vídeo es. */
    private fun tech() { val n = list(AUDIO).size; val t = list(TEXT).size; val hw = mpv?.get("hwdec-current").orEmpty()
        Log.note("Vídeo: " + listOf(if (size.height > 0) "${size.width} × ${size.height}" else "sin imagen", codec(mpv?.get("video-format").orEmpty()), if (fps > 0) fpsText(fps) else "", mpv?.get("audio-codec-name")?.let { "audio ${codec(it)} ${mpv?.get("audio-params/channel-count").orEmpty()} canales" } ?: "sin audio", if (n > 1) "$n pistas de audio" else "", if (t > 0) "$t de subtítulos" else "",
            if (hw.isEmpty() || hw == "no") "por software" else "por hardware ($hw)", if (speed > 0) String.format(java.util.Locale.GERMANY, "%.1f Mb/s", speed * 8 / 1e6) else "").filter { it.isNotEmpty() }.joinToString(", ")) }
    private fun rateText() = if (fps > 0) fpsText(fps) else if (state == PState.PLAYING) "midiendo fps…" else ""
    private fun res() = if (size.height <= 0) "" else if (size.height >= 2000) "4K" else "${size.height}p"
    fun quality() = if (size.height <= 0) "" else listOf(res(), rateText()).filter { it.isNotEmpty() }.joinToString("  ·  ")
    fun brief(): String { if (cast.on) return ""; val a = tracks.firstOrNull { it.type == AUDIO && it.on }
        return listOf(play?.via?.let { "Alternativa: ${it.ch.n}" }.orEmpty(), res(), rateText(), codec(mpv?.get("video-format").orEmpty()), a?.let { mpv?.get("audio-codec-name")?.let(::codec) }.orEmpty(),
            when (mpv?.get("audio-params/channel-count")?.toIntOrNull() ?: 0) { 6, 8 -> "5.1"; 2 -> "Estéreo"; 1 -> "Mono"; else -> "" }).filter { it.isNotEmpty() }.joinToString("  ·  ") }
    fun facts(): List<Pair<String, String>> {
        val p = play ?: return emptyList(); val u = p.urls[ui]; val a = tracks.firstOrNull { it.type == AUDIO && it.on }; val hw = mpv?.get("hwdec-current").orEmpty()
        return listOf(
            "Vídeo" to if (size.height > 0) "${size.width} × ${size.height}, ${codec(mpv?.get("video-format").orEmpty())}" else "",
            "Fotogramas" to rateText(), "Audio" to a?.let { listOf(it.info, it.label).filter { s -> s.isNotEmpty() }.joinToString(", ") }.orEmpty(),
            "Decodificación" to if (size.height <= 0) "" else if (hw.isEmpty() || hw == "no") "Por software" else "$GPU (${hw.removeSuffix("-copy")})",
            "Formato" to if (u.hls) "HLS" else u.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "ts").uppercase().take(5),
            "Velocidad" to if (speed > 0) String.format(java.util.Locale.GERMANY, "%.1f Mb/s", speed * 8 / 1e6) else "",
            "Emisión alternativa" to p.via?.let { it.ch.n + if (it.list.id != p.list.id) " (${it.list.name})" else "" }.orEmpty(),
            "Último fallo" to if (code > 0) "HTTP $code" else "", "Conexión" to if ("://" in u.url && cast.route((p.via?.list ?: p.list).id) != null) "WireGuard" else "",
            "Servidor" to if (u.url.startsWith("http", true)) runCatching { java.net.URI(u.url).host }.getOrNull().orEmpty() else "Ninguno, es una descarga", "User-Agent" to p.ua,
        ).filter { it.second.isNotEmpty() }
    }
    private fun codec(c: String) = when (c) { "h264" -> "H.264"; "hevc" -> "HEVC"; "av1" -> "AV1"; "mpeg2video" -> "MPEG-2"; "aac", "aac_latm" -> "AAC"; "ac3" -> "Dolby Digital"; "eac3" -> "Dolby Digital+"; "mp3", "mp3float" -> "MP3"; "mp2", "mp2float" -> "MP2"; else -> c.uppercase() }

    /** Solo para capturas y pruebas: estado fijo sin motor de vídeo. */
    internal fun fake(p: Play, s: PState, pos: Long = 0, dur: Long = 0, err: String = "", rate: Float = 50f) { size = VideoSize(1920, 1080); fps = rate; play = p; state = s; position = pos; duration = dur; error = err }
    private companion object { val RATES = doubleArrayOf(23.976, 24.0, 25.0, 29.97, 30.0, 48.0, 50.0, 59.94, 60.0, 100.0, 120.0) }
}
