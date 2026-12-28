package es.macxado.viniptv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import es.macxado.viniptv.sys.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntSizeAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---- Teclas del mando ---- */
enum class K { UP, DOWN, LEFT, RIGHT, OK, HOLD, CHUP, CHDN, TOGGLE, PLAY, PAUSE, STOP, RW, FF, NEXT, PREV, INFO, GUIDE, MENU, LAST, DIGIT }
data class Press(val k: K, val rep: Boolean = false, val digit: Int = 0)

internal val OKS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA, Key.Spacebar)
private fun K(e: KeyEvent): Press? {
    val rep = e.repeats; e.digit?.let { return Press(K.DIGIT, rep, it) }
    return when (e.key) {
        Key.DirectionUp -> K.UP; Key.DirectionDown -> K.DOWN; Key.DirectionLeft -> K.LEFT; Key.DirectionRight -> K.RIGHT
        in OKS -> K.OK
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
    val px = screenWidth()
    CompositionLocalProvider(LocalDensity provides Density(px / 960f, 1f), content = content)
}
val RAIL = 64.dp
private val PV_X = 80.dp; private val PV_Y = 27.dp; private val PV_W = 320.dp; private val PV_H = 180.dp

/** Todo lo que hay que recordar al ir y volver del reproductor o de una ficha. */
class TvState(m: AppModel) { val libs = mapOf(MOVIE to LibState(), SERIES to LibState()); val search = SearchState(); val home = HomeState(); val guide = GuideState(); val dial = Dial(m) }

@Composable fun TvRoot(m: AppModel) = TvScale {
    // En modo táctil Android no deja enfocar botones: se pide el de teclas al abrir, también en cajas con puntero.
    val input = LocalInputModeManager.current; LaunchedEffect(Unit) { input.requestInputMode(InputMode.Keyboard) }
    val s = remember(m) { TvState(m) }; val quit = rememberQuit(); val full = m.full && m.pb.play != null; val preview = !full && !m.choosing && m.tab == Tab.LIVE && m.pages.isEmpty() && m.busy == null && m.src.live != null && m.store.settings.playlists.isNotEmpty()
    val veil = m.sheet != null && !full; val frost = rememberFrost(veil)
    Box(Modifier.fillMaxSize().page()) {
        // Una sola superficie de vídeo debajo de todo: pasar de la guía a pantalla completa no la recrea.
        if (preview) Box(Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H).background(Color.Black))
        if (m.pb.play != null && (full || preview)) LocalVideo.current(m, if (full) Modifier.fillMaxSize() else Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H), full)
        when {
            full -> OnVideo { TvPlayer(m, s) }
            m.choosing -> { OnBack { if (!m.back()) askExit(m) { quit() } }; TvPane { WhoScreen(m) } }
            m.store.settings.playlists.isEmpty() && m.pages.isEmpty() -> { TvPane { Welcome(m, true) } }
            m.pages.isNotEmpty() -> key(m.pages.last()) { TvPane { when (val p = m.pages.last()) { is Page.Info -> InfoScreen(m, p, true); is Page.Groups -> GroupsScreen(m, p); Page.Keys -> KeysScreen(m); is Page.Set -> SettingsPage(m, p.part); is Page.Cast -> CastScreen(m, p); is Page.Carta -> CartaScreen(m, p, true); is Page.Past -> PastScreen(m, p, true); Page.Downloads -> DownloadsScreen(m); is Page.Table -> TableScreen(m, p); is Page.Club -> ClubScreen(m, p); is Page.Star -> StarScreen(m, p); is Page.Find -> FindScreen(m, p); Page.Teams -> TeamsScreen(m); Page.Comps -> CompsScreen(m); Page.Favs -> FavsScreen(m); is Page.Chans -> FavsScreen(m, p.gid); Page.Search -> SearchScreen(m, s.search, 0.dp); is Page.Form -> FormScreen(m, p); is Page.Tunnel -> WireScreen(m, p); is Page.Pair -> TvPair(m, p); Page.Link -> LinkScreen(m) } } }
            else -> TvMain(m, s, preview)
        }
        DialView(s.dial, Modifier.align(Alignment.TopEnd)); NapNote(m, Modifier.align(Alignment.TopCenter))
        if (m.choosing) Unit else if (m.pages.isNotEmpty() || full) OnBack(!full) { m.back() } else if (m.store.settings.playlists.isEmpty()) OnBack { askExit(m) { quit() } }
        FrostLayer(frost)
    }
    TvSheet(m.sheet, veil, paneOver(frost)) { m.sheet = null }; PinHost(m)
}
/** «¿Salir?» Al aceptar se corta el vídeo y la app se cierra del todo: no queda en segundo plano. */
fun askExit(m: AppModel, exit: () -> Unit) { m.sheet = Sheet("¿Salir de VINIPTV?", listOf(Option("Salir", main = true) { m.full = false; m.pb.release(); exit() }, Option("Cancelar"))) }

