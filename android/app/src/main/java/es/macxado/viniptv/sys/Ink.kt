package es.macxado.viniptv.sys

import android.graphics.Bitmap
import coil3.size.Size
import coil3.transform.Transformation
import es.macxado.viniptv.data.ink

/** Aplica [ink] a los logos al cargarlos. */
object Ink : Transformation() {
    override val cacheKey = "tinta-1"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width; val h = input.height; if (w * h > 1_500_000) return input
        val px = IntArray(w * h); input.getPixels(px, 0, w, 0, 0, w, h)
        return if (ink(px, w, h)) Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888) else input
    }
}
