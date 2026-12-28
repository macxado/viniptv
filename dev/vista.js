// Vista previa en navegador:  node dev/vista.js   ->   http://localhost:5180/?ver=guia
// Para abrirla desde otro equipo de la red:  HOST=0.0.0.0 node dev/vista.js
var http = require('http'), fs = require('fs'), path = require('path'), D = require('./datos.js'), FUT = require('./futbol.js');
var PORT = +process.env.PORT || 5180, HOST = process.env.HOST || '127.0.0.1', APP = path.join(__dirname, '..', 'app');
var MIME = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript', '.png': 'image/png', '.jpg': 'image/jpeg', '.woff2': 'font/woff2', '.svg': 'image/svg+xml' };
var VER = ['inicio', 'iniciovacio', 'orden', 'wireguard', 'temporizador', 'aviso', 'fallo', 'recientes', 'capitulo', 'partido', 'bienvenida', 'alta', 'qr', 'guia', 'grupos', 'reproductor', 'lista', 'peliculas', 'ficha', 'series', 'serie', 'buscar', 'ajustes', 'menu', 'dialogo', 'perfiles', 'cuenta', 'gestion', 'variosgrupos', 'variossitio', 'ordengrupo', 'varioscanales', 'gruposfutbol', 'elegirgrupo', 'elegircanal', 'conectada', 'carta', 'anteriores', 'archivo', 'parati', 'claves', 'parental', 'pin', 'infantil', 'futbol', 'clasificacion', 'equipos', 'ligas', 'club', 'alineacion', 'plantilla', 'partidos', 'numeros', 'jugador', 'carrera', 'buscador'];

// Se inyecta antes de la app: TV simulada, servicio del QR simulado y salto directo a una pantalla.
var ANTES = "<script>(function(){var c=/[?&]cuenta=([^&]+)/.exec(location.search);window.FARO_CUENTA=c?decodeURIComponent(c[1]):location.origin;try{if(!/seguir/.test(location.search))localStorage.clear(),indexedDB.deleteDatabase('faro');if(/ver=conectada/.test(location.search))localStorage.setItem('faro.cuenta','{\"token\":\"x\",\"mail\":\"ana@ejemplo.es\"}')}catch(e){}window.__ua=window.__svc=function(){};window.__dl=function(u,h,cb){cb(null,'sin descargas')};" +
  "var op=XMLHttpRequest.prototype.open;XMLHttpRequest.prototype.open=function(m,u){arguments[1]=String(u).replace(/^http:\\/\\/127\\.0\\.0\\.1:874(\\d)/,'/_tv$1').replace(/^https:\\/\\/(api\\.themoviedb\\.org|www\\.omdbapi\\.com|api\\.opensubtitles\\.com)\\//,'/_$1/').replace(/^https:\\/\\/(?:site\\.(?:web\\.)?|sports\\.core\\.)api\\.espn\\.com\\//,'/_espn/').replace(/^https:\\/\\/(?:query\\.wikidata|commons\\.wikimedia)\\.org\\//,'/_fotos/');return op.apply(this,arguments)}})()</script>\n<script src=\"/dev/tv-simulada.js\"></script>\n";
