// Self-check for the iOS vsync-aligned poll scheduler (PBStealthIOS/scripts/gecko-prelude.js).
// Drives the real source text with a virtual clock, no device needed.
// Run: node PBStealthIOS/scripts/test-poll-scheduler.mjs
import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import vm from "node:vm";
import { applyIosPollPatch } from "./ios-poll-patch.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const src = readFileSync(resolve(here, "gecko-prelude.js"), "utf8");
const start = src.indexOf("var __pbNow =");
const end = src.indexOf("function postNative(payload)");
if (start < 0 || end <= start) throw new Error("scheduler block not found in gecko-prelude.js");
const code = src.slice(start, end);

// --- virtual clock -------------------------------------------------------
function makeCtx(periodMs) {
  let now = 0;
  let seq = 0;
  const rafQ = [];
  const tQ = [];
  const win = {};
  win.performance = { now: () => now };
  win.requestAnimationFrame = (fn) => { rafQ.push({ at: ++seq, fn }); return seq; };
  win.cancelAnimationFrame = (id) => { for (let i = 0; i < rafQ.length; i++) if (rafQ[i].at === id) { rafQ.splice(i, 1); return; } };
  win.setTimeout = (fn, ms) => { tQ.push({ at: now + (ms || 0), seq: ++seq, fn }); return seq; };
  win.clearTimeout = (id) => { for (let i = 0; i < tQ.length; i++) if (tQ[i].seq === id) { tQ.splice(i, 1); return; } };
  win.Date = Date;
  win.Math = Math;
  // One vsync tick: every queued rAF fires with the current timestamp.
  const vsync = () => {
    now += periodMs;
    const due = rafQ.splice(0, rafQ.length);
    for (const r of due) r.fn(now);
    timeouts();
  };
  const timeouts = () => {
    for (;;) {
      let best = -1;
      for (let i = 0; i < tQ.length; i++) if (tQ[i].at <= now && (best < 0 || tQ[i].at < tQ[best].at)) best = i;
      if (best < 0) return;
      const t = tQ.splice(best, 1)[0];
      t.fn();
    }
  };
  const ctx = vm.createContext({ window: win, requestAnimationFrame: win.requestAnimationFrame,
    cancelAnimationFrame: win.cancelAnimationFrame, setTimeout: win.setTimeout,
    clearTimeout: win.clearTimeout, Date, Math, performance: win.performance });
  vm.runInContext(code, ctx);
  return { ctx, win, vsync, now: () => now };
}

const results = [];
function check(name, cond, detail) { results.push({ name, ok: !!cond, detail }); }

// --- 1) cadence is a whole multiple of the vsync period, and >= target ---
// The scheduler is single-shot by design (background.js re-arms it in pollOnce's finally),
// so the harness re-arms it after every fire, exactly like the real loop does.
function runLoop(periodMs, target, count) {
  const env = makeCtx(periodMs);
  const hits = [];
  const arm = () => env.win.__pbPoll.schedule(() => { hits.push(env.now()); if (hits.length < count) arm(); }, target);
  arm();
  for (let i = 0; i < 4000 && hits.length < count; i++) env.vsync();
  return hits;
}

for (const period of [8.34, 11.11, 16.67]) {
  const hits = runLoop(period, 11, 14);
  const gaps = hits.slice(1).map((t, i) => t - hits[i]);
  const k = gaps.map((g) => g / period);
  const allInt = k.every((x) => Math.abs(x - Math.round(x)) < 0.06);
  const uniform = new Set(k.map((x) => Math.round(x))).size === 1;
  const atLeastTarget = gaps.every((g) => g >= 11 - period * 0.6);
  check(`period ${period}ms: vsync multiples`, allInt, `vsync counts ${k.map((x) => x.toFixed(2)).join(",")}`);
  check(`period ${period}ms: uniform spacing (no 1-1-2 judder)`, uniform, `vsync counts ${k.map((x) => x.toFixed(2)).join(",")}`);
  check(`period ${period}ms: never faster than target`, atLeastTarget, `gaps ${gaps.map((g) => g.toFixed(1)).join(",")}`);
}

// --- 2) 120Hz panel: 11ms target snaps to every 2nd vsync (~60Hz) --------
{
  const hits = runLoop(8.34, 11, 10);
  const n = Math.round((hits[5] - hits[1]) / 4 / 8.34);
  check("120Hz snaps to 2 vsyncs", n === 2, `actual ${n} vsyncs between probes`);
}

// --- 3) lobby target (50/150ms) takes the plain timer path ---------------
{
  const env = makeCtx(16.67);
  let fired = 0;
  env.win.__pbPoll.schedule(() => { fired++; }, 150);
  for (let i = 0; i < 5; i++) env.vsync();
  check("slow target does not fire early", fired === 0, `fired=${fired}`);
  for (let i = 0; i < 12; i++) env.vsync();
  check("slow target fires on timer", fired === 1, `fired=${fired}`);
}

// --- 4) cancel() stops a pending wait (ESP toggled off before it is due) --
{
  const env = makeCtx(8.34);
  let fired = 0;
  const h = env.win.__pbPoll.schedule(() => { fired++; }, 60);
  env.win.__pbPoll.cancel(h);
  for (let i = 0; i < 200; i++) env.vsync();
  check("cancel stops the loop", fired === 0, `fired=${fired}`);
}

// --- 5) watchdog: rAF never fires (hidden/throttled page) ----------------
{
  const env = makeCtx(8.34);
  let fired = 0;
  const win = env.win;
  win.requestAnimationFrame = () => 999;   // never calls back
  env.ctx.requestAnimationFrame = win.requestAnimationFrame;
  const h = win.__pbPoll.schedule(() => { fired++; }, 11);
  for (let i = 0; i < 200; i++) env.vsync();
  check("watchdog rescues a stalled rAF", fired === 1, `fired=${fired}`);
  void h;
}

// --- 6) patch needles still match the real Android source ---------------
{
  const bg = readFileSync(resolve(here, "..", "..", "PBStealthGecko", "src-readable", "background.js"), "utf8");
  const patched = applyIosPollPatch(bg);
  check("patch rewrites schedule", patched.includes("window.__pbPoll.schedule(pollOnce"));
  check("patch rewrites cancel", patched.includes("window.__pbPoll.cancel(pollTimer)"));
  check("patch leaves Android source untouched", bg.includes("pollTimer = setTimeout(pollOnce, guardPassed ? POLL_MS : 100);"));
  let threw = false;
  try { applyIosPollPatch(bg.replace("clearTimeout(pollTimer)", "stop(pollTimer)")); } catch (e) { threw = true; }
  check("patch throws on a drifted needle", threw);
}

let bad = 0;
for (const r of results) {
  if (!r.ok) bad++;
  console.log(`${r.ok ? "PASS" : "FAIL"}  ${r.name}${r.detail ? "  [" + r.detail + "]" : ""}`);
}
console.log(bad === 0 ? `\nall ${results.length} checks passed` : `\n${bad}/${results.length} FAILED`);
process.exit(bad === 0 ? 0 : 1);
