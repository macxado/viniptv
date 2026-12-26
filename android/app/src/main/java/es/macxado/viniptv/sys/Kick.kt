package es.macxado.viniptv.sys

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import es.macxado.viniptv.App
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.R
import es.macxado.viniptv.data.Bell
import es.macxado.viniptv.data.Kick
import es.macxado.viniptv.data.Log
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/** Lo que Android pone en los avisos de partidos: la alarma a la hora justa, el repaso de horarios y el aviso en sí. */
class Ringer(private val c: Context) {
    private val nm = c.getSystemService(NotificationManager::class.java); private val part = ComponentName(c, KickReceiver::class.java)
    /** El dispositivo deja enviar avisos. */
    var allowed by mutableStateOf(nm.areNotificationsEnabled()); private set
    fun look() { allowed = nm.areNotificationsEnabled() }
    private fun alarm(flags: Int) = PendingIntent.getBroadcast(c, 0, Intent(c, KickReceiver::class.java).setAction(RING), flags or PendingIntent.FLAG_IMMUTABLE)
    /** Despierta a la app en [at]. Con [watch] hay algo de lo que avisar; sin ello no queda nada en marcha, ni al encender el dispositivo. */
    fun wake(at: Long?, watch: Boolean, later: List<Pair<Long, Kick>>) { runCatching {
        val want = if (watch) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT; if (c.packageManager.getComponentEnabledSetting(part) != want) c.packageManager.setComponentEnabledSetting(part, want, PackageManager.DONT_KILL_APP)
        val js = c.getSystemService(JobScheduler::class.java); if (!watch) js.cancel(JOB) else if (js.getPendingJob(JOB) == null) js.schedule(JobInfo.Builder(JOB, ComponentName(c, KickJob::class.java)).setPeriodic(12 * 3_600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        val am = c.getSystemService(AlarmManager::class.java)
        if (at == null || !watch) alarm(PendingIntent.FLAG_NO_CREATE)?.let { am.cancel(it); it.cancel() }
        else { val p = alarm(PendingIntent.FLAG_UPDATE_CURRENT); if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }
    }.onFailure { Log.add("Avisos de fútbol", it) } }
    fun show(k: Kick) { val on = if (k.show) "programas" else "partidos"
        nm.createNotificationChannel(NotificationChannel(on, if (k.show) "Programas" else "Partidos", NotificationManager.IMPORTANCE_HIGH).apply { description = if (k.show) "Los programas de la guía de los que has pedido aviso" else "Cuándo empiezan los partidos que sigues" })
        val open = PendingIntent.getActivity(c, k.id.hashCode(), Intent(c, MainActivity::class.java).setAction(OPEN).putExtra("id", k.id).putExtra("at", k.at).putExtra("list", k.list).putExtra("k", k.k).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        runCatching { nm.notify(k.id, 9, Notification.Builder(c, on).setSmallIcon(R.drawable.ic_aviso).setColor(0xFFC8A46A.toInt()).setContentTitle(k.names).setContentText(Bell.text(k)).setSubText(k.comp.ifEmpty { null }).setWhen(k.at).setShowWhen(false).setCategory(Notification.CATEGORY_EVENT).setAutoCancel(true).setTimeoutAfter(2 * 3_600_000L).setContentIntent(open).build()) }.onFailure { Log.add("Avisos de fútbol", it) } }
    /** Los avisos de la app en los ajustes del sistema. */
    fun open(): Boolean = listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName))).any { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
    companion object {
        const val RING = "es.macxado.viniptv.AVISO"; const val OPEN = "es.macxado.viniptv.PARTIDO"; private const val JOB = 71
        /** Se ha tocado un aviso: abre el partido o pone el canal. */
        fun opened(a: MainActivity, i: Intent?) { if (i?.action != OPEN) return; i.action = null; (a.application as App).model.openKick(Kick(i.getStringExtra("id").orEmpty(), i.getLongExtra("at", 0), "", "", list = i.getStringExtra("list").orEmpty(), k = i.getStringExtra("k").orEmpty())) }
    }
}
/** La alarma de un partido. Al encender el dispositivo o actualizar la app, Android las borra: se vuelven a poner. En el manifiesto viene apagado; lo enciende [Ringer.wake]. */
class KickReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val app = c.applicationContext as? App ?: return; if (i.action == Ringer.RING) app.ring() else app.bell.arm() }
}
/** Dos veces al día: los horarios cambian. */
class KickJob : JobService() {
    private val scope = MainScope(); private var job: Job? = null
    override fun onStartJob(p: JobParameters): Boolean { val b = (application as App).bell; job = scope.launch { val ok = b.refresh(); jobFinished(p, !ok) }; return true }
    override fun onStopJob(p: JobParameters): Boolean { job?.cancel(); return true }
}
