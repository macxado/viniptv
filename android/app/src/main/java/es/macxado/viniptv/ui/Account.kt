package es.macxado.viniptv.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.PC
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Los mismos tonos apagados y en el mismo orden que en la tele Samsung (ui.TINTS). */
val TINTS = listOf("Arcilla" to Color(0xFF8F5A48), "Salvia" to Color(0xFF5F7360), "Pizarra" to Color(0xFF4D6475), "Arena" to Color(0xFF8A744E), "Vino" to Color(0xFF7A434C), "Ceniza" to Color(0xFF625D56))

/** Foto del perfil sobre su inicial; si no hay o no se puede leer, se ve la inicial. */
@Composable private fun BoxScope.Photo(b64: String?) { if (b64 == null) return
    val c = coil3.compose.LocalPlatformContext.current; val r = remember(b64) { coil3.request.ImageRequest.Builder(c).data(runCatching { java.util.Base64.getDecoder().decode(b64) }.getOrDefault(ByteArray(0))).memoryCacheKey("foto-" + b64.hashCode()).build() }
    coil3.compose.AsyncImage(r, null, Modifier.matchParentSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
@Composable fun Face(p: Profile, size: Dp, photo: String? = null) = Box(Modifier.size(size).clip(CircleShape).background(TINTS.getOrElse(p.c) { TINTS[0] }.second).clearAndSetSemantics {}, Alignment.Center) {
    Text(initials(p.n).take(1), color = Color(0xFFEFE9DF), style = type.titleMediumEmphasized.copy(fontSize = with(LocalDensity.current) { (size * .44f).toSp() }, lineHeight = with(LocalDensity.current) { (size * .5f).toSp() }), maxLines = 1)
    Photo(photo)
}

/** «¿Quién está viendo?» */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun WhoScreen(m: AppModel) {
    val s = m.store.settings; val tv = LocalTv.current; val b = brand; var ask by remember { mutableStateOf(false) }; val fr = remember { FocusRequester() }
    if (tv) LaunchedEffect(Unit) { repeat(20) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } }
    BoxWithConstraints(Modifier.fillMaxSize().page().topPadding().navigationBarsPadding().padding(if (tv) 40.dp else 16.dp), Alignment.Center) {
        val many = s.profs.size > 5; val wide = maxWidth > 600.dp; val w = if (!wide) 124.dp else if (many) 82.dp else if (tv) 108.dp else 128.dp; val sh = RoundedCornerShape(if (wide) 32.dp else 36.dp)
        Column((if (wide) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().widthIn(max = 460.dp)).clip(sh).background(if (b.glass) b.cell else color.surfaceContainer).border(1.dp, if (b.glass) Color.White.copy(alpha = if (b.dark) .16f else .7f) else b.hair, sh).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = if (tv) (if (many) 20.dp else 30.dp) else 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            ViniPtvLogo(LogoVariant.Icon, Modifier.clearAndSetSemantics {}, 40.dp)
            Text("¿Quién está viendo?", Modifier.padding(top = 6.dp), style = if (tv || !wide) type.headlineLargeEmphasized else type.displaySmallEmphasized, textAlign = TextAlign.Center)
            Text("Elige un perfil.", Modifier.padding(top = 6.dp, bottom = if (tv) (if (many) 14.dp else 26.dp) else 32.dp), color.onSurfaceVariant, style = type.bodyLarge, textAlign = TextAlign.Center)
            FlowRow(Modifier.widthIn(max = if (many && wide) 640.dp else 1200.dp), horizontalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 18.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(if (tv) 6.dp else 14.dp)) {
                s.profs.forEach { p -> ProfileCard(p.n, w, if (p.id == s.pid) Modifier.focusRequester(fr) else Modifier, p, m.store.photos[p.id], m.guard.on && (p.id in s.shut || m.kid && p.id != s.pid)) { m.profile(p.id) } }
                if (s.profs.size < 8) ProfileCard("Añadir", w, Modifier, null) { ask = true }
            }
        }
    }
    if (ask) TextAsk("Perfil nuevo", "", "", { ask = false }, "Nombre") { v -> if (v.isNotEmpty()) m.addProfile(v) }
}
/** Su tono, más vivo arriba y casi apagado abajo. Mismas cuentas que ui.pcard en la tele Samsung. */
private fun cardBrush(c: Color): Brush { val t = Tones.of(c); return Brush.linearGradient(listOf(Tones.color(t[0] + 9, t[1] * 1.7, t[2]), Tones.color(t[0] - 21, t[1] * 1.1, t[2]))) }
@Composable private fun ProfileCard(name: String, w: Dp, modifier: Modifier, p: Profile?, photo: String? = null, lock: Boolean = false, click: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val down by src.collectIsPressedAsState(); val lit = LocalTv.current && foc; val k by animateFloatAsState(if (down) .95f else 1f, motion.fastSpatialSpec(), label = "perfil")
    val ring by animateColorAsState(if (lit) color.primary else Color.Transparent, motion.fastEffectsSpec(), label = "anillo"); val r = w * .15f
    Column(modifier.scale(k).clickable(src, null, role = Role.Button, onClick = click), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.border(2.5.dp, ring, RoundedCornerShape(r + 5.dp)).padding(5.dp).size(w, w * 1.27f).clip(RoundedCornerShape(r)).then(if (p != null) Modifier.background(remember(p.c) { cardBrush(TINTS.getOrElse(p.c) { TINTS[0] }.second) }) else Modifier.background(color.surfaceContainerHighest)), Alignment.Center) {
            if (p != null) Text(initials(p.n).take(1), Modifier.clearAndSetSemantics {}, Color(0xFFEFE9DF), style = type.displaySmallEmphasized.copy(fontSize = with(LocalDensity.current) { (w * .46f).toSp() }, lineHeight = with(LocalDensity.current) { (w * .5f).toSp() }), maxLines = 1)
            else Icon(Icons.Rounded.Add, null, Modifier.size(w * .3f), tint = color.onSurfaceVariant)
            Photo(photo)
            if (lock) Icon(Icons.Rounded.Lock, "Pide el PIN", Modifier.align(Alignment.BottomEnd).padding(8.dp).background(Color.Black.copy(alpha = .55f), CircleShape).padding(6.dp).size(14.dp), tint = Color.White)
        }
        Text(name, Modifier.width(w + 10.dp).padding(top = 6.dp), if (lit) color.onSurface else color.secondary, style = if (lit) type.titleMediumEmphasized else type.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Conecta el aparato con un código que se aprueba en la web. En la tele se escanea; en el móvil se abre el navegador. */
@Composable fun LinkScreen(m: AppModel) {
    val tv = LocalTv.current; var turn by remember { mutableIntStateOf(0) }; var code by remember { mutableStateOf<LinkCode?>(null) }; var say by remember { mutableStateOf("Preparando el código…") }; var bad by remember { mutableStateOf(false) }
    fun web() { code?.let { c -> if (!m.host.open(c.url + if (PC || tv) "" else "&a=1")) m.say("No hay ningún navegador instalado") } }
    LaunchedEffect(turn) {
        code = null; bad = false; say = "Preparando el código…"; var miss = 0
        try {
            var old = turn == 0; var c = (if (old) m.linkWait() else null) ?: m.sync.code(m.host.name, m.host.kind(tv)).also { old = false; m.keepLink(it) }; var first = old; code = c; say = "Esperando confirmación…"
            while (true) {
                if (!first) withTimeoutOrNull(2000) { m.seen.receive() }; first = false
                // Una petición que se quedó a medias con la app en segundo plano se abandona al volver; el servidor la repite.
                val r = try { coroutineScope { val ask = async { runCatching { m.sync.state(c.secreto) } }; select { ask.onAwait { it }; m.seen.onReceive { null } }.also { ask.cancel() } }?.getOrThrow()?.also { miss = 0 } ?: continue } catch (e: NetError) { if (++miss > 5) throw e; delay(1000); continue }
                if (r.estado == "espera") continue
                if (r.estado != "ok" && old) { old = false; c = m.sync.code(m.host.name, m.host.kind(tv)); m.keepLink(c); code = c; continue }
                m.keepLink(null); if (r.estado != "ok") { code = null; bad = true; say = "El código ha caducado o ha sido rechazado."; break }
                say = "Cuenta conectada. Sincronizando…"
                // Fuera de esta pantalla: si se cierra a medias, el enlace se completa igual.
                m.scope.launch { try { m.sync.join(r.token, r.correo); m.joined(r.correo) } catch (e: NetError) { m.say("${e.message}. Inténtalo de nuevo."); turn++ } }; break
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Conectar la cuenta", e); code = null; bad = true; say = (e.message ?: "No se pudo conectar") + "." }
    }
    val steps = if (tv) listOf("Escanea el código con el móvil.", "Inicia sesión en tu cuenta de VINIPTV.", "Comprueba el código y pulsa «Conectar».") else listOf("Abre la web e inicia sesión.", "Comprueba el código y pulsa «Conectar».", "Vuelve a la app.")
    val body: @Composable ColumnScope.() -> Unit = {
        Text("Conectar la cuenta", style = type.displaySmallEmphasized)
        steps.forEachIndexed { i, t -> Row(Modifier.padding(top = if (i == 0) 22.dp else 10.dp)) { Text("${i + 1}", Modifier.width(26.dp), color.onSurfaceVariant, style = type.bodyLargeEmphasized); Text(t, color = color.secondary, style = type.bodyLarge) } }
        Text(code?.codigo.orEmpty(), Modifier.padding(top = 26.dp), style = type.displaySmallEmphasized.copy(fontFeatureSettings = TNUM), maxLines = 1)
        Text(say, Modifier.padding(top = 6.dp).heightIn(min = 48.dp), if (bad) color.error else color.onSurfaceVariant, style = type.titleMedium)
    }
    if (tv) Row(Modifier.fillMaxSize().page().padding(horizontal = 80.dp), Arrangement.spacedBy(64.dp), Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(300.dp).clip(RoundedCornerShape(28.dp)).background(if (code != null) color.primary else color.surfaceContainer), Alignment.Center) { code?.let { Qr(it.url, Modifier.fillMaxSize().padding(26.dp)) } ?: if (!bad) Loading() else Unit }
            Text(code?.let { "o entra en ${it.web}" }.orEmpty(), Modifier.padding(top = 14.dp), color.onSurfaceVariant, style = type.bodyMedium)
        }
        Column(Modifier.weight(1f)) { body(); Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) { if (bad) Act("Otro código") { turn++ }; Act("Cancelar") { m.back() } } }
    } else Column(Modifier.fillMaxSize().page().topPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).widthIn(max = 560.dp)) {
        RoundIcon(Icons.Rounded.ArrowBack, "Volver", Modifier.padding(8.dp)) { m.back() }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) { body(); Spacer(Modifier.height(20.dp)); if (bad) Act("Otro código", Modifier.fillMaxWidth(), big = true) { turn++ } else Act("Abrir la web", Modifier.fillMaxWidth(), big = true, enabled = code != null) { web() } }
    }
}
