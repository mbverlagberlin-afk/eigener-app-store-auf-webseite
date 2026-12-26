#!/usr/bin/env python3
"""Baut die Inhalte der HolDirImmo-Seiten (WordPress-HTML-Blöcke) in diesen Ordner: python3 bauen.py"""
import pathlib
H = pathlib.Path(__file__).parent
MEDIA = 'https://oneberlinmedia.de/wp-content/uploads/2026/12/'
APK = 'https://raw.githubusercontent.com/mbverlagberlin-afk/eigener-app-store-auf-webseite/main/immo/update/HolDirImmo.apk'
# Symbole: Lucide (ISC-Lizenz)
I = eval((H / 'symbole.txt').read_text())
def svg(n): return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + I[n] + '</svg>'
ART = [('building-2', 'wohnung', 'Wohnung'), ('house', 'haus', 'Haus'), ('bed-single', 'zimmer', 'Zimmer &amp; WG'), ('trees', 'grundstueck', 'Grundstück'),
       ('store', 'gewerbe', 'Gewerbe, Büro &amp; Laden'), ('car', 'garage', 'Garage &amp; Stellplatz'), ('shapes', 'sonstiges', 'Sonstiges')]
html = lambda s: '<!-- wp:html -->\n' + s.strip() + '\n<!-- /wp:html -->'
code = lambda s: '<!-- wp:shortcode -->\n[' + s + ']\n<!-- /wp:shortcode -->'
tel = f'<div class="hdi-tel"><img src="{MEDIA}holdirimmo-vorschau.png" alt="Die App HolDirImmo auf dem Handy" width="390" height="850"></div>'
klein = lambda t, p, mehr='': html(f'<div class="hdi"><div class="hdi-hero hdi-klein"><div class="hdi-w"><h1>{t}</h1><p>{p}</p>{mehr}</div></div></div>')
NEU = '/immobilien/objekt-einstellen/'
HINWEIS = 'HolDirImmo vermittelt keine Immobilien und ist an Verträgen zwischen Anbietern und Interessenten nicht beteiligt. Die Angaben zu den Objekten stammen von den Anbietern. Kostenpflichtige Tarife bezahlst du an OneBerlinMedia für die Anzeige, nicht für eine Vermittlung.'

S = {}
S['immobilien'] = html(f'''<div class="hdi hdi-start"><div class="hdi-hero"><div class="hdi-w"><div><h1>Finde dein neues Zuhause</h1><p>Wohnungen, Häuser, Grundstücke und Gewerbe zum Kaufen oder Mieten.</p>
<form class="hdi-find" action="/immobilien/" method="get" role="search"><input type="search" name="ort" placeholder="PLZ oder Ort" aria-label="PLZ oder Ort" required><button class="hdi-btn dunkel" type="submit">Suchen</button></form>
<a class="hdi-btn" href="{NEU}">Objekt einstellen</a></div>{tel}</div></div>
<div class="hdi-s"><div class="hdi-w"><h2>Was suchst du?</h2><div class="hdi-kat"><a href="/immobilien/?angebot=miete">{svg('key-round')}Alles zur Miete</a><a href="/immobilien/?angebot=verkauf">{svg('handshake')}Alles zum Kauf</a>''' + ''.join(f'<a href="/immobilien/?art={k}">{svg(i)}{t}</a>' for i, k, t in ART) + '''</div></div></div>
<div class="hdi-w"><h2>Neue Objekte</h2></div></div>''') + code('obi_objekte') + html(f'''<div class="hdi hdi-start"><div class="hdi-app-band hdi-nur-web" id="app"><div class="hdi-w"><div class="t"><h2>HolDirImmo als App</h2><p>Suchen, fotografieren, einstellen: alles direkt auf deinem Android-Handy.</p><ul><li>Objekte nach Ort, Preis und Größe suchen</li><li>Fotos mit der Kamera aufnehmen und einstellen</li><li>Automatische Updates, ab Android 12 ohne Nachfragen</li></ul><a class="hdi-btn rot" href="{APK}" rel="nofollow">App herunterladen</a><small>Kostenlos · ab Android 8 · auch bei <a href="/app-store/#holdirimmo">HolDirApps</a></small></div>{tel}</div></div>
<div class="hdi-s" id="wie"><div class="hdi-w"><h2>So stellst du dein Objekt ein</h2><div class="hdi-3"><div><h3>Konto anlegen</h3><p>Eine E-Mail-Adresse genügt. Sie bleibt für andere unsichtbar.</p></div><div><h3>Objekt eintragen</h3><p>Fotos, Beschreibung und Angaben zum Energieausweis. Die Basis-Anzeige ist kostenlos.</p></div><div><h3>Anfragen bekommen</h3><p>Wir prüfen dein Objekt kurz. Danach schreiben dir Interessenten über ein Formular.</p></div></div>
<p style="margin-top:24px"><a class="hdi-btn dunkel" href="/immobilien/tarife/">Tarife und Preise</a></p><p style="margin-top:28px;max-width:80ch;font-size:14px;color:#665855">{HINWEIS}</p></div></div></div>''')
S['objekte'] = klein('Kaufen und mieten', 'Wohnungen, Häuser, Grundstücke und Gewerbe. Jedes Objekt wird vor der Veröffentlichung kurz geprüft.') + code('obi_objekte')
S['objekt-einstellen'] = klein('Objekt einstellen', 'Verkaufen oder vermieten, die Basis-Anzeige ist kostenlos. Mehr Reichweite gibt es mit <a style="color:#fff" href="/immobilien/tarife/">Plus, Premium oder einem Makler-Paket</a>.') + code('obi_einstellen')
S['meine-objekte'] = klein('Meine Objekte', 'Hier änderst, verlängerst oder löschst du deine Objekte.', f'<a class="hdi-btn" style="margin-top:22px" href="{NEU}">Neues Objekt einstellen</a>') + code('obi_meine_objekte')
S['tarife'] = klein('Verkaufen oder vermieten', 'Kostenlos starten. Mit Plus, Premium oder einem Makler-Paket wird dein Objekt sichtbarer.', f'<a class="hdi-btn" style="margin-top:22px" href="{NEU}">Objekt einstellen</a>') + code('obi_tarife') + html(f'<div class="hdi"><div class="hdi-w" style="padding-bottom:48px"><p style="max-width:80ch;font-size:14px;color:#665855">{HINWEIS}</p></div></div>')
for n, s in S.items(): (H / (n + '.html')).write_text(s + '\n')
print(len(S), 'Seiten')
