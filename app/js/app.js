/* VINIPTV · arranque y navegación entre pantallas. */
(function (F) {
  'use strict';
  var app = F.app = { screen: null }, made = {}, hist = [], cur = null, root, ld;
  function get(n) { if (!made[n]) { made[n] = F.screens[n](); F.show(made[n].el, false); root.insertBefore(made[n].el, root.firstChild); } return made[n]; }
  function show(n, a) {
    var s = get(n), o = app.screen;
    /* Al cambiar de sección se vuelve a cerrar lo que se abrió con el PIN */
    if (TOP[n] && n !== cur) F.pin.leave(n === 'tv' ? 'g/' + F.zap.gid : n === 'settings' ? F.pin.SET : '');
    if (o) { if (o.leave) o.leave(n); if (o !== s) F.show(o.el, false); }
    if (n !== cur) F.note('Pantalla: ' + (NAMES[n] || n)); app.screen = s; cur = n; F.show(s.el, true);
    F.ui.rail.leave(); F.ui.rail.show(!!s.rail); if (s.rail) F.ui.rail.mark(s.rail);
    s.enter(a || {});
  }
  var NAMES = { home: 'Inicio', tv: 'Directo', movie: 'Películas', series: 'Series', football: 'Fútbol', search: 'Búsqueda', settings: 'Ajustes', welcome: 'bienvenida', who: 'elegir perfil', play: 'reproductor', carta: 'TV a la carta', form: 'editar lista', pair: 'alta con el móvil', link: 'conectar la cuenta', groups: 'grupos', detail: 'ficha' };
  var TOP = { home: 1, tv: 1, movie: 1, series: 1, football: 1, search: 1, settings: 1, welcome: 1, who: 1 };
  app.go = function (n, a) {
    /* Ajustes puede pedir el PIN; en un perfil infantil, siempre */
    if ((n === 'settings' || n === 'groups' || n === 'form' || n === 'pair' || n === 'link') && F.store.active() && F.pin.shutSettings()) { var v = !!app.screen; return F.pin.ask(F.pin.SET, F.src.kid() ? 'Este perfil es infantil.' : 'Ajustes está protegido.', function () { app.go(n, a); }, function () { if (!v) app.start(); else if (app.screen && app.screen.railBack) app.screen.railBack(); }); }
    if (TOP[n]) { hist = []; a = a || {}; a.rail = true; } else if (a && a.root) hist = ['tv']; else if (cur && cur !== n) hist.push(cur);
    show(n, a);
  };
  app.back = function (to) { var n = to || hist.pop() || app.first(); if (to) hist = []; show(n, {}); };
  /* La pantalla por la que se empieza */
  app.first = function () { return F.store.set().home ? 'home' : 'tv'; };
  app.at = function (n) { return made[n]; };
  app.from = function () { return hist[hist.length - 1]; };
  app.askExit = function () { F.ui.choose('¿Salir de VINIPTV?', [{ ic: 'out', n: 'Salir', act: app.exit }, { ic: 'close', n: 'Cancelar' }]); };
  app.exit = function () {
    try { F.player.stop(); F.player.leave('Se cierra la app'); } catch (e) { F.log('Salir', e); }          /* un fallo del vídeo no debe impedir el cierre */
    try { tizen.application.getCurrentApplication().exit(); } catch (e) { F.net.wake(); F.ui.toast('Cierra la pestaña para salir'); }
  };
  /* Salir de un perfil infantil pide el PIN, y entrar en uno protegido también */
  var entered = false;
  app.profile = function (pid) {
    var s = F.store.set(), kid = pid !== s.pid && F.src.kid();
    function go() { F.pin.lock(); entered = true; F.store.useProfile(pid); F.ui.fx(); F.ui.rail.refresh(); return app.start(); }
    if (F.pin.on() && (kid || s.shut[pid] && !(pid === s.pid && entered))) { F.pin.lock(); return F.pin.ask('', kid ? 'Para salir de un perfil infantil.' : 'Este perfil está protegido.', go); }
    return go();
  };
  app.loading = function (t) { F.show(ld, !!t); ld.firstChild.textContent = t || ''; };

  /* Panel para cambiar de lista, desde el logo del menú. Se sigue en la misma sección */
  app.lists = function () {
    var at = cur, now = F.src.pl && F.src.pl.id;
    function go() {
      F.ui.choose('Cambiar de lista', F.store.set().playlists.map(function (p) { var on = p.id === now; return { n: p.name, v: F.wire.on(p.id) ? 'WireGuard' : '', cur: on, act: function () { if (on) return; F.store.set({ active: p.id }); F.ui.rail.leave(); app.start(at); } }; })
        .concat([{ ic: 'gear', n: 'Gestionar listas', act: function () { app.go('settings'); } }]));
    }
    if (F.src.kid()) F.pin.ask('', 'Para cambiar de lista.', go); else go();
  };
  /* Cuánto tarda en abrirse y cuánto se atasca en el primer minuto y medio: queda en el registro */
  var shown = false; function secs(ms) { return (ms / 1000).toFixed(1).replace('.', ',') + ' s'; }
  function pulse() {
    var last = Date.now(), end = last + 9e4, n = 0, sum = 0, top = 0, t = setInterval(function () {
      var now = Date.now(), late = now - last - 100; last = now; if (document.hidden || late > 6e4) return;
      if (late > 300) { n++; sum += late; top = Math.max(top, late); } if (now > end) { clearInterval(t); F.note('Al abrir, ' + (n ? n + (n === 1 ? ' parón' : ' parones') + ' de la app, ' + secs(sum) + ' en total y ' + secs(top) + ' el más largo' : 'sin parones de la app')); }
    }, 100);
  }
  /* at: sección en la que seguir, si la lista nueva la tiene */
  app.start = function (at) {
    var p = F.store.active(); F.nap.set(null);
    F.player.stop();
    if (!p) { app.loading(null); app.go('welcome'); return Promise.resolve(); }
    app.loading('Abriendo ' + p.name + '…');
    return F.src.open(p, app.loading).then(function () {
      app.loading(null); F.zap.gid = '*';
      var only = !F.src.live.length;
      app.go(at === 'home' && F.store.set().home || at === 'settings' || at === 'search' || at === 'football' && F.store.set().football || (at === 'movie' || at === 'series') && F.src.kinds[at] ? at : F.store.set().home && !at ? 'home' : only ? (F.src.kinds.movie ? 'movie' : 'series') : 'tv', { fresh: true });
      if (!shown) { shown = true; F.note('Lista en pantalla a los ' + secs(performance.now()) + ' de abrir la app'); }
    }, function (e) {
      if (e.gone) return F.net.back().then(function () { return app.start(at); });          /* se salió de la app a medias */
      app.loading(null); F.log('Abrir lista ' + F.trail.way(p.id), e); if (!e.bad) F.trail.failed(p, e.wire ? null : F.trail.reason(e), '', e.wire ? e.message : '');
      F.ui.choose('No se pudo abrir «' + p.name + '»', [
        { ic: 'refresh', n: 'Reintentar', act: app.start }, { ic: 'edit', n: 'Editar la lista', act: function () { F.pin.ask(F.pin.shutSettings() ? F.pin.SET : '@', '', function () { hist = ['settings']; cur = null; show('form', { type: p.type, pl: p }); }, app.start); } }, { ic: 'gear', n: 'Ir a Ajustes', act: function () { app.go('settings'); } }
      ], e.message + '.' + F.trail.hint(e.status), function () { app.go('settings'); });
    });
  };

  /* Hay una pantalla normal a la vista, sin nada delante. */
  app.free = function () { return !document.hidden && !!app.screen && cur !== 'play' && cur !== 'form' && cur !== 'link' && cur !== 'who' && !F.ui.modal() && !document.getElementById('intro'); };

  /* Se puede enseñar un aviso encima: ni escribiendo ni entrando */
  app.calm = function () { return !!app.screen && !/^(form|link|pair|who|welcome|teams)$/.test(cur) && !F.ui.editing() && !document.getElementById('intro') && ld.style.display === 'none'; };

  function boot() {
    root = document.getElementById('app'); ld = document.getElementById('load'); pulse();
    if (window.innerWidth && window.innerWidth !== 1920) document.documentElement.style.zoom = window.innerWidth / 1920;
    ld.appendChild(F.ui.mark('full', 88)); F.player.init(); F.ui.fx(); F.ui.intro(); F.ui.initKeys(); F.ui.rail.init(); F.ui.rail.show(false); F.logSave(true); if (F.crashed) F.log('La vez anterior no se cerró desde la app: se apagó la TV, falló o la cerró el sistema'); F.trail.device(); F.sync.init(); F.news.auto(true);
    document.addEventListener('visibilitychange', function () { if (!document.hidden) F.news.auto(true); });
    setInterval(function () { if (F.store.set().mode === 'auto') F.look.apply(); if (app.screen && app.screen.tick && !document.hidden) app.screen.tick(); F.foot.bell.tick(); F.bell.tick();
      if (!document.hidden && app.screen && cur !== 'play' && cur !== 'form' && cur !== 'link' && !F.ui.modal()) { F.src.auto(); F.epg.auto(); F.news.auto(); } }, 20000);
    /* Un perfil protegido no se abre solo: hay que elegirlo y escribir el PIN */
    if (F.store.active() && F.store.many() && (F.store.set().askWho || F.pin.on() && F.store.set().shut[F.store.set().pid])) app.go('who', { boot: true }); else app.start();
  }
  /* Dónde ha fallado la propia app: archivo, línea, por dónde venía y en qué pantalla */
  function where(e) { return String(e && e.stack || '').split('\n').slice(1, 5).map(function (x) { return (/([\w-]+\.js:\d+)/.exec(x) || [])[1]; }).filter(Boolean).join(' < '); }
  window.onerror = function (m, f, l, c, e) { F.log('Error de la app: ' + m + ' (' + String(f).split('/').pop() + ':' + l + (where(e) ? ', ' + where(e) : '') + ', en ' + (NAMES[cur] || cur) + ')'); };
  window.addEventListener('unhandledrejection', function (e) { F.log('Error de la app sin atender (' + (where(e.reason) || 'sin detalle') + ')', e.reason); });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot); else boot();
})(window.F);
