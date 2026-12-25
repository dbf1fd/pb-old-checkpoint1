// Packs the WebExtension assets for release: obfuscated background.js (cached in
// build/ext-obf, regenerated from src-readable when stale) is encrypted with
// AES-256-GCM into assets/pbgecko_ext/bg.dat. MainActivity decrypts it in memory
// and hands it to the tiny loader background.js over the native port.
import { createHash, createCipheriv, randomBytes } from "node:crypto";
import { execFileSync } from "node:child_process";
import { existsSync, mkdirSync, readFileSync, statSync, unlinkSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const assets = join(root, "app", "src", "main", "assets", "pbgecko_ext");
const cache = join(root, "build", "ext-obf");
mkdirSync(cache, { recursive: true });

const OBF_ARGS = [
  "--compact", "true",
  "--identifier-names-generator", "hexadecimal",
  "--rename-globals", "true",
  "--string-array", "false",
];
const OBF_SIG = createHash("sha256").update(OBF_ARGS.join("|")).digest("hex").slice(0, 12);

function ensureObf(name) {
  const src = join(root, "src-readable", name);
  const out = join(cache, name);
  const sigPath = out + ".sig";
  const stale = !existsSync(out) || !existsSync(sigPath) || readFileSync(sigPath, "utf8") !== OBF_SIG
    || statSync(out).mtimeMs < statSync(src).mtimeMs;
  if (stale) {
    const exe = process.platform === "win32" ? "npx.cmd" : "npx";
    execFileSync(exe, ["--yes", "javascript-obfuscator", src, "--output", out, ...OBF_ARGS], {
      stdio: "inherit",
      shell: process.platform === "win32",
    });
    writeFileSync(sigPath, OBF_SIG);
  }
  const code = readFileSync(out, "utf8");
  new vm.Script(code); // syntax check only; extension code needs the browser runtime
  return Buffer.from(code, "utf8");
}

const bg = ensureObf("background.js");
const content = ensureObf("content.js");

// Keep in sync with AssetVault.java.
const CERT = "c35128116f2cfb553c5006c507ffd1ac010194e2df01b1dd4694017bfa8062eb";
const SALT = "yorur-pbgecko-vault-2026";
const AAD = "pbgecko:bg:v1";
const MAGIC = Buffer.from("PBVAULT1", "ascii");
const key = createHash("sha256").update(CERT + ":" + SALT, "utf8").digest();
const iv = randomBytes(12);
const cipher = createCipheriv("aes-256-gcm", key, iv);
cipher.setAAD(Buffer.from(AAD, "utf8"));
const ct = Buffer.concat([cipher.update(bg), cipher.final()]);
const tag = cipher.getAuthTag();
const packed = Buffer.concat([MAGIC, iv, ct, tag]);

// Zero-payload: the encrypted background payload lives on KV (payload:android:latest) only,
// never inside assets/. Write it to build/ for upload; content.js stays in assets.
const buildDir = join(root, "build");
mkdirSync(buildDir, { recursive: true });
const datOut = join(buildDir, "android-payload.dat");
writeFileSync(datOut, packed);
writeFileSync(join(assets, "content.js"), content);
try { if (existsSync(join(assets, "bg.dat"))) unlinkSync(join(assets, "bg.dat")); } catch (e) {}

const sha = (b) => createHash("sha256").update(b).digest("hex");
console.log(`background.js ${bg.length}B -> android-payload.dat ${packed.length}B (AES-256-GCM), plain sha256 ${sha(bg)}`);
console.log(`dat sha256 ${sha(packed)}`);
console.log(`content.js ${content.length}B sha256 ${sha(content)}`);
