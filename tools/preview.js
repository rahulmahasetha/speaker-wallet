// Stands in for the phone so the interface can be tried in a browser. Never shipped in the app.
(() => {
  const now = Date.now(), M = 60000, H = 60 * M;
  const start = new Date().setHours(0, 0, 0, 0);
  const T = (id, label, brand, received, rupees, party, at, txn = "") => ({ id, label, brand, received, paisa: Math.round(rupees * 100), party, txn, at, spoken: true, delay: 300 + id * 37 % 400 });
  const at = m => Math.max(start + 1000, now - m * M);
  let tx = [T(9, "eSewa", "esewa", true, 1250, "Sita Sharma", at(2), "0AB12CD"), T(8, "Khalti", "khalti", true, 85, "Bikash Tamang", at(19)), T(7, "eSewa", "esewa", false, 3400, "Himal Traders", at(48), "0AB11XK"),
    T(6, "IME Pay", "imepay", true, 540, "", at(75)), T(5, "eSewa", "esewa", true, 25, "Asha Rai", at(96)), T(4, "eSewa", "esewa", true, 12500, "Ram Thapa", start - 5 * H), T(3, "Khalti", "khalti", true, 160.5, "••4567", start - 7 * H), T(2, "eSewa", "esewa", false, 900, "Maya Gurung", start - 30 * H)];
  const q = new URLSearchParams(location.search);
  const prefs = { ready: !q.has("setup") && !window.FIRST_RUN, ui: q.get("ui") || "ne", voice: q.get("ui") || "ne", neVoice: 1, enVoice: 1, on: true, sayReceived: true, saySent: true, sayWallet: true, hideAmount: false, bell: true, volume: 100, speed: 100, minRupees: 0, quiet: false, quietFrom: 21, quietTo: 6};
  if (q.has("old")) tx.push(...[61, 75, 90].map(d => T(100 + d, "eSewa", "esewa", true, d * 10, "Asha Rai", now - d * 24 * H)));
  let asked = false; const olds = () => tx.filter(x => x.at < start - 60 * 24 * H).map(x => x.at);
  if (q.has("empty")) tx = [];
  let chosen = prefs.ready ? [{ pkg: "com.f1soft.esewa", label: "eSewa", brand: "esewa" }, { pkg: "com.khalti", label: "Khalti", brand: "khalti" }] : [];
  let allowed = prefs.ready && !q.has("denied"), battery = prefs.ready && !q.has("battery"), unread = [{ label: "eSewa", body: "Fund update\nRs. 500 Sita Sharma, remarks: rice", at: now - 3 * H }];
  const later = (n, x) => setTimeout(() => window.onNative(n, x), 60);

  // Same clips and same order as the app.
  let ctx, packs = {}, end = 0;
  async function pack(l) { if (packs[l]) return packs[l]; const b = window.PACKS[l] ? Uint8Array.from(atob(window.PACKS[l]), c => c.charCodeAt(0)).buffer : await fetch(l + ".pack").then(r => { if (!r.ok) throw r; return r.arrayBuffer(); }), n = new DataView(b).getUint32(0), h = JSON.parse(new TextDecoder().decode(new Uint8Array(b, 4, n))); return packs[l] = { rate: h.rate, clips: h.clips, d: new Uint8Array(b, 4 + n) }; }
  function num(n, l) { if (!n) return ["n0"]; const o = []; for (const [v, a, b] of [[Math.floor(n / 1e7), "c", "crore"], [Math.floor(n / 1e5) % 100, "l", "lakh"], [Math.floor(n / 1e3) % 100, "h", "thousand"], [Math.floor(n / 100) % 10, "s", "hundred"]]) if (v) l === "en" ? o.push("n" + v, b) : o.push(a + v); if (n % 100) o.push("n" + n % 100); return o; }
  let talking = false, stopT;
  const talk = ms => { if (!talking) { talking = true; window.onNative("speaking", true); } clearTimeout(stopT); stopT = setTimeout(() => { talking = false; window.onNative("speaking", false); }, ms); };
  async function say(received, paisa, brand) {
    if (!window.PACKS) return talk(1500);
    const l = prefs.voice, verb = received ? "recv" : "sent", r = Math.floor(paisa / 100), p = paisa % 100;
    let ids = [...(r || !p ? [...num(r, l), "rs"] : []), ...(p ? ["n" + p, "paisa"] : [])];
    const w = prefs.sayWallet && brand ? [(received ? "in_" : "out_") + brand] : [];
    ids = prefs.hideAmount ? ["priv_" + verb] : l === "en" ? [verb, ...ids, ...w] : [...ids, ...w, verb];
    ctx = ctx || new AudioContext(); ctx.resume(); const no = prefs[l + "Voice"], k = await pack(no > 1 ? l + no : l).catch(() => pack(l)); let at = Math.max(ctx.currentTime + .03, end);
    const g = ctx.createGain(); g.gain.value = prefs.volume / 100; g.connect(ctx.destination);
    if (prefs.bell) (received ? [880, 1318.5] : [987.8, 659.3]).forEach((f, i) => { const o = ctx.createOscillator(), e = ctx.createGain(); o.frequency.value = f; const s = at + i * .095; e.gain.setValueAtTime(.4, s); e.gain.exponentialRampToValueAtTime(.001, s + .2); o.connect(e).connect(g); o.start(s); o.stop(s + .2); });
    if (prefs.bell) at += .23;
    for (const id of ids) { const c = k.clips[id]; if (!c) continue; const b = ctx.createBuffer(1, c[1], k.rate), f = b.getChannelData(0); for (let i = 0; i < c[1]; i++) { const y = k.d[c[0] + i] / 127.5 - 1; f[i] = Math.sign(y) * (256 ** Math.abs(y) - 1) / 255; }
      const s = ctx.createBufferSource(); s.buffer = b; s.playbackRate.value = prefs.speed / 100; s.connect(g); s.start(at); at += c[1] / k.rate / s.playbackRate.value + .035; }
    end = at; talk((end - ctx.currentTime) * 1000);
  }
  const filt = (from, dir, s) => tx.filter(x => !x.gone && x.at >= from && (dir === "all" || x.received === (dir === "in")) && (!s.trim() || (x.party + x.txn + x.label).toLowerCase().includes(s.trim().toLowerCase()) || String(Math.floor(x.paisa / 100)) === s.trim().replace(/,/g, "")));
  const has = (s, x) => !s || s.split(",").includes(String(x.id));
  window.Native = {
    status: () => JSON.stringify({ prefs, allowed, speaking: talking, sdk: +(q.get("sdk") || 35), xiaomi: q.has("xiaomi"), samsung: q.has("samsung"), version: "1.6", connected: allowed, battery, quietNow: false, apps: chosen }),
    set(j) { const { k, v } = JSON.parse(j); prefs[k] = v; }, list: (f, e, d, s, n, k, w) => JSON.stringify(filt(f, d, s).filter(x => (!e || x.at < e) && (!w || x.label === w)).slice(k, k + n)),
    wallets: () => JSON.stringify([...new Set(tx.filter(x => !x.gone).map(x => x.label))].sort()),
    walletTotals: (w, f, e) => { const z = d => filt(f, d, "").filter(x => (!e || x.at < e) && (!w || x.label === w)).reduce((n, x) => n + x.paisa, 0), a = filt(f, "all", "").filter(x => (!e || x.at < e) && (!w || x.label === w)).map(x => x.at); return JSON.stringify({ in: z("in"), out: z("out"), n: a.length, first: a.length ? Math.min(...a) : 0 }); },
    oldPayments: () => { const a = olds(); return JSON.stringify(a.length ? { n: a.length, first: Math.min(...a), last: Math.max(...a), live: tx.filter(x => !x.gone && x.at < start - 60 * 24 * H).length, ask: !asked } : null); }, oldKeep() { asked = true; }, oldErase(b) { tx = tx.filter(x => x.at >= Math.min(b, start - 60 * 24 * H)); asked = true; }, loadWalletIcons() {}, export(j, s) { later("exported", s ? "shared" : "saved"); }, screen: () => window.savedScreen || "", saveScreen(j) { window.savedScreen = j; },
    totals: f => { const a = filt(f, "in", ""), b = filt(f, "out", ""), z = l => l.reduce((n, x) => n + x.paisa, 0); return JSON.stringify({ in: z(a), inCount: a.length, out: z(b), outCount: b.length }); },
    remove(s) { tx.forEach(x => { if (!x.gone && has(s, x)) x.gone = Date.now(); }); }, restore(s) { tx.forEach(x => { if (has(s, x)) x.gone = 0; }); },
    erase(s) { tx = tx.filter(x => !x.gone || !has(s, x) || x.at >= start - 60 * 24 * H); }, deletedCount: () => tx.filter(x => x.gone).length, deleted: () => JSON.stringify(tx.filter(x => x.gone).sort((a, b) => b.gone - a.gone)), unread: () => JSON.stringify(unread), clearUnread() { unread = []; },
    repeat(id) { const x = tx.find(y => y.id === id); say(x.received, x.paisa, x.brand); }, test(r, i) { say(i, r * 100, "esewa"); },
    check: s => { const m = s.match(/(?:rs|npr|रु)\.?\s*([\d,]+(?:\.\d+)?)/i); return JSON.stringify(m && /receiv|credit|प्राप्त/i.test(s) ? { kind: "payment", received: true, paisa: Math.round(+m[1].replace(/,/g, "") * 100), party: (s.match(/from ([A-Z]\w+(?: [A-Z]\w+)?)/) || [])[1] || "", txn: "" } : { kind: "ignored" }); },
    loadApps() { const a = [["com.f1soft.esewa", "eSewa", 1, 1], ["com.khalti", "Khalti", 1, 1], ["com.swifttechnology.imepay", "IME Pay", 1, 1], ["x.bank", "My Bank Smart", 0, 1], ["x.cal", "Calculator", 0, 0], ["x.cam", "Camera", 0, 0], ["x.maps", "Maps", 0, 0]];
      later("apps", a.map(([pkg, label, known, suggested]) => ({ pkg, label, known: !!known, suggested: !!suggested, on: chosen.some(c => c.pkg === pkg), icon: "" }))); },
    setApp(pkg, label, on) { chosen = chosen.filter(c => c.pkg !== pkg); if (on) chosen.push({ pkg, label, brand: "" }); },
    loadIcons() {}, openAccess() { allowed = true; later("status", null); }, openBattery() { battery = true; later("status", null); }, openAppInfo() {}, email: a => { window.open("mailto:" + a); return true; }, copy() {}, keepAwake() {},
  };
  window.fakePayment = (received, rupees, party, label, brand) => {
    if (step >= 0) { allowed = battery = true; if (!chosen.length) chosen = [{ pkg: "com.f1soft.esewa", label: "eSewa", brand: "esewa" }]; ACT.finish(); window.onNative("status", null); }
    const x = T(Date.now() % 1e9, label, brand, received, rupees, party, Date.now()); tx.unshift(x);
    window.onNative("payment", x); if (prefs.on && (received ? prefs.sayReceived : prefs.saySent)) { say(received, x.paisa, brand); window.onNative("spoken", x); }
  };
})();
