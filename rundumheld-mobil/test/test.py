#!/usr/bin/env python3
"""Prüft die App auf einem Android-Gerät: ansehen, auswählen, an den PC und auf eine SD-Karte senden, löschen, Updates."""
import functools, hashlib, math, shlex, struct, tempfile, wave, http.server, json, os, pathlib, re, subprocess, sys, threading, time, urllib.request
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.rundumheldmobil'
B = H / 'bilder'; B.mkdir(exist_ok=True); fehler = []

def adb(*a, bytes_=False):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=120)
    return r.stdout if bytes_ else r.stdout.decode(errors='replace')
def sh(c): return adb('shell', c)
def knoten():
    for _ in range(4):
        sh('uiautomator dump /data/local/tmp/u.xml'); x = sh('cat /data/local/tmp/u.xml')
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
    if not ok: fehler.append(name); bild('fehler-%d' % len(fehler)); print('   ', texte()[:25]); print('\n'.join('    ' + z for z in adb('logcat', '-d', '-b', 'events').splitlines() if re.search(r'(wm|am)_.*(rundumheld|permission|nexuslauncher|kill|died|finish)', z))[-5000:])
def nummer(): m = re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P)); return m and m[1]  # beim Einspielen kurz leer
def start(): sh(f'am start -W -n {P}/.MainActivity')


def tippe_teil(t, sek=20):
    e = time.time() + sek
    while time.time() < e:
        for n in knoten():
            if t in n['text'] + n['content-desc']:
                a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); return True
        time.sleep(1)
    return False
def erlaube(bis, sek=40):
    """Tippt die Nachfragen von Android weg, bis der Text da ist."""
    e = time.time() + sek
    while time.time() < e:
        l = texte()
        if any(bis in x for x in l): return True
        for t in ('Allow all', 'Allow', 'ALLOW', 'Move to trash', 'Delete', 'DELETE'):
            p = finde(t)
            if p: sh('input tap %d %d' % p); break
        time.sleep(1.5)
    return False

# ---- Der PC: im Normalfall pc.py, mit PC_BEFEHL der echte Empfang aus Rundumheld ----
O = pathlib.Path(tempfile.mkdtemp()); pc = None
def pc_an():
    global pc
    (O / 'pc.json').unlink(missing_ok=True)
    pc = subprocess.Popen([*shlex.split(os.environ.get('PC_BEFEHL', f'{sys.executable} {H / "pc.py"}')), str(O)])
    for _ in range(40):
        if (O / 'pc.json').exists(): time.sleep(.5); return json.loads((O / 'pc.json').read_text())
        time.sleep(.5)
    sys.exit('PC startet nicht')
def code(): return json.loads((O / 'pc.json').read_text())['code']

# ---- Dateien fürs Handy ----
from PIL import Image, ImageDraw, ImageFilter
D = O / 'handy'; D.mkdir()
FARBEN = [((246, 183, 60), (226, 87, 76)), ((120, 196, 232), (12, 74, 110)), ((190, 228, 170), (31, 111, 80)), ((214, 178, 236), (91, 58, 140)), ((250, 190, 200), (178, 58, 94)), ((255, 222, 140), (238, 96, 85)),
          ((160, 210, 240), (60, 110, 60)), ((255, 205, 170), (120, 60, 90)), ((200, 230, 240), (40, 90, 130)), ((250, 225, 180), (150, 100, 50)), ((180, 200, 250), (40, 50, 110)), ((230, 245, 190), (90, 120, 40))]
def szene(i, b, h):
    o, u = FARBEN[i % 12]; m = Image.new('RGB', (b, h)); d = ImageDraw.Draw(m)
    for y in range(h): t = y / h; d.line((0, y, b, y), tuple(int(o[k] * (1 - t) + u[k] * t) for k in range(3)))
    x = b * (.2 + .055 * i); d.ellipse((x - 70, h * .22 - 70, x + 70, h * .22 + 70), (255, 250, 235))
    for e in range(3):
        f = tuple(int(c * (.95 - .25 * e)) for c in u)
        d.polygon([(0, h)] + [(q, h * (.52 + .14 * e) + math.sin(q / (b / (5 + e * 2 + i % 4)) + i + e * 2) * h * .06) for q in range(0, b + 9, 8)] + [(b, h)], f)
    return m.filter(ImageFilter.GaussianBlur(1))
