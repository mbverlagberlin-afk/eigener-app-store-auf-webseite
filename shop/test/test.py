#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Bereiche, Warenkorb, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time, urllib.request
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirshop'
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
def nummer(): m = re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P)); return m and m[1]  # beim Einspielen kurz leer
def start(): sh(f'am start -W -n {P}/.MainActivity')
def neustart():
    sh(f'am force-stop {P}'); time.sleep(2); start(); ok = warte('Ergebnisse', 60)
    if not ok: print('\n'.join([z for z in adb('logcat', '-d').splitlines() if P in z and re.search('ActivityManager|ActivityTaskManager|AndroidRuntime|lowmemory', z)][-12:]))
    # Startet sich der Google-Dienst im Testgerät neu, beendet Android die App mit. Nur dann ein zweiter Versuch.
    if not ok and re.search(P + r'.*depends on provider com\.google\.android\.gms', adb('logcat', '-d')): adb('logcat', '-c'); start(); ok = warte('Ergebnisse', 60)
    return ok

def laeuft_werbung():
    r = urllib.request.Request('https://oneberlinmedia.de/wp-json/holdir-plus/v1/banner', b'{"form":"handy","live":true}', {'Content-Type': 'application/json', 'User-Agent': 'curl/8'})
    try: return bool(json.load(urllib.request.urlopen(r, timeout=30))['banner'])
    except Exception as e: print('Banner-Abfrage:', e); return False

apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
adb('logcat', '-c'); print(adb('install', str(H / 'apk/1.apk')).strip())
sh('settings put secure show_ime_with_hard_keyboard 0')
sh('settings put global hide_error_dialogs 1')  # Meldungen fremder Apps verdecken sonst alles

start()
if not warte('Ergebnisse', 60): time.sleep(60); sh(f'am force-stop {P}'); start()  # die Webseite bremst viele Testgeräte auf einmal
pruefe('Startseite', warte('Ergebnisse', 60)); time.sleep(6); bild('start')
pruefe('Kopf der Webseite ist ausgeblendet', not any('OneNews' == t for t in texte()))
pruefe('Update wird gemeldet', warte('9.9.9'))

import websocket
pid = sh('pidof ' + P).strip(); adb('forward', 'tcp:9222', f'localabstract:webview_devtools_remote_{pid}')
s = [x for x in json.load(urllib.request.urlopen('http://localhost:9222/json')) if 'oneberlinmedia.de/shop/' in x['url']][0]  # nicht das Werbebanner
w = websocket.create_connection(s['webSocketDebuggerUrl'], suppress_origin=True)
def js(c): w.send(json.dumps(dict(id=1, method='Runtime.evaluate', params=dict(expression=c)))); return json.loads(w.recv())['result']['result'].get('value')
pruefe('Ansicht für die App ist an', 'hds-app' in (js('document.documentElement.className') or ''))
pruefe('Nichts ragt seitlich heraus', js('document.documentElement.scrollWidth-innerWidth') == 0)
pruefe('Keine Werbeplätze', js("[...document.querySelectorAll('.wordads-tag,.onx-slot,.onx-overlay')].filter(e=>e.offsetHeight).length") == 0)

# Das Werbebanner setzt die Webseite selbst unter die Produkte. Antippen muss zum Angebot führen, nicht in einen leeren Rahmen.
if laeuft_werbung():
    o = next(re.findall(r'\d+', n['bounds']) for n in knoten() if n['class'] == 'android.webkit.WebView')
    # Beim Scrollen lädt die Seite Produkte nach und schiebt das Banner weiter. Für den Tipp halten wir das an.
    js("window.fetch=()=>new Promise(()=>{});XMLHttpRequest.prototype.send=()=>{};1")
    r = alt = None
    for _ in range(15):
        alt, r = r, js("(()=>{const f=[...document.querySelectorAll('iframe[src*=zhk_live]')].find(f=>f.offsetHeight>40);if(!f)return '';f.scrollIntoView({block:'center'});const b=f.getBoundingClientRect();return [(b.left+b.right)/2*devicePixelRatio,(b.top+b.bottom)/2*devicePixelRatio].join()})()")
        if r and r == alt: break
        time.sleep(2)
    pruefe('Werbebanner auf der Shop-Seite', r and r == alt)
    if r:
        x, y = map(float, r.split(',')); bild('werbung')
        sh('input tap %d %d' % (x + int(o[0]), y + int(o[1]))); time.sleep(12); bild('getippt')
        vorn = sh('dumpsys window | grep mCurrentFocus'); print(vorn.strip()); offen = [x['url'] for x in json.load(urllib.request.urlopen('http://localhost:9222/json'))]; print(offen)
        pruefe('Antippen öffnet das Angebot', P not in vorn or not any('oneberlinmedia.de/shop/?' in u or u.endswith('/shop/') for u in offen))
        neustart()
w.close()
tippe('Bücher'); pruefe('Kategorie', warte('Stilles Wasser')); time.sleep(3); bild('buecher')
tippe('Suche'); time.sleep(2); sh('input text Wasser'); bild('tippen'); sh('input keyevent 66')
pruefe('Suche', warte('Gedruckte Bücher')); time.sleep(3); bild('suche')
tippe('Warenkorb'); pruefe('Warenkorb', warte('Dein Warenkorb' if API > 29 else 'Warenkorb'))  # der uralte Browser im Testgerät mit Android 10 zeigt nur die Überschrift; Handys aktualisieren ihn
time.sleep(3); bild('warenkorb')
pruefe('Suche nur auf den Listen', 'Suchen' not in texte())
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

# Bilder für den Store: ohne Update-Hinweis, mit aufgeräumter Statusleiste
def demo(an):
    sh('settings put global sysui_demo_allowed 1')
    for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false') if an else ('exit',):
        sh('am broadcast -a com.android.systemui.demo -e command ' + d)
demo(True); pruefe('Start nach dem Update', neustart()); time.sleep(8); bild('store1')
tippe('Bücher'); warte('Stilles Wasser'); time.sleep(6); bild('store2')
tippe('Stilles Wasser'); time.sleep(10); bild('store3')
tippe('Mehr'); time.sleep(3); bild('store4'); demo(False)

# Update ganz von selbst, ab Android 12
if API >= 31:
    adb('uninstall', P); adb('install', str(H / 'apk/1.apk')); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
    # Android erlaubt derselben App nur alle 30 Sekunden ein Update ohne Nachfrage
    start(); time.sleep(35); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
    for _ in range(30):
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')
    if nummer() != '2': print('\n'.join(z for z in adb('logcat', '-d').splitlines() if re.search('SilentUpdate|PackageInstaller|holdirshop.*[Ii]nstall', z))[-3000:])

# Ohne Internet
sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh(f'am force-stop {P}'); start()
pruefe('Hinweis ohne Internet', warte('Keine Verbindung', 60)); bild('offline')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print(abst[-3000:])

if not (H / '../update/HolDirShop.apk').exists(): print('Noch keine unterschriebene App, Rest entfällt'); sys.exit(1 if fehler else 0)

# Die echte, unterschriebene App
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirShop.apk')).strip())
start(); pruefe('Echte App startet', warte('Ergebnisse', 60)); bild('echt')
tippe('Mehr'); pruefe('Echte App ist aktuell', warte('neueste Version', 20))
sys.exit(1 if fehler else 0)
