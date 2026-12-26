package es.macxado.viniptv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* ---- PIN ---- */
private enum class Ask { PIN, NEW, AGAIN, WORD, FORGOT }
private val DIGITS = listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine); private val PAD = listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9)

/** Pide el PIN o, la primera vez, lo crea: dos veces la misma clave y una palabra de recuperación. Vale con el dedo, con el teclado y con el mando. */
@Composable fun PinHost(m: AppModel) { val a = m.ask ?: return; key(a) { val tv = LocalTv.current
    Dialog({ m.ask = null }, BARE) { BareDialog(); QuietBar()
        val armed = remember { BooleanArray(1) }      // OK aún pulsado al abrirse, como en TvSheet
        val calm = if (!tv) Modifier else Modifier.onPreviewKeyEvent { e -> if (e.key !in OKS || armed[0]) false else if (e.type == KeyEventType.KeyDown && !e.repeats) { armed[0] = true; false } else true }
        val box: @Composable () -> Unit = { Box(calm.fillMaxSize().background(Color.Black.copy(alpha = .56f)).then(if (tv) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) { m.ask = null }), Alignment.Center) {
            Surface(Modifier.safeDrawingPadding().padding(20.dp).width(if (tv) 330.dp else if (low()) 620.dp else 340.dp).then(if (tv) Modifier else Modifier.clickable(remember { MutableInteractionSource() }, null) {}).then(if (tv) Modifier.pane(RoundedCornerShape(26.dp)) { .94f } else Modifier.clip(RoundedCornerShape(32.dp)).background(brand.sheet)), color = Color.Transparent, contentColor = color.onSurface) { InPane { PinBody(m, a) } } } }
        if (tv) TvScale(box) else box()
    } } }

