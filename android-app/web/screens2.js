/* Screens: Library, shelves, search & adding books, editions, book details. */
"use strict";
const UI = { libView: localStorage.getItem("bt2-libview") || "list", q: "", res: null, loading: false, tab: "overview", sug: null };

/* ---------- Library ---------- */
SCREENS.library = arg => {
  const shelves = allShelves(), cur = arg || "all", sh = shelves.find(s => s.id === cur);
  let list = cur === "all" ? DB.books.slice() : sh ? shelfBooks(sh) : DB.books.slice();
  list.sort((a, b) => (a.status === "reading" ? -1 : 0) - (b.status === "reading" ? -1 : 0) || (b.touched || 0) - (a.touched || 0));
  const dragOK = cur === "want" && UI.libView === "list" && list.length > 1;
  if (cur === "want") list.sort(wantOrder);
  const chip = (id, label, n, color) => `<a class="chip ${cur === id ? "on" : ""}" href="#library/${id}" data-shelf="${id}">${color ? `<i class="dot" style="background:${color}"></i>` : ""}<span dir="auto">${esc(t(label))}</span> <span class="n">${num(n)}</span></a>`;
  const row = b => `<div class="lrow${dragOK ? " dr" : ""}" data-id="${b.id}"><div class="lact"><button data-st="finished" data-b="${b.id}" class="fin">${ico("check", 20, 2.6)}<span>${t("Finished")}</span></button><button data-st="${b.status === "reading" ? "want" : "reading"}" data-b="${b.id}" class="rd">${b.status === "reading" ? ico("lib", 20) : ico("play", 20)}<span>${t(b.status === "reading" ? "Want to read" : "Reading")}</span></button></div>
    <button class="lmain" data-open="${b.id}">${coverHTML(b, "sm")}<span class="ltxt"><b dir="auto">${esc(b.title)}</b><span class="mut" dir="auto">${esc(b.author)}${statusLine(b)}</span>${b.status === "reading" ? `<span class="bar sm"><i style="width:${pct(b)}%"></i></span>` : b.rating ? `<span class="rt">${starsText(b.rating)}</span>` : ""}</span>${b.status === "reading" ? `<span class="mut">${Math.round(pct(b))}%</span>` : ""}${dragOK ? `<span class="handle" aria-label="${t("Drag to reorder")}">≡</span>` : ""}</button></div>`;
  const tile = b => `<button class="tile" data-open="${b.id}">${coverHTML(b)}${b.status === "reading" ? `<span class="bar sm"><i style="width:${pct(b)}%"></i></span>` : b.rating ? `<span class="rt">${starsText(b.rating)}</span>` : `<span class="tag">${t(stLabel(b.status))}</span>`}<b dir="auto">${esc(b.title)}</b></button>`;
  return `<section class="screen lib">${statusBar()}<div class="tint" aria-hidden="true"></div>
    <header class="top"><h1>${t("Library")}</h1><div class="segi"><button aria-label="${t("Grid view")}" class="${UI.libView === "grid" ? "on" : ""}" data-view="grid">${ico("grid", 18)}</button><button aria-label="${t("List view")}" class="${UI.libView === "list" ? "on" : ""}" data-view="list">${ico("list", 18)}</button></div></header>
    <a class="searchbar" href="#search">${ico("search", 18)}<span>${tf("Search your books and millions more")}</span></a>
    <div class="hscroll chips" id="shelfchips">${chip("all", "All", DB.books.length)}${shelves.map(s => chip(s.id, s.name, shelfBooks(s).length, s.builtin ? "" : s.color)).join("")}<a class="chip dash" href="#shelves">+ ${t("Shelf")}</a></div>
    ${list.length ? (UI.libView === "grid" ? `<div class="grid3">${list.map(tile).join("")}</div>` : `<div class="lrows">${list.map(row).join("")}</div>`) : `<div class="empty">${ico("lib", 40, 1.5)}<p>${t(cur === "all" ? "No books yet." : "This shelf is empty.")}</p><a class="btn pri" href="#search">${t("Find a book")}</a></div>`}
    <p class="hint">${dragOK ? t("Drag ≡ to put your list in the order you want to read it") : t("Swipe a book left for quick actions · long-press a shelf to edit it")}</p>
  </section>`;
};
SCREENS.library.after = () => {
  document.querySelectorAll("[data-view]").forEach(x => x.onclick = () => { UI.libView = x.dataset.view; localStorage.setItem("bt2-libview", UI.libView); hap(); render(); });
  document.querySelectorAll(".lrow").forEach(swipeRow);
  const lr = $(".lrows"); if (lr && lr.querySelector(".handle")) dragRows(lr);
  document.querySelectorAll("[data-st]").forEach(x => x.onclick = e => { e.stopPropagation(); const b = book(x.dataset.b), st = x.dataset.st; if (!b) return; hap("success");
    if (st === "finished") openFinish(b.id); else { b.status = st; if (st === "reading" && !b.started) b.started = today(); upsertBook(b); render(); toast(t(st === "reading" ? "Moved to Reading" : "Moved to Want to read")); } });
};
/* drag ≡ to reorder the want-to-read list */
function dragRows(list) {
  let drag = null;
  list.addEventListener("click", e => { if (e.target.closest(".handle")) { e.stopPropagation(); e.preventDefault(); } }, true);
  list.addEventListener("pointerdown", e => { const h = e.target.closest(".handle"); if (!h) return; e.preventDefault(); const row = h.closest(".lrow"); drag = { row, y: e.clientY }; row.classList.add("dragging"); try { h.setPointerCapture(e.pointerId); } catch (er) {} hap("long"); });
  list.addEventListener("pointermove", e => { if (!drag) return; const dy = e.clientY - drag.y; drag.row.style.transform = `translateY(${dy}px)`;
    const rows = [...list.querySelectorAll(".lrow")], i = rows.indexOf(drag.row), h = drag.row.offsetHeight;
    if (dy > h * .55 && rows[i + 1]) { rows[i + 1].after(drag.row); drag.y += rows[i + 1].offsetHeight; drag.row.style.transform = `translateY(${e.clientY - drag.y}px)`; hap(); }
    else if (dy < -h * .55 && rows[i - 1]) { rows[i - 1].before(drag.row); drag.y -= rows[i - 1].offsetHeight; drag.row.style.transform = `translateY(${e.clientY - drag.y}px)`; hap(); } });
  const end = () => { if (!drag) return; drag.row.style.transform = ""; drag.row.classList.remove("dragging");
    [...list.querySelectorAll(".lrow")].forEach((r, i) => { const b = book(r.dataset.id); if (b) b.q = i; }); saveDB(); pushNative(); drag = null; };
  list.addEventListener("pointerup", end); list.addEventListener("pointercancel", end);
}
function sesRow(s) {
  const audio = sesKind(s) === "audio", d = Math.max(0, (+s.to || 0) - (+s.from || 0)), pctU = s.unit === "percent";
  const what = audio ? tf("{0} min listened", num(+s.min || d)) + (s.sec ? " · " + esc(s.sec) : "") : d ? (pctU ? tf("+{0}%", num(d)) : tf("{0} pages", num(d))) : t("Read");
  return `<button class="srow" data-ses="${s.id}"><span class="sk ${audio ? "au" : ""}">${ico(audio ? "head" : "book", 16)}</span><span class="grow"><b>${fmtDate(s.date + "T00:00", { weekday: "short", day: "numeric", month: "short" })}</b><span class="mut">${what}${s.min && !audio ? " · " + tf("{0} min", num(s.min)) : ""}</span></span><span class="chev">›</span></button>`;
}
function editSession(id) {
  const s = DB.sessions.find(x => x.id === id); if (!s) return; let kind = sesKind(s);
  const lab = () => kind === "audio" ? [t("Started at minute"), t("Ended at minute")] : s.unit === "percent" ? [t("From %"), t("To %")] : [t("From page"), t("To page")];
  const el = openSheet(`<h3 class="sh-t">${t("Edit session")}</h3>
    <div class="seg kind"><button data-k="read" class="${kind === "read" ? "on" : ""}">${ico("book", 16)}<span>${t("Reading")}</span></button><button data-k="audio" class="${kind === "audio" ? "on" : ""}">${ico("head", 16)}<span>${t("Audiobook")}</span></button></div>
    <div class="row2"><label class="fld grow"><span>${t("Date")}</span><input id="sD" type="date" value="${s.date}" max="${today()}"></label><label class="fld grow"><span>${t("Minutes")}</span><input id="sM" type="number" inputmode="numeric" min="0" value="${+s.min || 0}"></label></div>
    <div class="row2"><label class="fld grow"><span id="lF">${lab()[0]}</span><input id="sF" type="number" inputmode="numeric" min="0" value="${+s.from || 0}"></label><label class="fld grow"><span id="lT">${lab()[1]}</span><input id="sT" type="number" inputmode="numeric" min="0" value="${+s.to || 0}"></label></div>
    <label class="fld"><span>${t("Chapter or section (optional)")}</span><input id="sS" dir="auto" value="${esc(s.sec || "")}"></label>
    <button class="btn pri big full" id="sSave">${t("Save")}</button><button class="btn txt red full" id="sDel">${t("Delete session")}</button>`);
  el.querySelectorAll("[data-k]").forEach(x => x.onclick = () => { kind = x.dataset.k; el.querySelectorAll("[data-k]").forEach(y => y.classList.toggle("on", y === x)); el.querySelector("#lF").textContent = lab()[0]; el.querySelector("#lT").textContent = lab()[1]; hap(); });
  el.querySelector("#sSave").onclick = () => { s.date = el.querySelector("#sD").value || s.date; s.min = Math.max(0, +el.querySelector("#sM").value || 0); s.from = Math.max(0, +el.querySelector("#sF").value || 0); s.to = Math.max(0, +el.querySelector("#sT").value || 0);
    s.sec = el.querySelector("#sS").value.trim(); s.kind = kind; if (kind === "audio") s.unit = "minutes"; else if (s.unit === "minutes") s.unit = "pages"; DB.days[s.date] = DB.days[s.date] || 1; saveDB(); closeSheet(); hap("success"); toast(t("Saved")); render(); };
  el.querySelector("#sDel").onclick = () => { if (!confirm(t("Delete this session?"))) return; DB.sessions = DB.sessions.filter(x => x.id !== id);
    if (!DB.sessions.some(x => x.date === s.date)) delete DB.days[s.date]; saveDB(); closeSheet(); hap(); toast(t("Session deleted")); render(); };
}
const serNo = n => DB.settings.lang === "ar" ? num(n) : "#" + num(n);
const lenText = h => h < 1 ? tf("{0} min", num(Math.max(5, Math.round(h * 12) * 5))) : tf("~{0} h", num(Math.round(h)));
const durText = m => m < 60 ? tf("{0} min", num(Math.round(m))) : tf("{0} h {1} min", num(Math.floor(m / 60)), num(Math.round(m % 60)));
/* the book's reading timer: total time so far + start / resume */
function timerRow(b) {
  const ss = DB.sessions.filter(s => s.book === b.id), audio = b.unit === "minutes";
  const read = ss.filter(s => sesKind(s) === "read"), rm = read.reduce((a, s) => a + (+s.min || 0), 0), lm = ss.filter(s => sesKind(s) === "audio").reduce((a, s) => a + (+s.min || 0), 0);
  const live = SES && SES.book === b.id;
  const info = audio ? (lm ? tf("{0} listened", durText(lm)) : t("No listening logged yet")) : rm ? tf("{0} read · {1} sessions", durText(rm), num(read.length)) : t("No reading time yet");
  const btn = audio ? `<button class="btn glass" data-listen="${b.id}">${ico("head", 15)}<span>${t("Log listening")}</span></button>`
    : live ? `<a class="btn glass live" href="#session/${b.id}"><i class="pulse"></i><span>${t("Reading now")}</span></a>`
    : `<button class="btn glass" data-session="${b.id}">${ico("play", 15)}<span>${t("Start timer")}</span></button>`;
  return `<div class="trow">${ico(audio ? "head" : "clock", 16)}<span class="mut grow">${info}</span>${btn}</div>`;
}
/* description: 4 lines, then "More" */
function foldDesc() { const d = $("#bdesc"), m = $("#descMore"); if (!d || !m) return; requestAnimationFrame(() => { const over = d.scrollHeight > d.clientHeight + 4; m.hidden = !over;
  m.onclick = () => { const open = d.classList.toggle("open"); m.textContent = t(open ? "Less" : "More"); hap(); }; }); }
