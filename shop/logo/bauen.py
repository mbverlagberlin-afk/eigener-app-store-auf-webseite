#!/usr/bin/env python3
"""Macht aus oneberlinshop.webp alle Größen für Webseite, Store und App: python3 shop/logo/bauen.py && node shop/logo/bauen.js"""
import pathlib
from PIL import Image, ImageDraw, ImageFilter
H = pathlib.Path(__file__).parent; RES = H / '../android/app/src/main/res'
roh = Image.open(H / 'oneberlinshop.webp').convert('RGB'); N = roh.width

# Weiße Ecken durchsichtig: von außen füllen, 2 Punkte nach innen ziehen, weich machen
f = roh.copy(); MARKE = (255, 0, 255)
for e in ((0, 0), (N - 1, 0), (0, N - 1), (N - 1, N - 1)): ImageDraw.floodfill(f, e, MARKE, thresh=110)
maske = Image.new('L', (N, N)); maske.putdata([0 if p == MARKE else 255 for p in f.get_flattened_data()])
rand = Image.new('L', (N + 20, N + 20)); rand.paste(maske, (10, 10))
maske = rand.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.GaussianBlur(1)).crop((10, 10, N + 10, N + 10))
logo = roh.convert('RGBA'); logo.putalpha(maske)
def gross(n): return logo.resize((n, n), Image.LANCZOS)
gross(512).save(H / 'symbol.png', optimize=True)
gross(1000).save(H / 'gross.png', optimize=True)
gross(512).save(H / '../../img/oneberlinshop-symbol.webp', quality=88)

# App-Symbol: das Handy schneidet es rund oder eckig zu. Darum liegt das Logo ohne Rahmen in der Mitte.
# Der Hintergrund setzt die dunklen Farben vom linken und rechten Bildrand nach außen fort.
R = 34; G = 432; b = round(G * 62 / 108); o = (G - b) // 2
teil = roh.crop((R, R, N - R, N - R)).resize((b, b), Image.LANCZOS)
def zeile(y):
    y = min(max(y - o, round(b * .24)), round(b * .78))  # darüber und darunter stören die runden Ecken
    p = [teil.getpixel((x, y)) for x in (1, 2, 3, b - 4, b - 3, b - 2)]
    return tuple(sum(c[i] for c in p) // len(p) for i in range(3))
grund = Image.new('RGB', (1, G)); grund.putdata([zeile(y) for y in range(G)])
grund = grund.resize((G, G)).filter(ImageFilter.GaussianBlur(12))
weich = Image.new('L', (b, b)); ImageDraw.Draw(weich).rounded_rectangle((3, 3, b - 4, b - 4), 62, fill=255); weich = weich.filter(ImageFilter.GaussianBlur(2))
def auslauf(y): return min(1, y / 26, (b - 1 - y) / 44)  # oben und unten weich auslaufen lassen
weich.putdata([round(v * auslauf(i // b)) for i, v in enumerate(weich.get_flattened_data())])
vorn = Image.new('RGBA', (G, G)); teil.putalpha(weich); vorn.paste(teil, (o, o))
for alt in ('drawable/symbol.xml', 'drawable/icon_vorn.xml'): (RES / alt).unlink(missing_ok=True)
(RES / 'drawable-nodpi').mkdir(exist_ok=True)
grund.save(RES / 'drawable-nodpi/icon_grund.webp', quality=90); vorn.save(RES / 'drawable-nodpi/icon_vorn.webp', quality=92)
gross(192).save(RES / 'drawable-nodpi/symbol.webp', quality=90)
