/* Fingerprint baseline comparator (DEV_PLAN Phase 4.1).

   Modes
     node PBStealthIOS/scripts/ios-fp-baseline.mjs --extract
         pulls the sampler out of Sources/AcProbe.swift and writes
           build/ac-fp-probe.js               (plain JS, for CDP / Mac Safari console)
           build/ac-fp-probe-bookmarklet.txt  (paste into a Mobile Safari bookmark)
         so the app probe and the browser baseline can never drift apart.

     node .../ios-fp-baseline.mjs --diff ours.json safari.json [--md docs/IOS_FINGERPRINT.md]
         compares two dumps and prints verdicts; exit 1 when a hard rule fails.

     node .../ios-fp-baseline.mjs --selftest
         exercises the verdict engine against synthetic dumps (no device needed).

   Thresholds come from the live guard, not from taste:
     UNKNOWN_GLOBAL_MIN Ex=3, tool-symbol screen jx, native-shape regex kt,
     frame classifier Yt/Rt, incognito block messages, INPUT_SYNTHETIC_MIN Dx=5. */

import fs from "node:fs";
import path from "node:path";

const argv = process.argv.slice(2);
const here = path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, "$1"));
const appRoot = path.resolve(here, "..");

const flag = (n) => argv.includes(n);
const val = (n) => { const i = argv.indexOf(n); return i > 0 ? argv[i + 1] : null; };

/* dispatch lives at the bottom so the consts and helpers are initialised */

function positional() {
  const skip = new Set(["--diff", "--md"]);
  const out = [];
  for (let i = 0; i < argv.length; i++) {
    if (argv[i].startsWith("--")) { if (skip.has(argv[i])) i++; continue; }
    out.push(argv[i]);
  }
  return out;
}

function usage() {
  return [
    "ios-fp-baseline.mjs — WKWebView vs browser fingerprint diff (Phase 4.1)",
    "",
    "  --extract                      generate build/ac-fp-probe.js + bookmarklet from AcProbe.swift",
    "  --diff ours.json ref.json      print verdict table, --md out.md also writes it",
    "  --selftest                     verify the verdict engine",
  ].join("\n");
}

/* ------------------------------ extract ---------------------------------- */
function extract() {
  const swift = path.join(appRoot, "Sources", "AcProbe.swift");
  if (!fs.existsSync(swift)) { console.error("missing " + swift); return 2; }
  const src = fs.readFileSync(swift, "utf8");
  const open = src.indexOf("static let samplerSource = #\"\"\"");
  if (open < 0) { console.error("samplerSource literal not found in AcProbe.swift"); return 2; }
  const start = src.indexOf("\n", open) + 1;
  const end = src.indexOf("\"\"\"#", start);
  if (end < 0) { console.error("unterminated sampler literal"); return 2; }
  const sampler = src.slice(start, end).trim();
  if (!sampler.startsWith("(function (tag)")) { console.error("unexpected sampler head: " + sampler.slice(0, 40)); return 2; }

  const buildDir = path.join(appRoot, "build");
  fs.mkdirSync(buildDir, { recursive: true });

  const plain = "/* generated from Sources/AcProbe.swift by scripts/ios-fp-baseline.mjs --extract — do not edit */\n"
    + sampler + "\n";
  fs.writeFileSync(path.join(buildDir, "ac-fp-probe.js"), plain, "utf8");

  /* Bookmarklet for Mobile Safari: runs the sampler, shows an editable textarea so the
     JSON can be selected, copied and AirDropped to the PC. */
  const overlay = [
    "(function(){",
    "  var p = (" + sampler + ")(\"safari-bookmark\");",
    "  p.then(function (json) {",
    "    var old = document.getElementById(\"pb-ac-probe-box\");",
    "    if (old) old.remove();",
    "    var box = document.createElement(\"div\");",
    "    box.id = \"pb-ac-probe-box\";",
    "    box.style.cssText = \"position:fixed;inset:6vh 4vw;z-index:2147483647;background:#0b0d12;color:#dfe6f2;border:1px solid #334;border-radius:10px;padding:10px;display:flex;flex-direction:column;gap:8px;font:12px/1.4 ui-monospace,Menlo,monospace\";",
    "    var bar = document.createElement(\"div\");",
    "    bar.style.cssText = \"display:flex;gap:8px\";",
    "    var cp = document.createElement(\"button\"); cp.textContent = \"Copy JSON\";",
    "    cp.style.cssText = \"padding:8px 14px;border-radius:8px;border:0;background:#2f6fed;color:#fff;font:13px system-ui\";",
    "    cp.onclick = function () { try { navigator.clipboard.writeText(json); cp.textContent = \"Copied\"; } catch (e) { ta.select(); } };",
    "    var cl = document.createElement(\"button\"); cl.textContent = \"Close\";",
    "    cl.style.cssText = cp.style.cssText.replace(\"#2f6fed\", \"#444\");",
    "    cl.onclick = function () { box.remove(); };",
    "    var ta = document.createElement(\"textarea\");",
    "    ta.style.cssText = \"flex:1;background:#05070b;color:#cdd6e6;border:1px solid #333;border-radius:8px;padding:8px;white-space:pre\";",
    "    ta.value = json;",
    "    bar.appendChild(cp); bar.appendChild(cl); box.appendChild(bar); box.appendChild(ta);",
    "    document.documentElement.appendChild(box);",
    "  });",
    "})()",
  ].join("\n");
  const bookmark = "javascript:" + encodeURIComponent(overlay).replace(/%20/g, " ");
  fs.writeFileSync(path.join(buildDir, "ac-fp-probe-bookmarklet.txt"), bookmark + "\n", "utf8");

  console.log("wrote " + path.join(buildDir, "ac-fp-probe.js") + " (" + plain.length + " B)");
  console.log("wrote " + path.join(buildDir, "ac-fp-probe-bookmarklet.txt") + " (" + bookmark.length + " B)");
  console.log("Mobile Safari: Settings > Apps > Safari > Advanced > JavaScript on, then add the");
  console.log("bookmarklet as a bookmark, open https://shootingpoint.xyz/, tap it, Copy JSON.");
  return 0;
}

