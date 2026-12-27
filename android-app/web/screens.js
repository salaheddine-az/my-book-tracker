/* Screens: Home, update dial, reading session, quote capture, finishing a book. */
"use strict";
const SCREENS = {};
const statusBar = () => '<div class="sb-pad" aria-hidden="true"></div>';

/* ---------- Home ---------- */
SCREENS.home = () => {
  const r = reading(), y = new Date().getFullYear(), hr = new Date().getHours();
  const greet = t(hr < 12 ? "Good morning" : hr < 18 ? "Good afternoon" : "Good evening") + (DB.settings.name ? (DB.settings.lang === "ar" ? "، " : ", ") + esc(DB.settings.name) : "");
  const next = DB.books.filter(b => b.status === "want").sort(wantOrder).slice(0, 10);
  const first = r[0];
  const stage = first ? `<div class="glow" aria-hidden="true" id="homeGlow">${coverHTML(first)}</div>` : '<div class="glow empty" aria-hidden="true"></div>';
  const items = r.map(b => { const hl = hoursLeft(b); return `<div class="st-item" data-id="${b.id}">
      <button class="cvbtn st-cv" data-open="${b.id}" aria-label="${esc(b.title)}">${coverHTML(b)}</button>
      <h2 class="st-t" dir="auto">${esc(b.title)}</h2>
      <p class="st-m"><span dir="auto">${esc(b.author)}</span>${b.author ? " · " : ""}${progressText(b)}</p>
      <div class="bar"><i style="width:${pct(b)}%"></i></div>
      <div class="st-act"><button class="btn pri big" data-update="${b.id}">${t("Update")}</button>
      ${b.unit === "minutes" ? `<button class="btn glass big" data-listen="${b.id}">${ico("head", 16)}<span>${t("Log listening")}</span></button>` : `<button class="btn glass big" data-session="${b.id}">${ico("play", 16)}<span>${t("Read")}${hl > 0 ? " · " + hoursText(hl) : ""}</span></button>`}</div></div>`; }).join("");
  const empty = `<div class="st-item"><div class="st-ph">${ico("lib", 46, 1.6)}</div><h2 class="st-t">${t("What are you reading?")}</h2><p class="st-m">${t("Search, scan a barcode, or pick from your list.")}</p>
    <div class="st-act"><a class="btn pri big" href="#search">${ico("search", 18)}<span>${t("Find a book")}</span></a></div></div>`;
  return `<section class="screen home">${stage}${statusBar()}
    <header class="top"><div><span class="sub">${fmtDate(Date.now(), { weekday: "long", day: "numeric", month: "short" })}</span><b class="hello">${greet}</b></div>
    <a class="round" href="#search" aria-label="${t("Add a book")}">${ico("plus", 20, 2.4)}</a></header>
    <div class="stage${r.length > 1 ? " multi" : ""}">${r.length ? `<div class="track" id="track">${items}</div>${r.length > 1 ? `<div class="dots">${r.map((_, i) => `<i class="${i ? "" : "on"}"></i>`).join("")}</div>` : ""}` : empty}</div>
    <p class="quiet"><b>${tf("{0} of {1}", num(finishedIn(y).length), num(DB.settings.goal))}</b> ${t("books")} · <b class="ac">${tf("{0}-day", num(streak()))}</b> ${t("streak")} · <b>${num(pagesOn(today()))}</b> ${t("pages today")}</p>
    ${weekCard()}${quoteCard()}
    ${next.length ? `<div class="sec-h"><h3>${t("Up next")}</h3><a href="#library/want">${t("See all")}</a></div><div class="hscroll covers">${next.map(b => `<button class="cvbtn" data-open="${b.id}" aria-label="${esc(b.title)}">${coverHTML(b)}</button>`).join("")}</div>` : ""}
  </section>`;
};
SCREENS.home.after = () => {
  const tr = $("#track"); if (!tr) return;
  tr.addEventListener("scroll", () => { clearTimeout(tr._t); tr._t = setTimeout(() => { const i = Math.round(Math.abs(tr.scrollLeft) / tr.clientWidth), it = tr.children[i]; if (!it) return;
    document.querySelectorAll(".dots i").forEach((d, k) => d.classList.toggle("on", k === i)); const b = book(it.dataset.id), g = $("#homeGlow"); if (b && g && g.dataset.id !== b.id) { g.dataset.id = b.id; g.innerHTML = coverHTML(b); } hap(); }, 90); }, { passive: true });
};
function weekCard() {
  const d = new Date(), mon = new Date(d.getFullYear(), d.getMonth(), d.getDate() - (d.getDay() + 6) % 7);
  const days = Array.from({ length: 7 }, (_, i) => { const x = new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i), k = iso(x);
    return `<span class="wd${DB.days[k] ? " on" : ""}${k === today() ? " now" : ""}${k > today() ? " fut" : ""}"><small>${fmtDate(x, { weekday: "narrow" })}</small><i></i></span>`; }).join("");
  const min = DB.sessions.filter(s => s.date === today()).reduce((a, s) => a + (+s.min || 0), 0), goal = DB.settings.dailyMin || 30;
  return `<a class="week card" href="#you"><div class="wdays">${days}</div><div class="wmin" style="--p:${Math.min(100, Math.round(min / goal * 100))}"><b>${num(Math.round(min))}</b><span>${tf("of {0} min", num(goal))}</span></div></a>`;
}
function quoteCard() {
  const all = []; DB.books.forEach(b => (b.quotes || []).forEach(q => all.push([q, b]))); if (!all.length) return "";
  const n = Math.floor(Date.now() / 864e5) % all.length, [q, b] = all[n];
  return `<a class="qcard card" href="#quotes"><span class="ql">${t("From your notes")}</span><p dir="auto">“${esc(q.t.length > 180 ? q.t.slice(0, 177) + "…" : q.t)}”</p><span class="mut" dir="auto">${esc(b.title)}${q.p ? " · p. " + esc(q.p) : ""}</span></a>`;
}
const progressText = b => b.unit === "percent" ? `${num(Math.round(+b.cur || 0))}%` : b.unit === "minutes" ? tf("{0} of {1} min", num(+b.cur || 0), num(tot(b))) + (tot(b) ? " · " + num(Math.round(pct(b))) + "%" : "") : (+b.pages ? tf("page {0} of {1}", num(+b.cur || 0), num(b.pages)) + " · " + num(Math.round(pct(b))) + "%" : tf("page {0}", num(+b.cur || 0)));
const hoursText = h => h < 1 ? tf("{0} min left", num(Math.max(5, Math.round(h * 12) * 5))) : tf("~{0} h left", num(Math.round(h)));

