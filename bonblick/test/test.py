#!/usr/bin/env python3
"""Prüft Bonblick auf einem Android-Gerät: Zettel, Bons vom Foto und aus PDF, Preise, Sicherung und Updates.
Aufruf: test.py <Android-Stufe> <bon|rest|bilder>, bilder macht die Bilder für den App Store"""
import datetime, functools, hashlib, http.server, json, os, pathlib, re, subprocess, sys, tempfile, threading, time
import xml.etree.ElementTree as ET
sys.path.insert(0, str(pathlib.Path(__file__).parent)); import bons
H = pathlib.Path(__file__).parent; API = int(sys.argv[1]); TEIL = sys.argv[2]; P = 'de.onemultimedia.bonblick'
B = H / 'bilder'; B.mkdir(exist_ok=True); fehler = []

def adb(*a, bytes_=False):
    try: r = subprocess.run(['adb', *a], capture_output=True, timeout=120)
    except subprocess.TimeoutExpired: print('   [Testgerät antwortet nicht: %s]' % ' '.join(a)[:90], flush=True); return b'' if bytes_ else ''
    return r.stdout if bytes_ else r.stdout.decode(errors='replace')
def sh(c): return adb('shell', c)
def knoten():
    for _ in range(4):
        sh('uiautomator dump /data/local/tmp/u.xml'); x = sh('cat /data/local/tmp/u.xml')
        if x.startswith('<?xml'):
            k = [n.attrib for n in ET.fromstring(x).iter('node')]
            # Hängt eine Google-App des Testgeräts, liegt ihre Meldung über Bonblick. Meldungen über Bonblick selbst bleiben stehen.
            f = next((n['text'] for n in k if n['text'].endswith(("isn't responding", 'keeps stopping', 'has stopped'))), '')
            if f and 'Bonblick' not in f:
                print('   [Testgerät meldet: %s]' % f, flush=True)
                z = next((wo(n) for n in k if n['text'] in ('Close app', 'OK')), None)
                if z: sh('input tap %d %d' % z); time.sleep(2); continue
            return k
        time.sleep(1)
    return []
def texte(): return [t for n in knoten() for t in (n['text'], n['content-desc']) if t]
def wo(n): a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); return (a + c) // 2, (b + d) // 2
def finde(t, teil=False):
    for n in knoten():
        if any(t == x or teil and t in x and not x.startswith('Preview') for x in (n['text'], n['content-desc'])): return wo(n)  # „Preview the file …“ öffnet die Datei nur
def tippe(t, sek=30, teil=False):
    e = time.time() + sek
    while time.time() < e:
        p = finde(t, teil)
        if p: sh('input tap %d %d' % p); time.sleep(2.5 if int(sys.argv[1]) < 30 else .7); return True  # Android 9 ist im Testgerät langsam
        time.sleep(1)
    print('   [nicht gefunden: %s]' % t, flush=True); return False
def warte(t, sek=45):
    e = time.time() + sek
    while time.time() < e:
        if any(t in x for x in texte()): return True
        time.sleep(1.5)
    return False
def rolle(t, mal=8, teil=False):
    """Schiebt die Liste hoch, bis der Text zu sehen ist."""
    b, h = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1])
    for _ in range(mal):
        if finde(t, teil): return True
        sh(f'input swipe {b // 2} {int(h * .62)} {b // 2} {int(h * .32)} 400'); time.sleep(.8)
    return False
def bild(n): (B / f'{API}-{TEIL}-{n}.png').write_bytes(adb('exec-out', 'screencap', '-p', bytes_=True))
def pruefe(name, ok):
    print('ok   ' if ok else 'FEHLER', name, flush=True)
    if not ok: fehler.append(name); bild('fehler-%d' % len(fehler)); print('   ', texte()[:40], flush=True)
def nummer(): m = re.search(r'versionCode=(\d+)', sh('dumpsys package ' + P)); return m and m[1]
def start(): sh(f'timeout 40 am start -W -n {P}/.MainActivity')
def schreib(s): time.sleep(.6); sh('input text ' + s.replace(' ', '%s')); time.sleep(.6)
def tastatur_zu():
    # Solange getippt wird, blendet die App die Leiste unten aus
    time.sleep(1)
    if not finde('Preise'): sh('input keyevent 4'); time.sleep(1)
