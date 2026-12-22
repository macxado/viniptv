# VINIPTV

Reproductor IPTV para TV Samsung (Tizen 3.0 o posterior). App web empaquetada en `.wgt`. Responde y escribe la interfaz en español de España.

**Textos de la interfaz:** formales e impersonales, como un producto comercial; cortos y fáciles de entender. De usted si hace falta («Seleccione un canal»), nunca de tú. Una frase por ayuda, y solo si aporta algo. Términos fijos: TV, dispositivo, progreso, emisión alternativa, Predeterminado. Los mismos en todas las apps y en la web de la cuenta.

- `app/`: la app. Se empaqueta tal cual.
- `app/service/src.js` y `page.html`: servidor web de la TV y página del móvil (QR). El empaquetado los une en `service.js`.
- `android/`: la app nativa para móvil y tablet. Tiene sus propias reglas en `android/CLAUDE.md`; las de abajo son solo de la TV.
- `windows/`: la app de Windows. Comparte casi todo el código con la de Android; reglas en `windows/CLAUDE.md`.
- **Actualizaciones:** Android y Windows buscan la última versión en GitHub Releases, comprueban la suma y la instalan (`android/…/data/Update.kt`). Samsung solo puede avisar (`app/js/news.js`). Buscan los archivos por su final: `.apk`, `-windows.exe` y `.wgt`; no los cambies.
- **Chromecast:** solo Android (móvil y tablet) y Windows, en `android/…/data/Cast*.kt`. Samsung y Android TV ya son la TV.
- `README.md` es la ficha de GitHub y `docs/` sus imágenes, siempre con datos inventados (salen de `android/app/build/capturas`). Una función nueva se añade a la lista y a la tabla de plataformas.
- `servidor/`: cuentas y sincronización (Python y Docker). La copia en marcha está en `/var/lib/casaos/apps/viniptv-cuenta`: hay que copiar `cuenta.py` y hacer `docker compose up -d --build`. Pruebas: `python servidor/prueba.py`.
- `app/js/sync.js`: qué se sincroniza y con qué claves; mismas que `android/…/data/Sync.kt`.
- Ajustes por perfil: `PERF` (se sincronizan) y `OWN` (solo en ese aparato) en `store.js` y en `Sync.kt`. Comunes a todos: las listas y lo técnico (`HOUSE` y lo que no esté en ninguna de las dos). Un ajuste nuevo de gusto va en una de ellas.
- `app/js/look.js`: tema, modo y color. Recalcula los colores de `app.css` en una segunda hoja; mismas cuentas que `android/…/ui/Theme.kt`. En `app.css` escribe siempre los colores del modo oscuro. **La interfaz es igual en todos los temas:** la forma va en `.ui`, y en `.th-glass` solo colores. Los temas son la tabla `look.THEMES`, igual que `THEMES` en `Theme.kt`. `js/css.js` lo generan el empaquetado y la vista previa.
- `app/js/player.js` y `src.copies`/`src.bases` (`source.js`): reintentos, servidores de reserva y otras copias del canal. Misma lógica que `android/…/Playback.kt` y `Source.kt`. AVPlay no informa de los fps: `media.js` los mide con una segunda conexión. Si medir corta la imagen dos veces seguidas (`fpsHit`), durante un día se mide antes de abrir; nunca se deja de medir para siempre. Igual si el servidor rechaza esa segunda conexión (`learn`); si tampoco antes de abrir se consigue en dos canales, se deja una hora (`vain`). El motivo queda en el registro de errores.
- `app/js/header.js`: calidad de películas y series, de los datos del proveedor o del principio del archivo (MKV, MP4, AVI), y títulos sin «[4K]». `app/js/ink.js`: aclara las letras negras de los logos. Mismas cuentas que `android/…/data/Header.kt` e `Ink.kt`. La lectura (`media.peek`) solo se hace sin nada en marcha: muchos proveedores admiten una sola conexión.
- **Menús** (principal, grupos de la guía, listas del reproductor, opciones): panel redondeado centrado o flotante. Solo en los temas translúcidos llevan cristal, píldora de cristal y desenfoque de lo de detrás (`ui.soft` y `js/frost.js`: una copia pequeña de la pantalla, pintada y difuminada una vez, de la que solo se anima la opacidad; el filtro `blur()` a pantalla completa deja la TV parada un segundo); en los lisos, panel opaco y foco normal. En la guía, `s.under` pinta en esa copia lo que tapa al vídeo. Los grupos usan las medidas y el sitio del menú principal: tan altos como sus filas, seis como mucho (`groupMenu`, `fitTo`; `MENU_ROWS` en Android). Con ellos abiertos (`s.over`) se desenfoca siempre `s.body`, también al pasar al menú principal: cambiar de capa se ve como un salto. Entran dos capas, poco y muy desenfocada, en medio segundo. Se quita en Ajustes › Aspecto › Desenfoque (`blur`, clase `.blur` del `body`). Entran con `entra`/`sube`; al cerrar, `ui.bye` deja una copia que se desvanece sin bloquear el mando. Las animaciones, solo en `.full`; el desenfoque, solo en `.blur`.
- Grupos ocultos, renombrados y ordenados: `F.grp` en `source.js`, pantalla `groups` en `settings.js`; en Android, `Source.dress/shown` y `ui/Groups.kt`. Claves `h/`, `g/` y `go` al sincronizar. `go` (y `pins`) guarda solo el principio de la lista ordenada, hasta donde el resto coincide con el orden del proveedor (`grp.sort`, `Source.sort`): así cabe en una cuenta y los grupos nuevos aparecen solos.
- Logo: `ui.mark(variante, altura)` en `ui.js`, colores en `.lgo`; en Android, `ViniPtvLogo` (`ui/Logo.kt`). Mismos trazos en las dos, en `service/page.html` y en `servidor/cuenta.py`. Animación de entrada: `ui.intro` y `Intro`. El icono de la TV es un PNG (`icono-v3.png`): si cambia, cámbiale también el nombre, porque la TV guarda el anterior.
- Búsqueda por voz: Samsung no entrega a las apps el texto dictado (VoiceInteraction solo da órdenes fijas y Microphone, audio en bruto). El micrófono de la búsqueda abre el teclado de la TV, que sí dicta al mantener pulsado el del mando. En Android, `sys/Voice.kt` usa el reconocimiento del sistema, sin permiso de micrófono.
- `dev/`: vista previa con datos inventados. No va en el paquete.

