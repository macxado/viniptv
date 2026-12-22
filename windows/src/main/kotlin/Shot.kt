package es.macxado.viniptv.sys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import es.macxado.viniptv.ui.soften
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Lo que hay dibujado en la ventana, vídeo incluido. Lo rellena Main en la interfaz de tele. */
val LocalShot = staticCompositionLocalOf<GraphicsLayer?> { null }
private const val W = 240
/** Foto pequeña de la ventana en tres grados de desenfoque. */
@Composable fun rememberShot(): suspend () -> List<ImageBitmap>? { val l = LocalShot.current; return { l?.takeIf { it.size.width > 0 }?.let { shoot(it.toImageBitmap()) } } }
private suspend fun shoot(b: ImageBitmap): List<ImageBitmap> = withContext(Dispatchers.Default) {
    val h = (b.height * W / b.width).coerceAtLeast(2); val info = ImageInfo(W, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
    val small = Bitmap().apply { allocPixels(info) }; org.jetbrains.skia.Canvas(small).drawImageRect(Image.makeFromBitmap(b.asSkiaBitmap()), Rect.makeWH(b.width.toFloat(), b.height.toFloat()), Rect.makeWH(W.toFloat(), h.toFloat()), SamplingMode.LINEAR, null, true)
    val px = IntArray(W * h); ByteBuffer.wrap(small.readPixels(info, W * 4)!!).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(px)
    listOf(1, 2, 4).map { r -> val p = px.copyOf(); soften(p, W, h, r); val o = ByteBuffer.allocate(W * h * 4).order(ByteOrder.LITTLE_ENDIAN); o.asIntBuffer().put(p); Bitmap().apply { allocPixels(info); installPixels(info, o.array(), W * 4); setImmutable() }.asComposeImageBitmap() }
}