def ruhig():
    """Kurz nach dem Hochfahren starten die Google-Dienste neu. Android beendet dabei auch Apps mit WebView."""
    alt, seit, ende = None, time.time(), time.time() + 300
    while time.time() < ende:
        jetzt = sh('pidof com.google.android.gms.persistent').strip()
        if jetzt != alt or not jetzt: alt, seit = jetzt, time.time()
        elif time.time() - seit > 60: return
        time.sleep(3)

def waehle(*namen):
    """Holt Fotos über die Dateiauswahl von Android, so wie der Nutzer."""
    adb('logcat', '-c')
    if not tippe('Foto oder PDF auswählen', 10): return False
    if not datei(namen[0]): return False
    if len(namen) > 1:
        # Langes Drücken wählt mehrere aus. Oben steht dann „1 selected“.
        for _ in range(4):
            p = finde(namen[0], True); sh('input swipe %d %d %d %d 1200' % (*p, *p)); time.sleep(1.5)
            if any('selected' in x for x in texte()): break
        tippe(namen[1], 10, True); time.sleep(1); print('   ', [x for x in texte() if 'selected' in x])
        return tippe('SELECT', 4) or tippe('Select', 4) or tippe('OPEN', 4) or tippe('Open', 4)
    return tippe(namen[0], 10, True)
def datei(name):
    """Sucht eine Datei in der Dateiauswahl."""
    b, h = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1])
    for i in range(14):
        t = texte()
        if 'List view' in t: tippe('List view', 2); time.sleep(1); t = texte()  # als Liste passen alle Dateien auf den Bildschirm
        if any(name == x for x in t): return True
        if i == 4: tippe('Show roots', 3); p = [wo(k) for k in knoten() if k['text'] == 'Downloads'][-1:]; p and sh('input tap %d %d' % p[0]); time.sleep(1)
        elif any(x.endswith(('.jpg', '.pdf')) for x in t): sh(f'input swipe {b // 2} {int(h * .7)} {b // 2} {int(h * .45)} 500')
        elif i > 1: tippe('Downloads', 2) if 'Downloads' in t else tippe('Show roots', 2)
        time.sleep(1)
    return False
def gelesen(): print(adb('logcat', '-d', '-v', 'time', '-s', 'Bonblick:*', 'AndroidRuntime:E')[-3500:]); print('\n'.join('      ' + z.split('Bonzeile: ')[-1] for z in adb('logcat', '-d', '-s', 'Bonzeile:*').splitlines() if 'Bonzeile' in z), flush=True)

ruhig()
sh('settings put global hide_error_dialogs 1; settings put secure show_ime_with_hard_keyboard 0; settings put global ohne_werbung ' + ('0' if TEIL == 'rest' else '1'))
sh('su 0 date 122812002026.00'); sh('setprop persist.sys.timezone Europe/Berlin')
D = pathlib.Path(tempfile.mkdtemp()); bons.male(D)
for n in D.iterdir(): adb('push', str(n), '/sdcard/Download/')
sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(3)
apk = (H / 'apk/2.apk').read_bytes()
(H / 'apk/version.json').write_text(json.dumps(dict(version='9.9.9', build=1 if TEIL == 'bilder' else 2, apk='2.apk', sha256=hashlib.sha256(apk).hexdigest())))
(H / 'apk/preise.json').write_text(json.dumps(dict(stand='2026-12-28', quelle='Test', waren=[['Butter mild', '250 g', [['Lidl', 179, '2026-12-20'], ['Netto', 149, '2026-12-20']]], ['Klopapier extra weich', '8 Stück', [['dm', 345, '2026-12-01']]]])))
if TEIL == 'angebote':
    tag = lambda n: (datetime.date.today() + datetime.timedelta(n)).isoformat()
    (H / 'apk/angebote.json').write_text(json.dumps(dict(stand=tag(0), angebote=[['MILPRIMA Faire H-Milch', '1 l', 'PENNY', 139, tag(-1), tag(4)], ['Milchreis', '200 g', 'PENNY', 49, tag(-1), tag(4)], ['WEIHENSTEPHAN Frische Alpenmilch', '1-l-Packg.', 'Kaufland', 99, tag(3), tag(8)], ['Abgelaufene Milch', '1 l', 'PENNY', 1, tag(-9), tag(-3)]]
        + [['Apfelsaft Sorte %d' % i, '1 l', 'Kaufland', 100 + i, tag(-1), tag(4)] for i in range(12)])))
