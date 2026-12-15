# AGENTS.md

Static reverse-engineering dump of the Point Blank web client (shootingpoint.xyz, captured 2026-12-04) and its anti-cheat guard. Not a software project: no git, no package manifest, no build, no tests, no lint. Nothing to run. Work = read, grep, decode, write notes.

## Layout

- `site/` — same-origin copy of the live page. `site/index.html` loads `bundle/index-D6IFwdjD.js` as a module. Treat as evidence: never edit.
- `site/bundle/` — 106 hashed Vite-style files.
  - `pb-base-DZ31GzKK.js` — game core: packet reader/writer, parsers, opcodes (minified).
  - `pb-guard-DPmxlZ0S.js` — anti-cheat guard (obfuscated, string-array decoder).
  - `vendor-three-Bi3UkfRw.js` — three.js r169 (minified). Also hosts guard integrity helpers, not library code.
- `pb-guard-pretty.js` (root) — readable guard source. Use this one.
- `pb-guard-deob.js` (root) — misnamed: still obfuscated, keeps imports. Original for diffing only.
- `claude/` — earlier analysis output:
  - `pb-base.pretty.js` — readable base chunk.
  - `pb-base.map.json` — minified name → real name for pb-base.
  - `pb-guard.deobf.js` — guard with strings decoded.
  - `pb-guard.strings.json` — decoder index → string (offset 279, 500 entries).
  - `pb-opcodes.md` — auto-extracted enums. Noisy, see below.
  - `pb-protocol.md` — packet field codes, guard packet list, vendor-three symbol map.
- `guard-strings.txt` — same 500-string table as plain text.
- `GUARD-ANALYSIS.md` (Thai) — client-side check list, thresholds, report `kind` list. Thresholds not re-verified line by line.
- `GUARD-PROTOCOL.md` (Thai) — guard wire format, checked against source (line refs inside). §8 lists what is still unverified.
- `ws_frames.jsonl` — capture log. Events: `load` (1), `req` (1440), `ws_start` (4), `ws_msg` (243), `ws_end` (3). `ws_msg` has `from_client`, `len`, `hex`. `hex` is capped at 512 chars (256 bytes): use `len` for real size.
- `WS-FRAMING.md` (Thai) — ws framing: S>C `u16 L, u16 op, L+1 body`; C>S `u16 (0x8000|L), L+1 payload`; text frames are JSON with `t`. Confirmed on sample frames; C>S op not readable in plaintext.

## Verified facts

- Guard opcodes: 9007 = `CHEAT_CLIENT_REQ` (`d0`), 9097 = attest request (`_e`), 9098 = attest answer (`we`). Source: `pb-guard-pretty.js` ~555, ~1527.
- 9007 is HMAC-SHA256 signed, not encrypted. HKDF-SHA256 derives the HMAC key from `modulus`, `exponent`, `sessionSeed`, `sessionId`. Chain: `_t` → `wt` → `bt` → `gt` → `W0` (`pb-guard-pretty.js` ~242–300). Nonce = `telemetrySigner.nonce`.
- 9007 body layout (`w0`, `pb-guard-pretty.js` ~650):
  - `u8` flag (1 = kick)
  - `u8` kindLen, then kind as UTF-8 fixed width (no cap)
  - `u16` detailLen, then detail as UTF-16LE
  - detail capped at 300 chars (`l0`)
- Attestation: each bundle ends with `globalThis[Symbol.for("pb.attest")].set("bundle/<file>", [fns...])`. Guard digests `fn.toString()` of listed functions. Any edit to a shipped bundle changes the digest. Do not run modified bundles as a working build.

## Stale or wrong in existing docs — trust the source

- Doc paths say `docs/dump/...`. Files sit at repo root.
- `ws_frames.jsonl` header `out` path points to `pb-esp-ext\docs\dump`. Ignore.
- `dump_site.py` / `dump_files.py` (named in `GUARD-ANALYSIS.md`) are not in this repo. Re-dump is not possible from here.
- `claude/pb-opcodes.md`: enums `G` and `I` are all zeros (junk). Same value appears in unrelated enums (854, 855, 1922). Check the caller before naming an opcode from this file.

## Workflow

- No build/test. Verify by reading and grepping.
- Find the bundle that owns a function: `grep -l "pb.attest" site/bundle/*.js`
- Resolve a minified pb-base name: `claude/pb-base.map.json`
- Resolve a guard string index: `claude/pb-guard.strings.json`, key = number passed to the decoder
- Resolve a vendor-three letter: follow the `export{...}` tail, see `claude/pb-protocol.md` §1
- When docs and `pb-guard-pretty.js` disagree, the source wins. Fix the doc, or say it is stale.
- Write new findings into the matching doc. Keep Thai docs in Thai. Keep this file in English.

## Footgun

- Guard reports to the server and can kick or flag the account. Run analysis on the dumped files. Test anything live only on a throwaway account.
