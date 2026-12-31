'use strict';
const VERSION = '1.0.0';
const GROSS = 50 * 1024 * 1024, SEITE = 200, STUECK = 8 * 1024 * 1024;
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
const knopf = (text, tun, art = 'b') => el('button', { type: 'button', class: art, onclick: tun }, text);

let quellen = [];           // { h: Ordner oder Datei, ordner: bool }
let alle = [];              // alle gefundenen Dateien
let gewaehlt = new Set();
let seite = 'start', art = '', suche = '', sortierung = 'groesse', gezeigt = SEITE;
let gruppen = null;         // doppelte Dateien, null = noch nicht gesucht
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
const merke = () => lager(s => s.put(quellen.filter(q => q.ordner).map(q => q.h), 'zuletzt')).catch(() => {});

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
  const neu = []; versteckt = 0; unlesbar = 0; gewaehlt.clear(); gruppen = null;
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
  gewaehlt.clear(); zeige();
  await hinweis(weg.size ? dateien(weg.size) + ' gelöscht' : 'Nichts gelöscht', weg.size ? groesse(summe([...weg])) + ' sind jetzt frei.' : 'Alle Dateien sind noch da.', ...(fehler.length ? [absatz(dateien(fehler.length) + ' nicht gelöscht:'), fehlerListe(fehler)] : []));
}

