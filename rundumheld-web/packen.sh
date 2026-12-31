#!/bin/sh
# Packt das Plugin: sh packen.sh ziel.zip
set -e
v=$(sed -n "s/^const VERSION = '\(.*\)';/\1/p" "$(dirname "$0")/app/app.js")
for t in "app.js?v=$v" "style.css?v=$v"; do grep -qF "$t" "$(dirname "$0")/app/index.html" || { echo "Version fehlt: $t"; exit 1; }; done
grep -qF "rundumheld-web-$v'" "$(dirname "$0")/app/sw.js" && grep -q "Version: $v$" "$(dirname "$0")/rundumheld-web.php" && grep -qF "index.html?v=$v" "$(dirname "$0")/rundumheld-web.php" || { echo "Version $v fehlt in sw.js oder im Plugin"; exit 1; }
ziel=$(realpath "$1"); t=$(mktemp -d); mkdir "$t/rundumheld-web"
cp -r "$(dirname "$0")/app" "$(dirname "$0")/rundumheld-web.php" "$t/rundumheld-web/"
rm -f "$ziel"; cd "$t"; zip -qr "$ziel" rundumheld-web; rm -r "$t"
