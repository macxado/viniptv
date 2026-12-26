package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.data.When
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/* Pantalla de inicio: lo que se estaba viendo, los canales favoritos, los partidos de hoy y lo último que ha llegado. Cada fila sale solo si tiene algo. */

/** Buscar desde la cabecera: en el móvil, con la pantalla de inicio, no está en la barra. Nulo cuando sí lo está. */
val LocalSeek = staticCompositionLocalOf<(() -> Unit)?> { null }

/** Lo que hay que recordar al ir y volver. [last]: lo que se abrió, para que la TV recupere el foco. */
class HomeState { val list = LazyListState(); val rows = HashMap<String, LazyListState>(); var last = ""
    /** «Añadido hace poco», con el tipo de cada título. */ var fresh by mutableStateOf<List<Fav>>(emptyList()); internal var of: Any? = null }

/** Hasta cuántos títulos y canales se enseñan en cada fila. */
private const val MANY = 20

@Composable fun HomeScreen(m: AppModel, s: HomeState, bottom: Dp) {
    val tv = LocalTv.current; val data = m.src.live; val see = m.src.view; val u = m.store.user; val cfg = m.store.settings; val now = rememberNow(); val here = m.tab == Tab.HOME && !m.away; val scope = rememberCoroutineScope()
    // Con un perfil infantil o grupos bloqueados hay que saber en qué grupo está cada título antes de enseñarlo.
    if (m.src.unsure) LaunchedEffect(data) { listOf(MOVIE, SERIES).forEach { m.src.place(it, VodItem("", "")) } }
    val going = remember(u.prog, see, data, m.src.unsure) { m.goingHome().take(MANY) }
    val favs = remember(u.fav, see, data) { m.src.channels(Source.FAV).filter(m.src::free) }; val recent = remember(u.recent, see, data) { m.src.channels(Source.RECENT).filter(m.src::free) }
    val chans = (favs.ifEmpty { recent }).take(MANY); val group = if (favs.isEmpty()) Source.ALL else Source.FAV

    // Los partidos de hoy: primero los de los equipos que se siguen; después, los que se están jugando y los que echan en algún canal.
    val f = m.foot; val teams = f.teams; val ball = cfg.football
    if (here && ball) { LaunchedEffect(cfg.noComps, cfg.teams) { f.day = 0; while (true) { f.load(); delay(f.wait()) } }
        if (f.list != null) { LaunchedEffect(data, see) { f.ask() }; LaunchedEffect(data, see) { snapshotFlow { f.list to m.epg.version }.conflate().collect { f.find(); delay(500) } } } }
    val games = if (!ball || f.day != 0) emptyList() else f.list.orEmpty().sortedWith(compareBy({ if (it.state == When.DONE) 3 else if (f.mine(it, teams)) 0 else if (it.state == When.LIVE) 1 else 2 }, { !f.mine(it, teams) }, { it.state != When.LIVE }, { f.on[it.id]?.any { s -> m.src.free(s.ch) } != true }, { it.at }, { it.comp.rank })).take(MANY).map { if (cfg.noScore) it.copy(score = null, pens = null, goals = emptyList()) else it }
    val hot = games.firstOrNull { it.state == When.LIVE && f.mine(it, teams) && f.on[it.id]?.any { s -> m.src.free(s.ch) } == true }

    // Lo nuevo se pide cuando lo demás ya está puesto, y con datos móviles solo si no hay que descargar nada.
    LaunchedEffect(data, see) { if (data == null) return@LaunchedEffect; var all = true; val k = listOf(System.identityHashCode(data), see); if (s.of == k) return@LaunchedEffect; if (s.of != null) s.fresh = emptyList(); delay(900); var out = emptyList<Fav>()
        for ((kind, on) in listOf(MOVIE to data.movie, SERIES to data.series)) if (on) if (m.host.metered && !m.src.hasAll(kind)) all = false else try { out = (out + m.src.newest(kind, MANY).map { Fav(kind, it) }).sortedByDescending { it.it.ad }.take(MANY); s.fresh = out } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Inicio", e); return@LaunchedEffect }
        if (all) s.of = k }

    val top = if (hot == null) going.firstOrNull() else null; val rest = if (top == null) going else going.drop(1)
    val side = if (tv) 20.dp else 20.dp; val end = if (tv) 40.dp else 20.dp
    /** En la TV, el foco vuelve a lo que se abrió. */
    @Composable fun Modifier.aim(k: String): Modifier { val fr = remember { FocusRequester() }; if (tv && s.last == k) LaunchedEffect(Unit) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) s.last = "" }; return focusRequester(fr) }
    fun <T> LazyListScope.strip(id: String, name: String, l: List<T>, gap: Dp, key: (T) -> String, cell: @Composable (T, Modifier) -> Unit) { if (l.isEmpty()) return
        item(id) { Column(Modifier.padding(top = if (tv) 20.dp else 26.dp)) { Text(name, Modifier.padding(start = side, end = end, bottom = if (tv) 8.dp else 12.dp).semantics { heading() }, style = if (tv) type.titleMediumEmphasized else type.titleLargeEmphasized)
            val rs = s.rows.getOrPut(id) { LazyListState() }
            // Si cambia el primero y la fila está al principio, se sigue viendo desde el principio.
            val lead = key(l[0]); val was = remember { arrayOf(lead) }; SideEffect { if (was[0] != lead) { was[0] = lead; if (rs.firstVisibleItemIndex == 0 && rs.firstVisibleItemScrollOffset == 0) rs.requestScrollToItem(0) } }
            TvScrolls(TV_ALL, tv) { LazyRow(Modifier.sideways(rs), rs, contentPadding = PaddingValues(side, if (tv) 5.dp else 0.dp, end, if (tv) 5.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(gap)) { items(l, key) { x -> cell(x, Modifier.aim(id + key(x))) } } } } } }
    val gap = if (tv) 14.dp else 12.dp; val card = if (tv) 104.dp else 122.dp
    Box(Modifier.fillMaxSize()) {
        TvScrolls(TV_ROWS, tv) { LazyColumn(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.topPadding()).bar(s.list), s.list, contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            if (!tv) item("cabecera") { Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp)) { HomeLogo(m); LocalSeek.current?.let { SeekBar(it) } } }
            // Con el foco en los botones se ve el destacado entero.
            val whole = Modifier.onFocusChanged { if (tv && it.hasFocus) scope.launch { s.list.animateScrollToItem(0) } }
            if (hot != null || top != null) item("destacado") { val go = { s.last = "destacado"; if (hot != null) m.playMatch(hot) else top?.let { (id, g) -> m.carryOn(id, g) }; Unit }; val open = { s.last = "destacado"; if (hot != null) m.showMatch(hot) else top?.let { (_, g) -> m.openInfo(g.kind, g.it) }; Unit }; val pad = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)
                if (tv) TvHero(m, hot, top?.second, now, whole, Modifier.aim("destacado"), go, open)
                else if (hot != null) Column(pad) { MatchCard(m, hot, teams, Modifier); Act("Ver el partido", Modifier.padding(top = 10.dp).fillMaxWidth(), Icons.Rounded.PlayArrow, big = true, click = go) }
                else top?.let { LastCard(m, it.second, pad, go, open) } }
            else if (tv) item("destacado") { Box(Modifier.fillMaxWidth().height(34.dp)) { TvClock(now, Modifier.align(Alignment.BottomEnd)) } }
            strip("canales", "Tus canales ahora", chans, gap, { it.k }) { c, mod -> NowCard(m, c, now, mod) { s.last = "canales" + c.k; m.gid = group; m.tune(c, true) } }
            strip("partidos", if (games.all { f.mine(it, teams) }) "Hoy juegan tus equipos" else "Partidos de hoy", games.filter { it !== hot }, gap, { it.id }) { x, mod -> val one = games.size - (if (hot != null) 1 else 0) == 1 && !tv
                MatchCard(m, x, teams, mod.then(if (one) Modifier.fillParentMaxWidthLess(40.dp) else Modifier.width(272.dp))) }
            strip("seguir", "Continuar viendo", rest, gap, { it.first }) { (id, g), mod -> GoingPoster(m, g, mod.width(card), { m.sheet = Sheet(titleOf(g.it.n), listOf(Option("Continuar", main = true, icon = Icons.Rounded.PlayArrow) { m.carryOn(id, g) }, Option("Ver la ficha", icon = Icons.Outlined.Info) { m.openInfo(g.kind, g.it) }, Option("Quitar de Continuar viendo", icon = Icons.Rounded.Close) { m.forget(g.kind, g.it) }), deeds = true) }) { s.last = "seguir$id"; m.carryOn(id, g) } }
            strip("nuevo", "Añadido hace poco", s.fresh, gap, { it.kind + it.it.id }) { x, mod -> PosterCard(x.it, m.isFav(x.kind, x.it), hold = { m.toggleFav(x.kind, x.it) }, modifier = mod.width(card), res = m.res(x.it)) { s.last = "nuevo" + x.kind + x.it.id; m.openInfo(x.kind, x.it) } }
            if (going.isEmpty() && chans.isEmpty() && games.isEmpty() && s.fresh.isEmpty()) item("nada") { Blank("Aquí verás lo tuyo", if (m.kid && m.src.channels(Source.ALL).isEmpty()) KID_EMPTY else "Tus canales favoritos, lo que dejes a medias y los partidos de hoy.", action = "Ver los canales") { m.go(Tab.LIVE) } }
        } }
    }
}
/** Una sola tarjeta en la fila ocupa el ancho de la pantalla. */
@Composable private fun Modifier.fillParentMaxWidthLess(d: Dp): Modifier { val w = with(androidx.compose.ui.platform.LocalDensity.current) { screenWidth().toDp() }; return width((w - d).coerceAtMost(420.dp)) }

