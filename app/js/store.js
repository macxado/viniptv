/* VINIPTV · almacenamiento. Ajustes en localStorage, listas y guía en IndexedDB. */
(function (F) {
  'use strict';
  var DEF = {
    playlists: [], active: null,
    ua: '', uaVia: 'auto',
    fmt: 'auto', buffer: 0, okFull: false, resumeLast: true, autoNext: true, seekStep: 10, aspect: 'fit', audioLang: '', fx: 'auto', theme: 'night', fps: 'auto',
    epgSource: 'api', epgOffset: 0, epgDays: 1, refreshHours: 24, h12: false,
    lastCh: {}
  };
  var S = null;
  function read(k, d) { try { var v = localStorage.getItem('faro.' + k); return v ? JSON.parse(v) : d; } catch (e) { return d; } }
  function write(k, v) { try { localStorage.setItem('faro.' + k, JSON.stringify(v)); } catch (e) { F.log('localStorage', e); } }

  var store = F.store = {};
  store.set = function (patch) {
    if (!S) { S = read('settings', {}); Object.keys(DEF).forEach(function (k) { if (S[k] === undefined) S[k] = JSON.parse(JSON.stringify(DEF[k])); }); }
    if (patch) { Object.keys(patch).forEach(function (k) { S[k] = patch[k]; }); write('settings', S); }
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
    store.set({ playlists: l, active: s.active === id ? (l[0] ? l[0].id : null) : s.active });
    try { localStorage.removeItem('faro.u.' + id); } catch (e) {}
    delete U[id];
    return store.idbDelPrefix(id + ':');
  };

  /* Datos del usuario por lista: favoritos, recientes, progreso, grupos ocultos. */
  var U = {};
  store.user = function (id) {
    if (!id) return { fav: [], recent: [], vfav: [], prog: {}, hidden: {}, fps: {} };
    if (!U[id]) { var u = read('u.' + id, {}); U[id] = { fav: u.fav || [], recent: u.recent || [], vfav: u.vfav || [], prog: u.prog || {}, hidden: u.hidden || {}, fps: u.fps || {} }; }
    return U[id];
  };
  store.saveUser = function (id) {
    var u = U[id]; if (!u) return;
    var ks = Object.keys(u.prog);
    if (ks.length > 200) { ks.sort(function (a, b) { return u.prog[a].at - u.prog[b].at; }); ks.slice(0, ks.length - 200).forEach(function (k) { delete u.prog[k]; }); }
    write('u.' + id, u);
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
  store.get = function (k) { return op('readonly', function (s) { return s.get(k); }).catch(function () { return mem[k]; }); };
  store.put = function (k, v) { return op('readwrite', function (s) { return s.put(v, k); }).catch(function (e) { F.log('guardar ' + k.replace(/^[^:]+:/, ''), e); mem[k] = v; }); };
  store.del = function (k) { delete mem[k]; return op('readwrite', function (s) { return s.delete(k); }).catch(F.noop); };
  store.idbDelPrefix = function (p) {
    Object.keys(mem).forEach(function (k) { if (k.indexOf(p) === 0) delete mem[k]; });
    return op('readwrite', function (s) { return s.delete(IDBKeyRange.bound(p, p + '\uffff')); }).catch(F.noop);
  };
})(window.F);
