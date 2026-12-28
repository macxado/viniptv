package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.MOVIE
import es.macxado.viniptv.data.SERIES
import es.macxado.viniptv.data.Update
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun Tab.icon(): ImageVector = when (this) { Tab.HOME -> Icons.Rounded.Home; Tab.LIVE -> Icons.Rounded.LiveTv; Tab.MOVIES -> Icons.Rounded.Movie; Tab.SERIES -> Icons.Rounded.VideoLibrary; Tab.FOOTBALL -> Icons.Rounded.SportsSoccer; Tab.SEARCH -> Icons.Rounded.Search; Tab.SETTINGS -> Icons.Rounded.Settings }

@Composable fun Root(m: AppModel) = CompositionLocalProvider(LocalTv provides m.tv, LocalNoBar provides (m.store.settings.noBar && !m.tv)) { TvScrolls(TV_ALL, m.tv) { ViniTheme(m.store.settings) {
    SystemLook(m)
    val r = m.fresh; val free = m.free && (!m.intro || LocalClockStill); LaunchedEffect(r, free) { if (r != null && free) { m.fresh = null; m.offer(r) } }
    val untold = m.sync.untold; LaunchedEffect(untold, free, r) { if (untold && free && r == null && !LocalClockStill) { delay(1200); m.tellLog() } }
    run { Surface(Modifier.fillMaxSize().page(), color = Color.Transparent, contentColor = color.onSurface) {
        BoxWithConstraints(Modifier.softened(!m.tv && m.sheet != null && !m.full)) {
            val wide = maxWidth >= 600.dp; val twoPane = maxWidth >= 840.dp || (wide && maxWidth > maxHeight)
            // Por encima del reproductor: al volver de un canal o de una película, la búsqueda y la videoteca siguen donde estaban.
            val libs = remember(m) { mapOf(MOVIE to LibState(), SERIES to LibState()) }; val search = remember(m) { SearchState() }; val home = remember(m) { HomeState() }
            when {
                m.pipMode && m.pb.play != null -> LocalVideo.current(m, Modifier.fillMaxSize(), true)
                m.tv -> TvRoot(m)
                m.full && m.pb.play != null -> OnVideo { PlayerScreen(m) }
                m.choosing -> WhoScreen(m)
                else -> Shell(m, wide, twoPane, libs, search, home)
            }
            if (!m.tv) { FloatOnBack(m); Back(m) }
            if (!m.pipMode && !m.tv) NapNote(m, Modifier.align(Alignment.TopCenter).topPadding())
            val t = m.toast; LaunchedEffect(t) { if (t != null) { kotlinx.coroutines.delay(2600); m.toast = null } }
            if (m.update.state == Update.S.LOADING && !m.full && !m.pipMode) Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp, start = 20.dp, end = 20.dp).clip(MaterialTheme.shapes.large).background(color.inverseSurface).padding(start = 20.dp, end = if (m.tv) 20.dp else 6.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 44.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Text("Descargando la versión ${m.update.found?.v}", color = color.inverseOnSurface, style = type.bodyMediumEmphasized); Meter(m.update.part, Modifier.width(96.dp), color.inverseOnSurface, 4.dp); if (!m.tv) RoundIcon(Icons.Rounded.Close, "Cancelar la descarga", tint = color.inverseOnSurface) { m.update.cancel() } }
            if (t != null && !m.pipMode) Text(t, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (m.full) 110.dp else 96.dp, start = 20.dp, end = 20.dp).clip(MaterialTheme.shapes.large).background(color.inverseSurface).padding(horizontal = 20.dp, vertical = 14.dp), color.inverseOnSurface, style = type.bodyMediumEmphasized)
        }
        // Fuera de lo que se desenfoca: en Windows la hoja va en la misma ventana.
        val over = m.full && m.pb.play != null; if (!m.tv) { if (PC && over) OnVideo { SheetHost(m.sheet, true) { m.sheet = null } } else SheetHost(m.sheet) { m.sheet = null } }
        if (!m.tv) PinHost(m)
        if (m.intro && !m.pipMode && !LocalClockStill) Intro { m.intro = false }
    } }
} } }

