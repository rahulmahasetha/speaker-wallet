"use strict";
/* Interface for the Suna app. All phone features go through `Native` (see ui/Bridge.kt). */
const $ = (s, r = document) => r.querySelector(s);
const app = $("#app"), layer = $("#layer");
const J = JSON.parse;

const PAGE = 60;                    // payments drawn at a time in History
let raw = Native.status(), S = J(raw); // settings and permission state
let view = "home", sub = "", step = S.prefs.ready ? -1 : 0;
let nav = [];                       // screens behind this one, oldest first
let scrolls = {};                   // how far each screen was scrolled
let last = null, apps = null, showAll = false, speaking = S.speaking, note = false;
let hist = { dir: "all", q: "", app: "", when: "all", a: "", b: "", limit: PAGE }; // app: wallet shown, or "" for all. when: a name from DATES, or "pick" for days a to b
let sel = null;                     // ids ticked in Deleted history, or null when not selecting
let checked = { text: "", html: "" };
let tested = false, drawnDay = 0;
const seen = new Map();             // payments on screen, by id
const see = rows => { rows.forEach(x => seen.set(x.id, x)); return rows; };
const list = (from, dir, q, n, skip = 0, app = "", to = 0) => see(J(Native.list(from, to, dir, q, n, skip, app)));

/* ---------- words and numbers ---------- */
const ne = () => S.prefs.ui === "ne";
const digits = s => ne() ? String(s).replace(/\d/g, d => "०१२३४५६७८९"[d]) : String(s);
const t = (k, v = {}) => STR[k][ne() ? 0 : 1].replace(/\{(\w+)\}/g, (_, n) => digits(v[n]));
const esc = s => String(s).replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const money = p => {
  const r = Math.floor(p / 100), x = p % 100;
  return (ne() ? "रु " : "Rs ") + digits(r.toLocaleString("en-IN") + (x ? "." + String(x).padStart(2, "0") : ""));
};
const count = (n, k = "count") => n === 1 ? t(k + "1") : t(k, { n });
const dayStart = (d = new Date()) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime();
const clock = ms => { const d = new Date(ms), h = d.getHours(), m = String(d.getMinutes()).padStart(2, "0");
  if (!ne()) return `${h % 12 || 12}:${m} ${h < 12 ? "am" : "pm"}`;
  return `${h < 4 ? "राति" : h < 12 ? "बिहान" : h < 16 ? "दिउँसो" : h < 20 ? "साँझ" : "राति"} ${digits((h % 12 || 12) + ":" + m)}`; };
const MONTHS = ["जनवरी", "फेब्रुअरी", "मार्च", "अप्रिल", "मे", "जुन", "जुलाई", "अगस्ट", "सेप्टेम्बर", "अक्टोबर", "नोभेम्बर", "डिसेम्बर"];
const day = ms => { const s = dayStart(new Date(ms)), y = new Date(); y.setDate(y.getDate() - 1);
  if (s === dayStart()) return t("today"); if (s === dayStart(y)) return t("yesterday");
  const d = new Date(ms), yr = d.getFullYear() === y.getFullYear() ? "" : " " + d.getFullYear();
  return ne() ? digits(d.getDate()) + " " + MONTHS[d.getMonth()] + digits(yr) : d.toLocaleDateString("en-GB", { day: "numeric", month: "long" }) + yr; };
const ago = ms => { const m = Math.floor((Date.now() - ms) / 60000);
  return m < 1 ? t("now") : m < 60 ? t("minAgo", { n: m }) : dayStart(new Date(ms)) === dayStart() ? clock(ms) : day(ms); };

/* ---------- icons ---------- */
const P = {
  down: '<path d="M12 4v15M5.5 12.5 12 19l6.5-6.5"/>', up: '<path d="M12 20V5M5.5 11.5 12 5l6.5 6.5"/>',
  again: '<path d="M4.5 12a7.5 7.5 0 1 0 2.4-5.5L4 9M4 4v5h5"/>', back: '<path d="M15 5l-7 7 7 7"/>', next: '<path d="M9 5l7 7-7 7"/>',
  home: '<circle cx="12" cy="12" r="3.6" fill="currentColor"/><path d="M7 7a7 7 0 0 0 0 10M17 7a7 7 0 0 1 0 10M4 4a11.3 11.3 0 0 0 0 16M20 4a11.3 11.3 0 0 1 0 16"/>',
  list: '<path d="M4 6h16M4 12h16M4 18h10"/>', set: '<path d="M4 7h9M19 7h1M4 17h1M11 17h9"/><circle cx="16" cy="7" r="2.6"/><circle cx="8" cy="17" r="2.6"/>',
  cal: '<rect x="4" y="5.5" width="16" height="14.5" rx="2.5"/><path d="M4 10.5h16M8.5 3v4M15.5 3v4"/>',
  find: '<circle cx="11" cy="11" r="6.5"/><path d="M16 16l4.5 4.5"/>', tick: '<path d="M5 12.5l4.5 4.5L19 7.5"/>', x: '<path d="M6 6l12 12M18 6L6 18"/>',
  screen: '<path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/>', eye: '<path d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle cx="12" cy="12" r="2.6"/>',
  lock: '<rect x="5" y="10.5" width="14" height="9.5" rx="2"/><path d="M8 10.500V8a4 4 0 0 1 8 0v2.5"/>', phone: '<rect x="6.5" y="3" width="11" height="18" rx="2.5"/><path d="M11 17.500h2"/>',
  mail: '<path d="M3 6h18v12H3zM3.500 6.500 12 13l8.500-6.500"/>',
  save: '<path d="M12 3v11M7.5 10 12 14.5 16.5 10M4 16v4h16v-4"/>',
  share: '<path d="M12 15V3M7.5 7.5 12 3l4.5 4.5M5 12v8h14v-8"/>', open: '<path d="M6 9.5l6 6 6-6"/>',
  doc: '<path d="M6 3h8l5 5v13H6zM14 3v5h5"/>', table: '<path d="M4 5h16v14H4zM4 10h16M4 14.5h16M10 5v14"/>',
  speak: '<path d="M4 5h16v11H11l-4 4v-4H4z"/><path d="M8 9h8M8 12h5"/>', clock: '<path d="M4 12a8 8 0 1 0 2.5-5.8L4 8.5M4 4v4.5h4.5M12 8v4.5l3 2"/>',
  info: '<path d="M12 11v6M12 7.500v.1"/><circle cx="12" cy="12" r="9"/>',
  help: '<circle cx="12" cy="12" r="9"/><path d="M9.500 9.500a2.500 2.500 0 1 1 3.500 2.300c-.7.3-1 .8-1 1.700M12 16.600v.1"/>',
  note: '<path d="M12 8v5M12 16.500v.1"/><circle cx="12" cy="12" r="9"/>',
};
const ic = (n, s = 24, w = 2.4) => `<svg width="${s}" height="${s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="${w}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${P[n]}</svg>`;
const sw = (act, on, label) => `<button class="switch" role="switch" aria-checked="${on}" aria-label="${esc(label)}" data-a="${act}"></button>`;
const drum = (inner, act, label, off) => `<button class="drum${speaking ? " speaking" : ""}" data-a="${act}" aria-label="${esc(label)}"><i></i><i></i><i></i><span class="disc">${inner}</span></button>`;

