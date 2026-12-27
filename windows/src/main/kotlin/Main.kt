package es.macxado.viniptv

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import es.macxado.viniptv.data.Bell
import es.macxado.viniptv.data.DEFAULT_UA
import es.macxado.viniptv.data.Log
import es.macxado.viniptv.sys.*
import es.macxado.viniptv.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.awt.Dimension
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.roundToInt

/** Datos de la app: junto a los del usuario de Windows, nunca en la carpeta del programa. */
private fun home(): File = File(System.getProperty("viniptv.datos") ?: if (WINDOWS) System.getenv("LOCALAPPDATA") + "\\VINIPTV" else System.getProperty("user.home") + "/.local/share/viniptv").apply { mkdirs() }

fun main() {
    val dir = home(); val one = One(dir); if (!one.first) return
    Thread.getDefaultUncaughtExceptionHandler().let { old -> Thread.setDefaultUncaughtExceptionHandler { t, e -> Log.crash(e); old?.uncaughtException(t, e) ?: e.printStackTrace() } }
    System.setProperty("compose.interop.blending", "true"); System.setProperty("sun.awt.noerasebackground", "true")
    // Solo HTTP/1.1: con HTTP/2 algunos paneles dejan a medias las descargas largas, como la guía completa.
    val http = OkHttpClient.Builder().protocols(listOf(Protocol.HTTP_1_1)).connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    val m = AppModel(Host(dir), File(dir, "datos"), http)
    // Los logos vienen del mismo proveedor: van con el mismo User-Agent y por el mismo WireGuard. Wikimedia pide uno propio.
    SingletonImageLoader.setSafe { c -> ImageLoader.Builder(c).crossfade(true)
        .diskCache { coil3.disk.DiskCache.Builder().directory(okio.Path.Companion.run { File(dir, "imagenes").path.toPath() }).maxSizeBytes(256L * 1024 * 1024).build() }
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { okhttp3.Call.Factory { r -> (m.wires.image(r.url, m.src.playlist?.id) ?: http).newCall(r.newBuilder().header("User-Agent", if (r.url.host.endsWith("wikimedia.org")) DEFAULT_UA else m.src.ua(m.src.playlist)).build()) } })) }.build() }
    java.awt.EventQueue.invokeLater { m.boot() }
    application(exitProcessOnExit = true) {
        val quit = { m.leave("Se cierra la app"); m.pb.release(); m.sync.rest(); Log.save(); exitApplication() }; SideEffect { m.host.quit = quit }
        CompositionLocalProvider(LocalQuit provides quit) { MainWindow(m, one, quit); if (m.pipMode && m.pb.play != null) MiniWindow(m) }
    }
}

private val icon by lazy { BitmapPainter(org.jetbrains.skia.Image.makeFromEncoded(Host::class.java.getResourceAsStream("/icono.png")!!.readBytes()).toComposeImageBitmap()) }

