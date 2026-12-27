package es.macxado.viniptv.data

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class DlState { QUEUED, PAUSED, DONE, ERROR }

/** Una película o un episodio guardado en este dispositivo, o de camino. */
@Immutable @Serializable
data class Download(
    val list: String, val vid: String, val kind: String, val it: VodItem,
    /** Episodio: temporada, número y título. */
    val s: Int = 0, val e: Int = 0, val n: String = "", val plot: String = "", val dur: Long = 0, val y: String = "", val genre: String = "",
    /** De dónde sale: «movie/123.mkv» en un panel Xtream, sin usuario ni contraseña; la dirección entera en una M3U. */
    val from: String = "", val ua: String = "", val ck: String = "",
    val file: String = "", val pic: String = "", val size: Long = 0, val got: Long = 0, /** Trozos ya guardados, si es HLS */ val seg: Int = 0,
    val state: DlState = DlState.QUEUED, val err: String = "", val at: Long = 0,
    /** Punto de reproducción, para cuando su lista ya no está en el dispositivo. */
    val pos: Long = 0,
) {
    /** Una película y un episodio pueden llevar el mismo número. */
    val id get() = "$list/$kind/$vid"
    val title get() = titleOf(it.n)
    val done get() = state == DlState.DONE
}
/** Cómo va la descarga en marcha. */
@Immutable data class DlRun(val id: String, val got: Long, val size: Long, val speed: Long = 0) {
    val part get() = if (size > 0) (got.toFloat() / size).coerceIn(0f, 1f) else 0f
    val left get() = if (size > 0 && speed > 0) (size - got).coerceAtLeast(0) * 1000 / speed else 0
}
fun bytes(n: Long): String { val u = if (n >= 1_000_000_000) "GB" else if (n >= 1_000_000) "MB" else "kB"; val v = n / when (u) { "GB" -> 1e9; "MB" -> 1e6; else -> 1e3 }; return String.format(java.util.Locale.GERMANY, if (u == "GB" && v < 100) "%.1f" else "%.0f", v) + "\u00a0$u" }

/**
 * Descargas para ver sin conexión. Van de una en una, se retoman donde quedaron y, si la cuenta admite una sola conexión, ceden el paso a la
 * reproducción. Los archivos quedan en la carpeta privada de la app; el nombre no lleva nada de la cuenta.
 */
class Downloads(private val host: Host, private val store: Store, private val src: Source, client: OkHttpClient, private val scope: CoroutineScope, private val dir: File) {
    private val http = client.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    /** Por dónde va cada lista; nulo si va por la conexión normal. */
    var route: (String) -> OkHttpClient? = { null }
    private fun web(d: Download) = route(d.list)?.newBuilder()?.connectTimeout(20, TimeUnit.SECONDS)?.readTimeout(30, TimeUnit.SECONDS)?.build() ?: http
    private val ser = ListSerializer(Download.serializer())
    var all by mutableStateOf(emptyList<Download>()); private set
    var run by mutableStateOf<DlRun?>(null); private set
    /** Por qué espera la cola; vacío si no espera. */
    var waiting by mutableStateOf(""); private set
    /** Se avisa al terminar cada una. */
    var onDone: (Download) -> Unit = {}
    private var job: Job? = null; private var ending: Job? = null; private var held = false
    /** Señal de parada de cada descarga. Interrumpir el hilo no basta: si coincide con la conexión, el aviso se pierde y seguiría hasta el final. */
    private class Turn { @Volatile var off = false; @Volatile var call: Call? = null; fun check() { if (off || Thread.interrupted()) throw InterruptedIOException() } }
    @Volatile private var turn = Turn(); private val mine = java.lang.ThreadLocal<Turn>(); private fun check() { mine.get()?.check() }

    init {
        val l = store.load("descargas", ser)
        if (l != null) { all = l.filter { !it.done || File(dir, it.file).exists() }; if (all.size != l.size) keep(); val mine = all.flatMapTo(HashSet()) { listOf(it.file, it.file + PART, it.pic) }
            scope.launch(Dispatchers.IO) { dir.listFiles()?.forEach { if (it.name !in mine) it.delete() } } }
        store.renamed = { a, b -> if (all.any { it.list == a }) { all = all.map { if (it.list == a) it.copy(list = b) else it }; keep() } }
    }
    private fun keep() = store.save("descargas", ser, all)
    private fun put(d: Download) { if (all.none { it.id == d.id }) return; all = all.map { if (it.id == d.id) d else it }; keep() }

