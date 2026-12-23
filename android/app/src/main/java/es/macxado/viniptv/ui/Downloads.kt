package es.macxado.viniptv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.*

/** Lo guardado en este dispositivo. No necesita conexión ni que la lista esté abierta. */
@Composable fun DownloadsScreen(m: AppModel) {
    val dl = m.dl; val all = m.downloads; val tv = LocalTv.current; val ls = rememberLazyListState(); val going = all.filter { !it.done }; val films = all.filter { it.done && it.kind == MOVIE }.sortedByDescending { it.at }
    val shows = all.filter { it.done && it.kind == SERIES }.groupBy { it.list + "/" + it.it.id }.values.sortedByDescending { l -> l.maxOf { it.at } }.map { l -> dl.episodes(l[0].list, l[0].it.id).filter { it.done } }
    val free = remember(all.size, all.count { it.done }) { dl.free }; val queued = going.any { it.state == DlState.QUEUED }; val stopped = going.filter { it.state != DlState.QUEUED }
    Column(Modifier.fillMaxSize().then(if (tv) Modifier else Modifier.page()).topPadding().padding(top = if (tv) 14.dp else 0.dp).padding(horizontal = if (tv) 28.dp else 0.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { if (!tv) RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", Modifier.padding(start = 8.dp)) { m.back() }; Head("Descargas", Modifier.weight(1f)) }
        if (all.isEmpty()) return@Column Blank("Sin descargas", "Abre una película o una serie y pulsa «Descargar» para verla sin conexión.")
        Text("${bytes(dl.used)} en uso  ·  ${bytes(free)} libres", Modifier.padding(horizontal = 20.dp), color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
        Row(Modifier.padding(20.dp, 12.dp, 20.dp, 6.dp), Arrangement.spacedBy(8.dp)) {
            if (queued) Act("Pausar todo", icon = Icons.Rounded.Pause, soft = true) { dl.pause(going.map { it.id }) }
            else if (stopped.isNotEmpty()) Act("Reanudar todo", icon = Icons.Rounded.PlayArrow, soft = true) { dl.resume(stopped.map { it.id }) }
            Act("Eliminar todo", icon = Icons.Rounded.DeleteOutline, soft = true) { m.askRemove(all) }
        }
        LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(if (tv) 20.dp else 0.dp, 4.dp, if (tv) 20.dp else 0.dp, 40.dp)) {
            if (going.isNotEmpty()) { part("En curso"); items(going, { it.id }) { d -> DownRow(m, d, m.dlName(d), true) } }
            if (films.isNotEmpty()) { part("Películas"); items(films, { it.id }) { d -> DownRow(m, d, d.title, true) } }
            shows.forEach { l -> val x = l[0]; val key = x.list + "/" + x.it.id
                item("t$key") { Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = if (tv) 6.dp else 16.dp, top = 22.dp, bottom = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Line(x.title, type.titleLargeEmphasized); Line(many(l.size, "episodio", "episodios") + "  ·  " + bytes(l.sumOf { it.size }), type.bodySmall.copy(fontFeatureSettings = TNUM), color.onSurfaceVariant) }
                    RoundIcon(Icons.Rounded.DeleteOutline, "Eliminar los episodios de ${x.title}") { m.askRemove(l) } } }
                items(l, { it.id }) { d -> DownRow(m, d, d.n.ifEmpty { "Episodio ${d.e}" }, false) } }
        }
    }
}
private fun LazyListScope.part(t: String) = item(t) { Text(t, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp), style = type.titleLargeEmphasized) }

/** En la tele, OK abre las opciones: ahí está «Eliminar». Con el dedo o el ratón se reproduce y las opciones van en su botón. */
@Composable private fun DownRow(m: AppModel, d: Download, name: String, pic: Boolean) { val tv = LocalTv.current; val g = m.progOf(d); val r = m.dl.run?.takeIf { it.id == d.id }; val open = { m.showDownload(d) }
    ItemRow(hold = open, holdLabel = "Más opciones", click = { if (d.done && !tv) m.playDownload(d) else open() }) {
        if (pic) Poster(m.dl.item(d).l, "", Modifier.width(44.dp), MaterialTheme.shapes.small) else Text("T${d.s} E${d.e}", Modifier.widthIn(min = 54.dp), color.onSurfaceVariant, style = type.labelLarge.copy(fontFeatureSettings = TNUM))
        Column(Modifier.weight(1f)) { Line(name, type.titleMedium, lines = 2); Line(m.dlText(d), type.bodySmall.copy(fontFeatureSettings = TNUM), if (d.state == DlState.ERROR) color.error else color.onSurfaceVariant, Modifier.padding(top = 2.dp), 2)
            if (!d.done) { val f = r?.part ?: if (d.size > 0) d.got.toFloat() / d.size else 0f; if (f > 0) Meter(f, Modifier.padding(top = 8.dp).fillMaxWidth(), color.primary) }
            else if (g != null && !g.done && g.d > 0 && g.t > 0) Meter(g.t.toFloat() / g.d, Modifier.padding(top = 8.dp).fillMaxWidth(), color.primary) }
        if (g?.done == true) Icon(Icons.Rounded.Check, "Visto", Modifier.size(20.dp), tint = color.onSurfaceVariant)
        if (!tv && !d.done) RoundIcon(if (d.state == DlState.QUEUED) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (d.state == DlState.QUEUED) "Pausar la descarga" else "Reanudar la descarga") { if (d.state == DlState.QUEUED) m.dl.pause(listOf(d.id)) else m.dl.resume(listOf(d.id)) }
        if (!tv) RoundIcon(Icons.Rounded.MoreVert, "Opciones de $name") { open() }
    }
}

/** En la ficha: cómo va la descarga de la película o cuántos episodios hay guardados. */
@Composable fun DownloadLine(m: AppModel, kind: String, id: String, modifier: Modifier = Modifier) { val p = m.src.playlist?.id
    val l = if (kind == MOVIE) listOfNotNull(m.dl.of(p, MOVIE, id)) else m.dl.episodes(p, id); if (l.isEmpty()) return; val on = l.firstOrNull { it.id == m.dl.run?.id } ?: l.firstOrNull { !it.done }; val n = l.count { it.done }
    Column(modifier) {
        if (n > 0) Text(if (kind == MOVIE) "Disponible sin conexión  ·  ${bytes(l[0].size)}" else many(n, "episodio disponible", "episodios disponibles") + " sin conexión  ·  ${bytes(l.filter { it.done }.sumOf { it.size })}", color = color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
        if (on != null) { Text((if (kind == SERIES) "T${on.s} E${on.e}  ·  " else "") + m.dlText(on), color = if (on.state == DlState.ERROR) color.error else color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
            val r = m.dl.run?.takeIf { it.id == on.id }; val f = r?.part ?: if (on.size > 0) on.got.toFloat() / on.size else 0f; if (f > 0) Meter(f, Modifier.padding(top = 8.dp).fillMaxWidth(), color.primary) }
    }
}
