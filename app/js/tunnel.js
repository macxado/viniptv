/* VINIPTV · pantalla del WireGuard de una lista: cuál es, si está en uso y si funciona. Mismos textos que android/…/ui/Wire.kt.
   En una TV no hay archivos a mano: el .conf llega desde el móvil (pair.js) o desde la web de la cuenta. */
(function (F) {
  'use strict';
  var el = F.el, add = F.add, ui = F.ui, wire = F.wire;
  /* Pone, cambia o quita el de una lista. Lo que se esté viendo se corta: seguiría por la conexión de antes */
  wire.change = function (p, w) {
    var o = wire.of(p.id), was = o && o.on ? o.t : '', j = F.player.job; wire.put(p.id, w); if ((w && w.on ? w.t : '') === was) return;
    if (j && (j.sp || j.pl).id === p.id) F.player.stop();
  };
  F.screens.wire = function () {
    var s = {}, e = s.el = el('div', 'screen frm set wgs bg'), box = el('div', 'box'), fa = new ui.Focus(box, box), p, run = 0, say = null, st;
    add(e, el('h1', null, 'WireGuard'), box);
    function opt(t, v, small, act) { var o = el('div', 'opt f'); if (v) o.appendChild(el('span', 'v cut', v)); o.appendChild(document.createTextNode(t)); if (small) o.appendChild(el('small', null, small)); o.act = act; return o; }
    function btn(ic, t, act, cls) { var b = ui.btn(t, act, cls); b.insertBefore(ui.icon(ic), b.firstChild); return b; }
    function phone() { F.app.go('pair', { wire: true, pl: p, name: p.name, done: function (w) { wire.change(p, w); } }); }
    function state() { var w = wire.of(p.id); if (!st || !w) return; F.clear(st); st.className = 'wst' + (!w.on ? ' dim' : say ? say.ok ? ' ok' : ' bad' : ''); add(st, ui.icon(!w.on ? 'hide' : !say ? 'refresh' : say.ok ? 'check' : 'err'), el('span', null, !w.on ? 'Desactivado. La lista va por tu conexión de siempre.' : say ? say.t : 'Comprobando…')); }
    function test() {
      var me = ++run, w = wire.of(p.id); say = null; state(); if (!w || !w.on) return;
      wire.test(w, p).then(function (ms) { return { ok: true, t: 'Funciona. El servidor de la lista responde en ' + ms + ' ms.' }; }, function (x) { return { ok: false, t: x.message + '.' }; }).then(function (r) { if (me !== run) return; say = r; state(); });
    }
    function draw(keep) {
      var at = keep && fa.cur ? fa.all().indexOf(fa.cur) : 0, w = wire.of(p.id), all = wire.everywhere(p.id), c, a, sv, l; F.clear(box); fa.cur = null; st = null;
      add(box, el('div', 'note', 'Con WireGuard, todo lo de «' + p.name + '» va por tu VPN: canales, guía, logos y películas. Lo demás sigue por tu conexión de siempre.'));
      if (w) {
        c = el('div', 'plc'); sv = wire.server(w); st = el('div', 'wst'); add(c, el('h3', 'cut', w.n), sv ? el('div', 'dim cut', sv) : null, st); box.appendChild(c); state();
        box.appendChild(opt('Usar WireGuard en esta lista', w.on ? 'Sí' : 'No', 'Si el túnel falla, la lista no se abre por otra conexión.', function () { wire.change(p, { n: w.n, t: w.t, on: !w.on }); draw(true); test(); }));
        if (F.sync.on()) box.appendChild(opt('En todos mis dispositivos', all ? 'Sí' : 'No', all ? 'Guardado y cifrado en tu cuenta. Si dos dispositivos lo usan a la vez, se cortan: pon en cada uno su archivo.' : 'Ahora solo está en esta TV.', function () {
          if (!all) { wire.share(p.id, true); return draw(true); }
          ui.choose('¿Dejarlo solo aquí?', [{ n: 'Cancelar' }, { n: 'Dejarlo solo aquí', bad: true, act: function () { wire.share(p.id, false); draw(true); } }], 'Se quitará de tu cuenta y de tus demás dispositivos. En ellos, «' + p.name + '» irá por la conexión de siempre.');
        }));
        [].forEach.call(box.querySelectorAll('.opt'), function (n, i, q) { F.toggle(n, 'a', !i); F.toggle(n, 'z', i === q.length - 1); });
      }
      a = el('div', 'acts'); if (F.canPair()) a.appendChild(btn('phone', w ? 'Cambiar con el móvil' : 'Con el móvil', phone));
      if (w) { if (w.on) a.appendChild(btn('refresh', 'Probar', test)); a.appendChild(btn('trash', 'Quitar', function () { ui.choose('¿Quitar WireGuard de «' + p.name + '»?', [{ n: 'Cancelar' }, { n: 'Quitar', bad: true, act: function () { wire.change(p, null); draw(); } }], (all ? 'Se quitará de todos tus dispositivos. ' : '') + 'La lista irá por tu conexión de siempre. Para volver a ponerlo necesitarás el archivo.'); }, 'bad')); }
      box.appendChild(a); if (!w) box.appendChild(el('div', 'note', 'Es el archivo .conf que te da tu proveedor de VPN o tu propio servidor.' + (F.sync.on() ? ' También puedes ponerlo en viniptv.macxado.wtf, al editar la lista, y llega solo.' : '')));
      l = fa.all(); if (l.length) fa.set(l[F.clamp(at, 0, l.length - 1)]);
    }
    s.key = function (k) { if (k === 'back') return F.app.back(); fa.key(k); };
    s.enter = function (a) { if (a.id) p = F.store.playlist(a.id); if (!p || !F.store.playlist(p.id)) return F.app.go('settings'); draw(); test(); };
    s.leave = function () { run++; };
    F.on('sync', function () { if (F.app.screen === s && !ui.modal()) { p = F.store.playlist(p.id); if (!p) return F.app.go('settings'); draw(true); state(); } });
    return s;
  };
})(window.F);
