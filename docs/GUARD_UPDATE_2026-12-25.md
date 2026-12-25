# Guard pipeline update — 2026-12-25 (prefix-agnostic `slotCore` + PC safety)

Status: **implemented, deployed, PC v0.8.54 tested live** (user confirmed features
normal). v0.8.55 (2026-12-25) restores NoRecoil/NoSpread full 100%: guard's
`recoil-tamper` reads weapon `recV` via `onRecoil`; `AssistJs` leaves
`recV`/`kick` natural, so the guard feed is unchanged. Live recoil test pending.
Remaining: Android/iOS client rebuilds, `payload:pc:latest` upload,
optional default-pin refresh, commits.

## 1. Guard rename history (same pipeline, no rebuild needed)

| When | Live guard | Bytes | SHA-256 | Index | Policy seq |
|---|---|---|---|---|---|
| morning | `slotCore-CugpYYeR.js` | 56,219 | `a5ec00ba4c01197ed9e86523a4462936ece5282906e6fbe860e1f8a783229d5b` | `index-DBe4cbWK.js` | `1798159378299` |
| later | `slotCore-BR0xPf0R.js` | 56,219 | `af9999de2079e0c5c7731bd042a35bf3b77442c7776627ed95228a349cc60ee9` | `index-Bgo0sZjw.js` | `1798162975891` |

- Old prefix `pb-guard-*.js` is gone. Guard markers unchanged:
  `Symbol.for("pb.attest")`, `sendCheatSelfReport`, `cheatReportBody`,
  `typeof location`, self-path `.set("bundle/<file>.js", [...])`.
- Second rotation (`CugpYYeR` -> `BR0xPf0R`) was picked up automatically by the
  Fly watcher: signed policy seq `1798162975891`, notes
  `auto guard rebuild; index=index-Bgo0sZjw.js gate=g0 dbg=1 fw=1`.
  PC v0.8.54 patched the new name live without rebuild
  (`slotCore-BR0xPf0R.js 56219->56170 bytes allowlist:True`).

## 2. Prefix-agnostic pipeline

Single source of truth: **`scripts/pb/guard-resolve.mjs`**.

- Reads `/index.html`, collects `modulepreload` / script `bundle/*.js`
  candidates (fallback: static imports of `index-*.js`), identifies the guard by
  `pb.attest` markers + self-path match (not filename prefix).
- Exports `resolveGuard()`, `isGuardSource()`, `guardFileFromSource()`,
  `isGuardFile()` (`^[A-Za-z0-9_-]+\.js$`).
- CLI: `node scripts\pb\guard-resolve.mjs [--base URL] [--json] [--out file] [--policy <worker>/api/v1/guard-policy]`.

Wired into:

- `scripts/guard-watch.mjs` — Fly watcher (60 s loop): resolves guard, debounces
  new guard/sha over 2 consecutive polls (`pending 1/2`), runs structural gate
  (allowlist needle, host flag, debugger strip, foreign-watch disable, attest
  safety, export count, `node --check`), signs `guard-policy.json` (ECDSA
  P-256), uploads to latest `rlrclt/pb-native-releases` release asset, notifies
  worker (`urgent:true` on `ok` -> `#guard-alerts`). Errors post an `error`
  heartbeat; existing policy is untouched.
- `scripts/make-guard-policy.mjs` — accepts any safe bundle name.
- `scripts/guard-patch-core.mjs` — `firstGuardName()` reads `pb.attest` self-path.
- `scripts/refresh-guard.mjs`, `scripts/pin-guard.mjs` — resolver / marker-based.

Worker `pb-license-server` (`discoard/license-server/live-download/worker.js`):

- `GET /api/v1/guard-policy` proxies `guard-policy.json` from the latest GitHub
  release asset (no-store).
- `POST /api/v1/guard-watch-event` (`status:"check"`) renders the structured
  Discord embed: state title/color, fields Guard / SHA-256 / Index / Policy seq
  / old file, and `สถานะ watcher` line (round, ms, candidates, policy age,
  uptime, last change, next check, index changed).

## 3. Client / payload status

