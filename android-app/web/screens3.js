/* Screens: You, stats, year in review, goals, quotes, settings. Then start-up. */
"use strict";
const back = (to = "you") => `<header class="top start"><a class="round" href="#${to}" aria-label="${t("Back")}" onclick="if(history.length>1){history.back();return false}">${ico("back", 20, 2.4)}</a>`;

/* ---------- You ---------- */
SCREENS.you = () => {
  const y = new Date().getFullYear(), d = new Date(), first = new Date(d.getFullYear(), d.getMonth(), 1), days = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
  const lead = (first.getDay() + 6) % 7; let readN = 0;
  const cells = Array.from({ length: lead }, () => '<i class="x"></i>').concat(Array.from({ length: days }, (_, i) => { const k = iso(new Date(d.getFullYear(), d.getMonth(), i + 1)); const v = DB.days[k]; if (v) readN++;
    return `<i class="${v ? (v > 15 ? "on" : "lo") : ""}${k === today() ? " now" : ""}${k > today() ? " fut" : ""}" title="${k}"></i>`; })).join("");
  const qn = DB.books.reduce((a, b) => a + (b.quotes || []).length, 0);
  const row = (href, icon, color, label, extra = "") => `<a class="mrow" href="#${href}"><span class="mi" style="--c:${color}">${ico(icon, 18)}</span><span class="grow">${t(label)}</span>${extra}<span class="chev">›</span></a>`;
  return `<section class="screen you"><div class="blob" aria-hidden="true"></div>${statusBar()}
    <header class="top"><button class="who" id="who"><span class="av">${esc((DB.settings.name || "?").slice(0, 1).toUpperCase())}</span><span><b>${esc(DB.settings.name || t("Add your name"))}</b><span class="mut">${tf("{0} books in your library", num(DB.books.length))}</span></span></button>
    <a class="round" href="#settings" aria-label="${t("Settings")}">${ico("gear", 20)}</a></header>
    <div class="tiles3"><div><b>${num(finishedIn(y).length)}</b><span>${tf("books {0}", y)}</span></div><div><b>${num(pagesInYear(y))}</b><span>${t("pages")}</span></div><div><b class="ac">${num(streak())}</b><span>${t("day streak")}</span></div></div>
    <div class="card"><div class="ch"><b>${fmtDate(d, { month: "long" })}</b><span class="mut">${tf("{0} of {1} days", num(readN), num(d.getDate()))}</span></div><div class="cal">${cells}</div></div>
    <div class="card list">${row("quotes", "quote", "#FF8A66", "Quotes & notes", `<span class="mut">${num(qn)}</span>`)}${row("stats", "chart", "#A78BFA", "Stats & reading pace")}${row("review", "star", "#FFC857", tf("{0} in review", y))}${row("goals", "target", "#5ED3B3", "Goals", `<span class="mut">${tf("{0} books", num(DB.settings.goal))}</span>`)}</div>
  </section>`;
};
SCREENS.you.after = () => { $("#who").onclick = () => { const n = prompt(t("Your name"), DB.settings.name || ""); if (n !== null) { DB.settings.name = n.trim().slice(0, 30); saveDB(); render(); } }; };

