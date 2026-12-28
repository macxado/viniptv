package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val CATS_TOP = "@top"; const val CATS_FAV = "@fav"; const val CATS_DL = "@descargas"
/** Lo que hay que recordar al ir y volver de una ficha o de otra pestaña. */
class LibState { var cats by mutableStateOf<List<Group>?>(null); var cat by mutableStateOf(""); var items by mutableStateOf<List<VodItem>?>(null); var loaded = ""; var err by mutableStateOf(""); var retry by mutableIntStateOf(0); var of: Any? = null; var last = ""; val grid = LazyGridState()
    /** «Para ti». [auto]: se abrió sola, así que si no hay nada se pasa al primer grupo. */ var shelves by mutableStateOf<List<Shelf>?>(null); internal var shelvesOf: Any? = null; internal var auto = false
    /* En la tele. [menu]: categorías abiertas, con la fila [mi]; [back]: se salió de ellas al menú principal; [jump]: llevar el foco al primer título en cuanto lo haya. */
    var menu by mutableStateOf(false); var mi by mutableIntStateOf(0); var back = false; var ask = false; var jump by mutableStateOf(false)
    fun hold(fr: FocusRequester) { ask = true; runCatching { fr.requestFocus() } }
    fun pick(m: AppModel, kind: String, g: GroupRow) { if (g.id == CATS_DL) { menu = false; last = ""; m.pages += Page.Downloads } else go(m, kind, g.id) { menu = false; last = ""; jump = true } }
    /** Cambia de categoría; si está bloqueada, con el PIN. */
    fun go(m: AppModel, kind: String, id: String, then: () -> Unit = {}) { val g = cats?.firstOrNull { it.id == id }; m.openCat(if (g == null) "" else m.src.gkey(kind, g)) { auto = false; cat = id; then() } }
}
/** Categorías de una videoteca en la tele, con el mismo panel que los grupos de Directo. */
fun libRows(m: AppModel, kind: String, s: LibState): List<GroupRow> = (if (m.extra.tmdb) listOf(GroupRow(CATS_TOP, "Para ti", null)) else emptyList()) + listOf(GroupRow(CATS_FAV, "Favoritos", m.store.user.vfav.count { it.kind == kind && m.src.seesItem(kind, it.it) }), GroupRow(CATS_DL, "Descargas", m.downloads.count { it.kind == kind })) + m.src.shown(kind, m.src.dress(kind, s.cats.orEmpty())).map { GroupRow(it.id, it.n, it.c.takeIf { n -> n > 0 }, m.src.locked(m.src.gkey(kind, it))) }

