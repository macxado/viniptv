package es.macxado.viniptv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*

/** Programas anteriores de un canal: un día cada vez, de lo más reciente a lo más antiguo. */
@Composable fun PastScreen(m: AppModel, pg: Page.Past) {
    val c = pg.ch; val tv = LocalTv.current; val now = rememberNow(); val side = if (tv) 28.dp else 0.dp; val num = type.titleMediumEmphasized.copy(fontFeatureSettings = TNUM)
    LaunchedEffect(c.k) { if (pg.list == null) pg.list = m.epg.full(c) }
    val days = remember(c.a, dayStart(0, now)) { (0..c.a).filter { dayStart(it - 1, now) > now - c.a * 86_400_000L + 600_000 } }
    val list = remember(pg.list, pg.back, now) { pg.list?.let { archiveDay(it, c.a, pg.back, now) } }
    val row = rememberLazyListState(); val ls = rememberLazyListState(); val fr = remember { FocusRequester() }
    fun day(i: Int) { pg.back = i; pg.last = 0; ls.requestScrollToItem(0) }
    // Al volver del reproductor, la fila de la que se salió sigue a la vista y, en la tele, con el foco.
    LaunchedEffect(list == null) { row.reveal(days.indexOf(pg.back).coerceAtLeast(0)); val i = list?.indexOfFirst { it.start == pg.last } ?: -1; if (i >= 0) { ls.scrollToItem((i - 2).coerceAtLeast(0)); if (tv) { withFrameNanos {}; runCatching { fr.requestFocus() } } } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 20.dp else 4.dp).padding(horizontal = side)) {
        Row(Modifier.padding(start = if (tv) 20.dp else 8.dp, end = 20.dp), Arrangement.spacedBy(if (tv) 18.dp else 12.dp), Alignment.CenterVertically) {
            if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver") { m.back() }
            ChannelLogo(c.l, c.n, Modifier.size(if (tv) 52.dp else 48.dp))
            Column(Modifier.weight(1f)) { val t = "Programas anteriores"; Line(if (tv) t else c.n, if (tv) type.headlineSmallEmphasized else type.titleLargeEmphasized); Line(if (tv) c.n else t, type.bodyMedium, color.onSurfaceVariant) }
            if (!tv) RoundIcon(Icons.Rounded.LiveTv, "Ver en directo") { m.pages.clear(); m.go(Tab.LIVE); m.tune(c) }
        }
        LazyRow(Modifier.padding(top = 14.dp, bottom = 8.dp).sideways(row, true), row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(days) { d -> Pill(dayName(dayStart(d, now) + 43_200_000), d == pg.back) { day(d) } } }
        if (list == null) return@Column Loading(Modifier.fillMaxWidth().height(260.dp))
        if (list.isEmpty()) return@Column Blank("Sin programas", "No hay programas disponibles este día.")
        LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 40.dp)) { items(list, { it.start }) { p ->
            var near by remember { mutableStateOf(false) }; val live = p.end > now; val more = { pg.last = p.start; m.showProgramme(c, p) }
            ItemRow((if (p.start == pg.last) Modifier.focusRequester(fr) else Modifier).onFocusChanged { near = it.isFocused }, hold = more, holdLabel = "Detalles del programa", click = { pg.last = p.start; m.playArchive(c, p) }) {
                Text(time(p.start), Modifier.widthIn(min = if (m.store.settings.h12) 84.dp else 52.dp), if (live) color.onSurface else color.secondary, style = num)
                Column(Modifier.weight(1f)) { Line(p.title, type.titleMedium, lines = 2)
                    Line(if (live) "En emisión. Ver desde el principio" else mins(p.end - p.start), type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 2.dp))
                    if (p.desc.isNotEmpty()) Line(p.desc, type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 2.dp), if (tv && near) 5 else 2) }
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp), tint = color.onSurfaceVariant)
            }
        } }
    }
}
