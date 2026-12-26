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

/** Ordenar los canales favoritos: arrastrando en el móvil y con las flechas en la TV, igual que los grupos. */
@Composable fun FavsScreen(m: AppModel) {
    val tv = LocalTv.current; val u = m.store.user; val chans = remember(u.fav, m.src.live, m.src.view) { m.src.channels(Source.FAV).distinctBy { it.k } }; val by = remember(chans) { chans.associateBy { it.k } }; val all = remember(chans) { chans.map { Group(it.k, it.n) } }
    val ls = rememberLazyListState(); val so = remember { Sorter(ls) }; val scope = rememberCoroutineScope(); val glide = motion.fastSpatialSpec<Float>(); val free = all.size > 1
    fun keep(l: List<Group>) = m.store.updateUser { it.copy(fav = reorder(it.fav, l.map { g -> g.id })) }
    fun put(g: Group, to: Int) { val l = all.filter { it.id != g.id }.toMutableList(); l.add(to.coerceIn(0, l.size), g); keep(l) }
    fun menu(g: Group) { val at = all.indexOfFirst { it.id == g.id }; m.sheet = Sheet(g.n, buildList { if (at > 0) add(Option("Mover al principio", icon = Icons.Rounded.VerticalAlignTop) { put(g, 0) }); if (at < all.size - 1) add(Option("Mover al final", icon = Icons.Rounded.VerticalAlignBottom) { put(g, Int.MAX_VALUE) }); by[g.id]?.let { c -> add(Option("Quitar de favoritos", icon = Icons.Rounded.StarBorder) { m.toggleFav(c) }) }; if (tv) add(Option("Cancelar", wide = true)) }) }
    fun drop() { so.draft?.let(::keep); so.draft = null; if (tv) so.held = null else scope.launch { so.land(glide) } }
    if (so.draft != null) DisposableEffect(so) { m.drop = so::cancel; onDispose { m.drop = null } }
    if (!tv && so.draft != null) LaunchedEffect(so) { while (true) { withFrameNanos { }; so.edge() } }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("Ordenar favoritos", Modifier.weight(1f)) }
        if (all.isEmpty()) return@Column Blank("Sin favoritos", if (tv) "Mantén pulsado OK sobre un canal para añadirlo." else "Mantén pulsado un canal para añadirlo.", action = "Ver los canales") { m.go(Tab.LIVE) }
        Text(if (!tv) "Arrastra un canal para cambiarlo de sitio." else if (so.held != null) "Arriba y abajo: mover. OK: soltar. Atrás: cancelar." else "OK: mover. Derecha: más opciones.", Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp), color.onSurfaceVariant, style = if (tv) type.bodySmall else type.bodyLarge)
        LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 32.dp)) {
            items(so.draft ?: all, { it.id }) { g -> val c = by[g.id]; val up = so.held == g.id
                val lift by animateFloatAsState(if (up) 1f else 0f, motion.fastSpatialSpec(), label = "coger"); val rest by animateFloatAsState(if (tv && so.held != null && !up) .5f else 1f, motion.defaultEffectsSpec(), label = "resto")
                val move = if (tv) Modifier.onPreviewKeyEvent { so.key(it, g.id, { menu(g) }, ::drop) } else if (free) Modifier.grip(so, g.id, { all }, ::drop) else Modifier
                ItemRow(Modifier.animateItem(null, if (up && !tv) null else motion.defaultSpatialSpec(), null).zIndex(if (up) 1f else 0f).graphicsLayer { alpha = rest; val z = 1f + .02f * lift; scaleX = z; scaleY = z; if (up && !tv) translationY = so.shift() }.then(move).semantics {
                    val at = all.indexOfFirst { it.id == g.id }; if (free) customActions = listOf(CustomAccessibilityAction("Subir un puesto") { put(g, at - 1); true }, CustomAccessibilityAction("Bajar un puesto") { put(g, at + 1); true }) }, on = up && !tv, click = { if (tv && free) so.grab(g.id, all) else if (!tv) menu(g) }) {
                    ChannelLogo(c?.l.orEmpty(), g.n, Modifier.size(if (tv) 36.dp else 44.dp)); Line(g.n, type.titleMedium, modifier = Modifier.weight(1f))
                    if (free) Icon(if (tv && up) Icons.Rounded.UnfoldMore else Icons.Rounded.DragHandle, null, Modifier.size(24.dp), tint = if (up) LocalContentColor.current else color.onSurfaceVariant)
                }
            }
        }
    }
    if (tv) LaunchedEffect(so.draft) { so.follow() }
}
