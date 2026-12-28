<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo-oscuro.svg">
    <img src="docs/logo-claro.svg" alt="VINIPTV" height="64">
  </picture>
</p>

<p align="center">Reproductor IPTV para televisores Samsung, Android, Android TV y Windows.<br>Una sola app en todas las pantallas, con las mismas listas, perfiles y progreso.</p>

<p align="center"><a href="https://viniptv.macxado.wtf/descargas"><b>Descargar la última versión</b></a></p>

<img src="docs/tv.webp" alt="Guía de canales en la TV, tema Cristal">

VINIPTV no incluye canales ni contenidos: reproduce la lista del proveedor de cada usuario. Las imágenes de esta página usan datos inventados.

| Plataforma | Requisitos | Archivo |
|---|---|---|
| TV Samsung | Tizen 3.0 (2017) o posterior | `VINIPTV-2.20.0.wgt` |
| Móvil, tablet y Android TV | Android 8 o posterior | `VINIPTV-Android-2.20.0.apk` |
| Ordenador | Windows 10 o posterior, 64 bits | `VINIPTV-2.20.0-windows.exe` |

## Características

### Listas y canales

- Listas Xtream Codes y M3U, tantas como se quiera, con guía XMLTV opcional.
- Alta desde el móvil con un código QR, sin escribir con el mando.
- Actualización automática de canales, películas, series y guía, desde cada hora hasta solo a mano.
- Cambio rápido de lista pulsando el logo, con su nombre al lado si se quiere.
- User-Agent general o distinto para cada lista.
- Grupos a medida: ocultar varios a la vez, cambiarles el nombre y ordenarlos, también los canales de cada uno. Se pueden mover varios a la vez.
- **WireGuard en cada lista:** con el archivo de tu proveedor de VPN, todo lo de esa lista va por el túnel y lo demás sigue por la conexión de siempre. En la web eliges en qué dispositivos se usa. En la TV, el archivo se envía desde el móvil.
- Favoritos, en el orden que se quiera, y canales recientes.
- Fecha de caducidad y conexiones en uso de cada lista Xtream.

### Inicio

- Pantalla opcional con lo que se dejó a medias, los canales favoritos y su programa, los partidos de hoy y lo último añadido a la lista. Se activa en Ajustes › Inicio.
- En Android TV, lo que se deja a medias sale también en la pantalla de inicio de la TV.

### Directo y guía

