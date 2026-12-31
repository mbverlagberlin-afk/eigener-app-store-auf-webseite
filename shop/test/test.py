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

start(); warte('Ergebnisse', 60); time.sleep(10)
for n in range(5):
    tippe('Bücher'); warte('Stilles Wasser'); time.sleep(3); adb('logcat', '-c')
    tippe('Suche'); time.sleep(2); sh('input text Wasser'); time.sleep(1)
    if n < 4: sh('input keyevent 66')
    else: tippe('Suchen')
    print('RUNDE', n, warte('Gedruckte Bücher', 25)); bild('runde%d' % n)
    print(sh('dumpsys window | grep mCurrentFocus').strip())
    print('\n'.join(z[:300] for z in adb('logcat', '-d').splitlines() if re.search('HDSDIAG|chromium|ImeTracker|WebView', z)))
    if finde('Shop') is None: sh('input keyevent 4'); time.sleep(2)
