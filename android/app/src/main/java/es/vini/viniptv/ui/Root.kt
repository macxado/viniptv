package es.vini.viniptv.ui

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import es.vini.viniptv.*
import es.vini.viniptv.data.MOVIE
import es.vini.viniptv.data.SERIES
import kotlinx.coroutines.CancellationException

internal fun Tab.icon(): ImageVector = when (this) { Tab.LIVE -> Icons.Rounded.LiveTv; Tab.MOVIES -> Icons.Rounded.Movie; Tab.SERIES -> Icons.Rounded.VideoLibrary; Tab.SEARCH -> Icons.Rounded.Search; Tab.SETTINGS -> Icons.Rounded.Settings }

@Composable fun Root(m: AppModel) = CompositionLocalProvider(LocalTv provides m.tv, LocalNoBar provides (m.store.settings.noBar && !m.tv)) { ViniTheme(m.store.settings) {
    SystemLook(m)
    run { Surface(Modifier.fillMaxSize().page(), color = Color.Transparent, contentColor = color.onSurface) {
        BoxWithConstraints(Modifier.softened(!m.tv && m.sheet != null && !m.full)) {
            val wide = maxWidth >= 600.dp; val twoPane = maxWidth >= 840.dp || (wide && maxWidth > maxHeight)
            when {
                m.pipMode && m.pb.play != null -> LocalVideo.current(m, Modifier.fillMaxSize(), true)
                m.tv -> TvRoot(m)
                m.full && m.pb.play != null -> OnVideo { PlayerScreen(m) }
                m.choosing -> WhoScreen(m)
                else -> Shell(m, wide, twoPane)
            }
            if (!m.tv) { FloatOnBack(m); Back(m); SheetHost(m.sheet) { m.sheet = null } }
            val t = m.toast; LaunchedEffect(t) { if (t != null) { kotlinx.coroutines.delay(2600); m.toast = null } }
            if (t != null && !m.pipMode) Text(t, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (m.full) 110.dp else 96.dp, start = 20.dp, end = 20.dp).clip(MaterialTheme.shapes.large).background(color.inverseSurface).padding(horizontal = 20.dp, vertical = 14.dp), color.inverseOnSurface, style = type.bodyMediumEmphasized)
        }
        if (m.intro && !m.pipMode && !LocalClockStill) Intro { m.intro = false }
    } }
} }

/** Iconos de la barra de estado según el modo, y el color del sistema para las teles de la cuenta. */
@Composable private fun SystemLook(m: AppModel) {
    val act = LocalActivity.current; val s = m.store.settings; val light = !brand.dark && !(m.full && m.pb.play != null) && !m.pipMode; val live = light && !(m.tab == Tab.LIVE && m.pages.isEmpty() && m.pb.play != null)
    SideEffect { act?.window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).apply { isAppearanceLightStatusBars = live; isAppearanceLightNavigationBars = light } } }
    val dark = brand.dark; LaunchedEffect(s.theme, s.tint, dark) { act?.let { splashLook(it, s.theme, dark, s.tint == "system") } }
    val ctx = LocalContext.current; LaunchedEffect(s.tint) { if (s.tint == "system" && !m.tv) { val h = systemSeed(ctx); if (h.isNotEmpty() && h != s.sysSeen) m.store.update { it.copy(seed = h, sysSeen = h) } } }
}

/** Salir con «Atrás» con un vídeo en marcha lo deja en la ventana flotante, igual que al ir a Inicio. */
@Composable private fun FloatOnBack(m: AppModel) { val act = LocalActivity.current as? MainActivity; androidx.activity.compose.BackHandler(act != null && m.store.settings.pip && m.pb.watching) { act?.float() } }

/** Atrás con vista previa: la ficha se encoge con el dedo y deja ver lo de debajo. */
private val backProgress = mutableFloatStateOf(0f)
@Composable private fun Back(m: AppModel) = PredictiveBackHandler(m.full || m.choosing && m.src.playlist != null || m.pages.isNotEmpty() || (m.tab != Tab.LIVE && m.src.playlist != null)) { ev ->
    try { ev.collect { backProgress.floatValue = it.progress }; m.back() } catch (e: CancellationException) { throw e } finally { backProgress.floatValue = 0f }
}

@Composable private fun Shell(m: AppModel, wide: Boolean, twoPane: Boolean) {
    val libs = remember { mapOf(MOVIE to LibState(), SERIES to LibState()) }; val search = remember { SearchState() }; val spatial = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>(); val fx = motion.defaultEffectsSpec<Float>()
    Box(Modifier.fillMaxSize()) {
        if (m.store.settings.playlists.isEmpty()) Welcome(m, wide) else Main(m, wide, twoPane, libs, search)
        AnimatedContent(m.pages.lastOrNull(), Modifier.fillMaxSize().then(if (m.pages.isEmpty()) Modifier else Modifier.graphicsLayer { val k = backProgress.floatValue; scaleX = 1f - k * .1f; scaleY = 1f - k * .1f; translationX = k * 24.dp.toPx(); shape = androidx.compose.foundation.shape.RoundedCornerShape((k * 32).dp); clip = k > 0f }),
            transitionSpec = { if (targetState != null) (slideInHorizontally(spatial) { it / 4 } + fadeIn(fx)) togetherWith fadeOut(fx) else fadeIn(fx) togetherWith (slideOutHorizontally(spatial) { it / 4 } + fadeOut(fx)) }, label = "pagina") { p ->
            when (p) { is Page.Info -> InfoScreen(m, p, twoPane); is Page.Form -> FormScreen(m, p); Page.Link -> LinkScreen(m); else -> {} }
        }
    }
}

