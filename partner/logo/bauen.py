#!/usr/bin/env python3
"""Macht aus oneberlinpartner.webp alle Größen für Webseite, Store und App: python3 partner/logo/bauen.py"""
import pathlib
from PIL import Image, ImageDraw, ImageFilter
H = pathlib.Path(__file__).parent; RES = H / '../android/app/src/main/res'
roh = Image.open(H / 'oneberlinpartner.webp').convert('RGB'); N = roh.width

# Weiße Ecken durchsichtig: von außen füllen, 2 Punkte nach innen ziehen, weich machen
f = roh.copy(); MARKE = (255, 0, 255)
for e in ((0, 0), (N - 1, 0), (0, N - 1), (N - 1, N - 1)): ImageDraw.floodfill(f, e, MARKE, thresh=110)
maske = Image.new('L', (N, N)); maske.putdata([0 if p == MARKE else 255 for p in f.get_flattened_data()])
rand = Image.new('L', (N + 20, N + 20)); rand.paste(maske, (10, 10))
maske = rand.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.GaussianBlur(1)).crop((10, 10, N + 10, N + 10))
logo = roh.convert('RGBA'); logo.putalpha(maske)
def gross(n): return logo.resize((n, n), Image.LANCZOS)
gross(512).save(H / 'symbol.png', optimize=True)
gross(512).save(H / 'oneberlinpartner-symbol.webp', quality=88)
gross(144).save(H / 'logo.webp', quality=90)

# App-Symbol: das Handy schneidet es rund oder eckig zu. Darum liegt alles Wichtige in der Mitte, der Rand läuft weich aus.
R = 34; innen = roh.crop((R, R, N - R, N - R)); G = 432
grund = innen.resize((G, G)).filter(ImageFilter.GaussianBlur(40))
b = round(G * 61 / 108); teil = innen.resize((b, b), Image.LANCZOS)
weich = Image.new('L', (b, b)); ImageDraw.Draw(weich).rounded_rectangle((14, 14, b - 15, b - 15), 60, fill=255); weich = weich.filter(ImageFilter.GaussianBlur(7))
vorn = Image.new('RGBA', (G, G)); teil.putalpha(weich); vorn.paste(teil, ((G - b) // 2,) * 2)
for alt in ('drawable/symbol.xml', 'drawable/icon_vorn.xml'): (RES / alt).unlink(missing_ok=True)
(RES / 'drawable-nodpi').mkdir(exist_ok=True)
grund.save(RES / 'drawable-nodpi/icon_grund.webp', quality=90); vorn.save(RES / 'drawable-nodpi/icon_vorn.webp', quality=92)
gross(192).save(RES / 'drawable-nodpi/symbol.webp', quality=90)
