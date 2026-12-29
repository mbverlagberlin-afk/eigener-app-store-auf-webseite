#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: Rubriken, Teilen, Meldungen über neue Artikel, Offline-Hinweis und beide Update-Wege."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time, urllib.request
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirnews'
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
def zum_widget():
    for _ in range(4):  # der Startbildschirm springt manchmal auf eine andere Seite
        sh('input keyevent 3'); time.sleep(3)
        if any('anderes Sternzeichen' in x for x in texte()): return
        sh('input swipe 900 1200 100 1200 300'); time.sleep(2)
        if any('anderes Sternzeichen' in x for x in texte()): return
def rolle_zu(t):  # „Mehr“ ist länger als der Bildschirm
    for _ in range(4):
        if finde(t): return
        sh('input swipe 500 1700 500 900 400'); time.sleep(2)
def nummer(): return re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P))[1]
def start(): sh(f'am start -W -n {P}/.MainActivity')

def hole(u): return urllib.request.urlopen(urllib.request.Request('https://oneberlinmedia.de/wp-json/holdirnews/v1/' + u, headers={'User-Agent': 'HolDirNews-Test'}), timeout=60).read()
HOROSKOP, NEUES = hole('horoskop'), hole('neu')
apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
adb('logcat', '-c'); print(adb('install', str(H / 'apk/1.apk')).strip())
sh('settings put secure show_ime_with_hard_keyboard 0')
sh('settings put global hide_error_dialogs 1')  # Meldungen fremder Apps verdecken sonst alles; eigene Abstürze stehen im Protokoll
for _ in range(8):  # erst wenn das Testgerät fertig hochgefahren und im Internet ist
    if sh('getprop sys.boot_completed').strip() == '1' and 'bytes from' in sh('ping -c 1 -W 3 oneberlinmedia.de') + sh('ping -c 1 -W 3 github.com'): break
    time.sleep(3)
time.sleep(20)

start(); pruefe('Startseite', warte('HOROSKOP', 90)); time.sleep(6); bild('start')
pruefe('Kopf der Webseite ist ausgeblendet', not any('OneNews' == t for t in texte()))
pruefe('Update wird gemeldet', warte('9.9.9'))

for name, seite in (('Immobilien', 'Finde dein neues'), ('Kleinanzeigen', 'Kaufen und verkaufen')):
    tippe(name); pruefe(name, warte(seite)); time.sleep(4); bild(name.lower())

# Meldung über einen neuen Artikel: einschalten, Dienst anstoßen, antippen
tippe('Mehr'); time.sleep(2); bild('mehr'); pruefe('Rubrik Blaulicht Berlin', any('Blaulicht Berlin' == t for t in texte())); rolle_zu('Neue Artikel melden'); pruefe('Mehr', warte('Neue Artikel melden')); bild('mehr2'); tippe('Neue Artikel melden')
for _ in range(5):
    if API < 33 or any(tippe(t, 2) for t in ('Allow', 'Zulassen', 'ALLOW')): break
time.sleep(2); pruefe('Meldungen sind an', any(n['text'].startswith('Neue Artikel melden') and n['checked'] == 'true' for n in knoten()))
(H / 'apk/neu.json').write_text(json.dumps([dict(id=1, zeit=int(time.time()) + 90000, titel='Testartikel ist da', text='Ein Auszug', url='https://oneberlinmedia.de/testmagazin/klarstein-marcia/')]))
sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 8').strip()); time.sleep(8)
sh('cmd statusbar expand-notifications'); pruefe('Meldung kommt an', warte('Testartikel ist da', 20)); bild('meldung')
tippe('Testartikel ist da'); pruefe('Meldung öffnet den Artikel', warte('Pflanzenmilchbereiter', 60)); time.sleep(4); bild('artikel')
pruefe('Teilen', tippe('Artikel teilen', 10)); time.sleep(4); a = sh('dumpsys activity activities'); pruefe('Teilen öffnet die Auswahl', 'Chooser' in a or 'ResolverActivity' in a); bild('teilen')
sh('input keyevent 4'); time.sleep(2)

# Widget: hinzufügen, Sternzeichen wählen, Schlagzeile und Horoskop öffnen. Die Inhalte sind die echten der Webseite.
(H / 'apk/horoskop.json').write_bytes(HOROSKOP); (H / 'apk/neu.json').write_bytes(NEUES)
sh(f'am force-stop {P}'); start(); warte('Mehr'); tippe('Mehr'); time.sleep(2)
for _ in range(3):
    if finde('Widget hinzufügen'): break
    sh('input swipe 500 1700 500 900 400'); time.sleep(2)
bild('widget-mehr'); pruefe('Widget anbieten', tippe('Widget hinzufügen', 10)); time.sleep(3); bild('widget-frage')
for _ in range(10):
    if any(tippe(t, 1) for t in ('Add to home screen', 'Add automatically', 'ADD AUTOMATICALLY', 'Add')): break
time.sleep(4)
if not finde('Welches Sternzeichen bist du?'):
    zum_widget(); bild('widget-neu')
    for n in knoten():
        if 'anderes Sternzeichen' in n['content-desc']:
            a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); break
pruefe('Sternzeichen wählen', warte('Welches Sternzeichen', 15)); bild('widget-wahl'); tippe('Löwe'); time.sleep(2)
print(sh(f'cmd jobscheduler run -f {P} 9').strip()); zum_widget()
spruch = list(json.loads(HOROSKOP)['tage'].values())[0]['zeichen']['loewe']['tag']; artikel = json.loads(NEUES)[0]
pruefe('Widget zeigt den Löwen', warte('Löwe heute', 20)); pruefe('Widget zeigt das Horoskop von heute', warte(spruch[:40], 20)); pruefe('Widget zeigt die neueste Schlagzeile', warte(artikel['titel'][:40], 20)); bild('widget')
if API >= 31: sh('cmd uimode night yes'); time.sleep(5); bild('widget-dunkel'); sh('cmd uimode night no'); time.sleep(4)
zum_widget()
tippe(artikel['titel']); pruefe('Schlagzeile öffnet die App', warte('Titelseite', 30) and warte(artikel['titel'][:20], 60)); bild('widget-artikel')
zum_widget(); tippe('Löwe heute'); pruefe('Horoskop öffnet sich', warte('23. Juli bis', 60)); time.sleep(3); bild('horoskop')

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
sh('svc wifi enable'); sh('svc data enable'); time.sleep(10); adb('uninstall', P); print(adb('install', str(H / '../update/HolDirNews.apk')).strip())
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Echte App startet', warte('HOROSKOP', 60)); time.sleep(8); bild('store1')
sh('input swipe 500 1900 500 700 600'); time.sleep(3); bild('store2')
sh(f"am start -n {P}/.MainActivity --es ziel 'https://oneberlinmedia.de/news/?thema=ratgeber'"); time.sleep(12); bild('store3')
sh(f'am start -n {P}/.MainActivity --es ziel https://oneberlinmedia.de/testmagazin/klarstein-marcia/'); time.sleep(12); bild('store4')
tippe('Mehr'); time.sleep(3); rolle_zu('Du hast'); rolle_zu('Nach Updates suchen')
if finde('Nach Updates suchen'): tippe('Nach Updates suchen')
pruefe('Echte App ist aktuell', warte('neueste Version', 30)); bild('store5')
sys.exit(1 if fehler else 0)
