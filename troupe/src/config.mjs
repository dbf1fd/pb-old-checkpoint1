import fs from 'node:fs';
import path from 'node:path';
import { TROUPE_HOME } from './profiles.mjs';

export function loadConfig() {
  const file = path.join(TROUPE_HOME, 'config.json');
  let raw = {};
  try { raw = JSON.parse(fs.readFileSync(file, 'utf8')); } catch {}
  const cfg = {
    cwd: raw.cwd || '..',
    model: raw.model || 'opencode-go/deepseek-v4.1-flash',
    pollMs: raw.pollMs || 1200,
    maxHops: raw.maxHops ?? 4,
    opencode: raw.opencode || '',
  };
  cfg.cwd = path.resolve(TROUPE_HOME, cfg.cwd);
  return cfg;
}

export function resolveOpencode(cfg = loadConfig()) {
  if (process.env.TROUPE_OPENCODE) return process.env.TROUPE_OPENCODE;
  if (cfg.opencode) return cfg.opencode;
  const npmExe = path.join(process.env.APPDATA || '', 'npm', 'node_modules', '@opencode', 'cli', 'bin', 'opencode.exe');
  if (fs.existsSync(npmExe)) return npmExe;
  return 'opencode';
}
