/* VINIPTV · TV a la carta: grupos → canales → días y programas. Mismas reglas que android/…/ui/Past.kt y data/Epg.kt. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, pl = F.player;

  /* Medianoche de hace «back» días, en la hora de la TV */
  function dayStart(back, now) { var d = new Date(now); return new Date(d.getFullYear(), d.getMonth(), d.getDate() - back).getTime(); }
  function hourAfter(t) { var d = new Date(t); d.setMinutes(0, 0, 0); return d.getTime() + 36e5; }
  function block(a, b) { return [a, b, 'Emisión de las ' + F.time(a), '']; }
  F.dayStart = dayStart;

  /* Lo que se puede ver de un día, en orden. Donde la guía no llega se ofrecen tramos de una
     hora: muchos proveedores guardan la emisión, pero no la programación. */
  F.archiveDay = function (l, days, back, now) {
    var lo = Math.max(dayStart(back, now), now - days * 864e5 + 6e4), hi = Math.min(dayStart(back - 1, now), now), out = [], t = lo, i, p;
    function fill(to, end) { while (to - t >= 18e5 || (t === lo && to - t >= 6e5)) { var e = Math.min(hourAfter(t), end); if (e - t >= 6e5) out.push(block(t, e)); t = e; } }
    for (i = 0; i < l.length; i++) {
      p = l[i]; if (p[1] <= lo || p[0] >= hi) continue;
      if (p[0] > t) fill(p[0], p[0]); if (p[0] >= lo) out.push(p); t = Math.max(t, p[1]);
    }
    if (hi > t) fill(hi, Infinity);
    return out;
  };
  /* El programa que sigue a otro en el archivo; sin guía, la hora siguiente */
  F.archiveNext = function (ch, p) {
    var l = F.epg.pastOf(ch), n = null, i;
    for (i = 0; i < l.length && !n; i++) if (l[i][0] >= p[1] - 6e4) n = l[i];
    return n && n[0] < p[1] + 6e5 ? n : block(p[1], Math.min(p[1] + 36e5, n ? n[0] : Infinity));
  };
  F.daysText = function (c) { return c.a === 1 ? 'Último día' : 'Últimos ' + c.a + ' días'; };

  F.playArchive = function (c, p, start) { pl.archive(F.src.pl, c, p, start); F.app.go('play'); };
  F.showArchive = function (c) {
    if (F.app.screen === F.app.at('play') && F.app.from() === 'past') { pl.stop(); return F.app.back(); }
    F.pin.channel(c, function () { F.app.go('past', { ch: c }); });
  };

  F.openCarta = function () { pl.stop(); F.app.go('carta', { root: true }); };

  /* Canales con programas anteriores, por grupos. Pasar por un grupo ya muestra sus canales */
  F.screens.carta = function () {
    var s = {}, e = s.el = el('div', 'screen lib bg'), zone = 'cats', cat = '*', gp = el('div', 'groups'), clock = el('div', 'clock'), h = el('h1', 'cut'), meta = el('div', 'meta cut dim'), none = el('div', 'empty');
    var gl = F.groupList({ x: 12, y: 104, w: 452, h: 908, active: function () { return cat; } });
    var gr, view;
    /* Sin elegir ninguna, la vista de directo; la guía por horas aquí es una lista */
    function setView() {
      var t = F.store.set(), v = t.vca || (t.vch === 'grid' ? 'grid' : 'list'), old = gr, g = v === 'grid'; if (v === view) return; view = v;
      gr = new ui.VList({ x: 648, y: 156, w: g ? 1212 : 1198, h: 924, ih: g ? 184 : 115, cols: g ? 4 : 1, gap: g ? 14 : 8, gapx: g ? 14 : 0, cls: g ? 'ct cc' : 'ct cr',
        make: function (n) { n.lg = ui.logo(); n.fv = ui.star(); n.nm = el('div', 'nm cut'); n.dy = el('div', 'dy dim cut'); add(n, n.lg, n.fv, n.nm, g ? null : n.dy); },
        fill: function (n, c) { ui.setLogo(n.lg, c.l, c.n); F.show(n.fv, F.isFav(c)); F.put(n.nm, c.n); F.put(n.dy, F.daysText(c)); } });
      if (old) { e.replaceChild(gr.el, old.el); gr.set(old.items, old.i); gr.focus(old.foc); }
    }
    setView();
    none.style.cssText = 'left:660px;top:200px;width:1100px;font-size:34px'; add(gp, el('h2', 'cut', 'TV a la carta'), gl.el); var tip = ui.tip('añadir a favoritos o cambiar la vista'); add(e, gp, clock, h, meta, tip, gr.el, none);

    function of(id) { var l = F.src.channels('past'); return id === '*' ? l : id === 'fav' ? F.src.channels('fav').filter(function (c) { return c.a > 0; }) : l.filter(function (c) { return c.g === id; }); }
    function cats() {
      var fav = of('fav').length, by = {}, o = [{ id: '*', n: 'Todos los canales', ic: 'tv', c: of('*').length }].concat(fav ? [{ id: 'fav', n: 'Favoritos', ic: 'star', c: fav }] : []);
      of('*').forEach(function (c) { by[c.g] = (by[c.g] || 0) + 1; }); F.grp.shown('live', F.grp.dress('live', F.src.groups || [])).forEach(function (g) { if (by[g.id]) o.push({ id: g.id, n: g.n, c: by[g.id] }); });
      return o;
    }
    function head() {
      var c = gr.cur(), g = gl.cur(), on = zone === 'grid' && c; F.show(tip, !!on); F.toggle(meta, 'short', !!on); clock.textContent = F.time(Date.now());
      h.textContent = on ? c.n : g ? g.n : ''; meta.textContent = on ? F.daysText(c) : gr.items.length ? F.num(gr.items.length) + (gr.items.length === 1 ? ' canal' : ' canales') : '';
      none.textContent = gr.items.length ? '' : 'Los grupos con programas anteriores están ocultos. Puedes mostrarlos en Ajustes.'; F.show(none, !gr.items.length);
    }
    function load(at) { var g = gl.cur(); cat = g ? g.id : '*'; gl.draw(); gr.set(of(cat), at || 0); head(); }
    function reset(keep) { var l = cats(), i = 0; l.forEach(function (g, j) { if (g.id === cat) i = j; }); gl.set(l, i); load(keep ? gr.i : 0); if (!gr.items.length) toCats(); }
    function toCats() { zone = 'cats'; gr.focus(false); gl.focus(true); head(); }
    function toGrid() { auto.cancel(); if (gl.cur() && gl.cur().id !== cat) load(); if (gr.items.length) { zone = 'grid'; gl.focus(false); gr.focus(true); head(); } }
    var auto = F.debounce(function () { if (F.app.screen === s && zone === 'cats' && gl.cur() && gl.cur().id !== cat) load(); }, 160);
    s.key = function (k) {
      if (zone === 'cats') {
        if (k === 'up') { if (gl.move(-1)) auto(); } else if (k === 'down') { if (gl.move(1)) auto(); } else if (k === 'chup') { gl.page(-1); auto(); } else if (k === 'chdn') { gl.page(1); auto(); }
        else if (k === 'ok' || k === 'right') toGrid(); else if (k === 'left' || k === 'back') { auto.cancel(); F.app.back(); }
        return;
      }
      var c = gr.cur();
      if (k === 'up') gr.move(-1); else if (k === 'down') gr.move(1); else if (k === 'right') gr.side(1); else if (k === 'left') { if (!gr.side(-1)) return toCats(); }
      else if (k === 'chup') gr.page(-1); else if (k === 'chdn') gr.page(1); else if (k === 'back') return toCats();
      else if (k === 'ok') return F.showArchive(c);
      else if (k === 'hold' || k === 'yellow') return ui.choose(c.n, [{ ic: 'back', n: 'Programas anteriores', act: function () { F.showArchive(c); } }, { ic: 'play', n: 'Ver en directo', act: function () { F.pin.channel(c, function () { pl.live(F.src.pl, c); F.app.go('play'); }); } }, F.favOpt(F.isFav(c), function () { F.toggleFav(c); reset(true); }), { ic: 'grid', n: 'Cambiar la vista', v: F.VCA.filter(function (x) { return x[0] === F.store.set().vca; })[0][1], act: function () { F.chooseView('vca', F.VCA, function () { setView(); head(); }); } }]);
      head();
    };
    s.enter = function (a) {
      if (pl.mode) pl.stop(); setView();
      if (a.root || s.src !== F.src.live) { s.src = F.src.live; cat = '*'; gr.i = 0; reset(); return toCats(); }
      reset(true);
    };
    s.tick = head;
    return s;
  };

  F.screens.past = function () {
    var s = {}, e = s.el = el('div', 'screen set gset past bg'), ch = null, all = null, back = 0, zone = 'list', req = 0, last = 0, info = el('div', 'ginf cut'), sub = el('div', 'ginf days dim cut'), none = el('div', 'empty');
    var sl = new ui.VList({ x: 130, y: 150, w: 440, h: 858, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n cut'); n.appendChild(n.n); }, fill: function (n, d) { F.put(n.n, F.dayName(dayStart(d, Date.now()) + 432e5)); F.toggle(n, 'on', d === back); } });
    var vl = new ui.VList({ x: 640, y: 156, w: 1212, h: 920, ih: 115, gap: 8, cls: 'pg', make: function (n) { n.h = el('div', 'h'); n.e = el('div', 'e dim'); n.n = el('div', 'n cut'); n.k = el('div', 'k dim cut'); add(n, n.h, n.e, n.n, n.k); },
      fill: function (n, p) { var on = p[1] > Date.now(); F.put(n.h, F.time(p[0])); F.put(n.e, F.time(p[1])); F.put(n.n, p[2]); F.put(n.k, (on ? 'En emisión. Ver desde el principio' : F.mins(p[1] - p[0])) + (p[3] ? ' \u2022 ' + p[3] : '')); F.toggle(n, 'now', on); } });
    none.style.cssText = 'left:652px;top:200px;width:1100px;font-size:34px'; add(e, el('h1', null, 'TV a la carta'), info, sub, ui.tip('ver los detalles'), sl.el, vl.el, none);

    function days() { var o = [], now = Date.now(), i; for (i = 0; i <= ch.a; i++) if (dayStart(i - 1, now) > now - ch.a * 864e5 + 6e5) o.push(i); return o; }
    function draw(keep) {
      var l = all ? F.archiveDay(all, ch.a, back, Date.now()) : [], i, at = back ? 0 : Math.max(0, l.length - 1); sl.sync(days(), Math.max(0, days().indexOf(back)));
      for (i = 0; keep && i < l.length; i++) if (l[i][0] === last) at = i;
      vl.set(l, at); none.textContent = !all ? 'Cargando…' : l.length ? '' : 'No hay programas disponibles este día.'; F.show(none, !!none.textContent);
      if (zone === 'list' && !l.length) toDays();
    }
    function toDays() { zone = 'days'; vl.focus(false); sl.focus(true); }
    function toList() { if (vl.items.length) { zone = 'list'; sl.focus(false); vl.focus(true); } }
    function day(d) { if (!d) return; back = sl.cur(); last = 0; draw(); }
    s.key = function (k) {
      var p = vl.cur();
      if (k === 'back') { if (F.app.from() === 'play') pl.live(F.src.pl, ch); return F.app.back(); }
      if (zone === 'days') { if (k === 'up') day(sl.move(-1)); else if (k === 'down') day(sl.move(1)); else if (k === 'right' || k === 'ok') toList(); return; }
      if (k === 'left') return toDays();
      if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (p && (k === 'ok' || k === 'play' || k === 'playpause')) { last = p[0]; F.playArchive(ch, p); }
      else if (p && (k === 'hold' || k === 'info' || k === 'right')) { last = p[0]; F.showProg(ch, p); }
    };
    s.enter = function (a) {
      var me = ++req; if (pl.mode) pl.stop();
      if (!a.ch) { draw(true); if (vl.items.length) toList(); return; }        /* se vuelve del reproductor */
      ch = a.ch; all = null; back = 0; last = 0; zone = 'list'; sl.i = 0; info.textContent = ch.n; sub.textContent = F.daysText(ch); draw(); toDays();
      F.epg.full(ch).then(function (l) { if (me !== req) return; all = l; draw(); });
    };
    return s;
  };
})(window.F);