@Composable private fun MainWindow(m: AppModel, one: One, quit: () -> Unit) {
    val p = m.host.prefs; val screens = remember { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds } }
    val at = remember { if (screens.any { it.contains(p.x + 60, p.y + 20) }) WindowPosition(p.x.dp, p.y.dp) else WindowPosition(Alignment.Center) }
    val st = rememberWindowState(if (p.max) WindowPlacement.Maximized else WindowPlacement.Floating, position = at, size = DpSize(p.w.dp, p.h.dp))
    var floated by remember { mutableStateOf(false) }          // al cerrar la flotante, la grande vuelve al frente
    val was = remember { arrayOf(st.placement) }; val keyed = remember { arrayOfNulls<java.awt.Component>(1) }
    if (!WINDOWS) LaunchedEffect(m.host.filled) { if (m.host.filled) { was[0] = st.placement; st.placement = WindowPlacement.Fullscreen } else if (st.placement == WindowPlacement.Fullscreen) st.placement = was[0] }
    LaunchedEffect(m.full) { if (!m.full) m.host.fill(false) }
    LaunchedEffect(m.pipMode) { if (m.pipMode) m.sheet = null }
    LaunchedEffect(m.pb.play == null) { if (m.pb.play == null) m.pipMode = false }
    LaunchedEffect(Unit) { snapshotFlow { listOf(st.size.width.value, st.size.height.value, st.position.x.value, st.position.y.value, st.placement, st.isMinimized) }.collect { delay(600)
        if (!st.isMinimized && !m.host.filled && st.placement != WindowPlacement.Fullscreen) p.keep { q -> q.max = st.placement == WindowPlacement.Maximized; if (!q.max) { q.w = st.size.width.value.toInt(); q.h = st.size.height.value.toInt(); if (st.position.isSpecified) { q.x = st.position.x.value.toInt(); q.y = st.position.y.value.toInt() } } } } }
    Window(quit, st, visible = !m.pipMode, title = title(m), icon = icon, onPreviewKeyEvent = { e -> preview(m, e) }, onKeyEvent = { e -> keys(m, e) }) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(400, 520); window.background = java.awt.Color(0x0F0E0C); fun front() { m.pipMode = false; st.isMinimized = false; window.toFront(); window.requestFocus() }; one.wake = { java.awt.EventQueue.invokeLater { m.news(true); front() } }
            m.host.ringer?.ring = { val l = m.bell.ring(); if (l.isNotEmpty()) { val k = l[0]; val out = !window.isActive || st.isMinimized || m.pipMode
                if (!out || m.host.ringer?.show(if (l.size == 1) k.names else "Tus partidos", if (l.size == 1) Bell.text(k) else l.joinToString("\n") { it.names }) { front(); if (l.size == 1) m.openMatch(k.id, k.at) else m.go(Tab.FOOTBALL) } != true) m.kickoff(l) } }; m.bell.arm()
            window.addWindowFocusListener(object : java.awt.event.WindowAdapter() { override fun windowLostFocus(e: java.awt.event.WindowEvent?) = Keys.clear() }) }
        if (WINDOWS) LaunchedEffect(m.host.filled) { Win.full(window, m.host.filled); delay(250); if (!m.host.filled) Win.settle(window); Win.paint(window); delay(500); Win.paint(window) }
        if (!m.pipMode) Fits(window)
        // Al volver, el teclado va a lo mismo que lo tenía: si se le da a la ventana, las teclas no llegan a la interfaz.
        LaunchedEffect(m.pipMode) { if (m.pipMode) { floated = true; keyed[0] = window.mostRecentFocusOwner ?: keyed[0] } else if (floated) { floated = false; window.toFront(); repeat(10) { val c = keyed[0] ?: return@LaunchedEffect; if (c.isFocusOwner) return@LaunchedEffect; c.requestFocusInWindow(); delay(60) } } }
        Life(m)
        val layer = rememberGraphicsLayer(); val shoot = m.tv
        // En una ventana grande todo crece un poco, por pasos del 5 %: a 2560 × 1440, un 30 %.
        val d = LocalDensity.current; val size = LocalWindowInfo.current.containerSize
        val grow = if (m.tv) 1f else (minOf(size.width / d.density / 1600f, size.height / d.density / 900f).coerceAtLeast(1f).toDouble().pow(.6) * 20).roundToInt().coerceAtMost(36) / 20f
        CompositionLocalProvider(LocalDensity provides Density(d.density * grow, d.fontScale), LocalWin provides window, LocalShot provides layer.takeIf { shoot }) {
            // Botón lateral del ratón: Atrás.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (m.intro && e.type == PointerEventType.Press) m.intro = false; if (e.type == PointerEventType.Press && e.button?.index == 3) { e.changes.forEach { it.consume() }; back(m) } } } }
                .then(if (shoot) Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) } else Modifier)) { Root(m) }
        }
    }
}
private fun title(m: AppModel) = m.pb.play?.takeIf { m.full || it.mode == Mode.LIVE }?.let { "${it.vod?.title ?: it.name} — VINIPTV" } ?: "VINIPTV"

