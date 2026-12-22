package es.macxado.viniptv

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import es.macxado.viniptv.sys.CastService
import es.macxado.viniptv.sys.DownloadService
import es.macxado.viniptv.sys.Host
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class App : Application(), SingletonImageLoader.Factory {
    /** Solo HTTP/1.1: con HTTP/2 algunos paneles dejan a medias las descargas largas, como la guía completa. */
    val http by lazy { OkHttpClient.Builder().protocols(listOf(okhttp3.Protocol.HTTP_1_1)).connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }
    val model by lazy { AppModel(Host(this), File(filesDir, "datos"), http).also { m -> m.boot()
        m.scope.launch { snapshotFlow { val c = m.pb.cast.dev; Triple(c?.name, m.pb.play?.let { it.vod?.title ?: it.name }?.takeIf { c != null }, m.pb.state == PState.PAUSED) }.distinctUntilChanged().drop(1).collect { (d, p, _) -> CastService.sync(this@App, d != null && p != null) } }
        m.scope.launch { snapshotFlow { m.dl.pending && (m.dl.run != null || !m.dl.stuck) }.distinctUntilChanged().collectLatest { on -> if (!on) kotlinx.coroutines.delay(1500); DownloadService.sync(this@App, on) } } } }
    // Los logos vienen del mismo proveedor: van con el mismo User-Agent.
    override fun newImageLoader(context: coil3.PlatformContext) = ImageLoader.Builder(context).crossfade(true).components {
        add(OkHttpNetworkFetcherFactory(callFactory = { http.newBuilder().addInterceptor { c -> c.proceed(c.request().newBuilder().header("User-Agent", model.src.ua(model.src.playlist)).build()) }.build() }))
    }.build()
}
