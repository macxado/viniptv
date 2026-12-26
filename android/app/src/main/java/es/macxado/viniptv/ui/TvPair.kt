package es.macxado.viniptv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.Page
import es.macxado.viniptv.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Alta desde el móvil: la tele muestra un QR y el móvil rellena los datos. La página solo existe mientras se ve esta pantalla. */
@Composable fun TvPair(m: AppModel, pg: Page.Pair) {
    var url by remember { mutableStateOf<String?>(null) }; var say by remember { mutableStateOf("Preparando el código…") }; var bad by remember { mutableStateOf(false) }; var turn by remember { mutableIntStateOf(0) }
    DisposableEffect(turn) {
        val sv = PairServer(m, pg.list?.id, pg.wire) { t, e -> say = t; bad = e }; url = null; bad = false; say = "Preparando el código…"
        val job = m.scope.launch {
            val u = withContext(Dispatchers.IO) { runCatching { sv.start(m.host.page()) }.onFailure { Log.add("Alta con el móvil", it) }.getOrNull() }
            if (u == null) { say = "La TV no está conectada a la red."; bad = true } else { url = u; say = "Esperando al móvil…" }
            while (u != null) { delay(3000); if (sv.dead) { url = null; say = "El código ha caducado."; bad = true; break } }
        }
        onDispose { job.cancel(); sv.closeSoon() }
    }
    Row(Modifier.fillMaxSize().page().padding(horizontal = 80.dp), Arrangement.spacedBy(64.dp), Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(300.dp).clip(RoundedCornerShape(28.dp)).background(if (url != null) color.primary else color.surfaceContainer), Alignment.Center) { url?.let { Qr(it, Modifier.fillMaxSize().padding(26.dp)) } ?: if (!bad) Loading() else Unit }
            Text(url?.removePrefix("http://").orEmpty(), Modifier.padding(top = 14.dp), color.onSurfaceVariant, style = type.bodyMedium.copy(fontFeatureSettings = TNUM))
        }
        Column(Modifier.weight(1f)) {
            Text(if (pg.wire) "WireGuard desde el móvil" else "Configurar desde el móvil", style = type.displaySmallEmphasized)
            listOf("Conecta el móvil a la misma red que la TV.", "Escanea el código con el móvil.", if (pg.wire) "Elige el archivo .conf y envíalo." else "Escribe los datos y envíalos.").forEachIndexed { i, t -> Row(Modifier.padding(top = if (i == 0) 22.dp else 10.dp)) { Text("${i + 1}", Modifier.width(26.dp), color.onSurfaceVariant, style = type.bodyLargeEmphasized); Text(t, color = color.secondary, style = type.bodyLarge) } }
            Text(say, Modifier.padding(top = 24.dp).heightIn(min = 48.dp), if (bad) color.error else color.onSurface, style = type.titleMediumEmphasized)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) {
                if (bad && url == null) Act("Otro código") { turn++ }
                if (!pg.wire) Act("Escribir con el mando") { m.pages.removeAt(m.pages.lastIndex); m.pages += Page.Form(pg.list ?: blank("xtream"), pg.list == null) }; Act("Cancelar") { m.back() }
            }
        }
    }
}
@Composable internal fun Qr(text: String, modifier: Modifier) {
    val q = remember(text) { Encoder.encode(text, ErrorCorrectionLevel.M).matrix }; val ink = Color(0xFF0D0C0B)
    Canvas(modifier.semantics { contentDescription = "Código QR para abrir $text" }) { val k = size.width / q.width; for (y in 0 until q.height) for (x in 0 until q.width) if (q[x, y].toInt() == 1) drawRect(ink, Offset(x * k, y * k), Size(k + .5f, k + .5f)) }
}
