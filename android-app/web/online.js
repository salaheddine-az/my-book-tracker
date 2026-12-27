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
    genres: (d.subject || []).slice(0, 4), lang: (d.language || [])[0] || "" };
}
function fromGB(it) {
  const v = it.volumeInfo || {}, ids = v.industryIdentifiers || [];
  return { src: "gb", title: v.title + (v.subtitle && v.title.length < 28 ? ": " + v.subtitle : ""), author: (v.authors || [])[0] || "", year: yearOf(v.publishedDate), pages: v.pageCount || 0,
    coverUrl: gbCover(v), isbn: (ids.find(x => x.type === "ISBN_13") || ids.find(x => x.type === "ISBN_10") || {}).identifier || "", gbId: it.id, genres: (v.categories || []).slice(0, 3),
    lang: v.language || "", desc: (v.description || "").replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim(), publisher: v.publisher || "" };
}
const keyOf = r => normT(r.title).split(" ").slice(0, 6).join(" ") + "|" + normT(r.author).split(" ").pop();
function merge(lists) {
  const out = [], idx = {};
  lists.flat().forEach(r => {
    if (!r.title) return; const k = keyOf(r);
    if (idx[k] == null) { idx[k] = out.length; out.push({ ...r }); return; }
    const m = out[idx[k]];
    ["coverUrl", "isbn", "olKey", "gbId", "desc", "year", "publisher"].forEach(f => { if (!m[f] && r[f]) m[f] = r[f]; });
    if (!m.pages && r.pages) m.pages = r.pages; if ((r.genres || []).length && !(m.genres || []).length) m.genres = r.genres;
    if (r.src === "ol" && r.coverUrl && m.src === "gb") m.coverUrl = r.coverUrl;
    m.editions = Math.max(m.editions || 0, r.editions || 0);
  });
  return out;
}
ON.search = async q => {
  q = q.trim(); if (!q) return [];
  const e = encodeURIComponent(q);
  const [ol, gb] = await Promise.all([
    getJSON(`https://openlibrary.org/search.json?q=${e}&limit=15&fields=key,title,author_name,first_publish_year,number_of_pages_median,cover_i,isbn,language,edition_count,subject`),
    getJSON(`https://www.googleapis.com/books/v1/volumes?q=${e}&maxResults=15&printType=books`)]);
  const a = (ol && ol.docs || []).map(fromOL), b = (gb && gb.items || []).map(fromGB);
  const res = merge(isArabic(q) ? [b, a] : [a, b]);
  return res.sort((x, y) => (!!y.coverUrl - !!x.coverUrl) || ((y.editions || 0) - (x.editions || 0))).slice(0, 24);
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
    coverUrl: x.cover ? (x.cover.large || x.cover.medium) : "", isbn, olKey: "", genres: (x.subjects || []).slice(0, 3).map(s => s.name) };
  const g = await getJSON(`https://www.googleapis.com/books/v1/volumes?q=isbn:${isbn}`);
  const v = g && g.items && g.items[0];
  if (v) { const gb = fromGB(v); r = r ? merge([[r], [gb]])[0] : gb; }
  if (r && !r.olKey) { const w = await getJSON(`https://openlibrary.org/isbn/${isbn}.json`); if (w && w.works && w.works[0]) r.olKey = w.works[0].key; }
  return r;
};
ON.suggest = async () => {
  const fav = DB.books.filter(b => b.status === "finished" && (b.rating || 0) >= 4 || b.status === "reading").flatMap(b => b.genres || []);
  const subj = [...new Set(fav.map(s => s.toLowerCase().replace(/[^a-z ]/g, "").trim()).filter(s => s && s.length < 30))].slice(0, 3);
  if (!subj.length) subj.push("fiction", "history");
  const have = new Set(DB.books.map(b => normT(b.title)));
  const rows = await Promise.all(subj.map(async s => { const d = await getJSON(`https://openlibrary.org/subjects/${encodeURIComponent(s.replace(/ /g, "_"))}.json?limit=14`);
    return { subject: s, items: (d && d.works || []).filter(w => w.cover_id && !have.has(normT(w.title))).map(w => ({ src: "ol", title: w.title, author: ((w.authors || [])[0] || {}).name || "", coverUrl: olCover(w.cover_id), olKey: w.key, year: w.first_publish_year || "", genres: [s] })) }; }));
  return rows.filter(r => r.items.length);
};

/* After an import or restore: find covers and missing details online, a few at a time. */
let FILLING = false;
async function fillMissing(onProgress) {
  if (FILLING) return; FILLING = true; let found = 0;
  try {
    const todo = DB.books.filter(b => !b.cover && !b.coverUrl && !b.lookedUp).slice(0, 60);
    for (const b of todo) {
      if (!navigator.onLine) break;
      const want = normT(b.title), au = normT(b.author).split(" ").pop() || "";
      let res = null;
      try { res = await ON.search(b.title + (b.author ? " " + b.author : "")); } catch (e) {}
      if (res === null) break;
      const hit = res.find(r => r.coverUrl && (normT(r.title).includes(want) || want.includes(normT(r.title))) && (!au || normT(r.author).includes(au)))
        || res.find(r => r.coverUrl && normT(r.title).split(" ").slice(0, 3).join(" ") === want.split(" ").slice(0, 3).join(" "));
      b.lookedUp = true;
      if (hit) {
        b.coverUrl = hit.coverUrl; if (!(+b.pages) && hit.pages) b.pages = hit.pages; if (!b.olKey) b.olKey = hit.olKey || ""; if (!b.isbn) b.isbn = hit.isbn || "";
        if (!(b.genres || []).length && hit.genres) b.genres = hit.genres; if (!b.year && hit.year) b.year = hit.year; found++;
        upsertBook(b); keepCover(b); if (onProgress) onProgress(found);
      } else saveDB();
      await new Promise(z => setTimeout(z, 600));
    }
  } finally { FILLING = false; }
  return found;
}
