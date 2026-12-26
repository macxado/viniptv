package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*

/** Con este ancho, los apartados van a la izquierda y el elegido al lado. Por debajo, cada uno se abre en su página. */
private val SPLIT = 680.dp
/** Apartados que van juntos: lo que se ve, quién lo ve, cómo se ve y lo demás. */
private val BLOCKS = listOf(listOf(Part.LISTS, Part.HOME, Part.LIVE, Part.VOD, Part.FOOTBALL, Part.DOWNLOADS), listOf(Part.PROFILES, Part.PARENTAL, Part.ACCOUNT), listOf(Part.PLAYBACK, Part.LOOK), listOf(Part.ABOUT))
private fun Part.icon(): ImageVector = when (this) { Part.LISTS -> Icons.AutoMirrored.Rounded.PlaylistPlay; Part.HOME -> Icons.Rounded.Home; Part.LIVE -> Icons.Rounded.LiveTv; Part.VOD -> Icons.Rounded.Movie; Part.FOOTBALL -> Icons.Rounded.SportsSoccer; Part.DOWNLOADS -> Icons.Rounded.Download; Part.PROFILES -> Icons.Rounded.People; Part.PARENTAL -> Icons.Rounded.Lock; Part.ACCOUNT -> Icons.Rounded.Sync; Part.PLAYBACK -> Icons.Rounded.PlayCircle; Part.LOOK -> Icons.Rounded.Palette; Part.ABOUT -> Icons.Rounded.Info }
/** Cómo está, sin tener que entrar. */
private fun Part.state(m: AppModel): String { val s = m.store.settings; return when (this) {
    Part.LISTS -> m.store.active?.name.orEmpty(); Part.HOME -> if (s.home) "" else "Desactivado"; Part.FOOTBALL -> if (s.football) "" else "Desactivado"; Part.DOWNLOADS -> if (m.dl.all.isEmpty()) "" else bytes(m.dl.used); Part.PROFILES -> if (s.people) s.profile.n else "Desactivados"
    Part.PARENTAL -> if (m.guard.on) "Con PIN" else ""; Part.ACCOUNT -> if (m.sync.on) "Conectada" else ""; Part.ABOUT -> if (m.update.found != null) "Actualización" else BuildVersion; else -> "" } }

@Composable private fun Title(m: AppModel) = Row(verticalAlignment = Alignment.CenterVertically) { val s = m.store.settings; Head("Ajustes", Modifier.weight(1f))
    if (s.many) Box(Modifier.padding(end = 12.dp).clip(CircleShape).clickable(onClickLabel = "Cambiar de perfil") { m.pb.stop(); m.choosing = true }.padding(6.dp)) { Face(s.profile, 36.dp, m.store.photos[s.pid]) } }

