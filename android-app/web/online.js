/* Online book data: Google Books + Open Library, merged. */
"use strict";
const ON = {};
async function getJSON(url, tries = 2, ms = 9000) {
  for (let a = 0; a < tries; a++) {
    const ctl = new AbortController(), t = setTimeout(() => ctl.abort(), ms);
    try { const r = await fetch(url, { signal: ctl.signal }); clearTimeout(t); if (r.ok) return await r.json(); if (r.status === 404) return null; }
    catch (e) { clearTimeout(t); }
    await new Promise(z => setTimeout(z, 500 + a * 700));
  }
  return null;
}
const yearOf = s => +((String(s || "").match(/\d{4}/) || [0])[0]) || "";
const olCover = id => id ? `https://covers.openlibrary.org/b/id/${id}-L.jpg` : "";
const gbCover = v => { const l = v.imageLinks || {}; const u = l.thumbnail || l.smallThumbnail || ""; return u ? u.replace("http:", "https:").replace("&edge=curl", "") + "&fife=w480" : ""; };
const isArabic = s => /[\u0600-\u06FF]/.test(s || "");
function fromOL(d) {
  return { src: "ol", title: d.title || "", author: (d.author_name || [])[0] || "", year: d.first_publish_year || "", pages: d.number_of_pages_median || 0,
    coverUrl: olCover(d.cover_i), isbn: (d.isbn || []).find(x => x.length === 13) || (d.isbn || [])[0] || "", olKey: d.key || "", editions: d.edition_count || 0,
    tags: (d.subject || []).slice(0, 200), lang: (d.language || [])[0] || "" };
}
function fromGB(it) {
  const v = it.volumeInfo || {}, ids = v.industryIdentifiers || [];
  return { src: "gb", title: v.title + (v.subtitle && v.title.length < 28 ? ": " + v.subtitle : ""), author: (v.authors || [])[0] || "", year: yearOf(v.publishedDate), pages: v.pageCount || 0,
    coverUrl: gbCover(v), isbn: (ids.find(x => x.type === "ISBN_13") || ids.find(x => x.type === "ISBN_10") || {}).identifier || "", gbId: it.id, tags: (v.categories || []).slice(0, 6),
    lang: v.language || "", desc: (v.description || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim(), publisher: v.publisher || "" };
}
/* clean genres and the series, worked out from a result's tags */
function withTags(r) { r.tags = r.tags || []; r.genres = cleanGenres(r.tags); const s = seriesFromTags(r.tags) || seriesFromTitle(r.title); r.series = s ? { name: s.name, tag: s.tag || "", no: s.no || 0 } : null; return r; }
const keyOf = r => normT(r.title).split(" ").slice(0, 6).join(" ") + "|" + normT(r.author).split(" ").pop();
function merge(lists) {
  const out = [], idx = {};
  lists.flat().forEach(r => {
    if (!r.title) return; const k = keyOf(r);
    if (idx[k] == null) { idx[k] = out.length; out.push({ ...r }); return; }
    const m = out[idx[k]];
    ["coverUrl", "isbn", "olKey", "gbId", "desc", "year", "publisher"].forEach(f => { if (!m[f] && r[f]) m[f] = r[f]; });
    if (!m.pages && r.pages) m.pages = r.pages; m.tags = (m.tags || []).concat(r.tags || []);
    if (r.src === "ol" && r.coverUrl && m.src === "gb") m.coverUrl = r.coverUrl;
    m.editions = Math.max(m.editions || 0, r.editions || 0);
  });
  out.forEach(withTags);
  return out;
}
/* how many of your words are in the title and author (0 to 1) */
function matchScore(r, q) { const words = normT(q).split(" ").filter(w => w.length > 1); if (!words.length) return 1; const hay = " " + normT(r.title + " " + r.author) + " "; return words.filter(w => hay.includes(" " + w)).length / words.length; }
ON.search = async q => {
  q = q.trim(); if (!q) return [];
  const e = encodeURIComponent(q);
  const [ol, gb] = await Promise.all([
    getJSON(`https://openlibrary.org/search.json?q=${e}&limit=15&fields=key,title,author_name,first_publish_year,number_of_pages_median,cover_i,isbn,language,edition_count,subject`),
    getJSON(`https://www.googleapis.com/books/v1/volumes?q=${e}&maxResults=15&printType=books`)]);
  const a = (ol && ol.docs || []).map(fromOL), b = (gb && gb.items || []).map(fromGB);
  const res = merge(isArabic(q) ? [b, a] : [a, b]); res.forEach(r => { r.match = Math.round(matchScore(r, q) * 4) / 4; });
  return res.sort((x, y) => (y.match - x.match) || (!!y.coverUrl - !!x.coverUrl) || ((y.editions || 0) - (x.editions || 0))).slice(0, 24);
};
ON.describe = async r => {
  if (r.desc) return r.desc;
  if (r.olKey) { const w = await getJSON(`https://openlibrary.org${r.olKey}.json`); const d = w && w.description; const t = typeof d === "string" ? d : d && d.value; if (t) return t.replace(/\r/g, "").split(/\n-{3,}|\n\(\[source/)[0].trim(); }
  if (r.isbn) { const g = await getJSON(`https://www.googleapis.com/books/v1/volumes?q=isbn:${r.isbn}`); const v = g && g.items && g.items[0]; if (v) return fromGB(v).desc; }
  return "";
};
ON.editions = async r => {
  const out = [];
  if (r.olKey) {
    const d = await getJSON(`https://openlibrary.org${r.olKey}/editions.json?limit=60`);
    (d && d.entries || []).forEach(e => { const lang = ((e.languages || [])[0] || {}).key || ""; out.push({ title: e.title || r.title, pages: e.number_of_pages || 0, year: yearOf(e.publish_date), format: e.physical_format || "",
      lang: lang.replace("/languages/", ""), publisher: (e.publishers || [])[0] || "", coverUrl: olCover((e.covers || []).find(c => c > 0)), isbn: (e.isbn_13 || e.isbn_10 || [])[0] || "" }); });
  }
  if (!out.length && r.title) {
    const g = await getJSON(`https://www.googleapis.com/books/v1/volumes?q=intitle:${encodeURIComponent(r.title)}+inauthor:${encodeURIComponent(normT(r.author).split(" ").pop() || "")}&maxResults=20`);
    (g && g.items || []).map(fromGB).forEach(x => out.push({ title: x.title, pages: x.pages, year: x.year, format: "", lang: x.lang, publisher: x.publisher, coverUrl: x.coverUrl, isbn: x.isbn }));
  }
  return out.filter(e => e.pages).sort((a, b) => (!!b.coverUrl - !!a.coverUrl) || ((b.year || 0) - (a.year || 0))).slice(0, 30);
};
ON.byIsbn = async isbn => {
  let r = null;
  const d = await getJSON(`https://openlibrary.org/api/books?bibkeys=ISBN:${isbn}&format=json&jscmd=data`, 3);
  const x = d && d["ISBN:" + isbn];
  if (x) r = { src: "ol", title: x.title + (x.subtitle && x.title.length < 28 ? ": " + x.subtitle : ""), author: ((x.authors || [])[0] || {}).name || "", pages: x.number_of_pages || 0, year: yearOf(x.publish_date),
    coverUrl: x.cover ? (x.cover.large || x.cover.medium) : "", isbn, olKey: "", tags: (x.subjects || []).slice(0, 60).map(s => s.name) }; withTags(r);
  const g = await getJSON(`https://www.googleapis.com/books/v1/volumes?q=isbn:${isbn}`);
  const v = g && g.items && g.items[0];
  if (v) { const gb = fromGB(v); r = r ? merge([[r], [gb]])[0] : gb; }
  if (r && !r.olKey) { const w = await getJSON(`https://openlibrary.org/isbn/${isbn}.json`); if (w && w.works && w.works[0]) r.olKey = w.works[0].key; }
  return r;
};
const SUBJECT_OF = { "Science fiction": "science_fiction", "Fantasy": "fantasy", "Romance": "romance", "Thriller": "thrillers", "Mystery & crime": "mystery_and_detective_stories", "Horror": "horror",
  "Historical fiction": "historical_fiction", "Classics": "classic_literature", "Young adult": "young_adult_fiction", "Children's": "juvenile_fiction", "Graphic novels": "graphic_novels", "Poetry": "poetry",
  "Biography & memoir": "biography", "Self-help": "self-help", "Business": "business", "Psychology": "psychology", "Philosophy": "philosophy", "Religion & spirituality": "religion", "History": "history",
  "Science": "science", "Humour": "humor", "Adventure": "adventure", "Literary fiction": "literary_fiction", "Fiction": "fiction" };
ON.suggest = async () => {
  const count = {};
  DB.books.filter(b => b.status === "finished" && (b.rating || 0) >= 4 || b.status === "reading" || b.status === "want").forEach(b => (b.genres || []).slice(0, 2).forEach((g, i) => { if (SUBJECT_OF[g]) count[g] = (count[g] || 0) + (b.status === "want" ? 1 : 2) - i * 0.5; }));
  const subj = Object.keys(count).sort((a, b) => count[b] - count[a]).slice(0, 3);
  if (!subj.length) subj.push("Fiction", "History");
  const have = new Set(DB.books.map(b => normT(b.title)));
  const rows = await Promise.all(subj.map(async g => { const d = await getJSON(`https://openlibrary.org/subjects/${SUBJECT_OF[g]}.json?limit=16`);
    return { subject: g, items: (d && d.works || []).filter(w => w.cover_id && !have.has(normT(w.title))).map(w => ({ src: "ol", title: w.title, author: ((w.authors || [])[0] || {}).name || "", coverUrl: olCover(w.cover_id), olKey: w.key, year: w.first_publish_year || "", genres: [g], tags: (w.subject || []).slice(0, 40) })) }; }));
  return rows.filter(r => r.items.length);
};

/* ---------- series: the books in it, in order ---------- */
const BOXSET = /box(ed)? set|boxset|omnibus|collection|\bbooks? \d+\s*[-–&]|trilogy\b.*\b(set|collection)|complete series|\bvolumes? \d+\s*[-–]/i;
function numFromSeries(s) { s = String(s); const m = s.match(/#\s*(\d{1,2})\b/) || s.match(/\bbook\s*(\d{1,2})\b/i) || s.match(/\bvol(?:ume)?\.?\s*(\d{1,2})\b/i) || s.match(/[\s,;:]\s*(\d{1,2})\s*$/); return m ? +m[1] : 0; }
ON.series = async b => {
  const s = b.series; if (!s || !s.name) return null;
  const cache = (DB.seriesCache || {})[normT(s.name)]; if (cache && Date.now() - cache.at < 7 * 864e5) return cache.items;
  const u = s.name.replace(/ /g, "_"), tries = [...new Set([s.tag, "series:" + s.name, "series:" + u, "Serie:" + u].filter(Boolean))];
  let docs = [];
  for (const tag of tries) {
    const d = await getJSON(`https://openlibrary.org/search.json?q=${encodeURIComponent('subject:"' + tag + '"')}&limit=40&sort=old&fields=key,title,author_name,first_publish_year,cover_i,number_of_pages_median,isbn`);
    if (d === null) return null;
    if (d.docs && d.docs.length) { docs = d.docs; break; }
  }
  const seen = new Set(), items = [];
  docs.forEach(d => { const k = normT(d.title); if (!d.title || BOXSET.test(d.title) || seen.has(k)) return; seen.add(k);
    items.push({ src: "ol", title: d.title, author: (d.author_name || [])[0] || "", year: d.first_publish_year || 0, pages: d.number_of_pages_median || 0, coverUrl: olCover(d.cover_i), olKey: d.key, isbn: (d.isbn || []).find(x => x.length === 13) || "", no: 0 }); });
  /* editions often say which book it is ("Red Rising, 5", "#6"): take the most common number */
  const list = items.slice(0, 20); let k = 0;
  await Promise.all(Array.from({ length: 4 }, async () => { while (k < list.length) { const it = list[k++];
    const e = await getJSON(`https://openlibrary.org${it.olKey}/editions.json?limit=60&fields=series`, 1, 8000); const c = {};
    ((e && e.entries) || []).forEach(x => (x.series || []).forEach(z => { const n = numFromSeries(z); if (n) c[n] = (c[n] || 0) + 1; }));
    const best = Object.keys(c).sort((a, b2) => c[b2] - c[a])[0]; if (best) it.no = +best; } }));
  const byYear = items.slice().sort((a, b2) => (a.year || 9999) - (b2.year || 9999));
  const used = new Set(items.filter(x => x.no).map(x => x.no));
  if (used.size) { const gaps = []; for (let n = 1; gaps.length < items.length && n < 80; n++) if (!used.has(n)) gaps.push(n);
    byYear.filter(x => !x.no).forEach((x, i) => { const g = gaps[i]; if (g && g <= Math.max(...used) + 1) x.no = g; }); }
  items.sort((a, b2) => (a.no || 99) - (b2.no || 99) || byYear.indexOf(a) - byYear.indexOf(b2));
  DB.seriesCache = DB.seriesCache || {}; DB.seriesCache[normT(s.name)] = { at: Date.now(), items }; saveDB();
  return items;
};

/* After an import or restore: find covers and missing details online, a few at a time. */
let FILLING = false;
async function fillMissing(onProgress) {
  if (FILLING) return; FILLING = true; let found = 0;
  try {
    const todo = DB.books.filter(b => (!b.cover && !b.coverUrl && !b.lookedUp) || !b.tagsDone).slice(0, 60);
    for (const b of todo) {
      if (!navigator.onLine) break;
      const want = normT(b.title), au = normT(b.author).split(" ").pop() || "";
      let res = null;
      try { res = await ON.search(b.title + (b.author ? " " + b.author : "")); } catch (e) {}
      if (res === null) break;
      const same = r => (normT(r.title) === want || normT(r.title).includes(want) || want.includes(normT(r.title))) && (!au || normT(r.author).includes(au));
      const hit = res.find(r => same(r) && r.coverUrl) || res.find(same)
        || res.find(r => r.coverUrl && normT(r.title).split(" ").slice(0, 3).join(" ") === want.split(" ").slice(0, 3).join(" "));
      const needCover = !b.cover && !b.coverUrl;
      b.lookedUp = true; b.tagsDone = true;
      if (hit) {
        if (needCover && hit.coverUrl) { b.coverUrl = hit.coverUrl; found++; }
        if (!(+b.pages) && hit.pages && b.unit !== "minutes") b.pages = hit.pages; if (!b.olKey) b.olKey = hit.olKey || ""; if (!b.isbn) b.isbn = hit.isbn || ""; if (!b.year && hit.year) b.year = hit.year;
        if ((hit.tags || []).length) applyTags(b, hit.tags);
        upsertBook(b); if (needCover) keepCover(b); if (onProgress) onProgress(found);
      } else saveDB();
      await new Promise(z => setTimeout(z, 600));
    }
  } finally { FILLING = false; }
  return found;
}
