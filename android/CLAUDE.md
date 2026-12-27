# VINIPTV para Android

Kotlin + Jetpack Compose (Material 3 Expressive) + Media3. Una sola APK para móvil, tablet y Android TV; en una tele se abre la interfaz de mando (`m.tv`, forzable en Ajustes › Aspecto › Interfaz). Android 8 o posterior. Interfaz en español de España.

- `data/`: listas, guía, red y almacenamiento. Mismas reglas que `../app/js` (source, m3u, epg, store): si cambia una, revisa la otra.
- `data/Header.kt`, `data/Ink.kt` y `ui/Groups.kt`: calidad leída del archivo, logos aclarados y gestor de grupos. Mismas reglas que `../app/js/header.js`, `ink.js` y `F.grp`.
- El estado de la búsqueda y de la videoteca se crea en `Root`, por encima del reproductor: si baja de ahí, se pierde al volver de un canal.
- `data/Cast.kt` y `data/CastServer.kt`: transmitir a Chromecast, sin los servicios de Google (protocolo CASTV2 propio, receptor predeterminado `CC1AD845`). El receptor nunca habla con el proveedor: pide todo a un servidor local con una clave en la ruta que solo sirve direcciones registradas. Un MPEG-TS continuo se trocea en HLS (`Cutter`): solo salen paquetes de vídeo y audio completos, con las marcas de tiempo cosidas tras cada corte y el hueco de audio relleno (`Tone`); un fotograma a medias para la reproducción. En `Playback`, transmitir es otro motor con los mismos reintentos y copias. Al pausar un directo se suelta al proveedor, y lo que falle en el receptor no cuenta hasta que se reanuda.
- `data/Football.kt` y `ui/Football.kt`: zona de fútbol, común a Android y Windows; en Samsung, `../app/js/football.js` y `matches.js` con las mismas reglas: si cambia una, cambia la otra. Datos públicos de ESPN, sin clave: el marcador `all` no trae todas las competiciones y las que faltan (`apart`) se piden aparte; los días van con la hora de Nueva York. Se pregunta solo con la zona a la vista, cada minuto si algo se juega, y con un 403 o un 429 se espera. `Football.finder` casa cada partido con la guía (los dos equipos, la hora y que no sea un resumen) y lo comprueba `FootballDataTest`; las tarjetas llevan un degradado con los colores de los dos equipos (`kits`: siempre legible en blanco) y sus escudos enormes detrás, todas de la misma altura, haya canal o no (sin él, el contenido se centra), y van en `OnVideo`; los nombres que usan las guías van en `Fixture.ALSO`. Con la guía canal a canal solo se pide la de los canales de deportes. Los equipos de las pruebas y capturas son inventados (`DemoFoot`).
- `data/Club.kt` y `ui/Club.kt`: ficha de un club, desde la clasificación (`Page.Club`). Común a Android y Windows; en Samsung, `../app/js/club.js` (datos, también los de `History.kt`) y `sheets.js` (pantallas), con las mismas reglas: si cambia una, cambia la otra. Plantilla, estadísticas y calendario se piden con el año de la temporada (`Squad.year`): sin él, muchas ligas llegan vacías. La alineación va sin `lang`, que cambia las siglas de los puestos. Ni la clasificación ni el calendario traen los colores: salen de `teamsOf` y `dyed`. No se enseña el entrenador: ESPN mezcla los antiguos. La ficha del jugador es `Page.Star`. Sus fotos son de Wikimedia Commons (`Commons`): Wikidata relaciona el número de ESPN con el archivo, hay que citar autor y licencia, y sus servidores rechazan las imágenes sin un User-Agent propio (`App.kt`). Quien no tiene foto se queda sin ella, sin nada en su lugar. Toda su carrera (`data/History.kt`) se suma de lo que hay por competición, temporada y equipo: con una sola fase vale la consulta que trae todas las temporadas de una competición; con varias (la MLS) o un cambio de equipo a mitad, esa consulta solo da la última y se pide cada una. Si falla un trozo no se enseña nada. Se pide solo al abrir la pestaña. El buscador (`Page.Find`, `ui/Find.kt`) abre las fichas sin saber la liga (`loose`): la da `homeOf`. ESPN mezcla idiomas en los nombres de las competiciones: `COMP` los pasa al español. El valor de mercado no se copia: Transfermarkt no tiene API y restringe el acceso automático; `m.market` abre su buscador en el navegador y, en la TV, un QR (`Sheet.qr`).
- `data/Bell.kt` y `sys/Kick.kt`: avisos de partidos. Funcionan sin la lista ni el modelo (`App.bell`), con su propio archivo: `Bell` decide y `Ringer` pone la alarma exacta, el repaso de horarios cada 12 horas y el aviso. El receptor viene apagado en el manifiesto y solo se enciende si hay algo de lo que avisar. En la TV los avisos del sistema no se ven: con la app abierta lo dice ella (`m.kickoff`). En Windows el `Ringer` es un temporizador. Ajustes en `Part.FOOTBALL`; equipos y ligas en `ui/FootballSettings.kt`. Se guardan las ligas ocultas (`noComps`), no las elegidas, para que una nueva salga sola.
- `ui/ListMark.kt`: cambiar de lista desde el logo (`m.pickList()`), solo con dos listas o más. El nombre al lado (`listName`) viene desactivado. En la TV, dentro del menú; en tablet y Windows, arriba de la barra lateral. Mismo comportamiento que `app.lists` en Samsung.
- `data/Downloads.kt`, `ui/Downloads.kt` y `sys/DownloadService.kt`: películas y series sin conexión, en `datos/descargas`. Van de una en una; un `.parte` se retoma con `Range` y un HLS se une trozo a trozo. Si la cuenta admite una sola conexión, reproducir algo del proveedor la pausa (`hold`) y al terminar sigue. Cada una lleva su señal de parada (`Turn`): interrumpir el hilo no basta. El nombre del archivo no lleva nada de la cuenta. Las descargas no se sincronizan y se conservan aunque se quite la lista.
- `sys/CastService.kt`: mantiene la transmisión con la pantalla apagada y pone el aviso con los controles.
- `SteadyTs.kt`: reabre por debajo un directo MPEG-TS cortado y descarta lo que el servidor repite.
- **Este código es también el de Windows** (`../windows`). Lo que dependa de Android va en `sys/` (o en `App.kt`, `MainActivity.kt`, `Playback.kt`, `SteadyTs.kt`), nunca suelto en `ui/` o `data/`: allí no compilaría. Al terminar, compila las dos.
- `data/Update.kt`: actualización desde GitHub Releases. Android exige la misma firma y pide confirmación; la primera vez, también permiso para instalar.
- `Playback.kt`: ExoPlayer con direcciones alternativas, reintentos y otras copias del canal; mide los fps con las marcas de tiempo que entran al decodificador, no con lo que se pinta: un equipo lento se salta fotogramas y daría menos. Los textos siguen las reglas de `../CLAUDE.md`. `AppModel.kt`: estado y acciones. `ui/`: pantallas.
- `ChannelFace` (`ui/Parts.kt`): la tarjeta de canal en cuadrícula, la misma en móvil, tablet, TV, Windows y TV a la carta. Mismo diseño que `.ct` en Samsung.
- `ui/Tv*.kt`: interfaz de tele, en un lienzo fijo de 960 dp. `PairServer.kt` y `assets/movil.html`: alta desde el móvil por QR; `movil.html` es copia de `../app/service/page.html`, cámbialas a la vez.
- `data/Sync.kt`: perfiles y sincronización con la cuenta (`../servidor`). Mismas claves que `../app/js/sync.js`: si cambia una, cambia la otra.
- `ui/Tones.kt`, `ui/Theme.kt` y `ui/Glass.kt`: temas, modo claro y color. Mismas cuentas y valores que `../app/js/look.js`.
- `herramientas/`: imagen de Docker y `panel.py`, un proveedor inventado con vídeo de prueba.

