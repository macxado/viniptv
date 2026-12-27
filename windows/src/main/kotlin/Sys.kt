package es.macxado.viniptv.sys

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.loadXmlImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.data.Log
import es.macxado.viniptv.ui.brand
import es.macxado.viniptv.ui.color
import es.macxado.viniptv.ui.motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.xml.sax.InputSource
import java.awt.Desktop
import java.io.File
import java.net.URI

/* Lo que la app pide al sistema, en Windows. Mismas funciones y nombres que android/…/sys/Sys.kt: el resto del código es común. */

val WINDOWS = System.getProperty("os.name").startsWith("Windows")

/** Lo que se recuerda de este ordenador y no va con el perfil ni se sincroniza. */
@Serializable class Prefs(var volume: Float = 1f, var mute: Boolean = false, var w: Int = 1280, var h: Int = 800, var x: Int = -1, var y: Int = -1, var max: Boolean = false, var mini: Int = 420, var miniX: Int = -1, var miniY: Int = -1) {
    @kotlinx.serialization.Transient internal var file: File? = null
    fun keep(f: (Prefs) -> Unit) { f(this); runCatching { val t = File(file!!.path + ".tmp"); t.writeText(Json.encodeToString(serializer(), this)); java.nio.file.Files.move(t.toPath(), file!!.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) } }
    companion object { fun of(f: File) = (runCatching { Json { ignoreUnknownKeys = true }.decodeFromString(serializer(), f.readText()) }.getOrNull() ?: Prefs()).also { it.file = f } }
}
class Host(val dir: File) {
    val prefs = Prefs.of(File(dir, "ventana.json"))
    val isTv get() = false
    val name get() = (System.getenv("COMPUTERNAME") ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull())?.ifEmpty { null } ?: "Ordenador"
    fun page() = String(res("movil.html"))
    /** Huella del equipo, igual aunque se reinstale la app: así la cuenta no lo muestra dos veces. El dato original no sale de aquí. */
    val device by lazy { runCatching { com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE, "SOFTWARE\\Microsoft\\Cryptography", "MachineGuid", com.sun.jna.platform.win32.WinNT.KEY_WOW64_64KEY) }
        .getOrNull()?.ifEmpty { null }?.let { es.macxado.viniptv.data.digest(it + "|" + System.getProperty("user.name")) }.orEmpty() }
    fun kind(tv: Boolean) = "windows"
    /** La ventana ocupa la pantalla entera, sin barra de título. */
    var filled by mutableStateOf(false); private set
    fun fill(on: Boolean) { filled = on }
    val packageEnd = "-windows.exe"
    val cache get() = dir
    val metered get() = false
    /** Aquí no se sabe qué red es; sí si hay una VPN en marcha, por el nombre de su adaptador. */
    val link get() = ""
    /** El sistema, para el registro. */
    val about get() = "${System.getProperty("os.name")} (${System.getProperty("os.version")}), ${System.getProperty("os.arch")}, ${Runtime.getRuntime().availableProcessors()} núcleos, ${runCatching { (java.lang.management.ManagementFactory.getOperatingSystemMXBean() as com.sun.management.OperatingSystemMXBean).totalMemorySize shr 20 }.getOrDefault(0)} MB de memoria"
    val ended get() = ""
    val vpn get() = runCatching { java.net.NetworkInterface.getNetworkInterfaces().asSequence().any { it.isUp && !it.isLoopback && VPN.containsMatchIn(it.displayName.orEmpty() + " " + it.name) && it.inetAddresses.hasMoreElements() } }.getOrDefault(false)
    private companion object { val VPN = Regex("wireguard|wintun|proton|nordlynx|openvpn|tap-windows|mullvad|surfshark|expressvpn", RegexOption.IGNORE_CASE) }
    /** Motor de los túneles WireGuard (`android/tunel/`): va junto a mpv. En las pruebas, el de Linux. */
    val tunnel: File? = (System.getProperty("viniptv.tunel")?.let(::File) ?: System.getProperty("viniptv.mpv")?.let { File(it, "viniptv-wg.exe") })?.absoluteFile?.takeIf { it.exists() }
    /** Abrirse al encender el dispositivo: solo en Android TV. */
    val boot: Boot? = null
    val ringer: Ringer? = Ringer()
    /** Cierra la app; lo pone Main. */
    var quit: () -> Unit = {}
    /** Lanza el instalador en silencio y cierra: él espera a que la app termine, cambia los archivos y la vuelve a abrir. */
    fun install(f: File): String? = runCatching { ProcessBuilder(f.path, "/S", "/ABRIR").directory(f.parentFile).start() }.fold({ quit(); null }) { Log.add("Instalar la actualización", it); "No se pudo abrir el instalador" }
    fun open(url: String): Boolean = runCatching { Desktop.getDesktop().browse(URI(url)) }.onFailure { Log.add("Abrir el navegador", it) }.isSuccess
}
/** App de escritorio, con ratón y teclado. */
const val PC = true
const val IOS = false
const val ENGINE = "Reproducción con mpv y FFmpeg (GPL). Túneles con wireguard-go (MIT) y gVisor (Apache 2.0), a partir de VesperTV (GPL-3.0). WireGuard es una marca registrada de Jason A. Donenfeld."
const val BLURS = true
const val GPU = "Tarjeta gráfica"
val OWN_COLOR = WINDOWS

