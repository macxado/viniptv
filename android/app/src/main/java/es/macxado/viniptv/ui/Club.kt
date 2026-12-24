package es.macxado.viniptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.data.When
import es.macxado.viniptv.sys.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* La ficha de un club: resumen, alineación, plantilla, partidos y estadísticas. Se abre desde la clasificación. */

private val TABS = listOf("Resumen", "Alineación", "Plantilla", "Partidos", "Estadísticas")
private const val HOME = 0; private const val LINEUP = 1; private const val SQUAD = 2; private const val GAMES = 3; private const val STATS = 4
private val WIDE = 880.dp
private val num @Composable get() = type.bodyMedium.copy(fontFeatureSettings = TNUM)

/** «Domingo 3» si es de estos días; si no, «24 ene». */
internal fun soonDay(ms: Long, now: Long = System.currentTimeMillis()) = if (kotlin.math.abs(ms - now) < 6 * 86_400_000L) dayName(ms, now) else dayMonth(ms)

private const val MARKET = "Ver en Transfermarkt"
private fun AppModel.showPlayer(p: Page.Club, x: Player) { pages += Page.Star(x, p) }

/** En el móvil la cabecera se recoge al bajar y vuelve al llegar arriba. */
private class Fold(val full: Float) : NestedScrollConnection { private val off = mutableFloatStateOf(0f); val px get() = off.floatValue; val at get() = off.floatValue / full
    private fun move(d: Float): Offset { val o = off.floatValue; val n = (o - d).coerceIn(0f, full); off.floatValue = n; return Offset(0f, o - n) }
    override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0) move(available.y) else Offset.Zero
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0) move(available.y) else Offset.Zero }
@Composable private fun rememberFold(tall: Dp): Fold { val px = with(LocalDensity.current) { tall.toPx() }; return remember(px) { Fold(px) } }

@Composable fun ClubScreen(m: AppModel, p: Page.Club) { val f = m.foot; val tv = LocalTv.current; val t = p.team; var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(turn) { p.err = ""; if (p.squad == null && p.games == null) p.ready = false; fun bad(e: Exception) { if (e is CancellationException) throw e; Log.add("Ficha del club", e); if (p.err.isEmpty()) p.err = e.message ?: "No se pudo cargar" }
        if (p.loose) try { f.homeOf(t.id)?.let { p.comp = it }; p.loose = false } catch (e: Exception) { bad(e); p.ready = true; return@LaunchedEffect }
        try { p.squad = f.squad(t, p.comp) } catch (e: Exception) { bad(e) }; val y = p.squad?.year.orEmpty()
        coroutineScope { launch { p.faces = f.photos(p.squad?.l.orEmpty().map { it.id }) }; launch { p.team = f.dyed(t) }; launch { try { p.figs = if (y.isEmpty()) emptyMap() else f.numbers(t, p.comp, y) } catch (e: Exception) { bad(e); p.figs = p.figs ?: emptyMap() } }
            launch { try { p.games = f.games(t, y) } catch (e: Exception) { bad(e) } }
            if (p.place == null) launch { try { val l = f.table(p.comp); l.firstNotNullOfOrNull { (n, r) -> r.firstOrNull { it.team.id == t.id }?.let { (if (l.size > 1) n else "") to it } }?.let { p.place = it } } catch (e: Exception) { if (e is CancellationException) throw e } } }
        p.ready = true
        // Con un partido en marcha, la ficha se pone al día sola.
        while (true) { delay(60_000); if (p.games?.shown(System.currentTimeMillis())?.firstOrNull()?.state != When.DONE) try { p.games = f.games(t, y) } catch (e: Exception) { if (e is CancellationException) throw e } } }
    val kit = remember(t) { kits(t, t).first }; val ls = p.lists.getOrPut(p.tab) { LazyListState() }; val row = rememberLazyListState(); val chosen = remember { FocusRequester() }
    LaunchedEffect(p.tab) { row.reveal(p.tab) }
    val fold = rememberFold(CLUB)
    val follow = { val was = t.id in f.teams; f.follow(t); m.say(if (was) "Ya no sigues a este equipo" else "Sus partidos saldrán los primeros") }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier.topPadding().padding(top = 18.dp).padding(horizontal = 28.dp) else Modifier.page().nestedScroll(fold))) {
        if (tv) TvHead(p, kit) else KitHead(m, t, kit, fold, CLUB, t.n, { Crest(t, 28.dp, true) }, { RoundIcon(if (t.id in f.teams) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (t.id in f.teams) "Dejar de seguir" else "Seguir", tint = Color.White, click = follow) }) { Crest(t, 72.dp, true)
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { Line(t.n, type.headlineMediumEmphasized, Color.White, lines = 2); Line(p.standing(), num, Color.White.copy(alpha = .86f)) } }
        LazyRow(Modifier.padding(top = if (tv) 8.dp else 10.dp).sideways(row).enters(chosen), row, contentPadding = PaddingValues(horizontal = if (tv) 0.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TABS.size) { i -> Pill(TABS[i], p.tab == i, if (p.tab == i) Modifier.focusRequester(chosen) else Modifier) { p.tab = i } }
            if (tv) item("seguir") { val on = t.id in f.teams; Pill(if (on) "Dejar de seguir" else "Seguir", false, icon = if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder) { follow() } } }
        val retry = @Composable { Blank("No se pudo cargar el club", p.err.trimEnd('.') + ".", action = "Reintentar") { turn++ } }
        if (p.squad == null && p.games == null) { if (p.ready) retry() else Loading(Modifier.fillMaxSize()); return@Column }
        BoxWithConstraints { val roomy = maxWidth >= 560.dp
            key(p.tab) { LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) {
                when (p.tab) { HOME -> home(m, p, roomy); LINEUP -> lineup(m, p, kit, roomy); SQUAD -> squad(m, p, roomy); GAMES -> games(m, p); STATS -> stats(p, roomy) }
                item("fuente") { Text("Datos de ESPN", Modifier.edge().padding(top = 16.dp), color.onSurfaceVariant, style = type.bodySmall) }
            } }
        }
    }
}
/** Margen de lo que no es una fila. */
@Composable private fun Modifier.edge() = padding(horizontal = if (LocalTv.current) 14.dp else 20.dp)
private fun LazyListScope.title(t: String, end: List<String> = emptyList(), roomy: Boolean = false) = item("t/$t") { Row(Modifier.widthIn(max = WIDE).fillMaxWidth().padding(start = if (LocalTv.current) 14.dp else 20.dp, end = if (LocalTv.current) 14.dp else 28.dp, top = 16.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Line(t, type.titleMediumEmphasized, modifier = Modifier.weight(1f)); end.forEach { Cell(it, roomy) } } }
private fun LazyListScope.note(t: String) = item("n/$t") { Text(t, Modifier.edge().padding(vertical = 14.dp).widthIn(max = 460.dp), color.onSurfaceVariant, style = type.bodyLarge) }
private fun LazyListScope.wait() = item("espera") { Loading(Modifier.fillMaxWidth().height(260.dp)) }
@Composable private fun Cell(t: String, roomy: Boolean, strong: Boolean = false) = Text(t, Modifier.width(if (roomy) 44.dp else 34.dp), if (strong) color.onSurface else color.onSurfaceVariant, style = if (strong) type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM) else num, textAlign = TextAlign.End, maxLines = 1)

