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
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(R.color.laca) // en Android 11 y anteriores el fondo de la ventana es el logo del arranque
        // La entrada de la app continúa la del sistema: se quita sin su propio fundido
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        setContent {
            Root(m)
            val full = m.full && m.pb.play != null
            val noBar = m.store.settings.noBar && !m.tv
            LaunchedEffect(full, noBar) { immersive(full, noBar) }
            LaunchedEffect(sounding, m.videoAt, m.pb.size, m.store.settings.pip, m.tv) {
                if (sounding) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (Build.VERSION.SDK_INT >= 31) runCatching { setPictureInPictureParams(pip()) }
            }
        }
    }
    override fun dispatchKeyEvent(e: android.view.KeyEvent): Boolean { if (m.intro && e.keyCode in 19..23) { m.intro = false; return true }; return super.dispatchKeyEvent(e) }
    private fun immersive(on: Boolean, noBar: Boolean) {
        if (!m.tv) requestedOrientation = if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; if (on) hide(WindowInsetsCompat.Type.systemBars()) else { show(WindowInsetsCompat.Type.systemBars()); if (noBar) hide(WindowInsetsCompat.Type.statusBars()) } }
        if (!on) window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
    }
    private fun pip(): PictureInPictureParams {
        val v = m.pb.size; val r = if (v.height > 0) (v.width * v.pixelWidthHeightRatio / v.height).coerceIn(.45f, 2.3f) else 16 / 9f
        return PictureInPictureParams.Builder().setAspectRatio(Rational((r * 1000).toInt(), 1000)).setSourceRectHint(m.videoAt?.takeIf { !it.isEmpty }).apply { if (Build.VERSION.SDK_INT >= 31) { setAutoEnterEnabled(sounding && floats); setSeamlessResizeEnabled(true) } }.build()
    }
    override fun onUserLeaveHint() { super.onUserLeaveHint(); if (Build.VERSION.SDK_INT < 31 && sounding && floats) runCatching { enterPictureInPictureMode(pip()) } }
    override fun onPictureInPictureModeChanged(on: Boolean, c: Configuration) { super.onPictureInPictureModeChanged(on, c); m.pipMode = on; if (on) m.sheet = null }
    private var clock: kotlinx.coroutines.Job? = null
    private val net = object : android.net.ConnectivityManager.NetworkCallback() { override fun onAvailable(n: android.net.Network) { runOnUiThread { m.pb.online() } } }
    override fun onStart() { super.onStart(); runCatching { getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(net) }; m.pb.unpark(); m.sync.wake(); clock = m.scope.launch { while (true) { delay(300_000); m.auto() } } }
    override fun onStop() { super.onStop(); runCatching { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(net) }; clock?.cancel(); m.pb.park(); m.sync.rest() }
    override fun onDestroy() { super.onDestroy(); if (isFinishing) { m.full = false; m.pb.release() } }
}