/* earlier reads of this book */
function readsHTML(b) { const r = (b.reads || []).filter(x => x.finished); if (!r.length) return "";
  return `<div class="reads"><b>${r.length === 1 ? t("Read once before") : tf("Read {0} times before", num(r.length))}</b>${r.slice().reverse().map(x => `<div class="rrd"><span>${tf("Finished {0}", fmtDate(x.finished + "T00:00", { day: "numeric", month: "short", year: "numeric" }))}</span>${x.rating ? `<span class="rt">${starsText(x.rating)}</span>` : ""}</div>${x.review ? `<p class="mut" dir="auto">“${esc(x.review)}”</p>` : ""}`).join("")}</div>`; }
function askReadAgain(b) {
  const el = openSheet(`<h3 class="sh-t">${t("Read it again?")}</h3><p class="mut">${t("Your first read stays in your history: its date, rating and review. Progress starts again from the beginning.")}</p>
    <button class="btn pri big full" id="raGo">${ico("play", 16)}<span>${t("Start re-reading")}</span></button>`);
  el.querySelector("#raGo").onclick = () => { readAgain(b); closeSheet(); hap("success"); toast(t("Moved to Reading")); render(); };
}
/* ---------- series ---------- */
function editSeries(b) {
  const s = b.series || {};
  const el = openSheet(`<h3 class="sh-t">${t("Series")}</h3>
    <div class="row2"><label class="fld grow"><span>${t("Series name")}</span><input id="srN" dir="auto" value="${esc(s.name || "")}" placeholder="${t("e.g. Red Rising Saga")}"></label><label class="fld" style="width:96px"><span>${t("Book #")}</span><input id="srNo" type="number" inputmode="decimal" min="0" step="0.5" value="${s.no || ""}"></label></div>
    <button class="btn pri big full" id="srSave">${t("Save")}</button>${s.name ? `<button class="btn txt red full" id="srDel">${t("Not part of a series")}</button>` : ""}`);
  el.querySelector("#srSave").onclick = () => { const n = el.querySelector("#srN").value.trim(), no = +el.querySelector("#srNo").value || 0;
    if (!n) return toast(t("Add the series name"));
    b.series = { name: n, tag: s.name && normT(s.name) === normT(n) ? s.tag || "" : "", no }; upsertBook(b); closeSheet(); hap("success"); render(); };
  const d = el.querySelector("#srDel"); if (d) d.onclick = () => { b.series = { name: "", tag: "", no: 0, none: true }; upsertBook(b); closeSheet(); render(); };
}
async function openSeries(b) {
  const s = b.series; if (!s || !s.name) return editSeries(b);
  const el = openSheet(`<div class="sh-head"><div><b dir="auto">${esc(s.name)}</b><span class="mut">${t("Series")}</span></div><button class="btn txt" id="srEdit">${t("Edit")}</button></div><div id="srList"><p class="mut c">${t("Looking up the series…")}</p></div>`, { cls: "tall" });
  el.querySelector("#srEdit").onclick = () => editSeries(b);
  const mine = DB.books.filter(x => x.series && x.series.name && normT(x.series.name) === normT(s.name));
  let items = null; try { items = await ON.series(b); } catch (e) {}
  const box = el.querySelector("#srList"); if (!box || !box.isConnected) return;
  const lib = ttl => DB.books.find(x => normT(x.title) === normT(ttl)) || null;
  let rows = (items || []).map(it => ({ it, b: lib(it.title) }));
  /* your own books in this series that the list missed */
  mine.forEach(x => { if (!rows.some(r => r.b && r.b.id === x.id)) rows.push({ it: { title: x.title, author: x.author, year: x.year, no: x.series.no || 0 }, b: x }); });
  rows.forEach(r => { if (r.b && r.b.series && r.b.series.no) r.it.no = r.b.series.no; });
  rows.sort((a, c) => (a.it.no || 99) - (c.it.no || 99) || (a.it.year || 9999) - (c.it.year || 9999));
  if (!rows.length) { box.innerHTML = `<p class="mut c">${items === null ? t("Couldn't reach the book services. Check your internet and try again.") : t("No other books found for this series yet.")}</p>`; return; }
  const done = r => r.b && (r.b.status === "finished" || (r.b.reads || []).some(x => x.finished));
  const lastDone = rows.reduce((m, r, i) => done(r) || (r.b && r.b.status === "reading") ? i : m, -1);
  const next = rows.findIndex((r, i) => i > lastDone && !done(r) && !(r.b && r.b.status === "reading"));
  const known = rows.filter(r => r.it.no).length;
  box.innerHTML = `${next >= 0 ? `<p class="mut lab">${t("Next in the series")}</p>` : ""}` + rows.map((r, i) => {
    const st = r.b ? (done(r) ? `<span class="tag ok">${ico("check", 13, 2.6)} ${t("Read")}</span>` : r.b.status === "reading" ? `<span class="tag">${t("Reading")}</span>` : `<span class="tag">${t(stLabel(r.b.status))}</span>`) : "";
    return `<div class="rrow srs${i === next ? " next" : ""}"><span class="sno">${r.it.no ? serNo(r.it.no) : "·"}</span>${coverHTML(r.b || r.it, "sm")}<button class="rtxt" data-sr="${i}"><b dir="auto">${esc(r.it.title)}</b><span class="mut">${r.it.year ? r.it.year : ""}${i === next ? " · " + t("Up next") : ""}</span>${st}</button>${r.b ? "" : `<button class="round sm" data-sradd="${i}" aria-label="${t("Add")}">${ico("plus", 16, 2.4)}</button>`}</div>`; }).join("")
    + (known < rows.length ? `<p class="hint">${t("Order follows the book numbers the libraries list, then publication year. Set a number from a book's Series option if one is off.")}</p>` : "");
  if (next > 0) { const n = box.querySelectorAll(".srs")[next]; if (n) setTimeout(() => n.scrollIntoView({ block: "center", behavior: "smooth" }), 200); }
  box.querySelectorAll("[data-sr]").forEach(x => x.onclick = () => { const r = rows[+x.dataset.sr]; closeSheet(true); if (r.b) go("book/" + r.b.id); else openAdd({ ...r.it, tags: [], series: { name: s.name, tag: s.tag || "", no: r.it.no || 0 } }); });
  box.querySelectorAll("[data-sradd]").forEach(x => x.onclick = () => { const r = rows[+x.dataset.sradd]; closeSheet(true); openAdd({ ...r.it, tags: [], series: { name: s.name, tag: s.tag || "", no: r.it.no || 0 } }); });
}
const stLabel = s => ({ reading: "Reading", want: "Want to read", finished: "Finished", dnf: "Did not finish" })[s] || s;
const statusLine = b => b.status === "finished" && b.finished ? " · " + tf("Finished {0}", fmtDate(b.finished + "T00:00", { month: "short", year: "numeric" })) : b.status === "want" ? " · " + t("Want to read") : b.status === "dnf" ? " · " + t("Did not finish") : "";
const starsText = r => "★".repeat(Math.floor(r)) + (r % 1 ? "½" : "");
function swipeRow(row) {
  const main = row.querySelector(".lmain"); let st = null; const W = 192, rtl = document.dir === "rtl";
  row.addEventListener("touchstart", e => { if (e.target.closest(".handle")) { st = null; return; } st = { x: e.touches[0].clientX, y: e.touches[0].clientY, dx: row.classList.contains("open") ? (rtl ? W : -W) : 0, base: row.classList.contains("open") ? (rtl ? W : -W) : 0, lock: null }; }, { passive: true });
  row.addEventListener("touchmove", e => { if (!st) return; const dx = e.touches[0].clientX - st.x, dy = e.touches[0].clientY - st.y;
    if (st.lock === null) st.lock = Math.abs(dx) > Math.abs(dy) + 4 ? "x" : Math.abs(dy) > 6 ? "y" : null; if (st.lock !== "x") return;
    let v = st.base + dx; v = rtl ? Math.max(0, Math.min(W + 30, v)) : Math.min(0, Math.max(-W - 30, v)); st.dx = v; main.style.transition = "none"; main.style.transform = `translateX(${v}px)`; if (e.cancelable) e.preventDefault(); }, { passive: false });
  row.addEventListener("touchend", () => { if (!st) return; const open = Math.abs(st.dx) > W / 2; main.style.transition = ""; main.style.transform = open ? `translateX(${rtl ? W : -W}px)` : ""; if (open !== row.classList.contains("open")) hap(); row.classList.toggle("open", open);
    if (st.lock === "x") { row.dataset.swiped = "1"; setTimeout(() => delete row.dataset.swiped, 300); } st = null; });
}

