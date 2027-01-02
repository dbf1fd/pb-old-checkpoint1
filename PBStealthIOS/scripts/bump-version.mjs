// Single source of truth for the PBStealthIOS version is PBStealthIOS/project.yml:
//   MARKETING_VERSION (CFBundleShortVersionString) and CURRENT_PROJECT_VERSION (CFBundleVersion).
// The IPA build reads project.yml through XcodeGen, and pack-ios-payload.mjs stamps the
// same version/build into the signed payload runtime, so one bump updates both together.
//
// Usage:
//   node scripts/bump-version.mjs            # patch + build bump (default)
//   node scripts/bump-version.mjs minor      # minor + build bump
//   node scripts/bump-version.mjs major      # major + build bump
//   node scripts/bump-version.mjs build      # build number only
//   node scripts/bump-version.mjs set 1.9.0  # set version + build bump
import { readFileSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const projectPath = resolve(here, "..", "project.yml");
const src = readFileSync(projectPath, "utf8");
const verRe = /(^\s*MARKETING_VERSION:\s*")([^"]+)(")/m;
const buildRe = /(^\s*CURRENT_PROJECT_VERSION:\s*")([^"]+)(")/m;
const vm = verRe.exec(src);
const bm = buildRe.exec(src);
if (!vm || !bm) {
  console.error("project.yml: MARKETING_VERSION / CURRENT_PROJECT_VERSION not found");
  process.exit(1);
}

const oldVersion = vm[2];
const oldBuild = parseInt(bm[2], 10) || 0;
const args = process.argv.slice(2);
const cmd = String(args[0] || "patch").toLowerCase();
const parts = oldVersion.split(".").map((n) => parseInt(n, 10) || 0);
while (parts.length < 3) parts.push(0);

let nextVersion = oldVersion;
if (cmd === "set") {
  const v = String(args[1] || "").replace(/^v/i, "");
  if (!/^\d+(\.\d+){0,3}$/.test(v)) {
    console.error("usage: bump-version.mjs set <x.y.z>");
    process.exit(1);
  }
  nextVersion = v;
} else if (cmd === "major") {
  parts[0]++; parts[1] = 0; parts[2] = 0;
  nextVersion = parts.slice(0, 3).join(".");
} else if (cmd === "minor") {
  parts[1]++; parts[2] = 0;
  nextVersion = parts.slice(0, 3).join(".");
} else if (cmd === "patch" || cmd === "bump") {
  parts[2]++;
  nextVersion = parts.slice(0, 3).join(".");
} else if (cmd !== "build") {
  console.error("usage: bump-version.mjs [patch|minor|major|build|set <x.y.z>]");
  process.exit(1);
}
const nextBuild = oldBuild + 1;

let out = src
  .replace(verRe, (_m, a, _v, b) => a + nextVersion + b)
  .replace(buildRe, (_m, a, _v, b) => a + String(nextBuild) + b);
writeFileSync(projectPath, out, "utf8");
console.log(`PBStealthIOS version: ${oldVersion} (${oldBuild}) -> ${nextVersion} (${nextBuild})`);
console.log(`payload version: ${nextVersion}.${nextBuild}`);
