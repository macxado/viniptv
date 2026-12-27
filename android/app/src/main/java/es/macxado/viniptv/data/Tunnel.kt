package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.File
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/** El túnel no funciona. El mensaje se puede enseñar tal cual. */
class WireDown(message: String) : NetError(message)

/** El WireGuard de una lista: el archivo tal como se importó. Lleva una clave privada: no se registra nunca, y solo sale del dispositivo si se guarda en la cuenta. */
@Serializable class Wire(val name: String, val text: String, val on: Boolean = true) {
    fun turned(v: Boolean) = Wire(name, text, v)
    /** El servidor, para reconocerlo. Nunca las claves. */
    val server get() = runCatching { WgFile.read(text).peers[0].host }.getOrDefault("")
    /** Huella corta del archivo, para reconocerlo en el registro sin decir nada de la clave. */
    val mark get() = runCatching { WgFile.read(text).mark }.getOrDefault("")
    override fun toString() = "Wire($name)"
    companion object {
        /** Lee un archivo; si no vale, lanza IllegalArgumentException con el motivo. */
        fun of(name: String, text: String): Wire { WgFile.read(text); return Wire(name.trim().replace(EXT, "").ifEmpty { "WireGuard" }.take(60), text.trim()) }
        /** Al descargarlo, muchos navegadores lo dejan en «.conf.txt». */
        private val EXT = Regex("""(\.conf)?(\.txt)?$""", RegexOption.IGNORE_CASE)
    }
}

/** Archivo de WireGuard (wg-quick), como lo dan los proveedores. La lectura sigue la de VesperTV (GPL-3.0). */
class WgFile private constructor(private val key: String, private val addresses: List<String>, private val dns: List<String>, private val mtu: Int, val peers: List<Peer>) {
    class Peer(val key: String, val shared: String, val host: String, val port: Int, val allowed: List<String>, val alive: Int)
    val mark get() = digest(key).take(4)
    override fun toString() = "WgFile"
    /** Lo que se le entrega al motor, con cada servidor ya buscado. */
    fun json(find: (String) -> String): String = buildJsonObject {
        put("private_key", key); putJsonArray("addresses") { addresses.forEach { add(it) } }; putJsonArray("dns") { dns.forEach { add(it) } }; put("mtu", mtu)
        putJsonArray("peers") { peers.forEach { p -> addJsonObject { put("public_key", p.key); put("preshared_key", p.shared); put("endpoint", find(p.host).let { if (':' in it) "[$it]" else it } + ":" + p.port); putJsonArray("allowed_ips") { p.allowed.forEach { add(it) } }; put("keepalive", p.alive) } } }
    }.toString()

    companion object {
        fun read(text: String): WgFile {
            fun no(t: String): Nothing = throw IllegalArgumentException(t)
            fun parts(v: String) = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            fun key(v: String) = runCatching { Base64.getDecoder().decode(v).size == 32 }.getOrDefault(false)
            var at = ""; val me = HashMap<String, String>(); val them = ArrayList<HashMap<String, String>>()
            for (raw in text.removePrefix("\uFEFF").lineSequence()) { val l = raw.substringBefore('#').trim(); if (l.isEmpty() || l[0] == ';') continue
                if (l[0] == '[') { at = l.trim('[', ']', ' ').lowercase(); if (at == "peer") them += HashMap<String, String>(); continue }
                val k = l.substringBefore('=', "").trim().lowercase(); val v = l.substringAfter('=').trim(); if (k.isEmpty()) continue     // las claves acaban en «=»: solo parte el primero
                val m = if (at == "interface") me else if (at == "peer") them.last() else continue
                m[k] = if (k in MANY && m[k] != null) m[k] + "," + v else v }
            val mine = me["privatekey"] ?: no("Este archivo no es de WireGuard")
            if (!key(mine)) no("El archivo tiene una clave que no es válida")
            val addr = parts(me["address"].orEmpty()).ifEmpty { no("Al archivo le falta la dirección (Address)") }
            val peers = them.mapNotNull { p -> val end = p["endpoint"].orEmpty(); if (end.isEmpty()) return@mapNotNull null
                val pub = p["publickey"].orEmpty(); val psk = p["presharedkey"].orEmpty(); if (!key(pub) || psk.isNotEmpty() && !key(psk)) no("El archivo tiene una clave que no es válida")
                val host = if (end[0] == '[') end.substring(1).substringBefore("]:", "") else end.substringBeforeLast(':', "").takeIf { ':' !in it }.orEmpty(); val port = end.substringAfterLast(':').toIntOrNull() ?: 0
                if (host.isEmpty() || host.any { it.isWhitespace() || it == '/' } || port !in 1..65535) no("El servidor del archivo (Endpoint) no es válido")
                Peer(pub, psk, host, port, parts(p["allowedips"].orEmpty()).ifEmpty { no("Al archivo le faltan las direcciones permitidas (AllowedIPs)") }, p["persistentkeepalive"]?.toIntOrNull()?.takeIf { it in 1..60 } ?: 25) }
            // Los DNS pueden traer también dominios de búsqueda, que aquí no sirven.
            return WgFile(mine, addr, parts(me["dns"].orEmpty()).filter { d -> ':' in d || Regex("\\d{1,3}(\\.\\d{1,3}){3}").matches(d) }, me["mtu"]?.toIntOrNull() ?: 0, peers.ifEmpty { no("Al archivo le falta el servidor (Endpoint)") })
        }
        private val MANY = setOf("address", "dns", "allowedips")
    }
}

