package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*

private const val HALF = 1_800_000L; private const val SPAN = 150 * 60_000L; const val ROWS = 6
private val GX = 72.dp; private val CH_W = 212.dp; private val GRID_W = 660.dp; private val ROW_H = 47.dp; private val HEAD_H = 30.dp

/** Posición en la guía. [col] indica que el foco está en un programa, a la hora [ft]; si no, está en el canal. */
class GuideState {
    var i by mutableIntStateOf(0); var top by mutableIntStateOf(0); var col by mutableStateOf(false); var ft by mutableLongStateOf(0L); var w0 by mutableLongStateOf(0L)
    /** Grupos abiertos; [back]: el menú principal se abrió desde ellos y al salir de él vuelven. */
    var groups by mutableStateOf(false); var back = false; var gi by mutableIntStateOf(0); internal var of: Any? = null
    /** La guía arranca unos minutos antes de ahora: lo que se emite tiene sitio para su título. */
    fun base(now: Long) = (now - 480_000L) / 300_000L * 300_000L
    fun home() { col = false }
    /** Columnas y filas a la vista: 1 y 6 en guía y lista, 5 y 3 en cuadrícula. [top] cuenta filas. */
    var cols = 1; var vis = ROWS
    /** [d] en filas. */
    fun move(d: Int, n: Int) { if (n == 0) return; val t = i + d * cols; if (t < 0 && i < cols || t >= n && i / cols == (n - 1) / cols) return; i = if (t < 0) i % cols else t.coerceAtMost(n - 1); if (kotlin.math.abs(d) > 1) top += d; fit(n) }
    fun fit(n: Int) { val r = i / cols; if (r < top) top = r; if (r >= top + vis) top = r - vis + 1; top = top.coerceIn(0, ((n + cols - 1) / cols - vis).coerceAtLeast(0)) }
    /** Lleva el foco a un programa y desplaza la ventana de horas si hace falta. */
    fun aim(p: Programme, now: Long) {
        if (!col) w0 = base(now); col = true
        if (p.start <= now && p.end > now) { w0 = base(now); ft = now; return }
        if (p.start < w0) w0 = p.start / HALF * HALF else if (p.start >= w0 + SPAN - HALF) w0 = p.start / HALF * HALF - HALF / 2
        ft = maxOf(p.start, w0) + 1
    }
    fun pick(l: List<Programme>, now: Long): Programme? { val t = if (col) ft else now; return l.firstOrNull { it.end > t }?.takeIf { col || it.start <= t } }
}

/**
 * Guía de TV con mando. Toda la parrilla es un único punto de foco y las flechas se interpretan aquí:
 * así el movimiento es siempre el mismo aunque la guía de un canal llegue tarde o tenga huecos.
 */
