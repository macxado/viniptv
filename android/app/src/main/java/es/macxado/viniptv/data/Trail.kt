package es.macxado.viniptv.data

import es.macxado.viniptv.PState
import es.macxado.viniptv.ui.uaName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Lo que ha contestado el proveedor. [code] 0: nada, y [why] dice por qué. [to]: a qué servidor ha redirigido. [text]: el principio de una página de error. */
class Reply(val code: Int, val ms: Long = -1, val type: String = "", val by: String = "", val to: String = "", val text: String = "", val why: String = "")

/** Al abrir, mientras no llegaba nada o cuando ya se veía. */
enum class Fall { OPEN, SLOW, CUT }

/**
 * Detalle para saber por qué falla una lista: por dónde iba, qué ha contestado el proveedor, cómo está la cuenta y, con todo eso, de quién parece ser el fallo.
 * Va al registro de errores, sin usuarios, contraseñas ni claves. Mismas cuentas y textos que ../app/js/trail.js.
 */
class Trail(private val src: Source, private val net: Net, private val wires: Wires, private val http: OkHttpClient, private val scope: CoroutineScope, private val link: () -> String, private val vpn: () -> Boolean, private val gate: Gate = Gate(), private val lists: () -> List<Playlist> = { emptyList() }, private val on: () -> Boolean) {
    /** Cómo está la cuenta del proveedor. [bad]: no sirve, y por qué. [full]: «1 de 1», si no queda ninguna conexión libre. [none]: no contesta. */
    class Acc(val text: String, val bad: String = "", val full: String = "", val none: Boolean = false, /** Lo que ha contestado al rechazarla. */ val code: Int = 0, /** Un User-Agent con el que sí contesta. */ val swap: String = "")
    private class Case { var next = 0L; var gap = 20_000L; var said = ""; var key = ""; var acc: Acc? = null; var busy = false }
    private val cases = HashMap<String, Case>()

    fun agent(p: Playlist) = src.ua(p)
    /** Con qué User-Agent se presenta: hay proveedores que solo admiten uno. */
    fun ua(p: Playlist?) = src.ua(p).let { if (it == DEFAULT_UA) "predeterminado" else "«${uaName(it).take(60)}»" }
    /** Por dónde va una lista. La huella del archivo sale igual en dos dispositivos que usen el mismo: a la vez, se cortan. */
    fun way(id: String): String { val w = wires.of(id)
        val a = if (w == null || !wires.able) "sin WireGuard" else if (!w.on) "WireGuard desactivado en este dispositivo"
            else "por WireGuard «${w.name}» (" + listOf(w.server, "archivo #" + w.mark, if (wires.everywhere(id)) "" else "solo en este dispositivo").filter { it.isNotEmpty() }.joinToString(", ") + ")"
        return a + link().let { if (it.isEmpty()) "" else ", red: $it" } + (if (vpn()) ", con una VPN en el dispositivo" else "") + ", User-Agent: " + ua(lists().firstOrNull { it.id == id }) }
    fun host(p: Playlist) = (if (p.xtream) p.server else p.url).toHttpUrlOrNull()?.let { "${it.host}:${it.port}" }.orEmpty()

    /** Ha fallado algo de la lista [p]. [down]: qué le pasa al túnel. La cuenta se pregunta como mucho cada veinte segundos, y cada vez menos si sigue fallando. */
    fun failed(p: Playlist, r: Reply?, how: Fall = Fall.OPEN, down: String = "") {
        val c = cases.getOrPut(p.id) { Case() }; val now = System.currentTimeMillis(); val wired = wires.able && wires.on(p.id); val other = vpn(); val key = r?.run { "$code$type$to$why" }.orEmpty()
        if (r != null && down.isEmpty() && (key != c.key || now >= c.next)) { c.key = key; Log.add("Respuesta del proveedor — " + told(r, p)) }
        fun end(d: String) { val v = verdict(wired, other, r, how, d, c.acc, ua(p)); if (v.isNotEmpty() && v != c.said) { c.said = v; Log.add("Diagnóstico — $v") } }
        if (c.busy) return; if (!on() || now < c.next) return end(down)
        c.next = now + c.gap; c.gap = minOf(c.gap * 2, 600_000); c.busy = true; c.said = ""
        scope.launch { try {
            if (!wired) dns(p)
            if (wired) wires.look(p.id)?.let { Log.add("WireGuard — $it") }
            c.acc = if (down.isEmpty()) account(p) else null; c.acc?.let { Log.add("Cuenta del proveedor — " + it.text) }; end(down)
        } finally { c.busy = false } }
    }
    /** Vuelve a ir bien: el siguiente fallo se mira desde cero. */
    fun fine(p: Playlist) { cases.remove(p.id) }