@Composable private fun Main(m: AppModel, wide: Boolean, twoPane: Boolean, libs: Map<String, LibState>, search: SearchState) {
    val kinds = m.src.live; val tabs = Tab.entries.filter { (it != Tab.MOVIES || kinds?.movie != false) && (it != Tab.SERIES || kinds?.series != false) }
    val float = !wide; val haze = rememberHaze(); val mini = m.tab != Tab.LIVE && m.pb.play?.mode.let { it == Mode.LIVE }
    Box(Modifier.fillMaxSize()) { Row(Modifier.fillMaxSize().then(if (float) Modifier.behind(haze).then(if (brand.glass) Modifier.page() else Modifier) else Modifier)) {
        if (wide) NavigationRail(containerColor = if (brand.glass) Color.Transparent else color.surface, header = { Spacer(Modifier.height(4.dp)) }) { tabs.forEach { t -> NavigationRailItem(m.tab == t, { m.go(t) }, { Icon(t.icon(), null) }, label = { Text(t.label) }, colors = NavigationRailItemDefaults.colors(selectedIconColor = color.onPrimary, selectedTextColor = color.onSurface, indicatorColor = color.primary, unselectedIconColor = color.onSurfaceVariant, unselectedTextColor = color.onSurfaceVariant)) } }
        Column(Modifier.weight(1f)) {
            Box(Modifier.weight(1f)) {
                val nav = if (wide) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + (if (mini) 156.dp else 84.dp)
                when {
                    m.busy != null -> Loading(Modifier.fillMaxSize(), m.busy, true)
                    m.tab == Tab.SETTINGS -> SettingsScreen(m, nav)
                    m.problem.isNotEmpty() && kinds == null -> Box(Modifier.topPadding()) { Blank("No se pudo abrir la lista", m.problem + ".", action = "Reintentar") { m.start() } }
                    kinds == null -> Loading(Modifier.fillMaxSize(), logo = true)
                    m.tab == Tab.LIVE -> LiveScreen(m, twoPane, nav)
                    m.tab == Tab.MOVIES -> LibraryScreen(m, MOVIE, libs[MOVIE]!!, nav)
                    m.tab == Tab.SERIES -> LibraryScreen(m, SERIES, libs[SERIES]!!, nav)
                    else -> SearchScreen(m, search, nav)
                }
            }
            if (mini && wide) MiniPlayer(m, Modifier.navigationBarsPadding())
        }
    }
        // Sin desenfoque debajo, el contenido se apaga al llegar a la barra para que no compita con ella.
        if (float && !brand.glass) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 108.dp).background(Brush.verticalGradient(listOf(Color.Transparent, color.background.copy(alpha = .94f)))))
        if (float) CompositionLocalProvider(LocalHaze provides haze) { Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 8.dp).widthIn(max = 480.dp)) { if (mini) MiniPlayer(m, Modifier); FloatingBar(m, tabs) } }
    }
}

/** Barra flotante del móvil. En los temas translúcidos desenfoca lo que pasa por debajo; en los lisos es opaca. La marca de la elegida se desliza. */
@Composable private fun FloatingBar(m: AppModel, tabs: List<Tab>) { val glass = brand.glass
    BoxWithConstraints(Modifier.fillMaxWidth().then(if (glass) Modifier else Modifier.shadow(12.dp, CircleShape)).height(68.dp).float(CircleShape, clear = true, rest = color.surfaceContainerHigh).padding(6.dp)) {
        val w = maxWidth / tabs.size; val x by androidx.compose.animation.core.animateDpAsState(w * tabs.indexOf(m.tab).coerceAtLeast(0), motion.defaultSpatialSpec(), label = "barra")
        Box(Modifier.offset(x).size(w, 56.dp).clip(CircleShape).background(if (!glass) color.primary else if (brand.dark) Color.White.copy(alpha = .2f) else Color.White.copy(alpha = .85f)).then(if (glass) Modifier.border(edge(), CircleShape) else Modifier))
        Row { tabs.forEach { t -> val on = t == m.tab; val c by androidx.compose.animation.animateColorAsState(if (on) (if (glass) color.primary else color.onPrimary) else if (glass) color.onSurface.copy(alpha = .82f) else color.onSurfaceVariant, motion.defaultEffectsSpec(), label = "tinta")
            Column(Modifier.width(w).height(56.dp).clip(CircleShape).selectable(on, role = Role.Tab) { m.go(t) }, Arrangement.Center, Alignment.CenterHorizontally) { Icon(t.icon(), null, Modifier.size(23.dp), c); Text(t.label, Modifier.padding(top = 2.dp), c, style = if (on) type.labelSmallEmphasized else type.labelSmall, maxLines = 1, softWrap = false) } } }
    }
}

/** El directo sigue sonando al cambiar de pestaña. */
@Composable private fun MiniPlayer(m: AppModel, modifier: Modifier) {
    val c = m.pb.play?.channel ?: return; val now = rememberNow(); m.epg.version; val p = m.epg.at(c, now)
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).float(MaterialTheme.shapes.large, rest = color.surfaceContainerHigh).clickable(onClickLabel = "Volver al directo") { m.go(Tab.LIVE) }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        LocalVideo.current(m, Modifier.size(92.dp, 52.dp).clip(MaterialTheme.shapes.medium), false)
        Column(Modifier.weight(1f)) { Line(p?.title ?: c.n, type.titleSmallEmphasized); Line(if (p != null) c.n else "En directo", type.bodySmall, color.onSurfaceVariant) }
        val ps = m.pb.state == PState.PAUSED; RoundIcon(if (ps) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (ps) "Reanudar" else "Pausar") { m.pb.toggle() }; RoundIcon(Icons.Rounded.Close, "Cerrar canal") { m.pb.stop() }
    }
}
