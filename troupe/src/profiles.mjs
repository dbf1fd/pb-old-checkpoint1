// Character profiles for Troupe (one markdown file per character).
// Frontmatter keys are simple `key: value` lines; body is the system prompt.
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';

export const PROFILES_DIR = path.resolve(import.meta.dirname, '..', 'profiles');

export function parseProfile(text) {
  const m = /^---\r?\n([\s\S]*?)\r?\n---\r?\n?([\s\S]*)$/.exec(text);
  if (!m) return { meta: {}, body: text.trim() };
  const meta = {};
  for (const line of m[1].split(/\r?\n/)) {
    const i = line.indexOf(':');
    if (i < 0) continue;
    const key = line.slice(0, i).trim();
    let val = line.slice(i + 1).trim();
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1);
    }
    if (key) meta[key] = val;
  }
  return { meta, body: m[2].trim() };
}

export function loadProfiles(dir = PROFILES_DIR) {
  if (!fs.existsSync(dir)) return [];
  const out = [];
  for (const f of fs.readdirSync(dir).filter((f) => f.endsWith('.md')).sort()) {
    const name = f.replace(/\.md$/, '');
    const text = fs.readFileSync(path.join(dir, f), 'utf8');
    const { meta, body } = parseProfile(text);
    out.push({ name, meta, body });
  }
  return out;
}

export function loadProfile(name, dir = PROFILES_DIR) {
  const p = loadProfiles(dir).find((x) => x.name === name);
  if (!p) throw new Error(`unknown character: ${name}`);
  return p;
}

/** opencode agents directory: project / global config are both tried; global is authoritative. */
export function opencodeAgentsDir() {
  return process.env.TROUPE_OPENCODE_AGENTS || path.join(os.homedir(), '.config', 'opencode', 'agents');
}

/** Render one profile as an opencode agent markdown file. */
export function renderOpencodeAgent(profile) {
  const desc = profile.meta.description || `Troupe character ${profile.name}`;
  const color = profile.meta.color || '#00e5ff';
  return [
    '---',
    `description: ${desc}`,
    'mode: primary',
    `color: "${color}"`,
    '---',
    '',
    profile.body,
    '',
  ].join('\n');
}

export function installProfiles(log = console.log) {
  const dir = opencodeAgentsDir();
  fs.mkdirSync(dir, { recursive: true });
  const profiles = loadProfiles();
  for (const p of profiles) {
    const target = path.join(dir, `troupe-${p.name}.md`);
    fs.writeFileSync(target, renderOpencodeAgent(p), 'utf8');
    log(`installed ${path.basename(target)}`);
  }
  return profiles;
}

/** Env hint for hc run: TROUPE_HOME is the troupe directory. */
export const TROUPE_HOME = path.resolve(import.meta.dirname, '..');
