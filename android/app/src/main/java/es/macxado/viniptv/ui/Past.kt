package es.macxado.viniptv.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*

/* TV a la carta: grupos → canales → días y programas. En la tele y en pantallas anchas, lo que se elige va a la izquierda y
   lo que contiene, a la derecha; en el móvil, lo primero son píldoras. En la tele basta con pasar por un grupo o un día para verlo. */

/** Mitad izquierda: cabecera y filas para elegir. Al entrar con el mando, el foco va siempre a la elegida. */
@Composable private fun <T> SideList(items: List<T>, on: T?, keyOf: (T) -> Any, pick: (T) -> Unit, modifier: Modifier, head: @Composable () -> Unit, row: @Composable RowScope.(T) -> Unit) {
    val tv = LocalTv.current; val cur = remember { FocusRequester() }; val st = rememberLazyListState(); LaunchedEffect(Unit) { st.reveal(items.indexOf(on).coerceAtLeast(0)) }
    Column(modifier.fillMaxHeight()) {
        head()
        LazyColumn(Modifier.fillMaxSize().then(if (tv) Modifier.focusProperties { onEnter = { runCatching { cur.requestFocus() } } }.focusGroup() else Modifier).bar(st), st, contentPadding = PaddingValues(bottom = 32.dp)) {
            items(items, keyOf) { x -> ItemRow((if (x == on) Modifier.focusRequester(cur) else Modifier).onFocusChanged { if (tv && it.isFocused) pick(x) }, on = x == on, click = { pick(x) }) { row(x) } }
        }
    }
}

