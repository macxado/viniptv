/* VINIPTV · guía de programación.
   Programa = [inicio ms, fin ms, título, descripción]. Dos orígenes:
   - 'api': Xtream, se pide canal a canal (ligero para TVs antiguas).
   - 'xmltv': fichero completo, leído por flujo (admite .gz). */
(function (F) {
  'use strict';
  var epg = F.epg = {}, pl = null, map = {}, alias = {}, asked = {}, queue = [], wish = [], busy = 0, gen = 0;
  epg.state = { busy: false, t: 0, n: 0, err: '' };
  var changed = F.debounce(function () { F.emit('epg'); }, 120);

  function mode() { return pl && pl.type === 'xtream' && F.store.set().epgSource === 'api' && !pl.epgUrl ? 'api' : 'xmltv'; }
  epg.mode = mode;

  epg.reset = function (p) {
    gen++; pl = p; map = {}; alias = {}; asked = {}; queue = []; wish = []; epg.state = { busy: false, t: 0, n: 0, err: '' }; F.spare.clear(); [4000, F.spare.WAIT + 500].forEach(function (ms) { setTimeout(function () { if (g === gen) fill(); }, ms); });
    var g = gen; if (mode() === 'api') return;
    F.store.get(p.id + ':epg').then(function (d) {
      if (g !== gen) return;
      if (d && d.days === F.store.set().epgDays && d.src === srcKey()) { map = d.map; alias = d.alias; epg.state.t = d.t; epg.state.n = d.n; changed(); }
      if (!d || d.src !== srcKey() || d.days !== F.store.set().epgDays || F.src.old(F.store.set().epgHours, d.t, true)) { tried = Date.now(); setTimeout(function () { if (g === gen) epg.load(); }, epg.state.t ? 30000 : 1500); }          /* con algo que enseñar, la nueva no tiene prisa */
    });
  };
  var tried = 0;
  function fill() { if (pl) F.spare.load(pl).then(function (news) { if (news) changed(); }); }
  epg.auto = function () { fill(); if (!pl || mode() === 'api' || epg.state.busy || Date.now() - tried < 18e5 || !F.src.old(F.store.set().epgHours, epg.state.t)) return; tried = Date.now(); epg.load(); };
  function urls(b) {
    if (pl.epgUrl) return pl.epgUrl.split(',').map(function (s) { return s.trim(); }).filter(Boolean);
    if (pl.type === 'xtream') return [(b || pl.server) + '/xmltv.php?username=' + encodeURIComponent(pl.user) + '&password=' + encodeURIComponent(pl.pass)];
    return (F.src.data && F.src.data.epg) || [];
  }
  function srcKey() { return urls().join(','); }
  function tidy(s) { return s.replace(/^[\s|\-\u2022]+|[\s|]+$/g, ''); }
  function off() { return F.store.set().epgOffset * 36e5; }

  /* Programación del canal; pide los datos si aún no están. Donde no llega la de la lista sigue la de reserva (spare.js). */
  epg.of = function (ch) {
    if (!pl || !ch) return null;
    if (mode() === 'api' && ch.i) {
      var a = asked[ch.k];
      if (!a || (a.t && Date.now() - a.t > (F.store.set().epgHours === 1 ? 1 : 2) * 36e5)) { asked[ch.k] = { t: 0 }; queue.push(ch); if (queue.length > 24) { var drop = queue.shift(); delete asked[drop.k]; } pump(); }
    }
    return epg.peek(ch);
  };
  /* Lo que ya se sabe, sin pedir nada */
  epg.peek = function (ch) { return pl ? F.spare.fill(ch, own(ch)) : null; };
  /* Con la guía completa, casar el nombre cuesta: se hace una vez por canal */
  var met = {}, metOf = null;
  function own(ch) {
    var e, l; if (mode() === 'api') return map[ch.k] || null; if (metOf !== map) { met = {}; metOf = map; } l = met[ch.k]; if (l !== undefined) return l;
    e = ch.e && ch.e.toLowerCase(); return (met[ch.k] = (e && map[e]) || map[alias[F.chanKey(ch.n)]] || null);
  }
  /* Canales que hacen falta sin estar a la vista: van detrás de los que se están mirando */
  epg.want = function (l) { wish = mode() !== 'api' ? [] : l.filter(function (c) { var a = asked[c.k]; return c.i && (!a || a.t && Date.now() - a.t > 2 * 36e5); }); pump(); };
  epg.wanting = function () { return wish.length > 0; };
  epg.loading = function (ch) { return mode() === 'api' ? !!(asked[ch.k] && !asked[ch.k].t) : epg.state.busy && !epg.state.t; };
  epg.at = function (ch, ms) {
    var l = epg.of(ch), i;
    if (l) for (i = 0; i < l.length; i++) if (l[i][0] <= ms && l[i][1] > ms) return l[i];
    return null;
  };
  epg.next = function (ch, ms) {
    var l = epg.of(ch), i;
    if (l) for (i = 0; i < l.length; i++) if (l[i][0] > ms) return l[i];
    return null;
  };

  function pump() {
    while (busy < 3 && queue.length) one(queue.pop());
    while (busy < 2 && wish.length) { var c = wish.shift(); if (asked[c.k] && !asked[c.k].t) continue; asked[c.k] = { t: 0 }; one(c); }
  }
  function one(ch) {
    var g = gen; busy++;
    F.src.api(pl, 'get_short_epg', '&stream_id=' + ch.i + '&limit=' + (F.store.set().epgDays > 1 ? 60 : 24)).then(function (r) {
      if (g === gen) { var l = conv(r); map[ch.k] = l.length ? l : undefined; }
    }).catch(function (e) { if (g === gen && !epg.state.err) { epg.state.err = e.message; F.log('Guía por canal', e); } }).then(function () {
      busy--; if (g === gen) { asked[ch.k] = { t: Date.now() }; changed(); } pump();
    });
  }
  function conv(r) {
    var o = off();
    return F.src.arr(r && r.epg_listings).map(function (p) {
      return [+p.start_timestamp * 1000 + o, +(p.stop_timestamp || p.end_timestamp) * 1000 + o, tidy(F.b64(p.title)) || 'Sin título', tidy(F.b64(p.description))];
    }).filter(function (p) { return p[0] && p[1] > p[0]; }).sort(function (a, b) { return a[0] - b[0]; });
  }
  /* Programación completa con días pasados, para el archivo. */
  var full = null;
  epg.full = function (ch) {
    var p = pl.type === 'xtream' && ch.i ? F.src.api(pl, 'get_simple_data_table', '&stream_id=' + ch.i).then(conv).then(function (l) { return l.length ? l : epg.of(ch) || []; }, function (e) { F.log('Guía de días anteriores', e); return epg.of(ch) || []; }) : Promise.resolve(epg.of(ch) || []);
    return p.then(function (l) { full = { k: ch.k, l: l }; return l; });
  };
  epg.pastOf = function (ch) { return full && full.k === ch.k ? full.l : epg.of(ch) || []; };

  /* Los títulos se repiten mucho: cada uno se pasa a minúsculas y sin acentos una sola vez mientras se busca */
  var plain = null;
  epg.search = function (q, max) {
    var out = [], now = Date.now(), to = now + 864e5, chs = F.src.live || [], i, j, l, t, n; if (!plain) plain = new Map();
    for (i = 0; i < chs.length && out.length < max; i++) {
      l = epg.peek(chs[i]);
      if (l) for (j = 0; j < l.length && l[j][0] < to; j++) if (l[j][1] > now) { t = l[j][2]; n = plain.get(t); if (n === undefined) plain.set(t, n = F.norm(t)); if (n.indexOf(q) >= 0) { out.push({ ch: chs[i], p: l[j] }); break; } }
    }
    return out;
  };
  epg.searched = function () { plain = null; };

  /* ---- XMLTV ---- */
  function stamp(s) {
    var m = /^(\d{4})(\d\d)(\d\d)(\d\d)(\d\d)(\d\d)?\s*([+\-]\d{4}|Z)?/.exec(s);
    if (!m) return 0;
    var z = m[7] && m[7] !== 'Z' ? (m[7].charAt(0) === '-' ? -1 : 1) * (+m[7].slice(1, 3) * 60 + +m[7].slice(3, 5)) : 0;
    return Date.UTC(+m[1], m[2] - 1, +m[3], +m[4], +m[5], +(m[6] || 0)) - z * 6e4;
  }
  function tag(x, t) {
    var a = x.indexOf('<' + t); if (a < 0) return '';
    a = x.indexOf('>', a) + 1; var b = x.indexOf('</' + t, a);
    return b < 0 ? '' : F.unent(x.slice(a, b)).trim();
  }
  function attr(x, n) { var a = x.indexOf(n + '="'), q = '"'; if (a < 0) { a = x.indexOf(n + "='"); q = "'"; } if (a < 0) return ''; a += n.length + 2; return x.slice(a, x.indexOf(q, a)); }

  /* only: en vez de canales, las claves que interesan ({keys, key}). Sus textos se copian: un trozo de texto retiene en memoria la parte del archivo de la que sale */
  epg.Parser = function (chans, days, only) {
    var want = {}, names = {}, now = Date.now(), i, c, lo, self = this, key = only ? only.key : F.chanKey;
    for (i = 0; i < chans.length; i++) {
      c = chans[i];
      /* Días pasados, solo en los canales con archivo: en los demás ocuparían memoria sin servir de nada */
      lo = now - (c.a ? Math.min(c.a, 7) * 864e5 : 3 * 36e5);
      if (c.e) keep(want, c.e.toLowerCase(), lo);
      keep(names, F.chanKey(c.n), lo);
    }
    if (only) only.keys.forEach(function (k) { keep(names, k, now - 3 * 36e5); });
    function keep(o, k, t) { if (!o[k] || t < o[k]) o[k] = t; }
    var hi = Date.now() + days * 864e5 + 6 * 36e5, o = only ? 0 : off(), dec = new TextDecoder('utf-8'), buf = '', inf = null, first = true;
    this.map = {}; this.alias = {}; this.n = 0; this.err = null;

    function scan(t) {
      buf += t;
      var re = /<(programme|channel)\s/g, m, e, x, id, pos = 0, t0 = Date.now();
      function run() {
        while (true) {
          re.lastIndex = pos; m = re.exec(buf);
          if (!m) { buf = buf.slice(Math.max(pos, buf.length - 12)); return; }
          var close = m[1] === 'programme' ? '</programme>' : '</channel>';
          e = buf.indexOf(close, m.index);
          if (e < 0) { buf = buf.slice(m.index); if (buf.length > 4e6) buf = ''; return; }
          pos = e + close.length;
          if (m[1] === 'programme') {
            var gt = buf.indexOf('>', m.index), head = buf.slice(m.index, gt + 1);
            id = F.unent(attr(head, 'channel')).toLowerCase();
            if (want[id] && self.n < 150000) {
              var s = stamp(attr(head, 'start')) + o, f = stamp(attr(head, 'stop')) + o;
              if (s < hi && (f || s + 36e5) > want[id]) {
                x = buf.slice(gt + 1, e);
                x = [s, f > s ? f : 0, tidy(tag(x, 'title')) || 'Sin título', tidy(tag(x, 'desc')).slice(0, 260)]; (self.map[id] = self.map[id] || []).push(only ? JSON.parse(JSON.stringify(x)) : x);
                self.n++;
              }
            }
          } else {
            x = buf.slice(m.index, e); id = F.unent(attr(x, 'id')).toLowerCase();
            var re2 = /<display-name[^>]*>([\s\S]*?)<\/display-name>/g, d, k;
            while ((d = re2.exec(x))) { k = key(F.unent(d[1])); if (k && names[k]) { keep(want, id, names[k]); if (!self.alias[k]) self.alias[k] = id; } }
          }
          if (Date.now() - t0 > 30) { return F.yield().then(function () { t0 = Date.now(); return run(); }); }
        }
      }
      return run();
    }
    this.bytes = function (b) {
      if (first) {
        first = false;
        if (b[0] === 0x1f && b[1] === 0x8b) {
          inf = new pako.Inflate({ chunkSize: 65536 }); inf.q = [];
          inf.onData = function (c) { inf.q.push(c); };
        }
      }
      if (!inf) return scan(dec.decode(b, { stream: true }));
      if (inf.ended) return;
      /* trozos pequeños: la descompresión multiplica por 10 el tamaño */
      var p = 0;
      return (function next() {
        if (inf.q.length) return Promise.resolve(scan(dec.decode(inf.q.shift(), { stream: true }))).then(next);
        if (p >= b.length || inf.ended) return;
        inf.push(b.subarray(p, p += 16384), false);
        if (inf.err) throw new Error('El fichero .gz de la guía está dañado');
        return Promise.resolve().then(next);
      })();
    };
    this.end = function () {
      Object.keys(self.map).forEach(function (k) {
        var l = self.map[k].sort(function (a, b) { return a[0] - b[0]; }), out = [], i;
        for (i = 0; i < l.length; i++) {
          if (!l[i][1]) l[i][1] = l[i + 1] ? l[i + 1][0] : l[i][0] + 36e5;
          if (out.length && out[out.length - 1][0] === l[i][0]) continue;
          if (out.length && out[out.length - 1][1] > l[i][0]) out[out.length - 1][1] = l[i][0];
          out.push(l[i]);
        }
        self.map[k] = out;
      });
      return self;
    };
  };

  epg.load = function () {
    if (!pl || mode() === 'api' || epg.state.busy) return Promise.resolve();
    var list = urls(F.src.base(pl)), g = gen, key = srcKey(), days = F.store.set().epgDays;
    if (!list.length) { epg.state.err = 'La lista no indica ninguna guía'; changed(); return Promise.resolve(); }
    epg.state.busy = true; epg.state.err = ''; changed();
    var m = {}, al = {}, n = 0, err = null;
    return list.reduce(function (a, u) {
      return a.then(function () {
        if (g !== gen) return;
        var p = new epg.Parser(F.src.live || [], days);
        return F.net.stream(u, pl, function (b) { if (g !== gen) throw new Error('cancelado'); return p.bytes(b); }).then(function () {
          p.end(); n += p.n;
          Object.keys(p.map).forEach(function (k) { if (!m[k]) m[k] = p.map[k]; });
          Object.keys(p.alias).forEach(function (k) { if (!al[k] && p.map[p.alias[k]]) al[k] = p.alias[k]; });
        });
      }).catch(function (e) { err = e; });
    }, Promise.resolve()).then(function () {
      if (g !== gen) return;
      epg.state.busy = false; if (err && err.gone) { F.net.back().then(function () { if (g === gen) epg.load(); }); return; }
      if (err) { epg.state.err = err.message; F.log('Guía XMLTV', err); }
      if (n) {
        map = m; alias = al; epg.state.t = Date.now(); epg.state.n = n;
        keep(pl.id + ':epg', { t: epg.state.t, n: n, days: days, src: key, map: m, alias: al });
      } else if (!err) epg.state.err = 'La guía no contiene programas para estos canales';
      F.log('Guía: ' + n + ' programas'); changed();
    });
  };
  /* Si no cabe en la TV, se guarda sin las descripciones: sin nada guardado se descargaría entera cada vez que se abre la app */
  function keep(k, d) {
    return F.store.put(k, d).then(function (ok) {
      if (ok) return; var m = {}, o = {}; Object.keys(d.map).forEach(function (id) { m[id] = d.map[id].map(function (p) { return [p[0], p[1], p[2], '']; }); }); Object.keys(d).forEach(function (x) { o[x] = d[x]; }); o.map = m;
      return F.store.put(k, o).then(function (ok) { F.note(ok ? 'La guía no cabe entera: se guarda sin descripciones' : 'La guía no cabe en la TV'); });
    });
  }
  epg.restart = function () { var p = pl; if (!p) return Promise.resolve(); return F.store.del(p.id + ':epg').then(function () { epg.reset(p); changed(); }); };
})(window.F);
