#!/usr/bin/env node
// Troupe — character-based CLI agent harness on herdr-core.
import fs from 'node:fs';
import path from 'node:path';
import readline from 'node:readline';
import { loadProfiles, loadProfile, installProfiles, TROUPE_HOME } from './profiles.mjs';
import { loadConfig, resolveOpencode } from './config.mjs';
import { STATE_DIR, docUpdate, appendMessage, docGet, hcCli, HC } from './bus.mjs';
import { memoryRead, memorySet, memoryAdd, memoryRemove, memorySearch } from './memory.mjs';

const cfg = loadConfig();
const agentScript = path.join(TROUPE_HOME, 'src', 'agent.mjs');
const logFile = path.join(STATE_DIR, 'log.jsonl');

const cmds = { install, up, down, send, say, status, log, inbox, outbox, last, doctor, selftest, chat, sessions, session, memory, roster, help };
const [cmd = 'help', ...args] = process.argv.slice(2);

function help() {
  console.log(`Troupe — character agents on herdr-core

usage:
  troupe install                 install character profiles into opencode agents dir
  troupe up [--only a,b]         start agent daemons in herdr terminals
  troupe down                    stop troupe terminals
  troupe say <character> <text>  message a character as the human
  troupe send <character> <text> message from $TROUPE_AGENT (or human)
  troupe status                  roster + pending inbox + terminals
  troupe inbox <character>       show inbox messages
  troupe outbox <character>      show replies produced by a character
  troupe last <character>        last reply text
  troupe log [n]                 tail transcript (default 20)
  troupe doctor                  check hc/opencode/profiles
  troupe selftest [character]    end-to-end check: send a nonce, wait for the reply (~30-90 s)
  troupe chat <character>        interactive REPL: type a message, get the character's reply inline
                                 (/exit, /log, /who)
  troupe sessions                list each character's persistent opencode session id
  troupe session <character>     print only that character's session id (script-friendly)
  troupe roster                  who is in the team: character, role, duty, status
  troupe memory list|search|set|add|rm|dump
                                 shared core memory visible to every character
                                 e.g. memory set kickoff "scope: transport lanes only"
                                      memory add "content.js handshake timeout is 1500ms" --tag fable
                                      memory search timeout`);
}

function parseOpts(argv) {
  const pos = [];
  const opts = {};
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--only' || a === '--cwd' || a === '--model') { opts[a.slice(2)] = argv[++i]; }
    else if (a.startsWith('--')) opts[a.slice(2)] = true;
    else pos.push(a);
  }
  return { pos, opts };
}

function rpcErrorText(e) { return e?.rpc?.message || e?.message || String(e); }

function install() {
  const profiles = installProfiles();
  console.log(`${profiles.length} character(s) installed -> ${resolveOpencode(cfg)}`);
}

async function syncRosterMemory() {
  const profiles = loadProfiles();
  for (const p of profiles) {
    const role = p.meta.role || 'troupe member';
    const desc = p.meta.description || '';
    try { await memorySet(`team-${p.name}`, `${role} — ${desc}`, 'roster', 'team'); } catch {}
  }
}

async function roster() {
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  const profiles = loadProfiles();
  for (const p of profiles) {
    const a = roster?.agents?.[p.name] || {};
    console.log(`${p.name} — ${p.meta.role || 'troupe member'} — ${a.status || 'down'}`);
    console.log(`  ${p.meta.description || ''}`);
    console.log(`  session ${a.sessionId || readSessionFile(p.name) || '(none)'}  terminal ${a.terminal || '-'}`);
  }
}

async function up() {
  const { opts } = parseOpts(args);
  const all = loadProfiles();
  const only = opts.only ? String(opts.only).split(',').map((s) => s.trim()).filter(Boolean) : null;
  const wanted = only ? all.filter((p) => only.includes(p.name)) : all;
  if (!wanted.length) { console.error('no matching characters'); process.exit(1); }
  // ensure agents installed so opencode knows the characters
  installProfiles(() => {});
  // keep the shared core memory aware of who is in the troupe and each duty
  await syncRosterMemory().catch(() => {});
  for (const p of wanted) {
    try {
      const res = hcCli(['run', '--json', '--bg', '--no-parent', '--outlive-parent',
        '--name', `troupe-${p.name}`, '--cwd', cfg.cwd,
        '--label', `troupe_agent=${p.name}`, '--label', 'troupe_status=starting',
        '--', process.execPath, agentScript, p.name]);
      const term = res?.address || res?.terminal?.address || res?.pane || '';
      console.log(`up  ${p.name.padEnd(10)} terminal=${term || '?'}  ${p.meta.description || ''}`);
    } catch (e) {
      console.error(`up  ${p.name}: ${rpcErrorText(e)}`);
    }
  }
}

