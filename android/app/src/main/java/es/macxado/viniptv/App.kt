package es.macxado.viniptv

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import es.macxado.viniptv.sys.CastService
import es.macxado.viniptv.sys.DownloadService
import es.macxado.viniptv.data.Bell
import es.macxado.viniptv.data.DEFAULT_UA
import es.macxado.viniptv.data.HttpNet
import es.macxado.viniptv.sys.Host
import es.macxado.viniptv.sys.Ringer
import kotlinx.coroutines.MainScope
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class App : Application(), SingletonImageLoader.Factory {
    override fun onCreate() { super.onCreate(); Thread.getDefaultUncaughtExceptionHandler().let { old -> Thread.setDefaultUncaughtExceptionHandler { t, e -> es.macxado.viniptv.data.Log.crash(e); old?.uncaughtException(t, e) } } }
    /** Solo HTTP/1.1: con HTTP/2 algunos paneles dejan a medias las descargas largas, como la guía completa. */
    val http by lazy { OkHttpClient.Builder().protocols(listOf(okhttp3.Protocol.HTTP_1_1)).connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }
    /** Los avisos de partidos funcionan sin abrir la app: no necesitan el resto. */
    val bell by lazy { Bell(File(filesDir, "datos"), HttpNet(http), Ringer(this), MainScope()) }
    /** Ha llegado la hora de un partido. Con la app a la vista en una TV, donde los avisos del sistema no se ven, lo dice ella. */
    fun ring() { val l = bell.ring(); if (l.isEmpty()) return; bell.ringer?.look(); if (made.isInitialized() && !model.away && (model.tv || bell.ringer?.allowed == false)) model.kickoff(l) else l.forEach { bell.ringer?.show(it) } }
    private val made = lazy { AppModel(Host(this), File(filesDir, "datos"), http, bell = bell).also { m -> m.boot(); shelf(m)
        m.scope.launch { snapshotFlow { val c = m.pb.cast.dev; Triple(c?.name, m.pb.play?.let { it.vod?.title ?: it.name }?.takeIf { c != null }, m.pb.state == PState.PAUSED) }.distinctUntilChanged().drop(1).collect { (d, p, _) -> CastService.sync(this@App, d != null && p != null) } }
        m.scope.launch { snapshotFlow { m.dl.pending && (m.dl.run != null || !m.dl.stuck) }.distinctUntilChanged().collectLatest { on -> if (!on) kotlinx.coroutines.delay(1500); DownloadService.sync(this@App, on) } } } }
    val model by made
    /** «Continuar viendo» en la pantalla de inicio de Android TV. */
    fun shelf(m: AppModel) { if (m.host.isTv) m.scope.launch { es.macxado.viniptv.sys.TvHome(this@App, m).watch() } }
    // Los logos vienen del mismo proveedor: van con el mismo User-Agent y por el mismo WireGuard.
    override fun newImageLoader(context: coil3.PlatformContext) = ImageLoader.Builder(context).crossfade(true).components {
        add(OkHttpNetworkFetcherFactory(callFactory = { okhttp3.Call.Factory { r -> (model.wires.image(r.url, model.src.playlist?.id) ?: http).newCall(r.newBuilder().header("User-Agent", if (r.url.host.endsWith("wikimedia.org")) DEFAULT_UA else model.src.ua(model.src.playlist)).build()) } }))
    }.build()
}