/** Canales con programas anteriores, por grupos. */
@Composable fun CartaScreen(m: AppModel, pg: Page.Carta, wide: Boolean) {
    val tv = LocalTv.current; val u = m.store.user; val data = m.src.live; val split = wide || tv
    val all = remember(data, u.hidden) { m.src.channels(Source.PAST) }; val favs = remember(all, u.fav) { m.src.channels(Source.FAV).filter { it.a > 0 } }
    val groups = m.src.groups; val by = remember(all) { all.groupBy { it.g } }
    val cats = remember(by, groups, favs.size) { listOf(GroupRow(Source.ALL, "Todos los canales", all.size)) + (if (favs.isEmpty()) emptyList() else listOf(GroupRow(Source.FAV, "Favoritos", favs.size))) + groups.mapNotNull { g -> by[g.id]?.let { GroupRow(g.id, g.n, it.size) } } }
    val cat = cats.firstOrNull { it.id == pg.cat } ?: cats[0]
    // En «Todos», cada grupo lleva su título.
    val parts = remember(cat, by, favs) { when (cat.id) { Source.ALL -> { val known = groups.mapTo(HashSet()) { it.id }; groups.mapNotNull { g -> by[g.id]?.let { g.n to it } } + all.filter { it.g !in known }.let { if (it.isEmpty()) emptyList() else listOf("Otros canales" to it) } }; Source.FAV -> listOf("" to favs); else -> listOf("" to by[cat.id].orEmpty()) } }
    fun pick(g: GroupRow) { if (g.id != pg.cat) { pg.cat = g.id; pg.last = ""; pg.grid.requestScrollToItem(0) } }
    val enter = remember { FocusRequester() }; val first = parts.firstOrNull()?.second?.firstOrNull()?.k; val aim = pg.last.ifEmpty { first }
    val rows = m.caView(tv) == "list"; var was by remember { mutableStateOf(rows) }
    // Al cambiar la vista, el canal elegido sigue a la vista y con el foco.
    LaunchedEffect(rows) { if (was != rows) { was = rows; var i = 0; parts.forEach { (_, l) -> if (parts.size > 1) i++; val j = l.indexOfFirst { it.k == aim }; if (j >= 0) { pg.grid.scrollToItem((i + j - if (rows) 2 else 0).coerceAtLeast(0)); if (tv) { withFrameNanos {}; runCatching { enter.requestFocus() } }; return@LaunchedEffect }; i += l.size } } }
    if (tv && pg.back) LaunchedEffect(Unit) { pg.back = false; withFrameNanos {}; runCatching { enter.requestFocus() } }

    @Composable fun tiles(modifier: Modifier) = if (all.isEmpty()) Blank("Sin canales", "Los grupos con programas anteriores están ocultos. Puede mostrarlos en Ajustes.", modifier) else
        LazyVerticalGrid(if (rows) GridCells.Fixed(1) else GridCells.Adaptive(if (tv) 118.dp else if (split) 132.dp else 104.dp), modifier.then(if (tv) Modifier.focusProperties { onEnter = { runCatching { enter.requestFocus() } } }.focusGroup() else Modifier).bar(pg.grid), pg.grid, PaddingValues(start = if (rows && !tv) 0.dp else if (split) 12.dp else 20.dp, end = if (tv) 40.dp else if (rows) 0.dp else 20.dp, top = if (split) 20.dp else 4.dp, bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(if (rows) 0.dp else 10.dp)) {
            parts.forEachIndexed { i, (n, l) ->
                if (parts.size > 1) item("t$i", { GridItemSpan(maxLineSpan) }, "título") { Line(n, type.titleMediumEmphasized, modifier = Modifier.padding(start = if (!rows) 0.dp else if (tv) 14.dp else 20.dp, top = if (i == 0) 2.dp else 14.dp, bottom = if (rows) 6.dp else 2.dp)) }
                items(l, { it.k }, contentType = { if (rows) "fila" else "canal" }) { c -> CartaItem(m, c, rows, (if (c.k == aim) Modifier.focusRequester(enter) else Modifier).onFocusChanged { if (it.isFocused) pg.last = c.k }) { pg.last = c.k; pg.back = true; m.showArchive(c) } }
            }
        }
    if (split) Row(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding()) {
        SideList(cats, cat, { it.id }, ::pick, Modifier.width(if (tv) 268.dp else 300.dp).padding(start = if (tv) 28.dp else 0.dp), { CartaHead(m, "TV a la carta") }) { g -> Line(g.n, if (g == cat) type.titleMediumEmphasized else type.titleMedium, modifier = Modifier.weight(1f)); Text(num(g.c ?: 0), color = color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) }
        tiles(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().page().topPadding()) {
        CartaHead(m, "TV a la carta"); val row = rememberLazyListState(); LaunchedEffect(cat.id) { row.reveal(cats.indexOf(cat)) }
        LazyRow(Modifier.padding(vertical = 6.dp).sideways(row, true), row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(cats, { it.id }) { g -> Pill(if (g.id == Source.ALL) "Todos" else g.n, g == cat, icon = if (g.id == Source.FAV) Icons.Rounded.Star else null, count = g.c.takeIf { g == cat }) { pick(g) } } }
        tiles(Modifier.fillMaxSize())
    }
}
@Composable private fun CartaHead(m: AppModel, title: String) = if (LocalTv.current) Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 30.dp, bottom = 16.dp)) { Text(title, style = type.headlineMediumEmphasized); HoldHint("añadir a favoritos o cambiar la vista", Modifier.padding(top = 8.dp)) }
    else Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") { m.back() }; Line(title, type.headlineSmallEmphasized, modifier = Modifier.weight(1f))
        RoundIcon(if (m.caView(false) == "grid") Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.ViewList, "Cambiar la vista", solid = true) { m.chooseCaView() } }