/* Logo mark: a loudspeaker marked Rs. From tools/logo.py */
const LOGO = `<svg viewBox="12 12 84 84" width="100%" height="100%" aria-hidden="true"><path fill="#FFB81C" d="M41.61,53.31L39.58,53.31L39.58,50.25L41.45,50.25L41.91,50.29L42.17,50.35L42.41,50.45L42.60,50.58L42.84,50.83L43.00,51.13L43.07,51.37L43.10,51.63L43.10,51.91L43.07,52.18L42.96,52.53L42.84,52.73L42.69,52.91L42.41,53.11L42.05,53.25ZM26.98,44.52L27.22,44.50L34.63,44.50L35.00,44.46L35.35,44.36L35.68,44.19L55.45,31.17L55.79,31.04L56.08,31.00L59.27,31.00L59.49,31.03L59.77,31.11L60.03,31.25L60.26,31.44L60.45,31.67L60.59,31.93L60.67,32.21L60.70,32.52L60.70,75.48L60.67,75.79L60.59,76.07L60.45,76.33L60.26,76.56L60.03,76.75L59.84,76.86L59.56,76.95L59.27,77.00L56.08,77.00L55.79,76.96L55.45,76.83L35.68,63.81L35.35,63.64L35.00,63.54L34.63,63.50L27.13,63.50L26.84,63.45L26.56,63.36L26.37,63.25L26.14,63.06L25.95,62.83L25.81,62.57L25.73,62.29L25.70,62.07L25.70,45.93L25.73,45.71L25.81,45.43L25.95,45.17L26.09,44.99L26.31,44.80L26.49,44.68L26.69,44.59ZM40.31,55.44L42.88,60.11L46.27,60.11L43.42,55.21L43.94,55.03L44.18,54.92L44.61,54.67L45.00,54.37L45.33,54.03L45.60,53.65L45.83,53.24L45.99,52.81L46.11,52.36L46.16,51.88L46.16,51.42L46.12,51.00L46.04,50.60L45.84,50.02L45.66,49.66L45.43,49.32L45.30,49.16L45.02,48.87L44.69,48.60L44.32,48.37L43.91,48.16L43.46,48.00L42.73,47.83L42.19,47.77L41.63,47.75L36.57,47.75L36.57,60.11L39.58,60.11L39.58,55.44ZM50.50,56.89L47.52,56.89L47.61,57.44L47.79,57.96L48.06,58.45L48.42,58.90L48.86,59.29L49.38,59.62L49.96,59.89L50.61,60.09L51.30,60.21L52.05,60.25L52.74,60.22L53.17,60.15L53.58,60.06L54.15,59.86L54.50,59.70L54.81,59.51L55.21,59.18L55.44,58.93L55.63,58.66L55.85,58.23L55.95,57.92L56.02,57.43L56.02,57.06L55.97,56.68L55.83,56.18L55.68,55.89L55.38,55.51L55.16,55.29L54.93,55.10L54.55,54.87L54.28,54.75L53.31,54.42L51.68,53.98L51.11,53.77L50.94,53.68L50.82,53.57L50.73,53.44L50.66,53.22L50.66,53.07L50.70,52.88L50.80,52.72L50.94,52.58L51.13,52.48L51.37,52.41L51.65,52.38L51.87,52.38L52.10,52.41L52.31,52.46L52.58,52.57L52.74,52.68L52.94,52.88L53.05,53.03L53.15,53.29L53.19,53.49L55.97,53.49L55.87,52.91L55.80,52.63L55.59,52.12L55.46,51.89L55.14,51.45L54.95,51.25L54.53,50.89L54.29,50.73L53.77,50.47L53.49,50.37L53.19,50.29L52.55,50.18L52.20,50.15L51.59,50.15L51.12,50.18L50.67,50.25L50.26,50.34L49.87,50.47L49.50,50.63L49.18,50.82L48.88,51.03L48.63,51.26L48.40,51.51L48.22,51.79L48.07,52.08L47.92,52.54L47.85,53.02L47.85,53.39L47.89,53.76L47.97,54.09L48.09,54.39L48.17,54.53L48.35,54.78L48.56,55.01L48.79,55.20L49.16,55.45L49.43,55.59L49.86,55.75L50.36,55.91L52.18,56.40L52.55,56.53L52.84,56.66L52.98,56.76L53.12,56.94L53.18,57.08L53.19,57.31L53.14,57.50L53.04,57.67L52.88,57.81L52.75,57.89L52.60,57.95L52.33,58.01L52.01,58.03L51.77,58.02L51.55,57.98L51.34,57.92L51.15,57.83L50.89,57.65L50.75,57.51L50.64,57.35L50.56,57.18ZM66.36,46.25L65.76,45.42L65.08,44.60L64.85,44.28L64.69,43.93L64.64,43.74L64.61,43.54L64.60,43.15L64.66,42.77L64.80,42.40L65.01,42.07L65.28,41.78L65.60,41.56L65.96,41.40L66.34,41.31L66.73,41.30L67.12,41.36L67.30,41.43L67.66,41.60L67.97,41.84L68.49,42.43L68.90,42.94L69.30,43.47L69.71,44.07L70.07,44.63L70.40,45.20L70.97,46.30L71.27,46.97L71.72,48.13L71.94,48.83L72.26,50.04L72.40,50.76L72.59,51.99L72.65,52.72L72.70,53.96L72.69,54.62L72.65,55.28L72.59,56.01L72.40,57.24L72.26,57.96L71.94,59.17L71.72,59.87L71.27,61.03L70.97,61.70L70.40,62.80L70.07,63.37L69.71,63.93L69.34,64.47L68.94,65.00L68.53,65.52L68.10,66.02L67.97,66.16L67.66,66.40L67.30,66.57L66.93,66.68L66.54,66.71L66.15,66.66L65.77,66.53L65.43,66.34L65.14,66.08L64.90,65.77L64.72,65.42L64.62,65.04L64.60,64.85L64.61,64.46L64.69,64.07L64.85,63.72L64.96,63.55L65.76,62.58L66.07,62.17L66.64,61.31L66.90,60.87L67.37,59.96L67.77,59.02L68.10,58.05L68.24,57.55L68.47,56.55L68.55,56.05L68.66,55.03L68.70,54.00L68.66,52.97L68.55,51.95L68.36,50.95L68.10,49.95L67.77,48.98L67.37,48.04L66.90,47.13ZM73.78,42.08L73.35,41.42L72.90,40.78L71.80,39.35L71.62,39.00L71.55,38.82L71.48,38.43L71.48,38.04L71.56,37.66L71.71,37.30L71.93,36.97L72.21,36.70L72.54,36.48L72.90,36.33L73.29,36.26L73.68,36.26L74.06,36.34L74.42,36.49L74.59,36.60L74.89,36.85L75.56,37.66L76.12,38.40L76.65,39.15L77.19,39.99L77.63,40.72L78.08,41.53L78.50,42.35L78.89,43.19L79.28,44.11L79.61,44.97L79.89,45.78L80.18,46.73L80.42,47.62L80.63,48.52L80.79,49.36L80.94,50.28L81.06,51.26L81.13,52.12L81.18,53.04L81.20,54.03L81.18,54.96L81.13,55.88L81.06,56.74L80.94,57.72L80.79,58.64L80.63,59.48L80.40,60.44L80.18,61.27L79.91,62.16L79.59,63.10L79.26,63.96L78.92,64.75L78.50,65.65L78.08,66.47L77.63,67.28L77.15,68.07L76.69,68.79L76.16,69.55L75.60,70.29L74.89,71.15L74.59,71.40L74.42,71.51L74.06,71.66L73.87,71.71L73.48,71.75L73.29,71.74L72.90,71.67L72.54,71.52L72.21,71.30L71.93,71.03L71.71,70.70L71.56,70.34L71.51,70.15L71.47,69.76L71.50,69.37L71.62,69.00L71.80,68.65L72.90,67.22L73.35,66.58L73.78,65.92L74.19,65.25L74.57,64.56L74.92,63.86L75.25,63.15L75.56,62.43L75.84,61.70L76.10,60.95L76.33,60.20L76.53,59.44L76.71,58.68L76.86,57.91L76.98,57.13L77.08,56.35L77.14,55.57L77.19,54.79L77.20,54.00L77.19,53.21L77.14,52.43L77.08,51.65L76.98,50.87L76.86,50.09L76.71,49.32L76.53,48.56L76.33,47.80L76.10,47.05L75.84,46.30L75.56,45.57L75.25,44.85L74.92,44.14L74.57,43.44L74.19,42.75Z"/></svg>`;

/* ---------- about: change the name or email here ---------- */
const DEV = { name: "Rahul Mahaseth", email: "rahulmahaseth700@gmail.com", year: 2026 };
const about = () => `<header class="abouttop"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button>
    <div><span class="aboutlogo">${LOGO.replaceAll("#FFB81C", "currentColor")}</span><div><h1>Suna</h1><b>${t("aboutWhat")}</b><small>${t("version")} ${digits(S.version)}</small></div></div></header>
  <div class="page"><section class="group aboutdev"><small>${t("devBy")}</small><h2>${DEV.name}</h2>
    <button class="btn mail" data-a="email">${ic("mail", 24, 2.2)}<span>${t("emailUs")}<small>${DEV.email}</small></span></button></section>
  <section class="aboutfacts"><b>${t("stays")}</b><p class="soft">${t("staysHow")}</p><b>${t("notBank")}</b><p class="soft">${t("about")} ${t("noPin")}</p></section>
  <p class="foot soft small">© ${digits(DEV.year)} ${DEV.name}. ${t("rights")}${ne() ? "।" : "."}</p></div>`;

