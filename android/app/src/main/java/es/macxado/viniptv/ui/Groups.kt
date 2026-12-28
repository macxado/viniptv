package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.CancellationException

/** Grupos del proveedor: marcados, se ven en la app. «Ocultar todos» y «Mostrar todos» actúan sobre lo que deja el buscador. */
@Composable fun GroupsScreen(m: AppModel, pg: Page.Groups) {
    /** Con [Page.Groups.who] se elige lo que ve un perfil infantil, con [Page.Groups.lock] lo que pide PIN y con [Page.Groups.foot] dónde se buscan los partidos: ahí no se ordena ni se cambia el nombre. */
    val who = pg.who; val lock = pg.lock; val foot = pg.foot; val own = who.isEmpty() && !lock && !foot; val id = m.src.playlist?.id.orEmpty(); val cfg = m.store.settings; val set = if (foot) m.store.user.foot else if (lock) cfg.locks[id].orEmpty() else cfg.allowed(who, id)
    var kind by remember { mutableStateOf(pg.kind) }; var q by remember { mutableStateOf("") }; var ask by remember { mutableStateOf<Pair<String, Group>?>(null) }; val tv = LocalTv.current; val u = m.store.user; val live = m.src.live
    var cats by remember { mutableStateOf<List<Group>?>(null) }; var err by remember { mutableStateOf("") }; var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(kind, live, again) { err = ""; if (kind == LIVE) return@LaunchedEffect; cats = null; try { cats = m.src.vodCats(kind) } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "No se pudo cargar" } }
    val all = if (kind == LIVE) m.src.groups else remember(cats, u.names, u.pins) { cats?.let { m.src.dress(kind, it) } }
    val list = remember(all, q) { val w = norm(q.trim()).split(' ').filter { it.isNotEmpty() }; all?.filter { g -> val n = norm(g.n); w.all { it in n } } }
    fun key(g: Group) = m.src.gkey(kind, g)
    fun on(k: String) = if (own) k !in m.store.user.hidden else if (lock) "g/$k" in set else k in set
    fun put(l: List<String>, yes: Boolean) = if (own) m.hide(l, !yes) else if (foot) m.store.updateUser { it.copy(foot = if (yes) it.foot + l else it.foot - l.toSet()) } else m.store.update { if (lock) it.locking(id, l.map { k -> "g/$k" }, yes) else it.allowing(who, id, l, yes) }
    val ls = rememberLazyListState(); val so = remember(kind) { Sorter(ls) }; val mk = remember { Marks() }; val scope = rememberCoroutineScope(); val glide = motion.fastSpatialSpec<Float>()
    // El orden es el de la lista entera: con una búsqueda a medias no se sabría dónde queda cada grupo.
    val free = own && q.isBlank() && all != null && all.size > 1
    fun keep(l: List<Group>) = m.src.sort(kind, l, if (kind == LIVE) m.src.rawGroups else cats.orEmpty()).also { if (!it) m.say("No se puede guardar el orden de tantos grupos") }
    /** Lleva lo marcado al puesto [to] y lo enseña ahí. */
    fun carry(to: Int) { val l = all.orEmpty(); val ids = mk.ids; if (ids.isEmpty() || !keep(gather(l, ids, to))) return; mk.clear(); q = ""; m.say(many(ids.size, "grupo movido", "grupos movidos")); scope.launch { withFrameNanos { }; ls.scrollToItem((to.coerceAtMost(l.size - ids.size) - 1).coerceAtLeast(0)) } }
    fun after(g: Group) { if (g.id !in mk.ids) carry(all.orEmpty().filter { it.id !in mk.ids }.indexOfFirst { it.id == g.id } + 1) }
    fun put(g: Group, to: Int) { val l = all.orEmpty().filter { it.id != g.id }.toMutableList(); l.add(to.coerceIn(0, l.size), g); keep(l) }
    fun menu(g: Group) { if (mk.on) { if (!mk.aim) m.sheet = markSheet(mk, list.orEmpty(), ::carry); return }
        val k = key(g); val at = all.orEmpty().indexOfFirst { it.id == g.id }; val mine = all.orEmpty().map(::key).toSet(); m.sheet = Sheet(g.n, buildList {
        add(Option("Cambiar el nombre", icon = Icons.Rounded.Edit) { ask = k to g }); if (k in u.names) add(Option("Recuperar el nombre original", icon = Icons.Rounded.RestartAlt) { m.nameGroup(k, "") })
        if (at > 0) add(Option("Mover al principio", icon = Icons.Rounded.VerticalAlignTop) { put(g, 0) }); if (at < all.orEmpty().size - 1) add(Option("Mover al final", icon = Icons.Rounded.VerticalAlignBottom) { put(g, Int.MAX_VALUE) })
        if (all.orEmpty().size > 2) add(Option("Mover varios", icon = Icons.Rounded.Checklist) { mk.start(g.id) }); if (kind == LIVE && g.c > 1) add(Option("Ordenar sus canales", icon = Icons.Rounded.FormatListNumbered) { m.sortChans(g.id) })
        if (u.pins.any { it in mine }) add(Option("Recuperar el orden original", icon = Icons.Rounded.SwapVert) { m.store.updateUser { it.copy(pins = it.pins.filter { p -> p !in mine }) } })
    }) }
    fun drop() { so.whole()?.let(::keep); if (so.load.isNotEmpty()) mk.clear(); so.draft = null; if (tv) so.cancel() else scope.launch { so.land(glide) } }
    if (so.draft != null || mk.on) DisposableEffect(so, so.draft != null) { m.drop = if (so.draft != null) so::cancel else mk::back; onDispose { m.drop = null } }
    if (!tv && so.draft != null) LaunchedEffect(so) { while (true) { withFrameNanos { }; so.edge() } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head(if (mk.on) "Mover varios" else if (own) "Grupos" else if (foot) "Grupos de fútbol" else if (lock) "Grupos bloqueados" else "Qué puede ver " + cfg.profs.firstOrNull { it.id == who }?.n.orEmpty(), Modifier.weight(1f)); if (!tv && (mk.on || own && all.orEmpty().size > 2)) Act(if (mk.on) "Listo" else "Mover varios", Modifier.padding(end = 16.dp), if (mk.on) null else Icons.Rounded.Checklist, soft = !mk.on) { if (mk.on) mk.stop() else mk.start() } }
        if (!own) Text(if (foot) "Los partidos se buscan primero en los que marques y se abren en su grupo. Sin marcar ninguno, en los de España." else if (lock) "Los marcados piden el PIN y no salen en las búsquedas." else "Solo verá los grupos que marques de esta lista.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), color.onSurfaceVariant, style = type.bodyLarge)
        if (!mk.on && !foot) Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            Pill("Canales", kind == LIVE) { kind = LIVE }
            if (live?.movie != false) Pill("Películas", kind == MOVIE) { kind = MOVIE }
            if (live?.series != false) Pill("Series", kind == SERIES) { kind = SERIES }
        }
        SearchBox(q, "Buscar un grupo") { q = it }
        if (err.isNotEmpty()) return@Column Blank("No se pudieron cargar los grupos", err, action = "Reintentar") { again++ }
        if (list == null || all == null) return@Column Loading(Modifier.fillMaxWidth().height(260.dp))
        val count = list.count { on(key(it)) }
        if (mk.on) MarkHead(mk, "grupo", "grupos", list.map { it.id }) else Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text("${num(count)} de ${num(list.size)} " + if (own) "visibles" else if (foot) "elegidos" else if (lock) "bloqueados" else "permitidos", Modifier.weight(1f), color.onSurfaceVariant, style = type.bodyMedium)
            Act(if (own) "Ocultar todos" else "Ninguno", soft = true, enabled = count > 0) { put(list.map(::key), false) }
            Act(if (own) "Mostrar todos" else "Todos", soft = true, enabled = count < list.size) { put(list.map(::key), true) }
        }
        if (tv && own && list.isNotEmpty() && (!mk.on || so.held != null)) Text(if (so.held != null) "Arriba y abajo: mover. OK: soltar. Atrás: cancelar." else if (free) "OK: mostrar u ocultar. OK pulsado: mover. Derecha: más opciones." else "OK: mostrar u ocultar. Derecha: más opciones.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp), color.onSurfaceVariant, style = type.bodySmall)
        if (list.isEmpty()) return@Column Blank("Sin resultados", if (q.isEmpty()) "La lista no tiene grupos de este tipo." else "Ningún grupo contiene «${q.trim()}».")
        LazyColumn(Modifier.fillMaxWidth().weight(1f).imePadding().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 32.dp)) {
            items(so.draft ?: list, { it.id }) { g -> val k = key(g); val see = on(k); val up = so.held == g.id; val at = mk.ids.indexOf(g.id) + 1; val far = mk.aim && at > 0
                val lift by animateFloatAsState(if (up) 1f else 0f, motion.fastSpatialSpec(), label = "coger"); val rest by animateFloatAsState(if (tv && so.held != null && !up || far) .5f else 1f, motion.defaultEffectsSpec(), label = "resto")
                val move = if (!own) Modifier else if (tv) Modifier.onPreviewKeyEvent { so.key(it, g.id, { menu(g) }, ::drop) } else if (free && !mk.aim) Modifier.grip(so, g.id, { all.orEmpty() }, { mk.ids }, ::drop) else Modifier
                ItemRow(Modifier.animateItem(null, if (up && !tv) null else motion.defaultSpatialSpec(), null).zIndex(if (up) 1f else 0f).graphicsLayer { alpha = rest; val z = 1f + .02f * lift; scaleX = z; scaleY = z; if (up && !tv) translationY = so.shift() }.then(move).semantics { toggleableState = ToggleableState(if (mk.on) at > 0 else see); role = Role.Checkbox
                    if (free) { val at = all.orEmpty().indexOfFirst { it.id == g.id }; customActions = listOf(CustomAccessibilityAction("Subir un puesto") { put(g, at - 1); true }, CustomAccessibilityAction("Bajar un puesto") { put(g, at + 1); true }) } },
                    on = !tv && (up || at > 0), hold = if (tv && free && !mk.aim) ({ so.grab(g.id, all.orEmpty(), mk.ids) }) else null, holdLabel = "Mover", click = { if (mk.aim) after(g) else if (mk.on) mk.flip(g.id) else put(listOf(k), !see) }) {
                    if (mk.on) MarkDot(at) else Checkbox(see, null)
                    Line(if (up && so.load.isNotEmpty()) "${g.n} y ${so.load.size - 1} más" else g.n, type.titleMedium, if (see || lock || foot) androidx.compose.ui.graphics.Color.Unspecified else color.onSurfaceVariant, Modifier.weight(1f), 2)
                    if (g.c > 0) Text(num(g.c), color = color.onSurfaceVariant, style = type.labelMedium)
                    if (!tv && own && !mk.on) RoundIcon(Icons.Rounded.MoreVert, "Opciones de ${g.n}") { menu(g) }
                    if (free && !mk.aim) Icon(if (tv && up) Icons.Rounded.UnfoldMore else Icons.Rounded.DragHandle, null, Modifier.size(24.dp), tint = if (up) LocalContentColor.current else color.onSurfaceVariant)
                }
            }
        }
        MarkBar(mk, ::carry)
    }
    if (tv) LaunchedEffect(so.draft) { so.follow() }
    ask?.let { (k, g) -> TextAsk("Nombre del grupo", g.n, "", { ask = null }, "Nombre") { m.nameGroup(k, it) } }
}

