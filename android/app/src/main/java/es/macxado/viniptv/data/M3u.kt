package es.macxado.viniptv.data

import java.net.URLDecoder

/** Lector M3U línea a línea. Separa canales, películas y series. */
class M3u {
    private class Cur(
        var n: String, var l: String = "", var e: String = "", var g: String = "", var num: Int = 0, var ua: String = "", var ck: String = "",
        var ct: String = "", var cs: String = "", var a: Int = 0, var ty: String = "",
    )
    private class Show(val id: String, val n: String, val l: String, val ua: String) { val eps = ArrayList<RawEpisode>() }

    val chans = ArrayList<Channel>(); val groups = ArrayList<Group>(); var epg = emptyList<String>(); var ok = false
    private val movieMap = LinkedHashMap<String, ArrayList<VodItem>>()
    private val seriesMap = LinkedHashMap<String, LinkedHashMap<String, Show>>()
    val movies: Map<String, List<VodItem>> get() = movieMap
    val series: Map<String, List<VodItem>> get() = seriesMap.mapValues { (_, m) -> m.values.map { VodItem(it.id, it.n, l = it.l, ua = it.ua, eps = it.eps) } }
    private val seen = HashSet<String>(); private val known = HashSet<String>()
    private var cur: Cur? = null; private var head = emptyMap<String, String>()

    fun line(raw: String) {
        val l = raw.trim().removePrefix("\uFEFF"); if (l.isEmpty()) return
        if (l[0] == '#') return tag(l)
        var c = cur; cur = null
        if (c == null) { if (!ok || !SCHEME.containsMatchIn(l)) return; c = Cur(l.substringAfterLast('/')) }
        var url = l; val bar = l.indexOf('|')           // url|User-Agent=…&Cookie=…
        if (bar > 0) {
            l.substring(bar + 1).split('&').forEach { kv ->
                val v = kv.substringAfter('=', "").let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
                when (kv.substringBefore('=').lowercase()) { "user-agent" -> c.ua = v; "cookie" -> c.ck = v }
            }
            url = l.substring(0, bar).trim()
        }
        item(c, url)
    }

    private fun tag(l: String) {
        val c = cur
        when {
            l.startsWith("#EXTINF") -> {
                ok = true
                val (h, name) = tail(l); val a = attrs(h)
                cur = Cur(
                    name.trim().ifEmpty { a["tvg-name"].orEmpty() }.ifEmpty { "Sin nombre" }, a["tvg-logo"] ?: a["logo"].orEmpty(), a["tvg-id"].orEmpty(), a["group-title"].orEmpty(),
                    (a["tvg-chno"] ?: a["channel-number"])?.toIntOrNull() ?: 0, a["user-agent"] ?: a["http-user-agent"].orEmpty(), "",
                    mode(a["catchup"] ?: a["catchup-type"]), a["catchup-source"].orEmpty(),
                    listOf("catchup-days", "tvg-rec", "timeshift").firstNotNullOfOrNull { a[it]?.toIntOrNull()?.takeIf { n -> n > 0 } } ?: 0,
                    (a["tvg-type"] ?: a["type"].orEmpty()).lowercase(),
                )
            }
            l.startsWith("#EXTM3U") -> {
                ok = true; head = attrs(l)
                (head["x-tvg-url"] ?: head["url-tvg"] ?: head["tvg-url"])?.let { u -> epg = u.split(',').map { it.trim() }.filter { it.startsWith("http", true) } }
            }
            c == null -> {}
            l.startsWith("#EXTGRP:", true) -> { if (c.g.isEmpty()) c.g = l.substring(8).trim() }
            l.startsWith("#EXTVLCOPT:", true) -> {
                val kv = l.substring(11).trim(); val v = kv.substringAfter('=', "").trim().trim('"')
                when (kv.substringBefore('=').lowercase()) { "http-user-agent" -> c.ua = v; "http-cookie", "http-cookies" -> c.ck = v }
            }
            l.startsWith("#EXTHTTP:", true) -> runCatching {
                json.decodeFromString<Map<String, String>>(l.substring(9).trim()).forEach { (k, v) -> when (k.lowercase()) { "user-agent" -> c.ua = v; "cookie" -> c.ck = v } }
            }
        }
    }

