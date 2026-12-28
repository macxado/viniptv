package es.macxado.viniptv.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/* Zona de fútbol: partidos del día, en qué canal se ven y clasificaciones. */

private val Match.names get() = "${home.s} – ${away.s}"
internal fun Match.mark(p: Pair<Int, Int>) = "${p.first}–${p.second}"
/** Lo que va arriba a la derecha de la tarjeta: hora, minuto o cómo acabó. */
private fun Match.tag() = when { off -> note; state == When.LIVE -> clock.ifEmpty { "En directo" }; state == When.DONE -> if (note.isEmpty()) "Final" else "Final, ${note.lowercase()}"; !timed -> "Hora por confirmar"; else -> time(at) }

/* ---- Acciones ---- */
private val AppModel.kick get() = System.currentTimeMillis()
internal fun AppModel.playMatch(x: Match) { val c = foot.on[x.id]?.firstOrNull()?.ch ?: return showMatch(x); watch(c) }
/** Todo lo de un partido: dónde verlo, goles, equipos que se siguen y clasificación. */
internal fun AppModel.showMatch(x: Match) { val l = foot.on[x.id].orEmpty(); val now = kick; val open = x.state == When.LIVE || x.soon(now); val mine = foot.teams
    val past = l.firstOrNull { s -> s.pr != null && src.canArchive(s.ch, s.pr, now) }
    sheet = Sheet(x.score?.let { "${x.home.n} ${x.mark(it)} ${x.away.n}" } ?: "${x.home.n} – ${x.away.n}", buildList {
        if (x.state == When.DONE) past?.let { s -> add(Option("Ver el partido", s.ch.n, main = true, icon = Icons.Rounded.PlayArrow) { playArchive(s.ch, s.pr!!) }) }
        else { fun on(s: Shown) = Option(s.ch.n, groupOf(s.ch), art = { ChannelLogo(s.ch.l, s.ch.n, Modifier.size(76.dp, 40.dp)) }, part = "Dónde verlo") { watch(s.ch) }
            if (open && l.isNotEmpty()) add(Option("Ver el partido", main = true, icon = Icons.Rounded.PlayArrow) { watch(l[0].ch) })
            if (open && past != null) add(Option("Ver desde el principio", icon = Icons.Rounded.Replay, wide = true) { playArchive(past.ch, past.pr!!) })
            l.take(if (l.size > 5) 4 else 5).forEach { add(on(it)) }
            if (l.size > 5) add(Option("Todos los canales", "${l.size}", icon = Icons.Rounded.GridView, part = "Dónde verlo") { sheet = Sheet("Dónde verlo", l.map { on(it).copy(part = "") }, x.names) })
            if (!x.off) add(Option(if (l.isEmpty()) "Elegir canal" else "Elegir otro canal", icon = Icons.Rounded.Add, part = "Dónde verlo") { chooseMatchChannel(x) }) }
        if (x.state == When.NEXT && !x.off && x.timed) bell.has(x).let { on -> add(Option(if (on) "Quitar el aviso" else "Avisarme", icon = if (on) Icons.Rounded.NotificationsOff else Icons.Rounded.NotificationsActive) { bell.set(x, !on, l.firstOrNull()?.ch?.n.orEmpty()); say(if (on) "Aviso quitado" else "Te avisaremos " + if (store.settings.kickMin == 0) "cuando empiece" else Bell.LEADS.first { it.first == store.settings.kickMin }.second) }) }
        if (x.comp.table) add(Option("Clasificación", x.comp.n, icon = Icons.Rounded.Leaderboard) { pages += Page.Table(x.comp) })
        for (t in listOf(x.home, x.away)) add(Option(t.s, if (t.id in mine) "Dejar de seguir" else "Seguir", art = { Crest(t, 40.dp) }) { val was = t.id in mine; foot.follow(t); say(if (was) "Ya no sigues a este equipo" else "Sus partidos saldrán los primeros") })
    }, "${x.comp.n} · " + if (x.off) x.note else if (x.state == When.LIVE) "En directo" + (if (x.clock.isEmpty()) "" else ", ${x.clock}") else if (x.state == When.DONE) "Final, ${dayName(x.at).lowercase()}" else dayName(x.at) + if (x.timed) ", ${time(x.at)}" else "",
        listOfNotNull(x.pens?.let { "${x.mark(it)} en los penaltis." }, if (x.state != When.DONE && !x.off && l.isEmpty() && foot.list?.any { it.id == x.id } == true) "Ningún canal de tu lista lo anuncia en la guía." else null).joinToString("\n\n"),
        listOf(true to x.home, false to x.away).mapNotNull { (h, t) -> x.goals.filter { it.home == h && !it.red }.takeIf { it.isNotEmpty() }?.let { g -> t.s to g.joinToString(", ") { "${it.who} ${it.min}'".trim() } } } +
            x.goals.filter { it.red }.let { g -> if (g.isEmpty()) emptyList() else listOf("Expulsados" to g.joinToString(", ") { "${it.who} ${it.min}' (${(if (it.home) x.home else x.away).s})".trim() }) }, deeds = false) }
