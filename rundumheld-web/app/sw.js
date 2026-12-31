// Zuerst das Netz, damit neue Versionen von selbst kommen. Ohne Netz läuft die gespeicherte Fassung.
const LAGER = 'rundumheld-web-1';
const DATEIEN = ['index.html', 'app.js', 'style.css', 'figtree.woff2', 'logo.svg', 'manifest.webmanifest', 'symbol-192.png'];
self.addEventListener('install', e => { self.skipWaiting(); e.waitUntil(caches.open(LAGER).then(c => c.addAll(DATEIEN.map(d => new Request(d, { cache: 'reload' }))))); });
self.addEventListener('activate', e => e.waitUntil(caches.keys().then(k => Promise.all(k.filter(x => x.startsWith('rundumheld-web-') && x !== LAGER).map(x => caches.delete(x)))).then(() => self.clients.claim())));
self.addEventListener('fetch', e => {
  const u = new URL(e.request.url);
  if (e.request.method !== 'GET' || u.origin !== location.origin) return;
  e.respondWith((async () => {
    const c = await caches.open(LAGER);
    try {
      const a = await fetch(e.request, { cache: 'no-cache' });
      if (a.ok) e.waitUntil(c.put(u.pathname, a.clone()));
      return a;
    } catch (f) {
      return await c.match(u.pathname) || (e.request.mode === 'navigate' && await c.match('index.html')) || Response.error();
    }
  })());
});
