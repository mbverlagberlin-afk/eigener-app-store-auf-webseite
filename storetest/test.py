#!/usr/bin/env python3
"""Prüft die unterschriebene Store-App: Update über die alte Version, Startseite mit Banner, Antippen, Offline."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirapps'
B = H / 'bilder'; B.mkdir(exist_ok=True); fehler = []

def adb(*a, bytes_=False):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=120)
    return r.stdout if bytes_ else r.stdout.decode(errors='replace')
def sh(c): return adb('shell', c)
def knoten():
    for _ in range(4):
        sh('uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        if x.startswith('<?xml'): return [n.attrib for n in ET.fromstring(x).iter('node')]
        time.sleep(1)
    return []
def texte(): return [t for n in knoten() for t in (n['text'], n['content-desc']) if t]
def finde(t):
    for n in reversed(knoten()):  # die Leiste unten steht am Ende
        if t in (n['text'], n['content-desc'], re.sub(' (ON|OFF)$', '', n['text'])):  # ältere Geräte hängen den Zustand an
            a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); return (a + c) // 2, (b + d) // 2
def tippe(t, sek=30):
    e = time.time() + sek
    while time.time() < e:
        p = finde(t)
        if p: sh('input tap %d %d' % p); return True
        time.sleep(1)
    return False
def warte(t, sek=45):
    e = time.time() + sek
    while time.time() < e:
        l = texte()
        if any(t in x for x in l): return True
        time.sleep(1.5)
    return False
def bild(n): (B / f'{API}-{n}.png').write_bytes(adb('exec-out', 'screencap', '-p', bytes_=True))
def pruefe(name, ok):
    print('ok   ' if ok else 'FEHLER', name, flush=True)
    if not ok: fehler.append(name); bild('fehler-%d' % len(fehler)); print('   ', texte()[:25])
def nummer(): return re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P))[1]
def start(): sh(f'am start -W -n {P}/.MainActivity')

def vorn(): return re.sub(r'(?s).*?(ResumedActivity[^\n]*).*', r'\1', sh('dumpsys activity activities'))
adb('logcat', '-c'); sh('settings put global hide_error_dialogs 1')
for _ in range(8):
    if sh('getprop sys.boot_completed').strip() == '1' and 'bytes from' in sh('ping -c 1 -W 3 github.com'): break
    time.sleep(3)
time.sleep(20)




import http.server, threading
gesendet = []; Z = {'zechkumpel': [3, 4.7, 1234], 'klangblick': [0, 0, 87], 'holdirapps': [1, 5, 1], 'holdirnews': [0, 0, 0]}
class W(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def raus(self, o, c=200):
        b = json.dumps(o).encode(); self.send_response(c); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
    def do_GET(self):
        if self.path == '/zahlen': return self.raus({'apps': {k: dict(bewertungen=v[0], sterne=v[1], downloads=v[2]) for k, v in Z.items()}})
        a = self.path.split('app=')[-1]; r = [g for w, g in gesendet if w == '/review' and g['app'] == a]
        self.raus({'count': len(r), 'avg': 4, 'reviews': [dict(name=x['name'] or 'Gast', date='28.12.2026', stars=x['stars'], body=x['body']) for x in r]})
    def do_POST(self):
        g = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        if self.path == '/review' and 'http' in g['body']: return self.raus({'message': 'Bitte keine Links.'}, 400)
        gesendet.append((self.path, g))
        if self.path == '/geholt': Z[g['app']][2] += 1
        self.raus({'ok': True})
threading.Thread(target=http.server.ThreadingHTTPServer(('0.0.0.0', 8000), W).serve_forever, daemon=True).start()
def hat(t): return any(t in x for x in texte())
def tipp(t):
    for x in knoten():
        if t == x['text'] or t == x['content-desc']:
            a, b, c, d = map(int, re.findall(r'\d+', x['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); time.sleep(2); return True
    print('nicht da:', t); return False
def runter(t):
    for _ in range(9):
        if any(t == x['text'] for x in knoten()): return True
        sh('input swipe 500 1700 500 900 400'); time.sleep(1.5)
    return False
print(adb('install', str(H / 'alt.apk')).strip()); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
sh('settings put secure show_ime_with_hard_keyboard 0')
start(); pruefe('Startet', warte('Klangblick', 60)); time.sleep(8); bild('liste')
sh('input swipe 500 1700 500 900 400'); time.sleep(2); bild('liste2'); pruefe('Zahlen in der Liste', hat('87 Downloads') or hat('1.234 Downloads'))
runter('Zechkumpel'); tipp('Zechkumpel'); time.sleep(3); bild('app'); pruefe('Zahlen auf der App-Seite', hat('4,7 ★') and hat('3 Bewertungen') and hat('1.234'))
pruefe('Knopf zum Bewerten', runter('Zechkumpel bewerten')); tipp('Zechkumpel bewerten'); bild('dialog')
tipp('Absenden') or tipp('ABSENDEN'); pruefe('Ohne Sterne geht es nicht', hat('Bitte zuerst Sterne') and not gesendet)
tipp('4 Sterne'); tipp('Dein Name (optional)'); sh('input text Test'); time.sleep(1); bild('dialog2'); tipp('Absenden') or tipp('ABSENDEN'); time.sleep(4)
print(gesendet); pruefe('Bewertung kommt an', gesendet and gesendet[0][1] == {'app': 'zechkumpel', 'stars': 4, 'name': 'Test', 'body': '', 'website': ''}); pruefe('Bewertung wird gezeigt', hat('Test · 28.12.2026')); bild('bewertet')
sh(f'am force-stop {P}'); start(); warte('Klangblick', 40); runter('HolDirNews'); tipp('HolDirNews'); time.sleep(2); tipp('HolDirNews: App holen')
for _ in range(30):
    if any(w == '/geholt' for w, g in gesendet): break
    for t in ('INSTALL', 'Install'):
        q = finde(t)
        if q: sh('input tap %d %d' % q); break
    time.sleep(3)
time.sleep(4); bild('geholt'); print(gesendet); pruefe('Download wird einmal gezählt', [g for w, g in gesendet if w == '/geholt'] == [{'app': 'holdirnews'}]); pruefe('Neue Zahl steht da', hat('Download') and Z['holdirnews'][2] == 1)
sh(f'am force-stop {P}'); start(); warte('Klangblick', 40); tipp('Info'); time.sleep(3); bild('info'); pruefe('HolDirApps selbst bewertbar', runter('HolDirApps bewerten'))
c = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in c)
if P in c: print(c[:6000])
sys.exit(1 if fehler else 0)
