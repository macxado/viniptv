package es.macxado.viniptv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.R

enum class LogoVariant { Icon, Wordmark, Full }

/** Logo de VINIPTV. Los trazos son blancos y se tiñen con el tema en uso, así que hay un solo archivo por pieza.
 *  [height] es la altura del símbolo; en [LogoVariant.Wordmark], la de las letras. Las proporciones y la separación son las del original.
 *  Sin fondo, marco, sombra ni degradado. Icon para espacios reducidos, Wordmark si solo hace falta el nombre, Full si hay sitio. */
@Composable fun ViniPtvLogo(variant: LogoVariant, modifier: Modifier = Modifier, height: Dp = 28.dp, symbol: Color = brand.mark, text: Color = color.onBackground) =
    Row(modifier.clearAndSetSemantics { contentDescription = "VINIPTV" }, verticalAlignment = Alignment.CenterVertically) {
        if (variant != LogoVariant.Wordmark) Piece(R.drawable.logo_icon, height, 240f / 268.7f, symbol)
        if (variant == LogoVariant.Full) Spacer(Modifier.width(height * (72.4f / 268.7f)))
        if (variant != LogoVariant.Icon) Piece(R.drawable.logo_wordmark, if (variant == LogoVariant.Full) height * (120.35f / 268.7f) else height, 934.4f / 120.35f, text)
    }
@Composable private fun Piece(@DrawableRes id: Int, h: Dp, ratio: Float, tint: Color) = Image(painterResource(id), null, Modifier.size(h * ratio, h), contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(tint))

/** Entrada: recoge el símbolo donde lo deja el arranque del sistema, lo aparta y el nombre sale de detrás. La app carga mientras tanto.
 *  Un toque o una tecla la salta. Con las animaciones del sistema quitadas, el logo solo se funde. */
@Composable fun Intro(done: () -> Unit) {
    val go = remember { Animatable(0f) }; val out = remember { Animatable(1f) }; val move = motion.slowSpatialSpec<Float>(); val fade = motion.defaultEffectsSpec<Float>()
    LaunchedEffect(Unit) { calm(); delay(120); go.animateTo(1f, move); delay(260); out.animateTo(0f, fade); done() }
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = out.value }.page().pointerInput(Unit) { detectTapGestures { done() } }.clearAndSetSemantics {}, Alignment.Center) {
        val h = minOf(72.dp, maxWidth * .74f * (268.7f / 1246.8f)); val from = 104.dp / h
        Row(Modifier.graphicsLayer { val s = from + (1 - from) * go.value; scaleX = s; scaleY = s; translationX = (1 - go.value) * s * (h.toPx() * (1246.8f - 240f) / 268.7f) / 2 }, verticalAlignment = Alignment.CenterVertically) {
            ViniPtvLogo(LogoVariant.Icon, height = h)
            Box(Modifier.padding(start = h * (50f / 268.7f)).clipToBounds().padding(start = h * (22.4f / 268.7f))) { ViniPtvLogo(LogoVariant.Wordmark, Modifier.graphicsLayer { translationX = (go.value - 1) * size.width * 1.05f }, h * (120.35f / 268.7f)) }
        }
    }
}

/** Espera a que la pantalla vaya fluida: mientras la app monta la primera pantalla, la animación se perdería a saltos. Como mucho, 1,2 s. */
private suspend fun calm() { var last = withFrameNanos { it }; val t0 = last; var ok = 0; while (ok < 3 && last - t0 < 1_200_000_000L) { val n = withFrameNanos { it }; ok = if (n - last < 40_000_000L) ok + 1 else 0; last = n } }

/** Deja elegido el aspecto de la próxima pantalla de arranque, que Android dibuja antes de que exista la app. */
fun splashLook(act: Activity, theme: String, dark: Boolean, system: Boolean) { if (Build.VERSION.SDK_INT < 31) return
    val id = when { system -> if (dark) R.style.Splash_system_dark else R.style.Splash_system_light; else -> SPLASH[themeOf(theme).id + if (dark) "_dark" else "_light"] ?: return }
    runCatching { act.splashScreen.setSplashScreenTheme(id) }
}
private val SPLASH = mapOf(
    "night_dark" to R.style.Splash_night_dark,
    "night_light" to R.style.Splash_night_light,
    "black_dark" to R.style.Splash_black_dark,
    "black_light" to R.style.Splash_black_light,
    "graphite_dark" to R.style.Splash_graphite_dark,
    "graphite_light" to R.style.Splash_graphite_light,
    "forest_dark" to R.style.Splash_forest_dark,
    "forest_light" to R.style.Splash_forest_light,
    "glass_dark" to R.style.Splash_glass_dark,
    "glass_light" to R.style.Splash_glass_light,
    "ocean_dark" to R.style.Splash_ocean_dark,
    "ocean_light" to R.style.Splash_ocean_light,
    "sunset_dark" to R.style.Splash_sunset_dark,
    "sunset_light" to R.style.Splash_sunset_light,
    "wine_dark" to R.style.Splash_wine_dark,
    "wine_light" to R.style.Splash_wine_light,
)
