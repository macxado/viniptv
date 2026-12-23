package es.macxado.viniptv

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import es.macxado.viniptv.data.*
import es.macxado.viniptv.ui.*
import org.junit.Assert.*
import org.junit.Test

/** Aspecto: el texto se lee en cualquier tema, modo y color, también sobre los brillos de Cristal. */
class PaletteTest {
    @Test fun contraste() {
        val seeds = listOf<Color?>(null) + SEEDS.map { Tones.parse(it.first) } + (0 until 360 step 30).map { Tones.parse(hueSeed(it)) }; val bad = ArrayList<String>()
        for (t in es.macxado.viniptv.ui.THEMES.map { it.id }) for (dark in listOf(true, false)) for (sd in seeds) { val (c, b) = paletteOf(t, dark, sd)
            // Lo peor que puede haber debajo: el fondo liso y el fondo con cada brillo en su centro.
            val floors = listOf(c.background) + b.glows.map { it.compositeOver(c.background) }
            fun need(n: String, fg: Color, bg: Color, min: Double) = floors.forEach { f -> val under = bg.compositeOver(f); val r = Tones.contrast(fg.compositeOver(under), under); if (r < min) bad += "$t ${if (dark) "oscuro" else "claro"} ${sd?.let(Tones::hex) ?: "tema"} $n %.2f".format(r) }
            val clear = Color.Transparent
            need("texto", c.onSurface, clear, 7.0); need("texto en tarjeta", c.onSurface, b.cellNow, 7.0); need("segundo", c.secondary, b.cell, 4.5); need("tercero", c.onSurfaceVariant, clear, 4.5); need("tercero en tarjeta", c.onSurfaceVariant, b.cell, 4.5); need("pasado", b.past, clear, 3.0)
            need("botón", c.onPrimary, c.primary, 4.5); need("foco", c.onPrimary, b.focus, 4.5); need("foco se distingue", b.focus, b.cell, 3.0); need("texto en la fila enfocada", c.onSurface, b.fill, 7.0); need("segundo en la fila enfocada", c.secondary, b.fill, 4.5); need("borde de la fila enfocada", b.now, b.fill, 3.0); need("ahora", b.now, clear, 3.0); need("ahora en el foco", b.nowOnLight, b.focus, 3.0); need("etiqueta de hora", c.onTertiary, b.now, 4.5); need("error", c.error, clear, 4.5); need("hoja", c.onSurfaceVariant, b.sheet, 4.5) }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    /** Los colores del arranque se escriben aquí a partir de los temas: si cambia un tema, se repite la prueba y listo. */
    @Test fun arranque() {
        fun st(n: String, bg: String, pri: String, ink: String) = "    <style name=\"Splash.$n\" parent=\"Theme.Viniptv\">\n        <item name=\"android:windowSplashScreenBackground\">$bg</item>\n        <item name=\"android:colorPrimary\">$pri</item>\n        <item name=\"android:colorForeground\">$ink</item>\n    </style>\n"
        val o = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!-- Lo escribe PaletteTest.arranque a partir de THEMES. No editar a mano. -->\n<resources>\n")
        for (t in THEMES) for (d in listOf(true, false)) { val (c, b) = paletteOf(t.id, d, null); assertTrue("${t.id} símbolo", Tones.contrast(b.mark, c.background) >= 3.0); o.append(st("${t.id}.${if (d) "dark" else "light"}", Tones.hex(c.background), Tones.hex(b.mark), Tones.hex(c.onBackground))) }
        o.append(st("system.dark", "@color/laca", "@android:color/system_accent1_200", "@android:color/system_neutral1_50")).append(st("system.light", "@android:color/system_neutral1_50", "@android:color/system_accent1_600", "@android:color/system_neutral1_900")).append("</resources>\n")
        val f = java.io.File("src/main/res/values-v31/splash.xml"); val was = if (f.exists()) f.readText() else ""; f.writeText(o.toString()); assertEquals("Colores del arranque actualizados: repetir la compilación", was, o.toString())
    }
    @Test fun tonos() { for (h in listOf("#2f74a8", "#b5603a", "#77777a")) { val c = Tones.parse(h)!!; val (l, k, a) = Tones.of(c); assertEquals(h, Tones.hex(Tones.color(l, k, a))) }; assertNull(Tones.parse("system")); assertNull(Tones.parse("")) }
}
class LookShots : Shots() {
    private fun look(t: String, m: String, c: String, a: AppModel.() -> Unit): AppModel.() -> Unit = { store.update { it.copy(theme = t, mode = m, tint = c) }; a() }
    @Test fun oceano() = shot("60m-directo-oceano", demoModel(app), act = look("ocean", "dark", "") { watch() })
    @Test fun negro() = shot("61m-directo-negro", demoModel(app), act = look("black", "dark", "") { watch() })
    @Test fun atardecerClaro() = shot("62m-directo-atardecer-claro", demoModel(app), act = look("sunset", "light", "") { watch() })
    @Test fun directoClaro() = shot("70-directo-claro", demoModel(app), act = look("night", "light", "") { watch() })
    @Test fun directoCristalClaro() = shot("71-directo-cristal-claro", demoModel(app), act = look("glass", "light", "#2f74a8") { watch() })
    @Test fun directoCristalMar() = shot("72-directo-cristal-mar", demoModel(app), act = look("glass", "dark", "#2f74a8") { watch() })
    @Test fun pelisCristal() = shot("73-peliculas-cristal", demoModel(app), act = look("glass", "dark", "#b5603a") { halfway(); watch(); tab = Tab.MOVIES })
    @Test fun serieCristal() = shot("74-serie-cristal", demoModel(app), act = look("glass", "dark", "") { halfway(); pages += Page.Info(SERIES, kotlinx.coroutines.runBlocking { src.vodItems(SERIES, "50") }[0]) })
}
class LookShots2 : Shots() {
    private val tall = "w411dp-h2300dp-xhdpi"
    @Test fun ajustesClaro() = shot("75-ajustes-claro", demoModel(app), tall) { store.update { it.copy(mode = "light", tint = "#3f8a55") }; tab = Tab.SETTINGS; pages += Page.Set(Part.LOOK) }
    @Test fun ajustesCristalMedida() = shot("76-ajustes-cristal", demoModel(app), tall) { store.update { it.copy(theme = "glass", tint = hueSeed(200)) }; tab = Tab.SETTINGS; pages += Page.Set(Part.LOOK) }
    @Test fun sistema() = shot("77-sistema", demoModel(app)) { store.update { it.copy(theme = "night", tint = "system") }; watch() }
    @Test fun tabletCristal() = shot("78-tablet-cristal", demoModel(app), TABLET) { store.update { it.copy(theme = "glass") }; watch() }
    @Test fun hojaCristal() = shot("79-programa-cristal", demoModel(app)) { store.update { it.copy(theme = "glass") }; watch(0); val c = src.live!!.chans[0]; showProgramme(c, epg.at(c, System.currentTimeMillis())!!) }
}
