// scripts/pb/guard_scan.mjs - quick structure check of a patched guard build
import fs from "node:fs";
const f = process.argv[2] || "guard-patched.js";
const s = fs.readFileSync(f, "utf8");
const u16 = n => s.includes(n);
const u8 = n => Buffer.byteLength(s, "utf8") >= 0 && s.includes(n);
console.log("file:", f, "bytes:", Buffer.byteLength(s));
console.log("top-level await (module):", /(^|\n)\s*await import\(/.test(s.slice(0, 2000)));
console.log("allowNeedle still present (NOT allowlisted):", s.includes("(?:\d+|__cf.*|"));
console.log("host-flag still unpatched (typeof location):", s.includes("typeof location"));
console.log("sendCheatSelfReport:", s.includes("sendCheatSelfReport"));
console.log("self-report body killed {return !1}:", /sendCheatSelfReport:\s*(\w+)\s*,[\s\S]{0,2000}?function\s+\1\s*\(\)\s*\{return !1\}/.test(s) || /function\s+\w+\s*\(\s*\)\s*\{return !1\}/.test(s));
console.log("debugger statements:", (s.match(/(?<![\w$.])debugger\s*;/g) || []).length);
console.log("sendGuardBeat present:", s.includes("sendGuardBeat"));
