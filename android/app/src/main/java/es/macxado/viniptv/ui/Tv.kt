package es.macxado.viniptv.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---- Teclas del mando ---- */
enum class K { UP, DOWN, LEFT, RIGHT, OK, HOLD, CHUP, CHDN, TOGGLE, PLAY, PAUSE, STOP, RW, FF, NEXT, PREV, INFO, GUIDE, MENU, LAST, DIGIT }
data class Press(val k: K, val rep: Boolean = false, val digit: Int = 0)

private fun K(e: KeyEvent): Press? {
    val c = e.nativeKeyEvent.keyCode; val rep = e.nativeKeyEvent.repeatCount > 0
    if (c in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9) return Press(K.DIGIT, rep, c - android.view.KeyEvent.KEYCODE_0)
    if (c in android.view.KeyEvent.KEYCODE_NUMPAD_0..android.view.KeyEvent.KEYCODE_NUMPAD_9) return Press(K.DIGIT, rep, c - android.view.KeyEvent.KEYCODE_NUMPAD_0)
    return when (e.key) {
        Key.DirectionUp -> K.UP; Key.DirectionDown -> K.DOWN; Key.DirectionLeft -> K.LEFT; Key.DirectionRight -> K.RIGHT
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA, Key.Spacebar -> K.OK
        Key.ChannelUp, Key.PageUp -> K.CHUP; Key.ChannelDown, Key.PageDown -> K.CHDN
        Key.MediaPlayPause, Key.HeadsetHook -> K.TOGGLE; Key.MediaPlay -> K.PLAY; Key.MediaPause -> K.PAUSE; Key.MediaStop -> K.STOP
        Key.MediaRewind -> K.RW; Key.MediaFastForward -> K.FF; Key.MediaNext -> K.NEXT; Key.MediaPrevious -> K.PREV
        Key.Info -> K.INFO; Key.Guide -> K.GUIDE; Key.Menu -> K.MENU; Key.LastChannel -> K.LAST
        else -> null
    }?.let { Press(it, rep) }
}
/**
 * Lee el mando en un solo punto. OK actúa al soltar; si se mantiene, llega HOLD. Devolver false deja pasar la tecla.
 * Pásale siempre un bloque con @DontMemoize: una referencia ::funcion local se considera igual a la anterior y se quedaría con datos viejos.
 */
@Composable fun Modifier.remote(on: (Press) -> Boolean): Modifier {
    val last = remember { arrayOf(on) }; SideEffect { last[0] = on }; val f = { p: Press -> last[0](p) }; val st = remember { IntArray(1) }       // 0 suelto, 1 pulsado, 2 ya atendido
    return onKeyEvent { e ->
        val p = K(e) ?: return@onKeyEvent false; val down = e.type == KeyEventType.KeyDown
        if (p.k == K.OK) {
            if (down) { if (!p.rep) st[0] = 1 else if (st[0] == 1) { st[0] = 2; f(Press(K.HOLD)) } }
            else { if (st[0] == 1) f(p); st[0] = 0 }
            true
        } else if (down) f(p) else false
    }
}

/** Número de canal tecleado: espera un instante por si llegan más cifras. */
class Dial(private val m: AppModel) {
    var text by mutableStateOf(""); private set
    private var done: (Channel) -> Unit = {}
    val hit get() = text.toIntOrNull()?.let { n -> m.src.channels(Source.ALL).firstOrNull { it.num == n } }
    fun press(d: Int, then: (Channel) -> Unit) { text = (text + d).takeLast(5); done = then }
    fun commit() { val c = hit; text = ""; if (c != null) done(c) }
}
@Composable private fun DialView(d: Dial, modifier: Modifier) {
    LaunchedEffect(d.text) { if (d.text.isNotEmpty()) { delay(1600); d.commit() } }
    if (d.text.isEmpty()) return
    Column(modifier.padding(40.dp).float(RoundedCornerShape(20.dp), null, dense = true).padding(horizontal = 26.dp, vertical = 14.dp), horizontalAlignment = Alignment.End) {
        Text(d.text, style = type.displaySmallEmphasized.copy(fontFeatureSettings = TNUM)); Line(d.hit?.n ?: "Sin canal", type.bodyMedium, color.onSurfaceVariant, Modifier.widthIn(max = 260.dp))
    }
}

