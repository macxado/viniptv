package es.macxado.viniptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.source
import okio.buffer
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.ResponseBody.Companion.asResponseBody
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/* Lo que el Chromecast pide a la app. El receptor no sabe enviar el User-Agent ni la cookie de la lista, exige permisos CORS y no
   reproduce un MPEG-TS continuo: la app lo descarga con su identidad y se lo entrega por la red local en un formato que entiende. */

/** Motivo que se puede enseñar tal cual. */
class CastError(msg: String) : IOException(msg)
/** Lo que se le manda abrir al receptor. [hls] es el formato de los trozos («mpeg2_ts» o «fmp4») y [cut], el MPEG-TS troceado aquí. */
class CastItem(val path: String, val type: String, val hls: String? = null, val cut: Cutter? = null)

class CastServer(http: OkHttpClient, private val dir: File, private val lang: () -> String, private val sound: (String) -> Unit = {}) {
    private fun dress(c: OkHttpClient) = c.newBuilder().readTimeout(20, TimeUnit.SECONDS).addInterceptor { c -> c.request().tag(File::class.java)?.let { disk(it, c.request()) } ?: c.proceed(c.request()) }.build()
    private val http = dress(http)
    /** Por donde va la lista de la emisión en curso. */
    @Volatile private var web = this.http
    /** Descarga de este dispositivo que se está transmitiendo. Es el único archivo que se puede pedir. */
    @Volatile private var local = ""
    private val key = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
    private var sock: ServerSocket? = null
    /** Direcciones que se pueden pedir. Solo las de la emisión en curso: no sirve para llegar a ninguna otra. */
    private val byId = LinkedHashMap<String, String>()          // la última usada, al final: al llenarse sale la primera
    private val ids = HashMap<String, String>(); private var seq = 0
    private val calls = ConcurrentHashMap.newKeySet<Call>(); private val files = ConcurrentHashMap<String, Call>()
    @Volatile private var ua = ""; @Volatile private var cookie = ""; @Volatile private var cut: Cutter? = null; @Volatile private var turn = 0
    /** Último fallo del proveedor, para explicar por qué el receptor no ha podido abrirlo. */
    @Volatile var trouble: String? = null; private set
    /** Peticiones del receptor desde la última apertura. Si no llega ninguna, algo en la red las corta. */
    @Volatile var hits = 0; private set

    fun port(): Int = synchronized(this) { sock?.let { if (!it.isClosed) return it.localPort }
        val s = (PORTS + 0).firstNotNullOf { p -> runCatching { ServerSocket(p, 32) }.getOrNull() }; sock = s
        thread(name = "emision", isDaemon = true) { while (!s.isClosed) { val c = runCatching { s.accept() }.getOrNull() ?: continue; thread(name = "emision-c", isDaemon = true) { c.use { runCatching { serve(it) } } } } }
        return s.localPort }
    fun close() { reset(); synchronized(this) { sock?.close(); sock = null } }
    /** Suelta la conexión con el proveedor. */
    fun reset() { turn++; cut?.close(); cut = null; calls.forEach { it.cancel() }; calls.clear(); files.clear(); synchronized(byId) { byId.clear(); ids.clear() }; trouble = null; hits = 0 }

    private fun id(u: String) = synchronized(byId) { ids[u]?.takeIf { it in byId } ?: "${++seq}".also { if (byId.size >= 4000) byId.remove(byId.keys.first()); byId[it] = u; ids[u] = it; if (ids.size > 9000) ids.values.retainAll(byId.keys) } }
    fun path(u: String) = "/$key/u/${id(u)}"

