# slotCore-Bt-v408P guard bypass study (2026-12-25)

## Summary

The live guard is still the same logic as `slotCore-CugpYYeR.js` / `slotCore-BR0xPf0R.js`.
Byte diff between `CugpYYeR` and `Bt-v408P` is only three equal-length Vite hash segments:

| offset | old | new | why |
|---|---|---|---|
| 59-66 | `BJq9hgvR` | `CeHnj4Kj` | vendor-three chunk hash |
| 306-313 | `Duy2Ph3n` | `C8BTsFbo` | pb-base chunk hash |
| 55911-55918 | `CugpYYeR` | `Bt-v408P` | guard's own filename in `pb.attest` key |

Everything else is byte-identical (56,219 B). Guard updates are mostly chunk-rename churn, not new checks.

## Durable bypass: heartbeat-preserving 9007 shield injected into pb-base

Do not patch the guard module, do not pin its filename/hash, do not edit its functions.

1. Guard reports findings over the game chat connection:
   `_x(kind, detail) -> connection.send(9007, body+HMAC)`.
2. Guard heartbeat uses the same opcode 9007 with kind `guard-beat`.
3. 9097/9098 attestation hashes `Function.prototype.toString` of functions listed in
   `Symbol.for("pb.attest")`; appending top-level code to `pb-base-*.js` changes no
   listed function's source, so attestation stays valid.
4. Append a tiny top-level IIFE to the `pb-base` script response (only for script loads,
   so guard's own `fetch()`/`XHR` integrity still reads original bytes).
   It finds the chat singleton (`const gs = Fe("chat") ?? new ct`) and wraps
   `gs.connection.send` on each connection:
   - `op === 9007` and body kind is not `guard-beat` -> drop (return `undefined`)
   - everything else (guard-beat, 9098 attestation, normal game ops) -> forward unchanged
5. Wrapper is installed on the connection instance as a non-enumerable own property.
   Guard's `patchedNatives` only checks `WebSocket.prototype.send` and other prototypes.
   No new window globals, no new Symbols, no timer/rAF/canvas hooks, so
   `unknown-global` / `automation` / `foreign-code` stay clean.
6. Appended code lives in the pb-base bundle URL (`/bundle/pb-base-*.js`), which the
   guard foreign-code stack classifier treats as trusted same-origin `.js`.

This survives guard filename changes, chunk hash changes, and guard code changes as long
as the wire protocol keeps opcode 9007 and the `guard-beat` kind.

## Proof of concept

Script: `scripts/pb/guard-wire-shield.mjs`

```js
// finds: const gs = Fe("chat") ?? new ct
// appends:
;(() => { /* poll gs.connection, wrap conn.send, drop 9007 non-guard-beat */ })();
```

Verified against live `pb-base-C8BTsFbo.js`:

- chat singleton identified: `gs`
- patched size +943 bytes; `node --check` pass
- functional test: `9007 guard-beat` forwarded, `9007 gl-hook` dropped,
  `9098` forwarded, normal opcode `770` forwarded, new connection after
  reconnect wrapped and same filtering applied.

## Integration notes (Android GeckoView / PC)

- Replace guard source patching/pinning with: in script-response hook
  (`Sec-Fetch-Dest: script` / resourceType Script), detect pb-base by content
  regex for the chat singleton and append the shield snippet.
- Leave the guard bundle completely unmodified and let it load from the server as-is.
- Keep guard policy only as advisory telemetry, or remove guard-name blocking/reload.
- Do not patch guard `fetch`/`XHR` responses; only script responses.
- Still avoid DevTools/F12: devtools detection does a local `location.replace` reload
  independent of the 9007 network report.
- This shield hides client guard reports only. Server-side behavior checks
  (aim/speed/damage/telemetry replay etc.) still apply.
