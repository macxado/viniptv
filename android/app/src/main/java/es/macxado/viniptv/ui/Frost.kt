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

/* Fondo desenfocado de los menús de la tele en los temas translúcidos; en los lisos solo se oscurece. Una foto pequeña de la pantalla, con el fotograma del vídeo, desenfocada en tres grados y estirada:
   vale desde Android 8 y también para el vídeo, que va en otro plano y no admite el desenfoque del sistema. */

/** Fondo de un menú: [img] son fotos cada vez más desenfocadas (vacío si no se pudo o el tema es liso) y [k] cuánto se ha enfocado ya el menú, de 0 a 1. */
class Frost { internal var img by mutableStateOf(emptyList<ImageBitmap>()); internal var ready by mutableStateOf(false); internal var anim: State<Float> = mutableFloatStateOf(0f); val k get() = anim.value }

/** Hace la foto al activarse y la conserva mientras se desvanece. El fondo no se mueve hasta tenerla: así oscurecer y desenfocar son un solo gesto. */
@Composable fun rememberFrost(on: Boolean): Frost {
    val shot = rememberShot(); val glass = brand.glass && brand.blur; val f = remember { Frost() }
    LaunchedEffect(on) {
        if (on) { if (!f.ready || f.k < .05f) { f.ready = false; f.img = (if (glass) withTimeoutOrNull(2500) { shot() } else null).orEmpty(); f.ready = true } }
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
