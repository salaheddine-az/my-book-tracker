/* Offline support: the app shell is stored at install; covers and book details are kept as they are viewed. */
const V = "bt-v1";
const SHELL = ["./", "index.html", "pwa-runtime.js", "manifest.json", "catalog.json", "fonts/fonts.css",
  "favicon.svg", "favicon-32.png", "icon-192.png", "icon-512.png", "maskable-512.png", "apple-touch-icon.png", "logo.svg"];
self.addEventListener("install", e => {
  e.waitUntil(caches.open(V).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V && k !== "bt-media").map(k => caches.delete(k)))).then(() => self.clients.claim()));
});
function blobFromIdb(id) {
  return new Promise(res => {
    const r = indexedDB.open("book-tracker", 1);
    r.onupgradeneeded = () => { const d = r.result; d.createObjectStore("kv"); d.createObjectStore("blobs"); };
    r.onsuccess = () => {
      try { const q = r.result.transaction("blobs").objectStore("blobs").get(id); q.onsuccess = () => res(q.result || null); q.onerror = () => res(null); }
      catch (e) { res(null); }
    };
    r.onerror = () => res(null);
  });
}
self.addEventListener("fetch", e => {
  const u = new URL(e.request.url);
  if (e.request.method !== "GET") return;
  const m = u.pathname.match(/\/_blob\/([0-9a-f]{32})$/);
  if (m) { e.respondWith(blobFromIdb(m[1]).then(b => b ? new Response(b) : new Response("", { status: 404 }))); return; }
  if (u.origin !== location.origin) {
    return;
  }
  if (e.request.mode === "navigate" || /\/(index\.html)?$/.test(u.pathname)) {
    // network first for the page itself, so updates arrive; cached copy when offline
    e.respondWith(fetch(e.request).then(r => { const c = r.clone(); caches.open(V).then(x => x.put("index.html", c)); return r; })
      .catch(() => caches.match("index.html")));
    return;
  }
  const media = /\/(covers|e|d|fonts)\//.test(u.pathname);
  e.respondWith(caches.match(e.request).then(hit => hit || fetch(e.request).then(r => {
    if (r.ok) { const c = r.clone(); caches.open(media ? "bt-media" : V).then(x => x.put(e.request, c)); }
    return r;
  })));
});
