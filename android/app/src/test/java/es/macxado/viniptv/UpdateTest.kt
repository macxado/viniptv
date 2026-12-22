package es.macxado.viniptv

import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = android.app.Application::class)
class UpdateTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val file = ByteArray(300_000) { (it * 7).toByte() }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun answer(tag: String, digest: String?, url: String = "http://x/a.apk", more: String = "") = """{"tag_name":"$tag","body":"**Novedades**\n* Mejora\n**Full Changelog**: https://x","otro":1$more,"assets":[{"name":"VINIPTV-2.wgt","size":1,"digest":"sha256:00","browser_download_url":"http://x/a.wgt"},{"name":"VINIPTV-Android-2.apk","size":${file.size},"digest":${digest?.let { "\"$it\"" }},"browser_download_url":"$url"}]}"""

    private fun up(api: String = "http://127.0.0.1:1/") = Update(Host(app), OkHttpClient(), CoroutineScope(Dispatchers.Default), now = "2.4.1", api = api)

    /** Servidor mínimo: / da la versión y /a.apk, el archivo. */
    private fun serve(digest: String, status: Int = 200, use: (String) -> Unit) = ServerSocket(0, 9, InetAddress.getByName("127.0.0.1")).use { s ->
        val base = "http://127.0.0.1:${s.localPort}"
        thread(isDaemon = true) { runCatching { while (true) s.accept().use { c -> val r = c.getInputStream().bufferedReader(); val path = r.readLine().split(' ')[1]; while (r.readLine().isNotEmpty()) Unit
            val b = if (path == "/a.apk") file else "[${answer("v2.5.0", "sha256:$digest", "$base/a.apk")}]".toByteArray()
            c.getOutputStream().apply { write("HTTP/1.1 $status X\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() } } } }
        use("$base/") }
    private fun wait(u: Update, vararg s: Update.S) { val t = System.currentTimeMillis(); while (u.state !in s) { if (System.currentTimeMillis() - t > 10_000) fail("se queda en ${u.state}"); Thread.sleep(20) } }

    @Test fun orden() {
        assertTrue(newer("2.10.0", "2.9.9")); assertTrue(newer("2.4.1.1", "2.4.1")); assertTrue(newer("3", "2.9"))
        assertFalse(newer("2.4.1", "2.4.1")); assertFalse(newer("2.4", "2.4.0")); assertFalse(newer("2.4.0", "2.4.1")); assertFalse(newer("raro", "2.4.1"))
    }

    @Test fun lectura() { val u = up(); val h = "ab".repeat(32); fun Update.read1(t: String) = read("[$t]")
        u.read1(answer("v2.5.0", "sha256:$h"))!!.run { assertEquals("2.5.0", v); assertEquals("http://x/a.apk", url); assertEquals(h, sha); assertEquals(file.size.toLong(), size); assertEquals("Novedades\n• Mejora", notes) }
        assertNull("la misma", u.read1(answer("v2.4.1", "sha256:$h"))); assertNull("anterior", u.read1(answer("v2.4.0", "sha256:$h"))); assertNull("sin suma no se ofrece", u.read1(answer("v2.5.0", null)))
        assertNull("borrador", u.read1(answer("v2.5.0", "sha256:$h", more = ",\"draft\":true"))); assertNull("preliminar", u.read1(answer("v2.5.0", "sha256:$h", more = ",\"prerelease\":true")))
        val solo = """{"tag_name":"v2.6.0","assets":[{"name":"VINIPTV-2.6.0.wgt","digest":"sha256:$h","browser_download_url":"http://x/a.wgt"}]}"""
        assertNull("solo para otra app", u.read1(solo)); assertEquals("la última con su archivo", "2.5.0", u.read("[$solo,${answer("v2.4.2", "sha256:$h")},${answer("v2.5.0", "sha256:$h")}]")!!.v); assertNull("ninguna", u.read("[]"))
    }

    /** Al saltarse versiones, las novedades de todas, por apartados y de la más nueva a la más antigua. */
    @Test fun saltadas() { val h = "ab".repeat(32); fun v(t: String, b: String, f: String = "VINIPTV-Android-$t.apk") = """{"tag_name":"v$t","body":"$b","assets":[{"name":"$f","digest":"sha256:$h","browser_download_url":"http://x/$t"}]}"""
        val l = "[" + listOf(v("2.5.0", "## Nuevo\\n- Fotos\\n## Arreglado\\n- Uno\\n- Windows: otro"), v("2.6.0", "## Cambios\\n- Android: tablets\\n## Arreglado\\n- Dos\\n- Uno"), v("2.5.5", "## Nuevo\\n- Solo TV", "VINIPTV-2.5.5.wgt"), v("2.4.1", "## Nuevo\\n- Ya la tiene")).joinToString(",") + "]"
        val r = up().read(l)!!; assertEquals("2.6.0", r.v); assertEquals("Nuevo\n• Fotos\n\nCambios\n• Tablets\n\nArreglado\n• Dos\n• Uno", r.notes)
        val long = joinNotes(List(60) { "Nuevo\n• " + "x".repeat(40) + it }); assertTrue(long.length <= 1520 && long.endsWith("\n• Y más cambios.")); assertEquals("", joinNotes(listOf("", ""))) }

    /** Si la lista que acompaña a la versión no está, se pregunta a la API. */
    @Test fun reserva() = serve(sha(file)) { api -> val u = up("http://127.0.0.1:1/versiones.json $api"); u.check(); wait(u, Update.S.NEW, Update.S.ERROR); assertEquals("2.5.0", u.found?.v) }

    /** Cada app enseña lo suyo y lo común. Lo que publica GitHub sale de CHANGELOG.md. */
    @Test fun notasPorApp() { val b = "## Nuevo\r\n\r\n- Fotos: ponlas en la web.\n- TV: categorías.\n- Android y Windows: descargas.\n\n## Arreglado\n\n- Samsung: logos.\n"
        assertEquals("Nuevo\n• Fotos: ponlas en la web.\n• Descargas.", notesFor(b, "Android")); assertEquals(notesFor(b, "Android"), notesFor(b, "Windows")); assertEquals("Nuevo\n• Fotos: ponlas en la web.\n• Categorías.\n• Descargas.", notesFor(b, "Android TV"))
        assertEquals("Nuevo\n• Uno\n\nArreglado\n• Dos", notesFor("## Nuevo\n- Uno\n## Vacío\n- Samsung: x\n## Arreglado\n- Dos", "Android")); assertEquals("", notesFor("**Full Changelog**: https://x", "Android")); assertEquals("", notesFor("## Nuevo\n- Samsung: x", "Windows")) }

    @Test fun descarga() = serve(sha(file)) { api -> val u = up(api); var got: Release? = null; u.check { got = it }; wait(u, Update.S.NEW, Update.S.ERROR); assertEquals("2.5.0", got?.v)
        u.install(); wait(u, Update.S.READY, Update.S.ERROR); assertEquals("", u.error); assertEquals(Update.S.READY, u.state); assertArrayEquals(file, File(app.cacheDir, "actualizacion/VINIPTV-2.5.0.apk").readBytes()) }

    @Test fun manipulada() = serve("cd".repeat(32)) { api -> val u = up(api); u.check(); wait(u, Update.S.NEW, Update.S.ERROR); u.install(); wait(u, Update.S.READY, Update.S.ERROR)
        assertEquals(Update.S.ERROR, u.state); assertTrue(u.error, "no es correcto" in u.error); assertFalse(File(app.cacheDir, "actualizacion/VINIPTV-2.5.0.apk").exists()) }

    @Test fun sinServidor() = serve("00", 500) { api -> val u = up(api); u.check { fail() }; wait(u, Update.S.ERROR); assertNull(u.found) }
}
