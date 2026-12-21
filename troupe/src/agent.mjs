// Troupe agent daemon: one process per character, lives in a herdr terminal.
// Polls its herdr shared-doc inbox, runs the character's opencode agent headless,
// and routes the reply through the herdr bus.
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { loadProfile, loadProfiles, TROUPE_HOME } from './profiles.mjs';
import { loadConfig, resolveOpencode } from './config.mjs';
import { STATE_DIR, docGet, docUpdate, appendMessage, rpc, hcCli } from './bus.mjs';
import { memoryBlock } from './memory.mjs';

const name = process.argv[2];
if (!name) {
  console.error('usage: node agent.mjs <character>');
  process.exit(2);
}

const cfg = loadConfig();
const profile = loadProfile(name);
const allProfiles = loadProfiles();
const roster = allProfiles.map((p) => p.name);
const opencode = resolveOpencode(cfg);
const agentScript = path.join(TROUPE_HOME, 'src', 'agent.mjs');
const troupeCli = path.join(TROUPE_HOME, 'src', 'troupe.mjs');
const inboxName = `troupe.inbox.${name}`;
const outboxName = `troupe.outbox.${name}`;
const stateDir = path.join(STATE_DIR, 'agents');
const stateFile = path.join(stateDir, `${name}.json`);
const logFile = path.join(STATE_DIR, 'log.jsonl');
fs.mkdirSync(stateDir, { recursive: true });

let state = { sessionId: null };
try { state = { ...state, ...JSON.parse(fs.readFileSync(stateFile, 'utf8')) }; } catch {}
if (!state.sessionId) state.sessionId = `ses_troupe_${name}_${Date.now().toString(36)}`;
function saveState() { try { fs.writeFileSync(stateFile, JSON.stringify(state, null, 2), 'utf8'); } catch {} }
saveState();

const myTerm = process.env.HC_TERMINAL_ID || '';
function log(entry) {
  const e = { ts: new Date().toISOString(), agent: name, ...entry };
  try { fs.appendFileSync(logFile, JSON.stringify(e) + '\n', 'utf8'); } catch {}
  return e;
}
function setTermLabel(status) {
  if (!myTerm) return;
  try { hcCli(['label', myTerm, `troupe_agent=${name}`, `troupe_status=${status}`]); } catch {}
}
async function setRoster(status, extra = {}) {
  try {
    await docUpdate('troupe.roster', (cur) => {
      const r = cur && typeof cur === 'object' ? cur : {};
      r.agents = r.agents && typeof r.agents === 'object' ? r.agents : {};
      r.agents[name] = {
        ...(r.agents[name] || {}),
        character: name,
        description: profile.meta.description || '',
        role: profile.meta.role || '',
        model: cfg.model,
        sessionId: state.sessionId,
        terminal: myTerm || (r.agents[name] && r.agents[name].terminal) || '',
        status,
        updated: Date.now(),
        ...extra,
      };
      return r;
    });
  } catch (e) { log({ type: 'error', where: 'roster', error: String(e.message || e) }); }
}

const progressDir = path.join(STATE_DIR, 'progress');
fs.mkdirSync(progressDir, { recursive: true });
const progressFile = path.join(progressDir, `${name}.json`);
let lastProgressAt = 0;
function writeProgress(obj, force = false) {
  const now = Date.now();
  if (!force && now - lastProgressAt < 220) return;
  lastProgressAt = now;
  try { fs.writeFileSync(progressFile, JSON.stringify({ agent: name, ts: now, ...obj }), 'utf8'); } catch {}
}

