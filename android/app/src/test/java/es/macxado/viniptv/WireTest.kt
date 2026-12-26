package es.macxado.viniptv

import androidx.compose.ui.test.*
import com.github.takahirom.roborazzi.captureScreenRoboImage
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

private const val KEY = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
private fun conf(more: String = "", end: String = "vpn.ejemplo.es:51820") = "\uFEFF[Interface]\r\n# casa\r\nPrivateKey = $KEY\r\nAddress = 10.0.0.2/32\r\nDNS = 10.0.0.1, red.local\r\n\r\n[Peer]\r\nPublicKey = $KEY\r\nAllowedIPs = 0.0.0.0/0\r\nAllowedIPs = ::/0\r\nEndpoint = $end\r\n$more"
private const val OUT = "http://tv.wg.test/playlist.m3u"

/** El archivo, el túnel de verdad y la pantalla. Lo del túnel necesita `tunel/construir.sh prueba`; sin él se salta. */
class WireTest : Shots() {
    private val built = File("../tunel/build")
    private fun wait(n: Int = 12) = repeat(n) { rule.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(6) }
    private fun snap(n: String) { wait(); captureScreenRoboImage("build/capturas/$n.png") }
    private fun has(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun engine() { app.applicationInfo.nativeLibraryDir = built.absolutePath; assertNotNull(Host(app).tunnel) }

    @Test fun archivo() {
        val w = Wire.of("casa.conf", conf("PersistentKeepalive = 25\r\n")); assertEquals("casa", w.name); assertEquals("es145-vpn", Wire.of("es145-vpn.conf.txt", w.text).name); assertEquals("a.b", Wire.of("a.b", w.text).name); assertEquals("vpn.ejemplo.es", w.server); assertFalse("la clave no sale al escribirlo en un registro", KEY in "$w" || KEY in "${WgFile.read(w.text)}")
        val j = WgFile.read(w.text).json { "1.2.3.4" }; assertTrue(j, "\"endpoint\":\"1.2.3.4:51820\"" in j && "[\"0.0.0.0/0\",\"::/0\"]" in j && "\"dns\":[\"10.0.0.1\"]" in j && "red.local" !in j); assertTrue("[::9]:51820" in WgFile.read(w.text).json { "::9" })
        assertEquals("2001:db8::1", Wire.of("", conf(end = "[2001:db8::1]:51820")).server); assertEquals("WireGuard", Wire.of("", conf()).name)
        for ((t, why) in listOf("hola" to "no es de WireGuard", conf(end = "vpn.ejemplo.es") to "Endpoint", conf(end = "") to "Endpoint", conf().replace("Address", "Otra") to "Address", conf().replace("AllowedIPs", "Otra") to "AllowedIPs", conf().replaceFirst(KEY, "corta") to "clave", conf("PresharedKey = nada\r\n") to "clave"))
            try { Wire.of("x", t); fail(why) } catch (e: IllegalArgumentException) { assertTrue("${e.message}", why in e.message!!) }
        assertEquals("tv.wg.test", Tunnel.host(Tunnel.TAG.lookup("tv.wg.test")[0])); assertEquals("10.0.0.1", Tunnel.host(java.net.InetAddress.getByName("10.0.0.1")))
    }

    /** Un servidor WireGuard en este equipo. Lo que sirve solo existe dentro: si llega, ha ido por el túnel. */
    private fun peer(port: Int, use: (String, Process) -> Unit) { assumeTrue("falta tunel/build", File(built, "servidor").canExecute()); engine(); val d = File(app.cacheDir, "wg" + System.nanoTime()).apply { mkdirs() }; File(d, "test.ts").writeBytes(ByteArray(188 * 7000) { if (it % 188 == 0) 0x47 else (it * 7).toByte() })
        val p = ProcessBuilder(File(built, "servidor").path, "-dir", d.path, "-listen", "$port", "-seconds", "4").redirectErrorStream(true).redirectOutput(File(d, "log")).start()
        try { until { File(d, "client.conf").let { it.exists() && "Endpoint" in it.readText() } }; use(File(d, "client.conf").readText(), p) } finally { p.destroy(); p.waitFor(3, TimeUnit.SECONDS) } }

    @Test fun tunel() = peer(51931) { text, server ->
        val m = AppModel(Host(app), File(app.cacheDir, "w" + System.nanoTime()), OkHttpClient()); val w = Wire.of("casa.conf", text); val p = Playlist("p1", "m3u", "Casa", url = OUT); var end: String? = "…"
        fun save(x: Wire?) { end = "…"; m.save(p, {}, x) { e, _ -> end = e }; until(20_000) { end != "…" } }
        save(null); assertTrue("sin túnel no se llega: $end", end != null && m.src.live == null); assertNull(m.wires.of("p1"))
        save(w); assertNull(end); until { m.src.live != null }; assertEquals(2, m.src.live!!.chans.size); assertTrue(m.wires.on("p1"))
        until(20_000) { m.epg.state.n > 0 || m.epg.state.err.isNotEmpty() }; assertEquals("la guía también", "", m.epg.state.err); assertTrue(m.epg.state.n > 0)
        assertTrue(runBlocking { m.wires.test(w, p) } < 3000)
        // Reproductor, logos y Chromecast.
        val c = m.wires.client("p1")!!; assertNull(m.wires.client("otra")); fun get(k: OkHttpClient, u: String) = k.newCall(Request.Builder().url(u).build()).execute().use { it.code to it.body.byteStream().readNBytes(188 * 5).size }
        assertEquals(200 to 188 * 5, get(c, "http://tv.wg.test/live/test.ts")); assertEquals("por dirección", 200 to 188 * 5, get(c, "http://10.13.13.1/live/test.ts"))
        assertSame(c, m.wires.image("http://logos.ejemplo.es/1.png".toHttpUrl(), "p1")); assertSame("el servidor de la lista, desde otra lista", c, m.wires.image("http://tv.wg.test/1.png".toHttpUrl(), "otra")); assertNull(m.wires.image("https://a.espncdn.com/1.png".toHttpUrl(), "p1")); assertNull(m.wires.image("http://logos.ejemplo.es/1.png".toHttpUrl(), "otra"))
        val cs = CastServer(OkHttpClient(), app.cacheDir, { "" }); val cast = { k: OkHttpClient? -> runBlocking { runCatching { cs.open(Attempt("http://tv.wg.test/"), "x", "", false, via = k) } }.exceptionOrNull()?.message.orEmpty() }; assertTrue(cast(null), "No hay conexión" in cast(null)); assertTrue("llega y ve que no es un vídeo: " + cast(c), "formato" in cast(c)); cs.close()
        // Una descarga entera.
        m.store.update { it.copy(dlWifi = false) }; m.dl.add(listOf(Download("p1", "v", MOVIE, VodItem("v", "Prueba"), from = "http://tv.wg.test/movie/test.ts"))); fun d() = m.dl.of("p1", MOVIE, "v")!!
        val stop = System.currentTimeMillis() + 70_000 /* el servidor de prueba a veces pierde paquetes y tarda en reenviarlos */; while (d().state != DlState.DONE) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30)); Thread.sleep(5); check(System.currentTimeMillis() < stop) { "${d().state} ${d().err} ${d().got}/${d().size} ${m.dl.waiting} ${m.dl.run} ${Log.all().take(8)}" } }; assertEquals(188 * 7000L, File(m.dl.path(d())!!).length())
        // Al desactivarlo se cierra el motor; el archivo sigue guardado y no va en lo que se sincroniza.
        assertEquals(1, motors()); m.setWire(p, w.turned(false)); until { motors() == 0 }; assertNull(m.wires.client("p1")); assertNotNull(m.wires.of("p1")); val f = m.store; until { runBlocking { f.dated("tuneles") } != null }
        assertFalse(KEY in Settings.serializer().let { json.encodeToString(it, f.settings) } || "PrivateKey" in json.encodeToString(Settings.serializer(), f.settings))
        // Sin servidor, se dice y no se sale por otro lado. Los demás no vuelven a esperar.
        server.destroy(); server.waitFor(); m.setWire(p, w); val t = System.currentTimeMillis(); try { runBlocking { m.wires.test(w, p) }; fail() } catch (e: WireDown) { assertEquals("El servidor de WireGuard no responde", e.message) }; assertTrue(System.currentTimeMillis() - t < 12_000)
        val t2 = System.currentTimeMillis(); assertTrue(runCatching { get(m.wires.client("p1")!!, "http://127.0.0.2.nip.io/") }.exceptionOrNull() is WireDown); assertTrue(System.currentTimeMillis() - t2 < 2000); assertEquals(0, motors())
        // Al eliminar la lista, se olvida.
        m.remove(m.store.playlist("p1")!!); until { m.wires.of("p1") == null }
    }
    private fun motors() = File("/proc").listFiles().orEmpty().count { d -> d.name.all(Char::isDigit) && runCatching { "libviniptv_wg.so" in File(d, "cmdline").readText() }.getOrDefault(false) }

    /** Dos listas con el mismo archivo comparten túnel; un cambio de nombre interno no lo pierde. */
    @Test fun compartido() = peer(51932) { text, _ -> val m = demoModel(app); val w = Wire.of("a", text); val p = Playlist("x1", "m3u", "Una", url = OUT); val q = Playlist("x2", "m3u", "Dos", url = OUT); m.store.savePlaylist(p); m.store.savePlaylist(q); m.setWire(p, w); m.setWire(q, Wire.of("b", text))
        runBlocking { m.wires.test(m.wires.of("x1")!!, p); m.wires.test(m.wires.of("x2")!!, q) }; assertEquals(1, motors()); m.store.renamePlaylist("x2", "x3"); assertTrue(m.wires.on("x3") && !m.wires.on("x2"))
        m.setWire(p, null); wait(); assertEquals("la otra lo sigue usando", 1, motors()); m.setWire(m.store.playlist("x3")!!, null); until { motors() == 0 } }

    /** Con un servidor de verdad: WIRE_PRUEBA es la ruta de su archivo. Sin ella no se ejecuta. */
    @Test fun deVerdad() { val f = File(System.getenv("WIRE_PRUEBA").orEmpty()); assumeTrue(f.isFile); engine(); val http = OkHttpClient(); val m = AppModel(Host(app), File(app.cacheDir, "w" + System.nanoTime()), http); val p = Playlist("p1", "m3u", "Casa", url = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"); val w = Wire.of(f.name, f.readText())
        println("prueba: ${runBlocking { m.wires.test(w, p) }} ms"); m.wires.put("p1", w); val c = m.wires.client("p1")!!; fun <T> get(k: OkHttpClient, u: String, f: (okhttp3.Response) -> T) = k.newCall(Request.Builder().url(u).build()).execute().use(f)
        fun exit(k: OkHttpClient) = get(k, "https://www.cloudflare.com/cdn-cgi/trace") { it.body.string() }.lines().associate { it.substringBefore('=') to it.substringAfter('=') }
        val a = exit(http); val b = exit(c); println("sale por ${b["loc"]}, sin túnel por ${a["loc"]}"); assertNotEquals("sale por la VPN", a["ip"], b["ip"])
        fun rate(k: OkHttpClient): Long { val t = System.nanoTime(); val n = get(k, "https://speed.cloudflare.com/__down?bytes=40000000") { r -> val s = r.body.byteStream(); val x = ByteArray(65536); var n = 0L; while (true) { val i = s.read(x); if (i < 0) break; n += i }; n }; return n * 8000 / (System.nanoTime() - t) }
        println("con túnel ${rate(c)} Mb/s")
        val v = get(c, p.url) { it.body.string() }; assertTrue("lista HLS por el túnel", v.startsWith("#EXTM3U")); val s = v.lines().first { it.isNotEmpty() && it[0] != '#' }.let { p.url.toHttpUrl().resolve(it)!! }; val g = get(c, "$s") { it.body.string() }.lines().first { it.isNotEmpty() && it[0] != '#' }; assertTrue("un trozo de vídeo", get(c, "${s.resolve(g)}") { it.body.bytes().size } > 50_000); m.wires.put("p1", null) }

    /** Con cuenta: sube, llega, se activa y se quita en todos; el de un dispositivo manda sobre el de la cuenta. */
    @Test fun cuenta() { engine0(); val m = demoModel(app); val s = m.sync; val got = { k: String, v: String? -> s.apply(listOf(Change(k, v?.let { json.parseToJsonElement(it) } ?: kotlinx.serialization.json.JsonNull, System.currentTimeMillis()))) }; val w = Wire.of("casa", conf()); val key = "wg/$DEMO"; val text = json.encodeToString(kotlinx.serialization.serializer<String>(), w.text)
        m.wires.put(DEMO, w); assertFalse("sin cuenta es solo de aquí", m.wires.everywhere(DEMO) || key in s.flat(true)); m.wires.join(); assertTrue(m.wires.everywhere(DEMO) && KEY in "${s.flat(true)[key]}"); assertFalse("no va dentro de la lista", KEY in "${s.flat(true)["lista/$DEMO"]}")
        m.wires.put(DEMO, w.turned(false)); assertTrue("off" in "${s.flat(true)[key]}"); assertTrue("cambia el camino de la lista abierta", got(key, """{"n":"casa","t":$text}""").open); assertTrue(m.wires.on(DEMO)); assertFalse(got(key, """{"n":"casa","t":$text}""").open)
        m.wires.share(DEMO, false); assertFalse(key in s.flat(true)); m.wires.put(DEMO, Wire.of("propio", conf(end = "otro.es:1"))); got(key, """{"n":"casa","t":$text}"""); assertEquals("propio", m.wires.of(DEMO)!!.name); assertTrue("el de la cuenta no se pierde", key in s.flat(true)); m.wires.put(DEMO, null); assertEquals("casa", m.wires.of(DEMO)!!.name)
        got(key, """{"n":"malo","t":"hola"}"""); assertEquals("casa", m.wires.of(DEMO)!!.name); got(key, null); assertNull(m.wires.of(DEMO)); got("wg/nueva", """{"n":"casa","t":$text}"""); assertFalse("sin su lista no se guarda nada que enviar", "wg/nueva" in s.flat(true)); assertTrue(m.wires.on("nueva"))
        m.wires.linked = { true }; m.wires.put(DEMO, w); assertTrue("con cuenta, por defecto a todos", m.wires.everywhere(DEMO)); m.wires.leave(); assertTrue(m.wires.on(DEMO) && !m.wires.everywhere(DEMO)) }
    private fun engine0() { app.applicationInfo.nativeLibraryDir = built.absolutePath }

    /** Desde la tele: la página del QR solo pide el archivo, lo prueba y vuelve. */
    @Test fun soloArchivo() = peer(51934) { text, _ -> val m = demoModel(app, HttpNet(OkHttpClient()), null); m.store.savePlaylist(Playlist("t1", "m3u", "Casa", url = OUT)); m.pages += Page.Tunnel("t1"); m.pages += Page.Pair(m.store.playlist("t1"), true); val sv = PairServer(m, "t1", true) { _, _ -> }; val u = sv.start("x")!!
        fun ask(p: String, body: String? = null): String { var r = ""; val t = kotlin.concurrent.thread { val c = URL(u + p).openConnection() as HttpURLConnection; if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.write(body.toByteArray()) }; r = c.inputStream.reader().readText() }; until { !t.isAlive }; return r }
        fun send(wg: String) { ask("/send", kotlinx.serialization.json.buildJsonObject { put("wg", kotlinx.serialization.json.JsonPrimitive(wg)); put("wgName", kotlinx.serialization.json.JsonPrimitive("casa.conf")); put("url", kotlinx.serialization.json.JsonPrimitive("http://otra")) }.toString()); until(20_000) { "busy" !in ask("/state") } }
        assertTrue("\"only\":true" in ask("/info")); send("hola"); assertTrue("no es de WireGuard" in ask("/state")); assertNull(m.wires.of("t1")); send(text); assertTrue(ask("/state"), "funciona" in ask("/state")); assertTrue(m.wires.on("t1")); assertEquals(Page.Tunnel("t1"), m.pages.last()); assertEquals("no toca la lista", OUT, m.store.playlist("t1")!!.url); sv.close(); m.setWire(m.store.playlist("t1")!!, null) }

    /** La tele recibe el archivo desde el móvil. */
    @Test fun desdeElMovil() = peer(51933) { text, _ -> val m = demoModel(app, HttpNet(OkHttpClient()), null); val sv = PairServer(m, null) { _, _ -> }; val u = sv.start("x")!!; fun ask(p: String, body: String? = null): String { var r = ""; val t = kotlin.concurrent.thread { val c = URL(u + p).openConnection() as HttpURLConnection; if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.write(body.toByteArray()) }; r = c.inputStream.reader().readText() }; until { !t.isAlive }; return r }
        assertTrue("\"wire\":true" in ask("/info")); fun send(wg: String) { ask("/send", kotlinx.serialization.json.buildJsonObject { put("type", kotlinx.serialization.json.JsonPrimitive("m3u")); put("url", kotlinx.serialization.json.JsonPrimitive(OUT)); put("name", kotlinx.serialization.json.JsonPrimitive("Casa")); put("wg", kotlinx.serialization.json.JsonPrimitive(wg)); put("wgName", kotlinx.serialization.json.JsonPrimitive("casa.conf")) }.toString()); until(20_000) { "busy" !in ask("/state") } }
        send("nada"); assertTrue(ask("/state"), "no es de WireGuard" in ask("/state")); send(text); assertTrue(ask("/state"), "\"ok\"" in ask("/state")); val p = m.store.settings.playlists.single(); assertEquals("casa", m.wires.of(p.id)!!.name); val i = ask("/info"); assertTrue("\"wg\":true" in i); assertFalse("PrivateKey" in i || text.lines().first { "PrivateKey" in it }.substringAfter("= ") in i); sv.close(); m.setWire(p, null) }

    @Test fun pantalla() { assumeTrue(File(built, "libviniptv_wg.so").exists()); engine(); val m = demoModel(app); shot("tmp-wg", m) { pages += Page.Tunnel(DEMO) }; snap("wg1-sin-archivo"); assertTrue(has("Elegir archivo")); assertFalse(has("Probar"))
        rule.runOnUiThread { (app.getSystemService(android.content.ClipboardManager::class.java)).setPrimaryClip(android.content.ClipData.newPlainText("x", "hola")) }; rule.onNodeWithText("Pegar").performClick(); wait(); assertTrue(has("no es de WireGuard")); snap("wg2-no-vale")
        rule.runOnUiThread { (app.getSystemService(android.content.ClipboardManager::class.java)).setPrimaryClip(android.content.ClipData.newPlainText("x", conf(end = "192.0.2.1:51820"))) }; rule.onNodeWithText("Pegar").performClick(); wait(); assertTrue(m.wires.on(DEMO)); snap("wg3-puesto")
        rule.onNodeWithText("Usar WireGuard en esta lista").performClick(); wait(); assertFalse(m.wires.on(DEMO)); snap("wg4-desactivado"); rule.onNodeWithText("Quitar").performClick(); wait(); assertNotNull(m.sheet); rule.runOnUiThread { m.sheet!!.options[0].act(); m.sheet = null; m.pages.clear(); m.pages += Page.Set(Part.LISTS) }; wait(); assertNull(m.wires.of(DEMO)); snap("wg5-ajustes") }
    @Test fun conCuenta() { assumeTrue(File(built, "libviniptv_wg.so").exists()); engine(); val m = demoModel(app, mail = "ana@ejemplo.es"); shot("tmp-wgc", m) { pages += Page.Tunnel(DEMO); wires.put(DEMO, Wire.of("casa", conf(end = "192.0.2.1:51820"))) }; assertTrue(m.wires.everywhere(DEMO)); snap("wg10-cuenta")
        rule.onNodeWithText("En todos mis dispositivos").performClick(); wait(); assertNotNull("pregunta antes", m.sheet); snap("wg11-solo-aqui"); rule.runOnUiThread { m.sheet!!.options[0].act(); m.sheet = null }; wait(); assertFalse(m.wires.everywhere(DEMO)); assertTrue(m.wires.on(DEMO))
        rule.onNodeWithText("En todos mis dispositivos").performClick(); wait(); assertTrue(m.wires.everywhere(DEMO)); rule.runOnUiThread { m.pages.clear(); m.pages += Page.Form(Playlist("n", "xtream", ""), true) }; wait(); snap("wg12-alta") }
    @Test fun alta() { assumeTrue(File(built, "libviniptv_wg.so").exists()); engine(); val m = demoModel(app); shot("tmp-wga", m) { wires.put(DEMO, Wire.of("casa", conf())); pages += Page.Form(store.active!!, false) }; wait(); repeat(4) { rule.onAllNodes(isRoot())[0].performTouchInput { swipeUp(height * .7f, height * .3f, 200) }; wait() }; snap("wg6-formulario"); assertTrue(has("vpn.ejemplo.es")) }
}
class WireTvTest : TvBase() {
    @Test fun tele() { assumeTrue(File("../tunel/build/libviniptv_wg.so").exists()); app.applicationInfo.nativeLibraryDir = File("../tunel/build").absolutePath; open { pages += Page.Tunnel(DEMO) }; snap("wg7-tv-sin-archivo"); rule.runOnUiThread { m.setWire(m.store.active!!, Wire.of("casa", conf(end = "192.0.2.1:51820"))) }; snap("wg8-tv-puesto"); rule.runOnUiThread { m.pages += Page.Pair(m.store.active, true) }; snap("wg9-tv-qr") }
}