/* ---------- Stats & pace ---------- */
SCREENS.stats = () => {
  const y = new Date().getFullYear(), last = Array.from({ length: 30 }, (_, i) => { const d = new Date(); d.setDate(d.getDate() - 29 + i); return iso(d); });
  const pv = last.map(pagesOn), mx = Math.max(10, ...pv), tot = pv.reduce((a, b) => a + b, 0), active = pv.filter(Boolean).length;
  const months = Array.from({ length: 12 }, (_, m) => finishedIn(y).filter(b => +b.finished.slice(5, 7) === m + 1).length), mm = Math.max(1, ...months);
  const mins = DB.sessions.filter(s => s.date.startsWith(y) && sesKind(s) === "read").reduce((a, s) => a + (+s.min || 0), 0);
  const g = {}; finishedIn(y).forEach(b => (b.genres || []).slice(0, 1).forEach(x => { const k = x; g[k] = (g[k] || 0) + 1; })); const gs = Object.entries(g).sort((a, b) => b[1] - a[1]).slice(0, 5);
  const rated = DB.books.filter(b => b.rating), avg = rated.length ? rated.reduce((a, b) => a + b.rating, 0) / rated.length : 0;
  return `<section class="screen">${statusBar()}${back()}<h1>${t("Stats & reading pace")}</h1></header>
    <div class="card"><div class="ch"><b>${t("Pages, last 30 days")}</b><span class="mut">${tf("{0} pages", num(tot))}</span></div><div class="bars30">${pv.map((v, i) => `<i style="height:${Math.max(3, v / mx * 100)}%" class="${i === 29 ? "now" : ""}" title="${last[i]}: ${v}"></i>`).join("")}</div>
      <p class="mut">${tf("{0} pages a day on days you read · {1} of 30 days", num(active ? Math.round(tot / active) : 0), num(active))}</p></div>
    <div class="tiles3"><div><b>${mins >= 60 ? tf("{0} h", num(Math.round(mins / 60))) : tf("{0} min", num(mins))}</b><span>${t("timed this year")}</span></div><div><b>${avg ? avg.toFixed(1) : "–"}</b><span>${t("average rating")}</span></div><div><b>${num(bestStreak())}</b><span>${t("best streak")}</span></div></div>
    ${timeStats(last)}
    <div class="card"><div class="ch"><b>${tf("Books finished in {0}", y)}</b></div><div class="bars12">${months.map((v, m) => `<div><i style="height:${Math.max(4, v / mm * 100)}%" class="${m === new Date().getMonth() ? "now" : ""}">${v || ""}</i><span>${fmtDate(new Date(y, m, 1), { month: "narrow" })}</span></div>`).join("")}</div></div>
    ${gs.length ? `<div class="card"><div class="ch"><b>${t("Top genres")}</b></div>${gs.map(([k, v]) => `<div class="hb"><span dir="auto">${esc(t(k))}</span><i style="width:${v / gs[0][1] * 100}%"></i><b>${num(v)}</b></div>`).join("")}</div>` : ""}
  </section>`;
};

/* reading time, from the sessions you timed (audiobook listening is not counted here) */
function timeStats(last) {
  const rs = DB.sessions.filter(s => sesKind(s) === "read" && +s.min > 0); if (!rs.length) return `<div class="card"><div class="ch"><b>${t("Reading time")}</b></div><p class="mut">${t("Time a reading session and your reading time, speed and habits show up here.")}</p></div>`;
  const per = last.map(d => rs.filter(s => s.date === d).reduce((a, s) => a + +s.min, 0)), mx = Math.max(15, ...per), total30 = per.reduce((a, b) => a + b, 0);
  const avg = rs.reduce((a, s) => a + +s.min, 0) / rs.length, spd = readSpeed(null), long = rs.reduce((m, s) => +s.min > +m.min ? s : m, rs[0]), lb = book(long.book);
  const slots = [["Morning", 5, 12], ["Afternoon", 12, 17], ["Evening", 17, 22], ["Night", 22, 29]], timed = rs.filter(s => s.at);
  const sm = slots.map(([n, a, z]) => [n, timed.filter(s => { let h = new Date(s.at).getHours(); if (h < 5) h += 24; return h >= a && h < z; }).reduce((x, s) => x + +s.min, 0)]), smx = Math.max(1, ...sm.map(x => x[1]));
  const best = sm.slice().sort((a, b) => b[1] - a[1])[0];
  return `<div class="card"><div class="ch"><b>${t("Reading time, last 30 days")}</b><span class="mut">${durText(total30)}</span></div><div class="bars30 tm">${per.map((v, i) => `<i style="height:${Math.max(3, v / mx * 100)}%" class="${i === 29 ? "now" : ""}" title="${last[i]}: ${v} min"></i>`).join("")}</div>
    <p class="mut">${tf("{0} a day on days you read", durText(per.filter(Boolean).length ? total30 / per.filter(Boolean).length : 0))}</p></div>
    <div class="tiles3"><div><b>${durText(avg)}</b><span>${t("average session")}</span></div><div><b>${spd ? num(Math.round(spd)) : "–"}</b><span>${t("pages per hour")}</span></div><div><b>${durText(+long.min)}</b><span>${t("longest session")}</span></div></div>
    ${lb ? `<p class="mut pad sm">${tf("Longest: {0} on {1}", `<span dir="auto">${esc(lb.title)}</span>`, fmtDate(long.date + "T00:00", { day: "numeric", month: "short" }))}</p>` : ""}
    ${timed.length >= 2 ? `<div class="card"><div class="ch"><b>${t("When you read")}</b><span class="mut">${t({ Morning: "Mostly in the morning", Afternoon: "Mostly in the afternoon", Evening: "Mostly in the evening", Night: "Mostly at night" }[best[0]])}</span></div>${sm.map(([n, v]) => `<div class="hb"><span>${t(n)}</span><i style="width:${v / smx * 100}%"></i><b>${v ? durText(v) : "–"}</b></div>`).join("")}</div>` : ""}`;
}

