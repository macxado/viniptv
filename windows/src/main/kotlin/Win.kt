package es.macxado.viniptv.sys

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import es.macxado.viniptv.data.Log

/** Las pocas llamadas directas a Windows. Ninguna es imprescindible: si falla, la app sigue. */
object Win {
    private interface Dwm : StdCallLibrary { fun DwmSetWindowAttribute(h: Pointer, attr: Int, v: IntByReference, n: Int): Int }
    private interface Kernel : StdCallLibrary { fun SetThreadExecutionState(f: Int): Int }
    private interface User : StdCallLibrary { fun SystemParametersInfoW(a: Int, b: Int, v: IntByReference, w: Int): Boolean }
    private inline fun <reified T : StdCallLibrary> lib(n: String): T? = runCatching { Native.load(n, T::class.java) }.onFailure { Log.add("Windows: $n", it) }.getOrNull()
    private val dwm by lazy { lib<Dwm>("dwmapi") }; private val kernel by lazy { lib<Kernel>("kernel32") }; private val user by lazy { lib<User>("user32") }

    /** Barra de título oscura (Windows 10) y del color del tema (Windows 11). */
    fun title(w: java.awt.Window, dark: Boolean, argb: Int) { runCatching {
        val h = Native.getWindowPointer(w); fun put(a: Int, v: Int) = dwm?.DwmSetWindowAttribute(h, a, IntByReference(v), 4)
        put(20, if (dark) 1 else 0); put(35, (argb and 255 shl 16) or (argb and 0xFF00) or (argb shr 16 and 255))
    } }
    /** La pantalla no se apaga ni salta el salvapantallas mientras hay vídeo. Al transmitir solo se evita la suspensión. Se llama siempre desde el mismo hilo. */
    fun awake(on: Boolean, screen: Boolean = true) { runCatching { kernel?.SetThreadExecutionState(if (on) (if (screen) 0x80000003 else 0x80000001).toInt() else 0x80000000.toInt()) } }
    fun still(): Boolean = runCatching { val v = IntByReference(1); user?.SystemParametersInfoW(0x1042, 0, v, 0); v.value == 0 }.getOrDefault(false)
}
