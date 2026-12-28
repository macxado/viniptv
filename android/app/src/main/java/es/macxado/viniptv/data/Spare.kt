package es.macxado.viniptv.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/**
 * Guía de reserva para los canales de España: muchas listas traen la suya con un solo día, o sin los de deportes.
 * Es pública (EPG dobleM, en GitHub), trae siete días y se casa por el nombre del canal. Nunca sustituye a la de la lista: solo sigue donde acaba.
 */
class Spare(private val store: Store, private val src: Source, private val net: Net) {
    @Volatile private var map: Map<String, List<Programme>> = emptyMap(); private val joined = ConcurrentHashMap<String, Pair<List<Programme>, List<Programme>>>()
    private var tried = 0L; private var at = 0L

    fun clear() { map = emptyMap(); joined.clear(); tried = 0; at = 0 }
    /** Lo que da la lista ([own]) y, desde donde acaba, lo de la reserva. */
    fun fill(ch: Channel, own: List<Programme>): List<Programme> {
        val more = map[ch.k] ?: return own; if (own.isEmpty()) return more
        joined[ch.k]?.let { if (it.first === own) return it.second }
        return join(own, more).also { joined[ch.k] = own to it }
    }
    /** Verdadero si hay algo nuevo que enseñar. */
    suspend fun load(p: Playlist): Boolean {
        val now = System.currentTimeMillis(); if (!store.settings.epgFill || now - at in 0..LIFE) return false
        val chans = src.live?.chans.orEmpty(); val lands = src.lands(); val here = lands.values.any { it > 0 }
        // Lo de arriba es estado de la pantalla y se lee en su hilo; desde aquí, aparte: hay listas con 50.000 canales.
        return withContext(Dispatchers.Default) {
        val keys = chans.mapNotNull { c -> Football.place(c.n, lands[c.g] ?: 0).takeIf { it > 0 || it == 0 && !here }?.let { c.k to listOf(key(c.n), key(c.e)).filter { it.isNotEmpty() } } }.filter { it.second.isNotEmpty() }
        val all = keys.flatMapTo(HashSet()) { it.second }; if (KNOWN.count { it in all } < 3) return@withContext false
        fun put(m: Map<String, List<Programme>>) { map = keys.mapNotNull { (k, l) -> l.firstNotNullOfOrNull { m[it] }?.let { k to it } }.toMap(); joined.clear() }
        val id = p.id + "-reserva"; val old = store.get(id, Saved.serializer()); val news = old != null && old.t != at; if (old != null && news) { put(old.map); at = old.t }
        if (now - at in 0..LIFE || now - tried < 1_800_000) return@withContext news
        tried = now
        try {
            val x = net.stream(URL, "VINIPTV") { Xmltv(emptyList(), 7, 0, now, all, ::label).read(it) }
            val m = x.alias.mapNotNull { (k, v) -> x.map[v]?.let { k to it } }.toMap(); if (m.isEmpty()) return@withContext news
            put(m); at = now; store.put(id, Saved.serializer(), Saved(now, m)); Log.note("Guía de reserva: ${m.values.sumOf { it.size }} programas de ${m.size} canales"); true
        } catch (e: CancellationException) { tried = 0; throw e } catch (e: Exception) { Log.add("Guía de reserva", e); news } }
    }
    @Serializable private class Saved(val t: Long, val map: Map<String, List<Programme>>)

    companion object {
        private const val LIFE = 12 * 3_600_000L
        const val URL = "https://raw.githubusercontent.com/davidmuma/EPG_dobleM/master/guiatv.xml"
        /** Con menos de tres de estos, la lista no es de España y no se descarga nada. */
        private val KNOWN = setOf("la1", "la2", "antena3", "cuatro", "telecinco", "lasexta", "teledeporte", "mlaliga", "mdeportes", "mvamos", "daznlaliga", "dazn1", "gol")
        private val FOREIGN = Regex("^\\s*[A-Za-z]{2}\\s*[|·]"); private val TAIL = Regex("\\((or|[a-z]|\\d)\\)|\\[[^\\]]*]")
        /** Los de otros países llevan delante sus siglas: aquí no cuentan. */
        fun label(s: String) = if (FOREIGN.containsMatchIn(s)) "" else key(s)
        /** El mismo canal, lo escriba como lo escriba cada lista: «M. La Liga TV 2 HD 1080 (B)», «ES| M+ LALIGA 2 FHD» y «M+ LaLiga 2». */
        fun key(s: String): String {
            var w = " " + bare(s).replace(TAIL, " ").replace(Regex("[^a-z0-9+]+"), " ").trim() + " "
            w = w.replace(Regex("^ (movistar ?plus ?\\+?|movistar ?\\+?|m ?\\+|m(?= ))"), " m ").replace(Regex(" +"), " ")
            w = w.replace(" la liga", " laliga").replace("smartbank", "hypermotion").replace("laligatv", "laliga").replace("laliga tv", "laliga").replace("hypermotiontv", "hypermotion").replace("hypermotion tv", "hypermotion").replace(" liga campeones ", " liga de campeones ").replace(" m dazn", " dazn").replace(Regex(" (es|esp|spain|espana) $"), " ")
            return w.replace(" ", "").replace("+", "").let { SAME[it] ?: it }
        }
        private val SAME = mapOf("eurosport" to "eurosport1", "golplay" to "gol", "goltv" to "gol", "vamos" to "mvamos", "mellasvamos" to "mvamos3", "ellasvamos" to "mvamos3", "hypermotion" to "laligahypermotion", "hypermotion2" to "laligahypermotion2", "mlaliga1" to "mlaliga", "daznlaliga1" to "daznlaliga", "mligadecampeones1" to "mligadecampeones", "mdeportes1" to "mdeportes", "mvamos1" to "mvamos", "tdp" to "teledeporte")
        /** Sigue donde acaba [own]. Si el último programa de [own] se cruza con el siguiente, se recorta. */
        fun join(own: List<Programme>, more: List<Programme>): List<Programme> {
            val end = own.last().end; val i = more.indexOfFirst { it.end > end + 600_000 }; if (i < 0) return own; val from = more[i].start
            return own.mapNotNull { if (it.start >= from) null else if (it.end > from) it.copy(end = from) else it } + more.subList(i, more.size)
        }
    }
}
