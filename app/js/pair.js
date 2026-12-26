/* VINIPTV · configurar desde el móvil: arranca el servicio de la TV, muestra el QR y recoge los datos. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, PORTS = [8741, 8742, 8743];
  F.screens = F.screens || {};
  F.canPair = function () { return !window.FARO_SIN_SERVICIO; };

  function call(port, path, data, ms) {
    return new Promise(function (ok, ko) {
      var x = new XMLHttpRequest(); x.open(data ? 'POST' : 'GET', 'http://127.0.0.1:' + port + path, true); x.timeout = ms || 4000;
      x.onload = function () { try { if (x.status === 200) ok(JSON.parse(x.responseText)); else ko(new Error('HTTP ' + x.status)); } catch (e) { ko(e); } };
      x.onerror = x.ontimeout = function () { ko(new Error('sin respuesta')); };
      x.send(data ? JSON.stringify(data) : null);          /* text/plain: evita la consulta previa CORS */
    });
  }
  function find() {
    return Promise.all(PORTS.map(function (p) { return call(p, '/tv/hello', null, 900).then(function (r) { return r.faro ? p : 0; }, function () { return 0; }); })).then(function (l) { return l.filter(Boolean)[0] || 0; });
  }
  function launch() {
    return new Promise(function (ok, ko) {
      var id = tizen.application.getCurrentApplication().appInfo.packageId + '.Servicio';
      tizen.application.launchAppControl(new tizen.ApplicationControl('http://tizen.org/appcontrol/operation/service'), id, ok, ko);
    });
  }
  function connect(alive) {
    return find().then(function (p) {
      if (p) return p;
      var t0 = Date.now();
      return launch().then(function () {
        return (function again() {
          if (!alive()) return 0;
          return find().then(function (q) { if (q) return q; if (Date.now() - t0 > 12000) throw new Error('el servicio no responde'); return new Promise(function (r) { setTimeout(r, 400); }).then(again); });
        })();
      });
    });
  }
  F.service = { call: call, connect: function (alive) { return window.tizen && tizen.application && tizen.application.launchAppControl ? connect(alive) : find().then(function (p) { if (!p) throw new Error('sin servicio'); return p; }); } };
  function myIp(list) { var ip = ''; try { ip = webapis.network.getIp(); } catch (e) {} return /^\d+\.\d+\.\d+\.\d+$/.test(ip || '') && ip !== '0.0.0.0' && ip !== '127.0.0.1' ? ip : list[0] || ''; }
  /* El móvil recibe lo justo para editar: nunca contraseñas ni direcciones con claves. */
  function lists(sel) { return F.store.set().playlists.map(function (p) { return { id: p.id, type: p.type, name: p.name, server: p.server || '', user: p.user || '', ua: p.ua || '', fmt: p.fmt || '', alt: p.alt || '', wg: !!F.wire.of(p.id), epg: !!p.epgUrl, sel: p.id === sel }; }); }

  F.screens.pair = function () {
    var s = { norail: true }, e = s.el = el('div', 'screen pair bg'), card = el('div', 'qr'), hole = el('div', 'code'), tx = el('div', 'tx'), ol = el('ol'), addr = el('div', 'addr'), st = el('div', 'st'), acts = el('div'), fa = new ui.Focus(acts), run = 0, port = 0, busy = false, type, only = null, h1 = el('h1'), ls = ['Conecta el móvil a la misma red que la TV.', 'Escanea el código con el móvil.', ''].map(function (t) { var n = el('li', null, t); ol.appendChild(n); return n; });
    card.appendChild(hole); add(tx, h1, ol, st, acts); add(e, card, addr, tx);
    function say(t, cls) { st.className = 'st ' + (cls || ''); st.textContent = t; }
    function buttons(retry) {
      F.clear(acts); fa.cur = null;
      if (retry) acts.appendChild(ui.btn('Volver a intentarlo', function () { open(); }));
      if (!only) acts.appendChild(ui.btn('Usar el mando', function () { F.app.go('form', { type: type || 'xtream' }); })); acts.appendChild(ui.btn('Cancelar', function () { F.app.back(); })); fa.on();
    }
    function open() {
      var me = ++run, alive = function () { return me === run; };
      F.clear(hole); addr.textContent = ''; busy = false; say('Preparando el código…'); buttons(false);
      F.service.connect(alive).then(function (p) { if (!alive()) return; port = p; return call(p, '/tv/open', { wire: true, only: !!only, lists: only ? [{ id: s.sel || '', name: only.name, sel: true }] : lists(s.sel), uas: F.UAS.map(function (u) { return [u[0], u[1]]; }) }); }).then(function (r) {
        if (!alive() || !r) return;
        var ip = myIp(r.ips); if (!ip) throw new Error('la TV no está conectada a la red');
        var u = 'http://' + ip + ':' + r.port + '/' + r.code;
        hole.appendChild(F.qrCanvas(u, 560)); addr.textContent = u.replace('http://', ''); say('Esperando al móvil…'); poll(me, 0);
      }).catch(function (x) {
        if (!alive()) return; F.log('Configurar con el móvil', x);
        say('No se puede configurar desde el móvil (' + (x.message || x.name || 'error') + '). Usa el mando.', 'err'); buttons(true);
      });
    }
    function poll(me, miss) {
      setTimeout(function () {
        if (me !== run) return;
        call(port, '/tv/poll').then(function (r) {
          if (me !== run) return;
          if (r.item && !busy) (only ? file : take)(r.item, me); else if (!busy && !s.bad) say(r.seen ? only ? 'Móvil conectado. Elige el archivo.' : 'Móvil conectado. Escribe los datos.' : 'Esperando al móvil…', r.seen ? 'on' : '');
          poll(me, 0);
        }, function () { if (me !== run) return; if (miss > 5) { say('El código ha caducado.', 'err'); F.clear(hole); addr.textContent = ''; buttons(true); } else poll(me, miss + 1); });
      }, 800);
    }
    function reply(ok, msg) { return call(port, '/tv/result', { ok: ok, msg: msg, lists: lists(s.sel) }).catch(F.noop); }
    /* Solo el archivo de WireGuard: se lo queda quien lo ha pedido */
    function file(d, me) {
      var w; try { w = F.wire.make(d.wgName, d.wg); } catch (x) { s.bad = true; say(x.message + '.', 'err'); return reply(false, x.message + '.'); }
      busy = true; reply(true, 'WireGuard guardado en la TV.').then(function () { if (me !== run) return; var f = only.done; F.app.back(); f(w); ui.toast('WireGuard guardado'); if (F.app.screen.enter && F.app.screen === F.app.at('wire')) F.app.screen.enter({}); });
    }
    function take(d, me) {
      var old = d.id && F.store.playlist(d.id), p = old ? JSON.parse(JSON.stringify(old)) : { id: 'p' + Date.now().toString(36), type: d.type === 'm3u' ? 'm3u' : 'xtream' };
      ['name', 'server', 'user', 'ua', 'fmt', 'alt'].forEach(function (k) { if (d[k] !== undefined) p[k] = d[k]; });
      ['pass', 'url', 'epgUrl'].forEach(function (k) { if (d[k]) p[k] = d[k]; });
      if (!/^(ts|m3u8)$/.test(p.fmt || '')) p.fmt = ''; p.okFmt = null;
      var bad = F.src.check(p), wg = null, was = F.wire.of(p.id); if (!bad && d.wg) try { wg = F.wire.make(d.wgName, d.wg); } catch (x) { bad = x.message + '.'; } busy = true; s.bad = false;
      if (bad) { busy = false; s.bad = true; say(bad, 'err'); return reply(false, bad); }
      say('Comprobando «' + p.name + '»…', 'on'); if (wg) F.wire.put(p.id, wg);
      F.src.refresh(p, function (t) { if (me === run) say(t, 'on'); }).then(function (r) {
        return reply(true, (old ? 'Cambios guardados. ' : 'Lista añadida. ') + (r.chans.length ? F.num(r.chans.length) + ' canales en la TV.' : 'Disponible en la TV.')).then(function () {
          if (me !== run) return; F.store.set({ active: p.id }); ui.toast(old ? 'Cambios guardados' : 'Lista añadida desde el móvil'); return F.app.start();
        });
      }, function (x) { if (wg) F.wire.put(p.id, was); busy = false; s.bad = true; var m = x.message + '.' + (x.status === 401 || x.status === 403 ? ' Prueba con otro User-Agent.' : ''); F.log('Alta desde el móvil', x); if (me === run) say(m, 'err'); return reply(false, m); });
    }
    s.enter = function (a) { only = a.wire ? a : null; h1.textContent = only ? 'WireGuard desde el móvil' : 'Configurar desde el móvil'; ls[2].textContent = only ? 'Elige el archivo .conf y envíalo.' : 'Escribe los datos y envíalos.'; s.sel = a.pl ? a.pl.id : null; type = a.type; s.bad = false; open(); };
    s.leave = function () { run++; if (port) call(port, '/tv/close').catch(F.noop); port = 0; };
    s.key = function (k) { if (k === 'back') return F.app.back(); fa.key(k); };
    return s;
  };
})(window.F);
