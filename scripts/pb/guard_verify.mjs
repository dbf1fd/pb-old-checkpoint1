// scripts/pb/guard_verify.mjs - verify the patch results in a refreshed guard
import fs from "node:fs";
const f = process.argv[2] || "guard-patched.js";
const s = fs.readFileSync(f, "utf8");
const header = s.slice(0, 120);
console.log("header:", header.replace(/\s+/g, " "));
// host-flag: find the const initializer that the patcher replaces
const m = [...s.matchAll(/const\s+(\w+)\s*=\s*(!0|typeof\s+location[^;]{0,200}?hostname[^;]{0,80}?)/g)]
  .map(m => ({ name: m[1], head: m[2].slice(0, 60) }));
for (const x of m) console.log("flag-like const:", x.name, "=", x.head);
// self-report
const sm = /sendCheatSelfReport\s*:\s*(\w+)/.exec(s);
console.log("self-report prop fn:", sm ? sm[1] : "none");
if (sm) {
  const fd = s.indexOf(`function ${sm[1]}(`);
  console.log("function decl:", fd >= 0 ? "yes" : "no");
  if (fd >= 0) console.log("body head:", s.slice(s.indexOf("{", fd), s.indexOf("{", fd) + 40).replace(/\s+/g, " "));
}
console.log("{return !1} count:", (s.match(/\{return !1\}/g) || []).length);
// module-ness
console.log("static import TLA:", /=(\s*)await import\(/.test(s.slice(0, 500)));