/* ---- Marco ---- */
/** Lienzo de 960 dp de ancho en cualquier tele: muchas cajas declaran densidades disparatadas. */
@Composable fun TvScale(content: @Composable () -> Unit) {
    val px = LocalContext.current.resources.displayMetrics.widthPixels; LocalConfiguration.current
    CompositionLocalProvider(LocalDensity provides Density(px / 960f, 1f), content = content)
}
val RAIL = 64.dp
private val PV_X = 80.dp; private val PV_Y = 27.dp; private val PV_W = 320.dp; private val PV_H = 180.dp

/** Todo lo que hay que recordar al ir y volver del reproductor o de una ficha. */
class TvState(m: AppModel) { val libs = mapOf(MOVIE to LibState(), SERIES to LibState()); val search = SearchState(); val guide = GuideState(); val dial = Dial(m) }

@Composable fun TvRoot(m: AppModel) = TvScale {
    // En modo táctil Android no deja enfocar botones: se pide el de teclas al abrir, también en cajas con puntero.
    val input = LocalInputModeManager.current; LaunchedEffect(Unit) { input.requestInputMode(InputMode.Keyboard) }
    val s = remember(m) { TvState(m) }; val act = LocalActivity.current; val full = m.full && m.pb.play != null; val preview = !full && !m.choosing && m.tab == Tab.LIVE && m.pages.isEmpty() && m.busy == null && m.src.live != null && m.store.settings.playlists.isNotEmpty()
    Box(Modifier.fillMaxSize().softened(m.sheet != null && !full).page()) {
        // Una sola superficie de vídeo debajo de todo: pasar de la guía a pantalla completa no la recrea.
        if (preview) Box(Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H).background(Color.Black))
        if (m.pb.play != null && (full || preview)) LocalVideo.current(m, if (full) Modifier.fillMaxSize() else Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H), full)
        when {
            full -> OnVideo { TvPlayer(m, s) }
            m.choosing -> { BackHandler { if (!m.back()) askExit(m) { act?.finishAndRemoveTask() } }; TvPane { WhoScreen(m) } }
            m.store.settings.playlists.isEmpty() && m.pages.isEmpty() -> { TvPane { Welcome(m, true) } }
            m.pages.isNotEmpty() -> key(m.pages.last()) { TvPane { when (val p = m.pages.last()) { is Page.Info -> InfoScreen(m, p, true); is Page.Groups -> GroupsScreen(m, p); is Page.Form -> FormScreen(m, p); is Page.Pair -> TvPair(m, p); Page.Link -> LinkScreen(m) } } }
            else -> TvMain(m, s, preview)
        }
        DialView(s.dial, Modifier.align(Alignment.TopEnd))
        if (m.choosing) Unit else if (m.pages.isNotEmpty() || full) BackHandler(!full) { m.back() } else if (m.store.settings.playlists.isEmpty()) BackHandler { askExit(m) { act?.finishAndRemoveTask() } }
    }
    TvSheet(m.sheet) { m.sheet = null }
}
/** «¿Salir?» Al aceptar se corta el vídeo y la app se cierra del todo: no queda en segundo plano. */
fun askExit(m: AppModel, exit: () -> Unit) { m.sheet = Sheet("¿Salir de VINIPTV?", listOf(Option("Salir", main = true) { m.full = false; m.pb.release(); exit() }, Option("Cancelar"))) }

/** Contenedor que recoge el foco al aparecer, aunque su contenido tarde en llegar. */
@Composable private fun TvPane(content: @Composable () -> Unit) {
    val fr = remember { FocusRequester() }; var has by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repeat(40) { withFrameNanos {}; if (has || runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(120) } }
    Box(Modifier.fillMaxSize().focusRequester(fr).onFocusChanged { has = it.hasFocus }.focusGroup()) { content() }
}