/* ---------- Edit shelves ---------- */
let EDIT_SHELF = null;
SCREENS.shelves = () => {
  const ss = allShelves();
  return `<section class="screen">${statusBar()}<header class="top start"><a class="round" href="#library" aria-label="${t("Back")}">${ico("back", 20, 2.4)}</a><h1>${t("Your shelves")}</h1></header>
    <p class="mut pad">${t("Tap a shelf to rename it. Drag ≡ to reorder.")}</p>
    <div class="card list" id="shelfList">${ss.map(s => EDIT_SHELF === s.id && !s.builtin ? `<div class="shrow edit" data-id="${s.id}"><div class="shl"><span class="handle" aria-label="${t("Drag to reorder")}">≡</span><i class="dot" style="background:${s.color}"></i><input id="shName" value="${esc(s.name)}" dir="auto" aria-label="${t("Shelf name")}"></div>
        <span class="mut lab">${t("Colour")}</span><div class="swatches">${SHELF_COLORS.map(c => `<button class="sw ${c === s.color ? "on" : ""}" data-c="${c}" style="background:${c}" aria-label="${c}"></button>`).join("")}</div>
        <div class="row2"><button class="btn pri" id="shSave">${t("Save")}</button><button class="btn glass" id="shPick">${tf("Pick books · {0}", num(shelfBooks(s).length))}</button><button class="btn txt red" id="shDel">${t("Delete")}</button></div></div>`
      : `<div class="shrow" data-id="${s.id}"><span class="handle" aria-label="${t("Drag to reorder")}">≡</span><i class="dot" style="background:${s.color}"></i><button class="shname" data-edit="${s.id}" dir="auto">${esc(t(s.name))}</button><span class="mut">${num(shelfBooks(s).length)}${s.builtin ? " · " + t("built in") : ""}</span>${s.builtin ? "" : `<span class="mut">✎</span>`}</div>`).join("")}</div>
    <button class="btn dashed full" id="newShelf">+ ${t("New shelf")}</button></section>`;
};
SCREENS.shelves.after = () => {
  document.querySelectorAll("[data-edit]").forEach(x => x.onclick = () => { const s = allShelves().find(z => z.id === x.dataset.edit); if (s && !s.builtin) { EDIT_SHELF = s.id; render(); setTimeout(() => { const i = $("#shName"); if (i) { i.focus(); i.select(); } }, 50); } });
  const s = DB.shelves.find(z => z.id === EDIT_SHELF);
  if (s) {
    let color = s.color;
    document.querySelectorAll(".sw").forEach(x => x.onclick = () => { color = x.dataset.c; document.querySelectorAll(".sw").forEach(y => y.classList.toggle("on", y === x)); hap(); });
    $("#shSave").onclick = () => { const n = $("#shName").value.trim(); if (n) s.name = n; s.color = color; EDIT_SHELF = null; saveDB(); hap("success"); render(); };
    $("#shDel").onclick = () => { if (confirm(tf("Delete the shelf \"{0}\"? Its books stay in your library.", s.name))) { deleteShelf(s.id); EDIT_SHELF = null; render(); } };
    $("#shPick").onclick = () => pickBooks(s);
  }
  $("#newShelf").onclick = () => { const n = prompt(t("Name of the new shelf")); if (n && n.trim()) { const ns = addShelf(n.trim()); EDIT_SHELF = null; render(); toast(tf("Shelf \"{0}\" created", ns.name)); } };
  /* drag to reorder */
  const list = $("#shelfList"); let drag = null;
  list.addEventListener("pointerdown", e => { const h = e.target.closest(".handle"); if (!h) return; const row = h.closest(".shrow"); drag = { row, y: e.clientY, id: row.dataset.id }; row.classList.add("dragging"); h.setPointerCapture(e.pointerId); hap("long"); });
  list.addEventListener("pointermove", e => { if (!drag) return; const dy = e.clientY - drag.y; drag.row.style.transform = `translateY(${dy}px)`;
    const rows = [...list.querySelectorAll(".shrow")], i = rows.indexOf(drag.row), h = drag.row.offsetHeight;
    if (dy > h * .6 && rows[i + 1]) { rows[i + 1].after(drag.row); drag.y += rows[i + 1].offsetHeight; drag.row.style.transform = `translateY(${e.clientY - drag.y}px)`; hap(); }
    else if (dy < -h * .6 && rows[i - 1]) { rows[i - 1].before(drag.row); drag.y -= rows[i - 1].offsetHeight; drag.row.style.transform = `translateY(${e.clientY - drag.y}px)`; hap(); } });
  const end = () => { if (!drag) return; drag.row.style.transform = ""; drag.row.classList.remove("dragging"); DB.order = [...list.querySelectorAll(".shrow")].map(r => r.dataset.id); saveDB(); drag = null; };
  list.addEventListener("pointerup", end); list.addEventListener("pointercancel", end);
};
document.addEventListener("DOMContentLoaded", () => onLongPress(document.body, "[data-shelf]", el => { const id = el.dataset.shelf; EDIT_SHELF = DB.shelves.some(s => s.id === id) ? id : null; go("shelves"); }));
function pickBooks(s) {
  const sorted = DB.books.slice().sort((a, b) => a.title.localeCompare(b.title));
  const el = openSheet(`<h3 class="sh-t">${tf("Books on \"{0}\"", `<span dir="auto">${esc(s.name)}</span>`)}</h3><div class="picklist">${sorted.map(b => `<label class="pick"><input type="checkbox" value="${b.id}" ${(b.shelves || []).includes(s.id) ? "checked" : ""}>${coverHTML(b, "xs")}<span dir="auto">${esc(b.title)}</span></label>`).join("")}</div>
    <button class="btn pri big full" id="pkSave">${t("Save")}</button>`, { cls: "tall" });
  el.querySelector("#pkSave").onclick = () => { el.querySelectorAll("input").forEach(i => { const b = book(i.value); b.shelves = (b.shelves || []).filter(x => x !== s.id); if (i.checked) b.shelves.push(s.id); }); saveDB(); closeSheet(); render(); hap("success"); };
}

