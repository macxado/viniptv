package es.macxado.viniptv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** Datos técnicos de un archivo de vídeo. Mismos campos y mismas cuentas que app/js/header.js. */
@Immutable @Serializable
data class Tech(val w: Int = 0, val h: Int = 0, val c: String = "", val hdr: String = "", val fps: Float = 0f, val a: List<Snd> = emptyList(), val s: List<String> = emptyList()) {
    /** Por el ancho además del alto: el cine panorámico recorta las franjas (1920 × 800 es 1080p). */
    val res get() = when { w >= 3200 || h >= 2000 -> "4K"; w >= 2300 || h >= 1300 -> "1440p"; w >= 1800 || h >= 1000 -> "1080p"; w >= 1200 || h >= 680 -> "720p"; h > 480 -> "576p"; h > 0 -> "480p"; else -> "" }
    val ch get() = a.maxOfOrNull { it.ch } ?: 0
    fun badges() = listOf(res, hdr, c, surround(ch).takeIf { ch > 2 }.orEmpty()).filter { it.isNotEmpty() }
}
@Immutable @Serializable data class Snd(val l: String = "", val c: String = "", val ch: Int = 0)
fun surround(n: Int) = when (n) { 0 -> ""; 1 -> "Mono"; 2 -> "Estéreo"; 6 -> "5.1"; 7 -> "6.1"; 8 -> "7.1"; else -> "$n canales" }

/** Calidad que indica el título: «[4K] …», «… 1080p». «HD» a secas no aclara cuál es. */
private val TAG = Regex("\\b(4k|uhd|2160p|1080p|fhd|720p|480p)\\b", RegexOption.IGNORE_CASE)
private val BOX = Regex("\\s*[\\[(](4k|uhd|2160p|1080p|fhd|720p|480p)[])]\\s*", RegexOption.IGNORE_CASE)
/** «4K-TOP - Título», «4K: Título». */
private val LEAD = Regex("^(4k|uhd|2160p|1080p|fhd|720p|480p)([- ][A-Z]{2,5})?\\s*(\\s-|[:|])\\s+", RegexOption.IGNORE_CASE)
fun titleRes(n: String) = when (TAG.find(n)?.value?.lowercase()) { null -> ""; "4k", "uhd", "2160p" -> "4K"; "1080p", "fhd" -> "1080p"; "720p" -> "720p"; else -> "480p" }
/** El título sin la etiqueta, que ya sale como insignia. */
fun titleOf(n: String) = LEAD.replace(BOX.replace(n, " ").trim(), "").trim().ifEmpty { n }

private val CODECS = listOf("hevc" to "HEVC", "hvc1" to "HEVC", "hev1" to "HEVC", "dvh" to "HEVC", "h265" to "HEVC", "avc" to "H.264", "h264" to "H.264", "av01" to "AV1", "av1" to "AV1", "vp9" to "VP9", "vp09" to "VP9", "mpeg2" to "MPEG-2",
    "mpeg4" to "MPEG-4", "mp4v" to "MPEG-4", "eac3" to "Dolby Digital+", "ec-3" to "Dolby Digital+", "ac3" to "Dolby Digital", "ac-3" to "Dolby Digital", "truehd" to "Dolby TrueHD", "dts" to "DTS", "aac" to "AAC", "mp4a" to "AAC",
    "mpeg/l3" to "MP3", "mp3" to "MP3", "mpeg/l2" to "MP2", "mp2" to "MP2", "opus" to "Opus", "flac" to "FLAC", "vorbis" to "Vorbis", "pcm" to "PCM")
fun codecName(s: String): String { val x = s.lowercase(); return CODECS.firstOrNull { it.first in x }?.second.orEmpty() }
private fun hdrName(transfer: Int, dolby: Boolean) = if (dolby) "Dolby Vision" else if (transfer == 16) "HDR" else if (transfer == 18) "HLG" else ""
fun fpsOf(f: Double): Float { val r = doubleArrayOf(23.976, 24.0, 25.0, 29.97, 30.0, 48.0, 50.0, 59.94, 60.0, 100.0, 120.0).minBy { kotlin.math.abs(it - f) }; return if (f !in 5.0..130.0) 0f else if (kotlin.math.abs(r - f) / f < .0006) r.toFloat() else (Math.round(f * 100) / 100f) }