/** Pantalla baja (móvil apaisado): el teclado va al lado del título, no debajo. */
@Composable private fun low() = !LocalTv.current && with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 520.dp
@Composable private fun PinBody(m: AppModel, a: PinAsk) {
    val g = m.guard; val tv = LocalTv.current; var step by remember { mutableStateOf(if (a.fresh) Ask.NEW else Ask.PIN) }; var pin by remember { mutableStateOf("") }; var first by remember { mutableStateOf("") }; var word by remember { mutableStateOf("") }; var err by remember { mutableStateOf("") }; var left by remember { mutableLongStateOf(g.wait) }
    val scope = rememberCoroutineScope(); val shake = remember { Animatable(0f) }; val h = LocalHapticFeedback.current; val hop = motion.fastSpatialSpec<Float>()
    LaunchedEffect(err) { while (g.wait > 0) { left = g.wait; delay(500) }; if (left > 0) { left = 0; err = "" } }
    fun close() { if (m.ask === a) m.ask = null }
    fun bad(t: String) { err = t; pin = ""; h.performHapticFeedback(HapticFeedbackType.Reject); scope.launch { shake.snapTo(14f); shake.animateTo(0f, hop) } }
    fun done() { close(); a.then() }
    fun full() { when (step) {
        Ask.PIN -> if (g.enter(pin, a.key)) done() else bad(if (g.wait > 0) "Demasiados intentos." else "El PIN no es correcto.")
        Ask.NEW -> { first = pin; pin = ""; err = ""; step = Ask.AGAIN }
        Ask.AGAIN -> if (pin == first) { val old = m.store.settings.pinWord.isNotEmpty(); g.set(pin); g.enter(pin, AJUSTES); if (old) { m.say("PIN guardado"); done() } else step = Ask.WORD } else { step = Ask.NEW; bad("No coinciden. Empieza de nuevo.") }
        else -> {} } }
    fun put(d: Int) { if (left > 0 || pin.length >= 4) return; if (d < 0) { pin = pin.dropLast(1); return }; err = ""; pin += d; if (pin.length == 4) scope.launch { delay(120); full() } }
    val low = low(); val pad = step == Ask.PIN || step == Ask.NEW || step == Ask.AGAIN
    val keys = if (!pad) Modifier else Modifier.onPreviewKeyEvent { e -> val i = DIGITS.indexOf(e.key).let { if (it < 0) PAD.indexOf(e.key) else it }; val del = e.key == Key.Backspace || e.key == Key.Delete; if (i < 0 && !del) false else { if (e.type == KeyEventType.KeyDown) put(if (del) -1 else i); true } }
    val fr = remember { FocusRequester() }; val win = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(win, pad) { repeat(10) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } }
    val title: @Composable () -> Unit = {
        Text(when (step) { Ask.PIN -> "Escribe el PIN"; Ask.NEW -> "Crea un PIN"; Ask.AGAIN -> "Repite el PIN"; Ask.WORD -> "Palabra de recuperación"; Ask.FORGOT -> "Recuperar el acceso" }, style = type.headlineSmallEmphasized, textAlign = TextAlign.Center)
        val note = when (step) { Ask.PIN -> a.why; Ask.NEW -> "Cuatro cifras. Lo tendrán todos los dispositivos de tu cuenta.".takeIf { m.sync.on } ?: "Cuatro cifras."; Ask.WORD -> "Sirve para quitar el PIN si lo olvidas."; Ask.FORGOT -> if (m.store.settings.pinWord.isNotEmpty()) "Escribe tu palabra de recuperación y se quitará el PIN." else if (m.sync.on) "Entra en viniptv.macxado.wtf y pulsa «Quitar el PIN»." else "No hay palabra de recuperación ni cuenta conectada. Solo puedes quitarlo borrando los datos de la app."; else -> "" }
        if (note.isNotEmpty()) Text(note, Modifier.padding(top = 6.dp), color.onSurfaceVariant, style = type.bodyMedium, textAlign = TextAlign.Center)
    }
    val dots: @Composable () -> Unit = {
            Row(Modifier.padding(top = 20.dp).graphicsLayer { translationX = shake.value.dp.toPx() }.clearAndSetSemantics { contentDescription = "${pin.length} de 4 cifras" }, Arrangement.spacedBy(16.dp)) { repeat(4) { i -> val on = i < pin.length; val z by animateDpAsState(if (on) 16.dp else 12.dp, motion.fastSpatialSpec(), label = "cifra")
                Box(Modifier.size(18.dp), Alignment.Center) { Box(Modifier.size(z).then(if (on) Modifier.background(color.primary, CircleShape) else Modifier.border(2.dp, color.outline, CircleShape))) } } }
            Text(if (left > 0) "Espera ${(left + 999) / 1000} s para volver a intentarlo." else err, Modifier.padding(top = 10.dp).heightIn(min = 20.dp), color.error, style = type.bodyMedium, textAlign = TextAlign.Center)
    }
    val keypad: @Composable () -> Unit = {
            Column(Modifier.padding(top = if (low) 0.dp else 8.dp), Arrangement.spacedBy(8.dp)) { for (r in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-2, 0, -1))) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { r.forEach { d -> if (d == -2) Spacer(Modifier.weight(1f)) else PadKey(d, low, Modifier.weight(1f).then(if (tv && d == 5) Modifier.focusRequester(fr) else Modifier)) { put(d) } } } }
    }
    val forgot: @Composable () -> Unit = {
            if (step == Ask.PIN) Act("He olvidado el PIN", Modifier.padding(top = 12.dp), soft = true) { err = ""; step = Ask.FORGOT }
    }
    Column(keys.then(if (pad && !tv) Modifier.focusRequester(fr).focusable() else Modifier).verticalScroll(rememberScrollState()).padding(if (tv) 20.dp else 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pad && low) Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { title(); dots(); forgot() }; Box(Modifier.weight(1.1f)) { keypad() } }
        else { title(); if (pad) { dots(); keypad(); forgot() } else {
            val need = step == Ask.WORD || m.store.settings.pinWord.isNotEmpty()
            if (need) { Spacer(Modifier.height(16.dp)); Box(Modifier.focusRequester(fr)) { Field("Palabra", word) { word = it; err = "" } } }
            if (left > 0 || err.isNotEmpty()) Text(if (left > 0) "Espera ${(left + 999) / 1000} s para volver a intentarlo." else err, Modifier.padding(top = 10.dp), color.error, style = type.bodyMedium)
            Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) {
                if (step == Ask.WORD) { Act("Sin palabra", soft = true) { done() }; Act("Guardar", enabled = word.isNotBlank()) { g.word(word); m.say("PIN guardado"); done() } }
                else { Act("Volver", if (need) Modifier else Modifier.focusRequester(fr), soft = true) { err = ""; step = Ask.PIN }; if (need) Act("Quitar el PIN", enabled = word.isNotBlank() && left <= 0) { if (g.recover(word)) { close(); m.say("PIN quitado. Puedes crear otro en Ajustes") } else bad(if (g.wait > 0) "Demasiados intentos." else "No es esa palabra.") } }
            }
        } }
    }
}
@Composable private fun PadKey(d: Int, low: Boolean, modifier: Modifier, click: () -> Unit) { val src = remember { MutableInteractionSource() }; val down by src.collectIsPressedAsState(); val foc by src.collectIsFocusedAsState(); val tv = LocalTv.current; val lit = tv && foc; val corner by animateDpAsState(if (down) 10.dp else if (tv) 14.dp else 22.dp, motion.fastSpatialSpec(), label = "tecla"); val h = LocalHapticFeedback.current
    Box(modifier.height(if (tv) 44.dp else if (low) 56.dp else 60.dp).glow(lit, RoundedCornerShape(corner), if (d < 0) Color.Transparent else color.onSurface.copy(alpha = .08f)).clickable(src, if (tv) null else LocalIndication.current, role = Role.Button) { h.performHapticFeedback(HapticFeedbackType.KeyboardTap); click() }, Alignment.Center) {
        if (d < 0) Icon(Icons.AutoMirrored.Rounded.Backspace, "Borrar", Modifier.size(24.dp)) else Text("$d", style = type.headlineSmallEmphasized.copy(fontFeatureSettings = TNUM)) } }

