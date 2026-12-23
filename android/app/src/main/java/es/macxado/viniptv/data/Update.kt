package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.BuildConfig
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.IOS
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Una versión publicada en GitHub, con el archivo que corresponde a este sistema. */
data class Release(val v: String, val notes: String, val url: String, val size: Long, val sha: String)
/** Compara versiones por números: 2.10.0 es posterior a 2.9.1. */
fun newer(a: String, b: String): Boolean {
    fun parts(s: String) = s.split('.').map { it.toIntOrNull() ?: 0 }
    val x = parts(a); val y = parts(b)
    for (i in 0 until maxOf(x.size, y.size)) { val d = (x.getOrNull(i) ?: 0) - (y.getOrNull(i) ?: 0); if (d != 0) return d > 0 }
    return false
}

private val APPS = setOf("Samsung", "Android", "Android TV", "Windows", "iPhone", "TV")
/** Notas de una versión (`CHANGELOG.md`) para enseñarlas en la app [me]: sin lo que es solo de otras ni apartados vacíos. Mismas cuentas que `N.text` en `news.js`. */
fun notesFor(body: String, me: String): String { val out = ArrayList<String>()
    for (raw in body.lines()) { var l = raw.trim().replace("**", ""); if (l.isEmpty() || "Full Changelog" in l) continue
        val item = l.startsWith("- ") || l.startsWith("* ")
        if (!item) { l = l.trimStart('#').trim(); if (out.lastOrNull()?.startsWith("•") == false) out.removeAt(out.lastIndex); out += l; continue }
        l = l.drop(2).trim(); val to = l.substringBefore(": ", "").split(", ", " y ")
        if (to.all { it in APPS }) { if (to.none { it == me || me == "Android TV" && (it == "TV" || it == "Android") }) continue; l = l.substringAfter(": ").replaceFirstChar { it.uppercase() } }
        out += "• $l" }
    if (out.lastOrNull()?.startsWith("•") == false) out.removeAt(out.lastIndex)
    return out.mapIndexed { i, l -> if (i > 0 && !l.startsWith("•")) "\n$l" else l }.joinToString("\n") }
/** Notas de varias versiones, de la más nueva a la más antigua, reunidas por apartados. Con más de [MAX_NOTES] letras se quedan las primeras, sin cortar ninguna frase. Mismas cuentas que `N.join` en `news.js`. */
fun joinNotes(all: List<String>): String { val parts = linkedMapOf("Nuevo" to ArrayList<String>(), "Cambios" to ArrayList(), "Arreglado" to ArrayList())
    for (t in all) { var h = ""; for (l in t.lines()) if (l.startsWith("•")) parts.getOrPut(h) { ArrayList() }.let { if (l !in it) it += l } else if (l.isNotBlank()) h = l.trim() }
    val out = StringBuilder(); var cut = false
    for ((h, ls) in parts) { if (cut || ls.isEmpty()) continue; var first = true
        for (l in ls) { val add = (if (!first || out.isEmpty()) "" else "\n") + (if (first && h.isNotEmpty()) "$h\n" else "") + l + "\n"; if (out.length + add.length > MAX_NOTES) { cut = true; break }; out.append(add); first = false } }
    if (cut) out.append("• Y más cambios.")
    return out.trimEnd().toString() }
private const val MAX_NOTES = 1500

/**
 * Actualizaciones sin tienda: busca en GitHub la última versión que traiga el archivo de esta app (cada publicación lleva solo las que cambian), la descarga y se la entrega al instalador del sistema.
 * Solo se instala si el archivo coincide con la suma que publica GitHub. Además, Android exige que lleve la misma firma que la app instalada.
 */
class Update(private val host: Host, http: OkHttpClient, private val scope: CoroutineScope, private val me: () -> String = { "Android" }, private val now: String = BuildConfig.VERSION_NAME, private val api: String = BuildConfig.NOVEDADES) {
    enum class S { IDLE, CHECKING, NEW, LOADING, READY, ERROR }
    var state by mutableStateOf(S.IDLE); private set
    var found by mutableStateOf<Release?>(null); private set
    var part by mutableFloatStateOf(0f); private set
    var error by mutableStateOf(""); private set
    var checked by mutableStateOf(0L); private set
    private val net = http.newBuilder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    private var job: Job? = null; private var file: File? = null

    @Serializable private class Asset(val name: String, val size: Long = 0, val digest: String? = null, val browser_download_url: String)
    @Serializable private class Answer(val tag_name: String, val body: String? = null, val draft: Boolean = false, val prerelease: Boolean = false, val assets: List<Asset> = emptyList())
    private val json = Json { ignoreUnknownKeys = true }
    private val dir = File(host.cache, "actualizacion")
    /** Lo descargado para la versión que ya está en marcha no hace falta. */
    init { scope.launch(Dispatchers.IO) { dir.deleteRecursively() } }