async function down() {
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  const agents = roster?.agents || {};
  for (const [name, a] of Object.entries(agents)) {
    if (a.terminal) {
      try { hcCli(['kill', a.terminal]); console.log(`down ${name} (${a.terminal})`); }
      catch (e) { console.log(`down ${name}: ${rpcErrorText(e)}`); }
    }
  }
  try {
    await docUpdate('troupe.roster', (cur) => {
      const r = cur && typeof cur === 'object' ? cur : { agents: {} };
      r.agents = r.agents || {};
      for (const n of Object.keys(r.agents)) r.agents[n].status = 'stopped';
      return r;
    });
  } catch {}
}

async function sendFrom(from) {
  const { pos } = parseOpts(args);
  const to = pos.shift();
  const text = pos.join(' ');
  if (!to || !text) { console.error('usage: troupe send <character> <text>'); process.exit(1); }
  const names = loadProfiles().map((p) => p.name);
  if (!names.includes(to)) { console.error(`unknown character: ${to} (have: ${names.join(', ')})`); process.exit(1); }
  const msg = {
    id: `m_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`,
    from, to, text, ts: Date.now(), hops: 0, kind: 'message', consumed: false,
  };
  await appendMessage(`troupe.inbox.${to}`, msg);
  console.log(`queued ${msg.id} ${from} -> ${to}`);
}

function send() { return sendFrom(process.env.TROUPE_AGENT || 'human'); }
function say() { return sendFrom('human'); }

async function status() {
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch (e) { console.error('roster error:', rpcErrorText(e)); }
  let terms = [];
  try { const r = hcCli(['ls', '--all']); terms = r?.terminals || []; } catch {}
  const agents = roster?.agents || {};
  const profiles = loadProfiles();
  console.log('CHARACTER   ROLE                        TERMINAL  STATUS     PENDING  MODEL');
  for (const p of profiles) {
    const a = agents[p.name] || {};
    let pending = 0;
    try {
      const v = (await docGet(`troupe.inbox.${p.name}`)).value;
      pending = Array.isArray(v) ? v.filter((m) => m && !m.consumed).length : 0;
    } catch {}
    const term = a.terminal || '';
    let live = '';
    if (term) {
      const t = terms.find((x) => x.address === term);
      live = t ? t.state : 'gone';
    }
    const st = (a.status || (live === 'live' ? '?' : 'down')) + (live ? `/${live}` : '');
    console.log(
      `${p.name.padEnd(11)} ${String(a.role || p.meta.role || '').padEnd(27)} ${String(term).padEnd(9)} ${st.padEnd(10)} ${String(pending).padEnd(8)} ${a.model || p.meta.model || cfg.model}`
    );
  }
}

function log() {
  const n = Number(args[0]) || 20;
  if (!fs.existsSync(logFile)) { console.log('(no log yet)'); return; }
  const lines = fs.readFileSync(logFile, 'utf8').trim().split(/\r?\n/).filter(Boolean).slice(-n);
  for (const line of lines) {
    try {
      const e = JSON.parse(line);
      const t = (e.ts || '').slice(11, 19);
      if (e.type === 'recv') console.log(`${t} <- ${e.agent} from ${e.from}: ${String(e.text).slice(0, 120)}`);
      else if (e.type === 'reply') console.log(`${t} -> ${e.agent} to ${e.to}: ${String(e.text).slice(0, 200)}`);
      else console.log(`${t}    ${e.agent}: ${line.slice(0, 200)}`);
    } catch { console.log(line); }
  }
}

async function inbox() {
  const name = args[0];
  if (!name) { console.error('usage: troupe inbox <character>'); process.exit(1); }
  const v = (await docGet(`troupe.inbox.${name}`)).value;
  const msgs = Array.isArray(v) ? v : [];
  if (!msgs.length) { console.log('(empty)'); return; }
  for (const m of msgs) {
    console.log(`${m.consumed ? 'read ' : 'NEW  '} ${m.id} ${m.from} -> ${m.to} hops=${m.hops ?? 0}: ${String(m.text).replace(/\s+/g, ' ').slice(0, 300)}`);
  }
}

