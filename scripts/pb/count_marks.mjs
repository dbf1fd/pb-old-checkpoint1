import fs from "node:fs";
const s = fs.readFileSync(process.argv[2] || "guard-patched.js", "utf8");
console.log("allowlist `(?:__pb.*|` count:", (s.match(/\(\?:__pb\.\*\|/g) || []).length);
console.log("w0=!0 count:", (s.match(/w0=!0/g) || []).length);
console.log("{return !1} count:", (s.match(/\{return !1\}/g) || []).length);
console.log("i as $x dup:", (s.match(/i as \$x:i as \$x/g) || []).length);
const i = s.indexOf("i as $x:i as $x");
if (i >= 0) console.log("dup context:", s.slice(i - 120, i + 120).replace(/\s+/g, " "));
