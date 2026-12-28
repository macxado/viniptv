# Novedades

De aquí salen las notas de cada versión en GitHub y las que enseñan las apps al avisar de una actualización. Una línea que empieza por «Samsung:», «Android TV:», «Android:», «Windows:» o «TV:» solo se ve en esas apps.

## 2.20.2

### Cambios

- Al abrir la app salen primero tus canales. La lista y la guía se actualizan unos segundos después.
- La guía que completa los canales de España pasa de siete a tres días: ocupa la mitad.
- Si la lista se actualiza sola y trae los mismos canales, la guía sigue donde estaba.
- Samsung: la guía, las listas y las carátulas se mueven con más soltura, y los logos no se vuelven a cargar al desplazarte.
- Samsung: TV a la carta se abre al momento.
- La búsqueda y Fútbol responden antes.
- Android: la guía se lee en menos tiempo y cambiar de canal o de grupo cuesta menos.
- Windows: la guía se lee en menos tiempo.

### Arreglado

- La app iba más lenta al abrir desde la 2.20.0.
- El aviso del registro no vuelve a salir al actualizar. Si ya lo aceptaste, se sigue enviando, ahora con más detalle. Se quita en Ajustes › Acerca de.
- Samsung: si la guía no cabía en la TV, se descargaba entera cada vez que abrías la app.

## 2.20.0

### Nuevo

- Ordena los canales de cada grupo: abre el menú de un canal y elige «Ordenar el grupo».
- Mueve varios grupos o canales a la vez: márcalos en el orden que quieras y llévalos juntos a su sitio.
- Fútbol: elige en qué grupos se buscan los partidos, en Ajustes › Fútbol o desde el propio partido.
- Si a un canal de España le falta guía, la app la completa con siete días de programación. Así salen muchos más partidos con su canal. Se quita en Ajustes.

### Cambios

- «Todos los canales» sigue el orden de tus grupos.
- Fútbol: los canales de España salen antes que los de otros países, y cada uno dice de qué grupo es.
- Fútbol: el partido se abre dentro de su grupo, y al cambiar de canal salen los de al lado.

## 2.18.0

### Nuevo

- Si tu proveedor no acepta el User-Agent de la lista, la app lo detecta y el registro dice cuál funciona.

### Cambios

- El registro cuenta mucho más, para encontrar antes los fallos: conexión, proveedor, vídeos y errores de la app. Nunca nombres de canales, usuarios ni contraseñas. La app te avisa antes de enviarlo y puedes desactivarlo en Ajustes › Acerca de.
- Si el servidor contesta «no encontrado» al abrir una lista, se sugiere probar con otro User-Agent.

### Arreglado

- Al salir de la app, la conexión con tu proveedor se corta al instante. Antes podía seguir ocupada y no dejarte ver la lista en otro dispositivo.
- WireGuard: al salir, también se avisa al proveedor de que la conexión ha terminado.
- Registro: ya no se culpa a un canal cuando el servidor rechaza toda la lista.

## 2.17.3

### Nuevo

- WireGuard: en la web de tu cuenta, al editar una lista, eliges en qué dispositivos se usa.

### Cambios

- Envío de errores: viene activado para poder arreglar lo que falle. La app te avisa antes y puedes desactivarlo en Ajustes › Acerca de.
- Registro de errores: dice si el fallo es de la VPN, del proveedor o de la app, y si la lista ya está en uso.
- Android: la ventana flotante al salir viene desactivada. Actívala en Ajustes › Reproducción.

### Arreglado

- Samsung: algunas listas M3U con WireGuard daban «HTTP 502» y no se abrían.
- Samsung: si falla una lista con WireGuard, ahora se dice el motivo real.
- Android: si salías mientras cargaba la lista, un canal podía abrirse en segundo plano y ocupar la conexión.

## 2.17.2

### Arreglado

- Fútbol: las tarjetas de los partidos ya miden todas lo mismo, también las de los terminados.

## 2.17.1

### Arreglado

- Samsung: al volver de un tráiler, YouTube ya no se abre otra vez.
- Samsung: el icono ya no sale estirado en la barra de la TV y lleva el nombre.

## 2.17.0

### Nuevo

- Enviar errores a tu cuenta: actívalo en Ajustes › Acerca de y míralos en la web. Se borran solos a las 2 semanas.

