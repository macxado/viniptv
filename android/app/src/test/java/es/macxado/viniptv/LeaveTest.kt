package es.macxado.viniptv

import es.macxado.viniptv.data.*
import es.macxado.viniptv.sys.Host
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Al salir de la app, el proveedor tiene que ver cerradas todas las conexiones en el acto, aunque en ese momento no esté mandando nada. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = android.app.Application::class)
class LeaveTest {
    private val open = AtomicInteger(); private val all = AtomicInteger()
    /** Un proveedor que manda un poco y se calla. «viva»: sigue mandando. «lista»: a la segunda la da entera. */
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { s -> thread(isDaemon = true) { while (!s.isClosed) { val c = runCatching { s.accept() }.getOrNull() ?: break
        thread(isDaemon = true) { runCatching { c.use { val r = it.getInputStream().bufferedReader(); val path = r.readLine().split(' ')[1]; while (!r.readLine().isNullOrEmpty()) { /* cabeceras */ }
            val o = it.getOutputStream(); all.incrementAndGet()
            if ("lista" in path && lists.incrementAndGet() > 1) { o.write("HTTP/1.1 200 OK\r\nContent-Length: 4\r\nConnection: close\r\n\r\nhola".toByteArray()); return@use }
            open.incrementAndGet(); try { o.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\nConnection: close\r\n\r\n".toByteArray())
                val p = ByteArray(188) { 1 }.also { b -> b[0] = 0x47; b[1] = 0x1F; b[2] = 0xFF.toByte(); b[3] = 0x10 }; repeat(40) { o.write(p) }; o.flush()
                if ("viva" in path) thread(isDaemon = true) { runCatching { while (true) { o.write(p); o.flush(); Thread.sleep(20) } } }
                runCatching { while (it.getInputStream().read() >= 0) { /* hasta que cuelguen */ } } } finally { open.decrementAndGet() } } } } } } }
    private val lists = AtomicInteger(); private val base = "http://127.0.0.1:${server.localPort}"
    @After fun close() = server.close()
    private fun until(what: String, ms: Long, f: () -> Boolean) { val t = System.nanoTime(); while (!f()) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (System.nanoTime() - t > ms * 1_000_000) fail("$what: quedan ${open.get()} abiertas, ${all.get()} en total"); Thread.sleep(5) } }
    private fun model() = RuntimeEnvironment.getApplication().let { a -> AppModel(Host(a), File(a.cacheDir, "l" + System.nanoTime()), OkHttpClient()) }
    private val p = Playlist("t", "xtream", "Prueba", base, "u", "c")

    @Test fun video() { val m = model(); for (f in listOf("callada.ts", "viva.ts")) { m.pb.start(Play(Mode.LIVE, p, "Prueba", "", listOf(Attempt("$base/$f")), "t/1")); until("$f abre", 10_000) { open.get() == 1 }; Thread.sleep(150)
        m.leave("Se sale"); val n = all.get(); until("$f se suelta", 400) { open.get() == 0 }; Thread.sleep(700); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); assertEquals("fuera no se abre nada", 0, open.get()); assertEquals("ni se vuelve a intentar", n, all.get())
        m.comeback(); until("$f vuelve", 10_000) { open.get() == 1 }; m.pb.stop(); until("$f se cierra", 400) { open.get() == 0 } }; m.pb.release()
        assertTrue(Log.all().any { "No queda nada abierto con el proveedor" in it }) }
    /** Lo que se estaba pidiendo se corta y al volver se pide solo otra vez. */
    @Test fun consulta() { val gate = Gate(); val net = HttpNet(OkHttpClient(), gate); val s = CoroutineScope(Dispatchers.Default); val x = s.async { net.stream("$base/lista", "x") { it.readBytes().toString(Charsets.UTF_8) } }
        until("consulta", 5000) { open.get() == 1 }; Thread.sleep(100); assertEquals(1, gate.shut()); until("se corta", 400) { open.get() == 0 }; Thread.sleep(200); assertFalse(x.isCompleted); assertEquals(1, all.get())
        gate.open(); assertEquals("hola", runBlocking { x.await() }); assertEquals(2, all.get()) }
}
