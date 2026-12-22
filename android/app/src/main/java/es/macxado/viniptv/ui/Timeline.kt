package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.data.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val HALF = 1_800_000L
private val LEFT = 76.dp; private val ROW = 72.dp

/** Posición horizontal común a todas las filas, en píxeles desde [from]. Solo se lee al colocar y dibujar. */
private class Track(val from: Long, val to: Long, val pxMs: Float) {
    var x by mutableFloatStateOf(0f); var width by mutableIntStateOf(0)
    val max get() = ((to - from) * pxMs - width).coerceAtLeast(0f)
    fun at(ms: Long) = (ms - from) * pxMs
    val scroll = ScrollableState { d -> val n = (x - d).coerceIn(0f, max); val used = x - n; x = n; used }
}

/**
 * Guía por horas. La columna de logos no se mueve; las horas corren con el dedo y el título de un programa ya empezado
 * se queda a la vista. El filete de latón marca el ahora y atraviesa toda la parrilla.
 */
@Composable fun Timeline(m: AppModel, list: List<Channel>, playing: String?, now: Long, bottom: Dp) {
    val d = LocalDensity.current; val s = m.store.settings
    val from = remember(s.epgDays) { (now - 3 * HALF * 2) / HALF * HALF }; val to = from + (3 + 24 * s.epgDays) * 2 * HALF
    val t = remember(from, to) { Track(from, to, with(d) { 4.2.dp.toPx() } / 60_000f) }
    val lead = with(d) { 30.dp.toPx() }; val home = { (t.at(now) - lead).coerceIn(0f, t.max) }
    var ready by remember(t) { mutableStateOf(false) }
    LaunchedEffect(t.width) { if (t.width > 0 && !ready) { t.x = home(); ready = true } }
    val scope = rememberCoroutineScope(); val rows = rememberLazyListState(); val b = brand
    LaunchedEffect(m.gid) { rows.scrollToItem((list.indexOfFirst { it.k == playing } - 1).coerceAtLeast(0)) }
    val away by remember(t) { derivedStateOf { ready && kotlin.math.abs(t.x - (t.at(now) - lead)) > t.width * .6f } }
    val spec = motion.defaultSpatialSpec<Float>()

    BoxWithConstraints(Modifier.fillMaxSize()) { val left = if (PC && maxWidth >= 560.dp) 184.dp else LEFT      // en el ordenador hay sitio para el nombre: con copias de un canal, el logo no basta
        Column(Modifier.fillMaxSize().scrollable(t.scroll, Orientation.Horizontal).sideways(t.scroll)) {
            Hours(t, now, left)
            Box(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize().bar(rows), rows, contentPadding = PaddingValues(bottom = bottom + 16.dp)) { items(list, { it.k }) { c -> GuideRow(m, c, t, now, c.k == playing, left) } }
            }
        }
        AnimatedVisibility(away, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = bottom + 16.dp), enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()), exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Button({ scope.launch { t.scroll.animateScrollBy(t.x - home(), spec) } }, shapes = ButtonDefaults.shapes()) { Text("Ahora") }
        }
    }
}

@Composable private fun Hours(t: Track, now: Long, left: Dp) {
    val b = brand; val st = type.labelMedium.copy(fontFeatureSettings = TNUM); val n = ((t.to - t.from) / HALF).toInt()
    Row(Modifier.fillMaxWidth().height(34.dp)) {
        val day by remember(t) { derivedStateOf { dayName(t.from + (t.x / t.pxMs).toLong()) } }
        Box(Modifier.width(left).fillMaxHeight(), contentAlignment = Alignment.CenterStart) { Line(day, type.labelMedium, color.onSurfaceVariant, Modifier.padding(start = 20.dp)) }
        // Solo se componen las horas a la vista
        val first by remember(t) { derivedStateOf { (t.x / t.pxMs / HALF).toInt() } }; val cnt by remember(t) { derivedStateOf { (t.width / t.pxMs / HALF).toInt() + 2 } }
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            Layout({
                for (i in first..minOf(first + cnt, n)) key(i) { val ms = t.from + i * HALF; Text(time(ms), style = st, color = if (ms < now - HALF) b.past else color.secondary, maxLines = 1, softWrap = false) }
                Text(time(now), Modifier.background(b.now, CircleShape).padding(horizontal = 9.dp, vertical = 3.dp), style = st, color = color.onTertiary, maxLines = 1, softWrap = false)
            }, Modifier.fillMaxSize()) { ms, c ->
                t.width = c.maxWidth; val pl = ms.map { it.measure(Constraints()) }; val f = first
                layout(c.maxWidth, c.maxHeight) {
                    val tag = pl.last(); val line = t.at(now) - t.x; val nx = (line - tag.width / 2).roundToInt().let { if (line >= 0) it.coerceAtLeast(0) else it }
                    pl.dropLast(1).forEachIndexed { k, p ->
                        val x = (t.at(t.from + (f + k) * HALF) - t.x).roundToInt()
                        if (x + p.width < nx - 6 || x > nx + tag.width + 6) p.place(x, (c.maxHeight - p.height) / 2)       // la hora actual manda sobre las que pisa
                    }
                    tag.place(nx, (c.maxHeight - tag.height) / 2, 1f)
                }
            }
        }
    }
}

