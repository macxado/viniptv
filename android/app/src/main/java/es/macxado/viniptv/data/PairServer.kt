package es.macxado.viniptv.data

import es.macxado.viniptv.AppModel
import es.macxado.viniptv.ui.UAS
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Página de configuración para el móvil, servida en la red local mientras la pantalla del QR está abierta.
 * Solo responde a quien traiga el código de un uso, y nunca devuelve contraseñas ni direcciones con claves.
 */
class PairServer(private val m: AppModel, private val sel: String?, /** La página solo pide el WireGuard de esa lista. */ private val only: Boolean = false, private val say: (String, Boolean) -> Unit) {
    val code = buildString { val r = SecureRandom(); repeat(8) { append(ABC[r.nextInt(ABC.length)]) } }
    @Volatile var dead = false; private set
    @Volatile private var sock: ServerSocket? = null; @Volatile private var at = System.currentTimeMillis()
    private var page = ""; private var bad = 0; private var n = 0; private var state = "idle"; private var msg = ""
    private val pool = ThreadPoolExecutor(1, 4, 5, TimeUnit.SECONDS, LinkedBlockingQueue(16), { r -> Thread(r, "alta").apply { isDaemon = true } }, ThreadPoolExecutor.DiscardPolicy()).apply { corePoolSize = 4; allowCoreThreadTimeOut(true) }

    /** Devuelve la dirección para el QR, o nulo si no hay red local. */
    fun start(html: String): String? {
        val ip = address() ?: return null; page = html
        val s = PORTS.firstNotNullOfOrNull { runCatching { ServerSocket(it) }.getOrNull() } ?: ServerSocket(0); sock = s; if (dead) { s.close(); return null }
        Thread({ while (!s.isClosed) { val c = try { s.accept() } catch (_: Exception) { break }; pool.execute { runCatching { c.use(::serve) } } } }, "alta-escucha").apply { isDaemon = true }.start()
        return "http://$ip:${s.localPort}/$code"
    }
    fun close() { dead = true; runCatching { sock?.close() } }
    /** El móvil pregunta el resultado cada segundo: se le da tiempo a leerlo. */
    fun closeSoon() { m.scope.launch { delay(5000); close() } }

    private fun serve(c: Socket) {
        c.soTimeout = 5000; val i = c.getInputStream().buffered(); val head = line(i, 4096).split(' '); val h = HashMap<String, String>()
        while (true) { val l = line(i, 8192); if (l.isEmpty() || h.size > 60) break; h[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':', "").trim() }
        val now = System.currentTimeMillis(); if (now - at > 900_000) return close()
        val g = Regex("^/([a-z2-9]{8})(/[a-z]+)?$").find(head.getOrElse(1) { "" }.substringBefore('?'))
        if (g == null || g.groupValues[1] != code) { if (g != null && ++bad > 20) close(); return send(c, 403, GONE, "text/html") }
        when (g.groupValues[2]) {
            "" -> { m.scope.launch { if (n == 0) say("Móvil conectado. Escribe los datos.", false) }; send(c, 200, page, "text/html") }
            "/info" -> send(c, 200, info().toString())
            "/state" -> send(c, 200, buildJsonObject { put("n", n); put("state", state); put("msg", msg) }.toString())
            "/send" -> {
                if (head[0] != "POST" || h["content-type"]?.startsWith("application/json") != true) return send(c, 415, err("Formato no válido"))
                val len = h["content-length"]?.toIntOrNull() ?: 0; if (len !in 1..65536) return send(c, 413, err("Demasiados datos"))
                val b = ByteArray(len); var k = 0; while (k < len) { val r = i.read(b, k, len - k); if (r < 0) break; k += r }
                val o = runCatching { Json.parseToJsonElement(String(b, 0, k)).jsonObject }.getOrNull() ?: return send(c, 400, err("Datos no válidos"))
                synchronized(this) { if (state == "busy") return send(c, 409, err("Hay un envío en curso")); state = "busy"; msg = ""; n++; at = now }
                send(c, 200, buildJsonObject { put("n", n) }.toString()); m.scope.launch { take(o) }
            }
            else -> send(c, 404, "{}")
        }
    }
    private fun line(i: InputStream, max: Int): String { val b = StringBuilder(); while (b.length < max) { val c = i.read(); if (c < 0 || c == 10) break; if (c != 13) b.append(c.toChar()) }; return b.toString() }
    private fun err(t: String) = buildJsonObject { put("error", t) }.toString()
    private fun send(c: Socket, status: Int, body: String, kind: String = "application/json") {
        val b = body.toByteArray(); val o = c.getOutputStream()
        o.write("HTTP/1.1 $status OK\r\nContent-Type: $kind; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n".toByteArray()); o.write(b); o.flush()
    }
    private fun info() = buildJsonObject {
        putJsonArray("lists") { m.store.settings.playlists.forEach { p -> addJsonObject { put("id", p.id); put("type", p.type); put("name", p.name); put("server", p.server); put("user", p.user); put("ua", p.ua); put("fmt", p.fmt); put("alt", p.alt); put("epg", p.epgUrl.isNotEmpty()); put("sel", p.id == sel); put("wg", m.wires.of(p.id) != null) } } }
        put("wire", m.wires.able); put("only", only)
        putJsonArray("uas") { (listOf("Predeterminado" to "") + UAS).forEach { (k, v) -> addJsonArray { add(k); add(v) } } }
    }
    private fun done(ok: Boolean, t: String) { msg = t; state = if (ok) "ok" else "error"; say(t, !ok) }

