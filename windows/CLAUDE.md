# VINIPTV para Windows

La misma app que en Android: `build.gradle.kts` compila `../android/app/src/main/java` (Compose Multiplatform) menos `sys/`, `App.kt`, `MainActivity.kt`, `Playback.kt` y `SteadyTs.kt`. Aquí solo está lo propio de Windows. Windows 10 o posterior, 64 bits.

- **Todo lo que dependa del sistema va en el paquete `sys`**, con los mismos nombres en los dos lados: `android/…/sys/` y `src/main/kotlin/`. Si añades algo a uno, añádelo al otro. Lo que solo cambie de medida o de texto se decide con `if (PC)` en el código común.
- `Mpv.kt`: puente con libmpv por JNA. mpv pinta cada fotograma en memoria y la app lo dibuja como una imagen, así que nada se superpone al vídeo. **Todo bloque de memoria que se pase a mpv debe seguir referenciado**: Java lo libera en cuanto nadie lo nombra y falla al azar (`PlaybackTest.arrancaSiempre`).
- `MpvPlayback.kt`: la clase `Playback`, con la misma interfaz y las mismas reglas que la de Android.
- `PlayerPc.kt`: reproductor con ratón y teclado, y hojas de opciones. `Main.kt`: ventanas, atajos, instancia única. `Win.kt`: barra de título, pantalla encendida.
- `SheetHost` (`PlayerPc.kt`): con un panel abierto el teclado no sale de él y ninguna opción está elegida de entrada, para que Intro no actúe en lo de detrás (`SheetTest`).
- `src/shim`: las pocas clases de Android que usa el código común.
- `src/main/resources/font`: Geist con un archivo por grosor, sacados de la variable de Android con fontTools (`wght=400…700`). Con la variable, Windows engordaba la letra a mano.
- Datos en `%LOCALAPPDATA%\VINIPTV`; programa en `%LOCALAPPDATA%\Programs\VINIPTV`, sin permisos de administrador.
- El User-Agent predeterminado no puede llevar la palabra «Windows»: hay proveedores cuyo cortafuegos responde 403.

## Comandos

- `./construir.sh test`: pruebas del reproductor con el mpv de Linux y vídeos hechos con ffmpeg.
- `CastTest`: transmisión de punta a punta con un receptor inventado; prueba también el código de Android (`data/Cast*.kt`).
- `./construir.sh instalador`: `build/VINIPTV-X.Y.Z-windows.exe`, desde Linux. Java y mpv se descargan con la suma fijada en `herramientas/instalador.sh`.
- `./construir.sh -Pnovedades=http://…/latest reunir`: servidor de versiones de prueba.
- La imagen de Docker trae Wine 11 para abrir el `.exe`. El Wine de Ubuntu (9.0) no vale: le faltan funciones de red.

## Límites

- El instalador no puede pasar de 100 MB: es el máximo por archivo al subirlo a GitHub.
- El nombre tiene que acabar en `-windows.exe`: es lo que busca la app para actualizarse. `/S /ABRIR` instala en silencio y la vuelve a abrir; no cambies esas opciones, las usan las versiones ya instaladas.
- No lleva firma de editor: la primera vez Windows avisa («Más información» › «Ejecutar de todas formas»).
- `duplicatesStrategy = FAIL` en `reunir` es a propósito: hay bibliotecas distintas con el mismo nombre de archivo.
