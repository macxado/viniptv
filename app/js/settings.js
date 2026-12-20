/* VINIPTV · bienvenida, alta de listas y ajustes. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui;
  var UAS = [
    ['El de la TV', ''],
    ['VLC', 'VLC/3.0.21 LibVLC/3.0.21'],
    ['IPTV Smarters', 'IPTVSmartersPlayer'],
    ['TiviMate', 'TiviMate/5.1.6 (Android TV)'],
    ['Kodi', 'Kodi/21.1 (X11; Linux x86_64) App_Bitness/64 Version/21.1'],
    ['okhttp (Android)', 'okhttp/4.12.0'],
    ['FFmpeg', 'Lavf/60.16.100'],
    ['Chrome en Windows', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36']
  ];
  F.UAS = UAS;
  function uaName(v) { if (!v) return ''; var f = UAS.filter(function (u) { return u[1] === v; })[0]; return f ? f[0] : v; }
  function pickUa(now, done, first) {
    var known = UAS.some(function (u) { return u[1] === now; });
    ui.choose('User-Agent', UAS.map(function (u, i) { return { n: i ? u[0] : first || u[0], v: i ? u[1].slice(0, 34) : '', cur: u[1] === now, act: function () { done(u[1]); } }; }).concat([{ n: 'Escribir otro…', v: known ? '' : now.slice(0, 34), cur: !known, act: function () { ui.prompt('User-Agent personalizado', now, 'Se enviará tal cual al servidor.', function (v) { done(v.replace(/[\r\n]+/g, ' ')); }); } }]));
  }
  var FMT = [['auto', 'Automático'], ['m3u8', 'HLS (.m3u8)'], ['ts', 'MPEG-TS (.ts)']];
  function lab(l, v) { var f = l.filter(function (x) { return x[0] === v; })[0]; return f ? f[1] : String(v); }

  F.screens.welcome = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen welcome bg'), c = el('div', 'c1'), b = el('div'), fa = new ui.Focus(b), m = el('div', 'logo'), v = el('div', 'v', 'V'), w = el('div', 'mark', 'VINIPTV');
    v.appendChild(el('i')); w.appendChild(el('i')); m.appendChild(v); e.appendChild(w);
    add(b, F.canPair() ? ui.btn('Configurar con el móvil', function () { F.app.go('pair'); }) : null, ui.btn('Xtream Codes', function () { F.app.go('form', { type: 'xtream' }); }), ui.btn('Lista M3U', function () { F.app.go('form', { type: 'm3u' }); }));
    add(c, el('h1', null, 'Añade tu lista'), el('p', null, 'Canales, películas y series de tu proveedor, con su guía. Los datos de acceso se quedan en esta TV.'), b); add(e, m, c);
    s.enter = function () { fa.on(); }; s.key = function (k) { if (k === 'back') return F.app.askExit(); fa.key(k); };
    return s;
  };

  F.screens.form = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen frm bg'), h = el('h1'), box = el('div', 'box'), help = el('div', 'help'), fa = new ui.Focus(box, box), p, type, inputs, busy = false, er, isNew;
    add(e, h, box, help);
    var HELP = {
      name: 'Como quieras que se llame en el menú.', server: 'Dirección y puerto que te dio tu proveedor, por ejemplo http://servidor.com:8080. También vale la URL completa con get.php.',
      user: 'Distingue mayúsculas y minúsculas.', pass: 'Distingue mayúsculas y minúsculas.', url: 'Dirección completa de la lista. Admite http y https.',
      epgUrl: 'Solo si tu proveedor te da una guía XMLTV aparte. Admite .xml y .xml.gz.', ua: 'Identificación que verá el servidor, tanto al descargar la lista como al reproducir. Pulsa OK para elegir uno conocido o escribir el tuyo.', fmt: 'Automático prueba HLS y, si falla, MPEG-TS.', pair: 'La TV mostrará un código QR que abre este formulario en el móvil.', go: 'VINIPTV comprobará el acceso y descargará los canales.'
    };
    function field(k, label, ph) {
      var f = el('div', 'fld'), w = el('div', 'in f'), i = el('input'); i.type = k === 'pass' ? 'password' : 'text'; i.value = p[k] || ''; i.placeholder = ph || ''; i.setAttribute('autocomplete', 'off'); w.k = k; inputs[k] = i; w.appendChild(i); add(f, el('label', null, label), w); box.appendChild(f);
      w.act = function () { f.classList.add('edit'); i.type = 'text'; ui.edit(i, function (ok) { f.classList.remove('edit'); if (k === 'pass') i.type = 'password'; if (ok) { split(k); fa.move('down'); hint(); } }); };
      return w;
    }
    function row(k, label, val, act) { var f = el('div', 'fld'), w = el('div', 'in f cut'); w.k = k; w.style.cssText = 'padding:0 28px'; w.textContent = val(); w.act = function () { act(function () { w.textContent = val(); }); }; add(f, el('label', null, label), w); box.appendChild(f); }
    function split(k) { if (k !== 'server') return; var x = F.src.xtreamFromUrl(inputs.server.value); if (x) { inputs.server.value = x.server; inputs.user.value = x.user; inputs.pass.value = x.pass; } }
    function hint() { help.textContent = HELP[(fa.cur && fa.cur.k) || 'go'] || ''; }
    function build() {
      F.clear(box); inputs = {}; box.scrollTop = 0;
      if (F.canPair()) { var mv = el('div', 'phone f'), mt = el('div'); mv.k = 'pair'; mv.act = function () { F.app.go('pair', { type: type, pl: isNew ? null : p }); }; add(mt, el('b', null, 'Rellenar con el móvil'), el('small', null, 'Escanea un código QR y escribe cómodamente')); add(mv, ui.icon('phone'), mt); box.appendChild(mv); }
      h.textContent = (isNew ? 'Añadir ' : 'Editar ') + (type === 'xtream' ? 'Xtream Codes' : 'lista M3U');
      if (type === 'xtream') { field('server', 'Servidor', 'http://servidor:puerto'); field('user', 'Usuario'); field('pass', 'Contraseña'); } else field('url', 'Dirección de la lista', 'http://…/lista.m3u');
      row('ua', 'User-Agent', function () { return p.ua ? uaName(p.ua) : F.store.set().ua ? 'El general: ' + uaName(F.store.set().ua) : 'El de la TV'; }, function (upd) { pickUa(p.ua || '', function (v) { p.ua = v; upd(); }, F.store.set().ua ? 'El general de Ajustes' : 'El de la TV'); });
      field('name', 'Nombre (opcional)', 'Mi lista');
      if (type === 'xtream') row('fmt', 'Formato de los canales', function () { return lab(FMT, p.fmt || 'auto'); }, function (upd) { ui.choose('Formato de los canales', FMT.map(function (x) { return { n: x[1], cur: x[0] === (p.fmt || 'auto'), act: function () { p.fmt = x[0] === 'auto' ? '' : x[0]; p.okFmt = null; upd(); } }; })); });
      field('epgUrl', 'Dirección de la guía XMLTV (opcional)', 'http://…/guia.xml.gz');
      er = el('div', 'err'); var a = el('div'); add(a, ui.btn(isNew ? 'Añadir lista' : 'Guardar cambios', save), ui.btn('Cancelar', function () { F.app.back(); })); add(box, er, a);
      fa.cur = null; fa.on(); hint();
    }
    function save() {
      if (busy) return; er.textContent = '';
      Object.keys(inputs).forEach(function (k) { p[k] = inputs[k].value.trim(); });
      var bad = F.src.check(p); if (bad) { er.textContent = bad; return; }
      if (type === 'm3u') {
        var x = F.src.xtreamFromUrl(p.url);
        if (x && isNew) return ui.choose('Esta lista también admite Xtream Codes', [{ n: 'Usar Xtream Codes', act: function () { type = p.type = 'xtream'; p.server = x.server; p.user = x.user; p.pass = x.pass; delete p.url; send(); } }, { n: 'Seguir con M3U', act: send }], 'Con Xtream Codes se cargan mejor la guía, las fichas de películas y las temporadas de las series.');
      }
      send();
    }
    function send() {
      busy = true; F.app.loading('Conectando…');
      F.src.refresh(p, function (t) { F.app.loading(t); }).then(function () { busy = false; F.store.set({ active: p.id }); return F.app.start(); }, function (x) { busy = false; F.app.loading(null); er.textContent = x.message + '.' + (x.status === 403 || x.status === 401 ? ' Prueba con otro User-Agent.' : ''); box.scrollTop = 1e5; F.log('Alta de lista', x); });
    }
    s.enter = function (a) { if (!a.type) return; type = a.type; isNew = !a.pl; p = a.pl ? JSON.parse(JSON.stringify(a.pl)) : { id: 'p' + Date.now().toString(36), type: type }; build(); };
    s.key = function (k) { if (busy) return; if (k === 'back') return F.app.back(); fa.key(k); hint(); };
    return s;
  };

  F.screens.settings = function () {
    var s = { rail: 'settings' }, e = s.el = el('div', 'screen set bg'), pane = el('div', 'pane'), fa = new ui.Focus(pane, pane), zone = 'sec', S = F.store.set;
    var SEC = [['lists', 'Listas'], ['ua', 'User-Agent'], ['play', 'Reproducción'], ['epg', 'Guía'], ['look', 'Aspecto'], ['about', 'Acerca de']];
    var sl = new ui.VList({ x: 130, y: 130, w: 420, h: 400, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n'); n.appendChild(n.n); }, fill: function (n, x) { n.n.textContent = x[1]; } });
    add(e, el('h1', null, 'Ajustes'), sl.el, pane);
    function opt(t, v, small, act) { var o = el('div', 'opt f'); if (v) o.appendChild(el('span', 'v cut', v)); o.appendChild(document.createTextNode(t)); if (small) o.appendChild(el('small', null, small)); o.act = act; pane.appendChild(o); }
    function note(t) { pane.appendChild(el('div', 'note', t)); }
    function pick(t, k, l, small, after) { opt(t, lab(l, S()[k]), small, function () { ui.choose(t, l.map(function (x) { return { n: x[1], cur: x[0] === S()[k], act: function () { var o = {}; o[k] = x[0]; S(o); draw(true); if (after) after(); } }; }), small); }); }
    var YN = [[true, 'Sí'], [false, 'No']];
    var B = {
      lists: function () {
        S().playlists.forEach(function (p) {
          var c = el('div', 'plc'), on = F.src.pl && F.src.pl.id === p.id, a = el('div', 'acx'), i = p.info || {};
          add(c, el('h3', on ? 'amber cut' : 'cut', p.name), el('div', 'dim', (p.type === 'xtream' ? 'Xtream Codes' : 'M3U') + ', ' + F.num(p.count || 0) + ' canales' + (p.updated ? ', actualizada el ' + F.date(p.updated) + ' a las ' + F.time(p.updated) : '')));
          if (p.type === 'xtream') c.appendChild(el('div', 'dim', (i.exp ? 'Caduca el ' + F.date(i.exp * 1000) : 'Sin fecha de caducidad') + (i.max ? ', ' + i.act + ' de ' + i.max + ' conexiones en uso' : '')));
          if (p.ua) c.appendChild(el('div', 'dim cut', 'User-Agent: ' + p.ua));
          if (!on) a.appendChild(ui.btn('Usar esta lista', function () { S({ active: p.id }); F.app.start(); }));
          add(a, ui.btn('Actualizar', function () { F.app.loading('Actualizando…'); F.src.refresh(p, F.app.loading).then(function (d) { F.app.loading(null); ui.toast('Lista actualizada: ' + F.num(d.chans.length) + ' canales'); draw(true); }, function (x) { F.app.loading(null); ui.toast(x.message); }); }), ui.btn('Editar', function () { F.app.go('form', { type: p.type, pl: p }); }),
            ui.btn('Eliminar', function () { ui.choose('¿Eliminar «' + p.name + '»?', [{ n: 'Cancelar' }, { n: 'Eliminar', bad: true, act: function () { F.store.removePlaylist(p.id).then(function () { if (on) { F.player.stop(); F.src.pl = null; F.app.start(); } else draw(); }); } }], 'También se borran sus favoritos y lo que tengas a medias.'); }, 'bad'));
          c.appendChild(a); pane.appendChild(c);
        });
        var a = el('div'); add(a, F.canPair() ? ui.btn('Añadir con el móvil', function () { F.app.go('pair'); }) : null, ui.btn('Añadir Xtream Codes', function () { F.app.go('form', { type: 'xtream' }); }), ui.btn('Añadir lista M3U', function () { F.app.go('form', { type: 'm3u' }); })); pane.appendChild(a);
        a.style.marginBottom = '24px';
        pick('Actualizar automáticamente', 'refreshHours', [[6, 'Cada 6 horas'], [12, 'Cada 12 horas'], [24, 'Cada día'], [72, 'Cada 3 días'], [0, 'Nunca']]);
      },
      ua: function () {
        note('Identificación que VINIPTV envía a los servidores. Si una lista tiene su propio User-Agent, o la M3U lo indica para un canal, ese tiene preferencia.');
        opt('User-Agent general', uaName(S().ua) || 'El de la TV', S().ua || F.net.deviceUa, function () { pickUa(S().ua, function (v) { S({ ua: v }); draw(true); if (F.src.pl) F.net.ensureUa(F.src.ua(F.src.pl)).then(function () { draw(true); }); }); });
        pick('Cómo descargar listas y guía', 'uaVia', [['auto', 'Automático'], ['web', 'Conexión directa'], ['manager', 'Gestor de descargas']], 'Si el servidor rechaza la lista pero el User-Agent es correcto, prueba el gestor de descargas.');
        note('Estado en esta TV: ' + F.net.uaState + '. VINIPTV usa ahora «' + F.net.webUa() + '» para listas y guía. En la reproducción lo aplica ' + F.player.engine + '.');
      },
      play: function () {
        pick('Formato de los canales Xtream', 'fmt', FMT, 'Cada lista puede tener el suyo.');
        pick('Búfer antes de reproducir', 'buffer', [[0, 'El de la TV'], [5, '5 segundos'], [10, '10 segundos'], [20, '20 segundos']], 'Súbelo si hay cortes; el cambio de canal será más lento.');
        pick('Idioma de audio preferido', 'audioLang', [['', 'El de la emisión'], ['spa', 'Español'], ['glg', 'Gallego'], ['cat', 'Catalán'], ['eus', 'Euskera'], ['eng', 'Inglés'], ['por', 'Portugués'], ['fra', 'Francés'], ['qaa', 'Versión original']]);
        pick('Imagen', 'aspect', F.ASPECT);
        pick('Medir fotogramas por segundo', 'fps', [['auto', 'Si hay conexión libre'], ['always', 'Siempre'], ['never', 'Nunca']], 'Usa una segunda conexión durante unos segundos. «Siempre» puede cortar la emisión si tu cuenta solo admite una.');
        pick('OK abre los canales a pantalla completa', 'okFull', YN, 'Con «No», el primer OK muestra la vista previa y el segundo la amplía.');
        pick('Reanudar el último canal al abrir', 'resumeLast', YN);
        pick('Reproducir el siguiente episodio', 'autoNext', YN);
        pick('Salto al avanzar o retroceder', 'seekStep', [[10, '10 segundos'], [30, '30 segundos'], [60, '1 minuto']]);
      },
      epg: function () {
        var st = F.epg.state, u = F.src.pl && F.store.user(F.src.pl.id), hid = u ? Object.keys(u.hidden) : [];
        pick('Guía en listas Xtream', 'epgSource', [['api', 'Canal a canal'], ['xmltv', 'Completa (XMLTV)']], 'Canal a canal es más ligera. La completa permite buscar programas de todos los canales.', F.epg.restart);
        pick('Días de guía', 'epgDays', [[1, '1 día'], [2, '2 días'], [3, '3 días']], 'Más días ocupan más memoria de la TV.', F.epg.restart);
        pick('Ajuste horario', 'epgOffset', [-12, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 12].map(function (n) { return [n, n ? (n > 0 ? '+' : '') + n + ' h' : 'Ninguno']; }), 'Corrige las guías que llegan adelantadas o atrasadas.', F.epg.restart);
        pick('Formato de la hora', 'h12', [[false, '24 horas'], [true, '12 horas']]);
        opt('Actualizar la guía ahora', st.busy ? 'Descargando…' : st.t ? F.num(st.n) + ' programas' : '', st.err || (F.epg.mode() === 'api' ? 'La guía se pide al recorrer los canales.' : st.t ? 'Última descarga: ' + F.date(st.t) + ' a las ' + F.time(st.t) : ''), function () { ui.toast('Actualizando la guía…'); F.epg.restart().then(function () { draw(true); }); });
        if (hid.length) opt('Recuperar grupos ocultos', String(hid.length), '', function () { u.hidden = {}; F.store.saveUser(F.src.pl.id); ui.toast('Grupos recuperados'); draw(true); });
      },
      look: function () {
        pick('Tema', 'theme', [['night', 'Medianoche'], ['glass', 'Cristal']], 'Medianoche: oscuro, cálido y con filetes. Cristal: negro, paneles de cristal y tarjetas, al estilo de Apple TV.', function () { F.ui.fx(); });
        pick('Animaciones', 'fx', [['auto', 'Automático'], ['full', 'Completas'], ['lite', 'Reducidas']], 'Reducidas quita las transiciones y el desenfoque si notas la TV lenta.', function () { F.ui.fx(); });
      },
      about: function () {
        note('VINIPTV ' + F.VERSION + '. Reproductor para la lista de tu propio proveedor: no incluye canales ni contenidos.');
        opt('Registro de errores', '', 'Útil si un canal o una lista no carga. No muestra usuarios ni contraseñas.', function () { var l = F.logLines().reverse(); ui.choose('Registro', l.length ? l.map(function (x) { return { n: x, act: function () { ui.choose('Detalle', [{ n: 'Cerrar' }], x); } }; }) : [{ n: 'Sin errores' }]); });
        note('Motor de vídeo: ' + F.player.engine + '. Tizen: ' + (F.player.tizen() || 'no detectado') + '. Identificación de la TV: ' + F.net.deviceUa);
        note('Tipografía Geist (OFL 1.1) y pako (MIT).');
      }
    };
    function draw(keep) {
      var x = sl.cur(), at = keep && fa.cur ? fa.all().indexOf(fa.cur) : -1, sc = pane.scrollTop; if (F.app.screen !== s) return;
      F.clear(pane); fa.cur = null; B[x[0]]();
      [].forEach.call(pane.children, function (n, i, l) { if (!n.classList.contains('opt')) return; var p = l[i - 1], q = l[i + 1]; F.toggle(n, 'a', !p || !p.classList.contains('opt')); F.toggle(n, 'z', !q || !q.classList.contains('opt')); });
      pane.scrollTop = keep ? sc : 0;
      if (zone === 'pane') { var l = fa.all(); if (l.length) fa.set(l[F.clamp(at, 0, l.length - 1)]); else toSec(); }
    }
    function toSec() { zone = 'sec'; fa.off(); fa.cur = null; sl.focus(true); }
    s.key = function (k) {
      if (zone === 'sec') {
        if (k === 'up' ? sl.move(-1) : k === 'down' && sl.move(1)) draw();
        else if (k === 'ok' || k === 'right') { if (fa.all().length) { zone = 'pane'; sl.focus(false); fa.on(); } }
        else if (k === 'left' || k === 'back') { sl.focus(false); ui.rail.enter(); }
        return;
      }
      if (k === 'back') return toSec();
      if (!fa.key(k) && k === 'left') toSec();
    };
    s.railBack = function () { sl.focus(zone === 'sec'); };
    s.enter = function (a) { if (a.rail || !sl.items.length) { sl.set(SEC, a.rail ? 0 : sl.i); toSec(); } setTimeout(function () { draw(true); }, 0); };
    F.on('epg', function () { if (F.app.screen === s && sl.cur() && sl.cur()[0] === 'epg' && !ui.modal()) draw(true); });
    return s;
  };
})(window.F);