    /** Prepara una emisión. [at] y [dur] solo cuentan en un archivo MPEG-TS, donde el punto de entrada se calcula por tamaño. */
    suspend fun open(a: Attempt, ua: String, cookie: String, live: Boolean, at: Long = 0, dur: Long = 0, via: OkHttpClient? = null): CastItem = withContext(Dispatchers.IO) {
        reset(); web = via?.let(::dress) ?: http; this@CastServer.ua = ua; this@CastServer.cookie = cookie; local = if (a.url.startsWith("http", true)) "" else a.url; val t = turn
        if (a.hls) return@withContext list(a.url)
        if (live) return@withContext cut(a.url, true, 0, 0, t)
        val head = ByteArray(512); var n = 0; var kind = ""; var where = a.url
        get(a.url, "bytes=0-").use { r -> kind = r.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(); where = r.request.url.toString(); val i = r.body.byteStream(); while (n < head.size) { val k = i.read(head, n, head.size - n); if (k < 0) break; n += k } }
        fun s(o: Int, l: Int) = String(head, o, l, Charsets.ISO_8859_1)
        val ext = URI(where.substringBefore('?').replace(' ', '+')).path.orEmpty().substringAfterLast('.', "").lowercase()
        when {
            s(0, 7) == "#EXTM3U" -> list(a.url)
            n > 376 && head[0] == SYNC && head[188] == SYNC && head[376] == SYNC -> cut(a.url, false, at, dur, t)
            s(4, 4) in setOf("ftyp", "moov", "free", "mdat", "skip", "wide") -> CastItem(path(a.url), "video/mp4")
            head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() -> CastItem(path(a.url), if ("webm" in s(0, 64)) "video/webm" else "video/x-matroska")
            s(0, 4) == "RIFF" -> throw CastError("El dispositivo no admite el formato AVI")
            s(0, 3) == "FLV" -> throw CastError("El dispositivo no admite el formato FLV")
            head[0] == 0x30.toByte() && head[1] == 0x26.toByte() -> throw CastError("El dispositivo no admite el formato WMV")
            n == 0 -> throw CastError("El servidor no envía el vídeo")
            kind.startsWith("text/") || kind.endsWith("json") -> throw CastError("El formato de esta emisión no es válido")
            else -> CastItem(path(a.url), if (kind.startsWith("audio/") || kind.startsWith("video/")) kind else if (ext == "mp3") "audio/mpeg" else "video/mp4")
        }
    }
    private fun cut(u: String, live: Boolean, at: Long, dur: Long, t: Int): CastItem {
        val c = Cutter(File(dir, "emision"), live, lang(), at, dur, sound) { range -> if (t != turn) throw IOException("cerrado"); get(u, range) }
        if (t != turn) { c.close(); throw IOException("cerrado") }; cut = c; c.start()
        if (!c.ready(25_000)) { val e = c.error; if (cut === c) cut = null; c.close(); throw CastError(e ?: "El servidor tarda demasiado en responder") }
        return CastItem("/$key/c/lista.m3u8", HLS, "mpeg2_ts", c)
    }
    /** Mira la lista para saber en qué formato van sus trozos. */
    private fun list(u: String): CastItem {
        fun read(x: String) = get(x, null).use { r -> r.request.url.toString() to text(r.body.byteStream()) }
        var (at, t) = read(u); if (!t.trimStart('\uFEFF', ' ', '\n', '\r').startsWith("#EXTM3U")) throw CastError("El formato de esta emisión no es válido")
        if ("#EXT-X-STREAM-INF" in t) t.lineSequence().map { it.trim() }.dropWhile { !it.startsWith("#EXT-X-STREAM-INF") }.firstOrNull { it.isNotEmpty() && !it.startsWith("#") }?.let { v -> runCatching { read(join(at, v)) }.getOrNull()?.let { t = it.second } }
        return CastItem(path(u), HLS, if ("#EXT-X-MAP" in t) "fmp4" else "mpeg2_ts")
    }
    private fun text(i: InputStream): String { val o = ByteArrayOutputStream(); val b = ByteArray(16384); while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > 8_000_000) throw IOException("lista enorme") }; return o.toString("UTF-8") }

    private fun get(u: String, range: String?) = ask(u, range).second
    private fun ask(u: String, range: String?): Pair<Call, Response> {
        val q = try { (if (local.isNotEmpty() && u == local) File(u).let { Request.Builder().url("http://descarga/video." + it.extension).tag(File::class.java, it) } else Request.Builder().url(u)).header("User-Agent", ua).apply { if (cookie.isNotEmpty()) header("Cookie", cookie); if (range != null) { header("Range", range); header("Accept-Encoding", "identity") } }.build() } catch (e: IllegalArgumentException) { throw CastError("La dirección de esta emisión no es válida") }
        val c = web.newCall(q); calls += c
        val r = try { c.execute() } catch (e: IOException) { calls -= c; if (c.isCanceled()) throw e; throw fail(if (e is WireDown) e.message!! else if (e is SocketTimeoutException) "El servidor tarda demasiado en responder" else "No hay conexión con el servidor") }
        if (r.isSuccessful) return c to r
        r.close(); calls -= c
        throw fail(when (r.code) { 404 -> "El servidor no encuentra esta emisión"; 401, 403 -> "El servidor rechaza la reproducción (HTTP ${r.code}). Comprueba el límite de conexiones y el User-Agent"; else -> "El servidor respondió HTTP ${r.code}" })
    }
    private fun disk(f: File, q: Request): Response {
        val all = f.length(); val m = q.header("Range")?.let { Regex("bytes=(\\d+)-(\\d*)").find(it) }; val a = m?.groupValues?.get(1)?.toLongOrNull() ?: 0; val b = (m?.groupValues?.get(2)?.toLongOrNull() ?: (all - 1)).coerceAtMost(all - 1)
        val r = Response.Builder().request(q).protocol(okhttp3.Protocol.HTTP_1_1); if (!f.exists() || a > b) return r.code(if (f.exists()) 416 else 404).message("-").body("".toResponseBody()).build()
        val s = f.inputStream(); s.channel.position(a); val n = b - a + 1
        val some = object : java.io.FilterInputStream(s) { var left = n
            override fun read(): Int { if (left <= 0) return -1; val c = super.read(); if (c >= 0) left--; return c }
            override fun read(x: ByteArray, o: Int, l: Int): Int { if (left <= 0) return -1; val k = super.read(x, o, minOf(l.toLong(), left).toInt()); if (k > 0) left -= k; return k } }
        return r.code(if (m == null) 200 else 206).message("OK").apply { if (m != null) header("Content-Range", "bytes $a-$b/$all") }.body(some.source().buffer().asResponseBody(null, n)).build()
    }
    private fun fail(m: String) = CastError(m).also { trouble = m }

    /* ---- Peticiones del receptor ---- */

    private fun serve(c: Socket) {
        c.soTimeout = 15_000; c.tcpNoDelay = true; val i = c.getInputStream().buffered(); val head = line(i).split(' '); val h = HashMap<String, String>()
        while (true) { val l = line(i); if (l.isEmpty() || h.size > 80) break; h[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':', "").trim() }
        val o = BufferedOutputStream(c.getOutputStream(), 65536); val verb = head[0]; val p = head.getOrElse(1) { "" }.substringBefore('?').split('/')
        if (p.size != 4 || p[1] != key) return answer(o, 404, 0)
        if (verb == "OPTIONS") return answer(o, 204, 0); if (verb != "GET" && verb != "HEAD") return answer(o, 405, 0)
        hits++; val body = verb == "GET"
        if (p[2] == "c") return own(o, p[3], body)
        val u = synchronized(byId) { val k = p[3].substringBefore('.'); byId.remove(k)?.also { byId[k] = it } } ?: return answer(o, 404, 0)
        relay(o, p[3], u, h["range"]?.takeIf { it.startsWith("bytes=") }, body)
    }
    /** Trozos hechos aquí. */
    private fun own(o: OutputStream, name: String, body: Boolean) { val c = cut ?: return answer(o, 404, 0)
        if (name.endsWith(".m3u8")) return page(o, c.playlist(), body)
        val f = c.piece(name.substringBefore('.').toIntOrNull() ?: -1) ?: return answer(o, 404, 0); val s = runCatching { f.inputStream() }.getOrNull() ?: return answer(o, 404, 0)
        s.use { answer(o, 200, f.length(), "video/mp2t", flush = false); if (body) it.copyTo(o); o.flush() } }
    private fun relay(o: OutputStream, id: String, u: String, range: String?, body: Boolean) {
        // En un archivo suelto el receptor salta de un sitio a otro: la petición anterior se corta, que muchos proveedores admiten una sola conexión.
        if (range != null) files.remove(id)?.cancel()
        val (call, r) = try { ask(u, range) } catch (e: IOException) { return answer(o, if (e is CastError) 502 else 504, 0) }
        try { r.use {
            val i = r.body.byteStream().buffered(65536); i.mark(1024); val a = ByteArray(189); var n = 0; while (n < a.size) { val k = i.read(a, n, a.size - n); if (k < 0) break; n += k }; i.reset()
            val kind = r.header("Content-Type") ?: "application/octet-stream"
            if (n >= 7 && ("#EXTM3U" in String(a, 0, minOf(n, 16), Charsets.ISO_8859_1))) return page(o, rewrite(r.request.url.toString(), text(i)), body)
            // Trozo MPEG-TS entero: se deja una sola pista de sonido, la preferida.
            if ((r.code == 200 || range == "bytes=0-") && n > 188 && a[0] == SYNC && a[188] == SYNC) { answer(o, 200, -1, "video/mp2t", flush = false); if (body) filter(i, o); return o.flush() }
            if (range != null) files[id] = call
            answer(o, r.code, r.body.contentLength(), kind, listOfNotNull(r.header("Content-Range")?.let { "Content-Range: $it" }, "Accept-Ranges: bytes"), false); if (body) i.copyTo(o, 65536); o.flush()
        } } finally { calls -= call; files.remove(id, call) }
    }
    private fun filter(i: InputStream, o: OutputStream) { val t = TsPick(lang()); val b = ByteArray(188); val pk = Packets(i); while (pk.next(b)) when (t.put(b)) { 1 -> o.write(b); 2 -> o.write(t.map!!) }; if (t.codec.isNotEmpty()) sound(t.codec) }
    /** Cada dirección de la lista pasa por aquí. */
    fun rewrite(base: String, t: String) = t.lineSequence().joinToString("\n") { l0 -> val l = l0.trim(); when {
        l.isEmpty() -> l
        !l.startsWith("#") -> path(join(base, l))
        "URI=\"" in l -> Regex("URI=\"([^\"]*)\"").replace(l) { m -> if (m.groupValues[1].startsWith("data:")) m.value else "URI=\"${path(join(base, m.groupValues[1]))}\"" }
        else -> l } }
    private fun join(b: String, u: String) = okhttp3.HttpUrl.run { b.toHttpUrlOrNull()?.resolve(u)?.toString() } ?: u
    private fun page(o: OutputStream, t: String, body: Boolean) { val b = t.toByteArray(); answer(o, 200, b.size.toLong(), HLS, flush = false); if (body) o.write(b); o.flush() }
    private fun answer(o: OutputStream, code: Int, len: Long, kind: String = "text/plain", more: List<String> = emptyList(), flush: Boolean = true) {
        val s = StringBuilder("HTTP/1.1 $code X\r\nContent-Type: $kind\r\n"); if (len >= 0 && code != 204) s.append("Content-Length: $len\r\n"); more.forEach { s.append(it).append("\r\n") }
        s.append("Access-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, HEAD, OPTIONS\r\nAccess-Control-Allow-Headers: *, Range, Content-Type\r\nAccess-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\nAccess-Control-Allow-Private-Network: true\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
        o.write(s.toString().toByteArray()); if (flush) o.flush() }
    private fun line(i: InputStream): String { val b = StringBuilder(); while (b.length < 8192) { val c = i.read(); if (c < 0 || c == 10) break; if (c != 13) b.append(c.toChar()) }; return b.toString() }
    companion object { const val HLS = "application/x-mpegurl"; private val PORTS = listOf(8744, 8745, 8746); internal const val SYNC = 0x47.toByte() }
}

