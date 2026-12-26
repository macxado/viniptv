package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.BuildConfig
import es.macxado.viniptv.Mode
import es.macxado.viniptv.PState
import es.macxado.viniptv.Play
import es.macxado.viniptv.sys.PC
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.net.Socket
import java.util.concurrent.Executors

/* Chromecast sin los servicios de Google: se busca por mDNS y se le habla en su propio protocolo (CASTV2), igual en Android y en Windows.
   El vídeo se lo sirve CastServer. */

/** Un dispositivo con pantalla que admite transmisión. */
data class CastDevice(val id: String, val name: String, val model: String, val host: String, val port: Int)

/** Mensajes CASTV2: protobuf con cuatro bytes de longitud delante. Solo se usan los de texto. */
class CastLink(d: CastDevice) {
    class Msg(val from: String, val ns: String, val json: JsonObject)
    private val s: Socket = castSocket(d.host, d.port); private val o = s.getOutputStream(); private val i = DataInputStream(s.getInputStream().buffered())
    /** Dirección de este equipo en la red del receptor. */
    val here: String get() = s.localAddress.hostAddress.orEmpty()
    fun send(to: String, ns: String, j: JsonObject) = synchronized(this) { val b = pack(ME, to, ns, j.toString()); val n = b.size; o.write(byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte()) + b); o.flush() }
    /** Nulo si el mensaje no es de texto. */
    fun read(): Msg? { val n = i.readInt(); if (n !in 0..1_048_576) throw IOException("mensaje enorme"); val b = ByteArray(n); i.readFully(b); return unpack(b) }
    fun close() { runCatching { s.close() } }
    companion object {
        const val ME = "sender-viniptv"
        fun pack(from: String, to: String, ns: String, t: String): ByteArray { val o = ByteArrayOutputStream(); fun v(x: Int) { var n = x; while (n > 127) { o.write(n and 127 or 128); n = n ushr 7 }; o.write(n) }
            fun s(k: Int, x: String) { val b = x.toByteArray(); v(k shl 3 or 2); v(b.size); o.write(b) }; v(8); v(0); s(2, from); s(3, to); s(4, ns); v(40); v(0); s(6, t); return o.toByteArray() }
        fun unpack(b: ByteArray): Msg? { var o = 0; fun v(): Int { var n = 0; var k = 0; while (true) { val x = b[o++].toInt(); n = n or (x and 127 shl k); if (x >= 0) return n; k += 7 } }; val f = HashMap<Int, String>()
            while (o < b.size) { val t = v(); when (t and 7) { 0 -> v(); 2 -> { val n = v(); f[t shr 3] = String(b, o, n, Charsets.UTF_8); o += n }; 1 -> o += 8; 5 -> o += 4; else -> throw IOException("mensaje") } }
            return Msg(f[2].orEmpty(), f[4].orEmpty(), runCatching { Json.parseToJsonElement(f[6] ?: return null).jsonObject }.getOrNull() ?: return null) }
    }
}

/** Lo que el receptor cuenta al reproductor. */
interface CastEvents {
    fun ready(); fun state(s: PState); fun length(ms: Long); fun ended(); fun failed(why: String)
    /** Ya no se transmite. [why] es nulo si no hace falta avisar. */
    fun gone(why: String?)
}

/** Un motor más del reproductor: cuando hay dispositivo elegido, Playback le manda a él lo que abriría aquí. */
class Cast(http: OkHttpClient, private val scope: CoroutineScope, dir: File, lang: () -> String) {
    var dev by mutableStateOf<CastDevice?>(null); private set
    val on get() = dev != null
    /** Aún no se ha llegado al dispositivo. */
    var joining by mutableStateOf(false); private set
    var volume by mutableFloatStateOf(1f); private set
    var mute by mutableStateOf(false); private set
    /** El volumen lo lleva la TV, no el Chromecast. */
    var fixed by mutableStateOf(false); private set
    /** Sonido que quizá no admita; vacío si no hay duda. */
    var codec by mutableStateOf(""); private set
    lateinit var events: CastEvents
    /** Por dónde va cada lista; nulo si va por la conexión normal. */
    var route: (String) -> OkHttpClient? = { null }
    /** Lo mismo para mpv, que abre sus propias conexiones: el puerto de un proxy de aquí. */
    var proxy: suspend (String) -> Int? = { null }; var using: (String) -> Unit = {}
    val server = CastServer(http, dir, lang) { c -> scope.launch { if (dev != null) codec = c } }