/** Vigila que el dibujo ocupe la ventana entera, también al cambiar de pantalla. */
@Composable private fun Fits(w: java.awt.Window) { if (WINDOWS) LaunchedEffect(w) { while (true) { delay(300); if (w.isShowing) Win.fit(w) } } }

/** Lo que hacía la actividad de Android: pantalla encendida, tareas periódicas y sincronización. */
@Composable private fun Life(m: AppModel) {
    val far = m.pb.cast.on && m.pb.play != null || m.dl.run != null
    LaunchedEffect(m.pb.watching, far) { while (true) { if (WINDOWS) Win.awake(m.pb.watching || far, m.pb.watching && !m.pb.cast.on); if (!m.pb.watching && !far) break; delay(30_000) } }
    LaunchedEffect(Unit) { m.sync.wake(); m.news(true); while (true) { m.bell.fresh(); delay(300_000); m.auto() } }
    // La red ha vuelto: no se espera al siguiente reintento.
    LaunchedEffect(m.pb.state) { if (m.pb.state == PState.ERROR) { var had = online(); while (true) { delay(4000); val on = online(); if (on && !had) m.pb.online(); had = on } } }
}
private suspend fun online() = withContext(Dispatchers.IO) { runCatching { java.net.NetworkInterface.networkInterfaces().anyMatch { it.isUp && !it.isLoopback && it.inetAddresses().anyMatch { a -> !a.isLinkLocalAddress } } }.getOrDefault(true) }

private fun back(m: AppModel): Boolean = if (m.host.filled && m.sheet == null) { m.host.fill(false); true } else Backs.go()
/** Antes que nadie: repeticiones, pantalla completa y, con el reproductor a la vista, sus teclas. */
private fun preview(m: AppModel, e: KeyEvent): Boolean {
    val down = e.type == KeyEventType.KeyDown; Keys.note(e.key.keyCode, down); if (!down) return false
    if (m.intro) { m.intro = false; return true }
    if (e.key == Key.F11 || e.isAltPressed && e.key == Key.Enter) { if (!Keys.again) m.host.fill(!m.host.filled); return true }
    return m.full && !m.tv && m.sheet == null && playerKey(m, e)
}
/** Lo que nadie ha usado: Atrás, secciones y pausa. */
private fun keys(m: AppModel, e: KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (e.key == Key.Escape || m.tv && e.key == Key.Backspace) return back(m)
    if (m.tv) return false
    if (e.isCtrlPressed) { val t = when (e.key) { Key.F -> Tab.SEARCH; Key.One -> Tab.LIVE; Key.Two -> Tab.MOVIES; Key.Three -> Tab.SERIES; Key.Four -> Tab.SEARCH; Key.Five, Key.Comma -> Tab.SETTINGS; Key.Six -> Tab.FOOTBALL.takeIf { it in m.tabs } ?: return false; else -> return false }; if (m.src.live != null && !m.full && m.sheet == null) m.go(t); return true }
    if (e.key == Key.Spacebar && m.pb.play != null) { m.pb.toggle(); return true }
    return false
}