/** Lee paquetes MPEG-TS enteros y se recoloca si se pierde el paso. */
class Packets(private val i: InputStream) { fun next(b: ByteArray): Boolean {
    var c = i.read(); var lost = 0; while (c != 0x47) { if (c < 0 || ++lost > 2_000_000) return false; c = i.read() }
    b[0] = 0x47; var n = 1; while (n < 188) { val k = i.read(b, n, 188 - n); if (k < 0) return false; n += k }; return true } }

/** Deja pasar el vídeo y una sola pista de sonido: la del idioma elegido y, dentro de él, la que mejor se lleva con un Chromecast. */
class TsPick(private val lang: String) {
    var video = -1; private set; var audio = -1; private set; var type = 0; private set
    /** Sonido que el receptor quizá no sepa reproducir; vacío si no hay duda. */
    var codec = ""; private set
    var pat: ByteArray? = null; private set; var map: ByteArray? = null; private set
    private var pmt = -1; private var pcr = -1; private var sec: ByteArrayOutputStream? = null; private var need = 0; private var cc = 0; private var seen = 0; private var last: ByteArray? = null
    /** 0, se tira; 1, se copia; 2, en su lugar va [map]. */
    fun put(b: ByteArray): Int {
        val pid = (b[1].toInt() and 31 shl 8) or (b[2].toInt() and 255); val start = b[1].toInt() and 0x40 != 0; val at = body(b)
        if (pid == 0) { if (start && at < 188) { val s = at + 1 + (b[at].toInt() and 255); if (s + 12 < 188 && b[s].toInt() == 0) { var k = s + 8; val end = minOf(188, s + 3 + len(b, s) - 4); while (k + 4 <= end) { if (u16(b, k) != 0) { pmt = u16(b, k + 2) and 0x1FFF; break }; k += 4 } } }; pat = b.copyOf(); return 1 }
        if (pid == pmt) { if (at >= 188) return 0
            if (start) { val s = at + 1 + (b[at].toInt() and 255); if (s + 3 >= 188) return 0; need = 3 + len(b, s); sec = ByteArrayOutputStream().apply { write(b, s, 188 - s) } } else sec?.write(b, at, 188 - at)
            val s = sec ?: return 0; if (s.size() < need) return 0; sec = null; val t = s.toByteArray().copyOf(need); if (t[0].toInt() != 2) return 0
            if (!t.contentEquals(last)) { last = t; read(t) }; map?.let { it[3] = (0x10 or (cc++ and 15)).toByte() }; return 2 }
        if (map == null) return if (++seen > 4000) 1 else 0
        return if (pid == video || pid == audio || pid == pcr) 1 else 0
    }
    private class Es(val type: Int, val pid: Int, val raw: ByteArray, val lang: String, val tag: Set<Int>) {
        val rank get() = when { type == 0x0F -> 0; type == 0x03 || type == 0x04 -> 1; type == 0x11 -> 2; type == 0x81 || 0x6A in tag -> 3; type == 0x87 || 0x7A in tag -> 4; type == 0x82 || type == 0x85 || type == 0x8A || 0x7B in tag -> 5; else -> 99 } }
    private fun read(t: ByteArray) {
        pcr = u16(t, 8) and 0x1FFF; val il = u16(t, 10) and 0xFFF; var k = 12 + il; val all = ArrayList<Es>()
        while (k + 5 <= need - 4) { val n = u16(t, k + 3) and 0xFFF; val end = minOf(k + 5 + n, need - 4); var d = k + 5; var l = ""; val tags = HashSet<Int>()
            while (d + 2 <= end) { val g = t[d].toInt() and 255; val z = t[d + 1].toInt() and 255; tags += g; if (g == 0x0A && z >= 3 && d + 5 <= end) l = String(t, d + 2, 3, Charsets.ISO_8859_1); d += 2 + z }
            all += Es(t[k].toInt() and 255, u16(t, k + 1) and 0x1FFF, t.copyOfRange(k, end), l, tags); k += 5 + n }
        val v = all.firstOrNull { it.type in VIDEO }; val snd = all.filter { it.rank < 99 }; val want = langName(lang).takeIf { lang.isNotEmpty() }
        val a = (snd.filter { want != null && langName(it.lang) == want }.ifEmpty { snd.filter { it.lang == snd.first().lang } }).minByOrNull { it.rank }
        video = v?.pid ?: -1; type = v?.type ?: 0; audio = a?.pid ?: -1; codec = when (a?.rank) { 1 -> if (a.type == 0x04 || a.type == 0x03) "MPEG" else ""; 3 -> "Dolby Digital"; 4 -> "Dolby Digital+"; 5 -> "DTS"; else -> "" }
        val es = listOfNotNull(v, a).fold(ByteArray(0)) { x, e -> x + e.raw }; val n = 9 + es.size + 4; if (n + 3 > 183) return
        val o = ByteArray(188) { -1 }; o[0] = 0x47; o[1] = (0x40 or (pmt shr 8)).toByte(); o[2] = pmt.toByte(); o[3] = 0x10; o[4] = 0
        t.copyInto(o, 5, 0, 12); o[6] = (0xB0 or (n shr 8)).toByte(); o[7] = n.toByte(); o[15] = 0xF0.toByte(); o[16] = 0; es.copyInto(o, 17)
        var c = -1; for (x in 5 until 17 + es.size) { c = c xor (o[x].toInt() shl 24); repeat(8) { c = if (c < 0) (c shl 1) xor 0x04C11DB7 else c shl 1 } }
        for (x in 0..3) o[17 + es.size + x] = (c ushr (24 - 8 * x)).toByte(); map = o
    }
    companion object {
        private val VIDEO = setOf(0x01, 0x02, 0x10, 0x1B, 0x24)
        internal fun u16(b: ByteArray, o: Int) = (b[o].toInt() and 255 shl 8) or (b[o + 1].toInt() and 255)
        private fun len(b: ByteArray, s: Int) = u16(b, s + 1) and 0xFFF
        /** Dónde empieza el contenido del paquete; 188 si no lleva. */
        internal fun body(b: ByteArray): Int { val f = b[3].toInt() shr 4 and 3; return if (f and 1 == 0) 188 else if (f and 2 != 0) minOf(188, 5 + (b[4].toInt() and 255)) else 4 }
    }
}