/* ---- Cabecera ---- */
@Composable private fun Page.Club.standing() = place?.let { (g, s) -> "${s.rank}.º " + (if (g.isEmpty()) "en " + comp.n else "en el " + g.replaceFirstChar { it.lowercase() }) + " · " + many(s.pts, "punto", "puntos") } ?: comp.n
private fun Modifier.kit(c: Color) = background(Brush.linearGradient(listOf(c, lerp(c, Color.Black, .42f))))
/** El escudo, enorme y tenue, que asoma por la derecha. */
@Composable private fun BoxScope.Mark(t: Team, size: Dp, shade: () -> Float = { .22f }) { if (t.logo.isEmpty()) return; var plain by remember(t.logo) { mutableStateOf(false) }
    AsyncImage(t.crest(true, plain), null, Modifier.align(Alignment.CenterEnd).offset(x = size * .22f).requiredSize(size).graphicsLayer { alpha = shade() }, onState = { if (it is AsyncImagePainter.State.Error) plain = true }) }
private val CLUB = 104.dp; private val STAR = 132.dp
/** [small] y [name], lo que queda en la barra al recogerse; [body], lo que se ve desplegada, de alto [tall]. */
@Composable private fun KitHead(m: AppModel, t: Team, kit: Color, fold: Fold, tall: Dp, name: String, small: @Composable () -> Unit, end: @Composable () -> Unit, body: @Composable RowScope.() -> Unit) = OnVideo {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).kit(kit)) { Box(Modifier.matchParentSize()) { Mark(t, 250.dp) { .22f * (1 - fold.at * .6f) } }
        Column(Modifier.topPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = Color.White) { m.back() }
                Row(Modifier.weight(1f).graphicsLayer { alpha = ((fold.at - .55f) / .45f).coerceIn(0f, 1f) }.clearAndSetSemantics {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { small(); Line(name, type.titleLargeEmphasized, Color.White) }; end() }
            Box(Modifier.fillMaxWidth().layout { x, c -> val h = (tall.toPx() - fold.px).toInt().coerceAtLeast(0); val b = x.measure(c.copy(minHeight = 0, maxHeight = tall.roundToPx())); layout(b.width, h) { b.place(0, h - b.height) } }.graphicsLayer { alpha = (1 - fold.at * 1.8f).coerceIn(0f, 1f) }) {
                Row(Modifier.fillMaxWidth().height(tall).padding(start = 20.dp, end = 20.dp, bottom = 22.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically, body) } } } }
@Composable private fun TvHead(p: Page.Club, kit: Color) = OnVideo { Box(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(16.dp)).kit(kit)) { Mark(p.team, 190.dp)
    Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Crest(p.team, 54.dp, true); Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { Line(p.team.n, type.headlineSmallEmphasized, Color.White); Line(p.standing(), num, Color.White.copy(alpha = .86f)) } } } }

