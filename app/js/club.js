/* VINIPTV · fichas de clubes y jugadores: plantilla, alineaciones, estadísticas, toda la carrera, fotos y buscador.
   Mismas reglas que android/…/data/Club.kt y History.kt. Las pantallas van en sheets.js. */
(function (F) {
  'use strict';
  var foot = F.foot, E = foot.espn, get = E.get, arr = E.arr, str = E.str, int = E.int, team = E.read, MIN = 6e4, HOUR = 36e5, ES = 'lang=es&region=es', enc = encodeURIComponent, BLANK = foot.NOWHERE = { slug: '', id: '', n: '' };
  var SITE = 'https://site.api.espn.com/apis/site/v2/sports/soccer', WEB = 'https://site.web.api.espn.com/apis/common/v3/sports/soccer', CORE = 'https://sports.core.api.espn.com';
  function num(o, k) { return int(str(o, k)) || 0; }
  function has(o, k) { return Object.prototype.hasOwnProperty.call(o, k); }
  /* Chromium 47 desordena las listas largas con valores iguales */
  function sorted(l, cmp) { return l.map(function (x, i) { return [x, i]; }).sort(function (a, b) { return cmp(a[0], b[0]) || a[1] - b[1]; }).map(function (x) { return x[0]; }); }
  function uniq(l, key) { var s = {}; return l.filter(function (x) { var k = key ? key(x) : x; return !s[k] && (s[k] = 1); }); }
  var MONTHS = 'ene feb mar abr may jun jul ago sep oct nov dic'.split(' ');
  /* «24 ene», «20 dic 1998» y «Domingo 3» si es de estos días */
  foot.dayMonth = function (ms) { var d = new Date(ms); return d.getDate() + ' ' + MONTHS[d.getMonth()]; };
  foot.longDate = function (s) { var p = s.slice(0, 10).split('-').map(Number); return p.length === 3 && p[1] >= 1 && p[1] <= 12 && p[2] ? p[2] + ' ' + MONTHS[p[1] - 1] + ' ' + p[0] : ''; };
  foot.soonDay = function (ms) { return Math.abs(ms - Date.now()) < 6 * 864e5 ? F.dayName(ms) : foot.dayMonth(ms); };
  foot.many = function (n, a, b) { return F.num(n) + ' ' + (n === 1 ? a : b); };
  function dec(v) { return v.toFixed(1).replace('.', ','); }

  /* ---- Direcciones ---- */
  /* Sin el año, de algunas ligas no llega nada. La alineación va sin idioma: en español cambian las siglas de las posiciones */
  E.roster = function (slug, id) { return SITE + '/' + slug + '/teams/' + id + '/roster?' + ES; };
  E.games = function (id, year, next) { return SITE + '/all/teams/' + id + '/schedule?' + (year ? 'season=' + year + '&' : '') + (next ? 'fixture=true&' : '') + ES; };
  E.teamStats = function (slug, id, year) { return CORE + '/v2/sports/soccer/leagues/' + slug + '/seasons/' + year + '/types/1/teams/' + id + '/statistics'; };
  E.summary = function (id) { return SITE + '/all/summary?event=' + id; };
  E.careerOf = function (slug, id) { return WEB + '/' + (slug || 'all') + '/athletes/' + id + '/overview?' + ES; };
  E.pastOf = function (slug, id) { return WEB + '/' + (slug || 'all') + '/athletes/' + id + '/bio?' + ES; };
  E.personOf = function (id) { return CORE + '/v2/sports/soccer/athletes/' + id + '?' + ES; };
  E.manStats = function (slug, id, year) { return CORE + '/v2/sports/soccer/leagues/' + slug + '/seasons/' + year + '/types/1/athletes/' + id + '/statistics'; };
  E.seekMen = function (q) { return E.seek(q).replace('type=team', 'type=player'); };
  E.log = function (id) { return CORE + '/v2/sports/soccer/athletes/' + id + '/statisticslog'; };
  /* Todas las temporadas de una competición de una vez. Si una tiene varias fases (la MLS) o cambió de equipo a mitad, solo trae la última: entonces, E.part */
  E.seasons = function (slug, id) { return CORE + '/v3/sports/soccer/' + slug + '/athletes/' + id + '/statisticslog?enable=statistics&limit=100'; };
  E.part = function (p, id) { return CORE + '/v2/sports/soccer/leagues/' + p.slug + '/seasons/' + p.year + '/types/' + p.type + '/teams/' + p.team + '/athletes/' + id + '/statistics/1'; };
  E.league = function (slug) { return CORE + '/v2/sports/soccer/leagues/' + slug + '?' + ES; };

  /* ---- Nombres de competiciones ---- */
  /* ESPN mezcla idiomas y a veces se equivoca de identificador, así que manda el nombre */
  var COMP = [
    [/women.*champions/, 'Champions femenina'], [/women.*europa/, 'Europa Cup femenina'], [/wwc qual|women.*world cup qual/, 'Clasificación Mundial femenino'], [/women.*world cup/, 'Mundial femenino'], [/women.*(friendly|nations)|amistoso.*femenino/, 'Selección femenina'],
    [/(under-|u-?|sub-)21.*(friendly|amistoso)|amistoso.*sub-21/, 'Amistosos sub-21'], [/euro.* (u|sub-)19/, 'Eurocopa sub-19'], [/euro.* (u|sub-)21/, 'Eurocopa sub-21'], [/(copa mundial|world cup).* ?(u-?|sub-)(17|20)/, 'Mundial juvenil'], [/u20 intercontinental/, 'Intercontinental sub-20'],
    [/intercontinental/, 'Intercontinental'], [/^(uefa )?champions league$/, 'Champions League'], [/^(uefa )?europa league$|liga europa/, 'Europa League'], [/conference league/, 'Conference League'], [/^(uefa )?nations league$|liga de naciones/, 'Liga de Naciones'],
    [/world cup qual|clasificación.*mundial/, 'Clasificación Mundial'], [/club world cup|mundial de clubes/, 'Mundial de Clubes'], [/fifa world cup|^copa mundial/, 'Mundial'], [/friendly|amistoso/, 'Amistosos'], [/uefa super cup|supercopa de (la uefa|europa)/, 'Supercopa de Europa'],
    [/laliga 2|segunda división de españa/, 'LaLiga 2'], [/laliga/, 'LaLiga'], [/spanish liga f|^liga f$/, 'Liga F'], [/copa de la reina/, 'Copa de la Reina'], [/copa del rey/, 'Copa del Rey'], [/spanish super|supercopa de españa/, 'Supercopa de España'],
    [/english premier|liga premier|^premier league$/, 'Premier League'], [/carabao/, 'Copa de la Liga inglesa'], [/community shield/, 'Community Shield'], [/italian serie a|^serie a$/, 'Serie A'], [/(italian|^) ?serie b|serie b de italia/, 'Serie B'], [/coppa italia/, 'Copa de Italia'],
    [/supercoppa|supercopa de italia/, 'Supercopa de Italia'], [/2\. bundesliga/, '2. Bundesliga'], [/bundesliga/, 'Bundesliga'], [/german cup/, 'Copa de Alemania'], [/german super/, 'Supercopa de Alemania'], [/ligue 1/, 'Ligue 1'], [/ligue 2/, 'Ligue 2'], [/coupe de france/, 'Copa de Francia'],
    [/french super/, 'Supercopa de Francia'], [/liga portugal|portuguese (primeira )?liga/, 'Liga portuguesa'], [/eredivisie/, 'Liga neerlandesa'], [/^mls$|major league soccer/, 'MLS'], [/open cup/, 'US Open Cup'], [/brasil.* b$/, 'Serie B de Brasil'], [/copa do bra/, 'Copa de Brasil'],
    [/afcon qual|africa cup.*qual/, 'Clasificación Copa África'], [/africa cup/, 'Copa África']
  ];
  var NAMES = [
    [/^fifa\.worldq|^fifa\.wcq/, 'Clasificación Mundial'], [/^fifa\.wworldq|^fifa\.wwcq/, 'Clasificación Mundial femenino'], [/^fifa\.friendly/, 'Amistosos'], [/olympicsq/, 'Preolímpico'], [/olympics/, 'Juegos Olímpicos'], [/^fifa\.confed/, 'Copa Confederaciones'],
    [/^fifa\.intercontinental/, 'Intercontinental'], [/shebelieves/, 'SheBelieves Cup'], [/arnold/, 'Arnold Clark Cup'], [/finalissima/, 'Finalissima'], [/^uefa\.euroq/, 'Clasificación Eurocopa'], [/^uefa\.weuroq/, 'Clasificación Eurocopa femenina'], [/^uefa\.weuro/, 'Eurocopa femenina'],
    [/^uefa\.w\.nations/, 'Liga de Naciones femenina'], [/^uefa\.w\.europa/, 'Europa Cup femenina'], [/^uefa\.uefa/, 'Copa de la UEFA'], [/^uefa\.champions_qual/, 'Previa de Champions'], [/^uefa\.wchampions_qual/, 'Previa de Champions femenina'], [/^uefa\.europa_qual/, 'Previa de Europa League'],
    [/^uefa\.europa\.conf_qual/, 'Previa de Conference League'], [/^esp\.copa_de_la_reina/, 'Copa de la Reina'], [/^eng\.charity/, 'Community Shield'], [/^eng\.trophy/, 'EFL Trophy'], [/^eng\.3/, 'League One'], [/^eng\.4/, 'League Two'], [/^eng\.5/, 'National League'],
    [/^eng\.w\.1/, 'Liga inglesa femenina'], [/^eng\.w\.fa/, 'FA Cup femenina'], [/^eng\.w\.league/, 'Copa de la Liga femenina'], [/^fra\.2/, 'Ligue 2'], [/^fra\.w\.1/, 'Liga francesa femenina'], [/coupe_de_la_ligue/, 'Copa de la Liga francesa'], [/^fra\.super/, 'Supercopa de Francia'],
    [/^ita\.2/, 'Serie B'], [/^ita\.super/, 'Supercopa de Italia'], [/^ger\.2$/, '2. Bundesliga'], [/^ger\.super/, 'Supercopa de Alemania'], [/^por\.taca/, 'Copa de Portugal'], [/^ned\.2/, 'Segunda neerlandesa'], [/^ned\.cup/, 'Copa neerlandesa'], [/^ned\.super/, 'Supercopa neerlandesa'],
    [/^bel\.1/, 'Liga belga'], [/^gre\.1/, 'Liga griega'], [/^sui\.1/, 'Liga suiza'], [/^aut\.1/, 'Liga austriaca'], [/^den\.1/, 'Liga danesa'], [/^swe\.1$/, 'Liga sueca'], [/^nor\.1$/, 'Liga noruega'], [/^rus\.1$/, 'Liga rusa'], [/^cyp\.1/, 'Liga chipriota'], [/promotion|playoff/, 'Promoción'],
    [/^usa\.open/, 'US Open Cup'], [/^usa\.nwsl$/, 'NWSL'], [/^concacaf\.leagues\.cup/, 'Leagues Cup'], [/^campeones/, 'Campeones Cup'], [/^concacaf\.champions/, 'Champions de la Concacaf'], [/^concacaf\.gold/, 'Copa Oro'], [/^conmebol\.recopa/, 'Recopa Sudamericana'], [/^arg\.copa/, 'Copa argentina'],
    [/^chi\.1$/, 'Liga chilena'], [/^col\.1$/, 'Liga colombiana'], [/^uru\.1$/, 'Liga uruguaya'], [/^par\.1$/, 'Liga paraguaya'], [/^per\.1$/, 'Liga peruana'], [/^ecu\.1$/, 'Liga ecuatoriana'], [/^ven\.1$/, 'Liga venezolana'], [/^bol\.1$/, 'Liga boliviana'], [/^bra\.2/, 'Serie B de Brasil'],
    [/camp\.paulista/, 'Campeonato Paulista'], [/camp\.carioca/, 'Campeonato Carioca'], [/camp\.gaucho/, 'Campeonato Gaúcho'], [/camp\.mineiro/, 'Campeonato Mineiro'], [/^caf\.nations_qual/, 'Clasificación Copa África'], [/^caf\.nations/, 'Copa África'], [/^afc\.asian/, 'Copa Asia'],
    [/^afc\.champions/, 'Champions asiática'], [/^ksa\.kings/, 'Copa saudí'], [/^jpn\.1/, 'Liga japonesa'], [/^aus\.1/, 'Liga australiana']
  ];
  function named(l, s) { for (var i = 0; i < l.length; i++) if (l[i][0].test(s)) return l[i][1]; return ''; }
  E.compName = function (slug, n) { var x = n.replace(/^\d{4}(-\d{2,4})? /, ''), c = foot.comp(slug); return named(COMP, x.toLowerCase()) || c && c.n || x; };
  /* Vacío si hay que preguntarlo */
  E.name = function (slug) { var c = foot.comp(slug); return named(NAMES, slug) || c && c.n || ''; };
  E.women = function (slug) { return /\.w\.|reina|wchampions|women|wwc|nwsl/.test(slug); };
  /* La liga en la que juega un equipo */
  E.homeOf = function (j) { var l = j.team && j.team.defaultLeague, s = str(l, 'slug'); return !s ? null : foot.comp(s) || { slug: s, id: str(l, 'id'), n: E.name(s) || E.compName(s, str(l, 'name')), women: E.women(s) }; };

  /* ---- Un club ---- */
  var ROLE = foot.ROLE = [['Porteros', 'Porteras', 'Portero', 'Portera'], ['Defensas', 'Defensas', 'Defensa', 'Defensa'], ['Centrocampistas', 'Centrocampistas', 'Centrocampista', 'Centrocampista'], ['Delanteros', 'Delanteras', 'Delantero', 'Delantera']];
  foot.role = function (r, women) { return ROLE[r][women ? 3 : 2]; };
  function role(a) { var i = ['Goalkeeper', 'Defender', 'Midfielder'].indexOf(str(a.position, 'name')); return i < 0 ? 3 : i; }
  function flag(a) { var u = str(a.flag, 'href'), i = u.indexOf('/i/teamlogos/'); return i < 0 ? u : 'https://a.espncdn.com/combiner/i?img=' + u.slice(i).split('?')[0] + '&w=60&h=60'; }
  /* st: lo que lleva esta temporada; nulo si ESPN no lo sabe */
  function player(a, st) { var n = str(a, 'displayName'), l = str(a, 'citizenship'); return { id: str(a, 'id'), n: n, s: str(a, 'shortName') || n, num: str(a, 'jersey'), role: role(a), age: num(a, 'age'), land: l === 'USA' ? 'Estados Unidos' : l, flag: flag(a), st: st || null }; }
  /* Todas las cifras de una respuesta, juntas */
  E.stats = function (j) { var o = {}; arr(j && j.splits && j.splits.categories).forEach(function (c) { arr(c.stats).forEach(function (s) { var v = parseFloat(str(s, 'value')); if (!isNaN(v)) o[str(s, 'name')] = v; }); }); return o; };
  E.squad = function (j) {
    var s = j.season, m = /^\d{4}(-\d\d)?/.exec(str(s, 'displayName', 'name')), l = arr(j.athletes).filter(function (a) { return str(a, 'displayName'); }).map(function (a) { var st = E.stats(a.statistics), k = Object.keys(st); k.forEach(function (x) { st[x] = int(st[x]); }); return player(a, k.length ? st : null); });
    return { year: str(s, 'year'), season: m ? m[0] : str(s, 'year'), l: sorted(l, function (a, b) { return a.role - b.role || (parseInt(a.num, 10) || 999) - (parseInt(b.num, 10) || 999); }) };
  };
  /* Cómo le fue a un equipo: 1 ganó, 0 empató, -1 perdió; nulo si no se sabe. En los penaltis gana quien los gana */
  foot.result = function (x, id) { var s = x.score, k = x.home.id === id ? 1 : -1, d; if (!s) return null; d = s[0] - s[1] || (x.pens ? x.pens[0] - x.pens[1] : 0); return d ? (d * k > 0 ? 1 : -1) : 0; };
  foot.rival = function (x, id) { return x.home.id === id ? x.away : x.home; };
  /* Los partidos cuya alineación puede interesar: el que se juega o está a punto, y los últimos */
  foot.shown = function (g, now) { return g.next.filter(function (x) { return x.state === 'live' || x.state === 'next' && !foot.off(x) && x.at - now >= -3 * HOUR && x.at - now <= 75 * MIN; }).slice(0, 1).concat(g.done.filter(function (x) { return !foot.off(x) && x.score; }).slice(0, 8)); };

  /* ---- Alineación ---- */
  var DEPTH = { G: 0, SW: 9, CD: 10, D: 10, LB: 12, RB: 12, LWB: 18, RWB: 18, DM: 20, LDM: 20, RDM: 20, AM: 40, LAM: 40, RAM: 40, LCF: 45, RCF: 45, SS: 45, LF: 47, RF: 47, LW: 47, RW: 47, F: 50, CF: 50, S: 50, ST: 50 };
  function depth(p) { p = p.split('-')[0]; return has(DEPTH, p) ? DEPTH[p] : 30; }
  function wing(p) { return /-L$/.test(p) ? -1 : /-R$/.test(p) ? 1 : p.charAt(0) === 'L' ? -2 : p.charAt(0) === 'R' ? 2 : 0; }
  /* Los titulares por líneas, del portero a los delanteros, y cada una de izquierda a derecha. El dibujo dice cuántos hay en cada línea; si no cuadra, manda la posición de cada uno */
  foot.rows = function (form, men) {
    var k = sorted(men, function (a, b) { return depth(a.pos) - depth(b.pos); }), out = k.filter(function (m) { return m.pos !== 'G'; }), n = form.split('-').map(function (x) { return parseInt(x, 10); }).filter(function (x) { return x > 0; }), i = 0, r = [], by = {}, sum = n.reduce(function (a, b) { return a + b; }, 0);
    if (n.length && sum === out.length) n.forEach(function (c) { r.push(out.slice(i, i + c)); i += c; });
    else out.forEach(function (m) { var d = Math.floor((depth(m.pos) + 4) / 10); if (!by[d]) r.push(by[d] = []); by[d].push(m); });
    return [k.filter(function (m) { return m.pos === 'G'; })].concat(r).filter(function (l) { return l.length; }).map(function (l) { return sorted(l, function (a, b) { return wing(a.pos) - wing(b.pos); }); });
  };
  /* Nula si aún no se sabe */
  E.lineup = function (j, id) {
    var r = arr(j.rosters).filter(function (x) { return str(x.team, 'id') === id; })[0], men; if (!r) return null;
    men = arr(r.roster).map(function (p) {
      var a = p.athlete || {}, st = {}, w = p.subbedIn ? p.subbedInFor : p.subbedOutFor, n = str(a, 'shortName', 'displayName'); arr(p.stats).forEach(function (s) { st[str(s, 'name')] = num(s, 'value'); });
      return { id: str(a, 'id'), n: n, short: n.indexOf('. ') < 0 ? n : n.slice(n.indexOf('. ') + 2), num: str(p, 'jersey'), pos: str(p.position, 'abbreviation'), starter: !!p.starter, came: !!p.subbedIn, left: !!p.subbedOut, swap: str(w && w.athlete, 'displayName'), goals: st.totalGoals || 0, yellow: st.yellowCards > 0, red: st.redCards > 0 };
    }).filter(function (m) { return m.n; });
    var on = men.filter(function (m) { return m.starter; }), form = str(r, 'formation'); if (on.length < 7) return null;
    return { form: form, men: men, rows: foot.rows(form, on), came: men.filter(function (m) { return m.came; }), bench: men.filter(function (m) { return !m.starter && !m.came; }) };
  };

  /* ---- Un jugador ---- */
  foot.land = function (t) { return t.logo.indexOf('/countries/') >= 0; };
  function pairs(names, v) { var o = {}; arr(v).forEach(function (x, i) { if (i < names.length && /^-?\d+$/.test(String(x))) o[names[i]] = +x; }); return o; }
  /* splits: lo de cada competición, primero su club · last: últimos partidos */
  E.career = function (j, id) {
    var s = j.statistics || {}, names = arr(s.names).map(String), teams = {}, f = arr(s.filters).filter(function (x) { return str(x, 'name') === 'team'; })[0], g = j.gameLog || {}, last = []; arr(f && f.options).forEach(function (x) { teams[str(x, 'value')] = str(x, 'displayValue'); });
    var splits = arr(s.splits).map(function (x) { var t = str(x, 'teamId'); return { n: E.compName(str(x, 'leagueSlug'), str(x, 'displayName')), team: t === id ? '' : teams[t] || '', my: t === id, st: pairs(names, x.stats) }; });
    arr(g.statistics).forEach(function (b) { arr(b.events).forEach(function (e) {
      var x = (g.events || {})[str(e, 'eventId')], r; if (!x) return; r = str(x, 'gameResult').toUpperCase();
      last.push({ id: str(x, 'id'), at: E.date(str(x, 'gameDate')), comp: E.compName('', str(x, 'leagueName', 'leagueShortName')), rival: team(x.opponent), score: str(x, 'homeTeamScore') + '–' + str(x, 'awayTeamScore'), res: r === 'G' || r === 'W' ? 1 : r === 'P' || r === 'L' ? -1 : 0, started: /^(Tit|Sta)/.test(String(arr(e.stats)[0])), st: pairs(arr(b.names).map(String), e.stats) });
    }); });
    return { splits: splits.filter(function (x) { return x.my; }).concat(splits.filter(function (x) { return !x.my; })), last: sorted(uniq(last, function (x) { return x.id; }), function (a, b) { return b.at - a.at; }) };
  };
  /* Los años llegan por temporadas sueltas: las seguidas se juntan */
  E.years = function (s) {
    var r = [], re = /(\d{4})-(\d{4}|[A-Z]+)/g, m, l = [], t; s = s.replace(/ /g, ''); while ((m = re.exec(s))) l.push([+m[1], parseInt(m[2], 10) || 9999]);
    sorted(l, function (a, b) { return a[0] - b[0]; }).forEach(function (x) { var p = r[r.length - 1]; if (p && x[0] <= p[1] + 1) p[1] = Math.max(p[1], x[1]); else r.push(x); });
    t = r.map(function (x) { return x[1] === 9999 ? 'desde ' + x[0] : x[0] === x[1] ? String(x[0]) : x[0] + '–' + x[1]; }).join(', '); return t.charAt(0).toUpperCase() + t.slice(1);
  };
  /* Las selecciones juveniles llegan en inglés: toman el nombre de la absoluta, que lleva la misma bandera */
  E.past = function (j) {
    var re = / (?:U|Sub[ -]?)(\d\d)$/, l = arr(j.teamHistory).map(function (t) { return { team: team(t), years: E.years(str(t, 'seasons')) }; }).filter(function (x) { return x.team.n; }), names = l.map(function (x) { return x.team.n; });
    l.forEach(function (x, i) { var u = re.exec(names[i]), top; if (!u) return; top = foot.land(x.team) && l.filter(function (y, k) { return y.team.logo === x.team.logo && !re.test(names[k]); })[0]; x.team.n = (top ? top.team.n : names[i].slice(0, u.index)) + ' sub-' + u[1]; });
    return l;
  };
  E.person = function (j) { return { n: str(j, 'displayName'), born: foot.longDate(str(j, 'dateOfBirth')), tall: str(j, 'displayHeight').replace('.', ','), weight: str(j, 'displayWeight') }; };
  /* Los que encuentra el buscador. women: juega en un equipo femenino, que se llama igual que el masculino */
  E.men = function (j) {
    return uniq(arr(j.items).filter(function (a) { return str(a, 'sport') === 'soccer' && str(a, 'type') === 'player'; }).map(function (a) { return { who: player(a), team: team((arr(a.teamRelationships)[0] || {}).core), women: E.women(str(a, 'defaultLeagueSlug').toLowerCase()) }; }).filter(function (f) { return f.who.n && f.team.id; }), function (f) { return f.who.id; });
  };
  /* Los que mejor casan con lo escrito, los primeros: la palabra entera, luego como empieza */
  foot.best = function (l, q) {
    var ask = F.norm(q).split(' ').filter(Boolean);
    return sorted(l.map(function (f) { var w = F.norm(f.who.n).split(/[ \-']/); f.rank = !ask.length ? 3 : Math.max.apply(null, ask.map(function (a) { return w.indexOf(a) >= 0 ? 0 : w.some(function (x) { return x.indexOf(a) === 0; }) ? 1 : w.some(function (x) { return x.indexOf(a) >= 0; }) ? 2 : 3; })); return f; }), function (a, b) { return a.rank - b.rank; });
  };
  /* El jugador con lo que dice su propia ficha, y el número de su club: el buscador a veces da la selección */
  E.whole = function (j, x) { var w = player(j), m = /\/teams\/(\d+)/.exec(str(j.defaultTeam, '$ref')); w.id = x.id; w.n = w.n || x.n; w.s = w.s || x.s; w.num = w.num || x.num; w.flag = w.flag || x.flag; return { who: w, team: m ? m[1] : '' }; };

  /* ---- Cifras ---- */
  /* n: nombre · v: valor · note: aclaración · part: de 0 a 1 si es un porcentaje. some: callar lo que esté a cero, que en muchas ligas es que no se sabe */
  function Sums(m, some) {
    var s = this, pj = m.appearances || 0; s.pj = pj;
    s.i = function (k) { var v = has(m, k) ? int(m[k]) : null; return v === null || some && v <= 0 ? null : v; };
    s.pc = function (n, a, note) { return { n: n, v: dec(a * 100).replace(/,0$/, '') + ' %', note: note || '', part: a }; };
    s.total = function (n, k, once) { var v = s.i(k); return v === null ? null : { n: n, v: F.num(v), note: !once && v > 0 ? dec(v / pj) + ' por partido' : '' }; };
    s.part = function (n, a, b) { return m[b] > 0 && has(m, a) ? s.pc(n, F.clamp(m[a] / m[b], 0, 1), F.num(int(m[a])) + ' de ' + F.num(int(m[b]))) : null; };
    s.of = function (n, a, b) { var v = int(m[b] || 0); return v > 0 ? { n: n, v: int(m[a] || 0) + ' de ' + v, note: '' } : null; };
  }
  function tidy(l) { return l.map(function (g) { return [g[0], g[1].filter(Boolean)]; }).filter(function (g) { return g[1].length; }); }
  /* Las de un equipo, por apartados y con solo lo que se sabe */
  foot.figures = function (m) {
    var s = new Sums(m, false), t = s.total, p = s.part; if (s.pj < 1) return [];
    return tidy([['Ataque', [t('Goles', 'totalGoals'), m.avgExpectedGoals > 0 ? { n: 'Goles esperados', v: dec(m.avgExpectedGoals), note: 'por partido' } : null, t('Tiros', 'totalShots'), p('Tiros a puerta', 'shotsOnTarget', 'totalShots'), t('Ocasiones claras', 'bigChanceCreated'), t('Asistencias', 'goalAssists', true), t('Goles de cabeza', 'headedGoals', true), s.of('Penaltis marcados', 'penaltyKickGoals', 'penaltyKickShots'), t('Tiros al palo', 'shotsOnPost', true)]],
      ['Juego', [m.possessionPct > 0 ? s.pc('Posesión', m.possessionPct / 100) : null, p('Pases acertados', 'accuratePasses', 'totalPasses'), p('Balones largos acertados', 'accurateLongBalls', 'totalLongBalls'), p('Centros acertados', 'accurateCrosses', 'totalCrosses'), t('Córners', 'wonCorners')]],
      ['Defensa', [t('Goles en contra', 'goalsConceded'), t('Porterías a cero', 'cleanSheet', true), t('Paradas', 'saves'), p('Entradas ganadas', 'effectiveTackles', 'totalTackles'), p('Duelos ganados', 'duelsWon', 'duels'), t('Intercepciones', 'interceptions'), t('Despejes', 'totalClearance'), t('Recuperaciones', 'recoveries')]],
      ['Disciplina', [t('Faltas', 'foulsCommitted'), t('Tarjetas amarillas', 'yellowCards'), t('Tarjetas rojas', 'redCards', true), t('Fueras de juego', 'offsides')]]]);
  };
  /* Las de un jugador. Lo que está a cero no se enseña */
  foot.manFigures = function (m, r) {
    var s = new Sums(m, true), t = s.total, p = s.part, g = s.i('totalGoals'), mins = s.i('minutes'); if (s.pj < 1) return [];
    return tidy([['Portería', r ? [] : [t('Paradas', 'saves'), t('Goles en contra', 'goalsConceded'), t('Porterías a cero', 'cleanSheet', true), s.of('Penaltis parados', 'penaltyKicksSaved', 'penaltyKicksFaced')]],
      ['Ataque', [g !== null ? { n: 'Goles', v: F.num(g), note: mins !== null ? 'Uno cada ' + F.num(Math.floor(mins / g)) + ' minutos' : '' } : null, t('Asistencias', 'goalAssists', true), t('Tiros', 'totalShots'), p('Tiros a puerta', 'shotsOnTarget', 'totalShots'), t('Toques en el área rival', 'touchesInOppBox'), t('Goles de cabeza', 'headedGoals', true), s.of('Penaltis marcados', 'penaltyKickGoals', 'penaltyKickShots'), t('Tiros al palo', 'shotsOnPost', true)]],
      ['Juego', [t('Toques', 'touches'), p('Pases acertados', 'accuratePasses', 'totalPasses'), t('Pases que acaban en tiro', 'shotAssists'), t('Ocasiones claras creadas', 'bigChanceCreated', true), p('Balones largos acertados', 'accurateLongBalls', 'totalLongBalls'), p('Centros acertados', 'accurateCrosses', 'totalCrosses')]],
      ['Defensa', [p('Duelos ganados', 'duelsWon', 'duels'), p('Entradas ganadas', 'effectiveTackles', 'totalTackles'), t('Intercepciones', 'interceptions'), t('Despejes', 'totalClearance'), t('Recuperaciones', 'recoveries')]],
      ['Disciplina', [t('Faltas cometidas', 'foulsCommitted'), t('Faltas recibidas', 'foulsSuffered'), t('Tarjetas amarillas', 'yellowCards', true), t('Tarjetas rojas', 'redCards', true), t('Fueras de juego', 'offsides')]]]);
  };

  /* ---- Toda la carrera ---- */
  /* ESPN la da en trozos: una competición, una temporada y un equipo. Los amistosos de club y los trofeos de verano no cuentan */
  var KEYS = ['appearances', 'starts', 'minutes', 'totalGoals', 'goalAssists', 'yellowCards', 'redCards', 'saves', 'goalsConceded', 'cleanSheet'];
  var FUN = /^club\.friendly|^friendly\.|^nonfifa|gamper|world_challenge|champs_cup|football_challenge|club_challenge|u20\.intercontinental/, YOUNG = /u1[5-9]|u2[0-3]|toulon/, NATURAL = /^(usa|bra|arg|chi|uru|par|per|col|ven|ecu|bol|nor|swe|jpn|chn|can|kor|fin|irl)\./;
  E.parts = function (j) {
    var o = []; arr(j.entries).forEach(function (e) { arr(e.statistics).forEach(function (s) { var m = str(s, 'type') === 'team' && /leagues\/([^\/]+)\/seasons\/(\d+)\/types\/(\d+)\/teams\/(\d+)\/athletes\//.exec(str(s.statistics, '$ref')); if (m && !FUN.test(m[1])) o.push({ slug: m[1], year: +m[2], type: m[3], team: m[4] }); }); });
    return uniq(o, function (p) { return [p.slug, p.year, p.type, p.team].join('/'); });
  };
  function only(m) { var o = {}; KEYS.forEach(function (k) { if (has(m, k)) o[k] = int(m[k]) || 0; }); return o; }
  E.yearsOf = function (j) {
    var o = {}; arr(j.items).forEach(function (x) { var y = str(x, 'id'), t = x.statistics && x.statistics.total || {}, m = {}; Object.keys(t).forEach(function (g) { Object.keys(t[g] || {}).forEach(function (k) { var v = parseFloat(str(t[g][k], 'value')); if (!isNaN(v)) m[k] = v; }); }); m = only(m); if (/^\d+$/.test(y) && Object.keys(m).length) o[y] = m; }); return o;
  };
  /* legs: [{slug, year, team, st}] · names: las competiciones que E.name no conoce · more: equipos que faltan en past.
     Da los totales, los equipos (con sus años y también los juveniles), las temporadas en clubes y las competiciones */
  foot.build = function (legs, past, more, names) {
    var teams = uniq(past.map(function (x) { return x.team; }).concat(more || []), function (t) { return t.id; }), who = {}, order = {}, years = {}, by = {}, nat = {}, seas = [], sk = {}, comps = [], ck = {}, top; names = names || {};
    teams.forEach(function (t, i) { who[t.id] = t; order[t.id] = i; }); past.forEach(function (x) { years[x.team.id] = x.years; });
    function sum(l) { var o = {}; l.forEach(function (g) { Object.keys(g.st).forEach(function (k) { o[k] = (o[k] || 0) + g.st[k]; }); }); return o; }
    function played(x) { return x.st.appearances > 0; }
    legs.forEach(function (g) { (by[g.team] = by[g.team] || []).push(g); if (NATURAL.test(g.slug)) nat[g.team] = 1; });
    top = legs.filter(function (g) { var t = who[g.team]; return !YOUNG.test(g.slug) && !(t && / sub-\d\d$/.test(t.n)); });
    /* En las selecciones, el año que da ESPN es el de la competición, no el del partido: no valdría como temporada */
    top.forEach(function (g) {
      var t = who[g.team], k = g.year + '/' + g.team, n = E.name(g.slug) || names[g.slug] || 'Otras'; if (!(t && foot.land(t))) { if (!sk[k]) seas.push(sk[k] = { y: g.year, t: g.team, l: [] }); sk[k].l.push(g); }
      if (!ck[n]) comps.push(ck[n] = { n: n, l: [] }); ck[n].l.push(g);
    });
    function at(t) { return has(order, t) ? order[t] : 99; }
    var all = { n: '', st: sum(top) }, r = { all: all, teams: teams.map(function (t) { return { n: t.n, team: t, years: years[t.id] || '', st: by[t.id] ? sum(by[t.id]) : null }; }),
      seasons: sorted(seas, function (a, b) { return b.y - a.y || at(a.t) - at(b.t); }).map(function (s) { return { n: nat[s.t] ? String(s.y) : s.y + '-' + F.p2((s.y + 1) % 100), team: who[s.t], st: sum(s.l) }; }).filter(played),
      comps: sorted(comps.map(function (c) { return { n: c.n, st: sum(c.l) }; }).filter(played), function (a, b) { return b.st.appearances - a.st.appearances; }) };
    r.empty = !all.st.appearances && !r.teams.some(function (t) { return t.st && t.st.appearances > 0; }); return r;
  };

  /* ---- Pedir los datos ---- */
  var kept = {}, keys = [];
  /* Lo pedido vale ms; si al volver a pedirlo falla, se queda lo que había */
  function once(url, ms, read, key) {
    key = key || url; var old = kept[key]; if (old && Date.now() - old.at < ms) return Promise.resolve(old.v);
    return get(url).then(function (j) { var v = read(j), i = keys.indexOf(key); if (i >= 0) keys.splice(i, 1); keys.push(key); kept[key] = { at: Date.now(), v: v }; while (keys.length > 200) delete kept[keys.shift()]; return v; }, function (e) { if (old) return old.v; throw e; });
  }
  function soft(p, v) { return p.then(null, function () { return v; }); }
  function whole(id) { return soft(once(E.team(id), 24 * HOUR, E.oneTeam), null); }
  function copy(t, more) { var o = {}, k; for (k in t) o[k] = t[k]; for (k in more) o[k] = more[k]; return o; }
  /* El mismo equipo con sus colores, que ni el calendario ni la clasificación traen */
  foot.dyed = function (t) { return t.c ? Promise.resolve(t) : whole(t.id).then(function (w) { return w ? copy(t, { c: w.c, alt: w.alt }) : t; }); };
  foot.squad = function (t, c) { return once(E.roster(c.slug, t.id), HOUR, E.squad); };
  foot.numbers = function (t, c, year) { return once(E.teamStats(c.slug, t.id, year), HOUR, E.stats); };
  /* done, lo último primero; next, lo más cercano primero */
  foot.games = function (t, year) {
    return Promise.all([false, true].map(function (n) { return once(E.games(t.id, year, n), 55e3, E.matches); })).then(function (r) {
      var l = uniq(r[0].concat(r[1]), function (x) { return x.id; }), next = sorted(l.filter(function (x) { return x.state !== 'done'; }), function (a, b) { return a.at - b.at; }), g = { done: sorted(l.filter(function (x) { return x.state === 'done'; }), function (a, b) { return b.at - a.at; }), next: next }, i, x;
      for (i = 0; i < next.length && foot.off(next[i]); i++); x = next[i]; if (!x) return g;
      return Promise.all([foot.dyed(x.home), foot.dyed(x.away)]).then(function (k) { next[i] = copy(x, { home: k[0], away: k[1] }); return g; });
    });
  };
  /* Nula si el partido no la tiene o aún no se ha publicado */
  foot.lineup = function (x, t) { return once(E.summary(x.id), x.state === 'done' ? 6 * HOUR : 55e3, function (j) { return E.lineup(j, t.id); }, x.id + '/' + t.id); };
  foot.manNumbers = function (x, c, year) { return once(E.manStats(c.slug, x.id, year), HOUR, E.stats); };
  /* Aquí las selecciones vienen en inglés */
  foot.career = function (x, t, c) { return once(E.careerOf(c.slug, x.id), 10 * MIN, function (j) { return E.career(j, t.id); }, x.id + '/' + t.id + '/' + c.slug).then(function (k) { return Promise.all(k.last.map(function (g) { return !foot.land(g.rival) ? g : whole(g.rival.id).then(function (w) { return w ? copy(g, { rival: copy(w, { logo: g.rival.logo }) }) : g; }); })).then(function (l) { return { splits: k.splits, last: l }; }); }); };
  foot.person = function (x) { return once(E.personOf(x.id), 24 * HOUR, E.person); };
  /* Si falta un trozo falla entera: unos totales a medias engañarían */
  foot.history = function (x, c) {
    var old = 6 * HOUR, stints = soft(once(E.pastOf(c.slug, x.id), 24 * HOUR, E.past), []);
    function firm(go) { return go().then(null, function () { return new Promise(function (ok) { setTimeout(ok, 700); }).then(go); }); }
    return firm(function () { return once(E.log(x.id), old, E.parts); }).then(function (l) {
      var by = {}; l.forEach(function (p) { (by[p.slug] = by[p.slug] || []).push(p); });
      return Promise.all(Object.keys(by).map(function (slug) {
        return firm(function () { return once(E.seasons(slug, x.id), old, E.yearsOf); }).then(function (years) {
          var n = {}; by[slug].forEach(function (p) { n[p.year] = (n[p.year] || 0) + 1; });
          return Promise.all(by[slug].map(function (p) { var st = years[p.year]; return st && n[p.year] === 1 ? { slug: slug, year: p.year, team: p.team, st: st } : firm(function () { return once(E.part(p, x.id), old, function (j) { return only(E.stats(j)); }); }).then(function (v) { return { slug: slug, year: p.year, team: p.team, st: v }; }); }));
        });
      }));
    }).then(function (r) {
      var legs = [].concat.apply([], r), names = {}, ask = uniq(legs.map(function (g) { return g.slug; })).filter(function (s) { return !E.name(s); }).map(function (s) { return soft(once(E.league(s), 24 * HOUR, function (j) { return E.compName(s, str(j, 'displayName', 'name')); }).then(function (n) { if (n) names[s] = n; }), null); });
      return stints.then(function (had) { var more = uniq(legs.map(function (g) { return g.team; })).filter(function (id) { return !had.some(function (h) { return h.team.id === id; }); }); return Promise.all([Promise.all(more.map(whole)), Promise.all(ask)]).then(function (z) { return foot.build(legs, had, z[0].filter(Boolean), names); }); });
    });
  };
  foot.homeOf = function (id) { return once(E.team(id), 24 * HOUR, E.homeOf, 'liga/' + id); };
  foot.men = function (q) { return get(E.seekMen(q)).then(function (j) { return foot.best(E.men(j), q); }); };
  /* De un jugador del buscador, su ficha, su club y la liga; nulo si no tiene */
  foot.locate = function (x) { return once(E.personOf(x.id), 24 * HOUR, function (j) { return E.whole(j, x); }, 'sitio/' + x.id).then(function (w) { return !w.team ? null : Promise.all([whole(w.team), foot.homeOf(w.team)]).then(function (r) { return r[0] && r[1] ? { who: w.who, team: r[0], comp: r[1] } : null; }); }); };

  /* ---- Fotos ---- */
  /* Son de Wikimedia Commons; Wikidata dice cuál es la de cada jugador de ESPN. No todos tienen. Sin autor o licencia no se pueden usar */
  var C = foot.commons = {}, faces = {}, seen = {};
  C.find = function (ids) { return 'https://query.wikidata.org/sparql?format=json&query=' + enc('SELECT ?e ?i WHERE { VALUES ?e { ' + ids.filter(function (x) { return /^\d+$/.test(x); }).map(function (x) { return '"' + x + '"'; }).join(' ') + ' } ?p wdt:P3681 ?e ; wdt:P18 ?i }'); };
  C.info = function (files) { return 'https://commons.wikimedia.org/w/api.php?origin=*&action=query&format=json&formatversion=2&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=500&iiextmetadatafilter=Artist%7CLicenseShortName&titles=' + files.map(function (f) { return 'File:' + enc(f); }).join('%7C'); };
  C.files = function (j) { var o = {}; arr(j.results && j.results.bindings).forEach(function (b) { var e = str(b.e, 'value'), f = str(b.i, 'value').split('/').pop(); if (e && f && !o[e]) try { o[e] = decodeURIComponent(f).replace(/_/g, ' '); } catch (x) { return; } }); return o; };
  function plain(s) { return F.unent(s.replace(/<[^>]*>/g, '')).replace(/\s+/g, ' ').trim(); }
  C.photos = function (j) {
    var o = {}; arr(j.query && j.query.pages).forEach(function (p) { var i = arr(p.imageinfo)[0], x = i && i.extmetadata || {}, u = str(i, 'thumburl').split('?')[0], by = plain(str(x.Artist, 'value')).slice(0, 60), lic = plain(str(x.LicenseShortName, 'value')), t = str(p, 'title'); if (/^https:/.test(u) && by && lic) o[t.slice(t.indexOf(':') + 1)] = { url: u, by: by + ', ' + lic }; });
    return o;
  };
  /* A la medida de una lista: la grande solo hace falta en la ficha */
  foot.small = function (p) { return p.url.replace(/\/500px-/, '/250px-'); };
  foot.face = function (id) { return faces[id]; };
  /* Busca las fotos que falten. Si Wikimedia no responde, se queda sin ellas y se vuelve a intentar la próxima vez */
  foot.photos = function (ids) {
    var l = ids.filter(function (i) { return !seen[i]; }); if (!l.length) return Promise.resolve();
    return get(C.find(l), true).then(function (j) {
      var f = C.files(j), names = uniq(Object.keys(f).map(function (k) { return f[k]; })), jobs = [], i; for (i = 0; i < names.length; i += 20) jobs.push(get(C.info(names.slice(i, i + 20)), true).then(C.photos));
      return Promise.all(jobs).then(function (r) { l.forEach(function (id) { seen[id] = 1; r.forEach(function (o) { if (f[id] && has(o, f[id])) faces[id] = o[f[id]]; }); }); });
    }).then(null, function (e) { F.log('Fotos de jugadores', e); });
  };
  /* No hay API: se abre su buscador en el móvil con un QR */
  foot.market = function (n) { return 'https://www.transfermarkt.es/schnellsuche/ergebnis/schnellsuche?query=' + enc(n); };
})(window.F);
