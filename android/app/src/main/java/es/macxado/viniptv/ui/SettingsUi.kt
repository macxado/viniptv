package es.macxado.viniptv.ui

import es.macxado.viniptv.sys.*
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import es.macxado.viniptv.*
import es.macxado.viniptv.data.*
import kotlinx.coroutines.launch

private val EVERY = listOf(-1 to "Al abrir la app", 1 to "Cada hora", 3 to "Cada 3 horas", 6 to "Cada 6 horas", 12 to "Cada 12 horas", 24 to "Cada día", 72 to "Cada 3 días", 168 to "Cada semana", 0 to "Manual")
@Composable fun SettingsScreen(m: AppModel, bottom: Dp) {
    val s = m.store.settings; val u = m.store.user; val st = m.epg.state; /* User-Agent propio: vacío, el general; si no, el de esa lista */ var ask by remember { mutableStateOf<String?>(null) }; var name by remember { mutableStateOf<String?>(null) }; var word by remember { mutableStateOf(false) }; val tv = LocalTv.current
    fun set(f: (Settings) -> Settings) = m.store.update(f)
    @Composable fun <T> pick(title: String, now: T, opts: List<Pair<T, String>>, help: String = "", put: (T) -> Unit) = Row_(title, opts.firstOrNull { it.first == now }?.second ?: "$now", help) { m.sheet = Sheet(title, opts.map { (k, n) -> Option(n, on = k == now) { put(k) } }, body = help) }
    fun epg(f: (Settings) -> Settings) { set(f); m.scope.launch { m.epg.restart() } }

    LaunchedEffect(s.playlists.map { it.id to it.updated }) { m.tally() }
    val rows = SettingRows().apply {
        items(s.playlists, { it.id }) { p -> ListCard(m, p) }
        item { Row(Modifier.padding(horizontal = if (tv) 0.dp else 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (tv) Act("Con el móvil", Modifier.weight(1.1f), Icons.Rounded.QrCode2) { m.pages += Page.Pair(null) }
            fun new(t: String) { m.pages += Page.Form(Playlist("p" + java.lang.Long.toString(System.currentTimeMillis(), 36), t), true) }
            Act("Xtream", Modifier.weight(1f), Icons.Rounded.Add, soft = true) { new("xtream") }
            Act("Lista M3U", Modifier.weight(1f), Icons.Rounded.Add, soft = true) { new("m3u") }
        } }
        if (m.src.live != null) item { Row_("Gestionar grupos", if (u.hidden.isEmpty()) "" else many(u.hidden.size, "oculto", "ocultos"), "Ocultar, ordenar y renombrar los grupos de la lista en uso.") { m.pages += Page.Groups(LIVE) } }
        item { pick("Actualizar canales, películas y series", s.refreshHours, EVERY, "No se actualiza durante la reproducción a pantalla completa.") { v -> set { it.copy(refreshHours = v) } } }
        item { pick("Actualizar la guía", s.epgHours, EVERY) { v -> set { it.copy(epgHours = v) } } }

        section("User-Agent")
        item { Row_("General", if (s.ua.isEmpty()) "Predeterminado" else uaName(s.ua), "Identificación enviada a los servidores. El de cada lista tiene prioridad.") { m.sheet = uaSheet(s.ua, "Predeterminado", { ask = "" }) { v -> set { it.copy(ua = v) } } } }
        items(s.playlists, { "ua" + it.id }) { p -> Row_("Lista «${p.name}»", if (p.ua.isEmpty()) "El general" else uaName(p.ua), "") { m.sheet = uaSheet(p.ua, "El general", { ask = p.id }) { v -> m.listUa(p.id, v) } } }

        section("Películas y series")
        item { val n = keyCount(s); Row_("Claves de API", if (n == 0) "Sin claves" else "$n de 3", "Opcional. Añaden imágenes, reparto, notas, recomendaciones y subtítulos de internet.") { m.pages += Page.Keys } }

        section("Perfiles")
        item { Toggle("Usar perfiles", s.useProfs, "Cada persona tiene sus favoritos, su progreso y sus grupos. Se elige en cada dispositivo.") { v -> m.useProfiles(v) } }
        if (s.useProfs) { items(s.profs, { "perfil" + it.id }) { p -> ItemRow(click = { m.sheet = Sheet(p.n, buildList {
            if (p.id != s.pid) add(Option("Usar este perfil", main = true) { m.profile(p.id) }); add(Option("Cambiar el nombre") { name = p.id })
            add(Option("Cambiar el color") { m.sheet = Sheet("Color", TINTS.mapIndexed { i, (n, _) -> Option(n, on = i == p.c) { set { x -> x.copy(profs = x.profs.map { if (it.id == p.id) it.copy(c = i) else it }) } } }) })
            val child = p.id in s.kids; if (child) add(Option("Elegir lo que puede ver") { m.asPin(AJUSTES) { m.pages += Page.Groups(LIVE, p.id) } })
            add(Option(if (child) "Quitar el modo infantil" else "Convertir en perfil infantil") { if (child) m.makeKid(p.id, false) else m.sheet = Sheet("¿Convertir «${p.n}» en perfil infantil?", listOf(Option("Convertir", main = true) { m.makeKid(p.id, true) }, Option("Cancelar")), body = "Solo verá los grupos que elijas. Para salir de él hará falta el PIN.") })
            if (!child) add(Option(if (p.id in s.shut) "Entrar sin PIN" else "Pedir el PIN para entrar") { m.shutProfile(p.id, p.id !in s.shut) })
            if (p.id in m.store.photos) add(Option("Quitar la foto") { m.store.savePhoto(p.id, "") })
            if (s.profs.size > 1) add(Option("Eliminar", danger = true) { m.sheet = Sheet("¿Eliminar el perfil «${p.n}»?", listOf(Option("Eliminar", danger = true) { m.dropProfile(p.id) }, Option("Cancelar")), body = "Se eliminarán sus favoritos y su progreso" + everywhere(m)) })
        }) }) { Face(p, 36.dp, m.store.photos[p.id]); Column(Modifier.weight(1f)) { Line(p.n, type.titleMedium); val t = if (p.id in s.kids) "Infantil" else if (m.guard.on && p.id in s.shut) "Pide el PIN" else ""; if (t.isNotEmpty()) Text(t, color = color.onSurfaceVariant, style = type.bodySmall) }; if (p.id == s.pid) Text("En uso", color = color.secondary, style = type.bodyMedium) } }
        if (s.profs.size < 8) item { Row_("Añadir perfil", "", "Cada perfil guarda sus favoritos, progreso, grupos, vistas y aspecto. Las listas y los ajustes técnicos son comunes." + if (m.sync.on) " La foto se pone en viniptv.macxado.wtf." else "") { name = "" } }
        if (s.profs.size > 1) item { Toggle("Elegir perfil al abrir", s.askWho) { v -> set { it.copy(askWho = v) } } } }

        section("Control parental")
        val adult = { f: () -> Unit -> m.asPin(AJUSTES, "", f) }; val locked = s.locks[m.src.playlist?.id].orEmpty()
        if (!m.guard.on) item { Row_("Crear un PIN", "", "Bloquea grupos y canales, y protege los perfiles infantiles.") { m.newPin() } }
        else {
            if (m.src.live != null) item { Row_("Grupos bloqueados", locked.count { it.startsWith("g/") }.let { if (it == 0) "Ninguno" else "$it" }, "Piden el PIN y no salen en las búsquedas.") { adult { m.pages += Page.Groups(LIVE, lock = true) } } }
            val chans = locked.filter { it.startsWith("c/") }.mapNotNull { m.src.byKey[it.drop(2)] }
            if (m.src.live != null) item { Row_("Canales bloqueados", if (chans.isEmpty()) "Ninguno" else "${chans.size}", "Bloquea un canal desde sus opciones.") { if (chans.isNotEmpty()) adult { m.sheet = Sheet("Canales bloqueados", chans.map { c -> Option(c.n, "Desbloquear") { m.lockChannel(c) } }) } } }
            item { Row_("Volver a pedir el PIN", PIN_FOR.firstOrNull { it.first == s.pinFor }?.second.orEmpty(), "Cuánto tiempo queda abierto después de escribirlo.") { adult { m.sheet = Sheet("Volver a pedir el PIN", PIN_FOR.map { (k, n) -> Option(n, on = k == s.pinFor) { set { it.copy(pinFor = k) }; m.guard.lock() } }) } } }
            item { Toggle("Pedir el PIN en Ajustes", s.pinSet, "En un perfil infantil se pide siempre.") { v -> adult { set { it.copy(pinSet = v) } } } }
            item { Row_("Cambiar el PIN", "") { adult { m.newPin() } } }
            item { Row_("Palabra de recuperación", if (s.pinWord.isEmpty()) "Sin palabra" else "Guardada", "Sirve para quitar el PIN si lo olvidas.") { adult { word = true } } }
            item { Row_("Quitar el PIN", "") { adult { m.sheet = Sheet("¿Quitar el PIN?", listOf(Option("Quitar", danger = true) { m.guard.drop(); m.say("PIN quitado") }, Option("Cancelar")), body = "Los grupos y canales bloqueados se podrán abrir, y se podrá salir de los perfiles infantiles" + everywhere(m)) } } }
        }

        section("Cuenta")
        if (!m.sync.on) item { Row_("Conectar una cuenta", "", "Sincroniza listas, perfiles, favoritos y progreso entre todos los dispositivos.") { m.pages += Page.Link } }
        else {
            item { Row_("Sincronizar ahora", if (m.sync.err.isNotEmpty()) "Sin conexión" else if (m.sync.at > 0) "Sincronizado a las ${time(m.sync.at)}" else "Conectando…", m.sync.err.ifEmpty { m.sync.mail }) { m.sync.wake(); m.say("Sincronizando…") } }
            item { Row_("Desconectar este dispositivo", "", "Los datos se conservan en este dispositivo, pero dejan de sincronizarse.") { m.sheet = Sheet("¿Desconectar de la cuenta?", listOf(Option("Desconectar", danger = true) { m.sync.leave() }, Option("Cancelar"))) } }
        }

        section("Aspecto")
        item { ThemePicker(m) }
        item { pick("Modo", s.mode, listOf("dark" to "Oscuro", "light" to "Claro", "auto" to "El del sistema"), "Los controles del vídeo son siempre oscuros.") { v -> set { it.copy(mode = v) } } }
        item { ColorPicker(m) }
        item { pick("Vista de los canales", m.chView(tv), CH_VIEWS) { v -> set { it.copy(vch = v) } } }
        item { pick("Vista de TV a la carta", s.vca, CA_VIEWS) { v -> set { it.copy(vca = v) } } }
        item { pick("Vista de películas y series", s.vvod, VOD_VIEWS) { v -> set { it.copy(vvod = v) } } }
        if (!tv && !PC) item { Toggle("Ocultar la barra de estado", s.noBar, "Se muestra al deslizar desde el borde superior.") { v -> set { it.copy(noBar = v) } } }
        item { Toggle("Desenfoque", s.blur, "Difumina el fondo de los menús en los temas translúcidos. Desactivarlo mejora el rendimiento.") { v -> set { it.copy(blur = v) } } }
        item { pick("Animaciones", s.motion, listOf("auto" to "Automáticas", "full" to "Completas", "lite" to "Reducidas"), "Automáticas respeta el ajuste de accesibilidad del dispositivo.") { v -> set { it.copy(motion = v) } } }
        if (!IOS) item { pick("Interfaz", s.tv, listOf("auto" to "Automática", "on" to "TV, con mando", "off" to if (PC) "Escritorio" else "Táctil"), "Automática selecciona la adecuada para cada dispositivo.") { v -> set { it.copy(tv = v) } } }
        item { pick("Reloj", s.h12, listOf(false to "24 horas", true to "12 horas")) { v -> set { it.copy(h12 = v) } } }

        section("Reproducción")
        item { Toggle("Abrir con el último canal", s.resumeLast) { v -> set { it.copy(resumeLast = v) } } }
        item { Toggle("Encadenar episodios", s.autoNext, "También los programas anteriores de un canal.") { v -> set { it.copy(autoNext = v) } } }
        item { Row_("Descargas", if (m.dl.all.isEmpty()) "" else bytes(m.dl.used), "Películas y episodios guardados en este dispositivo.") { m.pages += Page.Downloads } }
        if (!tv && !PC) item { Toggle("Descargar solo con Wi-Fi", s.dlWifi) { v -> set { it.copy(dlWifi = v) }; m.dl.start() } }
        if (!tv && !PC) item { Toggle("Ventana flotante al salir", s.pip, "El vídeo continúa en una ventana al cambiar de aplicación.") { v -> set { it.copy(pip = v) } } }
        item { pick("Imagen", s.aspect, ASPECTS) { v -> set { it.copy(aspect = v) } } }
        item { pick("Salto al avanzar o retroceder", s.seekStep, listOf(10 to "10 segundos", 30 to "30 segundos", 60 to "1 minuto")) { v -> set { it.copy(seekStep = v) } } }
        item { pick("Idioma de audio", s.audioLang, listOf("" to "El de la emisión", "spa" to "Español", "glg" to "Gallego", "cat" to "Catalán", "eus" to "Euskera", "eng" to "Inglés", "por" to "Portugués", "fra" to "Francés", "qaa" to "Versión original")) { v -> set { it.copy(audioLang = v) } } }
        item { pick("Canal alternativo si falla la emisión", s.backup, listOf("all" to "Cualquier lista", "list" to "Misma lista", "off" to "Desactivado"), "Busca el mismo canal en otra calidad o en otra lista.") { v -> set { it.copy(backup = v) } } }
        item { pick("Búfer contra cortes", s.buffer, listOf(0 to "Automático", 5 to "5 segundos", 10 to "10 segundos", 20 to "20 segundos"), "Evita cortes breves. Un valor alto retrasa la apertura del canal.") { v -> set { it.copy(buffer = v) } } }
        item { pick("Formato de los canales Xtream", s.fmt, FORMATS, "Automático prueba HLS y después MPEG-TS. Cada lista puede tener su propio formato.") { v -> set { it.copy(fmt = v) } } }

        section("Guía")
        item { pick("Guía en listas Xtream", s.epgSource, listOf("api" to "Canal a canal", "xmltv" to "Completa (XMLTV)"), "La guía completa permite buscar programas, pero consume más datos.") { v -> epg { it.copy(epgSource = v) } } }
        item { pick("Días de guía", s.epgDays, listOf(1 to "1 día", 2 to "2 días", 3 to "3 días")) { v -> epg { it.copy(epgDays = v) } } }
        item { pick("Ajuste horario", s.epgOffset, listOf(-12, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 12).map { it to if (it == 0) "Ninguno" else (if (it > 0) "+" else "−") + "${kotlin.math.abs(it)} h" }, "Corrige el desfase horario de la guía.") { v -> epg { it.copy(epgOffset = v) } } }
        item { Row_("Actualizar la guía ahora", if (st.busy) "Descargando…" else if (st.t > 0) "${num(st.n)} programas" else "", st.err.ifEmpty { if (m.epg.perChannel) "Se descarga al recorrer los canales." else if (st.t > 0) "Última descarga: ${date(st.t)} a las ${time(st.t)}" else "" }) { m.say("Actualizando la guía…"); m.scope.launch { m.epg.restart() } } }

        section("Acerca de")
        item { val up = m.update; val r = up.found; Row_(if (r != null) "Versión ${r.v} disponible" else "Actualizaciones", when (up.state) { Update.S.CHECKING -> "Buscando…"; Update.S.LOADING -> "Descargando ${(up.part * 100).toInt()} %"; Update.S.READY -> "Instalar"; Update.S.NEW -> "Instalar"; else -> if (up.checked > 0) "Al día" else BuildVersion },
            up.error.ifEmpty { if (r != null) "Los datos y los ajustes se conservan." else if (up.checked > 0) "Última comprobación a las ${time(up.checked)}." else "Pulsa para buscar una versión nueva." }) { if (r != null && up.state != Update.S.CHECKING) { if (up.state == Update.S.READY) up.install() else if (up.state != Update.S.LOADING) m.offer(r) } else up.check { m.offer(it) } } }
        item { Row_("Privacidad", "", "Qué datos se usan y cómo se protegen.") { m.sheet = Sheet("Privacidad", if (m.tv) listOf(Option("Cerrar", main = true) {}) else emptyList(), body = PRIVACY) } }
        item { Toggle("Avisar de versiones nuevas", s.autoUp) { v -> set { it.copy(autoUp = v) } } }
        item { Row_("Registro de errores", "", "Información de diagnóstico, sin usuarios ni contraseñas.") { val l = Log.all(); m.sheet = Sheet("Registro de errores", body = if (l.isEmpty()) "Sin errores." else l.joinToString("\n\n")) } }
        item { ViniPtvLogo(LogoVariant.Wordmark, Modifier.padding(start = 20.dp, top = 24.dp), 13.dp) }
        item { Text("Versión ${BuildVersion}. Esta aplicación no incluye canales ni contenidos.\n\nSoftware libre con licencia GPL-3.0. Código: github.com/macxado/viniptv.\n\nTipografía Geist (OFL 1.1). $ENGINE\n\nFichas con tu clave de TMDB. $CREDIT", Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp), color.onSurfaceVariant, style = type.bodyMedium) }
    }
    val ls = androidx.compose.foundation.lazy.rememberLazyListState(); val ss = rememberScrollState()
    val title: @Composable () -> Unit = { Row(verticalAlignment = Alignment.CenterVertically) { Head("Ajustes", Modifier.weight(1f)); if (s.many) Box(Modifier.padding(end = 12.dp).clip(CircleShape).clickable(onClickLabel = "Cambiar de perfil") { m.pb.stop(); m.choosing = true }.padding(6.dp)) { Face(s.profile, 36.dp, m.store.photos[s.pid]) } } }
    BoxWithConstraints(Modifier.fillMaxSize()) { val cols = if (tv) 1 else (maxWidth / 600.dp).toInt().coerceIn(1, 3); val side = if (tv) 0.dp else ((maxWidth - 900.dp * cols) / 2).coerceAtLeast(0.dp); val up = if (tv) 27.dp else if (PC) 12.dp else 0.dp
        if (cols == 1) LazyColumn(Modifier.fillMaxSize().topPadding().bar(ls), ls, contentPadding = PaddingValues(start = side, end = side, top = up, bottom = bottom + 24.dp)) {
            if (!tv) item { title() }
            rows.all.forEach { p -> p.title?.let { t -> item { Section(t) } }; p.rows.forEach { (k, r) -> item(k) { r() } } }
        }
        // Con sitio de sobra, los apartados se reparten en dos o tres columnas.
        else Column(Modifier.fillMaxSize().topPadding().bar(ss).verticalScroll(ss).padding(start = side, end = side, top = up, bottom = bottom + 24.dp)) { title()
            Columns(cols) { rows.all.forEach { p -> Column(Modifier.padding(bottom = 28.dp)) { p.title?.let { Section(it, 5.dp) }; p.rows.forEach { (k, r) -> key(k) { r() } } } } } }
    }
    name?.let { id -> TextAsk(if (id.isEmpty()) "Perfil nuevo" else "Nombre del perfil", s.profs.firstOrNull { it.id == id }?.n.orEmpty(), "", { name = null }, "Nombre") { v -> if (v.isNotEmpty()) { if (id.isEmpty()) { m.store.addProfile(v) } else set { x -> x.copy(profs = x.profs.map { if (it.id == id) it.copy(n = v.take(24)) else it }) } } } }
    if (word) TextAsk("Palabra de recuperación", "", "Vacía, para no usarla.", { word = false }, "Palabra") { v -> m.guard.word(v); m.say(if (v.isEmpty()) "Sin palabra de recuperación" else "Palabra guardada") }
    ask?.let { id -> TextAsk("User-Agent propio", if (id.isEmpty()) s.ua else m.store.playlist(id)?.ua.orEmpty(), "Se envía al servidor sin modificar.", { ask = null }) { v -> if (id.isEmpty()) set { it.copy(ua = v) } else m.listUa(id, v) } }
}
private val PIN_FOR = listOf(0 to "Cada vez", 15 to "15 minutos después", 60 to "Una hora después", -1 to "Al cerrar la app")
private fun everywhere(m: AppModel) = if (m.sync.on) ", en todos los dispositivos de la cuenta." else "."
val BuildVersion = BuildConfig.VERSION_NAME

