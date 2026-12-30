#!/usr/bin/env python3
"""Baut katalog/apps.json für die Android-App aus den Texten der Webseite (wordpress/*.html).

Neue App aufnehmen: zuerst in wordpress/1-start.html und 2-details.html eintragen,
dann unten in APPS ergänzen, dieses Skript starten und apps.json hochladen.
Die App prüft Paketname und Signatur jeder Datei, bevor sie etwas installiert.
"""
import html, json, os, re
W = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
SEITE = 'https://oneberlinmedia.de'
ONE = 'b618dacfb43b64c9699ca3724b7385932ecd2ec903ff13000c4a5a0735dea222'
RAW = 'https://raw.githubusercontent.com/mbverlagberlin-afk/'
# paket: Paketname, sig: SHA-256 des Signatur-Zertifikats (apksigner verify --print-certs), sdk: kleinste Android-Stufe
# quelle: github = Repo mit Releases und Dateiname, json = Adresse einer Versionsdatei
APPS = {
    'klangblick': dict(paket='de.onemultimedia.onestream', sig=ONE, sdk=26, repo='onestream-app1', datei='OneBerlinMusic.apk'),
    'schuldenblick': dict(paket='de.onemultimedia.schulden', sig='a0d383cbcdbe4b8c62998e1c2bb887e5410037818d0c081aabd814a71f254d9c', sdk=26,
                          json='https://mbverlagberlin-afk.github.io/schulden-ueberblick/update/version.json'),
    'zaehlerheld': dict(paket='de.onemultimedia.oneenergie', sig='eb9cd4c81620dc38881c6f8528e2a7086e4938e22faa35df3a492c6d4412492d', sdk=26,
                        json=RAW + 'energieverbrauch-app-fur-smarten-zahler/updates/latest.json'),
    'zechkumpel': dict(paket='de.zechkumpel.app', sig='ecf4a161046c4c5dbe955722a0d884688e1769f5cabee94472339058673256e7', sdk=24,
                       json=RAW + 'zechkumpel/main/update/version.json'),
    'holdirnews': dict(paket='de.onemultimedia.holdirnews', sig='f5dd22d989276302067ac35795b68214a5892a411b0d21fb6b7c8b0566de8c7c', sdk=26,
                       json=RAW + 'eigener-app-store-auf-webseite/main/news/update/version.json'),
    'holdirmedien': dict(paket='de.onemultimedia.holdirmedien', sig='559d3d20a9a26d9281913be46bd31c6ac27c65a8d2cb54f82fad2a5a9eae44ec', sdk=26,
                         json=RAW + 'eigener-app-store-auf-webseite/main/medien/update/version.json'),
    'holdirshop': dict(paket='de.onemultimedia.holdirshop', sig='c7754bdca953ef9e5240353d15d2330f2e1b8a45c63f6ad257f1e578ce9df41d', sdk=26,
                       json=RAW + 'eigener-app-store-auf-webseite/main/shop/update/version.json'),
    'holdirtarif': dict(paket='de.onemultimedia.holdirtarif', sig='c7754bdca953ef9e5240353d15d2330f2e1b8a45c63f6ad257f1e578ce9df41d', sdk=26,
                       json=RAW + 'eigener-app-store-auf-webseite/main/tarif/update/version.json'),
    'rundumheldmobil': dict(paket='de.onemultimedia.rundumheldmobil', sig='c7754bdca953ef9e5240353d15d2330f2e1b8a45c63f6ad257f1e578ce9df41d', sdk=30,
                        json=RAW + 'eigener-app-store-auf-webseite/main/rundumheld-mobil/update/version.json'),
    'bonblick': dict(paket='de.onemultimedia.bonblick', sig='c7754bdca953ef9e5240353d15d2330f2e1b8a45c63f6ad257f1e578ce9df41d', sdk=28,
                     json=RAW + 'eigener-app-store-auf-webseite/main/bonblick/update/version.json'),
    'zappwerk': dict(paket='app.zappwerk.remote', sig='3a3a1f2a4f3cbb740a561a8da4d1cde3ba6694dbc67a55667ee2552db4cb5692', sdk=26,
                     json=RAW + 'universal-fernbedienung-fur-smart-tvs/main/update/version.json'),
    'holdirpartner': dict(paket='de.onemultimedia.holdirpartner', sig='559d3d20a9a26d9281913be46bd31c6ac27c65a8d2cb54f82fad2a5a9eae44ec', sdk=26,
                          json=RAW + 'eigener-app-store-auf-webseite/main/partner/update/version.json'),
}

# Preise auf der Seite „App bestellen“. Hier ändern, Skript starten, apps.json hochladen: gilt sofort in jeder installierten App.
BESTELLPREIS = """Klein: 1.490 €
Eine Aufgabe, zum Beispiel ein Rechner oder eine Liste, ohne Anmeldung

Standard: 3.900 €
Bis zu 5 Funktionen, mit Anmeldung und gespeicherten Daten

Groß: ab 9.900 €
Mit Bezahlung, für mehrere Geräte oder mit Anbindung an andere Dienste. Deinen festen Preis nennen wir dir vor dem Auftrag.

Die Hälfte zahlst du zum Start, den Rest, wenn die App fertig ist. Zwei Änderungsrunden sind enthalten, jeder weitere Wunsch kostet 90 € pro Stunde."""
WARTUNGSPREIS = '79 € im Monat für Aktualisierungen, Sicherung und kleine Korrekturen. Laufzeit 12 Monate, danach monatlich kündbar.'

