// Enumerate every Symbol.for("pb.attest") registration in a shootingpoint.xyz
// bundle dump and cross-check the identifiers that the iOS/Android payloads hook
// against those lists. Attestation (opcode 9097 Prove/Locate/Dump -> 9098) hashes
// Function.prototype.toString of every listed reference, so a patch or hook that
// lands inside one of them changes a digest the server can compare.
//
// usage: node scripts/ac-attest-inventory.mjs [bundleDir] [--json out.json] [--markdown out.md]
import fs from "node:fs";
import path from "node:path";

const argv = process.argv.slice(2);
const dirArg = argv.find((a) => !a.startsWith("--") && !isValue(argv, a));
const dir = dirArg ?? "dump-shootingpoint/resources/shootingpoint.xyz/bundle";
const jsonOut = flag("--json");
const mdOut = flag("--markdown");

// Property/method names the payloads touch on live game objects. Each entry is
// checked twice: (1) does the string exist in this dump at all, (2) does it occur
// inside the source text of an attested function (=> digest-visible if we patch it).
const HOOK_TARGETS = [
  "addLook", "addRecoil", "pbWeapons", "syncCamera", "aimRay", "recoilPitch",
  "recoilYaw", "xhPrev", "xhCur", "switchTotal", "reloadTime", "changeTimeOf",
  "onRecoil", "onFire", "onHit", "fastReload", "updateCamera", "updateMatrixWorld",
  "setBaseFov", "cameraShake", "dispose", "reportDevice", "localDevice",
];
// Storage / wire anchors used by the bypass layer.
const STRING_ANCHORS = [
  'pb.attest', "sendCheatSelfReport", "cheatReportBody", "patchedNatives",
  "ClientSentinel", "GuardBeatTimer", "guardProbes", "=9007", "=9097", "=9098",
  "=9003", "=9096", "new Set([3,4,10,18])", "pbweb.mac", "pbweb_bid",
  "pb.room.noMouseSeen.v1", "pb.room.pcInput", "-65535", '(pointer: fine)',
];

const SET_RE = /Symbol\.for\("pb\.attest"\)[\s\S]{0,24}\.set\("([^"]+)",\[([^\]]*)\]\)/g;

const files = fs.readdirSync(dir).filter((f) => f.endsWith(".js"));
const regs = [];
const src = {};
for (const f of files) {
  const text = fs.readFileSync(path.join(dir, f), "utf8");
  src[f] = text;
  SET_RE.lastIndex = 0;
  let m;
  while ((m = SET_RE.exec(text))) {
    regs.push({ file: f, key: m[1], ids: m[2].split(",").map((s) => s.trim()).filter(Boolean) });
  }
}

const out = {
  generated: new Date().toISOString(),
  dir,
  bundles: files.length,
  registrations: regs.length,
  attestedRefs: regs.reduce((a, r) => a + r.ids.length, 0),
  selfPathMismatch: regs.filter((r) => r.key !== "bundle/" + r.file).map((r) => [r.file, r.key]),
  perBundle: [],
  hooks: [],
  anchors: STRING_ANCHORS.map((a) => ({ anchor: a, bundles: files.filter((f) => src[f].includes(a)) })),
};

function isValue(list, a) {
  return ["--json", "--markdown"].includes(list[list.indexOf(a) - 1]);
}
function flag(name) {
  const i = argv.indexOf(name);
  return i >= 0 ? argv[i + 1] : null;
}

// Definition spans (function / class / const-arrow) for the listed identifiers.
// Built once per bundle, then reused for every hook target.
function spansFor(text, ids) {
  const out = [];
  for (const id of ids) {
    const esc = id.replace(/\$/g, "\\$");
    const res = [
      new RegExp(`function\\s+${esc}\\s*\\(`, "g"),
      new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*(?:async\\s*)?(?:function\\b|\\(|[A-Za-z_$][\\w$]*\\s*=>)`, "g"),
      new RegExp(`class\\s+${esc}\\b`, "g"),
      new RegExp(`(?:const|let|var)\\s+${esc}\\s*=\\s*class\\b`, "g"),
    ];
    for (const re of res) {
      let m;
      while ((m = re.exec(text))) {
        const open = text.indexOf("{", m.index);
        if (open < 0) continue;
        let depth = 0, quote = "";
        for (let i = open; i < text.length; i++) {
          const c = text[i];
          if (quote) { if (c === "\\") i++; else if (c === quote) quote = ""; continue; }
          if (c === '"' || c === "'" || c === "`") { quote = c; continue; }
          if (c === "{") depth++;
          else if (c === "}") {
            depth--;
            if (depth === 0) {
              out.push({ id, start: m.index, end: i, kind: /^class/.test(text.slice(m.index, m.index + 12)) ? "class" : "fn" });
              break;
            }
          }
        }
        if (re.lastIndex > open) re.lastIndex = open + 1;
      }
    }
  }
  return out;
}

