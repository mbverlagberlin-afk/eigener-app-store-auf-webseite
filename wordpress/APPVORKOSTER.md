# AppVorkoster

WordPress-Erweiterung für die Tester-Anmeldung. Ordner `appvorkoster/` als ZIP hochladen und aktivieren,
Formular über `[appvorkoster]`. `app-test.html` ist der Abschnitt „App-Test“ in OneBerlinApps (`/app-store/#app-test`),
auf der Webseite steht er als eigener Block direkt nach dem Startbereich. Die alte Seite `/app-store/tester/` leitet dorthin weiter.

Ablauf im Menü „AppVorkoster“: CSV herunterladen, in der Play Console hochladen, Einladungen senden.
Die CSV enthält immer alle Tester, weil ein Upload die Liste bei Google ersetzt.

Tester-Daten liegen nur in der WordPress-Datenbank und kommen nie in dieses öffentliche Repo.

**Fassung für Google Play:** Google verbietet Apps aus dem Play Store eigene Updates. Dafür braucht jede App
eine Play-Fassung ohne Updater und ohne `REQUEST_INSTALL_PACKAGES`. Die Fassung für HolDirApps behält ihn.
