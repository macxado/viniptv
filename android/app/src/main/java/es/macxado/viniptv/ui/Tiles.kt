package es.macxado.viniptv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.Option

/* Opciones en cuadrícula, con un dibujo, un logo o un icono encima del nombre. Y los dibujos: todos propios, nunca carátulas ni logos de la lista. */

/** Las opciones de un panel en cuadrícula, por apartados ([Option.part]). Las que son `wide` van antes, como botones. [fr] es para la [at], la que recibe el foco en la TV. */
@Composable internal fun TileGrid(l: List<Option>, pad: Dp, at: Int = -1, fr: FocusRequester? = null, click: (Option) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = pad)) { val roomy = maxWidth > 480.dp; val gap = 8.dp
    fun aim(o: Option) = if (fr != null && at in l.indices && l[at] === o) Modifier.focusRequester(fr) else Modifier
    Column(verticalArrangement = Arrangement.spacedBy(gap)) { val groups = ArrayList<MutableList<Option>>(); for (o in l) { val last = groups.lastOrNull()?.last(); if (last != null && last.part == o.part && last.wide == o.wide) groups.last() += o else groups += mutableListOf(o) }
        groups.forEachIndexed { i, g -> val n = g.size
            if (g[0].wide) g.forEach { o -> Deed(o, aim(o)) { click(o) } }
            else { if (g[0].part.isNotEmpty()) Text(g[0].part, Modifier.padding(top = if (i > 0) 10.dp else 0.dp, bottom = 2.dp).semantics { heading() }, color.onSurfaceVariant, style = type.titleSmallEmphasized) else if (i > 0) Spacer(Modifier.height(4.dp))
                // En estrecho, los menús van de dos en dos: los nombres son largos. Si sobra uno, va el primero y ocupa la fila.
                val menu = !roomy && g.none { it.art != null }; val cols = if (menu) 2 else if (roomy) (if (n <= 4) n else if (n <= 6) 3 else 4) else if (n == 1) 1 else if (n == 2 || n == 4) 2 else 3
                val odd = if (menu && n % 2 == 1) 1 else 0
                (listOf(g.take(odd)) + g.drop(odd).chunked(cols)).filter { it.isNotEmpty() }.forEach { row -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(gap)) { row.forEach { o -> Tile(o, aim(o).weight(1f).fillMaxHeight()) { click(o) } }; if (row.size > 1 || !menu) repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } } }
    } }
@Composable internal fun Tile(o: Option, modifier: Modifier, click: () -> Unit) { val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc; val sh = RoundedCornerShape(if (tv) 14.dp else 20.dp)
    Lit(lit) { Column(modifier.glow(lit, sh, color.onSurface.copy(alpha = if (o.on) .14f else .07f)).then(if (o.on && !lit) Modifier.border(2.dp, color.primary, sh) else Modifier).semantics(true) { if (o.on) selected = true }
        .clickable(src, if (tv) null else LocalIndication.current, role = Role.Button, onClick = click).heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp, if (o.art == null && o.icon == null) Alignment.CenterVertically else Alignment.Top), Alignment.CenterHorizontally) {
        val art = o.art; if (art != null) art() else if (o.icon != null) Box(Modifier.height(40.dp), Alignment.Center) { Icon(o.icon, null, Modifier.size(28.dp)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(o.label, style = type.labelLargeEmphasized, color = if (o.danger) color.error else Color.Unspecified, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (o.value.isNotEmpty()) Text(o.value, color = color.onSurfaceVariant, style = type.labelMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    } } }

/* ---- Vistas. Las demás muestras, en `Samples.kt` ---- */
/** Miniatura de una vista: «guide», «list», «grid», «posters», «small» o «rows». */
@Composable internal fun ViewArt(kind: String) { val ink = LocalContentColor.current; val now = brand.now
    Canvas(Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(8.dp)).background(ink.copy(alpha = .08f)).padding(6.dp)) { val w = size.width; val h = size.height; val g = 3.dp.toPx(); val r = CornerRadius(2.dp.toPx())
        fun box(x: Float, y: Float, a: Float, b: Float, k: Float = .4f, c: Color = ink) = drawRoundRect(c.copy(alpha = k), Offset(x, y), Size(a, b), r)
        fun table(cols: Int, rows: Int, tall: Float) { val cw = (w - g * (cols - 1)) / cols; val ch = if (tall > 0) cw * tall else (h - g * (rows - 1)) / rows; for (y in 0 until rows) for (x in 0 until cols) box(x * (cw + g), y * (ch + g), cw, ch) }
        when (kind) {
            "guide" -> { val rh = (h - g * 3) / 4; val rows = listOf(listOf(.3f, .45f, .25f), listOf(.55f, .2f, .25f), listOf(.2f, .5f, .3f), listOf(.4f, .3f, .3f)); clipRect { rows.forEachIndexed { i, p -> val y = i * (rh + g); box(0f, y, rh, rh, .7f); var x = rh + g; val all = w - x; for (f in p) { box(x, y, all * f - g, rh, .3f); x += all * f } }; box(w * .46f, 0f, 1.5.dp.toPx(), h, 1f, now) } }
            "grid" -> table(4, 3, 0f)
            "posters" -> clipRect { table(4, 2, 1.45f) }
            "small" -> clipRect { table(7, 3, 1.45f) }
            else -> { val n = if (kind == "rows") 3 else 4; val rh = (h - g * (n - 1)) / n; for (i in 0 until n) { val y = i * (rh + g); val a = if (kind == "rows") rh * .7f else rh; box(0f, y, a, rh, .7f); box(a + g * 1.5f, y + rh * .18f, w * (if (i % 2 == 0) .5f else .38f), rh * .26f, .5f); box(a + g * 1.5f, y + rh * .58f, w * (if (i % 2 == 0) .34f else .46f), rh * .2f, .25f) } }
        } } }

/** Letra de los subtítulos para una pantalla de [w] por [h]. [k]: tamaño elegido, en tanto por ciento; 0, el normal. */
@Composable internal fun subStyle(w: Dp, h: Dp, k: Int): TextStyle { val size = with(LocalDensity.current) { minOf(w * .034f, h * .062f).coerceAtLeast(9.dp).toSp() } * (if (k > 0) k / 100f else 1f)
    return type.titleMediumEmphasized.copy(fontSize = size, lineHeight = size * 1.28f, shadow = Shadow(Color.Black, Offset(0f, 2f), 8f)) }
