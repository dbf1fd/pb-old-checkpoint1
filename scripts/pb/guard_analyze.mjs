// scripts/pb/guard_analyze.mjs - find host-flag & self-report shapes in a guard build
import fs from "node:fs";
const f = process.argv[2] || "guard-patched.js";
const s = fs.readFileSync(f, "utf8");
for (const key of ["typeof location", "hostname", "sendCheatSelfReport", "9007", "CHEAT_CLIENT"]) {
  let i = s.indexOf(key), n = 0;
  while (i >= 0 && n < 3) {
    console.log("== @" + i + " [" + key + "]:\n" + s.slice(Math.max(0, i - 250), i + 300).replace(/\s+/g, " ") + "\n---");
    i = s.indexOf(key, i + 1); n++;
  }
}
