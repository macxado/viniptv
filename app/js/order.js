/* VINIPTV · mover grupos y canales con el mando, y la pantalla para ordenar los favoritos o los canales de un grupo. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui;

  /* Mover filas de una lista: una, que se coge y se lleva con las flechas, o varias, marcadas en el orden en el que tienen que quedar (ui/Marks.kt). La usan los grupos y los canales.
     o: one, more (canal, canales) · id(x) · all(), todas y en orden · free(), si se ve la lista entera · save(l), falso si no cabe · draw(at), lo pinta todo otra vez · tell(), la ayuda */
  F.Mover = function (vl, o) {
    var self = this, draft = null, load = [], from = 0; self.on = self.aim = false; self.ids = [];
    function has(l) { var m = {}; l.forEach(function (k) { m[k] = 1; }); return m; }
    function rest(ks) { var m = has(ks); return o.all().filter(function (x) { return !m[o.id(x)]; }); }
    function marked(n) { return n === 1 ? '1 marcado' : F.num(n) + ' marcados'; }
    self.held = function () { return !!draft; };
    self.up = function (i) { return !!draft && i === vl.i; };
    /* Cuántas van con la que se lleva */
    self.extra = function () { return Math.max(0, load.length - 1); };
    /* Antes de volver a pintar: suelta lo que se lleve */
    self.reset = function () { draft = null; load = []; F.toggle(vl.el, 'mvg', false); };
    self.start = function (x) { self.on = true; self.aim = false; self.ids = x ? [o.id(x)] : []; o.draw(); };
    self.stop = function () { self.on = self.aim = false; self.ids = []; };
    self.text = function () {
      var n = self.ids.length; if (draft) return 'Arriba y abajo: mover. OK: soltar. Volver: cancelar.'; if (!self.on) return '';
      return self.aim ? 'OK en un ' + o.one + ': ' + (n === 1 ? 'el marcado irá' : 'los ' + F.num(n) + ' marcados irán') + ' justo debajo.' : n ? 'OK: marcar. OK pulsado: mover. Derecha: llevar a otro sitio. Volver: terminar.' : 'OK: marcar, en el orden en el que deben quedar. Volver: terminar.';
    };
    /* En d, el puesto que le toca a la fila, o un círculo vacío si no está marcada */
    self.paint = function (n, d, x) { var p = self.on ? self.ids.indexOf(o.id(x)) + 1 : 0; F.show(d, self.on); F.toggle(d, 'on', p > 0); d.textContent = p || ''; F.toggle(n, 'far', self.aim && p > 0); };

    self.grab = function () {
      var x = vl.cur(), k, m; if (!x || !o.free() || vl.items.length < 2) return false; k = o.id(x); load = [];
      if (self.on) { if (self.ids.indexOf(k) < 0) self.ids.push(k); load = self.ids.slice(); }
      m = has(load); from = vl.i; draft = vl.items.filter(function (y) { return y === x || !m[o.id(y)]; }); F.toggle(vl.el, 'mvg', true); vl.sync(draft, draft.indexOf(x)); o.tell(); return true;
    };
    function slide(n, c) { if (!n) return; n.classList.remove('mvu'); n.classList.remove('mvd'); n.offsetWidth; n.classList.add(c); }
    function shift(d) {
      var i = vl.i, to = F.clamp(i + d, 0, draft.length - 1), t = vl.top; if (to === i) return; draft.splice(to, 0, draft.splice(i, 1)[0]); vl.sync(draft, to);
      if (t === vl.top && Math.abs(d) === 1) { slide(vl.node(i), d > 0 ? 'mvu' : 'mvd'); slide(vl.node(to), d > 0 ? 'mvd' : 'mvu'); }
    }
    /* Pone los ks juntos y en ese orden, a partir del puesto to de los que no se mueven */
    self.put = function (ks, to) {
      var by = {}, l = rest(ks), m = ks.length; to = F.clamp(to, 0, l.length); o.all().forEach(function (x) { by[o.id(x)] = x; }); l = l.slice(0, to).concat(ks.map(function (k) { return by[k]; }).filter(Boolean), l.slice(to));
      self.aim = false; if (!o.save(l)) { ui.toast('No se puede guardar el orden de tantos ' + o.more); return o.draw(); }
      if (self.on) { self.ids = []; ui.toast(m === 1 ? '1 ' + o.one + ' movido' : F.num(m) + ' ' + o.more + ' movidos'); } o.draw(to);
    };
    function after(x) { var k = o.id(x), i; if (self.ids.indexOf(k) >= 0) return; rest(self.ids).some(function (y, j) { i = j; return o.id(y) === k; }); self.put(self.ids, i + 1); }
    self.places = function (go) { return [{ ic: 'top', n: 'Al principio', act: function () { go(0); } }, { ic: 'bottom', n: 'Al final', act: function () { go(1e9); } }]; };
    function menu() {
      var n = self.ids.length, l = !n ? [] : self.places(function (to) { self.put(self.ids, to); }).concat({ ic: 'place', n: 'Elegir sitio', act: function () { self.aim = true; o.draw(); } }, { ic: 'close', n: 'Desmarcar', act: function () { self.ids = []; o.draw(); } });
      l.push({ ic: 'checks', n: 'Marcar todos', act: function () { var m = has(self.ids); vl.items.forEach(function (x) { if (!m[o.id(x)]) self.ids.push(o.id(x)); }); o.draw(); } }, { ic: 'check', n: 'Terminar', act: function () { self.stop(); o.draw(); } }); ui.choose(n ? marked(n) : 'Mover varios', l);
    }
    /* Verdadero si la tecla era para esto */
    self.key = function (k) {
      var x, i;
      if (draft) { if (k === 'up') shift(-1); else if (k === 'down') shift(1); else if (k === 'chup') shift(-vl.fit); else if (k === 'chdn') shift(vl.fit); else if (k === 'ok') { x = o.id(draft[vl.i]); i = vl.i; self.put(load.length ? load : [x], i); } else if (k === 'back') o.draw(from); return true; }
      if (!self.on) return false; x = vl.cur();
      if (k === 'back') { if (self.aim) self.aim = false; else self.stop(); o.draw(); } else if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1); else if (!x) return true;
      else if (k === 'ok') { if (self.aim) after(x); else { i = self.ids.indexOf(o.id(x)); if (i < 0) self.ids.push(o.id(x)); else self.ids.splice(i, 1); o.draw(); } }
      else if (self.aim) return true; else if (k === 'hold') self.grab(); else if (k === 'right' || k === 'yellow') menu();
      return true;
    };
  };

  F.Mover.dot = function () { return el('div', 'mkn'); };

  /* Ordenar los canales favoritos o, con gid, los de un grupo */
  F.screens.order = function () {
    var s = {}, e = s.el = el('div', 'screen set gset bg'), h1 = el('h1'), info = el('div', 'dim ginf oin'), none = el('div', 'empty'), gid = 'fav', q = '', mv;
    var vl = new ui.VList({ x: 150, y: 150, w: 1620, h: 880, ih: 88, cls: 'gk ord', make: function (n) { n.no = el('div', 'no dim'); n.mk = F.Mover.dot(); n.lg = ui.logo(); n.n = el('div', 'n cut'); n.p = el('div', 'mvh dim'); n.p.appendChild(ui.icon('grip')); n.m = el('div', 'mvh'); n.m.appendChild(ui.icon('updown')); add(n, n.no, n.mk, n.lg, n.n, n.p, n.m); },
      fill: function (n, c, i) { var up = mv.up(i); n.no.textContent = mv.on || q ? '' : i + 1; mv.paint(n, n.mk, c); ui.setLogo(n.lg, c.l, c.n); n.n.textContent = c.n + (up && mv.extra() ? ' y ' + mv.extra() + ' más' : ''); F.show(n.p, !up && !q && !mv.aim); F.show(n.m, up); } });
    function mine() { return gid === 'fav'; }
    function user() { return F.store.user(F.src.pl.id); }
    function all() { return F.src.channels(gid); }
    /* Los favoritos que ahora no están en la lista conservan su sitio */
    function save(l) { var ks = l.map(function (c) { return c.k; }), u, n = 0, m = {}; if (!mine()) return F.src.sortIn(gid, ks); u = user(); ks.forEach(function (k) { m[k] = 1; }); u.fav = u.fav.map(function (k) { return m[k] ? ks[n++] : k; }); F.store.saveUser(F.src.pl.id); return true; }
    function tell() { var g = !mine() && F.src.groupOf({ g: gid }); info.textContent = !vl.items.length ? '' : mv.text() || (g ? g.n + '. ' : '') + (q ? 'Derecha: opciones.' : 'OK: coger un canal para moverlo. Derecha: opciones.'); }
    function draw(at) {
      var ws = F.norm(q).split(/\s+/).filter(Boolean), l = all(), n = l.length; mv.reset(); if (n && ws.length) l = l.filter(function (c) { var t = F.norm(c.n); return ws.every(function (w) { return t.indexOf(w) >= 0; }); });
      h1.textContent = mv.on ? 'Mover varios' : mine() ? 'Ordenar favoritos' : 'Ordenar canales'; none.textContent = n ? 'Ningún canal contiene «' + q + '».' : mine() ? 'Sin favoritos. En Directo, mantén pulsado OK sobre un canal para añadirlo.' : 'Este grupo está vacío.';
      F.show(none, !l.length); vl.sync(l, F.clamp(at === undefined ? vl.i : at, 0, Math.max(0, l.length - 1))); vl.focus(true); tell();
    }
    mv = new F.Mover(vl, { one: 'canal', more: 'canales', id: function (c) { return c.k; }, all: all, free: function () { return !q; }, save: save, draw: draw, tell: tell });
    none.style.cssText = 'left:164px;top:200px;width:1400px;font-size:34px'; add(e, h1, info, vl.el, none);
    function find() { ui.prompt('Buscar un canal', q, '', function (v) { q = v; draw(0); }); }
    function menu(c) {
      var o = [], l = all(), at = l.indexOf(c); if (!q) o.push({ ic: 'updown', n: 'Mover', act: mv.grab }); if (at > 0) o.push({ ic: 'top', n: 'Mover al principio', act: function () { mv.put([c.k], 0); } }); if (at < l.length - 1) o.push({ ic: 'bottom', n: 'Mover al final', act: function () { mv.put([c.k], 1e9); } });
      if (l.length > 2) o.push({ ic: 'checks', n: 'Mover varios', act: function () { mv.start(c); } }); if (l.length > 20) o.push(q ? { ic: 'close', n: 'Ver todos los canales', act: function () { q = ''; draw(l.indexOf(c)); } } : { ic: 'search', n: 'Buscar un canal', act: find });
      if (!mine() && user().order[gid]) o.push({ ic: 'refresh', n: 'Recuperar el orden original', act: function () { F.src.sortIn(gid, []); draw(0); } }); if (mine()) o.push({ ic: 'staro', n: 'Quitar de favoritos', act: function () { F.toggleFav(c); draw(); } }); ui.choose(c.n, o);
    }
    s.key = function (k) {
      if (mv.key(k)) return; if (k === 'back' && q) { q = ''; return draw(0); }
      if (k === 'back' || k === 'left') return F.app.back(); if (!vl.items.length) return;
      if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1); else if ((k === 'ok' || k === 'hold') && !q) mv.grab(); else if (k === 'right' || k === 'yellow' || k === 'ok') menu(vl.cur());
    };
    s.enter = function (a) { gid = a.gid || 'fav'; q = ''; mv.stop(); draw(0); };
    return s;
  };
})(window.F);
