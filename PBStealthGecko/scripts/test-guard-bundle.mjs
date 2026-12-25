import { readFile, writeFile, unlink } from "node:fs/promises";
import { createHash } from "node:crypto";
import { webcrypto } from "node:crypto";
import { spawnSync } from "node:child_process";
import { tmpdir } from "node:os";
import { join } from "node:path";
import vm from "node:vm";

const file = process.argv[2] || "slotCore-BR0xPf0R.js";
if (!/^[A-Za-z0-9_-]+\.js$/.test(file)) throw new Error("invalid bundle name");
const response = await fetch(`https://shootingpoint.xyz/bundle/${file}`);
if (!response.ok) throw new Error(`guard HTTP ${response.status}`);
const source = await response.text();
const sha = createHash("sha256").update(source).digest("hex");

const background = await readFile(new URL("../src-readable/background.js", import.meta.url), "utf8");
const start = background.indexOf("function patchGuardSource(");
const end = background.indexOf("function onBeforeRequest(", start);
if (start < 0 || end < 0) throw new Error("guard patch functions not found");
const patch = vm.runInNewContext(`${background.slice(start, end)}\npatchGuardSource`);
const patched = patch(source);
if (!patched || patched === source) throw new Error("guard patch failed");

let finishFilter;
let filterOutput;
const filter = {
  write(bytes) { filterOutput = Buffer.from(bytes); },
  close() { finishFilter(); },
  disconnect() { finishFilter(); }
};
const browser = {
  webRequest: { filterResponseData: () => filter },
  runtime: { connectNative: () => ({ onMessage: { addListener() {} }, onDisconnect: { addListener() {} }, postMessage() {} }) }
};
const listenerAt = background.indexOf("browser.webRequest.onBeforeRequest.addListener");
const routeEnd = background.lastIndexOf("try {", listenerAt);
if (listenerAt < 0 || routeEnd < 0) throw new Error("response filter not found");
const routeSource = background.slice(0, routeEnd);
const context = vm.createContext({ browser, crypto: webcrypto, TextEncoder, TextDecoder, Uint8Array, Buffer, setTimeout, clearTimeout, Date, console });
const priorFile = file === "slotCore-CugpYYeR.js" ? "slotCore-BR0xPf0R.js" : "slotCore-CugpYYeR.js";
const route = vm.runInContext(`${routeSource}\nactiveGuardFile = ${JSON.stringify(priorFile)}; onBeforeRequest`, context);
const done = new Promise((resolve) => { finishFilter = resolve; });
route({ url: `https://shootingpoint.xyz/bundle/${file}`, requestId: "test" });
filter.ondata({ data: new TextEncoder().encode(source).buffer });
filter.onstop();
setTimeout(() => vm.runInContext(`activeGuardFile = ${JSON.stringify(file)}; activeGuardSha256 = ${JSON.stringify(sha)};`, context), 50);
await done;
if (filterOutput?.toString() !== patched) throw new Error("response filter did not return patched guard");
const temp = join(tmpdir(), `pb-guard-check-${process.pid}.mjs`);
try {
  await writeFile(temp, patched);
  const check = spawnSync(process.execPath, ["--check", temp], { encoding: "utf8" });
  if (check.status !== 0) throw new Error(check.stderr.trim().slice(-500));
} finally {
  await unlink(temp).catch(() => {});
}
console.log(JSON.stringify({ file, sha256: sha, bytes: Buffer.byteLength(source), patchedBytes: Buffer.byteLength(patched), rotation: "patched after policy refresh", ok: true }));
