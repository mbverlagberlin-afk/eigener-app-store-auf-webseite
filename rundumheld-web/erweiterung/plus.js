'use strict';
// Echte Funktionen der Erweiterung. Ersetzt Seiten aus app.js, die in der Web-App nur Anleitungen sind.
const meldung = (titel, f) => hinweis(titel, 'Chrome meldet: ' + (f.message || f));
const wahlschalter = (id, titel, text, an, tun, fest) => el('div', { class: 'punkt' }, el('label', { class: 'weit', for: id }, el('strong', {}, titel), el('span', { class: 'leise klein block' }, text)),
  el('input', { type: 'checkbox', class: 'schalter', id, checked: an, disabled: !!fest, onchange: async e => { const k = e.target, w = k.checked; try { await tun(w); } catch (f) { k.checked = !w; meldung('Das hat nicht geklappt', f); } } }));
// Lädt Inhalte nach und zeigt sie nur, solange die Seite noch offen ist
function nach(laden) { const z = el('div', {}, absatz('Wird gelesen …', 'leise')); laden().then(k => z.isConnected && z.replaceChildren(...[k].flat().filter(Boolean)), f => z.replaceChildren(absatz('Nicht lesbar: ' + f.message, 'leise'))); return z; }

/* ---------- Privatsphäre: echte Schalter ---------- */
const P = chrome.privacy;
// [id, Titel, Text, Einstellung, Wert, der die Privatsphäre schützt]
const SCHUTZ = [
  ['cookies', 'Cookies von Drittanbietern blockieren', 'Werbenetze können dich schlechter verfolgen. Klappt danach eine Anmeldung nicht, schalte es wieder aus.', P.websites.thirdPartyCookiesAllowed, false],
  ['themen', 'Keine Werbung nach Interessen', 'Chrome verrät Webseiten keine Themen aus deinem Verlauf.', P.websites.topicsEnabled, false],
  ['auktion', 'Keine Werbung durch besuchte Seiten', 'Webseiten können dir keine Werbung hinterherschicken.', P.websites.fledgeEnabled, false],
  ['messung', 'Werbung nicht messen lassen', 'Werbekunden erfahren nicht, ob eine Anzeige gewirkt hat.', P.websites.adMeasurementEnabled, false],
  ['ping', 'Klicks nicht nachverfolgen', 'Webseiten bekommen keine Meldung, welche Links du anklickst.', P.websites.hyperlinkAuditingEnabled, false],
  ['dnt', '„Nicht verfolgen“ mitsenden', 'Bittet Webseiten, dich nicht zu verfolgen. Nicht alle halten sich daran.', P.websites.doNotTrackEnabled, true],
  ['vorladen', 'Seiten nicht vorab laden', 'Chrome ruft keine Seiten auf, die du nur vielleicht öffnest.', P.network.networkPredictionEnabled, false],
  ['vorschlag', 'Eingaben nicht an die Suche senden', 'Was du oben tippst, geht erst mit Enter an die Suchmaschine.', P.services.searchSuggestEnabled, false],
  ['schreiben', 'Rechtschreibung nicht online prüfen', 'Deine Texte gehen nicht zur Prüfung an Google.', P.services.spellingServiceEnabled, false],
].filter(x => x[3]);
const RECHTE = [['notifications', 'Benachrichtigungen', 'Webseiten dürfen keine Meldungen schicken.'], ['location', 'Standort', 'Webseiten erfahren nicht, wo du bist.'], ['camera', 'Kamera', 'Auch Videoanrufe im Browser gehen dann nicht.'], ['microphone', 'Mikrofon', 'Auch Anrufe im Browser gehen dann nicht.']];
const darf = l => l === 'controllable_by_this_extension' || l === 'controlled_by_this_extension';
const BEISPIEL = { primaryUrl: 'https://example.com/' };
SEITEN.privat = () => [...kopf('Privatsphäre', 'Schalte ein, was Chrome für sich behalten soll. Du kannst alles wieder zurückstellen.'),
  feld('Chrome', nach(async () => (await Promise.all(SCHUTZ.map(async ([id, ti, te, s, gut]) => {
    try { const w = await s.get({}); return wahlschalter('p-' + id, ti, darf(w.levelOfControl) ? te : te + ' Diese Einstellung ist gesperrt.', w.value === gut, an => an ? s.set({ value: gut }) : s.clear({}), !darf(w.levelOfControl)); } catch { return null; }
  }))).filter(Boolean))),
  feld('Für alle Webseiten sperren', nach(async () => Promise.all(RECHTE.map(async ([id, ti, te]) => {
    const c = chrome.contentSettings[id], w = await c.get(BEISPIEL);
    return wahlschalter('r-' + id, ti, te, w.setting === 'block', an => an ? c.set({ primaryPattern: '<all_urls>', setting: 'block' }) : c.clear({}));
  })))),
  feld('Einzelne Webseiten', weg('Berechtigungen ansehen', 'Welche Seiten Kamera, Mikrofon und Standort nutzen dürfen.', 'chrome://settings/content'), weg('Kamera und Mikrofon für alle Apps', 'Gilt für das ganze Chromebook.', 'chrome://os-settings/osPrivacy/privacyHub')),
  el('div', { class: 'hinweis' }, absatz('Die Schalter gelten, solange Rundumheld installiert ist. Entfernst du es, stellt Chrome den alten Zustand wieder her.'))];