function runOpencode(msgId, prompt, timeoutMs = 300000) {
  return new Promise((resolve) => {
    const args = [
      'run',
      '--agent', `troupe-${name}`,
      '--session', state.sessionId,
      '--format', 'json',
      '--title', `troupe:${name}`,
    ];
    if (cfg.model) args.push('--model', cfg.model);
    args.push('--', prompt);
    const startedAt = Date.now();
    const child = spawn(opencode, args, { cwd: cfg.cwd, windowsHide: true, stdio: ['ignore', 'pipe', 'pipe'], env: { ...process.env, TROUPE_AGENT: name } });
    let buf = '';
    let err = '';
    let timedOut = false;
    const texts = [];
    let usage = null;
    let errMsg = null;
    let steps = 0;
    let stateName = 'starting';
    writeProgress({ msgId, state: stateName, steps, chars: 0, text: '', startedAt }, true);
    const timer = setTimeout(() => { timedOut = true; try { child.kill(); } catch {} }, timeoutMs);
    const handleLine = (line) => {
      const s = line.trim();
      if (!s.startsWith('{')) return;
      let ev;
      try { ev = JSON.parse(s); } catch { return; }
      if (ev.type === 'step_start') {
        steps++;
        stateName = 'thinking';
        writeProgress({ msgId, state: stateName, steps, chars: texts.join('').length, text: texts.join('').slice(-240), startedAt });
      } else if (ev.type === 'text' && ev.part && typeof ev.part.text === 'string') {
        texts.push(ev.part.text);
        stateName = 'writing';
        writeProgress({ msgId, state: stateName, steps, chars: texts.join('').length, text: texts.join('').slice(-400), startedAt });
      } else if (ev.type === 'reasoning' && ev.part && typeof ev.part.text === 'string') {
        stateName = 'reasoning';
        writeProgress({ msgId, state: stateName, steps, chars: texts.join('').length, reasoning: String(ev.part.text).slice(-240), startedAt });
      } else if (ev.type === 'tool' || (ev.part && ev.part.type === 'tool')) {
        stateName = 'tool';
        writeProgress({ msgId, state: stateName, steps, chars: texts.join('').length, text: texts.join('').slice(-240), startedAt });
      } else if (ev.type === 'step_finish' && ev.part) {
        usage = { cost: ev.part.cost ?? 0, tokens: ev.part.tokens || null };
        writeProgress({ msgId, state: stateName, steps, chars: texts.join('').length, tokens: usage.tokens, cost: usage.cost, startedAt });
      } else if (ev.type === 'error') {
        errMsg = (ev.error && (ev.error.message || ev.error.type)) || 'opencode error';
      }
    };
    child.stdout.on('data', (d) => {
      buf += d.toString('utf8');
      let i;
      while ((i = buf.indexOf('\n')) >= 0) {
        const line = buf.slice(0, i);
        buf = buf.slice(i + 1);
        handleLine(line);
      }
    });
    child.stderr.on('data', (d) => { err += d.toString('utf8'); });
    child.on('error', (e) => {
      clearTimeout(timer);
      writeProgress({ msgId, state: 'error', error: String(e.message || e), startedAt }, true);
      resolve({ text: '', error: String(e.message || e), usage: null, exit: -1 });
    });
    child.on('close', (code) => {
      clearTimeout(timer);
      if (buf.trim()) handleLine(buf);
      let text = texts.join('').trim();
      if (!text && errMsg) text = '';
      const error = timedOut ? 'timeout' : errMsg || (code ? (err.trim() || `exit ${code}`) : null);
      writeProgress({ msgId, state: error ? 'error' : 'done', error, steps, chars: text.length, tokens: usage?.tokens || null, cost: usage?.cost ?? null, ms: Date.now() - startedAt, startedAt }, true);
      resolve({ text, error, usage, exit: code });
    });
  });
}

async function buildPrompt(msg) {
  const mates = roster.filter((r) => r !== name).join(', ');
  const mem = await memoryBlock();
  const troupeLines = allProfiles.map((p) => {
    const role = p.meta.role || 'troupe member';
    const desc = p.meta.description || '';
    return `- ${p.name}${p.name === name ? ' (YOU)' : ''} — ${role}: ${desc}`;
  });
  return [
    `TROUPE MESSAGE`,
    `from: ${msg.from}`,
    `to: ${msg.to}`,
    `hops: ${msg.hops ?? 0}`,
    `your session id: ${state.sessionId}`,
    ``,
    msg.text,
    ``,
    `---`,
    `YOUR TROUPE (who is in the team and what each one does):`,
    ...troupeLines,
    `---`,
    mem,
    `---`,
    `You are "${name}" (${profile.meta.role || 'troupe member'}). Teammates: ${mates}.`,
    `Shell tools:`,
    `- message a teammate: node "${troupeCli}" send <teammate> "<message>"`,
    `- save a durable shared fact: node "${troupeCli}" memory set <key> "<fact>" (or memory add "<fact>" --tag <tag>)`,
    `- look up shared memory: node "${troupeCli}" memory search "<query>"`,
    `- see the full roster: node "${troupeCli}" roster`,
    `Your visible reply to this message is delivered back to "${msg.from}" automatically.`,
  ].join('\n');
}

