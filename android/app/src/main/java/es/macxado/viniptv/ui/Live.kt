package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*

/** Hueco del vídeo. Las capturas de prueba lo sustituyen por una imagen fija. */
val LocalVideo = staticCompositionLocalOf<@Composable (AppModel, Modifier, Boolean) -> Unit> { { m, mod, full -> if (m.pb.cast.on) CastFace(m, mod) else { VideoBox(m, mod, full); if (full) SubText(m, mod) } } }

/** Desde este ancho, los grupos van en una columna fija a la izquierda en vez de en píldoras. Solo en el ordenador. */
val SIDE = 860.dp

@Composable fun LiveScreen(m: AppModel, wide: Boolean, bottom: androidx.compose.ui.unit.Dp) {
    val now = rememberNow(); val live = m.pb.play?.takeIf { it.mode != Mode.VOD }
    if (wide) BoxWithConstraints { val k = ((maxWidth.value - 1200f) / 800f).coerceIn(0f, 1f) * .08f      // cuanto más ancha, más sitio para el vídeo
      // Sin canal abierto, los canales ocupan todo. En el ordenador, los grupos van siempre a la vista y el vídeo, a la derecha: al abrirlo, la lista no se mueve.
      val side = PC && maxWidth >= SIDE
      Row(Modifier.fillMaxSize().topPadding()) {
        if (side) SideGroups(rememberGroupRows(m), m.gid, "Canales", tool = { ViewIcon(m) }) { if (it.id == Source.PAST) m.openCarta() else m.pickGid(it.id) }
        @Composable fun RowScope.video() { if (live != null) Column(Modifier.weight(.44f + k).fillMaxHeight().padding(start = 8.dp, end = 12.dp, top = 12.dp)) { Preview(m, Modifier.clip(MaterialTheme.shapes.extraLarge)); NowBlock(m, now, Modifier.padding(top = 4.dp), long = true) } }
        if (!side) video()
        Column(Modifier.weight(.56f - k).fillMaxHeight().padding(top = if (side) 12.dp else 0.dp)) { if (!side) Filters(m, true); Channels(m, now, bottom) }
        if (side) video()
    } } else Column(Modifier.fillMaxSize()) {
        AnimatedVisibility(live != null, enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()), exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec())) {
            Column(Modifier.background(color.surfaceContainerLowest)) { Spacer(Modifier.topPadding()); if (live != null) { Preview(m, Modifier); NowBlock(m, now) } }
        }
        if (live == null) Row(Modifier.topPadding().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { HomeLogo(m) }; LocalSeek.current?.let { RoundIcon(Icons.Rounded.Search, "Buscar", Modifier.padding(end = 8.dp), solid = true, click = it) }; ViewIcon(m) }
        Filters(m, false); Channels(m, now, bottom)
    }
}

/** Vista previa: al tocarla pasa a pantalla completa. */
@Composable private fun Preview(m: AppModel, modifier: Modifier) = OnVideo { Box(modifier.fillMaxWidth().aspectRatio(16 / 9f).background(Color.Black).clickable(onClickLabel = "Pantalla completa") { m.full = true }) {
    LocalVideo.current(m, Modifier.fillMaxSize(), false)
    StateNote(m, Modifier.align(Alignment.Center))
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(72.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .55f)))))
    Row(Modifier.align(Alignment.BottomEnd).padding(4.dp)) {
        val white = Color.White
        RoundIcon(if (m.pb.state == PState.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (m.pb.state == PState.PAUSED) "Reanudar" else "Pausar", tint = white) { m.pb.toggle() }
        CastButton(m, white)
        RoundIcon(Icons.Rounded.Close, "Cerrar canal", tint = white) { m.pb.stop() }
        RoundIcon(Icons.Rounded.Fullscreen, "Pantalla completa", tint = white) { m.full = true; m.host.fill(true) }
    }
} }