/* ---------- Year in review ---------- */
SCREENS.review = arg => {
  const y = +arg || new Date().getFullYear(), F = finishedIn(y), top = F.filter(b => b.rating).sort((a, b) => b.rating - a.rating).slice(0, 6), pages = pagesInYear(y);
  const longest = F.slice().sort((a, b) => (+b.pages || 0) - (+a.pages || 0))[0];
  return `<section class="screen review">${top[0] ? `<div class="glow" aria-hidden="true">${coverHTML(top[0])}</div>` : ""}${statusBar()}${back()}<div class="yrs"><a class="round sm" href="#review/${y - 1}" onclick="go('review/${y - 1}',true);return false" aria-label="${y - 1}">‹</a><b>${y}</b><a class="round sm" href="#review/${y + 1}" onclick="go('review/${y + 1}',true);return false" aria-label="${y + 1}">›</a></div></header>
    <div class="rv-hero"><span class="ac lab">${t("YOUR YEAR IN BOOKS")}</span><b class="huge">${num(F.length)}</b><span>${t("books finished")}</span></div>
    <div class="tiles3"><div><b>${num(pages)}</b><span>${t("pages")}</span></div><div><b>${num(bestStreak())}</b><span>${t("best streak")}</span></div><div><b>${num(F.filter(b => isArabic(b.title)).length)}</b><span>${t("in Arabic")}</span></div></div>
    ${top.length ? `<div class="sec-h"><h3>${t("Top rated")}</h3></div><div class="hscroll covers">${top.map(b => `<button class="cvbtn" data-open="${b.id}">${coverHTML(b)}</button>`).join("")}</div>` : ""}
    ${longest ? `<div class="card stack"><span class="mut">${t("Longest book")}</span><b dir="auto">${esc(longest.title)}</b><span class="mut">${tf("{0} pages", num(longest.pages || 0))}</span></div>` : ""}
    ${F.length ? "" : `<p class="mut c pad">${t("Finish a book and your year fills in here.")}</p>`}
  </section>`;
};

/* ---------- Goals ---------- */
SCREENS.goals = () => {
  const y = new Date().getFullYear(), done = finishedIn(y).length, g = DB.settings.goal, p = Math.min(100, done / Math.max(1, g) * 100);
  const dayOfYear = Math.ceil((Date.now() - new Date(y, 0, 1)) / 864e5), proj = Math.round(done / dayOfYear * 365);
  return `<section class="screen">${statusBar()}${back()}<h1>${t("Goals")}</h1></header>
    <div class="ringwrap"><div class="ring" style="--p:${p}"><div><b>${num(done)}</b><span>${tf("of {0}", num(g))}</span></div></div><p class="${proj >= g ? "ok" : "mut"}">${proj >= g ? tf("On track for about {0} books", num(proj)) : tf("{0} to go · about {1} a month", num(Math.max(0, g - done)), ((g - done) / Math.max(.5, (365 - dayOfYear) / 30.4)).toFixed(1))}</p></div>
    <div class="card"><label class="fld"><span>${tf("Books to read in {0}", y)}</span><input id="gY" type="number" inputmode="numeric" min="1" max="999" value="${g}"></label>
    <label class="fld"><span>${t("Daily reading goal (minutes)")}</span><input id="gD" type="number" inputmode="numeric" min="5" max="600" value="${DB.settings.dailyMin}"></label></div>
  </section>`;
};
SCREENS.goals.after = () => { $("#gY").onchange = e => { DB.settings.goal = Math.max(1, +e.target.value || 24); saveDB(); render(); }; $("#gD").onchange = e => { DB.settings.dailyMin = Math.max(5, +e.target.value || 30); saveDB(); }; };