def ort():
    e = Image.Exif(); g = e.get_ifd(0x8825); g[1] = 'N'; g[2] = (52.0, 31.0, 12.0); g[3] = 'E'; g[4] = (13.0, 24.0, 18.0); e[0x8825] = g; return e
FOTOS = ['Urlaub Ostsee 001.jpg', 'Urlaub Ostsee 002.jpg', 'Wanderung.jpg', 'Sonnenaufgang.jpg', 'Garten.jpg', 'Geburtstag.jpg', 'Bergsee.jpg', 'Abendrot.jpg', 'Küste.jpg', 'Dünen.jpg', 'Nachthimmel.jpg', 'Wiese.jpg']
def lege_an():
    for i, n in enumerate(FOTOS): szene(i, *((1600, 1200) if i % 3 else (1200, 1600))).save(D / n, quality=88, exif=ort()); os.utime(D / n, (1.79e9 - i * 90000,) * 2)
    for n in ('IMG-20261224-WA0001.jpg', 'IMG-20261225-WA0002.jpg'): szene(len(n) + int(n[-5]), 1000, 1000).save(D / n)
    m = Image.new('RGB', (1240, 1754), 'white'); d = ImageDraw.Draw(m); d.rectangle((110, 120, 560, 180), '#D3091C')
    for y in range(300, 1500, 60): d.rectangle((110, y, 700 + y * 37 % 430, y + 18), '#998')
    m.save(D / 'Rechnung November.pdf')
    (D / 'Einkaufsliste.txt').write_text('Brot\nMilch\n')
    with wave.open(str(D / 'Lied.wav'), 'wb') as w: w.setparams((1, 2, 22050, 0, 'NONE', '')); w.writeframes(b''.join(struct.pack('<h', int(9000 * math.sin(i * .06))) for i in range(66150)))
WA = '/sdcard/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images'
def aufs_handy():
    sh(f'mkdir -p "/sdcard/DCIM/Camera" "/sdcard/Music" "/sdcard/Documents" "{WA}/.Status"')
    adb('push', *[str(D / n) for n in FOTOS], '/sdcard/DCIM/Camera/'); adb('push', str(D / 'Lied.wav'), '/sdcard/Music/')
    adb('push', str(D / 'Rechnung November.pdf'), str(D / 'Einkaufsliste.txt'), '/sdcard/Documents/')
    for n in D.glob('IMG-*'): adb('push', str(n), WA + '/')
    adb('push', str(D / 'IMG-20261224-WA0001.jpg'), WA + '/.Status/Fremder Status.jpg')
    if not sh('ls /sdcard/Movies/Strand.mp4 2>/dev/null').strip(): sh('mkdir -p /sdcard/Movies; screenrecord --time-limit 3 --size 720x1280 /sdcard/Movies/Strand.mp4')
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
def bilder_da(n):
    """Direkt nach dem Hochfahren gehen Dateien manchmal verloren."""
    for _ in range(8):
        if sh('content query --uri content://media/external/images/media --projection _data').count('.jpg') >= n: return
        time.sleep(5); aufs_handy()
    print('[Mediathek unvollständig]')
def da(p): return bool(sh(f'ls "{p}" 2>/dev/null').strip())
def gleich(n, ordner): p = pathlib.Path(ordner) / n; return p.exists() and p.read_bytes() == (D / n).read_bytes()

def ruhig():
    """Kurz nach dem Hochfahren starten die Google-Dienste neu. Android beendet dabei auch Apps mit WebView."""
    sh('settings put global hide_error_dialogs 1')
    alt, seit, ende = None, time.time(), time.time() + 420
    while time.time() < ende:
        jetzt = sh('pidof com.google.android.gms.persistent').strip()
        if jetzt != alt or not jetzt: alt, seit = jetzt, time.time()
        elif time.time() - seit > 90: print('[Testgerät ist zur Ruhe gekommen]', flush=True); return
        time.sleep(3)
    print('[Testgerät kommt nicht zur Ruhe]', flush=True)

ruhig(); lege_an(); aufs_handy(); bilder_da(14); Pc = pc_an(); E = Pc['eingang']
apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
adb('logcat', '-c'); print(adb('install', str(H / 'apk/1.apk')).strip())
sh('settings put secure show_ime_with_hard_keyboard 0'); sh('settings put global hide_error_dialogs 1')

