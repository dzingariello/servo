/* Servo offline support: always try the network first so updates arrive, fall back to the copy saved last time. */
const CACHE = 'servo-v1';
const SHELL = ['./', 'index.html', 'paints.js', 'capacitor.js', 'manifest.webmanifest', 'fonts/fonts.css',
  'fonts/pixelify-sans-latin-400-normal.woff2', 'fonts/pixelify-sans-latin-500-normal.woff2',
  'fonts/pixelify-sans-latin-600-normal.woff2', 'fonts/pixelify-sans-latin-700-normal.woff2',
  'fonts/silkscreen-latin-400-normal.woff2', 'icons/icon-192.png', 'icons/apple-touch-icon.png'];
self.addEventListener('install', e => { self.skipWaiting(); e.waitUntil(caches.open(CACHE).then(c => c.addAll(SHELL)).catch(() => {})); });
self.addEventListener('activate', e => e.waitUntil(self.clients.claim()));
self.addEventListener('fetch', e => {
  const r = e.request;
  if (r.method !== 'GET' || new URL(r.url).origin !== location.origin) return;
  e.respondWith(fetch(r).then(res => {
    if (res.ok) { const copy = res.clone(); caches.open(CACHE).then(c => c.put(r, copy)); }
    return res;
  }).catch(() => caches.match(r, { ignoreSearch: true }).then(m => m || caches.match('index.html'))));
});