@Composable fun LibraryScreen(m: AppModel, kind: String, s: LibState, bottom: Dp) {
    val data = m.src.live; val forYou = m.extra.tmdb; val see = m.src.view
    fun first(l: List<Group>) = m.src.shown(kind, m.src.dress(kind, l)).firstOrNull { !m.src.closed(m.src.gkey(kind, it)) }?.id ?: CATS_FAV
    if (m.kid) LaunchedEffect(data) { m.src.place(kind, VodItem("", "")) }
    LaunchedEffect(s.cat, data, see, s.retry, s.cats != null) {
        if (s.cat != CATS_TOP || data == null || s.cats == null) return@LaunchedEffect; val now = listOf(System.identityHashCode(data), see, m.store.user.prog.values.filter { it.kind == kind }.sortedByDescending { it.at }.take(4).map { it.it.id }); if (s.shelvesOf == now && s.shelves != null) return@LaunchedEffect
        s.err = ""; if (s.shelvesOf != now) s.shelves = null
        try { s.shelves = m.extra.forYou(kind); s.shelvesOf = now } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("TMDB", e); if (!s.auto) s.err = e.message ?: "No se pudo cargar" }
        if (s.auto && s.shelves.isNullOrEmpty()) { s.auto = false; s.cat = first(s.cats.orEmpty()) }
    }
    LaunchedEffect(data, s.retry) {
        if (data == null) return@LaunchedEffect; if (s.of !== data) { s.of = data; s.cats = null; s.cat = ""; s.items = null; s.loaded = ""; s.shelves = null }
        if (s.cats == null) try { s.err = ""; val c = m.src.vodCats(kind); s.cats = c; if (s.cat.isEmpty()) { s.auto = forYou; s.cat = if (forYou) CATS_TOP else first(c) } } catch (e: CancellationException) { throw e } catch (e: Exception) { s.err = e.message ?: "No se pudo cargar" }
    }
    LaunchedEffect(s.cat, s.cats, s.retry) {
        if (s.cat.isEmpty() || s.cat == CATS_FAV || s.cat == CATS_TOP || s.loaded == s.cat || s.cats == null) return@LaunchedEffect
        s.items = null; s.err = ""
        try { s.items = m.src.vodItems(kind, s.cat); s.loaded = s.cat; s.grid.scrollToItem(0) } catch (e: CancellationException) { throw e } catch (e: Exception) { s.err = e.message ?: "No se pudo cargar" }
    }
    val u = m.store.user; val going = remember(u.prog, kind, see) { m.goingOn(kind) }; val favs = remember(u.vfav, kind, see) { u.vfav.filter { it.kind == kind && m.src.seesItem(kind, it.it) }.map { it.it } }; val favIds = remember(favs) { favs.mapTo(HashSet()) { it.id } }
    // Al salir de un grupo bloqueado se cierra: al volver no puede seguir a la vista.
    val shut = s.cats?.firstOrNull { it.id == s.cat }?.let { m.src.closed(m.src.gkey(kind, it)) } == true; val list = if (s.cat == CATS_FAV) favs else if (s.cat == CATS_TOP) s.shelves?.flatMap { it.items } else if (shut) null else s.items
    val cats = remember(s.cats, see, u.names, u.pins) { m.src.shown(kind, m.src.dress(kind, s.cats.orEmpty())) }; val many = cats.size > 1; val row = rememberLazyListState(); val past = rememberLazyListState()
    // Con la lista de ahora, no con la de este dibujado: puede haber llegado entre medias.
    LaunchedEffect(cats, shut, forYou) { val l = s.cats ?: return@LaunchedEffect; val on = m.src.shown(kind, m.src.dress(kind, l)); if (s.cat.isNotEmpty() && s.cat != CATS_FAV && (if (s.cat == CATS_TOP) !forYou else shut || on.none { it.id == s.cat })) s.cat = first(l) }
    LaunchedEffect(s.cat, cats.size) { val i = cats.indexOfFirst { it.id == s.cat }; if (i >= 0) row.reveal(i + (if (many) 3 else 2) + if (forYou) 1 else 0) }
    val tv = LocalTv.current; val view = m.store.settings.vvod; val rows = view == "list"; val small = view == "small"; val gap = if (rows) 0.dp else if (tv) 18.dp else if (small) 8.dp else 12.dp
    val top = remember { FocusRequester() }; val home = tv && s.cat == CATS_TOP      // en la tele, «Para ti» va junto al título: así cabe todo sin desplazar
    if (tv) LaunchedEffect(s.jump, list) { if (!s.jump || list == null) return@LaunchedEffect; if (list.isNotEmpty()) { s.grid.scrollToItem(0); withFrameNanos {}; if (!runCatching { top.requestFocus() }.getOrDefault(false)) { s.grid.scrollToItem(if (going.isEmpty()) 1 else 2); withFrameNanos {}; runCatching { top.requestFocus() } } }; s.jump = false }
    // [side]: en el ordenador, con las categorías en su columna, arriba solo queda el nombre de la elegida.
    @Composable fun grid(side: Boolean, big: Dp = 150.dp) = LazyVerticalGrid(if (rows) GridCells.Adaptive(if (tv) 380.dp else 320.dp) else GridCells.Adaptive(if (tv) (if (small) 86.dp else 116.dp) else if (PC) (if (small) 104.dp else big) else if (small) 78.dp else 108.dp), Modifier.fillMaxSize().then(if (side) Modifier else Modifier.topPadding()).bar(s.grid), s.grid, contentPadding = PaddingValues(start = 20.dp, end = if (tv) 40.dp else 20.dp, bottom = bottom + 20.dp), horizontalArrangement = Arrangement.spacedBy(if (rows && tv) 18.dp else gap), verticalArrangement = Arrangement.spacedBy(if (rows) 0.dp else if (small) 12.dp else 18.dp)) {
        val low = if (rows) 18.dp else 0.dp
        if (side) item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(2.dp)) }
        else item(span = { GridItemSpan(maxLineSpan) }) { Row(Modifier.padding(top = if (tv) 24.dp else 16.dp, bottom = low), verticalAlignment = Alignment.CenterVertically) { Box(if (home) Modifier else Modifier.weight(1f)) { HomeTitle(m, if (kind == MOVIE) "Películas" else "Series", if (tv) type.headlineMediumEmphasized else type.headlineLargeEmphasized) }
            if (home) Row(Modifier.padding(start = 18.dp, top = 4.dp).weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { LeftMark(); Text("Para ti", color = color.secondary, style = type.titleMediumEmphasized) }
            if (!tv) LocalSeek.current?.let { RoundIcon(Icons.Rounded.Search, "Buscar", Modifier.padding(end = 8.dp), solid = true, click = it) }
            if (tv) HoldHint("añadir a favoritos o cambiar la vista") else RoundIcon(if (rows) Icons.AutoMirrored.Rounded.ViewList else if (small) Icons.Rounded.GridOn else Icons.Rounded.GridView, "Cambiar la vista", solid = true) { m.chooseVodView() } } }
        if (going.isNotEmpty()) item("seguir", { GridItemSpan(maxLineSpan) }) { Column(Modifier.padding(bottom = low)) {
            Text("Continuar viendo", style = type.titleMediumEmphasized, modifier = Modifier.padding(bottom = if (tv) 6.dp else 10.dp))
            LazyRow(Modifier.bleed(20.dp, if (tv) 40.dp else 20.dp).sideways(past), past, contentPadding = PaddingValues(start = 20.dp, end = if (tv) 40.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(going, { it.it.id }) { p -> GoingCard(m, kind, p) } }
        } }
        if (home) Unit else if (tv || side) item("grupo", { GridItemSpan(maxLineSpan) }) { Row(Modifier.padding(bottom = low / 2), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { if (tv) LeftMark(); Line(if (s.cat == CATS_FAV) "Favoritos" else if (s.cat == CATS_TOP) "Para ti" else cats.firstOrNull { it.id == s.cat }?.n.orEmpty(), type.titleMediumEmphasized); if (!list.isNullOrEmpty() && s.cat != CATS_TOP) Text(many(list.size, "título", "títulos"), color = color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) } }
        else item("grupos", { GridItemSpan(maxLineSpan) }) { LazyRow(Modifier.padding(bottom = low / 2).bleed(20.dp).sideways(row), row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (forYou) item(CATS_TOP) { Pill("Para ti", s.cat == CATS_TOP, icon = Icons.Rounded.AutoAwesome) { s.go(m, kind, CATS_TOP) } }
            item { Pill("Favoritos", s.cat == CATS_FAV, icon = Icons.Rounded.Star) { s.go(m, kind, CATS_FAV) } }
            item("@descargas") { Pill("Descargas", false, icon = Icons.Rounded.Download, count = m.downloads.count { it.kind == kind }.takeIf { it > 0 }) { m.pages += Page.Downloads } }
            if (many) item("@grupos") { Pill("Grupos", false, icon = Icons.Rounded.UnfoldMore) { m.pickGroup(kind, cats, s.cat) { s.go(m, kind, it) } } }
            items(cats, { it.id }) { c -> Pill(c.n, s.cat == c.id, icon = Icons.Rounded.Lock.takeIf { m.src.locked(m.src.gkey(kind, c)) }) { s.go(m, kind, c.id) } }
        } }
        when {
            s.err.isNotEmpty() && s.cat != CATS_FAV -> item(span = { GridItemSpan(maxLineSpan) }) { Blank("No se pudo cargar", s.err, Modifier.bleed(12.dp), "Reintentar") { s.retry++ } }
            list == null -> item(span = { GridItemSpan(maxLineSpan) }) { Loading(Modifier.fillMaxWidth().height(260.dp)) }
            s.cat == CATS_TOP && !list.isEmpty() -> s.shelves.orEmpty().forEachIndexed { i, h -> item("para$i", { GridItemSpan(maxLineSpan) }) { ShelfRow(m, kind, h, s, if (tv && i == 0) Modifier.focusRequester(top) else Modifier, Modifier.padding(top = if (i == 0) 4.dp else 14.dp, bottom = low)) } }
            list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { Blank(if (s.cat == CATS_FAV) "Sin favoritos" else if (s.cat == CATS_TOP) "Todavía nada" else "Grupo vacío", if (s.cat == CATS_TOP) "Tu lista no tiene lo más visto de hoy." else if (s.cat == CATS_FAV) if (PC) "Haz clic con el botón derecho en una carátula para añadirla." else if (tv) "Mantén pulsado OK sobre un título para añadirlo." else "Mantén pulsada una carátula para añadirla." else "El servidor no ofrece títulos en este grupo.", Modifier.bleed(12.dp)) }
            else -> itemsIndexed(list, { _, x -> x.id }, contentType = { _, _ -> view }) { i, x -> val at = if (tv && i == 0) Modifier.focusRequester(top) else Modifier
                val hold = { m.sheet = Sheet(x.n, listOfNotNull(Option(if (m.isFav(kind, x)) "Quitar de favoritos" else "Añadir a favoritos", icon = if (m.isFav(kind, x)) Icons.Rounded.Star else Icons.Rounded.StarBorder) { m.toggleFav(kind, x) }, if (tv) Option("Cambiar la vista", VOD_VIEWS.first { it.first == view }.second, icon = Icons.Rounded.GridView) { m.chooseVodView() } else null)) }; val open = { s.last = x.id; m.openInfo(kind, x) }
                val res = m.res(x); if (rows) VodRow(x, x.id in favIds, x.id == s.last, hold, res, at, click = open) else PosterCard(x, x.id in favIds, x.id == s.last, hold, at, small = small, res = res, click = open)
            }
        }
    }
    if (tv || !PC) return TvScrolls(TV_ROWS, tv) { grid(false) }
    BoxWithConstraints { val side = maxWidth >= SIDE
        if (!side) grid(false) else Row(Modifier.fillMaxSize().topPadding()) {
            SideGroups(libRows(m, kind, s), s.cat, if (kind == MOVIE) "Películas" else "Series", tool = { RoundIcon(if (rows) Icons.AutoMirrored.Rounded.ViewList else if (small) Icons.Rounded.GridOn else Icons.Rounded.GridView, "Cambiar la vista", solid = true) { m.chooseVodView() } }) { if (it.id == CATS_DL) m.pages += Page.Downloads else s.go(m, kind, it.id) }
            Box(Modifier.weight(1f).padding(top = 12.dp)) { grid(true, ((this@BoxWithConstraints.maxWidth - 272.dp) / 11).coerceIn(150.dp, 200.dp)) }
        } }
}
/** Deja que una fila horizontal llegue a los bordes de la pantalla dentro de una rejilla con margen. */
internal fun Modifier.bleed(d: Dp, end: Dp = d) = layout { ms, c ->
    val e = d.roundToPx(); val w = c.maxWidth + e + end.roundToPx(); val p = ms.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-e, 0) }
}