/* ---- Resumen ---- */
private fun LazyListScope.home(m: AppModel, p: Page.Club, roomy: Boolean) { val id = p.team.id; val g = p.games
    // Todo a la vez: si el próximo partido llegara después, quedaría por encima de lo que se ve.
    if (!p.ready && (g == null || p.figs == null)) return wait()
    val next = g?.next?.firstOrNull { !it.off }; if (next != null) { title(if (next.state == When.LIVE) "En directo" else "Próximo partido"); item("próximo") { MatchCard(m, next, m.foot.teams, Modifier.padding(horizontal = if (LocalTv.current) 4.dp else 16.dp).widthIn(max = 420.dp), true) } }
    val last = g?.done.orEmpty().filter { it.result(id) != null }.take(5).reversed(); if (last.isNotEmpty()) { title("Últimos partidos"); item("racha") { Row(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = if (LocalTv.current) 4.dp else 16.dp), Arrangement.spacedBy(6.dp)) { last.forEach { x -> Recent(x, id, Modifier.weight(1f)) { p.match = x.id; p.tab = LINEUP } }; repeat(5 - last.size) { Spacer(Modifier.weight(1f)) } } } }
    val f = p.figs.orEmpty(); val s = p.place?.second
    val nums = buildList { fun put(n: String, v: String?) { if (v != null) add(n to v) }; val pj = f["appearances"]?.takeIf { it > 0 }
        if (s != null) put("Ganados", "${s.w}").also { put("Empatados", "${s.d}"); put("Perdidos", "${s.l}") }
        if (pj != null) { put("Goles", f["totalGoals"]?.let { num(it.toInt()) }); put("En contra", f["goalsConceded"]?.let { num(it.toInt()) }); put("Porterías a cero", f["cleanSheet"]?.let { num(it.toInt()) }) } }
    if (nums.isNotEmpty()) { title(p.comp.n + p.squad?.season.orEmpty().let { if (it.isEmpty()) "" else ", $it" }); item("cifras") { Tiles(nums, roomy) } }
    item("mercado") { Market(m, p.team.n) }
    for ((n, k) in listOf("Goleadores" to "totalGoals", "Asistentes" to "goalAssists")) { val l = p.squad?.l.orEmpty().filter { it[k] > 0 }.sortedWith(compareByDescending<Player> { it[k] }.thenBy { it["appearances"] }).take(3)
        if (l.isNotEmpty()) { title(n); items(l, { "$k/${it.id}" }) { x -> PlayerRow(m, p, x) { Cell("${x[k]}", roomy, true) } } } }
    if (last.isEmpty() && next == null && nums.isEmpty()) note("Todavía no hay datos de este club en esta competición.")
}
@Composable private fun Market(m: AppModel, n: String) = ItemRow(Modifier.padding(top = 10.dp).widthIn(max = WIDE), click = { m.market(n) }) { Column(Modifier.weight(1f)) { Line(MARKET, type.titleSmallEmphasized); Line("Valor de mercado, fichajes y lesiones", type.bodySmall, color.onSurfaceVariant) }; Icon(if (LocalTv.current) Icons.Rounded.QrCode2 else Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(20.dp), color.onSurfaceVariant) }
/** Cifras en cuadros, de tres en tres o de seis en seis. */
@Composable private fun Tiles(l: List<Pair<String, String>>, roomy: Boolean) = Column(Modifier.widthIn(max = WIDE).padding(horizontal = if (LocalTv.current) 4.dp else 16.dp), Arrangement.spacedBy(6.dp)) { l.chunked(if (roomy) 6 else 3).forEach { r -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { r.forEach { (n, v) -> Tile(n, v, Modifier.weight(1f)) } } } }
@Composable private fun Tile(n: String, v: String, modifier: Modifier) = Column(modifier.clip(MaterialTheme.shapes.large).background(brand.cell).semantics(true) {}.padding(horizontal = 12.dp, vertical = 11.dp)) { Text(v, style = type.headlineSmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1); Line(n, type.bodySmall, color.onSurfaceVariant) }
private val WON = Color(0xFF2F7D4F); private val LOST = Color(0xFFB4413E); private val DRAWN = Color(0xFF66625B)
@Composable private fun Letter(r: Int, size: Dp = 24.dp) = Box(Modifier.size(size).background(if (r > 0) WON else if (r < 0) LOST else DRAWN, CircleShape), Alignment.Center) { Text(if (r > 0) "G" else if (r < 0) "P" else "E", color = Color.White, style = type.labelMediumEmphasized) }
/** Lo que se enfoca en la TV sin ser una fila. */
@Composable private fun Modifier.spot(click: (() -> Unit)? = null): Modifier { val tv = LocalTv.current; var foc by remember { mutableStateOf(false) }; val s = MaterialTheme.shapes.large
    return onFocusChanged { foc = it.isFocused }.then(if (tv && foc) Modifier.border(2.dp, color.primary, s) else Modifier).clip(s).background(brand.cell).then(if (click != null) Modifier.clickable(onClick = click) else if (tv) Modifier.focusable() else Modifier) }
@Composable private fun Recent(x: Match, id: String, modifier: Modifier, click: () -> Unit) { val r = x.result(id)!!; val o = x.rival(id); val s = x.mark(x.score!!)
    Column(modifier.spot(click).clearAndSetSemantics { contentDescription = "${if (r > 0) "Ganó" else if (r < 0) "Perdió" else "Empató"} $s, ${x.home.s} – ${x.away.s}" }.padding(vertical = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally) { Letter(r); Crest(o, 30.dp); Text(s, style = type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1); Text(dayMonth(x.at), color = color.onSurfaceVariant, style = type.labelSmall, maxLines = 1) } }

/* ---- Plantilla ---- */
@Composable private fun Flag(u: String, size: Dp = 20.dp) { if (u.isNotEmpty()) AsyncImage(u, null, Modifier.size(size)) }
/** La cara queda arriba en las fotos de cuerpo entero. */
@Composable private fun Face(x: Photo, size: Dp, modifier: Modifier = Modifier) = AsyncImage(x.url, null, modifier.size(size).clip(CircleShape).background(color.onSurface.copy(alpha = .08f)), alignment = BiasAlignment(0f, -.75f), contentScale = ContentScale.Crop)
/** La foto con la bandera en una esquina; sin foto, solo la bandera. */
@Composable internal fun Portrait(face: Photo?, flag: String) = Box(Modifier.size(40.dp), Alignment.Center) { if (face == null) Flag(flag) else { Face(face, 40.dp); Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 2.dp)) { Flag(flag, 16.dp) } } }
@Composable private fun PlayerRow(m: AppModel, p: Page.Club, x: Player, end: @Composable RowScope.() -> Unit) = ItemRow(Modifier.widthIn(max = WIDE), click = { m.showPlayer(p, x) }) { val face = p.faces[x.id]
    Text(x.num.ifEmpty { "–" }, Modifier.width(24.dp), color.onSurfaceVariant, style = num, textAlign = TextAlign.End, maxLines = 1)
    Portrait(face, x.flag)
    Column(Modifier.weight(1f)) { Line(x.n, type.titleSmallEmphasized); val l = if (p.tab == SQUAD) (if (x.age > 0) "${x.age} años" else "") else x.role.one(p.comp.women); if (l.isNotEmpty()) Line(l, type.bodySmall, color.onSurfaceVariant) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = end) }
