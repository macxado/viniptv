package es.macxado.viniptv.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.media3.common.C
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.delay

val ASPECTS = listOf("fit" to "Original", "zoom" to "Ampliar sin deformar", "fill" to "Llenar la pantalla")

/** Vídeo real. En la vista previa va en TextureView para poder recortar esquinas; a pantalla completa, en SurfaceView. */
@Composable fun VideoBox(m: AppModel, modifier: Modifier, full: Boolean) = BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
    val p = m.pb.player ?: return@BoxWithConstraints; val v = m.pb.size; val mode = if (full && !m.pipMode) m.pb.aspect ?: m.store.settings.aspect else "fit"
    val ar = if (v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 16 / 9f; val box = maxWidth / maxHeight
    val byWidth = if (mode == "zoom") ar < box else ar > box
    val s = when { mode == "fill" -> Modifier.fillMaxSize(); byWidth -> Modifier.requiredSize(maxWidth, maxWidth / ar); else -> Modifier.requiredSize(maxHeight * ar, maxHeight) }
    val sv = full || LocalTv.current       // en la tele, siempre SurfaceView: una sola superficie para vista previa y pantalla completa
    key(sv) { PlayerSurface(p, s.onGloballyPositioned { if (!m.pipMode) { val b = it.boundsInWindow(); m.videoAt = android.graphics.Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) } }, if (sv) SURFACE_TYPE_SURFACE_VIEW else SURFACE_TYPE_TEXTURE_VIEW) }
    if (!m.pb.shown) Box(Modifier.fillMaxSize().background(Color.Black))
    if (m.pb.subsOn) { val cues = m.pb.cues.cues; AndroidView({ SubtitleView(it).apply { setUserDefaultStyle(); setUserDefaultTextSize() } }, Modifier.fillMaxSize(), update = { it.setCues(cues) }) }
}

/** Estado del vídeo cuando no está sonando: carga, reintento o error con salida. */
@Composable fun StateNote(m: AppModel, modifier: Modifier = Modifier) {
    val s = m.pb.state
    Column(modifier.padding(24.dp).widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (s == PState.OPENING || s == PState.BUFFERING || s == PState.RETRY) LoadingIndicator(Modifier.size(52.dp), color = Color.White)
        if (s == PState.RETRY) Text("${m.pb.error}. Reintento ${m.pb.tries} de ${m.pb.maxTries - 1}", Modifier.padding(top = 8.dp), Color.White, style = type.bodyMedium, textAlign = TextAlign.Center)
        if (s == PState.ERROR) { Text(m.pb.error, color = Color.White, style = type.titleMedium, textAlign = TextAlign.Center); Spacer(Modifier.height(14.dp)); if (LocalTv.current) Text("Pulse OK para reintentar", color = Color.White.copy(alpha = .78f), style = type.bodyMedium) else Act("Reintentar") { m.pb.again() } }
    }
}

internal fun picture(m: AppModel) { val cur = m.pb.aspect ?: m.store.settings.aspect; m.sheet = Sheet("Imagen", ASPECTS.map { (k, n) -> Option(n, on = k == cur) { m.pb.aspect = k } }) }
@Composable fun PlayerScreen(m: AppModel) {
    val p = m.pb.play ?: return; val pb = m.pb; val live = p.mode == Mode.LIVE; val now = rememberNow()
    var hud by remember { mutableStateOf(true) }; var list by remember { mutableStateOf(false) }; var touch by remember { mutableIntStateOf(0) }; var scrub by remember { mutableStateOf<Float?>(null) }
    var gauge by remember { mutableStateOf<Triple<Boolean, Float, Long>?>(null) }; var jumped by remember { mutableIntStateOf(0) }
    val ctx = LocalContext.current; val act = ctx as? Activity
    LaunchedEffect(touch, hud, pb.state, scrub == null, m.sheet) { if (hud && pb.state == PState.PLAYING && scrub == null && m.sheet == null) { delay(4000); hud = false } }
    LaunchedEffect(p.name, p.vod?.id) { hud = true; touch++ }
    LaunchedEffect(gauge) { if (gauge != null) { delay(900); gauge = null } }
    LaunchedEffect(jumped) { if (jumped != 0) { delay(700); jumped = 0 } }
    fun poke() { touch++ }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LocalVideo.current(m, Modifier.fillMaxSize(), true)
        // Zona de gestos: un toque muestra los mandos, dos saltan, y deslizar por los lados cambia brillo y volumen.
        Box(Modifier.fillMaxSize().semantics { contentDescription = "Vídeo"; onClick("Mostrar u ocultar los mandos") { hud = !hud; true } }
            .pointerInput(live) { detectTapGestures(onDoubleTap = { o -> val dir = if (o.x > size.width / 2) 1 else -1; if (!live) { pb.skip(dir); jumped = dir } else hud = !hud }) { if (list) list = false else { hud = !hud; poke() } } }
            .pointerInput(act) {
                val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager; var vol = true; var v = 0f; val top = 48.dp.toPx(); var skip = false
                detectVerticalDragGestures({ o ->
                    skip = o.y < top || o.y > size.height - top; vol = o.x > size.width / 2
                    v = if (vol) am?.let { it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / it.getStreamMaxVolume(AudioManager.STREAM_MUSIC) } ?: 0f
                    else act?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: .5f
                }) { _, dy ->
                    if (!skip) { v = (v - dy / (size.height * .7f)).coerceIn(0f, 1f)
                        if (vol) am?.setStreamVolume(AudioManager.STREAM_MUSIC, (v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + .5f).toInt(), 0) else act?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = v.coerceAtLeast(.02f) } }
                        gauge = Triple(vol, v, System.nanoTime()) }
                }
            })
        gauge?.let { (vol, v, _) -> Row(Modifier.align(Alignment.TopCenter).topPadding().padding(top = 20.dp).float(CircleShape, null, dense = true).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(if (vol) Icons.AutoMirrored.Rounded.VolumeUp else Icons.Rounded.LightMode, if (vol) "Volumen" else "Brillo", Modifier.size(20.dp)); Meter(v, Modifier.width(140.dp), color.primary, 4.dp) } }
        if (jumped != 0) Text((if (jumped > 0) "+" else "−") + "${m.store.settings.seekStep} s", Modifier.align(if (jumped > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 72.dp), Color.White, style = type.headlineMediumEmphasized)

        AnimatedVisibility(hud && !list, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec())) { Hud(m, p, live, now, scrub, { scrub = it }, ::poke) { list = true } }
        if (pb.state == PState.ERROR || pb.state == PState.RETRY || !hud) StateNote(m, Modifier.align(Alignment.Center))
        AnimatedVisibility(list, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally(motion.defaultSpatialSpec()) { it } + fadeIn(motion.fastEffectsSpec()), exit = slideOutHorizontally(motion.defaultSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec())) { ZapList(m, now) { list = false } }
    }
}