/* ---------- Update progress: the dial ---------- */
function openUpdate(id) {
  const b = book(id); if (!b) return;
  if (b.unit === "percent") { if (+b.pages) switchUnit(b, "pages"); else return askPages(b, () => { switchUnit(b, "pages"); openUpdate(id); }); }
  if (!tot(b)) return askPages(b, () => openUpdate(id), b.unit === "minutes");
  const unit = b.unit, max = unit === "percent" ? 100 : Math.max(tot(b), (+b.cur || 0) + 50), last = +b.cur || 0;
  const el = openSheet(`<div class="sh-head">${coverHTML(b, "sm")}<div><b>${tf("Update {0}", `<span dir="auto">${esc(b.title)}</span>`)}</b><span class="mut">${tf("Last time: {0}", num(last))}</span></div></div>
    <div class="wheel" id="wheel" tabindex="0" aria-label="${t("Choose where you are")}"><div class="wpad"></div>${Array.from({ length: max + 1 }, (_, i) => `<div class="wi" data-v="${i}">${num(i)}</div>`).join("")}<div class="wpad"></div><div class="wsel" aria-hidden="true"></div></div>
    <p class="delta" id="delta"></p><p class="mut c"><span>${unit === "minutes" ? tf("of {0} minutes", num(tot(b))) : tf("of {0} pages", num(tot(b)))}</span> · <b class="ac" id="dpct"></b></p>
    <div class="row2"><button class="btn glass big" data-finish="${b.id}">${ico("check", 18, 2.6)}<span>${t("Finished it")}</span></button><button class="btn pri big grow" id="saveDial">${t("Save")}</button></div>`, { cls: "dial" });
  const w = el.querySelector("#wheel"), H = 52; let val = last;
  const show = () => { const d = val - last; el.querySelector("#dpct").textContent = num(Math.min(100, Math.round(val / tot(b) * 100))) + "%"; el.querySelector("#delta").textContent = d > 0 ? tf("+{0} since last time", num(d)) : d < 0 ? tf("{0} since last time", num(d)) : t("Same as last time"); el.querySelectorAll(".wi").forEach(x => x.classList.toggle("on", +x.dataset.v === val)); };
  requestAnimationFrame(() => { w.scrollTop = last * H; show(); });
  let tk = null; w.addEventListener("scroll", () => { const v = Math.max(0, Math.min(max, Math.round(w.scrollTop / H))); if (v !== val) { val = v; hap(); show(); } clearTimeout(tk); tk = setTimeout(() => { w.scrollTo({ top: val * H, behavior: "smooth" }); }, 120); }, { passive: true });
  w.addEventListener("keydown", e => { if (e.key === "ArrowUp" || e.key === "ArrowDown") { e.preventDefault(); w.scrollTop = (val + (e.key === "ArrowDown" ? 1 : -1)) * H; } });
  el.querySelector("#saveDial").onclick = () => { setProgress(b, val); closeSheet(); hap("success"); const done = unit === "percent" ? val >= 100 : tot(b) && val >= tot(b); if (done) openFinish(b.id); else { render(); toast(t("Saved")); } };
}
function askPages(b, then, minutes) {
  const el = openSheet(`<h3 class="sh-t">${t(minutes ? "How long is the audiobook?" : "How many pages does your copy have?")}</h3>
    <label class="fld"><span>${t(minutes ? "Total minutes" : "Pages")}</span><input id="pg" type="number" inputmode="numeric" min="1" value="${(minutes ? +b.audioMin : +b.pages) || ""}"></label>
    ${!minutes && (b.olKey || b.title) ? `<button class="btn glass full" id="pickEd">${t("Choose your edition instead")}</button>` : ""}
    <button class="btn pri big full" id="okPg">${t("Continue")}</button>`, { after: e => setTimeout(() => e.querySelector("#pg").focus(), 300) });
  el.querySelector("#okPg").onclick = () => { const v = +el.querySelector("#pg").value; if (!v) return; if (minutes) { const p = pct(b); b.audioMin = v; if (!b.cur && p) b.cur = Math.round(p / 100 * v); } else b.pages = v; upsertBook(b); closeSheet(true); then(); };
  const pe = el.querySelector("#pickEd"); if (pe) pe.onclick = () => openEditions(b, then);
}