/**
 * Cómo se desplaza una lista en la tele para enseñar lo enfocado. Android TV lo lleva siempre a un tercio de la pantalla y así corta cabeceras que cabían enteras.
 * Aquí solo se mueve si lo enfocado se sale de su zona: [a] es lo que se deja libre antes y [b], después, en partes de la lista. Con [up], lo que se sale va a un sitio fijo: a [a] al bajar y a [up] al subir.
 */
@OptIn(ExperimentalFoundationApi::class) class TvScroll(private val a: Float = .25f, private val b: Float = .2f, private val up: Float = 0f) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float { val lo = containerSize * a; val hi = containerSize * (1 - b)
        fun put(at: Float) = offset - minOf(at, hi - size).coerceAtLeast(0f)
        return when { size > hi - lo -> put(lo); offset < lo - 1 -> put(maxOf(lo, containerSize * up)); offset + size > hi + 1 -> if (up > 0) put(lo) else offset + size - hi; else -> 0f }
    }
}
val TV_ALL = TvScroll()
/** Rejillas y filas de carátulas: al bajar se ve lo que viene y al subir, lo de antes. */
val TV_ROWS = TvScroll(.28f, .03f, .54f)
/** Ficha: con los botones enfocados se ve desde arriba. */
val TV_INFO = TvScroll(.62f, .06f)
@OptIn(ExperimentalFoundationApi::class) @Composable fun TvScrolls(s: TvScroll, on: Boolean = true, content: @Composable () -> Unit) = if (on) CompositionLocalProvider(LocalBringIntoViewSpec provides s, content) else content()

