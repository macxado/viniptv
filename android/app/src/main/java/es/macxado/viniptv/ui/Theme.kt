package es.macxado.viniptv.ui

import android.os.Build
import android.provider.Settings.Global
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.platform.LocalConfiguration
import es.macxado.viniptv.data.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import es.macxado.viniptv.R

/** Lo que Material no nombra. [now] marca «ahora» y «en emisión»; [focus] es el relleno del foco en la tele. */
@Immutable
data class Brand(val focus: Color, val now: Color, val nowOnLight: Color, val past: Color, val hair: Color, val cell: Color, val cellNow: Color, val calm: Boolean,
    val dark: Boolean = true, val glass: Boolean = false, val glows: List<Color> = emptyList(),
    /** Ficha de los logos: oscura siempre, porque casi todos están pensados para fondo oscuro. */
    val plate: Color = Color(0xFF1D1B18), val plateOn: Color = Color(0xFF2F2B26),
    /** Relleno denso de hojas, diálogos y paneles: se lee aunque debajo haya vídeo. */
    val sheet: Color = Color(0xFF161412),
    /** Símbolo del logo: el color principal si se ha elegido uno o manda el del sistema; si no, el propio del tema. */
    val mark: Color = Color(0xFFC8A46A),
    /** Ajuste «Desenfoque»: sin él, lo que flota en los temas translúcidos es casi opaco. */
    val blur: Boolean = true)

private val Night = Brand(Color(0xFFEFE9DF), Color(0xFFC8A46A), Color(0xFF7A5C2A), Color(0xFF928B7F), Color(0xFF26231F), Color(0xFF161412), Color(0xFF24211D), calm = false)
val LocalBrand = staticCompositionLocalOf { Night }

private val Ivory = Color(0xFFEFE9DF); private val Ink = Color(0xFF12100E)
/* Medianoche: laca cálida, marfil y nada más. */
private val NightScheme = darkColorScheme(
    primary = Ivory, onPrimary = Ink, primaryContainer = Color(0xFF35302A), onPrimaryContainer = Ivory, inversePrimary = Color(0xFF5C5346),
    secondary = Color(0xFFCFC8BC), onSecondary = Ink, secondaryContainer = Color(0xFF2B2722), onSecondaryContainer = Ivory,
    tertiary = Color(0xFFC8A46A), onTertiary = Ink, tertiaryContainer = Color(0xFF3A2E1A), onTertiaryContainer = Color(0xFFEBD3A8),
    background = Color(0xFF0D0C0B), onBackground = Ivory, surface = Color(0xFF0D0C0B), onSurface = Ivory, surfaceVariant = Color(0xFF1D1B18), onSurfaceVariant = Color(0xFFA8A196), surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF2F2B26), surfaceDim = Color(0xFF0A0908), surfaceContainerLowest = Color(0xFF080706), surfaceContainerLow = Color(0xFF121110), surfaceContainer = Color(0xFF161412), surfaceContainerHigh = Color(0xFF1D1B18), surfaceContainerHighest = Color(0xFF272420),
    outline = Color(0xFF6B645A), outlineVariant = Color(0xFF3A3530), error = Color(0xFFE8A29A), onError = Color(0xFF2A0F0B), errorContainer = Color(0xFF3B1D19), onErrorContainer = Color(0xFFF6CFC9),
    inverseSurface = Ivory, inverseOnSurface = Ink, scrim = Color.Black,
)
/** Colores con nombre que se pueden elegir. El guion vacío es el color propio de cada tema. */
val SEEDS = listOf("#b5603a" to "Cobre", "#b3404a" to "Granate", "#b84a7c" to "Rosa", "#2f74a8" to "Mar", "#1f8a8a" to "Laguna", "#3f8a55" to "Bosque", "#7d8a35" to "Oliva", "#b98a2c" to "Ámbar", "#77777a" to "Grafito")
fun hueSeed(h: Int) = Tones.hex(Tones.color(50.0, 46.0, h.toDouble()))

/** Un tema es solo color: la forma de las pantallas es la misma en todos. Mismos valores que look.THEMES en app/js/look.js.
 *  [h] y [nc]: matiz y croma de los neutros. [base] y [card]: tonos del fondo y de las tarjetas en oscuro. [pri]: tono del foco. [now]: color de «ahora», en oscuro y en claro; nulo, el del foco.
 *  [gl]: matices de los tres brillos del fondo, solo en los translúcidos; [gc], su croma en oscuro y en claro. */
