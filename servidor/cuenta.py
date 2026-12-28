"""VINIPTV · cuentas y sincronización.

Guarda por usuario pares clave-valor con fecha: gana el cambio más reciente. En disco van cifrados el nombre y el valor
(AES-256-GCM) y la fila se busca por un HMAC del nombre. La clave de cifrado va en un archivo aparte (CLAVE), fuera de los datos.
Las teles y los móviles se enlazan con un código que se aprueba en la web, así que nunca ven la contraseña.
Uso: python cuenta.py            arranca el servicio
     python cuenta.py invitar correo [--admin]    imprime el enlace para crear la cuenta o poner contraseña nueva
     python cuenta.py registro correo             imprime los errores que envían sus dispositivos
Administración desde otro programa del mismo servidor (Media Hub): /api/admin/* con la clave del archivo ADMIN. No atiende nada
que llegue por el proxy (trae X-Forwarded-For), así que desde internet no existe aunque se acierte la clave.
"""
import base64, collections, datetime, hashlib, hmac, html, json, os, re, secrets, sqlite3, sys, threading, time, urllib.parse, urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
from zoneinfo import ZoneInfo

DIR = os.environ.get('DATOS', '/data'); LLAVE = os.environ.get('CLAVE', os.path.join(DIR, 'clave')); BASE = os.environ.get('URL', 'http://localhost:8080').rstrip('/'); PORT = int(os.environ.get('PUERTO', 8080))
GID, GSEC = os.environ.get('GOOGLE_ID', ''), os.environ.get('GOOGLE_SECRETO', '')
# Para el aviso de privacidad: quién responde de los datos, dónde escribirle y qué pasa con las copias de seguridad de este servidor.
RESP, CONT, COPIAS = (os.environ.get(x, '').strip() for x in ('RESPONSABLE', 'CONTACTO', 'COPIAS'))
ADMIN = os.environ.get('ADMIN', '')       # archivo con la clave de administración; sin él, /api/admin no existe
AUTH, TOKEN = os.environ.get('GOOGLE_AUTH', 'https://accounts.google.com/o/oauth2/v2/auth'), os.environ.get('GOOGLE_TOKEN', 'https://oauth2.googleapis.com/token')
SECURE = BASE.startswith('https://'); COOKIE = '__Host-sesion' if SECURE else 'sesion'
DIA = 86400; OLVIDO = 180 * DIA; MAX_BODY = 4 << 20; MAX_VAL = 64 << 10; MAX_ITEMS = 20000; DIAS_REG = 14; MAX_REG = 20000
HORA = ZoneInfo('Europe/Madrid'); MAIL = re.compile(r'^[^@\s]{1,64}@[^@\s]+\.[^@\s]{2,}$')

SQL = '''
create table if not exists usuario(id integer primary key autoincrement, correo text unique not null, clave text, admin int not null default 0, rev int not null default 0, creado int not null);
create table if not exists sesion(h text primary key, usuario int not null, caduca int not null);
create table if not exists aparato(id integer primary key autoincrement, h text unique not null, usuario int not null, nombre text not null, tipo text not null, creado int not null, visto int not null, equipo text);
create table if not exists invitacion(h text primary key, correo text not null, admin int not null, caduca int not null);
create table if not exists enlace(h text primary key, codigo text unique not null, nombre text not null, tipo text not null, caduca int not null, usuario int, aparato int, equipo text, listas int);
create table if not exists cifrado(usuario int not null, h blob not null, b blob not null, t int not null, rev int not null, primary key(usuario, h)) without rowid;
create index if not exists cifrado_rev on cifrado(usuario, rev);
create table if not exists registro(id integer primary key autoincrement, usuario int not null, t int not null, b blob not null);
create index if not exists registro_t on registro(usuario, t);
'''
now = lambda: int(time.time())
sha = lambda s: hashlib.sha256(s.encode()).hexdigest()

class Bd:
    """Una conexión por operación. Las escrituras se serializan; quien espera cambios se despierta por usuario."""
    def __init__(self, d):
        os.makedirs(d, exist_ok=True); self.f = os.path.join(d, 'cuenta.db'); self.lock = threading.RLock(); self.news = threading.Condition()
        if not os.path.exists(LLAVE):
            if os.path.exists(self.f): raise SystemExit(f'Falta la clave de cifrado ({LLAVE}). Recupérala de la copia: sin ella los datos no se pueden leer.')
            with os.fdopen(os.open(LLAVE, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), 'wb') as h: h.write(AESGCM.generate_key(256))
        k = open(LLAVE, 'rb').read(); sub = lambda n: hmac.new(k, n, hashlib.sha256).digest(); self.aes = AESGCM(sub(b'cifrar')); self.busca = sub(b'buscar')
        with self as c:
            c.executescript('pragma journal_mode=wal;' + SQL)
            for t, k, d in (('enlace', 'aparato', 'int'), ('enlace', 'equipo', 'text'), ('enlace', 'listas', 'int'), ('aparato', 'equipo', 'text')):      # bases creadas por versiones anteriores
                if not any(x['name'] == k for x in c.execute(f'pragma table_info({t})')): c.execute(f'alter table {t} add column {k} {d}')
    def __enter__(self):
        self.lock.acquire()
        try: self.c = sqlite3.connect(self.f, timeout=10); self.c.row_factory = sqlite3.Row; self.c.execute('pragma secure_delete=on')
        except BaseException: self.lock.release(); raise
        return self.c
    def __exit__(self, e, *_):
        try: self.c.rollback() if e else self.c.commit()
        finally: self.c.close(); self.lock.release()
    def h(self, u, k): return hmac.new(self.busca, f'{u}|{k}'.encode(), hashlib.sha256).digest()
    def equipo(self, o): e = str(o.get('equipo') or '')[:200]; return self.h('equipo', e).hex() if e else None      # solo se guarda una huella con la clave del servidor
    def enc(self, u, k, v): n = os.urandom(12); return n + self.aes.encrypt(n, json.dumps([k, v], ensure_ascii=False, separators=(',', ':')).encode(), str(u).encode())
    def dec(self, u, b): return json.loads(self.aes.decrypt(b[:12], b[12:], str(u).encode()))
bd = None

class Version:
    """Última versión de cada app publicada en GitHub: cada publicación trae solo las que cambian. Un hilo la mira cada CADA segundos y guarda los enlaces directos: la web siempre ofrece los más recientes y nadie espera a GitHub.
    Si GitHub falla, sigue la anterior, también tras reiniciar (version.json)."""
    REPO = 'macxado/viniptv'; FIN = {'apk': '.apk', 'wgt': '.wgt', 'exe': '-windows.exe'}; API = os.environ.get('NOVEDADES', f'https://api.github.com/repos/{REPO}/releases?per_page=20'); CADA = int(os.environ.get('CADA', 300))
    def __init__(self, d):
        self.f = os.path.join(d, 'version.json'); self.d = None; self.etag = ''
        try: self.d = json.load(open(self.f)); self.d = {'a': {k: {'v': self.d.get('v'), 'fecha': self.d.get('fecha'), **x} for k, x in self.d['a'].items()}}      # hasta la 2.8.0, una versión para todas
        except (OSError, ValueError, KeyError): self.d = None
    def lee(self, rs):
        a = dict(self.d['a']) if self.d else {}; num = lambda r: [int(n) for n in re.findall(r'\d+', r['tag_name'])]
        for r in sorted((r for r in rs if not r.get('draft') and not r.get('prerelease')), key=num):      # de la más antigua a la más nueva: se queda la última que traiga cada archivo
            for k, fin in self.FIN.items():
                x = next((x for x in r['assets'] if x['name'].endswith(fin) and x.get('state', 'uploaded') == 'uploaded'), None)
                if x and x['browser_download_url'].startswith(f'https://github.com/{self.REPO}/releases/download/'): a[k] = {'v': re.sub(r'[^0-9.]', '', r['tag_name']), 'fecha': r['published_at'][:10], 'url': x['browser_download_url'], 'mb': x['size'] / 1048576}
        return {'a': a} if len(a) == len(self.FIN) else None
    def mira(self):
        h = {'User-Agent': 'viniptv', 'Accept': 'application/vnd.github+json', **({'If-None-Match': self.etag} if self.etag else {})}      # con la etiqueta, lo que no ha cambiado no gasta consultas
        try:
            with urllib.request.urlopen(urllib.request.Request(self.API, headers=h), timeout=20) as r: d = self.lee(json.load(r)); e = r.headers.get('ETag') or ''
        except urllib.error.HTTPError as x:
            if x.code != 304: print('versión: GitHub responde', x.code, flush=True)
            return
        except Exception as x: print('versión:', type(x).__name__, flush=True); return
        if not d: return
        self.etag = e
        if d != self.d:
            with open(self.f + '.t', 'w') as h: json.dump(d, h)
            os.replace(self.f + '.t', self.f); self.d = d; print('versiones publicadas:', *(f'{k} {x["v"]}' for k, x in d['a'].items()), flush=True)
    def vigila(self):
        while True:
            try: self.mira()
            except Exception as x: print('versión:', type(x).__name__, flush=True)
            time.sleep(self.CADA)
ver = None

# ---- Contraseñas, invitaciones y sesiones
def scrypt(p, s): return hashlib.scrypt(p.encode(), salt=s, n=1 << 15, r=8, p=1, maxmem=64 << 20, dklen=32)
def hash_clave(p): s = os.urandom(16); return base64.b64encode(s + scrypt(p, s)).decode()
FALSA = hash_clave(secrets.token_hex(8))
def clave_ok(p, h): b = base64.b64decode(h or FALSA); return hmac.compare_digest(scrypt(p, b[:16]), b[16:]) and bool(h)
def baja(c, uid, correo):
    """Elimina una cuenta con todo lo suyo, y su invitación si queda alguna."""
    for t in ('cifrado', 'aparato', 'sesion', 'enlace', 'registro'): c.execute(f'delete from {t} where usuario=?', (uid,))
    c.execute('delete from invitacion where correo=?', (correo,)); c.execute('delete from usuario where id=?', (uid,))
def invitar(c, correo, admin=False, dias=7):
    t = secrets.token_urlsafe(24); c.execute('delete from invitacion where correo=?', (correo,)); c.execute('insert into invitacion values(?,?,?,?)', (sha(t), correo, int(admin), now() + dias * DIA)); return f'{BASE}/invitacion/{t}'
def clave_admin():
    try: return open(ADMIN).read().strip() if ADMIN else ''
    except OSError: return ''
def alta(c, correo, clave=None, admin=0):
    u = c.execute('select * from usuario where correo=?', (correo,)).fetchone()
    if u: c.execute('update usuario set clave=coalesce(?,clave), admin=max(admin,?) where id=?', (clave, admin, u['id'])); return u['id']
    return c.execute('insert into usuario(correo,clave,admin,creado) values(?,?,?,?)', (correo, clave, admin, now())).lastrowid
def sesion(c, u): t = secrets.token_urlsafe(32); c.execute('insert into sesion values(?,?,?)', (sha(t), u, now() + 30 * DIA)); return t

class Freno:
    """Intentos por clave en una ventana de 15 minutos."""
    def __init__(self, n): self.n = n; self.m = collections.defaultdict(list); self.l = threading.Lock()
    def lleno(self, k):
        with self.l: self.m[k] = [t for t in self.m[k] if t > time.time() - 900]; r = len(self.m[k]) >= self.n; self.m[k] or self.m.pop(k); return r
    def suma(self, k):
        with self.l: len(self.m) > 20000 and self.m.clear(); self.m[k].append(time.time())
    def limpia(self, k):
        with self.l: self.m.pop(k, None)
fallos, altas, envios = Freno(8), Freno(30), Freno(120)