/** En la tele la carátula enfocada crece y se rodea de marfil. [back] devuelve el foco a la que se abrió por última vez. */
@Composable fun PosterCard(x: VodItem, fav: Boolean, back: Boolean = false, hold: () -> Unit, modifier: Modifier = Modifier, small: Boolean = false, res: String = "", click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val tv = LocalTv.current; val foc by src.collectIsFocusedAsState(); val lit = tv && foc; val k by animateFloatAsState(if (down) .95f else if (lit) 1.06f else 1f, motion.fastSpatialSpec(), label = "pulsar")
    val fr = remember { FocusRequester() }; if (tv && back) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { fr.requestFocus() } }
    val sh = MaterialTheme.shapes.medium; val ring = color.primary
    Column(modifier.focusRequester(fr).menu(hold).hover().combinedClickable(src, null, onLongClickLabel = "Favoritos", onLongClick = hold, onClick = click)) {
        Box(Modifier.graphicsLayer { scaleX = k; scaleY = k }) { Poster(x.l, titleOf(x.n), Modifier.fillMaxWidth().then(if (lit) Modifier.border(3.dp, ring, sh) else Modifier))
            if (fav) Icon(Icons.Rounded.Star, "Favorito", Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = .6f), MaterialTheme.shapes.small).padding(4.dp).size(14.dp), tint = Color.White)
            if (res.isNotEmpty()) ResMark(res, Modifier.align(Alignment.TopStart).padding(7.dp)) }
        Line(titleOf(x.n), if (lit) type.titleSmallEmphasized else type.titleSmall, if (tv && !lit) color.secondary else Color.Unspecified, Modifier.padding(top = if (tv) 11.dp else 8.dp))
        if (!small) Line(facts(x), type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant)
    }
}
private fun facts(x: VodItem) = listOf(x.y, if (x.r > 0) "★ " + rating(x.r) else "").filter { it.isNotEmpty() }.joinToString("  ")
/** Lleva la fila de grupos hasta el elegido solo si no se ve entero, para no esconder «Grupos». */
internal suspend fun LazyListState.reveal(i: Int) { withFrameNanos {}; val v = layoutInfo.visibleItemsInfo.find { it.index == i }; if (v == null || v.offset < 0 || v.offset + v.size > layoutInfo.viewportEndOffset) animateScrollToItem(i, -60) }

