# Auto Hot-Pin Watcher Plan (PC guard)

Status: planned, not implemented yet. PC v0.8.19 already consumes the signed
`/api/v1/guard-policy` endpoint; this plan covers unattended policy updates
while the operator is away.

## Goal

When the game re-issues `pb-guard-*.js`, a watcher should decide whether the
change is a compatible rebuild. If compatible, it signs and uploads a fresh
`guard-policy.json` automatically so PC v0.8.19+ clients keep playing without
a new exe build. If the guard logic changed, it must alert a human instead of
signing anything.

## Existing pieces

- Client: `PBStealth/GuardPolicy.cs` fetches `GET /api/v1/guard-policy`,
  verifies ECDSA P-256 with the update key, caches it, checks `seq`,
  `min_app`, filename and sha256. Patchers re-check on mismatch; mid-play
  policy changes are monitored every 1 s.
- Worker: `GET /api/v1/guard-policy` proxies the latest GitHub release asset
  `guard-policy.json` (same pattern as `update.json`).
- Signer: `scripts/make-guard-policy.mjs` signs with
  `%LOCALAPPDATA%\PBStealth\update-private.pem`.
- Guard selftest: `PBStealth.exe --selftest <guard.js>` runs
  `GuardPatcher.PatchGuard`.

## Watcher flow (every 60 s on an always-on PC/VPS)

1. **Discover**
   - GET `https://shootingpoint.xyz/` (browser-like UA), extract `index-*.js`.
   - GET the index bundle, extract the `pb-guard-*.js` filename.
   - Download the guard body and compute SHA-256.
2. **Diff against current policy**
   - Read current `guard-policy.json` (local state or endpoint).
   - Same `file` + `sha256` -> exit 0, no work.
3. **Compatibility gate (all must pass before auto-signing)**
   - Run `PBStealth.exe --selftest <new-guard.js>`; require
     `OK`, `allowlist=True`, `host=True`.
   - Run the patched guard through the structural fingerprint check:
     decode/inspect the report kinds and verify the set still equals the
     known set from v0.8.19 (`automation`, `chams-material`,
     `const-tamper`, `extra-canvas`, `foreign-code`, `gl-depth`,
     `gl-hook`, `hp-tamper`, `input-synthetic`, `proto-tamper`,
     `recoil-tamper`, `speed-tamper`, `time-tamper`, `unknown-global`).
   - Verify `Xt(window)` still exists and is neutralised by GuardPatcher,
     and the host-flag rewrite still matches.
   - If any check fails: do **not** sign; keep the old policy; send alert.
4. **Sign + publish (only when safe)**
   - Generate policy with `seq = Date.now()`, `min_app` equal to the
     minimum client version that already supports the patch (currently
     `0.8.19`; do not raise unless a new exe is actually required).
   - `node scripts/make-guard-policy.mjs --file <name> --sha256 <hash>
     --min-app 0.8.19 --notes "auto guard rebuild" --out guard-policy.json`
   - Upload to the latest GitHub release used by the worker:
     `gh release upload <latest-tag> guard-policy.json --clobber -R rlrclt/pb-native-releases`
   - Wait/poll `GET https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-policy`
     until `sha256` equals the new guard; retry upload on failure.
   - Log result to a local state file with timestamp, filename, sha, seq.
5. **Alert on unsafe change**
   - Discord/Telegram webhook with: new guard name, sha, failed gate reason,
     index filename, timestamp.
   - Leave policy unchanged. Existing loaded clients stay on their old page;
     new/reloaded clients remain blocked until a human ships a new exe or
     approves a policy manually.

## Scheduling

- Local PC (key stays local): run as a background daemon on login or a
  Windows Scheduled Task every 1 minute. Requires PC awake/on and `gh` auth.
- If PC may sleep: run the same script on a small VPS, or convert to a
  Cloudflare Worker Cron + secret-key signing (higher key exposure risk;
  not preferred).
- Never run more than one signer simultaneously; use a lock file and check
  the remote policy `seq` before uploading.

## Rollback / failure rules

- Policy upload failure: retry 3 times, then alert; old policy stays valid.
- Worker route missing/404: clients fall back to built-in pin; watcher alert.
- Guard changed to unknown logic: no auto-sign, alert only.
- If a safe policy was auto-signed but later found wrong: sign a new policy
  with higher `seq` and either the previous trusted guard or a new exe's pin.