function despues() {
  var ver = (/[?&]ver=(\w+)/.exec(location.search) || [0, 'guia'])[1], K = F.ui.send;
  function wait(c, f) { if (c()) f(); else setTimeout(function () { wait(c, f); }, 60); }
  function later(ms, f) { setTimeout(f, ms); }
  var ph = F.foot.commons, real = ph.photos; ph.photos = function (j) { var o = real(j); Object.keys(o).forEach(function (k) { o[k].url = o[k].url.replace('https://upload.wikimedia.org', ''); }); return o; };          /* fotos inventadas */
  if (ver === 'bienvenida' || ver === 'conectada') return;
  if (ver === 'alta') return later(300, function () { F.app.go('form', { type: 'xtream' }); });
  if (ver === 'qr') return later(300, function () { F.app.go('pair'); });
  if (/seguir/.test(location.search)) return;
  if (ver === 'cuenta') return later(300, function () { F.app.go('link'); });
  var p = { id: 'demo', type: 'xtream', name: 'Salón', server: location.origin, user: 'demo', pass: 'demo' };
  F.src.refresh(p).then(function () { F.store.set({ active: 'demo' }); return F.app.start(); }).then(function () {
    function keys() { F.store.set({ tmdb: 'a', omdb: 'b', osub: 'c' }); }
    function section(n) { F.app.go('settings'); later(200, function () { while (n--) K('down'); K('right'); }); }
    /* La ficha de un club, desde la clasificación */
    function club(n, f) { F.store.set({ football: true, teams: '100' }); F.ui.rail.refresh(); F.app.go('football'); F.app.go('table', { comp: F.foot.COMPS[0] }); later(700, function () { K('down'); K('down'); K('ok'); while (n--) K('right'); K('ok'); if (f) later(900, f); }); }
    function play(f) { F.player.live(F.src.pl, F.src.live[2]); if (f) later(400, f); }
    var KEY = 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=';
    function favs() { [2, 4, 5, 8, 9, 11, 12].forEach(function (i) { F.toggleFav(F.src.live[i]); }); }
    function home(n) {
      favs(); F.store.set(Object.assign({ home: true }, F.store.set().football ? {} : { football: true, teams: '100' })); F.ui.rail.refresh(); var u = F.store.user('demo').prog, t = Date.now();
      Promise.all([F.src.vodItems('movie', '30'), F.src.vodItems('series', '50')]).then(function (r) { r[0].slice(0, 5).forEach(function (x, i) { u[x.id] = { t: 6e5 * (i + 2), d: 672e4, at: t - i * 1000, k: 'movie', it: x }; }); u['e203'] = { t: 9e5, d: 27e5, at: t - 1500, k: 'series', it: r[1][0], ep: { s: 2, e: 3 } }; F.app.go('home'); later(2600, function () { while (n--) K('down'); }); });
    }
    var A = {
      inicio: function () { home(0); }, inicioabajo: function () { home(3); }, iniciopartido: function () { F.store.set({ football: true, teams: '100,101,102,103,104,105' }); home(0); }, iniciovacio: function () { F.store.set({ home: true }); F.ui.rail.refresh(); F.app.go('home'); },
      temas: function () { section(10); later(500, function () { K('ok'); }); }, informacion: function () { play(function () { F.ui.facts('Información de la emisión', [['Vídeo', '1920 x 1080 • H.264'], ['Fotogramas', 'Sin medir: solo admite una conexión'], ['Audio', 'Estéreo'], ['Red', 'Wi-Fi'], ['Servidor', 'ejemplo.com'], ['Conexiones de la cuenta', '1 de 1 en uso']]); }); }, acerca: function () { section(11); }, interruptor: function () { section(1); later(500, function () { K('ok'); }); }, subtitulos: function () { section(8); later(500, function () { var n = 40; while (n-- && !/Tamaño de los sub/.test((document.querySelector('.set .opt.sel') || {}).textContent)) K('down'); K('ok'); }); }, vistas: function () { section(10); later(500, function () { var n = 40; while (n-- && !/Vista de los canales/.test((document.querySelector('.set .opt.sel') || {}).textContent)) K('down'); K('ok'); }); },
      orden: function () { favs(); F.app.go('order'); later(300, function () { K('down'); K('ok'); K('down'); }); },
      wireguard: function () { F.wire.put('demo', { n: 'Mi VPN', t: '[Interface]\nPrivateKey = ' + KEY + '\nAddress = 10.0.0.2/32\n[Peer]\nPublicKey = ' + KEY + '\nEndpoint = vpn.ejemplo.es:51820\nAllowedIPs = 0.0.0.0/0', on: true }); F.app.go('settings'); F.app.go('wire', { id: 'demo' }); }, sinwireguard: function () { F.app.go('settings'); F.app.go('wire', { id: 'demo' }); }, qrwire: function () { F.app.go('settings'); F.app.go('pair', { wire: true, pl: p, name: 'Salón', done: function () {} }); },
      temporizador: function () { play(function () { F.app.go('play'); F.nap.choose(); }); }, aviso: function () { play(function () { F.app.go('play'); F.nap.set(Date.now() + 5e4, 0); }); }, fallo: function () { window.__T.fail['/live/'] = 'PLAYER_ERROR_CONNECTION_FAILED'; F.store.set({ backup: 'off' }); play(function () { F.app.go('play'); }); },
      recientes: function () { F.store.set({ finds: 'costa\nel tiempo\nmarea' }); F.app.go('search'); }, capitulo: function () { A.serie(); later(1200, function () { K('down'); K('down'); K('hold'); }); }, partido: function () { A.futbol(); later(1500, function () { K('hold'); }); },
      guia: function () { K('down'); K('down'); play(); }, grupos: function () { play(function () { K('left'); }); }, menu: function () { play(function () { K('left'); K('left'); }); },
      reproductor: function () { play(function () { F.app.go('play'); K('ok'); }); },
      lista: function () { play(function () { F.app.go('play'); later(700, function () { K('left'); }); }); }, dialogo: function () { play(function () { K('hold'); }); },
      peliculas: function () { F.app.go('movie'); later(900, function () { K('right'); K('right'); }); }, ficha: function () { F.src.vodItems('movie', '30').then(function (l) { F.app.go('movie'); F.app.go('detail', { kind: 'movie', it: l[1] }); }); },
      series: function () { F.app.go('series'); later(900, function () { K('right'); }); }, serie: function () { F.src.vodItems('series', '50').then(function (l) { F.app.go('series'); F.app.go('detail', { kind: 'series', it: l[0] }); }); },
      carta: function () { F.openCarta(); later(500, function () { K('down'); K('down'); later(400, function () { K('right'); K('right'); }); }); },
      anteriores: function () { F.showArchive(F.src.live[4]); }, archivo: function () { F.showArchive(F.src.live[4]); later(900, function () { K('down'); K('down'); K('ok'); }); },
      parati: function () { keys(); F.app.go('movie'); later(1200, function () { K('right'); }); }, claves: function () { keys(); section(4); }, parental: function () { F.store.set({ pin: F.pin.seal('1234') }); F.pin.block('demo', ['g/11'], true); section(3); },
      pin: function () { F.store.set({ pin: F.pin.seal('1234') }); F.pin.block('demo', ['g/11'], true); play(function () { K('left'); later(300, function () { while (document.querySelector('.groups.pn .c.sel .n').textContent !== 'Deportes') K('down'); K('ok'); }); }); },
      infantil: function () { var p = F.store.addProfile('Peques', 3), s = F.store.set(); s.people = true; s.kids[p.id] = 1; F.pin.allow(p.id, 'demo', ['13', 'movie/32'], true); F.store.set({ pin: F.pin.seal('1234') }); F.app.profile(p.id); },
      futbol: function () { F.store.set({ football: true, teams: '100' }); F.ui.rail.refresh(); F.app.go('football'); }, clasificacion: function () { F.store.set({ football: true, teams: '100' }); F.ui.rail.refresh(); F.app.go('football'); F.app.go('table', { comp: F.foot.COMPS[0] }); later(700, function () { K('down'); }); },
      equipos: function () { F.store.set({ football: true, teams: '100,103' }); F.app.go('football'); F.app.go('teams'); K('right'); K('ok'); later(700, function () { K('down'); K('ok'); }); }, ligas: function () { F.store.set({ football: true, noComps: 'esp.super_cup' }); F.app.go('football'); F.app.go('comps'); },
      club: function () { club(0); }, alineacion: function () { club(1); }, plantilla: function () { club(2); }, partidos: function () { club(3); }, numeros: function () { club(4); }, jugador: function () { club(2, function () { K('down'); K('down'); K('ok'); }); }, carrera: function () { club(2, function () { K('down'); K('down'); K('ok'); later(900, function () { K('right'); K('ok'); }); }); },
      buscador: function () { F.store.set({ football: true, teams: '100,103' }); F.app.go('football'); F.app.go('find', { fresh: true }); later(400, function () { var i = document.querySelectorAll('.screen.frm input'); [].forEach.call(i, function (n) { if (n.offsetParent) { n.value = 'la'; n.dispatchEvent(new Event('input')); } }); }); },
      gestion: function () { F.app.go('groups', { kind: 'live' }); }, variosgrupos: function () { A.gestion(); later(300, function () { K('right'); later(200, function () { while (document.querySelector('.modal .o.sel').textContent !== 'Mover varios') K(/(Mover al final|principio)/.test(document.querySelector('.modal .o.sel').textContent) ? 'right' : 'down'); K('ok'); K('down'); K('down'); K('ok'); }); }); },
      variossitio: function () { A.variosgrupos(); later(900, function () { K('right'); }); }, ordengrupo: function () { F.sortChans(F.src.groups[1]); }, varioscanales: function () { A.ordengrupo(); later(300, function () { K('right'); later(200, function () { var i = 9; while (i-- && document.querySelector('.modal .o.sel').textContent !== 'Mover varios') K(i % 2 ? 'right' : 'down'); K('ok'); K('down'); K('ok'); K('down'); K('ok'); K('hold'); K('down'); }); }); },
      gruposfutbol: function () { F.store.set({ football: true }); F.app.go('groups', { kind: 'live', foot: true }); K('down'); K('ok'); }, elegirgrupo: function () { A.partido(); later(2600, function () { var n = [].slice.call(document.querySelectorAll('.modal .o')).filter(function (x) { return /Elegir (otro )?canal/.test(x.textContent); }).length, i = 40; while (n && i-- && !/Elegir (otro )?canal/.test(document.querySelector('.modal .o.sel').textContent)) K(i % 3 ? 'down' : 'right'); K('ok'); }); }, elegircanal: function () { A.elegirgrupo(); later(3200, function () { K('down'); K('ok'); }); },
      buscar: function () { F.app.go('search'); later(400, function () { var i = document.querySelector('.fld input:focus') || document.querySelector('.screen.frm input'); i.value = 'costa'; i.dispatchEvent(new Event('input')); }); }, perfiles: function () { F.store.set({ people: true }); F.store.addProfile('Uxía', 1); F.store.addProfile('Peques', 3); F.ui.rail.refresh(); F.app.go('who'); }, ajustes: function () { F.app.go('settings'); K('down'); K('down'); }
    };
    later(900, A[ver] || A.guia);
  });
}