/* ---------- Erweiterungen: Autostart und Programme ---------- */
const ERWEITERUNG = ['extension'], istApp = x => !ERWEITERUNG.includes(x.type) && x.type !== 'theme';
const installiert = async () => (await chrome.management.getAll()).filter(x => x.id !== chrome.runtime.id && x.type !== 'theme').sort((a, b) => a.name.localeCompare(b.name, 'de'));
const ueberall = x => (x.hostPermissions || []).some(h => /^(<all_urls>|\*:\/\/\*\/|https?:\/\/\*\/)/.test(h));
SEITEN.autostart = () => [...kopf('Autostart', 'Diese Erweiterungen laufen mit, sobald Chrome offen ist. Weniger davon heißt: Dein Chromebook ist schneller.'),
  feld('Erweiterungen', nach(async () => {
    const l = (await installiert()).filter(x => !istApp(x));
    return l.length ? l.map(x => wahlschalter('a-' + x.id, x.name, (x.description || '').slice(0, 140) + (x.mayDisable ? '' : ' Lässt sich nicht ausschalten.'), x.enabled, an => chrome.management.setEnabled(x.id, an), !x.mayDisable || (!x.enabled && x.mayEnable === false))) : absatz('Außer Rundumheld ist keine Erweiterung installiert.', 'leise');
  })),
  absatz('Ausgeschaltete Erweiterungen bleiben erhalten und lassen sich jederzeit wieder einschalten.', 'klein leise'),
  feld('Chrome OS', weg('Apps beim Start', 'Lege fest, ob nach dem Anmelden die Apps vom letzten Mal wieder aufgehen.', 'chrome://os-settings/systemPreferences'))];
SEITEN.programme = () => [...kopf('Programme', 'Entfernen, was du nicht brauchst.'),
  feld('Erweiterungen und Chrome-Apps', nach(async () => {
    const l = await installiert();
    return l.length ? l.map(x => el('div', { class: 'punkt' }, el('div', { class: 'weit' }, el('strong', {}, x.name), absatz([istApp(x) ? 'App' : 'Erweiterung', 'Version ' + x.version, x.enabled ? '' : 'ausgeschaltet', ueberall(x) ? 'darf alle Webseiten lesen' : ''].filter(Boolean).join(', '), 'leise klein')),
      x.mayDisable ? knopf('Entfernen', async () => { try { await chrome.management.uninstall(x.id, { showConfirmDialog: true }); zeige(); } catch (f) { if (!/cancel/i.test(f.message)) meldung('Nicht entfernt', f); } }) : el('span', { class: 'leise klein' }, 'Vom System vorgegeben'))) : absatz('Außer Rundumheld ist nichts installiert.', 'leise');
  })),
  feld('Chrome OS', weg('Android-Apps und Web-Apps', 'App anklicken, dann „Deinstallieren“.', 'chrome://os-settings/app-management'), weg('Updates für Chrome OS', 'Klicke auf „Nach Updates suchen“.', 'chrome://os-settings/help'))];

