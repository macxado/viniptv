package es.macxado.viniptv.sys

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.*

/** Vídeo real. En la vista previa va en TextureView para poder recortar esquinas; a pantalla completa, en SurfaceView. */
@Composable fun VideoBox(m: AppModel, modifier: Modifier, full: Boolean) = BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
    val p = m.pb.player ?: return@BoxWithConstraints; val v = m.pb.size; val mode = if (full && !m.pipMode) m.pb.aspect ?: m.store.settings.aspect else "fit"
    val ar = if (v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 16 / 9f; val box = maxWidth / maxHeight
    val byWidth = if (mode == "zoom") ar < box else ar > box
    val s = when { mode == "fill" -> Modifier.fillMaxSize(); byWidth -> Modifier.requiredSize(maxWidth, maxWidth / ar); else -> Modifier.requiredSize(maxHeight * ar, maxHeight) }
    val sv = full || LocalTv.current       // en la tele, siempre SurfaceView: una sola superficie para vista previa y pantalla completa
    key(sv) { PlayerSurface(p, s.onGloballyPositioned { if (!m.pipMode) { val b = it.boundsInWindow(); m.videoAt = androidx.compose.ui.unit.IntRect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt()) } }, if (sv) SURFACE_TYPE_SURFACE_VIEW else SURFACE_TYPE_TEXTURE_VIEW) }
    if (!m.pb.shown) Box(Modifier.fillMaxSize().background(Color.Black))
    if (m.pb.subsOn) { val cues = m.pb.cues.cues; val k = m.store.settings.subSize; AndroidView({ SubtitleView(it).apply { setUserDefaultStyle() } }, Modifier.fillMaxSize(), update = { if (k > 0) it.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * k / 100f) else it.setUserDefaultTextSize(); it.setCues(cues) }) }
}

/** Volumen y brillo del aparato, de 0 a 1. */
class Dials(private val am: AudioManager?, private val act: Activity?) {
    var volume: Float get() = am?.let { it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / it.getStreamMaxVolume(AudioManager.STREAM_MUSIC) } ?: 0f
        set(v) { am?.setStreamVolume(AudioManager.STREAM_MUSIC, (v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC) + .5f).toInt(), 0) }
    var light: Float get() = act?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: .5f
        set(v) { act?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = v.coerceAtLeast(.02f) } } }
}
@Composable fun rememberDials(): Dials { val ctx = LocalContext.current; return remember(ctx) { Dials(ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager, ctx as? Activity) } }
