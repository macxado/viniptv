package es.macxado.viniptv.sys

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.snapshotFlow
import es.macxado.viniptv.App
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.Page
import es.macxado.viniptv.R
import es.macxado.viniptv.data.DlState
import es.macxado.viniptv.data.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Las descargas siguen con la app cerrada o la pantalla apagada, con un aviso que enseña el progreso. */
class DownloadService : Service() {
    private var cpu: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null; private var job: Job? = null
    private val m get() = (application as App).model
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("descargas", "Descargas", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(8, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(8, note()) }.onFailure { Log.add("Descargas en segundo plano", it); stopSelf(); return START_NOT_STICKY }
        when (i?.action) { "pausa" -> m.dl.pause(m.dl.all.filter { it.state == DlState.QUEUED }.map { it.id }) }
        if (!m.dl.pending) { stopSelf(); return START_NOT_STICKY }
        if (cpu == null) { cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "viniptv:descargas").apply { setReferenceCounted(false); acquire(6 * 3_600_000L) }
            @Suppress("DEPRECATION") val mode = WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createWifiLock(mode, "viniptv:descargas")?.apply { setReferenceCounted(false); runCatching { acquire() } } }
        if (job == null) job = m.scope.launch { snapshotFlow { m.dl.run to m.dl.waiting }.collectLatest { nm.notify(8, note()); delay(1000) } }
        return START_NOT_STICKY
    }
    private fun note(): Notification { val r = m.dl.run; val d = m.dl.all.firstOrNull { it.id == r?.id } ?: m.dl.all.firstOrNull { it.state == DlState.QUEUED }; val left = m.dl.all.count { it.state == DlState.QUEUED }
        val stop = PendingIntent.getService(this, 2, Intent(this, DownloadService::class.java).setAction("pausa"), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "descargas").setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(d?.let(m::dlName) ?: "Descargas").setContentText(d?.let(m::dlText).orEmpty()).setSubText(if (left > 1) "1 de $left" else null)
            .setProgress(1000, ((r?.part ?: 0f) * 1000).toInt(), r == null || r.size <= 0).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_pausa), "Pausar", stop).build()).build() }
    /** Android 15 permite seis horas al día: lo que quede continúa mientras la app siga abierta. */
    override fun onTimeout(startId: Int, type: Int) { Log.add("Android ha detenido las descargas en segundo plano"); stopSelf() }
    override fun onDestroy() { super.onDestroy(); job?.cancel(); runCatching { cpu?.release() }; runCatching { wifi?.release() } }
    companion object {
        const val OPEN = "es.macxado.viniptv.DESCARGAS"
        fun sync(c: Context, on: Boolean) { val i = Intent(c, DownloadService::class.java); runCatching { if (on) c.startForegroundService(i) else c.stopService(i) }.onFailure { Log.add("Descargas en segundo plano", it) } }
        /** Se ha tocado el aviso: abre la página. */
        fun opened(a: MainActivity, i: Intent?) { if (i?.action != OPEN) return; i.action = null; val m = (a.application as App).model; if (!m.full && m.pages.lastOrNull() != Page.Downloads) m.pages += Page.Downloads }
    }
}
