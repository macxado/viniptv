package es.macxado.viniptv

import androidx.media3.datasource.DataSource
import androidx.compose.runtime.mutableIntStateOf
import android.content.Context
import android.os.Handler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.session.MediaSession
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.data.Line
import es.macxado.viniptv.data.Stops
import es.macxado.viniptv.data.Copy
import es.macxado.viniptv.data.Attempt
import es.macxado.viniptv.data.Cast
import es.macxado.viniptv.data.CastDevice
import es.macxado.viniptv.data.CastEvents
import es.macxado.viniptv.data.Channel
import es.macxado.viniptv.data.Episode
import es.macxado.viniptv.data.Log
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.data.Programme
import es.macxado.viniptv.data.Fall
import es.macxado.viniptv.data.Reply
import es.macxado.viniptv.data.Trail
import es.macxado.viniptv.data.Store
import es.macxado.viniptv.data.WireDown
import es.macxado.viniptv.data.VodItem
import es.macxado.viniptv.data.langName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException

data class Track(val label: String, val info: String, val on: Boolean, val group: Tracks.Group, val index: Int)

/** El decodificador de siempre, que además avisa de cada fotograma que recibe, se llegue a pintar o no. */
private class Renderers(ctx: Context, private val onFrame: (Long) -> Unit) : DefaultRenderersFactory(ctx) {
    override fun buildVideoRenderers(context: Context, mode: Int, selector: MediaCodecSelector, fallback: Boolean, handler: Handler, listener: VideoRendererEventListener, joining: Long, out: ArrayList<Renderer>) {
        super.buildVideoRenderers(context, mode, selector, fallback, handler, listener, joining, out)
        val i = out.indexOfFirst { it is MediaCodecVideoRenderer }; if (i < 0) return
        val b = MediaCodecVideoRenderer.Builder(context).setCodecAdapterFactory(codecAdapterFactory).setMediaCodecSelector(selector).setAllowedJoiningTimeMs(joining).setEnableDecoderFallback(fallback).setEventHandler(handler).setEventListener(listener).setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)
        out[i] = object : MediaCodecVideoRenderer(b) { override fun shouldDiscardDecoderInputBuffer(buffer: DecoderInputBuffer): Boolean { onFrame(buffer.timeUs); return super.shouldDiscardDecoderInputBuffer(buffer) } }
    }
}

