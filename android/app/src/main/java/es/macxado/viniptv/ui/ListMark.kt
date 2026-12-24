package es.macxado.viniptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.AppModel

/* Cambiar de lista desde el logo. Con una sola lista, el logo no hace nada y no se ve ningún nombre. */

private val AppModel.listNow get() = (src.playlist ?: store.active)?.name.orEmpty()
@Composable private fun Modifier.switches(m: AppModel) = if (!m.lists) this else offset(x = (-8).dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Cambiar de lista", role = Role.Button) { m.pickList() }.padding(horizontal = 8.dp)
/** Filete, nombre de la lista y flechas. Solo si se ha pedido en Ajustes. */
@Composable private fun RowScope.ListTag(m: AppModel) { if (!m.lists || !m.store.settings.listName) return
    Box(Modifier.padding(horizontal = 12.dp).size(1.dp, 16.dp).background(color.onSurface.copy(alpha = .22f)))
    Line(m.listNow, type.labelLarge, color.onSurfaceVariant, Modifier.weight(1f, false)); Icon(Icons.Rounded.UnfoldMore, null, Modifier.padding(start = 3.dp).size(14.dp), tint = color.onSurfaceVariant)
}
/** Logo de la cabecera de Directo. */
@Composable fun HomeLogo(m: AppModel) = Row(Modifier.switches(m).then(if (m.lists) Modifier.heightIn(min = 48.dp) else Modifier), verticalAlignment = Alignment.CenterVertically) { ViniPtvLogo(LogoVariant.Full, height = 30.dp); ListTag(m) }
/** Título de una sección, donde no está el logo. Fútbol no lo lleva: sus partidos no son de una lista. */
@Composable fun HomeTitle(m: AppModel, text: String, style: TextStyle) = Row(if (LocalTv.current) Modifier else Modifier.switches(m), verticalAlignment = Alignment.CenterVertically) { Text(text, style = style, maxLines = 1); if (!LocalTv.current) ListTag(m) }
/** Logo sobre el nombre de la lista, para donde no cabe al lado: el menú de la TV. */
@Composable fun NameLogo(m: AppModel, height: Dp, hot: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) { val ink = if (hot) color.onSurface else color.onSurfaceVariant
    ViniPtvLogo(LogoVariant.Icon, height = height)
    Column(Modifier.padding(start = 10.dp)) { ViniPtvLogo(LogoVariant.Wordmark, height = 12.dp)
        Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) { Line(m.listNow, type.labelLarge, ink, Modifier.weight(1f, false)); Icon(Icons.Rounded.UnfoldMore, null, Modifier.padding(start = 2.dp).size(13.dp), tint = ink) } }
}
/** En la barra lateral de la tablet y del ordenador, siempre a la vista. */
@Composable fun RailLogo(m: AppModel) = Column(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Cambiar de lista", role = Role.Button) { m.pickList() }.widthIn(min = 56.dp, max = 76.dp).padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    Box(Modifier.heightIn(min = 40.dp), Alignment.Center) { ViniPtvLogo(LogoVariant.Icon, height = 30.dp) }
    if (m.store.settings.listName) Text(m.listNow, color = color.onSurfaceVariant, style = type.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}
