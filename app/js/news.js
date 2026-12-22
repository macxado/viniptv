/* VINIPTV · versiones nuevas. Una app de TV no puede instalarse a sí misma: aquí solo se avisa. En Android y Windows sí se instala (Update.kt). */
(function (F) {
  'use strict';
  var N = F.news = { found: '', at: 0, url: 'https://api.github.com/repos/macxado/viniptv/releases/latest' }, asked = 0;
  /* Por números: 2.10.0 es posterior a 2.9.1. Las mismas cuentas que newer() en Update.kt. */
  N.newer = function (a, b) {
    var x = String(a).split('.'), y = String(b).split('.');
    for (var i = 0; i < Math.max(x.length, y.length); i++) { var d = (parseInt(x[i], 10) || 0) - (parseInt(y[i], 10) || 0); if (d) return d > 0; }
    return false;
  };
  N.check = function () {
    asked = Date.now();
    return new Promise(function (ok, ko) {
      var x = new XMLHttpRequest(); x.open('GET', N.url, true); x.timeout = 20000;
      x.onload = function () {
        try {
          if (x.status !== 200) throw new Error('HTTP ' + x.status);
          var r = JSON.parse(x.responseText), v = String(r.tag_name || '').replace(/^v/, '');
          N.at = Date.now(); N.found = !r.draft && !r.prerelease && N.newer(v, F.VERSION) && (r.assets || []).some(function (a) { return /\.wgt$/.test(a.name); }) ? v : ''; ok(N.found);
        } catch (e) { ko(e); }
      };
      x.onerror = function () { ko(new Error('Sin conexión')); }; x.ontimeout = x.onerror; x.send();
    });
  };
  /* Dos veces al día, y un solo aviso por versión. app.js solo lo llama fuera del reproductor. */
  N.auto = function () {
    var s = F.store.set(); if (s.autoUp === false || Date.now() - N.at < 432e5 || Date.now() - asked < 36e5) return;
    N.check().then(function (v) { if (v && F.store.set().upSeen !== v) { F.store.set({ upSeen: v }); F.ui.toast('Versión ' + v + ' disponible. Más información en Ajustes › Acerca de'); } }, function (e) { F.log('Buscar actualizaciones', e); });
  };
})(window.F);