private fun LazyListScope.squad(m: AppModel, p: Page.Club, roomy: Boolean) { val q = p.squad; if (q == null || q.l.isEmpty()) return if (q == null && !p.ready) wait() else note("ESPN no tiene la plantilla de este club.")
    for (r in Role.entries) { val l = q.l.filter { it.role == r }; if (l.isEmpty()) continue; val gk = r == Role.GOAL
        val cols = if (gk) listOf("PJ" to "appearances", "GC" to "goalsConceded", "Par" to "saves") else listOf("PJ" to "appearances", "Gol" to "totalGoals", "Asi" to "goalAssists") + if (roomy) listOf("TA" to "yellowCards", "TR" to "redCards") else emptyList()
        title(r.all(p.comp.women), cols.map { it.first }, roomy)
        items(l, { it.id }) { x -> PlayerRow(m, p, x) { cols.forEachIndexed { i, (_, k) -> Cell(if (x.known) "${x[k]}" else "–", roomy, i == 1 && x[k] > 0 && !gk) } } } }
}

/* ---- Partidos ---- */
private fun LazyListScope.games(m: AppModel, p: Page.Club) { val g = p.games ?: return if (p.ready) note("No se pudieron cargar los partidos.") else wait(); val id = p.team.id
    val (live, next) = g.next.partition { it.state == When.LIVE }
    for ((n, l) in listOf("En directo" to live, "Próximos" to next.take(10), "Resultados" to g.done.take(30))) { if (l.isEmpty()) continue; title(n); items(l, { it.id }) { x -> GameRow(x, id) { if (x.state == When.DONE && x.score != null) { p.match = x.id; p.tab = LINEUP } else m.showMatch(x) } } }
    if (g.next.isEmpty() && g.done.isEmpty()) note("No hay partidos de este club.")
}
@Composable private fun GameRow(x: Match, id: String, click: () -> Unit) { val r = if (x.state == When.DONE) x.result(id) else null
    ItemRow(Modifier.widthIn(max = WIDE), click = click) {
        Column(Modifier.width(62.dp)) { Line(dayMonth(x.at), type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM)); Line(if (x.off) x.note else if (x.state == When.LIVE) x.clock.ifEmpty { "Ahora" } else if (x.state == When.DONE) "Final" else if (x.timed) time(x.at) else "Sin hora", type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { for (h in listOf(true, false)) { val t = if (h) x.home else x.away; val me = t.id == id; Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) { Crest(t, 20.dp); Line(t.s, if (me) type.titleSmallEmphasized else type.bodyMedium, if (me) color.onSurface else color.secondary, Modifier.weight(1f))
            x.score?.let { s -> Text("${if (h) s.first else s.second}" + (x.pens?.let { q -> " (${if (h) q.first else q.second})" } ?: ""), color = if (me) color.onSurface else color.secondary, style = (if (me) type.titleSmallEmphasized else type.bodyMedium).copy(fontFeatureSettings = TNUM)) } } }
            Line(x.comp.n, type.bodySmall, color.onSurfaceVariant) }
        if (r != null) Letter(r) else if (x.state != When.DONE) Spacer(Modifier.width(24.dp)) } }

