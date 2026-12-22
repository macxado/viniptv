/* Desenfoque de la pantalla para los menús. El filtro blur() a 1920x1080 deja la TV parada cerca de un segundo; aquí se pinta una copia
   pequeña de la pantalla (cajas, imágenes y una barra por línea de texto), se difumina al ampliarla y solo se anima su opacidad. El menú no espera por ella: sale en el acto y el desenfoque aparece detrás. */
(function () {
  var F = window.F, K = 8, W = 240, H = 135, pic = null, host = null, off = 0, wait = 0, run = 0;

  function canvas(w, h) { var c = document.createElement('canvas'); c.width = w; c.height = h; return c; }
  function clear(c) { return !c || c === 'transparent' || /,\s*0\)$/.test(c); }
  function cut(r, k) { var l = Math.max(r.left, k[0]), t = Math.max(r.top, k[1]), x = Math.min(r.right, k[2]), y = Math.min(r.bottom, k[3]); return x - l > 0.5 && y - t > 0.5 ? [l, t, x, y] : null; }
  function box(g, b, color) { g.fillStyle = color; g.fillRect(b[0], b[1], b[2] - b[0], b[3] - b[1]); }

  /* getComputedStyle es lo más caro y casi todo se repite fila a fila: se pide una vez por combinación de clases */
  var memo, ids;
  function look(n, up) {
    var i = n.getAttribute('style') || '', c = n.getAttribute('class') || '', k = up + '>' + n.nodeName + '.' + c + (/display|opacity|visib|color|background/.test(i) ? i : ''), o = memo[k], s, m; if (o) return o;
    s = getComputedStyle(n); o = memo[k] = { id: ++ids, none: s.display === 'none' || /\b(frost|bye)\b/.test(c), a: parseFloat(s.opacity), see: s.visibility !== 'hidden', paper: /\b(bg|mask)\b/.test(c), bg: s.backgroundColor, ink: s.color, cover: s.objectFit === 'cover', cut: s.overflowX !== 'visible' || s.overflowY !== 'visible' };
    if (o.none) return o; if (!o.paper && clear(o.bg)) o.bg = '';
    /* las esquinas del vídeo llevan la imagen del fondo entera: leerla cuesta más que todo lo demás */
    if (!o.paper && !/\bcnr\b/.test(c) && s.backgroundImage.indexOf('gradient') >= 0 && (m = s.backgroundImage.match(/rgba?\([^)]*\)/g))) { m = m[m.length >> 1]; if (!clear(m)) o.gr = m; }
    return o;
  }
  function draw(g, n, alpha, clip, up) {
    var s = look(n, up), r, b, a, i, c, m, q, w, h, k, t; if (s.none) return;
    a = alpha * s.a; if (a < 0.03) return; t = n.nodeName.toLowerCase();
    r = n.getBoundingClientRect(); b = cut(r, clip); if (!b && s.cut) return;
    if (s.see && b) {
      g.globalAlpha = a;
      /* El fondo de la pantalla es una sola imagen repartida entre las franjas */
      if (s.paper) { c = F.look.paper; box(g, b, s.bg); if (c) { w = c.width / 1920; g.drawImage(c, b[0] * w, b[1] * w, (b[2] - b[0]) * w, (b[3] - b[1]) * w, b[0], b[1], b[2] - b[0], b[3] - b[1]); } }
      else { if (s.bg) box(g, b, s.bg); if (s.gr) box(g, b, s.gr); }
      if (t === 'svg') { g.globalAlpha = a * 0.5; box(g, b, s.ink); }
      else if (t === 'canvas' || (t === 'img' && n.complete && n.naturalWidth)) {
        w = n.naturalWidth || n.width; h = n.naturalHeight || n.height; k = (s.cover ? Math.max : Math.min)(r.width / w, r.height / h); if (t === 'canvas') k = 0;
        g.save(); g.beginPath(); g.rect(b[0], b[1], b[2] - b[0], b[3] - b[1]); g.clip();
        try { if (k) g.drawImage(n, r.left + (r.width - w * k) / 2, r.top + (r.height - h * k) / 2, w * k, h * k); else g.drawImage(n, r.left, r.top, r.width, r.height); } catch (e) {}
        g.restore();
      }
    }
    if (t === 'svg' || t === 'img' || t === 'canvas') return;
    if (s.cut) clip = b;
    for (c = n.firstChild; c; c = c.nextSibling) {
      if (c.nodeType === 1) draw(g, c, a, clip, s.id);
      else if (c.nodeType === 3 && s.see && /\S/.test(c.nodeValue)) {
        q = document.createRange(); q.selectNodeContents(c); m = q.getClientRects(); g.globalAlpha = a * 0.42;
        for (i = 0; i < m.length; i++) { h = m[i].height * 0.24; b = cut({ left: m[i].left, right: m[i].right, top: m[i].top + h, bottom: m[i].bottom - h }, clip); if (b) box(g, b, s.ink); }
      }
    }
  }

  /* Reduce a la mitad «n» veces y vuelve a ampliar por pasos: cada paso suaviza */
  function soften(src, n, times, out) {
    var c = src, i, d, g;
    function step(w, h) { d = canvas(w, h); g = d.getContext('2d'); g.drawImage(c, 0, 0, w, h); c = d; }
    while (times--) {
      for (i = 1; i <= n; i++) step(Math.round(W / Math.pow(2, i)), Math.round(H / Math.pow(2, i)));
      for (i = n - 1; i >= 0; i--) step(Math.round(W / Math.pow(2, i)), Math.round(H / Math.pow(2, i)));
    }
    out.getContext('2d').drawImage(c, 0, 0, out.width, out.height);
  }

  function make() { var c = canvas(480, 270); c.className = 'frost'; return c; }
  function shoot(s, e) {
    pic = pic || make(); var c = canvas(W, H), g = c.getContext('2d'); g.fillStyle = document.body.classList.contains('day') ? '#c3c6cd' : '#000'; g.fillRect(0, 0, W, H); g.scale(1 / K, 1 / K);
    if (s.under) s.under(g);          /* el vídeo de la guía está en otro plano: la pantalla pinta algo en su lugar */
    memo = {}; ids = 0; draw(g, e, 1, [0, 0, 1920, 1080], 0); soften(c, 1, 1, pic); memo = null;
  }

  F.frost = {
    /* e: lo que se desenfoca; null para volver a la pantalla nítida */
    show: function (s, e) {
      pic = pic || make(); clearTimeout(off); cancelAnimationFrame(wait); clearTimeout(run);
      if (!e) { pic.classList.remove('on'); off = setTimeout(function () { if (pic.parentNode) pic.parentNode.removeChild(pic); if (host) host.classList.remove('iced'); host = null; }, 160); return; }
      wait = requestAnimationFrame(function () { run = setTimeout(function () {
        shoot(s, e);
        if (host !== e) { pic.classList.remove('on'); if (host) host.classList.remove('iced'); e.classList.add('iced'); e.appendChild(pic); host = e; }
        pic.offsetWidth; pic.classList.add('on');
      }, 0); });
    },
    /* Lo de detrás ha cambiado con el menú abierto */
    again: function (s) { if (host && pic.classList.contains('on')) shoot(s, host); },
    now: shoot
  };
})();
