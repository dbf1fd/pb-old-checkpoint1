/* Stages the bridge assets the APK ships, from payload-macro, into app assets.
   Run from the workspace root:
     node PBStealthGecko-marcro/scripts/sync-ext-assets.mjs
   background.js is deliberately NOT staged: the runtime is fetched per activation
   (zero-payload) and materialised into filesDir at runtime by AssetVault.java. */
import { readFileSync, writeFileSync, mkdirSync, existsSync, statSync } from "node:fs";
import { createHash } from "node:crypto";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const appRoot = resolve(here, "..");
const ws = resolve(appRoot, "..");
const base = join(ws, "serverlicens+discoard", "payload-macro");
const outDir = join(appRoot, "app", "src", "main", "assets", "pbgecko_ext");
mkdirSync(outDir, { recursive: true });

const sha = (b) => createHash("sha256").update(b).digest("hex");
/* Release staging keeps ONLY what Gecko needs at runtime. The readable content.js source stays
   in payload-macro/src-readable and must never be shipped inside the APK. */
const sources = [
  ["src-readable/manifest.json", "manifest.json"],
  ["dist/content.js", "content.js"],
];

let wrote = 0;
for (const [rel, name] of sources) {
  const from = join(base, rel);
  if (!existsSync(from)) { console.log("skip (missing) " + rel); continue; }
  const body = readFileSync(from);
  writeFileSync(join(outDir, name), body);
  console.log(`assets/pbgecko_ext/${name}  ${body.length} B  sha256 ${sha(body)}`);
  wrote++;
}

const bgSrc = join(base, "src-readable", "background.js");
const bgAge = existsSync(bgSrc) ? Math.round((Date.now() - statSync(bgSrc).mtimeMs) / 60000) : -1;
console.log(`\n${wrote} file(s) staged. payload-macro background.js age: ${bgAge} min`);
console.log("bg.dat is server-side (KV payload:android_macro:latest). Publish only when you decide to release:");
console.log("  node serverlicens+discoard/payload-macro/scripts/pack-ext.mjs");
console.log("  npx wrangler kv key put \"payload:android_macro:latest\" --path serverlicens+discoard/payload-macro/dist/bg.dat --binding EMERGENCY_KV --remote");