/* ---- Alineación ---- */
private fun LazyListScope.lineup(m: AppModel, p: Page.Club, kit: Color, roomy: Boolean) = item("alineación") { val g = p.games; val id = p.team.id; val tv = LocalTv.current
    if (g == null) return@item if (p.ready) Text("No se pudieron cargar los partidos.", Modifier.edge().padding(vertical = 14.dp), color.onSurfaceVariant, style = type.bodyLarge) else Loading(Modifier.fillMaxWidth().height(260.dp))
    val near = remember(g) { g.shown(System.currentTimeMillis()) }; val l = remember(near, p.match) { val x = g.done.firstOrNull { it.id == p.match }; if (x != null && x !in near) near + x else near }
    var got by remember { mutableStateOf<Pair<Match, Lineup?>?>(null) }; var err by remember { mutableStateOf("") }; var turn by remember { mutableIntStateOf(0) }
    // Sin elegir partido, el último que la tenga: la de un amistoso o la del que está por empezar puede faltar.
    LaunchedEffect(l, p.match, turn) { err = ""; if (got?.first?.id != p.match && p.match.isNotEmpty()) got = null
        try { val x = l.firstOrNull { it.id == p.match }; if (x != null) got = x to m.foot.lineup(x, p.team) else { got = l.take(4).firstNotNullOfOrNull { y -> m.foot.lineup(y, p.team)?.let { y to it } } ?: l.firstOrNull()?.let { it to null } } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Alineación", e); err = e.message ?: "No se pudo cargar" } }
    if (l.isEmpty()) return@item Text("Todavía no ha jugado ningún partido.", Modifier.edge().padding(vertical = 14.dp), color.onSurfaceVariant, style = type.bodyLarge)
    val row = rememberLazyListState(); val x = got?.first; LaunchedEffect(x?.id) { val i = l.indexOfFirst { it.id == x?.id }; if (i >= 0) row.reveal(i) }
    Column { LazyRow(Modifier.padding(vertical = 4.dp).sideways(row), row, contentPadding = PaddingValues(horizontal = if (tv) 0.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(l, { it.id }) { y -> val o = y.rival(id); val on = y.id == (x?.id ?: p.match); Pill(o.s + (y.score?.let { " " + y.mark(it) } ?: ""), on, mark = { Crest(o, 22.dp, onDark(on)) }) { p.match = y.id } } }
        if (err.isNotEmpty()) return@Column Blank("No se pudo cargar la alineación", err.trimEnd('.') + ".", action = "Reintentar") { turn++ }
        val now = got ?: return@Column Loading(Modifier.fillMaxWidth().height(300.dp)); val a = now.second
        Row(Modifier.widthIn(max = WIDE).fillMaxWidth().edge().padding(top = 8.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Line(now.first.let { y -> "${y.home.s} ${y.score?.let(y::mark) ?: "–"} ${y.away.s}" }, type.titleMediumEmphasized, lines = 2); Line("${now.first.comp.n} · ${soonDay(now.first.at)}", type.bodyMedium, color.onSurfaceVariant) }; if (a != null) Text(a.form, style = type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM)) }
        if (a == null) return@Column Text(if (now.first.state == When.DONE) "ESPN no tiene la alineación de este partido." else "La alineación se publica alrededor de una hora antes del partido.", Modifier.edge().padding(vertical = 14.dp), color.onSurfaceVariant, style = type.bodyLarge)
        val open = { y: Man -> m.showPlayer(p, p.squad?.l?.firstOrNull { it.id == y.id } ?: Player(y.id, y.n, y.n, y.num, if (y.pos == "G") Role.GOAL else Role.MID, 0, "", "", null)) }
        val rest = @Composable { mod: Modifier -> Column(mod) { for ((n, k) in listOf("Cambios" to a.came, "En el banquillo" to a.bench)) if (k.isNotEmpty()) { Text(n, Modifier.edge().padding(top = 14.dp, bottom = 6.dp), style = type.titleMediumEmphasized); k.forEach { y -> SubRow(y) { open(y) } } } } }
        if (roomy) Row(Modifier.widthIn(max = 1040.dp)) { Pitch(a, kit, Modifier.padding(horizontal = if (tv) 4.dp else 16.dp).weight(1f).widthIn(max = 460.dp), open); rest(Modifier.weight(1f)) } else { Pitch(a, kit, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), open); rest(Modifier) } }
}
@Composable private fun Marks(y: Man, size: Dp = 15.dp) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) { repeat(y.goals.coerceAtMost(4)) { Icon(Icons.Rounded.SportsSoccer, if (it == 0) many(y.goals, "gol", "goles") else null, Modifier.size(size)) }
    if (y.yellow || y.red) Box(Modifier.size(size * .62f, size * .88f).background(if (y.red) Color(0xFFE5484D) else Color(0xFFF2C230), RoundedCornerShape(2.dp)).semantics { contentDescription = if (y.red) "Expulsión" else "Tarjeta amarilla" }) }
@Composable private fun SubRow(y: Man, click: () -> Unit) = ItemRow(Modifier.widthIn(max = WIDE), click = click) { Text(y.num.ifEmpty { "–" }, Modifier.width(24.dp), color.onSurfaceVariant, style = num, textAlign = TextAlign.End, maxLines = 1); Column(Modifier.weight(1f)) { Line(y.n, type.titleSmallEmphasized); if (y.came && y.swap.isNotEmpty()) Line("Por ${y.swap}", type.bodySmall, color.onSurfaceVariant) }; Marks(y, 17.dp) }
/** El campo visto desde detrás de la portería propia: el portero abajo y el ataque hacia arriba. */
@Composable private fun Pitch(a: Lineup, kit: Color, modifier: Modifier, open: (Man) -> Unit) = OnVideo { val shape = MaterialTheme.shapes.extraLarge; val keeper = if (kit.luma() < .09f) Color(0xFF9A7418) else Color(0xFF2B2A28)
    Column(modifier.clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF1E5638), Color(0xFF17442C)))).drawBehind { val c = Color.White.copy(alpha = .17f); val s = Stroke(1.5.dp.toPx()); val w = size.width; val h = size.height; val e = 12.dp.toPx(); val bw = w * .5f; val bh = h * .13f
        drawRect(c, Offset(e, e), Size(w - 2 * e, h - 2 * e), style = s); drawLine(c, Offset(e, h / 2), Offset(w - e, h / 2), s.width); drawCircle(c, w * .13f, Offset(w / 2, h / 2), style = s)
        for (y in listOf(e, h - e - bh)) drawRect(c, Offset((w - bw) / 2, y), Size(bw, bh), style = s) }.padding(vertical = 16.dp, horizontal = 8.dp), Arrangement.spacedBy(6.dp)) {
        a.rows.reversed().forEach { l -> Row(Modifier.fillMaxWidth()) { l.forEach { y -> Box(Modifier.weight(1f), Alignment.Center) { Spot(y, if (y.pos == "G") keeper else kit, Modifier.widthIn(max = 104.dp).fillMaxWidth()) { open(y) } } } } } } }
