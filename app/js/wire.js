/* VINIPTV · WireGuard de cada lista. Con él, todo lo de la lista (descarga, guía, logos y reproducción) va por su túnel, y lo demás, no.
   El túnel vive en el servicio de la TV (service/wg.js): aquí se guarda el archivo, se abre cuando hace falta y se cambian las direcciones.
   Si falla, falla la conexión: nunca se sale por la normal. El archivo lleva una clave privada: no se registra ni se enseña.
   Mismo formato y mismos textos que data/Tunnel.kt en Android. */
(function (F) {
  'use strict';
  var wire = F.wire = {}, kept = null, live = {}, port = 0, clock = 0, OUT = /(^|\.)(espncdn\.com|wikimedia\.org|tmdb\.org)$/i;
  var FAIL = 'No se pudo abrir WireGuard en esta TV';

  /* ---- El archivo (.conf de wg-quick) ---- */
  function no(t) { var e = new Error(t); e.wire = true; throw e; }
  function parts(v) { return String(v || '').split(',').map(function (x) { return x.trim(); }).filter(Boolean); }
  function key(v) { return /^[A-Za-z0-9+\/]{42}[AEIMQUYcgkosw048]=$/.test(v || ''); }
  wire.read = function (text) {
    var at = '', me = {}, them = [], MANY = { address: 1, dns: 1, allowedips: 1 }, addr, peers;
    String(text || '').replace(/^\ufeff/, '').split(/\r?\n/).forEach(function (l) {
      l = l.split('#')[0].trim(); if (!l || l.charAt(0) === ';') return; if (l.charAt(0) === '[') { at = l.replace(/^[\[\] ]+|[\[\] ]+$/g, '').toLowerCase(); if (at === 'peer') them.push({}); return; }
      var i = l.indexOf('='), k = l.slice(0, Math.max(i, 0)).trim().toLowerCase(), v = l.slice(i + 1).trim(), m = at === 'interface' ? me : at === 'peer' ? them[them.length - 1] : null; if (!k || !m) return; m[k] = MANY[k] && m[k] !== undefined ? m[k] + ',' + v : v;
    });
    if (me.privatekey === undefined) no('Este archivo no es de WireGuard'); if (!key(me.privatekey)) no('El archivo tiene una clave que no es válida');
    addr = parts(me.address); if (!addr.length) no('Al archivo le falta la dirección (Address)');
    peers = them.filter(function (p) { return p.endpoint; }).map(function (p) {
      var end = p.endpoint, m = /^(?:\[([^\]]*)\]|([^:]*)):(\d+)$/.exec(end), host = m ? m[1] || m[2] : '', al = parts(p.allowedips), alive = +p.persistentkeepalive;
      if (!key(p.publickey) || p.presharedkey && !key(p.presharedkey)) no('El archivo tiene una clave que no es válida'); if (!host || /[\s\/]/.test(host) || !(+m[3] > 0 && +m[3] < 65536)) no('El servidor del archivo (Endpoint) no es válido'); if (!al.length) no('Al archivo le faltan las direcciones permitidas (AllowedIPs)');
      return { key: p.publickey, shared: p.presharedkey || '', host: host, port: +m[3], allowed: al, alive: alive >= 1 && alive <= 60 ? Math.floor(alive) : 25 };
    });
    if (!peers.length) no('Al archivo le falta el servidor (Endpoint)');
    return { key: me.privatekey, addresses: addr, dns: parts(me.dns).filter(function (d) { return d.indexOf(':') >= 0 || /^\d{1,3}(\.\d{1,3}){3}$/.test(d); }), mtu: parseInt(me.mtu, 10) || 0, peers: peers };
  };
  wire.make = function (name, text) { wire.read(text); return { n: (String(name || '').trim().replace(/(\.conf)?(\.txt)?$/i, '') || 'WireGuard').slice(0, 60), t: String(text).trim(), on: true }; };
  wire.server = function (w) { try { return wire.read(w.t).peers[0].host; } catch (e) { return ''; } };

  /* ---- Cuál tiene cada lista. own: los de esta TV; house: los de la cuenta, que llegan a todos los dispositivos. Manda el de esta TV ---- */
  function K() { if (!kept) { try { kept = JSON.parse(localStorage.getItem('faro.tuneles')); } catch (e) {} kept = kept || {}; kept.own = kept.own || {}; kept.house = kept.house || {}; } return kept; }
  function keep(house) { try { localStorage.setItem('faro.tuneles', JSON.stringify(K())); } catch (e) { F.log('Guardar WireGuard', e); } sweep(); if (house) F.emit('dirty'); }
  wire.house = function (id) { return K().house[id] || null; };
  wire.of = function (id) { return id && (K().own[id] || K().house[id]) || null; };
  wire.on = function (id) { var w = wire.of(id); return !!w && w.on; };
  wire.everywhere = function (id) { return !K().own[id] && !!K().house[id]; };
  function set(m, id, w) { if (w) m[id] = w; else delete m[id]; }
  /* Lo cambia donde esté: en la cuenta o solo aquí. Uno nuevo va a la cuenta, si la hay */
  wire.put = function (id, w) { var h = wire.everywhere(id) || !wire.of(id) && F.sync.on(); if (wire.of(id) === w) return; set(h ? K().house : K().own, id, w); keep(h); };
  wire.share = function (id, yes) { var w = wire.of(id); if (!w || yes === wire.everywhere(id)) return; if (yes) { delete K().own[id]; K().house[id] = w; } else { K().own[id] = w; delete K().house[id]; } keep(true); };
  /* Llega de la cuenta; nulo si se ha quitado. Devuelve si la lista cambia de camino */
  wire.take = function (id, v) {
    function now() { var w = wire.of(id); return w && w.on ? w.t : ''; } var was = now(), w = null; if (v) { try { w = wire.make(v.n, v.t); } catch (e) { F.log('WireGuard de la cuenta', e); return false; } w.on = !v.off; }
    if (w && K().own[id] && K().own[id].t === w.t) delete K().own[id]; set(K().house, id, w); keep(false); return now() !== was;
  };
  /* Al iniciar sesión, lo de esta TV sube, salvo que la cuenta ya tenga otro para esa lista. Al salir, lo que había sigue, pero ya es solo de esta TV */
  wire.join = function () { var k = K(); Object.keys(k.own).forEach(function (i) { if (!k.house[i]) { k.house[i] = k.own[i]; delete k.own[i]; } }); keep(true); };
  wire.leave = function () { var k = K(); Object.keys(k.house).forEach(function (i) { if (!k.own[i]) k.own[i] = k.house[i]; }); k.house = {}; keep(false); };
  wire.rename = function (a, b) { [K().own, K().house].forEach(function (m) { if (m[a]) { m[b] = m[a]; delete m[a]; } }); keep(false); };
  wire.drop = function (id) { delete K().own[id]; delete K().house[id]; keep(false); };

  /* ---- El túnel ---- */
  function used() { var m = {}; [K().house, K().own].forEach(function (o) { Object.keys(o).forEach(function (i) { var w = wire.of(i); if (w.on) m[w.t] = 1; }); }); return m; }
  function sweep() { var u = used(), n = 0; Object.keys(live).forEach(function (t) { if (!u[t] && !live[t].test) { delete live[t]; n++; } }); if (n) ping().catch(F.noop); }
  function ask(path, data, ms) { return F.service.call(port, path, data, ms); }
  function ids() { return Object.keys(live).map(function (t) { return live[t].id; }).filter(Boolean); }
  /* El servicio se apaga solo si la app deja de decirle que sigue aquí */
  function ping() { return ask('/tv/wire/ping', { ids: ids() }, 3000).then(function (r) { var now = Date.now(); Object.keys(live).forEach(function (t) { var x = live[t]; if (x.id && r.ids.indexOf(x.id) >= 0) x.at = now; else if (x.id) x.at = 0; }); return r; }); }
  function tick() { clearInterval(clock); clock = setInterval(function () { if (!document.hidden && ids().length) ping().catch(F.noop); }, 10000); }
  function start(t) {
    return F.service.connect(function () { return true; }).then(function (p) { port = p; return ask('/tv/wire/open', wire.read(t), 6000); }).then(function (r) { if (!r.id) { var e = new Error(r.msg || FAIL); e.wire = true; throw e; } var x = live[t] = live[t] || {}; x.id = r.id; x.head = 'http://127.0.0.1:' + r.port + '/' + r.key + '/' + r.id + '/'; x.at = Date.now(); tick(); return x; })
      .catch(function (e) { F.log('WireGuard', e.message); if (e.wire) throw e; var x = new Error(FAIL); x.wire = true; throw x; });
  }
  function ready(t) {
    var x = live[t] = live[t] || {}; if (x.id && Date.now() - x.at < 15000) return Promise.resolve(x); if (x.p) return x.p;
    x.p = (x.id ? ping().then(function () { return live[t] && live[t].at ? live[t] : start(t); }, function () { return start(t); }) : start(t)); function end() { delete x.p; } x.p.then(end, end); return x.p;
  }
  function b64(s) { return btoa(unescape(encodeURIComponent(s || ''))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
  function link(x, u, mode, ua) { var m = /^(https?):\/\/([^\/?#]+)([^#]*)/i.exec(u); return m ? x.head + mode + '/' + b64(ua) + '/' + m[1].toLowerCase() + '/' + m[2].replace(/^[^@]*@/, '') + (m[3].charAt(0) === '/' ? m[3] : '/' + m[3]) : ''; }
  function go(pl, u, mode, ua) {
    var w = pl && wire.of(pl.id); if (!w || !w.on) return Promise.resolve(u); if (!/^https?:\/\//i.test(u)) { var e = new Error('Este tipo de enlace no puede ir por WireGuard'); e.wire = true; return Promise.reject(e); }
    return ready(w.t).then(function (x) { return link(x, u, mode, ua || F.net.deviceUa); });
  }
  /* La dirección que hay que pedir en lugar de esta: datos, o vídeo */
  wire.data = function (pl, u, ua) { return go(pl, u, 'd', ua); };
  wire.play = function (pl, u, ua) { return go(pl, u, 'p', ua); };
  /* Un logo o una carátula: por el túnel de la lista a la que pertenece el servidor y, si no, por el de la lista abierta. cb('') si no se puede */
  wire.img = function (u, cb) {
    var h = (/^https?:\/\/(?:[^@\/]*@)?([^\/:?#]+)/i.exec(u) || [])[1], l, mine; if (!h || OUT.test(h)) return cb(u); l = F.store.set().playlists;
    if (!l.some(function (p) { return wire.on(p.id); })) return cb(u);
    mine = l.filter(function (p) { return wire.on(p.id) && [p.server, p.url].concat(String(p.alt || '').split(', ')).some(function (s) { return (/^https?:\/\/([^\/:?#]+)/i.exec(s || '') || [])[1] === h; }); })[0] || F.src.pl;
    if (!mine || !wire.on(mine.id)) return cb(u); wire.data(mine, u, F.src.ua(mine)).then(cb, function () { cb(''); });
  };
  /* Lo que ha contestado el servicio en lugar del servidor */
  wire.error = function (x) { var t = ''; try { t = decodeURIComponent(x.getResponseHeader ? x.getResponseHeader('X-Wire') || '' : x.headers.get('X-Wire') || ''); } catch (e) {} if (!t) return null; var e = new Error(t); e.wire = true; e.status = 0; try { e.cut = !!(x.getResponseHeader ? x.getResponseHeader('X-Wire-Cut') : x.headers.get('X-Wire-Cut')); } catch (y) {} return e; };
  /* Por qué no se ha podido reproducir, si ha sido cosa del túnel */
  wire.why = function (pl) { var w = pl && wire.of(pl.id), x = w && w.on && live[w.t]; if (!x || !x.id) return Promise.resolve(''); return ask('/tv/wire/ping', { ids: ids(), why: x.id }, 2500).then(function (r) { return r.why || ''; }, function () { return ''; }); };
  /* Cómo está el túnel ahora, para el registro: {up, rx, tx, err} */
  wire.see = function (pl) { var w = wire.of(pl.id), x = w && w.on && live[w.t]; if (!x || !x.id) return Promise.resolve(null); return ask('/tv/wire/ping', { ids: ids(), see: x.id }, 2500).then(function (r) { return r.see || null; }, function () { return null; }); };
  /* Abre el túnel y llega hasta el servidor de la lista. Devuelve los milisegundos que tarda */
  wire.test = function (w, pl) {
    var m = /^(https?):\/\/(?:[^@\/]*@)?([^\/:?#]+)(?::(\d+))?/i.exec(pl.type === 'm3u' ? pl.url : pl.server); if (!m) return Promise.reject(new Error('La dirección de la lista no es válida')); var had = !!live[w.t];
    function end() { if (live[w.t]) delete live[w.t].test; if (!had) sweep(); } if (!live[w.t]) live[w.t] = {}; live[w.t].test = true;
    return ready(w.t).then(function (x) { return ask('/tv/wire/check', { id: x.id, host: m[2], port: +m[3] || (/s$/i.test(m[1]) ? 443 : 80) }, 25000); }).then(function (r) { end(); if (r.ok) return r.ms; var e = new Error(r.msg || 'No se pudo comprobar'); e.wire = true; throw e; }, function (e) { end(); if (e.wire) throw e; throw new Error('No se pudo comprobar'); });
  };
  /* Se sale de la app: el servicio corta en el acto lo que pase por los túneles. No depende de que la app siga viva para mandarlo */
  wire.cut = function () { if (!port || !ids().length) return; var u = 'http://127.0.0.1:' + port + '/tv/wire/cut'; try { if (navigator.sendBeacon && navigator.sendBeacon(u, '{}')) return; } catch (e) {} ask('/tv/wire/cut', {}, 2000).catch(F.noop); };
  document.addEventListener('visibilitychange', function () { if (!document.hidden) Object.keys(live).forEach(function (t) { if (live[t].at) live[t].at = 1; }); });
})(window.F);
