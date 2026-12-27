/* VINIPTV · servicio web de la TV (Node 4 en Tizen 3.0: solo ES5 y módulos del sistema).
   Sirve al móvil la página de configuración mientras la pantalla del QR está abierta.
   - /tv/…      solo desde la propia TV
   - /tv/youtube abre un vídeo en la aplicación de YouTube
   - /tv/wire/… los túneles WireGuard de las listas (wg.js, que empaquetar.py mete en este mismo archivo)
   - /<código>  solo con el código de un uso que muestra el QR */
'use strict';
var http = require('http'), crypto = require('crypto'), os = require('os');
var PORTS = [8741, 8742, 8743], DIAL = 8080, PAGE = '__PAGE__';
var server = null, port = 0, S = null, timer = null, heard = 0;
/*__WG__*/

function code() {
  var abc = 'abcdefghjkmnpqrstuvwxyz23456789', b = crypto.randomBytes(16), s = '', i;
  for (i = 0; i < b.length && s.length < 8; i++) if (b[i] < 248) s += abc.charAt(b[i] % 31);
  return s.length === 8 ? s : code();
}
function ips() {
  var n = os.networkInterfaces(), out = [];
  Object.keys(n).forEach(function (k) { n[k].forEach(function (a) { if (a.family === 'IPv4' && !a.internal) out.push(a.address); }); });
  return out.sort(function (a, b) { return (/^(192\.168|10)\./.test(b) ? 1 : 0) - (/^(192\.168|10)\./.test(a) ? 1 : 0); });
}
function send(res, status, body, type) {
  var b = new Buffer(typeof body === 'string' ? body : JSON.stringify(body), 'utf8');
  res.writeHead(status, { 'Content-Type': (type || 'application/json') + '; charset=utf-8', 'Content-Length': b.length, 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff', 'Referrer-Policy': 'no-referrer', 'X-Frame-Options': 'DENY', 'Connection': 'close' });
  res.end(b);
}
function body(req, res, cb) {
  var l = [], n = 0, over = false;
  req.on('data', function (d) { n += d.length; if (n > 65536) { if (!over) { over = true; send(res, 413, { error: 'Demasiados datos' }); } return; } l.push(d); });
  req.on('end', function () { if (over) return; var o; try { o = JSON.parse(Buffer.concat(l).toString('utf8') || '{}'); } catch (e) { return send(res, 400, { error: 'Datos no válidos' }); } cb(o && typeof o === 'object' ? o : {}); });
}
function local(req) {
  var a = String(req.socket.remoteAddress || '').replace(/^::ffff:/, ''), o = req.headers.origin;
  /* Una web abierta en el navegador de la TV lleva Origin http(s): se rechaza. */
  return (a === '127.0.0.1' || a === '::1') && (!o || o === 'null' || /^(file|app):/.test(o));
}
/* Mientras la app siga usando un túnel, el servicio no se apaga */
function wire(path, res, o) {
  heard = Date.now();
  if (path === 'open') return WG.open(o, function (e, r) { send(res, 200, e ? { msg: e.message } : r); });
  if (path === 'cut') { WG.cut(); return send(res, 200, {}); }
  if (path === 'check') return WG.check(String(o.id), String(o.host), +o.port, function (e, ms) { send(res, 200, e ? { ok: false, msg: e.wire ? e.message : '' } : { ok: true, ms: ms }); });
  if (path === 'ping') { WG.keep(Array.isArray(o.ids) ? o.ids : []); var s = o.why && WG.state(o.why), v = o.see && WG.state(o.see); if (s) WG.calm(o.why); return send(res, 200, { ids: WG.ids(), why: s ? s.err : '', see: v ? { up: v.up, rx: v.rx, tx: v.tx, err: v.err } : null }); }
  send(res, 404, {});
}
var TXT = ['type', 'id', 'name', 'server', 'user', 'pass', 'url', 'epgUrl', 'ua', 'fmt', 'alt'];
function clean(o) { var r = {}; TXT.forEach(function (k) { if (typeof o[k] === 'string') r[k] = o[k].replace(/[\x00-\x1f\x7f]/g, ' ').trim().slice(0, 2000); });
  /* El archivo de WireGuard lleva varias líneas */
  if (typeof o.wg === 'string' && o.wg.trim()) r.wg = o.wg.replace(/[\x00-\x08\x0b-\x1f\x7f]/g, '').trim().slice(0, 8000); if (typeof o.wgName === 'string') r.wgName = o.wgName.replace(/[\x00-\x1f\x7f]/g, ' ').slice(0, 80); return r; }

/* YouTube atiende en el puerto 8080 de la TV (DIAL) y solo a quien no se presenta como una página de la propia TV: por eso va desde aquí, sin Origin. */
function youtube(id, res) {
  var at = ['127.0.0.1'].concat(ips().slice(0, 2)), why = [], b = new Buffer('v=' + id, 'utf8'); heard = Date.now();
  if (!/^[\w-]{6,20}$/.test(id)) return send(res, 200, { ok: false, msg: 'vídeo no válido' });
  (function next() {
    var h = at.shift(), over = false, q; if (!h) return send(res, 200, { ok: false, msg: why.join(', ') });
    function end(r) { if (over) return; over = true; if (r === 200 || r === 201) return send(res, 200, { ok: true }); why.push(String(r)); next(); }
    q = http.request({ host: h, port: DIAL, path: '/ws/apps/YouTube', method: 'POST', headers: { 'Content-Type': 'text/plain; charset=utf-8', 'Content-Length': b.length } }, function (r) { r.resume(); end(r.statusCode); });
    q.on('error', function (e) { end(e.code || 'sin conexión'); }); q.setTimeout(2500, function () { end('sin respuesta'); q.abort(); }); q.end(b);
  })();
}

function tv(path, req, res) {
  if (!local(req)) return send(res, 403, { error: 'Solo desde la TV' });
  if (req.headers.origin) res.setHeader('Access-Control-Allow-Origin', req.headers.origin);
  if (path === '/tv/hello') return send(res, 200, { faro: 1 });
  if (path === '/tv/open') return body(req, res, function (o) {
    S = { code: code(), info: { lists: o.lists || [], uas: o.uas || [], ua: o.ua || '', wire: !!o.wire, only: !!o.only }, seen: false, queue: [], state: 'idle', msg: '', n: 0, bad: 0, at: Date.now(), poll: Date.now() };
    send(res, 200, { code: S.code, port: port, ips: ips() });
  });
  if (path.indexOf('/tv/wire/') === 0 && req.method === 'POST') return body(req, res, function (o) { wire(path.slice(9), res, o); });
  if (path === '/tv/youtube' && req.method === 'POST') return body(req, res, function (o) { youtube(String(o.v || ''), res); });
  if (!S) return send(res, 410, { error: 'Sesión cerrada' });
  S.poll = Date.now();
  if (path === '/tv/poll') return send(res, 200, { seen: S.seen, item: S.queue.shift() || null });
  if (path === '/tv/result') return body(req, res, function (o) { S.state = o.ok ? 'ok' : o.ok === false ? 'error' : 'busy'; S.msg = String(o.msg || ''); if (o.lists) S.info.lists = o.lists; send(res, 200, {}); });
  if (path === '/tv/close') { send(res, 200, {}); return setTimeout(rest, 1500); }
  send(res, 404, {});
}

function handle(req, res) {
  var path = req.url.split('?')[0], m;
  if (path.indexOf('/tv/') === 0) return tv(path, req, res);
  m = /^\/([a-z2-9]{8})(\/[a-z]+)?$/.exec(path);
  if (!S || !m || m[1] !== S.code) {
    if (S && m && ++S.bad > 20) rest();
    return send(res, 403, '<!doctype html><meta name="viewport" content="width=device-width"><title>VINIPTV</title><body style="font:18px/1.5 -apple-system,system-ui,sans-serif;background:#000;color:#fff;padding:3em 1.5em"><h1 style="font-size:26px">El código ha caducado</h1><p>Abre en la TV «Configurar con el móvil» y escanea el QR que aparece.</p>', 'text/html');
  }
  var a = m[2] || '';
  if (!a && req.method === 'GET') { S.seen = true; return send(res, 200, PAGE, 'text/html'); }
  if (a === '/info') return send(res, 200, S.info);
  if (a === '/state') return send(res, 200, { n: S.n, state: S.state, msg: S.msg });
  if (a === '/send' && req.method === 'POST') {
    if (!/^application\/json/.test(req.headers['content-type'] || '')) return send(res, 415, { error: 'Formato no válido' });
    return body(req, res, function (o) {
      if (!S) return send(res, 410, { error: 'La sesión se ha cerrado en la TV' });
      if (S.state === 'busy' || S.queue.length) return send(res, 409, { error: 'Hay un envío en curso' });
      S.queue.push(clean(o)); S.n++; S.state = 'busy'; S.msg = ''; S.at = Date.now(); send(res, 200, { n: S.n });
    });
  }
  send(res, 404, {});
}

function start() {
  if (server) return;
  var i = 0, s = server = http.createServer(function (q, r) { try { handle(q, r); } catch (e) { try { send(r, 500, { error: 'Error del servicio' }); } catch (x) {} } });
  s.on('error', function () { if (!port && ++i < PORTS.length) s.listen(PORTS[i], '0.0.0.0'); else if (server === s) { server = null; port = 0; } });
  s.on('listening', function () { port = s.address().port; });
  s.listen(PORTS[0], '0.0.0.0');
  var born = Date.now();
  /* Se apaga solo si la TV deja de preguntar o tras 15 minutos sin uso. */
  clearInterval(timer);
  timer = setInterval(function () { var n = Date.now(); if (WG.any()) { if (n - heard > 75000) WG.stop(); else WG.rest(); } if (S ? n - S.poll > 30000 || n - S.at > 9e5 : n - Math.max(born, heard) > 30000) rest(); }, 5000);
}
/* Se acaba la configuración desde el móvil. Con algún túnel en uso, el servicio sigue */
function rest() { S = null; if (!WG.any()) stop(); }
function stop() {
  WG.stop();   clearInterval(timer); S = null; port = 0;
  var s = server; server = null;
  if (s) try { s.close(); } catch (e) {}
  if (typeof tizen !== 'undefined') setTimeout(function () { if (!server) try { tizen.application.getCurrentApplication().exit(); } catch (e) {} }, 500);
}
module.exports.onStart = start;
module.exports.onRequest = start;
module.exports.onStop = module.exports.onExit = function () { S = null; clearInterval(timer); WG.stop(); if (server) try { server.close(); } catch (e) {} server = null; };
