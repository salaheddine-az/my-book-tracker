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
  DB.books.forEach(b => { if (!b.gfix) { b.gfix = 1; if (!b.tags && (b.genres || []).length) b.tags = b.genres.slice(); applyTags(b); } });
  if (DB.settings.autoBackup == null) DB.settings.autoBackup = true;
  DB.books.forEach(b => { if (b.unit === "percent" && +b.pages) { b.cur = Math.round((+b.cur || 0) / 100 * b.pages); b.unit = "pages"; } if (b.unit === "minutes" && b.audioMin == null) b.audioMin = +b.pages || 0; });
}
let saveTimer = null;
function saveDB(now) {
  clearTimeout(saveTimer);
  const go = () => { const j = JSON.stringify(DB); try { BT ? BT.saveDb(j) : localStorage.setItem("bt2-db", j); } catch (e) { console.error("save failed", e); } pushNative(); };
  if (now) go(); else saveTimer = setTimeout(go, 200);
}
document.addEventListener("visibilitychange", () => { if (document.hidden) saveDB(true); });

/* ---------- genres and series from library tags ---------- */
/* Online libraries tag books with hundreds of loose subjects ("franchise:Red Rising", "Large type books").
   These rules turn them into a short list of real genres. Order matters: the first rules win ties. */