    /** Se envía a la cuenta: solo entonces se hacen consultas de más. */
    val asks get() = on()
    /** Qué contesta el proveedor a una dirección, sin descargarla. Para mpv, que no lo cuenta; ExoPlayer sí (`Ear`). */
    suspend fun look(p: Playlist, url: String, ua: String): Reply = runInterruptible(Dispatchers.IO) { val t = System.currentTimeMillis(); fun ms() = System.currentTimeMillis() - t
        try { val q = Request.Builder().url(url).header("User-Agent", ua).build(); val c = (wires.client(p.id) ?: http).newBuilder().connectTimeout(4, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS).build().newCall(q)
            gate.hold(c) { c.execute().use { r -> val took = ms(); val type = r.header("Content-Type").orEmpty().substringBefore(';').trim(); val b = ByteArray(2000)
                val n = if (r.isSuccessful && type != "text/html" && !type.endsWith("json")) 0 else runCatching { r.body.byteStream().read(b, 0, b.size) }.getOrDefault(0).coerceAtLeast(0)
                c.cancel(); Reply(r.code, took, type, r.header("Server").orEmpty().take(40), r.request.url.host.takeIf { it != q.url.host }.orEmpty(), b.decodeToString(0, n)) } }
        } catch (e: WireDown) { throw e } catch (e: java.io.InterruptedIOException) { if (Thread.interrupted()) throw e; Reply(0, ms(), why = "sin respuesta") }
        catch (e: IOException) { Reply(0, ms(), why = (e.message ?: e.javaClass.simpleName).take(160)) } catch (e: IllegalArgumentException) { Reply(0, ms(), why = "la dirección no es válida") } }
    /** Nulo si la lista no es de un panel. */
    private suspend fun account(p: Playlist): Acc? {
        val (s, u, w) = (if (p.xtream) Triple(src.bases(p).first(), p.user, p.pass) else Source.xtreamFromUrl(p.url)) ?: return null; val t = System.currentTimeMillis(); fun e(x: String) = java.net.URLEncoder.encode(x, "UTF-8")
        suspend fun ask(ua: String) = withTimeout(15_000) { net.via(p.id).text("$s/player_api.php?username=${e(u)}&password=${e(w)}", ua) }
        val x = try { ask(src.ua(p)) } catch (x: TimeoutCancellationException) { return Acc("no contesta en 15 s", none = true) } catch (x: CancellationException) { throw x }
            catch (x: WireDown) { return Acc("no se ha podido preguntar: ${x.message}", none = true) } catch (x: Exception) { val code = (x as? NetError)?.status?.coerceAtLeast(0) ?: 0; val now = src.ua(p); val none = Acc("no contesta (${x.message})", none = true, code = code); if (hint(code).isEmpty()) return none
                // Rechaza también la cuenta: una sola vez se prueba si es por el User-Agent.
                val hit = swaps.getOrPut(p.id + now) { val y = TRY.firstOrNull { it != now && try { "user_info" in ask(it) } catch (z: TimeoutCancellationException) { false } catch (z: CancellationException) { throw z } catch (z: Exception) { false } }?.let(::uaName).orEmpty()
                    Log.add("Prueba de otros User-Agent — " + if (y.isEmpty()) "tampoco contesta con ninguno" else "con «$y» sí contesta"); y }
                return Acc(none.text, none = true, code = code, swap = hit) }
        return read(runCatching { json.parseToJsonElement(x.substring(x.indexOf('{').coerceAtLeast(0))) }.getOrNull(), System.currentTimeMillis() - t)
    }

    private val swaps = HashMap<String, String>()
    /** A qué dirección lleva el nombre del servidor: si la operadora lo desvía, aquí se ve. */
    private suspend fun dns(p: Playlist) { val h = host(p).substringBeforeLast(':'); if (h.isEmpty()) return
        val l = runInterruptible(Dispatchers.IO) { runCatching { java.net.InetAddress.getAllByName(h).map { it.hostAddress } }.getOrNull() }; Log.note("DNS de $h: " + (l?.take(4)?.joinToString(", ") ?: "no se encuentra")) }

