/* VINIPTV · datos y subtítulos de internet con claves propias: TMDB, OMDb y OpenSubtitles. Mismas reglas que android/…/data/Extra.kt.
   Lo del proveedor manda; esto solo completa. A estos servicios solo se les envía el título, nunca nada de la lista ni de la cuenta. Las claves no se escriben en el registro. */
(function (F) {
  'use strict';
  var X = F.extra = {}, S = F.store.set, src = F.src, H = F.header, DAY = 864e5;
  X.CREDIT = 'Esta aplicación usa la API de TMDB, pero no está avalada ni certificada por TMDB.';
  X.tmdb = function () { return !!S().tmdb; }; X.omdb = function () { return !!S().omdb; }; X.osub = function () { return !!S().osub; };

  function ask(url, hd, body, raw) {
    return new Promise(function (ok, ko) {
      var x = new XMLHttpRequest(); function bad(t, st) { var e = new Error(t); e.status = st; ko(e); }
      x.open(body ? 'POST' : 'GET', url, true); x.timeout = 15000; Object.keys(hd || {}).forEach(function (k) { x.setRequestHeader(k, hd[k]); }); if (body) x.setRequestHeader('Content-Type', 'application/json');
      x.onload = function () { if (x.status < 200 || x.status > 299) return bad('El servicio respondió HTTP ' + x.status, x.status); if (raw) return ok(x.responseText); try { ok(JSON.parse(x.responseText)); } catch (e) { bad('El servicio no respondió bien', 0); } };
      x.onerror = function () { bad('No se pudo conectar', 0); }; x.ontimeout = function () { bad('El servicio no respondió a tiempo', -1); }; x.send(body || null);
    });
  }
  var enc = encodeURIComponent;
  function tm(path, key) { key = key || S().tmdb; var v4 = key.indexOf('ey') === 0; return ask('https://api.themoviedb.org/3/' + path + (path.indexOf('?') < 0 ? '?' : '&') + 'language=es-ES' + (v4 ? '' : '&api_key=' + enc(key)), v4 ? { Authorization: 'Bearer ' + key } : null); }
  function om(id, key) { return ask('https://www.omdbapi.com/?apikey=' + enc(key || S().omdb) + '&i=' + id); }
  function os(path, body, key) { return ask('https://api.opensubtitles.com/api/v1/' + path, { 'Api-Key': key || S().osub, 'X-User-Agent': 'VINIPTV v' + F.VERSION, Accept: 'application/json' }, body); }
  /* Vacío, si la clave vale; si no, el motivo */
  X.check = function (which, key) {
    return (which === 'tmdb' ? tm('configuration', key) : which === 'omdb' ? om('tt0111161', key).then(function (r) { if (r.Response === 'False') { var e = new Error(''); e.status = 401; throw e; } }) : os('subtitles?imdb_id=111161&languages=es', null, key))
      .then(function () { return ''; }, function (e) { return e.status === 401 || e.status === 403 ? 'El servicio no acepta esta clave' : e.status === 429 ? 'Demasiadas consultas. Prueba más tarde' : e.message; });
  };

  /* ---- Títulos: casar los de la lista con los de TMDB ---- */
  var NOISE = /[(\[][^)\]]*[)\]]/g;
  X.bare = function (n) {
    var s = H.title(n), m = /[(\[]((?:19|20)\d\d)[)\]]|\s-\s((?:19|20)\d\d)\s*$/.exec(s), t = s.replace(NOISE, ' ').trim().replace(/^\s*[A-Z]{2,3}\s*[:|\-]\s+/, '').replace(NOISE, ' ').trim().replace(/(\s+(4K|UHD|FHD|HDR|HEVC|2160p|1080p|720p))+$/i, '').replace(/\s-\s(?:19|20)\d\d\s*$/, '').replace(/\s+/g, ' ').trim();
    return { n: t || s, y: m ? m[1] || m[2] : '' };
  };
  /* Chromium 47 no conoce \p{L}: se quita lo que no es letra ni número en ASCII y sus signos de puntuación */
  function bald(s) { return F.norm(s).replace(/[\u0000-\u002f\u003a-\u0060\u007b-\u00a9\u00ab-\u00b1\u00b4\u00b6-\u00b8\u00bb\u00bf\u00d7\u00f7\u2000-\u206f\u3000-\u303f]/g, ''); }
  var keyOf = X.key = function (n) { return bald(X.bare(n).n); };
  function near(a, b) { return !+a || !+b || Math.abs(a - b) <= 1; }
  X.finder = function (l) {
    var by = {}; l.forEach(function (x) { var k = keyOf(x.n); if (k) (by[k] = by[k] || []).push(x); });
    return function (t) {
      var ks = [t.n, t.o].filter(Boolean).map(keyOf), i, j, q, hit;
      for (i = 0; i < ks.length; i++) { q = by.hasOwnProperty(ks[i]) ? by[ks[i]] : []; hit = null; for (j = 0; j < q.length; j++) if (near(q[j].y || X.bare(q[j].n).y, t.y) && (!hit || q[j].y === t.y && hit.y !== t.y)) hit = q[j]; if (hit) return hit; }
      return null;
    };
  };
  function title(o, kind) { return kind === 'movie' ? { n: o.title || '', o: o.original_title || '', y: String(o.release_date || '').slice(0, 4) } : { n: o.name || '', o: o.original_name || '', y: String(o.first_air_date || '').slice(0, 4) }; }
  function path(kind) { return kind === 'movie' ? 'movie' : 'tv'; }
  function pic(p, size) { return p ? 'https://image.tmdb.org/t/p/' + size + p : ''; }

  /* ---- Lo guardado: fichas una semana y lo más visto, seis horas ---- */
  var box = null, loading = null;
  function kept() { return box ? Promise.resolve(box) : loading = loading || F.store.get('extra').then(function (v) { return box = v && v.info ? v : { info: {}, top: {}, at: 0 }; }); }
  function keep() { var k = Object.keys(box.info); if (k.length > 150) { k.sort(function (a, b) { return box.info[a].t - box.info[b].t; }); k.slice(0, k.length - 150).forEach(function (x) { delete box.info[x]; }); } F.store.put('extra', box); }
  function idOf(kind, it) { return kind + '/' + keyOf(it.n) + '/' + (it.y || X.bare(it.n).y); }
  function search(kind, it) {
    var b = X.bare(it.n), y = it.y || b.y, qs = [b.n]; if (H.title(it.n) !== b.n) qs.push(H.title(it.n));
    return qs.reduce(function (p, q) {
      return p.then(function (id) {
        if (id) return id; var k = bald(q);
        return tm('search/' + path(kind) + '?query=' + enc(q)).then(function (r) {
          /* Sin el mismo nombre no se da por bueno: mejor sin datos que con los de otra película */
          var ok = (r.results || []).filter(function (o) { var t = title(o, kind); return near(y, t.y) && (bald(t.n) === k || bald(t.o) === k); }), best = ok.filter(function (o) { return title(o, kind).y === y; })[0] || ok[0]; return best ? best.id : 0;
        });
      });
    }, Promise.resolve(0));
  }
  function full(kind, id) {
    return tm(path(kind) + '/' + id + '?include_video_language=es,en&append_to_response=credits,external_ids,videos,recommendations').then(function (o) {
      function names(l) { return (l || []).map(function (x) { return x.name; }).filter(Boolean).join(', '); }
      var c = o.credits || {}, v = ((o.videos || {}).results || []).filter(function (x) { return x.site === 'YouTube' && x.type === 'Trailer'; }); v = v.filter(function (x) { return x.iso_639_1 === 'es'; })[0] || v[0];
      return { id: id, imdb: (o.external_ids || {}).imdb_id || '', plot: o.overview || '', genre: names(o.genres), dir: names((kind === 'movie' ? (c.crew || []).filter(function (x) { return x.job === 'Director'; }) : o.created_by || []).slice(0, 3)), y: title(o, kind).y, dur: (o.runtime || 0) * 6e4,
        bd: pic(o.backdrop_path, 'w1280'), l: pic(o.poster_path, 'w500'), yt: v ? v.key : '', r: +o.vote_average || 0, cast: (c.cast || []).slice(0, 16).map(function (p) { return { id: p.id, n: p.name, as: p.character || '', l: pic(p.profile_path, 'w185') }; }), like: ((o.recommendations || {}).results || []).map(function (x) { return title(x, kind); }), im: '', rt: '' };
    });
  }
  function scores(i) {
    if (!X.omdb() || !i.imdb) return i; function ok(v) { return v && v !== 'N/A' ? v : ''; }
    return om(i.imdb).then(function (o) { i.im = ok(o.imdbRating).replace('.', ','); i.rt = ok(((o.Ratings || []).filter(function (x) { return x.Source === 'Rotten Tomatoes'; })[0] || {}).Value); return i; }, function (e) { F.log('OMDb', e); return i; });
  }
  /* id: el de TMDB, si lo da el proveedor */
  X.info = function (kind, it, id) {
    if (!X.tmdb()) return Promise.resolve(null); var k = idOf(kind, it);
    return kept().then(function () {
      var i = box.info[k], old = i ? Date.now() - i.t : -1; if (i && old >= 0 && old < DAY * (!i.id ? 2 : X.omdb() && i.imdb && !i.im && !i.rt ? 1 : 7)) return i.id ? i : null;
      return (+id > 0 ? Promise.resolve(+id) : search(kind, it)).then(function (n) { return n ? full(kind, n).then(scores) : { id: 0 }; }).then(function (n) { n.t = Date.now(); box.info[k] = n; keep(); return n.id ? n : null; });
    });
  };
  /* Completa la ficha del proveedor con lo que le falte */
  X.fill = function (d, i) {
    if (!d || !i) return d; ['plot', 'genre', 'dir', 'y', 'dur', 'l', 'r', 'yt'].forEach(function (k) { if (!d[k]) d[k] = i[k]; });
    if (!d.bd || d.bd === d.l) d.bd = i.bd || d.bd; d.bd2 = i.bd; d.ppl = i.cast; d.note = [i.im ? 'IMDb ' + i.im : '', i.rt ? 'Rotten Tomatoes ' + i.rt.replace('%', ' %') : ''].filter(Boolean); return d;
  };

  /* ---- Para ti ---- */
  var finds = {};
  function finder(kind) { var s = F.grp.sign(), f = finds[kind]; if (f && f.s === s && f.l === src.live) return Promise.resolve(f.f); return src.findable(kind).then(function (l) { f = finds[kind] = { s: s, l: src.live, f: X.finder(l) }; return f.f; }); }
  function uniq(l) { var seen = {}; return l.filter(function (x) { var k = x && keyOf(x.n); if (!k || seen[k]) return false; return seen[k] = 1; }); }
  function trending(kind, f) {
    if (Date.now() - box.at > 216e5) { box.top = {}; box.at = Date.now(); }
    var l = box.top[kind] = box.top[kind] || []; function hits() { return uniq(l.map(f)); }
    /* Entre lo más visto hay estrenos que ninguna lista tiene: se pide más hasta completar los diez */
    function more(p) { if (hits().length >= 10 || p > 8) return Promise.resolve(hits().slice(0, 10)); return tm('trending/' + path(kind) + '/day?page=' + p).then(function (r) { var n = r.results || []; n.forEach(function (x) { l.push(title(x, kind)); }); return more(n.length ? p + 1 : 9); }); }
    return more(Math.floor(l.length / 20) + 1).then(function (r) { keep(); return r; });
  }
  /* «Top 10 de hoy» y «Porque has visto…», solo con títulos de la lista */
  X.forYou = function (kind, seen) {
    return kept().then(function () { return finder(kind); }).then(function (f) {
      var old = {}, used = {}, out = []; seen.forEach(function (x) { old[keyOf(x.n)] = 1; });
      return trending(kind, f).then(function (l) {
        if (l.length >= 3) out.push({ id: '@top', n: 'Top 10 de hoy', ic: 'spark', l: l, rank: true });
        return seen.slice(0, 4).reduce(function (p, x) {
          return p.then(function () { return out.length > 2 ? null : X.info(kind, x).catch(function () { return null; }); }).then(function (i) {
            if (!i) return; var h = uniq(i.like.map(f)).filter(function (y) { var k = keyOf(y.n); return !old[k] && !used[k]; }); if (h.length < 3) return;
            h.forEach(function (y) { used[keyOf(y.n)] = 1; }); out.push({ id: '@like' + out.length, n: 'Porque has visto «' + X.bare(x.n).n + '»', ic: 'spark', l: h });
          });
        }, Promise.resolve());
      }).then(function () { return out; });
    });
  };
  /* Lo que hay en la lista de una persona, lo más conocido primero */
  X.person = function (p) {
    return tm('person/' + p.id + '/combined_credits').then(function (r) {
      var l = (r.cast || []).concat((r.crew || []).filter(function (x) { return x.job === 'Director' || x.job === 'Creator'; })).sort(function (a, b) { return (b.popularity || 0) - (a.popularity || 0); });
      return Promise.all(['movie', 'series'].map(function (k) { return src.kinds[k] ? finder(k) : null; })).then(function (f) {
        var seen = {}; return l.map(function (x) { var i = x.media_type === 'tv' ? 1 : 0, it = f[i] && f[i](title(x, i ? 'series' : 'movie')); return it && !seen[i + it.id] ? (seen[i + it.id] = 1, { k: i ? 'series' : 'movie', it: it }) : null; }).filter(Boolean);
      });
    });
  };

  /* ---- Subtítulos ---- */
  var TIMES = /(?:(\d+):)?(\d{1,2}):(\d{1,2})[,.](\d{3})\s*-->\s*(?:(\d+):)?(\d{1,2}):(\d{1,2})[,.](\d{3})/;
  X.srt = function (s) {
    var out = [], at = null, b = []; function end() { var t = b.join('\n').trim(); if (at && t) out.push([at[0], at[1], t]); at = null; b = []; }
    function ms(g, i) { return (+g[i] || 0) * 36e5 + g[i + 1] * 6e4 + g[i + 2] * 1000 + +g[i + 3]; }
    s.replace(/^\ufeff/, '').split(/\r?\n/).forEach(function (l) { l = l.trim(); var g = TIMES.exec(l); if (g) { if (at && /^\d+$/.test(b[b.length - 1] || '')) b.pop(); end(); at = [ms(g, 1), ms(g, 5)]; } else if (!l) end(); else if (at) b.push(l.replace(/<[^>]*>|\{\\[^}]*\}/g, '').replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#39;/g, "'")); });
    end(); return out.sort(function (a, c) { return a[0] - c[0]; });
  };
  X.subAt = function (l, t) { var a = 0, b = l.length, m, i, o = []; while (a < b) { m = (a + b) >> 1; if (l[m][0] <= t) a = m + 1; else b = m; } for (i = Math.max(0, a - 3); i < a; i++) if (t < l[i][1]) o.push(l[i][2]); return o.join('\n'); };
  X.subs = function (kind, it, ep) {
    return X.info(kind, it).catch(function () { return null; }).then(function (i) {
      var b = X.bare(it.n), q = { languages: 'en,es' }, y = it.y || b.y; if (ep) { q.season_number = ep.s; q.episode_number = ep.e; }
      if (i) q[ep ? 'parent_tmdb_id' : 'tmdb_id'] = i.id; else { q.query = enc(b.n.toLowerCase()); if (!ep && y) q.year = y; }
      return os('subtitles?' + Object.keys(q).sort().map(function (k) { return k + '=' + q[k]; }).join('&'));
    }).then(function (r) {
      return (r.data || []).map(function (d) { var a = d.attributes || {}, f = a.files || []; return f.length === 1 ? { id: f[0].file_id, lang: a.language, n: a.release || f[0].file_name || '', c: a.download_count || 0, deaf: a.hearing_impaired, auto: a.ai_translated || a.machine_translated ? 1 : 0 } : null; }).filter(Boolean)
        .sort(function (a, b) { return (a.lang === 'es' ? 0 : 1) - (b.lang === 'es' ? 0 : 1) || a.auto - b.auto || b.c - a.c; }).slice(0, 20);
    });
  };
  X.sub = function (h) {
    return os('download', JSON.stringify({ file_id: h.id, sub_format: 'srt' })).then(function (r) { if (!/^https:\/\//.test(r.link)) throw new Error('OpenSubtitles no dio el archivo'); return ask(r.link, null, null, true); }, function (e) { throw e.status === 406 || e.status === 429 ? new Error('Has gastado las descargas de hoy en OpenSubtitles') : e; })
      .then(function (t) { var l = X.srt(t); if (!l.length) throw new Error('El archivo de subtítulos no es válido'); return l; });
  };
})(window.F);