/* ---------- home ---------- */
function discText(x) {
  if (!x) return `<span class="say">${t("waiting")}</span><span class="hint">${t("tapTest")}</span>`;
  const m = money(x.paisa), size = Math.min(76, 520 / Math.max(5, m.length));
  return `<span class="dir">${ic(x.received ? "down" : "up", 18, 3)}${t(x.received ? "received" : "sent")}</span>
    <span class="amt" style="font-size:${size}px">${m}</span><span class="hint">${ic("again", 17)}${t("hearAgain")}</span>`;
}
const whoLine = x => [x.party, x.label].filter(Boolean).map(esc).join(", ") + ", " + ago(x.at);

function problem() {
  if (!S.allowed) return ["fixAccess", "goAccess", ""];
  if (!S.apps.length) return ["fixApps", "goApps", "", "choose"];
  if (!S.connected) return ["fixConnect", "goAccess", ""];
  if (!S.battery) return ["fixBattery", "goBattery", "warn"];
}
function home() {
  const from = dayStart(), rows = list(from, "all", "", 30), tot = J(Native.totals(from));
  last = rows[0] || list(0, "all", "", 1)[0] || null;
  const live = S.prefs.on && S.allowed && S.apps.length, p = problem();
  return `<div class="page"><section class="field${live ? "" : " off"}">
      <div class="bar"><button class="state" data-a="note" aria-expanded="${note}"><b>${t(!S.prefs.on ? "stopped" : !live ? "stuck" : S.quietNow ? "quiet" : "listening")}</b>${note ? `<span>${t(!S.prefs.on ? "offNote" : !live ? "stuckNote" : S.quietNow ? "quietNote" : "onNote")}</span>` : ""}</button>${sw("power", S.prefs.on, t("listening"))}</div>${oldCard()}
      ${drum(discText(last), last ? "again" : "test", last ? t("hearAgain") : t("tapTest"))}
      <div class="who">${last ? whoLine(last) : ""}</div></section>
    ${p ? `<button class="fix ${p[2]}" data-a="${p[1]}"><span>${t(p[0])}</span><b>${t(p[3] || "fix")}</b></button>` : ""}
    <div class="totals"><div>${t("todayIn")}<strong class="in">${money(tot.in)}</strong><span class="soft">${count(tot.inCount)}</span></div>
      <div>${t("todayOut")}<strong class="out">${money(tot.out)}</strong><span class="soft">${count(tot.outCount)}</span></div></div>
    <button class="set" data-a="counter">${ic("screen")}<span>${t("counter")}<small>${t("counterHow")}</small></span>${ic("next", 20)}</button>
    ${rows.length ? `<div class="day" style="border-top:8px solid var(--mist)"><h2>${t("today")}</h2></div>${rows.map(x => row(x)).join("")}`
      : `<div class="empty" style="border-top:8px solid var(--mist)"><h2>${t("emptyToday")}</h2><p class="soft">${t("emptyTodayHow")}</p></div>`}</div>${tabs()}`;
}
/* Real wallet icons, read from the phone. Each is one CSS rule, however many payments show it. Until it comes, or if the app is gone, the first letter shows. */
const walletIds = new Map(), iconRules = document.head.appendChild(document.createElement("style")); let iconT = 0;
const walletId = label => { let i = walletIds.get(label); if (i === undefined) { walletIds.set(label, i = walletIds.size); clearTimeout(iconT); iconT = setTimeout(() => Native.loadWalletIcons(), 0); } return i; };
const walletIcon = (label, more = "") => `<span class="wi w${walletId(label)}" aria-hidden="true"><s>${esc(label[0] || "?")}</s>${more}</span>`;
function showWalletIcons(x) {
  for (const k in x) if (!walletIds.has(k)) walletIds.set(k, walletIds.size);
  iconRules.textContent = Object.entries(x).filter(e => /^data:image\/png;base64,[\w+/=]+$/.test(e[1])).map(([k, u]) => `.w${walletIds.get(k)}{background:url(${u}) center/cover}.w${walletIds.get(k)} s{display:none}`).join("");
}
const row = (x, act = "open", when = "", on) => `<button class="row" data-a="${act}" data-id="${x.id}"${on === undefined ? "" : ` role="checkbox" aria-checked="${on}"`}>${on === undefined ? walletIcon(x.label, `<i class="${x.received ? "" : "out"}"></i>`) : `<i class="tick"></i>`}
  <span class="mid"><b>${esc(x.party || x.label)}</b><span class="soft small">${x.party ? esc(x.label) + ", " : ""}${when}${clock(x.at)}</span></span>
  <span class="sum ${x.received ? "in" : "out"}">${x.received ? "+" : "−"} ${money(x.paisa)}</span></button>`;
const tabs = () => `<nav class="tabs">${[["home", "home", "today"], ["history", "list", "history"], ["settings", "set", "settings"]].map(([v, i, k]) =>
  `<button data-a="tab" data-v="${v}" ${view === v ? 'aria-current="page"' : ""}>${ic(i)}${t(k)}</button>`).join("")}</nav>`;

/* ---------- history ---------- */
function history() {
  return `<div class="page history"><header class="head dated"><h1>${t("history")}</h1><button class="when" data-a="dates" aria-pressed="${hist.when !== "all"}">${ic("cal", 21)}<span>${whenText()}</span></button></header>
    <label class="search">${ic("find", 22)}<input id="q" type="text" enterkeyhint="search" autocomplete="off" value="${esc(hist.q)}" placeholder="${t("search")}" aria-label="${t("search")}"></label>
    <div class="seg" role="group">${[["all", "all"], ["in", "received"], ["out", "sent"]].map(([d, k]) => `<button data-a="dir" data-v="${d}" aria-pressed="${hist.dir === d}">${t(k)}</button>`).join("")}</div>
    ${walletBar()}<div class="sums" id="sums">${sums()}</div>
    <div id="rows">${histRows()}</div></div>${tabs()}`;
}
/* ---- date filter. Worked out each time it is used, so "Today" is still right after midnight. */
const DATES = ["all", "today", "yesterday", "week", "month", "lastMonth"];
const iso = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const localDay = s => { const [y, m, d] = s.split("-"); return new Date(+y, m - 1, +d); };
function range(h = hist) { // [first moment, first moment after], 0 for no limit
  const n = new Date(), y = n.getFullYear(), m = n.getMonth(), d = n.getDate(), at = (...x) => new Date(...x).getTime();
  switch (h.when) {
    case "today": return [at(y, m, d), 0];
    case "yesterday": return [at(y, m, d - 1), at(y, m, d)];
    case "week": return [at(y, m, d - 6), 0];
    case "month": return [at(y, m, 1), 0];
    case "lastMonth": return [at(y, m - 1, 1), at(y, m, 1)];
    case "pick": { const b = localDay(h.b); return [localDay(h.a).getTime(), at(b.getFullYear(), b.getMonth(), b.getDate() + 1)]; }
  }
  return [0, 0];
}
const SHORT = ["जन", "फेब", "मार्च", "अप्रिल", "मे", "जुन", "जुलाई", "अगस्ट", "सेप्ट", "अक्टो", "नोभ", "डिस"];
const shortDay = s => { const d = localDay(s), yr = d.getFullYear() === new Date().getFullYear() ? "" : " " + d.getFullYear(); return digits(d.getDate() + " ") + (ne() ? SHORT[d.getMonth()] : d.toLocaleDateString("en-GB", { month: "short" })) + digits(yr); };
const whenText = () => hist.when !== "pick" ? t("d_" + hist.when) : hist.a === hist.b ? shortDay(hist.a) : shortDay(hist.a) + " – " + shortDay(hist.b);
function datesSheet() {
  hideToast(); const now = iso(new Date()), f = (id, k, v) => `<label>${t(k)}<input type="date" id="${id}" max="${now}" value="${v}"></label>`;
  layer.innerHTML = `<div class="scrim" data-a="close"><div class="sheet" role="dialog" aria-modal="true"><h1>${t("dates")}</h1>
    <div class="presets">${DATES.map(k => `<button data-a="when" data-v="${k}" aria-pressed="${hist.when === k}">${t("d_" + k)}</button>`).join("")}</div>
    <h2>${t("pickDates")}</h2><div class="days">${f("dA", "from", hist.a || now)}${f("dB", "to", hist.b || now)}</div>
    <button class="btn" data-a="when" data-v="pick">${t("showDates")}</button></div></div>`;
}

