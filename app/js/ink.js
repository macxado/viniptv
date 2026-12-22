/* VINIPTV · logos legibles sin ficha detrás. Muchos traen letras negras sobre transparencia, que se pierden sobre oscuro, o blancas, que se pierden sobre claro.
   Aclara solo las piezas oscuras sueltas o, con «light» (van sobre claro), oscurece las claras; lo que rodea a otro color (recuadros, contornos, sombras) se queda como está.
   Mismas cuentas que android/…/data/Ink.kt. */
(function (F) {
  'use strict';
  var LIN = []; for (var i = 0; i < 256; i++) LIN[i] = i / 255 <= 0.04045 ? i / 255 / 12.92 : Math.pow((i / 255 + 0.055) / 1.055, 2.4);
  function lum(d, p) { return 0.2126 * LIN[d[p]] + 0.7152 * LIN[d[p + 1]] + 0.0722 * LIN[d[p + 2]]; }
  function sat(d, p) { return Math.max(d[p], d[p + 1], d[p + 2]) - Math.min(d[p], d[p + 1], d[p + 2]); }
  function hue(d, p) { return sat(d, p) >= 40; }
  /* No se distingue de lo que tiene detrás */
  function lost(d, p, light) { return light ? lum(d, p) > (hue(d, p) ? 0.62 : 0.5) : lum(d, p) < 0.08; }
  /* d: RGBA seguidos, como ImageData.data. Los cambia y devuelve true si ha hecho falta. */
  F.ink = function (d, w, h, light) {
    var N = w * h, kind = new Uint8Array(N), stack = new Int32Array(N), i, p, clear = 0, ink = 0, got = [0, 0], dark = [0, 0], all = [], tints = 0;
    /* 0 transparente · 1 se pierde · 2 visible */
    for (i = 0; i < N; i++) {
      p = i * 4; if (d[p + 3] < 24) { clear++; continue; }
      ink++; kind[i] = lost(d, p, light) ? 1 : d[p + 3] < 128 ? 0 : 2;      /* un halo claro casi transparente no cuenta */
    }
    if (clear < N * 0.08 || !ink) return false;               /* sin transparencia: trae su propio fondo */
    for (i = 0; i < N; i++) if (kind[i] === 1) {              /* cada pieza que se pierde, por separado */
      var n = 0, at = 0, edge = 0, touch = 0, tint = 0, sum = 0; stack[n++] = i; kind[i] = 3;
      while (at < n) {
        p = stack[at++]; var x = p % w, y = p * 4; if (hue(d, y)) tint++; sum += lum(d, y);
        for (var k = 0; k < 4; k++) {
          var q = k === 0 ? (x ? p - 1 : -1) : k === 1 ? (x < w - 1 ? p + 1 : -1) : k === 2 ? p - w : p + w, t = q < 0 || q >= N ? 0 : kind[q];
          if (t === 1) { kind[q] = 3; stack[n++] = q; } else if (t !== 3 && t !== 4) { edge++; if (t === 2) touch++; }
        }
      }
      var c = tint * 2 > n && (light || sum > n * 0.03) ? 1 : 0; dark[c] += n; tints += tint;
      if (touch <= edge * 0.45) all.push([c, stack.slice(0, n), touch <= edge * 0.12]);
      for (k = 0; k < n; k++) kind[stack[k]] = 4;
    }
    /* un logo casi entero de un color que se pierde puede traer bordes o brillos de otro tono: no es un recuadro */
    var whole = dark[0] + dark[1] >= ink * 0.85 && tints * 2 > dark[0] + dark[1];
    all = all.filter(function (x) { if (whole || x[2]) got[x[0]] += x[1].length; return whole || x[2]; });
    /* lo que apenas se ve cambia por piezas; un color que aún se distingue, solo si cambia en todo el logo */
    var tone = got[1] >= dark[1] * 0.9 && got[1] >= ink * 0.02, black = got[0] >= ink * 0.01;
    if (!tone && !black) return false;
    for (i = 0; i < all.length; i++) if (all[i][0] ? tone : black) for (k = 0; k < all[i][1].length; k++) {
      /* negros y grises pasan a claros, o blancos y grises a oscuros; azules y otros conservan el tono; entre medias, mezcla */
      p = all[i][1][k] * 4; var hi = Math.max(d[p], d[p + 1], d[p + 2]) || 1, m = Math.max(0, Math.min(1, (sat(d, p) - 30) / 40));
      for (var j = p; j < p + 3; j++) d[j] = Math.max(0, Math.min(255, Math.round(light ? (275 - d[j]) * (1 - m) + d[j] * 0.7 * m : (240 - d[j]) * (1 - m) + (d[j] / hi * 166 + 89) * m)));
    }
    return true;
  };
})(window.F = window.F || {});
