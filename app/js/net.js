/* VINIPTV · red.
   Un XMLHttpRequest no puede llevar su propio User-Agent, así que se usan dos vías:
   1) tizen.websetting.setUserAgentString cambia el del WebView entero.
   2) tizen.download acepta cabeceras por petición; se usa si la primera falla.
   El reproductor lleva el suyo aparte (AVPlay, USER_AGENT). */
(function (F) {
  'use strict';
  var net = F.net = {};
  var ORIG = navigator.userAgent, cur = ORIG, viaDl = {}, asApp = {}, APP = 'VINIPTV/1.0';
  net.webUa = function () { return cur; };
  net.deviceUa = ORIG;
  net.uaState = 'Sin cambios';

  function origin(u) { var m = /^https?:\/\/[^\/]+/i.exec(u); return m ? m[0].toLowerCase() : ''; }

  net.ensureUa = function (ua) {
    var want = ua || ORIG;
    if (want === cur) return Promise.resolve(true);
    return new Promise(function (ok) {
      var done = false, fin = function (r, why) {
        if (done) return; done = true;
        if (r) { cur = want; net.uaState = ua ? 'Aplicado' : 'Sin cambios'; } else { net.uaState = 'No admitido por la TV'; F.log('User-Agent del WebView', why); }
        ok(r);
      };
      try {
        if (!window.tizen || !tizen.websetting) return fin(false, 'API websetting no disponible');
        tizen.websetting.setUserAgentString(want, function () { fin(true); }, function (e) { fin(false, e); });
      } catch (e) { return fin(false, e); }
      setTimeout(function () { fin(false, 'sin respuesta'); }, 1500);
    });
  };

  /* Todo lo que hay abierto con los proveedores. Al salir de la app se corta en el acto: oculta, la TV la congela y lo que quede abierto sigue ocupando la conexión de la cuenta.
     Lo que se estaba descargando vuelve a pedirse al regresar, y mientras tanto no se abre nada */
  var opened = [], waits = [], off = false;
  net.track = function (stop) { opened.push(stop); return function () { var i = opened.indexOf(stop); if (i >= 0) opened.splice(i, 1); }; };
  net.cut = function () { var l = opened; off = true; opened = []; l.forEach(function (f) { try { f(); } catch (e) {} }); return l.length; };
  net.away = function () { return off; };
  net.wake = function () { var l = waits; off = false; waits = []; l.forEach(function (f) { f(); }); };
  net.back = function () { return off ? new Promise(function (ok) { waits.push(ok); }) : Promise.resolve(); };
  function gone() { var e = new Error('Se ha salido de la app'); e.status = -1; e.gone = true; return e; }
  function stay(run) { return net.back().then(run).catch(function (e) { if (!e.gone) throw e; return stay(run); }); }

  function httpErr(status, url) {
    var e = new Error(status === 0 ? 'No se pudo conectar con el servidor' : status === 401 || status === 403 ? 'El servidor rechazó el acceso (HTTP ' + status + ')' : status === 404 ? 'Dirección no encontrada (HTTP 404)' : 'El servidor respondió HTTP ' + status);
    e.status = status; return e;
  }
  /* El error, con lo que ha contestado el servidor */
  function told(x, url) {
    var e = httpErr(x.status, url), h = function (k) { try { return x.getResponseHeader(k) || ''; } catch (y) { return ''; } }, s = ''; try { s = x.responseText.slice(0, 2000); } catch (y) {}
    if (x.status) e.info = { code: x.status, ms: -1, type: h('Content-Type').split(';')[0], by: h('Server').slice(0, 40), text: s }; return e;
  }

  function xhr(url, type, timeout, onProg) {
    return new Promise(function (ok, ko) {
      if (off) return ko(gone());
      var x = new XMLHttpRequest(), end = net.track(function () { ko(gone()); x.abort(); });
      x.onloadend = end; x.open('GET', url, true);
      x.responseType = type;
      x.timeout = timeout || 45000;
      x.onload = function () { if (x.status >= 200 && x.status < 300 || (x.status === 0 && x.response && /^file:/.test(url))) ok(x.response); else ko(F.wire.error(x) || told(x, url)); };
      x.onerror = function () { ko(httpErr(0, url)); };
      x.ontimeout = function () { var e = new Error('El servidor no respondió a tiempo'); e.status = -1; ko(e); };
      if (onProg) x.onprogress = function (ev) { onProg(ev.loaded, ev.lengthComputable ? ev.total : 0); };
      x.send();
    });
  }

  /* Descarga con cabecera User-Agent mediante el gestor del sistema. */
  function viaManager(url, ua, onBytes, onProg) {
    return new Promise(function (ok, ko) {
      if (!window.tizen || !tizen.download || !tizen.filesystem) return ko(new Error('La TV no ofrece el gestor de descargas'));
      if (off) return ko(gone());
      var name = 'faro' + Date.now() + '.tmp', req, id = null, dirs = ['wgt-private-tmp', 'downloads'], end = net.track(function () { bad(gone()); if (id !== null) tizen.download.cancel(id); });
      var t = setTimeout(function () { end(); if (id !== null) try { tizen.download.cancel(id); } catch (e) {} ko(new Error('La descarga no terminó a tiempo')); }, 240000);
      function bad(e) { end(); clearTimeout(t); ko(e instanceof Error ? e : new Error((e && (e.message || e.name)) || 'Descarga fallida')); }
      function start(dir) {
        try {
          req = new tizen.DownloadRequest(url, dir, name, 'ALL', ua ? { 'User-Agent': ua } : {});
          id = tizen.download.start(req, {
            onprogress: function (id, got, total) { if (onProg) onProg(+got, +total); },
            onpaused: F.noop, oncanceled: function () { bad('Descarga cancelada'); },
            onfailed: function (id, e) { bad(e); },
            oncompleted: function (id, path) { end(); clearTimeout(t); readFile(path).then(ok, ko); }
          });
        } catch (e) { if (dirs.length) start(dirs.shift()); else bad(e); }
      }
      function readFile(path) {
        return new Promise(function (ok2, ko2) {
          tizen.filesystem.resolve(path, function (f) {
            function clean() { try { f.parent.deleteFile(f.fullPath, F.noop, F.noop); } catch (e) {} }
            f.openStream('r', function (s) {
              (function next() {
                try {
                  if (s.eof || s.position >= f.fileSize) { s.close(); clean(); return ok2(); }
                  var b = s.readBytes(Math.min(131072, f.fileSize - s.position));
                  if (!b || !b.length) { s.close(); clean(); return ok2(); }
                  Promise.resolve(onBytes(new Uint8Array(b))).then(F.yield).then(next).catch(function (e) { try { s.close(); } catch (x) {} clean(); ko2(e); });
                } catch (e) { clean(); ko2(e); }
              })();
            }, function (e) { clean(); ko2(new Error(e.message || 'No se pudo leer la descarga')); });
          }, function (e) { ko2(new Error(e.message || 'No se encontró la descarga')); }, 'rw');
        });
      }
      start(dirs.shift());
    });
  }

  function pickWay(url, ua) {
    var m = F.store.set().uaVia;
    return net.ensureUa(ua).then(function (applied) {
      var dl = !!(window.tizen && tizen.download);
      if (m === 'manager' && dl) return 'manager';
      if (m === 'auto' && dl && ua && (!applied || viaDl[origin(url)])) return 'manager';
      return 'web';
    });
  }
  /* who: un User-Agent o una lista. Si la lista va por WireGuard, la dirección pasa a ser la de su túnel, que ya lleva el User-Agent */
  function via(who, url, plain) {
    if (!who || typeof who !== 'object') return plain(url, who); var ua = F.src.ua(who); if (!F.wire.on(who.id)) return plain(url, ua);
    function go(ua) { return F.wire.data(who, url, ua).then(function (u) { return plain(u, null, true); }); }
    /* Hay proveedores que cuelgan o rechazan a un navegador, y la TV se presenta como tal. Si no se ha elegido otro User-Agent, se repite con el de la app en el móvil */
    var k = origin(url); if (ua) return go(ua); return go(asApp[k] ? APP : '').catch(function (e) {
      if (asApp[k] || !(e.cut || e.status === 403 || e.status === 404 || e.status === 406 || e.status >= 500)) throw e;
      return go(APP).then(function (r) { asApp[k] = true; return r; }, function (x) { throw x.wire || !x.status ? e : x; });
    });
  }
  /* Todo lo que se le pide a un proveedor queda en el registro */
  function heard(who, url, run, size) {
    var t0 = Date.now(); if (!who || typeof who !== 'object') return run();
    return run().then(function (r) { F.trail.asked(who, url, Date.now() - t0, size(r)); return r; }, function (e) { F.trail.asked(who, url, Date.now() - t0, 0, e); throw e; });
  }
  function canRetry(ua) { return ua && F.store.set().uaVia === 'auto' && window.tizen && tizen.download; }

  net.text = function (url, who, timeout, onProg) { return stay(function () { return heard(who, url, function () { return via(who, url, function (u, ua, wired) { return text(u, ua, timeout, onProg, wired); }); }, function (r) { return r.length; }); }); };
  function text(url, ua, timeout, onProg, wired) {
    function man() {
      var dec = new TextDecoder('utf-8'), out = [];
      return viaManager(url, ua, function (b) { out.push(dec.decode(b, { stream: true })); }, onProg).then(function () { viaDl[origin(url)] = true; return out.join(''); });
    }
    if (wired) return xhr(url, 'text', timeout, onProg);
    return pickWay(url, ua).then(function (w) {
      if (w === 'manager') return man();
      return xhr(url, 'text', timeout, onProg).catch(function (e) {
        if (!canRetry(ua) || e.status === -1) throw e;
        return man().catch(function () { throw e; });
      });
    });
  }
  /* Qué contesta el servidor a una dirección, sin descargarla: {code (0, nada), ms, type, by, to, text, why, down}. Nunca falla. down: es cosa del túnel */
  net.look = function (url, who, ms) {
    var t0 = Date.now(); function host(u) { return ((/^https?:\/\/(?:[^@\/]*@)?([^\/?#]+)/i.exec(u || '') || [])[1] || '').toLowerCase().replace(/:(80|443)$/, ''); }
    return via(who, url, function (u, ua) { return net.ensureUa(ua || net.webUa()).then(function () { return new Promise(function (ok) {
      if (off) return; var x = new XMLHttpRequest(), end = false, t, over = net.track(function () { end = true; clearTimeout(t); x.abort(); });          /* al salir ya no interesa la respuesta */
      function done(r) { if (end) return; end = true; over(); clearTimeout(t); r.ms = Date.now() - t0; ok(r); try { x.abort(); } catch (e) {} }
      function head(k) { try { return x.getResponseHeader(k) || ''; } catch (e) { return ''; } }
      function full() { var to = host(x.responseURL), s = ''; try { s = x.responseText.slice(0, 2000); } catch (e) {} done({ code: x.status, type: head('Content-Type').split(';')[0], by: head('Server').slice(0, 40), to: to && to !== host(u) && !/^127\./.test(to) ? to : '', text: page() ? s : '' }); }
      function page() { return x.status >= 300 || /^text\/html|json/.test(head('Content-Type')); }
      x.open('GET', u, true); x.timeout = ms || 8000; x.onreadystatechange = function () {
        if (end || x.readyState < 2) return; var w = F.wire.error(x); if (w) return done({ code: 0, why: w.message }); if (!x.status) return;
        if (!page() || x.readyState === 4) full(); else if (!t) t = setTimeout(full, 1500);         /* una página de error se espera un poco: dice por qué */
      };
      x.onerror = function () { done({ code: 0, why: 'conexión rechazada o cortada' }); }; x.ontimeout = function () { done({ code: 0, why: 'sin respuesta' }); }; x.send();
    }); }); }).catch(function (e) { return { code: 0, ms: Date.now() - t0, why: e.message, down: !!e.wire }; });
  };
  net.json = function (url, ua, timeout) {
    return net.text(url, ua, timeout).then(function (t) {
      try { return JSON.parse(t); } catch (e) {}
      var i = t.search(/[\[{]/);               /* paneles que anteponen avisos de PHP */
      if (i > 0) try { return JSON.parse(t.slice(i)); } catch (e) {}
      var er = new Error(t.trim() ? 'El servidor no devolvió datos válidos' : 'El servidor devolvió una respuesta vacía'); er.bad = true; throw er;
    });
  };

  /* Entrega el cuerpo por trozos, sin tener el fichero entero en memoria. */
  net.stream = function (url, who, onBytes, onProg) { var n = 0; return heard(who, url, function () { return via(who, url, function (u, ua, wired) { return stream(u, ua, function (b) { n += b.length; return onBytes(b); }, onProg, wired); }); }, function () { return n; }); };
  function stream(url, ua, onBytes, onProg, wired) {
    function man() { return viaManager(url, ua, onBytes, onProg).then(function () { viaDl[origin(url)] = true; }); }
    function whole() {
      return xhr(url, 'arraybuffer', 180000, onProg).then(function (buf) {
        var a = new Uint8Array(buf), p = 0;
        return (function next() {
          if (p >= a.length) return;
          var part = a.subarray(p, p += 262144);
          return Promise.resolve(onBytes(part)).then(F.yield).then(next);
        })();
      });
    }
    function web() {
      if (!window.fetch) return whole();
      var started = false, rd = null, quit, end = net.track(function () { quit(gone()); if (rd) rd.cancel(); else window.stop(); }), left = new Promise(function (x, ko) { quit = ko; });          /* sin cabeceras aún no hay otra forma de pararlo */
      function run() { return fetch(url).then(function (r) {
        if (!r.ok) { var bad = httpErr(r.status, url); bad.info = { code: r.status, ms: -1, type: (r.headers.get('content-type') || '').split(';')[0], by: (r.headers.get('server') || '').slice(0, 40), text: '' }; throw F.wire.error(r) || bad; }
        if (!r.body || !r.body.getReader) { started = false; throw new TypeError('sin flujo'); }
        rd = r.body.getReader(); if (off) { rd.cancel(); throw gone(); } var got = 0, total = +r.headers.get('content-length') || 0;
        return (function next() {
          var to, stall = new Promise(function (x, ko) { to = setTimeout(function () { started = true; try { rd.cancel(); } catch (e) {} ko(new Error('La descarga se quedó parada')); }, 45000); });
          return Promise.race([rd.read(), stall]).then(function (c) {
            clearTimeout(to);
            if (c.done) return;
            started = true; got += c.value.length;
            if (onProg) onProg(got, total);
            return Promise.resolve(onBytes(c.value)).then(next);
          });
        })();
      }); }
      if (off) { end(); return Promise.reject(gone()); }
      return Promise.race([run(), left]).then(function () { end(); }, function (e) {
        end(); if (e.status || e.wire || started) throw e;
        return whole();
      });
    }
    if (wired) return web();
    return pickWay(url, ua).then(function (w) {
      if (w === 'manager') return man();
      return web().catch(function (e) {
        if (!canRetry(ua) || e.status === undefined) throw e;
        return man().catch(function () { throw e; });
      });
    });
  }
})(window.F);
