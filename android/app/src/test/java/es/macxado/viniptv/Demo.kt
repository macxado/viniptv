package es.macxado.viniptv

import coil3.request.transformations
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Looper
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import es.macxado.viniptv.data.*
import okhttp3.OkHttpClient
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.util.Base64

/** Proveedor inventado: responde como un panel Xtream, sin salir a la red. */
class DemoNet(var fail: Int = 0) : Net {
    override suspend fun part(url: String, ua: String, from: Long, max: Int) = Mkv.film().let { if (from >= it.size) ByteArray(0) else it.copyOfRange(from.toInt(), minOf(it.size, from.toInt() + max)) }
    val asked = java.util.Collections.synchronizedList(ArrayList<Pair<String, String>>())
    override suspend fun <T> stream(url: String, ua: String, prog: ((Long, Long) -> Unit)?, read: (InputStream) -> T): T {
        asked += url to ua; if (fail > 0) throw NetError("El servidor rechazó el acceso (HTTP $fail)", fail)
        return read(ByteArrayInputStream(body(url).toByteArray()))
    }
    private fun body(u: String): String {
        val act = Regex("action=(\\w+)").find(u)?.groupValues?.get(1).orEmpty(); fun q(k: String) = Regex("$k=(\\w+)").find(u)?.groupValues?.get(1)
        fun cats(l: List<String>, b: Int) = l.mapIndexed { i, n -> """{"category_id":"${b + i}","category_name":"$n"}""" }.joinToString(",", "[", "]")
        return when (act) {
            "" -> if ("player_api" in u) """{"user_info":{"auth":1,"status":"Active","exp_date":"1830000000","max_connections":"2","active_cons":1,"allowed_output_formats":["m3u8","ts"]},"server_info":{"timestamp_now":1700000000,"time_now":"2023-11-14 23:13:20"}}""" else ""
            "get_live_categories" -> cats(listOf("Generalistas", "Deportes", "Cine", "Infantil", "Documentales", "Música", "Noticias"), 10)
            "get_live_streams" -> (0 until 84).joinToString(",", "<br>Aviso de PHP\n[", "]") { i -> """{"num":${i + 1},"name":"${NAMES[i % 12]}${if (i > 11) " ${i / 12 + 1}" else ""}","stream_id":${1000 + i},"stream_icon":"${if (i % 7 != 5) "http://x/logo/${i % 12}.png" else ""}","epg_channel_id":null,"category_id":"${10 + i % 7}","tv_archive":${if (i % 3 == 0) 1 else 0},"tv_archive_duration":"7","custom":{"a":[1]}}""" }
            "get_short_epg" -> epg(q("stream_id")!!.toInt() - 1000); "get_simple_data_table" -> epg(q("stream_id")!!.toInt() - 1000, 4)
            "get_vod_categories" -> cats(listOf("Estrenos", "Drama", "Aventura", "Comedia"), 30)
            "get_vod_streams" -> (0 until 24).joinToString(",", "[", "]") { i -> """{"stream_id":${5000 + i},"name":"${FILMS[i % 12]}${if (i > 11) " II" else ""}","stream_icon":"http://x/poster/$i.jpg","rating":"${5 + i % 5}.${i % 10}","year":"${2010 + i % 15}","container_extension":"mkv"}""" }
            "get_series_categories" -> cats(listOf("Suspense", "Costa"), 50)
            "get_series" -> (0 until 9).joinToString(",", "[", "]") { i -> """{"series_id":${700 + i},"name":"${listOf("Costa Norte", "El Archivo", "Guardianes del puerto", "Marea baja", "La lonja", "Bruma", "Sal", "Ría abajo", "Faro 9")[i]}","cover":"http://x/poster/${40 + i}.jpg","rating":"8.1","releaseDate":"2023-02-01"}""" }
            "get_vod_info" -> """{"info":{"plot":"Cuando el último barco de la temporada no vuelve a puerto, la hija del patrón revisa sus cuadernos y descubre que llevaba años señalando un lugar que no aparece en ninguna carta náutica.","genre":"Drama, Misterio","cast":"Carme Outeiro, Xoán Prieto, Lola Baamonde","director":"Marta Rial","youtube_trailer":"https://www.youtube.com/watch?v=abcdefghijk","releasedate":"2024-05-02","duration_secs":6840,"backdrop_path":["http://x/fondo/1.jpg"]},"movie_data":{"container_extension":"mp4"}}""".let { t -> if (q("vod_id") == "5006") t.replace("\"plot\":\"", "\"plot\":\"" + "La costa guarda más historias de las que caben en un cuaderno, y cada una empieza con la misma luz en el horizonte. ".repeat(6)) else t }
            "get_series_info" -> """{"info":{"plot":"Una patrulla costera investiga los naufragios que nadie quiere recordar.","genre":"Suspense","backdrop_path":"http://x/fondo/2.jpg"},"episodes":{${(1..3).joinToString(",") { s -> "\"$s\":" + (1..8).joinToString(",", "[", "]") { e -> """{"id":"${s * 100 + e}","episode_num":$e,"season":$s,"title":"Costa Norte - S0${s}E0$e - ${EPIS[(e + s) % 8]}","container_extension":"mkv","info":{"duration_secs":${2700 + e * 60},"plot":"Un hallazgo en la playa obliga a reabrir el caso."}}""" } }}}}"""
            else -> "[]"
        }
    }
    private fun epg(id: Int, past: Int = 0): String {
        val h = 1800; val now = System.currentTimeMillis() / 1000; var t = now / h * h - h * 8 - id % 3 * 600 - past * 86_400
        return (0 until 40 + past * 28).joinToString(",", """{"epg_listings":[""", "]}") { i -> val d = listOf(h, 2 * h, 3 * h / 2, 3 * h)[(i * 7 + id) % 4]; val s = t; t += d
            """{"start_timestamp":"$s","stop_timestamp":"$t","title":"${b(PROGS[(i * 5 + id * 3) % PROGS.size])}","description":"${b("Un recorrido por la costa y sus oficios, con quienes siguen saliendo al mar cada madrugada. Hoy, los últimos carpinteros de ribera.")}"}""" }
    }
    private fun b(s: String) = Base64.getEncoder().encodeToString(s.toByteArray())
    companion object {
        val NAMES = listOf("Aurora Uno", "Balea TV", "Costa Deportes", "Duna Cine", "Estela Kids", "Faro Música", "Galaxia Docs", "Horizonte 24h", "Isla Cocina", "Jara Natura", "Kilómetro", "Lúa Galega")
        val FILMS = listOf("La última marea", "Niebla en Fisterra", "El relojero", "Ciudad sin mapas", "Verano del 89", "Bajo el faro", "Nueve días", "Tres hombres y un mapa", "Los balleneros", "Aguas negras", "Cartas a Terranova", "El temporal")
        val EPIS = listOf("La red vacía", "Viento del oeste", "El cuaderno", "Nadie en cubierta", "Bajamar", "Los de enfrente", "Señales", "La subasta")
        val PROGS = listOf("Informativo de la tarde", "Puertos del norte", "Tres hombres y un mapa", "El taller", "Los balleneros de Terranova", "Mercado central", "Noche de estrenos", "Faros de la Costa da Morte", "Liga: Costa contra Ribeira", "La cocina de Uxía", "Concierto en el muelle")
    }
}