async function outbox() {
  const name = args[0];
  if (!name) { console.error('usage: troupe outbox <character>'); process.exit(1); }
  const v = (await docGet(`troupe.outbox.${name}`)).value;
  const msgs = Array.isArray(v) ? v : [];
  if (!msgs.length) { console.log('(empty)'); return; }
  for (const m of msgs) console.log(`--- ${m.id} to ${m.to}${m.error ? ' ERROR=' + m.error : ''}\n${m.text}\n`);
}

async function last() {
  const name = args[0];
  if (!name) { console.error('usage: troupe last <character>'); process.exit(1); }
  const v = (await docGet(`troupe.outbox.${name}`)).value;
  const msgs = Array.isArray(v) ? v : [];
  if (!msgs.length) { console.log('(no replies yet)'); return; }
  console.log(msgs[msgs.length - 1].text);
}

async function selftest() {
  const { pos, opts } = parseOpts(args);
  const name = pos[0] || 'ledger';
  const timeoutSec = Number(opts.timeout) || 120;
  const profiles = loadProfiles();
  if (!profiles.some((p) => p.name === name)) { console.error(`unknown character: ${name}`); process.exit(1); }
  let ok = true;
  // 1. bus
  try { await docGet('troupe.hello'); console.log('ok   herdr doc bus'); }
  catch (e) { console.log('FAIL herdr doc bus:', rpcErrorText(e)); ok = false; }
  // 2. agent live?
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  const term = roster?.agents?.[name]?.terminal;
  let terms = [];
  try { terms = hcCli(['ls', '--all'])?.terminals || []; } catch {}
  const live = term && terms.find((t) => t.address === term && t.state === 'live');
  if (!live) { console.log(`FAIL ${name} is not live in herdr (run: troupe up --only ${name})`); process.exit(1); }
  console.log(`ok   ${name} live in herdr terminal ${term}`);
  // 3. round trip
  const nonce = `OK-${Math.random().toString(36).slice(2, 6).toUpperCase()}`;
  const msg = {
    id: `m_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`,
    from: 'human', to: name, text: `Reply with exactly one line: ${nonce}`, ts: Date.now(),
    hops: 0, kind: 'message', consumed: false,
  };
  await appendMessage(`troupe.inbox.${name}`, msg);
  console.log(`.... sent ${msg.id} to ${name} (nonce ${nonce}), waiting up to ${timeoutSec}s`);
  const deadline = Date.now() + timeoutSec * 1000;
  let got = null;
  while (Date.now() < deadline) {
    await new Promise((r) => setTimeout(r, 1500));
    try {
      const v = (await docGet(`troupe.outbox.${name}`)).value;
      const list = Array.isArray(v) ? v : [];
      got = list.find((m) => m.id === msg.id);
      if (got) break;
    } catch {}
  }
  if (!got) { console.log(`FAIL no reply from ${name} within ${timeoutSec}s (see: troupe log 20)`); process.exit(1); }
  const hasNonce = String(got.text || '').includes(nonce);
  console.log(`${hasNonce ? 'ok  ' : 'warn'} reply received in ${((Date.now() - msg.ts) / 1000).toFixed(1)}s: ${String(got.text).replace(/\s+/g, ' ').slice(0, 200)}`);
  if (got.error) { console.log('FAIL agent error:', got.error); ok = false; }
  if (!hasNonce) console.log('warn reply did not echo the nonce (character may have improvised)');
  console.log(ok && got ? 'SELFTEST PASS' : 'SELFTEST FAIL');
  process.exit(0);
}

// ---------- colored chat UI ----------
const TTY = !!process.stdout.isTTY;
const E = '\x1b[';
const RST = TTY ? `${E}0m` : '';
const BOLD = TTY ? `${E}1m` : '';
const DIM = TTY ? `${E}2m` : '';
const fg = (r, g, b) => (TTY ? `${E}38;2;${r};${g};${b}m` : '');
const C_CYAN = fg(90, 220, 255), C_PINK = fg(255, 110, 200), C_GOLD = fg(255, 210, 90);
const C_DIM = fg(120, 140, 160), C_WHITE = fg(238, 246, 255), C_GREEN = fg(80, 230, 150), C_RED = fg(255, 90, 100);

