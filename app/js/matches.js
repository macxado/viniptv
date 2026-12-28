/* VINIPTV · pantallas de fútbol: partidos, clasificación, equipos y ligas. Los datos salen de football.js.
   Mismo aspecto que android/…/ui/Football.kt: tarjetas con los colores de los dos equipos y sus escudos detrás. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, foot = F.foot, bell = foot.bell, MINE = foot.MINE, S = F.store.set;
  function dash(p) { return p[0] + '–' + p[1]; }
  function names(x) { return x.home.s + ' – ' + x.away.s; }
  function cap(l) { return l.join('\n'); }

  /* Imagen que puede faltar en su versión para fondo oscuro: entonces vale la otra */
  function img(cls) {
    var i = el('img', cls), next = ''; i.style.visibility = 'hidden';
    i.onload = function () { i.style.visibility = ''; }; i.onerror = function () { var n = next; next = ''; i.style.visibility = 'hidden'; if (n) i.src = n; };
    i.put = function (u, plain) { if (i.u === u) return; i.u = u; next = plain !== u ? plain : ''; i.style.visibility = 'hidden'; if (u) i.src = u; else i.removeAttribute('src'); };
    return i;
  }
  function dark() { return !document.body.classList.contains('day'); }
  function crest(i, t, night) { i.put(foot.crest(t, night || dark()), t.logo); }
  /* Escudo con su sitio: mientras llega, o si no lo hay, la inicial */
  function shield() { var d = el('div', 'cr'), p = el('span'), i = img(), up = i.onload; add(d, p, i); i.onload = function () { up(); p.textContent = ''; }; d.put = function (t, night) { var u = foot.crest(t, night || dark()) + t.id; if (d.u === u) return; d.u = u; p.textContent = F.initials(t.s).charAt(0); crest(i, t, night); }; return d; }
  function badge(i, c) { i.put(foot.mark(c, dark()), foot.mark(c, false)); }

  /* ---- Fila de píldoras que se desplaza ---- */
  function Pills(y, pick) {
    var self = this, e = self.el = el('div', 'prow'), w = el('div'), ns = [], off = 0; e.style.top = y + 'px'; e.appendChild(w); self.i = 0; self.on = ''; self.items = [];
    self.set = function (items, on) {
      self.on = on; if (self.items.length !== items.length || items.some(function (x, i) { return x.id !== self.items[i].id || x.n !== self.items[i].n; })) {
        F.clear(w); ns = items.map(function (x) { var b = el('div', 'btn'), i; if (x.ic) b.appendChild(ui.icon(x.ic)); if (x.comp && x.comp.logo) { i = b.im = img(); b.appendChild(i); } b.appendChild(document.createTextNode(x.n)); w.appendChild(b); return b; });
      }
      self.items = items; if (!self.foc) self.i = self.at(); self.i = F.clamp(self.i, 0, Math.max(0, items.length - 1)); ns.forEach(function (b, i) { if (b.im) badge(b.im, items[i].comp); }); draw();
    };
    self.at = function () { var i, l = self.items; for (i = 0; i < l.length; i++) if (l[i].id === self.on) return i; return 0; };
    function draw() {
      ns.forEach(function (b, i) { F.toggle(b, 'on', self.items[i].id === self.on); F.toggle(b, 'sel', self.foc && i === self.i); });
      var b = ns[self.i], l, r; if (!b || !b.offsetParent) return; l = b.offsetLeft; r = l + b.offsetWidth; if (r - off > 1640) off = r - 1640; if (l - off < 120) off = Math.max(0, l - 120); w.style.transform = w.style.webkitTransform = 'translateX(' + -off + 'px)';
    }
    self.focus = function (on) { if (on && !self.foc) self.i = self.at(); self.foc = on; draw(); };
    self.move = function (d) { var i = self.i + d; if (i < 0 || i >= self.items.length) return false; self.i = i; draw(); return true; };
    self.ok = function () { var x = self.items[self.i]; if (x) pick(x); };
  }

  /* ---- Acciones de un partido ---- */
  function tune(c) { F.watch(c); }
  function lead(x) {
    return x.comp.n + ' • ' + (foot.off(x) ? x.note : x.state === 'live' ? 'En directo' + (x.clock ? ', ' + x.clock : '') : x.state === 'done' ? 'Final, ' + F.dayName(x.at).toLowerCase() : F.dayName(x.at) + (x.timed ? ', ' + F.time(x.at) : ''));
  }
  function story(x) {
    var o = [lead(x)], red;
    [[true, x.home], [false, x.away]].forEach(function (s) { var g = x.goals.filter(function (q) { return q.home === s[0] && !q.red; }); if (g.length) o.push(s[1].s + ': ' + g.map(function (q) { return (q.who + ' ' + q.min + "'").trim(); }).join(', ')); });
    red = x.goals.filter(function (q) { return q.red; }); if (red.length) o.push('Expulsados: ' + red.map(function (q) { return (q.who + ' ' + q.min + "'").trim() + ' (' + (q.home ? x.home : x.away).s + ')'; }).join(', '));
    if (x.pens) o.push(dash(x.pens) + ' en los penaltis.'); if (x.state !== 'done' && !foot.off(x) && !(foot.on[x.id] || []).length) o.push(foot.searching() ? 'Buscando el canal…' : 'Ningún canal de tu lista lo anuncia en la guía.');
    return cap(o);
  }
  function sheet(title, opts, text) { ui.mid(ui.choose(title, opts, text), 'fut'); }
  /* Todo lo de un partido: dónde verlo, goles, equipos que se siguen y clasificación */
  function open(x, redo) {
    var l = foot.on[x.id] || [], now = Date.now(), on = x.state === 'live' || foot.soon(x, now), mine = foot.teams(), gs = F.grp.dress('live', F.src.groups || []), o = [], past = l.filter(function (s) { return s.pr && F.src.canArchive(s.ch, s.pr); })[0], b;
    function where(c) { return (gs.filter(function (g) { return g.id === c.g; })[0] || {}).n; }
    function old(s) { return function () { F.pin.channel(s.ch, function () { F.playArchive(s.ch, s.pr); }); }; }
    if (x.state === 'done') { if (past) o.push({ ic: 'play', main: true, wide: true, n: 'Ver el partido', v: past.ch.n, act: old(past) }); }
    else {
      if (on && l.length) o.push({ ic: 'play', main: true, wide: true, n: 'Ver el partido', v: l[0].ch.n, act: function () { tune(l[0].ch); } }); if (on && past) o.push({ ic: 'rew', wide: true, n: 'Ver desde el principio', v: past.ch.n, act: old(past) });
      l.slice(0, l.length > 5 ? 4 : 5).forEach(function (s, i) { o.push({ part: i ? '' : 'Dónde verlo', logo: [s.ch.l, s.ch.n], n: s.ch.n, v: where(s.ch), act: function () { tune(s.ch); } }); });
      if (l.length > 5) o.push({ ic: 'list', n: 'Todos los canales', v: l.length + ' canales', act: function () { sheet('Dónde verlo', l.map(function (s) { return { logo: [s.ch.l, s.ch.n], n: s.ch.n, v: where(s.ch), act: function () { tune(s.ch); } }; }), names(x)); } });
      if (!foot.off(x)) o.push({ ic: 'tv', part: l.length ? '' : 'Dónde verlo', n: l.length ? 'Elegir otro canal' : 'Elegir canal', act: function () { choose(x, redo); } });
    }
    if (x.state === 'next' && !foot.off(x) && x.timed) { b = bell.has(x); o.push({ ic: 'bell', part: 'Partido', n: b ? 'Quitar el aviso' : 'Avisarme', act: function () { var m = S().kickMin; bell.set(x, !b, l[0] ? l[0].ch.n : ''); ui.toast(b ? 'Aviso quitado' : 'Te avisaremos ' + (m ? F.pickName(bell.LEADS, m) : 'cuando empiece') + ', con la app abierta', 4000); redo(); } }); }
    if (x.comp.table) o.push({ ic: 'table', part: b === undefined ? 'Partido' : '', n: 'Clasificación', v: x.comp.n, act: function () { F.app.go('table', { comp: x.comp }); } });
    [x.home, x.away].forEach(function (t, i) { var cr = shield(); cr.put(t); o.push({ part: i ? '' : 'Equipos', crest: cr, n: t.s, v: mine[t.id] ? 'Dejar de seguir' : 'Seguir', act: function () { var was = mine[t.id]; foot.follow(t); ui.toast(was ? 'Ya no sigues a este equipo' : 'Sus partidos saldrán los primeros'); redo(); } }); });
    sheet(x.score ? x.home.n + ' ' + dash(x.score) + ' ' + x.away.n : x.home.n + ' – ' + x.away.n, o, story(x));
  }
  F.pickName = function (l, v) { var i; for (i = 0; i < l.length; i++) if (l[i][0] === v) return l[i][1]; return ''; };
  /* Primero el grupo, para no dar con uno de otro país, y luego el canal, con lo que está dando */
  function choose(x, redo) {
    var pick = foot.picked(x), my = pick && F.src.byKey[pick], by = {}, sport = {}, from = F.src.lands(), mine = foot.groups(), o = [], gs; F.src.channels('*').forEach(function (c) { (by[c.g] = by[c.g] || []).push(c); }); foot.sports().forEach(function (c) { sport[c.g] = 1; });
    gs = F.grp.shown('live', F.grp.dress('live', F.src.groups || [])).filter(function (g) { return by[g.id]; }).map(function (g, i) { return [mine[g.id] ? 0 : 4 - 3 * from[g.id] + (foot.sporty(g) ? 0 : sport[g.id] ? 1 : 2), i, g]; }).sort(function (a, b) { return a[0] - b[0] || a[1] - b[1]; }).map(function (g) { return g[2]; });
    if (!gs.length) return ui.toast('Tu lista no tiene canales');
    function inside(g) {
      var now = Date.now(), l = by[g.id].slice(0, 400), many = l.length > 120;
      sheet(g.n, l.map(function (c) { var p = (F.epg.peek(c) || []).filter(function (q) { return q[0] <= now && q[1] > now; })[0], q = { n: c.n, v: p ? p[2] : '', cur: c.k === pick, act: function () { foot.pick(x, c); if (x.state === 'live' || foot.soon(x, now)) tune(c); else { ui.toast('Canal guardado para este partido'); redo(); } } }; if (many) q.ic = 'tv'; else q.logo = [c.l, c.n]; return q; }), names(x));
    }
    if (!F.src.kid()) o.push({ ic: 'gear', main: true, wide: true, n: 'Elegir mis grupos de fútbol', act: function () { F.app.go('groups', { kind: 'live', foot: true }); } });
    if (pick) o.push({ ic: 'close', wide: true, n: 'Quitar el canal elegido', act: function () { foot.pick(x, null); foot.find().then(redo); } });
    sheet('Elige un grupo', o.concat(gs.map(function (g) { return { ic: 'list', n: g.n, v: F.num(by[g.id].length) + (by[g.id].length === 1 ? ' canal' : ' canales'), cur: !!my && g.id === my.g, act: function () { inside(g); } }; })), names(x));
  }
  /* Desde un aviso: se abre en cuanto se sabe en qué canal está */
  F.openMatch = function (k) { var d; if (!S().football) return; foot.slug = ''; for (d = -1; d <= foot.DAYS; d++) if (k.at >= foot.lo(d) && k.at < foot.lo(d + 1)) foot.day = d; foot.want = { id: k.id, t: Date.now() }; F.app.go('football'); };

  /* ---- Tarjeta ---- */
  var W = 554, GAP = 22, H = 288;
  function card(x, tall) {
    var n = el('div', 'mt'), h = tall || H, k = foot.kits(x.home, x.away), z = Math.round(h * 1.4), v = el('div', 'vl2');
    n.style.cssText = 'width:' + W + 'px;height:' + h + 'px;background-image:linear-gradient(to right,' + k[0] + ' 30%,' + k[1] + ' 70%)'; n.x = x; n.state = x.state;
    /* Un escudo enorme y tenue detrás de cada equipo. No sale de su mitad y se apaga hacia el centro */
    [x.home, x.away].forEach(function (t, i) { var g = el('div', 'gh g' + i), m = img(); m.style.cssText += ';width:' + z + 'px;height:' + z + 'px;left:' + Math.round((W / 2 - z) / 2 + z * (i ? 0.12 : -0.12)) + 'px;top:' + Math.round((h - z) / 2) + 'px'; g.appendChild(m); n.appendChild(g); if (t.logo) crest(m, t, true); });
    v.style.backgroundImage = 'linear-gradient(rgba(0,0,0,.22),rgba(0,0,0,.1) 45%,rgba(0,0,0,.62))';
    n.lg = el('div', 'ln cut', x.comp.n); n.mk = el('div', 'mk'); n.bl = el('span'); n.bl.appendChild(ui.icon('bell')); n.st = el('span'); n.st.appendChild(ui.icon('star')); add(n.mk, n.bl, n.st); add(n, v, n.lg, n.mk);
    n.sd = [x.home, x.away].map(function (t, i) { var s = el('div', 'sd s' + i), b = shield(), q = el('div', 'nm two', t.s); add(s, b, q); b.put(t, true); n.appendChild(s); return s; });
    n.md = el('div', 'md'); n.sc = el('div', 'sc'); n.pn = el('div', 'pn_'); n.ck = el('div', 'ck_'); add(n.md, n.sc, n.pn, n.ck); n.appendChild(n.md);
    n.ch = el('div', 'chl'); n.ci = ui.logo('night'); n.cn = el('div', 'cn cut'); n.pl = ui.icon('play'); add(n.ch, n.ci, n.cn, n.pl); n.appendChild(n.ch); return n;
  }
  function beat(x, i) { var a = x.score, b = x.pens; return x.state === 'done' && a && (a[i] < a[1 - i] || a[i] === a[1 - i] && b && b[i] < b[1 - i]); }
  function fill(n, x, teams) {
    var l = foot.on[x.id] || [], c = l[0] && l[0].ch, off = foot.off(x), live = x.state === 'live', done = x.state === 'done'; n.x = x;
    F.show(n.bl, x.state === 'next' && bell.has(x)); F.show(n.st, foot.mine(x, teams)); n.sd.forEach(function (s, i) { F.toggle(s, 'lost', beat(x, i)); });
    n.sc.textContent = x.score ? dash(x.score) : !off && x.timed ? F.time(x.at) : ''; F.toggle(n.sc, 'hr', !x.score); n.pn.textContent = x.pens ? dash(x.pens) + ' pen.' : '';
    n.ck.textContent = off ? x.note : live ? x.clock || 'En directo' : done ? (x.note && !x.pens ? 'Final, ' + x.note.toLowerCase() : 'Final') : x.timed ? '' : 'Hora por confirmar'; F.toggle(n.ck, 'live', live);
    F.show(n.ch, !done && !off); F.toggle(n, 'mid', done || off); if (done || off) return;
    F.show(n.ci, !!c); F.toggle(n.ch, 'no', !c); if (c) ui.setLogo(n.ci, c.l, c.n); n.cn.textContent = c ? c.n + (l.length > 1 ? ' y ' + (l.length - 1) + ' más' : '') : foot.searching() ? 'Buscando el canal…' : 'Sin canal en la guía';
    n.pl.style.display = c && (live || foot.soon(x, Date.now())) ? '' : 'none';
  }

  /* Para las fichas (sheets.js) */
  F.fut = { img: img, crest: crest, shield: shield, Pills: Pills, card: card, fill: fill, open: open, dash: dash };

  /* ---- Partidos del día ---- */
  F.screens.football = function () {
    var s = { rail: 'football' }, e = s.el = el('div', 'screen fut bg'), w = el('div', 'wrap'), top = el('div', 'tb'), fa = new ui.Focus(top), box = el('div'), none = el('div', 'nada'), nf = new ui.Focus(none), src = el('div', 'dim fu', 'Datos de ESPN'), zone = 'days', rows = [], heads = [], flat = [], at = 0, off = 0, timer = 0, jump = true, touched = false, finding = false, again = false;
    var days = new Pills(116, function (x) { foot.day = x.id; foot.last = ''; at = 0; load(); }), comps = new Pills(204, function (x) { if (x.id === MINE && !Object.keys(foot.teams()).length) return F.app.go('teams'); foot.slug = x.id; foot.last = ''; at = 0; draw(); });
    var bf = ui.btn('Buscar', function () { F.app.go('find', { fresh: true }); }), bt = ui.btn('Clasificación', function () { F.app.go('table', { comp: foot.tableFor() }); }), bs = ui.btn('Ajustes', function () { F.app.go('settings', { sec: 'foot' }); }); bf.insertBefore(ui.icon('search'), bf.firstChild); bt.insertBefore(ui.icon('table'), bt.firstChild); bs.insertBefore(ui.icon('gear'), bs.firstChild);
    add(top, bf, bt, bs); add(w, el('h1', null, 'Fútbol'), ui.tip('ver los canales y más opciones'), top, days.el, comps.el, box, none, src); e.appendChild(w);

    function shut() { var h = foot.hidden(); return foot.COMPS.every(function (c) { return h[c.slug]; }); }
    function pills() {
      var d = [], i, by = [], l = [{ id: '', n: 'Todos' }, { id: MINE, n: 'Mis equipos', ic: 'star' }]; for (i = -1; i <= foot.DAYS; i++) d.push({ id: i, n: F.dayName(foot.lo(i) + 432e5) }); days.set(d, foot.day);
      (foot.list || []).forEach(function (x) { if (by.indexOf(x.comp) < 0) by.push(x.comp); }); by.sort(function (a, b) { return a.rank - b.rank; });
      if (foot.slug === MINE ? !Object.keys(foot.teams()).length : foot.slug && foot.list && !by.some(function (c) { return c.slug === foot.slug; })) foot.slug = '';          /* ese día no hay partidos de la elegida */
      comps.set(l.concat(by.map(function (c) { return { id: c.slug, n: c.n, comp: c }; })), foot.slug);
    }
    /* Reparte los partidos en filas; las tarjetas se crean al acercarse */
    function draw() {
      pills(); var teams = foot.teams(), l = (foot.list || []).filter(function (x) { return !foot.slug || (foot.slug === MINE ? foot.mine(x, teams) : x.comp.slug === foot.slug); }), y = 300, kept = {}, i;
      function mine(a, b) { return (foot.mine(b, teams) ? 1 : 0) - (foot.mine(a, teams) ? 1 : 0); }
      rows.forEach(function (r) { r.n.forEach(function (n) { if (n) kept[n.x.id] = n; }); }); heads.forEach(function (h) { box.removeChild(h); }); rows = []; heads = []; flat = [];
      [['En directo', 'live'], ['Próximos', 'next'], ['Terminados', 'done']].forEach(function (p) {
        var g = l.filter(function (x) { return x.state === p[1]; }).map(function (x, j) { return [x, j]; }), t; if (!g.length) return;
        g.sort(function (a, b) { return mine(a[0], b[0]) || (p[1] === 'done' ? a[0].comp.rank - b[0].comp.rank : 0) || a[1] - b[1]; });
        t = el('h3', null, p[0]); t.style.top = y + 'px'; box.appendChild(t); heads.push(t); y += 56;
        for (i = 0; i < g.length; i += 3) { rows.push({ y: y, h: H, first: !i, at: flat.length, n: [] }); g.slice(i, i + 3).forEach(function (q) { flat.push({ x: q[0], r: rows.length - 1 }); }); y += H + GAP; }
        y += 14;
      });
      /* Lo que ya estaba pintado se aprovecha */
      flat.forEach(function (f, j) { var n = kept[f.x.id], r = rows[f.r]; if (n && n.state === f.x.state) { r.n[j - r.at] = n; spot(n, r, j - r.at); fill(n, f.x, teams); delete kept[f.x.id]; } }); Object.keys(kept).forEach(function (k) { box.removeChild(kept[k]); });
      src.style.top = y + 'px'; F.show(src, flat.length > 0); s.end = y + 60; state();
      at = F.clamp(at, 0, Math.max(0, flat.length - 1)); if (foot.last) flat.forEach(function (f, j) { if (f.x.id === foot.last) at = j; });
      if (zone === 'grid' && !flat.length) go(none.style.display === 'none' || !nf.all().length ? 'days' : 'none'); else if (zone === 'none' && !nf.all().length) go(flat.length ? 'grid' : 'days');
      else if (flat.length && jump && !touched && !ui.rail.open && F.app.screen === s) { jump = false; go('grid'); } else focus();
    }
    function spot(n, r, c) { n.style.left = 152 + c * (W + GAP) + 'px'; n.style.top = r.y + 'px'; }
    function state() {
      var t = '', d = '', b = null, off_ = shut(); F.clear(none); nf.cur = null;
      if (off_) { t = 'No has elegido ninguna liga'; d = 'Elige las que quieres ver aquí.'; b = ui.btn('Elegir ligas', function () { F.app.go('comps'); }); }
      else if (!foot.list) { if (foot.err) { t = 'No se pudieron cargar los partidos'; d = foot.err + '.'; b = ui.btn('Reintentar', function () { foot.err = ''; draw(); load(); }); } else t = 'Cargando…'; }
      else if (!flat.length) {
        t = foot.slug === MINE ? 'Tus equipos no juegan' : 'Sin partidos'; d = foot.slug === MINE ? 'Ninguno de los que sigues juega ese día.' : 'Ese día no se juega nada en las ligas que has elegido.';
        if (foot.day < foot.DAYS) b = ui.btn('Ver el próximo día con partidos', function () { foot.ahead().then(function (ok) { if (F.app.screen !== s) return; if (!ok) return ui.toast('No hay partidos en los próximos días'); jump = true; touched = false; load(); }, function (x) { ui.toast(x.message); }); });
      }
      F.show(none, !!t); if (t) add(none, el('h2', null, t), d ? el('p', 'dim', d) : null, b);
    }
    /* Crea las tarjetas cercanas y quita las lejanas */
    function near() {
      var teams = foot.teams(); rows.forEach(function (r) {
        var see = r.y + r.h > off - 420 && r.y < off + 1500, i, f, n; for (i = 0; i < 3; i++) { f = flat[r.at + i]; n = r.n[i]; if (!f || rows[f.r] !== r) continue; if (see && !n) { n = r.n[i] = card(f.x); fill(n, f.x, teams); spot(n, r, i); box.appendChild(n); } else if (!see && n) { box.removeChild(n); r.n[i] = null; } }
      });
    }
    function focus() {
      var f = flat[at], r = f && rows[f.r], t; if (zone === 'grid' && r) { if (f.r === 0) off = 0; if (r.y + r.h + 44 > off + 1080) off = r.y + r.h + 44 - 1080; t = r.y - (r.first ? 84 : 44); if (t < off) off = Math.max(0, t); if (at + 3 >= flat.length && s.end > 1080) off = Math.max(off, Math.min(s.end - 1080, t)); foot.last = touched || !jump ? f.x.id : foot.last; } else off = 0;
      near(); rows.forEach(function (q, j) { q.n.forEach(function (n, i) { if (n) F.toggle(n, 'sel', zone === 'grid' && r === q && q.at + i === at); }); });
      w.style.transform = w.style.webkitTransform = 'translateY(' + -off + 'px)';
    }
    function go(z) { zone = z; days.focus(z === 'days'); comps.focus(z === 'comps'); if (z === 'top') fa.on(); else fa.off(); if (z === 'none') nf.on(); else nf.off(); focus(); }
    function refill() { var t = foot.teams(); rows.forEach(function (r) { r.n.forEach(function (n) { if (n) fill(n, n.x, t); }); }); want(); }
    function redo() { if (F.app.screen === s) draw(); }

    function load() {
      clearTimeout(timer); if (F.app.screen !== s) return; var day = foot.day, p = foot.load(); draw();
      p.then(function (ok) { if (F.app.screen !== s) return; if (ok) { draw(); if (foot.day >= 0 && foot.day <= 1 && foot.list) foot.ask(); find(); } if (day === foot.day) { clearTimeout(timer); timer = setTimeout(load, foot.wait()); } }, function (x) { F.log('Fútbol', x); });
    }
    /* La guía va llegando a trozos: se repasa como mucho dos veces por segundo */
    function find() { if (!foot.list) return; if (finding) { again = true; return; } finding = true; foot.find().then(function () { refill(); }, function (x) { F.log('Canales de los partidos', x); }).then(function () { setTimeout(function () { finding = false; if (again && F.app.screen === s) { again = false; find(); } }, 500); }); }
    function want() {
      var q = foot.want, x; if (!q || F.app.screen !== s || !foot.list || ui.modal()) return; x = foot.list.filter(function (y) { return y.id === q.id; })[0];
      if (x && !foot.on[q.id] && foot.searching() && Date.now() - q.t < 12e3) { clearTimeout(q.w); q.w = setTimeout(want, 500); return; }
      foot.want = null; if (!x) return; foot.last = x.id; draw(); go('grid'); open(x, redo);
    }
    F.on('epg', function () { if (F.app.screen === s) find(); });
    F.on('avisos', function () { if (F.app.screen === s) refill(); });
    F.on('foot', function () { if (F.app.screen === s && !ui.modal()) load(); });      /* equipos o ligas cambiados en otro dispositivo */

    s.key = function (k) {
      var f = flat[at], r = f && rows[f.r], i, live; touched = true;
      if (k === 'back') return ui.rail.enter();
      if (zone === 'top') { if (k === 'down') go('days'); else if (!fa.key(k) && k === 'left') ui.rail.enter(); return; }
      if (zone === 'none') { if (k === 'up') go('comps'); else if (k === 'left') ui.rail.enter(); else nf.key(k); return; }
      if (zone === 'days' || zone === 'comps') {
        i = zone === 'days' ? days : comps; if (k === 'left') { if (!i.move(-1)) ui.rail.enter(); } else if (k === 'right') i.move(1); else if (k === 'ok') i.ok(); else if (k === 'up') go(zone === 'days' ? 'top' : 'days');
        else if (k === 'down') { if (zone === 'days') go('comps'); else if (flat.length) { at = 0; go('grid'); } else if (nf.all().length) go('none'); } return;
      }
      if (!f) return;
      if (k === 'up' || k === 'chup') { if (!f.r) return go('comps'); i = at - r.at; r = rows[f.r - 1]; at = Math.min(r.at + i, rows[f.r].at - 1); focus(); }
      else if (k === 'down' || k === 'chdn') { r = rows[f.r + 1]; if (r) { at = Math.min(r.at + at - rows[f.r].at, (rows[f.r + 2] ? rows[f.r + 2].at : flat.length) - 1); focus(); } }
      else if (k === 'left') { if (at === r.at) return ui.rail.enter(); at--; focus(); }
      else if (k === 'right') { if (flat[at + 1] && flat[at + 1].r === f.r) { at++; focus(); } }
      else if (k === 'ok' || k === 'play' || k === 'playpause') { live = (f.x.state === 'live' || foot.soon(f.x, Date.now())) && foot.on[f.x.id]; if (live) tune(live[0].ch); else open(f.x, redo); }
      else if (k === 'hold' || k === 'info' || k === 'yellow') open(f.x, redo);
    };
    s.enter = function (a) {
      if (F.player.mode) F.player.stop(); if (a.rail) { zone = 'days'; jump = true; touched = false; foot.last = foot.want ? foot.want.id : ''; at = 0; off = 0; if (!foot.want && foot.day < 0) foot.day = 0; }
      if (s.src !== F.src.live) { s.src = F.src.live; foot.on = {}; foot.looked = false; } days.i = days.at(); go(zone); load();
    };
    s.leave = function () { clearTimeout(timer); };
    s.railBack = function () { focus(); };
    s.tick = function () { var d = F.dayStart(0, Date.now()); if (s.today && s.today !== d) load(); s.today = d; refill(); };
    return s;
  };

  /* ---- Clasificación ---- */
  F.screens.table = function () {
    var s = {}, e = s.el = el('div', 'screen set gset fut bg'), comp = null, zone = 'comps', req = 0, many = false, away = false, none = el('div', 'nada'), nf = new ui.Focus(none), side = el('div', 'zn'), head = el('div', 'tr th'), HD = ['PJ', 'G', 'E', 'P', 'DG', 'Pts'];
    var ps = new Pills(116, function (x) { load(x.comp); });
    function cells(n) { n.c = HD.map(function (t, i) { var c = el('div', 'nu' + (i === 5 ? ' pt' : ''), t); c.style.right = 28 + (5 - i) * 84 + 'px'; n.appendChild(c); return c; }); }
    var vl = new ui.VList({ x: 130, y: 268, w: 1180, h: 792, ih: 66, cls: 'tr', make: function (n) { n.t = el('i', 'ti'); n.r = el('div', 'rk'); n.im = shield(); n.n = el('div', 'n cut'); add(n, n.t, n.r, n.im, n.n); cells(n); },
      fill: function (n, x) {
        var v = x.g !== undefined ? null : [x.pj, x.w, x.d, x.l, (x.dg > 0 ? '+' : x.dg < 0 ? '−' : '') + Math.abs(x.dg), x.pts]; F.toggle(n, 'gr', !v); F.toggle(n, 'me', !!v && !!foot.teams()[x.team.id]);
        n.t.style.background = v && x.tint || 'transparent'; n.r.textContent = v ? x.rank : ''; F.show(n.im, !!v); if (v) n.im.put(x.team); n.n.textContent = v ? x.team.s : x.g; n.c.forEach(function (c, i) { c.textContent = v ? v[i] : ''; });
      } });
    head.style.cssText = 'left:130px;top:212px;width:1180px;height:48px'; cells(head); none.style.top = '330px'; add(e, el('h1', null, 'Clasificación'), ps.el, head, vl.el, side, none);
    function msg(t, d, b) { F.clear(none); nf.cur = null; F.show(none, !!t); F.show(head, !t); F.show(vl.el, !t); if (t) add(none, el('h2', null, t), d ? el('p', 'dim', d) : null, b); }
    function load(c) {
      var me = ++req; comp = c; foot.table_ = c.slug; ps.set(s.all.map(function (x) { return { id: x.slug, n: x.n, comp: x }; }), c.slug); F.clear(side); vl.set([]); msg('Cargando…');
      foot.table(c).then(function (l) {
        if (me !== req) return; if (!l.length) return msg('Sin clasificación', 'Todavía no hay datos de esta competición.'); msg('');
        var o = [], seen = {}; l.forEach(function (g) { if (l.length > 1) o.push({ g: g.n }); g.l.forEach(function (r) { o.push(r); if (r.tint && r.zone && !seen[r.zone]) { seen[r.zone] = 1; var z = el('div', 'z'), i = el('i'); i.style.background = r.tint; add(z, i, el('span', null, r.zone)); side.appendChild(z); } }); });
        side.appendChild(el('div', 'dim', 'Datos de ESPN')); vl.set(o, l.length > 1 ? 1 : 0); vl.top = 0; vl.draw(); many = l.length > 1;
        /* La clasificación no trae los colores de los equipos, y la ficha de cada club los necesita */
        foot.teamsOf(c).then(function (ts) { var by = {}; ts.forEach(function (t) { by[t.id] = t; }); l.forEach(function (g) { g.l.forEach(function (r) { var t = by[r.team.id]; if (t) { r.team.c = t.c; r.team.alt = t.alt; } }); }); }, F.noop);
      }, function (x) { if (me !== req) return; F.log('Clasificación', x); msg('No se pudo cargar la clasificación', x.message + '.', ui.btn('Reintentar', function () { load(comp); toPills(); })); });
    }
    function toPills() { zone = 'comps'; vl.focus(false); nf.off(); ps.focus(true); }
    s.key = function (k) {
      if (k === 'back') return F.app.back();
      if (zone === 'comps') { if (k === 'left') ps.move(-1); else if (k === 'right') ps.move(1); else if (k === 'ok') ps.ok(); else if (k === 'down') { if (vl.items.length) { zone = 'list'; ps.focus(false); vl.focus(true); } else if (nf.all().length) { zone = 'none'; ps.focus(false); nf.on(); } } return; }
      if (zone === 'none') { if (k === 'up') toPills(); else nf.key(k); return; }
      if (k === 'ok') { var r = vl.cur(), g = '', i; if (!r || !r.team) return; for (i = vl.i; i >= 0 && many && !g; i--) if (vl.items[i].g !== undefined) g = vl.items[i].g; away = true; return F.openClub(r.team, comp, [g, r], true); }
      /* Los nombres de grupo se saltan */
      if (k === 'up') { if (vl.i <= (vl.items[0].g === undefined ? 0 : 1)) return toPills(); vl.move(-1); if (vl.cur().g !== undefined) vl.move(-1); else if (vl.items[vl.i - 1] && vl.items[vl.i - 1].g !== undefined) { vl.go(vl.i - 1); vl.go(vl.i + 1); } }
      else if (k === 'down') { vl.move(1); if (vl.cur().g !== undefined) vl.move(1); } else if (k === 'chup') { vl.page(-1); if (vl.cur().g !== undefined) vl.move(1); } else if (k === 'chdn') { vl.page(1); if (vl.cur().g !== undefined) vl.move(1); }
    };
    /* Al volver de la ficha de un club, se queda donde estaba */
    s.enter = function (a) { var l = foot.tables(); if (away && !a.comp && vl.items.length) { away = false; vl.draw(); return; } away = false; s.all = !a.comp || l.indexOf(a.comp) >= 0 ? l : [a.comp].concat(l); ps.foc = false; load(a.comp || comp || l[0]); toPills(); };
    return s;
  };

  /* ---- Mis equipos ---- */
  /* Se busca por el nombre o se recorre liga a liga. OK sigue a un equipo o deja de seguirlo */
  F.screens.teams = function () {
    var s = {}, e = s.el = el('div', 'screen frm fut bg'), fl = el('div', 'fld'), w = el('div', 'in'), inp = el('input'), none = el('div', 'nada'), nf = new ui.Focus(none), zone = 'in', at = '', req = 0;
    inp.type = 'text'; inp.placeholder = 'Buscar un equipo'; w.appendChild(inp); fl.appendChild(w); fl.style.cssText = 'position:absolute;left:152px;top:112px;width:1640px';
    var ps = new Pills(204, function (x) { at = x.id; load(true); });
    var vl = new ui.VList({ x: 152, y: 312, w: 1662, h: 768, ih: 96, cols: 3, gap: 14, gapx: 22, cls: 'tm', make: function (n) { n.im = shield(); n.n = el('div', 'n cut'); n.s = el('div', 's cut dim'); n.st = el('div', 'st_'); n.a = ui.icon('star'); n.b = ui.icon('staro'); add(n.st, n.a, n.b); add(n, n.im, n.n, n.s, n.st); },
      fill: function (n, t) { var on = !!foot.teams()[t.id]; n.im.put(t); n.n.textContent = t.n; n.s.textContent = t.league || ''; F.toggle(n, 'one', !t.league); F.toggle(n, 'on', on); n.a.style.display = on ? '' : 'none'; n.b.style.display = on ? 'none' : ''; } });
    none.style.top = '360px'; add(e, el('h1', null, 'Mis equipos'), fl, ps.el, vl.el, none);
    function word() { return inp.value.trim(); }
    function pills() { var n = Object.keys(foot.teams()).length; ps.set([{ id: MINE, n: 'Los que sigo' + (n ? ' (' + n + ')' : ''), ic: 'star' }].concat(foot.LEAGUES.map(function (c) { return { id: c.slug, n: c.n, comp: c }; })), at); }
    function msg(t, d, b) { F.clear(none); nf.cur = null; F.show(none, !!t); if (t) add(none, el('h2', null, t), d ? el('p', 'dim', d) : null, b); }
    /* En «Los que sigo», el que se deja de seguir no desaparece: se va al salir */
    function load(clear) {
      var me = ++req, q; if (clear) inp.value = ''; q = word(); pills(); vl.set([]); msg('Cargando…');
      (q.length >= 2 ? foot.seek(q) : at === MINE ? foot.names().then(foot.followed) : foot.teamsOf(foot.comp(at))).then(function (l) {
        if (me !== req) return; vl.set(l); vl.top = 0; vl.draw(); if (l.length) return msg('');
        if (q.length >= 2) msg('Sin resultados', 'Ningún equipo coincide con «' + q + '».'); else if (at === MINE) msg('Aún no sigues a ningún equipo', 'Búscalo por su nombre o elige una liga.'); else msg('Sin equipos', 'Todavía no hay datos de esta liga.');
      }, function (x) { if (me !== req) return; F.log('Equipos', x); msg('No se pudieron cargar los equipos', x.message + '.', ui.btn('Reintentar', function () { load(); to('comps'); })); });
    }
    var run = F.debounce(function () { load(); }, 400); inp.addEventListener('input', run);
    function to(z) { zone = z; F.toggle(w, 'sel', z === 'in'); ps.focus(z === 'comps'); vl.focus(z === 'list'); if (z === 'none') nf.on(); else nf.off(); }
    function edit() { fl.classList.add('edit'); ui.edit(inp, function () { fl.classList.remove('edit'); run.cancel(); load(); }); }
    s.key = function (k) {
      if (k === 'back') return F.app.back();
      if (zone === 'in') { if (k === 'ok') edit(); else if (k === 'down') to('comps'); return; }
      if (zone === 'none') { if (k === 'up') to('comps'); else nf.key(k); return; }
      if (zone === 'comps') { if (k === 'up') to('in'); else if (k === 'left') ps.move(-1); else if (k === 'right') ps.move(1); else if (k === 'ok') ps.ok(); else if (k === 'down') { if (vl.items.length) to('list'); else if (nf.all().length) to('none'); } return; }
      if (k === 'up') { if (!vl.move(-1)) to('comps'); } else if (k === 'down') vl.move(1); else if (k === 'left') vl.side(-1); else if (k === 'right') vl.side(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (k === 'ok' && vl.cur()) { foot.follow(vl.cur()); vl.draw(); pills(); }
    };
    F.on('foot', function () { if (F.app.screen === s) { pills(); vl.draw(); } });
    s.enter = function () { inp.value = ''; at = Object.keys(foot.teams()).length ? MINE : foot.LEAGUES[0].slug; load(); to('comps'); };
    return s;
  };

  /* ---- Ligas ---- */
  /* Las que no se marcan no salen en Fútbol ni avisan */
  F.screens.comps = function () {
    var s = {}, e = s.el = el('div', 'screen set gset fut bg'), info = el('div', 'dim ginf'), zone = 'list', at = '', ZN = [['', 'Todas las ligas']].concat(foot.ZONES.map(function (z) { return [z, z]; })).concat([['+', 'Marcar todas'], ['-', 'Desmarcar todas']]);
    var sl = new ui.VList({ x: 130, y: 150, w: 440, h: 858, ih: 78, cls: 'sec', make: function (n) { n.n = el('div', 'n cut'); n.appendChild(n.n); }, fill: function (n, x) { n.n.textContent = x[1]; F.toggle(n, 'on', x[0] === at); } });
    var vl = new ui.VList({ x: 640, y: 150, w: 1180, h: 880, ih: 88, cls: 'gk', make: function (n) { n.ck = el('i', 'ck'); n.n = el('div', 'n cut'); n.im = img('lgm'); add(n, n.ck, n.n, n.im); }, fill: function (n, c) { F.toggle(n, 'off', !!foot.hidden()[c.slug]); n.n.textContent = c.n; badge(n.im, c); } });
    add(e, el('h1', null, 'Ligas'), info, sl.el, vl.el);
    function draw(fresh) { var l = foot.COMPS.filter(function (c) { return !at || c.zone === at; }), h = foot.hidden(); if (fresh) { vl.set(l, 0); } else vl.sync(l, vl.i); sl.draw(); info.textContent = foot.COMPS.filter(function (c) { return !h[c.slug]; }).length + ' de ' + foot.COMPS.length + ' marcadas. Las demás no salen en Fútbol ni avisan.'; }
    function to(z) { zone = z; sl.focus(z === 'side'); vl.focus(z === 'list'); }
    function side() { var x = sl.cur()[0]; if (x !== '+' && x !== '-' && x !== at) { at = x; draw(true); } }
    s.key = function (k) {
      var x; if (k === 'back') return F.app.back();
      if (zone === 'side') { if (k === 'up' || k === 'down') { sl.move(k === 'up' ? -1 : 1); side(); } else if (k === 'right' || k === 'ok') { x = sl.cur()[0]; if (k === 'ok' && (x === '+' || x === '-')) { foot.show(vl.items, x === '+'); draw(); } else to('list'); } return; }
      if (k === 'left') to('side'); else if (k === 'up') vl.move(-1); else if (k === 'down') vl.move(1); else if (k === 'chup') vl.page(-1); else if (k === 'chdn') vl.page(1);
      else if (k === 'ok' && (x = vl.cur())) { foot.show([x], !!foot.hidden()[x.slug]); draw(); }
    };
    F.on('foot', function () { if (F.app.screen === s) draw(); });
    s.enter = function () { at = ''; sl.set(ZN, 0); draw(true); to('list'); };
    return s;
  };

  /* Lo que hay pendiente de avisar. Elegir uno lo quita */
  F.showBells = function (done) {
    var l = bell.coming(); if (!l.length) return ui.toast('No hay avisos pendientes');
    ui.choose('Próximos avisos', l.slice(0, 40).map(function (k) { var w = F.dayName(k.at) + ', ' + F.time(k.at), n = k.home + ' – ' + k.away; return { n: n, v: w, act: function () { ui.choose(n, [{ n: 'Quitar el aviso', bad: true, act: function () { bell.drop(k); ui.toast('Aviso quitado'); done(); } }, { n: 'Cancelar' }], k.comp + ' • ' + w); } }; }), 'Elige uno para quitarlo.');
  };
})(window.F);
