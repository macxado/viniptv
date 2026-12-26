/* VINIPTV · aspecto. Tema (THEMES), modo (oscuro, claro o por horas) y color.
   Chromium 47 no tiene variables CSS: se parte del texto de app.css (F.CSS, lo incrusta empaquetar.py en js/css.js) y se
   escribe una segunda hoja con los mismos selectores y los colores cambiados. Con Marfil oscuro y su color no hace falta y no se toca nada.
   Las cuentas de color y los valores son los de android/…/ui/Tones.kt y Theme.kt. */
(function (F) {
  'use strict';
  F.HOLE = 48;      /* altura del hueco del vídeo en la guía */
  var look = F.look = {}, XN = 0.95047, ZN = 1.08883;

  /* ---- Color CIE LCh: tono 0-100, croma y matiz ---- */
  function lin(c) { return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }
  function gam(c) { c = Math.max(0, Math.min(1, c)); return Math.round(255 * (c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055)); }
  function f(t) { return t > 0.008856 ? Math.pow(t, 1 / 3) : 7.787 * t + 16 / 116; }
  function inv(t) { return t * t * t > 0.008856 ? t * t * t : (t - 16 / 116) / 7.787; }
  function lch(c) {
    var r = lin(c[0] / 255), g = lin(c[1] / 255), b = lin(c[2] / 255), x = f((0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / XN), y = f(0.2126729 * r + 0.7151522 * g + 0.072175 * b), z = f((0.0193339 * r + 0.119192 * g + 0.9503041 * b) / ZN), A = 500 * (x - y), B = 200 * (y - z);
    return [116 * y - 16, Math.sqrt(A * A + B * B), (Math.atan2(B, A) * 180 / Math.PI + 360) % 360];
  }
  function lrgb(l, c, h) { var y = (l + 16) / 116, a = h * Math.PI / 180, x = XN * inv(y + c * Math.cos(a) / 500), z = ZN * inv(y - c * Math.sin(a) / 200), Y = inv(y); return [3.2404542 * x - 1.5371385 * Y - 0.4985314 * z, -0.969266 * x + 1.8760108 * Y + 0.041556 * z, 0.0556434 * x - 0.2040259 * Y + 1.0572252 * z]; }
  function fits(v) { return v.every(function (x) { return x > -0.0005 && x < 1.0005; }); }
  function tone(l, c, h) {
    if (l <= 0) return [0, 0, 0]; if (l >= 100) return [255, 255, 255];
    var v = lrgb(l, c, h), lo = 0, hi = c, i, m, w; if (!fits(v)) { v = lrgb(l, 0, h); for (i = 0; i < 16; i++) { m = (lo + hi) / 2; w = lrgb(l, m, h); if (fits(w)) { v = w; lo = m; } else hi = m; } }
    return v.map(gam);
  }
  function hex(c) { return '#' + c.map(function (x) { return (x < 16 ? '0' : '') + x.toString(16); }).join(''); }
  function parse(s) { var m = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(s), h; if (m) { h = m[1]; if (h.length === 3) h = h[0] + h[0] + h[1] + h[1] + h[2] + h[2]; return [parseInt(h.slice(0, 2), 16), parseInt(h.slice(2, 4), 16), parseInt(h.slice(4), 16), 1]; } m = /^rgba?\(([^)]+)\)$/.exec(s); return m ? m[1].split(',').map(Number) : null; }
  function out(c, a) { return a === undefined || a >= 1 ? hex(c) : 'rgba(' + c.join(',') + ',' + Math.round(a * 1000) / 1000 + ')'; }
  look.tone = tone; look.lch = lch; look.hex = hex; look.parse = parse;
  look.SEEDS = [['#b5603a', 'Cobre'], ['#b3404a', 'Granate'], ['#b84a7c', 'Rosa'], ['#2f74a8', 'Mar'], ['#1f8a8a', 'Laguna'], ['#3f8a55', 'Bosque'], ['#7d8a35', 'Oliva'], ['#b98a2c', 'Ámbar'], ['#77777a', 'Grafito']];
  look.hueSeed = function (h) { return hex(tone(50, 46, h)); };

  /* ---- Paleta ---- */
  /* Un tema es solo color: la forma es común (bloque «Forma» de app.css). Mismos valores que THEMES en android/…/ui/Theme.kt.
     h y nc: matiz y croma de los neutros · base y card: tonos del fondo y de las tarjetas en oscuro · pri: tono del foco · now: color de «ahora», en oscuro y en claro (vacío, el del foco)
     gl: matices de los tres brillos del fondo, solo en los translúcidos · gc: su croma, en oscuro y en claro */
  look.THEMES = [
    { id: 'night', n: 'Marfil', h: 80, nc: 4, base: 3.5, card: 7, pri: 93, now: ['#c8a46a', '#7d5a1e'] },
    { id: 'black', n: 'Monocromo', h: 0, nc: 0, base: 0, card: 7, pri: 100 },
    { id: 'graphite', n: 'Grafito', h: 255, nc: 4, base: 11, card: 15, pri: 95, now: ['#8fb4cf', '#33607f'] },
    { id: 'forest', n: 'Bosque', h: 155, nc: 7, base: 6, card: 10, pri: 93, now: ['#a3c585', '#46682c'] },
    { id: 'glass', n: 'Cristal', h: 265, nc: 2, base: 5, card: 7, pri: 100, gl: [265, 75, 231], gc: [17, 9] },
    { id: 'ocean', n: 'Océano', h: 240, nc: 6, base: 5, card: 7, pri: 97, now: ['#7fc9dc', '#1d6678'], gl: [250, 210, 230], gc: [24, 13] },
    { id: 'sunset', n: 'Atardecer', h: 50, nc: 5, base: 5, card: 7, pri: 97, now: ['#f0b27a', '#8a4e16'], gl: [62, 250, 45], gc: [25, 13] },
    { id: 'wine', n: 'Burdeos', h: 15, nc: 6, base: 5, card: 7, pri: 96, now: ['#e3a08e', '#8c4030'], gl: [14, 45, 25], gc: [25, 12] }
  ];
  look.theme = function (id) { return look.THEMES.filter(function (t) { return t.id === id; })[0] || look.THEMES[0]; };
  function palette(T, dark, seed) {
    var s = seed ? lch(parse(seed)) : null, grey = s && s[1] < 6, h = s ? s[2] : T.h, nc = grey ? 0 : s ? 5 : dark ? T.nc : Math.min(T.nc, 4), pc = !s || grey ? nc : Math.max(34, Math.min(52, s[1])), P = { h: h, nc: nc, pc: pc, own: !s, grey: grey, glass: !!T.gl, dark: dark }, w = T.now && T.now[dark ? 0 : 1], v = w && lch(parse(w));
    P.n = function (t) { return tone(t, nc, h); }; P.p = function (t) { return tone(t, pc, h); };
    /* Tonos oscuros de Marfil a los de este tema */
    P.k = function (l) { return P.glass || l >= 60 ? l : l <= 3.5 ? T.base * l / 3.5 : l < 7 ? T.base + (T.card - T.base) * (l - 3.5) / 3.5 : T.card + (60 - T.card) * (l - 7) / 53; };
    P.pri = dark ? (P.own ? P.n(T.pri) : tone(87, Math.min(pc, 26), h)) : P.own ? P.n(13) : P.p(36);
    P.on = dark ? P.p(10) : P.n(99);
    P.now = !P.own ? P.p(dark ? 80 : 40) : w ? parse(w).slice(0, 3) : P.pri;
    /* Relleno de la fila elegida: el color del tema, apagado, con un filete vivo alrededor */
    v = lch(P.now); P.fill = tone(dark ? 25 : 86, v[1] * (dark ? 0.55 : 0.5), v[2]);
    P.base = P.n(dark ? T.base : 97);
    function g(t, hue) { return tone(t, grey ? 0 : P.own ? T.gc[dark ? 0 : 1] : dark ? 36 : 19, (hue + 360) % 360); }
    if (!P.glass) return P;
    var H = P.own ? T.gl : [h, h + 16, h - 34];
    P.glows = dark ? [[g(37, H[0]), 0.6], [g(31, H[1]), 0.5], [g(34, H[2]), 0.46]] : [[g(80, H[0]), 0.75], [g(86, H[1]), 0.7], [g(83, H[2]), 0.62]];
    return P;
  }
  /* Los tonos del diseño oscuro y a cuál pasa cada uno en claro */
  var DAY = [[0, 97.5], [3.5, 97], [7, 94], [11, 92], [17, 87], [23, 80], [31, 72], [43, 52], [55, 41], [60, 38], [66, 34], [72, 31], [83, 24], [93, 10], [100, 8]];
  function day(l) { for (var i = 1; i < DAY.length; i++) if (l <= DAY[i][0]) { var a = DAY[i - 1], b = DAY[i]; return a[1] + (b[1] - a[1]) * (l - a[0]) / (b[0] - a[0]); } return 8; }

  /* Van sobre el vídeo o una carátula: oscuros también en modo claro */
  var VIDEO = /\.hud|\.ntc|\.ib\b|\.pill|\.subs|\.acts|\.big|\.state|\.lg\.poster|\.fv\b|\.po(\.sm)? \.(st|bar|rk)|\.rs\b|\.pv\b|#toast|\.face(?!\.plus)|\.mt\b|\.ft-(top|ts|pitch|let|mid|cir|b0|b1|shirt|goal|out|mk)\b/, KEEP = /\.bad\.sel|\.qr|\.code/, WHITE = '255,255,255';
  function color(P, sel, prop, src) {
    var c = parse(src), a, L, t, dark, ink = prop === 'color'; if (!c || KEEP.test(sel) || (P.glass && /\.cnr/.test(sel))) return src;
    a = c.length > 3 ? c[3] : 1; if (a === 0) return P.dark || VIDEO.test(sel) ? src : 'rgba(' + WHITE + ',0)';
    dark = P.dark || (VIDEO.test(sel) && prop !== 'box-shadow') || (VIDEO.test(sel) && !/\.(po|mt)\.sel/.test(sel)); if (dark && !P.dark) P = P.night;
    t = lch(c); L = t[0]; src = src.replace(/\s/g, '');
    /* sombras, velos y luces */
    if (prop === 'box-shadow' && L < 5) return out([0, 0, 0], dark ? a : a * 0.35);
    if (/#scrim|\.modal|\.over\b/.test(sel)) return !dark && /\.(full|blur)\b/.test(sel) ? 'rgba(' + WHITE + ',.2)' : out(P.n(dark ? 3 : 12), dark ? a : 0.42);
    if (a < 0.35 && L > 90) return dark ? src : /\.bar/.test(sel) ? out(P.n(10), 0.16) : prop === 'background' ? 'rgba(' + WHITE + ',' + Math.min(0.92, 0.5 + a * 1.6) + ')' : 'rgba(' + WHITE + ',' + Math.min(1, 0.6 + a) + ')';
    if (a < 0.2 && L < 10 && prop === 'background') return dark ? src : 'rgba(' + WHITE + ',' + (a + 0.08) + ')';
    /* latón, avisos y foco */
    if (/\.sy\b/.test(sel)) return hex(P.own ? P.now : P.pri);
    if (/^#(c8a46a)$/.test(src)) return hex(P.now); if (src === '#3f3019') return hex(P.fill);
    if (t[1] > 14) return dark ? src : hex(tone(38, t[1] + 14, t[2]));
    if (!ink && L > 90 && a === 1) return hex(P.pri);
    if (!ink && L > 80 && a === 1) return hex(dark ? tone(78, Math.min(P.pc, 26), P.h) : tone(28, P.pc, P.h));
    if (ink && (L < 8)) return hex(P.on); if (ink && L < 45) return hex(dark ? tone(32, P.pc * 0.5, P.h) : P.n(84));
    /* neutros */
    if (P.glass && !/\.lg\.poster|\.pv|\.fv|\.st\b/.test(sel) && prop === 'background' && a === 1 && L > 4 && L < 30) { t = src === '#111113' ? 0 : src === '#1c1c1e' ? 1 : src === '#2c2c2e' ? 2 : src === '#3a3a3c' ? 3 : -1; if (t >= 0) return 'rgba(' + WHITE + ',' + (dark ? [0.035, 0.075, 0.135, 0.19] : [0.3, 0.5, 0.86, 0.95])[t] + ')'; }
    if (P.glass && ink) L = dark ? (L < 90 ? Math.min(90, L + (L < 72 ? 13 : 5)) : L) : L;
    if (P.glass && /border/.test(prop) && L < 1) return dark ? 'rgba(' + WHITE + ',.07)' : 'rgba(0,0,0,.07)';
    if (P.glass && dark && L < 5 && !ink) L = 5;
    return out(P.n(dark ? P.k(L) : day(L)), a);
  }
  var COL = /#[0-9a-fA-F]{3,6}\b|rgba?\([^)]*\)/g;
  function sheet(css, P) {
    var o = '', re = /([^{}]+)\{([^{}]*)\}/g, m, ds;
    css = css.replace(/\/\*[\s\S]*?\*\//g, '');
    while ((m = re.exec(css))) {
      if (/@font-face|@keyframes|from|^\s*to\s*$/.test(m[1])) continue;
      ds = m[2].split(';').map(function (d) { var i = d.indexOf(':'); return i < 0 ? null : [d.slice(0, i).trim(), d.slice(i + 1).trim()]; }).filter(function (d) { return d && /^(color|background|background-color|border.*|box-shadow)$/.test(d[0]) && !/radius/.test(d[0]); });
      if (!ds.length) continue;
      m[1].split(',').forEach(function (sel) { sel = sel.trim(); o += sel + '{' + ds.map(function (d) { var k = d[0] === 'background-color' ? 'background' : /^border/.test(d[0]) ? 'border' : d[0]; return d[0] + ':' + d[1].replace(COL, function (c) { return color(P, sel, k, c); }); }).join(';') + '}\n'; });
    }
    return o;
  }

  /* Los brillos del fondo, pintados una sola vez en una imagen pequeña: más barato que tres degradados por repintado */
  function aurora(P) {
    var c = document.createElement('canvas'), g, W = c.width = 480, H = c.height = 270, d, i, k; g = c.getContext('2d'); g.fillStyle = hex(P.base); g.fillRect(0, 0, W, H);
    [[0.02, 0.02, 0.78], [1, 0.42, 0.66], [0.18, 1.02, 0.7]].forEach(function (s, j) { var r = g.createRadialGradient(s[0] * W, s[1] * H, 0, s[0] * W, s[1] * H, s[2] * W), q = P.glows[j]; r.addColorStop(0, out(q[0], q[1])); r.addColorStop(0.45, out(q[0], q[1] * 0.42)); r.addColorStop(1, out(q[0], 0.001)); g.fillStyle = r; g.fillRect(0, 0, W, H); });
    /* Un grano mínimo evita que el degradado se vea a franjas */
    d = g.getImageData(0, 0, W, H); for (i = 0; i < d.data.length; i += 4) { k = (Math.random() - 0.5) * 1.6; d.data[i] += k; d.data[i + 1] += k; d.data[i + 2] += k; } g.putImageData(d, 0, 0); look.paper = c;          /* también lo usa frost.js */
    return c.toDataURL('image/png');
  }
  function glass(P) {
    var u = 'url(' + aurora(P) + ')', w = function (a) { return 'rgba(' + WHITE + ',' + a + ')'; }, d = P.dark, o = '', PY = F.HOLE;
    function at(sel, x, y) { o += '.th-glass ' + sel + '{background-position:-' + x + 'px -' + y + 'px}\n'; }
    o += ['.bg', '.mask', '.cnr.k0', '.cnr.k1', '.cnr.k2', '.cnr.k3'].map(function (x) { return '.th-glass ' + x; }).join() + '{background-color:' + hex(P.base) + ';background-image:' + u + ';background-size:1920px 1080px;background-repeat:no-repeat}\n';
    at('.mask.m0', 0, 0); at('.mask.m1', 0, PY); at('.mask.m2', 776, PY); at('.mask.m3', 0, PY + 360);
    [[136, PY, '100% 100%'], [748, PY, '0 100%'], [136, PY + 332, '100% 0'], [748, PY + 332, '0 0']].forEach(function (c, i) { at('.cnr.k' + i, c[0], c[1]); o += '.th-glass .cnr.k' + i + '{-webkit-mask-image:radial-gradient(circle at ' + c[2] + ',rgba(0,0,0,0) 27.5px,#000 28.5px)}\n'; });
    /* Canto de cristal: más luz arriba y a la izquierda */
    o += '.th-glass .btn:not(.sel),.th-glass .row .pr.now:not(.sel),.th-glass .plc,.th-glass .phone:not(.sel),.th-glass .row .chn.soft:not(.sel){box-shadow:inset 0 1px 0 ' + w(d ? 0.26 : 1) + ',inset 1px 0 0 ' + w(d ? 0.1 : 0.7) + '}\n';
    return o;
  }

  look.light = function (s) { s = s || F.store.set(); var h = new Date().getHours(); return s.mode === 'light' || (s.mode === 'auto' && h >= 8 && h < 20); };
  look.seed = function (s) { var t = s.tint === 'system' ? s.seed : s.tint; return /^#[0-9a-f]{6}$/i.test(t || '') ? t : ''; };
  look.css = function (theme, dark, seed) {
    var T = look.theme(theme), g = !!T.gl, P, parts, base, o; if (T.id === 'night' && dark && !seed) return '';
    P = palette(T, dark, seed); P.night = dark ? P : palette(T, true, seed); base = F.CSS || ''; parts = base.split('@supports');
    function pick(css) { return sheet(css, P).split('\n').filter(function (r) { return g || r.indexOf('.th-glass') < 0; }).join('\n'); }
    o = pick(parts[0]); if (g) o += glass(P);
    if (parts[1] && g) o += '@supports ' + parts[1].slice(0, parts[1].indexOf('{') + 1) + '\n' + pick(parts[1].slice(parts[1].indexOf('{') + 1)) + '}\n';
    /* Lo que hereda el color del texto pero va sobre el vídeo */
    if (!dark) o += '.hud,.big,.state,.subs,.pv,.face,#toast{color:' + hex(P.night.n(94)) + '}\n.side,.face.plus{color:' + hex(P.n(8)) + '}\n';
    return o;
  };
  /* Muestra para elegir: fondo y color de «ahora» */
  /* Los colores de un tema, para su muestra */
  look.tones = function (T, dark) { var P = palette(T, dark, ''); return { paper: P.base, ink: P.n(dark ? 93 : 10), mark: P.now, glows: P.glows }; };
  look.dot = function (T, dark) { var P = palette(T, dark, ''), a = hex(P.glass ? P.glows[0][0] : P.n(dark ? T.card + 6 : 88)), b = hex(P.now); return 'linear-gradient(135deg,' + a + ' 50%,' + b + ' 50%)'; };
  /* Fondo, letra y logo del tema en uso, para las muestras de Ajustes */
  look.inks = function () { var s = F.store.set(), P = palette(look.theme(s.theme), !look.light(s), look.seed(s)); return { paper: P.base, ink: P.n(P.dark ? 93 : 10), mark: P.own ? P.now : P.pri }; };
  var was = null;
  look.apply = function () {
    var s = F.store.set(), dark = !look.light(s), k = [s.theme, dark, look.seed(s)].join(), n = document.getElementById('look');
    F.toggle(document.body, 'th-glass', !!look.theme(s.theme).gl); F.toggle(document.body, 'day', !dark); if (k === was) return; was = k;
    if (!n) { n = document.createElement('style'); n.id = 'look'; document.head.appendChild(n); }
    try { n.textContent = look.css(s.theme, dark, look.seed(s)); } catch (e) { n.textContent = ''; F.log('aspecto', e); }
  };
})(window.F);