private fun Color.luma() = .2126f * red * red + .7152f * green * green + .0722f * blue * blue
@Composable private fun Spot(y: Man, c: Color, modifier: Modifier, click: () -> Unit) { val tv = LocalTv.current; var foc by remember { mutableStateOf(false) }; val lit = tv && foc
    Column(modifier.onFocusChanged { foc = it.isFocused }.clip(RoundedCornerShape(12.dp)).background(if (lit) Color.White.copy(alpha = .24f) else Color.Transparent).clickable(onClick = click).semantics(true) {}.padding(vertical = 4.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
        Box { Box(Modifier.padding(horizontal = 12.dp).size(40.dp).background(c, CircleShape).border(if (lit) 3.dp else 1.5.dp, Color.White.copy(alpha = if (lit) 1f else .85f), CircleShape), Alignment.Center) { Text(y.num, color = Color.White, style = type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1) }
            if (y.goals > 0) Row(Modifier.align(Alignment.TopEnd).offset(x = if (y.goals > 1) 10.dp else 2.dp, y = (-3).dp).background(Color.White, CircleShape).padding(horizontal = 3.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.SportsSoccer, many(y.goals, "gol", "goles"), Modifier.size(13.dp), tint = Color.Black); if (y.goals > 1) Text("${y.goals}", Modifier.padding(start = 1.dp, end = 2.dp).clearAndSetSemantics {}, Color.Black, style = type.labelSmallEmphasized) }
            if (y.yellow || y.red) Box(Modifier.align(Alignment.TopStart).padding(start = 8.dp).size(10.dp, 14.dp).background(if (y.red) Color(0xFFE5484D) else Color(0xFFF2C230), RoundedCornerShape(2.dp)).semantics { contentDescription = if (y.red) "Expulsión" else "Tarjeta amarilla" })
            if (y.left) Icon(Icons.Rounded.KeyboardArrowDown, "Cambiado", Modifier.align(Alignment.BottomEnd).padding(end = 6.dp).size(16.dp).background(LOST, CircleShape), tint = Color.White) }
        Line(y.short, type.labelMediumEmphasized, Color.White, Modifier.padding(horizontal = 2.dp), align = TextAlign.Center) } }

/* ---- Estadísticas ---- */
private fun LazyListScope.stats(p: Page.Club, roomy: Boolean) { val f = p.figs ?: return wait(); val l = figures(f); if (l.isEmpty()) return note("Todavía no hay estadísticas de este club en ${p.comp.n}.")
    item("de") { Text(p.comp.n + p.squad?.season.orEmpty().let { if (it.isEmpty()) "" else ", $it" } + " · " + many(f["appearances"]!!.toInt(), "partido", "partidos"), Modifier.edge().padding(top = 8.dp), color.onSurfaceVariant, style = type.bodyMedium) }
    groups(l, roomy) }
private fun LazyListScope.groups(l: List<Pair<String, List<Figure>>>, roomy: Boolean) {
    val cells: @Composable (Pair<String, List<Figure>>, Modifier) -> Unit = { (n, g), mod -> Column(mod) { Text(n, Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp), style = type.titleMediumEmphasized)
        Column(Modifier.fillMaxWidth().spot().padding(horizontal = 16.dp, vertical = 8.dp)) { g.forEach { x -> Column(Modifier.semantics(true) {}.padding(vertical = 8.dp), Arrangement.spacedBy(7.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.n, style = type.bodyLarge); if (x.note.isNotEmpty()) Text(x.note, color = color.onSurfaceVariant, style = type.bodySmall.copy(fontFeatureSettings = TNUM)) }; Text(x.v, style = type.titleMediumEmphasized.copy(fontFeatureSettings = TNUM)) }; if (x.part != null) Meter(x.part, Modifier.fillMaxWidth(), color.onSurface.copy(alpha = .72f), 4.dp) } } } } }
    if (roomy) l.chunked(2).forEach { two -> item("g/" + two[0].first) { Row(Modifier.widthIn(max = WIDE).padding(horizontal = if (LocalTv.current) 4.dp else 16.dp), Arrangement.spacedBy(12.dp)) { two.forEach { cells(it, Modifier.weight(1f)) }; if (two.size == 1) Spacer(Modifier.weight(1f)) } } }
    else l.forEach { g -> item("g/" + g.first) { cells(g, Modifier.padding(horizontal = 16.dp)) } }
}

