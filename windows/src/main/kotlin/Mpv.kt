package es.macxado.viniptv.sys

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.StringArray
import com.sun.jna.ptr.PointerByReference
import es.macxado.viniptv.data.Log
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore

/* Puente con libmpv. mpv abre, decodifica (con la tarjeta gráfica si puede) y suena; cada fotograma se pinta en memoria y la app lo dibuja como una
   imagen más. Así los mandos, las esquinas redondeadas, el desenfoque y la ventana flotante van sobre el vídeo sin ventanas superpuestas. */

private interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(h: Pointer): Int
    fun mpv_set_option_string(h: Pointer, k: String, v: String): Int
    fun mpv_set_property_string(h: Pointer, k: String, v: String): Int
    fun mpv_get_property_string(h: Pointer, k: String): Pointer?
    fun mpv_free(p: Pointer)
    fun mpv_command_async(h: Pointer, id: Long, args: StringArray): Int
    fun mpv_observe_property(h: Pointer, id: Long, name: String, format: Int): Int
    fun mpv_request_log_messages(h: Pointer, level: String): Int
    fun mpv_wait_event(h: Pointer, timeout: Double): Pointer
    fun mpv_wakeup(h: Pointer)
    fun mpv_terminate_destroy(h: Pointer)
    fun mpv_error_string(e: Int): String
    fun mpv_render_context_create(out: PointerByReference, h: Pointer, params: Pointer): Int
    fun mpv_render_context_set_update_callback(c: Pointer, f: Update?, data: Pointer?)
    fun mpv_render_context_update(c: Pointer): Long
    fun mpv_render_context_render(c: Pointer, params: Pointer): Int
    fun mpv_render_context_report_swap(c: Pointer)
    fun mpv_render_context_free(c: Pointer)
    interface Update : Callback { fun call(data: Pointer?) }
}
private interface LibC : Library { fun setlocale(category: Int, locale: String): String? }

/** Avisos de mpv. Llegan desde su propio hilo. */
interface MpvEvents {
    fun started() {}
    /** Hay imagen o sonido: ha terminado de abrir o de saltar. */
    fun ready() {}
    fun ended(error: Boolean, why: String) {}
    fun changed(name: String, value: String?) {}
}

class Mpv(private val on: MpvEvents, private val show: (Image) -> Unit) {
    private val lib = load(); private val h: Pointer; private val ctx: Pointer
    private val work = Executors.newSingleThreadExecutor { Thread(it, "mpv-ordenes").apply { isDaemon = true } }
    private val wake = Semaphore(0); @Volatile private var alive = true
    /** Archivo en curso, con la numeración de mpv: uno más por cada [load]. Lo que llega de otro anterior se ignora. */
    @Volatile private var file = 0L; private var asked = 0L
    @Volatile private var why = ""
    /** Tamaño en píxeles con que se ve ahora; no se pinta más grande que eso ni que el propio vídeo. */
    @Volatile private var viewW = 1280; @Volatile private var viewH = 720
    @Volatile var videoW = 0; @Volatile var videoH = 0

    // Se guarda aquí: si Java lo recogiera, mpv llamaría a memoria liberada.
    private val update = object : LibMpv.Update { override fun call(data: Pointer?) { wake.release() } }
    @Volatile private var again = false
    private val threads: List<Thread>

    init {
        if (!Platform.isWindows()) Native.load("c", LibC::class.java).setlocale(1, "C")      // mpv no arranca con coma decimal
        h = lib.mpv_create() ?: error("mpv no arranca")
        for ((k, v) in OPTIONS) lib.mpv_set_option_string(h, k, v).let { if (it < 0 && Platform.isWindows()) Log.add("mpv: $k — ${lib.mpv_error_string(it)}") }      // el mpv de Linux, solo para pruebas, es más antiguo
        check(lib.mpv_initialize(h) >= 0) { "mpv no arranca" }
        lib.mpv_request_log_messages(h, "warn")
        WATCHED.forEach { lib.mpv_observe_property(h, 0, it, 1) }
        val out = PointerByReference(); val p = Params().add(1, cstr("sw")).end()
        lib.mpv_render_context_create(out, h, p).let { check(it >= 0) { "mpv no puede pintar: ${lib.mpv_error_string(it)}" } }
        ctx = out.value
        lib.mpv_render_context_set_update_callback(ctx, update, null)
        threads = listOf(Thread(::events, "mpv-avisos"), Thread(::paint, "mpv-imagen").apply { priority = Thread.MAX_PRIORITY - 1 }).onEach { it.isDaemon = true; it.start() }
    }

