/* VINIPTV · utilidades. Todo el código es ES5: Tizen 3.0 lleva Chromium 47. */
window.F = window.F || {};
(function (F) {
  'use strict';
  F.VERSION = '2.20.2';

  F.el = function (tag, cls, text) {
    var e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text !== undefined && text !== null) e.textContent = text;
    return e;
  };
  F.add = function (parent) {
    for (var i = 1; i < arguments.length; i++) if (arguments[i]) parent.appendChild(arguments[i]);
    return parent;
  };
  F.clear = function (e) { while (e.firstChild) e.removeChild(e.firstChild); return e; };
  F.toggle = function (e, cls, on) { var l = e.classList; if (l.contains(cls) === !!on) return; if (on) l.add(cls); else l.remove(cls); };
  /* Se escribe solo si cambia: en las TV antiguas, repetir el mismo valor también obliga a recalcular la pantalla */
  F.show = function (e, on) { var v = on ? '' : 'none'; if (e.style.display !== v) e.style.display = v; };
  F.put = function (e, t) { t = t === undefined || t === null ? '' : String(t); if (e.textContent === t) return false; e.textContent = t; return true; };
  F.css = function (e, k, v) { if (e.style[k] !== v) e.style[k] = v; };
  F.clamp = function (v, a, b) { return v < a ? a : v > b ? b : v; };
  F.p2 = function (n) { return (n < 10 ? '0' : '') + n; };

  F.time = function (ms) {
    var d = new Date(ms), h = d.getHours(), m = F.p2(d.getMinutes());
    if (F.store.set().h12) return (h % 12 || 12) + ':' + m + (h < 12 ? ' a. m.' : ' p. m.');
    return F.p2(h) + ':' + m;
  };
  var DAYS = ['domingo', 'lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado'];
  F.dayName = function (ms) {
    var a = new Date(ms), b = new Date();
    a = new Date(a.getFullYear(), a.getMonth(), a.getDate()); b = new Date(b.getFullYear(), b.getMonth(), b.getDate());
    var d = Math.round((a - b) / 864e5);
    if (d === 0) return 'Hoy';
    if (d === 1) return 'Mañana';
    if (d === -1) return 'Ayer';
    var n = DAYS[a.getDay()];
    return n.charAt(0).toUpperCase() + n.slice(1) + ' ' + a.getDate();
  };
  F.date = function (ms) { var d = new Date(ms); return F.p2(d.getDate()) + '/' + F.p2(d.getMonth() + 1) + '/' + d.getFullYear(); };
  F.clock = function (ms) {
    var s = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60;
    return (h ? h + ':' + F.p2(m) : m) + ':' + F.p2(s % 60);
  };
  F.mins = function (ms) { var m = Math.round(ms / 6e4), h = Math.floor(m / 60); return h ? h + ' h' + (m % 60 ? ' ' + m % 60 + ' min' : '') : m + ' min'; };
  F.rate = function (r) { return 'Valoración ' + (+r).toFixed(1).replace('.', ','); };
  F.num = function (n) { return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, '.'); };

  F.norm = function (s) {
    s = String(s || '').toLowerCase(); if (/^[\x00-\x7f]*$/.test(s)) return s;          /* casi todos los nombres: sin acentos no hay nada que quitar */
    if (s.normalize) s = s.normalize('NFD').replace(/[\u0300-\u036f]/g, '');
    return s;
  };
  /* Sin siglas del país ni calidad */
  var QUAL = /\b(full ?hd|ultra ?hd|fhd|uhd|hd|sd|4k|8k|hevc|h\.?26[45]|hdr|raw|hq|lq|backup|1080[pi]?|720p?|[56]0 ?fps)\b/g;
  F.bare = function (s) { return F.norm(s).replace(/^\s*[a-z]{2,3}\s*[:|\-]\s*/, '').replace(QUAL, ''); };
  /* Clave para casar nombres de canal entre la lista y el XMLTV. */
  F.chanKey = function (s) {
    return F.bare(s).replace(/[^a-z0-9\u0400-\u04ff\u0600-\u06ff+]/g, '');
  };
  /* ¿Es el mismo canal en otra calidad o en otra lista? «ES: La 1 FHD» y «La 1 HD» sí; «ES: Discovery» y «UK: Discovery» no. */
  function land(s) { var m = /^\s*([a-z]{2,3})\s*[:|\-]\s*/.exec(F.norm(s)); return m ? m[1] : ''; }
  F.sameChan = function (a) { var k = F.chanKey(a), c = land(a); return function (b) { if (k.length < 2 || F.chanKey(b) !== k) return false; var d = land(b); return !c || !d || c === d; }; };
  F.quality_ = function (n) { n = F.norm(n); return /\b(4k|uhd|ultra ?hd|8k)\b/.test(n) ? 4 : /\b(fhd|full ?hd|1080[pi]?)\b/.test(n) ? 3 : /\b(sd|lq)\b/.test(n) ? 1 : 2; };
  F.initials = function (n) {
    var w = String(n || '').replace(/^[A-Za-z]{2,3}\s*[:|]\s*/, '').replace(/[^\w\u00c0-\u024f ]/g, ' ').trim().split(/\s+/);
    return ((w[0] || '?').charAt(0) + (w[1] ? w[1].charAt(0) : '')).toUpperCase();
  };
  F.b64 = function (s) {
    if (!s) return '';
    try { return decodeURIComponent(escape(atob(String(s).replace(/\s/g, '')))); } catch (e) { return String(s); }
  };
  var ENT = { amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", nbsp: ' ' };
  F.unent = function (s) {
    if (s.indexOf('<![CDATA[') >= 0) s = s.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1');
    if (s.indexOf('&') < 0) return s;
    return s.replace(/&(#x[0-9a-f]+|#\d+|\w+);/gi, function (m, e) {
      if (e.charAt(0) === '#') {
        var c = e.charAt(1).toLowerCase() === 'x' ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10);
        return c > 0 && c < 0x10000 ? String.fromCharCode(c) : c < 0x110000 ? String.fromCharCode(0xd800 + ((c - 0x10000) >> 10), 0xdc00 + ((c - 0x10000) & 1023)) : '';
      }
      return ENT[e] !== undefined ? ENT[e] : m;
    });
  };
  F.debounce = function (fn, ms) {
    var t = 0;
    var d = function () { var a = arguments; clearTimeout(t); t = setTimeout(function () { fn.apply(null, a); }, ms); };
    d.cancel = function () { clearTimeout(t); };
    return d;
  };
  /* Cede el hilo para que la TV pueda pintar y leer el mando. */
  F.yield = function () { return new Promise(function (ok) { setTimeout(ok, 0); }); };
  F.noop = function () {};

  /* Bus de eventos mínimo. */
  var subs = {};
  F.on = function (ev, fn) { (subs[ev] = subs[ev] || []).push(fn); };
  F.emit = function (ev, a) { (subs[ev] || []).forEach(function (fn) { try { fn(a); } catch (e) { F.log('evento ' + ev, e); } }); };

  /* Registro. Se guarda también lo que falte por enviar: así llega lo apuntado justo al cerrar o sin conexión. open: la vez anterior no se cerró desde la app */
  var lines = [], count = 0, LOG = 600, KEEP = 300, told = 0, open = false, saving = 0;
  try {
    var old = JSON.parse(localStorage.getItem('faro.registro') || 'null');
    if (old) { lines = old.l.map(function (x) { return { n: x[0], t: x[1], s: x[2], soft: x[3] }; }); told = +old.told || 0; F.crashed = !!old.open; count = Math.max(told, lines.length ? lines[lines.length - 1].n : 0); }
  } catch (e) { lines = []; }
  F.logSave = function (on) {
    if (on !== undefined) open = on; clearTimeout(saving); saving = 0;
    try { localStorage.setItem('faro.registro', JSON.stringify({ told: told, open: open, l: lines.slice(-KEEP).map(function (x) { return [x.n, x.t, x.s, x.soft]; }) })); } catch (e) {}
  };
  F.log = function (what, e) { put(what, e); };
  /* Contexto, no un fallo: qué se abre, por dónde y cuándo. Se envía igual, pero sin prisa */
  F.note = function (what) { put(what, null, 1); };
  /* Nunca se guardan credenciales ni títulos: de una dirección quedan el servidor y qué tipo de archivo es. Mismas cuentas que Log.clean */
  var OPEN = /^(live|movie|series|timeshift|hls|play)$/i, FILE = /^(index|playlist|master|mono|video|get|player_api|panel_api|xmltv|portal|epg)\.\w{2,5}$/i;
  F.clean = function (s) {
    return s.replace(/(username|password|api_key|apikey|token)=[^&\s]*/gi, '$1=…').replace(/http:\/\/127\.0\.0\.1:\d+\/\S*/g, 'WireGuard').replace(/(https?:\/\/)(?:[^\/\s@?#]*@)?([^\/\s?#]+)([^\s?#]*)(\?\S*)?/gi, function (m, a, host, path, q) {
      var l = path.split('/'); return a + host + l.map(function (x, i) {
        var last = i === l.length - 1, ext = /\.\w{2,5}$/.exec(x); if (!x || i === 1 && OPEN.test(x) || FILE.test(x) || last && /^\d{1,9}(\.\w{2,5})?$/.test(x) && (ext || l.length > 3)) return x; return '…' + (last && ext ? ext[0] : '');
      }).join('/') + (q ? '?…' : '');
    });
  };
  function put(what, e, soft) {
    var m = e ? (e.name && e.name !== 'Error' ? e.name + ': ' : '') + (e.message || e) : '', s = F.clean(what + (m ? ' — ' + m : '')).slice(0, 590);
    lines.push({ n: ++count, t: Date.now(), s: s, soft: soft });
    if (lines.length > LOG) lines.shift();
    if (window.console) console.log('[viniptv] ' + s);
    if (!saving) saving = setTimeout(F.logSave, 4000);
    if (F.logged) F.logged();
  }
  F.logLines = function () { return lines.map(function (x) { return F.time(x.t) + '  ' + x.s; }); };
  /* Lo apuntado después de la línea [n]: es lo que falta por enviar a la cuenta (sync.js) */
  F.logAfter = function (n) { return lines.filter(function (x) { return x.n > n; }); };
  F.logTold = function (n) { if (n !== undefined && n !== told) { told = n; if (!saving) saving = setTimeout(F.logSave, 4000); } return told; };
  F.logLast = function () { return count; };
})(window.F);
