package es.macxado.viniptv

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import es.macxado.viniptv.sys.Boot
import es.macxado.viniptv.sys.BootReceiver
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], application = Application::class)
class BootTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val turnedOn = Intent(Intent.ACTION_BOOT_COMPLETED)
    /** Lo que Android despertaría al arrancar, según el manifiesto y el ajuste. */
    private fun listening() = app.packageManager.queryBroadcastReceivers(turnedOn, 0).any { it.activityInfo.name == BootReceiver::class.java.name }
    private fun opened(): String? { BootReceiver().onReceive(app, turnedOn); return shadowOf(app).nextStartedActivity?.component?.className }

    @Test fun apagadoDeSerie() { assertFalse(Boot(app).on); assertFalse(listening()) }
    @Test fun conPermiso() { ShadowSettings.setCanDrawOverlays(true); val b = Boot(app); assertNull(b.turn(true)); assertTrue(b.on); assertTrue(listening()); assertNull("no abre los ajustes del sistema", shadowOf(app).nextStartedActivity)
        assertTrue("se recuerda", Boot(app).on); assertEquals(MainActivity::class.java.name, opened()); assertNull(b.turn(false)); assertFalse(b.on); assertFalse(listening()) }
    @Test fun pideElPermiso() { ShadowSettings.setCanDrawOverlays(false); val b = Boot(app); assertNotNull(b.turn(true)); assertFalse(b.on); assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, shadowOf(app).nextStartedActivity.action)
        ShadowSettings.setCanDrawOverlays(true); assertNotNull(b.back()); assertTrue(b.on); assertTrue(listening()); assertNull("solo se dice una vez", b.back()) }
    @Test fun loNiega() { ShadowSettings.setCanDrawOverlays(false); val b = Boot(app); b.turn(true); assertNotNull(b.back()); assertFalse(b.on); assertFalse(listening()) }
    /** Se quita el permiso desde los ajustes del sistema: ni se abre ni se enseña como activado. */
    @Test fun permisoRetirado() { ShadowSettings.setCanDrawOverlays(true); val b = Boot(app); b.turn(true); ShadowSettings.setCanDrawOverlays(false); assertNull(b.back()); assertFalse(b.on); assertNull(opened()) }
    @Test @Config(sdk = [28]) fun android9() { ShadowSettings.setCanDrawOverlays(false); val b = Boot(app); assertNull(b.turn(true)); assertTrue(b.on); assertEquals(MainActivity::class.java.name, opened()) }
    @Test fun otroAviso() { ShadowSettings.setCanDrawOverlays(true); BootReceiver().onReceive(app, Intent(Intent.ACTION_MAIN)); assertNull(shadowOf(app).nextStartedActivity) }
}

class TvBootTest : TvBase() {
    @Test fun ajuste() { ShadowSettings.setCanDrawOverlays(true); open { tab = Tab.SETTINGS; part = Part.LIVE }; idle(12); val t = rule.onNodeWithText("Abrir al encender la TV"); t.assertIsOff(); snap("d1-tv-encender")
        t.performSemanticsAction(SemanticsActions.OnClick); idle(); t.assertIsOn(); assertTrue(m.host.boot!!.on); snap("d2-tv-encender-activado") }
}