/* ---- Un jugador ---- */
private val SPANS = listOf("Temporada", "Carrera")
@Composable fun StarScreen(m: AppModel, p: Page.Star) { val f = m.foot; val tv = LocalTv.current; val c = p.club; val x = p.who; val w = c.comp.women; val kit = remember(c.team) { kits(c.team, c.team).first }; val chosen = remember { FocusRequester() }; var turn by remember { mutableIntStateOf(0) }; var err by remember { mutableStateOf("") }
    LaunchedEffect(p, turn) { err = ""; if (p.ready) return@LaunchedEffect
        // Desde el buscador solo se sabe quién es: falta en qué club y liga juega.
        if (p.loose) try { f.locate(p.who)?.let { (who, team, comp) -> val club = Page.Club(team, comp); club.faces = p.club.faces; try { club.squad = f.squad(team, comp) } catch (e: NetError) { Log.add("Plantilla", e) }; p.who = club.squad?.l?.firstOrNull { it.id == who.id } ?: who; p.club = club }; p.loose = false }
            catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Ficha del jugador", e); err = e.message ?: "No se pudo cargar"; return@LaunchedEffect }
        val who = p.who; val club = p.club; val y = club.squad?.year.orEmpty()
        suspend fun part(go: suspend () -> Unit) = try { go() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Ficha del jugador", e) }
        // Cada parte aparece en su sitio: si llegaran sueltas, lo que se está leyendo daría saltos.
        coroutineScope { launch { part { p.photo = f.photos(listOf(who.id))[who.id] } }; launch { part { p.bio = f.person(who) } }
            coroutineScope { launch { part { if (y.isNotEmpty()) p.figs = f.numbers(who, club.comp, y) } }; launch { part { p.career = f.career(who, club.team, club.comp) } } }; p.ready = true } }
    // La carrera son unas veinte consultas: solo si se mira.
    LaunchedEffect(p.tab, p.loose, turn) { if (p.tab == 1 && !p.loose && p.life == null) { err = ""; try { p.life = f.history(p.who, p.club.comp) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Carrera del jugador", e); err = e.message ?: "No se pudo cargar" } } }
    val name = if (x.known || x.age > 0) x.n else p.bio?.n?.ifEmpty { null } ?: x.n; val fold = rememberFold(STAR); val face = p.photo
    val sub = listOf(if (x.num.isEmpty()) "" else "Dorsal ${x.num}", if (x.known || x.age > 0) x.role.one(w) else "", c.team.s).filter { it.isNotEmpty() }.joinToString(" · ")
    val who = @Composable { big: Boolean -> Line(name, if (big) type.headlineMediumEmphasized else type.headlineSmallEmphasized, Color.White, lines = if (big) 2 else 1); Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Flag(x.flag); Line(sub, num, Color.White.copy(alpha = .86f)) } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier.topPadding().padding(top = 18.dp).padding(horizontal = 28.dp) else Modifier.page().nestedScroll(fold))) {
        if (tv) OnVideo { Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(16.dp)).kit(kit)) { Mark(c.team, 200.dp); Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { if (face != null) Face(face, 74.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) { who(false) } } } }
        else KitHead(m, c.team, kit, fold, STAR, name, { if (face != null) Face(face, 32.dp) }, {}) { if (face != null) Face(face, 104.dp, Modifier.border(2.dp, Color.White.copy(alpha = .8f), CircleShape)); Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { who(true) } }
        Row(Modifier.padding(top = if (tv) 8.dp else 10.dp).padding(horizontal = if (tv) 0.dp else 20.dp).enters(chosen), Arrangement.spacedBy(8.dp)) { SPANS.forEachIndexed { i, n -> Pill(n, p.tab == i, if (p.tab == i) Modifier.focusRequester(chosen) else Modifier) { p.tab = i } }; if (tv) Pill(MARKET, false, icon = Icons.Rounded.QrCode2) { m.market(name) } }
        val tab = p.tab; val life = if (tab == 1) p.life else null; val list = if (tab == 0) p.list else p.lifeList       // fijos: la lista se vuelve a leer sola y no puede ver la pestaña nueva con los datos de la anterior
        if (err.isNotEmpty() && (p.loose || tab == 1 && life == null)) return@Column Blank("No se pudo cargar el jugador", err.trimEnd('.') + ".", action = "Reintentar") { turn++ }
        if (if (tab == 0) !p.ready else life == null) return@Column Loading(Modifier.fillMaxSize())
        BoxWithConstraints { val roomy = maxWidth >= 560.dp
            key(tab) { LazyColumn(Modifier.fillMaxSize().bar(list), list, contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp)) { if (life == null) star(m, p, name, roomy) else life(m, p, life, roomy); source(m, p) } } } }
}
private fun LazyListScope.star(m: AppModel, p: Page.Star, name: String, roomy: Boolean) { val c = p.club; val x = p.who; val gk = x.role == Role.GOAL; val f = p.figs.orEmpty(); val season = c.comp.n + c.squad?.season.orEmpty().let { if (it.isEmpty()) "" else ", $it" }
    // Si falla lo detallado, vale lo que traía la plantilla.
    val get = { k: String -> f[k]?.toInt() ?: x[k] }; val played = get("appearances") > 0
    if (played) { title(season); item("cifras") { Tiles(listOfNotNull("Partidos" to num(get("appearances")), f["starts"]?.let { "Titular" to num(it.toInt()) }, f["minutes"]?.takeIf { it > 0 }?.let { "Minutos" to num(it.toInt()) }) + if (gk) listOf("Paradas" to num(get("saves")), "En contra" to num(get("goalsConceded"))) + listOfNotNull(f["cleanSheet"]?.let { "Porterías a cero" to num(it.toInt()) }) else listOf("Goles" to num(get("totalGoals")), "Asistencias" to num(get("goalAssists")), "Tarjetas" to num(get("yellowCards") + get("redCards"))), roomy) } }
    else note(if (c.comp.n.isEmpty()) "ESPN no tiene datos de esta temporada." else "Todavía no ha jugado en ${c.comp.n} esta temporada.")
    item("mercado") { if (!LocalTv.current) Market(m, name) }
    val last = p.career?.last.orEmpty(); if (last.isNotEmpty()) { title("Últimos partidos", if (gk) listOf("Par", "GC") else listOf("Gol", "Asi"), roomy); items(last, { "u/${it.id}" }) { g -> OutingRow(g, gk, roomy) } }
    val sp = p.career?.splits.orEmpty(); if (sp.isNotEmpty()) { title("Por competición", if (gk) listOf("Tit", "Par", "GC") else listOf("Tit", "Gol", "Asi"), roomy); items(sp.size, { "c/$it" }) { i -> val s = sp[i]; InfoRow { Column(Modifier.weight(1f)) { Line(s.n, type.titleSmallEmphasized); if (s.team.isNotEmpty()) Line(s.team, type.bodySmall, color.onSurfaceVariant) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (if (gk) listOf("starts", "saves", "goalsConceded") else listOf("starts", "totalGoals", "goalAssists")).forEachIndexed { j, k -> Cell("${s[k]}", roomy, j == 1 && s[k] > 0) } } } } }
    groups(figures(f, x.role), roomy)
    val b = p.bio; val facts = listOf("Edad" to if (x.age > 0) "${x.age} años" else "", "Nacimiento" to b?.born.orEmpty(), "Altura" to b?.tall.orEmpty(), "Peso" to b?.weight.orEmpty(), "País" to x.land).filter { it.second.isNotEmpty() }
    if (facts.isNotEmpty()) { title("Datos"); item("datos") { Column(Modifier.widthIn(max = WIDE).padding(horizontal = if (LocalTv.current) 4.dp else 16.dp).fillMaxWidth().spot().padding(horizontal = 16.dp, vertical = 8.dp)) { facts.forEach { (n, v) -> Row(Modifier.semantics(true) {}.padding(vertical = 8.dp)) { Text(n, Modifier.weight(1f), style = type.bodyLarge); Text(v, style = type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM)) } } } } }
}
private fun LazyListScope.source(m: AppModel, p: Page.Star) = item("fuente") { val h = p.photo; Column(Modifier.edge().padding(top = 16.dp)) { Text("Datos de ESPN", color = color.onSurfaceVariant, style = type.bodySmall)
        // La licencia de las fotos obliga a citar al autor.
        if (h != null) Text("Foto de ${h.by}, en Wikimedia Commons", (if (LocalTv.current || h.page.isEmpty()) Modifier else Modifier.clickable(onClickLabel = "Ver la foto original") { if (!m.host.open(h.page)) m.say("No hay ningún navegador instalado") }).padding(vertical = 8.dp), color.onSurfaceVariant, style = type.bodySmall) } }
