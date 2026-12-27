package es.macxado.viniptv.sys

import android.app.Application
import android.app.UiModeManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Settings.Global
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.Sheet
import es.macxado.viniptv.ui.SheetBody
import es.macxado.viniptv.ui.canBlur
import es.macxado.viniptv.ui.color
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.R
import es.macxado.viniptv.Tab
import es.macxado.viniptv.ui.LocalNoBar
import es.macxado.viniptv.ui.Tones
import es.macxado.viniptv.ui.brand
import kotlinx.coroutines.flow.Flow

/* Todo lo que la app pide a Android. La versión de Windows (windows/src) tiene las mismas funciones con el mismo nombre:
   el resto del código es común, así que fuera de esta carpeta no se importa nada de android.* ni androidx.activity. */

/** El aparato: si es una tele, cómo se llama y cómo se abre un enlace. */
class Host(val app: Application) {
    val isTv get() = (app.getSystemService(Application.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
        app.packageManager.run { hasSystemFeature(PackageManager.FEATURE_LEANBACK) || !hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && !hasSystemFeature("android.hardware.faketouch") }
    val name get() = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
    /** Página que ve el móvil al escanear el QR. */
    fun page() = app.assets.open("movil.html").reader().readText()
    /** Huella del equipo, igual aunque se reinstale la app: así la cuenta no lo muestra dos veces. El dato original no sale de aquí. */
    val device by lazy { runCatching { Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID) }.getOrNull()?.ifEmpty { null }?.let { es.macxado.viniptv.data.digest(it) }.orEmpty() }
    fun kind(tv: Boolean) = if (tv) "androidtv" else "android"
    /** Pantalla completa de verdad. Aquí ya la lleva el reproductor. */
    fun fill(on: Boolean) {}
    /** Final del nombre del archivo que le toca a este sistema en cada versión publicada, y dónde se descarga. */
    val packageEnd = ".apk"
    val cache: File get() = app.cacheDir
    /** La red en uso cobra o limita los datos. */
    val metered get() = runCatching { app.getSystemService(android.net.ConnectivityManager::class.java).isActiveNetworkMetered }.getOrDefault(false)
    private val caps get() = runCatching { app.getSystemService(android.net.ConnectivityManager::class.java).run { getNetworkCapabilities(activeNetwork) } }.getOrNull()
    /** La red en uso, para el registro de errores. */
    val link get() = caps?.let { c -> listOf(android.net.NetworkCapabilities.TRANSPORT_WIFI to "Wi-Fi", android.net.NetworkCapabilities.TRANSPORT_ETHERNET to "cable", android.net.NetworkCapabilities.TRANSPORT_CELLULAR to "datos móviles").firstOrNull { c.hasTransport(it.first) }?.second }.orEmpty()
    /** El sistema, para el registro. */
    val about: String get() { val m = android.app.ActivityManager.MemoryInfo().also { i -> runCatching { app.getSystemService(android.app.ActivityManager::class.java).getMemoryInfo(i) } }
        return "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}, ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}, ${m.availMem shr 20} de ${m.totalMem shr 20} MB de memoria libres" }
    /** Por qué terminó la app la vez anterior, si el sistema lo dice. */
    val ended: String get() = if (Build.VERSION.SDK_INT < 30) "" else runCatching { app.getSystemService(android.app.ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 1).firstOrNull()?.let { x ->
        (mapOf(1 to "se cerró sola", 2 to "la cerró el sistema", 3 to "el dispositivo se quedó sin memoria", 4 to "falló la app", 5 to "falló el motor de la app", 6 to "la app no respondía", 9 to "gastaba demasiados recursos", 10 to "la cerró quien la usaba", 11 to "se cerró el usuario del dispositivo", 12 to "se cerró otra app de la que dependía")[x.reason] ?: "motivo ${x.reason}") +
            ", " + es.macxado.viniptv.data.date(x.timestamp) + " a las " + es.macxado.viniptv.data.time(x.timestamp) } }.getOrNull().orEmpty()
    /** El dispositivo tiene en marcha una VPN propia (la app de Proton, por ejemplo) y esta app va por ella. */
    val vpn get() = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
    /** Motor de los túneles WireGuard (`tunel/`). Nulo donde no existe. */
    val tunnel: File? = File(app.applicationInfo.nativeLibraryDir.orEmpty(), "libviniptv_wg.so").takeIf { it.canExecute() }
    /** Abrirse al encender el dispositivo. Nulo donde no existe. */
    val boot: Boot? = Boot(app)
    /** Avisos a una hora, también con la app cerrada. */
    val ringer: Ringer? = Ringer(app)
    private var waiting: File? = null
    /** Entrega el APK al instalador de Android, que comprueba la firma y pide confirmación. Devuelve el motivo si no se puede. La primera vez hay que permitirlo en los ajustes del sistema: al volver, se sigue solo. */
    fun install(f: File): String? {
        if (!app.packageManager.canRequestPackageInstalls()) { waiting = f
            val ask = listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + app.packageName)), Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES), Intent(Settings.ACTION_SECURITY_SETTINGS))
            return if (ask.any { runCatching { app.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }) null else "Permite a VINIPTV instalar apps en los ajustes del dispositivo" }
        waiting = null; val u = FileProvider.getUriForFile(app, app.packageName + ".archivos", f)
        return runCatching { app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.exceptionOrNull()?.let { "Este dispositivo no permite instalar aplicaciones descargadas" }
    }
    /** De vuelta de los ajustes, con el permiso ya dado. */
    fun resumeInstall() { waiting?.takeIf { it.exists() && app.packageManager.canRequestPackageInstalls() }?.let(::install) }
    fun open(url: String) = try { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (e: ActivityNotFoundException) { false }
}
/** App de escritorio, con ratón y teclado. */
const val PC = false
const val IOS = false
const val ENGINE = "Audio por software con FFmpeg, del proyecto Jellyfin (GPL-3.0). Túneles con wireguard-go (MIT) y gVisor (Apache 2.0), a partir de VesperTV (GPL-3.0). WireGuard es una marca registrada de Jason A. Donenfeld."
/** El desenfoque en tiempo real pide Android 12, igual que el color sacado del fondo de pantalla. */
val BLURS = Build.VERSION.SDK_INT >= 31
val OWN_COLOR = Build.VERSION.SDK_INT >= 31