/** En lugar de lo que está cerrado con PIN. Lo pide nada más llegar. */
@Composable fun ShutPane(m: AppModel, auto: Boolean = true) { LaunchedEffect(auto) { if (auto) { delay(150); m.openSettings() } }; val fr = remember { FocusRequester() }; if (LocalTv.current) LaunchedEffect(Unit) { withFrameNanos {}; runCatching { fr.requestFocus() } }
    Column(Modifier.fillMaxSize().padding(horizontal = if (LocalTv.current) 28.dp else 20.dp, vertical = 48.dp)) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(32.dp), tint = color.onSurfaceVariant); Text("Ajustes", Modifier.padding(top = 14.dp), style = type.headlineMediumEmphasized)
        Text(if (m.kid) "Estás en un perfil infantil. Escribe el PIN para entrar." else "Escribe el PIN para entrar.", Modifier.padding(top = 6.dp), color.onSurfaceVariant, style = type.bodyLarge)
        Row(Modifier.padding(top = 22.dp), Arrangement.spacedBy(10.dp)) { Act("Escribir el PIN", Modifier.focusRequester(fr)) { m.openSettings() }; if (m.store.settings.many) Act("Cambiar de perfil", soft = true) { m.pb.stop(); m.choosing = true } }
    } }
@Composable fun LockMark(m: AppModel, c: Channel, size: Dp = 14.dp) { if (m.src.lockOf(c) != null) Icon(Icons.Rounded.Lock, "Bloqueado", Modifier.size(size), tint = color.onSurfaceVariant) }

/* ---- Claves de API ---- */
private class KeyRow(val name: String, val what: String, val get: (Settings) -> String, val put: (Settings, String) -> Settings)
private val KEYS = listOf(KeyRow("TMDB", "Imágenes, sinopsis, reparto, Top 10 y recomendaciones.", { it.tmdb }, { s, v -> s.copy(tmdb = v) }), KeyRow("OMDb", "Notas de IMDb y Rotten Tomatoes. Necesita también la de TMDB.", { it.omdb }, { s, v -> s.copy(omdb = v) }), KeyRow("OpenSubtitles", "Subtítulos de internet para películas y series.", { it.osub }, { s, v -> s.copy(osub = v) }))
fun keyCount(s: Settings) = KEYS.count { it.get(s).isNotEmpty() }

