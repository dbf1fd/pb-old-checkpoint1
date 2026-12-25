#!/usr/bin/env node
// scripts/pin-guard.mjs — refresh the GuardGate pin from the live game tab.
//
// Usage:
//   node scripts/pin-guard.mjs [--port 9222] [--url shootingpoint]
//
// Fetches the guard bundle the page actually loaded (via the same-origin fetch
// inside the tab — a plain node fetch gets Cloudflare 403), computes sha256 the
// same way GuardGate does (UTF-8 bytes of the response text), and rewrites the
// two constants in PBStealth/GuardGate.cs. Run this AFTER auditing a new guard
// build, then rebuild and ship.

import { createHash } from "node:crypto";
import { readFileSync, writeFileSync } from "node:fs";
import { connectAll } from "./pb/cdp.mjs";

const arg = (n, d) => { const i = process.argv.indexOf(n); return i >= 0 ? process.argv[i + 1] : d; };
const port = Number(arg("--port", 9222));
const urlFilter = new RegExp(arg("--url", "shootingpoint"), "i");
const target = arg("--cs", new URL("../PBStealth/GuardGate.cs", import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, "$1"));

// Prefix-agnostic: scan modulepreload bundles in the live tab and detect the guard
// by its pb.attest markers (works for pb-guard-*, slotCore-*, any future rename).
const EXPR = `(async () => {
  const html = await (await fetch("/index.html", { cache: "no-store" })).text();
  const urls = [...new Set([...html.matchAll(/modulepreload[^>]*href="([^"]+\\.js)"/g)].map(m => m[1]))];
  for (const rel of urls) {
    try {
      const u = new URL(rel, location.origin).href;
      const r = await fetch(u, { cache: "no-store" });
      if (!r.ok) continue;
      const body = await r.text();
      if (body.includes('Symbol.for("pb.attest")') && body.includes("sendCheatSelfReport") && body.includes("cheatReportBody")) {
        return JSON.stringify({ url: u, body });
      }
    } catch {}
  }
  return JSON.stringify({ error: "no guard request in this tab" });
})()`;

const conns = await connectAll(port, u => urlFilter.test(u));
if (!conns.length) { console.log("no game tab found (open the game with scripts\\brave-debug.cmd)"); process.exit(1); }

let got = null;
for (const { c } of conns) {
  try { const s = JSON.parse(await c.evaluate(EXPR)); if (s.body) { got = s; break; } }
  catch (e) { console.log("tab read failed:", e.message); }
  finally { c.close(); }
}
if (!got) { console.log("could not read the guard bundle"); process.exit(1); }

const file = got.url.split("/").pop().split("?")[0];
const sha = createHash("sha256").update(got.body, "utf8").digest("hex");
console.log(`file  ${file}`);
console.log(`bytes ${Buffer.byteLength(got.body, "utf8")}`);
console.log(`sha256 ${sha}`);

let cs = readFileSync(target, "utf8");
const before = cs;
cs = cs.replace(/public const string ExpectedFile = "[^"]*";/, `public const string ExpectedFile = "${file}";`);
cs = cs.replace(/public const string ExpectedSha256 = "[^"]*";/, `public const string ExpectedSha256 = "${sha}";`);
if (cs === before) { console.log(`\nno pin found in ${target} — left untouched`); process.exit(1); }
writeFileSync(target, cs);
console.log(`\npinned into ${target}`);
console.log("next: powershell -File scripts\\release.ps1");
