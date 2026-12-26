package es.macxado.viniptv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/* Muestras de los ajustes: enseñan cómo queda cada opción antes de elegirla. Todo lo que sale en ellas es el logo de la app y formas simples, con los colores del tema en uso. */

// Los mismos trazos que `logo_icon.xml` y `logo_wordmark.xml`. Aquí van como trazo porque un mismo dibujo los pinta a varios tamaños.
private val MARK by lazy { PathParser().parsePathString("M0 31.4A31.4 31.4 0 0 1 47.17 4.25L224.37 107.2A31.4 31.4 0 0 1 224.37 161.5L47.17 264.45A31.4 31.4 0 0 1 0 237.3ZM33 94.9L71.8 158.6L110.6 94.9ZM131.6 94.9L82.7 174.9L103.2 208.1L171 94.9Z").toPath() }
private val WORD by lazy { PathParser().parsePathString("M312.4 74.8L335.9 74.8L381.9 163.2L427.9 74.8L451.4 74.8L389 195.15L374.8 195.15ZM494.4 74.8L516 74.8L516 195.15L494.4 195.15ZM574.4 74.8L590.2 74.8L672.2 157.4L672.2 74.8L693.5 74.8L693.5 195.15L680.6 195.15L595.5 109.6L595.5 195.15L574.4 195.15ZM751.9 74.8L773.5 74.8L773.5 195.15L751.9 195.15ZM831.5 74.8L901.9 74.8A38.1 38.1 0 0 1 901.9 151L852.6 151L852.6 195.15L831.5 195.15ZM852.6 92.7L852.6 133.6L898.8 133.6A20.45 20.45 0 0 0 898.8 92.7ZM972.1 74.8L1080.4 74.8L1080.4 92.65L1037.1 92.65L1037.1 195.15L1016 195.15L1016 92.65L972.1 92.65ZM1107.8 74.8L1131.3 74.8L1177.3 163.2L1223.3 74.8L1246.8 74.8L1184.4 195.15L1170.2 195.15Z").toPath() }

/** Colores de una pantalla de la app en miniatura. */
private class Inks(val paper: Color, val ink: Color, val mark: Color)
private val DARK = Inks(Color(0xFF0F0E0C), Color(0xFFEFE9DF), Color(0xFFC8A46A)); private val LIGHT = Inks(Color(0xFFF5F0E8), Color(0xFF26211A), Color(0xFF7D5A1E))

