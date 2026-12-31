#!/bin/sh
# Baut die Chrome-Erweiterung: sh bauen.sh zielordner, danach liegt dort auch die ZIP-Datei
set -e
q=$(cd "$(dirname "$0")" && pwd); z="$1/rundumheld-erweiterung"; rm -rf "$z"; mkdir -p "$z"
cp "$q"/../app/app.js "$q"/../app/style.css "$q"/../app/figtree.woff2 "$q"/../app/logo.svg "$q"/../app/symbol-192.png "$q"/manifest.json "$q"/hintergrund.js "$q"/plus.js "$q"/symbol-128.png "$z/"
sed -e 's/?v=[0-9.]*"/"/g' -e '/rel="manifest"/d' -e 's#<script src="app.js"></script>#&\n<script src="plus.js"></script>#' -e "s#connect-src 'self'#& https://oneberlinmedia.de#" "$q/../app/index.html" > "$z/index.html"
cd "$1"; rm -f rundumheld-erweiterung.zip; zip -qr rundumheld-erweiterung.zip rundumheld-erweiterung