/** Contenedor que recoge el foco al aparecer, aunque su contenido tarde en llegar. */
@Composable private fun TvPane(content: @Composable () -> Unit) {
    val fr = remember { FocusRequester() }; var has by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { repeat(40) { withFrameNanos {}; if (has || runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(120) } }
    Box(Modifier.fillMaxSize().focusRequester(fr).onFocusChanged { has = it.hasFocus }.focusGroup()) { content() }
}

@Composable private fun TvMain(m: AppModel, s: TvState, preview: Boolean) {
    val quit = rememberQuit(); val rail = remember { FocusRequester() }; val body = remember { FocusRequester() }; var onRail by remember { mutableStateOf(false) }; var onBody by remember { mutableStateOf(false) }
    val kinds = m.src.live; val tabs = m.tabs; val ready = kinds != null && m.busy == null
    val kind = when (m.tab) { Tab.MOVIES -> MOVIE; Tab.SERIES -> SERIES; else -> "" }; val lib = s.libs[kind]?.takeIf { ready }; val nest = remember { FocusRequester() }
    // Al cambiar de sección el foco pasa a ella en cuanto tenga algo que enfocar. Una videoteca que aún carga lo guarda en «nest» y lo suelta en el primer título.
    LaunchedEffect(m.tab) { s.libs.values.forEach { it.back = false; it.menu = false } }
    LaunchedEffect(m.tab, ready, m.problem) { repeat(40) { i -> withFrameNanos {}; if (onBody || runCatching { body.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; if (lib != null && i > 1) { lib.jump = true; lib.hold(nest); return@LaunchedEffect }; delay(120) } }
    fun openCats() { val l = lib ?: return; l.mi = libRows(m, kind, l).indexOfFirst { it.id == l.cat }.coerceAtLeast(0); l.menu = true; l.hold(nest) }
    fun toRail() { if (lib?.menu == true) { lib.back = true; lib.menu = false }; rail.requestFocus() }
    OnBack { if (onRail) askExit(m) { quit() } else toRail() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(start = if (m.tab == Tab.LIVE && ready) 0.dp else RAIL).focusRequester(body).onFocusChanged { onBody = it.hasFocus }.focusProperties { onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Left) { if (lib != null) openCats() else rail.requestFocus() } } }.focusGroup()) {
            when {
                m.busy != null -> Loading(Modifier.fillMaxSize(), m.busy, true)
                m.tab == Tab.SETTINGS -> if (m.settingsShut) ShutPane(m) else TvSettings(m)
                m.problem.isNotEmpty() && kinds == null -> Blank("No se pudo abrir la lista", m.problem + ".", action = "Reintentar", other = m.offline()) { m.start() }
                kinds == null -> Loading(Modifier.fillMaxSize(), logo = true)
                m.tab == Tab.HOME -> HomeScreen(m, s.home, 0.dp)
                m.tab == Tab.LIVE -> TvGuide(m, s, preview) { rail.requestFocus() }
                m.tab == Tab.MOVIES -> LibraryScreen(m, MOVIE, s.libs[MOVIE]!!, 0.dp)
                m.tab == Tab.SERIES -> LibraryScreen(m, SERIES, s.libs[SERIES]!!, 0.dp)
                m.tab == Tab.FOOTBALL -> FootballScreen(m, 0.dp)
                else -> SearchScreen(m, s.search, 0.dp)
            }
        }
        if (lib != null) LibKeys(m, kind, lib, nest, ::openCats, ::toRail) { runCatching { body.requestFocus() } }
        // Menú principal y grupos comparten fondo y panel: al pasar de uno a otro el panel cambia de tamaño y lo de detrás no se mueve.
        val list = (s.guide.groups && m.tab == Tab.LIVE || lib?.menu == true) && ready; val open = onRail || list; val frost = rememberFrost(open); val side = remember { SideSize() }
        val show by animateFloatAsState(if (open) 1f else 0f, motion.fastEffectsSpec(), label = "panel"); val go by animateFloatAsState(if (open) 1f else 0f, motion.fastSpatialSpec(), label = "entrada")
        val inRail by animateFloatAsState(if (onRail) 1f else 0f, motion.fastEffectsSpec(), label = "menu"); val inList by animateFloatAsState(if (list) 1f else 0f, motion.fastEffectsSpec(), label = "grupos")
        if (onRail) side.now = side.rail else if (list) side.now = side.list
        val box by animateIntSizeAsState(side.now, if (show < .2f) snap() else spring(1f, 1400f), label = "tamaño")
        fun place(alpha: () -> Float) = Modifier.align(Alignment.CenterStart).padding(start = 28.dp).graphicsLayer { this.alpha = alpha(); val z = .95f + .05f * go; scaleX = z; scaleY = z; translationX = (go - 1f) * 28.dp.toPx(); transformOrigin = TransformOrigin(0f, .5f) }
        FrostLayer(frost)
        if (open || show > .01f) with(LocalDensity.current) { Box(place { show }.size(box.width.toDp(), box.height.toDp()).pane(RoundedCornerShape(26.dp), paneOver(frost))) }
        if (list || inList > .02f) InPane { val at = place { late(inList) }.onSizeChanged { side.list = it }; if (lib == null) GroupsMenu(m, s.guide, at) else { val rows = libRows(m, kind, lib); GroupsMenu(if (kind == MOVIE) "Películas" else "Series", rows, lib.mi, lib.cat, at) { lib.pick(m, kind, rows[it]) } } }
        val wide = onRail || inRail > .02f
        Rail(m, tabs, rail, { if (lib?.back == true) nest else body }, body, wide, list, if (wide) place { late(inRail) }.width(232.dp).onSizeChanged { if (it.height > 0) side.rail = it } else Modifier) { onRail = it }
    }
}