@Composable private fun VodRow(x: VodItem, fav: Boolean, back: Boolean, hold: () -> Unit, res: String, modifier: Modifier = Modifier, click: () -> Unit) {
    val fr = remember { FocusRequester() }; if (LocalTv.current && back) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { fr.requestFocus() } }
    ItemRow(modifier.focusRequester(fr), hold = hold, holdLabel = "Más opciones", click = click) {
        Poster(x.l, "", Modifier.width(44.dp), MaterialTheme.shapes.small)
        Column(Modifier.weight(1f)) { Line(titleOf(x.n), type.titleMedium, lines = 2); val f = listOf(res, facts(x)).filter { it.isNotEmpty() }.joinToString("  ·  "); if (f.isNotEmpty()) Line(f, type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.padding(top = 2.dp)) }
        if (fav) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(16.dp), tint = color.onSurfaceVariant)
    }
}
@Composable private fun GoingCard(m: AppModel, kind: String, p: Progress) { val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = LocalTv.current && foc; val quit = { m.sheet = Sheet(p.it.n, listOf(Option("Quitar de Continuar viendo", icon = Icons.Rounded.Close) { m.forget(kind, p.it) })) }
  Lit(lit) { Row(Modifier.width(288.dp).picked(lit, MaterialTheme.shapes.large, color.surfaceContainer).menu(quit).combinedClickable(src, if (LocalTv.current) null else LocalIndication.current, onLongClickLabel = "Más opciones", onLongClick = quit) { m.openInfo(kind, p.it) }.padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Poster(p.it.l, titleOf(p.it.n), Modifier.width(if (LocalTv.current) 48.dp else 62.dp), MaterialTheme.shapes.small)      // en la tele, más baja: así cabe también la primera fila de abajo
    Column(Modifier.weight(1f)) {
        Line(titleOf(p.it.n), if (LocalTv.current) type.titleSmallEmphasized else type.titleMediumEmphasized, lines = 2)
        Line(if (p.e > 0) "Temporada ${p.s}, episodio ${p.e}" else if (p.d > 0) "Quedan ${mins(p.d - p.t)}" else "", type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 3.dp))
        if (p.d > 0) Meter(p.t.toFloat() / p.d, Modifier.padding(top = 10.dp).fillMaxWidth(), color.primary)
    }
  } }
}