/** Un 4xx no se arregla insistiendo: se pasa enseguida al otro formato. */
private class Hasty(private val on: () -> Boolean) : DefaultLoadErrorHandlingPolicy() {
    // Al abrir se pasa pronto a la siguiente dirección; ya en marcha se insiste mientras dure el búfer.
    override fun getMinimumLoadableRetryCount(t: Int) = if (on()) 6 else 1
    override fun getRetryDelayMsFor(i: LoadErrorHandlingPolicy.LoadErrorInfo) = if ((i.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode in 400..499) C.TIME_UNSET else super.getRetryDelayMsFor(i)
}

/** Lo que contesta el proveedor a cada petición de vídeo. Al fallar, ExoPlayer solo dice «Source error». */
private class Ear : Interceptor {
    @Volatile var last: Reply? = null
    override fun intercept(chain: Interceptor.Chain): Response {
        val q = chain.request(); val t = System.nanoTime()
        fun ms() = (System.nanoTime() - t) / 1_000_000
        val r = try { chain.proceed(q) } catch (e: IOException) { if (!chain.call().isCanceled()) last = Reply(0, ms(), why = root(e)); throw e }
        val type = r.header("Content-Type").orEmpty().substringBefore(';').trim(); val took = ms()
        val page = !r.isSuccessful || type == "text/html" || type.endsWith("json")
        last = Reply(r.code, took, type, r.header("Server").orEmpty().take(40), r.request.url.host.takeIf { it != q.url.host }.orEmpty(), if (page) runCatching { r.peekBody(2000).string() }.getOrDefault("") else "")
        return r
    }
}
/** El motivo de verdad, que va debajo del todo. */
private fun root(e: Throwable): String { val r = generateSequence(e) { it.cause }.take(12).last(); return r.javaClass.simpleName + r.message.orEmpty().let { if (it.isEmpty()) "" else ": ${it.take(160)}" } }

/** Envuelve ExoPlayer con la lógica de VINIPTV: formatos alternativos, reintentos y avance guardado. */
class Playback(host: Host, private val store: Store, private val http: OkHttpClient, private val scope: CoroutineScope) {
    private val ctx: Context = host.app
    var player by mutableStateOf<Player?>(null); private set
    var play by mutableStateOf<Play?>(null); private set
    private var stops = Stops(); private var stateNow by mutableStateOf(PState.IDLE)
    var state: PState get() = stateNow; private set(v) { val was = stateNow; if (v != was) { stateNow = v; stops.moved(was, v) } }
    var error by mutableStateOf(""); private set
    /** Lo que ha contestado el servidor al fallar, para «Información de la emisión». */
    private var code = 0
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var size by mutableStateOf(VideoSize.UNKNOWN); private set
    var tracks by mutableStateOf(Tracks.EMPTY); private set
    /** Fotogramas por segundo medidos; 0 mientras no se sabe. */
    var fps by mutableFloatStateOf(0f); private set
    @Volatile private var meter = FpsMeter()
    var cues by mutableStateOf(CueGroup.EMPTY_TIME_ZERO); private set
    /** Ya hay imagen de esta emisión. Mientras tanto se tapa el último fotograma de la anterior. */
    var shown by mutableStateOf(false); private set
    var subsOn by mutableStateOf(false); private set
    var aspect by mutableStateOf<String?>(null)
    /** El directo se ha pausado: ya no va en hora. */
    var lagging by mutableStateOf(false); private set
    var tries by mutableStateOf(0); private set
    val maxTries get() = when { play?.mode == Mode.LIVE -> (play?.urls?.size ?: 1).let { if (spare.isNullOrEmpty()) maxOf(5, it + 1) else maxOf(2, it) }; (play?.urls?.size ?: 1) > 1 -> 3; else -> 2 }

    /** Detalle para el registro de errores. */
    var trail: () -> Trail? = { null }
    private val ear = Ear(); private var since = 0L
    /** Esta dirección ha funcionado. */
    var onWorked: (Playlist, Attempt) -> Unit = { _, _ -> }
    /** Emisiones alternativas, ya listas para abrir. */
    var findCopies: suspend (Play) -> List<Play> = { emptyList() }
    var onCopy: (Play) -> Unit = {}
    private var orig: Play? = null; private var spare: List<Play>? = null; private val cuts = ArrayDeque<Long>(); private var revived = 0
    /** Cortes que el espectador no ha llegado a notar. */
    var saved by mutableIntStateOf(0); private set
    var onSave: (Play, Long, Long, Boolean) -> Unit = { _, _, _, _ -> }
    var onEnded: (Play) -> Unit = {}