/* One button for each chosen payment app, and for any other wallet with saved payments. */
function walletBar() {
  const on = hist.app;
  const all = [...new Set([...S.apps.map(a => a.label), ...J(Native.wallets()), ...(on ? [on] : [])])];
  return all.length < 2 ? "" : `<div class="wallets" role="group" aria-label="${t("app")}">${["", ...all].map(w => `<button data-a="wallet" data-v="${esc(w)}" aria-pressed="${w === on}">${w ? walletIcon(w) + esc(w) : t("everyApp")}</button>`).join("")}</div>`;
}
function sums() {
  const s = J(Native.walletTotals(hist.app, ...range())), w = hist.app, one = (k, all, v, c) => `<div>${esc(w ? t(k, { w }) : t(all))}<strong class="${c}">${money(v)}</strong></div>`;
  return one("walletIn", "totalIn", s.in, "in") + one("walletOut", "totalOut", s.out, "out") + `<button class="exp" data-a="export" aria-label="${t("exportBtn")}">${ic("save", 18)}${t("export")}</button>`;
}

/* ---------- export: a panel over the screen, with the dates and the app already chosen in History ---------- */
let exp = { when: "month", a: "", b: "", app: "", n: 0 };
const EXP_DATES = ["today", "yesterday", "month"];
const expApps = () => [...new Set([...S.apps.map(a => a.label), ...J(Native.wallets()), ...(exp.app ? [exp.app] : [])])];
/* The first and last day in the file, as yyyy-mm-dd. */
const expDays = e => { const [a, b] = range(e), from = a || J(Native.walletTotals(e.app, a, b)).first; return [iso(from ? new Date(from) : new Date()), iso(b ? new Date(b - 1) : new Date())]; };
const span = ([a, b]) => a === b ? shortDay(a) : shortDay(a) + " – " + shortDay(b);
const expLayer = (title, body, part = "") => { hideToast(); const still = $(".expsheet"); layer.innerHTML = `<div class="scrim${still ? " still" : ""}" data-a="close"><div class="sheet expsheet" data-part="${part}" role="dialog" aria-modal="true"><h1>${title}</h1>${body}</div></div>`; };
function expSheet() {
  exp.n = J(Native.walletTotals(exp.app, ...range(exp))).n;
  const off = exp.n ? "" : "disabled", pill = (act, icon, text) => `<button data-a="${act}">${icon}<span>${text}</span>${ic("open", 18)}</button>`;
  const file = (k, icon, how) => { const T = k.toUpperCase(); return `<div class="expfile">${ic(icon, 26, 2)}<div><b>${T}</b><small>${t(how)}</small></div>
    <button class="expshare" data-a="expShare" data-v="${k}" aria-label="${t("share")}, ${T}" ${off}>${ic("share", 20, 2.2)}</button><button class="expsave" data-a="expSave" data-v="${k}" aria-label="${t("saveBtn")}, ${T}" ${off}>${ic("save", 18)}${t("saveBtn")}</button></div>`; };
  expLayer(exp.n ? count(exp.n, "exp") : t("exp0"), `<div class="exppick">${pill("expDates", ic("cal", 20, 2.2), exp.when === "pick" ? span([exp.a, exp.b]) : t("d_" + exp.when))}${expApps().length > 1 ? pill("expApps", exp.app ? walletIcon(exp.app) : ic("phone", 20, 2.2), exp.app ? esc(exp.app) : t("everyApp")) : ""}</div>${file("pdf", "doc", "pdfHow")}${file("csv", "table", "csvHow")}`);
}
const expRow = (act, v, on, icon, text, small) => `<button class="exprow" role="radio" aria-checked="${on}" data-a="${act}" data-v="${esc(v)}">${icon}<b>${text}</b><small>${small}</small><i>${ic("tick", 16, 3.4)}</i></button>`;
function expDatesSheet() {
  const own = !EXP_DATES.includes(exp.when), days = expDays(exp), now = iso(new Date()), f = (id, k, v) => `<label>${t(k)}<input type="date" id="${id}" max="${now}" value="${v}"></label>`;
  expLayer(t("whichDates"), `<div role="radiogroup" aria-label="${t("whichDates")}">${EXP_DATES.map(k => expRow("expWhen", k, exp.when === k, "", t("d_" + k), span(expDays({ when: k })))).join("")}${expRow("expWhen", "pick", own, "", t("anyDate"), "")}</div>
    <div class="days">${f("eA", "from", days[0])}${f("eB", "to", days[1])}</div><button class="btn" data-a="expBack">${t("done")}</button>`, "dates");
}
function expAppsSheet() {
  const r = range(exp), n = a => count(J(Native.walletTotals(a, ...r)).n);
  expLayer(t("whichApps"), `<div role="radiogroup" aria-label="${t("whichApps")}">${["", ...expApps()].map(a => expRow("expApp", a, exp.app === a, a ? walletIcon(a) : `<span class="wi">${ic("phone", 16, 2.2)}</span>`, a ? esc(a) : t("everyApp"), n(a))).join("")}</div>`, "apps");
}
const runExport = (type, share) => { const [from, to] = range(exp); Native.export(JSON.stringify({ from, to, app: exp.app, type }), share); };
/* Delete moves a payment to Deleted history at any time. Deleting permanently is possible only when it is more than 60 days old. The phone checks the same rule again. */
const isOld = x => { const n = new Date(); return x.at < new Date(n.getFullYear(), n.getMonth(), n.getDate() - 60).getTime(); };
const freeOn = x => { const d = new Date(x.at); return shortDay(iso(new Date(d.getFullYear(), d.getMonth(), d.getDate() + 61))); };
/* Payments older than 60 days: keep, or delete permanently? Nothing is deleted without an answer. */
const oldDates = o => { const d = ms => { const s = iso(new Date(ms)); return shortDay(s); }; return { a: d(o.first), b: d(o.last) }; };
function oldCard() {
  const o = J(Native.oldPayments()); if (!o || !o.ask) return "";
  return `<div class="old"><h2>${t("oldTitle")}</h2><p class="soft">${o.n === 1 ? t("old1") : t("oldN", { n: o.n })} ${t("oldSafe")}</p>
    <div><button class="btn" data-a="oldKeep">${t("keep")}</button><button class="btn danger" data-a="oldAsk">${t("erase")}</button></div>${o.live ? `<button class="link" data-a="oldExport" data-x="${o.first}" data-y="${o.last}">${t("oldExport")}</button>` : ""}</div>`;
}
// People may type Nepali digits, so search with plain ones.
const plain = q => q.replace(/[०-९]/g, d => "०१२३४५६७८९".indexOf(d));
function histRows(skip = 0) {
  const n = skip ? PAGE : hist.limit, [from, to] = range(), rows = list(from, hist.dir, plain(hist.q), n, skip, hist.app, to);
  if (!rows.length && !skip) return hist.q || hist.app || hist.when !== "all" || hist.dir !== "all"
    ? `<div class="empty"><h2>${t("noMatch")}</h2><p class="soft">${t("noMatchHow")}</p><button class="btn plain" data-a="clearSearch">${t("clear")}</button></div>`
    : `<div class="empty"><h2>${t("noHistory")}</h2><p class="soft">${t("noHistoryHow")}</p></div>`;
  let out = "", d = skip ? hist.day : "";
  for (const x of rows) { const n = day(x.at); if (n !== d) { d = n; out += `<div class="day">${n}</div>`; } out += row(x); }
  hist.day = d;
  return out + (rows.length === n ? `<div class="pad"><button class="btn plain" data-a="more">${t("more")}</button></div>` : "");
}

/* ---------- settings ---------- */
const setRow = (k, label, how) => `<div class="set"><span>${t(label)}${how ? `<small>${t(how)}</small>` : ""}</span>${sw("pref:" + k, S.prefs[k], t(label))}</div>`;
const link = (a, label, how) => `<button class="set" data-a="${a}"><span>${label}${how ? `<small>${how}</small>` : ""}</span>${ic("next", 20)}</button>`;
const slider = (k, label, min, max, stepBy) => { const v = S.prefs[k];
  return `<div class="set col"><div><span>${t(label)}</span><output id="o-${k}">${digits(v)}%</output></div>
  <input type="range" data-k="${k}" min="${min}" max="${max}" step="${stepBy}" value="${v}" aria-label="${t(label)}" style="--v:${(v - min) / (max - min) * 100}%"></div>`; };
/* Letters and voice are separate choices. Titles stay in both languages so nobody gets stuck. */
const langSeg = (k, title, how) => `<div class="set col"><div><span>${title}<small>${t(how)}</small></span></div><div class="seg" role="group" aria-label="${title}">${[["ne", "नेपाली"], ["en", "English"]].map(([v, n]) =>
  `<button data-a="lang" data-k="${k}" data-v="${v}" aria-pressed="${S.prefs[k] === v}">${k === "voice" ? ic("home", 22) : ""}${n}</button>`).join("")}</div></div>`;