## Comandos

- `./construir.sh :app:testDebugUnitTest`: pruebas de datos y capturas de cada pantalla en `app/build/capturas`.
- `./construir.sh :app:assembleRelease`: APK firmado en `app/build/outputs/apk/release`.
- `-Preceptor=máquina:8009` añade un receptor de pruebas a la lista de dispositivos. Nunca en una versión publicada.
- `SyncTest` solo se ejecuta con `CUENTA_PRUEBA=http://servidor,correo,contraseña` apuntando a un servidor de pruebas vacío. `-Pcuenta=http://…` cambia el servidor que usa la app.

## Límites

- **La firma no está en el repositorio** (que es público): vive en `~/viniptv-firma`. Si se pierde, no se podrá actualizar la app instalada sin borrarla.
- El identificador es `es.macxado.viniptv` (hasta la 1.0.1 fue `es.vini.viniptv`, que Android trata como otra app). No cambies `applicationId`, los nombres de `Store` ni los campos de `Model.kt` sin valor por defecto: se perderían las listas guardadas.
- Media3 va en la misma versión que `org.jellyfin.media3:media3-ffmpeg-decoder` (audio AC-3, E-AC-3, MP2, DTS por software; GPL-3.0).
- Material 3 se queda en 1.5.0-alpha18 mientras compileSdk sea 36: la 1.5.0 pide Android 37 y AGP 9.1.
- El registro de errores nunca muestra usuarios ni contraseñas (`Log.clean`).
- La versión es propia de Android: `versionName` en `app/build.gradle.kts`; `versionCode` se calcula de ella. Solo sube si cambia algo aquí.

