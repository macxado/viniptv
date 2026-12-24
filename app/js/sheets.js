/* VINIPTV · pantallas de las fichas de un club y de un jugador, y su buscador. Los datos salen de club.js; las piezas comunes, de matches.js (F.fut).
   Mismo contenido que android/…/ui/Club.kt y Find.kt. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, foot = F.foot, fut = F.fut, W = 1660, MARKET = 'Ver en Transfermarkt', trail = { club: [], star: [] };
  function fail(what) { return function (e) { F.log(what, e); return null; }; }
  function pic(cls) { var i = fut.img(cls); return i; }
  function crest(t, night) { var s = fut.shield(); s.put(t, night); return s; }

  /* ---- Contenido que se desplaza ---- */
  /* Bloques uno debajo de otro; los que llevan .f se eligen con el mando. Lo que no cabe entero se recorre a trozos */
  function Flow(top) {
    var self = this, e = self.el = el('div', 'ft-flow'), w = el('div', 'ft-in'), fa = new ui.Focus(w), off = 0, H = 1080 - top; e.style.top = top + 'px'; e.style.height = H + 'px'; e.appendChild(w); self.box = w; self.on = false;
    function y(n) { var v = 0; while (n && n !== w) { v += n.offsetTop; n = n.offsetParent; } return v; }
    function put(v) { off = F.clamp(v, 0, Math.max(0, w.offsetHeight - H)); w.style.transform = w.style.webkitTransform = 'translateY(' + -off + 'px)'; }
    function see() { var n = fa.cur, a, b; if (!n) return; a = y(n); b = a + n.offsetHeight; if (n === fa.all()[0]) return put(0); if (b + 40 > off + H) put(Math.min(b + 40 - H, a - 90)); if (a - 90 < off) put(a - 90); }
    self.off = function () { return off; }; self.key_ = function () { return fa.cur && fa.cur.k || ''; };
    self.clear = function () { F.clear(w); fa.cur = null; put(0); };
    self.any = function () { return fa.all().length > 0; };
    self.focus = function (on) { self.on = on; if (on) { fa.on(); see(); } else fa.off(); };
    /* Vuelve a lo que estaba elegido, por su clave */
    self.back = function (k, at) { var l = fa.all().filter(function (n) { return n.k && n.k === k; })[0]; if (l) { if (self.on) fa.set(l); else fa.cur = l; } put(at || 0); if (l && self.on) see(); };
    /* Falso si no hay nada más en esa dirección */
    self.key = function (k) {
      var n = fa.cur, a, b; if (k === 'ok') { if (n && n.act) n.act(); return true; } if (!n) return false; if (k === 'chup' || k === 'chdn') k = k === 'chup' ? 'up' : 'down'; if (!/^(up|down|left|right)$/.test(k)) return true;
      a = y(n); b = a + n.offsetHeight; if (k === 'down' && b > off + H) { put(Math.min(off + 340, b + 40 - H)); return true; } if (k === 'up' && a < off) { put(Math.max(off - 340, a - 90)); return true; }
      if (fa.move(k)) { see(); return true; } if (k === 'down') put(off + 340); return k !== 'up';
    };
  }

  /* ---- Piezas ---- */
  /* Nombres de columna y cifras, alineados por la derecha */
  function cells(n, l, hot, cls) { l.forEach(function (t, i) { var c = el('div', 'ft-c' + (i === hot ? ' hot' : '') + (cls || ''), t); c.style.right = 28 + (l.length - 1 - i) * 96 + 'px'; n.appendChild(c); }); }
  function head(b, t, cols) { var h = el('div', 'ft-h', t); if (cols) cells(h, cols); b.appendChild(h); }
  function note(b, t) { b.appendChild(el('p', 'ft-note', t)); }
  function wait(b) { note(b, 'Cargando…'); }
  /* o: k, clave · act · num · im: imágenes ya hechas · n, sub: textos · cells, hot */
  function row(b, o) {
    var r = el('div', 'ft-row f' + (o.act ? ' act' : '')), x = 26, t; r.k = o.k; r.act = o.act;
    if (o.num !== undefined) { r.appendChild(el('div', 'ft-num', o.num || '–')); x = 98; }
    (o.im || []).forEach(function (i) { i.style.left = x + 'px'; r.appendChild(i); x += (i.w || 56) + 22; });
    t = el('div', 'ft-t' + (o.sub ? '' : ' one')); t.style.left = x + 'px'; t.style.right = (o.cells ? 60 + o.cells.length * 96 : 120) + 'px'; add(t, el('div', 'ft-n cut', o.n), o.sub ? el('div', 'ft-s cut', o.sub) : null); r.appendChild(t);
    if (o.cells) cells(r, o.cells, o.hot); if (o.end) r.appendChild(o.end); b.appendChild(r); return r;
  }
  function tiles(b, l) { var w = el('div', 'ft-tiles f'); w.k = 'cifras'; l.forEach(function (x) { var t = el('div', 'ft-tile'); add(t, el('b', null, x[1]), el('span', null, x[0])); w.appendChild(t); }); b.appendChild(w); }
  function letter(r) { var d = el('div', 'ft-let ' + (r > 0 ? 'won' : r < 0 ? 'lost' : 'tie'), r > 0 ? 'G' : r < 0 ? 'P' : 'E'); d.w = 44; return d; }
  /* La cara del jugador con la bandera en una esquina; sin foto, solo la bandera */
  function face(x, cls, big) { var d = el('div', cls || 'ft-face'), p = foot.face(x.id), i; if (p) { i = pic('ft-ph'); i.put(big ? p.url : foot.small(p), p.url); d.appendChild(i); } if (x.flag && !big) { i = pic(p ? 'ft-fl' : 'ft-fl solo'); i.put(x.flag, x.flag); d.appendChild(i); } return d; }
  function groups(b, l) {
    var i, r; for (i = 0; i < l.length; i++) {
      if (i % 2 === 0) { r = el('div', 'ft-two'); b.appendChild(r); }
      (function (g) {
        var c = el('div', 'ft-col'), s = el('div', 'ft-sb f'); s.k = 'g/' + g[0];
        g[1].forEach(function (x) { var q = el('div', 'ft-fig'), m; add(q, el('div', 'ft-v', x.v), el('div', 'ft-fn', x.n), x.note ? el('div', 'ft-s', x.note) : null); if (x.part !== undefined) { m = el('div', 'ft-bar'); m.appendChild(el('i')); m.firstChild.style.width = x.part * 100 + '%'; q.appendChild(m); } s.appendChild(q); });
        add(c, el('div', 'ft-h', g[0]), s); r.appendChild(c);
      })(l[i]);
    }
  }
  /* Cabecera con los colores del club y su escudo enorme asomando por la derecha */
  function top(e, h) {
    var d = el('div', 'ft-top'), g = pic('ft-mark'), n = el('div', 'ft-tn cut'), s = el('div', 'ft-ts cut'), l = el('div', 'ft-tl'); d.style.height = h + 'px'; add(d, g, l, n, s); e.appendChild(d);
    return { el: d, put: function (t, left, name, sub) { var c = foot.kits(t, t)[0], q = c.match(/\d+/g).map(function (v) { return Math.round(v * 0.58); }); d.style.backgroundImage = 'linear-gradient(to right,' + c + ',rgb(' + q.join(',') + '))'; if (t.logo) fut.crest(g, t, true); F.clear(l); if (left) l.appendChild(left); n.style.left = s.style.left = left ? '' : '40px'; n.textContent = name; s.textContent = sub; } };
  }
  function market(n) {
    var o = ui.choose(n, [{ n: 'Cerrar' }], 'Escanea el código para verlo en Transfermarkt desde el móvil.'), d = o.el.firstChild, q = el('div', 'ft-qr qr'); q.appendChild(F.qrCanvas(foot.market(n), 460)); d.insertBefore(q, d.lastChild); d.style.top = (1080 - d.offsetHeight) / 2 + 'px';
  }

  /* ---- Pantalla con cabecera, pestañas y contenido ---- */
  /* Cada ficha abierta guarda su sitio (p): de un club se pasa a un jugador, de él a otro club, y Atrás deshace el camino */
  function sheet(kind, h, tabs, draw, load) {
    var s = {}, e = s.el = el('div', 'screen fut bg'), p = null, zone = 'tabs', hd = top(e, h), fl = new Flow(h + 152), timer = 0;
    var ps = new fut.Pills(h + 50, function (x) { if (x.act) return x.act(p, paint); if (x.id === p.tab) return; keep(); p.tab = x.id; paint(); if (load) run(); }); ps.el.style.left = '110px'; add(e, ps.el, fl.el);
    function keep() { p.at[p.tab] = [fl.key_(), fl.off()]; }
    function go(z) { zone = z; ps.focus(z === 'tabs'); fl.focus(z === 'flow'); }
    /* Se pinta de una vez lo que haya; lo elegido no se pierde */
    function paint(live) { if (!p || F.app.screen !== s) return; if (live) keep(); var a = p.at[p.tab] || ['', 0], z = zone; ps.set(tabs(p), p.tab); fl.clear(); draw(hd, fl.box, p, again); fl.on = z === 'flow'; if (z === 'flow' && !fl.any()) go('tabs'); fl.back(a[0], a[1]); if (zone === 'flow') fl.focus(true); }
    function again(live) { paint(live !== false); }
    function run() { var me = p; load(me, function () { if (p === me) paint(true); }, again); }
    s.key = function (k) {
      if (k === 'back') { trail[kind].pop(); return F.app.back(); }
      if (zone === 'tabs') { if (k === 'left') ps.move(-1); else if (k === 'right') ps.move(1); else if (k === 'ok') ps.ok(); else if (k === 'down' && fl.any()) go('flow'); return; }
      if (!fl.key(k)) go('tabs');
    };
    s.enter = function (a) {
      var l = trail[kind], back; if (a.page) l.push(a.page); p = l[l.length - 1]; if (!p) return F.app.back(); back = !a.page; zone = back && p.flow ? 'flow' : 'tabs'; ps.foc = false; ps.on = ''; paint(); go(fl.any() && zone === 'flow' ? 'flow' : 'tabs'); run();
      clearInterval(timer); if (kind === 'club') timer = setInterval(function () { if (F.app.screen === s && p) foot.pulse(p, function () { paint(true); }); }, 6e4);
    };
    s.leave = function () { clearInterval(timer); if (p) { keep(); p.flow = zone === 'flow'; } };
    return s;
  }
  function open(kind, p, root) { if (root) trail = { club: [], star: [] }; p.at = {}; p.tab = p.tab || 0; F.app.go(kind, { page: p }); }
  /* place: [grupo, fila de la clasificación] si se viene de ella. Sin competición, se averigua la liga */
  F.openClub = function (t, comp, place, root) { open('club', { team: t, comp: comp || foot.NOWHERE, loose: !comp, place: place }, root); };
  /* squad: la plantilla de la que sale, si se sabe */
  F.openStar = function (x, t, comp, squad, root) { open('star', { who: x, team: t, comp: comp || foot.NOWHERE, loose: !comp, squad: squad }, root); };

  /* ---- Un club ---- */
  var HOME = 0, LINEUP = 1, SQUAD = 2, GAMES = 3, STATS = 4, TABS = ['Resumen', 'Alineación', 'Plantilla', 'Partidos', 'Estadísticas'];
  function season(p) { return p.comp.n + (p.squad && p.squad.season ? ', ' + p.squad.season : ''); }
  function standing(p) { var g = p.place; return g ? g[1].rank + '.º ' + (g[0] ? 'en el ' + g[0].charAt(0).toLowerCase() + g[0].slice(1) : 'en ' + p.comp.n) + ' • ' + foot.many(g[1].pts, 'punto', 'puntos') : p.comp.n; }
  function loadClub(p, done) {
    if (p.busy) return; if (p.ready && !p.err) { if (p.tab === LINEUP) loadLineup(p, done); return; } p.busy = true; p.err = ''; p.ready = false;
    function bad(e) { F.log('Ficha del club', e); if (!p.err) p.err = e.message; return null; }
    (p.loose ? foot.homeOf(p.team.id).then(function (c) { if (c) p.comp = c; p.loose = false; }) : Promise.resolve()).then(function () {
      return foot.squad(p.team, p.comp).then(function (q) { p.squad = q; }, bad).then(function () {
        var y = p.squad ? p.squad.year : ''; return Promise.all([
          foot.dyed(p.team).then(function (t) { p.team = t; }), y ? foot.numbers(p.team, p.comp, y).then(function (f) { p.figs = f; }, bad) : null, foot.games(p.team, y).then(function (g) { p.games = g; }, bad),
          p.place || !p.comp.slug ? null : foot.table(p.comp).then(function (l) { l.forEach(function (g) { g.l.forEach(function (r) { if (r.team.id === p.team.id) p.place = [l.length > 1 ? g.n : '', r]; }); }); }, fail('Puesto del club'))]);
      });
    }, bad).then(function () {
      p.ready = true; p.busy = false; if (p.squad || p.games) p.err = ''; done(); if (p.tab === LINEUP) loadLineup(p, done);
      if (p.squad) foot.photos(p.squad.l.map(function (x) { return x.id; })).then(function () { if (p.tab === HOME || p.tab === SQUAD) done(); });
    });
  }
  /* Con un partido en marcha, la ficha se pone al día sola */
  foot.pulse = function (p, done) { var x = p.ready && p.games && foot.shown(p.games, Date.now())[0]; if (!x || x.state === 'done') return; foot.games(p.team, p.squad ? p.squad.year : '').then(function (g) { p.games = g; if (p.tab === LINEUP) loadLineup(p, done, true); else done(); }, fail('Partidos del club')); };
  /* Sin elegir partido, el último que la tenga: la de un amistoso o la del que está por empezar puede faltar */
  function near(p) { var l = foot.shown(p.games, Date.now()), x = p.games.done.filter(function (y) { return y.id === p.match; })[0]; return x && !l.some(function (y) { return y.id === x.id; }) ? l.concat(x) : l; }
  function loadLineup(p, done, force) {
    if (!p.games) return; var l = near(p), my = l.filter(function (x) { return x.id === p.match; })[0], me = p.asked = {}; if (!l.length || !force && p.line && (!p.match || p.line.x.id === p.match)) return; p.lerr = ''; if (!force) p.line = null;
    function next(i) { return foot.lineup(l[i], p.team).then(function (a) { return a ? { x: l[i], a: a } : i + 1 < Math.min(4, l.length) ? next(i + 1) : { x: l[0], a: null }; }); }
    (my ? foot.lineup(my, p.team).then(function (a) { return { x: my, a: a }; }) : next(0)).then(function (r) { if (p.asked === me) { p.line = r; done(); } }, function (e) { if (p.asked !== me) return; F.log('Alineación', e); p.lerr = e.message; done(); });
  }
  function toLineup(p, id, again) { return function () { p.match = id; p.line = null; p.tab = LINEUP; p.at[LINEUP] = ['p/' + id, 0]; again(false); loadLineup(p, again); }; }
  function star(p, x) { return function () { F.openStar(x, p.team, p.comp, p.squad); }; }
  function manRow(b, p, x, k, vals, hot, sub) { row(b, { k: k + x.id, act: star(p, x), num: x.num, im: [face(x)], n: x.n, sub: sub, cells: vals, hot: hot }); }

  function home(b, p, again) {
    var id = p.team.id, g = p.games, f = p.figs || {}, s = p.place && p.place[1], next = g && g.next.filter(function (x) { return !foot.off(x); })[0], last = g ? g.done.filter(function (x) { return foot.result(x, id) !== null; }).slice(0, 5).reverse() : [], n, w, t = [];
    if (next) {
      head(b, next.state === 'live' ? 'En directo' : 'Próximo partido'); n = fut.card(next, (foot.on[next.id] || []).length ? 0 : 232); fut.fill(n, next, foot.teams()); if (!(foot.on[next.id] || []).length) F.show(n.ch, false); n.lg.textContent = next.comp.n + ' • ' + foot.soonDay(next.at);
      n.classList.add('f'); n.k = 'próximo'; n.act = function () { fut.open(next, again); }; b.appendChild(n);
    }
    if (last.length) {
      head(b, 'Últimos partidos'); w = el('div', 'ft-last'); last.forEach(function (x) { var c = el('div', 'ft-r f act'); c.k = 'u/' + x.id; c.act = toLineup(p, x.id, again); add(c, letter(foot.result(x, id)), crest(foot.rival(x, id)), el('b', null, fut.dash(x.score)), el('span', null, foot.dayMonth(x.at))); w.appendChild(c); }); b.appendChild(w);
    }
    function put(a, v) { if (v !== undefined) t.push([a, F.num(Math.floor(v))]); }
    if (s) { put('Ganados', s.w); put('Empatados', s.d); put('Perdidos', s.l); } if (f.appearances > 0) { put('Goles', f.totalGoals); put('En contra', f.goalsConceded); put('Porterías a cero', f.cleanSheet); }
    if (t.length) { head(b, season(p)); tiles(b, t); }
    row(b, { k: 'mercado', act: function () { market(p.team.n); }, n: MARKET, sub: 'Valor de mercado, fichajes y lesiones', end: ui.icon('phone') });
    [['Goleadores', 'totalGoals'], ['Asistentes', 'goalAssists']].forEach(function (q) {
      var k = q[1], l = (p.squad ? p.squad.l : []).filter(function (x) { return x.st && x.st[k] > 0; }).map(function (x, i) { return [x, i]; }).sort(function (a, c) { return c[0].st[k] - a[0].st[k] || (a[0].st.appearances || 0) - (c[0].st.appearances || 0) || a[1] - c[1]; }).slice(0, 3); if (!l.length) return;
      head(b, q[0]); l.forEach(function (x) { manRow(b, p, x[0], k, [String(x[0].st[k])], 0, foot.role(x[0].role, p.comp.women)); });
    });
    if (!last.length && !next && !t.length) note(b, 'Todavía no hay datos de este club en esta competición.');
  }
  function squad(b, p) {
    var q = p.squad; if (!q || !q.l.length) return note(b, 'ESPN no tiene la plantilla de este club.');
    foot.ROLE.forEach(function (r, i) {
      var l = q.l.filter(function (x) { return x.role === i; }), c = !i ? [['PJ', 'appearances'], ['GC', 'goalsConceded'], ['Par', 'saves']] : [['PJ', 'appearances'], ['Gol', 'totalGoals'], ['Asi', 'goalAssists'], ['TA', 'yellowCards'], ['TR', 'redCards']]; if (!l.length) return;
      head(b, r[p.comp.women ? 1 : 0], c.map(function (x) { return x[0]; })); l.forEach(function (x) { manRow(b, p, x, 'j/', c.map(function (y) { return x.st ? String(x.st[y[1]] || 0) : '–'; }), i && x.st && x.st.totalGoals > 0 ? 1 : -1, x.age ? x.age + ' años' : ''); });
    });
  }
  function games(b, p, again) {
    var g = p.games, id = p.team.id; if (!g) return note(b, 'No se pudieron cargar los partidos.'); if (!g.next.length && !g.done.length) return note(b, 'No hay partidos de este club.');
    [['En directo', g.next.filter(function (x) { return x.state === 'live'; })], ['Próximos', g.next.filter(function (x) { return x.state !== 'live'; }).slice(0, 10)], ['Resultados', g.done.slice(0, 30)]].forEach(function (q) {
      if (!q[1].length) return; head(b, q[0]); q[1].forEach(function (x) {
        var r = el('div', 'ft-row ft-game f act'), d = el('div', 'ft-d'), res = x.state === 'done' ? foot.result(x, id) : null, v; r.k = 'p/' + x.id; r.act = x.state === 'done' && x.score ? toLineup(p, x.id, again) : function () { fut.open(x, again); };
        add(d, el('b', null, foot.dayMonth(x.at)), el('span', null, foot.off(x) ? x.note : x.state === 'live' ? x.clock || 'Ahora' : x.state === 'done' ? 'Final' : x.timed ? F.time(x.at) : 'Sin hora')); r.appendChild(d);
        [x.home, x.away].forEach(function (t, i) { var l = el('div', 'ft-g g' + i + (t.id === id ? ' me' : '')); add(l, crest(t), el('div', 'ft-gn cut', t.s), x.score ? el('div', 'ft-gs', x.score[i] + (x.pens ? ' (' + x.pens[i] + ')' : '')) : null); r.appendChild(l); });
        r.appendChild(el('div', 'ft-gc cut', x.comp.n)); if (res !== null) { v = letter(res); v.classList.add('end'); r.appendChild(v); } b.appendChild(r);
      });
    });
  }
  function marks(m) { var d = el('div', 'ft-mk'), i; for (i = 0; i < Math.min(4, m.goals); i++) d.appendChild(ui.icon('ball')); if (m.yellow || m.red) d.appendChild(el('i', m.red ? 'red' : '')); return d; }
  function lineup(b, p, kit, again) {
    var g = p.games, id = p.team.id, l, r, x, a, w, f, t; if (!g) return note(b, 'No se pudieron cargar los partidos.'); l = near(p); if (!l.length) return note(b, 'Todavía no ha jugado ningún partido.'); r = p.line;
    w = el('div', 'ft-pills'); l.forEach(function (y) { var o = foot.rival(y, id), c = el('div', 'ft-pill f' + (y.id === (r ? r.x.id : p.match) ? ' on' : '')); c.k = 'p/' + y.id; c.act = function () { p.match = y.id; p.line = null; p.at[LINEUP] = [c.k, 0]; again(false); loadLineup(p, again); }; add(c, crest(o), document.createTextNode(o.s + (y.score ? ' ' + fut.dash(y.score) : ''))); w.appendChild(c); }); b.appendChild(w);
    if (p.lerr) { note(b, 'No se pudo cargar la alineación. ' + p.lerr + '.'); f = ui.btn('Reintentar', function () { p.lerr = ''; again(); loadLineup(p, again); }); f.k = 'otra'; b.appendChild(f); return; } if (!r) return wait(b);
    x = r.x; a = r.a; t = el('div', 'ft-lh'); add(t, a ? el('div', 'ft-form', a.form) : null, el('div', 'ft-ln cut', x.home.s + ' ' + (x.score ? fut.dash(x.score) : '–') + ' ' + x.away.s), el('div', 'ft-s', x.comp.n + ' • ' + foot.soonDay(x.at))); b.appendChild(t);
    if (!a) return note(b, x.state === 'done' ? 'ESPN no tiene la alineación de este partido.' : 'La alineación se publica alrededor de una hora antes del partido.');
    function man(m) { return function () { F.openStar((p.squad ? p.squad.l : []).filter(function (y) { return y.id === m.id; })[0] || { id: m.id, n: m.n, s: m.n, num: m.num, role: m.pos === 'G' ? 0 : 2, bare: true, age: 0, land: '', flag: '', st: null }, p.team, p.comp, p.squad); }; }
    var two = el('div', 'ft-two'), pit = el('div', 'ft-pitch'), side = el('div', 'ft-side'), dark = F.look.lch(kit.match(/\d+/g).map(Number))[0] < 35, keeper = dark ? '#9a7418' : '#2b2a28'; ['ft-mid', 'ft-cir', 'ft-b0', 'ft-b1'].forEach(function (c) { pit.appendChild(el('div', c)); });
    /* El campo visto desde detrás de la portería propia: el portero abajo y el ataque hacia arriba */
    a.rows.slice().reverse().forEach(function (line) {
      var q = el('div', 'ft-line'); line.forEach(function (m) {
        var c = el('div', 'ft-cell'), s = el('div', 'ft-spot f'), n = el('div', 'ft-shirt', m.num), u; c.style.width = 100 / line.length + '%'; s.k = 'a/' + m.id; s.act = man(m); n.style.backgroundColor = m.pos === 'G' ? keeper : kit;
        if (m.goals) { u = el('div', 'ft-goal'); u.appendChild(ui.icon('ball')); if (m.goals > 1) u.appendChild(document.createTextNode(m.goals)); n.appendChild(u); } if (m.yellow || m.red) n.appendChild(el('i', 'ft-card' + (m.red ? ' red' : ''))); if (m.left) { u = el('div', 'ft-out'); u.appendChild(ui.icon('chev')); n.appendChild(u); }
        add(s, n, el('div', 'ft-sn cut', m.short)); c.appendChild(s); q.appendChild(c);
      }); pit.appendChild(q);
    });
    [['Cambios', a.came], ['En el banquillo', a.bench]].forEach(function (q) { if (!q[1].length) return; head(side, q[0]); q[1].forEach(function (m) { row(side, { k: 'a/' + m.id, act: man(m), num: m.num, n: m.n, sub: m.came && m.swap ? 'Por ' + m.swap : '', end: marks(m) }); }); });
    add(two, pit, side); b.appendChild(two);
  }
  function stats(b, p) { var f = p.figs || {}, l = foot.figures(f); if (!l.length) return note(b, 'Todavía no hay estadísticas de este club en ' + p.comp.n + '.'); b.appendChild(el('div', 'ft-sub', season(p) + ' • ' + foot.many(Math.floor(f.appearances), 'partido', 'partidos'))); groups(b, l); }
  function retry(b, t, err, act) { var x = ui.btn('Reintentar', act); add(b, el('h2', 'ft-h2', t), el('p', 'ft-note', err + '.'), x); x.k = 'otra'; }
  F.screens.club = function () {
    return sheet('club', 156, function () {
      return TABS.map(function (n, i) { return { id: i, n: n }; }).concat([{ id: 'x', n: foot.teams()[trail.club[trail.club.length - 1].team.id] ? 'Dejar de seguir' : 'Seguir', ic: foot.teams()[trail.club[trail.club.length - 1].team.id] ? 'star' : 'staro', act: function (p, paint) { var was = foot.teams()[p.team.id]; foot.follow(p.team); ui.toast(was ? 'Ya no sigues a este equipo' : 'Sus partidos saldrán los primeros'); paint(true); } }]);
    }, function (hd, b, p, again) {
      hd.put(p.team, crest(p.team, true), p.team.n, standing(p)); if (!p.ready) return wait(b);
      if (!p.squad && !p.games) return retry(b, 'No se pudo cargar el club', p.err || 'ESPN no tiene sus datos', function () { p.err = p.err || ' '; loadClub(p, again); again(); });
      if (p.tab === HOME) home(b, p, again); else if (p.tab === LINEUP) lineup(b, p, foot.kits(p.team, p.team)[0], again); else if (p.tab === SQUAD) squad(b, p); else if (p.tab === GAMES) games(b, p, again); else stats(b, p);
      b.appendChild(el('div', 'ft-src', 'Datos de ESPN'));
    }, loadClub);
  };

  /* ---- Un jugador ---- */
  function loadStar(p, done) {
    if (p.busy) return; if (p.ready) { if (p.tab === 1) loadLife(p, done); return; } p.busy = true; p.err = '';
    function soft(q, what) { return q.then(null, fail(what || 'Ficha del jugador')); }
    /* Desde el buscador solo se sabe quién es: falta en qué club y liga juega */
    (p.loose ? foot.locate(p.who).then(function (r) { if (!r) { p.loose = false; return; } p.who = r.who; p.team = r.team; p.comp = r.comp; return soft(foot.squad(r.team, r.comp), 'Plantilla').then(function (q) { p.squad = q; p.loose = false; if (q) q.l.forEach(function (x) { if (x.id === p.who.id) p.who = x; }); }); }) : Promise.resolve()).then(function () {
      var y = p.squad ? p.squad.year : ''; if (p.tab === 1) loadLife(p, done);
      /* Cada parte aparece en su sitio: si llegaran sueltas, lo que se está leyendo daría saltos */
      return Promise.all([soft(foot.dyed(p.team)).then(function (t) { if (t) p.team = t; }), y ? soft(foot.manNumbers(p.who, p.comp, y)).then(function (f) { p.figs = f; }) : null, soft(foot.career(p.who, p.team, p.comp)).then(function (c) { p.career = c; }), soft(foot.person(p.who)).then(function (d) { p.bio = d; })]);
    }).then(function () { p.ready = true; p.busy = false; done(); foot.photos([p.who.id]).then(function () { if (foot.face(p.who.id)) done(); }); }, function (e) { p.busy = false; F.log('Ficha del jugador', e); p.err = e.message; done(); });
  }
  /* La carrera son unas veinte consultas: solo si se mira */
  function loadLife(p, done) { if (p.life || p.living || p.loose) return; p.living = true; p.lerr = ''; foot.history(p.who, p.comp).then(function (h) { p.living = false; p.life = h; if (p.tab === 1) done(); }, function (e) { p.living = false; F.log('Carrera del jugador', e); p.lerr = e.message; if (p.tab === 1) done(); }); }
  function known(x) { return !x.bare && (x.st || x.age > 0); }
  function nameOf(p) { return known(p.who) ? p.who.n : p.bio && p.bio.n || p.who.n; }
  function season1(b, p) {
    var x = p.who, gk = x.role === 0, f = p.figs || {}, st = x.st || {}, l, d = p.bio || {}, t;
    /* Si falla lo detallado, vale lo que traía la plantilla */
    function v(k) { return Math.floor(f[k] !== undefined ? f[k] : st[k] || 0); }
    if (v('appearances') > 0) {
      t = [['Partidos', v('appearances')]]; if (f.starts !== undefined) t.push(['Titular', v('starts')]); if (f.minutes > 0) t.push(['Minutos', v('minutes')]);
      t = t.concat(gk ? [['Paradas', v('saves')], ['En contra', v('goalsConceded')]].concat(f.cleanSheet !== undefined ? [['Porterías a cero', v('cleanSheet')]] : []) : [['Goles', v('totalGoals')], ['Asistencias', v('goalAssists')], ['Tarjetas', v('yellowCards') + v('redCards')]]); head(b, season(p)); tiles(b, t.map(function (q) { return [q[0], F.num(q[1])]; }));
    } else note(b, p.comp.n ? 'Todavía no ha jugado en ' + p.comp.n + ' esta temporada.' : 'ESPN no tiene datos de esta temporada.');
    l = p.career ? p.career.last : []; if (l.length) { head(b, 'Últimos partidos', gk ? ['Par', 'GC'] : ['Gol', 'Asi']); l.forEach(function (g) { var k = (gk ? ['saves', 'goalsConceded'] : ['totalGoals', 'goalAssists']).map(function (q) { return g.st[q] || 0; }); row(b, { k: 'u/' + g.id, im: [letter(g.res), crest(g.rival)], n: g.rival.s + '  ' + g.score, sub: foot.dayMonth(g.at) + ' • ' + (g.started ? 'Titular' : 'Suplente') + ' • ' + g.comp, cells: k.map(String), hot: k[0] > 0 ? 0 : -1 }); }); }
    l = p.career ? p.career.splits : []; if (l.length) { head(b, 'Por competición', gk ? ['Tit', 'Par', 'GC'] : ['Tit', 'Gol', 'Asi']); l.forEach(function (s, i) { var k = (gk ? ['starts', 'saves', 'goalsConceded'] : ['starts', 'totalGoals', 'goalAssists']).map(function (q) { return s.st[q] || 0; }); row(b, { k: 'c/' + i, n: s.n, sub: s.team, cells: k.map(String), hot: k[1] > 0 ? 1 : -1 }); }); }
    groups(b, foot.manFigures(f, x.role));
    l = [['Edad', x.age ? x.age + ' años' : ''], ['Nacimiento', d.born], ['Altura', d.tall], ['Peso', d.weight], ['País', x.land]].filter(function (q) { return q[1]; }); if (l.length) { head(b, 'Datos'); t = el('div', 'ft-sb f'); t.k = 'datos'; l.forEach(function (q) { var r = el('div', 'ft-fig'); add(r, el('div', 'ft-v', q[1]), el('div', 'ft-fn', q[0])); t.appendChild(r); }); b.appendChild(t); }
  }
  function life(b, p) {
    var h = p.life, gk = p.who.role === 0, a = h.all.st, c = gk ? [['PJ', 'appearances'], ['Par', 'saves'], ['GC', 'goalsConceded']] : [['PJ', 'appearances'], ['Gol', 'totalGoals'], ['Asi', 'goalAssists']]; if (h.empty) return note(b, 'ESPN no tiene los datos de su carrera.');
    function v(k) { return F.num(a[k] || 0); }
    head(b, 'Toda su carrera'); tiles(b, [['Partidos', v('appearances')], ['Titular', v('starts')], ['Minutos', v('minutes')]].concat(gk ? [['Paradas', v('saves')], ['En contra', v('goalsConceded')], ['Porterías a cero', v('cleanSheet')]] : [['Goles', v('totalGoals')], ['Asistencias', v('goalAssists')], ['Tarjetas', F.num((a.yellowCards || 0) + (a.redCards || 0))]]));
    function rows(t, l, sub, go) { if (!l.length) return; head(b, t, c.map(function (x) { return x[0]; })); l.forEach(function (x, i) { row(b, { k: t + i, act: go && x.st ? function () { F.openClub(x.team); } : null, im: x.team ? [crest(x.team)] : null, n: x.n, sub: sub(x), cells: c.map(function (q) { return x.st ? F.num(x.st[q[1]] || 0) : '–'; }), hot: x.st && x.st[c[1][1]] > 0 ? 1 : -1 }); }); }
    rows('Equipos', h.teams, function (x) { return x.years; }, true); rows('Temporadas en clubes', h.seasons, function (x) { return x.team ? x.team.n : ''; }); rows('Competiciones', h.comps, function () { return ''; });
    note(b, 'Los totales no cuentan los amistosos de clubes ni las categorías inferiores. En ESPN pueden faltar partidos antiguos.');
  }
  F.screens.star = function () {
    return sheet('star', 176, function () { return [{ id: 0, n: 'Temporada' }, { id: 1, n: 'Carrera' }, { id: 'x', n: MARKET, ic: 'phone', act: function (p) { market(nameOf(p)); } }]; }, function (hd, b, p, again) {
      var x = p.who, ph = foot.face(x.id), f; hd.put(p.team, ph ? face(x, 'ft-big', true) : null, nameOf(p), [x.num ? 'Dorsal ' + x.num : '', known(x) ? foot.role(x.role, p.comp.women) : '', p.team.s].filter(Boolean).join(' • '));
      if (p.err) return retry(b, 'No se pudo cargar el jugador', p.err, function () { p.err = ''; loadStar(p, again); again(); });
      if (p.tab === 1 && p.lerr) return retry(b, 'No se pudo cargar su carrera', p.lerr, function () { p.lerr = ''; loadLife(p, again); again(); });
      if (p.tab === 1 ? !p.life : !p.ready) return wait(b);
      if (p.tab === 1) life(b, p); else season1(b, p);
      /* La licencia de las fotos obliga a citar al autor */
      f = el('div', 'ft-src', 'Datos de ESPN' + (ph ? '\nFoto de ' + ph.by + ', en Wikimedia Commons' : '')); b.appendChild(f);
    }, loadStar);
  };

  /* ---- Buscador ---- */
  F.screens.find = function () {
    var s = {}, e = s.el = el('div', 'screen frm fut bg'), fl = el('div', 'fld'), w = el('div', 'in'), inp = el('input'), none = el('div', 'nada'), nf = new ui.Focus(none), box = new Flow(214), zone = 'in', req = 0, seen = '', got = { teams: [], men: [] };
    inp.type = 'text'; inp.placeholder = 'Un club o un jugador'; w.appendChild(inp); fl.appendChild(w); fl.style.cssText = 'position:absolute;left:152px;top:112px;width:1640px'; none.style.top = '260px'; add(e, el('h1', null, 'Buscar en fútbol'), fl, box.el, none);
    function word() { return inp.value.trim(); }
    function msg(t, d, b) { F.clear(none); nf.cur = null; F.show(none, !!t); if (t) add(none, el('h2', null, t), d ? el('p', 'dim', d) : null, b); }
    function grid(t, l) { if (!l.length) return; head(box.box, t); var g = el('div', 'ft-grid'); l.forEach(function (o) { row(g, o); }); box.box.appendChild(g); }
    function draw(k, at) {
      var q = word(), on = q.length >= 2, teams = on ? got.teams : foot.followed(); box.clear(); if (on && seen !== q) return;
      grid(on ? 'Clubes' : 'Mis equipos', teams.map(function (t) { return { k: 'c/' + t.id, act: function () { F.openClub(t, null, null, true); }, im: [crest(t)], n: t.n, sub: on ? t.league : '' }; }));
      if (on) grid('Jugadores', got.men.map(function (f) { return { k: 'j/' + f.who.id, act: function () { F.openStar(f.who, f.team, null, null, true); }, im: [face(f.who)], n: f.who.n, sub: f.team.n + (f.women ? ' • Femenino' : '') }; }));
      if (box.any()) msg(''); else if (on) msg('Sin resultados', 'Ningún club ni jugador coincide con «' + q + '».'); else msg('Busca un club o un jugador', 'Escribe al menos dos letras de su nombre.');
      if (k) box.back(k, at);
    }
    function load() {
      var me = ++req, q = word(); if (q.length < 2 || seen === q) return draw(); box.clear(); msg('Buscando…');
      Promise.all([foot.seek(q), foot.men(q)]).then(function (r) { if (me !== req) return; got = { teams: r[0].slice(0, 6), men: r[1].slice(0, 20) }; seen = q; draw(); foot.photos(got.men.map(function (f) { return f.who.id; })).then(function () { if (me === req && seen === word() && F.app.screen === s && got.men.some(function (f) { return foot.face(f.who.id); })) { draw(box.key_(), box.off()); to(zone); } }); },
        function (x) { if (me !== req) return; F.log('Buscador de fútbol', x); msg('No se pudo buscar', x.message + '.', ui.btn('Reintentar', function () { load(); to('in'); })); });
    }
    var run = F.debounce(load, 400); inp.addEventListener('input', run);
    function to(z) { zone = z; F.toggle(w, 'sel', z === 'in'); box.focus(z === 'list'); if (z === 'none') nf.on(); else nf.off(); }
    function edit() { fl.classList.add('edit'); ui.edit(inp, function () { fl.classList.remove('edit'); run.cancel(); load(); }); }
    s.key = function (k) {
      if (k === 'back') return F.app.back();
      if (zone === 'in') { if (k === 'ok') edit(); else if (k === 'down') { if (box.any()) to('list'); else if (nf.all().length) to('none'); } return; }
      if (zone === 'none') { if (k === 'up') to('in'); else nf.key(k); return; }
      if (!box.key(k)) to('in');
    };
    /* Al volver de una ficha, todo sigue como estaba */
    s.enter = function (a) {
      if (!a.fresh) { draw(s.was && s.was[0], s.was && s.was[1]); return to(box.any() && s.was && s.was[2] === 'list' ? 'list' : 'in'); }
      inp.value = ''; seen = ''; s.was = null; draw(); to('in'); foot.names().then(function () { if (F.app.screen === s && word().length < 2 && zone === 'in') draw(); }, fail('Equipos'));
    };
    s.leave = function () { run.cancel(); s.was = [box.key_(), box.off(), zone]; };
    return s;
  };
})(window.F);