/**
 * Trocea un MPEG-TS continuo en una lista HLS. En directo guarda el último medio minuto y se reconecta si el servidor corta;
 * con un archivo ya terminado se adelanta solo unos trozos a lo que se está viendo.
 */
class Cutter(root: File, private val live: Boolean, lang: String, at: Long, dur: Long, private val sound: (String) -> Unit, private val get: (String?) -> Response) {
    private class Piece(val n: Int, val sec: Double)
    private val dir = File(root, java.lang.Long.toString(System.nanoTime(), 36)); private val lock = Object(); private val all = ArrayList<Piece>(); private val pick = TsPick(lang)
    private var made = 0; private var asked = 0; private var over = false; private var longest = TARGET; @Volatile private var closed = false; private var res: Response? = null
    @Volatile var error: String? = null; private set
    /** Punto del archivo donde empieza de verdad, en milisegundos. */
    @Volatile var base = 0L; private set
    private val want = at; private val total = dur
    init { root.listFiles()?.forEach { it.deleteRecursively() } }
    fun start() { dir.mkdirs(); thread(name = "trozos", isDaemon = true) { try { run() } catch (e: Exception) { if (!closed) { error = (e as? CastError)?.message ?: error ?: "La emisión se ha interrumpido"; if (e !is IOException) Log.add("Chromecast", e) } }; synchronized(lock) { over = true; lock.notifyAll() }; if (closed) dir.deleteRecursively() } }
    fun close() { closed = true; synchronized(lock) { lock.notifyAll() }; thread(isDaemon = true) { runCatching { res?.close() }; dir.deleteRecursively() } }
    /** Espera a tener lo justo para empezar sin parones. */
    fun ready(ms: Long): Boolean { val end = System.currentTimeMillis() + ms; synchronized(lock) { while (!closed) { if (all.size >= 3 && all.sumOf { it.sec } >= 7 || over && all.isNotEmpty()) return true; val w = end - System.currentTimeMillis(); if (over || w <= 0) return all.isNotEmpty(); lock.wait(w) } }; return false }
    fun playlist() = synchronized(lock) { buildString {
        append("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:$longest\n#EXT-X-MEDIA-SEQUENCE:${all.firstOrNull()?.n ?: 0}\n"); if (!live) append("#EXT-X-PLAYLIST-TYPE:EVENT\n#EXT-X-START:TIME-OFFSET=0\n")
        for (p in all) append("#EXTINF:${"%.3f".format(java.util.Locale.ROOT, p.sec)},\n${p.n}.ts\n")
        if (over) append("#EXT-X-ENDLIST\n") } }
    fun piece(n: Int): File? { synchronized(lock) { if (n > asked) { asked = n; lock.notifyAll() } }; return File(dir, "$n.ts").takeIf { it.exists() } }

