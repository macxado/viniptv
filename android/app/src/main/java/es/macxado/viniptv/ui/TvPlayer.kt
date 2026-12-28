package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.delay

private class Btn(val id: String, val icon: ImageVector, val label: String, val zone: Int, val big: Boolean = false, val off: Boolean = false, val act: () -> Unit)
private enum class At { NONE, SEEK, ACTS }
private enum class Panel { NONE, CHANNELS, GROUPS }

/**
 * Reproductor con mando. En directo: arriba y abajo cambian de canal, izquierda abre la lista y OK, los mandos.
 * En películas y series: izquierda y derecha avanzan, OK pausa y abajo baja a los botones.
 */
@Composable fun TvPlayer(m: AppModel, s: TvState) {
    val p = m.pb.play ?: return; val pb = m.pb; val live = p.mode == Mode.LIVE; val now = rememberNow(); m.epg.version
    val fr = remember { FocusRequester() }; LaunchedEffect(Unit) { repeat(20) { withFrameNanos {}; if (runCatching { fr.requestFocus() }.getOrDefault(false)) return@LaunchedEffect } }
    var hud by remember { mutableStateOf(true) }; var at by remember { mutableStateOf(At.NONE) }; var sel by remember { mutableStateOf("pp") }; var poke by remember { mutableIntStateOf(0) }
    var panel by remember { mutableStateOf(Panel.NONE) }; var li by remember { mutableIntStateOf(0) }; var gi by remember { mutableIntStateOf(0) }
    var soon by remember { mutableStateOf<Channel?>(null) }; var target by remember { mutableStateOf<Long?>(null) }; var fix by remember { mutableIntStateOf(0) }; var reps by remember { mutableIntStateOf(0) }
    val ch = soon ?: p.channel; val pr = p.prog ?: ch?.let { m.epg.at(it, now) }; val first = pr?.takeIf { live && ch != null && m.src.canArchive(ch, it, now) }

    LaunchedEffect(poke, hud, at, pb.state, m.sheet, target == null) { if (hud && pb.state == PState.PLAYING && m.sheet == null && target == null) { delay(if (at == At.NONE) 5000 else 8000); hud = false; at = At.NONE } }
    LaunchedEffect(p.name, p.vod?.id) { hud = true; poke++ }
    // El cambio de canal y el salto esperan un instante, para poder pasar varios seguidos sin abrir cada uno.
    LaunchedEffect(soon) { soon?.let { delay(350); m.tune(it); soon = null } }
    LaunchedEffect(target) { target?.let { delay(600); pb.seek(it); target = null; reps = 0 } }
    LaunchedEffect(ch?.k) { ch?.let { m.epg.want(it) } }
    LaunchedEffect(pb.state) { if (pb.state != PState.ERROR) fix = 0 }

    val chans = remember(m.gid, m.src.live, m.src.view, panel) { m.zap.ifEmpty { m.src.channels(Source.ALL) } }; val rows = rememberGroupRows(m)
    fun show(a: At = at) { hud = true; at = a; poke++ }
    fun hide() { hud = false; at = At.NONE }
    fun openList() { li = chans.indexOfFirst { it.k == ch?.k }.coerceAtLeast(0); hide(); panel = Panel.CHANNELS }
    fun step(d: Int) { val l = if (m.gid == Source.RECENT) m.src.channels(Source.ALL) else chans; soon = m.nextFree(l, l.indexOfFirst { it.k == (soon ?: ch)?.k }, d) ?: return; show(At.NONE) }
    fun nudge(d: Int, rep: Boolean) { reps = if (rep) reps + 1 else 0; val by = m.store.settings.seekStep * 1000L * (1 + reps / 6).coerceAtMost(12); target = ((target ?: pb.position) + d * by).coerceIn(0, (pb.duration - 2000).coerceAtLeast(0)); show(At.SEEK) }
    fun last() { m.store.user.recent.getOrNull(1)?.let { m.src.byKey[it] }?.takeIf(m.src::free)?.let { soon = it; show(At.NONE) } }
    fun more() { val c = ch; m.sheet = Sheet("Más opciones", buildList {
        add(Option("Información de la emisión", icon = Icons.Rounded.Analytics) { m.sheet = Sheet("Información de la emisión", facts = pb.facts(), sub = p.name) })
        if (live) add(Option("Emisiones alternativas", if (p.via != null) "En uso" else "", icon = Icons.Rounded.SwapHoriz) { m.chooseCopy() })
        add(Option("Temporizador", m.napText(), icon = Icons.Rounded.Bedtime) { m.chooseNap() })
        if (p.vod == null) add(Option("Imagen", icon = Icons.Rounded.AspectRatio) { picture(m) })
        if (live && c != null && pr != null) add(Option("Detalles del programa", pr.title, icon = Icons.Rounded.Info) { m.showProgramme(c, pr) })
        if (p.vod == null && c != null && c.a > 0) add(Option("Programas anteriores", m.daysText(c), icon = Icons.Rounded.History) { m.showArchive(c) })
    }) }
    val paused = pb.state == PState.PAUSED || pb.state == PState.ERROR || pb.state == PState.ENDED
    val btns = buildList {
        add(Btn("audio", Icons.Rounded.GraphicEq, "Audio", 0) { tracks(m, AUDIO) }); add(Btn("subs", if (pb.subsOn || m.subOn) Icons.Rounded.Subtitles else Icons.Rounded.SubtitlesOff, "Subtítulos", 0) { tracks(m, TEXT) })
        if (p.vod == null && ch != null) { val f = m.isFav(ch); add(Btn("fav", if (f) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (f) "Quitar de favoritos" else "Añadir a favoritos", 0) { m.toggleFav(ch) }) } else add(Btn("img", Icons.Rounded.AspectRatio, "Imagen", 0) { picture(m) })
        if (live) add(Btn("rew", Icons.Rounded.Replay, "Ver desde el principio", 1, off = first == null) { if (first != null) m.playArchive(ch!!, first) else m.say(if (ch != null && ch.a > 0) "Este programa aún no está disponible desde el principio" else "Este canal no admite retroceso") })
        else add(Btn("rew", Icons.Rounded.FastRewind, "Retroceder", 1) { nudge(-1, false); at = At.ACTS })
        add(Btn("pp", if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (pb.state == PState.ERROR) "Reintentar" else if (paused) "Reanudar" else "Pausar", 1, big = true) { pb.toggle() })
        if (live) add(Btn("ffw", Icons.Rounded.SkipNext, "Volver al directo", 1, off = !pb.lagging) { if (pb.lagging) pb.toLive() else m.say("Ya se está reproduciendo en directo") }) else add(Btn("ffw", Icons.Rounded.FastForward, "Avanzar", 1) { nudge(1, false); at = At.ACTS })
        if (p.mode == Mode.ARCHIVE) { add(Btn("next", Icons.Rounded.SkipNext, "Programa siguiente", 1) { m.nextProgramme() }); add(Btn("live", Icons.Rounded.LiveTv, "Volver al directo", 2) { m.tune(ch!!) }) }
        if (p.vod == null && (ch?.a ?: 0) > 0) add(Btn("past", Icons.Rounded.EventRepeat, "Programas anteriores", 2) { m.showArchive(ch!!) })
        p.vod?.next?.let { n -> add(Btn("next", Icons.Rounded.SkipNext, "Siguiente, E${n.e}", 1) { m.nextEpisode() }) }
        if (p.vod == null) { add(Btn("list", Icons.AutoMirrored.Rounded.ViewList, "Lista de canales", 2) { openList() }); add(Btn("guide", Icons.Rounded.ViewTimeline, "Guía de TV", 2) { toGuide(m) }) }
        add(Btn("more", Icons.Rounded.MoreHoriz, "Más opciones", 2) { more() })
    }
    fun key(e: Press): Boolean {
        if (m.napSoon && e.k == K.OK && panel == Panel.NONE) { m.stayAwake(); return true }
        if (panel == Panel.GROUPS) { when (e.k) {
            K.UP -> gi = (gi - 1).coerceAtLeast(0); K.DOWN -> gi = (gi + 1).coerceAtMost(rows.size - 1); K.CHUP -> gi = (gi - 7).coerceAtLeast(0); K.CHDN -> gi = (gi + 7).coerceAtMost(rows.size - 1)
            K.OK, K.RIGHT -> { val id = rows[gi].id; if (id == Source.PAST) m.openCarta() else if (!m.src.closed(id) && m.src.channels(id).isEmpty()) m.say("Este grupo está vacío") else m.pickGid(id) { li = m.src.channels(id).indexOfFirst { it.k == ch?.k }.coerceAtLeast(0); panel = Panel.CHANNELS } }
            else -> {} }; return true }
        if (panel == Panel.CHANNELS) { when (e.k) {
            K.UP -> li = (li - 1).coerceAtLeast(0); K.DOWN -> li = (li + 1).coerceAtMost(chans.size - 1); K.CHUP -> li = (li - 7).coerceAtLeast(0); K.CHDN -> li = (li + 7).coerceAtMost(chans.size - 1)
            K.LEFT -> { gi = rows.indexOfFirst { it.id == m.gid }.coerceAtLeast(0); panel = Panel.GROUPS }; K.RIGHT -> panel = Panel.NONE
            K.OK -> chans.getOrNull(li)?.let { panel = Panel.NONE; if (!live && it.k == p.channel?.k || it.k != p.channel?.k || pb.state == PState.ERROR) m.tune(it) }; K.HOLD -> chans.getOrNull(li)?.let { m.toggleFav(it) }
            else -> {} }; return true }
        when (e.k) {
            K.DIGIT -> { if (p.vod == null) s.dial.press(e.digit) { c -> if (chans.none { it.k == c.k }) m.gid = Source.ALL; m.tune(c) }; return true }
            K.STOP -> { m.exitFull(); return true }
            K.CHUP, K.CHDN -> { if (live) step(if (e.k == K.CHUP) 1 else -1); return true }
            K.TOGGLE, K.PLAY, K.PAUSE -> { if (e.k == K.TOGGLE || (e.k == K.PLAY) == paused) pb.toggle(); sel = "pp"; show(At.ACTS); return true }
            K.NEXT -> { if (p.vod != null) m.nextEpisode() else if (live) step(1); return true }; K.PREV -> { if (live) step(-1) else nudge(-1, false); return true }
            else -> {}
        }
        // Aviso de error: OK reintenta y, a la derecha, se elige otra emisión.
        if (pb.state == PState.ERROR && at != At.ACTS) { if (e.k == K.OK) { if (fix == 1) m.chooseCopy() else pb.again(); return true }; if (live && e.k == K.RIGHT) { fix = 1; return true }; if (fix == 1 && e.k == K.LEFT) { fix = 0; return true } }
        if (hud && at == At.ACTS) {
            val i = btns.indexOfFirst { it.id == sel }.coerceAtLeast(0); poke++
            when (e.k) {
                K.LEFT -> sel = btns[(i - 1).coerceAtLeast(0)].id; K.RIGHT -> sel = btns[(i + 1).coerceAtMost(btns.size - 1)].id
                K.OK -> btns[i].act(); K.UP -> if (live) hide() else show(At.SEEK); K.DOWN -> hide(); else -> {}
            }
            return true
        }
        if (live) when (e.k) {
            K.UP -> step(1); K.DOWN -> step(-1); K.LEFT -> openList(); K.OK -> { sel = "pp"; show(At.ACTS) }
            K.RIGHT, K.INFO -> if (hud && ch != null && pr != null) m.showProgramme(ch, pr) else show(At.NONE)
            K.HOLD -> ch?.let { m.toggleFav(it) }; K.MENU -> more(); K.GUIDE -> toGuide(m); K.LAST -> last(); K.RW -> btns.first { it.id == "rew" }.act(); K.FF -> btns.first { it.id == "ffw" }.act()
            else -> return false
        } else when (e.k) {
            K.LEFT -> nudge(-1, e.rep); K.RIGHT -> nudge(1, e.rep); K.RW -> { reps = maxOf(reps, 6); nudge(-1, true) }; K.FF -> { reps = maxOf(reps, 6); nudge(1, true) }
            K.OK -> { target?.let { pb.seek(it); target = null } ?: pb.toggle(); show(At.SEEK) }
            K.UP -> if (hud && at == At.SEEK) hide() else show(At.SEEK); K.DOWN, K.INFO -> if (hud) { sel = "pp"; show(At.ACTS) } else show(At.SEEK); K.MENU -> more(); K.HOLD -> {}
            else -> return false
        }
        return true
    }
    OnBack { if (panel != Panel.NONE) panel = Panel.NONE else if (hud && pb.state != PState.ERROR && at != At.NONE) hide() else m.back() }

    Box(Modifier.fillMaxSize().focusRequester(fr).remote @DontMemoize { key(it) }.focusable().semantics { contentDescription = "Reproductor. ${p.vod?.title ?: pr?.title ?: p.name}" }) {
        AnimatedVisibility(hud && panel == Panel.NONE, enter = fadeIn(motion.fastEffectsSpec()), exit = fadeOut(motion.defaultEffectsSpec())) { TvHud(m, p, ch, pr, live, now, target, at, sel, btns) }
        if (pb.state == PState.ERROR || pb.state == PState.RETRY || ((pb.state == PState.OPENING || pb.state == PState.BUFFERING) && soon == null)) StateNote(m, Modifier.align(androidx.compose.ui.BiasAlignment(0f, if (hud) -.35f else 0f)), if (at == At.ACTS) 9 else fix)
        AnimatedVisibility(panel != Panel.NONE, enter = slideInHorizontally(motion.defaultSpatialSpec()) { -it } + fadeIn(motion.fastEffectsSpec()), exit = slideOutHorizontally(motion.defaultSpatialSpec()) { -it } + fadeOut(motion.fastEffectsSpec())) {
            var seen by remember { mutableStateOf(panel) }; if (panel != Panel.NONE) seen = panel
            // Tan alto como haga falta y centrado, como el resto de menús.
            val groups = seen == Panel.GROUPS; val w by androidx.compose.animation.core.animateDpAsState(if (groups) 272.dp else 380.dp, motion.defaultSpatialSpec(), label = "ancho")
            InPane { Box(Modifier.fillMaxHeight().padding(start = 28.dp, top = 24.dp, bottom = 24.dp), Alignment.CenterStart) { Column(Modifier.width(w).pane(RoundedCornerShape(26.dp)) { .84f }.animateContentSize(motion.defaultSpatialSpec()).padding(12.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) { Line(if (groups) m.src.playlist?.name.orEmpty() else groupName(m), type.titleLargeEmphasized, modifier = Modifier.weight(1f)); Text(if (groups) "${gi + 1} de ${rows.size}" else "${li + 1} de ${num(chans.size)}", color = brand.past, style = type.labelMedium.copy(fontFeatureSettings = TNUM)) }
                if (groups) TvList(rows, gi, Modifier.fillMaxWidth().heightIn(max = MENU_ROW * MENU_ROWS), { it.id }, { gi = it; key(Press(K.OK)) }, menu = true) { GroupLine(m.gid, it) }
                else TvList(chans, li, Modifier.fillMaxWidth(), { it.k }, { li = it; key(Press(K.OK)) }) { c ->
                    LaunchedEffect(c.k) { m.epg.want(c) }; m.epg.version; val q = m.epg.at(c, now); val on = c.k == p.channel?.k
                    ChannelLogo(c.l, c.n, Modifier.size(52.dp, 38.dp))
                    Column(Modifier.weight(1f)) { Line(c.n, type.titleSmallEmphasized); if (q != null) { Line(q.title, type.bodySmall, color.onSurfaceVariant); Meter((now - q.start).toFloat() / (q.end - q.start), Modifier.padding(top = 4.dp).fillMaxWidth(), if (on) brand.now else color.onSurfaceVariant, 2.dp) } }
                    LockMark(m, c); if (m.isFav(c)) Icon(Icons.Rounded.Star, "Favorito", Modifier.size(14.dp), tint = color.onSurfaceVariant)
                }
            } } }
        }
    }
}
private fun toGuide(m: AppModel) { if (m.pb.play?.mode != Mode.LIVE) m.pb.stop(); m.full = false; m.go(Tab.LIVE) }