## Comandos

- `npm run dev`: vista previa en http://localhost:5180/pantallas. Cada pantalla tiene su URL: `/?ver=guia`, `reproductor`, `peliculas`, `ficha`, `serie`, `ajustes`, `alta`, `qr`… Se mira a 1920x1080.
- `npm run build`: comprueba compatibilidad y genera el `.wgt`. Ejecútalo después de cada cambio: si falla, la TV también fallaría.

## Límites que no se pueden saltar

- **Chromium 47.** JavaScript ES5. CSS sin variables, grid, `gap`, `inset`, `clamp()`, `:is()` ni `aspect-ratio`. `backdrop-filter` solo dentro del `@supports` final.
- **Lienzo fijo de 1920x1080.** No hay móvil, ni ratón, ni hover. La excepción es `service/page.html`, que sí es una página móvil moderna.
- **Solo mando a distancia.** El foco lo gestiona el código con la clase `.sel`; tiene que verse desde el sofá. Texto mínimo de 24 px.
- **Lo que va sobre el vídeo o un logo es oscuro también en modo claro**: si añades un selector así, ponlo en `VIDEO` de `look.js`.
- **El vídeo va detrás de la página.** En la guía asoma por un hueco formado por las franjas `.mask` y las esquinas `.cnr` (ver `PY` en `js/tv.js`). Ninguna capa puede taparlo. El `<object>` de AVPlay queda siempre a pantalla completa: solo se mueve con `setDisplayRect`.
- **El vídeo no se puede desenfocar**, porque está en otro plano.
- **TVs lentas.** Evita sombras grandes, filtros y animaciones continuas. Solo `transform` y `opacity`.
- Las medidas de listas virtuales (`ui.VList`), filas y guía están en el JS: si cambias una altura en el CSS, cámbiala también allí.
- No cambies `package="FaroIptv01"`, las claves `faro.*` ni la base de datos `faro`: se perderían las listas guardadas.
- **La misma versión en todas las plataformas.** Al subirla, cambia `config.xml`, `js/util.js`, `package.json` y `versionName` en `android/app/build.gradle.kts`; `empaquetar.py` falla si no coinciden.