const GENRE_RULES = [
  ["Science fiction", /science.?fiction|sci-?fi|ciencia.?ficci|science-fiction|space opera|cyberpunk|dystopi|time travel|خيال علمي/i],
  ["Fantasy", /fantas(y|ía|ie)|epic fantasy|magic|wizard|dragons?\b|fairies|faerie|sorcer|فانتازيا/i],
  ["Romance", /romance|romántic|love stor|man-woman relationships|romantic|رومانس/i],
  ["Thriller", /thriller|suspense|espionage|spy stor/i],
  ["Mystery & crime", /myster|detective|crime|murder|whodunit|noir|بوليسي/i],
  ["Horror", /horror|ghost stor|vampire|zombie|رعب/i],
  ["Historical fiction", /historical fiction|history.*fiction|novela histórica/i],
  ["Classics", /classic|clásico/i],
  ["Young adult", /young adult|teen fiction|juvenile fiction|ya fiction|joven adulto/i],
  ["Children's", /children|juvenile literature|picture book/i],
  ["Graphic novels", /comic|graphic novel|manga|bande dessinée/i],
  ["Poetry", /poetry|poems|poesía|شعر/i],
  ["Biography & memoir", /biograph|memoir|autobiograph|سيرة/i],
  ["Self-help", /self-help|self-improvement|self-actuali|self-reali|personal (development|growth)|\bhabit|motivation|success|تنمية بشرية|تطوير الذات/i],
  ["Business", /business|economics|management|entrepreneur|leadership|finance|investing/i],
  ["Psychology", /psycholog|علم النفس/i],
  ["Philosophy", /philosoph|فلسفة/i],
  ["Religion & spirituality", /religio|islam|christian|spiritual|quran|qur'an|bible|theolog|إسلام|دين/i],
  ["History", /^history|world war|history$|\bhistory of\b|historia|تاريخ/i],
  ["Science", /^science$|^science \/|popular science|physics|biology|astronomy|chemistry|neuroscience|evolution|cosmology/i],
  ["Humour", /humou?r|comedy|satire/i],
  ["Adventure", /adventure|aventura/i],
  ["Literary fiction", /literary fiction|^literature$|literary|(arabic|middle east|egyptian|english|american|french|russian|japanese|brazilian|portuguese|spanish|german|italian|turkish|persian) (fiction|literature)|أدب|رواي/i],
];
const NONFICTION = new Set(["Biography & memoir", "Self-help", "Business", "Psychology", "Philosophy", "Religion & spirituality", "History", "Science"]);
const NOISE = /^(nyt:|award:|collectionid:|form:|place:|person:|time:|franchise:|series:|serie:|lang:)|large type|new york times|accessible book|protected daisy|in library|open library|staff pick|reviewed|long now|bestseller|^readers$|translations? (into|from)|reading level|audiobook/i;
/* Every tag votes for one genre. Strong tags (like "SELF-HELP / Personal Growth") and early tags count more.
   A few stray tags (a comic edition, one "Islam" tag on a novel) cannot outvote the rest. */
function cleanGenres(tags) {
  const list = (tags || []).map(String), score = {};
  list.forEach((s, i) => {
    const ex = s.match(/^genre:(.+)$/i);
    if (ex) { GENRE_RULES.forEach(([g, re]) => { if (re.test(ex[1])) score[g] = (score[g] || 0) + 5; }); return; }
    if (NOISE.test(s)) return;
    const w = (/ \/ /.test(s) || (s === s.toUpperCase() && /[A-Z]{3}/.test(s)) ? 2 : 1) + (i < 12 ? 1 : 0);
    for (const [g, re] of GENRE_RULES) if (re.test(s)) { score[g] = (score[g] || 0) + w; break; }
  });
  const order = GENRE_RULES.map(r => r[0]);
  let gs = Object.keys(score).sort((a, b) => score[b] - score[a] || order.indexOf(a) - order.indexOf(b));
  if (!gs.length) return list.some(s => !NOISE.test(s) && /^fiction$|\bfiction\b|novels?$|ficción|روايات/i.test(s)) ? ["Fiction"] : [];
  const top = score[gs[0]], fictionTop = !NONFICTION.has(gs[0]);
  gs = gs.filter(g => score[g] >= Math.max(2, top * 0.34))
    .filter(g => g === gs[0] || (fictionTop ? !NONFICTION.has(g) || score[g] >= top : NONFICTION.has(g) || score[g] >= top))
    .filter(g => g !== "Graphic novels" || score[g] >= 4 || g === gs[0])
    .filter(g => g !== "Children's" || (score[g] >= 3 && !gs.includes("Young adult")) || g === gs[0]);
  if (gs.length > 1 && (gs[0] === "Young adult" || gs[0] === "Children's")) gs.push(gs.shift());
  return gs.slice(0, 3);
}
/* "series:Red_Rising_Saga" or "Serie:The_Empyrean" -> a series name (and the exact tag, to look the series up) */
function seriesFromTags(tags) {
  const ss = (tags || []).map(String).map(s => { const m = s.match(/^series?:\s*(.+)$/i); return m ? { tag: s, name: m[1].replace(/_/g, " ").replace(/\s*;\s*\d+.*$/, "").trim() } : null; }).filter(Boolean);
  if (!ss.length) return null;
  return ss.find(s => /saga|series|cycle|chronicles/i.test(s.name)) || ss[0];
}
/* "(The Hunger Games, #2)" in a title */
function seriesFromTitle(title) { const m = String(title || "").match(/\(([^()#]+?),?\s*#\s*(\d+(?:\.\d+)?)\)\s*$/); return m ? { name: m[1].trim(), no: +m[2] } : null; }
function applyTags(b, tags) {
  const all = tags && tags.length ? tags : (b.tags || b.genres || []);
  b.genres = cleanGenres(all);
  if (!b.series || (!b.series.name && !b.series.none)) { const s = seriesFromTags(all) || seriesFromTitle(b.title); if (s) b.series = { name: s.name, tag: s.tag || "", no: s.no || 0 }; }
  if (tags && tags.length) b.tags = all.filter(t => !NOISE.test(t)).slice(0, 40).concat(all.filter(t => /^series?:/i.test(t)).slice(0, 3));
}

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
  const day = opts.date || today();
  if (b.cur !== before) { b.log = (b.log || []).concat([{ d: day, from: before, to: b.cur }]).slice(-120); }
  if (b.status !== "reading" && b.status !== "finished") { b.status = "reading"; if (!b.started) b.started = today(); }
  if (b.cur !== before || opts.session) markDay(day, b.unit === "pages" ? Math.max(1, b.cur - before) : 1);
  if (opts.session) DB.sessions.push(Object.assign({ id: uid("s"), book: b.id, date: opts.date || today(), from: before, to: b.cur }, opts.session));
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
const finishedIn = y => { const Y = String(y), out = [];
  DB.books.forEach(b => { (b.reads || []).forEach(r => { if ((r.finished || "").startsWith(Y)) out.push({ ...b, finished: r.finished, rating: r.rating || 0, review: r.review || "", reread: true }); });
    if (b.status === "finished" && (b.finished || "").startsWith(Y)) out.push(b); });
  return out; };
function readAgain(b) {
  b.reads = (b.reads || []).concat([{ started: b.started || "", finished: b.finished || "", rating: b.rating || 0, review: b.review || "", moods: b.moods || [] }]);
  b.status = "reading"; b.started = today(); b.finished = ""; b.rating = 0; b.review = ""; b.moods = []; b.cur = 0; b.log = []; upsertBook(b);
}
const pagesOn = date => DB.sessions.filter(s => s.date === date && s.unit !== "minutes").reduce((a, s) => a + Math.max(0, (s.to || 0) - (s.from || 0)), 0) || (typeof DB.days[date] === "number" && DB.days[date] > 1 ? DB.days[date] : 0);
const pagesInYear = y => finishedIn(y).reduce((a, b) => a + (+b.pages || 0), 0);
/* how far you moved, per day, for one book (from the progress log; older books fall back to sessions) */
function progressDays(b) {
  const m = {}; const src = (b.log && b.log.length) ? b.log : DB.sessions.filter(s => s.book === b.id && sesKind(s) === (b.unit === "minutes" ? "audio" : "read"));
  src.forEach(e => { const d = e.to - e.from; if (d > 0) m[e.d || e.date] = (m[e.d || e.date] || 0) + d; }); return m;
}
/* your reading speed in pages per hour, from timed sessions (this book first, then all books) */
function readSpeed(b) {
  const calc = ss => { const ok = ss.filter(s => sesKind(s) === "read" && s.unit !== "percent" && +s.min >= 3 && s.to > s.from); const min = ok.reduce((a, s) => a + +s.min, 0), pg = ok.reduce((a, s) => a + s.to - s.from, 0); return min >= 30 && pg > 0 ? pg / min * 60 : 0; };
  return (b && calc(DB.sessions.filter(s => s.book === b.id))) || calc(DB.sessions);
}
/* pages (or minutes) a day for this book, only once you have moved on 3 different days */
function pace(b) {
  const m = progressDays(b), days = Object.keys(m).sort(); if (days.length < 3) return 0;
  const recent = days.filter(d => d >= iso(new Date(Date.now() - 13 * 864e5)));
  if (recent.length >= 2) { const first = recent[0], span = Math.max(1, Math.round((new Date(today() + "T00:00") - new Date(first + "T00:00")) / 864e5) + 1); return recent.reduce((a, d) => a + m[d], 0) / Math.max(span, 3); }
  const span = Math.max(1, Math.round((new Date(days[days.length - 1] + "T00:00") - new Date(days[0] + "T00:00")) / 864e5) + 1); return days.reduce((a, d) => a + m[d], 0) / Math.max(span, 3);
}
function finishEta(b) {
  const left = b.unit === "minutes" ? Math.max(0, tot(b) - (+b.cur || 0)) : pagesLeft(b); if (!left || !tot(b)) return null;
  const p = pace(b); if (!p) return null;
  const d = new Date(); d.setDate(d.getDate() + Math.max(1, Math.ceil(left / p))); return { date: d, perDay: Math.round(p) };
}
const hoursLeft = b => { if (b.unit === "minutes") return Math.max(0, tot(b) - (+b.cur || 0)) / 60; if (!+b.pages) return 0; return pagesLeft(b) / (readSpeed(b) || 45); };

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
/* the backup file: everything, plus covers you photographed yourself (online covers can be downloaded again) */
async function exportBackup() {
  const books = await Promise.all(DB.books.map(async b => {
    if (!b.cover || b.coverUrl || b.cover.startsWith("data:") || b.cover.includes("/")) return b;
    try { const r = await fetch(coverSrc(b)); if (!r.ok) return b; const blob = await r.blob();
      const data = await new Promise((res, rej) => { const fr = new FileReader(); fr.onload = () => res(fr.result); fr.onerror = rej; fr.readAsDataURL(blob); });
      return { ...b, cover: data }; } catch (e) { return b; } }));
  return JSON.stringify({ app: "my-book-tracker-android", version: 2, exported: new Date().toISOString(), ...DB, books, seriesCache: undefined });
}
/* a backup file is written to Downloads once a week, quietly */
let BACKING = false;
async function autoBackup(force) {
  if (!BT || !BT.autoBackup || BACKING || (!force && !DB.settings.autoBackup)) return false;
  if (!force && DB.lastBackup && Date.now() - DB.lastBackup < 7 * 864e5) return false;
  if (!DB.books.length) return false;
  BACKING = true; let r = "";
  try { const data = await exportBackup(); r = BT.autoBackup(data); if (r === "ok") DB.lastBackup = Date.now(); } catch (e) { r = String(e && e.message || e); } finally { BACKING = false; }
  if (r !== "ok") { DB.backupError = r || "failed"; saveDB(); return false; }
  DB.backupError = ""; saveDB(); return true;
}
function restoreBackup(j) { if (j.app === "book-tracker") return importOldBackup(j); if (j.app === "my-book-tracker-android") { ["books", "sessions", "shelves", "days", "settings", "order"].forEach(k => { if (j[k]) DB[k] = j[k]; }); DB.books.forEach(b => { if (!b.gfix) { b.gfix = 1; applyTags(b); } });
    if (BT) DB.books.forEach(b => { if (b.cover && b.cover.startsWith("data:")) { const id = uid("c"); if (BT.putBlob(id, b.cover.split(",")[1]) === "ok") b.cover = id; } });
    saveDB(true); return { added: DB.books.length, skipped: 0, replaced: true }; } throw new Error("unknown file"); }

/* ---------- what Android shows outside the app (widgets, reminders) ---------- */
function pushNative() {
  if (!BT || !BT.updateWidgets) return;
  const r = reading()[0], y = new Date().getFullYear();
  try { BT.updateWidgets(JSON.stringify({ book: r ? { id: r.id, title: r.title, author: r.author, cur: r.cur, pages: tot(r), unit: r.unit, pct: Math.round(pct(r)), cover: r.cover && !r.cover.includes("/") ? r.cover : "" } : null,
    streak: streak(), readToday: !!DB.days[today()], goal: DB.settings.goal, done: finishedIn(y).length, lang: DB.settings.lang,
    reminder: DB.settings.reminder })); } catch (e) {}
}