/** Dibuja en un lienzo de 160 por 90, sea cual sea su tamaño real. */
private class Pen(val d: DrawScope, val c: Inks, val tm: TextMeasurer, val font: TextStyle) { val k = d.size.width / 160
    // Un vídeo es oscuro también en el modo claro: su logo se aclara para que se vea.
    val lit = if (c.mark.luminance() < .3f) lerp(c.mark, Color.White, .45f) else c.mark
    fun box(x: Float, y: Float, w: Float, h: Float, a: Float = .16f, r: Float = 3f, ink: Color = c.ink) = d.drawRoundRect(ink.copy(alpha = a), Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k))
    fun edge(x: Float, y: Float, w: Float, h: Float, r: Float, ink: Color = c.mark, t: Float = 1.4f) = d.drawRoundRect(ink, Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k), Stroke(t * k))
    fun dot(x: Float, y: Float, r: Float, ink: Color) = d.drawCircle(ink, r * k, Offset(x * k, y * k))
    fun cut(x: Float, y: Float, w: Float, h: Float, r: Float, block: () -> Unit) = d.clipPath(Path().apply { addRoundRect(RoundRect(Rect(Offset(x * k, y * k), Size(w * k, h * k)), CornerRadius(r * k))) }) { block() }
    fun logo(x: Float, y: Float, h: Float, ink: Color = lit, wide: Float = 1f) { val s = h * k / 268.7f; d.withTransform({ translate(x * k, y * k); scale(s * wide, s, Offset.Zero); translate(-113f, -134.35f) }) { drawPath(MARK, ink) } }
    fun full(x: Float, y: Float, h: Float) { val s = h * k / 268.7f; d.withTransform({ translate(x * k, y * k); scale(s, s, Offset.Zero) }) { drawPath(MARK, c.mark); drawPath(WORD, c.ink) } }
    fun text(s: String, x: Float, y: Float, size: Float, at: Float = 0f, ink: Color = c.ink, bold: Boolean = true) { val l = tm.measure(s, with(d) { font.copy(fontSize = (size * k).toSp(), lineHeight = (size * k * 1.2f).toSp(), fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Medium) }, maxLines = 1, softWrap = false)
        d.drawText(l, ink, Offset(x * k - l.size.width * at, y * k - l.firstBaseline)) }
    /** Un plano de vídeo: el logo sobre un fondo oscuro de su mismo color. */
    fun scene(x: Float = 0f, y: Float = 0f, w: Float = 160f, h: Float = 90f, r: Float = 0f, logo: Float = 0f, lx: Float = x + w / 2, ly: Float = y + h / 2, wide: Float = 1f) { fun tone(f: Float) = lerp(Color(0xFF0B0A09), lit, f)
        d.drawRoundRect(Brush.radialGradient(0f to tone(.5f), .55f to tone(.26f), 1f to tone(.13f), center = Offset((x + w / 2) * k, (y + h * .46f) * k), radius = w * .62f * k), Offset(x * k, y * k), Size(w * k, h * k), CornerRadius(r * k)); if (logo > 0) logo(lx, ly, logo, lit, wide) }
    fun page() = box(0f, 0f, 160f, 90f, 1f, 0f, c.paper)
    fun rows(y: Float, n: Int, h: Float = 11f, x: Float = 8f) { for (i in 0 until n) { val t = y + i * (h + 4); box(x, t, h, h, .4f); box(x + h + 5, t + 2, floatArrayOf(62f, 48f, 70f, 54f)[i % 4], 3f, .45f, 1.5f); box(x + h + 5, t + 7, floatArrayOf(40f, 58f, 36f, 44f)[i % 4], 2.5f, .2f, 1.2f) } }

    fun match(mid: String, size: Float) { scene(); val ink = Color.White; dot(34f, 40f, 15f, Color(0xFFEFE9DF)); dot(126f, 40f, 15f, Color(0xFF7F9A8C)); logo(34f, 40f, 13f, Color(0xFF5B4526)); logo(126f, 40f, 13f, Color(0xFF1F2A24)); box(20f, 64f, 28f, 4f, .6f, 2f, ink); box(112f, 64f, 28f, 4f, .6f, 2f, ink)
        text(mid, 80f, 46f, size, .5f, ink); text("67'", 80f, 59f, 8f, .5f, ink.copy(alpha = .75f), false) }
    fun apps(n: Int = 3) { box(0f, 0f, 160f, 90f, 1f, 0f, Color(0xFF26303A)); for (j in 0 until n) for (i in 0 until 4) box(17f + i * 36, 10f + j * 25, 18f, 18f, .3f, 6f, Color.White) }
    fun episode(x: Float, n: Int, now: Boolean, a: Float) { scene(x, 22f, 62f, 36f, 5f, 20f); if (a < 1) box(x, 22f, 62f, 36f, 1 - a, 5f, c.paper); text("Episodio $n", x + 31, 72f, 8.5f, .5f, c.ink.copy(alpha = if (now) 1f else .6f)); if (now) edge(x - 2.5f, 19.5f, 67f, 41f, 7f) }
    fun remote(x: Float = 0f, y: Float = 0f, f: Float = 1f) { fun b(a: Float, b: Float, w: Float, h: Float, o: Float, r: Float) = box(x + a * f, y + b * f, w * f, h * f, o, r * f)
        box(x, y, 160 * f, 90 * f, 1f, 6 * f, c.paper); b(0f, 0f, 20f, 90f, .07f, 0f); logo(x + 10 * f, y + 12 * f, 10 * f, c.mark); for (i in 0 until 4) b(6f, 26f + i * 14, 8f, 6f, .45f, 2f)
        scene(x + 28 * f, y + 8 * f, 60 * f, 34 * f, 4 * f, 16 * f); b(96f, 12f, 46f, 4f, .7f, 2f); b(96f, 20f, 34f, 3f, .3f, 1.5f); b(28f, 50f, 124f, 13f, .12f, 4f); box(x + 28 * f, y + 67 * f, 124 * f, 13 * f, .28f, 4 * f, c.mark); edge(x + 28 * f, y + 67 * f, 124 * f, 13 * f, 4 * f, t = 1.2f) }
    fun touch(x: Float = 55f, y: Float = 5f, f: Float = 1f) { fun b(a: Float, b: Float, w: Float, h: Float, o: Float, r: Float) = box(x + a * f, y + b * f, w * f, h * f, o, r * f)
        box(x, y, 50 * f, 80 * f, 1f, 7 * f, c.paper); edge(x, y, 50 * f, 80 * f, 7 * f, c.ink.copy(alpha = .4f), 1f); full(x + 6 * f, y + 7 * f, 5.5f * f); for (i in 0 until 4) { b(5f, 18f + i * 12.5f, 40f, 10f, .14f, 3f); b(8f, 21f + i * 12.5f, 5f, 4f, .5f, 1f) }; for (i in 0 until 4) b(8f + i * 9.5f, 71f, 5.5f, 4.5f, .6f, 2f) }
    fun mode() { page(); logo(16f, 16f, 14f, c.mark); box(28f, 13f, 44f, 6f, .8f); for (i in 0 until 3) { val y = 30f + i * 19; box(8f, y, 144f, 15f, .1f, 4f); box(13f, y + 4, 8f, 7f, .5f, 2f); box(27f, y + 6, floatArrayOf(60f, 44f, 70f)[i], 3f, .6f, 1.5f) } }
    fun other(o: Inks) = Pen(d, o, tm, font)
}