# ---- Registro de errores: de quien no ha desactivado «Enviar registro» en la app, que viene encendido y lo avisa antes de enviar nada. Cifrado, por cuenta, y se borra solo a las dos semanas.
TAPA = [(re.compile(a, re.I), b) for a, b in ((r'(username|password|api_key|apikey|token|privatekey|presharedkey)(\s*[=:]\s*)[^&\s]+', r'\1\2…'), (r'/(live|movie|series|timeshift)/[^/\s]+/[^/\s]+/', r'/\1/…/…/'), (r'(https?://)[^/\s@]+@', r'\1…@'), (r'(https?://[^/\s]+)/[^/\s]+/[^/\s]+/(\d+)', r'\1/…/…/\2'))]
def caduca(c): c.execute('delete from registro where t<?', (now() - DIAS_REG * DIA,))
def apunta(c, a, o):
    """Las apps ya tapan usuarios y contraseñas; aquí se tapan otra vez por si acaso."""
    l = o.get('lineas'); ah = o.get('ahora'); ms = int(time.time() * 1000); d = ms - ah if isinstance(ah, int) and abs(ms - ah) > 5000 else 0; v = re.sub(r'[^\w.-]', '', str(o.get('version') or ''))[:20]
    if not isinstance(l, list) or len(l) > 200: raise ValueError('registro no válido')
    for x in l:
        if not isinstance(x, list) or len(x) != 2 or not isinstance(x[0], int) or not isinstance(x[1], str): raise ValueError('registro no válido')
        s = re.sub(r'[\x00-\x1f\x7f]+', ' ', x[1]).strip()[:600]
        for r, w in TAPA: s = r.sub(w, s)
        if s: c.execute('insert into registro(usuario,t,b) values(?,?,?)', (a['usuario'], min(max(x[0] + d, 0), ms) // 1000, bd.enc(a['usuario'], 'registro', [a['nombre'], a['tipo'], v, s])))
    caduca(c); c.execute('delete from registro where usuario=? and id not in (select id from registro where usuario=? order by t desc, id desc limit ?)', (a['usuario'], a['usuario'], MAX_REG))
def registro(c, u, n=300):
    """Lo más nuevo primero: hora, dispositivo, tipo, versión y texto."""
    caduca(c); return [(x['t'], *bd.dec(u, x['b'])[1]) for x in c.execute('select t, b from registro where usuario=? order by t desc, id desc limit ?', (u, n))]
def barre():
    while True:
        try:
            with bd as c: caduca(c)
        except Exception as x: print('registro:', type(x).__name__, flush=True)
        time.sleep(3600)

# ---- Sincronización
def via(c, u, i):
    """En qué dispositivos se usa el WireGuard de una lista, si se ha elegido en la web: {id del aparato: 1 si está desactivado}. Quien no sale sigue lo que diga «wg/<lista>».
    Va cifrado como «via/<lista>» y nunca sale de aquí: a cada aparato se le manda su «wg/<lista>» ya con lo suyo. Así vale para todas las versiones de las apps."""
    x = c.execute('select b from cifrado where usuario=? and h=?', (u, bd.h(u, 'via/' + i))).fetchone(); return (x and bd.dec(u, x['b'])[1]) or {}
def propio(c, u, l, a):
    """Lo que recibe el aparato [a]."""
    o = []
    for x in l:
        k, v = x['k'], x['v']
        if k.startswith('via/'): continue
        if k.startswith('wg/') and isinstance(v, dict):
            m = via(c, u, k[3:])
            if str(a) in m: x = {**x, 'v': con_off(v, m[str(a)])}
        o.append(x)
    return o
def con_off(v, off): return {**{k: z for k, z in v.items() if k != 'off'}, **({'off': 1} if off else {})}
def muda(c, u, viejos, a):
    """El mismo equipo con otro id, tras reinstalar: conserva en qué listas usa WireGuard."""
    viejos = {str(i) for i in viejos}
    if not viejos: return
    l = {x['k']: x['v'] for x in leer(c, u, 0)[1] if x['k'].startswith(('via/', 'wg/')) and x['v']}; ms = int(time.time() * 1000)
    for k, m in l.items():
        if k.startswith('via/') and viejos & set(m) and 'wg/' + k[4:] in l:
            n = {i: z for i, z in m.items() if i not in viejos}; n.setdefault(str(a), next(m[i] for i in m if i in viejos)); aplicar(c, u, [{'k': k, 'v': n, 't': ms}, {'k': 'wg/' + k[4:], 'v': l['wg/' + k[4:]], 't': ms}], None)
def aplicar(c, u, cambios, ahora, a=None):
    """Guarda lo que sea más nuevo que lo que hay. La hora del aparato se corrige con la del servidor. [a]: el aparato que lo manda; nada, si es la web."""
    ms = int(time.time() * 1000); d = ms - ahora if isinstance(ahora, int) and abs(ms - ahora) > 5000 else 0; rev = c.execute('select rev from usuario where id=?', (u,)).fetchone()[0]; r0 = rev
    n = c.execute('select count(*) from cifrado where usuario=?', (u,)).fetchone()[0]; fuera = []
    for x in cambios:
        k, v, t = x.get('k'), x.get('v'), x.get('t')
        if not isinstance(k, str) or not 0 < len(k) <= 600 or not isinstance(t, int): raise ValueError('cambio no válido')
        if a and k.startswith('via/'): continue
        t = min(max(t + d, 0), ms); h = bd.h(u, k); old = c.execute('select t, b from cifrado where usuario=? and h=?', (u, h)).fetchone()
        if old and old['t'] >= t: continue
        if k.startswith('wg/') and (m := via(c, u, k[3:])):
            if v is None: fuera.append({'k': 'via/' + k[3:], 'v': None, 't': ms})
            elif a and str(a) in m and isinstance(v, dict):      # con WireGuard elegido por dispositivo, activarlo o desactivarlo en uno no cambia los demás
                off = int(bool(v.get('off'))); viejo = old and bd.dec(u, old['b'])[1]; v = con_off(v, isinstance(viejo, dict) and viejo.get('off'))
                if m[str(a)] != off: fuera.append({'k': 'via/' + k[3:], 'v': {**m, str(a): off}, 't': ms})
        b = bd.enc(u, k, v)
        if len(b) > MAX_VAL: raise ValueError('dato demasiado grande')
        if not old:
            n += 1
            if n > MAX_ITEMS: raise ValueError('cuenta llena')
        rev += 1; c.execute('insert into cifrado values(?,?,?,?,?) on conflict(usuario,h) do update set b=excluded.b,t=excluded.t,rev=excluded.rev', (u, h, b, t, rev))
        if v is None and k.startswith('lista/') and c.execute('select 1 from cifrado where usuario=? and h=?', (u, bd.h(u, 'wg/' + k[6:]))).fetchone(): fuera.append({'k': 'wg/' + k[6:], 'v': None, 't': ms})
    if rev != r0: c.execute('update usuario set rev=? where id=?', (rev, u))
    if fuera: aplicar(c, u, fuera, None)      # la clave privada de WireGuard no se queda aquí sin su lista, la quite quien la quite
    return rev != r0
def leer(c, u, desde):
    rev = c.execute('select rev from usuario where id=?', (u,)).fetchone()[0]
    if desde > rev: desde = 0                      # el servidor se restauró de una copia: se manda todo
    return rev, [dict(zip('kv', bd.dec(u, r['b'])), t=r['t']) for r in c.execute('select * from cifrado where usuario=? and rev>? order by rev', (u, desde))]

# ---- Listas dadas de alta en la web. El servidor nunca se conecta a ellas: las comprueba la app.
def listas(c, u):
    """Con «wg», su WireGuard, si lo tiene: va en un dato aparte, «wg/<lista>». Con «via», en qué dispositivos."""
    l = leer(c, u, 0)[1]; w = {x['k'][3:]: x['v'] for x in l if x['k'].startswith('wg/') and isinstance(x['v'], dict)}; m = {x['k'][4:]: x['v'] for x in l if x['k'].startswith('via/') and x['v']}
    return [{**x['v'], 'id': x['k'][6:], 'wg': w.get(x['k'][6:]), 'via': m.get(x['k'][6:], {})} for x in l if x['k'].startswith('lista/') and isinstance(x['v'], dict)]
def wireguard(nombre, texto):
    """Comprueba un archivo de WireGuard con las reglas de la app (WgFile en Tunnel.kt). Devuelve (dato, problema)."""
    def clave(s):
        try: return len(base64.b64decode(s, validate=True)) == 32
        except ValueError: return False
    en = ''; yo = {}; otros = []
    if len(texto) > 20000: return None, 'Este archivo no es de WireGuard.'
    for l in texto.lstrip('\ufeff').splitlines():
        l = l.split('#')[0].strip()
        if not l or l[0] == ';': continue
        if l[0] == '[':
            en = l.strip('[] ').lower()
            if en == 'peer': otros.append({})
            continue
        k, _, v = l.partition('='); m = yo if en == 'interface' else otros[-1] if en == 'peer' else {}; m[k.strip().lower()] = v.strip()
    if not yo.get('privatekey'): return None, 'Este archivo no es de WireGuard.'
    con = [x for x in otros if x.get('endpoint')]
    if not clave(yo['privatekey']) or any(not clave(x.get('publickey', '')) or x.get('presharedkey') and not clave(x['presharedkey']) for x in con): return None, 'El archivo de WireGuard tiene una clave que no es válida.'
    if not yo.get('address'): return None, 'Al archivo de WireGuard le falta la dirección (Address).'
    if not con: return None, 'Al archivo de WireGuard le falta el servidor (Endpoint).'
    if any(not re.fullmatch(r'(\[[0-9a-fA-F:.]+\]|[^\s:/\[\]]+):\d{1,5}', x['endpoint']) or not 0 < int(x['endpoint'].rsplit(':', 1)[1]) < 65536 for x in con): return None, 'El servidor del archivo de WireGuard (Endpoint) no es válido.'
    if not all(x.get('allowedips') for x in con): return None, 'Al archivo de WireGuard le faltan las direcciones permitidas (AllowedIPs).'
    return {'n': re.sub(r'[\x00-\x1f\x7f]', '', re.sub(r'(\.conf)?(\.txt)?$', '', nombre.strip(), flags=re.I))[:60].strip() or 'WireGuard', 't': texto.strip()}, ''
def quitar_lista(c, u, i):
    """La borra con sus favoritos, grupos y progreso de todos los perfiles, como hacen las apps. Los dispositivos la eliminan al sincronizar."""
    k = [x['k'] for x in leer(c, u, 0)[1] if x['v'] is not None and (x['k'] == 'lista/' + i or x['k'].startswith(('d/', 'k/')) and x['k'].split('/')[2:3] == [i] or x['k'].startswith(f'b/{i}/'))]
    aplicar(c, u, [{'k': x, 'v': None, 't': int(time.time() * 1000)} for x in k], None)
# ---- Perfiles y su foto. La foto llega recortada por el navegador; se comprueba y se guarda cifrada como un dato más: «foto/<perfil>», JPEG en base64.
TONOS = (('Arcilla', '#8f5a48'), ('Salvia', '#5f7360'), ('Pizarra', '#4d6475'), ('Arena', '#8a744e'), ('Vino', '#7a434c'), ('Ceniza', '#625d56')); MAX_PERF = 8; MAX_FOTO = 45000      # los mismos tonos que ui.TINTS
def perfiles(c, u):
    d = {x['k']: x['v'] for x in leer(c, u, 0)[1] if x['k'].startswith(('perfil/', 'foto/'))}
    return sorted(({'id': k[7:], 'n': str(v.get('n') or 'Perfil'), 'c': v['c'] if v.get('c') in range(len(TONOS)) else 0, 'foto': d.get('foto/' + k[7:])} for k, v in d.items() if k.startswith('perfil/') and isinstance(v, dict)), key=lambda p: (p['id'] != 'p1', len(p['id']), p['id']))
def quitar_perfil(c, u, i):
    k = [x['k'] for x in leer(c, u, 0)[1] if x['v'] is not None and (x['k'] in ('perfil/' + i, 'foto/' + i, 'kid/' + i, 'pide/' + i) or x['k'].startswith((f'd/{i}/', f'aj/{i}/', f'k/{i}/')))]
    aplicar(c, u, [{'k': x, 'v': None, 't': int(time.time() * 1000)} for x in k], None)
# ---- Claves de API y PIN del control parental: ajustes comunes, «aj/<clave>». La web nunca enseña una clave guardada ni conoce el PIN; solo puede quitarlos.
APIS = (('tmdb', 'TMDB', 'Imágenes, reparto, Top 10 y recomendaciones.', 'https://www.themoviedb.org/settings/api'), ('omdb', 'OMDb', 'Notas de IMDb y Rotten Tomatoes. Necesita también la de TMDB.', 'https://www.omdbapi.com/apikey.aspx'), ('osub', 'OpenSubtitles', 'Subtítulos de internet para películas y series.', 'https://www.opensubtitles.com/consumers'))
def comunes(c, u): return {x['k'][3:] for x in leer(c, u, 0)[1] if x['k'] in ('aj/tmdb', 'aj/omdb', 'aj/osub', 'aj/pin', 'aj/sendLog') and x['v']}
def limpia_foto(s):
    """Comprueba que es un JPEG pequeño y le quita lo que no es imagen (ubicación, cámara, comentarios)."""
    mal = ValueError('La foto no es válida. Prueba con otra.')
    try: b = base64.b64decode(s, validate=True)
    except ValueError: raise mal from None
    if not 100 < len(b) <= MAX_FOTO or b[:2] != b'\xff\xd8': raise mal
    o = b'\xff\xd8'; i = 2; mide = False
    while i + 4 <= len(b) and b[i] == 0xff:
        m, n = b[i + 1], int.from_bytes(b[i + 2:i + 4], 'big')
        if n < 2 or i + 2 + n > len(b): break
        if m in (0xc0, 0xc1, 0xc2):
            al, an = int.from_bytes(b[i + 5:i + 7], 'big'), int.from_bytes(b[i + 7:i + 9], 'big'); mide = 0 < al <= 1024 and 0 < an <= 1024
        if m == 0xda:
            if mide: return base64.b64encode(o + b[i:]).decode()
            break
        if not (0xe1 <= m <= 0xef or m == 0xfe): o += b[i:i + 2 + n]
        i += 2 + n
    raise mal
def ua_de(x): u = x.get('ua', ''); return {'ua': u} if not u or u in [n for _, n in UAS] else {'ua': '*', 'otro': u}
def nuevo_id(l):
    n = int(time.time() * 1000); i = ''
    while n: n, r = divmod(n, 36); i = '0123456789abcdefghijklmnopqrstuvwxyz'[r] + i
    return l + i
# Los mismos que ofrecen las apps (UAS en settings.js y en ui/Setup.kt)
UAS = (('VLC', 'VLC/3.0.21 LibVLC/3.0.21'), ('IPTV Smarters', 'IPTVSmartersPlayer'), ('TiviMate', 'TiviMate/5.1.6 (Android TV)'), ('Kodi', 'Kodi/21.1 (X11; Linux x86_64) App_Bitness/64 Version/21.1'), ('okhttp (Android)', 'okhttp/4.12.0'), ('FFmpeg', 'Lavf/60.16.100'),
    ('Chrome en Windows', 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36'))
def nueva_lista(f, x=None):
    """Datos de acceso con las mismas claves y reglas que las apps (check en app/js/source.js). Devuelve (lista, problema).
    Con [x], cambia esa lista: lo que nunca se enseña (contraseña y dirección) puede llegar vacío, y entonces no cambia."""
    if x:
        igual = x.get('type') == 'm3u' and not f.get('url', '').strip(); f = {**f, 't': x.get('type')}
        if x.get('type') != 'm3u' and not f.get('clave', '').strip():
            v, e = nueva_lista({**f, 'clave': '-'})
            if e: return None, e
            if v['pass'] == '-':
                if v['server'] != x.get('server'): return None, 'Al cambiar de servidor, escribe también la contraseña.'
                f['clave'] = x.get('pass', '')
        if igual: f['url'] = 'http://-'
        v, e = nueva_lista(f)
        if e: return None, e
        if igual: v['url'] = x['url']; v['name'] = x.get('name', '') if v['name'] == '-' else v['name']
        return {**{k: w for k, w in x.items() if k in ('epgUrl', 'fmt', 'alt')}, **v}, ''
    g = lambda k: re.sub(r'[\x00-\x1f\x7f]', '', f.get(k, '')).strip()[:2000]
    v = {'type': 'm3u' if f.get('t') == 'm3u' else 'xtream', 'name': g('nombre')[:60]}; web = lambda a: a if re.match(r'https?://', a, re.I) else 'http://' + a
    a = g('url') if v['type'] == 'm3u' else g('servidor'); x = re.match(r'(https?://.+?)/(?:get|player_api|xmltv)\.php\?(.*)$', a, re.I); q = dict(urllib.parse.parse_qsl(x[2])) if x else {}
    # Una dirección completa de un panel Xtream vale en los dos formularios: con Xtream hay mejor guía, fichas y temporadas.
    if q.get('username') and q.get('password'): v.update(type='xtream', server=x[1], user=q['username'], **{'pass': q['password']})
    elif v['type'] == 'm3u':
        if not a: return None, 'Escribe la dirección de la lista.'
        v['url'] = web(a)
    else:
        if not a or not g('usuario') or not g('clave'): return None, 'Escribe el servidor, el usuario y la contraseña.'
        v.update(server=re.sub(r'/(c|player_api\.php.*|get\.php.*)?/*$', '', web(a), flags=re.I), user=g('usuario'), **{'pass': g('clave')})
    try: h = urllib.parse.urlsplit(v.get('server') or v['url']); h.port; h = h.hostname
    except ValueError: h = None
    if not h or ' ' in h: return None, 'La dirección no es válida.'
    v['ua'] = g('otro' if f.get('ua') == '*' else 'ua')[:300]
    if f.get('ua') == '*' and not v['ua']: return None, 'Escribe el User-Agent o elige uno de la lista.'
    v['name'] = v['name'] or h; return {k: w for k, w in v.items() if w}, ''

# ---- Páginas
CSS = '''*{box-sizing:border-box;margin:0}:root{color-scheme:dark}html{background:#0d0c0b}body{font:500 17px/1.5 Geist,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;color:#efe9df;max-width:480px;margin:0 auto;padding:max(26px,env(safe-area-inset-top)) 22px 60px;min-height:100vh}
.m{margin-bottom:56px;display:flex;flex-wrap:wrap;align-items:center;justify-content:space-between;gap:12px}.m svg{display:block;height:23px}.m>a{display:block;padding:10px 0;margin:-10px 0;border-radius:8px}.n{position:relative;z-index:0;display:flex;gap:4px;padding:4px;border-radius:26px;background:#1d1b1899}.n a{min-height:44px;padding:0 14px;display:flex;align-items:center;border-radius:22px;color:#a8a196;font-size:15px;text-decoration:none}.n a[aria-current]{background:#3a3530b3;color:#efe9df;font-weight:600}
.y.pie{margin-top:40px}p a{color:#efe9df;text-underline-offset:3px}
h1{font-size:34px;line-height:1.12;letter-spacing:-.03em;font-weight:600;text-wrap:balance}h2{font-size:20px;font-weight:600;letter-spacing:-.015em;margin:40px 0 6px}p{color:#a8a196;margin-top:10px}form{margin-top:26px}
label{display:block;font-size:14px;color:#a8a196;margin:16px 0 6px}textarea{display:block;width:100%;padding:12px 16px;border:1px solid #3a3530;border-radius:14px;background:#161412;color:#efe9df;font:14px/1.45 ui-monospace,Menlo,monospace;resize:vertical}textarea:focus{outline:2px solid #efe9df;border-color:transparent}input,select{width:100%;height:52px;padding:0 16px;border:1px solid #3a3530;border-radius:14px;background:#161412;color:#efe9df;font:inherit}input:focus,select:focus{outline:2px solid #efe9df;outline-offset:0;border-color:transparent}select{appearance:none;-webkit-appearance:none;padding-right:44px;text-overflow:ellipsis;background:#161412 linear-gradient(45deg,transparent 50%,#a8a196 50%) calc(100% - 24px) 23px/6px 6px no-repeat;background-image:linear-gradient(45deg,transparent 50%,#a8a196 50%),linear-gradient(135deg,#a8a196 50%,transparent 50%);background-position:calc(100% - 24px) 23px,calc(100% - 18px) 23px}.y{font-size:14px;margin-top:8px}@supports selector(:has(a)){form:not(:has(option[value="*"]:checked)) .ua{display:none}}
button,.b{display:flex;align-items:center;justify-content:center;gap:10px;width:100%;min-height:52px;margin-top:22px;border:0;border-radius:26px;background:#efe9df;color:#12100e;font:600 17px/1 Geist,system-ui,sans-serif;text-decoration:none;cursor:pointer}button:active,.b:active{border-radius:16px}button:focus-visible,.b:focus-visible,a:focus-visible{outline:3px solid #c8a46a;outline-offset:3px}
.s{background:#1d1b18;color:#efe9df}.o{display:flex;align-items:center;gap:14px;color:#6b645a;font-size:14px;margin:26px 0 4px}.o:before,.o:after{content:"";flex:1;height:1px;background:#2a2622}
.c{font:600 38px/1 ui-monospace,Menlo,monospace;letter-spacing:.08em;margin-top:28px}.e{background:#3b1d19;color:#f6cfc9;border-radius:14px;padding:14px 16px;margin-top:22px}.k{background:#1b2114;color:#c3d8b4;border-radius:14px;padding:14px 16px;margin-top:22px;overflow-wrap:anywhere}
.t{display:flex;gap:4px;margin-top:26px;padding:4px;border-radius:26px;background:#161412}.t a{flex:1;min-height:48px;display:flex;align-items:center;justify-content:center;border-radius:24px;color:#a8a196;text-decoration:none}.t a[aria-current]{background:#2a2622;color:#efe9df;font-weight:600}
ul{list-style:none;padding:0}li{display:flex;align-items:center;justify-content:space-between;gap:16px;padding:14px 0;border-bottom:1px solid #26231f}li small{display:block;color:#928b7f}li form,li button{margin:0}li button{width:auto;min-height:44px;padding:0 18px;font-size:15px}li>:first-child{min-width:0;overflow-wrap:anywhere}li a.p{display:flex;align-items:center;gap:14px;flex:1;min-height:44px;color:inherit;text-decoration:none}li a.p:after{content:"";width:9px;height:9px;margin-left:auto;margin-right:6px;border:solid #928b7f;border-width:2px 2px 0 0;transform:rotate(45deg)}
.av{flex:none;position:relative;width:48px;height:48px;border-radius:50%;overflow:hidden;display:flex;align-items:center;justify-content:center;font-weight:600;font-size:21px}.av.g{width:128px;height:128px;font-size:56px;margin:28px auto 0}.av img,.av canvas{position:absolute;inset:0;width:100%;height:100%;object-fit:cover}[hidden]{display:none!important}.fi{position:relative}.fi input{position:absolute;inset:0;opacity:0;height:100%;cursor:pointer}.fi:focus-within{outline:3px solid #c8a46a;outline-offset:3px}
fieldset{border:0;padding:0;margin-top:18px}legend{font-size:14px;color:#a8a196;margin-bottom:8px;padding:0}.co{display:flex;gap:4px;justify-content:space-between}.co label{margin:0;padding:4px;border-radius:50%;cursor:pointer}.co input{appearance:none;-webkit-appearance:none;display:block;width:40px;height:40px;padding:0;border:0;border-radius:50%;background:var(--c);cursor:pointer}.co input:checked{box-shadow:0 0 0 3px #0d0c0b,0 0 0 6px #efe9df}
li .x{flex:none;width:44px;min-height:44px;margin:0;border-radius:22px}.sal{margin-top:40px}.sal button{margin:0}.tit .sal{display:none}
@media (hover:hover){.s:hover{background:#2a2622}button:not(.s):hover,.b:not(.s):hover{background:#fff}.n a:hover{color:#efe9df}}
/* Ordenador: la cabecera de Descargas, los formularios centrados y Cuenta y Privacidad (.an) a todo el ancho */
@media (min-width:900px){body{max-width:1200px;padding-top:26px;padding-bottom:80px}.m{margin-bottom:0;flex-wrap:nowrap;min-height:52px}.m svg{height:30px}.n a{padding:0 20px;font-size:17px}
main{max-width:480px;margin:clamp(56px,10vh,112px) auto 0}h1{font-size:44px;line-height:1.05;letter-spacing:-.04em}
.an{max-width:none;margin-top:clamp(44px,7vh,72px)}.an h1{font-size:60px;line-height:1.02;letter-spacing:-.045em}.tit{display:flex;align-items:flex-end;justify-content:space-between;gap:32px;margin-bottom:36px}.tit p{font-size:19px;margin-top:12px}.tit .sal{display:block;margin:0}.sal button{width:auto;padding:0 24px}.re .sal{display:none}.an>.k,.an>.e{margin:0 0 16px;border-radius:24px;padding:18px 24px}.an>button[data-copiar]{width:auto;padding:0 28px;margin:0 0 24px!important}
.re{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}.col{display:flex;flex-direction:column;gap:16px}.col:last-child:nth-child(odd){grid-column:1/-1}.z{padding:30px 32px 32px;border-radius:36px;background:#1d1b188c;box-shadow:inset 0 0 0 1px #efe9df14}.col:not(:last-child)>.z:last-of-type,.col:nth-child(2)>.z{flex:1}.z>form{max-width:520px}.z h2{margin-top:0;font-size:24px;letter-spacing:-.025em}
.z>.b,.z>form>button{width:auto;padding:0 28px}.z>.b{display:inline-flex}.z .s{background:#3a3530b3}.z input{background:#0d0c0ba6}.z li{border-color:#efe9df17}.z li:last-child{border:0}.z ul+.b{margin-top:16px}
.pf{display:grid;grid-template-columns:repeat(auto-fill,minmax(108px,1fr));gap:20px 16px;margin:18px 0 10px}.pf li{display:block;padding:0;border:0}.pf li a.p{flex-direction:column;gap:12px;text-align:center}.pf li a.p:after{display:none}.pf .av{width:100%;height:auto;aspect-ratio:4/5;border-radius:26px;font-size:46px}.pf a:hover .av,.pf a:focus-visible .av{box-shadow:0 0 0 3px #efe9df}.pf a:focus-visible{outline:0}
.tx{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:44px 72px;margin-top:52px}.tx h2{margin-top:0;font-size:24px;letter-spacing:-.025em}.tx p{max-width:56ch}}
@media (hover:hover) and (min-width:900px){.z .s:hover{background:#4a443d}}'''
esc = lambda s: html.escape(str(s), quote=True)
G = '<svg width="18" height="18" viewBox="0 0 48 48" aria-hidden="true"><path fill="#EA4335" d="M24 9.5c3.5 0 6.600 1.200 9.100 3.600l6.800-6.800C35.900 2.400 30.500 0 24 0 14.600 0 6.500 5.400 2.600 13.200l7.900 6.200C12.400 13.700 17.700 9.500 24 9.500z"/><path fill="#4285F4" d="M46.980 24.550c0-1.570-.15-3.090-.38-4.550H24v9.020h12.940c-.58 2.960-2.260 5.480-4.780 7.180l7.730 6c4.510-4.180 7.090-10.360 7.090-17.650z"/><path fill="#FBBC05" d="M10.530 28.590c-.48-1.450-.76-2.990-.76-4.590s.27-3.140.76-4.590l-7.980-6.190C.92 16.460 0 20.120 0 24s.92 7.540 2.560 10.780l7.970-6.190z"/><path fill="#34A853" d="M24 48c6.480 0 11.930-2.130 15.890-5.810l-7.730-6c-2.150 1.450-4.920 2.300-8.160 2.300-6.260 0-11.570-4.220-13.470-9.910l-7.980 6.190C6.510 42.620 14.620 48 24 48z"/></svg>'
LOGO = '<svg viewBox="0 0 1246.8 268.7" role="img" aria-label="VINIPTV"><path fill="#c8a46a" d="M0 31.4A31.4 31.4 0 0 1 47.17 4.25L224.37 107.2A31.4 31.4 0 0 1 224.37 161.5L47.17 264.45A31.4 31.4 0 0 1 0 237.3ZM33 94.9L71.8 158.6L110.6 94.9ZM131.6 94.9L82.7 174.9L103.2 208.1L171 94.9Z"/><path fill="#efe9df" d="M312.4 74.8L335.9 74.8L381.9 163.2L427.9 74.8L451.4 74.8L389 195.15L374.8 195.15ZM494.4 74.8L516 74.8L516 195.15L494.4 195.15ZM574.4 74.8L590.2 74.8L672.2 157.4L672.2 74.8L693.5 74.8L693.5 195.15L680.6 195.15L595.5 109.6L595.5 195.15L574.4 195.15ZM751.9 74.8L773.5 74.8L773.5 195.15L751.9 195.15ZM831.5 74.8L901.9 74.8A38.1 38.1 0 0 1 901.9 151L852.6 151L852.6 195.15L831.5 195.15ZM852.6 92.7L852.6 133.6L898.8 133.6A20.45 20.45 0 0 0 898.8 92.7ZM972.1 74.8L1080.4 74.8L1080.4 92.65L1037.1 92.65L1037.1 195.15L1016 195.15L1016 92.65L972.1 92.65ZM1107.8 74.8L1131.3 74.8L1177.3 163.2L1223.3 74.8L1246.8 74.8L1184.4 195.15L1170.2 195.15Z"/></svg>'
SECC = '<nav class="n" aria-label="Secciones"><a href="/" aria-current="page">Cuenta</a><a href="/descargas">Descargas</a></nav>'
# Botón para volver arriba, en todas las páginas y en Descargas. Solo aparece al bajar.
UPCSS = '.up{position:fixed;z-index:9;right:max(16px,env(safe-area-inset-right));bottom:max(20px,env(safe-area-inset-bottom));width:52px;height:52px;min-height:0;margin:0;padding:0;display:flex;align-items:center;justify-content:center;border:1px solid #3a3530;border-radius:26px;background:#2a2622;color:#efe9df;cursor:pointer;opacity:0;visibility:hidden;transform:translateY(12px);transition:opacity .2s,transform .2s,visibility .2s}.up.on{opacity:1;visibility:visible;transform:none}button.up:not(.s):hover{background:#3a3530}.up:active{border-radius:18px}.up:focus-visible{outline:3px solid #c8a46a;outline-offset:3px}@media (prefers-reduced-motion:reduce){.up{transition:none}}'
UPJS = "(function(){var b=document.getElementById('up'),q=false;function v(){q=false;b.classList.toggle('on',scrollY>320)}addEventListener('scroll',function(){if(!q){q=true;requestAnimationFrame(v)}},{passive:true});b.onclick=function(){scrollTo({top:0,behavior:matchMedia('(prefers-reduced-motion:reduce)').matches?'auto':'smooth'});var l=document.querySelector('a[aria-label=VINIPTV]');if(l)l.focus({preventScroll:true})};v()})()"
UPH = "'sha256-" + base64.b64encode(hashlib.sha256(UPJS.encode()).digest()).decode() + "'"
UP = f'<button type="button" class="up" id="up" aria-label="Volver arriba"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.200" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 19V5M5.500 11.500 12 5l6.500 6.500"/></svg></button><script>{UPJS}</script>'
# El play de la marca, entero y centrado detrás de todo.
FONCSS = '''.fon{position:fixed;top:0;left:0;right:0;height:100vh;z-index:-1;overflow:hidden;pointer-events:none;background:radial-gradient(70vmin 70vmin at 50% 50%,#c8a46a14,transparent 75%)}.fon svg{position:absolute;top:50%;left:50%;width:min(88vw,80vh);height:auto;transform:translate(-50%,-50%)}'''
# Cambiar entre Cuenta, Descargas y Privacidad sin recargar: solo se cambia el contenido; el fondo y el botón de subir no se tocan y la pestaña se desliza. Va igual en todos los navegadores (Firefox no
# tiene transiciones entre páginas). Sin JavaScript, o si algo falla, son enlaces normales. Cada script se ejecuta una sola vez: Descargas se guarda montada y el de Cuenta escucha en el documento.
NAVJS = """(function(){var RUTAS={'/':1,'/descargas':1,'/privacidad':1},aqui=location.pathname,turno=0,listo={},guardadas={},hechos={},quieto=matchMedia('(prefers-reduced-motion:reduce)');
function fijo(e){return e.id==='up'||e.classList&&e.classList.contains('fon')}
function vista(d){return [].filter.call(d.body.childNodes,function(e){return !fijo(e)&&e.nodeName!=='SCRIPT'})}
function guiones(d){return [].map.call(d.querySelectorAll('script'),function(s){return s.textContent})}
addEventListener('DOMContentLoaded',function(){guiones(document).forEach(function(s){hechos[s]=1})});
function trae(p){var l=listo[p];if(l&&Date.now()-l.t<8000)return l.p;var q=fetch(p,{credentials:'same-origin'}).then(function(r){if(!r.ok||new URL(r.url).pathname!==p)throw 0;return r.text()}).then(function(t){var d=new DOMParser().parseFromString(t,'text/html');return{v:vista(d).map(function(e){return document.adoptNode(e)}),s:guiones(d),e:d.getElementById('est').textContent,t:d.title}});listo[p]={t:Date.now(),p:q};q.catch(function(){delete listo[p]});return q}
function anima(l,k,o){return quieto.matches?Promise.resolve():Promise.all(l.map(function(e){return e.animate?new Promise(function(f){var a=e.animate(k,o);a.onfinish=a.oncancel=f}):0}))}
function cuerpo(l){return l.filter(function(e){return e.nodeType===1&&e.nodeName!=='HEADER'&&e.nodeName!=='svg'})}
function pestana(){return document.querySelector('header nav a[aria-current]')}
function va(p,atras){var n=++turno,g=guardadas[p];Promise.all([g||trae(p),anima(cuerpo(vista(document)),[{opacity:1},{opacity:0}],{duration:120,easing:'ease-in',fill:'forwards'})]).then(function(x){if(n!==turno)return;var w=x[0],v=vista(document),a=pestana(),r=a&&a.getBoundingClientRect(),foco=document.activeElement&&document.activeElement.closest('header nav'),est=document.getElementById('est');
v.forEach(function(e){if(e.getAnimations)e.getAnimations().forEach(function(z){z.cancel()})});if(aqui==='/descargas')guardadas[aqui]={v:v,s:[],e:est.textContent,t:document.title};delete listo[p];
if(!atras)history.pushState(null,'',p);aqui=p;document.title=w.t;v.forEach(function(e){e.remove()});est.textContent=w.e;var up=document.getElementById('up');w.v.forEach(function(e){document.body.insertBefore(e,up)});
w.s.forEach(function(s){if(hechos[s])return;hechos[s]=1;var e=document.createElement('script');e.textContent=s;document.body.appendChild(e)});scrollTo(0,0);dispatchEvent(new Event('resize'));
var b=pestana();if(foco&&b)b.focus({preventScroll:true});if(a&&b&&b.animate&&!quieto.matches){var q=b.getBoundingClientRect(),m=document.createElement('i'),c=getComputedStyle(b);m.setAttribute('aria-hidden','true');m.style.cssText='position:absolute;z-index:-1;pointer-events:none;left:'+(b.offsetLeft)+'px;top:'+(b.offsetTop)+'px;width:'+q.width+'px;height:'+q.height+'px;border-radius:22px;background:'+c.backgroundColor;b.parentNode.appendChild(m);b.style.background='transparent';
m.animate([{transform:'translateX('+(r.left-q.left)+'px)',width:r.width+'px'},{transform:'none',width:q.width+'px'}],{duration:320,easing:'cubic-bezier(.2,.8,.2,1)'}).onfinish=function(){m.remove();b.style.background=''}}
anima(cuerpo(w.v),[{opacity:0,transform:'translateY(10px)'},{opacity:1,transform:'none'}],{duration:320,easing:'cubic-bezier(.2,.8,.2,1)'})}).catch(function(){if(n===turno)location.href=p})}
function enlace(e){var a=e.target.closest&&e.target.closest('a[href]');return a&&a.origin===location.origin&&!a.search&&!a.hash&&!a.target&&RUTAS[a.pathname]&&a.pathname!==aqui?a.pathname:''}
if(!RUTAS[aqui]||!window.fetch||!window.DOMParser)return;
document.addEventListener('click',function(e){if(e.defaultPrevented||e.button||e.metaKey||e.ctrlKey||e.shiftKey||e.altKey)return;var p=enlace(e);if(p){e.preventDefault();va(p)}});
document.addEventListener('pointerover',function(e){var p=enlace(e);if(p&&!guardadas[p])trae(p)});
addEventListener('popstate',function(){if(location.pathname!==aqui)RUTAS[location.pathname]?va(location.pathname,1):location.reload()})})()"""
NAVH = "'sha256-" + base64.b64encode(hashlib.sha256(NAVJS.encode()).digest()).decode() + "'"
_P = re.search(r'd="(M0 31.*?)"', LOGO)[1]
FON = f'<div class="fon" aria-hidden="true"><svg viewBox="-4 -4 247 277"><defs><linearGradient id="fa" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#c8a46a" stop-opacity=".17"/><stop offset="1" stop-color="#c8a46a" stop-opacity=".07"/></linearGradient><linearGradient id="fb" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#f3dcb0" stop-opacity=".34"/><stop offset="1" stop-color="#c8a46a" stop-opacity=".16"/></linearGradient></defs><path fill="url(#fa)" stroke="url(#fb)" stroke-width=".7" d="{_P}"/></svg></div>'
PIE = '<p class="y pie"><a href="/privacidad">Privacidad</a></p>'
def pagina(t, cuerpo, nav=False, pie=PIE, cl=''): return f'<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="theme-color" content="#0d0c0b"><meta name="robots" content="noindex"><title>{esc(t)} · VINIPTV</title>{ICONO}<style>{LETRA}{UPCSS}{FONCSS}</style><style id="est">{CSS}</style></head><body>{FON}<header class="m"><a href="/" aria-label="VINIPTV">{LOGO}</a>{SECC if nav else ""}</header><main{cl and f' class="{cl}"'}>{cuerpo}{pie}</main>{UP}<script>{NAVJS}</script></body></html>'
# La política de seguridad solo permite los scripts de este archivo, por su huella: este, el de los perfiles y el del botón de subir.
JS = "document.addEventListener('click',function(e){var b=e.target.closest('[data-copiar]');if(!b)return;var t=b.getAttribute('data-copiar');function ok(){b.textContent='Enlace copiado';setTimeout(function(){b.textContent='Copiar enlace'},2500)}function no(){var r=document.createRange();r.selectNodeContents(document.getElementById('enlace'));var s=getSelection();s.removeAllRanges();s.addRange(r);b.textContent='Copia el enlace seleccionado'}if(navigator.clipboard)navigator.clipboard.writeText(t).then(ok,no);else no()})"
JSH = "'sha256-" + base64.b64encode(hashlib.sha256(JS.encode()).digest()).decode() + "'"
# El de la página de un perfil: recorta la foto en cuadrado, la reduce y la enseña. Al volver a dibujarla se pierden los datos ocultos del archivo.
JSP = "(function(){var d=document,q=function(i){return d.getElementById(i)},fi=q('foto-f'),h=q('foto'),e=q('foto-e'),cv=q('foto-v'),n=q('nombre'),l=q('inicial'),av=q('av');q('foto-b').hidden=false;function mal(){h.value='';e.hidden=false}fi.onchange=function(){var f=fi.files[0];if(!f)return;e.hidden=true;var u=URL.createObjectURL(f),i=new Image();i.onerror=function(){URL.revokeObjectURL(u);mal()};i.onload=function(){URL.revokeObjectURL(u);try{var s=Math.min(i.naturalWidth,i.naturalHeight),k=.86,b;if(!s)return mal();cv.width=cv.height=320;var g=cv.getContext('2d');g.fillStyle='#1d1b18';g.fillRect(0,0,320,320);g.imageSmoothingQuality='high';g.drawImage(i,(i.naturalWidth-s)/2,(i.naturalHeight-s)/2,s,s,0,0,320,320);do{b=cv.toDataURL('image/jpeg',k).split(',')[1];k-=.1}while(b.length>54000&&k>.2);if(b.slice(0,4)!=='/9j/'||b.length>60000)return mal();h.value=b;cv.hidden=false;var c=q('quitar');if(c)c.checked=false}catch(x){mal()}};i.src=u};n.oninput=function(){l.textContent=(n.value.trim()[0]||'').toUpperCase()};d.querySelectorAll('.co input').forEach(function(r){r.onchange=function(){av.style.background=r.style.getPropertyValue('--c')}})})()"
JSW = "(function(){var d=document,q=function(i){return d.getElementById(i)},f=q('wg-f');q('wg-b').hidden=false;f.onchange=function(){var a=f.files[0];if(!a)return;if(a.size>20000){q('wg').value='';q('wg-n').value='';q('wg-t').textContent='Ese archivo no es de WireGuard';return}var r=new FileReader();r.onload=function(){q('wg').value=r.result;q('wg-n').value=a.name;q('wg-t').textContent=a.name};r.readAsText(a);f.value=''}})()"
JSPH = "'sha256-" + base64.b64encode(hashlib.sha256(JSP.encode()).digest()).decode() + "'"
LISTA_CSP = f"default-src 'none'; img-src 'self'; font-src 'self'; script-src 'sha256-{base64.b64encode(hashlib.sha256(JSW.encode()).digest()).decode()}' {UPH} {NAVH}; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"
PERF_CSP = f"default-src 'none'; img-src 'self' blob:; font-src 'self'; script-src {JSPH} {UPH} {NAVH}; style-src 'unsafe-inline'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"
def invitado(m, l): return f'<div class="k" role="status">Enlace para {esc(m)}<div id="enlace" style="margin-top:8px;word-break:break-all;user-select:all;-webkit-user-select:all">{esc(l)}</div></div><button type="button" data-copiar="{esc(l)}" style="margin-top:12px">Copiar enlace</button><script>{JS}</script>'
def aviso(e='', k=''): return (f'<div class="e" role="alert">{esc(e)}</div>' if e else '') + (f'<div class="k" role="status">{esc(k)}</div>' if k else '')
def p_entrar(sig, e='', correo=''):
    g = f'<a class="b s" href="/google?sig={urllib.parse.quote(sig, safe="")}">{G}Continuar con Google</a><div class="o">o con correo electrónico</div>' if GID else ''
    return pagina('Entrar', f'<h1>Iniciar sesión</h1><p>Tus listas, favoritos y progreso en todos tus dispositivos.</p>{aviso(e)}{g}<form method="post" action="/entrar"{" style=margin-top:0" if g else ""}><input type="hidden" name="sig" value="{esc(sig)}"><label for="c">Correo</label><input id="c" name="correo" type="email" autocomplete="username" required value="{esc(correo)}"><label for="p">Contraseña</label><input id="p" name="clave" type="password" autocomplete="current-password" required><button>Entrar</button></form><p>Las cuentas son por invitación. ¿Has olvidado la contraseña? Pide un enlace nuevo a quien te invitó.</p>', sig == '/')
def p_clave(correo, e=''):
    return pagina('Crear cuenta', f'<h1>Crear contraseña</h1><p>Cuenta: {esc(correo)}.{" También puedes entrar con Google." if GID else ""}</p>{aviso(e)}<form method="post"><input type="hidden" name="correo" autocomplete="username" value="{esc(correo)}"><label for="p">Contraseña, al menos 10 caracteres</label><input id="p" name="clave" type="password" autocomplete="new-password" minlength="10" maxlength="200" required><button>Guardar y entrar</button></form><p class="y"><a href="/privacidad">Cómo se tratan tus datos</a></p>' + (f'<div class="o">o</div><a class="b s" style="margin-top:8px" href="/google">{G}Continuar con Google</a>' if GID else ''))
VOLVER = '<a class="b" href="viniptv://abrir">Volver a VINIPTV</a>'
def p_enlazar(correo, cod='', en=None, e='', app=False):
    if en: return pagina('Conectar', f'<h1>¿Conectar «{esc(en["nombre"])}»?</h1><p>Tendrá acceso a los datos de tu cuenta, {esc(correo)}. Comprueba que el código coincide con el de la pantalla.</p><div class="c">{esc(cod)}</div><form method="post" action="/enlazar"><input type="hidden" name="c" value="{esc(cod)}">{VUELVE if app else ""}<button name="ok" value="1">Conectar</button><button class="s" name="ok" value="0" style="margin-top:10px">No lo reconozco</button></form>')
    return pagina('Conectar', f'<h1>Conectar un dispositivo</h1><p>Escribe el código que aparece en la app.</p>{aviso(e)}<form method="get" action="/enlazar"><label for="c">Código</label><input id="c" name="c" autocapitalize="characters" autocomplete="off" spellcheck="false" maxlength="9" required value="{esc(cod)}"><button>Seguir</button></form>')
def usa_wg(x, a): return bool(x.get('wg')) and not x['via'].get(str(a), x['wg'].get('off'))
def p_lista(f=None, e='', app=False, nueva=False, x=None):
    """Alta de una lista o, con [x], sus cambios. Cada tipo es una dirección; el script solo sirve para elegir el archivo de WireGuard."""
    f = f or {}; m = f.get('t') == 'm3u'; ap = '&a=1' if app else ''
    def campo(k, t, ph='', tipo='text', req=True): return f'<label for="{k}">{t}</label><input id="{k}" name="{k}" type="{tipo}" autocapitalize="none" autocorrect="off" spellcheck="false" autocomplete="off" maxlength="2000"{" required" if req else ""} placeholder="{ph}" value="{esc(f.get(k, ""))}">'
    # El campo para escribir otro solo se ve al elegirlo; donde el navegador no sabe hacerlo sin script, siempre.
    ua = f.get('ua', ''); agente = '<label for="ua">User-Agent</label><select id="ua" name="ua">' + ''.join(f'<option value="{esc(x)}"{" selected" if x == ua else ""}>{esc(n)}</option>' for n, x in (('Predeterminado', ''), *UAS, ('Escribir otro', '*'))) + '</select><div class="ua">' + campo('otro', 'User-Agent personalizado', req=False) + '</div><p class="y">Así se identifica la app ante tu proveedor. Cámbialo solo si te lo pide o si la lista no abre.</p>'
    hay = 'Guardada. Escribe otra para cambiarla' if x else ''
    datos = campo('url', 'Dirección de la lista', hay or 'http://…/lista.m3u', req=not x) if m else campo('servidor', 'Servidor', 'http://servidor:puerto') + campo('usuario', 'Usuario') + campo('clave', 'Contraseña', hay, req=not x)
    w = x and x.get('wg'); casilla = lambda n, t, si=False: f'<label style="display:flex;align-items:center;gap:12px;min-height:44px;margin:6px 0 0;font-size:16px;color:#efe9df"><input type="checkbox" name="{n}" value="1"{" checked" if si else ""} style="width:22px;height:22px;accent-color:#efe9df">{t}</label>'
    wg = f'<h2>WireGuard</h2><p>Opcional. Para que esta lista vaya por tu VPN.</p>' + (f'<p style="color:#efe9df;overflow-wrap:anywhere">Guardado: {esc(w["n"])}</p>' + (('<fieldset><legend>Usarlo en</legend>' + ''.join(f'<input type="hidden" name="wv{a["id"]}" value="1">' + casilla(f'wa{a["id"]}', f'<span style="overflow-wrap:anywhere">{esc(a["nombre"])}<small style="display:block;color:#928b7f">{TIPOS.get(a["tipo"], "Otro")}, visto {hace(a["visto"])}</small></span>', usa_wg(x, a['id'])) for a in x['ap']) + casilla('wgsi', 'Los que conectes más adelante', not w.get('off')) + '</fieldset>') if x['ap'] else casilla('wgsi', 'Usarlo en esta lista', not w.get('off'))) + casilla('wgno', 'Quitar WireGuard de la lista') if w else '') + f'<div id="wg-b" hidden><div class="b s fi" style="margin-top:14px"><span id="wg-t" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;padding:0 18px">{"Cambiar el archivo" if w else "Elegir archivo .conf"}</span><input id="wg-f" type="file" aria-label="Archivo de WireGuard"></div></div><input type="hidden" id="wg-n" name="wgn"><label for="wg">O pega aquí su contenido</label><textarea id="wg" name="wg" rows="4" autocapitalize="none" autocorrect="off" spellcheck="false" autocomplete="off" maxlength="20000" placeholder="[Interface]…"></textarea><p class="y">Llega a todos tus dispositivos. Funciona desde la versión 2.16.0 de las apps. Si dos lo usan a la vez, se cortan: ' + ('actívalo solo en uno o pon' if w and x['ap'] else 'en ese caso, pon') + ' en cada uno su propio archivo desde la app. El que ya tenga uno propio se cambia allí.</p>'
    if x: return pagina('Editar lista', f'<h1>Editar lista</h1><p>Los cambios llegan solos a tus dispositivos.</p>{aviso(e)}<form method="post" action="/lista" style="margin-top:8px"><input type="hidden" name="id" value="{esc(x["id"])}">{campo("nombre", "Nombre (opcional)", "Mi lista", req=False)}{datos}{agente}{wg}<button>Guardar</button></form><a class="b s" href="/quitar-lista?id={urllib.parse.quote(x["id"], safe="")}" style="margin-top:10px">Quitar la lista</a><a class="b s" href="/" style="margin-top:10px">Cancelar</a><script>{JSW}</script>')
    return pagina('Añadir lista', f'<h1>{"Añade tu lista" if nueva else "Añadir una lista"}</h1><p>{"El dispositivo ya está conectado, pero tu cuenta aún no tiene listas. " if nueva else ""}Escribe los datos de tu proveedor. La verás en todos tus dispositivos.</p>{aviso(e)}<nav class="t"><a href="/lista?t=xtream{ap}"{"" if m else " aria-current=page"}>Xtream Codes</a><a href="/lista?t=m3u{ap}"{" aria-current=page" if m else ""}>Lista M3U</a></nav><form method="post" action="/lista" style="margin-top:8px"><input type="hidden" name="t" value="{"m3u" if m else "xtream"}">{VUELVE if app else ""}{campo("nombre", "Nombre (opcional)", "Mi lista", req=False)}{datos}{agente}{wg}<button>Añadir lista</button></form><script>{JSW}</script>' + (f'<a class="b s" href="viniptv://abrir" style="margin-top:10px">Ahora no, volver a VINIPTV</a>' if app else '<a class="b s" href="/" style="margin-top:10px">Ahora no</a>'))
VUELVE = '<input type="hidden" name="a" value="1">'   # se ha abierto desde la app del móvil: al terminar se ofrece volver a ella
TIPOS = {'androidtv': 'Android TV', 'android': 'Android', 'tizen': 'Samsung TV', 'windows': 'Windows', 'ios': 'iPhone'}
def hace(t): d = now() - t; return 'ahora' if d < 300 else f'hace {d // 60} min' if d < 3600 else f'hace {d // 3600} h' if d < DIA else f'hace {d // DIA} días'
X = '<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M3 3l10 10M13 3L3 13" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>'
def persona(u, x):
    m = x['correo']; d = 'Invitación pendiente' if not x['id'] else 'Esta cuenta' if x['id'] == u['id'] else 'Administrador' if x['admin'] else ''
    return f'<li><div>{esc(m)}{f"<small>{d}</small>" if d else ""}</div>' + ('' if x['id'] == u['id'] else f'<a class="b s x" href="/acceso?correo={urllib.parse.quote(m, safe="")}" aria-label="{"Quitar el acceso a" if x["id"] else "Anular la invitación de"} {esc(m)}">{X}</a>') + '</li>'
def p_acceso(m, tiene):
    t, d, b = ('¿Quitar el acceso?', 'Se cerrará su sesión, se desconectarán sus dispositivos y se eliminarán del servidor sus listas, perfiles, favoritos y progreso. Lo que ya esté guardado en sus dispositivos no se elimina.', 'Quitar el acceso') if tiene else ('¿Anular la invitación?', 'El enlace dejará de funcionar.', 'Anular la invitación')
    return pagina(b, f'<h1>{t}</h1><p style="color:#efe9df;overflow-wrap:anywhere">{esc(m)}</p><p>{d}</p><form method="post" action="/acceso"><input type="hidden" name="correo" value="{esc(m)}"><button>{b}</button></form><a class="b s" href="/" style="margin-top:10px">Cancelar</a>')
def p_quitar_lista(x):
    return pagina('Quitar lista', f'<h1>¿Quitar la lista?</h1><p style="color:#efe9df;overflow-wrap:anywhere">{esc(x.get("name") or "Lista")}</p><p>Se quitará de todos tus dispositivos, con sus favoritos y su progreso. No se puede deshacer.</p><form method="post" action="/quitar-lista"><button name="id" value="{esc(x["id"])}">Quitar la lista</button></form><a class="b s" href="/" style="margin-top:10px">Cancelar</a>')
inicial = lambda s: esc((s.strip()[:1] or '').upper())
def cara(p, cl='', extra=''):      # la foto o, si no hay, la inicial sobre su tono; la huella renueva la imagen al cambiarla
    f = f'<img src="/foto?id={urllib.parse.quote(p["id"], safe="")}&amp;v={sha(p["foto"])[:10]}" alt="">' if p.get('foto') else ''
    return f'<span class="av{cl}"{" id=av" if cl else ""} style="background:{TONOS[p["c"]][1]}" aria-hidden="true"><span{" id=inicial" if cl else ""}>{inicial(p["n"])}</span>{f}{extra}</span>'
def p_perfil(p, e='', solo=False):
    nuevo = not p.get('id'); t = 'Nuevo perfil' if nuevo else 'Editar perfil'
    co = ''.join(f'<label><input type="radio" name="c" value="{i}" aria-label="{n}" style="--c:{h}"{" checked" if i == p["c"] else ""}></label>' for i, (n, h) in enumerate(TONOS))
    qu = '<label style="display:flex;align-items:center;gap:12px;min-height:44px;font-size:16px;color:#efe9df"><input id="quitar" type="checkbox" name="quitar" value="1" style="width:22px;height:22px;accent-color:#efe9df">Quitar la foto</label>' if p.get('foto') else ''
    bo = '' if nuevo or solo else f'<a class="b s" href="/quitar-perfil?id={urllib.parse.quote(p["id"], safe="")}" style="margin-top:10px">Eliminar el perfil</a>'
    return pagina(t, f'<h1>{t}</h1>{aviso(e)}{cara(p, " g", "<canvas id=foto-v hidden></canvas>")}<form method="post" action="/perfil" style="margin-top:0"><input type="hidden" name="id" value="{esc(p.get("id") or "")}"><input type="hidden" id="foto" name="foto"><div id="foto-b" hidden><div class="b s fi" style="margin-top:18px">{"Cambiar la foto" if p.get("foto") else "Subir una foto"}<input id="foto-f" type="file" accept="image/*" aria-label="Foto del perfil"></div><p class="y">Se ve en las apps desde la versión 2.8.0.</p></div><div id="foto-e" class="e" role="alert" hidden>No se ha podido abrir la imagen. Prueba con otra en JPG o PNG.</div>{qu}<label for="nombre">Nombre</label><input id="nombre" name="nombre" maxlength="24" autocomplete="off" required value="{esc(p["n"])}"><fieldset><legend>Color</legend><div class="co">{co}</div></fieldset><button>{"Crear perfil" if nuevo else "Guardar"}</button></form>{bo}<a class="b s" href="/" style="margin-top:10px">Cancelar</a><script>{JSP}</script>')
def p_claves(hay, e=''):
    def campo(k, n, d, w): return f'<label for="{k}">{n}</label><input id="{k}" name="{k}" type="text" autocapitalize="none" autocorrect="off" spellcheck="false" autocomplete="off" maxlength="600" placeholder="{"Guardada. Escribe otra para cambiarla" if k in hay else ""}"><p class="y">{d} <a href="{w}" target="_blank" rel="noopener noreferrer">Conseguir la clave</a></p>' + (f'<label style="display:flex;align-items:center;gap:12px;min-height:44px;margin:0;font-size:16px;color:#efe9df"><input type="checkbox" name="quitar-{k}" value="1" style="width:22px;height:22px;accent-color:#efe9df">Quitar la clave de {n}</label>' if k in hay else '')
    return pagina('Claves de API', f'<h1>Claves de API</h1><p>Opcionales, gratuitas y personales. Llegan solas a tus dispositivos.</p>{aviso(e)}<form method="post" action="/claves" style="margin-top:8px">{"".join(campo(*x) for x in APIS)}<button>Guardar</button></form><a class="b s" href="/" style="margin-top:10px">Cancelar</a>')
def p_quitar_pin():
    return pagina('Quitar el PIN', '<h1>¿Quitar el PIN?</h1><p>Lo bloqueado quedará abierto en todos tus dispositivos hasta que crees otro PIN en la app.</p><form method="post" action="/quitar-pin"><button>Quitar el PIN</button></form><a class="b s" href="/" style="margin-top:10px">Cancelar</a>')
def cuando(t): x = datetime.datetime.fromtimestamp(t, HORA); return f'{x.day} {MES[x.month - 1][:3]}, {x:%H:%M}'
def p_registro(l, si):
    por = collections.OrderedDict()
    for t, n, ti, v, s in l: por.setdefault((n, ti), []).append((t, v, s))
    cu = ''.join(f'<section class="rg"><h2>{esc(n)}</h2><p class="y">{TIPOS.get(ti, "Otro")}, versión {esc(z[0][1] or "desconocida")}</p><ul>' + ''.join(f'<li><small>{cuando(t)}</small><div>{esc(s)}</div></li>' for t, v, s in z) + '</ul></section>' for (n, ti), z in por.items())
    bo = lambda q, t: f'<form method="post" action="/registro"><button class="s" name="q" value="{q}" style="margin-top:10px">{t}</button></form>'
    return pagina('Registro', '<style>.rg{margin-top:36px}.rg li{display:block;padding:12px 0}.rg small{display:block}.rg li div{overflow-wrap:anywhere;font-size:15px}</style><h1>Registro</h1><p>Cómo ha funcionado la app en tus dispositivos, cómo se conectaban tus listas y qué ha fallado, sin nombres de canales, usuarios ni contraseñas. También lo puede ver quien administra VINIPTV, para arreglar fallos. Aquí salen las 300 líneas más recientes. Cada línea se borra a las 2 semanas.</p>' + ('' if si else '<p>El envío está desactivado. Actívalo en la app, en Ajustes, Acerca de.</p>')
        + (cu or ('<p>Todavía no hay nada.</p>' if si else '')) + '<div style="margin-top:32px">' + (bo('borrar', 'Borrar el registro') if l else '') + (bo('parar', 'Dejar de enviar el registro') if si else '') + '<a class="b s" href="/" style="margin-top:10px">Volver a la cuenta</a></div>')
def p_quitar_perfil(p):
    return pagina('Eliminar perfil', f'<h1>¿Eliminar el perfil?</h1><p style="color:#efe9df;overflow-wrap:anywhere">{esc(p["n"])}</p><p>Se borrarán sus favoritos, su progreso y su foto en todos tus dispositivos. No se puede deshacer.</p><form method="post" action="/quitar-perfil"><button name="id" value="{esc(p["id"])}">Eliminar el perfil</button></form><a class="b s" href="/" style="margin-top:10px">Cancelar</a>')
def por_wg(x, ap):
    n = sum(usa_wg(x, a['id']) for a in ap); return '' if not (n if ap else usa_wg(x, 0)) else ', por WireGuard' + (f' en {n} de {len(ap)} dispositivos' if n < len(ap) else '')
def p_cuenta(u, ap, e='', k='', us=(), inv='', ls=(), ps=(), hay=(), reg=0):
    reg = '<section class="z"><h2>Registro</h2><p>' + (f'{reg} {"línea" if reg == 1 else "líneas"} de las últimas 2 semanas.' if reg else 'Nada en las últimas 2 semanas.') + '</p><a class="b s" href="/registro">Ver el registro</a></section>' if reg or 'sendLog' in hay else ''
    cla = ' y '.join(', '.join(n for k, n, *_ in APIS if k in hay).rsplit(', ', 1)); cla = f'<h2>Claves de API</h2><p>{"Guardadas: " + cla + "." if cla else "Opcionales. Añaden imágenes, reparto, notas y subtítulos a las películas y series."}</p><a class="b s" href="/claves">{"Cambiar las claves" if cla else "Añadir claves"}</a>'
    pin = '<section class="z"><h2>Control parental</h2><p>Hay un PIN puesto. Si lo has olvidado, quítalo aquí.</p><a class="b s" href="/quitar-pin">Quitar el PIN</a></section>' if 'pin' in hay else ''
    per = '<h2>Perfiles</h2>' + ('<ul class="pf">' + ''.join(f'<li><a class="p" href="/perfil?id={urllib.parse.quote(p["id"], safe="")}">{cara(p)}<span>{esc(p["n"])}</span></a></li>' for p in ps) + '</ul>' + ('<a class="b s" href="/perfil">Añadir un perfil</a>' if len(ps) < MAX_PERF else '') if ps else '<p>Conecta un dispositivo y aquí verás los perfiles de la app.</p>')
    lis = '<h2>Listas</h2>' + ('<ul>' + ''.join(f'<li><a class="p" href="/lista?id={urllib.parse.quote(x["id"], safe="")}"><span>{esc(x.get("name") or "Lista")}<small>{"Lista M3U" if x.get("type") == "m3u" else "Xtream Codes"}{por_wg(x, ap)}</small></span></a><a class="b s x" href="/quitar-lista?id={urllib.parse.quote(x["id"], safe="")}" aria-label="Quitar la lista {esc(x.get("name") or "")}">{X}</a></li>' for x in ls) + '</ul>' if ls else '<p>Ninguna. Añade la de tu proveedor y la verás en todos tus dispositivos.</p>') + f'<a class="b{" s" if ls else ""}" href="/lista">Añadir una lista</a>'
    l = ''.join(f'<li><div>{esc(a["nombre"])}<small>{TIPOS.get(a["tipo"], "Otro")}, visto {hace(a["visto"])}</small></div><form method="post" action="/quitar"><button class="s" name="id" value="{a["id"]}">Quitar</button></form></li>' for a in ap)
    adm = '' if not u['admin'] else '<div class="col"><section class="z"><h2>Invitar</h2><p>Genera un enlace de un solo uso, válido 7 días. También permite restablecer la contraseña.</p><form method="post" action="/invitar" style="margin-top:8px"><label for="i">Correo</label><input id="i" name="correo" type="email" autocomplete="off" required><button class="s">Crear enlace</button></form><ul style="margin-top:20px">' + ''.join(persona(u, x) for x in us) + '</ul></section></div>'
    sal = '<form class="sal" method="post" action="/salir"><button class="s">Cerrar sesión en este navegador</button></form>'      # arriba en el ordenador, al final en el móvil: el CSS enseña uno
    return pagina('Cuenta', f'<div class="tit"><div><h1>Cuenta</h1><p>{esc(u["correo"])}</p></div>{sal}</div>{aviso(e, k)}{inv}<div class="re"><div class="col"><section class="z">{lis}</section><section class="z">{per}</section>{pin}<section class="z">{cla}</section></div><div class="col"><section class="z"><h2>Dispositivos conectados</h2>' + (f'<ul>{l}</ul>' if l else '<p>Ninguno. Conéctalos en la app, en Ajustes, Cuenta.</p>') + f'<a class="b" href="/enlazar">Conectar un dispositivo</a></section>{reg}</div>{adm}<div class="col">{sal}<section class="z"><h2>Eliminar la cuenta</h2><p>Borra del servidor tus listas, perfiles, favoritos y progreso. En tus dispositivos no se borra nada: solo dejan de sincronizarse.</p><form method="post" action="/eliminar" style="margin-top:8px"><label for="x">Escribe tu correo para confirmar</label><input id="x" name="correo" type="email" autocomplete="off" required><button class="s">Eliminar mi cuenta</button></form></section></div></div>', True, cl='an')

# ---- Privacidad (RGPD, artículos 12 a 14). Dice lo que hace este código: si cambia qué se guarda, cuánto tiempo o con quién se habla, cambia también esto y el resumen de las apps (F.PRIV en settings.js y PRIVACY en SettingsUi.kt).
ACTUALIZADO = '28 de diciembre de 2026'
def p_privacidad(yo):
    escribe = f'escribe a <a href="mailto:{esc(CONT)}">{esc(CONT)}</a>' if CONT else 'escribe a quien te invitó'
    return pagina('Privacidad', '<h1>Privacidad</h1><p>Solo se guarda lo necesario para sincronizar tus dispositivos. Sin cuenta, todo se queda en el tuyo.</p><div class="tx">' + ''.join(f'<section><h2>{t}</h2><p>{x}</p></section>' for t, x in (
        ('Qué se guarda', 'Tu correo, tus dispositivos, tus listas con su usuario y contraseña, tus perfiles, tus favoritos, tu progreso y, si usas Fútbol, tus equipos, tus ligas y tus avisos. Si los pones, también tus claves de API, el PIN del control parental y los archivos de WireGuard de tus listas, que llevan tu clave, y en qué dispositivos los usas. También el registro de cómo funciona la app: cuándo la abres y qué pantallas usas, en qué dispositivo, su modelo, su sistema y sus ajustes, su tipo de red, el servidor de tu lista y su dirección, el de tu VPN, el User-Agent, qué se le pide a tu proveedor, qué contesta y cómo está tu cuenta con él (si está activa, cuándo caduca y cuántas conexiones usa), cuánto dura cada vídeo, su formato y sus cortes, y qué falla. No incluye nombres de canales ni de películas, usuarios ni contraseñas. Por seguridad, también la dirección IP de las visitas recientes.'),
        ('Para qué', 'Para darte el servicio y proteger el servidor (artículos 6.1.b y 6.1.f del RGPD). El registro, para encontrar y arreglar fallos (6.1.f): la app te avisa antes de enviar nada y puedes desactivarlo cuando quieras en Ajustes, Acerca de, o en la web de tu cuenta. Sin publicidad, sin seguimiento y sin vender nada.'),
        ('Cómo se protege', 'Todo viaja cifrado. Tus listas, perfiles, favoritos, progreso, preferencias de Fútbol, claves de API, PIN, WireGuard y registro se guardan cifrados (AES-256); tu correo y el nombre de tus dispositivos, no. Quien administra el servidor tiene la clave.'),
        ('Quién más interviene', 'Tu proveedor de IPTV y GitHub reciben tu dirección IP. A GitHub se le piden las actualizaciones y, si a los canales de España les falta programación, una guía pública (EPG dobleM); no recibe nada de tu lista, y la guía se puede desactivar en Ajustes. ' + ('Google, solo si entras con tu cuenta de Google, y YouTube, si abres un tráiler. ' if GID else 'YouTube, solo si abres un tráiler. ') + 'TMDB, OMDb y OpenSubtitles, solo si pones sus claves: reciben tu dirección IP y el título de lo que abres, nunca tu lista. ESPN, solo si usas Fútbol: recibe tu dirección IP, el día que miras, los equipos y jugadores que abres o sigues y lo que buscas. Wikimedia, solo si abres la ficha de un club o de un jugador, o buscas uno: recibe tu dirección IP y qué fotos se piden. ' + (f'Las copias de seguridad se guardan {esc(COPIAS)}. ' if COPIAS else '') + 'Algunos pueden tratar datos fuera de la Unión Europea.'),
        ('Cuánto tiempo', 'Hasta que elimines tu cuenta. El registro, 2 semanas. Las copias de seguridad tardan algo más en caducar. Solo se usan cookies para iniciar sesión.'),
        ('Tus derechos', f'Puedes ver, corregir, borrar o llevarte tus datos, y limitar su uso u oponerte: {escribe}. La cuenta la eliminas tú en <a href="/">Cuenta</a>. También puedes reclamar ante la <a href="https://www.aepd.es" rel="noopener">Agencia Española de Protección de Datos</a>.'),
        ('Responsable', f'{esc(RESP)}, que administra este servidor.' if RESP else 'La persona que administra este servidor, la misma que te invitó.')))
        + f'</div><p class="y" style="margin-top:32px">Actualizado el {ACTUALIZADO}.</p>', pie='', cl='an')

# ---- Descargas. web/ lleva la página, las capturas (datos inventados) y la letra; cada archivo se pide con su huella, así que se puede guardar para siempre.
WEB = {}; MIME = {'webp': 'image/webp', 'woff2': 'font/woff2', 'svg': 'image/svg+xml', 'png': 'image/png'}; PLAT = {'android': 'apk', 'androidtv': 'apk', 'samsung': 'wgt', 'windows': 'exe'}
for n in os.listdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'web')):
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'web', n), 'rb') as h: WEB[n] = h.read()
huella = lambda n: f'/web/{n}?{hashlib.sha256(WEB[n]).hexdigest()[:10]}'
LETRA = ''.join(f'@font-face{{font-family:Geist;font-weight:{g};font-display:swap;src:url({huella(f"geist-latin-{g}.woff2")}) format("woff2")}}' for g in (500, 600))      # la de la app y la de Descargas
# El símbolo de la app en la pestaña. El PNG es para quien no admite SVG y para la pantalla de inicio del móvil.
ICONO = f'<link rel="icon" href="/favicon.ico" sizes="48x48"><link rel="icon" href="{huella("icono.svg")}" type="image/svg+xml"><link rel="apple-touch-icon" href="{huella("icono-180.png")}">'
DESC = WEB.pop('descargas.html').decode().replace('{{logo}}', LOGO).replace('{{icono}}', ICONO).replace('{{web}}', BASE.split('//')[1]); DESC = re.sub(r'\{\{web:([\w.-]+)\}\}', lambda m: huella(m[1]), DESC)
# Cuenta, Descargas y Privacidad comparten permisos: se pasa de una a otra sin recargar.
CSP = f"default-src 'none'; img-src 'self'; font-src 'self'; connect-src 'self'; style-src 'unsafe-inline'; script-src {JSH} {UPH} {NAVH} 'sha256-" + base64.b64encode(hashlib.sha256(re.search(r'<script>(.*?)</script>', DESC, re.S)[1].encode()).digest()).decode() + "'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'"; DESC = DESC.replace('<style id="est">', f'<style>{LETRA}{UPCSS}{FONCSS}</style><style id="est">', 1).replace('<body>', '<body>' + FON, 1).replace('</body>', f'{UP}<script>{NAVJS}</script></body>')
MES = 'enero febrero marzo abril mayo junio julio agosto septiembre octubre noviembre diciembre'.split()
def p_descargas():
    d = ver.d; mb = lambda x: ', ' + (f'{x:.1f}'.replace('.', ',') if x < 1 else str(round(x))) + '\u00a0MB'
    if d:
        a, m, i = max(x['fecha'] for x in d['a'].values()).split('-'); f = f'{int(i)} de {MES[int(m) - 1]} de {a}'; vs = {}
        for k, n in (('apk', 'Android'), ('exe', 'Windows'), ('wgt', 'TV Samsung')): vs.setdefault(d['a'][k]['v'], []).append(n)
        t = f'Versión {next(iter(vs))}, publicada el {f}.' if len(vs) == 1 else 'Versión ' + ', '.join(f'{v} para {" y ".join(n)}' for v, n in vs.items()) + f'. Última actualización: {f}.'
    else: t = 'Las descargas no están disponibles ahora. Prueba en unos minutos.'
    return re.sub(r'\{\{mb:(\w+)\}\}', lambda m: mb(d['a'][m[1]]['mb']) if d else '', DESC).replace('{{version}}', esc(t))

