/* VINIPTV · versiones nuevas. Una app de TV no puede instalarse a sí misma: aquí solo se avisa. En Android y Windows sí se instala (Update.kt). */
(function (F) {
  'use strict';
  var N = F.news = { found: '', at: 0, url: 'https://api.github.com/repos/macxado/viniptv/releases/latest' }, asked = 0, failed = false, due = '', tm;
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
  /* Al instante al abrir la app (open) y dos veces al día si sigue abierta; un solo aviso por versión. Sin conexión, se repite al poco. Mismos plazos que news() en AppModel.kt. */
  N.auto = function (open) {
    var s = F.store.set(), t = Date.now(); if (s.autoUp === false || t - asked < (failed ? 6e4 : 6e5) || (!open && !failed && t - N.at < 432e5)) return;
    N.check().then(function (v) { failed = false; if (v && F.store.set().upSeen !== v) { due = v; tell(); } }, function (e) { failed = true; F.log('Buscar actualizaciones', e); });
  };
  /* El aviso espera a que no haya nada delante: la entrada, la elección de perfil, el reproductor… */
  function tell() {
    clearTimeout(tm); if (!due) return; if (!F.app.free()) { tm = setTimeout(tell, 1000); return; }
    F.store.set({ upSeen: due }); F.ui.toast('Versión ' + due + ' disponible. Más información en Ajustes › Acerca de', 7000); due = '';
  }
})(window.F);