@Composable private fun TvMain(m: AppModel, s: TvState, preview: Boolean) {
    val act = LocalActivity.current; val rail = remember { FocusRequester() }; val body = remember { FocusRequester() }; var onRail by remember { mutableStateOf(false) }; var onBody by remember { mutableStateOf(false) }; val haze = rememberHaze()
    val kinds = m.src.live; val tabs = Tab.entries.filter { (it != Tab.MOVIES || kinds?.movie != false) && (it != Tab.SERIES || kinds?.series != false) }; val ready = kinds != null && m.busy == null
    // Al cambiar de sección el foco pasa a ella en cuanto tenga algo que enfocar.
    LaunchedEffect(m.tab, ready, m.problem) { repeat(40) { withFrameNanos {}; if (onBody || runCatching { body.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(120) } }
    BackHandler { if (onRail) askExit(m) { act?.finishAndRemoveTask() } else rail.requestFocus() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behind(haze).padding(start = if (m.tab == Tab.LIVE && ready) 0.dp else RAIL).focusRequester(body).onFocusChanged { onBody = it.hasFocus }.focusProperties { onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Left) rail.requestFocus() } }.focusGroup()) {
            when {
                m.busy != null -> Loading(Modifier.fillMaxSize(), m.busy, true)
                m.tab == Tab.SETTINGS -> TvSettings(m)
                m.problem.isNotEmpty() && kinds == null -> Blank("No se pudo abrir la lista", m.problem + ".", action = "Reintentar") { m.start() }
                kinds == null -> Loading(Modifier.fillMaxSize(), logo = true)
                m.tab == Tab.LIVE -> TvGuide(m, s, preview) { rail.requestFocus() }
                m.tab == Tab.MOVIES -> LibraryScreen(m, MOVIE, s.libs[MOVIE]!!, 0.dp)
                m.tab == Tab.SERIES -> LibraryScreen(m, SERIES, s.libs[SERIES]!!, 0.dp)
                else -> SearchScreen(m, s.search, 0.dp)
            }
        }
        CompositionLocalProvider(LocalHaze provides haze) { Rail(m, tabs, rail, body, onRail) { onRail = it } }
    }
}