/* ---------- Search (your books + online) ---------- */
SCREENS.search = () => `<section class="screen search">${statusBar()}
  <header class="top start"><a class="round" href="#library" aria-label="${t("Back")}" onclick="if(history.length>1){history.back();return false}">${ico("back", 20, 2.4)}</a>
  <label class="sbox">${ico("search", 18)}<input id="q" type="search" enterkeyhint="search" value="${esc(UI.q)}" placeholder="${t("Title, author or ISBN")}" aria-label="${t("Search")}" dir="auto"><button class="round sm" id="scanBtn" aria-label="${t("Scan a barcode")}">${ico("scan", 20)}</button></label></header>
  <div id="results"></div></section>`;
SCREENS.search.after = () => {
  const q = $("#q"); setTimeout(() => { if (!UI.q) q.focus(); }, 250); drawResults();
  let tm = null; q.addEventListener("input", () => { UI.q = q.value; clearTimeout(tm); drawResults(true); tm = setTimeout(runSearch, 450); });
  q.addEventListener("keydown", e => { if (e.key === "Enter") { clearTimeout(tm); runSearch(); q.blur(); } });
  $("#scanBtn").onclick = scanBarcode;
  if (!UI.q && !UI.sug) ON.suggest().then(s => { UI.sug = s; if (ROUTE.name === "search" && !UI.q) drawResults(); }).catch(() => {});
};
let searchSeq = 0;
async function runSearch() {
  const q = UI.q.trim(); if (!q) { UI.res = null; return drawResults(); }
  if (/^[0-9Xx-]{10,17}$/.test(q)) { const isbn = cleanIsbn(q); UI.loading = true; drawResults(); const r = await ON.byIsbn(isbn); UI.loading = false; UI.res = r ? [r] : []; return drawResults(); }
  const my = ++searchSeq; UI.loading = true; drawResults(); const res = await ON.search(q).catch(() => null); if (my !== searchSeq) return; UI.loading = false; UI.res = res; drawResults();
}
function drawResults(localOnly) {
  const box = $("#results"); if (!box) return; const q = normT(UI.q);
  const mine = q ? DB.books.filter(b => normT(b.title + " " + b.author + " " + b.isbn).includes(q)).slice(0, 6) : [];
  const resRow = (r, i) => `<div class="rrow">${coverHTML(r, "sm")}<button class="rtxt" data-res="${i}"><b dir="auto">${esc(r.title)}</b><span class="mut" dir="auto">${esc(r.author)}${r.year ? " · " + r.year : ""}${r.pages ? " · " + tf("{0} p", num(r.pages)) : ""}</span></button><button class="round sm" data-add="${i}" aria-label="${tf("Add {0}", esc(r.title))}">${ico("plus", 20, 2.4)}</button></div>`;
  let h = "";
  if (!q) {
    h += `<div class="sec-h"><h3>${t("Scan or search")}</h3></div><p class="mut pad">${t("Type a title, author or ISBN. Results come from Google Books and Open Library, in English and Arabic.")}</p>`;
    if (UI.sug && UI.sug.length) UI.sug.forEach((row, k) => { h += `<div class="sec-h"><h3>${tf("More {0}", esc(row.subject))}</h3></div><div class="hscroll covers">${row.items.map((r, i) => `<button class="cvbtn" data-sug="${k}:${i}" aria-label="${esc(r.title)}">${coverHTML(r)}</button>`).join("")}</div>`; });
  } else {
    if (mine.length) h += `<p class="lab2">${t("IN YOUR LIBRARY")}</p>` + mine.map(b => `<div class="rrow">${coverHTML(b, "sm")}<button class="rtxt" data-open="${b.id}"><b dir="auto">${esc(b.title)}</b><span class="mut" dir="auto">${esc(b.author)} · ${t(stLabel(b.status))}</span></button></div>`).join("");
    h += `<p class="lab2">${t("FROM GOOGLE BOOKS & OPEN LIBRARY")}${UI.res && !localOnly ? " · " + num(UI.res.length) : ""}</p>`;
    if (UI.loading || localOnly) h += `<div class="skel"><i></i><i></i><i></i></div>`;
    else if (UI.res === null) h += `<p class="mut pad">${t("Couldn't reach the book databases. Check your connection.")}</p>`;
    else if (!UI.res.length) h += `<p class="mut pad">${t("No matches online.")}</p>`;
    else h += UI.res.map(resRow).join("");
    h += `<button class="btn dashed full" id="manual">${t("Not here? Add it yourself")}</button>`;
  }
  box.innerHTML = h;
  box.querySelectorAll("[data-res],[data-add]").forEach(x => x.onclick = () => openAdd(UI.res[+(x.dataset.res ?? x.dataset.add)]));
  box.querySelectorAll("[data-sug]").forEach(x => x.onclick = () => { const [k, i] = x.dataset.sug.split(":"); openAdd(UI.sug[+k].items[+i]); });
  const m = box.querySelector("#manual"); if (m) m.onclick = () => editBook(null, { title: UI.q });
}
async function scanBarcode() {
  if (!BT || !BT.scanBarcode) { toast(t("Scanning works in the Android app")); return; }
  const code = await nativeAsync("scanBarcode"); if (!code) return;
  const isbn = cleanIsbn(code); hap("success"); toast(t("Looking up the book…"));
  const have = DB.books.find(b => b.isbn === isbn); if (have) return go("book/" + have.id);
  const r = await ON.byIsbn(isbn); if (!r) { toast(t("Couldn't find that book. You can add it yourself.")); return editBook(null, { isbn }); }
  openAdd(r);
}

