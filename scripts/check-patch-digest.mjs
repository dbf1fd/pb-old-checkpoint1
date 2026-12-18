// Offline check: does the guard patch fall inside any function listed in the
// page's own attestation set? If yes, fn.toString() digests change and the
// server-side attest report would mismatch even though we serve the same bytes
// to the guard's own fetch checks.
import fs from "node:fs";

const file = process.argv[2] ?? "dump/site/bundle/pb-guard-DPmxlZ0S.js";
const src = fs.readFileSync(file, "utf8");

// Same edits as GuardPatcher.PatchGuard.
let patched = src;
const edits = [];
const allowNeedle = "(?:\\d+|__cf.*|";
if (patched.includes(allowNeedle)) {
  const at = patched.indexOf(allowNeedle);
  patched = patched.replace(allowNeedle, "(?:__pb.*|\\d+|__cf.*|");
  edits.push({ name: "global-allow", at });
}

const flagPatterns = [
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*["']me["']\s*\]/,
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname/,
  /const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)/,
];
for (const re of flagPatterns) {
  const m = re.exec(src);
  if (!m) continue;
  const eq = src.indexOf("=", m.index);
  const end = exprEnd(src, eq);
  edits.push({ name: "host-flag:" + m[1], at: eq + 1, end });
  patched = src.slice(0, eq + 1) + "!0" + src.slice(end);
  break;
}

// Same debugger / foreign-watch edits as GuardPatcher.PatchGuard and the APK guard intercept.
const dbgEdits = [...src.matchAll(/(?<![\w$.])debugger\s*;?/g)].map((m) => m.index);
for (const at of dbgEdits) edits.push({ name: "debugger", at });
const fwEdits = [...src.matchAll(/(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)/g)].map((m) => m.index);
for (const at of fwEdits) edits.push({ name: "foreign-watch", at });
if (dbgEdits.length === 0) console.log("WARN: debugger probe not found");
if (fwEdits.length === 0) console.log("WARN: foreign-watch call not found");

// Attestation list at the tail.
const setRe = /Symbol\.for\("pb\.attest"\)[\s\S]*?\.set\(\s*"bundle\/[^"]+"\s*,\s*\[([\s\S]*?)\]\s*\)/;
const setMatch = setRe.exec(src);
const listed = setMatch
  ? setMatch[1].split(",").map((s) => s.trim()).filter(Boolean)
  : [];
console.log(`file: ${file}`);
console.log(`listed fns: ${listed.length}, edits: ${edits.length}`);

for (const e of edits) {
  const hits = listed.filter((n) => insideFn(src, n, e.at));
  console.log(
    `${e.name} @ ${e.at} -> inside attested fn: ${hits.length ? hits.join(", ") : "none"}`
  );
}

function exprEnd(s, eq) {
  let depth = 0, quote = "";
  for (let i = eq + 1; i < s.length; i++) {
    const c = s[i];
    if (quote) {
      if (c === "\\") i++;
      else if (c === quote) quote = "";
      continue;
    }
    if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
    if (c === "(" || c === "[" || c === "{") depth++;
    else if (c === ")" || c === "]" || c === "}") depth--;
    else if ((c === "," || c === ";") && depth === 0) return i;
  }
  return s.length;
}

function insideFn(s, name, index) {
  const esc = name.replace(/\$/g, "\\$");
  const defs = [
    new RegExp(`function\\s+${esc}\\s*\\(`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*(?:async\\s*)?function\\b`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*(?:async\\s*)?\\(`, "g"),
    new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*[A-Za-z_$][\\w$]*\\s*=>`, "g"),
  ];
  for (const re of defs) {
    let m;
    while ((m = re.exec(s))) {
      const start = m.index;
      const open = s.indexOf("{", start);
      if (open < 0) continue;
      let depth = 0, quote = "";
      for (let i = open; i < s.length; i++) {
        const c = s[i];
        if (quote) {
          if (c === "\\") i++;
          else if (c === quote) quote = "";
          continue;
        }
        if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
        if (c === "{") depth++;
        else if (c === "}") {
          depth--;
          if (depth === 0) {
            if (index >= start && index <= i) return true;
            break;
          }
        }
      }
    }
  }
  return false;
}