@Composable fun KeysScreen(m: AppModel) {
    val tv = LocalTv.current; val st = rememberScrollState(); val scope = rememberCoroutineScope(); val clip = LocalClipboardManager.current; val v = remember { KEYS.map { it.get(m.store.settings) }.toMutableStateList() }; val say = remember { mutableStateListOf("", "", "") }; var busy by remember { mutableStateOf(false) }
    fun check() { busy = true; scope.launch { val r = coroutineScope { KEYS.indices.map { i -> async { val k = v[i]; if (k.isEmpty()) "" else m.extra.check(i, k) } }.awaitAll() }
        r.forEachIndexed { i, e -> val refused = e.startsWith("El servicio no acepta"); say[i] = if (v[i].isEmpty()) "" else e.ifEmpty { OK }; if (!refused) m.store.update { KEYS[i].put(it, v[i]) } }
        busy = false; m.say(if (r.all { it.isEmpty() }) (if (v.all { it.isEmpty() }) "Sin claves" else "Claves guardadas") else "Revisa las claves") } }
    fun help() { m.sheet = Sheet("Cómo conseguir las claves", listOf("TMDB" to "https://www.themoviedb.org/settings/api", "OMDb" to "https://www.omdbapi.com/apikey.aspx", "OpenSubtitles" to "https://www.opensubtitles.com/consumers").let { l -> if (tv) listOf(Option("Cerrar", main = true)) else l.map { (n, u) -> Option("Abrir $n", icon = Icons.Rounded.Language) { if (!m.host.open(u)) m.say("No hay ningún navegador instalado") } } },
        body = "Son gratuitas y personales.\n\n• TMDB: crea una cuenta en themoviedb.org y pide la clave en Ajustes › API.\n• OMDb: pídela en omdbapi.com. Llega por correo y se activa con su enlace.\n• OpenSubtitles: crea una cuenta en opensubtitles.com y añade una aplicación en API consumers." + if (tv && m.sync.on) "\n\nMás cómodo: escríbelas en viniptv.macxado.wtf y llegan solas a esta TV." else "") }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp, start = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("Claves de API", Modifier.weight(1f)) }
        Column(Modifier.weight(1f).imePadding().bar(st).verticalScroll(st).padding(horizontal = 20.dp).widthIn(max = 560.dp).navigationBarsPadding(), Arrangement.spacedBy(14.dp)) {
            Text("Opcional. Con tus propias claves, las películas y series ganan imágenes, reparto, notas, recomendaciones y subtítulos.", color = color.onSurfaceVariant, style = type.bodyLarge)
            Act("Cómo conseguir las claves", soft = true) { help() }
            KEYS.forEachIndexed { i, k -> Column { Field(k.name, v[i], type_ = KeyboardType.Ascii, trail = if (tv) null else ({ RoundIcon(Icons.Rounded.ContentPaste, "Pegar la clave de ${k.name}") { clip.getText()?.text?.trim()?.let { v[i] = it; say[i] = "" } } })) { v[i] = it.filter { c -> !c.isWhitespace() }; say[i] = "" }
                val t = say[i]; Text(t.ifEmpty { k.what }, Modifier.padding(start = 16.dp, end = 16.dp, top = 5.dp), if (t.isEmpty()) color.onSurfaceVariant else if (t == OK) color.primary else color.error, style = type.bodySmall) } }
            Act(if (busy) "Comprobando…" else "Guardar y comprobar", Modifier.padding(top = 4.dp).fillMaxWidth(), big = true, enabled = !busy) { check() }
            Text((if (m.sync.on) "Se guardan cifradas en tu cuenta y sirven en todos tus dispositivos. " else "Se guardan solo en este dispositivo. ") + "A estos servicios se les envía el título de lo que abres, nunca tu lista.", color = color.onSurfaceVariant, style = type.bodySmall)
            Text(CREDIT, Modifier.padding(bottom = 28.dp), color.onSurfaceVariant, style = type.bodySmall)
        }
    }
}
private const val OK = "Funciona."
/** Lo exige TMDB, con estas palabras. */
const val CREDIT = "Esta aplicación usa la API de TMDB, pero no está avalada ni certificada por TMDB."

/* ---- Ficha: lo que añade TMDB ---- */
/** Lo del proveedor manda; lo que falta sale de TMDB. */
fun Detail.with(i: Info?): Detail = if (i == null) this else copy(plot = plot.ifEmpty { i.plot }, genre = genre.ifEmpty { i.genre }, dir = dir.ifEmpty { i.dir }, y = y.ifEmpty { i.y }, dur = if (dur > 0) dur else i.dur, backdrop = if (backdrop.isEmpty() || backdrop == l) i.back.ifEmpty { backdrop } else backdrop, l = l.ifEmpty { i.pic }, r = if (r > 0) r else i.r, yt = yt.ifEmpty { i.yt })

@Composable fun CastRow(m: AppModel, l: List<Person>, modifier: Modifier = Modifier) { val st = rememberLazyListState(); val tv = LocalTv.current; val w = if (tv) 62.dp else 76.dp
    Column(modifier) { Text("Reparto", Modifier.padding(bottom = 10.dp), style = type.titleMediumEmphasized)
        LazyRow(Modifier.sideways(st), st, horizontalArrangement = Arrangement.spacedBy(if (tv) 9.dp else 14.dp)) { items(l, { it.id }) { p -> val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
            Column(Modifier.width(w).clickable(src, if (tv) null else LocalIndication.current, role = Role.Button, onClickLabel = "Ver lo que hay de ${p.n}") { m.pages += Page.Cast(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(w).border(3.dp, if (lit) color.primary else Color.Transparent, CircleShape).padding(if (tv) 4.dp else 0.dp)) { Portrait(p) }
                Text(p.n, Modifier.padding(top = 6.dp), if (tv && !lit) color.secondary else Color.Unspecified, style = type.labelMediumEmphasized, maxLines = 2, textAlign = TextAlign.Center)
                if (!tv && p.role.isNotEmpty()) Line(p.role, type.bodySmall, color.onSurfaceVariant, align = TextAlign.Center)
            } } } } }
@Composable private fun Portrait(p: Person) = Box(Modifier.fillMaxSize().clip(CircleShape).background(color.surfaceContainerHighest), Alignment.Center) { Text(initials(p.n), Modifier.clearAndSetSemantics {}, color.onSurfaceVariant, style = type.titleMediumEmphasized); if (p.pic.isNotEmpty()) AsyncImage(p.pic, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -.5f)) }

