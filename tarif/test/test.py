#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Start, Shop, Beratung, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirtarif'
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
    for n in knoten():
        if t in (n['text'], n['content-desc']):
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

apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
adb('logcat', '-c'); print(adb('install', str(H / 'apk/1.apk')).strip())
sh('settings put secure show_ime_with_hard_keyboard 0')

start(); pruefe('Startseite', warte('Tarife ansehen')); bild('start')
pruefe('Update wird gemeldet', warte('9.9.9'))
tippe('Beratung'); pruefe('Beratung', warte('anrufen') and warte('E-Mail schreiben')); bild('beratung')
tippe('Mehr'); pruefe('Mehr', warte('Impressum')); bild('mehr')
tippe('Impressum'); time.sleep(12); bild('impressum'); tippe('Start')
tippe('Tarife ansehen'); time.sleep(25); bild('shop')
import urllib.request
pid = sh('pidof ' + P).strip(); adb('forward', 'tcp:9222', f'localabstract:webview_devtools_remote_{pid}')
s = json.load(urllib.request.urlopen('http://localhost:9222/json')); print([(x['url'], x['title']) for x in s])
pruefe('Shop ist in der App offen', any('telekom-profis.de' in x['url'] for x in s) and not finde('Keine Verbindung'))
sh('input keyevent 4'); time.sleep(3); sh('input keyevent 4'); pruefe('Zurück führt zum Start', warte('Tarife ansehen', 15))

# Update mit Tippen
sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); sh('input keyevent 3'); start(); tippe('Einspielen')
for _ in range(25):
    if nummer() == '2': break
    for t in ('Update', 'UPDATE', 'Install', 'INSTALL', 'OK'):
        p = finde(t)
        if p: sh('input tap %d %d' % p); break
    time.sleep(2)
pruefe('Update durch Tippen', nummer() == '2')

# Update ganz von selbst, ab Android 12
if API >= 31:
    adb('uninstall', P); adb('install', str(H / 'apk/1.apk')); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
    start(); time.sleep(12); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
    for _ in range(30):
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')

# Ohne Internet
sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh(f'am force-stop {P}'); start(); tippe('Tarife ansehen')
pruefe('Hinweis ohne Internet', warte('Keine Verbindung', 60)); bild('offline')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print(abst[-3000:])

if not (H / '../update/HolDirTarif.apk').exists(): print('Noch keine unterschriebene App, Rest entfällt'); sys.exit(1 if fehler else 0)

# Die echte, unterschriebene App: Start und Bilder für den Store
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirTarif.apk')).strip())
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Echte App startet', warte('Tarife ansehen', 60)); time.sleep(3); bild('store1')
tippe('Tarife'); time.sleep(25); bild('store2')
tippe('Beratung'); time.sleep(3); bild('store3')
tippe('Mehr'); pruefe('Echte App ist aktuell', warte('neueste Version', 20)); bild('store4')
sys.exit(1 if fehler else 0)
