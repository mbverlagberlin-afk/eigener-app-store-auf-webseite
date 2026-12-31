# eigener-app-store-auf-webseite

Entwurf für **HolDirApps**, den App Store von OneBerlinMedia.

- `index.html`: Startseite und Detailseiten. Die App-Liste steht im Skript am Ende der Datei.
- `img/`: App-Symbole und Bilder
- `symbol.svg`, `logo-symbol.png`, `logo.png`: Logo

Zum Ansehen `index.html` im Browser öffnen. Versionen und Downloadzahlen sind fest eingetragen (Stand 25.12.2026).

## Live-Seite

`wordpress/` enthält den Inhalt von https://oneberlinmedia.de/app-store/ (WordPress-Seite 221054, HTML-Blöcke):

- `1-start.html`: Gestaltung und Startseite
- `2-details.html`: Detailseiten der Apps
- `3-script.html`: Suche, Versionen, Downloadzahlen und Bewertungen
- `holdirzahlen/`: WordPress-Plugin, zählt Downloads und liefert sie mit dem Sterne-Schnitt an Webseite und Store-App (`/wp-json/holdirapps/v1/zahlen`). Neue Apps aus dem Katalog kommen von selbst dazu.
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

## Kleinanzeigen und Immobilien in der Zeitung

Beide Bereiche gehören zu OneBerlinNews. Eigene Namen und eigene Apps dafür gibt es nicht mehr.

- `gebraucht/` gehört zu https://oneberlinmedia.de/markt/, `immo/` zu https://oneberlinmedia.de/immobilien/.
- `seiten/`: Inhalt der Seiten, `python3 bauen.py` erzeugt sie neu.
- `plugin/`: WordPress-Plugin für Aussehen und einfache Registrierung. Anzeigen, Objekte, Tarife und Konten verwalten weiter „OneBerlin Markt“ und „OneBerlin Immobilien“.

## OneBerlinNews (Zeitung)

`news/` gehört zu https://oneberlinmedia.de/news/ und fasst Blog, OneNews und OneMagazin zusammen:

- `logo/`, `bilder/`: Logo und Bilder aus der App
- `plugin/holdirnews/`: WordPress-Plugin mit Titelseite, Rubriken, Suche, Kopf für alle Artikel und Weiterleitungen von `/blog/` und `/testmagazin/`. Neue Blogbeiträge, OneNews-Meldungen und Unterseiten von „OneMagazin“ erscheinen von selbst in der Zeitung.
  `horoskop.php` ist die Rubrik Horoskop: Sie rechnet den Mondstand aus und stellt aus eigenen Texten jeden Tag alle zwölf Sternzeichen neu zusammen, ohne Zeitplan und ohne fremden Dienst.
- `vorlagen/artikel.html`: Vorlage für Artikel im Theme (Vorlagen `single`, `single-onenews_story` und `single-onetest_report`)
- `android/`: die App (Paket `de.onemultimedia.holdirnews`, ab 1.2.0 mit eigenem Schlüssel, Zertifikat `f5dd22d9…8c7c`; ältere Fassungen muss man einmal löschen und neu installieren) mit automatischen Updates und Meldungen über neue Artikel. Dazu ein Widget mit Tageshoroskop und Schlagzeilen (`Widget.java`)
- `update/`: aktuelle Version. Neue Version mit `python3 news/update/bereitstellen.py "Was ist neu"`.
- `test/`: Prüfung auf Android 10, 14 und 16

## OneBerlinMedien (Bücher, Musik, Drehbücher, früher HolDirMedien)

`medien/` gehört zu https://oneberlinmedia.de/medien/ und fasst OneBerlin Verlag, Records und Pictures zusammen:

- `logo/`: `oneberlinmedien.webp` ist das Logo. `python3 medien/logo/bauen.py` macht daraus alle Größen für Store und App.
- `bilder/`: Bilder aus der App
- CDs und Vinyl auf der Musikseite kommen vom Plugin „elasticStage Importer“ (Repo `bookmundo-ahnliches-plugin-fur-elasticstage`).
- `plugin/holdirmedien/`: WordPress-Plugin mit den Seiten, dem Menü „Filme“ für Starttermine und Weiterleitungen von `/verlag/`, `/buecher/`, `/musik/` und `/film/`. Bücher und Alben erscheinen von selbst. Drehbücher erscheinen wie auf der Webseite: Preis und Unterlagen erst nach Registrierung.
- `android/`: die App (Paket `de.onemultimedia.holdirmedien`, gleicher Schlüssel wie HolDirApps) mit automatischen Updates
- `update/`: aktuelle Version. Neue Version mit `python3 medien/update/bereitstellen.py "Was ist neu"`.
- `test/`: Prüfung auf Android 10, 14 und 16

