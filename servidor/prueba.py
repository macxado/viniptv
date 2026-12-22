"""Prueba el servicio de punta a punta en un puerto local, con un Google inventado. Uso: python prueba.py"""
import base64, http.client, json, os, re, subprocess, sys, tempfile, threading, time, urllib.parse
from http.server import BaseHTTPRequestHandler, HTTPServer
D = tempfile.mkdtemp(); P, GP = 18080, 18081; B = f'http://127.0.0.1:{P}'; no = {}; n = 0
class Goog(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_POST(self):
        f = dict(urllib.parse.parse_qsl(self.rfile.read(int(self.headers['Content-Length'])).decode())); j = lambda o: base64.urlsafe_b64encode(json.dumps(o).encode()).rstrip(b'=').decode()
        b = json.dumps({'id_token': 'x.' + j({'aud': 'gid', 'iss': 'https://accounts.google.com', 'nonce': no['n'], 'exp': time.time() + 60, 'email': f['code'], 'email_verified': f['code'] != 'falso@x.es'}) + '.y'}).encode()
        self.send_response(200); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
gh = {'antes': [], 'v': None, 'falta': '', 'si': 0, 'no': 0}      # GitHub inventado
def publica(self):
    v, e = gh['v'], f'"{gh["v"]}{gh["falta"]}"'; igual = self.headers.get('If-None-Match') == e; gh['no' if igual else 'si'] += 1; u = f'https://github.com/macxado/viniptv/releases/download/v{v}/'
    b = json.dumps([{'tag_name': f'v{v}', 'published_at': '2026-12-22T07:05:30Z', 'assets': [{'name': x, 'size': s, 'state': 'uploaded', 'browser_download_url': u + x} for x, s in ((f'VINIPTV-{v}-windows.exe', 98379109), (f'VINIPTV-{v}.wgt', 201274), (f'VINIPTV-Android-{v}.apk', 9442332)) if not gh['falta'] or gh['falta'] not in x]}] + gh['antes']).encode()
    self.send_response(500 if not v else 304 if igual else 200); self.send_header('ETag', e); self.send_header('Content-Length', '0' if igual else str(len(b))); self.end_headers(); igual or self.wfile.write(b)
Goog.do_GET = publica
threading.Thread(target=HTTPServer(('127.0.0.1', GP), Goog).serve_forever, daemon=True).start()
K = tempfile.mkdtemp(); AK = tempfile.mkdtemp(); open(os.path.join(AK, 'admin'), 'w').write('clave-admin-123\n'); env = dict(os.environ, ADMIN=os.path.join(AK, 'admin'), DATOS=D, CLAVE=os.path.join(K, 'clave'), URL=B, PUERTO=str(P), GOOGLE_ID='gid', GOOGLE_SECRETO='s', GOOGLE_TOKEN=f'http://127.0.0.1:{GP}/', NOVEDADES=f'http://127.0.0.1:{GP}/latest', CADA='1'); A = [sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cuenta.py')]
s = subprocess.Popen(A, env=env)
def r(m, p, b=None, ck='', tok='', h={}):
    c = http.client.HTTPConnection('127.0.0.1', P, timeout=40); hh = dict(h)
    if ck: hh['Cookie'] = ck
    if tok: hh['Authorization'] = 'Bearer ' + tok
    if isinstance(b, dict) and p.startswith('/api'): b = json.dumps(b)
    elif isinstance(b, dict): b = urllib.parse.urlencode(b); hh['Content-Type'] = 'application/x-www-form-urlencoded'; hh.setdefault('Origin', B)
    c.request(m, p, b, hh); x = c.getresponse(); t = x.read().decode(); return x.status, t, [v.split(';')[0] for k, v in x.getheaders() if k == 'Set-Cookie'], x.getheader('Location') or ''
def ok(t, v):
    global n; n += 1; print(('ok   ' if v else 'MAL  ') + t)
    if not v: s.terminate(); sys.exit(1)
J = lambda x: json.loads(x[1])
try:
    for _ in range(300):
        try: r('GET', '/api/salud'); break
        except OSError: time.sleep(.1)
    # Descargas: enlaces directos a la última versión, y solo cuando está completa
    def espera(f):
        for _ in range(60):
            if f(): return True
            time.sleep(.1)
    baja = lambda p: r('GET', '/descargar/' + p); ok('sin versión conocida no hay enlace roto', baja('android')[0] == 503 and 'no están disponibles' in r('GET', '/descargas')[1]); gh['v'] = '9.1.0'
    ok('descarga directa del archivo', espera(lambda: baja('android')[0] == 302) and [baja(p)[3].rsplit('/', 2)[1:] for p in ('android', 'androidtv', 'samsung', 'windows')] == [['v9.1.0', x] for x in ('VINIPTV-Android-9.1.0.apk', 'VINIPTV-Android-9.1.0.apk', 'VINIPTV-9.1.0.wgt', 'VINIPTV-9.1.0-windows.exe')])
    x = r('GET', '/descargas')[1]; ok('página de descargas sin iniciar sesión', 'Versión 9.1.0, publicada el 22 de diciembre de 2026.' in x and ', 94\xa0MB' in x and ', 0,2\xa0MB' in x and '{{' not in x and all(x.count('href="/descargar/%s"' % p) == (1 if p == 'androidtv' else 2) for p in ('android', 'androidtv', 'samsung', 'windows')))
    def pide(p): c = http.client.HTTPConnection('127.0.0.1', P); c.request('GET', p); y = c.getresponse(); return y.status, len(y.read()), y.getheader('Content-Type'), y.getheaders()
    fs = set(re.findall(r'/web/[\w.?-]+', x)); ys = [pide(p) for p in fs]; ok(f'capturas y letra ({len(fs)})', len(fs) == 15 and all(y[0] == 200 and y[1] > (200 if 'icono' in p else 9000) and y[2] in ('image/webp', 'font/woff2', 'image/svg+xml', 'image/png') and [v for k, v in y[3] if k == 'Cache-Control'] == ['public, max-age=31536000, immutable'] for p, y in zip(list(fs), ys))); f = pide('/favicon.ico')
    ok('icono de la pestaña en todas las páginas', f[0] == 200 and f[2] == 'image/png' and all('rel="icon"' in r('GET', p)[1] for p in ('/descargas', '/')))
    ok('nada más a la vista', pide('/web/descargas.html')[0] == 404 and pide('/web/../cuenta.py')[0] == 404 and baja('otra')[0] == 404); ok('dirección corta para la TV', r('GET', '/tv')[3] == baja('androidtv')[3])
    gh.update(v='9.2.0', falta='windows', si=0); espera(lambda: gh['si'] > 1); ok('cada app lleva su versión', '/v9.1.0/' in baja('windows')[3] and '/v9.2.0/' in baja('android')[3] and '/v9.2.0/' in baja('samsung')[3]); ok('la página dice la de cada una', 'Versión 9.2.0 para Android y TV Samsung, 9.1.0 para Windows. Última actualización: 22 de diciembre de 2026.' in r('GET', '/descargas')[1])
    gh['falta'] = ''; ok('al publicarse la que falta, cambia sola', espera(lambda: '/v9.2.0/' in baja('windows')[3])); gh['no'] = 0; espera(lambda: gh['no'] > 0); gh['v'] = None; time.sleep(1.3); ok('si GitHub falla, sigue la última conocida', '/v9.2.0/' in baja('samsung')[3] and json.load(open(os.path.join(D, 'version.json')))['a']['exe']['v'] == '9.2.0')
    inv = lambda *a: subprocess.run(A + ['invitar', *a], env=env, capture_output=True, text=True).stdout.strip().replace(B, '')
    l = inv('Ana@x.es', '--admin'); x = r('GET', l); ok('invitación abre el alta', x[0] == 200 and 'ana@x.es' in x[1]); ok('contraseña corta rechazada', r('POST', l, {'clave': 'corta'})[0] == 400)
    x = r('POST', l, {'clave': 'clave-larga-1'}); ok('alta', x[0] == 303); ana = x[2][0]; ok('invitación de un solo uso', r('GET', l)[0] == 404); ok('cuenta', 'Invitar' in r('GET', '/', ck=ana)[1])
    ok('sin sesión pide entrar', 'Iniciar sesión' in r('GET', '/')[1]); ok('formulario de otra web rechazado', r('POST', '/salir', {}, ck=ana, h={'Origin': 'https://malo.es'})[0] == 403)
    ok('clave mala', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'no'})[0] == 401); ok('entrar y volver al enlace', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'clave-larga-1', 'sig': '/enlazar?c=BCDF-GHJK'})[3] == '/enlazar?c=BCDF-GHJK'); ok('no redirige fuera', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'clave-larga-1', 'sig': '//malo.es'})[3] == '/')
    def aparato(nom, ck, tipo='tizen'):
        e = J(r('POST', '/api/enlace', {'nombre': nom, 'tipo': tipo})); w = J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))['estado']; p = r('GET', '/enlazar?c=' + e['codigo'].lower().replace('-', ''), ck=ck); r('POST', '/enlazar', {'c': e['codigo'], 'ok': '1'}, ck=ck)
        f0 = J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']})); f = J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))
        ok('respuesta perdida: se repite con otra clave', f['estado'] == 'ok' and f['token'] != f0['token'] and r('POST', '/api/sync', {}, tok=f0['token'])[0] == 401 and r('POST', '/api/sync', {}, tok=f['token'])[0] == 200)
        return w, p[1], f, J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))['estado']
    w, p, f, g = aparato('Tele <b>salón</b>', ana); ok('enlace de la tele', w == 'espera' and '&lt;b&gt;' in p and f['estado'] == 'ok' and f['correo'] == 'ana@x.es' and g == 'no'); tv = f['token']; mv = aparato('Móvil', ana, 'android')[2]['token']
    ok('sin dispositivos duplicados', r('GET', '/', ck=ana)[1].count('action="/quitar"') == 2)
    e = J(r('POST', '/api/enlace', {'nombre': 'Móvil', 'tipo': 'android', 'listas': 0})); u = '/enlazar?c=' + e['codigo'] + '&a=1'; ok('volver a la app, tras entrar', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'clave-larga-1', 'sig': u})[3] == u and 'name="a"' in r('GET', u, ck=ana)[1])
    ok('botón para volver', r('POST', '/enlazar', {'c': e['codigo'], 'ok': '1', 'a': '1'}, ck=ana)[3] == '/lista?n=1&a=1' and 'viniptv://abrir' in r('GET', '/lista?n=1&a=1', ck=ana)[1])
    sy = lambda tok, desde=0, ch=(), **k: r('POST', '/api/sync', {'desde': desde, 'cambios': list(ch), 'ahora': int(time.time() * 1000), **k}, tok=tok); T = int(time.time() * 1000)
    # Equipo reinstalado: sustituye al anterior. Una lista propia del dispositivo evita que la web pida otra
    x = r('POST', inv('ivo@x.es'), {'clave': 'clave-larga-8'}); ivo = x[2][0]; cuantos = lambda: r('GET', '/', ck=ivo)[1].count('action="/quitar"')
    def con(eq, n=None):
        e = J(r('POST', '/api/enlace', {'nombre': 'Móvil', 'tipo': 'android', **({'equipo': eq} if eq else {}), **({} if n is None else {'listas': n})})); w = r('POST', '/enlazar', {'c': e['codigo'], 'ok': '1'}, ck=ivo); return J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))['token'], w
    a1, w1 = con('eq-1', 2); ok('con lista propia no se pide otra', w1[0] == 200 and '/lista' not in w1[1]); a2, w2 = con('eq-1', 0); ok('sin listas se pide', w2[3] == '/lista?n=1')
    ok('reinstalar no duplica', cuantos() == 1 and sy(a1)[0] == 401 and sy(a2)[0] == 200); b1, w3 = con('eq-2'); ok('otro equipo sí se añade', cuantos() == 2 and 'href="/lista"' in w3[1])
    v1 = con(None)[0]; v2 = con(None)[0]; sy(v1, equipo='eq-3'); sy(v2, equipo='eq-3'); ok('versiones antiguas: se unen al identificarse', cuantos() == 3 and sy(v1)[0] == 401); r('POST', '/eliminar', {'correo': 'ivo@x.es'}, ck=ivo)
    # Alta de una lista desde la web, con una cuenta propia para no mezclarla con las demás pruebas
    x = r('POST', inv('eva@x.es'), {'clave': 'clave-larga-9'}); eva = x[2][0]; et = aparato('Tele', eva)[2]['token']; al = lambda **k: r('POST', '/lista', k, ck=eva)
    ok('lista sin datos', al(t='xtream', servidor='h', usuario='u')[0] == 400 and al(t='m3u', url='')[0] == 400 and al(t='m3u', url='http://[mal')[0] == 400); ok('lista sin sesión', r('POST', '/lista', {'t': 'm3u', 'url': 'h/x'})[3] == '/'); ok('lista desde otra web', r('POST', '/lista', {'t': 'm3u', 'url': 'h/x'}, ck=eva, h={'Origin': 'https://malo.es'})[0] == 403)
    rv = J(sy(et))['rev']; out = {}; h = threading.Thread(target=lambda: out.update(J(sy(et, rv, espera=20)), s=time.time())); h.start(); time.sleep(.6); t0 = time.time(); w = al(t='xtream', servidor='pan.es:8080/c/', usuario='usu', clave='cl<a>ve', nombre='<Salón>', a='1'); h.join(); v = out['cambios'][0]
    ok(f'la lista llega al dispositivo ({out["s"] - t0:.2f} s)', out['s'] - t0 < 1 and v['k'].startswith('lista/p') and v['v'] == {'type': 'xtream', 'name': '<Salón>', 'server': 'http://pan.es:8080', 'user': 'usu', 'pass': 'cl<a>ve'}); ok('lista añadida y volver', w[0] == 200 and '&lt;Salón&gt;' in w[1] and 'viniptv://abrir' in w[1])
    ok('lista repetida', al(t='xtream', servidor='http://pan.es:8080', usuario='usu', clave='cl<a>ve')[0] == 400); al(t='m3u', url='https://pan.es/get.php?username=a&password=b%2Bc&type=m3u_plus'); al(t='m3u', url='otro.es/x.m3u'); vs = [y['v'] for y in J(sy(et))['cambios']]
    ok('dirección completa y M3U', vs[1] == {'type': 'xtream', 'name': 'pan.es', 'server': 'https://pan.es', 'user': 'a', 'pass': 'b+c'} and vs[2] == {'type': 'm3u', 'name': 'otro.es', 'url': 'http://otro.es/x.m3u'}); cu = r('GET', '/', ck=eva)[1]; ok('la cuenta nombra las listas sin datos de acceso', '&lt;Salón&gt;' in cu and 'usu<' not in cu and 'cl&lt;' not in cu)
    e = J(r('POST', '/api/enlace', {'nombre': 'Otro', 'tipo': 'android'})); ok('con listas no se vuelve a pedir', 'Vuelve a la app' in r('POST', '/enlazar', {'c': e['codigo'], 'ok': '1', 'a': '1'}, ck=eva)[1])
    # User-Agent propio de la lista, con la misma clave que las apps
    antes = len(J(sy(et))['cambios']); x = r('GET', '/lista?t=m3u', ck=eva)[1]; ok('elegir User-Agent en los dos formularios', all('name="ua"' in y and 'Predeterminado' in y and 'TiviMate' in y for y in (x, r('GET', '/lista', ck=eva)[1])))
    y = al(t='m3u', url='ua.es/1.m3u', ua='*'); ok('otro User-Agent sin escribir', y[0] == 400 and 'Escribe el User-Agent' in y[1] and 'value="*" selected' in y[1] and 'ua.es/1.m3u' in y[1] and len(J(sy(et))['cambios']) == antes)
    al(t='m3u', url='ua.es/1.m3u', ua='VLC/3.0.21 LibVLC/3.0.21', otro='sobra'); al(t='xtream', servidor='ua.es', usuario='u', clave='c', ua='*', otro=' Mi\r\nTele/1.0 '); vs = {y['v']['url' if 'url' in y['v'] else 'server']: (y['k'], y['v'].get('ua')) for y in J(sy(et))['cambios'] if y['k'].startswith('lista/') and y['v'] and 'ua.es' in str(y['v'])}
    ok('User-Agent elegido y escrito', {k: v[1] for k, v in vs.items()} == {'http://ua.es/1.m3u': 'VLC/3.0.21 LibVLC/3.0.21', 'http://ua.es': 'MiTele/1.0'}); [r('POST', '/quitar-lista', {'id': v[0][6:]}, ck=eva) for v in vs.values()]
    # Quitar una lista desde la web: con sus datos, en todos los dispositivos y sin tocar las demás ni otras cuentas
    ks = [y['k'] for y in J(sy(et))['cambios'] if y['k'].startswith('lista/')]; i, j = ks[0][6:], ks[1][6:]; t = int(time.time() * 1000); sy(et, 0, [{'k': f'd/p1/{i}/f/7', 'v': 1, 't': t}, {'k': f'd/p2/{i}/p/9', 'v': {'t': 5}, 't': t}, {'k': f'd/p1/{j}/f/{i}', 'v': 1, 't': t}])
    x = r('GET', '/quitar-lista?id=' + i, ck=eva); ok('confirmar antes de quitar', x[0] == 200 and '&lt;Salón&gt;' in x[1] and r('GET', '/', ck=eva)[1].count('/quitar-lista?id=') == 3 and r('GET', '/quitar-lista?id=nada', ck=eva)[3] == '/')
    ok('solo quien tiene la cuenta', r('POST', '/quitar-lista', {'id': i})[3] == '/' and r('POST', '/quitar-lista', {'id': i}, ck=ana)[3] == '/' and r('POST', '/quitar-lista', {'id': i}, ck=eva, h={'Origin': 'https://malo.es'})[0] == 403 and r('GET', '/', ck=eva)[1].count('/quitar-lista?id=') == 3)
    rv = J(sy(et))['rev']; x = r('POST', '/quitar-lista', {'id': i}, ck=eva); z = {y['k']: y['v'] for y in J(r('POST', '/api/sync', {'desde': rv, 'cambios': []}, tok=et))['cambios']}
    ok('lista quitada con sus datos', '&lt;Salón&gt;» quitada' in x[1] and x[1].count('/quitar-lista?id=') == 2 and z == {f'lista/{i}': None, f'd/p1/{i}/f/7': None, f'd/p2/{i}/p/9': None}); ok('se puede volver a añadir', al(t='xtream', servidor='http://pan.es:8080', usuario='usu', clave='cl<a>ve')[0] == 200)
    r('POST', '/eliminar', {'correo': 'eva@x.es'}, ck=eva)
    ok('sin permiso', sy('malo')[0] == 401); a = J(sy(tv, 0, [{'k': 'fav/1/p', 'v': ['x1'], 't': T - 100}])); b = J(sy(mv)); ok('llega al otro', b['cambios'][0]['v'] == ['x1'] and b['rev'] == 1)
    sy(mv, 1, [{'k': 'fav/1/p', 'v': ['x2'], 't': T - 5000}]); ok('lo antiguo no pisa', J(sy(tv))['cambios'][0]['v'] == ['x1']); sy(mv, 1, [{'k': 'fav/1/p', 'v': None, 't': T}]); ok('borrado', J(sy(tv, 1))['cambios'][0]['v'] is None)
    out = {}; h = threading.Thread(target=lambda: out.update(J(sy(tv, 2, espera=20)), s=time.time())); h.start(); time.sleep(.6); t0 = time.time(); sy(mv, 2, [{'k': 'l/p', 'v': {'pass': 'secreta-ñ'}, 't': T + 1}]); h.join(); ok(f'aviso al momento ({out["s"] - t0:.2f} s)', out['s'] - t0 < 1 and out['cambios'][0]['v']['pass'] == 'secreta-ñ')
    m = int(time.time() * 1000); r('POST', '/api/sync', {'ahora': m + 9 * 3600000, 'cambios': [{'k': 'reloj', 'v': 1, 't': m + 9 * 3600000}]}, tok=tv); ok('reloj adelantado corregido', J(sy(mv, 3))['cambios'][0]['t'] <= int(time.time() * 1000))
    disco = lambda: b''.join(open(os.path.join(D, z), 'rb').read() for z in os.listdir(D)); ok('ni valores ni nombres legibles en disco', b'secreta' not in disco() and b'fav/1/p' not in disco() and b'reloj' not in disco()); ok('la clave está fuera de los datos', os.listdir(K) == ['clave'] and 'clave' not in os.listdir(D)); ok('archivos solo para el servicio', all(os.stat(os.path.join(d, z)).st_mode & 0o077 == 0 for d in (D, K) for z in os.listdir(d))); ok('dato enorme rechazado', sy(tv, 0, [{'k': 'z', 'v': 'a' * 70000, 't': T}])[0] == 400); ok('revisión futura manda todo', len(J(sy(mv, 999))['cambios']) == 3)
    l = r('POST', '/invitar', {'correo': 'leo@x.es'}, ck=ana)[1]; l = re.search(r'/invitacion/[\w-]+', l)[0]
    def goo(correo):
        x = r('GET', '/google?sig=/enlazar'); q = dict(urllib.parse.parse_qsl(urllib.parse.urlsplit(x[3]).query)); no['n'] = q['nonce']; return r('GET', '/google/vuelta?' + urllib.parse.urlencode({'state': q['state'], 'code': correo}), ck=x[2][0]), x
    x, y = goo('leo@x.es'); ok('Google con invitación', x[0] == 303 and x[3] == '/enlazar'); leo = x[2][0]; ok('sin invitación no', goo('otro@x.es')[0][0] == 403); ok('correo sin verificar no', goo('falso@x.es')[0][0] == 403); ok('estado falso no', r('GET', '/google/vuelta?state=x&code=ana@x.es', ck=y[2][0])[0] == 403)
    ok('leo no es administrador', 'Invitar' not in r('GET', '/', ck=leo)[1] and r('POST', '/invitar', {'correo': 'z@x.es'}, ck=leo)[0] == 404); lt = aparato('Tele de Leo', leo)[2]['token']; ok('cuentas separadas', J(sy(lt))['cambios'] == [])
    i = re.findall(r'name="id" value="(\d+)"', r('GET', '/', ck=ana)[1]); r('POST', '/quitar', {'id': i[0]}, ck=leo); ok('no puede quitar aparatos ajenos', len(re.findall('name="id"', r('GET', '/', ck=ana)[1])) == 2); [r('POST', '/quitar', {'id': z}, ck=ana) for z in i]; ok('aparato quitado pierde el acceso', sy(tv)[0] == 401)
    [r('POST', '/entrar', {'correo': 'leo@x.es', 'clave': 'x'}, h={'X-Forwarded-For': f'9.9.9.{z}'}) for z in range(9)]; ok('freno a los intentos', r('POST', '/entrar', {'correo': 'leo@x.es', 'clave': 'x'})[0] == 429)
    sy(lt, 0, [{'k': 'q', 'v': 1, 't': T}]); ok('borrar exige el correo', r('POST', '/eliminar', {'correo': 'otro@x.es'}, ck=leo)[0] == 400 and len(J(sy(lt))['cambios']) == 1)
    import sqlite3; q = lambda t: sqlite3.connect(os.path.join(D, 'cuenta.db')).execute(t).fetchone()[0]; antes = q('select count(*) from cifrado')
    ok('borrar la cuenta', r('POST', '/eliminar', {'correo': 'leo@x.es'}, ck=leo)[0] == 200 and sy(lt)[0] == 401 and 'Iniciar sesión' in r('GET', '/', ck=leo)[1]); ok('no queda nada suyo y lo de otros sigue', q("select count(*) from usuario where correo='leo@x.es'") == 0 and q('select count(*) from cifrado') == antes - 1)
    l = re.search(r'/invitacion/[\w-]+', r('POST', '/invitar', {'correo': 'eva@x.es'}, ck=ana)[1])[0]; ok('invitación pendiente a la vista', 'Invitación pendiente' in r('GET', '/', ck=ana)[1]); r('POST', '/acceso', {'correo': 'eva@x.es'}, ck=ana); ok('invitación anulada', r('GET', l)[0] == 404 and 'eva@x.es' not in r('GET', '/', ck=ana)[1])
    l = re.search(r'/invitacion/[\w-]+', r('POST', '/invitar', {'correo': 'eva@x.es'}, ck=ana)[1])[0]; eva = r('POST', l, {'clave': 'clave-larga-2'})[2][0]; et = aparato('Tele de Eva', eva)[2]['token']; sy(et, 0, [{'k': 'q', 'v': 1, 't': T}]); antes = q('select count(*) from cifrado')
    ok('quien no administra no quita accesos', r('GET', '/acceso?correo=ana@x.es', ck=eva)[0] == 404 and r('POST', '/acceso', {'correo': 'ana@x.es'}, ck=eva)[0] == 404 and 'Cuenta' in r('GET', '/', ck=ana)[1]); r('POST', '/acceso', {'correo': 'ana@x.es'}, ck=ana); ok('nadie se quita a sí mismo por error', q("select count(*) from usuario where correo='ana@x.es'") == 1)
    ok('antes de quitar pregunta', 'eva@x.es' in r('GET', '/acceso?correo=eva%40x.es', ck=ana)[1] and sy(et)[0] == 200); r('POST', '/acceso', {'correo': 'eva@x.es'}, ck=ana); ok('acceso quitado al momento', sy(et)[0] == 401 and 'Iniciar sesión' in r('GET', '/', ck=eva)[1] and q("select count(*) from usuario where correo='eva@x.es'") == 0 and q('select count(*) from cifrado') == antes - 1)
    ad = lambda q, o={}, tok='clave-admin-123', h={}: r('POST', '/api/admin/' + q, o, tok=tok, h=h)
    ok('administración sin clave no existe', ad('personas', tok='mala')[0] == 404 and ad('personas', tok='')[0] == 404); ok('administración por el proxy no existe', ad('personas', h={'X-Forwarded-For': '1.2.3.4'})[0] == 404)
    x = J(ad('invitar', {'correo': 'Teo@x.es', 'dias': 3})); ok('invitar desde Media Hub', x['url'].startswith(B + '/invitacion/') and not x['cuenta'] and 2 * 86400 < x['caduca'] - time.time() <= 3 * 86400)
    ps = {z['correo']: z for z in J(ad('personas'))['personas']}; ok('lista de personas', ps['ana@x.es']['admin'] and ps['teo@x.es']['pendiente'] and ps['teo@x.es']['invitacion'])
    teo = r('POST', x['url'].replace(B, ''), {'clave': 'clave-larga-3'})[2][0]; aparato('Móvil de Teo', teo, 'android'); ps = {z['correo']: z for z in J(ad('personas'))['personas']}
    ok('ve sus aparatos y cuándo entró', ps['teo@x.es']['aparatos'][0]['nombre'] == 'Móvil de Teo' and ps['teo@x.es']['aparatos'][0]['tipo'] == 'Android' and ps['teo@x.es']['visto'] and not ps['teo@x.es'].get('pendiente') and ps['teo@x.es']['invitacion'] is None)
    ok('no quita a un administrador', ad('quitar', {'correo': 'ana@x.es'})[0] == 400 and q("select count(*) from usuario where correo='ana@x.es'") == 1); ok('correo no válido', ad('invitar', {'correo': 'no'})[0] == 400 and ad('invitar', {'correo': 'z@x.es', 'dias': 99})[0] == 400)
    ok('quitar el acceso', J(ad('quitar', {'correo': 'teo@x.es'}))['quitado'] == 'cuenta' and 'Iniciar sesión' in r('GET', '/', ck=teo)[1]); u = J(ad('invitar', {'correo': 'pia@x.es'}))['url'].replace(B, '')
    ok('anular una invitación', J(ad('quitar', {'correo': 'pia@x.es'}))['quitado'] == 'invitacion' and r('GET', u)[0] == 404 and J(ad('quitar', {'correo': 'pia@x.es'}))['quitado'] is None)
    # Perfiles desde la web, con foto
    j = lambda *g: b'\xff\xd8' + b''.join(b'\xff' + bytes([z]) + (len(d) + 2).to_bytes(2, 'big') + d for z, d in g) + b'\x01' * 200 + b'\xff\xd9'; b6 = lambda b: base64.b64encode(b).decode(); SOF = (0xc0, b'\x08' + (320).to_bytes(2, 'big') * 2 + b'\x03' + b'\0' * 9); SOS = (0xda, b'\0' * 10)
    ok('sin perfiles lo explica', 'Conecta un dispositivo' in r('GET', '/', ck=ana)[1] and r('GET', '/perfil', ck=ana)[3] == '/'); pt = aparato('Tele con perfiles', ana)[2]['token']; T = int(time.time() * 1000) - 60000; pul = lambda d=0: {z['k']: z['v'] for z in J(sy(pt, d))['cambios']}
    sy(pt, 0, [{'k': 'perfil/p1', 'v': {'n': 'Principal', 'c': 0}, 't': T}]); x = r('GET', '/', ck=ana)[1]; ok('perfiles a la vista', '/perfil?id=p1' in x and 'Principal' in x); ok('el último no se elimina', r('POST', '/quitar-perfil', {'id': 'p1'}, ck=ana)[3] == '/' and pul()['perfil/p1'] and 'Eliminar el perfil' not in r('GET', '/perfil?id=p1', ck=ana)[1])
    F = j((0xe0, b'JFIF\0'), (0xe1, b'Exif\0\0GPS-secreto'), (0xfe, b'comentario'), SOF, SOS); x = r('POST', '/perfil', {'id': '', 'nombre': ' Uxía <b> ', 'c': '2', 'foto': b6(F)}, ck=ana); ok('perfil nuevo con foto', x[0] == 200 and 'Uxía &lt;b&gt;' in x[1] and '/foto?id=u' in x[1])
    d = pul(); i = next(z[7:] for z in d if z.startswith('perfil/u')); g = base64.b64decode(d['foto/' + i]); ok('la app lo recibe', d['perfil/' + i] == {'n': 'Uxía <b>', 'c': 2} and g[:2] == b'\xff\xd8'); ok('sin ubicación ni comentarios', b'GPS' not in g and b'comentario' not in g and b'JFIF' in g and g.endswith(F[-200:]))
    c = http.client.HTTPConnection('127.0.0.1', P); c.request('GET', '/foto?id=' + i, headers={'Cookie': ana}); x = c.getresponse(); ok('la foto se sirve a su dueño', x.read() == g and x.getheader('Content-Type') == 'image/jpeg' and x.getheader('Cache-Control') == 'no-store'); ok('y a nadie más', 'Iniciar sesión' in r('GET', '/foto?id=' + i)[1]); ok('la foto no se lee en disco', b6(g)[40:90].encode() not in disco() and g[-150:] not in disco())
    ok('fotos no válidas', all(r('POST', '/perfil', {'id': i, 'nombre': 'Uxía', 'c': '2', 'foto': z}, ck=ana)[0] == 400 for z in ('no es base64', b6(b'<svg onload=1>' * 20), b6(j(SOS)), b6(j((0xc0, b'\x08\xff\xff\xff\xff' + b'\0' * 10), SOS)), b6(j(SOF, SOS) + b'x' * 50000))) and base64.b64decode(pul()['foto/' + i]) == g)
    ok('nombre obligatorio y color de la lista', r('POST', '/perfil', {'id': i, 'nombre': ' ', 'c': '2'}, ck=ana)[0] == 400 and r('POST', '/perfil', {'id': i, 'nombre': 'x', 'c': '9'}, ck=ana)[3] == '/' and r('POST', '/perfil', {'id': 'otro', 'nombre': 'x', 'c': '1'}, ck=ana)[3] == '/')
    r('POST', '/perfil', {'id': i, 'nombre': 'Uxía', 'c': '4'}, ck=ana); d = pul(); ok('cambiar el nombre conserva la foto', d['perfil/' + i] == {'n': 'Uxía', 'c': 4} and base64.b64decode(d['foto/' + i]) == g); r('POST', '/perfil', {'id': i, 'nombre': 'Uxía', 'c': '4', 'quitar': '1'}, ck=ana); ok('quitar la foto', pul()['foto/' + i] is None and '/foto?' not in r('GET', '/', ck=ana)[1])
    sy(pt, 0, [{'k': f'd/{i}/l/f/x', 'v': 1, 't': T}, {'k': f'aj/{i}/theme', 'v': 'wine', 't': T}, {'k': 'd/p1/l/f/x', 'v': 1, 't': T}]); ok('antes de eliminar pregunta', '¿Eliminar el perfil?' in r('GET', '/quitar-perfil?id=' + i, ck=ana)[1]); rev = J(sy(pt))['rev']; r('POST', '/quitar-perfil', {'id': i}, ck=ana); d = pul(rev); ok('eliminado con lo suyo y nada más', set(d) == {f'perfil/{i}', f'd/{i}/l/f/x', f'aj/{i}/theme'} and not any(d.values()) and pul()['d/p1/l/f/x'] == 1)
    [r('POST', '/perfil', {'id': '', 'nombre': f'P{z}', 'c': '1'}, ck=ana) for z in range(9)]; ok('ocho como mucho', sum(z.startswith('perfil/') and v is not None for z, v in pul().items()) == 8 and 'Añadir un perfil' not in r('GET', '/', ck=ana)[1]); ok('desde otra web no', r('POST', '/quitar-perfil', {'id': 'p1'}, ck=ana, h={'Origin': 'https://malo.es'})[0] == 403)
    c, x, *_ = r('GET', '/privacidad'); ok('aviso de privacidad sin sesión', c == 200 and 'Agencia Española' in x and 'AES-256' in x); ok('logo al inicio y botón de subir', all('<a href="/" aria-label="VINIPTV">' in t and t.count('id="up"') == 1 for t in (r('GET', q, ck=ana)[1] for q in ('/', '/privacidad', '/enlazar', '/descargas')))); ok('cuenta a todo el ancho y con la letra de la app', 'class="an"' in r('GET', '/', ck=ana)[1] and 'geist-latin-500' in r('GET', '/', ck=ana)[1]); ok('enlazado al entrar, en la cuenta y en descargas', all('href="/privacidad"' in r('GET', q, **k)[1] for q, k in (('/', {}), ('/', {'ck': ana}), ('/descargas', {}))))
    s.terminate(); s.wait(); os.rename(os.path.join(K, 'clave'), os.path.join(K, 'x')); ok('sin la clave no arranca ni crea otra', subprocess.run(A, env=env, capture_output=True, timeout=10).returncode != 0 and not os.path.exists(os.path.join(K, 'clave')))
    print(f'{n} comprobaciones correctas')
finally: s.terminate()
