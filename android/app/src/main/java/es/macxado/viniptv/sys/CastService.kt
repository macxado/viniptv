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
import es.macxado.viniptv.App
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.PState
import es.macxado.viniptv.R
import es.macxado.viniptv.data.Log

/** Mantiene la app y la red despiertas mientras se transmite: el vídeo pasa por aquí también con la pantalla apagada. */
class CastService : Service() {
    private var cpu: PowerManager.WakeLock? = null; private var wifi: WifiManager.WifiLock? = null
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val m = (application as App).model; val pb = m.pb
        when (i?.action) { "pausa" -> pb.toggle(); "fin" -> { m.full = false; pb.castEnd(false) } }
        val d = pb.cast.dev; val p = pb.play
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("emision", "Transmisión", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        fun act(a: String) = PendingIntent.getService(this, a.hashCode(), Intent(this, CastService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)
        val on = pb.state != PState.PAUSED
        val n = Notification.Builder(this, "emision").setSmallIcon(R.drawable.ic_cast).setContentTitle(p?.let { it.vod?.title ?: it.name } ?: "VINIPTV").setContentText(d?.let { "Transmitiendo en ${it.name}" } ?: "Transmisión terminada")
            .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(Notification.CATEGORY_TRANSPORT)
            .addAction(Notification.Action.Builder(Icon.createWithResource(this, if (on) R.drawable.ic_pausa else R.drawable.ic_sigue), if (on) "Pausar" else "Reanudar", act("pausa")).build()).addAction(Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_fin), "Detener", act("fin")).build())
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1)).build()
        runCatching { if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(7, n) }.onFailure { Log.add("Transmisión en segundo plano", it) }
        if (d == null || p == null) { stopSelf(); return START_NOT_STICKY }
        if (cpu == null) { cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "viniptv:emision").apply { setReferenceCounted(false); acquire(12 * 3_600_000L) }
            @Suppress("DEPRECATION") val mode = if (Build.VERSION.SDK_INT >= 34) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createWifiLock(mode, "viniptv:emision")?.apply { setReferenceCounted(false); runCatching { acquire() } } }
        return START_NOT_STICKY
    }
    override fun onDestroy() { super.onDestroy(); runCatching { cpu?.release() }; runCatching { wifi?.release() } }
    companion object {
        /** Se llama cada vez que cambia lo que se transmite. */
        fun sync(c: Context, on: Boolean) { val i = Intent(c, CastService::class.java); runCatching { if (on) c.startForegroundService(i) else c.stopService(i) }.onFailure { Log.add("Transmisión en segundo plano", it) } }
    }
}