@Immutable class Theme(val id: String, val name: String, val h: Double, val nc: Double, val base: Double, val card: Double, val pri: Int, val now: Pair<Long, Long>? = null, val gl: List<Double>? = null, val gc: Pair<Double, Double> = 0.0 to 0.0) { val glass get() = gl != null }
val THEMES = listOf(
    Theme("night", "Medianoche", 80.0, 4.0, 5.0, 7.0, 93, 0xFFC8A46A to 0xFF7D5A1E),
    Theme("black", "Negro", 0.0, 0.0, 0.0, 7.0, 100),
    Theme("graphite", "Grafito", 255.0, 4.0, 11.0, 15.0, 95, 0xFF8FB4CF to 0xFF33607F),
    Theme("forest", "Bosque", 155.0, 7.0, 6.0, 10.0, 93, 0xFFA3C585 to 0xFF46682C),
    Theme("glass", "Cristal", 265.0, 2.0, 5.0, 7.0, 100, gl = listOf(265.0, 75.0, 231.0), gc = 17.0 to 9.0),
    Theme("ocean", "Océano", 240.0, 6.0, 5.0, 7.0, 97, 0xFF7FC9DC to 0xFF1D6678, listOf(250.0, 210.0, 230.0), 24.0 to 13.0),
    Theme("sunset", "Atardecer", 50.0, 5.0, 5.0, 7.0, 97, 0xFFF0B27A to 0xFF8A4E16, listOf(62.0, 250.0, 45.0), 25.0 to 13.0),
    Theme("wine", "Burdeos", 15.0, 6.0, 5.0, 7.0, 96, 0xFFE3A08E to 0xFF8C4030, listOf(14.0, 45.0, 25.0), 25.0 to 12.0),
)
fun themeOf(id: String) = THEMES.firstOrNull { it.id == id } ?: THEMES[0]