/** Qué se está viendo. El título del programa manda; el canal lo acompaña. */
@Composable private fun NowBlock(m: AppModel, now: Long, modifier: Modifier = Modifier, long: Boolean = false) {
    val p = m.pb.play ?: return; val c = p.channel ?: return; m.epg.version
    val pr = p.prog ?: m.epg.at(c, now); val nx = m.epg.next(c, now)
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(enabled = pr != null, onClickLabel = "Detalles del programa") { pr?.let { m.showProgramme(c, it) } }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (m.pb.state == PState.PLAYING && !m.pb.lagging) { Box(Modifier.size(7.dp).background(brand.now, CircleShape)); Spacer(Modifier.width(8.dp)) }
                    val q = m.pb.quality(); Line(if (q.isEmpty()) c.n else "${c.n}  ·  $q", type.labelLarge.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant)
                }
                Line(pr?.title ?: "Sin información del programa", if (long) type.headlineMediumEmphasized else type.titleLargeEmphasized, modifier = Modifier.padding(top = 3.dp), lines = if (long) 3 else 2)
            }
            val fav = m.isFav(c)
            RoundIcon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (fav) "Quitar de favoritos" else "Añadir a favoritos") { m.toggleFav(c) }
            if (c.a > 0) RoundIcon(Icons.Rounded.EventRepeat, "Programas anteriores") { m.showArchive(c) }
            RoundIcon(Icons.Rounded.MoreVert, "Más opciones de ${c.n}") { m.showChannel(c) }
        }
        if (pr != null) {
            val f = (now - pr.start).toFloat() / (pr.end - pr.start)
            Row(Modifier.padding(top = 10.dp, end = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(time(pr.start), style = type.labelMedium.copy(fontFeatureSettings = TNUM), color = color.onSurfaceVariant)
                PlayingWave(if (p.mode == Mode.ARCHIVE && m.pb.duration > 0) m.pb.position.toFloat() / m.pb.duration else f, m.pb.state == PState.PLAYING, Modifier.weight(1f))
                Text(time(pr.end), style = type.labelMedium.copy(fontFeatureSettings = TNUM), color = color.onSurfaceVariant)
            }
            if (nx != null && (long || p.mode == Mode.LIVE)) Line("Después, ${nx.title}", type.bodyMedium, color.onSurfaceVariant, Modifier.padding(top = 8.dp, end = 12.dp))
            if (long && pr.desc.isNotEmpty()) Text(pr.desc, style = type.bodyLarge, color = color.secondary, modifier = Modifier.padding(top = 16.dp, end = 12.dp), maxLines = 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** Funde el borde derecho para que se vea que la fila sigue. */
private fun Modifier.fadeEnd() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); val w = 28.dp.toPx(); drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), blendMode = BlendMode.DstIn) }

/** Cambio de vista. En el móvil va en la cabecera; con un canal abierto no hay cabecera y está en su menú (showChannel). */
@Composable private fun ViewIcon(m: AppModel, modifier: Modifier = Modifier) = RoundIcon(when (m.chView(false)) { "guide" -> Icons.Rounded.ViewTimeline; "grid" -> Icons.Rounded.GridView; else -> Icons.AutoMirrored.Rounded.ViewList }, "Cambiar la vista", modifier, solid = true) { m.chooseChView(false) }

/** Grupos en píldoras, a todo el ancho. En pantallas anchas, que no tienen cabecera, llevan al lado el cambio de vista. */
@Composable private fun Filters(m: AppModel, wide: Boolean) {
    val st = rememberLazyListState(); val gs = m.src.shown(LIVE, m.src.groups); val many = gs.size > 6
    LaunchedEffect(m.gid, gs.size) { val i = gs.indexOfFirst { it.id == m.gid }; if (i >= 0) st.reveal(i + (if (many) 4 else 3) + (if (m.src.hasPast) 1 else 0)) }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f).then(if (wide) Modifier.fadeEnd() else Modifier).sideways(st, true), st, contentPadding = PaddingValues(start = 20.dp, end = if (wide) 12.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(Source.ALL) { Pill("Todos", m.gid == Source.ALL) { m.gid = Source.ALL } }
            item(Source.FAV) { Pill("Favoritos", m.gid == Source.FAV, icon = Icons.Rounded.Star) { m.gid = Source.FAV } }
            item(Source.RECENT) { Pill("Recientes", m.gid == Source.RECENT, icon = Icons.Rounded.History) { m.gid = Source.RECENT } }
            if (m.src.hasPast) item(Source.PAST) { Pill("TV a la carta", false, icon = Icons.Rounded.Replay) { m.openCarta() } }
            if (many) item("@grupos") { Pill("Grupos", false, icon = Icons.Rounded.UnfoldMore) { m.pickGroup(LIVE, gs, m.gid) { m.pickGid(it) } } }
            items(gs, { it.id }) { g -> Pill(g.n, m.gid == g.id, icon = Icons.Rounded.Lock.takeIf { m.src.locked(g.id) }, count = g.c.takeIf { m.gid == g.id }) { m.pickGid(g.id) } }
        }
        if (wide) ViewIcon(m, Modifier.padding(end = 12.dp)) else if (m.pb.play?.let { it.mode != Mode.VOD } == true) LocalSeek.current?.let { RoundIcon(Icons.Rounded.Search, "Buscar", Modifier.padding(start = 4.dp, end = 12.dp), solid = true, click = it) }
    }
}

