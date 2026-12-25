// Self-check for the iOS independent ESP poll engine (PBStealthIOS/scripts/gecko-prelude.js).
// Drives the real source text with a virtual clock, no device needed.
// Run: node PBStealthIOS/scripts/test-poll-scheduler.mjs
import { readFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";
import { applyIosPollPatch } from "./ios-poll-patch.mjs";

const here = dirname(fileURLToPath(import.meta.url));
const src = readFileSync(resolve(here, "gecko-prelude.js"), "utf8");
const start = src.indexOf("var __pbSeq =");
const end = src.indexOf("function postNative(payload)");
if (start < 0 || end <= start) throw new Error("scheduler block not found in gecko-prelude.js");
const code = src.slice(start, end);

// --- virtual clock -------------------------------------------------------
function makeCtx() {
  let now = 0;
  let seq = 0;
  const tQ = [];
  const win = {};
  win.setTimeout = (fn, ms) => { const id = ++seq; tQ.push({ at: now + (ms || 0), id, fn }); return id; };
  win.clearTimeout = (id) => { for (let i = 0; i < tQ.length; i++) if (tQ[i].id === id) { tQ.splice(i, 1); return; } };
  win.requestAnimationFrame = () => { throw new Error("requestAnimationFrame must not be used"); };
  win.cancelAnimationFrame = () => {};
  const step = (ms) => {
    now += ms;
    for (;;) {
      let best = -1;
      for (let i = 0; i < tQ.length; i++) if (tQ[i].at <= now && (best < 0 || tQ[i].at < tQ[best].at)) best = i;
      if (best < 0) return;
      const t = tQ.splice(best, 1)[0];
      t.fn();
    }
  };
  const ctx = vm.createContext({
    window: win, setTimeout: win.setTimeout, clearTimeout: win.clearTimeout,
    requestAnimationFrame: win.requestAnimationFrame, cancelAnimationFrame: win.cancelAnimationFrame
  });
  vm.runInContext(code, ctx);
  return { ctx, win, step, now: () => now };
}

const results = [];
function check(name, cond, detail) { results.push({ name, ok: !!cond, detail }); }

// --- 1) fast probe fires on the timer at the clamped interval, never via rAF ---
for (const [minMs, expectMs] of [[5, 11], [11, 11], [14, 14], [16, 16], [20, 16]]) {
  const env = makeCtx();
  let firedAt = -1;
  env.win.__pbPoll.schedule(() => { firedAt = env.now(); }, minMs);
  for (let i = 0; i < 40 && firedAt < 0; i++) env.step(1);
  check(`target ${minMs}ms clamps to ${expectMs}ms`, firedAt === expectMs, `firedAt=${firedAt}`);
}

// --- 2) lobby / loading targets pass through untouched ---
for (const slow of [50, 150]) {
  const env = makeCtx();
  let firedAt = -1;
  env.win.__pbPoll.schedule(() => { firedAt = env.now(); }, slow);
  for (let i = 0; i < 400 && firedAt < 0; i++) env.step(1);
  check(`slow target ${slow}ms unchanged`, firedAt === slow, `firedAt=${firedAt}`);
}

// --- 3) loop via re-arm (like background.js pollOnce finally) stays in 60-90 Hz ---
{
  const env = makeCtx();
  const hits = [];
  const arm = () => env.win.__pbPoll.schedule(() => { hits.push(env.now()); if (hits.length < 20) arm(); }, 11);
  arm();
  for (let i = 0; i < 400 && hits.length < 20; i++) env.step(1);
  const gaps = hits.slice(1).map((t, i) => t - hits[i]);
  const inRange = gaps.every((g) => g >= 11 && g <= 16);
  const rate = 1000 / (gaps.reduce((a, b) => a + b, 0) / gaps.length);
  check("re-armed loop gaps within 11-16ms", inRange, `gaps ${[...new Set(gaps)].join(",")}`);
  check("re-armed loop rate 60-91 Hz", rate >= 60 && rate <= 91, `rate ${rate.toFixed(1)}Hz`);
}

// --- 4) cancel() stops a pending timer (ESP switched off before it is due) ---
{
  const env = makeCtx();
  let fired = 0;
  const h = env.win.__pbPoll.schedule(() => { fired++; }, 11);
  env.win.__pbPoll.cancel(h);
  env.step(500);
  check("cancel stops the timer", fired === 0, `fired=${fired}`);
}

// --- 5) double cancel is safe ---
{
  const env = makeCtx();
  const h = env.win.__pbPoll.schedule(() => {}, 11);
  env.win.__pbPoll.cancel(h);
  let threw = false;
  try { env.win.__pbPoll.cancel(h); } catch (e) { threw = true; }
  check("double cancel is safe", !threw);
}

// --- 6) the engine never calls requestAnimationFrame, even in source ---
{
  const block = code;
  check("scheduler block has no requestAnimationFrame", !/requestAnimationFrame/.test(block));
}

// --- 7) patch needles still match the real Android source ---------------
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
