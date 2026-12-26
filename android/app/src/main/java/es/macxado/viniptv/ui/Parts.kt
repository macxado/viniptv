package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.compose.AsyncImagePainter
import es.macxado.viniptv.Option
import es.macxado.viniptv.Sheet
import es.macxado.viniptv.data.Channel
import es.macxado.viniptv.data.initials
import kotlinx.coroutines.delay

/* ---- Mando a distancia ----
   En la tele, la fila enfocada toma el color del tema con un filete vivo y un botón se llena de marfil con el contenido en tinta. Los mismos controles sirven para las dos interfaces. */
val LocalTv = staticCompositionLocalOf { false }

/** Colores de lo que va encima del foco. Una fila o tarjeta conserva los suyos, con lo secundario algo más claro; en un botón ([solid]) pasan a tinta. Mantiene siempre el mismo árbol, para que nada se recargue al enfocar. */
@Composable fun Lit(on: Boolean, solid: Boolean = false, content: @Composable () -> Unit) {
    if (!LocalTv.current || LocalPane.current) return content()
    val c = color; val b = brand; val ink = if (solid) c.onPrimary else c.onSurface
    val lit = remember(c, solid) { if (!solid) c.copy(onSurfaceVariant = c.secondary) else c.copy(onSurface = ink, onSurfaceVariant = ink.copy(alpha = .74f), secondary = ink.copy(alpha = .84f), primary = ink, onPrimary = c.primary, outlineVariant = ink.copy(alpha = .22f), outline = ink.copy(alpha = .5f), error = if (b.dark) Color(0xFF8E2A1E) else Color(0xFFFFB4AA)) }
    MaterialTheme(if (on) lit else c, motion, MaterialTheme.shapes, type) {
        CompositionLocalProvider(LocalContentColor provides (if (on) ink else c.onSurface), LocalBrand provides (if (!on) b else if (solid) b.copy(now = b.nowOnLight, light = !b.light, past = ink.copy(alpha = .62f)) else b.copy(past = c.secondary)), content = content)
    }
}
/** Fila o tarjeta enfocada: el color del tema, apagado, con un filete vivo. */
@Composable fun Modifier.picked(on: Boolean, shape: androidx.compose.ui.graphics.Shape, rest: Color = Color.Transparent): Modifier = clip(shape).background(if (on) brand.fill else rest).then(if (on) Modifier.border(2.dp, brand.now, shape) else Modifier)
/** En la tele, para qué sirve mantener pulsado OK en esta pantalla. */
@Composable fun HoldHint(what: String, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Text("OK", Modifier.border(1.dp, color.outline, RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp), color.secondary, style = type.labelSmallEmphasized); Text("Mantén pulsado para $what", color = color.onSurfaceVariant, style = type.bodySmall)
}
/** Al perder el foco el relleno se quita de golpe, como el color del texto: a medias quedaría texto claro sobre fondo claro. */
@Composable fun focusFill(on: Boolean, rest: Color = Color.Transparent): Color { val c by animateColorAsState(if (on) brand.focus else rest, if (on) motion.fastEffectsSpec() else androidx.compose.animation.core.snap(), label = "foco"); return if (on) c else rest }
/** Pulsación sin tinta en la tele: allí manda el relleno de foco. */
@Composable private fun ink() = if (LocalTv.current) null else LocalIndication.current

