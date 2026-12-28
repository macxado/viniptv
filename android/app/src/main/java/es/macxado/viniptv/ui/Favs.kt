package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.launch

/** El orden de [l] dentro de [fav]. Los favoritos que ahora no están en la lista conservan su puesto. */
internal fun reorder(fav: List<String>, l: List<String>): List<String> { val set = l.toSet(); val it = l.iterator(); return fav.map { k -> if (k in set && it.hasNext()) it.next() else k } }

/** Ordenar los canales favoritos o los de un grupo ([gid]): arrastrando en el móvil y con las flechas en la TV, igual que los grupos. */
@Composable fun FavsScreen(m: AppModel, gid: String = Source.FAV) { val mine = gid == Source.FAV; var q by remember { mutableStateOf("") }; val mk = remember { Marks() }
    val tv = LocalTv.current; val u = m.store.user; val chans = remember(gid, if (mine) u.fav else null, m.src.live, m.src.view) { m.src.channels(gid).distinctBy { it.k } }; val by = remember(chans) { chans.associateBy { it.k } }; val all = remember(chans) { chans.map { Group(it.k, it.n) } }
    val ls = rememberLazyListState(); val so = remember { Sorter(ls) }; val scope = rememberCoroutineScope(); val glide = motion.fastSpatialSpec<Float>(); val free = all.size > 1 && q.isBlank()
    val list = remember(all, q) { val w = norm(q.trim()).split(' ').filter { it.isNotEmpty() }; if (w.isEmpty()) all else all.filter { g -> val n = norm(g.n); w.all { it in n } } }
    fun keep(l: List<Group>): Boolean { if (mine) m.store.updateUser { it.copy(fav = reorder(it.fav, l.map { g -> g.id })) } else if (!m.src.sortIn(gid, l.map { it.id })) { m.say("No se puede guardar el orden de tantos canales"); return false }; return true }
    /** Lleva lo marcado al puesto [to] y lo enseña ahí. */
    fun carry(to: Int) { val ids = mk.ids; if (ids.isEmpty() || !keep(gather(all, ids, to))) return; val rest = all.size - ids.size; mk.clear(); q = ""; m.say(many(ids.size, "canal movido", "canales movidos")); scope.launch { withFrameNanos { }; ls.scrollToItem((to.coerceAtMost(rest) - 1).coerceAtLeast(0)) } }
    fun after(g: Group) { if (g.id !in mk.ids) carry(all.filter { it.id !in mk.ids }.indexOfFirst { it.id == g.id } + 1) }
    fun put(g: Group, to: Int) { val l = all.filter { it.id != g.id }.toMutableList(); l.add(to.coerceIn(0, l.size), g); keep(l) }
    fun menu(g: Group) { if (mk.on) { if (!mk.aim) m.sheet = markSheet(mk, list, ::carry); return }
        val at = all.indexOfFirst { it.id == g.id }; m.sheet = Sheet(g.n, buildList { if (at > 0) add(Option("Mover al principio", icon = Icons.Rounded.VerticalAlignTop) { put(g, 0) }); if (at < all.size - 1) add(Option("Mover al final", icon = Icons.Rounded.VerticalAlignBottom) { put(g, Int.MAX_VALUE) }); if (all.size > 2) add(Option("Mover varios", icon = Icons.Rounded.Checklist) { mk.start(g.id) }); if (!mine && gid in u.order) add(Option("Recuperar el orden original", icon = Icons.Rounded.SwapVert) { m.store.updateUser { it.copy(order = it.order - gid) } }); if (mine) by[g.id]?.let { c -> add(Option("Quitar de favoritos", icon = Icons.Rounded.StarBorder) { m.toggleFav(c) }) }; if (tv) add(Option("Cancelar", wide = true)) }) }
    fun drop() { so.whole()?.let(::keep); if (so.load.isNotEmpty()) mk.clear(); so.draft = null; if (tv) so.cancel() else scope.launch { so.land(glide) } }
    if (so.draft != null || mk.on) DisposableEffect(so, so.draft != null) { m.drop = if (so.draft != null) so::cancel else mk::back; onDispose { m.drop = null } }
    if (!tv && so.draft != null) LaunchedEffect(so) { while (true) { withFrameNanos { }; so.edge() } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head(if (mk.on) "Mover varios" else if (mine) "Ordenar favoritos" else "Ordenar canales", Modifier.weight(1f)); if (!tv && mk.on) Act("Listo", Modifier.padding(end = 16.dp)) { mk.stop() } }
        if (all.isEmpty() && !mine) return@Column Blank("Este grupo está vacío", "No tiene canales que ordenar.")
        if (all.isEmpty()) return@Column Blank("Sin favoritos", if (tv) "Mantén pulsado OK sobre un canal para añadirlo." else "Mantén pulsado un canal para añadirlo.", action = "Ver los canales") { m.go(Tab.LIVE) }
        if (all.size > 20) SearchBox(q, "Buscar un canal") { q = it }
        if (mk.on && so.held == null || mk.on && !tv) MarkHead(mk, "canal", "canales", list.map { it.id }) else Row(Modifier.fillMaxWidth().padding(end = 20.dp, top = if (all.size > 20) 10.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Text((if (mine) "" else m.src.groups.firstOrNull { it.id == gid }?.n?.let { "$it. " }.orEmpty()) + if (!tv) "Arrastra un canal para cambiarlo de sitio." else if (so.held != null) "Arriba y abajo: mover. OK: soltar. Atrás: cancelar." else "OK: mover. Derecha: más opciones.", Modifier.weight(1f).padding(start = 20.dp, end = 12.dp, bottom = if (tv) 10.dp else 6.dp), color.onSurfaceVariant, style = if (tv) type.bodySmall else type.bodyLarge)
        if (!tv && all.size > 2) Act("Mover varios", Modifier.padding(bottom = 6.dp), Icons.Rounded.Checklist, soft = true) { mk.start() } }
        if (list.isEmpty()) return@Column Blank("Sin resultados", "Ningún canal contiene «${q.trim()}».")
        LazyColumn(Modifier.fillMaxWidth().weight(1f).imePadding().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 32.dp)) {
            items(so.draft ?: list, { it.id }) { g -> val c = by[g.id]; val up = so.held == g.id; val no = mk.ids.indexOf(g.id) + 1; val far = mk.aim && no > 0
                val lift by animateFloatAsState(if (up) 1f else 0f, motion.fastSpatialSpec(), label = "coger"); val rest by animateFloatAsState(if (tv && so.held != null && !up || far) .5f else 1f, motion.defaultEffectsSpec(), label = "resto")
                val move = if (tv) Modifier.onPreviewKeyEvent { so.key(it, g.id, { menu(g) }, ::drop) } else if (free && !mk.aim) Modifier.grip(so, g.id, { all }, { mk.ids }, ::drop) else Modifier
                ItemRow(Modifier.animateItem(null, if (up && !tv) null else motion.defaultSpatialSpec(), null).zIndex(if (up) 1f else 0f).graphicsLayer { alpha = rest; val z = 1f + .02f * lift; scaleX = z; scaleY = z; if (up && !tv) translationY = so.shift() }.then(move).semantics {
                    val at = all.indexOfFirst { it.id == g.id }; if (free) customActions = listOf(CustomAccessibilityAction("Subir un puesto") { put(g, at - 1); true }, CustomAccessibilityAction("Bajar un puesto") { put(g, at + 1); true }) }, on = !tv && (up || no > 0), hold = if (tv && mk.on && free && !mk.aim) ({ so.grab(g.id, all, mk.ids) }) else null, holdLabel = "Mover", click = { if (mk.aim) after(g) else if (mk.on) mk.flip(g.id) else if (tv && free) so.grab(g.id, all) else menu(g) }) {
                    if (mk.on) MarkDot(no)
                    ChannelLogo(c?.l.orEmpty(), g.n, Modifier.size(if (tv) 36.dp else 44.dp)); Line(if (up && so.load.isNotEmpty()) "${g.n} y ${so.load.size - 1} más" else g.n, type.titleMedium, modifier = Modifier.weight(1f))
                    if (free && !mk.aim) Icon(if (tv && up) Icons.Rounded.UnfoldMore else Icons.Rounded.DragHandle, null, Modifier.size(24.dp), tint = if (up) LocalContentColor.current else color.onSurfaceVariant)
                }
            }
        }
        MarkBar(mk, ::carry)
    }
    if (tv) LaunchedEffect(so.draft) { so.follow() }
}
