# VINIPTV

Reproductor IPTV para televisores Samsung (Tizen 3.0 o posterior), pensado para usarse solo con el mando, y para móviles, tablets y Android TV (Android 8 o posterior), en `android/`.

No incluye canales ni contenidos: reproduce la lista de tu propio proveedor.

## Qué hace

- Listas Xtream Codes y M3U, con User-Agent general y por lista.
- Aguanta los fallos: servidores de reserva, reconexión sola, búfer contra cortes, formato HLS o MPEG-TS y cambio automático a otra copia del canal (otra calidad u otra lista).
- Fotogramas por segundo y resolución a la vista en el reproductor y en la guía.
- Vistas a elegir: guía por horas, lista o cuadrícula; carátulas grandes, pequeñas o lista.
- Frecuencia de actualización de canales, películas, series y guía, desde cada hora hasta solo a mano.
- Guía de TV con vista previa, grupos, favoritos, recientes y programas anteriores si el proveedor los ofrece.
- Películas y series, con ficha, calidad (4K, 1080p, HDR, códec, audio y subtítulos), tráiler, sinopsis de cada episodio y «Continuar viendo».
- Grupos del proveedor a su gusto: ocultar varios a la vez, cambiarles el nombre y ordenarlos (arrastrando en el móvil, con OK pulsado en la TV).
- Búsqueda en todo o solo en canales, películas o series, también por voz.
- Logos con letras negras aclarados automáticamente para que se lean.
- Alta de listas desde el móvil con un código QR.
- Perfiles, cada uno con sus favoritos, recientes, lo que tiene a medias, grupos, vistas, aspecto y preferencias de reproducción. Las listas son comunes.
- Cuenta opcional en tu propio servidor para tener lo mismo en la TV, el móvil y Android TV.
- Aspecto: ocho temas (Medianoche, Negro, Grafito, Bosque, Cristal, Océano, Atardecer y Burdeos), modo oscuro o claro, y color a elegir (en Android, también el del sistema).
- Reloj de 12 o 24 horas.
- En el móvil se cambia de sección deslizando, el vídeo sigue en una ventana flotante al salir de la app, y se puede ocultar la barra de estado.

## Instalar en la TV

Descarga el `.wgt` de la última versión en **Releases**. No va firmado, así que hay que instalarlo con una herramienta que lo firme con tu certificado, como Apps2Samsung, o con Tizen Studio.

Actualizar encima de la versión instalada conserva las listas. Desinstalar las borra.

## Instalar en Android

La misma `VINIPTV-Android-2.4.0.apk`, en **Releases**, vale para móvil, tablet y Android TV. Ábrela y permite instalar apps de ese origen. En una tele aparece la interfaz de mando.

Sin cuenta, las listas de cada aparato son independientes.

Desde la 2.3.0, el identificador es `es.macxado.viniptv`. Android trata las versiones 1.0.x como otra app: conecta la anterior a tu cuenta para conservar las listas, instala la nueva, entra con la misma cuenta y desinstala la anterior.

## Cuenta y sincronización

`servidor/` es un servicio pequeño en Python, con Docker, que guarda listas, perfiles, favoritos y progreso. Solo se entra por invitación, con correo y contraseña o con Google. Los aparatos se conectan con un código y nunca ven la contraseña.

1. Crea la clave de cifrado y arranca: ver `servidor/docker-compose.yml`. Necesita HTTPS por delante.
2. Invita: `docker exec viniptv-cuenta python cuenta.py invitar correo@ejemplo.com --admin`.
3. Las apps llevan escrita la dirección del servidor: cámbiala en `app/js/sync.js` (`F.CUENTA`) y en Android con `-Pcuenta=https://…`.

En disco, nombres y valores van cifrados (AES-256-GCM) con una clave que se guarda aparte. Quien administra el servidor puede descifrarlos: no es cifrado de extremo a extremo. Pruebas: `python servidor/prueba.py`.

## Desarrollo

- `npm run dev`: vista previa con datos inventados en <http://localhost:5180/pantallas>. Necesita Node.
- `npm run build`: comprueba la compatibilidad con Chromium 47 y genera el `.wgt`. Necesita Python 3 y Node.

`android/construir.sh :app:assembleRelease` compila la versión de Android con Docker; más detalles en `android/CLAUDE.md`.

`app/` es la app, `dev/` la vista previa y `DESIGN.md` el sistema visual.

## Licencia

VINIPTV es software libre con licencia [GNU GPL versión 3](LICENSE). Copyright © 2026 macxado. Se distribuye sin ninguna garantía.

## Licencias de terceros

Tipografía Geist (SIL OFL 1.1, `app/fonts/OFL.txt`) y pako (MIT, `app/js/lib/pako-LICENSE.txt`).

La app de Android usa AndroidX y Media3 (Apache 2.0), OkHttp, Coil, Haze y ZXing (Apache 2.0) y el descodificador FFmpeg de Jellyfin para Media3 (GPL-3.0).