/** Menú lateral: iconos en reposo; al entrar con el mando se abre con los nombres. */
@Composable private fun Rail(m: AppModel, tabs: List<Tab>, fr: FocusRequester, body: FocusRequester, open: Boolean, on: (Boolean) -> Unit) {
    val w by animateDpAsState(if (open) 224.dp else RAIL, motion.defaultSpatialSpec(), label = "menu"); val cur = remember { FocusRequester() }
    Column(Modifier.fillMaxHeight().width(w.coerceAtLeast(RAIL)).then(if (!open) Modifier else Modifier.padding(8.dp).float(RoundedCornerShape(26.dp), dense = m.tab == Tab.LIVE)).focusRequester(fr).onFocusChanged { on(it.hasFocus) }
        .focusProperties { onEnter = { cur.requestFocus() } }.focusGroup().padding(vertical = if (open) 19.dp else 27.dp, horizontal = if (open) 6.dp else 10.dp)) {
        Box(Modifier.height(44.dp).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) { if (open) ViniPtvLogo(LogoVariant.Full, height = 26.dp) else ViniPtvLogo(LogoVariant.Icon, height = 26.dp) }
        Spacer(Modifier.weight(1f))
        tabs.forEach { t ->
            val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val sel = t == m.tab
            Row(Modifier.padding(vertical = 3.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(if (open) 12.dp else 22.dp)).background(focusFill(f, if (sel) color.surfaceContainerHighest else Color.Transparent)).then(if (sel) Modifier.focusRequester(cur) else Modifier)
                .focusProperties { right = body; up = if (t == tabs.first()) FocusRequester.Cancel else FocusRequester.Default; down = if (t == tabs.last() && m.store.settings.profs.size < 2) FocusRequester.Cancel else FocusRequester.Default }
                .semantics { selected = sel }.clickable(src, null, role = Role.Tab) { m.go(t); runCatching { body.requestFocus() } }.padding(horizontal = 11.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Icon(t.icon(), t.label, Modifier.size(22.dp), tint = if (f) color.onPrimary else if (sel) color.onSurface else color.onSurfaceVariant)
                if (open && w > 150.dp) Text(t.label, color = if (f) color.onPrimary else if (sel) color.onSurface else color.secondary, style = if (sel || f) type.titleMediumEmphasized else type.titleMedium, maxLines = 1)
            }
        }
        val who = m.store.settings.profile
        if (m.store.settings.profs.size > 1) { val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState()
            Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(44.dp).clip(RoundedCornerShape(if (open) 12.dp else 22.dp)).background(focusFill(f)).focusProperties { right = body; down = FocusRequester.Cancel }.clickable(src, null, onClickLabel = "Cambiar de perfil") { m.pb.stop(); m.choosing = true }.padding(horizontal = 8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                Face(who, 28.dp); if (open && w > 150.dp) Line(who.n, if (f) type.titleMediumEmphasized else type.titleMedium, if (f) color.onPrimary else color.secondary)
            }
        }
        Spacer(Modifier.weight(1.4f))
    }
}

@Composable private fun TvSettings(m: AppModel) = Row(Modifier.fillMaxSize()) {
    Column(Modifier.width(230.dp).padding(start = 20.dp, top = 32.dp)) { Text("Ajustes", style = type.headlineMediumEmphasized); ViniPtvLogo(LogoVariant.Wordmark, Modifier.padding(top = 14.dp), 11.dp); Text("Versión $BuildVersion", Modifier.padding(top = 8.dp), color.onSurfaceVariant, style = type.bodyMedium) }
    Box(Modifier.width(560.dp)) { SettingsScreen(m, 0.dp) }
}

/* ---- Panel de opciones ---- */
/** Equivale a la hoja inferior del móvil: un panel a la derecha que atrapa el foco hasta que se elige o se pulsa Atrás. */
@Composable fun TvSheet(s: Sheet?, close: () -> Unit) {
    if (s == null) return
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { TvScale {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f))) {
            Surface(Modifier.align(Alignment.CenterEnd).padding(16.dp).width(400.dp).fillMaxHeight().float(RoundedCornerShape(24.dp), null, dense = true), color = Color.Transparent, contentColor = color.onSurface) { key(s) { TvSheetBody(s, close) } }
        }
    } }
}
@Composable private fun TvSheetBody(s: Sheet, close: () -> Unit) {
    val at = s.options.indexOfFirst { it.on }.coerceAtLeast(0); val fr = remember { FocusRequester() }; val st = rememberLazyListState((if (at > 3) at + s.facts.size - 1 else 0).coerceAtLeast(0)); val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { repeat(10) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } }
    // Sin opciones no hay nada que enfocar: las flechas desplazan el texto y OK cierra.
    val read = if (s.options.isEmpty()) Modifier.focusRequester(fr).remote @DontMemoize { p -> when (p.k) { K.UP -> { scope.launch { st.animateScrollBy(-260f) }; true }; K.DOWN -> { scope.launch { st.animateScrollBy(260f) }; true }; K.OK -> { close(); true }; else -> false } }.focusable() else Modifier
    LazyColumn(Modifier.fillMaxSize().then(read), st, contentPadding = PaddingValues(12.dp, 24.dp)) {
        item { Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 14.dp)) {
            Text(s.title, style = type.headlineSmallEmphasized, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (s.sub.isNotEmpty()) Text(s.sub, Modifier.padding(top = 6.dp), color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
            if (s.body.isNotEmpty()) Text(s.body, Modifier.padding(top = 12.dp), color.secondary, style = type.bodyMedium)
        } }
        items(s.facts) { (k, v) -> Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.spacedBy(16.dp)) { Text(k, Modifier.width(124.dp), color.onSurfaceVariant, style = type.bodyMedium); Text(v, Modifier.weight(1f), style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) } }
        itemsIndexed(s.options) { i, o ->
            ItemRow(if (i == at) Modifier.focusRequester(fr) else Modifier, click = { close(); o.act() }) {
                Text(o.label, Modifier.weight(1f), if (o.danger) color.error else color.onSurface, style = if (o.on || o.main) type.titleMediumEmphasized else type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (o.value.isNotEmpty()) Line(o.value, type.bodyMedium.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.widthIn(max = 150.dp)); if (o.on) Icon(Icons.Rounded.Check, "Elegido", Modifier.size(20.dp))
            }
        }
    }
}

