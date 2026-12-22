package es.macxado.viniptv.ui

import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import es.macxado.viniptv.data.Ink
import coil3.compose.AsyncImagePainter
import es.macxado.viniptv.Sheet
import es.macxado.viniptv.data.initials
import kotlinx.coroutines.delay

/* ---- Mando a distancia ----
   En la tele cada control enfocado se llena de marfil y su contenido pasa a tinta. Los mismos controles sirven para las dos interfaces. */
val LocalTv = staticCompositionLocalOf { false }
/** Fondo de los logos, igual con foco y sin él: casi todos están pensados para ir sobre oscuro. */
private val LogoInk = Color(0xFFA8A29A)

/** Colores de lo que va encima del foco. Mantiene siempre el mismo árbol, para que nada se recargue al enfocar. */
@Composable fun Lit(on: Boolean, content: @Composable () -> Unit) {
    if (!LocalTv.current || LocalPane.current) return content()
    val c = color; val b = brand; val ink = c.onPrimary
    val lit = remember(c) { c.copy(onSurface = ink, onSurfaceVariant = ink.copy(alpha = .74f), secondary = ink.copy(alpha = .84f), primary = ink, onPrimary = c.primary, outlineVariant = ink.copy(alpha = .22f), outline = ink.copy(alpha = .5f), error = if (b.dark) Color(0xFF8E2A1E) else Color(0xFFFFB4AA)) }
    MaterialTheme(if (on) lit else c, motion, MaterialTheme.shapes, type) {
        CompositionLocalProvider(LocalContentColor provides (if (on) ink else c.onSurface), LocalBrand provides (if (on) b.copy(now = b.nowOnLight, plate = if (b.dark) b.sheet else b.plate, past = ink.copy(alpha = .62f)) else b), content = content)
    }
}
/** Al perder el foco el relleno se quita de golpe, como el color del texto: a medias quedaría texto claro sobre fondo claro. */
@Composable fun focusFill(on: Boolean, rest: Color = Color.Transparent): Color { val c by animateColorAsState(if (on) brand.focus else rest, if (on) motion.fastEffectsSpec() else androidx.compose.animation.core.snap(), label = "foco"); return if (on) c else rest }
/** Pulsación sin tinta en la tele: allí manda el relleno de foco. */
@Composable private fun ink() = if (LocalTv.current) null else LocalIndication.current

