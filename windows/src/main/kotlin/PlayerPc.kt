package es.macxado.viniptv.sys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.*
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.*
import kotlinx.coroutines.delay
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

private val SMOOTH = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
/** El vídeo: dibuja el último fotograma de mpv en el hueco. Solo se repinta esto, no se recompone nada. */
@Composable fun VideoBox(m: AppModel, modifier: Modifier, full: Boolean) {
    val pb = m.pb; val mode = if (full && !m.pipMode) pb.aspect ?: m.store.settings.aspect else "fit"
    Canvas(modifier.clip(androidx.compose.ui.graphics.RectangleShape).background(Color.Black)) {
        pb.view(size.width.toInt(), size.height.toInt()); val f = pb.frame; val v = pb.size; if (f == null || !pb.shown || v.height <= 0 || f.isClosed) return@Canvas
        val ar = v.width.toFloat() / v.height; val box = size.width / size.height
        val (w, h) = when { mode == "fill" -> size.width to size.height; (mode == "zoom") == (ar < box) -> size.width to size.width / ar; else -> size.height * ar to size.height }
        drawIntoCanvas { it.nativeCanvas.drawImageRect(f, Rect.makeWH(f.width.toFloat(), f.height.toFloat()), Rect.makeXYWH((size.width - w) / 2, (size.height - h) / 2, w, h), SMOOTH, null, true) }
    }
}

private val NoPointer by lazy { PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "nada")) }
/** Lo que el teclado pide al reproductor; lo recoge la pantalla para enseñar los mandos. */
class PlayerKeys { var poke by mutableIntStateOf(0); var list by mutableStateOf(false); var loud by mutableIntStateOf(0) }
val playerKeys = PlayerKeys()