@Composable fun TvGuide(m: AppModel, s: TvState, preview: Boolean, menu: () -> Unit) {
    val g = s.guide; val u = m.store.user; val data = m.src.live?.chans; val now = rememberNow(); m.epg.version; var foc by remember { mutableStateOf(false) }
    val list = remember(data, m.gid, m.src.view, if (m.gid == Source.FAV) u.fav else null, if (m.gid == Source.RECENT) g.groups else null) { m.zap }
    val playing = m.pb.play?.takeIf { it.mode == Mode.LIVE }?.channel?.k
    val view = m.chView(true); val hours = view == "guide"; g.cols = if (view == "grid") 5 else 1; g.vis = if (view == "grid") 3 else ROWS; if (!hours) g.home()
    // Al llegar, o al cambiar de grupo, el foco se pone en el canal que suena.
    val seed = data to m.gid; if (g.of != seed) { g.of = seed; g.i = list.indexOfFirst { it.k == playing }.coerceAtLeast(0); g.top = (g.i / g.cols - 2).coerceAtLeast(0); g.home() }
    if (g.i >= list.size) g.i = (list.size - 1).coerceAtLeast(0); g.fit(list.size)
    val rows = rememberGroupRows(m); val c = list.getOrNull(g.i); val pr = c?.let { g.pick(m.epg.of(it), now) }

    fun tune(x: Channel) { if (x.k == playing && m.pb.state != PState.ERROR) m.full = true else m.tune(x) }
    fun openGroups() { g.gi = rows.indexOfFirst { it.id == m.gid }.coerceAtLeast(0); g.home(); g.groups = true }
    fun toMenu() { g.groups = false; g.back = true; menu() }
    fun ok() { val x = c ?: return; val p = pr.takeIf { g.col }; if (p != null && !(p.start <= now && p.end > now)) m.showProgramme(x, p) else tune(x) }
    fun key(e: Press): Boolean {
        if (g.groups) { when (e.k) {
            K.UP -> g.gi = (g.gi - 1).coerceAtLeast(0); K.DOWN -> g.gi = (g.gi + 1).coerceAtMost(rows.size - 1); K.CHUP -> g.gi = (g.gi - 7).coerceAtLeast(0); K.CHDN -> g.gi = (g.gi + 7).coerceAtMost(rows.size - 1)
            K.OK, K.RIGHT -> pickGroup(m, g, rows); K.LEFT -> toMenu()
            K.HOLD -> { val r = rows[g.gi]; if (r.id !in listOf(Source.ALL, Source.FAV, Source.RECENT, Source.PAST)) if (!m.kid) m.sheet = Sheet(r.n, listOf(Option("Gestionar grupos", icon = Icons.Rounded.Tune) { g.groups = false; m.pages += Page.Groups(LIVE) }, Option("Ordenar sus canales", icon = Icons.Rounded.SwapVert) { g.groups = false; m.sortChans(r.id) }, lockOption(m, r.id), Option("Ocultar este grupo", icon = Icons.Rounded.VisibilityOff) { m.store.updateUser { it.copy(hidden = it.hidden + r.id) }; if (m.gid == r.id) m.gid = Source.ALL; g.gi = 0; m.say("Grupo oculto. Puedes mostrarlo en Ajustes") }, Option("Cancelar", wide = true))) }
            else -> return false }; return true }
        val l = c?.let { m.epg.of(it) }.orEmpty()
        when (e.k) {
            K.DIGIT -> s.dial.press(e.digit) { x -> if (list.none { it.k == x.k }) { m.gid = Source.ALL; g.of = data to Source.ALL }; g.home(); g.i = m.zap.indexOfFirst { it.k == x.k }.coerceAtLeast(0); g.fit(m.zap.size); m.tune(x) }
            K.UP -> g.move(-1, list.size); K.DOWN -> g.move(1, list.size); K.CHUP -> g.move(-g.vis, list.size); K.CHDN -> g.move(g.vis, list.size)
            K.RIGHT -> if (!hours) { if (g.i % g.cols < g.cols - 1 && g.i < list.size - 1) g.i++ } else { val p = if (!g.col) l.firstOrNull { it.end > now } else l.getOrNull(l.indexOf(pr) + 1).takeIf { pr != null }; if (p != null) g.aim(p, now) }
            K.LEFT -> if (!hours && g.i % g.cols > 0) g.i-- else if (!g.col) openGroups() else { val p = l.getOrNull(l.indexOf(pr) - 1); if (p != null && c != null && (p.end > now || m.src.canArchive(c, p))) g.aim(p, now) else g.home() }
            K.OK -> ok(); K.HOLD, K.MENU -> c?.let { m.showChannel(it, true) }; K.INFO -> if (c != null && pr != null) m.showProgramme(c, pr)
            K.TOGGLE, K.PLAY, K.PAUSE -> if (m.pb.play != null) m.pb.toggle(); K.STOP -> m.pb.stop()
            else -> return false
        }
        return true
    }
    OnBack(foc && (g.col || g.groups)) { if (g.groups) toMenu() else g.home() }
    DisposableEffect(Unit) { onDispose { g.back = false; g.groups = false } }

    val say = c?.let { "${it.n}. ${pr?.let { p -> "${p.title}, de ${time(p.start)} a ${time(p.end)}" } ?: "Sin guía"}" }.orEmpty()
    Box(Modifier.fillMaxSize().onFocusChanged { if (it.isFocused && g.back) { g.back = false; g.groups = true }; foc = it.isFocused }.remote @DontMemoize { key(it) }.focusable().semantics { contentDescription = say; liveRegion = LiveRegionMode.Polite }) {
        if (preview) PreviewFrame {
            if (m.pb.play == null) Text("Elige un canal", Modifier.align(Alignment.Center), Color.White.copy(alpha = .7f), style = type.bodyLarge) else StateNote(m, Modifier.align(Alignment.Center))
        }
        Text(time(now), Modifier.align(Alignment.TopEnd).padding(top = INFO_Y, end = 36.dp), color.secondary, style = type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM))
        if (c != null) TvInfo(m, c, pr, now)
        Box(Modifier.fillMaxSize()) { if (list.isEmpty()) Column(Modifier.offset(PreviewLeft, GRID_Y + 28.dp).width(520.dp)) {
            Text(when (m.gid) { Source.FAV -> "Sin favoritos"; Source.RECENT -> "Nada reciente"; else -> "Este grupo está vacío" }, style = type.titleLargeEmphasized)
            Text(when (m.gid) { Source.FAV -> "Mantén pulsado OK sobre un canal para añadirlo. Pulsa izquierda para cambiar de grupo."; Source.RECENT -> "Aquí aparecerán los últimos canales vistos."; else -> "Pulsa izquierda para cambiar de grupo." }, Modifier.padding(top = 6.dp), color.onSurfaceVariant, style = type.bodyLarge)
        } else if (!hours) Cards(m, g, list, playing, now, foc && !g.groups, view == "grid") { i -> g.i = i; tune(list[i]) } else Grid(m, g, list, playing, now, foc && !g.groups) { i, p -> g.i = i; if (p == null) { g.home(); tune(list[i]) } else { g.aim(p, now); if (p.start <= now && p.end > now) tune(list[i]) else m.showProgramme(list[i], p) } } }
    }
}
private val PreviewLeft = 80.dp
private fun pickGroup(m: AppModel, g: GuideState, rows: List<GroupRow>) { g.groups = false; rows.getOrNull(g.gi)?.let { if (it.id == Source.PAST) m.openCarta() else m.pickGid(it.id) } }