    private fun run() {
        var fails = 0; var size = 0L
        while (!closed) {
            val got = try {
                val r = if (live) get(null) else {
                    if (want > 0 && total > 0) { size = get("bytes=0-").use { len(it) }; if (size > 0) { val o = (size.toDouble() * want / total).toLong().coerceIn(0, size - 1) / 188 * 188; get("bytes=$o-").also { if (it.code == 206) base = want } } else get("bytes=0-") } else get("bytes=0-") }
                res = r; if (closed) { r.close(); return }; r.use { read(Packets(it.body.byteStream().buffered(131072))) }
            } catch (e: IOException) { if (closed) return; if (!live || all.isEmpty() && fails > 1) throw e; if (e is CastError) error = e.message; 0 }
            if (!live || closed) return
            // El servidor ha cortado: se vuelve a abrir y lo nuevo sigue a continuación.
            if (got > 2) fails = 0; if (++fails > 5) throw CastError(error ?: "La emisión se ha interrumpido"); Thread.sleep(300L * fails * fails)
        }
    }
    private fun len(r: Response) = r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: 0L

    private var out: java.io.BufferedOutputStream? = null; private var first = 0L; private var top = 0L
    /** Lo que se suma a las marcas de tiempo. Tras un corte el proveedor empieza a contar de nuevo, y un receptor se queda parado con esos saltos aunque se le avise: aquí se cosen. */
    private var shift = 0L; private var edge = -1L
    private fun begin(pts: Long) { first = pts; top = pts; out = File(dir, "$made.ts").outputStream().buffered(65536).also { o -> pick.pat?.let(o::write); pick.map?.let(o::write) } }
    private fun end(pts: Long?) { val o = out ?: return; out = null; o.close(); val stop = pts ?: (top + 3600); edge = stop; val d = (stop - first) / 90_000.0; if (d < .1) { File(dir, "$made.ts").delete(); return }
        synchronized(lock) { all += Piece(made++, d); longest = maxOf(longest, Math.ceil(d).toInt())
            if (live) while (all.size > KEEP) { val x = all.removeAt(0); File(dir, "${x.n - 6}.ts").delete() } else File(dir, "${asked - 12}.ts").delete()
            lock.notifyAll(); if (!live) while (!closed && made - asked > AHEAD) lock.wait() } }
    /** Un fotograma o un tramo de sonido, hasta que llega entero. Si el servidor corta a medias se tira: al decodificar un pedazo, el receptor se para. */
    private class Pes { val b = ByteArrayOutputStream(); var pts = -1L; var ok = false }
    private fun flush(p: Pes, clock: Boolean) { if (p.ok && p.b.size() > 0) { out?.let { p.b.writeTo(it) }; if (clock && p.pts > top) top = p.pts }; p.b.reset(); p.ok = false }
    private var echo: Tone? = null; private var glue = false
    /** Tras un corte falta un poco de sonido. Sin él, el receptor pega lo siguiente y se adelanta a la imagen, cada vez más: el hueco se llena repitiendo el último instante. */
    private fun fill(to: Long) { glue = false; val e = echo ?: return; val o = out ?: return; val n = Math.round((to - e.end) / e.long.toDouble()).toInt(); if (n in 1..250) o.write(e.pes(e.end, n, pick.audio)) }
    /** Devuelve cuántos trozos han salido de esta conexión. */
    private fun read(pk: Packets): Int {
        val b = ByteArray(188); val from = made; var told = false; var fresh = true; val img = Pes(); val snd = Pes()
        while (!closed && pk.next(b)) {
            val k = pick.put(b); if (k == 0) continue; if (k == 2) { out?.write(pick.map!!); if (!told && pick.codec.isNotEmpty()) { told = true; sound(pick.codec) }; continue }
            val pid = (b[1].toInt() and 31 shl 8) or (b[2].toInt() and 255); val clock = if (pick.video >= 0) pick.video else pick.audio; val at = TsPick.body(b); val begins = b[1].toInt() and 0x40 != 0; val raw = if (begins) pts(b, at) else -1
            if (pid == clock) {
                if (begins) flush(img, true)
                if (raw >= 0) { val o = out; if (o != null && (raw + shift < first - 180_000 || raw + shift > top + 900_000)) { end(null); fresh = true }
                    if (fresh && (pick.video < 0 || opens(b, at))) { fresh = false; shift = if (edge < 0) 0 else edge - raw; glue = edge >= 0 }
                    val pts = raw + shift; val d = (pts - first) / 90_000.0
                    val open = out; if (open == null) { if (pick.video < 0 || opens(b, at)) begin(pts) } else if (d >= (if (made < 2) 2 else TARGET) && (pick.video < 0 || opens(b, at)) || d > 14) { end(pts); if (!closed) begin(pts) }
                    img.pts = pts }
                if (begins) img.ok = out != null; if (!img.ok) continue; if (shift != 0L) move(b, at, raw >= 0); img.b.write(b)
            } else if (pid == pick.audio) {
                // El sonido de antes de un salto no vale después.
                if (begins) { if (snd.ok && snd.pts >= 0) Tone.of(snd.b.toByteArray(), snd.pts)?.let { echo = it }; flush(snd, false); snd.ok = out != null && (raw < 0 || raw + shift in top - 450_000..top + 450_000); snd.pts = if (raw < 0) -1 else raw + shift; if (glue && snd.ok && raw >= 0) { if (raw + shift < (echo?.run { end - long } ?: 0)) snd.ok = false else fill(raw + shift) } }
                if (!snd.ok) continue; if (shift != 0L) move(b, at, raw >= 0); snd.b.write(b)
            } else { if (shift != 0L && pid != 0) move(b, at, false); out?.write(b) }
        }
        if (!live) { flush(img, true); flush(snd, false) }; end(null); return made - from
    }
    private fun pts(b: ByteArray, o: Int): Long = if (o + 14 > 188 || b[o].toInt() != 0 || b[o + 1].toInt() != 0 || b[o + 2].toInt() != 1 || b[o + 7].toInt() and 0x80 == 0) -1 else time(b, o + 9)
    private fun time(b: ByteArray, o: Int): Long { fun v(k: Int) = b[o + k].toLong() and 255
        return (v(0) and 14 shl 29) or (v(1) shl 22) or (v(2) and 254 shl 14) or (v(3) shl 7) or (v(4) shr 1) }
    private fun move(b: ByteArray, at: Int, head: Boolean) {
        if (b[3].toInt() and 0x20 != 0 && b[4].toInt() and 255 >= 7 && b[5].toInt() and 0x10 != 0) { fun v(k: Int) = b[k].toLong() and 255
            val p = ((v(6) shl 25) or (v(7) shl 17) or (v(8) shl 9) or (v(9) shl 1) or (v(10) shr 7)) + shift and MASK; b[6] = (p shr 25).toByte(); b[7] = (p shr 17).toByte(); b[8] = (p shr 9).toByte(); b[9] = (p shr 1).toByte(); b[10] = ((p and 1 shl 7).toInt() or (b[10].toInt() and 127)).toByte() }
        if (!head) return; stamp(b, at + 9, pts(b, at) + shift); if (b[at + 7].toInt() and 0x40 != 0 && at + 19 <= 188) { stamp(b, at + 14, time(b, at + 14) + shift) }
    }
    private fun stamp(b: ByteArray, o: Int, t0: Long) { val t = t0 and MASK; b[o] = ((b[o].toInt() and 0xF0) or (t shr 29 and 14).toInt() or 1).toByte(); b[o + 1] = (t shr 22).toByte(); b[o + 2] = ((t shr 14 and 254) or 1).toByte(); b[o + 3] = (t shr 7).toByte(); b[o + 4] = ((t shl 1 and 254) or 1).toByte() }
    /** Aquí se puede empezar a decodificar: lo dice el paquete o empieza una imagen completa. */
    private fun opens(b: ByteArray, at: Int): Boolean {
        if (b[3].toInt() and 0x20 != 0 && b[4].toInt() != 0 && b[5].toInt() and 0x40 != 0) return true
        var i = at + 9 + (b[at + 8].toInt() and 255); while (i + 4 < 188) { if (b[i].toInt() == 0 && b[i + 1].toInt() == 0 && b[i + 2].toInt() == 1) { val n = b[i + 3].toInt() and 255
            when (pick.type) { 0x1B -> if (n and 31 == 5 || n and 31 == 7) return true; 0x24 -> if ((n shr 1 and 63) in 16..21 || (n shr 1 and 63) in 32..33) return true; else -> if (n == 0xB3 || n == 0xB0) return true }; i += 3 }; i++ }
        return false }
    private companion object { const val TARGET = 3; const val KEEP = 10; const val AHEAD = 10; const val MASK = 0x1FFFFFFFFL }
}

