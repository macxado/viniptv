/* VINIPTV · pantalla de inicio: lo que se dejó a medias, los canales favoritos, los partidos de hoy y lo último que ha llegado. Cada fila sale solo si tiene algo.
   Mismas filas, orden y textos que android/…/ui/Home.kt. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, foot = F.foot, pl = F.player, H = F.header, S = F.store.set, MANY = 20, X = 152;
  function part(g) { return g.ep ? 'Temporada ' + g.ep.s + ', episodio ' + g.ep.e : ''; }
  function rest(g) { return g.d > 0 && g.t > 0 ? 'Quedan ' + F.mins(Math.max(6e4, g.d - g.t)) : ''; }
  function open(x) { return (foot.on[x.id] || []).filter(function (s) { return F.src.free(s.ch); })[0]; }
  function tune(c, group) { F.pin.channel(c, function () { F.zap.group(group || '*', c.k); pl.live(F.src.pl, c); F.app.go('play'); }); }

  F.screens.home = function () {
    var s = { rail: 'home' }, e = s.el = el('div', 'screen hm bg'), w = el('div', 'wrap'), hero = el('div', 'hero'), clock = el('div', 'clock'), none = el('div', 'nada'), nf = new ui.Focus(none), amb = new ui.Ambient(e);
    var pic = el('div', 'pic'), pi = el('div', 'pi'), po = ui.logo('poster'), cr = el('div', 'crs'), c0 = F.fut.shield(), c1 = F.fut.shield(), h0 = el('div', 'h0'), h1 = el('h1', 'two'), h2 = el('div', 'h2 cut'), hb = el('div', 'hb'), bar = el('div', 'bar'), bi = el('i'), left = el('span'), ac = el('div', 'ac'), fa = new ui.Focus(ac);
    pic.appendChild(pi); add(cr, c0, c1); bar.appendChild(bi); add(hb, bar, left); var tx = el('div', 'htx'); add(tx, h0, h1, h2, hb, ac); add(hero, pic, cr, po, tx); add(w, hero, clock, none); e.appendChild(w);
    var rows = [], zone = '', at = {}, top = null, timer = 0, fresh = [], of = '', finding = false, again = false, shown = '', off = 0;

    /* ---- Tarjetas ---- */
    function now(n, c) {
      if (!n.nm) { n.lg = ui.logo(); n.nm = el('div', 'nm cut'); n.pg = el('div', 'pg cut'); n.lf = el('div', 'lf cut'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); add(n, n.lg, n.nm, n.pg, n.lf, n.b); }
      var t = Date.now(), p = F.epg.at(c, t); ui.setLogo(n.lg, c.l, c.n); F.put(n.nm, c.n); F.put(n.pg, p ? p[2] : F.epg.loading(c) ? 'Cargando guía…' : 'Sin información'); F.toggle(n, 'no', !p);
      F.put(n.lf, p ? 'Quedan ' + F.mins(Math.max(6e4, p[1] - t)) : ''); F.show(n.b, !!p); if (p) n.bi.style.width = (t - p[0]) / (p[1] - p[0]) * 100 + '%';
    }
    function cover(n, x) {
      if (!n.nm) { n.lg = ui.logo('poster'); n.nm = el('div', 'nm cut'); n.sb = el('div', 'sb cut'); n.b = el('div', 'bar'); n.bi = el('i'); n.b.appendChild(n.bi); n.st = el('div', 'st'); n.st.appendChild(ui.icon('star')); add(n, n.lg, n.nm, n.sb, n.b, n.st); }
      var t = H.title(x.it.n), f = x.d > 0 && x.t > 0 ? x.t / x.d : 0; ui.setLogo(n.lg, x.it.l, t); F.put(n.nm, t); F.put(n.sb, x.go ? x.ep ? 'T' + x.ep.s + ' E' + x.ep.e : rest(x) : [F.src.resOf(x.it), x.it.y].filter(Boolean).join(' • ')); F.show(n.b, f > 0); n.bi.style.width = Math.max(3, f * 100) + '%'; F.show(n.st, !x.go && F.vodFav.is(x.k, x.it));
    }
    function hide(x) { if (!S().noScore) return x; var o = {}; Object.keys(x).forEach(function (k) { o[k] = x[k]; }); o.score = null; o.pens = null; o.goals = []; return o; }

    /* ---- Lo que hay que enseñar ---- */
    function games() {
      if (!S().football || foot.day !== 0) return []; var t = foot.teams();
      function rank(x) { var m = foot.mine(x, t), l = x.state === 'live'; return [x.state === 'done' ? 3 : m ? 0 : l ? 1 : 2, m ? 0 : 1, l ? 0 : 1, open(x) ? 0 : 1, x.at, x.comp.rank]; }
      return (foot.list || []).map(function (x, i) { return { x: x, r: rank(x).concat(i) }; }).sort(function (a, b) { for (var i = 0; i < 7; i++) if (a.r[i] !== b.r[i]) return a.r[i] - b.r[i]; return 0; }).slice(0, MANY).map(function (q) { return hide(q.x); });
    }
    function plan() {
      var favs = F.src.channels('fav').filter(F.src.free), ch = (favs.length ? favs : F.src.channels('recent').filter(F.src.free)).slice(0, MANY), g = games(), t = foot.teams(), hot, go = F.goingOn().filter(function (x) { return F.src.openItem(x.k, x.it); }).slice(0, MANY), l = [];
      hot = g.filter(function (x) { return x.state === 'live' && foot.mine(x, t) && open(x); })[0]; top = hot ? { x: hot } : go.length ? { g: go.shift() } : null;
      l.push({ id: 'canales', name: 'Tus canales ahora', w: 384, h: 196, cls: 'now', l: ch, key: function (c) { return c.k; }, fill: now, ok: function (c) { tune(c, favs.length ? 'fav' : '*'); }, hold: function (c) { ui.choose(c.n, [{ ic: 'play', n: 'Ver ahora', act: function () { tune(c, favs.length ? 'fav' : '*'); } }].concat(c.a ? [{ ic: 'back', n: 'Ver programas anteriores', act: function () { F.showArchive(c); } }] : [], [F.favOpt(F.isFav(c), function () { F.toggleFav(c); draw(); })], favs.length > 1 ? [{ ic: 'updown', n: 'Ordenar favoritos', act: function () { F.app.go('order'); } }] : [])); } });
      l.push({ id: 'partidos', name: g.every(function (x) { return foot.mine(x, t); }) ? 'Hoy juegan tus equipos' : 'Partidos de hoy', w: 554, h: 288, l: g.filter(function (x) { return x !== hot; }), key: function (x) { return x.id + x.state; }, make: function (x) { return F.fut.card(x, 288); }, fill: function (n, x) { F.fut.fill(n, x, t); }, ok: function (x) { F.fut.open(x, draw); }, hold: function (x) { F.fut.open(x, draw); } });
      l.push({ id: 'seguir', name: 'Continuar viendo', w: 232, h: 428, cls: 'cov', l: go, key: function (x) { return x.id; }, fill: cover, ok: carry, hold: function (x) { ui.choose(H.title(x.it.n), [{ ic: 'play', n: 'Continuar', act: function () { carry(x); } }, { ic: 'info', n: 'Ver la ficha', act: function () { F.openDetail(x.k, x.it); } }, { ic: 'close', n: 'Quitar de Continuar viendo', act: function () { F.forget(x.it); draw(); } }]); } });
      l.push({ id: 'nuevo', name: 'Añadido hace poco', w: 232, h: 428, cls: 'cov', l: fresh, key: function (x) { return x.k + x.it.id; }, fill: cover, ok: function (x) { F.openDetail(x.k, x.it); }, hold: function (x) { ui.choose(H.title(x.it.n), [{ ic: 'info', n: 'Ver la ficha', act: function () { F.openDetail(x.k, x.it); } }, F.favOpt(F.vodFav.is(x.k, x.it), function () { F.vodFav.toggle(x.k, x.it); draw(); })]); } });
      return l.filter(function (r) { return r.l.length; });
    }
    function carry(x) { F.carryOn(x); }

    /* ---- Destacado: el partido de tu equipo o lo que se dejó a medias. Los botones siguen ahí aunque cambie ---- */
    function lead() {
      var x = top && top.x, g = top && top.g, t, k, on = fa.cur ? fa.all().indexOf(fa.cur) : 0, key = x ? 'x' + x.id : g ? g.it.id : ''; F.show(hero, !!top); if (!top) { shown = ''; amb.show(null); return; }
      h0.textContent = x ? 'Ahora juega tu equipo' : 'Sigue donde lo dejaste'; h1.textContent = x ? x.home.s + ' – ' + x.away.s : H.title(g.it.n);
      h2.textContent = x ? [x.comp.n, x.score ? F.fut.dash(x.score) : '', x.clock, (open(x) || { ch: {} }).ch.n].filter(Boolean).join('  •  ') : part(g); F.show(h2, !!h2.textContent);
      t = !x && g.d > 0 && g.t > 0; F.show(hb, !!t); if (t) { bi.style.width = g.t / g.d * 100 + '%'; left.textContent = rest(g); }
      if (shown === key) return; shown = key; F.show(cr, !!x); F.show(po, !x); pi.style.backgroundImage = 'none'; pic.classList.remove('on'); F.clear(ac); fa.cur = null;
      add(ac, ui.btn(x ? 'Ver el partido' : 'Continuar', function () { if (top.x) { var o = open(top.x); if (o) F.watch(o.ch); } else carry(top.g); }), ui.btn(x ? 'Detalles' : 'Ver la ficha', function () { if (top.x) F.fut.open(top.x, draw); else F.openDetail(top.g.k, top.g.it); })); ac.firstChild.insertBefore(ui.icon('play'), ac.firstChild.firstChild);
      if (zone === 'hero') fa.set(fa.all()[Math.max(0, on)]);
      if (x) { amb.show(null); k = foot.kits(x.home, x.away); pi.style.backgroundImage = 'linear-gradient(to right,' + k[0] + ' 20%,' + k[1] + ')'; pic.classList.add('on'); c0.put(x.home, true); c1.put(x.away, true); return; }
      ui.setLogo(po, g.it.l, H.title(g.it.n)); F.wire.img(g.it.l || '', function (u) { if (!u) return amb.show(null); var i = new Image(); i.onload = function () { if (shown === key) amb.show(i); }; i.src = u; });
      if (F.extra.tmdb()) F.extra.info(g.k, g.it).then(function (r) { if (!r || !r.bd || shown !== key) return; var i = new Image(); i.onload = function () { if (shown !== key) return; pi.style.backgroundImage = 'url("' + r.bd.replace(/["\\\n]/g, '') + '")'; pic.classList.add('on'); F.show(po, false); }; i.src = r.bd; }).catch(function (x) { F.log('TMDB', x); });
    }

    /* ---- Filas. Las tarjetas se crean al acercarse y lo que ya estaba pintado se aprovecha ---- */
    function draw() {
      if (F.app.screen !== s || !F.src.pl) return; var old = {}, y, l = plan(), focused = zone; rows.forEach(function (r) { old[r.id] = r; }); lead(); clock.textContent = F.time(Date.now()); y = top ? 556 : 104;
      rows = l.map(function (r) {
        var o = old[r.id], ks = r.l.map(r.key), i; r.y = y; y += r.h + 108; delete old[r.id];
        if (o) { r.el = o.el; r.t = o.t; r.tr = o.tr; i = ks.indexOf(at[r.id]); r.i = i >= 0 && (o.i || zone === r.id) ? i : Math.min(o.i, r.l.length - 1); r.x = o.x; r.n = {}; Object.keys(o.n).forEach(function (k) { if (ks.indexOf(k) >= 0) r.n[k] = o.n[k]; else r.tr.removeChild(o.n[k]); }); }
        else { r.el = el('div', 'rw'); r.t = el('h3'); r.tr = el('div', 'tr_'); add(r.el, r.t, r.tr); w.appendChild(r.el); i = ks.indexOf(at[r.id]); r.i = Math.max(0, i); r.x = 0; r.n = {}; }
        r.ks = ks; r.t.textContent = r.name; return r;
      });
      Object.keys(old).forEach(function (k) { w.removeChild(old[k].el); }); s.end = y;
      var nada = !top && !rows.length; F.show(none, nada && !s.wait); if (nada && !none.firstChild) add(none, el('h2', null, 'Aquí verás lo tuyo'), el('p', 'dim', F.src.kid() && !F.src.channels('*').length ? 'Elige qué puede ver este perfil en Ajustes › Perfiles.' : 'Tus canales favoritos, lo que dejes a medias y los partidos de hoy.'), ui.btn('Ver los canales', function () { F.app.go('tv'); })); if (!nada) { F.clear(none); nf.cur = null; }
      if (focused === 'hero' && !top || focused === 'none' && !nada || focused && focused !== 'hero' && focused !== 'none' && !row(focused) || !focused) zone = first(); place();
    }
    function first() { return top ? 'hero' : rows.length ? rows[0].id : 'none'; }
    function row(id) { return rows.filter(function (r) { return r.id === id; })[0]; }
    function put(n, t) { n.style.transform = n.style.webkitTransform = t; }
    /* moving: solo se mueve el foco. Lo ya pintado no se rellena, salvo lo que estaba lejos y vuelve a estar cerca */
    function place(moving) {
      var r = row(zone), step, fit; off = !r || r === rows[0] && !top ? 0 : F.clamp(r.y - 60, 0, Math.max(0, s.end - 1080)); if (r && r.y + r.h + 90 > off + 1080) off = r.y + r.h + 90 - 1080;
      put(w, 'translateY(' + -off + 'px)'); if (zone === 'hero') fa.on(); else fa.off(); if (zone === 'none') nf.on(); else nf.off();
      rows.forEach(function (q) {
        step = q.w + 20; fit = Math.floor((1768 + 20) / step); if (q.i < q.x) q.x = q.i; if (q.i >= q.x + fit) q.x = q.i - fit + 1; q.x = F.clamp(q.x, 0, Math.max(0, q.l.length - fit)); q.el.style.top = q.y + 'px'; put(q.tr, 'translateX(' + -q.x * step + 'px)');
        if (q.y > off + 1500 || q.y + q.h < off - 700) { q.far = true; return; } var keep = moving === true && !q.far; q.far = false;
        q.l.forEach(function (x, i) { var k = q.ks[i], n = q.n[k], old = !!n; if (!n && (i < q.x - 2 || i > q.x + fit + 1)) return; if (!n) { n = q.n[k] = q.make ? q.make(x) : el('div', 'cd ' + q.cls); n.style.width = q.w + 'px'; n.style.height = q.h + 'px'; q.tr.appendChild(n); } F.css(n, 'left', X + i * step + 'px'); F.css(n, 'top', '0px'); if (!old || !keep) q.fill(n, x); F.toggle(n, 'sel', q === r && i === q.i); });
      });
    }

    /* ---- Partidos y novedades, sin estorbar a lo demás ---- */
    function ball() { clearTimeout(timer); if (F.app.screen !== s || !S().football) return; foot.day = 0; foot.load().then(function (ok) { if (F.app.screen !== s) return; if (ok) { draw(); foot.ask(); find(); } timer = setTimeout(ball, foot.wait()); }, function (x) { F.log('Fútbol', x); }); }
    function find() { if (!foot.list || F.app.screen !== s) return; if (finding) { again = true; return; } finding = true; foot.find().then(function (ok) { if (ok && !ui.modal()) draw(); }, function (x) { F.log('Canales de los partidos', x); }).then(function () { setTimeout(function () { finding = false; if (again) { again = false; find(); } }, F.epg.wanting() ? 4000 : 1200); }); }
    function news() {
      var k = F.grp.sign() + F.src.t, out = []; if (of === k) return; if (of) { fresh = []; } of = k;
      setTimeout(function () { ['movie', 'series'].reduce(function (a, kind) { return a.then(function () { return of === k && F.src.kinds[kind] ? F.src.newest(kind, MANY) : []; }).then(function (l) { if (of !== k) return; out = out.concat(l.map(function (x) { return { k: kind, it: x }; })).sort(function (p, q) { return q.it.ad - p.it.ad; }).slice(0, MANY); fresh = out; if (l.length && !ui.modal()) draw(); }); }, Promise.resolve()).catch(function (x) { if (of === k) of = ''; F.log('Inicio', x); }); }, 900);
    }
    F.on('epg', F.debounce(function () { if (F.app.screen !== s) return; if (S().football) find(); if (!ui.modal()) place(); }, 400));
    ['user', 'foot', 'avisos', 'source'].forEach(function (ev) { F.on(ev, function () { if (F.app.screen !== s || ui.modal()) return; if (ev === 'foot') ball(); if (ev === 'source' || ev === 'user') news(); draw(); }); });

    s.key = function (k) {
      var r = row(zone), i = rows.indexOf(r); if (k === 'back') return ui.rail.enter();
      if (zone === 'none') { if (k === 'left') ui.rail.enter(); else nf.key(k); return; }
      if (zone === 'hero') { if (k === 'down') { if (rows.length) { zone = rows[0].id; place(true); } } else if (!fa.key(k) && k === 'left') ui.rail.enter(); return; }
      if (!r) return; if (k === 'up' || k === 'chup') { zone = i ? rows[i - 1].id : top ? 'hero' : zone; return place(true); } if (k === 'down' || k === 'chdn') { if (rows[i + 1]) { zone = rows[i + 1].id; place(true); } return; }
      if (k === 'left' && !r.i) return ui.rail.enter(); if (k === 'left' || k === 'right') { r.i = F.clamp(r.i + (k === 'left' ? -1 : 1), 0, r.l.length - 1); at[r.id] = r.ks[r.i]; return place(true); }
      at[r.id] = r.ks[r.i]; if (k === 'ok' || k === 'play' || k === 'playpause') r.ok(r.l[r.i]); else if (k === 'hold' || k === 'info' || k === 'yellow') r.hold(r.l[r.i]);
    };
    s.enter = function (a) {
      if (pl.mode) pl.stop(); if (a.rail) { zone = ''; at = {}; rows.forEach(function (r) { r.i = 0; r.x = 0; }); } if (s.src !== F.src.live) { s.src = F.src.live; foot.on = {}; foot.looked = false; }
      draw(); ball(); news(); if (F.src.kid() || F.pin.on()) ['movie', 'series'].forEach(function (k) { F.src.place(k, { id: '' }).then(draw); });
    };
    s.leave = function () { clearTimeout(timer); };
    s.railBack = function () { place(); };
    s.tick = function () { if (!ui.modal()) draw(); };
    return s;
  };
})(window.F);
