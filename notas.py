"""Notas de una versión, sacadas de CHANGELOG.md, para GitHub y para las apps. Uso: python3 notas.py 2.8.0"""
import os, re, sys
MAX = 1500      # lo que enseñan las apps (Update.kt y news.js)

def notas(v):
    t = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'CHANGELOG.md'), encoding='utf-8').read()
    m = re.search(r'^## ' + re.escape(v) + r'\s*\n(.*?)(?=^## |\Z)', t, re.S | re.M)
    return re.sub(r'^### ', '## ', m.group(1).strip(), flags=re.M) if m else ''      # con «##», las apps anteriores a la 2.8.0 también lo enseñan bien

if __name__ == '__main__':
    n = notas(sys.argv[1].lstrip('v'))
    if not n: sys.exit(f'CHANGELOG.md no tiene notas de la versión {sys.argv[1]}')
    print(n)
