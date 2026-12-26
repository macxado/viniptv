/* VINIPTV · muestras de los ajustes: enseñan cómo queda cada opción antes de elegirla. Todo lo que sale en ellas es el logo de la app y formas simples,
   con los colores del tema en uso. Los mismos dibujos que ui/Samples.kt en Android, en un lienzo de 160 por 90. */
(function (F) {
  'use strict';
  var L = F.look, MARK = 'M0 31.4A31.4 31.4 0 0 1 47.17 4.25L224.37 107.2A31.4 31.4 0 0 1 224.37 161.5L47.17 264.45A31.4 31.4 0 0 1 0 237.3ZM33 94.9L71.8 158.6L110.6 94.9ZM131.6 94.9L82.7 174.9L103.2 208.1L171 94.9Z',
    WORD = 'M312.4 74.8L335.9 74.8L381.9 163.2L427.9 74.8L451.4 74.8L389 195.15L374.8 195.15ZM494.4 74.8L516 74.8L516 195.15L494.4 195.15ZM574.4 74.8L590.2 74.8L672.2 157.4L672.2 74.8L693.5 74.8L693.5 195.15L680.6 195.15L595.5 109.6L595.5 195.15L574.4 195.15ZM751.9 74.8L773.5 74.8L773.5 195.15L751.9 195.15ZM831.5 74.8L901.9 74.8A38.1 38.1 0 0 1 901.9 151L852.6 151L852.6 195.15L831.5 195.15ZM852.6 92.7L852.6 133.6L898.8 133.6A20.45 20.45 0 0 0 898.8 92.7ZM972.1 74.8L1080.4 74.8L1080.4 92.65L1037.1 92.65L1037.1 195.15L1016 195.15L1016 92.65L972.1 92.65ZM1107.8 74.8L1131.3 74.8L1177.3 163.2L1223.3 74.8L1246.8 74.8L1184.4 195.15L1170.2 195.15Z';
  var DARK = { paper: [15, 14, 12], ink: [239, 233, 223], mark: [200, 164, 106] }, LIGHT = { paper: [245, 240, 232], ink: [38, 33, 26], mark: [125, 90, 30] }, W = [255, 255, 255], paths = null;
  function css(c, a) { return 'rgba(' + c.map(Math.round).join(',') + ',' + (a === undefined ? 1 : a) + ')'; }
  function mix(a, b, f) { return a.map(function (x, i) { return x + (b[i] - x) * f; }); }

  function Pen(g, c) {
    var p = this; paths = paths || [new Path2D(MARK), new Path2D(WORD)];
    /* Un vídeo es oscuro también en el modo claro: su logo se aclara para que se vea */
    var lit = L.lch(c.mark)[0] < 55 ? mix(c.mark, W, 0.45) : c.mark; p.lit = lit;
    function shape(x, y, w, h, r) { r = Math.min(r, w / 2, h / 2); g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r); g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath(); }
    p.box = function (x, y, w, h, a, r, ink) { g.fillStyle = css(ink || c.ink, a === undefined ? 0.16 : a); shape(x, y, w, h, r === undefined ? 3 : r); g.fill(); };
    p.edge = function (x, y, w, h, r, ink, t) { g.strokeStyle = css(ink || c.mark); g.lineWidth = t || 1.4; shape(x, y, w, h, r); g.stroke(); };
    p.dot = function (x, y, r, ink) { g.fillStyle = css(ink); g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); };
    p.cut = function (x, y, w, h, r, f) { g.save(); shape(x, y, w, h, r); g.clip(); f(); g.restore(); };
    p.logo = function (x, y, h, ink, wide, a) { var s = h / 268.7; g.save(); g.translate(x, y); g.scale(s * (wide || 1), s); g.translate(-113, -134.35); g.fillStyle = css(ink || lit, a); g.fill(paths[0], 'evenodd'); g.restore(); };
    p.full = function (x, y, h) { var s = h / 268.7; g.save(); g.translate(x, y); g.scale(s, s); g.fillStyle = css(c.mark); g.fill(paths[0], 'evenodd'); g.fillStyle = css(c.ink); g.fill(paths[1], 'evenodd'); g.restore(); };
    p.text = function (s, x, y, size, at, ink, a, thin) { g.font = (thin ? '500 ' : '600 ') + size + 'px Geist, sans-serif'; g.textAlign = at === 0.5 ? 'center' : at ? 'right' : 'left'; g.fillStyle = css(ink || c.ink, a); g.fillText(s, x, y); };
    /* Un plano de vídeo: el logo sobre un fondo oscuro de su mismo color */
    p.scene = function (x, y, w, h, r, logo, lx, ly, wide) {
      var q = g.createRadialGradient(x + w / 2, y + h * 0.46, 0, x + w / 2, y + h * 0.46, w * 0.62), b = [11, 10, 9]; q.addColorStop(0, css(mix(b, lit, 0.5))); q.addColorStop(0.55, css(mix(b, lit, 0.26))); q.addColorStop(1, css(mix(b, lit, 0.13)));
      g.fillStyle = q; shape(x, y, w, h, r || 0); g.fill(); if (logo) p.logo(lx === undefined ? x + w / 2 : lx, ly === undefined ? y + h / 2 : ly, logo, lit, wide);
    };
    p.page = function () { p.box(0, 0, 160, 90, 1, 0, c.paper); };
    p.rows = function (y, n, h) { h = h || 11; for (var i = 0; i < n; i++) { var t = y + i * (h + 4); p.box(8, t, h, h, 0.4); p.box(13 + h, t + 2, [62, 48, 70, 54][i % 4], 3, 0.45, 1.5); p.box(13 + h, t + 7, [40, 58, 36, 44][i % 4], 2.5, 0.2, 1.2); } };
    p.match = function (mid, size) { p.scene(0, 0, 160, 90); p.dot(34, 40, 15, [239, 233, 223]); p.dot(126, 40, 15, [127, 154, 140]); p.logo(34, 40, 13, [91, 69, 38]); p.logo(126, 40, 13, [31, 42, 36]); p.box(20, 64, 28, 4, 0.6, 2, W); p.box(112, 64, 28, 4, 0.6, 2, W); p.text(mid, 80, 46, size, 0.5, W); p.text("67'", 80, 59, 8, 0.5, W, 0.75, true); };
    p.episode = function (x, n, now, a) { p.scene(x, 22, 62, 36, 5, 20); if (a < 1) p.box(x, 22, 62, 36, 1 - a, 5, c.paper); p.text('Episodio ' + n, x + 31, 72, 8.5, 0.5, c.ink, now ? 1 : 0.6); if (now) p.edge(x - 2.5, 19.5, 67, 41, 7); };
    p.mode = function () { p.page(); p.logo(16, 16, 14, c.mark); p.box(28, 13, 44, 6, 0.8); for (var i = 0; i < 3; i++) { var y = 30 + i * 19; p.box(8, y, 144, 15, 0.1, 4); p.box(13, y + 4, 8, 7, 0.5, 2); p.box(27, y + 6, [60, 44, 70][i], 3, 0.6, 1.5); } };
    p.table = function (cols, rows, tall) { var w = (148 - 3 * (cols - 1)) / cols, h = tall ? w * tall : (78 - 3 * (rows - 1)) / rows, x, y; for (y = 0; y < rows; y++) for (x = 0; x < cols; x++) p.box(6 + x * (w + 3), 6 + y * (h + 3), w, h, 0.4, 2); };
    p.view = function (f) { p.page(); p.box(0, 0, 160, 90, 0.06, 0); p.cut(6, 6, 148, 78, 0, f); };
  }
  function lines(p, n) { var h = (78 - 3 * (n - 1)) / n, i, y; for (i = 0; i < n; i++) { y = 6 + i * (h + 3); p.box(6, y, h, h, 0.7, 2); p.box(11 + h, y + h * 0.18, i % 2 ? 56 : 74, h * 0.26, 0.5, 1); p.box(11 + h, y + h * 0.58, i % 2 ? 68 : 50, h * 0.2, 0.25, 1); } }
  var D = {
    /* Una película panorámica en una pantalla normal: con franjas o estirada a lo alto */
    fit: function (p) { p.box(0, 0, 160, 90, 1, 0, [0, 0, 0]); p.scene(0, 11.5, 160, 67, 0, 54); }, fill: function (p) { p.scene(0, 0, 160, 90, 0, 72.5, undefined, undefined, 0.745); }, tvauto: function (p) { p.scene(0, 0, 160, 90, 0, 50, 80, 38); p.text('Auto', 80, 80, 13, 0.5, W, 0.9); },
    home0: function (p) { p.page(); p.full(8, 7, 8); p.rows(22, 4); },
    home1: function (p) { p.page(); p.full(8, 7, 8); p.scene(8, 20, 144, 36, 5, 24, 118); p.box(14, 31, 46, 4, 0.85, 2, W); p.box(14, 39, 30, 3, 0.45, 1.5, W); for (var i = 0; i < 4; i++) p.box(8 + i * 37, 62, 33, 20, 0.18, 4); },
    score0: function (p) { p.match('2–1', 22); }, score1: function (p) { p.match('20:45', 17); },
    clock0: function (p) { p.scene(0, 0, 160, 90, 0, 26, 28, 62); p.text('21:30', 148, 30, 24, 1, W); }, clock1: function (p) { p.scene(0, 0, 160, 90, 0, 26, 28, 62); p.text('9:30', 148, 30, 24, 1, W); p.text('p. m.', 148, 43, 10, 1, W, 0.75, true); },
    name0: function (p) { p.page(); p.full(12, 14, 17); p.box(12, 54, 136, 12, 0.14, 4); p.box(12, 71, 136, 12, 0.14, 4); }, name1: function (p, c) { D.name0(p); p.text('Casa', 33, 42, 10.5, 0, c.ink, 0.75, true); },
    blur0: function (p) { blur(p, false); }, blur1: function (p) { blur(p, true); },
    dark: function (p, c, g) { new Pen(g, DARK).mode(); }, light: function (p, c, g) { new Pen(g, LIGHT).mode(); },
    auto: function (p, c, g) { new Pen(g, LIGHT).mode(); g.save(); g.beginPath(); g.moveTo(0, 0); g.lineTo(95, 0); g.lineTo(65, 90); g.lineTo(0, 90); g.closePath(); g.clip(); new Pen(g, DARK).mode(); g.restore(); },
    next0: function (p) { p.page(); p.episode(10, 1, true, 1); p.episode(88, 2, false, 0.35); }, next1: function (p, c, g) { p.page(); p.episode(10, 1, false, 0.55); p.episode(88, 2, true, 1); g.fillStyle = css(c.ink); g.beginPath(); g.moveTo(77, 35); g.lineTo(83, 40); g.lineTo(77, 45); g.closePath(); g.fill(); },
    who0: function (p) { D.home0(p); }, who1: function (p) { p.page(); p.full(56, 13, 10); [[143, 90, 72], [95, 115, 96], [77, 100, 117]].forEach(function (x, i) { p.dot(42 + i * 38, 50, 13, x); p.text('ABC'.charAt(i), 42 + i * 38, 54.5, 13, 0.5, W); p.box(32 + i * 38, 70, 20, 3.5, 0.5, 1.7); }); },
    last0: function (p) { D.home0(p); }, last1: function (p) { p.scene(0, 0, 160, 90, 0, 44, 80, 38); p.box(10, 70, 44, 4, 0.85, 2, W); p.box(10, 79, 140, 2.5, 0.3, 1.2, W); p.box(10, 79, 84, 2.5, 1, 1.2, p.lit); },
    /* Con la vista previa, el canal se abre en su hueco; si no, ocupa la pantalla */
    full0: function (p, c) { p.page(); p.scene(8, 8, 62, 35, 4, 17); p.box(78, 12, 60, 4, 0.7, 2); p.box(78, 21, 42, 3, 0.3, 1.5); p.box(8, 50, 144, 9, 0.28, 3, c.mark); p.box(8, 63, 144, 9, 0.12, 3); p.box(8, 76, 144, 9, 0.12, 3); }, full1: function (p) { p.scene(0, 0, 160, 90, 0, 56); },
    guide: function (p, c) { p.view(function () { [[0.3, 0.45, 0.25], [0.55, 0.2, 0.25], [0.2, 0.5, 0.3], [0.4, 0.3, 0.3]].forEach(function (r, i) { var y = 6 + i * 20.25, x = 27; p.box(6, y, 17.25, 17.25, 0.7, 2); r.forEach(function (f) { p.box(x, y, 130 * f - 3, 17.25, 0.3, 2); x += 130 * f; }); }); p.box(74, 6, 1.2, 78, 1, 0, c.mark); }); },
    list: function (p) { p.view(function () { lines(p, 4); }); }, rows: function (p) { p.view(function () { lines(p, 3); }); }, grid: function (p) { p.view(function () { p.table(4, 3); }); }, posters: function (p) { p.view(function () { p.table(4, 2, 1.45); }); }, small: function (p) { p.view(function () { p.table(7, 3, 1.45); }); }
  };
  /* El desenfoque se imita con copias muy tenues alrededor */
  function blur(p, on) {
    p.scene(0, 0, 160, 90, 0, 58); p.box(8, 8, 40, 9, 0.7, 4, W); p.box(112, 8, 40, 9, 0.5, 4, W);
    p.cut(14, 34, 132, 70, 9, function () { var q, i, a; if (on) { p.scene(0, 0, 160, 90); for (q = 1; q < 5; q++) for (i = 0; i < 12; i++) { a = i * Math.PI / 6 + q; p.logo(80 + Math.cos(a) * q * 3.4, 45 + Math.sin(a) * q * 3.4, 58, p.lit, 1, 0.035); } } p.box(14, 34, 132, 70, on ? 0.4 : 0.82, 0, [20, 17, 14]); });
    p.box(24, 42, 48, 5, 0.85, 2.5, W); p.box(24, 54, 112, 11, 0.2, 4, W); p.box(24, 70, 112, 11, 0.2, 4, W);
  }
  function sheet() { var n = F.el('canvas', 'smp'), g; n.width = 640; n.height = 360; g = n.getContext('2d'); g.scale(4, 4); return { n: n, g: g }; }
  /* La muestra: el nombre del ajuste y, si es un interruptor, 1 o 0 */
  F.sample = function (kind) { var s = sheet(), c = L.inks(); D[kind](new Pen(s.g, c), c, s.g); return s.n; };
  /* Un tema, con sus propios colores: los translúcidos llevan sus luces de fondo */
  F.sampleTheme = function (T, dark) {
    var s = sheet(), c = L.tones(T, dark), p = new Pen(s.g, c), q, i; p.page();
    if (c.glows) { q = s.g.createLinearGradient(0, 0, 160, 90); q.addColorStop(0, css(c.glows[0][0], c.glows[0][1])); q.addColorStop(0.55, css(c.glows[2][0], c.glows[2][1])); q.addColorStop(1, css(c.glows[1][0], c.glows[1][1])); s.g.fillStyle = q; s.g.fillRect(0, 0, 160, 90); }
    p.full(9, 9, 9); p.box(8, 26, 144, 17, 0.2, 5); p.edge(8, 26, 144, 17, 5); p.box(13, 30, 9, 9, 0.75, 2.5); p.box(27, 32.5, 58, 4, 0.8, 2); p.dot(143, 34.5, 3, c.mark);
    for (i = 0; i < 3; i++) { p.box(8 + i * 49, 50, 46, 31, 0.12, 5); p.box(13 + i * 49, 56, [28, 34, 24][i], 3.5, 0.6, 1.7); p.box(13 + i * 49, 72, 36, 3, 0.2, 1.5); p.box(13 + i * 49, 72, [22, 12, 30][i], 3, 1, 1.5, c.mark); }
    return s.n;
  };
  /* El plano con dos líneas de diálogo, en la misma proporción que a pantalla completa */
  F.sampleSub = function (k) { var s = sheet(), p = new Pen(s.g, L.inks()), z = 50 / 12 * (k || 100) / 100; p.scene(0, 0, 160, 90, 0, 43, 80, 36); s.g.shadowColor = '#000'; s.g.shadowBlur = 6; p.text('—¿Has oído eso?', 80, 82 - z * 1.28, z, 0.5, W); p.text('—Viene del faro.', 80, 82, z, 0.5, W); return s.n; };
})(window.F);
