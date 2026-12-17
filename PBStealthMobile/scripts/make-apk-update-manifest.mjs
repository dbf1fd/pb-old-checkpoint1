// Creates the ECDSA-signed apk-update.json asset for an Android release.
// Usage: node scripts/make-apk-update-manifest.mjs --version-code 24 --version-name 4.3 --apk <path> --file YORUR5R5-PB-Mobile-v4.3.apk [--url ...]
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import crypto from "node:crypto";

const arg = (n, d) => { const i = process.argv.indexOf(n); return i >= 0 ? process.argv[i + 1] : d; };
const versionCode = Number(arg("--version-code", ""));
const versionName = arg("--version-name", "");
const apkPath = arg("--apk", "");
if (!versionCode || !versionName || !apkPath) { console.error("need --version-code --version-name --apk"); process.exit(1); }
const tag = arg("--tag", "android-v" + versionName);
const file = arg("--file", "YORUR5R5-PB-Mobile-v" + versionName + ".apk");
const url = arg("--url", "https://github.com/rlrclt/pb-native-releases/releases/download/" + tag + "/" + encodeURIComponent(file));
const out = arg("--out", "apk-update.json");
const keyPath = arg("--key", join(process.env.LOCALAPPDATA || "", "PBStealth", "update-private.pem"));
const sha = crypto.createHash("sha256").update(readFileSync(apkPath)).digest("hex").toLowerCase();
const payload = "pbstealth-apk-update-v1\n" + versionCode + "\n" + versionName + "\n" + file + "\n" + sha + "\n" + url;
const sig = crypto.sign("sha256", Buffer.from(payload, "utf8"), readFileSync(keyPath, "utf8")).toString("base64");
const manifest = { versionCode, versionName, file, sha256: sha, url, sig };
writeFileSync(out, JSON.stringify(manifest, null, 2) + "\n");
console.log("versionCode", versionCode, "versionName", versionName);
console.log("file   ", file);
console.log("url    ", url);
console.log("sha256 ", sha);
console.log("wrote  ", out);
