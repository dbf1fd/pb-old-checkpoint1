# HP reader — read-only plan (Point Blank web, Brave renderer)

Status: plan only. **Nothing in this file was measured in this turn.** Every address below is
either given by the operator or produced by a call the operator has not run yet.

## Offsets / targets

```
TARGET_PID      = 24116                 (Brave renderer, 64-bit, ~950 MB)
CANDIDATE_A     = 0x33C01208844          (int32 110 -> 76 -> 42 -> 10 survivor)
CANDIDATE_B     = 0x33C0120BD54          (int32 110 -> 76 -> 42 -> 10 survivor)
STRIDE_AB       = 0x3510                 (B - A; test whether this is an entity stride)
MAX_HP_EXPECTED = 110
ZERO_ADDR_NOTE  = the 0x33C0... prefix is a 44-bit user address; always pass as "0x..." string
```

## 1. Why A and B can both be wrong

- **Time skew.** The 110/76/42/10 chain was filtered at times unrelated to the on-screen HP
  sequence. A real HP field fails a filter step if the last filter ran after the value moved.
- **Small-int crowding.** A 950 MB V8 heap holds many structured int32s in 0..200
  (array lengths, ammo, map ids, packet field 110, tick counters, telemetry counters).
  First scan hit the 10000 cap, so the 4-step filter had a large pool to survive on luck.
- **Wrong copy of a right value.** Double buffers, `structuredClone` copies, stale
  freed/semi-space copies, and per-tick snapshot rings all hold a *correct* HP value that
  stops updating. Value matches, tracking fails.
- **Wrong entity.** Remote-player snapshots and spectator caches also contain HP, and often 110.
  STRIDE_AB = 0x3510 is consistent with both addresses being slots in one fixed-stride
  entity array; if so, at most one slot is local.
- **Encoding.** If HP is a V8 Smi it is stored as `value << 1` (110 -> 220). If it is a
  HeapNumber it is an f64. An int32 110 hit then cannot be HP at all, only a lookalike.

### Disambiguation using reads only

Take one point of damage while sampling both addresses at the same instant, and require:

1. Both samples come from one read (same call / adjacent calls < 100 ms apart).
2. Exactly one address changes, within ~1 s of the hit, by exactly the damage amount.
3. That address does not change while idle (no regen, no drift, no periodic rewrite).
4. That address is 110 again after respawn, and 0 while dead.
5. Divergence is the kill test: if A and B always move together, both are copies and neither
   is authoritative; if they diverge, one belongs to another entity.

A field that fails 2, 3, 4, or 5 is not the local HP field, regardless of the 4-value chain.

## 2. Stable path across respawn / restart

Honest answer: a Chromium renderer's HP lives in the V8 heap, which is `VirtualAlloc`-ed
anonymously. There is **no static module base + fixed offset** to it, so a classic pointer
scan is not available in this target. What is stable is the *structure*, not the address.

Use two tiers:

- **Tier 1 (per session, cheap):** re-resolve the address with a 2-value equality filter at a
  known HP (e.g. 110 at spawn, then 78 after one hit). Two filters over the whole heap
  usually leaves < 10 hits. This is the restart path: re-resolve PID, region base, then address.
- **Tier 2 (structure anchor):** once the struct is known, scan for its signature instead of
  its address. Candidate signature: `6E 00 00 00 6E 00 00 00` (HP == maxHP == 110 as two
  adjacent i32). Survives ASLR and restarts as a *pattern*, breaks on max-HP change.

Re-resolve on every restart: PID, module base list (for `skipSystemModules` filtering),
heap region base, and the HP address itself. Also re-resolve on respawn if the entity array
is reallocated — verify with the 2-filter check before trusting a stored address.

## 3. Next scan strategy if A and B are wrong

Run in this order, read-only, each against writable non-system regions:

1. **Pair signature (best):** hex `6E 00 00 00 6E 00 00 00`, then filter on 78.
2. **Smi:** int32 `220` at spawn (= 110 << 1). Confirms or refutes V8 Smi storage.
3. **float:** hex `00 00 DC 42` (f32 110.0).
4. **double:** hex `00 00 00 00 00 80 5B 40` (f64 110.0).
5. **int64:** int64 `110` (and hex `6E 00 00 00 00 00 00 00`).
6. **Scaled:** int32 `1100` (x10) and `11000` (x100).
7. **Wider pair:** hex `6E 00 00 00 6E 00` (HP + maxHP of u24/u16 mixes).

Prefer step 1. It cannot be produced by a timer or a length field, so a hit is near-proof.

## 4. Guard exposure

- The guard is JS-side (opcodes 9007/9097/9098, HMAC-signed, attestation over `fn.toString()`).
  It observes the page: devtools, globals, canvases, hook integrity. An external process
  holding a read handle emits **no** page-visible event, so the in-page checks cannot see it.
  This is an inference from the guard source, not a live measurement.
- Residual risk, cannot be ruled out from the JS alone: a native anti-cheat component (kernel
  driver or browser extension) watching `OpenProcess` handles on browser PIDs; a screenshot /
  DXGI capture detector; server-side statistical checks on play.
- Server-side: read-only cannot desync HP, because nothing is sent. Risk is limited to whatever
  native watch exists plus account-level heuristics.
- Use only the throwaway test account. Stop immediately if the guard sends a 9007 flag.

## Repro steps (operator runs these, in order)

See chat summary for the exact call list; this file stays as the record of intent.
