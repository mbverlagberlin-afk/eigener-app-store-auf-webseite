"""Malt Kassenbons, wie sie auf einem Handyfoto aussehen: schief, gewellt, mit Schatten und Rauschen."""
import math, pathlib, random, sys
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont
F = next(p for p in ('/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf', '/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf') if pathlib.Path(p).exists())

REWE = ['*REWE', '*Musterstr. 12', '*10827 Berlin', '*UID Nr.: DE000000000', '|EUR', 'BIO VOLLMILCH 3,8%|2,58 B', '   2 Stk x    1,29', 'PFAND 0,25 EURO|0,50 A *', '   2 Stk x    0,25', 'BANANEN|1,23 B', '   0,616 kg x    1,99 EUR/kg',
        'DINKELBROT 500G|2,79 B', 'GOUDA JUNG SCHEIBEN|2,49 B', 'KAFFEE CREMA 1KG|11,99 B', 'SPUELMITTEL ZITRONE|0,95 A', 'Rabatt|-1,00 B', '-', 'SUMME            EUR|21,53', '=', 'Geg. Mastercard  EUR|21,53', '', 'Steuer  %    Netto  Steuer  Brutto', 'A= 19,0%      1,22    0,23    1,45',
        'B=  7,0%     18,77    1,31   20,08', 'Gesamtbetrag 19,99    1,54   21,53', '', '22.12.2026   18:22   Bon-Nr.:4711', 'Markt:0815   Kasse:3   Bed.:474747', '*Vielen Dank fuer Ihren Einkauf']
LIDL = ['*Lidl', '*Hauptstraße 5', '*10827 Berlin', '|EUR', 'Bio Vollmilch 3,8%   1,15 x 2|2,30 A', 'Eier Freiland 10er|2,99 A', 'Bananen|1,16 A', '   0,616 kg x 1,89   EUR/kg', 'Butter mild 250g|1,79 A', 'Preisvorteil|-0,30', 'Tomaten Rispe|1,98 A', 'Mineralwasser still|0,29 B', '-',
        'zu zahlen|10,21', 'Karte|10,21', '-', 'MWST%   MWST  +  Netto  =  Brutto', 'A  7 %   0,65    9,27     9,92', 'B 19 %   0,05    0,24     0,29', '4711 012345/03  27.12.26 09:12']
def aldi():
    r = random.Random(4); w = ['Haferdrink Barista', 'Spaghetti 500g', 'Passata', 'Olivenöl nativ extra', 'Reis Basmati', 'Kichererbsen', 'Joghurt natur', 'Quark mager', 'Paprika Mix', 'Zwiebeln 1kg', 'Kartoffeln fest', 'Möhren', 'Zahncreme', 'Toilettenpapier', 'Backpapier', 'Schokolade Nuss', 'Müsli Früchte', 'Honig flüssig', 'Senf mittelscharf', 'Tiefkühlpizza', 'Erbsen fein', 'Lachsfilet', 'Frischkäse', 'Salami', 'Vollkorntoast', 'Tofu geräuchert', 'Hummus', 'Orangensaft', 'Apfel Elstar', 'Gurke']
    p = [r.randint(39, 799) for _ in w]; g = lambda c: f'{c // 100},{c % 100:02d}'
    return ['*ALDI', '*Bahnhofstr. 1', '*12345 Berlin', '|EUR'] + [f'{n}|{g(c)} A' for n, c in zip(w, p)] + ['-', f'Summe|{g(sum(p))}', f'Kartenzahlung|{g(sum(p))}', '', 'Datum 19.12.26  Uhrzeit 17:44:10 Uhr'], w, sum(p)

def streifen(zeilen, gr=34, breit=860):
    f, dick = ImageFont.truetype(F, gr), ImageFont.truetype(F, gr * 2); h = int(gr * 1.42)
    m = Image.new('L', (breit, h * (len(zeilen) + 3) + gr), 250); d = ImageDraw.Draw(m); y = gr
    for i, z in enumerate(zeilen):
        if z in ('-', '='): d.text((30, y), z * int((breit - 60) / d.textlength('-', f)), 40, f)
        elif z.startswith('*'):
            s = dick if i == 0 else f; d.text(((breit - d.textlength(z[1:], s)) / 2, y), z[1:], 35, s); y += gr if i == 0 else 0
        else:
            a, _, b = z.partition('|'); d.text((30, y), a, 35, f); r = b.rstrip('AB *')
            d.text((breit - 90 - d.textlength(r, f), y), r, 35, f); d.text((breit - 80, y), b[len(r):].strip(), 35, f)
        y += h
    return m

def foto(m, grad=0.0, welle=0, hell=1.0, rauschen=10, samen=1):
    """Legt den Bon auf einen Tisch und fotografiert ihn."""
    r = random.Random(samen); b, h = m.size
    if welle:
        n = Image.new('L', (b, h + 2 * welle), 250)
        for x in range(0, b, 2): n.paste(m.crop((x, 0, x + 2, h)), (x, welle + int(welle * math.sin(x / b * math.pi))))
        m = n; h = m.size[1]
    B, H = int(b * 1.35), int(h * 1.12)
    tisch = Image.new('L', (B, H), 105); d = ImageDraw.Draw(tisch)
    for y in range(0, H, 7): d.line((0, y + r.randint(-3, 3), B, y + r.randint(-3, 3)), 90 + r.randint(0, 35), 4)
    maske = Image.new('L', m.size, 255).rotate(grad, expand=True, resample=Image.BICUBIC); m = m.rotate(grad, expand=True, fillcolor=0, resample=Image.BICUBIC)
    tisch.paste(m, ((B - m.size[0]) // 2, (H - m.size[1]) // 2), maske)
    schatten = Image.new('L', (32, 32)); schatten.putdata([int(150 + 105 * min(1, (x + y * .6) / 34)) for y in range(32) for x in range(32)])
    schatten = schatten.resize(tisch.size, Image.BICUBIC); bild = Image.composite(tisch, Image.new('L', tisch.size, 0), schatten)
    bild = ImageEnhance.Brightness(bild.filter(ImageFilter.GaussianBlur(.9))).enhance(hell)
    if rauschen: bild = Image.blend(bild, Image.effect_noise(bild.size, 60), rauschen / 100)
    return Image.merge('RGB', (bild, bild.point(lambda v: int(v * .97)), bild.point(lambda v: int(v * .88))))

def male(ziel):
    ziel = pathlib.Path(ziel); ziel.mkdir(exist_ok=True); a = streifen(aldi()[0]); h = a.size[1]
    foto(streifen(REWE), 2.5, 26).save(ziel / 'rewe.jpg', quality=88)
    foto(streifen(LIDL), -4, 12, .85, 14, 2).save(ziel / 'lidl.jpg', quality=80)
    foto(a.crop((0, 0, 860, int(h * .58))), 1, 10, 1, 8, 3).save(ziel / 'aldi1.jpg', quality=88); foto(a.crop((0, int(h * .45), 860, h)), -1.5, 14, .95, 8, 4).save(ziel / 'aldi2.jpg', quality=88)
    foto(streifen(REWE), 1, 10).rotate(90, expand=True).save(ziel / 'quer.jpg', quality=88)
    p = Image.new('RGB', (1240, 1754), 'white'); s = streifen(LIDL, 26, 660); p.paste(s.convert('RGB'), (290, 120)); p.save(ziel / 'ebon.pdf', resolution=150)
    foto(Image.new('L', (800, 1000), 180), 8).save(ziel / 'tisch.jpg')
if __name__ == '__main__': male(sys.argv[1])