@Composable private fun TvHud(m: AppModel, p: Play, ch: Channel?, pr: Programme?, live: Boolean, now: Long, target: Long?, at: At, sel: String, btns: List<Btn>) = Box(Modifier.fillMaxSize()) {
    val pb = m.pb; val white = Color.White; val soft = white.copy(alpha = .78f); val num = type.titleSmall.copy(fontFeatureSettings = TNUM)
    Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .7f), Color.Transparent))))
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(330.dp).background(Brush.verticalGradient(0f to Color.Transparent, .55f to Color.Black.copy(alpha = .78f), 1f to Color.Black.copy(alpha = .94f))))
    Row(Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 27.dp), verticalAlignment = Alignment.CenterVertically) { 
        // Fondo propio: debajo suelen caer el logo y los rótulos de la cadena.
        val plate = Modifier.background(Color.Black.copy(alpha = .62f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp); val b = remember(pb.size, pb.state, pb.tracks, pb.fps) { pb.brief() }
        Box(Modifier.weight(1f)) { if (b.isNotEmpty()) Text(b, plate, white, style = type.bodyMedium.copy(fontFeatureSettings = TNUM)) }; Text(time(now), plate, white, style = type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM))
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 48.dp, end = 48.dp, bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (ch != null) ChannelLogo(ch.l, ch.n, Modifier.size(64.dp))
            Column(Modifier.padding(start = if (ch != null) 20.dp else 0.dp).weight(1f)) {
                if (ch != null) Row(verticalAlignment = Alignment.CenterVertically) { if (live && !pb.lagging && pb.state == PState.PLAYING) { Box(Modifier.size(7.dp).background(brand.now, CircleShape)); Spacer(Modifier.width(9.dp)) }; Line(ch.n, type.titleMedium.copy(fontFeatureSettings = TNUM), soft) } else Line(p.vod?.sub.orEmpty(), type.titleMedium, soft)
                Text(p.vod?.title ?: pr?.title ?: "Sin información del programa", Modifier.padding(top = 2.dp), white, style = type.headlineMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val nx = if (live) ch?.let { m.epg.next(it, now) } else null
                val line = if (nx != null) "Después, a las ${time(nx.start)}: ${nx.title}" else if (p.mode == Mode.ARCHIVE && p.prog != null) "Emitido ${dayName(p.prog.start).lowercase()} a las ${time(p.prog.start)}" else ""
                if (line.isNotEmpty()) Line(line, type.bodyMedium.copy(fontFeatureSettings = TNUM), soft, Modifier.padding(top = 3.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        if (live) { if (pr != null) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Text(time(pr.start), color = soft, style = num); PlayingWave((now - pr.start).toFloat() / (pr.end - pr.start), pb.state == PState.PLAYING, Modifier.weight(1f)); Text(time(pr.end), color = soft, style = num) } }
        else { val d = pb.duration.coerceAtLeast(1); val t = target ?: pb.position; val on = at == At.SEEK
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Text(clock(t), color = white, style = if (on) type.titleSmallEmphasized.copy(fontFeatureSettings = TNUM) else num)
                BoxWithConstraints(Modifier.weight(1f).height(18.dp), contentAlignment = Alignment.CenterStart) {
                    Meter(t.toFloat() / d, Modifier.fillMaxWidth(), white, if (on) 6.dp else 3.dp); if (on) Box(Modifier.offset(x = (maxWidth - 18.dp) * (t.toFloat() / d).coerceIn(0f, 1f)).size(18.dp).background(color.primary, CircleShape)) }
                Text(clock(pb.duration), color = soft, style = num)
            } }
        Box(Modifier.fillMaxWidth().padding(top = 34.dp).height(56.dp)) {
            listOf(Alignment.CenterStart, Alignment.Center, Alignment.CenterEnd).forEachIndexed { z, al -> Row(Modifier.align(al), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { btns.filter { it.zone == z }.forEach { key(it.id) { Knob(it, at == At.ACTS && it.id == sel, pb.state) } } } }
        }
    }
}
/** Botón redondo con su nombre encima al enfocarlo. El de reproducir es cuadrado redondeado, como en el móvil. */
@Composable private fun Knob(b: Btn, on: Boolean, st: PState) {
    val sh = if (b.big) RoundedCornerShape(18.dp) else CircleShape
    Box(contentAlignment = Alignment.Center) {
        if (on) Text(b.label, Modifier.wrapContentWidth(unbounded = true).offset(y = (-45).dp), Color.White, style = type.labelLargeEmphasized, maxLines = 1, softWrap = false)
        Box(Modifier.size(if (b.big) 64.dp else 46.dp, if (b.big) 56.dp else 46.dp).clip(sh).background(focusFill(on, Color.White.copy(alpha = if (b.big) .16f else .08f))).focusProperties { canFocus = false }.clickable(remember { MutableInteractionSource() }, null, onClick = b.act).alpha(if (b.off && !on) .4f else 1f), contentAlignment = Alignment.Center) {
            Icon(b.icon, b.label, Modifier.size(if (b.big) 32.dp else 23.dp), tint = if (on) color.onPrimary else Color.White)
        }
    }
}