    /** Para las capturas: lo que se ve, sin nada en marcha. */
    internal fun fake(l: List<Download>, r: DlRun?) { job?.cancel(); job = scope.launch { kotlinx.coroutines.awaitCancellation() }; all = l; run = r }

    /* ---- Consulta ---- */
    fun of(list: String?, kind: String, vid: String) = all.firstOrNull { it.vid == vid && it.kind == kind && it.list == list }
    /** Ruta del vídeo, si ya está entero. */
    fun path(d: Download?) = d?.takeIf { it.done }?.let { File(dir, it.file) }?.takeIf { it.exists() }?.path
    /** El título con su carátula guardada, para verla sin conexión. */
    fun item(d: Download) = if (d.pic.isEmpty()) d.it else d.it.copy(l = File(dir, d.pic).path)
    /** Episodios de una serie, en orden. */
    fun episodes(list: String?, id: String) = all.filter { it.list == list && it.kind == SERIES && it.it.id == id }.sortedWith(compareBy({ if (it.s == 0) 999 else it.s }, { it.e }))
    /** Ficha hecha con lo que hay en el dispositivo, para cuando no hay conexión. */
    fun detail(list: String?, kind: String, id: String): Detail? {
        if (kind == MOVIE) return of(list, MOVIE, id)?.takeIf { it.done }?.let { Detail(it.plot, it.genre, y = it.y, dur = it.dur, l = item(it).l) }
        val l = episodes(list, id).filter { it.done }; if (l.isEmpty()) return null
        return Detail(y = l[0].y, genre = l[0].genre, l = item(l[0]).l, seasons = l.groupBy { it.s }.map { (s, e) -> Season(s, e.map(::episode)) })
    }
    fun episode(d: Download) = Episode(d.vid, d.s, d.e, d.n, File(dir, d.file).path, d.plot, "", d.dur, d.ua)
    val used get() = all.sumOf { if (it.done) it.size else it.got }
    val free get() = generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: 0
    /** Queda algo por bajar que no está en pausa. */
    val pending get() = all.any { it.state == DlState.QUEUED }
    /** Espera a una red Wi-Fi: puede tardar horas. */
    val stuck get() = waiting == NOWIFI

    /* ---- Órdenes ---- */
    /** Añade a la cola lo que aún no esté. Devuelve cuántas entran. */
    fun add(l: List<Download>): Int {
        val known = all.mapTo(HashSet()) { it.id }; val now = System.currentTimeMillis()
        val n = l.filter { known.add(it.id) }.map { d -> val f = name(d); d.copy(it = d.it.copy(eps = emptyList()), file = f, at = now, state = DlState.QUEUED) }
        val again = l.mapNotNull { d -> of(d.list, d.kind, d.vid)?.takeIf { it.state == DlState.PAUSED || it.state == DlState.ERROR } }.map { it.id }.toSet()
        all = all.map { if (it.id in again) it.copy(state = DlState.QUEUED, err = "") else it } + n; if (n.isNotEmpty() || again.isNotEmpty()) keep(); start(); return n.size + again.size
    }
    fun pause(ids: Collection<String>) { all = all.map { if (it.id in ids && it.state == DlState.QUEUED) it.copy(state = DlState.PAUSED) else it }; keep(); if (run?.id in ids) cut() }
    fun resume(ids: Collection<String>) { all = all.map { if (it.id in ids && (it.state == DlState.PAUSED || it.state == DlState.ERROR)) it.copy(state = DlState.QUEUED, err = "") else it }; keep(); start() }
    /** Las quita y borra sus archivos del dispositivo. */
    fun remove(ids: Collection<String>) {
        val gone = all.filter { it.id in ids }; if (gone.isEmpty()) return; all = all.filter { it.id !in ids }; keep(); val on = run?.id in ids; if (on) cut()
        val pics = all.mapTo(HashSet(), ::pic); val files = gone.flatMap { listOf(it.file, it.file + PART) + listOf(pic(it)).filter { p -> p !in pics } }.map { File(dir, it) }
        // La descarga cortada aún puede crear el archivo: se espera a que termine. El reproductor también puede tardar un momento en soltarlo.
        val old = ending; scope.launch(Dispatchers.IO) { files.forEach { it.delete() }; old?.join()
            // Si mientras tanto se ha vuelto a añadir, sus archivos ya son de la nueva.
            fun left() = all.flatMapTo(HashSet()) { listOf(it.file, it.file + PART, pic(it)) }.let { now -> files.filter { it.name !in now && it.exists() } }
            repeat(8) { left().forEach { it.delete() }; if (left().isEmpty()) return@launch; delay(500) }; Log.add("No se pudo borrar una descarga") }
    }
    /** La red ha vuelto: se reintenta lo que se quedó sin conexión. */
    fun online() { val l = all.filter { it.state == DlState.ERROR && it.err == CUT }.map { it.id }; if (l.isNotEmpty()) resume(l) else if (pending && run == null && !held) { job?.cancel(); job = null; start() } }
    /** Recuerda por dónde iba, si su lista ya no está. */
    fun mark(d: Download, pos: Long) = put(d.copy(pos = pos))