/** El explorador de archivos de Windows. */
@Composable fun rememberOpen(fail: (String) -> Unit, done: (String, String) -> Unit): (() -> Unit)? { val w = LocalWin.current; val put by rememberUpdatedState(done); val say by rememberUpdatedState(fail); val sc = rememberCoroutineScope()
    return { sc.launch { val d = java.awt.FileDialog(w as? java.awt.Frame, "Elige el archivo de WireGuard", java.awt.FileDialog.LOAD); d.isVisible = true; val f = d.files.firstOrNull(); d.dispose(); if (f != null) readOpen(f, { say(it) }) { n, t -> put(n, t) } } } }
internal fun readOpen(f: File, fail: (String) -> Unit, done: (String, String) -> Unit) { if (f.length() > 65_536) return fail("Este archivo no es de WireGuard."); val t = runCatching { f.readText() }.getOrNull() ?: return fail("No se pudo leer el archivo."); done(f.name, t) }

private fun res(p: String) = Host::class.java.getResourceAsStream("/$p")!!.readBytes()
/** Un archivo por grosor, sacados de geist.ttf con fontTools: no todo Windows sabe usar una letra variable y la engordaría a mano. */
fun geist(w: Int) = androidx.compose.ui.text.platform.Font("font/geist-$w.ttf", FontWeight(w))
/** Windows tiene las animaciones quitadas. */
@Composable fun rememberStill() = remember { WINDOWS && Win.still() }
@Composable fun systemKey(): Any = Unit
/** El color de énfasis de Windows. */
@Composable fun systemScheme(dark: Boolean) = remember(dark) { val c = accent(); if (dark) darkColorScheme(primary = c) else lightColorScheme(primary = c) }
private fun accent() = runCatching { Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, "Software\\Microsoft\\Windows\\DWM", "AccentColor") }.getOrDefault(0xFFD47800.toInt())
    .let { androidx.compose.ui.graphics.Color(it and 255, it shr 8 and 255, it shr 16 and 255) }

private val logos = HashMap<String, androidx.compose.ui.graphics.vector.ImageVector>()
@Composable fun logoPiece(word: Boolean): Painter = rememberVectorPainter(logos.getOrPut(if (word) "logo_wordmark" else "logo_icon") { loadXmlImageVector(InputSource(res("logo/logo_${if (word) "wordmark" else "icon"}.xml").inputStream()), Density(1f)) })

/** La ventana de la app, para lo que solo sabe hacer Windows. */
val LocalWin = staticCompositionLocalOf<java.awt.Window?> { null }
/** La barra de título toma el color del tema. */
@Composable fun SystemLook(m: AppModel) { val w = LocalWin.current; val dark = brand.dark || m.full; val bg = if (m.full) 0xFF000000.toInt() else color.background.toArgb()
    LaunchedEffect(w, dark, bg) { if (WINDOWS && w != null) Win.title(w, dark, bg) } }
@Composable fun FloatOnBack(m: AppModel) {}
@Composable fun rememberFloat(m: AppModel): (() -> Unit)? = null      // el reproductor del ordenador tiene su botón