    private fun quick(c: OkHttpClient) = c.newBuilder().readTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
    private val liveHttp by lazy { quick(http) }     // un directo que calla diez segundos está cortado
    /** Conexiones de lo que está abierto ahora. */
    private var line: Line? = null
    /** Para el reproductor y cierra en el acto lo que tuviera abierto con el proveedor. */
    private fun halt() { exo?.stop(); line?.cut(); line = null }
    /** Chromecast: si hay dispositivo elegido, lo que se abre va allí y no a ExoPlayer. */
    val cast = Cast(http, scope, host.cache) { store.settings.audioLang }.also { it.events = object : CastEvents {
        override fun ready() { watch?.cancel(); if (!started) first() }
        override fun state(s: PState) { if (!started || state == PState.ENDED) return; if (state == PState.PAUSED && s == PState.PLAYING && play?.mode == Mode.LIVE) return toLive(); if (s == PState.BUFFERING) { if (state != PState.PAUSED) { if (state != s) guard(30_000); state = s } } else { watch?.cancel(); if (s == PState.PAUSED && play?.mode == Mode.LIVE) lagging = true; state = s } }
        override fun length(ms: Long) { duration = ms }
        override fun ended() { watch?.cancel(); val p = play ?: return; if (p.mode == Mode.LIVE) fail("La emisión se ha interrumpido", null) else { position = duration; savePoint(true); state = PState.ENDED; onEnded(p) } }
        override fun failed(why: String) = fail(why, null)
        override fun gone(why: String?) { val p = play ?: return; if (p.vod != null && started) onSave(p, position, duration, false); quiet(); if (play?.mode != Mode.LIVE) resumeAt = position; started = false; shown = false; error = why.orEmpty(); state = if (why == null) PState.IDLE else PState.ERROR; if (why == null) stop() }
    } }
    fun castTo(d: CastDevice) { Log.note("Se pasa a un Chromecast"); savePoint(); if (started && play?.mode != Mode.LIVE) resumeAt = position; quiet(); halt(); cast.join(d); if (play != null) { tries = 0; open() } }
    /** Deja de transmitir; con [here] sigue en este aparato, en el mismo punto. */
    fun castEnd(here: Boolean) { Log.note("Se deja de transmitir"); savePoint(); if (started && play?.mode != Mode.LIVE) resumeAt = position; quiet(); started = false; shown = false; cast.leave(false); if (here && play != null) { tries = 0; lagging = false; open() } else stop() }
    private var exo: ExoPlayer? = null; private var session: MediaSession? = null; private var bufferCfg = -1
    private var ui = 0; private var started = false; private var resumeAt = 0L; var parked by mutableStateOf(false); private set
    /** La app no está a la vista: lo que se pida ahora (la lista que acaba de cargar, un canal que esperaba) no se conecta hasta volver. */
    private var out = false
    private var retry: Job? = null; private var watch: Job? = null; private var tick: Job? = null; private var okSince = 0L

    private fun engine(): ExoPlayer {
        val b = store.settings.buffer
        exo?.let { if (b == bufferCfg) return it else free() }
        bufferCfg = b
        // El búfer vive en la memoria de la app: en una caja modesta, una película 4K la llenaría entera.
        val control = DefaultLoadControl.Builder().setTargetBufferBytes((Runtime.getRuntime().maxMemory() / 4).coerceIn(16L shl 20, 128L shl 20).toInt()).apply { if (b > 0) setBufferDurationsMs(maxOf(50_000, b * 1000), maxOf(50_000, b * 1000), b * 1000, b * 1000) }.build()
        val renderers = Renderers(ctx) { us -> val mt = meter; mt.add(us)?.let { f -> if (f != fps) scope.launch(Dispatchers.Main) { if (mt === meter) fps = f } } }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON).setEnableDecoderFallback(true)
        return ExoPlayer.Builder(ctx, renderers).setLoadControl(control)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setDetachSurfaceTimeoutMs(10_000)     // cajas lentas al pasar de la vista previa a pantalla completa
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(store.settings.seekStep * 1000L).setSeekForwardIncrementMs(store.settings.seekStep * 1000L)
            .build().also { it.addListener(listener); exo = it; player = it; session = runCatching { MediaSession.Builder(ctx, it).build() }.getOrNull() }
    }

    fun start(p: Play) {
        bye("Se cambia de emisión"); savePoint(); play = p; orig = p; spare = null; cuts.clear(); revived = 0; saved = 0; ui = 0; tries = 0; error = ""; aspect = null; lagging = false; subsOn = false; shown = false
        resumeAt = p.start; position = p.start; duration = p.vod?.dur ?: p.prog?.let { it.end - it.start } ?: 0
        size = VideoSize.UNKNOWN; open()
    }