    private fun item(c: Cur, url: String) {
        val g = c.g.ifEmpty { "Sin grupo" }
        val isS = c.ty.startsWith("serie") || "/series/" in url; val isM = c.ty.startsWith("movie") || c.ty == "vod" || "/movie/" in url
        val live = c.ty == "live" || c.ty == "stream"
        if (!live && (isS || isM || VOD.containsMatchIn(url))) {
            val m = if (isM && !isS) null else EP.find(c.n) ?: EP2.find(c.n)
            if (m != null || isS) {
                val t = (m?.groupValues?.get(1) ?: c.n).trimEnd(' ', '-', '_', '.', ':').ifBlank { c.n }.trim()
                val s = seriesMap.getOrPut(g) { LinkedHashMap() }.getOrPut(t) { Show("s:$t", t, c.l, c.ua) }
                s.eps += RawEpisode(m?.groupValues?.get(2)?.toInt() ?: 1, m?.groupValues?.get(3)?.toInt() ?: (s.eps.size + 1), m?.groupValues?.get(4)?.trim().orEmpty(), url)
            } else movieMap.getOrPut(g) { ArrayList() } += VodItem("m:" + c.n, c.n, l = c.l, u = url, ua = c.ua, ck = c.ck)
            return
        }
        if (known.add(g)) groups += Group("g:$g", g)
        val k = c.n + "|" + c.e; var kk = k; var i = 2
        while (!seen.add(kk)) kk = k + "#" + i++
        val ct = c.ct.ifEmpty { mode(head["catchup"] ?: head["catchup-type"]) }; val cs = c.cs.ifEmpty { head["catchup-source"].orEmpty() }
        val arch = ct.isNotEmpty() || cs.isNotEmpty() || c.a > 0
        chans += Channel(
            kk, c.n, c.l, "g:$g", c.e, if (c.num > 0) c.num else chans.size + 1, u = url, ua = c.ua, ck = c.ck,
            a = if (arch) c.a.takeIf { it > 0 } ?: head["catchup-days"]?.toIntOrNull() ?: 7 else 0, ct = if (arch) ct.lowercase() else "", cs = if (arch) cs else "",
        )
    }

    companion object {
        /** «Sin archivo», dicho de varias maneras. */
        private fun mode(s: String?) = s.orEmpty().lowercase().let { if (it in setOf("0", "false", "no", "none", "disabled")) "" else it }
        private val SCHEME = Regex("^[a-z]+://", RegexOption.IGNORE_CASE)
        private val VOD = Regex("\\.(mp4|mkv|avi|mov|m4v|wmv|flv|mpg|mpeg|webm|divx)(\\?|$)", RegexOption.IGNORE_CASE)
        private val EP = Regex("^(.*?)[\\s._\\-]*(?:S|T)(\\d{1,2})\\s*[\\s._x\\-]*E(\\d{1,4})\\b[\\s._\\-:]*(.*)$", RegexOption.IGNORE_CASE)
        private val EP2 = Regex("^(.*?)[\\s._\\-]+(\\d{1,2})x(\\d{1,3})\\b[\\s._\\-:]*(.*)$", RegexOption.IGNORE_CASE)
        private val ATTR = Regex("([a-zA-Z0-9_\\-]+)\\s*=\\s*\"([^\"]*)\"")
        private fun attrs(s: String) = ATTR.findAll(s).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
        /** El nombre va tras la primera coma fuera de comillas. */
        private fun tail(l: String): Pair<String, String> {
            var q = false
            for (i in 8 until l.length) { if (l[i] == '"') q = !q else if (l[i] == ',' && !q) return l.substring(0, i) to l.substring(i + 1) }
            val i = l.lastIndexOf(','); return if (i > 0) l.substring(0, i) to l.substring(i + 1) else l to ""
        }
    }
}