    /** [then] solo se llama si hay una versión posterior. */
    fun check(then: (Release) -> Unit = {}) { if (state == S.CHECKING || state == S.LOADING) return; job = scope.launch {
        val was = state; state = S.CHECKING; error = ""
        try {
            // Primero, la lista que acompaña a cada versión; la API, solo de reserva: admite 60 consultas por hora entre todos los equipos de una casa.
            val r = runInterruptible(Dispatchers.IO) { var bad: Exception? = null; for (u in api.split(' ')) try { return@runInterruptible ask(u) } catch (e: IOException) { bad = e } catch (e: IllegalArgumentException) { bad = e }; throw bad!! }
            checked = System.currentTimeMillis(); if (r == null) { state = S.IDLE; found = null } else { state = if (was == S.READY && found?.v == r.v) S.READY else S.NEW; found = r; then(r) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Log.add("Buscar actualizaciones", e); state = S.ERROR; error = if (e.message?.startsWith("HTTP") == true) "GitHub no responde ahora. Prueba más tarde" else "No se pudo comprobar. Revisa la conexión" }
    } }
    /** [t] es la lista de versiones publicadas. Nulo si ninguna posterior trae archivo para este sistema con su suma. Las novedades son las de todas las que se han saltado. */
    internal fun read(t: String): Release? { fun ver(x: Answer) = x.tag_name.removePrefix("v")
        val next = json.decodeFromString(ListSerializer(Answer.serializer()), t).filter { x -> !x.draft && !x.prerelease && newer(ver(x), now) && x.assets.any { it.name.endsWith(host.packageEnd) } }.sortedWith { a, b -> if (newer(ver(a), ver(b))) -1 else if (newer(ver(b), ver(a))) 1 else 0 }
        val a = next.firstOrNull() ?: return null; val v = ver(a); val f = a.assets.first { it.name.endsWith(host.packageEnd) }; val sha = f.digest?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase() ?: return null
        return Release(v, joinNotes(next.map { notesFor(it.body.orEmpty(), me()) }), f.browser_download_url, f.size, sha) }

    /** Descarga, comprueba e instala. Si ya estaba descargada, solo instala. En iPhone una app no puede instalar otra: se abre la descarga. */
    fun install() { val r = found ?: return; if (IOS) { host.open(r.url); return }; if (state == S.LOADING) return; file?.takeIf { state == S.READY && it.exists() }?.let { return hand(it) }
        state = S.LOADING; part = 0f; error = ""
        job = scope.launch { try {
            val f = runInterruptible(Dispatchers.IO) { fetch(r) }; file = f; state = S.READY; hand(f)
        } catch (e: CancellationException) { state = S.NEW; throw e } catch (e: Exception) { Log.add("Descargar la actualización", e); state = S.ERROR; error = if (e is BadSum) "El archivo descargado no es correcto. No se ha instalado" else "No se pudo descargar. Inténtalo de nuevo" } } }
    private fun ask(u: String) = net.newCall(Request.Builder().url(u).header("User-Agent", "VINIPTV").build()).execute().use { if (!it.isSuccessful) throw IOException("HTTP ${it.code}"); read(it.body.string()) }
    fun cancel() { job?.cancel(); if (state == S.LOADING) state = S.NEW }
    private fun hand(f: File) { val e = host.install(f); if (e != null) { state = S.ERROR; error = e } }
    private class BadSum : IOException("La suma no coincide")
    private fun fetch(r: Release): File {
        dir.deleteRecursively(); dir.mkdirs(); val f = File(dir, "VINIPTV-${r.v}${host.packageEnd}"); val sum = MessageDigest.getInstance("SHA-256")
        net.newCall(Request.Builder().url(r.url).header("User-Agent", "VINIPTV").build()).execute().use { a -> if (!a.isSuccessful) throw IOException("HTTP ${a.code}")
            val all = if (r.size > 0) r.size else a.body.contentLength(); var got = 0L; val b = ByteArray(1 shl 16); val s = a.body.byteStream()
            f.outputStream().use { o -> while (true) { if (Thread.interrupted()) throw InterruptedException(); val n = s.read(b); if (n < 0) break; o.write(b, 0, n); sum.update(b, 0, n); got += n; if (all > 0) part = (got.toFloat() / all).coerceAtMost(1f) } } }
        if (sum.digest().joinToString("") { "%02x".format(it) } != r.sha) { f.delete(); throw BadSum() }
        return f
    }
}
