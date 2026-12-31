// Prüft die App in Chromium mit echten Dateien im privaten Dateispeicher des Browsers. Start: node rundumheld-web/test/test.js
const { chromium } = require('playwright'), http = require('http'), fs = require('fs'), path = require('path'), assert = require('assert');
const APP = path.join(__dirname, '../app'), BILDER = process.env.BILDER;
const ART = { html: 'text/html', js: 'text/javascript', css: 'text/css', svg: 'image/svg+xml', webmanifest: 'application/manifest+json', png: 'image/png', woff2: 'font/woff2' };
const server = http.createServer((q, a) => {
  const f = path.join(APP, path.normalize(new URL(q.url, 'http://x').pathname).replace(/\/$/, '/index.html'));
  if (!f.startsWith(APP) || !fs.existsSync(f)) return a.writeHead(404).end();
  a.writeHead(200, { 'content-type': ART[f.split('.').pop()] }).end(fs.readFileSync(f));
});
(async () => {
  await new Promise(r => server.listen(0, r));
  const b = await chromium.launch(), k = await b.newContext({ viewport: { width: 1366, height: 768 }, deviceScaleFactor: 1 }), s = await k.newPage(), fehler = [];
  s.on('pageerror', e => fehler.push(e.message)); s.on('console', m => m.type() === 'error' && fehler.push(m.text()));
  await s.goto(`http://localhost:${server.address().port}/`);
  const bild = async n => { if (BILDER) await s.screenshot({ path: path.join(BILDER, n + '.png') }); };
  await bild('1-start');
  await s.evaluate(async () => {
    const w = await navigator.storage.getDirectory(), q = await w.getDirectoryHandle('Eigene', { create: true });
    window.schreib = async (dir, n, inhalt) => { const h = await dir.getFileHandle(n, { create: true }), x = await h.createWritable(); await x.write(inhalt); await x.close(); await new Promise(r => setTimeout(r, 15)); };
    const u = await q.getDirectoryHandle('Urlaub', { create: true });
    const film = new Uint8Array(9 * 1024 * 1024).fill(7), anders = film.slice(); anders[film.length - 1] = 8;
    await schreib(q, 'Film.mp4', film); await schreib(u, 'Film Kopie.mp4', film); await schreib(u, 'Film anders.mp4', anders);
    await schreib(q, 'Brief.txt', 'Hallo'); await schreib(u, 'Brief (1).txt', 'Hallo'); await schreib(u, 'Notiz.txt', 'Welt!');
    await schreib(q, 'leer1.txt', ''); await schreib(q, 'leer2.txt', ''); await schreib(q, '.geheim', 'x');
    await schreib(q, 'Gross.iso', new Uint8Array(51 * 1024 * 1024).fill(3));
    await schreib(q, '<img src=x onerror=alert(1)>.zip', 'abc');
    const c = new OffscreenCanvas(300, 200), g = c.getContext('2d'); g.fillStyle = '#0f8a5f'; g.fillRect(0, 0, 300, 200); await schreib(u, 'Bild.png', await c.convertToBlob());
    window.stick = await w.getDirectoryHandle('Stick', { create: true }); window.quelle = q; window.unter = u;
    window.wahl = q; window.showDirectoryPicker = async () => window.wahl; window.showOpenFilePicker = async () => window.dateiWahl;
    window.namen = async (d, p = '') => { const r = []; for await (const h of d.values()) h.kind === 'file' ? r.push(p + h.name) : r.push(...await namen(h, p + h.name + '/')); return r.sort(); };
  });
  const klick = (n, wo = s) => wo.getByRole('button', { name: n, exact: true }).first().click(), dlg = s.locator('#dialog');
  const titel = t => dlg.getByRole('heading', { name: t }).waitFor();
  const namen = o => s.evaluate(o => namen(window[o]), o);
  await klick('Ordner öffnen'); await s.getByRole('heading', { name: /^11 Dateien/ }).waitFor();
  await s.getByText('Versteckte Einträge übersprungen: 1.').waitFor(); await bild('2-uebersicht'); console.log('OK einlesen');
  // Dateiprüfung erkennt Tarnung und meldet normale Dateien nicht
  await s.evaluate(async () => { const v = await quelle.getDirectoryHandle('Pruef', { create: true }); await schreib(v, 'Rechnung.pdf.exe', 'MZ90'); await schreib(v, 'Foto.jpg', 'MZ90'); await schreib(v, 'Liste.xlsm', 'PK12'); await schreib(v, 'MZ Notiz.txt', 'MZ90'); await schreib(v, 'Vertrag.pdf', '%PDF-1.7'); await schreib(v, 'Bericht 1.2.docx', 'PK12'); });
  await klick('Rundum-Pflege starten'); await s.locator('.punkt').nth(4).waitFor(); await klick('Neu einlesen'); await s.getByRole('heading', { name: /^17 Dateien/ }).waitFor();
  await klick('Rundum-Pflege starten'); await s.getByText('3 Dateien solltest du dir ansehen').waitFor(); await s.getByText(/Kopien belegen/).waitFor(); await bild('12-pflege');
  await klick('Dateiprüfung'); assert.deepEqual((await s.locator('.datei .n b').allTextContents()).sort(), ['Foto.jpg', 'Liste.xlsm', 'Rechnung.pdf.exe']); await bild('13-pruefung');
  await klick('Alles auswählen'); await klick('Löschen'); await klick('Endgültig löschen', dlg); await titel('3 Dateien gelöscht'); await klick('Schließen', dlg);
  await s.evaluate(() => quelle.removeEntry('Pruef', { recursive: true })); await klick('Übersicht'); await klick('Neu einlesen'); await s.getByRole('heading', { name: /^11 Dateien/ }).waitFor(); console.log('OK Pflege und Dateiprüfung');
  // Unterordner und einzelne Dateien daraus dürfen nicht doppelt zählen
  await s.evaluate(() => { window.wahl = unter; }); await klick('Ordner öffnen'); await titel('Schon geöffnet'); await klick('Schließen', dlg);
  await s.evaluate(async () => { window.dateiWahl = [await quelle.getFileHandle('Film.mp4')]; }); await klick('Einzelne Dateien öffnen');
  await s.waitForTimeout(500); await s.getByRole('heading', { name: /^11 Dateien/ }).waitFor(); console.log('OK nichts zählt doppelt');
  await klick('Doppelt und groß'); await klick('Suchen'); await s.locator('#liste .feld').nth(1).waitFor();
  assert.equal(await s.locator('#liste .feld').count(), 2); await klick('Alle Kopien auswählen');
  assert.match(await s.locator('#wahl').textContent(), /^2 Dateien/); await bild('3-doppelt');
  // Original verschwindet nach der Suche: die Kopie muss bleiben
  await s.evaluate(() => quelle.removeEntry('Brief.txt'));
  await klick('Löschen'); await titel('2 Dateien endgültig löschen?'); await bild('4-frage');
  await klick('Abbrechen', dlg); assert.ok((await namen('quelle')).includes('Urlaub/Film Kopie.mp4')); console.log('OK abbrechen löscht nichts');
  await klick('Löschen'); await klick('Endgültig löschen', dlg); await titel('1 Datei gelöscht'); await dlg.getByText('Das Original fehlt').waitFor(); await klick('Schließen', dlg);
  let n = await namen('quelle'); assert.ok(n.includes('Film.mp4') && n.includes('Urlaub/Film anders.mp4') && n.includes('Urlaub/Brief (1).txt') && !n.includes('Urlaub/Film Kopie.mp4')); console.log('OK doppelte löschen');
  await klick('Doppelt und groß'); await klick('Große Dateien'); assert.equal(await s.locator('.datei').count(), 1); console.log('OK große Dateien');
  await klick('Aufräumen'); await klick('Alles auswählen'); await s.getByRole('searchbox').fill('notiz');
  assert.ok(await s.locator('#leiste').isHidden()); assert.equal(await s.locator('.datei').count(), 1); await s.getByRole('searchbox').fill(''); console.log('OK Suche leert die Auswahl');
  await klick('Bild.png ansehen'); await s.waitForFunction(() => document.querySelector('#dialog img')?.naturalWidth === 300); await klick('Schließen', dlg); console.log('OK ansehen');
  // Ziel im aufgeräumten Ordner wird abgelehnt
  await klick('Alles auswählen'); await bild('5-alle'); await klick('Auf USB-Stick sichern'); await titel('Bitte ein anderes Ziel wählen'); await klick('Schließen', dlg);
  await s.evaluate(() => { window.wahl = stick; }); const vorher = await namen('quelle');
  await klick('Auf USB-Stick sichern'); await titel(/Dateien gesichert$/); await bild('6-gesichert'); await klick('Schließen', dlg);
  const st = (await namen('stick')).map(x => x.split('/').slice(1).join('/'));
  assert.deepEqual(st, vorher.filter(x => x !== '.geheim').map(x => 'Eigene/' + x.replace(/[<>]/g, '_')).sort()); assert.deepEqual(await namen('quelle'), vorher); console.log('OK sichern');
  // Geänderte Datei bleibt stehen, der Rest geht weg
  await s.evaluate(() => schreib(unter, 'Notiz.txt', 'Neu geschrieben'));
  await klick('Löschen'); await klick('Endgültig löschen', dlg); await titel(/gelöscht$/); await klick('Schließen', dlg);
  assert.deepEqual(await namen('quelle'), ['.geheim', 'Urlaub/Notiz.txt']); console.log('OK alles löschen, Geändertes bleibt');
  // Einzeln geöffnete Datei löschen
  await s.reload(); await s.evaluate(async () => { const w = await navigator.storage.getDirectory(), q = await w.getDirectoryHandle('Eigene'), h = await (await q.getDirectoryHandle('Urlaub')).getFileHandle('Notiz.txt'); window.q2 = q; window.showOpenFilePicker = async () => [h]; });
  await klick('Einzelne Dateien öffnen'); await s.getByRole('heading', { name: /^1 Datei,/ }).waitFor(); await klick('Aufräumen'); await klick('Alles auswählen'); await klick('Löschen'); await klick('Endgültig löschen', dlg); await titel('1 Datei gelöscht'); await klick('Schließen', dlg);
  assert.deepEqual(await s.evaluate(async () => { const r = []; for await (const h of (await q2.getDirectoryHandle('Urlaub')).values()) r.push(h.name); return r; }), []); console.log('OK einzelne Datei löschen');
  await s.evaluate(() => navigator.serviceWorker.ready); await s.waitForTimeout(500); await k.setOffline(true); await s.reload(); await s.getByRole('heading', { name: 'Übersicht' }).waitFor(); await k.setOffline(false); console.log('OK ohne Internet');
  // Neue Seiten
  await klick('Passwörter'); const pws = new Set();
  for (let i = 0; i < 20; i++) { const x = await s.locator('.passwort').textContent(); assert.ok(x.length === 16 && /[a-z]/.test(x) && /[A-Z]/.test(x) && /\d/.test(x) && /[^a-zA-Z0-9]/.test(x), x); pws.add(x); await klick('Neu'); }
  assert.equal(pws.size, 20); await s.locator('#pwsonder').uncheck(); await s.locator('#pwlang').fill('8'); assert.match(await s.locator('.passwort').textContent(), /^[a-zA-Z0-9]{8}$/); await s.getByText('Für wichtige Konten zu kurz').waitFor(); await bild('8-passwort'); console.log('OK Passwörter');
  await klick('Netzwerk'); await klick('Verbindung testen'); await s.getByText('Du bist online').waitFor(); await bild('9-netz'); await k.setOffline(true); await klick('Noch einmal'); await s.getByText('Keine Verbindung').waitFor(); await k.setOffline(false); console.log('OK Netzwerk');
  await klick('Mein Gerät'); await s.getByText('Bildpunkte').waitFor(); await bild('10-geraet'); console.log('OK Mein Gerät');
  await klick('Sicherung'); await s.getByText(/Dateien gesichert, .*Ziel: Stick/).waitFor(); await bild('11-sicherung'); console.log('OK Sicherung');
  // Alle Bereiche öffnen sich
  await k.route('https://versionhistory.googleapis.com/**', r => r.fulfill({ json: { versions: [{ version: '999.0.0.0' }] }, headers: { 'access-control-allow-origin': '*' } }));
  await klick('Sicherheit'); await klick('Version prüfen'); await s.getByText(/neu ist 999/).waitFor(); await s.locator('#h-sperre').check(); await s.getByRole('img', { name: '17 von 100 Punkten' }).waitFor(); await bild('14-sicherheit');
  for (const x of ['Privatsphäre', 'Autostart', 'Programme', 'Reparieren', 'Daten vom Handy']) { await klick(x); await s.getByRole('heading', { name: x, exact: true, level: 1 }).waitFor(); await bild('15-' + x); }
  await klick('Einstellungen'); await s.locator('#e-gross').selectOption('100'); await s.locator('#e-erinnern').check(); await klick('Nach Updates suchen'); await s.getByText('Du hast die neueste Version.').waitFor(); await bild('16-einstellungen');
  await s.reload(); await s.getByRole('img', { name: '17 von 100 Punkten' }).waitFor(); await klick('Einstellungen'); assert.equal(await s.locator('#e-gross').inputValue(), '100'); assert.ok(await s.locator('#e-erinnern').isChecked());
  assert.equal(await s.locator('nav button').count(), 15); console.log('OK alle 15 Bereiche');
  await s.setViewportSize({ width: 390, height: 800 }); assert.ok(await s.evaluate(() => document.documentElement.scrollWidth <= innerWidth)); await bild('7-schmal');
  const cdp = await k.newCDPSession(s), inst = await cdp.send('Page.getInstallabilityErrors'); console.log('Installierbar:', JSON.stringify(inst.installabilityErrors));
  assert.deepEqual(fehler.filter(f => !/ERR_INTERNET_DISCONNECTED/.test(f)), []); console.log('Alles bestanden'); await b.close(); server.close();
})().catch(e => { console.error('FEHLER', e); process.exit(1); });