/** Tema, modo y color elegidos, ya resueltos en colores. [seed] nulo deja el color propio del tema. */
data class Palette(val scheme: ColorScheme, val brand: Brand)
fun paletteOf(theme: String, dark: Boolean, seed: Color?, system: ColorScheme? = null): Palette {
    val th = themeOf(theme); val glass = th.glass
    if (th.id == "night" && dark && seed == null && system == null) return Palette(NightScheme, Night)
    val sd = (system?.primary ?: seed)?.let(Tones::of); val grey = sd != null && sd[1] < 6
    val h = sd?.get(2) ?: th.h; val nc = if (grey) 0.0 else if (sd != null) 5.0 else if (dark) th.nc else minOf(th.nc, 4.0); val pc = if (sd == null || grey) nc else sd[1].coerceIn(34.0, 52.0)
    // Los tonos oscuros se escriben como en Medianoche y aquí se llevan a los de cada tema.
    fun k(t: Int): Double { val l = t.toDouble(); return if (!dark || glass || l >= 60) l else if (l <= 5) th.base * l / 5 else if (l < 7) th.base + (th.card - th.base) * (l - 5) / 2 else th.card + (60 - th.card) * (l - 7) / 53 }
    fun n(t: Int) = Tones.color(k(t), nc, h)
    fun nv(t: Int) = Tones.color(k(t), nc * 1.7, h)
    fun p(t: Int) = Tones.color(t.toDouble(), pc, h)
    val own = sd == null; val mark = if (own) th.now?.let { Color(if (dark) it.first else it.second) } else null
    val pri = if (dark) (if (own) n(th.pri) else Tones.color(87.0, minOf(pc, 26.0), h)) else if (own) n(13) else p(36); val onPri = if (dark) p(10) else n(99)
    val now = mark ?: if (own) pri else p(if (dark) 80 else 40)
    val white = Color.White
    val s = if (dark) darkColorScheme(
        primary = pri, onPrimary = onPri, primaryContainer = p(27), onPrimaryContainer = p(93), inversePrimary = p(38),
        secondary = nv(83), onSecondary = nv(8), secondaryContainer = nv(20), onSecondaryContainer = nv(93), tertiary = now, onTertiary = p(8), tertiaryContainer = p(24), onTertiaryContainer = p(90),
        background = n(5), onBackground = n(94), surface = n(5), onSurface = n(94), surfaceVariant = nv(13), onSurfaceVariant = nv(70), surfaceTint = Color.Transparent,
        surfaceBright = n(20), surfaceDim = n(3), surfaceContainerLowest = n(3), surfaceContainerLow = n(7), surfaceContainer = n(9), surfaceContainerHigh = n(13), surfaceContainerHighest = n(17),
        outline = nv(48), outlineVariant = nv(25), error = Color(0xFFF2A299), onError = Color(0xFF2A0B08), errorContainer = Color(0xFF3B1916), onErrorContainer = Color(0xFFFBD5CF), inverseSurface = n(93), inverseOnSurface = n(10), scrim = Color.Black,
    ) else lightColorScheme(
        primary = pri, onPrimary = onPri, primaryContainer = p(89), onPrimaryContainer = p(12), inversePrimary = p(82),
        secondary = nv(28), onSecondary = nv(99), secondaryContainer = nv(87), onSecondaryContainer = nv(14), tertiary = now, onTertiary = nv(99), tertiaryContainer = p(88), onTertiaryContainer = p(14),
        background = n(97), onBackground = n(10), surface = n(97), onSurface = n(10), surfaceVariant = nv(90), onSurfaceVariant = nv(37), surfaceTint = Color.Transparent,
        surfaceBright = n(86), surfaceDim = n(88), surfaceContainerLowest = n(99), surfaceContainerLow = n(95), surfaceContainer = n(93), surfaceContainerHigh = n(91), surfaceContainerHighest = n(87),
        outline = nv(52), outlineVariant = nv(80), error = Color(0xFF9C2B20), onError = white, errorContainer = Color(0xFFF7D9D4), onErrorContainer = Color(0xFF3B0D08), inverseSurface = n(15), inverseOnSurface = n(96), scrim = Color.Black,
    )
    val b = Brand(pri, now, mark?.let(Tones::of)?.let { Tones.color(if (dark) 40.0 else 84.0, if (dark) it[1] else minOf(it[1], 32.0), it[2]) } ?: if (own) onPri else p(if (dark) 34 else 84), nv(if (dark) 60 else 43), nv(if (dark) 14 else 88), n(if (dark) 7 else 94), n(if (dark) 12 else 89), calm = false, dark = dark,
        plate = n(if (dark) 13 else 17), plateOn = n(if (dark) 20 else 24), sheet = n(if (dark) 9 else 95), mark = if (own) now else pri)
    if (!glass) return Palette(s, b)
    // Cristal: todo lo que reposa es luz translúcida sobre los brillos del fondo; lo que flota desenfoca lo que tiene debajo (ver Glass.kt).
    val gl = if (own) th.gl!! else listOf(h, h + 16, h - 34)
    fun g(t: Int, hue: Double, a: Float) = Tones.color(t.toDouble(), if (grey) 0.0 else if (own) (if (dark) th.gc.first else th.gc.second) else if (dark) 36.0 else 19.0, (hue + 360) % 360).copy(alpha = a)
    fun v(d: Float, l: Float) = white.copy(alpha = if (dark) d else l)
    return Palette(
        s.copy(onSurface = n(if (dark) 98 else 8), onBackground = n(if (dark) 98 else 8), onSurfaceVariant = nv(if (dark) 82 else 34), secondary = nv(if (dark) 89 else 24), surfaceContainerLowest = if (dark) Color.Black.copy(alpha = .16f) else v(0f, .3f), surfaceContainerLow = v(.045f, .38f), surfaceContainer = v(.075f, .5f), surfaceContainerHigh = v(.105f, .62f), surfaceContainerHighest = v(.17f, .82f), surfaceBright = v(.24f, .95f), surfaceVariant = v(.1f, .6f), secondaryContainer = v(.15f, .75f), outlineVariant = if (dark) v(.17f, 0f) else Color.Black.copy(alpha = .13f)),
        b.copy(glass = true, hair = if (dark) v(.1f, 0f) else Color.Black.copy(alpha = .07f), cell = v(.07f, .5f), cellNow = v(.13f, .86f), past = nv(if (dark) 72 else 38), plate = if (dark) Color.Black.copy(alpha = .28f) else n(19), plateOn = if (dark) Color.Black.copy(alpha = .4f) else n(26), sheet = n(if (dark) 12 else 95),
            glows = if (dark) listOf(g(37, gl[0], .6f), g(31, gl[1], .5f), g(34, gl[2], .46f)) else listOf(g(80, gl[0], .75f), g(86, gl[1], .7f), g(83, gl[2], .62f))),
    )
}

