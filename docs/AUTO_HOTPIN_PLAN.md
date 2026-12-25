# Guard hot-pin + Fly watcher (implemented 2026-12-18)

Status: **implemented** (PC client, Android v4.6 client, Fly.io watcher, worker route).
Replaces the earlier "planned" watcher notes.

## Architecture

```
game site (/index.html -> /bundle/index-*.js -> /bundle/pb-guard-*.js)
        |
        v
Fly.io app: pb-guard-watch-rlrclt  (scripts/guard-watch.mjs --loop --interval 60)
  - fetch live guard + sha256
  - compare against worker /api/v1/guard-policy
  - structural gate (same rules as PC GuardPatcher)
  - sign guard-policy.json (ECDSA P-256, seq = max(Date.now(), prev+1))
  - upload to latest release rlrclt/pb-native-releases (delete old asset + upload new)
  - poll worker until new file+sha is live
        |
        v
worker /api/v1/guard-policy  (GitHub latest release asset guard-policy.json)
        |
        +--> PC exe v0.8.19+  GuardPolicy.cs (refresh every 5 min; monitor each tick)
        +--> Android v4.6    GuardPolicyClient.kt (refresh on activate + every 5 min)
```

## Fly.io watcher

- App: `pb-guard-watch-rlrclt`, region `sin`, machine `shared-cpu-1x:256MB`,
  process `node /app/guard-watch.mjs --loop --interval 60`.
- Files: `scripts/guard-watch.mjs`, `Dockerfile`, `fly.toml`.
- Fly secrets: `GUARD_SIGN_KEY_B64` (base64 of update-private.pem),
  `GH_TOKEN` (contents:write on rlrclt/pb-native-releases),
  `GUARD_EVENT_TOKEN` (shared with worker `GUARD_WATCH_TOKEN`).
- Optional `ALERT_WEBHOOK_URL` for Discord-compatible alert on gate/upload failure.
- Deploy: `flyctl deploy --ha=false --remote-only -a pb-guard-watch-rlrclt --yes`
- Logs: `flyctl logs --no-tail -a pb-guard-watch-rlrclt`

## Compatibility gate (auto-sign only if all pass)

- Filename matches `^pb-guard-[A-Za-z0-9_-]+\.js$`; guard 56KB-class build.
- `allowNeedle` (`(?:\d+|__cf.*|`) present.
- Host-flag const pattern found and rewritten to `!0`.
- `debugger` probe present and stripped; foreign-code watcher `Xt(window)` present and
  rewritten to `void 0(window)` (top-level call only).
- Edits must not fall inside any `pb.attest` listed function (currently 100 entries).
- Export count unchanged; patched source passes `node --check`.
- On fail: no policy signed; alert/worker event `fail`; existing policy stays active.

## Worker guard-watch event route

`POST /api/v1/guard-watch-event` (header `x-guard-token` = `GUARD_WATCH_TOKEN`):
- `{status:"check", detail}` → Discord heartbeat channel (`DISCORD_GUARD_WEBHOOK`),
  Thai embed "🔍 Fly watcher ตรวจเว็บเกม: ปกติ"; no audit-log row.
- `{status:"ok"|"fail", detail, force?}` → audit_logs action
  `guard_watch_update` / `guard_watch_fail`; change report to
  `DISCORD_GUARD_CHANGE_WEBHOOK` (fallback `DISCORD_GUARD_WEBHOOK`);
  customer @everyone alert to `DISCORD_GUARD_ALERT_WEBHOOK` (skipped when `force=true`).
- Worker secret pair: `GUARD_WATCH_TOKEN` (Cloudflare) = `GUARD_EVENT_TOKEN` (Fly).

## Client behavior

- **PC v0.8.23**: built-in pin `pb-guard-D-Jsxe01.js` / `8123d743…`; loads cached policy,
  refresh startup + every 5 min; GuardPatcher verifies file+sha on guard request; mismatch
  refreshes policy then blocks if still mismatch; monitor stops play on loaded != policy.
  Guard mismatch is reported via `/api/v1/guard-report` (`guard_changed` + Discord).
- **Android v4.6**:
  - `GuardPolicyClient.kt`: fetch signed policy on activation + every 5 min, verify
    ECDSA P-256 (`PUBLIC_KEY_B64` same as APK update manifest), verify cached JSON on load,
    fallback built-in D-Jsxe01.
  - `MainActivity.shouldInterceptRequest`: blocks any `/bundle/pb-guard-*` whose filename
    != active policy; for matching filename downloads guard and requires SHA-256 match
    before returning bytes to WebView; mismatch triggers guard dialog + report.
  - `page.js`: `guardFile` comes from app cfg (lobby + match); pre-CFG listener before
    match-only early return; fail-closed guard scan every 400 ms.
  - On policy change: `onGuardPolicyChanged()` reloads WebView with new guard;
    on mismatch: `blockGuardUpdate()` stops WebView, shows dialog, reports
    `License.reportGuard()` → `/api/v1/guard-report` (guard_changed, app=4.6).
  - Existing hardening kept: PBWV4 asset (Keystore-wrapped server key), Rust JNI Ed25519 +
    integrity, cert pin, root/Frida checks, R8, FLAG_SECURE.
