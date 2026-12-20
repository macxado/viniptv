# VINIPTV

Reproductor IPTV para televisores Samsung (Tizen 3.0 o posterior), pensado para usarse solo con el mando.

No incluye canales ni contenidos: reproduce la lista de tu propio proveedor.

## Qué hace

- Listas Xtream Codes y M3U, con User-Agent personalizado.
- Guía de TV con vista previa, grupos, favoritos, recientes y programas anteriores si el proveedor los ofrece.
- Películas y series, con ficha y «Continuar viendo».
- Alta de listas desde el móvil con un código QR.
- Dos temas: Medianoche y Cristal.

## Instalar en la TV

Descarga el `.wgt` de la última versión en **Releases**. No va firmado, así que hay que instalarlo con una herramienta que lo firme con tu certificado, como Apps2Samsung, o con Tizen Studio.

Actualizar encima de la versión instalada conserva las listas. Desinstalar las borra.

## Desarrollo

- `npm run dev`: vista previa con datos inventados en <http://localhost:5180/pantallas>. Necesita Node.
- `npm run build`: comprueba la compatibilidad con Chromium 47 y genera el `.wgt`. Necesita Python 3 y Node.

`app/` es la app, `dev/` la vista previa y `DESIGN.md` el sistema visual.

## Licencias de terceros

Tipografía Geist (SIL OFL 1.1, `app/fonts/OFL.txt`) y pako (MIT, `app/js/lib/pako-LICENSE.txt`).
