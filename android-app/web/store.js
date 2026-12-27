/* Data for My Book Tracker (Android). Everything lives on the phone in one JSON file (via the BT bridge),
   or in localStorage when the page is opened in a plain browser for testing. Covers are saved as files. */
"use strict";
const BT = window.BT || null;
const uid = (p = "x") => p + Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const pad = n => String(n).padStart(2, "0");
const iso = d => d.getFullYear() + "-" + pad(d.getMonth() + 1) + "-" + pad(d.getDate());
const today = () => iso(new Date());

const DEFAULT_SETTINGS = { name: "", theme: "system", unit: "pages", goal: 24, dailyMin: 30, reminder: { on: true, time: "20:00" }, wallpaper: false, lang: "en" };
const BUILTIN_SHELVES = [{ id: "reading", name: "Reading", color: "#FF8A66", builtin: true }, { id: "want", name: "Want to read", color: "#9A9DA6", builtin: true }, { id: "finished", name: "Finished", color: "#5ED3B3", builtin: true }];
const SHELF_COLORS = ["#FF8A66", "#6CB6F0", "#5ED3B3", "#A78BFA", "#FFC857", "#F2709A"];

const DB = { v: 2, books: [], sessions: [], shelves: [], days: {}, settings: { ...DEFAULT_SETTINGS }, order: ["reading", "want", "finished"] };

function loadDB() {
  let raw = null;
  try { raw = BT ? BT.loadDb() : localStorage.getItem("bt2-db"); } catch (e) {}
  if (raw) { try { Object.assign(DB, JSON.parse(raw)); } catch (e) { console.error("bad db", e); } }
  DB.settings = { ...DEFAULT_SETTINGS, ...DB.settings, reminder: { ...DEFAULT_SETTINGS.reminder, ...(DB.settings.reminder || {}) } };
  if (!Array.isArray(DB.order)) DB.order = ["reading", "want", "finished"];
  DB.shelves.forEach(s => { if (!DB.order.includes(s.id)) DB.order.push(s.id); });
  if (DB.settings.unit === "percent") DB.settings.unit = "pages";
  if (!DB.fix24) { DB.fix24 = 1; DB.settings.unit = "pages";
    DB.books.forEach(b => { if (b.unit === "minutes" && !b.imported && !DB.sessions.some(s => s.book === b.id && s.kind === "audio" && s.sec !== undefined)) {
      if (b.audioMin == null || +b.audioMin === +b.pages) { b.unit = "pages"; delete b.audioMin; DB.sessions.forEach(s => { if (s.book === b.id && s.unit === "minutes") { s.unit = "pages"; s.kind = "read"; } }); } } }); }
  DB.books.forEach(b => { if (b.unit === "percent" && +b.pages) { b.cur = Math.round((+b.cur || 0) / 100 * b.pages); b.unit = "pages"; } if (b.unit === "minutes" && b.audioMin == null) b.audioMin = +b.pages || 0; });
}
let saveTimer = null;
function saveDB(now) {
  clearTimeout(saveTimer);
  const go = () => { const j = JSON.stringify(DB); try { BT ? BT.saveDb(j) : localStorage.setItem("bt2-db", j); } catch (e) { console.error("save failed", e); } pushNative(); };
  if (now) go(); else saveTimer = setTimeout(go, 200);
}
document.addEventListener("visibilitychange", () => { if (document.hidden) saveDB(true); });

