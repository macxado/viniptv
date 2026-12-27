/* VINIPTV · reproductor. AVPlay en la TV; <video> solo para probar en un navegador. */
(function (F) {
  'use strict';
  var pl = F.player = { state: 'idle', mode: null, item: null, err: '', tries: 0 }, eng, seq = 0, rect = [0, 0, 1920, 1080];
  function tizenMajor() { var m = /Tizen (\d+)/.exec(F.net.deviceUa); return m ? +m[1] : 0; }
  pl.tizen = tizenMajor;

  /* ---- Motor AVPlay ---- */
  function AV() {
    var av = webapis.avplay, obj = F.el('object'), token = 0;
    obj.type = 'application/avplayer'; obj.id = 'av';
    /* Siempre a pantalla completa: la TV suma su posición a la de setDisplayRect y desplazaría la vista previa. */
    obj.style.cssText = 'position:absolute;left:0;top:0;width:1920px;height:1080px';
    document.getElementById('video').appendChild(obj);
    var MODES = { fit: 'PLAYER_DISPLAY_MODE_LETTER_BOX', fill: 'PLAYER_DISPLAY_MODE_FULL_SCREEN', auto: 'PLAYER_DISPLAY_MODE_AUTO_ASPECT_RATIO' };
    function st() { try { return av.getState(); } catch (e) { return 'NONE'; } }
    function on() { var s = st(); return s === 'PLAYING' || s === 'PAUSED'; }
    this.name = 'AVPlay';
    this.open = function (o, cb) {
      var me = ++token, live = function (f) { return function (a, b, c) { if (me === token) f(a, b, c); }; };
      this.stop(true); token = me;
      try {
        av.open(o.url);
        av.setListener({
          onbufferingstart: live(function () { cb.buffer(true); }),
          onbufferingprogress: live(function (p) { cb.buffer(true, p); }),
          onbufferingcomplete: live(function () { cb.buffer(false); }),
          oncurrentplaytime: live(function (t) { cb.time(+t); }),
          onstreamcompleted: live(function () { cb.end(); }),
          onerror: live(function (e) { cb.error(String(e)); }),
          onevent: F.noop, ondrmevent: F.noop,
          onsubtitlechange: live(function (dur, text) { cb.sub(text, +dur); })
        });
        /* En estado IDLE, antes de preparar: es donde AVPlay acepta las cabeceras. */
        if (o.ua) try { av.setStreamingProperty('USER_AGENT', o.ua); } catch (e) { F.log('AVPlay USER_AGENT', e); }
        if (o.cookie) try { av.setStreamingProperty('COOKIE', o.cookie); } catch (e) { F.log('AVPlay COOKIE', e); }
        if (o.uhd && tizenMajor() < 5) try { if (webapis.productinfo.isUdPanelSupported()) av.setStreamingProperty('SET_MODE_4K', 'TRUE'); } catch (e) {}
        if (o.buffer >= 4) try { av.setBufferingParam('PLAYER_BUFFER_FOR_PLAY', 'PLAYER_BUFFER_SIZE_IN_SECOND', o.buffer); av.setBufferingParam('PLAYER_BUFFER_FOR_RESUME', 'PLAYER_BUFFER_SIZE_IN_SECOND', o.buffer); } catch (e) { F.log('AVPlay búfer', e); }
        this.rect(rect); this.aspect(o.aspect);
        av.prepareAsync(live(function () {
          function go() { try { av.play(); cb.playing(); } catch (e) { cb.error(e.name || String(e)); } }
          if (o.start > 0) { try { av.seekTo(Math.floor(o.start), live(go), live(go)); } catch (e) { go(); } } else go();
        }), live(function (e) { cb.error((e && (e.name || e.message)) || 'prepare'); }));
      } catch (e) { setTimeout(live(function () { cb.error(e.name || e.message || String(e)); }), 0); }
    };
    /* Tiene que acabar en NONE: en cualquier otro estado la TV puede seguir conectada al proveedor. Devuelve en qué se ha quedado, si no se ha cerrado */
    this.stop = function () {
      token++; var s = st(), n, why = ''; for (n = 0; n < 3 && s !== 'NONE'; n++) { if (s !== 'IDLE' || n) try { av.stop(); } catch (e) { why = e.name || e.message; } try { av.close(); } catch (e) { why = e.name || e.message; } s = st(); }
      if (s !== 'NONE') F.log('La TV no cierra el vídeo', s + (why ? ', ' + why : '')); return s === 'NONE' ? '' : s;
    };
    this.pause = function () { try { av.pause(); return true; } catch (e) { return false; } };
    this.resume = function () { try { av.play(); return true; } catch (e) { return false; } };
    this.seek = function (ms, ok) { try { av.seekTo(Math.floor(ms), ok, ok); } catch (e) { ok(e); } };
    this.time = function () { try { return on() ? +av.getCurrentTime() : 0; } catch (e) { return 0; } };
    this.dur = function () { try { return on() ? +av.getDuration() : 0; } catch (e) { return 0; } };
    this.rect = function (r) {
      if (st() !== 'NONE') try { av.setDisplayRect(r[0], r[1], r[2], r[3]); } catch (e) {}
    };
    this.aspect = function (m) { if (st() !== 'NONE') try { av.setDisplayMethod(MODES[m] || MODES.fit); } catch (e) {} };
    function extra(i) { try { return JSON.parse(i.extra_info) || {}; } catch (e) { return {}; } }
    this.tracks = function (kind) {
      if (!on()) return [];
      var cur = {}, l = [];
      try { av.getCurrentStreamInfo().forEach(function (i) { cur[i.type] = i.index; }); } catch (e) {}
      try {
        av.getTotalTrackInfo().forEach(function (i) {
          if (i.type !== kind) return;
          var x = extra(i);
          l.push({ id: i.index, lang: String(x.language || x.track_lang || '').trim().toLowerCase(), c: x.fourCC || '', ch: +x.channels || 0, info: kind === 'AUDIO' ? [x.fourCC, +x.channels > 2 ? +x.channels + ' canales' : ''].filter(Boolean).join(', ') : '', on: cur[kind] === i.index });
        });
      } catch (e) {}
      return l;
    };
    this.setTrack = function (kind, id) { try { av.setSelectTrack(kind, id); return true; } catch (e) { F.log('Cambio de pista', e); return false; } };
    this.subs = function (onoff) { try { av.setSilentSubtitle(!onoff); } catch (e) {} };
    this.video = function () {
      var r = null;
      try { av.getCurrentStreamInfo().forEach(function (i) { if (i.type === 'VIDEO') { var x = extra(i); r = { w: +(x.Width || x.width), h: +(x.Height || x.height), c: x.fourCC || '', fps: +(x.fps || x.Fps || x.frame_rate || x.FrameRate || x.framerate) || 0 }; } }); } catch (e) {}
      return r && r.h ? r : null;
    };
    /* Velocidad de descarga en bit/s. Samsung no documenta la unidad: se descarta lo que no encaje. */
    this.rate = function () { try { var n = on() ? parseFloat(av.getStreamingProperty('CURRENT_BANDWIDTH')) : 0; return n > 1e5 && n < 2e9 ? n : n > 200 ? n * 1000 : 0; } catch (e) { return 0; } };
    this.speed = function (n) { try { av.setSpeed(n); return true; } catch (e) { return false; } };
  }

  /* ---- Motor HTML5 (pruebas en PC) ---- */
  function H5() {
    var v = F.el('video'), cb = null, token = 0;
    document.getElementById('video').appendChild(v);
    v.addEventListener('waiting', function () { if (cb) cb.buffer(true); });
    v.addEventListener('playing', function () { if (cb) { cb.buffer(false); cb.playing(); } });
    v.addEventListener('timeupdate', function () { if (cb) cb.time(v.currentTime * 1000); });
    v.addEventListener('ended', function () { if (cb) cb.end(); });
    v.addEventListener('error', function () { if (cb && v.getAttribute('src')) cb.error('HTML5 ' + (v.error && v.error.code)); });
    this.name = 'HTML5';
    this.open = function (o, c) { token++; cb = c; v.src = o.url; if (o.start > 0) v.currentTime = o.start / 1000; this.rect(rect); this.aspect(o.aspect); v.play(); };
    this.stop = function () { cb = null; v.pause(); v.removeAttribute('src'); v.load(); return ''; };
    this.pause = function () { v.pause(); return true; };
    this.resume = function () { v.play(); return true; };
    this.seek = function (ms, ok) { v.currentTime = ms / 1000; ok(); };
    this.time = function () { return v.currentTime * 1000; };
    this.dur = function () { return isFinite(v.duration) ? v.duration * 1000 : 0; };
    this.rect = function (r) { v.style.cssText = 'position:absolute;background:#000;left:' + r[0] + 'px;top:' + r[1] + 'px;width:' + r[2] + 'px;height:' + r[3] + 'px;object-fit:' + (v.fit || 'contain'); };
    this.aspect = function (m) { v.fit = m === 'fill' ? 'fill' : 'contain'; v.style.objectFit = v.fit; };
    this.tracks = function () { return []; };
    this.setTrack = function () { return false; };
    this.subs = F.noop;
    this.video = function () { return v.videoHeight ? { w: v.videoWidth, h: v.videoHeight, c: '' } : null; };
    this.rate = function () { return 0; };
    this.speed = function (n) { v.playbackRate = n; return true; };
  }

  /* ---- Control ---- */
  pl.init = function () { eng = window.webapis && webapis.avplay ? new AV() : new H5(); pl.engine = eng.name;
    try { webapis.network.addNetworkStateChangeListener(function (v) { if (v === 4) { F.note('Vuelve la red: ' + (F.media.net().type || 'desconocida')); pl.online(); } else if (v === 5 || v === 2) F.note(v === 2 ? 'Se ha soltado el cable de red' : 'Se ha perdido la red'); }); } catch (e) { window.addEventListener('online', pl.online); }        /* 4: hay salida a la red */
  };
  var ERR = {
    PLAYER_ERROR_CONNECTION_FAILED: 'No se puede conectar con tu proveedor', PLAYER_ERROR_NO_SUCH_FILE: 'Tu proveedor ya no tiene esta emisión', PLAYER_ERROR_NOT_SUPPORTED_FORMAT: 'La TV no admite este formato',
    PLAYER_ERROR_NOT_SUPPORTED_FILE: 'La TV no admite este formato', PLAYER_ERROR_INVALID_URI: 'La dirección no es válida', PLAYER_ERROR_SEEK_FAILED: 'No se pudo avanzar', timeout: 'Tu proveedor tarda demasiado en responder'
  };
  function say(e) { return e && e.wire ? e.message : ERR[e] || 'No se pudo reproducir (' + e + ')'; }
  function denied(n) { return n === 404 ? ERR.PLAYER_ERROR_NO_SUCH_FILE : n === 401 || n === 403 ? 'Tu proveedor no permite verlo ahora. Quizá ya se esté usando la lista en otro dispositivo' : 'Tu proveedor tiene un fallo ahora mismo'; }
  /* La TV no dice por qué falla: con el error ya en pantalla se le pregunta al túnel o al servidor, y se explica mejor */
  function explain(job, e) {
    var L = job.sp || job.pl, was = pl.err; function put(t) { if (t && cur === job && pl.err === was && (pl.state === 'error' || pl.state === 'retry')) { pl.err = t; F.emit('player', pl.state); } }
    /* Al registro, una sola vez mientras no cambie: sin esto solo queda el nombre del error de la TV */
    function tell(t) { if (job.told !== t) { job.told = t; F.log('WireGuard', t); } }
    if (e && e.wire) return; if (F.wire.on(L.id)) { F.wire.why(L).then(function (t) { if (t) { tell(t); put(t); } else if (pl.state === 'error') ask(); }); } else if (pl.state === 'error') ask();
    function ask() { (job.reply ? Promise.resolve(job.reply) : F.net.look(job.urls[job.ui], L).then(function (r) { job.reply = r; F.trail.failed(L, r, how(e), r.down ? r.why : ''); return r; })).then(function (r) { if (r.code < 400 || cur !== job) return; pl.code = r.code; put(denied(r.code)); }); }
  }
  function how(e) { return started ? 'cut' : e === 'timeout' ? 'slow' : ''; }
  function set(s) { if (pl.state !== s) { pl.state = s; saver(s === 'playing' || s === 'buffering' || s === 'opening'); F.emit('player', s); } }
  function saver(off) { try { var a = webapis.appcommon; a.setScreenSaver(off ? a.AppCommonScreenSaverState.SCREEN_SAVER_OFF : a.AppCommonScreenSaverState.SCREEN_SAVER_ON, F.noop, F.noop); } catch (e) {} }

  var cur = null, watch = 0, retryT = 0, lastT = 0, started = false, subT = 0;
  function clearTimers() { clearTimeout(watch); clearTimeout(retryT); clearTimeout(subT); F.emit('sub', ''); }

  function open() {
    F.media.stop(); if (pl.fpsState === 'busy') pl.fpsState = '';
    var me = ++seq, job = cur, S = F.store.set(); if (F.net.away()) { clearTimers(); parked = job; pl.state = 'parked'; return; }          /* fuera de la app no se abre nada: al volver */
    clearTimers(); started = false; job.at = Date.now();
    set('opening'); F.note('Abre ' + (job.mode === 'live' ? 'un canal' : job.mode === 'archive' ? 'un programa anterior' : 'una película o capítulo') + ': ' + kind(job.urls[job.ui]) + ', intento ' + (pl.tries + 1) + ', ' + F.trail.way((job.sp || job.pl).id) + (job.ua !== F.src.ua(job.sp || job.pl) ? ', con el User-Agent del propio canal' : '') + (job.start > 0 ? ', desde el min ' + Math.round(job.start / 6e4) : '')); job.stops = job.lost = job.held = 0;
    if (S.fps !== 'never' && picky(job) && !vain(job) && !job.pre && !F.store.user(job.pl.id).fps[fkey(job)]) {      /* una sola conexión: primero se mide y luego se abre */
      job.pre = 1; pl.fpsState = 'busy';
      /* El servidor tarda un momento en dar por cerrado el canal anterior: se espera y, si no deja, se prueba otra vez */
      var ask = function (n) { F.media.probe(job.sp || job.pl, job.urls[job.ui], job.ua, function (r, why) {
        if (me !== seq) return; if (!r && n) { retryT = setTimeout(function () { if (me === seq) ask(0); }, 1500); return; }
        tally(job, r); note(job, r, null, why); retryT = setTimeout(function () { if (me === seq) open(); }, 700); }, true); };
      retryT = setTimeout(function () { if (me === seq) ask(1); }, 900);
      return;
    }
    watch = setTimeout(function () { if (me === seq) fail('timeout'); }, job.mode === 'live' && (job.urls.length > 1 || (job.spare && job.spare.length)) ? 15000 + S.buffer * 1000 : 25000);
    var from = job.sp || job.pl; if (!F.wire.on(from.id)) run(job.urls[job.ui]); else F.wire.play(from, job.urls[job.ui], job.ua).then(function (u) { if (me === seq) run(u); }, function (e) { if (me === seq) fail(e); });
    function run(url) { eng.open({ url: url, ua: job.ua, cookie: job.cookie, start: job.start || 0, buffer: S.buffer, aspect: fit(), uhd: /\b(4k|uhd|8k)\b/i.test(job.name || '') }, {
      playing: function () {
        if (me !== seq) return;
        clearTimeout(watch);
        if (!started) { started = true; pl.err = ''; seen(job); first(job, me); }
        set('playing');
      },
      buffer: function (on, p) {
        if (me !== seq) return;
        pl.pct = p || 0;
        if (!started || pl.state === 'paused') return;
        clearTimeout(watch);
        if (on) { if (pl.state === 'playing') { set('buffering'); job.stops++; job.held = Date.now(); } watch = setTimeout(function () { if (me === seq) fail('timeout'); }, 30000); }
        else if (pl.state === 'buffering') { flow(job); set('playing'); }
      },
      time: function (t) {
        if (me !== seq) return;
        if (t !== lastT && pl.state === 'buffering') { clearTimeout(watch); flow(job); set('playing'); }
        if (job.mode === 'live' && t - job.t0 > 15000) pl.tries = 0;
        if (!job.t0) job.t0 = t;
        lastT = t; F.emit('time', t);
      },
      end: function () { if (me !== seq) return; if (job.mode === 'live') fail('fin de la emisión'); else { eng.stop(); set('ended'); } },
      error: function (e) { if (me === seq) fail(e); },
      sub: function (t, dur) {
        if (me !== seq || !pl.subOn) return;
        clearTimeout(subT);
        t = F.unent(String(t || '').replace(/<br\s*\/?>/gi, '\n').replace(/<[^>]+>/g, '')).trim();
        F.emit('sub', t);
        if (t) subT = setTimeout(function () { F.emit('sub', ''); }, F.clamp(dur || 5000, 800, 10000));
      }
    }); }
  }
  function kind(u) { var m = /\.(\w{2,5})(?:\?|$)/.exec(u); return !m ? 'TS' : /m3u8/i.test(m[1]) ? 'HLS' : m[1].toUpperCase(); }
  /* Al registro: cuánto ha tardado en verse y, si antes había fallado, a la de cuántas */
  function seen(job) { var t = F.trail.secs(Date.now() - job.at), n = pl.tries; job.from = Date.now(); if (n) F.log('Se ve al intento ' + (n + 1) + ', en ' + t); else F.note('Se ve en ' + t); F.trail.fine(job.sp || job.pl); delete job.reply; }
  function flow(job) { if (job.held) job.lost += Date.now() - job.held; job.held = 0; }
  /* Cuánto se ha visto y cuántas veces se ha parado a cargar */
  function seenFor(job) { if (!started) return ''; flow(job); return ' tras ' + F.trail.ago(Date.now() - (job.from || Date.now())) + (job.stops ? ', con ' + job.stops + (job.stops > 1 ? ' parones' : ' parón') + ' (' + F.trail.secs(job.lost) + ' en total)' : ', sin parones'); }
  function bye(why) { if (cur) F.note(why + seenFor(cur)); }
  /* Qué vídeo es: tamaño, formato, fps, audio y velocidad */
  function tech(job) {
    var v = pl.video(), a = eng.tracks('AUDIO'), t = eng.tracks('TEXT').length, r = eng.rate(), x = a.filter(function (z) { return z.on; })[0] || a[0]; if (!v && !a.length) return;
    F.note('Vídeo: ' + [v ? v.w + ' × ' + v.h : 'tamaño desconocido', v && v.c ? F.media.codec(v.c) || v.c : '', v && v.fps ? String(v.fps).replace('.', ',') + ' fps' : '', x ? 'audio ' + [x.c, x.ch ? x.ch + ' canales' : ''].filter(Boolean).join(' ') : 'sin pistas de audio', a.length > 1 ? a.length + ' pistas de audio' : '', t ? t + ' de subtítulos' : '', r ? (r / 1e6).toFixed(1).replace('.', ',') + ' Mb/s' : ''].filter(Boolean).join(', '));
  }
  function first(job, me) {
    pl.subOn = false; eng.subs(false);
    if (job.mode === 'live' && job.urls.length > 1) F.src.worked(job.sp || job.pl, job.urls[job.ui]);
    setTimeout(function () {
      if (me !== seq) return;
      var want = F.store.set().audioLang, t = want ? eng.tracks('AUDIO') : [];
      if (t.length > 1) { var m = t.filter(function (x) { return F.langMatch(x.lang, want); })[0]; if (m && !m.on) eng.setTrack('AUDIO', m.id); }
      F.emit('tracks');
    }, 900);
    if (pl.fpsState !== 'no') setTimeout(function () { if (me === seq && pl.state === 'playing') measure(job); }, 1500);
    setTimeout(function () { if (me === seq && !job.known) { job.known = 1; tech(job); } }, 10000);
  }
  /* Los fps se guardan por canal; si cambia la resolución se vuelven a medir. */
  function measure(job) {
    var v = eng.video(), o = F.store.user(job.pl.id).fps[fkey(job)];
    if (!v || !v.h) { if ((job.wait = (job.wait || 0) + 1) < 6) setTimeout(function () { if (cur === job && pl.state === 'playing') measure(job); }, 2000); return; }      /* la TV aún no sabe el tamaño */
    if (v.fps || (o && (o[1] === v.h || !o[1])) || picky(job)) return;
    pl.fpsState = 'busy'; F.emit('tracks'); probed = Date.now();
    F.media.probe(job.sp || job.pl, job.urls[job.ui], job.ua, function (r, why) {
      probed = Date.now(); note(job, r, v, why); if (!r && why === 'deny' && job.twice) learn(job); if (r) setTimeout(function () { if (cur === job && pl.state === 'playing' && probed) spare(job); }, 6500);
      if (!r && !job.twice) { job.twice = 1; pl.fpsState = 'busy'; setTimeout(function () { if (cur === job && pl.state === 'playing') measure(job); else if (cur === job) pl.fpsState = ''; }, 8000); }
    });
  }
  /* Si medir corta la imagen dos veces seguidas en una lista, durante un día se mide en ella antes de abrir el canal (solo la primera vez).
     Nunca para siempre: el corte pudo ser del proveedor. Una medición sin corte pone la cuenta a cero. */
  var probed = 0;
  function picky(job) { var h = F.store.set().fpsHit[(job.sp || job.pl).id]; return !!h && h[0] > 1 && Date.now() - h[1] < 864e5; }
  /* El servidor rechaza la segunda conexión: igual que si cortara la imagen, desde el próximo canal se mide antes de abrir */
  function learn(job) { var c = F.store.set().fpsHit; c[(job.sp || job.pl).id] = [2, Date.now(), 0]; F.store.set({ fpsHit: c }); }
  /* Si tampoco antes de abrir se consigue en dos canales seguidos, durante una hora no se retrasa más la apertura */
  function vain(job) { var h = F.store.set().fpsHit[(job.sp || job.pl).id]; return !!h && h[2] > 1; }
  function tally(job, r) { var c = F.store.set().fpsHit, h = c[(job.sp || job.pl).id]; if (!h) return; h[2] = r ? 0 : (h[2] || 0) + 1; if (h[2] > 1) h[1] = Date.now() - 828e5; F.store.set({ fpsHit: c }); }
  function spare(job) { var c = F.store.set().fpsHit, id = (job.sp || job.pl).id; if (c[id]) { delete c[id]; F.store.set({ fpsHit: c }); } }
  function blame(job) { if (!probed || Date.now() - probed > 6000) return; probed = 0; var c = F.store.set().fpsHit, id = (job.sp || job.pl).id; c[id] = [(c[id] ? c[id][0] : 0) + 1, Date.now()]; F.store.set({ fpsHit: c }); F.log('Medir fps', 'cortó la emisión'); }
  function fkey(job) { return job.mode === 'vod' ? 'v:' + job.item.id : job.via ? 'c:' + job.sp.id + job.via.k : job.item.k; }
  function note(job, r, v, why) {
    pl.fpsState = r ? '' : 'no'; pl.fpsWhy = r ? '' : why;
    if (r) { var u = F.store.user(job.pl.id), k = fkey(job);
      var ks = Object.keys(u.fps); if (ks.length > 600) delete u.fps[ks[0]];
      u.fps[k] = [r.fps, v ? v.h : 0, r.inter && (!v || F.media.codec(v.c) === 'H.264') ? 1 : 0]; F.store.saveUser(job.pl.id); }
    F.emit('tracks');
  }
  /* A petición. En las listas donde medir corta la imagen, para la emisión unos segundos y la retoma. */
  pl.measure = function (done) {
    var job = cur, v = eng.video(); if (!job) return; pl.fpsState = 'busy'; F.emit('tracks');
    (function () {
      var free = !picky(job), pos = job.mode !== 'live' && started ? eng.time() || lastT : 0;
      if (!free) { clearTimers(); seq++; eng.stop(); set('opening'); }
      setTimeout(function () { if (cur !== job) return;
        F.media.probe(job.sp || job.pl, job.urls[job.ui], job.ua, function (r, why) { if (cur !== job) return; if (!r && free && why === 'deny') { learn(job); pl.measure(done); return; } note(job, r, v, why); if (!free) { if (pos) job.start = pos; job.t0 = 0; open(); } done(r); }, true);
      }, free ? 0 : 1200);
    })();
  };
  function fail(e) {
    var job = cur; if (!job) return;
    clearTimers(); seq++;
    F.log('Reproducción' + (F.wire.on((job.sp || job.pl).id) ? ' por WireGuard: ' : ': ') + job.urls[job.ui] + seenFor(job), e);
    pl.err = say(e); job.why = e; setTimeout(function () { if (cur === job && pl.state === 'retry' && F.wire.on((job.sp || job.pl).id)) explain(job, e); }, 0);
    var pos = job.mode !== 'live' && started ? eng.time() || lastT : 0;
    eng.stop();
    pl.tries++;
    var me = seq, live = job.mode === 'live', now = Date.now(), n = job.urls.length, L = job.sp || job.pl;
    if (started) blame(job);
    if (live && started) { job.cuts = (job.cuts || []).filter(function (t) { return now - t < 12e4; }).concat(now); }
    /* La TV no dice qué ha contestado el proveedor: al primer fallo se le pregunta y luego se sigue. Si da el vídeo, se espera a que cierre esa conexión: puede admitir solo una */
    if (e && e.wire || started) F.trail.failed(L, null, how(e), e && e.wire ? e.message : '');
    else if (F.trail.on() && !job.seen) { job.seen = 1; set('retry'); F.net.look(job.urls[job.ui], L, 4000).then(function (r) { job.reply = r; F.trail.failed(L, r, how(e), r.down ? r.why : ''); if (me === seq && cur === job) retryT = setTimeout(function () { if (me === seq && cur === job) on(); }, r.code >= 200 && r.code < 300 ? 1500 : 0); }); return; }
    on();
    function on() {
    if (live && !job.spare && F.store.set().backup !== 'off') {          /* primer fallo: se buscan otras copias del canal */
      set('retry'); pl.max = 5; F.src.copies(job.pl, job.item).then(function (l) { if (me === seq && cur === job) { job.spare = l; again(job, pos); } }); return;
    }
    again(job, pos);
    }
  }
  function again(job, pos) {
    var live = job.mode === 'live', n = job.urls.length, was = job.urls[job.ui], more = live && job.spare && job.spare.length, max = more ? Math.max(2, n) : live ? Math.max(5, n + 1) : n > 1 ? 3 : 2;
    if (more && (pl.tries >= max || (job.cuts || []).length > 2)) { use(job, job.spare.shift()); max = 5; }
    else if (pl.tries >= max) {
      set('error'); explain(job, job.why);
      /* En directo se vuelve a probar solo cada medio minuto, durante un cuarto de hora */
      if (live && (job.back = (job.back || 0) + 1) <= 30) { var mine = seq; retryT = setTimeout(function () { if (mine === seq && cur === job && pl.state === 'error') pl.retry(true); }, 30000); }
      return;
    } else if (n > 1 && !started) job.ui = (job.ui + 1) % job.urls.length;
    if (pos) job.start = pos;
    pl.max = max; set('retry');
    var me = seq;
    retryT = setTimeout(function () { if (me === seq && cur === job) { job.t0 = 0; open(); } }, pl.tries < 2 || job.urls[job.ui] !== was ? 400 : 1500 * pl.tries);        /* solo se espera más si se repite la misma dirección */
  }
  /* Sigue con otra copia: el canal es el mismo para la guía y la lista; cambia de dónde sale el vídeo */
  function use(job, c) {
    F.note('Se pasa a otra copia del canal' + (c.pl.id !== job.pl.id ? ', de otra lista (' + F.trail.host(c.pl) + ')' : ''));
    delete job.seen; delete job.reply; delete job.known; job.via = c.ch; job.sp = c.pl; job.urls = F.src.liveUrls(c.pl, c.ch); job.ua = c.ch.ua || F.src.ua(c.pl); job.cookie = c.ch.ck; job.ui = 0; job.cuts = []; pl.tries = 0; pl.fpsState = '';
    F.ui.toast('Emisión alternativa: ' + c.ch.n + (c.pl.id !== job.pl.id ? ' (' + c.pl.name + ')' : ''));
  }
  pl.useCopy = function (c) { var job = cur; if (!job) return; clearTimers(); seq++; eng.stop(); if (c) use(job, c); else origin(job); job.t0 = 0; pl.err = ''; open(); };
  function origin(job) { delete job.via; delete job.sp; delete job.spare; job.cuts = []; job.urls = F.src.liveUrls(job.pl, job.item); job.ua = job.item.ua || F.src.ua(job.pl); job.cookie = job.item.ck; job.ui = 0; pl.tries = 0; pl.fpsState = ''; }
  function begin(job) { bye('Se cambia de emisión'); cur = job; job.ui = 0; job.t0 = 0; pl.job = job; pl.mode = job.mode; pl.item = job.item; pl.tries = 0; pl.err = ''; pl.code = 0; lastT = job.start || 0; pl.aspect = null; pl.fpsState = ''; open(); F.emit('tune'); }

  pl.live = function (list, ch) {
    begin({ mode: 'live', pl: list, item: ch, name: ch.n, urls: F.src.liveUrls(list, ch), ua: ch.ua || F.src.ua(list), cookie: ch.ck });
    var u = F.store.user(list.id);
    u.recent = [ch.k].concat(u.recent.filter(function (k) { return k !== ch.k; })).slice(0, 40);
    F.store.saveUser(list.id);
    var lc = F.store.set().lastCh; lc[F.store.ukey(list.id)] = ch.k; F.store.set({ lastCh: lc });
  };
  pl.archive = function (list, ch, p, start) { begin({ mode: 'archive', pl: list, item: ch, prog: p, start: start || 0, name: ch.n, urls: F.src.archiveUrls(list, ch, p), ua: ch.ua || F.src.ua(list), cookie: ch.ck }); };
  pl.vod = function (list, v, start) { begin({ mode: 'vod', pl: list, item: v, name: v.title, urls: [v.url], ua: v.ua || F.src.ua(list), cookie: v.cookie, start: start || 0 }); };
  pl.retry = function (auto) { if (cur) { delete cur.reply; if (!auto) cur.back = 0; if (cur.mode === 'live') origin(cur); pl.tries = 0; cur.ui = 0; cur.t0 = 0; open(); } };
  /* Al volver la red no se espera al siguiente intento */
  pl.online = function () { if (cur && cur.mode === 'live' && (pl.state === 'error' || pl.state === 'retry')) pl.retry(true); };
  pl.stop = function () { bye('Cerrado'); F.media.stop(); seq++; clearTimers(); cur = null; pl.job = null; pl.mode = null; pl.item = null; if (eng) eng.stop(); set('idle'); };
  pl.toggle = function () {
    if (pl.state === 'paused') { if (eng.resume()) { F.note('Sigue tras la pausa'); set('playing'); } }
    else if (pl.state === 'playing' || pl.state === 'buffering') { clearTimeout(watch); if (eng.pause()) { F.note('En pausa'); set('paused'); } }
  };
  pl.play = function () { if (pl.state === 'paused') pl.toggle(); };
  pl.pause = function () { if (pl.state !== 'paused') pl.toggle(); };
  pl.seek = function (ms, done) { var me = seq; eng.seek(F.clamp(ms, 0, Math.max(0, pl.dur() - 2000) || ms), function () { if (me === seq) { lastT = eng.time(); if (done) done(); } }); };
  pl.time = function () { return started ? eng.time() : lastT; };
  pl.dur = function () { return eng.dur() || (cur && cur.item && cur.item.dur) || 0; };
  /* En la vista previa el vídeo llena el hueco: con «letter box» en un rectángulo pequeño algunas TVs lo encogen y lo descolocan */
  function fit() { return rect && rect[2] < 1920 ? 'fill' : pl.aspect || F.store.set().aspect; }
  pl.rect = function (x, y, w, h) { rect = [x, y, w, h]; eng.rect(rect); eng.aspect(fit()); };
  pl.setAspect = function (m) { pl.aspect = m; eng.aspect(fit()); };
  pl.tracks = function (k) { return eng.tracks(k); };
  pl.setAudio = function (id) { return eng.setTrack('AUDIO', id); };
  pl.setSub = function (id) { if (id === null) { pl.subOn = false; eng.subs(false); F.emit('sub', ''); return true; } pl.subOn = true; eng.subs(true); return eng.setTrack('TEXT', id); };
  pl.video = function () {
    var v = started ? eng.video() : null, o;
    if (v && cur) { o = F.store.user(cur.pl.id).fps[fkey(cur)]; if (o && (o[1] === v.h || !o[1])) { v.fps = v.fps || o[0]; v.inter = !!o[2]; } }
    return v;
  };
  pl.rate = function () { return started ? eng.rate() : 0; };

  /* Al salir a otra app la TV quita el decodificador: se cierra y se reabre al volver. */
  var parked = null;
  /* Se corta todo lo abierto con el proveedor, sin esperas ni temporizadores: justo después la TV congela la app y ya no se ejecuta nada */
  pl.leave = function (why) {
    if (F.net.away()) return; var was = cur, left, n;
    if (cur) { parked = cur; if (cur.mode !== 'live' && started) parked.start = pl.time(); bye(why); seq++; clearTimers(); }
    left = eng ? eng.stop() : ''; F.media.stop(); F.media.unpeek(); n = F.net.cut(); F.wire.cut();
    F.log(why, (was ? left ? 'el vídeo no se ha cerrado (' + left + ')' : 'vídeo cerrado' : 'sin vídeo') + (n ? ', ' + n + (n > 1 ? ' conexiones más cortadas' : ' conexión más cortada') : '') + (left ? '' : '. No queda nada abierto con el proveedor'));
    if (was) { F.emit('park'); pl.state = 'parked'; }
    F.trail.flush(); F.logSave(false); F.sync.flush();
  };
  pl.comeback = function () { if (!F.net.away()) return; F.net.wake(); F.log('Se vuelve a la app'); F.logSave(true); if (parked) { var j = parked; parked = null; if (cur === j) { pl.tries = 0; j.t0 = 0; open(); } } };
  document.addEventListener('visibilitychange', function () { if (document.hidden) pl.leave('La app pasa a segundo plano'); else pl.comeback(); });
  window.addEventListener('pagehide', function () { pl.leave('Se cierra la app'); });
})(window.F);
