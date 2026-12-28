package es.macxado.viniptv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/** Datos de la cuenta Xtream. [off] es el desfase horario del servidor en segundos. */
@Immutable @Serializable
data class Account(val exp: Long = 0, val max: Int = 0, val act: Int = 0, val fm: List<String> = emptyList(), val off: Long = 0)

@Immutable @Serializable
data class Playlist(
    val id: String, val type: String, val name: String = "",
    val server: String = "", val user: String = "", val pass: String = "",
    val url: String = "", val epgUrl: String = "", val ua: String = "",
    val fmt: String = "", val okFmt: String = "", val alt: String = "", val okSrv: String = "", val info: Account? = null,
    val updated: Long = 0, val count: Int = 0,
    /** Películas y series, y de qué actualización es el recuento. */
    val movies: Int = 0, val shows: Int = 0, val counted: Long = 0,
) {
    val xtream get() = type == "xtream"
    /** Direcciones de reserva: otros servidores (Xtream) u otras direcciones de la lista (M3U). */
    val alts get() = alt.split(", ").filter { it.isNotEmpty() }
}

@Immutable @Serializable
data class Channel(
    val k: String, val n: String, val l: String = "", val g: String = "", val e: String = "", val num: Int = 0,
    val i: String = "", val u: String = "", val ua: String = "", val ck: String = "",
    /** Días de archivo; 0 si no hay. */
    val a: Int = 0, val ct: String = "", val cs: String = "",
)

@Immutable @Serializable
data class Group(val id: String, val n: String, val c: Int = 0, /** Nombre del proveedor, si se ha cambiado */ val o: String = "")

@Immutable @Serializable
data class Programme(val start: Long, val end: Long, val title: String, val desc: String = "")

@Serializable
data class LiveData(
    val chans: List<Channel>, val groups: List<Group>, val epg: List<String> = emptyList(),
    val movie: Boolean = false, val series: Boolean = false,
    val mc: List<Group> = emptyList(), val sc: List<Group> = emptyList(), val t: Long = 0,
    /** Desde cuándo son estos canales y grupos: una actualización que trae lo mismo no la cambia. */ val rev: Long = 0,
) { val since get() = if (rev > 0) rev else t
    fun same(o: LiveData) = chans == o.chans && groups == o.groups && epg == o.epg }

@Immutable @Serializable
data class RawEpisode(val s: Int, val e: Int, val n: String, val u: String)

@Immutable @Serializable
data class VodItem(
    val id: String, val n: String, val i: String = "", val l: String = "", val r: Float = 0f, val x: String = "", val y: String = "",
    val u: String = "", val ua: String = "", val ck: String = "", val eps: List<RawEpisode> = emptyList(), val g: String = "",
    /** Cuándo lo añadió el proveedor, en segundos; 0 si no lo dice. */
    val ad: Long = 0,
)

@Immutable
data class Episode(val id: String, val s: Int, val e: Int, val n: String, val u: String, val plot: String = "", val l: String = "", val dur: Long = 0, val ua: String = "", val tech: Tech? = null)

@Immutable
data class Season(val s: Int, val eps: List<Episode>) { val n get() = if (s > 0) "Temporada $s" else "Especiales" }

@Immutable
data class Detail(
    val plot: String = "", val genre: String = "", val cast: String = "", val dir: String = "", val y: String = "", val dur: Long = 0,
    val backdrop: String = "", val l: String = "", val x: String = "", val r: Float = 0f, val seasons: List<Season> = emptyList(), val tech: Tech? = null,
    /** Identificador del tráiler en YouTube y el de la ficha en TMDB. */
    val yt: String = "", val tmdb: String = "",
)

const val MOVIE = "movie"
const val SERIES = "series"
const val LIVE = "live"

@Immutable @Serializable
data class Fav(val kind: String, val it: VodItem)

@Immutable @Serializable
data class Progress(
    val t: Long, val d: Long, val at: Long, val done: Boolean = false, val kind: String = MOVIE, val it: VodItem,
    val s: Int = 0, val e: Int = 0,
)

@Immutable @Serializable
data class UserData(
    val fav: List<String> = emptyList(), val recent: List<String> = emptyList(), val vfav: List<Fav> = emptyList(),
    val prog: Map<String, Progress> = emptyMap(), val hidden: Set<String> = emptySet(),
    /** Grupos con otro nombre y grupos fijados arriba, en orden. Mismas claves que [hidden]: la del canal tal cual; las demás, «movie/…» y «series/…». */
    val names: Map<String, String> = emptyMap(), val pins: List<String> = emptyList(),
    /** Orden de los canales de cada grupo, el principio, como en [pins]. Y los grupos en los que se buscan primero los partidos; vacío, los de España. */
    val order: Map<String, List<String>> = emptyMap(), val foot: Set<String> = emptySet(),
)

/** Quién ve la tele. [c] es el tono de su círculo. */
@Immutable @Serializable
data class Profile(val id: String, val n: String, val c: Int = 0)