const spanIndex = new Map();
for (const r of regs) {
  if (!spanIndex.has(r.file)) spanIndex.set(r.file, spansFor(src[r.file], r.ids));
  r.spans = spanIndex.get(r.file);
}

out.perBundle = regs
  .slice()
  .sort((a, b) => b.ids.length - a.ids.length)
  .map((r) => {
    const sp = r.spans || [];
    return {
      file: r.file, attested: r.ids.length, resolved: sp.length,
      classes: sp.filter((x) => x.kind === "class").length,
    };
  });

/* For every payload hook target: is the name present at all, and does it occur
   inside the source of an attested reference (=> the attestation digest covers the
   code we hook, so patching that bundle would break 9098 and a path-based 9097
   Dump resolves our replacement instead of the original). */
out.hooks = HOOK_TARGETS.map((target) => {
  const bundles = [];
  const attestedHits = new Set();
  for (const f of files) {
    const text = src[f];
    if (!text.includes(target)) continue;
    bundles.push(f);
    const sp = spanIndex.get(f) || [];
    let i = -1;
    while ((i = text.indexOf(target, i + 1)) >= 0) {
      for (const s of sp) if (i >= s.start && i <= s.end) attestedHits.add(`${f}:${s.id}`);
    }
  }
  return { target, inDump: bundles.length > 0, bundles: bundles.slice(0, 6), attestedHits: [...attestedHits].slice(0, 12), attestedHitCount: attestedHits.size };
});const text = JSON.stringify(out, null, 2);
if (jsonOut) fs.writeFileSync(jsonOut, text);

const lines = [];
lines.push("# pb.attest inventory — generated by scripts/ac-attest-inventory.mjs");
lines.push("");
lines.push(`- dump: \`${out.dir}\``);
lines.push(`- bundles: ${out.bundles}, registrations: ${out.registrations}, attested references: ${out.attestedRefs}`);
lines.push(`- self-path key equals \`bundle/<filename>\` in every bundle: ${out.selfPathMismatch.length ? "NO — " + JSON.stringify(out.selfPathMismatch) : "yes"}`);
lines.push("");
lines.push("## Attested reference count per bundle (top 25)");
lines.push("");
lines.push("| bundle | attested refs | resolved defs | of which classes |");
lines.push("|---|---|---|---|");
for (const p of out.perBundle.slice(0, 25)) {
  lines.push(`| \`${p.file}\` | ${p.attested} | ${p.resolved} | ${p.classes} |`);
}lines.push("");
lines.push("## Hook targets vs attestation");
lines.push("");
lines.push("| target | present in dump | bundles | inside attested fn |");
lines.push("|---|---|---|---|");
for (const h of out.hooks) {
  const where = h.inDump ? h.bundles.map((b) => "`" + b + "`").join(", ") : "**ABSENT**";
  lines.push(`| \`${h.target}\` | ${h.inDump ? "yes" : "no"} | ${where} | ${h.attestedHitCount ? h.attestedHitCount + " → " + h.attestedHits.join(", ") : "none"}`);
}
lines.push("");
lines.push("## String / opcode anchors");
lines.push("");
lines.push("| anchor | bundles |");
lines.push("|---|---|");
for (const a of out.anchors) {
  lines.push(`| \`${a.anchor}\` | ${a.bundles.length ? a.bundles.slice(0, 5).map((b) => "`" + b + "`").join(", ") + (a.bundles.length > 5 ? " +" + (a.bundles.length - 5) : "") : "**MISSING**"} |`);
}
lines.push("");
lines.push("> Note: `addLook`/`pbWeapons`/`recoilPitch`/`switchTotal` live in the match chunk, which is");
lines.push("> not part of a lobby dump. Re-run against a dump taken **inside an active match**");
lines.push("> (`node dump-shootingpoint/_cdp-dump.mjs`) before trusting the ABSENT rows.");
const md = lines.join("\n");
if (mdOut) fs.writeFileSync(mdOut, md);
if (!jsonOut && !mdOut) console.log(md);
else console.log(md);