/* ---------- Quotes ---------- */
SCREENS.quotes = () => {
  const all = DB.books.flatMap(b => (b.quotes || []).map(q => ({ b, q }))).sort((a, c) => (c.q.d || "").localeCompare(a.q.d || ""));
  return `<section class="screen">${statusBar()}${back()}<h1>${t("Quotes & notes")}</h1></header>
    <div class="pad">${all.length ? all.map(({ b, q }) => `<figure class="qcard"><span class="qm" aria-hidden="true">“</span><blockquote dir="auto">${esc(q.t)}</blockquote>${q.note ? `<p class="mut" dir="auto">${esc(q.note)}</p>` : ""}<figcaption><a href="#book/${b.id}" dir="auto">${esc(b.title)}</a>${q.p ? " · " + tf("Page {0}", esc(q.p)) : ""}</figcaption></figure>`).join("") : `<p class="mut c">${t("Save lines you love while reading. Tap \"Capture a quote\" in a reading session.")}</p>`}</div></section>`;
};

/* ---------- Settings ---------- */
SCREENS.settings = () => {
  const s = DB.settings, seg = (key, opts) => `<div class="segs">${opts.map(([v, l]) => `<button class="${s[key] === v ? "on" : ""}" data-set="${key}" data-v="${v}">${t(l)}</button>`).join("")}</div>`;
  const sw = (id, on) => `<button class="switch ${on ? "on" : ""}" id="${id}" role="switch" aria-checked="${on}"><i></i></button>`;
  return `<section class="screen settings">${statusBar()}${back()}<h1>${t("Settings")}</h1></header>
    <div class="card imp"><b>${t("Bring your books with you")}</b><p class="mut">${t("Import shelves, ratings, reviews and dates from Goodreads or StoryGraph (their CSV export), or restore a backup.")}</p>
      <div class="row2"><label class="btn pri grow">${t("Goodreads")}<input type="file" accept=".csv,text/csv,text/plain" data-imp="gr" hidden></label><label class="btn glass grow">${t("StoryGraph")}<input type="file" accept=".csv,text/csv,text/plain" data-imp="sg" hidden></label></div>
      <label class="btn glass full">${t("Restore a backup")}<input type="file" accept=".json,application/json" data-imp="bk" hidden></label></div>
    <p class="lab2">${t("LOOK")}</p><div class="card list">
      <div class="srow2"><span>${t("Theme")}</span>${seg("theme", [["system", "System"], ["dark", "Dark"], ["light", "Light"]])}</div>
      <div class="srow2"><span class="grow">${t("Match wallpaper colours")}<span class="mut sm2">${t("Uses your phone's colours for the accent")}</span></span>${sw("wp", s.wallpaper)}</div></div>
    <p class="lab2">${t("READING")}</p><div class="card list">

      <div class="srow2"><span class="grow">${t("Daily reminder")}<span class="mut sm2">${t("Only if you haven't read that day")}</span></span>${sw("rm", s.reminder.on)}</div>${s.reminder.on ? `<div class="srow2"><span class="grow">${t("Reminder time")}</span><input type="time" id="rt" value="${esc(s.reminder.time)}" aria-label="${t("Reminder time")}"></div>` : ""}</div>
    <p class="lab2">${t("LANGUAGE")}</p><div class="card list"><div class="srow2">${seg("lang", [["en", "English"], ["ar", "العربية"]])}</div></div>
    <p class="lab2">${t("BACKUP")}</p><div class="card list">
      <div class="srow2"><span class="grow">${t("Weekly backup")}<span class="mut sm2">${BT ? t("Saved to Downloads › Warraq") : t("Works in the Android app")}${DB.lastBackup ? " · " + tf("last {0}", fmtDate(DB.lastBackup, { day: "numeric", month: "short" })) : ""}</span>${DB.backupError ? `<span class="mut sm2 red">${t("The last backup didn't work. Try Back up now.")}</span>` : ""}</span>${sw("ab", s.autoBackup)}</div></div>
    <div class="row2 pad"><button class="btn glass grow" id="bnow">${t("Back up now")}</button><button class="btn glass grow" id="exp">${t("Export or share")}</button></div>
    <p class="mut c sm2">${t("Your library is stored on this phone. To move to a new phone, restore the backup file there.")}</p>
  </section>`;
};
SCREENS.settings.after = () => {
  document.querySelectorAll("[data-set]").forEach(x => x.onclick = () => { DB.settings[x.dataset.set] = x.dataset.v; saveDB(true); hap(); applyTheme(); render(); });
  $("#wp").onclick = () => { DB.settings.wallpaper = !DB.settings.wallpaper; saveDB(); hap(); applyTheme(); render(); };
  $("#rm").onclick = () => { DB.settings.reminder.on = !DB.settings.reminder.on; saveDB(true); hap(); if (DB.settings.reminder.on) try { BT && BT.askNotifications && BT.askNotifications(); } catch (e) {} render(); };
  if ($("#rt")) $("#rt").onchange = e => { DB.settings.reminder.time = e.target.value || "20:00"; saveDB(true); };
  document.querySelectorAll("[data-imp]").forEach(inp => inp.onchange = async () => { const f = inp.files[0]; if (!f) return; const text = await f.text(); let r;
    try { r = inp.dataset.imp === "gr" ? importGoodreads(text) : inp.dataset.imp === "sg" ? importStoryGraph(text) : restoreBackup(JSON.parse(text)); }
    catch (e) { toast(t("That file couldn't be read.")); return; }
    hap("success"); toast(r.replaced ? t("Backup restored") : tf("Imported {0} books · {1} already here", num(r.added), num(r.skipped)));
    applyTheme(); render(); toast(t("Finding covers…")); fillMissing(() => { if (["library", "home"].includes(ROUTE.name)) render(); }); });
  $("#ab").onclick = () => { DB.settings.autoBackup = !DB.settings.autoBackup; saveDB(true); hap(); render(); };
  $("#bnow").onclick = async () => { if (!BT) return $("#exp").click(); const ok = await autoBackup(true); hap(ok ? "success" : ""); toast(ok ? t("Backed up to Downloads › Warraq") : t("The backup didn't work. Check your storage and try again.")); render(); };
  $("#exp").onclick = async () => { const data = await exportBackup(), name = "warraq-backup-" + today() + ".json";
    if (BT && BT.saveFile) { BT.saveFile(name, btoa(unescape(encodeURIComponent(data))), "application/json"); } else { const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([data], { type: "application/json" })); a.download = name; a.click(); } };
};

