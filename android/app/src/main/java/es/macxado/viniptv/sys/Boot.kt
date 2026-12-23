package es.macxado.viniptv.sys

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
import es.macxado.viniptv.MainActivity
import es.macxado.viniptv.data.Log

/** Abre la app cuando el dispositivo termina de arrancar. En el manifiesto viene apagado: lo enciende [Boot], y así, sin el ajuste, la app no se despierta en cada arranque. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED && i.action != "android.intent.action.QUICKBOOT_POWERON" || !Boot.allowed(c)) return
        runCatching { c.startActivity(Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Log.add("Abrir al encender", it) }
    }
}

/** El ajuste «Abrir al encender la TV». Lo guarda el sistema, no la app: es de este dispositivo y no se sincroniza. Desde Android 10 hace falta «Mostrar sobre otras apps» para abrirse sin que nadie toque nada. */
class Boot(private val c: Context) {
    private val part = ComponentName(c, BootReceiver::class.java)
    private var asked = false
    private var set: Boolean
        get() = c.packageManager.getComponentEnabledSetting(part) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        set(v) = c.packageManager.setComponentEnabledSetting(part, if (v) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
    /** Encendido y con el permiso: solo entonces se abre de verdad. */
    var on by mutableStateOf(set && allowed(c)); private set

    /** Devuelve lo que hay que decir, si hay algo. */
    fun turn(v: Boolean): String? {
        asked = false; set = v; on = v && allowed(c); if (!v || on) return null
        val ask = listOf(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        asked = ask.any { runCatching { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        if (asked) return "Permite a VINIPTV mostrarse sobre otras apps"
        set = false; return "Este dispositivo no permite que las apps se abran solas"
    }
    /** De vuelta de los ajustes del sistema. En la TV son un panel lateral: la app no llega a pararse, solo pierde el foco. */
    fun back(): String? {
        on = set && allowed(c); if (!asked) return null
        asked = false; if (on) return "VINIPTV se abrirá al encender"
        set = false; return "Sin ese permiso, VINIPTV no puede abrirse al encender"
    }
    companion object { fun allowed(c: Context) = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(c) }
}
