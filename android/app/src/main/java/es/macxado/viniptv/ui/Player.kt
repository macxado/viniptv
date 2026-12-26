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
/** [sel]: en el reproductor de la TV, el botón elegido con el mando. */
@Composable fun StateNote(m: AppModel, modifier: Modifier = Modifier, sel: Int = -1) { val live = m.pb.play?.mode == Mode.LIVE
    val s = m.pb.state
    Column(modifier.padding(24.dp).widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (s == PState.OPENING || s == PState.BUFFERING || s == PState.RETRY) LoadingIndicator(Modifier.size(52.dp), color = Color.White)
        if (s == PState.RETRY) Text("${m.pb.error}. Reintento ${m.pb.tries} de ${m.pb.maxTries - 1}", Modifier.padding(top = 8.dp), Color.White, style = type.bodyMedium, textAlign = TextAlign.Center)
        if (s == PState.ERROR) { Text(m.pb.error, color = Color.White, style = type.titleMedium, textAlign = TextAlign.Center); Spacer(Modifier.height(14.dp)); if (LocalTv.current && sel < 0) Text("Pulsa OK para reintentar", color = Color.White.copy(alpha = .78f), style = type.bodyMedium)
            else if (LocalTv.current) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOfNotNull("Reintentar", if (live) "Probar otra emisión" else null).forEachIndexed { i, t -> val on = i == sel
                Text(t, Modifier.clip(CircleShape).background(if (on) color.primary else Color.White.copy(alpha = .16f)).padding(horizontal = 22.dp, vertical = 11.dp), if (on) color.onPrimary else Color.White, style = type.titleSmallEmphasized) } }
            else androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) { Act("Reintentar") { m.pb.again() }; if (live) Act("Probar otra emisión", soft = true) { m.chooseCopy() } } }
    }
}

/** Queda un minuto para que el temporizador pare la reproducción. */
@Composable fun NapNote(m: AppModel, modifier: Modifier) { if (!m.napSoon) return; val tv = LocalTv.current
    Row(modifier.padding(20.dp).clip(MaterialTheme.shapes.large).background(color.inverseSurface).padding(start = 20.dp, end = if (tv) 20.dp else 8.dp, top = if (tv) 14.dp else 6.dp, bottom = if (tv) 14.dp else 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Text(if (tv && m.full) "La reproducción se parará en 1 minuto. Pulsa OK para seguir viendo" else "La reproducción se parará en 1 minuto", Modifier.weight(1f, false), color.inverseOnSurface, style = type.bodyMediumEmphasized)
        if (!tv) TextButton({ m.stayAwake() }) { Text("Seguir viendo", color = color.inversePrimary) } } }

internal fun picture(m: AppModel) { val cur = m.pb.aspect ?: m.store.settings.aspect; m.sheet = Sheet("Imagen", ASPECTS.map { (k, n) -> Option(n, on = k == cur, art = { Sample(k) }) { m.pb.aspect = k } }) }
internal fun tracks(m: AppModel, k: Int) {
    val l = m.pb.list(k); val audio = k == AUDIO; val net = !audio && m.extra.osub && m.pb.play?.vod != null
    if (l.isEmpty() && !net) return m.say(if (audio) "Esta emisión no informa de pistas de audio" else "Esta emisión no tiene subtítulos")
    val own = m.netSub?.takeIf { m.subOn }
    val o = l.map { t -> Option(t.label, t.info, t.on && (audio || m.pb.subsOn && own == null)) { if (!audio) m.netSub = null; m.pb.select(t) } }
    m.sheet = Sheet(if (audio) "Audio" else "Subtítulos", if (audio) o else listOf(Option("Desactivados", on = !m.pb.subsOn && own == null) { m.netSub = null; m.pb.subsOff() }) + o +
        (if (own != null) listOf(Option(langName(own.hit.lang).ifEmpty { own.hit.lang }, "De internet", true) {}, Option("Ajustar el tiempo", secs(own.shift), icon = Icons.Rounded.Timer) { shiftSub(m, own) }) else emptyList()) + (if (net) listOf(Option(if (own != null) "Buscar otros en internet" else "Buscar en internet", icon = Icons.Rounded.Search) { m.findSubs() }) else emptyList()))
}

private fun secs(ms: Long) = if (ms == 0L) "En hora" else (if (ms > 0) "+" else "−") + rating(kotlin.math.abs(ms) / 1000f) + " s"
/** Se queda abierto para ir probando. */
private fun shiftSub(m: AppModel, s: NetSub) { fun go(d: Long) { s.shift += d; m.later { kotlinx.coroutines.delay(30); shiftSub(m, s) } }
    m.sheet = Sheet("Ajustar el tiempo", listOf(Option("Salen antes de tiempo", "+0,5 s", icon = Icons.Rounded.Add) { go(500) }, Option("Salen tarde", "−0,5 s", icon = Icons.Rounded.Remove) { go(-500) }, Option("Volver al original", icon = Icons.Rounded.RestartAlt) { s.shift = 0 }, Option("Listo", main = true)), "Ahora: " + secs(s.shift)) }

/** Subtítulos de internet sobre el vídeo, a la medida de la ventana. */
@Composable fun SubText(m: AppModel, modifier: Modifier) { val s = m.netSub?.takeIf { m.subOn } ?: return; var t by remember(s) { mutableStateOf("") }
    LaunchedEffect(s) { while (true) { t = s.at(m.pb.exact()); kotlinx.coroutines.delay(100) } }
    if (t.isEmpty()) return
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
        Text(t, Modifier.padding(horizontal = maxWidth * .08f, vertical = maxHeight * .06f), Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = subStyle(maxWidth, maxHeight, m.store.settings.subSize)) } }

/** El gesto principal: círculo cuando espera, cuadrado redondeado mientras suena. */
@Composable internal fun PlayButton(s: PState, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val on = s == PState.PLAYING || s == PState.BUFFERING || s == PState.OPENING
    val r by animateDpAsState(if (down) 18.dp else if (on) 28.dp else 44.dp, motion.fastSpatialSpec(), label = "forma"); val w by animateDpAsState(if (down) 96.dp else 88.dp, motion.fastSpatialSpec(), label = "ancho")
    Surface(click, Modifier.size(w, 88.dp), shape = RoundedCornerShape(r.coerceAtLeast(0.dp)), color = color.primary, contentColor = color.onPrimary, interactionSource = src) {
        Box(contentAlignment = Alignment.Center) { if (s == PState.OPENING || s == PState.BUFFERING) LoadingIndicator(Modifier.size(48.dp), color = color.onPrimary) else Icon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) "Pausar" else "Reanudar", Modifier.size(44.dp)) }
    }
}

@Composable internal fun ZapList(m: AppModel, now: Long, close: () -> Unit) {
    val cur = m.pb.play?.channel?.k; val l = remember(m.gid, m.src.live, m.src.view) { m.zap.ifEmpty { m.src.channels(Source.ALL) } }; val i = l.indexOfFirst { it.k == cur }; val st = rememberLazyListState((i - 1).coerceAtLeast(0))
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