/** Lleva al buscador: parece un campo de texto, pero se escribe allí. */
@Composable private fun SeekBar(open: () -> Unit) = Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(52.dp).clip(MaterialTheme.shapes.large).background(color.surfaceContainerHigh).clickable(onClickLabel = "Buscar", role = Role.Button, onClick = open).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Icon(Icons.Rounded.Search, null, tint = color.onSurfaceVariant); Line("Canales, programas, películas o series", type.bodyLarge, color.onSurfaceVariant) }

private fun Progress.left() = if (d > 0 && t > 0) "Quedan ${mins((d - t).coerceAtLeast(60_000))}" else ""
private fun Progress.part() = if (e > 0) "Temporada $s, episodio $e" else ""

/** La imagen ancha de TMDB si hay clave; si no, la carátula. El segundo dice si es la ancha. */
@Composable private fun wide(m: AppModel, g: Progress): Pair<String, Boolean> { var net by remember(g.it.id) { mutableStateOf(m.extra.known(g.kind, g.it)) }; var dead by remember(g.it.id) { mutableStateOf(false) }
    if (m.extra.tmdb && net == null && !dead) LaunchedEffect(g.it.id) { try { net = m.extra.of(g.kind, g.it) } catch (e: CancellationException) { throw e } catch (e: Exception) { dead = true; Log.add("TMDB", e) } }
    val b = net?.back.orEmpty(); return if (b.isNotEmpty()) b to true else g.it.l to false }