const voicePick = () => { const l = S.prefs.voice, k = l + "Voice"; return `<div class="set col"><div><span>${t("voiceKind")}<small>${t("voiceHow")}</small></span></div><div class="seg four" role="group" aria-label="${t("voiceKind")}">${t(k + "s").split(",").map((n, i) =>
  `<button data-a="voiceNo" data-k="${k}" data-v="${i + 1}" aria-pressed="${S.prefs[k] === i + 1}">${ic("home", 22)}${n}</button>`).join("")}</div></div>`; };
const langPick = () => langSeg("ui", "अक्षर / Letters", "lettersHow") + langSeg("voice", "आवाज / Voice", "voiceHow");
const hour = h => clock(new Date(2026, 0, 1, h).getTime());
const stepper = (k, l) => `<label>${t(l)}<div class="step"><button class="icon" data-a="hour" data-k="${k}" data-v="-1" aria-label="${t(l)} −">−</button>${hour(S.prefs[k])}<button class="icon" data-a="hour" data-k="${k}" data-v="1" aria-label="${t(l)} +">+</button></div></label>`;

function settings() {
  if (sub === "apps") return `<header class="head back"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button><h1>${t("sApps")}</h1></header><div class="page">${appList()}</div>`;
  if (sub === "check") return `<header class="head back"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button><h1>${t("check")}</h1></header>
    <div class="page check" style="padding:4px 20px 24px"><p class="soft" style="margin-bottom:14px">${t("checkHow")}</p><textarea id="msg" aria-label="${t("check")}">${esc(checked.text)}</textarea>
    <button class="btn" style="margin-top:12px" data-a="check">${t("checkBtn")}</button><div id="res">${checked.html}</div></div>`;
  if (sub === "unread") { const u = J(Native.unread());
    return `<header class="head back"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button><h1>${t("unread")}</h1></header>
    <div class="page">${u.length ? `<p class="soft" style="padding:0 20px 16px">${t("unreadHow")}</p>${u.map(m => `<div class="msg"><b>${esc(m.label)}</b>, ${ago(m.at)}\n${esc(m.body)}</div>`).join("")}
      <div style="padding:16px 20px;display:grid;gap:10px"><button class="btn" data-a="copyUnread">${t("copy")}</button><button class="btn plain" data-a="clearUnread">${t("clearAll")}</button></div>` : `<div class="empty"><h2>${t("unreadNone")}</h2></div>`}</div>`; }
  if (sub === "deleted") return deleted();
  if (sub === "about") return about();
  if (SUBS[sub]) return SUBS[sub]();
  const p = S.prefs, bad = problem(), names = S.apps.map(a => a.label).join(", "), speaks = [p.sayReceived && "sayIn", p.saySent && "saySent"].filter(Boolean);
  const voice = `${p.voice === "ne" ? "नेपाली" : "English"}, ${t(p.voice + "Voices").split(",")[p[p.voice + "Voice"] - 1] || ""}, ${t("loud")} ${digits(p.volume)}%`;
  const item = (i, a, label, now) => `<button class="set item" data-a="${a}">${ic(i, 22, 2.1)}<span>${t(label)}<small>${esc(now)}</small></span>${ic("next", 18)}</button>`;
  return `<div class="page"><header class="head"><h1>${t("settings")}</h1></header>
    <div class="seg letters" role="group" aria-label="${t("lettersHow")}">${[["ne", "नेपाली"], ["en", "English"]].map(([v, n]) => `<button data-a="lang" data-k="ui" data-v="${v}" aria-pressed="${p.ui === v}">${n}</button>`).join("")}</div>
    ${bad ? `<div class="health bad">${ic("note", 24)}<span><b>${t(bad[0])}</b></span><button data-a="${bad[1]}">${t(bad[3] || "fix")}</button></div>` : `<div class="health">${ic("tick", 24, 2.8)}<span><b>${t("ready")}</b><small>${t("readyHow")}</small></span></div>`}
    ${item("home", "sub:voice", "sVoice", voice)}${item("phone", "sub:apps", "sApps", names || t("fixApps"))}${item("speak", "sub:speak", "sWhat", speaks.length ? speaks.map(k => t(k)).join(", ") : t("speaksNone"))}
    ${item("clock", "sub:data", "sHistory", t("sHistoryHow"))}${item("help", "sub:help", "sHelp", t("sHelpHow"))}${item("info", "sub:about", "aboutApp", DEV.name + ", " + t("version") + " " + digits(S.version))}</div>${tabs()}`;
}
/* The pages behind the rows of Settings. */
const SUBS = {
  voice: () => `${upBar(t("sVoice"))}<div class="page voicepage">${langSeg("voice", t("speakIn"), "voiceHow")}${voicePick()}<section class="group cut">${slider("volume", "loud", 10, 100, 10)}${slider("speed", "speed", 70, 150, 10)}</section>
    ${setRow("bell", "bell")}${setRow("sayWallet", "sayWallet")}</div><div class="expgo one"><button class="btn slim" data-a="test">${ic("home", 24)}${t("testVoice")}</button></div>`,
  speak: () => { const p = S.prefs; return `${upBar(t("sWhat"))}<div class="page"><section class="group flat">${setRow("sayReceived", "sayIn")}${setRow("saySent", "saySent", "saySentHow")}</section>
    <section class="group">${setRow("hideAmount", "hide", "hideHow")}
      <div class="set"><span>${t("min")}<small>${t("minHow")}</small></span><input class="num" id="min" inputmode="numeric" maxlength="6" value="${p.minRupees ? digits(p.minRupees) : ""}" placeholder="${ne() ? "रु ०" : "Rs 0"}" aria-label="${t("min")}"></div></section>
    ${setRow("quiet", "quiet", "quietHow")}${p.quiet ? `<div class="times">${stepper("quietFrom", "from")}${stepper("quietTo", "to")}</div>` : ""}</div>`; },
  data: () => { const o = J(Native.oldPayments()); return `${upBar(t("sHistory"))}<div class="page"><p class="soft pad20">${t("dataHow")}</p>
    <section class="group flat">${link("sub:export", t("exportTitle"), t("exportHow"))}${link("sub:deleted", t("deletedHistory"), count(Native.deletedCount()))}</section>
    ${o ? `<div class="olds"><b>${o.n === 1 ? t("old1") : t("oldN", { n: o.n })}</b><p class="soft">${t("oldStay")}</p><button class="btn" data-a="oldAsk">${t("oldDelete")}</button></div>` : `<div class="olds"><b>${t("oldHistory")}</b><p class="soft">${t("oldNever")}</p></div>`}</div>`; },
  help: () => { const stat = (a, label, how, ok, yes, no) => `<button class="set" data-a="${a}"><span>${t(label)}<small>${t(how)}</small></span><b class="${ok ? "in" : "no"}">${t(ok ? yes : no)}</b>${ic("next", 18)}</button>`;
    return `${upBar(t("sHelp"))}<div class="page"><section class="group flat"><h2>${t("noSpeak")}</h2>${stat("goAccess", "access", "accessHow", S.allowed, "on", "off")}${stat("goBattery", "battery", "batteryHow", S.battery, "batteryOk", "batteryNo")}</section>
    <section class="group"><h2>${t("missing")}</h2>${link("sub:check", t("check"), t("checkShort"))}${link("sub:unread", t("unread"), count(J(Native.unread()).length, "msg"))}</section>
    ${link("email", t("emailUs"), DEV.email)}</div>`; },
  battery: () => `${upBar(t("battery"))}<div class="page pad20">${S.battery ? `<div class="okline">${ic("tick", 30, 3.4)}${t("batteryDone")}</div>` : `<p class="soft" style="margin-bottom:16px">${t("batteryWhy")}</p>${batteryHelp()}`}</div>
    <div class="expgo one"><button class="btn" data-a="openBattery">${batteryBtn()}</button></div>`,
};
const upBar = title => `<header class="head back"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button><h1>${title}</h1></header>`;
function deleted() {
  const d = see(J(Native.deleted()));
  if (!d.length) { sel = null; return upBar(t("deletedHistory")) + `<div class="page"><div class="empty"><h2>${t("deletedNone")}</h2><p class="soft">${t("deletedHow")}</p></div></div>`; }
  if (sel) { const here = new Set(d.map(x => x.id)); sel.forEach(id => here.has(id) || sel.delete(id)); }
  const when = x => day(x.at) + ", ", old = d.some(isOld);
  return sel ? `<header class="head back"><button class="icon" data-a="selEnd" aria-label="${t("close")}">${ic("x")}</button><h1 id="selN"></h1><button class="link end" data-a="selAll"></button></header>
      <div class="page picking">${d.map(x => row(x, "pick", when(x), sel.has(x.id))).join("")}</div>
      <div class="actions"><button class="btn" data-a="restore" data-id="sel">${t("restore")}</button>${old ? `<button class="btn plain warn" data-a="eraseAsk" data-id="sel">${t("erase")}</button>` : ""}</div>`
    : `<header class="head back"><button class="icon" data-a="up" aria-label="${t("back")}">${ic("back")}</button><h1>${t("deletedHistory")}</h1><button class="link end" data-a="selStart">${t("select")}</button></header>
      <div class="page"><p class="soft" style="padding:0 20px 10px">${t("deletedHow")}</p>${d.map(x => row(x, "openDeleted", when(x))).join("")}
      <div class="pad" style="display:grid;gap:10px;border-top:8px solid var(--mist)"><button class="btn" data-a="restore" data-id="">${t("restoreAll")}</button>${old ? `<button class="btn plain warn" data-a="eraseAsk" data-id="">${t("eraseAllBtn")}</button>` : ""}</div></div>`;
}
/* Ticking a payment changes that row and the counters, never the whole list. */
function selCount() {
  if (!sel || !$("#selN")) return;
  const all = document.querySelectorAll(".row").length;
  $("#selN").textContent = t("selected", { n: sel.size }); $("[data-a=selAll]").textContent = t(sel.size === all ? "selectNone" : "selectAll");
  document.querySelectorAll(".actions .btn").forEach(b => { b.disabled = !sel.size; });
}
function appList() {
  if (!apps) return `<div class="empty soft">${t("loading")}</div>`;
  const sug = apps.filter(a => a.suggested || a.on), rest = apps.filter(a => !a.suggested && !a.on);
  const one = a => `<button class="app" role="checkbox" aria-checked="${a.on}" data-a="app" data-p="${esc(a.pkg)}"><span class="noicon">${a.icon ? `<img src="${esc(a.icon)}" alt="">` : esc(a.label[0] || "?")}</span><span>${esc(a.label)}</span><i class="tick">${ic("tick", 22, 3.4)}</i></button>`;
  return (sug.length ? sug.map(one).join("") : `<p style="padding:14px 20px">${t("noPay")}</p>`) +
    (showAll || !sug.length ? `<div style="border-top:8px solid var(--mist);padding-top:8px">${rest.map(one).join("")}</div>` : rest.length ? `<button class="link" style="padding:8px 20px" data-a="showAll">${t("allApps")}</button>` : "");
}

