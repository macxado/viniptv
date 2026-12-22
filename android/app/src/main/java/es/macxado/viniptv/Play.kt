package es.macxado.viniptv

import es.macxado.viniptv.data.Attempt
import es.macxado.viniptv.data.Channel
import es.macxado.viniptv.data.Copy
import es.macxado.viniptv.data.Episode
import es.macxado.viniptv.data.Playlist
import es.macxado.viniptv.data.Programme
import es.macxado.viniptv.data.VodItem

/* Lo que se reproduce y en qué estado está. Lo comparten todos los reproductores; cada sistema tiene su Playback. */

enum class Mode { LIVE, ARCHIVE, VOD }
enum class PState { IDLE, OPENING, PLAYING, PAUSED, BUFFERING, RETRY, ERROR, ENDED }

/** Lo que se reproduce bajo demanda, con la cola de episodios si es una serie. */
data class VodPlay(val id: String, val title: String, val sub: String, val kind: String, val item: VodItem, val dur: Long = 0, val queue: List<Episode> = emptyList(), val qi: Int = 0) {
    val next get() = queue.getOrNull(qi + 1)
    val ep get() = queue.getOrNull(qi)
}
data class Play(
    val mode: Mode, val list: Playlist, val name: String, val logo: String, val urls: List<Attempt>, val ua: String, val cookie: String = "",
    val channel: Channel? = null, val prog: Programme? = null, val vod: VodPlay? = null, val start: Long = 0,
    /** De dónde sale el vídeo cuando no es del canal elegido, sino de otra copia. */
    val via: Copy? = null,
)
/** Tipos de pista, con los valores de Media3. */
const val AUDIO = 1; const val TEXT = 3

/** Fotogramas por segundo reales, sacados de las marcas de tiempo del vídeo antes de decodificarlo: los canales TS casi nunca los declaran,
 *  y contar los que se pintan engaña en un equipo lento, que se salta algunos. */
class FpsMeter { private val t = ArrayDeque<Long>(); private var n = 0; private var last = 0L
    /** [us] es la marca del fotograma, en orden de decodificación (los B llegan desordenados). Devuelve la medida cada 24, o nulo. */
    fun add(us: Long): Float? { if (kotlin.math.abs(us - last) > 1_000_000) { t.clear(); n = 0 }; last = us
        if (us in t) return null; t += us; if (t.size > 96) t.removeFirst(); if (++n < 48 || n % 24 != 0) return null
        // Los extremos se descartan: ahí pueden faltar vecinos que aún no han llegado o que ya salieron.
        val s = t.sorted().let { it.subList(8, it.size - 8) }.zipWithNext { a, b -> b - a }; val mid = s.sorted()[s.size / 2]; val ok = s.filter { kotlin.math.abs(it - mid) < mid * .2 }; val f = 1e6 / ok.average()
        return (RATES.minBy { kotlin.math.abs(it - f) }.takeIf { kotlin.math.abs(it - f) / f < .02 } ?: (Math.round(f * 10) / 10.0)).toFloat() }
    companion object { private val RATES = doubleArrayOf(23.976, 24.0, 25.0, 29.97, 30.0, 48.0, 50.0, 59.94, 60.0, 100.0, 120.0) }
}
fun fpsText(f: Float) = java.text.DecimalFormat("0.###", java.text.DecimalFormatSymbols(java.util.Locale.GERMANY)).format(f.toDouble()) + " fps"