async function processMessage(msg) {
  log({ type: 'recv', id: msg.id, from: msg.from, text: msg.text, hops: msg.hops ?? 0 });
  setTimeout(() => { setTermLabel('working'); }, 0);
  docUpdate('troupe.roster', (cur) => {
    const r = cur && typeof cur === 'object' ? cur : {};
    r.agents = r.agents || {};
    r.agents[name] = { ...(r.agents[name] || {}), status: 'working', updated: Date.now() };
    return r;
  }).catch(() => {});
  const prompt = await buildPrompt(msg);
  const res = await runOpencode(msg.id, prompt);
  const reply = res.text || (res.error ? `[${name} error: ${res.error}]` : `[${name}: no reply]`);
  log({ type: 'reply', id: msg.id, to: msg.from, text: reply, error: res.error || null, usage: res.usage, exit: res.exit });
  try {
    await docUpdate(outboxName, (cur) => {
      const list = Array.isArray(cur) ? cur : [];
      list.push({ id: msg.id, from: name, to: msg.from, text: reply, ts: Date.now(), error: res.error || null });
      return list.length > 100 ? list.slice(-100) : list;
    });
  } catch {}
  const hops = (msg.hops ?? 0) + 1;
  const isReply = (msg.kind || 'message') === 'reply';
  if (!isReply && msg.from && msg.from !== 'human' && roster.includes(msg.from)) {
    if (hops <= cfg.maxHops) {
      try {
        await appendMessage(`troupe.inbox.${msg.from}`, {
          id: `m_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`,
          from: name,
          to: msg.from,
          text: reply,
          ts: Date.now(),
          hops,
          kind: 'reply',
          consumed: false,
        });
      } catch (e) { log({ type: 'error', where: 'route', error: String(e.message || e) }); }
    } else {
      log({ type: 'hop-limit', dropped: { from: name, to: msg.from, hops } });
    }
  }
  setTermLabel('idle');
  docUpdate('troupe.roster', (cur) => {
    const r = cur && typeof cur === 'object' ? cur : {};
    r.agents = r.agents || {};
    r.agents[name] = { ...(r.agents[name] || {}), status: 'idle', updated: Date.now() };
    return r;
  }).catch(() => {});
}

async function markConsumed(msgId) {
  await docUpdate(inboxName, (cur) => {
    if (!Array.isArray(cur)) return cur;
    const m = cur.find((x) => x.id === msgId);
    if (!m || m.consumed) return undefined; // nothing to change
    m.consumed = true;
    m.consumedAt = Date.now();
    return cur;
  });
}

let stopping = false;
process.on('SIGINT', () => { stopping = true; process.exit(0); });
process.on('SIGTERM', () => { stopping = true; process.exit(0); });

log({ type: 'boot', pid: process.pid, terminal: myTerm, sessionId: state.sessionId, model: cfg.model });
setTermLabel('idle');
await setRoster('idle');
// brief self-introduction broadcast (once per agent state)
(async () => {
  try {
    const hi = await docGet('troupe.hello');
    const v = hi.value && typeof hi.value === 'object' ? hi.value : {};
    if (!v[name]) {
      await docUpdate('troupe.hello', (cur) => {
        const o = cur && typeof cur === 'object' ? cur : {};
        o[name] = { pid: process.pid, ts: Date.now(), terminal: myTerm };
        return o;
      });
    }
  } catch {}
})();

while (!stopping) {
  try {
    const { msgs } = await docGet(inboxName).then((r) => ({ msgs: Array.isArray(r.value) ? r.value : [] }));
    const next = msgs.find((m) => m && !m.consumed);
    if (next) {
      try {
        await processMessage(next);
      } finally {
        // mark consumed only after processing: a crash mid-run replays instead of losing the message
        await markConsumed(next.id).catch(() => {});
      }
      continue;
    }
  } catch (e) {
    log({ type: 'error', where: 'poll', error: String(e.message || e) });
  }
  await new Promise((r) => setTimeout(r, cfg.pollMs));
}
