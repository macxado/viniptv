package es.macxado.viniptv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel as Queue
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import java.io.File

val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

private val PHOTOS = kotlinx.serialization.builtins.MapSerializer(String.serializer(), String.serializer())
/** Ajustes y datos del usuario en memoria (observables) y en ficheros privados de la app. */
class Store(private val dir: File, scope: CoroutineScope) {
    private val writes = Queue<Pair<String, () -> String>>(Queue.UNLIMITED)
    init {
        dir.mkdirs()
        scope.launch(Dispatchers.IO) { for ((k, v) in writes) runCatching { val t = v(); if (t.isNotEmpty()) atomic(k) { it.writeBytes(t.toByteArray()) } else if (k.endsWith("-")) sweep(k) else file(k).delete() }.onFailure { Log.add("Guardar $k", it) } }
    }
    private fun file(k: String) = File(dir, k.replace(Regex("[^A-Za-z0-9_-]")) { "." + it.value[0].code } + ".json")
    private fun atomic(k: String, write: (File) -> Unit) {
        val f = file(k); val tmp = File(dir, f.name + ".tmp")
        write(tmp); if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }
    private fun <T> read(k: String, s: KSerializer<T>): T? = file(k).takeIf { it.exists() }?.let { f ->
        runCatching { f.inputStream().buffered().use { json.decodeFromStream(s, it) } }.onFailure { Log.add("Leer $k", it) }.getOrNull()
    }

    var settings by mutableStateOf((read("ajustes", Settings.serializer()) ?: Settings()).settled())
        private set
    init { use12h = settings.h12 }
    fun update(f: (Settings) -> Settings) {
        val s = f(settings); if (s == settings) return
        settings = s; use12h = s.h12
        save("ajustes", Settings.serializer(), s); dirty()
    }
    /** Aviso de que algo cambió, para sincronizarlo. */
    var dirty: () -> Unit = {}
    fun <T> save(k: String, s: KSerializer<T>, v: T) { writes.trySend(k to { json.encodeToString(s, v) }) }
    fun <T> load(k: String, s: KSerializer<T>): T? = read(k, s)

    val active get() = settings.playlists.let { l -> l.firstOrNull { it.id == settings.active } ?: l.firstOrNull() }
    fun playlist(id: String) = settings.playlists.firstOrNull { it.id == id }
    fun savePlaylist(p: Playlist) = update { s ->
        s.copy(playlists = if (s.playlists.any { it.id == p.id }) s.playlists.map { if (it.id == p.id) p else it } else s.playlists + p)
    }
    suspend fun removePlaylist(id: String) {
        val s = settings; val gone = s.profs.map { ukey(id, it.id) }; val l = s.playlists.filter { it.id != id }
        commit(s.withoutList(id).copy(playlists = l, active = if (s.active == id) l.firstOrNull()?.id ?: "" else s.active, lastCh = s.lastCh - gone.toSet()), emptyMap(), gone, listOf(id))
    }