if TEIL == 'bilder':
    import urllib.request
    (H / 'apk/angebote.json').write_bytes(urllib.request.urlopen('https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/bonblick-preise/angebote.json', timeout=60).read())
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(H / 'apk')))
threading.Thread(target=srv.serve_forever, daemon=True).start()
print(adb('install', str(H / 'apk/1.apk')).strip()); start()
pruefe('App startet leer', warte('Dein Zettel ist leer', 60)); bild('leer')

if TEIL == 'angebote':
    tippe('Was brauchst du?'); schreib('Milch'); sh('input keyevent 66'); tastatur_zu(); pruefe('Zettel zeigt passende Angebote', warte('2 Angebote ansehen', 40)); bild('zettel')
    tippe('2 Angebote ansehen'); time.sleep(2); t = texte(); print('   ', t); pruefe('Nur Milch, kein Milchreis, nichts Abgelaufenes', any('Alpenmilch' in x for x in t) and any('H-Milch' in x for x in t) and not any('Milchreis' in x or 'Abgelaufen' in x for x in t)); bild('suche')
    tippe('MILPRIMA Faire H-Milch'); time.sleep(4); tippe('Zettel'); time.sleep(2); t = texte(); print('   ', t); pruefe('Angebot steht mit Preis auf dem Zettel', any('H-Milch, 1 l' in x for x in t) and any('PENNY, Angebot bis' in x for x in t) and any('1,39 €' in x for x in t)); bild('zettel2')
    tippe('Angebote'); time.sleep(1); tippe('Milch', 5); [sh('input keyevent 67') for _ in range(8)]; tastatur_zu(); pruefe('Läden zur Auswahl', warte('PENNY', 10)); tippe('Kaufland'); pruefe('Lange Bereiche sind gekürzt', warte('Alle 12 zeigen', 10) and 'Apfelsaft Sorte 3' not in texte()); bild('laden')
    tippe('Alle 12 zeigen'); pruefe('Bereich klappt auf', warte('Apfelsaft Sorte 3', 10) and 'Alle 12 zeigen' not in texte()); bild('alle')
    sh('settings put system font_scale 1.3'); time.sleep(5); pruefe('Große Schrift', 'Ausgaben' in texte()); bild('gross'); sh('settings put system font_scale 1.0'); time.sleep(3)