    private class Asked(val k: String, val what: String) { var n = 0; var ms = 0L; var max = 0L }
    private val asked = HashMap<String, Asked>()
    /** Cada petición a un proveedor: qué se pide, qué contesta, cuánto tarda y cuánto ocupa. Las que se repiten igual se cuentan y salen juntas al salir de la app. */
    fun heard(url: String, r: Reply, size: Long) { val h = url.toHttpUrlOrNull()?.host; val p = lists().firstOrNull { l -> h != null && (listOf(if (l.xtream) l.server else l.url) + l.alts).any { it.toHttpUrlOrNull()?.host == h } } ?: src.playlist ?: Playlist("", "m3u")
        val w = what(url); val k = "${r.code}${r.why}"; val old = synchronized(asked) { val o = asked[p.id + w]; if (o != null && o.k == k) { o.n++; o.ms += r.ms; o.max = maxOf(o.max, r.ms); return }; asked[p.id + w] = Asked(k, w); o }
        old?.let(::again); Log.note("Petición: $w — " + if (r.code in 200..299) "bien en ${secs(r.ms)}" + (if (size > 0) ", %,d KB".format(java.util.Locale.GERMANY, maxOf(1, size / 1024)) else "") else told(r, p)) }
    private fun again(o: Asked) { if (o.n > 0) Log.note("Petición: ${o.what} — ${o.n} más iguales, ${secs(o.ms / o.n)} de media y ${secs(o.max)} la más lenta") }
    fun flush() { val l = synchronized(asked) { asked.values.filter { it.n > 0 }.map { o -> Asked(o.k, o.what).also { it.n = o.n; it.ms = o.ms; it.max = o.max }.also { o.n = 0; o.ms = 0; o.max = 0 } } }; l.forEach(::again) }

