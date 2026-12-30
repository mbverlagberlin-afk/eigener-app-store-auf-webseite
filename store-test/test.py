#!/usr/bin/env python3
"""Prüft OneBerlinApps auf einem Android-Gerät: Reiter, Wischen, Suche, App-Seite, App holen, Bestellen und das eigene Update."""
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
    if 'Chrome' in texte() and 'Photos' in texte():  # Startbildschirm des Testgeräts statt unserer App
        print('     App war nicht mehr vorn:', [z for z in adb('logcat', '-d', '-b', 'events').splitlines() if P in z][-12:], flush=True); start(); time.sleep(3)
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

apk = H / 'apk'
for d in ('katalog', 'img'): shutil.copytree(W / d, apk / d, dirs_exist_ok=True)
(apk / 'oneberlinapps').mkdir(exist_ok=True)
stand = lambda v, d: (apk / 'oneberlinapps/version.json').write_text(json.dumps(dict(version=v, apk='../' + d, sha256=hashlib.sha256((apk / d).read_bytes()).hexdigest())))
stand('1.0.1', '1.apk')
anfragen, tests = [], []
(apk / 'appvorkoster').mkdir(exist_ok=True)
(apk / 'appvorkoster/apps').write_text(json.dumps(dict(einwilligung='Ich bin einverstanden.', apps=[dict(id='zechkumpel', name='Zechkumpel', text='Dein Bierdeckel'), dict(id='zaehlerheld', name='Zählerheld', text='Energie')])))
class Server(http.server.SimpleHTTPRequestHandler):
    def do_POST(self):
        if 'appvorkoster' in self.path:  # die erste Anmeldung lehnt der Server mit Begründung ab
            tests.append(json.loads(self.rfile.read(int(self.headers['Content-Length'])))); gut = len(tests) > 1
            self.send_response(200 if gut else 400); self.end_headers(); self.wfile.write(json.dumps(dict(ok=gut, text='Fast geschafft!' if gut else 'Zu viele Versuche.')).encode()); return
        # die erste Anfrage scheitert, die zweite klappt
        anfragen.append(json.loads(self.rfile.read(int(self.headers['Content-Length'])))); gut = len(anfragen) > 1
        self.send_response(200 if gut else 500); self.end_headers(); self.wfile.write(b'{"ok":true}' if gut else b'kaputt')
