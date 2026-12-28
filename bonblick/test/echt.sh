#!/bin/bash
# Liest echte Kassenbon-Fotos aus öffentlichen Projekten mit der echten Texterkennung und legt die Wörter in bilder/ ab.
# Die Fotos gehören anderen und werden nur für den Lauf geladen, nie in dieses Repo gelegt.
set -e
cd "$(dirname "$0")"
mkdir -p bilder /tmp/ein
P=de.onemultimedia.bonblick
i=0
hol() { git clone -q --depth 1 "https://github.com/$1" "/tmp/q$i"; shift; for f in "$@"; do i=$((i+1)); python3 -c "
import sys
from PIL import Image, ImageOps
ImageOps.exif_transpose(Image.open(sys.argv[1])).convert('RGB').save(sys.argv[2], quality=95)" "$(ls /tmp/q*/$f | head -1)" "/tmp/ein/$(printf %02d $i).jpg"; done; }
hol anasm20/ML_kassenbon-analyse testbilder/01_standard_kassenbon.jpg testbilder/02_zerknitterter_kassenbon.jpg testbilder/03_dunkler_hintergrund.jpg testbilder/04_verwischte_schrift.jpg testbilder/05_handschriftliche_notizen.jpg testbilder/06_verdeckt_oder_zerrissen.jpg
hol Himmelweis/Kassenbon-Scanner bon1-alt.jpg Bon1.jpg
B=src/main/resources/sample_images; hol Wellidontcare/KassenbonScanner $B/rewe_good.jpg $B/rewe_skewed.jpg $B/rewe_straight.jpg
hol EliasBinde/kassenbonReader input/aldi-sued.jpeg input/aldi.jpg input/kaufland.jpg input/receipt.jpg
adb install -r apk/1.apk
Z=/sdcard/Android/data/$P/files/ein
adb shell am start -W -n $P/.Mitschreiber; sleep 5; adb shell am force-stop $P
adb shell rm -f $Z/fertig
adb push /tmp/ein/. $Z/
adb shell am start -W -n $P/.Mitschreiber
for _ in $(seq 60); do sleep 5; adb shell ls $Z/fertig 2>/dev/null | grep -q "fertig$" && break; done
adb shell ls -l $Z
for f in $(adb shell ls $Z | tr -d '\r' | grep txt); do adb shell cat $Z/$f > bilder/$f; done
ls -l bilder
