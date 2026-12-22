package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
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

/* Fondo desenfocado de los menús de la tele en los temas translúcidos; en los lisos solo se oscurece. Una foto pequeña de la pantalla, con el fotograma del vídeo, algo desenfocada y estirada:
   vale desde Android 8 y también para el vídeo, que va en otro plano y no admite el desenfoque del sistema. El menú no espera por ella: sale en el acto y el desenfoque aparece detrás. */

/** Fondo de un menú: [img] es la foto desenfocada (nula si aún no está, no se pudo o el tema es liso), [k] cuánto se ha oscurecido y [b] cuánto se ve la foto, de 0 a 1. */
class Frost { internal var img by mutableStateOf<ImageBitmap?>(null); internal var dim: State<Float> = mutableFloatStateOf(0f); internal var seen: State<Float> = mutableFloatStateOf(0f); val k get() = dim.value; val b get() = seen.value }

/** Hace la foto al activarse y la conserva mientras se desvanece. */
@Composable fun rememberFrost(on: Boolean): Frost {
    val shot = rememberShot(); val glass = brand.glass && brand.blur; val calm = brand.calm; val f = remember { Frost() }
    LaunchedEffect(on) { if (on) { if (f.b < .05f) f.img = null; if (glass && f.img == null) f.img = withTimeoutOrNull(600) { shot() } } else { delay(400); f.img = null } }
    f.dim = animateFloatAsState(if (on) 1f else 0f, spring(1f, if (calm) 4000f else 1400f), label = "fondo"); f.seen = animateFloatAsState(if (on && f.img != null) 1f else 0f, spring(1f, if (calm) 4000f else 1400f), label = "desenfoque")
    return f
}
@Composable fun FrostLayer(f: Frost) {
    val dark = brand.dark; val bg = color.background; val glass = brand.glass && brand.blur
    Canvas(Modifier.fillMaxSize()) {
        val k = f.k; val b = f.b; if (k < .004f && b < .004f) return@Canvas
        f.img?.let { if (b > .004f) drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt()), alpha = b, filterQuality = FilterQuality.Low) }
        drawRect(bg.copy(alpha = k * if (!glass) .72f else if (dark) .4f else .34f))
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
