#!/bin/sh
# Packt das Plugin: sh packen.sh ziel.zip
set -e
ziel=$(realpath "$1"); t=$(mktemp -d); mkdir "$t/rundumheld-web"
cp -r "$(dirname "$0")/app" "$(dirname "$0")/rundumheld-web.php" "$t/rundumheld-web/"
rm -f "$ziel"; cd "$t"; zip -qr "$ziel" rundumheld-web; rm -r "$t"
