/* VINIPTV · datos técnicos de un archivo de vídeo, leídos de su cabecera. Mismos campos y mismas cuentas que android/…/data/Header.kt.
   t = { w, h, c, hdr, fps, a: [{ l, c, ch }], s: [idioma] } */
(function (F) {
  'use strict';
  var hd = F.header = {};
  /* Por el ancho además del alto: el cine panorámico recorta las franjas (1920 × 800 es 1080p) */
  hd.res = function (t) { var w = t.w, h = t.h; return w >= 3200 || h >= 2000 ? '4K' : w >= 2300 || h >= 1300 ? '1440p' : w >= 1800 || h >= 1000 ? '1080p' : w >= 1200 || h >= 680 ? '720p' : h > 480 ? '576p' : h > 0 ? '480p' : ''; };
  hd.surround = function (n) { return { 0: '', 1: 'Mono', 2: 'Estéreo', 6: '5.1', 7: '6.1', 8: '7.1' }[n] || (n ? n + ' canales' : ''); };
  hd.badges = function (t) { var ch = t.a.reduce(function (m, x) { return Math.max(m, x.ch); }, 0); return [hd.res(t), t.hdr, t.c, ch > 2 ? hd.surround(ch) : ''].filter(Boolean); };

  /* Calidad que indica el título: «[4K] …», «… 1080p». «HD» a secas no aclara cuál es. */
  var TAG = /\b(4k|uhd|2160p|1080p|fhd|720p|480p)\b/i, BOX = /\s*[\[(](4k|uhd|2160p|1080p|fhd|720p|480p)[\])]\s*/gi;
  hd.titleRes = function (n) { var m = TAG.exec(n || ''), x = m && m[1].toLowerCase(); return !x ? '' : /^(4k|uhd|2160p)$/.test(x) ? '4K' : /^(1080p|fhd)$/.test(x) ? '1080p' : x; };
  /* «4K-TOP - Título», «4K: Título» */
  var LEAD = /^(4k|uhd|2160p|1080p|fhd|720p|480p)([- ][A-Z]{2,5})?\s*(\s-|[:|])\s+/i;
  hd.title = function (n) { return String(n || '').replace(BOX, ' ').trim().replace(LEAD, '').trim() || n; };

  var CODECS = [['hevc', 'HEVC'], ['hvc1', 'HEVC'], ['hev1', 'HEVC'], ['dvh', 'HEVC'], ['h265', 'HEVC'], ['avc', 'H.264'], ['h264', 'H.264'], ['av01', 'AV1'], ['av1', 'AV1'], ['vp9', 'VP9'], ['vp09', 'VP9'], ['mpeg2', 'MPEG-2'], ['mpeg4', 'MPEG-4'], ['mp4v', 'MPEG-4'],
    ['eac3', 'Dolby Digital+'], ['ec-3', 'Dolby Digital+'], ['ac3', 'Dolby Digital'], ['ac-3', 'Dolby Digital'], ['truehd', 'Dolby TrueHD'], ['dts', 'DTS'], ['aac', 'AAC'], ['mp4a', 'AAC'], ['mpeg/l3', 'MP3'], ['mp3', 'MP3'], ['mpeg/l2', 'MP2'], ['mp2', 'MP2'], ['opus', 'Opus'], ['flac', 'FLAC'], ['vorbis', 'Vorbis'], ['pcm', 'PCM']];
  hd.codec = function (s) { var x = String(s || '').toLowerCase(), i; for (i = 0; i < CODECS.length; i++) if (x.indexOf(CODECS[i][0]) >= 0) return CODECS[i][1]; return ''; };
  hd.fps = function (f) {
    if (!(f >= 5 && f <= 130)) return 0;
    var r = [23.976, 24, 25, 29.97, 30, 48, 50, 59.94, 60, 100, 120].reduce(function (a, b) { return Math.abs(b - f) < Math.abs(a - f) ? b : a; });
    return Math.abs(r - f) / f < 0.0006 ? r : Math.round(f * 100) / 100;
  };
  /* El nombre de la pista distingue el español de España del de América */
  hd.tongue = function (lang, name) {
    var l = F.langName(String(lang || '').replace(/-.*/, ''));
    return l === 'Español' && (/latin|hispano|m[eé]xic/i.test(name || '') || /^es-(419|mx|ar|co|cl|pe|us)/i.test(lang)) ? 'Español latino' : l;
  };
  function hdrName(tr, dv) { return dv ? 'Dolby Vision' : tr === 16 ? 'HDR' : tr === 18 ? 'HLG' : ''; }
  function uniq(l) { var seen = {}; return l.filter(function (x) { var k = JSON.stringify(x); if (!x || seen[k]) return false; return (seen[k] = 1); }); }

  function u(s, i) { return i < s.length ? s.charCodeAt(i) & 255 : 0; }
  function num(s, i, k) { var v = 0; for (var j = 0; j < k; j++) v = v * 256 + u(s, i + j); return v; }
  function text(s, i, k) { var r = ''; for (var j = i; j < i + k && j < s.length; j++) r += String.fromCharCode(u(s, j)); try { r = decodeURIComponent(escape(r)); } catch (e) {} return r.replace(/\0+$/, ''); }
  function find(s, t, a, b) { var i = s.indexOf(t, a); return i >= 0 && i + t.length <= b ? i : -1; }

  /* part(desde, máximo) promete un trozo como texto binario. Un .mp4 puede necesitar tres o cuatro. */
  hd.read = function (part) {
    return part(0, 131072).then(function (s) {
      if (num(s, 0, 4) === 0x1A45DFA3) return mkv(s, part);
      if (s.substr(4, 4) === 'ftyp') return mp4(s, part);
      if (s.substr(0, 4) === 'RIFF' && s.substr(8, 3) === 'AVI') { var i = s.indexOf('avih'); return i < 0 ? null : { w: u(s, i + 40) + u(s, i + 41) * 256, h: u(s, i + 44) + u(s, i + 45) * 256, c: '', hdr: '', fps: 0, a: [], s: [] }; }
      return null;
    }).then(function (t) { return t && t.h > 0 && t.h <= 9000 && t.w > 0 && t.w <= 16000 ? t : null; });
  };

  /* Matroska: identificador y tamaño de longitud variable */
  function mkv(s, part) {
    function lead(b) { for (var k = 1; k <= 8; k++) if (b & (256 >> k)) return k; return 9; }
    function each(i, to, f) {
      while (i < to && i < s.length) {
        var a = lead(u(s, i)); if (a > 4) return; var id = num(s, i, a); i += a;
        var k = lead(u(s, i)); if (k > 8) return; var len = num(s, i, k) - (256 >> k) * Math.pow(256, k - 1), open = len >= Math.pow(2, 7 * k) - 1; i += k;
        var end = open || i + len > to ? to : i + len; f(id, i, end); i = end;
      }
    }
    var v = null, au = [], su = [];
    function track(i, e) {
      var type = 0, codec = '', lang = '', name = '', ns = 0, w = 0, h = 0, ch = 0, tr = 0, dv = false;
      each(i, e, function (id, p, q) {
        var n = q - p;
        if (id === 0x83) type = num(s, p, n); else if (id === 0x86) codec = text(s, p, n); else if (id === 0x22B59C) lang = lang || text(s, p, n); else if (id === 0x22B59D) lang = text(s, p, n);
        else if (id === 0x536E) name = text(s, p, n); else if (id === 0x23E383) ns = num(s, p, n);
        else if (id === 0xE0) each(p, q, function (x, r, z) { if (x === 0xB0) w = num(s, r, z - r); else if (x === 0xBA) h = num(s, r, z - r); else if (x === 0x55B0) each(r, z, function (y, g, o) { if (y === 0x55BA) tr = num(s, g, o - g); }); });
        else if (id === 0xE1) each(p, q, function (x, r, z) { if (x === 0x9F) ch = num(s, r, z - r); });
        else if (id === 0x41E4) each(p, q, function (x, r, z) { if (x === 0x41E7 && [0x64766343, 0x64767643, 0x64767743].indexOf(num(s, r, z - r)) >= 0) dv = true; });
      });
      if (type === 1 && !v) v = { w: w, h: h, c: hd.codec(codec), hdr: hdrName(tr, dv), fps: ns ? hd.fps(1e9 / ns) : 0 };
      else if (type === 2) au.push({ l: hd.tongue(lang, name), c: hd.codec(codec), ch: ch || 1 }); else if (type === 17) su.push(hd.tongue(lang, name));
    }
    function tracks(p, q) { each(p, q, function (y, r, z) { if (y === 0xAE) track(r, z); }); }
    function end() { if (v) { v.a = uniq(au); v.s = uniq(su); } return v; }
    var far = 0;                              /* algunos guardan las pistas más adelante; el índice inicial dice dónde */
    each(0, s.length, function (id, i, e) { if (id === 0x18538067) each(i, e, function (x, p, q) {
      if (x === 0x1654AE6B) tracks(p, q);
      else if (x === 0x114D9B74) each(p, q, function (y, r, z) { var what = 0, pos = 0; if (y !== 0x4DBB) return; each(r, z, function (k, g, o) { if (k === 0x53AB) what = num(s, g, o - g); else if (k === 0x53AC) pos = num(s, g, o - g); }); if (what === 0x1654AE6B) far = i + pos; });
    }); });
    if (v || !far) return end();
    return part(far, 65536).then(function (t) { s = t; each(0, s.length, function (x, p, q) { if (x === 0x1654AE6B) tracks(p, q); }); return end(); });
  }

  /* MP4: cajas de tamaño y nombre. Las tablas de cada pista ocupan mucho, así que se salta de una a otra. */
  function mp4(s, part) {
    var base = 0, v = null, au = [], su = [];
    function at(p, need) { return p >= base && p + need <= base + s.length ? Promise.resolve() : part(p, 65536).then(function (t) { s = t; base = p; }); }
    function box(p) { return at(p, 16).then(function () { var i = p - base, n = num(s, i, 4), t = s.substr(i + 4, 4); return i + 8 > s.length || (n < 8 && n !== 1) ? null : n === 1 ? { t: t, n: num(s, i + 8, 8), h: 16 } : { t: t, n: n, h: 8 }; }); }
    function moov(p, k) { return k > 12 ? Promise.resolve(null) : box(p).then(function (b) { return !b ? null : b.t === 'moov' ? { p: p + b.h, e: p + b.n } : moov(p + b.n, k + 1); }); }
    function trak(i, e) {
      var md = find(s, 'mdhd', i, e), hn = find(s, 'hdlr', i, e), sd = find(s, 'stsd', i, e); if (md < 0 || hn < 0 || sd < 0) return;
      var v1 = u(s, md + 4) === 1, scale = num(s, md + (v1 ? 24 : 16), 4), lc = num(s, md + (v1 ? 36 : 24), 2), z = sd + 12, fmt = s.substr(z + 4, 4), se = Math.min(e, z + num(s, z, 4)), type = s.substr(hn + 12, 4), x, k, c, st, cnt = 0, dur = 0;
      var lang = !lc || lc > 0x7FFF ? '' : String.fromCharCode((lc >> 10 & 31) + 96, (lc >> 5 & 31) + 96, (lc & 31) + 96);
      if (type === 'vide' && !v) {
        c = find(s, 'colr', z, se); st = find(s, 'stts', sd, e);
        if (st > 0) for (k = 0, x = Math.min(200, num(s, st + 8, 4)); k < x && st + 20 + k * 8 <= e; k++) { cnt += num(s, st + 12 + k * 8, 4); dur += num(s, st + 12 + k * 8, 4) * num(s, st + 16 + k * 8, 4); }
        v = { w: num(s, z + 32, 2), h: num(s, z + 34, 2), c: hd.codec(fmt), hdr: hdrName(c > 0 && s.substr(c + 4, 3) === 'ncl' ? num(s, c + 10, 2) : 0, fmt.indexOf('dv') === 0 || find(s, 'dvcC', z, se) > 0 || find(s, 'dvvC', z, se) > 0), fps: dur ? hd.fps(scale * cnt / dur) : 0 };
      } else if (type === 'soun') { x = num(s, z + 24, 2); k = find(s, 'dac3', z, se); if (x === 2 && k > 0 && (u(s, k + 5) >> 3 & 7) === 7) x = 6; au.push({ l: hd.tongue(lang), c: hd.codec(fmt), ch: x }); }
      else if (type === 'sbtl' || type === 'subt' || type === 'text') su.push(hd.tongue(lang));
    }
    function traks(p, e, k) {
      return p >= e || k > 24 ? Promise.resolve() : box(p).then(function (b) {
        if (!b) return;
        return (b.t === 'trak' ? at(p, Math.min(b.n, 6000)).then(function () { trak(p - base, Math.min(p - base + b.n, s.length)); }) : Promise.resolve()).then(function () { return traks(p + b.n, e, k + 1); });
      });
    }
    return moov(0, 0).then(function (m) { return m && traks(m.p, m.e, 0).then(function () { if (v) { v.a = uniq(au); v.s = uniq(su); } return v; }); });
  }

  /* Datos técnicos que da el panel; muchos no dan ninguno */
  hd.told = function (i) {
    var v = i && i.video, a = i && i.audio, f; if (!v || !(+v.height > 0)) return null;
    f = String(v.avg_frame_rate || v.r_frame_rate || '').split('/');
    return { w: +v.width || 0, h: +v.height, c: hd.codec(v.codec_name), hdr: v.color_transfer === 'smpte2084' ? 'HDR' : v.color_transfer === 'arib-std-b67' ? 'HLG' : '', fps: +f[1] ? hd.fps(f[0] / f[1]) : 0,
      a: a && a.codec_name ? [{ l: hd.tongue(a.tags && a.tags.language), c: hd.codec(a.codec_name), ch: +a.channels || 0 }] : [], s: [] };
  };
  /* Los paneles mandan el identificador del tráiler o la dirección entera */
  hd.yt = function (s) { s = String(s || '').trim(); var m = /^[\w-]{11}$/.exec(s) || /(?:v=|youtu\.be\/|embed\/|shorts\/)([\w-]{11})/.exec(s); return m ? m[1] || m[0] : ''; };
})(window.F = window.F || {});
