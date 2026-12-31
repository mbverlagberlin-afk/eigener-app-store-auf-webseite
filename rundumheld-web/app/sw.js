// Zuerst das Netz, damit neue Versionen von selbst kommen. Ohne Netz läuft die gespeicherte Fassung.
// Der Server speichert Dateien sehr lange zwischen. Die Zahl hinter ?z= holt deshalb spätestens nach einer Stunde die neue Fassung.
const LAGER = 'rundumheld-web-1.2.0';
const DATEIEN = ['index.html', 'app.js', 'style.css', 'figtree.woff2', 'logo.svg', 'manifest.webmanifest', 'symbol-192.png'];
const frisch = pfad => fetch(pfad + '?z=' + Math.floor(Date.now() / 36e5), { cache: 'no-cache' });
self.addEventListener('install', e => {
  self.skipWaiting();
  e.waitUntil(caches.open(LAGER).then(c => Promise.all(DATEIEN.map(async d => {
    const p = new URL(d, location.href).pathname, a = await fetch(p + '?neu=' + Date.now(), { cache: 'no-store' });
    if (!a.ok) throw new Error(d);
    await c.put(p, a);
  }))));
});
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(k => Promise.all(k.filter(x => x.startsWith('rundumheld-web-') && x !== LAGER).map(x => caches.delete(x)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin || u.searchParams.has('messen')) return;
  e.respondWith((async () => {
    const c = await caches.open(LAGER);
    try {
      const a = await frisch(u.pathname);
      if (a.ok) e.waitUntil(c.put(u.pathname, a.clone()));
      return a;
    } catch (f) {
      return await c.match(u.pathname) || (e.request.mode === 'navigate' && await c.match(new URL('index.html', location.href).pathname)) || Response.error();
    }
  })());
});
