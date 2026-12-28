/* VINIPTV · origen de datos: misma interfaz para Xtream Codes y M3U. */
(function (F) {
  'use strict';
  var src = F.src = { pl: null, live: null, groups: null, kinds: { movie: false, series: false } };

  src.ua = function (pl) { return (pl && pl.ua) || F.store.set().ua || ''; };

  /* Acepta "servidor:puerto", URLs con /c/, player_api.php o un get.php completo. */
  src.parseServer = function (s) {
    s = String(s || '').trim();
    if (!s) return '';
    if (!/^https?:\/\//i.test(s)) s = 'http://' + s;
    return s.replace(/[?#].*$/, '').replace(/\/(player_api|get|xmltv|panel_api)\.php$/i, '').replace(/\/c\/?$/i, '').replace(/\/+$/, '');
  };
  src.xtreamFromUrl = function (u) {
    var m = /^(https?:\/\/.+?)\/(?:get|player_api|xmltv)\.php\?(.*)$/i.exec(String(u).trim()), q = {};
    if (!m) return null;
    m[2].split('&').forEach(function (kv) { var i = kv.indexOf('='); try { q[kv.slice(0, i)] = decodeURIComponent(kv.slice(i + 1)); } catch (e) {} });
    return q.username && q.password ? { server: m[1], user: q.username, pass: q.password } : null;
  };

  /* Normaliza y valida una lista. Devuelve el texto del problema, o '' si está bien. */
  src.check = function (p) {
    if (p.type === 'xtream') {
      var x = src.xtreamFromUrl(p.server || ''); if (x) { p.server = x.server; p.user = x.user; p.pass = x.pass; }
      p.server = src.parseServer(p.server);
      if (!p.server || !p.user || !p.pass) return 'Escribe el servidor, el usuario y la contraseña.';
    } else {
      if (!p.url) return 'Escribe la dirección de la lista.';
      if (!/^https?:\/\//i.test(p.url)) p.url = 'http://' + p.url;
    }
    var seen = {}; seen[p.type === 'xtream' ? p.server : p.url] = 1;
    p.alt = String(p.alt || '').split(/[,;\s]+/).map(function (a) { return p.type === 'xtream' ? src.parseServer(a) : a && !/^https?:\/\//i.test(a) ? 'http://' + a : a; }).filter(function (a) { if (!a || seen[a]) return false; seen[a] = 1; return true; }).join(', ');
    if (!p.name) p.name = (/^https?:\/\/([^\/:]+)/i.exec(p.server || p.url) || [0, 'Mi lista'])[1];
    return '';
  };

  /* Servidores de la lista, primero el último que funcionó. El principal se vuelve a probar en cada actualización. */
  var good = {};
  src.bases = function (pl) {
    var l = [pl.server].concat(String(pl.alt || '').split(', ').filter(Boolean)), g = good[pl.id] || pl.okSrv, i = l.indexOf(g);
    if (i > 0) { l.splice(i, 1); l.unshift(g); } return l;
  };
  src.base = function (pl) { return src.bases(pl)[0]; };
  /* Prueba f(servidor) con cada uno hasta que alguno conteste */
  function any(pl, l, f) {
    return l.slice(1).reduce(function (a, b) { return a.catch(function (e) { F.log('Servidor de reserva', e); return f(b).then(function (r) { if (pl.id) good[pl.id] = b; return r; }); }); }, f(l[0]));
  }
  function api(pl, action, extra) { return any(pl, src.bases(pl), function (b) { return ask(b, pl, action, extra); }); }
  function ask(b, pl, action, extra) {
    var u = b + '/player_api.php?username=' + encodeURIComponent(pl.user) + '&password=' + encodeURIComponent(pl.pass) + (action ? '&action=' + action : '') + (extra || '');
    return F.net.json(u, pl, action && /streams|series$/.test(action) ? 120000 : 30000);
  }
  src.api = api;
  function arr(x) { if (Array.isArray(x)) return x; if (x && typeof x === 'object') return Object.keys(x).map(function (k) { return x[k]; }); return []; }
  src.arr = arr;
  function img(s) { return typeof s === 'string' && /^https?:/i.test(s) ? s : ''; }

  src.login = function (pl) {
    return api(pl, '').then(function (r) {
      var u = r && r.user_info;
      if (!u || String(u.auth) === '0') throw new Error('Usuario o contraseña incorrectos');
      if (u.status && !/^(active|trial)$/i.test(u.status)) throw new Error('La cuenta está ' + ({ expired: 'caducada', banned: 'bloqueada', disabled: 'desactivada' }[String(u.status).toLowerCase()] || u.status));
      var si = r.server_info || {}, off = 0;
      if (si.time_now && si.timestamp_now) {
        var m = /(\d+)-(\d+)-(\d+) (\d+):(\d+):(\d+)/.exec(si.time_now);
        if (m) off = Math.round((Date.UTC(+m[1], m[2] - 1, +m[3], +m[4], +m[5], +m[6]) / 1000 - si.timestamp_now) / 900) * 900;
      }
      F.note('Cuenta del proveedor: ' + F.trail.read(r).t);
      pl.info = { exp: +u.exp_date || 0, max: +u.max_connections || 0, act: +u.active_cons || 0, fm: arr(u.allowed_output_formats), off: off };
      return pl;
    });
  };

  /* Descarga canales y grupos. prog(texto) informa del avance. */
  src.refresh = function (pl, prog, auto) {
    prog = prog || F.noop;
    var job = pl.type === 'xtream' ? refreshX(pl, prog) : refreshM(pl, prog);
    return job.then(function (d) {
      /* Un panel con problemas puede contestar bien, pero sin canales: no se cambia una lista buena por nada */
      if (pl.type === 'xtream' && !d.chans.length && pl.count) throw new Error('El servidor no ha enviado ningún canal. Se conserva la lista anterior');
      d.t = Date.now(); var as = src.pl && src.pl.id === pl.id && same(d, src.data); d.rev = as ? src.data.rev || src.data.t : d.t;
      pl.updated = d.t; pl.count = d.chans.length;
      if (pl.type === 'm3u') { pl.movies = (d.mc || []).reduce(function (n, g) { return n + g.c; }, 0); pl.shows = (d.sc || []).reduce(function (n, g) { return n + g.c; }, 0); pl.counted = d.t; }
      F.store.savePlaylist(pl);
      return F.store.put(pl.id + ':live', d).then(function () { if (src.pl && src.pl.id === pl.id) use(pl, d, auto && as); return d; });
    });
  };
  /* ¿Ha llegado lo mismo que había? Entonces la guía cargada sigue valiendo, y d.rev, que dice de cuándo son estos canales, no cambia */
  function same(a, b) {
    function eq(x, y) { var k, n = 0; for (k in x) { if (x[k] !== y[k]) return false; n++; } for (k in y) n--; return !n; }
    return !!b && a.chans.length === b.chans.length && a.groups.length === b.groups.length && JSON.stringify(a.epg) === JSON.stringify(b.epg) &&
      a.groups.every(function (g, i) { return g.id === b.groups[i].id && g.n === b.groups[i].n; }) && a.chans.every(function (c, i) { return eq(c, b.chans[i]); });
  }

  function refreshX(pl, prog) {
    prog('Comprobando la cuenta…');
    var cats; good[pl.id] = pl.server;
    return src.login(pl).then(function () {
      prog('Descargando grupos…');
      return api(pl, 'get_live_categories');
    }).then(function (c) {
      cats = arr(c).map(function (x) { return { id: String(x.category_id), n: x.category_name || 'Sin nombre' }; });
      prog('Descargando canales…');
      return api(pl, 'get_live_streams');
    }).then(function (l) {
      var seen = {}, known = {}, other = false;
      cats.forEach(function (c) { known[c.id] = 1; });
      var chans = arr(l).map(function (s, i) {
        var g = String(s.category_id || (s.category_ids && s.category_ids[0]) || ''), k = 'x' + s.stream_id;
        if (seen[k]) return null; seen[k] = 1;
        if (!known[g]) { g = '?'; other = true; }
        var c = { k: k, i: s.stream_id, n: String(s.name || 'Canal ' + s.stream_id).trim(), l: img(s.stream_icon), g: g, e: s.epg_channel_id || '', num: +s.num || i + 1 };
        if (+s.tv_archive) { c.a = +s.tv_archive_duration || 1; c.ct = 'xtream'; }
        if (img(s.direct_source) && !s.stream_id) c.u = s.direct_source;
        return c;
      }).filter(Boolean);
      if (other) cats.push({ id: '?', n: 'Sin grupo' });
      return (chans.length ? F.store.idbDelPrefix(pl.id + ':vod') : Promise.resolve()).then(function () { return { chans: chans, groups: cats, epg: [], movie: true, series: true }; });
    });
  }

  function refreshM(pl, prog) {
    var p;
    prog('Descargando la lista…');
    return any({}, [pl.url].concat(String(pl.alt || '').split(', ').filter(Boolean)), function (url) { p = new F.M3U(); return F.net.stream(url, pl, function (b) { return p.bytes(b); }, function (got, total) {
      prog('Descargando la lista… ' + (total ? Math.round(got * 100 / total) + ' %' : (got / 1048576).toFixed(1) + ' MB'));
    }); }).then(function () {
      p.end();
      if (!p.ok || (!p.chans.length && !p.nMovies && !p.nSeries)) throw new Error('La dirección no contiene una lista M3U válida');
      prog('Guardando…');
      return F.store.idbDelPrefix(pl.id + ':vod');
    }).then(function () {
      var jobs = [], out = {};
      [['movie', p.movies], ['series', p.series]].forEach(function (t) {
        out[t[0]] = Object.keys(t[1]).map(function (g, i) { jobs.push([pl.id + ':vod:' + t[0] + ':' + i, t[1][g]]); return { id: String(i), n: g, c: t[1][g].length }; });
      });
      return jobs.reduce(function (a, j) { return a.then(function () { return F.store.put(j[0], j[1]); }); }, Promise.resolve()).then(function () {
        return { chans: p.chans, groups: p.groups, epg: p.epg, movie: out.movie.length > 0, series: out.series.length > 0, mc: out.movie, sc: out.series };
      });
    });
  }

  /* calm: los canales son los mismos, así que la guía no se vuelve a empezar */
  function use(pl, d, calm) {
    var cnt = {};
    src.pl = pl; src.live = d.chans; src.t = d.t; src.data = d; src.byKey = {};
    d.chans.forEach(function (c) { src.byKey[c.k] = c; cnt[c.g] = (cnt[c.g] || 0) + 1; });
    src.groups = d.groups.filter(function (g) { g.c = cnt[g.id] || 0; return g.c; });
    src.kinds = { movie: d.movie, series: d.series };
    src.mem = {};
    if (techOf !== pl.id) src.loadTech(pl);
    if (!calm) F.epg.reset(pl); F.note('Lista ' + (calm ? 'actualizada, sin cambios en los canales: ' : 'abierta: ') + (pl.type === 'm3u' ? 'M3U' : 'Xtream') + ', ' + F.trail.host(pl) + (pl.alt ? ', ' + pl.alt.split(', ').length + ' de reserva' : '') + ', ' + d.chans.length + ' canales en ' + d.groups.length + ' grupos, guardada hace ' + F.trail.ago(Date.now() - d.t) + (pl.info ? ', cuenta con ' + pl.info.max + (pl.info.max === 1 ? ' conexión' : ' conexiones') + (pl.info.exp ? ', caduca el ' + F.date(pl.info.exp * 1000) : '') : '') + ', ' + F.trail.way(pl.id));
    F.emit('source');
  }

  /* Abre la lista activa: primero lo guardado, luego actualiza si toca. */
  src.open = function (pl, prog) {
    return F.store.get(pl.id + ':live').then(function (d) {
      if (!d) { src.pl = pl; return src.refresh(pl, prog).then(function (n) { if (!src.live) use(pl, n); }); }        /* la cuenta puede soltar la lista mientras se descarga */
      use(pl, d);
      if (src.old(F.store.set().refreshHours, d.t, true)) { tried = Date.now(); setTimeout(function () { if (src.data === d) renew(pl); }, 20000); }          /* primero, que se vea algo */
    });
  };
  function renew(pl) { tried = Date.now(); src.refresh(pl, null, true).then(function () { F.ui.toast('Lista actualizada'); }, function (e) { F.log('Actualización automática', e); }); }
  /* h: horas; -1, al abrir; 0, solo a mano */
  var tried = 0;
  src.old = function (h, t, opening) { return h < 0 ? !!opening : h > 0 && Date.now() - t > h * 36e5; };
  /* Con la app abierta. Si falla, espera media hora para volver a probar. */
  src.auto = function () {
    var pl = src.pl; if (!pl || !src.data || Date.now() - tried < 18e5 || !src.old(F.store.set().refreshHours, src.t)) return;
    renew(pl);
  };

  /* ---- Perfil infantil y bloqueos (pin.js). Claves de grupo, las de F.grp.key ---- */
  var NONE = {};
  function lid() { return src.pl ? src.pl.id : ''; }
  function allow() { return F.store.set().allow[F.store.set().pid + '/' + lid()] || NONE; }
  function locks() { return F.pin.on() && F.store.set().locks[lid()] || NONE; }
  src.kid = function () { var s = F.store.set(); return !!s.kids[s.pid]; };
  /* Ni oculto ni fuera de lo permitido en un perfil infantil */
  src.sees = function (k) { return !F.store.user(lid()).hidden[k] && (!src.kid() || !!allow()[k]); };
  src.locked = function (k) { return !!locks()['g/' + k]; };
  /* Bloqueado y sin abrir con el PIN: lo que hay dentro no sale en ninguna otra parte */
  src.closed = function (k) { return src.locked(k) && !F.pin.free('g/' + k); };
  /* El bloqueo que hay que abrir para ver el canal, o vacío */
  src.lockOf = function (c) { var l = locks(); return l['c/' + c.k] ? 'c/' + c.k : l['g/' + c.g] ? 'g/' + c.g : ''; };
  src.free = function (c) { var k; return (!src.kid() || !!allow()[c.g]) && (!(k = src.lockOf(c)) || F.pin.free(k)); };
  function mine(l) { var a = allow(), kid = src.kid(); return l.map(function (k) { return src.byKey[k]; }).filter(function (c) { return c && (!kid || a[c.g]); }); }
  function openTo() { var m = {}; return function (g) { if (m[g] === undefined) m[g] = src.sees(g) && !src.closed(g); return m[g]; }; }
  /* Grupo de un título. Lo que llega de otros dispositivos no lo trae: se busca en el catálogo */
  var places = {};
  function guarded() { return src.kid() || F.pin.on() && Object.keys(locks()).some(function (k) { return /^g\/(movie|series)\//.test(k); }); }
  src.place = function (kind, it) {
    var m = places[kind]; if (it.g || !guarded()) return Promise.resolve(it.g || ''); if (m && m.t === src.live) return Promise.resolve(m.by[it.id] || '');
    var t = src.live; return src.vodAll(kind).then(function (l) { var by = {}; l.forEach(function (x) { by[x.id] = x.g; }); if (t === src.live) places[kind] = { t: t, by: by }; return by[it.id] || ''; }, function () { return ''; });
  };
  /* Favoritos y a medias en un perfil infantil: solo lo permitido. Mientras no se sepa, no se enseña */
  src.seesItem = function (kind, it) { if (!src.kid()) return true; var m = places[kind], g = it.g || m && m.t === src.live && m.by[it.id]; return !!g && !!allow()[kind + '/' + g]; };

  /* Igual, y además sin lo que pide el PIN. Para la pantalla de inicio */
  src.openItem = function (kind, it) { if (!guarded()) return true; var m = places[kind], g = it.g || m && m.t === src.live && m.by[it.id]; return !!g && (!src.kid() || !!allow()[kind + '/' + g]) && !src.closed(kind + '/' + g); };

  /* Todos los canales, grupo a grupo y en el orden elegido. El proveedor puede mandarlos mezclados. Se rehace solo si cambia el orden */
  var laid = {};
  function lay() {
    var u = me(), k, by, out, rank; if (laid.live === src.live && laid.u === u && laid.turn === F.store.turn) return laid.l;
    k = JSON.stringify([u.pins, u.order]); if (laid.live !== src.live || laid.k !== k) {
      by = {}; out = []; (src.live || []).forEach(function (c) { (by[c.g] = by[c.g] || []).push(c); }); rank = grp.dress('live', src.groups || []).map(function (g) { return g.id; });
      rank.concat(Object.keys(by).filter(function (g) { return rank.indexOf(g) < 0; })).forEach(function (g) { var l = by[g], i; if (!l) return; if (u.order[g]) l = turned(l, u.order[g]); for (i = 0; i < l.length; i++) out.push(l[i]); }); laid = { l: out };
    }
    laid.live = src.live; laid.u = u; laid.k = k; laid.turn = F.store.turn; return laid.l;
  }
  function turned(l, ks) { var at = {}; ks.forEach(function (k, i) { if (at[k] === undefined) at[k] = i; }); return l.map(function (c, i) { return [at[c.k] === undefined ? 1e6 + i : at[c.k], c]; }).sort(function (a, b) { return a[0] - b[0]; }).map(function (x) { return x[1]; }); }
  /* Guarda el orden de los canales de un grupo. Los que lleguen nuevos quedan detrás, como los mande el proveedor */
  src.sortIn = function (gid, order) {
    var at = {}, n = 0, seen = {}, l; (src.live || []).forEach(function (c) { if (c.g === gid && at[c.k] === undefined) at[c.k] = n++; });
    l = head(order.filter(function (k) { return at[k] !== undefined && !seen[k] && (seen[k] = 1); }), at); if (heavy(l)) return false;
    if (l.length) me().order[gid] = l; else delete me().order[gid]; kept(); return true;
  };
  /* Lo que hay que anotar de ks para recordar su orden: el resto ya va como en at */
  function head(ks, at) { var n = ks.length - 1; while (n > 0 && at[ks[n - 1]] < at[ks[n]]) n--; return ks.slice(0, Math.max(n, 0)); }
  function heavy(l) { return unescape(encodeURIComponent(JSON.stringify(l))).length > 60000; }
  /* De dónde es cada grupo, como en foot.place. Si se le ha cambiado el nombre, también cuenta el del proveedor */
  var from = {};
  src.lands = function () { var l = grp.dress('live', src.groups || []), m; if (from.l === l) return from.m; m = {}; l.forEach(function (g) { m[g.id] = F.foot.origin(g.n, 0, true) || (g.o ? F.foot.origin(g.o, 0, true) : 0); }); from = { l: l, m: m }; return m; };
  src.groupOf = function (c) { return grp.dress('live', src.groups || []).filter(function (g) { return g.id === c.g; })[0] || null; };

  /* Los canales, repartidos por grupos. Se hace una vez por lista y orden; «Todos» y «TV a la carta», además, cada vez que cambia lo que se puede ver. Quien los pide no los modifica */
  var cut = {};
  function parts() { var l = lay(), i, g; if (cut.l === l) return cut; cut = { l: l, by: {}, gs: [], k: null }; for (i = 0; i < l.length; i++) { g = l[i].g; if (!cut.by[g]) { cut.by[g] = []; cut.gs.push(g); } cut.by[g].push(l[i]); } return cut; }
  function open() {
    var x = parts(), ok = openTo(), k = x.gs.map(function (g) { return ok(g) ? 1 : 0; }).join(''); if (x.k === k) return x;
    x.k = k; x.all = k.indexOf('0') < 0 ? x.l : x.l.filter(function (c) { return ok(c.g); }); x.past = x.all.filter(function (c) { return c.a > 0; }); return x;
  }
  src.channels = function (gid) {
    if (gid === '*') return open().all; if (gid === 'past') return open().past;
    if (gid === 'fav') return mine(me().fav); if (gid === 'recent') return mine(me().recent);
    if (src.closed(gid) || src.kid() && !allow()[gid]) return [];
    return parts().by[gid] || [];
  };
  /* El nombre de un grupo de Directo, si se puede ver */
  src.nameOf = function (gid) {
    if (gid === '*') return 'Todos los canales'; if (gid === 'fav') return 'Favoritos'; if (gid === 'recent') return 'Recientes';
    var g = src.groupOf({ g: gid }); return g && src.sees(g.id) ? g.n : '';
  };
  src.liveGroups = function () {
    var past = src.channels('past');
    return [{ id: 'fav', n: 'Favoritos', ic: 'star', c: src.channels('fav').length }, { id: 'recent', n: 'Recientes', ic: 'clock', c: src.channels('recent').length }, { id: '*', n: 'Todos los canales', ic: 'tv', c: src.channels('*').length }]
      .concat(past.length ? [{ id: 'past', n: 'TV a la carta', ic: 'back', c: past.length }] : []).concat(F.grp.shown('live', F.grp.dress('live', src.groups || [])));
  };

  /* URL de directo. Devuelve las alternativas en orden de intento. */
  src.liveUrls = function (pl, ch) {
    if (ch.u) return [ch.u];
    var rest = '/live/' + encodeURIComponent(pl.user) + '/' + encodeURIComponent(pl.pass) + '/' + ch.i + '.', bs = src.bases(pl), out = [], f = pl.fmt || F.store.set().fmt, fm = (pl.info && pl.info.fm) || [];
    var order = f === 'ts' || f === 'm3u8' ? [f] : fm.length && fm.indexOf('m3u8') < 0 ? ['ts', 'm3u8'] : ['m3u8', 'ts'];
    if (order[1] && pl.okFmt && pl.okFmt !== order[0]) order.reverse();
    /* Si ya se sabe qué formato funciona, antes se cambia de servidor que de formato */
    if (pl.okFmt) order.forEach(function (x) { bs.forEach(function (b) { out.push(b + rest + x); }); }); else bs.forEach(function (b) { order.forEach(function (x) { out.push(b + rest + x); }); });
    return out;
  };
  /* El mismo canal en esta lista (primero la calidad más parecida) y en las demás ya descargadas. [{pl, ch}] */
  src.copies = function (pl, ch) {
    var how = F.store.set().backup, same = F.sameChan(ch.n), q = F.quality_(ch.n), out = [];
    function pickFrom(p, l) { l.filter(function (c) { return (p !== pl || c.k !== ch.k) && same(c.n); }).map(function (c) { return { pl: p, ch: c, q: F.quality_(c.n) }; }).sort(function (a, b) { return Math.abs(a.q - q) - Math.abs(b.q - q) || b.q - a.q; }).slice(0, 4).forEach(function (x) { out.push(x); }); }
    pickFrom(pl, src.live || []);
    return F.store.set().playlists.filter(function (p) { return how !== 'list' && p.id !== pl.id; }).reduce(function (a, p) {
      return a.then(function () { return F.store.get(p.id + ':live'); }).then(function (d) { if (d) pickFrom(p, d.chans); }).catch(F.noop);
    }, Promise.resolve()).then(function () { return out.slice(0, 8); });
  };
  src.worked = function (pl, url) {
    var f = url.split('.').pop(), b = pl.type === 'xtream' && src.bases(pl).filter(function (x) { return url.indexOf(x + '/') === 0; })[0];
    if (!b || !/^(ts|m3u8)$/.test(f)) return; good[pl.id] = b; if (pl.okFmt !== f || (pl.okSrv || pl.server) !== b) { pl.okFmt = f; pl.okSrv = b; F.store.savePlaylist(pl); }
  };
  /* Variables de las listas M3U: {utc}, ${start}, {duration:60}, {utc:Y-m-d:H-M}… */
  function fill(t, s, e, now) {
    var v = { utc: s, start: s, utcend: e, end: e, lutc: now, now: now, timestamp: now, duration: e - s, offset: now - s };
    function date(at, f) { var d = new Date(at * 1000), x = { Y: d.getFullYear(), m: F.p2(d.getMonth() + 1), d: F.p2(d.getDate()), H: F.p2(d.getHours()), M: F.p2(d.getMinutes()), S: F.p2(d.getSeconds()) }; return f.replace(/[YmdHMS]/g, function (c) { return x[c]; }); }
    return t.replace(/\$?\{(\w+)(?::([^}]+))?\}/g, function (m, k, f) {
      if (/^[YmdHMS]$/.test(k)) return date(s, k); if (v[k] === undefined) return m; if (!f) return v[k];
      return k === 'duration' || k === 'offset' ? (+f > 0 ? Math.floor(v[k] / +f) : v[k]) : date(v[k], f);
    });
  }
  src.canArchive = function (ch, p) { return !!(ch.a && p && p[0] < Date.now() && p[0] > Date.now() - ch.a * 864e5); };
  /* Direcciones de un programa anterior, en orden de intento. Mismas que Source.archiveUrls en Android */
  src.archiveUrls = function (pl, ch, p, now) {
    var s = Math.floor(p[0] / 1000), e = Math.floor(p[1] / 1000), mins = Math.ceil((e - s) / 60) + 5, x, fs = /^(flussonic|fs)/.test(ch.ct); now = now || Math.floor(Date.now() / 1000);
    function panel(h, u, w, id, off) {
      var d = new Date((s + off) * 1000), at = d.getUTCFullYear() + '-' + F.p2(d.getUTCMonth() + 1) + '-' + F.p2(d.getUTCDate()) + ':' + F.p2(d.getUTCHours()) + '-' + F.p2(d.getUTCMinutes()), b = h + '/timeshift/' + u + '/' + w + '/' + mins + '/' + at + '/' + id;
      return [b + '.ts', b + '.m3u8', h + '/streaming/timeshift.php?username=' + u + '&password=' + w + '&stream=' + id + '&start=' + at + '&duration=' + mins];
    }
    if (ch.ct === 'xtream') return panel(src.base(pl), encodeURIComponent(pl.user), encodeURIComponent(pl.pass), ch.i, (pl.info && pl.info.off) || 0);
    /* Una M3U sacada de un panel Xtream se reconoce por sus direcciones, aunque no diga cómo es su archivo */
    if ((ch.ct === 'xc' || (!ch.cs && /^(1|true|default|append|timeshift)?$/.test(ch.ct || ''))) && (x = /^(https?:\/\/[^\/]+)\/(?:live\/)?([^\/]+)\/([^\/]+)\/(\d+)(?:\.\w+)?$/.exec(ch.u))) return panel(x[1], x[2], x[3], x[4], -new Date(p[0]).getTimezoneOffset() * 60);
    if (fs && ch.u.indexOf('.m3u8') >= 0) return [ch.u.replace(/\/([^\/.]+)\.m3u8/, '/$1-' + s + '-' + (e - s) + '.m3u8')];
    if (fs && /\/mpegts(\?|$)/.test(ch.u)) return [ch.u.replace(/\/mpegts(?=\?|$)/, '/timeshift_abs-' + s + '.ts')];
    if (ch.cs) { x = fill(ch.cs, s, e, now); return [/^https?:/i.test(x) ? x : x.charAt(0) === '?' && ch.u.indexOf('?') >= 0 ? ch.u + '&' + x.slice(1) : ch.u + x]; }
    return [ch.u + (ch.u.indexOf('?') < 0 ? '?' : '&') + 'utc=' + s + '&lutc=' + now];
  };

  /* ---- Películas y series ---- */
  /* Mismo plazo que los canales; al actualizar la lista se vacía */
  function ttl_() { var h = F.store.set().refreshHours; return h > 0 ? h * 36e5 : 0; }
  function cached(key, ttl, make) {
    if (src.mem[key]) return src.mem[key];
    var full = src.pl.id + ':vod:' + key, mem = src.mem;
    var p = mem[key] = F.store.get(full).then(function (v) {
      if (v && (!ttl || Date.now() - v.t < ttl)) return v.d;
      return make().then(function (d) { F.store.put(full, { t: Date.now(), d: d }); return d; });
    });
    p.catch(function () { delete mem[key]; });
    return p;
  }
  function slim(kind, s) {
    return kind === 'movie'
      ? { id: 'x' + s.stream_id, i: s.stream_id, n: String(s.name || '').trim(), l: img(s.stream_icon), r: parseFloat(s.rating) || 0, x: s.container_extension || 'mp4', g: String(s.category_id || ''), y: String(s.year || '').slice(0, 4), ad: +s.added || 0 }
      : { id: 'x' + s.series_id, i: s.series_id, n: String(s.name || '').trim(), l: img(s.cover), r: parseFloat(s.rating) || 0, g: String(s.category_id || ''), y: String(s.releaseDate || s.release_date || '').slice(0, 4), ad: +s.last_modified || 0 };
  }
  src.vodCats = function (kind) {
    if (src.pl.type === 'm3u') return Promise.resolve(src.data[kind === 'movie' ? 'mc' : 'sc'] || []);
    return cached('cats:' + kind, ttl_(), function () {
      return api(src.pl, kind === 'movie' ? 'get_vod_categories' : 'get_series_categories').then(function (l) { return arr(l).map(function (c) { return { id: String(c.category_id), n: c.category_name || 'Sin nombre' }; }); });
    });
  };
  /* ---- Grupos: ocultos, con otro nombre y en otro orden ----
     Clave: la del canal tal cual; las demás, «movie/…» y «series/…». En una M3U el número del grupo cambia al actualizar: vale el nombre. */
  var grp = F.grp = {};
  var worn = {};
  function me() { return F.store.user(src.pl && src.pl.id); }
  grp.key = function (kind, g) { return kind === 'live' ? g.id : kind + '/' + (src.pl.type === 'm3u' ? g.o || g.n : g.id); };
  grp.dress = function (kind, l) {
    var u = me(), at = {}, w; if (!u.pins.length && !Object.keys(u.names).length) return l;
    w = worn[kind]; if (w && w.l === l && w.u === u && w.turn === F.store.turn) return w.r; w = { l: l, u: u, turn: F.store.turn }; w.r = wear(kind, l, u, at); worn[kind] = w; return w.r;
  };
  function wear(kind, l, u, at) {
    u.pins.forEach(function (k, i) { at[k] = i; });
    return l.map(function (g, i) { var k = grp.key(kind, g), n = u.names[k], o = g; if (n) { o = {}; Object.keys(g).forEach(function (q) { o[q] = g[q]; }); o.n = n; o.o = g.n; } return { g: o, i: at[k] === undefined ? 1e6 + i : at[k] }; })
      .sort(function (a, b) { return a.i - b.i; }).map(function (x) { return x.g; });
  }
  grp.shown = function (kind, l) { return l.filter(function (g) { return src.sees(grp.key(kind, g)); }); };
  function kept() { F.store.saveUser(src.pl.id); }
  /* Cambia si se oculta, renombra o mueve algo, aquí o en otro dispositivo */
  grp.sign = function () { var u = me(); return JSON.stringify([src.pl.id, Object.keys(u.hidden), u.names, u.pins, u.order, u.foot, src.kid() && Object.keys(allow()), Object.keys(locks()), F.pin.sign()]); };
  grp.hide = function (ks, on) { var h = me().hidden; ks.forEach(function (k) { if (on) h[k] = 1; else delete h[k]; }); kept(); };
  grp.name = function (k, n) { if (n) me().names[k] = n; else delete me().names[k]; kept(); };
  /* Guarda el orden elegido. Solo se anota el principio de la lista: desde donde coincide con el del proveedor no hace falta */
  grp.sort = function (kind, order, base) {
    var at = {}, ks, p; base.forEach(function (g, i) { at[grp.key(kind, g)] = i; });
    ks = order.map(function (g) { return grp.key(kind, g); }); 
    p = me().pins.filter(function (k) { return at[k] === undefined; }).concat(head(ks, at)); if (heavy(p)) return false;
    me().pins = p; kept(); return true;
  };
  grp.sorted = function (kind, base) { var p = me().pins; return base.some(function (g) { return p.indexOf(grp.key(kind, g)) >= 0; }); };
  /* Catálogo entero sin los grupos ocultos, para buscar */
  src.findable = function (kind) {
    var ok = openTo(); if (!src.kid() && !Object.keys(me().hidden).some(function (k) { return k.indexOf(kind + '/') === 0; }) && !Object.keys(locks()).some(function (k) { return k.indexOf('g/' + kind + '/') === 0; })) return src.vodAll(kind);
    if (src.pl.type !== 'm3u') return src.vodAll(kind).then(function (l) { return l.filter(function (x) { return ok(kind + '/' + x.g); }); });
    return src.vodCats(kind).then(function (l) { return Promise.all(grp.shown(kind, l).filter(function (c) { return !src.closed(grp.key(kind, c)); }).map(function (c) { return src.vodItems(kind, c.id); })); }).then(function (l) { return [].concat.apply([], l); });
  };
  /* Cuántas películas y series tiene la lista. Una vez por actualización; se cuenta al vuelo, sin guardar ni interpretar el catálogo. */
  src.tally = function (pl) {
    if (pl.type !== 'xtream' || !pl.updated || pl.counted >= pl.updated) return Promise.resolve(false);
    var t = pl.updated;
    function n(action, key) {
      var pat = '"' + key + '"', cs = pat.split('').map(function (x) { return x.charCodeAt(0); }), len = cs.length, at = 0, c = 0, i;
      return F.net.stream(src.base(pl) + '/player_api.php?username=' + encodeURIComponent(pl.user) + '&password=' + encodeURIComponent(pl.pass) + '&action=' + action, pl, function (b) {
        for (i = 0; i < b.length; i++) if (b[i] === cs[at]) { if (++at === len) { c++; at = 0; } } else at = b[i] === 34 ? 1 : 0;
      }).then(function () { return c; });
    }
    return n('get_vod_streams', 'stream_id').then(function (m) { return n('get_series', 'series_id').then(function (s) { var p = F.store.playlist(pl.id); if (!p) return false; p.movies = m; p.shows = s; p.counted = t; F.store.set({}); return true; }); });
  };

  /* ---- Calidad de películas y series: lo ya averiguado en esta lista ---- */
  var tech = {}, techOf = null;
  src.tech = function (id) { return techOf === (src.pl && src.pl.id) ? tech[id] : null; };
  src.loadTech = function (pl) { techOf = pl.id; tech = {}; F.store.get(pl.id + ':tec').then(function (v) { if (v && techOf === pl.id) Object.keys(v).forEach(function (k) { if (!tech[k]) tech[k] = v[k]; }); }); };
  src.keepTech = function (ids, t) { ids.forEach(function (i) { delete tech[i]; tech[i] = t; }); var k = Object.keys(tech); k.slice(0, Math.max(0, k.length - 800)).forEach(function (i) { delete tech[i]; }); F.store.put(techOf + ':tec', tech); };
  src.resOf = function (x) { var t = src.tech(x.id); return F.header.titleRes(x.n) || (t ? F.header.res(t) : ''); };

  src.vodItems = function (kind, cat) {
    if (src.pl.type === 'm3u') return Promise.all([F.store.get(src.pl.id + ':vod:' + kind + ':' + cat), src.vodCats(kind)]).then(function (r) { var c = r[1].filter(function (x) { return x.id === cat; })[0]; (r[0] || []).forEach(function (x) { x.g = c ? c.n : ''; }); return r[0] || []; });
    return cached('items:' + kind + ':' + cat, ttl_(), function () {
      return api(src.pl, kind === 'movie' ? 'get_vod_streams' : 'get_series', '&category_id=' + encodeURIComponent(cat)).then(function (l) { return arr(l).map(function (s) { var x = slim(kind, s); x.g = cat; return x; }); });          /* un título puede estar en varias categorías: cuenta la que se ha abierto */
    });
  };
  /* Índice completo, solo para buscar. */
  src.vodAll = function (kind) {
    var pl = src.pl;
    if (!src.kinds[kind]) return Promise.resolve([]);
    if (pl.type === 'm3u') {
      return src.vodCats(kind).then(function (cs) {
        var out = [];
        return cs.reduce(function (a, c) { return a.then(function () { return src.vodItems(kind, c.id); }).then(function (l) { out = out.concat(l); }); }, Promise.resolve()).then(function () { return out; });
      });
    }
    F.store.idbDelPrefix(pl.id + ':all2:'); return cached('all3:' + kind, ttl_(), function () {
      return api(pl, kind === 'movie' ? 'get_vod_streams' : 'get_series').then(function (l) { return arr(l).map(function (s) { return slim(kind, s); }); });
    });
  };
  /* Lo último que ha añadido el proveedor, si lo dice: un título por nombre, aunque esté en varias calidades. Se guardan solo esos, para no leer el catálogo entero cada vez, y valen hasta que se actualiza la lista, que los borra */
  src.newest = function (kind, max) {
    if (src.pl.type === 'm3u') return Promise.resolve([]); var from = Date.now() / 1000 - 60 * 86400, ok = openTo(), seen = {};
    return cached('new:' + kind, 0, function () { return src.vodAll(kind).then(function (l) { return l.filter(function (x) { return x.ad > from; }).sort(function (a, b) { return b.ad - a.ad; }).slice(0, 400); }); }).then(function (l) {
      return l.filter(function (x) { var k = F.norm(F.header.title(x.n)).replace(/\(?\b(19|20)\d\d\b\)?/g, '').replace(/[^a-z0-9]+/g, ' ').trim() || x.id; return ok(kind + '/' + x.g) && !seen[k] && (seen[k] = 1); }).slice(0, max);
    });
  };
  src.movieUrl = function (pl, m) { return m.u || src.base(pl) + '/movie/' + encodeURIComponent(pl.user) + '/' + encodeURIComponent(pl.pass) + '/' + m.i + '.' + m.x; };
  function backdrop(b) { if (Array.isArray(b)) b = b[0]; return img(b); }
  src.detail = function (kind, it) {
    var pl = src.pl;
    if (pl.type === 'm3u') {
      if (kind === 'movie') return Promise.resolve({ plot: '' });
      var by = {};
      (it.eps || []).forEach(function (e) { (by[e.s] = by[e.s] || []).push({ id: it.id + ':' + e.s + 'x' + e.e, e: e.e, s: e.s, n: e.n || 'Episodio ' + e.e, u: e.u, ua: it.ua }); });
      return Promise.resolve({ plot: '', seasons: seasons(by) });
    }
    if (kind === 'movie') return api(pl, 'get_vod_info', '&vod_id=' + it.i).then(function (r) {
      var f = (r && r.info) || {}, d = (r && r.movie_data) || {};
      return { plot: f.plot || f.description || '', genre: f.genre || '', cast: f.cast || f.actors || '', dir: f.director || '', y: String(f.releasedate || f.release_date || it.y || '').slice(0, 4), dur: (+f.duration_secs || 0) * 1000, bd: backdrop(f.backdrop_path), l: img(f.movie_image) || it.l, x: d.container_extension, r: parseFloat(f.rating) || it.r, tech: F.header.told(f), tm: +(f.tmdb_id || f.tmdb) || 0, yt: F.header.yt(f.youtube_trailer || f.trailer) };
    });
    return api(pl, 'get_series_info', '&series_id=' + it.i).then(function (r) {
      var f = (r && r.info) || {}, by = {}, eps = (r && r.episodes) || {};
      (Array.isArray(eps) ? eps : Object.keys(eps).map(function (k) { return eps[k]; })).forEach(function (l) {
        arr(l).forEach(function (e) {
          var s = +e.season || 1, inf = e.info && !Array.isArray(e.info) ? e.info : {};
          var t = String(e.title || '').replace(/^.*?S\d+\s*E\d+\s*[-–:.]*\s*/i, '').trim();
          (by[s] = by[s] || []).push({ id: 'e' + e.id, s: s, e: +e.episode_num || (by[s].length + 1), n: t || 'Episodio ' + e.episode_num, p: inf.plot || '', l: img(inf.movie_image), dur: (+inf.duration_secs || 0) * 1000, tech: F.header.told(inf), u: pl.server + '/series/' + encodeURIComponent(pl.user) + '/' + encodeURIComponent(pl.pass) + '/' + e.id + '.' + (e.container_extension || 'mp4') });
        });
      });
      return { plot: f.plot || '', genre: f.genre || '', cast: f.cast || '', y: String(f.releaseDate || f.release_date || it.y || '').slice(0, 4), bd: backdrop(f.backdrop_path), l: img(f.cover) || it.l, r: parseFloat(f.rating) || it.r, tm: +(f.tmdb || f.tmdb_id) || 0, yt: F.header.yt(f.youtube_trailer || f.trailer), seasons: seasons(by) };
    });
  };
  function seasons(by) {
    return Object.keys(by).map(Number).sort(function (a, b) { return (a || 999) - (b || 999); }).map(function (s) {
      return { s: s, n: s ? 'Temporada ' + s : 'Especiales', eps: by[s].sort(function (a, b) { return a.e - b.e; }) };
    });
  }
})(window.F);
