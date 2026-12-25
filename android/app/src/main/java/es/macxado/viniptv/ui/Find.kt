package es.macxado.viniptv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Abre un club sin saber aún en qué liga juega. */
internal fun AppModel.showClub(t: Team) { pages += Page.Club(t, NOWHERE, true) }
private val NOWHERE = Comp("", "", "")

/** Buscar un club o un jugador por su nombre, sin pasar por la clasificación. */
@Composable fun FindScreen(m: AppModel, p: Page.Find) { val f = m.foot; val tv = LocalTv.current; val word = p.q.trim(); val seek = word.length >= 2; var err by remember { mutableStateOf("") }; var turn by remember { mutableIntStateOf(0) }; val back = remember { FocusRequester() }
    LaunchedEffect(word, turn) { err = ""; if (!seek || p.seen == word) return@LaunchedEffect; delay(400)
        try { coroutineScope { val a = async { f.seek(word) }; val b = async { f.men(word) }; val t = a.await(); val l = b.await().take(20); p.teams = t.take(6); p.men = l; p.seen = word; p.last = ""; p.grid.requestScrollToItem(0) }
            p.faces = f.photos(p.men.map { it.who.id }) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Buscador de fútbol", e); err = e.message ?: "No se pudo buscar" } }
    if (tv && p.last.isNotEmpty()) LaunchedEffect(Unit) { repeat(20) { withFrameNanos {}; if (runCatching { back.requestFocus() }.getOrDefault(false)) return@LaunchedEffect; delay(60) } }
    val mine = if (seek) emptyList() else f.followed; LaunchedEffect(f.teams) { if (f.teams.isNotEmpty()) try { f.names() } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Equipos", e) } }
    Frame(m, "Buscar en fútbol") {
        // Al volver de una ficha no se vuelve a abrir el teclado.
        SearchBox(p.q, "Un club o un jugador", auto = !tv && p.q.isEmpty()) { p.q = it }
        if (err.isNotEmpty()) return@Frame Blank("No se pudo buscar", err.trimEnd('.') + ".", action = "Reintentar") { turn++ }
        if (seek && p.seen.isEmpty()) return@Frame Loading(Modifier.fillMaxWidth().height(260.dp))
        val teams = if (seek) p.teams else mine.map { it to "" }; val men = if (seek) p.men else emptyList()
        if (teams.isEmpty() && men.isEmpty()) return@Frame if (!seek) Blank("Busca un club o un jugador", "Escribe al menos dos letras de su nombre.") else if (p.seen != word) Loading(Modifier.fillMaxWidth().height(260.dp)) else Blank("Sin resultados", "Ningún club ni jugador coincide con «$word».")
        LazyVerticalGrid(GridCells.Adaptive(if (tv) 270.dp else 300.dp), Modifier.fillMaxSize().imePadding().bar(p.grid), p.grid, PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 32.dp), horizontalArrangement = Arrangement.spacedBy(if (tv) 10.dp else 0.dp)) {
            fun head(t: String) = item(t, { GridItemSpan(maxLineSpan) }) { Text(t, Modifier.padding(start = if (tv) 14.dp else 20.dp, top = 14.dp, bottom = 6.dp), style = type.titleMediumEmphasized) }
            fun Modifier.mark(k: String) = if (k == p.last) focusRequester(back) else this
            if (teams.isNotEmpty()) { head(if (seek) "Clubes" else "Mis equipos"); items(teams, { "c/" + it.first.id }) { (t, league) -> val k = "c/" + t.id
                ItemRow(Modifier.mark(k), click = { p.last = k; m.showClub(t) }) { Box(Modifier.size(40.dp), Alignment.Center) { Crest(t, 32.dp) }; Column(Modifier.weight(1f)) { Line(t.n, type.titleSmallEmphasized); if (league.isNotEmpty()) Line(league, type.bodySmall, color.onSurfaceVariant) } } } }
            if (men.isNotEmpty()) { head("Jugadores"); items(men, { "j/" + it.who.id }) { x -> val k = "j/" + x.who.id
                ItemRow(Modifier.mark(k), click = { p.last = k; m.pages += Page.Star(x.who, Page.Club(x.team, NOWHERE, true).also { it.faces = p.faces }, true) }) { Portrait(p.faces[x.who.id], x.who.flag); Column(Modifier.weight(1f)) { Line(x.who.n, type.titleSmallEmphasized); Line(x.team.n + if (x.women) " · Femenino" else "", type.bodySmall, color.onSurfaceVariant) } } } }
        }
    }
}
