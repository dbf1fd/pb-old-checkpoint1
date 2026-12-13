import fs from "node:fs";
const s = fs.readFileSync(process.argv[2] || "guard-patched.js", "utf8");
console.log("__pb.* present:", s.includes("__pb.*"));
console.log("__cf.* present:", s.includes("__cf.*"));
let i = s.indexOf("GLOBAL_ALLOW");
while (i >= 0) { console.log("== @" + i + ":\n" + s.slice(Math.max(0, i - 100), i + 300).replace(/\s+/g, " ") + "\n---"); i = s.indexOf("GLOBAL_ALLOW", i + 1); }
// the guard exposes window.__pb only when the host gate is true; find the exposure site
let j = s.indexOf("__pb=");
while (j >= 0) { console.log("== __pb= @" + j + ":\n" + s.slice(Math.max(0, j - 220), j + 160).replace(/\s+/g, " ") + "\n---"); j = s.indexOf("__pb=", j + 1); }