if TEIL == 'bon':
    tippe('Was brauchst du?'); schreib('Milch'); sh('input keyevent 66'); schreib('3x Bananen'); sh('input keyevent 66'); schreib('Klopapier'); tippe('Auf den Zettel')
    pruefe('Drei Sachen stehen auf dem Zettel', warte('3 Sachen', 10) and '3 × Bananen' in texte()); tastatur_zu()

    tippe('Bons'); warte('Noch keine Bons', 10); waehle('rewe.jpg'); ok = warte('Bon prüfen', 60); gelesen(); time.sleep(1); t = texte(); bild('rewe')
    pruefe('REWE-Bon gelesen, Summe passt', ok and any('Die Summe passt' in x for x in t) and 'REWE' in t and '22.12.2026' in t)
    if not ok: sys.exit('Ohne Bon hat der Rest keinen Sinn')
    pruefe('Menge und Pfand erkannt', '2 × 1,29 €' in t and any('0,616 kg' in x for x in t))
    tippe('Bon speichern'); pruefe('REWE-Bon gespeichert', warte('Alles auf den Zettel', 5) or rolle('Alles auf den Zettel')); sh('input keyevent 4'); pruefe('REWE-Bon in der Liste', warte('22. Dezember 2026', 15) and '21,53 €' in texte()); bild('bons')

    waehle('lidl.jpg'); ok = warte('Bon prüfen', 60); gelesen(); t = texte(); bild('lidl')
    pruefe('Lidl-Bon gelesen, Summe passt', ok and any('Die Summe passt' in x for x in t) and 'Lidl' in t and '27.12.2026' in t)
    # Eine Zeile ändern: Die Summe passt dann nicht mehr, danach wieder zurück
    tippe('Butter mild', 10, True); warte('Zeile löschen', 10); tippe('1,79'); sh('input keyevent 123 67 67 67 67'); schreib('9,79'); bild('aendern'); tippe('Fertig')
    pruefe('Änderung wird mit der Summe verglichen', warte('Auf dem Bon stehen 10,21 €, gelesen wurden 18,21 €', 10))
    tippe('Butter mild', 10, True); warte('Zeile löschen', 10); tippe('9,79'); sh('input keyevent 123 67 67 67 67'); schreib('1,79'); tippe('Fertig'); pruefe('Zurückgeändert', warte('Die Summe passt', 10))
    sh('input keyevent 4'); pruefe('Vor dem Verwerfen wird gefragt', warte('Bon nicht speichern?', 10)); tippe('Weiter prüfen'); tippe('Bon speichern'); time.sleep(2); t = texte(); bild('vergleich'); print('   ', t)
    pruefe('Vergleich mit dem letzten Einkauf', any('2 günstiger als beim letzten Mal. Zusammen 0,34 € weniger.' in x for x in t) and any('▼ 0,14 € günstiger als am 22. Dez' in x for x in t))
    pruefe('Vergleich mit Internetpreis', any('Bei Netto laut Internet 0,30 € günstiger' in x for x in t))
    sh('input keyevent 4'); pruefe('Lidl-Bon gespeichert', warte('27. Dezember 2026', 15))
    pruefe('Monatssumme', '31,74 €' in texte())

    waehle('ebon.pdf'); ok = warte('Bon prüfen', 60); gelesen(); pruefe('PDF-Bon gelesen, Summe passt', ok and warte('Die Summe passt', 5)); bild('pdf')
    tippe('Bon speichern'); pruefe('Doppelter Bon fällt auf', warte('Bon schon gespeichert', 10)); tippe('Nicht speichern')

    _, namen, summe = bons.aldi(); eu = f'{summe // 100},{summe % 100:02d} €'
    warte('Foto oder PDF', 10); waehle('aldi1.jpg', 'aldi2.jpg'); ok = warte('Bon prüfen', 200); gelesen(); pruefe('Langer Bon aus zwei Fotos, Summe passt', ok and warte('Die Summe passt', 5) and 'ALDI' in texte()); bild('lang')
    tippe('Bon speichern'); time.sleep(2); sh('input keyevent 4'); pruefe('Langer Bon gespeichert', warte(eu, 15))
    ganz = summe + 2153 + 1021; ganz = f'{ganz // 100},{ganz % 100:02d} €'
    tippe('Ausgaben'); pruefe('Ausgaben im Monat', warte('Wofür', 10) and ganz in texte()); bild('ausgaben'); print('   ', texte()); pruefe('Bereiche und Läden', rolle('Milch, Käse und Eier') and rolle('Lidl')); bild('ausgaben2')
    rolle('Günstiger geworden', 5); bild('ausgaben3'); tippe('Bons')

    waehle('quer.jpg'); ok = warte('Bon prüfen', 200); gelesen(); pruefe('Quer fotografierter Bon gelesen', ok and warte('Die Summe passt', 5)); sh('input keyevent 4'); tippe('Nicht speichern')
    waehle('tisch.jpg'); pruefe('Foto ohne Bon: verständlicher Hinweis', warte('Kein Bon erkannt', 200)); bild('kein-bon'); tippe('Abbrechen')

    # Preise und Zuordnung
    tippe('Preise'); pruefe('Preise stehen in der Liste', warte('DINKELBROT', 10) or rolle('DINKELBROT', 5, True)); bild('preise')
    tippe('Ware suchen'); schreib('vollm'); time.sleep(1); tastatur_zu(); t = texte(); pruefe('Suche findet beide Milchsorten zusammen oder einzeln', any('VOLLMILCH' in x.upper() for x in t)); bild('suche')
    print('   ', t); tippe('Vollmilch 3,8%', 5, True) or tippe('VOLLMILCH 3,8%', 5, True); pruefe('Beide Läden im Vergleich', warte('In deinen Läden', 10) and {'REWE', 'Lidl'} <= set(texte())); bild('ware')
    tippe('Umbenennen'); warte('Gibst du zwei', 10); n = [k for k in knoten() if k['class'].endswith('EditText')][-1]; sh('input tap %d %d' % wo(n)); sh('input keyevent 123 ' + '67 ' * 30); schreib('Milch'); tippe('Fertig'); pruefe('Umbenannt', warte('In deinen Läden', 10) and {'Milch', 'Lidl', 'REWE'} <= set(texte()))
    sh('input keyevent 4'); time.sleep(1)
    if finde('Umbenennen'): sh('input keyevent 4')  # Android 9 schließt mit dem ersten Zurück nur die Tastatur
    tippe('Zettel'); time.sleep(1); bild('zuordnen'); pruefe('Zettel bietet das Zuordnen an', bool(finde('Preis zuordnen')))
    tippe('Preis zuordnen'); warte('Welche Ware', 10); bild('zuordnen2'); pruefe('Passende Ware steht oben', tippe('Milch', 10))
    pruefe('Neuester Preis auf dem Zettel', warte('1,15 €', 10)); bild('zettel1')
    for _ in range(2):
        if not tippe('Preis zuordnen', 4): break
        warte('Welche Ware', 10); t = texte(); print('   ', t[:12]); (tippe('Bananen', 3) or tippe('BANANEN', 3)) if any('„Bananen“' in x for x in t) else tippe('Klopapier extra weich', 3, True)
    time.sleep(1); t = texte(); pruefe('Drei Bananen sind keine drei Kilo', '3 × Bananen' in t and any('Menge in kg fehlt' in x for x in t) and 'Etwa 4,60 €' in t and any('aus dem Internet' in x for x in t)); bild('stueck')
    tippe('3 × Bananen'); tippe('In kg angeben', 10); tippe('Weniger'); bild('menge'); tippe('Fertig'); time.sleep(1); t = texte(); print('   ', t); pruefe('Kilopreis und Hochrechnung', '2,75 kg Bananen' in t and '5,20 €' in t and 'Etwa 9,80 €' in t); bild('zettel2')
    tippe('Preise von REWE'); pruefe('Preise nach Laden', warte('1,29 €', 10)); bild('laden'); tippe('Neueste Preise aus allen Läden')
    tippe('Milch abhaken'); pruefe('Abhaken', warte('Im Korb', 10)); bild('korb'); tippe('Aufräumen'); time.sleep(1); pruefe('Aufräumen entfernt nur Abgehaktes', 'Im Korb' not in texte() and any('Bananen' in x for x in texte()))
    tippe('Was brauchst du?'); schreib('2 milch'); time.sleep(1); bild('vorschlag'); tippe('Auf den Zettel'); tastatur_zu(); pruefe('Zuordnung bleibt gemerkt', warte('2 × milch', 10) and any('2,30 €' in x for x in texte()))

    # Bon wieder auf den Zettel, Bon löschen
    tippe('Bons'); warte('Lidl', 10); tippe('27. Dezember 2026'); warte('Alles auf den Zettel', 10) or rolle('Alles auf den Zettel'); bild('bon'); rolle('Alles auf den Zettel'); tippe('Alles auf den Zettel'); pruefe('Alter Einkauf auf dem Zettel', warte('Etwa ', 10) and rolle('Eier Freiland', 5, True)); bild('zettel3')
    tippe('Bons'); tippe('22. Dezember 2026'); rolle('Bon löschen'); tippe('Bon löschen'); warte('Die Preise von diesem', 10); tippe('Löschen'); time.sleep(1); pruefe('Bon gelöscht', '22. Dezember 2026' not in texte())

    # Sichern, alles löschen, zurückholen
    tippe('Einstellungen'); warte('Neues Handy?', 10); bild('einstellungen'); rolle('Daten sichern'); tippe('Daten sichern'); (tippe('SAVE', 15) or tippe('Save', 5)); pruefe('Sicherung gespeichert', bool(sh('ls /sdcard/Download/ /sdcard/Documents 2>/dev/null | grep bonblick').strip()) or time.sleep(3) or bool(sh('ls -R /sdcard | grep bonblick').strip()))
    vorher = sh(f'run-as {P} sqlite3 databases/bonblick.db "select count(*) from posten" 2>/dev/null').strip(); print(sh('pm clear ' + P).strip()); time.sleep(5); start()
    # Direkt nach dem Löschen schluckt Android 16 den Start manchmal
    if not warte('Dein Zettel ist leer', 30): print(sh('dumpsys activity activities | grep -m3 -i resumedActivity'), adb('logcat', '-d', '-t', '300', '-s', 'ActivityManager:*', 'ActivityTaskManager:*')[-2500:]); start()
    pruefe('Alles gelöscht', warte('Dein Zettel ist leer', 30))
    tippe('Einstellungen'); rolle('Sicherung zurückholen'); tippe('Sicherung zurückholen'); s = re.search(r'Bonblick [\d-]+\.bonblick', sh('ls -R /sdcard/Download /sdcard/Documents')); s and datei(s[0]) and tippe(s[0], 15); pruefe('Sicherung wieder da', warte('Etwa ', 20)); bild('zurueck')
    tippe('Einstellungen'); rolle('Sicherung zurückholen'); tippe('Sicherung zurückholen'); da = datei('rewe.jpg') and tippe('rewe.jpg', 15, True); warte('Daten ersetzen?', 10); da = tippe('Ersetzen') and da; time.sleep(2); bild('falsch'); sh('input keyevent 4'); pruefe('Falsche Datei ändert nichts', da and warte('Etwa ', 10))
    # Drehen und Neustart
    sh('settings put system accelerometer_rotation 0; settings put system user_rotation 1'); time.sleep(3); bild('quer'); pruefe('Quer bedienbar', 'Was brauchst du?' in texte()); sh('settings put system user_rotation 0'); time.sleep(2)
    sh('settings put system font_scale 1.6'); time.sleep(3); start(); time.sleep(2); bild('gross'); sh('settings put system font_scale 1.0'); time.sleep(2)