/** Primero el grupo, para no dar con uno de otro país, y luego el canal, con lo que está dando. */
private fun AppModel.chooseMatchChannel(x: Match) { val my = foot.picked(x)?.let { src.byKey[it] }; val by = src.channels(Source.ALL).groupBy { it.g }; val sport = foot.sports().mapTo(HashSet()) { it.g }; val from = src.lands(); val mine = store.user.foot
    val gs = src.shown(LIVE, src.groups).filter { it.id in by }.sortedBy { g -> if (g.id in mine) 0 else 4 - 3 * (from[g.id] ?: 0) + if (foot.sporty(g)) 0 else if (g.id in sport) 1 else 2 }; if (gs.isEmpty()) return say("Tu lista no tiene canales")
    fun inside(g: Group) { val now = kick; sheet = Sheet(g.n, by[g.id].orEmpty().take(400).map { c -> Option(c.n, epg.at(c, now)?.title.orEmpty(), on = c.k == my?.k) { foot.pick(x, c); if (x.state == When.LIVE || x.soon(now)) watch(c) else say("Canal guardado para este partido") } }, x.names) }
    sheet = Sheet("Elige un grupo", buildList { if (!kid) add(Option("Elegir mis grupos de fútbol", main = true, icon = Icons.Rounded.Tune) { pages += Page.Groups(LIVE, foot = true) })
        if (foot.picked(x) != null) add(Option("Quitar el canal elegido", icon = Icons.Rounded.Close, wide = true) { foot.pick(x, null); later { foot.find() } })
        gs.forEach { g -> add(Option(g.n, num(by[g.id].orEmpty().size), g.id == my?.g) { inside(g) }) } }, x.names) }

