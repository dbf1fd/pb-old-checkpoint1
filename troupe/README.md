# Troupe

A character-based CLI agent harness on **herdr-core (`hc`)**.

Troupe gives each AI teammate a fixed character profile (persona, role, model, lane rules)
and lets teammates message each other through herdr instead of a shared chat window.

## Pieces

| Piece | What it does |
|-------|--------------|
| `profiles/<name>.md` | Character sheet: frontmatter (`description`, `role`, `model`, `color`) + system prompt body. Installed into opencode as agent `troupe-<name>`. |
| herdr shared docs | Message bus inside herdr-core: `troupe.inbox.<name>`, `troupe.outbox.<name>`, `troupe.roster`. Written/read with JSON-RPC over `hc connect` (`doc.get` / `doc.set` with optimistic versioning). |
| `src/agent.mjs` | One daemon per character, living in a herdr terminal. Polls its inbox, runs `opencode run --agent troupe-<name> --session <sid> --format json`, routes replies back through the bus. |
| `src/memory.mjs` | Shared core memory: one herdr doc (`troupe.memory`) every character reads at every turn (injected into the prompt) and can write via the CLI; mirrored to `memory/CORE.md`. |
| `src/troupe.mjs` | CLI: `install`, `up`, `down`, `say`, `send`, `status`, `inbox`, `outbox`, `last`, `log`, `doctor`, `selftest`, `chat`, `sessions`, `session`, `memory`. |

## Cast (default)

| Character | Role |
|-----------|------|
| `mara` | Stage Manager — orchestrator, no coding |
| `fable` | JS transport (page ↔ content ↔ background) |
| `kiln` | Android native port (`MainActivity`, `AssetVault`, `pbgecko`) |
| `ledger` | API guard / license policy verification |
| `drake` | PC C# CDP WebSocket transport |

## Usage

```powershell
node troupe/src/troupe.mjs install          # write opencode agents (~/.config/opencode/agents/troupe-*.md)
node troupe/src/troupe.mjs doctor           # check hc, doc bus, opencode, profiles
node troupe/src/troupe.mjs up               # start all character daemons in herdr terminals
node troupe/src/troupe.mjs up --only ledger # or just one
node troupe/src/troupe.mjs say ledger "Check GuardPolicyClient signature verification"
node troupe/src/troupe.mjs status
node troupe/src/troupe.mjs last ledger      # last reply
node troupe/src/troupe.mjs log 30           # transcript
node troupe/src/troupe.mjs down             # stop daemons

# roster: every character's prompt carries the full cast (name, role, duty, self marked);
# `up` also syncs team-<name> entries into shared core memory
node troupe/src/troupe.mjs roster
node troupe/src/troupe.mjs roster | cat

# sessions (one persistent opencode session id per character)
node troupe/src/troupe.mjs sessions         # list character -> session id
node troupe/src/troupe.mjs session mara     # print only the session id (scripts)
node troupe/src/troupe.mjs chat mara        # continue that character's session interactively

# shared core memory (a single herdr doc; every turn injects a bounded block of it into the prompt)
node troupe/src/troupe.mjs memory list
node troupe/src/troupe.mjs memory set kickoff "scope: transport lanes only"
node troupe/src/troupe.mjs memory add "content.js handshake timeout is 1500ms" --tag fable
node troupe/src/troupe.mjs memory search timeout
node troupe/src/troupe.mjs memory rm kickoff
```

Each character's session id is stored in `state/agents/<name>.json`, mirrored in `troupe.roster`, and passed to `opencode run --session <id>` on every message, so the character keeps its conversation history across daemon restarts. `memory/CORE.md` is a human-readable mirror of the shared memory doc.

Inside a character's shell tool, agent-to-agent messaging is:

```powershell
node <troupe>/src/troupe.mjs send fable "message text"
```

The sender is taken from `TROUPE_AGENT` (set by the daemon environment) and defaults to `human`.

## Message flow

1. Sender (`say` or an agent's `send`) appends a message to `troupe.inbox.<to>`.
2. The target daemon marks it consumed, runs its character through opencode headless.
3. The visible reply is stored in `troupe.outbox.<from>`, and — if the incoming message came from another character — routed back to that character's inbox (`hops + 1`, capped by `maxHops`, default 4).
4. Each daemon updates its herdr terminal labels (`troupe_agent`, `troupe_status`) and `troupe.roster` status.

## Config (`config.json`)

- `cwd` — project working directory for agent runs (relative to `troupe/`).
- `model` — opencode model `provider/model` passed to `opencode run --model`.
- `pollMs` — inbox poll interval (default 1500).
- `maxHops` — agent-to-agent reply hop limit (default 4).
- `opencode` — optional explicit path to the opencode binary.

Env overrides: `TROUPE_HC`, `TROUPE_OPENCODE`, `TROUPE_STATE`, `TROUPE_OPENCODE_AGENTS`, `TROUPE_AGENT`.

State and transcript live in `troupe/state/` (gitignored): `agents/<name>.json` (opencode session id) and `log.jsonl`.

## Requirements

- Node 18+ (tested on Node 24).
- `hc` from herdr-core (`%LOCALAPPDATA%\Programs\herdr-core\hc.exe`, server running).
- `opencode` CLI with an agent directory (`~/.config/opencode/agents`).
