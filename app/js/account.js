/* VINIPTV · «¿Quién está viendo?» y conexión de la TV a la cuenta. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui;

  F.newProfile = function (done) {
    if (F.src.kid()) F.pin.ask(F.pin.free(F.pin.SET) ? F.pin.SET : '', 'Para añadir un perfil.', function () { make(done); }); else make(done);
  };
  function make(done) {
    ui.prompt('Nombre del perfil', '', '', function (v) {
      if (!v) return; var used = F.store.set().profs.map(function (p) { return p.c; }), c = 0; while (c < ui.TINTS.length - 1 && used.indexOf(c) >= 0) c++;
      var p = F.store.addProfile(v.slice(0, 24), c); ui.rail.refresh(); done(p);
    });
  }

  F.screens.who = function () {
    var s = { who: true }, e = s.el = el('div', 'screen who bg'), panel = el('div', 'panel'), box = el('div', 'faces'), fa = new ui.Focus(box), boot, w = ui.mark('icon', 74);
    add(panel, w, el('h1', null, '¿Quién está viendo?'), el('p', null, 'Elige un perfil.'), box); e.appendChild(panel);
    function tile(face, name, act) { var n = el('div', 'fc f'); add(n, face, el('span', 'cut', name)); n.act = act; box.appendChild(n); return n; }
    function build() {
      var S = F.store.set(); F.clear(box); fa.cur = null;
      S.profs.forEach(function (p) { var n = tile(ui.pcard(p), p.n, function () { F.app.profile(p.id); }); if (F.pin.on() && S.shut[p.id]) { var lk = ui.lock(); F.show(lk, true); n.appendChild(lk); } if (p.id === S.pid) fa.cur = n; });
      if (S.profs.length < 8) { var m = el('div', 'face pcard plus', '+'); tile(m, 'Añadir', function () { F.newProfile(function (p) { F.app.profile(p.id); }); }); }
      F.toggle(panel, 'many', box.children.length > 6); fa.on();
    }
    s.enter = function (a) { boot = !!a.boot; build(); };
    s.key = function (k) { if (k === 'back') return boot ? F.app.askExit() : F.app.go(F.src.pl && F.src.live && F.src.live.length ? 'tv' : 'settings'); fa.key(k); };
    F.on('sync', function () { if (F.app.screen === s && !ui.modal()) build(); });
    return s;
  };

  F.screens.link = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen pair bg'), card = el('div', 'qr'), hole = el('div', 'code'), tx = el('div', 'tx'), ol = el('ol'), addr = el('div', 'addr'), cod = el('div', 'cod'), st = el('div', 'st'), acts = el('div'), fa = new ui.Focus(acts), run = 0;
    ['Escanea el código con el móvil.', 'Inicia sesión en tu cuenta de VINIPTV.', 'Comprueba el código y pulsa «Conectar».'].forEach(function (t) { ol.appendChild(el('li', null, t)); });
    card.appendChild(hole); add(tx, el('h1', null, 'Conectar la cuenta'), ol, cod, st, acts); add(e, card, addr, tx);
    function say(t, cls) { st.className = 'st ' + (cls || ''); st.textContent = t; }
    function buttons(retry) { F.clear(acts); fa.cur = null; if (retry) acts.appendChild(ui.btn('Otro código', open)); acts.appendChild(ui.btn('Cancelar', function () { F.app.back(F.store.active() ? null : 'welcome'); })); fa.on(); }
    function fail(t) { F.clear(hole); addr.textContent = cod.textContent = ''; say(t, 'err'); buttons(true); }
    function open() {
      var me = ++run, name = 'Samsung TV'; F.clear(hole); addr.textContent = cod.textContent = ''; say('Preparando el código…'); buttons(false);
      try { name = 'TV ' + webapis.productinfo.getModel(); } catch (x) {}
      F.sync.call('/api/enlace', { nombre: name, tipo: 'tizen', equipo: F.sync.device(), listas: F.store.set().playlists.length }).then(function (r) {
        if (me !== run) return;
        hole.appendChild(F.qrCanvas(r.url, 560)); addr.textContent = 'o entra en ' + r.web; cod.textContent = r.codigo; say('Esperando confirmación…'); wait(me, r.secreto, 0);
      }).catch(function (x) { if (me === run) { F.log('Conectar la cuenta', x); fail(x.message + '.'); } });
    }
    function wait(me, key, miss) {
      setTimeout(function () {
        if (me !== run) return;
        F.sync.call('/api/enlace/estado', { secreto: key }).then(function (r) {
          if (me !== run) return;
          if (r.estado === 'espera') return wait(me, key, 0);
          if (r.estado !== 'ok') return fail('El código ha caducado o ha sido rechazado.');
          say('Cuenta conectada. Sincronizando…', 'on');
          return F.sync.join(r.token, r.correo).then(function () {
            ui.toast('Conectada como ' + r.correo); if (me !== run) return;
            if (!F.store.active()) return F.app.go('welcome');
            if (F.store.many()) F.app.go('who', { boot: true }); else F.app.start();
          });
        }).catch(function (x) { if (me !== run) return; if (miss > 4 || F.sync.on()) { F.log('Conectar la cuenta', x); fail(x.message + '.'); } else wait(me, key, miss + 1); });
      }, 2500);
    }
    s.enter = open; s.leave = function () { run++; };
    s.key = function (k) { if (k === 'back') return F.app.back(F.store.active() ? null : 'welcome'); fa.key(k); };
    return s;
  };
})(window.F);
