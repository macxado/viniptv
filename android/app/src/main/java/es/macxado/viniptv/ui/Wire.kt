package es.macxado.viniptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*
import kotlinx.coroutines.CancellationException

/** Poner o cambiar el archivo de WireGuard: del dispositivo, del portapapeles o, en la tele, desde el móvil. Lo usan la página de la lista y su alta. */
@Composable fun WirePick(m: AppModel, has: Boolean, first: Modifier = Modifier, phone: (() -> Unit)? = null, put: (Wire) -> Unit) {
    val tv = LocalTv.current; val clip = LocalClipboardManager.current; var err by remember { mutableStateOf("") }
    fun take(name: String, text: String) { err = ""; try { put(Wire.of(name, text)) } catch (e: IllegalArgumentException) { err = e.message + "." } }
    val open = rememberOpen({ err = it }, ::take)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (phone != null) Act("Con el móvil", first, Icons.Rounded.QrCode2, click = phone)
            if (open != null) Act(if (has) "Cambiar archivo" else "Elegir archivo", if (phone == null) first else Modifier, Icons.Rounded.FolderOpen, soft = true) { err = ""; open() }
            if (!tv) Act("Pegar", icon = Icons.Rounded.ContentPaste, soft = true) { val t = clip.getText()?.text.orEmpty(); if (t.isBlank()) err = "No has copiado ninguna configuración." else take("WireGuard", t) }
        }
        if (err.isNotEmpty()) Text(err, Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color.errorContainer).padding(16.dp), color.onErrorContainer, style = type.bodyLarge)
    }
}

/** Guardarlo en la cuenta, para que llegue solo a los demás dispositivos. */
@Composable fun WireShare(on: Boolean, modifier: Modifier = Modifier, put: (Boolean) -> Unit) = Row(modifier.fillMaxWidth().tvRing(MaterialTheme.shapes.medium).clip(MaterialTheme.shapes.medium).clickable { put(!on) }.semantics { toggleableState = ToggleableState(on); role = Role.Switch }.heightIn(min = 56.dp).padding(vertical = 6.dp, horizontal = if (LocalTv.current) 12.dp else 0.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    ShareText(on) }
@Composable private fun RowScope.ShareText(on: Boolean) { Column(Modifier.weight(1f)) { Text("En todos mis dispositivos", style = type.titleMedium); Text(if (on) "Guardado y cifrado en tu cuenta. Si dos dispositivos lo usan a la vez, se cortan: pon en cada uno su archivo." else "Ahora solo está en este dispositivo.", Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall) }; Switch(on, null) }

/** El túnel de una lista: cuál es, si está en uso y si funciona. */
@Composable fun WireScreen(m: AppModel, pg: Page.Tunnel) {
    val p = m.store.playlist(pg.id) ?: return; val w = m.wires.of(p.id); val all = m.wires.everywhere(p.id); val tv = LocalTv.current; val st = rememberScrollState(); val fr = remember { FocusRequester() }
    var turn by remember { mutableIntStateOf(0) }; var say by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    LaunchedEffect(w, turn) { say = null; if (w == null || !w.on || LocalClockStill) return@LaunchedEffect
        say = try { true to "Funciona. El servidor de la lista responde en ${m.wires.test(w, p)} ms." } catch (e: CancellationException) { throw e } catch (e: Exception) { false to (e as? WireDown ?: WireDown("No se pudo comprobar")).message + "." } }
    if (tv) LaunchedEffect(w == null) { withFrameNanos {}; runCatching { fr.requestFocus() } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp, start = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("WireGuard", Modifier.weight(1f)) }
        Column(Modifier.weight(1f).bar(st).verticalScroll(st).padding(horizontal = 20.dp).widthIn(max = 560.dp).navigationBarsPadding(), Arrangement.spacedBy(16.dp)) {
            Text("Con WireGuard, todo lo de «${p.name}» va por tu VPN: canales, guía, logos, películas y descargas. Lo demás sigue por tu conexión de siempre.", color = color.onSurfaceVariant, style = type.bodyLarge)
            if (w != null) Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(color.surfaceContainerHigh).padding(20.dp)) {
                Line(w.name, type.titleLargeEmphasized); if (w.server.isNotEmpty()) Line(w.server, type.bodyMedium, color.onSurfaceVariant)
                Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    val s = say; val tint = if (!w.on) color.onSurfaceVariant else if (s == null) color.secondary else if (s.first) color.primary else color.error
                    Icon(if (!w.on) Icons.Rounded.LinkOff else if (s == null) Icons.Rounded.Sync else if (s.first) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, Modifier.size(22.dp), tint)
                    Text(if (!w.on) "Desactivado. La lista va por tu conexión de siempre." else s?.second ?: "Comprobando…", color = tint, style = type.bodyLarge)
                }
            }
            if (w != null) {
                Box(Modifier.offset(x = if (tv) 0.dp else (-16).dp).then(if (tv) Modifier else Modifier.layoutWide(32.dp))) { ItemRow((if (tv) Modifier.focusRequester(fr) else Modifier).semantics { toggleableState = ToggleableState(w.on); role = Role.Switch }, click = { m.setWire(p, w.turned(!w.on)) }) {
                    Column(Modifier.weight(1f)) { Text("Usar WireGuard en esta lista", style = type.titleMedium); Text("Si el túnel falla, la lista no se abre por otra conexión.", Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall) }; Switch(w.on, null) } }
                if (m.sync.on) Box(Modifier.offset(x = if (tv) 0.dp else (-16).dp).then(if (tv) Modifier else Modifier.layoutWide(32.dp))) { ItemRow(Modifier.semantics { toggleableState = ToggleableState(all); role = Role.Switch }, click = { if (!all) m.wires.share(p.id, true) else m.sheet = Sheet("¿Dejarlo solo aquí?", listOf(Option("Dejarlo solo aquí", danger = true) { m.wires.share(p.id, false) }, Option("Cancelar")), body = "Se quitará de tu cuenta y de tus demás dispositivos. En ellos, «${p.name}» irá por la conexión de siempre.") }) { ShareText(all) } }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Act("Probar", icon = Icons.Rounded.NetworkCheck, enabled = w.on && say != null) { turn++ }
                    Act("Quitar", icon = Icons.Rounded.Delete, soft = true, danger = true) { m.sheet = Sheet("¿Quitar WireGuard de «${p.name}»?", listOf(Option("Quitar", danger = true) { m.setWire(p, null) }, Option("Cancelar")), body = (if (all) "Se quitará de todos tus dispositivos. " else "") + "La lista irá por tu conexión de siempre. Para volver a ponerlo necesitarás el archivo.") }
                }
            }
            WirePick(m, w != null, if (w == null) Modifier.focusRequester(fr) else Modifier, if (tv) ({ m.pages += Page.Pair(p, true) }) else null) { m.setWire(p, it) }
            if (w == null) Text("Es el archivo .conf que te da tu proveedor de VPN o tu propio servidor." + if (m.sync.on) " También puedes ponerlo en viniptv.macxado.wtf, al editar la lista, y llega solo." else "", Modifier.padding(bottom = 28.dp), color.onSurfaceVariant, style = type.bodySmall)
        }
    }
}
/** Las filas llevan su propio margen: aquí se les quita. */
private fun Modifier.layoutWide(by: androidx.compose.ui.unit.Dp) = layout { x, c -> val e = by.roundToPx(); val q = x.measure(c.copy(maxWidth = c.maxWidth + e, minWidth = 0)); layout(c.maxWidth.coerceAtMost(q.width), q.height) { q.place(0, 0) } }