/** La muestra [kind]: el nombre del ajuste y, si es un interruptor, 1 o 0. */
@Composable internal fun Sample(kind: String, modifier: Modifier = Modifier) { val tm = rememberTextMeasurer(); val font = type.bodyMedium; val c = Inks(color.background, color.onBackground, brand.mark)
    Canvas(modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(8.dp))) { Pen(this, c, tm, font).run { when (kind) {
        // Una película panorámica en una pantalla normal: con franjas, recortada por los lados o estirada a lo alto.
        "fit" -> { box(0f, 0f, 160f, 90f, 1f, 0f, Color.Black); scene(0f, 11.5f, 160f, 67f, logo = 54f) }
        "zoom" -> scene(-27.5f, 0f, 215f, 90f, logo = 72.5f)
        "fill" -> scene(logo = 72.5f, wide = .745f)
        "home0" -> { page(); full(8f, 7f, 8f); rows(22f, 4) }
        "home1" -> { page(); full(8f, 7f, 8f); scene(8f, 20f, 144f, 36f, 5f, 24f, 118f); box(14f, 31f, 46f, 4f, .85f, 2f, Color.White); box(14f, 39f, 30f, 3f, .45f, 1.5f, Color.White); for (i in 0 until 4) box(8f + i * 37, 62f, 33f, 20f, .18f, 4f) }
        "score0" -> match("2–1", 22f)
        "score1" -> match("20:45", 17f)
        "clock0" -> { scene(logo = 26f, lx = 28f, ly = 62f); text("21:30", 148f, 30f, 24f, 1f, Color.White) }
        "clock1" -> { scene(logo = 26f, lx = 28f, ly = 62f); text("9:30", 148f, 30f, 24f, 1f, Color.White); text("p. m.", 148f, 43f, 10f, 1f, Color.White.copy(alpha = .75f), false) }
        "name0", "name1" -> { page(); full(12f, 14f, 17f); if (kind == "name1") text("Casa", 33f, 42f, 10.5f, ink = c.ink.copy(alpha = .75f), bold = false); box(12f, 54f, 136f, 12f, .14f, 4f); box(12f, 71f, 136f, 12f, .14f, 4f) }
        "bar0" -> { page(); text("21:30", 9f, 13f, 8.5f); box(124f, 6f, 5f, 6f, .8f, 1f); box(132f, 6f, 6f, 6f, .8f, 1f); box(141f, 6f, 11f, 6f, .8f, 2f); full(8f, 21f, 10f); rows(40f, 3, 12f) }
        "bar1" -> { page(); full(8f, 9f, 10f); rows(28f, 4, 12f) }
        // El desenfoque se imita con copias muy tenues alrededor: el de verdad no está en todos los dispositivos.
        "blur0", "blur1" -> { val on = kind == "blur1"; val w = Color.White; scene(logo = 58f); box(8f, 8f, 40f, 9f, .7f, 4f, w); box(112f, 8f, 40f, 9f, .5f, 4f, w)
            cut(14f, 34f, 132f, 70f, 9f) { if (on) { scene(); for (q in 1..4) for (i in 0 until 12) { val a = i * PI / 6 + q; logo(80f + (cos(a) * q * 3.4).toFloat(), 45f + (sin(a) * q * 3.4).toFloat(), 58f, lit.copy(alpha = .035f)) } }; box(14f, 34f, 132f, 70f, if (on) .4f else .82f, 0f, Color(0xFF14110E)) }
            box(24f, 42f, 48f, 5f, .85f, 2.5f, w); box(24f, 54f, 112f, 11f, .2f, 4f, w); box(24f, 70f, 112f, 11f, .2f, 4f, w) }
        "dark" -> other(DARK).mode()
        "light" -> other(LIGHT).mode()
        "auto" -> { other(LIGHT).mode(); clipPath(Path().apply { moveTo(0f, 0f); lineTo(95 * k, 0f); lineTo(65 * k, size.height); lineTo(0f, size.height); close() }) { other(DARK).mode() } }
        "remote" -> remote()
        "touch" -> { box(0f, 0f, 160f, 90f, .1f, 0f); touch() }
        "desk" -> { page(); box(0f, 0f, 44f, 90f, .07f, 0f); full(6f, 8f, 6f); for (i in 0 until 4) { box(7f, 24f + i * 13, 6f, 6f, .45f, 2f); box(17f, 25.5f + i * 13, 20f, 3f, .4f, 1.5f) }; scene(52f, 8f, 100f, 34f, 5f, 18f); for (i in 0 until 6) box(52f + i % 3 * 34.3f, 48f + i / 3 * 19, 31.4f, 16f, .16f, 3f) }
        "either" -> { box(0f, 0f, 160f, 90f, .1f, 0f); remote(10f, 18f, .6f); touch(116f, 18f, .68f) }
        "pip0" -> apps()
        "pip1" -> { apps(); box(74f, 42f, 80f, 44f, .5f, 7f, Color.Black); scene(76f, 44f, 76f, 40f, 6f, 20f) }
        "next0" -> { page(); episode(10f, 1, true, 1f); episode(88f, 2, false, .35f) }
        "next1" -> { page(); episode(10f, 1, false, .55f); episode(88f, 2, true, 1f); drawPath(Path().apply { moveTo(77 * k, 35 * k); lineTo(83 * k, 40 * k); lineTo(77 * k, 45 * k); close() }, c.ink) }
        "row0", "row1" -> { box(0f, 0f, 160f, 90f, 1f, 0f, Color(0xFF26303A)); val w = Color.White; for (i in 0 until 5) box(10f + i * 29, 12f, 24f, 14f, .3f, 4f, w)
            if (kind == "row1") { text("Continuar viendo", 10f, 42f, 8f, ink = w); for (i in 0 until 3) { scene(10f + i * 49, 48f, 44f, 25f, 4f, 12f); box(10f + i * 49, 77f, 44f, 2.5f, .25f, 1.2f, w); box(10f + i * 49, 77f, floatArrayOf(30f, 14f, 22f)[i], 2.5f, 1f, 1.2f, lit) } } else for (i in 0 until 3) box(10f + i * 49, 40f, 44f, 25f, .16f, 4f, w) }
        "who0" -> { page(); full(8f, 7f, 8f); rows(22f, 4) }
        "who1" -> { page(); full(56f, 13f, 10f); listOf(0xFF8F5A48, 0xFF5F7360, 0xFF4D6475).forEachIndexed { i, x -> dot(42f + i * 38, 50f, 13f, Color(x)); text("ABC"[i].toString(), 42f + i * 38, 54.5f, 13f, .5f, Color.White); box(32f + i * 38, 70f, 20f, 3.5f, .5f, 1.7f) } }
        "last0" -> { page(); full(8f, 7f, 8f); rows(22f, 4) }
        "last1" -> { scene(logo = 44f, ly = 38f); box(10f, 70f, 44f, 4f, .85f, 2f, Color.White); box(10f, 79f, 140f, 2.5f, .3f, 1.2f, Color.White); box(10f, 79f, 84f, 2.5f, 1f, 1.2f, lit) }
    } } }
}
/** El plano con dos líneas de diálogo, en la misma proporción que a pantalla completa. */
@Composable internal fun SubDemo(k: Int, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(if (LocalTv.current) 14.dp else 20.dp)), Alignment.BottomCenter) { val tm = rememberTextMeasurer(); val font = type.bodyMedium; val c = Inks(color.background, color.onBackground, brand.mark)
    Canvas(Modifier.matchParentSize()) { Pen(this, c, tm, font).scene(logo = 43f, ly = 38f) }
    Text("—¿Has oído eso?\n—Viene del faro.", Modifier.padding(bottom = maxHeight * .06f), Color.White, textAlign = TextAlign.Center, style = subStyle(maxWidth, maxHeight, k)) }