/** Teclas del reproductor en la interfaz de escritorio. */
fun playerKey(m: AppModel, e: KeyEvent): Boolean {
    val pb = m.pb; val p = pb.play ?: return false; if (e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false; val live = p.mode == Mode.LIVE; val k = playerKeys
    fun loud(d: Float) { pb.loud(pb.volume + d); k.loud++ }
    when (e.key) {
        Key.Spacebar, Key.K, Key.MediaPlayPause -> if (!Keys.again) pb.toggle()
        Key.DirectionLeft -> if (live) m.step(-1) else pb.skip(-1); Key.DirectionRight -> if (live) m.step(1) else pb.skip(1)
        Key.PageUp, Key.MediaNext -> if (p.channel != null) m.step(1) else m.nextEpisode(); Key.PageDown, Key.MediaPrevious -> if (p.channel != null) m.step(-1)
        Key.DirectionUp -> loud(.05f); Key.DirectionDown -> loud(-.05f); Key.M -> { pb.hush(); k.loud++ }
        Key.F, Key.Enter -> if (!Keys.again) m.host.fill(!m.host.filled); Key.P -> if (!pb.cast.on) m.pipMode = true; Key.C -> m.castMenu()
        Key.L -> if (p.channel != null) k.list = !k.list; Key.A -> if (!pb.cast.on) tracks(m, AUDIO); Key.S -> if (!pb.cast.on) tracks(m, TEXT); Key.I -> info(m)
        else -> return false
    }
    k.poke++; return true
}
private fun info(m: AppModel) { m.sheet = Sheet("Información de la emisión", facts = m.pb.facts(), sub = m.pb.play?.name.orEmpty()) }

@Composable fun PlayerScreen(m: AppModel) {
    val p = m.pb.play ?: return; val pb = m.pb; val live = p.mode == Mode.LIVE; val now = rememberNow(); val keys = playerKeys
    var hud by remember { mutableStateOf(true) }; var touch by remember { mutableIntStateOf(0) }; var scrub by remember { mutableStateOf<Float?>(null) }; var over by remember { mutableStateOf(false) }; var gauge by remember { mutableStateOf(false) }
    fun poke() { hud = true; touch++ }
    DisposableEffect(Unit) { onDispose { keys.list = false } }
    LaunchedEffect(touch, hud, pb.state, scrub == null, m.sheet, over) { if (hud && !pb.cast.on && pb.state == PState.PLAYING && scrub == null && m.sheet == null && !over) { delay(2800); hud = false } }
    LaunchedEffect(p.name, p.vod?.id) { poke() }; val k0 = remember { keys.poke }; LaunchedEffect(keys.poke) { if (keys.poke != k0) poke() }
    val l0 = remember { keys.loud }; LaunchedEffect(keys.loud) { if (keys.loud != l0) { gauge = true; delay(1100); gauge = false } }
    Box(Modifier.fillMaxSize().background(Color.Black).pointerHoverIcon(if (hud || keys.list) PointerIcon.Default else NoPointer, true)
        .pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); when (e.type) { PointerEventType.Move, PointerEventType.Press -> poke(); PointerEventType.Exit -> if (scrub == null) touch++ } } } }) {
        LocalVideo.current(m, Modifier.fillMaxSize(), true)
        // Un clic quita o pone los mandos; dos, la pantalla completa; la rueda, el volumen.
        Box(Modifier.fillMaxSize().semantics { contentDescription = "Vídeo"; onClick("Pausar o reanudar") { pb.toggle(); true } }.menu { info(m) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { pb.loud(pb.volume - e.changes.first().scrollDelta.y * .05f); keys.loud++ } } } }
            .pointerInput(live) { detectTapGestures(onDoubleTap = { m.host.fill(!m.host.filled) }) { if (keys.list) keys.list = false else if (!live) pb.toggle() } })
        AnimatedVisibility(gauge && !hud, Modifier.align(Alignment.TopCenter), enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec())) { Row(Modifier.padding(top = 28.dp).float(CircleShape, null, dense = true).padding(horizontal = 18.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(loudIcon(pb), "Volumen", Modifier.size(20.dp)); Meter(if (pb.mute) 0f else pb.volume, Modifier.width(140.dp), color.primary, 4.dp) } }
        AnimatedVisibility((hud || pb.cast.on) && !keys.list, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec())) { Hud(m, p, live, now, scrub, { scrub = it }, { over = it }, ::poke) }
        if (pb.state != PState.PLAYING && pb.state != PState.PAUSED) StateNote(m, Modifier.align(Alignment.Center))
        AnimatedVisibility(keys.list, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally(motion.defaultSpatialSpec()) { it } + fadeIn(motion.fastEffectsSpec()), exit = slideOutHorizontally(motion.defaultSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec())) { ZapList(m, now) { keys.list = false } }
        if (keys.list) OnBack { keys.list = false }
    }
}
private fun loudIcon(pb: Playback) = if (pb.mute || pb.volume == 0f) Icons.AutoMirrored.Rounded.VolumeOff else if (pb.volume < .5f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp

@Composable private fun Hud(m: AppModel, p: Play, live: Boolean, now: Long, scrub: Float?, setScrub: (Float?) -> Unit, over: (Boolean) -> Unit, poke: () -> Unit) {
    val pb = m.pb; m.epg.version; val pr = p.prog ?: p.channel?.let { m.epg.at(it, now) }; val white = Color.White; val soft = white.copy(alpha = .78f); val num = type.labelLarge.copy(fontFeatureSettings = TNUM)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .72f), Color.Transparent))))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(230.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .86f)))))
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = white) { m.exitFull() }; Spacer(Modifier.weight(1f))
            val q = remember(pb.size, pb.state, pb.tracks, pb.fps) { pb.brief() }; if (q.isNotEmpty()) Line(q, type.bodySmall.copy(fontFeatureSettings = TNUM), soft)
            Text(time(now), Modifier.padding(horizontal = 14.dp), soft, style = type.titleMedium.copy(fontFeatureSettings = TNUM))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().pointerInput(Unit) { awaitPointerEventScope { while (true) when (awaitPointerEvent(PointerEventPass.Initial).type) { PointerEventType.Enter -> over(true); PointerEventType.Exit -> over(false) } } }.padding(start = 24.dp, end = 24.dp, bottom = 14.dp)) {
            Line(when { p.vod != null -> p.vod.sub; p.mode == Mode.ARCHIVE -> "${p.name} · ${dayName(p.prog!!.start)} a las ${time(p.prog.start)}"; pr != null -> p.name; else -> "" }, type.bodyMedium, soft)
            Line(p.vod?.title ?: pr?.title ?: p.name, type.headlineSmallEmphasized, white, Modifier.padding(top = 2.dp, bottom = 6.dp))
            if (live) { if (pr != null) Row(Modifier.fillMaxWidth().height(32.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Text(time(pr.start), color = soft, style = num); PlayingWave((now - pr.start).toFloat() / (pr.end - pr.start), pb.state == PState.PLAYING, Modifier.weight(1f)); Text(time(pr.end), color = soft, style = num) }
            } else Row(Modifier.fillMaxWidth().height(32.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                val d = pb.duration.coerceAtLeast(1); val t = scrub?.let { (it * d).toLong() } ?: pb.position; Text(clock(t), color = white, style = num)
                Rule((t.toFloat() / d).coerceIn(0f, 1f), "Posición", Modifier.weight(1f), { clock((it * d).toLong()) }, { setScrub(null); pb.seek((it * d).toLong()); poke() }) { setScrub(it) }
                Text(clock(pb.duration), color = soft, style = num)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) { val roomy = maxWidth > 1040.dp; Row(verticalAlignment = Alignment.CenterVertically) {
                val on = pb.state == PState.PLAYING || pb.state == PState.BUFFERING || pb.state == PState.OPENING
                FilledIconButton({ pb.toggle() }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(56.dp)) { Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) "Pausar" else "Reanudar", Modifier.size(30.dp)) }
                Spacer(Modifier.width(8.dp))
                if (p.channel != null && live) { RoundIcon(Icons.Rounded.SkipPrevious, "Canal anterior", tint = white) { m.step(-1) }; RoundIcon(Icons.Rounded.SkipNext, "Canal siguiente", tint = white) { m.step(1) } }
                else { RoundIcon(Icons.Rounded.FastRewind, "Retroceder", tint = white) { pb.skip(-1) }; RoundIcon(Icons.Rounded.FastForward, "Avanzar", tint = white) { pb.skip(1) } }
                RoundIcon(loudIcon(pb), if (pb.mute) "Activar el sonido" else "Silenciar", tint = white) { pb.hush() }
                if (this@BoxWithConstraints.maxWidth > 600.dp) Rule(if (pb.mute) 0f else pb.volume, "Volumen", Modifier.width(if (roomy) 104.dp else 72.dp)) { pb.loud(it) }
                Spacer(Modifier.width(8.dp))
                if (roomy) { if (live && pb.lagging) FilledTonalButton({ pb.toLive() }, shapes = ButtonDefaults.shapes()) { Text("Volver al directo") }
                    else if (live && pr != null && m.src.canArchive(p.channel!!, pr)) TextButton({ m.playArchive(p.channel, pr) }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.Replay, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Desde el principio", color = white) }
                    if (p.mode == Mode.ARCHIVE) { TextButton({ m.nextProgramme() }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.SkipNext, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Siguiente", color = white) }; TextButton({ m.tune(p.channel!!) }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.LiveTv, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Directo", color = white) } }
                    p.vod?.next?.let { n -> TextButton({ m.nextEpisode() }, shapes = ButtonDefaults.shapes()) { Icon(Icons.Rounded.SkipNext, null, tint = white); Spacer(Modifier.width(8.dp)); Text("Siguiente, E${n.e}", color = white) } } }
                Spacer(Modifier.weight(1f))
                if (roomy && (p.channel?.a ?: 0) > 0) RoundIcon(Icons.Rounded.EventRepeat, "Programas anteriores", tint = white) { m.showArchive(p.channel!!) }
                if (p.channel != null) RoundIcon(Icons.AutoMirrored.Rounded.ViewList, "Lista de canales", tint = white) { playerKeys.list = true }
                if (!pb.cast.on) RoundIcon(Icons.Rounded.GraphicEq, "Audio", tint = white) { tracks(m, AUDIO) }
                if (!pb.cast.on) RoundIcon(if (pb.subsOn || m.subOn) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff, "Subtítulos", tint = white) { tracks(m, TEXT) }
                if (roomy && live) RoundIcon(Icons.Rounded.SwapHoriz, "Emisiones alternativas", tint = white) { m.chooseCopy() }
                CastButton(m, white)
                if (roomy) { RoundIcon(Icons.Rounded.Bedtime, if (m.nap == null) "Temporizador" else "Temporizador: ${m.napText().lowercase()}", tint = if (m.nap == null) white else color.primary) { m.chooseNap() }
                    if (!pb.cast.on) RoundIcon(Icons.Rounded.AspectRatio, "Imagen", tint = white) { picture(m) }; RoundIcon(Icons.Rounded.Info, "Información de la emisión", tint = white) { info(m) } }
                // En una ventana estrecha no cabe todo: a la vista queda lo que más se usa
                else RoundIcon(Icons.Rounded.MoreHoriz, "Más opciones", tint = white) { m.sheet = Sheet("Más opciones", buildList {
                    if (live && pb.lagging) add(Option("Volver al directo", icon = Icons.Rounded.LiveTv) { pb.toLive() }) else if (live && pr != null && m.src.canArchive(p.channel!!, pr)) add(Option("Desde el principio", icon = Icons.Rounded.Replay) { m.playArchive(p.channel, pr) })
                    if (p.mode == Mode.ARCHIVE) { add(Option("Programa siguiente", icon = Icons.Rounded.SkipNext) { m.nextProgramme() }); add(Option("Directo", icon = Icons.Rounded.LiveTv) { m.tune(p.channel!!) }) }
                    p.vod?.next?.let { n -> add(Option("Episodio siguiente", "E${n.e}", icon = Icons.Rounded.SkipNext) { m.nextEpisode() }) }
                    if ((p.channel?.a ?: 0) > 0) add(Option("Programas anteriores", m.daysText(p.channel!!), icon = Icons.Rounded.EventRepeat) { m.showArchive(p.channel) })
                    if (live) add(Option("Emisiones alternativas", if (p.via != null) "En uso" else "", icon = Icons.Rounded.SwapHoriz) { m.chooseCopy() })
                    add(Option("Temporizador", m.napText(), icon = Icons.Rounded.Bedtime) { m.chooseNap() })
                    if (!pb.cast.on) add(Option("Imagen", ASPECTS.first { it.first == (pb.aspect ?: m.store.settings.aspect) }.second, icon = Icons.Rounded.AspectRatio) { picture(m) })
                    add(Option("Información de la emisión", icon = Icons.Rounded.Info) { info(m) }) }) }
                if (!pb.cast.on) RoundIcon(Icons.Rounded.PictureInPictureAlt, "Ventana flotante", tint = white) { m.pipMode = true }
                RoundIcon(if (m.host.filled) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (m.host.filled) "Salir de pantalla completa" else "Pantalla completa", tint = white) { m.host.fill(!m.host.filled) }
            } }
        }
    }
}

