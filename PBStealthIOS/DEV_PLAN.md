# PBStealthIOS — Engineering, Stability, Backend Hardening & Anti-Cheat Evasion Plan

- **Created:** 2026-12-26 · **Revised (rev 2 + rev 2.1):** 2026-12-26 — evidence pass over the live dump complete (`docs/IOS_ANTICHEAT_MODEL.md`, `docs/AC_ANCHORS.md`, `docs/ATTEST_LISTS.md`); AC-3/AC-8 corrected, the game's own `pbPointer` / `__pbIosIn` iOS input bridge found, Phases 5–9 partially implemented (see §6 Status) — anti-cheat evasion layer added (§1.3, Phases 4–9, §4.3–§4.5, §5)
- **Target Project:** `PBStealthIOS` (iOS 15+ Swift / `WKWebView` client, platform `ios`), `PBStealthGecko-marcroIOS` (platform `ios_macro`) & `serverlicens+discoard` (Cloudflare Worker / D1 / R2 / Discord backend)
- **Related Architecture Reference:** `docs/ARCHITECTURE-V2-PRODUCTION-READY.md`, `docs/ios-performance-plan.md`
- **Anti-cheat evidence base (rev 2):** live guard dump `artifacts/live-scan/slotCore-Bt-v408P.js` + full bundle dump `dump-shootingpoint/resources/shootingpoint.xyz/bundle/` (574 files) documented in `dump-shootingpoint/ANTICHEAT-DOCS.md`; decoded guard string table `artifacts/tmp/guard-strings-decoded.txt`; prior analysis `docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md`, `docs/GUARD_WIRE_SHIELD_2026-12-25.md`, `docs/BYPASS_PRINCIPLES.md`, `docs/EXTERNAL_GUARD_BYPASS_PLAN_2026-12-25.md`, `docs/GUARD_UPDATE_2026-12-25.md`, `docs/PBSTEALTH_SYSTEM_MAP_2026-12-25.md`, `docs/APK_HARDENING.md`; PC reference implementation `PBStealth/GuardWireShield.cs`, `PBStealth/GuardPatcher.cs`, `PBStealth/Probe.cs`; iOS injection path `PBStealthIOS/scripts/gecko-prelude.js` + `gecko-epilogue.js` and `serverlicens+discoard/payload-macro/src-readable/background.js`
- **Phase numbering note:** Phases 1–3 are unchanged from rev 1. The anti-cheat layer is added as **Phases 4–9**. QA (previously summarised as "Phase 4") stays in §4 and is extended with §4.3–§4.5.

---

## Scope & Exclusions

### In Scope
1. **iOS App Maintenance, Lifecycle & Stability (`PBStealthIOS`)** — fixing broken build scripts, `WKWebView` memory leaks, heartbeat network resilience, orientation conflicts, dead-code removal, and standard client transport/integrity hardening.
2. **Backend Storage, Quota Resilience & Access Control (`serverlicens+discoard`)** — eliminating Cloudflare KV daily-quota outages (`code 10048`), enforcing platform/tier entitlement checks, fixing unauthenticated/non-timing-safe routes, and resolving policy split-brain.
3. **Release Versioning, iOS Distribution & Discord Reliability** — SemVer immutable releases with instant rollback, fixing `.ipa` download MIME/filename bugs, adding an iOS release manifest route, and hardening Discord interaction handling.

### In Scope (added in rev 2)
4. **Anti-Cheat Evasion Layer (iOS clients + iOS payloads)** — the full evasion stack for `shootingpoint.xyz`: guard-surface baseline on `WKWebView`, guard bundle patching and its delivery channel, wire-level report suppression and telemetry spoofing (opcodes 9007 / 9003 / 9030 / 9096 / 9094-9095 / 9097-9098), input-trust and device coherence, browser-identity / ban-evasion hygiene, cheat payload construction (ESP / aim / trigger / no-recoil / item hooks plus their behaviour caps), and the port matrix from the PC `RuntimeApp` (`PBStealth`) bypass to iOS.

### Out of Scope (Excluded)
- Attacks on other players (account takeover, credential theft, actions aimed at a named real player or guild), and anything outside the `shootingpoint.xyz` client and our own license backend.
- **Server-side behavioural detection is not bypassable from the client and is not claimed here.** Statistics replay, damage/accuracy review and the GM panel auto-ban kinds (`aim-ban`, `behaviour-ban`, `speed-ban`, `hook-ban`, `tool-ban`) run on data the client never sees. The evasion layer covers the *client* detection surface; behaviour caps (Phase 8) reduce, not remove, that exposure.
- P2P / light-match host anti-cheat (`worker-yMB_xnTT.js`) is **not** patched: it runs in its own worker context with a copied-worker fallback. The iOS design avoids hosting and applies behaviour caps instead (see `docs/EXTERNAL_GUARD_BYPASS_PLAN_2026-12-25.md` §4).

---

## 1. Current Audit Findings (Verified in Codebase)

