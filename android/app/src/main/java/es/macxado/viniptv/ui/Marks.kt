package es.macxado.viniptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.Option
import es.macxado.viniptv.Sheet
import es.macxado.viniptv.data.Group
import es.macxado.viniptv.data.many

/* Mover varios grupos o canales a la vez. Se marcan en el orden en el que tienen que quedar y se llevan juntos a su sitio. */

/** [ids]: lo marcado, en el orden en que se ha marcado. [aim]: se está eligiendo detrás de cuál van. */
internal class Marks {
    var on by mutableStateOf(false); private set
    var ids by mutableStateOf(emptyList<String>()); var aim by mutableStateOf(false)
    fun start(id: String? = null) { on = true; aim = false; ids = listOfNotNull(id) }
    fun stop() { on = false; clear() }
    fun clear() { aim = false; ids = emptyList() }
    fun flip(id: String) { ids = if (id in ids) ids - id else ids + id }
    /** Atrás: primero deja de elegir sitio y luego sale. */
    fun back() { if (aim) aim = false else stop() }
}

/** [l] con los [ids] juntos y en ese orden, a partir del puesto [to] de los que no se mueven. */
internal fun gather(l: List<Group>, ids: List<String>, to: Int): List<Group> { val by = l.associateBy { it.id }; val set = ids.toSet(); val rest = l.filterTo(ArrayList()) { it.id !in set }; rest.addAll(to.coerceIn(0, rest.size), ids.mapNotNull(by::get)); return rest }

/** A dónde se puede llevar lo marcado. [go] recibe el puesto. */
internal fun Marks.places(go: (Int) -> Unit) = listOf(Option("Al principio", icon = Icons.Rounded.VerticalAlignTop) { go(0) }, Option("Al final", icon = Icons.Rounded.VerticalAlignBottom) { go(Int.MAX_VALUE) }, Option("Elegir sitio", icon = Icons.Rounded.PinDrop) { aim = true })

/** Lo mismo en un menú: es lo que sale en la TV. */
internal fun markSheet(mk: Marks, seen: List<Group>, go: (Int) -> Unit) = Sheet(if (mk.ids.isEmpty()) "Mover varios" else many(mk.ids.size, "marcado", "marcados"), buildList { if (mk.ids.isNotEmpty()) { addAll(mk.places(go)); add(Option("Desmarcar", icon = Icons.Rounded.RemoveDone) { mk.ids = emptyList() }) }
    add(Option("Marcar todos", icon = Icons.Rounded.DoneAll) { mk.ids += seen.map { it.id }.filter { it !in mk.ids } }); add(Option("Terminar", icon = Icons.Rounded.Check) { mk.stop() }) })

/** Qué hacer ahora y, en el móvil, cómo terminar. [seen]: lo que deja a la vista el buscador. */
@Composable internal fun MarkHead(mk: Marks, one: String, more: String, seen: List<String>) { val tv = LocalTv.current; val n = mk.ids.size; val rest = seen.filter { it !in mk.ids }
    Text(if (mk.aim) (if (tv) "Pulsa OK en un $one: " else "Toca un $one: ") + (if (n == 1) "el marcado irá justo debajo." else "los $n marcados irán justo debajo.")
        else if (tv) (if (n == 0) "OK: marcar, en el orden en el que deben quedar. Atrás: terminar." else "OK: marcar. OK pulsado: mover con las flechas. Derecha: llevar a otro sitio. Atrás: terminar.")
        else if (n == 0) "Toca los $more que quieres mover, en el orden en el que deben quedar." else "Elige abajo dónde van o arrastra uno: los demás van con él.",
        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color.onSurfaceVariant, style = if (tv) type.bodySmall else type.bodyLarge)
    if (!tv) Row(Modifier.fillMaxWidth().padding(20.dp, 6.dp, 20.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Text(if (n == 0) "Ninguno marcado" else many(n, "marcado", "marcados"), Modifier.weight(1f), color.onSurfaceVariant, style = type.bodyMedium)
        if (mk.aim) Act("Cancelar", soft = true) { mk.aim = false } else { if (n > 0) Act("Desmarcar", soft = true) { mk.ids = emptyList() }; if (rest.isNotEmpty()) Act("Marcar todos", soft = true) { mk.ids += rest } } }
}

/** El puesto que le toca a la fila, o un círculo vacío si no está marcada. */
@Composable internal fun MarkDot(n: Int) = Box(Modifier.size(28.dp).then(if (n > 0) Modifier.background(color.primary, CircleShape) else Modifier.border(2.dp, color.outline, CircleShape)), Alignment.Center) { if (n > 0) Text("$n", color = color.onPrimary, style = if (n > 99) type.labelSmall else type.labelLargeEmphasized, maxLines = 1) }

/** En el móvil, los sitios a mano bajo la lista. En la TV van en el menú de la fila. */
@Composable internal fun MarkBar(mk: Marks, go: (Int) -> Unit) { if (LocalTv.current || !mk.on || mk.aim || mk.ids.isEmpty()) return
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { mk.places(go).forEach { o -> Tile(o, Modifier.weight(1f).fillMaxHeight()) { o.act() } } } }