/** Lo último que se dejó a medias, en el móvil. */
@Composable private fun LastCard(m: AppModel, g: Progress, modifier: Modifier, go: () -> Unit, open: () -> Unit) = OnVideo { val (pic, big) = wide(m, g); val soft = Color.White.copy(alpha = .84f)
    BoxWithConstraints(modifier.fillMaxWidth().height(300.dp).clip(MaterialTheme.shapes.extraLarge).background(color.surfaceContainerHigh).clickable(onClickLabel = "Ver la ficha", onClick = open)) { val broad = maxWidth > 520.dp
        if (pic.isNotEmpty()) AsyncImage(pic, null, Modifier.fillMaxSize().then(if (broad && !big) Modifier.blur(28.dp) else Modifier), contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.5f))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .1f), .3f to Color.Black.copy(alpha = .3f), .62f to Color.Black.copy(alpha = .78f), 1f to Color.Black.copy(alpha = .92f))))
        Column(Modifier.align(Alignment.BottomStart).widthIn(max = 560.dp).padding(18.dp)) {
            Line(titleOf(g.it.n), type.headlineMediumEmphasized, Color.White, lines = 2)
            val note = listOf(g.part(), g.left()).filter { it.isNotEmpty() }.joinToString(". "); if (note.isNotEmpty()) Line(note, type.bodyMedium, soft, Modifier.padding(top = 4.dp))
            if (g.d > 0 && g.t > 0) Meter(g.t.toFloat() / g.d, Modifier.padding(top = 14.dp).fillMaxWidth(), Color.White, 4.dp)
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Act("Continuar", Modifier.weight(1f), Icons.Rounded.PlayArrow, big = true, click = go); RoundIcon(Icons.Outlined.Info, "Ver la ficha", size = 56.dp, solid = true, click = open) }
        }
    }
}