- **iOS v1.2.0 (build 3, source ported 2026-12-18)**:
  - `GuardPolicy.swift`: same signed ECDSA P-256 policy fetch/verify/cache/5-min
    refresh, fallback `pb-guard-D-Jsxe01.js`.
  - `GameViewController`: cfg carries `guardFile`; `guardok`/`guard` checks loaded
    guard name; host separately fetches guard bytes (no-cache) and compares
    SHA-256 with active policy; mismatch blocks + calls `License.reportGuard()`
    → `/api/v1/guard-report`; policy change reloads WebView.
  - `License.swift`: activation verifies Ed25519 token with CryptoKit (same key as
    Android native core), captures `asset_key_b64`; `WebviewCrypto.swift` now
    decrypts PBWV4 AES-256-GCM using the Keychain-stored key (`AssetKeyStore.swift`),
    legacy PBWV2 fallback kept.
  - Limitation: WKWebView cannot intercept subresource bodies like Android
    `shouldInterceptRequest`; filename is checked by page.js and bytes are
    verified by a separate host fetch (small TOCTOU window).

## Operational notes / failure rules

- Policy upload failure: watcher exits non-zero / logs; old policy remains valid.
- Network/Cloudflare 403 on `/index.html`: logged as run error, loop retries next minute;
  observed transient 403 for ~4 min on 2026-12-18 before recovery.
- Game has served multiple guard builds in one day (observed 2026-12-18:
  D-Jsxe01, 9EEzYgpk, D9NTphcz, Be9ADF2s and repeated flips). Watcher updates policy on each
  flip; customers can be blocked/reloaded each time. Recommended future hardening:
  debounce new guard across 2-3 checks and cooldown @everyone alerts.
- Rolling back a bad policy: sign a new policy with higher `seq` and the previous file+sha;
  upload to latest release; poll worker.
- Worker/session ownership: worker.js is maintained by session
  `ses_d8b14ff05ffe4g4teQPnsshFyr`; preserve `/api/v1/guard-watch-event`,
  `/api/v1/guard-policy`, `/api/v1/guard-report`, secrets and ACTION_TH labels.

## Current test evidence (2026-12-18)

- End-to-end local watcher upload: policy seq updated, worker served new file+sha.
- Live fetch via `/index.html` (root `/` returns Cloudflare 403 to plain HTTP clients).
- D1 audit logs: `guard_watch_update` entries for 13:00/13:18/13:39/13:42/14:03...
  with `gate=g0 dbg=1 fw=1`.
- Android emulator (LDPlayer): debug test build with same WebView/policy/intercept code
  loaded real policy `pb-guard-Be9ADF2s.js` (seq 1797578026700) and showed
  `Guard OK: Be9ADF2s` on lobby; final release APK rebuilt without test hooks.
- Guard-report pipeline tested: `POST /api/v1/guard-report` → `{"ok":true}` and D1
  `guard_changed` row `app=4.6` (test key deleted from D1 afterwards).


## Android v4.7 (2026-12-18) — guard gate removed, auto-update

> **Historical (superseded by the section below):** v4.7's gate removal was reverted in v4.7.1. The compatibility gate above remains the signing gate; current Android Apply behavior is documented at the end of this file.

Android v4.7 (versionCode 28) switches away from fail-closed guard hot-pin:

- WebView loads `/bundle/pb-guard-*.js` **directly from the server** (no
  `shouldInterceptRequest`, no guard fetch/replace, no match/lobby guard block).
  Guard updates therefore play through immediately like PB JN.
- `GuardPolicyClient` + worker `/api/v1/guard-policy` remain as **advisory**
  (signed policy verify/cache + badge/log only; no reload or play block).
- `page.js` no longer runs `guardScan`/guard gate on lobby; hooks aligned to
  the PB JN baseline (`zm/jb/ws`), with raw timer capture kept.
- Added heartbeat-preserving guard report shield: instance `conn.send` drops
  only non-`guard-beat` opcode 9007 frames (cheat reports), preserving
  `guard-beat` heartbeats so the server guard watchdog stays alive.
- PBWV4 encryption/obfuscation is restored for the release APK
  (`assets/webview.bin` 96,544 bytes, hash
  `08ef3caae2fce397f42e2494261daed6775df61229f02638b14f8c54a94c0879`).
- Foreground auto-update check: `UpdateManager.autoCheck` runs in
  `onCreate` and `onResume`; manifest + APK remain ECDSA/package/cert verified
  (`apk-update.json` asset hosted by worker/release session).
- Fly watcher + Discord reporting remain active for guard-change visibility.

## Android v4.7.1–v4.7.4 (2026-12-19) — gate restored + Script-only patch

- **v4.7.1 (`21f243d`, vc29):** v4.7 gate removal reverted; restored
  `shouldInterceptRequest` filename/SHA-256 verify, `blockGuardUpdate` block/reload/report,
  and page lobby/match guard gate. Kept raw timer/rAF capture and heartbeat-preserving
  9007 shield (drops non-`guard-beat` only).