/* ---------- Add a found book ---------- */
function openAdd(r) {
  if (!r) return; const dup = existing(r.title, r.author);
  let shelves = new Set(), ed = null, fmt = "book";
  const draw = () => { const it = ed ? { ...r, ...ed } : r; return `<div class="add-top">${coverHTML(it, "md")}<div><b class="ttl" dir="auto">${esc(r.title)}</b><span class="mut" dir="auto">${esc(r.author)}${it.year ? " · " + it.year : ""}</span>
    <button class="chip edc" id="edPick">${it.pages ? tf("{0} pages", num(it.pages)) : t("Pages unknown")}${ed && ed.format ? " · " + esc(ed.format) : ""} · ${t("Change edition")}</button></div></div>
    ${dup ? `<p class="warn">${t("This book is already in your library.")} <a href="#book/${dup.id}">${t("Open it")}</a></p>` : ""}
    <div class="seg kind"><button data-fmt="book" class="${fmt === "book" ? "on" : ""}">${ico("book", 16)}<span>${t("Book")}</span></button><button data-fmt="audio" class="${fmt === "audio" ? "on" : ""}">${ico("head", 16)}<span>${t("Audiobook")}</span></button></div>
    <p class="mut lab">${t("Add to")}</p><div class="grid3b"><button class="btn pri" data-as="reading">${t("Reading now")}</button><button class="btn glass" data-as="want">${t("Want to read")}</button><button class="btn glass" data-as="finished">${t("Finished")}</button></div>
    ${DB.shelves.length ? `<p class="mut lab">${t("Shelves")}</p><div class="chips wrap">${DB.shelves.map(s => `<button class="chip ${shelves.has(s.id) ? "on" : ""}" data-sh="${s.id}"><i class="dot" style="background:${s.color}"></i><span dir="auto">${esc(s.name)}</span></button>`).join("")}</div>` : ""}
    <div id="desc" class="desc mut"></div>`; };
  const el = openSheet(draw(), { cls: "tall" });
  const wire = () => {
    el.querySelectorAll("[data-fmt]").forEach(x => x.onclick = () => { fmt = x.dataset.fmt; el.querySelectorAll("[data-fmt]").forEach(y => y.classList.toggle("on", y === x)); hap(); });
    el.querySelectorAll("[data-sh]").forEach(x => x.onclick = () => { const id = x.dataset.sh; shelves.has(id) ? shelves.delete(id) : shelves.add(id); x.classList.toggle("on"); hap(); });
    el.querySelector("#edPick").onclick = () => openEditions(r, null, e => { ed = e; el.innerHTML = '<div class="grab"></div>' + draw(); wire(); desc(); });
    el.querySelectorAll("[data-as]").forEach(x => x.onclick = () => { const st = x.dataset.as, it = ed ? { ...r, ...ed, title: r.title } : r;
      const b = newBook({ title: it.title, author: it.author, pages: +it.pages || 0, coverUrl: it.coverUrl || "", isbn: it.isbn || "", year: it.year || "", olKey: r.olKey || "", gbId: r.gbId || "", genres: r.genres || [], tags: r.tags || [], series: r.series || null, tagsDone: !!(r.tags || []).length, desc: r.desc || "",
        edition: ed ? { format: ed.format, year: ed.year, lang: ed.lang, publisher: ed.publisher } : null, status: st === "finished" ? "want" : st, started: st === "reading" ? today() : "", shelves: [...shelves], unit: fmt === "audio" ? "minutes" : "pages", audioMin: fmt === "audio" ? 0 : undefined });
      upsertBook(b); keepCover(b); ON.describe(r).then(d => { if (d && !b.desc) { b.desc = d; upsertBook(b); } }).catch(() => {});
      closeSheet(); hap("success");
      if (st === "finished") openFinish(b.id); else { toast(tf("Added: {0}", b.title)); if (st === "reading") go("home"); else render(); } });
  };
  const desc = () => ON.describe(r).then(d => { const x = el.querySelector("#desc"); if (x && d) { x.textContent = d.length > 420 ? d.slice(0, 420) + "…" : d; x.dir = dirOf(d); } }).catch(() => {});
  wire(); desc();
}

