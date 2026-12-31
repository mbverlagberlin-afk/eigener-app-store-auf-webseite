// Prüft die Erweiterung in echtem Chromium. Start: node rundumheld-web/test/erweiterung.js
const { chromium } = require('playwright'), { execSync } = require('child_process'), fs = require('fs'), os = require('os'), path = require('path'), http = require('http'), assert = require('assert');
const t0 = Date.now(), log = console.log; console.log = (...a) => log(...a, Math.round((Date.now() - t0) / 1000) + ' s');
(async () => {
  const t = fs.mkdtempSync(path.join(os.tmpdir(), 'rh-')), erw = path.join(t, 'rundumheld-erweiterung'), zweite = path.join(t, 'zweite'), dl = path.join(t, 'dl');
  execSync(`sh ${path.join(__dirname, '../erweiterung/bauen.sh')} ${t}`); fs.mkdirSync(zweite); fs.mkdirSync(dl);
  fs.writeFileSync(path.join(zweite, 'manifest.json'), JSON.stringify({ manifest_version: 3, name: 'Testerweiterung', version: '1.0', host_permissions: ['<all_urls>'] }));
  const server = http.createServer((q, a) => { if (q.url === '/datei') a.writeHead(200, { 'content-disposition': 'attachment; filename="Probe.bin"' }).end(Buffer.alloc(300000, 1)); else a.writeHead(200, { 'content-type': 'text/html', 'set-cookie': 'a=1; max-age=9999' }).end('<h1>Seite</h1><a href="/datei">d</a>'); });
  await new Promise(r => server.listen(0, r)); const url = `http://localhost:${server.address().port}`;
  const k = await chromium.launchPersistentContext(path.join(t, 'profil'), { channel: 'chromium', headless: true, viewport: { width: 1366, height: 768 }, args: [`--disable-extensions-except=${erw},${zweite}`, `--load-extension=${erw},${zweite}`] });
  const sw = k.serviceWorkers()[0] || await k.waitForEvent('serviceworker', { timeout: 20000 }), id = sw.url().split('/')[2], fehler = [];
  // Beim Installieren öffnet sich Rundumheld von selbst
  let auf; for (let i = 0; i < 50 && !(auf = k.pages().find(x => x.url().endsWith('/index.html'))); i++) await new Promise(r => setTimeout(r, 100));
  assert.ok(auf, 'Rundumheld öffnet sich nach dem Installieren nicht: ' + k.pages().map(x => x.url())); await auf.close(); console.log('OK öffnet sich nach dem Installieren');
  const s = await k.newPage(); s.on('pageerror', e => fehler.push(e.message)); s.on('console', m => m.type() === 'error' && fehler.push(m.text()));
  await s.goto(`chrome-extension://${id}/index.html`);
  const bild = async n => { if (process.env.BILDER) await s.screenshot({ path: path.join(process.env.BILDER, 'e-' + n + '.png') }); };
  s.setDefaultTimeout(8000);
  const nav = n => s.locator('nav').getByRole('button', { name: n, exact: true }).click(), klick = n => s.getByRole('button', { name: n, exact: true }).first().click(), dlg = s.locator('#dialog');
  const zu = async n => { await dlg.getByRole('button', { name: n, exact: true }).click(); };
  await s.getByRole('heading', { name: 'Übersicht' }).waitFor();
  await s.bringToFront();
  // Privatsphäre: Schalter wirken in Chrome und lassen sich zurückstellen
  await nav('Privatsphäre'); await s.locator('#p-cookies').waitFor(); const n = await s.locator('[id^=p-]').count(); console.log('Schalter:', n);
  const cookie = () => s.evaluate(async () => (await chrome.privacy.websites.thirdPartyCookiesAllowed.get({})).value), vorher = await cookie();
  for (const x of await s.locator('[id^=p-]').all()) if (await x.isEnabled()) { const a = await x.isChecked(); if (!a) { await x.check(); await s.waitForTimeout(80); assert.ok(await x.isChecked()); } }
  assert.equal(await cookie(), false); await s.locator('#r-location').check(); await s.waitForTimeout(200); await bild('privat');
  assert.equal(await s.evaluate(async () => (await chrome.contentSettings.location.get({ primaryUrl: 'https://test.de/' })).setting), 'block');
  await nav('Privatsphäre'); await s.locator('#p-cookies:checked').waitFor(); await s.locator('#r-location:checked').waitFor(); await s.locator('#r-location').uncheck(); await s.locator('#p-cookies').uncheck(); await s.waitForTimeout(200);
  assert.equal(await cookie(), vorher); assert.notEqual(await s.evaluate(async () => (await chrome.contentSettings.location.get({ primaryUrl: 'https://test.de/' })).setting), 'block'); console.log('OK Privatsphäre');
  const an = () => s.evaluate(async () => (await chrome.management.getAll()).find(x => x.name === 'Testerweiterung')?.enabled);
  await nav('Autostart'); const sch = s.getByLabel(/Testerweiterung/); await sch.uncheck(); await s.waitForTimeout(300); assert.equal(await an(), false); await sch.check(); await s.waitForTimeout(300); assert.equal(await an(), true); await bild('autostart'); console.log('OK Autostart');
  await nav('Reparieren'); await klick('Ausschalten'); await s.getByRole('button', { name: 'Wieder einschalten' }).waitFor(); assert.equal(await an(), false); await klick('Wieder einschalten'); await s.getByRole('button', { name: 'Ausschalten' }).waitFor(); assert.equal(await an(), true); await bild('reparieren');
  await nav('Programme'); await s.getByText('darf alle Webseiten lesen').waitFor(); await bild('programme'); console.log('OK Programme und Reparieren');
  // Verlauf, Cookies und Downloads
  const w = await k.newPage(); await w.goto(url); await s.bringToFront();
  await s.evaluate(async u => { const i = await chrome.downloads.download({ url: u + '/datei' }); for (let n = 0; n < 50; n++) { if ((await chrome.downloads.search({ id: i }))[0].state === 'complete') return; await new Promise(r => setTimeout(r, 100)); } }, url);
  await nav('Aufräumen'); await klick('Anzeigen'); await s.locator('.rollen .datei').first().waitFor(); const f = await s.evaluate(async () => (await chrome.downloads.search({ state: 'complete' }))[0].filename); assert.ok(fs.existsSync(f)); await bild('raum');
  await klick('Alles auswählen'); await s.getByRole('button', { name: /^1 Datei löschen/ }).click(); await zu('Endgültig löschen'); await dlg.getByRole('heading', { name: '1 Datei gelöscht' }).waitFor(); assert.ok(!fs.existsSync(f)); await zu('Schließen'); console.log('OK Downloads löschen');
  assert.equal((await k.cookies(url)).length, 1); await klick('Auswahl löschen'); await zu('Löschen'); await dlg.getByRole('heading', { name: 'Aufgeräumt' }).waitFor(); await zu('Schließen'); assert.equal((await k.cookies(url)).length, 1);
  await s.locator('#c-cookies').check(); await klick('Auswahl löschen'); await zu('Löschen'); await dlg.getByRole('heading', { name: 'Aufgeräumt' }).waitFor(); await zu('Schließen'); assert.equal((await k.cookies(url)).length, 0); console.log('OK Chrome aufräumen, Cookies nur mit Haken');
  await nav('Sicherheit'); await klick('Prüfung starten'); await s.getByRole('button', { name: 'Noch einmal prüfen' }).waitFor({ timeout: 25000 }); await s.getByText('Erweiterungen aus fremder Quelle').waitFor(); await bild('sicherheit'); console.log('OK Sicherheit');
  await nav('Mein Gerät'); await s.waitForFunction(() => /\d+ %/.test(document.querySelector('.karte .wert').textContent)); await s.getByText('Bildpunkte').waitFor(); await bild('geraet'); console.log('OK Mein Gerät');
  await nav('Einstellungen'); await s.locator('#e-erinnern').check(); await s.waitForTimeout(200); assert.ok(await s.evaluate(() => chrome.alarms.get('sicherung'))); await s.locator('#e-erinnern').uncheck(); await s.waitForTimeout(200); assert.ok(!await s.evaluate(() => chrome.alarms.get('sicherung'))); await bild('einst'); console.log('OK Erinnerung');
  for (const x of await s.locator('nav button').allTextContents()) { await nav(x); assert.equal(await s.locator('h1').textContent(), x); }
  assert.deepEqual(fehler, []); console.log('Alles bestanden'); await k.close(); server.close(); fs.rmSync(t, { recursive: true });
})().catch(e => { console.error('FEHLER', e); process.exit(1); });