private val TONES = listOf(0xFF40352B to 0xFFB98D5C, 0xFF1F2A30 to 0xFF7E98A3, 0xFF2C211F to 0xFFA3614B, 0xFF23291F to 0xFF8C9A6B, 0xFF2A2430 to 0xFF8D7C9C, 0xFF1B1D24 to 0xFFB9B4A8)
fun scene(w: Int, h: Int, seed: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
    val c = Canvas(this); val (a, b) = TONES[Math.floorMod(seed, TONES.size)]; val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = java.util.Random(seed.toLong())
    p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), b.toInt(), a.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    val x = w * (.25f + r.nextFloat() * .5f); val y = h * (.25f + r.nextFloat() * .15f); p.shader = RadialGradient(x, y, w * .5f, 0x99FFF1D6.toInt(), 0x00FFF1D6, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
    p.shader = null; for (k in 0..3) { val q = android.graphics.Path(); var yy = h * (.52f + k * .12f); q.moveTo(0f, h.toFloat()); q.lineTo(0f, yy); var xx = 0f; while (xx < w) { xx += w / 6f; yy = h * (.5f + k * .12f + r.nextFloat() * .08f); q.lineTo(xx, yy) }; q.lineTo(w.toFloat(), h.toFloat()); q.close(); p.color = android.graphics.Color.argb(70 + k * 45, 12, 11, 10); c.drawPath(q, p) }
}
fun badge(i: Int): Bitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).apply {
    val c = Canvas(this); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = listOf(0xFFE6DFD2, 0xFF9FB4BC, 0xFFD08A6E, 0xFFB7C08E, 0xFFE0C27A, 0xFFB4A3C4)[i % 6].toInt(); if (i == 6) p.color = -1; if (i == 3) p.color = 0xFF000000.toInt()   // uno blanco y otro negro
    when (i % 4) { 0 -> c.drawCircle(60f, 60f, 44f, p); 1 -> c.drawRoundRect(12f, 34f, 108f, 86f, 14f, 14f, p); 2 -> c.drawPath(android.graphics.Path().apply { moveTo(60f, 14f); lineTo(108f, 104f); lineTo(12f, 104f); close() }, p); else -> { p.style = Paint.Style.STROKE; p.strokeWidth = 16f; c.drawCircle(60f, 60f, 38f, p) } }
    if (i % 4 < 2) { p.color = 0xFF14120F.toInt(); p.textSize = 40f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true; c.drawText(DemoNet.NAMES[i].take(1) + DemoNet.NAMES[i].substringAfter(' ', "").take(1), 60f, 74f, p) }
}