/* ---------- start-up ---------- */
document.addEventListener("click", e => {
  const o = e.target.closest("[data-open]"); if (o) { const row = o.closest(".lrow"); if (row && (row.classList.contains("open") || row.dataset.swiped)) { if (row.classList.contains("open")) { row.classList.remove("open"); row.querySelector(".lmain").style.transform = ""; } return; } UI.tab = "overview"; go("book/" + o.dataset.open); return; }
  const u = e.target.closest("[data-update]"); if (u) { hap(); return openUpdate(u.dataset.update); }
  const s = e.target.closest("[data-session]"); if (s) return startSession(s.dataset.session);
  const l = e.target.closest("[data-listen]"); if (l) return logListening(l.dataset.listen);
  const f = e.target.closest("[data-finish]"); if (f) { closeSheet(true); return openFinish(f.dataset.finish); }
});
function boot() {
  loadDB(); applyTheme(); ROUTE = parseRoute();
  if (SES && ROUTE.name === "home" && !book(SES.book)) { SES = null; saveSes(); }
  render();
  /* move covers found online onto the phone so they work offline */
  setTimeout(() => { DB.books.filter(b => b.coverUrl && !b.cover).slice(0, 20).forEach(keepCover); fillMissing(() => { if (["library", "home"].includes(ROUTE.name)) render(); }); }, 2500);
  pushNative();
  try { BT && BT.ready && BT.ready(); } catch (e) {}
  setTimeout(() => window.__syncSession && window.__syncSession(), 300);
  setTimeout(() => autoBackup(false), 6000);
  const sp = $("#splash"); if (sp) { sp.classList.add("out"); setTimeout(() => sp.remove(), 400); }
}
document.addEventListener("DOMContentLoaded", boot);
