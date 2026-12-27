package es.macxado.viniptv

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import es.macxado.viniptv.ui.Root

class MainActivity : ComponentActivity() {
    private val m get() = (application as App).model
    /** En la tele, salir es salir: sin ventana flotante. */
    private val floats get() = m.store.settings.pip && !m.tv
    private val sounding get() = m.pb.watching
    /** Pasa el vídeo a la ventana flotante; si el sistema no deja, se sale sin más. */
    fun float() { val ok = Build.VERSION.SDK_INT >= 26 && runCatching { enterPictureInPictureMode(pip()) }.getOrDefault(false); if (!ok) moveTaskToBack(true) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); opened(intent)
        window.setBackgroundDrawableResource(R.color.laca) // en Android 11 y anteriores el fondo de la ventana es el logo del arranque
        // La entrada de la app continúa la del sistema: se quita sin su propio fundido
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        setContent {
            Root(m)
            val full = m.full && m.pb.play != null
            val noBar = m.store.settings.noBar && !m.tv
            val tv = m.pb.cast.dev
            val notes = tv != null || m.dl.pending || m.bell.wants; LaunchedEffect(notes) { if (notes && !m.tv && Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1) } }
            LaunchedEffect(full, noBar) { immersive(full, noBar) }
            LaunchedEffect(sounding, m.videoAt, m.pb.size, m.store.settings.pip, m.tv) {
                if (sounding) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(pip()) }
            }
        }
    }
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean { if (m.intro && e.keyCode in 19..23) { m.intro = false; return true }; return loud(e) || super.dispatchKeyEvent(e) }
    /** El aviso con los controles se puso antes de tener el permiso: hay que volver a ponerlo. */
    override fun onRequestPermissionsResult(code: Int, names: Array<String>, got: IntArray) { super.onRequestPermissionsResult(code, names, got); m.bell.ringer?.look(); if (m.pb.cast.on && m.pb.play != null) es.macxado.viniptv.sys.CastService.sync(this, true); if (m.dl.run != null) es.macxado.viniptv.sys.DownloadService.sync(this, true) }
    override fun onNewIntent(i: android.content.Intent) { super.onNewIntent(i); opened(i) }
    /** Se ha tocado un aviso. */
    private fun opened(i: android.content.Intent?) { es.macxado.viniptv.sys.DownloadService.opened(this, i); es.macxado.viniptv.sys.Ringer.opened(this, i); es.macxado.viniptv.sys.TvHome.opened(this, i) }
    /** Las teclas de volumen son las de la TV mientras se transmite. */
    private fun loud(e: android.view.KeyEvent): Boolean { val c = m.pb.cast; if (!c.on || c.fixed || m.pb.play == null || e.keyCode != android.view.KeyEvent.KEYCODE_VOLUME_UP && e.keyCode != android.view.KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (e.action == android.view.KeyEvent.ACTION_DOWN) { c.loud(c.volume + if (e.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) .05f else -.05f); m.say("Volumen de ${c.dev?.name}: ${(c.volume * 100).toInt()} %") }; return true }
    private fun immersive(on: Boolean, noBar: Boolean) {
        if (!m.tv) requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; if (on) hide(WindowInsetsCompat.Type.systemBars()) else { show(WindowInsetsCompat.Type.systemBars()); if (noBar) hide(WindowInsetsCompat.Type.statusBars()) } }
        if (!on) window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
    }
    private fun pip(): PictureInPictureParams {
        val v = m.pb.size; val r = if (v.height > 0) (v.width * v.pixelWidthHeightRatio / v.height).coerceIn(.45f, 2.3f) else 16 / 9f
        return PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).setSourceRectHint(m.videoAt?.takeIf { !it.isEmpty }?.let { android.graphics.Rect(it.left, it.top, it.right, it.bottom) }).apply { if (Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(sounding && floats); setSeamlessResizeEnabled(true) } }.build()
    }
    /** Se ha pulsado Inicio o se ha abierto otra app: onStop puede tardar varios segundos en llegar, y la conexión se suelta ya. */
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (!(sounding && floats)) m.leave("Se sale de la app") else if (Build.VERSION.SDK_INT < 31) runCatching { enterPictureInPictureMode(pip()) } }
    override fun onPictureInPictureModeChanged(on: Boolean, c: Configuration) { super.onPictureInPictureModeChanged(on, c); m.pipMode = on; if (on) m.sheet = null }
    private var clock: kotlinx.coroutines.Job? = null
    private val net = object : android.net.ConnectivityManager.NetworkCallback() { override fun onAvailable(n: android.net.Network) { runOnUiThread { es.macxado.viniptv.data.Log.note("Red: ${m.host.link.ifEmpty { "desconocida" }}${if (m.host.vpn) ", con una VPN en el dispositivo" else ""}"); m.online() } }
        override fun onLost(n: android.net.Network) { es.macxado.viniptv.data.Log.note("Se ha perdido la red") } }
    override fun onStart() { super.onStart(); m.away = false; runCatching { getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(net) }; m.pb.unpark(); m.comeback(); m.sync.wake(); m.seen.trySend(Unit); m.host.resumeInstall(); m.news(true); m.bell.fresh(); clock = m.scope.launch { while (true) { delay(300_000); m.auto() } } }
    override fun onResume() { super.onResume(); m.comeback(); m.bell.ringer?.look(); m.host.boot?.back()?.let(m::say) }
    override fun onStop() { super.onStop(); m.away = true; runCatching { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(net) }; clock?.cancel(); m.leave("La app pasa a segundo plano"); m.sync.rest() }
    override fun onDestroy() { super.onDestroy(); if (isFinishing && !m.pb.cast.on) { m.full = false; m.leave("Se cierra la app"); m.pb.release() } }
}
