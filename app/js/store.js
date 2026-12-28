/* VINIPTV · almacenamiento. Ajustes en localStorage, listas y guía en IndexedDB. */
(function (F) {
  'use strict';
  var DEF = {
    playlists: [], active: null,
    ua: '', uaVia: 'auto',
    fmt: 'auto', buffer: 0, okFull: false, resumeLast: true, autoNext: true, seekStep: 10, aspect: 'fit', audioLang: '', fx: 'auto', blur: true, theme: 'night', mode: 'dark', tint: '', seed: '', fps: 'auto',
    epgSource: 'api', epgOffset: 0, epgDays: 1, refreshHours: 24, epgHours: 12, epgFill: true, fpsHit: {}, backup: 'all', h12: false, autoUp: true, upSeen: '',
    vch: 'guide', vca: '', vvod: 'posters', listName: false, home: false, noScore: false, subSize: 0, finds: '',                                                       /* vistas: de cada perfil en cada aparato */
    football: false, teams: '', noComps: '', kick: false, kickMin: 0,
    lastCh: {},
    /* Perfiles: los ajustes del que está abierto van arriba; los de los demás, en perf. */
    pid: 'p1', profs: [{ id: 'p1', n: 'Principal', c: 0 }], perf: {}, askWho: true, people: false,
    /* Claves propias de TMDB, OMDb y OpenSubtitles, y control parental: el PIN nunca se guarda tal cual (pin.js) */
    tmdb: '', omdb: '', osub: '', pin: '', pinWord: '', pinFor: 0, pinSet: false, pinBad: 0, pinAt: 0,
    /* Enviar el registro de errores a la cuenta: de toda la casa y encendido de serie. logSaid: en esta TV ya se ha avisado; antes no sale nada. logAsk: hay que avisar, solo al conectar la cuenta */
    sendLog: true, logSaid: false, logAsk: false,
    kids: {}, shut: {}, allow: {}, locks: {}
  };
  var S = null;
  function read(k, d) { try { var v = localStorage.getItem('faro.' + k); return v ? JSON.parse(v) : d; } catch (e) { return d; } }
  function write(k, v) { try { localStorage.setItem('faro.' + k, JSON.stringify(v)); } catch (e) { F.log('localStorage', e); } }

  var store = F.store = {};
  store.PERF = ['theme', 'mode', 'tint', 'seed', 'h12', 'audioLang', 'resumeLast', 'autoNext', 'seekStep'];      /* de cada perfil, en todos sus dispositivos */
  store.OWN = ['vch', 'vca', 'vvod', 'aspect', 'okFull', 'listName', 'home', 'noScore', 'subSize', 'finds'];                                                           /* de cada perfil, solo en esta TV: no se sincronizan */
  /* Fútbol, de cada perfil y en todos sus dispositivos. SETS: listas separadas por comas, que viajan elemento a elemento */
  store.BALL = ['football', 'kick', 'kickMin']; store.SETS = { eq: 'teams', liga: 'noComps' };
  store.HOUSE = ['ua', 'refreshHours', 'epgHours', 'backup', 'epgSource', 'epgOffset'];                       /* de toda la casa */
  /* Lo mismo, pero solo viaja si no es lo de serie: así un dispositivo recién actualizado no pisa con vacíos lo que ya hay */
  store.EXTRA = ['tmdb', 'omdb', 'osub', 'pin', 'pinWord', 'pinFor', 'pinSet', 'sendLog'];
  store.base = function (k) { return DEF[k]; };
  store.many = function () { var s = store.set(); return s.people && s.profs.length > 1; };
  store.set = function (patch) {
    if (!S) { S = read('settings', {}); /* Los perfiles vienen desactivados; quien ya usaba varios en esta TV los conserva */ if (S.people === undefined) S.people = S.useProfs !== false && (S.profs || []).length > 1; delete S.useProfs; Object.keys(DEF).forEach(function (k) { if (S[k] === undefined) S[k] = JSON.parse(JSON.stringify(DEF[k])); }); if (S.fps !== 'never') S.fps = 'auto'; }
    if (patch) { Object.keys(patch).forEach(function (k) { S[k] = patch[k]; }); write('settings', S); F.emit('dirty'); }
    return S;
  };
  store.playlist = function (id) { var l = store.set().playlists; for (var i = 0; i < l.length; i++) if (l[i].id === id) return l[i]; return null; };
  store.active = function () { var s = store.set(); return store.playlist(s.active) || s.playlists[0] || null; };
  store.savePlaylist = function (p) {
    var l = store.set().playlists.slice(), i, found = false;
    for (i = 0; i < l.length; i++) if (l[i].id === p.id) { l[i] = p; found = true; }
    if (!found) l.push(p);
    store.set({ playlists: l });
  };
  store.removePlaylist = function (id) {
    var s = store.set(), l = s.playlists.filter(function (p) { return p.id !== id; });
    store.set({ playlists: l, active: s.active === id ? (l[0] ? l[0].id : null) : s.active }); F.wire.drop(id);
    s.profs.forEach(function (p) { forget(store.ukey(id, p.id)); delete s.allow[p.id + '/' + id]; }); delete s.locks[id]; store.set({});
    return store.idbDelPrefix(id + ':');
  };

  /* Datos del usuario por perfil y lista: favoritos, recientes, progreso, grupos ocultos, orden de los canales de cada grupo (order) y grupos en los que se buscan primero los partidos (foot). El primer perfil conserva la clave de siempre. */
  var U = {}; store.turn = 0;          /* sube con cada cambio en estos datos */
  function forget(k) { try { localStorage.removeItem('faro.u.' + k); } catch (e) {} delete U[k]; delete S.lastCh[k]; }
  store.ukey = function (id, pid) { pid = pid || store.set().pid; return pid === 'p1' ? id : id + '@' + pid; };
  store.last = function (id) { return store.set().lastCh[store.ukey(id)]; };
  store.user = function (id, pid) {
    if (id) id = store.ukey(id, pid);
    if (!id) return { fav: [], recent: [], vfav: [], prog: {}, hidden: {}, names: {}, pins: [], order: {}, foot: [], fps: {} };
    if (!U[id]) { var u = read('u.' + id, {}); U[id] = { fav: u.fav || [], recent: u.recent || [], vfav: u.vfav || [], prog: u.prog || {}, hidden: u.hidden || {}, names: u.names || {}, pins: u.pins || [], order: u.order || {}, foot: u.foot || [], fps: u.fps || {} }; }
    return U[id];
  };
  store.saveUser = function (id, pid) {
    id = store.ukey(id, pid); var u = U[id]; if (!u) return; store.turn++;
    var ks = Object.keys(u.prog);
    if (ks.length > 200) { ks.sort(function (a, b) { return u.prog[a].at - u.prog[b].at; }); ks.slice(0, ks.length - 200).forEach(function (k) { delete u.prog[k]; }); }
    write('u.' + id, u); F.emit('dirty');
  };

  store.profile = function () { var s = store.set(); return s.profs.filter(function (p) { return p.id === s.pid; })[0] || s.profs[0]; };
  store.useProfile = function (pid) {
    var s = store.set(), was = {}, n; if (pid === s.pid) return;
    var ft = store.BALL.concat(['teams', 'noComps']), ks = store.PERF.concat(store.OWN, ft); ks.forEach(function (k) { was[k] = s[k]; }); s.perf[s.pid] = was; n = s.perf[pid] || {}; delete s.perf[pid];
    s.pid = pid; ks.forEach(function (k) { if (n[k] !== undefined) s[k] = n[k]; else if (ft.indexOf(k) >= 0 || k === 'finds') s[k] = DEF[k]; });      /* el fútbol no se hereda: acabaría en la cuenta como si lo hubiera elegido el otro */
    store.set({});
  };
  /* Foto de cada perfil: JPEG en base64. Se pone en la web de la cuenta y va aparte de los ajustes, que se escriben a menudo */
  var fotos = null;
  store.photo = function (pid) { if (!fotos) fotos = read('fotos', {}); return fotos[pid] || ''; };
  store.savePhoto = function (pid, v) { if (store.photo(pid) === (v || '')) return; if (v) fotos[pid] = v; else delete fotos[pid]; write('fotos', fotos); F.emit('dirty'); };
  store.addProfile = function (n, c) { var p = { id: 'u' + Date.now().toString(36) + Math.floor(Math.random() * 1296).toString(36), n: n, c: c }; store.set().profs.push(p); store.set({}); return p; };
  store.dropProfile = function (pid) {
    var s = store.set(); if (s.profs.length < 2) return;
    if (s.pid === pid) store.useProfile(s.profs.filter(function (p) { return p.id !== pid; })[0].id);
    s.playlists.forEach(function (l) { forget(store.ukey(l.id, pid)); }); delete s.perf[pid]; delete s.kids[pid]; delete s.shut[pid]; Object.keys(s.allow).forEach(function (k) { if (k.indexOf(pid + '/') === 0) delete s.allow[k]; }); store.savePhoto(pid, '');
    store.set({ profs: s.profs.filter(function (p) { return p.id !== pid; }) });
  };
  /* La misma lista ya estaba en la cuenta con otro identificador: se adopta aquel sin perder lo de aquí. */
  store.renamePlaylist = function (a, b) {
    var s = store.set();
    s.profs.forEach(function (p) { var x = store.ukey(a, p.id), y = store.ukey(b, p.id), u = store.user(a, p.id); U[y] = u; write('u.' + y, u); if (s.lastCh[x]) s.lastCh[y] = s.lastCh[x]; forget(x); x = p.id + '/' + a; if (s.allow[x]) { s.allow[p.id + '/' + b] = s.allow[x]; delete s.allow[x]; } });
    F.wire.rename(a, b); if (s.locks[a]) { s.locks[b] = s.locks[a]; delete s.locks[a]; }
    s.playlists.forEach(function (l) { if (l.id === a) l.id = b; }); store.set({ active: s.active === a ? b : s.active });
    return store.idbDelPrefix(a + ':');
  };

  var dbp = null, mem = {};
  function db() {
    if (dbp) return dbp;
    dbp = new Promise(function (ok, ko) {
      var r;
      try { r = indexedDB.open('faro', 1); } catch (e) { return ko(e); }
      r.onupgradeneeded = function () { r.result.createObjectStore('kv'); };
      r.onsuccess = function () { ok(r.result); };
      r.onerror = function () { ko(r.error); };
    });
    dbp.catch(function (e) { F.log('IndexedDB no disponible, se usa memoria', e); });
    return dbp;
  }
  function op(mode, fn) {
    return db().then(function (d) {
      return new Promise(function (ok, ko) {
        var tx = d.transaction('kv', mode), r = fn(tx.objectStore('kv'));
        tx.oncomplete = function () { ok(r && r.result); };
        tx.onerror = tx.onabort = function () { ko(tx.error || new Error('IndexedDB')); };
      });
    });
  }
  store.get = function (k) { return op('readonly', function (s) { return s.get(k); }).then(function (v) { return v === undefined ? mem[k] : v; }, function () { return mem[k]; }); };
  /* Promesa: verdadero si ha quedado guardado. Si no cabe, se quitan los catálogos enteros, que solo sirven para buscar y se vuelven a pedir, y se repite */
  store.put = function (k, v) {
    function put() { return op('readwrite', function (s) { return s.put(v, k); }).then(function () { delete mem[k]; return true; }); }
    return put().catch(function (e) { if (!/quota/i.test(e && e.name)) throw e; return op('readwrite', function (s) { store.set().playlists.forEach(function (p) { ['movie', 'series'].forEach(function (x) { var o = p.id + ':vod:all3:' + x; if (o !== k) s.delete(o); }); }); }).then(put); })
      .catch(function (e) { F.log('guardar ' + k.replace(/^[^:]+:/, ''), e); mem[k] = v; return false; });
  };
  store.del = function (k) { delete mem[k]; return op('readwrite', function (s) { return s.delete(k); }).catch(F.noop); };
  store.idbDelPrefix = function (p) {
    Object.keys(mem).forEach(function (k) { if (k.indexOf(p) === 0) delete mem[k]; });
    return op('readwrite', function (s) { return s.delete(IDBKeyRange.bound(p, p + '\uffff')); }).catch(F.noop);
  };
})(window.F);