/* ---- Ficha ---- */
@Composable fun InfoScreen(m: AppModel, pg: Page.Info, wide: Boolean) {
    val kind = pg.kind; val x = pg.item; var raw by remember(x.id) { mutableStateOf<Detail?>(null) }; var net by remember(x.id) { mutableStateOf(m.extra.known(kind, x)) }; val d = remember(raw, net) { raw?.with(net) }; var err by remember(x.id) { mutableStateOf("") }; var sea by remember(x.id) { mutableIntStateOf(-1) }; var try_ by remember { mutableIntStateOf(0) }
    val u = m.store.user; val eps = remember(d) { d?.seasons?.flatMap { it.eps }.orEmpty() }
    val at = remember(eps, u.prog) { eps.indices.filter { i -> u.prog[eps[i].id]?.let { !it.done } == true }.maxByOrNull { u.prog[eps[it].id]!!.at } ?: -1 }
    LaunchedEffect(x.id, try_) { err = ""; try { raw = m.src.detail(kind, x) } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "No se pudo cargar"; if (kind == MOVIE) raw = Detail() }; if (raw == null || kind == MOVIE && err.isNotEmpty()) m.dl.detail(m.src.playlist?.id, kind, x.id)?.let { raw = it } }
    LaunchedEffect(x.id, raw != null) { val r = raw; if (r != null && m.extra.tmdb) try { net = m.extra.of(kind, x, r.tmdb) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("TMDB", e) } }
    LaunchedEffect(d) { if (sea < 0 && d != null) sea = if (at >= 0) d!!.seasons.indexOfFirst { eps[at] in it.eps }.coerceAtLeast(0) else 0 }
    fun play(i: Int) { val g = u.prog[eps[i].id]; m.playEpisode(x, eps, i, if (g != null && !g.done) g.t else 0) }
    // Calidad: la que da el servidor o, si no la da, la de la cabecera del archivo. No se lee mientras hay algo en marcha: muchas cuentas admiten una sola conexión.
    val next = if (kind == SERIES) eps.getOrNull(at.coerceAtLeast(0)) else null; val key = next?.id ?: x.id
    val tech = (if (kind == MOVIE) d?.tech else next?.tech) ?: m.src.tech[key]
    val busy = m.lineBusy
    LaunchedEffect(key, d != null, busy) { if (d == null || tech != null || busy || kind == SERIES && next == null) return@LaunchedEffect; delay(350); m.probe(x, d, next) }
    val tv = LocalTv.current; val first = remember { FocusRequester() }; val ico = if (tv) 46.dp else 56.dp
    // Muchos proveedores dan imágenes que ya no existen: se pasa a la siguiente.
    var dead by remember(x.id) { mutableStateOf(emptySet<String>()) }; val pic = listOf(d?.backdrop.orEmpty(), net?.back.orEmpty(), d?.l.orEmpty(), x.l).firstOrNull { it.isNotEmpty() && it !in dead }.orEmpty(); val cover = listOf(d?.l.orEmpty(), x.l, net?.pic.orEmpty()).firstOrNull { it.isNotEmpty() && it !in dead }.orEmpty()
    val people = net?.cast.orEmpty(); val notes = net?.let { listOf(if (it.im.isEmpty()) "" else "IMDb " + it.im, if (it.rt.isEmpty()) "" else "Rotten Tomatoes " + it.rt.replace("%", " %")) }.orEmpty().filter { it.isNotEmpty() }

    val sheet = d?.let { t -> listOf("Género" to t.genre, "Reparto" to if (people.isEmpty()) t.cast else "", "Dirección" to t.dir, "Vídeo" to tech?.picture().orEmpty(), "Audio" to tech?.sound().orEmpty(), "Subtítulos" to tech?.s.orEmpty().joinToString(", ")).filter { it.second.isNotEmpty() } }.orEmpty()
    @Composable fun facts() = sheet.forEach { (k, v) -> Row(Modifier.padding(top = 12.dp)) { Text(k, Modifier.width(84.dp), color.onSurfaceVariant, style = type.bodyMedium); Text(v, Modifier.weight(1f), style = type.bodyMedium, maxLines = if (tv && k != "Audio") 1 else if (PC) 8 else 3, overflow = TextOverflow.Ellipsis) } }
    /** [poster]: ancho de la carátula. [big]: ficha ancha del ordenador, con la carátula al lado de todo. [data]: los datos técnicos y el reparto, también aquí. */
    @Composable fun head(mod: Modifier, poster: Dp = if (tv) 128.dp else if (wide) 168.dp else 108.dp, big: Boolean = false, data: Boolean = true) = Row(mod, Arrangement.spacedBy(36.dp), Alignment.CenterVertically) {
      if (big) Poster(cover, titleOf(x.n), Modifier.width(poster), MaterialTheme.shapes.large) { dead = dead + cover }
      Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (!big) Poster(cover, titleOf(x.n), Modifier.width(poster), MaterialTheme.shapes.large) { dead = dead + cover }
            Column(Modifier.padding(start = if (big) 0.dp else 18.dp).weight(1f)) {
                Text(titleOf(x.n), style = if (wide && !tv) type.displaySmallEmphasized else type.headlineLargeEmphasized, maxLines = 4, overflow = TextOverflow.Ellipsis)
                val r = d?.r?.takeIf { it > 0 } ?: x.r
                Text(listOf(d?.y?.ifEmpty { null } ?: x.y, d?.dur?.takeIf { it > 0 }?.let { mins(it) }.orEmpty(), if (r > 0) "★ " + rating(r) else "").filter { it.isNotEmpty() }.joinToString("  ·  "), Modifier.padding(top = 8.dp), color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
                if (notes.isNotEmpty()) Text(notes.joinToString("  ·  "), Modifier.padding(top = 4.dp), color.onSurface, style = type.bodyMediumEmphasized.copy(fontFeatureSettings = TNUM))
                val b = tech?.badges() ?: listOf(titleRes(x.n)).filter { it.isNotEmpty() }
                if (b.isNotEmpty()) Badges(b, Modifier.padding(top = 10.dp))
            }
        }
        val own = if (kind == MOVIE) m.dl.of(m.src.playlist?.id, MOVIE, x.id) else null; val fetch = { if (own != null) m.showDownload(own) else d?.let { if (kind == MOVIE) m.downloadMovie(x, it) else m.chooseDownload(x, it, next, it.seasons.getOrNull(sea)) }; Unit }
        val g = u.prog[x.id]; val going = kind == MOVIE && g != null && !g.done && g.t > 0
        Row(Modifier.padding(top = if (big) 28.dp else 20.dp).then(if (big) Modifier.widthIn(max = 680.dp) else Modifier), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            val ready = d != null && (kind == MOVIE || eps.isNotEmpty())
            Act(when { kind == MOVIE -> if (going) "Continuar en ${clock(g.t)}" else "Reproducir"; eps.isEmpty() -> "Reproducir"; else -> eps[at.coerceAtLeast(0)].let { (if (at < 0) "Reproducir" else "Continuar") + " T${it.s} E${it.e}" } }, Modifier.weight(1f).focusRequester(first), Icons.Rounded.PlayArrow, big = true, enabled = ready) { if (kind == MOVIE) m.playMovie(x, d, if (going) g.t else 0) else play(at.coerceAtLeast(0)) }
            if (tv && ready) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { first.requestFocus() } }
            if (going) RoundIcon(Icons.Rounded.Replay, "Desde el principio", size = ico, solid = true) { m.playMovie(x, d, 0) }
            if ((tv || PC) && ready) RoundIcon(own.icon(), if (own != null) "Opciones de la descarga" else "Descargar", size = ico, solid = true, click = fetch)
            if ((tv || PC) && kind == MOVIE) SeenIcon(m, x, ico)
            if ((tv || PC) && ready && !m.kid) RoundIcon(Icons.Rounded.SmartDisplay, "Ver el tráiler en YouTube", size = ico, solid = true) { m.trailer(x, d) }
            val fav = m.isFav(kind, x); RoundIcon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (fav) "Quitar de favoritos" else "Añadir a favoritos", size = ico, solid = true) { m.toggleFav(kind, x) }
        }
        if (going && g.d > 0) Meter(g.t.toFloat() / g.d, Modifier.padding(top = 14.dp).then(if (big) Modifier.widthIn(max = 680.dp) else Modifier).fillMaxWidth(), color.primary)
        if (!tv && !PC && d != null) Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { if (!m.kid) Act("Tráiler", Modifier.weight(1f), Icons.Rounded.SmartDisplay, soft = true) { m.trailer(x, d) }
            Act(if (own == null) "Descargar" else if (own.done) "Descargada" else "Descarga", Modifier.weight(1f), own.icon(), soft = true, enabled = kind == MOVIE || eps.isNotEmpty(), click = fetch); if (kind == MOVIE) SeenIcon(m, x, 48.dp) }
        DownloadLine(m, kind, x.id, Modifier.padding(top = 14.dp).fillMaxWidth())
        d?.let { t ->
            if (t.plot.isNotEmpty()) { var more by remember { mutableStateOf(false) }; var cut by remember { mutableStateOf(false) }; val st = if (tv) type.bodyMedium else type.bodyLarge
                Text(t.plot, Modifier.padding(top = if (tv) 16.dp else 20.dp).then(if (big) Modifier.widthIn(max = 860.dp) else Modifier).then(if (tv) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null, enabled = cut || more, onClickLabel = if (more) "Ver menos" else "Ver más") { more = !more }), color.secondary, style = st, maxLines = if (more || wide && !tv) 99 else 5, overflow = TextOverflow.Ellipsis, onTextLayout = { cut = it.hasVisualOverflow })
                if (cut || more) Pill(if (tv) "Leer la sinopsis" else if (more) "Ver menos" else "Ver más", false, Modifier.padding(top = 8.dp)) { if (tv) m.sheet = Sheet(titleOf(x.n), listOf(Option("Cerrar", main = true)), body = t.plot) else more = !more } }
            if (data) facts()
            if (people.isNotEmpty()) CastRow(m, people, Modifier.padding(top = if (tv) 16.dp else 24.dp))
        }
      }
    }
    fun LazyListScope.episodes() {
        val ss = d?.seasons.orEmpty(); if (kind != SERIES) return
        if (d == null) { item { if (err.isEmpty()) Loading(Modifier.fillMaxWidth().height(200.dp)) else Blank("No se pudieron cargar los episodios", err, action = "Reintentar") { try_++ } }; return }
        if (ss.isEmpty()) { item { Blank("Sin episodios", "El servidor no ofrece episodios de esta serie.") }; return }
        val s = ss.getOrNull(sea) ?: ss[0]; val first = eps.indexOf(s.eps[0])
        item { val sr = rememberLazyListState(); if (ss.size > 1) LazyRow(Modifier.padding(top = 20.dp, bottom = 6.dp).sideways(sr), sr, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { itemsIndexed(ss) { i, q -> Pill(q.n, q === s) { sea = i } } } else Text(s.n, Modifier.padding(20.dp, 24.dp, 20.dp, 8.dp), style = type.titleLargeEmphasized) }
        itemsIndexed(s.eps, { _, e -> e.id }) { i, e -> val g = u.prog[e.id]
            var near by remember { mutableStateOf(false) }; val more = { m.showEpisode(e, x, d) { play(first + i) } }; val facts = listOf((e.tech ?: m.src.tech[e.id])?.res.orEmpty(), if (e.dur > 0) mins(e.dur) else "").filter { it.isNotEmpty() }.joinToString(" · ")
            ItemRow(if (tv) Modifier.onFocusChanged { near = it.isFocused } else Modifier, hold = more, holdLabel = "Sinopsis completa", click = { play(first + i) }) {
                Text("${e.e}", Modifier.width(30.dp), if (first + i == at) color.onSurface else color.onSurfaceVariant, style = type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM))
                Column(Modifier.weight(1f)) { Line(e.n, type.titleMedium, lines = 2); if (!tv && facts.isNotEmpty()) Text(facts, Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.labelMedium)
                    if (e.plot.isNotEmpty()) Line(e.plot, type.bodySmall, color.onSurfaceVariant, Modifier.padding(top = 2.dp), if (near) 8 else 2)
                    if (g != null && !g.done && g.d > 0) Meter(g.t.toFloat() / g.d, Modifier.padding(top = 8.dp).fillMaxWidth(), color.primary) }
                val own = m.dl.of(m.src.playlist?.id, SERIES, e.id); if (own != null) Icon(own.icon(), if (own.done) "Descargado" else "En Descargas", Modifier.size(20.dp), tint = color.onSurfaceVariant)
                if (g?.done == true) Icon(Icons.Rounded.Check, "Visto", Modifier.size(20.dp), tint = color.onSurfaceVariant) else if (tv) Text(facts, style = type.labelMedium, color = color.onSurfaceVariant)
                if (!tv) RoundIcon(Icons.Outlined.Info, "Sinopsis de ${e.n}", tint = color.onSurfaceVariant) { more() }
            } }
    }
    Box(Modifier.fillMaxSize().page()) {
        val desk = PC && !tv && wide      // en el ordenador, la imagen ocupa la ventana entera
        if (pic.isNotEmpty()) Box(Modifier.fillMaxWidth().then(if (desk) Modifier.fillMaxHeight() else Modifier.height(if (wide) 420.dp else 340.dp))) { AsyncImage(pic, null, onError = { dead = dead + pic }, modifier = Modifier.fillMaxSize().then(if (tv) Modifier.fadeSide(brand.dark) else Modifier).fadeDown(if (tv) 1f else if (!brand.dark) .55f else if (wide) .3f else .42f), contentScale = ContentScale.Crop, alignment = if (desk) androidx.compose.ui.BiasAlignment(0f, -.4f) else Alignment.Center) }
        if (desk) BoxWithConstraints(Modifier.fillMaxSize()) { val edge = ((maxWidth - (if (kind == MOVIE) 1960.dp else 2200.dp)) / 2).coerceAtLeast(40.dp); val room = maxWidth - edge * 2
            // Centrada y de lado a lado: carátula, lo principal y, a la derecha, los datos o los episodios.
            val more = kind == MOVIE && room >= 1080.dp && sheet.isNotEmpty(); val data = (room * .27f).coerceIn(300.dp, 520.dp); val left = if (kind == SERIES) (room - 40.dp) * .54f else if (more) room - data - 48.dp else room
            val poster = minOf((left * .32f).coerceIn(168.dp, if (kind == MOVIE) 460.dp else 380.dp), (maxHeight - 150.dp) / 1.5f).coerceAtLeast(120.dp); val big = left >= 640.dp; val ls = rememberLazyListState(); val es = rememberLazyListState()
            Row(Modifier.fillMaxSize().padding(horizontal = edge), Arrangement.spacedBy(if (more) 48.dp else 40.dp), Alignment.CenterVertically) {
                LazyColumn(Modifier.width(left).fillMaxHeight().bar(ls), ls, contentPadding = PaddingValues(top = 72.dp, bottom = 40.dp, end = 12.dp), verticalArrangement = Arrangement.Center) { item { head(Modifier, if (big) poster else 168.dp, big, !more) } }
                if (more) Column(Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(brand.cell).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)) { facts() }
                if (kind == SERIES) LazyColumn(Modifier.weight(1f).fillMaxHeight().bar(es), es, contentPadding = PaddingValues(top = 40.dp, bottom = 40.dp), verticalArrangement = Arrangement.Center) { episodes() }
            } }
        else if (wide) Row(Modifier.fillMaxSize().safeDrawingPadding()) {
            TvScrolls(TV_INFO, tv) { LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = if (tv) 48.dp else 120.dp, bottom = 32.dp)) { item { TvScrolls(TV_ALL, tv) { head(Modifier.padding(start = if (tv) 48.dp else 32.dp, end = 32.dp)) } } } }
            if (kind == SERIES) LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = if (tv) 36.dp else 56.dp, bottom = 32.dp, end = if (tv) 40.dp else 0.dp)) { episodes() }
            else if (tv) Spacer(Modifier.weight(.5f))
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 190.dp, bottom = 48.dp)) { item { head(Modifier.padding(horizontal = 20.dp)) }; episodes() }
        if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.topPadding().padding(8.dp), solid = true) { m.back() }
    }
}