/* ---------- Audiobook: log listening, no timer ---------- */
function logListening(id) {
  const b = book(id); if (!b) return; const audio = b.unit === "minutes";
  const el = openSheet(`<div class="sh-head">${coverHTML(b, "sm")}<div><b>${t("Log listening")}</b><span class="mut" dir="auto">${esc(b.title)}</span></div></div>
    <div class="row2"><label class="fld grow"><span>${t("Date")}</span><input id="lD" type="date" value="${today()}" max="${today()}"></label><label class="fld grow"><span>${t("Minutes listened")}</span><input id="lM" type="number" inputmode="numeric" min="1" placeholder="45"></label></div>
    <label class="fld"><span>${t("Chapter or section (optional)")}</span><input id="lS" dir="auto" placeholder="${t("e.g. Chapters 4–6")}"></label>
    ${audio ? `<label class="fld"><span>${tot(b) ? tf("Where you stopped (minute, of {0})", num(tot(b))) : t("Where you stopped (minute)")}</span><input id="lP" type="number" inputmode="numeric" min="0" placeholder="${num(+b.cur || 0)}"></label>` : ""}
    <button class="btn pri big full" id="lSave">${t("Save")}</button>`, { after: e => setTimeout(() => e.querySelector("#lM").focus(), 300) });
  const m = el.querySelector("#lM"), p = el.querySelector("#lP");
  if (p) m.addEventListener("input", () => { if (!p.dataset.touched) p.value = (+b.cur || 0) + (+m.value || 0); }), p.addEventListener("input", () => p.dataset.touched = 1);
  el.querySelector("#lSave").onclick = () => { const min = Math.max(0, +m.value || 0); if (!min) return toast(t("How many minutes did you listen?"));
    const date = el.querySelector("#lD").value || today(), sec = el.querySelector("#lS").value.trim(), from = +b.cur || 0, to = p ? Math.max(0, +p.value || from + min) : 0;
    DB.sessions.push({ id: uid("s"), book: b.id, date, min, from: audio ? from : 0, to: audio ? to : 0, unit: "minutes", kind: "audio", sec });
    DB.days[date] = (DB.days[date] || 0) + 1;
    if (audio && to > from) { b.cur = to; if (b.status !== "reading" && b.status !== "finished") startReading(b); }
    upsertBook(b); closeSheet(); hap("success"); toast(tf("Saved · {0} min", num(min)));
    if (audio && tot(b) && b.cur >= tot(b)) setTimeout(() => openFinish(b.id), 300); else render(); };
}

