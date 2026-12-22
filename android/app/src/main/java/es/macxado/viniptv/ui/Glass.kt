package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.max

/* Tema Cristal, con la misma receta que Media Hub: brillos suaves de fondo, tarjetas translúcidas que los dejan pasar y,
   en lo que flota (menús, barra, paneles), desenfoque real de lo que hay debajo. El desenfoque pide Android 12 y animaciones completas;
   sin eso, las mismas piezas llevan un tinte denso. Nunca desenfoca el vídeo a pantalla completa: va en otro plano. */

val LocalHaze = staticCompositionLocalOf<HazeState?> { null }
@Composable fun rememberHaze(): HazeState = rememberHazeState(blurEnabled = canBlur())
/** Marca lo que se verá desenfocado bajo las piezas flotantes. Debe incluir el fondo ([page]): si no, los brillos se pierden y la pieza sale casi negra. */
@Composable fun Modifier.behind(h: HazeState): Modifier = if (brand.glass && !PC) hazeSource(h) else this

private fun DrawScope.backdrop(base: Color, glows: List<Color>) {
    drawRect(base); if (glows.isEmpty()) return; val m = max(size.width, size.height)
    listOf(Triple(.02f, .02f, .78f), Triple(1f, .42f, .66f), Triple(.18f, 1.02f, .7f)).forEachIndexed { i, (x, y, r) -> val c = Offset(x * size.width, y * size.height); drawRect(Brush.radialGradient(0f to glows[i], .45f to glows[i].copy(alpha = glows[i].alpha * .42f), 1f to glows[i].copy(alpha = 0f), center = c, radius = r * m)) }
}
/** El trozo del fondo que cae en este hueco de una pantalla de [w] x [h] píxeles, para tapar sin que se note. */
fun DrawScope.backdropAt(x: Float, y: Float, w: Float, h: Float, base: Color, glows: List<Color>) = inset(-x, -y, -(w - x - size.width), -(h - y - size.height)) { backdrop(base, glows) }
/** Fondo opaco de una pantalla completa. */
@Composable fun Modifier.page(): Modifier { val b = brand; val base = color.background; return drawBehind { backdrop(base, b.glows) } }

/** Canto de cristal: más luz arriba a la izquierda, como en el borde de un vaso. */
@Composable fun edge(): BorderStroke { val d = brand.dark; val w = Color.White; return BorderStroke(1.dp, Brush.linearGradient(listOf(w.copy(alpha = if (d) .42f else .95f), w.copy(alpha = if (d) .07f else .35f), w.copy(alpha = if (d) .2f else .7f)))) }

/** Pieza flotante. En el ordenador, sin desenfoque: Haze 1.7.2 no va con su versión de Compose y cerraba la app. [clear] es casi transparente; [dense] es para lo que puede tener vídeo debajo. En los temas lisos es un relleno opaco con filete. */
@Composable fun Modifier.float(shape: Shape, state: HazeState? = LocalHaze.current, clear: Boolean = false, dense: Boolean = false, rest: Color = brand.sheet): Modifier {
    val b = brand; if (!b.glass) return clip(shape).background(rest).border(1.dp, color.outlineVariant.copy(alpha = .6f), shape)
    val s = b.sheet; val a = if (dense) .78f else if (clear) (if (b.dark) .29f else .38f) else if (b.dark) .56f else .66f
    val m = clip(shape); return (if (state == null || PC) m.background(s.copy(alpha = if (dense) .84f else .94f))
        else m.hazeEffect(state, HazeStyle(color.background, listOf(HazeTint(s.copy(alpha = a))), if (clear) 20.dp else 32.dp, .04f, HazeTint(s.copy(alpha = .94f))))).border(edge(), shape)
}
/** Panel de un menú de la tele. En los temas translúcidos, cristal: [a] es su opacidad, menor si detrás hay un fondo ya desenfocado por [FrostLayer]. En los lisos, opaco. */
@Composable fun Modifier.pane(shape: Shape, a: () -> Float): Modifier {
    val b = brand; if (!b.glass) return clip(shape).background(b.sheet).border(1.dp, color.outlineVariant.copy(alpha = .6f), shape)
    val top = lerp(b.sheet, Color.White, if (b.dark) .14f else .5f); val fill = Brush.verticalGradient(0f to top, .38f to b.sheet, 1f to lerp(b.sheet, top, .5f))
    return clip(shape).drawBehind { drawRect(fill, alpha = a()) }.border(edge(), shape)
}
/** Denso al abrirse y algo más transparente cuando lo de detrás ya está desenfocado. */
@Composable fun paneOver(f: Frost): () -> Float { val end = if (brand.dark) .7f else .72f; return { .95f + (end - .95f) * f.b } }
/** Dentro de un [pane] translúcido: el foco es una pieza de cristal y el texto conserva su color. */
val LocalPane = staticCompositionLocalOf { false }
@Composable fun InPane(content: @Composable () -> Unit) = CompositionLocalProvider(LocalPane provides brand.glass, content = content)
/** Fondo de la fila enfocada en la tele: el color del tema con un filete vivo o, en un [pane] translúcido, cristal con canto claro. */
@Composable fun Modifier.glow(on: Boolean, shape: Shape, rest: Color = Color.Transparent): Modifier {
    if (!LocalPane.current) return picked(on, shape, rest); if (!on) return clip(shape).background(rest)
    val d = brand.dark; val c = Color.White; val k = if (d) 1f else 2.4f
    return clip(shape).background(Brush.linearGradient(listOf(c.copy(alpha = .36f * k), c.copy(alpha = .18f * k), c.copy(alpha = .31f * k)))).border(1.dp, c.copy(alpha = if (d) .5f else 1f), shape)
}
@Composable fun canBlur() = brand.glass && brand.blur && !brand.calm && BLURS
/** Con una hoja abierta, lo que queda detrás se desenfoca: la hoja es otra ventana y así también parece cristal. */
@Composable fun Modifier.softened(on: Boolean): Modifier { val r by animateDpAsState(if (on && canBlur()) 22.dp else 0.dp, motion.defaultEffectsSpec(), label = "desenfoque"); return if (r > .5.dp) blur(r, BlurredEdgeTreatment.Rectangle) else this }
