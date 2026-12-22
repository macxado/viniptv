/* Desenfoque de la pantalla para los menús. El filtro blur() a 1920x1080 deja la TV parada cerca de un segundo; aquí se pinta una copia
   pequeña de la pantalla (cajas, imágenes y una barra por línea de texto), se difumina al ampliarla y solo se anima su opacidad. Dos capas: poco y muy desenfocada. */
(function () {
  var F = window.F, K = 8, W = 240, H = 135, near = null, far = null, host = null, off = 0;

  function canvas(w, h) { var c = document.createElement('canvas'); c.width = w; c.height = h; return c; }
  function clear(c) { return !c || c === 'transparent' || /,\s*0\)$/.test(c); }
  function cut(r, k) { var l = Math.max(r.left, k[0]), t = Math.max(r.top, k[1]), x = Math.min(r.right, k[2]), y = Math.min(r.bottom, k[3]); return x - l > 0.5 && y - t > 0.5 ? [l, t, x, y] : null; }
  function box(g, b, color) { g.fillStyle = color; g.fillRect(b[0], b[1], b[2] - b[0], b[3] - b[1]); }

  function draw(g, n, alpha, clip) {
    var s = getComputedStyle(n), r, b, a, i, c, m, q, w, h, k, t = n.nodeName.toLowerCase();
    if (s.display === 'none' || n.classList.contains('frost') || n.classList.contains('bye')) return;
    a = alpha * parseFloat(s.opacity); if (a < 0.03) return;
    r = n.getBoundingClientRect(); b = cut(r, clip);
    if (s.visibility !== 'hidden' && b) {
      g.globalAlpha = a;
      if (n.classList.contains('bg') || n.classList.contains('mask')) {
        /* El fondo de la pantalla es una sola imagen repartida entre las franjas */
        c = F.look.paper; box(g, b, s.backgroundColor); if (c) { w = c.width / 1920; g.drawImage(c, b[0] * w, b[1] * w, (b[2] - b[0]) * w, (b[3] - b[1]) * w, b[0], b[1], b[2] - b[0], b[3] - b[1]); }
      } else {
        if (!clear(s.backgroundColor)) box(g, b, s.backgroundColor);
        if (s.backgroundImage.indexOf('gradient') >= 0 && !n.classList.contains('cnr') && (m = s.backgroundImage.match(/rgba?\([^)]*\)/g))) { c = m[m.length >> 1]; if (!clear(c)) box(g, b, c); }
      }
      if (t === 'svg') { g.globalAlpha = a * 0.5; box(g, b, s.color); }
      else if (t === 'canvas' || (t === 'img' && n.complete && n.naturalWidth)) {
        w = n.naturalWidth || n.width; h = n.naturalHeight || n.height; k = (s.objectFit === 'cover' ? Math.max : Math.min)(r.width / w, r.height / h); if (t === 'canvas') k = 0;
        g.save(); g.beginPath(); g.rect(b[0], b[1], b[2] - b[0], b[3] - b[1]); g.clip();
        try { if (k) g.drawImage(n, r.left + (r.width - w * k) / 2, r.top + (r.height - h * k) / 2, w * k, h * k); else g.drawImage(n, r.left, r.top, r.width, r.height); } catch (e) {}
        g.restore();
      }
    }
    if (t === 'svg') return;
    if (s.overflowX !== 'visible' || s.overflowY !== 'visible') { if (!b) return; clip = b; }
    for (c = n.firstChild; c; c = c.nextSibling) {
      if (c.nodeType === 1) draw(g, c, a, clip);
      else if (c.nodeType === 3 && s.visibility !== 'hidden' && /\S/.test(c.nodeValue)) {
        q = document.createRange(); q.selectNodeContents(c); m = q.getClientRects(); g.globalAlpha = a * 0.42;
        for (i = 0; i < m.length; i++) { h = m[i].height * 0.24; b = cut({ left: m[i].left, right: m[i].right, top: m[i].top + h, bottom: m[i].bottom - h }, clip); if (b) box(g, b, s.color); }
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

  function shoot(s, e) {
    var c = canvas(W, H), g = c.getContext('2d'); g.fillStyle = document.body.classList.contains('day') ? '#c3c6cd' : '#000'; g.fillRect(0, 0, W, H); g.scale(1 / K, 1 / K);
    if (s.under) s.under(g);          /* el vídeo de la guía está en otro plano: la pantalla pinta algo en su lugar */
    draw(g, e, 1, [0, 0, 1920, 1080]); soften(c, 1, 1, near); soften(c, 2, 2, far);
  }

  F.frost = {
    /* e: lo que se desenfoca; null para volver a la pantalla nítida */
    show: function (s, e) {
      if (!near) { near = canvas(480, 270); far = canvas(480, 270); near.className = 'frost'; far.className = 'frost far'; }
      clearTimeout(off);
      if (!e) {
        near.classList.remove('on'); far.classList.remove('on');
        off = setTimeout(function () { [near, far].forEach(function (c) { if (c.parentNode) c.parentNode.removeChild(c); }); if (host) host.classList.remove('iced'); host = null; }, 420); return;
      }
      shoot(s, e);
      if (host !== e) { near.classList.remove('on'); far.classList.remove('on'); if (host) host.classList.remove('iced'); e.classList.add('iced'); e.appendChild(near); e.appendChild(far); host = e; }
      near.offsetWidth; near.classList.add('on'); far.classList.add('on');
    },
    /* Lo de detrás ha cambiado con el menú abierto */
    again: function (s) { if (host && near.classList.contains('on')) shoot(s, host); }
  };
})();
