#!/usr/bin/env python3
"""Baut preise.json: Internetpreise deutscher Läden für Bonblick.

Quelle: Open Prices von Open Food Facts (https://prices.openfoodfacts.org), Lizenz ODbL 1.0.
Freiwillige fotografieren dort Preisschilder und Bons. Diese Datei steht deshalb unter derselben Lizenz.
Pro Produkt und Laden bleibt der neueste Preis des letzten Jahres. Läuft täglich über .github/workflows/bonblick-preise.yml.
"""
import datetime, json, pathlib, re, sys, time, urllib.request
H = pathlib.Path(__file__).parent
SEIT = (datetime.date.today() - datetime.timedelta(days=365)).isoformat()
API = 'https://prices.openfoodfacts.org/api/v1/prices?currency=EUR&location__osm_address_country_code=DE&date__gte=%s&order_by=-date&size=100&page=%d'
LAEDEN = [('rewe', 'REWE'), ('nahkauf', 'nahkauf'), ('marktkauf', 'Marktkauf'), ('edeka|e center|e neukauf', 'EDEKA'), ('lidl', 'Lidl'), ('aldi', 'ALDI'), ('penny', 'PENNY'), ('kaufland', 'Kaufland'),
          ('netto', 'Netto'), ('norma', 'NORMA'), (r'dm\b', 'dm'), ('rossmann', 'ROSSMANN'), ('tegut', 'tegut'), ('globus', 'GLOBUS'), ('hit', 'HIT'), ('m[üu]ller', 'Müller'), ('alnatura', 'Alnatura'),
          ('denn', 'denns BioMarkt'), ('famila', 'famila'), ('getränke hoffmann', 'Getränke Hoffmann'), ('budni', 'BUDNI'), ('bio company', 'BIO COMPANY')]

def hole(seite):
    for versuch in range(4):
        try:
            r = urllib.request.Request(API % (SEIT, seite), headers={'User-Agent': 'Bonblick-Preise/1.0'})
            return json.load(urllib.request.urlopen(r, timeout=60))
        except Exception as e:
            if versuch == 3: raise
            print('Neuer Versuch:', e, file=sys.stderr); time.sleep(5 * (versuch + 1))

def laden(o):
    n = ((o or {}).get('osm_brand') or (o or {}).get('osm_name') or '').strip().lower()
    return next((name for muster, name in LAEDEN if re.match(muster, n)), None)

def name(p):
    n = re.sub(r'\s+', ' ', p.get('product_name') or '').strip(' -–,')
    marke = (p.get('brands') or '').split(',')[0].strip()
    if marke and marke.lower() not in n.lower(): n = marke + ' ' + n
    return n[:70]

def baue(alle):
    waren = {}
    for x in alle:  # neueste zuerst
        p = x.get('product') or {}
        l = laden(x.get('location'))
        if x.get('duplicate_of') or x['type'] != 'PRODUCT' or not l or not p.get('product_name') or not x.get('price') or x.get('price_per') == 'KILOGRAM': continue
        # Ein Angebot ist kein üblicher Preis: Steht der Normalpreis dabei, zählt er
        preis = x.get('price_without_discount') if x.get('price_is_discounted') else x['price']
        if not preis: continue
        cent = round(float(preis) * 100)
        if not 5 <= cent <= 20000: continue
        w = waren.setdefault(p['code'], dict(n=name(p), m=(p.get('product_quantity') and '%g %s' % (float(p['product_quantity']), p.get('product_quantity_unit') or 'g')) or '', p={}))
        w['p'].setdefault(l, [cent, x['date']])
    return dict(stand=datetime.date.today().isoformat(), quelle='Open Prices, Open Food Facts, ODbL 1.0',
                waren=[[w['n'], w['m'], [[l, c, d] for l, (c, d) in sorted(w['p'].items())]] for w in sorted(waren.values(), key=lambda w: w['n'].lower())])

if __name__ == '__main__':
    if len(sys.argv) > 1: alle = json.load(open(sys.argv[1]))
    else:
        erste = hole(1); alle = erste['items']
        for s in range(2, erste['pages'] + 1): alle += hole(s)['items']
    d = baue(alle)
    # Bei einer Störung der Quelle lieber die alte Datei behalten
    if len(d['waren']) < 2000: sys.exit('Zu wenige Preise: %d' % len(d['waren']))
    (H / 'preise.json').write_text(json.dumps(d, ensure_ascii=False, separators=(',', ':')).replace(']]],', ']]],\n') + '\n', encoding='utf-8')
    print(len(d['waren']), 'Waren,', sum(len(w[2]) for w in d['waren']), 'Preise,', sum(len(w[2]) > 1 for w in d['waren']), 'in mehreren Läden')
