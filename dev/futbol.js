// Partidos, equipos y clasificación inventados, con el formato de ESPN. Los mismos que DemoFoot en las pruebas de Android.
var MIN = 6e4, now = Math.floor(Date.now() / 3e5) * 3e5, D = require('./datos.js');
var TEAMS = ['Costa CF', 'Ribeira', 'Real Fisterra', 'Atlético Marea', 'Deportivo Bruma', 'Unión Ría', 'Faro FC', 'Sporting Duna', 'Galerna', 'Racing Isla', 'Puerto Norte', 'Cabo Vela'];
var KIT = ['ffffff', '1D428A', 'C8142F', '99c5ea', '0000fa', 'FFCD00', '6C1D45', '007066', 'f28800', '000000', '091453', 'ED1A3B'], APART = { 3921: 'esp.2' };
function goal(t, who, m, k) { return { clock: { displayValue: m + "'" }, team: { id: String(100 + t) }, scoringPlay: k !== 'redCard', redCard: k === 'redCard', penaltyKick: k === 'penaltyKick', athletesInvolved: [{ shortName: who }] }; }
// [id, competición, casa, fuera, minutos hasta que empieza, estado, nombre, marcador, minuto, jugadas, penaltis]
var L = [[1, '740', 0, 1, -70, 'in', 'SECOND_HALF', [2, 1], "67'", [goal(0, 'I. Couto', 12), goal(1, 'S. Rial', 41), goal(0, 'B. Lema', 55, 'penaltyKick'), goal(1, 'T. Neira', 60, 'redCard')]],
  [2, '740', 2, 3, 95, 'pre', 'SCHEDULED'], [3, '775', 4, 5, 95, 'pre', 'SCHEDULED'], [4, '700', 6, 7, -50, 'in', 'HALFTIME', [0, 0], "45'"], [5, '3951', 8, 9, -200, 'post', 'FINAL_PEN', [1, 1], '', [goal(8, 'A. Rey', 30)], [4, 2]],
  [6, '740', 10, 11, -190, 'post', 'FULL_TIME', [0, 3]], [7, '3921', 9, 4, 155, 'pre', 'POSTPONED'], [8, '730', 7, 10, 1440, 'pre', 'SCHEDULED']];
function team(i) { return { id: String(100 + i), displayName: TEAMS[i], shortDisplayName: TEAMS[i], logo: '@@/escudo/' + i + '.svg', color: KIT[i], alternateColor: KIT[(i + 5) % 12] }; }
function day(ms) { return new Date(ms - 3e5 * 60).toISOString().slice(0, 10).replace(/-/g, ''); }
function event(g) { function side(h) { return { homeAway: h ? 'home' : 'away', score: String(g[7] ? g[7][h ? 0 : 1] : 0), shootoutScore: g[10] ? g[10][h ? 0 : 1] : undefined, team: team(g[h ? 2 : 3]) }; }
  return { id: String(g[0]), uid: 's:600~l:' + g[1] + '~e:' + g[0], date: new Date(now + g[4] * MIN).toISOString(), competitions: [{ timeValid: true, status: { displayClock: g[8] || '', type: { state: g[5], name: 'STATUS_' + g[6] } }, competitors: [side(true), side(false)], details: g[9] || [] }] }; }
module.exports = {
  reply: function (u) {
    var m, slug = (/\/soccer\/([^\/]+)/.exec(u) || [])[1], q;
    if (/\/standings/.test(u)) return { children: [{ name: 'Liga', standings: { entries: TEAMS.map(function (t, i) { var r = 12 - i, s = { rank: r, gamesPlayed: 17, wins: 12 - (r >> 1), ties: 2, losses: 3 + (r >> 1), pointDifferential: 14 - r * 2, points: 38 - r * 2 }; return { team: team(i), note: r <= 3 ? { color: '#81D6AC', description: 'Champions League' } : r > 10 ? { color: '##FF7F84', description: 'Relegation' } : undefined, stats: Object.keys(s).map(function (k) { return { name: k, value: s[k] }; }) }; }) } }] };
    if (/\/search\?/.test(u)) { q = decodeURIComponent(/query=([^&]*)/.exec(u)[1]).toLowerCase(); return { items: TEAMS.map(function (t, i) { var x = team(i); x.sport = 'soccer'; x.defaultLeagueSlug = i < 6 ? 'esp.1' : 'eng.w.1'; return x; }).filter(function (x) { return x.displayName.toLowerCase().indexOf(q) >= 0; }) }; }
    if ((m = /\/teams\/(\d+)\/schedule/.exec(u))) return { events: L.filter(function (g) { return g[5] === 'pre' && (g[2] === m[1] - 100 || g[3] === m[1] - 100); }).map(event) };
    if ((m = /\/teams\/(\d+)/.exec(u))) return { team: team(m[1] - 100) };
    if (/\/teams\?/.test(u)) return { sports: [{ leagues: [{ teams: TEAMS.map(function (t, i) { return { team: team(i) }; }) }] }] };
    q = /dates=(\d+)/.exec(u)[1]; return { events: L.filter(function (g) { return day(now + g[4] * MIN) === q && (slug === 'all' ? !APART[g[1]] : APART[g[1]] === slug); }).map(event) };
  },
  // Escudos inventados: un escudo con dos franjas y una inicial
  crest: function (i) { var a = '#' + KIT[(i + 5) % 12], b = '#' + KIT[(i + 7) % 12]; return '<svg xmlns="http://www.w3.org/2000/svg" width="240" height="240"><path id="e" d="M30 24h180v96c0 54-42 84-90 104-48-20-90-50-90-104z" fill="' + a + '" stroke="#f4efe6" stroke-width="12"/><path d="M96 30h48v186l-24 8-24-8z" fill="' + b + '"/><circle cx="120" cy="112" r="38" fill="#f4efe6"/><text x="120" y="128" font-family="sans-serif" font-weight="700" font-size="46" text-anchor="middle" fill="#222">' + TEAMS[i].charAt(0) + '</text></svg>'; },
  // La guía de «Costa Deportes» y de un par de canales más
  guide: function (id) { var x = { 2: [0, 'LaLiga: Costa - Ribeira'], 14: [0, 'LaLiga: Costa - Ribeira'], 26: [1, 'Fútbol: R. Fisterra vs At. Marea (Real Fisterra - Atlético Marea)'], 38: [3, 'Premier: Faro - Sporting Duna'] }[id], g, k; if (!x) return null; g = L[x[0]]; k = now + g[4] * MIN;
    return [[k - 190 * MIN, k - 10 * MIN, 'Previa: ' + TEAMS[g[2]] + ' y ' + TEAMS[g[3]]], [k - 10 * MIN, k + 115 * MIN, x[1]], [k + 115 * MIN, k + 200 * MIN, 'Informativo de la tarde']].map(function (p) { return { title: D.b64(p[2]), description: '', start_timestamp: String(p[0] / 1000), stop_timestamp: String(p[1] / 1000) }; }); }
};
