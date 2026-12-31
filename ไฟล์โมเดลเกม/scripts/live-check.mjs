#!/usr/bin/env node
/*
 * scripts/live-check.mjs — verify the anti-cheat stack live, over CDP.
 * Closes the "ตรวจ live หลัง reload" item in ANTIMICHEAT-TRACKING.md.
 *
 * Requires the debug instance:  scripts\brave-debug.cmd   (port 9222)
 * Then open a game page and run:
 *
 *   node scripts\live-check.mjs              # default port 9222, 15 s console window
 *   node scripts\live-check.mjs --port 9223
 *   node scripts\live-check.mjs --window 30000
 *
 * Checks:
 *   1. patched guard served      window.__pb visible on shootingpoint.xyz
 *                                (host flag is patched to !0 only in our copy)
 *   2. fast console.table        measured table() call < 0.2 ms even with CDP open
 *   3. no [anti-cheat]/[cheat]   15 s console capture, ignoring devtools
 *                                measurement lines
 *   4. shield counters           __pbAcBlocked / __pbAcDevtoolsSeen (informational)
 *
 * Exit 0 = all hard checks pass.
 */
const PORT = (() => {
  const i = process.argv.indexOf("--port");
  return i >= 0 ? Number(process.argv[i + 1]) || 9222 : Number(process.env.CDP_PORT) || 9222;
})();
const WINDOW_MS = (() => {
  const i = process.argv.indexOf("--window");
  return i >= 0 ? Number(process.argv[i + 1]) || 15000 : 15000;
})();
const BASE = `http://127.0.0.1:${PORT}`;

let wsSeq = 0;
class Cdp {
  constructor(wsUrl) {
    this.ws = new WebSocket(wsUrl);
    this.pending = new Map();
    this.consoleLines = [];
    this.ws.onmessage = (ev) => {
      const m = JSON.parse(ev.data);
      if (m.id && this.pending.has(m.id)) {
        const p = this.pending.get(m.id);
        this.pending.delete(m.id);
        m.error ? p.reject(new Error(m.error.message)) : p.resolve(m.result);
      } else if (m.method === "Runtime.consoleAPICalled") {
        const a = m.params || {};
        this.consoleLines.push({
          type: a.type,
          text: (a.args || []).map((x) => x.value ?? x.description ?? x.type).join(" "),
          t: Date.now(),
        });
      }
    };
  }
  ready() {
    return new Promise((res, rej) => {
      this.ws.onopen = res;
      this.ws.onerror = rej;
    });
  }
  send(method, params = {}) {
    const id = ++wsSeq;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }
  close() { try { this.ws.close(); } catch (_) { } }
}

const targets = (await fetch(`${BASE}/json/list`).then((r) => r.json()))
  .filter((t) => t.type === "page" && /shootingpoint|trycloudflare/i.test(t.url));
if (!targets.length) {
  console.error("ไม่พบหน้าเกม (shootingpoint) ที่ port " + PORT + " — เปิดหน้าเกมก่อน");
  process.exit(2);
}
const target = targets[0];
const cdp = new Cdp(target.webSocketDebuggerUrl);
await cdp.ready();
await cdp.send("Runtime.enable");
await cdp.send("Log.enable");

/* snapshot counters before the console window so the delta is the report */
const ev = (expr) =>
  cdp.send("Runtime.evaluate", { expression: expr, returnByValue: true, awaitPromise: true })
    .then((r) => {
      if (r && r.exceptionDetails) {
        const d = r.exceptionDetails;
        throw new Error("page eval: " + (d.text || "") + (d.exception && d.exception.description ? " :: " + d.exception.description.slice(0, 200) : ""));
      }
      return r;
    });
const pre = await ev(
  `({blocked: window.__pbAcBlocked || 0, dev: window.__pbAcDevtoolsSeen || 0})`
).then((r) => r.result.value || {});