    /* Favoritos, recientes, progreso y grupos ocultos, por perfil y lista. [user] es lo de la lista abierta. */
    private var listId = ""; private val users = HashMap<String, UserData>()
    var user by mutableStateOf(UserData()); private set
    private val key get() = ukey(listId, settings.pid)
    fun userOf(list: String, pid: String): UserData = ukey(list, pid).let { k -> users.getOrPut(k) { read("$k-usuario", UserData.serializer()) ?: UserData() } }
    fun openUser(id: String) { listId = id; user = userOf(id, settings.pid) }
    fun updateUser(f: (UserData) -> UserData) {
        var u = f(user); if (u == user || listId.isEmpty()) return
        if (u.prog.size > 200) u = u.copy(prog = u.prog.entries.sortedByDescending { it.value.at }.take(200).associate { it.key to it.value })
        put(key, u); user = u; dirty()
    }
    /** Lo mismo en una lista que quizá no sea la abierta. */
    fun updateUserOf(id: String, f: (UserData) -> UserData) { if (id == listId) return updateUser(f); if (playlist(id) == null) return; val was = userOf(id, settings.pid); val u = f(was); if (u != was) { put(ukey(id, settings.pid), u); dirty() } }
    private fun put(k: String, u: UserData) { users[k] = u; save("$k-usuario", UserData.serializer(), u) }
    /** Aplica de una vez lo recibido de la cuenta. [gone] son datos de usuario que se borran; [stale], listas cuya copia descargada ya no vale. */
    fun commit(s: Settings, u: Map<String, UserData>, gone: List<String> = emptyList(), stale: List<String> = emptyList()) {
        u.forEach { (k, v) -> put(k, v) }; gone.forEach { users.remove(it); writes.trySend("$it-usuario" to { "" }) }; stale.forEach { file("$it-directo").delete(); writes.trySend("$it-" to { "" }) }
        update { s }; if (listId.isNotEmpty()) user = userOf(listId, settings.pid)
    }
    /** Foto de cada perfil: JPEG en base64. Se pone en la web de la cuenta y va aparte de los ajustes, que se escriben a menudo. */
    var photos by mutableStateOf(read("fotos", PHOTOS).orEmpty()); private set
    fun savePhoto(pid: String, v: String) { if (photos[pid].orEmpty() == v) return; photos = if (v.isEmpty()) photos - pid else photos + (pid to v); save("fotos", PHOTOS, photos); dirty() }
    fun useProfile(pid: String) { update { it.swap(pid) }; if (listId.isNotEmpty()) user = userOf(listId, pid) }
    fun addProfile(n: String): Profile { val used = settings.profs.map { it.c }; val p = Profile("u" + java.lang.Long.toString(System.currentTimeMillis(), 36) + (0..1295).random().toString(36), n.take(24), (0..5).firstOrNull { it !in used } ?: 5); update { it.copy(profs = it.profs + p) }; return p }
    fun dropProfile(pid: String) { var s = settings; if (s.profs.size < 2) return; if (s.pid == pid) s = s.swap(s.profs.first { it.id != pid }.id); savePhoto(pid, "")
        val gone = s.playlists.map { ukey(it.id, pid) }; commit(s.withoutProfile(pid).copy(lastCh = s.lastCh - gone.toSet()), emptyMap(), gone) }
    var renamed: (String, String) -> Unit = { _, _ -> }
    /** La misma lista ya estaba en la cuenta con otro identificador: se adopta aquel sin perder lo de aquí. */
    fun renamePlaylist(a: String, b: String) { renamed(a, b); val s = settings; val old = s.profs.associate { ukey(a, it.id) to ukey(b, it.id) }; val u = s.profs.associate { ukey(b, it.id) to userOf(a, it.id) }
        if (listId == a) listId = b
        commit(s.copy(playlists = s.playlists.map { if (it.id == a) it.copy(id = b) else it }, active = if (s.active == a) b else s.active, lastCh = s.lastCh.mapKeys { (k, _) -> old[k] ?: k }, locks = s.locks.mapKeys { (k, _) -> if (k == a) b else k }, allow = s.allow.mapKeys { (k, _) -> if (k.endsWith("/$a")) k.removeSuffix(a) + b else k }), u, old.keys.toList(), listOf(a)) }

    /* Listas y guía: ficheros grandes, siempre fuera del hilo principal. */
    suspend fun <T> get(k: String, s: KSerializer<T>): T? = withContext(Dispatchers.IO) { read(k, s) }
    suspend fun <T> put(k: String, s: KSerializer<T>, v: T) = withContext(Dispatchers.IO) {
        runCatching { atomic(k) { f -> f.outputStream().buffered().use { json.encodeToStream(s, v, it) } } }.onFailure { Log.add("Guardar $k", it) }; Unit
    }
    /** Cuándo se guardó. */
    suspend fun dated(k: String): Long? = withContext(Dispatchers.IO) { file(k).lastModified().takeIf { it > 0 } }
    suspend fun del(k: String) = withContext(Dispatchers.IO) { file(k).delete(); Unit }
    private fun sweep(p: String) { dir.listFiles { f -> f.name.startsWith(p) && !f.name.endsWith("-usuario.json") }?.forEach { it.delete() } }
    suspend fun clear(prefix: String) = withContext(Dispatchers.IO) { dir.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }; Unit }
}