@OptIn(ExperimentalTextApi::class)
val Geist = FontFamily(listOf(400, 500, 600, 700).map { Font(R.font.geist, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
const val TNUM = "tnum"

private val Type = Typography().run {
    fun TextStyle.g(w: Int, track: Float = 0f) = copy(fontFamily = Geist, fontWeight = FontWeight(w), letterSpacing = track.em)
    copy(
        displayLarge = displayLarge.g(600, -.045f), displayMedium = displayMedium.g(600, -.04f), displaySmall = displaySmall.g(600, -.035f),
        headlineLarge = headlineLarge.g(500, -.03f), headlineMedium = headlineMedium.g(500, -.025f), headlineSmall = headlineSmall.g(500, -.02f),
        titleLarge = titleLarge.g(500, -.015f), titleMedium = titleMedium.g(500, -.005f), titleSmall = titleSmall.g(500),
        bodyLarge = bodyLarge.g(400), bodyMedium = bodyMedium.g(400), bodySmall = bodySmall.g(400, .005f),
        labelLarge = labelLarge.g(500), labelMedium = labelMedium.g(500), labelSmall = labelSmall.g(500, .01f),
        displayLargeEmphasized = displayLarge.g(700, -.05f), displayMediumEmphasized = displayMedium.g(700, -.045f), displaySmallEmphasized = displaySmall.g(700, -.04f),
        headlineLargeEmphasized = headlineLarge.g(600, -.035f), headlineMediumEmphasized = headlineMedium.g(600, -.03f), headlineSmallEmphasized = headlineSmall.g(600, -.025f),
        titleLargeEmphasized = titleLarge.g(600, -.02f), titleMediumEmphasized = titleMedium.g(600, -.01f), titleSmallEmphasized = titleSmall.g(600),
        bodyLargeEmphasized = bodyLarge.g(500), bodyMediumEmphasized = bodyMedium.g(500), bodySmallEmphasized = bodySmall.g(500),
        labelLargeEmphasized = labelLarge.g(600), labelMediumEmphasized = labelMedium.g(600), labelSmallEmphasized = labelSmall.g(600),
    )
}

private val LocalChoice = staticCompositionLocalOf { Settings() }
@Composable
fun ViniTheme(st: Settings, forceDark: Boolean = false, content: @Composable () -> Unit) {
    val ctx = LocalContext.current; val off = remember { Global.getFloat(ctx.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val calm = st.motion == "lite" || (st.motion == "auto" && off); val sys = isSystemInDarkTheme(); val dark = forceDark || when (st.mode) { "light" -> false; "auto" -> sys; else -> true }
    // En la tele «Del sistema» usa el color que mandó el móvil: Android TV no tiene fondo del que sacarlo.
    val dyn = st.tint == "system" && Build.VERSION.SDK_INT >= 31 && !(LocalTv.current && st.seed.isNotEmpty())
    val pal = remember(st.theme, st.tint, st.seed, dark, dyn, LocalConfiguration.current) { paletteOf(st.theme, dark, Tones.parse(if (st.tint == "system") st.seed else st.tint), if (!dyn) null else if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) }
    CompositionLocalProvider(LocalChoice provides st, LocalBrand provides pal.brand.copy(calm = calm, blur = st.blur)) {
        MaterialExpressiveTheme(
            colorScheme = pal.scheme, motionScheme = if (calm) MotionScheme.standard() else MotionScheme.expressive(),
            shapes = Shapes(extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(32.dp)),
            typography = Type, content = content,
        )
    }
}
/** Lo que va encima del vídeo usa siempre la versión oscura del tema. */
@Composable fun OnVideo(content: @Composable () -> Unit) = if (brand.dark) content() else ViniTheme(LocalChoice.current, true) { CompositionLocalProvider(LocalContentColor provides color.onSurface, content = content) }
/** El color de este dispositivo, para que lo usen también las teles de la cuenta. */
fun systemSeed(ctx: android.content.Context) = if (Build.VERSION.SDK_INT >= 31) Tones.hex(dynamicLightColorScheme(ctx).primary) else ""
val brand @Composable get() = LocalBrand.current
val type @Composable get() = MaterialTheme.typography
val color @Composable get() = MaterialTheme.colorScheme
val motion @Composable get() = MaterialTheme.motionScheme
