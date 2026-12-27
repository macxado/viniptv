/* VINIPTV · PIN del control parental. Mismas reglas que android/…/data/Parental.kt.
   Protege los grupos y canales bloqueados, la salida de un perfil infantil y, si se quiere, Ajustes. Son cuatro cifras: frena a un niño, no cifra nada. */
(function (F) {
  'use strict';
  var P = F.pin = {}, S = F.store.set, el = F.el, add = F.add, ui = F.ui, grants = {}, until = 0, timer = 0, asking = null, TRIES = 5, PAUSE = 6e4;
  P.SET = '@ajustes';

  /* Misma huella que digest() en Sync.kt: un PIN puesto en el móvil vale en la TV */
  var KK = [], H0 = []; (function () { var n = 2, i, p; for (; KK.length < 64; n++) { p = true; for (i = 2; i * i <= n; i++) if (n % i === 0) { p = false; break; } if (p) { if (H0.length < 8) H0.push((Math.pow(n, 1 / 2) * 4294967296) | 0); KK.push((Math.pow(n, 1 / 3) * 4294967296) | 0); } } })();
  function digest(s) {
    var b = unescape(encodeURIComponent('viniptv ' + s)), n = b.length, w = [], h = H0.slice(), i, j, m, a, t1, t2, x, y; b += '\x80'; while (b.length % 64 !== 56) b += '\x00';
    for (i = 0; i < b.length; i++) w[i >> 2] = (w[i >> 2] || 0) | b.charCodeAt(i) << (24 - i % 4 * 8); w.push(0, n * 8);
    function r(v, k) { return v >>> k | v << (32 - k); }
    for (i = 0; i < w.length; i += 16) {
      m = w.slice(i, i + 16); a = h.slice();
      for (j = 0; j < 64; j++) {
        if (j > 15) { x = m[j - 15]; y = m[j - 2]; m[j] = (m[j - 16] + (r(x, 7) ^ r(x, 18) ^ x >>> 3) + m[j - 7] + (r(y, 17) ^ r(y, 19) ^ y >>> 10)) | 0; }
        t1 = (a[7] + (r(a[4], 6) ^ r(a[4], 11) ^ r(a[4], 25)) + (a[4] & a[5] ^ ~a[4] & a[6]) + KK[j] + m[j]) | 0; t2 = ((r(a[0], 2) ^ r(a[0], 13) ^ r(a[0], 22)) + (a[0] & a[1] ^ a[0] & a[2] ^ a[1] & a[2])) | 0;
        a = [(t1 + t2) | 0, a[0], a[1], a[2], (a[3] + t1) | 0, a[4], a[5], a[6]];
      }
      h = h.map(function (v, k) { return (v + a[k]) | 0; });
    }
    return h.map(function (v) { return ('0000000' + (v >>> 0).toString(16)).slice(-8); }).join('');
  }
  P.digest = digest;
  P.seal = function (v) { var s = '', i; for (i = 0; i < 12; i++) s += Math.floor(Math.random() * 36).toString(36); return s + '.' + digest('pin ' + s + ' ' + v); };
  P.fits = function (x, v) { var i = x.indexOf('.'); return i > 0 && digest('pin ' + x.slice(0, i) + ' ' + v) === x.slice(i + 1); };
  function tidy(w) { return F.norm(w.trim()); }

  P.on = function () { return !!S().pin; };
  P.open = function () { return !P.on() || until > Date.now(); };
  P.free = function (k) { return k === '@' || P.open() || !!grants[k]; };
  P.sign = function () { return [P.open(), Object.keys(grants)]; };
  P.lock = function () { clearTimeout(timer); until = 0; grants = {}; };
  /* Se sale de lo que estaba abierto; solo sigue «keep» */
  P.leave = function (keep) { var g = {}; if (keep && grants[keep]) g[keep] = 1; grants = g; };
  P.wait = function () { var s = S(); return s.pinBad < TRIES ? 0 : F.clamp(s.pinAt + PAUSE - Date.now(), 0, PAUSE); };
  function mark(ok) { var s = S(); if (ok) { if (s.pinBad) S({ pinBad: 0 }); } else S({ pinBad: s.pinBad >= TRIES ? 1 : s.pinBad + 1, pinAt: Date.now() }); }
  P.enter = function (pin, key) {
    if (P.wait()) return false; var ok = P.fits(S().pin, pin), n = S().pinFor; mark(ok); if (!ok) return false;
    if (key) grants[key] = 1; clearTimeout(timer);
    if (n < 0) until = Infinity; else if (n > 0) { until = Date.now() + n * 6e4; timer = setTimeout(function () { until = 0; F.emit('user'); }, n * 6e4); }
    return true;
  };
  P.recover = function (w) { if (P.wait() || !S().pinWord) return false; var ok = P.fits(S().pinWord, tidy(w)); mark(ok); if (ok) P.drop(); return ok; };
  P.word = function (w) { S({ pinWord: w.trim() ? P.seal(tidy(w)) : '' }); };
  P.drop = function () { S({ pin: '', pinWord: '', pinBad: 0, pinSet: false }); P.lock(); };

  /* ---- Teclado en pantalla: también valen los números del mando ---- */
  function pad(title, why, forgot, full, quit) {
    var m = el('div', 'modal'), d = el('div', 'dlg pin'), h = el('h2', null, title), p = el('p', null, why), dots = el('div', 'dots'), er = el('div', 'er'), box = el('div', 'kp'), o = { el: m }, pin = '', at = 4, tick = 0, ks = [], i;
    for (i = 0; i < 4; i++) dots.appendChild(el('i'));
    [1, 2, 3, 4, 5, 6, 7, 8, 9, -2, 0, -1].forEach(function (v) { var n = el('div', 'k' + (v === -2 ? ' no' : ''), v < 0 ? '' : String(v)); if (v === -1) n.appendChild(ui.icon('del')); n.v = v; box.appendChild(n); ks.push(n); });
    var fg = forgot ? el('div', 'o fg', 'He olvidado el PIN') : null; add(d, h, p, dots, er, box, fg); m.appendChild(d); F.show(p, !!why);
    function draw() { [].forEach.call(dots.children, function (x, j) { F.toggle(x, 'on', j < pin.length); }); ks.forEach(function (n, j) { F.toggle(n, 'sel', j === at); }); if (fg) F.toggle(fg, 'sel', at === 12); }
    function pause() { clearTimeout(tick); var w = P.wait(); if (w) { er.textContent = 'Espera ' + Math.ceil(w / 1000) + ' s para volver a intentarlo.'; tick = setTimeout(pause, 500); } else if (/^Espera/.test(er.textContent)) er.textContent = ''; }
    o.bad = function (t) { pin = ''; er.textContent = t; d.classList.remove('no'); d.offsetWidth; d.classList.add('no'); draw(); if (P.wait()) pause(); };
    o.close = function () { clearTimeout(tick); ui.pop(o); };
    o.say = function (t, y) { h.textContent = t; p.textContent = y || ''; F.show(p, !!y); pin = ''; er.textContent = ''; draw(); };
    function put(v) { if (P.wait() || pin.length > 3 && v >= 0) return; if (v < 0) pin = pin.slice(0, -1); else { er.textContent = ''; pin += v; } draw(); if (pin.length === 4) setTimeout(function () { full(o, pin); }, 140); }
    o.key = function (k) {
      if (/^n\d$/.test(k)) return put(+k.charAt(1)); if (k === 'back') { o.close(); if (quit) quit(); return; }
      if (k === 'ok') { if (at === 12) { o.close(); return lost(); } return put(ks[at].v); }
      if (at === 12) { if (k === 'up') at = 10; } else if (k === 'left') { if (at % 3 && at !== 10) at--; } else if (k === 'right') { if (at % 3 < 2) at++; } else if (k === 'up') { if (at > 2) at -= 3; } else if (k === 'down') { if (at < 9) at = at === 6 ? 10 : at + 3; else if (fg) at = 12; }
      draw();
    };
    F.show(document.getElementById('toast'), false); ui.push(o); d.style.top = Math.max(30, (1080 - d.offsetHeight) / 2) + 'px'; draw(); pause(); return o;
  }
  function lost() {
    if (!S().pinWord) return void ui.choose('Recuperar el acceso', [{ n: 'Cerrar' }], F.sync.on() ? 'Entra en viniptv.macxado.wtf y pulsa «Quitar el PIN».' : 'No hay palabra de recuperación ni cuenta conectada. Solo puedes quitarlo borrando los datos de la app.');
    ui.prompt('Palabra de recuperación', '', 'Escríbela y se quitará el PIN.', function (v) { ui.toast(P.recover(v) ? 'PIN quitado. Puedes crear otro en Ajustes' : P.wait() ? 'Demasiados intentos. Espera un minuto' : 'No es esa palabra'); });
  }
  /* Hace «then» ya o, si «key» está cerrado, cuando se escriba el PIN */
  P.ask = function (key, why, then, quit) {
    if (P.free(key)) return then();
    asking = { key: key, then: then, o: pad('Escribe el PIN', why || '', true, function (o, v) { if (P.enter(v, key)) { o.close(); then(); } else o.bad(P.wait() ? '' : 'El PIN no es correcto.'); }, quit) };
  };
  /* Si desde otro dispositivo se quita el PIN o el bloqueo, la ventana se cierra sola y se sigue */
  function moot() {
    var a = asking; if (!a) return; if (!a.o.el.parentNode) { asking = null; return; }
    if (P.free(a.key) || /^[gc]\//.test(a.key) && !(S().locks[F.src.pl && F.src.pl.id] || {})[a.key]) { asking = null; a.o.close(); a.then(); }
  }
  F.on('user', moot); F.on('sync', moot);
  P.create = function (then) {
    var one = '', T = 'Crea un PIN', W = F.sync.on() ? 'Cuatro cifras. Lo tendrán todos los dispositivos de tu cuenta.' : 'Cuatro cifras.';
    pad(T, W, false, function (o, v) {
      if (!one) { one = v; return o.say('Repite el PIN'); } if (v !== one) { one = ''; o.say(T, W); return o.bad('No coinciden. Empieza de nuevo.'); }
      o.close(); S({ pin: P.seal(v), pinBad: 0 }); P.enter(v, P.SET); ui.toast('PIN guardado'); if (S().pinWord) return then && then();
      P.askWord(then);
    });
  };
  P.askWord = function (then) {
    then = then || F.noop;
    ui.choose('Palabra de recuperación', [{ n: 'Escribir una palabra', act: function () { ui.prompt('Palabra de recuperación', '', 'Elige una que recuerdes.', function (v) { P.word(v); then(); }); } }, { n: 'Sin palabra', act: function () { P.word(''); then(); } }], 'Sirve para quitar el PIN si lo olvidas.', then);
  };
  /* Cambiar algo del control parental: fuera de Ajustes, el PIN vale para esa vez. Si aún no hay PIN y hace falta, se crea */
  P.adult = function (then, need) { if (need && !P.on()) return P.create(then); P.ask(F.app.at('settings') === F.app.screen || F.app.screen === F.app.at('groups') ? P.SET : '', '', then); };
  P.shutSettings = function () { return P.on() && (F.src.kid() || S().pinSet) && !P.free(P.SET); };

  /* ---- Perfiles infantiles y bloqueos sobre los ajustes ---- */
  function put(o, name, ks, on) { var m = {}, k; for (k in o) m[k] = o[k]; var n = {}; Object.keys(m[name] || {}).forEach(function (x) { n[x] = 1; }); ks.forEach(function (x) { if (on) n[x] = 1; else delete n[x]; }); if (Object.keys(n).length) m[name] = n; else delete m[name]; return m; }
  P.allow = function (pid, list, ks, on) { S({ allow: put(S().allow, pid + '/' + list, ks, on) }); };
  P.block = function (list, ks, on) { S({ locks: put(S().locks, list, ks, on) }); };
  /* «key»: «g/…» un grupo o «c/…» un canal */
  P.toggle = function (key, then) {
    var id = F.src.pl.id, on = P.on() && !!(S().locks[id] || {})[key], g = key.charAt(0) === 'g';
    P.adult(function () { P.block(id, [key], !on); ui.toast((g ? 'Grupo ' : 'Canal ') + (on ? 'desbloqueado' : 'bloqueado')); then(); }, true);
  };
  P.option = function (key, then) { var on = P.on() && !!(S().locks[F.src.pl.id] || {})[key]; return { ic: 'lock', n: on ? (key.charAt(0) === 'g' ? 'Desbloquear el grupo' : 'Desbloquear el canal') : 'Bloquear con PIN', act: function () { P.toggle(key, then); } }; };
  /* Canal: hace «go» si se puede ver o cuando se escriba el PIN */
  P.channel = function (c, go) { if (F.src.kid() && !F.src.sees(c.g)) return; var k = F.src.lockOf(c), it = F.player.mode === 'live' && F.player.item; if (!k || it && it.k === c.k) go(); else P.ask(k, '«' + c.n + '» está bloqueado.', go); };
  /* Ficha de una película o serie. Lo que llega de otros dispositivos no trae su grupo: se busca antes */
  P.title = function (kind, it, go) {
    F.src.place(kind, it).then(function (g) {
      var k = kind + '/' + g; if (F.src.kid() && !F.src.sees(k)) return ui.toast('Este perfil no puede ver «' + F.header.title(it.n) + '»');
      if (F.src.locked(k)) P.ask('g/' + k, '«' + F.header.title(it.n) + '» está en un grupo bloqueado.', go); else go();
    });
  };
  F.openDetail = function (kind, it) { P.title(kind, it, function () { F.app.go('detail', { kind: kind, it: it }); }); };
})(window.F);
