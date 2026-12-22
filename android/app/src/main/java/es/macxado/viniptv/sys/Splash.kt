package es.macxado.viniptv.sys

import android.app.Activity
import android.os.Build
import es.macxado.viniptv.R
import es.macxado.viniptv.ui.themeOf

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