/* ---------- Reading session ---------- */
let SES = null; try { SES = JSON.parse(localStorage.getItem("bt2-session") || "null"); } catch (e) {}
const saveSes = () => { try { SES ? localStorage.setItem("bt2-session", JSON.stringify(SES)) : localStorage.removeItem("bt2-session"); } catch (e) {} };
const sesMs = () => SES ? SES.acc + (SES.run ? Date.now() - SES.t0 : 0) : 0;
function startSession(id) {
  const b = book(id); if (!b) return;
  if (SES && SES.book !== id) { toast(t("Finish your current session first")); return go("session/" + SES.book); }
  if (!SES && b.unit === "minutes") return logListening(id);
  if (!SES) READY = null;
  go("session/" + id);
}
let READY = null;
function beginSession(b) {
  SES = { book: b.id, t0: Date.now(), start: Date.now(), lastAct: Date.now(), acc: 0, run: true, from: READY != null ? READY : +b.cur || 0, page: READY != null ? READY : +b.cur || 0 }; READY = null; saveSes();
  if (b.status !== "reading") startReading(b); hap("success"); notifUpdate(b); render();
}
SCREENS.session = id => {
  const b = book(id); if (!b) return SCREENS.home();
  if (!SES || SES.book !== id) { if (READY == null) READY = +b.cur || 0;
    return `<section class="screen session">${`<div class="glow low" aria-hidden="true">${coverHTML(b)}</div>`}${statusBar()}
    <header class="top"><a class="round" href="#home" onclick="READY=null" aria-label="${t("Back")}">${ico("back", 20, 2.4)}</a><span class="sub" dir="auto">${esc(b.title)}</span><span style="width:48px"></span></header>
    <div class="ring big idle"><div><b>0:00</b><span>${tf("Goal: {0} min", num(DB.settings.dailyMin))}</span></div></div>
    <div class="card pager"><span class="mut">${t(b.unit === "percent" ? "Starting at (%)" : "Starting page")}</span>
      <div class="pg"><button class="round lg" data-rp="-1" aria-label="${t("One back")}">−</button><div><b id="rpv">${num(READY)}</b></div><button class="round lg" data-rp="1" aria-label="${t("One forward")}">+</button></div></div>
    <div class="pad"><button class="btn pri big full" id="goS">${ico("play", 18)}<span>${t("Start session")}</span></button></div>
    <p class="hint">${t("The timer only runs while you read. Pause any time.")}</p>
  </section>`; }
  return `<section class="screen session">${b ? `<div class="glow low" aria-hidden="true">${coverHTML(b)}</div>` : ""}${statusBar()}
    <header class="top"><a class="round" href="#home" aria-label="${t("Minimise")}"><svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><path d="M6 9l6 6 6-6"/></svg></a><span class="sub" dir="auto">${tf("Reading {0}", esc(b.title))}</span><span style="width:48px"></span></header>
    <div class="ring big" id="ring"><div><b id="clock">0:00</b><span>${tf("of your {0} min goal", num(DB.settings.dailyMin))}</span></div></div>
    <div class="card pager"><span class="mut">${t(b.unit === "percent" ? "Percent read" : b.unit === "minutes" ? "Minutes listened" : "Page you're on")}</span>
      <div class="pg"><button class="round lg" data-pg="-1" aria-label="${t("One back")}">−</button><div><b id="pgv">${num(SES.page)}</b><span class="delta" id="pgd"></span></div><button class="round lg pri" data-pg="1" aria-label="${t("One forward")}">+</button></div></div>
    <button class="btn dashed full" id="capQ">${ico("cam", 20)}<span>${t("Capture a quote from the page")}</span></button>
    <div class="row2 pad"><button class="btn glass big" id="pause">${t(SES.run ? "Pause" : "Resume")}</button><button class="btn pri big grow" id="endS">${t("End & save")}</button></div>
  </section>`;
};
let sesTimer = null;
SCREENS.session.after = id => {
  const b = book(id); if (!b) return;
  if (!SES || SES.book !== id) { document.querySelectorAll("[data-rp]").forEach(x => x.onclick = () => { READY = Math.max(0, READY + +x.dataset.rp); $("#rpv").textContent = num(READY); hap(); });
    const g = $("#goS"); if (g) g.onclick = () => beginSession(b); return; }
  const tick = () => { const ms = sesMs(), m = Math.floor(ms / 60000), s = Math.floor(ms / 1000) % 60, c = $("#clock"); if (!c) { clearInterval(sesTimer); return; }
    c.textContent = (m >= 60 ? Math.floor(m / 60) + ":" + pad(m % 60) : m) + ":" + pad(s); $("#ring").style.setProperty("--p", Math.min(100, ms / 600 / DB.settings.dailyMin)); };
  clearInterval(sesTimer); sesTimer = setInterval(tick, 1000); tick();
  const showPg = () => { $("#pgv").textContent = num(SES.page); const d = SES.page - SES.from; $("#pgd").textContent = d > 0 ? tf("+{0} this session", num(d)) : ""; };
  showPg();
  document.querySelectorAll("[data-pg]").forEach(x => x.onclick = () => { SES.page = Math.max(0, SES.page + +x.dataset.pg); SES.lastAct = Date.now(); saveSes(); hap(); showPg(); notifUpdate(b); });
  $("#pause").onclick = () => { togglePause(); hap(); render(); };
  checkIdle();
  $("#endS").onclick = () => endSession();

  $("#capQ").onclick = () => captureQuote(b.id);
};
function notifUpdate(b) { if (!SES) return; try { BT && BT.sessionNotif && BT.sessionNotif(JSON.stringify({ book: SES.book, title: b.title, page: SES.page, from: SES.from, acc: SES.acc, t0: SES.t0, run: SES.run, lastAct: SES.lastAct || SES.t0, base: Date.now() - sesMs(), lang: DB.settings.lang })); } catch (e) {} }
function togglePause(at) { const now = at || Date.now(); if (SES.run) { SES.acc += Math.max(0, now - SES.t0); SES.run = false; } else { SES.t0 = now; SES.run = true; } SES.lastAct = now; saveSes(); const b = book(SES.book); if (b) notifUpdate(b); }
/* the timer was left running: ask, and offer to stop it at the last time you touched it */
const IDLE_MS = 60 * 60000;
function checkIdle() {
  if (!SES || !SES.run || SHEET) return; const la = SES.lastAct || SES.t0; if (Date.now() - la < IDLE_MS) return;
  const at = new Date(la).toLocaleTimeString(DB.settings.lang === "ar" ? "ar" : undefined, { hour: "numeric", minute: "2-digit" });
  const el = openSheet(`<h3 class="sh-t">${t("Still reading?")}</h3><p class="mut">${tf("The timer has been running since you last turned a page at {0}.", at)}</p>
    <button class="btn pri big full" id="idYes">${t("Yes, keep the time")}</button><button class="btn glass big full" id="idStop">${tf("Stop the clock at {0}", at)}</button><button class="btn txt full" id="idEnd">${tf("End and save until {0}", at)}</button>`);
  el.querySelector("#idYes").onclick = () => { SES.lastAct = Date.now(); saveSes(); closeSheet(); };
  el.querySelector("#idStop").onclick = () => { if (SES.run) togglePause(la); closeSheet(); render(); };
  el.querySelector("#idEnd").onclick = () => { closeSheet(true); endSession({ endAt: la }); };
}
/* notification buttons work without opening the app: the app picks up what happened next time it is open */
window.__syncSession = () => {
  let s = null; try { s = BT && BT.takeSession ? JSON.parse(BT.takeSession() || "null") : null; } catch (e) {}
  if (!s || !SES || s.book !== SES.book) { checkIdle(); return; }
  SES.page = s.page; SES.acc = s.acc; SES.t0 = s.t0; SES.run = s.run; SES.lastAct = s.lastAct; saveSes();
  if (s.ended) return endSession({ endAt: s.ended });
  if (ROUTE.name === "session") render(); checkIdle();
};
document.addEventListener("visibilitychange", () => { if (!document.hidden) setTimeout(() => window.__syncSession(), 50); });
function endSession(o = {}) {
  if (!SES) return; const b = book(SES.book), end = o.endAt || Date.now();
  const ms = SES.run ? SES.acc + Math.max(0, end - SES.t0) : SES.acc, min = Math.max(1, Math.round(ms / 60000));
  if (b) setProgress(b, SES.page, { session: { min, unit: b.unit, kind: "read", at: SES.start || 0 }, date: iso(new Date(end)) });
  SES = null; saveSes(); clearInterval(sesTimer); try { BT && BT.sessionNotifEnd && BT.sessionNotifEnd(); } catch (e) {}
  hap("success"); toast(tf("Saved · {0} min", num(min)));
  if (b && (b.unit === "percent" ? b.cur >= 100 : tot(b) && b.cur >= tot(b))) { go("home"); setTimeout(() => openFinish(b.id), 300); } else go("home");
}
window.__sessionAction = a => { if (!SES) return; const b = book(SES.book); if (a === "pause") { togglePause(); if (ROUTE.name === "session") render(); }
  else if (a === "page") { SES.page++; SES.lastAct = Date.now(); saveSes(); if (b) notifUpdate(b); if (ROUTE.name === "session") render(); } else if (a === "end") endSession(); };