    /* ---- Órdenes: en un hilo aparte, para que la pantalla no espere nunca a mpv ---- */
    private fun run(f: () -> Unit) { if (alive) runCatching { work.execute { if (alive) f() } } }
    fun set(k: String, v: String) = run { lib.mpv_set_property_string(h, k, v) }
    fun command(vararg a: String) = run { lib.mpv_command_async(h, 0, StringArray(a, "UTF-8")) }
    fun load(url: String, props: Map<String, String>) = run {
        asked++; why = ""; props.forEach { (k, v) -> lib.mpv_set_property_string(h, k, v).let { if (it < 0) Log.add("mpv: $k — ${lib.mpv_error_string(it)}") } }
        lib.mpv_command_async(h, 0, StringArray(arrayOf("loadfile", url, "replace"), "UTF-8"))
    }
    fun get(k: String): String? = if (!alive) null else lib.mpv_get_property_string(h, k)?.let { p -> p.getString(0, "UTF-8").also { lib.mpv_free(p) } }
    fun view(w: Int, h: Int) { if (w > 0 && h > 0 && (w != viewW || h != viewH)) { viewW = w; viewH = h; again = true; wake.release() } }

    private fun heard(log: Pointer) { val t = log.getPointer(16)?.getString(0, "UTF-8").orEmpty().trim(); if (t.isNotEmpty() && ("HTTP error" in t || why.isEmpty() && "AVHWDeviceContext" !in t)) why = t }
    private fun events() {
        while (alive) {
            val e = lib.mpv_wait_event(h, 10.0); val data = e.getPointer(16)
            when (e.getInt(0)) {
                1 -> return
                2 -> heard(data)
                6 -> { file = data.getLong(0); if (file == asked) on.started() }
                7 -> { val r = data.getInt(0); val id = data.getLong(8); if (id == asked && (r == 0 || r == 4)) { val msg = if (r == 4) lib.mpv_error_string(data.getInt(4)) else ""
                    // El motivo del servidor (HTTP 403…) puede llegar justo detrás del aviso.
                    if (r == 4 && "HTTP error" !in why) for (i in 0 until 20) { val n = lib.mpv_wait_event(h, .05); if (n.getInt(0) == 0) break; if (n.getInt(0) == 2) heard(n.getPointer(16)); if ("HTTP error" in why) break }
                    on.ended(r == 4, why.ifEmpty { msg }) } }
                21 -> if (file == asked) on.ready()
                22 -> { val v = if (data.getInt(8) == 1) data.getPointer(16)?.getPointer(0)?.getString(0, "UTF-8") else null
                    val n = data.getPointer(0).getString(0); if (n == "dwidth") videoW = v?.toIntOrNull() ?: 0 else if (n == "dheight") videoH = v?.toIntOrNull() ?: 0; on.changed(n, v) }
            }
        }
    }

