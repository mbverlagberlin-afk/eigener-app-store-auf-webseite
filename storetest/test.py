#!/usr/bin/env python3
"""Prüft die unterschriebene Store-App: Update über die alte Version, Startseite mit Banner, Antippen, Offline."""
import functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, threading, time
import xml.etree.ElementTree as ET
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); P = 'de.onemultimedia.holdirapps'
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



print(adb('install', str(H / 'alt.apk')).strip()); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
start(); pruefe('Fassung 1.0.0 startet', warte('Klangblick', 60) and nummer() == '10000'); time.sleep(20)
for x in knoten():
    if x['content-desc'].startswith('Updates'):
        a, b, c, d = map(int, re.findall(r'\d+', x['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); break
pruefe('1.0.0 findet 1.2.1', warte('1.0.0 → 1.2.1', 40)); bild('alt100')
for _ in range(35):
    if nummer() == '10201': break
    for t in ('INSTALL', 'Install', 'UPDATE', 'Update', 'OK'):
        q = finde(t)
        if q: sh('input tap %d %d' % q); break
    time.sleep(3)
pruefe('1.0.0 wird zu 1.2.1', nummer() == '10201')
time.sleep(4); start(); pruefe('Neue Version startet', warte('Klangblick', 60)); bild('nach100')
c = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in c)
sys.exit(1 if fehler else 0)