/* -------------------------------- diff ----------------------------------- */
function load(f) {
  const raw = fs.readFileSync(f, "utf8");
  try { return JSON.parse(raw); } catch (e) {
    /* The Safari path sometimes hands back a quoted JSON string. */
    try { const v = JSON.parse(raw); if (typeof v === "string") return JSON.parse(v); } catch (e2) { }
    console.error("cannot parse " + f + ": " + e.message);
    process.exit(2);
  }
}

const GAME_OWNED = new Set(["__pb", "__pbR", "__pbMem", "__pbStop", "__pbGpu", "__pbFx",
  "__pbPerf", "__pbTexWarm", "__pbRestart", "__pbMatchFrame", "__pbMatchHost",
  "__pbIosIn", "__pbPortLive", "__pbNativePort", "__pbMemSnap", "__pbAstcAb"]);
const TOOL_SYMBOL = /^(?:sffx\.|pb\.pmap\.|pb\.ui\.|sf\.p$)/;

function diffFiles(oursFile, refFile, mdOut) {
  const ours = load(oursFile), ref = load(refFile);
  const rows = [];
  let fails = 0, warns = 0;

  const add = (level, name, detail, note) => {
    if (level === "FAIL") fails++; else if (level === "WARN") warns++;
    rows.push({ level, name, detail, note });
  };

  /* 1. window own names — guard reports when >= UNKNOWN_GLOBAL_MIN (Ex=3) */
  const aN = new Set(ours.ownNames || []), bN = new Set(ref.ownNames || []);
  const extraNames = [...aN].filter((x) => !bN.has(x));
  const missingNames = [...bN].filter((x) => !aN.has(x));
  const cheatish = extraNames.filter((x) => !GAME_OWNED.has(x));
  if (extraNames.length >= 3) add("FAIL", "window own names", extraNames.length + " extra", "UNKNOWN_GLOBAL_MIN=3 → reportable: " + short(extraNames));
  else if (extraNames.length) add("WARN", "window own names", extraNames.length + " extra", short(extraNames));
  else add("OK", "window own names", "identical", missingNames.length ? ref.length && (missingNames.length + " only in reference") : "");
  if (cheatish.length) add("WARN", "non-game names leaked", cheatish.length + "", short(cheatish));

  /* 2. symbols — jx screen reads descriptions */
  const aS = new Set(ours.ownSymbols || []), bS = new Set(ref.ownSymbols || []);
  const extraSym = [...aS].filter((x) => !bS.has(x));
  const badSym = extraSym.filter((x) => TOOL_SYMBOL.test(x));
  if (badSym.length) add("FAIL", "window symbols", badSym.length + " match jx", short(badSym));
  else if (extraSym.length) add("WARN", "window symbols", extraSym.length + " extra", short(extraSym));
  else add("OK", "window symbols", "identical", "");

  /* 3. our own markers enumerable → visible to Object.keys */
  const enumMarkers = Object.keys(ours.markers || {}).filter((k) => ours.markers[k].enumerable);
  if (enumMarkers.length) add("FAIL", "marker enumerability", enumMarkers.length + " enumerable", short(enumMarkers));
  else add("OK", "marker enumerability", "none enumerable", "");
  const refMarkers = new Set(Object.keys(ref.markers || {}));
  const ourOnly = Object.keys(ours.markers || {}).filter((k) => !refMarkers.has(k));
  if (ourOnly.length) add("INFO", "markers only in app", ourOnly.length + "", short(ourOnly));

  /* 4. DOM nodes */
  const scDelta = (ours.scripts || []).length - (ref.scripts || []).length;
  const inlineDelta = count(ours.scripts, (s) => !s.src && s.inline > 0) - count(ref.scripts, (s) => !s.src && s.inline > 0);
  const imp = (ours.importmapNodes || 0) - (ref.importmapNodes || 0);
  if (imp > 0) add("FAIL", "importmap nodes", "+" + imp + " left in DOM", "the patched-guard channel must self-remove (Phase 5.1)");
  else if (scDelta > 0 || inlineDelta > 0) add("FAIL", "extra script nodes", "+" + scDelta + " scripts / +" + inlineDelta + " inline", short(diffLists(scriptNames(ours), scriptNames(ref))));
  else add("OK", "script nodes", "no surplus", "");

  /* 5. resource timing traces */
  const aOdd = (ours.oddResources || []).map((x) => x.name), bOdd = (ref.oddResources || []).map((x) => x.name);
  const blobOurs = aOdd.filter((x) => /^blob:/i.test(x)), blobRef = bOdd.filter((x) => /^blob:/i.test(x));
  if (blobOurs.length > blobRef.length) add("FAIL", "blob: resource entries", blobOurs.length + " vs " + blobRef.length, "blob module of the patched guard is visible in resource timing");
  else if (aOdd.length - bOdd.length > 0) add("WARN", "odd resource entries", "+" + (aOdd.length - bOdd.length), short(diffLists(aOdd, bOdd)));
  else add("OK", "resource timing", "clean", "");

  /* 6. stack classification (the decisive one) */
  for (const k of ["timeout", "raf", "listener"]) {
    const o = (ours.stacks || {})[k] || {}, rf = (ref.stacks || {})[k] || {};
    const of = (o.foreign || []).length, rfx = (rf.foreign || []).length;
    if (of > rfx) add("FAIL", "stack[" + k + "]", of + " foreign frames vs " + rfx + " in reference", "guard Yt/Rt would treat these as foreign code: " + short(o.foreign));
    else add("OK", "stack[" + k + "]", of + " foreign frames", "");
  }

  /* 7. native shapes */
  const aNat = new Map((ours.natives || []).map((x) => [x.name, x]));
  const bNat = new Map((ref.natives || []).map((x) => [x.name, x]));
  const brokenNatives = [...aNat].filter(([k, v]) => bNat.has(k) && bNat.get(k).native && !v.native).map(([k]) => k);
  const missingNatives = [...bNat].filter(([k, v]) => aNat.has(k) && v.native && !aNat.get(k)).map(([k]) => k);
  if (brokenNatives.length) add("FAIL", "native shape", brokenNatives.length + " patched", short(brokenNatives) + " → patchedNatives/gl-hook finding");
  else add("OK", "native shape", "all watched natives intact", short(missingNatives));

  /* 8. private-mode / storage surface */
  const qa = (ours.storageEstimate || {}).quota, qb = (ref.storageEstimate || {}).quota;
  if (ours.storageEstimate && ours.storageEstimate.error) add("WARN", "storage.estimate", "threw: " + ours.storageEstimate.error, "guard reads this for its incognito check");
  else if (!qa) add("FAIL", "storage.estimate quota", "quota 0 in app" + (qb ? ", " + fmt(qb) + " in reference" : ""), "false-positive → game shows the incognito block page (TH/ID/EN strings in the guard)");
  else if (qb && qa < qb * 0.1) add("WARN", "storage.estimate quota", fmt(qa) + " vs " + fmt(qb), "much smaller than the reference");
  else add("OK", "storage.estimate", "quota " + fmt(qa), "");
  if ((ours.storageFlags || {}).localWritable === false && (ref.storageFlags || {}).localWritable === true) add("FAIL", "localStorage writable", "false in app", "the guard's storageWritable signal");

  /* 9. media queries */
  const mq = Object.keys({ ...(ours.media || {}), ...(ref.media || {}) }).filter((q) => (ours.media || {})[q] !== (ref.media || {})[q]);
  if (mq.length) add("FAIL", "matchMedia", mq.length + " differ", mq.map((q) => q + ": " + (ours.media || {})[q] + " vs " + (ref.media || {})[q]).join(" | ") + " → device-classification coherence");
  else add("OK", "matchMedia", "identical", "");

  /* 10. UA coherence */
  const uaA = String((ours.nav || {}).ua || ""), uaB = String((ref.nav || {}).ua || "");
  const stripApp = (x) => x.replace(/\s?PBMBApp\/[^\s;)]*/g, "");
  if (!uaA) add("WARN", "user agent", "missing", "");
  else if (uaA === uaB) add("OK", "user agent", "identical to reference", "");
  else if (stripApp(uaA) === stripApp(uaB)) add("INFO", "user agent", "differs only by PBMBApp token", uaA.length > uaB.length ? "claims the official app shell" : "");
  else add("FAIL", "user agent", "mismatch", "app: " + uaA.slice(0, 90) + " | ref: " + uaB.slice(0, 90) + " → 9096.ua vs the real Safari string");

  /* 11. webkit.messageHandlers keys */
  const hA = (ours.webkit || {}).handlerKeys || [], hB = (ref.webkit || {}).handlerKeys || [];
  const hExtra = hA.filter((x) => !hB.includes(x));
  if (hExtra.length) add("WARN", "messageHandlers keys", short(hExtra), "enumerable host-app tell (pb / pbPointer)");
  else add("OK", "messageHandlers keys", "no extra keys", "");

  /* 12. game input bridge availability */
  const g = ours.game || {};
  if (!g.iosIn) add("WARN", "__pbIosIn bridge", "not installed", "native input path unavailable → FAB falls back to synthetic DOM events (AC-3)");
  else add("OK", "__pbIosIn bridge", "installed (" + (g.pointerHandler ? "pbPointer" : "port") + ")", "");
  if (!g.matchFrame) add("INFO", "__pbMatchFrame", "absent", "lobby page? re-run inside a match for the realm check");

  /* 13. devtools timing probe */
  const ct = ours.consoleTiming || {};
  if (typeof ct.tableMs === "number" && ct.tableMs > 5) add("WARN", "console.table timing", ct.tableMs + " ms", "devtools timing probe compares table vs log");
  else add("OK", "console.table timing", (ct.tableMs ?? "?") + " / log " + (ct.logMs ?? "?") + " ms", "");

  /* 14. device-describing values (feeds 9003/9096) */
  const gl = ours.gl || {}, glr = ref.gl || {};
  if (gl.renderer && glr.renderer && gl.renderer !== glr.renderer) add("INFO", "WebGL renderer", gl.renderer.slice(0, 60) + " vs " + glr.renderer.slice(0, 60), "must stay truthful: spoofing a foreign GPU is a coherence break");
  const scrD = ["dpr", "w", "h", "cd"].filter((k) => (ours.screen || {})[k] !== (ref.screen || {})[k]);
  if (scrD.length) add("INFO", "screen", scrD.map((k) => k + " " + (ours.screen || {})[k] + "→" + (ref.screen || {})[k]).join(", "), "");

  /* ------------------------------- render -------------------------------- */
  const lines = [];
  lines.push("# iOS fingerprint baseline — app vs reference");
  lines.push("");
  lines.push("- ours: `" + oursFile + "` (tag " + (ours.tag || "?") + ", " + (ours.at || "?") + ")");
  lines.push("- ref: `" + refFile + "` (tag " + (ref.tag || "?") + ", " + (ref.at || "?") + ")");
  lines.push("- pages: `" + (ours.href || "?") + "` / `" + (ref.href || "?") + "`");
  lines.push("");
  lines.push("| verdict | check | result | detail |");
  lines.push("|---|---|---|---|");
  for (const r of rows) lines.push(`| ${icon(r.level)} ${r.level} | ${r.name} | ${r.detail} | ${r.note} |`);
  lines.push("");
  lines.push(`summary: ${fails} FAIL, ${warns} WARN, ${rows.filter((r) => r.level === "OK").length} OK`);
  lines.push("");
  lines.push("## Raw numbers");
  lines.push("");
  lines.push("```json");
  lines.push(JSON.stringify({
    ownNames: { app: (ours.ownNames || []).length, ref: (ref.ownNames || []).length, extra: extraNames },
    symbols: { app: (ours.ownSymbols || []).length, ref: (ref.ownSymbols || []).length, extra: extraSym },
    scripts: { app: (ours.scripts || []).length, ref: (ref.scripts || []).length },
    canvases: { app: (ours.canvases || []).length, ref: (ref.canvases || []).length },
    iframes: { app: (ours.iframes || []).length, ref: (ref.iframes || []).length },
    resources: { app: ours.resourceTotal, ref: ref.resourceTotal },
    storageEstimate: { app: ours.storageEstimate, ref: ref.storageEstimate },
    media: { app: ours.media, ref: ref.media },
    nav: { app: strip(ours.nav), ref: strip(ref.nav) },
    webkit: { app: ours.webkit, ref: ref.webkit },
    game: { app: ours.game, ref: ref.game },
    stacks: ours.stacks,
  }, null, 2));
  lines.push("```");
  const md = lines.join("\n");
  console.log(md);
  if (mdOut) { fs.mkdirSync(path.dirname(path.resolve(mdOut)), { recursive: true }); fs.writeFileSync(mdOut, md + "\n", "utf8"); console.log("\nwrote " + mdOut); }
  return fails ? 1 : 0;
}