@Composable private fun TvClock(now: Long, modifier: Modifier) = Text(time(now), modifier.padding(end = 40.dp), color.onSurface, style = type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM))
/** El destacado de la TV: a la izquierda qué es y los botones; la imagen, a la derecha, se funde con el fondo. Es el mismo para un partido [x] que para lo que se dejó a medias [g]: si cambia mientras se mira, los botones siguen ahí y no se pierde el foco. */
@Composable private fun TvHero(m: AppModel, x: Match?, g: Progress?, now: Long, modifier: Modifier, first: Modifier, go: () -> Unit, open: () -> Unit) = Box(modifier.fillMaxWidth().height(258.dp)) {
    Box(Modifier.align(Alignment.TopEnd).fillMaxHeight().fillMaxWidth(.74f).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(0f to Color.Transparent, .55f to Color.Black.copy(alpha = .8f), 1f to Color.Black), blendMode = BlendMode.DstIn); drawRect(Brush.verticalGradient(0f to Color.Black, .45f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }) {
        if (x != null) { val (a, b) = remember(x.home, x.away) { kits(x.home, x.away) }; Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(.2f to a, 1f to b))); Row(Modifier.align(Alignment.Center).padding(start = 170.dp), Arrangement.spacedBy(34.dp), Alignment.CenterVertically) { Crest(x.home, 104.dp, true); Crest(x.away, 104.dp, true) } }
        else if (g != null) { val (pic, big) = wide(m, g); if (pic.isNotEmpty()) AsyncImage(pic, null, Modifier.fillMaxSize().then(if (big) Modifier else Modifier.blur(24.dp)).graphicsLayer { alpha = if (big) .9f else .6f }, contentScale = ContentScale.Crop, alignment = BiasAlignment(0f, -.4f)) } }
    Column(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 22.dp).width(460.dp)) {
        Text(if (x != null) "Ahora juega tu equipo" else "Sigue donde lo dejaste", color = color.secondary, style = type.titleSmall); Line(if (x != null) "${x.home.s} – ${x.away.s}" else titleOf(g?.it?.n.orEmpty()), type.displaySmallEmphasized, modifier = Modifier.padding(top = 4.dp), lines = 2)
        val note = if (x != null) listOf(x.comp.n, x.score?.let(x::mark).orEmpty(), x.clock, m.foot.on[x.id]?.firstOrNull { m.src.free(it.ch) }?.ch?.n.orEmpty()).filter { it.isNotEmpty() }.joinToString("  ·  ") else g?.part().orEmpty()
        if (note.isNotEmpty()) Line(note, type.titleSmall.copy(fontFeatureSettings = TNUM), color.secondary, Modifier.padding(top = 6.dp))
        if (x == null && g != null && g.d > 0 && g.t > 0) Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Meter(g.t.toFloat() / g.d, Modifier.width(220.dp), color.primary); Text(g.left(), color = color.secondary, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) }
        Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) { Act(if (x != null) "Ver el partido" else "Continuar", first, Icons.Rounded.PlayArrow, click = go); Act(if (x != null) "Detalles" else "Ver la ficha", click = open) } }
    TvClock(now, Modifier.align(Alignment.TopEnd).padding(top = 30.dp)) }