function svg(w, h, body) { return '<svg xmlns="http://www.w3.org/2000/svg" width="' + w + '" height="' + h + '">' + body + '</svg>'; }
http.createServer(function (q, r) {
  var u = new URL(q.url, 'http://x'), p = decodeURIComponent(u.pathname), host = 'http://' + q.headers.host, m;
  function send(b, type, code) { r.writeHead(code || 200, { 'Content-Type': (type || 'application/json') + (/svg|html|css|javascript|json/.test(type || 'json') ? '; charset=utf-8' : ''), 'Cache-Control': 'no-store' }); r.end(b); }
  function json(o) { send(JSON.stringify(o).replace(/@@/g, host)); }
  function file(f) { fs.readFile(f, function (e, b) { if (e) return send('No existe', 'text/plain', 404); send(b, MIME[path.extname(f)] || 'application/octet-stream'); }); }

  if (p === '/pantallas') return send('<meta charset="utf-8"><title>Pantallas</title><body style="font:18px system-ui;background:#111;color:#eee;padding:2em"><h1>Pantallas</h1>' + VER.map(function (v) { return '<p><a style="color:#cdb5ff" href="/?ver=' + v + '">' + v + '</a>'; }).join('') + '<p><a style="color:#cdb5ff" href="/movil">página del móvil</a>', 'text/html');
  if (p === '/' || p === '/index.html') return fs.readFile(path.join(APP, 'index.html'), 'utf8', function (e, h) { send(h.replace(/<script src="\$WEBAPIS[^>]*><\/script>/, function () { return ANTES; }).replace('</body>', function () { return '<script>window.addEventListener("load",' + despues + ')</script>\n</body>'; }), 'text/html'); });
  if (p === '/js/css.js') return fs.readFile(path.join(APP, 'css', 'app.css'), 'utf8', function (e, c) { send('window.F.CSS=' + JSON.stringify(c) + ';', 'text/javascript'); });
  if (p === '/movil') return file(path.join(APP, 'service', 'page.html'));
  if (p === '/movil/info') return json({ lists: [{ id: 'demo', type: 'xtream', name: 'Salón', server: 'http://servidor:8080', user: 'demo', ua: '' }], uas: [['Predeterminado', ''], ['VLC', 'VLC/3.0.21 LibVLC/3.0.21']], ua: '' });
  if (p === '/movil/send') return json({ n: 1 });
  if (p === '/movil/state') return json({ state: 'ok', msg: 'Lista añadida. 240 canales en la TV.' });
  if ((m = /^\/_tv1\/tv\/wire\/(\w+)/.exec(p))) return setTimeout(function () { json(m[1] === 'open' ? { id: 'w1', port: 8741, key: 'x' } : m[1] === 'check' ? { ok: true, ms: 84 } : { ids: ['w1'], why: '' }); }, m[1] === 'check' ? 700 : 20);
  if ((m = /^\/_tv(\d)\/tv\/(\w+)/.exec(p))) return m[1] !== '1' ? send('', 'text/plain', 404) : json(m[2] === 'open' ? { code: 'demo2345', port: 8741, ips: ['192.168.1.40'] } : m[2] === 'youtube' ? { ok: true } : m[2] === 'poll' ? { seen: false, item: null } : { faro: 1 });
  if (p === '/dev/tv-simulada.js') return file(path.join(__dirname, 'tv-simulada.js'));
  if ((m = /^\/logo\/(\d+)/.exec(p))) return send(m[1] % 3 === 1 ? svg(300, 200, '<path d="M30 160V40l60 80 60-80v120M180 100h90M225 55v90" fill="none" stroke="' + (m[1] % 2 ? '#fff' : '#000') + '" stroke-width="26"/>') : svg(300, 200, '<circle cx="150" cy="100" r="84" fill="hsl(' + m[1] * 30 + ',62%,52%)"/><path d="M118 60l76 40-76 40z" fill="' + (m[1] % 4 ? '#fff' : '#000') + '"/>' + (m[1] % 4 ? '' : '<rect y="186" width="300" height="14"/>')), 'image/svg+xml');
  if ((m = /^\/poster\/(\d+)/.exec(p))) { var n = +m[1]; return send(svg(300, 440, '<rect width="300" height="440" fill="hsl(' + n * 47 % 360 + ',40%,24%)"/><path d="M0 ' + (260 + n * 13 % 80) + 'L150 ' + (150 + n * 29 % 90) + ' 300 ' + (280 + n * 7 % 60) + 'V440H0z" fill="hsl(' + (n * 47 + 40) % 360 + ',45%,42%)"/><circle cx="' + (60 + n * 37 % 180) + '" cy="90" r="34" fill="#fff" opacity=".7"/>'), 'image/svg+xml'); }

  if (p.indexOf('/_espn/') === 0) return json(FUT.reply(q.url));
  if (p.indexOf('/_fotos/') === 0) return json(FUT.photo(q.url));
  if ((m = /^\/escudo\/(\d+)/.exec(p))) return send(FUT.crest(+m[1]), 'image/svg+xml');

  /* TMDB, OMDb y OpenSubtitles inventados, con los títulos de la lista de prueba */
  if ((m = /^\/_(api\.themoviedb\.org|www\.omdbapi\.com|api\.opensubtitles\.com)\/(.*)$/.exec(p))) {
    if (/omdb/.test(m[1])) return json({ Response: 'True', imdbRating: '8.1', Ratings: [{ Source: 'Rotten Tomatoes', Value: '91%' }] });
    if (/opensub/.test(m[1])) return /download/.test(m[2]) ? json({ link: 'https://api.opensubtitles.com/srt' }) : /srt/.test(m[2]) ? send(Array(200).join('x').split('').map(function (x, i) { return (i + 1) + '\n00:' + ('0' + Math.floor(i / 20)).slice(-2) + ':' + ('0' + i % 20 * 3).slice(-2) + ',000 --> 00:' + ('0' + Math.floor(i / 20)).slice(-2) + ':' + ('0' + (i % 20 * 3 + 2)).slice(-2) + ',500\n<i>¿Quién anda ahí?</i>\nLínea ' + (i + 1) + '\n'; }).join('\n'), 'text/plain') : json({ data: ['es', 'es', 'en'].map(function (l, i) { return { attributes: { language: l, release: 'Titulo.1080p.' + 'ABC'[i], download_count: 90 - i, files: [{ file_id: i + 1 }] } }; }) });
    var T = m[2].slice(2), tv = /^(tv|search\/tv|trending\/tv)/.test(T), all = tv ? D.series : D.movies, tm = function (x, i) { return tv ? { id: i + 1, name: x.name, media_type: 'tv', popularity: 50 - i } : { id: i + 1, title: x.name, media_type: 'movie', popularity: 50 - i }; };
    if (/^search/.test(T)) return json({ results: all.map(tm).filter(function (x) { return (x.title || x.name).toLowerCase().indexOf(String(u.searchParams.get('query')).toLowerCase()) >= 0; }) });
    if (/^trending/.test(T)) return json({ results: all.map(tm) });
    if (/^person/.test(T)) return json({ cast: D.movies.slice(0, 7).map(tm), crew: [] });
    if (/^(movie|tv)/.test(T)) return json({ id: 1, overview: 'Sinopsis de TMDB.', genres: [{ name: 'Drama' }], backdrop_path: '/fondo.jpg', poster_path: '/cartel.jpg', vote_average: 7.4, external_ids: { imdb_id: 'tt1' }, credits: { cast: ['Marta Souto', 'Xoel Vidal', 'Antía Rey', 'Paco Lema', 'Nerea Castro', 'Breixo Pena', 'Sabela Ríos', 'Tomás Neira', 'Iria Lago', 'Uxío Mera'].map(function (n, i) { return { id: i + 1, name: n, character: ['Marta', 'Inspector Rey', 'Brais', 'La jueza'][i % 4], profile_path: i % 3 === 2 ? null : '/cara' + i + '.jpg' }; }), crew: [{ job: 'Director', name: 'Iria Lago' }] }, videos: { results: [] }, recommendations: { results: all.slice(1, 8).map(tm) } });
    return json({ images: {} });
  }

  if (p === '/player_api.php') {
    var a = u.searchParams.get('action'), c = u.searchParams.get('category_id'), now = Math.floor(Date.now() / 1000);
    if (!a) return json({ user_info: { auth: 1, status: 'Active', exp_date: String(now + 2e7), active_cons: '1', max_connections: '2', allowed_output_formats: ['m3u8', 'ts'] }, server_info: {} });
    if (a === 'get_live_categories') return json(D.cats(10, ['TDT', 'Deportes', 'Cine', 'Infantil', 'Documentales']));
    if (a === 'get_live_streams') return json(D.live);
    if (a === 'get_vod_categories') return json(D.cats(30, ['Estrenos', 'Cine español', 'Aventuras']));
    if (a === 'get_series_categories') return json(D.cats(50, ['Drama', 'Misterio']));
    if (a === 'get_vod_streams') return json(D.movies.filter(function (x) { return !c || x.category_id === c; }));
    if (a === 'get_series') return json(D.series.filter(function (x) { return !c || x.category_id === c; }));
    if (a === 'get_vod_info') return json({ info: { youtube_trailer: 'abcdefghijk', video: { codec_name: 'hevc', width: 3840, height: 1600, color_transfer: 'smpte2084', r_frame_rate: '24000/1001' }, audio: { codec_name: 'eac3', channels: 6, tags: { language: 'spa' } }, plot: 'Un farero jubilado vuelve a la costa donde creció para cerrar la torre que cuidó su familia durante cuatro generaciones. La última noche, un barco que no aparece en ningún registro pide permiso para atracar.', genre: 'Drama, Misterio', cast: 'Uxía Blanco, Martín Souto, Carme Rial', duration_secs: 6720, releasedate: '2024-05-01', rating: '7.8', backdrop_path: ['@@/poster/9.svg'] }, movie_data: { container_extension: 'mkv' } });
    if (a === 'get_series_info') { var E = {}; [1, 2, 3].forEach(function (s) { E[s] = []; for (var e = 1; e <= 8; e++) E[s].push({ id: String(s * 100 + e), episode_num: e, title: 'Capítulo ' + e, container_extension: 'mp4', season: s, info: { duration_secs: 2700, plot: e === 3 ? '' : 'Un pesquero aparece a la deriva con las luces encendidas y nadie a bordo. Rial sigue el rastro de la última llamada hasta un almacén del puerto viejo, donde descubre que la desaparición no fue la primera.' + (e === 2 ? ' Mientras tanto, la familia del patrón recibe una carta sin remitente que obliga a reabrir un caso de hace veinte años. La inspectora tendrá que decidir si confía en el único testigo, un farero jubilado que asegura haber visto la misma luz en el mar todas las noches de aquel invierno.' : '') } }); }); return json({ info: { plot: 'La inspectora Rial investiga la desaparición de tres pesqueros.', cast: 'Uxía Blanco', genre: 'Policíaca', releaseDate: '2023-02-01', rating: '8.1', backdrop_path: [] }, episodes: E }); }
    if (/epg|data_table/.test(a)) { var id = +u.searchParams.get('stream_id') - 1000, s = a === 'get_short_epg'; return json({ epg_listings: FUT.guide(id) || (id % 7 === 6 ? [] : D.epgFor(id, s ? 0 : -400, s ? 24 : 300).map(function (x) { return { title: D.b64(x[2]), description: D.b64('Reportajes, entrevistas y la previsión del mar para las próximas horas. Presenta Antón Lema.'), start_timestamp: String(x[0] / 1000), stop_timestamp: String(x[1] / 1000) }; })) }); }
    return json([]);
  }
  var f = path.join(APP, path.normalize(p)); if (f.indexOf(APP + path.sep) !== 0) return send('No', 'text/plain', 403);
  file(f);
}).listen(PORT, HOST, function () { console.log('Vista previa en http://localhost:' + PORT + '/pantallas'); });
