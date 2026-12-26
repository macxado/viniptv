package es.macxado.viniptv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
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
import es.macxado.viniptv.sys.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/* Fútbol a medida: equipos que se siguen y ligas que se enseñan. */

@Composable internal fun Frame(m: AppModel, title: String, content: @Composable ColumnScope.() -> Unit) { val tv = LocalTv.current
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head(title, Modifier.weight(1f)) }
        content() } }

/** Se busca por el nombre o se recorre liga a liga. Pulsar un equipo lo sigue o deja de seguirlo. */
@Composable fun TeamsScreen(m: AppModel) {
    val f = m.foot; val tv = LocalTv.current; val mine = f.teams; var q by remember { mutableStateOf("") }; var at by remember { mutableStateOf(if (mine.isEmpty()) LEAGUES[0].slug else Football.MINE) }
    var l by remember { mutableStateOf<List<Pair<Team, String>>?>(null) }; var err by remember { mutableStateOf("") }; var turn by remember { mutableIntStateOf(0) }
    val word = q.trim(); val seek = word.length >= 2; val gs = rememberLazyGridState(); val ls = rememberLazyListState()
    // En «Mis equipos», el que se deja de seguir no desaparece bajo el dedo: se va al salir.
    LaunchedEffect(if (seek) word else at, turn) { err = ""; l = null; if (seek) delay(400)
        try { l = if (seek) f.seek(word) else if (at == Football.MINE) { f.names(); f.followed.map { it to "" } } else f.teamsOf(LEAGUES.first { it.slug == at }).map { it to "" }; gs.scrollToItem(0) } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Equipos", e); err = e.message ?: "No se pudo cargar" } }
    Frame(m, "Mis equipos") {
        SearchBox(q, "Buscar un equipo") { q = it }
        if (!seek) LazyRow(Modifier.padding(top = 10.dp).sideways(ls), ls, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Pill("Los que sigo", at == Football.MINE, icon = Icons.Rounded.Star, count = mine.size.takeIf { it > 0 }) { at = Football.MINE } }
            items(LEAGUES, { it.slug }) { c -> Pill(c.n, at == c.slug) { at = c.slug } } }
        val got = l
        if (err.isNotEmpty()) return@Frame Blank("No se pudieron cargar los equipos", err.trimEnd('.') + ".", action = "Reintentar") { turn++ }
        if (got == null) return@Frame Loading(Modifier.fillMaxWidth().height(260.dp))
        if (got.isEmpty()) return@Frame if (seek) Blank("Sin resultados", "Ningún equipo coincide con «$word».") else if (at == Football.MINE) Blank("Aún no sigues a ningún equipo", "Búscalo por su nombre o elige una liga.") else Blank("Sin equipos", "Todavía no hay datos de esta liga.")
        LazyVerticalGrid(GridCells.Adaptive(if (tv) 270.dp else 300.dp), Modifier.fillMaxSize().imePadding().bar(gs), gs, PaddingValues(if (tv) 20.dp else 0.dp, 10.dp, if (tv) 20.dp else 0.dp, 32.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 10.dp else 0.dp)) {
            items(got, { it.first.id }) { (t, league) -> val on = t.id in mine
                ItemRow(Modifier.semantics { toggleableState = ToggleableState(on); role = Role.Checkbox }, on = on && !tv, click = { f.follow(t) }) { Crest(t, 30.dp)
                    Column(Modifier.weight(1f)) { Line(t.n, type.titleMedium); if (league.isNotEmpty()) Line(league, type.bodySmall, color.onSurfaceVariant) }
                    Icon(if (on) Icons.Rounded.Star else Icons.Rounded.StarOutline, null, Modifier.size(24.dp), tint = if (on) brand.now else color.onSurfaceVariant) } } }
    }
}

/** Las que no se marcan no salen en Fútbol ni avisan. */
@Composable fun CompsScreen(m: AppModel) { val f = m.foot; val tv = LocalTv.current; val off = f.hidden; val n = COMPS.count { it.slug !in off }; val ls = rememberLazyListState()
    Frame(m, "Ligas") {
        Row(Modifier.fillMaxWidth().widthIn(max = 880.dp).padding(20.dp, 4.dp, 20.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text("$n de ${COMPS.size}", Modifier.weight(1f), color.onSurfaceVariant, style = type.bodyMedium)
            Act("Ninguna", soft = true, enabled = n > 0) { f.show(COMPS, false) }; Act("Todas", soft = true, enabled = n < COMPS.size) { f.show(COMPS, true) } }
        LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 0.dp, if (tv) 20.dp else 0.dp, 32.dp)) {
            ZONES.forEach { z -> item(z) { Text(z, Modifier.padding(start = if (tv) 14.dp else 20.dp, top = 16.dp, bottom = 6.dp), style = type.titleMediumEmphasized) }
                items(COMPS.filter { it.zone == z }, { it.slug }) { c -> val on = c.slug !in off
                    ItemRow(Modifier.widthIn(max = 880.dp).semantics { toggleableState = ToggleableState(on); role = Role.Checkbox }, click = { f.show(listOf(c), !on) }) { Checkbox(on, null); Line(c.n, type.titleMedium, if (on) color.onSurface else color.onSurfaceVariant, Modifier.weight(1f)) } } } }
    } }

/** Lo que hay pendiente de avisar, partidos o, con [tv], programas de la guía. Elegir uno lo quita. */
fun AppModel.showBells(tv: Boolean = false) { val l = if (tv) bell.shows() else bell.matches(); if (l.isEmpty()) return say("No hay avisos pendientes")
    sheet = Sheet("Próximos avisos", l.take(40).map { k -> Option(k.names, "${dayName(k.at)}, ${time(k.at)}") { sheet = Sheet(k.names, listOf(Option("Quitar el aviso", danger = true) { bell.drop(k); say("Aviso quitado") }, Option("Cancelar")), "${if (k.show) k.ch else k.comp} · ${dayName(k.at)}, ${time(k.at)}") } }, "Pulsa uno para quitarlo.") }