@Immutable @Serializable
data class Settings(
    val playlists: List<Playlist> = emptyList(), val active: String = "",
    val ua: String = "", val fmt: String = "auto", val buffer: Int = 0, val resumeLast: Boolean = true, val autoNext: Boolean = true,
    val seekStep: Int = 10, val aspect: String = "fit", val audioLang: String = "", val pip: Boolean = false,
    /** Ocultar la barra de estado del móvil. De cada perfil, sin sincronizar. */
    val noBar: Boolean = false,
    /** El nombre de la lista en uso junto al logo. De cada perfil, sin sincronizar. */
    val listName: Boolean = false,
    /** Pantalla de Inicio; [noScore]: en ella no se dice cómo van los partidos. De cada perfil, sin sincronizar. */
    val home: Boolean = false, val noScore: Boolean = false,
    /** Tamaño de los subtítulos, en tanto por ciento; 0, el del sistema. [finds]: lo último que se ha buscado, una por línea. De cada perfil, sin sincronizar. */
    val subSize: Int = 0, val finds: String = "",
    /** Lo que se deja a medias, también en la pantalla de inicio de Android TV. De este dispositivo. */
    val tvHome: Boolean = true,
    /** Zona de fútbol: si se enseña y los equipos que se siguen, separados por comas. De cada perfil, sincronizado. */
    val football: Boolean = false, val teams: String = "",
    /** Ligas que no se enseñan, separadas por comas: así una nueva aparece sola. [kick]: avisar de los partidos de mis equipos; [kickMin], minutos antes. */
    val noComps: String = "", val kick: Boolean = false, val kickMin: Int = 0,
    /** Aspecto: tema (night, glass), modo (dark, light, auto) y color ("" el del tema, "system" o #rrggbb). [seed] es el color del sistema del móvil, para las teles. */
    val theme: String = "night", val mode: String = "dark", val tint: String = "", val seed: String = "", val sysSeen: String = "", val motion: String = "auto", val blur: Boolean = true,
    val epgSource: String = "api", val epgOffset: Int = 0, val epgDays: Int = 1, val refreshHours: Int = 24, val epgHours: Int = 12, val epgFill: Boolean = true, val backup: String = "all", val h12: Boolean = false,
    val lastCh: Map<String, String> = emptyMap(), val timeline: Boolean = false,
    /** Vistas, de cada perfil en cada aparato. Canales: guide, list, grid; vacío, la habitual del dispositivo. Videoteca: posters, small, list. */
    val vch: String = "", /* vacía: como en directo */ val vca: String = "", val vvod: String = "posters",
    /** Interfaz de tele: auto, on u off. */
    val tv: String = "auto",
    /** Avisar de versiones nuevas. [upSeen] y [upAt]: la última que se dejó para más tarde y cuándo. De este dispositivo. */
    val autoUp: Boolean = true, val upSeen: String = "", val upAt: Long = 0,
    /** Descargar solo con redes sin límite de datos. De este dispositivo. */
    val dlWifi: Boolean = true,
    /** Los ajustes del perfil abierto van arriba; los de los demás, en [perf]. */
    val pid: String = "p1", val profs: List<Profile> = listOf(Profile("p1", "Principal")), val perf: Map<String, Map<String, JsonPrimitive>> = emptyMap(), val askWho: Boolean = true,
    /** Perfiles: desactivados mientras no se pida. Sin ellos, este dispositivo no pregunta quién está viendo ni deja cambiar. Vacío, sin decidir (hasta la 2.10.0): lo resuelve [settled]. De este dispositivo. */
    val useProfs: Boolean? = null,
    /** Claves propias de TMDB, OMDb y OpenSubtitles (`data/Extra.kt`). De toda la casa. */
    val tmdb: String = "", val omdb: String = "", val osub: String = "",
    /** Control parental (`data/Parental.kt`). [pin] y [pinWord], solo su huella. [pinFor]: minutos sin volver a pedirlo; 0, se pide siempre; -1, hasta cerrar la app. [pinSet]: también para entrar en Ajustes. */
    val pin: String = "", val pinWord: String = "", val pinFor: Int = 0, val pinSet: Boolean = false,
    /** Enviar el registro a la cuenta. De toda la casa y encendido de serie. */
    val sendLog: Boolean = true,
    /** En este dispositivo ya se ha avisado. Antes no sale nada. [logAsk]: hay que avisar, solo al conectar la cuenta. [logTold]: el nombre que tuvo [logSaid] hasta la 2.17.3 (lo pasa [settled]). */
    val logSaid: Boolean = false, val logAsk: Boolean = false, val logTold: Boolean = false,
    /** Fallos seguidos y cuándo fue el último. De este dispositivo. */
    val pinBad: Int = 0, val pinAt: Long = 0,
    /** Perfiles infantiles, perfiles que piden el PIN para entrar, grupos permitidos en los infantiles («perfil/lista») y bloqueos de cada lista («g/…» y «c/…»). Mismas claves de grupo que [UserData.hidden]. */
    val kids: Set<String> = emptySet(), val shut: Set<String> = emptySet(), val allow: Map<String, Set<String>> = emptyMap(), val locks: Map<String, Set<String>> = emptyMap(),
)