/** Una trama de sonido suelta, sacada del último paquete que llegó entero. [long] es lo que dura y [end], cuándo acaba el sonido, en marcas de 90 kHz. */
class Tone(private val frame: ByteArray, val long: Long, val end: Long) {
    /** [n] repeticiones seguidas a partir de [at], ya en paquetes MPEG-TS. */
    fun pes(at: Long, n: Int, pid: Int): ByteArray { val len = 8 + frame.size * n; val h = byteArrayOf(0, 0, 1, 0xC0.toByte(), 0, 0, 0x80.toByte(), 0x80.toByte(), 5, 0x21, 0, 1, 0, 1); if (len < 65536) { h[4] = (len shr 8).toByte(); h[5] = len.toByte() }
        h[9] = (0x21 or (at shr 29 and 14).toInt()).toByte(); h[10] = (at shr 22).toByte(); h[11] = ((at shr 14 and 254) or 1).toByte(); h[12] = (at shr 7).toByte(); h[13] = ((at shl 1 and 254) or 1).toByte()
        val d = h + ByteArray(frame.size * n) { frame[it % frame.size] }; val o = ByteArrayOutputStream(); var k = 0; var cc = 0
        while (k < d.size) { val t = minOf(184, d.size - k); val pad = 184 - t; o.write(0x47); o.write((if (k == 0) 0x40 else 0) or (pid shr 8)); o.write(pid); o.write((if (pad > 0) 0x30 else 0x10) or (cc++ and 15))
            if (pad > 0) { o.write(pad - 1); if (pad > 1) { o.write(0); repeat(pad - 2) { o.write(0xFF) } } }; o.write(d, k, t); k += t }
        return o.toByteArray() }
    companion object {
        private val RATE = intArrayOf(96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000, 7350)
        /** [ts] son los paquetes de un tramo entero. Nulo si no se reconoce el formato. */
        fun of(ts: ByteArray, pts: Long): Tone? { val o = ByteArrayOutputStream(); val b = ByteArray(188); for (k in ts.indices step 188) { ts.copyInto(b, 0, k, k + 188); var at = TsPick.body(b); if (k == 0) at += 9 + (b.getOrElse(at + 8) { 0 }.toInt() and 255); if (at < 188) o.write(b, at, 188 - at) }
            val d = o.toByteArray(); if (d.size < 16) return null; fun v(k: Int) = d[k].toInt() and 255
            val aac = v(0) == 0xFF && v(1) and 0xF6 == 0xF0; val mpeg = v(0) == 0xFF && v(1) and 0xE0 == 0xE0 && !aac; val ac3 = v(0) == 0x0B && v(1) == 0x77 && v(5) shr 3 <= 10; if (!aac && !mpeg && !ac3) return null
            val rate = if (aac) RATE.getOrNull(v(2) shr 2 and 15) ?: return null else if (ac3) intArrayOf(48000, 44100, 32000).getOrNull(v(4) shr 6) ?: return null else (intArrayOf(44100, 48000, 32000).getOrNull(v(2) shr 2 and 3) ?: return null) shr (if (v(1) shr 3 and 3 == 3) 0 else 1)
            val size = (if (aac) 1024 else if (ac3) 1536 else 1152) * 90_000L / rate; var k = 0; var n = 0; var last = 0 to 0
            while (k + 7 <= d.size) { val z = if (aac) (v(k + 3) and 3 shl 11) or (v(k + 4) shl 3) or (v(k + 5) shr 5) else (k + 24 until d.size - 5).firstOrNull { v(it) == v(0) && v(it + 1) == v(1) && if (ac3) v(it + 4) == v(4) && v(it + 5) == v(5) else v(it + 2) and 0xFC == v(2) and 0xFC }?.minus(k) ?: (d.size - k); if (z < 8 || k + z > d.size) break; last = k to k + z; k += z; n++ }
            return if (n == 0) null else Tone(d.copyOfRange(last.first, last.second), size, pts + n * size) }
    }
}