| Target | Platform key | Source status | Payload KV | Build needed |
|---|---|---|---|---|
| PC `PBStealth` | `pc` | done + live tested (0.8.54) | local `pc-payload.bin` ready; **not uploaded** | rebuilt 0.8.54 |
| APK macroc `PBStealthGecko-marcro` | `android_macro` | Java validators generic + default pin | updated `payload:android_macro:latest` SHA `496A56BB...12D91` | rebuild APK only |
| APK pro `PBStealthGecko` | `mobile` (payload `android`) | **v0.4.1 guard + FPS only** — minimal 1-edit guard patch (foreign-watch disable only; no attested body edits), non-enum rAF guard, auto clear shootingpoint site data (`pbweb.mac`/`pbweb_bid`) before game to stop `browser-evade` | **updated** `payload:android:latest` SHA `2eb7b20e...479a3` (7,720 B, read-back verified) | rebuilt v0.4.1 (ARM 116 / emu 117); not device-tested |
| iOS pro `PBStealthIOS` | `ios` | **done source 2026-12-25** generic `slotCore-*` policy + auto guard + 60s heartbeat/lockdown + platform reporting; safe payload defaults | **updated** `payload:ios:latest` SHA `61b42123...c5443` (105,870 B, read-back verified) | Swift source changed; **IPA rebuild required on macOS** |
| iOS macroc `PBStealthGecko-marcroIOS` | `ios_macro` | **done source 2026-12-25 v0.8.20** generic `slotCore-*` auto guard + lockdown heartbeat + platform reporting + rAF FPS unlock | **updated** `payload:ios_macro:latest` SHA `d0eb8450...1d09` (102,200 B, read-back verified) | Swift source changed; **IPA rebuild required on macOS** |

All Android/iOS clients need one rebuild to drop the hard-coded
`^pb-guard-...` validator and old default pin; after that guard renames are
policy-only.

Payload/client rules:

- `discoard/payload-macro/src-readable/background.js`:
  `GUARD_FILE_RE = /^[A-Za-z0-9_-]+\.js$/`; intercepts `/bundle/<file>.js` only
  when `<file> === activeGuardFile` from signed policy; default pin
  `slotCore-CugpYYeR.js` is fallback only.
- Android `GuardPolicy*.java` (marcro + pro): `FILE_RE = ^[A-Za-z0-9_-]+\.js$`,
  default pin `slotCore-CugpYYeR.js` / `a5ec00ba...29d5b`.
- Guard policy: seq `1798162975891`, `slotCore-BR0xPf0R.js`,
  sha `af9999de...60ee9`, `min_app 0.8.19`; `/api/v1/guard-policy` in sync.

## 4. PC `PBStealth` changes

- `GuardPolicy.cs`: `FileRe = ^[A-Za-z0-9_-]+\.js$`.
- `GuardGate.cs`: default pin `slotCore-CugpYYeR.js` + sha `a5ec00ba...29d5b`
  (fallback only; live policy authoritative); added `MatchesFile`,
  `TryBundleFile` (`/bundle/*.js` name extraction), `TryBeginPolicyRefresh`
  (10 s throttle).
- `GuardPatcher.cs` + `GuardFetchPatcher.cs`: `Fetch.enable` pattern
  `*bundle/*.js*`; intercept only the file matching `GuardGate.ActiveFile`;
  while the gate is open, an unknown bundle name triggers one signed-policy
  refresh before being treated as a non-guard script; non-guard scripts
  continue untouched. `PatchGuard` unchanged (its 3 flag regexes already match
  the slotCore bundle).
- Source of old gap closed: no more `*pb-guard-*.js*` / `Url.Contains("pb-guard-")`.

## 5. PC guard-safety changes (2026-12-25)

- **NoRecoil / NoSpread enabled in v0.8.55 (full 100%, live recoil test
  pending)**: guard has a direct `recoil-tamper` check (weapon classes
  `{3,4,10,18}`, >=12 shots, >=60% vertical recoil <0.8 deg) fed from weapon
  `recV` via `onRecoil(classType, recV/ec, extOn)`. `Probe.AssistJs` scales
  only camera look (`player.addLook`/`addRecoil`), instance `recoilPitch`
  shadow and `xhPrev` spread; it never touches `recV`/`kick`, so the guard
  feed stays natural (auto `vertAngle` 1.8-2.5 deg per shot, `vertCount=0`).
  `BuiltinEsp.RecoilAssistEnabled = true`, `RecoilAssistMaxLevel = 1.0f`,
  UI toggles/sliders and config load restored. If live log shows
  `recoil-tamper`, disable again via `RecoilAssistEnabled = false`.
