// Shared core memory for Troupe: one herdr doc every character reads and writes.
import fs from 'node:fs';
import path from 'node:path';
import { STATE_DIR, docUpdate, docGet } from './bus.mjs';

export const MEMORY_DOC = 'troupe.memory';
const MIRROR_DIR = path.resolve(import.meta.dirname, '..', 'memory');
const MIRROR_FILE = path.join(MIRROR_DIR, 'CORE.md');
const MAX_ENTRIES = 200;

function normalize(cur) {
  const m = cur && typeof cur === 'object' ? cur : {};
  if (!Array.isArray(m.entries)) m.entries = [];
  return m;
}

function mirror(mem) {
  try {
    fs.mkdirSync(MIRROR_DIR, { recursive: true });
    const lines = ['# Troupe Shared Core Memory', '', `Updated: ${new Date().toISOString()}`, ''];
    for (const e of mem.entries) {
      const tag = e.tag ? ` \`${e.tag}\`` : '';
      lines.push(`- **${e.key}**${tag} — ${String(e.text).replace(/\n/g, ' ')}  _(${e.author || '?'}, ${new Date(e.ts).toISOString().slice(0, 16).replace('T', ' ')})_`);
    }
    fs.writeFileSync(MIRROR_FILE, lines.join('\n') + '\n', 'utf8');
  } catch {}
}

export async function memoryRead() {
  const cur = await docGet(MEMORY_DOC);
  return normalize(cur.value);
}

export async function memorySet(key, text, author = 'human', tag = '') {
  const k = String(key).replace(/[^a-zA-Z0-9._-]/g, '_').slice(0, 48) || `fact-${Date.now().toString(36)}`;
  const out = await docUpdate(MEMORY_DOC, (cur) => {
    const m = normalize(cur);
    const now = Date.now();
    const existing = m.entries.find((e) => e.key === k);
    if (existing) { existing.text = String(text); existing.author = author; existing.ts = now; if (tag) existing.tag = tag; }
    else m.entries.push({ key: k, text: String(text), author, ts: now, tag });
    if (m.entries.length > MAX_ENTRIES) m.entries = m.entries.slice(-MAX_ENTRIES);
    m.updatedAt = now;
    return m;
  });
  mirror(normalize(out.value));
  return k;
}

export async function memoryAdd(text, author = 'human', tag = '') {
  const key = `note-${new Date().toISOString().slice(0, 10)}-${Date.now().toString(36)}`;
  return memorySet(key, text, author, tag);
}

export async function memoryRemove(key) {
  let removed = false;
  const out = await docUpdate(MEMORY_DOC, (cur) => {
    const m = normalize(cur);
    const before = m.entries.length;
    m.entries = m.entries.filter((e) => e.key !== key);
    removed = m.entries.length !== before;
    if (!removed) return undefined;
    m.updatedAt = Date.now();
    return m;
  });
  if (removed) mirror(normalize(out.value));
  return removed;
}

export function memorySearch(mem, q) {
  const needle = String(q || '').toLowerCase();
  if (!needle) return mem.entries;
  return mem.entries.filter((e) => `${e.key} ${e.text} ${e.tag || ''} ${e.author || ''}`.toLowerCase().includes(needle));
}

/** Render the memory block injected into every character prompt (bounded size). */
export async function memoryBlock(maxChars = 3200) {
  try {
    const mem = await memoryRead();
    if (!mem.entries.length) return 'SHARED CORE MEMORY (troupe): (empty — save durable facts with `troupe memory set <key> "<fact>"`)';
    const lines = ['SHARED CORE MEMORY (troupe) — visible to every character:'];
    let budget = maxChars;
    const ordered = [...mem.entries].sort((a, b) => (b.ts || 0) - (a.ts || 0));
    for (const e of ordered) {
      const tag = e.tag ? ` [${e.tag}]` : '';
      const line = `- ${e.key}${tag}: ${String(e.text).replace(/\r?\n/g, ' ').slice(0, 400)} (${e.author || '?'})`;
      if (line.length > budget) break;
      budget -= line.length + 1;
      lines.push(line);
    }
    if (ordered.length > lines.length - 1) lines.push(`... (${ordered.length - (lines.length - 1)} older entries — search with troupe memory search "<query>")`);
    return lines.join('\n');
  } catch (e) {
    return `SHARED CORE MEMORY unavailable: ${e.message || e}`;
  }
}