/** Foco de las categorías de una videoteca. Con el panel cerrado también lo recoge mientras no hay ningún título que enfocar. */
@Composable private fun LibKeys(m: AppModel, kind: String, l: LibState, fr: FocusRequester, open: () -> Unit, rail: () -> Unit, body: () -> Unit) {
    fun key(e: Press): Boolean {
        val rows = libRows(m, kind, l); val r = rows.getOrNull(l.mi)
        if (!l.menu) { when (e.k) { K.LEFT -> open(); K.RIGHT, K.UP, K.DOWN, K.OK -> body(); else -> return false }; return true }
        when (e.k) {
            K.UP -> l.mi = (l.mi - 1).coerceAtLeast(0); K.DOWN -> l.mi = (l.mi + 1).coerceAtMost(rows.size - 1); K.CHUP -> l.mi = (l.mi - 7).coerceAtLeast(0); K.CHDN -> l.mi = (l.mi + 7).coerceAtMost(rows.size - 1)
            K.OK, K.RIGHT -> if (r != null) l.pick(m, kind, r); K.LEFT -> rail()
            K.HOLD -> l.cats?.firstOrNull { it.id == r?.id && !m.kid }?.let { g -> m.sheet = Sheet(r!!.n, listOf(Option("Gestionar grupos", icon = Icons.Rounded.Tune) { l.menu = false; l.jump = true; m.pages += Page.Groups(kind) }, lockOption(m, m.src.gkey(kind, g)), Option("Ocultar este grupo", icon = Icons.Rounded.VisibilityOff) { m.store.updateUser { it.copy(hidden = it.hidden + m.src.gkey(kind, g)) }; l.mi = 0; m.say("Grupo oculto. Puedes mostrarlo en Ajustes") }, Option("Cancelar", wide = true))) }
            else -> return false
        }
        return true
    }
    Box(Modifier.size(1.dp).focusProperties { canFocus = l.ask || l.back }.focusRequester(fr).onFocusChanged { if (it.isFocused) { if (l.back) { l.back = false; l.menu = true }; l.ask = true } else if (l.ask) { l.ask = false; l.menu = false } }.remote @DontMemoize { key(it) }.focusable())
}

/** Tamaño de los dos menús de la izquierda y del panel que los contiene. */
private class SideSize { var rail by mutableStateOf(IntSize.Zero); var list by mutableStateOf(IntSize.Zero); var now by mutableStateOf(IntSize.Zero) }
/** El que entra espera a que el otro casi haya salido: nunca se leen los dos a la vez. */
private fun late(k: Float) = ((k - .35f) / .65f).coerceIn(0f, 1f)