/** En cuadrícula, el logo manda y debajo va el nombre en una o dos líneas; en lista, una fila con los días disponibles. */
@Composable private fun CartaItem(m: AppModel, c: Channel, row: Boolean, modifier: Modifier, click: () -> Unit) {
    val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc; val fav = m.isFav(c)
    val more = { m.sheet = Sheet(c.n, listOf(Option("Programas anteriores", m.daysText(c), main = true, act = click), Option("Ver en directo") { m.watchLive(c) }, Option(if (fav) "Quitar de favoritos" else "Añadir a favoritos") { m.toggleFav(c) }, Option("Cambiar la vista", CA_VIEWS.first { it.first == m.store.settings.vca }.second) { m.chooseCaView() })) }
    if (row) return ItemRow(modifier, hold = more, holdLabel = "Más opciones", click = click) {
        ChannelLogo(c.l, c.n, Modifier.size(if (tv) 44.dp else 52.dp))
        Column(Modifier.weight(1f)) { Line(c.n, type.titleMediumEmphasized); Line(m.daysText(c), type.bodyMedium, color.onSurfaceVariant, Modifier.padding(top = 1.dp)) }
        if (fav) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(16.dp), tint = color.onSurfaceVariant)
    }
    Lit(lit) { Column(modifier.fillMaxWidth().picked(lit, MaterialTheme.shapes.large, brand.cell).menu(more).combinedClickable(src, if (tv) null else LocalIndication.current, onLongClickLabel = "Más opciones", onLongClick = more, onClick = click).padding(8.dp)) {
        Box { ChannelLogo(c.l, c.n, Modifier.fillMaxWidth().height(if (tv) 58.dp else 66.dp)); if (fav) Icon(Icons.Rounded.Star, "Favorito", Modifier.align(Alignment.TopEnd).size(13.dp), tint = color.onSurfaceVariant) }
        Text(c.n, Modifier.padding(start = 3.dp, end = 3.dp, top = 7.dp, bottom = 1.dp), style = if (tv) type.bodyMediumEmphasized else type.titleSmallEmphasized, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    } }
}

/** Parte del día en que empieza un programa. */
fun dayPart(t: Long): String { val h = java.util.Calendar.getInstance().run { timeInMillis = t; get(java.util.Calendar.HOUR_OF_DAY) }; return if (h < 6) "Madrugada" else if (h < 14) "Mañana" else if (h < 21) "Tarde" else "Noche" }

