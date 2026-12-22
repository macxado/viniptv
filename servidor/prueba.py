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
threading.Thread(target=HTTPServer(('127.0.0.1', GP), Goog).serve_forever, daemon=True).start()
K = tempfile.mkdtemp(); AK = tempfile.mkdtemp(); open(os.path.join(AK, 'admin'), 'w').write('clave-admin-123\n'); env = dict(os.environ, ADMIN=os.path.join(AK, 'admin'), DATOS=D, CLAVE=os.path.join(K, 'clave'), URL=B, PUERTO=str(P), GOOGLE_ID='gid', GOOGLE_SECRETO='s', GOOGLE_TOKEN=f'http://127.0.0.1:{GP}/'); A = [sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cuenta.py')]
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
    inv = lambda *a: subprocess.run(A + ['invitar', *a], env=env, capture_output=True, text=True).stdout.strip().replace(B, '')
    l = inv('Ana@x.es', '--admin'); x = r('GET', l); ok('invitación abre el alta', x[0] == 200 and 'ana@x.es' in x[1]); ok('contraseña corta rechazada', r('POST', l, {'clave': 'corta'})[0] == 400)
    x = r('POST', l, {'clave': 'clave-larga-1'}); ok('alta', x[0] == 303); ana = x[2][0]; ok('invitación de un solo uso', r('GET', l)[0] == 404); ok('cuenta', 'Invitar' in r('GET', '/', ck=ana)[1])
    ok('sin sesión pide entrar', 'Iniciar sesión' in r('GET', '/')[1]); ok('formulario de otra web rechazado', r('POST', '/salir', {}, ck=ana, h={'Origin': 'https://malo.es'})[0] == 403)
    ok('clave mala', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'no'})[0] == 401); ok('entrar y volver al enlace', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'clave-larga-1', 'sig': '/enlazar?c=BCDF-GHJK'})[3] == '/enlazar?c=BCDF-GHJK'); ok('no redirige fuera', r('POST', '/entrar', {'correo': 'ana@x.es', 'clave': 'clave-larga-1', 'sig': '//malo.es'})[3] == '/')
    def aparato(nom, ck, tipo='tizen'):
        e = J(r('POST', '/api/enlace', {'nombre': nom, 'tipo': tipo})); w = J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))['estado']; p = r('GET', '/enlazar?c=' + e['codigo'].lower().replace('-', ''), ck=ck); r('POST', '/enlazar', {'c': e['codigo'], 'ok': '1'}, ck=ck)
        f = J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']})); return w, p[1], f, J(r('POST', '/api/enlace/estado', {'secreto': e['secreto']}))['estado']
    w, p, f, g = aparato('Tele <b>salón</b>', ana); ok('enlace de la tele', w == 'espera' and '&lt;b&gt;' in p and f['estado'] == 'ok' and f['correo'] == 'ana@x.es' and g == 'no'); tv = f['token']; mv = aparato('Móvil', ana, 'android')[2]['token']
    sy = lambda tok, desde=0, ch=(), **k: r('POST', '/api/sync', {'desde': desde, 'cambios': list(ch), 'ahora': int(time.time() * 1000), **k}, tok=tok); T = int(time.time() * 1000)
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
    s.terminate(); s.wait(); os.rename(os.path.join(K, 'clave'), os.path.join(K, 'x')); ok('sin la clave no arranca ni crea otra', subprocess.run(A, env=env, capture_output=True, timeout=10).returncode != 0 and not os.path.exists(os.path.join(K, 'clave')))
    print(f'{n} comprobaciones correctas')
finally: s.terminate()