/** Atrás con vista previa: la ficha se encoge con el dedo y deja ver lo de debajo. */
private val backProgress = mutableFloatStateOf(0f)
@Composable private fun Back(m: AppModel) = OnBackGesture(m.full || m.choosing && m.src.playlist != null || m.pages.isNotEmpty() || (m.tab != m.first && m.src.playlist != null)) { ev ->
    try { ev.collect { backProgress.floatValue = it.progress }; m.back() } catch (e: CancellationException) { throw e } finally { backProgress.floatValue = 0f }
}

@Composable private fun Shell(m: AppModel, wide: Boolean, twoPane: Boolean, libs: Map<String, LibState>, search: SearchState, home: HomeState) {
    val spatial = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>(); val fx = motion.defaultEffectsSpec<Float>()
    Box(Modifier.fillMaxSize()) {
        if (m.store.settings.playlists.isEmpty()) Welcome(m, wide) else Main(m, wide, twoPane, libs, search, home)
        // El pointerInput vacío para los toques en los huecos de la página: si no, llegarían a lo que hay debajo
        AnimatedContent(m.pages.lastOrNull(), Modifier.fillMaxSize().then(if (m.pages.isEmpty()) Modifier else Modifier.pointerInput(Unit) {}.graphicsLayer { val k = backProgress.floatValue; scaleX = 1f - k * .1f; scaleY = 1f - k * .1f; translationX = k * 24.dp.toPx(); shape = androidx.compose.foundation.shape.RoundedCornerShape((k * 32).dp); clip = k > 0f }),
            transitionSpec = { if (targetState != null) (slideInHorizontally(spatial) { it / 4 } + fadeIn(fx)) togetherWith fadeOut(fx) else fadeIn(fx) togetherWith (slideOutHorizontally(spatial) { it / 4 } + fadeOut(fx)) }, label = "pagina") { p ->
            RollHost(Modifier.fillMaxSize()) { when (p) { is Page.Info -> InfoScreen(m, p, twoPane); is Page.Form -> FormScreen(m, p); is Page.Tunnel -> WireScreen(m, p); is Page.Groups -> GroupsScreen(m, p); Page.Keys -> KeysScreen(m); is Page.Set -> SettingsPage(m, p.part); is Page.Cast -> CastScreen(m, p); is Page.Carta -> CartaScreen(m, p, twoPane); is Page.Past -> PastScreen(m, p, twoPane); Page.Downloads -> DownloadsScreen(m); is Page.Table -> TableScreen(m, p); is Page.Club -> ClubScreen(m, p); is Page.Star -> StarScreen(m, p); is Page.Find -> FindScreen(m, p); Page.Teams -> TeamsScreen(m); Page.Comps -> CompsScreen(m); Page.Favs -> FavsScreen(m); is Page.Chans -> FavsScreen(m, p.gid); Page.Search -> SearchScreen(m, search, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(), true); Page.Link -> LinkScreen(m); else -> {} } }
        }
    }
}

