package es.macxado.viniptv

import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import org.junit.AfterClass
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/** Transmisión entera: el reproductor de verdad contra un Chromecast de mentira que abre lo que le mandan con ffmpeg. */
class CastTest {
    private val ui = Dispatchers.Default.limitedParallelism(1)
    private fun <T> on(f: () -> T): T = runBlocking { withContext(ui) { f() } }
    private fun until(what: String, ms: Long = 20_000, f: () -> Boolean) { val t = System.currentTimeMillis(); while (!on(f)) { if (System.currentTimeMillis() - t > ms) fail("no llega: $what"); Thread.sleep(30) } }
    private fun play(mode: Mode, vararg u: String, start: Long = 0, dur: Long = 0) = Play(mode, Playlist("1", "m3u"), "Prueba", "", u.map { Attempt("$base/$it", ".m3u8" in it) }, "Prueba/1", start = start, vod = if (mode == Mode.VOD) VodPlay("v", "Prueba", "", "movie", VodItem("v", "Prueba"), dur) else null)
    private fun cast(lang: String = "", tv: Tv = Tv(), use: (Playback, Tv) -> Unit) { val scope = CoroutineScope(ui); val dir = Files.createTempDirectory("emite").toFile(); val st = Store(dir, scope); on { st.update { it.copy(audioLang = lang, backup = "off") } }
        val pb = on { Playback(Host(dir), st, OkHttpClient(), scope) }; try { on { pb.castTo(tv.dev) }; use(pb, tv) } finally { on { pb.release() }; tv.close(); dir.deleteRecursively() } }

