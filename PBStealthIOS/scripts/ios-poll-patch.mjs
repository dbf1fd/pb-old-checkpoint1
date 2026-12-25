// iOS-only poll scheduling patch, applied at pack time so PBStealthGecko/src-readable/background.js
// stays the shared Android runtime. Used by both pack-ios-payload.mjs (encrypted KV payload) and
// sync-gecko.mjs (dev Resources bundle) — one implementation, so the two cannot drift apart.
//
// 1. fixed 11ms timer -> window.__pbPoll.schedule(): independent timer engine clamped to
//    60-90 Hz (never requestAnimationFrame), and slow in lobby/loading.
// 2. clearTimeout(pollTimer) -> cancel(): the handle is an __pbPoll handle, not a raw
//    timer id; skipping this would leave polling running after ESP is switched off.
const EDITS = [
  {
    needle: "pollTimer = setTimeout(pollOnce, guardPassed ? POLL_MS : 100);",
    repl: "pollTimer = window.__pbPoll.schedule(pollOnce, guardPassed ? (window.__pbPollMs || POLL_MS) : 150);",
  },
  {
    needle: "if (pollTimer !== null && pollTimer !== PENDING_TIMER) clearTimeout(pollTimer);",
    repl: "if (pollTimer !== null && pollTimer !== PENDING_TIMER) window.__pbPoll.cancel(pollTimer);",
  },
];

export function applyIosPollPatch(bgRaw) {
  let bg = bgRaw;
  for (const e of EDITS) {
    // A silent no-match would ship the old fixed-rate, unaligned polling and still build fine.
    if (!bg.includes(e.needle)) {
      throw new Error("ios poll patch: needle not found in background.js — " + e.needle);
    }
    bg = bg.replace(e.needle, e.repl);
  }
  return bg;
}