@Composable private fun Hud(m: AppModel, p: Play, live: Boolean, now: Long, scrub: Float?, setScrub: (Float?) -> Unit, poke: () -> Unit, openList: () -> Unit) {
    val pb = m.pb; m.epg.version; val pr = p.prog ?: p.channel?.let { m.epg.at(it, now) }; val white = Color.White; val soft = white.copy(alpha = .78f)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(150.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(210.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .88f)))))
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Salir de pantalla completa", tint = white) { m.exitFull() }
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Line(p.vod?.title ?: pr?.title ?: p.name, type.titleLargeEmphasized, white)
                Line(when { p.vod != null -> p.vod.sub; p.mode == Mode.ARCHIVE -> "${p.name} · ${dayName(p.prog!!.start)} a las ${time(p.prog.start)}"; pr != null -> "${p.channel!!.num} · ${p.name}"; else -> "" }, type.bodyMedium, soft)
                val q = remember(pb.size, pb.state, pb.tracks, pb.fps) { pb.brief() }; if (q.isNotEmpty()) Line(q, type.bodySmall.copy(fontFeatureSettings = TNUM), soft, Modifier.padding(top = 2.dp))
            }
            Text(time(now), Modifier.padding(horizontal = 12.dp), soft, style = type.titleMedium.copy(fontFeatureSettings = TNUM))
        }
        if (pb.state != PState.ERROR && pb.state != PState.RETRY) Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
            if (live) RoundIcon(Icons.Rounded.SkipPrevious, "Canal anterior", size = 60.dp, tint = white) { poke(); m.step(-1) } else RoundIcon(Icons.Rounded.FastRewind, "Retroceder", size = 60.dp, tint = white) { poke(); pb.skip(-1) }
            PlayButton(pb.state) { poke(); pb.toggle() }
            if (live) RoundIcon(Icons.Rounded.SkipNext, "Canal siguiente", size = 60.dp, tint = white) { poke(); m.step(1) } else RoundIcon(Icons.Rounded.FastForward, "Avanzar", size = 60.dp, tint = white) { poke(); pb.skip(1) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 20.dp, vertical = 8.dp)) {
            val num = type.labelLarge.copy(fontFeatureSettings = TNUM)
            if (live) { if (pr != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Text(time(pr.start), color = soft, style = num); PlayingWave((now - pr.start).toFloat() / (pr.end - pr.start), pb.state == PState.PLAYING, Modifier.weight(1f)); Text(time(pr.end), color = soft, style = num) }
            } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                val d = pb.duration.coerceAtLeast(1); val t = scrub?.let { (it * d).toLong() } ?: pb.position
                Text(clock(t), color = white, style = num)
                Slider((t.toFloat() / d).coerceIn(0f, 1f), { setScrub(it) }, Modifier.weight(1f).semantics { contentDescription = "Posición" }, onValueChangeFinished = { scrub?.let { pb.seek((it * d).toLong()) }; setScrub(null); poke() },
                    colors = SliderDefaults.colors(thumbColor = white, activeTrackColor = white, inactiveTrackColor = white.copy(alpha = .28f)))
                Text(clock(pb.duration), color = soft, style = num)
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (live && pb.lagging) FilledTonalButton({ pb.toLive() }, shapes = ButtonDefaults.shapes()) { Text("Volver al directo") }
                else if (live && pr != null && m.src.canArchive(p.channel!!, pr)) TextButton({ m.playArchive(p.channel, pr) }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Replay, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Desde el principio", color = white) }
                p.vod?.next?.let { n -> TextButton({ m.nextEpisode() }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.SkipNext, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Siguiente, E${n.e}", color = white) } }
                Spacer(Modifier.weight(1f))
                if (p.channel != null) RoundIcon(Icons.AutoMirrored.Rounded.ViewList, "Lista de canales", tint = white) { openList() }
                RoundIcon(Icons.Rounded.GraphicEq, "Audio", tint = white) { tracks(m, C.TRACK_TYPE_AUDIO) }
                RoundIcon(if (pb.subsOn) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff, "Subtítulos", tint = white) { tracks(m, C.TRACK_TYPE_TEXT) }
                if (live) RoundIcon(Icons.Rounded.SwapHoriz, "Emisiones alternativas", tint = white) { m.chooseCopy() }
                RoundIcon(Icons.Rounded.AspectRatio, "Imagen", tint = white) { picture(m) }
                RoundIcon(Icons.Rounded.Info, "Información de la emisión", tint = white) { m.sheet = Sheet("Información de la emisión", facts = pb.facts(), sub = p.name) }
            }
        }
    }
}
internal fun tracks(m: AppModel, k: Int) {
    val l = m.pb.list(k); val audio = k == C.TRACK_TYPE_AUDIO
    if (l.isEmpty()) return m.say(if (audio) "Esta emisión no informa de pistas de audio" else "Esta emisión no tiene subtítulos")
    val o = l.map { t -> Option(t.label, t.info, t.on && (audio || m.pb.subsOn)) { m.pb.select(t) } }
    m.sheet = Sheet(if (audio) "Audio" else "Subtítulos", if (audio) o else listOf(Option("Desactivados", on = !m.pb.subsOn) { m.pb.subsOff() }) + o)
}

