# ShootingPoint (`shootingpoint.xyz`) — Client-Side Anti-Cheat & Detection Architecture

- **Dump Date:** 2026-12-25
- **Target URL:** `https://shootingpoint.xyz/`
- **Dump Directory:** `dump-shootingpoint/`
- **Source Maps:** None exposed on server

---

## 1. Core Anti-Cheat Module (`ClientSentinel` & `GuardBeatTimer`)

- **File:** [slotCore-Bt-v408P.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/slotCore-Bt-v408P.js) (`54.9 KB`)
- **Role:** Primary client-side anti-cheat, tamper detection, and heartbeat reporter.

### Detection Mechanisms
| Category | Key Symbols / Constants | Behavior |
|---|---|---|
| **Anti-Debug / DevTools** | `performance.now()`, `debugger`, `new Function(...)` | Runs randomized `Function("debugger")` loops and measures execution delta to detect open DevTools. |
| **Automation / Headless** | `AUTOMATION_KEY`, `AUTOMATION_STRONG` | Scans `window` for `__playwright*`, `__puppeteer*`, `__webdriver*`, `__selenium*`, `_phantom`, `__nightmare`, `domAutomation*`. |
| **Global & Hook Tamper** | `GLOBAL_ALLOW`, `FOREIGN_ROWS`, `FOREIGN_GAP_MS`, `GL_NATIVES`, `GL_HOOK_MS` | Checks unexpected global properties outside whitelist and inspects WebGL/Three.js hooks (`matrixWorld`, `projectionMatrix`, `updateMatrixWorld`, `uniformMatrix`). |
| **Visual Cheat (Chams / Overlay)** | `CHAMS_MESH_CAP`, `GL_DEPTH_SAMPLES`, `OVERLAY_SHARE`, `EXTRA_CANVAS_SHARE` | Monitors depth/mesh anomalies for Chams/Wallhack and extra overlay canvases. |
| **Combat / Input / Speedhack** | `RECOIL_CLASSES`, `RECOIL_FLOOR_DEG`, `RECOIL_LOW_SHARE`, `INPUT_SYNTHETIC_MIN`, `ClockWatch`, `ClockSamples` | Detects no-recoil patterns, synthetic/untrusted input ratios, and clock manipulation (speedhack). |
| **Heartbeat / Reporting** | `GuardBeatTimer`, `GUARD_SAMPLE_MS`, `CHEAT_CLIENT_REQ`, `CHEAT_DETAIL_MAX` | Periodically sends `guardProbes` telemetry and cheat detection reports to the server. |

---

## 2. Environment Fingerprinting & Start Guard

- **File:** [boot-C40Qgx-1.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/boot-C40Qgx-1.js) (`122.4 KB`)
- **Role:** Collects browser/runtime environment flags and guards match startup.
- **Bitmask Flags:** `chrome` (1), `webview` (2), `pdf` (4), `webdriver` (8), `widevine` (16), `h264` (32), `node` (64), `widevineAsked` (128).
- **Startup Guard:** Calls `abandonStart` / `rt("guard")` to abort match entry if guard conditions fail.

---

## 3. Persistent Browser / Device ID

- **File:** [browserId-CSbIHQT1.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/browserId-CSbIHQT1.js) (`0.9 KB`)
- **Role:** Generates and persists a 12-char hex identifier (`pbweb_bid`) across both `document.cookie` and `localStorage` for cross-session browser tracking.

---

## 4. Input Trust & Telemetry

- **Files:**
  - [physicalInput-BnRY6vV2.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/physicalInput-BnRY6vV2.js) (`19.0 KB`)
  - [roomInputDevice-B6grv0tJ.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/roomInputDevice-B6grv0tJ.js) (`11.3 KB`)
- **Role:** Validates `event.isTrusted`, differentiates real mouse vs touch/virtual input (`pb.room.noMouseSeen.v1`), and records input/performance telemetry (`installBlackBox`, `bbInput`, `PerformanceObserver`).

---

## 5. Server Kick / Ban Protocol Handler

- **File:** [roomClient-eF-H2jZB.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/roomClient-eF-H2jZB.js) (`55.0 KB`)
- **Role:** Handles server-initiated kick/removal opcodes:
  - `SERVER_MESSAGE_KICK_PLAYER_ACK` (`3075`) — room kick / platform kick
  - `SERVER_MESSAGE_KICK_BATTLE_PLAYER_ACK` (`3076`) — battle kick
  - Opcode `5203` — vote kick

---

## 6. Non-Anti-Cheat Lookalike

- **File:** [escapeGuard-b-hH-_to.js](file:///C:/Users/YoruDekD/Documents/PB-old-checkpoint1/dump-shootingpoint/resources/shootingpoint.xyz/bundle/escapeGuard-b-hH-_to.js) (`0.5 KB`)
- **Role:** Intercepts `Escape` key on touch/mobile devices to prevent accidental exit; **not** part of the anti-cheat system.

---

## Re-Dumping Lazy-Loaded Chunks

To capture additional chunks loaded after login or inside an active match, open the target state in the CDP-enabled Brave window (port `9222`) and run:

```powershell
node C:\Users\YoruDekD\Documents\PB-old-checkpoint1\dump-shootingpoint\_cdp-dump.mjs
```