/** Un canal y lo que echa ahora. */
@Composable private fun NowCard(m: AppModel, c: Channel, now: Long, modifier: Modifier, click: () -> Unit) { val tv = LocalTv.current; LaunchedEffect(c.k) { m.epg.want(c) }; m.epg.version; val p = m.epg.at(c, now)
    val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc; val more = { m.showChannel(c, tv) }
    Lit(lit) { Column(modifier.width(if (tv) 200.dp else 212.dp).height(if (tv) 102.dp else 128.dp).picked(lit, MaterialTheme.shapes.large, color.surfaceContainer).menu(more).combinedClickable(src, if (tv) null else LocalIndication.current, onLongClickLabel = "Más opciones", onLongClick = more, onClick = click).padding(horizontal = if (tv) 13.dp else 16.dp, vertical = if (tv) 10.dp else 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { ChannelLogo(c.l, c.n, Modifier.size(if (tv) 28.dp else 34.dp, if (tv) 22.dp else 26.dp)); Line(c.n, if (tv) type.bodyMedium else type.titleSmall, color.onSurfaceVariant, Modifier.weight(1f)); LockMark(m, c) }
        Spacer(Modifier.weight(1f)); Line(p?.title ?: "Sin información", if (p == null) type.bodyMedium else if (tv) type.titleSmallEmphasized else type.titleMediumEmphasized, if (p == null) brand.past else Color.Unspecified)
        if (p != null) { Line("Quedan ${mins((p.end - now).coerceAtLeast(60_000))}", type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.padding(top = 2.dp)); Meter((now - p.start).toFloat() / (p.end - p.start), Modifier.padding(top = if (tv) 7.dp else 9.dp).fillMaxWidth()) }
    } } }

/** Carátula con cuánto se ha visto. Pulsarla sigue donde se dejó. */
@Composable private fun GoingPoster(m: AppModel, g: Progress, modifier: Modifier, hold: () -> Unit, click: () -> Unit) { val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val down by src.collectIsPressedAsState(); val lit = tv && foc; val ring = color.primary; val sh = MaterialTheme.shapes.medium
    val k by androidx.compose.animation.core.animateFloatAsState(if (down) .95f else if (lit) 1.05f else 1f, motion.fastSpatialSpec(), label = "pulsar"); val n = titleOf(g.it.n)
    Column(modifier.menu(hold).semantics(true) { contentDescription = "Continuar $n" }.combinedClickable(src, null, onLongClickLabel = "Más opciones", onLongClick = hold, onClick = click)) {
        Box(Modifier.graphicsLayer { scaleX = k; scaleY = k }) { Poster(g.it.l, n, Modifier.fillMaxWidth().then(if (lit) Modifier.border(3.dp, ring, sh) else Modifier))
            if (g.d > 0 && g.t > 0) Box(Modifier.align(Alignment.BottomCenter).padding(9.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.Black.copy(alpha = .6f))) { Box(Modifier.fillMaxHeight().fillMaxWidth((g.t.toFloat() / g.d).coerceIn(.03f, 1f)).background(Color.White)) } }
        Line(n, if (lit) type.titleSmallEmphasized else type.titleSmall, if (tv && !lit) color.secondary else Color.Unspecified, Modifier.padding(top = if (tv) 10.dp else 8.dp)); Line(if (g.e > 0) "T${g.s} E${g.e}" else g.left(), type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant)
    } }