/* ---- Atrás: Esc y el botón lateral del ratón ---- */
object Backs { internal class One(var act: () -> Unit); internal val all = ArrayList<One>(); fun go(): Boolean { val b = all.lastOrNull() ?: return false; b.act(); return true } }
@Composable fun OnBack(on: Boolean = true, act: () -> Unit) { val last by rememberUpdatedState(act); if (on) DisposableEffect(Unit) { val b = Backs.One { last() }; Backs.all += b; onDispose { Backs.all -= b } } }
class BackMove(val progress: Float)
@Composable fun OnBackGesture(on: Boolean, act: suspend (Flow<BackMove>) -> Unit) { val sc = rememberCoroutineScope(); OnBack(on) { sc.launch { act(emptyFlow()) } } }

val LocalQuit = staticCompositionLocalOf<() -> Unit> { {} }
/** Cierra la app del todo. */
@Composable fun rememberQuit() = LocalQuit.current
@Composable fun screenWidth() = LocalWindowInfo.current.containerSize.width.coerceAtLeast(320)
val BARE = DialogProperties(usePlatformDefaultWidth = false, scrimColor = androidx.compose.ui.graphics.Color.Transparent)
@Composable fun BareDialog() {}
@Composable fun QuietBar() {}
@Composable fun rememberVoice(fail: (String) -> Unit, done: (String) -> Unit): (() -> Unit)? = null

/** AWT no dice si una tecla se repite por seguir pulsada: se apunta aquí según llegan a la ventana. */
object Keys { private val down = HashSet<Long>(); var again = false; private set
    fun note(k: Long, press: Boolean) { again = press && !down.add(k); if (!press) down -= k }
    fun clear() { down.clear(); again = false } }
val KeyEvent.repeats get() = Keys.again
val KeyEvent.digit get() = when (val c = key.nativeKeyCode) { in 48..57 -> c - 48; in 96..105 -> c - 96; else -> null }

/* ---- Ratón ---- */
/** Clic derecho: lo mismo que mantener pulsado en el móvil. */
fun Modifier.menu(act: (() -> Unit)?) = if (act == null) this else composed { val last by rememberUpdatedState(act)
    pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.type == PointerEventType.Press && e.button == PointerButton.Secondary) { e.changes.forEach { it.consume() }; last() } } } } }
/** Bajo el puntero, la carátula se acerca un poco. */
fun Modifier.hover() = composed { val src = remember { MutableInteractionSource() }; val on by src.collectIsHoveredAsState(); val k by animateFloatAsState(if (on) 1.035f else 1f, motion.fastSpatialSpec(), label = "puntero"); hoverable(src).graphicsLayer { scaleX = k; scaleY = k } }
/** Una fila horizontal se arrastra con el ratón. [wheel]: la rueda también la mueve, solo donde no hay nada que desplazar en vertical. */
fun Modifier.sideways(st: ScrollableState, wheel: Boolean = false) = composed { val sc = rememberCoroutineScope(); val run = remember { arrayOfNulls<Job>(1) }
    pointerInput(st) { awaitEachGesture {
        val d = awaitFirstDown(false, PointerEventPass.Initial); if (d.type != PointerType.Mouse || !currentEvent.buttons.isPrimary()) return@awaitEachGesture; run[0]?.cancel()
        val v = VelocityTracker(); v.addPointerInputChange(d); var far = Offset.Zero; var on = false; val slop = viewConfiguration.touchSlop.coerceAtMost(8.dp.toPx())
        while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == d.id } ?: break; v.addPointerInputChange(c); if (!c.pressed) { if (on) c.consume(); break }
            val dx = c.positionChange().x; far += c.positionChange(); if (!on && kotlin.math.abs(far.x) > slop) { if (kotlin.math.abs(far.x) < kotlin.math.abs(far.y)) break; on = true }; if (on) { c.consume(); st.dispatchRawDelta(-dx) } }
        if (on) { val s = v.calculateVelocity().x; if (kotlin.math.abs(s) > 200) run[0] = sc.launch { st.scroll { var was = 0f; AnimationState(0f, -s).animateDecay(exponentialDecay(1.6f)) { scrollBy(value - was); was = value } } } }
    } }.then(if (!wheel) Modifier else Modifier.pointerInput(st) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(); if (e.type == PointerEventType.Scroll) { val c = e.changes.first(); val y = c.scrollDelta.y; if (!c.isConsumed && y != 0f && c.scrollDelta.x == 0f) { st.dispatchRawDelta(y * 64.dp.toPx()); c.consume() } } } } }) }