/** Botón con texto. En la tele, contorno que se llena al enfocarlo. */
@Composable fun Act(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, big: Boolean = false, soft: Boolean = false, enabled: Boolean = true, left: Boolean = false, danger: Boolean = false, click: () -> Unit) {
    val body: @Composable RowScope.() -> Unit = { if (icon != null) { Icon(icon, null, Modifier.size(if (big) 26.dp else 18.dp)); Spacer(Modifier.width(if (left) 16.dp else 8.dp)) }; Text(text, style = if (big) type.titleMediumEmphasized else type.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis); if (left) Spacer(Modifier.weight(1f)) }
    if (LocalTv.current) {
        val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val sh = RoundedCornerShape(12.dp)
        Lit(f, true) { Row(modifier.heightIn(min = 46.dp).clip(sh).background(focusFill(f)).border(1.dp, if (f) Color.Transparent else color.outline, sh).clickable(src, null, enabled, role = Role.Button, onClick = click).padding(horizontal = 20.dp).alpha(if (enabled) 1f else .45f), Arrangement.Center, Alignment.CenterVertically) { if (danger && !f) CompositionLocalProvider(LocalContentColor provides color.error) { body() } else body() } }
    } else {
        val h = if (big) 56.dp else 40.dp; val mod = modifier.heightIn(min = if (big) 56.dp else 48.dp)
        if (soft) FilledTonalButton(click, shapes = ButtonDefaults.shapesFor(h), modifier = mod, enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h)) { if (danger) CompositionLocalProvider(LocalContentColor provides color.error) { body() } else body() }
        else Button(click, shapes = ButtonDefaults.shapesFor(h), modifier = mod, enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h), content = body)
    }
}

/** Hora actual, que avanza sola. */
@Composable fun rememberNow(every: Long = 15_000): Long {
    val t = LocalClock.current; if (t != null) return t
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(every); value = System.currentTimeMillis() } }
    return now
}
val LocalClock = staticCompositionLocalOf<Long?> { null }

@Composable fun Line(text: String, style: TextStyle = type.bodyMedium, tint: Color = Color.Unspecified, modifier: Modifier = Modifier, lines: Int = 1, align: TextAlign? = null) =
    Text(text, modifier, tint, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align)

/** Logo de canal, sin ficha: sus letras se aclaran o se oscurecen según lo que tenga detrás. Mientras carga o si falta, las iniciales. */
@Composable fun ChannelLogo(url: String, name: String, modifier: Modifier = Modifier, big: Boolean = false) {
    val light = brand.light; var ok by remember(url) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!ok) Text(initials(name), style = if (big) type.headlineSmallEmphasized else type.titleMedium, color = color.onSurfaceVariant, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
        if (url.isNotEmpty()) AsyncImage(logo(url, light), null, Modifier.fillMaxSize().padding(3.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit, onState = { ok = it is AsyncImagePainter.State.Success })
    }
}
@Composable private fun logo(url: String, light: Boolean): ImageRequest { val c = coil3.compose.LocalPlatformContext.current; return remember(url, light) { ImageRequest.Builder(c).data(url).transformations(if (light) Ink.OnLight else Ink.OnDark).build() } }

/**
 * Canal en cuadrícula, igual en todas las pantallas: el logo manda, grande y centrado, y debajo van el nombre y [note], lo que echan.
 * El logo ocupa el alto que sobra: [modifier] fija el de la tarjeta. [f]: cuánto lleva el programa. [on]: es el canal que suena.
 */
@Composable fun ChannelFace(c: Channel, fav: Boolean, modifier: Modifier, note: String? = null, dim: Boolean = false, f: Float? = null, on: Boolean = false, past: Boolean = false, lines: Int = 1, lock: Boolean = false) {
    val tv = LocalTv.current; val mid = TextAlign.Center; val gap = if (tv) 7.dp else 9.dp
    Box(modifier.padding(horizontal = gap)) {
        Column(Modifier.fillMaxSize().padding(top = gap, bottom = gap + 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ChannelLogo(c.l, c.n, Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), true)
            Line(c.n, (if (tv) type.bodyMediumEmphasized else type.titleSmallEmphasized).copy(lineHeight = 18.sp), modifier = Modifier.padding(top = if (tv) 1.dp else 6.dp), align = mid)
            if (note != null) Text(note, Modifier.padding(top = 1.dp), if (dim) brand.past else color.secondary, style = type.bodySmall.copy(lineHeight = 15.sp), minLines = lines, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = mid)
        }
        if (on) Box(Modifier.padding(top = gap + 2.dp).size(7.dp).background(brand.now, CircleShape))
        Row(Modifier.align(Alignment.TopEnd).padding(top = gap - 1.dp), Arrangement.spacedBy(3.dp)) { if (lock) Icon(Icons.Rounded.Lock, "Bloqueado", Modifier.size(13.dp), tint = color.onSurfaceVariant); if (past) Icon(Icons.Rounded.Replay, "TV a la carta", Modifier.size(13.dp), tint = color.onSurfaceVariant); if (fav) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(13.dp), tint = color.onSurfaceVariant) }
        if (f != null) Meter(f, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).padding(horizontal = 4.dp).fillMaxWidth(), if (on) brand.now else color.onSurfaceVariant, 2.dp)
    }
}