/** Marca la película como vista, o deja de estarlo. */
@Composable private fun SeenIcon(m: AppModel, x: VodItem, size: Dp) { val on = m.seen(x.id); RoundIcon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.Check, if (on) "Marcar como no vista" else "Marcar como vista", size = size, solid = true) { m.mark(x, !on) } }
private fun Download?.icon() = if (this == null) Icons.Rounded.Download else if (done) Icons.Rounded.DownloadDone else if (state == DlState.QUEUED) Icons.Rounded.Downloading else Icons.Rounded.Download
private fun Tech.picture() = listOf(c, if (w > 0) "$w × $h" else "", if (fps > 0) fpsText(fps) else "").filter { it.isNotEmpty() }.joinToString(", ")
private fun Tech.sound() = a.joinToString("\n") { s -> listOf(s.l, listOf(s.c, surround(s.ch)).filter { it.isNotEmpty() }.joinToString(" ")).filter { it.isNotEmpty() }.joinToString(", ") }

/* ---- Búsqueda ---- */
private class Hit(val live: List<Channel>, val epg: List<Pair<Channel, Programme>>, val movies: List<VodItem>?, val series: List<VodItem>?)
class SearchState { var q by mutableStateOf(""); /** Dónde se busca: vacío, en todo. */ var on by mutableStateOf(""); internal var hit: Any? by mutableStateOf(null); val list = LazyListState(); /** Búsqueda ya resuelta: al volver no se repite. */ internal var done: Any? = null; /** Fila de la que se salió: en la tele recupera el foco. */ var last = "" }