/* ---------- Capture a quote (camera + on-device text recognition) ---------- */
async function captureQuote(id) {
  const b = book(id); if (!b) return;
  if (!BT || !BT.captureText) return typeQuote(b);
  const res = await nativeAsync("captureText"); if (!res) return;
  let d; try { d = JSON.parse(res); } catch (e) { return typeQuote(b); }
  if (!d.lines || !d.lines.length) { toast(t("Couldn't read text in that photo. You can type it.")); return typeQuote(b); }
  const sel = new Set();
  const el = openSheet(`<div class="ocr" data-nodrag><img src="/_blob/${esc(d.image)}" alt="${t("Photo of the page")}"><div class="ocr-l">${d.lines.map((l, i) => `<button class="ln" data-i="${i}" style="left:${l.x / d.w * 100}%;top:${l.y / d.h * 100}%;width:${l.w / d.w * 100}%;height:${l.h / d.h * 100}%" aria-label="${esc(l.t)}"></button>`).join("")}</div></div>
    <p class="mut c">${t("Tap the lines you love")}</p><p class="qprev" id="qprev" dir="auto"></p>
    <div class="row2"><label class="fld sm"><span>${t("Page")}</span><input id="qp" inputmode="numeric" value="${SES && SES.book === id ? SES.page : (+b.cur || "")}"></label><label class="fld grow"><span>${t("Your note (optional)")}</span><input id="qn" dir="auto"></label></div>
    <div class="row2"><button class="btn glass big" id="qType">${t("Type it")}</button><button class="btn pri big grow" id="qSave">${t("Save quote")}</button></div>`, { cls: "tall" });
  const upd = () => { el.querySelector("#qprev").textContent = [...sel].sort((a, c) => a - c).map(i => d.lines[i].t).join(" "); };
  el.querySelectorAll(".ln").forEach(x => x.onclick = () => { const i = +x.dataset.i; sel.has(i) ? sel.delete(i) : sel.add(i); x.classList.toggle("on"); hap(); upd(); });
  el.querySelector("#qType").onclick = () => typeQuote(b, el.querySelector("#qprev").textContent);
  el.querySelector("#qSave").onclick = () => { const txt = el.querySelector("#qprev").textContent.trim(); if (!txt) return toast(t("Tap at least one line")); saveQuote(b, txt, el.querySelector("#qp").value, el.querySelector("#qn").value); closeSheet(); };
}
function typeQuote(b, pre = "") {
  const el = openSheet(`<h3 class="sh-t">${t("New quote")}</h3><label class="fld"><span>${t("Quote")}</span><textarea id="qt" rows="4" dir="auto">${esc(pre)}</textarea></label>
    <div class="row2"><label class="fld sm"><span>${t("Page")}</span><input id="qp" inputmode="numeric" value="${+b.cur || ""}"></label><label class="fld grow"><span>${t("Your note (optional)")}</span><input id="qn" dir="auto"></label></div>
    <button class="btn pri big full" id="qSave">${t("Save quote")}</button>`, { after: e => setTimeout(() => e.querySelector("#qt").focus(), 300) });
  el.querySelector("#qSave").onclick = () => { const txt = el.querySelector("#qt").value.trim(); if (!txt) return; saveQuote(b, txt, el.querySelector("#qp").value, el.querySelector("#qn").value); closeSheet(); };
}
function saveQuote(b, txt, p, note) { b.quotes = b.quotes || []; b.quotes.unshift({ id: uid("q"), t: txt, p: String(p || ""), note: note || "", d: today() }); upsertBook(b); hap("success"); toast(t("Quote saved")); if (ROUTE.name === "book") render(); }

