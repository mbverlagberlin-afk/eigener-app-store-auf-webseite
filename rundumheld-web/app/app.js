'use strict';
const VERSION = '1.2.0';
// Dieselben Dateien laufen als Web-App und als Chrome-Erweiterung. Was nur die Erweiterung darf, steht in erweiterung/plus.js.
const ERW = location.protocol === 'chrome-extension:';
const SEITE = 200, STUECK = 8 * 1024 * 1024;
const $ = s => document.querySelector(s);
const ARTEN = {
  Bilder: 'jpg jpeg png gif webp heic heif bmp svg avif tif tiff raw dng',
  Videos: 'mp4 mov mkv webm avi m4v 3gp mpg mpeg',
  Musik: 'mp3 m4a wav ogg opus flac aac wma',
  Dokumente: 'pdf doc docx odt txt rtf xls xlsx ods csv ppt pptx odp epub md',
  'Archive und Programme': 'zip rar 7z tar gz tgz xz iso img bin apk deb exe msi dmg crx',
};
const artVon = name => {
  const e = name.includes('.') ? name.split('.').pop().toLowerCase() : '';
  return Object.keys(ARTEN).find(a => ARTEN[a].split(' ').includes(e)) || 'Sonstiges';
};
const zahl = n => n.toLocaleString('de-DE');
const dateien = n => n === 1 ? '1 Datei' : zahl(n) + ' Dateien';
function groesse(b) {
  const e = ['Byte', 'KB', 'MB', 'GB', 'TB']; let i = 0;
  while (b >= 1000 && i < 4) { b /= 1024; i++; }
  return b.toLocaleString('de-DE', { maximumFractionDigits: i && b < 100 ? 1 : 0 }) + ' ' + e[i];
}
const summe = l => l.reduce((s, d) => s + d.size, 0);
const datum = t => new Date(t).toLocaleString('de-DE', { dateStyle: 'medium', timeStyle: 'short' });

// Bausteine: Texte kommen immer als Text in die Seite, nie als HTML
function el(art, eig = {}, ...kinder) {
  const e = document.createElement(art);
  for (const [k, v] of Object.entries(eig)) {
    if (k === 'class') e.className = v; else if (k.startsWith('on')) e[k] = v;
    else if (k in e && k !== 'list') e[k] = v; else e.setAttribute(k, v);
  }
  e.append(...kinder.flat().filter(k => k !== null && k !== undefined));
  return e;
}
function svg(inhalt, klasse = 'icon', feld = '0 0 24 24') {
  const e = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  e.setAttribute('viewBox', feld); e.setAttribute('class', klasse); e.setAttribute('aria-hidden', 'true');
  e.innerHTML = inhalt; // nur feste Zeichnungen und Zahlen aus diesem Programm
  return e;
}
const kopf = (titel, vor) => [el('h1', {}, titel), absatz(vor, 'vor')];
const feld = (titel, ...k) => el('section', { class: 'feld' }, titel ? el('h2', {}, titel) : null, ...k);
const knopf = (text, tun, art = 'b') => el('button', { type: 'button', class: art, onclick: tun }, text);

// Liniensymbole wie in der Windows-Version
const SYMBOLE = {
  shield: '<path d="M12 3 5 6v5c0 4.6 3 8.3 7 10 4-1.7 7-5.4 7-10V6z"/><path d="m9 12 2.2 2.2L15.2 10"/>',
  scan: '<circle cx="11" cy="11" r="6.5"/><path d="m16 16 4.5 4.5"/>',
  eye: '<path d="M3 3l18 18M10 6.2A9 9 0 0 1 21 12a13 13 0 0 1-2.2 3M6.2 7.5A13 13 0 0 0 3 12c1.7 3.5 5 6 9 6 1.3 0 2.6-.3 3.7-.8"/><path d="M10 10a2.8 2.8 0 0 0 4 4"/>',
  rocket: '<path d="M13 3 5 13h6l-1 8 9-11h-6z"/>',
  apps: '<rect x="4" y="4" width="6.5" height="6.5" rx="1.5"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.5"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.5"/><path d="M16.75 13.5v6.5M13.5 16.75H20"/>',
  wrench: '<path d="M20 7.5a5 5 0 0 1-6.7 4.7L7 18.5a2 2 0 0 1-2.8-2.8l6.3-6.3A5 5 0 0 1 16.5 4L14 6.5l.5 3 3 .5z"/>',
  phone: '<rect x="7" y="3" width="10" height="18" rx="2.5"/><path d="M11 18h2"/>',
  settings: '<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="9" cy="17" r="2"/>',
  home: '<path d="M4 11 12 4l8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z"/>',
  clean: '<path d="M5 7h14M10 7V4h4v3M7 7l1 13h8l1-13M10.5 11v5M13.5 11v5"/>',
  save: '<path d="M4 12a8 8 0 1 0 2.5-5.8M4 4v4.5h4.5"/><path d="M12 8v4.5l3 1.8"/>',
  files: '<rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"/>',
  key: '<circle cx="8" cy="15" r="4"/><path d="m11 12 8.5-8.5M16 7l3 3"/>',
  pc: '<rect x="3" y="4" width="18" height="12" rx="2"/><path d="M9 20h6M12 16v4"/>',
  wifi: '<path d="M3 9.5a13 13 0 0 1 18 0M6.2 13a8.5 8.5 0 0 1 11.6 0M9.3 16.3a4 4 0 0 1 5.4 0"/><path d="M12 19.5v.01"/>',
};
const NAV = [
  ['', [['start', 'home', 'Übersicht']]],
  ['Schützen', [['sicherheit', 'shield', 'Sicherheit'], ['pruefung', 'scan', 'Dateiprüfung'], ['privat', 'eye', 'Privatsphäre'], ['passwort', 'key', 'Passwörter']]],
  ['Pflegen', [['alle', 'clean', 'Aufräumen'], ['autostart', 'rocket', 'Autostart'], ['programme', 'apps', 'Programme'], ['reparieren', 'wrench', 'Reparieren']]],
  ['Dateien', [['handy', 'phone', 'Daten vom Handy'], ['sicherung', 'save', 'Sicherung'], ['doppelt', 'files', 'Doppelt und groß']]],
  ['Gerät', [['geraet', 'pc', 'Mein Gerät'], ['netz', 'wifi', 'Netzwerk'], ['einstellungen', 'settings', 'Einstellungen']]],
];
const lies = (k, sonst) => { try { return JSON.parse(localStorage.getItem(k)) ?? sonst; } catch { return sonst; } };
const schreibe = (k, w) => localStorage.setItem(k, JSON.stringify(w));
const einst = { gross: 50, merken: true, erinnern: false, ...lies('einstellungen', {}) };
const setze = (k, w) => { einst[k] = w; schreibe('einstellungen', einst); };
const grenze = () => einst.gross * 1024 * 1024;

let quellen = [];           // { h: Ordner oder Datei, ordner: bool }
let alle = [];              // alle gefundenen Dateien
let gewaehlt = new Set();
let seite = 'start', art = '', suche = '', sortierung = 'groesse', gezeigt = SEITE;
let gruppen = null;         // doppelte Dateien, null = noch nicht gesucht
let verdacht = null, pflege = null, version = null;
let versteckt = 0, unlesbar = 0, arbeitet = false, gemerkte = [];

/* ---------- Speicher für zuletzt geöffnete Ordner ---------- */
function lager(tun) {
  return new Promise((ja, nein) => {
    const o = indexedDB.open('rundumheld', 1);
    o.onupgradeneeded = () => o.result.createObjectStore('ordner');
    o.onerror = () => nein(o.error);
    o.onsuccess = () => { const r = tun(o.result.transaction('ordner', 'readwrite').objectStore('ordner')); r.onsuccess = () => { ja(r.result); o.result.close(); }; r.onerror = () => { nein(r.error); o.result.close(); }; };
  });
}
const merke = () => einst.merken && lager(s => s.put(quellen.filter(q => q.ordner).map(q => q.h), 'zuletzt')).catch(() => {});