## OneBerlinShop (Shop)

`shop/` gehört zu https://oneberlinmedia.de/shop/ (früher HolDirShop):

- `logo/`: Logo, Symbol und Kachel. `python3 shop/logo/bauen.py && node shop/logo/bauen.js` erzeugt alle Größen aus `oneberlinshop.webp`.
- `plugin/holdirshop/`: WordPress-Plugin für Kopf, Startbereich und Aussehen aller Shopseiten. Produkte, Warenkorb und Bezahlung verwaltet weiter WooCommerce. **Achtung:** Dieser Stand ist älter als der auf der Webseite (Petrol und Orange). Nicht hochladen, sonst kommt das alte Aussehen zurück.
- `android/`: die App (Paket `de.onemultimedia.holdirshop`) mit automatischen Updates. Sie hat einen eigenen Schlüssel: `HDS_KEYSTORE=/pfad/holdirshop.p12 HDS_PASSWORT=... gradle -p shop/android assembleRelease`. Er liegt nicht in diesem Repo.
- `update/`: aktuelle Version. Neue Version mit `python3 shop/update/bereitstellen.py "Was ist neu"`.
- `test/`: Prüfung auf Android 10, 14 und 16

## Startseite

`startseite/` enthält die zwei geänderten HTML-Blöcke der Startseite https://oneberlinmedia.de/ (Seite 2227): roter Startbereich und Kacheln der Bereiche.

## HolDirTarif (Telekom-Beratung)

`tarif/` ist die persönliche App von Michel Nörenberg zum Telekom-Profis-Shop, mit Unterstützung von OneBerlinMedia.

- `android/`: die App, sie öffnet direkt den Shop (Paket `de.onemultimedia.holdirtarif`, gleicher Schlüssel wie OneBerlinShop) mit automatischen Updates
- `logo/`, `update/` und `test/`: wie bei OneBerlinShop

## Bonblick (Einkaufszettel)

`bonblick/` ist der Einkaufszettel mit Preisen vom Kassenbon:

- `android/`: die App (Paket `de.onemultimedia.bonblick`, gleicher Schlüssel wie OneBerlinShop) mit automatischen Updates. `Leser.java` versteht den Text der Bons, die Tests dazu stehen in `LeserTest.java`. Neue Schreibweisen von Läden dort zuerst als Test ergänzen.
- `update/`: aktuelle Version. Neue Version mit `python3 bonblick/update/bereitstellen.py "Was ist neu"`.
- `test/`: Prüfung auf Android 9, 12, 14 und 16 mit nachgebauten Bon-Fotos (`bons.py`)

## OneBerlinPartner (Partnernetzwerk, früher HolDirPartner)

`partner/` gehört zu https://oneberlinmedia.de/partner/ (früher AffiNetOne, `/affinetone/` leitet weiter):

- `logo/`: `oneberlinpartner.webp` ist das Logo. `python3 partner/logo/bauen.py` macht daraus alle Größen für Webseite, Store und App.
- Das WordPress-Plugin wird im Repo `neugestaltung-der-webseite` unter `plugins/holdirpartner/` gepflegt, `plugin/holdirpartner/` hier ist ein alter Stand. Es ist zuständig für Kopf, Farben, neuen Namen, Weiterleitung und Ansicht in der App. Konten, Tracking, Provisionen und Abos verwaltet weiter das Plugin „AffiNetOne Netzwerk“. Den alten Namen in Texten, Produktnamen und E-Mails ersetzt das Plugin beim Anzeigen; Tracking-Codes bleiben unverändert.
- `android/`: die App (Paket `de.onemultimedia.holdirpartner`, gleicher Schlüssel wie HolDirApps) mit automatischen Updates, Dateiauswahl und Herunterladen von Berichten
- `update/`: aktuelle Version. Neue Version mit `python3 partner/update/bereitstellen.py "Was ist neu"`.
- `test/`: Prüfung auf Android 10, 14 und 16

## Zappwerk (Universal-Fernbedienung)

Quelltext, Update-Dateien und Tests liegen im Repo `universal-fernbedienung-fur-smart-tvs` (Paket `app.zappwerk.remote`, eigener Schlüssel,
Zertifikat `3a3a1f2a…5692`). Hier stehen nur Texte, Bilder und der Eintrag im Katalog.