# Ansehen und auswählen
start(); pruefe('Frage nach der Erlaubnis', warte('Fotos anzeigen', 60)); bild('erlaubnis')
pruefe('Vor der Erlaubnis keine Werbung', not warte('Schließen', 12))
tippe('Erlauben'); pruefe('Fotos sind da', erlaube('14 Dateien')); time.sleep(3); bild('fotos')
pruefe('Update wird gemeldet', warte('9.9.9', 20))
# Werbebanner: sichtbar in der Übersicht, weg beim Auswählen, schließbar
def laeuft_werbung():
    r = urllib.request.Request('https://oneberlinmedia.de/wp-json/holdir-plus/v1/banner', b'{"form":"handy","live":true}', {'Content-Type': 'application/json', 'User-Agent': 'curl/8'})
    try: return bool(json.load(urllib.request.urlopen(r, timeout=30))['banner'])
    except Exception as e: print('Banner-Abfrage:', e); return False
werbung = laeuft_werbung(); print('[Werbebanner läuft: %s]' % werbung)
for _ in range(4):  # Viele Testgeräte zugleich: Die Webseite bremst manchmal, dann kommt kein Banner
    if not werbung or warte('Schließen', 30): break
    time.sleep(45); sh(f'am force-stop {P}'); start()
if werbung: pruefe('Werbebanner in der Übersicht', warte('Schließen', 10)); time.sleep(3); bild('werbung')
sh('settings put global ohne_werbung 1')  # sonst schöbe sich je nach Kampagne ein Werbefenster zwischen die Schritte
tippe_teil('Urlaub Ostsee 001.jpg, '); pruefe('Antippen wählt aus', warte('1 Datei, ', 10))
pruefe('Beim Auswählen keine Werbung', not finde('Schließen')); pruefe('Auswahl bleibt', warte('1 Datei, ', 10))
tippe('Urlaub Ostsee 002.jpg groß ansehen'); pruefe('Große Ansicht', warte('Nächste Datei', 10)); time.sleep(3); bild('gross')
tippe('Nächste Datei'); pruefe('Weiterblättern', warte('Wanderung.jpg', 10)); tippe('Auswählen'); sh('input keyevent 4')
pruefe('Auswahl aus der großen Ansicht', warte('2 Dateien, ', 10)); bild('auswahl')

# Verbinden: erst falscher, dann richtiger Code
tippe('An PC senden'); warte('suchen', 12); pruefe('Suche endet von selbst', any('Noch einmal suchen' in x for x in texte())); print(adb('logcat', '-d', '-s', 'Suche:*')[-1500:])
for _ in range(3):  # Das WLAN mancher Testgeräte braucht einen Moment
    if finde(Pc['name']): break
    tippe('Noch einmal suchen', 5); warte(Pc['name'], 10)
pruefe('PC wird gefunden', tippe(Pc['name'], 5)); warte('Verbinden', 10)
tippe('Code vom PC'); sh('input text AAAAABBBBB'); tippe('Verbinden'); pruefe('Falscher Code wird abgelehnt', warte('stimmt nicht', 30)); bild('code')
tippe('AAAAABBBBB'); sh('input keyevent ' + ' '.join(['67'] * 14)); sh('input keyevent ' + ' '.join(['112'] * 14)); sh('input text ' + code()); tippe('Verbinden')
pruefe('Verbunden und gesendet', erlaube('Alles gesichert', 60)); bild('gesichert')
pruefe('Fotos kamen unverändert an, mit Aufnahmeort', gleich('Urlaub Ostsee 001.jpg', E) and gleich('Wanderung.jpg', E)); print(sorted(os.listdir(E)))

# Löschen erst danach und nur das Gesicherte
tippe('2 Dateien vom Handy löschen'); time.sleep(2); bild('loeschen'); pruefe('Nach dem Löschen sind zwölf übrig', erlaube('12 Dateien', 40))
pruefe('Nur die gesicherten Fotos sind weg', not da('/sdcard/DCIM/Camera/Wanderung.jpg') and not da('/sdcard/DCIM/Camera/Urlaub Ostsee 001.jpg') and da('/sdcard/DCIM/Camera/Garten.jpg'))