/** Los nombres ya sin acentos ni mayúsculas, de las tres listas en las que se busca, y los títulos de la guía. Vive lo que la pantalla. */
private class Plain { val titles = java.util.concurrent.ConcurrentHashMap<String, String>(); private val l = ArrayList<Pair<Any, Array<String?>>>()
    @Synchronized fun of(x: List<*>): Array<String?> = l.firstOrNull { it.first === x }?.second ?: arrayOfNulls<String>(x.size).also { if (l.size > 2) l.removeAt(0); l += x to it } }
private fun <T> match(l: List<T>, q: String, max: Int, low: Plain, name: (T) -> String): List<T> {
    val ws = q.split(' ').filter { it.isNotEmpty() }; val a = ArrayList<T>(); val b = ArrayList<T>(); val ns = low.of(l)
    for ((i, x) in l.withIndex()) { val n = ns[i] ?: norm(name(x)).also { ns[i] = it }; if (ws.all { it in n }) { if (n.startsWith(q)) a += x else if (b.size < max) b += x }; if (a.size >= max) break }
    return (a + b).take(max)
}
@Composable fun SearchBox(q: String, hint: String, voice: (() -> Unit)? = null, auto: Boolean = false, set: (String) -> Unit) { val tv = LocalTv.current; val fr = remember { FocusRequester() }; if (auto) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { fr.requestFocus() } }      // con teclado de verdad, se escribe sin pulsar nada
    val fm = LocalFocusManager.current
    val mic: @Composable () -> Unit = { if (voice != null) RoundIcon(Icons.Rounded.Mic, "Buscar por voz", solid = tv, click = voice) }
    Row(verticalAlignment = Alignment.CenterVertically) { TextField(q, set, Modifier.padding(horizontal = 20.dp).then(if (tv) Modifier.width(560.dp) else Modifier.widthIn(max = 880.dp).fillMaxWidth()).focusRequester(fr).tvRing(MaterialTheme.shapes.large), placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = if (tv || q.isEmpty() && voice == null) null else ({ Row { if (q.isNotEmpty()) RoundIcon(Icons.Rounded.Close, "Borrar") { set("") }; mic() } }), shape = MaterialTheme.shapes.large, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, showKeyboardOnFocus = !tv), keyboardActions = KeyboardActions { if (tv) fm.moveFocus(FocusDirection.Down) else fm.clearFocus() },
        colors = TextFieldDefaults.colors(focusedContainerColor = color.surfaceContainerHigh, unfocusedContainerColor = color.surfaceContainerHigh, focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)); if (tv) mic() }
}
/** En la tele, devuelve el foco a la fila de la que se salió. */
@Composable private fun refocus(on: Boolean, done: () -> Unit): Modifier { val fr = remember { FocusRequester() }; if (LocalTv.current && on) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { fr.requestFocus() }; done() }; return Modifier.focusRequester(fr) }

/** Las últimas búsquedas de este perfil, de la más reciente a la más antigua. */
internal fun AppModel.found(q0: String) { val q = q0.trim(); if (q.length >= 2) store.update { s -> s.copy(finds = (listOf(q) + s.finds.lines().filter { it.isNotEmpty() && norm(it) != norm(q) }).take(8).joinToString("\n")) } }

