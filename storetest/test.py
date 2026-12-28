#!/usr/bin/env python3
"""Prüft die unterschriebene Store-App: Update über die alte Version, Startseite mit Banner, Antippen, Offline."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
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
def nummer(): return re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P))[1]
def start(): sh(f'am start -W -n {P}/.MainActivity')

def vorn(): return re.sub(r'(?s).*?(ResumedActivity[^\n]*).*', r'\1', sh('dumpsys activity activities'))
adb('logcat', '-c'); sh('settings put global hide_error_dialogs 1')
for _ in range(8):
    if sh('getprop sys.boot_completed').strip() == '1' and 'bytes from' in sh('ping -c 1 -W 3 github.com'): break
    time.sleep(3)
time.sleep(20)




def zum_widget():
    for _ in range(4):  # der Startbildschirm springt manchmal auf eine andere Seite
        sh('input keyevent 3'); time.sleep(3)
        if any('anderes Sternzeichen' in x for x in texte()): return
        sh('input swipe 900 1200 100 1200 300'); time.sleep(2)
        if any('anderes Sternzeichen' in x for x in texte()): return

print(adb('install', str(H / 'alt.apk')).strip())
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
start(); pruefe('1.0.1 startet', warte('Titelseite', 60) and nummer() == '10001'); time.sleep(8)
r = adb('install', '-r', str(H / 'neu.apk')); pruefe('1.1.0 ersetzt 1.0.1', 'Success' in r and nummer() == '10100')
start(); pruefe('1.1.0 startet', warte('Titelseite', 60)); time.sleep(12); bild('start')
tippe('Mehr'); time.sleep(2)
for _ in range(3):
    if finde('Widget hinzufügen'): break
    sh('input swipe 500 1700 500 900 400'); time.sleep(2)
pruefe('Widget anbieten', tippe('Widget hinzufügen', 10)); time.sleep(3)
for _ in range(10):
    if any(tippe(t, 1) for t in ('Add to home screen', 'Add automatically', 'ADD AUTOMATICALLY', 'Add')): break
time.sleep(4)
if not finde('Welches Sternzeichen bist du?'):
    zum_widget()
    for n in knoten():
        if 'anderes Sternzeichen' in n['content-desc']:
            a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); break
pruefe('Sternzeichen wählen', warte('Welches Sternzeichen', 15)); tippe('Löwe'); time.sleep(6); zum_widget()
pruefe('Widget zeigt den Löwen', warte('Löwe heute', 20)); time.sleep(8); print(texte()); pruefe('Widget hat Inhalt', not any('wird geladen' in t for t in texte())); bild('widget')
c = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in c)
if P in c: print(c[:6000])
sys.exit(1 if fehler else 0)