    private fun open() {
        val p = play ?: return; val a = p.urls[ui]; retry?.cancel(); parked = false
        started = false; state = PState.OPENING
        if (out && !cast.on) { parked = true; return }
        meter = FpsMeter(); fps = 0f; okSince = 0; cues = CueGroup.EMPTY_TIME_ZERO; ear.last = null; since = System.currentTimeMillis()
        stops = Stops(); Log.note("Abre " + (when (p.mode) { Mode.LIVE -> "un canal"; Mode.ARCHIVE -> "un programa anterior"; else -> "una película o capítulo" }) + ": " + (if (a.hls) "HLS" else a.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "ts").uppercase().take(5)) + ", intento ${tries + 1}, " + (if ("://" !in a.url) "descarga" else trail()?.way((p.via?.list ?: p.list).id).orEmpty()) + (if (p.ua != trail()?.agent(p.via?.list ?: p.list)) ", con el User-Agent del propio canal" else "") + (if (resumeAt > 0) ", desde el min ${resumeAt / 60_000}" else "") + if (cast.on) ", en Chromecast" else "")
        // Lo que no es HTTP no sabe ir por el túnel, y por fuera no puede salir.
        val wire = cast.route((p.via?.list ?: p.list).id)?.takeIf { "://" in a.url }; if (wire != null && !a.url.startsWith("http", true)) { tries = maxTries; return fail("Este tipo de enlace no puede ir por WireGuard", null) }
        if (cast.on) { halt(); tracks = Tracks.EMPTY; size = VideoSize.UNKNOWN; guard(75_000); ticker(); return cast.load(p, a, resumeAt, duration) }
        val e = engine()
        val live = p.mode == Mode.LIVE; line?.cut(); val now = Line(); line = now
        val web = OkHttpDataSource.Factory((if (wire != null) (if (live) quick(wire) else wire) else if (live) liveHttp else http).newBuilder().addInterceptor(ear).addInterceptor(now).build()).setUserAgent(p.ua).setDefaultRequestProperties(if (p.cookie.isEmpty()) emptyMap() else mapOf("Cookie" to p.cookie))
        // Sin FLAG_DETECT_ACCESS_UNITS: con ella el vídeo TS se clava a los 0,5 s mientras el audio sigue.
        val ex = DefaultExtractorsFactory().setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)
        val item = MediaItem.Builder().setUri(a.url).apply { if (a.hls) { setMimeType(MimeTypes.APPLICATION_M3U8); val b = store.settings.buffer; if (live && b > 0) setLiveConfiguration(MediaItem.LiveConfiguration.Builder().setTargetOffsetMs(b * 1000L + 6000).build()) } }
            .setMediaMetadata(MediaMetadata.Builder().setTitle(p.vod?.title ?: p.prog?.title ?: p.name).setArtist(p.vod?.sub ?: p.name).apply { if (p.logo.isNotEmpty() && wire == null) setArtworkUri(android.net.Uri.parse(p.logo)) }.build()).build()
        e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subsOn).setPreferredAudioLanguage(store.settings.audioLang.ifEmpty { null }).build()
        // Un enlace que el motor no conoce falla aquí mismo, no como error de reproducción.
        val source = try { DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, web).let { f -> if (live && !a.hls) DataSource.Factory { SteadyTs(f.createDataSource(), alive = { !now.off }) { scope.launch(Dispatchers.Main) { saved++; Log.note("Corte del proveedor salvado sin parar el vídeo") } } } else f }, ex).setLoadErrorHandlingPolicy(Hasty { started }).createMediaSource(item) } catch (x: RuntimeException) { tries = maxTries; return fail("Este dispositivo no admite este tipo de enlace", x) }
        e.setMediaSource(source, if (resumeAt > 0) resumeAt else C.TIME_UNSET)
        e.prepare(); e.playWhenReady = true
        guard(if (live && (p.urls.size > 1 || !spare.isNullOrEmpty())) 15_000L + store.settings.buffer * 1000 else 25_000); ticker()
    }
    private fun guard(ms: Long) { watch?.cancel(); watch = scope.launch { delay(ms); { code = 0; fail("Tu proveedor tarda demasiado en responder", null) }() } }

    private fun ticker() {
        tick?.cancel(); tick = scope.launch {
            var saved = 0L
            while (isActive) {
                if (cast.on) { if (started) position = cast.position.let { if (duration > 0) it.coerceIn(0, duration) else it }; if (state == PState.PLAYING) { if (okSince == 0L) okSince = System.currentTimeMillis() else if (System.currentTimeMillis() - okSince > 15_000) tries = 0 } }
                else exo?.let { e -> if (started) {
                    position = e.currentPosition; e.duration.takeIf { it > 0 && play?.mode != Mode.LIVE }?.let { duration = it }
                    if (e.isPlaying) { if (okSince == 0L) okSince = System.currentTimeMillis() else if (System.currentTimeMillis() - okSince > 15_000) tries = 0 }
                } }
                val n = System.currentTimeMillis(); if (n - saved > 10_000) { saved = n; if (state == PState.PLAYING) savePoint() }
                delay(500)
            }
        }
    }
    private fun savePoint(done: Boolean = false) { val p = play ?: return; if (p.vod != null && (started || done)) onSave(p, if (cast.on) position else exo?.currentPosition ?: position, duration, done) }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(s: Int) {
            val e = exo ?: return
            when (s) {
                Player.STATE_READY -> { watch?.cancel(); if (!started) first(); sync() }
                Player.STATE_BUFFERING -> if (started && state != PState.PAUSED) { state = PState.BUFFERING; guard(30_000) }
                Player.STATE_ENDED -> { watch?.cancel(); val p = play ?: return
                    if (p.mode == Mode.LIVE) fail("La emisión se ha interrumpido", null) else { savePoint(true); state = PState.ENDED; e.pause(); onEnded(p) } }
                else -> {}
            }
        }
        override fun onPlayWhenReadyChanged(on: Boolean, reason: Int) { if (!on && play?.mode == Mode.LIVE && started) lagging = true; sync() }
        override fun onVideoSizeChanged(v: VideoSize) { if (v.height > 0) size = v }
        override fun onRenderedFirstFrame() { shown = true }
        override fun onTracksChanged(t: Tracks) { tracks = t }
        override fun onCues(c: CueGroup) { cues = c }
        override fun onPlayerError(e: PlaybackException) = fail(say(e), e)
    }
    private fun sync() { val e = exo ?: return; if (started && e.playbackState == Player.STATE_READY) state = if (e.playWhenReady) PState.PLAYING else PState.PAUSED }
    private fun first() {
        started = true; error = ""; val p = play ?: return
        val t = Trail.secs(System.currentTimeMillis() - since); if (tries > 0) Log.add("Se ve al intento ${tries + 1}, en $t") else Log.note("Se ve en $t"); trail()?.fine(p.via?.list ?: p.list); since = System.currentTimeMillis(); val mine = stops; scope.launch { delay(10_000); if (mine === stops && started && !cast.on) tech() }
        if (p.mode == Mode.LIVE && p.urls.size > 1) onWorked(p.via?.list ?: p.list, p.urls[ui])
    }
    private fun say(e: PlaybackException): String { code = 0; generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is WireDown }?.let { return it.message!! }; return when (e.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> "No se puede conectar con tu proveedor"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "Tu proveedor tarda demasiado en responder"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> when ((e.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode.also { code = it ?: 0 }) {
            404 -> "Tu proveedor ya no tiene esta emisión"; 401, 403 -> "Tu proveedor no permite verlo ahora. Quizá ya se esté usando la lista en otro dispositivo"; else -> "Tu proveedor tiene un fallo ahora mismo" }
        in 3000..3999 -> "El formato de esta emisión no es válido"
        in 4000..5999 -> "Este dispositivo no admite este formato"
        else -> "No se pudo reproducir"
    } }

    private fun fail(msg: String, cause: Throwable?) {
        val p = play ?: return; watch?.cancel()
        val from = p.via?.list ?: p.list; val u = p.urls[ui].url; val down = cause?.let { c -> generateSequence(c) { it.cause }.take(12).firstOrNull { it is WireDown }?.message }.orEmpty()
        Log.add((if (cast.route(from.id) != null) "Reproducción por WireGuard: " else "Reproducción: ") + u + (if (started) stops.text(since) else "") + " — " + msg + (if (code > 0) " (HTTP $code)" else "") + if (cause == null) "" else " — " + ((cause as? PlaybackException)?.let { it.errorCodeName.removePrefix("ERROR_CODE_") + ", " }.orEmpty()) + root(cause))
        if (!cast.on && u.startsWith("http", true)) { val slow = cause == null && !started; trail()?.failed(from, ear.last ?: if (slow) Reply(0, System.currentTimeMillis() - since) else null, if ((cause as? PlaybackException)?.errorCode in 3000..5999) Fall.OPEN else if (started) Fall.CUT else if (slow) Fall.SLOW else Fall.OPEN, down) }
        val e = exo; if (p.mode != Mode.LIVE && started && cast.on) resumeAt = position else if (p.mode != Mode.LIVE && started && e != null) resumeAt = e.currentPosition.takeIf { it > 0 } ?: position
        halt(); error = msg; tries++
        val live = p.mode == Mode.LIVE; val now = System.currentTimeMillis(); val was = started; retry?.cancel()
        if (live && was) { cuts += now; while (now - cuts.first() > 120_000) cuts.removeFirst() }
        if (!live) return next(p, false, was)
        state = PState.RETRY
        retry = scope.launch { if (spare == null) spare = if (store.settings.backup == "off") emptyList() else findCopies(orig ?: p); next(p, true, was) }
    }
    /** Tras un fallo: la misma emisión, su otra dirección, otra copia del canal o, si no queda nada, el aviso. */
    private fun next(p: Play, live: Boolean, was: Boolean) {
        val c = spare?.firstOrNull(); val i = ui
        if (live && c != null && (tries >= maxTries || cuts.size > 2)) { spare = spare!!.drop(1); Log.note("Se pasa a otra copia del canal" + c.via?.list?.takeIf { it.id != p.list.id }?.let { ", de otra lista (${trail()?.host(it)})" }.orEmpty()); play = c; ui = 0; tries = 0; cuts.clear(); onCopy(c) }
        else if (tries >= maxTries) { state = PState.ERROR; shown = false
            // En directo se vuelve a probar solo cada medio minuto, durante un cuarto de hora.
            if (live && revived++ < 30) retry = scope.launch { delay(30_000); if (state == PState.ERROR) revive() }
            return }
        else if (p.urls.size > 1 && !was) ui = (ui + 1) % p.urls.size
        state = PState.RETRY
        retry = scope.launch { delay(if (tries < 2 || ui != i) 400 else 1500L * tries); open() }      // solo se espera más si se repite la misma dirección
    }
    private fun revive() { orig?.let { play = it }; spare = null; cuts.clear(); tries = 0; ui = 0; lagging = false; open() }
    /** Al volver la red no se espera al siguiente intento. */
    fun online() { if (play?.mode == Mode.LIVE && !parked && (state == PState.ERROR || state == PState.RETRY)) revive() }
    /** Cambia a mano a otra copia, o al canal original si es nulo. */
    fun useCopy(c: Play?) { quiet(); halt(); spare = null; cuts.clear(); revived = 0; play = c ?: orig ?: return; tries = 0; ui = 0; shown = false; open() }
    fun again() { if (play != null) { revived = 0; if (play?.mode == Mode.LIVE) revive() else { tries = 0; ui = 0; lagging = false; open() } } }
    fun toLive() { if (play?.mode == Mode.LIVE) { tries = 0; ui = 0; lagging = false; open() } }

    private fun castToggle() { when (state) { PState.ERROR -> again(); PState.ENDED -> { resumeAt = 0; again() }; PState.PAUSED -> if (play?.mode == Mode.LIVE) toLive() else cast.resume(); PState.PLAYING, PState.BUFFERING -> { cast.pause(); state = PState.PAUSED; if (play?.mode == Mode.LIVE) lagging = true; watch?.cancel(); savePoint() }; else -> {} } }
    fun toggle() { if (cast.on) return castToggle()
        val e = exo ?: return
        when (state) { PState.ERROR -> again(); PState.ENDED -> { resumeAt = 0; again() }; else -> { e.playWhenReady = !e.playWhenReady; if (!e.playWhenReady) { watch?.cancel(); savePoint() } } }
    }
    fun seek(ms: Long) {
        if (cast.on) { val to = ms.coerceIn(0, (duration - 2000).coerceAtLeast(0)); position = to; if (state == PState.ENDED || !cast.seek(to)) { resumeAt = to; if (state == PState.ENDED || started) again() }; return }
        val e = exo ?: return; val to = ms.coerceIn(0, (duration - 2000).coerceAtLeast(0)); position = to
        if (state == PState.ENDED) { resumeAt = to; again() } else e.seekTo(to)
    }
    fun skip(dir: Int) = seek(position + dir * store.settings.seekStep * 1000L)

    /** Al salir de la app se suelta la conexión con el servidor; al volver se retoma. */
    /** Hay un vídeo en marcha, aunque aún se esté abriendo. */
    val watching get() = !cast.on && play != null && (state == PState.PLAYING || state == PState.BUFFERING || state == PState.OPENING)
    private fun bye(why: String) { if (play != null) Log.note(why + if (started) stops.text(since) else "") }
    /** Fuera de la app no queda nada abierto con el proveedor, tampoco si se estaba abriendo o reintentando. */
    fun park() { out = true; if (cast.on) return; if (play != null && !parked && state != PState.IDLE) { bye("Se suelta el vídeo"); savePoint(); parked = true; if (play?.mode != Mode.LIVE) resumeAt = position }; quiet(); halt() }
    fun unpark() { out = false; if (parked) { tries = 0; open() } }
    private fun quiet() { retry?.cancel(); watch?.cancel(); tick?.cancel() }
    fun stop() { bye("Cerrado"); savePoint(); quiet(); parked = false; if (cast.on) cast.halt(); play = null; halt(); exo?.clearMediaItems(); state = PState.IDLE; error = ""; cues = CueGroup.EMPTY_TIME_ZERO; tracks = Tracks.EMPTY; size = VideoSize.UNKNOWN }
    private fun free() { session?.release(); session = null; exo?.release(); exo = null; player = null }
    fun release() { stop(); cast.leave(true); free() }

    /* ---- Pistas ---- */
    fun list(type: Int): List<Track> = tracks.groups.filter { it.type == type }.flatMap { g ->
        (0 until g.length).filter { g.isTrackSupported(it) }.map { i ->
            val f = g.getTrackFormat(i)
            Track(langName(f.language).ifEmpty { f.label.orEmpty() }, listOf(codec(f), if (f.channelCount > 2) "${f.channelCount} canales" else "").filter { it.isNotEmpty() && type == C.TRACK_TYPE_AUDIO }.joinToString(", "), g.isTrackSelected(i), g, i)
        }
    }.let { l -> l.mapIndexed { i, t -> if (t.label.isEmpty()) t.copy(label = "Pista ${i + 1}") else t } }
    fun select(t: Track) { val e = exo ?: return; if (t.group.type == C.TRACK_TYPE_TEXT) subsOn = true
        e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().setTrackTypeDisabled(t.group.type, false).setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index)).build() }
    /** Punto exacto, para los subtítulos de internet: [position] solo se renueva dos veces por segundo. */
    fun exact(): Long = if (cast.on) position else exo?.currentPosition ?: position
    fun subsOff() { val e = exo ?: return; subsOn = false; cues = CueGroup.EMPTY_TIME_ZERO; e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build() }

    private fun rate(v: Format?) = (if (fps > 0) fps else v?.frameRate?.takeIf { it > 0 } ?: 0f).let { if (it > 0) fpsText(it) else if (state == PState.PLAYING) "midiendo fps…" else "" }
    /** Resolución y fotogramas, para poner junto al nombre del canal. */
    fun quality() = if (size.height <= 0) "" else listOf(if (size.height >= 2000) "4K" else "${size.height}p", rate(exo?.videoFormat)).filter { it.isNotEmpty() }.joinToString("  ·  ")
    /** Resumen de una línea para los mandos de la tele. */
    fun brief(): String { if (cast.on) return ""
        val v = exo?.videoFormat ?: return quality(); val a = exo?.audioFormat; val h = v.height
        return listOf(play?.via?.let { "Alternativa: ${it.ch.n}" }.orEmpty(), if (h >= 2000) "4K" else if (h > 0) "${h}p" else "", rate(v), codec(v), a?.let { codec(it) }.orEmpty(), when (a?.channelCount ?: 0) { 6, 8 -> "5.1"; 2 -> "Estéreo"; 1 -> "Mono"; else -> "" }).filter { it.isNotEmpty() }.joinToString("  ·  ")
    }

    /** Datos técnicos de lo que suena, para «Información de la emisión». */
    fun facts(): List<Pair<String, String>> {
        val p = play ?: return emptyList(); val e = exo; val v = e?.videoFormat; val a = e?.audioFormat; val u = p.urls[ui]
        val rate = DefaultBandwidthMeter.getSingletonInstance(ctx).bitrateEstimate
        return listOf(
            "Vídeo" to v?.let { "${it.width} × ${it.height}, ${codec(it)}" }.orEmpty(),
            "Fotogramas" to if (v == null) "" else rate(v),
            "Audio" to a?.let { listOf(codec(it), if (it.channelCount > 0) "${it.channelCount} canales" else "", langName(it.language)).filter { s -> s.isNotEmpty() }.joinToString(", ") }.orEmpty(),
            "Formato" to if (u.hls) "HLS" else u.url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "ts").uppercase().take(5),
            "Velocidad estimada" to String.format(java.util.Locale.GERMANY, "%.1f Mb/s", rate / 1e6),
            "Emisión alternativa" to p.via?.let { it.ch.n + if (it.list.id != p.list.id) " (${it.list.name})" else "" }.orEmpty(), "Cortes salvados" to if (saved > 0) "$saved" else "", "Último fallo" to if (code > 0) "HTTP $code" else "",
            "Conexión" to if ("://" in u.url && cast.route((p.via?.list ?: p.list).id) != null) "WireGuard" else "", "Servidor" to if (u.url.startsWith("http", true)) android.net.Uri.parse(u.url).host.orEmpty() else "Ninguno, es una descarga", "User-Agent" to p.ua,
        ).filter { it.second.isNotEmpty() }
    }
    /** Al registro: qué vídeo es. */
    private fun tech() { val v = exo?.videoFormat; val a = exo?.audioFormat; val n = list(C.TRACK_TYPE_AUDIO).size; val t = list(C.TRACK_TYPE_TEXT).size
        Log.note("Vídeo: " + listOf(v?.let { "${it.width} × ${it.height}, ${codec(it)}" } ?: "sin imagen", (if (fps > 0) fps else v?.frameRate ?: 0f).let { if (it > 0) fpsText(it) else "" }, a?.let { "audio ${codec(it)} ${it.channelCount} canales" } ?: "sin audio", if (n > 1) "$n pistas de audio" else "", if (t > 0) "$t de subtítulos" else "",
            String.format(java.util.Locale.GERMANY, "red a %.1f Mb/s", DefaultBandwidthMeter.getSingletonInstance(ctx).bitrateEstimate / 1e6)).filter { it.isNotEmpty() }.joinToString(", ")) }
    private fun codec(f: Format) = when (f.sampleMimeType) {
        MimeTypes.VIDEO_H264 -> "H.264"; MimeTypes.VIDEO_H265 -> "HEVC"; MimeTypes.VIDEO_AV1 -> "AV1"; MimeTypes.VIDEO_MPEG2 -> "MPEG-2"; MimeTypes.AUDIO_AAC -> "AAC"; MimeTypes.AUDIO_AC3 -> "Dolby Digital"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "Dolby Digital+"; MimeTypes.AUDIO_MPEG -> "MP3"; MimeTypes.AUDIO_MPEG_L2 -> "MP2"; else -> f.sampleMimeType?.substringAfter('/')?.uppercase().orEmpty()
    }

    /** Solo para capturas y pruebas: estado fijo sin motor de vídeo. */
    internal fun fake(p: Play, s: PState, pos: Long = 0, dur: Long = 0, err: String = "", rate: Float = 50f) { size = VideoSize(1920, 1080); fps = rate; play = p; state = s; position = pos; duration = dur; error = err }
}
