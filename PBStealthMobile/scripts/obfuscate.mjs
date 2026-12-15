// Obfuscates the clean JS in js_src/ into app/src/main/assets/pb_ext/ before a release build.
// R8 never touches assets, so this is the only thing protecting the real cheat logic.
// Conservative settings: rename + string-encode only — no control-flow-flattening/dead-code/
// self-defending/debug-protection, which can break the reader inside GeckoView.
// Run: node scripts/obfuscate.mjs   (re-run after editing js_src/*.js)
import { readFileSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import JavaScriptObfuscator from "javascript-obfuscator";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const OUT = join(root, "app", "src", "main", "assets", "pb_ext");
const opts = {
  compact: true,
  identifierNamesGenerator: "hexadecimal",
  renameGlobals: true,
  stringArray: true,
  stringArrayEncoding: ["base64"],
  stringArrayThreshold: 0.85,
  stringArrayRotate: true,
  stringArrayShuffle: true,
  stringArrayCallsTransform: true,
  stringArrayCallsTransformThreshold: 0.5,
  stringArrayWrappersCount: 2,
  stringArrayWrappersType: "variable",
  stringArrayWrappersChainedCalls: true,
  numbersToExpressions: true,
  controlFlowFlattening: false,
  deadCodeInjection: false,
  selfDefending: false,
  debugProtection: false,
  splitStringsChunkLength: 7,
  target: "browser",
};
for (const f of ["page.js", "content.js"]) {
  const src = readFileSync(join(root, "js_src", f), "utf8");
  const out = JavaScriptObfuscator.obfuscate(src, opts).getObfuscatedCode();
  writeFileSync(join(OUT, f), out);
  console.log(`${f}: ${src.length} -> ${out.length} bytes`);
}

// WebView variant: single document-start MAIN-world script = bridge (PB_BRIDGE transport) + page.js
const wvSrc = readFileSync(join(root, "js_src", "webview_bridge.js"), "utf8") + "\n" +
              readFileSync(join(root, "js_src", "page.js"), "utf8");
const wvOut = JavaScriptObfuscator.obfuscate(wvSrc, opts).getObfuscatedCode();
writeFileSync(join(root, "app", "src", "main", "assets", "webview.js"), wvOut);
console.log(`webview.js: ${wvSrc.length} -> ${wvOut.length} bytes`);
