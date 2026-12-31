#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Name, Bereiche, Drehbücher, Herunterladen, Teilen, Meldungen über Neues, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirmedien'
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

apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
adb('logcat', '-c'); print(adb('install', str(H / 'apk/1.apk')).strip())
sh('settings put secure show_ime_with_hard_keyboard 0')

start()
if not warte('Aus unserem Verlag', 60): time.sleep(60); sh(f'am force-stop {P}'); start()  # die Webseite bremst viele Testgeräte auf einmal
pruefe('Startseite', warte('Aus unserem Verlag', 60)); time.sleep(6); bild('start')
pruefe('Neuer Name', 'OneBerlinMedien' in texte() and not any('HolDir' in t for t in texte()))
pruefe('Kopf der Webseite ist ausgeblendet', not any('Telekom Shop' == t for t in texte()))
pruefe('Update wird gemeldet', warte('9.9.9'))

for name, seite in (('Bücher', 'Bücher durchsuchen'), ('Musik', 'CDs und Vinyl'), ('Drehbücher', 'Für Produktionsfirmen')):
    tippe(name); pruefe(name, warte(seite)); time.sleep(4); bild(name.lower().replace('ü', 'ue'))
sh(f'am start -n {P}/.MainActivity --es ziel https://oneberlinmedia.de/film/drehbuecher/')
pruefe('Drehbücher für Filmschaffende', warte('Roter Horizont', 60)); time.sleep(4); bild('drehbuch')
pruefe('Kein Preis ohne Anmeldung', warte('Den Preis sehen Sie nach der Freischaltung', 40) and not any('€' in t for t in texte()))
sh(f'am start -n {P}/.MainActivity --es ziel https://oneberlinmedia.de/wp-content/plugins/woocommerce/assets/fonts/WooCommerce.woff2')
time.sleep(12); pruefe('Dateien landen auf dem Handy', 'WooCommerce' in sh('ls /sdcard/Download'))

# Meldung über ein neues Buch: einschalten, Dienst anstoßen, antippen
tippe('Mehr'); pruefe('Mehr', warte('Neues melden')); bild('mehr'); tippe('Neues melden')
for _ in range(5):
    if API < 33 or any(tippe(t, 2) for t in ('Allow', 'Zulassen', 'ALLOW')): break
time.sleep(2); pruefe('Meldungen sind an', any(n['text'].startswith('Neues melden') and n['checked'] == 'true' for n in knoten()))
(H / 'apk/neu.json').write_text(json.dumps([dict(id=1, zeit=int(time.time()) + 90000, titel='Testbuch ist da', text='Ein Auszug', url='https://oneberlinmedia.de/shop/stilles-wasser/')]))
sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 8').strip()); time.sleep(8)
sh('cmd statusbar expand-notifications'); pruefe('Meldung kommt an', warte('Testbuch ist da', 20)); bild('meldung')
tippe('Testbuch ist da'); pruefe('Meldung öffnet das Buch', warte('Stilles Wasser', 60)); time.sleep(4); bild('buch')
pruefe('Teilen', tippe('Teilen', 10)); time.sleep(4); a = sh('dumpsys activity activities'); pruefe('Teilen öffnet die Auswahl', 'Chooser' in a or 'ResolverActivity' in a); bild('teilen')
sh('input keyevent 4'); time.sleep(2)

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
    for _ in range(30):
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')

# Bilder für den Store: die neue Fassung ohne Update-Hinweis
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Start nach dem Update', warte('Aus unserem Verlag', 60)); time.sleep(8); bild('store1')
for i, s in enumerate(('medien/buecher', 'medien/musik', 'film/drehbuecher'), 2):
    sh(f'am start -n {P}/.MainActivity --es ziel https://oneberlinmedia.de/{s}/'); time.sleep(12); bild(f'store{i}')
sh('am broadcast -a com.android.systemui.demo -e command exit')

# Ohne Internet
sh('svc wifi disable'); sh('svc data disable'); time.sleep(3); sh(f'am force-stop {P}'); start()
pruefe('Hinweis ohne Internet', warte('Keine Verbindung', 60)); bild('offline')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
(B / f'{API}-absturz.txt').write_text(abst)
if P in abst: print(abst[-3000:])

# Die echte, unterschriebene App
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirMedien.apk')).strip())
start(); pruefe('Echte App startet', warte('Aus unserem Verlag', 60)); time.sleep(4); bild('echt')
tippe('Mehr'); time.sleep(3)
for _ in range(2): sh('input swipe 500 1600 500 700 400'); time.sleep(2)  # „Updates“ steht unten auf der Seite
if finde('Nach Updates suchen'): tippe('Nach Updates suchen')
pruefe('Echte App ist aktuell', warte('neueste Version', 30))
sys.exit(1 if fehler else 0)