    /** Hay algo reproduciéndose del proveedor. Devuelve si había una descarga ocupando la única conexión. */
    fun hold(on: Boolean): Boolean { if (held == on) return false; held = on; if (!on) { start(); return false }; val d = run?.let { r -> all.firstOrNull { it.id == r.id } }; if (d == null || spare(d)) return false; cut(); return true }
    /** La cuenta admite ver y descargar a la vez. Si no se sabe, se supone que no. */
    private fun spare(d: Download) = (store.playlist(d.list)?.info?.max ?: 1) > 1

    /* ---- Cola ---- */
    private fun cut() { job?.let { ending = it; it.cancel() }; job = null; run = null; val t = turn; turn = Turn(); t.off = true; scope.launch(Dispatchers.IO) { t.call?.cancel() }; if (pending) start(1500) }
    fun start(after: Long = 0) { if (job?.isActive == true || !pending) return
        job = scope.launch {
            delay(after); var fails = 0; var last = ""
            while (true) {
                val d = all.firstOrNull { it.state == DlState.QUEUED } ?: break; if (d.id != last) { last = d.id; fails = 0 }
                val why = if (held && !spare(d)) "En espera: continuará al terminar la reproducción" else if (store.settings.dlWifi && host.metered) NOWIFI else ""
                if (why.isNotEmpty()) { waiting = why; run = null; delay(2000); continue }
                waiting = ""; run = DlRun(d.id, d.got, d.size); val was = d.got
                Log.note("Descarga: " + (if (d.got > 0) "sigue por el MB ${d.got / 1_048_576}" else "empieza") + (if (fails > 0) ", intento ${fails + 1}" else "") + ", ${all.count { it.state == DlState.QUEUED }} en cola")
                try { val x = fetch(d, fails); Log.note("Descarga terminada, ${x.size / 1_048_576} MB"); run = null; put(x.copy(state = DlState.DONE, err = "")); fails = 0; onDone(x) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    ensureActive(); val now = all.firstOrNull { it.id == d.id } ?: continue; run = null; Log.add("Descarga", e)
                    if (now.got > was + 2_000_000) fails = 0                                  // avanzaba: el corte no cuenta
                    val stop = e as? Final; if (stop != null || ++fails > 6) { put(now.copy(state = DlState.ERROR, err = stop?.message ?: (e as? Told)?.message ?: CUT)); continue }
                    waiting = "Sin respuesta del servidor. Reintentando…"; delay(minOf(60_000L, 2000L shl fails)); waiting = ""
                }
            }
            waiting = ""; run = null
        }
    }
    /** Motivo que se puede enseñar. [Final] no se arregla insistiendo. */
    private open class Told(m: String) : IOException(m)
    private class Final(m: String) : Told(m)