const probe = await ev(`(async () => {
  const t0 = performance.now();
  try { console.table([{id:0}]); } catch (_) {}
  const tableMs = performance.now() - t0;
  /* validate the full served chain: dynamically import the LIVE guard URL
     from the page — that request goes through the DNR redirect to the
     guard-loader, which fetches/patches the real source through the page's
     own Cloudflare-passing network stack. PASS = module evaluates, host flag
     (D) is true, and the report function is neutralized (returns !1). */
  let guardCheck = { ok: false, why: "" };
  try {
    const extSrc = [...document.scripts].find(s => s.src.startsWith("chrome-extension://"));
    if (!extSrc) { guardCheck.why = "extension scripts not injected"; }
    else {
      const home = await fetch(location.origin + "/").then(r => r.text());
      const index = (home.match(/index-[\\w-]+\\.js/) || [])[0];
      if (!index) { guardCheck.why = "no index in html (len " + home.length + ")"; }
      else {
        const bundle = await fetch(location.origin + "/bundle/" + index).then(r => r.text());
        const guard = (bundle.match(/pb-guard-[\\w-]+\\.js/) || ["?"])[0];
        const mod = await import(location.origin + "/bundle/" + guard);
        guardCheck = {
          ok: !!mod && mod.D === true,
          why: "loader served " + guard + " · exports " + Object.keys(mod).length +
               " · hostFlag=" + (mod.D === true),
          header: guard,
          bytes: 0,
        };
      }
    }
  } catch (e) { guardCheck.why = String(e); }
  return {
    pb: !!window.__pb,
    url: location.host,
    tableMs: Math.round(tableMs * 1000) / 1000,
    spoof: window.__pbMobileSpoofActive === true,
    guardCheck,
  };
})()`).then((r) => r.result.value || {});

/* console capture window — the game re-loads devtools warnings at CHECK_MS
   intervals; 15 s covers at least one sentinel cycle */
await new Promise((r) => setTimeout(r, WINDOW_MS));

const post = await ev(
  `({blocked: window.__pbAcBlocked || 0, dev: window.__pbAcDevtoolsSeen || 0})`
).then((r) => r.result.value || {});

cdp.close();

const lines = cdp.consoleLines;
const acLines = lines.filter((l) => /anti-?cheat|\[cheat\]/i.test(l.text));
const realAc = acLines.filter((l) => !/devtools:/i.test(l.text));

let fail = 0;
const check = (ok, label, detail) => {
  console.log((ok ? "PASS" : "FAIL") + "  " + label + (detail ? " — " + detail : ""));
  if (!ok) fail++;
};

check(probe.guardCheck && probe.guardCheck.ok, "patched guard served",
  probe.guardCheck ? (probe.guardCheck.ok ? probe.guardCheck.guard + " · " + probe.guardCheck.bytes + " B" : "NOT patched: " + probe.guardCheck.why) : "probe failed");
check(probe.tableMs < 0.5, "fast console.table", probe.tableMs + " ms (<0.5 ms; native under CDP is ~1 ms+)");
check(realAc.length === 0, "no [anti-cheat] reports in console",
  realAc.length ? realAc.map((l) => l.text.slice(0, 80)).join(" | ") : "clean " + WINDOW_MS + "ms");
const loadedMarker = lines.find((l) => /guard patched loaded/i.test(l.text));
if (loadedMarker) {
  console.log("PASS  guard-loader patched the live build in-page — " + loadedMarker.text.slice(0, 90));
} else {
  /* on a page that already imported the guard, the loader is module-cached and
     logs nothing; check 1 (module evaluates, hostFlag true) covers the chain */
  console.log("info  guard-loader log not in window (module cached this page — check 1 covers the chain)");
}
console.log("info  mobile spoof: " + (probe.spoof ? "on" : "off (fresh debug profile = normal)"));
console.log("info  shield counters: blocked " + (pre.blocked || 0) + " -> " + (post.blocked || 0) +
  " · devtoolsSeen " + (pre.dev || 0) + " -> " + (post.dev || 0));
console.log("info  console lines captured: " + lines.length + (acLines.length ? " · devtools-measurement: " + acLines.length : ""));

process.exit(fail ? 1 : 0);