/** Regleta fina de escritorio: se arrastra o se pulsa en cualquier punto. [tip] dice el valor bajo el puntero y [done] llega al soltar. */
@Composable private fun Rule(v: Float, name: String, modifier: Modifier, tip: ((Float) -> String)? = null, done: (Float) -> Unit = {}, put: (Float) -> Unit) {
    var near by remember { mutableStateOf<Float?>(null) }; var held by remember { mutableStateOf(false) }; val set by rememberUpdatedState(put); val end by rememberUpdatedState(done); val k by animateFloatAsState(if (held || near != null) 1f else 0f, motion.fastEffectsSpec(), label = "regleta"); val w = Color.White
    BoxWithConstraints(modifier.height(32.dp).semantics { contentDescription = name; progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f); setProgress { set(it); end(it); true } }.pointerInput(Unit) { awaitPointerEventScope { var last = 0f; while (true) { val e = awaitPointerEvent(); val c = e.changes.first(); val f = (c.position.x / size.width).coerceIn(0f, 1f)
        when (e.type) { PointerEventType.Enter -> near = f; PointerEventType.Exit -> if (!held) near = null; PointerEventType.Press -> if (e.button == PointerButton.Primary) { held = true; last = f; set(f); c.consume() }; PointerEventType.Move -> { near = f; if (held) { last = f; set(f); c.consume() } }; PointerEventType.Release -> if (held) { held = false; end(last); if (c.position.x !in 0f..size.width.toFloat()) near = null; c.consume() } } } } }) {
        Canvas(Modifier.fillMaxSize()) { val h = (4 + 2 * k).dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2); drawRoundRect(w.copy(alpha = .28f), Offset(0f, y), Size(size.width, h), r); drawRoundRect(w, Offset(0f, y), Size(size.width * v, h), r); drawCircle(w, (5 + 3 * k).dp.toPx(), Offset(size.width * v, size.height / 2)) }
        val n = near; if (tip != null && n != null) Text(tip(n), Modifier.offset(x = (maxWidth * n - 28.dp).coerceIn(0.dp, (maxWidth - 56.dp).coerceAtLeast(0.dp)), y = (-22).dp).background(Color.Black.copy(alpha = .8f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.dp), w, style = type.labelMedium.copy(fontFeatureSettings = TNUM), maxLines = 1, softWrap = false)
    }
}

