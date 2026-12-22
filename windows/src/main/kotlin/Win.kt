package es.macxado.viniptv.sys

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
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
    private fun hwnd(w: java.awt.Window) = WinDef.HWND(Native.getWindowPointer(w))
    private const val FRAME = 0x00CF0000; private var before: WinUser.WINDOWPLACEMENT? = null; private var after: WinUser.WINDOWPLACEMENT? = null      // WS_OVERLAPPEDWINDOW: título, bordes y botones
    /** Pantalla completa como la de un navegador: la misma ventana, sin marco y del tamaño de la pantalla en que está. La de Java es exclusiva: se minimiza al pulsar en otra pantalla. */
    fun full(w: java.awt.Window, on: Boolean) { runCatching {
        val u = User32.INSTANCE; val h = hwnd(w); val style = u.GetWindowLong(h, WinUser.GWL_STYLE); val redo = WinUser.SWP_FRAMECHANGED or WinUser.SWP_NOOWNERZORDER or WinUser.SWP_NOZORDER
        if (on && before == null) {
            val p = WinUser.WINDOWPLACEMENT(); val i = WinUser.MONITORINFO(); if (!u.GetWindowPlacement(h, p).booleanValue() || !u.GetMonitorInfo(u.MonitorFromWindow(h, WinUser.MONITOR_DEFAULTTONEAREST), i).booleanValue()) return
            before = p; val r = i.rcMonitor; still(h, true)
            // Maximizada no vale: Windows no cambiaría su tamaño al salir y volver a entrar, y Java no volvería a medir el dibujo (barras blancas). Pasa a normal, ya con el tamaño de la pantalla.
            if (p.showCmd == WinUser.SW_SHOWMAXIMIZED) { val q = WinUser.WINDOWPLACEMENT(); u.GetWindowPlacement(h, q); q.showCmd = WinUser.SW_SHOWNORMAL; q.rcNormalPosition = r; u.SetWindowPlacement(h, q) }
            u.SetWindowLong(h, WinUser.GWL_STYLE, u.GetWindowLong(h, WinUser.GWL_STYLE) and FRAME.inv()); u.SetWindowPos(h, null, r.left, r.top, r.right - r.left, r.bottom - r.top, redo); still(h, false)
        } else if (!on) before?.let { before = null; after = it; still(h, true); u.SetWindowLong(h, WinUser.GWL_STYLE, style or FRAME); u.SetWindowPlacement(h, it); u.SetWindowPos(h, null, 0, 0, 0, 0, redo or WinUser.SWP_NOMOVE or WinUser.SWP_NOSIZE); still(h, false) }
    }.onFailure { Log.add("Pantalla completa", it) } }
    /** Sin la animación de Windows al maximizar o restaurar: se vería la ventana encoger y crecer. */
    private fun still(h: WinDef.HWND, on: Boolean) { runCatching { dwm?.DwmSetWindowAttribute(h.pointer, 3, IntByReference(if (on) 1 else 0), 4) } }
    /** Un instante después de salir: el cambio de marco puede llegar tarde y dejar la ventana con el tamaño de la pantalla. */
    fun settle(w: java.awt.Window) { runCatching { after?.let { after = null; val now = WinUser.WINDOWPLACEMENT(); User32.INSTANCE.GetWindowPlacement(hwnd(w), now); if (before == null && !(it.showCmd == WinUser.SW_SHOWMAXIMIZED && now.showCmd == it.showCmd)) User32.INSTANCE.SetWindowPlacement(hwnd(w), it) } } }
    private var again = 0; private val seen = java.util.WeakHashMap<java.awt.Window, String>()
    /** Pinta la ventana entera otra vez. Al cambiar de tamaño, Windows borra el fondo a veces después de que se dibuje: con la pantalla quieta se quedaría en blanco o en negro. */
    fun paint(w: java.awt.Window) { runCatching { canvases(w).forEach { (it.parent as? org.jetbrains.skiko.SkiaLayer)?.needRedraw() } } }
    /** Al pasar a una pantalla con otra escala, Java cambia el tamaño de la ventana pero no el del dibujo de dentro (JDK-8296633): sobra un borde o falta un trozo. Si no coinciden, se le obliga a medirlo otra vez; si ni así, se mueve un píxel el borde de la ventana, que es lo que se haría a mano. */
    fun fit(w: java.awt.Window): Boolean = runCatching {
        val u = User32.INSTANCE; val h = hwnd(w); val all = WinDef.RECT(); if (!u.GetClientRect(h, all) || all.right <= 0) return false
        val name = CharArray(32); var c = u.GetWindow(h, WinDef.DWORD(5)); var off = false
        while (c != null) { val n = u.GetClassName(c, name, 32); if (String(name, 0, n) == "SunAwtCanvas") { val r = WinDef.RECT(); u.GetClientRect(c, r); off = kotlin.math.abs(r.right - all.right) > 3 || kotlin.math.abs(r.bottom - all.bottom) > 3 }; c = u.GetWindow(c, WinDef.DWORD(2)) }
        if (off && again > 0 && WinUser.WINDOWPLACEMENT().also { u.GetWindowPlacement(h, it) }.showCmd != WinUser.SW_SHOWMAXIMIZED) { val r = WinDef.RECT(); u.GetWindowRect(h, r); val keep = WinUser.SWP_NOMOVE or WinUser.SWP_NOZORDER or WinUser.SWP_NOACTIVATE; u.SetWindowPos(h, null, 0, 0, r.right - r.left, r.bottom - r.top - 1, keep); u.SetWindowPos(h, null, 0, 0, r.right - r.left, r.bottom - r.top, keep) }
        val size = "${all.right}×${all.bottom}"; if (seen.put(w, size) != size) paint(w)
        again = if (off) again + 1 else 0; if (off) { w.invalidate(); w.validate() }; if (off) canvases(w).forEach { val b = it.bounds; it.setBounds(b.x, b.y, b.width + 1, b.height + 1); it.bounds = b; it.parent?.repaint() }
        off
    }.getOrDefault(false)
    /** Lleva una ventana sin marco detrás del ratón. En Windows, en píxeles de verdad: así también cruza entre pantallas con distinta escala. */
    class Grab(private val w: java.awt.Window) {
        private fun mouse() = if (WINDOWS) WinDef.POINT().also { User32.INSTANCE.GetCursorPos(it) }.let { java.awt.Point(it.x, it.y) } else java.awt.MouseInfo.getPointerInfo().location
        private val h = if (WINDOWS) hwnd(w) else null; private val from = mouse(); private var moved = false
        private val at = if (h != null) WinDef.RECT().also { User32.INSTANCE.GetWindowRect(h, it) }.let { java.awt.Point(it.left, it.top) } else w.location
        /** Mueve la ventana y dice si ya es un arrastre: un clic con el pulso algo flojo no lo es. */
        fun drag(): Boolean { val p = mouse(); if (!moved && from.distance(p) < 5) return false; moved = true; val x = at.x + p.x - from.x; val y = at.y + p.y - from.y
            if (h != null) User32.INSTANCE.SetWindowPos(h, null, x, y, 0, 0, WinUser.SWP_NOSIZE or WinUser.SWP_NOZORDER or WinUser.SWP_NOACTIVATE) else w.setLocation(x, y); return true }
    }
    private fun canvases(c: java.awt.Container): List<java.awt.Component> = c.components.flatMap { if (it is java.awt.Canvas) listOf(it) else if (it is java.awt.Container) canvases(it) else emptyList() }
    /** La pantalla no se apaga ni salta el salvapantallas mientras hay vídeo. Al transmitir solo se evita la suspensión. Se llama siempre desde el mismo hilo. */
    fun awake(on: Boolean, screen: Boolean = true) { runCatching { kernel?.SetThreadExecutionState(if (on) (if (screen) 0x80000003 else 0x80000001).toInt() else 0x80000000.toInt()) } }
    fun still(): Boolean = runCatching { val v = IntByReference(1); user?.SystemParametersInfoW(0x1042, 0, v, 0); v.value == 0 }.getOrDefault(false)
}
