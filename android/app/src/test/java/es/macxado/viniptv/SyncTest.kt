package es.macxado.viniptv

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** Dos aparatos contra un servidor de cuentas de verdad. Necesita CUENTA_PRUEBA=http://…,correo,contraseña; sin ella no se ejecuta. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class)
class SyncTest {
    private val conf = System.getenv("CUENTA_PRUEBA").orEmpty().split(','); private val http = OkHttpClient.Builder().followRedirects(false).build()
    private val boxes = ArrayList<Box>()
    private inner class Box(n: String, val dir: File = File(ApplicationProvider.getApplicationContext<Application>().cacheDir, "s$n${System.nanoTime()}")) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); val store = Store(dir, scope); val src = Source(store, DemoNet()); var opened = 0
        val sync = Sync(store, src, http, scope, conf[0]) { if (it.open) opened++ }
        init { boxes += this }
        fun link(cookie: String) { val c = now { sync.code("Prueba", "android") }
            http.newCall(Request.Builder().url(conf[0] + "/enlazar").header("Cookie", cookie).header("Origin", conf[0]).post(FormBody.Builder().add("c", c.codigo).add("ok", "1").build()).build()).execute().use { assertEquals(200, it.code) }
            val r = now { sync.state(c.secreto) }; assertEquals("ok", r.estado); now { sync.join(r.token, r.correo) }; sync.wake() }
        val fav get() = store.userOf("demo", "p1").fav
    }
    private fun <T> now(f: suspend () -> T): T { val d = CoroutineScope(Dispatchers.Main).async { runCatching { f() } }; until("sin respuesta") { d.isCompleted }; return runBlocking { d.await().getOrThrow() } }
    private fun until(t: String, f: () -> Boolean) { val t0 = System.currentTimeMillis(); while (!f()) { if (System.currentTimeMillis() - t0 > 14_000) fail(t + " · " + Log.all().take(6) + boxes.map { b -> b.store.settings.playlists.map { it.id } to b.store.userOf("demo", "p1") }); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60)); Thread.sleep(12) } }

    @Test fun dosAparatos() { assumeTrue(conf.size == 3)
        val cookie = http.newCall(Request.Builder().url(conf[0] + "/entrar").header("Origin", conf[0]).post(FormBody.Builder().add("correo", conf[1]).add("clave", conf[2]).build()).build()).execute().use { assertEquals(303, it.code); it.header("Set-Cookie")!!.substringBefore(';') }
        val a = Box("a"); a.store.savePlaylist(demoList().copy(id = "demo")); a.store.openUser("demo"); a.store.updateUser { it.copy(fav = listOf("x3", "x1")) }; a.link(cookie)
        // B ya tenía la misma lista con otro identificador y cosas suyas: se funden.
        val b = Box("b"); b.store.savePlaylist(demoList().copy(id = "otra")); b.store.update { it.copy(active = "otra", lastCh = mapOf("otra" to "x9")) }; b.store.openUser("otra"); b.store.updateUser { it.copy(fav = listOf("x8"), recent = listOf("x9")) }
        until("A sube") { a.sync.at > 0 }; Thread.sleep(300); b.link(cookie)
        assertEquals(listOf("demo"), b.store.settings.playlists.map { it.id }); assertEquals("demo", b.store.settings.active); assertEquals(listOf("x3", "x1", "x8"), b.fav); assertEquals("x9", b.store.settings.lastCh["demo"])
        until("A recibe lo de B") { a.fav == listOf("x3", "x1", "x8") }
        a.store.updateUser { it.copy(fav = it.fav - "x3") }; until("quitar favorito") { b.fav == listOf("x1", "x8") }
        val film = VodItem("x77", "Niebla", "77", r = 7.8f, x = "mkv"); val g = Progress(60_000, 6_000_000, 123_456, false, SERIES, film, 2, 5)
        b.store.updateUser { it.copy(prog = mapOf("e1" to g), vfav = listOf(Fav(MOVIE, film)), hidden = setOf("11", "movie/30"), names = mapOf("movie/31" to "Mías"), pins = listOf("12", "movie/31")) }; until("progreso, título y grupo") { a.store.userOf("demo", "p1").let { it.prog["e1"] == g && it.vfav == listOf(Fav(MOVIE, film)) && it.hidden == setOf("11", "movie/30") && it.names == mapOf("movie/31" to "Mías") && it.pins == listOf("12", "movie/31") } }
        a.store.update { it.copy(h12 = true, epgOffset = 2, buffer = 20) }; until("ajustes") { b.store.settings.h12 && b.store.settings.epgOffset == 2 }; assertEquals("el búfer es de cada aparato", 0, b.store.settings.buffer)
        val p = a.store.addProfile("Uxía"); a.store.useProfile(p.id); assertTrue(a.store.user.fav.isEmpty()); a.store.update { it.copy(theme = "glass") }; a.store.updateUser { it.copy(fav = listOf("x5")) }
        until("perfil") { b.store.userOf("demo", p.id).fav == listOf("x5") && b.store.settings.perf[p.id]?.get("theme")?.content == "glass" }; assertEquals("night", b.store.settings.theme); assertEquals(listOf("x1", "x8"), b.fav)
        b.store.useProfile(p.id); assertEquals("glass", b.store.settings.theme); assertEquals(listOf("x5"), b.store.user.fav)
        // En calma no se manda nada, tampoco al volver a abrir la app.
        until("calma") { b.pend == 0 && a.pend == 0 }; b.sync.rest(); Thread.sleep(400); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); Thread.sleep(300)
        val b2 = Box("b", b.dir); assertEquals(p.id, b2.store.settings.pid); assertTrue(b2.sync.on); assertEquals(0, b2.sync.changed())
        b.store.dropProfile(p.id); b.sync.wake(); until("borrar perfil abierto en A") { a.store.settings.profs.size == 1 && a.store.settings.pid == "p1" && a.store.settings.theme == "night" }; assertTrue(a.opened > 0)
        now { a.store.removePlaylist("demo") }; until("borrar lista") { b.store.settings.playlists.isEmpty() }
        b.sync.leave(); until("salir") { !b.sync.on }
    }
    /** La foto se pone en la web y llega a los aparatos; también a uno que ya la dio por recibida con una versión que no sabía de fotos. */
    @Test fun fotoDePerfil() { assumeTrue(conf.size == 3)
        val cookie = http.newCall(Request.Builder().url(conf[0] + "/entrar").header("Origin", conf[0]).post(FormBody.Builder().add("correo", conf[1]).add("clave", conf[2]).build()).build()).execute().use { it.header("Set-Cookie")!!.substringBefore(';') }
        fun web(ruta: String, vararg f: Pair<String, String>) = http.newCall(Request.Builder().url(conf[0] + ruta).header("Cookie", cookie).header("Origin", conf[0]).post(FormBody.Builder().apply { f.forEach { (k, v) -> add(k, v) } }.build()).build()).execute().use { assertEquals(200, it.code) }
        val a = Box("fa"); a.store.savePlaylist(demoList().copy(id = "demo")); a.link(cookie); until("A sube") { a.sync.at > 0 && a.sync.changed() == 0 }; val b = Box("fb"); b.link(cookie)
        web("/perfil", "id" to "p1", "nombre" to "Ana", "c" to "3", "foto" to FOTO); web("/perfil", "id" to "", "nombre" to "Uxía", "c" to "2", "foto" to FOTO)
        until("foto y nombre") { listOf(a, b).all { x -> x.store.settings.profs.let { it.size == 2 && it[0] == Profile("p1", "Ana", 3) && it[1].n == "Uxía" } && x.store.photos.size == 2 } }; val pic = a.store.photos["p1"]!!; assertTrue(pic.startsWith("/9j/")); assertEquals(0, a.sync.changed()); val u = a.store.settings.profs[1].id
        b.sync.rest(); Thread.sleep(400); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200)); Thread.sleep(300)
        val sh = b.store.load("sombra", Shadow.serializer())!!; b.store.save("sombra", Shadow.serializer(), sh.copy(m = sh.m.mapValues { (k, v) -> if (k.startsWith("foto/")) Mark(0, v.t) else v })); b.store.save("cuenta", Seat.serializer(), b.store.load("cuenta", Seat.serializer())!!.copy(v = 0)); b.store.savePhoto("p1", ""); b.store.savePhoto(u, ""); Thread.sleep(400)
        val c = Box("fc", b.dir); assertTrue(c.store.photos.isEmpty()); c.sync.wake(); until("al actualizar llegan las fotos") { c.store.photos["p1"] == pic && c.store.photos.size == 2 }; assertEquals(0, c.sync.changed()); assertEquals(pic, a.store.photos["p1"])
        c.store.savePhoto("p1", ""); until("quitar la foto en un aparato") { "p1" !in a.store.photos }; web("/quitar-perfil", "id" to u); until("eliminar en la web") { a.store.settings.profs.size == 1 && c.store.settings.profs.size == 1 && a.store.photos.isEmpty() }
    }
    /** La otra mitad está en una Samsung simulada que comparte la cuenta. Solo con CRUCE=1. */
    @Test fun conSamsung() { assumeTrue(conf.size == 3 && System.getenv("CRUCE") == "1")
        val cookie = http.newCall(Request.Builder().url(conf[0] + "/entrar").header("Origin", conf[0]).post(FormBody.Builder().add("correo", conf[1]).add("clave", conf[2]).build()).build()).execute().use { it.header("Set-Cookie")!!.substringBefore(';') }
        val a = Box("c"); a.link(cookie); until("lista de la Samsung") { a.store.settings.playlists.map { it.id } == listOf("demo") }; val u = a.store.userOf("demo", "p1"); val s = a.store.settings
        assertEquals(listOf("x1005", "x1001"), u.fav); assertEquals(setOf("12"), u.hidden); assertEquals(Progress(600_000, 6_000_000, 1797800000000, false, MOVIE, VodItem("x5001", "Niebla ñ", "5001", r = 7.8f, x = "mp4")), u.prog["x5001"])
        assertEquals(listOf("Principal", "Uxía"), s.profs.map { it.n }); assertTrue(s.h12); assertEquals("glass", s.theme); assertEquals("#1f8a8a", s.tint); assertEquals(2, s.epgOffset)
        assertEquals("Android no reescribe lo que llega de la Samsung: ${a.sync.pending()}", 0, a.sync.changed())
        a.store.openUser("demo"); a.store.updateUser { it.copy(fav = it.fav + "x1003", prog = it.prog + ("x9001" to Progress(1000, 2000, System.currentTimeMillis(), false, SERIES, VodItem("x700", "Costa Norte", "700"), 2, 5))) }; a.store.update { it.copy(mode = "light", tint = "system", seed = "#3f6f9f") }
        until("la Samsung quita un favorito") { a.fav == listOf("x1001", "x1003") }
    }
    private val Box.pend get() = sync.changed()
}
