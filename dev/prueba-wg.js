/* Prueba del WireGuard de la TV (app/service/wg.js): cifrado contra Node y, con un servidor de verdad, la conexión entera.
   node dev/prueba-wg.js [client.conf]     El servidor: android/tunel/construir.sh prueba && android/tunel/build/servidor -dir <carpeta con test.ts> */
'use strict';
var fs = require('fs'), path = require('path'), crypto = require('crypto'), http = require('http'), n = 0;
var WG = new Function('require', 'Buffer', fs.readFileSync(path.join(__dirname, '../app/service/wg.js'), 'utf8') + '\nreturn WG;')(require, Buffer), t = WG.test;
function hex(s) { return Buffer.from ? Buffer.from(s, 'hex') : new Buffer(s, 'hex'); }
function is(que, a, b) { a = String(a); b = String(b); n++; if (a !== b) { console.log('MAL  ' + que + '\n  sale   ' + a.slice(0, 200) + '\n  espera ' + b.slice(0, 200)); process.exit(1); } }
/* Valor sacado de OpenSSL; con un Node moderno, además, cien claves al azar */
is('X25519', t.x25519(hex('77076d0a7318a57d3c16c17251b26645df4c2f92ebc0992ac177fba51db92c2a'), hex('de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f')).toString('hex'), 'ec555394277877e3ef665c2af39d396d8572f112cc8ce2af0972cb6a3989406d');
if (crypto.diffieHellman) for (var q = 0; q < 100; q++) (function (a, b) {
  var B = t.x25519(b, hex('09' + new Array(32).join('00')));
  is('X25519 al azar', t.x25519(a, B).toString('hex'), crypto.diffieHellman({ privateKey: crypto.createPrivateKey({ key: Buffer.concat([hex('302e020100300506032b656e04220420'), a]), format: 'der', type: 'pkcs8' }), publicKey: crypto.createPublicKey({ key: Buffer.concat([hex('302a300506032b656e032100'), B]), format: 'der', type: 'spki' }) }).toString('hex'));
})(crypto.randomBytes(32), crypto.randomBytes(32));
if (crypto.getHashes().indexOf('blake2s256') >= 0) for (q = 0; q < 300; q++) is('BLAKE2s al azar', t.blake([hex(new Array(q + 1).join('a7'))], 32).toString('hex'), crypto.createHash('blake2s256').update(hex(new Array(q + 1).join('a7'))).digest('hex'));
is('BLAKE2s', t.blake([hex('616263')], 32).toString('hex'), '508c5e8c327c14e2e1a72ba34eeb452f37458b209ed63a294d999b4c86675982');
var k = hex('808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f'), i, l, m, b, c, ok;
if (crypto.getCiphers().indexOf('chacha20-poly1305') >= 0 && +process.versions.node.split('.')[0] > 11) for (i = 0; i < 1500; i++) {
  l = i < 200 ? i : Math.floor(Math.random() * 1500); m = crypto.randomBytes(l); k = crypto.randomBytes(32); var no = Buffer.alloc(12), ctr = i % 3 ? Math.floor(Math.random() * 1e15) : i, ad = i % 2 ? crypto.randomBytes(32) : null; no.writeUInt32LE(ctr % 4294967296, 4); no.writeUInt32LE(Math.floor(ctr / 4294967296), 8);
  if (i % 7 === 0) m.fill(255); c = crypto.createCipheriv('chacha20-poly1305', k, no, { authTagLength: 16 }); if (ad) c.setAAD(ad, { plaintextLength: l }); var want = Buffer.concat([c.update(m), c.final(), c.getAuthTag()]); b = Buffer.alloc(l + 16); m.copy(b); t.seal(t.words(k), ctr, b, 0, l, ad); is('cifrar ' + l, b.toString('hex'), want.toString('hex')); is('abrir ' + l, t.open(t.words(k), ctr, b, 0, l, ad), true); is('vuelta ' + l, b.slice(0, l).toString('hex'), m.toString('hex'));
  if (l) { want[0] ^= 1; is('manipulado', t.open(t.words(k), ctr, want, 0, l, ad), false); }
}
/* XChaCha: vector del borrador de la IETF */
is('XChaCha', t.xopen(hex('808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f'), hex('404142434445464748494a4b4c4d4e4f5051525354555657'), hex('bd6d179d3e83d43b9576579493c0e939572a1700252bfaccbed2902c21396cbb731c7f1b0b4aa6440bf3a82f4eda7e39ae64c6708c54c216cb96b72e1213b4522f8c9ba40db5d945b11b69b982c1bb9e3f3fac2bc369488f76b2383565d3fff921f9664c97637da9768812f615c68b13b52ec0875924c1c7987947deafd8780acf49'), hex('50515253c0c1c2c3c4c5c6c7')).toString().slice(0, 25), 'Ladies and Gentlemen of t');
is('lista HLS', t.rewrite('#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI="/k?a=1"\nseg1.ts\nhttps://b.c:8/x?y\n', 'http://a.b/l/i.m3u8', '/K/'), '#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI="http://127.0.0.1:0/K/http/a.b/k?a=1"\nhttp://127.0.0.1:0/K/http/a.b/l/seg1.ts\nhttp://127.0.0.1:0/K/https/b.c:8/x?y\n');
b = crypto.randomBytes(1436); k = t.words(crypto.randomBytes(32)); i = Date.now(); for (l = 0; l < 20000; l++) t.seal(k, l, b, 0, 1420); i = Date.now() - i; console.log('Node ' + process.version + ': cifrado bien, ' + n + ' comprobaciones, ' + Math.round(20000 * 1420 * 8 / i / 1000) + ' Mb/s');
if (!process.argv[2]) process.exit(0);
var conf = fs.readFileSync(process.argv[2], 'utf8'), g = function (x) { var r = new RegExp('^' + x + '\\s*=\\s*(.+)$', 'mi').exec(conf); return r ? r[1].trim() : ''; }, e = /^(.*):(\d+)$/.exec(g('Endpoint')), cfg = { key: g('PrivateKey'), addresses: g('Address').split(/\s*,\s*/), dns: g('DNS').split(/\s*,\s*/).filter(Boolean), mtu: 0, peers: [{ key: g('PublicKey'), shared: g('PresharedKey'), host: e[1], port: +e[2], allowed: g('AllowedIPs').split(/\s*,\s*/), alive: 25 }] };
/* PERDER=2: por el camino se pierde ese tanto por ciento, y otro tanto llega tarde */
var lose = +process.env.PERDER || 0; if (lose) (function () {
  var d = require('dgram'), a = d.createSocket('udp4'), b = d.createSocket('udp4'), who = null, host = cfg.peers[0].host, pt = cfg.peers[0].port; cfg.peers[0].host = '127.0.0.1'; cfg.peers[0].port = 51999;
  function go(f) { var r = Math.random() * 100; if (r < lose) return; setTimeout(f, r < lose * 2 ? 40 : 15); }
  a.bind(51999); a.on('message', function (m, r) { who = r; go(function () { b.send(m, 0, m.length, pt, host); }); }); b.on('message', function (m) { go(function () { if (who) a.send(m, 0, m.length, who.port, who.address); }); });
})();
WG.open(cfg, function (e, w) {
  if (e) throw e; var head = 'http://127.0.0.1:' + w.port + '/' + w.key + '/' + w.id + '/';
  function get(u, h, cb) { var t0 = Date.now(); http.get(Object.assign ? Object.assign(require('url').parse(head + u), { headers: h || {} }) : (function () { var o = require('url').parse(head + u); o.headers = h || {}; return o; })(), function (r) { var l = [], s = crypto.createHash('sha1'), z = 0; r.on('data', function (d) { z += d.length; s.update(d); if (z < 1e6) l.push(d); }); r.on('end', function () { cb(r, Buffer.concat(l).toString('utf8'), z, s.digest('hex'), Date.now() - t0); }); }).on('error', function (x) { console.log('MAL  ' + u + ': ' + x.message); process.exit(1); }); }
  module.exports = get; if (process.argv[3]) return require(path.resolve(process.argv[3]))(WG, w, get, is);
  get('d//http/tv.wg.test/playlist.m3u', null, function (r, txt) {
    is('estado', r.statusCode, 200); is('la lista no se toca', /\nhttp:\/\/tv\.wg\.test\/live\/test\.ts\n/.test(txt), true);
    get('p//http/tv.wg.test/movie/test.ts', null, function (r, x, z, s, ms) {
      is('película', s + ' ' + z, process.env.SHA || s + ' ' + z); console.log(Math.round(z / 1048576) + ' MB por el túnel a ' + Math.round(z * 8 / ms / 1000) + ' Mb/s');
      get('p//http/tv.wg.test/movie/test.ts', { Range: 'bytes=1000-1999' }, function (r, x, z) {
        is('un trozo', r.statusCode + ' ' + z, '206 1000');
        get('d//http/nadie.example/', null, function (r) {
          is('nombre desconocido', r.statusCode + decodeURIComponent(r.headers['x-wire'] || ''), '502No se encuentra el servidor de la lista');
          get('d//http/127.0.0.1:80/', null, function (r) { is('esta TV, no', r.statusCode, 502); console.log('Túnel bien', JSON.stringify(WG.state(w.id))); process.exit(0); });
        });
      });
    });
  });
});
