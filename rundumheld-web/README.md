# Rundumheld für Chromebook

Web-App für Chrome OS (läuft auch in Chrome und Edge am PC). Findet große und doppelte Dateien, löscht sie auf Wunsch und sichert Dateien auf einen USB-Stick. Es werden keine Dateien hochgeladen.

- `app/`: die App, reine Dateien ohne Bauschritt
- `rundumheld-web.php`: WordPress-Plugin, das sie unter `/rundumheld-chromebook/` bereitstellt
- Prüfen: `node rundumheld-web/test/test.js`
- Packen: `sh rundumheld-web/packen.sh ziel.zip`

Neue Version: Nummer in `app/app.js` und `rundumheld-web.php` erhöhen, prüfen, packen, Plugin ersetzen. Die App holt beim Start immer zuerst die Fassung aus dem Netz, Updates kommen dadurch von selbst.
