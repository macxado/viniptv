# Design

Modo: Operate. Una herramienta para elegir qué ver; el contenido pone el color.

## Color

| Papel | Valor |
|---|---|
| Tinta, fondo | `#08060d` |
| Superficies | `#171322`, `#1b1728`, `#2c2543` (en emisión) |
| Nieve, texto y foco | `#f7f5fb`, con `#120e1c` encima |
| Bruma, texto secundario | `#b3abc6`, `#cfc8de` |
| Violeta, en emisión y selección | `#9a6bff`, `#7445dc` |
| Lila, violeta en texto | `#cdb5ff` |
| Error | `#ffb4ab` |

El logo del canal o la carátula tiñen el fondo con poca intensidad (`ui.Ambient`).

## Tipografía

Figtree 500, 600 y 700 (archivos en `app/fonts`). Título de pantalla, siempre 46 px; ficha, 62 px; cuerpo de 27 a 31, secundario de 24 a 26. Cifras tabulares.

## Reglas

- Cristal solo en lo que flota: menú, botones, diálogos, avisos y paneles sobre el vídeo. Guía, listas y ajustes son planos.
- El foco es siempre un bloque claro con texto oscuro.
- Cristal denso: lo de debajo da color, pero nunca se lee a través.
- Los títulos de programa y de canal usan dos líneas antes de cortarse (`.two`).
- En emisión: nombre en lila y triángulo en lugar del número. Favorito: estrella en la esquina del logo o de la carátula. Ningún estado depende solo del color.
- Las listas largas dicen dónde estás: «3 de 240».
- Datos sueltos separados con « • »; coma solo dentro de un mismo dato («Drama, Misterio»). Decimales con coma.
- Márgenes: nada que se lea o se enfoque a menos de 40 px del borde, salvo filas cortadas que avisan de que la lista sigue.
- Movimiento: una entrada breve (menos de 250 ms) al abrir diálogo, panel o controles, solo con efectos completos.
- Firma: la tira de película del logo es la regla horaria de la guía. Cada perforación son 5 minutos y se enciende hasta ahora.