/** Insignias de calidad: la primera, la resolución, destaca. */
@Composable fun Badges(l: List<String>, modifier: Modifier = Modifier) = FlowRow(modifier.semantics(true) { contentDescription = "Calidad: " + l.joinToString(", ") }, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
    l.forEachIndexed { i, t -> val on = i == 0; Text(t, Modifier.clearAndSetSemantics {}.clip(RoundedCornerShape(7.dp)).then(if (on) Modifier.background(color.onSurface) else Modifier.border(1.dp, color.outline, RoundedCornerShape(7.dp))).padding(horizontal = 8.dp, vertical = 3.dp), if (on) color.surface else color.onSurface, style = type.labelMediumEmphasized, maxLines = 1) }
}
/** Resolución sobre la carátula. */
@Composable fun ResMark(t: String, modifier: Modifier = Modifier) = Text(t, modifier.background(Color.Black.copy(alpha = .72f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), Color.White, style = type.labelSmallEmphasized, maxLines = 1)

/** Carátula 2:3. Sin imagen, el título hace de carátula. */
@Composable fun Poster(url: String, name: String, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.medium, dead: () -> Unit = {}) {
    var ok by remember(url) { mutableStateOf(false) }
    Box(modifier.aspectRatio(2 / 3f).clip(shape).background(color.surfaceContainerHigh)) {
        if (!ok) Text(name, Modifier.padding(12.dp).align(Alignment.BottomStart).clearAndSetSemantics {}, style = type.titleSmall, color = color.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (url.isNotEmpty()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onState = { ok = it is AsyncImagePainter.State.Success; if (it is AsyncImagePainter.State.Error) dead() })
    }
}

/** Medidor liso: cuánto lleva algo. La onda se reserva para lo que está sonando ([PlayingWave]). */
@Composable fun Meter(f: Float, modifier: Modifier = Modifier, tint: Color = brand.now, height: Dp = 3.dp) {
    val track = color.outlineVariant
    Box(modifier.height(height).drawBehind {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r); drawRoundRect(tint, size = Size(size.width * f.coerceIn(0f, 1f), size.height), cornerRadius = r)
    })
}
@Composable fun PlayingWave(f: Float, playing: Boolean, modifier: Modifier = Modifier, tint: Color = brand.now) {
    val amp by animateFloatAsState(if (playing && !brand.calm) 1f else 0f, motion.slowEffectsSpec(), label = "onda")
    LinearWavyProgressIndicator({ f.coerceIn(0f, 1f) }, modifier.clearAndSetSemantics {}, color = tint, trackColor = color.outlineVariant, amplitude = { amp }, stopSize = 0.dp, gapSize = 4.dp)
}

/** Píldora de filtro: al elegirla se llena de marfil y sus esquinas se redondean del todo. */
@Composable fun Pill(label: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, count: Int? = null, mark: (@Composable () -> Unit)? = null, click: () -> Unit) {
    val h = LocalHapticFeedback.current; val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val tv = LocalTv.current; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
    val corner by animateDpAsState(if (down) 8.dp else if (on) 22.dp else 12.dp, motion.fastSpatialSpec(), label = "esquina")
    val bg by animateColorAsState(if (lit || on && !tv) color.primary else if (on) color.surfaceBright else color.surfaceContainerHigh, motion.fastEffectsSpec(), label = "fondo")
    val fg by animateColorAsState(if (lit || on && !tv) color.onPrimary else if (on) color.onSurface else color.secondary, motion.fastEffectsSpec(), label = "texto")
    Box(modifier.heightIn(min = 48.dp).semantics(true) { selected = on; role = Role.Tab }.clickable(src, null) { h.performHapticFeedback(HapticFeedbackType.SegmentTick); click() }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(40.dp).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(bg).then(if (brand.glass && !on && !lit) Modifier.border(edge(), RoundedCornerShape(corner.coerceAtLeast(0.dp))) else Modifier).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg); mark?.invoke()
            Line(label, type.labelLarge, fg)
            if (count != null) Text("$count", style = type.labelMedium.copy(fontFeatureSettings = TNUM), color = fg.copy(alpha = .72f))
        }
    }
}

