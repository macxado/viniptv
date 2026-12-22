package es.macxado.viniptv.ui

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/* Fondo desenfocado de los menús de la tele en los temas translúcidos; en los lisos solo se oscurece. Una foto pequeña de la pantalla, con el fotograma del vídeo, desenfocada en tres grados y estirada:
   vale desde Android 8 y también para el vídeo, que va en otro plano y no admite el desenfoque del sistema. */

/** Fondo de un menú: [img] son fotos cada vez más desenfocadas (vacío si no se pudo o el tema es liso) y [k] cuánto se ha enfocado ya el menú, de 0 a 1. */
class Frost { internal var img by mutableStateOf(emptyList<ImageBitmap>()); internal var ready by mutableStateOf(false); internal var anim: State<Float> = mutableFloatStateOf(0f); val k get() = anim.value }

/** Hace la foto al activarse y la conserva mientras se desvanece. El fondo no se mueve hasta tenerla: así oscurecer y desenfocar son un solo gesto. */
@Composable fun rememberFrost(on: Boolean): Frost {
    val win = LocalActivity.current?.window; val glass = brand.glass && brand.blur; val f = remember { Frost() }
    LaunchedEffect(on) {
        if (on) { if (!f.ready || f.k < .05f) { f.ready = false; f.img = win?.takeIf { glass }?.let { withTimeoutOrNull(2500) { shoot(it) } }.orEmpty(); f.ready = true } }
        else if (f.ready) { delay(1100); f.ready = false; f.img = emptyList() }
    }
    f.anim = animateFloatAsState(if (on && f.ready) 1f else 0f, spring(1f, if (brand.calm) 1500f else if (on) 55f else 120f), label = "fondo")
    return f
}
/** El desenfoque crece poco a poco: cada foto se funde sobre la anterior, más nítida, a la vez que se oscurece. */
@Composable fun FrostLayer(f: Frost) {
    val dark = brand.dark; val bg = color.background
    Canvas(Modifier.fillMaxSize()) {
        val k = f.k; if (k < .004f) return@Canvas; val all = IntSize(size.width.toInt(), size.height.toInt())
        f.img.forEachIndexed { i, b -> val a = ((k - i * .27f) / .42f).coerceIn(0f, 1f); if (a > 0f) drawImage(b, dstSize = all, alpha = a, filterQuality = FilterQuality.Low) }
        drawRect(bg.copy(alpha = k * if (f.img.isEmpty()) .72f else if (dark) .46f else .4f))
    }
}

private const val W = 240
private suspend fun copy(ask: (Bitmap, PixelCopy.OnPixelCopyFinishedListener, Handler) -> Unit, w: Int, h: Int): Bitmap? {
    val b = Bitmap.createBitmap(w.coerceAtLeast(2), h.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { c -> try { ask(b, { r -> if (c.isActive) c.resume(b.takeIf { r == PixelCopy.SUCCESS }) }, Handler(Looper.getMainLooper())) } catch (_: Exception) { if (c.isActive) c.resume(null) } }
}
private fun video(v: View): SurfaceView? = if (v is SurfaceView) v.takeIf { it.isShown && it.holder.surface.isValid && it.width > 0 } else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { video(g.getChildAt(it)) } }

private suspend fun shoot(win: Window): List<ImageBitmap>? {
    val root = win.decorView; if (root.width <= 0 || root.height <= 0) return null
    val k = W.toFloat() / root.width; val h = (root.height * k).toInt()
    val ui = copy({ b, l, t -> PixelCopy.request(win, b, l, t) }, W, h) ?: return null
    val sv = video(root); val at = IntArray(2).also { sv?.getLocationInWindow(it) }
    val film = sv?.let { s -> copy({ b, l, t -> PixelCopy.request(s, b, l, t) }, (s.width * k).toInt(), (s.height * k).toInt()) }
    return withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888); Canvas(out).apply {
            drawColor(android.graphics.Color.BLACK); drawBitmap(ui, 0f, 0f, null)
            if (film != null) { val x = (at[0] * k).toInt(); val y = (at[1] * k).toInt(); drawBitmap(film, null, Rect(x, y, x + film.width, y + film.height), null) }
        }
        val px = IntArray(W * h); out.getPixels(px, 0, W, 0, 0, W, h)
        listOf(1, 2, 4).map { r -> val p = px.copyOf(); soften(p, W, h, r); Bitmap.createBitmap(p, W, h, Bitmap.Config.ARGB_8888).asImageBitmap() }
    }
}
/** Tres medias móviles por eje: casi igual que un desenfoque gaussiano y unos milisegundos a este tamaño. */
internal fun soften(px: IntArray, w: Int, h: Int, r: Int) {
    val tmp = IntArray(maxOf(w, h)); val n = 2 * r + 1
    fun line(start: Int, step: Int, len: Int) {
        for (i in 0 until len) tmp[i] = px[start + i * step]
        var a = 0; var b = 0; var c = 0
        for (i in -r..r) { val p = tmp[i.coerceIn(0, len - 1)]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }
        for (i in 0 until len) {
            px[start + i * step] = (255 shl 24) or (a / n shl 16) or (b / n shl 8) or (c / n)
            val o = tmp[(i - r).coerceAtLeast(0)]; val q = tmp[(i + r + 1).coerceAtMost(len - 1)]
            a += (q shr 16 and 255) - (o shr 16 and 255); b += (q shr 8 and 255) - (o shr 8 and 255); c += (q and 255) - (o and 255)
        }
    }
    repeat(3) { for (y in 0 until h) line(y * w, 1, w); for (x in 0 until w) line(x, w, h) }
}