elif TEIL == 'bilder':
    sh('settings put system time_12_24 24'); sh('settings put global sysui_demo_allowed 1')
    for b in ('enter', 'clock -e hhmm 1000', 'battery -e level 100 -e plugged false', 'network -e wifi show -e level 4 -e fully true', 'notifications -e visible false'): sh('am broadcast -a com.android.systemui.demo -e command ' + b)
    tippe('Bons')
    for n in (['rewe.jpg'], ['aldi1.jpg', 'aldi2.jpg'], ['lidl.jpg']):
        waehle(*n); pruefe('Gelesen: ' + n[0], warte('Die Summe passt', 200))
        if n[0] == 'lidl.jpg': bild('2')
        tippe('Bon speichern'); time.sleep(2); n[0] == 'lidl.jpg' and (time.sleep(3), bild('6')); sh('input keyevent 4'); warte('Kassenbon scannen', 20); time.sleep(3)
    bild('5'); tippe('Ausgaben'); time.sleep(2); bild('7'); tippe('Preise'); time.sleep(2); bild('3')
    tippe('Vollmilch 3,8%', 5, True) or tippe('VOLLMILCH 3,8%', 5, True); warte('In deinen Läden', 10)
    tippe('Umbenennen'); warte('Gibst du zwei', 10); n = [k for k in knoten() if k['class'].endswith('EditText')][-1]; sh('input tap %d %d' % wo(n)); sh('input keyevent 123 ' + '67 ' * 30); schreib('Vollmilch'); tippe('Fertig'); warte('Alle Einkäufe', 10); time.sleep(1); bild('4')
    sh('input keyevent 4'); time.sleep(1); tippe('Zettel')
    tippe('Was brauchst du?')
    for w in ('2 Vollmilch', 'Bananen', 'Butter mild 250g', 'Spaghetti 500g', 'Passata', 'Tomaten Rispe', 'Kaffee Crema 1kg', 'Zahncreme'): schreib(w); sh('input keyevent 66'); time.sleep(.5); print('   ', w, '| Fokus:', [k['content-desc'] or k['text'] or k['class'] for k in knoten() if k['focused'] == 'true'], flush=True)
    t = texte(); pruefe('Alle acht Sachen aufgeschrieben, umbenannte Ware mit Preis', '2 × Vollmilch' in t and '2,30 €' in t and 'Einstellungen' in t and 'Updates' not in t)
    tastatur_zu(); time.sleep(1); print(texte()); bild('1'); tippe('Angebote'); warte('Angebote von', 10); time.sleep(2); pruefe('Echte Angebote geladen', any('bis ' in x for x in texte())); bild('8')