- **ReaderPayload / `--inject` removed from customer builds**:
  - `ReaderPayload.cs` wrapped in `#if !LEGACY_DEFAULT`
  - `Bootstrap.cs`: `--inject` option, inject branch, `OnCdpEvent` console
    frame reader (`sffx.frame`), `SetPageAim` symbol eval and `sffx:` log
    compiled out under `LEGACY_DEFAULT`; customer build uses `Probe`/`StealthProbe`
  - Reason: guard `toolTraces` regex `/^(?:sffx\.|pb\.pmap\.|pb\.ui\.|sf\.p$)/`
    flags those symbols as automation
  - Verified compiled DLL + customer EXE contain none of `sffx`, `pb.pmap`,
    `ReaderPayload`, `--inject`
- **Kept unchanged**: ESP, aim, triggerbot, item boost, mobile bypass,
  capture guard, FPS overlay, signed policy, 4-point guard patch. Audit found
  no direct guard-check collision (external overlay; trusted SendInput;
  instance-only state hooks; `__pb.*` allowlisted).
- **Do not add guard-blocking code**: `Ae` (ClientSentinel), `Te` (heartbeat),
  `_x` (self-report), `c2`/`n2` (attest/data-guard) are inside `pb.attest`;
  `patchedNatives`, `proto-tamper`, `const-tamper`, `symbolGlobals` detect
  wrappers/native/prototype/constant/clock edits.

### Operational rules (customers)

1. Ship only `LEGACY_DEFAULT` builds (`build-old.ps1` / `build-customer.ps1`).
2. Never open DevTools/F12 (Ctrl+Shift+I/J/C/K, Ctrl+U) in the game browser.
3. Never connect Playwright / Puppeteer / Selenium or `--enable-automation`.
4. Never use incognito/private profile (guard blocks the game).
5. Keep aim/trigger defaults realistic (aim FOV 8 deg / smooth 35; avoid
   wide-FOV instant snapping and trigger-spam — server behavioural risk).
6. Do not patch guard functions / WebSocket heartbeats / `pb.attest` bodies.

## 6. Build artifacts (PC v0.8.54)

- `PBStealth/dist/PBStealth-0.8.54.exe` — 147,770,887 B — SHA-256
  `5E06D2E5684D04A16FD4E06166C262F1146FE5C0E9627840D8CABFB8D42918EC`
- `PBStealth/bin/Release-old-protected/PBStealth.dll` — SHA-256
  `63A5182477A4BE1E5CE5A44C336D518057B0F382818AD852E96FF8D8271D21AD`
- `PBStealthHost/build/pc-payload.bin` — 1,971,961 B — SHA-256
  `D2F73C583A75B6D41982DB1D77AF1FB4AD3535F963B676B93853DB4A016665FE`
  (local only; **not uploaded to KV**)
- Selftest on live slotCore: `OK: 56219 -> 56170 bytes, allowlist=True`.

### v0.8.55 (NoRecoil / NoSpread restored)

- `PBStealth/dist/PBStealth-0.8.55.exe` — 147,774,983 B — SHA-256
  `f36828026f0937739225fc8549fe3b8345a496ecf6e18031bab2eadd3bd3f7e4`
- `PBStealth/bin/Release-old-protected/PBStealth.dll` — 2,543,104 B — SHA-256
  `3b1fed51dc23d8fde40c6f33e5fdaa42df305364b977d171a7205ff530ce5793`
- `PBStealthHost/build/pc-payload.bin` — 1,972,701 B — SHA-256
  `3606ec9e70df2d79faf565cbf11e8b7033085f203281398cdefe0ed04aaca3e9`
  — **uploaded to Cloudflare EMERGENCY_KV `payload:pc:latest`**, read-back
  verified byte-identical.
- Build: 0 errors (3 pre-existing warnings); source changes limited to
  `BuiltinEsp.cs`, `Probe.cs`, `Program.cs`, `SettingsForm.cs`, version bump.

## 7. Live test evidence (PC v0.8.54, 2026-12-25 08:57–09:07 local)

- `guard policy: active seq=1798162975891 slotCore-BR0xPf0R.js af9999de2079 min_app=0.8.19`
- `fetch interception armed (bundle/*.js, active=slotCore-BR0xPf0R.js)`
- `guard patched: slotCore-BR0xPf0R.js 56219->56170 bytes (#1..#6) allowlist:True`
- `guard gate: browser input unlocked after guard passed`
- `mobile bypass: spoof armed after guard ok, reloading`
- `guard policy: live matches cache ...` throughout; no `BLOCKED`, no
  `mismatch`, no guard report in the session.
- Aim loop evaluated (`fov=8deg smooth=80 visOnly=True`, one blocked target in
  ring = visibility raycast); one benign `continue error: Invalid
  InterceptionId` after reload, gate unaffected.