@Composable private fun GuideRow(m: AppModel, c: Channel, t: Track, now: Long, on: Boolean, left: Dp) {
    LaunchedEffect(c.k) { m.epg.want(c) }
    val b = brand; val v = m.epg.version
    val all = remember(c, v, t) { m.epg.of(c).filter { it.end > t.from && it.start < t.to } }
    // Ventana con margen de una pantalla a cada lado: desplazarse no recompone en cada píxel.
    val win by remember(t) { derivedStateOf { if (t.width == 0) 0 else (t.x / t.width).toInt() } }
    val vis = remember(all, win, t.width) { val a = t.from + ((win - 1) * t.width / t.pxMs).toLong(); val z = t.from + ((win + 3) * t.width / t.pxMs).toLong(); all.filter { it.end > a && it.start < z } }
    Row(Modifier.fillMaxWidth().height(ROW)) {
        Row(Modifier.width(left).fillMaxHeight().menu { m.showChannel(c) }.combinedClickable(onClickLabel = "Ver ${c.n}", onLongClickLabel = "Más opciones", onLongClick = { m.showChannel(c) }) { if (on) m.full = true else m.tune(c) }.semantics { contentDescription = c.n }.padding(horizontal = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            ChannelLogo(c.l, c.n, Modifier.size(52.dp), if (on) CircleShape else MaterialTheme.shapes.medium, if (on) brand.plateOn else brand.plate)
            if (left > LEFT) Line(c.n, if (on) type.titleSmallEmphasized else type.titleSmall, color.onSurface, Modifier.weight(1f), 2)
        }
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            if (all.isEmpty()) Line("${c.n}, sin guía", type.bodyMedium, b.past, Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            Layout({ vis.forEach { p -> key(p.start) { Cell(m, c, p, t, now, on) } } }, Modifier.fillMaxSize()) { ms, k ->
                val pl = ms.mapIndexed { i, x -> x.measure(Constraints.fixed((((vis[i].end - vis[i].start) * t.pxMs).roundToInt()).coerceIn(1, 60_000), k.maxHeight)) }
                layout(k.maxWidth, k.maxHeight) { pl.forEachIndexed { i, p -> p.place((t.at(vis[i].start) - t.x).roundToInt(), 0) } }
            }
        }
    }
}

@Composable private fun Cell(m: AppModel, c: Channel, p: Programme, t: Track, now: Long, on: Boolean) {
    val b = brand; val live = p.start <= now && p.end > now; val past = p.end <= now; val hair = color.outlineVariant
    val bg = Modifier.padding(horizontal = 2.dp, vertical = 3.dp).clip(RoundedCornerShape(12.dp)).background(if (live) b.cellNow else if (past) color.surfaceContainerLow else b.cell)
    // El filete de ahora pasa por debajo del texto. Si el título cabe a su derecha, se coloca ahí; si no, el filete se parte para no cruzarlo.
    val fits = live && (p.end - now) * t.pxMs > with(LocalDensity.current) { 92.dp.toPx() }
    val tick = if (!live) Modifier else Modifier.drawBehind {
        val x = (now - p.start) * t.pxMs; val w = 1.5.dp.toPx(); val g = 13.dp.toPx()
        if (fits) drawLine(b.now, Offset(x, 0f), Offset(x, size.height), w) else { drawLine(b.now, Offset(x, 0f), Offset(x, g), w); drawLine(b.now, Offset(x, size.height - g), Offset(x, size.height), w) }
    }
    Box(bg.then(tick).menu { m.showChannel(c) }.clickable { m.showProgramme(c, p) }.clipToBounds(), contentAlignment = Alignment.CenterStart) {
        Column(Modifier.layout { ms, k ->
            // El título acompaña al borde mientras quede programa a la vista. Se mide a saltos para no recomponer el texto en cada píxel.
            val w = (p.end - p.start) * t.pxMs; val edge = t.x - t.at(p.start); val mark = if (fits) (now - p.start) * t.pxMs else 0f
            val x = maxOf(edge, mark, 0f).coerceAtMost((w - 48.dp.toPx()).coerceAtLeast(0f)); val step = 16.dp.toPx(); val room = ((w - x) / step).toInt() * step
            val pl = ms.measure(k.copy(minWidth = 0, maxWidth = room.toInt().coerceIn(0, k.maxWidth))); layout(k.maxWidth, pl.height) { pl.place(x.roundToInt(), 0) }
        }.padding(start = 10.dp, end = 4.dp)) {
            Line(p.title, if (live) type.titleSmallEmphasized else type.titleSmall, if (past) b.past else if (live) color.onSurface else color.secondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (past && m.src.canArchive(c, p, now)) Icon(Icons.Rounded.PlayArrow, "Se puede ver", Modifier.size(14.dp), tint = b.past)
                Line("${time(p.start)}–${time(p.end)}", type.bodySmall.copy(fontFeatureSettings = TNUM), if (past) b.past else color.onSurfaceVariant)
            }
        }
    }
}
