#!/usr/bin/env python3
"""Baut die Inhalte der Marktplatz-Seiten (WordPress-HTML-Blöcke) in diesen Ordner: python3 bauen.py"""
import pathlib
H = pathlib.Path(__file__).parent
MEDIA = 'https://oneberlinmedia.de/wp-content/uploads/2026/12/'
BILD = 'holdirgebraucht-vorschau.png'
APK = 'https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/main/gebraucht/update/HolDirGebraucht.apk'
# Symbole: Lucide (ISC-Lizenz)
I = eval((H / 'symbole.txt').read_text())
def svg(n): return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + I[n] + '</svg>'
KAT = [('car', 'auto-rad-motorrad', 'Auto, Rad &amp; Motorrad'), ('baby', 'baby-kind', 'Baby &amp; Kind'), ('smartphone', 'elektronik', 'Elektronik'),
       ('sofa', 'moebel-wohnen', 'Möbel &amp; Wohnen'), ('shirt', 'mode-accessoires', 'Mode &amp; Accessoires'), ('flower-2', 'haus-garten', 'Haus &amp; Garten'),
       ('book-open', 'musik-filme-buecher', 'Musik, Filme &amp; Bücher'), ('tent', 'freizeit-hobby', 'Freizeit &amp; Hobby'), ('dumbbell', 'sport', 'Sport'),
       ('paw-print', 'tierzubehoer', 'Tierzubehör'), ('briefcase-business', 'buero-gewerbe', 'Büro &amp; Gewerbe'), ('package', 'sonstiges', 'Sonstiges'), ('gift', 'zu-verschenken', 'Zu verschenken')]
html = lambda s: '<!-- wp:html -->\n' + s.strip() + '\n<!-- /wp:html -->'
code = lambda s: '<!-- wp:shortcode -->\n[' + s + ']\n<!-- /wp:shortcode -->'
tel = f'<div class="hdg-tel"><img src="{MEDIA}{BILD}" alt="Die App HolDirGebraucht auf dem Handy" width="390" height="850"></div>'
klein = lambda t, p: html(f'<div class="hdg"><div class="hdg-hero hdg-klein"><div class="hdg-w"><h1>{t}</h1><p>{p}</p></div></div></div>')

S = {}
S['markt'] = html(f'''<div class="hdg hdg-start"><div class="hdg-hero"><div class="hdg-w"><div><h1>Kaufen und verkaufen in deiner Nähe</h1><p>Gebrauchtes von privat und vom Händler. Anzeigen kosten nichts.</p>
<form class="hdg-find" action="/markt/" method="get" role="search"><input type="search" name="q" placeholder="Was suchst du?" aria-label="Was suchst du?" required><button class="hdg-btn dunkel" type="submit">Suchen</button></form>
<a class="hdg-btn" href="/markt/anzeige-aufgeben/">Anzeige aufgeben</a></div>{tel}</div></div>
<div class="hdg-s"><div class="hdg-w"><h2>Kategorien</h2><div class="hdg-kat">''' + ''.join(f'<a href="/markt/?kat={k}">{svg(i)}{t}</a>' for i, k, t in KAT) + '''</div></div></div>
<div class="hdg-w"><h2>Neue Anzeigen</h2></div></div>''') + code('obm_markt') + html(f'''<div class="hdg hdg-start"><div class="hdg-app-band hdg-nur-web" id="app"><div class="hdg-w"><div class="t"><h2>HolDirGebraucht als App</h2><p>Suchen, fotografieren, einstellen: alles direkt auf deinem Android-Handy.</p><ul><li>Anzeigen aus deiner Nähe durchsuchen</li><li>Fotos mit der Kamera aufnehmen und einstellen</li><li>Automatische Updates, ab Android 12 ohne Nachfragen</li></ul><a class="hdg-btn rot" href="{APK}" rel="nofollow">App herunterladen</a><small>Kostenlos · ab Android 8 · auch bei <a href="/app-store/#holdirgebraucht">HolDirApps</a></small></div>{tel}</div></div>
<div class="hdg-s"><div class="hdg-w"><h2>So verkaufst du</h2><div class="hdg-3"><div><h3>Konto anlegen</h3><p>Eine E-Mail-Adresse genügt. Sie bleibt für andere unsichtbar.</p></div><div><h3>Anzeige einstellen</h3><p>Fotos, Titel, Preis und Beschreibung eintragen. Wir prüfen sie kurz.</p></div><div><h3>Anfragen bekommen</h3><p>Interessenten schreiben dir über ein Formular. Den Rest klärt ihr direkt.</p></div></div></div></div></div>''')

S['anzeige-aufgeben'] = klein('Anzeige aufgeben', 'Kostenlos und in wenigen Minuten. Nach einer kurzen Prüfung ist deine Anzeige 60 Tage online.') + code('obm_einstellen')
S['meine-anzeigen'] = klein('Meine Anzeigen', 'Hier änderst, verlängerst oder löschst du deine Anzeigen.') + code('obm_meine_anzeigen')

