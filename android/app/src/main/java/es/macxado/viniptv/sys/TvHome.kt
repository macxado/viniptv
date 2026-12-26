package es.macxado.viniptv.sys

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import androidx.compose.runtime.snapshotFlow
import es.macxado.viniptv.App
import es.macxado.viniptv.AppModel
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * La fila «Continuar viendo» de la pantalla de inicio de Android TV. Allí la ve cualquiera que encienda la TV: nunca sale nada de un perfil infantil,
 * de uno que pide PIN para entrar ni de un grupo bloqueado, esté abierto o no en ese momento.
 */
class TvHome(private val c: Context, private val m: AppModel) {
    class Row(val id: String, val g: Progress)
    private val old = c.getSharedPreferences("inicio-tv", Context.MODE_PRIVATE)

    /** Vigila lo que hay a medias. Mientras se ve algo no se toca: se guarda cada pocos segundos. */
    suspend fun watch() { snapshotFlow { val s = m.store.settings; val on = m.src.playlist != null && (m.pb.play?.vod == null || m.away)
        if (!on && s.tvHome) null else listOf(m.store.user.prog, s.tvHome, s.pid, s.kids, s.shut, s.locks, m.guard.on, m.src.playlist?.id, m.src.unsure) }.distinctUntilChanged().collectLatest { k -> if (k == null) return@collectLatest; delay(if (m.away) 300 else 3000)
        val list = m.src.playlist?.id ?: return@collectLatest; val l = pick(m); val pid = m.store.settings.pid; withContext(Dispatchers.IO) { runCatching { put(l, list, pid) }.onFailure { Log.add("Inicio de la TV", it) } } } }

    private fun put(l0: List<Row>, list: String, pid: String) { val r = c.contentResolver; val uri = TvContract.WatchNextPrograms.CONTENT_URI
        // Lo que se ha quitado desde la propia fila no vuelve hasta que se siga viendo.
        val gone = HashSet(old.getStringSet("quitados", emptySet()).orEmpty())
        r.query(uri, arrayOf(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, TvContract.WatchNextPrograms.COLUMN_BROWSABLE), null, null, null)?.use { q -> while (q.moveToNext()) if (q.getInt(1) == 0) q.getString(0)?.let { gone += it } }
        val l = l0.filter { key(it, list, pid) !in gone }
        old.edit().putStringSet("quitados", gone.toList().takeLast(200).toSet()).apply()
        val now = l.joinToString("|") { key(it, list, pid) + it.g.t }; if (now == old.getString("puesto", null) && count(r) == l.size) return
        r.delete(uri, null, null); l.forEach { r.insert(uri, values(it, list, pid)) }; old.edit().putString("puesto", now).apply() }
    private fun count(r: android.content.ContentResolver) = r.query(TvContract.WatchNextPrograms.CONTENT_URI, arrayOf(TvContract.WatchNextPrograms._ID), null, null, null)?.use { it.count } ?: 0
    private fun values(x: Row, list: String, pid: String) = ContentValues().apply { val g = x.g; val show = g.kind == SERIES
        val go = Intent(c, MainActivity::class.java).setAction(OPEN).putExtra("list", list).putExtra("pid", pid).putExtra("id", x.id)
        put(TvContract.WatchNextPrograms.COLUMN_TYPE, if (show) TvContract.WatchNextPrograms.TYPE_TV_EPISODE else TvContract.WatchNextPrograms.TYPE_MOVIE)
        put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, if (g.t > 0) TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE else TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT)
        put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, g.at); put(TvContract.WatchNextPrograms.COLUMN_TITLE, titleOf(g.it.n))
        if (show) { put(TvContract.WatchNextPrograms.COLUMN_SEASON_DISPLAY_NUMBER, "${g.s}"); put(TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, "${g.e}") }
        // La carátula la descarga la TV, no la app: por WireGuard no puede ir, así que se pone la de VINIPTV.
        if (m.wires.on(list)) { put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, "android.resource://${c.packageName}/drawable/banner"); put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.WatchNextPrograms.ASPECT_RATIO_16_9) } else if (g.it.l.isNotEmpty()) { put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, g.it.l); put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.WatchNextPrograms.ASPECT_RATIO_2_3) }
        if (g.d > 0) { put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, g.t.toInt()); put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, g.d.toInt()) }
        put(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, key(x, list, pid)); put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, go.toUri(Intent.URI_INTENT_SCHEME)) }

    companion object {
        const val OPEN = "es.macxado.viniptv.SEGUIR"; private const val MANY = 8
        internal fun key(x: Row, list: String, pid: String) = "$list/$pid/${x.id}/${x.g.at}"
        /** Lo que se puede enseñar fuera de la app. */
        fun pick(m: AppModel): List<Row> { val s = m.store.settings; if (!s.tvHome || s.pid in s.kids || m.guard.on && s.pid in s.shut) return emptyList()
            return m.goingOn().filter { (_, g) -> !m.src.lockedItem(g.kind, g.it) }.take(MANY).map { (id, g) -> Row(id, g) } }
        /** Se ha elegido algo de la fila. */
        fun opened(a: MainActivity, i: Intent?) { if (i?.action != OPEN) return; i.action = null; (a.application as App).model.openGoing(i.getStringExtra("list").orEmpty(), i.getStringExtra("pid").orEmpty(), i.getStringExtra("id").orEmpty()) }
    }
}