/** Toda la carrera: totales, equipos, temporadas y competiciones. */
private fun LazyListScope.life(m: AppModel, p: Page.Star, h: History, roomy: Boolean) { val gk = p.who.role == Role.GOAL; val a = h.all; val cols = if (gk) listOf("PJ" to "appearances", "Par" to "saves", "GC" to "goalsConceded") else listOf("PJ" to "appearances", "Gol" to "totalGoals", "Asi" to "goalAssists"); val heads = cols.map { it.first }
    if (h.empty) return note("ESPN no tiene los datos de su carrera.")
    title("Toda su carrera"); item("cifras") { Tiles(listOf("Partidos" to "appearances", "Titular" to "starts", "Minutos" to "minutes").map { (n, k) -> n to num(a[k]) } + if (gk) listOf("Paradas" to num(a["saves"]), "En contra" to num(a["goalsConceded"]), "Porterías a cero" to num(a["cleanSheet"])) else listOf("Goles" to num(a["totalGoals"]), "Asistencias" to num(a["goalAssists"]), "Tarjetas" to num(a["yellowCards"] + a["redCards"])), roomy) }
    fun rows(t: String, l: List<Pair<Tally, String>>, open: Boolean = false) { if (l.isEmpty()) return; title(t, heads, roomy); items(l.size, { "$t/$it" }) { i -> val (s, sub) = l[i]; val team = s.team; InfoRow(if (open && team != null && s.known) ({ m.showClub(team) }) else null) { if (team != null) Crest(team, 28.dp)
        Column(Modifier.weight(1f)) { Line(s.n, type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM)); if (sub.isNotEmpty()) Line(sub, type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, lines = 2) }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { cols.forEachIndexed { j, (_, k) -> Cell(if (s.known) "${s[k]}" else "–", roomy, j == 1 && s[k] > 0) } } } } }
    rows("Equipos", h.teams, true); rows("Temporadas en clubes", h.seasons.map { it to it.team?.n.orEmpty() }); rows("Competiciones", h.comps.map { it to "" })
    note("Los totales no cuentan los amistosos de clubes ni las categorías inferiores. En ESPN pueden faltar partidos antiguos.")
}
/** Una fila que solo informa: en la TV se enfoca para poder bajar hasta ella. */
@Composable private fun InfoRow(click: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) = Row(Modifier.widthIn(max = WIDE).padding(horizontal = if (LocalTv.current) 4.dp else 16.dp, vertical = 3.dp).fillMaxWidth().spot(click).semantics(true) {}.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically, content)
@Composable private fun OutingRow(g: Outing, gk: Boolean, roomy: Boolean) = InfoRow { Letter(g.res); Crest(g.rival, 28.dp)
    Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Line(g.rival.s, type.titleSmallEmphasized, modifier = Modifier.weight(1f, false)); Text(g.score, style = type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1) }; Line("${dayMonth(g.at)} · ${if (g.started) "Titular" else "Suplente"} · ${g.comp}", type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (if (gk) listOf("saves", "goalsConceded") else listOf("totalGoals", "goalAssists")).forEachIndexed { i, k -> Cell("${g[k]}", roomy, i == 0 && g[k] > 0) } } }
