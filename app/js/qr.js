/* VINIPTV · generador de códigos QR (modo byte, corrección M, versiones 1 a 6). */
(function (F) {
  'use strict';
  /* [bloques, códigos por bloque, datos por bloque] */
  var V = [null, [1, 26, 16], [1, 44, 28], [1, 70, 44], [2, 50, 32], [2, 67, 43], [4, 43, 27]], EXP = [], LOG = [], i, x = 1;
  for (i = 0; i < 255; i++) { EXP[i] = x; LOG[x] = i; x <<= 1; if (x & 256) x ^= 0x11d; }
  function mul(a, b) { return a && b ? EXP[(LOG[a] + LOG[b]) % 255] : 0; }
  function ecc(data, n) {
    var g = [1], r, j, k, f;
    for (j = 0; j < n; j++) { r = g.concat(0); for (k = 0; k < g.length; k++) r[k + 1] ^= mul(g[k], EXP[j]); g = r; }
    r = data.concat(Array.apply(null, Array(n)).map(function () { return 0; }));
    for (j = 0; j < data.length; j++) { f = r[j]; if (f) for (k = 0; k < g.length; k++) r[j + k] ^= mul(g[k], f); }
    return r.slice(data.length);
  }
  F.qr = function (text) {
    var b = unescape(encodeURIComponent(text)).split('').map(function (c) { return c.charCodeAt(0); }), v = 1, j, k;
    while (V[v] && V[v][0] * V[v][2] < b.length + 2) v++;
    if (!V[v]) throw new Error('Texto demasiado largo para el QR');
    var cap = V[v][0] * V[v][2], bits = [], n = 17 + 4 * v, m = [], fix = [];
    function put(val, len) { for (var q = len - 1; q >= 0; q--) bits.push(val >> q & 1); }
    put(4, 4); put(b.length, 8); b.forEach(function (c) { put(c, 8); });
    for (j = 0; j < 4 && bits.length < cap * 8; j++) bits.push(0);
    while (bits.length % 8) bits.push(0);
    var data = []; for (j = 0; j < bits.length; j += 8) data.push(parseInt(bits.slice(j, j + 8).join(''), 2));
    for (j = 0; data.length < cap; j++) data.push(j % 2 ? 17 : 236);
    var D = [], E = [], out = [];
    for (j = 0; j < V[v][0]; j++) { D.push(data.slice(j * V[v][2], (j + 1) * V[v][2])); E.push(ecc(D[j], V[v][1] - V[v][2])); }
    [D, E].forEach(function (s) { for (k = 0; k < s[0].length; k++) for (j = 0; j < s.length; j++) out.push(s[j][k]); });

    for (j = 0; j < n; j++) { m.push([]); fix.push([]); for (k = 0; k < n; k++) { m[j].push(0); fix[j].push(0); } }
    function set(r, c, d) { if (r >= 0 && c >= 0 && r < n && c < n) { m[r][c] = d ? 1 : 0; fix[r][c] = 1; } }
    function finder(r, c) { for (var a = -1; a < 8; a++) for (var e = -1; e < 8; e++) set(r + a, c + e, a >= 0 && a < 7 && e >= 0 && e < 7 && (a === 0 || a === 6 || e === 0 || e === 6 || (a > 1 && a < 5 && e > 1 && e < 5))); }
    finder(0, 0); finder(0, n - 7); finder(n - 7, 0);
    for (j = 8; j < n - 8; j++) { set(6, j, j % 2 === 0); set(j, 6, j % 2 === 0); }
    if (v > 1) for (j = -2; j < 3; j++) for (k = -2; k < 3; k++) set(n - 7 + j, n - 7 + k, Math.max(Math.abs(j), Math.abs(k)) !== 1);
    for (j = 0; j < 9; j++) { if (j !== 6) { set(8, j, 0); set(j, 8, 0); } if (j < 8) { set(8, n - 1 - j, 0); set(n - 1 - j, 8, 0); } }
    set(n - 8, 8, 1);
    var p = 0, up = true, c, r, s;
    for (c = n - 1; c > 0; c -= 2) {
      if (c === 6) c--;
      for (j = 0; j < n; j++) { r = up ? n - 1 - j : j; for (s = 0; s < 2; s++) if (!fix[r][c - s]) { m[r][c - s] = p < out.length * 8 ? out[p >> 3] >> (7 - (p & 7)) & 1 : 0; p++; } }
      up = !up;
    }
    var MASK = [function (r, c) { return (r + c) % 2; }, function (r) { return r % 2; }, function (r, c) { return c % 3; }, function (r, c) { return (r + c) % 3; }, function (r, c) { return (Math.floor(r / 2) + Math.floor(c / 3)) % 2; }, function (r, c) { return r * c % 2 + r * c % 3; }, function (r, c) { return (r * c % 2 + r * c % 3) % 2; }, function (r, c) { return ((r + c) % 2 + r * c % 3) % 2; }];
    function apply(k) {
      var o = m.map(function (row, r) { return row.map(function (d, c) { return fix[r][c] ? d : d ^ (MASK[k](r, c) === 0 ? 1 : 0); }); }), f = k, q;   /* nivel M = 00 */
      var rem = f; for (q = 0; q < 10; q++) rem = rem << 1 ^ (rem >> 9) * 0x537;
      var w = (f << 10 | rem) ^ 0x5412;
      function bit(z) { return w >> z & 1; }
      for (q = 0; q < 6; q++) o[q][8] = bit(q);
      o[7][8] = bit(6); o[8][8] = bit(7); o[8][7] = bit(8);
      for (q = 9; q < 15; q++) o[8][14 - q] = bit(q);
      for (q = 0; q < 8; q++) o[8][n - 1 - q] = bit(q);
      for (q = 8; q < 15; q++) o[n - 15 + q][8] = bit(q);
      return o;
    }
    function score(o) {
      var t = 0, dark = 0, a, e, d, run, last;
      for (d = 0; d < 2; d++) for (a = 0; a < n; a++) {
        run = 0; last = -1; var line = '';
        for (e = 0; e < n; e++) { var z = d ? o[e][a] : o[a][e]; line += z; if (!d) dark += z; if (z === last) { run++; if (run === 5) t += 3; else if (run > 5) t++; } else { run = 1; last = z; } if (!d && a && e && o[a - 1][e] === z && o[a][e - 1] === z && o[a - 1][e - 1] === z) t += 3; }
        t += 40 * (line.split('10111010000').length + line.split('00001011101').length - 2);
      }
      return t + 10 * Math.floor(Math.abs(dark * 20 - n * n * 10) / (n * n));
    }
    var best = null, bs = 1e9;
    for (k = 0; k < 8; k++) { var o = apply(k), sc = score(o); if (sc < bs) { bs = sc; best = o; } }
    return best;
  };
  F.qrCanvas = function (text, size) {
    var q = F.qr(text), n = q.length, u = Math.floor(size / (n + 8)), pad = Math.floor((size - u * n) / 2), c = F.el('canvas'), g = c.getContext('2d');
    c.width = c.height = size; g.fillStyle = '#fff'; g.fillRect(0, 0, size, size); g.fillStyle = '#05080c';
    q.forEach(function (row, r) { row.forEach(function (d, k) { if (d) g.fillRect(pad + k * u, pad + r * u, u, u); }); });
    return c;
  };
})(window.F);