/** Menú: iconos en reposo; al entrar con el mando se abre un panel centrado en vertical, con la pantalla desenfocada (temas translúcidos) u oscurecida. */
@Composable private fun BoxScope.Rail(m: AppModel, tabs: List<Tab>, fr: FocusRequester, right: () -> FocusRequester, body: FocusRequester, open: Boolean, covered: Boolean, place: Modifier, on: (Boolean) -> Unit) {
    // Al salir sigue abierto hasta que se desvanece; entonces vuelven los iconos, también con un fundido. Los grupos ocupan su sitio.
    val back by animateFloatAsState(if (open || covered) 0f else 1f, motion.fastEffectsSpec(), label = "iconos"); val cur = remember { FocusRequester() }; val who = m.store.settings.profile; val many = m.store.settings.many
    val item = RoundedCornerShape(if (open) 16.dp else 22.dp); val high = if (open) 46.dp else 44.dp
    CompositionLocalProvider(LocalPane provides (open && brand.glass)) { Column((if (open) place else Modifier.fillMaxHeight().width(RAIL).graphicsLayer { alpha = back }).focusRequester(fr).onFocusChanged { on(it.hasFocus) }
        .focusProperties { onEnter = { cur.requestFocus() } }.focusGroup().padding(vertical = if (open) 12.dp else 27.dp, horizontal = if (open) 12.dp else 10.dp)) {
        val pick = open && m.lists; val ls = remember { MutableInteractionSource() }; val lf by ls.collectIsFocusedAsState()
        // Con varias listas, el logo también se elige: abre el panel para cambiar de lista.
        if (pick) Row(Modifier.padding(top = 2.dp, bottom = 10.dp).fillMaxWidth().height(58.dp).glow(lf, RoundedCornerShape(18.dp)).focusProperties { this.right = right(); up = FocusRequester.Cancel }.clickable(ls, null, onClickLabel = "Cambiar de lista", role = Role.Button) { m.pickList() }.padding(start = 13.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) { if (m.store.settings.listName) NameLogo(m, 34.dp, lf) else ViniPtvLogo(LogoVariant.Full, height = 28.dp) }
        else Box(if (open) Modifier.padding(start = 13.dp, top = 16.dp, bottom = 24.dp) else Modifier.height(44.dp).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) { if (open) ViniPtvLogo(LogoVariant.Full, height = 28.dp) else ViniPtvLogo(LogoVariant.Icon, height = 26.dp) }
        if (!open) Spacer(Modifier.weight(1f))
        tabs.forEach { t ->
            val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val sel = t == m.tab
            Row(Modifier.padding(vertical = if (open) 2.dp else 3.dp).fillMaxWidth().height(high).glow(f, item, if (sel) color.onSurface.copy(alpha = .09f) else Color.Transparent).then(if (sel) Modifier.focusRequester(cur) else Modifier)
                .focusProperties { this.right = right(); up = if (t == tabs.first() && !pick) FocusRequester.Cancel else FocusRequester.Default; down = if (t == tabs.last() && !many) FocusRequester.Cancel else FocusRequester.Default }
                .semantics { selected = sel }.clickable(src, null, role = Role.Tab) { m.go(t); runCatching { body.requestFocus() } }.padding(horizontal = if (open) 14.dp else 11.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                Icon(t.icon(), t.label, Modifier.size(22.dp), tint = if (f || sel) color.onSurface else if (open) color.secondary else color.onSurfaceVariant)
                if (open) Text(t.label, color = if (f || sel) color.onSurface else color.secondary, style = if (sel || f) type.titleMediumEmphasized else type.titleMedium, maxLines = 1)
            }
        }
        if (many) { val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState()
            if (open) HorizontalDivider(Modifier.padding(horizontal = 14.dp).padding(top = 9.dp), color = color.onSurface.copy(alpha = .18f))
            Row(Modifier.padding(top = if (open) 9.dp else 14.dp).fillMaxWidth().height(high).glow(f, item).focusProperties { this.right = right(); down = FocusRequester.Cancel }.clickable(src, null, onClickLabel = "Cambiar de perfil") { m.pb.stop(); m.choosing = true }.padding(horizontal = if (open) 11.dp else 8.dp), Arrangement.spacedBy(15.dp), Alignment.CenterVertically) {
                Face(who, 28.dp, m.store.photos[who.id]); if (open) Line(who.n, if (f) type.titleMediumEmphasized else type.titleMedium, if (f) color.onSurface else color.secondary)
            }
        }
        if (!open) Spacer(Modifier.weight(1.4f))
    } }
}

/* ---- Panel de opciones ---- */
/** Equivale a la hoja inferior del móvil: un panel centrado que atrapa el foco hasta que se elige o se pulsa Atrás. [veil]: el fondo ya lo oscurece [FrostLayer]; sobre el reproductor, no. */
@Composable fun TvSheet(s: Sheet?, veil: Boolean, a: () -> Float, close: () -> Unit) {
    if (s == null) return
    Dialog(close, BARE) {
        BareDialog()
        // El panel se abre con OK aún pulsado: hasta que se suelte y se vuelva a pulsar, OK no elige nada.
        val armed = remember { BooleanArray(1) }
        val calm = Modifier.onPreviewKeyEvent { e -> if (e.key !in OKS || armed[0]) false else if (e.type == KeyEventType.KeyDown && !e.repeats) { armed[0] = true; false } else true }
        TvScale { Box(calm.fillMaxSize().background(if (veil) Color.Transparent else Color.Black.copy(alpha = .5f)), Alignment.Center) {
            Surface(Modifier.padding(vertical = 24.dp).width(if (s.demo != null) 780.dp else if (s.body.length > 700) 860.dp else if (s.body.length > 240 || s.grid) 580.dp else 440.dp).pane(RoundedCornerShape(26.dp), if (veil) a else { { .84f } }), color = Color.Transparent, contentColor = color.onSurface) { InPane { key(s) { TvSheetBody(s, close) } } }
        } }
    }
}
@Composable private fun TvSheetBody(s: Sheet, close: () -> Unit) {
    val at = s.options.indexOfFirst { it.on }.coerceAtLeast(0); val fr = remember { FocusRequester() }; val st = rememberLazyListState((if (at > 6) at + s.facts.size - 1 else 0).coerceAtLeast(0)); val scope = rememberCoroutineScope()
    // En un equipo de verdad la ventana del panel tarda en recibir el foco: lo pedido antes se pierde y no se vería ninguna opción marcada.
    val win = LocalWindowInfo.current.isWindowFocused; LaunchedEffect(win) { repeat(10) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } }
    // Sin opciones no hay nada que enfocar: las flechas desplazan el texto y OK cierra.
    val read = if (s.options.isEmpty()) Modifier.focusRequester(fr).remote @DontMemoize { p -> when (p.k) { K.UP -> { scope.launch { st.animateScrollBy(-260f) }; true }; K.DOWN -> { scope.launch { st.animateScrollBy(260f) }; true }; K.OK -> { close(); true }; else -> false } }.focusable() else Modifier
    // Con un texto largo y botones, los botones no se van de la pantalla: abajo desplaza el texto hasta el final y luego pasa de botón; arriba, al revés.
    val far = s.body.length > 600 && s.options.isNotEmpty(); val bs = rememberScrollState(); val fm = LocalFocusManager.current
    val pan = if (far) Modifier.onPreviewKeyEvent { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.DirectionDown -> bs.canScrollForward.also { if (it) scope.launch { bs.animateScrollBy(200f) } }; Key.DirectionUp -> fm.moveFocus(FocusDirection.Up) || bs.canScrollBackward.also { if (it) scope.launch { bs.animateScrollBy(-200f) } }; else -> false } } else Modifier
    // Con muestra, va al lado de las opciones y cambia al pasar por ellas.
    var see by remember { mutableIntStateOf(at) }
    Row(verticalAlignment = Alignment.CenterVertically) { s.demo?.let { d -> Box(Modifier.padding(start = 24.dp).width(380.dp)) { d(see) } }
    LazyColumn(Modifier.weight(1f).then(read).then(pan), st, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 24.dp, bottom = 14.dp)) {
        item { Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 14.dp)) {
            Text(s.title, style = type.headlineSmallEmphasized, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (s.sub.isNotEmpty()) Text(s.sub, Modifier.padding(top = 6.dp), color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
            if (s.body.isNotEmpty()) Text(rich(s.body), Modifier.padding(top = 12.dp).then(if (far) Modifier.heightIn(max = if (s.options.size > 1) 250.dp else 342.dp).verticalScroll(bs) else Modifier), color.secondary, style = type.bodyMedium)
        } }
        if (s.qr.isNotEmpty()) item { Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp), Alignment.Center) { Box(Modifier.background(Color.White, RoundedCornerShape(20.dp)).padding(16.dp)) { Qr(s.qr, Modifier.size(216.dp)) } } }
        items(s.facts) { (k, v) -> Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp), Arrangement.spacedBy(16.dp)) { Text(k, Modifier.width(124.dp), color.onSurfaceVariant, style = type.bodyMedium); Text(v, Modifier.weight(1f), style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) } }
        if (s.deeds) itemsIndexed(s.options) { i, o -> Deed(o, Modifier.padding(horizontal = 14.dp, vertical = 4.dp).then(if (i == at) Modifier.focusRequester(fr) else Modifier)) { close(); o.act() } }
        else if (s.grid) item { Box(Modifier.padding(top = if (s.facts.isEmpty()) 0.dp else 12.dp, bottom = 10.dp)) { TileGrid(s.options, 14.dp, at, fr) { o -> close(); o.act() } } }
        else itemsIndexed(s.options) { i, o ->
            ItemRow((if (i == at) Modifier.focusRequester(fr) else Modifier).onFocusChanged { if (it.hasFocus) see = i }, on = o.on, solid = true, click = { close(); o.act() }) { if (o.icon != null) Icon(o.icon, null, Modifier.size(20.dp))
                Text(o.label, Modifier.weight(1f), if (o.danger) color.error else color.onSurface, style = if (o.on || o.main) type.titleMediumEmphasized else type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (o.value.isNotEmpty()) Line(o.value, type.bodyMedium.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.widthIn(max = 150.dp)); if (o.on) Icon(Icons.Rounded.Check, "Elegido", Modifier.size(20.dp))
            }
        }
    } }
}

