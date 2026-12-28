/* VINIPTV · bienvenida, alta de listas y ajustes. */
(function (F) {
  'use strict';
  /* Resumen de servidor/cuenta.py (p_privacidad). El mismo texto que PRIVACY en SettingsUi.kt. */
  F.PRIV = 'Sin cuenta, todo se queda en este dispositivo.\n\nCon cuenta, se guardan en el servidor tu correo, tus dispositivos, tus listas, tus perfiles, tus favoritos, tu progreso, tus equipos y avisos de fútbol y, si los pones, tus claves de API, tu PIN y el WireGuard de tus listas. También el registro, para encontrar fallos: cuándo abres la app y en qué dispositivo, qué pantallas usas, cómo se conecta tu lista, qué contesta tu proveedor, cómo van los vídeos y qué falla. No incluye nombres de canales ni de películas, usuarios ni contraseñas. Lo puede ver quien administra VINIPTV y se borra a las 2 semanas. Puedes desactivarlo en Ajustes › Acerca de. Todo viaja cifrado y, salvo tu correo y el nombre de tus dispositivos, se guarda cifrado.\n\nCon tus claves de API, a TMDB, OMDb y OpenSubtitles se les envía el título de lo que abres, nunca tu lista.\n\nSi activas Fútbol, los partidos se piden a ESPN. Solo recibe el día que miras, los equipos y jugadores que abres o sigues y lo que buscas, nunca tu lista. Las fotos de los jugadores se piden a Wikimedia.\n\nSi a los canales de España les falta programación, la app descarga una guía pública (EPG dobleM) de GitHub. No recibe nada de tu lista. Puedes desactivarlo en Ajustes.\n\nSin publicidad ni seguimiento. Puedes borrar tu cuenta cuando quieras.\n\nMás información en viniptv.macxado.wtf/privacidad';
  var el = F.el, add = F.add, ui = F.ui;
  var UAS = [
    ['Predeterminado', ''],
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
  F.uaName = uaName;
  function pickUa(now, done, first) {
    var known = UAS.some(function (u) { return u[1] === now; });
    ui.choose('User-Agent', UAS.map(function (u, i) { return { n: i ? u[0] : first || u[0], v: i ? u[1].slice(0, 34) : '', cur: u[1] === now, act: function () { done(u[1]); } }; }).concat([{ n: 'Escribir otro…', v: known ? '' : now.slice(0, 34), cur: !known, act: function () { ui.prompt('User-Agent personalizado', now, 'Se envía al servidor sin modificar.', function (v) { done(v.replace(/[\r\n]+/g, ' ')); }); } }]));
  }
  var EVERY = [[-1, 'Al abrir la app'], [1, 'Cada hora'], [3, 'Cada 3 horas'], [6, 'Cada 6 horas'], [12, 'Cada 12 horas'], [24, 'Cada día'], [72, 'Cada 3 días'], [168, 'Cada semana'], [0, 'Manual']];
  var FMT = [['auto', 'Automático'], ['m3u8', 'HLS (.m3u8)'], ['ts', 'MPEG-TS (.ts)']];
  function lab(l, v) { var f = l.filter(function (x) { return x[0] === v; })[0]; return f ? f[1] : String(v); }

  F.screens.welcome = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen welcome bg'), c = el('div', 'c1'), b = el('div'), fa = new ui.Focus(b), m = ui.mark('icon', 400, 'huge');
    e.appendChild(ui.mark('full', 68, 'top'));
    function way(ic, n, to, a) { var x = ui.btn(n, function () { F.app.go(to, a); }); x.insertBefore(ui.icon(ic), x.firstChild); return x; }
    /* Con la cuenta conectada pero sin listas se dice: si no, parece que el inicio de sesión ha fallado. */
    function build() {
      var on = F.sync.on(); F.clear(b); F.clear(c); fa.cur = null;
      add(b, on ? null : way('qr', 'Iniciar sesión', 'link'), F.canPair() ? way('phone', 'Móvil con código QR', 'pair') : null, way('tv', 'Xtream Codes', 'form', { type: 'xtream' }), way('list', 'Lista M3U', 'form', { type: 'm3u' }));
      if (on) { var o = ui.btn('Usar otra cuenta', function () { ui.choose('¿Desconectar esta TV de la cuenta?', [{ n: 'Cancelar' }, { n: 'Desconectar', bad: true, act: function () { F.sync.leave(); build(); fa.on(); } }]); }); o.insertBefore(ui.icon('out'), o.firstChild); b.appendChild(o); }
      add(c, el('h1', null, on ? 'Cuenta conectada' : 'Empezar'), el('p', null, on ? 'Conectada como ' + F.sync.mail() + '. Aún no tienes listas: añade la de tu proveedor aquí o en la web de la cuenta.' : 'Inicia sesión para recuperar tus listas o añade la de tu proveedor.'), b);
    }
    add(e, m, c);
    s.enter = function () { build(); fa.on(); }; s.key = function (k) { if (k === 'back') return F.app.askExit(); fa.key(k); };
    return s;
  };

  F.screens.form = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen frm bg'), h = el('h1'), box = el('div', 'box'), help = el('div', 'help'), fa = new ui.Focus(box, box), p, type, inputs, busy = false, er, isNew, wg = null;
    add(e, h, box, help);
    var HELP = {
      name: 'Nombre que se mostrará en el menú.', server: 'La dirección que te da tu proveedor, por ejemplo http://servidor.com:8080. Admite la URL completa con get.php.',
      user: 'Distingue mayúsculas y minúsculas.', pass: 'Distingue mayúsculas y minúsculas.', url: 'Dirección completa de la lista. Admite http y https.',
      epgUrl: 'Solo si el proveedor facilita una guía aparte. Admite .xml y .xml.gz.', ua: 'Identificación enviada al servidor al descargar la lista y al reproducir.', fmt: 'Automático prueba HLS y después MPEG-TS.', wire: 'Opcional. Para que esta lista vaya por tu VPN: canales, guía, logos y películas. El archivo .conf se envía desde el móvil.', alt: 'Direcciones alternativas, separadas por comas. Se usan si la principal no responde.', pair: 'Muestra un código QR para rellenar los datos en el móvil.', go: 'Se comprobará el acceso y se descargarán los canales.'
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
      if (F.canPair()) { var mv = el('div', 'phone f'), mt = el('div'); mv.k = 'pair'; mv.act = function () { F.app.go('pair', { type: type, pl: isNew ? null : p }); }; add(mt, el('b', null, 'Rellenar con el móvil'), el('small', null, 'Mediante un código QR')); add(mv, ui.icon('phone'), mt); box.appendChild(mv); }
      h.textContent = (isNew ? 'Añadir ' : 'Editar ') + (type === 'xtream' ? 'Xtream Codes' : 'lista M3U');
      field('name', 'Nombre (opcional)', 'Mi lista');
      if (type === 'xtream') { field('server', 'Servidor', 'http://servidor:puerto'); field('user', 'Usuario'); field('pass', 'Contraseña'); } else field('url', 'Dirección de la lista', 'http://…/lista.m3u');
      row('ua', 'User-Agent', function () { return p.ua ? uaName(p.ua) : F.store.set().ua ? 'El general: ' + uaName(F.store.set().ua) : 'Predeterminado'; }, function (upd) { pickUa(p.ua || '', function (v) { p.ua = v; upd(); }, F.store.set().ua ? 'El general de Ajustes' : 'Predeterminado'); });
      if (type === 'xtream') row('fmt', 'Formato de los canales', function () { return lab(FMT, p.fmt || 'auto'); }, function (upd) { ui.choose('Formato de los canales', FMT.map(function (x) { return { n: x[1], cur: x[0] === (p.fmt || 'auto'), act: function () { p.fmt = x[0] === 'auto' ? '' : x[0]; p.okFmt = null; upd(); } }; })); });
      field('alt', type === 'xtream' ? 'Servidores de reserva (opcional)' : 'Direcciones de reserva de la lista (opcional)', 'http://otro-servidor:puerto');
      field('epgUrl', 'Dirección de la guía XMLTV (opcional)', 'http://…/guia.xml.gz');
      if (F.canPair()) row('wire', 'WireGuard (opcional)', function () { return !wg ? 'Sin WireGuard' : wg.n + (wg.on ? '' : '. Desactivado'); }, function (upd) {
        function phone() { F.app.go('pair', { wire: true, pl: isNew ? null : p, name: (inputs.name.value || p.name || 'Lista nueva').trim(), done: function (w) { wg = w; upd(); } }); }
        if (!wg) return phone(); ui.choose('WireGuard', [{ ic: 'phone', n: 'Cambiar con el móvil', act: phone }, { ic: wg.on ? 'hide' : 'check', n: wg.on ? 'Desactivar' : 'Activar', act: function () { wg = { n: wg.n, t: wg.t, on: !wg.on }; upd(); } }, { ic: 'trash', n: 'Quitar', bad: true, act: function () { wg = null; upd(); } }], wg.n);
      });
      er = el('div', 'err'); var a = el('div'); add(a, ui.btn(isNew ? 'Añadir lista' : 'Guardar cambios', save), ui.btn('Cancelar', function () { F.app.back(); })); add(box, er, a);
      fa.cur = null; fa.on(); hint();
    }
    function save() {
      if (busy) return; er.textContent = '';
      Object.keys(inputs).forEach(function (k) { p[k] = inputs[k].value.trim(); });
      var bad = F.src.check(p); if (bad) { er.textContent = bad; return; }
      if (type === 'm3u') {
        var x = F.src.xtreamFromUrl(p.url);
        if (x && isNew) return ui.choose('Esta lista también admite Xtream Codes', [{ n: 'Usar Xtream Codes', act: function () { type = p.type = 'xtream'; p.server = x.server; p.user = x.user; p.pass = x.pass; delete p.url; send(); } }, { n: 'Seguir con M3U', act: send }], 'Xtream Codes ofrece mejor guía, fichas y temporadas.');
      }
      send();
    }
    function send() {
      var was = F.wire.of(p.id); busy = true; F.app.loading('Conectando…'); F.wire.put(p.id, wg);
      F.src.refresh(p, function (t) { F.app.loading(t); }).then(function () { busy = false; F.store.set({ active: p.id }); return F.app.start(); }, function (x) { busy = false; F.wire.put(p.id, was); F.app.loading(null); er.textContent = x.message + '.' + F.trail.hint(x.status); box.scrollTop = 1e5; F.log('Alta de lista', x); });
    }
    s.enter = function (a) { if (!a.type) return; type = a.type; isNew = !a.pl; p = a.pl ? JSON.parse(JSON.stringify(a.pl)) : { id: 'p' + Date.now().toString(36), type: type }; wg = F.wire.of(p.id); build(); };
    s.key = function (k) { if (busy) return; if (k === 'back') return F.app.back(); fa.key(k); hint(); };
    return s;
  };

  /* ---- Grupos del proveedor: los marcados se ven en la app ---- */
  F.screens.groups = function () {
    var s = {}, e = s.el = el('div', 'screen set gset bg'), kind = 'live', q = '', all = null, zone = 'list', req = 0, mv, who = '', lock = false, foot = false, h1 = el('h1', null, 'Grupos'), info = el('div', 'dim ginf'), none = el('div', 'empty'), G = F.grp;
    var KN = [['live', 'Canales'], ['movie', 'Películas'], ['series', 'Series']];
    var sl = new ui.VList({ x: 130, y: 150, w: 440, h: 640, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n cut'); n.appendChild(n.n); }, fill: function (n, x) { F.put(n.n, x.n); F.toggle(n, 'on', x.k === kind); } });
    var vl = new ui.VList({ x: 640, y: 150, w: 1180, h: 880, ih: 88, cls: 'gk', make: function (n) { n.ck = el('i', 'ck'); n.mk = F.Mover.dot(); n.n = el('div', 'n cut'); n.p = el('div', 'mvh dim'); n.p.appendChild(ui.icon('grip')); n.m = el('div', 'mvh'); n.m.appendChild(ui.icon('updown')); n.k = el('div', 'k dim'); add(n, n.ck, n.mk, n.n, n.p, n.m, n.k); },
      fill: function (n, g, i) { var up = mv.up(i); F.toggle(n, 'off', !on(G.key(kind, g))); F.show(n.ck, !mv.on); mv.paint(n, n.mk, g); F.put(n.n, g.n + (up && mv.extra() ? ' y ' + mv.extra() + ' más' : '')); F.show(n.p, own() && !q && !up && !mv.aim); F.show(n.m, up); F.put(n.k, g.c ? F.num(g.c) : ''); } });
    /* Mover un grupo: OK pulsado lo coge, las flechas lo llevan y OK lo suelta. Se guarda al soltar */
    mv = new F.Mover(vl, { one: 'grupo', more: 'grupos', id: function (g) { return g.id; }, all: every, free: function () { return own() && !q; }, save: function (l) { return G.sort(kind, l, all); }, draw: draw, tell: function () { tell(); } });
    none.style.cssText = 'left:652px;top:200px;width:1100px;font-size:34px'; add(e, h1, info, sl.el, vl.el, none);
    /* «who»: lo que puede ver un perfil infantil; «lock»: lo que pide PIN; «foot»: dónde se buscan los partidos. Ahí no se ordena ni se cambia el nombre */
    function own() { return !who && !lock && !foot; }
    function on(k) { var id = F.src.pl.id, S = F.store.set(); return own() ? !F.store.user(id).hidden[k] : foot ? F.store.user(id).foot.indexOf(k) >= 0 : lock ? !!(S.locks[id] || {})['g/' + k] : !!(S.allow[who + '/' + id] || {})[k]; }
    function mark(ks, yes) { var id = F.src.pl.id; if (own()) G.hide(ks, !yes); else if (foot) { var u = F.store.user(id); u.foot = u.foot.filter(function (k) { return ks.indexOf(k) < 0; }).concat(yes ? ks : []); F.store.saveUser(id); } else if (lock) F.pin.block(id, ks.map(function (k) { return 'g/' + k; }), yes); else F.pin.allow(who, id, ks, yes); }
    function side() {
      var l = KN.filter(function (x) { return !foot && (x[0] === 'live' || F.src.kinds[x[0]]); }).map(function (x) { return { k: x[0], n: x[1] }; });
      l.push({ k: 'find', n: q ? 'Buscar: ' + q : 'Buscar un grupo' }, { k: 'all', n: own() ? 'Mostrar todos' : 'Marcar todos' }, { k: 'none', n: own() ? 'Ocultar todos' : 'Desmarcar todos' }); sl.sync(l, sl.i);
    }
    function every() { return G.dress(kind, all || []); }
    function draw(at) {
      mv.reset(); if (own()) h1.textContent = mv.on ? 'Mover varios' : 'Grupos';
      var ws = F.norm(q).split(/\s+/).filter(Boolean), l = every().filter(function (g) { var n = F.norm(g.n); return ws.every(function (w) { return n.indexOf(w) >= 0; }); });
      if (at === undefined) vl.sync(l, vl.i); else vl.set(l, at); tell(l);
      none.textContent = !all ? 'Cargando…' : l.length ? '' : q ? 'Ningún grupo contiene «' + q + '».' : 'La lista no tiene grupos de este tipo.'; F.show(none, !!none.textContent); side();
    }
    function tell(l) {
      l = l || vl.items; info.textContent = mv.text() || (all ? F.num(l.filter(function (g) { return on(G.key(kind, g)); }).length) + ' de ' + F.num(l.length) + (own() ? ' visibles. OK: mostrar u ocultar.' + (q ? '' : ' OK pulsado: mover.') + ' Derecha: opciones.' : foot ? ' elegidos. Los partidos se buscan primero ahí. Sin ninguno, en los de España.' : lock ? ' bloqueados. Los marcados piden el PIN.' : ' permitidos. Solo verá los marcados.') : '');
    }
    function load(k, fresh) {
      var me = ++req; kind = k; mv.stop(); all = k === 'live' ? F.src.groups || [] : null; draw(0);
      if (k !== 'live') F.src.vodCats(k).then(function (l) { if (me === req) { all = l; draw(0); if (fresh) toList(); } }, function (x) { if (me === req) none.textContent = x.message; });
    }
    function toSide() { zone = 'side'; vl.focus(false); sl.focus(true); }
    function toList() { if (vl.items.length) { zone = 'list'; sl.focus(false); vl.focus(true); } }
    function bulk(yes) { mark(vl.items.map(function (g) { return G.key(kind, g); }), yes); draw(); }
    function menu(g) {
      var k = G.key(kind, g), u = F.store.user(F.src.pl.id), o = [{ ic: 'edit', n: 'Cambiar el nombre', act: function () { ui.prompt('Nombre del grupo', g.n, '', function (v) { G.name(k, v); draw(); }); } }];
      if (u.names[k]) o.push({ ic: 'refresh', n: 'Recuperar el nombre original', act: function () { G.name(k, ''); draw(); } });
      if (!q && vl.i > 0) o.push({ ic: 'top', n: 'Mover al principio', act: function () { mv.put([g.id], 0); } });
      if (!q && vl.i < vl.items.length - 1) o.push({ ic: 'bottom', n: 'Mover al final', act: function () { mv.put([g.id], 1e9); } });
      if (vl.items.length > 2) o.push({ ic: 'checks', n: 'Mover varios', act: function () { mv.start(g); } }); if (kind === 'live' && g.c > 1) o.push({ ic: 'updown', n: 'Ordenar sus canales', act: function () { F.sortChans(g); } });
      if (G.sorted(kind, all)) o.push({ ic: 'refresh', n: 'Recuperar el orden original', act: function () { G.sort(kind, all, all); draw(); } });
      ui.choose(g.n, o);
    }
    s.key = function (k) {
      var x;
      if (zone === 'side') {
        if (k === 'up') sl.move(-1); else if (k === 'down') sl.move(1); else if (k === 'back') F.app.back(); else if (k === 'right') toList();
        else if (k === 'ok') { x = sl.cur().k; if (x === 'find') ui.prompt('Buscar un grupo', q, '', function (v) { q = v; draw(0); }); else if (x === 'all') bulk(true); else if (x === 'none') bulk(false); else load(x); }
        return;
      }
      if (mv.key(k)) return; if (k === 'back') return F.app.back(); if (k === 'left') return toSide();
      if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (k === 'ok' && (x = vl.cur())) { x = G.key(kind, x); mark([x], !on(x)); draw(); }
      else if (!own()) return; else if (k === 'hold' && vl.cur()) { if (!mv.grab()) menu(vl.cur()); } else if ((k === 'right' || k === 'yellow') && vl.cur()) menu(vl.cur());
    };
    s.guard = function () { if (F.pin.shutSettings()) F.app.go('tv'); };
    s.enter = function (a) {
      if (!F.src.pl) return F.app.go('settings'); var had = a.kind ? 0 : vl.i; who = a.who || ''; lock = !!a.lock; foot = !!a.foot; var p = F.store.set().profs.filter(function (x) { return x.id === who; })[0];
      F.toggle(e, 'far', !own()); h1.textContent = foot ? 'Grupos de fútbol' : lock ? 'Grupos bloqueados' : p ? 'Qué puede ver ' + p.n : 'Grupos'; q = ''; sl.i = Math.max(0, KN.map(function (x) { return x[0]; }).indexOf(a.kind || kind)); load(a.kind || kind, true); if (had && kind === 'live') vl.go(had); if (vl.items.length) toList(); else toSide(); };
    return s;
  };

  F.screens.settings = function () {
    var s = { rail: 'settings' }, e = s.el = el('div', 'screen set bg'), pane = el('div', 'pane'), fa = new ui.Focus(pane, pane), zone = 'sec', S = F.store.set, counting = false;
    var SEC = [['lists', 'Listas'], ['home', 'Inicio'], ['prof', 'Perfiles'], ['kids', 'Control parental'], ['data', 'Películas y series'], ['foot', 'Fútbol'], ['acc', 'Cuenta'], ['ua', 'User-Agent'], ['play', 'Reproducción'], ['epg', 'Guía'], ['look', 'Aspecto'], ['about', 'Acerca de']];
    var sl = new ui.VList({ x: 130, y: 124, w: 420, h: 936, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n'); n.appendChild(n.n); }, fill: function (n, x) { F.put(n.n, x[1]); } });
    add(e, el('h1', null, 'Ajustes'), sl.el, pane);
    function opt(t, v, small, act) { var o = el('div', 'opt f'); if (v) o.appendChild(el('span', 'v cut', v)); o.appendChild(document.createTextNode(t)); if (small) o.appendChild(el('small', null, small)); o.act = act; pane.appendChild(o); }
    function note(t) { pane.appendChild(el('div', 'note', t)); }
    function pick(t, k, l, small, after) { opt(t, lab(l, S()[k]), small, function () { ui.choose(t, l.map(function (x) { return { n: x[1], cur: x[0] === S()[k], act: function () { var o = {}; o[k] = x[0]; S(o); draw(true); if (after) after(); } }; }), small); }); }
    /* Interruptor que cambia lo que se ve: se elige entre los dos dibujos. Con dibujos: pick, pero en tarjetas */
    function show(t, k, l, small, art, note_, after) { opt(t, lab(l, S()[k]), small, function () { ui.choose(t, l.map(function (x) { return { n: x[1], art: art(x[0]), cur: x[0] === S()[k], act: function () { var o = {}; o[k] = x[0]; S(o); draw(true); if (after) after(); } }; }), note_ || small); }); }
    var ONOFF = [[false, 'Desactivado'], [true, 'Activado']];
    function flip(t, k, small, art, after) { show(t, k, ONOFF, small, function (v) { return F.sample(art + (v ? 1 : 0)); }, '', after); }
    /* Interruptor sin nada que enseñar: cambia al pulsarlo */
    function sw(t, k, small, after) { opt(t, S()[k] ? 'Activado' : 'Desactivado', small, function () { var o = {}; o[k] = !S()[k]; S(o); draw(true); if (after) after(); }); }
    var PIN_FOR = [[0, 'Cada vez'], [15, '15 minutos después'], [60, 'Una hora después'], [-1, 'Al cerrar la app']];
    /* Sin perfiles se sigue con uno que no sea infantil */
    function use(v) {
      function go() { S({ people: v }); if (!v && F.src.kid()) { var p = S().profs.filter(function (x) { return !S().kids[x.id]; })[0]; if (p) { F.store.useProfile(p.id); ui.fx(); ui.rail.refresh(); return F.app.start(); } } ui.rail.refresh(); draw(true); }
      go();
    }
    var B = {
      lists: function () {
        S().playlists.forEach(function (p) {
          var c = el('div', 'plc'), on = F.src.pl && F.src.pl.id === p.id, a = el('div', 'acx'), i = p.info || {};
          add(c, el('h3', on ? 'amber cut' : 'cut', p.name), el('div', 'dim', (p.type === 'xtream' ? 'Xtream Codes' : 'Lista M3U') + (F.wire.on(p.id) ? ', por WireGuard' : '') + (p.updated ? ', actualizada el ' + F.date(p.updated) + ' a las ' + F.time(p.updated) : '')));
          if (p.type === 'xtream') c.appendChild(el('div', 'dim', (i.exp ? 'Caduca el ' + F.date(i.exp * 1000) : 'Sin fecha de caducidad') + (i.max ? ', ' + i.act + ' de ' + i.max + ' conexiones en uso' : '')));
          if (p.updated) { var sts = el('div', 'sts'); [[F.num(p.count || 0), p.count === 1 ? 'Canal' : 'Canales'], [p.counted ? F.num(p.movies || 0) : '…', p.counted && p.movies === 1 ? 'Película' : 'Películas'], [p.counted ? F.num(p.shows || 0) : '…', p.counted && p.shows === 1 ? 'Serie' : 'Series']].forEach(function (x) { var q = el('div'); add(q, el('b', null, x[0]), el('span', 'dim', x[1])); sts.appendChild(q); }); c.appendChild(sts); }
          if (p.ua) c.appendChild(el('div', 'dim cut', 'User-Agent: ' + p.ua));
          if (!on) a.appendChild(ui.btn('Usar esta lista', function () { S({ active: p.id }); F.app.start(); }));
          add(a, ui.btn('Actualizar', function () { F.app.loading('Actualizando…'); F.src.refresh(p, F.app.loading).then(function (d) { F.app.loading(null); ui.toast('Lista actualizada: ' + F.num(d.chans.length) + (d.chans.length === 1 ? ' canal' : ' canales')); draw(true); }, function (x) { F.app.loading(null); ui.toast(x.message); }); }), ui.btn('Editar', function () { F.app.go('form', { type: p.type, pl: p }); }), ui.btn('WireGuard', function () { F.app.go('wire', { id: p.id }); }),
            ui.btn('Eliminar', function () { ui.choose('¿Eliminar «' + p.name + '»?', [{ n: 'Cancelar' }, { n: 'Eliminar', bad: true, act: function () { F.store.removePlaylist(p.id).then(function () { if (on) { F.player.stop(); F.src.pl = null; F.app.start(); } else draw(); }); } }], 'Se eliminarán también sus favoritos y su progreso' + (F.sync.on() ? ', en todos los dispositivos de la cuenta.' : '.')); }, 'bad'));
          c.appendChild(a); pane.appendChild(c);
        });
        var a = el('div'); add(a, F.canPair() ? ui.btn('Añadir con el móvil', function () { F.app.go('pair'); }) : null, ui.btn('Añadir Xtream Codes', function () { F.app.go('form', { type: 'xtream' }); }), ui.btn('Añadir lista M3U', function () { F.app.go('form', { type: 'm3u' }); })); pane.appendChild(a);
        a.style.marginBottom = '24px';
        if (F.src.pl) { var nh = Object.keys(F.store.user(F.src.pl.id).hidden).length; opt('Gestionar grupos', nh ? nh + (nh === 1 ? ' oculto' : ' ocultos') : '', 'Ocultar, ordenar y renombrar los grupos de la lista en uso.', function () { F.app.go('groups', { kind: 'live' }); }); }
        /* El recuento descarga mucho en algunos servidores: solo aquí, de una en una y una vez por actualización */
        if (!counting) { counting = true; S().playlists.slice().sort(function (x) { return F.src.pl && x.id === F.src.pl.id ? -1 : 1; }).reduce(function (w, p) { return w.then(function () { return F.src.tally(p).then(function (ok) { if (ok && F.app.screen === s && sl.cur() && sl.cur()[0] === 'lists' && !ui.modal()) draw(true); }, function (x) { F.log('Recuento', x); }); }); }, Promise.resolve()).then(function () { counting = false; }); }
        pick('Actualizar canales, películas y series', 'refreshHours', EVERY, 'No se actualiza durante la reproducción a pantalla completa.');
        pick('Actualizar la guía', 'epgHours', EVERY);
      },
      home: function () {
        flip('Pantalla de inicio', 'home', 'La app se abre con tus canales, lo que dejaste a medias, los partidos de hoy y lo último añadido.', 'home', function () { ui.rail.refresh(); });
        if (S().home && S().football) flip('Ocultar el marcador', 'noScore', 'En los partidos de Inicio no se ve el resultado.', 'score');
      },
      prof: function () {
        var s = S();
        note('Cada perfil guarda sus favoritos, progreso, grupos, vistas y aspecto. Las listas y los ajustes técnicos son comunes.' + (F.sync.on() ? ' La foto se pone en viniptv.macxado.wtf.' : ''));
        opt('Usar perfiles', s.people ? 'Activado' : 'Desactivado', 'Se elige en cada dispositivo.' + (!s.people && s.profs.length > 1 ? ' Ya hay ' + s.profs.length + ' creados.' : ''), function () { use(!s.people); });
        if (!s.people) return;
        s.profs.forEach(function (p) {
          var child = !!s.kids[p.id];
          opt(p.n, p.id === s.pid ? 'En uso' : '', child ? 'Infantil' : s.shut[p.id] ? 'Pide el PIN para entrar' : '', function () {
            var o = [{ ic: 'edit', n: 'Cambiar el nombre', act: function () { ui.prompt('Nombre del perfil', p.n, '', function (v) { if (v) { p.n = v.slice(0, 24); S({}); ui.rail.refresh(); draw(true); } }); } },
              { ic: 'palette', n: 'Cambiar el color', act: function () { ui.choose('Color', ui.TINTS.map(function (t, i) { return { n: t[0], dot: t[1], cur: i === p.c, act: function () { p.c = i; S({}); ui.rail.refresh(); draw(true); } }; })); } }];
            if (F.store.photo(p.id)) o.push({ ic: 'hide', n: 'Quitar la foto', act: function () { F.store.savePhoto(p.id, ''); ui.rail.refresh(); draw(true); } });
            if (child && F.src.pl) o.push({ ic: 'check', n: 'Elegir lo que puede ver', act: function () { F.app.go('groups', { kind: 'live', who: p.id }); } });
            if (child) o.push({ ic: 'user', n: 'Quitar el modo infantil', act: function () { F.pin.ask(F.pin.SET, '', function () { delete s.kids[p.id]; S({}); draw(true); }); } });
            else o.push({ ic: 'spark', n: 'Convertir en perfil infantil', act: function () { ui.choose('¿Convertir «' + p.n + '» en perfil infantil?', [{ n: 'Convertir', act: function () { F.pin.adult(function () { s.kids[p.id] = 1; delete s.shut[p.id]; S({}); if (F.src.pl) F.app.go('groups', { kind: 'live', who: p.id }); else draw(true); }, true); } }, { n: 'Cancelar' }], 'Solo verá los grupos que elijas. Para salir de él hará falta el PIN.'); } },
              { ic: 'lock', n: s.shut[p.id] ? 'Entrar sin PIN' : 'Pedir el PIN para entrar', act: function () { F.pin.adult(function () { if (s.shut[p.id]) delete s.shut[p.id]; else s.shut[p.id] = 1; S({}); draw(true); }, true); } });
            if (p.id !== s.pid) o.unshift({ ic: 'swap', n: 'Usar este perfil', act: function () { F.app.profile(p.id); } });
            if (s.profs.length > 1) o.push({ ic: 'trash', n: 'Eliminar', bad: true, act: function () { ui.choose('¿Eliminar el perfil «' + p.n + '»?', [{ n: 'Cancelar' }, { n: 'Eliminar', bad: true, act: function () { var on = p.id === s.pid; F.store.dropProfile(p.id); ui.rail.refresh(); if (on) { ui.fx(); F.app.start(); } else draw(true); } }], 'Se eliminarán sus favoritos y su progreso' + (F.sync.on() ? ', en todos los dispositivos de la cuenta.' : '.')); } });
            ui.choose(p.n, o);
          });
        });
        if (s.profs.length < 8) { var a = el('div'); a.style.margin = '24px 0'; add(a, ui.btn('Añadir perfil', function () { F.newProfile(function () { draw(true); }); })); pane.appendChild(a); }
        if (s.profs.length > 1) flip('Elegir perfil al abrir', 'askWho', 'Pregunta quién eres cada vez que abres la app.', 'who');
      },
      kids: function () {
        var s = S(), id = F.src.pl && F.src.pl.id, L = id && s.locks[id] || {}, ks = Object.keys(L), gs, cs;
        function adult(f) { return function () { F.pin.ask(F.pin.SET, '', f); }; }
        function dr() { draw(true); }
        if (!F.pin.on()) { note('Bloquea grupos y canales, y protege los perfiles infantiles.'); opt('Crear un PIN', '', F.sync.on() ? 'Lo tendrán todos los dispositivos de tu cuenta.' : '', function () { F.pin.create(dr); }); return; }
        gs = ks.filter(function (k) { return k.charAt(0) === 'g'; }).length; cs = ks.filter(function (k) { return k.charAt(0) === 'c'; }).map(function (k) { return F.src.byKey[k.slice(2)]; }).filter(Boolean);
        if (id) {
          opt('Grupos bloqueados', gs ? F.num(gs) : 'Ninguno', 'Piden el PIN y no salen en las búsquedas.', adult(function () { F.app.go('groups', { kind: 'live', lock: true }); }));
          opt('Canales bloqueados', cs.length ? F.num(cs.length) : 'Ninguno', 'En Directo, mantén pulsado OK sobre un canal para bloquearlo.', function () { if (cs.length) adult(function () { ui.choose('Canales bloqueados', cs.map(function (c) { return { n: c.n, v: 'Desbloquear', act: function () { F.pin.block(id, ['c/' + c.k], false); dr(); } }; })); })(); });
        }
        opt('Volver a pedir el PIN', lab(PIN_FOR, s.pinFor), 'Cuánto tiempo queda abierto después de escribirlo.', adult(function () { ui.choose('Volver a pedir el PIN', PIN_FOR.map(function (x) { return { n: x[1], cur: x[0] === s.pinFor, act: function () { S({ pinFor: x[0] }); dr(); } }; })); }));
        opt('Pedir el PIN en Ajustes', s.pinSet ? 'Sí' : 'No', 'En un perfil infantil se pide siempre.', adult(function () { S({ pinSet: !s.pinSet }); dr(); }));
        opt('Cambiar el PIN', '', '', adult(function () { F.pin.create(dr); }));
        opt('Palabra de recuperación', s.pinWord ? 'Guardada' : 'Sin palabra', 'Sirve para quitar el PIN si lo olvidas.', adult(function () { F.pin.askWord(dr); }));
        opt('Quitar el PIN', '', '', adult(function () { ui.choose('¿Quitar el PIN?', [{ n: 'Cancelar' }, { n: 'Quitar', bad: true, act: function () { F.pin.drop(); ui.toast('PIN quitado'); dr(); } }], 'Los grupos y canales bloqueados se podrán abrir, y se podrá salir de los perfiles infantiles' + (F.sync.on() ? ', en todos los dispositivos de la cuenta.' : '.')); }));
      },
      data: function () {
        note('Opcional. Con tus propias claves de API, las películas y series ganan imágenes, reparto, notas, recomendaciones y subtítulos.');
        [['tmdb', 'TMDB', 'Imágenes, reparto, Top 10 y recomendaciones.'], ['omdb', 'OMDb', 'Notas de IMDb y Rotten Tomatoes. Necesita también la de TMDB.'], ['osub', 'OpenSubtitles', 'Subtítulos de internet para películas y series.']].forEach(function (x) {
          function put(v) { var o = {}; o[x[0]] = v; S(o); draw(true); }
          function ask() { ui.prompt('Clave de ' + x[1], '', '', function (v) { v = v.replace(/\s+/g, ''); if (!v) return; ui.toast('Comprobando…'); F.extra.check(x[0], v).then(function (e) { if (e) return ui.toast(e); put(v); ui.toast('La clave de ' + x[1] + ' funciona'); }); }); }
          opt('Clave de ' + x[1], S()[x[0]] ? 'Guardada' : 'Sin clave', x[2], function () { if (!S()[x[0]]) return ask(); ui.choose('Clave de ' + x[1], [{ n: 'Cambiar', act: ask }, { n: 'Quitar', bad: true, act: function () { put(''); } }]); });
        });
        opt('Cómo conseguir las claves', '', 'Son gratuitas y personales.', function () { ui.read('Cómo conseguir las claves', 'Son gratuitas y personales.\n\nTMDB: crea una cuenta en themoviedb.org y pide la clave en Ajustes › API.\n\nOMDb: pídela en omdbapi.com. Llega por correo y se activa con su enlace.\n\nOpenSubtitles: crea una cuenta en opensubtitles.com y añade una aplicación en API consumers.\n\nMás cómodo: escríbelas en viniptv.macxado.wtf con tu cuenta y llegan solas a esta TV.'); });
        note((F.sync.on() ? 'Se guardan cifradas en tu cuenta y sirven en todos tus dispositivos. ' : 'Se guardan solo en este dispositivo. ') + 'A estos servicios se les envía el título de lo que abres, nunca tu lista.');
        note(F.extra.CREDIT);
      },
      acc: function () {
        if (!F.sync.on()) {
          note('Sincroniza listas, perfiles, favoritos y progreso entre todos los dispositivos.');
          var a = el('div'); add(a, ui.btn('Conectar una cuenta', function () { F.app.go('link'); })); pane.appendChild(a); return;
        }
        note('Conectada como ' + F.sync.mail() + '.');
        opt('Sincronizar ahora', F.sync.err ? 'Sin conexión' : F.sync.at ? 'Sincronizado a las ' + F.time(F.sync.at) : 'Conectando…', F.sync.err, function () { F.sync.now(); ui.toast('Sincronizando…'); });
        opt('Desconectar esta TV', '', 'Los datos se conservan en este dispositivo, pero dejan de sincronizarse.', function () { ui.choose('¿Desconectar esta TV de la cuenta?', [{ n: 'Cancelar' }, { n: 'Desconectar', bad: true, act: function () { F.sync.leave(); draw(); } }]); });
      },
      ua: function () {
        note('Identificación enviada a los servidores. El de cada lista tiene prioridad sobre el general.');
        function live() { draw(true); if (F.src.pl) F.net.ensureUa(F.src.ua(F.src.pl)).then(function () { draw(true); }); }
        opt('General', uaName(S().ua) || 'Predeterminado', S().ua || F.net.deviceUa, function () { pickUa(S().ua, function (v) { S({ ua: v }); live(); }); });
        S().playlists.forEach(function (p) { opt('Lista «' + p.name + '»', p.ua ? uaName(p.ua) : 'El general', p.ua || '', function () { pickUa(p.ua || '', function (v) { p.ua = v; F.store.savePlaylist(p); live(); }, 'El general'); }); });
        pick('Cómo descargar listas y guía', 'uaVia', [['auto', 'Automático'], ['web', 'Conexión directa'], ['manager', 'Gestor de descargas']], 'Usa el gestor de descargas si el servidor rechaza la lista.');
        note('Estado en esta TV: ' + F.net.uaState + '. VINIPTV usa ahora «' + F.net.webUa() + '» para listas y guía. En la reproducción lo aplica ' + F.player.engine + '.');
      },
      play: function () {
        pick('Formato de los canales Xtream', 'fmt', FMT, 'Cada lista puede tener su propio formato.');
        pick('Canal alternativo si falla la emisión', 'backup', [['all', 'Cualquier lista'], ['list', 'Misma lista'], ['off', 'Desactivado']], 'Busca el mismo canal en otra calidad o en otra lista.');
        pick('Búfer contra cortes', 'buffer', [[0, 'Predeterminado'], [5, '5 segundos'], [10, '10 segundos'], [20, '20 segundos']], 'Evita cortes breves. Un valor alto retrasa la apertura del canal.');
        pick('Idioma de audio preferido', 'audioLang', [['', 'El de la emisión'], ['spa', 'Español'], ['glg', 'Gallego'], ['cat', 'Catalán'], ['eus', 'Euskera'], ['eng', 'Inglés'], ['por', 'Portugués'], ['fra', 'Francés'], ['qaa', 'Versión original']]);
        show('Imagen', 'aspect', F.ASPECT, '', function (v) { return F.sample(F.ASART[v]); }, 'Así queda una película panorámica.');
        show('Tamaño de los subtítulos', 'subSize', [[75, 'Pequeño'], [0, 'Normal'], [130, 'Grande'], [160, 'Muy grande']], '', F.sampleSub, 'Así se ven a pantalla completa.');
        pick('Medir fotogramas por segundo', 'fps', [['auto', 'Automático'], ['never', 'Manual']], 'Se muestran junto a la resolución.');
        flip('Abrir los canales a pantalla completa', 'okFull', 'Si se desactiva, el canal se abre primero en la vista previa.', 'full');
        flip('Abrir con el último canal', 'resumeLast', 'Al abrir Directo se pone el último canal que viste.', 'last');
        flip('Encadenar episodios', 'autoNext', 'Al terminar uno, empieza el siguiente. También en los programas anteriores de un canal.', 'next');
        pick('Salto al avanzar o retroceder', 'seekStep', [[10, '10 segundos'], [30, '30 segundos'], [60, '1 minuto']]);
      },
      epg: function () {
        var st = F.epg.state, nb = F.bell.coming().length, nf = F.src.pl ? F.src.channels('fav').length : 0;
        opt('Avisos de programas', nb ? F.num(nb) : 'Ninguno', 'Para añadir uno, abre un programa que aún no ha empezado y pulsa «Avisarme cuando empiece».', function () { F.bell.show(function () { draw(true); }); });
        if (nf > 1) opt('Ordenar favoritos', F.num(nf), '', function () { F.app.go('order'); });
        pick('Guía en listas Xtream', 'epgSource', [['api', 'Canal a canal'], ['xmltv', 'Completa (XMLTV)']], 'La guía completa permite buscar programas, pero tarda más en cargar.', F.epg.restart);
        pick('Días de guía', 'epgDays', [[1, '1 día'], [2, '2 días'], [3, '3 días']], 'Más días requieren más memoria.', F.epg.restart);
        sw('Completar la guía', 'epgFill', 'Si a un canal de España le falta programación, la pone una guía pública de tres días (EPG dobleM).', F.epg.restart);
        pick('Ajuste horario', 'epgOffset', [-12, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 12].map(function (n) { return [n, n ? (n > 0 ? '+' : '') + n + ' h' : 'Ninguno']; }), 'Corrige el desfase horario de la guía.', F.epg.restart);
        opt('Actualizar la guía ahora', st.busy ? 'Descargando…' : st.t ? F.num(st.n) + ' programas' : '', st.err || (F.epg.mode() === 'api' ? 'Se descarga al recorrer los canales.' : st.t ? 'Última descarga: ' + F.date(st.t) + ' a las ' + F.time(st.t) : ''), function () { ui.toast('Actualizando la guía…'); F.epg.restart().then(function () { draw(true); }); });
      },
      look: function () {
        var L = F.look, fx = function () { F.ui.fx(); }, tint = S().tint, known = L.SEEDS.filter(function (x) { return x[0] === tint; })[0], hue = L.parse(tint || '') ? Math.round(L.lch(L.parse(tint))[2]) : 200;
        function put(v) { S({ tint: v }); draw(true); fx(); }
        opt('Tema', L.theme(S().theme).n, '', function () { var d = !L.light(); ui.choose('Tema', L.THEMES.map(function (t) { return { n: t.n, part: t.id === 'night' ? 'Lisos' : t.id === 'glass' ? 'Translúcidos' : '', art: F.sampleTheme(t, d), cur: t === L.theme(S().theme), act: function () { S({ theme: t.id }); draw(true); fx(); } }; })); });
        show('Modo', 'mode', [['dark', 'Oscuro'], ['light', 'Claro'], ['auto', 'Según la hora']], 'Según la hora: claro de 8 a 20 h. Los controles del vídeo son siempre oscuros.', F.sample, '', fx);
        opt('Color', !tint ? 'El del tema' : tint === 'system' ? 'El del móvil' : known ? known[1] : 'A medida', tint === 'system' && !S().seed ? 'No disponible. Elige «Del sistema» en la app del móvil con este perfil.' : '', function () {
          ui.choose('Color', [{ n: 'El del tema', cur: !tint, act: function () { put(''); } }, { n: 'El del móvil', v: S().seed ? '' : 'Con una cuenta', dot: S().seed, cur: tint === 'system', act: function () { put('system'); } }]
            .concat(L.SEEDS.map(function (x) { return { n: x[1], dot: x[0], cur: x[0] === tint, act: function () { put(x[0]); } }; })).concat([{ n: 'A medida…', cur: !!tint && tint !== 'system' && !known, act: function () { ui.hue(hue, function (h) { put(L.hueSeed(h)); }, function () { put(tint); }); } }]));
        });
        show('Vista de los canales', 'vch', F.VCH, 'También disponible en Directo al mantener pulsado OK.', F.sample);
        show('Vista de TV a la carta', 'vca', F.VCA, '', function (v) { return F.sample(v || S().vch); });
        show('Vista de películas y series', 'vvod', F.VVOD, 'También disponible al mantener pulsado OK sobre un título.', F.sample);
        show('Reloj', 'h12', [[false, '24 horas'], [true, '12 horas']], '', function (v) { return F.sample(v ? 'clock1' : 'clock0'); }, 'Así se ven las horas en toda la app.');
        if (S().playlists.length > 1) flip('Mostrar el nombre de la lista', 'listName', 'En pequeño, con el logo del menú. Pulsa el logo para cambiar de lista.', 'name', function () { ui.rail.refresh(); });
        flip('Desenfoque', 'blur', 'Difumina el fondo de los menús en los temas translúcidos. Desactivarlo mejora el rendimiento.', 'blur', function () { F.ui.fx(); });
        pick('Animaciones', 'fx', [['auto', 'Automático'], ['full', 'Completas'], ['lite', 'Reducidas']], '«Reducidas» mejora el rendimiento en TV antiguas.', function () { F.ui.fx(); });
      },
      foot: function () {
        var ft = F.foot, n = Object.keys(ft.teams()).length, h = ft.hidden(), all = ft.COMPS.length, on = ft.COMPS.filter(function (c) { return !h[c.slug]; }).length, b;
        sw('Sección de fútbol', 'football', 'Los partidos del día y en qué canal de tu lista se ven.', function () { ui.rail.refresh(); ft.bell.follow(); }); if (!S().football) return;
        opt('Mis equipos', n ? F.num(n) : 'Ninguno', 'Sus partidos salen los primeros.', function () { F.app.go('teams'); });
        opt('Ligas', on === all ? 'Todas' : on ? on + ' de ' + all : 'Ninguna', 'Elige las que quieres ver.', function () { F.app.go('comps'); });
        if (F.src.pl && F.src.live && !F.src.kid()) { var my = ft.groups(), ng = (F.src.groups || []).filter(function (g) { return my[g.id]; }).length; opt('Grupos de fútbol', ng ? F.num(ng) : 'Automático', 'Los canales de estos grupos salen los primeros. En automático, los de España.', function () { F.app.go('groups', { kind: 'live', foot: true }); }); }
        sw('Avisar de los partidos de mis equipos', 'kick', n ? 'El aviso sale con la app abierta.' : 'Primero elige tus equipos.', function () { ft.bell.follow(); if (S().kick && !n) F.app.go('teams'); });
        pick('Cuándo avisar', 'kickMin', ft.bell.LEADS);
        b = ft.bell.coming().length; opt('Próximos avisos', b ? F.num(b) : 'Ninguno', 'Para añadir otro partido, ábrelo en Fútbol y elige «Avisarme».', function () { F.showBells(function () { draw(true); }); });
      },
      about: function () {
        pane.appendChild(ui.mark('word', 26, 'abt')); note('Versión ' + F.VERSION + '. Esta aplicación no incluye canales ni contenidos.');
        opt(F.news.found ? 'Versión ' + F.news.found + ' disponible' : 'Actualizaciones', F.news.found ? 'Ver novedades' : F.news.at ? 'Al día' : 'Comprobar', F.news.found ? '' : F.news.at ? 'Última comprobación a las ' + F.time(F.news.at) + '.' : 'Busca una versión nueva.', function () {
          if (F.news.found) F.news.show(); else F.news.check().then(function (v) { draw(true); if (v) F.news.show(); else ui.toast('VINIPTV está al día'); }, function (e) { F.log('Buscar actualizaciones', e); ui.toast('No se pudo comprobar. Revisa la conexión'); });
        });
        opt('Privacidad', '', 'Qué datos se usan y cómo se protegen.', function () { ui.read('Privacidad', F.PRIV); });
        sw('Avisar de versiones nuevas', 'autoUp', '');
        if (F.sync.on()) opt('Enviar registro', F.trail.on() ? 'Activado' : 'Desactivado', 'Cómo funciona la app, cómo se conecta tu lista y qué falla, sin nombres de canales ni contraseñas. Se borra a las 2 semanas. Vale para todos tus dispositivos.', function () { S({ sendLog: !F.trail.on(), logSaid: true }); draw(true); });
        opt('Registro', '', 'Información de diagnóstico, sin usuarios ni contraseñas.', function () { var l = F.logLines().reverse(); ui.choose('Registro', l.length ? l.map(function (x) { return { n: x, act: function () { ui.choose('Detalle', [{ n: 'Cerrar' }], x); } }; }) : [{ n: 'Sin errores' }]); });
        note('Motor de vídeo: ' + F.player.engine + '. Tizen: ' + (F.player.tizen() || 'no detectado') + '. Identificación de la TV: ' + F.net.deviceUa);
        note('Software libre con licencia GPL-3.0. Código: github.com/macxado/viniptv. Tipografía Geist (OFL 1.1) y pako (MIT). WireGuard es una marca registrada de Jason A. Donenfeld.');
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
    /* El PIN o el perfil infantil han llegado de otro dispositivo */
    s.guard = function () { if (F.pin.shutSettings()) F.app.go('tv'); else if (!ui.modal()) draw(true); };
    s.enter = function (a) { var to = 0; SEC.forEach(function (x, i) { if (x[0] === a.sec) to = i; }); if (a.sec) { sl.set(SEC, to); zone = 'pane'; sl.focus(false); } else if (a.rail || !sl.items.length) { sl.set(SEC, a.rail ? 0 : sl.i); toSec(); } setTimeout(function () { draw(true); }, 0); };
    F.on('sync', function () { if (F.app.screen === s && sl.cur() && /^(acc|prof|lists|kids|data)$/.test(sl.cur()[0]) && !ui.modal()) draw(true); });
    ['avisos', 'foot'].forEach(function (e) { F.on(e, function () { if (F.app.screen === s && sl.cur() && sl.cur()[0] === 'foot' && !ui.modal()) draw(true); }); });
    F.on('epg', function () { if (F.app.screen === s && sl.cur() && sl.cur()[0] === 'epg' && !ui.modal()) draw(true); });
    return s;
  };
})(window.F);