    private fun paint() {
        var buf: Memory? = null; var w = 0; var hh = 0; var px: Pointer? = null; var stride = 0L
        val size = Memory(8); val step = Memory(8); val fmt = cstr("bgr0"); val wait = Memory(4).apply { setInt(0, 0) }; var params: Pointer? = null
        while (alive) {
            wake.acquire(); wake.drainPermits(); if (!alive) break
            val fresh = lib.mpv_render_context_update(ctx) and 1L != 0L; if (!fresh && !again) continue; again = false
            val vw = videoW; val vh = videoH; if (vw <= 0 || vh <= 0) { if (fresh) skip(wait); continue }
            // El vídeo cabe en la ventana sin deformarse; las bandas las pone la app.
            val k = minOf(1.0, maxOf(viewW.toDouble() / vw, viewH.toDouble() / vh)); val nw = ((vw * k).toInt() and 1.inv()).coerceAtLeast(16); val nh = ((vh * k).toInt() and 1.inv()).coerceAtLeast(16)
            if (nw != w || nh != hh || buf == null) {
                w = nw; hh = nh; stride = (w * 4L + 63) and 63L.inv(); buf = Memory(stride * hh + 64); px = buf.align(64)
                size.setInt(0, w); size.setInt(4, hh); step.setLong(0, stride)
                params = Params().add(17, size).add(18, fmt).add(19, step).add(20, px).add(12, wait).end()
            }
            if (lib.mpv_render_context_render(ctx, params!!) < 0) continue
            image(w, hh, px!!, stride)?.let(show)
            lib.mpv_render_context_report_swap(ctx)
        }
    }
    /** Una copia propia: [Image.makeFromPixmap] no copia, y la pantalla puede seguir leyendo este fotograma cuando mpv ya pinta otro o la memoria se ha soltado. */
    private fun image(w: Int, h: Int, px: Pointer, stride: Long): Image? = Bitmap().use { b ->
        if (!b.allocPixels(ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), stride.toInt())) return null
        val n = stride * (h - 1) + w * 4      // la última fila va sin relleno
        b.peekPixels()!!.use { Pointer(it.addr).getByteBuffer(0, n).put(px.getByteBuffer(0, n)) }; Image.makeFromBitmap(b.setImmutable()) }
    /** Fotograma que llega antes de saber el tamaño: se descarta para que mpv siga. */
    private fun skip(wait: Memory) { val one = Memory(4).apply { setInt(0, 1) }; lib.mpv_render_context_render(ctx, Params().add(13, one).add(12, wait).end()) }

    /** La orden de parar va por delante: así mpv suelta ya la conexión, aunque cerrar del todo tarde algo más. */
    fun close() { if (!alive) return; lib.mpv_command_async(h, 0, StringArray(arrayOf("stop"), "UTF-8")); alive = false; lib.mpv_render_context_set_update_callback(ctx, null, null); wake.release(); lib.mpv_wakeup(h); work.shutdown()
        threads.forEach { it.join(1500) }; work.awaitTermination(1, java.util.concurrent.TimeUnit.SECONDS); if (threads.none { it.isAlive }) { lib.mpv_render_context_free(ctx); lib.mpv_terminate_destroy(h) } }

    /** Lista de parámetros de mpv: parejas de tipo y puntero, acabada en cero. El bloque guarda las piezas a las que apunta: si no, Java podría liberarlas antes de que mpv las lea. */
    private class Params { private val l = ArrayList<Pair<Int, Pointer>>()
        fun add(t: Int, p: Pointer) = apply { l += t to p }
        fun end(): Pointer = Block(l).also { m -> m.clear(); l.forEachIndexed { i, (t, p) -> m.setInt(i * 16L, t); m.setPointer(i * 16L + 8, p) } }
        private class Block(@Suppress("unused") val parts: List<Pair<Int, Pointer>>) : Memory((parts.size + 1) * 16L) }

    companion object {
        private fun cstr(s: String) = Memory(s.length + 1L).apply { setString(0, s) }
        private fun load(): LibMpv {
            // En Windows la DLL está junto a la app; en Linux, la del sistema.
            System.getProperty("viniptv.mpv")?.let { System.setProperty("jna.library.path", java.io.File(it).absolutePath) }
            return Native.load(if (Platform.isWindows()) "libmpv-2" else "mpv", LibMpv::class.java, mapOf(Library.OPTION_STRING_ENCODING to "UTF-8"))
        }
        private val OPTIONS = listOf(
            "config" to "no", "terminal" to "no", "osc" to "no", "ytdl" to "no", "osd-level" to "0", "input-default-bindings" to "no", "input-vo-keyboard" to "no", "load-scripts" to "no",
            "idle" to "yes", "vo" to "libmpv", "hwdec" to "auto-copy", "video-timing-offset" to "0", "audio-client-name" to "VINIPTV", "volume-max" to "100", "audio-fallback-to-null" to "yes",      // sin altavoces, el vídeo sigue
            "cache" to "yes", "demuxer-max-bytes" to "128MiB", "demuxer-max-back-bytes" to "32MiB", "network-timeout" to "10", "hls-bitrate" to "max", "sub-auto" to "no", "audio-file-auto" to "no",
            "sid" to "no", "deinterlace" to "auto",      // muchos canales son 1080i
            "sub-font" to "Geist", "sub-font-size" to "44", "sub-border-size" to "2.4",
        )
        private val WATCHED = listOf("dwidth", "dheight", "paused-for-cache", "track-list/count", "aid", "sid", "duration", "container-fps", "estimated-vf-fps", "pause")
    }
}
