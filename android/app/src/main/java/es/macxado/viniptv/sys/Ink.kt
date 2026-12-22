package es.macxado.viniptv.sys

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import es.macxado.viniptv.data.ink

/** Aplica [ink] a los logos al cargarlos. [light]: van sobre un fondo claro. */
class Ink private constructor(private val light: Boolean) : Transformation() {
    companion object { val OnDark = Ink(false); val OnLight = Ink(true) }
    override val cacheKey = if (light) "tinta-clara-2" else "tinta-2"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (w * h > 1_500_000) return input
        val px = IntArray(w * h); input.getPixels(px, 0, w, 0, 0, w, h)
        return if (ink(px, w, h, light)) Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888) else input
    }
}