/* ---- Listas llevadas por índice ---- */
/** El foco lo lleva quien la usa. El elegido se queda en la cuarta posición mientras haya lista por encima y por debajo. */
@Composable fun <T> TvList(items: List<T>, at: Int, modifier: Modifier, keyOf: (T) -> Any, click: (Int) -> Unit, menu: Boolean = false, row: @Composable RowScope.(T) -> Unit) {
    val st = rememberLazyListState((at - 3).coerceAtLeast(0)); LaunchedEffect(at, items) { st.scrollToItem((at - 3).coerceAtLeast(0)) }
    LazyColumn(modifier.focusProperties { canFocus = false }, st) { itemsIndexed(items, { _, x -> keyOf(x) }) { i, x -> PickRow(i == at, Modifier.fillMaxWidth(), { click(i) }, menu) { row(x) } } }
}
/** Fila de los menús, con las medidas del menú principal, y cuántas caben en uno. */
val MENU_ROW = 50.dp; const val MENU_ROWS = 6
@Composable fun PickRow(on: Boolean, modifier: Modifier, click: () -> Unit, menu: Boolean = false, content: @Composable RowScope.() -> Unit) = Lit(on) {
    Row((if (menu) modifier.height(MENU_ROW).padding(vertical = 2.dp) else modifier.heightIn(min = 52.dp).padding(vertical = 1.dp)).glow(on, RoundedCornerShape(if (menu) 16.dp else 12.dp)).focusProperties { canFocus = false }.clickable(remember { MutableInteractionSource() }, null, onClick = click).semantics { selected = on }.padding(horizontal = if (menu) 14.dp else 12.dp, vertical = if (menu) 0.dp else 6.dp), Arrangement.spacedBy(if (menu) 18.dp else 12.dp), Alignment.CenterVertically, content)
}
data class GroupRow(val id: String, val n: String, val c: Int?, val lock: Boolean = false)
/** Bloquear un grupo desde su menú. */
internal fun lockOption(m: AppModel, key: String) = Option(if (m.src.locked(key)) "Desbloquear el grupo" else "Bloquear con PIN", icon = if (m.src.locked(key)) Icons.Rounded.LockOpen else Icons.Rounded.Lock) { m.lockGroup(key) }
private fun GroupRow.icon() = if (lock) Icons.Rounded.Lock else when (id) { CATS_TOP -> Icons.Rounded.AutoAwesome; Source.ALL -> Icons.Rounded.LiveTv; Source.FAV, CATS_FAV -> Icons.Rounded.Star; CATS_DL -> Icons.Rounded.Download; Source.RECENT -> Icons.Rounded.History; Source.PAST -> Icons.Rounded.Replay; else -> null }
fun groupRows(m: AppModel): List<GroupRow> { val shut = m.src.lockedOnes(); return listOf(GroupRow(Source.ALL, "Todos los canales", m.src.channels(Source.ALL).size), GroupRow(Source.FAV, "Favoritos", if (m.kid) m.src.channels(Source.FAV).size else m.store.user.fav.size), GroupRow(Source.RECENT, "Recientes", null)) + (if (m.src.hasPast) listOf(GroupRow(Source.PAST, "TV a la carta", m.src.channels(Source.PAST).size)) else emptyList()) + m.src.shown(LIVE, m.src.groups).map { GroupRow(it.id, it.n, it.c, shut(it.id)) } }
/** Los mismos, sin volver a contarlos con cada pulsación. */
@Composable fun rememberGroupRows(m: AppModel): List<GroupRow> { val open = m.guard.open; return remember(m, open) { derivedStateOf { groupRows(m) } }.value }
fun groupName(m: AppModel) = when (m.gid) { Source.ALL -> "Todos los canales"; Source.FAV -> "Favoritos"; Source.RECENT -> "Recientes"; else -> m.src.groups.firstOrNull { it.id == m.gid }?.n.orEmpty() }
/** En el ordenador, los grupos siempre a la vista a la izquierda, con los mismos nombres y orden que el menú de la tele. */
@Composable fun SideGroups(rows: List<GroupRow>, now: String, title: String, modifier: Modifier = Modifier, tool: @Composable () -> Unit, pick: (GroupRow) -> Unit) {
    val st = rememberLazyListState(); LaunchedEffect(now, rows.size) { val i = rows.indexOfFirst { it.id == now }; if (i >= 0) st.reveal(i) }; val sh = RoundedCornerShape(16.dp)
    Column(modifier.width(272.dp).fillMaxHeight().padding(start = 4.dp, top = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(28.dp)).background(brand.cell)) {
        Row(Modifier.padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { Line(title, type.headlineSmallEmphasized, modifier = Modifier.weight(1f)); tool() }
        LazyColumn(Modifier.fillMaxSize().bar(st), st, contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { items(rows, { it.id }) { g -> val on = g.id == now
            CompositionLocalProvider(LocalContentColor provides if (on) color.onPrimary else color.onSurface) { Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(sh).background(if (on) color.primary else Color.Transparent).selectable(on, role = Role.Tab) { pick(g) }.padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                g.icon()?.let { Icon(it, null, Modifier.size(20.dp)) }; Line(g.n, if (on) type.titleSmallEmphasized else type.titleSmall, LocalContentColor.current, Modifier.weight(1f)); if (g.c != null) Text(num(g.c), color = if (on) color.onPrimary else color.onSurfaceVariant, style = type.bodySmall.copy(fontFeatureSettings = TNUM)) } } } }
    }
}
@Composable fun RowScope.GroupLine(now: String, g: GroupRow) { g.icon()?.let { Icon(it, null, Modifier.size(22.dp)) }; Line(g.n, if (g.id == now) type.titleMediumEmphasized else type.titleMedium, modifier = Modifier.weight(1f)); if (g.c != null) Text("${g.c}", color = color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) }

/** Redondea las esquinas del hueco del vídeo pintando el fondo por encima, porque el vídeo va en otro plano. */
@Composable internal fun PreviewFrame(content: @Composable BoxScope.() -> Unit) {
    val bg = color.background; val glows = brand.glows
    Box(Modifier.offset(PV_X, PV_Y).size(PV_W, PV_H)) {
        Canvas(Modifier.fillMaxSize()) { val r = Rect(0f, 0f, size.width, size.height); clipPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(r); addRoundRect(RoundRect(r, CornerRadius(14.dp.toPx()))) }) { backdropAt(PV_X.toPx(), PV_Y.toPx(), 960.dp.toPx(), 540.dp.toPx(), bg, glows) } }
        content()
    }
}
internal val INFO_X = PV_X + PV_W + 28.dp; internal val INFO_Y = PV_Y; internal val GRID_Y = PV_Y + PV_H + 14.dp