elif TEIL == 'rest':
    import urllib.request
    def laeuft_werbung():
        r = urllib.request.Request('https://oneberlinmedia.de/wp-json/holdir-plus/v1/banner', b'{"form":"handy","live":true}', {'Content-Type': 'application/json', 'User-Agent': 'curl/8'})
        try: return bool(json.load(urllib.request.urlopen(r, timeout=30))['banner'])
        except Exception as e: print('Banner-Abfrage:', e); return False
    pruefe('Update wird gemeldet', warte('9.9.9', 20))
    w = laeuft_werbung(); print('[Werbebanner läuft: %s]' % w)
    for _ in range(4):
        if not w or warte('Schließen', 75): break
        time.sleep(45); sh(f'am force-stop {P}'); start()
    if w and not finde('Schließen'): print(adb('logcat', '-d', '-t', '4000', '-v', 'time', 'Bonblick:*', 'chromium:*', 'cr_*:I', 'WebViewFactory:*', 'AndroidRuntime:E', '*:S')[-5000:])
    if w and not finde('Schließen'): print(adb('logcat', '-d', '-b', 'crash')[:5000]); print(sh('grep -m1 "model name" /proc/cpuinfo; grep MemAvailable /proc/meminfo'))
    if w: pruefe('Werbebanner', warte('Schließen', 10)); time.sleep(3); bild('werbung'); tippe('Schließen'); pruefe('Werbebanner lässt sich schließen', any(time.sleep(2) or not finde('Schließen') for _ in range(5)))
    sh('settings put global ohne_werbung 1'); sh(f'am force-stop {P}'); start()

    # Teilen aus einer anderen App
    uri = re.search(r'_id=(\d+)', sh("content query --uri content://media/external/images/media --projection _id --where \"_display_name='rewe.jpg'\"") or ''); print(uri)
    # Kamera: öffnet sich und kommt sauber zurück. Währenddessen kein Update.
    sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow'); tippe('Kassenbon scannen'); time.sleep(12)
    def kamerafragen():
        """Die Kamera-App fragt beim ersten Start nach Ort und Rechten."""
        for _ in range(5):
            n = {x: wo(k) for k in knoten() for x in (k['text'], k['content-desc'])}; q = [t for t in ('NEXT', 'Next', 'While using the app', 'WHILE USING THE APP', 'Allow', 'ALLOW', 'Deny', 'No thanks') if t in n]
            if not q: return
            sh('input tap %d %d' % n[q[0]]); time.sleep(2)
    vorn = sh('dumpsys activity activities | grep -m3 -i "resumedActivity"'); print(vorn); bild('scanner'); print('   ', texte()[:20])
    pruefe('Scanner geht auf oder bietet die Kamera an', 'gms' in vorn or bool(finde('Kein Bon gescannt')))
    if 'gms' in vorn:
        if API >= 31: print(sh(f'cmd jobscheduler run -f {P} 7').strip()); time.sleep(15); pruefe('Kein Update, während der Scanner offen ist', nummer() == '1')
        # Im Testgerät fehlt der Play Store, der Scanner lässt sich dort nicht nachladen
        tippe('Cancel', 5) or sh('input keyevent 4'); pruefe('Ohne Scanner hilft die Kamera weiter', warte('Kein Bon gescannt', 10)); bild('ohne-scanner')
    if True:
        tippe('Fotografieren'); time.sleep(16 if API < 30 else 8)
        kamerafragen()
        vorn = sh('dumpsys activity activities | grep -m3 -i "resumedActivity"'); print(vorn); pruefe('Kamera geht auf', 'bonblick' not in vorn and ('amera' in vorn)); bild('kamera')
        if API >= 31: print(sh(f'cmd jobscheduler run -f {P} 7').strip()); time.sleep(15); pruefe('Kein Update, während die Kamera offen ist', nummer() == '1')
        if API < 30:
            # Beim Auslösen stürzt der ganze Simulator mit Android 9 ab („FATAL: Unknown format: 0x18“). Dort zählt nur der Abbruch.
            for _ in range(3):
                sh('input keyevent 4'); time.sleep(2)
                if 'bonblick' in sh('dumpsys activity activities | grep -m3 -i "resumedActivity"'): break
            pruefe('Zurück aus der Kamera ohne Foto', warte('Kassenbon scannen', 10)); bild('nach-kamera')
        else:
            for _ in range(3):
                sh('input keyevent 27'); time.sleep(6); bild('kamera2')
                for t in ('Done', 'DONE', 'OK'): p = finde(t); p and (sh('input tap %d %d' % p), time.sleep(3))
                if 'bonblick' in sh('dumpsys activity activities | grep -m3 -i "resumedActivity"'): break
                kamerafragen()
            pruefe('Foto kommt in der App an', warte('Kein Bon erkannt', 120) or warte('Bon prüfen', 5)); bild('nach-kamera'); tippe('Abbrechen', 5)

    sh('input keyevent 3'); start(); tippe('Einspielen')
    for _ in range(25):
        if nummer() == '2': break
        for t in ('Update', 'UPDATE', 'Install', 'INSTALL', 'OK'):
            p = finde(t)
            if p: sh('input tap %d %d' % p); break
        time.sleep(2)
    pruefe('Update durch Tippen', nummer() == '2')
    if API >= 31:
        # Android lässt stille Updates derselben App höchstens alle 30 Sekunden zu, deshalb die lange Pause
        adb('uninstall', P); adb('install', str(H / 'apk/1.apk')); sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
        start(); time.sleep(50); sh('input keyevent 3'); time.sleep(3); print(sh(f'cmd jobscheduler run -f {P} 7').strip())
        for _ in range(30):
            if nummer() == '2': break
            time.sleep(2)
        if nummer() != '2': print(adb('logcat', '-d', '-s', 'Bonblick:*', 'PackageInstaller:*', 'PackageInstallerSession:*', 'PackageManager:W')[-3000:])
        pruefe('Update ohne Nachfrage', nummer() == '2')
    # Die echte, unterschriebene App. Die Testgeräte übersetzen den Code für Handys erst ab Android 11.
    e = H / '../update/Bonblick.apk'
    if e.exists() and API >= 30:
        adb('uninstall', P); print(adb('install', str(e)).strip()); start(); pruefe('Echte App startet', warte('Dein Zettel ist leer', 60)); tippe('Bons')
        # Der Simulator mit Android 12 kann den Handy-Code der Texterkennung nicht übersetzen (ndk_translation, Arm64WriteToFpcr) und bricht ab.
        if API >= 33: waehle('rewe.jpg'); pruefe('Echte App liest den Bon', warte('Die Summe passt', 90)); bild('echt')
abst = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in abst)
if P in abst: print(abst[-5000:])
print('Fehler:', fehler); sys.exit(1 if fehler else 0)
