/* VINIPTV · guía de reserva para los canales de España: muchas listas traen la suya con un solo día, o sin los de deportes.
   Es pública (EPG dobleM, en GitHub), trae siete días, de los que se guardan tres, y se casa por el nombre del canal. Nunca sustituye a la de la lista: solo sigue donde acaba.
   Mismas reglas que data/Spare.kt: si cambias una, cambia la otra. */
(function (F) {
  'use strict';
  var sp = F.spare = {}, map = {}, joined = {}, at = 0, tried = 0, turn = 0, busy = false, born = 0, LIFE = 24 * 36e5;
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

  sp.clear = function () { turn++; born = Date.now(); map = {}; joined = {}; at = tried = 0; busy = false; };
  /* Lo que da la lista (own) y, desde donde acaba, lo de la reserva */
  sp.fill = function (ch, own) {
    var more = map[ch.k], j; if (!more) return own; if (!own || !own.length) return more;
    j = joined[ch.k]; if (!j || j[0] !== own) j = joined[ch.k] = [own, sp.join(own, more)]; return j[1];
  };
  /* Dice lo que dan de aquí a dos días, al menos */
  sp.covers = function (c) { var l = map[c.k]; return !!l && l[l.length - 1][1] > Date.now() + 1728e5; };
  /* Sigue donde acaba own. Si el último programa de own se cruza con el siguiente, se recorta */
  sp.join = function (own, more) {
    var end = own[own.length - 1][1], i = 0, from; while (i < more.length && more[i][1] <= end + 6e5) i++; if (i === more.length) return own; from = more[i][0];
    return own.filter(function (p) { return p[0] < from; }).map(function (p) { return p[1] > from ? [p[0], from, p[2], p[3]] : p; }).concat(more.slice(i));
  };
  /* Recorre l por tandas cortas y con descansos: la TV sigue atendiendo al mando y al vídeo */
  function each(l, me, f) { var i = 0; return new Promise(function (ok, ko) { (function next() { var t = Date.now(); if (me !== turn) return ok(); try { while (i < l.length && Date.now() - t < 8) f(l[i++]); } catch (e) { return ko(e); } if (i < l.length) setTimeout(next, 16); else ok(); })(); }); }

  /* Promesa: verdadero si hay algo nuevo que enseñar.
     Al abrir la app solo se lee lo guardado: qué canales usan la reserva (':claves', con la firma de la lista) y su programación. La descarga son 33 MB y espera a WAIT, para no competir con el primer canal */
  sp.WAIT = 45000;
  sp.load = function (pl) {
    var now = Date.now(), me = turn, keys = null, news = false, sig; if (busy || !F.store.set().epgFill || at && now - at < LIFE || now - tried < 18e5) return Promise.resolve(false);
    busy = true; sig = JSON.stringify([1, F.src.data && F.src.data.rev || F.src.t, (F.src.live || []).length, F.store.user(pl.id).names]);
    function put(d) { map = {}; joined = {}; at = d.t; news = true; keys.forEach(function (x) { var i, l; for (i = 1; i < x.length; i++) if ((l = d.map[x[i]])) { map[x[0]] = l; return; } }); }
    /* Recorre la lista una sola vez por cada actualización suya */
    function scan() {
      if (keys) return Promise.resolve(); var l = [], lands = F.src.lands(), here = Object.keys(lands).some(function (g) { return lands[g] > 0; });
      return each(F.src.live || [], me, function (c) { var p = F.foot.place(c.n, lands[c.g]), x; if (p < 0 || !p && here) return; x = [c.k].concat([sp.key(c.n), sp.key(c.e)].filter(Boolean)); if (x.length > 1) l.push(x); }).then(function () { if (me !== turn) return; keys = l; return F.store.put(pl.id + ':claves', { sig: sig, l: l }); });
    }
    return Promise.all([F.store.get(pl.id + ':reserva'), F.store.get(pl.id + ':claves')]).then(function (r) {
      var d = r[0], due = !d || now - d.t >= LIFE; if (me !== turn) return; if (r[1] && r[1].sig === sig) keys = r[1].l; if (due && now - born < sp.WAIT) { due = false; if (!d) return; }
      return scan().then(function () {
        if (me !== turn) return; if (d && d.t !== at) put(d); if (!due) return;
        var all = {}; keys.forEach(function (x) { x.slice(1).forEach(function (k) { all[k] = 1; }); }); if (KNOWN.filter(function (k) { return all[k]; }).length < 3) return;
        tried = now; var p = new F.epg.Parser([], 3, { keys: Object.keys(all), key: sp.label });
        return F.net.stream(sp.URL, null, function (b) { if (me !== turn) throw new Error('cancelado'); return p.bytes(b); }).then(function () {
          var m = {}, n = 0; if (me !== turn) return; p.end(); Object.keys(p.alias).forEach(function (k) { var l = p.map[p.alias[k]]; if (l) { m[k] = l; n += l.length; } }); if (!n) return;
          d = { t: now, map: m }; put(d); F.note('Guía de reserva: ' + n + ' programas de ' + Object.keys(m).length + ' canales'); return F.store.put(pl.id + ':reserva', d);
        });
      });
    }).catch(function (e) { if (me !== turn) return; if (e.gone) tried = 0; else F.log('Guía de reserva', e); }).then(function () { if (me !== turn) return false; busy = false; return news; });
  };
})(window.F);