/* ---------- Aufräumen: Chrome-Daten und Downloads ---------- */
const RAUM = [['cache', 'Zwischenspeicher', 'Bilder und Dateien von Webseiten. Alles wird bei Bedarf neu geladen.', 1, { cache: true, cacheStorage: true }], ['verlauf', 'Verlauf', 'Welche Webseiten du besucht hast.', 0, { history: true }], ['liste', 'Download-Liste', 'Nur die Liste. Die Dateien bleiben.', 0, { downloads: true }], ['formular', 'Formulareingaben', 'Texte, die Chrome beim Ausfüllen vorschlägt.', 0, { formData: true }], ['cookies', 'Cookies', 'Du wirst auf den meisten Webseiten abgemeldet.', 0, { cookies: true }]];
const raumWahl = new Set(RAUM.filter(x => x[3]).map(x => x[0]));
let raumZeit = 0, geladen = null; const geladenWahl = new Set();
async function chromeAufraeumen() {
  const w = RAUM.filter(x => raumWahl.has(x[0])); if (!w.length) return hinweis('Nichts ausgewählt', 'Hake zuerst an, was gelöscht werden soll.');
  if (!await frage('Daten in Chrome löschen?', [el('ul', {}, w.map(x => el('li', {}, x[1] + ': ' + x[2]))), absatz(raumZeit ? 'Gilt für die letzten ' + raumZeit + ' Tage.' : 'Gilt für die gesamte Zeit.'), absatz('Bist du in Chrome angemeldet, kann das auch auf deinen anderen Geräten gelten.')], 'Löschen', 'rot')) return;
  const p = fortschritt('Chrome wird aufgeräumt'); let f = null;
  try { await chrome.browsingData.remove({ since: raumZeit ? Date.now() - raumZeit * 864e5 : 0 }, Object.assign({}, ...w.map(x => x[4]))); } catch (x) { f = x; }
  p.zu(); if (f) return meldung('Das hat nicht geklappt', f);
  geladen = null; zeige(); hinweis('Aufgeräumt', w.map(x => x[1]).join(', ') + ' gelöscht.');
}
async function downloadsLesen() {
  await chrome.downloads.search({ limit: 1 }); // stößt in Chrome die Prüfung an, welche Dateien noch da sind
  await new Promise(r => setTimeout(r, 600));
  geladen = (await chrome.downloads.search({ state: 'complete', limit: 0 })).filter(d => d.exists && d.filename).sort((a, b) => b.fileSize - a.fileSize); geladenWahl.clear(); zeige();
}
async function downloadsLoeschen() {
  const l = geladen.filter(d => geladenWahl.has(d.id)); if (!l.length) return;
  const name = d => d.filename.split('/').pop();
  if (!await frage(dateien(l.length) + ' endgültig löschen?', [absatz('Das gibt ' + groesse(l.reduce((s, d) => s + d.fileSize, 0)) + ' frei. Es gibt keinen Papierkorb.'), el('ul', { class: 'klein' }, l.slice(0, 30).map(d => el('li', {}, name(d))), l.length > 30 ? el('li', {}, 'und ' + zahl(l.length - 30) + ' weitere') : null)], 'Endgültig löschen', 'rot')) return;
  const fehler = []; let n = 0;
  for (const d of l) try { await chrome.downloads.removeFile(d.id); n++; await chrome.downloads.erase({ id: d.id }); } catch (f) { fehler.push([name(d), f.message]); }
  await downloadsLesen(); hinweis(n ? dateien(n) + ' gelöscht' : 'Nichts gelöscht', ...(fehler.length ? [fehlerListe(fehler)] : ['Der Platz ist wieder frei.']));
}
function downloadFeld() {
  if (!geladen) return feld('Heruntergeladene Dateien', el('div', { class: 'reihe' }, absatz('Zeigt, was du mit Chrome heruntergeladen hast und was noch da ist. Den Ordner musst du dafür nicht öffnen.', 'weit'), knopf('Anzeigen', () => downloadsLesen().catch(f => meldung('Nicht lesbar', f)), 'haupt')));
  if (!geladen.length) return feld('Heruntergeladene Dateien', absatz('Keine heruntergeladenen Dateien gefunden. Chrome kennt nur Downloads, die noch in seiner Liste stehen.', 'leise'));
  const los = knopf('', downloadsLoeschen, 'b rot'), alleK = knopf('', () => { const alles = geladenWahl.size === geladen.length; geladenWahl.clear(); if (!alles) geladen.forEach(d => geladenWahl.add(d.id)); zeige(); });
  const male = () => { const s = geladen.filter(d => geladenWahl.has(d.id)); los.disabled = !s.length; los.textContent = s.length ? dateien(s.length) + ' löschen, ' + groesse(s.reduce((a, d) => a + d.fileSize, 0)) : 'Löschen'; alleK.textContent = s.length === geladen.length ? 'Nichts auswählen' : 'Alles auswählen'; };
  male();
  return feld('Heruntergeladene Dateien', el('div', { class: 'werkzeug' }, alleK, los), el('div', { class: 'rollen' }, geladen.slice(0, 500).map(d => { const t = d.filename.split('/'), n = t.pop(); return el('div', { class: 'datei' }, el('label', {}, el('input', { type: 'checkbox', checked: geladenWahl.has(d.id), onchange: e => { e.target.checked ? geladenWahl.add(d.id) : geladenWahl.delete(d.id); male(); } }), el('span', { class: 'n' }, el('b', {}, n), el('small', {}, t.pop() + ', ' + datum(new Date(d.startTime).getTime())))), el('span', { class: 'g' }, groesse(Math.max(0, d.fileSize)))); })), geladen.length > 500 ? absatz('Angezeigt werden die 500 größten.', 'klein leise') : null);
}
SEITEN.alle = () => [...kopf('Aufräumen', 'Schafft Platz in Chrome, bei deinen Downloads und in deinen Ordnern.'),
  feld('Daten von Chrome', RAUM.map(([id, ti, te]) => el('div', { class: 'punkt' }, el('input', { type: 'checkbox', class: 'kasten', id: 'c-' + id, checked: raumWahl.has(id), onchange: e => { e.target.checked ? raumWahl.add(id) : raumWahl.delete(id); } }), el('label', { class: 'weit', for: 'c-' + id }, el('strong', {}, ti), el('span', { class: 'leise klein block' }, te)))),
    el('div', { class: 'reihe', style: 'margin-top:14px' }, el('select', { 'aria-label': 'Zeitraum', onchange: e => { raumZeit = +e.target.value; } }, [[0, 'Gesamte Zeit'], [1, 'Letzter Tag'], [7, 'Letzte 7 Tage'], [28, 'Letzte 4 Wochen']].map(([v, t]) => el('option', { value: v, selected: v === raumZeit }, t))), knopf('Auswahl löschen', chromeAufraeumen, 'haupt'))),
  downloadFeld(),
  ...(quellen.length ? [el('h2', { style: 'margin:26px 0 12px' }, 'Deine geöffneten Ordner'), ...listenSeite().slice(2)] : [feld('Deine Ordner', absatz('Öffne einen Ordner, um darin auszuwählen und zu löschen.'), el('div', { class: 'reihe', style: 'margin-top:14px' }, knopf('Ordner öffnen', ordnerOeffnen), knopf('Einzelne Dateien öffnen', dateienOeffnen)))])];