    private fun name(d: Download): String { val ext = d.from.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) && it != "m3u8" } ?: "mp4"
        return "%08x-%s.%s".format(d.id.hashCode(), d.vid.filter { it.isLetterOrDigit() }.take(40), ext) }
    private fun url(d: Download, n: Int): Pair<String, String> { if (d.from.startsWith("http", true)) return d.from to d.ua.ifEmpty { src.ua(store.playlist(d.list)) }
        val p = store.playlist(d.list) ?: throw Final("La lista de esta descarga ya no está en el dispositivo"); return src.fileUrl(p, d.from, n) to d.ua.ifEmpty { src.ua(p) } }

    private fun ask(u: String, d: Download, ua: String, from: Long = 0): Response {
        val q = try { Request.Builder().url(u).header("User-Agent", ua).header("Accept-Encoding", "identity").apply { if (d.ck.isNotEmpty()) header("Cookie", d.ck); if (from > 0) header("Range", "bytes=$from-") }.build() } catch (e: IllegalArgumentException) { throw Final("La dirección del vídeo no es válida") }
        val c = web(d).newCall(q); mine.get()?.call = c; check(); val r = c.execute(); if (r.isSuccessful || r.code == 416) return r; r.close()
        throw when (r.code) { 404, 410 -> Final("El servidor no encuentra este vídeo"); 401, 403 -> Told("El servidor rechaza la descarga (HTTP ${r.code})"); else -> Told("El servidor respondió HTTP ${r.code}") }
    }
    private suspend fun fetch(d0: Download, n: Int): Download { val t = turn; return runInterruptible(Dispatchers.IO) { mine.set(t); try { bring(d0, n) } finally { mine.remove() } } }
    private fun bring(d0: Download, n: Int): Download {
        dir.mkdirs(); val (u, ua) = url(d0, n); val d = picture(d0, ua); val f = File(dir, d.file + PART)
        if (d.seg > 0 || ".m3u8" in u) return hls(d, u, ua, f)
        var at = f.length(); var r = ask(u, d, ua, at)
        if (r.code == 416) { r.close(); if (d.size in 1..at) return finish(d, f, at); f.delete(); at = 0; r = ask(u, d, ua) }
        r.use {
            val whole = r.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
            // Si el servidor no sabe continuar, o el archivo ya no es el mismo, se empieza de nuevo.
            val fresh = at == 0L || r.code != 206 || d.size > 0 && whole != null && whole != d.size
            if (fresh && r.code == 206 && at > 0) { r.close(); f.delete(); throw Told("El archivo ha cambiado en el servidor") }
            if (fresh) at = 0; val size = whole ?: r.body.contentLength().let { if (it > 0) it + at else 0 }; room(size - at)
            val s = r.body.byteStream().buffered(1 shl 17)
            if (fresh) { s.mark(1024); val head = ByteArray(512); var k = 0; while (k < head.size) { val c = s.read(head, k, head.size - k); if (c < 0) break; k += c }; s.reset(); val t = String(head, 0, k, Charsets.ISO_8859_1).trimStart('\u00EF', '\u00BB', '\u00BF', ' ', '\n', '\r')
                if (t.startsWith("#EXTM3U")) { r.close(); return hls(d, r.request.url.toString(), ua, f) }
                if (k == 0 || t.startsWith("<") || t.startsWith("{")) throw Told("El servidor no envía el vídeo") }
            val got = FileOutputStream(f, !fresh).use { o -> pump(d, s, o, at, size) }
            if (size in (got + 1)..Long.MAX_VALUE) throw Told(CUT)
            return finish(d, f, got)
        }
    }
    /** Copia y va contando. Lo lleva todo al hilo de la pantalla un par de veces por segundo. */
    private fun pump(d: Download, s: InputStream, o: FileOutputStream, at: Long, size: Long): Long {
        val b = ByteArray(1 shl 17); var got = at; var said = System.nanoTime(); var base = at; var speed = 0L; var saved = said
        while (true) { check(); val n = s.read(b); if (n < 0) break
            try { o.write(b, 0, n) } catch (e: IOException) { room(1); throw e }; got += n; val t = System.nanoTime(); val ms = (t - said) / 1_000_000
            if (ms >= 500) { val now = (got - base) * 1000 / ms; speed = if (speed == 0L) now else (speed * 4 + now) / 5; base = got; said = t; val keep = t - saved > 5_000_000_000; if (keep) saved = t; tell(d, got, size, speed, keep) } }
        tell(d, got, size, speed, true); return got
    }
    private fun tell(d: Download, got: Long, size: Long, speed: Long, keep: Boolean, seg: Int = d.seg, pic: String = d.pic) { scope.launch { if (run?.id != d.id) return@launch; run = DlRun(d.id, got, size, speed)
        if (keep) all.firstOrNull { it.id == d.id }?.let { put(it.copy(got = got, size = size, seg = seg, pic = pic)) } } }
    private fun finish(d: Download, f: File, got: Long): Download { check(); val to = File(dir, d.file); to.delete(); if (!f.renameTo(to)) throw Told("No se pudo guardar el archivo"); return d.copy(size = got, got = got) }
    /** Deja siempre medio giga libre: un dispositivo lleno deja de funcionar bien. */
    private fun room(need: Long) { val miss = need + SPARE - dir.usableSpace; if (need > 0 && miss > 0) throw Final("No hay espacio suficiente: faltan ${bytes(miss)}") }
    /** Archivo de la carátula, aunque aún no se haya guardado. Los episodios de una serie la comparten. */
    private fun pic(d: Download) = d.pic.ifEmpty { "%08x.img".format((d.list + d.it.id).hashCode()) }
    private fun picture(d: Download, ua: String): Download { if (d.pic.isNotEmpty() || !d.it.l.startsWith("http", true)) return d
        val n = pic(d); val f = File(dir, n)
        if (!f.exists()) try { ask(d.it.l, d, ua).use { r -> val b = r.body.byteStream().readNBytesUpTo(8_000_000); if (b.isEmpty()) return d; f.writeBytes(b) } } catch (e: InterruptedIOException) { throw e } catch (e: Exception) { return d }
        return d.copy(pic = n).also { x -> scope.launch { all.firstOrNull { it.id == d.id }?.let { put(it.copy(pic = n)) } } } }
    private fun InputStream.readNBytesUpTo(max: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); val b = ByteArray(16384); while (o.size() < max) { val n = read(b); if (n < 0) return o.toByteArray(); o.write(b, 0, n) }; return ByteArray(0) }

    /* ---- HLS: los trozos se unen en un solo archivo ---- */
    private class Piece(val u: String, val dur: Double, val key: String?, val iv: String?, val n: Long, val from: Long, val len: Long)
    private fun hls(d: Download, u0: String, ua: String, f: File): Download {
        fun text(u: String) = ask(u, d, ua).use { it.request.url.toString() to it.body.string() }
        fun attr(l: String, k: String) = Regex("(?:^|[:,])$k=(?:\"([^\"]*)\"|([^,]*))").find(l)?.let { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
        var (at, t) = text(u0); if ("#EXTM3U" !in t) throw Told("El servidor no envía el vídeo")
        if ("#EXT-X-STREAM-INF" in t) { val l = t.lines().map { it.trim() }; val best = l.indices.filter { l[it].startsWith("#EXT-X-STREAM-INF") }.maxByOrNull { attr(l[it], "BANDWIDTH")?.toLongOrNull() ?: 0 }!!
            val au = attr(l[best], "AUDIO"); if (au != null && l.any { it.startsWith("#EXT-X-MEDIA") && attr(it, "TYPE") == "AUDIO" && attr(it, "GROUP-ID") == au && attr(it, "URI") != null }) throw Final("Este formato no se puede descargar")
            text(join(at, l.drop(best + 1).first { it.isNotEmpty() && !it.startsWith("#") })).let { at = it.first; t = it.second } }
        if ("#EXT-X-ENDLIST" !in t) throw Final("Es una emisión en directo y no se puede descargar")
        val ps = ArrayList<Piece>(); var key: String? = null; var iv: String? = null; var dur = 0.0; var n = 0L; var from = 0L; var len = 0L; var next = 0L; var map = ""
        for (l in t.lineSequence().map { it.trim() }) when {
            l.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> n = l.substringAfter(':').trim().toLongOrNull() ?: 0
            l.startsWith("#EXTINF:") -> dur = l.substring(8).substringBefore(',').toDoubleOrNull() ?: 0.0
            l.startsWith("#EXT-X-BYTERANGE:") -> { val x = l.substringAfter(':').split('@'); len = x[0].trim().toLongOrNull() ?: 0; from = x.getOrNull(1)?.trim()?.toLongOrNull() ?: next; next = from + len }
            l.startsWith("#EXT-X-KEY:") -> when (attr(l, "METHOD")) { "NONE" -> key = null; "AES-128" -> { key = join(at, attr(l, "URI").orEmpty()); iv = attr(l, "IV") }; else -> throw Final("El vídeo está protegido y no se puede descargar") }
            l.startsWith("#EXT-X-MAP:") -> { val m = join(at, attr(l, "URI").orEmpty()); if (m != map) { map = m; val x = attr(l, "BYTERANGE")?.split('@'); ps += Piece(m, 0.0, null, null, 0, x?.getOrNull(1)?.toLongOrNull() ?: 0, x?.get(0)?.toLongOrNull() ?: 0) } }
            l.isNotEmpty() && !l.startsWith("#") -> { ps += Piece(join(at, l), dur, key, iv, n++, from, len); len = 0; from = 0 }
        }
        if (ps.isEmpty()) throw Final("El servidor no envía el vídeo")
        // Lo que quedó a medias de un trozo se descarta y se repite.
        var i = if (f.length() >= d.got) d.seg.coerceAtMost(ps.size) else 0; var got = if (i > 0) d.got else 0L
        val keys = HashMap<String, ByteArray>(); val all = ps.sumOf { it.dur }; var done = ps.take(i).sumOf { it.dur }; var speed = 0L
        java.io.RandomAccessFile(f, "rw").use { o -> o.setLength(got); o.seek(got)
            while (i < ps.size) { val p = ps[i]; val t0 = System.nanoTime(); check()
                val r = if (p.len > 0) web(d).newCall(Request.Builder().url(p.u).header("User-Agent", ua).header("Range", "bytes=${p.from}-${p.from + p.len - 1}").apply { if (d.ck.isNotEmpty()) header("Cookie", d.ck) }.build()).also { mine.get()?.call = it; check() }.execute() else ask(p.u, d, ua)
                var b = r.use { if (!it.isSuccessful) throw Told("El servidor respondió HTTP ${it.code}"); val want = it.body.contentLength(); val x = it.body.bytes(); if (want > 0 && x.size.toLong() != want) throw Told(CUT); if (p.len > 0 && it.code != 206) x.copyOfRange(p.from.toInt(), (p.from + p.len).toInt()) else x }
                if (p.key != null) { val k = keys.getOrPut(p.key) { ask(p.key, d, ua).use { it.body.bytes() } }; val v = p.iv?.removePrefix("0x")?.removePrefix("0X")?.padStart(32, '0')?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray() ?: java.nio.ByteBuffer.allocate(16).putLong(0).putLong(p.n).array()
                    b = Cipher.getInstance("AES/CBC/PKCS5Padding").run { init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), IvParameterSpec(v)); doFinal(b) } }
                room(b.size.toLong()); o.write(b); got += b.size; i++; done += p.dur; val ms = ((System.nanoTime() - t0) / 1_000_000).coerceAtLeast(1); speed = if (speed == 0L) b.size * 1000 / ms else (speed * 4 + b.size * 1000 / ms) / 5
                tell(d, got, if (done > 0 && all > 0) (got * all / done).toLong() else 0, speed, true, i) }
        }
        return finish(d, f, got)
    }
    private fun join(b: String, u: String) = okhttp3.HttpUrl.run { b.toHttpUrlOrNull()?.resolve(u)?.toString() } ?: u
    companion object { const val PART = ".parte"; private const val CUT = "La conexión se interrumpe. Inténtalo de nuevo"; private const val NOWIFI = "En espera de una red Wi-Fi"; private const val SPARE = 500_000_000L }
}