    private fun take(o: JsonObject) {
        fun t(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.replace(Regex("[\\x00-\\x1f\\x7f]"), " ")?.trim()?.take(2000)
        if (only) { val p = m.store.playlist(sel.orEmpty()) ?: return done(false, "La lista ya no está."); val w = try { Wire.of(t("wgName").orEmpty(), (o["wg"] as? JsonPrimitive)?.contentOrNull.orEmpty()) } catch (e: IllegalArgumentException) { return done(false, e.message + ".") }
            say("Comprobando el archivo…", false); val on = m.wires.of(p.id)?.on != false
            m.scope.launch { try { m.wires.test(w, p); m.setWire(p, w); if (m.pages.lastOrNull().let { it is es.macxado.viniptv.Page.Pair && it.wire }) m.back(); done(true, "WireGuard funciona en «${p.name}».") } catch (e: java.io.IOException) { done(false, (e as? WireDown ?: WireDown("No se pudo comprobar")).message + ".") } }; return }
        val old = m.store.playlist(t("id").orEmpty()); val b = old ?: Playlist("p" + java.lang.Long.toString(System.currentTimeMillis(), 36), if (t("type") == "m3u") "m3u" else "xtream")
        val p = try { Source.check(b.copy(name = t("name") ?: b.name, server = t("server") ?: b.server, user = t("user") ?: b.user, ua = t("ua") ?: b.ua, alt = t("alt") ?: b.alt, fmt = t("fmt")?.takeIf { it == "ts" || it == "m3u8" }.orEmpty(), okFmt = "",
            pass = t("pass").orEmpty().ifEmpty { b.pass }, url = t("url").orEmpty().ifEmpty { b.url }, epgUrl = t("epgUrl").orEmpty().ifEmpty { b.epgUrl })) } catch (e: IllegalArgumentException) { return done(false, e.message + ".") }
        val wg = (o["wg"] as? JsonPrimitive)?.contentOrNull.orEmpty(); val wire = if (wg.isBlank() || !m.wires.able) m.wires.of(p.id) else try { Wire.of(t("wgName").orEmpty(), wg) } catch (e: IllegalArgumentException) { return done(false, "WireGuard: " + e.message + ".") }
        say("Comprobando «${p.name}»…", false)
        m.save(p, { say(it, false) }, wire, if (m.wires.of(p.id) == null) m.sync.on else m.wires.everywhere(p.id)) { e, code -> if (e == null) done(true, if (old != null) "Cambios guardados." else "Lista añadida. Disponible en la TV.") else done(false, "$e." + if (code == 401 || code == 403) " Prueba con otro User-Agent." else "") }
    }
    companion object {
        private const val ABC = "abcdefghjkmnpqrstuvwxyz23456789"; private val PORTS = listOf(8741, 8742, 8743)
        private const val GONE = "<!doctype html><meta name=viewport content='width=device-width'><title>VINIPTV</title><body style='font:18px/1.5 system-ui,sans-serif;background:#000;color:#fff;padding:3em 1.5em'><h1 style='font-size:26px'>El código ha caducado</h1><p>Abre en la TV «Con el móvil» y escanea el código QR.</p>"
        fun address(): String? = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && !it.isPointToPoint }.sortedBy { if (it.name.startsWith("eth")) 0 else if (it.name.startsWith("wlan")) 1 else 2 }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress }.getOrNull()
    }
}