/* ---------- Choose an edition ---------- */
async function openEditions(r, then, onPick) {
  const el = openSheet(`<h3 class="sh-t">${t("Choose your edition")}</h3><p class="mut">${t("Pick the one you're holding, so pages and finish dates are right.")}</p><div id="eds"><div class="skel"><i></i><i></i><i></i></div></div>`, { cls: "tall" });
  const eds = await ON.editions(r).catch(() => []); const box = el.querySelector("#eds"); if (!box) return;
  if (!eds.length) { box.innerHTML = `<p class="mut">${t("No editions found online. You can type the page count instead.")}</p>`; return; }
  box.innerHTML = eds.map((e, i) => `<button class="rrow edrow" data-e="${i}">${coverHTML({ title: e.title, coverUrl: e.coverUrl }, "sm")}<span class="rtxt"><b dir="auto">${esc(e.title)}</b><span class="mut">${[e.format, e.year, e.publisher, e.lang && e.lang.toUpperCase()].filter(Boolean).map(esc).join(" · ")}</span><span class="ac">${tf("{0} pages", num(e.pages))}</span></span></button>`).join("");
  box.querySelectorAll("[data-e]").forEach(x => x.onclick = () => { const e = eds[+x.dataset.e]; hap("success");
    if (onPick) { closeSheet(true); onPick(e); return; }
    const b = r.id ? r : null; if (b) { b.pages = e.pages; b.edition = { format: e.format, year: e.year, lang: e.lang, publisher: e.publisher }; if (e.coverUrl && !b.cover) { b.coverUrl = e.coverUrl; keepCover(b); } if (e.isbn) b.isbn = e.isbn; upsertBook(b); }
    closeSheet(true); if (then) then(); else render(); });
}

