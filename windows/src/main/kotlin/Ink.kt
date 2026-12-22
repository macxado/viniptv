package es.macxado.viniptv.sys

import coil3.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import es.macxado.viniptv.data.ink
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Aplica [ink] a los logos al cargarlos. [light]: van sobre un fondo claro. */
class Ink private constructor(private val light: Boolean) : Transformation() {
    companion object { val OnDark = Ink(false); val OnLight = Ink(true) }
    override val cacheKey = if (light) "tinta-clara-2" else "tinta-2"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (w * h > 1_500_000) return input
        val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val b = ByteBuffer.wrap(input.readPixels(info, w * 4) ?: return input).order(ByteOrder.LITTLE_ENDIAN); val px = IntArray(w * h); b.asIntBuffer().get(px)
        if (!ink(px, w, h, light)) return input
        val out = ByteBuffer.allocate(w * h * 4).order(ByteOrder.LITTLE_ENDIAN); out.asIntBuffer().put(px)
        return Bitmap().apply { allocPixels(info); installPixels(info, out.array(), w * 4); setImmutable() }
    }
}