/** Elige un archivo de texto del dispositivo: [done] recibe su nombre y su contenido; [fail], el motivo si no se puede. Nulo donde no existe. */
@Composable fun rememberOpen(fail: (String) -> Unit, done: (String, String) -> Unit): (() -> Unit)? { val c = LocalContext.current.contentResolver
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u -> if (u == null) return@rememberLauncherForActivityResult
        val name = runCatching { c.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull().orEmpty()
        val b = runCatching { c.openInputStream(u)!!.use { s -> val b = ByteArray(65_537); var n = 0; while (n < b.size) { val k = s.read(b, n, b.size - n); if (k < 0) break; n += k }; b.copyOf(n) } }.getOrNull()
        if (b == null) fail("No se pudo leer el archivo.") else if (b.size > 65_536) fail("Este archivo no es de WireGuard.") else done(name, String(b)) }
    return { try { ask.launch(arrayOf("*/*")) } catch (e: ActivityNotFoundException) { fail("Este dispositivo no tiene explorador de archivos.") } } }

@OptIn(ExperimentalTextApi::class) fun geist(w: Int) = Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
/** El sistema tiene las animaciones quitadas. */
@Composable fun rememberStill(): Boolean { val ctx = LocalContext.current; return remember { Global.getFloat(ctx.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f } }
@Composable fun systemKey(): Any = LocalConfiguration.current
@Composable fun systemScheme(dark: Boolean) = LocalContext.current.let { if (dark) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it) }
/** El color de este dispositivo, para que lo usen también las teles de la cuenta. */
fun systemSeed(ctx: android.content.Context) = if (Build.VERSION.SDK_INT >= 31) Tones.hex(dynamicLightColorScheme(ctx).primary) else ""
@Composable fun logoPiece(word: Boolean) = painterResource(if (word) R.drawable.logo_wordmark else R.drawable.logo_icon)

