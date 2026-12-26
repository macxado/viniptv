#!/usr/bin/env python3
"""Comprueba el código y genera VINIPTV-<versión>.wgt (sin firmar).   python3 empaquetar.py"""
import json, os, re, shutil, subprocess, sys, zipfile
import xml.dom.minidom as minidom
sys.dont_write_bytecode = True
from notas import MAX, notas
R = os.path.dirname(os.path.abspath(__file__)); A = os.path.join(R, 'app'); fallos = []
leer = lambda p: open(p, encoding='utf-8').read()

# El servicio va en un solo archivo: la página del móvil y el motor de WireGuard se incrustan dentro
svc = leer(A + '/service/src.js').replace("'__PAGE__'", json.dumps(leer(A + '/service/page.html'))).replace('/*__WG__*/', leer(A + '/service/wg.js'))

# 1. JavaScript ES5: la TV de 2017 lleva Chromium 47
js = {'js/' + f: leer(A + '/js/' + f) for f in sorted(os.listdir(A + '/js')) if f.endswith('.js')}; js['service/service.js'] = svc
# El aspecto se calcula a partir del texto de los estilos
estilos = 'window.F.CSS=' + json.dumps(leer(A + '/css/app.css'), ensure_ascii=False) + ';'; js['js/css.js'] = estilos
if shutil.which('npx'):
    for n, c in js.items():
        r = subprocess.run(['npx', '--yes', 'acorn@8', '--ecma5', '--silent'], input=c, text=True, capture_output=True, shell=False)
        if r.returncode: fallos.append(f'{n}: no es ES5. {r.stderr.strip().splitlines()[0] if r.stderr else ""}')
else: print('Aviso: sin npx no se comprueba que el código sea ES5')
for n, c in js.items():
    for m in re.finditer(r'\.(padStart|padEnd|flat|flatMap|finally|replaceAll|matchAll)\(|Object\.(values|entries|assign|fromEntries)\(|URLSearchParams|AbortController|IntersectionObserver|ResizeObserver', c):
        if n != 'service/service.js': fallos.append(f'{n}: {m.group(0)} no existe en Chromium 47')

# 2. CSS. Lo moderno solo vale dentro de @supports, al final del archivo
css = leer(A + '/css/app.css'); css = re.sub(r'/\*.*?\*/', '', css, flags=re.S); base = css.split('@supports')[0]
for pat, que in [(r'var\(--', 'variables CSS'), (r'display:\s*(inline-)?grid', 'grid'), (r'[^-]gap:', 'gap'), (r'\binset:', 'la propiedad inset'), (r'backdrop-filter', 'backdrop-filter fuera de @supports'), (r'aspect-ratio', 'aspect-ratio'), (r':(is|where|has)\(', ':is/:where/:has'), (r'\b(clamp|min|max)\(', 'clamp/min/max'), (r'oklch|color-mix', 'colores modernos'), (r'text-wrap', 'text-wrap')]:
    if re.search(pat, base): fallos.append(f'css/app.css: usa {que}, que no existe en Chromium 47')
for u in set(re.findall(r'url\(([^)]+)\)', css)):
    if not os.path.exists(os.path.join(A, 'css', u.strip('\'"'))): fallos.append(f'css/app.css: falta {u}')

# 3. Manifiesto
cfg = leer(A + '/config.xml'); minidom.parseString(cfg.encode()); ver = re.search(r'<widget[^>]* version="([^"]+)"', cfg).group(1)
if f"VERSION = '{ver}'" not in js['js/util.js']: fallos.append(f'La versión de config.xml ({ver}) no coincide con la de js/util.js')
if f'"version": "{ver}"' not in leer(os.path.join(R, 'package.json')): fallos.append(f'La versión de config.xml ({ver}) no coincide con la de package.json')
# Cada app lleva su versión, y todas necesitan sus novedades
otra = lambda f, pat: re.search(pat, leer(os.path.join(R, f))).group(1)
for v in sorted({ver, otra('android/app/build.gradle.kts', r'versionName = "([\d.]+)"'), otra('windows/build.gradle.kts', r'appVersion = "([\d.]+)"')}):
    n = notas(v)
    if not n: fallos.append(f'CHANGELOG.md no tiene notas de la versión {v}: son las que enseñan GitHub y las apps')
    elif len(n) > MAX: fallos.append(f'Las notas de la versión {v} pasan de {MAX} caracteres: las apps las cortarían')
if 'package="FaroIptv01"' not in cfg: fallos.append('No cambies package="FaroIptv01": la TV perdería las listas guardadas')
if fallos: print('\n'.join('ERROR  ' + f for f in fallos)); sys.exit(1)

out = os.path.join(R, f'VINIPTV-{ver}.wgt')
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as z:
    for d, _, fs in os.walk(A):
        for f in sorted(fs):
            rel = os.path.relpath(os.path.join(d, f), A).replace(os.sep, '/')
            if not rel.startswith('service/'): z.write(os.path.join(d, f), rel)
    z.writestr('service/service.js', svc); z.writestr('js/css.js', estilos)
print('Listo:', out)