/** El gesto principal: círculo cuando espera, cuadrado redondeado mientras suena. */
@Composable private fun PlayButton(s: PState, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val on = s == PState.PLAYING || s == PState.BUFFERING || s == PState.OPENING
    val r by animateDpAsState(if (down) 18.dp else if (on) 28.dp else 44.dp, motion.fastSpatialSpec(), label = "forma"); val w by animateDpAsState(if (down) 96.dp else 88.dp, motion.fastSpatialSpec(), label = "ancho")
    Surface(click, Modifier.size(w, 88.dp), shape = RoundedCornerShape(r.coerceAtLeast(0.dp)), color = color.primary, contentColor = color.onPrimary, interactionSource = src) {
        Box(contentAlignment = Alignment.Center) { if (s == PState.OPENING || s == PState.BUFFERING) LoadingIndicator(Modifier.size(48.dp), color = color.onPrimary) else Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) "Pausar" else "Reanudar", Modifier.size(44.dp)) }
    }
}

@Composable private fun ZapList(m: AppModel, now: Long, close: () -> Unit) {
    val cur = m.pb.play?.channel?.k; val l = remember(m.gid, m.src.live) { m.zap.ifEmpty { m.src.channels(Source.ALL) } }; val i = l.indexOfFirst { it.k == cur }; val st = rememberLazyListState((i - 1).coerceAtLeast(0))
    Surface(Modifier.fillMaxHeight().width(380.dp).float(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp), null, dense = true), color = Color.Transparent, contentColor = color.onSurface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Line(m.src.groups.firstOrNull { it.id == m.gid }?.n ?: when (m.gid) { Source.FAV -> "Favoritos"; Source.RECENT -> "Recientes"; else -> "Todos los canales" }, type.titleLargeEmphasized, modifier = Modifier.weight(1f)); RoundIcon(Icons.Rounded.Close, "Cerrar lista") { close() } }
            LazyColumn(Modifier.fillMaxSize(), st) { items(l, { it.k }) { c ->
                LaunchedEffect(c.k) { m.epg.want(c) }; m.epg.version; val p = m.epg.at(c, now)
                ItemRow(on = c.k == cur, click = { m.tune(c); close() }) { ChannelLogo(c.l, c.n, Modifier.size(44.dp)); Column(Modifier.weight(1f)) { Line(c.n, type.titleSmallEmphasized); if (p != null) Line(p.title, type.bodySmall, color.onSurfaceVariant) }; if (c.k == cur) Box(Modifier.size(8.dp).background(brand.now, CircleShape)) }
            } }
        }
    }
}
