/* VINIPTV · detalle para saber por qué falla una lista: por dónde iba, qué ha contestado el proveedor, cómo está la cuenta y, con todo eso, de quién parece ser el fallo.
   Va al registro de errores, sin usuarios, contraseñas ni claves. Mismas cuentas y textos que data/Trail.kt. */
(function (F) {
  'use strict';
  var T = F.trail = {}, cases = {}, MIN = 20000;
  T.secs = function (ms) { return (Math.round(ms / 100) / 10).toFixed(1).replace('.', ',') + ' s'; };
  T.ago = function (ms) { var s = Math.round(ms / 1000); return s < 90 ? s + ' s' : s < 5400 ? Math.round(s / 60) + ' min' : Math.round(s / 3600) + ' h'; };
  /* Se manda a la cuenta: solo entonces se hacen consultas de más */
  T.on = function () { return F.sync.on() && !!F.store.set().sendLog && !!F.store.set().logSaid; };
  /* Con qué User-Agent se presenta: hay proveedores que solo admiten uno */
  function name(v) { return v ? '«' + (F.uaName ? F.uaName(v) : v).slice(0, 60) + '»' : 'predeterminado'; }
  T.ua = function (p) { var v = p ? F.src.ua(p) : ''; return 'User-Agent: ' + name(v) + (v && /^No/.test(F.net.uaState) ? ' (la TV no deja cambiarlo en las listas)' : ''); };
  /* Consejo para un acceso rechazado */
  T.hint = function (n) { return n === 401 || n === 403 || n === 404 || n === 406 ? ' Prueba con otro User-Agent.' : ''; };
  /* Por dónde va una lista. La huella del archivo sale igual en dos dispositivos que usen el mismo: a la vez, se cortan */
  T.way = function (id) {
    var w = F.wire.of(id), n = F.media.net().type, m = '';
    if (w && w.on) { try { m = F.pin.digest(F.wire.read(w.t).key).slice(0, 4); } catch (e) {} }
    return (!w ? 'sin WireGuard' : !w.on ? 'WireGuard desactivado en este dispositivo' : 'por WireGuard «' + w.n + '» (' + [F.wire.server(w), 'archivo #' + m, F.wire.everywhere(id) ? '' : 'solo en este dispositivo'].filter(Boolean).join(', ') + ')') + (n ? ', red: ' + n : '') + ', ' + T.ua(F.store.playlist(id));
  };
  function panel(p) { return p.type === 'xtream' ? p : F.src.xtreamFromUrl(p.url || ''); }
  T.host = function (p) { var m = /^https?:\/\/(?:[^@\/]*@)?([^\/?#]+)/i.exec(p.type === 'm3u' ? p.url : p.server); return m ? m[1] : ''; };
  /* Lo que dice una página de error, sin etiquetas ni nada de la cuenta */
  T.snip = function (t, p) {
    var s = F.unent(String(t || '').slice(0, 2000).replace(/<(script|style)[\s\S]*?(<\/\1>|$)/gi, ' ').replace(/<[^>]*>/g, ' ')).replace(/\s+/g, ' ').trim(), x = panel(p);
    if (x) [x.user, x.pass].forEach(function (v) { if (v && v.length > 2) s = s.split(v).join('…'); });
    return s.slice(0, 120);
  };
  /* r: lo que devuelve net.look */
  T.reply = function (r, p) {
    if (!r.code) return 'no contesta' + (r.ms >= 0 ? ' en ' + T.secs(r.ms) : '') + (r.why ? ' (' + r.why + ')' : '');
    var t = T.snip(r.text, p); return ['HTTP ' + r.code + (r.ms >= 0 ? ' en ' + T.secs(r.ms) : ''), r.type, r.by ? 'servidor ' + r.by : '', r.to ? 'redirigido a ' + r.to : ''].filter(Boolean).join(', ') + (t ? ': «' + t + '»' : '');
  };
  /* Cómo está la cuenta del proveedor: {t: texto, bad, full, none}. Nulo si la lista no es de un panel */
  T.account = function (p) {
    var x = panel(p), t0 = Date.now(); if (!x) return Promise.resolve(null);
    function ask(ua, alone) { return F.src.api({ id: p.id, type: 'xtream', server: x.server, user: x.user, pass: x.pass, ua: ua, alt: x === p && !alone ? p.alt : '', okSrv: x === p && !alone ? p.okSrv : '' }, ''); }
    return ask(p.ua).then(function (r) { return T.read(r, Date.now() - t0); }, function (e) {
      if (e.wire) return { t: 'no se ha podido preguntar: ' + e.message, none: true }; if (e.bad) return { t: 'contesta, pero no como un panel' };
      var a = { t: 'no contesta (' + e.message + ')', none: true, code: e.status > 0 ? e.status : 0 }, now = F.src.ua(p), k = p.id + now; if (!T.hint(a.code)) return a;
      if (swaps[k] !== undefined) { a.swap = swaps[k]; return a; } swaps[k] = '';
      /* Rechaza también la cuenta: una sola vez se prueba si es por el User-Agent */
      return TRY.filter(function (u) { return u !== now; }).reduce(function (q, u) { return q.then(function (hit) { return hit || ask(u, true).then(function (r) { return r && r.user_info ? u : ''; }, function () { return ''; }); }); }, Promise.resolve('')).then(function (hit) {
        a.swap = swaps[k] = hit && F.uaName(hit); F.log('Prueba de otros User-Agent', hit ? 'con «' + a.swap + '» sí contesta' : 'tampoco contesta con ninguno'); return a;
      });
    });
  };
  var swaps = {}, TRY = ['VLC/3.0.21 LibVLC/3.0.21', 'IPTVSmartersPlayer', 'VINIPTV/1.0'];
  var ST = { active: 'activa', trial: 'de prueba', expired: 'caducada', banned: 'bloqueada', disabled: 'desactivada' };
  T.read = function (r, ms) {
    var u = r && r.user_info, st, act, max, exp; if (!u) return { t: 'contesta, pero no como un panel' };
    if (String(u.auth) === '0') return { t: 'no reconoce el usuario o la contraseña', bad: 'el proveedor no reconoce el usuario o la contraseña de la lista' };
    st = String(u.status || '').toLowerCase(); act = +u.active_cons || 0; max = +u.max_connections || 0; exp = +u.exp_date || 0; st = ST[st] || st || 'sin estado';
    return { t: [st, max ? act + ' de ' + max + ' conexiones en uso' : act + ' conexiones en uso', exp ? 'caduca el ' + F.date(exp * 1000) : ''].filter(Boolean).join(', ') + (ms >= 0 ? ' (contesta en ' + T.secs(ms) + ')' : ''), bad: st !== 'activa' && st !== 'de prueba' && st !== 'sin estado' ? 'la cuenta del proveedor está ' + st : '', full: max > 0 && act >= max ? act + ' de ' + max : '' };
  };
  /* De quién parece ser el fallo. how: '' al abrir, 'slow' si no llegaba nada, 'cut' si ya se veía. down: qué le pasa al túnel. Una deducción, no una certeza */
  T.verdict = function (wired, vpn, r, how, down, a, ua) {
    var by = wired ? 'esta VPN' : vpn ? 'la VPN del dispositivo' : '', c = r ? r.code : -1;
    if (down) return 'el fallo es del WireGuard, no del proveedor: ' + down;
    if (r && BLOCK.test(r.text || '')) return 'la operadora de internet tiene bloqueado este servidor';
    if (a && a.bad) return 'no es la conexión: ' + a.bad;
    if (a && a.swap) return 'el proveedor no acepta el User-Agent de la lista (' + (ua || 'predeterminado') + '), pero sí el de ' + a.swap + '. Cámbialo en Ajustes › User-Agent';
    if (how === 'cut' && c < 300 && c) return 'el proveedor daba el vídeo y se ha cortado a mitad. Puede que otro dispositivo haya entrado con la misma cuenta' + (by ? ' o que falle ' + by : '');
    if (c >= 200 && c < 300) return /^text\/html|json$/.test(r.type) ? 'el proveedor contesta con una página en lugar del vídeo' : how === 'slow' ? 'el proveedor acepta la conexión, pero el vídeo no llega' + (by ? ' por ' + by : '') : 'el proveedor da el vídeo: el fallo es del formato o de este dispositivo';
    if (c === 404 && a && a.none) return a.code ? 'el servidor lo rechaza todo, también la cuenta (HTTP ' + a.code + '): no es este canal. Puede que haya cambiado de dirección, que esté caído o que pida otro User-Agent (ahora: ' + (ua || 'predeterminado') + ')' : 'el servidor no encuentra esta emisión (HTTP 404) y la cuenta no contesta';
    if (c === 404) return 'el proveedor ya no tiene esta emisión';
    if (a && a.full && c !== 0) return 'la lista ya tiene todas sus conexiones en uso (' + a.full + '): la ocupa otro dispositivo o una que aún no se ha cerrado';
    if (c >= 500) return 'el proveedor tiene un fallo' + (by ? '. Prueba sin ' + by + ' para descartarla' : '. La app no está usando ninguna VPN');
    if (c >= 400) return by ? 'el proveedor rechaza la conexión por ' + by + (a && !a.none ? ', con la cuenta en orden. Lo más probable es que la bloquee' : '') + '. Prueba sin ella para confirmarlo' : 'el proveedor rechaza la conexión, y la app no está usando ninguna VPN';
    if (c === 0) return a && !a.none ? 'el proveedor contesta a la cuenta, pero no da el vídeo' + (by ? ' por ' + by : '') : 'el proveedor no contesta' + (by ? ' por ' + by + '. Prueba sin ella para confirmarlo' : '');
    return a && a.none ? 'el proveedor no contesta' + (by ? ' por ' + by + '. Prueba sin ella para confirmarlo' : '') : '';
  };
  var BLOCK = /requerimiento de la autoridad|autoridad competente|contenido bloqueado|bloquead[oa] por orden/i;
  function wire(s) { return s.up ? 'conectado, ' + F.num(Math.round(s.rx / 1024)) + ' KB recibidos y ' + F.num(Math.round(s.tx / 1024)) + ' KB enviados' : 'sin conectar' + (s.err ? ' (' + s.err + ')' : ''); }
  /* Ha fallado algo de la lista [p]. La cuenta se pregunta como mucho cada veinte segundos, y cada vez menos si sigue fallando */
  T.failed = function (p, r, how, down) {
    var c = cases[p.id] = cases[p.id] || { next: 0, gap: MIN, said: '', key: '', acc: null }, now = Date.now(), on = F.wire.on(p.id), k = r ? r.code + r.type + r.to + r.why : '';
    if (r && !r.down && (k !== c.key || now >= c.next)) { c.key = k; F.log('Respuesta del proveedor', T.reply(r, p)); }
    function end() { var v = T.verdict(on, false, r, how, down, c.acc, name(F.src.ua(p))); if (v && v !== c.said) { c.said = v; F.log('Diagnóstico', v); } }
    if (c.busy) return; if (!T.on() || now < c.next) return end();
    c.next = now + c.gap; c.gap = Math.min(c.gap * 2, 6e5); c.busy = true; c.said = '';
    (on ? F.wire.see(p) : Promise.resolve(null)).then(function (s) { if (s) { F.log('WireGuard', wire(s)); if (!s.up && !down) down = s.err || 'no conecta con su servidor'; } if (down) return null; return T.account(p); })
      .then(function (a) { c.busy = false; c.acc = a; if (a) F.log('Cuenta del proveedor', a.t); end(); }).catch(function (e) { c.busy = false; F.log('Diagnóstico', e); });
  };
  /* Cada petición a un proveedor: qué se pide, qué contesta, cuánto tarda y cuánto ocupa. Las que se repiten igual se cuentan y salen juntas al salir de la app */
  var WHAT = { '': 'cuenta', get_live_categories: 'grupos', get_live_streams: 'canales', get_vod_categories: 'categorías de películas', get_vod_streams: 'películas', get_series_categories: 'categorías de series', get_series: 'series', get_vod_info: 'ficha de película', get_series_info: 'ficha de serie', get_short_epg: 'guía de un canal', get_simple_data_table: 'guía de un canal, días anteriores' }, asks = {};
  T.what = function (u) {
    var f = (u.split('?')[0].split('/').pop() || '').toLowerCase(), a = /[?&]action=(\w+)/.exec(u), x = /\.(\w{2,5})$/.exec(f);
    return f === 'player_api.php' ? WHAT[a ? a[1] : ''] || a[1] : f === 'get.php' ? 'lista M3U' : /xmltv|epg|\.xml|\.gz$/.test(f) ? 'guía XMLTV' : 'archivo' + (x ? ' .' + x[1] : '');
  };
  T.reason = function (e) { return e.info || { code: e.status > 0 ? e.status : 0, ms: -1, type: '', why: e.status > 0 ? '' : e.message }; };
  T.asked = function (p, u, ms, size, e) {
    if (e && e.gone) return; var w = T.what(u), r = e ? T.reason(e) : null, k = e ? e.wire ? e.message : r.code + (r.why || '') : 'ok', id = p.id + w, o = asks[id];
    if (o && o.k === k) { o.n++; o.ms += ms; o.max = Math.max(o.max, ms); return; } if (o) again(o); asks[id] = { k: k, w: w, n: 0, ms: 0, max: 0 };
    if (r) r = { code: r.code, ms: ms, type: r.type, by: r.by, text: r.text, why: r.why };
    F.note('Petición: ' + w + ' — ' + (e ? e.wire ? e.message : T.reply(r, p) : 'bien en ' + T.secs(ms) + (size > 0 ? ', ' + F.num(Math.max(1, Math.round(size / 1024))) + ' KB' : '')));
  };
  function again(o) { if (o.n) F.note('Petición: ' + o.w + ' — ' + o.n + ' más iguales, ' + T.secs(o.ms / o.n) + ' de media y ' + T.secs(o.max) + ' la más lenta'); o.n = o.ms = o.max = 0; }
  T.flush = function () { Object.keys(asks).forEach(function (k) { again(asks[k]); }); };
  /* El dispositivo y los ajustes que influyen en cómo va */
  T.device = function () {
    var s = F.store.set(), l = [], ch = /Chrom(?:e|ium)\/(\d+)/.exec(F.net.deviceUa), n = F.media.net().type; function add(f) { try { var v = f(); if (v) l.push(v); } catch (e) {} }
    add(function () { return webapis.productinfo.getRealModel(); }); add(function () { return 'firmware ' + webapis.productinfo.getFirmware(); }); add(function () { return F.player.tizen() ? 'Tizen ' + /Tizen (\d+(?:\.\d+)?)/.exec(F.net.deviceUa)[1] : ''; }); if (ch) l.push('Chromium ' + ch[1]);
    add(function () { return webapis.productinfo.isUdPanelSupported() ? 'panel 4K' : 'panel sin 4K'; }); add(function () { return Math.round(tizen.systeminfo.getAvailableMemory() / 1048576) + ' de ' + Math.round(tizen.systeminfo.getTotalMemory() / 1048576) + ' MB de memoria libres'; });
    F.note('Dispositivo: VINIPTV ' + F.VERSION + ', ' + l.concat(n ? 'red: ' + n : 'red desconocida').join(', '));
    F.note('Ajustes: ' + [s.playlists.length + (s.playlists.length === 1 ? ' lista' : ' listas'), 'actualizar cada ' + s.refreshHours + ' h', 'búfer ' + s.buffer + ' s', 'medir fps: ' + s.fps, 'emisión alternativa: ' + s.backup, 'User-Agent general: ' + name(s.ua), 'vía: ' + s.uaVia, 'tema ' + s.theme, s.blur ? 'con desenfoque' : 'sin desenfoque'].join(', '));
  };
  /* Vuelve a ir bien: el siguiente fallo se mira desde cero */
  T.fine = function (p) { delete cases[p.id]; };
})(window.F);