S['verkaufen'] = html('''<div class="hdg"><div class="hdg-hero hdg-klein"><div class="hdg-w"><h1>Verkaufen, was du nicht mehr brauchst</h1><p>Kostenlos einstellen und Käufer aus deiner Nähe oder aus ganz Deutschland finden.</p><a class="hdg-btn" style="margin-top:22px" href="/markt/anzeige-aufgeben/">Anzeige aufgeben</a></div></div>
<div class="hdg-s"><div class="hdg-w"><h2>So einfach geht es</h2><div class="hdg-3"><div><h3>1. Konto anlegen</h3><p>Kostenlos registrieren, damit hinter jeder Anzeige ein echter Mensch steht.</p></div><div><h3>2. Anzeige erstellen</h3><p>Fotos, Titel, Preis und Beschreibung eintragen. Das dauert nur wenige Minuten.</p></div><div><h3>3. Kurz prüfen lassen</h3><p>Wir sehen jede neue Anzeige durch, bevor sie online geht. Du bekommst eine E-Mail.</p></div><div><h3>4. Anfragen erhalten</h3><p>Interessenten schreiben dir über ein Formular. Deine E-Mail-Adresse bleibt geschützt.</p></div></div></div></div>
<div class="hdg-w"><h2>Preise</h2><div class="hdg-3"><div class="hdg-preis"><h3>Standard</h3><b>0 €</b><p>60 Tage online, bis zu 8 Fotos, jederzeit verlängerbar.</p></div><div class="hdg-preis top"><h3>Top 7 Tage</h3><b>4,99 €</b><p>Ganz oben in der Liste mit TOP-Markierung.</p></div><div class="hdg-preis top"><h3>Top 30 Tage</h3><b>12,99 €</b><p>Der Dauerplatz an der Spitze für den schnellen Verkauf.</p></div></div></div>
<div class="hdg-s"><div class="hdg-w"><div class="hdg-text"><h2>Gut zu wissen</h2><ul><li>Gewerbliche Anbieter sind willkommen und werden als solche gekennzeichnet.</li><li>Der Verkauf läuft direkt zwischen dir und dem Käufer, wir wickeln keine Zahlungen ab.</li><li>Lies vorher die <a href="/markt/regeln/">Regeln &amp; Sicherheitstipps</a>.</li></ul></div></div></div></div>''')

R = [('Was erlaubt ist', ['Gebrauchte und neue Waren, die dir gehören und die du verkaufen darfst.', 'Ehrliche Beschreibungen und eigene Fotos.', 'Privatpersonen und gewerbliche Anbieter. Gewerbliche Anbieter müssen sich als solche kennzeichnen und ihre Anschrift angeben.']),
     ('Was nicht erlaubt ist', ['Lebende Tiere, Waffen, Drogen, Medikamente, Tabakwaren und gefälschte Ware.', 'Gestohlene Ware, Raubkopien und alles, was gegen Gesetze oder Rechte Dritter verstößt.', 'Irreführende Angaben, fremde Fotos, Spam und Dienstleistungen, die nicht zum Markt passen.', 'Anzeigen, die zu Zahlungen außerhalb üblicher Wege oder zu fremden Webseiten locken.']),
     ('So läuft eine Anzeige', ['Das Einstellen ist kostenlos. Jede neue Anzeige wird vor der Veröffentlichung kurz geprüft.', 'Eine Anzeige läuft 60 Tage. Du kannst sie verlängern, als verkauft markieren oder löschen.', 'Mit einer Top-Anzeige steht deine Anzeige für 7 oder 30 Tage ganz oben und ist hervorgehoben.', 'Auffällige Anzeigen kannst du melden. Bei mehreren Meldungen wird eine Anzeige automatisch ausgeblendet und geprüft.']),
     ('Sicherheitstipps', ['Sei misstrauisch bei Angeboten, die zu gut klingen, um wahr zu sein.', 'Treffe dich zur Übergabe an einem öffentlichen Ort und nimm bei größeren Werten eine Begleitung mit.', 'Prüfe die Ware vor der Bezahlung. Bei Barzahlung vor Ort ist das der sicherste Weg.', 'Gib keine Bankdaten, Passwörter oder Codes weiter. Wir fragen dich nie danach.', 'Sei vorsichtig bei Vorkasse an Unbekannte und bei Zahlungslinks von Dritten.'])]
S['regeln'] = html('<div class="hdg"><div class="hdg-hero hdg-klein"><div class="hdg-w"><h1>Regeln &amp; Sicherheitstipps</h1><p>Damit HolDirGebraucht für alle fair und sicher bleibt.</p></div></div>\n<div class="hdg-s"><div class="hdg-w"><div class="hdg-text">'
    + '\n'.join(f'<h2>{t}</h2><ul>' + ''.join(f'<li>{x}</li>' for x in l) + '</ul>' for t, l in R)
    + '\n<h2>Wichtig zu wissen</h2><p>HolDirGebraucht stellt nur die Plattform bereit. Verträge kommen ausschließlich zwischen Käufer und Verkäufer zustande, wir sind nicht Vertragspartei und wickeln keine Zahlungen ab. Für Inhalte der Anzeigen sind die Anbieter verantwortlich. Rechtswidrige Inhalte kannst du über die Funktion „Anzeige melden“ oder über das Impressum an uns melden.</p>\n<p style="margin-top:28px"><a class="hdg-btn rot" href="/markt/anzeige-aufgeben/">Anzeige aufgeben</a></p></div></div></div></div>')
for n, s in S.items(): (H / (n + '.html')).write_text(s + '\n')
print(len(S), 'Seiten')