/* ---------- books ---------- */
const book = id => DB.books.find(b => b.id === id);
const wantOrder = (a, b) => (a.q ?? a.added ?? 0) - (b.q ?? b.added ?? 0);
const reading = () => DB.books.filter(b => b.status === "reading").sort((a, b) => (b.touched || 0) - (a.touched || 0));
const tot = b => b.unit === "minutes" ? +b.audioMin || 0 : +b.pages || 0;
const sesKind = s => s.kind || (s.unit === "minutes" ? "audio" : "read");
/* switch how a book is tracked, keeping how far you are */
function switchUnit(b, u) {
  if (u === b.unit) return; const p = pct(b); if (u === "minutes" && b.unit !== "minutes") b.printUnit = b.unit;
  b.unit = u; b.cur = u === "percent" ? Math.round(p) : tot(b) ? Math.round(p / 100 * tot(b)) : 0; upsertBook(b);
}
const pct = b => b.unit === "percent" ? Math.min(100, +b.cur || 0) : (tot(b) > 0 ? Math.min(100, (+b.cur || 0) / tot(b) * 100) : 0);
const pagesLeft = b => b.unit === "percent" ? Math.max(0, (+b.pages || 300) * (100 - (+b.cur || 0)) / 100) : Math.max(0, (+b.pages || 0) - (+b.cur || 0));
function newBook(o) {
  return Object.assign({ id: uid("b"), title: "", author: "", cover: "", coverUrl: "", pages: 0, unit: "pages", cur: 0, status: "want",
    started: "", finished: "", rating: 0, review: "", moods: [], shelves: [], quotes: [], year: "", desc: "", genres: [], isbn: "", olKey: "", gbId: "", edition: null, added: Date.now(), touched: Date.now() }, o);
}
function upsertBook(b) { const i = DB.books.findIndex(x => x.id === b.id); if (i >= 0) DB.books[i] = b; else DB.books.push(b); b.touched = Date.now(); saveDB(); return b; }
function removeBook(id) { DB.books = DB.books.filter(b => b.id !== id); DB.sessions = DB.sessions.filter(s => s.book !== id); saveDB(); }
function markDay(date, amount) { DB.days[date] = (DB.days[date] || 0) + Math.max(1, amount || 1); }
function setProgress(b, value, opts = {}) {
  const before = +b.cur || 0; b.cur = Math.max(0, value);
  if (b.status !== "reading" && b.status !== "finished") { b.status = "reading"; if (!b.started) b.started = today(); }
  if (b.cur !== before) markDay(today(), b.unit === "pages" ? Math.max(1, b.cur - before) : 1);
  if (opts.session) DB.sessions.push(Object.assign({ id: uid("s"), book: b.id, date: today(), from: before, to: b.cur }, opts.session));
  upsertBook(b);
}
function finishBook(b, rating, review, moods) {
  b.status = "finished"; b.finished = today(); if (!b.started) b.started = b.finished;
  if (b.unit === "percent") b.cur = 100; else if (tot(b)) b.cur = tot(b);
  b.rating = rating || 0; b.review = review || ""; b.moods = moods || []; markDay(today(), 1); upsertBook(b);
}
function startReading(b) { b.status = "reading"; if (!b.started) b.started = today(); upsertBook(b); }

/* ---------- stats ---------- */
function streak() { let n = 0; const d = new Date(); if (!DB.days[iso(d)]) d.setDate(d.getDate() - 1); while (DB.days[iso(d)]) { n++; d.setDate(d.getDate() - 1); } return n; }
function bestStreak() { const k = Object.keys(DB.days).sort(); let best = 0, run = 0, prev = null; k.forEach(x => { const d = new Date(x + "T00:00"); run = prev && (d - prev) / 864e5 === 1 ? run + 1 : 1; best = Math.max(best, run); prev = d; }); return best; }
const finishedIn = y => DB.books.filter(b => b.status === "finished" && (b.finished || "").startsWith(String(y)));
const pagesOn = date => DB.sessions.filter(s => s.date === date && s.unit !== "minutes").reduce((a, s) => a + Math.max(0, (s.to || 0) - (s.from || 0)), 0) || (typeof DB.days[date] === "number" && DB.days[date] > 1 ? DB.days[date] : 0);
const pagesInYear = y => finishedIn(y).reduce((a, b) => a + (+b.pages || 0), 0);
function pace(b) { const ss = DB.sessions.filter(s => s.book === b.id && s.to > s.from); const days = new Set(ss.map(s => s.date)).size; const pages = ss.reduce((a, s) => a + s.to - s.from, 0); return days >= 3 ? Math.max(5, pages / days) : 0; }
function finishEta(b) { const p = pace(b) || 30, left = pagesLeft(b); if (!left) return null; const d = new Date(); d.setDate(d.getDate() + Math.ceil(left / p)); return { date: d, perDay: Math.round(p) }; }
const hoursLeft = b => { if (b.unit === "minutes") { const m = Math.max(0, tot(b) - (+b.cur || 0)); return m / 60; } return pagesLeft(b) / 45; };

/* ---------- shelves ---------- */
const allShelves = () => DB.order.map(id => BUILTIN_SHELVES.find(s => s.id === id) || DB.shelves.find(s => s.id === id)).filter(Boolean);
const shelfBooks = s => s.builtin ? DB.books.filter(b => b.status === s.id || (s.id === "finished" && b.status === "dnf" && false)) : DB.books.filter(b => (b.shelves || []).includes(s.id));
function addShelf(name) { const s = { id: uid("sh"), name, color: SHELF_COLORS[DB.shelves.length % SHELF_COLORS.length] }; DB.shelves.push(s); DB.order.push(s.id); saveDB(); return s; }
function deleteShelf(id) { DB.shelves = DB.shelves.filter(s => s.id !== id); DB.order = DB.order.filter(x => x !== id); DB.books.forEach(b => { b.shelves = (b.shelves || []).filter(x => x !== id); }); saveDB(); }

