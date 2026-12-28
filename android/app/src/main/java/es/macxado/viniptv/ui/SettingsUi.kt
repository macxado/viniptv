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
/** Las filas de un apartado. El menú que lleva a cada uno está en `SettingsMenu.kt`. */
@Composable fun SettingsPart(m: AppModel, part: Part, bottom: Dp, top: Dp = 0.dp, title: (@Composable () -> Unit)? = null) {
    val s = m.store.settings; val u = m.store.user; val st = m.epg.state; /* User-Agent propio: vacío, el general; si no, el de esa lista */ var ask by remember { mutableStateOf<String?>(null) }; var name by remember { mutableStateOf<String?>(null) }; var word by remember { mutableStateOf(false) }; val tv = LocalTv.current
    fun set(f: (Settings) -> Settings) = m.store.update(f)
    @Composable fun <T> pick(title: String, now: T, opts: List<Pair<T, String>>, help: String = "", art: (@Composable (T) -> Unit)? = null, demo: (@Composable (T) -> Unit)? = null, note: String = help, put: (T) -> Unit) = Row_(title, opts.firstOrNull { it.first == now }?.second ?: "$now", help) { m.sheet = Sheet(title, opts.map { (k, n) -> Option(n, on = k == now, art = art?.let { a -> { a(k) } }) { put(k) } }, body = note, demo = demo?.let { d -> { i -> d(opts[i].first) } }) }
    /** Un interruptor que se ve: en vez de cambiar a ciegas, enseña cómo queda sin él y con él. [art]: su muestra en `Samples.kt`. */
    @Composable fun flip(title: String, on: Boolean, help: String, art: String, put: (Boolean) -> Unit) = pick(title, on, listOf(false to "Desactivado", true to "Activado"), help, art = { Sample(art + if (it) 1 else 0) }, put = put)
    fun epg(f: (Settings) -> Settings) { set(f); m.scope.launch { m.epg.restart() } }

    LaunchedEffect(s.playlists.map { it.id to it.updated }) { m.tally() }
    val rows = SettingRows().apply { when (part) {
        Part.LISTS -> {
            items(s.playlists, { it.id }) { p -> ListCard(m, p) }
            item { Row(Modifier.padding(horizontal = if (tv) 0.dp else 20.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
                if (tv) Act("Con el móvil", Modifier.weight(1.1f), Icons.Rounded.QrCode2) { m.pages += Page.Pair(null) }
                fun new(t: String) { m.pages += Page.Form(Playlist("p" + java.lang.Long.toString(System.currentTimeMillis(), 36), t), true) }
                Act("Xtream", Modifier.weight(1f), Icons.Rounded.Add, soft = true) { new("xtream") }
                Act("Lista M3U", Modifier.weight(1f), Icons.Rounded.Add, soft = true) { new("m3u") }
            } }
            if (m.src.live != null) item { Row_("Gestionar grupos", if (u.hidden.isEmpty()) "" else many(u.hidden.size, "oculto", "ocultos"), "Ocultar, ordenar y renombrar los grupos de la lista en uso.") { m.pages += Page.Groups(LIVE) } }
            item { pick("Actualizar canales, películas y series", s.refreshHours, EVERY, "No se actualiza durante la reproducción a pantalla completa.") { v -> set { it.copy(refreshHours = v) } } }
            if (m.wires.able && s.playlists.isNotEmpty()) { head("WireGuard"); items(s.playlists, { "wg" + it.id }) { p -> val w = m.wires.of(p.id); Row_("Lista «${p.name}»", if (w?.on == true) w.name else "Desactivado", "") { m.pages += Page.Tunnel(p.id) } } }
            head("User-Agent")
            item { Row_("General", if (s.ua.isEmpty()) "Predeterminado" else uaName(s.ua), "Identificación enviada a los servidores. El de cada lista tiene prioridad.") { m.sheet = uaSheet(s.ua, "Predeterminado", { ask = "" }) { v -> set { it.copy(ua = v) } } } }
            items(s.playlists, { "ua" + it.id }) { p -> Row_("Lista «${p.name}»", if (p.ua.isEmpty()) "El general" else uaName(p.ua), "") { m.sheet = uaSheet(p.ua, "El general", { ask = p.id }) { v -> m.listUa(p.id, v) } } }
        }
        Part.HOME -> {
            item { flip("Pantalla de inicio", s.home, "La app se abre con tus canales, lo que dejaste a medias, los partidos de hoy y lo último añadido." + if (!tv && !PC) " En el móvil, Buscar pasa a la parte de arriba." else "", "home") { v -> set { it.copy(home = v) } } }
            if (s.home && s.football) item { flip("Ocultar el marcador", s.noScore, "En los partidos de Inicio no se ve el resultado.", "score") { v -> set { it.copy(noScore = v) } } }
            if (m.host.isTv) item { flip("Continuar viendo en la TV", s.tvHome, "Lo que dejas a medias sale también en la pantalla de inicio de tu TV. Nunca lo de perfiles infantiles o con PIN ni lo de grupos bloqueados.", "row") { v -> set { it.copy(tvHome = v) } } }
        }
        Part.LIVE -> {
            val boot = m.host.boot; if (tv && boot != null) item { Toggle("Abrir al encender la TV", boot.on, "Al encenderla desde cero. Al salir del reposo, la TV vuelve a donde estaba.") { v -> boot.turn(v)?.let(m::say) } }
            item { flip("Abrir con el último canal", s.resumeLast, "Al abrir la app se pone el último canal que viste.", "last") { v -> set { it.copy(resumeLast = v) } } }
            item { pick("Vista de los canales", m.chView(tv), CH_VIEWS, art = { ViewArt(it) }) { v -> set { it.copy(vch = v) } } }
            item { pick("Vista de TV a la carta", s.vca, CA_VIEWS, art = { ViewArt(m.caArt(it)) }) { v -> set { it.copy(vca = v) } } }
            item { val n = m.src.channels(Source.FAV).size; Row_("Ordenar favoritos", if (n == 0) "Sin favoritos" else "$n", "El orden en el que salen tus canales.") { m.pages += Page.Favs } }
            head("Guía")
            item { pick("Guía en listas Xtream", s.epgSource, listOf("api" to "Canal a canal", "xmltv" to "Completa (XMLTV)"), "La guía completa permite buscar programas, pero consume más datos.") { v -> epg { it.copy(epgSource = v) } } }
            item { pick("Días de guía", s.epgDays, listOf(1 to "1 día", 2 to "2 días", 3 to "3 días")) { v -> epg { it.copy(epgDays = v) } } }
            item { Toggle("Completar la guía", s.epgFill, "Si a un canal de España le falta programación, la pone una guía pública de tres días (EPG dobleM).") { v -> epg { it.copy(epgFill = v) } } }
            item { pick("Ajuste horario", s.epgOffset, listOf(-12, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 12).map { it to if (it == 0) "Ninguno" else (if (it > 0) "+" else "−") + "${kotlin.math.abs(it)} h" }, "Corrige el desfase horario de la guía.") { v -> epg { it.copy(epgOffset = v) } } }
            item { val n = m.bell.shows().size; Row_("Avisos de programas", if (n == 0) "Ninguno" else "$n", "Para añadir uno, abre un programa que aún no ha empezado y pulsa «Avisarme cuando empiece».") { m.showBells(true) } }
            item { pick("Actualizar la guía", s.epgHours, EVERY) { v -> set { it.copy(epgHours = v) } } }
            item { Row_("Actualizar la guía ahora", if (st.busy) "Descargando…" else if (st.t > 0) "${num(st.n)} programas" else "", st.err.ifEmpty { if (m.epg.perChannel) "Se descarga al recorrer los canales." else if (st.t > 0) "Última descarga: ${date(st.t)} a las ${time(st.t)}" else "" }) { m.say("Actualizando la guía…"); m.scope.launch { m.epg.restart() } } }
        }
        Part.VOD -> {
            item { pick("Vista de películas y series", s.vvod, VOD_VIEWS, art = { ViewArt(m.vodArt(it)) }) { v -> set { it.copy(vvod = v) } } }
            item { flip("Encadenar episodios", s.autoNext, "Al terminar uno, empieza el siguiente. También en los programas anteriores de un canal.", "next") { v -> set { it.copy(autoNext = v) } } }
            item { val n = keyCount(s); Row_("Claves de API", if (n == 0) "Sin claves" else "$n de 3", "Opcional. Añaden imágenes, reparto, notas, recomendaciones y subtítulos de internet.") { m.pages += Page.Keys } }
        }
        Part.FOOTBALL -> { val many = COMPS.count { it.slug !in m.foot.hidden }; val teams = m.foot.teams.size
            item { Toggle("Sección de fútbol", s.football, "Los partidos del día y en qué canal de tu lista se ven.") { v -> set { it.copy(football = v) } } }
            if (s.football) {
                item { Row_("Mis equipos", if (teams == 0) "Ninguno" else "$teams", "Sus partidos salen los primeros.") { m.pages += Page.Teams } }
                item { Row_("Ligas", if (many == COMPS.size) "Todas" else if (many == 0) "Ninguna" else "$many de ${COMPS.size}", "Elige las que quieres ver.") { m.pages += Page.Comps } }
                if (m.src.live != null && !m.kid) item { val n = m.src.groups.count { it.id in u.foot }; Row_("Grupos de fútbol", if (n == 0) "Automático" else "$n", "Los canales de estos grupos salen los primeros. En automático, los de España.") { m.pages += Page.Groups(LIVE, foot = true) } }
                head("Avisos")
                item { Toggle("Avisar de los partidos de mis equipos", s.kick, if (teams == 0) "Primero elige tus equipos." else if (tv && !PC) "En la TV, el aviso sale con la app abierta." else if (PC) "El aviso sale con la app abierta." else "También con la app cerrada.") { v -> set { it.copy(kick = v) }; if (v && teams == 0) m.pages += Page.Teams } }
                item { pick("Cuándo avisar", s.kickMin, Bell.LEADS) { v -> set { it.copy(kickMin = v) } } }
                val r = m.bell.ringer; if (!tv && r != null && !r.allowed && m.bell.wants) item { Row_("Permitir los avisos", "", "Este dispositivo no deja que VINIPTV te avise.") { if (!r.open()) m.say("Actívalos en los ajustes del dispositivo") } }
                item { val n = m.bell.matches().size; Row_("Próximos avisos", if (n == 0) "Ninguno" else "$n", "Para añadir otro partido, ábrelo en Fútbol y pulsa «Avisarme».") { m.showBells() } }
            }
        }
        Part.DOWNLOADS -> {
            item { Row_("Ver las descargas", if (m.dl.all.isEmpty()) "" else bytes(m.dl.used), "Películas y episodios guardados en este dispositivo.") { m.pages += Page.Downloads } }
            if (!tv && !PC) item { Toggle("Descargar solo con Wi-Fi", s.dlWifi) { v -> set { it.copy(dlWifi = v) }; m.dl.start() } }
        }
        Part.PROFILES -> {
            item { Toggle("Usar perfiles", s.people, "Cada persona tiene sus favoritos, su progreso y sus grupos. Se elige en cada dispositivo." + if (!s.people && s.profs.size > 1) " Ya hay ${s.profs.size} creados." else "") { v -> m.useProfiles(v) } }
            if (s.people) { items(s.profs, { "perfil" + it.id }) { p -> ItemRow(click = { m.sheet = Sheet(p.n, buildList {
                if (p.id != s.pid) add(Option("Usar este perfil", main = true, icon = Icons.Rounded.Check) { m.profile(p.id) }); add(Option("Cambiar el nombre", icon = Icons.Rounded.Edit) { name = p.id })
                add(Option("Cambiar el color", icon = Icons.Rounded.Palette) { m.sheet = Sheet("Color", TINTS.mapIndexed { i, (n, c) -> Option(n, on = i == p.c, art = { Box(Modifier.size(40.dp).background(c, androidx.compose.foundation.shape.CircleShape)) }) { set { x -> x.copy(profs = x.profs.map { if (it.id == p.id) it.copy(c = i) else it }) } } }) })
                val child = p.id in s.kids; if (child) add(Option("Elegir lo que puede ver", icon = Icons.Rounded.Tune) { m.asPin(AJUSTES) { m.pages += Page.Groups(LIVE, p.id) } })
                add(Option(if (child) "Quitar el modo infantil" else "Convertir en perfil infantil", icon = Icons.Rounded.ChildCare) { if (child) m.makeKid(p.id, false) else m.sheet = Sheet("¿Convertir «${p.n}» en perfil infantil?", listOf(Option("Convertir", main = true) { m.makeKid(p.id, true) }, Option("Cancelar")), body = "Solo verá los grupos que elijas. Para salir de él hará falta el PIN.") })
                if (!child) add(Option(if (p.id in s.shut) "Entrar sin PIN" else "Pedir el PIN para entrar", icon = if (p.id in s.shut) Icons.Rounded.LockOpen else Icons.Rounded.Lock) { m.shutProfile(p.id, p.id !in s.shut) })
                if (p.id in m.store.photos) add(Option("Quitar la foto", icon = Icons.Rounded.HideImage) { m.store.savePhoto(p.id, "") })
                if (s.profs.size > 1) add(Option("Eliminar", danger = true, icon = Icons.Rounded.Delete) { m.sheet = Sheet("¿Eliminar el perfil «${p.n}»?", listOf(Option("Eliminar", danger = true) { m.dropProfile(p.id) }, Option("Cancelar")), body = "Se eliminarán sus favoritos y su progreso" + everywhere(m)) })
            }) }) { Face(p, 36.dp, m.store.photos[p.id]); Column(Modifier.weight(1f)) { Line(p.n, type.titleMedium); val t = if (p.id in s.kids) "Infantil" else if (m.guard.on && p.id in s.shut) "Pide el PIN" else ""; if (t.isNotEmpty()) Text(t, color = color.onSurfaceVariant, style = type.bodySmall) }; if (p.id == s.pid) Text("En uso", color = color.secondary, style = type.bodyMedium) } }
            if (s.profs.size < 8) item { Row_("Añadir perfil", "", "Cada perfil guarda sus favoritos, progreso, grupos, vistas y aspecto. Las listas y los ajustes técnicos son comunes." + if (m.sync.on) " La foto se pone en viniptv.macxado.wtf." else "") { name = "" } }
            if (s.profs.size > 1) item { flip("Elegir perfil al abrir", s.askWho, "Pregunta quién eres cada vez que abres la app.", "who") { v -> set { it.copy(askWho = v) } } } }
        }
        Part.PARENTAL -> {
            val adult = { f: () -> Unit -> m.asPin(AJUSTES, "", then = f) }; val locked = s.locks[m.src.playlist?.id].orEmpty()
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
        }
        Part.ACCOUNT -> {
            if (!m.sync.on) item { Row_("Conectar una cuenta", "", "Sincroniza listas, perfiles, favoritos y progreso entre todos los dispositivos.") { m.pages += Page.Link } }
            else {
                item { Row_("Sincronizar ahora", if (m.sync.err.isNotEmpty()) "Sin conexión" else if (m.sync.at > 0) "Sincronizado a las ${time(m.sync.at)}" else "Conectando…", m.sync.err.ifEmpty { m.sync.mail }) { m.sync.wake(); m.say("Sincronizando…") } }
                item { Row_("Desconectar este dispositivo", "", "Los datos se conservan en este dispositivo, pero dejan de sincronizarse.") { m.sheet = Sheet("¿Desconectar de la cuenta?", listOf(Option("Desconectar", danger = true) { m.sync.leave() }, Option("Cancelar"))) } }
        }
        }
        Part.PLAYBACK -> {
            item { pick("Imagen", s.aspect, ASPECTS, art = { Sample(it) }, note = "Así queda una película panorámica.") { v -> set { it.copy(aspect = v) } } }
            item { pick("Salto al avanzar o retroceder", s.seekStep, listOf(10 to "10 segundos", 30 to "30 segundos", 60 to "1 minuto")) { v -> set { it.copy(seekStep = v) } } }
            item { pick("Idioma de audio", s.audioLang, listOf("" to "El de la emisión", "spa" to "Español", "glg" to "Gallego", "cat" to "Catalán", "eus" to "Euskera", "eng" to "Inglés", "por" to "Portugués", "fra" to "Francés", "qaa" to "Versión original")) { v -> set { it.copy(audioLang = v) } } }
            item { pick("Tamaño de los subtítulos", s.subSize, listOf(75 to "Pequeño", 0 to "Normal", 130 to "Grande", 160 to "Muy grande"), demo = { SubDemo(it) }, note = "Así se ven a pantalla completa.") { v -> set { it.copy(subSize = v) } } }
            if (!tv && !PC) item { flip("Ventana flotante al salir", s.pip, "El vídeo continúa en una ventana al cambiar de aplicación.", "pip") { v -> set { it.copy(pip = v) } } }
            head("Conexión")
            item { pick("Canal alternativo si falla la emisión", s.backup, listOf("all" to "Cualquier lista", "list" to "Misma lista", "off" to "Desactivado"), "Busca el mismo canal en otra calidad o en otra lista.") { v -> set { it.copy(backup = v) } } }
            item { pick("Búfer contra cortes", s.buffer, listOf(0 to "Automático", 5 to "5 segundos", 10 to "10 segundos", 20 to "20 segundos"), "Evita cortes breves. Un valor alto retrasa la apertura del canal.") { v -> set { it.copy(buffer = v) } } }
            item { pick("Formato de los canales Xtream", s.fmt, FORMATS, "Automático prueba HLS y después MPEG-TS. Cada lista puede tener su propio formato.") { v -> set { it.copy(fmt = v) } } }
        }
        Part.LOOK -> {
            item { ThemePicker(m) }
            item { pick("Modo", s.mode, listOf("dark" to "Oscuro", "light" to "Claro", "auto" to "El del sistema"), "Los controles del vídeo son siempre oscuros.", art = { Sample(it) }) { v -> set { it.copy(mode = v) } } }
            item { ColorPicker(m) }
            head("Pantalla")
            if (m.lists) item { flip("Mostrar el nombre de la lista", s.listName, "En pequeño, con el logo. Pulsa el logo para cambiar de lista.", "name") { v -> set { it.copy(listName = v) } } }
            item { pick("Reloj", s.h12, listOf(false to "24 horas", true to "12 horas"), art = { Sample(if (it) "clock1" else "clock0") }, note = "Así se ven las horas en toda la app.") { v -> set { it.copy(h12 = v) } } }
            if (!tv && !PC) item { flip("Ocultar la barra de estado", s.noBar, "Se muestra al deslizar desde el borde superior.", "bar") { v -> set { it.copy(noBar = v) } } }
            item { flip("Desenfoque", s.blur, "Difumina el fondo de los menús en los temas translúcidos. Desactivarlo mejora el rendimiento.", "blur") { v -> set { it.copy(blur = v) } } }
            item { pick("Animaciones", s.motion, listOf("auto" to "Automáticas", "full" to "Completas", "lite" to "Reducidas"), "Automáticas respeta el ajuste de accesibilidad del dispositivo.") { v -> set { it.copy(motion = v) } } }
            if (!IOS) item { pick("Interfaz", s.tv, listOf("auto" to "Automática", "on" to "TV, con mando", "off" to if (PC) "Escritorio" else "Táctil"), "Automática selecciona la adecuada para cada dispositivo.", art = { Sample(when (it) { "on" -> "remote"; "off" -> if (PC) "desk" else "touch"; else -> "either" }) }) { v -> set { it.copy(tv = v) } } }
        }
        Part.ABOUT -> {
            item { val up = m.update; val r = up.found; Row_(if (r != null) "Versión ${r.v} disponible" else "Actualizaciones", when (up.state) { Update.S.CHECKING -> "Buscando…"; Update.S.LOADING -> "Descargando ${(up.part * 100).toInt()} %"; Update.S.READY -> "Instalar"; Update.S.NEW -> "Instalar"; else -> if (up.checked > 0) "Al día" else BuildVersion },
                up.error.ifEmpty { if (r != null) "Los datos y los ajustes se conservan." else if (up.checked > 0) "Última comprobación a las ${time(up.checked)}." else "Pulsa para buscar una versión nueva." }) { if (r != null && up.state != Update.S.CHECKING) { if (up.state == Update.S.READY) up.install() else if (up.state != Update.S.LOADING) m.offer(r) } else up.check { m.offer(it) } } }
            item { Toggle("Avisar de versiones nuevas", s.autoUp) { v -> set { it.copy(autoUp = v) } } }
            item { Row_("Privacidad", "", "Qué datos se usan y cómo se protegen.") { m.sheet = Sheet("Privacidad", if (m.tv) listOf(Option("Cerrar", main = true) {}) else emptyList(), body = PRIVACY) } }
            if (m.sync.on) item { Toggle("Enviar registro", s.sendLog && s.logSaid, "Cómo funciona la app, cómo se conecta tu lista y qué falla, sin nombres de canales ni contraseñas. Se borra a las 2 semanas. Vale para todos tus dispositivos.") { v -> set { it.copy(sendLog = v, logSaid = true) } } }
            item { Row_("Registro", "", "Información de diagnóstico, sin usuarios ni contraseñas.") { val l = Log.all(); m.sheet = Sheet("Registro de errores", body = if (l.isEmpty()) "Sin errores." else l.joinToString("\n\n")) } }
            item { ViniPtvLogo(LogoVariant.Wordmark, Modifier.padding(start = 20.dp, top = 24.dp), 13.dp) }
            item { Text("Versión ${BuildVersion}. Esta aplicación no incluye canales ni contenidos.\n\nSoftware libre con licencia GPL-3.0. Código: github.com/macxado/viniptv.\n\nTipografía Geist (OFL 1.1). $ENGINE\n\nFichas con tu clave de TMDB. $CREDIT", Modifier.padding(20.dp, 12.dp, 20.dp, 20.dp), color.onSurfaceVariant, style = type.bodyMedium) }
        }
    } }
    val ls = androidx.compose.foundation.lazy.rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().bar(ls), ls, contentPadding = PaddingValues(top = top, bottom = bottom + 24.dp)) { if (title != null) item { title() }; rows.all.forEach { (k, r) -> item(k) { r() } } }
    name?.let { id -> TextAsk(if (id.isEmpty()) "Perfil nuevo" else "Nombre del perfil", s.profs.firstOrNull { it.id == id }?.n.orEmpty(), "", { name = null }, "Nombre") { v -> if (v.isNotEmpty()) { if (id.isEmpty()) { m.store.addProfile(v) } else set { x -> x.copy(profs = x.profs.map { if (it.id == id) it.copy(n = v.take(24)) else it }) } } } }
    if (word) TextAsk("Palabra de recuperación", "", "Vacía, para no usarla.", { word = false }, "Palabra") { v -> m.guard.word(v); m.say(if (v.isEmpty()) "Sin palabra de recuperación" else "Palabra guardada") }
    ask?.let { id -> TextAsk("User-Agent propio", if (id.isEmpty()) s.ua else m.store.playlist(id)?.ua.orEmpty(), "Se envía al servidor sin modificar.", { ask = null }) { v -> if (id.isEmpty()) set { it.copy(ua = v) } else m.listUa(id, v) } }
}
private val PIN_FOR = listOf(0 to "Cada vez", 15 to "15 minutos después", 60 to "Una hora después", -1 to "Al cerrar la app")
private fun everywhere(m: AppModel) = if (m.sync.on) ", en todos los dispositivos de la cuenta." else "."
val BuildVersion = BuildConfig.VERSION_NAME