# Andere Bereiche
tippe('Videos'); pruefe('Videos', warte('1 Datei', 20)); tippe('Strand.mp4 groß ansehen'); time.sleep(4); bild('video'); sh('input keyevent 4'); tippe_teil('Strand.mp4, ')
tippe('Musik'); erlaube('Musik anzeigen', 10); tippe('Erlauben', 8); pruefe('Musik', erlaube('Lied.wav')); time.sleep(1); bild('musik'); tippe('Alle auswählen')
tippe('Dokumente'); pruefe('Dokumente verlangen eigene Freigabe', warte('Zugriff auf alle Dateien', 20)); bild('dokumente-frage')
sh(f'appops set --uid {P} MANAGE_EXTERNAL_STORAGE allow'); sh(f'appops set {P} MANAGE_EXTERNAL_STORAGE allow'); tippe('Fotos'); tippe('Dokumente')
pruefe('Dokumente', warte('Rechnung November.pdf', 20)); time.sleep(3); bild('dokumente'); tippe('Alle auswählen')
tippe('Rechnung November.pdf groß ansehen'); time.sleep(3); bild('pdf'); sh('input keyevent 4')
tippe('WhatsApp'); pruefe('WhatsApp ohne fremden Status', warte('2 Dateien', 20)); time.sleep(2); bild('whatsapp'); tippe('Alle auswählen')
pruefe('Auswahl über alle Bereiche', warte('6 Dateien, ', 10))
tippe('Fotos'); warte('12 Dateien', 20); time.sleep(2); pruefe('WhatsApp-Bild ist auch unter Fotos schon ausgewählt', any('WA0001.jpg' in x and 'ausgewählt' in x for x in texte())); tippe('WhatsApp'); warte('2 Dateien', 20)
tippe('An PC senden'); pruefe('Zweites Mal ohne Code', warte('Alles gesichert', 90)); bild('gesichert2')
pruefe('Alles kam unverändert an', all(gleich(n, E) for n in ('Lied.wav', 'Rechnung November.pdf', 'Einkaufsliste.txt', 'IMG-20261224-WA0001.jpg')))
pruefe('Video kam unverändert an', (pathlib.Path(E) / 'Strand.mp4').exists() and hashlib.sha256((pathlib.Path(E) / 'Strand.mp4').read_bytes()).hexdigest() == sh('sha256sum /sdcard/Movies/Strand.mp4').split()[0])
tippe('6 Dateien vom Handy löschen'); warte('Behalten', 10); bild('loeschen2'); tippe('Löschen'); erlaube('Nichts gefunden', 40)
pruefe('Dokumente, WhatsApp und Video gelöscht', not da('/sdcard/Documents/Einkaufsliste.txt') and not da(WA + '/IMG-20261224-WA0001.jpg') and not da('/sdcard/Movies/Strand.mp4') and da(WA + '/.Status/Fremder Status.jpg'))

# Übersicht: Gesichertes aus allen Bereichen später ansehen, auswählen und löschen
adb('push', str(D / 'Lied.wav'), '/sdcard/Music/'); sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
tippe('Fotos'); warte('10 Dateien', 20); tippe('Ansehen und löschen'); pruefe('Übersicht ohne Gesichertes erklärt sich', warte('Im Moment ist nichts da', 15)); sh('input keyevent 4'); time.sleep(1)
tippe_teil('Wiese.jpg, '); tippe('Musik'); warte('Lied.wav', 20); tippe_teil('Lied.wav, '); tippe('An PC senden'); pruefe('Foto und Lied gesichert', warte('Alles gesichert', 60)); tippe('Fertig')
sh(f'am force-stop {P}'); start(); pruefe('Gesichertes aus zwei Bereichen gezählt', warte('2 gesicherte Dateien', 30)); time.sleep(2); bild('gesicherte')
tippe('Ansehen und löschen'); pruefe('Übersicht öffnet sich', warte('Nichts ausgewählt', 15))
tippe('Wiese.jpg groß ansehen'); pruefe('Große Ansicht aus der Übersicht', warte('Auswählen', 10)); sh('input keyevent 4'); pruefe('Zurück zur Übersicht', warte('Nichts ausgewählt', 10))
tippe('Alles auswählen'); pruefe('Alles ausgewählt', warte('Nichts auswählen', 10)); time.sleep(2); bild('uebersicht')
tippe('Vom Handy löschen'); pruefe('Übersicht danach leer', erlaube('Im Moment ist nichts da', 40)); bild('uebersicht-leer')
pruefe('Nur das Gesicherte ist weg', not da('/sdcard/DCIM/Camera/Wiese.jpg') and not da('/sdcard/Music/Lied.wav') and da('/sdcard/DCIM/Camera/Garten.jpg') and gleich('Wiese.jpg', E))
sh('input keyevent 4'); time.sleep(2); pruefe('Knopf zur Übersicht bleibt', finde('Ansehen und löschen'))

