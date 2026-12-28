/* VINIPTV · fútbol: partidos del día, en qué canal se ven, clasificaciones y avisos. Datos públicos de ESPN, sin clave.
   Mismas reglas que android/…/data/Football.kt y Bell.kt. Las pantallas van en matches.js. */
(function (F) {
  'use strict';
  var foot = F.foot = {}, S = F.store.set, MIN = 6e4, HOUR = 36e5, IMG = 'https://a.espncdn.com/combiner/i?img=/i/';

  /* ---- Competiciones ---- */
  /* [ruta, número, nombre, logo, opciones]. t: tiene clasificación · a: no viene en el marcador general y se pide aparte · w: femenina */
  var COMPS = foot.COMPS = [
    ['esp.1', '740', 'LaLiga', 15, 't'], ['uefa.champions', '775', 'Champions League', 2, 't'], ['esp.copa_del_rey', '3951', 'Copa del Rey', 80], ['esp.super_cup', '8102', 'Supercopa de España', 431],
    ['fifa.world', '606', 'Mundial', 4, 't'], ['uefa.euro', '781', 'Eurocopa', 74, 't'], ['uefa.nations', '2395', 'Liga de Naciones', 2395, 'ta'],
    ['uefa.europa', '776', 'Europa League', 2310, 't'], ['uefa.europa.conf', '20296', 'Conference League', 20296, 'ta'], ['uefa.super_cup', '5462', 'Supercopa de Europa', 1272],
    ['esp.2', '3921', 'LaLiga 2', 107, 'ta'], ['eng.1', '700', 'Premier League', 23, 't'], ['ita.1', '730', 'Serie A', 12, 't'], ['ger.1', '720', 'Bundesliga', 10, 't'], ['fra.1', '710', 'Ligue 1', 9, 't'],
    ['fifa.worldq.uefa', '786', 'Clasificación Mundial, Europa', 67, 't'], ['uefa.euroq', '3947', 'Clasificación Eurocopa', 56, 't'], ['fifa.worldq.conmebol', '787', 'Clasificación Mundial, Sudamérica', 65, 't'],
    ['conmebol.america', '780', 'Copa América', 83, 't'], ['fifa.cwc', '5501', 'Mundial de Clubes', 1932, 't'], ['fifa.intercontinental_cup', '22902', 'Intercontinental', 0],
    ['esp.w.1', '20956', 'Liga F', 0, 'taw'], ['uefa.wchampions', '19483', 'Champions femenina', 2408, 'taw'], ['fifa.wwc', '795', 'Mundial femenino', 60, 'tw'],
    ['eng.fa', '3918', 'FA Cup', 40], ['eng.league_cup', '3920', 'Copa de la Liga inglesa', 41], ['ita.coppa_italia', '3956', 'Copa de Italia', 2192], ['ger.dfb_pokal', '3954', 'Copa de Alemania', 2061], ['fra.coupe_de_france', '3952', 'Copa de Francia', 182],
    ['por.1', '715', 'Liga portuguesa', 14, 't'], ['ned.1', '725', 'Liga neerlandesa', 11, 't'], ['conmebol.libertadores', '783', 'Libertadores', 58, 't'], ['conmebol.sudamericana', '5454', 'Sudamericana', 1208, 't'],
    ['arg.1', '745', 'Liga argentina', 1, 't'], ['bra.1', '630', 'Liga brasileña', 85, 't'], ['bra.copa_do_brazil', '8306', 'Copa de Brasil', 528], ['mex.1', '760', 'Liga MX', 22, 't'], ['usa.1', '770', 'MLS', 19, 't'],
    ['eng.2', '3914', 'Championship', 24, 't'], ['sco.1', '735', 'Liga escocesa', 45, 't'], ['tur.1', '3946', 'Liga turca', 18, 'ta'], ['ksa.1', '21231', 'Liga saudí', 2488, 'ta'],
    ['fifa.friendly', '3922', 'Amistosos de selecciones', 53], ['club.friendly', '19834', 'Amistosos de clubes', 0, 'a']
  ].map(function (c, i) { var o = c[4] || ''; return { slug: c[0], id: c[1], n: c[2], logo: c[3], table: o.indexOf('t') >= 0, apart: o.indexOf('a') >= 0, women: o.indexOf('w') >= 0, rank: i }; });
  var BY = {}, SLUG = {}, LANDS = /^(fifa\.world|uefa\.euro|uefa\.nations|fifa\.worldq\.uefa|uefa\.euroq|fifa\.worldq\.conmebol|conmebol\.america|fifa\.friendly)$/;
  COMPS.forEach(function (c) {
    var s = c.slug; BY[c.id] = SLUG[s] = c;
    /* Apartado en el que se elige */
    c.zone = c.women ? 'Femenino' : LANDS.test(s) ? 'Selecciones' : /^esp\./.test(s) ? 'España' : /^uefa\./.test(s) ? 'Europa' : /^(conmebol|arg|bra|mex|usa)\./.test(s) ? 'América' : /^(fifa|club|ksa)\./.test(s) ? 'Otras' : 'Otras ligas europeas';
  });
  foot.ZONES = ['España', 'Europa', 'Selecciones', 'Otras ligas europeas', 'América', 'Femenino', 'Otras'];
  /* Ligas por las que se buscan equipos */
  var LEAGUES = foot.LEAGUES = COMPS.filter(function (c) { return c.table && !/^fifa\.worldq|^uefa\.euroq$/.test(c.slug); });
  foot.comp = function (slug) { return SLUG[slug]; };
  /* Logos y escudos para fondo oscuro o claro; no todos tienen el oscuro */
  foot.mark = function (c, dark) { return c.logo ? IMG + 'leaguelogos/soccer/500' + (dark ? '-dark' : '') + '/' + c.logo + '.png&w=80&h=80' : ''; };
  foot.crest = function (t, dark) { return dark ? t.logo.replace('/soccer/500/', '/soccer/500-dark/') : t.logo; };

  /* ---- Leer lo que manda ESPN ---- */
  var E = foot.espn = {}, API = 'https://site.api.espn.com/apis', ES = 'lang=es&region=es', enc = encodeURIComponent;
  E.day = function (slug, d) { return API + '/site/v2/sports/soccer/' + slug + '/scoreboard?dates=' + d + '&limit=400&' + ES; };
  E.table = function (slug) { return API + '/v2/sports/soccer/' + slug + '/standings?' + ES; };
  E.teams = function (slug) { return API + '/site/v2/sports/soccer/' + slug + '/teams?limit=200&' + ES; };
  E.team = function (id) { return API + '/site/v2/sports/soccer/all/teams/' + id + '?' + ES; };
  E.plan = function (id) { return API + '/site/v2/sports/soccer/all/teams/' + id + '/schedule?fixture=true&' + ES; };
  E.seek = function (q) { return 'https://site.web.api.espn.com/apis/common/v3/search?query=' + enc(q) + '&type=team&sport=soccer&limit=30&' + ES; };
  function arr(x) { return Array.isArray(x) ? x : []; }
  function str(o) { var i, v; for (i = 1; i < arguments.length; i++) { v = o && o[arguments[i]]; if (v !== undefined && v !== null && typeof v !== 'object' && v !== '') return String(v); } return ''; }
  function int(v) { v = parseFloat(v); return isNaN(v) ? null : v < 0 ? Math.ceil(v) : Math.floor(v); }
  /* Un escudo a la medida justa: el original pesa diez veces más */
  function crest(u) { var i = u.indexOf('/i/teamlogos/'); return i < 0 ? u : IMG + 'teamlogos/' + u.slice(i + 13).split('?')[0] + '&w=120&h=120'; }
  function team(t) { var n = str(t, 'displayName', 'name'); return { id: str(t, 'id'), n: n, s: str(t, 'shortDisplayName') || n, logo: crest(str(t, 'logo') || str(arr(t && t.logos)[0], 'href')), c: str(t, 'color'), alt: str(t, 'alternateColor') }; }
  function byName(a, b) { a = F.norm(a.n); b = F.norm(b.n); return a < b ? -1 : a > b ? 1 : 0; }
  E.teamsIn = function (j) { return arr((arr((arr(j.sports)[0] || {}).leagues)[0] || {}).teams).map(function (x) { return team(x.team); }).filter(function (t) { return t.id; }).sort(byName); };
  E.oneTeam = function (j) { var t = j.team && team(j.team); return t && t.id ? t : null; };
  /* Los que encuentra el buscador, con la liga en la que juegan */
  E.found = function (j) {
    var seen = {};
    return arr(j.items).filter(function (x) { return str(x, 'sport') === 'soccer'; }).map(function (x) { var t = team(x), s = str(x, 'defaultLeagueSlug'); t.league = SLUG[s] ? SLUG[s].n : /\.w\.|reina|wchampions|women|wwc|nwsl/.test(s) ? 'Femenino' : ''; return t; })
      .filter(function (t) { return t.id && !seen[t.id] && (seen[t.id] = 1); });
  };
  function ymd(ms) { return new Date(ms).toISOString().slice(0, 10).replace(/-/g, ''); }
  E.ymd = ymd;
  E.date = function (s) { var m = /^(\d{4})-(\d\d)-(\d\d)T(\d\d):(\d\d)(?::(\d\d))?/.exec(s); return m ? Date.UTC(+m[1], m[2] - 1, +m[3], +m[4], +m[5], +(m[6] || 0)) : 0; };
  /* Días por los que preguntar: ESPN los cuenta con la hora de Nueva York, que va 4 o 5 horas por detrás */
  E.span = function (lo, hi) { var o = [], t, d; function put(x) { if (o.indexOf(x) < 0) o.push(x); } for (t = lo - 5 * HOUR; t < hi - 4 * HOUR; t += 6 * HOUR) put(ymd(t)); put(ymd(hi - 1 - 4 * HOUR)); return o; };

  var OFF = /^(Aplazado|Cancelado|Suspendido)$/;
  foot.off = function (x) { return OFF.test(x.note); };
  /* Está a punto de empezar o debería haber empezado ya */
  foot.soon = function (x, now) { return x.state === 'next' && !foot.off(x) && x.at - now >= -3 * HOUR && x.at - now <= 10 * MIN; };
  function match(e) {
    var c = arr(e.competitions)[0], m = /~l:([^~]*)/.exec(str(e, 'uid')), comp = m && BY[m[1]] || BY[str(e.league, 'id')], two = c && arr(c.competitors), h, a, st, ty, name, at, note, state, home, away; if (!comp || !c) return null;
    h = two.filter(function (x) { return x.homeAway === 'home'; })[0]; a = two.filter(function (x) { return x.homeAway === 'away'; })[0]; at = E.date(str(e, 'date')); if (!h || !a || !at) return null;
    st = c.status || e.status || {}; ty = st.type; name = str(ty, 'name').replace(/^STATUS_/, '');
    function has(re) { return re.test(name); }
    note = has(/POSTPONED/) ? 'Aplazado' : has(/CANCEL/) ? 'Cancelado' : has(/ABANDON|SUSPEND|FORFEIT/) ? 'Suspendido' : has(/DELAY/) ? 'Retrasado' : has(/PEN/) ? 'Penaltis' : has(/AET|EXTRA|OVERTIME/) ? 'Prórroga' : '';
    state = str(ty, 'state') === 'in' ? 'live' : str(ty, 'state') === 'post' ? 'done' : 'next';
    /* En el calendario de un equipo el marcador viene en un objeto, con los penaltis dentro */
    function one(t, k) { return int(str(t, k) || str(t.score, k === 'score' ? 'value' : k)); }
    function both(k) { var x = one(h, k), y = one(a, k); return x === null || y === null ? null : [x, y]; }
    home = team(h.team); away = team(a.team); var pens = both('shootoutScore');
    return { id: str(e, 'id'), comp: comp, at: at, home: home, away: away, state: state, score: state === 'next' || OFF.test(note) ? null : both('score'), clock: state !== 'live' ? '' : has(/HALFTIME/) ? 'Descanso' : str(st, 'displayClock'), note: note, pens: pens && pens[0] + pens[1] > 0 ? pens : null, timed: c.timeValid !== false,
      goals: arr(c.details).filter(function (d) { return !d.shootout && (d.scoringPlay || d.redCard); }).map(function (d) { return { min: str(d.clock, 'displayValue').replace(/'+$/, ''), who: str(arr(d.athletesInvolved)[0], 'shortName', 'displayName') + (d.ownGoal ? ' (p. p.)' : d.penaltyKick ? ' (pen.)' : ''), home: str(d.team, 'id') === home.id, red: !!d.redCard }; }) };
  }
  E.matches = function (j) { return arr(j.events).map(function (e) { try { return match(e); } catch (x) { return null; } }).filter(Boolean); };

  /* ESPN mezcla idiomas. Lo que no se reconoce se queda sin explicar, solo con su color */
  function zone(s) {
    var t = s.toLowerCase(), q = /qualif|clasif/.test(t);
    return !t ? '' : /relegation play/.test(t) ? 'Promoción de descenso' : /relegation|^desc/.test(t) ? 'Descenso' : /promotion play/.test(t) ? 'Promoción de ascenso' : /promotion|^asc/.test(t) ? 'Ascenso' : /unseeded/.test(t) ? 'Eliminatoria previa' : /seeded/.test(t) ? 'Eliminatoria previa, cabeza de serie'
      : /champions/.test(t) ? (q ? 'Previa de la Champions' : 'Champions League') : /conference/.test(t) ? (q ? 'Previa de la Conference' : 'Conference League') : /europa/.test(t) ? (q ? 'Previa de la Europa League' : 'Europa League')
      : /octavos|round of 16/.test(t) ? 'Octavos de final' : /eliminad|eliminated/.test(t) ? 'Eliminado' : /mejor/.test(t) ? 'Pasa si está entre los mejores' : /^califica|^avanza|advance|qualif/.test(t) ? 'Se clasifica' : '';
  }
  /* Clasificación por grupos; en una liga, uno solo */
  E.standings = function (j) {
    return arr(j.children).map(function (g) {
      var l = arr(g.standings && g.standings.entries).map(function (e) {
        var st = {}, tint = str(e.note, 'color').replace(/^#+/, ''); arr(e.stats).forEach(function (x) { st[x.name] = int(x.value) || 0; }); function v(k) { return st[k] || 0; }
        return { rank: v('rank'), team: team(e.team), pj: v('gamesPlayed'), w: v('wins'), d: v('ties'), l: v('losses'), dg: v('pointDifferential'), pts: v('points'), tint: /^[0-9a-f]{6}$/i.test(tint) ? '#' + tint : '', zone: zone(str(e.note, 'description')) };
      }), all = l.every(function (s) { return s.rank > 0; });
      l.sort(function (a, b) { return all ? a.rank - b.rank : b.pts - a.pts || b.dg - a.dg; }); if (!all) l.forEach(function (s, i) { s.rank = i + 1; });
      return { n: str(g, 'name').replace(/^Group\b/, 'Grupo'), l: l };
    }).filter(function (g) { return g.l.length; });
  };

  /* ---- Reconocer un partido en la guía ---- */
  /* Solo palabras, separadas por un espacio y con uno a cada lado: así «inter» no aparece dentro de «internacional» */
  function words(s) { return ' ' + F.norm(s).replace(/[^a-z0-9]+/g, ' ').trim() + ' '; }
  foot.words = words;
  var CLUB = / (fc|cf|cd|ud|sd|rcd|rc|ac|as|ss|ssc|sc|afc|sv|vfb|vfl|tsg|fsv|sk|fk|ca|cp|club|de futbol) (?=.)/g, WOMEN = / (femenin[oa]s?|femeni|fem|women|womens|liga f|wsl|w) /, WOMENS = / (femenin[oa]s?|femeni|fem|women|womens|liga f|wsl|w) /g;
  /* Solos no dicen de qué equipo se habla */
  var VAGUE = /^(real|city|united|club|town|county|rovers|madrid|milan ac|fc|cf|de)$/;
  /* Cómo los escriben las guías, además de como los llama ESPN */
  var ALSO = [];
  [['real madrid', 'r madrid|rmadrid'], ['barcelona', 'barca|fcb'], ['atletico madrid|atletico de madrid', 'atletico|at madrid|atl madrid|atleti|atco madrid|at de madrid'], ['athletic club|athletic bilbao', 'athletic|ath bilbao|ath club|at bilbao|athletic de bilbao'],
    ['real sociedad', 'r sociedad|la real'], ['real betis', 'betis|r betis'], ['celta vigo|celta de vigo', 'celta'], ['rayo vallecano', 'rayo'], ['deportivo alaves', 'alaves'], ['deportivo la coruna|deportivo de la coruna', 'deportivo|dep coruna|depor'], ['real oviedo', 'oviedo'], ['real valladolid', 'valladolid|r valladolid'], ['real zaragoza', 'zaragoza|r zaragoza'], ['racing santander|racing de santander', 'racing'], ['sporting gijon|sporting de gijon', 'sporting'], ['espanyol', 'espanol'],
    ['paris saint germain', 'psg|paris sg|paris'], ['bayern munich', 'bayern|bayern de munich|bayern munchen'], ['borussia dortmund', 'dortmund|b dortmund|bvb'], ['bayer leverkusen', 'leverkusen'], ['borussia monchengladbach', 'gladbach|monchengladbach|b monchengladbach'], ['eintracht frankfurt', 'eintracht|frankfurt|eintracht de francfort'], ['rb leipzig', 'leipzig'],
    ['manchester city', 'man city|m city'], ['manchester united', 'man united|man utd|manchester utd|m united'], ['tottenham hotspur', 'tottenham|spurs'], ['newcastle united', 'newcastle'], ['west ham united', 'west ham'], ['wolverhampton wanderers', 'wolves|wolverhampton'], ['brighton hove albion', 'brighton'], ['nottingham forest', 'nottingham|nottm forest'], ['leeds united', 'leeds'], ['leicester city', 'leicester'],
    ['internazionale', 'inter|inter de milan|inter milan'], ['ac milan', 'milan'], ['juventus', 'juve'], ['as roma', 'roma'], ['napoli', 'napoles'], ['marseille', 'marsella|olympique de marsella|olympique marsella'], ['lyon', 'olympique de lyon|ol lyon'], ['monaco', 'as monaco'], ['sporting cp', 'sporting|sporting de portugal|sporting de lisboa|sporting lisboa'], ['fc porto', 'porto|oporto'], ['psv eindhoven', 'psv'],
    ['estados unidos', 'eeuu|ee uu|usa'], ['paises bajos', 'holanda'], ['chequia', 'republica checa'], ['turquia', 'turkiye'], ['arabia saudita', 'arabia saudi'], ['costa de marfil', 'c de marfil'], ['bosnia herzegovina', 'bosnia']
  ].forEach(function (x) { x[0].split('|').forEach(function (k) { ALSO.push([' ' + k + ' ', x[1].split('|').map(function (a) { return ' ' + a + ' '; })]); }); });
  function names(t) {
    var o = []; function put(x) { if (o.indexOf(x) < 0) o.push(x); }
    [t.n, t.s].forEach(function (n) { var w = words(n).replace(WOMENS, ' '), x = w, i, r; put(w); for (i = 0; i < 3; i++) x = x.replace(CLUB, ' '); put(x); r = x.replace(/\s+$/, ''); if (/ (cf|fc|cp)$/.test(r)) put(r.slice(0, -3).replace(/\s+$/, '') + ' '); });
    ALSO.forEach(function (a) { if (o.some(function (x) { return x.indexOf(a[0]) >= 0; })) a[1].forEach(put); });
    return o.filter(function (x) { x = x.trim(); return x.length >= 3 && !VAGUE.test(x); });
  }
  var LINK = /^(|vs|v|x|contra|frente al?|ante|cf|fc|cf vs|fc vs|cf contra|fc contra)$/;
  /* near: los dos nombres tienen que ir seguidos, «A - B»; en una sinopsis se nombra a muchos equipos */
  function both(t, a, b, near) {
    var n, m, i, j, p, pe, q;
    for (n = 0; n < a.length; n++) { i = t.indexOf(a[n]); if (i < 0) continue;
      for (m = 0; m < b.length; m++) { j = t.indexOf(b[m]); if (j < 0) continue; p = Math.min(i, j); pe = p + (i < j ? a[n] : b[m]).length - 1; q = Math.max(i, j); if (q < pe) continue; if (!near || LINK.test(t.slice(pe, q + 1).trim())) return true; } }
    return false;
  }
  var REPLAY = / (resumen|resumenes|repeticion|redifusion|diferido|highlights|previa|postpartido|prepartido|rueda de prensa|baloncesto|basket|acb|euroliga|euroleague|futbol sala|balonmano|juvenil|youth|sub \d\d|u ?1\d|u ?2\d|mejores momentos|historic[oa]s?|clasicos?) /;
  /* ¿Es p este partido? Empieza poco antes y dura al menos hasta la hora de juego */
  function fits(x, p) { return p[0] >= x.at - 100 * MIN && p[0] <= x.at + 25 * MIN && p[1] >= x.at + 60 * MIN; }
  /* En directo, no un resumen, y del fútbol que toca. more: dónde más puede decir que es femenino */
  function good(x, t, more) { return !REPLAY.test(t) && WOMEN.test(t + (more || '')) === x.comp.women; }

  var SPORT = / (deportes?|sports?|futbol|football|soccer|liga|laliga|dazn|champions|gol|golf|eurosport|movistar|teledeporte|tdp|bein|espn|esport3|esports3|premier|ppv|vamos|hypermotion|copa) |^ m (laliga|deportes|liga|vamos)/, FOOT = / (futbol|football|liga|laliga|dazn|champions|hypermotion|copa|gol) /, SPAIN = / (es|esp|spain|espana|laliga|movistar) |^ m /;
  /* En abierto también dan partidos */
  var OPEN = /^( (es|esp|spain))? (la 1|la 2|tve|la uno|cuatro|telecinco|antena 3|tv3|canal sur|telemadrid|etb ?\d?|tvg|apunt|a punt|aragon tv|be mad) /;
  /* Lo que lleva cualquier nombre que cumpla SPORT u OPEN, sin separarlo en palabras: descarta casi toda la lista en un momento */
  var HINT = /deport|sport|f[uú]tbol|football|soccer|liga|dazn|champions|gol|movistar|teledep|tdp|bein|espn|premier|ppv|vamos|hypermotion|copa|la\W*(1|2|uno)|tve|cuatro|telecinco|antena|tv3|sur|telemadrid|etb|tvg|punt|arag|be\W*mad/i;
  /* País que lleva el nombre delante; vacío si es de aquí o no lo dice */
  function land(n) { var m = /^\s*([a-z]{2,3})\s*[:|\-]\s*/.exec(F.norm(n)), l = m ? m[1] : ''; return l === 'es' || l === 'esp' ? '' : l; }

  /* Siglas de otros países, delante del nombre. Las que también son palabras (SAME) solo valen seguidas de un signo */
  var AWAY = set('pt,ar,au,uk,gb,us,usa,ca,mx,br,fr,it,de,at,ch,nl,be,pl,tr,gr,ro,bg,hr,rs,ba,bih,si,al,mk,xk,cz,sk,hu,ua,ru,se,no,dk,fi,is,ie,il,ir,iq,sa,ksa,ae,uae,qa,kw,eg,ma,tn,dz,in,pk,bd,cn,jp,kr,th,vn,ph,id,my,sg,za,ng,gh,ke,cl,co,pe,uy,py,bo,ec,ve,cr,pa,cu,pr,gt,hn,sv,ni,afr,ara,arg,aus,ven,col,chi,per,uru,par,bol,ecu,bra,por,ger,ita,fra,eng,sco,tur,gre,rou,cro,srb,alb,pol,swe,nor,den,ned,bel,sui,aut,can,mex,lat,latam');
  var SAME = set('de,al,si,no,me,in,is,co,be,pa,ve,ni,at,it,us,my,id,per,par,por,can,den,sui,se,eg,sa,ma,col,chi'), SIGN = /^[^a-z0-9]*([a-z]{2,5})\s*[^a-z0-9\s]/, HERE = / (es|esp|spain|espana|espanol|espanoles) /;
  var ABOARD = / (portugal|argentina|australia|reino unido|united kingdom|england|inglaterra|estados unidos|united states|usa|canada|mexico|brasil|brazil|francia|france|italia|italy|alemania|germany|deutschland|austria|suiza|switzerland|holanda|netherlands|nederland|belgica|belgium|polonia|poland|polska|turquia|turkey|turkiye|grecia|greece|rumania|romania|bulgaria|croacia|croatia|serbia|bosnia|eslovenia|slovenia|albania|macedonia|hungria|hungary|ucrania|ukraine|rusia|russia|suecia|sweden|noruega|norway|dinamarca|denmark|finlandia|finland|irlanda|ireland|israel|iran|arabia|arabes|arabic|arab|qatar|marruecos|morocco|egipto|egypt|argelia|tunez|africa|asia|india|pakistan|china|japon|japan|corea|korea|vietnam|tailandia|thailand|indonesia|malasia|malaysia|chile|colombia|peru|uruguay|paraguay|bolivia|ecuador|venezuela|costa rica|panama|cuba|guatemala|honduras|el salvador|nicaragua|latino|latinos|latina|latam|latinoamerica|sudamerica|exyu|ex yu|balkan|nordic|scandinavia) /;
  /* De dónde es un canal o un grupo: 1, de España; -1, de otro país; 0, no se sabe. of es lo que dice su grupo */
  foot.origin = function (name, of, group) {
    var w = words(name), m = SIGN.exec(F.norm(name)), sign = m ? m[1] : '', first = w.trim().split(' ')[0]; of = of || 0;
    if (AWAY[sign] || group && AWAY[first] && !SAME[first]) return -1; if (sign === 'es' || sign === 'esp' || HERE.test(w) && (group || of >= 0)) return 1;
    return of || (group && ABOARD.test(w) ? -1 : SPAIN.test(w) ? 1 : 0);
  };
  foot.place = function (name, of) { return foot.origin(name, of, false); };

  /* Las listas tienen miles de canales: se mira por tandas y se cede el hilo entre una y otra. stop(): ya no hace falta.
     Lo elegido a mano va primero; luego, los grupos elegidos (my), los canales de España y los demás. Dentro de cada parte, los favoritos, los que se usan y, a igualdad, el de más calidad */
  /* memo: lo ya mirado, para no repetirlo cada vez que llega un trozo de guía. Vale mientras no cambien los partidos ni la lista (foot.find) */
  foot.finder = function (l, chans, guide, o) {
    o = o || {}; var now = o.now || Date.now(), picks = o.picks || {}, fav = o.fav || {}, rec = o.rec || {}, lands = o.lands || {}, my_ = o.my || {}, hits = {}, memo = o.memo || {}, open = memo.open || (memo.open = l.map(function (x) { return { a: names(x.home), b: names(x.away) }; }));
    var from = Math.min.apply(null, l.map(function (x) { return x.at; })) - 100 * MIN, to = Math.max.apply(null, l.map(function (x) { return x.at; })) + 25 * MIN, seen = memo.seen || (memo.seen = typeof WeakMap === 'function' ? new WeakMap() : null), hot = memo.hot || (memo.hot = {});
    /* Antes de mirar un texto a fondo: ¿lleva la palabra más larga de alguno de los locales y de alguno de los visitantes? */
    var A = memo.A || (memo.A = any('a')), B = memo.B || (memo.B = any('b'));
    function any(k) { var u = {}; open.forEach(function (w) { w[k].forEach(function (n) { u[n.trim().split(' ').sort(function (x, y) { return y.length - x.length; })[0]] = 1; }); }); return new RegExp(Object.keys(u).join('|') || '^$a'); }
    function maybe(t) { t = F.norm(t); return A.test(t) && B.test(t); }
    function put(x, c, p) { var h = hits[x.id] || (hits[x.id] = { by: {}, l: [] }), s = h.by[c.k]; if (!s) h.l.push(h.by[c.k] = { ch: c, pr: p }); else if (!s.pr) s.pr = p; }
    /* La misma programación se repite en cada calidad del canal: se mira una sola vez */
    function scan(g, name) {
      var r = seen && seen.get(g), i, p, t, d; if (r) return r; r = [];
      for (i = 0; i < g.length; i++) {
        p = g[i]; if (p[0] < from) continue; if (p[0] > to) break; t = d = null;
        l.forEach(function (x, k) { if (t === '' || !fits(x, p)) return; if (t === null) { d = String(p[3] || '').slice(0, 300); if (!maybe(p[2]) && !maybe(d)) { t = ''; return; } t = words(p[2]); d = words(d); } var w = open[k]; if ((both(t, w.a, w.b) || both(d, w.a, w.b, true)) && good(x, t, (x.comp.women ? d : '') + words(name))) r.push([k, p]); });
      }
      if (seen) seen.set(g, r); return r;
    }
    function one(c) {
      var g = guide(c), h = hot[c.k], n; if (g && g.length) scan(g, c.n).forEach(function (r) { put(l[r[0]], c, r[1]); });
      /* Canales de un solo partido: «Real Madrid vs Betis 21:00» */
      if (h === undefined && !memo.done && c.n.length > 9 && maybe(c.n)) { n = words(c.n); h = hot[c.k] = []; open.forEach(function (w, k) { if (both(n, w.a, w.b) && good(l[k], n)) h.push(k); }); }
      if (h) h.forEach(function (k) { var x = l[k]; if (x.at - now >= -4 * HOUR && x.at - now <= 30 * HOUR) put(x, c, null); });
    }
    function end() {
      var all = {}, by = memo.by, out = {}; memo.done = true; if (l.some(function (x) { return picks[x.id]; })) chans.forEach(function (c) { all[c.k] = c; });
      /* Las demás calidades del mismo canal, si no tienen guía propia. «DAZN 1» y «PT | DAZN 1» no son el mismo */
      Object.keys(hits).forEach(function (id) { var h = hits[id]; h.l.slice().forEach(function (s) { var k = s.pr && F.chanKey(s.ch.n), g; if (!k || k.length < 3) return; (by[k] || []).forEach(function (c) { if (h.by[c.k] || land(c.n) !== land(s.ch.n) || (g = guide(c)) && g.length) return; h.l.push(h.by[c.k] = { ch: c, pr: s.pr }); }); }); });
      /* Un canal de otro país nunca pasa por delante de uno de aquí, aunque sea el último que se vio */
      function part(c) { if (my_[c.g]) return 0; var p = foot.place(c.n, lands[c.g]); return p > 0 || !p && fav[c.k] ? 1000 : p ? 3000 : 2000; }
      function rank(c) { return part(c) + (fav[c.k] ? 0 : rec[c.k] ? 100 : 200) + (SPAIN.test(words(c.n)) ? 0 : /^\s*[a-z]{2,3}\s*[:|]/.test(F.norm(c.n)) ? 20 : 10) + (SPORT.test(words(c.n)) ? 0 : 5) + 4 - F.quality_(c.n); }
      l.forEach(function (x) {
        var h = hits[x.id] || { by: {}, l: [] }, my = picks[x.id] && all[picks[x.id]], r = h.l.filter(function (s) { return !my || s.ch.k !== my.k; }).map(function (s, i) { return [rank(s.ch), i, s]; }).sort(function (a, b) { return a[0] - b[0] || a[1] - b[1]; }).map(function (s) { return s[2]; });
        if (my) r.unshift(h.by[my.k] || { ch: my, pr: null }); if (r.length) out[x.id] = r.slice(0, 12);
      });
      return out;
    }
    return new Promise(function (ok, ko) {
      var i = 0; if (!l.length) return ok({});
      (function next() { var t = Date.now(); try { if (o.stop && o.stop()) return ok(null); while (i < chans.length && Date.now() - t < 12) one(chans[i++]); if (i < chans.length) return setTimeout(next, 4); if (memo.by || !Object.keys(hits).some(function (id) { return hits[id].l.some(function (s) { return s.pr; }); })) return ok(end()); i = 0; by_ = {}; same(); } catch (e) { ko(e); } })();
      /* Las demás calidades de cada canal: se agrupa toda la lista una vez, también por tandas */
      var by_; function same() { var t = Date.now(), k; try { if (o.stop && o.stop()) return ok(null); while (i < chans.length && Date.now() - t < 12) { k = F.chanKey(chans[i].n); (by_[k] = by_[k] || []).push(chans[i++]); } if (i < chans.length) return setTimeout(same, 4); memo.by = by_; ok(end()); } catch (e) { ko(e); } }
    });
  };

  /* ---- Pedir los datos ---- */
  var stop = 0, pause = 0, busy = 0, line = [];
  /* other: no es ESPN, así que ni cuenta su pausa ni la provoca */
  function get(url, other) {
    return new Promise(function (ok, ko) {
      function run() {
        var x = new XMLHttpRequest(); busy++;
        function end(f, v) { busy--; f(v); if (line.length) line.shift()(); }
        function bad(t, st) { var e = new Error(t); e.status = st; if (!other && (st === 429 || st === 403)) { pause = F.clamp(pause * 2, 9e4, 15 * MIN); stop = Date.now() + pause; } end(ko, e); }
        if (!other && Date.now() < stop) return bad('ESPN no responde ahora mismo. Prueba en unos minutos', 0);
        x.open('GET', url, true); x.timeout = 2e4; if (other) x.setRequestHeader('Api-User-Agent', 'VINIPTV/1.0'); x.onerror = function () { bad('No se pudo conectar', 0); }; x.ontimeout = function () { bad((other ? 'El servicio' : 'ESPN') + ' no respondió a tiempo', -1); };
        x.onload = function () { var j; if (x.status < 200 || x.status > 299) return bad((other ? 'El servicio' : 'ESPN') + ' respondió HTTP ' + x.status, x.status); try { j = JSON.parse(x.responseText); } catch (e) { return bad((other ? 'El servicio' : 'ESPN') + ' no respondió bien', 0); } if (!other) pause = 0; end(ok, j); };
        x.send();
      }
      if (busy < 4) run(); else line.push(run);
    });
  }

  E.get = get; E.arr = arr; E.str = str; E.int = int; E.read = team;          /* para club.js */

  /* ---- Estado de la zona ---- */
  var MINE = foot.MINE = '*', DAYS = foot.DAYS = 7, got = {}, shown = '', ranks = {}, squads = {}, req = 0;
  foot.day = 0; foot.slug = ''; foot.list = null; foot.err = ''; foot.on = {}; foot.looked = false; foot.last = ''; foot.table_ = '';
  foot.lo = function (d) { return F.dayStart(-d, Date.now()); };
  /* Cuánto vale lo ya pedido: un minuto si algo se está jugando */
  function old(g, now, d) { var hot = g.l.some(function (x) { return x.state === 'live' || foot.soon(x, now); }); return now - g.at > (hot ? 55e3 : d < ymd(now - 34 * HOUR) ? 6 * HOUR : !g.l.length ? 2 * HOUR : 10 * MIN); }
  function part(slug, d) { var k = slug + '/' + d, g = got[k], now = Date.now(); if (g && !old(g, now, d)) return Promise.resolve(g.l); return get(E.day(slug, d)).then(function (j) { got[k] = { at: Date.now(), l: E.matches(j) }; return got[k].l; }, function (e) { if (g) return g.l; throw e; }); }
  function set(s, by) { var o = {}; (s || '').split(by || ',').forEach(function (x) { if (x) o[x] = 1; }); return o; }
  /* Partidos de un día, en la hora de la TV, y lo que haya fallado */
  function fetch(d) {
    var a = foot.lo(d), b = foot.lo(d + 1), bad = null, h = foot.hidden(), jobs = [], seen = {}; if (COMPS.every(function (c) { return h[c.slug]; })) return Promise.resolve({ l: [] });
    E.span(a, b).forEach(function (x) { ['all'].concat(COMPS.filter(function (c) { return c.apart && !h[c.slug]; }).map(function (c) { return c.slug; })).forEach(function (s) { jobs.push(part(s, x).catch(function (e) { if (s === 'all') bad = e; return []; })); }); });
    return Promise.all(jobs).then(function (r) { var l = []; r.forEach(function (p) { p.forEach(function (x) { if (!seen[x.id] && x.at >= a && x.at < b && !h[x.comp.slug]) { seen[x.id] = 1; l.push(x); } }); }); l.sort(function (x, y) { return x.at - y.at || x.comp.rank - y.comp.rank; }); return { l: l, bad: bad }; });
  }
  /* Trae los partidos del día elegido. Si algo falla, se queda lo último que se supo. Da verdadero si hay algo nuevo que enseñar */
  foot.load = function () {
    var d = foot.day, k = ymd(foot.lo(d) + 12 * HOUR) + S().noComps, me = ++req; if (shown !== k) { foot.list = null; foot.on = {}; foot.looked = false; foot.err = ''; }
    return fetch(d).then(function (r) {
      if (me !== req) return false; if (r.bad) { F.log('Fútbol', r.bad); if (!r.l.length) { if (!foot.list) foot.err = r.bad.message; return !foot.list; } }
      foot.err = ''; shown = k; foot.list = r.l; bell.learn(r.l); return true;
    });
  };
  /* Pasa al próximo día con partidos; con «Mis equipos», al próximo en que juegue alguno */
  foot.ahead = function () {
    var mine = foot.slug === MINE, from = foot.day, d = from + 1;
    return (function next() { if (d > DAYS) return Promise.resolve(false); return fetch(d).then(function (r) { if (foot.day !== from) return true; if (mine ? r.l.some(function (x) { return foot.mine(x); }) : r.l.length) { foot.day = d; return true; } d++; return next(); }); })();
  };
  /* Cuánto esperar para volver a preguntar */
  foot.wait = function () {
    var l = foot.list, now = Date.now(), w; if (!l) return 3e4; if (l.some(function (x) { return x.state === 'live' || foot.soon(x, now); })) return MIN;
    w = l.filter(function (x) { return x.state === 'next' && x.at > now; }).map(function (x) { return x.at - now - 9 * MIN; }); return w.length ? F.clamp(Math.min.apply(null, w), MIN, 5 * MIN) : 5 * MIN;
  };
  foot.table = function (c) { var r = ranks[c.slug]; if (r && Date.now() - r.at < 10 * MIN) return Promise.resolve(r.l); return get(E.table(c.slug)).then(function (j) { var l = E.standings(j); ranks[c.slug] = { at: Date.now(), l: l }; return l; }); };
  foot.tables = function () { var h = foot.hidden(), l = LEAGUES.filter(function (c) { return !h[c.slug]; }); return l.length ? l : LEAGUES; };
  /* La que se abre con el botón: la de la competición elegida o, si no, la última vista o la primera del día */
  foot.tableFor = function () { var l = foot.tables(), day; function is(s) { return l.filter(function (c) { return c.slug === s; })[0]; } day = (foot.list || []).map(function (x) { return x.comp; }).filter(function (c) { return l.indexOf(c) >= 0; }).sort(function (a, b) { return a.rank - b.rank; })[0]; return is(foot.slug) || is(foot.table_) || day || l[0]; };

  /* ---- Mis equipos y ligas ---- */
  function read(k, d) { try { return JSON.parse(localStorage.getItem('faro.' + k)) || d; } catch (e) { return d; } }
  function write(k, v) { try { localStorage.setItem('faro.' + k, JSON.stringify(v)); } catch (e) { F.log('Guardar ' + k, e); } }
  /* Nombre y escudo de los equipos que se siguen: en los ajustes solo va su número */
  var known = null; function book() { return known || (known = read('futbol-equipos', {})); }
  function keep(l) { var b = book(), ks; l.forEach(function (t) { delete b[t.id]; b[t.id] = { id: t.id, n: t.n, s: t.s, logo: t.logo }; }); ks = Object.keys(b); ks.slice(0, Math.max(0, ks.length - 200)).forEach(function (k) { if (!foot.teams()[k]) delete b[k]; }); write('futbol-equipos', b); }
  foot.teams = function () { return set(S().teams); };
  foot.follow = function (t) { var l = foot.teams(); if (l[t.id]) delete l[t.id]; else { l[t.id] = 1; keep([t]); } S({ teams: Object.keys(l).join(',') }); bell.follow(); };
  foot.followed = function () { return Object.keys(foot.teams()).map(function (i) { return book()[i]; }).filter(Boolean).sort(byName); };
  foot.names = function () { return Promise.all(Object.keys(foot.teams()).filter(function (i) { return !book()[i]; }).map(function (i) { return get(E.team(i)).then(E.oneTeam, function () { return null; }); })).then(function (l) { l = l.filter(Boolean); if (l.length) keep(l); }); };
  foot.teamsOf = function (c) { return squads[c.slug] ? Promise.resolve(squads[c.slug]) : get(E.teams(c.slug)).then(function (j) { var l = E.teamsIn(j); if (l.length) squads[c.slug] = l; return l; }); };
  foot.seek = function (q) { return get(E.seek(q)).then(E.found); };
  foot.hidden = function () { return set(S().noComps); };
  foot.show = function (l, yes) { var h = foot.hidden(); l.forEach(function (c) { if (yes) delete h[c.slug]; else h[c.slug] = 1; }); S({ noComps: COMPS.filter(function (c) { return h[c.slug]; }).map(function (c) { return c.slug; }).join(',') }); };
  foot.mine = function (x, l) { l = l || foot.teams(); return !!(l[x.home.id] || l[x.away.id]); };

  /* ---- En qué canal se ve ---- */
  function picks() { return read('futbol-' + (F.src.pl && F.src.pl.id), {}); }
  foot.picked = function (x) { return picks()[x.id]; };
  /* Elegir a mano el canal de un partido; nulo, dejar de hacerlo */
  foot.pick = function (x, c) {
    var m = picks(), ks, now = foot.on[x.id] || []; delete m[x.id]; if (c) m[x.id] = c.k; ks = Object.keys(m); ks.slice(0, Math.max(0, ks.length - 80)).forEach(function (k) { delete m[k]; }); write('futbol-' + F.src.pl.id, m);
    if (c) { foot.on[x.id] = [now.filter(function (s) { return s.ch.k === c.k; })[0] || { ch: c, pr: null }].concat(now.filter(function (s) { return s.ch.k !== c.k; })); bell.learn([x], foot.on); }
  };
  foot.sporty = function (g) { return SPORT.test(words(g.n + ' ' + (g.o || ''))); };
  /* Los grupos elegidos para buscar los partidos */
  foot.groups = function () { return set((F.store.user(F.src.pl && F.src.pl.id).foot || []).join('\n'), '\n'); };
  /* Canales de deportes de la lista: los de los grupos elegidos, los de España y los demás */
  function sporty() {
    var g = {}, loud = {}, o = [], from = F.src.lands(), my = foot.groups(); (F.src.groups || []).forEach(function (x) { g[x.id] = words(x.n); loud[x.id] = SPORT.test(g[x.id]); });
    return { see: function (c, i) { if (!my[c.g] && !loud[c.g] && !HINT.test(c.n)) return; var n = words(c.n), s = SPORT.test(n); if (s || loud[c.g] || my[c.g] || OPEN.test(n)) o.push([(my[c.g] ? 0 : 6 - 3 * foot.place(c.n, from[c.g])) + (FOOT.test(n) ? 0 : s ? 1 : 2), i, c]); },
      end: function () { return o.sort(function (a, b) { return a[0] - b[0] || a[1] - b[1]; }).map(function (x) { return x[2]; }); } };
  }
  foot.sports = function () { var s = sporty(); F.src.channels('*').forEach(s.see); return s.end(); };
  /* Con la guía canal a canal hay que pedirla: solo la de los canales de deportes, y una vez por canal aunque esté en varias calidades. Se eligen por tandas y una vez por lista */
  var asked = {};
  foot.ask = function () {
    if (F.epg.mode() !== 'api') return Promise.resolve(); var live = F.src.live, sign = F.grp.sign(), me = asked;
    if (me.live !== live || me.sign !== sign) { me = asked = { live: live, sign: sign, busy: true }; me.p = new Promise(function (ok) {
      var s = sporty(), l = F.src.channels('*'), i = 0; (function next() {
        var t = Date.now(), seen = {}, n = 0, all; if (me !== asked) return ok(); while (i < l.length && Date.now() - t < 12) s.see(l[i], i++); if (i < l.length) return setTimeout(next, 4);
        all = s.end(); me.l = []; for (; n < all.length && me.l.length < 90; n++) { var k = land(all[n].n) + F.chanKey(all[n].n); if (!seen[k]) { seen[k] = 1; me.l.push(all[n]); } } me.busy = false; ok();
      })();
    }); }
    /* La de reserva ya dice qué dan en los próximos días: esos no se le piden al proveedor */
    return me.p.then(function () { if (me === asked && F.src.live === live) F.epg.want(me.l.filter(function (c) { return !F.spare.covers(c); })); });
  };
  foot.searching = function () { return !foot.looked || asked.busy || F.epg.state.busy || F.epg.wanting(); };
  /* Busca cada partido en la guía y en los nombres de los canales */
  var memo = {};
  foot.find = function () {
    var l = foot.list, pl = F.src.pl, live = F.src.live, u = F.store.user(pl && pl.id), fav = {}, rec = {}; if (!l || !pl) return Promise.resolve(false); u.fav.forEach(function (k) { fav[k] = 1; }); u.recent.slice(0, 40).forEach(function (k) { rec[k] = 1; });
    function gone() { return foot.list !== l || F.src.live !== live; }
    var sig = JSON.stringify([l.map(function (x) { return [x.id, x.at, x.home.n, x.away.n]; }), F.grp.sign()]); if (memo.live !== live || memo.sig !== sig) memo = { live: live, sig: sig };
    return foot.finder(l, F.src.channels('*'), F.epg.peek, { memo: memo, picks: picks(), fav: fav, rec: rec, lands: F.src.lands(), my: foot.groups(), stop: gone }).then(function (r) { if (!r || gone()) return false; foot.on = r; foot.looked = true; bell.learn(l, r); return true; });
  };

  /* ---- Colores de la tarjeta ---- */
  /* Los del equipo, apagados lo justo para que se lea en blanco encima. Si los dos visten igual, el de fuera lleva su segundo color */
  foot.kits = function (h, a) {
    var L = F.look;
    function pick(t) { return [t.c, t.alt].filter(function (s) { return /^[0-9a-f]{6}$/i.test(s || ''); }).map(function (s) { return L.parse('#' + s).slice(0, 3); }); }
    /* Se oscurece multiplicando, no por luminosidad: así el azul no se vuelve morado. El amarillo aguanta algo más de luz, y el blanco queda en plata: el segundo color de ESPN suele ser el de otra camiseta */
    function tone(x) {
      var v, top, k = 1; if (!x) return [0x35, 0x32, 0x2d]; v = L.lch(x); if (v[0] < 14) return x.map(function (c) { return Math.round(c + (255 - c) * 0.13); });
      function at(q) { return x.map(function (c) { return Math.round(c * q); }); } top = v[1] > 30 && v[2] >= 60 && v[2] <= 115 || v[1] < 9 && v[0] > 80 ? 47 : 38; while (k > 0.2 && L.lch(at(k))[0] > top) k -= 0.02; return at(k);
    }
    function far(p, q) { return (Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2])) / 255; }
    var home = tone(pick(h)[0]), out = pick(a).map(tone); if (!out.length) out = [tone(null)];
    return [home, far(home, out[0]) > 0.24 ? out[0] : out.sort(function (p, q) { return far(home, q) - far(home, p); })[0]].map(function (c) { return 'rgb(' + c.join(',') + ')'; });
  };

  /* ---- Avisos de cuándo empieza un partido ---- */
  /* Una app de la TV no puede avisar cerrada: se avisa con ella abierta. hand: partidos sueltos; mute: los que no, de los equipos que se siguen; told: lo ya avisado */
  var bell = foot.bell = {}, D = null, LATE = 20 * MIN, looking = false;
  bell.LEADS = [[0, 'Al empezar'], [5, '5 minutos antes'], [15, '15 minutos antes'], [30, '30 minutos antes'], [60, '1 hora antes']];
  function data() { if (!D) { D = read('avisos-futbol', {}); ['auto', 'hand', 'mute', 'told'].forEach(function (k) { D[k] = arr(D[k]); }); D.seen = D.seen || 0; D.rest = D.rest || {}; }
    /* hand y mute son del perfil abierto; los de los demás esperan en rest */
    var p = S().pid, r; if (D.pid !== p) { if (D.pid) { D.rest[D.pid] = { hand: D.hand, mute: D.mute }; r = D.rest[p] || {}; D.hand = arr(r.hand); D.mute = arr(r.mute); delete D.rest[p]; } D.pid = p; }
    return D; }
  function save() { write('avisos-futbol', data()); F.emit('dirty'); }
  /* Lo de un perfil, para sincronizarlo, y lo que llega de la cuenta */
  bell.of = function (pid) { var d = data(), r = pid === d.pid ? d : d.rest[pid] || {}; return { hand: arr(r.hand), mute: arr(r.mute) }; };
  bell.take = function (pid, h) { var d = data(), r = pid === d.pid ? d : d.rest[pid] = {}; r.hand = h.hand; r.mute = h.mute.slice(-100); Object.keys(d.rest).forEach(function (k) { if (!S().profs.some(function (p) { return p.id === k; })) delete d.rest[k]; }); save(); };
  bell.reset = function () { D = null; };
  function crew() { return S().kick ? foot.teams() : {}; }
  function covers(slug, h, v) { var t = crew(); return !!(t[h] || t[v]) && !foot.hidden()[slug]; }
  function tag(k) { return k.id + '@' + k.at; }
  /* Si los minutos de antelación ya habían pasado al saberlo, se avisa al empezar */
  function whenOf(k) { var t = k.at - S().kickMin * MIN; return t < k.since ? k.at : t; }
  function uniq(l) { var s = {}; return l.filter(function (k) { return !s[k.id] && (s[k.id] = 1); }); }
  bell.wants = function () { return S().football && (Object.keys(crew()).length > 0 || data().hand.length > 0); };
  bell.has = function (x) { var d = data(); return S().football && (d.hand.some(function (k) { return k.id === x.id; }) || covers(x.comp.slug, x.home.id, x.away.id) && d.mute.indexOf(x.id) < 0); };
  /* Lo que viene, en orden */
  bell.coming = function (now) { var d = data(); now = now || Date.now(); return !S().football ? [] : uniq(d.hand.concat(d.auto.filter(function (k) { return covers(k.slug, k.h, k.v) && d.mute.indexOf(k.id) < 0; }))).filter(function (k) { return k.at > now - LATE && k.at >= k.since; }).sort(function (a, b) { return a.at - b.at; }); };
  bell.due = function (now) { now = now || Date.now(); return bell.coming(now).filter(function (k) { return data().told.indexOf(tag(k)) < 0 && whenOf(k) <= now + 5e3; }); };
  function kick(x, now) { return { id: x.id, at: x.at, home: x.home.s, away: x.away.s, comp: x.comp.n, slug: x.comp.slug, h: x.home.id, v: x.away.id, since: now, ch: '' }; }
  function without(l, id) { return l.filter(function (k) { return (k.id || k) !== id; }); }
  bell.set = function (x, yes, ch) { var d = data(), k, auto = covers(x.comp.slug, x.home.id, x.away.id); d.hand = without(d.hand, x.id); d.mute = without(d.mute, x.id); if (yes && !auto) { k = kick(x, Date.now()); k.ch = ch || ''; d.hand.push(k); } else if (!yes && auto) d.mute = d.mute.concat(x.id).slice(-100); save(); };
  bell.drop = function (k) { var d = data(); d.hand = without(d.hand, k.id); if (covers(k.slug, k.h, k.v)) d.mute = without(d.mute, k.id).concat(k.id).slice(-100); save(); };
  /* Lo que se acaba de saber de unos partidos: otra hora, aplazados y, con on, en qué canal se ven */
  bell.learn = function (l, on) {
    var d = data(), by = {}, was; if (!d.hand.length && !d.auto.length) return; was = JSON.stringify([d.hand, d.auto]); l.forEach(function (x) { by[x.id] = x; });
    function fix(k) { var x = by[k.id]; if (!x) return true; if (foot.off(x)) return false; if (x.timed) k.at = x.at; if (on && on[k.id]) k.ch = on[k.id][0].ch.n; return true; }
    d.hand = d.hand.filter(fix); d.auto = d.auto.filter(fix); if (JSON.stringify([d.hand, d.auto]) !== was) save();
  };
  /* Pregunta por los próximos partidos de cada equipo. Falso si algo ha fallado: se conserva lo que se sabía */
  bell.refresh = function () {
    var t = crew(), ids = Object.keys(t), ok = true; data().hand.forEach(function (k) { if (k.h && ids.indexOf(k.h) < 0) ids.push(k.h); });
    return Promise.all(ids.slice(0, 40).map(function (id) { return get(E.plan(id)).then(E.matches, function (e) { if (ok) F.log('Avisos de fútbol', e); ok = false; return []; }); })).then(function (r) {
      var now = Date.now(), d = data(), by = {}, was = {}, all = uniq([].concat.apply([], r)), fresh; t = crew(); all.forEach(function (x) { by[x.id] = x; }); d.auto.forEach(function (k) { was[k.id] = k; });
      fresh = all.filter(function (x) { return x.state !== 'done' && !foot.off(x) && x.timed && x.at >= now - LATE && x.at <= now + 30 * 864e5 && (t[x.home.id] || t[x.away.id]); }).map(function (x) { var k = kick(x, now), o = was[x.id]; if (o) { k.since = o.since; k.ch = o.ch; } return k; });
      d.auto = fresh.concat(ok ? [] : d.auto.filter(function (k) { return !by[k.id] && k.at > now - LATE; })).sort(function (a, b) { return a.at - b.at; });
      d.hand = d.hand.filter(function (k) { var x = by[k.id]; if (k.at <= now - 6 * HOUR || x && foot.off(x)) return false; if (x && x.timed) k.at = x.at; return true; }); if (ok) d.seen = now; save(); return ok;
    });
  };
  function look() { if (looking) return; looking = true; function end() { looking = false; } bell.refresh().then(function (ok) { end(); F.emit('avisos', ok); }, function (e) { end(); F.log('Avisos de fútbol', e); }); }
  /* Ha cambiado lo que se sigue */
  bell.follow = F.debounce(function () { if (bell.wants()) look(); }, 1500);
  var tried = 0;
  bell.fresh = function () { var now = Date.now(); if (bell.wants() && now - data().seen > 6 * HOUR && now - tried > 10 * MIN) { tried = now; look(); } };
  /* Los que tocan ahora. Se dan por avisados */
  bell.ring = function (now) { now = now || Date.now(); var l = bell.due(now), d = data(); if (l.length) { d.told = d.told.concat(l.map(tag)).slice(-80); d.hand = d.hand.filter(function (k) { return k.at > now - 6 * HOUR; }); save(); } return l; };
  bell.text = function (k, now) { now = now || Date.now(); return (k.at - now > 9e4 ? 'Empieza a las ' + F.time(k.at) : now - k.at > 3 * MIN ? 'Ha empezado a las ' + F.time(k.at) : 'Empieza ahora') + (k.ch ? ' en ' + k.ch : ''); };
  /* Cada pocos segundos, con la app a la vista. Si hay algo abierto, solo se dice */
  bell.tick = function () {
    var l; if (!S().football || !F.src.live || document.hidden) return; bell.fresh(); if (!(l = bell.ring()).length) return;
    if (F.ui.modal() || !F.app.calm()) return F.ui.toast(l[0].home + ' – ' + l[0].away + ': ' + bell.text(l[0]).replace(/^./, function (c) { return c.toLowerCase(); }), 6000);
    var no = { n: 'Ahora no' };
    if (l.length === 1) F.ui.choose(l[0].home + ' – ' + l[0].away, [{ ic: 'play', n: 'Ver el partido', act: function () { F.openMatch(l[0]); } }, no], bell.text(l[0]) + '.');
    else F.ui.choose('Tus partidos', l.map(function (k) { return { n: k.home + ' – ' + k.away, v: F.time(k.at), act: function () { F.openMatch(k); } }; }).concat([no]));
  };
})(window.F);