class W(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'; server_version = 'viniptv'; sys_version = ''; timeout = 40
    def log_message(self, *a): pass
    def ip(self): return (self.headers.get('X-Forwarded-For') or self.client_address[0]).split(',')[-1].strip()
    def out(self, s, b=b'', tipo='text/html; charset=utf-8', h=()):
        b = b.encode() if isinstance(b, str) else b; self.send_response(s); self.send_header('Content-Type', tipo); self.send_header('Content-Length', str(len(b)))
        for k, v in (('Cache-Control', 'no-store'), ('X-Content-Type-Options', 'nosniff'), ('Referrer-Policy', 'same-origin'), ('Content-Security-Policy', CSP)):
            if not any(x[0] == k for x in h): self.send_header(k, v)
        for k, v in h: self.send_header(k, v)
        self.end_headers(); self.wfile.write(b)
    def js(self, s, o): self.out(s, json.dumps(o, ensure_ascii=False, separators=(',', ':')), 'application/json; charset=utf-8', (('Access-Control-Allow-Origin', '*'),))
    def ir(self, a, *h): self.out(303, '', h=(('Location', a), *h))
    def galleta(self, n, v, s): return ('Set-Cookie', f'{n}={v}; Path=/; HttpOnly; SameSite=Lax; Max-Age={s}' + ('; Secure' if SECURE else ''))
    def lee_galleta(self, n): return next((x.split('=', 1)[1] for x in (self.headers.get('Cookie') or '').split('; ') if x.startswith(n + '=')), '')
    def quien(self, c): return c.execute('select u.* from sesion s join usuario u on u.id=s.usuario where s.h=? and s.caduca>?', (sha(self.lee_galleta(COOKIE)), now())).fetchone()
    def cuerpo(self):
        n = int(self.headers.get('Content-Length') or 0)
        if not 0 <= n <= MAX_BODY: self.close_connection = True; raise ValueError('petición demasiado grande')
        return self.rfile.read(n)
    def do_OPTIONS(self): self.out(204, h=(('Access-Control-Allow-Origin', '*'), ('Access-Control-Allow-Headers', 'authorization, content-type'), ('Access-Control-Allow-Methods', 'POST'), ('Access-Control-Max-Age', '86400')))
    def do_HEAD(self): self.out(200)
    def do_GET(self): self.go(self.get)
    def do_POST(self): self.go(self.post)
    def go(self, f):
        try: f(urllib.parse.urlsplit(self.path))
        except (ValueError, KeyError, TypeError, AttributeError) as e: self.js(400, {'error': str(e) or 'petición no válida'}) if self.path.startswith('/api/') else self.out(400, pagina('Error', '<h1>No se ha podido completar</h1><p>Vuelve atrás y prueba otra vez.</p>'))
        except (BrokenPipeError, ConnectionResetError, TimeoutError): self.close_connection = True

    def get(self, u):
        q = dict(urllib.parse.parse_qsl(u.query)); p = u.path
        if p == '/api/salud': return self.js(200, {'ok': True})
        if p == '/descargas': return self.out(200, p_descargas())
        if p == '/tv': p = '/descargar/androidtv'      # corta, para escribirla con el mando
        if p.startswith('/descargar/') and p[11:] in PLAT:      # directo al archivo de GitHub, que se descarga sin pasar por el listado
            return self.out(302, h=(('Location', ver.d['a'][PLAT[p[11:]]]['url']),)) if ver.d else self.out(503, pagina('Descargas', '<h1>Descarga no disponible</h1><p>Prueba en unos minutos.</p><a class="b" href="/descargas">Volver a Descargas</a>'))
        if p == '/favicon.ico': return self.out(200, WEB['icono-48.png'], 'image/png', (('Cache-Control', 'public, max-age=86400'),))
        if p.startswith('/web/') and p[5:] in WEB: return self.out(200, WEB[p[5:]], MIME[p.rsplit('.', 1)[1]], (('Cache-Control', 'public, max-age=31536000, immutable'),))
        if p == '/google': return self.google(sano(q.get('sig')))
        if p == '/google/vuelta': return self.vuelta(q)
        with bd as c:
            yo = self.quien(c)
            if p == '/privacidad': return self.out(200, p_privacidad(yo))
            if p.startswith('/invitacion/'):
                i = c.execute('select * from invitacion where h=? and caduca>?', (sha(p[12:]), now())).fetchone()
                return self.out(200, p_clave(i['correo'])) if i else self.out(404, pagina('Invitación', '<h1>El enlace ha caducado</h1><p>Pide uno nuevo a quien te invitó.</p>'))
            if p == '/acceso' and yo and yo['admin']:
                m = q.get('correo', ''); x = self.otro(c, yo, m)
                return self.out(200, p_acceso(m, x)) if x is not None else self.ir('/')
            if p not in ('/', '/enlazar', '/lista', '/quitar-lista', '/perfil', '/quitar-perfil', '/foto', '/claves', '/quitar-pin', '/registro'): return self.out(404, pagina('No encontrada', '<h1>Página no encontrada</h1><a class="b" href="/">Ir a la cuenta</a>'))
            if not yo: return self.out(200, p_entrar(sano(self.path)))
            if p in ('/perfil', '/quitar-perfil', '/foto'):
                ps = perfiles(c, yo['id']); x = next((x for x in ps if x['id'] == q.get('id')), None)
                if p == '/foto': return self.out(200, base64.b64decode(x['foto']), 'image/jpeg') if x and x['foto'] else self.out(404)
                if p == '/quitar-perfil': return self.out(200, p_quitar_perfil(x)) if x and len(ps) > 1 else self.ir('/')
                if not x and (q.get('id') or not ps or len(ps) >= MAX_PERF): return self.ir('/')
                return self.perfil(200, x or {'n': '', 'c': next((i for i in range(len(TONOS)) if i not in [z['c'] for z in ps]), len(TONOS) - 1)}, len(ps) == 1)
            if p == '/claves': return self.out(200, p_claves(comunes(c, yo['id'])))
            if p == '/registro': return self.out(200, p_registro(registro(c, yo['id']), 'sendLog' in comunes(c, yo['id'])))
            if p == '/quitar-pin': return self.out(200, p_quitar_pin()) if 'pin' in comunes(c, yo['id']) else self.ir('/')
            if p == '/': return self.out(200, self.cuenta(c, yo))
            if p == '/quitar-lista': x = next((x for x in listas(c, yo['id']) if x['id'] == q.get('id')), None); return self.out(200, p_quitar_lista(x)) if x else self.ir('/')
            if p == '/lista' and q.get('id'):
                x = next((x for x in listas(c, yo['id']) if x['id'] == q['id']), None)
                return self.lista(200, {'t': x.get('type'), 'servidor': x.get('server', ''), 'usuario': x.get('user', ''), 'nombre': x.get('name', ''), **ua_de(x)}, x={**x, 'ap': self.aparatos(c, yo)}) if x else self.ir('/')
            if p == '/lista': return self.lista(200, {'t': q.get('t')}, app=q.get('a') == '1', nueva=q.get('n') == '1')
            cod = codigo(q.get('c')); en = c.execute('select * from enlace where codigo=? and caduca>? and usuario is null', (cod, now())).fetchone() if cod else None
            if q.get('c') and not en: fallos.suma('c' + str(yo['id']))
            if fallos.lleno('c' + str(yo['id'])): return self.out(429, p_enlazar(yo['correo'], e='Demasiados intentos. Espera unos minutos.'))
            return self.out(200, p_enlazar(yo['correo'], cod, en, 'Ese código no existe o ha caducado.' if q.get('c') and not en else '', q.get('a') == '1'))
    def lista(self, s, f, e='', **k): return self.out(s, p_lista(f, e, **k), h=(('Content-Security-Policy', LISTA_CSP),))
    def perfil(self, s, x, solo=False, e=''): return self.out(s, p_perfil(x, e, solo), h=(('Content-Security-Policy', PERF_CSP),))
    def otro(self, c, yo, m):
        """Id de otra persona con cuenta, 0 si solo está invitada y None si no es ninguna de las dos."""
        x = c.execute('select id from usuario where correo=?', (m,)).fetchone()
        if x: return x['id'] if x['id'] != yo['id'] else None
        return 0 if c.execute('select 1 from invitacion where correo=?', (m,)).fetchone() else None
    def aparatos(self, c, yo): return c.execute('select * from aparato where usuario=? order by visto desc', (yo['id'],)).fetchall()
    def cuenta(self, c, yo, e='', k='', inv=''): return p_cuenta(yo, self.aparatos(c, yo), e, k, c.execute('select id, correo, admin from usuario union all select 0, correo, admin from invitacion where caduca>? and correo not in (select correo from usuario) order by correo', (now(),)).fetchall() if yo['admin'] else (), inv, listas(c, yo['id']), perfiles(c, yo['id']), comunes(c, yo['id']), c.execute('select count(*) from registro where usuario=? and t>=?', (yo['id'], now() - DIAS_REG * DIA)).fetchone()[0])

    def post(self, u):
        p = u.path; raw = self.cuerpo()
        if p.startswith('/api/admin/'): return self.admin(p[11:], raw)
        if p.startswith('/api/'): return self.api(p, raw)
        # Los formularios solo se aceptan desde esta misma web.
        if self.headers.get('Origin') not in (BASE, None) or self.headers.get('Sec-Fetch-Site', 'same-origin') != 'same-origin': return self.out(403, pagina('Error', '<h1>Petición rechazada</h1>'))
        f = dict(urllib.parse.parse_qsl(raw.decode(), keep_blank_values=True)); ip = self.ip()
        if p == '/entrar':
            m = f.get('correo', '').strip().lower(); sig = sano(f.get('sig'))
            if fallos.lleno('i' + ip) or fallos.lleno('m' + m): return self.out(429, p_entrar(sig, 'Demasiados intentos. Espera unos minutos.', m))
            with bd as c: x = c.execute('select * from usuario where correo=?', (m,)).fetchone()
            if not clave_ok(f.get('clave', '')[:200], x and x['clave']): fallos.suma('i' + ip); fallos.suma('m' + m); print('acceso fallido', ip, flush=True); return self.out(401, p_entrar(sig, 'El correo o la contraseña no son correctos.', m))
            fallos.limpia('m' + m)
            with bd as c: t = sesion(c, x['id'])
            return self.ir(sig, self.galleta(COOKIE, t, 30 * DIA))
        if p.startswith('/invitacion/'):
            pw = f.get('clave', ''); h = None if len(pw) < 10 or len(pw) > 200 else hash_clave(pw)
            with bd as c:
                i = c.execute('select * from invitacion where h=? and caduca>?', (sha(p[12:]), now())).fetchone()
                if not i: return self.out(404, pagina('Invitación', '<h1>El enlace ha caducado</h1><p>Pide uno nuevo a quien te invitó.</p>'))
                if not h: return self.out(400, p_clave(i['correo'], 'Usa entre 10 y 200 caracteres.'))
                x = alta(c, i['correo'], h, i['admin']); c.execute('delete from invitacion where h=?', (i['h'],)); c.execute('delete from sesion where usuario=?', (x,)); t = sesion(c, x)
            return self.ir('/', self.galleta(COOKIE, t, 30 * DIA))
        with bd as c:
            yo = self.quien(c)
            if not yo: return self.ir('/')
            if p == '/salir': c.execute('delete from sesion where h=?', (sha(self.lee_galleta(COOKIE)),)); return self.ir('/', self.galleta(COOKIE, '', 0))
            if p == '/quitar': c.execute('delete from aparato where id=? and usuario=?', (int(f['id']), yo['id'])); return self.ir('/')
            if p == '/eliminar':
                if f.get('correo', '').strip().lower() != yo['correo']: return self.out(400, self.cuenta(c, yo, 'El correo no coincide. No se ha borrado nada.'))
                baja(c, yo['id'], yo['correo'])
                return self.out(200, pagina('Cuenta eliminada', '<h1>Cuenta eliminada</h1><p>Tus datos ya no están en el servidor. Las copias de seguridad los conservan hasta que caducan.</p>'), h=(self.galleta(COOKIE, '', 0),))
            if p == '/acceso' and yo['admin']:
                m = f.get('correo', ''); x = self.otro(c, yo, m)
                if x is None: return self.ir('/')
                baja(c, x, m); return self.out(200, self.cuenta(c, yo, k=f'{m} ya no tiene acceso.' if x else f'Invitación de {m} anulada.'))
            if p == '/invitar' and yo['admin']:
                m = f.get('correo', '').strip().lower()
                if not MAIL.match(m): return self.out(400, self.cuenta(c, yo, 'Ese correo no es válido.'))
                return self.out(200, self.cuenta(c, yo, inv=invitado(m, invitar(c, m))))
            if p == '/quitar-lista':
                x = next((x for x in listas(c, yo['id']) if x['id'] == f.get('id')), None)
                if not x: return self.ir('/')
                quitar_lista(c, yo['id'], x['id']); pag = self.cuenta(c, yo, k=f'Lista «{x.get("name") or "Lista"}» quitada.')
            if p == '/claves':
                hay = comunes(c, yo['id']); v = {k: re.sub(r'\s', '', f.get(k, '')) for k, *_ in APIS}; mal = [n for k, n, *_ in APIS if v[k] and not re.fullmatch(r'[\w.\-]{6,600}', v[k], re.A)]
                if mal: return self.out(400, p_claves(hay, f'La clave de {mal[0]} no es válida. Cópiala entera.'))
                ch = [{'k': 'aj/' + k, 'v': v[k] or None, 't': int(time.time() * 1000)} for k, *_ in APIS if v[k] or k in hay and f.get('quitar-' + k)]
                if ch: aplicar(c, yo['id'], ch, None)
                pag = self.cuenta(c, yo, k='Claves guardadas.' if ch else '')
            if p == '/quitar-pin':
                if 'pin' not in comunes(c, yo['id']): return self.ir('/')
                aplicar(c, yo['id'], [{'k': 'aj/' + k, 'v': None, 't': int(time.time() * 1000)} for k in ('pin', 'pinWord', 'pinSet')], None); pag = self.cuenta(c, yo, k='PIN quitado.')
            if p == '/registro':
                if f.get('q') == 'borrar': c.execute('delete from registro where usuario=?', (yo['id'],))
                elif f.get('q') == 'parar': aplicar(c, yo['id'], [{'k': 'aj/sendLog', 'v': None, 't': int(time.time() * 1000)}], None)
                pag = p_registro(registro(c, yo['id']), 'sendLog' in comunes(c, yo['id']))
            if p == '/perfil':
                ps = perfiles(c, yo['id']); i = f.get('id', ''); x = next((x for x in ps if x['id'] == i), None); nom = re.sub(r'[\x00-\x1f\x7f]', '', f.get('nombre', '')).strip()[:24]; tono = int(f.get('c') or 0)
                if not x and (i or not ps or len(ps) >= MAX_PERF) or tono not in range(len(TONOS)): return self.ir('/')
                try: foto = limpia_foto(f['foto']) if f.get('foto') else None; e = '' if nom else 'Escribe un nombre.'
                except ValueError as z: foto = None; e = str(z)
                if e: return self.perfil(400, {**(x or {}), 'n': nom, 'c': tono}, len(ps) == 1, e)
                i = i or nuevo_id('u'); ms = int(time.time() * 1000); ch = [{'k': 'perfil/' + i, 'v': {'n': nom, 'c': tono}, 't': ms}]
                if foto or f.get('quitar') and x and x['foto']: ch.append({'k': 'foto/' + i, 'v': foto, 't': ms})
                aplicar(c, yo['id'], ch, None); pag = self.cuenta(c, yo, k=f'Perfil «{nom}» ' + ('guardado.' if x else 'creado.'))
            if p == '/quitar-perfil':
                ps = perfiles(c, yo['id']); x = next((x for x in ps if x['id'] == f.get('id')), None)
                if not x or len(ps) < 2: return self.ir('/')
                quitar_perfil(c, yo['id'], x['id']); pag = self.cuenta(c, yo, k=f'Perfil «{x["n"]}» eliminado.')
            if p == '/lista':
                app = f.get('a') == '1'; ls = listas(c, yo['id']); x = next((x for x in ls if x['id'] == f.get('id')), None)
                if f.get('id') and not x: return self.ir('/')
                v, e = nueva_lista(f, x); w = None
                if v and f.get('wg', '').strip() and not f.get('wgno'): w, e = wireguard(f.get('wgn', ''), f['wg']); v = v if w else None
                if v and any(all(z.get(k) == v.get(k) for k in ('type', 'server', 'user', 'pass', 'url')) for z in ls if z is not x): v, e = None, 'Esta lista ya está en la cuenta.'
                if v and not x and len(ls) >= 30: v, e = None, 'La cuenta ya tiene demasiadas listas.'
                if not v: return self.lista(400, {**f, 't': x.get('type') if x else f.get('t')}, e, app=app, x=x and {**x, 'ap': self.aparatos(c, yo)})
                # Primero el WireGuard: el dispositivo no debe abrir la lista por la conexión normal ni un momento.
                i = x['id'] if x else nuevo_id('p'); hay = x and x['wg']; ms = int(time.time() * 1000); ch = []
                if x and f.get('wgno'): ch = [{'k': 'wg/' + i, 'v': None, 't': ms}] if hay else []
                elif w or hay:
                    off = int(bool(hay and not f.get('wgsi'))); y = con_off(w or hay, off); m = viejo = x['via'] if x else {}; ids = [str(a['id']) for a in self.aparatos(c, yo)]
                    elige = {j: int(not f.get('wa' + j)) for j in ids if f.get('wv' + j)} if hay else {}      # solo los que se veían en la página
                    if elige: m = {j: z for j, z in m.items() if j in ids and j not in elige}; m.update({} if not m and set(elige.values()) == {off} else elige)      # iguales todos, no hace falta apuntar ninguno
                    if m != viejo: ch.append({'k': 'via/' + i, 'v': m or None, 't': ms})
                    if ch or y != hay: ch.append({'k': 'wg/' + i, 'v': y, 't': ms})
                aplicar(c, yo['id'], [*ch, {'k': 'lista/' + i, 'v': v, 't': ms}], None); nueva = not x
                if x: pag = self.cuenta(c, yo, k=f'Lista «{v["name"]}» guardada.')
            if p == '/enlazar':
                cod = codigo(f.get('c')); si = f.get('ok') == '1'; en = c.execute('select * from enlace where codigo=? and caduca>? and usuario is null', (cod, now())).fetchone()
                if not en: return self.out(404, p_enlazar(yo['correo'], e='Ese código no existe o ha caducado.'))
                if si: c.execute('update enlace set usuario=? where h=?', (yo['id'], en['h']))
                else: c.execute('delete from enlace where h=?', (en['h'],))
                # Si el dispositivo ya trae listas, se suben solas al conectar. Las versiones que no lo dicen reciben solo el aviso.
                falta = si and not en['listas'] and not listas(c, yo['id'])
                if falta and en['listas'] == 0: return self.ir('/lista?n=1' + ('&a=1' if f.get('a') == '1' else ''))
                return self.out(200, pagina('Conectado', f'<h1>{"Listo" if si else "No se ha conectado"}</h1><p>{"«" + esc(en["nombre"]) + "» se ha conectado. " + ("Vuelve a la app para continuar." if f.get("a") == "1" else "Ya puedes cerrar esta página.") if si else "El código ha caducado."}</p>{VOLVER if si and f.get("a") == "1" else ""}' + ('<p>Si aún no tienes ninguna lista, añádela aquí.</p><a class="b s" href="/lista">Añadir una lista</a>' if falta else '') + '<a class="b s" href="/">Ver la cuenta</a>'))
        if p in ('/quitar-lista', '/perfil', '/quitar-perfil', '/claves', '/quitar-pin', '/registro'):
            with bd.news: bd.news.notify_all()
            return self.out(200, pag)
        if p == '/lista' and not nueva:
            with bd.news: bd.news.notify_all()
            return self.out(200, pag)
        if p == '/lista' and nueva:
            with bd.news: bd.news.notify_all()          # los dispositivos que esperan cambios la reciben al momento
            return self.out(200, pagina('Lista añadida', f'<h1>Lista añadida</h1><p>«{esc(v["name"])}» aparecerá en unos segundos en tus dispositivos.</p>{VOLVER if app else ""}<a class="b s" href="/lista"{" style=margin-top:10px" if app else ""}>Añadir otra lista</a><a class="b s" href="/" style="margin-top:10px">Ver la cuenta</a>'))
        self.out(404, pagina('No encontrada', '<h1>Página no encontrada</h1>'))

    # ---- API de las apps
    def api(self, p, raw):
        o = json.loads(raw or b'{}')
        if not isinstance(o, dict): raise ValueError('petición no válida')
        if p == '/api/enlace':
            ip = self.ip()
            if altas.lleno(ip): return self.js(429, {'error': 'Demasiados intentos. Espera unos minutos.'})
            altas.suma(ip); s = secrets.token_urlsafe(32); cod = ''.join(secrets.choice('BCDFGHJKLMNPQRSTVWXZ') for _ in range(8)); cod = cod[:4] + '-' + cod[4:]
            nom = re.sub(r'[\x00-\x1f\x7f]', ' ', str(o.get('nombre') or '')).strip()[:40] or 'Aparato'; tipo = o.get('tipo') if o.get('tipo') in TIPOS else 'otro'
            with bd as c: c.execute('delete from enlace where caduca<?', (now(),)); c.execute('delete from aparato where visto<?', (now() - OLVIDO,)); c.execute('delete from sesion where caduca<?', (now(),)); c.execute('delete from invitacion where caduca<?', (now(),)); c.execute('insert into enlace(h,codigo,nombre,tipo,caduca,equipo,listas) values(?,?,?,?,?,?,?)', (sha(s), cod, nom, tipo, now() + 900, bd.equipo(o), o['listas'] if isinstance(o.get('listas'), int) else None))
            return self.js(200, {'codigo': cod, 'secreto': s, 'url': f'{BASE}/enlazar?c={cod}', 'web': BASE.split('//')[1] + '/enlazar', 'caduca': 900})
        if p == '/api/enlace/estado':
            with bd as c:
                e = c.execute('select * from enlace where h=? and caduca>?', (sha(str(o.get('secreto'))), now())).fetchone()
                if not e: return self.js(200, {'estado': 'no'})
                if not e['usuario']: return self.js(200, {'estado': 'espera'})
                # El enlace vale hasta que el dispositivo usa su clave: si la respuesta se pierde, al repetir la pregunta recibe otra y no queda duplicado.
                t = secrets.token_urlsafe(32)
                if not (e['aparato'] and c.execute('update aparato set h=? where id=? and usuario=?', (sha(t), e['aparato'], e['usuario'])).rowcount):
                    if e['aparato']: c.execute('delete from enlace where h=?', (e['h'],)); return self.js(200, {'estado': 'no'})
                    viejos = [z['id'] for z in c.execute('select id from aparato where usuario=? and equipo=?', (e['usuario'], e['equipo']))] if e['equipo'] else []
                    if e['equipo']: c.execute('delete from aparato where usuario=? and equipo=?', (e['usuario'], e['equipo']))      # el mismo equipo, tras reinstalar la app o repetir el inicio de sesión
                    i = c.execute('insert into aparato(h,usuario,nombre,tipo,creado,visto,equipo) values(?,?,?,?,?,?,?)', (sha(t), e['usuario'], e['nombre'], e['tipo'], now(), now(), e['equipo'])).lastrowid; c.execute('update enlace set aparato=? where h=?', (i, e['h'])); muda(c, e['usuario'], viejos, i)
                return self.js(200, {'estado': 'ok', 'token': t, 'correo': c.execute('select correo from usuario where id=?', (e['usuario'],)).fetchone()[0]})
        h = sha((self.headers.get('Authorization') or '')[7:])
        def ap(c): return c.execute('select * from aparato where h=?', (h,)).fetchone()
        if p == '/api/salir':
            with bd as c: c.execute('delete from aparato where h=?', (h,))
            return self.js(200, {})
        if p == '/api/registro':
            with bd as c:
                a = ap(c)
                if not a: return self.js(401, {'error': 'Este dispositivo ya no está conectado a la cuenta'})
                if envios.lleno(a['id']): return self.js(429, {'error': 'Demasiados envíos. Espera unos minutos.'})
                envios.suma(a['id']); apunta(c, a, o)
            return self.js(200, {})
        if p != '/api/sync': return self.js(404, {'error': 'no existe'})
        desde = int(o.get('desde') or 0); cambios = o.get('cambios') or []; fin = time.time() + min(max(int(o.get('espera') or 0), 0), 25)
        with bd as c:
            a = ap(c)
            if not a: return self.js(401, {'error': 'Este dispositivo ya no está conectado a la cuenta'})
            c.execute('delete from enlace where aparato=?', (a['id'],)); eq = bd.equipo(o)
            if eq and a['equipo'] != eq: viejos = [z['id'] for z in c.execute('select id from aparato where usuario=? and equipo=? and id<>?', (a['usuario'], eq, a['id']))]; muda(c, a['usuario'], viejos, a['id']); c.execute('delete from aparato where usuario=? and equipo=? and id<>?', (a['usuario'], eq, a['id'])); c.execute('update aparato set equipo=? where id=?', (eq, a['id']))
            nuevo = aplicar(c, a['usuario'], cambios, o.get('ahora'), a['id']); now() - a['visto'] > 60 and c.execute('update aparato set visto=? where id=?', (now(), a['id'])); rev, l = leer(c, a['usuario'], desde); l = propio(c, a['usuario'], l, a['id'])
        if nuevo:
            with bd.news: bd.news.notify_all()
        while not l and not cambios and time.time() < fin:
            with bd.news: bd.news.wait(min(5, max(.05, fin - time.time())))
            with bd as c:
                if not ap(c): return self.js(401, {'error': 'Este dispositivo ya no está conectado a la cuenta'})
                rev, l = leer(c, a['usuario'], desde); l = propio(c, a['usuario'], l, a['id'])
        self.js(200, {'rev': rev, 'cambios': l, 'ahora': int(time.time() * 1000)})

    # ---- Administración (Media Hub, desde el propio servidor)
    def admin(self, p, raw):
        k, ip = clave_admin(), self.ip()
        if fallos.lleno('a' + ip): return self.js(429, {'error': 'Demasiados intentos. Espera unos minutos.'})
        if not k or self.headers.get('X-Forwarded-For') is not None or not hmac.compare_digest((self.headers.get('Authorization') or '').encode(), f'Bearer {k}'.encode()):
            fallos.suma('a' + ip); return self.js(404, {'error': 'no existe'})
        o = json.loads(raw or b'{}')
        if not isinstance(o, dict): raise ValueError('petición no válida')
        m = str(o.get('correo') or '').strip().lower()
        with bd as c:
            if p == 'personas':
                c.execute('delete from invitacion where caduca<?', (now(),)); ap = collections.defaultdict(list)
                for a in c.execute('select usuario, nombre, tipo, creado, visto from aparato order by visto desc'): ap[a['usuario']].append({'nombre': a['nombre'], 'tipo': TIPOS.get(a['tipo'], 'Otro'), 'desde': a['creado'], 'visto': a['visto']})
                inv = {i['correo']: i['caduca'] for i in c.execute('select correo, caduca from invitacion')}
                l = [{'correo': u['correo'], 'admin': bool(u['admin']), 'creado': u['creado'], 'aparatos': ap[u['id']], 'visto': max((a['visto'] for a in ap[u['id']]), default=None), 'invitacion': inv.pop(u['correo'], None)} for u in c.execute('select * from usuario order by creado')]
                return self.js(200, {'personas': l + [{'correo': m, 'pendiente': True, 'invitacion': t} for m, t in inv.items()]})
            if not MAIL.match(m): raise ValueError('Ese correo no es válido')
            x = c.execute('select id, admin from usuario where correo=?', (m,)).fetchone()
            if p == 'invitar':
                dias = int(o.get('dias') or 7)
                if not 1 <= dias <= 30: raise ValueError('La invitación vale entre 1 y 30 días')
                return self.js(200, {'url': invitar(c, m, False, dias), 'caduca': now() + dias * DIA, 'cuenta': bool(x)})
            if p == 'quitar':
                if x and x['admin']: raise ValueError('No se puede quitar el acceso a un administrador')
                if x: baja(c, x['id'], m); return self.js(200, {'quitado': 'cuenta'})
                n = c.execute('delete from invitacion where correo=?', (m,)).rowcount
                return self.js(200, {'quitado': 'invitacion' if n else None})
        return self.js(404, {'error': 'no existe'})

    # ---- Google (OpenID Connect con PKCE)
    def google(self, sig):
        if not GID: return self.ir('/')
        st, no, ve = secrets.token_urlsafe(24), secrets.token_urlsafe(24), secrets.token_urlsafe(48); ch = base64.urlsafe_b64encode(hashlib.sha256(ve.encode()).digest()).rstrip(b'=').decode()
        a = AUTH + '?' + urllib.parse.urlencode({'client_id': GID, 'redirect_uri': BASE + '/google/vuelta', 'response_type': 'code', 'scope': 'openid email', 'state': st, 'nonce': no, 'code_challenge': ch, 'code_challenge_method': 'S256', 'prompt': 'select_account'})
        self.ir(a, self.galleta('google', base64.urlsafe_b64encode(json.dumps([st, no, ve, sig]).encode()).decode(), 600))
    def vuelta(self, q):
        mal = lambda t: self.out(403, p_entrar('/', t), h=(self.galleta('google', '', 0),))
        try: st, no, ve, sig = json.loads(base64.urlsafe_b64decode(self.lee_galleta('google')))
        except ValueError: return mal('La sesión de Google ha caducado. Prueba otra vez.')
        if not GID or not hmac.compare_digest(st, q.get('state', '')) or 'code' not in q: return mal('No se ha completado la entrada con Google.')
        try:
            r = json.load(urllib.request.urlopen(urllib.request.Request(TOKEN, urllib.parse.urlencode({'client_id': GID, 'client_secret': GSEC, 'code': q['code'], 'code_verifier': ve, 'grant_type': 'authorization_code', 'redirect_uri': BASE + '/google/vuelta'}).encode()), timeout=10))
            b = r['id_token'].split('.')[1]; d = json.loads(base64.urlsafe_b64decode(b + '=' * (-len(b) % 4)))      # llega de Google por TLS: no hace falta comprobar la firma
        except Exception as e: print('google', type(e).__name__, flush=True); return mal('Google no ha respondido bien. Prueba otra vez.')
        if d.get('aud') != GID or d.get('iss') not in ('https://accounts.google.com', 'accounts.google.com') or d.get('nonce') != no or d.get('exp', 0) < now() or d.get('email_verified') is not True: return mal('Google no ha confirmado ese correo.')
        m = d['email'].lower()
        with bd as c:
            x = c.execute('select id from usuario where correo=?', (m,)).fetchone(); i = c.execute('select * from invitacion where correo=? and caduca>?', (m, now())).fetchone()
            if not x and not i: return mal(f'{m} no tiene invitación.')
            if i: uid = alta(c, m, None, i['admin']); c.execute('delete from invitacion where h=?', (i['h'],))
            else: uid = x['id']
            t = sesion(c, uid)
        self.out(303, '', h=(('Location', sano(sig)), self.galleta(COOKIE, t, 30 * DIA), self.galleta('google', '', 0)))

def sano(s): return s if s and re.fullmatch(r'/(claves|registro|enlazar(\?c=[A-Za-z-]{0,9}(&a=1)?)?|lista(\?t=(m3u|xtream)(&a=1)?|\?id=[\w-]{1,60})?)?', s) else '/'
def codigo(s): s = re.sub(r'[^A-Z]', '', (s or '').upper()); return s[:4] + '-' + s[4:] if len(s) == 8 else ''

if __name__ == '__main__':
    os.umask(0o077)
    bd = Bd(DIR)
    if sys.argv[1:2] == ['invitar'] and len(sys.argv) > 2:
        m = sys.argv[2].strip().lower(); MAIL.match(m) or sys.exit('Ese correo no es válido')
        with bd as c: print(invitar(c, m, '--admin' in sys.argv))
    elif sys.argv[1:2] == ['registro'] and len(sys.argv) > 2:
        with bd as c:
            x = c.execute('select id from usuario where correo=?', (sys.argv[2].strip().lower(),)).fetchone() or sys.exit('No hay ninguna cuenta con ese correo')
            for t, n, ti, v, s in registro(c, x['id'], MAX_REG)[::-1]: print(f'{cuando(t)}  {n} {v}  {s}')
    else:
        threading.Thread(target=barre, daemon=True).start(); ver = Version(DIR); threading.Thread(target=ver.vigila, daemon=True).start()
        s = ThreadingHTTPServer(('0.0.0.0', PORT), W); s.daemon_threads = True; print('VINIPTV cuenta en', BASE, flush=True); s.serve_forever()
