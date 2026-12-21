// herdr-core (hc) JSON-RPC client + shared-doc bus helpers.
import { spawn, spawnSync } from 'node:child_process';
import path from 'node:path';
import os from 'node:os';

export const HC =
  process.env.TROUPE_HC ||
  path.join(process.env.LOCALAPPDATA || '', 'Programs', 'herdr-core', 'hc.exe');

export const STATE_DIR = path.resolve(process.env.TROUPE_STATE || path.join(import.meta.dirname, '..', 'state'));

/** One request over `hc connect` (JSON line in, JSON line out). */
export function rpc(method, params = {}, timeoutMs = 15000) {
  return new Promise((resolve, reject) => {
    const child = spawn(HC, ['connect'], { windowsHide: true });
    let buf = '';
    let err = '';
    let done = false;
    const finish = (fn, val) => {
      if (done) return;
      done = true;
      clearTimeout(timer);
      try { child.kill(); } catch {}
      fn(val);
    };
    const tryParse = (raw) => {
      const line = raw.split(/\r?\n/).find((l) => l.trim().startsWith('{'));
      if (!line) return null;
      try { return JSON.parse(line); } catch { return null; }
    };
    const timer = setTimeout(() => finish(reject, new Error(`hc connect timeout: ${method}`)), timeoutMs);
    child.on('error', (e) => finish(reject, e));
    child.stdout.on('data', (d) => {
      buf += d.toString('utf8');
      const msg = tryParse(buf);
      if (!msg) return;
      if (msg.error) finish(reject, Object.assign(new Error(msg.error.message || 'rpc error'), { rpc: msg.error }));
      else finish(resolve, msg.result);
    });
    child.stderr.on('data', (d) => { err += d.toString('utf8'); });
    child.on('close', () => {
      if (done) return;
      const msg = tryParse(buf);
      if (msg && !msg.error) return finish(resolve, msg.result);
      finish(reject, new Error(`hc connect closed: ${err.trim() || buf.trim() || method}`));
    });
    try {
      child.stdin.write(JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }) + '\n');
    } catch (e) { finish(reject, e); }
  });
}

/** Run the hc CLI (for run/kill/label/ls); returns parsed JSON when possible. */
export function hcCli(args, timeoutMs = 20000) {
  const r = spawnSync(HC, args, { encoding: 'utf8', timeout: timeoutMs, windowsHide: true });
  const out = (r.stdout || '').trim();
  const err = (r.stderr || '').trim();
  if (r.status !== 0) throw new Error(`hc ${args[0]} failed: ${err || out || r.error}`);
  try { return JSON.parse(out); } catch { return out; }
}

export async function docGet(name) {
  return rpc('doc.get', { name });
}

export async function docSet(name, value, version) {
  return rpc('doc.set', { name, value, version });
}

/** Read-modify-write with optimistic concurrency retries. */
export async function docUpdate(name, mutate, retries = 12) {
  for (let i = 0; i < retries; i++) {
    const cur = await docGet(name);
    const base = cur.value ?? null;
    const next = mutate(base);
    if (next === undefined) return cur;
    try {
      const r = await docSet(name, next, cur.version);
      return { value: next, version: r.version };
    } catch (e) {
      const kind = e?.rpc?.data?.kind;
      if (kind === 'conflict' && i < retries - 1) {
        await new Promise((r2) => setTimeout(r2, 40 + i * 40));
        continue;
      }
      throw e;
    }
  }
  throw new Error(`docUpdate ${name}: too many conflicts`);
}

export async function appendMessage(inboxName, message) {
  return docUpdate(inboxName, (cur) => {
    const list = Array.isArray(cur) ? cur : [];
    list.push(message);
    return list.length > 200 ? list.slice(-200) : list;
  });
}

export async function readMessages(docName) {
  const cur = await docGet(docName);
  return { version: cur.version, msgs: Array.isArray(cur.value) ? cur.value : [] };
}
