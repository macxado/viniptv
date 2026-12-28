/* VINIPTV · piezas de interfaz: mando, listas virtuales, diálogos y riel. */
(function (F) {
  'use strict';
  var ui = F.ui = {}, el = F.el, add = F.add;

  var P = {
    qr: 'M3 3h8v8H3zm2 2v4h4V5zM13 3h8v8h-8zm2 2v4h4V5zM3 13h8v8H3zm2 2v4h4v-4zM13 13h3v3h-3zM18 13h3v3h-3zM15.500 15.500h3v3h-3zM13 18h3v3h-3zM18 18h3v3h-3z',
    mic: 'M12 2a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3zM5 11h2a5 5 0 0 0 10 0h2a7 7 0 0 1-6 6.900V22h-2v-4.100A7 7 0 0 1 5 11z',
    grip: 'M4 9h16v2H4zM4 13h16v2H4z', updown: 'M12 3l5 5-1.4 1.400L12 5.800 8.400 9.400 7 8zM12 21l-5-5 1.400-1.400L12 18.200l3.600-3.600L17 16z',
    search: 'M10 2a8 8 0 1 0 4.9 14.3l5.4 5.4 1.4-1.4-5.4-5.4A8 8 0 0 0 10 2zm0 2a6 6 0 1 1 0 12 6 6 0 0 1 0-12z',
    swap: 'M12 5.8L15.200 9l1.400-1.400L12 3 7.400 7.600 8.800 9zm0 12.400L8.800 15l-1.400 1.400L12 21l4.600-4.600-1.400-1.400z', tv: 'M2 4h20v13H2zm2 2v9h16V6zM8 19h8v2H8z', movie: 'M2 4h20v16H2zm2 2v2h2V6zm14 0v2h2V6zM8 6v12h8V6zM4 11v2h2v-2zm14 0v2h2v-2zM4 16v2h2v-2zm14 0v2h2v-2z',
    series: 'M6 2h12v2H6zM4 6h16v2H4zM2 10h20v12H2zm8 3v6l5-3z', gear: 'M10 2h4l.6 2.6 1.6.9 2.5-.8 2 3.5-1.9 1.8v2l1.9 1.8-2 3.5-2.5-.8-1.6.9L14 20h-4l-.6-2.600-1.6-.9-2.500.8-2-3.500 1.900-1.800v-2L3.300 8.200l2-3.500 2.500.8 1.600-.9zm2 6a3 3 0 1 0 0 6 3 3 0 0 0 0-6z',
    star: 'M12 2l3 6.600 7.100.8-5.300 4.800 1.500 7L12 17.600 5.700 21.200l1.500-7L1.900 9.400 9 8.600z', clock: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 2a8 8 0 1 1 0 16 8 8 0 0 1 0-16zm-1 3v6l5 3 1-1.700-4-2.300V7z',
    back: 'M12 4a8 8 0 1 1-7.700 10.200l1.900-.6A6 6 0 1 0 8 7.500L10.500 10H4V3.500l2.600 2.600A8 8 0 0 1 12 4zm-1 4h2v4l3 1.800-1 1.700-4-2.400z', play: 'M6 3l15 9-15 9z',
    volume: 'M3 9v6h4l5 5V4L7 9zm11.500-.8v7.600a4.200 4.200 0 0 0 0-7.600zM14.500 3.600v2.200a6.500 6.500 0 0 1 0 12.400v2.200a8.600 8.600 0 0 0 0-16.800z',
    cc: 'M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zm0 2v12h16V6zm2 6h5v2H6zm7 0h5v2h-5zm-7 3h8v1.800H6zm10 0h2v1.800h-2z',
    staro: 'M12 2l3 6.600 7.100.8-5.300 4.800 1.500 7L12 17.600 5.700 21.200l1.500-7L1.900 9.400 9 8.600zm0 4.700L10.300 10.400l-4 .5 3 2.700-.9 4 3.600-2.100 3.600 2.100-.9-4 3-2.700-4-.5z',
    list: 'M3 5h3v2.500H3zm5 0h13v2.500H8zM3 10.800h3v2.500H3zm5 0h13v2.500H8zM3 16.500h3V19H3zm5 0h13V19H8z', rew: 'M12 5v14L2.500 12zm10 0v14L12.500 12z', ffw: 'M12 5v14l9.500-7zM2 5v14l9.500-7z',
    pause: 'M6 4h4.500v16H6zm7.500 0H18v16h-4.500z', next: 'M4 4l11 8-11 8zm12 0h4v16h-4z', grid: 'M3 3h8v8H3zm2.200 2.200v3.600h3.600V5.200zM13 3h8v8h-8zm2.200 2.200v3.600h3.600V5.200zM3 13h8v8H3zm2.200 2.200v3.600h3.600v-3.600zM13 13h8v8h-8zm2.200 2.200v3.600h3.600v-3.600z',
    aspect: 'M2 4h20v16H2zm2 2v12h16V6zm2 2h5v2H8v3H6zm12 8h-5v-2h3v-3h2z',
    wifi: 'M12 4C7.700 4 3.800 5.700 1 8.500l2 2A12.700 12.700 0 0 1 12 6.800c3.500 0 6.700 1.400 9 3.700l2-2A15.500 15.500 0 0 0 12 4zm0 5.600c-2.700 0-5.200 1.100-7 2.900l2 2a7.100 7.100 0 0 1 10 0l2-2a9.900 9.900 0 0 0-7-2.900zm0 5.600c-1.200 0-2.300.5-3 1.300l3 3 3-3c-.7-.8-1.800-1.300-3-1.300z',
    cable: 'M9 2h6v6h-2v3h6v5h2v6h-6v-6h2v-3H7v3h2v6H3v-6h2v-5h6V8H9z',
    phone: 'M7 1h10a2 2 0 0 1 2 2v18a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V3a2 2 0 0 1 2-2zm0 3v14h10V4zm4 15.500v1.500h2v-1.500z',
    lock: 'M12 2a5 5 0 0 0-5 5v3H5v12h14V10h-2V7a5 5 0 0 0-5-5zm0 2a3 3 0 0 1 3 3v3H9V7a3 3 0 0 1 3-3z', spark: 'M9 4l1.900 5.100L16 11l-5.100 1.900L9 18l-1.900-5.100L2 11l5.100-1.900zM18 3l.9 2.100L21 6l-2.100.9L18 9l-.9-2.100L15 6l2.100-.9zM18 15l.9 2.100L21 18l-2.100.9L18 21l-.9-2.100L15 18l2.100-.9z',
    del: 'M8 5h13v14H8l-6-7zm3.400 3.200L10 9.600l2.400 2.400-2.400 2.400 1.400 1.400 2.400-2.400 2.400 2.400 1.400-1.400-2.400-2.400 2.400-2.400-1.400-1.400-2.400 2.400z',
    out: 'M4 3h9v2H6v14h7v2H4zM15.400 7l5 5-5 5-1.400-1.400 2.600-2.600H9v-2h7.600L14 8.400z',
    ball: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm0 2a8 8 0 1 1 0 16 8 8 0 0 1 0-16zM12 8.1L15.71 10.79L14.29 15.16L9.71 15.16L8.29 10.79zM12.75 8.3L12.75 3.9L11.25 3.9L11.25 8.3zM15.75 11.57L19.94 10.21L19.47 8.78L15.29 10.14zM13.57 15.43L16.15 18.99L17.37 18.11L14.78 14.55zM9.22 14.55L6.63 18.11L7.85 18.99L10.43 15.43zM8.71 10.14L4.53 8.78L4.06 10.21L8.25 11.57z',
    bell: 'M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2zm6-6v-5c0-3.070-1.640-5.640-4.500-6.320V4a1.500 1.500 0 0 0-3 0v.680C7.630 5.360 6 7.920 6 11v5l-2 2v1h16v-1z', table: 'M4 11h4v9H4zM10 4h4v16h-4zM16 8h4v12h-4z',
    home: 'M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z',
    checks: 'M22 7h-9v2h9zm0 8h-9v2h9zM5.500 11L2 7.500l1.400-1.400 2.100 2.100 4.200-4.200L11.100 5.400zm0 8L2 15.500l1.400-1.400 2.100 2.100 4.200-4.200 1.400 1.400z',
    place: 'M12 2a7 7 0 0 0-7 7c0 5.200 7 13 7 13s7-7.800 7-13a7 7 0 0 0-7-7zm0 9.500a2.500 2.500 0 1 1 0-5 2.500 2.500 0 0 1 0 5z',
    check: 'M9 16.200L4.800 12l-1.400 1.400L9 19 21 7l-1.400-1.400z',
    trash: 'M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6zM19 4h-3.500l-1-1h-5l-1 1H5v2h14z',
    info: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 15h-2v-6h2zm0-8h-2V7h2z',
    moon: 'M9 2c-1 0-2 .2-3 .5a10 10 0 0 1 0 19c1 .3 2 .5 3 .5A10 10 0 1 0 9 2z',
    key: 'M12.700 10A6 6 0 1 0 12.700 14H17v4h4v-4h2v-4zM7 14a2 2 0 1 1 0-4 2 2 0 0 1 0 4z',
    edit: 'M3 17.200V21h3.800L17.800 9.900l-3.700-3.700zM20.700 7a1 1 0 0 0 0-1.400l-2.300-2.300a1 1 0 0 0-1.400 0l-1.900 1.800 3.800 3.800z',
    refresh: 'M17.700 6.300A8 8 0 1 0 19.700 14h-2.100A6 6 0 1 1 16.200 7.800L13 11h7V4z',
    palette: 'M12 3a9 9 0 0 0 0 18c.8 0 1.500-.7 1.500-1.500 0-.4-.2-.7-.4-1-.2-.3-.4-.6-.4-1 0-.8.7-1.500 1.500-1.500H16a5 5 0 0 0 5-5c0-4.400-4-8-9-8zM6.500 12a1.500 1.500 0 1 1 0-3 1.500 1.500 0 0 1 0 3zm3-4a1.500 1.500 0 1 1 0-3 1.500 1.500 0 0 1 0 3zm5 0a1.500 1.500 0 1 1 0-3 1.500 1.500 0 0 1 0 3zm3 4a1.500 1.500 0 1 1 0-3 1.500 1.500 0 0 1 0 3z',
    hide: 'M12 6c3.800 0 7.200 2.100 8.800 5.500-.6 1.200-1.400 2.300-2.400 3.100l1.400 1.400c1.400-1.200 2.500-2.700 3.200-4.500C21.300 7.100 17 4 12 4c-1.300 0-2.500.2-3.600.6l1.600 1.600c.7-.1 1.300-.2 2-.2zM2 3.900l2.700 2.700A11.800 11.800 0 0 0 1 11.500C2.700 15.900 7 19 12 19c1.500 0 3-.3 4.300-.8l3.400 3.500 1.300-1.300L3.300 2.600zM9.500 11.400l2.600 2.600H12a2.500 2.500 0 0 1-2.500-2.500zM6.100 8l1.800 1.800a4.500 4.500 0 0 0 5.800 5.800l1 1A9.800 9.800 0 0 1 3.200 11.500 10 10 0 0 1 6.100 8z',
    plus: 'M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6z',
    close: 'M19 6.400L17.600 5 12 10.600 6.400 5 5 6.400l5.600 5.600L5 17.600 6.400 19l5.600-5.600 5.600 5.600 1.400-1.400-5.600-5.600z',
    top: 'M8 11h3v10h2V11h3l-4-4zM4 3v2h16V3z',
    bottom: 'M16 13h-3V3h-2v10H8l4 4zM4 19v2h16v-2z',
    user: 'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm0 2c-2.700 0-8 1.300-8 4v2h16v-2c0-2.700-5.300-4-8-4z',
    shield: 'M12 1L3 5v6c0 5.500 3.800 10.700 9 12 5.200-1.300 9-6.500 9-12V5zm-2 16l-4-4 1.400-1.400 2.600 2.600 6.600-6.600L18 9z',
    err: 'M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 15h-2v-2h2zm0-4h-2V7h2z',
    chev: 'M15.500 4.500L8 12l7.500 7.500 2-2L12 12l5.500-5.500z'
  };
  ui.icon = function (n) {
    var s = document.createElementNS('http://www.w3.org/2000/svg', 'svg'), p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    s.setAttribute('viewBox', '0 0 24 24'); p.setAttribute('d', P[n] || P.tv); p.setAttribute('fill-rule', 'evenodd'); s.appendChild(p); return s;
  };

  /* ---- Logo ---- */
  /* v: 'icon' (solo el símbolo), 'word' (solo el nombre) o 'full'. h: altura del símbolo; en 'word', la de las letras. Trazos únicos: el color lo pone el tema (.lgo en app.css y look.js) */
  var LG = {
    sy: 'M0 31.4A31.4 31.4 0 0 1 47.17 4.25L224.37 107.2A31.4 31.4 0 0 1 224.37 161.5L47.17 264.45A31.4 31.4 0 0 1 0 237.3ZM33 94.9L71.8 158.6L110.6 94.9ZM131.6 94.9L82.7 174.9L103.2 208.1L171 94.9Z',
    wd: 'M312.4 74.8L335.9 74.8L381.9 163.2L427.9 74.8L451.4 74.8L389 195.15L374.8 195.15ZM494.4 74.8L516 74.8L516 195.15L494.4 195.15ZM574.4 74.8L590.2 74.8L672.2 157.4L672.2 74.8L693.5 74.8L693.5 195.15L680.6 195.15L595.5 109.6L595.5 195.15L574.4 195.15ZM751.9 74.8L773.5 74.8L773.5 195.15L751.9 195.15ZM831.5 74.8L901.9 74.8A38.1 38.1 0 0 1 901.9 151L852.6 151L852.6 195.15L831.5 195.15ZM852.6 92.7L852.6 133.6L898.8 133.6A20.45 20.45 0 0 0 898.8 92.7ZM972.1 74.8L1080.4 74.8L1080.4 92.65L1037.1 92.65L1037.1 195.15L1016 195.15L1016 92.65L972.1 92.65ZM1107.8 74.8L1131.3 74.8L1177.3 163.2L1223.3 74.8L1246.8 74.8L1184.4 195.15L1170.2 195.15Z'
  }, LB = { icon: [0, 0, 240, 268.7], word: [312.4, 74.8, 934.4, 120.35], full: [0, 0, 1246.8, 268.7] };
  ui.mark = function (v, h, cls) {
    var NS = 'http://www.w3.org/2000/svg', s = document.createElementNS(NS, 'svg'), b = LB[v];
    s.setAttribute('class', 'lgo' + (cls ? ' ' + cls : '')); s.setAttribute('viewBox', b.join(' ')); s.setAttribute('width', Math.round(h * b[2] / b[3])); s.setAttribute('height', h);
    ['sy', 'wd'].forEach(function (k) { if (v === (k === 'sy' ? 'word' : 'icon')) return; var p = document.createElementNS(NS, 'path'); p.setAttribute('class', k); p.setAttribute('d', LG[k]); s.appendChild(p); });
    return s;
  };
  /* Entrada: el símbolo aparece en el centro, se aparta y el nombre sale de detrás. La app carga mientras tanto; cualquier tecla la salta */
  var intro = null;
  ui.intro = function () {
    var g = el('div', 'g'), w = el('div', 'w'), lite = F.store.set().fx === 'lite';
    intro = el('div', 'fill bg' + (lite ? ' lite' : '')); intro.id = 'intro'; w.appendChild(ui.mark('word', 67)); g.appendChild(ui.mark('icon', 150)); g.appendChild(w); intro.appendChild(g); document.getElementById('app').appendChild(intro);
    /* Se cuenta desde que se ha pintado: el arranque de una TV lenta no se come la animación */
    requestAnimationFrame(function () { requestAnimationFrame(function () { if (!intro) return; intro.classList.add('go'); setTimeout(function () { if (intro) intro.classList.add('out'); }, lite ? 700 : 1500); setTimeout(ui.introEnd, lite ? 950 : 1800); }); }); setTimeout(ui.introEnd, 6000);
  };
  ui.introEnd = function () { if (!intro) return false; intro.parentNode.removeChild(intro); intro = null; return true; };

  /* ---- Mando ---- */
  var K = { 37: 'left', 38: 'up', 39: 'right', 40: 'down', 13: 'ok', 10009: 'back', 27: 'back', 8: 'back', 427: 'chup', 428: 'chdn', 33: 'chup', 34: 'chdn', 403: 'red', 404: 'green', 405: 'yellow', 406: 'blue', 457: 'info', 458: 'guide', 10073: 'chlist', 10190: 'prech', 415: 'play', 19: 'pause', 10252: 'playpause', 413: 'stop', 417: 'ff', 412: 'rw', 10233: 'next', 10232: 'prev', 10182: 'exit' };
  var REG = ['MediaPlayPause', 'MediaPlay', 'MediaPause', 'MediaStop', 'MediaRewind', 'MediaFastForward', 'MediaTrackPrevious', 'MediaTrackNext', 'ChannelUp', 'ChannelDown', 'ChannelList', 'PreviousChannel', 'ColorF0Red', 'ColorF1Green', 'ColorF2Yellow', 'ColorF3Blue', 'Info', 'Guide', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9'];
  var editing = null, holdT = 0, held = false, down = false;
  function name(c) { return c >= 48 && c <= 57 ? 'n' + (c - 48) : c >= 96 && c <= 105 ? 'n' + (c - 96) : K[c]; }

  ui.initKeys = function () {
    REG.forEach(function (k) { try { tizen.tvinputdevice.registerKey(k); } catch (e) {} });
    document.addEventListener('keydown', function (e) {
      if (editing) {
        if (e.keyCode === 13 || e.keyCode === 65376) { e.preventDefault(); down = false; held = true; editing(true); }
        else if (e.keyCode === 65385 || e.keyCode === 10009 || e.keyCode === 27) { e.preventDefault(); editing(false); }
        return;
      }
      var k = name(e.keyCode); if (!k) return;
      e.preventDefault();
      if (ui.introEnd()) return;
      if (k === 'back' && e.repeat) return;  /* mantenerlo pulsado no debe abrir y cerrar el aviso de salida */
      if (k === 'ok') {                     /* corta = aceptar, larga = opciones */
        if (down) return;
        down = true; held = false;
        holdT = setTimeout(function () { held = true; send('hold'); }, 650);
        return;
      }
      send(k, e.repeat);
    });
    document.addEventListener('keyup', function (e) {
      if (e.keyCode !== 13) return;
      clearTimeout(holdT);
      var go = down && !held; down = false; held = false;
      if (go && !editing) send('ok');
    });
  };
  function send(k, rep) {
    try {
      if (stack.length) { stack[stack.length - 1].key(k, rep); return; }
      if (rail.open) { rail.key(k); return; }
      if (F.app.screen) F.app.screen.key(k, rep); else if (k === 'back') F.app.askExit();
    } catch (e) { F.log('Tecla ' + k, e); }
  }
  ui.send = send;
  ui.edit = function (input, done) {
    var before = input.value;
    editing = function (ok) { editing = null; input.blur(); if (!ok) input.value = before; done(ok); };
    input.readOnly = false; input.focus();
    try { input.setSelectionRange(input.value.length, input.value.length); } catch (e) {}
  };
  ui.editing = function () { return !!editing; };

  /* Logo con las letras adaptadas al fondo: «light», sobre claro. Se baja aparte porque una imagen de otro servidor no deja leer sus píxeles; si algo falla, el original. */
  var inked = {}, inkN = 0;
  function clear(u, light, cb) {
    var key = (light ? '1' : '0') + u; if (inked[key]) return cb(inked[key]);
    function done(v) { if (inkN++ > 400) { inked = {}; inkN = 0; } inked[key] = v; cb(v); }
    function fail() { done(u); }
    var x = new XMLHttpRequest();
    try { x.open('GET', u, true); } catch (e) { return fail(); }
    x.responseType = 'blob'; x.timeout = 12000; x.onerror = x.ontimeout = fail;
    x.onload = function () {
      if (x.status >= 400 || !x.response || x.response.size > 4e6) return fail();
      var r = new FileReader(); r.onerror = fail;
      r.onload = function () {
        var i = new Image(); i.onerror = fail;
        i.onload = function () {
          try {
            var k = Math.min(1, 256 / Math.max(i.naturalWidth, i.naturalHeight)), c = el('canvas'), g = c.getContext('2d'), d;
            c.width = Math.max(1, Math.round(i.naturalWidth * k)); c.height = Math.max(1, Math.round(i.naturalHeight * k)); g.drawImage(i, 0, 0, c.width, c.height);
            d = g.getImageData(0, 0, c.width, c.height); if (!F.ink(d.data, c.width, c.height, light)) return done(u);
            g.putImageData(d, 0, 0); done(c.toDataURL());
          } catch (e) { fail(); }
        };
        i.src = r.result;
      };
      r.readAsDataURL(x.response);
    };
    x.send();
  }

  /* ---- Logos: se piden cuando la lista se detiene ---- */
  var bad = {}, pend = [], imgT = 0;
  /* Sobre el vídeo (night), siempre la de fondo oscuro */
  ui.logo = function (cls) { var d = el('div', 'lg' + (cls ? ' ' + cls : '')), t = el('span'); d.appendChild(t); d.t = t; d.poster = cls === 'poster'; d.night = cls === 'night'; return d; };
  ui.setLogo = function (d, url, nameTxt) {
    var day = !d.poster && !d.night && document.body.classList.contains('day');
    if (d.u === url && d.nm === nameTxt && d.day === day) return;
    d.day = day; d.u = url; d.nm = nameTxt; d.t.textContent = F.initials(nameTxt);
    if (d.im) { d.im.onload = d.im.onerror = null; d.removeChild(d.im); d.im = null; } d.classList.remove('has');
    if (!url || bad[url]) return;
    pend.push(d); clearTimeout(imgT); imgT = setTimeout(flush, 140);
  };
  function flush() {
    var l = pend; pend = []; l = l.map(function (d) { return { d: d, on: !!d.offsetParent }; });          /* primero se mira y después se toca: mezclarlo obliga a recolocar la pantalla con cada logo */
    l.forEach(function (x) {
      var d = x.d; if (d.im || !d.u || bad[d.u] || !x.on) { if (d.u && !d.im && !x.on) d.u = null; return; }
      var i = new Image(), u = d.u;
      i.style.visibility = 'hidden';
      i.onload = function () { i.style.visibility = ''; if (d.im === i) d.classList.add('has'); };          /* sin ficha detrás, las iniciales se verían bajo el logo */
      i.onerror = function () { bad[u] = 1; if (d.im === i) { d.removeChild(i); d.im = null; } };
      d.im = i; d.appendChild(i); F.wire.img(u, function (w) { if (d.im !== i) return; if (!w) { d.removeChild(i); d.im = null; d.u = null; } else if (d.poster) i.src = w; else clear(w, d.day, function (v) { if (d.im === i) i.src = v; }); });
    });
  }

  /* Icono de reproducción en el canal que se está viendo */
  ui.setOn = function (n, on) { if (!n.firstChild) n.appendChild(ui.icon('play')); F.show(n, on); };
  /* Para qué sirve mantener pulsado OK en esta pantalla */
  ui.tip = function (t) { var d = el('div', 'tip'); add(d, el('b', null, 'OK'), document.createTextNode('Mantén pulsado para ' + t)); return d; };
  ui.star = function () { var d = el('div', 'fv'); d.appendChild(ui.icon('star')); F.show(d, false); return d; };

  /* Candado de lo bloqueado con PIN */
  ui.lock = function () { var d = el('div', 'lk'); d.appendChild(ui.icon('lock')); F.show(d, false); return d; };

  /* ---- Lista/rejilla virtual ---- */
  ui.VList = function (o) {
    var self = this, e = this.el = el('div', 'vl'), rows = Math.ceil(o.h / o.ih), cols = o.cols || 1, nodes = [], i, n;
    var fit = Math.max(1, Math.floor(o.h / o.ih));
    e.style.cssText = 'left:' + o.x + 'px;top:' + o.y + 'px;width:' + o.w + 'px;height:' + o.h + 'px';
    this.items = []; this.i = 0; this.top = 0; this.fit = fit; this.cols = cols;
    for (i = 0; i < rows * cols; i++) {
      n = el('div', 'c ' + (o.cls || ''));
      n.style.cssText = 'left:' + (i % cols) * (o.w / cols) + 'px;top:' + Math.floor(i / cols) * o.ih + 'px;width:' + (o.w / cols - (o.gapx || 0)) + 'px;height:' + (o.ih - (o.gap === undefined ? 6 : o.gap)) + 'px';
      o.make(n); e.appendChild(n); nodes.push(n);
    }
    /* Al desplazarse, las filas ya pintadas cambian de sitio y solo se rellena lo nuevo: sus logos no se vuelven a cargar */
    var drawn = 0, had = null;
    function roll(d) {
      var m = Math.abs(d) * cols, l; if (!m || m >= nodes.length) return;
      if (d > 0) { l = nodes.splice(0, m); l.forEach(function (x) { e.appendChild(x); }); nodes = nodes.concat(l); }
      else { l = nodes.splice(-m, m); l.slice().reverse().forEach(function (x) { e.insertBefore(x, e.firstChild); }); nodes = l.concat(nodes); }
      l.forEach(function (x) { x.classList.remove('mvu'); x.classList.remove('mvd'); });          /* si no, al cambiar de sitio repetiría la animación de mover (order.js) */
      nodes.forEach(function (x, j) { x.style.top = Math.floor(j / cols) * o.ih + 'px'; });
    }
    this.draw = function () {
      if (had === self.items) roll(self.top - drawn); had = self.items; drawn = self.top;
      for (var j = 0; j < nodes.length; j++) {
        var k = self.top * cols + j, it = self.items[k];
        F.show(nodes[j], it !== undefined);          /* 0 también es un elemento: «Hoy» */
        if (it !== undefined) { F.toggle(nodes[j], 'sel', k === self.i); o.fill(nodes[j], it, k); }
      }
    };
    function sel() { for (var j = 0; j < nodes.length; j++) F.toggle(nodes[j], 'sel', self.top * cols + j === self.i); }
    this.set = function (items, idx) { self.items = items; self.i = F.clamp(idx || 0, 0, Math.max(0, items.length - 1)); place(true); self.draw(); };
    /* Mismos elementos u otros, sin recentrar */
    this.sync = function (items, idx) { self.items = items; self.i = F.clamp(idx || 0, 0, Math.max(0, items.length - 1)); place(); self.draw(); };
    function place(center) {
      var r = Math.floor(self.i / cols), tot = Math.ceil(self.items.length / cols), t = self.top;
      if (center) t = r - Math.floor(fit / 2); else if (r < t) t = r; else if (r >= t + fit) t = r - fit + 1;
      t = F.clamp(t, 0, Math.max(0, tot - fit)); var ch = t !== self.top; self.top = t; return ch;
    }
    this.go = function (idx) {
      idx = F.clamp(idx, 0, self.items.length - 1);
      if (idx === self.i || !self.items.length) return false;
      self.i = idx; if (place()) self.draw(); else sel(); return true;
    };
    this.move = function (d) {                /* d en filas */
      var t = self.i + d * cols, last = self.items.length - 1;
      if (t < 0) return false;
      if (t > last) { if (Math.floor(self.i / cols) >= Math.floor(last / cols)) return false; t = last; }
      return self.go(t);
    };
    this.side = function (d) { var c = self.i % cols; return d < 0 ? c > 0 && self.go(self.i - 1) : c < cols - 1 && self.go(self.i + 1); };
    this.page = function (d) { return self.go(self.i + d * fit * cols); };
    this.focus = function (on) { F.toggle(e, 'foc', on); self.foc = on; };
    this.cur = function () { return self.items[self.i]; };
    this.node = function (k) { return nodes[k - self.top * cols]; };
  };

  /* ---- Foco por geometría para pantallas con botones ---- */
  ui.Focus = function (box, scroll) {
    var self = this;
    this.cur = null;
    this.all = function () { return Array.prototype.filter.call(box.querySelectorAll('.f'), function (n) { return n.offsetParent; }); };
    this.set = function (n) { if (self.cur) self.cur.classList.remove('sel'); self.cur = n; if (n) { n.classList.add('sel'); see(n); } };
    function see(n) {
      if (!scroll) return;
      var a = n.getBoundingClientRect(), b = scroll.getBoundingClientRect();
      if (self.all()[0] === n) scroll.scrollTop = 0;
      else if (a.bottom > b.bottom - 20) scroll.scrollTop += a.bottom - b.bottom + 60;
      else if (a.top < b.top + 50) scroll.scrollTop -= b.top - a.top + 60;
    }
    this.off = function () { if (self.cur) self.cur.classList.remove('sel'); };
    this.on = function () { if (!self.cur || !box.contains(self.cur)) self.cur = self.all()[0]; self.set(self.cur); };
    this.move = function (dir) {
      var c = self.cur; if (!c) return false;
      var a = c.getBoundingClientRect(), best = null, bd = 1e9, ax = (a.left + a.right) / 2, ay = (a.top + a.bottom) / 2;
      self.all().forEach(function (n) {
        if (n === c) return;
        var b = n.getBoundingClientRect(), bx = (b.left + b.right) / 2, by = (b.top + b.bottom) / 2, d;
        if (dir === 'up' || dir === 'down') {
          if (dir === 'up' ? b.bottom > a.top + 8 : b.top < a.bottom - 8) return;
          var gapx = Math.max(0, b.left - a.right, a.left - b.right);
          d = Math.abs(by - ay) * 4 + gapx * 2 + Math.abs(b.left - a.left) * 0.2;
        } else {
          if (dir === 'left' ? b.right > a.left + 8 : b.left < a.right - 8) return;
          if (b.bottom < a.top + 4 || b.top > a.bottom - 4) return;
          d = Math.abs(bx - ax);
        }
        if (d < bd) { bd = d; best = n; }
      });
      if (best) self.set(best);
      return !!best;
    };
    this.key = function (k) { if (k === 'ok') { if (self.cur && self.cur.act) self.cur.act(); return true; } return /^(up|down|left|right)$/.test(k) && self.move(k); };
  };
  ui.btn = function (text, act, cls) { var b = el('div', 'btn f' + (cls ? ' ' + cls : ''), text); b.act = act; return b; };

  /* Salida breve: una copia se desvanece mientras el original ya está cerrado y el mando sigue respondiendo */
  ui.bye = function (n) {
    if (!n || !n.parentNode || n.style.display === 'none' || !document.body.classList.contains('full')) return;
    var c = n.cloneNode(true), a = n.querySelectorAll('canvas'), b = c.querySelectorAll('canvas'), i; for (i = 0; i < a.length; i++) if (a[i].width) b[i].getContext('2d').drawImage(a[i], 0, 0); c.classList.add('bye'); n.parentNode.insertBefore(c, n.nextSibling); setTimeout(function () { if (c.parentNode) c.parentNode.removeChild(c); }, 180);
  };

  /* ---- Diálogos ---- */
  var stack = [];
  ui.push = function (o) { stack.push(o); document.getElementById('app').appendChild(o.el); ui.soft(); };
  ui.pop = function (o) { var i = stack.indexOf(o); if (i >= 0) { stack.splice(i, 1); ui.bye(o.el); if (o.el.parentNode) o.el.parentNode.removeChild(o.el); ui.soft(); } };
  ui.modal = function () { return stack.length > 0; };
  ui.shut = function () { while (stack.length) ui.pop(stack[stack.length - 1]); };
  /* Con un menú o un diálogo abiertos, la pantalla de detrás se desenfoca en los temas translúcidos (frost.js). El reproductor no: el vídeo está en otro plano.
     Con los grupos abiertos (s.over) lo desenfocado es siempre s.body, aunque se pase al menú principal o a un diálogo: cambiar de capa se vería como un salto */
  var blurred = null, faded = null;
  ui.soft = function () {
    var s = F.app && F.app.screen, k = document.body.classList, e = !s || s.video || !k.contains('blur') || !k.contains('th-glass') ? null : s.over ? s.body : ui.rail.open || stack.length ? s.el : null, f = s && s.over && stack.length ? s.over : null;
    if (faded !== f) { if (faded) faded.classList.remove('faint'); if (f) f.classList.add('faint'); faded = f; }
    if (e !== blurred) { blurred = e; F.frost.show(s, e); }
  };

  /* Matiz a medida: izquierda y derecha lo mueven y la app cambia a la vez */
  ui.hue = function (h, put, undo) {
    var L = F.look, m = el('div', 'modal'), d = el('div', 'dlg'), b = el('div', 'hue'), k = el('i'), o = { el: m }, was = h, i, st = [];
    for (i = 0; i <= 36; i++) st.push(L.hex(L.tone(62, 46, i * 10)));
    b.style.background = 'linear-gradient(to right,' + st.join(',') + ')'; b.appendChild(k); add(d, el('h2', null, 'Color a medida'), b, el('p', null, 'Izquierda y derecha para ajustar. OK para guardar.')); m.appendChild(d);
    function draw() { k.style.left = h / 359 * 756 + 'px'; k.style.background = L.hex(L.tone(62, 46, h)); }
    o.key = function (x) { if (x === 'left' || x === 'right') { h = (h + (x === 'left' ? 352 : 8)) % 360; draw(); put(h); } else if (x === 'ok') { if (h === was) put(h); ui.pop(o); } else if (x === 'back') { ui.pop(o); undo(); } };
    draw(); ui.push(o); d.style.top = Math.round((1080 - d.offsetHeight) / 2) + 'px'; return o;
  };
  /* Tres formas, según lo que lleve: un menú de acciones (casi todas con icono «ic») es una cuadrícula de botones; si todas llevan muestra («art»), tarjetas;
     y si no, cada opción en su propio botón, con una marca en la elegida («cur»). part: título de grupo encima. wide: a todo lo ancho. logo: [dirección, nombre] en lugar de icono */
  ui.choose = function (title, opts, text, onBack) {
    var m = el('div', 'modal'), d = el('div', 'dlg'), box = el('div', 'opts'), o = { el: m }, at = 0, art = opts.every(function (x) { return x.art; }), n = opts.filter(function (x) { return x.ic || x.logo || x.crest; }).length, grid = !art && n > 2 && n >= opts.length - 1, few = !art && !grid && opts.length < 4 && !opts.some(function (x) { return x.cur || x.v || x.dot; });
    var tx = text ? el('p', null, text) : null; add(d, el('h2', null, title), tx, box);
    if (art) { d.classList.add(opts.length > 6 ? 'xxl' : 'xl'); box.className = 'opts ar n' + (opts.length > 6 ? 4 : opts.length === 4 ? 2 : Math.min(3, opts.length)); } else if (grid) { d.classList.add('xl'); box.className = 'opts gr'; } else if (few) box.className = 'opts few';
    var ns = opts.map(function (x, i) {
      var n = el('div', 'o' + (x.cur ? ' cur' : '') + (x.bad ? ' bad' : '') + (x.main ? ' main' : '') + (x.wide ? ' wide' : '')), t = el('div', 't'), q; if (x.part) box.appendChild(el('div', 'pt', x.part));
      if (art) n.appendChild(x.art); else if (x.crest) { n.appendChild(x.crest); n.classList.add('i'); } else if (x.logo) { q = ui.logo(); n.appendChild(q); setTimeout(function () { ui.setLogo(q, x.logo[0], x.logo[1]); }, 0); n.classList.add('i'); } else if (x.ic) { n.appendChild(ui.icon(x.ic)); n.classList.add('i'); }
      if (x.v && !grid) n.appendChild(el('span', 'v', x.v)); if (x.dot) { q = el('i', 'dot'); q.style.background = x.dot; n.appendChild(q); } if (x.cur && !grid) { q = ui.icon('check'); q.setAttribute('class', 'ok'); n.appendChild(q); }
      add(t, el('b', 'cut' + (x.v && grid ? ' up' : ''), x.n), x.v && grid ? el('small', 'cut', x.v) : null); n.appendChild(t); if (x.cur) at = i; box.appendChild(n); return n; });
    m.appendChild(d);
    function sel(i) {
      ns[at].classList.remove('sel'); at = i; ns[at].classList.add('sel');
      var n = ns[at], y = n.offsetTop, h = n.offsetHeight; if (i < 2) y = 0;
      if (y < box.scrollTop) box.scrollTop = y; else if (y + h > box.scrollTop + box.clientHeight) box.scrollTop = y + h - box.clientHeight;
    }
    /* El botón más cercano en esa dirección */
    function near(k) {
      var c = ns[at], x = c.offsetLeft + c.offsetWidth / 2, best = -1, bd = 1e9, up = k === 'up', ver = up || k === 'down';
      ns.forEach(function (n, i) {
        var dx = n.offsetLeft + n.offsetWidth / 2 - x, dy = n.offsetTop - c.offsetTop, q; if (i === at) return;
        if (ver) { if (up ? dy >= 0 : dy <= 0) return; q = Math.abs(dy) * 10 + (n.offsetLeft < x && n.offsetLeft + n.offsetWidth > x ? 0 : Math.abs(dx)); } else { if (Math.abs(dy) > 20 || (k === 'left' ? dx >= 0 : dx <= 0)) return; q = Math.abs(dx); }
        if (q < bd) { bd = q; best = i; }
      });
      return best;
    }
    o.key = function (k) {
      /* Un texto que no cabe se desplaza: abajo hasta el final y luego pasa de botón; arriba, al revés */
      if (tx && (k === 'down' ? tx.scrollTop + tx.clientHeight < tx.scrollHeight - 2 : k === 'up' && tx.scrollTop > 0 && near(k) < 0)) { tx.scrollTop += k === 'down' ? 152 : -152; return; }
      if (k === 'up' || k === 'down' || k === 'left' || k === 'right') { var i = near(k); if (i < 0 && !art && (k === 'up' || k === 'down')) i = k === 'up' ? ns.length - 1 : 0; if (i >= 0) sel(i); }
      else if (k === 'back') { ui.pop(o); if (onBack) onBack(); }
      else if (k === 'ok') { ui.pop(o); if (opts[at].act) opts[at].act(); }
    };
    F.show(document.getElementById('toast'), false);          /* un aviso anterior taparía las opciones */
    ui.push(o); ui.mid(o); sel(at);
    return o;
  };
  /* Centra otra vez el diálogo, si ha cambiado de tamaño. cls: clases de más */
  ui.mid = function (o, cls) { var d = o.el.firstChild; if (cls) d.className += ' ' + cls; d.style.top = Math.max(36, (1080 - d.offsetHeight) / 2) + 'px'; return o; };
  /* Datos en dos columnas, sin nada que elegir. l: [[nombre, valor]] */
  ui.facts = function (title, l) { var o = ui.choose(title, [{ n: 'Cerrar' }]), d = o.el.firstChild, t = el('div', 'facts'); l.forEach(function (x) { var r = el('div', 'fr'); add(r, el('span', 'cut', x[0]), el('b', 'cut', x[1])); t.appendChild(r); }); d.insertBefore(t, d.lastChild); return ui.mid(o, 'read'); };
  /* Texto largo con un solo botón */
  ui.read = function (title, text) { return ui.mid(ui.choose(title, [{ n: 'Cerrar' }], text), 'read news'); };
  ui.prompt = function (title, value, text, done) {
    var m = el('div', 'modal'), d = el('div', 'dlg'), fl = el('div', 'fld edit'), w = el('div', 'in sel'), inp = el('input'), o = { el: m, key: F.noop };
    inp.type = 'text'; inp.value = value || ''; w.appendChild(inp); fl.appendChild(w);
    add(d, el('h2', null, title), text ? el('p', null, text) : null, fl); m.appendChild(d); d.style.top = '120px';
    ui.push(o);
    ui.edit(inp, function (ok) { ui.pop(o); if (ok) done(inp.value.trim()); });
  };
  var tT = 0;
  ui.toast = function (t, ms) {
    var e = document.getElementById('toast'); F.clear(e).appendChild(el('div', null, t)); F.show(e, true);
    clearTimeout(tT); tT = setTimeout(function () { F.show(e, false); }, ms || 3200);
  };

  /* ---- Efectos ---- */
  ui.fx = function () { var f = F.store.set().fx, t = F.player.tizen(), full = f === 'full' || (f === 'auto' && (!t || t >= 5)); F.toggle(document.body, 'full', full); F.toggle(document.body, 'blur', full && F.store.set().blur !== false); F.look.apply(); ui.soft(); if (blurred) F.frost.again(F.app.screen); };
  /* Ambiente: la carátula se reduce a 12x7 y se amplía por pasos. Da un desenfoque enorme sin coste. */
  ui.Ambient = function (parent) {
    var a = [0, 1].map(function () { var c = el('canvas', 'amb'); c.width = 192; c.height = 108; parent.appendChild(c); return c; }), at = 0, last = null;
    parent.appendChild(el('div', 'shade'));
    this.show = function (img) {
      if (!img || !img.naturalWidth) { if (!img) { a[0].classList.remove('on'); a[1].classList.remove('on'); last = null; } return; }
      if (img.src === last) return; last = img.src;
      var c = a[at = 1 - at], t = el('canvas'), g, w = 12, h = 7, p = img, n;
      try {
        while (w <= 96) { n = el('canvas'); n.width = w; n.height = h; g = n.getContext('2d'); g.drawImage(p, 0, 0, w, h); p = n; w *= 2; h *= 2; }
        g = c.getContext('2d'); g.drawImage(p, 0, 0, 192, 108); c.classList.add('on'); a[1 - at].classList.remove('on');
      } catch (e) { last = null; }
    };
  };

  /* ---- Perfiles: la inicial sobre un tono apagado ---- */
  ui.TINTS = [['Arcilla', '#8f5a48'], ['Salvia', '#5f7360'], ['Pizarra', '#4d6475'], ['Arena', '#8a744e'], ['Vino', '#7a434c'], ['Ceniza', '#625d56']];
  /* Tarjeta de perfil: su tono, más vivo arriba y casi apagado abajo */
  ui.pcard = function (p) {
    var L = F.look, c = L.lch(L.parse((ui.TINTS[p.c] || ui.TINTS[0])[1])), d = el('div', 'face pcard', F.initials(p.n).charAt(0));
    d.style.backgroundImage = 'linear-gradient(145deg,' + L.hex(L.tone(c[0] + 9, c[1] * 1.7, c[2])) + ',' + L.hex(L.tone(c[0] - 21, c[1] * 1.1, c[2])) + ')'; return photo(d, p);
  };
  function photo(d, p) { var v = F.store.photo(p.id), i; if (v) { i = el('img'); i.src = 'data:image/jpeg;base64,' + v; d.appendChild(i); } return d; }
  ui.face = function (p) { var d = el('div', 'face', F.initials(p.n).charAt(0)); d.style.backgroundColor = (ui.TINTS[p.c] || ui.TINTS[0])[1]; return photo(d, p); };

  /* ---- Riel ---- */
  var rail = ui.rail = { open: false }, its = [], ri = 0, sc, brand, mine;
  var R = [['home', 'Inicio', 'home'], ['tv', 'Directo', 'tv'], ['movie', 'Películas', 'movie'], ['series', 'Series', 'series'], ['football', 'Fútbol', 'ball'], ['search', 'Buscar', 'search'], ['settings', 'Ajustes', 'gear'], ['who', 'Perfil', '']];
  rail.init = function () {
    var r = rail.el = document.getElementById('rail'); brand = el('div', 'brand'); brand.appendChild(ui.mark('icon', 52)); brand.appendChild(ui.mark('full', 52));
    mine = el('div', 'mine'); add(mine, el('span', 'cut'), ui.icon('swap')); brand.appendChild(ui.mark('icon', 66, 'b1')); brand.appendChild(ui.mark('word', 23, 'b2')); brand.appendChild(mine);
    sc = el('div'); sc.id = 'scrim'; F.show(sc, false); r.parentNode.insertBefore(sc, r); r.parentNode.insertBefore(brand, r);
    R.forEach(function (x) { var n = el('div', 'it'); add(n, x[2] ? ui.icon(x[2]) : ui.face(F.store.profile()), el('span', 'cut', x[1])); n.id_ = x[0]; r.appendChild(n); its.push(n); });
    rail.refresh();
  };
  function item(id) { return its.filter(function (n) { return n.id_ === id; })[0]; }
  rail.refresh = function () {
    var k = F.src.kinds, p = F.store.profile(), w = item('who'); F.show(item('home'), F.store.set().home); F.show(item('movie'), k.movie); F.show(item('series'), k.series); F.show(item('football'), F.store.set().football); F.show(w, F.store.many()); F.toggle(rail.el, 'who', F.store.many());
    /* Con varias listas, el logo del menú también se elige: abre el panel para cambiar de lista */
    var ls = many(), pl = F.src.pl || F.store.active(); F.toggle(brand, 'pick', ls); F.toggle(brand, 'named', ls && !!F.store.set().listName); mine.firstChild.textContent = pl ? pl.name : ''; if (!ls && ri < 0) ri = 0;
    w.replaceChild(ui.face(p), w.firstChild); w.lastChild.textContent = p.n;
    place();
  };
  function many() { return F.store.set().playlists.length > 1; }
  /* Mide lo que ocupan sus botones y queda centrado. Abierto lleva dentro el logo y separa el perfil con un filete */
  function place() {
    var on = rail.open, y = on ? 164 : 8, t;
    its.forEach(function (n, i) { if (n.style.display === 'none') return; if (on && n.id_ === 'who') y += 37; n.style.top = y + 'px'; y += on ? 92 : 80; });
    if (on) y += 24; t = Math.round((1080 - y) / 2 + (on ? 0 : 30));
    rail.el.style.height = y + 'px'; rail.el.style.top = t + 'px'; brand.style.top = on ? t + (many() ? 24 : 58) + 'px' : ''; brand.style.left = on ? (many() ? 80 : 104) + 'px' : '';
  }
  F.on('source', function () { if (rail.el) rail.refresh(); });
  rail.mark = function (id) { its.forEach(function (n, i) { F.toggle(n, 'on', n.id_ === id); if (n.id_ === id) ri = i; }); };
  rail.show = function (on) { F.show(rail.el, on); F.show(brand, on); rail.away(on && !!F.app.screen.over); };
  /* Los grupos de la guía ocupan el sitio de los iconos */
  rail.away = function (on) { F.toggle(rail.el, 'away', on); F.toggle(brand, 'away', on); };
  /* swp: se cambia con el panel de grupos en el mismo sitio, sin desplazarse */
  function swp(on) { F.toggle(rail.el, 'swp', on); F.toggle(brand, 'swp', on); }
  rail.enter = function () { var o = !!F.app.screen.over; swp(o); rail.open = true; F.toggle(rail.el, 'open', true); F.toggle(brand, 'open', true); F.show(sc, !o); place(); paint(); ui.soft(); };
  rail.leave = function (back) { if (rail.open) { swp(!!back && !!F.app.screen.over); ui.bye(sc); ui.bye(rail.el); ui.bye(brand); } rail.open = false; F.toggle(rail.el, 'open', false); F.toggle(brand, 'open', false); F.show(sc, false); place(); ui.soft(); };
  function paint() { its.forEach(function (n, i) { F.toggle(n, 'sel', i === ri); }); F.toggle(brand, 'sel', ri < 0); }
  function step(d) { var i = ri + d; while (its[i] && its[i].style.display === 'none') i += d; if (its[i] || i < 0 && many()) { ri = Math.max(i, -1); paint(); } }
  rail.key = function (k) {
    if (k === 'up') step(-1); else if (k === 'down') step(1);
    else if (k === 'right') { rail.leave(true); if (F.app.screen.railBack) F.app.screen.railBack(); rail.mark(F.app.screen.rail); }
    else if (k === 'back') { if (F.store.set().home && F.app.screen.rail !== 'home') { rail.leave(); F.app.go('home'); } else F.app.askExit(); }
    else if (k === 'ok' && ri < 0) F.app.lists();
    else if (k === 'ok') { var id = its[ri].id_; rail.leave(id === F.app.screen.rail); if (id === F.app.screen.rail) { if (F.app.screen.railBack) F.app.screen.railBack(); } else F.app.go(id); }
  };
})(window.F);
