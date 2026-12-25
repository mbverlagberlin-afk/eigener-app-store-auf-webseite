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
