"""Panel Xtream inventado con vídeo de prueba, para el emulador (allí se ve en http://10.0.2.2:8099).
Uso: python3 panel.py CARPETA  · usuario «u», contraseña «p». La carpeta guarda los vídeos generados con ffmpeg."""
import base64, json, os, subprocess, sys, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

D = sys.argv[1]; N = ['Aurora Uno', 'Balea TV', 'Costa Deportes', 'Duna Cine', 'Estela Kids', 'Faro Música']
P = ['Informativo de la tarde', 'Puertos del norte', 'El taller', 'Mercado central', 'Noche de estrenos']; T0 = {}; LOG = open(D + '/peticiones.log', 'a', buffering=1)

def ff(*a): subprocess.run(['ffmpeg', '-v', 'error', '-y', *a], check=True)
def make():
    v = ['-f', 'lavfi', '-i', 'testsrc2=s=640x360:r=25:d=60']; x = ['-c:v', 'libx264', '-preset', 'ultrafast', '-g', '25', '-pix_fmt', 'yuv420p']
    if not os.path.exists(D + '/a.ts'): ff(*v, '-f', 'lavfi', '-i', 'sine=440:d=60', *x, '-c:a', 'ac3', '-f', 'mpegts', D + '/a.ts')          # audio AC-3: exige el descodificador propio
    for n, c, h, r in (('ts0', 'aac', 2, 48000), ('ts1', 'ac3', 2, 48000), ('ts2', 'ac3', 1, 44100), ('ts3', 'mp2', 2, 48000), ('ts4', 'eac3', 6, 48000)):     # un canal por tipo de audio
        if not os.path.exists(f'{D}/{n}.ts'): ff(*v, '-f', 'lavfi', '-i', 'sine=440:d=60', *x, '-c:a', c, '-ac', str(h), '-ar', str(r), '-f', 'mpegts', f'{D}/{n}.ts')
    if not os.path.exists(D + '/m.m3u8'): ff(*v, '-f', 'lavfi', '-i', 'sine=330:d=60', *x, '-c:a', 'aac', '-f', 'hls', '-hls_time', '2', '-hls_list_size', '0', D + '/m.m3u8')
    if not os.path.exists(D + '/v.mkv'):
        open(D + '/s.srt', 'w').write('1\n00:00:00,500 --> 00:00:58,000\nSubtítulo de prueba: ñ, á, ¿?\n')
        ff(*v, '-f', 'lavfi', '-i', 'sine=300:d=60', '-f', 'lavfi', '-i', 'sine=600:d=60', '-i', D + '/s.srt', '-map', '0:v', '-map', '1:a', '-map', '2:a', '-map', '3:s', *x, '-c:a', 'aac', '-c:s', 'srt', '-metadata:s:a:0', 'language=spa', '-metadata:s:a:1', 'language=eng', '-metadata:s:s:0', 'language=spa', D + '/v.mkv')

