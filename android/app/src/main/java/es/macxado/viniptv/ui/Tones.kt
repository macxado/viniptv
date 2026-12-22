package es.macxado.viniptv.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.*

/** Color en CIE LCh: el tono 0-100 fija el contraste y el matiz lo pone quien elige. Las mismas cuentas están en app/js/look.js. */
object Tones {
    private const val XN = .95047; private const val ZN = 1.08883
    private fun lin(c: Double) = if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4)
    private fun gam(c: Double) = if (c <= .0031308) c * 12.92 else 1.055 * c.pow(1 / 2.4) - .055
    private fun f(t: Double) = if (t > .008856) cbrt(t) else 7.787 * t + 16 / 116.0
    private fun inv(t: Double) = if (t * t * t > .008856) t * t * t else (t - 16 / 116.0) / 7.787
    /** tono, croma y matiz */
    fun of(c: Color): DoubleArray {
        val r = lin(c.red.toDouble()); val g = lin(c.green.toDouble()); val b = lin(c.blue.toDouble())
        val x = f((.4124564 * r + .3575761 * g + .1804375 * b) / XN); val y = f(.2126729 * r + .7151522 * g + .072175 * b); val z = f((.0193339 * r + .119192 * g + .9503041 * b) / ZN)
        val a = 500 * (x - y); val bb = 200 * (y - z); return doubleArrayOf(116 * y - 16, hypot(a, bb), (Math.toDegrees(atan2(bb, a)) + 360) % 360)
    }
    private fun rgb(l: Double, c: Double, h: Double): DoubleArray {
        val y = (l + 16) / 116; val x = XN * inv(y + c * cos(Math.toRadians(h)) / 500); val z = ZN * inv(y - c * sin(Math.toRadians(h)) / 200); val yy = inv(y)
        return doubleArrayOf(3.2404542 * x - 1.5371385 * yy - .4985314 * z, -.969266 * x + 1.8760108 * yy + .041556 * z, .0556434 * x - .2040259 * yy + 1.0572252 * z)
    }
    /** El color con ese tono exacto y el mayor croma, hasta [c], que cabe en pantalla. */
    fun color(l: Double, c: Double, h: Double): Color {
        if (l <= 0) return Color.Black; if (l >= 100) return Color.White
        fun ok(v: DoubleArray) = v.all { it in -.0005..1.0005 }
        var lo = 0.0; var hi = c; var best = rgb(l, c, h); if (!ok(best)) { best = rgb(l, 0.0, h); repeat(16) { val m = (lo + hi) / 2; val v = rgb(l, m, h); if (ok(v)) { best = v; lo = m } else hi = m } }
        return Color(gam(best[0].coerceIn(0.0, 1.0)).toFloat(), gam(best[1].coerceIn(0.0, 1.0)).toFloat(), gam(best[2].coerceIn(0.0, 1.0)).toFloat())
    }
    fun hex(c: Color) = "#%06x".format((((c.red * 255).roundToInt() shl 16) or ((c.green * 255).roundToInt() shl 8) or (c.blue * 255).roundToInt()))
    fun parse(s: String): Color? = if (Regex("#[0-9a-fA-F]{6}").matches(s)) Color(0xFF000000 or s.drop(1).toLong(16)) else null
    /** Contraste WCAG entre dos colores opacos. */
    fun contrast(a: Color, b: Color): Double {
        fun y(c: Color) = .2126729 * lin(c.red.toDouble()) + .7151522 * lin(c.green.toDouble()) + .072175 * lin(c.blue.toDouble())
        val p = y(a) + .05; val q = y(b) + .05; return max(p, q) / min(p, q) }
}