/* ---- Listas llevadas por índice ---- */
/** El foco lo lleva quien la usa. El elegido se queda en la cuarta posición mientras haya lista por encima y por debajo. */
@Composable fun <T> TvList(items: List<T>, at: Int, modifier: Modifier, keyOf: (T) -> Any, click: (Int) -> Unit, row: @Composable RowScope.(T) -> Unit) {
    val st = rememberLazyListState((at - 3).coerceAtLeast(0)); LaunchedEffect(at, items) { st.scrollToItem((at - 3).coerceAtLeast(0)) }
    LazyColumn(modifier.focusProperties { canFocus = false }, st) { itemsIndexed(items, { _, x -> keyOf(x) }) { i, x -> PickRow(i == at, Modifier.fillMaxWidth(), { click(i) }) { row(x) } } }
}
@Composable fun PickRow(on: Boolean, modifier: Modifier, click: () -> Unit, content: @Composable RowScope.() -> Unit) = Lit(on) {
    Row(modifier.heightIn(min = 52.dp).padding(vertical = 1.dp).clip(RoundedCornerShape(12.dp)).background(focusFill(on)).focusProperties { canFocus = false }.clickable(remember { MutableInteractionSource() }, null, onClick = click).semantics { selected = on }.padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content)
}
data class GroupRow(val id: String, val n: String, val c: Int?)
fun groupRows(m: AppModel): List<GroupRow> = listOf(GroupRow(Source.ALL, "Todos los canales", m.src.live?.chans?.size), GroupRow(Source.FAV, "Favoritos", m.store.user.fav.size), GroupRow(Source.RECENT, "Recientes", null)) + m.src.groups.filter { it.id !in m.store.user.hidden }.map { GroupRow(it.id, it.n, it.c) }
fun groupName(m: AppModel) = when (m.gid) { Source.ALL -> "Todos los canales"; Source.FAV -> "Favoritos"; Source.RECENT -> "Recientes"; else -> m.src.groups.firstOrNull { it.id == m.gid }?.n.orEmpty() }
@Composable fun RowScope.GroupLine(m: AppModel, g: GroupRow) { Line(g.n, if (g.id == m.gid) type.titleMediumEmphasized else type.titleMedium, modifier = Modifier.weight(1f)); if (g.c != null) Text("${g.c}", color = color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) }

/** Redondea las esquinas del hueco del vídeo pintando el fondo por encima, porque el vídeo va en otro plano. */
@Composable internal fun PreviewFrame(content: @Composable BoxScope.() -> Unit) {
    val bg = color.background; val glows = brand.glows
    Box(Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H)) {
        Canvas(Modifier.fillMaxSize()) { val r = Rect(0f, 0f, size.width, size.height); clipPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(r); addRoundRect(RoundRect(r, CornerRadius(14.dp.toPx()))) }) { backdropAt(PV_X.toPx(), PV_Y.toPx(), 960.dp.toPx(), 540.dp.toPx(), bg, glows) } }
        content()
    }
}
internal val INFO_X = PV_X + PV_W + 28.dp; internal val INFO_Y = PV_Y; internal val GRID_Y = PV_Y + PV_H + 14.dp