private fun androidx.compose.ui.input.pointer.PointerButtons.isPrimary() = (this == androidx.compose.ui.input.pointer.PointerButtons(isPrimaryPressed = true))

private class Bar(val at: Float, val size: Float)
/** Dónde está la barra, de 0 a 1. Las filas miden parecido, así que se cuenta por filas. */
private fun barOf(s: ScrollableState): Bar? = when (s) {
    is LazyListState -> { val l = s.layoutInfo; val v = l.visibleItemsInfo; if (v.isEmpty()) null else { val f = v.first(); val z = v.last(); val a = f.index + (l.viewportStartOffset - f.offset).coerceAtLeast(0).toFloat() / f.size.coerceAtLeast(1); val b = z.index + ((l.viewportEndOffset - z.offset).toFloat() / z.size.coerceAtLeast(1)).coerceIn(0f, 1f); Bar(a / l.totalItemsCount, (b - a) / l.totalItemsCount) } }
    is LazyGridState -> { val l = s.layoutInfo; val v = l.visibleItemsInfo; if (v.isEmpty()) null else { val a = v.first().index.toFloat(); val b = v.last().index + 1f; if (!s.canScrollForward && !s.canScrollBackward) null else Bar(if (!s.canScrollForward) 1 - (b - a) / l.totalItemsCount else a / l.totalItemsCount, (b - a) / l.totalItemsCount) } }
    else -> null
}?.takeIf { it.size < .985f }
/** Una lista que se desplaza, con su sitio en la pantalla. */
private class Roll(val st: ScrollableState) { var box by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
    fun at() = when (st) { is LazyListState -> st.firstVisibleItemIndex; is LazyGridState -> st.firstVisibleItemIndex; is ScrollState -> st.value; else -> 0 }
    /** Más o menos una pantalla más abajo del principio. */
    fun far() = when (st) { is LazyListState -> st.firstVisibleItemIndex > 0 && st.firstVisibleItemIndex >= st.layoutInfo.visibleItemsInfo.size * .7f; is LazyGridState -> st.firstVisibleItemIndex > 0 && st.firstVisibleItemIndex >= st.layoutInfo.visibleItemsInfo.size * .7f; is ScrollState -> st.value > st.viewportSize * .7f && st.value > 0; else -> false }
    /** Desde lejos salta primero cerca: recorrer miles de filas no aporta nada. */
    suspend fun top() { when (st) { is LazyListState -> { val n = st.layoutInfo.visibleItemsInfo.size * 2; if (st.firstVisibleItemIndex > n) st.scrollToItem(n); st.animateScrollToItem(0) }; is LazyGridState -> { val n = st.layoutInfo.visibleItemsInfo.size * 2; if (st.firstVisibleItemIndex > n) st.scrollToItem(n); st.animateScrollToItem(0) }; is ScrollState -> st.animateScrollTo(0); else -> {} } }
}
private class Rolls { val all = mutableStateListOf<Roll>() }
private val LocalRolls = staticCompositionLocalOf<Rolls?> { null }
/** Pone el botón de volver arriba sobre la lista de [content] que se ha bajado. [up] deja libre lo que flota abajo. */
@Composable fun RollHost(modifier: Modifier = Modifier, up: Dp = 0.dp, content: @Composable () -> Unit) { val me = remember { Rolls() }; val sc = rememberCoroutineScope(); var own by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    Box(modifier.onGloballyPositioned { own = it }) {
        CompositionLocalProvider(LocalRolls provides me, content = content)
        val r by remember { derivedStateOf { me.all.lastOrNull { it.far() } } }; val seen = remember { arrayOfNulls<Roll>(1) }; r?.let { seen[0] = it }
        val o = own; val b = seen[0]?.box; if (o != null && b != null && o.isAttached && b.isAttached) { val at = o.localBoundingBoxOf(b, false); val px = 52.dp; val d = LocalDensity.current
            AnimatedVisibility(r != null, Modifier.offset { with(d) { IntOffset((at.right - (px + 24.dp).toPx()).toInt(), (at.bottom - (px + 20.dp + up).toPx()).toInt()) } }, enter = fadeIn(motion.fastEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), .8f), exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), .8f)) {
                FilledIconButton({ seen[0]?.let { sc.launch { it.top() } } }, Modifier.size(px), shape = CircleShape) { Icon(Icons.Rounded.KeyboardArrowUp, "Volver arriba", Modifier.size(28.dp)) } } }
    }
}
/** Barra de desplazamiento a la derecha: se ve al mover la lista o al acercar el ratón, y se puede arrastrar. */
fun Modifier.bar(st: ScrollableState) = composed { val sc = rememberCoroutineScope(); val host = LocalRolls.current; val roll = remember(st, host) { Roll(st) }
    if (host != null) { DisposableEffect(roll) { host.all += roll; onDispose { host.all -= roll } }
        // La última que se mueve es la que manda; al volver a una lista que ya estaba bajada, también.
        LaunchedEffect(roll) { snapshotFlow { roll.at() }.collect { if (roll.far()) { host.all -= roll; host.all += roll } } } }
    var near by remember { mutableStateOf(false) }; var held by remember { mutableStateOf(false) }; val c = color.onSurface
    val k by animateFloatAsState(if (held) .6f else if (near) .42f else if (st.isScrollInProgress) .3f else .1f, motion.defaultEffectsSpec(), label = "barra")
    onGloballyPositioned { roll.box = it }.pointerInput(st) {
        fun jump(y: Float) { val b = barOf(st) ?: return; val at = ((y / size.height) - b.size / 2).coerceIn(0f, 1f); sc.launch { when (st) { is LazyListState -> st.scrollToItem((at * st.layoutInfo.totalItemsCount).toInt()); is LazyGridState -> st.scrollToItem((at * st.layoutInfo.totalItemsCount).toInt()) } } }
        awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); val p = e.changes.first(); val over = p.position.x > size.width - 14.dp.toPx() && barOf(st) != null
            when (e.type) {
                PointerEventType.Move, PointerEventType.Enter -> { near = over; if (held) { p.consume(); jump(p.position.y) } }
                PointerEventType.Exit -> near = false
                PointerEventType.Press -> if (over && e.button == PointerButton.Primary) { held = true; p.consume(); jump(p.position.y) }
                PointerEventType.Release -> if (held) { held = false; p.consume() }
            } } }
    }.drawWithContent { drawContent(); val b = barOf(st) ?: return@drawWithContent; val w = (if (near || held) 7 else 4).dp.toPx(); val m = 4.dp.toPx(); val h = (b.size * size.height).coerceAtLeast(36.dp.toPx()); val y = (b.at / (1 - b.size).coerceAtLeast(.001f)).coerceIn(0f, 1f) * (size.height - h - 2 * m) + m
        drawRoundRect(c, Offset(size.width - w - m, y), Size(w, h), CornerRadius(w / 2), alpha = k) } }