/**
 * El túnel de cada lista. Con él, todo lo de la lista (descarga, guía, logos, reproducción, descargas y Chromecast) va por su servidor
 * WireGuard, y lo demás, no. Si el túnel falla, falla la conexión: nunca se sale por la normal.
 */
class Wires(private val store: Store, private val exe: File?, private val http: OkHttpClient, private val scope: CoroutineScope) {
    /** Este sistema trae el motor. */
    val able get() = exe != null
    /** [own]: los de este dispositivo. [house]: los de la cuenta, que llegan a todos. Manda el de este dispositivo. */
    @Serializable private class Kept(val own: Map<String, Wire> = emptyMap(), val house: Map<String, Wire> = emptyMap())
    private var kept by mutableStateOf(store.load("tuneles", Kept.serializer()) ?: Kept())
    private val all get() = kept.house + kept.own
    val house: Map<String, Wire> get() = kept.house
    private fun keep(k: Kept) { val said = { x: Kept -> x.house.mapValues { (_, w) -> listOf(w.name, w.text, w.on) } }; val sent = said(k) != said(kept); kept = k; store.save("tuneles", Kept.serializer(), k); sweep(); if (sent) store.dirty() }
    private class Way(val t: Tunnel, val web: OkHttpClient) { fun drop() { web.connectionPool.evictAll(); t.close() } }
    /** Por archivo, no por lista: dos conexiones a la vez con la misma clave se estorban. */
    private val ways = ConcurrentHashMap<String, Way>(); private var clock: Job? = null

    private fun Map<String, Wire>.with(id: String, w: Wire?) = if (w == null) this - id else this + (id to w)
    fun of(id: String) = kept.own[id] ?: kept.house[id]
    fun on(id: String?) = id != null && of(id)?.on == true
    /** Está en la cuenta: vale para todos los dispositivos. */
    fun everywhere(id: String) = id !in kept.own && id in kept.house
    /** Hay una cuenta con la que sincronizar. */
    var linked: () -> Boolean = { false }
    /** Lo cambia donde esté: en la cuenta o solo aquí. Uno nuevo va a la cuenta, si la hay. */
    fun put(id: String, w: Wire?) { if (of(id) === w) return; keep(if (everywhere(id) || of(id) == null && linked()) Kept(kept.own, kept.house.with(id, w)) else Kept(kept.own.with(id, w), kept.house)) }
    /** Lo pasa a la cuenta o lo deja solo aquí. */
    fun share(id: String, yes: Boolean) { val w = of(id) ?: return; if (yes != everywhere(id)) keep(if (yes) Kept(kept.own - id, kept.house + (id to w)) else Kept(kept.own + (id to w), kept.house - id)) }
    /** Llega de la cuenta; nulo si se ha quitado. Devuelve si la lista cambia de camino. */
    fun take(id: String, name: String, text: String?, on: Boolean): Boolean { val was = of(id)?.takeIf { it.on }?.text; val w = text?.let { try { Wire.of(name, it).turned(on) } catch (e: IllegalArgumentException) { Log.add("WireGuard de la cuenta: ${e.message}"); return false } }
        keep(Kept(if (w != null && kept.own[id]?.text == w.text) kept.own - id else kept.own, kept.house.with(id, w))); return able && of(id)?.takeIf { it.on }?.text != was }
    /** Se acaba de iniciar sesión: lo de este dispositivo sube, salvo que la cuenta ya tenga otro para esa lista. */
    fun join() { val up = kept.own.filterKeys { it !in kept.house }; if (up.isNotEmpty()) keep(Kept(kept.own - up.keys, kept.house + up)) }
    /** Sin cuenta, lo que había sigue aquí, pero ya es solo de este dispositivo. */
    fun leave() { if (kept.house.isNotEmpty()) keep(Kept(all, emptyMap())) }
    fun rename(a: String, b: String) { val move = { m: Map<String, Wire> -> m[a]?.let { m - a + (b to it) } ?: m }; if (a in all) keep(Kept(move(kept.own), move(kept.house))) }
    /** Olvida los de las listas que ya no están. */
    fun tidy(ids: Set<String>) { if (all.keys.any { it !in ids }) keep(Kept(kept.own.filterKeys { it in ids }, kept.house.filterKeys { it in ids })) }
    private fun sweep() { val used = all.values.filter { it.on }.mapTo(HashSet()) { it.text }; val old = ways.keys.filter { it !in used }.mapNotNull { ways.remove(it) }; if (old.isNotEmpty()) scope.launch(Dispatchers.IO) { old.forEach { it.drop() } } }