- User confirmed in-game ESP/aim/trigger/item boost work normally.
- Earlier 06:17 `BLOCKED pb-guard (not loaded)` was from pre-fix builds with
  stale policy before the live policy refresh / guard rename fix.

## 8. Admin lockdown / platform / live (2026-12-25)

- Worker `pb-license-server` (deployed `12c2b12a-4c7a-4638-bd10-1333b6d5a9cb`):
  - Lockdown state KV `lockdown:state` `{locked,message,updated_at,updated_by}`;
    `GET /api/v1/lockdown` public, `GET/POST /api/admin/lockdown` admin.
    KV payload `payload:pc:latest` v0.8.56 uploaded and read-back verified.
  - `/api/v1/activate`, `/api/v1/heartbeat`, `/api/v1/payload` reject with HTTP
    423 `{ok:false,reason:"lockdown",message}` while locked.
  - `POST /api/v1/activate` and `/api/v1/heartbeat` pass the client's actual
    platform (from request body/client/UA) into audit logs and live session
    records — not from the key's bound platform; `/api/admin/logs` returns
    `platform`; logs UI adds platform column.
  - Live sessions KV `live:<KEY>` TTL 240s written on activate/heartbeat/payload
    with key, hwid, platform, game, client, app_version, ip, action, last_seen;
    `GET /api/admin/live` lists current ones; dashboard UI polls every 15s.
  - Dashboard UI adds Lockdown card (status, message, ปิดระบบ/เปิดระบบ) and
    Live users card.
- PC v0.8.56: sends `platform=pc`, `client=YORUR5R5 Pc`, `app_version` in
  activate/heartbeat/guard-report; activation shows lockdown message;
  `HeartbeatCheck` returns Locked/Message; mid-play lockdown locks features,
  shows NoticeForm, closes browser and exits. Host/CLI payload fetch shows
  server message on HTTP 423.
- Mobile source (pending rebuild): Android marcro `LicenseClient` platform
  `android_macro` + client label; iOS pro/marcro License.swift send
  platform `ios`/`ios_macro` + client + app_version.
- Artifacts: `PBStealth/dist/PBStealth-0.8.56.exe` — 67,826,940 B — SHA-256
  `723441485a3ff18d55348de4ebe8f2518cda16a503c03a4bd34ef962be6d36f2`
  (rebuilt with `EnableCompressionInSingleFile=true`; separate payload
  unchanged);
  protected DLL 2,545,664 B — `4abdfc5fe26a1c9fcde30afea35f777cfd457e3c3205042409a649cbb61dbd0a`;
  payload 1,973,800 B — `4712b5c4de107a4afe66b719af1f8f1ef8252fbfe66e18afb9fee0b23104fbbc`
  (KV `payload:pc:latest`, read-back verified).

## 9. Remaining

1. Live-test PC v0.8.55 NoRecoil/NoSpread: fire 12+ auto shots hipfire (class
   AR/SMG/MG etc, no silencer), verify no `recoil-tamper` report/block in
   `%LOCALAPPDATA%\PBStealth\PBStealth.log`; confirm recoil/spread feel.
2. PC payload uploaded 2026-12-25: KV `payload:pc:latest` =
   `3606ec9e70df2d79faf565cbf11e8b7033085f203281398cdefe0ed04aaca3e9`
   (verified). Customers on the `/pc` zero-payload launcher pick it up on next
   launch; standalone `PBStealth-0.8.55.exe` is the direct-send artifact.
2. Optional next build: update PC default fallback pin to current live
   `slotCore-BR0xPf0R.js` / `af9999de...60ee9` (online policy already overrides
   the stale `CugpYYeR` fallback).
3. Rebuild Android (both) + iOS (both) per client matrix in section 3.
4. Commit changes (none committed yet).

## 10. Future guard update runbook

```powershell
cd C:\Users\YoruDekD\Documents\PB-old-checkpoint1

# 1) Check live guard vs policy (marker-based, prefix-agnostic)
node scripts\pb\guard-resolve.mjs --policy https://pb-license-server.l41nzxgen1c3.workers.dev/api/v1/guard-policy

# 2) Optional dump for audit
node scripts\pb\guard-resolve.mjs --out artifacts\live-scan\guard.js

# 3) Dry-run watcher (resolve + gate + sign, no upload)
$env:GH_TOKEN = "<gh token contents:write on rlrclt/pb-native-releases>"
node scripts\guard-watch.mjs --dry-run

# 4) Publish signed policy + notify worker
node scripts\guard-watch.mjs
```
