/* VINIPTV · cuenta, perfiles y sincronización con el servidor propio (carpeta servidor/).
   Todo lo que se comparte se aplana en claves; se guarda una huella con fecha de cada una y se envían las que cambian.
   Gana siempre el cambio más reciente. Android usa las mismas claves (data/Sync.kt): si cambias una, cambia la otra.
     perfil/<perfil>                 {n, c}                      foto/<perfil>          su foto, JPEG en base64
     lista/<lista>                   datos de acceso     wg/<lista>  {n, t, off}  su WireGuard, si está en la cuenta (wire.js)
     aj/<ajuste>                     ajustes de la casa          aj/<perfil>/<ajuste>   ajustes del perfil
     aj/<perfil>/eq/<equipo>, liga/<liga>, av/<partido>, no/<partido>   fútbol: equipos, ligas ocultas, partidos con aviso y los que no avisan
     d/<perfil>/<lista>/f/<canal>    favorito   fo orden   r recientes   c último canal   h/<grupo> oculto   g/<grupo> nombre propio   go orden de los grupos (solo el principio)   co/<grupo> orden de sus canales, igual   fg grupos en los que se buscan primero los partidos
                       /v/<tipo>/<id> título favorito   vo orden   p/<id> progreso
     kid/<perfil> infantil           pide/<perfil> pide el PIN para entrar
     k/<perfil>/<lista>/<grupo>      lo que puede ver un perfil infantil
     b/<lista>/g/<grupo>, b/<lista>/c/<canal>   bloqueado con PIN */
