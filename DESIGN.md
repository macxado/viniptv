# VINIPTV · Sistema visual 2.0 «Bar de medianoche»

Modo: Operate. Se usa de noche, a 2–3 m, con la luz apagada. Oscuro, cálido y con muy poco color: el color lo ponen los logos, las carátulas y el vídeo.

## Paleta (no hay variables CSS: los valores van escritos)

| Papel | Valor |
|---|---|
| Fondo (laca) | `#0d0c0b` |
| Paneles que flotan | `#161412` con filete `#2a2622` |
| Realce sin foco | `#1d1b18` |
| Filete entre filas / entre programas / contorno de botón | `#221f1c` / `#2a2622` / `#3a3530` |
| Texto principal y foco de los botones (marfil) | `#efe9df`, con `#12100e` encima |
| Texto en segundo plano / secundario / pasado | `#cfc8bc` / `#9c958a` / `#847e73` |
| Latón: «ahora», «en emisión» y borde de la fila enfocada | `#c8a46a`; sobre marfil `#8a6a35` |
| Error | `#e8a29a`; éxito (móvil) `#a9c79a` |

El latón no decora: si algo no es «ahora» o «lo que suena», no es latón.

## Temas, modo y color

De serie: Marfil, oscuro y el color de arriba. Todo lo demás se calcula a partir de esa paleta (`app/js/look.js` en la TV, `ui/Theme.kt` en Android), con los mismos valores en las dos.

- **La forma es la misma en todos los temas.** Un tema solo cambia colores, transparencias y brillos; nunca medidas, radios, posiciones ni qué piezas hay.
- **Tema.** Ocho, definidos en `look.THEMES` (`look.js`) y `THEMES` (`Theme.kt`), con los mismos valores. Lisos: Marfil, Monocromo, Grafito y Bosque. Translúcidos: Cristal, Océano, Atardecer y Burdeos (tarjetas de luz sobre brillos suaves, cantos con luz y desenfoque en lo que flota). Para añadir uno basta una fila en cada tabla; `PaletteTest` comprueba el contraste.
- Cada tema tiene su color de «ahora». En Monocromo y Cristal es el del foco.
- **Modo.** Oscuro, claro o automático: en Android sigue al sistema; en la TV, claro de 8 a 20 h. Lo que va sobre el vídeo es siempre oscuro. Los logos van sin ficha y adaptan sus letras al fondo.
- **Color.** El del tema, el del sistema (el móvil lo envía a la TV con la cuenta) o uno elegido por tono. Solo tiñe fondo, foco y «ahora», con poca saturación.
- El nombre de un tema tiene que servir también en modo claro: nada de «Negro» o «Medianoche».

## Tipografía

Geist 500 y 600, cortes fijos en `app/fonts` (Chromium 47 no lee fuentes variables). Títulos en 600 con interletra negativa. Cifras tabulares. Mínimo 24 px.

## Reglas

- **Todo son tarjetas redondeadas**, sin filetes: programas, canales, episodios y ajustes. La que está en emisión es un tono más clara; la pasada, más oscura.
- **El foco de filas y tarjetas** es el color del tema, apagado (`P.fill`, `Brand.fill`), con un filete vivo de 3 px (2 dp) del color de «ahora». El texto y los logos no cambian de color. **Los botones** se llenan del color más claro (o más oscuro, en claro) y se elevan; la carátula lleva un anillo.
- **Mantener pulsado OK** se anuncia en cada pantalla donde sirve: tecla «OK» y «Mantén pulsado para…» (`ui.tip`, `HoldHint`).
- **Lo que flota:** menú de la TV (cápsula con iconos en círculos; abierto, panel alto), barra inferior del móvil, paneles, diálogos y avisos. Siempre separado de los bordes.
- **Hora actual:** la etiqueta de la hora y la barra de progreso de cada programa.
- **Progreso:** barras de 2–4 px en latón sobre `#2a2622`.
- **Marca:** símbolo Play con una «V» calada y el nombre VINIPTV, en trazos (no hay imágenes). El símbolo lleva el color de «ahora» del tema, o el principal si se elige un color; el nombre, el del texto. Tres variantes: completo (bienvenida, cabeceras, carga, menú abierto), símbolo (menú cerrado, perfiles, icono) y nombre (Ajustes). Sin fondo, marco, sombra ni degradado; no se deforma ni se separan sus piezas.
- **Entrada:** el símbolo aparece en el centro, se aparta y el nombre sale de detrás. Menos de 2 s, una vez por arranque; la app carga mientras tanto y cualquier tecla o toque la salta.
- **Radios:** 14–16 en controles y celdas, 20–24 en grupos de ajustes, 28 en la vista previa y avisos, 36–44 en lo que flota.
- **Movimiento:** solo entradas cortas bajo `.full` (ajuste «Animaciones»). Nada continuo.
- **Ambiente:** la luz del logo o la carátula, con opacidad baja (0,22–0,4).

## Vistas y perfiles

- **Canales:** guía por horas, lista (6 filas) o cuadrícula (5 × 3 en la TV). En cuadrícula, igual en todas las apps: el logo manda, grande y centrado; debajo, nombre y programa centrados, y el progreso al pie. Las marcas (favorito, TV a la carta, sonando) van en las esquinas. Sin número de canal. **Películas y series:** carátulas, carátulas pequeñas o lista. Son de cada dispositivo: no se sincronizan.
- **«¿Quién está viendo?»:** un panel centrado con tarjetas verticales (216 × 276, radio 28). Cada una lleva su tono de `TINTS`, más vivo arriba y casi apagado abajo, o su foto, que la llena entera. El foco es un anillo separado 7 px de la tarjeta, una excepción al bloque relleno. Con más de cinco perfiles, dos filas más pequeñas.
- **Datos técnicos:** resolución y fps siempre juntos («1080p • 50 fps»). Si no se saben, se dice («midiendo fps…», «fps sin medir»). Si se ve una emisión alternativa, va delante.

## Cómo está en el CSS de la TV

- Bloque «Forma»: reglas `.ui …`, comunes a todos los temas, y debajo los colores de Marfil para esas piezas.
- Bloque de los translúcidos: reglas `.th-glass …`, solo colores. El desenfoque, en el `@supports` final.
- `look.js` recalcula todos los colores para el tema, el modo y el color elegidos.
