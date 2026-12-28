/* VINIPTV · guía de reserva para los canales de España: muchas listas traen la suya con un solo día, o sin los de deportes.
   Es pública (EPG dobleM, en GitHub), trae siete días y se casa por el nombre del canal. Nunca sustituye a la de la lista: solo sigue donde acaba.
   Mismas reglas que data/Spare.kt: si cambias una, cambia la otra. */
(function (F) {
  'use strict';
  var sp = F.spare = {}, map = {}, joined = {}, at = 0, tried = 0, turn = 0, busy = false, LIFE = 12 * 36e5;
  sp.URL = 'https://raw.githubusercontent.com/davidmuma/EPG_dobleM/master/guiatv.xml';
  /* Con menos de tres de estos, la lista no es de España y no se descarga nada */
  var KNOWN = ['la1', 'la2', 'antena3', 'cuatro', 'telecinco', 'lasexta', 'teledeporte', 'mlaliga', 'mdeportes', 'mvamos', 'daznlaliga', 'dazn1', 'gol'];
  var FOREIGN = /^\s*[A-Za-z]{2}\s*[|·]/, TAIL = /\((or|[a-z]|\d)\)|\[[^\]]*\]/g;
  var SAME = { eurosport: 'eurosport1', golplay: 'gol', goltv: 'gol', vamos: 'mvamos', mellasvamos: 'mvamos3', ellasvamos: 'mvamos3', hypermotion: 'laligahypermotion', hypermotion2: 'laligahypermotion2', mlaliga1: 'mlaliga', daznlaliga1: 'daznlaliga', mligadecampeones1: 'mligadecampeones', mdeportes1: 'mdeportes', mvamos1: 'mvamos', tdp: 'teledeporte' };
  /* El mismo canal, lo escriba como lo escriba cada lista: «M. La Liga TV 2 HD 1080 (B)», «ES| M+ LALIGA 2 FHD» y «M+ LaLiga 2» */
  sp.key = function (s) {
    var w = ' ' + F.bare(s).replace(TAIL, ' ').replace(/[^a-z0-9+]+/g, ' ').trim() + ' ';
    w = w.replace(/^ (movistar ?plus ?\+?|movistar ?\+?|m ?\+|m(?= ))/, ' m ').replace(/ +/g, ' ');
    [[' la liga', ' laliga'], ['smartbank', 'hypermotion'], ['laligatv', 'laliga'], ['laliga tv', 'laliga'], ['hypermotiontv', 'hypermotion'], ['hypermotion tv', 'hypermotion'], [' liga campeones ', ' liga de campeones '], [' m dazn', ' dazn']].forEach(function (x) { w = w.split(x[0]).join(x[1]); });
    w = w.replace(/ (es|esp|spain|espana) $/, ' ').replace(/[ +]/g, ''); return Object.prototype.hasOwnProperty.call(SAME, w) ? SAME[w] : w;
  };
  /* Los de otros países llevan delante sus siglas: aquí no cuentan */
  sp.label = function (s) { return FOREIGN.test(s) ? '' : sp.key(s); };

  sp.clear = function () { turn++; map = {}; joined = {}; at = tried = 0; busy = false; };
  /* Lo que da la lista (own) y, desde donde acaba, lo de la reserva */
  sp.fill = function (ch, own) {
    var more = map[ch.k], j; if (!more) return own; if (!own || !own.length) return more;
    j = joined[ch.k]; if (!j || j[0] !== own) j = joined[ch.k] = [own, sp.join(own, more)]; return j[1];
  };
  /* Sigue donde acaba own. Si el último programa de own se cruza con el siguiente, se recorta */
  sp.join = function (own, more) {
    var end = own[own.length - 1][1], i = 0, from; while (i < more.length && more[i][1] <= end + 6e5) i++; if (i === more.length) return own; from = more[i][0];
    return own.filter(function (p) { return p[0] < from; }).map(function (p) { return p[1] > from ? [p[0], from, p[2], p[3]] : p; }).concat(more.slice(i));
  };
  /* Recorre l por tandas, sin parar la TV */
  function each(l, me, f) { var i = 0; return new Promise(function (ok, ko) { (function next() { var t = Date.now(); if (me !== turn) return ok(); try { while (i < l.length && Date.now() - t < 14) f(l[i++]); } catch (e) { return ko(e); } if (i < l.length) setTimeout(next, 0); else ok(); })(); }); }

  /* Promesa: verdadero si hay algo nuevo que enseñar */
  sp.load = function (pl) {
    var now = Date.now(), me = turn, keys = [], all = {}, lands, here, news = false; if (busy || !F.store.set().epgFill || at && now - at < LIFE || now - tried < 18e5) return Promise.resolve(false);
    busy = true; lands = F.src.lands(); here = Object.keys(lands).some(function (g) { return lands[g] > 0; });
    function put(m) { map = {}; joined = {}; keys.forEach(function (x) { var i, l; for (i = 1; i < x.length; i++) if ((l = m[x[i]])) { map[x[0]] = l; return; } }); }
    return each(F.src.live || [], me, function (c) { var p = F.foot.place(c.n, lands[c.g]), x; if (p < 0 || !p && here) return; x = [c.k].concat([sp.key(c.n), sp.key(c.e)].filter(Boolean)); if (x.length > 1) { keys.push(x); x.slice(1).forEach(function (k) { all[k] = 1; }); } }).then(function () {
      if (me !== turn || KNOWN.filter(function (k) { return all[k]; }).length < 3) return;
      return F.store.get(pl.id + ':reserva').then(function (d) {
        if (me !== turn) return; if (d && d.t !== at) { put(d.map); at = d.t; news = true; } if (at && now - at < LIFE) return;
        tried = now; var p = new F.epg.Parser([], 7, { keys: Object.keys(all), key: sp.label });
        return F.net.stream(sp.URL, null, function (b) { if (me !== turn) throw new Error('cancelado'); return p.bytes(b); }).then(function () {
          var m = {}, n = 0; if (me !== turn) return; p.end(); Object.keys(p.alias).forEach(function (k) { var l = p.map[p.alias[k]]; if (l) { m[k] = l; n += l.length; } }); if (!n) return;
          put(m); at = now; news = true; F.note('Guía de reserva: ' + n + ' programas de ' + Object.keys(m).length + ' canales'); return F.store.put(pl.id + ':reserva', { t: now, map: m });
        });
      });
    }).catch(function (e) { if (me !== turn) return; if (e.gone) tried = 0; else F.log('Guía de reserva', e); }).then(function () { if (me !== turn) return false; busy = false; return news; });
  };
})(window.F);