    private fun way(w: Wire) = ways.getOrPut(w.text) { val t = Tunnel(exe, w.text, http); Way(t, t.client(http)) }.also { rest() }
    /** Por dónde va una lista; nulo si va por la conexión normal. No espera a nada: el túnel se abre con la primera conexión. */
    fun client(id: String?): OkHttpClient? = if (exe == null || id == null) null else of(id)?.takeIf { it.on }?.let { way(it).web }
    /** Un logo o una carátula: el de la lista a la que pertenece el servidor y, si no, el de la lista abierta. */
    fun image(u: HttpUrl, now: String?): OkHttpClient? { if (exe == null || all.isEmpty() || OUT.any { u.host == it || u.host.endsWith(".$it") }) return null
        val mine = store.settings.playlists.firstOrNull { p -> on(p.id) && (listOf(p.server, p.url) + p.alts).any { it.toHttpUrlOrNull()?.host == u.host } }; return client(mine?.id ?: now) }

    /** Abre el túnel y llega hasta el servidor de la lista. Devuelve los milisegundos que tarda; si no puede, lanza [WireDown]. */
    suspend fun test(w: Wire, p: Playlist): Long = runInterruptible(Dispatchers.IO) { val u = (if (p.xtream) p.server else p.url).toHttpUrlOrNull() ?: throw WireDown("La dirección de la lista no es válida"); val had = ways.containsKey(w.text)
        try { way(w).t.check(u.host, u.port) } finally { if (!had) sweep() } }

    /** Sin nada que pase por él, el túnel se cierra solo: abierto gasta batería. */
    private fun rest() = synchronized(ways) { if (clock?.isActive != true) clock = scope.launch(Dispatchers.IO) { do { delay(30_000); ways.values.toList().forEach { if (it.t.idle()) it.drop() } } while (ways.values.toList().any { it.t.running }) } }
    /** El sistema ha tenido la app dormida: las conexiones del motor ya no valen. Se abre otra vez con la siguiente. */
    /** Se sale de la app: se cierran ya, y con ellos lo que tuvieran abierto. [but]: la lista de una descarga en marcha, que sigue. */
    fun leave(but: String? = null) { val on = but?.let { of(it)?.text }; ways.filterKeys { it != on }.values.toList().let { l -> if (l.isNotEmpty()) scope.launch(Dispatchers.IO) { l.forEach { it.drop() } } } }
    fun renew() { ways.values.toList().let { l -> if (l.isNotEmpty()) scope.launch(Dispatchers.IO) { l.forEach { it.drop() } } } }

    /** Para quien abre sus propias conexiones (mpv): el puerto de un proxy en 127.0.0.1 que sale por el túnel de esa lista. Lo abre si hace falta; si no puede, lanza [WireDown]. */
    suspend fun proxy(id: String): Int? { val w = of(id)?.takeIf { it.on && exe != null } ?: return null; return runInterruptible(Dispatchers.IO) { way(w).t.proxy() } }
    /** Cómo está ahora el túnel de una lista, para el registro. */
    suspend fun look(id: String): String? { val t = of(id)?.takeIf { it.on }?.let { ways[it.text] }?.t ?: return null; return runInterruptible(Dispatchers.IO) { runCatching { t.told() }.getOrElse { "no contesta" } } }
    /** Sigue en uso, aunque ahora no pase nada por él (vídeo en pausa). */
    fun using(id: String) { of(id)?.let { ways[it.text] }?.t?.touch() }

    private companion object { val OUT = listOf("espncdn.com", "wikimedia.org", "tmdb.org") }
}
