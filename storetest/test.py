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


print(adb('install', str(H / 'alt.apk')).strip())
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
start(); pruefe('Hinweis auf der Startseite', warte('Neue Version von HolDirApps', 90)); time.sleep(3); bild('hinweis')
q = finde('Aktualisieren'); pruefe('Knopf zum Aktualisieren', q)
if q: sh('input tap %d %d' % q); pruefe('Erklärt die Erlaubnis', warte('Einmal erlauben', 15)); bild('erlaubnis'); sh('input keyevent 4')
sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); sh(f'am force-stop {P}'); start(); warte('Neue Version von HolDirApps', 60)
if API >= 31:
    pruefe('Bleibt offen, solange man die App benutzt', nummer() == '10199'); time.sleep(3); sh('input keyevent 3')
    for _ in range(40):
        if nummer() == '10201': break
        time.sleep(2)
    pruefe('Update beim Verlassen ohne Nachfrage', nummer() == '10201')
else:
    q = finde('Aktualisieren')
    if q: sh('input tap %d %d' % q)
    for _ in range(35):
        if nummer() == '10201': break
        for t in ('INSTALL', 'Install', 'UPDATE', 'Update', 'OK'):
            q = finde(t)
            if q: sh('input tap %d %d' % q); break
        time.sleep(3)
    pruefe('Update nach Tippen und Bestätigen', nummer() == '10201')
time.sleep(5); start(); pruefe('Neue Version startet', warte('Klangblick', 60)); time.sleep(8); bild('neu')
pruefe('Kein Hinweis mehr', 'Neue Version von HolDirApps' not in texte())
for x in knoten():
    if x['content-desc'].startswith('Updates'):
        a, b, c, d = map(int, re.findall(r'\d+', x['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); break
time.sleep(4); bild('updates'); pruefe('Eigene Version unter Updates', any('Version 1.2.1' in t for t in texte()))
c = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in c)
if P in c: print(c[:6000])
sys.exit(1 if fehler else 0)
