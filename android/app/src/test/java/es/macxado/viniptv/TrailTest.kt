package es.macxado.viniptv

import es.macxado.viniptv.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** Lo que dice el registro cuando falla una lista. Los mismos casos que se miran en la TV Samsung. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = android.app.Application::class)
class TrailTest {
    private val p = Playlist("t", "xtream", "Prueba", "http://ejemplo.invalid", "anabel", "clave9")
    private fun acc(act: Int, max: Int, st: String = "Active", auth: Int = 1) = Trail.read(json.parseToJsonElement("""{"user_info":{"auth":$auth,"status":"$st","active_cons":"$act","max_connections":"$max","exp_date":"1900000000"}}"""), 340)
    private fun say(wired: Boolean = false, vpn: Boolean = false, r: Reply? = Reply(401), how: Fall = Fall.OPEN, down: String = "", a: Trail.Acc? = acc(0, 1)) = Trail.verdict(wired, vpn, r, how, down, a)

    @Test fun deQuienEsElFallo() {
        assertTrue(say(wired = true).let { "por esta VPN, con la cuenta en orden" in it && "Prueba sin ella" in it }); assertTrue("la VPN del dispositivo" in say(vpn = true)); assertTrue("no está usando ninguna VPN" in say())
        assertTrue("todas sus conexiones en uso (1 de 1)" in say(wired = true, a = acc(1, 1))); assertTrue("caducada" in say(a = acc(0, 1, "Expired"))); assertTrue("no reconoce el usuario" in say(a = acc(0, 1, auth = 0)))
        assertEquals("el fallo es del WireGuard, no del proveedor: no responde", say(wired = true, r = null, down = "no responde", a = null))
        assertTrue("no contesta por esta VPN" in say(wired = true, r = Reply(0), a = Trail.Acc("", none = true))); assertTrue("contesta a la cuenta, pero no da el vídeo por esta VPN" in say(wired = true, r = Reply(0)))
        assertTrue("formato o de este dispositivo" in say(r = Reply(200, type = "video/mp2t"))); assertTrue("una página" in say(r = Reply(200, type = "text/html"))); assertTrue("el vídeo no llega" in say(r = Reply(200), how = Fall.SLOW)); assertTrue("cortado a mitad" in say(r = null, how = Fall.CUT))
        assertTrue("ya no tiene" in say(r = Reply(404))); assertTrue("tiene un fallo" in say(r = Reply(502))); assertEquals("", say(r = null))
        assertTrue(acc(0, 1).text.startsWith("activa, 0 de 1 conexiones en uso, caduca el ")); assertTrue(acc(0, 1).text.endsWith("(contesta en 0,3 s)"))
    }
    /** Se manda todo, también lo que no es un fallo. */
    @Test fun todoLoQueFalta() { val n = Log.last; Log.note("contexto uno"); Log.add("un fallo"); Log.note("contexto dos")
        val l = Log.after(n); assertEquals(listOf("contexto uno", "un fallo", "contexto dos"), l.map { it.s }.filter { it in setOf("contexto uno", "un fallo", "contexto dos") }); assertTrue(Log.after(Log.last).isEmpty()) }
    /** Ni usuarios, ni claves, ni títulos: del enlace, el servidor y el tipo de archivo. */
    @Test fun direccionesLimpias() { fun c(a: String, b: String) = assertEquals(b, Log.clean(a))
        c("http://tv.es:80/live/ana/clave/5.ts", "http://tv.es:80/live/…/…/5.ts"); c("http://tv.es/ana/clave/5", "http://tv.es/…/…/5"); c("https://ana:clave@tv.es/x?u=ana y más", "https://tv.es/…?… y más")
        c("http://tv.es/pelis/La gran pelicula.mkv".replace(' ', '-'), "http://tv.es/…/….mkv"); c("http://tv.es/player_api.php?username=ana&password=clave&action=x", "http://tv.es/player_api.php?…"); c("http://tv.es/hls/clave/index.m3u8", "http://tv.es/hls/…/index.m3u8"); c("C:\\Users\\Ana\\AppData\\x.json", "C:\\Users\\…\\AppData\\x.json") }
    @Test fun rechazaTodo() { fun a(code: Int, swap: String = "") = Trail.Acc("no contesta", none = true, code = code, swap = swap)
        assertTrue(say(r = Reply(404), a = a(404)).let { "también la cuenta (HTTP 404)" in it && "otro User-Agent (ahora: predeterminado)" in it }); assertTrue("la cuenta no contesta" in say(r = Reply(404), a = a(0))); assertTrue("pero sí el de VLC" in say(r = Reply(404), a = a(403, "VLC")))
        assertEquals("la operadora de internet tiene bloqueado este servidor", say(r = Reply(403, text = "Contenido bloqueado por requerimiento de la autoridad competente"), a = a(403))); assertEquals(" Prueba con otro User-Agent.", Trail.hint(404)); assertEquals("", Trail.hint(500))
        assertEquals("canales", Trail.what("http://a/player_api.php?username=x&password=y&action=get_live_streams")); assertEquals("cuenta", Trail.what("http://a/player_api.php?username=x&password=y")); assertEquals("archivo .ts", Trail.what("http://a/live/x/y/5.ts")) }
    /** Contra un proveedor inventado: qué contesta, sin nada de la cuenta, y las consultas que hace. */
    @Test fun preguntaAlProveedor() {
        var asked = 0; val s = ServerSocket(0, 20, java.net.InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { while (!s.isClosed) { val c = try { s.accept() } catch (e: java.io.IOException) { break }
            c.use { val r = it.getInputStream().bufferedReader(); val l = r.readLine().orEmpty(); while (!r.readLine().isNullOrEmpty()) { /* cabeceras */ }
                val api = "/player_api.php" in l; if (api) asked++; val b = if (api) """{"user_info":{"auth":1,"status":"Active","active_cons":"1","max_connections":"1"}}""" else "<style>a{}</style><h1>Access denied</h1> anabel"
                it.getOutputStream().write(("HTTP/1.1 " + (if (api) "200 OK" else "403 Forbidden") + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.length}\r\nConnection: close\r\n\r\n$b").toByteArray()) } } }
        val http = OkHttpClient(); val scope = CoroutineScope(Dispatchers.Default); val dir = File(RuntimeEnvironment.getApplication().cacheDir, "tr" + System.nanoTime()); var on = false
        try {
            val store = Store(dir, scope); val net = HttpNet(http); val src = Source(store, net, Parental(store, scope)); val q = p.copy(server = "http://127.0.0.1:${s.localPort}"); val t = Trail(src, net, Wires(store, null, http, scope), http, scope, { "Wi-Fi" }, { true }) { on }
            assertEquals("sin WireGuard, red: Wi-Fi, con una VPN en el dispositivo, User-Agent: predeterminado", t.way("t")); val r = runBlocking { t.look(q, q.server + "/live/anabel/clave9/5.ts", "x") }
            assertEquals(403, r.code); assertTrue(Trail.told(r, q).let { "HTTP 403 en" in it && "text/html" in it && it.endsWith(": «Access denied …»") })
            assertEquals(0, runBlocking { t.look(q, "http://127.0.0.1:1/live/anabel/clave9/5.ts", "x") }.code)
            t.failed(q, r); Thread.sleep(300); assertEquals("desactivado no pregunta por la cuenta", 0, asked)
            on = true; repeat(3) { t.failed(q, r) }; val end = System.currentTimeMillis() + 8000; while (Log.all().none { "todas sus conexiones en uso (1 de 1)" in it } && System.currentTimeMillis() < end) Thread.sleep(20)
            assertTrue(Log.all().any { "todas sus conexiones en uso (1 de 1)" in it }); assertEquals(1, asked); assertTrue(Log.all().none { "clave9" in it || "anabel" in it })
        } finally { s.close() }
    }
    /** Dos dispositivos con el mismo archivo se reconocen en el registro. */
    @Test fun huellaDelArchivo() { val a = Wire.of("A", CONF); val b = Wire.of("B", CONF); assertEquals(a.mark, b.mark); assertEquals("la misma que en Samsung", "7ea7", a.mark) }
    private companion object { const val K = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="; const val CONF = "[Interface]\nPrivateKey = $K\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = $K\nAllowedIPs = 0.0.0.0/0\nEndpoint = es-1.vpn.invalid:51820" }
}
