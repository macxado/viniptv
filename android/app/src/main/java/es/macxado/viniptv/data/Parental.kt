package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Clave con la que se abren Ajustes y lo que hay en ellos. */
const val AJUSTES = "@ajustes"

/**
 * PIN del control parental. Mismas reglas que `app/js/pin.js`.
 * Protege los grupos y canales bloqueados, la salida de un perfil infantil y, si se quiere, Ajustes. Son cuatro cifras: frena a un niño, no cifra nada.
 */
class Parental(private val store: Store, private val scope: CoroutineScope? = null, private val now: () -> Long = System::currentTimeMillis) {
    private val s get() = store.settings
    val on get() = s.pin.isNotEmpty()
    private var until by mutableStateOf(0L); private var job: Job? = null
    /** Lo abierto con el PIN mientras se está en ello, aunque se pida cada vez: «g/…» un grupo, «c/…» un canal, [AJUSTES]. */
    var grants by mutableStateOf(emptySet<String>()); private set
    /** Sin PIN, o recién escrito y dentro del plazo elegido. */
    val open get() = !on || until > now()
    fun free(key: String) = open || key in grants
    fun lock() { job?.cancel(); until = 0; if (grants.isNotEmpty()) grants = emptySet() }
    /** Se sale de lo que estaba abierto; solo sigue [keep]. */
    fun leave(keep: String = "") { val g = grants.filterTo(HashSet()) { it == keep }; if (g != grants) grants = g }

    /** Milisegundos que faltan para poder volver a intentarlo, tras cinco fallos seguidos. */
    val wait get() = if (s.pinBad < TRIES) 0 else (s.pinAt + PAUSE - now()).coerceIn(0, PAUSE)
    private fun mark(ok: Boolean) { if (ok) { if (s.pinBad != 0) store.update { it.copy(pinBad = 0) } } else store.update { it.copy(pinBad = if (it.pinBad >= TRIES) 1 else it.pinBad + 1, pinAt = now()) } }
    /** Comprueba el PIN y, si es bueno, abre [key]. */
    fun enter(pin: String, key: String): Boolean { if (wait > 0) return false; val ok = fits(s.pin, pin); mark(ok); if (!ok) return false
        if (key.isNotEmpty()) grants = grants + key
        job?.cancel(); if (s.pinFor < 0) until = Long.MAX_VALUE else if (s.pinFor > 0) { val ms = s.pinFor * 60_000L; until = now() + ms; job = scope?.launch { delay(ms); until = 0 } }
        return true }
    /** La palabra de recuperación quita el PIN olvidado. */
    fun recover(word: String): Boolean { if (wait > 0 || s.pinWord.isEmpty()) return false; val ok = fits(s.pinWord, tidyWord(word)); mark(ok); if (ok) drop(); return ok }
    fun set(pin: String) { store.update { it.copy(pin = seal(pin), pinBad = 0) } }
    fun word(w: String) { store.update { it.copy(pinWord = if (w.isBlank()) "" else seal(tidyWord(w))) } }
    fun drop() { store.update { it.copy(pin = "", pinWord = "", pinBad = 0, pinSet = false) }; lock() }

    companion object {
        const val TRIES = 5; const val PAUSE = 60_000L
        private fun tidyWord(w: String) = norm(w.trim())
        /** «sal.huella»: la sal evita que dos PIN iguales se parezcan. */
        fun seal(v: String): String { val salt = (0 until 12).map { "0123456789abcdefghijklmnopqrstuvwxyz".random() }.joinToString(""); return "$salt.${digest("pin $salt $v")}" }
        fun fits(seal: String, v: String) = seal.isNotEmpty() && digest("pin ${seal.substringBefore('.')} $v") == seal.substringAfter('.')
    }
}

/* ---- Perfiles infantiles y bloqueos sobre los ajustes ---- */
fun Settings.allowed(pid: String, list: String) = allow["$pid/$list"].orEmpty()
fun Settings.allowing(pid: String, list: String, keys: Collection<String>, on: Boolean): Settings { val k = "$pid/$list"; val n = if (on) allow[k].orEmpty() + keys else allow[k].orEmpty() - keys.toSet(); return copy(allow = if (n.isEmpty()) allow - k else allow + (k to n)) }
/** [keys]: «g/…» los grupos y «c/…» los canales. */
fun Settings.locking(list: String, keys: Collection<String>, on: Boolean): Settings { val n = if (on) locks[list].orEmpty() + keys else locks[list].orEmpty() - keys.toSet(); return copy(locks = if (n.isEmpty()) locks - list else locks + (list to n)) }
fun Settings.withoutProfile(pid: String) = copy(profs = profs.filter { it.id != pid }, perf = perf - pid, kids = kids - pid, shut = shut - pid, allow = allow.filterKeys { !it.startsWith("$pid/") })
fun Settings.withoutList(id: String) = copy(locks = locks - id, allow = allow.filterKeys { !it.endsWith("/$id") })
/** Hay más de un perfil y no se han desactivado en este dispositivo. */
val Settings.people get() = useProfs == true
val Settings.many get() = people && profs.size > 1
/** Los perfiles vienen desactivados; quien ya usaba varios en este dispositivo los conserva. */
/** Quien ya aceptó el aviso del registro no lo vuelve a ver al actualizar. */
fun Settings.settled() = (if (useProfs == null) copy(useProfs = profs.size > 1) else this).let { if (it.logTold && !it.logSaid) it.copy(logSaid = true) else it }