private class Bytes(val d: ByteArray, val base: Long = 0) {
    val n get() = d.size
    fun u(i: Int) = if (i in d.indices) d[i].toInt() and 255 else 0
    fun num(i: Int, k: Int): Long { var v = 0L; for (j in 0 until k) v = v shl 8 or u(i + j).toLong(); return v }
    fun text(i: Int, k: Int) = String(d, i.coerceIn(0, n), k.coerceIn(0, (n - i).coerceAtLeast(0)), Charsets.UTF_8).trimEnd('\u0000')
    fun find(s: String, a: Int, b: Int): Int { val e = minOf(b, n) - s.length; var i = a; while (i <= e) { var k = 0; while (k < s.length && u(i + k) == s[k].code) k++; if (k == s.length) return i; i++ }; return -1 }
}

/** Lee solo la cabecera. [part] entrega hasta [Int] bytes desde una posición; un .mp4 puede necesitar tres o cuatro trozos. */
suspend fun readHeader(part: suspend (Long, Int) -> ByteArray): Tech? {
    val b = Bytes(part(0, 131_072))
    val t = when {
        b.num(0, 4) == 0x1A45DFA3L -> mkv(b, part)
        b.find("ftyp", 4, 8) == 4 -> mp4(b, part)
        b.text(0, 4) == "RIFF" && b.text(8, 3) == "AVI" -> b.find("avih", 0, b.n).takeIf { it > 0 }?.let { i -> Tech(b.u(i + 40) + (b.u(i + 41) shl 8), b.u(i + 44) + (b.u(i + 45) shl 8)) }
        else -> null
    }
    return t?.takeIf { it.h in 1..9000 && it.w in 1..16000 }
}

/* Matroska: identificador y tamaño de longitud variable. */
private suspend fun mkv(b0: Bytes, part: suspend (Long, Int) -> ByteArray): Tech? {
    var b = b0
    fun each(from: Int, to: Int, f: (Long, Int, Int) -> Unit) {
        var i = from
        while (i < to && i < b.n) {
            val a = Integer.numberOfLeadingZeros(b.u(i)) - 23; if (a !in 1..4) return; val id = b.num(i, a); i += a
            val k = Integer.numberOfLeadingZeros(b.u(i)) - 23; if (k !in 1..8) return; val len = b.num(i, k) and ((1L shl 7 * k) - 1); i += k
            val open = len == (1L shl 7 * k) - 1; val end = if (open || len > Int.MAX_VALUE / 2 || i + len > to) to else i + len.toInt()
            f(id, i, end); i = end
        }
    }
    var v: Tech? = null; val au = ArrayList<Snd>(); val su = ArrayList<String>()
    fun track(i: Int, e: Int) {
        var type = 0L; var codec = ""; var lang = ""; var name = ""; var ns = 0L; var w = 0; var h = 0; var ch = 0; var tr = 0; var dv = false
        each(i, e) { id, p, q -> val n = q - p; when (id) {
            0x83L -> type = b.num(p, n); 0x86L -> codec = b.text(p, n); 0x22B59CL -> if (lang.isEmpty()) lang = b.text(p, n); 0x22B59DL -> lang = b.text(p, n); 0x536EL -> name = b.text(p, n); 0x23E383L -> ns = b.num(p, n)
            0xE0L -> each(p, q) { x, r, s -> when (x) { 0xB0L -> w = b.num(r, s - r).toInt(); 0xBAL -> h = b.num(r, s - r).toInt(); 0x55B0L -> each(r, s) { y, g, z -> if (y == 0x55BAL) tr = b.num(g, z - g).toInt() } } }
            0xE1L -> each(p, q) { x, r, s -> if (x == 0x9FL) ch = b.num(r, s - r).toInt() }
            0x41E4L -> each(p, q) { x, r, s -> if (x == 0x41E7L && b.num(r, s - r) in listOf(0x64766343L, 0x64767643L, 0x64767743L)) dv = true }
        } }
        when (type) { 1L -> if (v == null) v = Tech(w, h, codecName(codec), hdrName(tr, dv), if (ns > 0) fpsOf(1e9 / ns) else 0f); 2L -> au += Snd(tongue(lang, name), codecName(codec), ch.coerceAtLeast(1)); 17L -> su += tongue(lang, name) }
    }
    fun tracks(p: Int, q: Int) = each(p, q) { y, r, s -> if (y == 0xAEL) track(r, s) }
    var far = 0L                                                // algunos guardan las pistas más adelante; el índice inicial dice dónde
    each(0, b.n) { id, i, e -> if (id == 0x18538067L) each(i, e) { x, p, q -> if (x == 0x1654AE6BL) tracks(p, q) else if (x == 0x114D9B74L) each(p, q) { y, r, s -> if (y == 0x4DBBL) {
        var what = 0L; var pos = 0L; each(r, s) { z, g, o -> if (z == 0x53ABL) what = b.num(g, o - g) else if (z == 0x53ACL) pos = b.num(g, o - g) }; if (what == 0x1654AE6BL) far = i + pos } } } }
    if (v == null && far > 0) { b = Bytes(part(far, 65_536)); each(0, b.n) { x, p, q -> if (x == 0x1654AE6BL) tracks(p, q) } }
    return v?.copy(a = au.distinct(), s = su.filter { it.isNotEmpty() }.distinct())
}
/** Idioma de una pista. El nombre distingue el español de España del de América. */
fun tongue(lang: String, name: String = ""): String { val l = langName(lang); return if (l == "Español" && (Regex("latin|hispano|m[eé]xic", RegexOption.IGNORE_CASE).containsMatchIn(name) || Regex("^es-(419|mx|ar|co|cl|pe|us)", RegexOption.IGNORE_CASE).containsMatchIn(lang))) "Español latino" else l }