/* ---------- setup ---------- */
const stepList = keys => `<ol class="steps">${keys.map(k => `<li><span>${t(k)}</span></li>`).join("")}</ol>`;
/* How to choose "Unrestricted". Older phones have a different page. */
const batteryHelp = () => { const direct = S.sdk >= 31 || S.xiaomi || S.samsung, dot = on => `<span class="dot${on ? " on" : ""}"></span>`;
  return (direct ? `<div class="phone" aria-hidden="true"><div class="set"><span>${S.xiaomi ? "No restrictions" : "Unrestricted"}</span>${dot(true)}</div><div class="set"><span>${S.xiaomi ? "Battery saver" : "Optimized"}</span>${dot(false)}</div></div>` : "") +
    stepList(S.samsung ? ["b1", "b2s", "b3", "p1d"] : direct ? ["b1", "b2", S.xiaomi ? "b3x" : "b3", "p1d"] : ["b1", "b2old", "b3old", "p1d"]) + (S.samsung ? "" : `<p class="soft">${t("bAuto")}</p>`); };
const batteryBtn = () => t(S.samsung ? "appInfo" : "openBatt");
function setup() {
  if (step === 0) return `<div class="lang">${drum(LOGO, "none", "Suna").replace("<button", '<button tabindex="-1" aria-hidden="true"')}<div class="brand">Suna</div>
    <div class="pick"><h1>${t("pickLang")}</h1>${langPick()}<button class="btn" data-a="next">${t("next")}</button></div></div>`;
  const band = (h, p) => `<div class="band"><div class="prog"><button class="icon" data-a="prev" aria-label="${t("back")}">${ic("back")}</button>${[1, 2, 3, 4, 5].map(n => `<u class="${n <= step ? "done" : ""}"></u>`).join("")}</div><h1>${t(h)}</h1><p>${t(p)}</p></div>`;
  const wrap = (h, p, body, go, flush = "") => `<div class="setup">${band(h, p)}<div class="body ${flush}">${body}</div><div class="go">${go}</div></div>`;
  if (step === 1) return wrap("c1", "c1How", `<ul class="facts">${[["eye", 1], ["lock", 2], ["phone", 3], ["note", 4]].map(([i, n]) => `<li>${ic(i, 28)}<div><b>${t("f" + n)}</b><span class="soft">${t("f" + n + "b")}</span></div></li>`).join("")}</ul>`, `<button class="btn" data-a="next">${t("agree")}</button>`);
  if (step === 2) return wrap("a1", "a1How", appList(), `<button class="btn" data-a="next" ${S.apps.length ? "" : "disabled"}>${t("next")}</button>`, "flush");
  if (step === 3) return wrap("p1", "p1How", S.allowed ? `<div class="okline">${ic("tick", 30, 3.4)}${t("allowed")}</div>` :
    `<div class="phone" aria-hidden="true"><div class="set"><span>Suna</span><span class="switch" aria-checked="true" style="flex:none"></span></div></div>
     ${stepList(S.sdk >= 30 ? ["p1a", "p1on", "p1d"] : ["p1a", "p1b", "p1c", "p1d"])}
     <details><summary>${t("greyed")}</summary><p>${t("greyedHow")}</p><button class="link" data-a="appInfo">${t("appInfo")}</button></details>`,
    S.allowed ? `<button class="btn" data-a="next">${t("next")}</button>` : `<button class="btn" data-a="goAccess">${t(S.sdk >= 30 ? "turnOn" : "openSet")}</button>`);
  if (step === 4) return wrap("t1b", "bHow", S.battery ? `<div class="okline">${ic("tick", 30, 3.4)}${t("batteryDone")}</div>` : batteryHelp(),
    S.battery ? `<button class="btn" data-a="next">${t("next")}</button>` : `<button class="btn" data-a="openBattery">${batteryBtn()}</button><button class="btn plain" data-a="next">${t("battSet")}</button>`);
  return wrap("t1", "t1How", `<div style="padding:16px 0 10px">${drum(`<span class="say">${money(50000)}</span>`, "test", t("testVoice"))}</div>
    <details><summary>${t("noSound")}</summary><p>${t("noSoundHow")}</p></details>`, `<button class="btn" data-a="finish" ${tested ? "" : "disabled"}>${t("heard")}</button>`);
}

/* ---------- layers ---------- */
function openTx(id, gone) {
  const x = find(id); if (!x) return; hideToast();
  const sec = x.delay < 0 ? "" : (Math.max(100, x.delay) / 1000).toFixed(1);
  const lock = `<p class="soft small lock">${t("tooNew", { d: freeOn(x) })}</p>`;
  const line = (k, v) => v ? `<dt>${t(k)}</dt><dd>${v}</dd>` : "";
  layer.innerHTML = `<div class="scrim" data-a="close"><div class="sheet" role="dialog" aria-modal="true"><div>${t(x.received ? "received" : "sent")}</div><div class="big ${x.received ? "in" : "out"}">${money(x.paisa)}</div>
    <dl>${line("person", esc(x.party))}${line("app", esc(x.label))}${line("time", day(x.at) + ", " + clock(x.at))}${line("txn", esc(x.txn))}${line("voice", x.spoken ? t("spokenIn", { s: sec }) : t("notSpoken"))}</dl>
    ${x.received && !gone ? `<p class="soft small">${t("proof")}</p>` : ""}${gone ? `<button class="btn" data-a="restore" data-id="${x.id}">${ic("again", 22)}${t("restore")}</button>${isOld(x) ? `<button class="btn plain warn" data-a="eraseAsk" data-id="${x.id}">${t("erase")}</button>` : lock}`
      : `<button class="btn" data-a="againId" data-id="${x.id}">${ic("again", 22)}${t("hearAgain")}</button><button class="btn plain" data-a="del" data-id="${x.id}">${t("del")}</button>`}</div></div>`;
}
const find = id => seen.get(+id);

const hideToast = () => $("#toast").classList.remove("show"); // so it never covers a button
const ask = (title, how, yes, act, id) => { hideToast(); layer.innerHTML = `<div class="scrim" data-a="close"><div class="sheet" role="alertdialog" aria-modal="true"><h1>${title}</h1><p>${how}</p><button class="btn red" data-a="${act}" data-id="${id}">${yes}</button><button class="btn plain" data-a="closeBtn">${t("keep")}</button></div></div>`; };

