package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.AppModel

/** Temas, cada uno con una muestra de cómo queda. Se aplica al tocarlo. */
@Composable fun ThemePicker(m: AppModel) {
    val s = m.store.settings; val tv = LocalTv.current; val cur = themeOf(s.theme); val side = if (tv) 14.dp else 20.dp; val dark = brand.dark
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.padding(horizontal = side), verticalAlignment = Alignment.CenterVertically) { Text("Tema", Modifier.weight(1f), style = type.titleMedium); Text(if (cur.glass) "Translúcido" else "Liso", color = color.secondary, style = type.bodyMedium) }
        val row = rememberLazyListState(maxOf(0, THEMES.indexOf(cur) - 1)); LazyRow(Modifier.padding(top = 10.dp).selectableGroup().sideways(row), row, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(THEMES, { it.id }) { t -> val on = t == cur; val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val (c, b) = remember(t, dark) { paletteOf(t.id, dark, null) }; val sh = RoundedCornerShape(18.dp)
                Column(Modifier.width(104.dp).semantics { contentDescription = t.name; selected = on }.clickable(src, null, role = Role.RadioButton) { m.store.update { it.copy(theme = t.id) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(68.dp).border(3.dp, if (tv && f) brand.focus else if (on) color.onSurface else Color.Transparent, sh).padding(5.dp).clip(RoundedCornerShape(13.dp)).background(c.background).then(if (b.glows.isEmpty()) Modifier else Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(b.glows[0], b.glows[1]))))
                        .border(1.dp, c.onSurface.copy(alpha = .14f), RoundedCornerShape(13.dp)).padding(9.dp)) {
                        Box(Modifier.width(40.dp).height(6.dp).background(c.onSurface, CircleShape)); Box(Modifier.align(Alignment.TopEnd).size(7.dp).background(b.now, CircleShape))
                        Row(Modifier.align(Alignment.BottomStart), Arrangement.spacedBy(4.dp)) { Box(Modifier.width(30.dp).height(22.dp).clip(RoundedCornerShape(6.dp)).background(b.cellNow)) { Box(Modifier.align(Alignment.BottomStart).width(16.dp).height(3.dp).background(b.now)) }; Box(Modifier.weight(1f).height(22.dp).background(b.cell, RoundedCornerShape(6.dp))) }
                    }
                    Text(t.name, Modifier.padding(top = 7.dp), if (on) color.onSurface else color.secondary, style = if (on) type.labelLargeEmphasized else type.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/** Color de la app: el del tema, el del sistema, uno de la carta o un matiz a medida. Se aplica al tocarlo. */
@Composable fun ColorPicker(m: AppModel) {
    val s = m.store.settings; val tv = LocalTv.current; val named = s.tint.isEmpty() || s.tint == "system" || SEEDS.any { it.first == s.tint }; val sys = OWN_COLOR || s.seed.isNotEmpty()
    fun put(v: String) = m.store.update { it.copy(tint = v) }
    val hue = remember(s.tint) { Tones.parse(s.tint)?.let { Tones.of(it)[2].toInt() } ?: 200 }
    val label = when { s.tint.isEmpty() -> "El del tema"; s.tint == "system" -> "Del sistema"; else -> SEEDS.firstOrNull { it.first == s.tint }?.second ?: "A medida" }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(Modifier.padding(horizontal = if (tv) 14.dp else 20.dp), verticalAlignment = Alignment.CenterVertically) { Text("Color", Modifier.weight(1f), style = type.titleMedium); Text(label, color = color.secondary, style = type.bodyMedium) }
        val row = androidx.compose.foundation.lazy.rememberLazyListState(); LazyRow(Modifier.padding(top = 10.dp).selectableGroup().sideways(row), row, contentPadding = PaddingValues(horizontal = if (tv) 14.dp else 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Swatch("El del tema", s.tint.isEmpty(), paletteOf(s.theme, brand.dark, null).brand.now) { put("") } }
            if (sys) item { Swatch("Del sistema", s.tint == "system", null, Icons.Rounded.Wallpaper) { put("system") } }
            items(SEEDS) { (h, n) -> Swatch(n, s.tint == h, Tones.parse(h)!!) { put(h) } }
            item { Swatch("A medida", !named, null, Icons.Rounded.Tune) { if (named) put(hueSeed(hue)) } }
        }
        if (!named) HueBar(hue, Modifier.padding(horizontal = if (tv) 14.dp else 20.dp).padding(top = 14.dp)) { put(hueSeed(it)) }
    }
}
@Composable private fun Swatch(name: String, on: Boolean, c: Color?, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val tv = LocalTv.current; val r by animateDpAsState(if (on) 16.dp else 26.dp, motion.fastSpatialSpec(), label = "muestra")
    val fill = if (c == null) color.surfaceContainerHighest else Tones.of(c).let { Tones.color(if (brand.dark) 66.0 else 50.0, it[1], it[2]) }; val sh = RoundedCornerShape(r.coerceAtLeast(0.dp))
    Box(Modifier.size(52.dp).border(3.dp, if (tv && f) brand.focus else if (on) color.onSurface else Color.Transparent, sh).padding(5.dp).clip(sh).background(fill).semantics { contentDescription = name; selected = on }.clickable(src, null, role = Role.RadioButton, onClick = click), Alignment.Center) {
        if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), if (c == null) color.onSurface else if (brand.dark) Color(0xFF12100E) else Color.White) else if (icon != null) Icon(icon, null, Modifier.size(20.dp), color.onSurface)
    }
}
/** Matiz a medida: se arrastra con el dedo o se mueve con las flechas del mando. Se guarda al soltar. */
@Composable private fun HueBar(hue: Int, modifier: Modifier, put: (Int) -> Unit) {
    var h by remember(hue) { mutableIntStateOf(hue) }; val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val dark = brand.dark; val save by rememberUpdatedState(put); val ring = brand.focus; val tv = LocalTv.current
    val ramp = remember(dark) { List(37) { Tones.color(if (dark) 66.0 else 50.0, 46.0, it * 10.0) } }
    Canvas(modifier.fillMaxWidth().height(48.dp).semantics { contentDescription = "Matiz"; progressBarRangeInfo = ProgressBarRangeInfo(h.toFloat(), 0f..359f); setProgress { v -> save(v.toInt().coerceIn(0, 359)); true } }
        .onKeyEvent { e -> val d = when (e.key) { Key.DirectionLeft -> -8; Key.DirectionRight -> 8; else -> return@onKeyEvent false }; if (e.type == KeyEventType.KeyDown) { h = (h + d).coerceIn(0, 359); save(h) }; true }.focusable(interactionSource = src)
        .pointerInput(Unit) { detectTapGestures { o -> h = (o.x / size.width * 359).toInt().coerceIn(0, 359); save(h) } }
        .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = { save(h) }) { ch, _ -> h = (ch.position.x / size.width * 359).toInt().coerceIn(0, 359) } }) {
        val y = size.height / 2; val t = 14.dp.toPx(); drawRoundRect(androidx.compose.ui.graphics.Brush.horizontalGradient(ramp), Offset(0f, y - t / 2), Size(size.width, t), androidx.compose.ui.geometry.CornerRadius(t / 2))
        val x = (h / 359f * size.width).coerceIn(11.dp.toPx(), size.width - 11.dp.toPx()); drawCircle(if (tv && f) ring else Color.White, (if (f) 15 else 12).dp.toPx(), Offset(x, y)); drawCircle(ramp[h / 10], 8.dp.toPx(), Offset(x, y))
    }
}