- **v4.7.2 (`fa2c217`, vc30):** after raw SHA matches signed policy, applies PC
  GuardPatcher digest-neutral edits to the Script response: strip `debugger;`, rewrite
  top-level ForeignWatch `)try{Xt(window)}catch` -> `)try{void 0}catch`. No host-flag /
  allowlist / `__pb` patch on Android.
- **v4.7.3 (`723bcea`, vc31):** page.js storage-quota override avoids guard
  Incognito/Private false positive in WebView/LDPlayer.
- **v4.7.4 (vc32):** patch only when `Sec-Fetch-Dest: script`; guard `fetch()`/`XHR`
  requests (guard integrity `Sn`/`ln`, opcodes 9094/9095) receive verified original
  bytes, matching PC `resourceType=="Script"` rule. Non-script requests still enforce
  filename/SHA gate.
- Watcher gate unchanged: only guards passing allowlist + host-flag + debugger +
  ForeignWatch + attest-outside + export-count + `node --check` get signed policy.
- Artifact: `PBStealthMobile/dist/YORUR5R5 PB-Mobile v4.7.4.apk`, size 3,928,444,
  SHA-256 `37a463a3a281de201b802f159f33ab1159bb3df80f8f8c1937b7b69b84881832`,
  webview.bin `48212dfb28ae27510c8b4347daf656bafe82974fc62aa4f2212808978cf1897b`.

## Android v4.8.0 (2026-12-19) — fresh PC v0.8.26 port

- Full PC GuardPatcher applied after policy SHA verify on Script responses:
  allowlist + host flag `!0` + debugger strip + ForeignWatch disable
  (Script-only via `Sec-Fetch-Dest: script`; fetch/XHR get verified original).
- New page.js reads `window.__pb` debug handles; removed pb.attest map/prototype
  hooks and 9007 shield; UA normalizes Chrome Android by stripping `; wv)`.
- Artifact: v4.8.0/vc33, SHA-256
  `ad0e948211a29f0ddb2446fa9dd721fc9b70c46d7456ccc0f889ab74faa7de29`,
  webview.bin `d3ee8e95a30490feb82a281c067ae2be637f4549be85a0ae51e16697df37a254`.


## 2026-12-25 ? guard rename to `slotCore-CugpYYeR.js` + prefix-agnostic resolver

- Live guard bundle renamed: `slotCore-CugpYYeR.js` (56,219 B, SHA-256
  `a5ec00ba4c01197ed9e86523a4462936ece5282906e6fbe860e1f8a783229d5b`).
  `/index.html` modulepreloads it; `index-DBe4cbWK.js` imports it statically.
- New central resolver `scripts/pb/guard-resolve.mjs`: discovers the guard from
  the modulepreload graph by `pb.attest` markers, independent of file-name
  prefix. `guard-watch.mjs`, `refresh-guard.mjs`, `pin-guard.mjs`,
  `make-guard-policy.mjs`, `guard-patch-core.mjs` all use marker-based or
  broadened name checks.
- Policy / client validators now accept any safe bundle name
  (`^[A-Za-z0-9_-]+\.js$`): payload `background.js` intercepts only the file
  pinned by signed policy; Android `GuardPolicy*` (marcro + pro) same regex and
  new default pin.
- `guard-watch.mjs` sends `urgent: true` on `status=ok` so the worker posts
  the update to `#guard-alerts` (previously only `#guard-change-report`).
- Full runbook: `docs/GUARD_UPDATE_2026-12-25.md`.

## 2026-12-25 later — guard rotated again + PC done

- Live guard rotated again: `slotCore-CugpYYeR.js` -> `slotCore-BR0xPf0R.js`
  (56,219 B, SHA-256 `af9999de2079e0c5c7731bd042a35bf3b77442c7776627ed95228a349cc60ee9`,
  index `index-Bgo0sZjw.js`). Fly watcher auto-signed policy seq
  `1798162975891` (notes `gate=g0 dbg=1 fw=1`); `/api/v1/guard-policy` in sync.
- PC `PBStealth` v0.8.54 updated for prefix-agnostic guard: `GuardPolicy.FileRe`
  generic, `GuardGate` default pin slotCore, `GuardPatcher`/`GuardFetchPatcher`
  pattern `*bundle/*.js*` matched against active policy file; live test passed
  (6 guard patches, no block/report; ESP/aim/trigger/item boost normal).
- PC guard-safety changes: NoRecoil/NoSpread were quarantined in v0.8.54 and
  are restored full 100% in v0.8.55 (guard `recoil-tamper` feed is weapon
  `recV`, left natural by `AssistJs`; live recoil test pending);
  `ReaderPayload`/`--inject` stay compiled out of `LEGACY_DEFAULT`; v0.8.55
  artifacts + hashes in `docs/GUARD_UPDATE_2026-12-25.md` section 6.
- Remaining: upload `payload:pc:latest`; rebuild Android (both) + iOS (both)
  clients; optional PC default-pin refresh to `slotCore-BR0xPf0R.js`.
- Details / artifacts / evidence: `docs/GUARD_UPDATE_2026-12-25.md`.