def lies(n): return open(os.path.join(W, 'wordpress', n), encoding='utf-8').read()
def text(s): return html.unescape(re.sub(r'<[^>]+>', '', re.sub(r'<br\s*/?>', '\n', s))).strip()
def bild(u):
    n = 'img/' + os.path.basename(u).rsplit('.', 1)[0] + '.webp'
    # Die Store-App merkt sich Bilder unter ihrem Namen für immer. Ein neues Bild braucht deshalb einen neuen Dateinamen.
    n = n.replace('img/holdirnews-', 'img/oneberlinnews-').replace('img/klangblick-', 'img/oneberlinmusic-')
    assert os.path.exists(os.path.join(W, n)), n + ' fehlt'
    return n

start, details = lies('1-start.html'), lies('2-details.html')
kacheln = {}
for m in re.finditer(r'<a class="hd-t" href="#(\w+)"([^>]*)>(.*?)</a>', start, re.S):
    c = re.search(r'data-c="([^"]*)"', m[2]); s = re.search(r'data-s="([^"]*)"', m[2])
    kacheln[m[1]] = dict(name=text(re.search(r'<h3>(.*?)</h3>', m[3])[1]), kurz=text(re.search(r'<p>(.*?)</p>', m[3])[1]),
                         kategorie=html.unescape(c[1]) if c else '', suche=html.unescape(s[1]) if s else '',
                         symbol=bild(re.search(r'src="([^"]+)"', m[3])[1]))
apps, partner = [], []
for i, k in kacheln.items():
    if i not in APPS:
        partner.append(dict(id=i, name=k['name'], von=k['kurz'], symbol=k['symbol'], url=SEITE + '/app-store/#' + i)); continue
    q = APPS[i]
    d = re.search(r'<section class="hd-w hd-d" id="%s"(.*?)</section>' % i, details, re.S)[1]
    abschnitte = []
    for t, x in re.findall(r'<div><h3>(.*?)</h3>(.*?)</div>', d.split('class="hd-x">')[1], re.S):
        a = dict(titel=text(t), text='\n\n'.join(text(p) for p in re.findall(r'<p>(.*?)</p>', x, re.S)))
        l = re.search(r'href="([^"]+)"', x)
        if l: a['link'] = SEITE + l[1] if l[1].startswith('/') else l[1]
        abschnitte.append(a)
    v = re.search(r'data-f="Version">([^<]+)', d)[1]
    gr = re.search(r'data-f="Größe">([^<]+)', d)
    apps.append(dict(id=i, **k, paket=q['paket'], signatur=[q['sig']], minSdk=q['sdk'], version=v, groesse=gr[1] if gr else '',
                     bewertung=re.search(r'data-r="(\w+)"', d)[1],
                     bilder=[dict(datei=bild(b.split('|')[0]), text=text(b.split('|')[1])) for b in re.search(r'data-i="([^"]+)"', d)[1].split(';')],
                     abschnitte=abschnitte,
                     quelle=dict(github=q['repo'], datei=q['datei']) if 'repo' in q else dict(json=q['json'])))
assert len(apps) == len(APPS), 'Kachel auf der Webseite fehlt'
# Nur für den früheren Store HolDirApps: Er bietet hierüber seinen Nachfolger an. OneBerlinApps selbst blendet den Eintrag aus.
# Er steht hinten, weil HolDirApps die letzte App ganz oben groß zeigt.
stand = json.load(open(os.path.join(W, 'oneberlinapps', 'version.json'), encoding='utf-8'))
apps.append(dict(id='oneberlinapps', name='OneBerlinApps', kurz='Der neue App Store. Ersetzt HolDirApps.', kategorie='Werkzeuge',
                 suche='app store apps holdirapps neu nachfolger', symbol='img/oneberlinapps-symbol.webp', paket='de.onemultimedia.oneberlinapps',
                 signatur=['5892cdbdfcc0db877f83dcce59f32b1fe2151b86f7d1fd1b2320790bc82c7ade'], minSdk=26, version=stand['version'],
                 groesse=('%.1f MB' % (stand['size'] / 1e6)).replace('.', ','), bewertung='holdirapps',
                 bilder=[dict(datei='img/oneberlinapps-%d.webp' % (i + 1), text=t) for i, t in enumerate(['Startseite', 'Bestenliste', 'Kategorien', 'Eigene App bestellen'])],
                 abschnitte=[dict(titel='Über diese App', text='OneBerlinApps ist der neue App Store von OneBerlinMedia und ersetzt HolDirApps. Du findest darin alle unsere Apps und kannst auch eine eigene App bestellen.\n\nHol dir OneBerlinApps und öffne es. Danach kannst du HolDirApps entfernen. Deine Apps bleiben auf dem Handy.'),
                             dict(titel='Datenschutz', text='Es gibt kein Konto, und die App erstellt keine Statistik über dich. Mehr steht in der App unter Info und in der Datenschutzerklärung.', link=SEITE + '/datenschutzerklaerung/')],
                 quelle=dict(json=RAW + 'eigener-app-store-auf-webseite/main/oneberlinapps/version.json')))
#, 'Kachel auf der Webseite fehlt'
json.dump(dict(format=1, bestellpreis=BESTELLPREIS, wartungspreis=WARTUNGSPREIS, apps=apps, partner=partner), open(os.path.join(W, 'katalog', 'apps.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print(len(apps), 'Apps,', len(partner), 'Partner')