/** Panel único de escritorio: elegir, confirmar, detalles del programa y datos técnicos. Va centrado, dentro de la misma ventana. Mientras está abierto, el teclado no sale de él: Intro no puede actuar en lo de detrás. */
@Composable fun SheetHost(s: Sheet?, video: Boolean = false, close: () -> Unit) {
    var last by remember { mutableStateOf<Sheet?>(null) }; val see = remember { MutableTransitionState(false) }; if (s != null) last = s; see.targetState = s != null
    if (s == null && see.isIdle && !see.currentState) { last = null; return }; val x = last ?: return
    if (s != null) OnBack { close() }
    AnimatedVisibility(see, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.fastEffectsSpec())) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (brand.dark) .42f else .22f)).pointerInput(Unit) { detectTapGestures { close() } }, Alignment.Center) {
            val sh = RoundedCornerShape(28.dp); val glass = canBlur(); val foco = remember { androidx.compose.ui.focus.FocusRequester() }; val fm = androidx.compose.ui.platform.LocalFocusManager.current; val open by rememberUpdatedState(s != null)
            // El foco va al panel, no a la primera opción: abrirlo con el ratón y pulsar Intro no elige nada. Las flechas y el tabulador entran en la lista.
            LaunchedEffect(x) { runCatching { foco.requestFocus() } }
            val keys = Modifier.onPreviewKeyEvent { e -> if (e.key != Key.DirectionDown && e.key != Key.DirectionUp) false else { if (e.type == KeyEventType.KeyDown) fm.moveFocus(if (e.key == Key.DirectionDown) androidx.compose.ui.focus.FocusDirection.Next else androidx.compose.ui.focus.FocusDirection.Previous); true } }
                .focusProperties { onExit = { if (open) cancelFocusChange() } }.focusGroup().focusRequester(foco).focusable()
            Surface(Modifier.padding(24.dp).widthIn(max = if (x.body.length > 240 || x.facts.isNotEmpty()) 560.dp else 460.dp).animateEnterExit(scaleIn(motion.fastSpatialSpec(), .94f), scaleOut(motion.fastEffectsSpec(), .97f)).pointerInput(Unit) { detectTapGestures {} }.then(keys).pane(sh) { if (video) .86f else if (glass) .72f else .97f }, color = Color.Transparent, contentColor = color.onSurface) {
                key(x) { Box(Modifier.padding(top = 22.dp)) { SheetBody(x, close) } } }
        }
    }
}