/** Lo que hay en la lista de un actor o director. */
@Composable fun CastScreen(m: AppModel, pg: Page.Cast) { val tv = LocalTv.current; val g = rememberLazyGridState(); var err by remember { mutableStateOf("") }; var turn by remember { mutableIntStateOf(0) }; val fr = remember { FocusRequester() }
    LaunchedEffect(pg, turn) { if (pg.hits != null) return@LaunchedEffect; err = ""; try { pg.hits = m.extra.with(pg.who) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("TMDB", e); err = e.message ?: "No se pudo cargar" } }
    val l = pg.hits; if (tv) LaunchedEffect(l) { if (!l.isNullOrEmpty() && pg.last.isEmpty()) { withFrameNanos {}; runCatching { fr.requestFocus() } } }
    LazyVerticalGrid(GridCells.Adaptive(if (tv) 116.dp else if (PC) 150.dp else 108.dp), Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().bar(g), g, PaddingValues(if (tv) 48.dp else 20.dp, 8.dp, if (tv) 40.dp else 20.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 18.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.padding(top = if (tv) 20.dp else 0.dp)) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.offset(x = (-12).dp)) { m.back() }
            Row(Modifier.padding(top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Box(Modifier.size(if (tv) 72.dp else 84.dp)) { Portrait(pg.who) }; Column { Text(pg.who.n, style = if (tv) type.headlineMediumEmphasized else type.headlineLargeEmphasized); if (!l.isNullOrEmpty()) Text(many(l.size, "título en tu lista", "títulos en tu lista"), Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodyLarge) } } } }
        if (err.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Blank("No se pudo cargar", err, action = "Reintentar") { turn++ } }
        else if (l == null) item(span = { GridItemSpan(maxLineSpan) }) { Loading(Modifier.fillMaxWidth().height(260.dp)) }
        else if (l.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Blank("Sin títulos", "En tu lista no hay nada más con ${pg.who.n}.") }
        else items(l, { it.kind + it.it.id }) { f -> PosterCard(f.it, m.isFav(f.kind, f.it), pg.last == f.kind + f.it.id, { m.toggleFav(f.kind, f.it) }, if (f === l[0]) Modifier.focusRequester(fr) else Modifier, res = m.res(f.it)) { pg.last = f.kind + f.it.id; m.openInfo(f.kind, f.it) } }
    } }

/** «Top 10 de hoy» lleva su puesto; el resto, carátulas sin más. */
@Composable fun ShelfRow(m: AppModel, kind: String, s: Shelf, st: LibState, first: Modifier, modifier: Modifier = Modifier) { val ls = rememberLazyListState(); val tv = LocalTv.current; val w = if (tv) 116.dp else if (PC) 150.dp else 116.dp
    Column(modifier) { Text(s.title, Modifier.padding(bottom = 12.dp), style = type.titleLargeEmphasized)
        LazyRow(Modifier.bleed(20.dp, if (tv) 40.dp else 20.dp).sideways(ls), ls, contentPadding = PaddingValues(20.dp, if (tv) 6.dp else 0.dp, if (tv) 40.dp else 20.dp, if (tv) 6.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 18.dp else 12.dp)) { itemsIndexed(s.items, { _, x -> x.id }) { i, x ->
            Row(verticalAlignment = Alignment.Top) {
                if (s.ranked) Text("${i + 1}", Modifier.padding(end = 6.dp, top = w * 1.5f - (if (tv) 58.dp else 64.dp)).semantics { contentDescription = "Puesto ${i + 1}" }, color.onSurfaceVariant, style = type.displayMediumEmphasized.copy(fontFeatureSettings = TNUM))
                PosterCard(x, m.isFav(kind, x), st.last == s.title + x.id, { m.sheet = Sheet(x.n, listOf(Option(if (m.isFav(kind, x)) "Quitar de favoritos" else "Añadir a favoritos", icon = if (m.isFav(kind, x)) Icons.Rounded.Star else Icons.Rounded.StarBorder) { m.toggleFav(kind, x) })) }, Modifier.width(w).then(if (i == 0) first else Modifier), res = m.res(x)) { st.last = s.title + x.id; m.openInfo(kind, x) }
            } } } }
}