    /** Receptor: cumple el protocolo, abre con ffprobe lo que le piden y cuenta lo que haría el de verdad. */
    class Tv(val broken: Set<String> = emptySet()) {
        val heard = CopyOnWriteArrayList<JsonObject>(); val streams = CopyOnWriteArrayList<String>(); @Volatile var url = ""; @Volatile var mid = 0; @Volatile var app = false; @Volatile var links = 0
        private val s = tls.serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("127.0.0.1")); private var c: Socket? = null
        val dev get() = CastDevice("x", "Salón", "Chromecast", "127.0.0.1", s.localPort)
        fun types() = heard.mapNotNull { it["type"]?.jsonPrimitive?.content }.filter { it != "PING" && it != "GET_STATUS" }
        fun close() { runCatching { c?.close() }; s.close() }
        fun cutLink() { c?.close() }
        fun say(ns: String, from: String, t: String) { val o = c?.getOutputStream() ?: return; synchronized(s) { val b = CastLink.pack(from, CastLink.ME, ns, t); o.write(java.nio.ByteBuffer.allocate(4).putInt(b.size).array() + b); o.flush() } }
        fun receiver(id: Int = 0) = say("urn:x-cast:com.google.cast.receiver", "receiver-0", """{"type":"RECEIVER_STATUS","requestId":$id,"status":{"volume":{"level":0.4,"muted":false,"controlType":"master"}${if (app) ""","applications":[{"appId":"CC1AD845","sessionId":"s1","transportId":"web-1"}]""" else ""}}}""")
        fun media(st: String, more: String = "", id: Int = 0) = say("urn:x-cast:com.google.cast.media", "web-1", """{"type":"MEDIA_STATUS","requestId":$id,"status":[{"mediaSessionId":$mid,"playerState":"$st"$more}]}""")
        init { thread(isDaemon = true) { runCatching { while (true) { val k = s.accept(); c = k; links++; thread(isDaemon = true) { runCatching { val i = DataInputStream(k.getInputStream()); while (true) { val b = ByteArray(i.readInt()); i.readFully(b); CastLink.unpack(b)?.let { got(it.json) } } } } } } } }
        private fun got(j: JsonObject) { heard += j; val id = j["requestId"]?.jsonPrimitive?.int ?: 0
            when (j["type"]?.jsonPrimitive?.content) {
                "LAUNCH" -> { receiver(id); Thread.sleep(300); app = true; receiver(id) }; "GET_STATUS" -> if (j["mediaSessionId"] == null) receiver(id)
                "LOAD" -> thread(isDaemon = true) { url = j["media"]!!.jsonObject["contentId"]!!.jsonPrimitive.content; val at = j["currentTime"]?.jsonPrimitive?.double ?: 0.0
                    val (ok, t) = run("ffprobe", "-v", "error", "-show_entries", "stream=codec_name,index:stream_tags=language", "-of", "compact=p=0:nk=1", url)
                    if (!ok || broken.any { it in t }) say("urn:x-cast:com.google.cast.media", "web-1", """{"type":"LOAD_FAILED","requestId":$id}""") else { streams.clear(); streams += t.lines().map { it.trim() }.filter { it.isNotEmpty() }.let { l -> l.takeLast(l.maxOf { it.substringBefore('|').toInt() } + 1) }.map { it.trimEnd('|') }; mid++; media("BUFFERING", id = id); media("PLAYING", ""","currentTime":$at,"media":{"duration":20.0}""") } }
                "PAUSE" -> media("PAUSED", ""","currentTime":5.0""", id); "PLAY" -> media("PLAYING", ""","currentTime":5.0""", id); "SEEK" -> media("PLAYING", ""","currentTime":${j["currentTime"]}""", id)
            } }
    }

    @Test fun pelicula() = cast { pb, tv -> val done = CopyOnWriteArrayList<Boolean>()
        on { pb.onSave = { _, _, _, end -> done += end }; pb.start(play(Mode.VOD, "peli.mp4", start = 4000, dur = 20_000)) }
        until("reproduce") { pb.state == PState.PLAYING }; val m = tv.heard.first { it["type"]?.jsonPrimitive?.content == "LOAD" }
        assertEquals(4.0, m["currentTime"]!!.jsonPrimitive.double, .01); assertEquals("video/mp4", m["media"]!!.jsonObject["contentType"]!!.jsonPrimitive.content); assertEquals(3, tv.streams.size)
        until("avanza") { pb.position in 4400..9000 }; on { assertFalse("no suena aquí", pb.watching); assertEquals(.4f, pb.volume, .01f); pb.loud(.7f) }; until("volumen") { "SET_VOLUME" in tv.types() }
        on { pb.toggle() }; until("pausa") { pb.state == PState.PAUSED && "PAUSE" in tv.types() }; on { pb.toggle() }; until("sigue") { pb.state == PState.PLAYING }
        on { pb.seek(12_000) }; until("salto") { "SEEK" in tv.types() && pb.position in 12_000..14_000 }
        tv.media("IDLE", ""","idleReason":"FINISHED""""); until("fin") { pb.state == PState.ENDED && done.lastOrNull() == true } }

    /** El receptor no sabe leer un TS continuo: le llega en trozos, con una sola pista de sonido. */
    @Test fun directo() = cast("en") { pb, tv -> on { pb.start(play(Mode.LIVE, "vivo.ts")) }; until("reproduce") { pb.state == PState.PLAYING }
        assertEquals(listOf("0|h264", "1|aac|eng"), tv.streams.toList()); on { assertEquals("", pb.cast.codec) }; decode(tv.url, 9) }
    /** Sin idioma elegido manda la primera pista, y se avisa de que quizá no suene. */
    @Test fun dolby() = cast { pb, tv -> on { pb.start(play(Mode.LIVE, "vivo.ts")) }; until("reproduce") { pb.state == PState.PLAYING }; assertEquals(listOf("0|h264", "1|ac3|spa"), tv.streams.toList()); until("aviso") { pb.cast.codec == "Dolby Digital" } }
    /** Al pausar un directo se suelta al proveedor; el receptor acaba dando error y no debe reanudarse solo. */
    @Test fun pausa() = cast("en") { pb, tv -> on { pb.start(play(Mode.LIVE, "vivo.ts")) }; until("reproduce") { pb.state == PState.PLAYING }; on { pb.toggle() }; until("pausa") { "PAUSE" in tv.types() }; Thread.sleep(300); tv.media("IDLE", ""","idleReason":"ERROR""""); Thread.sleep(1200)
        on { assertEquals(PState.PAUSED, pb.state); assertTrue(pb.lagging); assertEquals(1, tv.types().count { it == "LOAD" }); pb.toggle() }; until("vuelve al directo") { pb.state == PState.PLAYING && tv.types().count { it == "LOAD" } == 2 }; on { assertFalse(pb.lagging) } }
    @Test fun cortes() = cast { pb, tv -> on { pb.start(play(Mode.LIVE, "corta.ts")) }; until("reproduce") { pb.state == PState.PLAYING }; decode(tv.url, 14); Thread.sleep(3000)
        // Los trozos de después del corte siguen justo donde acabaron los de antes.
        val l = get(tv.url); assertFalse("#EXT-X-DISCONTINUITY" in l); val t = l.lines().filter { it.endsWith(".ts") }.map { run("ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "packet=pts_time", "-of", "csv=p=0", tv.url.replace("lista.m3u8", it)).second.lines().mapNotNull { x -> x.trim(',', ' ').toDoubleOrNull() } }
        val snd = l.lines().filter { it.endsWith(".ts") }.flatMap { run("ffprobe", "-v", "error", "-select_streams", "a", "-show_entries", "packet=pts_time", "-of", "csv=p=0", tv.url.replace("lista.m3u8", it)).second.lines().mapNotNull { x -> x.trim(',', ' ').toDoubleOrNull() } }
        snd.zipWithNext { a, b -> assertEquals("sonido sin huecos", .032, b - a, .035) }
        assertTrue(t.size > 4); t.zipWithNext { a, b -> assertEquals("pegados", a.max() + .04, b.min(), .05) }; on { assertEquals(PState.PLAYING, pb.state) } }
    @Test fun lista() = cast("en") { pb, tv -> on { pb.start(play(Mode.LIVE, "maestra.m3u8")) }; until("reproduce") { pb.state == PState.PLAYING }; assertEquals(listOf("0|h264", "1|aac|eng"), tv.streams.toList()); assertFalse("la dirección del proveedor no sale", base in get(tv.url)) }
    /** Un archivo TS se abre por la mitad calculando el sitio por su tamaño. */
    @Test fun archivo() = cast { pb, tv -> on { pb.start(play(Mode.VOD, "peli.ts", start = 10_000, dur = 20_000)) }; until("reproduce") { pb.state == PState.PLAYING }; until("posición") { pb.position in 10_100..14_000 }
        val n = tv.mid; on { pb.seek(15_000) }; until("vuelve a abrir") { tv.mid > n && pb.state == PState.PLAYING && pb.position >= 15_000 }; decode(tv.url, 3) }
    /** Si no puede con un formato, se prueba el otro; y si no queda ninguno, se dice. */
    @Test fun formatos() = cast(tv = Tv(setOf("mpeg4"))) { pb, tv -> on { pb.start(play(Mode.LIVE, "raro.m3u8", "vivo.ts")) }; until("la otra dirección") { pb.state == PState.PLAYING }; assertTrue("LOAD_FAILED".isNotEmpty() && tv.types().count { it == "LOAD" } == 2)
        on { pb.start(play(Mode.VOD, "raro.mkv")) }; until("aviso") { pb.state == PState.ERROR }; on { assertEquals("Salón no admite el formato de esta emisión", pb.error); pb.start(play(Mode.VOD, "no-existe.mp4")) }; until("404") { pb.state == PState.ERROR && "no encuentra" in pb.error } }
    /** La conexión con el receptor se pierde un momento: el vídeo sigue allí y la app se vuelve a unir. */
    @Test fun reconecta() = cast { pb, tv -> on { pb.start(play(Mode.VOD, "peli.mp4", dur = 20_000)) }; until("reproduce") { pb.state == PState.PLAYING }; val n = tv.links; tv.cutLink(); until("vuelve") { tv.links > n }; Thread.sleep(1500)
        on { assertTrue(pb.cast.on); assertEquals(PState.PLAYING, pb.state); pb.toggle() }; until("obedece") { pb.state == PState.PAUSED && tv.types().last() == "PAUSE" } }
    /** Alguien apaga la TV o abre otra cosa. */
    @Test fun termina() = cast { pb, tv -> on { pb.start(play(Mode.VOD, "peli.mp4", dur = 20_000)) }; until("reproduce") { pb.state == PState.PLAYING }; tv.app = false; tv.receiver(); until("fin") { !pb.cast.on && pb.state == PState.ERROR }; on { assertEquals("La transmisión en Salón ha terminado", pb.error) } }
    @Test fun aqui() = cast { pb, tv -> on { pb.start(play(Mode.VOD, "peli.mp4", start = 6000, dur = 20_000)) }; until("reproduce") { pb.state == PState.PLAYING }; val u = tv.url; on { pb.castEnd(true) }; until("sigue en el ordenador") { !pb.cast.on && pb.state == PState.PLAYING && pb.frame != null && pb.position in 6_000..12_000 }
        until("cierra la del receptor") { tv.types().last() == "STOP" }; assertThrows(java.io.IOException::class.java) { get(u) } }
    @Test fun apagado() { val s = ServerSocket(0); val p = s.localPort; s.close(); val scope = CoroutineScope(ui); val dir = Files.createTempDirectory("emite").toFile(); val pb = on { Playback(Host(dir), Store(dir, scope), OkHttpClient(), scope) }
        on { pb.start(play(Mode.LIVE, "vivo.ts")); pb.castTo(CastDevice("x", "Salón", "", "127.0.0.1", p)) }; until("aviso") { pb.state == PState.ERROR && !pb.cast.on }; on { assertTrue(pb.error, "No se puede conectar con Salón" in pb.error); pb.release() } }
    /** El servidor de la app solo entrega lo que se está transmitiendo, y a quien conoce la clave. */
    @Test fun cerrado() = cast { pb, tv -> on { pb.start(play(Mode.VOD, "peli.mp4", dur = 20_000)) }; until("reproduce") { pb.state == PState.PLAYING }; val root = tv.url.substringBeforeLast("/u/")
        for (u in listOf("$root/u/999", root.dropLast(1) + "x/u/1", root.substringBeforeLast('/') + "/", "$root/c/lista.m3u8", "$root/c/..%2f..%2fdatos")) assertEquals(u, 404, (URI(u).toURL().openConnection() as HttpURLConnection).responseCode)
        (URI(tv.url).toURL().openConnection() as HttpURLConnection).run { setRequestProperty("Range", "bytes=100-199"); assertEquals(206, responseCode); assertEquals(100, inputStream.readBytes().size); assertEquals("*", getHeaderField("Access-Control-Allow-Origin")) } }

    @Test fun busqueda() { fun n(s: String) = s.split('.').fold(ByteArray(0)) { a, x -> a + x.length.toByte() + x.toByteArray() } + 0
        fun rr(name: ByteArray, t: Int, d: ByteArray) = name + byteArrayOf(0, t.toByte(), 0, 1, 0, 0, 0, 9, (d.size shr 8).toByte(), d.size.toByte()) + d
        fun packet(ca: Int) = byteArrayOf(0, 0, 0x84.toByte(), 0, 0, 0, 0, 1, 0, 0, 0, 3) + rr(n("_googlecast._tcp.local"), 12, byteArrayOf(2, 'a'.code.toByte(), 'b'.code.toByte(), 0xC0.toByte(), 12)).let { p -> val at = 12 + n("_googlecast._tcp.local").size + 10; val me = byteArrayOf(0xC0.toByte(), at.toByte())
            p + rr(me, 16, listOf("id=77", "md=Chromecast", "fn=Salón", "ca=$ca").fold(ByteArray(0)) { a, x -> a + x.toByteArray().size.toByte() + x.toByteArray() }) + rr(me, 33, byteArrayOf(0, 0, 0, 0, 0x1F, 0x49) + n("tele.local")) + rr(n("tele.local"), 1, byteArrayOf(192.toByte(), 168.toByte(), 7, 9)) }
        packet(5).let { assertEquals(listOf(CastDevice("77", "Salón", "Chromecast", "192.168.7.9", 8009)), CastFinder.read(it, it.size, "1.1.1.1")) }; packet(4).let { assertEquals("un altavoz no sale", 0, CastFinder.read(it, it.size, "1.1.1.1").size) } }

    companion object {
        private lateinit var dir: File; private lateinit var server: ServerSocket; private lateinit var base: String; private lateinit var tls: SSLContext
        private fun run(vararg a: String): Pair<Boolean, String> { val p = ProcessBuilder(*a).directory(dir).redirectErrorStream(true).start(); val t = p.inputStream.bufferedReader().readText(); return (p.waitFor() == 0) to t }
        private fun get(u: String) = URI(u).toURL().readText()
        /** Lo reproduce entero durante unos segundos: un trozo mal cortado daría errores. */
        private fun decode(u: String, sec: Int) { val (ok, t) = run("ffmpeg", "-v", "error", "-live_start_index", "0", "-t", "$sec", "-i", u, "-f", "null", "-"); assertTrue(t, ok); assertEquals("", t.lines().filter { it.isNotBlank() && "timestamp" !in it && "monotonically" !in it  }.joinToString("\n")) }
        @BeforeClass @JvmStatic fun up() {
            dir = Files.createTempDirectory("emision").toFile(); fun ff(vararg a: String) = run("ffmpeg", "-v", "error", "-y", *a).let { (ok, t) -> check(ok) { t } }
            ff("-f", "lavfi", "-i", "testsrc2=s=320x180:r=25:d=20", "-f", "lavfi", "-i", "sine=440:d=20", "-map", "0", "-map", "1", "-map", "1", "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-g", "25", "-bf", "2", "-c:a:0", "ac3", "-c:a:1", "aac", "-metadata:s:a:0", "language=spa", "-metadata:s:a:1", "language=eng", "peli.ts")
            ff("-i", "peli.ts", "-map", "0", "-c", "copy", "-bsf:a:1", "aac_adtstoasc", "-movflags", "+faststart", "peli.mp4"); ff("-i", "peli.ts", "-map", "0:v", "-c:v", "mpeg4", "raro.mkv"); ff("-i", "peli.ts", "-map", "0", "-c", "copy", "-f", "hls", "-hls_time", "3", "-hls_list_size", "0", "variante.m3u8")
            ff("-i", "raro.mkv", "-c", "copy", "-f", "hls", "-hls_list_size", "0", "raro.m3u8"); File(dir, "maestra.m3u8").writeText("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=300000\nvariante.m3u8\n")
            val ks = File(dir, "tv.p12"); check(run(System.getProperty("java.home") + "/bin/keytool", "-genkeypair", "-alias", "a", "-keyalg", "RSA", "-dname", "CN=tv", "-keystore", ks.path, "-storepass", "prueba", "-storetype", "PKCS12").first)
            tls = SSLContext.getInstance("TLS").apply { init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(KeyStore.getInstance("PKCS12").apply { ks.inputStream().use { load(it, "prueba".toCharArray()) } }, "prueba".toCharArray()) }.keyManagers, null, null) }
            server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); base = "http://127.0.0.1:${server.localPort}"; val ts = File(dir, "peli.ts").readBytes()
            thread(isDaemon = true) { runCatching { while (true) { val c = server.accept(); thread(isDaemon = true) { runCatching { c.use { serve(it, ts) } } } } } } }
        /** Proveedor: exige el User-Agent de la lista; el directo va a ritmo de emisión y «corta.ts» se cae cada seis segundos. */
        private fun serve(c: Socket, ts: ByteArray) { val r = c.getInputStream().bufferedReader(); val path = r.readLine().split(' ')[1].drop(1); var ua = ""; var from = -1L; var to = -1L; while (true) { val l = r.readLine(); if (l.isNullOrEmpty()) break; if (l.startsWith("User-Agent:", true)) ua = l.substringAfter(':').trim(); if (l.startsWith("Range:", true)) from = l.substringAfter('=').substringBefore('-').toLong().also { to = l.substringAfterLast('-').toLongOrNull() ?: -1 } }
            val o: OutputStream = c.getOutputStream(); fun head(s: String, n: Long = -1, more: String = "") = o.write("HTTP/1.1 $s X\r\n${if (n >= 0) "Content-Length: $n\r\n" else ""}${more}Connection: close\r\n\r\n".toByteArray())
            if (ua != "Prueba/1") return head("403", 0); if (path == "vivo.ts" || path == "corta.ts") { head("200"); val step = ts.size / 20 / 188 * 188; for (k in 0 until if (path == "corta.ts") 6 else 20) { o.write(ts, k * step, step); o.flush(); if (k > 3) Thread.sleep(700) }; return }
            val f = File(dir, path); if (!f.exists()) return head("404", 0); val n = f.length(); val end = if (to >= 0) minOf(to, n - 1) else n - 1; if (from < 0) head("200", n) else head("206", end - from + 1, "Content-Range: bytes $from-$end/$n\r\n")
            f.inputStream().use { i -> i.skip(maxOf(from, 0)); val b = i.readNBytes((end - maxOf(from, 0) + 1).toInt()); o.write(b) } }
        @AfterClass @JvmStatic fun down() { server.close(); dir.deleteRecursively() }
    }
}
