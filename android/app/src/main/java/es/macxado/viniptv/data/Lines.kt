package es.macxado.viniptv.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Las conexiones de lo que se está viendo. [cut] las cierra en el acto, también a media lectura: el reproductor puede tardar segundos en darse
 * cuenta si el servidor calla, y mientras tanto la conexión de la cuenta sigue ocupada. Una vez cortada no abre ninguna más.
 */
class Line : Interceptor {
    private val calls = ConcurrentHashMap.newKeySet<Call>(); @Volatile var off = false; private set
    override fun intercept(chain: Interceptor.Chain): Response { val c = chain.call(); if (off) throw IOException("cerrado"); calls += c; if (calls.size > 60) calls.remove(calls.first())
        if (off) throw IOException("cerrado"); return chain.proceed(chain.request()) }
    fun cut() { off = true; calls.forEach { it.cancel() }; calls.clear() }
}

/** Consultas y descargas de listas y guías. Al salir de la app se cortan en el acto; mientras no se vuelve no se pide nada y, al volver, se repite lo que quedó a medias. */
class Gate {
    private val away = MutableStateFlow(false); private val calls = ConcurrentHashMap.newKeySet<Call>(); @Volatile private var turn = 0
    /** Cada petición a un proveedor: dirección, qué ha contestado, cuántos bytes y si la app la ha dado por buena. */
    @Volatile var heard: ((String, Reply, Long) -> Unit)? = null
    /** Devuelve cuántas había. */
    fun shut(): Int { away.value = true; turn++; val l = calls.toList(); l.forEach { it.cancel() }; return l.size }
    val off get() = away.value
    fun open() { away.value = false }
    suspend fun <T> stay(f: suspend () -> T): T { while (true) { away.first { !it }; val t = turn; try { return f() } catch (e: IOException) { currentCoroutineContext().ensureActive(); if (t == turn) throw e } } }
    fun <T> hold(c: Call, f: (Call) -> T): T { calls += c; if (away.value) c.cancel(); try { return f(c) } finally { calls -= c } }
}