function icon(l) { return l === "FAIL" ? "x" : l === "WARN" ? "!" : l === "INFO" ? "i" : "ok"; }
function count(arr, fn) { return (arr || []).filter(fn).length; }
function scriptNames(o) { return (o.scripts || []).map((s) => (s.src || ("inline:" + (s.inline || 0))) + (s.type ? "#" + s.type : "")); }
function diffLists(a, b) { const B = new Set(b); return (a || []).filter((x) => !B.has(x)); }
function short(arr, n = 8) { const a = arr || []; return a.slice(0, n).join(", ") + (a.length > n ? " +" + (a.length - n) : ""); }
function fmt(v) { return v ? (Math.round((v / 1048576) * 100) / 100) + " MiB" : String(v); }
function strip(o) { const { ua, platform, maxTouchPoints, hardwareConcurrency, deviceMemory, ...r } = o || {}; return { ua: (ua || "").slice(0, 70), platform, maxTouchPoints, hardwareConcurrency, deviceMemory, ...r }; }

/* ------------------------------ selftest --------------------------------- */
function selftest() {
  const base = {
    tag: "ref", ownNames: ["location", "navigator", "document", "webkit"], ownSymbols: [],
    markers: { __pb: { present: true, enumerable: false } }, scripts: [{ src: "/bundle/index-aaa.js", type: "module" }],
    importmapNodes: 0, modulepreload: 3, oddResources: [], resourceTotal: 40,
    stacks: { timeout: { foreign: [], trusted: 2 }, raf: { foreign: [], trusted: 2 }, listener: { foreign: [], trusted: 1 } },
    natives: [{ name: "window.requestAnimationFrame", native: true }, { name: "Function.prototype.toString", native: true }],
    storageEstimate: { usage: 1000, quota: 1073741824, ratio: 0.000001 },
    storageFlags: { localWritable: true, sessionWritable: true, gameBid_local: { len: 12, head: "ab12" } },
    media: { "(pointer: fine)": false, "(pointer: coarse)": true, "(hover: none)": true },
    nav: { ua: "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1", platform: "iPhone", maxTouchPoints: 5 },
    webkit: { exists: true, keys: ["messageHandlers", "zk"], handlerKeys: [] },
    game: { matchFrame: true, iosIn: true, pointerHandler: true }, consoleTiming: { tableMs: 0.2, logMs: 0.1 },
    gl: { renderer: "Apple GPU" }, screen: { dpr: 3, w: 393, h: 852, cd: 24 },
  };
  const clean = JSON.parse(JSON.stringify(base));
  const ours = JSON.parse(JSON.stringify(base));
  ours.tag = "app";
  ours.ownNames = ours.ownNames.concat(["__pbGeckoBridge", "__pbPoll", "__pbFabFwd", "geckoBoot"]);
  ours.ownSymbols = ["pb.ac"];
  ours.markers.__pbGeckoBridge = { present: true, enumerable: true };
  ours.importmapNodes = 1;
  ours.scripts.push({ inline: 421, type: "importmap" });
  ours.oddResources.push({ name: "blob:https://shootingpoint.xyz/8a1c…" });
  ours.stacks.timeout.foreign = ["blob:https://shootingpoint.xyz/8a1c:1:9"];
  ours.natives = ours.natives.map((n) => (n.name === "window.requestAnimationFrame" ? { name: n.name, native: false, head: "function () { [native code] } " } : n));
  ours.storageEstimate = { usage: 0, quota: 0 };
  ours.media["(pointer: fine)"] = true;
  ours.nav.ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148";
  ours.webkit.handlerKeys = ["pb", "pbPointer"];
  ours.game.iosIn = false;

  const tmp = fs.mkdtempSync(path.join(appRoot, "build", "ac-fp-"));
  const fRef = path.join(tmp, "ref.json"), fOurs = path.join(tmp, "ours.json");
  fs.writeFileSync(fRef, JSON.stringify(clean));
  fs.writeFileSync(fOurs, JSON.stringify(ours));

  const cap = [];
  const orig = console.log;
  console.log = (...a) => cap.push(a.join(" "));
  const code = diffFiles(fOurs, fRef, null);
  console.log = orig;
  const report = cap.join("\n");

  const expectFail = ["window own names", "marker enumerability", "importmap nodes", "blob: resource entries", "stack[timeout]", "storage.estimate quota", "matchMedia", "user agent", "native shape"];
  let bad = 0;
  for (const name of expectFail) {
    if (!report.includes("| x FAIL | " + name + " |")) { console.log("rule did not fire: " + name); bad++; }
  }
  let okRef = 0;
  console.log = (...a) => cap.push(a.join(" "));
  okRef = diffFiles(fRef, fRef, null);
  console.log = orig;
  const detected = (report.match(/\| x FAIL \|/g) || []).length;
  console.log("dirty pair: " + detected + " of " + expectFail.length + " hard rules fired, exit " + code + " (expect 1)");
  console.log("identical pair exit " + okRef + " (expect 0)");
  if (code !== 1 || okRef !== 0) bad++;
  fs.rmSync(tmp, { recursive: true, force: true });
  console.log(bad ? "SELFTEST FAILED (" + bad + ")" : "SELFTEST PASSED — all " + expectFail.length + " rules fire, clean pair exits 0");
  return bad ? 1 : 0;
}

if (flag("--extract")) process.exit(extract());
if (flag("--selftest")) process.exit(selftest());
if (flag("--diff")) {
  // (kept simple: positional args) const files((x) => !x.startsWith("--") && x !== val("--diff") && x !== val("--md"));
  const files = positional();
  if (files.length < 2) { console.error("usage: --diff <ours.json> <reference.json> [--md out.md]"); process.exit(2); }
  process.exit(diffFiles(files[0], files[1], val("--md")));
}
console.log(usage());