let counterOn = false;
function counter() {
  if (!counterOn) return;
  const tot = J(Native.totals(dayStart())), live = S.prefs.on && S.allowed && S.apps.length;
  layer.innerHTML = `<div class="counter${live ? "" : " off"}${speaking ? " speaking" : ""}"><div class="rings"><i style="animation:ring 1s ease-out infinite"></i><i style="animation:ring 1s .3s ease-out infinite"></i></div>
    <div class="bar"><b id="clk">${clock(Date.now())}</b><button class="icon" data-a="close" aria-label="${t("close")}">${ic("x")}</button></div>
    <div class="mid">${last ? `<div class="label">${ic(last.received ? "down" : "up", 30, 3)}${t(last.received ? "received" : "sent")}</div><div class="giant" id="giant" style="font-size:100px">${money(last.paisa)}</div><div class="name">${whoLine(last)}</div>` : `<div class="label">${t("waiting")}</div>`}</div>
    <div class="bottom"><div>${t("todayIn")}<b>${money(tot.in)}</b></div><div>${count(tot.inCount)}</div></div></div>`;
  const g = $("#giant"); if (g) { const w = g.parentElement.clientWidth, h = g.parentElement.clientHeight; g.style.fontSize = Math.min(100 * w / g.offsetWidth, h * .52) + "px"; }
}
let toastT; function toast(m) { const e = $("#toast"); e.textContent = m; e.classList.add("show"); clearTimeout(toastT); toastT = setTimeout(() => e.classList.remove("show"), 3200); }

/* ---------- drawing ---------- */
const key = () => step >= 0 ? "setup" + step : view + ":" + sub;
const scroller = () => $(".page") || $(".setup .body");
const keepScroll = () => { const p = scroller(); if (p) scrolls[key()] = p.scrollTop; };
/* Draws the current screen where the user left it. */
function draw() {
  document.documentElement.lang = S.prefs.ui;
  seen.clear(); drawnDay = dayStart();
  app.className = step >= 0 ? "setting-up" : view === "home" ? (S.prefs.on && S.allowed && S.apps.length ? "home" : "home off") : "";
  app.innerHTML = step >= 0 ? setup() : view === "home" ? home() : view === "history" ? history() : settings();
  const p = scroller(); if (p) p.scrollTop = scrolls[key()] || 0;
  const w = $("[data-a=wallet][aria-pressed=true]"); if (w) w.parentElement.scrollLeft = w.offsetLeft - 20;
  selCount(); counter(); ticking();
}
const redraw = () => { keepScroll(); draw(); };
/* The app came back into view. Skip the work when nothing is different. */
function refresh() {
  const now = Native.status(), same = now === raw && drawnDay === dayStart();
  raw = now; S = J(raw); if (S.speaking !== speaking) setSpeaking(S.speaking);
  if ((sub === "apps" || step === 2) && !apps) Native.loadApps();
  if (same) tick(); else redraw();
}

/* ---------- moving between screens ---------- */
const remember = () => Native.saveScreen(JSON.stringify({ view, sub, nav, scrolls, hist }));
function go(v, s = "") {
  if (v === view && s === sub) { const p = scroller(); if (p) p.scrollTop = 0; return; } // already here: go to the top
  keepScroll();
  nav.push([view, sub]);
  nav = nav.filter(([a, b]) => a !== v || b !== s); // a screen is never in the history twice
  arrive(v, s);
}
function arrive(v, s) {
  view = v; sub = s; note = false;
  if (s === "apps") Native.loadApps();
  draw(); remember();
}
/* One step back. False when there is nowhere left to go, and Android then leaves the app. */
function back() {
  if (sel) { ACT.selEnd(); return true; }
  if (!nav.length && view === "home") return false;
  keepScroll();
  if (sub) { delete scrolls[key()]; apps = null; showAll = false; checked = { text: "", html: "" }; } // this one is finished with
  arrive(...(nav.pop() || ["home", ""]));
  return true;
}
/* Android may close a hidden app to save memory. Reopen it where it was. */
function resume() {
  try { const m = J(Native.screen()); if (step >= 0 || !m.view) return; ({ view, sub, nav, scrolls } = m); hist = { ...hist, ...m.hist }; if (sub === "export") sub = ""; nav = nav.filter(n => n[1] !== "export"); if (sub === "apps") Native.loadApps(); } catch (_) {}
}
const save = (k, v) => { S.prefs[k] = v; Native.set(JSON.stringify({ k, v })); };
/* The rings move from the first sound to the last word: the phone says when each happens. */
const setSpeaking = on => { speaking = on; document.querySelectorAll(".drum:not([data-a=none]),.counter").forEach(e => e.classList.toggle("speaking", on)); };

/* The payments a button is for: the ticked ones, one id, or "" for all of them. */
const picked = e => e.dataset.id === "sel" ? [...sel].join(",") : e.dataset.id;

const ACT = {
  tab: e => go(e.dataset.v), up: () => back(), none() {},
  power() { save("on", !S.prefs.on); redraw(); },
  note() { note = !note; redraw(); },
  again() { Native.repeat(last.id); }, test() { Native.test(500, true); if (step === 5 && !tested) { tested = true; $("[data-a=finish]").disabled = false; } },
  againId: e => { Native.repeat(+e.dataset.id); },
  open: e => openTx(e.dataset.id), openDeleted: e => openTx(e.dataset.id, true), close(e, ev) { if (e.classList.contains("scrim") && ev.target !== e) return; closeLayer(); },
  del(e) { Native.remove(e.dataset.id); closeLayer(); redraw(); toast(t("deleted")); },
  restore(e) { const n = picked(e); Native.restore(n); sel = null; closeLayer(); redraw(); toast(t("restored")); },
  eraseAsk(e) { // only the ones that may go, so the number in the question is always right
    const n = picked(e), want = n ? n.split(",").map(find) : [...seen.values()], ok = want.filter(isOld);
    if (!ok.length) return toast(t("noneOld"));
    ask(ok.length === 1 ? t("eraseOne") : t("eraseMany", { n: ok.length }), t("eraseHow") + (ok.length < want.length ? " " + t("newStay") : ""), t("erase"), "erase", ok.map(x => x.id).join(","));
  },
  erase(e) { Native.erase(e.dataset.id); sel = null; closeLayer(); redraw(); toast(t("erased")); },
  selStart() { sel = new Set(); redraw(); }, selEnd() { sel = null; redraw(); },
  pick(e) { const id = +e.dataset.id, on = !sel.has(id); on ? sel.add(id) : sel.delete(id); e.setAttribute("aria-checked", on); selCount(); },
  selAll() { const rows = [...document.querySelectorAll(".row")], on = sel.size < rows.length; rows.forEach(e => { e.setAttribute("aria-checked", on); on ? sel.add(+e.dataset.id) : sel.delete(+e.dataset.id); }); selCount(); },
  counter() { counterOn = true; Native.keepAwake(true); counter(); ticking(); },
  dir(e) { hist.dir = e.dataset.v; document.querySelectorAll("[data-a=dir]").forEach(b => b.setAttribute("aria-pressed", b === e)); search(); },
  wallet(e) { hist.app = e.dataset.v; document.querySelectorAll("[data-a=wallet]").forEach(b => b.setAttribute("aria-pressed", b === e)); $("#sums").innerHTML = sums(); search(); },
  dates: () => datesSheet(),
  when(e) {
    let v = e.dataset.v;
    if (v === "pick") { const a = $("#dA").value, b = $("#dB").value; if (!a && !b) return; [hist.a, hist.b] = [a || b, b || a].sort(); }
    hist.when = v; hist.limit = PAGE; closeLayer(); scrolls[key()] = 0; draw(); remember();
  },
  export() { exp = { ...exp, when: hist.when, a: hist.a, b: hist.b, app: hist.app }; expSheet(); },
  expDates: () => expDatesSheet(), expApps: () => expAppsSheet(), expBack: () => expSheet(),
  expApp(e) { exp.app = e.dataset.v; expSheet(); },
  expWhen(e) { if (e.dataset.v === "pick") [exp.a, exp.b] = expDays(exp); exp.when = e.dataset.v; expDatesSheet(); },
  expSave: e => runExport(e.dataset.v, false), expShare: e => runExport(e.dataset.v, true),
  oldExport(e) { exp = { ...exp, when: "pick", a: iso(new Date(+e.dataset.x)), b: iso(new Date(+e.dataset.y)), app: "" }; expSheet(); },
  oldKeep() { Native.oldKeep(); redraw(); toast(t("oldKept")); },
  oldAsk(e) { const o = J(Native.oldPayments()); if (o) ask(o.n === 1 ? t("eraseOne") : t("eraseMany", { n: o.n }), t("oldAskHow", { ...oldDates(o), h: o.live, g: o.n - o.live }) + " " + t("eraseHow"), t("erase"), "oldYes", o.last + 1); },
  oldYes(e) { Native.oldErase(+e.dataset.id); last = null; closeLayer(); redraw(); toast(t("erased")); },
  clearSearch() { hist = { dir: "all", q: "", app: "", when: "all", a: "", b: "", limit: PAGE }; scrolls[key()] = 0; draw(); },
  more(e) { const skip = hist.limit; hist.limit += PAGE; e.parentElement.outerHTML = histRows(skip); },
  voiceNo(e) { save(e.dataset.k, +e.dataset.v); redraw(); Native.test(500, true); },
  lang(e) { save(e.dataset.k, e.dataset.v); redraw(); if (e.dataset.k === "voice") Native.test(500, true); },
  hour(e) { save(e.dataset.k, (S.prefs[e.dataset.k] + +e.dataset.v + 24) % 24); redraw(); },
  goAccess() { Native.openAccess(); }, goBattery() { go("settings", "battery"); }, openBattery() { Native.openBattery(); }, appInfo() { Native.openAppInfo(); }, goApps() { go("settings", "apps"); },
  showAll() { showAll = true; redraw(); const p = apps.filter(a => !a.icon).map(a => a.pkg); if (p.length) Native.loadIcons(p.join(",")); },
  app(e) { const a = apps.find(x => x.pkg === e.dataset.p); a.on = !a.on; Native.setApp(a.pkg, a.label, a.on); e.setAttribute("aria-checked", a.on); S = J(Native.status()); const n = $(".go [data-a=next]"); if (n) n.disabled = !S.apps.length; },
  check() { const v = $("#msg").value.trim(); if (!v) return $("#msg").focus(); const r = J(Native.check(v));
    $("#res").innerHTML = checked.html = `<div class="result">${r.kind === "payment" ? `<div>${t(r.received ? "received" : "sent")}</div><strong class="${r.received ? "in" : "out"}" style="font-size:36px;line-height:1.2">${money(r.paisa)}</strong>${r.party ? `<div>${t("person")}: ${esc(r.party)}</div>` : ""}${r.txn ? `<div>${t("txn")}: ${esc(r.txn)}</div>` : ""}` : t(r.kind === "ignored" ? "checkIgnored" : "checkUnclear")}</div>`; $("#msg").blur(); },
  email() { if (!Native.email(DEV.email)) { Native.copy(DEV.email); toast(t("emailCopied")); } },
  copyUnread() { Native.copy(J(Native.unread()).map(m => m.label + "\n" + m.body).join("\n\n")); toast(t("copied")); }, clearUnread() { Native.clearUnread(); redraw(); },
  closeBtn: () => closeLayer(),
  next() { step++; if (step === 2) { apps = null; Native.loadApps(); } draw(); }, prev() { step--; if (step === 2) { apps = null; Native.loadApps(); } draw(); },
  finish() { save("ready", true); step = -1; nav = []; apps = null; arrive("home", ""); },
};
function closeLayer() { layer.innerHTML = ""; if (counterOn) { counterOn = false; Native.keepAwake(false); ticking(); } }

