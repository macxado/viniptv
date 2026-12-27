/* VINIPTV · datos técnicos de la emisión: red, velocidad, cuenta y fotogramas por segundo.
   AVPlay no dice los fps, así que se miden con las marcas de tiempo de un trozo del vídeo. */
(function (F) {
  'use strict';
  var md = F.media = {};

  md.net = function () {
    var r = { type: '' }, n;
    try { n = webapis.network.getActiveConnectionType(); r.type = n === 1 ? 'Wi-Fi' : n === 3 ? 'Cable' : n === 2 ? 'Móvil' : ''; } catch (e) {}
    return r;
  };
  md.codec = function (c) {
    c = String(c || '').trim(); var u = c.toUpperCase().replace(/[^A-Z0-9]/g, '');
    if (/^(H264|AVC)/.test(u)) return 'H.264'; if (/^(HEVC|H265|HVC|HEV)/.test(u)) return 'HEVC'; if (/^(AAC|MP4A)/.test(u)) return 'AAC';
    if (/^(EC3|EAC3)/.test(u)) return 'Dolby Digital+'; if (/^AC3/.test(u)) return 'Dolby Digital'; if (/^(MP3|MPGA|MP2)/.test(u)) return u === 'MP2' ? 'MP2' : 'MP3'; if (/^(MPEG2|MPG2|MP2V)/.test(u)) return 'MPEG-2';
    return c;
  };

  /* Conexiones de la cuenta en este momento. También vale para una M3U que salga de un panel. */
  md.account = function (pl) {
    var x = pl.type === 'xtream' ? pl : F.src.xtreamFromUrl(pl.url || '');
    if (!x) return Promise.resolve(null);
    return F.src.api({ id: pl.id, server: x.server, user: x.user, pass: x.pass, ua: pl.ua }, '').then(function (r) {
      var u = r && r.user_info; if (!u) return null;
      return { act: +u.active_cons || 0, max: +u.max_connections || 0 };
    }).catch(function () { return null; });
  };

  /* ---- Lector mínimo de MPEG-TS ---- */
  var RATES = [23.976, 24, 25, 29.97, 30, 48, 50, 59.94, 60, 100, 120];
  md.Ts = function () { this.pid = -1; this.pts = []; this.es = []; this.es0 = false; this.inter = null; this.off = 0; };
  md.Ts.prototype.feed = function (s) {        /* s: texto binario, completo desde el principio */
    var p = this.off, b = function (i) { return s.charCodeAt(i) & 255; }, self = this;
    while (p + 376 < s.length) {
      if (b(p) !== 0x47 || b(p + 188) !== 0x47) { p++; continue; }
      var start = b(p + 1) & 0x40, pid = (b(p + 1) & 31) << 8 | b(p + 2), af = b(p + 3) >> 4 & 3, q = p + 4, end = p + 188;
      if (af & 2) q += 1 + b(q);
      if ((af & 1) && q < end) {
        if (start && q + 14 < end && !b(q) && !b(q + 1) && b(q + 2) === 1 && (b(q + 3) & 0xf0) === 0xe0 && (self.pid < 0 || self.pid === pid)) {
          self.pid = pid;
          if (self.es0 && self.inter === null) self.sps();
          if (b(q + 7) & 0x80) self.pts.push((b(q + 9) >> 1 & 7) * 1073741824 + (b(q + 10) << 22) + ((b(q + 11) >> 1) << 15) + (b(q + 12) << 7) + (b(q + 13) >> 1));
          q += 9 + b(q + 8); self.es0 = true; self.es = [];
        }
        if (pid === self.pid && self.es0 && self.inter === null && self.es.length < 4000) for (; q < end; q++) self.es.push(b(q));
      }
      p += 188;
    }
    this.off = p;
  };
  /* Cabecera SPS de H.264: dice si la imagen es entrelazada. */
  md.Ts.prototype.sps = function () {
    var d = this.es, i, n = [], z = 0, pos = 0;
    for (i = 0; i + 4 < d.length; i++) if (!d[i] && !d[i + 1] && d[i + 2] === 1 && (d[i + 3] & 0x9f) === 7) break;
    if (i + 4 >= d.length) return;
    for (i += 4; i < d.length && n.length < 120; i++) { if (z >= 2 && d[i] === 3) { z = 0; continue; } n.push(d[i]); z = d[i] ? 0 : z + 1; }
    function u(k) { var v = 0; while (k--) { v = v * 2 + ((n[pos >> 3] || 0) >> (7 - (pos & 7)) & 1); pos++; } return v; }
    function ue() { var k = 0; while (!u(1) && k < 32) k++; return Math.pow(2, k) - 1 + u(k); }
    function se() { var v = ue(); return v & 1 ? (v + 1) / 2 : -v / 2; }
    var prof = u(8); u(16); ue();
    if ([100, 110, 122, 244, 44, 83, 86, 118, 128].indexOf(prof) >= 0) {
      var cf = ue(); if (cf === 3) u(1); ue(); ue(); u(1);
      if (u(1)) for (i = 0; i < (cf === 3 ? 12 : 8); i++) if (u(1)) { var l = 8, nx = 8, j; for (j = 0; j < (i < 6 ? 16 : 64); j++) { if (nx) nx = (l + se() + 256) % 256; l = nx || l; } }
    }
    ue(); var t = ue();
    if (t === 0) ue(); else if (t === 1) { u(1); se(); se(); for (i = ue(); i > 0; i--) se(); }
    ue(); u(1); ue(); ue();
    if (pos < n.length * 8) this.inter = !u(1);
  };
  md.Ts.prototype.fps = function () {
    var l = this.pts.slice(1, -1).sort(function (a, b) { return a - b; }), d = [], i, best = null, e = 0.02;   /* los extremos pueden traer huecos */
    if (l.length < 14) return 0;
    l = l.slice(2, -3);
    for (i = 1; i < l.length; i++) if (l[i] > l[i - 1]) d.push(l[i] - l[i - 1]);
    d.sort(function (a, b) { return a - b; });
    var med = d[d.length >> 1], sum = 0, c = 0;
    d.forEach(function (x) { if (Math.abs(x - med) < med * 0.2) { sum += x; c++; } });
    if (!c) return 0;
    var f = 90000 * c / sum;
    RATES.forEach(function (r) { var k = Math.abs(r - f) / r; if (k < e) { e = k; best = r; } });
    return best || Math.round(f * 100) / 100;
  };

  /* Fotogramas por segundo que declara la cabecera de un .mkv o un .mp4. s: texto binario. */
  md.fileFps = function (s) {
    function b(i) { return s.charCodeAt(i) & 255; }
    function u32(i) { return b(i) * 16777216 + (b(i + 1) << 16) + (b(i + 2) << 8) + b(i + 3); }
    function snap(f) { var i, r = 0; for (i = 0; i < RATES.length; i++) if (Math.abs(RATES[i] - f) / f < 0.0006) r = RATES[i]; return r; }
    var i = 0, n, v, k, q, t, end, c, d;
    if (b(0) === 0x1a && b(1) === 0x45) {                        /* Matroska: duración de fotograma en ns; la del audio no cuadra con ninguna frecuencia */
      while ((i = s.indexOf('\u0023', i)) >= 0) { if (b(i + 1) === 0xe3 && b(i + 2) === 0x83 && b(i + 3) >= 0x81 && b(i + 3) <= 0x88) { n = b(i + 3) & 15; v = 0; for (k = 0; k < n; k++) v = v * 256 + b(i + 4 + k); if (v && (q = snap(1e9 / v))) return q; } i++; }
      return 0;
    }
    while ((i = s.indexOf('trak', i)) >= 0) {
      end = s.indexOf('trak', i + 4); if (end < 0) end = s.length; q = s.indexOf('mdhd', i); t = s.indexOf('stts', i); k = s.indexOf('vide', i); i += 4;
      if (q < 0 || t < 0 || k < 0 || q > end || t > end || k > end) continue;
      v = u32(q + (b(q + 4) ? 24 : 16)); n = Math.min(u32(t + 8), 400); c = 0; d = 0;
      for (k = 0; k < n && t + 20 + k * 8 <= s.length; k++) { c += u32(t + 12 + k * 8); d += u32(t + 12 + k * 8) * u32(t + 16 + k * 8); }
      if (d) { v = v * c / d; return snap(v) || Math.round(v * 100) / 100; }
    }
    return 0;
  };

  function grab(url, onText, max, ms, from) {        /* se corta en cuanto hay bastante */
    var x = new XMLHttpRequest(), dead = false, p0 = null, end = F.net.track(function () { if (p0) p0(); });
    var p = new Promise(function (ok, ko) {
      if (F.net.away()) { dead = true; end(); return ok(); }
      var t = setTimeout(function () { done(); }, ms);
      function seen() { x.status_ = x.status; x.got = x.status < 400 ? x.responseText.length : 0; }          /* abort() borra los dos */
      function done() { if (dead) return; dead = true; end(); clearTimeout(t); try { x.abort(); } catch (e) {} ok(); }
      x.open('GET', url, true); if (from) x.setRequestHeader('Range', 'bytes=' + from + '-'); x.overrideMimeType('text/plain; charset=x-user-defined');
      x.onprogress = function () { if (dead) return; seen(); if (x.status >= 400) return done(); try { if (onText(x.responseText, x.responseURL || url) || x.responseText.length > max) done(); } catch (e) { done(); } };
      x.onload = function () { if (dead) return; seen(); if (x.status < 400) try { onText(x.responseText, x.responseURL || url); } catch (e) {} done(); };
      x.onerror = function () { done(); };
      p0 = done;
      x.send();
    });
    return { p: p, stop: function () { if (p0) p0(); }, deny: function () { return x.status_ >= 400 || !x.got; }, say: function () { return 'respuesta ' + (x.status_ || 'ninguna') + ', ' + Math.round((x.got || 0) / 1024) + ' KB'; } };
  }
  function abs(u, base) {
    if (/^https?:/i.test(u)) return u;
    if (u.indexOf('//') === 0) return base.split(':')[0] + ':' + u;
    if (u.charAt(0) === '/') return /^https?:\/\/[^\/]+/i.exec(base)[0] + u;
    return base.replace(/[?#].*$/, '').replace(/[^\/]*$/, '') + u;
  }

  /* Datos técnicos de una película o un episodio: lee el principio del archivo. cb(null) si no se puede. */
  var peek = null;
  md.unpeek = function () { if (peek) { peek.dead = true; if (peek.g) peek.g.stop(); peek = null; F.net.ensureUa(F.src.ua(F.src.pl)); } };
  md.peek = function (url, ua, cb) {
    md.unpeek(); if (/\.m3u8?(\?|$)/i.test(url)) return cb(null); var me = peek = { dead: false, g: null };
    function part(from, max) { if (me.dead) return Promise.resolve(''); var s = ''; me.g = grab(url, function (t) { s = t; return t.length >= max; }, max, 8000, from); return me.g.p.then(function () { return s.slice(0, max); }); }
    var wired = F.wire.on(F.src.pl && F.src.pl.id);
    (wired ? F.wire.play(F.src.pl, url, ua).then(function (u) { url = u; return true; }) : F.net.ensureUa(ua)).then(function (ok) { return ok && !me.dead ? F.header.read(part) : null; }).catch(function (e) { F.log('Datos del vídeo', e); return null; }).then(function (t) { if (me.dead) return; peek = null; F.net.ensureUa(F.src.ua(F.src.pl)); cb(t); });
  };

  var job = null;
  md.stop = function () { if (job) { job.dead = true; if (job.g) job.g.stop(); job = null; } };
  /* Mide la emisión. cb({fps, inter}), o cb(null, motivo) si no se puede; 'deny': el servidor no ha dado nada. No se mira cuántas conexiones dice tener la cuenta:
     casi todos los servidores admiten esta lectura corta aunque digan «1». Si uno corta la imagen, lo aprende player.js. */
  md.probe = function (pl, url, ua, cb, force) {
    md.stop();
    var me = job = { dead: false, g: null };
    if (F.store.set().fps === 'never' && !force) return cb(null);
    var at = Date.now(); F.note('Se miden los fps con otra conexión corta');
    function alive() { return !me.dead; }
    function read(u) {
      var ts = new md.Ts();
      me.g = grab(u, function (s) { ts.feed(s); return ts.pts.length >= 64; }, 4e6, 9000);
      return me.g.p.then(function () { var f = ts.fps(); return f ? { fps: f, inter: ts.inter === true } : null; });
    }
    /* Película: basta la cabecera; en algunos .mp4 va al final y se pide aparte */
    function file(u) {
      var s = ''; me.g = grab(u, function (t) { s = t; return md.fileFps(t) > 0; }, 2e6, 9000);
      return me.g.p.then(function () {
        var f = md.fileFps(s), p = 0, n, k; if (f) return { fps: f, inter: false };
        if (!alive() || s.substr(4, 4) !== 'ftyp') return null;
        for (k = 0; k < 12 && p + 16 < s.length; k++) {
          n = 0; [0, 1, 2, 3].forEach(function (i) { n = n * 256 + (s.charCodeAt(p + i) & 255); }); if (n === 1) { n = 0; for (var i = 8; i < 16; i++) n = n * 256 + (s.charCodeAt(p + i) & 255); }
          if (n < 8) return null; p += n;
        }
        if (p < s.length) return null;
        me.g = grab(u, function (t) { s = t; return md.fileFps(t) > 0; }, 3e6, 9000, p);
        return me.g.p.then(function () { f = md.fileFps(s); return f ? { fps: f, inter: false } : null; });
      });
    }
    function list(u, deep) {
      var txt = '', base = u; me.g = grab(u, function (s, b) { txt = s; base = b; }, 5e5, 8000);
      return me.g.p.then(function () {
        if (!alive() || txt.indexOf('#EXTM3U') < 0) return null;
        var l = txt.split(/\r?\n/), i, fr = 0, uri = '', h = (F.player.video() || {}).h;
        if (/#EXT-X-STREAM-INF/.test(txt)) {
          for (i = 0; i < l.length; i++) if (l[i].indexOf('#EXT-X-STREAM-INF') === 0) {
            var m = /FRAME-RATE=([\d.]+)/.exec(l[i]), r = /RESOLUTION=\d+x(\d+)/.exec(l[i]), hit = r && +r[1] === h;
            if (!uri || hit) { uri = l[i + 1]; fr = m ? +m[1] : 0; if (hit) break; }
          }
          if (fr) { var near = RATES.filter(function (x) { return Math.abs(x - fr) < 0.02; })[0]; return { fps: near || fr, inter: false }; }
          return deep ? null : list(abs(uri, base), true);
        }
        if (/#EXT-X-KEY:(?!METHOD=NONE)/.test(txt) || /#EXT-X-MAP/.test(txt)) return null;
        uri = l.filter(function (x) { return x && x.charAt(0) !== '#'; });
        return uri.length ? read(abs(uri[uri.length > 1 ? uri.length - 2 : 0], base)) : null;
      });
    }
    (F.wire.on(pl && pl.id) ? F.wire.play(pl, url, ua).then(function (u) { url = u; }) : F.net.ensureUa(ua)).then(function () {
      if (!alive()) return null;      /* aunque la TV no admita cambiar el User-Agent, casi todos los servidores responden */
      var hls = /\.m3u8?(\?|$)/i.test(url);
      return hls ? list(url) : /\.(mkv|mp4|m4v|mov)(\?|$)/i.test(url) ? file(url) : read(url);
    }).then(function (r) {
      F.net.ensureUa(F.src.ua(F.src.pl));
      var no = !r && me.g && me.g.deny(); if (!r && alive()) F.log('Medir fps', no ? 'el servidor no admite otra conexión (' + me.g.say() + ')' : 'datos insuficientes (' + (me.g ? me.g.say() : 'sin conexión') + ')');
      if (r && alive()) F.note('Fps medidos: ' + String(r.fps).replace('.', ',') + (r.inter ? ', entrelazado' : '') + ', en ' + F.trail.secs(Date.now() - at));
      if (alive()) { job = null; cb(r, no ? 'deny' : 'few'); }
    }, function (e) { F.log('Medir fps', e); if (alive()) { job = null; cb(null); } });
  };
})(window.F);
