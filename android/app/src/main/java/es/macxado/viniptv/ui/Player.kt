package es.macxado.viniptv.ui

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.delay

val ASPECTS = listOf("fit" to "Original", "zoom" to "Ampliar sin deformar", "fill" to "Llenar la pantalla")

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
internal fun tracks(m: AppModel, k: Int) {
    val l = m.pb.list(k); val audio = k == AUDIO
    if (l.isEmpty()) return m.say(if (audio) "Esta emisión no informa de pistas de audio" else "Esta emisión no tiene subtítulos")
    val o = l.map { t -> Option(t.label, t.info, t.on && (audio || m.pb.subsOn)) { m.pb.select(t) } }
    m.sheet = Sheet(if (audio) "Audio" else "Subtítulos", if (audio) o else listOf(Option("Desactivados", on = !m.pb.subsOn) { m.pb.subsOff() }) + o)
}

/** El gesto principal: círculo cuando espera, cuadrado redondeado mientras suena. */
@Composable internal fun PlayButton(s: PState, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val on = s == PState.PLAYING || s == PState.BUFFERING || s == PState.OPENING
    val r by animateDpAsState(if (down) 18.dp else if (on) 28.dp else 44.dp, motion.fastSpatialSpec(), label = "forma"); val w by animateDpAsState(if (down) 96.dp else 88.dp, motion.fastSpatialSpec(), label = "ancho")
    Surface(click, Modifier.size(w, 88.dp), shape = RoundedCornerShape(r.coerceAtLeast(0.dp)), color = color.primary, contentColor = color.onPrimary, interactionSource = src) {
        Box(contentAlignment = Alignment.Center) { if (s == PState.OPENING || s == PState.BUFFERING) LoadingIndicator(Modifier.size(48.dp), color = color.onPrimary) else Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) "Pausar" else "Reanudar", Modifier.size(44.dp)) }
    }
}

@Composable internal fun ZapList(m: AppModel, now: Long, close: () -> Unit) {
    val cur = m.pb.play?.channel?.k; val l = remember(m.gid, m.src.live) { m.zap.ifEmpty { m.src.channels(Source.ALL) } }; val i = l.indexOfFirst { it.k == cur }; val st = rememberLazyListState((i - 1).coerceAtLeast(0))
    Surface(Modifier.fillMaxHeight().width(380.dp).float(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp), null, dense = true), color = Color.Transparent, contentColor = color.onSurface) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Line(m.src.groups.firstOrNull { it.id == m.gid }?.n ?: when (m.gid) { Source.FAV -> "Favoritos"; Source.RECENT -> "Recientes"; Source.PAST -> "TV a la carta"; else -> "Todos los canales" }, type.titleLargeEmphasized, modifier = Modifier.weight(1f)); RoundIcon(Icons.Rounded.Close, "Cerrar lista") { close() } }
            LazyColumn(Modifier.fillMaxSize(), st) { items(l, { it.k }) { c ->
                LaunchedEffect(c.k) { m.epg.want(c) }; m.epg.version; val p = m.epg.at(c, now)
                ItemRow(on = c.k == cur, click = { m.tune(c); close() }) { ChannelLogo(c.l, c.n, Modifier.size(44.dp)); Column(Modifier.weight(1f)) { Line(c.n, type.titleSmallEmphasized); if (p != null) Line(p.title, type.bodySmall, color.onSurfaceVariant) }; if (c.k == cur) Box(Modifier.size(8.dp).background(brand.now, CircleShape)) }
            } }
        }
    }
}