/* ---------- Book details ---------- */
SCREENS.book = id => {
  const b = book(id); if (!b) return SCREENS.library();
  const eta = b.status === "reading" ? finishEta(b) : null, mins = DB.sessions.filter(s => s.book === b.id && sesKind(s) === "read").reduce((a, s) => a + (+s.min || 0), 0), spd = readSpeed(b) || 45;
  const ses = DB.sessions.filter(s => s.book === b.id).sort((a, c) => a.date < c.date ? 1 : -1);
  const tab = UI.tab;
  const pin = b.status === "reading" ? `<div class="card pin"><div class="grow"><span><b>${progressText(b)}</b>${eta ? ` <span class="mut">· ${tf("finish ~{0}", fmtDate(eta.date))}</span>` : ""}</span><span class="bar"><i style="width:${pct(b)}%"></i></span></div><button class="btn pri" data-update="${b.id}">${t("Update")}</button>${timerRow(b)}</div>`
    : b.status === "want" ? `<div class="row2 pad"><button class="btn pri big grow" data-startb="${b.id}">${ico("play", 16)}<span>${t("Start reading")}</span></button></div>`
    : b.status === "finished" ? `<div class="card pin"><div class="grow"><b>${t("Finished")}${b.finished ? " · " + fmtDate(b.finished + "T00:00", { day: "numeric", month: "short", year: "numeric" }) : ""}</b>${b.review ? `<span class="mut" dir="auto">“${esc(b.review)}”</span>` : ""}</div><button class="btn glass" data-reread="${b.id}">${t("Read again")}</button></div>` : "";
  const stats = [[tot(b) ? num(tot(b)) : "–", b.unit === "minutes" ? "minutes" : "pages"], [tot(b) ? lenText(b.unit === "minutes" ? (tot(b) / 60) : (tot(b) / spd)) : "–", b.unit === "minutes" ? "to listen" : "to read"], [b.genres && b.genres[0] ? esc(t(b.genres[0])) : "–", "genre"], [mins ? durText(mins) : "–", "you've read"]];
  const notes = (b.quotes || []).map(q => `<figure class="qcard"><blockquote dir="auto">${esc(q.t)}</blockquote>${q.note ? `<p class="mut" dir="auto">${esc(q.note)}</p>` : ""}<figcaption>${q.p ? tf("Page {0}", esc(q.p)) + " · " : ""}${q.d ? fmtDate(q.d + "T00:00") : ""}<button class="txt red" data-delq="${q.id}">${t("Delete")}</button></figcaption></figure>`).join("");
  return `<section class="screen detail"><div class="glow" aria-hidden="true">${coverHTML(b)}</div>${statusBar()}
    <header class="top"><button class="round dark" onclick="history.length>1?history.back():go('library')" aria-label="${t("Back")}">${ico("back", 20, 2.4)}</button><button class="round dark" id="moreB" aria-label="${t("More actions")}">${ico("more", 20)}</button></header>
    <div class="dh">${coverHTML(b, "lg")}<div class="dht"><h1 dir="auto">${esc(b.title)}</h1><span class="sub" dir="auto">${esc(b.author)}${b.year ? " · " + b.year : ""}</span>${b.rating ? `<span class="rt big">${starsText(b.rating)}</span>` : ""}
      ${b.series && b.series.name ? `<button class="chip ser" id="serB">${ico("lib", 14)}<span dir="auto">${esc(b.series.name)}${b.series.no ? " · " + serNo(b.series.no) : ""}</span></button>` : ""}
      <button class="chip edc" id="edB">${b.unit === "minutes" ? (tot(b) ? tf("{0} min", num(tot(b))) : t("Length?")) : b.pages ? tf("{0} p", num(b.pages)) : t("Pages?")}${b.edition && b.edition.format ? " · " + esc(b.edition.format) : ""} · ${t("Change")}</button></div></div>
    ${pin}
    <div class="seg tabs" role="tablist">${[["overview", "Overview"], ["notes", tf("Notes · {0}", num((b.quotes || []).length))], ["sessions", tf("Sessions · {0}", num(ses.length))]].map(([k, l]) => `<button role="tab" aria-selected="${tab === k}" class="${tab === k ? "on" : ""}" data-tab="${k}">${t(l)}</button>`).join("")}</div>
    ${tab === "overview" ? `<div class="stats4">${stats.map(s => `<div><b${s[1] === "genre" && String(s[0]).length > 9 ? ' class="wrap"' : ""}>${s[0]}</b><span>${t(s[1])}</span></div>`).join("")}</div>
      ${(b.moods || []).length ? `<div class="chips wrap pad">${b.moods.map(m => `<span class="chip sm">${t(m)}</span>`).join("")}</div>` : ""}
      <div class="pad"><p class="desc fold" id="bdesc" dir="${dirOf(b.desc)}">${esc(b.desc.trim()) || `<span class="mut">${t("Loading the description…")}</span>`}</p><button class="btn txt more" id="descMore" hidden>${t("More")}</button>${readsHTML(b)}</div>`
    : tab === "notes" ? `<div class="pad"><div class="row2"><button class="btn glass grow" id="capQ2">${ico("cam", 18)}<span>${t("Capture from page")}</span></button><button class="btn glass grow" id="typeQ">${t("Type a quote")}</button></div>${notes || `<p class="mut c">${t("No quotes yet.")}</p>`}</div>`
    : `<div class="pad"><div class="row2 sesact"><button class="btn glass grow" data-session="${b.id}">${ico("play", 15)}<span>${t("Reading session")}</span></button><button class="btn glass grow" data-listen="${b.id}">${ico("head", 15)}<span>${t("Log listening")}</span></button></div>${ses.length ? ses.map(s => sesRow(s)).join("") : `<p class="mut c">${t("Reading sessions you time will show here.")}</p>`}</div>`}
  </section>`;
};
SCREENS.book.after = id => {
  const b = book(id); if (!b) return;
  document.querySelectorAll("[data-tab]").forEach(x => x.onclick = () => { UI.tab = x.dataset.tab; hap(); render(); });
  document.querySelectorAll("[data-ses]").forEach(x => x.onclick = () => editSession(x.dataset.ses));
  const st = document.querySelector("[data-startb]"); if (st) st.onclick = () => { startReading(b); hap("success"); render(); };
  const rr = document.querySelector("[data-reread]"); if (rr) rr.onclick = () => askReadAgain(b);
  const sb = $("#serB"); if (sb) sb.onclick = () => openSeries(b);
  foldDesc();
  $("#edB").onclick = () => b.unit === "minutes" ? askPages(b, render, true) : openEditions(b);
  $("#moreB").onclick = () => bookMenu(b);
  const c1 = $("#capQ2"); if (c1) c1.onclick = () => captureQuote(b.id); const c2 = $("#typeQ"); if (c2) c2.onclick = () => typeQuote(b);
  document.querySelectorAll("[data-delq]").forEach(x => x.onclick = () => { b.quotes = b.quotes.filter(q => q.id !== x.dataset.delq); upsertBook(b); render(); });
  if (!b.desc && (b.olKey || b.isbn || b.gbId)) ON.describe(b).then(d => { b.desc = d || " "; upsertBook(b); const el = $("#bdesc"); if (el) { el.textContent = d || t("No description available."); el.dir = dirOf(d); foldDesc(); } }).catch(() => {});
  else if (!b.desc.trim()) { const el = $("#bdesc"); if (el) el.textContent = t("No description available."); }
};
function bookMenu(b) {
  const el = openSheet(`<h3 class="sh-t" dir="auto">${esc(b.title)}</h3><div class="menu">
    <button data-a="edit">${ico("edit", 20)}<span>${t("Edit details")}</span></button><button data-a="cover">${ico("cam", 20)}<span>${t("Change cover photo")}</span></button>
    ${b.status !== "finished" ? `<button data-a="finish">${ico("check", 20)}<span>${t("Mark as finished")}</span></button>` : ""}${b.status === "reading" ? `<button data-a="dnf">${ico("x", 20)}<span>${t("Did not finish")}</span></button>` : ""}
    ${b.unit === "minutes" ? `<button data-a="topages">${ico("book", 20)}<span>${t("Track as a book (pages)")}</span></button>` : `<button data-a="toaudio">${ico("head", 20)}<span>${t("Track as an audiobook (minutes)")}</span></button>`}<button data-a="listen">${ico("head", 20)}<span>${t("Log audiobook listening")}</span></button><button data-a="series">${ico("lib", 20)}<span>${t(b.series && b.series.name ? "Series" : "Set series")}</span></button>${b.status === "finished" ? `<button data-a="reread">${ico("play", 20)}<span>${t("Read again")}</span></button>` : ""}<button data-a="share">${ico("share", 20)}<span>${t("Share card")}</span></button><button data-a="del" class="red">${ico("trash", 20)}<span>${t("Remove from library")}</span></button></div><input type="file" accept="image/*" id="coverFile" hidden>`);
  const f = el.querySelector("#coverFile");
  f.onchange = async () => { const file = f.files[0]; if (!file) return; const blob = await shrink(file); const id = await saveCoverBlob(blob); if (id) { b.cover = id; upsertBook(b); closeSheet(); render(); hap("success"); } };
  el.querySelectorAll("[data-a]").forEach(x => x.onclick = () => { const a = x.dataset.a;
    if (a === "cover") return f.click(); closeSheet(true);
    if (a === "listen") return logListening(b.id);
    if (a === "series") return b.series && b.series.name ? openSeries(b) : editSeries(b);
    if (a === "reread") return askReadAgain(b);
    if (a === "topages" || a === "toaudio") { const audio = a === "toaudio", p0 = pct(b);
      if (!audio && b.audioMin != null && +b.audioMin === +b.pages) { b.unit = "pages"; upsertBook(b); } else switchUnit(b, audio ? "minutes" : (b.printUnit === "percent" ? "pages" : b.printUnit || "pages"));
      hap("success"); toast(t(audio ? "Now tracked as an audiobook" : "Now tracked in pages"));
      if (!tot(b)) return askPages(b, () => { b.cur = Math.round(p0 / 100 * tot(b)); upsertBook(b); render(); }, audio); return render(); }
    if (a === "edit") editBook(b); else if (a === "finish") openFinish(b.id); else if (a === "share") shareCard(b);
    else if (a === "dnf") { b.status = "dnf"; upsertBook(b); render(); } else if (a === "del" && confirm(tf("Remove \"{0}\" from your library?", b.title))) { removeBook(b.id); go("library"); } });
}
async function shrink(file) { const bmp = await createImageBitmap(file); const w = Math.min(600, bmp.width), h = Math.round(bmp.height * w / bmp.width); const c = document.createElement("canvas"); c.width = w; c.height = h; c.getContext("2d").drawImage(bmp, 0, 0, w, h); return await new Promise(r => c.toBlob(r, "image/jpeg", .86)); }
function editBook(b, pre = {}) {
  const isNew = !b; b = b || newBook(pre);
  const el = openSheet(`<h3 class="sh-t">${t(isNew ? "Add a book yourself" : "Edit details")}</h3>
    <label class="fld"><span>${t("Title")}</span><input id="eT" dir="auto" value="${esc(b.title)}"></label><label class="fld"><span>${t("Author")}</span><input id="eA" dir="auto" value="${esc(b.author)}"></label>
    <div class="row2"><label class="fld grow"><span>${t(b.unit === "minutes" ? "Total minutes" : "Pages")}</span><input id="eP" type="number" inputmode="numeric" value="${(b.unit === "minutes" ? +b.audioMin : +b.pages) || ""}"></label><label class="fld grow"><span>${t("Year")}</span><input id="eY" inputmode="numeric" value="${esc(b.year)}"></label></div>
    <label class="fld"><span>${t("Cover photo")}</span><input id="eC" type="file" accept="image/*"></label>
    ${isNew ? `<div class="grid3b"><button class="btn pri" data-as="reading">${t("Reading now")}</button><button class="btn glass" data-as="want">${t("Want to read")}</button><button class="btn glass" data-as="finished">${t("Finished")}</button></div>` : `<button class="btn pri big full" id="eSave">${t("Save")}</button>`}`, { cls: "tall" });
  const save = async st => { b.title = el.querySelector("#eT").value.trim(); if (!b.title) return toast(t("Add a title")); b.author = el.querySelector("#eA").value.trim(); if (b.unit === "minutes") b.audioMin = +el.querySelector("#eP").value || 0; else b.pages = +el.querySelector("#eP").value || 0; b.year = el.querySelector("#eY").value.trim();
    const f = el.querySelector("#eC").files[0]; if (f) { const id = await saveCoverBlob(await shrink(f)); if (id) b.cover = id; }
    if (st) { b.status = st === "finished" ? "want" : st; if (st === "reading") b.started = today(); }
    upsertBook(b); closeSheet(); hap("success"); if (st === "finished") openFinish(b.id); else if (isNew) { toast(tf("Added: {0}", b.title)); go("book/" + b.id); } else render(); };
  el.querySelectorAll("[data-as]").forEach(x => x.onclick = () => save(x.dataset.as)); const s = el.querySelector("#eSave"); if (s) s.onclick = () => save();
}