/* MP4: cajas de tamaño y nombre. Las tablas de cada pista ocupan mucho, así que se salta de una a otra. */
private suspend fun mp4(b0: Bytes, part: suspend (Long, Int) -> ByteArray): Tech? {
    var b = b0
    suspend fun at(p: Long, need: Int) { if (p < b.base || p + need > b.base + b.n) b = Bytes(part(p, 65_536), p) }
    suspend fun box(p: Long): Triple<String, Long, Int>? { at(p, 16); val i = (p - b.base).toInt(); if (i + 8 > b.n) return null; val n = b.num(i, 4); return if (n == 1L) Triple(b.text(i + 4, 4), b.num(i + 8, 8), 16) else if (n < 8) null else Triple(b.text(i + 4, 4), n, 8) }
    var p = 0L; var moov = -1L; var end = 0L
    for (k in 0 until 12) { val (t, n, hd) = box(p) ?: break; if (t == "moov") { moov = p + hd; end = p + n; break }; p += n }
    if (moov < 0) return null
    var v: Tech? = null; val au = ArrayList<Snd>(); val su = ArrayList<String>(); p = moov
    for (k in 0 until 24) {
        if (p >= end) break; val (t, n, _) = box(p) ?: break
        if (t == "trak") {
            at(p, minOf(n, 6000L).toInt()); val i = (p - b.base).toInt(); val e = minOf(i + n, b.n.toLong()).toInt()
            val md = b.find("mdhd", i, e); val hd = b.find("hdlr", i, e); val sd = b.find("stsd", i, e)
            if (md > 0 && hd > 0 && sd > 0) {
                val v1 = b.u(md + 4) == 1; val scale = b.num(md + if (v1) 24 else 16, 4); val lc = b.num(md + if (v1) 36 else 24, 2).toInt(); val lang = if (lc == 0 || lc > 0x7FFF) "" else CharArray(3) { ((lc shr (10 - it * 5) and 31) + 96).toChar() }.concatToString()
                val s = sd + 12; val fmt = b.text(s + 4, 4); val se = minOf(e, s + b.num(s, 4).toInt())     // primera entrada de stsd
                when (b.text(hd + 12, 4)) {
                    "vide" -> if (v == null) {
                        val c = b.find("colr", s, se); val dv = fmt.startsWith("dv") || b.find("dvcC", s, se) > 0 || b.find("dvvC", s, se) > 0; val st = b.find("stts", sd, e); var cnt = 0L; var dur = 0L
                        if (st > 0) for (x in 0 until b.num(st + 8, 4).coerceAtMost(200).toInt()) { val o = st + 12 + x * 8; if (o + 8 > e) break; cnt += b.num(o, 4); dur += b.num(o, 4) * b.num(o + 4, 4) }
                        v = Tech(b.num(s + 32, 2).toInt(), b.num(s + 34, 2).toInt(), codecName(fmt), hdrName(if (c > 0 && b.text(c + 4, 3) == "ncl") b.num(c + 10, 2).toInt() else 0, dv), if (dur > 0) fpsOf(scale.toDouble() * cnt / dur) else 0f)
                    }
                    "soun" -> au += Snd(tongue(lang), codecName(fmt), b.num(s + 24, 2).toInt().let { x -> if (x == 2 && b.find("dac3", s, se).let { q -> q > 0 && b.u(q + 5) shr 3 and 7 == 7 } ) 6 else x })
                    "sbtl", "subt", "text" -> tongue(lang).takeIf { it.isNotEmpty() }?.let { su += it }
                }
            }
        }
        p += n
    }
    return v?.copy(a = au.distinct(), s = su.distinct())
}
