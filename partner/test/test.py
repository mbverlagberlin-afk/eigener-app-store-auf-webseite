#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Bereiche, Dateiauswahl, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirpartner'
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
sh('settings put global hide_error_dialogs 1')  # Meldungen fremder Apps verdecken sonst alles; eigene Abstürze stehen im Protokoll

start()
if not warte('Händler stellen ihre Produkte ein', 60): time.sleep(45); sh(f'am force-stop {P}'); start()  # die Webseite bremst viele Testgeräte auf einmal
pruefe('Startseite', warte('Händler stellen ihre Produkte ein', 60)); time.sleep(6); bild('start')
pruefe('Kopf der Webseite ist ausgeblendet', not any('Telekom Shop' == t for t in texte()))
pruefe('Update wird gemeldet', warte('9.9.9'))

import urllib.request, websocket
pid = sh('pidof ' + P).strip(); adb('forward', 'tcp:9222', f'localabstract:webview_devtools_remote_{pid}')
s = [x for x in json.load(urllib.request.urlopen('http://localhost:9222/json')) if 'oneberlinmedia' in x['url']][0]
w = websocket.create_connection(s['webSocketDebuggerUrl'], suppress_origin=True)
def js(c): w.send(json.dumps(dict(id=1, method='Runtime.evaluate', params=dict(expression=c)))); return json.loads(w.recv())['result']['result'].get('value')
pruefe('Ansicht für die App ist an', 'hdp-app' in (js('document.documentElement.className') or ''))
pruefe('Nichts ragt seitlich heraus', js('document.documentElement.scrollWidth-innerWidth') == 0)
pruefe('Alter Name ist weg', js("document.body.innerText.indexOf('AffiNetOne')") == -1)
# Dateiauswahl: Eingabefeld in die Seite setzen und mit einem echten Tippen öffnen
js("var i=document.createElement('input');i.type='file';i.accept='.csv';i.style.cssText='position:fixed;left:0;top:0;width:100vw;height:60vh;z-index:99999999;background:#fff';document.body.appendChild(i)")
time.sleep(1); sh('input tap 200 900'); time.sleep(5); a = sh('dumpsys activity activities')
pruefe('Dateiauswahl öffnet', any(x in a for x in ('ChooserActivity', 'ResolverActivity', 'documentsui'))); bild('datei')
for _ in range(3):
    if P in re.sub(r'(?s).*?(ResumedActivity[^\n]*).*', r'\1', sh('dumpsys activity activities')): break
    sh('input keyevent 4'); time.sleep(2)
w.close(); start()

for name, seite in (('Händler', 'Melde dich an, um dein Partnerprogramm'), ('Publisher', 'Melde dich an, um Links')):
    tippe(name); pruefe(name, warte(seite)); time.sleep(3); bild(name.lower().replace('ä', 'ae'))
tippe('Mehr'); pruefe('Mehr', warte('AGB und Widerruf')); bild('mehr')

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
    adb('uninstall', P); adb('install', str(H / 'apk/1.apk')); time.sleep(25); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
    start(); time.sleep(12); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
    for _ in range(30):
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')

# Ohne Internet
sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh(f'am force-stop {P}'); start()
pruefe('Hinweis ohne Internet', warte('Keine Verbindung', 60)); bild('offline')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print('\n'.join('ABSTURZ ' + z for z in abst.splitlines() if not re.search(r'crashpad: (?!-----)', z))[:9000])

if not (H / '../update/HolDirPartner.apk').exists(): print('Noch keine unterschriebene App, Rest entfällt'); sys.exit(1 if fehler else 0)

# Die echte, unterschriebene App: Start und Bilder für den Store
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirPartner.apk')).strip())
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Echte App startet', warte('Händler stellen ihre Produkte ein', 60)); time.sleep(8); bild('store1')
sh('input swipe 500 1700 500 1000 600'); time.sleep(3); bild('store2')
for i, n in ((3, 'Händler'), (4, 'Publisher')): tippe(n); time.sleep(10); bild('store%d' % i)
tippe('Mehr'); time.sleep(3)
if finde('Nach Updates suchen'): tippe('Nach Updates suchen')
pruefe('Echte App ist aktuell', warte('neueste Version', 30)); bild('store6')
sys.exit(1 if fehler else 0)
