# VINIPTV

Reproductor IPTV para TV Samsung (Tizen 3.0 o posterior). App web empaquetada en `.wgt`. Responde y escribe la interfaz en español de España.

- `app/`: la app. Se empaqueta tal cual.
- `app/service/src.js` y `page.html`: servidor web de la TV y página del móvil (QR). El empaquetado los une en `service.js`.
- `dev/`: vista previa con datos inventados. No va en el paquete.

## Comandos

- `npm run dev`: vista previa en http://localhost:5180/pantallas. Cada pantalla tiene su URL: `/?ver=guia`, `reproductor`, `peliculas`, `ficha`, `serie`, `ajustes`, `alta`, `qr`… Se mira a 1920x1080.
- `npm run build`: comprueba compatibilidad y genera el `.wgt`. Ejecútalo después de cada cambio: si falla, la TV también fallaría.

## Límites que no se pueden saltar

- **Chromium 47.** JavaScript ES5. CSS sin variables, grid, `gap`, `inset`, `clamp()`, `:is()` ni `aspect-ratio`. `backdrop-filter` solo dentro del `@supports` final.
- **Lienzo fijo de 1920x1080.** No hay móvil, ni ratón, ni hover. La excepción es `service/page.html`, que sí es una página móvil moderna.
- **Solo mando a distancia.** El foco lo gestiona el código con la clase `.sel`; tiene que verse desde el sofá. Texto mínimo de 24 px.
- **El vídeo va detrás de la página.** En la guía asoma por un hueco formado por las franjas `.mask` y las esquinas `.cnr` (ver `PY` en `js/tv.js`). Ninguna capa puede taparlo. El `<object>` de AVPlay queda siempre a pantalla completa: solo se mueve con `setDisplayRect`.
- **El vídeo no se puede desenfocar**, porque está en otro plano.
- **TVs lentas.** Evita sombras grandes, filtros y animaciones continuas. Solo `transform` y `opacity`.
- Las medidas de listas virtuales (`ui.VList`), filas y guía están en el JS: si cambias una altura en el CSS, cámbiala también allí.
- No cambies `package="FaroIptv01"`, las claves `faro.*` ni la base de datos `faro`: se perderían las listas guardadas.
- Al subir de versión, cambia `config.xml`, `js/util.js` y `package.json`.