@Composable private fun Main(m: AppModel, wide: Boolean, twoPane: Boolean, libs: Map<String, LibState>, search: SearchState, home: HomeState) {
    // Con la pantalla de inicio, en el móvil el buscador pasa a la cabecera: en la barra no caben siete.
    val up = !wide && m.store.settings.home; val kinds = m.src.live; val tabs = if (up) m.tabs - Tab.SEARCH else m.tabs
    if (up && m.tab == Tab.SEARCH) LaunchedEffect(Unit) { m.tab = m.first; m.pages += Page.Search }
    // En el móvil las secciones se cambian también deslizando. Tocar la barra salta directamente, sin pasar por las de en medio.
    val pager = rememberPagerState(tabs.indexOf(m.tab).coerceAtLeast(0)) { tabs.size }
    LaunchedEffect(m.tab, tabs.size) { val i = tabs.indexOf(m.tab); if (i >= 0 && pager.currentPage != i) pager.scrollToPage(i) }
    val now by rememberUpdatedState(tabs); val keys = LocalFocusManager.current
    LaunchedEffect(pager) { var hand = false; launch { pager.interactionSource.interactions.collect { if (it is DragInteraction.Start) { hand = true; keys.clearFocus() } } }
        snapshotFlow { if (pager.isScrollInProgress) -1 else pager.currentPage }.collect { i -> if (i >= 0 && hand) { hand = false; now.getOrNull(i)?.let { if (it != m.tab) m.go(it) } } } }
    val float = !wide; val haze = rememberHaze(); val mini = m.pb.play?.let { p -> if (m.pb.cast.on) m.tab != Tab.LIVE || p.mode == Mode.VOD else m.tab != Tab.LIVE && p.mode == Mode.LIVE } == true
    CompositionLocalProvider(LocalSeek provides if (up) ({ m.pages += Page.Search }) else null) { Box(Modifier.fillMaxSize()) { Row(Modifier.fillMaxSize().then(if (float) Modifier.behind(haze).then(if (brand.glass) Modifier.page() else Modifier) else Modifier)) {
        if (wide) NavigationRail(containerColor = if (brand.glass) Color.Transparent else color.surface, header = if (twoPane && m.lists) { { RailLogo(m) } } else null) { Spacer(Modifier.weight(1f)); tabs.forEach { t -> NavigationRailItem(m.tab == t, { m.go(t) }, { Icon(t.icon(), null) }, label = { Text(t.label) }, colors = NavigationRailItemDefaults.colors(selectedIconColor = color.onPrimary, selectedTextColor = color.onSurface, indicatorColor = color.primary, unselectedIconColor = color.onSurfaceVariant, unselectedTextColor = color.onSurfaceVariant)) }; Spacer(Modifier.weight(1f)) }
        Column(Modifier.weight(1f)) {
            Box(Modifier.weight(1f)) {
                val nav = if (wide) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + (if (mini) 156.dp else 84.dp)
                @Composable fun section(t: Tab) = when {
                    t == Tab.SETTINGS -> if (m.settingsShut) Box(Modifier.topPadding()) { ShutPane(m, t == m.tab) } else SettingsScreen(m, nav)
                    m.problem.isNotEmpty() && kinds == null -> Box(Modifier.topPadding()) { Blank("No se pudo abrir la lista", m.problem + ".", action = "Reintentar", other = m.offline()) { m.start() } }
                    kinds == null -> Loading(Modifier.fillMaxSize(), logo = true)
                    t == Tab.HOME -> HomeScreen(m, home, nav)
                    t == Tab.LIVE -> LiveScreen(m, twoPane, nav)
                    t == Tab.MOVIES -> LibraryScreen(m, MOVIE, libs[MOVIE]!!, nav)
                    t == Tab.SERIES -> LibraryScreen(m, SERIES, libs[SERIES]!!, nav)
                    t == Tab.FOOTBALL -> FootballScreen(m, nav)
                    else -> SearchScreen(m, search, nav)
                }
                if (m.busy != null) Loading(Modifier.fillMaxSize(), m.busy, true)
                else if (!float) RollHost(Modifier.fillMaxSize()) { section(m.tab) }
                else HorizontalPager(pager, Modifier.fillMaxSize(), key = { tabs[it] }) { i -> val t = tabs[i]
                    // El vídeo solo puede estar en un sitio: mientras se desliza hacia Directo sigue en el reproductor pequeño.
                    val video = LocalVideo.current; CompositionLocalProvider(LocalVideo provides if (t == m.tab) video else { _, mod, _ -> Box(mod.background(Color.Black)) }) { RollHost(Modifier.fillMaxSize().nestedScroll(Stay), nav) { section(t) } }
                }
            }
            if (mini && wide) MiniPlayer(m, Modifier.navigationBarsPadding())
        }
    }
        // Sin desenfoque debajo, el contenido se apaga al llegar a la barra para que no compita con ella.
        if (float && !brand.glass) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 108.dp).background(Brush.verticalGradient(listOf(Color.Transparent, color.background.copy(alpha = .94f)))))
        if (float) CompositionLocalProvider(LocalHaze provides haze) { Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) { if (mini) MiniPlayer(m, Modifier); FloatingBar(m, tabs, pager) } }
    } }
}