/** Orden de los grupos mientras se mueve uno: con el dedo en el móvil, con las flechas en la tele. Se guarda al soltar. */
internal class Sorter(val ls: LazyListState) {
    var held by mutableStateOf<String?>(null); var draft by mutableStateOf<List<Group>?>(null); private var top by mutableFloatStateOf(0f); private var eat = false
    private fun slot() = ls.layoutInfo.visibleItemsInfo.find { it.key == held }
    /** Los que van con el que se arrastra, él incluido y en el orden en que quedarán. */
    var load by mutableStateOf(emptyList<Group>()); private set
    fun grab(id: String, l: List<Group>, with: List<String> = emptyList()) { val set = if (id in with && with.size > 1) with.toSet() else emptySet(); load = if (set.isEmpty()) emptyList() else l.associateBy { it.id }.let { by -> with.mapNotNull(by::get) }; held = id; draft = if (set.isEmpty()) l else l.filter { it.id == id || it.id !in set }; top = slot()?.offset?.toFloat() ?: 0f }
    fun cancel() { held = null; draft = null; load = emptyList() }
    /** Cómo queda la lista entera al soltar. */
    fun whole(): List<Group>? = draft?.let { l -> if (load.isEmpty()) l else l.flatMap { if (it.id == held) load else listOf(it) } }
    /** Distancia entre el dedo y el hueco que ocupa ahora la fila. */
    fun shift() = slot()?.let { top - it.offset } ?: 0f
    fun drag(dy: Float) { top += dy; settle() }
    private fun settle() {
        val l = draft ?: return; val s = slot() ?: return; val from = l.indexOfFirst { it.id == held }; if (s.index != from) return   // aún no se ha recolocado
        // Cambia de puesto cuando su borde pasa del centro de la otra fila: basta con media fila de recorrido.
        val v = ls.layoutInfo.visibleItemsInfo; val t = v.lastOrNull { it.index > from && top + s.size > it.offset + it.size / 2f } ?: v.firstOrNull { it.index < from && top < it.offset + it.size / 2f }
        if (t != null) go(t.index)
    }
    fun go(to: Int) {
        val l = draft?.toMutableList() ?: return; val from = l.indexOfFirst { it.id == held }; if (from < 0 || to !in l.indices || to == from) return
        // La lista se ancla a su primera fila visible: si es una de las que cambian, saltaría con ella.
        val f = ls.firstVisibleItemIndex; if (f == from || f == to) ls.requestScrollToItem(f, ls.firstVisibleItemScrollOffset)
        l.add(to, l.removeAt(from)); draft = l
    }
    /** Al llegar a un borde, la lista avanza; más deprisa cuanto más se sale. */
    suspend fun edge() { val s = slot() ?: return; val i = ls.layoutInfo; val end = i.viewportEndOffset - i.afterContentPadding; val over = if (top < 0) top else (top + s.size - end).coerceAtLeast(0f); if (over != 0f) ls.scrollBy((over * .18f).coerceIn(-34f, 34f)); settle() }
    suspend fun land(spec: FiniteAnimationSpec<Float>) { if (load.isNotEmpty()) { load = emptyList(); held = null; return }; val id = held ?: return; val to = slot()?.offset?.toFloat() ?: top; animate(top, to, animationSpec = spec) { v, _ -> if (held == id && draft == null) top = v }; if (held == id && draft == null) held = null }
    /** Que la fila que se mueve con el mando se vea siempre, con otra de margen. */
    suspend fun follow() {
        val i = draft?.indexOfFirst { it.id == held } ?: return; val v = ls.layoutInfo; val h = v.visibleItemsInfo.firstOrNull()?.size ?: return; val full = v.visibleItemsInfo.filter { it.offset >= 0 && it.offset + it.size <= v.viewportEndOffset - v.afterContentPadding }
        if (full.isEmpty()) return; val a = full.first().index; val b = full.last().index
        if (i <= a) ls.animateScrollBy(-(a - i + 1f) * h) else if (i >= b) ls.animateScrollBy((i - b + 1f) * h)
    }
    fun key(e: KeyEvent, id: String, menu: () -> Unit, drop: () -> Unit): Boolean {
        val down = e.type == KeyEventType.KeyDown; val ok = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
        if (eat && ok) { if (!down) eat = false; return true }
        if (held != id) return if (e.key == Key.DirectionRight) { if (down && !e.repeats) menu(); true } else false
        val i = draft?.indexOfFirst { it.id == id } ?: return false
        return when {
            e.key == Key.DirectionUp -> { if (down) go(i - 1); true }
            e.key == Key.DirectionDown -> { if (down) go(i + 1); true }
            e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> true
            ok && down -> { if (!e.repeats) { eat = true; drop() }; true }
            else -> false
        }
    }
}

/** Arrastrar: al momento desde el asa del final de la fila, o manteniendo pulsada la fila. */
@Composable internal fun Modifier.grip(so: Sorter, id: String, list: () -> List<Group>, with: () -> List<String>, drop: () -> Unit): Modifier {
    val h = LocalHapticFeedback.current; val l by rememberUpdatedState(list); val w by rememberUpdatedState(with); val end by rememberUpdatedState(drop)
    return pointerInput(so, id) {
        awaitEachGesture {
            val d = awaitFirstDown(false, PointerEventPass.Initial)
            if (d.position.x < size.width - 64.dp.toPx()) {
                val off = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == d.id } ?: break; if (!c.pressed || (c.position - d.position).getDistance() > viewConfiguration.touchSlop) break }; true }
                if (off != null) return@awaitEachGesture
            } else d.consume()
            h.performHapticFeedback(HapticFeedbackType.LongPress); so.grab(id, l(), w())
            try { while (true) { val c = awaitPointerEvent(PointerEventPass.Initial).changes.find { it.id == d.id } ?: break; val dy = c.positionChange().y; c.consume(); if (!c.pressed) break; so.drag(dy) } } finally { end() }
        }
    }
}
