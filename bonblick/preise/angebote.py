#!/usr/bin/env python3
"""Baut angebote.json: die Wochenangebote der Läden für Bonblick.

Gelesen werden nur Ware, Menge, Preis und Gültigkeit von den öffentlichen Angebotsseiten, keine Bilder und keine Werbetexte.
Jeder Laden wird einmal am Tag mit einem einzigen Abruf besucht, und nur wenn seine robots.txt die Seite erlaubt.
Es zählen nur Lebensmittel und Drogerie (Angebote mit Gewicht, Inhalt oder Stückzahl). Fällt ein Laden aus, fehlt nur er.
"""
import datetime, html, json, pathlib, re, sys, urllib.request, urllib.robotparser
H = pathlib.Path(__file__).parent
WER = 'Bonblick-Preise/1.1'
HEUTE = datetime.date.today().isoformat()

def hole(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': WER}), timeout=60).read().decode('utf-8', 'replace')

def erlaubt(url):
    r = urllib.robotparser.RobotFileParser()
    r.parse(hole('/'.join(url.split('/')[:3]) + '/robots.txt').splitlines())
    return r.can_fetch(WER, url)

def finde(x, ist):
    """Alle passenden Objekte in verschachteltem JSON, auch wenn JSON als Text darin steckt."""
    if isinstance(x, str) and x[:1] in ('{', '['):
        try: x = json.loads(x)
        except ValueError: return
    if isinstance(x, dict):
        if ist(x): yield x
        for v in x.values(): yield from finde(v, ist)
    elif isinstance(x, list):
        for v in x: yield from finde(v, ist)

def penny(t):
    for s in re.findall(r'<script[^>]*ld\+json[^>]*>(.*?)</script>', t, re.S):
        for p in finde(json.loads(s), lambda x: x.get('@type') == 'Product' and x.get('offers')):
            o = p['offers']
            yield p['name'], re.sub(r'\(.*', '', p.get('description') or ''), o['price'], o['validFrom'], o['validThrough'], 'app' in (o.get('description') or '').lower()

def aldi(t):
    d = json.loads(re.search(r'<script id="__NEXT_DATA__"[^>]*>(.*?)</script>', t, re.S)[1])
    for p in finde(d, lambda x: 'currentPrice' in x and x.get('promotionPrices')):
        for a in p['promotionPrices']:
            yield ((p.get('brandName') or '') + ' ' + p['name']), p.get('salesUnit'), a['priceValue'], a['validFromLocalDate'], a['validUntilLocalDate'], False

def kaufland(t):
    i = t.index('{"component":"OfferTemplate"')
    for o in finde(json.JSONDecoder().raw_decode(t[i:])[0], lambda x: 'offerId' in x and x.get('price')):
        yield ((o.get('title') or '') + ' ' + (o.get('subtitle') or '')), o.get('unit'), o['price'], o.get('salesFrom') or o['dateFrom'], o.get('salesTo') or o['dateTo'], False

LAEDEN = [('PENNY', 'https://www.penny.de/angebote', penny), ('ALDI Nord', 'https://www.aldi-nord.de/angebote.html', aldi), ('Kaufland', 'https://filiale.kaufland.de/angebote/uebersicht.html', kaufland)]

def sauber(s): return re.sub(r'\s+', ' ', re.sub(r'[®™*]', '', html.unescape(html.unescape(s or '')))).strip(' -–,')

def menge(s): return re.sub(r'^(je|pro)\b\s*', '', sauber(s).replace('1 I', '1 l'), flags=re.I)

def angebote(laden, roh):
    fertig = {}
    for n, m, preis, von, bis, app in roh:
        n, m = sauber(n)[:70], menge(m)[:40]
        cent = round(float(preis) * 100)
        # Kleidung, Werkzeug und Feuerwerk haben weder Gewicht noch Inhalt
        if app or not n or not 5 <= cent <= 20000 or bis < HEUTE or not re.search(r'\d\s*-?\s*(g|kg|ml|cl|l|liter)\b|\d+er\b|\bkg\b|\d\s*(st|stück|rollen|blatt|wl)\b', m, re.I): continue
        fertig.setdefault((n.lower(), m, von), [n, m, laden, cent, von, bis])
    return list(fertig.values())

if __name__ == '__main__':
    alle = []
    for laden, url, lies in LAEDEN:
        try:
            if not erlaubt(url): print(laden, 'erlaubt das Abrufen nicht mehr', file=sys.stderr); continue
            a = angebote(laden, lies(hole(url))); alle += a
            print(laden, len(a))
        except Exception as e: print('::warning::%s nicht gelesen: %r' % (laden, e))
    if not alle: sys.exit('Keine Angebote')
    alle.sort(key=lambda a: (a[2], a[4], a[0].lower()))
    (H / 'angebote.json').write_text(json.dumps(dict(stand=HEUTE, angebote=alle), ensure_ascii=False, separators=(',', ':')).replace('],[', '],\n[') + '\n', encoding='utf-8')
