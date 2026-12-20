# VINIPTV · Sistema visual 2.0 «Bar de medianoche»

Modo: Operate. Se usa de noche, a 2–3 m, con la luz apagada. Oscuro, cálido y con muy poco color: el color lo ponen los logos, las carátulas y el vídeo.

## Paleta (no hay variables CSS: los valores van escritos)

| Papel | Valor |
|---|---|
| Fondo (laca) | `#0d0c0b` |
| Paneles que flotan | `#161412` con filete `#2a2622` |
| Realce sin foco, ficha de logo | `#1d1b18` |
| Filete entre filas / entre programas / contorno de botón | `#221f1c` / `#2a2622` / `#3a3530` |
| Texto principal y foco (marfil) | `#efe9df`, con `#12100e` encima |
| Texto en segundo plano / secundario / pasado | `#cfc8bc` / `#9c958a` / `#847e73` |
| Latón: solo «ahora» y «en emisión» | `#c8a46a`; sobre marfil `#8a6a35` |
| Error | `#e8a29a`; éxito (móvil) `#a9c79a` |

El latón no decora: si algo no es «ahora» o «lo que suena», no es latón.

## Tipografía

Geist 500 y 600, cortes fijos en `app/fonts` (Chromium 47 no lee fuentes variables). Títulos en 600 con interletra negativa. Cifras tabulares. Mínimo 24 px.

## Reglas

- **Sin cajas ni cristal.** Los programas, canales, episodios y ajustes se separan con filetes de 1 px. Solo el foco es un bloque.
- **El foco es siempre marfil lleno** con texto `#12100e`, radio 12. Sin escala salvo botones redondos y carátulas.
- **Botones:** contorno `#3a3530` de 1 px, radio 12; al enfocarse se llenan de marfil.
- **Firma:** el filete de latón de la hora actual. Sale de la etiqueta de la hora y asoma entre las filas de la guía; las celdas lo tapan para que no cruce los títulos.
- **Progreso:** barras de 2–4 px en latón sobre `#2a2622`.
- **Marca:** «V» marfil y un punto de latón (riel, icono). En bienvenida, «VINIPTV» espaciado y el mismo punto. No hay logotipo en imagen.
- **Radios:** 12 en controles y celdas, 16–20 en paneles, 28 en la vista previa.
- **Movimiento:** solo entradas cortas bajo `.full` (ajuste «Animaciones»). Nada continuo.
- **Ambiente:** la luz del logo o la carátula, con opacidad baja (0,22–0,4).

## Tema Cristal (Ajustes › Aspecto › Tema)

Segundo tema, al estilo de Apple TV. Se activa con la clase `th-glass` en `body` (`ui.fx`), y todas sus reglas van prefijadas con `.th-glass` en `app.css`; el desenfoque, solo en el `@supports` final.

- Negro `#000`; tarjetas `#1c1c1e`, programa en emisión `#2c2c2e`, pasado `#111113`.
- Texto `#fff`, `#d1d1d6`, `#a1a1a6`; pasado `#8e8e93`. Sin acento: lo activo es blanco.
- Cristal gris con brillo arriba en menú, paneles, diálogos y avisos.
- Foco: tarjeta blanca con texto negro; botones y carátulas se elevan (escala y sombra), sin marco.
- Menú: cápsula con iconos en círculos; abierto es un panel alto pegado arriba, con la «V.» en la esquina.
- Sin filetes: guía, listas y ajustes son tarjetas redondeadas (12–20).
- Las esquinas del hueco de la vista previa son clases `.cnr.k0`–`.k3`, para que cada tema les dé su color de fondo.