document.addEventListener("click", ev => {
  const e = ev.target.closest("[data-a]"); if (!e || e.disabled) return;
  if (e.dataset.id === "sel" && !(sel && sel.size)) return; // nothing ticked must never mean "all"
  const [a, x] = e.dataset.a.split(":");
  if (a === "pref") { save(x, !S.prefs[x]); return x === "quiet" ? redraw() : e.setAttribute("aria-checked", S.prefs[x]); }
  if (a === "sub") { if (x !== "export") return go("settings", x); exp = { ...exp, when: "month", app: "" }; return expSheet(); }
  ACT[a](e, ev);
});
let qT;
function search() { hist.limit = PAGE; const r = $("#rows"); if (r) { seen.clear(); r.innerHTML = histRows(); } }
document.addEventListener("input", ev => {
  const e = ev.target;
  if (e.id === "q") { hist.q = e.value; clearTimeout(qT); qT = setTimeout(search, 150); }
  if (e.id === "msg") checked.text = e.value;
  if (e.dataset.k && e.type === "range") { const v = +e.value; e.style.setProperty("--v", (v - e.min) / (e.max - e.min) * 100 + "%"); $("#o-" + e.dataset.k).textContent = digits(v) + "%"; }
  if (e.id === "min") save("minRupees", +(e.value.replace(/[०-९]/g, d => "०१२३४५६७८९".indexOf(d)).replace(/\D/g, "") || 0));
});
document.addEventListener("change", ev => { const e = ev.target; if (e.type === "range") { save(e.dataset.k, +e.value); ACT.test(); }
  if (e.id === "eA" || e.id === "eB") { const a = $("#eA").value, b = $("#eB").value; if (a || b) { [exp.a, exp.b] = [a || b, b || a].sort(); exp.when = "pick"; } expDatesSheet(); } });

/* ---------- calls from the phone ---------- */
window.onNative = (name, x) => {
  if (name === "apps") {
    apps = x;
    // During setup, wallets we know are chosen already. The user can untick them.
    if (step === 2 && !S.apps.length) for (const a of apps) if (a.known && !a.on) { a.on = true; Native.setApp(a.pkg, a.label, true); }
    S = J(Native.status()); if (sub === "apps" || step === 2) draw();
    return;
  }
  if (name === "icons") { for (const a of apps || []) if (x[a.pkg]) a.icon = x[a.pkg]; document.querySelectorAll(".app").forEach(e => { const u = x[e.dataset.p]; if (u) { const m = new Image(); m.src = u; m.alt = ""; e.querySelector(".noicon").replaceChildren(m); } }); return; }
  if (name === "status") return refresh();
  if (name === "walletIcons") return showWalletIcons(x);
  if (name === "exported") { if (x !== "failed" && $(".expsheet")) closeLayer(); if (x !== "shared") toast(t(x === "saved" ? "expSaved" : "expFailed")); return; }
  if (name === "payment") {
    last = x; const typing = document.activeElement && document.activeElement.matches("input,textarea");
    if (step < 0 && view === "home") redraw(); else counter();
    if (step < 0 && view === "history" && !typing && !layer.innerHTML) { $("#sums").innerHTML = sums(); $("#rows").innerHTML = histRows(); }
    if (step < 0 && !counterOn) showBanner(x);
  }
  if (name === "spoken" && seen.has(x.id)) seen.set(x.id, x);
  if (name === "speaking") setSpeaking(x);
};
window.setInsets = (top, bottom) => { const s = document.documentElement.style; s.setProperty("--top", top + "px"); s.setProperty("--bottom", bottom + "px"); };
window.onBack = () => {
  if (layer.innerHTML) { const s = $(".expsheet"); s && s.dataset.part ? expSheet() : closeLayer(); return true; }
  if (step > 0) { ACT.prev(); return true; }
  if (step === 0) return false;
  return back();
};
/* Clock and "2 min ago". Runs only while something on screen shows the time. */
let timer = 0;
function tick() {
  if (drawnDay !== dayStart()) return redraw(); // midnight: today's totals start again
  const c = $("#clk"), w = $(".who"), n = $(".counter .name");
  if (c) c.textContent = clock(Date.now()); if (w && last) w.innerHTML = whoLine(last); if (n && last) n.innerHTML = whoLine(last);
}
function ticking() {
  const need = !document.hidden && step < 0 && (counterOn || view === "home");
  if (need && !timer) timer = setInterval(tick, 20000); else if (!need && timer) { clearInterval(timer); timer = 0; }
}
document.addEventListener("visibilitychange", () => { if (document.hidden) { keepScroll(); remember(); } ticking(); });

let bannerT = 0;
function showBanner(x) {
  const b = $("#banner"); if (!b) return;
  const dir = t(x.received ? "credited" : "debited");
  const amt = (x.received ? "+ " : "− ") + money(x.paisa);
  const who = [x.party, x.label].filter(Boolean).map(esc).join(", ");
  b.innerHTML = `<div class="banner" data-a="open" data-id="${x.id}">
    <span class="banner-ic${x.received ? "" : " out"}">${ic(x.received ? "down" : "up", 20, 2.8)}</span>
    <span class="banner-mid"><div class="banner-amt">${amt}</div><div class="banner-dir">${dir}</div><div class="banner-who">${who}</div></span>
    <button class="banner-btn" data-a="againId" data-id="${x.id}">${t("hearAgain")}</button></div>`;
  b.classList.add("show");
  clearTimeout(bannerT);
  bannerT = setTimeout(() => b.classList.remove("show"), 6000);
}

resume();
draw();