/* ---------- Sicherheit: echte Prüfung ---------- */
let sicher = lies('sicher', null);
async function sicherheitPruefen() {
  const l = [], sb = P.services.safeBrowsingEnabled, w = await sb.get({});
  l.push(w.value ? ['gut', 'Schutz vor gefährlichen Webseiten', 'Safe Browsing ist eingeschaltet.'] : ['schlecht', 'Schutz vor gefährlichen Webseiten', 'Safe Browsing ist ausgeschaltet.', darf(w.levelOfControl) ? 'sb' : 'chrome://settings/security']);
  const an = (await installiert()).filter(x => x.enabled && !istApp(x)), fremd = an.filter(x => ['development', 'sideload', 'other'].includes(x.installType)), viel = an.filter(ueberall);
  l.push(fremd.length ? ['warn', 'Erweiterungen aus fremder Quelle', fremd.map(x => x.name).join(', ') + '. Behalte sie nur, wenn du sie selbst installiert hast.', 'programme'] : ['gut', 'Erweiterungen aus fremder Quelle', 'Keine gefunden.']);
  l.push(viel.length > 5 ? ['warn', 'Zugriff auf alle Webseiten', viel.length + ' Erweiterungen dürfen alles mitlesen: ' + viel.map(x => x.name).join(', '), 'programme'] : ['gut', 'Zugriff auf alle Webseiten', viel.length ? 'Nur ' + viel.length + ' von ' + an.length + ' Erweiterungen: ' + viel.map(x => x.name).join(', ') : 'Keine Erweiterung darf alles mitlesen.']);
  const pop = await chrome.contentSettings.popups.get(BEISPIEL);
  l.push(pop.setting === 'block' ? ['gut', 'Aufspringende Fenster', 'Sind blockiert.'] : ['warn', 'Aufspringende Fenster', 'Webseiten dürfen von selbst Fenster öffnen.', 'chrome://settings/content/popups']);
  sicher = { zeit: Date.now(), l }; schreibe('sicher', sicher);
  await versionPruefen();
}
stand = () => {
  if (!sicher) return { punkte: null, offen: 0 };
  const l = [...sicher.l.map(x => x[0]), ...(version && version.art !== 'läuft' ? [version.art] : []), ...SICHER.filter(x => x[0] !== 'surfen').map(x => haken[x[0]] ? 'gut' : 'warn')], gut = l.filter(x => x === 'gut').length;
  return { punkte: Math.round(100 * gut / l.length), offen: l.length - gut };
};
SEITEN.sicherheit = () => {
  const st = stand(), laeuft = version?.art === 'läuft';
  const tun = z => !z ? null : z === 'sb' ? knopf('Einschalten', async () => { try { await P.services.safeBrowsingEnabled.set({ value: true }); await sicherheitPruefen(); } catch (f) { meldung('Das hat nicht geklappt', f); } }) : z === 'programme' ? knopf('Ansehen', () => gehe('programme')) : adresse(z);
  const los = knopf(laeuft ? 'Prüfung läuft …' : sicher ? 'Noch einmal prüfen' : 'Prüfung starten', () => sicherheitPruefen().catch(f => meldung('Prüfung abgebrochen', f)), sicher ? 'b' : 'haupt'); los.disabled = laeuft;
  return [...kopf('Sicherheit', 'Prüft Webseitenschutz, Erweiterungen und deine Chrome-Version.'),
    el('section', { class: 'feld held' }, ring(st.punkte), el('div', {}, el('h2', {}, st.punkte === null ? 'Noch nicht geprüft' : st.punkte >= 80 ? 'Dein Chromebook ist gut geschützt' : 'Hier geht noch etwas'), absatz(sicher ? 'Geprüft: ' + datum(sicher.zeit) : 'Für die Version fragt Rundumheld bei Google nach. Dabei sieht Google deine IP-Adresse.', 'leise'), el('div', { class: 'reihe' }, los))),
    sicher ? feld('Geprüft', [...sicher.l].sort((a, b) => (a[0] === 'gut') - (b[0] === 'gut')).map(([a, ti, te, z]) => punkt(a, ti, te, tun(z))), version && !laeuft ? punkt(version.art, 'Chrome-Version', version.text, version.art === 'warn' ? adresse('chrome://os-settings/help') : null) : null) : null,
    feld('Bitte selbst ansehen', absatz('Das darf keine Erweiterung lesen. ' + SO, 'leise klein'), SICHER.filter(x => x[0] !== 'surfen').map(hakenZeile)),
    el('div', { class: 'hinweis' }, absatz('Virenschutz und Firewall sind in Chrome OS fest eingebaut. Du musst sie nicht einschalten.'))];
};