/** Lo que le sobra a una fila o a la guía al llegar a su tope no cambia de sección. */
private object Stay : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset(available.x, 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

/**
 * Barra flotante del móvil. En los temas translúcidos desenfoca lo que pasa por debajo; en los lisos es opaca. La marca de la elegida sigue al dedo.
 * Los iconos se dibujan dos veces, recortados por la marca: cada parte tiene siempre el color que se lee sobre su fondo, también a medio camino.
 */
@Composable private fun FloatingBar(m: AppModel, tabs: List<Tab>, pager: PagerState) { val glass = brand.glass
    BoxWithConstraints(Modifier.fillMaxWidth().then(if (glass) Modifier else Modifier.shadow(12.dp, CircleShape)).height(68.dp).float(CircleShape, clear = true, rest = color.surfaceContainerHigh).padding(6.dp)) {
        val w = maxWidth / tabs.size; val at = androidx.compose.animation.core.animateFloatAsState((pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, tabs.lastIndex.toFloat()), motion.fastSpatialSpec(), label = "barra")
        val path = remember { Path() }
        fun Modifier.cut(op: ClipOp) = drawWithContent { val x = at.value * w.toPx(); path.rewind(); path.addRoundRect(RoundRect(x, 0f, x + w.toPx(), size.height, CornerRadius(size.height / 2))); clipPath(path, op) { this@drawWithContent.drawContent() } }
        Row(Modifier.cut(ClipOp.Difference)) { tabs.forEach { t -> Box(Modifier.width(w).height(56.dp).clip(CircleShape).selectable(t == m.tab, role = Role.Tab) { m.go(t) }) { BarItem(t, if (glass) color.onSurface.copy(alpha = .82f) else color.onSurfaceVariant, type.labelSmall) } } }
        Box(Modifier.graphicsLayer { translationX = at.value * w.toPx() }.size(w, 56.dp).clip(CircleShape).background(if (!glass) color.primary else if (brand.dark) Color.White.copy(alpha = .2f) else Color.White.copy(alpha = .85f)).then(if (glass) Modifier.border(edge(), CircleShape) else Modifier))
        Row(Modifier.cut(ClipOp.Intersect).clearAndSetSemantics { }) { tabs.forEach { t -> Box(Modifier.width(w).height(56.dp)) { BarItem(t, if (glass) color.primary else color.onPrimary, type.labelSmallEmphasized) } } }
    }
}
@Composable private fun BarItem(t: Tab, c: Color, style: TextStyle) = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) { Icon(t.icon(), null, Modifier.size(23.dp), c); Text(t.label, Modifier.padding(top = 2.dp), c, style = style, maxLines = 1, softWrap = false) }

/** El directo sigue sonando al cambiar de pestaña. */
@Composable private fun MiniPlayer(m: AppModel, modifier: Modifier) {
    val pl = m.pb.play ?: return; val c = pl.channel; val now = rememberNow(); m.epg.version; val p = pl.prog ?: c?.let { m.epg.at(it, now) }; val tv = m.pb.cast.dev; val title = pl.vod?.title ?: p?.title ?: pl.name
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).float(MaterialTheme.shapes.large, rest = color.surfaceContainerHigh).clickable(onClickLabel = if (tv != null) "Abrir los controles" else "Volver al directo") { if (tv != null && (c == null || pl.mode != Mode.LIVE)) m.full = true else m.go(Tab.LIVE) }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LocalVideo.current(m, Modifier.size(92.dp, 52.dp).clip(MaterialTheme.shapes.medium), false)
        Column(Modifier.weight(1f)) { Line(title, type.titleSmallEmphasized); Line(if (tv != null) "En ${tv.name}" else if (p != null) pl.name else "En directo", type.bodySmall, color.onSurfaceVariant) }
        val ps = m.pb.state == PState.PAUSED; RoundIcon(if (ps) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (ps) "Reanudar" else "Pausar") { m.pb.toggle() }; if (tv != null) CastButton(m) else RoundIcon(Icons.Rounded.Close, "Cerrar canal") { m.pb.stop() }
    }
}
