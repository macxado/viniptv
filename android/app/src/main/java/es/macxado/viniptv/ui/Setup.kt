package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*

/** Rodea de marfil el campo enfocado con el mando. */
@Composable fun Modifier.tvRing(sh: androidx.compose.ui.graphics.Shape): Modifier { if (!LocalTv.current) return this; var f by remember { mutableStateOf(false) }; val fm = LocalFocusManager.current
    // Un campo de texto se queda con arriba y abajo: sin esto no se sale de él con el mando.
    return onPreviewKeyEvent { e -> val d = when (e.key) { Key.DirectionDown -> FocusDirection.Down; Key.DirectionUp -> FocusDirection.Up; else -> null }; d != null && e.type == KeyEventType.KeyDown && fm.moveFocus(d) }.onFocusChanged { f = it.hasFocus }.border(2.dp, if (f) color.primary else androidx.compose.ui.graphics.Color.Transparent, sh) }

val UAS = listOf(
    "VLC" to "VLC/3.0.21 LibVLC/3.0.21", "IPTV Smarters" to "IPTVSmartersPlayer", "TiviMate" to "TiviMate/5.1.6 (Android TV)",
    "Kodi" to "Kodi/21.1 (X11; Linux x86_64) App_Bitness/64 Version/21.1", "okhttp" to "okhttp/4.12.0", "FFmpeg" to "Lavf/60.16.100",
    "Chrome en Windows" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
)
fun uaName(v: String) = UAS.firstOrNull { it.second == v }?.first ?: v
val FORMATS = listOf("auto" to "Automático", "m3u8" to "HLS (.m3u8)", "ts" to "MPEG-TS (.ts)")
internal fun blank(type: String) = Playlist("p" + java.lang.Long.toString(System.currentTimeMillis(), 36), type)

/** Bienvenida: el logo arriba, el símbolo a gran tamaño, que entra y se asienta, y los caminos para empezar. */
@Composable fun Welcome(m: AppModel, wide: Boolean) {
    val drop = remember { Animatable(if (LocalClockStill) 0f else -1f) }; val spec = motion.slowSpatialSpec<Float>(); LaunchedEffect(Unit) { drop.animateTo(0f, spec) }
    BoxWithConstraints(Modifier.fillMaxSize().page().clipToBounds()) {
        // Solo hay sitio para el símbolo grande junto al texto en pantallas anchas; en el móvil, un único logo
        if (wide) ViniPtvLogo(LogoVariant.Icon, Modifier.align(Alignment.CenterEnd).padding(end = maxWidth * .13f).clearAndSetSemantics {}
            .graphicsLayer { translationX = drop.value * 48.dp.toPx(); alpha = (1f + drop.value * 1.2f).coerceIn(0f, 1f) }, maxHeight * .4f)
        val edge = if (LocalTv.current) Modifier.padding(horizontal = 56.dp, vertical = 40.dp) else Modifier.padding(24.dp)
        ViniPtvLogo(LogoVariant.Full, Modifier.topPadding().then(edge).padding(top = if (wide) 0.dp else 20.dp), if (wide) 34.dp else 50.dp)
        Column(Modifier.align(Alignment.BottomStart).navigationBarsPadding().then(edge).widthIn(max = 440.dp)) {
            val tv = LocalTv.current
            // Con la cuenta conectada pero sin listas se dice: si no, parece que el inicio de sesión ha fallado.
            val on = m.sync.on
            Text(if (on) "Cuenta conectada" else "Empezar", style = type.displaySmallEmphasized)
            if (on) Line(m.sync.mail, type.titleMedium, color.secondary, Modifier.padding(top = 12.dp))
            Text(if (on) "Aún no tienes listas: añade la de tu proveedor aquí o en la web de la cuenta." else "Inicia sesión para recuperar tus listas o añade la de tu proveedor.", Modifier.padding(top = 12.dp, bottom = 28.dp), color.onSurfaceVariant, style = type.bodyLarge)
            @Composable fun way(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, first: Boolean = false, go: () -> Unit) = Act(text, Modifier.padding(top = if (first) 0.dp else 10.dp).fillMaxWidth(), icon, big = true, soft = !first, left = true, click = go)
            // En la tele se inicia sesión con un código QR; en el móvil, en el navegador.
            if (!on) way("Iniciar sesión", if (tv) Icons.Rounded.QrCode2 else Icons.Rounded.AccountCircle, true) { m.pages += Page.Link }
            if (tv) way("Móvil con código QR", Icons.Rounded.PhoneAndroid, on) { m.pages += Page.Pair(null) }
            way("Xtream Codes", Icons.Rounded.Dns, on && !tv) { m.pages += Page.Form(blank("xtream"), true) }
            way("Lista M3U", Icons.AutoMirrored.Rounded.PlaylistPlay) { m.pages += Page.Form(blank("m3u"), true) }
            if (on) way("Usar otra cuenta", Icons.AutoMirrored.Rounded.Logout) { m.sheet = Sheet("¿Desconectar de la cuenta?", listOf(Option("Desconectar", danger = true) { m.sync.leave() }, Option("Cancelar"))) }
            if (m.downloads.isNotEmpty()) way("Descargas", Icons.Rounded.Download) { m.pages += Page.Downloads }
        }
    }
}
internal var LocalClockStill = false

