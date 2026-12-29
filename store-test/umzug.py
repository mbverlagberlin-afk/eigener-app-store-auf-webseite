#!/usr/bin/env python3
"""Prüft den Umzug mit den veröffentlichten Dateien: OneBerlinApps aus HolDirApps holen, HolDirApps entfernen."""
import functools, hashlib, http.server, json, pathlib, re, shutil, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; W = H.parent; API = int(sys.argv[1]); P = 'de.onemultimedia.oneberlinapps'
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
def finde(t, letzte=False):
    for n in (reversed if letzte else list)(knoten()):
        if t in (n['text'], n['content-desc']):
            a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); return (a + c) // 2, (b + d) // 2
def tippe(t, sek=25, letzte=False):
    e = time.time() + sek
    while time.time() < e:
        p = finde(t, letzte)
        if p: sh('input tap %d %d' % p); time.sleep(1.5); return True
        time.sleep(1)
    return False
def warte(t, sek=40):
    e = time.time() + sek
    while time.time() < e:
        if any(t in x for x in texte()): return True
        time.sleep(1.5)
    return False
def bild(n): (B / f'{API}-{n}.png').write_bytes(adb('exec-out', 'screencap', '-p', bytes_=True))
def pruefe(name, ok):
    print('ok   ' if ok else 'FEHLER', name, flush=True)
    if not ok: fehler.append(name); bild('fehler-%d' % len(fehler)); print('   ', texte()[:30])
def rolle(n=1):
    for _ in range(n): sh('input swipe 540 1700 540 700 500'); time.sleep(1.2)
def zurueck_in_die_app():
    """Startet Android die Google-Dienste neu, beendet es auch Apps, die sie gerade benutzen. Dann geht es nach dem Protokoll weiter."""
    if sh('pidof ' + P).strip(): return
    print('     App wurde beendet:', [z for z in adb('logcat', '-d', '-b', 'events').splitlines() if P in z and ('am_kill' in z or 'am_proc_died' in z or 'am_crash' in z or 'am_anr' in z)], flush=True); start(); time.sleep(5)
def rolle_zu(t, mal=14):
    zurueck_in_die_app()
    for _ in range(mal):
        p = finde(t)
        if p and p[1] < 1900: return True
        rolle()
    return False
def zurueck(): sh('input keyevent 4'); time.sleep(1.5)
def nummer(): return re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P) + 'versionCode=0')[1]
def start(*a): sh(f'am start -W -n {P}/de.onemultimedia.holdirapps.MainActivity ' + ' '.join(a))

ALT = 'de.onemultimedia.holdirapps'
def da(p): return ('package:' + p) in sh('pm list packages').split()
def bestaetige(fertig, *worte):
    for _ in range(45):
        if fertig(): return True
        for k in worte:
            p = finde(k)
            if p: sh('input tap %d %d' % p); break
        time.sleep(2)
    return False
import urllib.request
for _ in range(20):  # GitHub gibt neue Dateien erst nach bis zu fünf Minuten aus
    if b'"oneberlinapps"' in urllib.request.urlopen('https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/main/katalog/apps.json').read(): break
    time.sleep(20)
sh('input keyevent 82'); adb('logcat', '-c'); print(adb('install', str(W / 'update/HolDirApps.apk')).strip())
if API >= 33: [sh(f'pm grant {ALT} android.permission.POST_NOTIFICATIONS')]
sh(f'appops set {ALT} REQUEST_INSTALL_PACKAGES allow')
sh(f'am start -W -n {ALT}/.MainActivity'); pruefe('Alter Store zeigt den neuen', warte('OneBerlinApps', 60)); time.sleep(5); bild('u1-alt')
sh(f'am start -W -n {ALT}/.MainActivity --es ziel oneberlinapps'); time.sleep(4); bild('u2-alt-seite')
pruefe('Holen im alten Store', tippe('OneBerlinApps: App holen'))
pruefe('Neuer Store ist installiert', bestaetige(lambda: da(P), 'Install', 'INSTALL')); pruefe('Richtige Version', nummer() == str(json.loads((W / 'oneberlinapps/version.json').read_text())['build']))
time.sleep(8)  # der Dialog von Android holt den alten Store sonst noch einmal nach vorn
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
start(); pruefe('Hinweis auf den alten Store', warte('Entfernen', 60)); time.sleep(6); bild('u3-neu')
pruefe('Preise auf der Seite', rolle_zu('App bestellen') or (not sh('pidof ' + P).strip() and rolle_zu('App bestellen'))); tippe('App bestellen'); pruefe('Preise', warte('1.490 €', 15)); bild('u4-preise')
pruefe('Wartung', rolle_zu('Wartungsservice')); pruefe('79 Euro', warte('79 € im Monat', 10)); zurueck(); start()
for _ in range(9): sh('input swipe 540 700 540 1700 300')
tippe('Entfernen'); pruefe('Alter Store ist weg', bestaetige(lambda: not da(ALT), 'OK', 'Uninstall', 'UNINSTALL'))
start(); time.sleep(3); pruefe('Hinweis verschwindet', 'Entfernen' not in texte() and warte('Für dich', 10)); bild('u5-fertig')
a = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in a)
print('Fehler:', fehler) if fehler else print('Alles bestanden'); sys.exit(bool(fehler))