/** Contenido del panel de grupos: mismas medidas que el menú principal y tan alto como haga falta, hasta seis filas. */
@Composable fun GroupsMenu(m: AppModel, g: GuideState, modifier: Modifier) { val rows = rememberGroupRows(m); GroupsMenu(m.src.playlist?.name.orEmpty(), rows, g.gi, m.gid, modifier) { g.gi = it; pickGroup(m, g, rows) } }
/** A la izquierda están los grupos. */
@Composable internal fun LeftMark() = Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(18.dp), tint = brand.past)
@Composable fun GroupsMenu(title: String, rows: List<GroupRow>, at: Int, now: String, modifier: Modifier, pick: (Int) -> Unit) {
    Column(modifier.width(272.dp).padding(12.dp)) {
        Row(Modifier.padding(start = 13.dp, end = 13.dp, top = 16.dp, bottom = 24.dp).height(28.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Line(title, type.titleLargeEmphasized, modifier = Modifier.weight(1f)); if (rows.size > MENU_ROWS) Text("${at + 1} de ${rows.size}", color = color.secondary, style = type.labelMedium.copy(fontFeatureSettings = TNUM))
        }
        TvList(rows, at, Modifier.fillMaxWidth().heightIn(max = MENU_ROW * MENU_ROWS), { it.id }, pick, menu = true) { GroupLine(now, it) }
    }
}

/** Lo que hay bajo el foco, junto a la vista previa. */
@Composable private fun TvInfo(m: AppModel, c: Channel, p: Programme?, now: Long) = Column(Modifier.offset(INFO_X, INFO_Y).width(440.dp).height(180.dp)) {
    TvInfoText(m, c, p, now, Modifier.weight(1f)); HoldHint("añadir a favoritos o cambiar la vista", Modifier.padding(top = 4.dp))
}
@Composable private fun TvInfoText(m: AppModel, c: Channel, p: Programme?, now: Long, modifier: Modifier) = Column(modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) { val q = if (m.pb.play?.let { it.mode == Mode.LIVE && it.channel?.k == c.k } == true) m.pb.quality() else ""; Line(c.n + if (q.isEmpty()) "" else "  ·  $q", type.titleSmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.widthIn(max = 330.dp)); if (c.a > 0) Icon(Icons.Rounded.Replay, "TV a la carta", Modifier.padding(start = 8.dp).size(14.dp), tint = color.onSurfaceVariant); if (m.isFav(c)) Icon(Icons.Rounded.Star, "Favorito", Modifier.padding(start = 8.dp).size(14.dp), tint = color.onSurfaceVariant) }
    Text(p?.title ?: "Sin información del programa", Modifier.padding(top = 6.dp), style = type.headlineSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (p == null) return@Column
    val live = p.start <= now && p.end > now
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        val day = dayName(p.start); Text((if (day == "Hoy") "" else "$day, ") + "${time(p.start)} a ${time(p.end)}", color = color.secondary, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
        if (live) { Meter((now - p.start).toFloat() / (p.end - p.start), Modifier.width(120.dp)); Text("Quedan ${mins(p.end - now + 59_000)}", color = color.onSurfaceVariant, style = type.bodyMedium) }
        else if (p.end <= now && m.src.canArchive(c, p, now)) Text("Se puede ver", color = color.onSurfaceVariant, style = type.bodyMedium)
    }
    if (p.desc.isNotEmpty()) Text(p.desc, Modifier.padding(top = 10.dp), color.onSurfaceVariant, style = type.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable private fun Grid(m: AppModel, g: GuideState, list: List<Channel>, playing: String?, now: Long, foc: Boolean, click: (Int, Programme?) -> Unit) {
    val b = brand; val w0 = if (g.col) g.w0 else g.base(now)
    fun x(ms: Long) = GRID_W * ((ms - w0).toFloat() / SPAN)
    val nx = x(now); val seen = now in w0 until w0 + SPAN; val shown = minOf(ROWS, list.size - g.top)
    Box(Modifier.offset(GX, GRID_Y).size(CH_W + GRID_W, HEAD_H + ROW_H * ROWS)) {
        // Cabecera: grupo, horas y la hora actual en latón
        Row(Modifier.width(CH_W).height(HEAD_H).padding(end = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LeftMark(); Line(groupName(m), type.labelLargeEmphasized, modifier = Modifier.weight(1f, false)); Text("${g.i + 1} de ${num(list.size)}", color = b.past, style = type.labelMedium.copy(fontFeatureSettings = TNUM), maxLines = 1) }
        var t = (w0 + HALF - 1) / HALF * HALF; val st = type.labelLarge.copy(fontFeatureSettings = TNUM); var prev = dayName(now); val h12 = m.store.settings.h12; val pre = if (h12) 98.dp else 52.dp; val post = if (h12) 48.dp else 34.dp
        while (t < w0 + SPAN - 400_000L) { val at = x(t); val d = dayName(t); if (!seen || at < nx - pre || at > nx + post) Text(if (d == prev) time(t) else if (h12) d else "$d ${time(t)}", Modifier.offset(CH_W + at).height(HEAD_H).wrapContentHeight(), if (t < now) b.past else color.secondary, style = st, maxLines = 1, softWrap = false); prev = d; t += HALF }
        if (seen) Box(Modifier.offset(CH_W + nx - 60.dp).size(120.dp, HEAD_H), Alignment.Center) { Text(time(now), Modifier.clip(CircleShape).background(b.now).padding(horizontal = 9.dp, vertical = 3.dp), color.onTertiary, style = type.labelMediumEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1) }
        for (r in 0 until shown) { val i = g.top + r; val c = list[i]; key(c.k) { GuideLine(m, g, c, i, i == g.i, foc, c.k == playing, w0, now, Modifier.offset(y = HEAD_H + ROW_H * r)) { click(i, it) } } }
    }
}

/** Lista o cuadrícula, en el mismo sitio que la guía. */
@Composable private fun Cards(m: AppModel, g: GuideState, list: List<Channel>, playing: String?, now: Long, foc: Boolean, grid: Boolean, click: (Int) -> Unit) = Box(Modifier.offset(GX, GRID_Y).size(CH_W + GRID_W, HEAD_H + ROW_H * ROWS)) {
    Row(Modifier.height(HEAD_H), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { LeftMark(); Line(groupName(m), type.labelLargeEmphasized); Text("${num(g.i + 1)} de ${num(list.size)}", color = brand.past, style = type.labelMedium.copy(fontFeatureSettings = TNUM), maxLines = 1) }
    val w = (CH_W + GRID_W) / g.cols; val h = ROW_H * ROWS / g.vis; val a = g.top * g.cols
    for (i in a until minOf(a + g.cols * g.vis, list.size)) { val c = list[i]; key(c.k) { Card(m, c, i == g.i, foc, c.k == playing, now, grid, Modifier.offset(w * ((i - a) % g.cols), HEAD_H + h * ((i - a) / g.cols)).size(w, h)) { click(i) } } }
}
@Composable private fun Card(m: AppModel, c: Channel, on: Boolean, foc: Boolean, sounding: Boolean, now: Long, grid: Boolean, modifier: Modifier, click: () -> Unit) {
    LaunchedEffect(c.k) { m.epg.want(c) }
    m.epg.version; val b = brand; val lit = on && foc; val p = m.epg.at(c, now); val rest = if (on) color.surfaceContainerHighest else b.cell
    @Composable fun mark() { LockMark(m, c, 13.dp); if (m.isFav(c)) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(13.dp), tint = color.onSurfaceVariant); if (sounding) Box(Modifier.size(7.dp).background(brand.now, CircleShape)) }
    @Composable fun title() = Line(p?.title ?: if (m.epg.state.busy) "Cargando guía…" else "Sin guía", type.bodyMedium, if (p == null) brand.past else color.secondary)
    @Composable fun bar(top: androidx.compose.ui.unit.Dp) { if (p != null) Meter((now - p.start).toFloat() / (p.end - p.start), Modifier.padding(top = top).fillMaxWidth(), if (sounding) brand.now else color.onSurfaceVariant, 2.dp) }
    Lit(lit) { Box(modifier.padding(if (grid) 3.dp else 0.dp, if (grid) 3.dp else 2.dp).picked(lit, RoundedCornerShape(if (grid) 14.dp else 10.dp), rest).tap(click)) {
        if (grid) ChannelFace(c, m.isFav(c), Modifier.fillMaxSize(), p?.title ?: if (m.epg.state.busy) "Cargando guía…" else "Sin guía", p == null, p?.let { (now - it.start).toFloat() / (it.end - it.start) }, sounding, c.a > 0, lock = m.src.lockOf(c) != null)
        else Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            ChannelLogo(c.l, c.n, Modifier.size(36.dp)); Line(c.n, type.bodyLargeEmphasized, modifier = Modifier.width(190.dp))
            Column(Modifier.width(280.dp)) { title(); bar(4.dp) }
            val x = m.epg.next(c, now); Line(x?.let { "${time(it.start)}  ${it.title}" }.orEmpty(), type.bodyMedium.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.weight(1f)); mark()
        }
    } }
}

@Composable private fun GuideLine(m: AppModel, g: GuideState, c: Channel, i: Int, on: Boolean, foc: Boolean, sounding: Boolean, w0: Long, now: Long, modifier: Modifier, click: (Programme?) -> Unit) {
    LaunchedEffect(c.k) { m.epg.want(c) }
    m.epg.version; val b = brand; val l = m.epg.of(c); val sel = if (on && g.col) g.pick(l, now) else null; val lit = on && !g.col && foc
    Box(modifier.size(CH_W + GRID_W, ROW_H)) {
        Lit(lit) { Row(Modifier.width(CH_W - 6.dp).fillMaxHeight().padding(vertical = 2.dp).picked(lit, RoundedCornerShape(10.dp), if (on) color.surfaceContainerHighest else Color.Transparent).tap { click(null) }.padding(horizontal = 8.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            ChannelLogo(c.l, c.n, Modifier.size(36.dp))
            Text(c.n, Modifier.weight(1f), style = type.bodyMediumEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sounding) Box(Modifier.size(7.dp).background(b.now, CircleShape))
        } }
        Box(Modifier.offset(x = CH_W).size(GRID_W, ROW_H)) {
            val vis = l.filter { it.end > w0 && it.start < w0 + SPAN }
            if (vis.isEmpty()) Text(if (m.epg.state.busy) "Cargando guía…" else "Sin guía", Modifier.align(Alignment.CenterStart).padding(horizontal = 12.dp), b.past, style = type.bodyMedium)
            vis.forEach { p -> key(p.start) {
                val a = GRID_W * ((p.start - w0).coerceAtLeast(0).toFloat() / SPAN); val z = GRID_W * ((p.end - w0).coerceAtMost(SPAN).toFloat() / SPAN); val w = z - a - 3.dp
                if (w > 2.dp) { val live = p.start <= now && p.end > now; val past = p.end <= now; val f = p == sel && foc
                    val l0 = p.start < w0; val r0 = p.end > w0 + SPAN; val sh = RoundedCornerShape(if (l0) 0.dp else 9.dp, if (r0) 0.dp else 9.dp, if (r0) 0.dp else 9.dp, if (l0) 0.dp else 9.dp)
                    val rest = if (p == sel) color.surfaceContainerHighest else if (live) b.cellNow else if (past) color.surfaceContainerLow else b.cell
                    Lit(f) { Box(Modifier.offset(a).size(w, ROW_H).padding(vertical = 2.dp).picked(f, sh, rest).tap { click(p) }, Alignment.CenterStart) {
                        if (w > 54.dp) Text(p.title, Modifier.padding(horizontal = 11.dp), if (past) brand.past else if (live || f) color.onSurface else color.secondary, style = if (live || f) type.bodyMediumEmphasized else type.bodyMedium, maxLines = if (w > 90.dp) 2 else 1, overflow = TextOverflow.Ellipsis)
                    } }
                }
            } }
        }
    }
}
/** Toque de ratón o mando con puntero, sin entrar en el recorrido del foco. */
@Composable private fun Modifier.tap(click: () -> Unit) = focusProperties { canFocus = false }.clickable(remember { MutableInteractionSource() }, null, onClick = click)