function hexRgb(hex, fallback = [90, 220, 255]) {
  const m = /^#?([0-9a-f]{6})$/i.exec(String(hex || ''));
  if (!m) return fallback;
  const n = parseInt(m[1], 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

function wrapText(text, width) {
  const out = [];
  for (const para of String(text).split(/\r?\n/)) {
    if (!para) { out.push(''); continue; }
    let line = '';
    for (const word of para.split(/(\s+)/)) {
      if (!word) continue;
      if ((line + word).length <= width) { line += word; continue; }
      if (line.trim()) { out.push(line.replace(/\s+$/, '')); line = ''; }
      let w = word.replace(/^\s+/, '');
      while (w.length > width) { out.push(w.slice(0, width)); w = w.slice(width); }
      line = w;
    }
    if (line.trim() || !out.length) out.push(line.replace(/\s+$/, ''));
  }
  return out;
}

function readProgress(name) {
  try { return JSON.parse(fs.readFileSync(path.join(STATE_DIR, 'progress', `${name}.json`), 'utf8')); } catch { return null; }
}

function chatBanner(name, role, desc, col) {
  const w = Math.min((process.stdout.columns || 92) - 2, 92);
  const inner = w - 4;
  const line1 = `◉ ${name}  ·  ${role || 'troupe'}`;
  const descLines = wrapText(desc || '', inner - 2);
  console.log(col + '╭' + '─'.repeat(w - 2) + '╮' + RST);
  console.log(col + '│ ' + RST + BOLD + col + line1 + RST);
  for (const d of descLines) console.log(col + '│ ' + RST + C_DIM + d + RST);
  console.log(col + '╰' + '─'.repeat(w - 2) + '╯' + RST);
  console.log(C_DIM + 'commands: ' + RST + C_WHITE + '/who' + RST + C_DIM + '  ' + RST + C_WHITE + '/log' + RST + C_DIM + '  ' + RST + C_WHITE + '/exit' + RST + '\n');
}

function chatBubble(name, col, text, meta) {
  const w = Math.min((process.stdout.columns || 92) - 2, 92);
  const inner = w - 4;
  const label = `${name}`;
  const headR = meta ? ` ${C_DIM}─ ${meta}${col}` : '';
  const fill = Math.max(2, w - 3 - label.length - (meta ? meta.length + 3 : 0));
  console.log(col + '╭─ ' + RST + BOLD + col + label + RST + headR + col + ' ' + '─'.repeat(fill) + '╮' + RST);
  for (const l of wrapText(text, inner)) console.log(col + '│ ' + RST + C_WHITE + l + RST);
  console.log(col + '╰' + '─'.repeat(w - 2) + '╯' + RST + '\n');
}

async function chat() {
  const name = args[0];
  if (!name) { console.error('usage: troupe chat <character>'); process.exit(1); }
  const profile = loadProfile(name);
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  const term = roster?.agents?.[name]?.terminal;
  let terms = [];
  try { terms = hcCli(['ls', '--all'])?.terminals || []; } catch {}
  const live = term && terms.find((t) => t.address === term && t.state === 'live');
  if (!live) {
    console.error(`${name} is not live in herdr. run: node troupe/src/troupe.mjs up --only ${name}`);
    process.exit(1);
  }
  const rgb = hexRgb(profile.meta.color, [90, 220, 255]);
  const col = fg(rgb[0], rgb[1], rgb[2]);
  const role = profile.meta.role || '';
  const desc = profile.meta.description || '';
  chatBanner(name, role, desc, col);

  const rl = readline.createInterface({ input: process.stdin, output: process.stdout });
  const timeoutMs = Number(process.env.TROUPE_CHAT_TIMEOUT || 180000);
  const frames = ['⠋', '⠙', '⠹', '⠸', '⠼', '⠴', '⠦', '⠧', '⠇', '⠏'];
  const phaseLabel = { starting: 'กำลังเริ่ม', thinking: 'กำลังคิด', reasoning: 'กำลังคิดเงียบๆ', writing: 'กำลังเขียน', tool: 'กำลังใช้ tool' };

  const waitReply = async (msg) => {
    const deadline = Date.now() + timeoutMs;
    let tick = 0;
    let nextOutboxCheck = 0;
    process.stdout.write(RST);
    while (Date.now() < deadline) {
      if (TTY) {
        const prog = readProgress(name);
        const elapsed = ((Date.now() - msg.ts) / 1000).toFixed(1);
        let seq = '';
        if (prog && prog.msgId === msg.id) {
          const phase = phaseLabel[prog.state] || prog.state || 'กำลังคิด';
          const bits = [`${phase}...`, `${elapsed}s`];
          if (prog.steps) bits.push(`step ${prog.steps}`);
          if (prog.chars) bits.push(`${prog.chars} chars`);
          if (prog.tokens && prog.tokens.output) bits.push(`out ${prog.tokens.output}`);
          const tailRaw = String(prog.text || prog.reasoning || '').replace(/\s+/g, ' ').trim();
          const tail = tailRaw ? '  ' + DIM + tailRaw.slice(-70) + RST : '';
          seq = `${col}${frames[tick % frames.length]}${RST} ${BOLD}${col}${name}${RST} ${C_DIM}${bits.join(' · ')}${RST}${tail}`;
        } else {
          seq = `${col}${frames[tick % frames.length]}${RST} ${BOLD}${col}${name}${RST} ${C_DIM}ส่งข้อความแล้ว รอ agent รับ... ${elapsed}s${RST}`;
        }
        process.stdout.write('\r\x1b[K' + seq);
      }
      if (Date.now() >= nextOutboxCheck) {
        nextOutboxCheck = Date.now() + 800;
        try {
          const v = (await docGet(`troupe.outbox.${name}`)).value;
          const list = Array.isArray(v) ? v : [];
          const hit = list.find((m) => m.id === msg.id);
          if (hit) {
            if (TTY) process.stdout.write('\r\x1b[K');
            return hit;
          }
        } catch {}
      }
      tick++;
      await new Promise((r) => setTimeout(r, TTY ? 100 : 800));
    }
    if (TTY) process.stdout.write('\r\x1b[K');
    return null;
  };

  const ask = async (text) => {
    const msg = {
      id: `m_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`,
      from: 'human', to: name, text, ts: Date.now(), hops: 0, kind: 'message', consumed: false,
    };
    await appendMessage(`troupe.inbox.${name}`, msg);
    const hit = await waitReply(msg);
    if (!hit) return { hit: null, msg };
    return { hit, msg, progress: readProgress(name) };
  };

  if (TTY) process.stdout.write(BOLD + C_CYAN + 'you ❯ ' + RST);
  for await (const rawLine of rl) {
    const line = rawLine.trim();
    if (!line) { if (TTY) process.stdout.write(BOLD + C_CYAN + 'you ❯ ' + RST); continue; }
    if (line === '/exit' || line === '/quit') break;
    if (line === '/who') {
      console.log(`${col}${name}${RST} ${C_DIM}— ${role} — ${desc} — terminal ${term}${RST}`);
      if (TTY) process.stdout.write(BOLD + C_CYAN + 'you ❯ ' + RST);
      continue;
    }
    if (line === '/log') {
      console.log(C_DIM + '── recent transcript ──' + RST);
      log();
      if (TTY) process.stdout.write(BOLD + C_CYAN + 'you ❯ ' + RST);
      continue;
    }
    if (!TTY) process.stdout.write(`you> ${line}\n`);
    const t0 = Date.now();
    const { hit, msg, progress } = await ask(line);
    const secs = ((Date.now() - t0) / 1000).toFixed(1);
    if (!hit) {
      console.log(`${C_RED}[${name} timeout after ${timeoutMs / 1000}s — check: node troupe/src/troupe.mjs log 20]${RST}`);
    } else {
      const p = progress && progress.msgId === msg.id ? progress : null;
      const metaBits = [`${secs}s`];
      if (p && p.tokens) {
        const t = p.tokens;
        if (t.input) metaBits.push(`in ${t.input}`);
        if (t.output) metaBits.push(`out ${t.output}`);
        if (p.cost) metaBits.push(`$${Number(p.cost).toFixed(4)}`);
      }
      if (hit.error) metaBits.push(`error: ${hit.error}`);
      const replyText = hit.text || (hit.error ? `[${name} error: ${hit.error}]` : `[${name}: no reply]`);
      chatBubble(name, col, replyText, metaBits.join(' · '));
    }
    if (TTY) process.stdout.write(BOLD + C_CYAN + 'you ❯ ' + RST);
  }
  rl.close();
}

function readSessionFile(name) {
  try { return JSON.parse(fs.readFileSync(path.join(STATE_DIR, 'agents', `${name}.json`), 'utf8')).sessionId || ''; } catch { return ''; }
}

async function sessionFor(name) {
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  return roster?.agents?.[name]?.sessionId || readSessionFile(name) || '';
}

async function sessions() {
  let roster = null;
  try { roster = (await docGet('troupe.roster')).value; } catch {}
  const profiles = loadProfiles();
  console.log('CHARACTER   SESSION ID                          TERMINAL  STATUS');
  for (const p of profiles) {
    const a = roster?.agents?.[p.name] || {};
    const sid = a.sessionId || readSessionFile(p.name) || '(none)';
    console.log(`${p.name.padEnd(11)} ${String(sid).padEnd(35)} ${String(a.terminal || '-').padEnd(9)} ${a.status || 'down'}`);
  }
  console.log('\nresume: troupe chat <name>   |   opencode -s <session-id>   (stop the daemon first: troupe down)');
}

async function session() {
  const name = args[0];
  if (!name) { console.error('usage: troupe session <character>'); process.exit(1); }
  const sid = await sessionFor(name);
  if (!sid) { console.error(`no session recorded for ${name}`); process.exit(1); }
  console.log(sid);
}

function splitTag(list) {
  let tag = '';
  const pos = [];
  for (let i = 0; i < list.length; i++) {
    if (list[i] === '--tag') { tag = list[++i] || ''; continue; }
    pos.push(list[i]);
  }
  return { pos, tag };
}

function printMemory(entries) {
  if (!entries.length) { console.log('(shared memory is empty)'); return; }
  for (const e of entries) {
    const d = e.ts ? new Date(e.ts).toISOString().slice(0, 16).replace('T', ' ') : '';
    console.log(`${e.key}${e.tag ? ' [' + e.tag + ']' : ''}  ${e.text}  — ${e.author || '?'} ${d}`);
  }
}

async function memory() {
  const sub = args[0] || 'list';
  const rest = args.slice(1);
  const author = process.env.TROUPE_AGENT || 'human';
  if (sub === 'list') { const m = await memoryRead(); printMemory(m.entries); return; }
  if (sub === 'dump') { const m = await memoryRead(); console.log(JSON.stringify(m, null, 2)); return; }
  if (sub === 'search') {
    const q = rest.join(' ');
    const m = await memoryRead();
    printMemory(memorySearch(m, q));
    return;
  }
  if (sub === 'add') {
    const { pos, tag } = splitTag(rest);
    const text = pos.join(' ').trim();
    if (!text) { console.error('usage: troupe memory add <text> [--tag x]'); process.exit(1); }
    const key = await memoryAdd(text, author, tag);
    console.log(`saved ${key}`);
    return;
  }
  if (sub === 'set') {
    const { pos, tag } = splitTag(rest);
    const key = pos.shift();
    const text = pos.join(' ').trim();
    if (!key || !text) { console.error('usage: troupe memory set <key> <text> [--tag x]'); process.exit(1); }
    await memorySet(key, text, author, tag);
    console.log(`saved ${key}`);
    return;
  }
  if (sub === 'rm' || sub === 'remove') {
    const key = rest[0];
    if (!key) { console.error('usage: troupe memory rm <key>'); process.exit(1); }
    const ok = await memoryRemove(key);
    console.log(ok ? `removed ${key}` : `not found: ${key}`);
    return;
  }
  console.error(`unknown memory subcommand: ${sub} (list|search|set|add|rm|dump)`);
  process.exit(1);
}

async function doctor() {
  const checks = [];
  checks.push(['hc binary', HC, fs.existsSync(HC)]);
  const oc = resolveOpencode(cfg);
  checks.push(['opencode binary', oc, oc !== 'opencode' ? fs.existsSync(oc) : true]);
  const profiles = loadProfiles();
  checks.push(['profiles', `${profiles.length}: ${profiles.map((p) => p.name).join(', ')}`, profiles.length > 0]);
  let hcOk = false;
  try { hcCli(['ls']); hcOk = true; } catch {}
  checks.push(['hc server', hcOk ? 'reachable' : 'unreachable', hcOk]);
  let busOk = false;
  try { await docGet('troupe.hello'); busOk = true; } catch {}
  checks.push(['herdr doc bus', busOk ? 'reachable' : 'unreachable', busOk]);
  for (const [k, v, ok] of checks) console.log(`${ok ? 'ok  ' : 'FAIL'} ${k}: ${v}`);
  console.log(`cwd: ${cfg.cwd}\nmodel: ${cfg.model}\nstate: ${STATE_DIR}`);
}

const run = cmds[cmd] || help;
Promise.resolve()
  .then(() => run())
  .catch((e) => { console.error(rpcErrorText(e)); process.exit(1); });
