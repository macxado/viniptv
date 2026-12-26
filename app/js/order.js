/* VINIPTV · ordenar los canales favoritos: OK pulsado coge uno, las flechas lo llevan y OK lo suelta. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui;
  F.screens.order = function () {
    var s = {}, e = s.el = el('div', 'screen set gset bg'), info = el('div', 'dim ginf oin'), none = el('div', 'empty', 'Sin favoritos. En Directo, mantén pulsado OK sobre un canal para añadirlo.'), draft = null, from = 0;
    var vl = new ui.VList({ x: 150, y: 150, w: 1620, h: 880, ih: 88, cls: 'gk ord', make: function (n) { n.no = el('div', 'no dim'); n.lg = ui.logo(); n.n = el('div', 'n cut'); n.p = el('div', 'mvh dim'); n.p.appendChild(ui.icon('grip')); n.m = el('div', 'mvh'); n.m.appendChild(ui.icon('updown')); add(n, n.no, n.lg, n.n, n.p, n.m); },
      fill: function (n, c) { var up = !!draft && c === draft[vl.i]; n.no.textContent = (draft || vl.items).indexOf(c) + 1; ui.setLogo(n.lg, c.l, c.n); n.n.textContent = c.n; F.show(n.p, !up); F.show(n.m, up); } });
    none.style.cssText = 'left:164px;top:200px;width:1400px;font-size:34px'; add(e, el('h1', null, 'Ordenar favoritos'), info, vl.el, none);
    function user() { return F.store.user(F.src.pl.id); }
    function tell() { info.textContent = !vl.items.length ? '' : draft ? 'Arriba y abajo: mover. OK: soltar. Volver: cancelar.' : 'OK: coger un canal para moverlo. Derecha: opciones.'; }
    function draw(at) { draft = null; F.toggle(vl.el, 'mvg', false); var l = F.src.channels('fav'); F.show(none, !l.length); vl.sync(l, F.clamp(at === undefined ? vl.i : at, 0, Math.max(0, l.length - 1))); vl.focus(true); vl.draw(); tell(); }
    /* Los favoritos que ahora no están en la lista conservan su sitio */
    function keep(l, at) { var u = user(), ks = l.map(function (c) { return c.k; }), n = 0; u.fav = u.fav.map(function (k) { return ks.indexOf(k) < 0 ? k : ks[n++]; }); F.store.saveUser(F.src.pl.id); draw(at); }
    function put(c, to) { var l = vl.items.filter(function (x) { return x !== c; }); l.splice(to, 0, c); keep(l, to); }
    function grab() { if (vl.items.length < 2) return; draft = vl.items.slice(); from = vl.i; F.toggle(vl.el, 'mvg', true); vl.sync(draft, vl.i); vl.draw(); tell(); }
    function slide(n, c) { if (!n) return; n.classList.remove('mvu'); n.classList.remove('mvd'); n.offsetWidth; n.classList.add(c); }
    function shift(d) {
      var i = vl.i, to = F.clamp(i + d, 0, draft.length - 1), t = vl.top; if (to === i) return; draft.splice(to, 0, draft.splice(i, 1)[0]); vl.sync(draft, to); vl.draw();
      if (t === vl.top && Math.abs(d) === 1) { slide(vl.node(i), d > 0 ? 'mvu' : 'mvd'); slide(vl.node(to), d > 0 ? 'mvd' : 'mvu'); }
    }
    function menu(c) {
      var o = [{ ic: 'updown', n: 'Mover', act: grab }]; if (vl.i > 0) o.push({ ic: 'top', n: 'Mover al principio', act: function () { put(c, 0); } }); if (vl.i < vl.items.length - 1) o.push({ ic: 'bottom', n: 'Mover al final', act: function () { put(c, vl.items.length - 1); } });
      o.push({ ic: 'staro', n: 'Quitar de favoritos', act: function () { F.toggleFav(c); draw(); } }); ui.choose(c.n, o);
    }
    s.key = function (k) {
      if (draft) { if (k === 'up') shift(-1); else if (k === 'down') shift(1); else if (k === 'chup') shift(-vl.fit); else if (k === 'chdn') shift(vl.fit); else if (k === 'ok') keep(draft, vl.i); else if (k === 'back') draw(from); return; }
      if (k === 'back' || k === 'left') return F.app.back(); if (!vl.items.length) return;
      if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1); else if (k === 'ok' || k === 'hold') grab(); else if (k === 'right' || k === 'yellow') menu(vl.cur());
    };
    s.enter = function () { draw(0); };
    return s;
  };
})(window.F);