srv = http.server.ThreadingHTTPServer(('', 8000), functools.partial(Server, directory=str(apk)))
threading.Thread(target=srv.serve_forever, daemon=True).start()
sh('input keyevent 82'); adb('logcat', '-c'); print(adb('install', str(apk / '1.apk')).strip())
if API >= 33: sh(f'pm grant {P} android.permission.POST_NOTIFICATIONS')
start()
pruefe('Startseite mit Reitern', warte('Bestenliste') and all(x in texte() for x in ('Für dich', 'Kategorien', 'Neu', 'Meine Apps', 'Updates', 'Info')))
time.sleep(8); bild('1-start')
vor = texte(); sh('input swipe 950 700 150 700 300'); time.sleep(2); pruefe('Große Karten lassen sich wischen', texte() != vor)
pruefe('Für dich empfohlen', rolle_zu('Für dich empfohlen')); bild('2-mitte')
pruefe('Werbung oder Reihe Geld', rolle_zu('Geld und Haushalt')); time.sleep(4); bild('3-geld')
pruefe('Reihe Hören', rolle_zu('Hören, lesen, schauen')); time.sleep(3); bild('4-hoeren')
pruefe('Bestellen auf der Startseite', rolle_zu('App bestellen')); bild('5-bestellen')
tippe('App bestellen'); pruefe('Seite zum Bestellen', warte('So läuft es')); bild('6-bestellseite')
pruefe('Kosten sichtbar', any('preis' in x or '€' in x for x in texte()))
pruefe('Wartungsservice', rolle_zu('Wartungsservice'))
def fuelle(titel, text):
    """Tippt in das Eingabefeld unter der Beschriftung."""
    if not rolle_zu(titel): sh('input swipe 540 700 540 1500 300'); time.sleep(1)
    k = knoten(); i = next((i for i, n in enumerate(k) if n['text'] == titel), None)
    n = next((n for n in k[i:] if n['class'].endswith('EditText')), None) if i is not None else None
    if not n: return False
    a, b, c, d = map(int, re.findall(r'\d+', n['bounds'])); sh('input tap %d %d' % ((a + c) // 2, (b + d) // 2)); time.sleep(1.5)
    sh('input text ' + text); time.sleep(1); sh('input keyevent 111'); time.sleep(1); return True
rolle_zu('Anfrage senden'); tippe('Anfrage senden'); pruefe('Leere Anfrage geht nicht raus', warte('Bitte trag deinen Namen ein.', 10) and not anfragen); bild('7-formular')
sh('input keyevent 111'); time.sleep(1); start('--es ziel bestellen') if not finde('Anfrage senden') else None
for _ in range(3): sh('input swipe 540 700 540 1500 300')
time.sleep(1)
pruefe('Felder ausfüllen', all([fuelle('Dein Name', 'Eva%sTest'), fuelle('Deine E-Mail-Adresse', 'eva@example.org'), fuelle('Was soll die App können?', '12345')])); bild('7b-ausgefuellt')
pruefe('Paket wählen', rolle_zu('Standard') and tippe('Standard', 5)); rolle_zu('Anfrage senden'); bild('7c-paket'); tippe('Anfrage senden')
pruefe('Fehler wird gezeigt', warte('direkt schreiben', 15)); bild('7d-fehler'); rolle_zu('Anfrage senden'); tippe('Anfrage senden')
pruefe('Bestätigung', warte('Danke, deine Anfrage ist angekommen', 15)); bild('7e-danke'); tippe('Fertig'); a = anfragen[-1] if anfragen else {}; print(a)
pruefe('Anfrage vollständig', len(anfragen) == 2 and (a['art'], a['kunde'], a['email'], a['idee'], a['paket'], a['wartung']) == ('app', 'Eva Test', 'eva@example.org', '12345', 'Standard', False))
zurueck(); zurueck() if finde('Anfrage senden') else None
# App-Test
start(); time.sleep(1); pruefe('App-Test auf der Startseite', rolle_zu('Zum App-Test')); bild('7f-testkarte'); tippe('Zum App-Test')
pruefe('Seite App-Test', warte('So läuft der Test ab', 15)); bild('7g-apptest')
rolle_zu('Als Tester anmelden', 5); pruefe('Test-Anmeldung lädt', bool(finde('Als Tester anmelden'))); tippe('Als Tester anmelden'); pruefe('Ohne App geht nichts raus', warte('Bitte wähle mindestens eine App aus.', 10) and not tests)
for _ in range(3): sh('input swipe 540 700 540 1500 300')
time.sleep(1); pruefe('App ankreuzen', rolle_zu('Zechkumpel\nDein Bierdeckel') and tippe('Zechkumpel\nDein Bierdeckel', 5))
pruefe('E-Mail eintragen', fuelle('E-Mail deines Google-Kontos', 'eva@example.org')); pruefe('Einwilligen', rolle_zu('Ich bin einverstanden.') and tippe('Ich bin einverstanden.', 5)); bild('7h-formular'); pruefe('Hinweis verschwindet nach dem Ankreuzen', 'Bitte wähle mindestens eine App aus.' not in texte())
rolle_zu('Als Tester anmelden', 3); tippe('Als Tester anmelden'); pruefe('Begründung der Webseite sichtbar', warte('Zu viele Versuche.', 15)); rolle_zu('Als Tester anmelden', 3); tippe('Als Tester anmelden')
pruefe('Test-Anmeldung angekommen', warte('Fast geschafft!', 15)); bild('7i-danke'); tippe('Fertig'); print(tests[-1:])
pruefe('Test-Anmeldung vollständig', len(tests) == 2 and (tests[1]['email'], tests[1]['apps'], tests[1]['einwilligung']) == ('eva@example.org', ['zechkumpel'], True)); zurueck()
start(); tippe('Apps', letzte=True); time.sleep(1)
tippe('Bestenliste'); pruefe('Bestenliste führt OneBerlinMusic', warte('OneBerlinMusic', 10)); time.sleep(2); bild('8-bestenliste')
tippe('Kategorien'); pruefe('Kategorien', warte('Finanzen', 10)); time.sleep(2); bild('9-kategorien')
tippe('Finanzen'); pruefe('Kategorie öffnet sich', warte('Schuldenblick', 10)); zurueck()
tippe('Für dich'); tippe('Apps suchen'); sh('input text radio'); time.sleep(3); pruefe('Suche findet OneBerlinMusic', 'OneBerlinMusic' in texte()); bild('10-suche')
zurueck(); tippe('OneBerlinMusic'); pruefe('App-Seite', warte('App holen', 20)); time.sleep(4); bild('11-appseite')
pruefe('Ähnliche Apps', rolle_zu('Ähnliche Apps')); bild('12-aehnlich')
sh(f'appops set {P} REQUEST_INSTALL_PACKAGES allow')
# Zechkumpel & Co. haben nur ARM-Teile und laufen auf dem x86-Testgerät mit Android 10 nicht, OneBerlinNews läuft überall
start('--es ziel holdirnews'); time.sleep(2); tippe('OneBerlinNews: App holen')
for _ in range(40):
    if 'de.onemultimedia.holdirnews' in sh('pm list packages'): break
    for k in ('Install', 'INSTALL', 'Installieren'):
        p = finde(k)
        if p: sh('input tap %d %d' % p); break
    time.sleep(2)
pruefe('App aus dem Store installiert', 'de.onemultimedia.holdirnews' in sh('pm list packages'))
pruefe('Knopf wechselt auf Öffnen', warte('Öffnen', 20))
zurueck(); tippe('Meine Apps'); pruefe('Meine Apps zeigt OneBerlinNews', warte('OneBerlinNews', 10)); bild('13-meine')
tippe('Info', letzte=True); pruefe('Info mit Datenschutz', warte('Über OneBerlinApps', 10)); bild('14-info')
# eigenes Update
stand('9.9.9', '2.apk')
tippe('Updates', letzte=True); tippe('Nach Updates suchen'); pruefe('Eigenes Update gefunden', warte('9.9.9', 30)); bild('15-updates')
pruefe('Vorher Version 1', nummer() == '1')
if API >= 31:
    sh('input keyevent 3')
else:
    tippe('OneBerlinApps: Update')
for _ in range(45):
    if nummer() == '2': break
    if API < 31:
        for k in ('Install', 'INSTALL', 'Update', 'UPDATE'):
            p = finde(k)
            if p: sh('input tap %d %d' % p); break
    time.sleep(2)
pruefe('Update hat sich eingespielt', nummer() == '2')
time.sleep(3); start(); pruefe('Startet nach dem Update', warte('Für dich', 30))
sh('cmd uimode night yes'); time.sleep(3); start(); time.sleep(5); bild('16-dunkel')
a = adb('logcat', '-d', '-b', 'crash'); pruefe('Kein Absturz', P not in a); print(a[-3000:] if P in a else '')
print('Fehler:', fehler) if fehler else print('Alles bestanden'); sys.exit(bool(fehler))