const val DEMO = "demo"
fun demoList() = Playlist(DEMO, "xtream", "Casa", "http://ejemplo.invalid:8080", "u", "p")
fun demoModel(app: Application, net: Net = DemoNet(), list: Playlist? = demoList(), mail: String = ""): AppModel {
    val dir = File(app.cacheDir, "t" + System.nanoTime()); if (mail.isNotEmpty()) { dir.mkdirs(); File(dir, "cuenta.json").writeText("""{"token":"x","mail":"$mail"}""") }; val m = AppModel(es.macxado.viniptv.sys.Host(app), dir, OkHttpClient(), net)
    SingletonImageLoader.setUnsafe(ImageLoader.Builder(app).components { add(FakeImageLoaderEngine.Builder().intercept({ it is String && "/logo/" in it }, { val i = Regex("(\\d+)\\.").find(it.request.data as String)!!.groupValues[1].toInt(); val b = it.request.transformations.fold(badge(i)) { x, t -> kotlinx.coroutines.runBlocking { t.transform(x, coil3.size.Size.ORIGINAL) } }; coil3.request.SuccessResult(b.asImage(), it.request, coil3.decode.DataSource.MEMORY) })
        .intercept({ it is String && "/poster/" in it }, { val i = Regex("(\\d+)\\.").find(it.request.data as String)!!.groupValues[1].toInt(); coil3.request.SuccessResult(scene(240, 360, i).asImage(), it.request, coil3.decode.DataSource.MEMORY) })
        .intercept({ it is ByteArray }, { val b = it.request.data as ByteArray; coil3.request.SuccessResult(android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size).asImage(), it.request, coil3.decode.DataSource.MEMORY) })
        .default { coil3.request.SuccessResult(scene(800, 450, 1).asImage(), it.request, coil3.decode.DataSource.MEMORY) }.build()) }.build())
    if (list != null) { m.store.savePlaylist(list); m.start(); until { m.src.live != null && m.busy == null || m.problem.isNotEmpty() } }
    return m
}
fun until(ms: Long = 15_000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!ok()) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5); check(System.currentTimeMillis() < end) { "No llegó a tiempo" } }; shadowOf(Looper.getMainLooper()).idle() }