/* ---------- Finished a book ---------- */
const MOODS = ["Adventurous", "Mind-bending", "Dark", "Slow-paced", "Fast-paced", "Emotional", "Funny", "Hopeful", "Informative", "Relaxing", "Inspiring", "Tense"];
function openFinish(id) {
  const b = book(id); if (!b) return;
  let rating = b.rating || 0; const moods = new Set(b.moods || []);
  const n = finishedIn(new Date().getFullYear()).filter(x => x.id !== b.id).length + 1, days = b.started ? Math.max(1, Math.round((Date.now() - new Date(b.started + "T00:00")) / 864e5) + 1) : 0;
  const el = openSheet(`<div class="fin-top"><div class="glow low" aria-hidden="true">${coverHTML(b)}</div>${coverHTML(b, "tilt")}<h2>${tf("You finished {0}", `<span dir="auto">${esc(b.title)}</span>`)}</h2>
    <p class="mut">${tf("Book {0} of {1} this year", num(n), num(DB.settings.goal))}${days ? " · " + tf("read in {0} days", num(days)) : ""}</p></div>
    <div class="card"><span class="mut">${t("Your rating")}</span><div class="stars" id="stars" role="slider" aria-label="${t("Your rating")}" aria-valuemin="0" aria-valuemax="5" tabindex="0"></div>
    <input id="rev" class="inp" dir="auto" placeholder="${t("One line about it (optional)")}" value="${esc(b.review || "")}"></div>
    <span class="mut lab">${t("How did it feel?")}</span><div class="chips wrap" id="moods">${MOODS.map(m => `<button class="chip ${moods.has(m) ? "on" : ""}" data-m="${m}">${moods.has(m) ? "✓ " : ""}${t(m)}</button>`).join("")}</div>
    <div class="row2 sticky"><button class="btn glass big" id="shareFin">${ico("share", 18)}<span>${t("Share card")}</span></button><button class="btn pri big grow" id="doneFin">${t("Done")}</button></div>`, { cls: "tall" });
  const st = el.querySelector("#stars");
  const drawStars = () => { st.innerHTML = [1, 2, 3, 4, 5].map(i => { const f = rating >= i ? 1 : rating >= i - .5 ? .5 : 0; return `<span class="s"><svg viewBox="0 0 24 24" width="38" height="38" aria-hidden="true"><path d="${STAR}" fill="rgba(127,127,127,.25)"/>${f ? `<path d="${STAR}" fill="#FFC857" ${f === .5 ? 'clip-path="url(#half)"' : ""}/>` : ""}</svg></span>`; }).join("") + `<b>${rating ? rating.toFixed(1).replace(".0", "") : ""}</b><svg width="0" height="0" aria-hidden="true"><clipPath id="half"><rect x="0" y="0" width="12" height="24"/></clipPath></svg>`; st.setAttribute("aria-valuenow", rating); };
  drawStars();
  const pick = x => { const r = st.getBoundingClientRect(), w = 38 + 6; let rel = (document.dir === "rtl" ? r.right - x : x - r.left) / w; rel = Math.max(0, Math.min(5, Math.ceil(rel * 2) / 2)); if (rel !== rating) { rating = rel; hap(); drawStars(); } };
  st.addEventListener("pointerdown", e => { pick(e.clientX); try { st.setPointerCapture(e.pointerId); } catch (er) {} }); st.addEventListener("pointermove", e => { if (e.buttons) pick(e.clientX); });
  st.addEventListener("keydown", e => { if (e.key === "ArrowRight" || e.key === "ArrowLeft") { rating = Math.max(0, Math.min(5, rating + (e.key === "ArrowRight" ? .5 : -.5))); drawStars(); } });
  el.querySelectorAll("[data-m]").forEach(x => x.onclick = () => { const m = x.dataset.m; moods.has(m) ? moods.delete(m) : moods.add(m); x.classList.toggle("on"); x.textContent = (moods.has(m) ? "✓ " : "") + t(m); hap(); });
  const save = () => finishBook(b, rating, el.querySelector("#rev").value.trim(), [...moods]);
  el.querySelector("#doneFin").onclick = () => { save(); closeSheet(); hap("success"); confetti(); render(); };
  el.querySelector("#shareFin").onclick = async () => { save(); await shareCard(b); };
}
const STAR = "M12 2l3 6.6 7.2.7-5.4 4.8 1.6 7.1L12 17.6 5.6 21.2l1.6-7.1L1.8 9.3 9 8.6z";
function confetti() { if (matchMedia("(prefers-reduced-motion: reduce)").matches) return; const box = document.createElement("div"); box.className = "confetti"; box.setAttribute("aria-hidden", "true");
  for (let i = 0; i < 60; i++) { const p = document.createElement("i"); p.style.left = Math.random() * 100 + "%"; p.style.background = ["#FF8A66", "#FFC857", "#5ED3B3", "#A78BFA", "#6CB6F0"][i % 5]; p.style.animationDelay = Math.random() * .4 + "s"; p.style.setProperty("--r", (Math.random() * 720 - 360) + "deg"); box.appendChild(p); }
  document.body.appendChild(box); setTimeout(() => box.remove(), 2600); }