## Diseño

Identidad de `../DESIGN.md`. De serie, Marfil oscuro: el latón marca «ahora», «en emisión» y el borde de la fila enfocada en la tele. Tema, modo (oscuro, claro, sistema) y color (el del tema, el del sistema o uno elegido) se resuelven en `paletteOf`; `PaletteTest` comprueba el contraste de todas las combinaciones.

- En Cristal, las tarjetas son translúcidas sobre `Modifier.page()` y lo que flota usa `Modifier.float()`, con desenfoque real (Haze) en Android 12 o posterior. Una pantalla completa nunca pinta `color.surface`: usa `page()`.
- Lo que va sobre el vídeo se envuelve en `OnVideo { }`, siempre oscuro. El vídeo a pantalla completa no se puede desenfocar: tinte denso.
- Los logos de canal van sin ficha. `ChannelLogo` elige la versión según `brand.light` (lo que hay detrás es claro). Al enfocar no cambia.
- **Menús de la tele** (`Rail`, `TvSheet`, grupos y listas): `pane()` e `InPane` para el panel, `glow()` para la elegida, `rememberFrost`/`FrostLayer` para el fondo. `Frost.kt` hace una foto pequeña de la pantalla con el vídeo y la desenfoca una vez: vale desde Android 8. Solo en los temas translúcidos; en los lisos, panel opaco y velo. El menú principal y los grupos comparten foto y panel (`TvMain`): al pasar de uno a otro solo cambian el tamaño y el contenido. No des a cada uno su fondo: entre medias se vería la pantalla nítida. El menú no espera a la foto: sale en el acto y el desenfoque, suave, aparece detrás. `brand.blur` es el ajuste «Desenfoque».
- La barra flotante del móvil dibuja los iconos dos veces, recortados por la marca (`cut`): no animes su color aparte o quedan ilegibles a medio cambio.
- Al arrastrar una fila no cambies su cadena de modificadores (`Groups.kt`, `Sorter`): se cortaría el gesto. Lo que Atrás deba cancelar primero va en `m.drop`.
- En la tele el foco de filas y tarjetas lo pinta `picked` (o `glow` en un menú) y el de los botones, `focusFill` con `Lit(solid = true)`. `TvSheet` ignora OK hasta que se suelta y se vuelve a pulsar: se abre con la tecla aún pulsada y al soltarla elegiría la primera opción. Las categorías de Películas y Series son un nodo de 1 dp con el foco (`LibKeys`, `LibState.menu`): también lo guarda mientras la lista carga y lo pasa al primer título (`jump`). Las funciones de `remote { }` llevan `@DontMemoize`: sin él el mando actúa con datos viejos.

- Onda solo en lo que está sonando (`PlayingWave`); el resto de medidores, lisos (`Meter`).
- Forma: lo activo se redondea del todo (píldora elegida). El botón de reproducir pasa de círculo a cuadrado redondeado.
- Movimiento con `MaterialTheme.motionScheme`; se respeta «Quitar animaciones».
- El filete de «ahora» nunca cruza un título: el texto se coloca a su derecha o el filete se parte.
- Toque mínimo de 48 dp.

## Logo, arranque y ventana flotante