- Tres vistas: guía por horas, lista y cuadrícula con los logos en grande, con vista previa del canal.
- **TV a la carta:** si el proveedor guarda la emisión, una sección con los canales por categorías, en lista o en cuadrícula, y los programas de cada día con su horario. También el actual desde el principio. Al terminar uno, sigue el siguiente.
- Ficha de cada programa y aviso cuando empiece.
- Resolución y fotogramas por segundo a la vista.
- Logos de canal sin fondo, con las letras adaptadas al modo claro u oscuro para que siempre se lean.
- **Guía completada** para los canales de España: si a la lista le falta programación, sigue con siete días de la guía pública [EPG dobleM](https://github.com/davidmuma/EPG_dobleM). Se puede desactivar.
- Ajuste horario de la guía y reloj de 12 o 24 horas.

### Fútbol

- **Partidos del día**, cada uno en una tarjeta con los colores y los escudos de los dos equipos: marcador en directo, goles, próximos encuentros y en qué canal de la lista se ve, según la guía. Los canales de España salen los primeros, y se puede elegir en qué grupos buscar.
- Equipos que se siguen, siempre los primeros, ligas a elegir y clasificación de cada una, a un botón.
- **Ficha de cada club**, desde la clasificación o el buscador: próximo partido, últimos resultados, alineación sobre el campo, plantilla y estadísticas.
- **Ficha de cada jugador**: su temporada, sus últimos partidos y toda su carrera, por equipos, temporadas y competiciones. Con su foto, si está en Wikimedia Commons, y acceso a Transfermarkt.
- Avisos de cuándo empieza un partido, con la antelación que se quiera. En el móvil y la tablet, también con la app cerrada; en Windows y en la TV, con la app abierta.
- Viene desactivada: se activa en Ajustes › Fútbol. Los datos son de ESPN, que nunca recibe nada de la lista; las fotos, de Wikimedia Commons, con su autor y su licencia.

### Películas y series

- Ficha con sinopsis, reparto, tráiler y calidad: resolución, HDR, códec, audio y subtítulos.
- «Continuar viendo», episodios encadenados, sinopsis de cada episodio y marcas de visto para títulos, episodios y temporadas.
- Con claves propias y gratuitas de TMDB, OMDb y OpenSubtitles: imágenes, fotos del reparto, notas de IMDb y Rotten Tomatoes, «Top 10 de hoy», «Porque has visto…» y subtítulos de internet. Son opcionales.
- **Descargas** de películas, episodios y temporadas en Android y Windows, para verlas sin conexión. Se pausan, se retoman donde quedaron y se eliminan desde la app.
- Carátulas grandes, pequeñas o en lista. En la TV, las categorías se abren a la izquierda, como los grupos de Directo.
- Búsqueda en todo el catálogo o solo en canales, películas o series; también por voz en Android y con el teclado de la TV.

### Reproducción

- Reconexión automática y direcciones de reserva de cada lista.
- Emisión alternativa: si un canal falla, se busca el mismo en otra calidad o en otra lista.
- HLS o MPEG-TS, a elegir o automático, y búfer ajustable contra cortes.
- Idioma de audio y subtítulos preferidos, y tamaño de los subtítulos.
- Temporizador para parar la reproducción a una hora o al terminar.
- Ventana flotante en Android y Windows.
- En Android TV, la app puede abrirse sola al encender la TV.
- **Chromecast** desde el móvil, la tablet y el ordenador.

### Perfiles y cuenta

- Perfiles con sus propios favoritos, recientes, progreso, grupos, vistas y aspecto. Con foto, que se pone desde la web de la cuenta. Vienen desactivados: se activan en Ajustes.
- **Control parental:** un PIN para bloquear grupos, canales o los ajustes, y perfiles infantiles que solo ven los grupos elegidos.
- Cuenta opcional, en un servidor propio, para tener lo mismo en todos los dispositivos.
- Registro en tu cuenta de cómo va la app, para saber si falla la VPN, el proveedor o la app. La app avisa antes y se puede desactivar; se borra a las 2 semanas.

### Aspecto

- Ocho temas: Marfil, Monocromo, Grafito, Bosque, Cristal, Océano, Atardecer y Burdeos.
- Modo oscuro o claro y color a elegir; en Android 12 o posterior, también el del sistema.
- Desenfoque y animaciones que se pueden desactivar.

<img src="docs/tv-mas.webp" alt="Películas, reproductor, TV a la carta y modo claro en la TV">
<img src="docs/movil.webp" alt="Directo, ficha, películas y modo claro en el móvil">
<img src="docs/tablet.webp" alt="Directo en una tablet; en Windows la distribución es la misma">

## Qué ofrece cada plataforma

| | Samsung | Android | Android TV | Windows |
|---|:-:|:-:|:-:|:-:|
| Directo, guía, películas y series | ✓ | ✓ | ✓ | ✓ |
| Perfiles y sincronización | ✓ | ✓ | ✓ | ✓ |
| Control parental con PIN y perfil infantil | ✓ | ✓ | ✓ | ✓ |
| Datos de TMDB, notas y subtítulos de internet | ✓ | ✓ | ✓ | ✓ |
| Programas de días anteriores | ✓ | ✓ | ✓ | ✓ |
| WireGuard en cada lista | ✓ | ✓ | ✓ | ✓ |
| Enviar el registro a la cuenta | ✓ | ✓ | ✓ | ✓ |
| Pantalla de Inicio y temporizador | ✓ | ✓ | ✓ | ✓ |
| Fútbol: partidos del día y su canal | ✓ | ✓ | ✓ | ✓ |
| Fútbol: fichas de clubes y jugadores | ✓ | ✓ | ✓ | ✓ |
| Descargas para ver sin conexión | – | ✓ | ✓ | ✓ |
| Emisión alternativa y reconexión | ✓ | ✓ | ✓ | ✓ |
| Manejo | Mando | Táctil | Mando | Ratón y teclado |
| Alta con código QR | ✓ | – | ✓ | – |
| Búsqueda por voz | Teclado de la TV | ✓ | ✓ | – |
| Transmitir a Chromecast | – | ✓ | – | ✓ |
| Ventana flotante | – | ✓ | – | ✓ |
| Actualizaciones | Aviso | Desde la app | Desde la app | Desde la app |

## Chromecast

El botón de transmitir aparece en el reproductor y busca los Chromecast y las TV con Google Cast de la misma red. La reproducción sigue en la TV aunque se apague la pantalla del móvil, con pausa, avance, volumen y cambio de canal desde la app. También se puede volver al dispositivo en el mismo punto.

- El móvil o el ordenador hace de puente entre el proveedor y la TV: tiene que seguir encendido y en la misma red.
- El vídeo se envía sin convertir, así que depende de lo que admita cada receptor. Algunos no reproducen audio Dolby Digital, MP2 o DTS, ni canales en HEVC; la app lo indica.
- En Windows, el cortafuegos puede pedir permiso la primera vez: hay que permitir el acceso en redes privadas.
- AVI, FLV y WMV no se pueden transmitir.
- Durante la transmisión no se eligen subtítulos ni pista de audio.

Los fallos se pueden comunicar en [Issues](https://github.com/macxado/viniptv/issues).

## Instalación

### TV Samsung

El `.wgt` no va firmado: se instala con una herramienta que lo firme con un certificado propio, como [Apps2Samsung](https://github.com/Apps2Samsung/Apps2Samsung) o Tizen Studio. Apps2Samsung se instala en el móvil (también en un ordenador) e indica cada paso. Actualizar encima de la versión instalada conserva las listas; desinstalar las borra.

### Android y Android TV

Abrir el `.apk` y permitir instalar apps de ese origen. En Android TV, con la app [Downloader](https://play.google.com/store/apps/details?id=com.esaba.downloader) y el código `6146956`. El mismo archivo vale para móvil, tablet y Android TV, donde aparece la interfaz de mando.

Las versiones 1.0.x tenían otro identificador y Android las trata como otra app: para conservar las listas, conectar la anterior a una cuenta, instalar la nueva, iniciar sesión y desinstalar la antigua.

### Windows

Abrir el `.exe`. No pide permisos de administrador. No lleva firma de editor, así que la primera vez Windows avisa: **Más información** › **Ejecutar de todas formas**.

| Tecla | Acción | Tecla | Acción |
|---|---|---|---|
| `F` | Pantalla completa | `P` | Ventana flotante |
| `Espacio` | Pausar o reanudar | `C` | Transmitir |
| `M` | Silenciar | `Ctrl+F` | Buscar |
| `Esc` | Volver | Botón derecho | Opciones del canal o título |

## Cuenta y sincronización

`servidor/` es un servicio pequeño en Python, con Docker, que guarda listas, perfiles, favoritos, progreso y las preferencias de Fútbol. Solo se entra por invitación, con correo y contraseña o con Google. Los dispositivos se conectan con un código y nunca ven la contraseña. Listas, perfiles y progreso se guardan cifrados (AES-256); qué datos se usan y para qué se explica en `/privacidad`.

1. Crear la clave de cifrado y arrancar: ver `servidor/docker-compose.yml`. Necesita HTTPS por delante.
2. Invitar: `docker exec viniptv-cuenta python cuenta.py invitar correo@ejemplo.com --admin`.
3. Las apps llevan escrita la dirección del servidor: se cambia en `app/js/sync.js` (`F.CUENTA`) y, en Android y Windows, con `-Pcuenta=https://…`.

En disco, nombres y valores van cifrados (AES-256-GCM) con una clave que se guarda aparte. Quien administra el servidor puede descifrarlos: no es cifrado de extremo a extremo.

## Desarrollo

| Carpeta | Contenido |
|---|---|
| `app/` | App de Samsung, en JavaScript |
| `android/` | App de Android y Android TV, en Kotlin y Jetpack Compose |
| `windows/` | App de Windows: el mismo código de Android con Compose Multiplatform y mpv |
| `servidor/` | Cuentas y sincronización |
| `dev/` | Vista previa de la app de Samsung con datos inventados |

- `npm run dev`: vista previa en <http://localhost:5180/pantallas>. Necesita Node.
- `npm run build`: comprueba la compatibilidad con Chromium 47 y genera el `.wgt`. Necesita Python 3 y Node.
- `android/construir.sh :app:assembleRelease`: genera el `.apk`, con Docker.
- `windows/construir.sh instalador`: genera el `.exe` desde Linux, con Docker.
- Pruebas: `android/construir.sh :app:testDebugUnitTest`, `windows/construir.sh test` y `python servidor/prueba.py`.

El sistema visual está en `DESIGN.md` y las reglas de cada app, en su `CLAUDE.md`.

## Licencia

VINIPTV es software libre con licencia [GNU GPL versión 3](LICENSE). Copyright © 2026 macxado. Se distribuye sin ninguna garantía.

Incluye la tipografía Geist (SIL OFL 1.1, `app/fonts/OFL.txt`) y pako (MIT, `app/js/lib/pako-LICENSE.txt`). La app de Android usa AndroidX, Media3, OkHttp, Coil, Haze y ZXing (Apache 2.0) y el descodificador FFmpeg de Jellyfin para Media3 (GPL-3.0). Su túnel WireGuard está adaptado de [VesperTV](https://github.com/NoXqc/VesperTV) (GPL-3.0) y usa wireguard-go (MIT) y gVisor (Apache 2.0). En Samsung, el túnel es código propio (`app/service/wg.js`). WireGuard es una marca registrada de Jason A. Donenfeld. La de Windows usa además Compose Multiplatform, JNA y Gson (Apache 2.0), [mpv](https://mpv.io) y FFmpeg (GPL) y Java de Eclipse Temurin (GPL-2.0 con excepción Classpath).

Chromecast, Google Cast, Android y Android TV son marcas de Google LLC; Samsung y Tizen, de Samsung Electronics; Windows, de Microsoft. VINIPTV no tiene relación con ellas.