/** Iconos de la barra de estado según el modo, y el color del sistema para las teles de la cuenta. */
@Composable fun SystemLook(m: AppModel) {
    val act = LocalActivity.current; val s = m.store.settings; val light = !brand.dark && !(m.full && m.pb.play != null) && !m.pipMode; val live = light && !(m.tab == Tab.LIVE && m.pages.isEmpty() && m.pb.play != null)
    SideEffect { act?.window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).apply { isAppearanceLightStatusBars = live; isAppearanceLightNavigationBars = light } } }
    val dark = brand.dark; LaunchedEffect(s.theme, s.tint, dark) { act?.let { splashLook(it, s.theme, dark, s.tint == "system") } }
    val ctx = LocalContext.current; LaunchedEffect(s.tint) { if (s.tint == "system" && !m.tv) { val h = systemSeed(ctx); if (h.isNotEmpty() && h != s.sysSeen) m.store.update { it.copy(seed = h, sysSeen = h) } } }
}

/** Salir con «Atrás» con un vídeo en marcha lo deja en la ventana flotante, igual que al ir a Inicio. */
@Composable fun FloatOnBack(m: AppModel) { val act = LocalActivity.current as? MainActivity; androidx.activity.compose.BackHandler(act != null && m.store.settings.pip && m.pb.watching) { act?.float() } }

/** Pasar el vídeo a la ventana flotante con un botón. Vacío si aquí no se puede. */
@Composable fun rememberFloat(m: AppModel): (() -> Unit)? { val act = LocalActivity.current as? MainActivity; return if (act == null || m.tv || !m.pb.watching) null else ({ act.float() }) }

@Composable fun OnBack(on: Boolean = true, act: () -> Unit) = BackHandler(on, act)
@Composable fun OnBackGesture(on: Boolean, act: suspend (Flow<BackEventCompat>) -> Unit) = PredictiveBackHandler(on) { act(it) }
/** Cierra la app del todo. */
@Composable fun rememberQuit(): () -> Unit { val act = LocalActivity.current; return { act?.finishAndRemoveTask() } }
@Composable fun screenWidth(): Int { LocalConfiguration.current; return LocalContext.current.resources.displayMetrics.widthPixels }
val BARE = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
/** Un diálogo sin velo ni animación del sistema: los pone la app. */
@Composable fun BareDialog() { (LocalView.current.parent as? DialogWindowProvider)?.window?.apply { setDimAmount(0f); setWindowAnimations(R.style.PanelAnim) } }
@Composable fun QuietBar() { if (!LocalNoBar.current) return; val v = LocalView.current
    DisposableEffect(v) { (generateSequence(v.parent) { it.parent }.firstOrNull { it is DialogWindowProvider } as? DialogWindowProvider)?.window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.statusBars()) } }; onDispose {} }
}

val KeyEvent.repeats get() = nativeKeyEvent.repeatCount > 0
val KeyEvent.digit get() = nativeKeyEvent.keyCode.let { c -> when (c) { in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> c - android.view.KeyEvent.KEYCODE_0; in android.view.KeyEvent.KEYCODE_NUMPAD_0..android.view.KeyEvent.KEYCODE_NUMPAD_9 -> c - android.view.KeyEvent.KEYCODE_NUMPAD_0; else -> null } }

/* Ratón: solo en Windows. */
fun Modifier.menu(act: (() -> Unit)?) = this
fun Modifier.hover() = this
fun Modifier.sideways(st: ScrollableState, wheel: Boolean = false) = this
fun Modifier.bar(st: ScrollableState) = this
/** En el ordenador, pone el botón de volver arriba sobre la lista que se ha bajado. */
@Composable fun RollHost(modifier: Modifier = Modifier, up: androidx.compose.ui.unit.Dp = 0.dp, content: @Composable () -> Unit) = androidx.compose.foundation.layout.Box(modifier) { content() }

/** Hoja inferior única: elegir, confirmar, detalles del programa y datos técnicos. */
@Composable fun SheetHost(s: Sheet?, video: Boolean = false, close: () -> Unit) {
    // La hoja se conserva mientras baja: al elegir una opción no desaparece de golpe.
    var last by remember { mutableStateOf<Sheet?>(null) }; LaunchedEffect(s) { if (s != null) last = s }; val x = s ?: last ?: return
    key(x) {
        val st = rememberModalBottomSheetState(skipPartiallyExpanded = x.options.size < 12); LaunchedEffect(s == null) { if (s == null) { st.hide(); last = null } }
        ModalBottomSheet(close, sheetState = st, containerColor = brand.sheet.copy(alpha = if (!brand.glass) 1f else if (canBlur()) .66f else .96f), contentColor = color.onSurface, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) { QuietBar(); SheetBody(x, close) }
    }
}
