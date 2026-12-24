# VINIPTV para Windows

La misma app que en Android: `build.gradle.kts` compila `../android/app/src/main/java` (Compose Multiplatform) menos `sys/`, `App.kt`, `MainActivity.kt`, `Playback.kt` y `SteadyTs.kt`. Aquí solo está lo propio de Windows. Windows 10 o posterior, 64 bits.

- **Todo lo que dependa del sistema va en el paquete `sys`**, con los mismos nombres en los dos lados: `android/…/sys/` y `src/main/kotlin/`. Si añades algo a uno, añádelo al otro. Lo que solo cambie de medida o de texto se decide con `if (PC)` en el código común.
- `Mpv.kt`: puente con libmpv por JNA. mpv pinta cada fotograma en memoria y la app lo dibuja como una imagen, así que nada se superpone al vídeo. **Todo bloque de memoria que se pase a mpv debe seguir referenciado**: Java lo libera en cuanto nadie lo nombra y falla al azar (`PlaybackTest.arrancaSiempre`).
- **Cada fotograma se copia a su propia memoria** (`Mpv.image`): `Image.makeFromPixmap` no copia y la pantalla podía leer memoria ya soltada al cambiar de tamaño (`PlaybackTest.fotogramaPropio`).
- `MpvPlayback.kt`: la clase `Playback`, con la misma interfaz y las mismas reglas que la de Android. mpv solo avisa del tamaño del vídeo si cambia: entre dos canales iguales puede callar, y sin tamaño no se pinta nada. Por eso `measure` se lo pregunta (`PlaybackTest.mismoTamano`).
- `PlayerPc.kt`: reproductor con ratón y teclado, y hojas de opciones. `Main.kt`: ventanas, atajos, instancia única. `Win.kt`: barra de título, pantalla encendida.
- **Pantalla completa:** `Win.full` quita el marco y da a la ventana el tamaño de la pantalla. No uses `WindowPlacement.Fullscreen` en Windows: la de Java es exclusiva, se minimiza al pulsar en otra pantalla y, si se oculta, la ventana queda muerta. Antes de entrar deja de estar maximizada: si no, la segunda vez Windows no cambia el tamaño y Java no vuelve a medir el dibujo (barras blancas). `Win.settle` repite el tamaño anterior al salir y `Win.paint` pide otro dibujado: con la imagen quieta, Windows puede borrar el fondo después de pintar. No uses `repaint()` de Java: pinta el fondo encima.
- **Ventana flotante** (`MiniWindow`): solo a mano. `Win.Grab` la mueve en píxeles reales. `Win.fit` vigila que el dibujo llene la ventana: entre pantallas con distinta escala, Java no lo ajusta (JDK-8296633). Al volver, el foco va al componente que lo tenía; dárselo a la ventana deja el teclado sin efecto.
- **Tamaño de la interfaz:** `MainWindow` aumenta la densidad según la ventana (`grow`). No hay medidas distintas por pantalla: se reparte con el ancho disponible (`BoxWithConstraints`), y Ajustes lleva el menú de apartados a la izquierda desde 680 dp (`SPLIT` en `SettingsMenu.kt`); por debajo, cada apartado es una página.
- **Distribución:** con 860 dp o más (`SIDE`), categorías a la izquierda siempre visibles (`SideGroups`) en Directo, Películas y Series; por debajo, píldoras. La ficha (`desk` en `Library.kt`) va centrada sobre la imagen a ventana completa. Mírala a 3440 × 1440.
- `RollHost` (`Sys.kt`): botón «Volver arriba» de la última lista que se ha movido, entre las que llevan `Modifier.bar`.
- Haze no se usa aquí (`float`, `behind`): la 1.7.2 no va con Compose 1.13 y cierra la app.
- `SheetHost` (`PlayerPc.kt`): con un panel abierto el teclado no sale de él y ninguna opción está elegida de entrada, para que Intro no actúe en lo de detrás (`SheetTest`).
- `Ringer` (`Sys.kt`): avisos de partidos con la app abierta. Con la ventana delante lo dice ella; si no, sale un aviso de Windows que abre el partido. `FootballTest` usa los partidos inventados de Android (`DemoNet.kt`).
- `src/shim`: las pocas clases de Android que usa el código común.
- `src/main/resources/font`: Geist con un archivo por grosor, sacados de la variable de Android con fontTools (`wght=400…700`). Con la variable, Windows engordaba la letra a mano.
- Datos en `%LOCALAPPDATA%\VINIPTV`; programa en `%LOCALAPPDATA%\Programs\VINIPTV`, sin permisos de administrador.
- El User-Agent predeterminado no puede llevar la palabra «Windows»: hay proveedores cuyo cortafuegos responde 403.

## Comandos

- `./construir.sh test`: pruebas del reproductor con el mpv de Linux y vídeos hechos con ffmpeg.
- `CastTest`: transmisión de punta a punta con un receptor inventado; prueba también el código de Android (`data/Cast*.kt`).
- `./construir.sh instalador`: `build/VINIPTV-X.Y.Z-windows.exe`, desde Linux. Java y mpv se descargan con la suma fijada en `herramientas/instalador.sh`.
- `./construir.sh -Pnovedades=http://… reunir`: servidor de versiones de prueba (una lista, como la de GitHub).
- La versión es propia de Windows: `appVersion` en `build.gradle.kts`.
- La imagen de Docker trae Wine 11 para abrir el `.exe`. El Wine de Ubuntu (9.0) no vale: le faltan funciones de red.

## Límites

- El instalador no puede pasar de 100 MB: es el máximo por archivo al subirlo a GitHub.
- El nombre tiene que acabar en `-windows.exe`: es lo que busca la app para actualizarse. `/S /ABRIR` instala en silencio y la vuelve a abrir; no cambies esas opciones, las usan las versiones ya instaladas.
- No lleva firma de editor: la primera vez Windows avisa («Más información» › «Ejecutar de todas formas»).
- `duplicatesStrategy = FAIL` en `reunir` es a propósito: hay bibliotecas distintas con el mismo nombre de archivo.