# PC nicht erreichbar: verständlicher Hinweis, nichts wird zum Löschen angeboten
pc.kill(); pc.wait(); sh(f'am force-stop {P}'); start(); tippe('Fotos'); warte('9 Dateien', 20); tippe_teil('Garten.jpg, '); tippe('An PC senden')
pruefe('Hinweis, wenn der PC aus ist', warte('nicht erreichbar', 60)); bild('pc-aus'); pruefe('Dann kein Löschen', not any('vom Handy löschen' in t for t in texte())); tippe('Fertig')

# SD-Karte
sh('sm set-virtual-disk true'); time.sleep(6); disk = sh('sm list-disks').split(); print(disk)
if disk:
    sh(f'sm partition {disk[0]} public'); time.sleep(12); vol = [z.split() for z in sh('sm list-volumes public').splitlines() if 'mounted' in z]; print(vol)
    sh(f'am force-stop {P}'); start(); warte('Dateien zum Antippen', 20); tippe_teil('Garten.jpg, '); tippe('Auf USB-Stick'); pruefe('SD-Karte wird gefunden', warte(' öffnen', 15)); bild('stick'); tippe_teil(' öffnen'); time.sleep(4); bild('speicher')
    (tippe('CREATE NEW FOLDER', 6) or tippe('New folder', 6)); time.sleep(2); sh('input text Handy'); time.sleep(1); (tippe('OK', 5) or tippe('Ok', 3)); time.sleep(3); bild('ordner')
    tippe('USE THIS FOLDER', 6) or tippe('Use this folder', 6)
    pruefe('Auf die SD-Karte kopiert', erlaube('Alles gesichert', 60)); bild('sdkarte')
    if vol: adb('pull', f'/storage/{vol[0][2]}/Handy/Garten.jpg', str(O / 'Garten.jpg')); pruefe('Kopie auf der SD-Karte stimmt', gleich('Garten.jpg', O))
    tippe('Fertig'); sh(f'am force-stop {P}'); sh('sm set-virtual-disk false'); time.sleep(5)  # die Kopie dort zählt sonst mit
else: print('Dieses Testgerät kann keine SD-Karte nachbilden')

# Update mit Tippen
sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); sh('input keyevent 3'); start(); tippe('Einspielen')
for _ in range(25):
    if nummer() == '2': break
    for t in ('Update', 'UPDATE', 'Install', 'INSTALL', 'OK'):
        p = finde(t)
        if p: sh('input tap %d %d' % p); break
    time.sleep(2)
pruefe('Update durch Tippen', nummer() == '2')
if API >= 31:
    adb('uninstall', P); adb('install', str(H / 'apk/1.apk')); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
    start(); time.sleep(35); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
    for _ in range(30):
        if nummer() == '2': break
        time.sleep(2)
    pruefe('Update ohne Nachfrage', nummer() == '2')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print(abst[-4000:])

if not (H / '../update/RundumheldMobil.apk').exists() or os.environ.get('OHNE_ECHTE'): sys.exit(1 if fehler else 0)

# Die echte, unterschriebene App: Verbindung über die Adresse und Bilder für den Store
adb('uninstall', P); print(adb('install', '-g', str(H / '../update/RundumheldMobil.apk')).strip()); sh(f'appops set --uid {P} MANAGE_EXTERNAL_STORAGE allow'); aufs_handy(); bilder_da(14); Pc = pc_an()
sh('settings put global sysui_demo_allowed 1')
for d in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'):
    sh('am broadcast -a com.android.systemui.demo -e command ' + d)
start(); pruefe('Echte App startet', warte('14 Dateien', 60)); time.sleep(3); bild('store0')
for n in FOTOS[:2] + FOTOS[4:5]: tippe_teil(n + ', ')
time.sleep(1); bild('store1'); tippe('Bergsee.jpg groß ansehen'); time.sleep(3); bild('store2'); sh('input keyevent 4')
tippe('Dokumente'); warte('Rechnung', 20); time.sleep(3); bild('store3'); tippe('An PC senden'); tippe('Adresse selbst eingeben', 40); time.sleep(2)
tippe('Adresse des PCs'); sh('input text 10.0.2.2'); tippe('Code vom PC'); sh('input text ' + code()); bild('store4'); tippe('Verbinden')
pruefe('Echte App verbindet über die Adresse', warte('Alles gesichert', 60)); time.sleep(1); bild('store5'); tippe('Fertig'); tippe('Einstellungen'); time.sleep(3); bild('store6')
pc.kill(); sys.exit(1 if fehler else 0)
