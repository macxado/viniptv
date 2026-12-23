/* VINIPTV · versiones nuevas. Una app de TV no puede instalarse a sí misma: aquí solo se avisa. En Android y Windows sí se instala (Update.kt). */
(function (F) {
  'use strict';
  var N = F.news = { found: '', notes: '', at: 0, url: 'https://api.github.com/repos/macxado/viniptv/releases?per_page=20' }, asked = 0, failed = false, due = '', tm;
  /* Por números: 2.10.0 es posterior a 2.9.1. Las mismas cuentas que newer() en Update.kt. */
  N.newer = function (a, b) {
    var x = String(a).split('.'), y = String(b).split('.');
    for (var i = 0; i < Math.max(x.length, y.length); i++) { var d = (parseInt(x[i], 10) || 0) - (parseInt(y[i], 10) || 0); if (d) return d > 0; }
    return false;
  };
  /* Notas de una versión (CHANGELOG.md) sin lo que es solo de otras apps ni apartados vacíos. Mismas cuentas que notesFor() en Update.kt. */
  N.text = function (body) {
    var out = [], APPS = ['Samsung', 'Android', 'Android TV', 'Windows', 'iPhone', 'TV'];
    function head() { if (out.length && out[out.length - 1].charAt(0) !== '•') out.pop(); }
    String(body || '').split('\n').forEach(function (l) {
      l = l.trim().replace(/\*\*/g, ''); if (!l || l.indexOf('Full Changelog') >= 0) return;
      if (!/^[-*] /.test(l)) { head(); out.push(l.replace(/^#+\s*/, '')); return; }
      l = l.slice(2).trim(); var i = l.indexOf(': '), to = i < 0 ? [] : l.slice(0, i).split(/, | y /);
      if (to.length && to.every(function (x) { return APPS.indexOf(x) >= 0; })) { if (to.indexOf('Samsung') < 0 && to.indexOf('TV') < 0) return; l = l.slice(i + 2); l = l.charAt(0).toUpperCase() + l.slice(1); }
      out.push('• ' + l);
    });
    head(); return out.map(function (l, i) { return i && l.charAt(0) !== '•' ? '\n' + l : l; }).join('\n');
  };
  /* Notas de varias versiones, de la más nueva a la más antigua, reunidas por apartados. Mismas cuentas que joinNotes() en Update.kt. */
  N.join = function (all) {
    var names = ['Nuevo', 'Cambios', 'Arreglado'], parts = {}, out = '', cut = false;
    names.forEach(function (h) { parts[h] = []; });
    all.forEach(function (t) { var h = ''; t.split('\n').forEach(function (l) {
      if (l.charAt(0) !== '•') { if (l.trim()) h = l.trim(); return; }
      if (!parts[h]) { parts[h] = []; names.push(h); } if (parts[h].indexOf(l) < 0) parts[h].push(l);
    }); });
    names.forEach(function (h) { parts[h].forEach(function (l, i) {
      if (cut) return; var add = (i || !out ? '' : '\n') + (i || !h ? '' : h + '\n') + l + '\n';
      if (out.length + add.length > 1500) cut = true; else out += add;
    }); });
    return (out + (cut ? '• Y más cambios.' : '')).trim();
  };
  /* Lo nuevo y, aparte, cómo instalarla: en una TV Samsung no se puede desde la app. */
  N.show = function () {
    function how() { F.ui.choose('Cómo instalar la versión ' + N.found, [{ n: 'Cerrar' }], 'Samsung no deja que una app se actualice sola. Entra en viniptv.macxado.wtf/descargas desde el móvil o el ordenador y sigue los pasos de «TV Samsung». Conservas tus listas y tus ajustes.'); }
    if (!N.notes) return how();
    var q = F.ui.choose('Versión ' + N.found + ' disponible', [{ n: 'Cómo instalarla', act: how }, { n: 'Más tarde' }], N.notes).el.firstChild;
    var p = q.querySelector('p'); p.textContent = ''; N.notes.split('\n').forEach(function (l) { var b = document.createElement(l && l.charAt(0) !== '•' ? 'b' : 'span'); b.textContent = l + '\n'; p.appendChild(b); });
    q.classList.add('read', 'news'); q.style.top = (1080 - q.offsetHeight) / 2 + 'px';
  };
  N.check = function () {
    asked = Date.now();
    return new Promise(function (ok, ko) {
      var x = new XMLHttpRequest(); x.open('GET', N.url, true); x.timeout = 20000;
      x.onload = function () {
        try {
          if (x.status !== 200) throw new Error('HTTP ' + x.status);
          var ver = function (y) { return String(y.tag_name || '').replace(/^v/, ''); };
          // Solo las que traigan un .wgt: cada publicación lleva las apps que cambian. Las novedades son las de todas las que se han saltado.
          var next = JSON.parse(x.responseText).filter(function (y) { return !y.draft && !y.prerelease && N.newer(ver(y), F.VERSION) && (y.assets || []).some(function (a) { return /\.wgt$/.test(a.name); }); });
          next.sort(function (a, b) { return N.newer(ver(a), ver(b)) ? -1 : N.newer(ver(b), ver(a)) ? 1 : 0; });
          N.at = Date.now(); N.found = next.length ? ver(next[0]) : ''; N.notes = N.join(next.map(function (y) { return N.text(y.body); })); ok(N.found);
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
    F.store.set({ upSeen: due }); due = ''; N.show();
  }
})(window.F);
