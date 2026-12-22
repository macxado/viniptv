/* VINIPTV · programas anteriores de un canal. Mismas reglas que android/…/ui/Past.kt y data/Epg.kt. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, pl = F.player;

  /* Medianoche de hace «back» días, en la hora de la TV */
  function dayStart(back, now) { var d = new Date(now); return new Date(d.getFullYear(), d.getMonth(), d.getDate() - back).getTime(); }
  function hourAfter(t) { var d = new Date(t); d.setMinutes(0, 0, 0); return d.getTime() + 36e5; }
  function block(a, b) { return [a, b, 'Emisión de las ' + F.time(a), '']; }
  F.dayStart = dayStart;

  /* Lo que se puede ver de un día, de lo más reciente a lo más antiguo. Donde la guía no llega se ofrecen tramos de una
     hora: muchos proveedores guardan la emisión, pero no la programación. */
  F.archiveDay = function (l, days, back, now) {
    var lo = Math.max(dayStart(back, now), now - days * 864e5 + 6e4), hi = Math.min(dayStart(back - 1, now), now), out = [], t = lo, i, p;
    function fill(to, end) { while (to - t >= 18e5 || (t === lo && to - t >= 6e5)) { var e = Math.min(hourAfter(t), end); if (e - t >= 6e5) out.push(block(t, e)); t = e; } }
    for (i = 0; i < l.length; i++) {
      p = l[i]; if (p[1] <= lo || p[0] >= hi) continue;
      if (p[0] > t) fill(p[0], p[0]); if (p[0] >= lo) out.push(p); t = Math.max(t, p[1]);
    }
    if (hi > t) fill(hi, Infinity);
    return out.reverse();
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
    F.app.go('past', { ch: c });
  };

  F.screens.past = function () {
    var s = {}, e = s.el = el('div', 'screen set gset past bg'), ch = null, all = null, back = 0, zone = 'list', req = 0, last = 0, info = el('div', 'dim ginf cut'), none = el('div', 'empty');
    var sl = new ui.VList({ x: 130, y: 150, w: 440, h: 858, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n cut'); n.appendChild(n.n); }, fill: function (n, d) { n.n.textContent = F.dayName(dayStart(d, Date.now()) + 432e5); F.toggle(n, 'on', d === back); } });
    var vl = new ui.VList({ x: 640, y: 150, w: 1180, h: 880, ih: 110, cls: 'pg', make: function (n) { n.h = el('div', 'h'); n.n = el('div', 'n cut'); n.k = el('div', 'k dim cut'); add(n, n.h, n.n, n.k); },
      fill: function (n, p) { var on = p[1] > Date.now(); n.h.textContent = F.time(p[0]); n.n.textContent = p[2]; n.k.textContent = (on ? 'En emisión. Ver desde el principio' : F.mins(p[1] - p[0])) + (p[3] ? ' \u2022 ' + p[3] : ''); F.toggle(n, 'now', on); } });
    none.style.cssText = 'left:652px;top:200px;width:1100px;font-size:34px'; add(e, el('h1', null, 'Programas anteriores'), info, sl.el, vl.el, none);

    function days() { var o = [], now = Date.now(), i; for (i = 0; i <= ch.a; i++) if (dayStart(i - 1, now) > now - ch.a * 864e5 + 6e5) o.push(i); return o; }
    function draw(keep) {
      var l = all ? F.archiveDay(all, ch.a, back, Date.now()) : [], i, at = 0; sl.sync(days(), Math.max(0, days().indexOf(back)));
      for (i = 0; keep && i < l.length; i++) if (l[i][0] === last) at = i;
      vl.set(l, at); none.textContent = !all ? 'Cargando…' : l.length ? '' : 'No hay programas disponibles este día.'; F.show(none, !!none.textContent);
      if (zone === 'list' && !l.length && all) toDays();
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
      ch = a.ch; all = null; back = 0; last = 0; zone = 'list'; sl.i = 0; info.textContent = ch.n + ' \u2022 ' + F.daysText(ch); draw(); toDays();
      F.epg.full(ch).then(function (l) { if (me !== req) return; all = l; draw(); if (vl.items.length) toList(); });
    };
    return s;
  };
})(window.F);