/** [page]: abierto desde la cabecera, con su flecha para volver. */
@Composable fun SearchScreen(m: AppModel, s: SearchState, bottom: Dp, page: Boolean = false) {
    val fm = LocalFocusManager.current; val tv = LocalTv.current; val focus = remember(fm, tv) { { m.found(s.q); if (!tv) fm.clearFocus() } }; val now = rememberNow(); val data = m.src.live
    val see = m.src.view; val low = remember { Plain() }
    val guide = m.epg.state.t      // al llegar la guía se busca otra vez
    LaunchedEffect(s.q, s.on, data, see, guide) {
        val ask = listOf(s.q, s.on, System.identityHashCode(data), see, guide); if (s.done == ask) return@LaunchedEffect; s.done = null
        val q = norm(s.q.trim()); if (q.length < 2 || data == null) { s.hit = null; return@LaunchedEffect }
        delay(250); val live = m.src.channels(Source.ALL); if (s.hit == null) s.list.requestScrollToItem(0)
        val all = s.on.isEmpty(); val few = if (all) 20 else 100; fun wants(k: String) = all || s.on == k
        var h = if (!wants(LIVE)) Hit(emptyList(), emptyList(), null, null) else withContext(Dispatchers.Default) { m.src.closedGroups().let { no -> Hit(match(live, q, few, low) { it.n }, m.epg.search(q, few, low = low.titles).filter { it.first.g !in no }, null, null) } }; s.hit = h
        suspend fun vod(k: String, on: Boolean) = if (!on) emptyList() else try { val all = m.src.findable(k); withContext(Dispatchers.Default) { match(all, q, if (s.on.isEmpty()) 40 else 200, low) { it.n } } } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Búsqueda", e); emptyList() }
        h = Hit(h.live, h.epg, vod(MOVIE, data.movie && wants(MOVIE)), null); s.hit = h; s.hit = Hit(h.live, h.epg, h.movies, vod(SERIES, data.series && wants(SERIES))); s.done = ask
    }
    Column(Modifier.fillMaxSize().then(if (page) Modifier.page() else Modifier).topPadding().padding(top = if (tv) 14.dp else 0.dp)) {
        if (page) Row(verticalAlignment = Alignment.CenterVertically) { RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("Buscar") } else Head("Buscar")
        SearchBox(s.q, when (s.on) { LIVE -> "Canales y programas"; MOVIE -> "Películas"; SERIES -> "Series"; else -> "Canales, programas, películas o series" }, rememberVoice(m::say) { s.q = it; focus() }, !tv && (PC || page && s.q.isEmpty())) { s.q = it }
        LazyRow(Modifier.padding(top = 12.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill("Todo", s.on.isEmpty()) { s.on = "" } }; item { Pill("Canales", s.on == LIVE) { s.on = LIVE } }
            if (data?.movie != false) item { Pill("Películas", s.on == MOVIE) { s.on = MOVIE } }; if (data?.series != false) item { Pill("Series", s.on == SERIES) { s.on = SERIES } }
        }
        val h = s.hit as Hit?
        if (h == null) { val old = m.store.settings.finds.lines().filter { it.isNotEmpty() }
            if (s.q.trim().length >= 2) return@Column
            if (old.isEmpty()) { Text("Escribe al menos dos letras.", Modifier.padding(20.dp), color.onSurfaceVariant, style = type.bodyLarge); return@Column }
            LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(start = if (tv) 20.dp else 0.dp, end = if (tv) 40.dp else 0.dp, top = 8.dp, bottom = bottom + 16.dp)) {
                item { Text("Últimas búsquedas", Modifier.padding(start = if (tv) 0.dp else 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp), style = type.titleMediumEmphasized) }
                items(old, { it }) { q -> ItemRow(click = { s.q = q; focus() }) { Icon(Icons.Rounded.History, null, Modifier.size(22.dp), tint = color.onSurfaceVariant); Line(q, type.titleMedium, modifier = Modifier.weight(1f)) } }
                item { Act("Borrar las búsquedas", Modifier.padding(start = if (tv) 0.dp else 20.dp, top = 10.dp), soft = true) { m.store.update { it.copy(finds = "") } } } }
            return@Column }
        LazyColumn(Modifier.fillMaxSize().imePadding().bar(s.list), s.list, contentPadding = PaddingValues(top = 8.dp, bottom = bottom + 16.dp)) {
            fun back(k: String): Boolean = s.last == k
            val side = if (tv) Modifier.padding(start = 20.dp, end = 40.dp) else Modifier
            fun title(t: String) = item(t) { Text(t, Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp), style = type.titleMediumEmphasized) }
            if (h.live.isNotEmpty()) { title("Canales"); items(h.live, { "c" + it.k }) { c -> val p = m.epg.at(c, now)
                ItemRow(side.then(refocus(back("c" + c.k)) { s.last = "" }), hold = { m.showChannel(c) }, click = { focus(); s.last = "c" + c.k; m.gid = Source.ALL; m.tune(c, true) }) { ChannelLogo(c.l, c.n, Modifier.size(48.dp)); Column(Modifier.weight(1f)) { Line(c.n, type.titleMedium); if (p != null) Line(p.title, type.bodySmall, color.onSurfaceVariant) }; LockMark(m, c) } } }
            if (h.epg.isNotEmpty()) { title("En la guía"); items(h.epg, { (c, p) -> "g" + c.k + p.start }) { (c, p) ->
                ItemRow(side, click = { focus(); m.showProgramme(c, p) }) { ChannelLogo(c.l, c.n, Modifier.size(48.dp)); Column(Modifier.weight(1f)) { Line(p.title, type.titleMedium); Line("${c.n} · ${dayName(p.start)}, ${time(p.start)}", type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant) }; if (p.start <= now) Box(Modifier.size(8.dp).background(brand.now, androidx.compose.foundation.shape.CircleShape)) } } }
            // Canal a canal, la guía solo tiene los canales por los que ya se ha pasado.
            if ((s.on.isEmpty() || s.on == LIVE) && !m.kid && (m.epg.perChannel || m.epg.state.busy)) item("guia") { Column(side.padding(horizontal = if (tv) 0.dp else 20.dp).padding(top = 22.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(brand.cell).padding(18.dp), Arrangement.spacedBy(12.dp)) {
                val wait = m.epg.state.busy; Text(if (wait) "Descargando la guía. Los programas saldrán aquí cuando termine." else "Los programas solo se buscan en los canales que ya has visitado. Con la guía completa se busca en todos.", color = color.secondary, style = type.bodyMedium)
                if (!wait) Act("Descargar la guía completa", soft = true) { m.store.update { it.copy(epgSource = "xmltv") }; m.scope.launch { m.epg.restart() } } } }
            fun row(t: String, kind: String, l: List<VodItem>) { if (l.isEmpty()) return; title(t); if (s.on == kind) return items(l, { kind + it.id }) { x -> VodRow(x, m.isFav(kind, x), back(kind + x.id), { m.toggleFav(kind, x) }, m.res(x), side) { focus(); s.last = kind + x.id; m.openInfo(kind, x) } }
                item(t + "fila") { val sr = rememberLazyListState(); LazyRow(Modifier.sideways(sr), sr, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(l, { it.id }) { x -> PosterCard(x, false, back(kind + x.id), hold = { m.toggleFav(kind, x) }, modifier = Modifier.width(112.dp)) { focus(); s.last = kind + x.id; m.openInfo(kind, x) } } } } }
            row("Películas", MOVIE, h.movies.orEmpty()); row("Series", SERIES, h.series.orEmpty())
            if (h.movies == null || h.series == null) item("mas") { Loading(Modifier.fillMaxWidth().height(110.dp)) }
            else if (h.live.isEmpty() && h.epg.isEmpty() && h.movies.isEmpty() && h.series.isEmpty()) item("nada") { Blank("Sin resultados", "Sin resultados para «${s.q.trim()}».") }
        }
    }
}

/** En la tele el texto ocupa los dos tercios de la izquierda: ahí la imagen apenas asoma y a la derecha se ve bien. */
private fun Modifier.fadeSide(dark: Boolean): Modifier { val stops = (if (dark) listOf(0f to .1f, .4f to .16f, 1f to .6f) else listOf(0f to .2f, .4f to .28f, 1f to .8f)).map { (at, a) -> at to androidx.compose.ui.graphics.Color.Black.copy(alpha = a) }.toTypedArray()
    return graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) } }
/** La imagen se disuelve en el fondo de la página, sea liso o de cristal. */
private fun Modifier.fadeDown(a: Float) = graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.Black.copy(alpha = a), .45f to androidx.compose.ui.graphics.Color.Black.copy(alpha = a), 1f to androidx.compose.ui.graphics.Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn) }
