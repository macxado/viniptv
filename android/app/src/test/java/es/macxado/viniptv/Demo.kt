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
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.test.FakeImageLoaderEngine
import es.macxado.viniptv.data.*
import okhttp3.OkHttpClient
import org.robolectric.Shadows.shadowOf
import java.io.File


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