/** Las filas de Ajustes por apartados, para ponerlas seguidas o en columnas. */
private class SettingRows { class Part(val title: String?) { val rows = ArrayList<Pair<Any?, @Composable () -> Unit>>() }
    val all = arrayListOf(Part(null)); fun section(t: String) { all += Part(t) }
    fun item(row: @Composable () -> Unit) { all.last().rows += null to row }
    fun <T> items(l: List<T>, id: (T) -> Any, row: @Composable (T) -> Unit) = l.forEach { x -> all.last().rows += id(x) to { row(x) } }
}
/** Reparte sus hijos, en orden, en [n] columnas de altura lo más parecida posible. */
@Composable private fun Columns(n: Int, content: @Composable () -> Unit) = Layout(content) { ms, c ->
    val w = c.maxWidth / n; val pl = ms.map { it.measure(Constraints.fixedWidth(w)) }; val h = pl.map { it.height }
    fun split(cap: Int): List<Int> { var col = 0; var y = 0; return h.map { if (y > 0 && y + it > cap) { col++; y = 0 }; y += it; col } }
    val sums = h.indices.flatMap { i -> (i until h.size).map { j -> h.subList(i, j + 1).sum() } }.filter { it >= (h.maxOrNull() ?: 0) }.sorted()
    val cap = sums.firstOrNull { split(it).last() < n } ?: 0; val at = split(cap)
    layout(c.maxWidth, cap) { val y = IntArray(n); pl.forEachIndexed { i, p -> val k = at[i].coerceAtMost(n - 1); p.placeRelative(k * w, y[k]); y[k] += p.height } }
}
@Composable private fun Section(t: String, top: androidx.compose.ui.unit.Dp = 32.dp) = Text(t, Modifier.padding(start = if (LocalTv.current) 14.dp else 20.dp, end = 20.dp, top = top, bottom = 6.dp), style = type.titleLargeEmphasized)
@Composable private fun Row_(title: String, value: String, help: String = "", click: () -> Unit) = ItemRow(click = click) {
    Column(Modifier.weight(1f)) { Text(title, style = type.titleMedium); if (help.isNotEmpty()) Text(help, Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall) }
    if (value.isNotEmpty()) Line(value, type.bodyMedium.copy(fontFeatureSettings = TNUM), color.secondary, Modifier.widthIn(max = 170.dp))
}
@Composable private fun Toggle(title: String, on: Boolean, help: String = "", put: (Boolean) -> Unit) = ItemRow(Modifier.semantics { toggleableState = ToggleableState(on); role = Role.Switch }, click = { put(!on) }) {
    Column(Modifier.weight(1f)) { Text(title, style = type.titleMedium); if (help.isNotEmpty()) Text(help, Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall) }; Switch(on, null)
}
@Composable private fun RowScope.Stat(n: String, what: String) = Column(Modifier.weight(1f).semantics(true) {}) { Line(n, type.titleLargeEmphasized.copy(fontFeatureSettings = TNUM)); Line(what, type.bodySmall, color.onSurfaceVariant) }
@Composable private fun ListCard(m: AppModel, p: Playlist) {
    val on = m.src.playlist?.id == p.id; val i = p.info; val tv = LocalTv.current; val src = remember { MutableInteractionSource() }; val foc by src.collectIsFocusedAsState(); val lit = tv && foc
    fun options() { m.sheet = Sheet(p.name, buildList {
        if (!on) add(Option("Usar esta lista") { m.use(p) }); add(Option("Actualizar") { m.refresh(p) }); if (tv) add(Option("Editar con el móvil") { m.pages += Page.Pair(p) }); add(Option("Editar") { m.pages += Page.Form(p, false) })
        add(Option("Eliminar", danger = true) { m.sheet = Sheet("¿Eliminar «${p.name}»?", listOf(Option("Eliminar", danger = true) { m.remove(p) }, Option("Cancelar")), body = "Se eliminarán también sus favoritos y su progreso" + everywhere(m) + if (m.dl.all.any { it.list == p.id && it.done }) " Las descargas se conservan en este dispositivo." else "") })
    }) }
    Lit(lit) { Column(Modifier.fillMaxWidth().padding(horizontal = if (tv) 0.dp else 20.dp, vertical = 5.dp).picked(lit, if (tv) MaterialTheme.shapes.large else MaterialTheme.shapes.extraLarge, if (on) color.surfaceContainerHigh else color.surfaceContainerLow).clickable(src, if (tv) null else LocalIndication.current, enabled = tv || !on, onClickLabel = if (tv) "Opciones" else "Usar esta lista") { if (tv) options() else m.use(p) }.padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Line(p.name, type.titleLargeEmphasized, modifier = Modifier.weight(1f)); if (on) Text("En uso", Modifier.clip(CircleShape).background(if (lit) color.outlineVariant else color.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 5.dp), style = type.labelMedium)
            if (!tv) RoundIcon(Icons.Rounded.MoreVert, "Opciones de ${p.name}") { options() }
        }
        Text(if (p.xtream) "Xtream Codes" else "Lista M3U", color = color.secondary, style = type.bodyMedium)
        if (p.updated > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
            val known = p.counted > 0; Stat(num(p.count), if (p.count == 1) "Canal" else "Canales"); Stat(if (known) num(p.movies) else "…", if (known && p.movies == 1) "Película" else "Películas"); Stat(if (known) num(p.shows) else "…", if (known && p.shows == 1) "Serie" else "Series")
        }
        if (m.updating && on) Text("Actualizando…", Modifier.padding(top = 4.dp), color.onSurfaceVariant, style = type.bodySmall)
        else if (p.updated > 0) Text("Actualizada el ${date(p.updated)} a las ${time(p.updated)}", Modifier.padding(top = 4.dp), color.onSurfaceVariant, style = type.bodySmall)
        if (i != null) Text((if (i.exp > 0) "Caduca el ${date(i.exp * 1000)}" else "Sin fecha de caducidad") + if (i.max > 0) " · ${i.act} de ${i.max} conexiones en uso" else "", Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall)
    }
}}
/** Resumen de `servidor/cuenta.py` (`p_privacidad`). El mismo texto que `F.PRIV` en `settings.js`. */
const val PRIVACY = "Sin cuenta, todo se queda en este dispositivo.\n\nCon cuenta, se guardan en el servidor tu correo, tus dispositivos, tus listas, tus perfiles, tus favoritos, tu progreso y, si los pones, tus claves de API y tu PIN. Todo viaja cifrado y, salvo tu correo y el nombre de tus dispositivos, se guarda cifrado.\n\nCon tus claves de API, a TMDB, OMDb y OpenSubtitles se les envía el título de lo que abres, nunca tu lista.\n\nSin publicidad ni seguimiento. Puedes borrar tu cuenta cuando quieras.\n\nMás información en viniptv.macxado.wtf/privacidad"
