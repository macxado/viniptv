package es.macxado.viniptv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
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
    var kind by remember { mutableStateOf(pg.kind) }; var q by remember { mutableStateOf("") }; var ask by remember { mutableStateOf<Pair<String, Group>?>(null) }; val tv = LocalTv.current; val u = m.store.user; val live = m.src.live
    var cats by remember { mutableStateOf<List<Group>?>(null) }; var err by remember { mutableStateOf("") }; var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(kind, live, again) { err = ""; if (kind == LIVE) return@LaunchedEffect; cats = null; try { cats = m.src.vodCats(kind) } catch (e: CancellationException) { throw e } catch (e: Exception) { err = e.message ?: "No se pudo cargar" } }
    val all = if (kind == LIVE) m.src.groups else remember(cats, u.names, u.pins) { cats?.let { m.src.dress(kind, it) } }
    val list = remember(all, q) { val w = norm(q.trim()).split(' ').filter { it.isNotEmpty() }; all?.filter { g -> val n = norm(g.n); w.all { it in n } } }
    fun key(g: Group) = m.src.gkey(kind, g)
    fun menu(g: Group) { val k = key(g); val at = u.pins.indexOf(k); m.sheet = Sheet(g.n, buildList {
        add(Option("Cambiar el nombre") { ask = k to g }); if (k in u.names) add(Option("Recuperar el nombre original") { m.nameGroup(k, "") })
        if (at < 0) add(Option("Fijar arriba") { m.store.updateUser { it.copy(pins = it.pins + k) } })
        else { if (at > 0) add(Option("Subir un puesto") { m.store.updateUser { it.copy(pins = it.pins.toMutableList().apply { val i = indexOf(k); if (i > 0) { this[i] = this[i - 1]; this[i - 1] = k } }) } }); add(Option("Dejar de fijar") { m.store.updateUser { it.copy(pins = it.pins - k) } }) }
    }) }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("Grupos", Modifier.weight(1f)) }
        Row(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            Pill("Canales", kind == LIVE) { kind = LIVE }
            if (live?.movie != false) Pill("Películas", kind == MOVIE) { kind = MOVIE }
            if (live?.series != false) Pill("Series", kind == SERIES) { kind = SERIES }
        }
        SearchBox(q, "Buscar un grupo") { q = it }
        if (err.isNotEmpty()) return@Column Blank("No se pudieron cargar los grupos", err, action = "Reintentar") { again++ }
        if (list == null || all == null) return@Column Loading(Modifier.fillMaxWidth().height(260.dp))
        val on = list.count { key(it) !in u.hidden }
        Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text("${num(on)} de ${num(list.size)} visibles", Modifier.weight(1f), color.onSurfaceVariant, style = type.bodyMedium)
            Act("Ocultar todos", soft = true, enabled = on > 0) { m.hide(list.map(::key), true) }
            Act("Mostrar todos", soft = true, enabled = on < list.size) { m.hide(list.map(::key), false) }
        }
        if (list.isEmpty()) return@Column Blank("Sin resultados", if (q.isEmpty()) "La lista no tiene grupos de este tipo." else "Ningún grupo contiene «${q.trim()}».")
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 32.dp)) {
            items(list, { it.id }) { g -> val k = key(g); val see = k !in u.hidden
                ItemRow(Modifier.semantics { toggleableState = ToggleableState(see); role = Role.Checkbox }, hold = { menu(g) }, holdLabel = "Más opciones", click = { m.hide(listOf(k), see) }) {
                    Checkbox(see, null)
                    Line(g.n, type.titleMedium, if (see) androidx.compose.ui.graphics.Color.Unspecified else color.onSurfaceVariant, Modifier.weight(1f), 2)
                    if (k in u.pins) Icon(Icons.Rounded.PushPin, "Fijado", Modifier.size(16.dp), tint = color.onSurfaceVariant)
                    if (g.c > 0) Text(num(g.c), color = color.onSurfaceVariant, style = type.labelMedium)
                    if (!tv) RoundIcon(Icons.Rounded.MoreVert, "Opciones de ${g.n}") { menu(g) }
                }
            }
        }
    }
    ask?.let { (k, g) -> TextAsk("Nombre del grupo", g.n, "", { ask = null }, "Nombre") { m.nameGroup(k, it) } }
}