/** Botón de icono con 48 dp de toque; [solid] lo llena. Se aplasta al pulsar. */
@Composable fun RoundIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 48.dp, solid: Boolean = false, tint: Color = Color.Unspecified, enabled: Boolean = true, click: () -> Unit) =
    if (LocalTv.current) {
        val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState()
        Box(modifier.size(size).clip(CircleShape).background(focusFill(f, if (solid) color.surfaceContainerHigh else Color.Transparent)).clickable(src, null, enabled, role = Role.Button, onClick = click), contentAlignment = Alignment.Center) { Icon(icon, label, tint = if (f) color.onPrimary else if (tint == Color.Unspecified) color.onSurface else tint) }
    } else if (solid) FilledTonalIconButton(click, shapes = IconButtonDefaults.shapes(), modifier.size(size), enabled) { Icon(icon, label, tint = if (tint == Color.Unspecified) LocalContentColor.current else tint) }
    else IconButton(click, shapes = IconButtonDefaults.shapes(), modifier.size(size), enabled) { Icon(icon, label, tint = if (tint == Color.Unspecified) LocalContentColor.current else tint) }

/** Fila de lista: una tarjeta, igual en todos los temas. */
@Composable fun ItemRow(modifier: Modifier = Modifier, on: Boolean = false, hold: (() -> Unit)? = null, holdLabel: String? = null, /** En un panel, con su propio fondo: el de la lista no se distingue del panel. */ solid: Boolean = false, click: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val h = LocalHapticFeedback.current; val b = brand; val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
    val base = if (tv) modifier.padding(vertical = 2.dp).glow(lit, RoundedCornerShape(12.dp), if (solid) color.onSurface.copy(alpha = if (on) .14f else .07f) else if (LocalPane.current) Color.Transparent else if (on) color.surfaceContainerHighest else b.cell)
        else modifier.padding(horizontal = if (solid) 24.dp else 16.dp, vertical = 3.dp).clip(MaterialTheme.shapes.large).background(if (solid && !b.glass) color.onSurface.copy(alpha = if (on) .14f else .07f) else if (on) b.cellNow else b.cell).then(if (solid && on && !b.glass) Modifier.border(2.dp, color.primary, MaterialTheme.shapes.large) else Modifier).then(if (on && b.glass) Modifier.border(edge(), MaterialTheme.shapes.large) else Modifier)
    Lit(lit) { Row(base.menu(hold).combinedClickable(src, ink(), onLongClickLabel = holdLabel, onLongClick = hold?.let { { h.performHapticFeedback(HapticFeedbackType.LongPress); it() } }, onClick = click).fillMaxWidth().heightIn(min = if (tv) 48.dp else 56.dp).padding(horizontal = if (tv) 14.dp else 12.dp, vertical = if (tv) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), content = content) }
}

/** Vacío o error con un paso siguiente claro. */
@Composable fun Blank(title: String, body: String, modifier: Modifier = Modifier, action: String? = null, other: Pair<String, () -> Unit>? = null, act: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp)) {
        Text(title, style = type.titleLargeEmphasized); Spacer(Modifier.height(8.dp))
        Text(body, style = type.bodyLarge, color = color.onSurfaceVariant, modifier = Modifier.widthIn(max = 420.dp))
        if (action != null) Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) { Act(action, click = act); if (other != null) Act(other.first, soft = true, click = other.second) }
    }
/** Hueco superior: la barra de estado o, si está oculta, la cámara. */
@Composable fun Modifier.topPadding() = windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))

