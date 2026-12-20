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
    this.stop = function () { token++; var s = st(); if (s !== 'NONE' && s !== 'IDLE') try { av.stop(); } catch (e) {} if (s !== 'NONE') try { av.close(); } catch (e) {} };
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
    this.stop = function () { cb = null; v.pause(); v.removeAttribute('src'); v.load(); };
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
  pl.init = function () { eng = window.webapis && webapis.avplay ? new AV() : new H5(); pl.engine = eng.name; };
  var ERR = {
    PLAYER_ERROR_CONNECTION_FAILED: 'No hay conexión con el servidor', PLAYER_ERROR_NO_SUCH_FILE: 'El servidor no encuentra esta emisión', PLAYER_ERROR_NOT_SUPPORTED_FORMAT: 'La TV no admite este formato',
    PLAYER_ERROR_NOT_SUPPORTED_FILE: 'La TV no admite este formato', PLAYER_ERROR_INVALID_URI: 'La dirección no es válida', PLAYER_ERROR_SEEK_FAILED: 'No se pudo avanzar', timeout: 'El servidor tarda demasiado en responder'
  };
  function say(e) { return ERR[e] || 'No se pudo reproducir (' + e + ')'; }
  function set(s) { if (pl.state !== s) { pl.state = s; saver(s === 'playing' || s === 'buffering' || s === 'opening'); F.emit('player', s); } }
  function saver(off) { try { var a = webapis.appcommon; a.setScreenSaver(off ? a.AppCommonScreenSaverState.SCREEN_SAVER_OFF : a.AppCommonScreenSaverState.SCREEN_SAVER_ON, F.noop, F.noop); } catch (e) {} }

  var cur = null, watch = 0, retryT = 0, lastT = 0, started = false, subT = 0;
  function clearTimers() { clearTimeout(watch); clearTimeout(retryT); clearTimeout(subT); F.emit('sub', ''); }

  function open() {
    F.media.stop();
    var me = ++seq, job = cur, S = F.store.set();
    clearTimers(); started = false;
    set('opening');
    watch = setTimeout(function () { if (me === seq) fail('timeout'); }, 25000);
    eng.open({ url: job.urls[job.ui], ua: job.ua, cookie: job.cookie, start: job.start || 0, buffer: S.buffer, aspect: fit(), uhd: /\b(4k|uhd|8k)\b/i.test(job.name || '') }, {
      playing: function () {
        if (me !== seq) return;
        clearTimeout(watch);
        if (!started) { started = true; pl.err = ''; first(job, me); }
        set('playing');
      },
      buffer: function (on, p) {
        if (me !== seq) return;
        pl.pct = p || 0;
        if (!started || pl.state === 'paused') return;
        clearTimeout(watch);
        if (on) { if (pl.state === 'playing') set('buffering'); watch = setTimeout(function () { if (me === seq) fail('timeout'); }, 30000); }
        else if (pl.state === 'buffering') set('playing');
      },
      time: function (t) {
        if (me !== seq) return;
        if (t !== lastT && pl.state === 'buffering') { clearTimeout(watch); set('playing'); }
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
    });
  }
  function first(job, me) {
    pl.subOn = false; eng.subs(false);
    if (job.mode === 'live' && job.pl.type === 'xtream' && job.urls.length > 1) {
      var f = job.urls[job.ui].split('.').pop();
      if (job.pl.okFmt !== f) { job.pl.okFmt = f; F.store.savePlaylist(job.pl); }
    }
    setTimeout(function () {
      if (me !== seq) return;
      var want = F.store.set().audioLang, t = want ? eng.tracks('AUDIO') : [];
      if (t.length > 1) { var m = t.filter(function (x) { return F.langMatch(x.lang, want); })[0]; if (m && !m.on) eng.setTrack('AUDIO', m.id); }
      F.emit('tracks');
    }, 900);
    if (job.mode === 'live') setTimeout(function () { if (me === seq && pl.state === 'playing') measure(job); }, 5000);
  }
  /* Los fps se guardan por canal; si cambia la resolución se vuelven a medir. */
  function measure(job) {
    var v = eng.video(), u = F.store.user(job.pl.id), k = job.item.k, o = u.fps[k];
    if (!v || v.fps || (o && o[1] === v.h)) return;
    F.media.probe(job.pl, job.urls[job.ui], job.ua, function (r) {
      var ks = Object.keys(u.fps); if (ks.length > 600) delete u.fps[ks[0]];
      u.fps[k] = [r.fps, v.h, r.inter && F.media.codec(v.c) === 'H.264' ? 1 : 0]; F.store.saveUser(job.pl.id); F.emit('tracks');
    });
  }
  function fail(e) {
    var job = cur; if (!job) return;
    clearTimers(); seq++;
    F.log('Reproducción: ' + job.urls[job.ui], e);
    pl.err = say(e);
    var pos = job.mode !== 'live' && started ? eng.time() || lastT : 0;
    eng.stop();
    pl.tries++;
    var max = job.mode === 'live' ? 5 : job.urls.length > 1 ? 3 : 2;
    if (pl.tries >= max) { set('error'); return; }
    if (job.urls.length > 1 && !started) job.ui = (job.ui + 1) % job.urls.length;
    if (pos) job.start = pos;
    pl.max = max; set('retry');
    var me = seq;
    retryT = setTimeout(function () { if (me === seq && cur === job) { job.t0 = 0; open(); } }, pl.tries < 2 ? 400 : 1500 * pl.tries);
  }
  function begin(job) { cur = job; job.ui = 0; job.t0 = 0; pl.job = job; pl.mode = job.mode; pl.item = job.item; pl.tries = 0; pl.err = ''; lastT = job.start || 0; pl.aspect = null; open(); F.emit('tune'); }

  pl.live = function (list, ch) {
    begin({ mode: 'live', pl: list, item: ch, name: ch.n, urls: F.src.liveUrls(list, ch), ua: ch.ua || F.src.ua(list), cookie: ch.ck });
    var u = F.store.user(list.id);
    u.recent = [ch.k].concat(u.recent.filter(function (k) { return k !== ch.k; })).slice(0, 40);
    F.store.saveUser(list.id);
    var lc = F.store.set().lastCh; lc[list.id] = ch.k; F.store.set({ lastCh: lc });
  };
  pl.archive = function (list, ch, p) { begin({ mode: 'archive', pl: list, item: ch, prog: p, name: ch.n, urls: [F.src.archiveUrl(list, ch, p)], ua: ch.ua || F.src.ua(list), cookie: ch.ck }); };
  pl.vod = function (list, v, start) { begin({ mode: 'vod', pl: list, item: v, name: v.title, urls: [v.url], ua: v.ua || F.src.ua(list), cookie: v.cookie, start: start || 0 }); };
  pl.retry = function () { if (cur) { pl.tries = 0; cur.ui = 0; cur.t0 = 0; open(); } };
  pl.stop = function () { F.media.stop(); seq++; clearTimers(); cur = null; pl.job = null; pl.mode = null; pl.item = null; if (eng) eng.stop(); set('idle'); };
  pl.toggle = function () {
    if (pl.state === 'paused') { if (eng.resume()) set('playing'); }
    else if (pl.state === 'playing' || pl.state === 'buffering') { clearTimeout(watch); if (eng.pause()) set('paused'); }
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
    if (v && cur && cur.mode === 'live') { o = F.store.user(cur.pl.id).fps[cur.item.k]; if (o && o[1] === v.h) { v.fps = v.fps || o[0]; v.inter = !!o[2]; } }
    return v;
  };
  pl.rate = function () { return started ? eng.rate() : 0; };

  /* Al salir a otra app la TV quita el decodificador: se cierra y se reabre al volver. */
  var parked = null;
  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      if (!cur) return;
      parked = cur; if (cur.mode !== 'live') parked.start = pl.time();
      F.emit('park'); seq++; clearTimers(); eng.stop(); pl.state = 'parked';
    } else if (parked) { var j = parked; parked = null; if (cur === j) { pl.tries = 0; j.t0 = 0; open(); } }
  });
})(window.F);
