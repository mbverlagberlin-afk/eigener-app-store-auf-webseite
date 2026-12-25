# eigener-app-store-auf-webseite

Entwurf für **HolDirApps**, den App Store von OneBerlinMedia.

- `index.html`: Startseite und Detailseiten. Die App-Liste steht im Skript am Ende der Datei.
- `img/`: App-Symbole und Bilder
- `symbol.svg`, `logo-symbol.png`, `logo.png`: Logo

Zum Ansehen `index.html` im Browser öffnen. Versionen und Downloadzahlen sind fest eingetragen (Stand 25.12.2026).

## Live-Seite

`wordpress/` enthält den Inhalt von https://oneberlinmedia.de/app-store/ (WordPress-Seite 221054, drei HTML-Blöcke):

- `1-start.html`: Gestaltung und Startseite
- `2-details.html`: Detailseiten der Apps
- `3-script.html`: Suche, Versionen, Downloadzahlen und Bewertungen
- `alte-seite-sicherung.html`: Fassung vor dem Umbau (Revision 478899)

`node pruefen.js <Bilderordner>` testet die Dateien im echten Seitenrahmen, mit dem Zusatz `live` die veröffentlichte Seite.
Im Skript kein `&` verwenden, damit WordPress es nicht verändern kann.

## Android-App

`android/` ist die Store-App (Paket `de.onemultimedia.holdirapps`, Java, ohne fremde Bibliotheken, ab Android 8).

- Inhalte kommen aus `katalog/apps.json`. `python3 katalog/bauen.py` erzeugt die Datei aus den Texten in `wordpress/`; dort steht auch, wie eine neue App dazukommt. Nach dem Hochladen sehen alle Nutzer die Änderung, ohne die Store-App zu aktualisieren.
- Neue Versionen holt die App direkt aus den Quellen der einzelnen Apps (GitHub-Release oder Versionsdatei).
- Vor jeder Installation werden Prüfsumme (falls angegeben), Paketname und Signatur geprüft.
- **Automatische Updates sind an.** Zweimal am Tag prüft der Store sich selbst und alle Apps. Ab Android 12 spielt er Updates
  still ein (sich selbst und alles, was er installiert hat; Apps nur im WLAN). Sonst meldet er sie zum Bestätigen.
- Bauen: `HDA_KEYSTORE=/pfad/holdirapps.p12 HDA_PASSWORT=... gradle -p android assembleRelease`

**Der Signaturschlüssel liegt nicht in diesem Repo.** Ohne ihn sind keine Updates der Store-App möglich.

Neue Version der Store-App: `versionCode` und `versionName` in `android/app/build.gradle` erhöhen, bauen, `python3 update/bereitstellen.py "Was ist neu"` ausführen und hochladen. Alle Store-Apps holen sich die neue Fassung aus `update/` dann von selbst.