class H(BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(self, *a): pass
    def send(self, b, t='application/json', code=200, extra=()):
        self.send_response(code); self.send_header('Content-Type', t); self.send_header('Content-Length', str(len(b)))
        for k, v in extra: self.send_header(k, v)
        self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        u = urlparse(self.path); q = {k: v[0] for k, v in parse_qs(u.query).items()}; LOG.write(f"{self.path} UA={self.headers.get('User-Agent')}\n")
        if u.path == '/latest':                                            # versión inventada para -Pnovedades=http://10.0.2.2:8099/latest
            return self.send(json.dumps({'tag_name': 'v9.9.9', 'body': '* Versión de prueba', 'assets': [{'name': 'VINIPTV-9.9.9.apk', 'size': 9, 'digest': 'sha256:' + '0' * 64, 'browser_download_url': 'http://10.0.2.2:8099/no.apk'}]}).encode())
        if u.path == '/player_api.php': return self.send(json.dumps(self.api(q)).encode())
        f = u.path.split('/')[-1]
        if u.path.startswith('/live/'):
            i = int(f.split('.')[0]) - 1000
            if i == 5: return self.send(b'no', code=404)                    # canal caído
            if f.endswith('.m3u8'):                                          # el canal 3 solo da MPEG-TS
                if i in (2, 3): return self.send(b'no', code=404)
                now = int(time.time() / 2) ; seg = ''.join(f'#EXT-X-DISCONTINUITY\n#EXTINF:2,\n/seg/m{k % 30}.ts?n={k}\n' if k % 30 == 0 else f'#EXTINF:2,\n/seg/m{k % 30}.ts?n={k}\n' for k in range(now - 6, now))
                return self.send(f'#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:2\n#EXT-X-MEDIA-SEQUENCE:{now - 6}\n{seg}'.encode(), 'application/vnd.apple.mpegurl')
            if i == 3: return self.cuts(f'{D}/ts3.ts')                      # canal que se corta cada 8 s
            return self.live(f'{D}/ts{i % 6 % 5}.ts')
        p = (f if u.path.startswith('/seg/') else 'v.mkv' if u.path.startswith(('/movie/', '/series/')) else 'a.ts' if u.path.startswith('/timeshift/') else '')
        if not p or not os.path.exists(D + '/' + p): return self.send(b'no', code=404)
        b = open(D + '/' + p, 'rb').read(); r = self.headers.get('Range')
        if f.startswith('61.'): return self.slow(b, int(r[6:].split('-')[0]) if r else 0)      # «Película 12» baja despacio, para probar las descargas
        if r: a = int(r[6:].split('-')[0]); return self.send(b[a:], 'video/x-matroska', 206, [('Content-Range', f'bytes {a}-{len(b) - 1}/{len(b)}')])
        self.send(b, 'video/mp2t' if p.endswith('ts') else 'video/x-matroska', extra=[('Accept-Ranges', 'bytes')])
    def slow(self, b, a):
        self.send_response(206 if a else 200); self.send_header('Content-Type', 'video/x-matroska'); self.send_header('Content-Length', str(len(b) - a)); self.send_header('Accept-Ranges', 'bytes')
        if a: self.send_header('Content-Range', f'bytes {a}-{len(b) - 1}/{len(b)}')
        self.end_headers()
        try:
            for k in range(a, len(b), 1 + len(b) // 300): self.wfile.write(b[k:min(len(b), k + 1 + len(b) // 300)]); time.sleep(.1)
        except OSError: self.close_connection = True
    def live(self, f):
        """Como un panel de verdad: sin longitud ni final, y a ritmo de emisión tras un primer empujón."""
        self.send_response(200); self.send_header('Content-Type', 'video/mp2t'); self.send_header('Connection', 'close'); self.end_headers(); self.close_connection = True
        b = open(f, 'rb').read(); step = len(b) // 600 // 188 * 188
        try:
            for k in range(0, len(b), step):
                self.wfile.write(b[k:k + step])
                if k > step * 30: time.sleep(.1)
        except OSError: pass
    def cuts(self, f):
        """Se corta cada 8 s y, al reconectar, repite los 3 últimos segundos, como hacen muchos paneles."""
        self.send_response(200); self.send_header('Content-Type', 'video/mp2t'); self.send_header('Connection', 'close'); self.end_headers(); self.close_connection = True
        b = open(f, 'rb').read(); rate = len(b) / 60; now = time.time(); t0 = T0.get(f, 0)
        if now - t0 > 50: t0 = T0[f] = now
        a = int(max(0, now - t0 - 3) * rate) // 188 * 188; end = now + 8
        try:
            while time.time() < end and a < len(b):
                to = min(len(b), int((time.time() - t0 + 1) * rate) // 188 * 188)
                if to > a: self.wfile.write(b[a:to]); a = to
                time.sleep(.1)
        except OSError: pass
    def api(self, q):
        a = q.get('action', ''); e = lambda s: base64.b64encode(s.encode()).decode(); now = int(time.time())
        if (q.get('username'), q.get('password')) != ('u', 'p'): return {'user_info': {'auth': 0}}
        if not a: return {'user_info': {'auth': 1, 'status': 'Active', 'exp_date': '1830000000', 'max_connections': '1', 'active_cons': 0, 'allowed_output_formats': ['m3u8', 'ts']}, 'server_info': {}}
        if a.endswith('categories'): return [{'category_id': '1', 'category_name': 'General'}, {'category_id': '2', 'category_name': 'Otros'}]
        if a == 'get_live_streams': return [{'num': i + 1, 'name': 'Faro Música HD' if i == 11 else N[i % 6] + (f' {i // 6 + 1}' if i > 5 else ''), 'stream_id': 1000 + i, 'category_id': str(1 + i % 2), 'tv_archive': 1, 'tv_archive_duration': 3} for i in range(60)]
        if a in ('get_short_epg', 'get_simple_data_table'):
            t = now // 1800 * 1800 - (7200 if a == 'get_short_epg' else 3 * 86400); return {'epg_listings': [{'start_timestamp': t + 1800 * k, 'stop_timestamp': t + 1800 * (k + 1), 'title': e(P[(k + int(q['stream_id'])) % 5]), 'description': e('Descripción de prueba.')} for k in range(12 if a == "get_short_epg" else 150)]}
        if a == 'get_vod_streams': return [{'stream_id': 50 + i, 'name': f'Película {i + 1}', 'container_extension': 'mkv', 'rating': 7} for i in range(12)]
        if a == 'get_series': return [{'series_id': 9, 'name': 'Serie de prueba'}]
        if a == 'get_vod_info': return {'info': {'plot': 'Película de prueba con dos audios y subtítulos.', 'duration_secs': 60}, 'movie_data': {'container_extension': 'mkv'}}
        if a == 'get_series_info': return {'info': {'plot': 'Prueba.'}, 'episodes': {'1': [{'id': str(i), 'episode_num': i, 'season': 1, 'title': f'Episodio {i}', 'container_extension': 'mkv', 'info': {'duration_secs': 60}} for i in (1, 2, 3)]}}
        return []

if __name__ == '__main__':
    os.makedirs(D, exist_ok=True); make(); print('listo', flush=True); import threading; threading.Thread(target=ThreadingHTTPServer(('0.0.0.0', 8098), H).serve_forever, daemon=True).start(); ThreadingHTTPServer(('0.0.0.0', 8099), H).serve_forever()