/* ---------- covers ---------- */
const coverSrc = b => b.cover ? (b.cover.startsWith("data:") || b.cover.includes("/") ? b.cover : "/_blob/" + b.cover) : (b.coverUrl || "");
const CB = {}; let cbn = 0;
window.BTcb = (id, val) => { const f = CB[id]; delete CB[id]; if (f) f(val); };
const nativeAsync = (fn, ...args) => new Promise(res => { const id = "c" + (++cbn); CB[id] = res; try { BT[fn](...args, id); } catch (e) { delete CB[id]; res(""); } });
async function keepCover(b) { if (!BT || !b.coverUrl || b.cover) return; const id = await nativeAsync("fetchCover", b.coverUrl); if (id) { b.cover = id; upsertBook(b); } }
async function saveCoverBlob(blob) {
  const b64 = await new Promise((res, rej) => { const fr = new FileReader(); fr.onload = () => res(String(fr.result).split(",")[1]); fr.onerror = rej; fr.readAsDataURL(blob); });
  if (!BT) return "data:" + (blob.type || "image/jpeg") + ";base64," + b64;
  const id = uid("c"); const r = BT.putBlob(id, b64); return r === "ok" ? id : "";
}

/* ---------- import ---------- */
function parseCSV(text) {
  const rows = []; let row = [], f = "", q = false;
  for (let i = 0; i < text.length; i++) { const c = text[i];
    if (q) { if (c === '"') { if (text[i + 1] === '"') { f += '"'; i++; } else q = false; } else f += c; }
    else if (c === '"') q = true; else if (c === ",") { row.push(f); f = ""; } else if (c === "\n" || c === "\r") { if (c === "\r" && text[i + 1] === "\n") i++; row.push(f); rows.push(row); row = []; f = ""; } else f += c; }
  if (f || row.length) { row.push(f); rows.push(row); }
  const head = (rows.shift() || []).map(h => h.trim()); return rows.filter(r => r.some(x => x.trim())).map(r => Object.fromEntries(head.map((h, i) => [h, (r[i] || "").trim()])));
}
const cleanIsbn = s => String(s || "").replace(/[^0-9X]/gi, "");
const normT = s => String(s || "").toLowerCase().replace(/[^\p{L}\p{N}]+/gu, " ").trim();
function existing(title, author) { const t = normT(title), a = normT(author).split(" ").pop(); return DB.books.find(b => normT(b.title) === t && (!a || normT(b.author).includes(a))); }
function importGoodreads(text) {
  const rows = parseCSV(text); let added = 0, skipped = 0;
  rows.forEach(r => { const title = r["Title"]; if (!title) return; const author = r["Author"] || ""; if (existing(title, author)) { skipped++; return; }
    const shelf = (r["Exclusive Shelf"] || "").toLowerCase(), status = shelf === "read" ? "finished" : shelf === "currently-reading" ? "reading" : "want";
    const fin = (r["Date Read"] || "").replace(/\//g, "-"), add = (r["Date Added"] || "").replace(/\//g, "-");
    const b = newBook({ title, author, isbn: cleanIsbn(r["ISBN13"] || r["ISBN"]), pages: +r["Number of Pages"] || 0, unit: "pages", status, rating: +r["My Rating"] || 0, review: r["My Review"] || "",
      year: r["Original Publication Year"] || r["Year Published"] || "", finished: status === "finished" ? fin : "", started: status !== "want" ? (fin || add) : "", added: add ? Date.parse(add) || Date.now() : Date.now() });
    if (status === "finished" && b.pages) b.cur = b.pages;
    (r["Bookshelves"] || "").split(",").map(s => s.trim()).filter(s => s && !["read", "to-read", "currently-reading"].includes(s)).forEach(name => { let s = DB.shelves.find(x => normT(x.name) === normT(name)) || addShelf(name.replace(/-/g, " ")); b.shelves.push(s.id); });
    DB.books.push(b); added++; });
  saveDB(true); return { added, skipped };
}
function importStoryGraph(text) {
  const rows = parseCSV(text); let added = 0, skipped = 0;
  rows.forEach(r => { const title = r["Title"]; if (!title) return; const author = r["Authors"] || ""; if (existing(title, author)) { skipped++; return; }
    const st = (r["Read Status"] || "").toLowerCase(), status = st === "read" ? "finished" : st === "currently-reading" ? "reading" : st === "did-not-finish" ? "dnf" : "want";
    const fin = (r["Last Date Read"] || "").replace(/\//g, "-");
    const b = newBook({ title, author, isbn: cleanIsbn(r["ISBN/UID"]), status, rating: Math.round((+r["Star Rating"] || 0) * 2) / 2, review: r["Review"] || "", finished: status === "finished" ? fin : "", started: status !== "want" ? fin : "",
      moods: (r["Moods"] || "").split(",").map(s => s.trim()).filter(Boolean).slice(0, 6) });
    (r["Tags"] || "").split(",").map(s => s.trim()).filter(Boolean).forEach(name => { let s = DB.shelves.find(x => normT(x.name) === normT(name)) || addShelf(name); b.shelves.push(s.id); });
    DB.books.push(b); added++; });
  saveDB(true); return { added, skipped };
}
/* the web app's "Download backup" file */
function importOldBackup(j) {
  let added = 0; const map = {};
  (j.books || []).forEach(o => { const title = o.title || o.titleAr; if (!title) return; if (existing(title, o.author)) return;
    const st = o.dnf ? "dnf" : (+o.total > 0 && +o.cur >= +o.total) ? "finished" : +o.cur > 0 ? "reading" : "want";
    const b = newBook({ title, author: o.author || "", pages: +o.total || 0, unit: o.unit === "hours" ? "minutes" : "pages", imported: "old", cur: o.unit === "hours" ? Math.round((+o.cur || 0) * 60) : (+o.cur || 0), status: st,
      started: o.start || "", finished: st === "finished" ? (o.end || "") : "", rating: +o.rating || 0, review: o.notes || "", year: o.year || "", coverUrl: "",
      cover: o.coverData || "", genres: o.genre ? [o.genre] : [], quotes: (o.quotes || []).map(q => ({ id: uid("q"), t: q.t, p: q.p || "", note: "", d: q.d || "" })) });
    if (b.unit === "minutes") { b.audioMin = Math.round((+o.total || 0) * 60); b.pages = 0; }
    if (o.sp != null && o.sp >= 0) b.oldSprite = o.sp;
    map[o.id] = b.id; DB.books.push(b); added++; });
  (j.sessions || []).forEach(s => { if (!map[s.book]) return; DB.sessions.push({ id: uid("s"), book: map[s.book], date: s.date, min: +s.min || 0, from: +s.from || 0, to: +s.to || 0, kind: DB.books.find(x => x.id === map[s.book]).unit === "minutes" ? "audio" : "read" }); });
  Object.entries(j.habits || {}).forEach(([k, h]) => { if (h && (h.r || h.l)) DB.days[k] = DB.days[k] || 1; });
  if (j.settings && j.settings.yearGoal) DB.settings.goal = +j.settings.yearGoal;
  saveDB(true); return { added, skipped: (j.books || []).length - added };
}
function exportBackup() { return JSON.stringify({ app: "my-book-tracker-android", version: 2, exported: new Date().toISOString(), ...DB }, null, 1); }
function restoreBackup(j) { if (j.app === "book-tracker") return importOldBackup(j); if (j.app === "my-book-tracker-android") { ["books", "sessions", "shelves", "days", "settings", "order"].forEach(k => { if (j[k]) DB[k] = j[k]; }); saveDB(true); return { added: DB.books.length, skipped: 0, replaced: true }; } throw new Error("unknown file"); }

/* ---------- what Android shows outside the app (widgets, reminders) ---------- */
function pushNative() {
  if (!BT || !BT.updateWidgets) return;
  const r = reading()[0], y = new Date().getFullYear();
  try { BT.updateWidgets(JSON.stringify({ book: r ? { id: r.id, title: r.title, author: r.author, cur: r.cur, pages: tot(r), unit: r.unit, pct: Math.round(pct(r)), cover: r.cover && !r.cover.includes("/") ? r.cover : "" } : null,
    streak: streak(), readToday: !!DB.days[today()], goal: DB.settings.goal, done: finishedIn(y).length, lang: DB.settings.lang,
    reminder: DB.settings.reminder })); } catch (e) {}
}