/* ---- Pantalla ---- */
@Composable fun FootballScreen(m: AppModel, bottom: Dp) {
    val f = m.foot; val tv = LocalTv.current; val here = m.tab == Tab.FOOTBALL && !m.away; val now = rememberNow(); val teams = f.teams
    if (here) LaunchedEffect(f.day, m.store.settings.noComps) { while (true) { f.load(); delay(f.wait()) } }
    // Se ha tocado el aviso de un partido: se abre en cuanto se sabe en qué canal está, o tras una espera prudente.
    m.wantMatch?.let { id -> if (here) LaunchedEffect(id) { withTimeoutOrNull(12_000) { snapshotFlow { f.list?.any { it.id == id } == true && (f.on[id] != null || !f.searching) }.first { it } }
        // La guía acaba de llegar: falta el último repaso.
        withTimeoutOrNull(1_500) { snapshotFlow { f.on[id] != null }.first { it } }; m.wantMatch = null; f.list?.firstOrNull { it.id == id }?.let { m.showMatch(it) } } }
    val live = m.src.live; val see = m.src.view
    if (here && f.list != null) { LaunchedEffect(live, see, f.day) { if (f.day in 0..1) f.ask() }
        // La guía va llegando a trozos: se repasa como mucho dos veces por segundo.
        LaunchedEffect(live, see) { snapshotFlow { f.list to m.epg.version }.conflate().collect { f.find(); delay(500) } } }
    val all = f.list; val by = remember(all) { all.orEmpty().map { it.comp }.distinct().sortedBy { it.rank } }
    val some = remember(all, f.comp, m.store.settings.teams) { all.orEmpty().filter { x -> when (f.comp) { "" -> true; Football.MINE -> f.mine(x, teams); else -> x.comp.slug == f.comp } }.let { l -> l.sortedBy { !f.mine(it, teams) } } }
    // Al cambiar de día puede no haber partidos de la competición elegida.
    LaunchedEffect(all) { if (all != null && f.comp.isNotEmpty() && f.comp != Football.MINE && by.none { it.slug == f.comp }) f.comp = "" }
    if (teams.isEmpty() && f.comp == Football.MINE) LaunchedEffect(Unit) { f.comp = "" }
    val parts = remember(some) { listOf("En directo" to some.filter { it.state == When.LIVE }, "Próximos" to some.filter { it.state == When.NEXT }, "Terminados" to some.filter { it.state == When.DONE }.sortedWith(compareBy({ !f.mine(it, teams) }, { it.comp.rank }, { it.at }))).filter { it.second.isNotEmpty() } }
    val first = parts.firstOrNull()?.second?.firstOrNull()?.id; val aim = f.last.takeIf { l -> some.any { it.id == l } } ?: ""
    val today = remember { FocusRequester() }; val league = remember { FocusRequester() }; val enter = remember { FocusRequester() }; var inside by remember { mutableStateOf(false) }
    // En la TV, al abrir la zona el foco pasa al primer partido en cuanto llega.
    if (tv) LaunchedEffect(first != null) { if (first != null && f.jump) { f.jump = false; repeat(12) { withFrameNanos {}; if (!inside) { delay(60); return@repeat }; if (runCatching { enter.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } } }
    DisposableEffect(Unit) { onDispose { if (m.tab != Tab.FOOTBALL) { f.jump = true; f.last = "" } } }
    val days = rememberLazyListState(); val comps = rememberLazyListState(); val side = if (tv) 40.dp else 20.dp
    val pills = listOf("" to "Todos") + listOf(Football.MINE to "Mis equipos") + by.map { it.slug to it.n }
    LaunchedEffect(f.comp, pills.size) { val i = pills.indexOfFirst { it.first == f.comp }; if (i >= 0) comps.reveal(i) }
    LazyVerticalGrid(GridCells.Adaptive(if (tv) 256.dp else 300.dp), Modifier.fillMaxSize().topPadding().onFocusChanged { inside = it.hasFocus }.then(if (tv) Modifier.focusProperties { onEnter = { if (aim.isEmpty() || !runCatching { enter.requestFocus() }.getOrDefault(false)) runCatching { today.requestFocus() } } }.focusGroup() else Modifier).bar(f.grid), f.grid,
        PaddingValues(start = 20.dp, end = side, bottom = bottom + 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        fun wide(k: String, content: @Composable () -> Unit) = item(k, { GridItemSpan(maxLineSpan) }, "ancho") { content() }
        wide("título") { BoxWithConstraints { val tight = !tv && maxWidth < 350.dp; Row(Modifier.padding(top = if (tv) 24.dp else 16.dp), verticalAlignment = Alignment.CenterVertically) { Text("Fútbol", Modifier.weight(1f), style = if (tv) type.headlineMediumEmphasized else type.headlineLargeEmphasized, maxLines = 1); if (tv) HoldHint("ver los canales y más opciones", Modifier.padding(end = 16.dp)); val find = { m.pages += Page.Find() }
            if (tv) Pill("Buscar", false, Modifier.padding(end = 8.dp), icon = Icons.Rounded.Search, click = find)
            val table = { m.pages += Page.Table(f.tableFor()) }; if (tight) RoundIcon(Icons.Rounded.Leaderboard, "Clasificación", click = table) else Pill("Clasificación", false, icon = Icons.Rounded.Leaderboard, click = table)
            if (!tv) RoundIcon(Icons.Rounded.Search, "Buscar un club o un jugador", click = find)
            if (tv) Pill("Ajustes", false, Modifier.padding(start = 8.dp), icon = Icons.Rounded.Tune) { m.openPart(Part.FOOTBALL) } else RoundIcon(Icons.Rounded.Tune, "Ajustes de fútbol") { m.openPart(Part.FOOTBALL) } } } }
        wide("días") { LazyRow(Modifier.bleed(20.dp, side).sideways(days).enters(today), days, contentPadding = PaddingValues(start = 20.dp, end = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items((-1..Football.DAYS).toList()) { d -> Pill(dayName(f.lo(d, now), now), f.day == d, if (f.day == d) Modifier.focusRequester(today) else Modifier) { f.last = ""; f.day = d } } } }
        wide("ligas") { LazyRow(Modifier.bleed(20.dp, side).sideways(comps).enters(league), comps, contentPadding = PaddingValues(start = 20.dp, end = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(pills, { it.first }) { (k, n) -> Pill(n, f.comp == k, if (f.comp == k) Modifier.focusRequester(league) else Modifier, icon = if (k == Football.MINE) Icons.Rounded.Star else null, mark = by.firstOrNull { it.slug == k && it.logo != 0 }?.let { c -> { LeagueMark(c, 22.dp, onDark(f.comp == k)) } }) { if (k == Football.MINE && teams.isEmpty()) m.pages += Page.Teams else { f.last = ""; f.comp = k } } }
        } }
        if (all == null) wide("estado") { if (f.err.isEmpty()) Loading(Modifier.fillMaxWidth().height(260.dp)) else Blank("No se pudieron cargar los partidos", f.err.trimEnd('.') + ".", Modifier.offset(x = (-32).dp), "Reintentar") { m.later { f.load() } } }
        else if (COMPS.all { it.slug in f.hidden }) wide("ninguna") { Blank("No has elegido ninguna liga", "Elige las que quieres ver aquí.", Modifier.offset(x = (-32).dp), "Elegir ligas") { m.pages += Page.Comps } }
        else if (some.isEmpty()) wide("nada") { Blank(if (f.comp == Football.MINE) "Tus equipos no juegan" else "Sin partidos", if (f.comp == Football.MINE) "Ninguno de los que sigues juega ese día." else "Ese día no se juega nada en las ligas que has elegido.", Modifier.offset(x = (-32).dp), if (f.day < Football.DAYS) "Ver el próximo día con partidos" else null) { m.later { if (!f.ahead()) m.say("No hay partidos en los próximos días") } } }
        for ((n, l) in parts) { wide(n) { Text(n, Modifier.padding(top = 10.dp), style = type.titleMediumEmphasized) }
            items(l, { it.id }, contentType = { "partido" }) { x -> MatchCard(m, x, teams, (if (x.id == aim.ifEmpty { first }) Modifier.focusRequester(enter) else Modifier).onFocusChanged { if (it.isFocused) f.last = x.id }) } }
        if (all != null) wide("fuente") { Text("Datos de ESPN", Modifier.padding(top = 8.dp), color.onSurfaceVariant, style = type.bodySmall) }
    }
}
/** El logo de una píldora va sobre fondo oscuro, salvo en la elegida, que se llena de claro. */
@Composable internal fun onDark(on: Boolean) = if (LocalTv.current || !on) !brand.light else brand.light
/** En la TV, al entrar en una fila el foco va a lo elegido, no a lo que caiga más cerca. */
@Composable internal fun Modifier.enters(fr: FocusRequester) = if (!LocalTv.current) this else focusProperties { onEnter = { runCatching { fr.requestFocus() } } }.focusGroup()

/** Escudo para fondo oscuro. No todos los equipos lo tienen: si falta, el normal ([plain]). */
internal fun Team.crest(dark: Boolean, plain: Boolean) = if (dark && !plain) logo.replace("/soccer/500/", "/soccer/500-dark/") else logo
@Composable internal fun Crest(t: Team, size: Dp, dark: Boolean = !brand.light) { var plain by remember(t.logo) { mutableStateOf(false) }; val u = t.crest(dark, plain); var ok by remember(u) { mutableStateOf(false) }
    Box(Modifier.size(size), Alignment.Center) { if (!ok) Box(Modifier.fillMaxSize().background(color.onSurface.copy(alpha = .08f), CircleShape), Alignment.Center) { Text(initials(t.s).take(1), Modifier.clearAndSetSemantics {}, color.onSurfaceVariant, style = type.labelMedium) }
        if (u.isNotEmpty()) AsyncImage(u, null, Modifier.fillMaxSize(), onState = { ok = it is AsyncImagePainter.State.Success; if (it is AsyncImagePainter.State.Error) plain = true }) } }

/** Colores de los dos lados de la tarjeta: los del equipo, apagados lo justo para que se lea en blanco encima. Si los dos visten igual, el de fuera lleva su segundo color. */
internal fun kits(h: Team, a: Team): Pair<Color, Color> {
    fun hex(s: String) = s.toLongOrNull(16)?.takeIf { s.length == 6 }?.let { Color(0xFF000000 or it) }
    fun pick(t: Team) = listOfNotNull(hex(t.c), hex(t.alt))
    // Se oscurece multiplicando, no por luminosidad: así el azul no se vuelve morado. El amarillo aguanta algo más de luz, y el blanco queda en plata: el segundo color de ESPN suele ser el de otra camiseta (el del Real Madrid es verde).
    fun tone(x: Color?): Color { if (x == null) return Color(0xFF35322D); val v = Tones.of(x); if (v[0] < 14) return lerp(x, Color.White, .13f); val top = if (v[1] > 30 && v[2] in 60.0..115.0 || v[1] < 9 && v[0] > 80) 47.0 else 38.0
        var k = 1f; while (k > .2f && Tones.of(Color(x.red * k, x.green * k, x.blue * k))[0] > top) k -= .02f; return Color(x.red * k, x.green * k, x.blue * k) }
    fun far(p: Color, q: Color) = kotlin.math.abs(p.red - q.red) + kotlin.math.abs(p.green - q.green) + kotlin.math.abs(p.blue - q.blue)
    val home = tone(pick(h).firstOrNull()); val out = pick(a).map(::tone).ifEmpty { listOf(tone(null)) }; return home to if (far(home, out[0]) > .24f) out[0] else out.maxBy { far(home, it) } }

/** Un escudo enorme y tenue detrás de cada equipo. No sale de su mitad y se apaga hacia el centro: en una tarjeta estrecha, los dos se pisarían. */
@Composable private fun BoxScope.Ghost(t: Team, home: Boolean, h: Dp) { if (t.logo.isEmpty()) return; val size = h * 1.4f; var plain by remember(t.logo) { mutableStateOf(false) }
    val fade = remember(home) { val l = arrayOf(0f to Color.Black, .62f to Color.Black, 1f to Color.Transparent); Brush.horizontalGradient(*if (home) l else l.map { (p, c) -> 1 - p to c }.reversed().toTypedArray()) }
    Box(Modifier.align(if (home) Alignment.CenterStart else Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.5f).graphicsLayer { alpha = .26f; compositingStrategy = CompositingStrategy.Offscreen; clip = true }.drawWithContent { drawContent(); drawRect(fade, blendMode = BlendMode.DstIn) }, Alignment.Center) {
        AsyncImage(t.crest(true, plain), null, Modifier.offset(x = size * if (home) -.12f else .12f).requiredSize(size), onState = { if (it is AsyncImagePainter.State.Error) plain = true }) } }

/** [dated]: fuera de la lista del día, con la fecha y sin el canal. */
@Composable internal fun MatchCard(m: AppModel, x: Match, teams: Set<String>, modifier: Modifier, dated: Boolean = false) {
    val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val down by src.collectIsPressedAsState(); val lit = tv && foc; val now = rememberNow()
    val l = m.foot.on[x.id]; val c = l?.firstOrNull()?.ch; val live = x.state == When.LIVE; val open = live || x.soon(now); val shape = MaterialTheme.shapes.large; val done = x.state == When.DONE
    val more = { m.showMatch(x) }; val quick = open && c != null; val (a, b) = remember(x.home, x.away) { kits(x.home, x.away) }; val ring = color.primary; val h = if (dated) 152.dp else 188.dp /* igual para todas: sin canal, los escudos se centran */
    val k by animateFloatAsState(if (down) .97f else if (lit) 1.04f else 1f, motion.fastSpatialSpec(), label = "pulsar"); val names = "${x.home.n}, ${x.away.n}. "
    // En la TV, OK en un partido que se juega lo pone; en el móvil hay un botón para eso y la tarjeta abre los detalles.
    OnVideo { val soft = Color.White.copy(alpha = .84f)
        Box(modifier.fillMaxWidth().height(h).graphicsLayer { scaleX = k; scaleY = k }.then(if (lit) Modifier.border(3.dp, ring, shape) else Modifier).clip(shape).background(Brush.horizontalGradient(0f to a, .3f to a, .7f to b, 1f to b)).menu(more)
            .semantics { contentDescription = names }.combinedClickable(src, if (tv) null else LocalIndication.current, onLongClickLabel = "Más opciones", onLongClick = more, onClick = { if (tv && quick) m.playMatch(x) else more() })) {
            Ghost(x.home, true, h); Ghost(x.away, false, h)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .22f), .45f to Color.Black.copy(alpha = .1f), 1f to Color.Black.copy(alpha = .62f))))
            Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
                Row(Modifier.padding(top = 10.dp).height(22.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Line(x.comp.n + if (dated) " · " + soonDay(x.at) else "", type.labelMedium, soft, Modifier.weight(1f))
                    if (x.state == When.NEXT && m.bell.has(x)) Icon(Icons.Rounded.Notifications, "Con aviso", Modifier.size(15.dp), tint = Color.White)
                    if (m.foot.mine(x, teams)) Icon(Icons.Rounded.Star, "Juega tu equipo", Modifier.size(15.dp), tint = Color.White) }
                Box(Modifier.weight(1f), Alignment.Center) { Row(verticalAlignment = Alignment.Top) { Side(x, true); Middle(x, soft); Side(x, false) } }       // los escudos, a la misma altura aunque un nombre ocupe dos líneas
                if (!done && !x.off && !dated) Row(Modifier.padding(bottom = 4.dp).height(if (tv) 40.dp else 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    if (c != null) { ChannelLogo(c.l, c.n, Modifier.size(34.dp, 24.dp)); Line(c.n + if (l.size > 1) " y ${l.size - 1} más" else "", type.bodyMedium, Color.White, Modifier.weight(1f)); LockMark(m, c)
                        if (quick) if (tv) Icon(Icons.Rounded.PlayArrow, null, Modifier.size(22.dp), tint = Color.White) else RoundIcon(Icons.Rounded.PlayArrow, "Ver en ${c.n}", Modifier.padding(4.dp).background(Color.White.copy(alpha = .22f), CircleShape), 40.dp, tint = Color.White) { m.playMatch(x) } }
                    else Line(if (m.foot.searching) "Buscando el canal…" else "Sin canal en la guía", type.bodyMedium, soft)
                } else Spacer(Modifier.height(10.dp))
            }
        }
    }
}
/** Escudo y nombre. El que ha perdido se apaga un poco. */
@Composable private fun RowScope.Side(x: Match, home: Boolean) { val t = if (home) x.home else x.away; val lost = x.state == When.DONE && x.score?.let { (p, q) -> val g = if (home) p to q else q to p; val s = x.pens?.let { if (home) it else it.second to it.first }; g.first < g.second || g.first == g.second && s != null && s.first < s.second } == true
    Column(Modifier.weight(1f).alpha(if (lost) .72f else 1f), Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally) { Crest(t, 54.dp, true); Text(t.s, color = Color.White, style = if (LocalTv.current && t.s.split(' ').maxOf { it.length } > 9) type.labelMediumEmphasized else type.labelLargeEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) } }
/** Hora o marcador, con el minuto debajo. Con 12 horas, «a. m.» o «p. m.» va aparte y en pequeño: junto a la hora no cabe entre los dos equipos. */
@Composable private fun Middle(x: Match, soft: Color) = Column(Modifier.widthIn(min = 74.dp).padding(horizontal = if (LocalTv.current) 2.dp else 6.dp).heightIn(min = 70.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { val s = x.score; val live = x.state == When.LIVE
    if (s != null) Text(x.mark(s), color = Color.White, style = type.headlineLargeEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1) else if (!x.off && x.timed) { val t = time(x.at); val half = t.substringAfter(' ', "")
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(t.substringBefore(' '), color = Color.White, style = type.headlineSmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1); if (half.isNotEmpty()) Text(half, color = soft, style = type.labelMedium, maxLines = 1) } }
    if (x.pens != null) Text("${x.mark(x.pens)} pen.", color = soft, style = type.labelMedium.copy(fontFeatureSettings = TNUM), maxLines = 1)
    if (live || x.off || !x.timed || x.state == When.DONE) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { if (live) Box(Modifier.size(7.dp).background(Color.White, CircleShape)); Text(if (x.state == When.DONE && x.pens != null) "Final" else x.tag(), color = if (live || x.off) Color.White else soft, style = type.labelLarge.copy(fontFeatureSettings = TNUM), maxLines = 2, textAlign = TextAlign.Center) } }

/** Logo de una liga. */
@Composable internal fun LeagueMark(c: Comp, size: Dp, dark: Boolean = !brand.light) { var plain by remember(c, dark) { mutableStateOf(false) }; if (c.logo != 0) AsyncImage(c.mark(dark && !plain), null, Modifier.size(size), onState = { if (it is AsyncImagePainter.State.Error && dark) plain = true }) }

/* ---- Clasificación ---- */
@Composable fun TableScreen(m: AppModel, p: Page.Table) { val first = p.comp; val comp = p.at; val all = remember { m.foot.tables().let { if (first in it) it else listOf(first) + it } }; val row = rememberLazyListState(); val chosen = remember { FocusRequester() }
    LaunchedEffect(comp) { m.foot.table = comp.slug; row.reveal(all.indexOf(comp)) }
    var l by remember { mutableStateOf<List<Pair<String, List<Standing>>>?>(null) }; var err by remember { mutableStateOf("") }; var turn by remember { mutableIntStateOf(0) }; val tv = LocalTv.current; val ls = p.lists.getOrPut(comp.slug) { LazyListState() }; val teams = m.foot.teams; val back = remember { FocusRequester() }
    LaunchedEffect(turn, comp) { err = ""; l = null; try { l = m.foot.table(comp) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Clasificación", e); err = e.message ?: "No se pudo cargar" } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Line("Clasificación", if (tv) type.headlineMediumEmphasized else type.headlineSmallEmphasized, modifier = Modifier.padding(horizontal = if (tv) 20.dp else 8.dp, vertical = 12.dp)) }
        LazyRow(Modifier.sideways(row).enters(chosen), row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(all, { it.slug }) { c -> Pill(c.n, c == comp, if (c == comp) Modifier.focusRequester(chosen) else Modifier, mark = { LeagueMark(c, 22.dp, onDark(c == comp)) }) { p.last = ""; p.at = c } } }
        // En la TV, al volver de un club el foco sigue en él.
        if (tv && p.last.isNotEmpty()) LaunchedEffect(l != null) { if (l != null) repeat(20) { withFrameNanos {}; if (runCatching { back.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(60) } }
        val got = l; if (err.isNotEmpty()) return@Column Blank("No se pudo cargar la clasificación", err.trimEnd('.') + ".", action = "Reintentar") { turn++ }
        if (got == null) return@Column Loading(Modifier.fillMaxSize()); if (got.isEmpty()) return@Column Blank("Sin clasificación", "Todavía no hay datos de esta competición.")
        BoxWithConstraints { val roomy = maxWidth >= 560.dp; val cols = if (roomy) listOf("PJ", "G", "E", "P", "DG", "Pts") else listOf("PJ", "DG", "Pts"); val nums = type.bodyMedium.copy(fontFeatureSettings = TNUM); val pad = if (tv) 14.dp else 28.dp
            @Composable fun RowScope.cell(t: String, strong: Boolean = false, dim: Boolean = true) = Text(t, Modifier.width(if (roomy) 44.dp else 34.dp), if (strong || !dim) color.onSurface else color.onSurfaceVariant, style = if (strong) type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM) else nums, textAlign = TextAlign.End, maxLines = 1)
            LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(bottom = 40.dp)) {
                got.forEachIndexed { gi, (n, rows) ->
                    item("c$gi") { Row(Modifier.widthIn(max = 880.dp).fillMaxWidth().padding(start = pad, end = pad, top = if (gi == 0) 4.dp else 20.dp, bottom = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Line(if (got.size > 1) n else "", type.titleMediumEmphasized, modifier = Modifier.weight(1f)); cols.forEach { cell(it) } } }
                    items(rows, { "$gi/${it.team.id}" }) { s -> ItemRow(Modifier.widthIn(max = 880.dp).then(if (s.team.id == p.last) Modifier.focusRequester(back) else Modifier).semantics(true) { contentDescription = "${s.rank}, ${s.team.n}, ${many(s.pts, "punto", "puntos")}" + if (s.zone.isEmpty()) "" else ". ${s.zone}" }, on = s.team.id in teams, click = { p.last = s.team.id; m.pages += Page.Club(s.team, comp).apply { place = (if (got.size > 1) n else "") to s } }) {
                        Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.size(4.dp, 24.dp).clip(CircleShape).background(s.tint?.let { Color(0xFF000000 or it) } ?: Color.Transparent)); Text("${s.rank}", Modifier.width(22.dp), color.onSurfaceVariant, style = nums, textAlign = TextAlign.End); Crest(s.team, 26.dp); Line(s.team.s, type.titleSmallEmphasized, modifier = Modifier.weight(1f)) }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { cell("${s.pj}"); if (roomy) { cell("${s.w}"); cell("${s.d}"); cell("${s.l}") }; cell((if (s.dg > 0) "+" else if (s.dg < 0) "−" else "") + kotlin.math.abs(s.dg)); cell("${s.pts}", true) } } }
                }
                val zones = got.flatMap { it.second }.filter { it.tint != null && it.zone.isNotEmpty() }.distinctBy { it.zone }
                if (zones.isNotEmpty()) item("zonas") { FlowRow(Modifier.padding(horizontal = pad, vertical = 16.dp), Arrangement.spacedBy(18.dp), Arrangement.spacedBy(8.dp)) { zones.forEach { z -> Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Box(Modifier.size(4.dp, 16.dp).clip(CircleShape).background(Color(0xFF000000 or z.tint!!))); Text(z.zone, color = color.onSurfaceVariant, style = type.bodySmall) } } } }
                item("fuente") { Text("Datos de ESPN", Modifier.padding(horizontal = pad), color.onSurfaceVariant, style = type.bodySmall) }
            } }
    }
}