/* ---------- Sichern: kopieren, zurücklesen, vergleichen ---------- */
const sauber = n => n.replace(/[<>:"\/\\|?*\u0000-\u001f]/g, '_').replace(/[. ]+$/, '_') || '_';
async function sichere() {
  const l = [...gewaehlt]; if (!l.length) return;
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
  const rest = l.length - gut.length; p.zu(); zeige();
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
  if (seite === 'gross') l = l.filter(d => d.size >= GROSS);
  if (art) l = l.filter(d => d.art === art);
  if (suche) { const s = suche.toLowerCase(); l = l.filter(d => (d.pfad + '/' + d.name).toLowerCase().includes(s)); }
  const nach = { groesse: (a, b) => b.size - a.size, alt: (a, b) => a.zeit - b.zeit, neu: (a, b) => b.zeit - a.zeit, name: (a, b) => a.name.localeCompare(b.name, 'de', { numeric: true }) };
  return [...l].sort(nach[sortierung]);
}
const kopien = () => gruppen ? gruppen.flatMap(g => g.slice(1)) : [];
function zeile(d, bleibt) {
  const text = el('span', { class: 'n' }, el('b', {}, d.name), el('small', {}, (d.pfad ? d.pfad + ', ' : '') + datum(d.zeit)));
  const sicht = ['Bilder', 'Videos', 'Musik'].includes(d.art) ? knopf('Ansehen', () => ansehen(d)) : null;
  if (sicht) sicht.setAttribute('aria-label', d.name + ' ansehen');
  const links = bleibt ? el('label', { style: 'cursor:default' }, text) : el('label', {}, el('input', { type: 'checkbox', checked: gewaehlt.has(d), onchange: e => { e.target.checked ? gewaehlt.add(d) : gewaehlt.delete(d); leiste(); } }), text);
  return el('div', { class: 'datei' }, links, d.gesichert ? el('span', { class: 'bleibt' }, 'Gesichert') : null, el('span', { class: 'g' }, groesse(d.size)), bleibt ? el('span', { class: 'bleibt' }, 'Bleibt') : null, sicht);
}
function leiste() {
  const n = gewaehlt.size;
  $('#leiste').hidden = !n;
  $('#wahl').textContent = n ? dateien(n) + ' ausgewählt, ' + groesse(summe([...gewaehlt])) : '';
  const k = $('#allewahl'), moeglich = seite === 'doppelt' ? kopien() : liste();
  if (k) k.textContent = n && n === moeglich.length ? 'Nichts auswählen' : seite === 'doppelt' ? 'Alle Kopien auswählen' : 'Alles auswählen';
}
function allesWaehlen() {
  const l = seite === 'doppelt' ? kopien() : liste();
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
  else { const l = liste(); mehr(ziel, l, d => zeile(d)); if (!l.length) ziel.append(absatz(suche || art ? 'Keine passende Datei gefunden.' : seite === 'gross' ? 'Keine Datei ist größer als 50 MB.' : 'Hier sind keine Dateien.', 'leise')); }
}
function startSeite() {
  if (!quellen.length) return [
    el('section', { class: 'start' }, el('div', {}, el('h1', {}, 'Schaff Platz auf deinem Chromebook'), absatz('Öffne einen Ordner. Rundumheld zeigt dir große und doppelte Dateien. Du entscheidest, was gelöscht oder auf einen USB-Stick gesichert wird.'),
      el('div', { class: 'reihe' }, knopf('Ordner öffnen', ordnerOeffnen, 'haupt'), knopf('Einzelne Dateien öffnen', dateienOeffnen), gemerkte.length ? knopf('Zuletzt: ' + gemerkte.map(h => h.name).join(', ').slice(0, 60), wiederOeffnen) : null)), el('img', { src: 'logo.svg', alt: '' })),
    el('section', { class: 'feld', style: 'margin-top:16px' }, el('h2', {}, 'Wenn Chrome einen Ordner nicht erlaubt'), absatz('Manche Ordner sperrt Chrome als Ganzes, zum Beispiel „Downloads“. Tippe dann auf „Einzelne Dateien öffnen“, geh in den Ordner und drücke Strg und A. So öffnest du alle Dateien darin auf einmal.')),
    el('section', { class: 'feld' }, el('h2', {}, 'Deine Dateien bleiben bei dir'), absatz('Rundumheld arbeitet nur auf deinem Gerät und lädt keine Dateien hoch.')),
  ];
  const jeArt = [...Object.keys(ARTEN), 'Sonstiges'].map(a => [a, summe(alle.filter(d => d.art === a))]).filter(x => x[1]).sort((a, b) => b[1] - a[1]);
  const max = jeArt.length ? jeArt[0][1] : 1, g = alle.filter(d => d.size >= GROSS);
  return [
    el('h1', {}, dateien(alle.length) + ', ' + groesse(summe(alle))), absatz('Tippe auf eine Art, um die Dateien zu sehen.', 'vor'),
    el('section', { class: 'feld' }, el('h2', {}, 'Was den Platz belegt'), jeArt.length ? el('div', { class: 'arten' }, jeArt.map(([a, s]) => el('button', { type: 'button', onclick: () => gehe('alle', a) }, el('span', {}, a), el('i', { style: `width:${s / max * 100}%` }), el('b', {}, groesse(s))))) : absatz('Hier sind keine Dateien.', 'leise')),
    el('section', { class: 'feld' }, el('h2', {}, 'Hier kannst du aufräumen'), el('div', { class: 'reihe' }, knopf(g.length ? dateien(g.length) + ' über 50 MB ansehen' : 'Große Dateien ansehen', () => gehe('gross')), knopf('Doppelte Dateien suchen', () => { gehe('doppelt'); if (!gruppen) sucheDoppelte(); }))),
    el('section', { class: 'feld' }, el('h2', {}, 'Geöffnet'), quellen.filter(q => q.ordner).map(q => el('div', { class: 'ordner' }, el('span', {}, q.h.name), knopf('Entfernen', () => { quellen = quellen.filter(x => x !== q); alle = alle.filter(d => d.q !== q); gruppen = null; gewaehlt.clear(); merke(); zeige(); }))),
      quellen.some(q => !q.ordner) ? el('div', { class: 'ordner' }, el('span', {}, dateien(quellen.filter(q => !q.ordner).length) + ' einzeln geöffnet'), knopf('Entfernen', () => { quellen = quellen.filter(q => q.ordner); alle = alle.filter(d => d.q.ordner); gruppen = null; gewaehlt.clear(); zeige(); })) : null,
      absatz('„Entfernen“ nimmt sie nur aus der Übersicht. Gelöscht wird dabei nichts.', 'klein leise'),
      el('div', { class: 'reihe', style: 'margin-top:12px' }, knopf('Ordner öffnen', ordnerOeffnen), knopf('Einzelne Dateien öffnen', dateienOeffnen), knopf('Neu einlesen', einlesen))),
    versteckt || unlesbar ? absatz([versteckt ? 'Versteckte Einträge übersprungen: ' + zahl(versteckt) + '.' : '', unlesbar ? 'Nicht lesbar: ' + zahl(unlesbar) + '.' : ''].join(' ').trim(), 'klein leise') : null,
  ];
}
function listenSeite() {
  const titel = { alle: 'Alle Dateien', gross: 'Große Dateien', doppelt: 'Doppelte Dateien' }[seite];
  if (!quellen.length) return [el('h1', {}, titel), absatz('Öffne zuerst einen Ordner oder einzelne Dateien.', 'vor'), el('div', { class: 'reihe' }, knopf('Ordner öffnen', ordnerOeffnen, 'haupt'), knopf('Einzelne Dateien öffnen', dateienOeffnen))];
  const wahl = () => el('button', { type: 'button', class: 'b', id: 'allewahl', onclick: allesWaehlen });
  if (seite === 'doppelt') {
    if (!gruppen) return [el('h1', {}, titel), absatz('Rundumheld vergleicht den Inhalt der Dateien. Der Name spielt keine Rolle.', 'vor'), knopf('Suche starten', sucheDoppelte, 'haupt')];
    if (!gruppen.length) return [el('h1', {}, titel), absatz('Keine doppelten Dateien gefunden.', 'vor')];
    return [el('h1', {}, titel), absatz('Die Kopien belegen ' + groesse(summe(kopien())) + '. Die älteste Fassung bleibt immer stehen.', 'vor'), el('div', { class: 'werkzeug' }, wahl()), el('div', { id: 'liste' })];
  }
  const neu = () => { gewaehlt.clear(); gezeigt = SEITE; zeichneListe(); leiste(); };
  const auswahl = (name, werte, wert, tun) => el('select', { 'aria-label': name, onchange: e => { tun(e.target.value); neu(); } }, werte.map(([v, t]) => el('option', { value: v, selected: v === wert }, t)));
  return [el('h1', {}, titel), absatz(seite === 'gross' ? 'Alles ab 50 MB.' : 'Hake an, was du löschen oder sichern willst.', 'vor'),
    el('div', { class: 'werkzeug' }, el('input', { type: 'search', placeholder: 'Dateien suchen', 'aria-label': 'Dateien suchen', value: suche, oninput: e => { suche = e.target.value.trim(); neu(); } }),
      auswahl('Art', [['', 'Alle Arten'], ...[...Object.keys(ARTEN), 'Sonstiges'].map(a => [a, a])], art, v => { art = v; }),
      auswahl('Sortierung', [['groesse', 'Größte zuerst'], ['alt', 'Älteste zuerst'], ['neu', 'Neueste zuerst'], ['name', 'Nach Name']], sortierung, v => { sortierung = v; }), wahl()),
    el('div', { class: 'feld', id: 'liste' })];
}
function zeige() {
  const kann = 'showDirectoryPicker' in window && window.isSecureContext;
  document.querySelectorAll('nav button').forEach(b => b.dataset.seite === seite ? b.setAttribute('aria-current', 'page') : b.removeAttribute('aria-current'));
  $('#inhalt').replaceChildren(...(!kann ? [el('h1', {}, 'Bitte in Chrome am Computer öffnen'), absatz('Dieser Browser kann keine Ordner öffnen. Auf einem Chromebook oder in Chrome und Edge am PC funktioniert es.', 'vor')] : seite === 'start' ? startSeite() : listenSeite()).filter(Boolean));
  zeichneListe(); leiste();
}
// Beim Wechseln wird die Auswahl geleert, damit nie etwas Unsichtbares gelöscht wird
function gehe(s, a = '') { seite = s; art = a; suche = ''; gezeigt = SEITE; gewaehlt.clear(); zeige(); $('#inhalt').scrollTop = 0; $('#inhalt').focus(); }

document.querySelectorAll('nav button').forEach(b => { b.onclick = () => gehe(b.dataset.seite); });
$('#loeschen').onclick = loesche; $('#sichern').onclick = sichere; $('#version').textContent = VERSION;
addEventListener('beforeunload', e => { if (arbeitet) e.preventDefault(); });
let einladung = null;
addEventListener('beforeinstallprompt', e => { e.preventDefault(); einladung = e; $('#installieren').hidden = false; });
addEventListener('appinstalled', () => { $('#installieren').hidden = true; });
$('#installieren').onclick = async () => { if (einladung) { await einladung.prompt(); einladung = null; $('#installieren').hidden = true; } };
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});
zeige();
lager(s => s.get('zuletzt')).then(l => { gemerkte = l || []; if (gemerkte.length && !quellen.length && seite === 'start') zeige(); }).catch(() => {});