async function loadImg(src) { return new Promise(r => { const i = new Image(); i.crossOrigin = "anonymous"; i.onload = () => r(i); i.onerror = () => r(null); i.src = src; setTimeout(() => r(null), 5000); }); }
async function shareCard(b) {
  const W = 1080, H = 1350, c = document.createElement("canvas"); c.width = W; c.height = H; const x = c.getContext("2d");
  try { await document.fonts.load("800 60px Sora"); } catch (e) {}
  x.fillStyle = "#0B0C10"; x.fillRect(0, 0, W, H);
  const im = coverSrc(b) ? await loadImg(coverSrc(b)) : null;
  if (im) { x.save(); x.globalAlpha = .55; x.filter = "blur(70px)"; x.drawImage(im, -100, -60, W + 200, 900); x.restore(); }
  const cw = 440, ch = 660, cx = (W - cw) / 2, cy = 190;
  x.save(); x.shadowColor = "rgba(0,0,0,.55)"; x.shadowBlur = 60; x.shadowOffsetY = 24; x.beginPath(); x.roundRect(cx, cy, cw, ch, 18); x.fillStyle = PAL[Math.abs(hash(b.title)) % PAL.length]; x.fill(); x.restore();
  x.save(); x.beginPath(); x.roundRect(cx, cy, cw, ch, 18); x.clip(); if (im) x.drawImage(im, cx, cy, cw, ch); x.restore();
  x.textAlign = "center"; x.fillStyle = "#FF8A66"; x.font = "700 32px Sora, 'Readex Pro'"; x.fillText(t("JUST FINISHED"), W / 2, 120);
  x.fillStyle = "#fff"; x.font = "800 60px Sora, 'Readex Pro'"; x.direction = dirOf(b.title); x.fillText(b.title.length > 30 ? b.title.slice(0, 29) + "…" : b.title, W / 2, cy + ch + 100);
  x.fillStyle = "#B8BBC4"; x.font = "400 32px Sora, 'Readex Pro'"; x.fillText(b.author || "", W / 2, cy + ch + 156);
  if (b.rating) { x.fillStyle = "#FFC857"; x.font = "46px sans-serif"; x.direction = "ltr"; x.fillText("★".repeat(Math.floor(b.rating)) + (b.rating % 1 ? "½" : ""), W / 2, cy + ch + 226); }
  x.fillStyle = "#8B8F99"; x.font = "600 28px Sora, 'Readex Pro'"; x.direction = "ltr"; x.fillText("Warraq · ورّاق", W / 2, H - 60);
  const data = c.toDataURL("image/png").split(",")[1];
  if (BT && BT.shareImage) BT.shareImage(data, "finished.png"); else { const a = document.createElement("a"); a.href = "data:image/png;base64," + data; a.download = "finished.png"; a.click(); }
}
