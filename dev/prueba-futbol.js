// Comprueba la lógica de fútbol de la TV con los mismos casos que FootballTest.kt.   node dev/prueba-futbol.js
var fs = require('fs'), path = require('path'), assert = require('assert'), mem = {}, sets = { football: true, teams: '', noComps: '', kick: false, kickMin: 0 };
global.window = global; global.localStorage = { getItem: function (k) { return mem[k] || null; }, setItem: function (k, v) { mem[k] = v; } }; global.document = { hidden: false };
var plan = {}, red = true; global.XMLHttpRequest = function () { var x = this; x.open = function (m, u) { x.u = u; }; x.send = function () { setTimeout(function () { if (!red) return x.onerror(); x.status = 200; var m = /teams\/(\w+)\/schedule/.exec(x.u); x.responseText = JSON.stringify(m ? { events: plan[m[1]] || [] } : FUT.reply(x.u)); x.onload(); }, 0); }; };
function run(f) { (0, eval)(fs.readFileSync(path.join(__dirname, '..', 'app', 'js', f), 'utf8')); }
run('util.js'); global.console_ = console.log; F.log = function () {}; F.store = { set: function (p) { if (p) Object.keys(p).forEach(function (k) { sets[k] = p[k]; }); return sets; } }; F.ui = {}; F.dayStart = function (b, n) { var d = new Date(n); return new Date(d.getFullYear(), d.getMonth(), d.getDate() - b).getTime(); };
run('look.js'); run('football.js'); var FUT = require('./futbol.js'), foot = F.foot, bell = foot.bell, kick = 18e11, MIN = 6e4, n = 0;
function ok(v, t) { n++; assert.ok(v, t); } function eq(a, b, t) { n++; assert.deepStrictEqual(a, b, t); }
function team(a, s) { return { id: a, n: a, s: s || a, logo: '' }; }
function game(a, b, c) { return { id: 'm', comp: foot.comp(c || 'esp.1'), at: kick, home: a, away: b, state: 'next', note: '', timed: true, goals: [] }; }
function find(x, l, g, o) { o = o || {}; o.now = o.now || kick; return foot.finder([x], l, g, o).then(function (r) { return (r.m || []).map(function (s) { return s.ch.k; }); }); }
function hits(x, t, d, from, len) { from = from === undefined ? -5 : from; len = len || 120; return find(x, [{ k: 'c', n: 'Canal 1' }], function () { return [[kick + from * MIN, kick + (from + len) * MIN, t, d || '']]; }).then(function (r) { return r.length > 0; }); }
(async function () {
  var rm = team('Real Madrid'), fcb = team('Barcelona'), atm = team('Atlético Madrid', 'Atlético'), ath = team('Athletic Club', 'Athletic'), rso = team('Real Sociedad', 'R Sociedad'), bet = team('Real Betis', 'Betis'), psg = team('Paris Saint-Germain', 'PSG'), inter = team('Internazionale', 'Inter'), mil = team('AC Milan', 'Milan'), city = team('Manchester City', 'Man City'), utd = team('Manchester United', 'Man Utd'), x = game(rm, fcb), i, t, w, l, p, yes, no;
  var si = [[x, ['LaLiga EA Sports: Real Madrid - Barcelona', 'Fútbol: R. Madrid-FC Barcelona', 'Barça vs. Real Madrid', 'LIGA J17 | REAL MADRID CF – F.C. BARCELONA']], [game(atm, ath), ['At. Madrid - Athletic', 'Atlético de Madrid-Athletic Club', 'Atleti - Ath. Bilbao']], [game(rso, bet), ['Real Sociedad - Real Betis', 'La Real - Betis']], [game(psg, inter, 'uefa.champions'), ['Champions: PSG - Inter', 'París Saint-Germain – Inter de Milán']], [game(inter, mil, 'ita.1'), ['Serie A: Inter - Milan']], [game(city, utd, 'eng.1'), ['Man. City v Man. United', 'Manchester City - Manchester Utd']]];
  for (i of si) for (t of i[1]) ok(await hits(i[0], t), t);
  for (t of ['Resumen: Real Madrid - Barcelona', 'Real Madrid - Barcelona (repetición)', 'Euroliga: Real Madrid - Barcelona', 'Liga F: Real Madrid - Barcelona', 'Real Madrid - Sevilla', 'Previa Real Madrid - Barcelona', 'Juvenil: Real Madrid - Barcelona']) ok(!await hits(x, t), t);
  ok(!await hits(game(inter, mil, 'ita.1'), 'Copa Internacional: Milan')); ok(!await hits(x, 'Real Madrid - Barcelona', '', 200)); ok(!await hits(x, 'Real Madrid - Barcelona', '', -5, 30)); ok(await hits(x, 'Real Madrid - Barcelona', '', -60, 180));
  ok(await hits(x, 'LaLiga', 'Jornada 17. Real Madrid - Barcelona.')); ok(!await hits(x, 'Tertulia', 'El Barcelona ficha y el Real Madrid responde.'));
  w = game(team('Real Madrid Femenino'), team('Barcelona Femenino'), 'esp.w.1'); ok(await hits(w, 'Liga F: Real Madrid - Barcelona')); ok(await hits(w, 'Fútbol femenino', 'Real Madrid - Barcelona')); ok(!await hits(w, 'LaLiga: Real Madrid - Barcelona'));
  function ch(a, k) { return { k: k, n: a }; }
  w = game(team('Fulham'), team('Brighton & Hove Albion', 'Brighton')); yes = [[kick, kick + 72e5, 'Fulham x Brighton', '']]; no = [[kick, kick + 72e5, 'Tottenham - Bournemouth', '']]; l = [ch('PT | DAZN 2', 'p'), ch('PT | DAZN 2 HD', 'q'), ch('DAZN 2', 'e'), ch('ES: DAZN 2 HD', 'f'), ch('PT | DAZN 2 SD', 'r')];
  eq((await find(w, l, function (c) { return { p: yes, r: no }[c.k]; })).sort(), ['p', 'q']); eq((await find(w, l, function (c) { return { e: yes }[c.k]; })).sort(), ['e', 'f']);
  l = [ch('UK: Sky Sport', 'a'), ch('ES: DAZN 1 SD', 'b'), ch('ES: DAZN 1 FHD', 'c'), ch('Real Madrid vs Barcelona 21:00', 'd'), ch('Cine', 'e')]; p = [[kick, kick + 72e5, 'Real Madrid - Barcelona', '']]; function g(c) { return c.k === 'a' || c.k === 'b' ? p : null; }
  eq(await find(x, l, g), ['c', 'b', 'd', 'a']); eq((await find(x, l, g, { fav: { b: 1 } }))[0], 'b'); eq((await find(x, l, g, { picks: { m: 'e' } })).slice(0, 2), ['e', 'c']); eq(await find(x, l, function () {}, { picks: { m: 'ya no está' }, now: kick + 9e7 }), []);
  // Colores: legibles en blanco y nunca los dos iguales
  function kit(a, b) { return foot.kits({ c: a, alt: '' }, { c: b[0], alt: b[1] }).map(function (c) { return F.look.lch(c.match(/\d+/g).map(Number)); }); }
  ['ffffff', '1D428A', 'FFCD00', 'f28800', '000000', '99c5ea'].forEach(function (c) { var k = kit(c, ['C8142F', '']); ok(k[0][0] <= 47.5 && k[0][0] > 3, c); }); ok(foot.kits({ c: 'C8142F' }, { c: 'C8142F', alt: '1D428A' })[1] !== foot.kits({ c: 'C8142F' }, { c: 'C8142F', alt: '1D428A' })[0]);
  // Lectura
  l = foot.espn.standings(FUT.reply('x/soccer/esp.1/standings?'))[0].l; eq([l[0].rank, l[0].zone, l[11].zone, l[11].tint, l[5].tint], [1, 'Champions League', 'Descenso', '#FF7F84', '']);
  await foot.load(); eq(foot.list.length >= 1, true); w = foot.list.filter(function (q) { return q.id === '5'; })[0]; if (w) eq([w.pens, w.note, w.goals.length], [[4, 2], 'Penaltis', 1]);
  // Avisos
  var now = Date.now(); function m(id, min, h, v, o) { o = o || {}; return { id: id, comp: foot.comp(o.c || 'esp.1'), at: Math.floor((now + min * MIN) / 1000) * 1000, home: team(h || '1'), away: team(v || '2'), state: 'next', note: o.note || '', timed: o.timed !== false }; }
  function ev(q) { return { id: q.id, date: new Date(q.at).toISOString(), league: { id: q.comp.id }, competitions: [{ timeValid: q.timed, status: { type: { state: 'pre', name: 'STATUS_' + (q.note ? 'POSTPONED' : 'SCHEDULED') } }, competitors: [{ homeAway: 'home', team: { id: q.home.id, displayName: q.home.n } }, { homeAway: 'away', team: { id: q.away.id, displayName: q.away.n } }] }] }; }
  function ids(a) { return a.map(function (k) { return k.id; }); }
  bell.follow.cancel(); plan = { 1: [m('a', 60), m('b', 3000), m('sin hora', 500, 0, 0, { timed: false }), m('aplazado', 400, 0, 0, { note: 'x' })].map(ev), 7: [ev(m('c', 90, '8', '7', { c: 'uefa.champions' }))] }; sets.teams = '1,7'; sets.kick = true; sets.kickMin = 15;
  ok(await bell.refresh()); eq(ids(bell.coming(now)), ['a', 'c', 'b']); eq(bell.due(now), []); eq(ids(bell.ring(m('a', 46).at)), ['a']); eq(bell.ring(m('a', 47).at), []); bell.reset(); eq(bell.ring(m('a', 47).at), [], 'se guarda');
  sets.noComps = 'uefa.champions'; eq(ids(bell.coming(now)), ['a', 'b']); sets.football = false; ok(!bell.wants()); sets.football = true; sets.noComps = '';
  bell.set(m('a', 60), false); ok(!bell.has(m('a', 60))); await bell.refresh(); ok(!bell.has(m('a', 60))); bell.set(m('a', 60), true); ok(bell.has(m('a', 60)));
  bell.set(m('s', 50, '5', '6'), true, 'DAZN 1'); eq(bell.coming(now)[0].ch, 'DAZN 1'); red = false; ok(!await bell.refresh()); eq(bell.coming(now).length, 4, 'sin red se conserva lo sabido'); red = true;
  bell.learn([m('s', 300, '5', '6', { note: 'Aplazado' }), m('a', 180)]); eq(ids(bell.coming(now)), ['c', 'a', 'b']);
  sets.kickMin = 60; bell.set(m('t', 20, '5', '6'), true); eq(bell.due(now), [], 'la hora de antes ya pasó: se avisa al empezar'); eq(ids(bell.due(m('t', 21).at)).indexOf('t') >= 0, true); ok(ids(bell.due(m('t', 50).at)).indexOf('t') < 0);
  console_('Fútbol: ' + n + ' comprobaciones correctas'); process.exit(0);
})().catch(function (e) { console_('FALLA: ' + e.message + '\n' + e.stack.split('\n').slice(0, 6).join('\n')); process.exit(1); });