@Composable fun FormScreen(m: AppModel, pg: Page.Form) {
    var p by remember(pg) { mutableStateOf(pg.list) }; var err by remember { mutableStateOf("") }; var busy by remember { mutableStateOf<String?>(null) }; var show by remember { mutableStateOf(false) }; var wire by remember(pg) { mutableStateOf(m.wires.of(pg.list.id)) }; var share by remember(pg) { mutableStateOf(if (wire != null) m.wires.everywhere(pg.list.id) else m.sync.on) }
    var more by remember { mutableStateOf(!pg.isNew && (wire != null || pg.list.epgUrl.isNotEmpty() || pg.list.alt.isNotEmpty())) }; var ask by remember { mutableStateOf(false) }
    val x = p.xtream; val general = m.store.settings.ua
    fun send() { err = ""; busy = "Conectando…"; m.save(p, { busy = it }, wire, share && wire != null) { e, code -> busy = null; if (e != null) err = e + if (code == 401 || code == 403) ". Prueba con otro User-Agent." else "." } }
    fun go() {
        p = try { Source.check(p.copy(server = p.server.trim(), user = p.user.trim(), pass = p.pass.trim(), url = p.url.trim(), epgUrl = p.epgUrl.trim(), name = p.name.trim())) } catch (e: IllegalArgumentException) { err = e.message + "."; return }
        val alt = if (!p.xtream && pg.isNew) Source.xtreamFromUrl(p.url) else null
        if (alt == null) return send()
        m.sheet = Sheet("También admite Xtream Codes", listOf(Option("Usar Xtream Codes", main = true) { p = p.copy(type = "xtream", server = alt.first, user = alt.second, pass = alt.third, url = ""); send() }, Option("Seguir con M3U") { send() }), body = "Xtream Codes ofrece mejor guía, fichas y temporadas.")
    }
    Column(Modifier.fillMaxSize().page().safeDrawingPadding().padding(start = if (LocalTv.current) 52.dp else 0.dp)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) { if (!LocalTv.current) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", enabled = busy == null) { m.back() } }
        if (busy != null) return@Column Loading(Modifier.fillMaxSize(), busy)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).widthIn(max = 560.dp), Arrangement.spacedBy(14.dp)) {
            Text(if (pg.isNew) (if (x) "Xtream Codes" else "Lista M3U") else "Editar lista", style = type.headlineLargeEmphasized)
            Text(if (x) "Escribe los datos de tu proveedor. El campo Servidor admite la dirección completa con get.php." else "Escribe la dirección completa de la lista.", color = color.onSurfaceVariant, style = type.bodyLarge, modifier = Modifier.padding(bottom = 6.dp))
            Field("Nombre (opcional)", p.name, "Mi lista") { p = p.copy(name = it) }
            if (x) {
                Field("Servidor", p.server, "http://servidor:puerto", KeyboardType.Uri) { v -> val f = Source.xtreamFromUrl(v); p = if (f != null) p.copy(server = f.first, user = f.second, pass = f.third) else p.copy(server = v) }
                Field("Usuario", p.user, type_ = KeyboardType.Ascii, fill = ContentType.Username) { p = p.copy(user = it) }
                Field("Contraseña", p.pass, type_ = KeyboardType.Password, fill = ContentType.Password, hidden = !show, trail = { RoundIcon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Ocultar contraseña" else "Mostrar contraseña") { show = !show } }) { p = p.copy(pass = it) }
            } else Field("Dirección de la lista", p.url, "http://…/lista.m3u", KeyboardType.Uri) { p = p.copy(url = it) }
            Choice("User-Agent", if (p.ua.isEmpty()) (if (general.isEmpty()) "Predeterminado" else "El general: " + uaName(general)) else uaName(p.ua)) { m.sheet = uaSheet(p.ua, if (general.isEmpty()) "Predeterminado" else "El general de Ajustes", { ask = true }) { p = p.copy(ua = it) } }
            Row(Modifier.fillMaxWidth().tvRing(MaterialTheme.shapes.medium).clip(MaterialTheme.shapes.medium).clickable { more = !more }.heightIn(min = 52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("Más opciones", Modifier.weight(1f), style = type.titleMedium); Icon(if (more) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null) }
            AnimatedVisibility(more) { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (x) Choice("Formato de los canales", FORMATS.first { it.first == p.fmt.ifEmpty { "auto" } }.second) { m.sheet = Sheet("Formato de los canales", FORMATS.map { (k, n) -> Option(n, on = k == p.fmt.ifEmpty { "auto" }) { p = p.copy(fmt = if (k == "auto") "" else k, okFmt = "") } }, body = "Automático prueba HLS y después MPEG-TS.") }
                Field(if (x) "Servidores de reserva" else "Direcciones de reserva", p.alt, "http://otro-servidor:puerto", KeyboardType.Uri) { p = p.copy(alt = it) }
                Text("Separados por comas. Se usan si el principal no responde.", Modifier.padding(horizontal = 16.dp), color.onSurfaceVariant, style = type.bodySmall)
                Field("Guía XMLTV aparte", p.epgUrl, "http://…/guia.xml.gz", KeyboardType.Uri) { p = p.copy(epgUrl = it) }
                if (m.wires.able) Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color.surfaceContainerHigh).padding(16.dp), Arrangement.spacedBy(10.dp)) { val w = wire
                    Text("WireGuard", style = type.titleMedium); Text(if (w == null) "Opcional. Para que esta lista vaya por tu VPN." else w.name + (if (w.server.isEmpty()) "" else ", " + w.server) + if (w.on) "" else ". Desactivado", color = color.onSurfaceVariant, style = type.bodyMedium)
                    WirePick(m, w != null) { wire = it }; if (w != null) { if (m.sync.on) WireShare(share) { share = it }; Act("Quitar", icon = Icons.Rounded.Delete, soft = true, danger = true) { wire = null } } }
            } }
            if (err.isNotEmpty()) Text(err, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color.errorContainer).padding(16.dp), color.onErrorContainer, style = type.bodyLarge)
            Spacer(Modifier.height(4.dp))
        }
        Act(if (pg.isNew) "Añadir lista" else "Guardar cambios", Modifier.padding(20.dp).widthIn(max = 560.dp).fillMaxWidth(), big = true) { go() }
    }
    if (ask) TextAsk("User-Agent propio", p.ua, "Se envía al servidor sin modificar.", { ask = false }) { p = p.copy(ua = it) }
}
fun uaSheet(now: String, first: String, other: () -> Unit, set: (String) -> Unit) = Sheet("User-Agent", listOf(Option(first, on = now.isEmpty()) { set("") }) + UAS.map { (n, v) -> Option(n, v, v == now) { set(v) } } +
    Option("Escribir otro…", if (now.isNotEmpty() && UAS.none { it.second == now }) now else "", now.isNotEmpty() && UAS.none { it.second == now }) { other() }, body = "Identificación enviada al servidor al descargar la lista y al reproducir.")