/* ---------- Reparieren ---------- */
async function seiteReparieren() {
  const f = el('input', { type: 'text', placeholder: 'zum Beispiel oneberlinmedia.de', 'aria-label': 'Adresse der Webseite', id: 'seite' });
  if (!await frage('Welche Webseite klemmt?', [f, absatz('Löscht nur die Daten dieser Webseite in Chrome. Du musst dich dort neu anmelden.')], 'Zurücksetzen')) return;
  let h; try { h = new URL(/^https?:/.test(f.value.trim()) ? f.value.trim() : 'https://' + f.value.trim()).hostname; if (!h.includes('.')) throw 0; } catch { return hinweis('Adresse nicht erkannt', 'Gib zum Beispiel „oneberlinmedia.de“ ein.'); }
  const namen = [...new Set([h, h.startsWith('www.') ? h.slice(4) : 'www.' + h])];
  try { await chrome.browsingData.remove({ origins: namen.flatMap(n => ['https://' + n, 'http://' + n]) }, { cache: true, cacheStorage: true, cookies: true, indexedDB: true, localStorage: true, serviceWorkers: true }); hinweis('Zurückgesetzt', 'Lade ' + h + ' jetzt neu.'); } catch (x) { meldung('Das hat nicht geklappt', x); }
}
async function pause() {
  const vorher = lies('pause', null);
  try {
    if (vorher) { const da = new Set((await installiert()).map(x => x.id)); for (const id of vorher) if (da.has(id)) await chrome.management.setEnabled(id, true); localStorage.removeItem('pause'); }
    else { const l = (await installiert()).filter(x => x.enabled && !istApp(x) && x.mayDisable); if (!l.length) return hinweis('Nichts auszuschalten', 'Außer Rundumheld läuft keine Erweiterung.'); schreibe('pause', l.map(x => x.id)); for (const x of l) await chrome.management.setEnabled(x.id, false); }
  } catch (f) { await meldung('Nicht alles umgeschaltet', f); }
  zeige();
}
SEITEN.reparieren = () => { const aus = lies('pause', null); return [...kopf('Reparieren', 'Hilft bei typischen Problemen. Fang oben an, unten stehen die stärkeren Mittel.'),
  feld('Mit einem Klick',
    weg('Kein Internet', 'Testet deine Verbindung.', '', knopf('Starten', () => { gehe('netz'); netzTest(); })),
    weg('Eine Webseite klemmt', 'Setzt nur diese eine Webseite zurück.', '', knopf('Starten', seiteReparieren)),
    weg('Viele Webseiten klemmen', 'Leert den Zwischenspeicher. Du bleibst überall angemeldet.', '', knopf('Starten', async e => { const k = e.target; k.disabled = true; k.textContent = 'Läuft …'; try { await chrome.browsingData.remove({ since: 0 }, { cache: true }); await hinweis('Erledigt', 'Der Zwischenspeicher ist leer. Lade die Webseiten neu.'); } catch (f) { await meldung('Das hat nicht geklappt', f); } zeige(); })),
    weg('Chrome ist langsam oder zeigt Werbung', aus ? aus.length + ' Erweiterungen sind aus. Ist es jetzt besser, liegt es an einer davon.' : 'Schaltet alle anderen Erweiterungen aus, damit du siehst, ob es an einer liegt.', '', knopf(aus ? 'Wieder einschalten' : 'Ausschalten', pause))),
  feld('In Chrome OS', weg('Eine App reagiert nicht', 'Drücke Suchtaste und Esc. Im Task-Manager beendest du die App.'), weg('Bauteile prüfen', 'Testet Akku, Speicher und Prozessor.', 'chrome://diagnostics'), weg('Chrome zurücksetzen', 'Setzt Startseite und Suchmaschine zurück und schaltet Erweiterungen aus. Lesezeichen und Passwörter bleiben.', 'chrome://settings/resetProfileSettings')),
  el('div', { class: 'hinweis gelb' }, absatz('Das letzte Mittel ist „Powerwash“ in den Einstellungen von Chrome OS. Dabei werden alle Dateien auf dem Gerät gelöscht. Sichere sie vorher.'), el('div', { class: 'reihe', style: 'margin-top:10px' }, knopf('Zur Sicherung', () => gehe('sicherung'))))]; };

