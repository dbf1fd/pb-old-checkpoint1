import fs from "node:fs";
const s = fs.readFileSync(process.argv[2] || "guard-patched.js", "utf8");
// find the global-allow regex construction sites
for (const key of ["__pb.*", "__cf.*"]) {
  let i = s.indexOf(key);
  let n = 0;
  while (i >= 0 && n < 4) {
    console.log("== @" + i + " [" + key + "]:\n" + s.slice(Math.max(0, i - 260), i + 200).replace(/\s+/g, " ") + "\n---");
    i = s.indexOf(key, i + 1); n++;
  }
}
