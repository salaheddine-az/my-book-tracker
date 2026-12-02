/* Offline support: the app shell is stored at install; covers and book details are kept as they are viewed. */
const V = "bt-v16";
const MEDIA = "bt-media-2";
const SHELL = ["./", "index.html", "pwa-runtime.js", "manifest.json", "catalog.json", "fonts/fonts.css",
  "favicon.svg", "favicon-32.png", "icon-192.png", "icon-512.png", "maskable-512.png", "apple-touch-icon.png", "logo.svg", "zxing.min.js", "fb.js", "firebase-config.js"];
self.addEventListener("install", e => {
  e.waitUntil(caches.open(V).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(ks => Promise.all(ks.filter(k => k !== V && k !== MEDIA).map(k => caches.delete(k)))).then(() => self.clients.claim()));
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
    if (r.ok) { const c = r.clone(); caches.open(media ? MEDIA : V).then(x => x.put(e.request, c)); }
    return r;
  })));
});

/* daily reading reminder: the phone wakes this up now and then (installed app, Chrome on Android) */
function idbGet(k) {
  return new Promise(res => {
    const r = indexedDB.open("book-tracker", 1);
    r.onupgradeneeded = () => { const d = r.result; d.createObjectStore("kv"); d.createObjectStore("blobs"); };
    r.onsuccess = () => { try { const q = r.result.transaction("kv").objectStore("kv").get(k); q.onsuccess = () => res(q.result); q.onerror = () => res(null); } catch (e) { res(null); } };
    r.onerror = () => res(null);
  });
}
async function remindCheck() {
  const set = await idbGet("data/users/me/settings"), rm = set && set.remind;
  if (!rm || !rm.on) return;
  const n = new Date(), p = x => String(x).padStart(2, "0"), today = `${n.getFullYear()}-${p(n.getMonth() + 1)}-${p(n.getDate())}`;
  const [hh, mm] = (rm.time || "20:00").split(":").map(Number);
  if (n.getHours() * 60 + n.getMinutes() < hh * 60 + mm) return;
  const h = await idbGet("data/users/me/lib/habits/" + today);
  if (h && (h.r || h.l)) return;
  const shown = await self.registration.getNotifications({ tag: "read-reminder" });
  const c = await caches.open(V), last = await c.match("__reminded");
  if (last && (await last.text()) === today) return;
  await c.put("__reminded", new Response(today));
  if (shown.length) return;
  const ar = set.lang === "ar";
  await self.registration.showNotification(ar ? "وقت القراءة 📖" : "Time to read 📖",
    { body: ar ? "بضع صفحات اليوم تحافظ على سلسلتك." : "A few pages today keeps your streak going.", icon: "icon-192.png", badge: "favicon-32.png", tag: "read-reminder" });
}
self.addEventListener("periodicsync", e => { if (e.tag === "read-reminder") e.waitUntil(remindCheck()); });
self.addEventListener("notificationclick", e => {
  e.notification.close();
  e.waitUntil(self.clients.matchAll({ type: "window", includeUncontrolled: true }).then(cs => {
    const c = cs.find(x => "focus" in x); if (c) { c.navigate && c.navigate("./#habits").catch(() => {}); return c.focus(); }
    return self.clients.openWindow("./#habits");
  }));
});
