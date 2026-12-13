#!/usr/bin/env node
// scripts/pb/arm.mjs — arm/remove a document-start script on EVERY game tab.
// The PBStealth.exe does this persistently; this tool is the manual/diagnostic
// version (e.g. testing a PageScript revision without rebuilding the exe).
//
// Usage:
//   node scripts/pb/arm.mjs --file page_script.js [--port 9222] [--url shootingpoint] [--remove]
//
// GOTCHA: the connection that armed a script must STAY OPEN or Chromium drops
// the registration. This tool therefore keeps the process alive while armed
// (Ctrl+C to disarm-and-exit).

import { readFileSync } from "node:fs";
import { connectAll } from "./cdp.mjs";

const arg = (name, dflt) => {
  const i = process.argv.indexOf(name);
  return i >= 0 ? process.argv[i + 1] : dflt;
};
const port = Number(arg("--port", 9222));
const urlFilter = new RegExp(arg("--url", "shootingpoint"), "i");
const remove = process.argv.includes("--remove");
const file = arg("--file", null);

const CLEAN = `(() => { try { sessionStorage.removeItem('pb.room.pcInput.v2'); localStorage.removeItem('pbweb_periph'); } catch (e) { } return 1; })()`;

const conns = await connectAll(port, u => urlFilter.test(u));
if (!conns.length) { console.log("no game tab found"); process.exit(1); }

const armed = [];
for (const { page, c } of conns) {
  try {
    if (remove) {
      // identifiers from a previous arm are unknown here — closing this tool's
      // session is enough if THIS tool armed them in this same run.
      console.log(`tab ${page.id.slice(0, 8)}: nothing to remove from this session`);
      continue;
    }
    if (!file) { console.log("usage: --file <script.js>  (or --remove)"); process.exit(1); }
    const source = readFileSync(file, "utf8");
    const id = await c.addNewDocumentScript(source, true);
    await c.evaluate(CLEAN).catch(() => { });
    armed.push({ c, id });
    console.log(`tab ${page.id.slice(0, 8)}: armed (id ${String(id).slice(0, 12)}…) — keeping session open`);
  } catch (e) {
    console.log(`tab ${page.id.slice(0, 8)}: ${e.message}`);
  }
}

if (!armed.length) process.exit(1);
console.log("\narmed and holding… Ctrl+C = disarm (session close removes the scripts) and exit");
process.on("SIGINT", () => {
  (async () => {
    for (const { c, id } of armed) {
      try { await c.removeNewDocumentScript(id); } catch { }
      c.close();
    }
    console.log("disarmed, bye");
    process.exit(0);
  })();
});
setInterval(() => { }, 1 << 30); // keep the event loop alive
