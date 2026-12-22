/* VINIPTV · películas, series, ficha y búsqueda. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, pl = F.player;

  function user() { return F.store.user(F.src.pl.id); }
  function lean(it) { var o = {}; Object.keys(it).forEach(function (k) { if (k !== 'eps') o[k] = it[k]; }); return o; }
  function isFav(kind, it) { return user().vfav.some(function (f) { return f.k === kind && f.it.id === it.id; }); }
  function fav(kind, it) {
    var u = user(), on = isFav(kind, it);
    if (on) u.vfav = u.vfav.filter(function (f) { return !(f.k === kind && f.it.id === it.id); }); else u.vfav.unshift({ k: kind, it: lean(it) });
    F.store.saveUser(F.src.pl.id); ui.toast(on ? 'Quitado de favoritos' : 'Añadido a favoritos');
  }
  F.vodFav = { is: isFav, toggle: fav };
  function goingOn(kind) {
    var u = user(), seen = {}, l = Object.keys(u.prog).map(function (k) { return u.prog[k]; }).filter(function (p) { return p.k === kind && p.it && !p.done; });
    l.sort(function (a, b) { return b.at - a.at; });
    return l.filter(function (p) { if (seen[p.it.id]) return false; seen[p.it.id] = 1; return true; });
  }
  F.playMovie = function (it, d, start) {
    var x = Object.keys(it).reduce(function (o, k) { o[k] = it[k]; return o; }, {}); if (d && d.x) x.x = d.x;
    pl.vod(F.src.pl, { id: it.id, title: it.n, sub: [d && d.y, d && d.genre].filter(Boolean).join(' • '), url: F.src.movieUrl(F.src.pl, x), ua: it.ua, cookie: it.ck, dur: d && d.dur, meta: { kind: 'movie', it: lean(it) } }, start);
  };
  F.playEp = function (meta, queue, i, start) {
    var e = queue[i];
    pl.vod(F.src.pl, { id: e.id, title: e.n, sub: meta.it.n + ', T' + e.s + ' E' + e.e, url: e.u, ua: e.ua, dur: e.dur, meta: meta, queue: queue, qi: i, ep: { s: e.s, e: e.e } }, start);
  };

  function poster(n) { n.lg = ui.logo('poster'); n.nm = el('div', 'nm cut'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); n.st = el('div', 'st'); n.st.appendChild(ui.icon('star')); add(n, n.lg, n.nm, n.b, n.st); }

  function lib(kind) {
    var s = { rail: kind }, e = s.el = el('div', 'screen lib bg'), zone = 'cats', cat = null, req = 0, names = { movie: 'Películas', series: 'Series' };
    var gp = el('div', 'groups'), clock = el('div', 'clock'), h = el('h1', 'cut'), meta = el('div', 'meta cut dim'), none = el('div', 'empty'), favs = {};
    var gl = F.groupList({ x: 12, y: 104, w: 452, h: 908, active: function () { return cat; } });
    add(gp, el('h2', 'cut', names[kind]), gl.el);
    function make(n) { poster(n); n.sb = el('div', 'sb cut dim'); n.appendChild(n.sb); }
    function fill(n, x) { ui.setLogo(n.lg, x.l, x.n); n.nm.textContent = x.n; n.sb.textContent = x.sub || [x.y, x.r ? F.rate(x.r) : ''].filter(Boolean).join(' • '); F.show(n.st, !!favs[x.id]); F.show(n.b, !!x.pc); if (x.pc) n.bi.style.width = x.pc + '%'; }
    var SIZE = { posters: { h: 940, ih: 400, cols: 5, cls: 'po', gap: 4 }, small: { h: 940, ih: 300, cols: 7, cls: 'po sm', gap: 4 }, list: { h: 936, ih: 117, cls: 'pl', gap: 6 } }, gr, view;
    function setView() {
      var v = F.store.set().vvod, old = gr, o = SIZE[v] || SIZE.posters; if (v === view) return; view = v;
      gr = new ui.VList({ x: 640, y: 140, w: 1260, h: o.h, ih: o.ih, cols: o.cols, cls: o.cls, gap: o.gap, make: make, fill: fill });
      if (old) { e.replaceChild(gr.el, old.el); gr.set(old.items, old.i); gr.focus(old.foc); }
    }
    setView();
    none.style.cssText = 'left:652px;top:200px;width:1100px;font-size:34px';
    var amb = new ui.Ambient(e), aT = 0;
    add(e, gp, clock, h, meta, gr.el, none);
    /* El fondo toma los colores de la carátula enfocada cuando la selección se detiene */
    function mood() { clearTimeout(aT); aT = setTimeout(function () { var n = gr.el.querySelector('.c.sel .lg'); if (zone === 'grid' && n && n.im) { if (n.im.complete) amb.show(n.im); else n.im.addEventListener('load', mood); } }, 260); }

    function head() {
      mood();
      var x = gr.cur(), g = gl.items.filter(function (c) { return c.id === cat; })[0];
      if (zone === 'grid' && x) { h.textContent = x.n; meta.textContent = x.sub || [x.y, x.r ? F.rate(x.r) : ''].filter(Boolean).join(' • '); }
      else { h.textContent = g ? g.n : ''; meta.textContent = gr.items.length ? F.num(gr.items.length) + (gr.items.length === 1 ? ' título' : ' títulos') : ''; }
    }
    function marks() { favs = {}; user().vfav.forEach(function (f) { if (f.k === kind) favs[f.it.id] = 1; }); }
    function say(t) { none.textContent = t; F.show(none, !!t); }
    function load(id, then) {
      if (cat === id && gr.items.length) { if (then) then(); return; }
      var me = ++req; cat = id; marks(); gl.draw(); gr.set([]);
      if (id === '@cont') gr.set(goingOn(kind).map(function (p) { var x = lean(p.it); x.pc = p.d ? p.t / p.d * 100 : 0; x.sub = p.ep ? 'Temporada ' + p.ep.s + ', episodio ' + p.ep.e : p.d ? 'Quedan ' + Math.ceil((p.d - p.t) / 6e4) + ' min' : ''; return x; }));
      else if (id === '@fav') gr.set(user().vfav.filter(function (f) { return f.k === kind; }).map(function (f) { return f.it; }));
      if (id.charAt(0) === '@') { say(gr.items.length ? '' : id === '@cont' ? 'Aquí aparecerán los títulos sin terminar.' : 'Sin favoritos. Mantenga pulsado OK sobre un título para añadirlo.'); head(); if (then) then(); return; }
      say('Cargando…'); head();
      F.src.vodItems(kind, id).then(function (l) { if (me !== req) return; gr.set(l); say(l.length ? '' : 'Este grupo está vacío.'); head(); if (then) then(); }, function (er) { if (me === req) { cat = null; say(er.message + '. Pulse OK para reintentar.'); } });
    }
    var auto = F.debounce(function () { var g = gl.cur(); if (F.app.screen === s && zone === 'cats' && g && g.id !== cat) load(g.id); }, 450);
    function cats() {
      return F.src.vodCats(kind).then(function (l) {
        var b = [{ id: '@cont', n: 'Continuar viendo', ic: 'clock' }, { id: '@fav', n: 'Favoritos', ic: 'star' }].concat(l);
        gl.set(b, goingOn(kind).length ? 0 : Math.min(2, b.length - 1)); load(gl.cur().id);
      }, function (er) { say(er.message); });
    }
    function toGrid() { auto.cancel(); var g = gl.cur(); if (!g) return cats(); load(g.id, function () { if (gr.items.length && F.app.screen === s) { zone = 'grid'; gl.focus(false); gr.focus(true); head(); } }); }
    function toCats() { zone = 'cats'; gr.focus(false); gl.focus(true); head(); }
    s.key = function (k) {
      if (zone === 'cats') {
        if (k === 'up') { if (gl.move(-1)) auto(); } else if (k === 'down') { if (gl.move(1)) auto(); } else if (k === 'chup') { gl.page(-1); auto(); } else if (k === 'chdn') { gl.page(1); auto(); }
        else if (k === 'ok' || k === 'right') toGrid(); else if (k === 'left' || k === 'back') { gl.focus(false); ui.rail.enter(); }
        return;
      }
      if (k === 'up') gr.move(-1); else if (k === 'down') gr.move(1); else if (k === 'right') gr.side(1); else if (k === 'left') { if (!gr.side(-1)) return toCats(); }
      else if (k === 'chup') gr.page(-1); else if (k === 'chdn') gr.page(1); else if (k === 'back') return toCats();
      else if (k === 'ok') return F.app.go('detail', { kind: kind, it: gr.cur() });
      else if (k === 'hold' || k === 'yellow') {
        var x = gr.cur(), o = [{ n: isFav(kind, x) ? 'Quitar de favoritos' : 'Añadir a favoritos', act: function () { fav(kind, x); marks(); if (cat === '@fav') reload(); else gr.draw(); } }];
        if (cat === '@cont') o.push({ n: 'Quitar de Continuar viendo', act: function () { var u = user(); Object.keys(u.prog).forEach(function (i) { if (u.prog[i].it && u.prog[i].it.id === x.id) delete u.prog[i]; }); F.store.saveUser(F.src.pl.id); reload(); } });
        o.push({ n: 'Cambiar la vista', v: F.VVOD.filter(function (q) { return q[0] === F.store.set().vvod; })[0][1], act: function () { F.chooseView('vvod', F.VVOD, function () { setView(); head(); }); } });
        return ui.choose(x.n, o);
      }
      head();
    };
    function reload() { var i = gr.i, c = cat; cat = null; load(c); gr.set(gr.items, i); if (!gr.items.length && zone === 'grid') toCats(); head(); }
    s.railBack = function () { gl.focus(zone === 'cats'); };
    s.enter = function (a) {
      clock.textContent = F.time(Date.now()); setView();
      if (s.src !== F.src.live) { s.src = F.src.live; cat = null; zone = 'cats'; gl.set([]); gr.set([]); gl.focus(true); gr.focus(false); say('Cargando…'); head(); cats(); return; }
      marks(); if (cat && cat.charAt(0) === '@') reload(); else gr.draw();
    };
    s.tick = function () { clock.textContent = F.time(Date.now()); };
    F.on('user', function () { if (F.app.screen !== s || ui.modal() || !cat) return; marks(); if (cat.charAt(0) === '@') reload(); else gr.draw(); });
    return s;
  }
  F.screens.movie = function () { return lib('movie'); };
  F.screens.series = function () { return lib('series'); };

  /* ---- Ficha ---- */
  F.screens.detail = function () {
    var s = {}, e = s.el = el('div', 'screen det bg'), bd = el('div', 'bd'), lg = ui.logo('poster'), tx = el('div', 'tx'), h = el('h1', 'two'), meta = el('div', 'meta dim cut'), p = el('p', 'two'), cast = el('div', 'cast dim cut'), ac = el('div', 'ac'), fa = new ui.Focus(ac);
    var kind, it, d, sea = 0, zone = 'ac', req = 0;
    add(tx, h, meta, p, cast);
    var eps = new ui.VList({ x: 96, y: 648, w: 1728, h: 432, ih: 104, gap: 4, cls: 'ep', make: function (n) { n.no = el('div', 'no dim'); n.nm = el('div', 'nm cut'); n.du = el('div', 'du dim'); n.b = el('div', 'bar'); n.b.style.cssText = 'position:absolute;left:100px;right:330px;bottom:6px'; n.bi = el('i'); n.b.appendChild(n.bi); add(n, n.no, n.nm, n.du, n.b); },
      fill: function (n, x) { var g = user().prog[x.id]; n.no.textContent = x.e; n.nm.textContent = x.n; n.du.textContent = g && g.done ? 'Visto' : x.dur ? F.mins(x.dur) : ''; var f = g && !g.done && g.d ? g.t / g.d : 0; F.show(n.b, f > 0); n.bi.style.width = f * 100 + '%'; } });
    var amb = new ui.Ambient(e);
    add(e, bd, el('div', 'veil'), lg, tx, ac, eps.el);
    function mood() { var u = (d && d.l) || it.l, i, me = req; if (!u) return amb.show(null); i = new Image(); i.onload = function () { if (me === req) amb.show(i); }; i.src = u; }

    function allEps() { return d.seasons.reduce(function (a, x) { return a.concat(x.eps); }, []); }
    function play(list, i) { var g = user().prog[list[i].id]; F.playEp({ kind: 'series', it: lean(it) }, list, i, g && !g.done ? g.t : 0); F.app.go('play'); }
    function resumeAt() { var l = allEps(), u = user().prog, b = -1, t = 0; l.forEach(function (x, i) { var g = u[x.id]; if (g && !g.done && g.at > t) { t = g.at; b = i; } }); return b; }
    function build(keep) {
      var at = keep && fa.cur ? fa.all().indexOf(fa.cur) : 0, g = user().prog[it.id]; F.clear(ac); fa.cur = null;
      if (!d) return;
      if (kind === 'movie') {
        var r = g && !g.done && g.t > 0;
        if (r) ac.appendChild(ui.btn('Continuar en ' + F.clock(g.t), function () { F.playMovie(it, d, g.t); F.app.go('play'); }));
        ac.appendChild(ui.btn(r ? 'Desde el principio' : 'Reproducir', function () { F.playMovie(it, d, 0); F.app.go('play'); }));
      } else if (d.seasons && d.seasons.length) {
        var l = allEps(), i = resumeAt(), x = l[i < 0 ? 0 : i];
        ac.appendChild(ui.btn((i < 0 ? 'Reproducir' : 'Continuar') + ' T' + x.s + ' E' + x.e, function () { play(l, i < 0 ? 0 : i); }));
        if (d.seasons.length > 1) { var sb = ui.btn(d.seasons[sea].n, function () { ui.choose('Temporada', d.seasons.map(function (q, j) { return { n: q.n, v: q.eps.length + ' episodios', cur: j === sea, act: function () { sea = j; eps.set(d.seasons[sea].eps, 0); build(true); } }; })); }, 'more'); sb.appendChild(ui.icon('chev')); ac.appendChild(sb); }
      }
      ac.appendChild(ui.btn(isFav(kind, it) ? 'Quitar de favoritos' : 'Añadir a favoritos', function () { fav(kind, it); build(true); }));
      var a = fa.all(); if (zone === 'ac') fa.set(a[F.clamp(at, 0, a.length - 1)]);
    }
    function fill() {
      F.toggle(e, 'mov', kind === 'movie'); h.textContent = it.n; ui.setLogo(lg, (d && d.l) || it.l, it.n);
      var r = d && d.r || it.r;
      meta.textContent = [d && d.y || it.y, d && d.dur ? F.mins(d.dur) : '', d && d.genre, r ? F.rate(r) : ''].filter(Boolean).join(' • ');
      p.textContent = d ? d.plot || '' : 'Cargando ficha…'; cast.textContent = d && d.cast ? 'Con ' + d.cast : '';
      p.style.webkitLineClamp = (h.offsetHeight > 80 ? 4 : 5) + (kind === 'movie' ? 2 : 0); mood();
      bd.style.backgroundImage = d && d.bd ? 'url("' + d.bd.replace(/["\\\n]/g, '') + '")' : 'none';
      F.show(eps.el, kind === 'series');
    }
    s.enter = function (a) {
      if (!a.it) { build(); if (kind === 'series') { eps.draw(); } return; }        /* vuelve del reproductor */
      var me = ++req; kind = a.kind; it = a.it; d = null; sea = 0; zone = 'ac'; eps.focus(false); eps.set([]); fill(); build();
      var get = kind === 'series' && F.src.pl.type === 'm3u' && !it.eps ? F.src.vodAll('series').then(function (l) { return l.filter(function (x) { return x.id === it.id; })[0] || it; }) : Promise.resolve(it);
      get.then(function (x) { it = x; return F.src.detail(kind, it); }).catch(function (er) { return { plot: kind === 'movie' ? '' : er.message, seasons: [] }; }).then(function (r) {
        if (me !== req) return; d = r;
        if (kind === 'series' && d.seasons.length) { var l = allEps(), i = resumeAt(), at = 0; if (i >= 0) { d.seasons.forEach(function (q, j) { var y = q.eps.indexOf(l[i]); if (y >= 0) { sea = j; at = y; } }); } eps.set(d.seasons[sea].eps, at); }
        else if (kind === 'series') d.plot = d.plot || 'El servidor no ofrece episodios de esta serie.';
        fill(); build();
      });
    };
    s.key = function (k) {
      if (k === 'back') return F.app.back();
      if (zone === 'eps') {
        if (k === 'up') { if (!eps.move(-1)) { zone = 'ac'; eps.focus(false); fa.on(); } } else if (k === 'down') eps.move(1); else if (k === 'chup') eps.page(-1); else if (k === 'chdn') eps.page(1);
        else if (k === 'ok') { var l = allEps(); play(l, l.indexOf(eps.cur())); }
        return;
      }
      if (k === 'down' && kind === 'series' && eps.items.length) { zone = 'eps'; fa.off(); eps.focus(true); return; }
      fa.key(k);
    };
    return s;
  };

  /* ---- Búsqueda ---- */
  F.screens.search = function () {
    var s = { rail: 'search' }, e = s.el = el('div', 'screen frm bg'), fl = el('div', 'fld'), w = el('div', 'in'), inp = el('input'), st = el('div', 'empty'), zone = 'in', req = 0, KN = { live: 'Canal', epg: 'En la guía', movie: 'Película', series: 'Serie' };
    inp.type = 'text'; inp.placeholder = 'Canales, programas, películas o series'; w.appendChild(inp); fl.appendChild(w); fl.style.cssText = 'position:absolute;left:152px;top:130px;width:1640px';
    st.style.cssText = 'left:178px;top:224px;width:1400px';
    var vl = new ui.VList({ x: 152, y: 280, w: 1640, h: 800, ih: 104, gap: 8, cls: 'sr', make: function (n) { n.lg = ui.logo(); n.n = el('div', 'n cut'); n.s = el('div', 's cut dim'); n.k = el('div', 'k dim'); add(n, n.lg, n.n, n.s, n.k); },
      fill: function (n, x) { ui.setLogo(n.lg, x.l, x.n); n.n.textContent = x.n; n.s.textContent = x.s || ''; F.toggle(n, 'one', !x.s); n.k.textContent = KN[x.k]; } });
    add(e, el('h1', null, 'Buscar'), fl, st, vl.el);
    function match(l, q, max) {
      var ws = q.split(/\s+/), a = [], b = [], i, n, ok;
      for (i = 0; i < l.length; i++) { n = F.norm(l[i].n); ok = ws.every(function (x) { return n.indexOf(x) >= 0; }); if (ok) (n.indexOf(q) === 0 ? a : b).push(l[i]); if (a.length >= max) break; }
      return a.concat(b).slice(0, max);
    }
    var run = F.debounce(function () {
      var q = F.norm(inp.value.trim()), me = ++req, out = [];
      if (q.length < 2) { vl.set([]); st.textContent = q ? 'Introduzca al menos dos letras' : ''; return; }
      match(F.src.channels('*'), q, 20).forEach(function (c) { var p = F.epg.at(c, Date.now()); out.push({ k: 'live', n: c.n, l: c.l, s: p ? p[2] : '', c: c }); });
      F.epg.search(q, 20).forEach(function (r) { out.push({ k: 'epg', n: r.p[2], l: r.ch.l, s: r.ch.n + ', ' + F.dayName(r.p[0]).toLowerCase() + ' a las ' + F.time(r.p[0]), c: r.ch, p: r.p }); });
      vl.set(out, 0); st.textContent = 'Buscando en películas y series…';
      ['movie', 'series'].reduce(function (a, kind) {
        return a.then(function () { return me === req ? F.src.vodAll(kind) : []; }).then(function (l) { if (me !== req) return; match(l, q, 40).forEach(function (x) { out.push({ k: kind, n: x.n, l: x.l, s: x.y, it: x }); }); vl.set(out, vl.i); }, function (er) { F.log('Búsqueda', er); });
      }, Promise.resolve()).then(function () { if (me === req) st.textContent = out.length ? '' : 'Sin resultados para «' + inp.value.trim() + '»'; });
    }, 400);
    inp.addEventListener('input', run);
    function edit() { zone = 'in'; vl.focus(false); w.classList.add('sel'); fl.classList.add('edit'); ui.edit(inp, function (ok) { fl.classList.remove('edit'); if (ok) { run(); if (vl.items.length) toList(); } }); }
    function toList() { zone = 'list'; w.classList.remove('sel'); vl.focus(true); }
    function toIn() { zone = 'in'; vl.focus(false); w.classList.add('sel'); }
    s.key = function (k) {
      if (k === 'back' || k === 'left') return ui.rail.enter();
      if (zone === 'in') { if (k === 'ok') edit(); else if (k === 'down' && vl.items.length) toList(); return; }
      if (k === 'up') { if (!vl.move(-1)) toIn(); } else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (k === 'ok') {
        var x = vl.cur(); if (!x) return;
        if (x.k === 'epg' && x.p[0] > Date.now()) return F.showProg(x.c, x.p);
        if (x.c) { F.zap.group('*', x.c.k); pl.live(F.src.pl, x.c); return F.app.go('play'); }
        F.app.go('detail', { kind: x.k, it: x.it });
      }
    };
    s.enter = function (a) { if (a.rail) { toIn(); setTimeout(function () { if (F.app.screen === s && !ui.rail.open && !ui.modal()) edit(); }, 60); } else if (zone === 'list') vl.focus(true); if (s.src !== F.src.live) { s.src = F.src.live; vl.set([]); st.textContent = ''; } };
    return s;
  };
})(window.F);