@Composable fun TextAsk(title: String, value: String, help: String, close: () -> Unit, label: String = "User-Agent", done: (String) -> Unit) {
    var v by remember { mutableStateOf(value) }
    AlertDialog(close, { QuietBar(); Act("Guardar") { done(v.replace(Regex("[\\r\\n]+"), " ").trim()); close() } }, dismissButton = { Act("Cancelar", soft = true, click = close) }, title = { Text(title) }, text = { Column { if (help.isNotEmpty()) { Text(help); Spacer(Modifier.height(16.dp)) }; Field(label, v) { v = it } } }, containerColor = brand.sheet.copy(alpha = if (brand.glass) .9f else 1f))
}
@Composable internal fun Field(label: String, value: String, hint: String = "", type_: KeyboardType = KeyboardType.Text, fill: ContentType? = null, hidden: Boolean = false, trail: (@Composable () -> Unit)? = null, set: (String) -> Unit) =
    TextField(value, set, Modifier.fillMaxWidth().tvRing(MaterialTheme.shapes.medium).then(if (fill != null) Modifier.semantics { contentType = fill } else Modifier), label = { Text(label) }, placeholder = if (hint.isEmpty()) null else ({ Text(hint, color = color.outline) }), singleLine = true, trailingIcon = trail, shape = MaterialTheme.shapes.medium,
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = type_, imeAction = ImeAction.Next, showKeyboardOnFocus = !LocalTv.current),
        colors = TextFieldDefaults.colors(focusedContainerColor = color.surfaceContainerHighest, unfocusedContainerColor = color.surfaceContainerHigh, focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
@Composable private fun Choice(label: String, value: String, click: () -> Unit) = Row(Modifier.fillMaxWidth().tvRing(MaterialTheme.shapes.medium).clip(MaterialTheme.shapes.medium).background(color.surfaceContainerHigh).clickable(onClick = click).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(label, color = color.onSurfaceVariant, style = type.bodySmall); Line(value, type.bodyLarge) }; Icon(Icons.Rounded.UnfoldMore, null, tint = color.onSurfaceVariant)
}
