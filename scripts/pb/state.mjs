#!/usr/bin/env node
// scripts/pb/state.mjs — READ-ONLY snapshot of a game page, for the mobile
// bypass diagnosis loop. Never writes, never reloads.
//
// Usage:
//   node scripts/pb/state.mjs [--port 9222] [--url shootingpoint]
//
// Prints per tab: the mobile-bypass flag state, PC-input flag, touch param,
// UA-CH values, and which armed-script side effects are visible.

import { connectAll } from "./cdp.mjs";

const arg = (name, dflt) => {
  const i = process.argv.indexOf(name);
  return i >= 0 ? process.argv[i + 1] : dflt;
};
const port = Number(arg("--port", 9222));
const urlFilter = new RegExp(arg("--url", "shootingpoint"), "i");

const probe = `JSON.stringify((() => {
  const uad = navigator.userAgentData || null;
  let uadRead = "ok";
  try { if (uad) { void uad.mobile; void uad.platform; void uad.brands; } } catch (e) { uadRead = "THROW " + e.message; }
  return {
    url: location.href.slice(0, 80),
    title: document.title,
    ua: String(navigator.userAgent).slice(0, 60),
    uadMobile: uad ? uad.mobile : "no-uad",
    uadPlatform: uad ? uad.platform : null,
    uadRead,
    navOwnDesc: Object.getOwnPropertyDescriptor(navigator, "userAgentData") ? "own(get/clone)" : "proto(real)",
    maxTouchPoints: navigator.maxTouchPoints,
    coarse: matchMedia("(pointer: coarse)").matches,
    fine: matchMedia("(any-pointer: fine)").matches,
    hover: matchMedia("(any-hover: hover)").matches,
    dpr: window.devicePixelRatio,
    touchParam: new URLSearchParams(location.search).get("touch"),
    pcInputFlag: (() => { try { return sessionStorage.getItem("pb.room.pcInput.v2"); } catch (e) { return "ERR"; } })(),
    periph: (() => { try { return localStorage.getItem("pbweb_periph"); } catch (e) { return "ERR"; } })(),
    pbGlobals: Object.keys(window).filter(k => k.startsWith("__pb")).slice(0, 8),
    verdict: null
  };
})())`;

const conns = await connectAll(port, u => urlFilter.test(u));
if (!conns.length) { console.log("no game tab found (open the game with scripts\\brave-debug.cmd)"); process.exit(1); }

for (const { page, c } of conns) {
  try {
    const s = JSON.parse(await c.evaluate(probe));
    // verdict: what the game's own isMobile would decide right now
    s.verdict = s.uadMobile === true ? "MOBILE (uad.mobile)" :
      /Android|iPhone|iPad|iPod/i.test(s.ua) ? "MOBILE (ua regex)" :
        "PC (real desktop env)";
    console.log(`--- tab ${page.id.slice(0, 8)} ---`);
    for (const [k, v] of Object.entries(s)) console.log(`  ${k.padEnd(14)} ${v}`);
  } catch (e) {
    console.log(`--- tab ${page.id.slice(0, 8)} --- evaluate failed: ${e.message}`);
  } finally { c.close(); }
}
process.exit(0);