@Composable fun Loading(modifier: Modifier = Modifier, text: String? = null, logo: Boolean = false) = Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
    if (logo) ViniPtvLogo(LogoVariant.Full, Modifier.padding(bottom = 36.dp), 44.dp)
    LoadingIndicator(Modifier.size(56.dp), color = color.primary)
    if (text != null) { Spacer(Modifier.height(16.dp)); Text(text, style = type.bodyLarge, color = color.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 32.dp)) }
}

/** Con la barra de estado oculta, los diálogos son otra ventana y hay que ocultarla también en ellos. */
val LocalNoBar = staticCompositionLocalOf { false }
/** Una acción de un panel, como botón. La principal, en el móvil, más grande y rellena. */
@Composable fun Deed(o: Option, modifier: Modifier = Modifier, click: () -> Unit) = Act(o.label + if (o.value.isEmpty()) "" else "  ·  " + o.value, modifier.fillMaxWidth(), o.icon, big = o.main && !LocalTv.current, soft = !o.main, danger = o.danger, click = click)
/** Contenido de la hoja: elegir, confirmar, detalles del programa y datos técnicos. El marco (hoja inferior o panel) lo pone cada sistema en sys/. */
@Composable fun SheetBody(s: Sheet, close: () -> Unit) { var at by remember { mutableIntStateOf(s.options.indexOfFirst { it.on }) }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
    item {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp)) {
            Text(s.title, style = type.headlineSmallEmphasized)
            if (s.sub.isNotEmpty()) Text(s.sub, style = type.bodyMedium.copy(fontFeatureSettings = TNUM), color = color.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            if (s.body.isNotEmpty()) Text(rich(s.body), style = type.bodyLarge, color = color.secondary, modifier = Modifier.padding(top = 14.dp).widthIn(max = 560.dp))
        }
    }
    s.demo?.let { d -> item { Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 4.dp, bottom = 12.dp), Alignment.Center) { Box(Modifier.widthIn(max = 380.dp)) { d(at.coerceAtLeast(0)) } } } }
    items(s.facts) { (k, v) -> Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 9.dp), Arrangement.spacedBy(20.dp)) {
        Text(k, style = type.bodyMedium, color = color.onSurfaceVariant, modifier = Modifier.width(128.dp)); Text(v, style = type.bodyMedium.copy(fontFeatureSettings = TNUM), modifier = Modifier.weight(1f)) } }
    if (s.deeds) item { Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp).widthIn(max = 560.dp), Arrangement.spacedBy(8.dp)) { s.options.forEach { o -> Deed(o) { close(); o.act() } } } }
    else if (s.grid) item { Box(Modifier.padding(top = 8.dp)) { TileGrid(s.options, 24.dp) { o -> close(); o.act() } } }
    else if (s.demo != null) item { TileGrid(s.options.mapIndexed { i, o -> o.copy(on = i == at) }, 24.dp) { o -> at = s.options.indexOfFirst { it.label == o.label }; o.act() } }
    else items(s.options) { o -> val on = o.on
        ItemRow(on = on, solid = true, click = { close(); o.act() }) { if (o.icon != null) Icon(o.icon, null, Modifier.size(22.dp))
            Text(o.label, style = if (on || o.main) type.titleMediumEmphasized else type.titleMedium, color = if (o.danger) color.error else color.onSurface, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (o.value.isNotEmpty()) Line(o.value, type.bodyMedium.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.widthIn(max = 170.dp))
            if (on) Icon(Icons.Rounded.Check, "Elegido", Modifier.size(22.dp))
        }
    }
    if (s.demo != null) item { Act("Listo", Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp).fillMaxWidth(), big = true, click = close) }
    }
}
@Composable fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = if (LocalTv.current) type.headlineMediumEmphasized else type.headlineLargeEmphasized)
/** Texto de un panel. Si lleva una lista con «•», los apartados van en negrita: las novedades de una versión. */
fun rich(t: String) = androidx.compose.ui.text.buildAnnotatedString { append(t); if ("\n•" in t) { var i = 0; for (l in t.split('\n')) { if (l.isNotEmpty() && !l.startsWith("•")) addStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), i, i + l.length); i += l.length + 1 } } }