    private val wire = Executors.newSingleThreadExecutor { Thread(it, "chromecast").apply { isDaemon = true } }
    @Volatile private var link: CastLink? = null; private var job: Job? = null; private var loading: Job? = null; private var ready = CompletableDeferred<Unit>()
    private var app: String? = null; private var to: String? = null; private var req = 1; private var asked = -1; private var mid = -1; private var live = false; private var heard = false
    private var at = 0L; private var since = 0L; private var moving = false; private var item: CastItem? = null; private var length = 0L

    /** Directo en pausa: el proveedor ya se ha soltado, así que lo que falle en el receptor no cuenta. Al seguir se abre de nuevo. */
    private var held = 0L

    /** Posición actual, contada aquí entre aviso y aviso del receptor. */
    val position get() = (item?.cut?.base ?: 0L) + at + if (moving) System.currentTimeMillis() - since else 0L

    fun join(d: CastDevice) {
        leave(false); dev = d; joining = true; codec = ""; app = null; to = null; ready = CompletableDeferred(); val go = ready
        job = scope.launch { var tries = 0
            while (isActive) {
                val l = try { withContext(Dispatchers.IO) { CastLink(d) } } catch (e: CancellationException) { throw e } catch (e: Exception) { if (app == null || ++tries > 6) { Log.add("Chromecast", e); drop(if (app == null) "No se puede conectar con ${d.name}. Comprueba que está encendido y en la misma red" else "Se ha perdido la conexión con ${d.name}"); return@launch }; delay(1500); continue }
                link = l; val beat = launch { while (true) { delay(5000); send("receiver-0", BEAT) { put("type", "PING") }; if (mid >= 0) media("GET_STATUS") } }
                try { send("receiver-0", CONN) { put("type", "CONNECT") }
                    if (app == null) ask("receiver-0", RECV) { put("type", "LAUNCH"); put("appId", APP) } else ask("receiver-0", RECV) { put("type", "GET_STATUS") }
                    val late = if (app == null) launch { delay(30_000); if (!go.isCompleted) drop("${d.name} no responde") } else null
                    withContext(Dispatchers.IO) { while (isActive) { val m = l.read() ?: continue; scope.launch { if (link === l) { tries = 0; hear(m) } } } }; late?.cancel()
                } catch (e: CancellationException) { throw e } catch (e: Exception) { if (link !== l) return@launch } finally { beat.cancel(); l.close() }
                if (app == null) { drop("No se puede conectar con ${d.name}. Comprueba que está encendido y en la misma red"); return@launch }
                to = null; delay(500)
            } }
    }
    /** Abre una emisión en el dispositivo. Los fallos llegan por [events], como los de cualquier motor. */
    fun load(p: Play, a: Attempt, from: Long, dur: Long) {
        loading?.cancel(); held = 0; mid = -1; asked = -1; heard = false; moving = false; at = 0; item = null; codec = ""; live = p.mode == Mode.LIVE; val go = ready; length = dur
        loading = scope.launch {
            try {
                go.await(); val x = server.open(a, p.ua, p.cookie, live, from, dur, route((p.via?.list ?: p.list).id)); item = x; val l = link ?: return@launch; val root = "http://${l.here}:${withContext(Dispatchers.IO) { server.port() }}"
                val start = if (x.cut != null) 0.0 else from / 1000.0; at = (start * 1000).toLong()
                asked = ask(to ?: return@launch, MEDIA) {
                    put("type", "LOAD"); put("autoplay", true); if (!live) put("currentTime", start)
                    putJsonObject("media") {
                        put("contentId", root + x.path); put("contentUrl", root + x.path); put("contentType", x.type); put("streamType", if (live) "LIVE" else "BUFFERED")
                        x.hls?.let { put("hlsVideoSegmentFormat", it); put("hlsSegmentFormat", if (it == "fmp4") "fmp4" else "ts") }; if (!live && x.cut == null && dur > 0) put("duration", dur / 1000.0)
                        putJsonObject("metadata") { put("metadataType", 0); put("title", p.vod?.title ?: p.prog?.title ?: p.name); (p.vod?.sub ?: p.name).takeIf { it.isNotEmpty() }?.let { put("subtitle", it) }; if (p.logo.startsWith("http")) putJsonArray("images") { addJsonObject { put("url", root + server.path(p.logo)) } } }
                    }
                }
                delay(35_000); if (!heard) lost("tiempo")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { if (isActive && dev != null) { Log.add("Chromecast", e); events.failed((e as? CastError)?.message ?: "No se pudo reproducir") } }
        }
    }
    fun pause() { media("PAUSE"); hold(); moving = false; if (live) { held = System.currentTimeMillis(); server.reset() } }
    fun resume() = media("PLAY")
    /** Falso si hay que volver a abrir la emisión en ese punto. */
    fun seek(ms: Long): Boolean { if (item?.cut != null || mid < 0) return false; at = ms; since = System.currentTimeMillis(); media("SEEK") { put("currentTime", ms / 1000.0); put("resumeState", "PLAYBACK_START") }; return true }
    fun loud(v: Float) { if (fixed) return; volume = v.coerceIn(0f, 1f); if (mute) hush(false); ask("receiver-0", RECV) { put("type", "SET_VOLUME"); putJsonObject("volume") { put("level", volume) } } }
    fun hush(on: Boolean) { mute = on; ask("receiver-0", RECV) { put("type", "SET_VOLUME"); putJsonObject("volume") { put("muted", on) } } }
    /** Quita lo que suena; el dispositivo sigue elegido. */
    fun halt() { loading?.cancel(); if (mid >= 0) media("STOP"); mid = -1; asked = -1; item = null; hold(); moving = false; codec = ""; server.reset() }
    /** Suelta el dispositivo. Con [wait] espera a que el mensaje salga, porque la app se cierra. */
    fun leave(wait: Boolean) {
        val l = link; val s = app; link = null; job?.cancel(); loading?.cancel(); if (dev == null && l == null) return; dev = null; joining = false; mid = -1; asked = -1; app = null; to = null; item = null; at = 0; moving = false; codec = ""
        val t = wire.submit { if (l != null) { if (s != null) runCatching { l.send("receiver-0", RECV, buildJsonObject { put("type", "STOP"); put("sessionId", s); put("requestId", ++req) }) }; l.close() }; server.close() }
        if (wait) runCatching { t.get(800, java.util.concurrent.TimeUnit.MILLISECONDS) }
    }
    private fun drop(why: String?) { app = null; leave(false); held = 0; events.gone(why) }
    private fun hold() { at += if (moving) System.currentTimeMillis() - since else 0; since = System.currentTimeMillis() }

    private fun send(to: String, ns: String, f: JsonObjectBuilder.() -> Unit) { val l = link ?: return; val j = buildJsonObject(f); wire.execute { runCatching { l.send(to, ns, j) }.onFailure { l.close() } } }
    private fun ask(to: String, ns: String, f: JsonObjectBuilder.() -> Unit): Int { val n = ++req; send(to, ns) { f(); put("requestId", n) }; return n }
    private fun media(t: String, f: JsonObjectBuilder.() -> Unit = {}) { if (mid >= 0) ask(to ?: return, MEDIA) { put("type", t); put("mediaSessionId", mid); f() } }

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull; private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.doubleOrNull
    private fun hear(m: CastLink.Msg) { val j = m.json; when (m.ns) {
        BEAT -> if (j.s("type") == "PING") send(m.from, BEAT) { put("type", "PONG") }
        CONN -> if (j.s("type") == "CLOSE" && m.from == to && app != null) drop(over())
        RECV -> when (j.s("type")) { "RECEIVER_STATUS" -> status(j["status"] as? JsonObject ?: return); "LAUNCH_ERROR" -> drop("${dev?.name} no admite la transmisión") }
        MEDIA -> { val mine = j.d("requestId")?.toInt().let { it != null && it == asked }; when (j.s("type")) {
            "MEDIA_STATUS" -> (j["status"] as? JsonArray)?.forEach { x -> playing(x as? JsonObject ?: return@forEach, mine) }
            "LOAD_FAILED", "INVALID_REQUEST", "INVALID_PLAYER_STATE" -> if (mine) lost(j.toString().take(200)) } }
    } }
    private fun over() = if (item != null || loading?.isActive == true) "La transmisión en ${dev?.name} ha terminado" else null
    private fun status(s: JsonObject) {
        (s["volume"] as? JsonObject)?.let { v -> v.d("level")?.let { volume = it.toFloat() }; (v["muted"] as? JsonPrimitive)?.booleanOrNull?.let { mute = it }; fixed = v.s("controlType") == "fixed" }
        val all = (s["applications"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
        val a = if (app == null) all.firstOrNull { it.s("appId") == APP } ?: return else all.firstOrNull { it.s("sessionId") == app } ?: return drop(over())
        val t = a.s("transportId") ?: return; app = a.s("sessionId"); if (to == t) return; to = t; send(t, CONN) { put("type", "CONNECT") }; joining = false; ready.complete(Unit); if (mid >= 0) media("GET_STATUS")
    }
    private fun playing(x: JsonObject, mine: Boolean) {
        val id = x.d("mediaSessionId")?.toInt() ?: return; if (mine) mid = id else if (id != mid) return
        if (held > 0) { if (x.s("playerState") == "PLAYING" && System.currentTimeMillis() - held > 4000) { held = 0; events.state(PState.PLAYING) }; return }
        (x["media"] as? JsonObject)?.d("duration")?.takeIf { it > 0 && !live && item?.cut == null }?.let { length = (it * 1000).toLong(); events.length(length) }
        x.d("currentTime")?.let { at = (it * 1000).toLong(); since = System.currentTimeMillis() }; val s = x.s("playerState"); moving = s == "PLAYING"
        when (s) {
            "PLAYING", "PAUSED" -> { if (!heard) { heard = true; events.ready() }; events.state(if (s == "PLAYING") PState.PLAYING else PState.PAUSED) }
            "BUFFERING", "LOADING" -> if (heard) events.state(PState.BUFFERING)
            "IDLE" -> when (x.s("idleReason")) { "FINISHED" -> { mid = -1; if (heard) events.ended() else lost("vacío") }; "ERROR" -> lost("error"); "INTERRUPTED", "CANCELLED" -> { mid = -1; drop(over()) } }
        }
    }
    private fun lost(why: String) { mid = -1; asked = -1; Log.add("Chromecast: $why, ${server.hits} peticiones"); loading?.cancel(); val d = dev?.name
        events.failed(item?.cut?.error ?: server.trouble ?: if (server.hits == 0) if (PC) "$d no puede conectarse a este ordenador. Permite VINIPTV en el firewall de Windows" else "$d no puede conectarse a este dispositivo. Comprueba que ambos están en la misma red" else if (codec.isNotEmpty()) "$d no admite el audio $codec de esta emisión" else "$d no admite el formato de esta emisión") }

    private companion object { const val APP = "CC1AD845"; const val CONN = "urn:x-cast:com.google.cast.tp.connection"; const val BEAT = "urn:x-cast:com.google.cast.tp.heartbeat"; const val RECV = "urn:x-cast:com.google.cast.receiver"; const val MEDIA = "urn:x-cast:com.google.cast.media" }
}
