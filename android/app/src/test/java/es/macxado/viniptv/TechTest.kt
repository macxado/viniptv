package es.macxado.viniptv

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class)
class TechTest {
    private fun read(b: ByteArray, asked: ArrayList<Long> = ArrayList()) = runBlocking { readHeader { from, max -> asked += from; if (from >= b.size) ByteArray(0) else b.copyOfRange(from.toInt(), minOf(b.size, from.toInt() + max)) } }
    private fun check(t: Tech?) { assertEquals(listOf("4K", "HDR", "HEVC", "5.1"), t!!.badges()); assertEquals(23.976f, t.fps); assertEquals(listOf("Español", "Español latino"), t.a.map { it.l }); assertEquals(listOf("Español", "Inglés"), t.s) }

    @Test fun matroska() = check(read(Mkv.film()))
    @Test fun matroskaConPistasLejos() { val l = ArrayList<Long>(); check(read(Mkv.film(1), l)); assertEquals(2, l.size) }

    private fun u(v: Long, n: Int) = ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() }
    private fun box(t: String, vararg b: ByteArray): ByteArray { val c = b.fold(ByteArray(0)) { a, x -> a + x }; return u(c.size + 8L, 4) + t.toByteArray() + c }
    private fun trak(kind: String, lang: String, entry: ByteArray, table: Int) = box("trak", box("tkhd", ByteArray(84)), box("mdia", box("mdhd", ByteArray(12), u(24000, 4), u(0, 4), u(lang.fold(0L) { a, c -> a * 32 + (c.code - 96) }, 2), ByteArray(2)),
        box("hdlr", ByteArray(8), kind.toByteArray(), ByteArray(12)), box("minf", box("stbl", box("stsd", ByteArray(4), u(1, 4), entry), box("stts", ByteArray(4), u(1, 4), u(1000, 4), u(1001, 4)), box("stsz", ByteArray(table))))))
    private fun mp4(end: Boolean): ByteArray {
        val v = box("avc1", ByteArray(24), u(1920, 2), u(800, 2), ByteArray(50)); val a = box("ac-3", ByteArray(16), u(2, 2), ByteArray(10), box("dac3", byteArrayOf(0x10, 0x3D, 0)))
        val moov = box("moov", box("mvhd", ByteArray(100)), trak("vide", "und", v, 300_000), trak("soun", "spa", a, 200_000)); val ftyp = box("ftyp", "isom".toByteArray(), ByteArray(4)); val mdat = box("mdat", ByteArray(900_000))
        return if (end) ftyp + mdat + moov else ftyp + moov + mdat
    }
    @Test fun mp4() { for (end in listOf(false, true)) { val t = read(mp4(end))!!; assertEquals(listOf("1080p", "H.264", "5.1"), t.badges()); assertEquals(23.976f, t.fps); assertEquals("Español", t.a[0].l) } }
    @Test fun basura() { assertNull(read(ByteArray(0))); assertNull(read(ByteArray(5000) { (it * 7).toByte() })); assertNull(read(Mkv.film().copyOf(60))) }

    @Test fun titulos() {
        assertEquals("Genio (2023)", titleOf("[4K] Genio (2023)")); assertEquals("Spider-Man: Brand New Day", titleOf("4K-TOP - Spider-Man: Brand New Day")); assertEquals("EN - Alien", titleOf("EN - Alien")); assertEquals("4K", titleOf("4K")); assertEquals("Blade Runner 2049", titleOf("Blade Runner 2049"))
        assertEquals("4K", titleRes("4K-TOP - Dune")); assertEquals("1080p", titleRes("Dune FHD")); assertEquals("", titleRes("Dune HD (2021)"))
        assertEquals("abcdefghijk", ytId("https://youtu.be/abcdefghijk?t=1")); assertEquals("abcdefghijk", ytId("abcdefghijk")); assertEquals("", ytId("no hay"))
    }

    @Test fun logos() {
        val w = 40; fun paint(f: (Int, Int) -> Int) = IntArray(w * w) { f(it % w, it / w) }
        val black = 0xFF000000.toInt(); val green = 0xFF20C040.toInt(); val white = -1
        val mix = paint { x, y -> if (y in 5..15 && x in 5..30) green else if (y in 20..30 && x in 5..30) black else 0 }; assertTrue(ink(mix, w, w)); assertEquals(green, mix[10 * w + 10]); assertEquals(0xFFF0F0F0.toInt(), mix[25 * w + 10]); assertEquals(0, mix[0])
        assertFalse("recuadro negro con letras blancas", ink(paint { x, y -> if (x in 12..28 && y in 12..28) white else if (x in 10..30 && y in 10..30) black else 0 }, w, w))
        assertFalse("sin transparencia", ink(paint { x, _ -> if (x < 20) black else white }, w, w)); assertFalse("ya es claro", ink(paint { x, _ -> if (x < 20) white else 0 }, w, w))
        // Azul marino con el borde algo más vivo: es el logo entero, no un recuadro.
        val navy = 0xFF0000A0.toInt(); val vivid = 0xFF2A50FF.toInt(); val blue = paint { x, y -> if (x == 4 && y in 5..14) vivid else if (y in 5..30 && x in 5..30) navy else 0 }
        assertTrue(ink(blue, w, w)); assertEquals(0xFF5959FF.toInt(), blue[15 * w + 15]); assertEquals(vivid, blue[8 * w + 4])
        // Sobre claro, al revés: se oscurecen las letras blancas sueltas y se respeta lo demás.
        val day = paint { x, y -> if (y in 5..15 && x in 5..30) green else if (y in 20..30 && x in 5..30) white else 0 }; assertTrue(ink(day, w, w, true)); assertEquals(green, day[10 * w + 10]); assertEquals(0xFF141414.toInt(), day[25 * w + 10]); assertEquals(0, day[0])
        assertFalse("letras blancas en un recuadro", ink(paint { x, y -> if (x in 12..28 && y in 12..28) white else if (x in 10..30 && y in 10..30) green else 0 }, w, w, true)); assertFalse("ya es oscuro", ink(paint { x, _ -> if (x < 20) black else 0 }, w, w, true))
    }

    /** Cada perfil con sus vistas y su tema; las listas y lo técnico, comunes. Las vistas no salen del aparato. */
    @Test fun ajustesPorPerfil() { val m = demoModel(ApplicationProvider.getApplicationContext()); val st = m.store
        st.update { it.copy(profs = it.profs + Profile("p2", "Uxía"), theme = "glass", vch = "grid", vca = "list", vvod = "list", aspect = "fill", pip = false, noBar = true, buffer = 10) }; val a = st.settings
        st.useProfile("p2"); st.update { it.copy(theme = "night", vch = "list", vca = "grid", vvod = "small", aspect = "fit", pip = true, noBar = false, buffer = 20) }; assertEquals(a.playlists, st.settings.playlists)
        st.useProfile("p1"); val b = st.settings; assertEquals(listOf("glass", "grid", "list", "list", "fill", false, true, 20), listOf(b.theme, b.vch, b.vca, b.vvod, b.aspect, b.pip, b.noBar, b.buffer))
        st.useProfile("p2"); val c = st.settings; assertEquals(listOf("night", "list", "grid", "small", "fit", true, false), listOf(c.theme, c.vch, c.vca, c.vvod, c.aspect, c.pip, c.noBar)); assertTrue(Sync.OWN.none { it in Sync.PERF || it in Sync.HOUSE }) }
    @Test fun ordenDeGrupos() { val m = demoModel(ApplicationProvider.getApplicationContext()); val s = m.src
        val raw = s.rawGroups; val ids = raw.map { it.id }; fun put(id: String, to: Int) { val l = s.groups.filter { it.id != id }.toMutableList(); l.add(to, raw.first { it.id == id }); assertTrue(s.sort(LIVE, l)); assertEquals(l.map { it.id }, s.groups.map { it.id }) }
        m.store.updateUser { it.copy(pins = listOf("movie/31")) }
        put(ids[3], 0); assertEquals("solo se anota lo que cambia", listOf("movie/31", ids[3]), m.store.user.pins); put(ids[0], ids.size - 1); assertEquals(ids.size, m.store.user.pins.size)
        put(ids[0], 0); put(ids[3], 3); assertEquals("en su sitio no queda nada anotado", listOf("movie/31"), m.store.user.pins); assertEquals(ids, s.groups.map { it.id })
        val g = Group("7", "Cine"); m.nameGroup("movie/7", "Mío"); assertEquals("movie/7", s.gkey(MOVIE, s.dress(MOVIE, listOf(g))[0])) }
    /** «Todos los canales» va grupo a grupo, en el orden elegido, y cada grupo con el suyo. */
    @Test fun ordenDeCanales() { val m = demoModel(ApplicationProvider.getApplicationContext()); val s = m.src; val raw = s.rawGroups
        fun all() = s.channels(Source.ALL)
        fun ks(g: String) = s.channels(g).map { it.k }
        assertEquals("grupo a grupo", raw.map { it.id }, all().map { it.g }.distinct()); assertEquals(s.live!!.chans.size, all().size); assertEquals("cada grupo, seguido", raw.size, all().zipWithNext().count { (a, b) -> a.g != b.g } + 1)
        assertTrue(s.sort(LIVE, listOf(raw[2], raw[0]) + raw.filterIndexed { i, _ -> i != 0 && i != 2 })); assertEquals(listOf(raw[2].id, raw[0].id, raw[1].id), all().map { it.g }.distinct().take(3))
        val g = raw[2].id; val was = ks(g); assertTrue(was.size > 3); assertTrue(s.sortIn(g, listOf(was[2]) + (was - was[2]))); assertEquals("solo se anota el principio", listOf(was[2]), m.store.user.order[g]); assertEquals(was[2], all()[0].k); assertEquals(listOf(was[2], was[0], was[1]), ks(g).take(3))
        assertTrue(s.sortIn(g, was)); assertTrue("en su sitio no queda nada", m.store.user.order.isEmpty()); assertEquals(was, ks(g)); m.hide(listOf(g), true); assertEquals(raw[0].id, all()[0].g) }
    @Test fun variosALaVez() { val l = "abcdef".map { Group("$it", "$it") }
        fun go(ids: String, to: Int) = es.macxado.viniptv.ui.gather(l, ids.map { "$it" }, to).joinToString("") { it.id }
        assertEquals("ecabdf", go("ec", 0)); assertEquals("abdfec", go("ec", Int.MAX_VALUE)); assertEquals("abecdf".length, go("ec", 2).length); assertEquals("abecdf", go("ec", 2)); assertEquals("abcdef", go("", 3)) }
    @Test fun gruposYRecuento() { val m = demoModel(ApplicationProvider.getApplicationContext()); val s = m.src
        runBlocking {
            val raw = s.vodCats(MOVIE); val k = s.gkey(MOVIE, raw[1]); assertEquals("movie/" + raw[1].id, k)
            m.nameGroup(k, "Mías"); m.store.updateUser { it.copy(pins = listOf(k)) }; assertEquals("Mías", s.dress(MOVIE, raw)[0].n); assertEquals(raw.size, s.dress(MOVIE, raw).size)
            m.hide(raw.map { s.gkey(MOVIE, it) }, true); assertTrue(s.shown(MOVIE, raw).isEmpty()); m.hide(listOf(k), false); assertEquals(listOf(raw[1].id), s.shown(MOVIE, raw).map { it.id })
            val g = s.groups[0]; m.hide(listOf(g.id), true); assertTrue(s.channels(Source.ALL).none { it.g == g.id }); m.nameGroup(g.id, "Otra"); assertEquals("Otra", s.groups[0].n); m.nameGroup(g.id, ""); assertEquals(g.n, s.groups[0].n)
            val job = kotlinx.coroutines.GlobalScope.launch { s.tally(s.playlist!!) }; until { job.isCompleted }; val p = m.store.active!!; assertEquals(s.vodItems(MOVIE, null).size, p.movies); assertEquals(s.vodItems(SERIES, null).size, p.shows)
        }
    }
}
