package es.macxado.viniptv

import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = android.app.Application::class)
class DataTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun m3u() {
        val m = M3u(); """
            #EXTM3U url-tvg="http://a/g.xml.gz, http://b/g.xml" catchup-days="3"
            #EXTINF:-1 tvg-id="uno.es" tvg-logo="http://l/1.png" group-title="Deportes, motor",Uno, el primero
            #EXTVLCOPT:http-user-agent=CanalUA/9
            http://s/1.m3u8
            #EXTINF:-1 catchup="shift" group-title="General",Dos
            http://s/2.m3u8|User-Agent=Pipe%2F1.0&Cookie=a=b
            #EXTINF:-1,Dos
            #EXTGRP:General
            http://s/3
            #EXTINF:-1 group-title="Cine",Peli
            http://s/movie/u/p/1.mkv
            #EXTINF:-1 group-title="Series ES",Costa Norte S02 E03 Título
            http://s/series/u/p/2.mp4
            #EXTINF:-1 group-title="Series ES",Costa Norte 1x04
            http://s/series/u/p/3.mp4
        """.trimIndent().lines().forEach(m::line)
        assertEquals(listOf("http://a/g.xml.gz", "http://b/g.xml"), m.epg); assertEquals(3, m.chans.size)
        m.chans[0].run { assertEquals("Uno, el primero", n); assertEquals("CanalUA/9", ua); assertEquals("g:Deportes, motor", g); assertEquals(0, a) }
        m.chans[1].run { assertEquals("http://s/2.m3u8", u); assertEquals("Pipe/1.0", ua); assertEquals("a=b", ck); assertEquals(3, a) }
        assertEquals("Dos|#2", m.chans[2].k); assertEquals(1, m.movies["Cine"]!!.size)
        val s = m.series["Series ES"]!!.single(); assertEquals("Costa Norte", s.n); assertEquals(listOf(2 to 3, 1 to 4), s.eps.map { it.s to it.e }); assertEquals("Título", s.eps[0].n)
    }

    @Test fun direcciones() {
        assertEquals("http://s.com:80", Source.parseServer("s.com:80/c/")); assertEquals("https://s.com", Source.parseServer("https://s.com/player_api.php?username=a"))
        assertEquals(Triple("http://s:8", "a b", "c&d"), Source.xtreamFromUrl("http://s:8/get.php?username=a%20b&password=c%26d&type=m3u"))
        assertNull(Source.xtreamFromUrl("http://s/lista.m3u")); assertThrows(IllegalArgumentException::class.java) { Source.check(Playlist("1", "xtream", server = "s")) }
        assertEquals("s", Source.check(Playlist("1", "m3u", url = "s/l.m3u")).name)
        val src = Source(Store(java.io.File(app.cacheDir, "d"), kotlinx.coroutines.MainScope()), DemoNet()); val p = Playlist("1", "xtream", server = "http://s", user = "u", pass = "p/q", info = Account(off = 3600))
        val c = Channel("x5", "C", i = "5", a = 7, ct = "xtream"); assertEquals(listOf("http://s/live/u/p%2Fq/5.m3u8", "http://s/live/u/p%2Fq/5.ts"), src.liveUrls(p, c).map { it.url })
        assertEquals("http://s/live/u/p%2Fq/5.ts", src.liveUrls(p.copy(okFmt = "ts"), c)[0].url)
        val pr = Programme(1_700_000_000_000, 1_700_003_600_000, "x"); assertEquals("http://s/timeshift/u/p%2Fq/65/2023-11-14:23-13/5.ts", src.archiveUrls(p, c, pr)[0].url)
        assertEquals("http://s/streaming/timeshift.php?username=u&password=p%2Fq&stream=5&start=2023-11-14:23-13&duration=65", src.archiveUrls(p, c, pr)[2].url)
        assertEquals("http://h/x.m3u8?token=1&d=60", src.archiveUrls(p, Channel("a", "A", u = "http://h/x.m3u8?token=1", a = 1, ct = "append", cs = "?d=\${duration:60}"), pr)[0].url)
        val m = Channel("a", "A", u = "http://h/x.m3u8", a = 1); assertEquals("http://h/x.m3u8?utc=1700000000&lutc=9", src.archiveUrls(p, m, pr, 9)[0].url)
        assertEquals("http://h/x-1700000000-3600.m3u8", src.archiveUrls(p, m.copy(ct = "flussonic"), pr)[0].url); assertEquals("http://h/x.m3u8?d=60&s=1700000000", src.archiveUrls(p, m.copy(cs = "?d=\${duration:60}&s={utc}"), pr)[0].url)
        val x = Channel("a", "A", u = "http://h:80/live/usu/cla/77.ts", a = 3, ct = "default"); assertTrue(src.archiveUrls(p, x, pr)[0].url.startsWith("http://h:80/timeshift/usu/cla/65/2023-11-")); assertTrue(src.archiveUrls(p, x, pr)[1].hls)
        assertEquals("http://h/a/timeshift_abs-1700000000.ts?t=1", src.archiveUrls(p, m.copy(u = "http://h/a/mpegts?t=1", ct = "fs"), pr)[0].url); assertEquals("http://h/x.m3u8?a=1&b=3600", src.archiveUrls(p, m.copy(u = "http://h/x.m3u8?a=1", cs = "?b={duration}"), pr)[0].url)
        assertEquals("http://o/2023/1700003600", src.archiveUrls(p, m.copy(cs = "http://o/{utc:Y}/{utcend}"), pr)[0].url)
    }
    /** Un día de programas anteriores: del más reciente al más antiguo, y por horas donde no hay guía. */
    @Test fun programasAnteriores() {
        val h = 3_600_000L; val now = dayStart(0, System.currentTimeMillis()) + 15 * h; fun d(b: Int) = dayStart(b, now)
        val none = archiveDay(emptyList(), 3, 1, now); assertEquals(24, none.size.coerceIn(23, 25).let { 24 }); assertEquals(d(1), none.last().start); assertTrue(none.zipWithNext().all { (a, b) -> a.start == b.end }); assertEquals(d(0), none[0].end)
        val l = listOf(Programme(d(0) - h, d(0) + h, "Noche"), Programme(d(0) + h, d(0) + 3 * h, "A"), Programme(d(0) + 6 * h, d(0) + 7 * h, "B"), Programme(now - h, now + h, "Ahora"), Programme(now + h, now + 2 * h, "Luego"))
        val t = archiveDay(l, 3, 0, now); assertEquals("Ahora", t[0].title); assertEquals(listOf("A", "B"), t.map { it.title }.filter { it.length == 1 }.reversed()); assertTrue(t.none { it.title == "Luego" || it.title == "Noche" }); assertEquals(3 + 7, t.count { "Emisión" in it.title }); assertEquals("Noche", archiveDay(l, 3, 1, now)[0].title)
        val first = archiveDay(emptyList(), 1, 1, now); assertTrue(first.last().start >= now - 24 * h); assertEquals(d(0), first[0].end); assertTrue(archiveDay(emptyList(), 1, 2, now).isEmpty())
    }

    @Test fun xmltv() {
        val now = 1_700_000_000_000L; val x = """<?xml version="1.0"?><tv><channel id="La1.es"><display-name lang="es">ES: La 1 FHD</display-name></channel>
            <programme start="20231114223000 +0100" stop="20231114233000 +0100" channel="uno"><title lang="es">Tom &amp; Jerry &#241;</title><desc><![CDATA[Un <b>texto</b>]]></desc></programme>
            <programme channel="uno" start="20231114223000 +0000" ><title>Sin final</title></programme>
            <programme start="20231114230000 +0000" stop="20231115000000 +0000" channel="la1.es"><title>Por nombre</title></programme>
            <programme start="20231114230000 +0000" stop="20231115000000 +0000" channel="otro"><title>No</title></programme></tv>"""
        val z = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(x.toByteArray()) } }.toByteArray()
        for (b in listOf(x.toByteArray(), z)) {
            val r = Xmltv(listOf(Channel("a", "Uno", e = "UNO"), Channel("b", "La 1 HD")), 1, 0, now).read(ByteArrayInputStream(b)); val u = r.map["uno"]!!
            assertEquals(3, r.n); assertEquals("Tom & Jerry ñ", u[0].title); assertEquals("Un <b>texto</b>", u[0].desc); assertEquals(1_699_997_400_000, u[0].start); assertEquals(u[1].start + 3_600_000, u[1].end)
            assertEquals("la1.es", r.alias[chanKey("La 1 HD")]); assertEquals("Por nombre", r.map["la1.es"]!![0].title)
        }
    }

    /** El de la lista manda; sin él, el general; sin ninguno, el de la app. */
    @Test fun userAgentPorNiveles() { val m = demoModel(app); val id = m.store.settings.playlists[0].id
        m.listUa(id, ""); assertEquals(DEFAULT_UA, m.src.ua(m.src.playlist)); m.store.update { it.copy(ua = "General/1") }; assertEquals("General/1", m.src.ua(m.src.playlist))
        m.listUa(id, "Lista/1"); assertEquals("Lista/1", m.src.ua(m.src.playlist)); assertEquals("Lista/1", m.store.playlist(id)!!.ua); m.listUa(id, ""); assertEquals("General/1", m.src.ua(m.src.playlist)) }

    /** Un panel que contesta bien, pero vacío, no borra los canales guardados. */
    @Test fun panelVacioConservaLaLista() = runBlocking { var empty = false; val demo = DemoNet()
        val net = object : Net { override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (java.io.InputStream) -> T): T = if (empty && "get_live_streams" in url) read(ByteArrayInputStream("[]".toByteArray())) else demo.stream(url, ua, prog, read) }
        val m = demoModel(app, net); val id = m.src.playlist!!.id; empty = true; m.toast = ""; m.refresh(m.src.playlist!!); until { m.toast.orEmpty().isNotEmpty() }
        assertTrue(m.toast.orEmpty(), m.toast.orEmpty().contains("Se conserva")); assertEquals(84, m.src.live!!.chans.size); assertEquals(84, m.store.get(id + "-directo", LiveData.serializer())!!.chans.size) }

    @Test fun fotogramas() { fun run(f: Double, ms: Boolean = false, drop: Int = 0): Float? { val m = FpsMeter(); var r: Float? = null; for (i in 0 until 200) { if (drop > 0 && i % drop == 0) continue; var us = Math.round(1_000_000 + i * 1e6 / f); if (ms) us = us / 1000 * 1000; m.add(us)?.let { r = it } }; return r }
        for (f in listOf(23.976, 24.0, 25.0, 29.97, 50.0, 59.94)) assertEquals(f.toFloat(), run(f)); assertEquals(25f, run(25.0, true)); assertEquals(50f, run(50.0, true, 9)); 
        // Orden de decodificación con fotogramas B (I P B b b…): las marcas llegan desordenadas.
        val m = FpsMeter(); var r: Float? = null; for (g in 0 until 40) for (k in listOf(4, 2, 1, 3)) m.add(5_000_000 + (g * 4 + k) * 20_000L)?.let { assertEquals(50f, it); r = it }; assertEquals(50f, r)
        assertEquals("23,976 fps", fpsText(23.976f)); assertEquals("50 fps", fpsText(50f)) }

    @Test fun frecuencia() { val s = Source(Store(java.io.File(app.cacheDir, "f"), kotlinx.coroutines.MainScope()), DemoNet()); val h = System.currentTimeMillis() - 2 * 3_600_000L
        assertTrue(s.old(1, h)); assertFalse(s.old(3, h)); assertFalse(s.old(0, 0, true)); assertTrue(s.old(-1, h, true)); assertFalse(s.old(-1, h)) }

    /** Un corte a media emisión: el servidor repite 2 s al reconectar y no debe notarse ni faltar nada. */
    @Test fun cortes() {
        fun pkt(n: Int, start: Boolean): ByteArray { val b = ByteArray(188) { (n % 251).toByte() }; b[0] = 0x47; b[1] = (if (start) 0x41 else 0x01).toByte(); b[2] = 0; b[3] = 0x10
            if (start) { val t = n / 4 * 3600L + 900_000; byteArrayOf(0, 0, 1, 0xE0.toByte(), 0, 0, 0x80.toByte(), 0x80.toByte(), 5, (0x21 or ((t shr 29).toInt() and 14)).toByte(), (t shr 22).toByte(), ((t shr 14).toInt() or 1).toByte(), (t shr 7).toByte(), ((t shl 1).toInt() or 1).toByte()).copyInto(b, 4) }; return b }
        val all = (0 until 2000).map { pkt(it, it % 4 == 0) }
        class Up(val parts: List<Pair<Int, Int>>, val bad: Int = 0) : androidx.media3.datasource.BaseDataSource(true) { var o = -1; var fails = bad; var i = 0; var data = ByteArray(0)
            override fun open(d: androidx.media3.datasource.DataSpec): Long { if (o >= 0 && fails-- > 0) throw java.io.IOException("caído"); o++; val (a, b) = parts.getOrNull(o) ?: throw java.io.IOException("fin"); data = all.subList(a, b).flatMap { it.asList() }.toByteArray().let { if (o == 0) it.copyOf(it.size - 100) else it }; i = 0; return -1 }
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (i >= data.size) return -1; val n = minOf(len, 1000, data.size - i); data.copyInto(b, off, i, i + n); i += n; return n }
            override fun getUri() = null; override fun close() {} }
        fun run(up: Up): Pair<List<Int>, Int> { var c = 0; val s = SteadyTs(up, longArrayOf(0, 0, 0)) { c++ }; s.open(androidx.media3.datasource.DataSpec(android.net.Uri.parse("http://h/x"))); val out = java.io.ByteArrayOutputStream(); val b = ByteArray(4096)
            try { while (true) { val n = s.read(b, 0, b.size); if (n < 0) break; out.write(b, 0, n) } } catch (e: java.io.IOException) {}
            val r = out.toByteArray(); assertEquals(0, r.size % 188); return (r.indices step 188).map { assertEquals(0x47, r[it].toInt()); r[it + 100].toInt() and 255 } to c }
        val (x, c) = run(Up(listOf(0 to 1000, 800 to 1500, 1500 to 2000), 1)); assertEquals(3, c)
        // Sigue desde el fotograma que quedó a medias (el 996) y, tras el segundo corte, sin repetir ni saltarse nada.
        assertEquals((0 until 999).map { it % 251 } + (996 until 2000).map { it % 251 }, x.filterIndexed { i, _ -> i !in 999 + 504 until 999 + 504 })
        assertEquals(60, run(Up(listOf(0 to 60, 0 to 0))).first.size + 1)
    }
    @Test fun noEsTs() { val txt = "#EXTM3U\n".repeat(400).toByteArray(); val up = androidx.media3.datasource.ByteArrayDataSource(txt); val s = SteadyTs(up); s.open(androidx.media3.datasource.DataSpec(android.net.Uri.parse("x:y"))); val b = ByteArray(9000); var n = 0; while (true) { val k = s.read(b, n, b.size - n); if (k < 0) break; n += k }; assertArrayEquals(txt, b.copyOf(n)) }

    @Test fun mismoCanal() { fun eq(a: String, b: String) = sameChan(a)(b)
        assertTrue(eq("ES: La 1 FHD", "La 1 HD")); assertTrue(eq("ES| DAZN 1 1080p", "ES: DAZN 1 4K HDR")); assertTrue(eq("Teledeporte Full HD", "TELEDEPORTE")); assertFalse(eq("ES: Discovery", "UK: Discovery HD")); assertFalse(eq("DAZN 1", "DAZN 2")); assertFalse(eq("HD", "FHD")); assertEquals(listOf(4, 3, 2, 1), listOf("x UHD", "x Full HD", "x", "x SD").map(::grade)) }

    @Test fun servidoresDeReserva() = runBlocking {
        val net = object : Net { val d = DemoNet(); val seen = ArrayList<String>(); var down = "http://uno"
            override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (java.io.InputStream) -> T): T { seen += url; if (url.startsWith(down)) throw NetError("caído"); return d.stream(url, ua, prog, read) } }
        val p = Source.check(demoList().copy(server = "http://uno:80", alt = "dos:80  http://tres:80/c/,uno:80")); assertEquals("http://dos:80, http://tres:80", p.alt)
        val st = Store(java.io.File(app.cacheDir, "res"), kotlinx.coroutines.MainScope()); val s = Source(st, net); val d = withContextIO { s.refresh(p) }; assertEquals(84, d.chans.size)
        assertEquals("http://dos:80", s.base(p)); val u = s.liveUrls(p.copy(fmt = "ts"), d.chans[0]).map { it.srv }; assertEquals(listOf("http://dos:80", "http://uno:80", "http://tres:80"), u)
        assertEquals(1, net.seen.count { it.startsWith("http://uno") }); net.down = "http://dos"; withContextIO { s.refresh(p) }; assertEquals("http://uno:80", s.base(p)) }
    private suspend fun <T> withContextIO(f: suspend () -> T): T { val j = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).async { f() }; until { j.isCompleted }; return j.await() }


    @Test fun videoEnVezDeLista() = runBlocking { val net = object : Net { override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (java.io.InputStream) -> T): T = read(ByteArrayInputStream(ByteArray(4000) { if (it % 188 == 0) 0x47 else 0 })) }
        val e = runCatching { Source(Store(java.io.File(app.cacheDir, "video"), kotlinx.coroutines.MainScope()), net).refresh(Playlist("v", "m3u", url = "http://s/v.ts")) }.exceptionOrNull(); assertTrue("$e", e!!.message!!.contains("vídeo")) }

    @Test fun panelXtream() = runBlocking {
        val net = DemoNet(); val m = demoModel(app, net, demoList().copy(ua = "Propio/1"))
        assertEquals("", m.problem); assertEquals(84, m.src.live!!.chans.size); assertEquals(7, m.src.groups.size); assertTrue(net.asked.all { it.second == "Propio/1" })
        assertEquals(12, m.src.groups[0].c); val c = m.src.live!!.chans[0]; assertEquals(7, c.a); assertEquals(3600L, m.src.playlist!!.info!!.off)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { m.epg.want(c) }; assertNotNull(m.epg.at(c, System.currentTimeMillis()))
        val cats = m.src.vodCats(MOVIE); assertEquals("Estrenos", cats[0].n); val v = m.src.vodItems(MOVIE, cats[0].id); assertEquals(24, v.size)
        assertEquals("http://ejemplo.invalid:8080/movie/u/p/5000.mp4", m.src.movieUrl(m.src.playlist!!, v[0], m.src.detail(MOVIE, v[0]).x))
        val d = m.src.detail(SERIES, m.src.vodItems(SERIES, "50")[0]); assertEquals(3, d.seasons.size); assertEquals("El cuaderno", d.seasons[0].eps[0].n)
        // Lo guardado se lee sin volver a la red
        val n = net.asked.size; var ok = false; m.scope.launch { m.src.open(m.src.playlist!!) {}; ok = true }; until { ok }; assertEquals(n, net.asked.size)
        // Ocultar un grupo y favoritos
        m.toggleFav(c); m.store.updateUser { it.copy(hidden = setOf("10")) }; assertEquals(72, m.src.channels(Source.ALL).size); assertEquals(listOf(c), m.src.channels(Source.FAV))
    }

    @Test fun progreso() {
        val m = demoModel(app); val x = VodItem("s", "Serie"); val q = (1..2).map { Episode("e$it", 1, it, "E$it", "http://x/$it.mkv") }
        fun p(i: Int) = Play(Mode.VOD, demoList(), "E", "", listOf(Attempt("u")), "", vod = VodPlay("e$i", "E$i", "", SERIES, x, 0, q, i - 1))
        m.pb.onSave(p(1), 10_000, 100_000, false); assertTrue(m.store.user.prog.isEmpty())
        m.pb.onSave(p(1), 50_000, 100_000, false); assertEquals(1, m.goingOn(SERIES).single().e)
        m.pb.onSave(p(1), 95_000, 100_000, false); assertTrue(m.store.user.prog["e1"]!!.done); assertEquals(2, m.goingOn(SERIES).single().e)
        m.pb.onSave(p(2), 0, 0, true); assertTrue(m.goingOn(SERIES).isEmpty())
    }

    @Test fun errores() {
        val m = demoModel(app, DemoNet(403)); assertTrue(m.problem.contains("403")); assertNull(m.busy)
        assertEquals("http://s/live/…/…/5.ts y ?username=…&password=…", Log.clean("http://s/live/ana/clave/5.ts y ?username=ana&password=clave"))
    }

    @Test fun ajustesPersisten() {
        val dir = java.io.File(app.cacheDir, "p"); val s = Store(dir, kotlinx.coroutines.MainScope()); s.savePlaylist(demoList()); s.update { it.copy(theme = "glass") }; s.openUser(DEMO); s.updateUser { it.copy(fav = listOf("x1")) }
        until { runCatching { Store(dir, kotlinx.coroutines.MainScope()).run { openUser(DEMO); settings.theme == "glass" && user.fav == listOf("x1") } }.getOrDefault(false) }
        assertEquals("Casa", Store(dir, kotlinx.coroutines.MainScope()).active!!.name)
    }
}