private class SettingRows { val all = ArrayList<Pair<Any?, @Composable () -> Unit>>()
    fun item(row: @Composable () -> Unit) { all += null to row }
    fun head(t: String) = item { Text(t, Modifier.padding(start = if (LocalTv.current) 14.dp else 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp), style = type.titleMediumEmphasized) }
    fun <T> items(l: List<T>, id: (T) -> Any, row: @Composable (T) -> Unit) = l.forEach { x -> all += id(x) to { row(x) } }
}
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
        if (!on) add(Option("Usar esta lista", icon = Icons.Rounded.Check) { m.use(p) }); add(Option("Actualizar", icon = Icons.Rounded.Refresh) { m.refresh(p) }); if (tv) add(Option("Editar con el móvil", icon = Icons.Rounded.Smartphone) { m.pages += Page.Pair(p) }); add(Option("Editar", icon = Icons.Rounded.Edit) { m.pages += Page.Form(p, false) }); if (m.wires.able) add(Option("WireGuard", if (m.wires.on(p.id)) "Activado" else "Desactivado", icon = Icons.Rounded.VpnKey) { m.pages += Page.Tunnel(p.id) })
        add(Option("Eliminar", danger = true, icon = Icons.Rounded.Delete) { m.sheet = Sheet("¿Eliminar «${p.name}»?", listOf(Option("Eliminar", danger = true) { m.remove(p) }, Option("Cancelar")), body = "Se eliminarán también sus favoritos y su progreso" + everywhere(m) + if (m.dl.all.any { it.list == p.id && it.done }) " Las descargas se conservan en este dispositivo." else "") })
    }) }
    Lit(lit) { Column(Modifier.fillMaxWidth().padding(horizontal = if (tv) 0.dp else 20.dp, vertical = 5.dp).picked(lit, if (tv) MaterialTheme.shapes.large else MaterialTheme.shapes.extraLarge, if (on) color.surfaceContainerHigh else color.surfaceContainerLow).clickable(src, if (tv) null else LocalIndication.current, enabled = tv || !on && m.entering != p.id, onClickLabel = if (tv) "Opciones" else "Usar esta lista") { if (tv) options() else m.use(p) }.padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Line(p.name, type.titleLargeEmphasized, modifier = Modifier.weight(1f)); val now = if (m.entering == p.id) "Abriendo…" else if (on) "En uso" else ""; if (now.isNotEmpty()) Text(now, Modifier.clip(CircleShape).background(if (lit) color.outlineVariant else color.surfaceContainerHighest).padding(horizontal = 12.dp, vertical = 5.dp), style = type.labelMedium)
            if (!tv) RoundIcon(Icons.Rounded.MoreVert, "Opciones de ${p.name}") { options() }
        }
        Text((if (p.xtream) "Xtream Codes" else "Lista M3U") + if (m.wires.on(p.id)) ", por WireGuard" else "", color = color.secondary, style = type.bodyMedium)
        if (m.entering == p.id) Text(m.busy.orEmpty(), Modifier.padding(top = 4.dp), color.primary, style = type.bodySmall)
        if (p.updated > 0) Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
            val known = p.counted > 0; Stat(num(p.count), if (p.count == 1) "Canal" else "Canales"); Stat(if (known) num(p.movies) else "…", if (known && p.movies == 1) "Película" else "Películas"); Stat(if (known) num(p.shows) else "…", if (known && p.shows == 1) "Serie" else "Series")
        }
        if (m.updating && on) Text("Actualizando…", Modifier.padding(top = 4.dp), color.onSurfaceVariant, style = type.bodySmall)
        else if (p.updated > 0) Text("Actualizada el ${date(p.updated)} a las ${time(p.updated)}", Modifier.padding(top = 4.dp), color.onSurfaceVariant, style = type.bodySmall)
        if (i != null) Text((if (i.exp > 0) "Caduca el ${date(i.exp * 1000)}" else "Sin fecha de caducidad") + if (i.max > 0) " · ${i.act} de ${i.max} conexiones en uso" else "", Modifier.padding(top = 2.dp), color.onSurfaceVariant, style = type.bodySmall)
    }
}}
/** Resumen de `servidor/cuenta.py` (`p_privacidad`). El mismo texto que `F.PRIV` en `settings.js`. */
val LOG_NOTICE = "Para encontrar fallos, la app apunta en tu cuenta cómo funciona en este dispositivo: cuándo la abres, qué pantallas usas, cómo se conecta tu lista, qué contesta tu proveedor, cómo van los vídeos y qué falla.\n\nNo incluye nombres de canales ni de películas, ni tu usuario ni tu contraseña.\n\nLo puede ver quien administra VINIPTV y se borra a las 2 semanas. Se cambia en Ajustes › Acerca de."
val PRIVACY = "Sin cuenta, todo se queda en este dispositivo.\n\nCon cuenta, se guardan en el servidor tu correo, tus dispositivos, tus listas, tus perfiles, tus favoritos, tu progreso, tus equipos y avisos de fútbol y, si los pones, tus claves de API, tu PIN y el WireGuard de tus listas. También el registro, para encontrar fallos: cuándo abres la app y en qué dispositivo, qué pantallas usas, cómo se conecta tu lista, qué contesta tu proveedor, cómo van los vídeos y qué falla. No incluye nombres de canales ni de películas, usuarios ni contraseñas. Lo puede ver quien administra VINIPTV y se borra a las 2 semanas. Puedes desactivarlo en Ajustes › Acerca de. Todo viaja cifrado y, salvo tu correo y el nombre de tus dispositivos, se guarda cifrado.\n\nCon tus claves de API, a TMDB, OMDb y OpenSubtitles se les envía el título de lo que abres, nunca tu lista.\n\nSi activas Fútbol, los partidos se piden a ESPN. Solo recibe el día que miras, los equipos y jugadores que abres o sigues y lo que buscas, nunca tu lista. Las fotos de los jugadores se piden a Wikimedia.\n\nSi a los canales de España les falta programación, la app descarga una guía pública (EPG dobleM) de GitHub. No recibe nada de tu lista. Puedes desactivarlo en Ajustes.\n\nEn Android TV, lo que dejas a medias sale en la pantalla de inicio de la TV. Puedes quitarlo en Ajustes, Inicio.\n\nSin publicidad ni seguimiento. Puedes borrar tu cuenta cuando quieras.\n\nMás información en viniptv.macxado.wtf/privacidad"
