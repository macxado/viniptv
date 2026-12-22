package es.macxado.viniptv.sys

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import es.macxado.viniptv.data.Log
import java.util.Locale

/**
 * Dictado con el reconocimiento de voz del dispositivo: escucha y muestra su propio aviso, así que la app no necesita permiso de micrófono.
 * Nulo si el dispositivo no lo tiene; entonces no se ofrece.
 */
@Composable fun rememberVoice(fail: (String) -> Unit, done: (String) -> Unit): (() -> Unit)? {
    val ctx = LocalContext.current; val put by rememberUpdatedState(done); val say by rememberUpdatedState(fail)
    val ask = remember { val l = Locale.getDefault(); Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (l.language == "es") l.toLanguageTag() else "es-ES").putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga qué desea buscar").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION) }   // no es salir de la app: el vídeo no debe pasar a la ventana flotante
    val can = remember { ask.resolveActivity(ctx.packageManager) != null }
    val run = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty(); if (r.resultCode == Activity.RESULT_OK && t.isNotEmpty()) put(t)
    }
    return if (can) ({ try { run.launch(ask) } catch (e: Exception) { Log.add("Búsqueda por voz", e); say("La búsqueda por voz no está disponible en este dispositivo") } }) else null
}