@Composable fun SettingsScreen(m: AppModel, bottom: Dp) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val slim = maxWidth < SPLIT; LaunchedEffect(m.wantPart, slim) { m.wantPart?.let { m.wantPart = null; if (slim) m.pages += Page.Set(it) } }
    if (slim) { val ls = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().topPadding().bar(ls), ls, contentPadding = PaddingValues(bottom = bottom + 24.dp)) { item { Title(m) }
            BLOCKS.forEach { b -> item { Column(Modifier.padding(bottom = 18.dp)) { b.forEach { p -> ItemRow(click = { m.pages += Page.Set(p) }) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(color.onSurface.copy(alpha = .08f)), Alignment.Center) { Icon(p.icon(), null, Modifier.size(22.dp)) }
                Column(Modifier.weight(1f)) { Text(p.label, style = type.titleMedium); Text(p.about, Modifier.padding(top = 1.dp), color.onSurfaceVariant, style = type.bodySmall) }
                val now = p.state(m); if (now.isNotEmpty()) Line(now, type.bodyMedium, color.secondary, Modifier.widthIn(max = 120.dp))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = color.onSurfaceVariant) } } } } } }
    } else Row(Modifier.fillMaxSize().topPadding(), Arrangement.Center) { val st = rememberScrollState()
        Column(Modifier.width(272.dp).fillMaxHeight().padding(top = if (PC) 12.dp else 0.dp).bar(st).verticalScroll(st).padding(bottom = bottom + 24.dp)) { Title(m)
            BLOCKS.forEach { b -> Column(Modifier.padding(start = 12.dp, end = 4.dp, bottom = 14.dp).clip(RoundedCornerShape(24.dp)).background(brand.cell).padding(6.dp)) { b.forEach { p -> val on = p == m.part
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(18.dp)).background(if (on) color.primary else Color.Transparent).selectable(on, role = Role.Tab) { m.part = p }.padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    val c = if (on) color.onPrimary else color.onSurface; Icon(p.icon(), null, Modifier.size(22.dp), tint = c); Line(p.label, if (on) type.titleSmallEmphasized else type.titleSmall, c, Modifier.weight(1f)) } } } } }
        Box(Modifier.weight(1f, false).widthIn(max = 820.dp).fillMaxHeight()) { key(m.part) { SettingsPart(m, m.part, bottom, if (PC) 12.dp else 0.dp) { Head(m.part.label) } } }
    }
}

/** Un apartado a pantalla completa, en el móvil. */
@Composable fun SettingsPage(m: AppModel, p: Part) = Column(Modifier.fillMaxSize().then(if (LocalTv.current) Modifier else Modifier.page()).topPadding()) {
    Row(verticalAlignment = Alignment.CenterVertically) { if (!LocalTv.current) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head(p.label, Modifier.weight(1f)) }
    if (m.settingsShut) ShutPane(m) else Box(Modifier.weight(1f)) { SettingsPart(m, p, WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) }
}

/** En la TV: al recorrer los apartados se ve lo que hay dentro; derecha entra y izquierda, o Atrás, vuelve. */
@Composable fun TvSettings(m: AppModel) { val menu = remember { FocusRequester() }; val body = remember { FocusRequester() }; var inside by remember { mutableStateOf(false) }
    OnBack(inside) { menu.requestFocus() }
    Row(Modifier.fillMaxSize().focusProperties { onEnter = { menu.requestFocus() } }.focusGroup()) {
        // Los doce caben en 540 dp; con la letra del sistema más grande, el menú se desplaza en vez de aplastar el último.
        Column(Modifier.width(258.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = 12.dp, top = 20.dp, bottom = 16.dp)) { Text("Ajustes", Modifier.padding(start = 14.dp, bottom = 8.dp), style = type.headlineMediumEmphasized)
            Part.entries.forEach { p -> val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val on = p == m.part
                Row(Modifier.fillMaxWidth().padding(vertical = .5.dp).heightIn(min = 37.dp).glow(f, RoundedCornerShape(12.dp), if (on) color.onSurface.copy(alpha = .09f) else Color.Transparent).then(if (on) Modifier.focusRequester(menu) else Modifier)
                    .onFocusChanged { if (it.isFocused) m.part = p }.focusProperties { right = body; if (p == Part.entries.first()) up = FocusRequester.Cancel; if (p == Part.entries.last()) down = FocusRequester.Cancel }
                    .semantics { selected = on }.clickable(src, null, role = Role.Tab) { runCatching { body.requestFocus() } }.padding(horizontal = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Icon(p.icon(), null, Modifier.size(20.dp), tint = if (f || on) color.onSurface else color.onSurfaceVariant); Line(p.label, if (f || on) type.titleSmallEmphasized else type.titleSmall, if (f || on) color.onSurface else color.secondary) } } }
        Box(Modifier.padding(start = 20.dp).width(560.dp).fillMaxHeight().focusRequester(body).onFocusChanged { inside = it.hasFocus }.focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Left) menu.requestFocus() } }.focusGroup()) { key(m.part) { SettingsPart(m, m.part, 0.dp, 24.dp) } }
    }
}
