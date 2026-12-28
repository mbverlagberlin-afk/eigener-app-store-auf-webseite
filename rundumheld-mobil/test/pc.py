#!/usr/bin/env python3
"""Spielt für den Test den PC: gleiche Verbindung wie Rundumheld. Schreibt pc.json mit Code und Eingangsordner."""
import hashlib, hmac, http.server, json, os, pathlib, secrets, socket, ssl, subprocess, sys, threading, urllib.parse
O = pathlib.Path(sys.argv[1]); E = O / 'eingang'; E.mkdir(parents=True, exist_ok=True)
subprocess.run(['openssl', 'req', '-x509', '-newkey', 'ec', '-pkeyopt', 'ec_paramgen_curve:prime256v1', '-nodes', '-keyout', O / 'k.pem', '-out', O / 'c.pem', '-days', '9', '-subj', '/CN=Test-PC'], check=True, capture_output=True)
F = hashlib.sha256(ssl.PEM_cert_to_DER_cert((O / 'c.pem').read_text())).digest()
Z = dict(code=''.join(secrets.choice('ABCDEFGHJKLMNPQRSTUVWXYZ23456789') for _ in range(10)), offen={}, zugang=set())
(O / 'pc.json').write_text(json.dumps(dict(code=Z['code'][:5] + '-' + Z['code'][5:], eingang=str(E), name='Test-PC')))
def beweis(t): return hmac.new(hashlib.pbkdf2_hmac('sha256', Z['code'].encode(), b'RundumheldMobil' + F, 200000), t.encode(), 'sha256').hexdigest()

class A(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def sag(self, nr, j):
        b = json.dumps(j).encode(); self.send_response(nr); self.send_header('Content-Length', len(b)); self.end_headers(); self.wfile.write(b)
    def darf(self): return self.headers.get('Authorization', '')[7:] in Z['zugang']
    def do_GET(self): self.sag(200, dict(name='Test-PC')) if self.darf() else self.sag(401, dict(fehler='Dieses Handy ist nicht verbunden.'))
    def do_POST(self):
        n = int(self.headers['Content-Length'])
        if self.path == '/datei':
            if not self.darf(): return self.sag(401, dict(fehler='Dieses Handy ist nicht verbunden.'))
            z = E / pathlib.Path(urllib.parse.unquote(self.headers['X-Name'])).name; h = hashlib.sha256()
            with open(z, 'wb') as f:
                while n:
                    b = self.rfile.read(min(n, 65536)); n -= len(b); f.write(b); h.update(b)
            return self.sag(200, dict(sha256=h.hexdigest(), name=z.name))
        j = json.loads(self.rfile.read(n))
        if self.path == '/koppeln':
            m = secrets.token_hex(16); Z['offen'][m] = j['nonce']
            return self.sag(200, dict(nonce=m, name='Test-PC', beweis=beweis(f"pc|{j['nonce']}|{m}")))
        if j['beweis'] != beweis(f"handy|{Z['offen'].pop(j['nonce'])}|{j['nonce']}"): return self.sag(403, dict(fehler='Der Code stimmt nicht.'))
        t = secrets.token_hex(32); Z['zugang'].add(t); self.sag(200, dict(token=t))

def finden():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); s.bind(('', 47801))
    while True:
        d, w = s.recvfrom(100)
        if d == b'RundumheldMobil?1': s.sendto(json.dumps(dict(app='Rundumheld', name='Test-PC', port=47800)).encode(), w)
threading.Thread(target=finden, daemon=True).start()
c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.minimum_version = ssl.TLSVersion.TLSv1_2; c.load_cert_chain(O / 'c.pem', O / 'k.pem')
class S(http.server.ThreadingHTTPServer):
    def finish_request(self, r, w): super().finish_request(c.wrap_socket(r, server_side=True), w)
    def handle_error(self, *a): pass
S(('', 47800), A).serve_forever()