/** Cabecera Matroska mínima, para probar el lector sin archivos de verdad. */
object Mkv {
    fun el(id: Long, vararg body: ByteArray): ByteArray { val b = body.fold(ByteArray(0)) { a, x -> a + x }; val i = num(id); return i + byteArrayOf(0x08, 0, 0, 0, 0).also { for (k in 0..3) it[4 - k] = (b.size shr (8 * k)).toByte() } + b }
    fun num(v: Long): ByteArray { var n = 1; while (n < 8 && v shr (8 * n) != 0L) n++; return ByteArray(n) { (v shr (8 * (n - 1 - it))).toByte() } }
    private fun t(s: String) = s.toByteArray()
    val tracks = el(0x1654AE6B,
        el(0xAE, el(0x83, num(1)), el(0x86, t("V_MPEGH/ISO/HEVC")), el(0x23E383, num(41_708_333)), el(0xE0, el(0xB0, num(3840)), el(0xBA, num(1600)), el(0x55B0, el(0x55BA, num(16))))),
        el(0xAE, el(0x83, num(2)), el(0x86, t("A_EAC3")), el(0x22B59C, t("spa")), el(0xE1, el(0x9F, num(6)))), el(0xAE, el(0x83, num(2)), el(0x86, t("A_AAC")), el(0x22B59C, t("spa")), el(0x536E, t("Latino")), el(0xE1, el(0x9F, num(2)))),
        el(0xAE, el(0x83, num(17)), el(0x86, t("S_TEXT/UTF8")), el(0x22B59D, t("es-ES"))), el(0xAE, el(0x83, num(17)), el(0x86, t("S_TEXT/UTF8")), el(0x22B59C, t("eng"))))
    fun film(gap: Int = 0): ByteArray { val head = el(0x1A45DFA3, el(0x4282, t("matroska")))
        fun index(p: Long) = el(0x114D9B74, el(0x4DBB, el(0x53AB, num(0x1654AE6B)), el(0x53AC, num(p or 0x1000000))))
        if (gap == 0) return head + el(0x18538067, tracks)
        val ix = index(0).size; val pad = 0x1000000 - ix - 6                                        // las pistas, a 16 MB del principio
        return head + el(0x18538067, index(0), el(0xEC, ByteArray(pad)), tracks) }
}
/** Foto de perfil inventada: un busto dibujado, JPEG en base64. */
const val FOTO = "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"
/** Notas como las publica GitHub (`CHANGELOG.md`). */
val NOTAS = """## Nuevo

- TV: en Películas y Series, pulsa izquierda para abrir las categorías, como en Directo.
- Cuadrícula de canales nueva, con los logos en grande.
- Foto de perfil: ponla en viniptv.macxado.wtf y se verá en todos tus dispositivos.
- Crea, edita y elimina perfiles desde la web.
- El aviso de una versión nueva cuenta qué trae.

## Cambios

- Los canales ya no llevan número.
- TV: puedes seguir marcando el número de un canal con el mando.
- Textos más claros y directos.

## Arreglado

- Samsung: en modo claro, el nombre del canal se lee al marcar su número."""
fun release(me: String) = es.macxado.viniptv.data.Release("2.9.0", es.macxado.viniptv.data.notesFor(NOTAS, me), "", 18_300_000, "")
