package es.macxado.viniptv

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.ui.SettingsScreen
import es.macxado.viniptv.ui.ViniTheme
import es.macxado.viniptv.ui.page
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Ajustes con ratón. Capturas en build/capturas. */
class SettingsTest {
    private fun open(name: String, w: Int, h: Int, d: Float, act: (AppModel, (Float, Float) -> Unit) -> Unit) {
        val dir = Files.createTempDirectory("ajustes").toFile(); val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val m = AppModel(Host(dir), File(dir, "datos"), OkHttpClient(), scope = scope); m.store.update { it.copy(playlists = listOf(Playlist("a", "m3u", "Casa", updated = 1)), active = "a") }
        val scene = ImageComposeScene(w, h, Density(d)) { ViniTheme(m.store.settings) { Surface(Modifier.fillMaxSize().page(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { SettingsScreen(m, 0.dp) } } }
        try { var t = 0L; fun run(n: Int = 40) = (1..n).map { t += 16_000_000; scene.render(t) }.last()
            run(); act(m) { x, y -> val at = Offset(x * d, y * d); scene.sendPointerEvent(PointerEventType.Move, at); scene.sendPointerEvent(PointerEventType.Press, at); run(4); scene.sendPointerEvent(PointerEventType.Release, at); run() }
            File("build/capturas").mkdirs(); File("build/capturas/$name.png").writeBytes(run().encodeToData()!!.bytes) } finally { scene.close(); scope.cancel(); dir.deleteRecursively() }
    }
    @Test fun normal() = open("ajustes", 1280, 800, 1f) { m, click -> click(300f, 200f); assertEquals("se abre al lado, no encima", 0, m.pages.size); assert(m.part != Part.LISTS) { "no ha cambiado de apartado" } }
    @Test fun ultrapanoramico() = open("ajustes-ancho", 3440, 1440, 1.35f) { m, _ -> m.part = Part.LOOK }
    @Test fun estrecho() = open("ajustes-estrecho", 520, 800, 1f) { m, click -> click(200f, 170f); assertEquals("en una ventana estrecha se abre en su página", 1, m.pages.size) }
}