- `ViniPtvLogo(LogoVariant.Icon | Wordmark | Full, height = …)`: único sitio donde se dibuja la marca. Se tiñe con el tema; no crear archivos por color.
- `values-v31/splash.xml` lo escribe la prueba `PaletteTest.arranque` a partir de `THEMES`. Si cambia un tema, la prueba falla una vez, lo actualiza y basta con repetir.
- El símbolo de `ic_splash.xml` mide 104 dp y va centrado: `Intro` lo recoge en ese punto exacto. Si cambia uno, cambia el otro.
- **Desplazamiento en la TV** (`TvScroll` en `ui/Tv.kt`): en una Android TV, Compose lleva lo enfocado a un tercio de la pantalla y corta las cabeceras. `TvScrolls` lo cambia por el nuestro: `TV_ALL` en todo, `TV_ROWS` en las carátulas y `TV_INFO` en la ficha. Las pruebas de la TV se declaran como TV (`FEATURE_LEANBACK`, en `TvBase`): sin eso no se ve el fallo.
- **Ajustes** va por apartados (`Part` en `AppModel.kt`). `SettingsMenu.kt` pone el menú: en el móvil, cada uno se abre en su página (`Page.Set`); desde 680 dp y en la TV, menú a la izquierda y contenido al lado. Las filas, en `SettingsPart` (`SettingsUi.kt`): un ajuste nuevo va en su apartado, nunca suelto.
- **Abrir al encender la TV** (`sys/Boot.kt`): el receptor de arranque viene apagado en el manifiesto y el ajuste lo enciende. Desde Android 10 necesita «Mostrar sobre otras apps»; sin él, el ajuste sale desactivado. Al salir del reposo no hay arranque y Android no avisa a una app cerrada.
- Al salir con un vídeo en marcha (Inicio o Atrás) pasa a la ventana flotante si se activa en Ajustes (viene desactivada; en Android TV, nunca). `videoAt` indica de dónde sale.
- Hueco superior: usar `topPadding()`, no `statusBarsPadding()`. Con la barra de estado oculta sigue respetando la cámara. Un diálogo nuevo necesita `QuietBar()` dentro, porque es otra ventana.
- En el móvil se cambia de sección deslizando (`HorizontalPager` en `Root`). Lo que se desplaza en horizontal dentro de una sección no la cambia al llegar a su tope (`Stay`), y el vídeo solo se dibuja en la sección elegida.
- En el móvil, «Cambiar la vista» va en la cabecera de cada sección; en Directo con un canal abierto, en el menú del canal. La búsqueda está en la barra inferior; con la pantalla de Inicio activada pasa a la cabecera (`LocalSeek`, `Page.Search`) y su sitio en la barra es para Inicio. Ajustes no sale nunca de la barra.
- **Inicio** (`ui/Home.kt`, `Tab.HOME`): desactivada de serie, por perfil. Cada fila sale solo si tiene algo y todo pasa por `src.free`/`goingHome()`: nada de grupos bloqueados ni fuera del perfil infantil. El destacado de la TV (`TvHero`) es un único componente para partido y película: si se cambia por otro, se pierde el foco y se abre el menú. Con datos móviles no descarga el catálogo para «Añadido hace poco».
- **Paneles** (`Sheet`): nunca texto suelto (lo pidió el usuario). Pocas acciones: botones (`deeds`). Menú de acciones: cuadrícula con `icon` en todas (`grid`, `TileGrid` en `ui/Tiles.kt`); si falta un icono, cae a la lista. Para elegir: lista con cada opción en su pieza. `art` pone un dibujo o un logo y `demo`, una muestra arriba que cambia al elegir sin cerrar el panel. Los dibujos son propios, con el logo de la app de fondo y los colores del tema (`Sample` en `ui/Samples.kt`; las vistas, `ViewArt`), nunca carátulas ni logos de la lista. Un interruptor que cambia algo a la vista usa `flip` y no `Toggle`: abre un panel con «Desactivado» y «Activado» dibujados.
- `sys/TvHome.kt`: «Continuar viendo» de la pantalla de inicio de Android TV. La ve cualquiera: ni perfiles infantiles, ni con PIN, ni grupos bloqueados aunque estén abiertos.
- En `AppModel`, los `launch` de `init` se ejecutan al momento: lo que lean tiene que estar declarado antes (por eso hay un segundo `init` al final).

## WireGuard por lista

- `tunel/` es el motor (Go, adaptado de VesperTV, GPL-3.0): programa aparte, en espacio de usuario, sin permiso de VPN. `tunel/construir.sh` crea `jniLibs/*/libviniptv_wg.so` (no está en git; `assembleRelease` falla si falta) y `tunel/construir.sh prueba`, lo que usa `WireTest`.
- `data/TunnelEngine.kt` lo abre con la primera conexión y lo cierra a los dos minutos sin uso; `data/Tunnel.kt` (`Wires`) guarda el archivo de cada lista. Todo lo de una lista pide su cliente con `net.via(id)` o `wires.client(id)`: lista, guía, imágenes, vídeo, descargas y Chromecast. **Si el túnel falla, nunca se sale por la conexión normal** (`WireDown`).
- En la cuenta va en `wg/<lista>` = `{n, t, off?}`, aparte de `lista/<lista>`, porque las versiones viejas reescriben la lista entera. Se aplica antes que las listas. El servidor lo borra al borrar la lista. El de un dispositivo («Ahora solo está en este dispositivo») manda sobre el de la cuenta.
- La clave privada no se registra ni se enseña: `Wire.toString` la oculta y la web solo dice el nombre del archivo.
- En la TV, `Page.Pair(lista, wire = true)` abre la página del QR solo para el archivo.
- Las reglas del archivo están tres veces: `WgFile`, `wire.read` (`app/js/wire.js`) y `wireguard()` en `servidor/cuenta.py`. Cambiar las tres.
- `WIRE_PRUEBA=/ruta/archivo.conf` ejecuta `WireTest.deVerdad` contra un servidor real. Ese archivo nunca entra en el proyecto.
