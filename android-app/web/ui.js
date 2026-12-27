/* UI foundations: language, theme, navigation, sheets, toasts, haptics, Android hooks. */
"use strict";
const $ = s => document.querySelector(s);
const esc = s => String(s ?? "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const t = s => (DB.settings.lang === "ar" && window.AR && AR[s]) || s;
const tf = (s, ...v) => t(s).replace(/\{(\d)\}/g, (_, i) => v[i]);
const num = n => DB.settings.lang === "ar" ? Number(n).toLocaleString("ar-EG") : Number(n).toLocaleString("en-GB");
const fmtDate = (d, o = { day: "numeric", month: "short" }) => new Date(d).toLocaleDateString(DB.settings.lang === "ar" ? "ar" : "en-GB", o);
const dirOf = s => isArabic(s) ? "rtl" : "ltr";

/* icons (stroke, 24px grid) */
const IC = {
  home: '<path d="M3 11l9-7 9 7v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>',
  book: '<path d="M3 6.5c3-1.1 6-.8 9 1.1 3-1.9 6-2.2 9-1.1v12c-3-1.1-6-.8-9 1.1-3-1.9-6-2.2-9-1.1zM12 7.6v12"/>', head: '<path d="M4 15v-3a8 8 0 0 1 16 0v3"/><path d="M4 15h3v5H5a1 1 0 0 1-1-1zM20 15h-3v5h2a1 1 0 0 0 1-1z"/>',
  clock: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9.5 2h5"/>',
  lib: '<path d="M4 4h4v16H4zM10 4h4v16h-4zM16 5l4 1-3 15-4-1z"/>',
  you: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1-4.4 4.3-6.5 8-6.5s7 2.1 8 6.5"/>',
  plus: '<path d="M12 5v14M5 12h14"/>', back: '<path d="M15 5l-7 7 7 7"/>', x: '<path d="M6 6l12 12M18 6L6 18"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="M20 20l-4-4"/>', scan: '<path d="M3 7V4h3M21 7V4h-3M3 17v3h3M21 17v3h-3M8 8v8M12 8v8M16 8v8"/>',
  grid: '<rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/>',
  list: '<path d="M4 6h16M4 12h16M4 18h16"/>', play: '<path d="M7 4v16l13-8z" fill="currentColor" stroke="none"/>', check: '<path d="M5 12l5 5 9-10"/>',
  cam: '<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>', gear: '<path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/>',
  more: '<circle cx="5" cy="12" r="1.6" fill="currentColor"/><circle cx="12" cy="12" r="1.6" fill="currentColor"/><circle cx="19" cy="12" r="1.6" fill="currentColor"/>',
  quote: '<path d="M7 7h4v4c0 3-1.5 5-4 6M14 7h4v4c0 3-1.5 5-4 6"/>', chart: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>', star: '<path d="M12 2l3 6.6 7 .8-5.2 4.8 1.4 7L12 17.6 5.8 21.2l1.4-7L2 9.4l7-.8z"/>',
  target: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>', drag: '<path d="M5 9h14M5 15h14"/>', edit: '<path d="M4 20h4L19 9l-4-4L4 16z"/>',
  share: '<path d="M12 3v13M7 8l5-5 5 5M5 14v5a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-5"/>', trash: '<path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/>'
};
const ico = (n, s = 22, w = 2) => `<svg viewBox="0 0 24 24" width="${s}" height="${s}" fill="none" stroke="currentColor" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${IC[n]}</svg>`;

/* cover element: real image, or a designed cover with the title */
const PAL = ["#7A2E3B", "#2D5A6B", "#5B4A2E", "#3F4E8C", "#5C3B6E", "#2F6B4F", "#8A4B2A", "#3D3D52"];
const hash = s => [...String(s)].reduce((a, c) => (a * 31 + c.charCodeAt(0)) | 0, 7);
function coverHTML(b, cls = "") {
  const src = coverSrc(b);
  if (src) return `<span class="cv ${cls}"><img src="${esc(src)}" alt="" loading="lazy" onerror="this.parentNode.classList.add('nocov');this.remove()"><span class="cvt" dir="auto">${esc(b.title)}</span></span>`;
  return `<span class="cv nocov ${cls}" style="--c:${PAL[Math.abs(hash(b.title)) % PAL.length]}"><span class="cvt" dir="auto">${esc(b.title)}</span><span class="cva" dir="auto">${esc(b.author || "")}</span></span>`;
}

/* theme + Android bars */
function applyTheme() {
  const th = DB.settings.theme === "system" ? (matchMedia("(prefers-color-scheme: light)").matches ? "light" : "dark") : DB.settings.theme;
  document.documentElement.dataset.theme = th;
  document.documentElement.lang = DB.settings.lang; document.documentElement.dir = DB.settings.lang === "ar" ? "rtl" : "ltr";
  try { BT && BT.setLightBars && BT.setLightBars(th === "light"); } catch (e) {}
  if (!DB.settings.wallpaper) document.documentElement.style.removeProperty("--y");
  else if (window.__accentHex) document.documentElement.style.setProperty("--y", window.__accentHex);
}
matchMedia("(prefers-color-scheme: light)").addEventListener("change", () => { if (DB.settings.theme === "system") applyTheme(); });
window.__insets = (top, bottom) => { const r = document.documentElement.style; r.setProperty("--sat", top + "px"); r.setProperty("--sab", bottom + "px"); };
window.__accent = hex => { window.__accentHex = hex; applyTheme(); };

/* haptics */
function hap(kind = "tick") { try { if (BT && BT.haptic) BT.haptic(kind); else if (navigator.vibrate) navigator.vibrate(kind === "success" ? [15, 40, 25] : 8); } catch (e) {} }

/* toast */
function toast(msg) { const el = document.createElement("div"); el.className = "toast"; el.setAttribute("role", "status"); el.textContent = msg; document.body.appendChild(el); setTimeout(() => el.classList.add("out"), 2600); setTimeout(() => el.remove(), 3000); }

/* ---------- navigation ---------- */
const TABS = [["home", "Home", "home"], ["library", "Library", "lib"], ["you", "You", "you"]];
let ROUTE = { name: "home", arg: "" };
const history_ = [];
function go(hash, replace) { if (location.hash === "#" + hash) render(); else if (replace) location.replace("#" + hash); else location.hash = hash; }
function parseRoute() { const h = location.hash.slice(1) || "home"; const [name, ...rest] = h.split("/"); return { name, arg: decodeURIComponent(rest.join("/")) }; }
addEventListener("hashchange", () => { ROUTE = parseRoute(); if (["home", "library", "you"].includes(ROUTE.name) && typeof UI !== "undefined") { UI.q = ""; UI.res = null; } closeSheet(true); render(true); });
function navHTML() {
  const top = ["home", "library", "you"].includes(ROUTE.name);
  if (!top) return "";
  return `<nav class="nav" aria-label="Main">${TABS.map(([id, label, ic]) => `<a href="#${id}" class="${ROUTE.name === id ? "on" : ""}"${ROUTE.name === id ? ' aria-current="page"' : ""}>${ico(ic)}<span>${t(label)}</span></a>`).join("")}</nav>`;
}
function render(animate) {
  const fn = SCREENS[ROUTE.name] || SCREENS.home;
  const html = fn(ROUTE.arg);
  const scr = $("#screen"); scr.innerHTML = html + navHTML();
  if (animate) { scr.classList.remove("enter"); void scr.offsetWidth; scr.classList.add("enter"); window.scrollTo(0, 0); }
  if (fn.after) fn.after(ROUTE.arg);
}

/* ---------- bottom sheets (swipe down to close) ---------- */
let SHEET = null;
function openSheet(html, opts = {}) {
  closeSheet(true);
  const ov = document.createElement("div"); ov.className = "sheet-ov"; ov.innerHTML = `<div class="sheet ${opts.cls || ""}" role="dialog" aria-modal="true"><div class="grab" aria-hidden="true"></div>${html}</div>`;
  document.body.appendChild(ov); document.body.classList.add("locked");
  SHEET = { ov, el: ov.firstChild, onClose: opts.onClose };
  ov.addEventListener("click", e => { if (e.target === ov) closeSheet(); });
  dragToClose(SHEET.el);
  requestAnimationFrame(() => ov.classList.add("in"));
  if (opts.after) opts.after(SHEET.el);
  return SHEET.el;
}
function closeSheet(instant) {
  if (!SHEET) return; const s = SHEET; SHEET = null; document.body.classList.remove("locked");
  if (s.onClose) try { s.onClose(); } catch (e) {}
  if (instant) { s.ov.remove(); return; }
  s.ov.classList.remove("in"); s.el.style.transform = "translateY(100%)"; setTimeout(() => s.ov.remove(), 260);
}
function dragToClose(el) {
  let st = null;
  el.addEventListener("touchstart", e => { if (e.target.closest("input,textarea,.wheel,.hscroll,[data-nodrag]")) return; if (el.scrollTop > 0 && e.touches[0].clientY - el.getBoundingClientRect().top > 60) return; st = { y: e.touches[0].clientY, t: Date.now(), dy: 0 }; }, { passive: true });
  el.addEventListener("touchmove", e => { if (!st) return; const dy = e.touches[0].clientY - st.y; if (dy < 0 && !st.dy) { st = null; return; } st.dy = Math.max(0, dy); el.style.transition = "none"; el.style.transform = `translateY(${st.dy}px)`; if (e.cancelable) e.preventDefault(); }, { passive: false });
  el.addEventListener("touchend", () => { if (!st) return; const { dy, t: t0 } = st; st = null; el.style.transition = ""; if (dy > 120 || (dy > 50 && Date.now() - t0 < 250)) { hap(); closeSheet(); } else el.style.transform = ""; });
}

/* Android back button */
window.__onBack = () => {
  if (SHEET) { closeSheet(); return true; }
  if (ROUTE.name === "session") { go("home"); return true; }
  if (!["home"].includes(ROUTE.name)) { history.length > 1 ? history.back() : go("home", true); return true; }
  return false;
};
/* app shortcuts and widget buttons */
window.__route = what => {
  const r = reading()[0];
  if (what === "add") go("search"); else if (what === "scan") { go("search"); setTimeout(scanBarcode, 300); }
  else if (what === "session" && r) startSession(r.id); else if (what === "update" && r) { go("home"); setTimeout(() => openUpdate(r.id), 250); } else go("home");
};

/* long press helper */
function onLongPress(root, sel, fn) {
  let tm = null, startY = 0;
  root.addEventListener("touchstart", e => { const el = e.target.closest(sel); if (!el) return; startY = e.touches[0].clientY; tm = setTimeout(() => { tm = null; hap("long"); fn(el); }, 480); }, { passive: true });
  root.addEventListener("touchmove", e => { if (tm && Math.abs(e.touches[0].clientY - startY) > 8) { clearTimeout(tm); tm = null; } }, { passive: true });
  root.addEventListener("touchend", () => { if (tm) { clearTimeout(tm); tm = null; } });
  root.addEventListener("contextmenu", e => { const el = e.target.closest(sel); if (el) { e.preventDefault(); fn(el); } });
}
