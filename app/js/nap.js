/* VINIPTV · temporizador y avisos de programas. Mismas reglas y textos que android/…/AppModel.kt. */
(function (F) {
  'use strict';
  var pl = F.player, ui = F.ui, S = F.store.set, nap = F.nap = { soon: false }, at = null, min = 0, clock = 0;

  /* ---- Temporizador. at: a qué hora parar; 0, al terminar lo que se está viendo; null, sin él ---- */
  function left() {
    if (at === null) return null; if (at) return at - Date.now(); var j = pl.job, d; if (!j) return null;
    d = j.mode === 'archive' ? j.prog[1] - j.prog[0] : pl.dur(); return d > 0 ? d - pl.time() : null;
  }
  function soon(v) { if (nap.soon === v) return; nap.soon = v; F.emit('nap'); if (v && F.app.screen !== F.app.at('play')) ui.toast('La reproducción se parará en 1 minuto', 6000); }
  function look() { var n = left(); if (at && n <= 0) return sleep(); soon(!!pl.mode && n !== null && n <= 6e4); }
  nap.set = function (t, m) { clearInterval(clock); at = t; min = m || 0; soon(false); if (t !== null) clock = setInterval(look, 1000); };
  function sleep() {
    var on = !!pl.mode, s = F.app.screen; nap.set(null); if (!on) return; ui.shut(); nap.slept = true;
    if (s && s.sleep) s.sleep(); else pl.stop(); ui.toast('Reproducción parada por el temporizador', 6000);
  }
  /* Ha terminado lo que se veía. Cierto si había que parar ahí */
  nap.over = function () { if (at !== 0) return false; sleep(); return true; };
  nap.awake = function () { nap.set(null); ui.toast('Temporizador desactivado'); };
  nap.text = function () { return at === null ? 'Desactivado' : at === 0 ? 'Al terminar' : 'Quedan ' + F.mins(Math.max(0, at - Date.now()) + 29e3); };
  nap.choose = function () {
    var j = pl.job, now = Date.now(), p, o, was = min; if (!j) return; p = j.mode === 'live' && F.epg.at(j.item, now);
    o = [{ n: 'Desactivado', cur: at === null, act: function () { nap.set(null); } }].concat([30, 60, 90].map(function (n) { return { n: n + ' minutos', v: 'A las ' + F.time(now + n * 6e4), cur: at !== null && was === n, act: function () { nap.set(Date.now() + n * 6e4, n); ui.toast('La reproducción se parará en ' + n + ' minutos'); } }; }));
    if (p) o.push({ n: 'Al terminar el programa', v: 'A las ' + F.time(p[1]), cur: was === -1, act: function () { nap.set(p[1], -1); ui.toast('La reproducción se parará a las ' + F.time(p[1])); } });
    else if (j.mode !== 'live') o.push({ n: j.mode === 'archive' ? 'Al terminar el programa' : j.item.meta && j.item.meta.kind === 'series' ? 'Al terminar el episodio' : 'Al terminar la película', cur: at === 0, act: function () { nap.set(0); ui.toast('La reproducción se parará al terminar'); } });
    ui.choose('Temporizador', o, at === null ? '' : nap.text() + '.');
  };
  F.on('tune', function () { if (at === 0 && pl.mode === 'live') nap.set(null); });

  /* ---- Avisos de programas: de cada perfil, solo en esta TV. Suenan con la app abierta ---- */
  var bell = F.bell = {}, D = null, LATE = 12e5;
  function data() { if (!D) { try { D = JSON.parse(localStorage.getItem('faro.avisos-tv')); } catch (e) {} D = D || {}; } return D; }
  function mine() { var p = S().pid, d = data(), now = Date.now(); return d[p] = (d[p] || []).filter(function (x) { return x.at > now - LATE && F.store.playlist(x.list); }); }
  function save() { var d = data(); Object.keys(d).forEach(function (p) { if (!d[p].length || !S().profs.some(function (x) { return x.id === p; })) delete d[p]; }); try { localStorage.setItem('faro.avisos-tv', JSON.stringify(d)); } catch (e) { F.log('Guardar avisos', e); } }
  function id(c, p) { return 'tv/' + F.src.pl.id + '/' + c.k + '/' + p[0]; }
  bell.has = function (c, p) { var i = id(c, p); return mine().some(function (x) { return x.id === i; }); };
  bell.drop = function (i) { data()[S().pid] = mine().filter(function (x) { return x.id !== i; }); save(); };
  bell.set = function (c, p, on) {
    bell.drop(id(c, p)); if (on) { mine().push({ id: id(c, p), at: p[0], n: p[2], list: F.src.pl.id, k: c.k, ch: c.n }); save(); }
    ui.toast(on ? 'Aviso activado. La app tiene que estar abierta' : 'Aviso quitado');
  };
  bell.coming = function () { var now = Date.now(); return mine().filter(function (x) { return x.at > now; }).sort(function (a, b) { return a.at - b.at; }); };
  function watch(x) {
    function go() { var c = F.src.byKey[x.k]; if (!c) return ui.toast('Ese canal ya no está en la lista'); F.pin.channel(c, function () { F.zap.group('*', c.k); pl.live(F.src.pl, c); F.app.go('play', { root: true }); }); }
    if (F.src.pl && F.src.pl.id === x.list) go(); else { S({ active: x.list }); F.app.start().then(function () { if (F.src.pl && F.src.pl.id === x.list) go(); }); }
  }
  function when(x) { return Date.now() - x.at > 18e4 ? 'Ha empezado a las ' + F.time(x.at) : 'Empieza ahora'; }
  bell.tick = function () {
    var now, l, it; if (!F.src.live || document.hidden) return; now = Date.now(); l = mine().filter(function (x) { return x.at <= now + 5e3; }); if (!l.length) return;
    data()[S().pid] = mine().filter(function (x) { return l.indexOf(x) < 0; }); save(); it = pl.mode === 'live' && pl.item;
    /* Un perfil infantil no recibe lo que no puede ver */
    l = l.filter(function (x) { var c = F.src.pl.id === x.list && F.src.byKey[x.k]; return !F.src.kid() || c && F.src.sees(c.g); });
    l = l.filter(function (x) { if (!it || F.src.pl.id !== x.list || it.k !== x.k) return true; ui.toast('Empieza «' + x.n + '»', 6000); return false; }); if (!l.length) return;
    if (ui.modal() || !F.app.calm()) return ui.toast(when(l[0]) + ' «' + l[0].n + '» en ' + l[0].ch, 6000);
    var no = { ic: 'close', n: 'Ahora no' };
    if (l.length === 1) ui.choose(l[0].n, [{ ic: 'play', n: 'Ver ahora', act: function () { watch(l[0]); } }, no], when(l[0]) + ' en ' + l[0].ch + '.');
    else ui.choose('Tus avisos', l.map(function (x) { return { ic: 'play', n: x.n, v: x.ch, act: function () { watch(x); } }; }).concat([no]));
  };
  /* Los pendientes. Elegir uno lo quita */
  bell.show = function (done) {
    var l = bell.coming(); if (!l.length) return ui.toast('No hay avisos pendientes');
    ui.choose('Avisos de programas', l.slice(0, 40).map(function (x) { var w = F.dayName(x.at) + ', ' + F.time(x.at); return { n: x.n, v: w, act: function () { ui.choose(x.n, [{ ic: 'trash', n: 'Quitar el aviso', bad: true, act: function () { bell.drop(x.id); ui.toast('Aviso quitado'); done(); } }, { ic: 'close', n: 'Cancelar' }], x.ch + ', ' + w.toLowerCase() + '.'); } }; }), 'Elige uno para quitarlo.');
  };
})(window.F);