### Arreglado

- Samsung: los tráileres vuelven a abrirse en YouTube.
- TV: los textos largos, como las novedades, se leen enteros con las flechas.

## 2.16.0

### Nuevo

- Inicio: lo que dejaste a medias, tus canales, los partidos de hoy y lo último añadido. Actívalo en Ajustes › Inicio.
- WireGuard en las listas que quieras: solo esa lista va por tu VPN. Llega a todos tus dispositivos con tu cuenta.
- TV: para poner WireGuard, escanea el código y elige el archivo en el móvil.
- Avisos cuando empiece un programa.
- Temporizador para parar la reproducción.
- Marca como vistos películas, episodios o temporadas.
- Ordena tus canales favoritos.
- Tamaño de los subtítulos, en Ajustes › Reproducción.
- Buscar recuerda tus últimas búsquedas.
- Android TV: lo que dejas a medias sale en la pantalla de inicio de tu TV.

### Cambios

- Si un canal falla, puedes probar otra emisión desde el aviso, que explica qué ocurre.
- Al buscar programas, puedes descargar la guía completa para buscar en todos los canales.
- Los menús son ahora botones con icono.
- La ficha de un partido muestra los logos de los canales y los escudos.
- Los ajustes que cambian algo a la vista enseñan cómo queda cada opción.
- Al añadir una lista, el nombre es lo primero.
- Android: en el reproductor del móvil, lo que menos se usa está en «Más opciones».

### Arreglado

- La ventana del PIN se cierra sola si quitas el PIN desde otro dispositivo.
- Si una lista no se abre, ves el motivo y sigues en la anterior.
- Samsung: los datos de resolución y red ya no se montan en el reproductor.

## 2.15.0

### Nuevo

- Fútbol se sincroniza con tu cuenta: la sección, tus equipos, tus ligas y tus avisos son los mismos en todos tus dispositivos.

### Cambios

- Cada perfil tiene sus propios avisos de partidos. En un perfil nuevo, Fútbol viene desactivado.

## 2.14.0

### Nuevo

- Elige un club en la clasificación para ver su ficha: resumen, alineación, plantilla, partidos y estadísticas.
- Elige un jugador para ver sus estadísticas de la temporada y de toda su carrera, sus últimos partidos y, si la hay, su foto.
- Busca clubes y jugadores desde Fútbol.
- Abre en Transfermarkt la ficha de un club o de un jugador.
- TV: para verlo en Transfermarkt, escanea el código con el móvil.

### Arreglado

- Android: al tocar un hueco de una ficha ya no se abre lo que hay debajo.
- Windows: al pulsar en un hueco de una ficha ya no se abre lo que hay debajo.

## 2.13.0

### Nuevo

- Pulsa el logo para cambiar de lista. Si quieres ver el nombre de la que usas, actívalo en Ajustes › Aspecto.
- Sección Fútbol, con los partidos del día, el marcador en directo y en qué canal de tu lista se ve cada uno. Se activa en Ajustes › Fútbol.
- Elige tus equipos y las ligas que quieres ver, y consulta la clasificación de cada una.
- Avisos de cuándo empieza un partido, de tus equipos o de uno suelto, con la antelación que quieras.
- TV: los avisos de partidos salen con la app abierta.
- Windows: los avisos de partidos salen con la app abierta.

## 2.12.0

### Nuevo

- Android TV: la app puede abrirse sola al encender la TV. Se activa en Ajustes › Directo y guía.

## 2.11.0

### Nuevo

- Android: botón de ventana flotante en el reproductor.

### Cambios

- Los perfiles vienen desactivados. Se activan en Ajustes › Perfiles; si ya usabas varios, siguen igual.
- Android: los ajustes están ordenados por apartados.
- Android TV: los ajustes tienen un menú a la izquierda, con cada apartado al lado.
- Windows: los ajustes tienen un menú a la izquierda, con cada apartado al lado.

### Arreglado

- Android TV: en Películas y Series, la parte de arriba ya no sale cortada.
- Android TV: la ficha se abre desde el principio y el texto se lee mejor sobre la imagen.

## 2.10.0

### Nuevo