/* ---------- Mein Gerät: echte Werte ---------- */
SEITEN.geraet = () => {
  const cpu = wertKarte('Prozessor', '–', ' ', 0), ram = wertKarte('Arbeitsspeicher', '–', ' ', 0), akkuPlatz = el('div', { class: 'karte' }, el('h2', {}, 'Akku'), el('span', { class: 'wert' }, '–')), karten = el('div', { class: 'karten' }, cpu, ram, akkuPlatz);
  const setzeK = (k, w, t, a) => { k.children[1].textContent = w; k.children[2].textContent = t; const i = k.querySelector('i'); i.style.width = a * 100 + '%'; i.style.background = a > .9 ? '#b3261e' : '#0f8a5f'; };
  let vor = null;
  const mess = async () => {
    const [c, m] = await Promise.all([chrome.system.cpu.getInfo(), chrome.system.memory.getInfo()]);
    const s = c.processors.reduce((a, p) => [a[0] + p.usage.total, a[1] + p.usage.idle], [0, 0]);
    if (vor && s[0] > vor[0]) { const a = 1 - (s[1] - vor[1]) / (s[0] - vor[0]), t = c.temperatures?.length ? Math.round(Math.max(...c.temperatures)) + ' °C' : ''; setzeK(cpu, Math.round(a * 100) + ' %', [t, a > .9 ? 'Stark belastet' : 'Läuft gut'].filter(Boolean).join(', '), a); }
    vor = s; const b = m.capacity - m.availableCapacity; setzeK(ram, groesse(b) + ' von ' + groesse(m.capacity), b / m.capacity > .9 ? 'Schließ Tabs, die du nicht brauchst' : 'Genug frei', b / m.capacity);
  };
  const uhr = setInterval(() => mess().catch(() => {}), 1500); mess().catch(() => {}); setTimeout(() => mess().catch(() => {}), 400);
  messer = { disconnect: () => clearInterval(uhr) };
  const laufwerke = feld('Laufwerke', nach(async () => { const l = await chrome.system.storage.getInfo(); return l.length ? l.map(d => el('div', { class: 'punkt' }, el('div', { class: 'weit' }, el('strong', {}, d.name || 'Laufwerk'), absatz((d.type === 'removable' ? 'USB-Stick oder Karte' : 'Eingebaut') + ', ' + groesse(d.capacity), 'leise klein')), d.type === 'removable' ? knopf('Auswerfen', async () => { const r = await chrome.system.storage.ejectDevice(d.id); zeige(); hinweis(r === 'success' ? 'Du kannst ihn abziehen' : 'Nicht ausgeworfen', r === 'success' ? 'Der USB-Stick ist sicher getrennt.' : r === 'in_use' ? 'Er wird gerade noch benutzt.' : 'Wirf ihn bitte in der App „Dateien“ aus.'); }) : null)) : absatz('Chrome nennt hier keine Laufwerke.', 'leise'); }), weg('Freier Speicher', 'Zeigt, wie viel Platz noch frei ist.', 'chrome://os-settings/storage'));
  const info = nach(async () => {
    const [g, c, m] = await Promise.all([geraetLesen(), chrome.system.cpu.getInfo(), chrome.system.memory.getInfo()]), a = g.akku;
    const mit = a && !(a.charging && a.level === 1 && a.chargingTime === 0), h = a && isFinite(a.dischargingTime) ? ', reicht noch etwa ' + (a.dischargingTime / 3600).toLocaleString('de-DE', { maximumFractionDigits: 1 }) + ' Stunden' : '';
    akkuPlatz.replaceWith(mit ? wertKarte('Akku', Math.round(a.level * 100) + ' %', a.charging ? 'Wird geladen' : 'Läuft auf Akku' + h, a.level) : wertKarte('Akku', a ? 'Voll am Netz' : 'Nicht erkannt', a ? 'Oder das Gerät hat keinen Akku' : ''));
    const z = g.angaben.map(([k, w]) => k === 'Prozessor' ? [k, c.modelName + ', ' + c.numOfProcessors + ' Kerne'] : [k, w]).concat([['Arbeitsspeicher', groesse(m.capacity)]]);
    const kopieren = knopf('Angaben kopieren', async () => { await navigator.clipboard.writeText(z.map(x => x.join(': ')).join('\n')); kopieren.textContent = 'Kopiert'; });
    return [el('dl', {}, z.flatMap(([x, y]) => [el('dt', {}, x), el('dd', {}, y)])), el('div', { class: 'reihe', style: 'margin-top:16px' }, kopieren, knopf('Bericht drucken oder als PDF', () => print()))];
  });
  return [...kopf('Mein Gerät', 'Auslastung, Ausstattung und Laufwerke.'), karten, laufwerke, feld('Ausstattung', info)];
};

/* ---------- Einstellungen: Erinnerung läuft auch, wenn Rundumheld zu ist ---------- */
const wecker = an => an ? chrome.alarms.create('sicherung', { delayInMinutes: 60, periodInMinutes: 1440 }) : chrome.alarms.clear('sicherung');
SEITEN.einstellungen = () => {
  const l = einstellungenSeite(), k = l.find(x => x.querySelector?.('#e-erinnern')).querySelector('#e-erinnern'), alt = k.onchange;
  k.onchange = e => { alt(e); wecker(e.target.checked); };
  k.parentElement.querySelector('.leise').textContent = 'Du bekommst eine Meldung, sobald Chrome offen ist und die letzte Sicherung eine Woche her ist.';
  l.splice(3, 1, feld('', el('strong', {}, 'Rundumheld ' + chrome.runtime.getManifest().version), absatz('Als Chrome-Erweiterung installiert.', 'leise klein')));
  return l;
};
$('#version').textContent = chrome.runtime.getManifest().version;
if (letzte()) chrome.storage.local.set({ gesichert: letzte().zeit });
zeige();