/** Botón con texto. En la tele, contorno que se llena al enfocarlo. */
@Composable fun Act(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, big: Boolean = false, soft: Boolean = false, enabled: Boolean = true, left: Boolean = false, click: () -> Unit) {
    val body: @Composable RowScope.() -> Unit = { if (icon != null) { Icon(icon, null, Modifier.size(if (big) 26.dp else 18.dp)); Spacer(Modifier.width(if (left) 16.dp else 8.dp)) }; Text(text, style = if (big) type.titleMediumEmphasized else type.labelLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis); if (left) Spacer(Modifier.weight(1f)) }
    if (LocalTv.current) {
        val src = remember { MutableInteractionSource() }; val f by src.collectIsFocusedAsState(); val sh = RoundedCornerShape(12.dp)
        Lit(f) { Row(modifier.heightIn(min = 46.dp).clip(sh).background(focusFill(f)).border(1.dp, if (f) Color.Transparent else color.outline, sh).clickable(src, null, enabled, role = Role.Button, onClick = click).padding(horizontal = 20.dp).alpha(if (enabled) 1f else .45f), Arrangement.Center, Alignment.CenterVertically, body) }
    } else {
        val h = if (big) 56.dp else 40.dp; val mod = modifier.heightIn(min = if (big) 56.dp else 48.dp)
        if (soft) FilledTonalButton(click, shapes = ButtonDefaults.shapesFor(h), modifier = mod, enabled = enabled, contentPadding = ButtonDefaults.contentPaddingFor(h), content = body)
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

/** Logo de canal sobre ficha oscura; mientras carga o si falta, las iniciales. */
@Composable fun ChannelLogo(url: String, name: String, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.medium, bg: Color = brand.plate) {
    var ok by remember(url) { mutableStateOf(false) }
    Box(modifier.clip(shape).background(bg), contentAlignment = Alignment.Center) {
        if (!ok) Text(initials(name), style = type.titleMedium, color = LogoInk, modifier = Modifier.clearAndSetSemantics {})
        if (url.isNotEmpty()) AsyncImage(logo(url), null, Modifier.fillMaxSize().padding(if (LocalTv.current) 5.dp else 8.dp), contentScale = ContentScale.Fit, onState = { ok = it is AsyncImagePainter.State.Success })
    }
}
/** El logo, con las letras negras aclaradas si no se iban a ver. */
@Composable private fun logo(url: String): ImageRequest { val c = LocalContext.current; return remember(url) { ImageRequest.Builder(c).data(url).transformations(Ink).build() } }

/** Insignias de calidad: la primera, la resolución, destaca. */
@Composable fun Badges(l: List<String>, modifier: Modifier = Modifier) = FlowRow(modifier.semantics(true) { contentDescription = "Calidad: " + l.joinToString(", ") }, Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
    l.forEachIndexed { i, t -> val on = i == 0; Text(t, Modifier.clearAndSetSemantics {}.clip(RoundedCornerShape(7.dp)).then(if (on) Modifier.background(color.onSurface) else Modifier.border(1.dp, color.outline, RoundedCornerShape(7.dp))).padding(horizontal = 8.dp, vertical = 3.dp), if (on) color.surface else color.onSurface, style = type.labelMediumEmphasized, maxLines = 1) }
}
/** Resolución sobre la carátula. */
@Composable fun ResMark(t: String, modifier: Modifier = Modifier) = Text(t, modifier.background(Color.Black.copy(alpha = .72f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), Color.White, style = type.labelSmallEmphasized, maxLines = 1)

/** Carátula 2:3. Sin imagen, el título hace de carátula. */
@Composable fun Poster(url: String, name: String, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.medium) {
    var ok by remember(url) { mutableStateOf(false) }
    Box(modifier.aspectRatio(2 / 3f).clip(shape).background(color.surfaceContainerHigh)) {
        if (!ok) Text(name, Modifier.padding(12.dp).align(Alignment.BottomStart).clearAndSetSemantics {}, style = type.titleSmall, color = color.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (url.isNotEmpty()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onState = { ok = it is AsyncImagePainter.State.Success })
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
@Composable fun Pill(label: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, count: Int? = null, click: () -> Unit) {
    val h = LocalHapticFeedback.current; val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val tv = LocalTv.current; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
    val corner by animateDpAsState(if (down) 8.dp else if (on) 22.dp else 12.dp, motion.fastSpatialSpec(), label = "esquina")
    val bg by animateColorAsState(if (lit || on && !tv) color.primary else if (on) color.surfaceBright else color.surfaceContainerHigh, motion.fastEffectsSpec(), label = "fondo")
    val fg by animateColorAsState(if (lit || on && !tv) color.onPrimary else if (on) color.onSurface else color.secondary, motion.fastEffectsSpec(), label = "texto")
    Box(modifier.heightIn(min = 48.dp).semantics(true) { selected = on; role = Role.Tab }.clickable(src, null) { h.performHapticFeedback(HapticFeedbackType.SegmentTick); click() }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(40.dp).clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(bg).then(if (brand.glass && !on && !lit) Modifier.border(edge(), RoundedCornerShape(corner.coerceAtLeast(0.dp))) else Modifier).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg)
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
@Composable fun ItemRow(modifier: Modifier = Modifier, on: Boolean = false, hold: (() -> Unit)? = null, holdLabel: String? = null, click: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val h = LocalHapticFeedback.current; val b = brand; val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
    val base = if (tv) modifier.padding(vertical = 2.dp).glow(lit, RoundedCornerShape(12.dp), if (LocalPane.current) Color.Transparent else if (on) color.surfaceContainerHighest else b.cell)
        else modifier.padding(horizontal = 16.dp, vertical = 3.dp).clip(MaterialTheme.shapes.large).background(if (on) b.cellNow else b.cell).then(if (on && b.glass) Modifier.border(edge(), MaterialTheme.shapes.large) else Modifier)
    Lit(lit) { Row(base.combinedClickable(src, ink(), onLongClickLabel = holdLabel, onLongClick = hold?.let { { h.performHapticFeedback(HapticFeedbackType.LongPress); it() } }, onClick = click).fillMaxWidth().heightIn(min = if (tv) 48.dp else 56.dp).padding(horizontal = if (tv) 14.dp else 12.dp, vertical = if (tv) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), content = content) }
}

/** Vacío o error con un paso siguiente claro. */
@Composable fun Blank(title: String, body: String, modifier: Modifier = Modifier, action: String? = null, act: () -> Unit = {}) =
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp)) {
        Text(title, style = type.titleLargeEmphasized); Spacer(Modifier.height(8.dp))
        Text(body, style = type.bodyLarge, color = color.onSurfaceVariant, modifier = Modifier.widthIn(max = 420.dp))
        if (action != null) { Spacer(Modifier.height(20.dp)); Act(action, click = act) }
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
@Composable fun QuietBar() { if (!LocalNoBar.current) return; val v = LocalView.current
    DisposableEffect(v) { (generateSequence(v.parent) { it.parent }.firstOrNull { it is DialogWindowProvider } as? DialogWindowProvider)?.window?.let { w -> WindowCompat.getInsetsController(w, w.decorView).run { systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.statusBars()) } }; onDispose {} }
}

/** Hoja inferior única: elegir, confirmar, detalles del programa y datos técnicos. */
@Composable fun SheetHost(s: Sheet?, close: () -> Unit) {
    // La hoja se conserva mientras baja: al elegir una opción no desaparece de golpe.
    var last by remember { mutableStateOf<Sheet?>(null) }; LaunchedEffect(s) { if (s != null) last = s }; val x = s ?: last ?: return
    key(x) {
        val st = rememberModalBottomSheetState(skipPartiallyExpanded = x.options.size < 12); LaunchedEffect(s == null) { if (s == null) { st.hide(); last = null } }
        ModalBottomSheet(close, sheetState = st, containerColor = brand.sheet.copy(alpha = if (!brand.glass) 1f else if (canBlur()) .66f else .96f), contentColor = color.onSurface, shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)) { QuietBar(); SheetBody(x, close) }
    }
}
@Composable fun SheetBody(s: Sheet, close: () -> Unit) = LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 24.dp)) {
    item {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp)) {
            Text(s.title, style = type.headlineSmallEmphasized)
            if (s.sub.isNotEmpty()) Text(s.sub, style = type.bodyMedium.copy(fontFeatureSettings = TNUM), color = color.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            if (s.body.isNotEmpty()) Text(s.body, style = type.bodyLarge, color = color.secondary, modifier = Modifier.padding(top = 14.dp).widthIn(max = 560.dp))
        }
    }
    items(s.facts) { (k, v) -> Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 9.dp), Arrangement.spacedBy(20.dp)) {
        Text(k, style = type.bodyMedium, color = color.onSurfaceVariant, modifier = Modifier.width(128.dp)); Text(v, style = type.bodyMedium.copy(fontFeatureSettings = TNUM), modifier = Modifier.weight(1f)) } }
    items(s.options) { o ->
        Row((if (o.on && brand.glass) Modifier.padding(horizontal = 12.dp).clip(MaterialTheme.shapes.large).background(Color.White.copy(alpha = if (brand.dark) .16f else .6f)).border(edge(), MaterialTheme.shapes.large) else Modifier.padding(horizontal = 12.dp)).fillMaxWidth().clickable { close(); o.act() }.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(o.label, style = if (o.on || o.main) type.titleMediumEmphasized else type.titleMedium, color = if (o.danger) color.error else color.onSurface, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (o.value.isNotEmpty()) Line(o.value, type.bodyMedium.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant, Modifier.padding(start = 16.dp).widthIn(max = 170.dp))
            if (o.on) Icon(Icons.Rounded.Check, "Elegido", Modifier.padding(start = 12.dp).size(22.dp))
        }
    }
}
@Composable fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = if (LocalTv.current) type.headlineMediumEmphasized else type.headlineLargeEmphasized)
