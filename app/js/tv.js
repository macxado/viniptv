/* VINIPTV · TV en directo: guía con vista previa y reproductor a pantalla completa. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, pl = F.player, HALF = 18e5, SPAN = 72e5, GX = 476, GW = 1268, ROWS = 6, RY = 474, RH = 95, PY = F.HOLE;
  F.screens = F.screens || {};

  /* Lista sobre la que se hace zapping; la comparten la guía y el reproductor. */
  var zap = F.zap = { gid: '*', list: [], i: 0 };
  zap.group = function (gid, keep) {
    zap.gid = gid; zap.list = F.src.channels(gid);
    var k = keep || (pl.mode === 'live' && pl.item && pl.item.k), at = 0, i;
    for (i = 0; i < zap.list.length; i++) if (zap.list[i].k === k) { at = i; break; }
    zap.i = at;
  };
  /* A toda pantalla y dentro de su grupo: al cambiar de canal salen los de al lado */
  F.watch = function (c, a) {
    F.pin.channel(c, function () { zap.group(F.src.groups.some(function (g) { return g.id === c.g; }) && !F.src.closed(c.g) ? c.g : '*', c.k); if (!zap.list.length) zap.group('*', c.k); pl.live(F.src.pl, c); F.app.go('play', a); });
  };
  /* Ordenar los canales de un grupo */
  F.sortChans = function (g) { F.openGroup(g, function () { F.app.go('order', { gid: g.id }); }); };
  zap.name = function () { return F.src.nameOf(zap.gid) || 'Canales'; };
  /* Abre un grupo; si está bloqueado, cuando se escriba el PIN. El que se deja se vuelve a cerrar */
  F.openGroup = function (g, then) { var k = 'g/' + g.id; if (F.src.closed(g.id)) F.pin.ask(k, 'Este grupo está bloqueado.', go); else go(); function go() { F.pin.leave(k); then(); } };
  /* Al cambiar de canal se saltan los bloqueados: el PIN se escribe eligiéndolos en la lista */
  function nextFree(l, i, d) { var n = l.length, k, j; for (k = 1; k <= n; k++) { j = ((i + d * k) % n + n) % n; if (F.src.free(l[j])) return j; } return -1; }
  function playing(c) { return pl.mode === 'live' && pl.item && c && pl.item.k === c.k; }

  /* Candado o estrella: comparten sitio, y el candado manda */
  function marks(n, c) { var k = !F.src.free(c); F.show(n.lk, k); F.show(n.fv, !k && F.isFav(c)); }
  F.groupList = function (o) {
    return new ui.VList({ x: o.x, y: o.y, w: o.w, h: o.h, ih: o.ih || 74, gap: o.gap, cls: 'grp' + (o.cls ? ' ' + o.cls : ''), make: function (n) { n.ic = el('span'); n.n = el('div', 'n cut'); n.k = el('div', 'k dim'); n.lk = ui.lock(); add(n, n.ic, n.n, n.k, n.lk); },
      fill: function (n, g) { var lk = !!o.shut && o.shut(g); F.show(n.lk, lk); F.show(n.k, !lk); if (n.i_ !== g.ic) { n.i_ = g.ic; F.clear(n.ic); F.toggle(n, 'ic', !!g.ic); if (g.ic) n.ic.appendChild(ui.icon(g.ic)); } F.put(n.n, g.n); F.put(n.k, g.c === undefined ? '' : F.num(g.c)); F.toggle(n, 'act', g.id === o.active()); } });
  };
  /* Panel de grupos con las medidas del menú principal: tan alto como haga falta, hasta seis filas, y centrado */
  function groupMenu(active, shut) { return F.groupList({ x: 23, y: 164, w: 496, h: 552, ih: 92, gap: 8, cls: 'mn', active: active, shut: shut || function (g) { return F.src.closed(g.id); } }); }
  function fitTo(box, list, head, ih) { var n = Math.min(list.fit, list.items.length), h = head + n * ih + 24; list.el.style.height = n * ih + 'px'; box.style.height = h + 'px'; box.style.top = Math.round((1080 - h) / 2) + 'px'; }
  function countOf(l) { return l.items.length > l.fit ? F.num(l.i + 1) + ' de ' + F.num(l.items.length) : ''; }
  /* Panel que se abre a la izquierda en Directo, Películas y Series. Va fuera de «s.body»: al abrirse solo se desenfoca lo de detrás */
  F.groupPanel = function (s, out, active, shut) {
    var o = {}, veil = el('div', 'fill over'), gp = el('div', 'groups pn'), h = el('h2', 'cut'), c = el('div', 'pos'), gl = o.list = groupMenu(active, shut);
    function show(on) { gp.classList.remove('swp'); if (!on && s.over) { ui.bye(veil); ui.bye(gp); } F.show(gp, on); F.show(veil, on); s.over = on ? gp : null; ui.rail.away(on); ui.soft(); }
    add(gp, h, c, gl.el); add(out, s.body, veil, gp); F.show(veil, false); F.show(gp, false);
    o.count = function () { c.textContent = countOf(gl); };
    o.open = function (title, items, at) { h.textContent = title; gl.set(items, at); fitTo(gp, gl, 164, 92); o.count(); show(true); gl.focus(true); };
    o.close = function () { show(false); gl.focus(false); };
    /* El menú principal ocupa el sitio de los grupos: se apartan y vuelven con él */
    o.rail = function () { gl.focus(false); gp.classList.add('swp'); ui.bye(gp); F.show(gp, false); ui.rail.enter(); };
    o.back = function () { F.show(gp, true); gl.focus(true); };
    o.move = function (k) { if (k === 'up') gl.move(-1); else if (k === 'down') gl.move(1); else if (k === 'chup') gl.page(-1); else if (k === 'chdn') gl.page(1); else return false; o.count(); return true; };
    return o;
  };

  /* Entrada de número con el mando */
  var nb = '', nT = 0, nEl = null;
  F.digits = function (k, done) {
    if (!/^n\d$/.test(k)) return false;
    nb = (nb + k.charAt(1)).slice(-5);
    if (!nEl) { nEl = el('div', 'big'); nEl.style.zIndex = 9; document.getElementById('app').appendChild(nEl); }
    var n = +nb, all = F.src.channels('*'), f = all.filter(function (c) { return c.num === n; })[0];
    nEl.textContent = nb; nEl.appendChild(el('small', 'cut dim', f ? f.n : 'Sin canal'));
    clearTimeout(nT);
    nT = setTimeout(function () { nb = ''; nEl.parentNode.removeChild(nEl); nEl = null; if (f) done(f); }, 1600);
    return true;
  };

  F.toggleFav = function (c) {
    var u = F.store.user(F.src.pl.id), i = u.fav.indexOf(c.k);
    if (i >= 0) u.fav.splice(i, 1); else u.fav.push(c.k);
    F.store.saveUser(F.src.pl.id); ui.toast(i >= 0 ? 'Quitado de favoritos' : 'Añadido a favoritos');
    return i < 0;
  };
  F.favOpt = function (on, act) { return { ic: on ? 'star' : 'staro', n: on ? 'Quitar de favoritos' : 'Añadir a favoritos', act: act }; };
  F.isFav = function (c) { return F.store.user(F.src.pl.id).fav.indexOf(c.k) >= 0; };
  F.showProg = function (c, p) {
    var o = [], live = p[0] <= Date.now() && p[1] > Date.now();
    if (live) o.push({ ic: 'play', n: 'Ver ahora', act: function () { F.pin.channel(c, function () { pl.live(F.src.pl, c); F.app.go('play'); }); } });
    if (F.src.canArchive(c, p)) o.push({ ic: live ? 'rew' : 'play', n: live ? 'Ver desde el principio' : 'Ver programa', act: function () { F.pin.channel(c, function () { F.playArchive(c, p); }); } });
    if (p[0] > Date.now()) { var on = F.bell.has(c, p); o.push({ ic: 'bell', n: on ? 'Quitar el aviso' : 'Avisarme cuando empiece', act: function () { F.bell.set(c, p, !on); } }); }
    o.push({ ic: 'close', n: 'Cerrar' });
    ui.choose(p[2], o, F.dayName(p[0]) + ', ' + F.time(p[0]) + ' a ' + F.time(p[1]) + '. ' + (p[3] || ''));
  };

  /* Vistas de los canales y de la videoteca */
  F.VCH = [['guide', 'Guía por horas'], ['list', 'Lista'], ['grid', 'Cuadrícula']];
  F.VCA = [['', 'Como en directo'], ['list', 'Lista'], ['grid', 'Cuadrícula']];
  F.VVOD = [['posters', 'Carátulas'], ['small', 'Carátulas pequeñas'], ['list', 'Lista']];
  F.chooseView = function (key, opts, then) {
    ui.choose('Vista', opts.map(function (o) { return { n: o[1], art: F.sample(o[0] || F.store.set().vch), cur: F.store.set()[key] === o[0], act: function () { var p = {}; p[key] = o[0]; F.store.set(p); then(); } }; }));
  };

  F.screens.tv = function () {
    var s = { rail: 'tv' }, out = s.el = el('div', 'screen tv'), e = s.body = el('div', 'fill'), top = 0, col = 0, ft = 0, w0 = 0, zone = 'grid', rows = [], at = 0, lines = 0, NONE = [], i;
    /* Cuatro franjas negras dejan un hueco por el que asoma el vídeo. */
    [[0, 0, 1920, PY], [0, PY, 136, 360], [776, PY, 1144, 360], [0, PY + 360, 1920, 720 - PY]].forEach(function (r, i) { var m = el('div', 'mask m' + i); m.style.cssText = 'left:' + r[0] + 'px;top:' + r[1] + 'px;width:' + r[2] + 'px;height:' + r[3] + 'px'; e.appendChild(m); });
    /* Esquinas redondeadas del hueco */
    [[136, PY, '100% 100%'], [748, PY, '0 100%'], [136, PY + 332, '100% 0'], [748, PY + 332, '0 0']].forEach(function (c, i) { var m = el('div', 'cnr k' + i); m.style.cssText = 'left:' + c[0] + 'px;top:' + c[1] + 'px'; e.appendChild(m); });
    /* El vídeo va en otro plano y no se puede desenfocar: con un menú abierto lo cubre una mancha con los colores del logo del canal */
    var glow = null;
    s.under = function (g) {
      var c = pl.mode === 'live' && pl.item, u = c && c.l; if (!c) return;
      g.globalAlpha = 1; g.fillStyle = document.body.classList.contains('day') ? '#c3c6cd' : '#1c1c1e'; g.fillRect(136, PY, 640, 360); if (!u) return;          /* en claro, claro: el menú va encima con letra oscura */
      if (!glow || glow.u !== u) { glow = new Image(); glow.u = u; glow.onload = function () { if (glow === this) F.frost.again(s); }; F.wire.img(u, function (v) { if (v && glow.u === u) glow.src = v; }); return; }
      if (glow.complete && glow.naturalWidth) { var t = el('canvas'); t.width = 12; t.height = 7; t.getContext('2d').drawImage(glow, 0, 0, 12, 7); g.globalAlpha = 0.6; g.drawImage(t, 136, PY, 640, 360); g.globalAlpha = 1; }
    };
    var pv = el('div', 'pv'), msg = el('div', 'msg'); pv.appendChild(msg);
    var info = el('div', 'info'), iCh = el('div', 'ch cut'), iT = el('h1', 'two'), iM = el('div', 'tm dim'), iB = el('div', 'bar'), iBi = el('i'), iD = el('p', 'two'), tip = ui.tip('añadir a favoritos o cambiar la vista');
    iB.appendChild(iBi); add(info, iCh, iT, iM, iB, iD, tip);
    var clock = el('div', 'clock'), hours = el('div', 'hours'), hG = el('span', 'gname'), hN = el('span', 'cut'), hP = el('span', 'pos'), hs = [], nowp = el('span', 'nowp'), none = el('div', 'empty');
    none.style.cssText = 'left:136px;top:510px;width:1200px;font-size:34px';
    add(hG, ui.icon('chev'), hN, hP); hours.appendChild(hG); for (i = 0; i < 5; i++) { hs.push(el('span', 'dim')); hours.appendChild(hs[i]); }
    /* Firma: filete de latón en la hora actual, detrás de las filas para no tapar títulos */
    hours.appendChild(nowp); add(e, pv, info, clock, hours);
    for (i = 0; i < ROWS; i++) {
      var r = el('div', 'row'); r.style.top = (RY + i * RH) + 'px';
      r.c = el('div', 'chn'); r.no = el('div', 'no'); r.lg = ui.logo(); r.nm = el('div', 'nm two'); r.fv = ui.star(); r.lk = ui.lock(); r.mk = el('div', 'mk'); r.g = el('div');
      add(r.c, r.lg, r.fv, r.lk, r.nm, r.mk, r.no); add(r, r.c, r.g); e.appendChild(r); rows.push(r);
    }
    e.appendChild(none);
    /* Lista y cuadrícula: mismo hueco que la guía */
    function near(c, now) { var l = progs(c), k; for (k = 0; k < l.length; k++) if (l[k][0] > now) return l[k]; return null; }
    function tile(n) { n.lg = ui.logo(); n.lk = ui.lock(); n.fv = ui.star(); n.no = el('div', 'no'); n.nm = el('div', 'nm cut'); n.pg = el('div', 'pg cut dim'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); n.nx = el('div', 'nx cut dim'); add(n, n.lg, n.fv, n.lk, n.no, n.nm, n.pg, n.b, n.nx); }
    function fill(n, c) {
      var now = Date.now(), p = F.epg.at(c, now), x = near(c, now), on = !!playing(c);
      ui.setLogo(n.lg, c.l, c.n); ui.setOn(n.no, on); marks(n, c); F.put(n.nm, c.n); F.toggle(n, 'play', on);
      F.put(n.pg, p ? p[2] : F.epg.loading(c) ? 'Cargando guía…' : 'Sin información'); F.show(n.b, !!p); if (p) n.bi.style.width = (now - p[0]) / (p[1] - p[0]) * 100 + '%';
      F.put(n.nx, x ? F.time(x[0]) + '  ' + x[2] : '');
    }
    var vws = { list: new ui.VList({ x: 136, y: RY, w: 1744, h: RH * ROWS, ih: RH, gap: 8, cls: 'cl', make: tile, fill: fill }), grid: new ui.VList({ x: 136, y: RY, w: 1756, h: 588, ih: 196, cols: 5, gap: 12, gapx: 12, cls: 'ct', make: tile, fill: fill }) };
    add(e, vws.list.el, vws.grid.el);
    function vw() { return vws[F.store.set().vch]; }
    var gm = F.groupPanel(s, out, function () { return zap.gid; }), gl = gm.list;

    /* La guía arranca unos minutos antes de ahora: así lo que se está emitiendo tiene sitio para su título */
    function base() { return Math.floor((Date.now() - 48e4) / 3e5) * 3e5; }
    function cur() { return zap.list[zap.i]; }
    function progs(c) { return F.epg.of(c) || NONE; }
    function sel(c) {                        /* programa enfocado */
      var l = progs(c), t = col ? ft : Date.now(), k;
      for (k = 0; k < l.length; k++) if (l[k][1] > t) return l[k][0] <= t || col ? l[k] : null;
      return null;
    }
    /* Dos líneas solo si la palabra más larga cabe entera; si no, una con puntos suspensivos */
    function fits(txt, w) { return txt.split(/\s+/).every(function (x) { return x.length * 14.5 <= w; }); }
    function cell(r, from, to, txt, cls) {
      var a = Math.max(0, (from - w0) / SPAN * GW), b = Math.min(GW, (to - w0) / SPAN * GW), w = b - a - 6; if (w < 5) return null;
      var d = el('div', 'pr' + cls + (from < w0 ? ' lcut' : '') + (to > w0 + SPAN ? ' rcut' : '')); if (w > 96) d.appendChild(el('span', fits(txt, w - 34) ? 'two' : 'cut', txt));
      d.style.left = GX + a + 'px'; d.style.width = w + 'px'; r.g.appendChild(d); return d;
    }
    /* Los programas de una fila. Se rehacen solo si cambia lo que se ve: otra programación, otra hora de inicio, o uno que empieza o acaba. Con el paso del tiempo solo crece la barra */
    function cells(r, c, p, now) {
      var l = progs(c), n = 0, end = w0, k, q, d, lv, wait;
      for (k = 0; k < l.length; k++) { q = l[k]; if (q[1] > w0 && q[0] < w0 + SPAN) n += q[0] > now ? 1 : q[1] > now ? 1e3 : 1e6; }
      wait = !n && F.epg.loading(c);
      if (r.l !== l || r.w0 !== w0 || r.n !== n || r.wait !== wait) {
        r.l = l; r.w0 = w0; r.n = n; r.wait = wait; r.ds = []; r.pb = null; F.clear(r.g);
        for (k = 0; k < l.length; k++) {
          q = l[k]; if (q[1] <= w0 || q[0] >= w0 + SPAN) continue;
          if (q[0] - end > 6e4) cell(r, end, q[0], '', ' gap');
          lv = q[0] <= now && q[1] > now; d = cell(r, q[0], q[1], q[2], lv ? ' now' : q[1] <= now ? ' past' : ''); end = q[1];
          if (d) { d.q = q; r.ds.push(d); if (lv) { r.pb = el('i'); r.pb.q = q; d.appendChild(r.pb); } }
        }
        if (end === w0) cell(r, w0, w0 + SPAN, wait ? 'Cargando guía…' : 'Sin información', ' gap'); else if (w0 + SPAN - end > 6e4) cell(r, end, w0 + SPAN, '', ' gap');
      }
      r.ds.forEach(function (x) { F.toggle(x, 'sel', x.q === p); }); if (r.pb) F.css(r.pb, 'width', Math.max(0, Math.round((now - Math.max(r.pb.q[0], w0)) / SPAN * GW)) + 'px');
    }
    /* Al desplazarse, las filas que siguen a la vista cambian de sitio: no se vuelven a pintar ni a cargar sus logos */
    function roll() { var d = top - at; at = top; if (!d || Math.abs(d) >= ROWS) return; rows = rows.slice(d).concat(rows.slice(0, d)); rows.forEach(function (r, j) { r.style.top = RY + j * RH + 'px'; }); }
    function draw() {
      var now = Date.now(), n = zap.list.length, j;
      if (zap.i < top) top = zap.i; if (zap.i >= top + ROWS) top = zap.i - ROWS + 1;
      top = F.clamp(top, 0, Math.max(0, n - ROWS)); roll();
      var v = vw(); F.put(clock, F.time(now));
      F.show(vws.list.el, v === vws.list && n > 0); F.show(vws.grid.el, v === vws.grid && n > 0);
      F.put(hN, zap.name()); F.put(hP, n ? F.num(zap.i + 1) + ' de ' + F.num(n) : '');
      var nx = GX + (now - w0) / SPAN * GW, inW = !v && now >= w0 && now < w0 + SPAN, t = Math.ceil(w0 / HALF) * HALF;
      F.show(nowp, inW); F.put(nowp, F.time(now)); F.css(nowp, 'left', Math.round(nx) + 'px');
      for (j = 0; j < 5; j++, t += HALF) {
        var tx = GX + (t - w0) / SPAN * GW, ok = !v && t < w0 + SPAN - 4e5 && !(inW && Math.abs(tx - nx) < 120);
        F.show(hs[j], ok); F.css(hs[j], 'left', Math.round(tx) + 'px'); F.put(hs[j], (F.dayName(t) === 'Hoy' || (j && F.dayName(t) === F.dayName(t - HALF)) ? '' : F.dayName(t) + ' ') + F.time(t));
      }
      if (v) { v.focus(zone === 'grid'); v.sync(zap.list, zap.i); }
      for (j = 0; j < ROWS; j++) {
        var r = rows[j], c = v ? null : zap.list[top + j]; F.show(r, !!c); if (!c) continue;
        var on = top + j === zap.i, foc = on && zone === 'grid';
        ui.setOn(r.no, !!playing(c)); marks(r, c); F.put(r.nm, c.n); ui.setLogo(r.lg, c.l, c.n);
        if (r.a !== !!c.a) { r.a = !!c.a; F.toggle(r, 'na', !r.a); F.clear(r.mk); if (c.a) r.mk.appendChild(ui.icon('back')); }
        F.toggle(r, 'play', !!playing(c)); F.toggle(r.c, 'sel', foc && !col); F.toggle(r.c, 'soft', on && !(foc && !col));
        cells(r, c, foc && col ? sel(c) : null, now);
      }
      F.show(none, !n); if (!n) none.textContent = zap.gid === 'fav' ? 'Sin favoritos. Mantén pulsado OK sobre un canal para añadirlo.' : zap.gid === 'recent' ? 'Aquí aparecerán los últimos canales vistos.' : 'Este grupo está vacío.';
      F.show(hours, n > 0);
      var ch = cur(); F.show(info, !!ch); if (!ch) return;
      var p = sel(ch), lv, q;
      F.put(iCh, ch.n + (playing(ch) && (q = F.quality()) ? '  \u2022  ' + q : ''));
      if (F.put(iT, p ? p[2] : F.epg.loading(ch) ? 'Cargando guía…' : 'Sin información del programa')) lines = 0;
      lv = p && p[0] <= now && p[1] > now;
      F.put(iM, p ? (F.dayName(p[0]) === 'Hoy' ? '' : F.dayName(p[0]) + ', ') + F.time(p[0]) + ' a ' + F.time(p[1]) + (lv ? ', quedan ' + Math.ceil((p[1] - now) / 6e4) + ' min' : '') : '');
      F.show(iB, !!lv); if (lv) iBi.style.width = (now - p[0]) / (p[1] - p[0]) * 100 + '%';
      F.put(iD, p ? p[3] || '' : ''); if (!lines) { lines = iT.offsetHeight; F.css(iD, 'webkitLineClamp', lines > 70 ? '2' : '3'); }          /* medir el título cuesta: solo si cambia */
    }
    function status() {
      var t = { idle: 'Elige un canal', opening: 'Abriendo ' + (pl.item ? pl.item.n : '') + '…', buffering: 'Cargando…', retry: pl.err + '. Reintentando…', error: pl.err }[pl.state];
      F.show(msg, !!t && pl.state !== 'buffering'); F.put(msg, t);
    }
    function tune(c, full) { F.pin.channel(c, function () { put(c, full); }); }
    function put(c, full) {
      if (!playing(c) || pl.state === 'error' || pl.state === 'idle') pl.live(F.src.pl, c); else full = true;
      if (full || F.store.set().okFull) F.app.go('play'); else draw();
    }
    var gBack = false;                      /* grupos abiertos con Atrás: otro Atrás sigue hacia el menú y la salida */
    function openGroups() {
      var g = F.src.liveGroups(), at = 0; g.forEach(function (x, k) { if (x.id === zap.gid) at = k; });
      zone = 'groups'; gm.open(F.src.pl.name, g, at); draw();
    }
    function closeGroups() { zone = 'grid'; gm.close(); draw(); }
    function pick(g) { if (g.id === 'past') { closeGroups(); return F.openCarta(); } F.openGroup(g, function () { zap.group(g.id); top = Math.max(0, zap.i - 2); col = 0; w0 = base(); closeGroups(); }); }
    function shift(p) { var n = Date.now(); if (p[0] <= n && p[1] > n) { w0 = base(); ft = n; return; } if (p[0] < w0) w0 = Math.floor(p[0] / HALF) * HALF; else if (p[0] >= w0 + SPAN - HALF) w0 = Math.floor(p[0] / HALF) * HALF - HALF / 2; ft = Math.max(p[0], w0) + 1; }

    function menu(c) {
      var o = [F.favOpt(F.isFav(c), function () { F.toggleFav(c); if (zap.gid === 'fav') zap.group('fav', c.k); draw(); })];
      if (zap.gid === 'fav' && zap.list.length > 1) o.push({ ic: 'updown', n: 'Ordenar favoritos', act: function () { F.app.go('order'); } });
      var g = zap.gid !== 'fav' && !F.src.kid() && F.src.groupOf(c); if (g && g.c > 1) o.push({ ic: 'updown', n: 'Ordenar el grupo', v: g.n, act: function () { F.sortChans(g); } });
      if (c.a) o.push({ ic: 'back', n: 'Ver programas anteriores', act: function () { F.showArchive(c); } });
      var p = sel(c); if (p) o.push({ ic: 'info', n: 'Detalles del programa', act: function () { F.showProg(c, p); } });
      if (!F.src.kid()) o.push(F.pin.option('c/' + c.k, function () { zap.group(zap.gid, c.k); draw(); }));
      o.push({ ic: 'grid', n: 'Cambiar la vista', v: F.VCH.filter(function (x) { return x[0] === F.store.set().vch; })[0][1], act: function () { F.chooseView('vch', F.VCH, function () { col = 0; w0 = base(); top = Math.max(0, zap.i - 2); draw(); }); } });
      ui.choose(c.n, o);
    }
    function gmenu(g) {
      if (/^(fav|recent|past|\*)$/.test(g.id) || F.src.kid()) return;
      ui.choose(g.n, (g.c > 1 ? [{ ic: 'updown', n: 'Ordenar sus canales', act: function () { F.sortChans(g); } }] : []).concat(F.pin.option('g/' + g.id, function () { if (F.src.closed(zap.gid)) zap.group('*'); openGroups(); }), { ic: 'hide', n: 'Ocultar este grupo', act: function () { F.grp.hide([g.id], true); if (zap.gid === g.id) zap.group('*'); openGroups(); ui.toast('Grupo oculto. Puedes mostrarlo en Ajustes'); } }, { ic: 'list', n: 'Gestionar grupos', act: function () { F.app.go('groups', { kind: 'live' }); } }, { n: 'Cancelar' }));
    }

    s.key = function (k) {
      var c = cur(), l, p, j;
      if (zone === 'groups') {
        if (gm.move(k)) return;
        if (k === 'ok' || k === 'right') pick(gl.cur()); else if (k === 'hold') gmenu(gl.cur());
        else if (k === 'left' || k === 'back' && gBack) gm.rail(); else if (k === 'back') closeGroups();
        return;
      }
      if (F.digits(k, function (f) { if (zap.list.indexOf(f) < 0) zap.group('*', f.k); else zap.i = zap.list.indexOf(f); tune(f); draw(); })) return;
      var v = vw();
      if (v && c && /^(left|right|up|down|chup|chdn)$/.test(k) && !(k === 'left' && zap.i % v.cols === 0)) {
        if (v.items !== zap.list || v.i !== zap.i) v.sync(zap.list, zap.i); if (k === 'left' || k === 'right') v.side(k === 'left' ? -1 : 1); else if (k === 'up' || k === 'down') v.move(k === 'up' ? -1 : 1); else v.page(k === 'chup' ? -1 : 1);
        zap.i = v.i; return draw();
      }
      if (k === 'left' && !col || k === 'chlist') { gBack = false; return openGroups(); }
      if (k === 'back') { if (col) { col = 0; w0 = base(); return draw(); } gBack = true; return openGroups(); }
      if (!c) return;
      if (k === 'up' || k === 'down' || k === 'chup' || k === 'chdn') {
        var d = { up: -1, down: 1, chup: -ROWS, chdn: ROWS }[k], t = F.clamp(zap.i + d, 0, zap.list.length - 1);
        if (t === zap.i) return; zap.i = t; if (Math.abs(d) > 1) top += d; return draw();
      }
      if (k === 'right') {
        l = progs(c); if (!l.length) return;
        if (!col) { p = null; for (j = 0; j < l.length; j++) if (l[j][1] > Date.now()) { p = l[j]; break; } if (!p) return; col = 1; w0 = base(); shift(p); return draw(); }
        p = sel(c); j = l.indexOf(p); if (j < 0 || !l[j + 1]) return; shift(l[j + 1]); return draw();
      }
      if (k === 'left') {
        l = progs(c); p = sel(c); j = l.indexOf(p) - 1; p = l[j];
        if (p && (p[1] > Date.now() || F.src.canArchive(c, p))) shift(p); else { col = 0; w0 = base(); }
        return draw();
      }
      if (k === 'ok') {
        p = col ? sel(c) : null;
        if (p && (p[0] > Date.now() || p[1] <= Date.now())) return F.showProg(c, p);
        return tune(c);
      }
      if (k === 'hold' || k === 'yellow') return menu(c);
      if (k === 'info') { p = sel(c); if (p) F.showProg(c, p); return; }
      if (k === 'stop') { pl.stop(); return draw(); }
      if (k === 'play' || k === 'playpause') return tune(c, true);
      if (k === 'guide') { w0 = base(); col = 0; draw(); }
    };
    s.railBack = function () { if (zone === 'groups') gm.back(); else draw(); };
    s.enter = function (a) {
      gm.close(); zone = 'grid'; col = 0; w0 = base();
      pl.rect(136, PY, 640, 360);
      if (!F.src.pl) return;
      if (!a.fresh && s.src === F.src.live && zap.gid === 'fav') zap.group('fav', zap.list[zap.i] && zap.list[zap.i].k);          /* puede venir de ordenarlos */
      if (a.fresh || s.src !== F.src.live) { s.src = F.src.live; var last = F.store.last(F.src.pl.id); zap.group(F.src.closed(zap.gid) ? '*' : zap.gid, last); if (!zap.list.length) zap.group('*', last); }
      else if (s.sign !== F.grp.sign()) { var had = cur(); zap.group(F.src.closed(zap.gid) ? '*' : zap.gid, had && had.k); }      // se ha ocultado, bloqueado o abierto algo
      s.sign = F.grp.sign();
      top = Math.max(0, zap.i - 2);
      if (pl.mode !== 'live') { if (pl.mode) pl.stop(); var nap = F.nap.slept; F.nap.slept = false; if (!nap && F.store.set().resumeLast && F.store.last(F.src.pl.id) && cur() && cur().k === F.store.last(F.src.pl.id) && F.src.free(cur())) pl.live(F.src.pl, cur()); }
      status(); draw();
    };
    s.leave = function (to) { if (to !== 'play') pl.stop(); };
    s.tick = function () { if (!col && w0 < base()) w0 = base(); draw(); };
    function act() { return F.app.screen === s; }
    F.on('epg', function () { if (act()) draw(); });
    F.on('player', function () { if (act()) { status(); draw(); } });
    /* Un perfil infantil recién puesto deja de ver lo que no es suyo */
    F.on('user', function () { if (act()) { var c = cur(); if (pl.mode === 'live' && F.src.kid() && !F.src.free(pl.item)) pl.stop(); zap.group(F.src.closed(zap.gid) ? '*' : zap.gid, c && c.k); draw(); } });
    F.on('source', function () { if (act()) { var c = cur(); s.src = F.src.live; zap.group(zap.gid, c && c.k); draw(); } });
    return s;
  };

  /* ---- Pantalla completa ---- */
  var LANG = { spa: 'Español', es: 'Español', esp: 'Español', cas: 'Español', eng: 'Inglés', en: 'Inglés', por: 'Portugués', pt: 'Portugués', glg: 'Gallego', gl: 'Gallego', cat: 'Catalán', ca: 'Catalán', eus: 'Euskera', baq: 'Euskera', eu: 'Euskera', fra: 'Francés', fre: 'Francés', fr: 'Francés', deu: 'Alemán', ger: 'Alemán', de: 'Alemán', ita: 'Italiano', it: 'Italiano', jpn: 'Japonés', ja: 'Japonés',
    ron: 'Rumano', rum: 'Rumano', ro: 'Rumano', nld: 'Neerlandés', dut: 'Neerlandés', nl: 'Neerlandés', swe: 'Sueco', sv: 'Sueco', nor: 'Noruego', nob: 'Noruego', no: 'Noruego', dan: 'Danés', da: 'Danés', fin: 'Finés', fi: 'Finés', pol: 'Polaco', pl: 'Polaco', rus: 'Ruso', ru: 'Ruso', ukr: 'Ucraniano', uk: 'Ucraniano', ces: 'Checo', cze: 'Checo', cs: 'Checo', hun: 'Húngaro', hu: 'Húngaro', ell: 'Griego', gre: 'Griego', el: 'Griego', tur: 'Turco', tr: 'Turco', ara: 'Árabe', ar: 'Árabe', heb: 'Hebreo', he: 'Hebreo', hin: 'Hindi', hi: 'Hindi', zho: 'Chino', chi: 'Chino', zh: 'Chino', kor: 'Coreano', ko: 'Coreano', tha: 'Tailandés', th: 'Tailandés', vie: 'Vietnamita', vi: 'Vietnamita', ind: 'Indonesio', id: 'Indonesio', bul: 'Búlgaro', bg: 'Búlgaro', hrv: 'Croata', hr: 'Croata', slk: 'Eslovaco', slo: 'Eslovaco', sk: 'Eslovaco', isl: 'Islandés', ice: 'Islandés', is: 'Islandés', qaa: 'Versión original', mul: 'Varios idiomas' };
  F.langName = function (c) { c = String(c || '').toLowerCase(); return LANG[c] || (c && c !== 'und' ? c : ''); };
  F.langMatch = function (c, want) { return F.langName(c) === F.langName(want); };
  var ASPECT = [['fit', 'Original'], ['fill', 'Llenar la pantalla'], ['auto', 'Automática de la TV']];
  F.ASPECT = ASPECT; F.ASART = { fit: 'fit', fill: 'fill', auto: 'tvauto' };

  function res(v) { return v.h >= 2000 ? '4K' : v.h + (v.inter ? 'i' : 'p'); }
  function fps(v) { return v.fps ? String(v.fps).replace('.', ',') + ' fps' : ''; }
  F.fpsText = function (v) { return fps(v) || (pl.fpsState === 'busy' ? 'midiendo fps…' : 'fps sin medir'); };
  F.quality = function () { var v = pl.state === 'playing' || pl.state === 'paused' || pl.state === 'buffering' ? pl.video() : null; return v ? [res(v), F.fpsText(v)].join(' \u2022 ') : ''; };

  F.screens.play = function () {
    var s = { video: true }, e = s.el = el('div', 'screen'), panel = null, hideT = 0, mode = 'live', focus = null, live = true, target = null, seekT = 0, last = 0, ep = null;
    var osd = el('div', 'hud'), lg = ui.logo('night'), t0 = el('div', 't0 cut'), t1 = el('div', 't1 cut'), t2 = el('div', 't2 cut'), clk = el('div', 'clk'), cd = el('span'), ct = document.createTextNode(''), p1 = el('div', 'pills hi'), p2 = el('div', 'pills lo');
    var sk = el('div', 'seek'), a0 = el('span'), a1 = el('span'), sb = el('div', 'bar'), sbi = el('i'), dot = el('div', 'dot'), acts = el('div', 'acts'), gs = ['l', 'm', 'r'].map(function (c) { return el('div', 'g ' + c); }), tip = el('div', 'tip'), fa = new ui.Focus(acts), lag = false, secT = 0;
    add(clk, cd, ct); sb.appendChild(sbi); a1.className = 'r'; add(sk, a0, a1, sb, dot); add(acts, gs[0], gs[1], gs[2]); add(osd, el('div', 'sh up'), el('div', 'sh dn'), lg, t0, t1, t2, clk, p1, p2, sk, tip, acts);
    var state = el('div', 'state'), stx = el('div'), ebs = el('p'), bad = 0, subs = el('div', 'subs'), ntc = el('div', 'ntc', 'La reproducción se parará en 1 minuto. Pulsa OK para seguir viendo'); add(state, stx, ebs); F.show(ntc, false);
    var side = el('div', 'side'), sh = el('h2', 'cut'), sp = el('div', 'pos');
    var cl = new ui.VList({ x: 24, y: 96, w: 752, h: 880, ih: 97, gap: 3, cls: 'chr',
      make: function (n) { n.no = el('div', 'no'); n.lg = ui.logo(); n.fv = ui.star(); n.lk = ui.lock(); n.nm = el('div', 'nm cut'); n.pg = el('div', 'pg cut dim'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); add(n, n.no, n.lg, n.fv, n.lk, n.nm, n.pg, n.b); },
      fill: function (n, c) { var now = Date.now(), p = F.epg.at(c, now); ui.setOn(n.no, !!playing(c)); marks(n, c); ui.setLogo(n.lg, c.l, c.n); F.put(n.nm, c.n); F.put(n.pg, p ? p[2] : ''); F.toggle(n, 'one', !p); F.show(n.b, !!p); if (p) n.bi.style.width = (now - p[0]) / (p[1] - p[0]) * 100 + '%'; F.toggle(n, 'play', !!playing(c)); } });
    var gl = groupMenu(function () { return zap.gid; });
    add(side, sh, sp, cl.el, gl.el); add(e, subs, osd, state, ntc, side);

    function show(p, keep) {
      if ((panel === 'list' || panel === 'groups') && !p) ui.bye(side);
      panel = p; F.toggle(document.body, 'hudon', p === 'osd'); F.show(osd, p === 'osd'); F.show(side, p === 'list' || p === 'groups'); F.show(cl.el, p === 'list'); F.show(gl.el, p === 'groups');
      F.toggle(subs, 'up', p === 'osd'); clearTimeout(hideT); clearInterval(secT);
      if (p === 'osd') secT = setInterval(draw, 1000);
      if (p === 'osd') { draw(); if (!keep) hideT = setTimeout(hide, 5000); }
      if (p !== 'osd') { focus = null; fa.off(); }
    }
    function hide() { if (pl.state === 'paused') { hideT = setTimeout(hide, 5000); return; } show(null); }
    function stay() { clearTimeout(hideT); hideT = setTimeout(hide, focus ? 8000 : 5000); }

    function pills(box, l) {
      var key = JSON.stringify(l); if (box.key === key) return; box.key = key; F.clear(box);
      l.forEach(function (x) { var p = el('div', 'pill'); if (x.ic) p.appendChild(ui.icon(x.ic)); p.appendChild(document.createTextNode(x.t)); box.appendChild(p); });
    }
    function mbps(n) { return n ? (n >= 1e7 ? Math.round(n / 1e6) : (n / 1e6).toFixed(1).replace('.', ',')) + ' Mb/s' : ''; }
    function sound() { var a = pl.tracks('AUDIO').filter(function (t) { return t.on; })[0] || pl.tracks('AUDIO')[0]; return a ? { c: F.media.codec(a.c), ch: a.ch > 5 ? '5.1' : a.ch === 2 ? 'Estéreo' : a.ch === 1 ? 'Mono' : '', lang: F.langName(a.lang) } : null; }
    function dots() { return Array.prototype.filter.call(arguments, Boolean).join(' \u2022 '); }
    function tech() {
      var v = pl.state === 'opening' || pl.state === 'retry' ? null : pl.video(), n = F.media.net(), a = v && sound(), top = [];
      if (v) top.push({ t: dots(res(v), F.fpsText(v)) });
      if (n.type) top.push({ ic: n.type === 'Cable' ? 'cable' : 'wifi', t: dots(n.type, mbps(pl.rate())) });
      if (v && pl.job.via) top.unshift({ t: 'Alternativa: ' + pl.job.via.n.slice(0, 30) });
      pills(p1, top); pills(p2, v ? [{ t: dots(v.w + ' x ' + v.h, F.media.codec(v.c), a && a.c, a && a.ch) }] : []);
    }
    function draw() {
      var it = pl.item, j = pl.job, now = Date.now(), d, t, f, p, n; if (!it || !j) return;
      F.put(cd, F.date(now).replace(/\/\d\d(\d\d)$/, '/$1')); t = F.time(now); if (ct.nodeValue !== t) ct.nodeValue = t;
      tech(); F.toggle(osd, 'nolg', mode === 'vod');
      if (mode !== 'vod') { ui.setLogo(lg, it.l, it.n); F.put(t0, it.n); } else F.put(t0, it.title);
      if (live) {
        p = F.epg.at(it, now); n = F.epg.next(it, now);
        F.put(t1, p ? p[2] : 'Sin información del programa'); F.put(t2, n ? 'Después, a las ' + F.time(n[0]) + ': ' + n[2] : '');
        F.show(sk, !!p); if (!p) return;
        F.put(a0, F.time(p[0])); F.put(a1, F.time(p[1])); f = (now - p[0]) / (p[1] - p[0]);
      } else {
        F.show(sk, true);
        F.put(t1, mode === 'archive' ? j.prog[2] : it.sub || ''); F.put(t2, mode === 'archive' ? 'Emitido ' + F.dayName(j.prog[0]).toLowerCase() + ' a las ' + F.time(j.prog[0]) : '');
        d = pl.dur() || (mode === 'archive' ? j.prog[1] - j.prog[0] : 0); t = target !== null ? target : pl.time(); f = d ? F.clamp(t / d, 0, 1) : 0;
        F.put(a0, F.clock(t)); F.put(a1, d ? F.clock(d) : '');
      }
      sbi.style.width = f * 100 + '%'; dot.style.left = f * 1760 + 'px'; F.toggle(sk, 'foc', focus === 'seek');
    }
    /* Nombre del botón enfocado, justo encima */
    function label() {
      var c = focus === 'acts' && fa.cur; F.show(tip, !!c); if (!c) return;
      tip.textContent = c.tip; var r = c.getBoundingClientRect(), z = 1920 / (window.innerWidth || 1920), x = (r.left + r.right) / 2 * z, w = tip.offsetWidth;
      tip.style.left = F.clamp(x - w / 2, 80, 1840 - w) + 'px';
    }
    function buildActs() {
      var at = fa.cur && fa.cur.id_, it = pl.item, g = 0; gs.forEach(F.clear); fa.cur = null;
      function b(id, ic, t, f, cls) { var n = el('div', 'ib f' + (cls ? ' ' + cls : '')); n.id_ = id; n.tip = t; n.act = f; n.appendChild(ui.icon(ic)); gs[g].appendChild(n); }
      b('audio', 'volume', 'Audio', function () { tracks('AUDIO'); }); b('subs', 'cc', 'Subtítulos', function () { tracks('TEXT'); });
      if (mode !== 'vod') {
        b('recent', 'clock', 'Canales recientes', function () { zap.group('recent'); openList(); });
        b('fav', F.isFav(it) ? 'star' : 'staro', F.isFav(it) ? 'Quitar de favoritos' : 'Añadir a favoritos', function () { F.toggleFav(it); buildActs(); }, F.isFav(it) ? 'lit' : '');
      } else if (it.meta) {
        var on = F.vodFav.is(it.meta.kind, it.meta.it);
        b('fav', on ? 'star' : 'staro', on ? 'Quitar de favoritos' : 'Añadir a favoritos', function () { F.vodFav.toggle(it.meta.kind, it.meta.it); buildActs(); }, on ? 'lit' : '');
      }
      if (mode === 'vod') b('img', 'aspect', 'Imagen', picture);
      g = 1; var ps = pl.state === 'paused';
      b('rew', 'rew', live ? 'Ver desde el principio' : 'Retroceder', live ? fromStart : function () { jump(-1); }, 'bare' + (live && !startable() ? ' off' : ''));
      b('pp', ps ? 'play' : 'pause', ps ? 'Reanudar' : 'Pausar', playPause, 'pp');
      b('ffw', 'ffw', live ? 'Volver al directo' : 'Avanzar', live ? toLive : function () { jump(1); }, 'bare' + (live && !lag ? ' off' : ''));
      if (nextEp()) b('next', 'next', 'Siguiente episodio', playNext, 'nx'); if (mode === 'archive') b('next', 'next', 'Programa siguiente', nextProg, 'nx');
      g = 2; var kd = F.src.kinds;
      if (mode === 'archive') b('live', 'tv', 'Volver al directo', function () { tuneNow(it); });
      if (mode !== 'vod' && it.a) b('past', 'back', 'Programas anteriores', function () { F.showArchive(it); });
      if (mode !== 'vod') b('list', 'list', 'Lista de canales', openList);
      if (mode === 'vod' && (kd.movie || kd.series)) b('vod', 'movie', kd.movie ? 'Películas' : 'Series', function () { leaveTo(kd.movie ? 'movie' : 'series'); });
      if (F.src.live && F.src.live.length) b('guide', 'grid', 'Guía de TV', function () { if (live) F.app.back('tv'); else leaveTo('tv'); });
      b('more', 'gear', 'Más opciones', more);
      if (focus === 'acts') { var l = fa.all(); fa.set(l.filter(function (n) { return n.id_ === (at || 'pp'); })[0] || l.filter(function (n) { return n.id_ === 'pp'; })[0]); }
      label();
    }
    function leaveTo(n) { save(); pl.stop(); F.app.go(n); }
    function playPause() { if (live) { if (pl.state === 'error') return pl.retry(); lag = true; } pl.toggle(); buildActs(); draw(); }
    function startable() { var p = F.epg.at(pl.item, Date.now()); return p && F.src.canArchive(pl.item, p) ? p : null; }
    function fromStart() { var p = startable(); if (p) F.playArchive(pl.item, p); else ui.toast(pl.item.a ? 'Este programa aún no está disponible desde el principio' : 'Este canal no admite retroceso'); }
    function toLive() { if (!lag) return ui.toast('Ya se está reproduciendo en directo'); lag = false; pl.retry(); buildActs(); }
    function jump(d) { nudge(d, false, true); }
    function picture() { var now = pl.aspect || F.store.set().aspect; ui.choose('Imagen', ASPECT.map(function (x) { return { n: x[1], art: F.sample(F.ASART[x[0]]), cur: x[0] === now, act: function () { pl.setAspect(x[0]); } }; }), 'Así queda una película panorámica.'); }
    function more() {
      var it = pl.item, o = [{ ic: 'moon', n: 'Temporizador', v: F.nap.text(), act: F.nap.choose }, { ic: 'info', n: 'Información de la emisión', act: facts }], p = live && F.epg.at(it, Date.now());
      o.push({ ic: 'table', n: 'Medir fotogramas por segundo', v: pl.video() ? fps(pl.video()) : '', act: function () { ui.toast('Midiendo…'); pl.measure(function (r) { ui.toast(r ? String(r.fps).replace('.', ',') + ' fps' + (r.inter ? ', entrelazado' : '') : 'No disponible en esta emisión'); draw(); }); } });
      if (live) o.push({ ic: 'swap', n: 'Probar otra emisión', v: pl.job && pl.job.via ? 'En uso' : '', act: copies });
      if (mode !== 'vod') o.push({ ic: 'aspect', n: 'Imagen', act: picture });
      if (p) o.push({ ic: 'info', n: 'Detalles del programa', act: function () { F.showProg(it, p); } });
      if (mode !== 'vod' && it.a) o.push({ ic: 'back', n: 'Programas anteriores', act: function () { F.showArchive(it); } });
      o.push({ ic: 'gear', n: 'Ajustes', act: function () { leaveTo('settings'); } }); ui.choose('Más opciones', o);
    }
    function copies() {
      var j = pl.job, it = pl.item;
      F.src.copies(j.pl, it).then(function (l) {
        if (pl.item !== it) return; if (!l.length) return ui.toast('No hay emisiones alternativas para este canal');
        ui.choose('Emisiones alternativas', [{ n: it.n, v: 'Principal', cur: !j.via, act: function () { pl.useCopy(null); } }].concat(l.map(function (c) { return { n: c.ch.n, v: c.pl.id !== j.pl.id ? c.pl.name : '', cur: j.via === c.ch, act: function () { pl.useCopy(c); } }; })), 'Si la emisión falla, se cambia automáticamente.');
      });
    }
    function facts() {
      var j = pl.job, v = pl.video(), a = sound(), n = F.media.net(), u, l = [], late = false;
      if (!j) return;
      function row(k, x) { if (x) l.push([k, String(x).slice(0, 60)]); }
      u = j.urls[j.ui];
      row('Vídeo', v && dots(v.w + ' x ' + v.h, F.media.codec(v.c))); row('Fotogramas', v && (fps(v) ? fps(v) + (v.inter ? ', entrelazado' : '') : pl.fpsState === 'no' && pl.fpsWhy === 'deny' ? 'Sin medir: solo admite una conexión' : F.fpsText(v)));
      row('Audio', a && dots(a.c, a.ch, a.lang)); row('Formato', /\.m3u8/.test(u) ? 'HLS' : (/\.(\w{2,4})(\?|$)/.exec(u) || [0, 'ts'])[1].toUpperCase());
      row('Red', n.type); row('Conexión', F.wire.on((j.sp || j.pl).id) && 'WireGuard'); row('Último fallo', pl.code && 'HTTP ' + pl.code); row('Velocidad de bajada', mbps(pl.rate()) || 'No disponible');
      row('Servidor', (/^https?:\/\/([^\/:]+)/i.exec(u) || [])[1]); row('User-Agent', j.ua || 'Predeterminado');
      function open(c) { if (late || !act() || pl.job !== j) return; late = true; if (c) row('Conexiones de la cuenta', c.act + (c.max ? ' de ' + c.max : '') + ' en uso'); ui.facts('Información de la emisión', l); }
      F.media.account(j.pl).then(open); setTimeout(open, 2500);
    }
    function tracks(k) {
      var l = pl.tracks(k), o, au = k === 'AUDIO', net = !au && mode === 'vod' && F.extra.osub() && pl.item.meta;
      if (!l.length && !net) return ui.toast(au ? 'Esta emisión no informa de pistas de audio' : 'Esta emisión no tiene subtítulos de texto');
      o = l.map(function (t, i) { return { n: F.langName(t.lang) || 'Pista ' + (i + 1), v: t.info, cur: au ? t.on : !ns && pl.subOn && pl.subId === t.id, act: function () { if (!au) noNet(); if (au) { if (!pl.setAudio(t.id)) ui.toast('La TV no pudo cambiar el audio'); } else { pl.subId = t.id; if (!pl.setSub(t.id)) ui.toast('La TV no pudo activar los subtítulos'); } } }; });
      if (!au) o.unshift({ n: 'Desactivados', cur: !pl.subOn && !ns, act: function () { noNet(); pl.setSub(null); } });
      if (net) { o.push({ n: 'Buscar en internet', v: ns ? 'En uso' : '', cur: !!ns, act: findSubs }); if (ns) o.push({ n: 'Ajustar el tiempo', v: shiftText(), act: shift }); }
      ui.choose(au ? 'Audio' : 'Subtítulos', o);
    }
    /* Subtítulos de OpenSubtitles: valen para el vídeo con el que se descargaron */
    var ns = null, nT = 0;
    function noNet() { ns = null; clearInterval(nT); subs.textContent = ''; }
    function shiftText() { return !ns || !ns.d ? 'Sin ajuste' : (ns.d > 0 ? '+' : '−') + (Math.abs(ns.d) / 1000).toFixed(1).replace('.', ',') + ' s'; }
    function paintSub() { if (!ns || ns.id !== (pl.item && pl.item.id)) return noNet(); var t = F.extra.subAt(ns.l, pl.time() - ns.d); if (t !== ns.was) subs.textContent = ns.was = t; }
    function shift() {
      if (!ns) return; var o; function by(n) { return function () { ns.d += n; paintSub(); shift(); }; }
      o = ui.choose('Ajustar el tiempo', [{ n: 'Más tarde', v: '+0,5 s', act: by(500) }, { n: 'Antes', v: '−0,5 s', act: by(-500) }, { n: 'Más tarde', v: '+5 s', act: by(5000) }, { n: 'Antes', v: '−5 s', act: by(-5000) }, { n: 'Sin ajuste', act: function () { ns.d = 0; paintSub(); } }], 'Ahora: ' + shiftText() + '.'); return o;
    }
    function findSubs() {
      var it = pl.item, wait = true, w; if (!it || !it.meta) return;
      w = ui.choose('Subtítulos de internet', [{ n: 'Cancelar', act: function () { wait = false; } }], 'Buscando…', function () { wait = false; });
      F.extra.subs(it.meta.kind, it.meta.it, it.ep).then(function (l) {
        if (!wait || !act() || pl.item !== it) return; ui.pop(w); if (!l.length) return ui.toast('No hay subtítulos en español ni en inglés');
        ui.choose('Subtítulos de internet', l.map(function (h) { return { n: h.n || 'Sin nombre', v: [F.langName(h.lang), h.auto ? 'automático' : '', h.deaf ? 'para sordos' : ''].filter(Boolean).join(', '), cur: !!ns && ns.h === h.id, act: function () {
          ui.toast('Descargando…'); F.extra.sub(h).then(function (x) { if (pl.item !== it) return; pl.setSub(null); ns = { id: it.id, h: h.id, l: x, d: 0, was: '' }; clearInterval(nT); nT = setInterval(paintSub, 200); ui.toast('Subtítulos puestos'); }, bad);
        } }; }));
      }, function (e) { if (!wait) return; ui.pop(w); bad(e); });
      function bad(e) { F.log('OpenSubtitles', e); ui.toast(e.status === 401 || e.status === 403 ? 'OpenSubtitles no acepta tu clave' : e.message); }
    }
    function pos() { sp.textContent = countOf(panel === 'list' ? cl : gl); }
    function fitSide() { var g = panel === 'groups'; F.toggle(side, 'gr', g); fitTo(side, g ? gl : cl, g ? 164 : 96, g ? 92 : 97); pos(); }
    function openList() { if (!zap.list.length) zap.group('*'); sh.textContent = zap.name(); var at = zap.i; zap.list.forEach(function (c, i) { if (playing(c)) at = i; }); show('list'); cl.set(zap.list, at); cl.focus(true); fitSide(); }
    function openGroups() { var g = F.src.liveGroups(), at = 0; g.forEach(function (x, i) { if (x.id === zap.gid) at = i; }); sh.textContent = F.src.pl.name; show('groups'); gl.set(g, at); gl.focus(true); fitSide(); }
    function tune(c, i) { F.pin.channel(c, function () { zap.i = i; clearTimeout(s.zt); pl.live(F.src.pl, c); begin(); }); }
    /* El cambio espera un instante para poder pasar varios canales seguidos. */
    function step(d) {
      var n = zap.list.length; if (!n) return;
      n = nextFree(zap.list, zap.i, d); if (n < 0) return; zap.i = n; var c = zap.list[n];
      pl.item = c; show('osd'); clearTimeout(s.zt); s.zt = setTimeout(function () { lag = false; pl.live(F.src.pl, c); buildActs(); }, 350);
    }

    /* Vídeo bajo demanda */
    function nextEp() { return mode === 'vod' && pl.item && pl.item.queue ? pl.item.queue[pl.item.qi + 1] : null; }
    function playNext() { var n = nextEp(); if (!n) return; save(); F.playEp(pl.item.meta, pl.item.queue, pl.item.qi + 1, 0); begin(); }
    /* Archivo: al terminar un programa sigue el siguiente; al llegar al presente, el directo */
    function tuneNow(c) { pl.live(F.src.pl, c); begin(); }
    function nextProg() {
      var c = pl.item, p = pl.job.prog, over = pl.state === 'ended' ? pl.time() - (p[1] - p[0]) : 0;
      if (p[1] > Date.now() - 6e4) return tuneNow(c);
      /* Lo pedido lleva unos minutos de más por si el programa se retrasó: el siguiente empieza donde quedó este */
      pl.archive(F.src.pl, c, F.archiveNext(c, p), over > 0 && over < 6e5 ? over : 0); begin();
    }
    function save(done) {
      var it = pl.item; if (mode !== 'vod' || !it || !it.meta) return;
      var t = done ? 0 : pl.time(), d = pl.dur(), u = F.store.user(F.src.pl.id); if (!done && (t < 15000 || !d)) return;
      done = done || t / d > 0.94;
      u.prog[it.id] = { t: done ? 0 : t, d: d, at: Date.now(), done: done ? 1 : 0, k: it.meta.kind, it: it.meta.it, ep: it.ep };
      if (done) { var n = nextEp(); if (n && !u.prog[n.id]) u.prog[n.id] = { t: 0, d: 0, at: Date.now() + 1, k: it.meta.kind, it: it.meta.it, ep: { s: n.s, e: n.e } }; }
      F.store.saveUser(F.src.pl.id);
    }
    function nudge(d, rep, keep) {
      var now = Date.now(), st = F.store.set().seekStep * 1000; ep = rep || now - last < 300 ? (ep || 0) + 1 : 0; last = now;
      if (ep > 25) st *= 12; else if (ep > 12) st *= 6; else if (ep > 5) st *= 3;
      var D = pl.dur(); target = Math.max(0, (target === null ? pl.time() : target) + d * st); if (D) target = Math.min(target, D - 3000);
      if (!keep) { focus = 'seek'; fa.off(); } if (panel !== 'osd') show('osd'); stay(); draw(); label();
      clearTimeout(seekT); seekT = setTimeout(function () { var t = target; pl.seek(t, function () { target = null; }); setTimeout(function () { target = null; }, 2500); }, 600);
    }
    s.sleep = function () { save(); pl.stop(); if (live) F.app.back('tv'); else F.app.back(); };
    function exit() { save(); if (live && /^(search|football|home)$/.test(F.app.from())) { pl.stop(); F.app.back(); } else if (live) { F.app.back('tv'); } else { pl.stop(); F.app.back(); } }

    s.key = function (k, rep) {
      if (panel === 'list' || panel === 'groups') {
        var L = panel === 'list' ? cl : gl;
        if (k === 'up') L.move(-1); else if (k === 'down') L.move(1); else if (k === 'chup') L.page(-1); else if (k === 'chdn') L.page(1);
        else if (k === 'back' || (k === 'right' && panel === 'list')) show(null);
        else if (panel === 'list') { var c = cl.cur(); if (k === 'left') openGroups(); else if (k === 'ok' && c) { if (playing(c) && pl.state !== 'error') show(null); else tune(c, cl.i); } else if (k === 'hold' && c) { F.toggleFav(c); cl.draw(); } }
        else if (k === 'ok' || k === 'right') { if (gl.cur().id === 'past') return F.openCarta(); F.openGroup(gl.cur(), function () { zap.group(gl.cur().id); if (!zap.list.length) ui.toast('Este grupo está vacío'); else openList(); }); }
        return pos();
      }
      if (live && F.digits(k, function (f) { zap.group(zap.list.indexOf(f) < 0 ? '*' : zap.gid, f.k); tune(f, zap.i); })) return;
      if (F.nap.soon && k === 'ok' && focus !== 'acts') return F.nap.awake();
      if (pl.state === 'error' && focus !== 'acts') { if (k === 'ok') return bad ? copies() : pl.retry(); if (live && (k === 'right' && !bad || k === 'left' && bad)) { bad = k === 'right' ? 1 : 0; return status(); } }
      if (k === 'back') { if (panel) return show(null); return exit(); }
      if (k === 'stop') return exit();
      if (k === 'chup' || k === 'chdn') { if (live) step(k === 'chup' ? 1 : -1); return; }
      if (focus === 'acts') {
        stay();
        if (k === 'left' || k === 'right') { fa.move(k); label(); return; }
        if (k === 'ok') { fa.key('ok'); return; }
        if (k === 'up') { if (live) show(null); else { focus = 'seek'; fa.off(); draw(); label(); } return; }
        if (k === 'down') return show(null);
      }
      if (live) {
        if (k === 'up' || k === 'down') return step(k === 'up' ? 1 : -1);
        if (k === 'left' || k === 'chlist') return openList();
        if (k === 'ok') { focus = 'acts'; fa.cur = null; show('osd'); buildActs(); return stay(); }
        if (k === 'playpause' || (k === 'pause' && pl.state !== 'paused') || (k === 'play' && pl.state === 'paused')) { focus = 'acts'; fa.cur = null; show('osd'); playPause(); return stay(); }
        if (k === 'rw') return fromStart(); if (k === 'ff') return toLive();
        if (k === 'right' || k === 'info') { var p = F.epg.at(pl.item, Date.now()); if (panel === 'osd' && p) return F.showProg(pl.item, p); return show('osd'); }
        if (k === 'prech') { var r = F.store.user(F.src.pl.id).recent[1], o = r && F.src.byKey[r]; if (o) { zap.group(zap.list.indexOf(o) < 0 ? '*' : zap.gid, o.k); tune(o, zap.i); } return; }
        if (k === 'guide') return F.app.back('tv');
        if (k === 'yellow' || k === 'hold') return F.toggleFav(pl.item);
        return;
      }
      if (k === 'left' || k === 'right') return nudge(k === 'left' ? -1 : 1, rep);
      if (k === 'rw' || k === 'ff') { ep = 6; last = Date.now(); return nudge(k === 'rw' ? -1 : 1, true); }
      if (k === 'ok' || k === 'playpause') { pl.toggle(); focus = 'seek'; buildActs(); show('osd'); focus = 'seek'; draw(); return; }
      if (k === 'play') return pl.play(); if (k === 'pause') return pl.pause();
      if (k === 'next') return mode === 'archive' ? nextProg() : playNext();
      if (k === 'up' && panel === 'osd' && focus === 'seek') return show(null);
      if (k === 'up' || k === 'down' || k === 'info') { var was = panel === 'osd' && focus; buildActs(); show('osd', true); focus = was === 'seek' || (k === 'down' && panel !== 'osd') ? 'acts' : 'seek'; fa.cur = null; buildActs(); draw(); stay(); }
    };
    function status() {
      var st = pl.state, t = st === 'opening' && !live ? 'Abriendo…' : st === 'buffering' ? 'Cargando…' : st === 'retry' ? pl.err + '. Reintento ' + pl.tries + ' de ' + (pl.max - 1) : st === 'error' ? pl.err + '.' : '', er = st === 'error';
      F.show(state, !!t); stx.textContent = t; if (!er) bad = 0; F.show(ebs, er); F.clear(ebs); if (er) ['Reintentar'].concat(live ? ['Probar otra emisión'] : []).forEach(function (x, i) { ebs.appendChild(el('span', 'btn' + (i === bad ? ' sel' : ''), x)); }); warn();
    }
    function warn() { F.show(ntc, F.nap.soon); }
    F.on('nap', function () { if (act()) warn(); });
    function begin() { mode = pl.mode; live = mode === 'live'; target = null; lag = false; noNet(); fa.cur = null; focus = live ? null : 'seek'; buildActs(); show('osd'); focus = live ? null : 'seek'; status(); }
    s.enter = function () { pl.rect(0, 0, 1920, 1080); letter(); begin(); };
    s.leave = function () { F.toggle(document.body, 'hudon', false); clearInterval(secT); noNet(); clearTimeout(hideT); clearTimeout(seekT); clearTimeout(s.zt); if (live && pl.job && pl.item !== pl.job.item) pl.live(F.src.pl, pl.item); };
    s.tick = function () { if (panel === 'osd') draw(); else if (panel === 'list') cl.draw(); };
    function act() { return F.app.screen === s; }
    var saved = 0;
    F.on('time', function (t) { if (!act()) return; if (panel === 'osd' && !live) draw(); if (mode === 'vod' && Date.now() - saved > 10000) { saved = Date.now(); save(); } });
    F.on('epg', function () { if (act()) { if (panel === 'osd') draw(); else if (panel === 'list') cl.draw(); } });
    F.on('tracks', function () { if (act() && panel === 'osd') draw(); });
    F.on('sub', function (t) { if (!ns) subs.textContent = t; });
    /* Tamaño elegido en Ajustes, sobre los 50 px de siempre */
    function letter() { var k = (F.store.set().subSize || 100) / 100; subs.style.fontSize = Math.round(50 * k) + 'px'; subs.style.lineHeight = Math.round(64 * k) + 'px'; }
    F.on('park', function () { if (act()) save(); });
    F.on('player', function (st) {
      if (!act()) return; status();
      if (panel === 'osd') { buildActs(); draw(); }
      if (st === 'ended') {
        if (mode === 'vod') save(true); if (F.nap.over()) return;
        if (mode === 'vod') { if (nextEp() && F.store.set().autoNext) return playNext(); }
        if (mode === 'archive' && F.store.set().autoNext) return nextProg();
        pl.stop(); F.app.back();
      }
    });
    show(null);
    return s;
  };
})(window.F);