/** Un perfil infantil recién creado no tiene nada elegido. */
const val KID_EMPTY = "Elige qué puede ver este perfil en Ajustes › Perfiles."
@Composable private fun Channels(m: AppModel, now: Long, bottom: androidx.compose.ui.unit.Dp) {
    val u = m.store.user; val data = m.src.live?.chans; val gid = m.gid
    val list = remember(data, gid, m.src.view, if (gid == Source.FAV) u.fav else null, if (gid == Source.RECENT) u.recent else null) { m.zap }
    if (list.isEmpty()) return when (gid) {
        Source.FAV -> Blank("Sin favoritos", if (PC) "Haz clic con el botón derecho en un canal para añadirlo." else "Mantén pulsado un canal para añadirlo.", action = "Ver todos los canales") { m.gid = Source.ALL }
        Source.RECENT -> Blank("Nada reciente", "Aquí aparecerán los últimos canales vistos.", action = "Ver todos los canales") { m.gid = Source.ALL }
        else -> if (m.kid) Blank("Sin canales", KID_EMPTY) else Blank("Sin canales", "Este grupo no tiene canales. Actualiza la lista en Ajustes.")
    }
    val playing = m.pb.play?.takeIf { it.mode == Mode.LIVE }?.channel?.k
    val view = m.chView(false); if (view == "guide") return Timeline(m, list, playing, now, bottom)
    if (view == "grid") { val gs = rememberLazyGridState()
        LaunchedEffect(gid, data) { gs.scrollToItem(list.indexOfFirst { it.k == playing }.coerceAtLeast(0)) }
        return LazyVerticalGrid(GridCells.Adaptive(if (PC) 128.dp else 108.dp), Modifier.fillMaxSize().bar(gs), gs, PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, { it.k }) { c -> ChannelTile(m, c, c.k == playing, now) }
        } }
    // En el ordenador, con sitio de sobra, la lista va en dos o más columnas.
    if (PC) { val gs = rememberLazyGridState(); LaunchedEffect(gid, data) { gs.scrollToItem(list.indexOfFirst { it.k == playing }.coerceAtLeast(0)) }
        return LazyVerticalGrid(GridCells.Adaptive(420.dp), Modifier.fillMaxSize().bar(gs), gs, PaddingValues(top = 2.dp, bottom = bottom + 16.dp)) { items(list, { it.k }) { c -> ChannelRow(m, c, c.k == playing, now) } } }
    val st = rememberLazyListState()
    LaunchedEffect(gid, data) { val i = list.indexOfFirst { it.k == playing }; st.scrollToItem((i - 1).coerceAtLeast(0)) }
    LazyColumn(Modifier.fillMaxSize().bar(st), st, contentPadding = PaddingValues(top = 2.dp, bottom = bottom + 16.dp)) {
        items(list, { it.k }) { c -> ChannelRow(m, c, c.k == playing, now) }
    }
}

/** El canal guarda sus programas anteriores. */
@Composable private fun PastMark(modifier: Modifier) = Icon(Icons.Rounded.Replay, "TV a la carta", modifier, tint = color.onSurfaceVariant)

@Composable private fun ChannelTile(m: AppModel, c: Channel, on: Boolean, now: Long) {
    LaunchedEffect(c.k) { m.epg.want(c) }
    m.epg.version; val p = m.epg.at(c, now); val b = brand
    ChannelFace(c, m.isFav(c), Modifier.fillMaxWidth().height(if (PC) 148.dp else 138.dp).clip(MaterialTheme.shapes.large).background(if (on) color.surfaceContainerHighest else b.cell)
        .menu { m.showChannel(c) }.combinedClickable(onLongClickLabel = "Más opciones", onLongClick = { m.showChannel(c) }) { if (on && m.pb.state != PState.ERROR) m.full = true else m.tune(c) },
        p?.title ?: "Sin guía", p == null, p?.let { (now - it.start).toFloat() / (it.end - it.start) }, on, c.a > 0, 2, m.src.lockOf(c) != null)
}

@Composable private fun ChannelRow(m: AppModel, c: Channel, on: Boolean, now: Long) {
    LaunchedEffect(c.k) { m.epg.want(c) }
    m.epg.version; val p = m.epg.at(c, now)
    ItemRow(on = on, hold = { m.showChannel(c) }, holdLabel = "Más opciones", click = { if (on && m.pb.state != PState.ERROR) m.full = true else m.tune(c) }) {
        ChannelLogo(c.l, c.n, Modifier.size(56.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Line(c.n, type.titleMediumEmphasized, modifier = Modifier.weight(1f, false))
                if (c.a > 0) PastMark(Modifier.padding(start = 6.dp).size(14.dp))
                if (m.isFav(c)) Icon(Icons.Rounded.Star, "Favorito", Modifier.padding(start = 6.dp).size(14.dp), tint = color.onSurfaceVariant)
                if (m.src.lockOf(c) != null) { Spacer(Modifier.width(6.dp)); LockMark(m, c) }
            }
            Line(p?.title ?: "Sin guía", type.bodyMedium, if (p == null) brand.past else color.secondary, Modifier.padding(top = 1.dp))
            if (p != null) Meter((now - p.start).toFloat() / (p.end - p.start), Modifier.padding(top = 8.dp).fillMaxWidth(), if (on) brand.now else color.onSurfaceVariant, 2.dp)
        }
        if (p != null) Text(time(p.end), style = type.labelMedium.copy(fontFeatureSettings = TNUM), color = color.onSurfaceVariant, modifier = Modifier.semantics { contentDescription = "Termina a las ${time(p.end)}" })
    }
}