/** Ventana flotante: siempre encima, sin marco, con los mandos justos. */
@Composable private fun MiniWindow(m: AppModel) {
    val p = m.host.prefs; val v = m.pb.size; val ar = if (v.height > 0) v.width.toFloat() / v.height else 16 / 9f; val all = remember { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration } }
    // La primera vez, abajo a la derecha de la pantalla donde está la app.
    val area = remember { (all.firstOrNull { it.bounds.contains(p.x + 60, p.y + 20) } ?: all.first()).let { g -> val b = g.bounds; val i = java.awt.Toolkit.getDefaultToolkit().getScreenInsets(g); java.awt.Rectangle(b.x + i.left, b.y + i.top, b.width - i.left - i.right, b.height - i.top - i.bottom) } }
    val st = rememberWindowState(size = DpSize(p.mini.dp, (p.mini / ar).dp), position = if (p.miniX != -1 && all.any { it.bounds.contains(p.miniX + 40, p.miniY + 40) }) WindowPosition(p.miniX.dp, p.miniY.dp) else WindowPosition((area.x + area.width - p.mini - 24).dp, (area.y + area.height - p.mini / ar - 24).dp))
    LaunchedEffect(ar) { st.size = DpSize(st.size.width, st.size.width / ar) }
    LaunchedEffect(Unit) { snapshotFlow { listOf(st.size.width.value, st.position.x.value, st.position.y.value) }.collect { delay(400); p.keep { q -> q.mini = st.size.width.value.toInt(); q.miniX = st.position.x.value.toInt(); q.miniY = st.position.y.value.toInt() } } }
    Window({ m.pb.stop(); m.pipMode = false }, st, undecorated = true, alwaysOnTop = true, resizable = true, title = title(m), icon = icon, onKeyEvent = { e -> if (e.type != KeyEventType.KeyDown) false else when (e.key) { Key.Escape, Key.F, Key.Enter, Key.P -> { m.pipMode = false; true }; Key.Spacebar -> { m.pb.toggle(); true }; else -> playerKey(m, e) } }) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(240, 135); window.background = java.awt.Color.BLACK; window.contentPane.background = java.awt.Color.BLACK }; Fits(window); Life(m)
        var near by remember { mutableStateOf(false) }
        ViniTheme(m.store.settings, true) { Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { awaitPointerEventScope { while (true) when (val e = awaitPointerEvent(PointerEventPass.Initial)) { else -> when (e.type) { PointerEventType.Enter, PointerEventType.Move -> near = true; PointerEventType.Exit -> near = false } } } }
            // Arrastrar la mueve; doble clic, vuelve a la aplicación. Los botones se quedan con su pulsación.
            .pointerInput(Unit) { var last = 0L; awaitEachGesture { awaitFirstDown(); val g = Win.Grab(window); var moved = false
                do { val e = awaitPointerEvent(); if (e.type == PointerEventType.Move && g.drag()) moved = true } while (e.changes.any { it.pressed })
                val t = System.currentTimeMillis(); if (!moved && t - last < 450) { last = 0; m.pipMode = false } else last = if (moved) 0 else t } }) {
            LocalVideo.current(m, Modifier.fillMaxSize(), false)
            if (m.pb.state != PState.PLAYING && m.pb.state != PState.PAUSED) StateNote(m, Modifier.align(Alignment.Center))
            if (near) { val w = Color.White; Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .6f), Color.Transparent, Color.Black.copy(alpha = .6f)))))
                RoundIcon(Icons.Rounded.OpenInFull, "Volver a la aplicación", Modifier.align(Alignment.TopStart).padding(4.dp), tint = w) { m.pipMode = false }
                RoundIcon(Icons.Rounded.Close, "Cerrar", Modifier.align(Alignment.TopEnd).padding(4.dp), tint = w) { m.pb.stop(); m.full = false; m.pipMode = false }
                val on = m.pb.state == PState.PLAYING; RoundIcon(if (on) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (on) "Pausar" else "Reanudar", Modifier.align(Alignment.Center), 60.dp, tint = w) { m.pb.toggle() }
                Line(m.pb.play?.let { it.vod?.title ?: it.name }.orEmpty(), type.labelLarge, w, Modifier.align(Alignment.BottomStart).padding(12.dp)) }
        } }
    }
}

/** Una sola ventana: abrir la app otra vez trae la que ya hay al frente. Se avisan por un puerto local. */
private class One(dir: File) {
    var wake: () -> Unit = {}; val first: Boolean
    init {
        val f = File(dir, "abierta"); val ch = java.io.RandomAccessFile(f, "rw").channel; val lock = runCatching { ch.tryLock(1024, 1, false) }.getOrNull(); first = lock != null
        val home = java.net.InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        if (first) runCatching { val s = java.net.ServerSocket(0, 4, home); ch.truncate(0); ch.write(java.nio.ByteBuffer.wrap("${s.localPort}".toByteArray()), 0); ch.force(true)
            Thread { while (true) runCatching { s.accept().close(); wake() } }.apply { isDaemon = true }.start() }.onFailure { Log.add("Ventana única", it) }
        else runCatching { java.net.Socket(home, f.readText().trim().toInt()).close() }
    }
}