/* ---------- Dialoge ---------- */
const dialog = $('#dialog');
function frage(titel, inhalt, ja, artJa = 'haupt') {
  return new Promise(fertig => {
    let wert = false;
    const nein = knopf(ja ? 'Abbrechen' : 'Schließen', () => dialog.close());
    dialog.replaceChildren(el('h2', {}, titel), ...inhalt, el('div', { class: 'reihe' }, nein, ja ? knopf(ja, () => { wert = true; dialog.close(); }, artJa) : null));
    dialog.oncancel = null;
    dialog.onclose = () => { if (!dialog.open) fertig(wert); };
    dialog.showModal(); nein.focus();
  });
}
const absatz = (t, k = '') => el('p', { class: k }, t);
const hinweis = (titel, ...texte) => frage(titel, texte.map(t => typeof t === 'string' ? absatz(t) : t));
function fortschritt(titel) {
  let halt = false;
  const text = absatz('Einen Moment …'), balken = el('progress', { max: 1 });
  dialog.replaceChildren(el('h2', {}, titel), text, balken, el('div', { class: 'reihe' }, knopf('Anhalten', () => { halt = true; })));
  dialog.oncancel = e => { e.preventDefault(); halt = true; };
  dialog.onclose = null;
  dialog.showModal(); arbeitet = true;
  let zuletzt = 0;
  return {
    get halt() { return halt; },
    zeige(t, anteil) { const n = performance.now(); if (n - zuletzt < 80) return; zuletzt = n; text.textContent = t; if (anteil !== undefined) balken.value = anteil; },
    zu() { arbeitet = false; dialog.oncancel = null; if (dialog.open) dialog.close(); },
  };
}
function fehlerText(f) {
  if (f.name === 'QuotaExceededError') return 'Der Speicher am Ziel ist voll.';
  if (f.name === 'NotFoundError') return 'Nicht mehr da.';
  if (f.name === 'NotAllowedError') return 'Chrome hat keinen Zugriff erlaubt.';
  if (f.name === 'NoModificationAllowedError') return 'Die Datei ist gerade in Benutzung oder schreibgeschützt.';
  return f.eigen || 'Hat nicht geklappt (' + f.name + ').';
}
const eigen = t => Object.assign(new Error(t), { eigen: t });
const fehlerListe = l => el('ul', {}, l.slice(0, 50).map(([n, t]) => el('li', {}, n + ': ' + t)));

/* ---------- Öffnen und Einlesen ---------- */
// Dieselbe Datei darf nie zweimal in der Liste stehen, sonst sähe sie wie eine Kopie aus.
async function dazu(h, ordner) {
  for (const q of quellen) {
    if (q.ordner ? await q.h.resolve(h) : !ordner && await q.h.isSameEntry(h)) return false;
  }
  if (ordner) {
    const bleibt = [];
    for (const q of quellen) if (!await h.resolve(q.h)) bleibt.push(q);
    quellen = bleibt;
  }
  quellen.push({ h, ordner });
  return true;
}
async function ordnerOeffnen() {
  let h;
  try { h = await showDirectoryPicker({ id: 'ordner', mode: 'readwrite' }); }
  catch (f) { if (f.name !== 'AbortError') await hinweis('Der Ordner lässt sich nicht öffnen', fehlerText(f)); return; }
  if (!await dazu(h, true)) return hinweis('Schon geöffnet', 'Der Ordner „' + h.name + '“ ist schon in deiner Übersicht enthalten.');
  merke(); await einlesen();
}
async function dateienOeffnen() {
  let l;
  try { l = await showOpenFilePicker({ id: 'dateien', multiple: true }); }
  catch (f) { if (f.name !== 'AbortError') await hinweis('Die Dateien lassen sich nicht öffnen', fehlerText(f)); return; }
  for (const h of l) await dazu(h, false);
  await einlesen();
}
async function wiederOeffnen() {
  const l = await Promise.all(gemerkte.map(h => h.requestPermission({ mode: 'readwrite' }).then(r => r === 'granted' ? h : null, () => null)));
  for (const h of l) if (h) await dazu(h, true);
  if (quellen.length) await einlesen();
}
async function einlesen() {
  const p = fortschritt('Dateien werden eingelesen');
  const neu = []; versteckt = 0; unlesbar = 0; gewaehlt.clear(); gruppen = null; verdacht = null; pflege = null;
  async function hinein(h, eltern, pfad, q) {
    try { const f = await h.getFile(); neu.push({ h, eltern, q, name: h.name, pfad, size: f.size, zeit: f.lastModified, art: artVon(h.name) }); p.zeige(dateien(neu.length) + ' gefunden'); }
    catch { unlesbar++; }
  }
  async function gehe(dir, pfad, q) {
    const unter = []; let warten = [];
    try {
      for await (const h of dir.values()) {
        if (p.halt) return;
        if (h.name.startsWith('.')) { versteckt++; continue; }
        if (h.kind === 'directory') unter.push(h);
        else { warten.push(hinein(h, dir, pfad, q)); if (warten.length >= 32) { await Promise.all(warten); warten = []; } }
      }
    } catch { unlesbar++; }
    await Promise.all(warten);
    for (const u of unter) { if (p.halt) return; await gehe(u, pfad + '/' + u.name, q); }
  }
  for (const q of quellen) { if (q.ordner) await gehe(q.h, q.h.name, q); else await hinein(q.h, null, '', q); }
  const halt = p.halt; p.zu(); alle = neu;
  zeige();
  if (halt) await hinweis('Angehalten', 'Die Liste ist nicht vollständig. Über „Neu einlesen“ kannst du von vorn beginnen.');
}

/* ---------- Doppelte Dateien: gleicher Inhalt, nicht nur gleicher Name ---------- */
const hex = b => Array.from(new Uint8Array(b), x => x.toString(16).padStart(2, '0')).join('');
async function abdruck(f, p, weiter) {
  const teile = [];
  for (let i = 0; i < f.size; i += STUECK) {
    if (p && p.halt) return null;
    const b = await f.slice(i, i + STUECK).arrayBuffer();
    teile.push(new Uint8Array(await crypto.subtle.digest('SHA-256', b)));
    if (weiter) weiter(b.byteLength);
  }
  return hex(await crypto.subtle.digest('SHA-256', await new Blob(teile).arrayBuffer()));
}
function sammle(l, schluessel) {
  const m = new Map();
  for (const d of l) { const k = schluessel(d); if (k === null) continue; if (!m.has(k)) m.set(k, []); m.get(k).push(d); }
  return [...m.values()].filter(g => g.length > 1);
}
async function unveraendert(d) {
  const f = await d.h.getFile();
  if (f.size !== d.size || f.lastModified !== d.zeit) throw eigen('Wurde inzwischen geändert. Bitte neu einlesen.');
  return f;
}
async function sucheDoppelte() {
  const p = fortschritt('Doppelte Dateien werden gesucht');
  const fehler = [];
  const lies = async (l, feld, machen) => { for (const d of l) { if (p.halt) return; if (d[feld] === undefined) { try { d[feld] = await machen(await unveraendert(d), d); } catch { d[feld] = null; fehler.push(d); } } } };
  let kand = sammle(alle.filter(d => d.size > 0), d => d.size).flat();
  await lies(kand, 'anfang', async f => { p.zeige('Vergleiche ' + f.name); return hex(await crypto.subtle.digest('SHA-256', await f.slice(0, 65536).arrayBuffer())); });
  if (!p.halt) {
    kand = sammle(kand, d => d.anfang ? d.size + d.anfang : null).flat();
    const ganz = summe(kand); let fertig = 0;
    await lies(kand, 'ganz', async (f, d) => { const a = await abdruck(f, p, n => { fertig += n; p.zeige('Vergleiche ' + d.name, fertig / ganz); }); return a === null ? undefined : a; });
  }
  const halt = p.halt; p.zu();
  if (halt) { zeige(); return; }
  gruppen = sammle(kand, d => d.ganz ? d.size + d.ganz : null).map(g => g.sort((a, b) => a.zeit - b.zeit)).sort((a, b) => b[0].size * (b.length - 1) - a[0].size * (a.length - 1));
  zeige();
  if (fehler.length) await hinweis('Nicht alles verglichen', dateien(fehler.length) + ' konnte ich nicht lesen. Sie fehlen in der Liste.');
}

/* ---------- Löschen ---------- */
async function loesche() {
  const l = [...gewaehlt]; if (!l.length) return;
  const ohne = l.filter(d => !d.gesichert).length;
  const ok = await frage(dateien(l.length) + ' endgültig löschen?', [
    absatz('Das gibt ' + groesse(summe(l)) + ' frei. Es gibt keinen Papierkorb, du kannst das nicht rückgängig machen.'),
    ohne ? absatz(ohne === l.length ? 'Du hast ' + (l.length === 1 ? 'sie' : 'diese Dateien') + ' hier noch nicht auf einen USB-Stick gesichert.' : dateien(ohne) + ' davon hast du hier noch nicht gesichert.') : absatz('Alle sind gesichert und geprüft.'),
    el('ul', { class: 'klein' }, l.slice(0, 30).map(d => el('li', {}, d.name)), l.length > 30 ? el('li', {}, 'und ' + zahl(l.length - 30) + ' weitere') : null),
  ], 'Endgültig löschen', 'rot');
  if (!ok) return;
  // Nur bei einzeln geöffneten Dateien fragt Chrome noch einmal nach
  const rechte = [...new Set(l.map(d => d.q.h))];
  await Promise.all(rechte.map(h => h.requestPermission({ mode: 'readwrite' }).catch(() => {})));
  const p = fortschritt('Dateien werden gelöscht');
  const weg = new Set(), fehler = [];
  const original = new Map();
  if (seite === 'doppelt' && gruppen) for (const g of gruppen) for (const d of g.slice(1)) original.set(d, g[0]);
  for (const [i, d] of l.entries()) {
    if (p.halt) break;
    p.zeige(zahl(i + 1) + ' von ' + zahl(l.length) + ': ' + d.name, i / l.length);
    try {
      await unveraendert(d);
      if (original.has(d)) await unveraendert(original.get(d)).catch(() => { throw eigen('Das Original fehlt oder wurde geändert, deshalb bleibt die Kopie.'); });
      if (d.eltern) await d.eltern.removeEntry(d.name); else await d.h.remove();
      weg.add(d);
    } catch (f) { fehler.push([d.name, fehlerText(f)]); }
  }
  p.zu();
  alle = alle.filter(d => !weg.has(d));
  quellen = quellen.filter(q => q.ordner || !l.some(d => weg.has(d) && d.q === q));
  if (gruppen) gruppen = gruppen.map(g => g.filter(d => !weg.has(d))).filter(g => g.length > 1);
  if (verdacht) verdacht = verdacht.filter(d => !weg.has(d));
  pflege = null; gewaehlt.clear(); zeige();
  await hinweis(weg.size ? dateien(weg.size) + ' gelöscht' : 'Nichts gelöscht', weg.size ? groesse(summe([...weg])) + ' sind jetzt frei.' : 'Alle Dateien sind noch da.', ...(fehler.length ? [absatz(dateien(fehler.length) + ' nicht gelöscht:'), fehlerListe(fehler)] : []));
}

