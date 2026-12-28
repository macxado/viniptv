package es.macxado.viniptv

import es.macxado.viniptv.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Guía de reserva de los canales de España. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class SpareTest {
    private val app get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<App>()

    @Test fun nombres() {
        fun same(vararg l: String) = assertEquals(l.toList().toString(), 1, l.map(Spare::key).toSet().size)
        same("M+ LaLiga HD", "M. La Liga TV HD 1080 (B)", "ES| M+ LALIGA FHD", "ES: M+LaLigaTV", "Movistar LaLiga", "M. La Liga TV HD 1080 (OR)", "M+ LaLiga 720")
        same("M+ LaLiga 2 HD", "M. La Liga TV 2 HD 1080", "Movistar Plus+ LaLiga 2"); same("DAZN LaLiga", "Dazn La Liga HD", "ES: DAZN LALIGA 4K"); same("DAZN 1 HD", "M. Dazn 1 SD", "DAZN 1.es")
        same("LaLiga TV Hypermotion 2", "La Liga HyperMotion 2 HD 1080", "LaLiga SmartbankTV 2"); same("M+ Liga de Campeones 3", "M. Liga De Campeones 3 HD 1080"); same("M+ Vamos HD", "M. #Vamos HD 1080 (C)", "#Vamos"); same("Eurosport 1", "Eurosport 4K UHD"); same("Movistar Plus HD", "M+ HD 1080", "Movistar Plus+")
        val l = listOf("M+ LaLiga", "M+ LaLiga 2", "DAZN LaLiga", "DAZN 1", "DAZN 2", "LaLiga TV Hypermotion", "M+ Liga de Campeones", "M+ Deportes", "M+", "Mega", "MTV", "La 1", "La 2", "LaLiga TV BAR", "DAZN 1 BAR"); assertEquals(l.size, l.map(Spare::key).toSet().size)
        assertEquals("", Spare.label("PT | DAZN 1")); assertEquals("", Spare.label("FR · Canal+ Sport"))
    }

    @Test fun union() { fun p(a: Long, b: Long, t: String) = Programme(a * 3_600_000, b * 3_600_000, t)
        val own = listOf(p(0, 2, "a"), p(2, 5, "b")); val r = Spare.join(own, listOf(p(0, 3, "x"), p(3, 4, "y"), p(4, 7, "z"), p(7, 9, "w")))
        assertEquals(listOf("a", "b", "z", "w"), r.map { it.title }); assertEquals(r[2].start, r[1].end); assertTrue(own === Spare.join(own, listOf(p(0, 4, "x")))) }

    private fun stamp(t: Long) = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t)) + " +0000"
    /** Solo los canales de España, solo si la lista es de España y sin tocar lo que ya trae la suya. */
    @Test fun soloEspana() = runBlocking { val now = System.currentTimeMillis(); var asked = 0
        fun prog(id: String, h: Int, t: String) = "<programme start=\"${stamp(now + h * 3_600_000L)}\" stop=\"${stamp(now + (h + 2) * 3_600_000L)}\" channel=\"$id\"><title>$t</title></programme>"
        val x = "<tv>" + listOf("La 1 HD" to "La 1", "Antena 3 HD" to "Antena 3", "M+ LaLiga HD" to "M+ LaLiga", "PT | DAZN 1" to "PT | DAZN 1", "DAZN 1 HD" to "DAZN 1").joinToString("") { (i, n) -> "<channel id=\"$i\"><display-name>$n</display-name></channel>" } + prog("PT | DAZN 1", 1, "Portugal") + prog("DAZN 1 HD", 1, "España") + prog("M+ LaLiga HD", 30, "Costa - Ribeira") + "</tv>"
        val net = object : Net { override suspend fun <R> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (java.io.InputStream) -> R): R { assertEquals(Spare.URL, url); asked++; return read(ByteArrayInputStream(x.toByteArray())) } }
        suspend fun run(dir: String, chans: List<Channel>, groups: List<Group>, off: Boolean = false): Pair<Spare, Boolean> { val st = Store(java.io.File(app.cacheDir, dir), kotlinx.coroutines.MainScope()); if (off) st.update { it.copy(epgFill = false) }
            val src = Source(st, net); src.use(Playlist("r", "xtream", "r"), LiveData(chans, groups)); val s = Spare(st, src, net); return s to s.load(Playlist("r", "m3u", "r")) }
        val es = listOf(Channel("a", "La 1 HD", g = "1"), Channel("b", "Antena 3", g = "1"), Channel("c", "M. La Liga TV HD 1080", g = "1"), Channel("d", "M. Dazn 1", g = "1"), Channel("e", "DAZN 1", g = "2"), Channel("f", "DE: DAZN 1", g = "3")); val gs = listOf(Group("1", "Deportes España"), Group("2", "Portugal"), Group("3", "Otros"))
        val (s, ok) = run("s1", es, gs); assertTrue("carga: $asked", ok); assertEquals("Costa - Ribeira", s.fill(es[2], emptyList()).single().title); assertEquals("España", s.fill(es[3], emptyList()).single().title); assertEquals("grupo de fuera", 0, s.fill(es[4], emptyList()).size); assertEquals("siglas de fuera", 0, s.fill(es[5], emptyList()).size)
        val own = listOf(Programme(now, now + 6 * 3_600_000L, "De la lista")); assertTrue(own === s.fill(es[3], own)); assertEquals(listOf("De la lista", "Costa - Ribeira"), s.fill(es[2], own).map { it.title }); assertTrue(s.fill(es[2], own) === s.fill(es[2], own))
        assertFalse("nada nuevo", s.load(Playlist("r", "m3u", "r"))); assertEquals(1, asked)
        // Al abrir la app sale lo guardado; si no hay nada, la descarga espera.
        s.clear(); assertEquals(0, s.fill(es[2], emptyList()).size); assertTrue("de lo guardado", s.load(Playlist("r", "m3u", "r"))); assertEquals("Costa - Ribeira", s.fill(es[2], emptyList()).single().title); assertEquals(0, s.fill(es[4], emptyList()).size)
        s.clear(); assertFalse("espera", s.load(Playlist("otra", "m3u", "otra"))); assertEquals("sin descargar al abrir", 1, asked)
        assertFalse(run("s2", listOf(Channel("a", "Das Erste"), Channel("b", "DAZN 1")), emptyList()).second); assertFalse(run("s3", es, gs, true).second); assertEquals("ni una descarga de más", 1, asked)
    }
}