### 1.1 `PBStealthIOS` Client & Build Issues
| ID | Severity | Location | Finding |
|---|---|---|---|
| **IOS-1** | P0 | `PBStealthIOS/scripts/build.sh:11-14`, `scripts/sync-webview.mjs` | Local macOS build script invokes `sync-webview.mjs`, which expects removed `../PBStealthMobile/app/src/main/assets/webview.bin` and removed `PBWebviewSHA256` key in `Info.plist`, causing local builds to fail (`codemagic.yaml` bypasses `build.sh`). |
| **IOS-2** | P0 | `PBStealthIOS/Sources/GameViewController.swift:1533-1548`, `License.swift:93-141` | `pollHeartbeat()` runs every 60 s with **0 retries** and treats transient network errors (`data == nil` / timeout) identically to license revocation or HTTP 423 lockdown, immediately calling `handleLicenseLost()` and tearing down the active `WKWebView`. |
| **IOS-3** | P1 | `PBStealthIOS/Sources/GameViewController.swift:577, 113-118` | `WKUserContentController.add(self, name: "pb")` creates a strong reference cycle (`WKWebView` → `WKUserContentController` → `GameViewController`), and `deinit` never removes the message handler, leaking the controller and WebView across rebuilds (`cleanAllAndReload`, `handleLicenseLost`). |
| **IOS-4** | P1 | `PBStealthIOS/Sources/AppDelegate.swift:11-15`, `GameViewController.swift:89, 151-160` | `AppDelegate.supportedInterfaceOrientationsFor` unconditionally returns `.landscape`, conflicting with `GameViewController` setting `allowPortrait = true` for the login screen. |
| **IOS-5** | P1 | `PBStealthIOS/Sources/AssetVault.swift:8-10, 103-109`, `AssetKeyStore.swift` | Static key derivation constants are embedded in `AssetVault.swift` while `asset_key_b64` stored via `AssetKeyStore.swift` is unused; `X-Payload-Sha256` verification is skipped silently if the response header is missing or malformed. |
| **IOS-6** | P1 | `PBStealthIOS/Sources/GameViewController.swift:557-560`, `Resources/ios-polyfills.js` | `ios-polyfills.js` is loaded from the app bundle with no SHA-256 integrity verification prior to injection. |
| **IOS-7** | P2 | `PBStealthIOS/Sources/FpsUnlocker.swift`, `EspOverlayView.swift` | `FpsUnlocker` `CADisplayLink` continues firing while the app is backgrounded/inactive (`willResignActive` is not observed); private WebKit selectors (`_updateVisibleContentRects`, `_features`) lack iOS-version availability guards and error telemetry. |
| **IOS-8** | P2 | `PBStealthIOS/project.yml:38`, `Sources/WebviewCrypto.swift`, `GameViewController.swift:22-30, 1490-1515` | Dead code and stale dependencies remain: `AuthenticationServices.framework` (removed from code in v1.8.5), `WebviewCrypto.swift` (legacy `PBWV2`/`PBWV4`), unused `bridgeShim` / non-gecko branch in `sendCfg()`, and verbose `NSLog` statements active in Release builds. |
| **IOS-9** | P2 | `PBStealthIOS/scripts/pack-ios-payload.mjs:15`, `scripts/sync-gecko.mjs:15` | Scripts reference the deleted `PBStealthGecko/` directory, breaking local asset/test scripts (`test-poll-scheduler.mjs` check #7 fails with `ENOENT`). |

### 1.2 `serverlicens+discoard` Backend, Storage & Discord Issues
| ID | Severity | Location | Finding |
|---|---|---|---|
| **SRV-1** | P0 | `serverlicens+discoard/license-server/live-download/worker.js:5525-5534` | `POST /api/v1/payload` calls `env.EMERGENCY_KV.get(...)` **without `try/catch`** before falling back to `LAUNCHER_R2`. When KV hits the daily free-tier operation cap (`code 10048` / HTTP 429), the uncaught exception aborts the request (HTTP 400) and **never reaches `LAUNCHER_R2`**, causing a multi-platform outage. |
| **SRV-2** | P0 | `worker.js:5551-5569` | `PUT /api/admin/payload` writes only to `EMERGENCY_KV` (never `LAUNCHER_R2`) and checks `adminKey !== env.PB_ADMIN_KEY` outside the timing-safe `/api/admin/` auth router (`L5946`). |
| **SRV-3** | P0 | `worker.js:540-654, 5510-5524` | **Missing platform entitlement enforcement:** `D1LicenseDb.activateKey()` and `heartbeatKey()` record `clientPlatform` for logging/live sessions only and never validate it against `keys.platform` or `keys.game_platforms`. A key issued for one platform/tier can activate and fetch assets for another. |
| **SRV-4** | P1 | `worker.js:5414-5425` | `GET /api/v1/guard-policy` serves `LAUNCHER_R2.get("guard-policy.json")` before checking GitHub releases. Any stale object in R2 silently shadows newer signed releases. |
| **SRV-5** | P1 | `worker.js:5927-5934` | `POST /api/v1/guard-report` has **no authentication or rate limiting** (only 90 s dedupe), allowing unauthenticated spam into D1 `audit_logs` and `DISCORD_GUARD_CHANGE_WEBHOOK`. |
| **SRV-6** | P1 | `worker.js:5510-5549` | `POST /api/v1/payload` invokes full `dbx.activateKey()` on every fetch instead of validating a short-lived signed session token, mutating activation state and duplicating `activate_ok` audit entries. |
| **SRV-7** | P1 | `worker.js:3913, 5690, 5803, 5828`, `L2382` | **Broken iOS IPA distribution:** `GET /api/v1/client-download` defaults fallback filenames to `${tag \|\| "download"}.exe`; `proxyDownload()` lacks `.ipa` MIME handling; no `/api/v1/ios-update/manifest` exists; Discord `buildDownloadData()` omits auto-download entries. |
| **SRV-8** | P2 | `worker.js:2463-3773`, `discord-interactions.ts`, `worker.js:4243, 4807` | Live Discord interaction handler lacks interaction-ID idempotency deduplication and fetch timeout/retry (implemented only in unused `discord-interactions.ts`); alert copy (`L4807`) is outdated; embedded `EMERGENCY_SNAPSHOT` (`L4243`) is frozen at 2026-12-16. |
| **SRV-9** | P2 | Storage layout (`payload:<plat>:latest` / `payloads/<plat>/latest.dat`) | Single mutable `latest` object per platform with no SemVer versioning, signed release manifest, staged canary rollout, or instant rollback pointer. |

---

### 1.3 Anti-Cheat Evasion Gaps (iOS client, iOS payload, live guard)

Derived from the live guard (`slotCore-Bt-v408P.js`, 56,219 B, policy seq `1798162975891`) and the current iOS injection path, cross-checked against `dump-shootingpoint/resources/shootingpoint.xyz/bundle/` and the decoded guard string table (`artifacts/tmp/guard-strings-decoded.txt`). String indices cited as `#NNN` refer to that table.

| ID | Severity | Location | Finding |
|---|---|---|---|
| **AC-1** | P0 | `PBStealthIOS/scripts/gecko-epilogue.js:13-22` | The patched guard is delivered as a **`blob:` module** (`URL.createObjectURL(new Blob([…]))`) plus an injected inline `<script type="importmap">` that is never removed and whose blob URL is never revoked. The live guard keeps a DOM/resource audit — `MutationObserver`, `addedNodes`, `script[src]`, `link[rel="modulepreload"]`, `getEntriesByType`, `createObjectURL`, `revokeObjectURL` are all decoded string-table entries — and its finding templates read `userscript "…"` and `foreign code: …`, so the patch channel is itself reportable. Its stack classifier (`Ut`/`Yt` @ guard 3364, `nx` @ 3711, `Wt` @ 14830) collects frame URLs matching `Yt=/((?:https?\|[a-z-]*extension\|webkit-masked-url\|user-script\|app\|file\|blob\|data\|content\|capacitor\|about\|resource)(?::\|%3A)\S*?\|<anonymous>)(?::\d+){1,2}\)?$/i` and only clears them through a same-origin `.js` test (`Rt`), i.e. `blob:`/user-script frames are precisely the shapes our injection produces. |
| **AC-2** | P0 | `gecko-prelude.js:3-4,160,182,242,316`, `GameViewController.swift:570,573`, `gecko-epilogue.js:22`, `GameViewController.swift:1099` | **Eight enumerable page-world globals** are created on the game origin: `__pbGeckoBooted`, `__pbPoll`, `__pbPollMs`, `__pbGeckoBridge`, `__pbGuardPatched`, `__pbGuardPreload` (deleted at `gecko-epilogue.js:5`, but live between documentStart and epilogue), `__pbUnlockFps`, `__pbFabFwd`. The guard's audit reads own **names and symbols** (`getOwnPropertyNames`, `getOwnPropertySymbols`, finding `unknown-global`) and its `__pb.*` allowance (`mx` @ guard 29038, `Pe=/^__pb.*$/`, combined as `Ye=(e,t)=>mx.test(e) \|\| t&&Pe.test(e)` @ 29238) applies **only when the patched host flag is truthy** — so global hygiene depends entirely on the AC-5 patch landing. |
| **AC-3** | P0 — **fix found in the game itself** (`pbPointer` / `window.__pbIosIn`) | `GameViewController.swift:1092-1159` (`forwardFabTouch`), `dump-shootingpoint/.../physicalInput-BnRY6vV2.js` @11260 | FAB look/drag is injected as **untrusted** `PointerEvent`/`TouchEvent` via `evaluateJavaScript`. Live `physicalInput-BnRY6vV2.js` requires `isTrusted` in every trust predicate (`Xe` @ 16102 keyboard, `He` @ 16225 mouse, `pointer()` → `finger()` @ 16552 for `pointerType==="touch"`), and `roomInputDevice-B6grv0tJ.js` opens its input handler with `if(!l.isTrusted)return;`. Net effect: a device claiming mobile emits **zero trusted input** for a whole match plus thousands of untrusted events — and the guard counts them (`input-synthetic` finding with `INPUT_SYNTHETIC_MIN`, decoded entries `untrusted`, `untrustedTotal`, `untrustedByType`, message `… synthetic input events (…)`). |
| **AC-4** | P0 | `serverlicens+discoard/payload-macro/src-readable/background.js` (no opcode handling present), `PBStealthIOS/scripts/*` | **The wire shield is not ported to iOS.** PC drops every non-`guard-beat` cheat report and normalises 9003/9030/9096 (`PBStealth/GuardWireShield.cs`, `docs/GUARD_WIRE_SHIELD_2026-12-25.md`), while the iOS/macros payload only patches guard source (`background.js:136-168`) and its Gecko interception (`background.js:245-253`, `webRequest.onBeforeRequest` + `filterResponseData`) is **inert on WKWebView**. Every guard finding raised on iOS therefore reaches the server on opcode **9007** (`L0=9007` @ guard 25679, sink `sendCheatSelfReport` @ 46343, sibling strings `cheatReportBody` @ 46109 / `patchedNatives` @ 46265 / `ClientSentinel` @ 45541 / `GuardBeatTimer` @ 45728). |
| **AC-5** | P0 | `background.js:137-168`, `gecko-epilogue.js:11-12` | The iOS edit set is the **full 4-edit PC set** (`__pb.*` allowlist needle `141`, host flag `!0` `158`, `debugger` strip `165`, foreign-watch disable `166`). Android deliberately cut this to **one edit** in v0.4.1 (`docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md` §4) because forcing the host flag exposes the game's own debug handles — `window.__pb`, `__pbAttest`, `debugHandles` are all decoded guard strings. iOS *does* read `window.__pb` (`background.js:263,1269`), so the flag is load-bearing: the edit set must be re-decided against Phase 4/6 evidence, not inherited from PC. |
| **AC-6** | P0 | `project.yml:4-5` (`iOS 15.0`), `gecko-epilogue.js:16-21`, `GameViewController.swift:1594-1626` | Import maps need WebKit **16.4+**. On iOS 15 the importmap node is ignored and the guard executes **unpatched**, yet `verifyGuardContent` still reports `guardok` because it verifies the *prefetched* bytes rather than the *executing* module → silent false-pass: the client believes it is shielded while every finding still fires. |
| **AC-7** | P1 | `GuardPolicy.swift:14-15,53-59`, `GameViewController.swift:1628-1682` | Guard identity is **pin-only and fail-hard**: `isApproved()` demands an exact filename, so each deploy-time rename (twice on 2026-12-25 alone) hard-blocks iOS (`blockGuardHard` → exit dialog) until a new signed policy lands. PC identifies the guard **by content markers** (`pb.attest` + any of `sendCheatSelfReport`, `cheatReportBody`, `sendGuardBeat`, `guardProbes`, `patchedNatives`, `guard-beat`, `pb-ac-telemetry-v1`, `GuardBeatTimer`, `ClientSentinel`) and fails open after 55 s (`GuardGate.MarkBypass`). |
| **AC-8** | P1 | `background.js:1341-1348`, `1046`, `1314-1333` | Payload hooks **replace game functions in place** (`pl.addLook = function (t,e) {...}`, weapon `reloadTime`/`switchTotal` shadows). 59 of the 65 dumped JS bundles register their own `pb.attest` function lists (verified across the dump: `perfReport`, `physicalInput`, `roomInputDevice`, `pb-base`, `roomClient`, `testBots`, `touchDevice`, `qualityTier`, `slotCore`, …) and opcode 9097 accepts **path-based** challenges (`p={Prove:0,Locate:1,Dump:2}` @ guard 24221, with the `Ie` validator for `bundle/*.js` paths). The decoded table also carries `pb-own-hook`, `replaced: `, `anon`, `desc`. Instance replacement leaves the captured attest digests intact, but an on-demand `Dump`/`Prove` of a hooked path resolves the live wrapper — that is the exposure. |
| **AC-9** | P1 | `GameViewController.swift:748-752` (`safariUA`), `:614`, `:1798-1801` | `customUserAgent` is hand-built as `Version/<major>.0 Mobile/15E148 Safari/604.1`, discarding the OS minor version, and reused verbatim for the Discord auth WebView. WebKit has no UA-CH, so `boot-C40Qgx-1.js` omits `br`/`cp`/`ca`/`cb`/`cm`/`cpv` while `9096.ua` carries our synthetic string — any deviation from what Mobile Safari sends on that exact build is a cross-session coherence break. |
| **AC-10** | P1 | `background.js:286,1275` (`__pbgPerf` on window), `1331-1333` (`__pbs` on player/weapon), `gecko-prelude.js:160` | State is stashed as **non-enumerable own properties on game objects**: invisible to `Object.keys`, still visible to `getOwnPropertyNames`, and the guard deep-walks the scene graph with accessor probes (`Ue=/matrixWorld\|projectionMatrix\|updateMatrixWorld\|uniformMatrix4fv\|__THREE__\|\.scene\b/` @ 29285, walker `Hx` @ 29392, bait `Ix` @ 29989, decoded `makeHeapBait`/`armStoreTrap`). Its tool-symbol screen `jx=/^(?:sffx\.\|pb\.pmap\.\|pb\.ui\.\|sf\.p$)/` @ 31793 also reads **symbol descriptions** (`Wx` @ 31905 normalises them). `docs/BYPASS_PRINCIPLES.md` §3.2 recommends exactly this stash pattern; on iOS the stronger primitive — an isolated `WKContentWorld` — is unused. |
| **AC-11** | P2 | `GameViewController.swift:434-441` (`wipeAllWebData`), `:340` (`confirmWipe`) | Identity reset is **manual, global and unscoped** (all `allWebsiteDataTypes()` for every origin, including Discord). Android v0.4.1 clears `COOKIES`, `DOM_STORAGES`, `AUTH_SESSIONS` **for `shootingpoint.xyz` only**, **automatically before the game opens** (`docs/GUARD_SLOTCORE_BAN_ANALYSIS_2026-12-25.md` §4), because `browserId-CSbIHQT1.js` persists a 12-hex id in `localStorage pbweb.mac` + `cookie pbweb_bid` and the GM panel auto-bans a returning banned id (`browser-evade`). iOS never wipes it by default. |
| **AC-12** | P2 | `Info.plist` `LSApplicationQueriesSchemes` (`cydia`, `sileo`, `zbra`, `filza`), `Integrity.swift:11-70` | The jailbreak probe set is declared **in the shipped plist** — a static self-documenting tell in the `.ipa`. `Integrity` verdicts are never reported to the backend nor fed to the guard gate, and there is no simulator or screen-capture check: the iOS counterpart of PC `PBStealth/CaptureGuard.cs` (`WDA_EXCLUDEFROMCAPTURE`) is missing, so ESP/AIM are visible in recordings and screenshots. |
| **AC-13** | P2 | `pack-ios-payload.mjs:18`, `AssetVault.swift:8-10` | **No iOS payload can be packed from this checkout.** The pro source dir `PBStealthGecko/src-readable/` is deleted (IOS-9), and the macro packer resolves its source **outside** the repo (`PBStealthGecko-marcroIOS/scripts/pack-ios-payload.mjs:17` -> `..\\..\\discoard\\payload-macro\\src-readable\\background.js`, which does not exist here). The anti-cheat layer written into `serverlicens+discoard/payload-macro/src-readable/background.js` therefore currently reaches **only `payload:android_macro`** (via `payload-macro/scripts/pack-ext.mjs`). Lineage verified: the packed background inside `PBStealthGecko-marcroIOS/build/ios-runtime.raw.js` is byte-identical to the repo copy up to the point where the AC module starts, so the two trees carry the same code and repointing the path is safe. The pro runtime is also recoverable — `PBStealthIOS/build/ios-runtime.raw.js` (114 KB) still contains `probeMain` / `aimStep` / `ctrlStep` / `patchGuardSource` (102,889-char background section). On top of that the blob is decrypted with a static cert-derived key and has **no signature over the ciphertext**. That payload is the code-execution channel into the game origin: an R2/KV write or a MITM of `/api/v1/payload` equals arbitrary JS on `https://shootingpoint.xyz`, so this channel must not also become a detection vector. |

---

---

## 2. Phased Development Plan

### Phase 1 — P0: Critical Reliability & Security Fixes (Backend + iOS Heartbeat/Build)

#### 1.1 Cloudflare Worker Storage Failover & Entitlement Gate (`serverlicens+discoard`)
1. **R2-first asset reads with fault-tolerant fallback (`worker.js:5525-5534`):**
   - Check `env.LAUNCHER_R2.get("payloads/" + plat + "/latest.dat")` first.
   - Wrap any fallback `env.EMERGENCY_KV.get(...)` call in `try/catch` so KV `code 10048` / 429 errors degrade cleanly instead of throwing HTTP 400.
   - Mirror existing `ios`, `ios_macro`, `android`, `android_macro`, and `pc` blobs into `LAUNCHER_R2`.
2. **Fix `PUT /api/admin/payload` (`worker.js:5551-5569`):**
   - Route through the timing-safe `timingSafeEqualStr` admin check (`L5946`).
   - Write uploaded artifacts to `LAUNCHER_R2` (`payloads/<plat>/<semver>.dat` + `latest.dat` pointer) and optionally update KV inside a non-fatal `try/catch`.
3. **Enforce platform & tier authorization (`worker.js:540-654, 5510-5524`):**
   - Validate requested `platform` against `keys.platform` and `keys.game_platforms` on `/api/v1/activate`, `/api/v1/heartbeat`, and `/api/v1/payload`.
   - Reject mismatches with HTTP `403` and typed code `{"ok":false,"reason":"platform_mismatch"}`.
4. **Harden `POST /api/v1/guard-report` (`worker.js:5927`):**
   - Require valid license key + bound HWID (or active signed token) and per-IP/per-key rate limits before inserting into `audit_logs` or triggering Discord webhooks.
5. **Eliminate policy split-brain (`worker.js:5414-5425`):**
   - Pick a single source of truth for `guard-policy.json` (or compare `seq` between R2 and GitHub release and serve the higher verified `seq`).

#### 1.2 iOS Build Repair & Network Resilience (`PBStealthIOS`)
1. **Fix `PBStealthIOS/scripts/build.sh`:**
   - Remove legacy `PBStealthMobile/scripts/obfuscate.mjs` and `scripts/sync-webview.mjs` invocations; align `build.sh` directly with `codemagic.yaml` (`xcodegen generate` → `xcodebuild` → `.ipa` packaging) and keep the zero-bundled-runtime assertion.
2. **Fix `pollHeartbeat()` transient network handling (`GameViewController.swift`, `License.swift`):**
   - Return structured error categories from `License.request(...)`: `.networkError`, `.server5xx`, `.unauthorized(reason)`, `.lockdown(message)`.
   - On `.networkError` / `.server5xx`: retry up to 3 times with exponential backoff + jitter (e.g., 3 s, 6 s, 12 s) and allow a configurable offline grace threshold (e.g., 2 consecutive missed 60 s intervals) before kicking the user back to the key screen.
   - On `.unauthorized` / `.lockdown`: immediately terminate the session and display the server message.
3. **Fix `AppDelegate` orientation conflict (`AppDelegate.swift:11-15`):**
   - Return `window?.rootViewController?.supportedInterfaceOrientations ?? .landscape` so `GameViewController`'s portrait login screen and landscape main view both work without UIKit warnings or clipping.

---

### Phase 2 — P1: `WKWebView` Lifecycle, Memory Management & Client Hardening (`PBStealthIOS`)

1. **Break `WKScriptMessageHandler` retain cycle (`GameViewController.swift`):**
   - Add a `private final class WeakScriptMessageHandler: NSObject, WKScriptMessageHandler` wrapper holding `weak var delegate: WKScriptMessageHandler?`.
   - Register `ucc.add(WeakScriptMessageHandler(self), name: "pb")` and explicitly call `webView?.configuration.userContentController.removeScriptMessageHandler(forName: "pb")` plus `removeAllUserScripts()` before replacing `webView` (`cleanAllAndReload`, `handleLicenseLost`, `deinit`).
2. **App lifecycle & `CADisplayLink` power hygiene (`FpsUnlocker.swift`, `EspOverlayView.swift`):**
   - Subscribe to `UIApplication.willResignActiveNotification` and `UIApplication.didBecomeActiveNotification` to pause `FpsUnlocker`'s `CADisplayLink` and overlay ticks while backgrounded.
   - Wrap private WebKit selector calls (`_features`, `_setEnabled:forFeature:`, `_updateVisibleContentRects`) defensively with iOS version checks and safe fallback to standard `CADisplayLink` only.
3. **Client transport & integrity hardening (OWASP MASVS alignment):**
   - **Mandatory hash check (`AssetVault.swift:103-109`):** fail closed if `X-Payload-Sha256` is absent, malformed, or mismatches the downloaded body.
   - **TLS / SPKI Pinning:** add a `URLSessionDelegate` pinning the server's leaf/intermediate SPKI hashes (with backup pin for rotation) for `/api/v1/*` requests.
   - **Per-session key lifecycle:** replace static embedded key constants in `AssetVault.swift` with per-session key agreement (ephemeral P-256 / X25519 ECDH or server-issued session key bound to the activation token) and clean up unused `AssetKeyStore` Keychain writes.
   - **Verify bundled `Resources/ios-polyfills.js`:** pin its SHA-256 at build time in `Info.plist` (or embed in Swift) and verify before registering the `WKUserScript`.
4. **Dead-code & release-build hygiene:**
   - Remove `PBStealthIOS/Sources/WebviewCrypto.swift`, `PBStealthIOS/scripts/sync-webview.mjs`, `AuthenticationServices.framework` from `PBStealthIOS/project.yml`, and the unreachable legacy `PB_BRIDGE` / non-gecko paths in `GameViewController.swift`.
   - Replace raw `NSLog(...)` calls with a helper compiled out under Release (`#if DEBUG`).
   - Add explicit teardown check for `discordAuthWebView` on `viewWillDisappear` / `deinit`.

---

### Phase 3 — P1/P2: Release Versioning, iOS IPA Distribution & Discord Hardening

1. **Immutable SemVer Releases & Instant Rollback (`serverlicens+discoard`):**
   - Adopt the contract defined in `docs/ARCHITECTURE-V2-PRODUCTION-READY.md`:
     - Store immutable artifacts at `releases/{platform}/{semver}/artifact.bin` + `manifest.json` (`version`, `min_app`, `sha256`, `created_at`, `changelog`, Ed25519 signature).
     - Maintain channel pointers (`channel:{platform}:stable`, `channel:{platform}:canary`) in D1/KV so rollback takes < 5 seconds without re-uploading files.
     - Add a short-lived signed entitlement/session token returned by `POST /api/v1/activate` and verified by `POST /api/v1/payload` (replacing repeated `activateKey()` mutations).
   - Keep Last-Known-Good (LKG) metadata/fallback handling and typed error codes (`ERR_KEY_INVALID`, `ERR_KEY_EXPIRED`, `ERR_PLATFORM_MISMATCH`, `ERR_RATE_LIMITED`, `ERR_LOCKDOWN`) synchronized across Swift and Worker models.
2. **Fix iOS IPA Download Pipeline (`worker.js`):**
   - Fix `GET /api/v1/client-download` (`L5803`) so fallback filenames respect the requested platform/URL extension (`.ipa` for `ios`/`ios_macro`, `.apk` for Android, `.exe` for PC) instead of hardcoding `.exe`.
   - Update `proxyDownload()` (`L3913`) to preserve `.ipa` filenames and set `Content-Type: application/octet-stream` with `Content-Disposition: attachment; filename="<name>.ipa"`.
   - Add `GET /api/v1/ios-update/manifest` and `GET /api/v1/ios-update/file/:ver/:file` backed by GitHub releases or R2, and include iOS releases in `/get` (`autoDownloadEntries()`) and Discord `buildDownloadData()`.
3. **Discord Reliability & Maintenance (`serverlicens+discoard`):**
   - Port interaction-ID idempotency deduplication (`IDEMPOTENCY` / D1) and `AbortController` timeout + retry logic from `serverlicens+discoard/discord-interactions.ts` into live `worker.js`.
   - Update outdated webhook copy (`worker.js:4807`) to reflect current iOS/Android/PC clients.
   - Automate or retire the stale 2026-12-16 `EMERGENCY_SNAPSHOT` (`worker.js:4243`) so emergency failover never serves months-old license states.
   - Update `docs/AI-OPERATIONS.md` and `PBStealthIOS/README.md` to match current D1/R2 reality and remove obsolete `webview.bin` / `PBStealthMobile` references.

### Phase 4 — Anti-Cheat Baseline: Measure What the Guard Sees on WKWebView (gate for Phases 5–8)

No evasion change ships before this phase produces evidence on a physical device.

1. **Parity harness** — `PBStealthIOS/scripts/ios-fp-baseline.mjs` + debug-only `Sources/AcProbe.swift`. Capture the same page in **Mobile Safari** and in the **app's `WKWebView`** on the same device/iOS build, then diff:
   - `Object.getOwnPropertyNames(window)` / `getOwnPropertySymbols(window)` deltas (AC-2).
   - `document.querySelectorAll('script')` (incl. `script[src]`, inline `textContent`), `link[rel="modulepreload"]`, and a `MutationObserver` trace over boot (AC-1).
   - `performance.getEntriesByType('resource'|'script'|'navigation')` — the `blob:` module entry of the patched guard must be visible here; quantify it.
   - Stack-frame shape: `Error.captureStackTrace`/`Error.prepareStackTrace` sample from a `setTimeout`, `requestAnimationFrame`, `addEventListener` callback defined in a `WKUserScript`, and inside a `blob:` module → record the exact source URL token each produces against the guard's own classifier regexes (`Yt` extractor, `Rt` same-origin-`.js` test in `slotCore-Bt-v408P.js` @ ~3236-3700). This is the single number that decides whether our runtime is `foreign-code`-reportable.
   - `navigator.{userAgent,platform,maxTouchPoints,hardwareConcurrency,deviceMemory,pdfViewerEnabled,webdriver,storage.estimate()}`, `window.webkit` shape (does `messageHandlers` enumerate our handler name?), `matchMedia` results for `(pointer: coarse|fine)`, `(any-hover: hover|none)`, `(any-pointer: fine)`, and the private-mode probe surface (`queryUsageAndQuota`, `webkitTemporaryStorage`, `storageWritable` are decoded guard strings, plus the localised incognito block messages found in the guard table — Thai/Indonesian/English — which means a false positive **hard-blocks play**, and the Android workaround from `docs/APK_HARDENING.md` §13 relies on `performance.memory`, which WebKit does not have).
2. **Findings-to-action map** — for every finding kind in the decoded table (`unknown-global`, `gl-hook`, `patchedNatives`, `proto-tamper`, `extra-canvas`, `chams-material`, `gl-depth`, `foreign-code`, `automation`, `input-synthetic`, `time-tamper`, `const-tamper`, `hp-tamper`, `speed-tamper`, `recoil-tamper`, `devtools`, `pb-own-hook`, `heap probe`, `attest probe`, `tool symbols`) classify: `REPORT_ONLY` (rides 9007) vs `LOCAL_ACTION` (`abandonStart`/`rt("guard")` in `boot-C40Qgx-1.js`, devtools `location.replace`, `probe.authoritative()` gating) vs `SERVER_KICK` (`3075`/`3076`/`5203` in `roomClient-eF-H2jZB.js`). **If every finding that can fire on iOS is `REPORT_ONLY`, Phase 5 ships wire-only and the whole blob/importmap patch channel is deleted** (removes AC-1, AC-6, and half of AC-2's dependency on the patch).
3. **Attest inventory** — `scripts/ac-attest-inventory.mjs`: enumerate every `pb.attest` registration across the dump (59 of 65 bundles) with the listed function identities, and the 9097 path validator (`p={Prove:0,Locate:1,Dump:2}`, `Ie=/^bundle\/[A-Za-z0-9._\-\/]+\.js$/`). Emit `docs/ATTEST_LISTS.md` and cross-check the payload hook targets from AC-8; the pack script later fails on a collision.
4. **9097 challenge logger** — record (never alter) every challenge `{id,op,nonce,path,realm,pick}` and our answer, aggregated to `POST /api/v1/ac-telemetry` (Phase 9.4). This is how we learn what the server actually proofes instead of guessing.
5. **Clean-device reference capture** — three matches, app installed, all pro features off, unpatched guard: store the real `9003`/`9030`/`9096` field sets as the coherence target every spoof must match on that device model.

**Deliverable:** `docs/IOS_ANTICHEAT_MODEL.md` (all tables above + the wire-only-vs-patch verdict + the list of findings that fire on iOS today).

---

### Phase 5 — Guard Patch Channel on iOS (correctness, then minimum-footprint)

1. **Branch on the Phase 4.2 verdict.**
   Two dependencies must be closed before branch A is allowed (both are match-realm questions, not lobby questions): (i) `boot-*.js` `abandonStart(e)` @20528 calls `rt("guard")` + `room.giveUp()` + `stopNet()`, so **some** guard state aborts match entry locally — its callers are in the match chunk and need an in-match dump; (ii) the payload reads `window.__pb`, which `announcementBanner-*.js` `Bi()` only installs as a **forwarding getter over the match realm** — the patch-free replacement is `window.__pbMatchFrame.win()`, so switch `findPb()` to it before dropping the host-flag edit, otherwise every feature silently dies with the patch.
   - **A. Wire-only (preferred):** stop patching the guard bundle entirely. `__pbGuardPreload` + blob + importmap are deleted from `gecko-epilogue.js`; the guard loads byte-identical from `/bundle/`, so `9094/9095` `data-guard` and 9098 digests are inherently clean and no DOM/resource trace is created. All suppression happens at the connection layer (Phase 7).
   - **B. Patch retained** (only if a `LOCAL_ACTION` finding exists): make the channel self-cleaning — remove the importmap node and `URL.revokeObjectURL()` as soon as the module instantiates (`gecko-epilogue.js:13-22`), and keep the whole window under ~1 s so the periodic DOM scan sees steady state.
2. **Fix the false-pass (AC-6).** `verifyGuardContent` (`GameViewController.swift:1594-1626`) proves the *prefetched* bytes match policy, not that the *executing* module is ours. Add a page-side post-instantiation assertion (patched copy in use, e.g. the guard's own top-level edit observable without touching attested bodies) reported back over the bridge; on absent/failed proof set `guardBlocked` with typed reason `guard_unpatched` and reload once. Gate the feature: import maps need WebKit 16.4+, so either raise `project.yml` `deploymentTarget` to 16.4 or run iOS 15 in wire-only mode with `unlockFps`/payload degraded.
3. **Re-decide the edit set (AC-5).** Target = one top-level foreign-watch disable (`)try{Xt(window)}catch` → `)try{void 0}catch`, same as Android v0.4.1) plus the `debugger;` strip if `devtools` can fire locally. Drop the host-flag `!0` and the `__pb.*` allowlist edit **only if** Phase 6 removes all `__pb*` page globals and the payload reaches its game handles without `window.__pb`; otherwise keep them and accept that `window.__pb`/`__pbAttest` debug handles are exposed — that trade-off must be written into `docs/IOS_ANTICHEAT_MODEL.md`, not inherited from PC.
4. **Digest gate stays mandatory:** every guard revision runs through `scripts/check-patch-digest.mjs` requiring `inside attested fn: none` before any iOS payload ships, and the result is recorded in the policy `notes` (`auto guard rebuild; …; ac_edits=<n>; attested=none`).
5. **Content-based guard identity + non-blocking gate (AC-7).** Port `GuardWireShield.IsGuardSource` markers into `GuardPolicy.swift` and the payload (`pb.attest` plus any of `sendCheatSelfReport`, `cheatReportBody`, `patchedNatives`, `ClientSentinel`, `GuardBeatTimer`, `guardProbes` — all confirmed literal in the 2026-12-25 bundle; note `guard-beat` and `pb-ac-telemetry-v1` are **decoded string-table entries, not literals**, so they must not be used as source-text markers), tested by `scripts/ac-anchor-check.mjs` against the live dump; keep the signed pin as the expected value but drive behaviour from a new policy field `guard_gate` ∈ `strict|observe|off` (`observe` = log + telemetry, keep playing) so a rename never hard-blocks the fleet. Record the current pin pair (`slotCore-BR0xPf0R.js` / `af9999de…60ee9`, seq `1798162975891`) and the `Bt-v408P` finding (56,219 B, logic byte-identical apart from three equal-length Vite hash segments) — guard churn is renaming, not new checks, so availability must not depend on a filename.

---

### Phase 6 — Page-World Hygiene & State Isolation

1. **Move the runtime out of page world (AC-2).** Register `gecko-prelude.js` + payload in a named isolated world — `WKContentWorld.world(name: "pbx")` (iOS 14+, via `WKUserScript(source:in:at:contentWorld:)`; confirm the exact initializer against the current SDK during implementation) — and replace the string-based bridge calls (`GameViewController.swift:1314-1333`, `1432-1470`, `1495-1500`) with `WKScriptMessageHandlerWithReply` + `evaluateJavaScript(_:in:finishTask:)`. Page world then owns **zero** `__pb*` names; the guard's `getOwnPropertyNames`/`getOwnPropertySymbols` baseline diff goes clean without relying on the `__pb.*` allowlist patch.
2. **Trampoline only.** If a hook must touch page-world game objects, keep one minimal page-world shim whose state lives in a closure-scoped `WeakMap`, never as a property on `window`.
2b. **Realm access without the host flag:** prefer `window.__pbMatchFrame.win()` over the `window.frames` walk — the game installs that handle itself, so reaching the match realm no longer depends on the host-flag patch, and the wire shield then wraps the **match-realm** connection (the guard attests both realms: `symbolScopes:[window,X()]`, 9097 `realm`).
2c. **Namespace caution:** the game owns `__pb`, `__pbR`, `__pbMem`, `__pbStop`, `__pbGpu`, `__pbFx`, `__pbPerf`, `__pbTexWarm`, `__pbRestart` (`Pi`/`Di` in the match-host chunk). Staying inside `__pb*` is invisible only *while the allowlist patch is in force*; anything meant to survive without the patch must avoid the namespace.
3. **Replace instance stashes (AC-10).** `__pbgPerf` (`background.js:286`, `1275`), `__pbs` on player and weapon (`1331-1333`), `__pbsCtl` on `pb.input` (`1282`), `__pbUnlockedRaf` → `WeakMap` keys in the payload closure, or a bare `Symbol()` (not `Symbol.for()` — descriptions are read and normalised by the guard's `Wx()` and matched against `jx=/^(?:sffx\.|pb\.pmap\.|pb\.ui\.|sf\.p$)/`; keep descriptions empty).
4. **Bridge handler name (AC-2).** `ucc.add(self, name: "pb")` (`GameViewController.swift:584`) enumerates under `window.webkit.messageHandlers`; use a page-plausible name, register lazily after boot and call `removeScriptMessageHandler(forName:)` between matches, and confirm against the Phase 4 Safari baseline whether the key set differs from Mobile Safari at all.
5. **Timer surface.** The `setInterval(scanGuard, 500)` loop (`gecko-epilogue.js:32-38`) and the `__pbPoll` `setTimeout` chain (`gecko-prelude.js:153-180`) are foreign-classifiable callbacks; prefer a Swift-driven pump (native call frames, no page timer) and keep any page timer only when the foreign watcher is confirmed disabled. rAF override stays as-is: `.bind()` output matches the guard's native-shape regex `kt=/^\s*(?:async\s*)?(?:function\b)?[^{]{0,80}\{\s*\[native code\]\s*\}\s*$/` — install once, revert on background (Phase 2.2), never wrap twice.

---

### Phase 7 — Wire Interception, Report Drop & Telemetry Coherence (GuardWireShield port)

1. **Reach the connection instance without patching a bundle:** resolve the chat connection from game handles already in use (`page.ws`, `pbWeapons()[i].ws`, `roomClient.connection` — the guard's decoded strings include `connection`, `ws.send`, `page.ws.send`, `rtc.send`; PC uses the regex `const X = f("chat") ?? new C` in `GuardWireShield.cs`) and wrap `conn.send` as a **non-enumerable own property** on the instance.
2. **Opcode policy** (mirror `docs/PBSTEALTH_SYSTEM_MAP_2026-12-25.md` §2.3, values from `dump-shootingpoint`):
   - **9007** — forward kind `guard-beat`, drop everything else (`return undefined`), never edit the body: it carries an HMAC-SHA256 tag keyed by HKDF over `modulus`/`exponent`/`sessionSeed`/`sessionId` (`telemetrySigner`), so a modified body is self-incriminating. Learn the beat opcode dynamically (PC's `__beatOp`, seeded 9007) and re-wrap new connections after reconnect.
   - **9097/9098** — answer honestly, untouched; Phase 4.3 + 6 keep our hooks off attested paths so honesty costs nothing.
   - **9094/9095** — invariant: no interception of anything that is not a `Script` load, so the guard's own `fetch()`/XHR integrity reads original bytes. Automatic on iOS (we never touch the network stack) — assert it in §4.3 rather than assume it.
   - **9003** — the perf packet embeds the sentinel heartbeat (`perfReport-DHx5Y-RB.js`: `ac:this.sentinel?.()??null`); normalise `ac` to the clean-device shape (`patched: []`, `synth: 0`, `auth` preserved as boolean, keep `n`/`gv`) instead of deleting the field, and keep GPU/screen/fps values truthful for the device (a spoofed `Adreno` string on an A-series GPU is the inconsistency the server is looking for).
   - **9096** — `webview` bit is `n.chrome?.webview` (`boot-C40Qgx-1.js`), absent in WebKit, so it stays 0 with no action; do **not** synthesise `window.chrome`. Only reconcile fields we changed (`ua`, `sw/sh`, `dpr`, `tp`) with the Phase 4.5 reference capture; never send `mob` that contradicts observed input.
   - **9030** — `[deviceKind, reason, mouse]`; if Phase 8.6 gives the page trusted touch, mobile is the honest value and no sanitiser is needed.
3. **Two-mode rollout:** `observe` (forward + count + report) → `shield` (drop). Canary cohort first; a build graduates to `shield` only when canary shows the finding classes we expect and nothing new. Remote-selectable so it can be reverted without an IPA.
4. **Silence must be instrumented:** every drop/sanitise increments counters flushed to `POST /api/v1/ac-telemetry` (Phase 9.4) with `{opcode, kind, count, guardFile, guardSha, mode, appVersion, platform}`. Blind dropping means we learn about a new check only from a ban wave.

---

### Phase 8 — Cheat Payload Build, Game-Script Hooking & Behaviour Caps

1. **Repair the build chain (AC-13 / IOS-9)** — see §7 for the full map. `pack-ios-payload.mjs` in both iOS apps must resolve to a source that exists, the pro runtime has to be restored (recoverable from `build/ios-runtime.raw.js`), the `probeMain|aimStep|ctrlStep` assertion stays, and the attest/anchor gate from Phase 4.3/8.4 becomes a hard failure. **Owner decision on 2026-12-26: deferred** — no path change and no packing until device testing finishes; only `payload:android_macro` is covered by the AC layer written so far.
2. **Payload authenticity:** Ed25519-sign the packed blob and verify in Swift before decryption, replacing the static `CERT`+`SALT` derivation (`AssetVault.swift:8-10`) once Phase 2.3's per-session key lands; combined with `X-Payload-Sha256` fail-closed this keeps our own code-injection channel from becoming the detection vector.
3. **Obfuscation policy:** align iOS with Android (`docs/APK_HARDENING.md` §14) — `javascript-obfuscator` with hexadecimal identifiers, string array + base64, `renameGlobals` off, and `controlFlowFlattening` / `deadCodeInjection` / `selfDefending` / `debugProtection` **off** (they distort the `time-tamper` Worker-clock comparison and the `__pbPoll` budget). Keep the post-obfuscation assertion, extend it to "no new global leaked" (currently it only checks `__pbGeckoBridge` survived).
4. **Feature layer (the actual payload behaviour):** aim only through `pb.player.addLook` (trusted, no DOM events, `background.js:668,1046,1337-1348`); no-recoil/no-spread via instance shadows of `recoilPitch`/`xhPrev` while leaving `recV`/`onRecoil` natural (guard `recoil-tamper` = classes `{3,4,10,18}`, ≥12 shots, ≥60 % of vertical recoil under `0.8°`); item boost via `abilities.fastReload`/`reloadTime` + `switchTotal` shadow; ESP rendered natively (`EspOverlayView`) so the page sees no extra canvas (`extra-canvas`, `OVERLAY_SHARE`) and no DOM node.
   **Anchor drift is a first-class failure mode:** the 2026-12-17 rename (`Ys`→`to`, `J1`→`BS` leaving `pb.attest`) silently broke v3.3–v3.6 (`docs/GUARD_UPDATE_2026-12-17.md`). Add `scripts/ac-anchor-check.mjs` (over a refreshed `dump-shootingpoint`, `node dump-shootingpoint/_cdp-dump.mjs`) asserting: guard markers present, wrapper exposes `.ws`, `pbWeapons()` returns `.ws`, `collisionGroups` `W = -65535`, beat opcode `L0=9007`, chat singleton regex found in `pb-base`, `INPUT_SYNTHETIC_MIN`/`RECOIL_*` constants unchanged → published as a signed `bundle-manifest`; client checks it on activate and **feature-locks with a typed reason** instead of half-working.
5. **Behaviour caps ported from PC (`BuiltinEsp.ClampSafety()`, `p2pSafe`, §4.4 of the system map):** aim FOV ≤ 25°, smooth 4–60, predict ≤ 80 ms, track ≤ 1.0; trigger down 25 ms / gap 75 ms; reload ≤ 85 % and ≤ 2500 ms; swap ≤ 65 % and ≤ 500 ms; knife swap ≥ 350 ms. In P2P/light-match: FOV ≤ 15°, gap 150 ms, ItemBoost/KnifeSwap forced off (the `fast-reload` 350 ms budget and `aim-*`/`pvs-*`/`rate` checks live in `worker-yMB_xnTT.js`). Enforce at config load/save on iOS exactly as PC does — `ANTIBAN.md` §3.1 shows the real ban was behavioural (`aimSmooth 30`), not technical.
6. **Input path (resolves AC-3), in priority order:**
   - **(A0) Preferred — the game's own iOS input bridge (implemented).** `physicalInput-*.js` probes `window.webkit.messageHandlers.pbPointer` (`Rt()`) and, when the host registers that handler, installs `window.__pbIosIn(commands)` which feeds its own virtual-input layer: `"m,dx,dy"` look, `"b<n>,0|1"` fire button, `"l,1"`/`"l,"` pointer lock, `"w,sign"` wheel. Registered by `Sources/IosInput.swift` (prefs `iosNativeInput`, `iosInputSensitivity`): no synthetic DOM events, no `input-synthetic` counter, no private API. Identity rule: this channel is mouse-shaped, so pair it either with the official-app UA token `PBMBApp/2.2.1` (known versions `cr=["2.1.0","2.2.0","2.2.1"]`; an unknown version shows `#pb-acc-app-warn` and changes the login path) or keep plain touches — do not mix a bare Safari UA with native mouse commands.
   - **(A)** Drive everything through game APIs so the page needs **no** synthetic events; FAB hold state maps to `fireOn`/`scopeOn`/`triggerOn` in `ctrlStep`, camera look comes from `addLook`, and `forwardFabTouch` is used only where a real touch is unavoidable.
   - **(B)** Where a genuine in-page touch is required, add `Sources/TrustedTouch.swift`: private-API `UITouch`/`UIEvent` synthesis dispatched through `UIApplication.shared.send(_:)` so WebKit produces **trusted** DOM events (no injection into other processes, no jailbreak dependency), availability-guarded, with `dlsym`/selector checks and a hard fallback to (A). Log which path served each input into `ac-telemetry`.
   - **(C)** Never blanket-flip `isTrusted`: `physicalInput-BnRY6vV2.js` uses `isTrusted` inside its *gameplay* predicates (`Xe`, `He`) and `roomInputDevice-B6grv0tJ.js` returns early on untrusted events; for keyboard-only detectors use the detector-vs-gameplay field split (`keyCode = 229`, keep `code`/`key`) per `docs/BYPASS_PRINCIPLES.md` §4.2.
7. **Capture guard (AC-12):** observe `UIScreen.isCaptured` + `UIApplication.userDidTakeScreenshotNotification` → hide ESP/panel, pause payload loops, flag `ac-telemetry`; iOS counterpart of `PBStealth/CaptureGuard.cs` (`WDA_EXCLUDEFROMCAPTURE`).

---

### Phase 9 — Identity Hygiene, Forensic Surface & Backend Support for the AC Layer

1. **Browser-id reset (AC-11):** domain-scoped wipe of `shootingpoint.xyz` records (`WKWebsiteDataStore.fetchDataRecords(ofTypes:)` → filter `variableValue` host → `removeData`) for cookies + `DOM_STORAGES` + IndexedDB before the first game navigation after activation, plus an explicit `RESET BROWSER ID` action; leave `discord.com` untouched. This is the iOS port of Android v0.4.1 and it is the direct counter to the GM auto-ban kind `browser-evade` (`browserId-CSbIHQT1.js` → `localStorage pbweb.mac` + `cookie pbweb_bid`). Replace the current all-origin `wipeAllWebData` (`GameViewController.swift:434-441`) as the default path and keep the global wipe as the advanced option.
2. **Device binding:** `hwid = SHA-256(identifierForVendor + Keychain UUID)` with the UUID stored `ThisDeviceOnly`/`AfterFirstUnlock` so it survives reinstall; `identifierForVendor` alone rotates when the vendor group empties, and key churn reads as ban evasion on our own backend.
3. **Ship-time forensic surface:** drop `cydia`/`sileo`/`zbra`/`filza` from `LSApplicationQueriesSchemes` in `Info.plist` (the plist currently declares the jailbreak probe set in cleartext) and keep the probe to `Integrity.swift`'s file/dylib/symbol checks; report verdicts (jailbreak, simulator, capture, re-sign identity) instead of only blocking; keep `isInspectable = false` in Release (`GameViewController.swift:612`).
4. **Backend AC plumbing (`worker.js` + D1):**
   - `POST /api/v1/ac-telemetry` — license+HWID bound, rate limited, deduped (shares the idempotency work from SRV-8); D1 table `ac_incidents(id, key, hwid, platform, app_version, guard_file, guard_sha, mode, opcode, kind, count, created_at)`; Discord alert when a *new* finding kind appears from any client, so a guard revision that starts flagging iOS is visible within one match.
   - Extend the signed guard policy with remote-tunable, ECDSA-covered fields: `guard_gate` (`strict|observe|off`), `shield_mode`, opcode table (`beatOp`, `acOp`, `fpOp`, `devKindOp`, `dataGuardOps`), `attest_paths`, `anchor_digest`. Opcode renames then cost a policy push, not an IPA — today they cost a full iOS release cycle (Phase 3 of `docs/GUARD_UPDATE_2026-12-25.md`).
   - Kill switch: reuse the existing 423 lockdown (`/api/v1/lockdown`, `/api/v1/activate|heartbeat|payload`) so pro features stop fleet-wide on suspicion, and make lockdown **disable report-dropping** as well (server silence during an investigation is itself a signal).
5. **Docs:** rewrite `docs/ANTIBAN.md` (still v0.5.5 history), correct `docs/BYPASS_PRINCIPLES.md` §3.2 for the iOS `getOwnPropertyNames` reality (AC-10), and make `docs/IOS_ANTICHEAT_MODEL.md` the single source of truth referenced from `PBStealthIOS/README.md` and `PBStealthGecko-marcroIOS/PORTING_PLAN.md`.

---

## 3. Target File Change Matrix

| Component | File | Planned Changes |
|---|---|---|
| **iOS Build / CI** | `PBStealthIOS/scripts/build.sh` | Remove `PBStealthMobile` / `sync-webview.mjs`; align with `codemagic.yaml` |
| **iOS Build / CI** | `PBStealthIOS/project.yml` | Remove `AuthenticationServices.framework`; bump `MARKETING_VERSION` / `CURRENT_PROJECT_VERSION` |
| **iOS Build / CI** | `PBStealthIOS/scripts/sync-webview.mjs` | Delete obsolete legacy script |
| **iOS Host** | `PBStealthIOS/Sources/AppDelegate.swift` | Delegate `supportedInterfaceOrientationsFor` to active `rootViewController` |
| **iOS Host** | `PBStealthIOS/Sources/GameViewController.swift` | Weak `WKScriptMessageHandler` proxy + cleanup; heartbeat retry/backoff; remove dead `PB_BRIDGE`/legacy paths; `#if DEBUG` logging; `ios-polyfills.js` SHA check |
| **iOS Host** | `PBStealthIOS/Sources/License.swift` | Typed error enum distinguishing network/5xx vs 401/403/423; `URLSessionDelegate` TLS pinning |
| **iOS Host** | `PBStealthIOS/Sources/AssetVault.swift` | Mandatory `X-Payload-Sha256` verification; per-session key lifecycle; remove static key constants |
| **iOS Host** | `PBStealthIOS/Sources/FpsUnlocker.swift` | Pause/resume `CADisplayLink` on app foreground/background notifications |
| **iOS Host** | `PBStealthIOS/Sources/WebviewCrypto.swift` | Delete unused legacy `PBWV2`/`PBWV4` code |
| **Backend Worker** | `serverlicens+discoard/license-server/live-download/worker.js` | R2-first asset lookup + `try/catch` KV fallback; timing-safe `PUT /api/admin/payload` writing R2; platform entitlement checks; token-gated `/api/v1/payload`; authenticated/rate-limited `/api/v1/guard-report`; `.ipa` MIME/filename fix + `/api/v1/ios-update/*`; Discord idempotency/retry |
| **iOS AC — guard channel** | `PBStealthIOS/scripts/gecko-epilogue.js` | Wire-only mode (delete blob/importmap) or self-cleaning patch channel: remove importmap node + `revokeObjectURL` after instantiation; patched-copy proof; content-marker guard detection; no `__pbGuardPatched` page global |
| **iOS AC — runtime host** | `PBStealthIOS/scripts/gecko-prelude.js` | Zero page-world globals (`__pbGeckoBooted`/`__pbPoll`/`__pbPollMs`/`__pbGeckoBridge`), `WeakMap`/`Symbol()` state, native-driven poll pump instead of page `setInterval` |
| **iOS AC — host layer** | `PBStealthIOS/Sources/GameViewController.swift` | `WKContentWorld` + `WKScriptMessageHandlerWithReply` bridge; handler name/renewal; typed `guard_unpatched` / `guard_gate` handling; domain-scoped `WKWebsiteDataStore` wipe; `UIScreen.isCaptured` guard; iOS-version feature gate |
| **iOS AC — host layer** | `PBStealthIOS/Sources/GuardPolicy.swift` | Marker-based guard identity, `guard_gate`/`shield_mode`/opcode-table/`anchor_digest` policy fields, non-blocking `observe` mode |
| **iOS AC — new** | `PBStealthIOS/Sources/WireShield.swift` *(new)*, `PBStealthIOS/Sources/TrustedTouch.swift` *(new)*, `PBStealthIOS/Sources/AcProbe.swift` *(new)* | Shield installation/telemetry counters, private-API trusted touch synthesis with fallback, on-device fingerprint baseline harness |
| **iOS AC — assets** | `PBStealthIOS/Info.plist`, `PBStealthGecko-marcroIOS/Info.plist` | Remove jailbreak `LSApplicationQueriesSchemes`; keep `CADisableMinimumFrameDurationOnPhone`; pin `ios-polyfills.js` digest |
| **Payload** | `serverlicens+discoard/payload-macro/src-readable/background.js` | 9007 drop + 9003/9030/9096 coherence, `patchGuardSource` edit-set reduction, `WeakMap` state, anchor/attest-safe hooks, `ClampSafety`/`p2pSafe` caps, shadow-mode counters |
| **Payload build** | `PBStealthIOS/scripts/pack-ios-payload.mjs`, `PBStealthGecko-marcroIOS/scripts/pack-ios-payload.mjs` | Live source path, Ed25519 payload signature, obfuscation policy parity, attest/anchor collision gate, "no new global leaked" assertion |
| **AC tooling** | `scripts/ac-attest-inventory.mjs` *(new)*, `scripts/ac-anchor-check.mjs` *(new)*, `PBStealthIOS/scripts/ios-fp-baseline.mjs` *(new)*, `scripts/pb/guard-resolve.mjs`, `scripts/check-patch-digest.mjs`, `scripts/guard-watch.mjs` (existing — extended) | Attest/path inventory, bundle-anchor drift gate, device baseline capture, policy fields + `ac_edits`/`attested=none` notes |
| **Backend AC** | `serverlicens+discoard/license-server/live-download/worker.js` | `POST /api/v1/ac-telemetry` (auth + rate-limit + dedupe), D1 `ac_incidents`, extended signed guard-policy fields, lockdown also disables report-dropping |
| **Docs** | `PBStealthIOS/README.md`, `serverlicens+discoard/docs/AI-OPERATIONS.md`, `docs/IOS_ANTICHEAT_MODEL.md` *(new)*, `docs/ATTEST_LISTS.md` *(new)*, `docs/ANTIBAN.md`, `docs/BYPASS_PRINCIPLES.md` | Remove stale `webview.bin`/`PBStealthMobile`/pre-D1 KV text; publish the iOS guard model, attestation inventory, and corrected state-isolation guidance |

---

## 4. Verification & QA Plan

### 4.1 iOS Verification (macOS / Xcode / Codemagic + Physical Device)
- **Build & CI:** Run `cd PBStealthIOS && ./scripts/build.sh unsigned` on macOS and verify Codemagic `ios-unsigned` workflow succeeds with zero bundled runtime JS (`test ! -e PBStealthIOS/Resources/gecko_runtime.js && test ! -e PBStealthIOS/Resources/webview.bin`).
- **Memory & Retain-Cycle Audit:** Profile with Xcode Instruments (**Leaks** + **Allocations**) across 5 cycles of login → load → `cleanAllAndReload` → `handleLicenseLost`; confirm `GameViewController` and `WKWebView` deallocate cleanly (0 leaked instances).
- **Network Resilience Test:** Toggle Airplane Mode for 15 s during an active session; verify `pollHeartbeat()` retries and keeps the session alive, while toggling server lockdown (HTTP 423) or revoking the key still exits immediately with the server message.
- **UI & Lifecycle Checks:** Confirm portrait login → landscape transition on iOS 15–18+ without layout clipping; verify backgrounding pauses `CADisplayLink` CPU usage; verify Discord OAuth overlay completes callback and releases its `WKWebView`.

### 4.2 Backend & API Verification (Wrangler Local / Staging)
- **KV Quota Failover:** Simulate `EMERGENCY_KV.get` throwing a 429 / `code 10048` error and verify `POST /api/v1/payload` seamlessly serves from `LAUNCHER_R2` with HTTP 200 and valid `X-Payload-Sha256`.
- **Access Control Tests:**
  - Cross-platform key (`ios_macro` key requesting `platform=ios` or `pc`) → HTTP `403 platform_mismatch`.
  - Unauthenticated `POST /api/v1/guard-report` → HTTP `401`/`403`.
  - `PUT /api/admin/payload` with invalid key → timing-safe `403`; valid key → writes to `LAUNCHER_R2` and verifies read-back SHA-256.
- **IPA Download & Discord Tests:**
  - Verify `GET /api/v1/client-download` for iOS returns `.ipa` filename and `application/octet-stream`.
  - Replay an identical Discord interaction ID twice and confirm idempotent handling without duplicate orders/tickets.
  - Perform a canary → rollback channel switch drill and confirm rollback completes in `< 5 s`.

### 4.3 Anti-Cheat Verification (physical iOS device, fresh test account + fresh IP)
- **Baseline diff pass:** `node PBStealthIOS/scripts/ios-fp-baseline.mjs` reports **0** new `getOwnPropertyNames(window)` / `getOwnPropertySymbols(window)` entries on the game origin in app vs Mobile Safari, no extra `<script>`/`link[rel=modulepreload]` nodes at steady state, and no `blob:` resource entry after boot (wire-only branch: none at any time).
- **Patch correctness (if branch B):** force a guard rename in a staging policy, confirm the client still identifies the guard by content markers; on iOS 15 (or with the importmap disabled) confirm the client reports `guard_unpatched` instead of `guardok` — the AC-6 false-pass must be provably impossible.
- **Digest safety:** `node scripts/check-patch-digest.mjs artifacts/live-scan/slotCore-*.js` → `inside attested fn: none` for every shipped edit; 9098 answers accepted by the server for 3 consecutive matches (no `guard-silent`/`guard-stalled`, no attestation mismatch alert).
- **Wire shield behaviour (canary, `observe` first):** with all features enabled for 5 matches, the `ac-telemetry` counters show which finding kinds fire; after switching to `shield`, counters keep incrementing locally while **zero** non-`guard-beat` 9007 packets leave the device (verified by a second device capturing the socket, or a `ws` recording harness in `scripts/`). `guard-beat` interval, 9094/9095 digests and 9003 GPU/screen fields must stay unchanged from the Phase 4.5 reference.
- **Input trust:** with the FABs in use, the guard's own untrusted counters read 0 (`untrusted`/`untrustedTotal`/`untrustedByType`) for branch (B) trusted-touch, or stay under `INPUT_SYNTHETIC_MIN` for branch (A) API-only; `roomInputDevice` still classifies the device as touch (`finger()` path taken), and gameplay (look, fire, chat, reload) works on a real match.
- **Anchor gate:** `node scripts/ac-anchor-check.mjs` exits 0 (32 anchors pass today; the 5 `match.*` anchors may only move from `n/a` to `ok` after an in-match dump — until then a payload build is unverified), and `node scripts/ac-wire-test.mjs` stays 17/17.
- **Input bridge:** after the guard gate turns green the log shows `PBS_AC ios input bridge: handler|port`; `none` means the DOM fallback is live and `input-synthetic` must be watched in `ac-telemetry`.
- **Capture & identity:** `UIScreen.isCaptured` true → overlay and payload loops stop within one frame; after `RESET BROWSER ID`, a fresh 12-hex `pbweb_bid`/`pbweb.mac` is generated while the Discord session survives.
- **Exit criteria before any customer distribution:** zero `hook-ban`/`tool-ban`/`browser-evade`/`aim-ban` rows for the test account across ≥ 20 matches, no `3075`/`3076` kicks, and no unexplained 9007 drop kinds beyond the modelled set.

### 4.4 Guard / Bundle Drift Watch (CI-ish, per game deploy)
- `node scripts\pb\guard-resolve.mjs --policy https://pb-license-server…/api/v1/guard-policy` → resolves the live guard by marker, not filename.
- `node scripts/ac-anchor-check.mjs` → attest list size, wrapper `.ws`, `pbWeapons()`, `collisionGroups W = -65535`, `L0=9007`, chat singleton, `RECOIL_*`/`INPUT_SYNTHETIC_MIN` constants; **non-zero exit blocks release**.
- `node scripts\guard-watch.mjs --dry-run` then publish signed policy; new policy fields (`guard_gate`, opcode table, `anchor_digest`) verified by both Swift and payload parsers before deploy.
- Any drift that fails the gate ⇒ policy switches iOS to `guard_gate: observe`/feature-lock and `min_app` is raised; no IPA is shipped blind.

### 4.5 Rollout & Kill-Switch Drills
- **Canary cohort** by key tag: wire-only vs patch branch, `observe` vs `shield`, and P2P-safe caps, each with rollback to the previous payload pointer in `< 5 s` (Phase 3 channel pointers).
- **Lockdown drill:** enable `/api/v1/lockdown`, confirm iOS stops pro features, shows the server message, **and re-enables report forwarding**; then lift and confirm recovery without reinstall.
- **Policy-loss drill:** block `/api/v1/guard-policy` and `/api/v1/payload`; the client must run on cached policy + LKG payload without entering the `blockGuardHard` exit dialog for a mere rename.

---

## 5. Residual Risk Register (anti-cheat layer)

| Risk | Status | Handling in this plan |
|---|---|---|
| Server-side behavioural/statistical detection (accuracy, snap profile, recoil statistics, `fast-reload` budgets) | **Not bypassable client-side** | Phase 8.5 behaviour caps, P2P-safe mode, canary cohorts |
| P2P / light-match host worker anti-cheat (`worker-yMB_xnTT.js`) | Not patched by design | Avoid hosting, caps, ItemBoost/KnifeSwap forced off in `p2pSafe` |
| `browser-evade` / `ban-evade` from reused browser id, IP, account | Real, documented | Phase 9.1 domain-scoped auto-wipe, fresh account/IP test rule (§4.3), no banned-account reuse |
| WKWebView-vs-Safari residual tells (`window.webkit.messageHandlers`, UA minor version, isolated-world absence) | Unmeasured today | Phase 4.1 harness, Phase 6 isolation, Phase 8.6; explicit "measure before claiming" |
| Guard adds a `LOCAL_ACTION` check (boot `abandonStart`, new prototype watch, path-proof of `addLook`) | Possible at any deploy | Content-marker detection + `guard_gate: observe` + `min_app` kill switch, ac-telemetry new-kind alerts |
| Import-map requirement (WebKit 16.4+) | Blocks iOS 15 | Phase 5.2: raise target or wire-only for iOS 15 |
| Silence itself being a signal (no reports at all from a client) | Open question | `observe` mode + `ac-telemetry` counters + `guard-beat` kept genuine |
| Payload channel compromise (static key, unsigned) | Ours, fixable | Phase 2.3 + 8.2 per-session key, Ed25519 payload signature, SHA fail-closed |

---

## 6. Status after rev 2.1 (what is already in the tree)

| Phase | Item | State |
|---|---|---|
| 1–3 | Backend / build / lifecycle / release fixes | **Not started** (unchanged from rev 1) |
| 4 | Live-dump evidence: guard constants, marker literalness, 9096 bitmask, 9097 ops + path validator, attest inventory (59 bundles / 2,096 refs), anchor gate | **Done for the lobby dump** → `docs/IOS_ANTICHEAT_MODEL.md`, `docs/AC_ANCHORS.md`, `docs/ATTEST_LISTS.md` |
| 4 | In-match dump (5 `match.*` anchors + `abandonStart` callers + match-realm attest list) | **Pending** — needs a live match in the CDP browser (`node dump-shootingpoint/_cdp-dump.mjs`) |
| 4 | Safari-vs-WKWebView device baseline | **Tooling done, measurement pending** — `Sources/AcProbe.swift` (both apps, DEBUG-only read-only page sampler) + `PBStealthIOS/scripts/ios-fp-baseline.mjs`: `--extract` emits `build/ac-fp-probe.js` and a Mobile-Safari bookmarklet from the *same* source, `--diff ours.json ref.json --md docs/IOS_FINGERPRINT.md` runs 15 checks with thresholds taken from the guard (`Ex=3`, `jx`, `Yt`/`Rt`, native shape, incognito storage probe, matchMedia, UA, `messageHandlers` keys, `__pbIosIn`), `--selftest` proves 9/9 hard rules fire and a clean pair exits 0. Running it still needs the device |
| 5 | Patched-execution proof (`verifyGuardPatched`, `bridge.patchedFile()`), low-trace channel (import-map node removed + blob revoked, no `__pbGuardPatched`), gate mode `strict/observe/off`, marker-based guard identity (`looksLikeGuard`) | **Implemented in source** (Swift + payload JS + `GuardPolicy.swift`); not compiled — macOS/Xcode build still required |
| 6 | Page-world hygiene & realm path | `findPb()` in all three MAIN-world functions now prefers `window.__pbMatchFrame.win()` before walking `window.frames`, so reaching the match realm no longer depends on the host-flag edit; injected markers are non-enumerable and deleted at epilogue end; importmap node removed + blob revoked. **Isolated `WKContentWorld` still pending** — that is the only durable answer to `getOwnPropertyNames` |
| 7 | `acStep()` / `acTick()` / `applyAcPolicy()` wire layer in `payload-macro/src-readable/background.js`: 9007 beat-preserving drop, `ac` normalisation, dynamic beat opcode, per-connection state, counters → `ac_state` → `License.reportAc` → `POST /api/v1/ac-telemetry`; default mode `observe` | **Implemented + unit-verified** (`scripts/ac-wire-test.mjs`, 17/17). Needs an on-device match to confirm the connection is actually found (`found`/`wrapped`/`conns` in `ac_state`) |
| 8 | Native iOS input bridge (`pbPointer` + `__pbIosIn`), capture guard (`UIScreen.isCaptured` + screenshot) | **Implemented in both iOS clients** (`PBStealthIOS` and `PBStealthGecko-marcroIOS`: `Sources/IosInput.swift` + `GameViewController.swift`; prefs `iosNativeInput`, `iosInputSensitivity`, `autoWipeIdentity`, `requireGuardPatch`) |
| 8 | Payload integrity: `X-Payload-Sha256` | **Fail-closed in both `AssetVault.swift`** — mismatch *or absent* header now rejects the blob (`allowPayloadShaMissing` defaults to false). Ordering rule: the deployed worker must already emit the header on `POST /api/v1/payload` (it does in this tree, ~L5811) before an IPA with strict verification ships; otherwise set that pref |
| 8 | Ed25519 payload signature, obfuscation parity, hook caps enforcement | **Pending** (pro payload source tree `PBStealthGecko/` still missing — `pack-ios-payload.mjs` now fails with an actionable message) |
| 8b | New prefs (Prefs supplies defaults, no migration) | `iosNativeInput`, `iosInputSensitivity`, `autoWipeIdentity`, `requireGuardPatch`, `allowPayloadShaMissing`, `acProbeOnGuardOk` |
| 9 | Domain-scoped `shootingpoint.xyz` wipe (`wipeGameSiteData`), jailbreak scheme list removed from both `Info.plist`s, `Integrity` note | **Implemented** |
| 9 | Backend: `POST /api/v1/ac-telemetry`, D1 `ac_incidents`, `/api/admin/ac-config`, `/api/admin/ac-incidents`, policy fields in `/api/v1/guard-policy`, 423 lockdown returns `shield_mode:"observe"` | **Implemented** in `worker.js` (`node --check` clean, 41 isolated assertions). **Not deployed**; the `ac_incidents` table must be created in D1 *and* the dual Supabase schema before first use |
| — | Static verification available on Windows | `node --check` on the payload, both combined prelude+payload+epilogue builds and the worker; `scripts/ac-wire-test.mjs` 17/17; `scripts/ac-anchor-check.mjs` exit 0; `PBStealthIOS/scripts/ios-fp-baseline.mjs --selftest` exit 0; `--extract` generates the Safari-side probe from the same Swift source |
| APK | `PBStealthGecko-marcro` was missing from this checkout → **rebuilt from contract** (2026-12-26): GeckoView 162 module, 10 classes / ~1,750 lines, `AssetVault` (PBVAULT1 + fail-closed SHA), `GuardPolicyClient` (ECDSA, prefix-agnostic, min_app advisory on Android), `Bridge` (queue-until-connected, `guard_policy`/`ctrl_config`), assist FAB + panel, site-data reset, integrity gate. **Compiled and packaged on 2026-12-26**: `assembleRelease` succeeds (JDK 21.0.13, Gradle 9.7.1, AGP 9.2.0, compileSdk android-37.2, GeckoView 162.0.20261214154921) → `app-release.apk` 160.8 MB, SHA-256 `9D0D4CC2…FDA6`, non-debuggable, signed v2+v3, zero-payload (no `background.js` in assets); emu builds 21:52 `DD25FA72…13D8` (release) / `63B5A485…E044` (debug); obfuscated-payload marker gate fixed (matches `pbgecko`/`guard_policy`/`ctrl_config` literals, not renamed identifiers); extension install fixed to use a staged `pbext.xpi` (assets manifest/content copied to filesDir, `xpinstall.signatures.required=false`). Design evidence + the device-only unknowns in `PBStealthGecko-marcro/README.md` and `docs/APK_ANTICHEAT_MODEL.md` |
| — | Needs macOS / device | IPA build (xcodegen + xcodebuild), Instruments leak runs, the §4.3 device checks, first canary matches |
| — | Payload distribution | **Held by owner**: nothing packed, nothing uploaded; `payload:ios` / `payload:ios_macro` still resolve to sources outside this checkout (§7). Live keys remain the 2026-12-25 builds (`payload:ios_macro:latest` = `d0eb8450…1d09`) |

---

## 7. Payload Source & Pack Map (rev 2.1, read this before packing anything)

The anti-cheat layer lives in **one** source file, but four payload keys are served. The wiring is not symmetric and two of the three packers point outside this checkout, so "I edited the payload" and "the payload the phones download" are currently different things.

| KV key | built by | source the packer actually reads | AC layer today |
|---|---|---|---|
| `payload:android_macro` | `serverlicens+discoard/payload-macro/scripts/pack-ext.mjs` -> `dist/bg.dat` | `serverlicens+discoard/payload-macro/src-readable/background.js` (**this repo, edited**) | **yes** |
| `payload:ios_macro` | `PBStealthGecko-marcroIOS/scripts/pack-ios-payload.mjs:17` | `..\..\discoard\payload-macro\src-readable\background.js` — **outside the repo, absent on this machine** | **no** (packer fails ENOENT here) |
| `payload:ios` | `PBStealthIOS/scripts/pack-ios-payload.mjs:18` | `PBStealthGecko/src-readable/background.js` — **deleted** | **no** |
| `payload:android` (pro APK) | `PBStealthGecko` tree | same deleted tree | **no** |

Server side accepts `android`, `android_wv`, `android_macro`, `ios`, `ios_macro`, `pc`, `powershell` (`worker.js` `POST /api/v1/payload`) and reads KV `payload:<plat>` first, then R2 `payloads/<plat>/latest.dat`.

### Evidence for the equivalence claim
`PBStealthGecko-marcroIOS/build/ios-runtime.raw.js` (the pre-obfuscation bundle of the last packed `ios_macro`, 12-25 12:05) contains a background section of 93,364 chars that matches `serverlicens+discoard/payload-macro/src-readable/background.js` **byte-for-byte up to offset 704**, which is exactly where the AC module was inserted. Both trees are the same code; repointing the packer is a path change, not a merge. The pro runtime is likewise recoverable: `PBStealthIOS/build/ios-runtime.raw.js` (114 KB, background section 102,889 chars) still has `probeMain` / `aimStep` / `ctrlStep` / `patchGuardSource` / `__pbGeckoBridge`.

### Options when you are ready to ship iOS
- **A — single source of truth (recommended).** Point both iOS packers at `serverlicens+discoard/payload-macro/src-readable/background.js`, restore the pro background from the raw bundle into a real source dir, then pack all three keys from one file. Guarded by `ac-anchor-check` + `ac-wire-test` before packing.
- **B — keep the external tree.** Leave the paths, apply the same AC module to `Documents\discoard\payload-macro\...` on the machine that owns it (this repo stays the reference copy). Risk: the two copies drift silently.
- **C — Android first.** Ship `android_macro` in `observe` mode, read `ac-telemetry` for a few matches, then decide whether the iOS shield needs any change before packing iOS.

### Live values recorded today (nothing was pushed)
| key | live SHA (per docs / last build) | local build artifact |
|---|---|---|
| `payload:ios_macro:latest` | `d0eb8450…1d09` (12-25 12:05) | `PBStealthGecko-marcroIOS/build/ios-payload.dat` — same hash, so live = this old build |
| `payload:ios:latest` | `61b42123…c5443` per `docs/GUARD_UPDATE_2026-12-25.md` | local `PBStealthIOS/build/ios-payload.dat` is `3F96BC2D…1BEE` — **local and documented-live differ**; confirm which one KV actually holds before releasing |
| `payload:android_macro:latest` | `496A56BB…12D91` (docs) | `serverlicens+discoard/payload-macro/dist/bg.dat` (12-25 07:51) |

### Release order that keeps customers alive
1. create `ac_incidents` (D1 **and** the dual Supabase schema) → 2. deploy worker → 3. verify `POST /api/v1/payload` returns `x-payload-sha256` (the clients are now fail-closed on it; if you ship an IPA before this deploy, set `allowPayloadShaMissing = true`) → 4. pack + upload payloads → 5. canary keys in `shield_mode = observe` → 6. read `ac-telemetry` for the finding kinds that actually fire → 7. only then flip `shield_mode = shield`.