    companion object {
        /** Consejo para un acceso rechazado. */
        fun hint(code: Int) = if (code == 401 || code == 403 || code == 404 || code == 406) " Prueba con otro User-Agent." else ""
        private val TRY = listOf("VLC/3.0.21 LibVLC/3.0.21", "IPTVSmartersPlayer", DEFAULT_UA)
        private val BLOCK = Regex("requerimiento de la autoridad|autoridad competente|contenido bloqueado|bloquead[oa] por orden", RegexOption.IGNORE_CASE)
        private val WHAT = mapOf("" to "cuenta", "get_live_categories" to "grupos", "get_live_streams" to "canales", "get_vod_categories" to "categorías de películas", "get_vod_streams" to "películas", "get_series_categories" to "categorías de series", "get_series" to "series", "get_vod_info" to "ficha de película", "get_series_info" to "ficha de serie", "get_short_epg" to "guía de un canal", "get_simple_data_table" to "guía de un canal, días anteriores")
        internal fun what(u: String): String { val f = u.substringBefore('?').substringAfterLast('/').lowercase(); val a = Regex("[?&]action=(\\w+)").find(u)?.groupValues?.get(1).orEmpty(); val x = Regex("\\.(\\w{2,5})$").find(f)?.value.orEmpty()
            return if (f == "player_api.php") WHAT[a] ?: a else if (f == "get.php") "lista M3U" else if (Regex("xmltv|epg|\\.xml|\\.gz$").containsMatchIn(f)) "guía XMLTV" else if (x.isEmpty()) "archivo" else "archivo $x" }
        fun secs(ms: Long) = ((ms + 50) / 100).let { "${it / 10},${it % 10} s" }
        fun ago(ms: Long) = ((ms + 500) / 1000).let { s -> if (s < 90) "$s s" else if (s < 5400) "${(s + 30) / 60} min" else "${(s + 1800) / 3600} h" }
        private val DEAD = Regex("<(script|style).*?(</\\1>|$)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)); private val TAG = Regex("<[^>]*>"); private val GAP = Regex("\\s+"); private val PAGE = Regex("^text/html|json$")
        private val ST = mapOf("active" to "activa", "trial" to "de prueba", "expired" to "caducada", "banned" to "bloqueada", "disabled" to "desactivada")
        /** Lo que dice una página de error, sin etiquetas ni nada de la cuenta. */
        internal fun snip(t: String, p: Playlist): String { var s = t.take(2000).replace(DEAD, " ").replace(TAG, " ").replace(GAP, " ").trim()
            (if (p.xtream) listOf(p.user, p.pass) else Source.xtreamFromUrl(p.url)?.let { listOf(it.second, it.third) }.orEmpty()).forEach { if (it.length > 2) s = s.replace(it, "…") }; return s.take(120) }
        internal fun told(r: Reply, p: Playlist): String { val t = if (r.ms >= 0) " en ${secs(r.ms)}" else ""; if (r.code == 0) return "no contesta$t" + if (r.why.isEmpty()) "" else " (${r.why})"
            return listOf("HTTP ${r.code}$t", r.type, if (r.by.isEmpty()) "" else "servidor ${r.by}", if (r.to.isEmpty()) "" else "redirigido a ${r.to}").filter { it.isNotEmpty() }.joinToString(", ") + snip(r.text, p).let { if (it.isEmpty()) "" else ": «$it»" } }
        internal fun read(o: JsonElement?, ms: Long): Acc { val u = o.obj()?.get("user_info").obj() ?: return Acc("contesta, pero no como un panel")
            if (u.str("auth") == "0") return Acc("no reconoce el usuario o la contraseña", "el proveedor no reconoce el usuario o la contraseña de la lista")
            val st = u.str("status").lowercase().let { ST[it] ?: it }.ifEmpty { "sin estado" }; val act = u.str("active_cons").toIntOrNull() ?: 0; val max = u.str("max_connections").toIntOrNull() ?: 0; val exp = u.str("exp_date").toLongOrNull() ?: 0
            return Acc(listOf(st, if (max > 0) "$act de $max conexiones en uso" else "$act conexiones en uso", if (exp > 0) "caduca el ${date(exp * 1000)}" else "").filter { it.isNotEmpty() }.joinToString(", ") + (if (ms >= 0) " (contesta en ${secs(ms)})" else ""),
                if (st in setOf("activa", "de prueba", "sin estado")) "" else "la cuenta del proveedor está $st", if (max in 1..act) "$act de $max" else "") }

        /** De quién parece ser el fallo. Una deducción, no una certeza. */
        internal fun verdict(wired: Boolean, vpn: Boolean, r: Reply?, how: Fall, down: String, a: Acc?, ua: String = "predeterminado"): String {
            val by = if (wired) "esta VPN" else if (vpn) "la VPN del dispositivo" else ""; val c = r?.code ?: -1; val well = a != null && !a.none; val try_ = ". Prueba sin ella para confirmarlo"
            fun by(t: String) = if (by.isEmpty()) "" else t + by
            return when {
                down.isNotEmpty() -> "el fallo es del WireGuard, no del proveedor: $down"
                r != null && BLOCK.containsMatchIn(r.text) -> "la operadora de internet tiene bloqueado este servidor"
                a != null && a.bad.isNotEmpty() -> "no es la conexión: ${a.bad}"
                a != null && a.swap.isNotEmpty() -> "el proveedor no acepta el User-Agent de la lista ($ua), pero sí el de ${a.swap}. Cámbialo en Ajustes › User-Agent"
                how == Fall.CUT && c < 300 && c != 0 -> "el proveedor daba el vídeo y se ha cortado a mitad. Puede que otro dispositivo haya entrado con la misma cuenta" + by(" o que falle ")
                c in 200..299 -> if (PAGE.containsMatchIn(r!!.type)) "el proveedor contesta con una página en lugar del vídeo" else if (how == Fall.SLOW) "el proveedor acepta la conexión, pero el vídeo no llega" + by(" por ") else "el proveedor da el vídeo: el fallo es del formato o de este dispositivo"
                c == 404 && a?.none == true -> if (a.code > 0) "el servidor lo rechaza todo, también la cuenta (HTTP ${a.code}): no es este canal. Puede que haya cambiado de dirección, que esté caído o que pida otro User-Agent (ahora: $ua)" else "el servidor no encuentra esta emisión (HTTP 404) y la cuenta no contesta"
                c == 404 -> "el proveedor ya no tiene esta emisión"
                a != null && a.full.isNotEmpty() && c != 0 -> "la lista ya tiene todas sus conexiones en uso (${a.full}): la ocupa otro dispositivo o una que aún no se ha cerrado"
                c >= 500 -> "el proveedor tiene un fallo" + if (by.isEmpty()) ". La app no está usando ninguna VPN" else ". Prueba sin $by para descartarla"
                c >= 400 -> if (by.isEmpty()) "el proveedor rechaza la conexión, y la app no está usando ninguna VPN" else "el proveedor rechaza la conexión por $by" + (if (well) ", con la cuenta en orden. Lo más probable es que la bloquee" else "") + try_
                c == 0 -> if (well) "el proveedor contesta a la cuenta, pero no da el vídeo" + by(" por ") else "el proveedor no contesta" + by(" por ") + if (by.isEmpty()) "" else try_
                else -> if (a?.none == true) "el proveedor no contesta" + by(" por ") + (if (by.isEmpty()) "" else try_) else ""
            }
        }
    }
}

/** Cuánto se ha visto y cuántas veces se ha parado a cargar. */
class Stops { private var n = 0; private var lost = 0L; private var held = 0L
    fun moved(was: PState, now: PState) { val t = System.currentTimeMillis(); if (now == PState.BUFFERING && was == PState.PLAYING) { n++; held = t } else if (held > 0) { lost += t - held; held = 0 }
        if (now == PState.PAUSED && was != PState.PAUSED) Log.note("En pausa") else if (was == PState.PAUSED && now == PState.PLAYING) Log.note("Sigue tras la pausa") }
    fun text(since: Long) = " tras " + Trail.ago(System.currentTimeMillis() - since) + if (n > 0) ", con $n ${if (n > 1) "parones" else "parón"} (${Trail.secs(lost + if (held > 0) System.currentTimeMillis() - held else 0)} en total)" else ", sin parones" }
