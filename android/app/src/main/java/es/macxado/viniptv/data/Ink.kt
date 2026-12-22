package es.macxado.viniptv.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Logos legibles sin ficha detrás. Muchos traen letras negras sobre transparencia, que se pierden sobre oscuro, o blancas, que se pierden sobre claro.
 *  Aclara solo las piezas oscuras sueltas o, con [light] (van sobre claro), oscurece las claras; lo que rodea a otro color (recuadros, contornos, sombras) se queda como está.
 *  Mismas cuentas que app/js/ink.js. La transformación de cada sistema está en sys/. */
private val LIN = DoubleArray(256) { val c = it / 255.0; if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4) }
private fun lum(c: Int) = .2126 * LIN[c shr 16 and 255] + .7152 * LIN[c shr 8 and 255] + .0722 * LIN[c and 255]
private fun top(c: Int) = max(c shr 16 and 255, max(c shr 8 and 255, c and 255))
private fun sat(c: Int) = top(c) - min(c shr 16 and 255, min(c shr 8 and 255, c and 255))

/** No se distingue de lo que tiene detrás. */
private fun lost(c: Int, light: Boolean) = if (light) lum(c) > (if (sat(c) >= 40) .62 else .5) else lum(c) < .08

/** Cambia [d] (ARGB) y devuelve si ha hecho falta. */
fun ink(d: IntArray, w: Int, h: Int, light: Boolean = false): Boolean {
    val n = w * h; val kind = ByteArray(n); val stack = IntArray(n); var clear = 0; var ink = 0
    // 0 transparente · 1 se pierde · 2 visible · 3 y 4 ya mirados
    for (i in 0 until n) { val a = d[i] ushr 24; if (a < 24) { clear++; continue }; ink++; kind[i] = if (lost(d[i], light)) 1 else if (a < 128) 0 else 2 }
    if (clear < n * .08 || ink == 0) return false               // sin transparencia: trae su propio fondo
    val got = IntArray(2); val dark = IntArray(2); var tints = 0; val all = ArrayList<Triple<Int, IntArray, Boolean>>()
    for (i in 0 until n) if (kind[i] == 1.toByte()) {           // cada pieza que se pierde, por separado
        var m = 0; var at = 0; var edge = 0; var touch = 0; var tint = 0; var sum = 0.0; stack[m++] = i; kind[i] = 3
        while (at < m) {
            val p = stack[at++]; val x = p % w; if (sat(d[p]) >= 40) tint++; sum += lum(d[p])
            for (k in 0..3) {
                val q = when (k) { 0 -> if (x > 0) p - 1 else -1; 1 -> if (x < w - 1) p + 1 else -1; 2 -> p - w; else -> p + w }
                when (if (q < 0 || q >= n) 0 else kind[q].toInt()) { 1 -> { kind[q] = 3; stack[m++] = q }; 0 -> edge++; 2 -> { edge++; touch++ } }
            }
        }
        val c = if (tint * 2 > m && (light || sum > m * .03)) 1 else 0; dark[c] += m; tints += tint
        if (touch <= edge * .45) all += Triple(c, stack.copyOf(m), touch <= edge * .12)
        for (k in 0 until m) kind[stack[k]] = 4
    }
    // Un logo casi entero de un color que se pierde puede traer bordes o brillos de otro tono: no es un recuadro.
    val whole = dark[0] + dark[1] >= ink * .85 && tints * 2 > dark[0] + dark[1]
    all.removeAll { !whole && !it.third }; all.forEach { got[it.first] += it.second.size }
    // Lo que apenas se ve cambia por piezas; un color que aún se distingue, solo si cambia en todo el logo.
    val tone = got[1] >= dark[1] * .9 && got[1] >= ink * .02; val black = got[0] >= ink * .01
    if (!tone && !black) return false
    for ((c, l) in all) if (if (c == 1) tone else black) for (p in l) {
        // Negros y grises pasan a claros, o blancos y grises a oscuros; azules y otros conservan el tono; entre medias, mezcla.
        val v = d[p]; val hi = top(v).coerceAtLeast(1); val m = ((sat(v) - 30) / 40.0).coerceIn(0.0, 1.0)
        fun one(x: Int) = (if (light) (275 - x) * (1 - m) + x * .7 * m else (240 - x) * (1 - m) + (x.toDouble() / hi * 166 + 89) * m).roundToInt().coerceIn(0, 255)
        d[p] = (v and 0xFF000000.toInt()) or (one(v shr 16 and 255) shl 16) or (one(v shr 8 and 255) shl 8) or one(v and 255)
    }
    return true
}
