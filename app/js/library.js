/* VINIPTV · películas, series, ficha y búsqueda. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, pl = F.player, H = F.header;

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
    F.media.unpeek();
    var x = Object.keys(it).reduce(function (o, k) { o[k] = it[k]; return o; }, {}); if (d && d.x) x.x = d.x;
    pl.vod(F.src.pl, { id: it.id, title: H.title(it.n), sub: [d && d.y, d && d.genre].filter(Boolean).join(' • '), url: F.src.movieUrl(F.src.pl, x), ua: it.ua, cookie: it.ck, dur: d && d.dur, meta: { kind: 'movie', it: lean(it) } }, start);
  };
  F.playEp = function (meta, queue, i, start) {
    F.media.unpeek();
    var e = queue[i];
    pl.vod(F.src.pl, { id: e.id, title: e.n, sub: H.title(meta.it.n) + ', T' + e.s + ' E' + e.e, url: e.u, ua: e.ua, dur: e.dur, meta: meta, queue: queue, qi: i, ep: { s: e.s, e: e.e } }, start);
  };

  function poster(n) { n.lg = ui.logo('poster'); n.nm = el('div', 'nm cut'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); n.st = el('div', 'st'); n.st.appendChild(ui.icon('star')); n.rs = el('div', 'rs'); add(n, n.lg, n.nm, n.b, n.st, n.rs); }

  function lib(kind) {
    var s = { rail: kind }, out = s.el = el('div', 'screen'), e = s.body = el('div', 'fill lib lw bg'), zone = 'grid', cat = null, bad = null, all = [], req = 0, names = { movie: 'Películas', series: 'Series' };
    /* Las categorías se abren a la izquierda, con el mismo panel que los grupos de Directo */
    var gm = F.groupPanel(s, out, function () { return cat; }), gl = gm.list, gBack = false, gn = el('div', 'gname'), gN = el('span', 'cut'), gP = el('span', 'pos');
    add(gn, ui.icon('chev'), gN, gP);
    var clock = el('div', 'clock'), h = el('h1', 'cut'), meta = el('div', 'meta cut dim'), none = el('div', 'empty'), favs = {};
    function make(n) { poster(n); n.sb = el('div', 'sb cut dim'); n.appendChild(n.sb); }
    function fill(n, x) { var t = H.title(x.n), rs = F.src.resOf(x); ui.setLogo(n.lg, x.l, t); n.nm.textContent = t; n.rs.textContent = rs; F.show(n.rs, !!rs); n.sb.textContent = x.sub || [x.y, x.r ? F.rate(x.r) : ''].filter(Boolean).join(' • '); F.show(n.st, !!favs[x.id]); F.show(n.b, !!x.pc); if (x.pc) n.bi.style.width = x.pc + '%'; }
    var SIZE = { posters: { ih: 456, cols: 6, cls: 'po', gap: 4 }, small: { ih: 304, cols: 9, cls: 'po sm', gap: 4 }, list: { ih: 114, cls: 'pl', gap: 6 } }, gr, view;
    function setView() {
      var v = F.store.set().vvod, old = gr, o = SIZE[v] || SIZE.posters; if (v === view) return; view = v;
      gr = new ui.VList({ x: 136, y: 164, w: 1756, h: 912, ih: o.ih, cols: o.cols, cls: o.cls, gap: o.gap, make: make, fill: fill });
      if (old) { e.replaceChild(gr.el, old.el); gr.set(old.items, old.i); gr.focus(old.foc); }
    }
    setView();
    none.style.cssText = 'left:136px;top:200px;width:1400px;font-size:34px';
    var amb = new ui.Ambient(e), aT = 0;
    var tip = ui.tip('añadir a favoritos o cambiar la vista'); add(e, gn, clock, h, meta, tip, gr.el, none);
    /* El fondo toma los colores de la carátula enfocada cuando la selección se detiene */
    function mood() { clearTimeout(aT); aT = setTimeout(function () { var n = gr.el.querySelector('.c.sel .lg'); if (zone === 'grid' && n && n.im) { if (n.im.complete) amb.show(n.im); else n.im.addEventListener('load', mood); } }, 260); }

    function head() {
      var x = gr.cur(), g = all.filter(function (c) { return c.id === cat; })[0], n = gr.items.length; mood(); F.show(tip, !!x);
      gN.textContent = g ? g.n : names[kind]; gP.textContent = n ? F.num(gr.i + 1) + ' de ' + F.num(n) : '';
      h.textContent = x ? H.title(x.n) : ''; meta.textContent = x ? x.sub || [F.src.resOf(x), x.y, x.r ? F.rate(x.r) : ''].filter(Boolean).join(' • ') : '';
    }
    function marks() { favs = {}; user().vfav.forEach(function (f) { if (f.k === kind) favs[f.it.id] = 1; }); }
    function say(t) { none.textContent = t; F.show(none, !!t); }
    function load(id) {
      if (cat === id && gr.items.length) return;
      var me = ++req; cat = id; bad = null; marks(); gr.set([]);
      if (id === '@cont') gr.set(goingOn(kind).map(function (p) { var x = lean(p.it); x.pc = p.d ? p.t / p.d * 100 : 0; x.sub = p.ep ? 'Temporada ' + p.ep.s + ', episodio ' + p.ep.e : p.d ? 'Quedan ' + Math.ceil((p.d - p.t) / 6e4) + ' min' : ''; return x; }));
      else if (id === '@fav') gr.set(user().vfav.filter(function (f) { return f.k === kind; }).map(function (f) { return f.it; }));
      if (id.charAt(0) === '@') { say(gr.items.length ? '' : id === '@cont' ? 'Aquí aparecerán los títulos sin terminar.' : 'Sin favoritos. Mantén pulsado OK sobre un título para añadirlo.'); head(); return; }
      say('Cargando…'); head();
      F.src.vodItems(kind, id).then(function (l) { if (me !== req) return; gr.set(l); say(l.length ? '' : 'Este grupo está vacío.'); head(); }, function (er) { if (me === req) { bad = function () { load(id); }; say(er.message + '. Pulsa OK para reintentar.'); } });
    }
    /* [open]: se queda en las categorías, por ejemplo tras ocultar una */
    function cats(open) {
      bad = null;
      return F.src.vodCats(kind).then(function (l) {
        l = F.grp.shown(kind, F.grp.dress(kind, l)); s.sign = F.grp.sign();
        all = [{ id: '@cont', n: 'Continuar viendo', ic: 'clock' }, { id: '@fav', n: 'Favoritos', ic: 'star' }].concat(l);
        if (!all.some(function (g) { return g.id === cat; })) { cat = null; load(all[goingOn(kind).length ? 0 : Math.min(2, all.length - 1)].id); } else head();
        if (open) openCats();
      }, function (er) { bad = cats; say(er.message + '. Pulsa OK para reintentar.'); });
    }
    function openCats() {
      if (!all.length || F.app.screen !== s) return; var at = 0; all.forEach(function (g, i) { if (g.id === cat) at = i; });
      zone = 'cats'; gr.focus(false); gm.open(names[kind], all, at);
    }
    function closeCats() { zone = 'grid'; gm.close(); gr.focus(true); head(); }
    s.key = function (k) {
      if (zone === 'cats') {
        var g = gl.cur(); if (gm.move(k)) return;
        if (k === 'ok' || k === 'right') { closeCats(); load(g.id); }
        else if (k === 'left' || k === 'back' && gBack) gm.rail(); else if (k === 'back') closeCats();
        else if ((k === 'hold' || k === 'yellow') && g.id.charAt(0) !== '@') ui.choose(g.n, [{ n: 'Ocultar este grupo', act: function () { F.grp.hide([F.grp.key(kind, g)], true); cats(true); ui.toast('Grupo oculto. Puedes mostrarlo en Ajustes'); } }, { n: 'Gestionar grupos', act: function () { F.app.go('groups', { kind: kind }); } }, { n: 'Cancelar' }]);
        return;
      }
      if (k === 'left' && !(gr.items.length && gr.i % gr.cols) || k === 'back' || k === 'chlist') { gBack = k === 'back'; return all.length ? openCats() : ui.rail.enter(); }
      if (!gr.items.length) { if (k === 'ok' && bad) { say('Cargando…'); bad(); } return; }
      if (k === 'up') gr.move(-1); else if (k === 'down') gr.move(1); else if (k === 'right') gr.side(1); else if (k === 'left') gr.side(-1);
      else if (k === 'chup') gr.page(-1); else if (k === 'chdn') gr.page(1);
      else if (k === 'ok') return F.app.go('detail', { kind: kind, it: gr.cur() });
      else if (k === 'hold' || k === 'yellow') {
        var x = gr.cur(), o = [{ n: isFav(kind, x) ? 'Quitar de favoritos' : 'Añadir a favoritos', act: function () { fav(kind, x); marks(); if (cat === '@fav') reload(); else gr.draw(); } }];
        if (cat === '@cont') o.push({ n: 'Quitar de Continuar viendo', act: function () { var u = user(); Object.keys(u.prog).forEach(function (i) { if (u.prog[i].it && u.prog[i].it.id === x.id) delete u.prog[i]; }); F.store.saveUser(F.src.pl.id); reload(); } });
        o.push({ n: 'Cambiar la vista', v: F.VVOD.filter(function (q) { return q[0] === F.store.set().vvod; })[0][1], act: function () { F.chooseView('vvod', F.VVOD, function () { setView(); head(); }); } });
        return ui.choose(x.n, o);
      }
      head();
    };
    function reload() { var i = gr.i, c = cat; cat = null; load(c); gr.set(gr.items, i); head(); }
    s.railBack = function () { if (zone === 'cats') gm.back(); };
    s.enter = function () {
      clock.textContent = F.time(Date.now()); setView(); zone = 'grid'; gm.close(); gr.focus(true);
      if (s.src !== F.src.live) { s.src = F.src.live; req++; cat = null; all = []; gr.set([]); say('Cargando…'); head(); cats(); return; }
      if (s.sign !== F.grp.sign()) { cats(); return; }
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
    var s = {}, e = s.el = el('div', 'screen det bg'), bd = el('div', 'bd'), lg = ui.logo('poster'), tx = el('div', 'tx'), h = el('h1', 'two'), meta = el('div', 'meta dim cut'), p = el('p', 'two'), cast = el('div', 'cast dim cut'), bg = el('div', 'bdg'), snd = el('div', 'cast dim cut'), sbs = el('div', 'cast dim cut'), ac = el('div', 'ac'), fa = new ui.Focus(ac);
    var kind, it, d, sea = 0, zone = 'ac', req = 0, long = false;
    add(tx, h, meta, bg, p, cast, snd, sbs);
    var eps = new ui.VList({ x: 96, y: 648, w: 1728, h: 432, ih: 104, gap: 4, cls: 'ep', make: function (n) { n.no = el('div', 'no dim'); n.nm = el('div', 'nm cut'); n.du = el('div', 'du dim'); n.b = el('div', 'bar'); n.b.style.cssText = 'position:absolute;left:100px;right:330px;bottom:6px'; n.bi = el('i'); n.b.appendChild(n.bi); add(n, n.no, n.nm, n.du, n.b); },
      fill: function (n, x) { var g = user().prog[x.id]; n.no.textContent = x.e; n.nm.textContent = x.n; n.du.textContent = g && g.done ? 'Visto' : [(function (t) { return t ? H.res(t) : ''; })(x.tech || F.src.tech(x.id)), x.dur ? F.mins(x.dur) : ''].filter(Boolean).join(' • '); var f = g && !g.done && g.d ? g.t / g.d : 0; F.show(n.b, f > 0); n.bi.style.width = f * 100 + '%'; } });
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
      if (d.yt) ac.appendChild(ui.btn('Tráiler', trailer));
      if (d.plot && long) ac.appendChild(ui.btn('Sinopsis', function () { var q = ui.choose(H.title(it.n), [{ n: 'Cerrar' }], d.plot).el.firstChild; q.classList.add('read'); q.style.top = (1080 - q.offsetHeight) / 2 + 'px'; }));
      ac.appendChild(ui.btn(isFav(kind, it) ? 'Quitar de favoritos' : 'Añadir a favoritos', function () { fav(kind, it); build(true); }));
      var a = fa.all(); if (zone === 'ac') fa.set(a[F.clamp(at, 0, a.length - 1)]);
    }
    function fill() {
      F.toggle(e, 'mov', kind === 'movie'); h.textContent = H.title(it.n); ui.setLogo(lg, (d && d.l) || it.l, H.title(it.n));
      var t = tech(), b = t ? H.badges(t) : [H.titleRes(it.n)].filter(Boolean), mv = kind === 'movie';
      F.clear(bg); b.forEach(function (x, i) { bg.appendChild(el('span', i ? '' : 'one', x)); }); F.show(bg, b.length > 0);
      snd.textContent = mv && t && t.a.length ? 'Audio: ' + t.a.map(function (x) { return [x.l, [x.c, H.surround(x.ch)].filter(Boolean).join(' ')].filter(Boolean).join(', '); }).join(' • ') : ''; sbs.textContent = mv && t && t.s.length ? 'Subtítulos: ' + t.s.join(', ') : '';
      var r = d && d.r || it.r;
      meta.textContent = [d && d.y || it.y, d && d.dur ? F.mins(d.dur) : '', d && d.genre, r ? F.rate(r) : ''].filter(Boolean).join(' • ');
      p.textContent = d ? d.plot || '' : 'Cargando ficha…'; cast.textContent = d && d.cast ? 'Con ' + d.cast : '';
      p.style.webkitLineClamp = (h.offsetHeight > 80 ? 4 : 5) + (mv ? 1 : 0) - (b.length && !mv ? 1 : 0); long = p.scrollHeight > p.clientHeight + 4; mood();
      bd.style.backgroundImage = d && d.bd ? 'url("' + d.bd.replace(/["\\\n]/g, '') + '")' : 'none';
      F.show(eps.el, kind === 'series');
    }
    /* Con el foco en un episodio, la cabecera cuenta ese episodio; mantener OK abre la sinopsis entera */
    function lead() {
      var x = zone === 'eps' && eps.cur(); if (!x) return fill();
      var t = x.tech || F.src.tech(x.id), b = t ? H.badges(t) : [];
      F.clear(bg); b.forEach(function (y, i) { bg.appendChild(el('span', i ? '' : 'one', y)); }); F.show(bg, b.length > 0);
      meta.textContent = ['T' + x.s + ' E' + x.e, x.n, x.dur ? F.mins(x.dur) : ''].filter(Boolean).join(' • ');
      p.textContent = x.p || 'Sin sinopsis.'; p.style.webkitLineClamp = (h.offsetHeight > 80 ? 4 : 5) - (b.length ? 1 : 0); cast.textContent = x.p && p.scrollHeight > p.clientHeight + 4 ? 'Mantén pulsado OK para leerla completa.' : '';
    }
    function about(x) {
      var l = allEps(), g = user().prog[x.id], o = ui.choose(x.n, [{ n: g && !g.done && g.t > 0 ? 'Continuar en ' + F.clock(g.t) : 'Reproducir', act: function () { play(l, l.indexOf(x)); } }, { n: 'Cerrar' }], x.p || 'Sin sinopsis.'), q = o.el.firstChild;
      q.classList.add('read'); q.insertBefore(el('div', 'dim sub', ['Temporada ' + x.s + ', episodio ' + x.e, x.dur ? F.mins(x.dur) : ''].filter(Boolean).join(' • ')), q.childNodes[1]); q.style.top = (1080 - q.offsetHeight) / 2 + 'px';
    }
    /* Episodio que toca ver; de él se muestra la calidad de la serie */
    function next() { if (!d || kind === 'movie' || !d.seasons || !d.seasons.length) return null; var i = resumeAt(); return allEps()[i < 0 ? 0 : i]; }
    function tech() { if (!d) return null; var x = next(); return kind === 'movie' ? d.tech || F.src.tech(it.id) : x && (x.tech || F.src.tech(x.id)); }
    function peek() {
      var me = req, x = next(), m; if (!d || tech() || pl.mode || kind !== 'movie' && !x) return;
      if (!x) { m = {}; Object.keys(it).forEach(function (k) { m[k] = it[k]; }); if (d.x) m.x = d.x; }
      setTimeout(function () { if (me !== req || F.app.screen !== s || pl.mode) return; F.media.peek(x ? x.u : F.src.movieUrl(F.src.pl, m), (x ? x.ua : it.ua) || F.src.ua(F.src.pl), function (t) { if (!t || me !== req) return; F.src.keepTech(x ? [x.id, it.id] : [it.id], t); if (F.app.screen === s) { lead(); if (zone === 'ac') build(true); eps.draw(); } }); }, 350);
    }
    /* La app de YouTube de la TV no siempre abre el vídeo pedido: el código QR es el camino seguro */
    function trailer() {
      var u = 'https://www.youtube.com/watch?v=' + d.yt, o = ui.choose('Tráiler', [{ n: 'Abrir YouTube en la TV', act: function () {
        try { tizen.application.launchAppControl(new tizen.ApplicationControl('http://tizen.org/appcontrol/operation/default', null, null, null, [new tizen.ApplicationControlData('PAYLOAD', ['#play?v=' + d.yt])]), '111299001912', F.noop, function (e) { F.log('YouTube', e); ui.toast('No se pudo abrir YouTube'); }); } catch (e) { F.log('YouTube', e); ui.toast('No se pudo abrir YouTube'); }
      } }, { n: 'Cerrar' }], 'Escanea el código para verlo en el móvil.'), g = o.el.firstChild, q = el('div', 'tqr'); q.appendChild(F.qrCanvas(u, 380)); g.insertBefore(q, g.lastChild); g.style.top = (1080 - g.offsetHeight) / 2 + 'px';
    }
    s.leave = function () { F.media.unpeek(); };
    s.enter = function (a) {
      if (!a.it) { lead(); build(); peek(); if (kind === 'series') { eps.draw(); } return; }        /* vuelve del reproductor */
      var me = ++req; kind = a.kind; it = a.it; d = null; sea = 0; zone = 'ac'; eps.focus(false); eps.set([]); fill(); build();
      var get = kind === 'series' && F.src.pl.type === 'm3u' && !it.eps ? F.src.vodAll('series').then(function (l) { return l.filter(function (x) { return x.id === it.id; })[0] || it; }) : Promise.resolve(it);
      get.then(function (x) { it = x; return F.src.detail(kind, it); }).catch(function (er) { return { plot: kind === 'movie' ? '' : er.message, seasons: [] }; }).then(function (r) {
        if (me !== req) return; d = r;
        if (kind === 'series' && d.seasons.length) { var l = allEps(), i = resumeAt(), at = 0; if (i >= 0) { d.seasons.forEach(function (q, j) { var y = q.eps.indexOf(l[i]); if (y >= 0) { sea = j; at = y; } }); } eps.set(d.seasons[sea].eps, at); }
        else if (kind === 'series') d.plot = d.plot || 'El servidor no ofrece episodios de esta serie.';
        fill(); build(); peek();
      });
    };
    s.key = function (k) {
      if (k === 'back') return F.app.back();
      if (zone === 'eps') {
        if (k === 'up') { if (!eps.move(-1)) { zone = 'ac'; eps.focus(false); fa.on(); } lead(); } else if (k === 'down') { eps.move(1); lead(); } else if (k === 'chup') { eps.page(-1); lead(); } else if (k === 'chdn') { eps.page(1); lead(); }
        else if (k === 'hold' || k === 'yellow') about(eps.cur());
        else if (k === 'ok') { var l = allEps(); play(l, l.indexOf(eps.cur())); }
        return;
      }
      if (k === 'down' && kind === 'series' && eps.items.length) { zone = 'eps'; fa.off(); eps.focus(true); lead(); return; }
      fa.key(k);
    };
    return s;
  };

  /* ---- Búsqueda ---- */
  F.screens.search = function () {
    var s = { rail: 'search' }, e = s.el = el('div', 'screen frm bg'), fl = el('div', 'fld'), w = el('div', 'in'), inp = el('input'), st = el('div', 'empty'), zone = 'in', on = '', req = 0, sb = el('div', 'scope'), fs = new ui.Focus(sb), PH = { '': 'Canales, programas, películas o series', live: 'Canales y programas', movie: 'Películas', series: 'Series' }, KN = { live: 'Canal', epg: 'En la guía', movie: 'Película', series: 'Serie' };
    inp.type = 'text'; inp.placeholder = PH['']; w.appendChild(inp); fl.appendChild(w); fl.style.cssText = 'position:absolute;left:152px;top:130px;width:1544px';
    /* La TV no da a las apps lo que se dicta: lo escribe su propio teclado mientras se mantiene pulsado el micrófono del mando */
    var mic = el('div', 'mic'), SAY = 'Mantén pulsado el micrófono del mando y di qué quieres buscar.'; mic.appendChild(ui.icon('mic'));
    st.style.cssText = 'left:178px;top:310px;width:1400px';
    var vl = new ui.VList({ x: 152, y: 360, w: 1640, h: 720, ih: 104, gap: 8, cls: 'sr', make: function (n) { n.lg = ui.logo(); n.n = el('div', 'n cut'); n.s = el('div', 's cut dim'); n.k = el('div', 'k dim'); add(n, n.lg, n.n, n.s, n.k); },
      fill: function (n, x) { ui.setLogo(n.lg, x.l, x.n); n.n.textContent = x.n; n.s.textContent = x.s || ''; F.toggle(n, 'one', !x.s); n.k.textContent = KN[x.k]; } });
    add(e, el('h1', null, 'Buscar'), fl, mic, sb, st, vl.el);
    function scope() {
      F.clear(sb); [['', 'Todo'], ['live', 'Canales'], ['movie', 'Películas'], ['series', 'Series']].forEach(function (x) { if (x[0] && x[0] !== 'live' && !F.src.kinds[x[0]]) return; var b = ui.btn(x[1], function () { on = x[0]; inp.placeholder = PH[on]; scope(); run(); }, on === x[0] ? 'on' : ''); b.id_ = x[0]; sb.appendChild(b); });
      if (zone === 'sc') fs.set(fs.all().filter(function (b) { return b.id_ === on; })[0]);
    }
    function match(l, q, max) {
      var ws = q.split(/\s+/), a = [], b = [], i, n, ok;
      for (i = 0; i < l.length; i++) { n = F.norm(l[i].n); ok = ws.every(function (x) { return n.indexOf(x) >= 0; }); if (ok) (n.indexOf(q) === 0 ? a : b).push(l[i]); if (a.length >= max) break; }
      return a.concat(b).slice(0, max);
    }
    var run = F.debounce(function () {
      var q = F.norm(inp.value.trim()), me = ++req, out = [], few = on ? 100 : 20;
      if (q.length < 2) { vl.set([]); st.textContent = q ? 'Escribe al menos dos letras' : ''; return; }
      if (!on || on === 'live') { match(F.src.channels('*'), q, few).forEach(function (c) { var p = F.epg.at(c, Date.now()); out.push({ k: 'live', n: c.n, l: c.l, s: p ? p[2] : '', c: c }); });
      F.epg.search(q, few).filter(function (r) { return !F.store.user(F.src.pl.id).hidden[r.ch.g]; }).forEach(function (r) { out.push({ k: 'epg', n: r.p[2], l: r.ch.l, s: r.ch.n + ', ' + F.dayName(r.p[0]).toLowerCase() + ' a las ' + F.time(r.p[0]), c: r.ch, p: r.p }); }); }
      vl.set(out, 0); st.textContent = on === 'live' ? '' : on ? 'Buscando…' : 'Buscando en películas y series…';
      ['movie', 'series'].filter(function (x) { return !on || on === x; }).reduce(function (a, kind) {
        return a.then(function () { return me === req ? F.src.findable(kind) : []; }).then(function (l) { if (me !== req) return; match(l, q, on ? 200 : 40).forEach(function (x) { out.push({ k: kind, n: H.title(x.n), l: x.l, s: [F.src.resOf(x), x.y].filter(Boolean).join(' • '), it: x }); }); vl.set(out, vl.i); }, function (er) { F.log('Búsqueda', er); });
      }, Promise.resolve()).then(function () { if (me === req) st.textContent = out.length ? '' : 'Sin resultados para «' + inp.value.trim() + '»'; });
    }, 400);
    inp.addEventListener('input', run);
    function edit(voice) { toIn(); fl.classList.add('edit'); if (voice) inp.value = ''; if (!inp.value) { vl.set([]); st.textContent = SAY; } ui.edit(inp, function (ok) { fl.classList.remove('edit'); if (st.textContent === SAY) st.textContent = ''; if (voice && !ok) run(); if (ok) { run(); if (vl.items.length) toList(); } }); }
    function toMic() { zone = 'mic'; w.classList.remove('sel'); mic.classList.add('sel'); }
    function toList() { zone = 'list'; w.classList.remove('sel'); fs.set(null); vl.focus(true); }
    function toScope() { zone = 'sc'; w.classList.remove('sel'); mic.classList.remove('sel'); vl.focus(false); scope(); }
    function toIn() { zone = 'in'; mic.classList.remove('sel'); vl.focus(false); fs.set(null); w.classList.add('sel'); }
    s.key = function (k) {
      if (zone === 'sc' && (k === 'left' || k === 'right' || k === 'ok')) { var was = fs.cur; if (k === 'left' && was === fs.all()[0]) return ui.rail.enter(); fs.key(k); return; }
      if (zone === 'mic') { if (k === 'left') toIn(); else if (k === 'down') toScope(); else if (k === 'ok') edit(true); else if (k === 'back') { toIn(); ui.rail.enter(); } return; }
      if (k === 'back' || k === 'left') return ui.rail.enter();
      if (zone === 'in') { if (k === 'ok') edit(); else if (k === 'right') toMic(); else if (k === 'down') toScope(); return; }
      if (zone === 'sc') { if (k === 'up') toIn(); else if (k === 'down' && vl.items.length) toList(); return; }
      if (k === 'up') { if (!vl.move(-1)) toScope(); } else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (k === 'ok') {
        var x = vl.cur(); if (!x) return;
        if (x.k === 'epg' && x.p[0] > Date.now()) return F.showProg(x.c, x.p);
        if (x.c) { F.zap.group('*', x.c.k); pl.live(F.src.pl, x.c); return F.app.go('play'); }
        F.app.go('detail', { kind: x.k, it: x.it });
      }
    };
    s.enter = function (a) { if (a.rail) { toIn(); setTimeout(function () { if (F.app.screen === s && !ui.rail.open && !ui.modal()) edit(); }, 60); } else if (zone === 'list') vl.focus(true); if (s.src !== F.src.live) { s.src = F.src.live; vl.set([]); st.textContent = ''; } if (a.rail || !sb.firstChild) scope(); };
    return s;
  };
})(window.F);
