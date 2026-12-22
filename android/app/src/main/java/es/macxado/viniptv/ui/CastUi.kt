package es.macxado.viniptv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.PState

/** Lo que se ve en el hueco del vídeo mientras suena en otro dispositivo. Deja libre el centro, que es de los mandos. */
@Composable fun CastFace(m: AppModel, modifier: Modifier) = BoxWithConstraints(modifier.background(Color(0xFF0B0B0C))) {
    val tall = maxHeight > 260.dp
    val c = m.pb.cast; val d = c.dev ?: return@BoxWithConstraints; val w = Color.White
    if (maxWidth < 200.dp) return@BoxWithConstraints Icon(Icons.Rounded.CastConnected, "Transmitiendo en ${d.name}", Modifier.align(Alignment.Center).size(24.dp), w)
    Column(Modifier.align(BiasAlignment(0f, -.62f)).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.background(w.copy(alpha = .1f), CircleShape).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(Icons.Rounded.CastConnected, null, Modifier.size(20.dp), w); Line(if (c.joining) "Conectando con ${d.name}" else if (m.pb.state == PState.OPENING) "Abriendo en ${d.name}" else "Transmitiendo en ${d.name}", type.labelLarge, w, Modifier.weight(1f, false)) }
        if (c.codec.isNotEmpty() && !c.joining && tall) Line("Audio ${c.codec}: algunos dispositivos no lo reproducen", type.bodySmall, w.copy(alpha = .78f), Modifier.padding(top = 8.dp))
    }
}
@Composable fun CastButton(m: AppModel, tint: Color = LocalContentColor.current) = RoundIcon(if (m.pb.cast.on) Icons.Rounded.CastConnected else Icons.Rounded.Cast, if (m.pb.cast.on) "Opciones de transmisión" else "Transmitir a un dispositivo", tint = tint) { m.castMenu() }