/** Programas anteriores de un canal: un día cada vez, en el orden en que se emitieron. El de hoy se abre por el final, que es lo último emitido. */
@Composable fun PastScreen(m: AppModel, pg: Page.Past, wide: Boolean) {
    val c = pg.ch; val tv = LocalTv.current; val split = wide || tv; val now = rememberNow(); val num = type.titleMediumEmphasized.copy(fontFeatureSettings = TNUM)
    LaunchedEffect(c.k) { if (pg.list == null) pg.list = m.epg.full(c) }
    val days = remember(c.a, dayStart(0, now)) { (0..c.a).filter { dayStart(it - 1, now) > now - c.a * 86_400_000L + 600_000 } }
    val list = remember(pg.list, pg.back, now) { pg.list?.let { archiveDay(it, c.a, pg.back, now) } }
    val rows = remember(list) { buildList<Any> { var part = ""; list?.forEach { p -> dayPart(p.start).let { if (it != part) { part = it; add(it) } }; add(p) } } }
    val row = rememberLazyListState(); val ls = rememberLazyListState(); val enter = remember { FocusRequester() }
    val rest = if (pg.back == 0) list?.lastOrNull()?.start else list?.firstOrNull()?.start; val aim = pg.last.takeIf { l -> list?.any { it.start == l } == true } ?: rest
    fun day(i: Int) { if (i != pg.back) { pg.back = i; pg.last = 0 } }
    // Al volver del reproductor, la fila de la que se salió sigue a la vista y, en la tele, con el foco.
    LaunchedEffect(list == null, pg.back) { if (list == null) return@LaunchedEffect; if (!split) row.reveal(days.indexOf(pg.back).coerceAtLeast(0))
        val i = rows.indexOfFirst { it is Programme && it.start == aim }; ls.scrollToItem(if (pg.last == 0L && pg.back > 0) 0 else (i - 3).coerceAtLeast(0))
        if (tv && pg.play) { pg.play = false; withFrameNanos {}; runCatching { enter.requestFocus() } } }

    @Composable fun programmes(modifier: Modifier) {
        if (list == null) return Loading(modifier); if (list.isEmpty()) return Blank("Sin programas", "No hay programas disponibles este día.", modifier)
        LazyColumn(modifier.then(if (tv) Modifier.focusProperties { onEnter = { runCatching { enter.requestFocus() } } }.focusGroup() else Modifier).bar(ls), ls, contentPadding = PaddingValues(start = if (tv) 12.dp else 0.dp, end = if (tv) 40.dp else 0.dp, top = if (split) 20.dp else 0.dp, bottom = 40.dp)) {
            items(rows, { if (it is Programme) it.start else it }, { it is Programme }) { p ->
                if (p !is Programme) return@items Line(p as String, type.titleSmallEmphasized, color.onSurfaceVariant, Modifier.padding(start = if (tv) 14.dp else 28.dp, top = 14.dp, bottom = 6.dp))
                var near by remember { mutableStateOf(false) }; val live = p.end > now; val more = { pg.last = p.start; pg.play = true; m.showProgramme(c, p) }
                ItemRow((if (p.start == aim) Modifier.focusRequester(enter) else Modifier).onFocusChanged { near = it.isFocused; if (near) pg.last = p.start }, hold = more, holdLabel = "Detalles del programa", click = { pg.last = p.start; pg.play = true; m.playArchive(c, p) }) {
                    Column(Modifier.widthIn(min = if (m.store.settings.h12) 84.dp else 52.dp)) { Text(time(p.start), color = if (live) brand.now else color.onSurface, style = num); Text(time(p.end), color = color.onSurfaceVariant, style = type.bodySmall.copy(fontFeatureSettings = TNUM)) }
                    Column(Modifier.weight(1f)) { Line(p.title, type.titleMedium, lines = 2)
                        Line(if (live) "En emisión. Ver desde el principio" else mins(p.end - p.start), type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 2.dp))
                        if (p.desc.isNotEmpty()) Line(p.desc, type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 2.dp), if (tv && near) 5 else 2) }
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp), tint = color.onSurfaceVariant)
                }
            }
        }
    }
    @Composable fun head() = Row(Modifier.padding(start = if (tv) 14.dp else 8.dp, end = if (split) 8.dp else 12.dp, top = if (tv) 30.dp else 6.dp, bottom = if (tv) 18.dp else 6.dp), Arrangement.spacedBy(if (tv) 14.dp else 10.dp), Alignment.CenterVertically) {
        if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") { m.back() }
        ChannelLogo(c.l, c.n, Modifier.size(48.dp))
        Column(Modifier.weight(1f)) { Line(c.n, if (split) type.titleMediumEmphasized else type.titleLargeEmphasized, lines = if (split) 2 else 1); Line(m.daysText(c), type.bodyMedium, color.onSurfaceVariant) }
        if (!tv) RoundIcon(Icons.Rounded.LiveTv, "Ver en directo") { m.watchLive(c) }
    }
    fun name(d: Int) = dayName(dayStart(d, now) + 43_200_000, now)
    if (split) Row(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding()) {
        SideList(days, pg.back, { it }, ::day, Modifier.width(if (tv) 268.dp else 300.dp).padding(start = if (tv) 28.dp else 0.dp), { head(); if (tv) HoldHint("ver los detalles", Modifier.padding(start = 14.dp, bottom = 14.dp)) }) { d -> Line(name(d), if (d == pg.back) type.titleMediumEmphasized else type.titleMedium) }
        programmes(Modifier.weight(1f).fillMaxHeight())
    } else Column(Modifier.fillMaxSize().page().topPadding()) {
        head()
        LazyRow(Modifier.padding(vertical = 6.dp).sideways(row, true), row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(days) { d -> Pill(name(d), d == pg.back) { day(d) } } }
        programmes(Modifier.fillMaxSize())
    }
}