- Control parental: un PIN de cuatro cifras para bloquear grupos, canales o Ajustes.
- Perfil infantil: solo ve los grupos que elijas y pide el PIN para salir.
- Los perfiles se pueden desactivar en Ajustes.
- Con tus propias claves gratuitas de TMDB, OMDb y OpenSubtitles: imágenes, reparto, notas de IMDb y Rotten Tomatoes, Top 10 de hoy, recomendaciones y subtítulos de internet.
- Las claves también se pueden poner en la web de la cuenta, y desde allí se quita el PIN si lo olvidas.

## 2.9.1

### Arreglado

- Windows: al cambiar de canal, a veces la imagen se quedaba en negro y solo había sonido.

## 2.9.0

### Nuevo

- Windows: las categorías van en un menú lateral, siempre a la vista.
- Windows: botón para volver arriba en las listas largas.
- El aviso de una versión nueva junta las novedades de todas las que te hayas saltado.

### Cambios

- Windows: Directo, Películas y Series aprovechan todo el ancho de la pantalla.
- Windows: ficha de película y serie rediseñada, centrada y a pantalla completa.
- Android: en tablets, Directo ya no deja un hueco vacío si no hay ningún canal abierto.

### Arreglado

- Windows: ya no salen barras blancas al entrar varias veces en pantalla completa.
- La búsqueda de actualizaciones ya no falla cuando GitHub limita las consultas.

## 2.8.1

### Cambios

- Windows: la interfaz crece con la ventana y se recoloca al cambiar su tamaño.
- Windows: la ventana flotante solo se abre cuando tú quieres, con su botón o la tecla P.
- Windows: el menú lateral va centrado y Ajustes se reparte en columnas.
- Android: en tablets, el menú lateral va centrado y Ajustes aprovecha todo el ancho.

### Arreglado

- Windows: pulsar en otra pantalla ya no quita la pantalla completa.
- Windows: la app ya no se bloquea al volver de la ventana flotante.
- Windows: la ventana flotante se puede mover y el vídeo la llena entera.
- Windows: con un tema translúcido, la app ya no se cierra al estrechar la ventana.

## 2.8.0

### Nuevo

- TV: en Películas y Series, pulsa izquierda para abrir las categorías, como en Directo.
- Cuadrícula de canales nueva, con los logos en grande.
- Foto de perfil: ponla en viniptv.macxado.wtf y se verá en todos tus dispositivos.
- Crea, edita y elimina perfiles desde la web.
- El aviso de una versión nueva cuenta qué trae.
- Privacidad: qué datos se usan y cómo se protegen, en Ajustes, Acerca de.

### Cambios

- Los canales ya no llevan número.
- TV: puedes seguir marcando el número de un canal con el mando.
- Textos más claros y directos.

### Arreglado

- Samsung: en modo claro, el nombre del canal se lee al marcar su número.

## 2.7.1

### Nuevo

- TV: la pantalla indica qué hace mantener pulsado OK.
- El canal elegido se marca con el color del tema.

### Arreglado

- Samsung: la ficha de una película o serie ya no se queda a oscuras.
- Samsung: las iniciales ya no se ven debajo del logo del canal.
- TV: los menús aparecen al instante y el desenfoque es más suave.
- Android TV: mantener pulsado OK abre el menú sin elegir nada al soltarlo.

## 2.7.0

### Nuevo

- TV a la carta con su propia pantalla: categorías, canales y programas por día.
- Logos de canal sin fondo, adaptados al modo claro y al oscuro.

### Arreglado

- Samsung: el día «Hoy» vuelve a verse en los programas anteriores.
- Android y Windows: eliminar una descarga recién empezada ya no deja archivos.

## 2.6.0

### Nuevo

- Programas anteriores en todas las apps, si tu proveedor los guarda.
- Android y Windows: descargas de películas y series para verlas sin conexión.
- Las apps buscan versiones nuevas al abrirse.
- Da de alta tu lista desde la web al iniciar sesión.

### Arreglado

- Reinstalar la app ya no duplica el dispositivo en tu cuenta.
- Windows: con un panel abierto, el teclado ya no actúa en lo de detrás.

## 2.5.0

### Nuevo

- App para Windows.
- Android y Windows: transmite a un Chromecast.
- Android y Windows: actualízate desde la propia app.

### Arreglado

- Samsung: los menús se desenfocan sin parones.
- Samsung: los fps se miden también con proveedores de una sola conexión.
