# Rundumheld für Chromebook

Web-App für Chrome OS (läuft auch in Chrome und Edge am PC). Findet große und doppelte Dateien, löscht sie auf Wunsch und sichert Dateien auf einen USB-Stick. Dazu Dateiprüfung, Passwörter, Netzwerktest, Geräteinfos und Anleitungen für Einstellungen, die eine Web-App nicht selbst ändern darf. Das Menü entspricht der Windows-Version. Es werden keine Dateien hochgeladen.

- `app/`: die App, reine Dateien ohne Bauschritt
- `rundumheld-web.php`: WordPress-Plugin, das sie unter `/rundumheld-chromebook/` bereitstellt
- Prüfen: `node rundumheld-web/test/test.js`
- Packen: `sh rundumheld-web/packen.sh ziel.zip`

Neue Version: Nummer in `app/app.js`, `app/index.html`, `app/sw.js` und `rundumheld-web.php` erhöhen (`packen.sh` prüft das), prüfen, packen, Plugin ersetzen. Die App holt beim Start zuerst die Fassung aus dem Netz, Updates kommen dadurch von selbst, spätestens nach einer Stunde.

Aussehen und Aufbau folgen der Windows-Version (`onepc-guard/rundumheld`).

## Chrome-Erweiterung

`erweiterung/` macht aus denselben Dateien eine Chrome-Erweiterung mit echten Funktionen: Schalter für die Privatsphäre, Chrome-Daten und Downloads löschen, Erweiterungen verwalten, Auslastung und Laufwerke. `plus.js` ersetzt dafür Seiten aus `app/app.js`.

- Bauen: `sh rundumheld-web/erweiterung/bauen.sh zielordner`
- Prüfen: `node rundumheld-web/test/erweiterung.js`
- Fertige Datei: `erweiterung/rundumheld-erweiterung.zip`. Automatische Updates gibt es erst über den Chrome Web Store.
