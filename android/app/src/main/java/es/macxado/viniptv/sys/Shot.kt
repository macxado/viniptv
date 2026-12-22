package es.macxado.viniptv.sys

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import es.macxado.viniptv.ui.soften
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Foto pequeña de la ventana, con el fotograma del vídeo, desenfocada. */
@Composable fun rememberShot(): suspend () -> ImageBitmap? { val win = LocalActivity.current?.window; return { win?.let { shoot(it) } } }

private const val W = 320
private suspend fun copy(ask: (Bitmap, PixelCopy.OnPixelCopyFinishedListener, Handler) -> Unit, w: Int, h: Int): Bitmap? {
    val b = Bitmap.createBitmap(w.coerceAtLeast(2), h.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { c -> try { ask(b, { r -> if (c.isActive) c.resume(b.takeIf { r == PixelCopy.SUCCESS }) }, Handler(Looper.getMainLooper())) } catch (_: Exception) { if (c.isActive) c.resume(null) } }
}
private fun video(v: View): SurfaceView? = if (v is SurfaceView) v.takeIf { it.isShown && it.holder.surface.isValid && it.width > 0 } else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { video(g.getChildAt(it)) } }

private suspend fun shoot(win: Window): ImageBitmap? {
    val root = win.decorView; if (root.width <= 0 || root.height <= 0) return null
    val k = W.toFloat() / root.width; val h = (root.height * k).toInt()
    val ui = copy({ b, l, t -> PixelCopy.request(win, b, l, t) }, W, h) ?: return null
    val sv = video(root); val at = IntArray(2).also { sv?.getLocationInWindow(it) }
    // En algunas cajas el fotograma del vídeo tarda: sin él, su hueco queda en negro bajo el velo.
    val film = sv?.let { s -> withTimeoutOrNull(180) { copy({ b, l, t -> PixelCopy.request(s, b, l, t) }, (s.width * k).toInt(), (s.height * k).toInt()) } }
    return withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888); Canvas(out).apply {
            drawColor(android.graphics.Color.BLACK); drawBitmap(ui, 0f, 0f, null)
            if (film != null) { val x = (at[0] * k).toInt(); val y = (at[1] * k).toInt(); drawBitmap(film, null, Rect(x, y, x + film.width, y + film.height), null) }
        }
        val px = IntArray(W * h); out.getPixels(px, 0, W, 0, 0, W, h)
        soften(px, W, h, 2); Bitmap.createBitmap(px, W, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}
