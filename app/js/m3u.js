/* VINIPTV · lector M3U por flujo. Separa canales, películas y series. */
(function (F) {
  'use strict';
  /* Algunas listas dicen «catchup=0» para indicar que no hay archivo */
  function mode(s) { s = String(s || '').toLowerCase(); return /^(0|false|no|none|disabled)$/.test(s) ? '' : s; }
  var VOD = /\.(mp4|mkv|avi|mov|m4v|wmv|flv|mpg|mpeg|webm|divx)(\?|$)/i;
  var EP = /^(.*?)[\s._\-]*(?:S|T)(\d{1,2})\s*[\s._x\-]*E(\d{1,4})\b[\s._\-:]*(.*)$/i, EP2 = /^(.*?)[\s._\-]+(\d{1,2})x(\d{1,3})\b[\s._\-:]*(.*)$/i;

  function tail(line) {                    /* el nombre va tras la primera coma fuera de comillas */
    var q = false, i, c;
    for (i = 8; i < line.length; i++) { c = line.charAt(i); if (c === '"') q = !q; else if (c === ',' && !q) return [line.slice(0, i), line.slice(i + 1)]; }
    i = line.lastIndexOf(',');
    return i > 0 ? [line.slice(0, i), line.slice(i + 1)] : [line, ''];
  }
  function attrs(s) {
    var o = {}, re = /([a-zA-Z0-9_\-]+)\s*=\s*"([^"]*)"/g, m;
    while ((m = re.exec(s))) o[m[1].toLowerCase()] = m[2].trim();
    return o;
  }

  F.M3U = function () {
    this.dec = new TextDecoder('utf-8'); this.rest = '';
    this.chans = []; this.groups = []; this.gi = {}; this.keys = {};
    this.movies = {}; this.series = {}; this.sIdx = {}; this.nMovies = 0; this.nSeries = 0;
    this.epg = []; this.cur = null; this.ok = false; this.lines = 0; this.head = {};
  };
  var P = F.M3U.prototype;

  P.bytes = function (b) { return this.text(this.dec.decode(b, { stream: true })); };
  P.text = function (t) {
    var self = this, s = this.rest + t, p = 0;
    function run() {
      var t0 = Date.now(), i;
      while ((i = s.indexOf('\n', p)) >= 0) {
        self.line(s.slice(p, i)); p = i + 1;
        if ((++self.lines & 255) === 0 && Date.now() - t0 > 30) return F.yield().then(run);
      }
      self.rest = s.slice(p);
    }
    return run();
  };
  P.end = function () { this.line(this.rest); this.rest = ''; return this; };

  P.line = function (l) {
    l = l.trim(); if (!l) return;
    var m, c;
    if (l.charCodeAt(0) === 0xfeff) l = l.slice(1);
    if (l.charAt(0) === '#') {
      if (l.indexOf('#EXTINF') === 0) {
        this.ok = true;
        var t = tail(l), a = attrs(t[0]);
        this.cur = { n: t[1].trim() || a['tvg-name'] || 'Sin nombre', l: a['tvg-logo'] || a.logo || '', e: a['tvg-id'] || '', g: a['group-title'] || '', num: parseInt(a['tvg-chno'] || a['channel-number'], 10) || 0, ua: a['user-agent'] || a['http-user-agent'] || '', ct: mode(a.catchup || a['catchup-type']), cs: a['catchup-source'] || '', a: parseInt(a['catchup-days'], 10) || parseInt(a['tvg-rec'], 10) || parseInt(a.timeshift, 10) || 0, ty: (a['tvg-type'] || a.type || '').toLowerCase() };
      } else if (l.indexOf('#EXTM3U') === 0) {
        this.ok = true; this.head = attrs(l);
        var u = this.head['x-tvg-url'] || this.head['url-tvg'] || this.head['tvg-url'];
        if (u) this.epg = u.split(',').map(function (x) { return x.trim(); }).filter(function (x) { return /^https?:/i.test(x); });
      } else if ((c = this.cur)) {
        if ((m = /^#EXTGRP:\s*(.+)/i.exec(l))) { if (!c.g) c.g = m[1].trim(); }
        else if ((m = /^#EXTVLCOPT:\s*http-user-agent=(.+)/i.exec(l))) c.ua = m[1].trim().replace(/^"|"$/g, '');
        else if ((m = /^#EXTVLCOPT:\s*http-cookies?=(.+)/i.exec(l))) c.ck = m[1].trim();
        else if ((m = /^#EXTHTTP:\s*(\{.*\})/i.exec(l))) { try { var h = JSON.parse(m[1]); Object.keys(h).forEach(function (k) { if (/^user-agent$/i.test(k)) c.ua = h[k]; if (/^cookie$/i.test(k)) c.ck = h[k]; }); } catch (e) {} }
      }
      return;
    }
    c = this.cur; this.cur = null;
    if (!c) { if (!this.ok || !/^[a-z]+:\/\//i.test(l)) return; c = { n: l.split('/').pop(), l: '', e: '', g: '', num: 0, ua: '', ct: '', cs: '', a: 0, ty: '' }; }
    var bar = l.indexOf('|');               /* url|User-Agent=…&Cookie=… */
    if (bar > 0) {
      l.slice(bar + 1).split('&').forEach(function (kv) {
        var i = kv.indexOf('='), k = kv.slice(0, i), v = kv.slice(i + 1);
        try { v = decodeURIComponent(v); } catch (e) {}
        if (/^user-agent$/i.test(k)) c.ua = v; else if (/^cookie$/i.test(k)) c.ck = v;
      });
      l = l.slice(0, bar).trim();
    }
    this.item(c, l);
  };

  P.item = function (c, url) {
    var g = c.g || 'Sin grupo', isS = c.ty.indexOf('serie') === 0 || /\/series\//.test(url), isM = c.ty.indexOf('movie') === 0 || c.ty === 'vod' || /\/movie\//.test(url);
    var live = c.ty === 'live' || c.ty === 'stream', file = VOD.test(url), m;
    if (!live && (isS || isM || file)) {
      m = isM && !isS ? null : EP.exec(c.n) || EP2.exec(c.n);
      if (m || isS) {
        var title = (m ? m[1] : c.n).replace(/[\s\-_.:]+$/, '').trim() || c.n, sk = g + '\u0001' + title, s = this.sIdx[sk];
        if (!s) { s = this.sIdx[sk] = { id: 's:' + title, n: title, l: c.l, eps: [], ua: c.ua || undefined }; (this.series[g] = this.series[g] || []).push(s); this.nSeries++; }
        s.eps.push({ s: m ? +m[2] : 1, e: m ? +m[3] : s.eps.length + 1, n: (m && m[4]) || '', u: url });
        return;
      }
      (this.movies[g] = this.movies[g] || []).push({ id: 'm:' + c.n, n: c.n, l: c.l, u: url, ua: c.ua || undefined, ck: c.ck });
      this.nMovies++;
      return;
    }
    if (this.gi[g] === undefined) { this.gi[g] = this.groups.length; this.groups.push({ id: 'g:' + g, n: g }); }
    var k = c.n + '|' + c.e, kk = k, i = 2;
    while (this.keys[kk]) kk = k + '#' + i++;
    this.keys[kk] = 1;
    var ch = { k: kk, n: c.n, l: c.l, g: 'g:' + g, u: url, e: c.e, num: c.num || this.chans.length + 1 };
    var ct = c.ct || mode(this.head.catchup || this.head['catchup-type']), cs = c.cs || this.head['catchup-source'] || '';
    if (c.ua) ch.ua = c.ua;
    if (c.ck) ch.ck = c.ck;
    if (ct || cs || c.a) { ch.a = c.a || parseInt(this.head['catchup-days'], 10) || 7; ch.ct = ct.toLowerCase(); ch.cs = cs; }
    this.chans.push(ch);
  };
})(window.F);
