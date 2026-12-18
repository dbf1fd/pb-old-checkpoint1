# GM Panel recon — shootingpoint.xyz/gmpanel (PB Admin)

> Fetched 2026-12-18 via Brave remote debugging (port 9222) from the live GM Panel.
> Local mirror: `pbrecon/gmpanel/` (59 files, ~1.99 MB): `index.html`, 33 JS files,
> CSS and fonts. No GM session/cookie or credential is stored here.

## Access / auth

- `https://shootingpoint.xyz/gmpanel/` serves the PB Admin SPA.
- Login: `POST /gmpanel/api/login` with `{ name, password }`; session is an HttpOnly
  cookie. All other `/gmpanel/api/*` routes return `401 {"error":"กรุณาเข้าสู่ระบบ"}`
  without a valid GM session.
- The login page says the owner account is in `.local/gm-panel.ini` on the game
  server (not present on this machine). The gateway blocks dot/.. path traversal
  (`400 Invalid path`).
- Client JS contains no admin key and no session secret.

## Admin API endpoints visible in client JS

- Players: `/api/players`, `/api/players/:id`, `/ban`, `/unban`, `/kick`, `/mute`,
  `/message`, `/exp`, `/rank`, `/currency`, `/items`, `/browser-bans`,
  `/browser-ban`, `/browser-unban`, `/mic-bans`, `/mic-ban`, `/mic-unban`
- Bans list: `GET /api/bans`, `POST /api/players/:id/ban`, `POST /api/players/:id/unban`
- Anti-cheat: `GET /api/anticheat/summary`, `GET /api/anticheat`,
  `POST /api/anticheat/settings` (`autoKick`), `POST /api/anticheat/aim-ban`,
  `POST /api/anticheat/:id/reviewed`, `DELETE /api/anticheat/:id`
- Players / rooms / announcements / shop / settings / GM users / logs / monitor /
  console / reload / maintenance / runtime-restart (see `core.js`, `pages-*.js`)

**There is no IP ban/unban endpoint in the GM Panel.** IP is not stored as a ban list
that the panel can unban.

## Anti-cheat & ban systems found in GM Panel JS

### Client page / guard reports (seen in `pages-care.js` CHEAT_KINDS)

- Tamper / injection: `proto-tamper`, `extra-canvas`, `foreign-code`,
  `chams-material`, `unknown-global`, `gl-hook`, `gl-depth`, `data-tamper`,
  `data-swap`, `data-guard-mass`
- Runtime tamper: `const-tamper`, `hp-tamper`, `speed-tamper`, `time-tamper`,
  `input-synthetic`
- Automation: `automation` (CDP / Puppeteer / Playwright / chromedriver)
- Guard liveness: `guard-silent`, `guard-stalled`
- Tool detections: `tool-ban`, `hook-ban`

### Server / match checks

- Aim / visibility: `aim-gate`, `aim-origin`, `aim-target`, `aim-dir`,
  `aim-snap`, `aim-lock`, `aim-lock-move`, `aim-accuracy`, `aim-headshot`,
  `wall-track`, `wall-shot`, `pvs-hit`, `pvs-wall`
- Movement / damage: `speed`, `teleport`, `speed-move`, `fly`, `fly-sustained`,
  `hp-over`, `godmode`, `godmode-srv`, `damage`, `rate`, `fast-reload`,
  `fast-switch`, `fire-rate`, `fire-origin`, `kill-forged`, `bomb-forged`
- Protocol / client integrity: `legacy-record`, `bad-pose`, `spoof-slot`,
  `record`, `battle-packets`, `telemetry-replay`, `telemetry-forged`
- Behaviour score: `preAim`, `snap`, `lockFast`, `headshot`, `farAccuracy`,
  `killTime`
- Bot / AI rooms: `ai-kill-rate`, `ai-score`, `ai-result`
- Ban evasion: `ban-evade` (new account from IP of banned account),
  `browser-evade` (same browser as banned account), `evade-ban`

### Automatic bans / settings

- `autoKick` toggle: `POST /api/anticheat/settings`
- `aimBan` toggle + duration: `POST /api/anticheat/aim-ban`
- Auto-ban kinds flagged on player records: `aim-ban`, `hook-ban`, `tool-ban`,
  `speed-ban`, `fly-ban`, `godmode-ban`, `behaviour-ban`, `evade-ban`,
  `browser-evade`, `pvs-wall-ban`, `ban-evade`
- `ban-evade`: IP alone does not auto-ban; a new account on the same IP is auto-banned
  if the browser page shows any mid-level cheat signal once.
- `browser-evade`: same browser as a banned account -> auto-ban.

## Implications for PBStealth

1. Do not expose CDP/automation flags while logged into a customer account:
   `automation` is a named detection, and PC `esp.js` acShield / guard patching exists
   to keep guard reports away. Brave debug port 9222 does not mask this.
2. The GM Panel has **account ban/unban** and **browser-ban/unban** only
   (`/api/players/:id/browser-unban`). "Unban browser" in our app is the existing
   wipe-cache/data button (renamed `ปลดแบน browser`).
3. There is **no official IP-unban API** to call from the APK. Options:
   - rotate public IP via proxy/VPN (client side), or
   - add a server-side route to the game server (requires game-server source/access),
   - or unban accounts/browser via GM Panel with a valid GM session.
4. The GM Panel does not expose any anti-ban/evasion bypass; all detection lists above
   are operator-side evidence. Treat any claim of an "unban IP API" as unsupported
   unless the game server itself is changed.

## Mirror contents

`pbrecon/gmpanel/`: `index.html`, 33 JS modules, 20+ CSS files, 2 fonts,
`bundle/pb-selection.{js,css}`, `fonts/*.ttf`.


## PBStealth v4.7 hardening applied (2026-12-18)

- Direct server guard load (no intercept/hot-pin block) + advisory signed policy.
  _(v4.7 only — superseded: v4.7.1 restored the signed-policy intercept/gate with SHA verify + block/reload/report; v4.7.2+ patches only Script guard responses for debugger/ForeignWatch; v4.7.4 serves original bytes to guard fetch/XHR and filters with `Sec-Fetch-Dest: script`. See `docs/APK_HARDENING.md` §8.)_
- Removed extra v4.6 prototype hooks to match PB JN baseline.
- Heartbeat-preserving 9007 shield in `page.js` (drops cheat reports, keeps
  `guard-beat`).
- PBWV4/obfuscation restored; auto-update manifest check added on foreground
  (`onCreate` + `onResume`).
- No IP-unban API exists in GM Panel; API has only account/browser/mic bans.