/** Solo existe en Android. */
class Boot { val on = false; fun turn(v: Boolean): String? = null }
/** Avisos de partidos: con la app abierta. Si está delante lo dice ella; minimizada o detrás de otra, Windows. [ring] lo pone Main. */
class Ringer {
    val allowed = true; var ring: () -> Unit = {}; private var job: Job? = null; private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
    fun look() {}
    /** Mira el reloj cada poco: si el ordenador se suspende, una espera larga se quedaría corta. */
    @Synchronized fun wake(at: Long?, watch: Boolean, later: List<Pair<Long, es.macxado.viniptv.data.Kick>>) { job?.cancel(); job = if (at == null || !watch) null else scope.launch { while (true) { val left = at - System.currentTimeMillis(); if (left <= 0) break; kotlinx.coroutines.delay(left.coerceAtMost(20_000)) }; java.awt.EventQueue.invokeLater { ring() } } }
    fun open() = false
    /** Aviso de Windows. El icono junto al reloj solo está mientras dura. Falso si no se puede. */
    fun show(title: String, text: String, open: () -> Unit): Boolean = runCatching { if (!java.awt.SystemTray.isSupported()) return false
        val tray = java.awt.SystemTray.getSystemTray(); val i = java.awt.TrayIcon(javax.imageio.ImageIO.read(Host::class.java.getResourceAsStream("/icono.png")), "VINIPTV").apply { isImageAutoSize = true }; tray.add(i)
        i.addActionListener { tray.remove(i); open() }; i.displayMessage(title, text, java.awt.TrayIcon.MessageType.NONE); scope.launch { kotlinx.coroutines.delay(120_000); java.awt.EventQueue.invokeLater { tray.remove(i) } } }.onFailure { Log.add("Avisos de fútbol", it) }.isSuccess
}