(function (F) {
  'use strict';
  var S = F.store.set, store = F.store, sy = F.sync = { busy: false, err: '', at: 0 }, URL_ = String(window.FARO_CUENTA || 'https://viniptv.macxado.wtf');
  var LF = ['type', 'name', 'server', 'user', 'pass', 'url', 'epgUrl', 'ua', 'fmt', 'alt'], IF = ['id', 'n', 'i', 'l', 'r', 'x', 'y', 'u', 'ua', 'ck'], MAX = 600, SL = 'aj/sendLog';
  function read(k, d) { try { return JSON.parse(localStorage.getItem('faro.' + k)) || d; } catch (e) { return d; } }
  var acc = read('cuenta', {}), sh = read('sombra', { rev: 0, m: {}, p: {} }), poll = null, turn = 0, fails = 0, on = false, off = acc.off || 0;
  function keep() { try { localStorage.setItem('faro.sombra', JSON.stringify(sh)); } catch (e) { F.log('Guardar la sincronización', e); } }
  function keepAcc() { acc.off = off; try { localStorage.setItem('faro.cuenta', JSON.stringify(acc)); } catch (e) {} }
  function now() { return Date.now() + off; }
  function hash(v) {
    var s = JSON.stringify(v), a = 0xdeadbeef, b = 0x41c6ce57, i, c;
    for (i = 0; i < s.length; i++) { c = s.charCodeAt(i); a = Math.imul(a ^ c, 2654435761); b = Math.imul(b ^ c, 1597334677); }
    a = Math.imul(a ^ (a >>> 16), 2246822507) ^ Math.imul(b ^ (b >>> 13), 3266489909); b = Math.imul(b ^ (b >>> 16), 2246822507) ^ Math.imul(a ^ (a >>> 13), 3266489909);
    return 4294967296 * (2097151 & b) + (a >>> 0) || 1;
  }

  /* ---- Estado local <-> claves ---- */
  function thin(it) { var o = {}; IF.forEach(function (k) { if (it[k] || it[k] === 0 && k === 'i') o[k] = k === 'r' ? +it[k] : String(it[k]); }); return o; }
  function perf(pid) { var s = S(); return pid === s.pid ? s : s.perf[pid] || {}; }
  function list(v) { return String(v || '').split(',').filter(Boolean); }
  function ball(k) { var a = k.split('/'); return a[0] === 'aj' && (a.length === 3 && store.BALL.indexOf(a[2]) >= 0 || a.length > 3 && (!!store.SETS[a[2]] || a[2] === 'av' || a[2] === 'no')); }
  function flat(all) {
    var o = {}, s = S();
    function put(k, v) { if (k.length <= MAX && v !== undefined && v !== null) o[k] = v; }
    s.profs.forEach(function (p) { put('perfil/' + p.id, { n: p.n, c: p.c }); put('foto/' + p.id, store.photo(p.id) || null); });
    s.playlists.forEach(function (p) { var l = {}; LF.forEach(function (k) { if (p[k]) l[k] = p[k]; }); put('lista/' + p.id, l); var w = F.wire.house(p.id); if (w) put('wg/' + p.id, w.on ? { n: w.n, t: w.t } : { n: w.n, t: w.t, off: 1 }); });
    store.HOUSE.forEach(function (k) { put('aj/' + k, s[k]); });
    store.EXTRA.forEach(function (k) { if (s[k] !== store.base(k) || k === 'sendLog') put('aj/' + k, s[k]); });
    s.profs.forEach(function (p) { if (s.kids[p.id]) put('kid/' + p.id, 1); if (s.shut[p.id]) put('pide/' + p.id, 1); s.playlists.forEach(function (l) { Object.keys(s.allow[p.id + '/' + l.id] || {}).forEach(function (g) { put('k/' + p.id + '/' + l.id + '/' + g, 1); }); }); });
    s.playlists.forEach(function (l) { Object.keys(s.locks[l.id] || {}).forEach(function (g) { put('b/' + l.id + '/' + g, 1); }); });
    s.profs.forEach(function (p) {
      if (!all && p.id !== s.pid) return;
      var c = perf(p.id); store.PERF.forEach(function (k) { put('aj/' + p.id + '/' + k, c[k]); });
      /* Lo del fútbol, solo lo que no es lo de serie. Equipos, ligas ocultas y avisos van uno a uno: así se suman los de dos dispositivos */
      var a = 'aj/' + p.id + '/', h = F.foot.bell.of(p.id), old = now() - 216e5; store.BALL.forEach(function (k) { if (c[k] !== store.base(k)) put(a + k, c[k]); });
      Object.keys(store.SETS).forEach(function (n) { list(c[store.SETS[n]]).forEach(function (i) { put(a + n + '/' + i, 1); }); });
      h.hand.forEach(function (k) { if (k.at > old) put(a + 'av/' + k.id, { at: k.at, home: k.home, away: k.away, comp: k.comp, slug: k.slug, h: k.h, v: k.v }); }); h.mute.forEach(function (i) { put(a + 'no/' + i, 1); });
      s.playlists.forEach(function (l) {
        var u = store.user(l.id, p.id), b = 'd/' + p.id + '/' + l.id + '/';
        u.fav.forEach(function (k) { put(b + 'f/' + k, 1); }); if (u.fav.length) put(b + 'fo', u.fav);
        if (u.recent.length) put(b + 'r', u.recent);
        put(b + 'c', s.lastCh[store.ukey(l.id, p.id)]);
        Object.keys(u.hidden).forEach(function (g) { put(b + 'h/' + g, 1); });
        Object.keys(u.names).forEach(function (g) { put(b + 'g/' + g, u.names[g]); }); if (u.pins.length) put(b + 'go', u.pins);
        Object.keys(u.order).forEach(function (g) { put(b + 'co/' + g, u.order[g]); }); if (u.foot.length) put(b + 'fg', u.foot.slice().sort());
        u.vfav.forEach(function (f) { put(b + 'v/' + f.k + '/' + f.it.id, thin(f.it)); }); if (u.vfav.length) put(b + 'vo', u.vfav.map(function (f) { return f.k + '/' + f.it.id; }));
        Object.keys(u.prog).forEach(function (i) { var g = u.prog[i]; if (g.it) put(b + 'p/' + i, { t: Math.round(g.t), d: Math.round(g.d), at: g.at, done: g.done ? 1 : 0, k: g.k, it: thin(g.it), s: g.ep ? g.ep.s : 0, e: g.ep ? g.ep.e : 0 }); });
      });
    });
    return o;
  }
  /* Lo de los demás perfiles no se toca desde aquí, así que tampoco se compara. */
  function mine(k, all) { var a = k.split('/'), p = S().pid; return all || !(a[0] === 'd' && a[1] !== p || a[0] === 'aj' && a.length > 2 && a[1] !== p); }
  function diff(all) {
    var f = flat(all), t = now(), n = 0;
    Object.keys(f).forEach(function (k) { var h = hash(f[k]); if (!sh.m[k] || sh.m[k][0] !== h) { sh.m[k] = [h, t]; sh.p[k] = 1; n++; } });
    Object.keys(sh.m).forEach(function (k) { if (sh.m[k][0] && f[k] === undefined && mine(k, all)) { sh.m[k] = [0, t]; sh.p[k] = 1; n++; } });
    if (n) keep();
    return f;
  }

  function same(a, b) { return a.type === b.type && (a.type === 'm3u' ? a.url === b.url : a.server === b.server && a.user === b.user && a.pass === b.pass); }
  function drop(l, x) { var i = l.indexOf(x); if (i >= 0) l.splice(i, 1); }
  function apply(l) {
    var s = S(), did = { user: false, open: false, look: false, epg: false, who: false }, users = {}, order = {}, all = false, cur = F.src.pl && F.src.pl.id;
    /* El WireGuard va antes que su lista: así no se llega a abrir sin él */
    function rank(x) { return x.k.indexOf('perfil/') === 0 ? 0 : x.k.indexOf('wg/') === 0 && x.v ? 1 : x.k.indexOf('lista/') === 0 ? 2 : 3; }
    l = l.slice().sort(function (a, b) { return rank(a) - rank(b); });
    l.forEach(function (x) { try { one(x.k, x.v); } catch (e) { F.log('Dato sincronizado', e); } });
    Object.keys(order).forEach(function (b) { var o = order[b], ix = {}; (o.v || []).forEach(function (k, i) { ix[k] = i; }); o.l.map(function (y, i) { return [y, ix[o.id(y)] === undefined ? 1e6 + i : ix[o.id(y)]]; }).sort(function (a, c) { return a[1] - c[1]; }).forEach(function (y, i) { o.l[i] = y[0]; }); });
    Object.keys(users).forEach(function (k) { store.saveUser(users[k][0], users[k][1]); });
    S({});
    var f = flat(all); l.forEach(function (x) { sh.m[x.k] = [f[x.k] === undefined ? 0 : hash(f[x.k]), x.t]; delete sh.p[x.k]; });
    return did;

    function one(k, v) {
      var a = k.split('/'), i, p, u, b, r, id;
      if (a[0] === 'perfil') {
        p = s.profs.filter(function (q) { return q.id === a[1]; })[0]; did.who = true;
        if (v) { if (p) { p.n = String(v.n); p.c = +v.c || 0; } else s.profs.push({ id: a[1], n: String(v.n), c: +v.c || 0 }); }
        else if (p && s.profs.length > 1) { if (p.id === s.pid) did.open = true; store.dropProfile(p.id); }
      } else if (a[0] === 'foto') {
        if (s.profs.some(function (q) { return q.id === a[1]; })) { store.savePhoto(a[1], typeof v === 'string' && /^\/9j\/[\w+\/=]+$/.test(v) ? v : ''); did.who = true; }
      } else if (a[0] === 'lista') {
        p = store.playlist(a[1]);
        if (!v) { if (p) { store.removePlaylist(a[1]); if (cur === a[1]) did.open = true; } return; }
        var n = {}, was = p; Object.keys(p || { id: a[1] }).forEach(function (q) { n[q] = (p || { id: a[1] })[q]; });
        LF.forEach(function (q) { if (v[q]) n[q] = String(v[q]); else if (q === 'ua' || q === 'fmt' || q === 'alt' || q === 'epgUrl') n[q] = ''; else delete n[q]; });
        store.savePlaylist(n); if (!s.active) s.active = n.id;
        if (!cur) did.open = did.open || s.playlists.length === 1; else if (cur === n.id) { if (same(was, n)) F.src.pl = n; else { did.open = true; store.del(n.id + ':live'); } }
      } else if (a[0] === 'wg') {
        if ((v || store.playlist(a[1])) && F.wire.take(a[1], v) && cur === a[1]) did.open = true;
      } else if (a[0] === 'aj' && a.length === 2 && store.EXTRA.indexOf(a[1]) >= 0) {
        u = a[1] !== 'sendLog' && store.base(a[1]); s[a[1]] = v !== null && typeof v === typeof u ? v : u; if (a[1] === 'pin') { s.pinBad = 0; F.pin.lock(); } did.user = did.set = true;
      } else if (a[0] === 'kid' || a[0] === 'pide') {
        if (!s.profs.some(function (q) { return q.id === a[1]; })) return; u = a[0] === 'kid' ? s.kids : s.shut; if (v) u[a[1]] = 1; else delete u[a[1]]; did.user = did.set = true;
      } else if (a[0] === 'k' || a[0] === 'b') {
        i = a[0] === 'k'; if (!store.playlist(i ? a[2] : a[1]) || i && !s.profs.some(function (q) { return q.id === a[1]; })) return;
        b = i ? a[1] + '/' + a[2] : a[1]; u = i ? s.allow : s.locks; id = k.slice(a[0].length + b.length + 2); r = u[b] = u[b] || {}; if (v) r[id] = 1; else { delete r[id]; if (!Object.keys(r).length) delete u[b]; } did.user = did.set = true;
      } else if (a[0] === 'aj' && a.length === 2) {
        if (v !== null && store.HOUSE.indexOf(a[1]) >= 0) { s[a[1]] = v; if (/^epg/.test(a[1])) did.epg = true; }
      } else if (ball(k)) {
        if (!s.profs.some(function (q) { return q.id === a[1]; })) return; if (a[1] === s.pid) { b = s; did.foot = true; } else { b = s.perf[a[1]] = s.perf[a[1]] || {}; all = true; }
        id = a.slice(3).join('/');
        if (a.length === 3) { u = store.base(a[2]); b[a[2]] = typeof v === typeof u ? v : u; }
        else if (store.SETS[a[2]]) { p = store.SETS[a[2]]; r = list(b[p]); drop(r, id); if (v) r.push(id); b[p] = r.join(','); }
        else {
          u = F.foot.bell.of(a[1]); u.mute = u.mute.slice(); if (a[2] === 'no') { drop(u.mute, id); if (v) u.mute.push(id); }
          /* El canal lo busca cada dispositivo en su lista. Y no se avisa de lo que empezó antes de saberlo */
          else { p = u.hand.filter(function (q) { return q.id === id; })[0] || { since: Date.now(), ch: '' }; u.hand = u.hand.filter(function (q) { return q.id !== id; }); if (v) u.hand.push({ id: id, at: +v.at || 0, home: String(v.home || ''), away: String(v.away || ''), comp: String(v.comp || ''), slug: String(v.slug || ''), h: String(v.h || ''), v: String(v.v || ''), since: p.since, ch: p.ch }); }
          F.foot.bell.take(a[1], u);
        }
      } else if (a[0] === 'aj') {
        if (v === null || store.PERF.indexOf(a[2]) < 0 || !s.profs.some(function (q) { return q.id === a[1]; })) return;
        if (a[1] === s.pid) { s[a[2]] = v; did.look = true; } else { (s.perf[a[1]] = s.perf[a[1]] || {})[a[2]] = v; all = true; }
      } else if (a[0] === 'd') {
        if (!store.playlist(a[2]) || !s.profs.some(function (q) { return q.id === a[1]; })) return;
        if (a[1] !== s.pid) all = true; else if (a[2] === cur) did.user = true;
        b = 'd/' + a[1] + '/' + a[2] + '/'; r = k.slice(b.length); id = r.slice(r.indexOf('/') + 1); u = store.user(a[2], a[1]); users[b] = [a[2], a[1]];
        if (a[3] === 'f') { if (!v) drop(u.fav, id); else if (u.fav.indexOf(id) < 0) u.fav.push(id); }
        else if (a[3] === 'fo') order[b + 'f'] = { l: u.fav, v: v, id: function (y) { return y; } };
        else if (a[3] === 'r') u.recent = Array.isArray(v) ? v.slice(0, 40) : [];
        else if (a[3] === 'c') { if (v) s.lastCh[store.ukey(a[2], a[1])] = v; else delete s.lastCh[store.ukey(a[2], a[1])]; }
        else if (a[3] === 'g') { if (v) u.names[id] = String(v); else delete u.names[id]; }
        else if (a[3] === 'go') u.pins = Array.isArray(v) ? v : [];
        else if (a[3] === 'co') { if (Array.isArray(v) && v.length) u.order[id] = v.map(String); else delete u.order[id]; }
        else if (a[3] === 'fg') u.foot = Array.isArray(v) ? v.map(String) : [];
        else if (a[3] === 'h') { if (v) u.hidden[id] = 1; else delete u.hidden[id]; }
        else if (a[3] === 'v') {
          p = id.slice(id.indexOf('/') + 1); for (i = 0; i < u.vfav.length; i++) if (u.vfav[i].k === a[4] && u.vfav[i].it.id === p) break;
          if (!v) u.vfav.splice(i, 1); else u.vfav.splice(i, 1, { k: a[4], it: v });
        } else if (a[3] === 'vo') order[b + 'v'] = { l: u.vfav, v: v, id: function (y) { return y.k + '/' + y.it.id; } };
        else if (a[3] === 'p') { if (v && v.it) u.prog[id] = { t: +v.t || 0, d: +v.d || 0, at: +v.at || 0, done: v.done ? 1 : 0, k: v.k, it: v.it, ep: v.k === 'series' ? { s: v.s, e: v.e } : undefined }; else delete u.prog[id]; }
      }
    }
  }
  function show(did) {
    if (did.look) F.ui.fx();
    if (did.open) { F.player.stop(); F.src.pl = (F.src.pl && store.playlist(F.src.pl.id)) || null; if (!F.app.screen || !F.app.screen.who) return F.app.start(); }
    if (did.epg && F.src.pl) F.epg.restart();
    if (did.user || did.look) F.emit('user');
    if (did.who || did.look || did.set || did.foot) F.ui.rail.refresh();
    if (did.foot) { F.foot.bell.follow(); if (F.app.screen && F.app.screen.rail === 'football' && !S().football) F.app.go('tv'); else F.emit('foot'); }
    /* El PIN o el perfil infantil han llegado con Ajustes abiertos */
    if (did.set && F.app.screen && F.app.screen.guard) F.app.screen.guard();
    F.emit('sync');
  }

  /* ---- Red ---- */
  function call(path, data, ms, cb) {
    var x = new XMLHttpRequest(), end = false;
    function fin(e, r, st) { if (end) return; end = true; cb(e, r, st); }
    x.open('POST', URL_ + path, true); x.timeout = ms; if (acc.token) x.setRequestHeader('Authorization', 'Bearer ' + acc.token);
    x.onload = function () { var r = null; try { r = JSON.parse(x.responseText); } catch (e) {} if (x.status === 200 && r) fin(null, r); else fin(new Error((r && r.error) || 'El servidor respondió HTTP ' + x.status), null, x.status); };
    x.onerror = function () { fin(new Error('No se pudo conectar con el servidor de la cuenta')); }; x.ontimeout = function () { fin(new Error('El servidor de la cuenta no respondió a tiempo')); };
    x.send(JSON.stringify(data));
    return { stop: function () { end = true; x.abort(); } };
  }
  sy.call = function (path, data) { return new Promise(function (ok, ko) { call(path, data, 15000, function (e, r) { if (e) ko(e); else ok(r); }); }); };

  /* Huella del equipo, igual aunque se reinstale la app: así la cuenta no lo muestra dos veces */
  var eq = ''; try { eq = webapis.productinfo.getDuid(); } catch (e) {} eq = eq ? 'tizen-' + hash('viniptv ' + eq) + '-' + hash(eq + ' viniptv') : '';
  sy.device = function () { return eq; };
  function lost() { F.wire.leave(); on = false; acc = {}; sh = { rev: 0, m: {}, p: {} }; keepAcc(); keep(); F.emit('sync'); }
  function go(ms) { clearTimeout(turn); turn = setTimeout(cycle, ms || 0); }
  function cycle() {
    if (!on || poll || document.hidden) return;
    var f = diff(), send = [], size = 0, keys = Object.keys(sh.p), full = null;
    keys.some(function (k) {
      var v = sh.m[k] && sh.m[k][0] ? f[k] : null; if (v === undefined) v = (full = full || flat(true))[k]; if (v === undefined) v = null;
      size += JSON.stringify(v).length + k.length + 40; if (size > 1e6 || send.length >= 500) return true;
      send.push({ k: k, v: v, t: sh.m[k] ? sh.m[k][1] : now() });
    });
    sy.busy = send.length > 0;
    poll = call('/api/sync', { desde: sh.rev, cambios: send, ahora: now(), espera: send.length ? 0 : 25, equipo: eq }, 45000, function (e, r, st) {
      poll = null; sy.busy = false;
      if (e) { sy.err = e.message; if (st === 401) { lost(); F.ui.toast('Esta TV ya no está conectada a la cuenta'); return; } if (!fails++) { F.log('Sincronizar', e); F.emit('sync'); } return go(Math.min(6e4, 4e3 * Math.pow(2, fails))); }
      off = Math.abs(r.ahora - Date.now()) > 3000 ? r.ahora - Date.now() : 0; keepAcc();
      send.forEach(function (x) { if (sh.m[x.k] && sh.m[x.k][1] === x.t) delete sh.p[x.k]; });
      var bad = fails > 0; fails = 0; sy.err = ''; sy.at = Date.now();
      diff();                                     /* lo que haya cambiado aquí mientras tanto lleva su propia fecha */
      var news = r.cambios.filter(function (x) { return !sh.m[x.k] || sh.m[x.k][1] < x.t; }), did = news.length ? apply(news) : null;
      if (sh.m[SL] && !sh.m[SL][1]) delete sh.m[SL];         /* la cuenta no decía nada: se le dice */
      sh.rev = r.rev; if (send.length || r.cambios.length) keep();
      if (did) show(did); else if (bad || send.length) F.emit('sync');
      notice();
      go();
    });
  }
  sy.on = function () { return !!acc.token; }; sy.mail = function () { return acc.mail || ''; };
  sy.now = function () { if (!on) return; if (poll) { poll.stop(); poll = null; } fails = 0; go(); };
  F.on('dirty', F.debounce(function () { if (!on) return; diff(); if (Object.keys(sh.p).length && !sy.busy) sy.now(); }, 900));
  document.addEventListener('visibilitychange', function () { if (!document.hidden) sy.now(); });
  /* Registro: con «Enviar registro», lo nuevo se manda a la cuenta en grupos; los fallos, enseguida, y el contexto, cada minuto. Un envío fallido no se apunta: se llamaría a sí mismo.
     Lo que se apunta sin cuenta o con el envío desactivado no se manda después */
  var ready = false, sending = false, wait = 0, due = 0, rest = 0;
  function tell() {
    if (!ready) return; if (!on || !S().sendLog) return void F.logTold(F.logLast()); if (sending || !F.trail.on()) return; var l = F.logAfter(F.logTold()); if (!l.length) return;
    var at = Math.max(Date.now() + (l.every(function (x) { return x.soft; }) ? 60000 : 5000), rest); if (wait && at >= due) return;
    clearTimeout(wait); due = at; wait = setTimeout(push, at - Date.now());
  }
  function push() {
    clearTimeout(wait); wait = 0; var l = F.logAfter(F.logTold()).slice(0, 200); if (sending || !F.trail.on() || !l.length) return; sending = true;
    call('/api/registro', { version: F.VERSION, ahora: Date.now(), lineas: l.map(function (x) { return [x.t, x.s]; }) }, 15000, function (e) { sending = false; rest = e ? Date.now() + 3e5 : 0; if (!e) F.logTold(l[l.length - 1].n); if (!e && l.length === 200) push(); else tell(); });
  }
  /* Al salir de la app no se espera al siguiente grupo */
  sy.flush = push;
  F.logged = tell; F.on('dirty', tell); F.on('sync', tell);
  /* Viene encendido: se dice una vez, al conectar la cuenta, y hasta entonces no sale nada. Nunca al actualizar la app: quien ya lo aceptó, con el texto que fuera (logTold, hasta la 2.17.3), sigue igual. Espera a saber si en la cuenta ya se había desactivado y a que no haya nada delante */
  var asking = 0;
  function notice() {
    clearTimeout(asking); if (!on || !S().sendLog || S().logSaid || !S().logAsk || !sy.at) return; if (!F.app.free()) { asking = setTimeout(notice, 1000); return; }
    F.ui.choose('Envío del registro', [{ ic: 'check', n: 'Entendido', act: said }, { ic: 'hide', n: 'No enviar', act: function () { S({ sendLog: false, logSaid: true }); F.ui.toast('No se enviará el registro'); } }],
      'Para encontrar fallos, la app apunta en tu cuenta cómo funciona en este dispositivo: cuándo la abres, qué pantallas usas, cómo se conecta tu lista, qué contesta tu proveedor, cómo van los vídeos y qué falla. No incluye nombres de canales ni de películas, ni tu usuario ni tu contraseña. Lo puede ver quien administra VINIPTV y se borra a las 2 semanas. Se cambia en Ajustes › Acerca de.', said);
  }
  function said() { S({ logSaid: true }); F.trail.device(); }
  F.on('sync', notice);
  /* Las versiones anteriores daban por recibido lo que no conocían (fotos, PIN, claves, fútbol, orden de los canales): se pide otra vez, una sola */
  function fresh(k) { if (/^d\/[^\/]+\/[^\/]+\/(co\/|fg$)/.test(k)) return true; if (acc.v >= 5) return false; if (k.indexOf('wg/') === 0) return true; if (acc.v === 4) return false; if (ball(k)) return true; if (acc.v === 3) return false; return /^(kid|pide|k|b)\//.test(k) || store.EXTRA.indexOf(k.slice(3)) >= 0 && k.indexOf('aj/') === 0; }
  sy.init = function () {
    on = !!acc.token; ready = true; if (S().logTold && !S().logSaid) S({ logSaid: true }); if (!on) return tell();
    /* 7: «Enviar errores» pasa a venir encendido. Con fecha cero, manda lo que haya en la cuenta: quien lo desactivó sigue así */
    if (acc.v !== 8) { if (!(acc.v >= 7)) S({ sendLog: true }); Object.keys(sh.m).forEach(function (k) { if (fresh(k) || !(acc.v >= 2) && k.indexOf('foto/') === 0) delete sh.m[k]; }); if (!(acc.v >= 7)) { sh.m[SL] = [hash(true), 0]; delete sh.p[SL]; } sh.rev = 0; acc.v = 8; keep(); keepAcc(); }
    go(1500); tell();
  };

  /* Primer enlace: manda lo que ya haya en la cuenta y lo de esta TV se suma. */
  sy.join = function (token, mail) {
    acc = { token: token, mail: mail, v: 8 }; if (!S().logSaid) S({ sendLog: true, logAsk: true }); sh = { rev: 0, m: {}, p: {} };
    return sy.call('/api/sync', { desde: 0, cambios: [], ahora: Date.now() }).then(function (r) {
      off = Math.abs(r.ahora - Date.now()) > 3000 ? r.ahora - Date.now() : 0;
      var had = {}, s = S(); r.cambios.forEach(function (x) { had[x.k] = x.v; });
      s.playlists.slice().forEach(function (p) {
        if (had['lista/' + p.id]) return;
        Object.keys(had).some(function (k) { var o = had[k]; if (k.indexOf('lista/') !== 0 || !o || !same(o, p) || store.playlist(k.slice(6))) return false; store.renamePlaylist(p.id, k.slice(6)); if (F.src.pl && F.src.pl.id === p.id) F.src.pl = null; return true; });
      });
      var f = flat(true), l = r.cambios.filter(function (x) {
        var a = x.k.split('/'), m = f[x.k]; if (a[0] !== 'd' || !m || !x.v) return true;
        if (a[3] === 'p') return !(m.at > x.v.at);
        if (a[3] === 'r') x.v = x.v.concat(m.filter(function (k) { return x.v.indexOf(k) < 0; })).slice(0, 40);
        return true;
      });
      apply(l); F.wire.join(); diff(true); sh.rev = r.rev; keepAcc(); keep(); on = true; sy.at = Date.now(); sy.err = ''; F.ui.fx(); F.ui.rail.refresh(); F.foot.bell.follow(); go(200); notice();
    }).catch(function (e) { acc = {}; throw e; });
  };
  sy.leave = function () { if (poll) { poll.stop(); poll = null; } call('/api/salir', {}, 8000, F.noop); lost(); };
})(window.F);
