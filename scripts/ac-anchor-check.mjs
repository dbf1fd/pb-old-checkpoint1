// Anti-cheat anchor gate. Verifies that the game bundles in a dump still contain
// every literal/regex the iOS + Android bypass layer anchors on (guard markers,
// opcodes, patch needles, wire-telemetry fields, browser-id storage keys, the
// pb-base chat singleton, the payload's match-chunk hooks). Exits non-zero when a
// BLOCK anchor is missing, so it can gate a payload build or a release.
//
// usage: node scripts/ac-anchor-check.mjs [bundleDir] [--json out.json]
import fs from "node:fs";
import path from "node:path";

const argv = process.argv.slice(2);
const dir = argv.find((a) => !a.startsWith("--")) ?? "dump-shootingpoint/resources/shootingpoint.xyz/bundle";
const jsonIdx = argv.indexOf("--json");
const jsonOut = jsonIdx > 0 ? argv[jsonIdx + 1] : null;

const GUARD_MARKERS = ["sendCheatSelfReport", "cheatReportBody", "patchedNatives", "ClientSentinel", "GuardBeatTimer", "guardProbes"];

// scope: "guard" = the bundle detected as guard, "any" = any bundle, "named:<file>" = that file
const ANCHORS = [
  // --- guard identity + wire constants ---
  { id: "guard.selfpath",   scope: "guard", re: /Symbol\.for\("pb\.attest"\)[\s\S]{0,24}\.set\("(bundle\/[A-Za-z0-9._-]+\.js)"/, level: "BLOCK", why: "attest registration + self-path (guardFileFromSource / firstGuardName)" },
  { id: "guard.op-9007",    scope: "guard", re: /=\s*9007\b/, level: "BLOCK", why: "cheat report opcode (L0=9007)" },
  { id: "guard.op-9097-98", scope: "guard", re: /=\s*9097\b[\s\S]{0,40}=\s*9098\b/, level: "BLOCK", why: "attestation challenge/response opcodes" },
  { id: "guard.ops",        scope: "guard", re: /\{\s*Prove\s*:\s*0\s*,\s*Locate\s*:\s*1\s*,\s*Dump\s*:\s*2\s*\}/, level: "BLOCK", why: "9097 op table: path-based Prove/Locate/Dump is the on-demand hook exposure" },
  { id: "guard.path-valid", scope: "guard", re: /\^bundle\\\/\[/, level: "BLOCK", why: "Ie() challenge path validator" },
  // --- patchGuardSource needles ---
  { id: "patch.allowlist",  scope: "guard", re: /\(\?:\\d\+\|__cf\.\*\|/, level: "WARN", why: "needle for the __pb.* global-allow edit" },
  { id: "patch.hostflag",   scope: "guard", re: /typeof\s+location\s*!==[^;,]{0,160}?location/, level: "WARN", why: "anchor for the host/debug flag const -> !0 edit" },
  { id: "patch.debugger",   scope: "guard", re: /(?<![\w$.])debugger\b/, level: "WARN", why: "anchor for the debugger strip" },
  { id: "patch.foreign",    scope: "guard", re: /\)try\{[A-Za-z_$][\w$]*\(window\)\}catch/, level: "WARN", why: "anchor for the top-level foreign-watch disable" },
  // --- detection internals that constrain our design ---
  { id: "detect.tool-globals", scope: "guard", re: /\^__\(\?:esp\|espOpt\|silent\|silentRmb\|silentKey\|chams\|chamsKey\|norecoil\|nrInput\|nrKey\|menu\|menuKey\|menuRef\)\$/, level: "BLOCK", why: "Nx = TOOL_GLOBAL exact-name screen: __esp/__norecoil/__nrKey/__menu/__silent/__chams are fatal names; the __pb* family is NOT in it" },
  { id: "detect.tool-symbols", scope: "guard", re: /\(\?:sffx\\\.|pb\\\.pmap\\\.|pb\\\.ui\\\.|sf\\\.p\$\)/, level: "WARN", why: "jx = TOOL_SYMBOL description screen (Wx reads + normalises symbol descriptions)" },
  { id: "detect.unknown-min", scope: "guard", re: /UNKNOWN_GLOBAL_MIN:[A-Za-z$_][\w$]*/, level: "WARN", why: "registry name for the new-global threshold (Ex=3 today): 3 names are enough to report" },
  { id: "detect.input-min",   scope: "guard", re: /INPUT_SYNTHETIC_MIN[A-Za-z$_:\s]*\b/, level: "WARN", why: "registry name for the untrusted-input threshold (Dx=5 today)" },
  { id: "detect.recoil-classes", scope: "guard", re: /new Set\(\[3,4,10,18\]\)/, level: "WARN", why: "RECOIL_CLASSES for recoil-tamper" },
  { id: "detect.stack-url",   scope: "guard", re: /webkit-masked-url\|user-script\|app\|file\|blob\|data\|content\|capacitor/, level: "INFO", why: "Yt collects blob:/user-script/data frames as foreign candidates" },
  { id: "detect.same-origin", scope: "guard", re: /m\?js\|tsx\?\|wasm/, level: "INFO", why: "Rt clears only same-origin .js frames as trusted" },
  { id: "detect.native-shape", scope: "guard", re: /native code/, level: "INFO", why: "kt native-shape test that .bind() replacements satisfy" },
  { id: "detect.scene-walk",  scope: "guard", re: /matrixWorld\|projectionMatrix\|updateMatrixWorld/, level: "INFO", why: "Ue names the deep walker probes for (Hx)" },
  { id: "api.registry",       scope: "guard", re: /RECOIL_MIN_SHOTS:[A-Za-z$_][\w$]*[\s\S]{0,900}?sendCheatSelfReport:[A-Za-z$_][\w$]*/, level: "INFO", why: "guard exposes a plaintext check registry (patchedNatives, toolTraces, unknownGlobals, sendGuardBeat, ...)" },
  // --- wire telemetry producers ---
  { id: "wire.9003-ac",      scope: "named:perfReport", re: /ac:\s*this\.sentinel\?\.\(\)\?\?\s*null/, level: "BLOCK", why: "9003 perf packet embeds the sentinel heartbeat -> sanitizer target" },
  { id: "wire.9003-op",      scope: "named:perfReport", re: /=\s*9003\b/, level: "BLOCK", why: "perf report opcode constant" },
  { id: "fp.9096-op",        scope: "named:boot", re: /=\s*9096\b/, level: "BLOCK", why: "fingerprint opcode constant" },
  { id: "fp.bits",           scope: "named:boot", re: /\{\s*chrome\s*:\s*1\s*,\s*webview\s*:\s*2\s*,\s*pdf\s*:\s*4\s*,\s*webdriver\s*:\s*8\s*,\s*widevine\s*:\s*16\s*,\s*h264\s*:\s*32\s*,\s*node\s*:\s*64\s*,\s*widevineAsked\s*:\s*128\s*\}/, level: "BLOCK", why: "9096 bitmask; webview bit = n.chrome?.webview -> 0 in WebKit, no spoof needed and window.chrome must NOT be created" },
  { id: "dev.device-keys",   scope: "any", re: /NO_MOUSE_SEEN_STORAGE|"pb\.room\.noMouseSeen\.v1"/, level: "BLOCK", why: "roomInputDevice mouse-absence storage key" },
  { id: "dev.local-device",  scope: "any", re: /localDevice/, level: "BLOCK", why: "seeds().localDevice: the server can override the reported device kind" },
  { id: "dev.report-device", scope: "any", re: /reportDevice/, level: "WARN", why: "9030 sender" },
  { id: "dev.fine-pointer",  scope: "any", re: /\(pointer:\s*fine\)/, level: "WARN", why: "fine-pointer media query drives device classification" },
  { id: "id.browserid",      scope: "any", re: /pbweb_bid/, level: "BLOCK", why: "persistent browser id (cookie) -> browser-evade auto ban" },
  { id: "id.browsermac",     scope: "any", re: /pbweb\.mac/, level: "BLOCK", why: "persistent browser id (localStorage)" },
  { id: "pbbase.chat-singleton", scope: "named:pb-base", re: /(?:const\s+|[A-Za-z_$][\w$]*\s*=\s*)[A-Za-z_$][\w$]*\s*\(\s*"chat"\s*\)/, level: "WARN", why: "GuardWireShield append anchor on PC; instance-discovery path on iOS" },
  { id: "pbbase.module-probe", scope: "any", re: /script\[type="module"\]\[src\*="\/bundle\/"\]/, level: "INFO", why: "perfReport locates the entry chunk from the DOM" },
  { id: "p2p.host",          scope: "any", re: /godmode-srv|spoof-slot|trigger-rate/, level: "WARN", why: "P2P host worker finding kinds (worker chunk is not part of a lobby dump)", missingOk: "chunk-not-in-dump" },
  // --- match-chunk hook targets: ABSENT in a lobby dump, must pass on an in-match dump ---
  { id: "match.addLook",     scope: "any", re: /addLook/, level: "WARN", why: "aim path (trusted, no DOM events)", missingOk: "chunk-not-in-dump" },
  { id: "match.pbWeapons",   scope: "any", re: /pbWeapons/, level: "WARN", why: "weapon controller handle", missingOk: "chunk-not-in-dump" },
  { id: "match.recoilPitch", scope: "any", re: /recoilPitch/, level: "WARN", why: "no-recoil shadow target", missingOk: "chunk-not-in-dump" },
  { id: "match.switchTotal", scope: "any", re: /switchTotal/, level: "WARN", why: "item-boost swap shadow target", missingOk: "chunk-not-in-dump" },
  { id: "match.reloadTime",  scope: "any", re: /reloadTime/, level: "WARN", why: "item-boost reload shadow target", missingOk: "chunk-not-in-dump" },
];

const files = fs.readdirSync(dir).filter((f) => f.endsWith(".js"));
const src = new Map();
for (const f of files) src.set(f, fs.readFileSync(path.join(dir, f), "utf8"));

// Guard = bundle that carries pb.attest plus a guard marker.
const guardFiles = files.filter((f) => {
  const s = src.get(f);
  return s.includes("pb.attest") && GUARD_MARKERS.some((m) => s.includes(m));
});
const guardName = guardFiles[0] ?? null;

const results = [];
for (const a of ANCHORS) {
  const scopeFiles =
    a.scope === "guard" ? guardFiles :
    a.scope === "any" ? files :
    files.filter((f) => f.startsWith(a.scope.slice(6) + "-"));
  let hit = null;
  for (const f of scopeFiles) {
    const m = a.re.exec(src.get(f));
    if (m) { hit = { file: f, at: m.index, sample: m[0].slice(0, 90) }; break; }
  }
  results.push({
    id: a.id, level: a.level, why: a.why, scope: a.scope,
    status: hit ? "PASS" : (a.level === "INFO" ? "INFO" : (a.missingOk ? "ABSENT-SCOPE" : "FAIL")),
    hit,
  });
}

const fails = results.filter((r) => r.status === "FAIL" && r.level === "BLOCK");
const warns = results.filter((r) => r.status === "FAIL" && r.level === "WARN");
const absent = results.filter((r) => r.status === "ABSENT-SCOPE");

const lines = [];
lines.push("# AC anchor check — " + new Date().toISOString());
lines.push("dump: " + dir);
lines.push("guard bundle detected: " + (guardName ?? "NONE (marker detection failed)") +
  (guardFiles.length > 1 ? " (+" + (guardFiles.length - 1) + " more)" : ""));
lines.push("");
lines.push("| status | level | anchor | where | evidence |");
lines.push("|---|---|---|---|---|");
for (const r of results) {
  lines.push(`| ${r.status === "PASS" ? "ok" : r.status === "ABSENT-SCOPE" ? "n/a" : r.status === "FAIL" ? "FAIL" : "info"} | ${r.level} | \`${r.id}\` | ${r.hit ? "\`" + r.hit.file + "`@" + r.hit.at : r.scope} | ${(r.hit ? r.hit.sample : r.why).replace(/\|/g, "\\|").replace(/\n/g, " ")} |`);
}
lines.push("");
lines.push(`summary: ${results.filter((r) => r.status === "PASS").length} pass, ${warns.length} warn, ${fails.length} block, ${absent.length} match-chunk anchors absent`);
const report = lines.join("\n");

if (jsonOut) fs.writeFileSync(jsonOut, JSON.stringify({ guardName, results }, null, 2));
console.log(report);
if (fails.length) {
  console.error("\nBLOCK anchors missing: " + fails.map((f) => f.id).join(", "));
  console.error("=> do not ship a payload/guard patch built against this dump.");
  process.exit(1);
}