/* VINIPTV · WireGuard dentro de la propia app: la TV no deja instalar una VPN, así que el túnel vive en este servicio.
   Todo en JavaScript, sin piezas aparte: cifrado, WireGuard, y encima un TCP/IP mínimo, solo de salida y con IPv4.
   La lista se pide a un servidor en 127.0.0.1 que saca cada petición por el túnel. Si el túnel falla, falla la petición: nunca sale por la conexión normal.
   Node 4 en Tizen 3.0: solo ES5 y módulos del sistema. Se prueba con «node dev/prueba-wg.js» contra un servidor WireGuard de verdad. */
var WG = (function () {
  var crypto = require('crypto'), dgram = require('dgram'), dns = require('dns'), http = require('http'), stream = require('stream'), tls = require('tls'), url = require('url'), util = require('util'), zlib = require('zlib');
  function alloc(n) { return Buffer.alloc ? Buffer.alloc(n) : new Buffer(n).fill(0); }
  function raw(n) { return Buffer.allocUnsafe ? Buffer.allocUnsafe(n) : new Buffer(n); }
  function from(s, e) { return Buffer.from && Buffer.from !== Uint8Array.from ? Buffer.from(s, e) : new Buffer(s, e); }
  function r32(b, i) { return (b[i] | b[i + 1] << 8 | b[i + 2] << 16 | b[i + 3] << 24) >>> 0; }
  function w32(b, i, v) { b[i] = v; b[i + 1] = v >>> 8; b[i + 2] = v >>> 16; b[i + 3] = v >>> 24; }
  function same(a, i, b, j, n) { var x = 0, k; for (k = 0; k < n; k++) x |= a[i + k] ^ b[j + k]; return x === 0; }

  /* ---- X25519 (de TweetNaCl, dominio público) ---- */
  function gf() { return new Float64Array(16); }
  var K121665 = gf(); K121665[0] = 0xdb41; K121665[1] = 1;
  function car(o) { var i, v, c = 1; for (i = 0; i < 16; i++) { v = o[i] + c + 65535; c = Math.floor(v / 65536); o[i] = v - c * 65536; } o[0] += c - 1 + 37 * (c - 1); }
  function sel(p, q, b) { var t, c = ~(b - 1), i; for (i = 0; i < 16; i++) { t = c & (p[i] ^ q[i]); p[i] ^= t; q[i] ^= t; } }
  function A(o, a, b) { for (var i = 0; i < 16; i++) o[i] = a[i] + b[i]; }
  function Z(o, a, b) { for (var i = 0; i < 16; i++) o[i] = a[i] - b[i]; }
  function M(o, a, b) { var t = new Float64Array(31), i, j; for (i = 0; i < 16; i++) for (j = 0; j < 16; j++) t[i + j] += a[i] * b[j]; for (i = 0; i < 15; i++) t[i] += 38 * t[i + 16]; for (i = 0; i < 16; i++) o[i] = t[i]; car(o); car(o); }
  function x25519(n, p) {
    var z = new Uint8Array(32), x = gf(), a = gf(), b = gf(), c = gf(), d = gf(), e = gf(), f = gf(), i, j, r, q = raw(32), m = gf(), w;
    for (i = 0; i < 32; i++) z[i] = n[i]; z[31] = z[31] & 127 | 64; z[0] &= 248;
    for (i = 0; i < 16; i++) { x[i] = p[2 * i] + (p[2 * i + 1] << 8); } x[15] &= 0x7fff; for (i = 0; i < 16; i++) b[i] = x[i]; a[0] = d[0] = 1;
    for (i = 254; i >= 0; i--) {
      r = z[i >>> 3] >>> (i & 7) & 1; sel(a, b, r); sel(c, d, r); A(e, a, c); Z(a, a, c); A(c, b, d); Z(b, b, d); M(d, e, e); M(f, a, a); M(a, c, a); M(c, b, e); A(e, a, c); Z(a, a, c); M(b, a, a); Z(c, d, f);
      M(a, c, K121665); A(a, a, d); M(c, c, a); M(a, d, f); M(d, b, x); M(b, e, e); sel(a, b, r); sel(c, d, r);
    }
    for (i = 0; i < 16; i++) e[i] = c[i]; for (i = 253; i >= 0; i--) { M(e, e, e); if (i !== 2 && i !== 4) M(e, e, c); } M(a, a, e);
    car(a); car(a); car(a);
    for (j = 0; j < 2; j++) { m[0] = a[0] - 0xffed; for (i = 1; i < 15; i++) { m[i] = a[i] - 0xffff - (m[i - 1] >> 16 & 1); m[i - 1] &= 0xffff; } m[15] = a[15] - 0x7fff - (m[14] >> 16 & 1); w = m[15] >> 16 & 1; m[14] &= 0xffff; sel(a, m, 1 - w); }
    for (i = 0; i < 16; i++) { q[2 * i] = a[i] & 0xff; q[2 * i + 1] = a[i] >> 8; } return q;
  }
  var BASE = alloc(32); BASE[0] = 9;

  /* ---- BLAKE2s (RFC 7693) ---- */
  var IV = new Uint32Array([0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19]);
  var SG = [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3, 11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4, 7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8, 9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13,
    2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9, 12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11, 13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10, 6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5, 10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0];
  function blake(parts, n, key) {
    var h = new Uint32Array(IV), v = new Uint32Array(16), m = new Uint32Array(16), all = Buffer.concat(parts), kn = key ? key.length : 0, pad, o = raw(n), t = 0, i, last;
    if (kn) { pad = alloc(64); for (i = 0; i < kn; i++) pad[i] = key[i]; all = Buffer.concat([pad, all]); }
    h[0] ^= 0x01010000 ^ kn << 8 ^ n;
    function g(a, b, c, d, x, y) { v[a] = v[a] + v[b] + x; i = v[d] ^ v[a]; v[d] = i >>> 16 | i << 16; v[c] = v[c] + v[d]; i = v[b] ^ v[c]; v[b] = i >>> 12 | i << 20; v[a] = v[a] + v[b] + y; i = v[d] ^ v[a]; v[d] = i >>> 8 | i << 24; v[c] = v[c] + v[d]; i = v[b] ^ v[c]; v[b] = i >>> 7 | i << 25; }
    do {
      last = t + 64 >= all.length; var b = all.slice(t, t + 64), r, s, k; if (b.length < 64) { pad = alloc(64); b.copy(pad); b = pad; } t = last ? all.length : t + 64;
      for (k = 0; k < 16; k++) m[k] = r32(b, k * 4); for (k = 0; k < 8; k++) { v[k] = h[k]; v[k + 8] = IV[k]; } v[12] ^= t; if (last) v[14] = ~v[14];
      for (r = 0; r < 10; r++) { s = r * 16; g(0, 4, 8, 12, m[SG[s]], m[SG[s + 1]]); g(1, 5, 9, 13, m[SG[s + 2]], m[SG[s + 3]]); g(2, 6, 10, 14, m[SG[s + 4]], m[SG[s + 5]]); g(3, 7, 11, 15, m[SG[s + 6]], m[SG[s + 7]]); g(0, 5, 10, 15, m[SG[s + 8]], m[SG[s + 9]]); g(1, 6, 11, 12, m[SG[s + 10]], m[SG[s + 11]]); g(2, 7, 8, 13, m[SG[s + 12]], m[SG[s + 13]]); g(3, 4, 9, 14, m[SG[s + 14]], m[SG[s + 15]]); }
      for (k = 0; k < 8; k++) h[k] ^= v[k] ^ v[k + 8];
    } while (!last);
    for (i = 0; i < n; i++) o[i] = h[i >> 2] >>> (i % 4 * 8); return o;
  }
  function hash() { return blake([].slice.call(arguments), 32); }
  function hmac(key, data) { var a = alloc(64), b = alloc(64), i; for (i = 0; i < 64; i++) { a[i] = (key[i] || 0) ^ 0x36; b[i] = (key[i] || 0) ^ 0x5c; } return hash(b, hash(a, data)); }
  function kdf(n, key, data) { var t = hmac(key, data), o = [], p = alloc(0), i; for (i = 1; i <= n; i++) { p = hmac(t, Buffer.concat([p, from([i])])); o.push(p); } return o; }

  /* ---- ChaCha20-Poly1305 (RFC 8439) ---- */
  var ks = new Uint32Array(16);
  function core(k, c, n0, n1, n2, add) {
    var a0 = 0x61707865, a1 = 0x3320646e, a2 = 0x79622d32, a3 = 0x6b206574, b0 = k[0] | 0, b1 = k[1] | 0, b2 = k[2] | 0, b3 = k[3] | 0, c0 = k[4] | 0, c1 = k[5] | 0, c2 = k[6] | 0, c3 = k[7] | 0, d0 = c | 0, d1 = n0 | 0, d2 = n1 | 0, d3 = n2 | 0, i;
    for (i = 0; i < 10; i++) {
      a0 = a0 + b0 | 0; d0 ^= a0; d0 = d0 << 16 | d0 >>> 16; c0 = c0 + d0 | 0; b0 ^= c0; b0 = b0 << 12 | b0 >>> 20; a0 = a0 + b0 | 0; d0 ^= a0; d0 = d0 << 8 | d0 >>> 24; c0 = c0 + d0 | 0; b0 ^= c0; b0 = b0 << 7 | b0 >>> 25;
      a1 = a1 + b1 | 0; d1 ^= a1; d1 = d1 << 16 | d1 >>> 16; c1 = c1 + d1 | 0; b1 ^= c1; b1 = b1 << 12 | b1 >>> 20; a1 = a1 + b1 | 0; d1 ^= a1; d1 = d1 << 8 | d1 >>> 24; c1 = c1 + d1 | 0; b1 ^= c1; b1 = b1 << 7 | b1 >>> 25;
      a2 = a2 + b2 | 0; d2 ^= a2; d2 = d2 << 16 | d2 >>> 16; c2 = c2 + d2 | 0; b2 ^= c2; b2 = b2 << 12 | b2 >>> 20; a2 = a2 + b2 | 0; d2 ^= a2; d2 = d2 << 8 | d2 >>> 24; c2 = c2 + d2 | 0; b2 ^= c2; b2 = b2 << 7 | b2 >>> 25;
      a3 = a3 + b3 | 0; d3 ^= a3; d3 = d3 << 16 | d3 >>> 16; c3 = c3 + d3 | 0; b3 ^= c3; b3 = b3 << 12 | b3 >>> 20; a3 = a3 + b3 | 0; d3 ^= a3; d3 = d3 << 8 | d3 >>> 24; c3 = c3 + d3 | 0; b3 ^= c3; b3 = b3 << 7 | b3 >>> 25;
      a0 = a0 + b1 | 0; d3 ^= a0; d3 = d3 << 16 | d3 >>> 16; c2 = c2 + d3 | 0; b1 ^= c2; b1 = b1 << 12 | b1 >>> 20; a0 = a0 + b1 | 0; d3 ^= a0; d3 = d3 << 8 | d3 >>> 24; c2 = c2 + d3 | 0; b1 ^= c2; b1 = b1 << 7 | b1 >>> 25;
      a1 = a1 + b2 | 0; d0 ^= a1; d0 = d0 << 16 | d0 >>> 16; c3 = c3 + d0 | 0; b2 ^= c3; b2 = b2 << 12 | b2 >>> 20; a1 = a1 + b2 | 0; d0 ^= a1; d0 = d0 << 8 | d0 >>> 24; c3 = c3 + d0 | 0; b2 ^= c3; b2 = b2 << 7 | b2 >>> 25;
      a2 = a2 + b3 | 0; d1 ^= a2; d1 = d1 << 16 | d1 >>> 16; c0 = c0 + d1 | 0; b3 ^= c0; b3 = b3 << 12 | b3 >>> 20; a2 = a2 + b3 | 0; d1 ^= a2; d1 = d1 << 8 | d1 >>> 24; c0 = c0 + d1 | 0; b3 ^= c0; b3 = b3 << 7 | b3 >>> 25;
      a3 = a3 + b0 | 0; d2 ^= a3; d2 = d2 << 16 | d2 >>> 16; c1 = c1 + d2 | 0; b0 ^= c1; b0 = b0 << 12 | b0 >>> 20; a3 = a3 + b0 | 0; d2 ^= a3; d2 = d2 << 8 | d2 >>> 24; c1 = c1 + d2 | 0; b0 ^= c1; b0 = b0 << 7 | b0 >>> 25;
    }
    if (add) { a0 += 0x61707865; a1 += 0x3320646e; a2 += 0x79622d32; a3 += 0x6b206574; b0 += k[0]; b1 += k[1]; b2 += k[2]; b3 += k[3]; c0 += k[4]; c1 += k[5]; c2 += k[6]; c3 += k[7]; d0 += c; d1 += n0; d2 += n1; d3 += n2; }
    ks[0] = a0; ks[1] = a1; ks[2] = a2; ks[3] = a3; ks[4] = b0; ks[5] = b1; ks[6] = b2; ks[7] = b3; ks[8] = c0; ks[9] = c1; ks[10] = c2; ks[11] = c3; ks[12] = d0; ks[13] = d1; ks[14] = d2; ks[15] = d3;
  }
  function words(b) { var o = new Uint32Array(8), i; for (i = 0; i < 8; i++) o[i] = r32(b, i * 4); return o; }
  /* Sobre el mismo búfer */
  function xor(b, at, n, k, n0, n1, n2) {
    var c = 1, i, w, e = at + n; for (; at + 64 <= e; at += 64) { core(k, c++, n0, n1, n2, true); for (i = 0; i < 16; i++) { w = ks[i]; var p = at + i * 4; b[p] ^= w; b[p + 1] ^= w >>> 8; b[p + 2] ^= w >>> 16; b[p + 3] ^= w >>> 24; } }
    if (at < e) { core(k, c, n0, n1, n2, true); for (i = 0; at < e; at++, i++) b[at] ^= ks[i >> 2] >>> (i & 3) * 8; }
  }
  /* Poly1305 con seis partes de 22 bits: los productos caben de sobra en un número de JavaScript */
  var tag = new Uint8Array(16), rest = new Uint8Array(16);
  function poly(b, at, n, ad) {        /* la clave está en ks */
    var k0 = ks[0], k1 = ks[1] & 0x0ffffffc, k2 = ks[2] & 0x0ffffffc, k3 = ks[3] & 0x0ffffffc, W = 4194304, V = 0x3fffff; k0 &= 0x0fffffff;
    var r0 = k0 & V, r1 = (k0 >>> 22 | k1 << 10) & V, r2 = (k1 >>> 12 | k2 << 20) & V, r3 = k2 >>> 2 & V, r4 = (k2 >>> 24 | k3 << 8) & V, r5 = k3 >>> 14, s1 = r1 * 20, s2 = r2 * 20, s3 = r3 * 20, s4 = r4 * 20, s5 = r5 * 20;
    var h0 = 0, h1 = 0, h2 = 0, h3 = 0, h4 = 0, h5 = 0, d0, d1, d2, d3, d4, d5, c, i, m;
    function eat(b, p, e) {
      var w0, w1, w2, w3; for (; p < e; p += 16) {
        w0 = b[p] | b[p + 1] << 8 | b[p + 2] << 16 | b[p + 3] << 24; w1 = b[p + 4] | b[p + 5] << 8 | b[p + 6] << 16 | b[p + 7] << 24; w2 = b[p + 8] | b[p + 9] << 8 | b[p + 10] << 16 | b[p + 11] << 24; w3 = b[p + 12] | b[p + 13] << 8 | b[p + 14] << 16 | b[p + 15] << 24;
        h0 += w0 & V; h1 += (w0 >>> 22 | w1 << 10) & V; h2 += (w1 >>> 12 | w2 << 20) & V; h3 += w2 >>> 2 & V; h4 += (w2 >>> 24 | w3 << 8) & V; h5 += w3 >>> 14 | 0x40000;
        d0 = h0 * r0 + h1 * s5 + h2 * s4 + h3 * s3 + h4 * s2 + h5 * s1; d1 = h0 * r1 + h1 * r0 + h2 * s5 + h3 * s4 + h4 * s3 + h5 * s2; d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s5 + h4 * s4 + h5 * s3;
        d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s5 + h5 * s4; d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0 + h5 * s5; d5 = h0 * r5 + h1 * r4 + h2 * r3 + h3 * r2 + h4 * r1 + h5 * r0;
        c = d0 / W | 0; h0 = d0 - c * W; d1 += c; c = d1 / W | 0; h1 = d1 - c * W; d2 += c; c = d2 / W | 0; h2 = d2 - c * W; d3 += c; c = d3 / W | 0; h3 = d3 - c * W; d4 += c; c = d4 / W | 0; h4 = d4 - c * W; d5 += c; c = d5 / W | 0; h5 = d5 - c * W; h0 += c * 20; if (h0 >= W) { c = h0 / W | 0; h0 -= c * W; h1 += c; }
      }
    }
    if (ad) { eat(ad, 0, ad.length); }
    m = n & ~15; eat(b, at, at + m); if (m < n) { for (i = 0; i < 16; i++) rest[i] = m + i < n ? b[at + m + i] : 0; eat(rest, 0, 16); }
    for (i = 0; i < 16; i++) rest[i] = 0; w32(rest, 0, ad ? ad.length : 0); w32(rest, 8, n); eat(rest, 0, 16);
    function carry() { c = h0 >>> 22; h0 &= V; h1 += c; c = h1 >>> 22; h1 &= V; h2 += c; c = h2 >>> 22; h2 &= V; h3 += c; c = h3 >>> 22; h3 &= V; h4 += c; c = h4 >>> 22; h4 &= V; h5 += c; }
    carry(); for (i = 0; i < 2; i++) { c = h5 >>> 20; h5 &= 0xfffff; h0 += c * 5; carry(); }
    var g = [h0, h1, h2, h3, h4, h5]; h0 += 5; carry(); if (h5 >>> 20) h5 &= 0xfffff; else { h0 = g[0]; h1 = g[1]; h2 = g[2]; h3 = g[3]; h4 = g[4]; h5 = g[5]; }
    var o = [h0 | h1 << 22, h1 >>> 10 | h2 << 12, h2 >>> 20 | h3 << 2 | h4 << 24, h4 >>> 8 | h5 << 14]; c = 0; for (i = 0; i < 4; i++) { c += (o[i] >>> 0) + ks[4 + i]; w32(tag, i * 4, c >>> 0); c = c > 4294967295 ? 1 : 0; }
  }
  /* Cifra n bytes en su sitio y pone la firma detrás. ctr: el número del paquete */
  function seal(k, ctr, b, at, n, ad) { var lo = ctr >>> 0, hi = ctr / 4294967296 >>> 0; xor(b, at, n, k, 0, lo, hi); core(k, 0, 0, lo, hi, true); poly(b, at, n, ad); for (var i = 0; i < 16; i++) b[at + n + i] = tag[i]; }
  function open(k, ctr, b, at, n, ad) { var lo = ctr >>> 0, hi = ctr / 4294967296 >>> 0; if (n < 0) return false; core(k, 0, 0, lo, hi, true); poly(b, at, n, ad); if (!same(tag, 0, b, at + n, 16)) return false; xor(b, at, n, k, 0, lo, hi); return true; }
  /* Respuesta «galleta» de un servidor cargado: XChaCha20-Poly1305 */
  function xopen(key, nonce, b, ad) { var k = words(key), h = new Uint32Array(8), i, o = from(b), n = o.length - 16; core(k, r32(nonce, 0), r32(nonce, 4), r32(nonce, 8), r32(nonce, 12), false); for (i = 0; i < 4; i++) { h[i] = ks[i]; h[i + 4] = ks[i + 12]; } var a = r32(nonce, 16), c = r32(nonce, 20); core(h, 0, 0, a, c, true); poly(o, 0, n, ad); if (!same(tag, 0, o, n, 16)) return null; xor(o, 0, n, h, 0, a, c); return o.slice(0, n); }

  /* ---- Direcciones ---- */
  function ip4(s) { var m = /^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/.exec(s), i, v = 0; if (!m) return -1; for (i = 1; i < 5; i++) { if (+m[i] > 255) return -1; v = v * 256 + +m[i]; } return v; }
  function dot(v) { return [v >>> 24, v >>> 16 & 255, v >>> 8 & 255, v & 255].join('.'); }
  function net(s) { var p = String(s).split('/'), a = ip4(p[0].trim()), n = p[1] === undefined ? 32 : +p[1]; return a < 0 || !(n >= 0 && n <= 32) ? null : { a: a, n: n }; }
  function within(c, a) { return c.n === 0 || (c.a ^ a) >>> 32 - c.n === 0; }
  function fail(m) { var e = new Error(m); e.wire = true; return e; }
  var SAY = { file: 'WireGuard no admite este archivo', six: 'Este WireGuard solo tiene direcciones IPv6, y en la TV hace falta una IPv4', find: 'No se encuentra el servidor de WireGuard. Comprueba la conexión', mute: 'El servidor de WireGuard no responde', name: 'No se encuentra el servidor de la lista', far: 'WireGuard funciona, pero no llega al servidor de la lista' };

  /* ---- WireGuard ---- */
  var CK0 = hash(from('Noise_IKpsk2_25519_ChaChaPoly_BLAKE2s')), H0 = hash(CK0, from('WireGuard v1 zx2c4 Jason@zx2c4.com')), NONE = alloc(0);
  function dh(a, b) { return x25519(a, b); }
  function seal0(k, data, ad) { var b = raw(data.length + 16); data.copy(b); seal(words(k), 0, b, 0, data.length, ad); return b; }
  function open0(k, data, ad) { var b = from(data); return open(words(k), 0, b, 0, b.length - 16, ad) ? b.slice(0, b.length - 16) : null; }
  var lastTai = 0;
  function tai() { var t = Math.max(Date.now(), lastTai + 1), b = alloc(12), s = Math.floor(t / 1000) + 10; lastTai = t; b[0] = 0x40; b.writeUInt32BE(Math.floor(s / 4294967296), 0); b[0] = 0x40; b.writeUInt32BE(s >>> 0, 4); b.writeUInt32BE(t % 1000 * 1e6, 8); return b; }

  function Peer(t, c) { this.t = t; this.pub = from(c.key, 'base64'); this.psk = c.shared ? from(c.shared, 'base64') : alloc(32); this.host = c.host; this.port = c.port; this.alive = c.alive * 1000; this.nets = c.allowed.map(net).filter(Boolean); this.ip = ''; this.keys = []; this.hs = null; this.wait = []; this.sent = 0; this.got = 0; this.cookie = null; this.need = 0; this.ss = dh(t.key, this.pub); this.mac1 = hash(from('mac1----'), this.pub); this.ck = hash(from('cookie--'), this.pub); }
  Peer.prototype.live = function () { var k = this.keys[0]; return k && Date.now() - k.at < 175e3 && k.n < 1e15 ? k : null; };
  /* cb(error): hay sesión con el servidor */
  Peer.prototype.ready = function (cb) { if (this.live()) return cb(null); this.wait.push(cb); if (!this.hs) this.shake(); };
  Peer.prototype.done = function (e) { var l = this.wait; this.wait = []; l.forEach(function (f) { f(e); }); };
  Peer.prototype.shake = function () {
    var p = this, t = p.t; if (t.dead) return p.done(fail(SAY.mute)); if (!p.hs) p.hs = { n: 0, t0: Date.now() };
    if (Date.now() - p.hs.t0 > 14e3) { p.hs = null; p.ip = ''; t.err = SAY.mute; return p.done(fail(SAY.mute)); }
    clearTimeout(p.hs.w); p.hs.w = setTimeout(function () { p.shake(); }, 2500 + Math.random() * 300);
    if (p.ip) return p.first(); if (ip4(p.host) >= 0) { p.ip = p.host; return p.first(); }
    /* Solo el nombre del servidor de WireGuard se busca por la conexión normal */
    dns.lookup(p.host, { family: 4 }, function (e, a) { if (!p.hs || p.ip) return; if (e) { if (Date.now() - p.hs.t0 < 6e3) return; clearTimeout(p.hs.w); p.hs = null; t.err = SAY.find; return p.done(fail(SAY.find)); } p.ip = a; p.first(); });
  };
  Peer.prototype.first = function () {
    var p = this, t = p.t, h = p.hs, e = crypto.randomBytes(32), E = x25519(e, BASE), H, C, k, m = alloc(148), s; if (h.i !== undefined) delete t.ix[h.i]; do h.i = crypto.randomBytes(4).readUInt32LE(0); while (t.ix[h.i]); t.ix[h.i] = p;
    H = hash(H0, p.pub); C = kdf(1, CK0, E)[0]; H = hash(H, E); k = kdf(2, C, dh(e, p.pub)); C = k[0]; s = seal0(k[1], t.pub, H); H = hash(H, s); k = kdf(2, C, p.ss); C = k[0];
    m[0] = 1; m.writeUInt32LE(h.i, 4); E.copy(m, 8); s.copy(m, 40); s = seal0(k[1], tai(), H); s.copy(m, 88); H = hash(H, s);
    h.e = e; h.H = H; h.C = C; h.at = Date.now(); s = blake([m.slice(0, 116)], 16, p.mac1); s.copy(m, 116); h.mac = from(s); if (p.cookie && Date.now() - p.cookie.at < 115e3) blake([m.slice(0, 132)], 16, p.cookie.v).copy(m, 132); t.out(p, m);
  };
  Peer.prototype.second = function (m) {
    var p = this, t = p.t, h = p.hs, R, H, C, k, x; if (!h || !h.e || m.length < 92 || !same(blake([m.slice(0, 60)], 16, t.mac1), 0, m, 60, 16)) return;
    R = m.slice(12, 44); H = hash(h.H, R); C = kdf(1, h.C, R)[0]; C = kdf(1, C, dh(h.e, R))[0]; C = kdf(1, C, dh(t.key, R))[0]; k = kdf(3, C, p.psk); C = k[0]; H = hash(H, k[1]); x = open0(k[2], m.slice(44, 60), H); if (!x) return;
    k = kdf(2, C, NONE); clearTimeout(h.w); p.hs = null; t.err = ''; p.keys.unshift({ tx: words(k[0]), rx: words(k[1]), me: h.i, to: r32(m, 4), at: Date.now(), n: 0, top: -1, seen: new Uint32Array(64) }); p.keys.splice(3).forEach(function (o) { delete t.ix[o.me]; }); t.ok = Date.now(); p.need = 0; p.got = Date.now();
    p.ping(); p.done(null);
  };
  /* Un paquete IP ya colocado en b[16…16+n] */
  Peer.prototype.send = function (b, n) { var k = this.live(), t = this.t; if (!k) return this.ready(function () {}); var z = n + 15 & ~15; if (z > 1500) z = n; b[0] = 4; b[1] = b[2] = b[3] = 0; w32(b, 4, k.to); w32(b, 8, k.n >>> 0); w32(b, 12, k.n / 4294967296 >>> 0); seal(k.tx, k.n++, b, 16, z); this.sent = Date.now(); if (n && !this.need) this.need = this.sent; t.out(this, b.slice(0, z + 32)); if (this.sent - k.at > 118e3 && !this.hs) this.shake(); };
  Peer.prototype.ping = function () { this.send(alloc(32), 0); };
  /* Descarta los repetidos: ventana de 2048 paquetes */
  function fresh(k, c) { var i, w; if (c > k.top) { w = Math.min(64, Math.floor(c / 32) - Math.floor(k.top / 32)); for (i = 0; i < w; i++) k.seen[(Math.floor(c / 32) - i) & 63] = 0; k.top = c; } else if (k.top - c > 1950) return false; i = Math.floor(c / 32) & 63; w = 1 << c % 32; if (k.seen[i] & w) return false; k.seen[i] |= w; return true; }
  Peer.prototype.take = function (m) {
    var i, k, me = r32(m, 4), c = r32(m, 8) + r32(m, 12) * 4294967296, n = m.length - 32; for (i = 0; i < this.keys.length; i++) if (this.keys[i].me === me) k = this.keys[i]; if (!k || Date.now() - k.at > 185e3 || !open(k.rx, c, m, 16, n) || !fresh(k, c)) return;
    this.got = Date.now(); this.need = 0; this.t.rx += m.length; if (n >= 20) this.t.packet(this, m, 16, n);
  };

  function Tunnel(c) {
    var t = this, a; t.key = from(c.key, 'base64'); t.pub = x25519(t.key, BASE); t.mac1 = hash(from('mac1----'), t.pub); a = c.addresses.map(net).filter(Boolean)[0]; if (!a) throw fail(SAY.six); t.ip = a.a;
    t.mtu = Math.max(576, Math.min(1420, c.mtu || 1420)); t.dns = c.dns.map(ip4).filter(function (x) { return x >= 0; }); t.ix = {}; t.tcp = {}; t.udp = {}; t.names = {}; t.err = ''; t.ok = 0; t.rx = 0; t.tx = 0; t.dead = false; t.used = Date.now(); t.idn = 1; t.next = 32768 + Math.floor(Math.random() * 2e4);
    t.peers = c.peers.map(function (p) { return new Peer(t, p); }); if (!t.dns.length && t.peers.some(function (p) { return p.nets.some(function (n) { return n.n === 0; }); })) t.dns = [ip4('1.1.1.1'), ip4('8.8.8.8')];
    t.clock = setInterval(function () { t.beat(); }, 1000);
  }
  Tunnel.prototype.socket = function () {
    var t = this, s; if (t.s) return t.s; s = t.s = dgram.createSocket('udp4'); s.on('error', function () { if (t.s === s) { t.s = null; try { s.close(); } catch (e) {} } }); s.on('message', function (m, r) { try { t.message(m, r); } catch (e) { t.oops = String(e && e.stack); } }); s.bind(0, function () { try { s.setRecvBufferSize(4194304); } catch (e) {} }); return s;
  };
  Tunnel.prototype.out = function (p, b) { if (this.dead) return; this.tx += b.length; try { this.socket().send(b, 0, b.length, p.port, p.ip); } catch (e) {} };
  Tunnel.prototype.message = function (m, r) {
    var p, v; if (m.length < 32 || m[1] || m[2] || m[3]) return; if (m[0] === 1) { p = this.peers.filter(function (q) { return q.ip === r.address; })[0]; if (p && !p.hs && Date.now() - p.got > 5e3) p.shake(); return; }          /* el servidor quiere renovar la sesión: se empieza desde aquí */
    p = this.ix[r32(m, m[0] === 2 ? 8 : 4)]; if (!p) return; if (m[0] === 4) p.take(m); else if (m[0] === 2) p.second(m); else if (m[0] === 3 && m.length === 64 && p.hs && p.hs.mac) { v = xopen(p.ck, m.slice(8, 32), m.slice(32, 64), p.hs.mac); if (v) p.cookie = { v: v, at: Date.now() }; }
  };
  Tunnel.prototype.beat = function () { var now = Date.now(), t = this; t.peers.forEach(function (p) { if (!p.live()) return; if (p.need && now - p.need > 12e3 && !p.hs) { p.need = 0; p.shake(); } else if (p.alive && now - Math.max(p.sent, p.keys[0].at) > p.alive) p.ping(); else if (p.got > p.sent && now - p.got > 9e3 && now - p.got < 11e3) p.ping(); }); };
  Tunnel.prototype.close = function () { var t = this; if (t.dead) return; Object.keys(t.tcp).forEach(function (k) { t.tcp[k].destroy(fail(SAY.mute)); }); t.dead = true; clearInterval(t.clock); t.peers.forEach(function (p) { if (p.hs) clearTimeout(p.hs.w); p.hs = null; p.done(fail(SAY.mute)); }); var s = t.s; t.s = null; if (s) setTimeout(function () { try { s.close(); } catch (e) {} }, 300); /* cerrado al momento se perderían los avisos de cierre al proveedor, y seguiría contando la conexión */ };
  Tunnel.prototype.route = function (a) { var best = null, n = -1; this.peers.forEach(function (p) { p.nets.forEach(function (c) { if (c.n > n && within(c, a)) { n = c.n; best = p; } }); }); return best; };

  /* ---- IP, UDP y nombres ---- */
  function sum(b, i, n, s) { for (; n > 1; i += 2, n -= 2) s += b[i] << 8 | b[i + 1]; if (n) s += b[i] << 8; while (s > 65535) s = (s & 65535) + Math.floor(s / 65536); return s; }
  function b16(b, i, v) { b[i] = v >>> 8; b[i + 1] = v; }
  function b32(b, i, v) { b[i] = v >>> 24; b[i + 1] = v >>> 16; b[i + 2] = v >>> 8; b[i + 3] = v; }
  function g32(b, i) { return (b[i] << 24 | b[i + 1] << 16 | b[i + 2] << 8 | b[i + 3]) >>> 0; }
  /* Sitio para un paquete con n bytes detrás de la cabecera IP, que empiezan en el 36 */
  function room(n) { var b = raw(16 + (n + 35 & ~15) + 16), i; for (i = 36 + n; i < b.length; i++) b[i] = 0; return b; }
  Tunnel.prototype.ship = function (p, to, proto, b, n, ck) {
    var s; b[16] = 0x45; b[17] = 0; b16(b, 18, n + 20); b16(b, 20, this.idn = this.idn + 1 & 65535); b[22] = 0x40; b[23] = 0; b[24] = 64; b[25] = proto; b[26] = b[27] = 0; b32(b, 28, this.ip); b32(b, 32, to); b16(b, 26, ~sum(b, 16, 20, 0) & 65535);
    b[ck] = b[ck + 1] = 0; s = ~sum(b, 36, n, sum(b, 28, 8, proto + n)) & 65535; b16(b, ck, s || (proto === 17 ? 65535 : 0)); p.send(b, n + 20);
  };
  Tunnel.prototype.packet = function (p, b, at, n) {
    var h, len, src, a, pt, c; if (b[at] >> 4 !== 4) return; h = (b[at] & 15) * 4; len = b[at + 2] << 8 | b[at + 3]; if (h < 20 || len > n || len < h + 8 || g32(b, at + 16) !== this.ip || (b[at + 6] & 0x3f) | b[at + 7]) return;
    src = g32(b, at + 12); if (!p.nets.some(function (x) { return within(x, src); })) return; pt = b[at + 9]; a = at + h; len -= h; if ((pt === 6 || b[a + 6] | b[a + 7]) && sum(b, a, len, sum(b, at + 12, 8, pt + len)) !== 65535) return;
    if (pt === 6 && len >= 20) { c = this.tcp[(b[a + 2] << 8 | b[a + 3]) + ':' + src + ':' + (b[a] << 8 | b[a + 1])]; if (c) c.input(b, a, len); else if (!(b[a + 13] & 4)) this.reject(p, src, b, a, len); }
    else if (pt === 17) { c = this.udp[b[a + 2] << 8 | b[a + 3]]; if (c && c.ip === src) c.f(b.slice(a + 8, a + len)); }
  };
  Tunnel.prototype.reject = function (p, src, b, a, len) { var o = room(20), f = b[a + 13], ack = f & 16, n = len - (b[a + 12] >> 4) * 4 + (f & 1) + (f >> 1 & 1), i; for (i = 36; i < 56; i++) o[i] = 0; o[36] = b[a + 2]; o[37] = b[a + 3]; o[38] = b[a]; o[39] = b[a + 1]; if (ack) b32(o, 40, g32(b, a + 8)); else b32(o, 44, g32(b, a + 4) + n >>> 0); o[48] = 0x50; o[49] = ack ? 4 : 20; this.ship(p, src, 6, o, 20, 52); };
  Tunnel.prototype.port = function () { do this.next = this.next >= 60999 ? 32768 : this.next + 1; while (this.udp[this.next]); return this.next; };
  function query(id, host) { var l = host.split('.'), b = alloc(12 + host.length + 2 + 4), p = 12; b16(b, 0, id); b[2] = 1; b[5] = 1; l.forEach(function (x) { b[p++] = x.length; b.write(x, p, 'latin1' in Buffer ? 'latin1' : 'binary'); p += x.length; }); p++; b[p + 1] = 1; b[p + 3] = 1; return b; }
  function answer(b, id) {
    var p = 12, n, i, o = [], ttl = 3600, type, len; if (b.length < 12 || (b[0] << 8 | b[1]) !== id || !(b[2] & 128)) return null; if (b[3] & 15) return { l: [], bad: (b[3] & 15) !== 3 };
    function skip() { while (p < b.length) { if ((b[p] & 192) === 192) { p += 2; return; } if (!b[p]) { p++; return; } p += b[p] + 1; } }
    for (n = b[4] << 8 | b[5]; n > 0; n--) { skip(); p += 4; } n = b[6] << 8 | b[7]; for (i = 0; i < n && p + 12 <= b.length; i++) { skip(); type = b[p] << 8 | b[p + 1]; len = b[p + 8] << 8 | b[p + 9]; if (type === 1 && len === 4 && p + 14 <= b.length) { ttl = Math.min(ttl, g32(b, p + 4)); o.push(g32(b, p + 10)); } p += 10 + len; } return { l: o, ttl: ttl };
  }
  /* Los nombres se preguntan por dentro del túnel, al DNS del archivo */
  Tunnel.prototype.find = function (host, cb) {
    var t = this, a = ip4(host), c, n = 0, end = false, open = []; if (a >= 0) return cb(null, a); host = host.toLowerCase().replace(/\.$/, ''); c = t.names[host]; if (c && c.t > Date.now()) return cb(null, c.a); if (c && c.w) { c.w.push(cb); return; }
    if (!/^[\w-]{1,63}(\.[\w-]{1,63})*$/.test(host)) return cb(fail(SAY.name)); c = t.names[host] = { w: [cb], t: 0 };
    function fin(e, v, ttl) { if (end) return; end = true; open.forEach(function (f) { f(); }); var w = c.w; c.w = null; if (e) delete t.names[host]; else { c.a = v; c.t = Date.now() + Math.max(60, Math.min(ttl || 300, 3600)) * 1000; } w.forEach(function (f) { f(e, v); }); }
    if (!t.dns.length) return dns.lookup(host, { family: 4 }, function (e, v) { fin(e ? fail(SAY.name) : null, e ? 0 : ip4(v)); });        /* túnel parcial sin DNS propio: el del sistema */
    function ask() {
      if (end) return; if (n >= Math.max(4, t.dns.length * 2)) return fin(fail(t.err || SAY.name)); var to = t.dns[n++ % t.dns.length], p = t.route(to), id = crypto.randomBytes(2).readUInt16BE(0), port = t.port(), q, b, w; if (!p) return ask();
      function shut() { clearTimeout(w); delete t.udp[port]; } open.push(shut);
      t.udp[port] = { ip: to, f: function (m) { var r = answer(m, id); if (!r) return; shut(); if (r.l.length) fin(null, r.l[0], r.ttl); else if (r.bad) ask(); else fin(fail(SAY.name)); } };
      p.ready(function (e) { if (end) return; if (e) return fin(e); q = query(id, host); b = room(8 + q.length); b16(b, 36, port); b16(b, 38, 53); b16(b, 40, 8 + q.length); q.copy(b, 44); t.ship(p, to, 17, b, 8 + q.length, 42); w = setTimeout(ask, 1800); });
    }
    ask();
  };

  /* ---- TCP, solo de salida ---- */
  var RCV = 2097152, SH = 6, FIN = 1, SYN = 2, RST = 4, PSH = 8, ACK = 16;
  function Tcp(t, p, ip, port) {
    stream.Duplex.call(this, { highWaterMark: 262144, allowHalfOpen: true }); var c = this; c.t = t; c.p = p; c.ip = ip; c.to = port; do c.me = t.port(); while (t.tcp[c.me + ':' + ip + ':' + port]); c.id = c.me + ':' + ip + ':' + port; t.tcp[c.id] = c;
    c.st = 'syn'; c.mss = Math.min(t.mtu - 40, 1380); c.una = c.nxt = crypto.randomBytes(4).readUInt32LE(0); c.wnd = 0; c.ws = 0; c.cwnd = 10 * c.mss; c.q = []; c.fly = []; c.rcv = 0; c.ooo = []; c.keep = []; c.kept = 0; c.lent = 0; c.rto = 1000; c.srtt = 0; c.tries = 0; c.dup = 0; c.late = 0; c.unacked = 0; c.adv = 0; c.gone = false;
    c.on('finish', function () { if (c.st === 'open' && !c.gone) { c.q.push({ d: NONE, fin: true }); c.pump(); } });
    c.emit1({ seq: c.nxt, f: SYN, d: NONE }); c.nxt = c.nxt + 1 | 0;
  }
  util.inherits(Tcp, stream.Duplex);
  ['setNoDelay', 'setKeepAlive', 'ref', 'unref', 'setTimeout'].forEach(function (k) { Tcp.prototype[k] = function () { return this; }; });
  Tcp.prototype.free = function () { return Math.max(0, RCV - this.kept); };
  Tcp.prototype.seg = function (f, seq, d) {
    var syn = f & SYN, sk = !syn && this.ooo.length && this.sack ? this.blocks() : [], op = syn ? 12 : sk.length ? 4 + sk.length * 8 : 0, n = 20 + op, b = room(n + d.length), w = this.free(), i; b16(b, 36, this.me); b16(b, 38, this.to); b32(b, 40, seq); b32(b, 44, f & ACK ? this.rcv : 0); b[48] = n / 4 << 4; b[49] = f; b16(b, 50, syn ? 65535 : Math.min(65535, w >> SH)); b[54] = b[55] = 0;
    if (syn) { b[56] = 2; b[57] = 4; b16(b, 58, this.mss); b[60] = 1; b[61] = 3; b[62] = 3; b[63] = SH; b[64] = 1; b[65] = 1; b[66] = 4; b[67] = 2; } else if (op) { b[56] = b[57] = 1; b[58] = 5; b[59] = op - 2; for (i = 0; i < sk.length; i++) { b32(b, 60 + i * 8, sk[i][0]); b32(b, 64 + i * 8, sk[i][1]); } }
    if (d.length) d.copy(b, 36 + n); if (f & ACK) { this.unacked = 0; this.adv = this.rcv + w | 0; clearTimeout(this.late); this.late = 0; } this.t.used = Date.now(); this.t.ship(this.p, this.ip, 6, b, n + d.length, 52);
  };
  /* Los tramos que ya han llegado sueltos, el último recibido primero: así solo se repite lo que falta */
  Tcp.prototype.blocks = function () { var o = [], l = this.ooo, i, c; for (i = 0; i < l.length; i++) { c = o[o.length - 1]; if (c && (l[i].s - c[1] | 0) <= 0) { if ((l[i].e - c[1] | 0) > 0) c[1] = l[i].e; } else o.push([l[i].s, l[i].e]); } c = this.last; i = o.map(function (x) { return (c - x[0] | 0) >= 0 && (c - x[1] | 0) < 0; }).indexOf(true); if (i > 0) o.unshift(o.splice(i, 1)[0]); return o.slice(0, 3); };
  Tcp.prototype.emit1 = function (g) { g.at = Date.now(); g.n = (g.n || 0) + 1; this.seg(g.f | (this.st === 'syn' ? 0 : ACK), g.seq, g.d); if (g.n === 1) this.fly.push(g); this.arm(); };
  Tcp.prototype.arm = function () { var c = this; clearTimeout(c.w); if (c.gone || !c.fly.length && !c.q.length) return; c.w = setTimeout(function () { c.again(); }, c.rto); };
  Tcp.prototype.again = function () { var c = this; if (c.gone) return; if (++c.tries > (c.st === 'syn' ? 4 : 9)) { return c.destroy(fail(c.t.err || (c.st === 'syn' ? SAY.far : 'La conexión se ha cortado'))); } c.rto = Math.min(c.st === 'syn' ? 3000 : 8000, c.rto * 2); c.cwnd = c.mss * 4; if (c.fly.length) c.emit1(c.fly[0]); else c.pump(true); };
  Tcp.prototype.pump = function (force) {
    var c = this, g, f, d; while (c.q.length && c.st === 'open') { g = c.q[0]; if (!force && c.fly.length && (c.nxt - c.una | 0) + g.d.length > Math.min(c.wnd, c.cwnd)) return; if (!force && !c.wnd && !g.fin) return c.arm(); force = false; c.q.shift(); d = g.d; f = g.fin ? FIN : PSH; c.emit1({ seq: c.nxt, f: f, d: d, e: c.nxt + d.length + (g.fin ? 1 : 0) | 0 }); c.nxt = c.nxt + d.length + (g.fin ? 1 : 0) | 0; if (g.cb) g.cb(); }
  };
  Tcp.prototype._write = function (d, e, cb) { var i, l = []; if (this.gone) return cb(fail('La conexión se ha cortado')); if (!Buffer.isBuffer(d)) d = from(d, e); for (i = 0; i < d.length; i += this.mss) l.push({ d: d.slice(i, i + this.mss) }); if (!l.length) return cb(); l[l.length - 1].cb = cb; this.q = this.q.concat(l); this.pump(); };
  Tcp.prototype.give = function () { var c = this, b; while (c.keep.length && !c.full) { b = c.keep.shift(); if (b) c.kept -= b.length; if (!c.push(b)) c.full = true; } if (c.st === 'open' && !c.gone && (c.rcv + c.free() - c.adv | 0) >= RCV / 4) c.seg(ACK, c.nxt, NONE); };
  Tcp.prototype._read = function () { this.full = false; if (this.keep.length) this.give(); };
  Tcp.prototype.input = function (b, a, len) {
    var c = this, f = b[a + 13], seq = g32(b, a + 4) | 0, ack = g32(b, a + 8) | 0, h = (b[a + 12] >> 4) * 4, n = len - h, w = b[a + 14] << 8 | b[a + 15], g, i, k, now = Date.now(), d; if (c.gone || h < 20 || n < 0) return;
    if (f & RST) { if (c.st === 'syn' ? ack === c.nxt : seq === c.rcv || (seq - c.rcv | 0) > 0 && (seq - c.rcv | 0) < RCV) c.destroy(fail(c.st === 'syn' ? SAY.far : 'El servidor ha cortado la conexión')); return; }
    if (c.st === 'syn') {
      if ((f & (SYN | ACK)) !== (SYN | ACK) || ack !== (c.nxt | 0)) return; for (i = a + 20; i < a + h;) { k = b[i]; if (k === 0) break; if (k === 1) { i++; continue; } if (k === 2) c.mss = Math.min(c.mss, b[i + 2] << 8 | b[i + 3]); if (k === 3) c.ws = Math.min(14, b[i + 2]); if (k === 4) c.sack = true; i += Math.max(2, b[i + 1]); }
      c.st = 'open'; c.rcv = seq + 1 | 0; c.una = ack; g = c.fly.shift(); if (g && g.n === 1) c.rtt(now - g.at); c.tries = 0; clearTimeout(c.w); c.wnd = w; c.seg(ACK, c.nxt, NONE); c.emit('connect'); c.pump(); return;
    }
    if (f & SYN) return c.seg(ACK, c.nxt, NONE);
    if (f & ACK) {
      if ((ack - c.una | 0) > 0 && (ack - c.nxt | 0) <= 0) { c.cwnd = Math.min(1048576, c.cwnd + (ack - c.una | 0)); c.una = ack; c.tries = 0; c.dup = 0; while (c.fly.length && (c.fly[0].e - ack | 0) <= 0) { g = c.fly.shift(); if (g.n === 1) c.rtt(now - g.at); if (g.f & FIN) c.shut = true; } c.arm(); }
      else if (ack === c.una && c.fly.length && !n && (w << c.ws) === c.wnd && ++c.dup === 3) c.emit1(c.fly[0]);
      c.wnd = w << c.ws >>> 0; c.pump();
    }
    if (n || f & FIN) {
      k = c.rcv - seq | 0; d = b.slice(a + h, a + len); g = seq + n | 0;
      if (f & FIN) c.fin = g; if (n && (g - c.rcv | 0) > 0 && (seq - c.rcv | 0) < c.free()) {
        if (k >= 0) { c.accept(k ? d.slice(k) : d); if (c.ooo.length) { c.join(); k = -1; } } else { c.last = seq; c.stash(seq, g, d); }
      } else if (n) k = -1;          /* repetido o fuera de sitio: se le dice por dónde se va */
      if (c.fin !== undefined && c.fin === c.rcv && !c.eof) { c.eof = true; c.rcv = c.rcv + 1 | 0; c.keep.push(null); k = -1; }
      if (k < 0 || ++c.unacked >= 4) c.seg(ACK, c.nxt, NONE); else if (!c.late) c.late = setTimeout(function () { c.late = 0; if (!c.gone) c.seg(ACK, c.nxt, NONE); }, 30);
      if (c.keep.length && !c.full) c.give();
    }
    if ((c.eof || c.soon) && c.shut) c.bury();
  };
  Tcp.prototype.rtt = function (r) { this.srtt = this.srtt ? this.srtt * 0.8 + r * 0.2 : r; this.rto = Math.max(400, Math.min(4000, this.srtt * 2.5 + 200)); };
  Tcp.prototype.accept = function (d) { this.rcv = this.rcv + d.length | 0; this.keep.push(d); this.kept += d.length; };
  Tcp.prototype.stash = function (s, e, d) { var l = this.ooo, i = l.length; if (i > 2000) return; while (i && (l[i - 1].s - s | 0) > 0) i--; if (i && l[i - 1].s === s && (l[i - 1].e - e | 0) >= 0) return; l.splice(i, 0, { s: s, e: e, d: d }); };
  Tcp.prototype.join = function () { var l = this.ooo, x, k; while (l.length && (l[0].s - this.rcv | 0) <= 0) { x = l.shift(); k = this.rcv - x.s | 0; if ((x.e - this.rcv | 0) > 0) this.accept(k ? x.d.slice(k) : x.d); } };
  Tcp.prototype.bury = function (e) { var c = this; if (c.gone) return; c.gone = true; clearTimeout(c.w); clearTimeout(c.late); delete c.t.tcp[c.id]; c.t.used = Date.now(); if (e && e.wire) c.t.said = e.message; setImmediate(function () { c.emit('close', !!e); }); };
  Tcp.prototype.destroy = function (e) { var c = this; if (c.gone) return c; if (c.st === 'open' && !c.t.dead) c.seg(RST | ACK, c.nxt, NONE); c.st = 'dead'; c.destroyed_ = true; c.ooo = []; c.keep = []; c.bury(e); if (e) setImmediate(function () { if (c.listeners('error').length) c.emit('error', e); }); return c; };

  /* Lo que Node espera de una conexión suya */
  Tcp.prototype.destroySoon = function () { var c = this; if (!c.gone) c.end(); try { c.writable = false; } catch (e) {} if (c.gone) return; if (c.shut) c.destroy(); else { c.soon = true; setTimeout(function () { c.destroy(); }, 1500); } };
  /* cb(error, conexión). Nunca a esta TV */
  Tunnel.prototype.connect = function (host, port, cb) {
    var t = this; t.used = Date.now(); if (t.dead) return cb(fail(SAY.mute)); if (/^localhost$|\.localhost$/i.test(host) || host.indexOf(':') >= 0) return cb(fail(SAY.name));
    t.find(host, function (e, a) {
      if (e) return cb(e); var p = t.route(a), c, end = false; if (a >>> 24 === 127 || a >>> 24 === 0 || !p) return cb(fail(SAY.far));
      p.ready(function (x) { if (x) return cb(x); c = new Tcp(t, p, a, port); c.once('connect', function () { if (!end) { end = true; cb(null, c); } }); c.once('error', function (x) { if (!end) { end = true; cb(x); } }); });
    });
  };

  /* Lo que contesta el servidor, con la cabecera pasada a limpio. Muchos paneles mandan la longitud repetida o a la vez que los trozos, avisos antes
     de la respuesta o cabeceras enormes: un móvil lo acepta y Node no. Solo se conserva lo que se usa */
  function Clean(s) {
    stream.Duplex.call(this, { allowHalfOpen: true }); var c = this; c.s = s; c.got = false; c.wait = NONE; c.gone = false;
    s.on('data', function (d) { c.got = true; if (c.wait) { c.wait = Buffer.concat([c.wait, d]); d = c.head(); if (!d || !d.length) return; } if (!c.push(d)) s.pause(); });
    s.on('end', function () { if (c.gone) return; if (c.wait && c.wait.length) c.push(c.wait); c.wait = null; c.push(null); }); s.on('close', function () { c.destroy(); }); c.on('finish', function () { s.end(); });
  }
  util.inherits(Clean, stream.Duplex);
  ['setNoDelay', 'setKeepAlive', 'ref', 'unref', 'setTimeout'].forEach(function (k) { Clean.prototype[k] = function () { return this; }; });
  Clean.prototype._read = function () { if (!this.gone) this.s.resume(); }; Clean.prototype._write = function (d, e, cb) { this.s.write(d, e, cb); };
  Clean.prototype.destroy = function () { var c = this; if (c.gone) return c; c.gone = true; c.s.destroy(); setImmediate(function () { c.emit('close'); }); return c; }; Clean.prototype.destroySoon = function () { this.end(); try { this.writable = false; } catch (e) {} /* Node 4 lo comprueba */ if (this.s.destroySoon) this.s.destroySoon(); };
  Clean.prototype.head = function () {
    var c = this, b = c.wait, t, m, l, o, seen, first; for (;;) {
      t = b.toString('binary', 0, 262144); m = /\r?\n\r?\n/.exec(t); first = /^HTTP\/1\.([01]) +(\d{3})/.exec(t); if (!m && t.length < 262144 && (first || t.length < 16)) { c.wait = b; return null; } if (!m || !first) { c.wait = null; return b; }
      l = t.slice(0, m.index).split(/\r?\n/).slice(1); b = b.slice(m.index + m[0].length); if (first[2].charAt(0) !== '1' || first[2] === '101') break;
    }
    o = ['HTTP/1.' + first[1] + ' ' + first[2] + ' OK']; seen = {}; l.forEach(function (x) { var k = /^([\w-]+)[ \t]*:[ \t]*(.*)$/.exec(x), n = k && k[1].toLowerCase(), v; if (!k || KEEP.concat(['location', 'set-cookie', 'transfer-encoding']).indexOf(n) < 0) return; v = k[2].replace(/[\x00-\x08\x0a-\x1f\x7f]/g, ''); if (n === 'content-length' && !(v = (/^\d+/.exec(v) || [''])[0]) || seen[n] && n !== 'set-cookie') return; seen[n] = v; o.push([n, v]); });
    o = o.filter(function (x) { return x[0] !== 'content-length' || !/chunked/i.test(seen['transfer-encoding'] || ''); }).map(function (x, i) { return i ? x.join(': ') : x; }); c.wait = null; return Buffer.concat([from(o.join('\r\n') + '\r\nConnection: close\r\n\r\n', 'binary'), b]);
  };

  /* ---- La puerta para la app: http://127.0.0.1:<puerto>/<clave>/<túnel>/<d|p>/<User-Agent>/<http|https>/<servidor>/<ruta> ----
     d: datos, tal cual; p: reproducción, y entonces las listas HLS se reescriben para que lo que enlazan también venga por aquí */
  var T = {}, key = crypto.randomBytes(18).toString('hex'), srv = null, port = 0, KEEP = ['content-type', 'content-length', 'content-range', 'accept-ranges', 'last-modified', 'etag', 'content-encoding', 'cache-control', 'content-disposition'];
  function b64(s) { return from(String(s), 'utf8').toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, ''); }
  function unb64(s) { return from(s.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8'); }
  function link(head, u) { var m = /^(https?):\/\/([^\/?#]+)([^#]*)/i.exec(u); return m ? 'http://127.0.0.1:' + port + head + m[1].toLowerCase() + '/' + m[2].replace(/^[^@]*@/, '') + (m[3].charAt(0) === '/' ? m[3] : '/' + m[3]) : u; }
  function rewrite(txt, base, head) { return txt.split('\n').map(function (l) { var s = l.trim(); if (!s) return l; if (s.charAt(0) === '#') return l.replace(/URI="([^"]+)"/g, function (a, u) { return 'URI="' + link(head, url.resolve(base, u)) + '"'; }); return link(head, url.resolve(base, s)); }).join('\n'); }
  /* Sin nada que pase por él, el túnel se cierra: abierto, molestaría a otro dispositivo con el mismo archivo. Vuelve con la siguiente petición */
  function wake(id) { var t = T[id]; if (t && t.dead) { var n = T[id] = new Tunnel(t.conf); n.conf = t.conf; n.said = t.said; t = n; } return t; }
  function serve(q, r) {
    var m = /^\/([0-9a-f]+)\/(\w+)\/([dp])\/([\w-]*)\/(https?)\/([^\/?]+)(.*)$/.exec(q.url), t, head, up, base, hp, over = false, idle, conn, asked = false; r.on('error', function () {});
    r.setHeader('Access-Control-Allow-Origin', '*'); r.setHeader('Access-Control-Expose-Headers', 'X-Wire, X-Wire-Cut, Content-Range, Content-Length');
    if (!m || !same(from(m[1]), 0, from(key), 0, Math.max(m[1].length, key.length))) { r.writeHead(403); return r.end(); }
    if (q.method === 'OPTIONS') { r.writeHead(204, { 'Access-Control-Allow-Headers': 'Range, Content-Type', 'Access-Control-Allow-Methods': 'GET, HEAD', 'Access-Control-Max-Age': '86400' }); return r.end(); }
    if (q.method !== 'GET' && q.method !== 'HEAD') { r.writeHead(405); return r.end(); }
    t = wake(m[2]); if (!t) return bad(fail('WireGuard está desactivado')); head = '/' + [m[1], m[2], m[3], m[4], ''].join('/'); hp = /^(.*?)(?::(\d+))?$/.exec(m[6]); base = m[5] + '://' + m[6] + (m[7] || '/');
    function bad(e) { if (over) return; over = true; clearInterval(idle); if (r.headersSent) { try { q.socket.destroy(); } catch (x) {} return; } var h = { 'X-Wire': encodeURIComponent(e && e.wire ? e.message : 'El servidor de la lista ha cortado la conexión') }; if (asked && !(e && e.slow)) h['X-Wire-Cut'] = '1'; r.writeHead(502, h); r.end(); }
    function said(m) { t.said = m; return fail(m); }
    function quit() { if (over) return; over = true; clearInterval(idle); if (up) up.abort(); if (conn) conn.destroy(); }
    r.on('close', quit); q.on('aborted', quit); r.on('finish', function () { over = true; clearInterval(idle); if (conn) conn.destroy(); });
    t.connect(hp[1], +hp[2] || (m[5] === 'https' ? 443 : 80), function (e, c) {
      if (e) return bad(e); if (over) return c.destroy(); conn = c; c.on('error', bad); if (m[5] === 'http') return go(c);
      var s = tls.connect({ socket: c, servername: ip4(hp[1]) < 0 ? hp[1] : undefined }, function () { go(s); }); s.on('error', function (x) { if (!x.wire) { t.said = 'El servidor de la lista tiene un certificado que la TV no acepta'; x = fail(t.said); } bad(x); });
    });
    function go(sock) {
      if (over) return; asked = true; sock = new Clean(sock); var h = { Host: m[6].replace(m[5] === 'http' ? /:80$/ : /:443$/, ''), Connection: 'close' }, ua = m[4] ? unb64(m[4]) : q.headers['user-agent'], was = 0, still = 0; if (ua) h['User-Agent'] = ua; ['range', 'cookie', 'accept'].forEach(function (k) { if (q.headers[k]) h[k] = q.headers[k]; }); if (m[3] === 'd' && q.headers['accept-encoding']) h['accept-encoding'] = 'gzip';
      up = http.request({ method: q.method, path: m[7].charAt(0) === '/' ? m[7] : '/' + m[7], headers: h, insecureHTTPParser: true, createConnection: function () { return sock; } }); up.on('error', function (e) { bad(e && e.wire ? e : said(sock.got ? 'La TV no entiende la respuesta del servidor de la lista' : 'El servidor de la lista ha cortado sin responder')); }); up.on('response', answered); up.end();
      /* Si en veinte segundos no llega nada y no es porque la TV esté en pausa, se da por cortado */
      idle = setInterval(function () { if (conn.kept || was !== conn.rcv) { was = conn.rcv; still = 0; } else if (++still > 3) { var x = fail('Tu proveedor tarda demasiado en responder'); x.slow = true; bad(x); } }, 5000);
    }
    function answered(a) {
      var h = {}, loc = a.headers.location, first = null; if (over) return; KEEP.forEach(function (k) { if (a.headers[k]) h[k] = a.headers[k]; }); if (a.headers['set-cookie']) h['set-cookie'] = a.headers['set-cookie'].map(function (c) { return c.replace(/;\s*(domain|path|secure|samesite)(=[^;]*)?/gi, '') + '; Path=/'; }); if (loc) h.Location = link(head, url.resolve(base, loc)); a.on('error', bad); a.on('aborted', function () { bad(fail('La conexión se ha cortado')); });
      function start() { r.writeHead(a.statusCode, h); }
      if (m[3] === 'd' || q.method === 'HEAD' || a.statusCode !== 200) { start(); a.pipe(r); return; }
      a.once('data', function (d) {
        a.pause(); first = d; if (!/^(\xef\xbb\xbf)?\s*#EXTM3U/.test(d.toString('binary', 0, 32)) && !(/gzip/i.test(h['content-encoding'] || '') && /mpegurl/i.test(h['content-type'] || ''))) { start(); r.write(first); a.pipe(r); return; }
        var l = [first], n = first.length; a.on('data', function (x) { n += x.length; if (n > 4194304) return bad(fail('La lista de vídeo es demasiado grande')); l.push(x); }); a.on('end', function () { function put(b) { b = from(rewrite(b.toString('utf8'), base, head), 'utf8'); delete h['content-encoding']; delete h['content-range']; h['content-length'] = b.length; start(); r.end(b); } var all = Buffer.concat(l); if (/gzip/i.test(h['content-encoding'] || '')) zlib.gunzip(all, function (e, b) { if (e) bad(e); else put(b); }); else put(all); }); a.resume();
      });
      a.once('end', function () { if (!first && !r.headersSent) { start(); r.end(); } });
    }
  }
  function listen(cb) { if (srv) { if (port) cb(); else srv.once('listening', cb); return; } srv = http.createServer(function (q, r) { try { serve(q, r); } catch (e) { try { r.writeHead(500); r.end(); } catch (x) {} } }); srv.timeout = 0; srv.on('listening', function () { port = srv.address().port; }); srv.once('listening', cb); srv.on('error', function () { srv = null; port = 0; }); srv.listen(0, '127.0.0.1'); }

  return {
    /* c: el archivo ya leído por la app. cb(error, {id, port, key}) */
    open: function (c, cb) { var s = JSON.stringify(c), id = hash(from(s)).toString('hex').slice(0, 16); try { if (!T[id] || T[id].dead) T[id] = new Tunnel(c); T[id].conf = c; } catch (e) { return cb(e.wire ? e : fail(SAY.file)); } listen(function () { cb(null, { id: id, port: port, key: key }); }); },
    check: function (id, host, prt, cb) { var t = wake(id), t0 = Date.now(); if (!t) return cb(fail(SAY.mute)); t.connect(host, prt, function (e, c) { if (c) c.destroy(); cb(e, Date.now() - t0); }); },
    /* Los que ya no usa ninguna lista se cierran */
    keep: function (ids) { Object.keys(T).forEach(function (k) { if (ids.indexOf(k) < 0) { T[k].close(); delete T[k]; } }); },
    state: function (id) { var t = T[id]; return t ? { up: t.peers.some(function (p) { return !!p.live(); }), rx: t.rx, tx: t.tx, err: t.err || t.said || '', oops: t.oops || '' } : null; },
    calm: function (id) { if (T[id]) T[id].said = ''; },
    ids: function () { return Object.keys(T); },
    rest: function () { Object.keys(T).forEach(function (k) { var t = T[k]; if (!t.dead && !Object.keys(t.tcp).length && Date.now() - t.used > 60e3) t.close(); }); },
    /* Se ha salido de la app: todo lo abierto se cierra ya. La siguiente petición vuelve a abrir el túnel */
    cut: function () { Object.keys(T).forEach(function (k) { T[k].close(); T[k].said = ''; }); },
    any: function () { return Object.keys(T).length > 0; },
    stop: function () { this.keep([]); if (srv) try { srv.close(); } catch (e) {} srv = null; port = 0; },
    test: { x25519: x25519, blake: blake, seal: seal, open: open, words: words, xopen: xopen, Tunnel: Tunnel, rewrite: rewrite, b64: b64 }
  };
})();