/* ---------- Sichern: kopieren, zurücklesen, vergleichen ---------- */
const sauber = n => n.replace(/[<>:"\/\\|?*\u0000-\u001f]/g, '_').replace(/[. ]+$/, '_') || '_';
async function sichere(l) {
  if (!l.length) return;
  let ziel;
  try { ziel = await showDirectoryPicker({ id: 'ziel', mode: 'readwrite' }); }
  catch (f) { if (f.name !== 'AbortError') await hinweis('Das Ziel lässt sich nicht öffnen', fehlerText(f)); return; }
  for (const q of quellen) if (q.ordner && await q.h.resolve(ziel)) return hinweis('Bitte ein anderes Ziel wählen', 'Dieses Ziel liegt in einem Ordner, den du gerade aufräumst. Wähle am besten deinen USB-Stick.');
  const j = new Date(), z = n => String(n).padStart(2, '0');
  const name = `Rundumheld-Sicherung ${j.getFullYear()}-${z(j.getMonth() + 1)}-${z(j.getDate())} ${z(j.getHours())}-${z(j.getMinutes())}-${z(j.getSeconds())}`;
  const p = fortschritt('Dateien werden gesichert');
  const gesamt = summe(l) * 2 || 1; let fertig = 0; const fehler = [], gut = [], belegt = new Set();
  let voll = false;
  try {
    const basis = await ziel.getDirectoryHandle(name, { create: true });
    for (const d of l) {
      if (p.halt || voll) break;
      const weiter = n => { fertig += n; p.zeige(d.name, fertig / gesamt); };
      const start = fertig; let dir = basis, neu = '';
      try {
        const f = await unveraendert(d);
        const teile = d.pfad.split('/').filter(Boolean).map(sauber);
        for (const t of teile) dir = await dir.getDirectoryHandle(t, { create: true });
        const s = sauber(d.name), punkt = s.lastIndexOf('.') > 0 ? s.lastIndexOf('.') : s.length;
        let k = 1; neu = s;
        while (belegt.has((teile.join('/') + '/' + neu).toLowerCase())) neu = s.slice(0, punkt) + ' (' + (++k) + ')' + s.slice(punkt);
        belegt.add((teile.join('/') + '/' + neu).toLowerCase());
        const zh = await dir.getFileHandle(neu, { create: true }), w = await zh.createWritable();
        try {
          for (let i = 0; i < f.size; i += STUECK) { if (p.halt) throw eigen('Angehalten.'); const b = await f.slice(i, i + STUECK).arrayBuffer(); await w.write(b); weiter(b.byteLength / 2); }
          await w.close();
        } catch (x) { await w.abort().catch(() => {}); throw x; }
        const kopie = await zh.getFile();
        const [a, b] = [await abdruck(f, p, n => weiter(n / 2)), await abdruck(kopie, p, n => weiter(n))];
        if (p.halt) throw eigen('Angehalten.');
        if (kopie.size !== f.size || a !== b) throw eigen('Die Kopie stimmt nicht mit dem Original überein.');
        d.gesichert = true; gut.push(d);
      } catch (x) {
        if (neu) await dir.removeEntry(neu).catch(() => {});
        fehler.push([d.name, fehlerText(x)]); voll = x.name === 'QuotaExceededError';
      }
      fertig = start + d.size * 2;
    }
  } catch (x) { fehler.push([ziel.name, fehlerText(x)]); }
  const rest = l.length - gut.length;
  if (gut.length) localStorage.setItem('sicherung', JSON.stringify({ zeit: Date.now(), zahl: gut.length, rest, ziel: ziel.name }));
  if (gut.length && ERW) chrome.storage.local.set({ gesichert: Date.now() });
  p.zu(); zeige();
  await hinweis(gut.length ? dateien(gut.length) + ' gesichert' : 'Nichts gesichert',
    ...(gut.length ? ['Kopiert und geprüft. Du findest alles in „' + ziel.name + '“ im Ordner „' + name + '“.', 'Wirf den USB-Stick in der App „Dateien“ aus, bevor du ihn abziehst.'] : []),
    ...(rest ? [absatz(dateien(rest) + ' nicht gesichert.'), fehlerListe(fehler)] : []));
}

/* ---------- Ansehen ---------- */
async function ansehen(d) {
  let u;
  try {
    u = URL.createObjectURL(await d.h.getFile());
    const m = d.art === 'Bilder' ? el('img', { src: u, alt: d.name }) : el(d.art === 'Videos' ? 'video' : 'audio', { src: u, controls: true });
    m.onerror = () => m.replaceWith(absatz('Diese Datei kann Chrome nicht anzeigen.'));
    await frage(d.name, [m, absatz(groesse(d.size) + ', ' + datum(d.zeit), 'klein leise')]);
    dialog.replaceChildren();
  } catch (f) { await hinweis('Lässt sich nicht öffnen', fehlerText(f)); }
  finally { if (u) URL.revokeObjectURL(u); }
}

/* ---------- Seiten ---------- */
function liste() {
  let l = alle;
  if (seite === 'gross') l = l.filter(d => d.size >= grenze());
  if (art) l = l.filter(d => d.art === art);
  if (suche) { const s = suche.toLowerCase(); l = l.filter(d => (d.pfad + '/' + d.name).toLowerCase().includes(s)); }
  const nach = { groesse: (a, b) => b.size - a.size, alt: (a, b) => a.zeit - b.zeit, neu: (a, b) => b.zeit - a.zeit, name: (a, b) => a.name.localeCompare(b.name, 'de', { numeric: true }) };
  return [...l].sort(nach[sortierung]);
}
const waehlbar = () => seite === 'doppelt' ? kopien() : seite === 'pruefung' ? verdacht || [] : liste();
const kopien = () => gruppen ? gruppen.flatMap(g => g.slice(1)) : [];
function zeile(d, bleibt) {
  const text = el('span', { class: 'n' }, el('b', {}, d.name), el('small', {}, (d.pfad ? d.pfad + ', ' : '') + datum(d.zeit)), seite === 'pruefung' ? el('small', { class: 'grund' }, d.grund) : null);
  const sicht = ['Bilder', 'Videos', 'Musik'].includes(d.art) ? knopf('Ansehen', () => ansehen(d)) : null;
  if (sicht) sicht.setAttribute('aria-label', d.name + ' ansehen');
  const links = bleibt ? el('label', { style: 'cursor:default' }, text) : el('label', {}, el('input', { type: 'checkbox', checked: gewaehlt.has(d), onchange: e => { e.target.checked ? gewaehlt.add(d) : gewaehlt.delete(d); leiste(); } }), text);
  return el('div', { class: 'datei' }, links, d.gesichert ? el('span', { class: 'bleibt' }, 'Gesichert') : null, el('span', { class: 'g' }, groesse(d.size)), bleibt ? el('span', { class: 'bleibt' }, 'Bleibt') : null, sicht);
}
function leiste() {
  const n = gewaehlt.size;
  $('#leiste').hidden = !n;
  $('#wahl').textContent = n ? dateien(n) + ' ausgewählt, ' + groesse(summe([...gewaehlt])) : '';
  const k = $('#allewahl'), moeglich = waehlbar();
  if (k) k.textContent = n && n === moeglich.length ? 'Nichts auswählen' : seite === 'doppelt' ? 'Alle Kopien auswählen' : 'Alles auswählen';
}
function allesWaehlen() {
  const l = waehlbar();
  gewaehlt = gewaehlt.size === l.length ? new Set() : new Set(l);
  zeichneListe(); leiste();
}
function mehr(ziel, l, bau) {
  ziel.replaceChildren(...l.slice(0, gezeigt).map(bau));
  if (l.length > gezeigt) ziel.append(el('div', { class: 'reihe' }, knopf('Mehr zeigen (' + zahl(l.length - gezeigt) + ' weitere)', () => { gezeigt += SEITE; zeichneListe(); })));
}
function zeichneListe() {
  const ziel = $('#liste'); if (!ziel) return;
  if (seite === 'doppelt') mehr(ziel, gruppen, g => el('div', { class: 'feld' }, g.map((d, i) => zeile(d, i === 0))));
  else if (seite === 'pruefung') mehr(ziel, verdacht, d => zeile(d));
  else { const l = liste(); mehr(ziel, l, d => zeile(d)); if (!l.length) ziel.append(absatz(suche || art ? 'Keine passende Datei gefunden.' : seite === 'gross' ? 'Keine Datei ist größer als ' + einst.gross + ' MB.' : 'Hier sind keine Dateien.', 'leise')); }
}
const FARBEN = ['#0f8a5f', '#14263f', '#e39a1f', '#5bbd97', '#6d86a5', '#c3d4cc'];
function ring(punkte) {
  const lang = 2 * Math.PI * 44, farbe = punkte >= 80 ? '#0f8a5f' : punkte >= 50 ? '#e39a1f' : '#b3261e';
  return el('div', { class: 'ring', role: 'img', 'aria-label': punkte === null ? 'Noch nicht geprüft' : punkte + ' von 100 Punkten' }, svg('<circle cx="50" cy="50" r="44" stroke="#e3ece8"/>' + (punkte ? `<circle cx="50" cy="50" r="44" stroke="${farbe}" stroke-linecap="round" stroke-dasharray="${lang * punkte / 100} ${lang}"/>` : ''), '', '0 0 100 100'), el('b', {}, punkte === null ? '–' : String(punkte), el('small', {}, punkte === null ? 'offen' : 'von 100')));
}
const letzte = () => lies('sicherung', null);
const letzteText = () => { const s = letzte(); return s ? dateien(s.zahl) + ' gesichert, ' + datum(s.zeit) + (s.rest ? '. Nicht gesichert: ' + dateien(s.rest) + '.' : '') : 'Noch nicht gesichert'; };
const oeffnen = () => [knopf('Ordner öffnen', ordnerOeffnen, 'haupt gross'), knopf('Einzelne Dateien öffnen', dateienOeffnen, 'b gross')];
const karte = (symbol, titel, text, knopfText, tun) => el('div', { class: 'karte' }, el('div', { class: 'kachel' }, svg(SYMBOLE[symbol])), el('h2', {}, titel), absatz(text, 'leise'), knopf(knopfText, tun));
const badge = art => el('span', { class: 'zeichen ' + art }, { gut: '✓', warn: '!', schlecht: '✕' }[art]);
const punkt = (art, titel, text, ...rechts) => el('div', { class: 'punkt' }, badge(art), el('div', { class: 'weit' }, el('strong', {}, titel), absatz(text, 'leise klein')), ...rechts);
const alterTage = () => { const x = letzte(); return x ? Math.floor((Date.now() - x.zeit) / 864e5) : null; };

async function pflegen() {
  if (!quellen.length) { await ordnerOeffnen(); if (!quellen.length) return; }
  if (await pruefe() === false) return;
  await sucheDoppelte(); if (!gruppen) return;
  const g = alle.filter(d => d.size >= grenze()), t = alterTage();
  pflege = [
    [unlesbar ? 'warn' : 'gut', 'Dateien eingelesen', dateien(alle.length) + ', ' + groesse(summe(alle)) + (unlesbar ? '. Nicht lesbar: ' + zahl(unlesbar) : ''), 'alle'],
    [verdacht.length ? 'warn' : 'gut', 'Dateiprüfung', verdacht.length ? dateien(verdacht.length) + ' solltest du dir ansehen' : 'Nichts Auffälliges gefunden', 'pruefung'],
    [gruppen.length ? 'warn' : 'gut', 'Doppelte Dateien', gruppen.length ? 'Kopien belegen ' + groesse(summe(kopien())) : 'Keine gefunden', 'doppelt'],
    [g.length ? 'warn' : 'gut', 'Große Dateien', g.length ? dateien(g.length) + ' ab ' + einst.gross + ' MB, zusammen ' + groesse(summe(g)) : 'Keine gefunden', 'gross'],
    [t === null || t > 7 ? 'warn' : 'gut', 'Sicherung', t === null ? 'Noch nicht gesichert' : letzteText(), 'sicherung'],
  ];
  gehe('start');
}
function startSeite() {
  const offen = quellen.length > 0, st = stand();
  const jeArt = [...Object.keys(ARTEN), 'Sonstiges'].map(a => [a, summe(alle.filter(d => d.art === a))]).filter(x => x[1]).sort((a, b) => b[1] - a[1]);
  const t = alterTage();
  return [
    ...kopf('Übersicht', 'So steht es um dein Chromebook.'),
    einst.erinnern && (t === null || t >= 7) ? el('div', { class: 'hinweis reihe gelb' }, absatz(t === null ? 'Du hast noch nichts gesichert.' : 'Deine letzte Sicherung ist ' + t + ' Tage her.', 'weit'), knopf('Jetzt sichern', () => gehe('sicherung'))) : null,
    el('section', { class: 'feld held' }, ring(st.punkte),
      el('div', {}, el('h2', {}, st.punkte === null ? 'Wie geht es deinem Chromebook?' : st.offen ? (st.offen === 1 ? '1 Punkt braucht' : st.offen + ' Punkte brauchen') + ' deine Aufmerksamkeit' : 'Deinem Chromebook geht es gut'),
        absatz('Die Pflege sucht auffällige, doppelte und große Dateien. Gelöscht wird nur, was du auswählst.', 'leise'),
        el('div', { class: 'reihe' }, knopf('Rundum-Pflege starten', pflegen, 'haupt gross'), knopf('Sicherheit prüfen', () => gehe('sicherheit'), 'b gross')))),
    pflege ? feld('Rundum-Pflege', pflege.map(([a, ti, te, wo]) => punkt(a, ti, te, knopf('Ansehen', () => gehe(wo))))) : null,
    el('div', { class: 'karten' },
      karte('scan', 'Dateiprüfung', verdacht ? (verdacht.length ? dateien(verdacht.length) + ' auffällig' : 'Nichts Auffälliges') : 'Noch nicht geprüft', 'Prüfen', () => gehe('pruefung')),
      karte('clean', 'Speicherplatz', offen ? groesse(summe(alle)) + ' in ' + dateien(alle.length) : 'Noch nicht aufgeräumt', 'Aufräumen', () => gehe('alle')),
      karte('save', 'Sicherung', letzteText(), letzte() ? 'Öffnen' : 'Einrichten', () => gehe('sicherung'))),
    offen ? feld(dateien(alle.length) + ', ' + groesse(summe(alle)), jeArt.length ? el('div', { class: 'arten' }, jeArt.map(([a, x], i) => el('button', { type: 'button', onclick: () => gehe('alle', a) }, el('span', {}, a), el('span', { class: 'spur' }, el('i', { style: `width:${x / jeArt[0][1] * 100}%;background:${FARBEN[i]}` })), el('b', {}, groesse(x))))) : null) : null,
    offen ? feld('Geöffnete Ordner', quellen.filter(q => q.ordner).map(q => el('div', { class: 'ordner' }, el('span', {}, q.h.name), knopf('Entfernen', () => { quellen = quellen.filter(x => x !== q); alle = alle.filter(d => d.q !== q); gruppen = null; verdacht = null; pflege = null; gewaehlt.clear(); merke(); zeige(); }))),
      quellen.some(q => !q.ordner) ? el('div', { class: 'ordner' }, el('span', {}, dateien(quellen.filter(q => !q.ordner).length) + ' einzeln geöffnet'), knopf('Entfernen', () => { quellen = quellen.filter(q => q.ordner); alle = alle.filter(d => d.q.ordner); gruppen = null; verdacht = null; pflege = null; gewaehlt.clear(); zeige(); })) : null,
      absatz('„Entfernen“ nimmt sie nur aus der Übersicht. Gelöscht wird dabei nichts.', 'klein leise'),
      el('div', { class: 'reihe', style: 'margin-top:12px' }, knopf('Ordner öffnen', ordnerOeffnen), knopf('Einzelne Dateien öffnen', dateienOeffnen), knopf('Neu einlesen', einlesen)))
      : feld('Ordner öffnen', absatz('Rundumheld sieht nur, was du öffnest. Sperrt Chrome einen Ordner, zum Beispiel „Downloads“, klicke auf „Einzelne Dateien öffnen“ und drücke im Ordner Strg und A. Deine Dateien bleiben auf deinem Gerät.'),
        el('div', { class: 'reihe', style: 'margin-top:14px' }, knopf('Ordner öffnen', ordnerOeffnen), knopf('Einzelne Dateien öffnen', dateienOeffnen), gemerkte.length ? knopf('Zuletzt: ' + gemerkte.map(h => h.name).join(', ').slice(0, 60), wiederOeffnen) : null)),
    versteckt || unlesbar ? absatz([versteckt ? 'Versteckte Einträge übersprungen: ' + zahl(versteckt) + '.' : '', unlesbar ? 'Nicht lesbar: ' + zahl(unlesbar) + '.' : ''].join(' ').trim(), 'klein leise') : null,
  ];
}

/* ---------- Hinweise zum Abhaken: Einstellungen darf eine Web-App weder lesen noch öffnen ---------- */
const haken = lies('haken', {});
const adresse = a => { if (ERW) return knopf('Öffnen', () => chrome.tabs.create({ url: a }).catch(() => hinweis('Bitte von Hand öffnen', 'Gib in Chrome oben ein: ' + a))); const k = knopf('Adresse kopieren', async () => { try { await navigator.clipboard.writeText(a); k.textContent = 'Kopiert, oben einfügen'; } catch { k.textContent = a; } setTimeout(() => { k.textContent = 'Adresse kopieren'; }, 4000); }); return k; };
const SICHER = [
  ['sperre', 'Bildschirmsperre', 'Beim Aufwachen soll dein Chromebook nach Passwort oder PIN fragen.', 'chrome://os-settings/osPrivacy/lockScreen'],
  ['surfen', 'Schutz vor gefährlichen Webseiten', '„Safe Browsing“ soll eingeschaltet sein.', 'chrome://settings/security'],
  ['check', 'Sicherheitscheck von Chrome', 'Zeigt Warnungen zu Erweiterungen, Berechtigungen und Passwörtern.', 'chrome://settings/safetyCheck'],
  ['leck', 'Gestohlene Passwörter', 'Chrome prüft, ob gespeicherte Passwörter in Datenlecks aufgetaucht sind.', 'chrome://password-manager/checkup'],
  ['konto', 'Google-Konto mit zweitem Schritt', 'Schalte in deinem Konto die Bestätigung in zwei Schritten ein.', 'https://myaccount.google.com/security'],
];
const PRIVAT = [
  ['cookies', 'Cookies von Drittanbietern', 'Blockieren, damit dich Werbenetze schlechter verfolgen können.', 'chrome://settings/cookies'],
  ['rechte', 'Kamera, Mikrofon und Standort', 'Sieh nach, welche Webseiten darauf zugreifen dürfen.', 'chrome://settings/content'],
  ['system', 'Kamera und Mikrofon für alle Apps', 'Hier schaltest du beides für das ganze Gerät aus.', 'chrome://os-settings/osPrivacy/privacyHub'],
  ['melden', 'Benachrichtigungen von Webseiten', 'Entferne Seiten, von denen du nichts hören willst.', 'chrome://settings/content/notifications'],
  ['verlauf', 'Verlauf und Cookies löschen', 'Entfernt die Spuren besuchter Webseiten auf diesem Gerät.', 'chrome://settings/clearBrowserData'],
];
function hakenZeile([id, titel, text, wo]) {
  return el('div', { class: 'punkt' }, el('input', { type: 'checkbox', class: 'schalter', id: 'h-' + id, checked: !!haken[id], onchange: e => { if (e.target.checked) haken[id] = 1; else delete haken[id]; schreibe('haken', haken); zeige(); $('#h-' + id)?.focus(); } }),
    el('label', { class: 'weit', for: 'h-' + id }, el('strong', {}, titel), el('span', { class: 'leise klein block' }, text), ERW ? null : el('code', {}, wo)), wo.startsWith('https') ? el('a', { class: 'b', href: wo, target: '_blank', rel: 'noopener' }, 'Öffnen') : adresse(wo));
}
const SO = ERW ? 'Klicke auf „Öffnen“, prüfe die Einstellung und lege danach den Schalter um, um den Punkt abzuhaken.' : 'So geht es: Adresse kopieren, in Chrome oben in die Adresszeile einfügen und Enter drücken. Danach den Schalter umlegen, um den Punkt abzuhaken.';
function stand() {
  const an = SICHER.filter(x => haken[x[0]]).length;
  if (!an && !version) return { punkte: null, offen: 0 };
  const gut = an + (version?.art === 'gut' ? 1 : 0), alles = SICHER.length + 1;
  return { punkte: Math.round(100 * gut / alles), offen: alles - gut };
}
async function versionPruefen() {
  version = { art: 'läuft' }; zeige();
  try {
    const u = navigator.userAgentData, l = (await u.getHighEntropyValues(['fullVersionList'])).fullVersionList, meine = l.find(x => x.brand === 'Chromium').version;
    const art = { 'Chrome OS': 'chromeos', ChromeOS: 'chromeos', Windows: 'win', macOS: 'mac' }[u.platform] || 'linux';
    const r = await fetch(`https://versionhistory.googleapis.com/v1/chrome/platforms/${art}/channels/stable/versions?pageSize=1`, { signal: AbortSignal.timeout(10000), referrerPolicy: 'no-referrer' });
    const neu = (await r.json()).versions[0].version;
    version = parseInt(meine, 10) >= parseInt(neu, 10) ? { art: 'gut', text: 'Du hast Chrome ' + meine + '.' } : { art: 'warn', text: 'Du hast ' + meine + ', neu ist ' + neu + '. Such in den Einstellungen nach Updates.' };
  } catch { version = { art: 'warn', text: 'Die Version ließ sich gerade nicht prüfen.' }; }
  zeige();
}
function sicherheitSeite() {
  const st = stand(), v = version;
  return [...kopf('Sicherheit', 'Prüft deine Chrome-Version und führt dich durch die wichtigsten Einstellungen.'),
    el('section', { class: 'feld held' }, ring(st.punkte), el('div', {}, el('h2', {}, st.punkte === null ? 'Noch nicht geprüft' : st.punkte >= 80 ? 'Dein Chromebook ist gut eingestellt' : 'Hier geht noch etwas'), absatz('Die Punkte zählen, was du abhakst. Chrome OS lässt Rundumheld die Einstellungen nicht selbst lesen.', 'leise'))),
    feld('Chrome-Version', v?.art === 'gut' || v?.art === 'warn' ? punkt(v.art, v.art === 'gut' ? 'Aktuell' : 'Bitte ansehen', v.text, v.art === 'warn' ? adresse('chrome://os-settings/help') : null, knopf('Noch einmal', versionPruefen))
      : el('div', { class: 'reihe' }, absatz(v ? 'Version wird geprüft …' : 'Fragt bei Google nach der neuesten Version. Dabei sieht Google deine IP-Adresse.', 'weit'), v ? null : knopf('Version prüfen', versionPruefen, 'haupt'))),
    feld('Einstellungen', absatz(SO, 'leise klein'), SICHER.map(hakenZeile)),
    el('div', { class: 'hinweis' }, absatz('Virenschutz und Firewall sind in Chrome OS fest eingebaut. Du musst sie nicht einschalten.'))];
}
const privatSeite = () => [...kopf('Privatsphäre', 'Lege fest, was Chrome und Webseiten über dich erfahren.'), feld('', absatz(SO, 'leise klein'), PRIVAT.map(hakenZeile))];
const weg = (titel, text, wo, art) => el('div', { class: 'punkt' }, el('div', { class: 'weit' }, el('strong', {}, titel), absatz(text, 'leise klein'), wo && !ERW ? el('code', {}, wo) : null), wo ? adresse(wo) : art || null);
const KURZ = ERW ? '„Öffnen“ bringt dich direkt zur richtigen Einstellung.' : 'Adresse kopieren, in Chrome oben in die Adresszeile einfügen und Enter drücken.';
const autostartSeite = () => [...kopf('Autostart', 'Was beim Anmelden von allein startet, bremst dein Chromebook.'),
  feld('', absatz(KURZ, 'leise klein'),
    weg('Apps beim Start', 'Lege fest, ob Chrome OS nach dem Anmelden die Apps vom letzten Mal wieder öffnet.', 'chrome://os-settings/systemPreferences'),
    weg('Erweiterungen', 'Sie laufen immer mit, sobald Chrome offen ist. Schalte aus, was du nicht brauchst.', 'chrome://extensions'),
    weg('Android-Apps', 'Entferne Apps, die im Hintergrund laufen und die du nicht nutzt.', 'chrome://os-settings/app-management'))];
const programmeSeite = () => [...kopf('Programme', 'Entfernen, was du nicht brauchst.'),
  feld('', absatz(KURZ, 'leise klein'),
    weg('Installierte Apps', 'App anklicken, dann „Deinstallieren“.', 'chrome://os-settings/app-management'),
    weg('Erweiterungen in Chrome', 'Entferne alles, was du nicht kennst.', 'chrome://extensions'),
    weg('Updates für Chrome OS', 'Klicke auf „Nach Updates suchen“ und starte danach neu.', 'chrome://os-settings/help'),
    weg('Installationsdateien', 'Alte Archive und Programmdateien in deinen geöffneten Ordnern.', '', knopf('Ansehen', () => gehe('alle', 'Archive und Programme'))))];
const reparierenSeite = () => [...kopf('Reparieren', 'Hilft bei typischen Problemen. Fang oben an, unten stehen die stärkeren Mittel.'),
  feld('', absatz(KURZ, 'leise klein'),
    weg('Kein Internet', 'Teste zuerst die Verbindung.', '', knopf('Netzwerk testen', () => { gehe('netz'); netzTest(); })),
    weg('Eine Webseite klemmt', 'Lösche „Bilder und Dateien im Cache“. Deine Passwörter bleiben.', 'chrome://settings/clearBrowserData'),
    weg('Eine App reagiert nicht', 'Drücke Suchtaste und Esc. Im Task-Manager wählst du die App aus und beendest sie.'),
    weg('Alles ist langsam', 'Starte das Chromebook ganz neu: ausschalten, kurz warten, wieder einschalten.'),
    weg('Akku, Speicher und Prozessor prüfen', 'Die Diagnose von Chrome OS testet die Bauteile.', 'chrome://diagnostics'),
    weg('Chrome verhält sich seltsam', 'Setzt Startseite und Suchmaschine zurück und schaltet Erweiterungen aus. Lesezeichen und Passwörter bleiben.', 'chrome://settings/resetProfileSettings')),
  el('div', { class: 'hinweis gelb' }, absatz('Das letzte Mittel ist „Powerwash“ in den Einstellungen von Chrome OS. Dabei werden alle Dateien auf dem Gerät gelöscht. Sichere sie vorher.'), el('div', { class: 'reihe', style: 'margin-top:10px' }, knopf('Zur Sicherung', () => gehe('sicherung'))))];
const handySeite = () => [...kopf('Daten vom Handy', 'Hol Fotos und Videos per USB-Kabel auf dein Chromebook oder einen USB-Stick.'),
  feld('So geht es', el('ol', {}, ['Verbinde das Handy mit dem USB-Kabel und entsperre es.', 'Tippe am Handy auf die USB-Meldung und wähle „Dateiübertragung“.', 'Klicke hier auf „Handy öffnen“ und wähle links dein Handy und dort den Ordner „DCIM“.', 'Wähle die Dateien aus und klicke auf „Auf USB-Stick sichern“. Als Ziel geht auch jeder Ordner auf dem Chromebook.'].map(t => el('li', {}, t))),
    el('div', { class: 'reihe' }, knopf('Handy öffnen', async () => { const n = quellen.length; await ordnerOeffnen(); if (quellen.length > n) gehe('alle'); }, 'haupt'))),
  el('div', { class: 'hinweis' }, absatz('Lässt Chrome das Handy hier nicht zu? Dann kopiere den Ordner „DCIM“ in der App „Dateien“ auf dein Chromebook und öffne ihn danach hier.'))];

/* ---------- Dateiprüfung: Tarnung erkennen, kein Ersatz für einen Virenscanner ---------- */
const START = 'exe scr com bat cmd vbs vbe js jse wsf hta lnk pif ps1 msi jar apk deb'.split(' ');
async function pruefe() {
  const p = fortschritt('Dateien werden geprüft'), l = [], fehler = [];
  for (const [i, d] of alle.entries()) {
    if (p.halt) break;
    p.zeige(d.name, i / alle.length);
    const teile = d.name.toLowerCase().split('.').map(t => t.trim()), e = teile.length > 1 ? teile.at(-1) : '', davor = teile.length > 2 ? teile.at(-2) : '';
    let grund = '';
    if (/[\u202a-\u202e\u2066-\u2069]/.test(d.name)) grund = 'Der Name enthält unsichtbare Zeichen, die die echte Endung verstecken können.';
    else if (START.includes(e) && ['Bilder', 'Videos', 'Musik', 'Dokumente'].includes(artVon('x.' + davor))) grund = 'Sieht aus wie „.' + davor + '“, ist aber ein Programm.';
    else if (d.size > 3 && ['Bilder', 'Videos', 'Musik', 'Dokumente'].includes(d.art)) {
      try { const b = new Uint8Array(await (await d.h.getFile()).slice(0, 4).arrayBuffer()); if ((b[0] === 0x4d && b[1] === 0x5a && !['txt', 'md', 'csv'].includes(e)) || (b[0] === 0x7f && b[1] === 0x45 && b[2] === 0x4c && b[3] === 0x46)) grund = 'Der Inhalt ist ein Programm, obwohl die Endung „.' + e + '“ lautet.'; } catch { fehler.push(d); }
    }
    if (!grund && ['docm', 'xlsm', 'pptm', 'dotm', 'xltm'].includes(e)) grund = 'Dieses Office-Dokument kann Makros enthalten. Öffne es nur, wenn du den Absender kennst.';
    if (!grund && START.includes(e) && !['js', 'apk', 'deb', 'jar'].includes(e)) grund = 'Programm oder Skript für Windows. Auf dem Chromebook brauchst du es meist nicht.';
    if (grund) { d.grund = grund; l.push(d); }
  }
  const halt = p.halt; p.zu();
  if (halt) return false;
  verdacht = l; gewaehlt.clear(); zeige();
  if (fehler.length) await hinweis('Nicht alles geprüft', dateien(fehler.length) + ' konnte ich nicht lesen.');
  return true;
}
function pruefungSeite() {
  const k = kopf('Dateiprüfung', 'Findet getarnte Programme und riskante Dateien in deinen geöffneten Ordnern.');
  const info = el('div', { class: 'hinweis' }, absatz('Das ist kein Virenscanner. Chrome OS schützt sich selbst vor Viren. Rundumheld erkennt nur, wenn sich eine Datei als etwas anderes ausgibt.'));
  if (!quellen.length) return [...k, feld('', absatz('Öffne zuerst einen Ordner, zum Beispiel mit heruntergeladenen Dateien oder einen USB-Stick.'), el('div', { class: 'reihe', style: 'margin-top:14px' }, oeffnen())), info];
  if (!verdacht) return [...k, feld('', el('div', { class: 'reihe' }, absatz(dateien(alle.length) + ' sind geöffnet.', 'weit'), knopf('Prüfung starten', pruefe, 'haupt'))), info];
  return [...k, verdacht.length ? null : feld('', punkt('gut', 'Nichts Auffälliges gefunden', dateien(alle.length) + ' geprüft', knopf('Noch einmal', pruefe))),
    ...(verdacht.length ? [el('div', { class: 'werkzeug' }, el('strong', { class: 'weit' }, dateien(verdacht.length) + ' solltest du dir ansehen'), el('button', { type: 'button', class: 'b', id: 'allewahl', onclick: allesWaehlen }), knopf('Noch einmal', pruefe)), el('div', { class: 'feld', id: 'liste' })] : []), info];
}

/* ---------- Einstellungen ---------- */
function einstellungenSeite() {
  const schalter = (id, titel, text, tun) => el('div', { class: 'punkt' }, el('label', { class: 'weit', for: 'e-' + id }, el('strong', {}, titel), el('span', { class: 'leise klein block' }, text)), el('input', { type: 'checkbox', class: 'schalter', id: 'e-' + id, checked: einst[id], onchange: e => { setze(id, e.target.checked); if (tun) tun(e.target.checked); } }));
  const text = absatz('Neue Versionen kommen beim Öffnen von selbst.', 'leise klein');
  const suche = knopf('Nach Updates suchen', async () => {
    text.textContent = 'Suche …';
    try {
      const a = await fetch('app.js?messen=' + Date.now(), { cache: 'no-store' }); if (!a.ok) throw 0;
      const neu = (await a.text()).match(/const VERSION = '([\d.]+)'/)[1];
      if (neu === VERSION) text.textContent = 'Du hast die neueste Version.';
      else { text.textContent = 'Version ' + neu + ' ist da.'; suche.textContent = 'Jetzt neu starten'; suche.onclick = () => location.reload(); }
    } catch { text.textContent = 'Updates ließen sich gerade nicht prüfen. Bist du online?'; }
  });
  return [...kopf('Einstellungen', 'Erinnerung, große Dateien und Updates.'),
    feld('', schalter('erinnern', 'Jede Woche an die Sicherung erinnern', 'Der Hinweis erscheint in der Übersicht, wenn du Rundumheld öffnest.'),
      schalter('merken', 'Zuletzt geöffnete Ordner merken', 'Dann öffnest du sie mit einem Klick wieder.', an => { if (an) merke(); else { gemerkte = []; lager(s => s.delete('zuletzt')).catch(() => {}); } }),
      el('div', { class: 'punkt' }, el('label', { class: 'weit', for: 'e-gross' }, el('strong', {}, 'Große Dateien'), el('span', { class: 'leise klein block' }, 'Ab dieser Größe erscheinen sie unter „Doppelt und groß“.')), el('select', { id: 'e-gross', onchange: e => { setze('gross', +e.target.value); pflege = null; } }, [10, 50, 100, 500].map(n => el('option', { value: n, selected: n === einst.gross }, 'ab ' + n + ' MB'))))),
    feld('', el('div', { class: 'reihe' }, el('div', { class: 'weit' }, el('strong', {}, 'Rundumheld ' + VERSION), text), suche)),
    feld('', el('div', { class: 'reihe' }, el('div', { class: 'weit' }, el('strong', {}, 'Rundumheld zurücksetzen'), absatz('Löscht Einstellungen, Haken und gemerkte Ordner. Deine Dateien bleiben.', 'leise klein')), knopf('Zurücksetzen', async () => {
      if (!await frage('Rundumheld zurücksetzen?', [absatz('Einstellungen, Haken und gemerkte Ordner werden gelöscht. Deine Dateien bleiben.')], 'Zurücksetzen')) return;
      localStorage.clear(); await lager(s => s.delete('zuletzt')).catch(() => {}); location.reload();
    })))];
}

/* ---------- Sicherung ---------- */
function sicherungSeite() {
  const s = letzte();
  return [...kopf('Sicherung', 'Kopiert deine geöffneten Dateien auf einen USB-Stick oder in einen anderen Ordner.'),
    feld('Jetzt sichern', quellen.length ? el('div', { class: 'reihe' }, absatz(dateien(alle.length) + ', ' + groesse(summe(alle)), 'weit'), knopf('Alles sichern', () => sichere([...alle]), 'haupt')) : absatz('Öffne zuerst den Ordner, den du sichern willst.'), quellen.length ? null : el('div', { class: 'reihe', style: 'margin-top:14px' }, oeffnen())),
    feld('Letzte Sicherung', absatz(letzteText().replace(/\.?$/, '.') + (s ? ' Ziel: ' + s.ziel : ''))),
    el('div', { class: 'hinweis' }, absatz('Jede Kopie wird nach dem Schreiben mit dem Original verglichen. Das Änderungsdatum der Kopie ist der Tag der Sicherung. Von allein sichert die App nicht, denn das erlaubt Chrome nicht. In den Einstellungen kannst du dich jede Woche erinnern lassen.'))];
}

/* ---------- Passwörter ---------- */
const ZEICHEN = ['abcdefghijkmnopqrstuvwxyz', 'ABCDEFGHJKLMNPQRSTUVWXYZ', '23456789', '!#$%&*+-=?@_'];
let pwLang = 16, pwSonder = true, pw = '';
function zufall(n) { const g = 2 ** 32 - 2 ** 32 % n, a = new Uint32Array(1); do crypto.getRandomValues(a); while (a[0] >= g); return a[0] % n; }
function neuesPasswort() {
  const gr = pwSonder ? ZEICHEN : ZEICHEN.slice(0, 3), voll = gr.join(''), nimm = s => s[zufall(s.length)];
  const z = [...gr.map(nimm), ...Array.from({ length: pwLang - gr.length }, () => nimm(voll))];
  for (let i = z.length - 1; i > 0; i--) { const j = zufall(i + 1); [z[i], z[j]] = [z[j], z[i]]; }
  pw = z.join('');
}
function passwortSeite() {
  if (!pw) neuesPasswort();
  const feldPw = el('div', { class: 'passwort' }), staerke = el('span'), lang = el('label', { for: 'pwlang' });
  const male = () => {
    const bits = pwLang * Math.log2((pwSonder ? ZEICHEN : ZEICHEN.slice(0, 3)).join('').length);
    feldPw.textContent = pw; lang.textContent = pwLang + ' Zeichen';
    staerke.className = bits >= 65 ? 'bleibt' : 'bleibt warn'; staerke.textContent = bits >= 90 ? 'Sehr stark' : bits >= 65 ? 'Stark' : 'Für wichtige Konten zu kurz';
  };
  const neu = () => { neuesPasswort(); male(); };
  const kopieren = knopf('Kopieren', async () => { try { await navigator.clipboard.writeText(pw); kopieren.textContent = 'Kopiert'; } catch { kopieren.textContent = 'Bitte von Hand kopieren'; } setTimeout(() => { kopieren.textContent = 'Kopieren'; }, 2000); }, 'haupt');
  male();
  return [...kopf('Passwörter', 'Erzeugt zufällige Passwörter auf deinem Gerät. Nichts davon wird gespeichert oder übertragen.'),
    feld('', el('div', { class: 'reihe' }, feldPw, knopf('Neu', neu), kopieren), el('p', { style: 'margin:14px 0' }, staerke),
      el('div', { class: 'reihe einstellung' }, lang, el('input', { type: 'range', id: 'pwlang', min: 8, max: 40, value: pwLang, oninput: e => { pwLang = +e.target.value; neu(); } })),
      el('div', { class: 'reihe einstellung' }, el('label', { for: 'pwsonder' }, 'Sonderzeichen'), el('input', { type: 'checkbox', class: 'schalter', id: 'pwsonder', checked: pwSonder, onchange: e => { pwSonder = e.target.checked; neu(); } }))),
    el('div', { class: 'hinweis' }, absatz('Nimm für jedes Konto ein eigenes Passwort und bewahre es in einem Passwort-Manager auf, zum Beispiel in Chrome.'))];
}

/* ---------- Mein Gerät ---------- */
let messer = null;
function auslastung() {
  const k = wertKarte('Prozessor', 'Wird gemessen …', ' ');
  const zeig = (w, t) => { k.children[1].textContent = w; k.children[2].textContent = t; };
  if (!('PressureObserver' in window)) { zeig('Nicht erkannt', 'Chrome nennt hier keinen Wert'); return k; }
  messer = new PressureObserver(l => zeig(...{ nominal: ['Entspannt', 'Wenig zu tun'], fair: ['Beschäftigt', 'Läuft gut'], serious: ['Stark belastet', 'Schließ Tabs und Apps, die du nicht brauchst'], critical: ['Am Limit', 'Schließ Tabs und Apps, damit es wieder flüssig läuft'] }[l.at(-1).state]));
  setTimeout(() => { if (k.children[1].textContent.startsWith('Wird')) zeig('Nicht erkannt', 'Chrome nennt hier keinen Wert'); }, 15000);
  messer.observe('cpu', { sampleInterval: 2000 }).catch(() => zeig('Nicht erkannt', 'Chrome nennt hier keinen Wert'));
  return k;
}
async function geraetLesen() {
  const u = navigator.userAgentData, h = u ? await u.getHighEntropyValues(['platformVersion', 'architecture', 'bitness', 'fullVersionList']).catch(() => ({})) : {};
  const chrome = (h.fullVersionList || []).find(x => /Chrome|Edge/.test(x.brand)) || (h.fullVersionList || []).find(x => x.brand === 'Chromium');
  let grafik = '';
  try { const g = document.createElement('canvas').getContext('webgl'), i = g.getExtension('WEBGL_debug_renderer_info'); grafik = g.getParameter(i ? i.UNMASKED_RENDERER_WEBGL : g.RENDERER); g.getExtension('WEBGL_lose_context')?.loseContext(); } catch { /* keine Angabe */ }
  const akku = navigator.getBattery ? await navigator.getBattery().catch(() => null) : null, sp = navigator.deviceMemory;
  return { akku, speicher: sp ? (sp >= 8 ? 'mindestens ' : 'etwa ') + zahl(sp) + ' GB' : 'Nicht erkannt', angaben: [
    ['System', [u ? u.platform.replace('Chrome OS', 'ChromeOS') : 'Nicht erkannt', u && /Chrom/.test(u.platform) ? h.platformVersion : ''].filter(Boolean).join(' ')],
    ['Browser', chrome ? chrome.brand + ' ' + chrome.version : 'Nicht erkannt'],
    ['Prozessor', zahl(navigator.hardwareConcurrency) + ' Kerne' + (h.architecture ? ', ' + h.architecture + (h.bitness ? ' mit ' + h.bitness + ' Bit' : '') : '')],
    ['Grafik', grafik || 'Nicht erkannt'],
    ['Bildschirm', Math.round(screen.width * devicePixelRatio) + ' × ' + Math.round(screen.height * devicePixelRatio) + ' Bildpunkte'],
  ] };
}
const wertKarte = (titel, wert, text, anteil) => el('div', { class: 'karte' }, el('h2', {}, titel), el('span', { class: 'wert' }, wert), text ? el('span', { class: 'leise' }, text) : null, anteil === undefined ? null : el('span', { class: 'spur' }, el('i', { style: `width:${anteil * 100}%;background:${anteil < .2 ? '#b3261e' : '#0f8a5f'}` })));
function geraetSeite() {
  const ziel = el('div', {}, absatz('Gerät wird gelesen …', 'leise'));
  const lastKarte = auslastung();
  geraetLesen().then(g => {
    // Ein PC ohne Akku meldet: voll, lädt, Ladezeit 0
    const mit = g.akku && !(g.akku.charging && g.akku.level === 1 && g.akku.chargingTime === 0);
    const text = [...g.angaben, ['Arbeitsspeicher', g.speicher]];
    const kopieren = knopf('Angaben kopieren', async () => { try { await navigator.clipboard.writeText(text.map(z => z.join(': ')).join('\n')); kopieren.textContent = 'Kopiert'; } catch { kopieren.textContent = 'Hat nicht geklappt'; } });
    ziel.replaceChildren(
      el('div', { class: 'karten' }, mit ? wertKarte('Akku', Math.round(g.akku.level * 100) + ' %', g.akku.charging ? 'Wird geladen' : 'Läuft auf Akku', g.akku.level) : wertKarte('Akku', g.akku ? 'Voll am Netz' : 'Nicht erkannt', g.akku ? 'Oder das Gerät hat keinen Akku' : ''),
        wertKarte('Arbeitsspeicher', g.speicher, 'Chrome nennt nur einen gerundeten Wert'), lastKarte),
      feld('Ausstattung', el('dl', {}, g.angaben.flatMap(([a, b]) => [el('dt', {}, a), el('dd', {}, b)])), el('div', { class: 'reihe', style: 'margin-top:16px' }, kopieren, knopf('Bericht drucken oder als PDF', () => print()))));
  });
  return [...kopf('Mein Gerät', 'Akku, Auslastung und Ausstattung deines Chromebooks.'), ziel,
    feld('Mehr in Chrome OS', absatz(KURZ, 'leise klein'), weg('Freier Speicher', 'Zeigt, wie viel Platz auf dem Gerät noch frei ist.', 'chrome://os-settings/storage'), weg('Bauteile testen', 'Prüft Akku, Prozessor und Arbeitsspeicher.', 'chrome://diagnostics'))];
}

/* ---------- Netzwerk ---------- */
let netz = null;
async function netzTest() {
  netz = 'läuft'; zeige();
  const zeiten = []; let ohne = 0;
  for (let i = 0; i < 6; i++) {
    const t = performance.now();
    try { const a = await fetch((ERW ? 'https://oneberlinmedia.de/wp-content/plugins/rundumheld-web/app/' : '') + 'logo.svg?messen=' + Date.now() + i, { cache: 'no-store', signal: AbortSignal.timeout(5000) }); await a.arrayBuffer(); if (!a.ok) throw 0; if (i) zeiten.push(performance.now() - t); } catch { if (i) ohne++; else if (!navigator.onLine) { ohne = 5; break; } }
  }
  netz = { ms: zeiten.length ? Math.round(zeiten.sort((a, b) => a - b)[zeiten.length >> 1]) : null, ohne };
  if (seite === 'netz') zeige();
}
function netzSeite() {
  const v = navigator.connection || {}, art = { wifi: 'WLAN', ethernet: 'Kabel', cellular: 'Mobilfunk', none: 'Keine' }[v.type] || 'Nicht erkannt';
  const gut = netz && netz.ms !== null, warn = gut && (netz.ohne || netz.ms > 300);
  return [...kopf('Netzwerk', 'Prüft deine Verbindung ins Internet.'),
    feld('Internetverbindung', !netz ? el('div', { class: 'reihe' }, absatz('Misst, wie schnell unsere Webseite antwortet.', 'weit'), knopf('Verbindung testen', netzTest, 'haupt'))
      : netz === 'läuft' ? absatz('Verbindung wird getestet …', 'leise')
        : el('div', { class: 'reihe' }, el('span', { class: 'zeichen ' + (gut ? warn ? 'warn' : 'gut' : 'schlecht') }, gut ? warn ? '!' : '✓' : '✕'),
          el('div', { class: 'weit' }, el('strong', {}, gut ? 'Du bist online' : 'Keine Verbindung'), absatz(gut ? 'Antwort nach ' + zahl(netz.ms) + ' ms' + (netz.ohne ? ', ' + netz.ohne + ' von 5 Versuchen ohne Antwort' : '') + (warn ? '. Das ist langsam oder wackelig.' : '') : 'Unsere Webseite antwortet nicht. Prüfe WLAN und Router.', 'leise')), knopf('Noch einmal', netzTest))),
    feld('Dieses Gerät', el('dl', {}, el('dt', {}, 'Verbindung'), el('dd', {}, art), el('dt', {}, 'Status'), el('dd', {}, navigator.onLine ? 'Verbunden' : 'Getrennt'))),
    el('div', { class: 'hinweis' }, absatz('Den Namen deines WLANs, gespeicherte Passwörter und andere Geräte im Netz darf eine App in Chrome OS nicht lesen. Du findest sie in den Einstellungen unter „Internet“.'))];
}
function listenSeite() {
  const titel = seite === 'alle' ? 'Aufräumen' : 'Doppelt und groß';
  const wechsel = seite === 'alle' ? null : el('div', { class: 'chips' }, [['doppelt', 'Doppelte Dateien'], ['gross', 'Große Dateien']].map(([k, t]) => el('button', { type: 'button', class: 'chip', 'aria-pressed': String(k === seite), onclick: () => gehe(k) }, t)));
  if (!quellen.length) return [el('h1', {}, titel), absatz('Öffne zuerst einen Ordner oder einzelne Dateien.', 'vor'), el('div', { class: 'reihe' }, oeffnen())];
  const wahl = () => el('button', { type: 'button', class: 'b', id: 'allewahl', onclick: allesWaehlen });
  if (seite === 'doppelt') {
    if (!gruppen) return [...kopf(titel, 'Findet Dateien, die unnötig Platz belegen.'), wechsel, feld('Doppelte Dateien', el('div', { class: 'reihe' }, absatz('Vergleicht den Inhalt aller geöffneten Dateien. Der Name spielt keine Rolle.', 'weit'), knopf('Suchen', sucheDoppelte, 'haupt')))];
    if (!gruppen.length) return [el('h1', {}, titel), absatz('Findet Dateien, die unnötig Platz belegen.', 'vor'), wechsel, feld('', absatz('Keine doppelten Dateien gefunden.', 'leise'))];
    return [el('h1', {}, titel), absatz('Die Kopien belegen ' + groesse(summe(kopien())) + '. Die älteste Fassung bleibt immer stehen.', 'vor'), wechsel, el('div', { class: 'werkzeug' }, wahl()), el('div', { id: 'liste' })];
  }
  const neu = () => { gewaehlt.clear(); gezeigt = SEITE; zeichneListe(); leiste(); };
  const auswahl = (name, werte, wert, tun) => el('select', { 'aria-label': name, onchange: e => { tun(e.target.value); neu(); } }, werte.map(([v, t]) => el('option', { value: v, selected: v === wert }, t)));
  return [el('h1', {}, titel), absatz(seite === 'gross' ? 'Alles ab ' + einst.gross + ' MB. Die Grenze änderst du in den Einstellungen.' : 'Hake an, was du löschen oder sichern willst.', 'vor'), wechsel,
    el('div', { class: 'werkzeug' }, el('input', { type: 'search', placeholder: 'Dateien suchen', 'aria-label': 'Dateien suchen', value: suche, oninput: e => { suche = e.target.value.trim(); neu(); } }),
      auswahl('Art', [['', 'Alle Arten'], ...[...Object.keys(ARTEN), 'Sonstiges'].map(a => [a, a])], art, v => { art = v; }),
      auswahl('Sortierung', [['groesse', 'Größte zuerst'], ['alt', 'Älteste zuerst'], ['neu', 'Neueste zuerst'], ['name', 'Nach Name']], sortierung, v => { sortierung = v; }), wahl()),
    el('div', { class: 'feld', id: 'liste' })];
}
const SEITEN = { start: startSeite, sicherheit: sicherheitSeite, pruefung: pruefungSeite, privat: privatSeite, autostart: autostartSeite, programme: programmeSeite, reparieren: reparierenSeite, handy: handySeite, einstellungen: einstellungenSeite, sicherung: sicherungSeite, passwort: passwortSeite, geraet: geraetSeite, netz: netzSeite };
function zeige() {
  messer?.disconnect(); messer = null;
  const kann = 'showDirectoryPicker' in window && window.isSecureContext;
  document.querySelectorAll('nav button').forEach(b => b.dataset.seite === (seite === 'gross' ? 'doppelt' : seite) ? b.setAttribute('aria-current', 'page') : b.removeAttribute('aria-current'));
  $('#inhalt').replaceChildren(...(!kann ? [el('h1', {}, 'Bitte in Chrome am Computer öffnen'), absatz('Dieser Browser kann keine Ordner öffnen. Auf einem Chromebook oder in Chrome und Edge am PC funktioniert es.', 'vor')] : (SEITEN[seite] || listenSeite)()).filter(Boolean));
  zeichneListe(); leiste();
}
// Beim Wechseln wird die Auswahl geleert, damit nie etwas Unsichtbares gelöscht wird
function gehe(s, a = '') { seite = s; art = a; suche = ''; gezeigt = SEITE; gewaehlt.clear(); zeige(); $('#inhalt').scrollTop = 0; $('#inhalt').focus(); }

$('nav').append(...NAV.flatMap(([g, l]) => [g ? el('div', { class: 'gruppe' }, g) : null, ...l.map(([id, sy, t]) => { const b = el('button', { type: 'button', onclick: () => gehe(id) }, svg(SYMBOLE[sy]), t); b.dataset.seite = id; return b; })]).filter(Boolean));
$('#loeschen').onclick = loesche; $('#sichern').onclick = () => sichere([...gewaehlt]); $('#version').textContent = VERSION;
addEventListener('beforeunload', e => { if (arbeitet) e.preventDefault(); });
let einladung = null;
addEventListener('beforeinstallprompt', e => { e.preventDefault(); einladung = e; $('#installieren').hidden = false; });
addEventListener('appinstalled', () => { $('#installieren').hidden = true; });
$('#installieren').onclick = async () => { if (einladung) { await einladung.prompt(); einladung = null; $('#installieren').hidden = true; } };
if (!ERW && 'serviceWorker' in navigator) navigator.serviceWorker.register('sw.js?v=' + VERSION).catch(() => {});
if (!ERW) zeige();
lager(s => s.get('zuletzt')).then(l => { gemerkte = l || []; if (gemerkte.length && !quellen.length && seite === 'start') zeige(); }).catch(() => {});
