#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Bereiche, Fotoauswahl, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirimmo'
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
for _ in range(8):  # erst wenn das Testgerät fertig hochgefahren und im Internet ist
    if sh('getprop sys.boot_completed').strip() == '1' and 'bytes from' in sh('ping -c 1 -W 3 oneberlinmedia.de') + sh('ping -c 1 -W 3 github.com'): break
    time.sleep(3)
time.sleep(20)

start(); pruefe('Startseite', warte('Finde dein neues Zuhause', 90)); time.sleep(6); bild('start')
pruefe('Kopf der Webseite ist ausgeblendet', not any('OneNews' == t for t in texte()))
pruefe('Update wird gemeldet', warte('9.9.9'))

# Fotoauswahl: Eingabefeld in die Seite setzen und mit einem echten Tippen öffnen
import urllib.request, websocket
pid = sh('pidof ' + P).strip(); adb('forward', 'tcp:9222', f'localabstract:webview_devtools_remote_{pid}')
s = [x for x in json.load(urllib.request.urlopen('http://localhost:9222/json')) if 'oneberlinmedia' in x['url']][0]
w = websocket.create_connection(s['webSocketDebuggerUrl'], suppress_origin=True)
def js(c): w.send(json.dumps(dict(id=1, method='Runtime.evaluate', params=dict(expression=c)))); return json.loads(w.recv())['result']['result'].get('value')
print('Kennung:', js('navigator.userAgent')[-40:], '| Klasse:', js('document.documentElement.className'), '| Breite zu viel:', js('document.documentElement.scrollWidth-innerWidth'))
js("var i=document.createElement('input');i.type='file';i.multiple=true;i.accept='image/*';i.id='tf';i.style.cssText='position:fixed;left:0;top:0;width:100vw;height:60vh;z-index:99999999;background:#fff';document.body.appendChild(i)")
time.sleep(1); sh('input tap 200 900'); ok = warte('Foto aufnehmen', 15) or 'ResolverActivity' in sh('dumpsys activity activities') or 'Chooser' in sh('dumpsys activity activities')
bild('foto'); pruefe('Fotoauswahl öffnet', ok); sh('input keyevent 4'); time.sleep(2)
w.close(); start()

for name, seite in (('Einstellen', 'Anmelden oder registrieren'), ('Meine', 'Anmelden oder registrieren')):
    tippe(name); pruefe(name, warte(seite)); time.sleep(2); bild(name.lower())
tippe('Anmelden oder registrieren'); time.sleep(4); w2 = texte()
if not any('Registrieren' in t for t in w2): sh('input swipe 500 1500 500 900 300'); time.sleep(2); tippe('Anmelden oder registrieren')
pruefe('Anmeldeseite', warte('Registrieren')); time.sleep(3); bild('konto')
l = texte(); pruefe('Registrierung ohne Firma und Funktion', not any('Firma' in t or 'Funktion' in t for t in l))
tippe('Mehr'); pruefe('Mehr', warte('Tarife und Preise')); bild('mehr')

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
    time.sleep(25)  # Android erlaubt stille Updates derselben App nur alle 30 Sekunden
    start(); time.sleep(12); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
    for i in range(45):
        if i == 20: sh(f'cmd jobscheduler run -f {P} 7')  # Android bremst stille Updates kurz nach dem Installieren
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')

# Ohne Internet
sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh(f'am force-stop {P}'); start()
pruefe('Hinweis ohne Internet', warte('Keine Verbindung', 60)); bild('offline')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print(abst[-3000:])

# Die echte, unterschriebene App: Start und Bilder für den Store
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirImmo.apk')).strip())
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Echte App startet', warte('Finde dein neues Zuhause', 60)); time.sleep(8); bild('store1')
sh('input swipe 500 1700 500 1000 600'); time.sleep(3); bild('store2')
for i, n in ((3, 'Einstellen'), (4, 'Meine')): tippe(n); time.sleep(10); bild('store%d' % i)
tippe('Mehr'); tippe('Tarife und Preise'); time.sleep(9); bild('store5')
tippe('Mehr'); time.sleep(3)
if finde('Nach Updates suchen'): tippe('Nach Updates suchen')
pruefe('Echte App ist aktuell', warte('neueste Version', 30)); bild('store6')
sys.exit(1 if fehler else 0)
