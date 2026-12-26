# modskin-lab (experiment only)

Isolated lab copy of `PBStealth` + an experimental **ModSkin** feature.
Nothing here touches the customer build in `../PBStealth/`, its release scripts,
obfuscation, license, or guard pin flow. Do not ship this folder.

## Layout

- `PBStealth/` — copy of the PC client with the lab feature added:
  - `ModSkin.cs` — loads `modskin.json`, maps weapon/avatar asset slugs to local files,
    fulfills matching CDP Fetch requests with the local bytes (`Fetch.fulfillRequest`,
    original URL kept, request stage).
  - `GuardPatcher.cs` — lab change only: `SetExtraHandler(...)` adds the modskin
    patterns into the same `Fetch.enable` call (guard pattern stays Response stage),
    and routes paused requests to `ModSkin.TryHandleAsync` first.
  - `Program.cs` — lab change only: `ModSkin.Init(Log)` in `LegacyMain`; registers the
    handler before `GuardPatcher.EnableAsync()` when rules exist.
  - `SettingsForm.cs` — lab change only: `MODSKIN (LAB)` section on the TOOLS page
    with an enable/disable toggle + config/rule summary.
- `mods/` — local GLB files used by `modskin.json`
  - `zombie_slayer_onepiece.glb` — mod skin (from makeskin)
  - `ref_sea3123_zombieslayer.glb` — reference rig for comparison
- `weapons-catalog.json` — 295 shotguns (slug / name / itemId / family / path / icon) for the picker
- `preview/` — rough preview images shown in the picker (`<mod-stem>.png`, fallback `<mod-stem>-diff.png`,
  otherwise a generated placeholder card)
- `PBStealth/ModSkinForm.cs` — lab picker window: search weapon, choose mod file, Apply
  (writes `modskin.json` live), Remove mapping, Reload mods, Open mods folder, enable toggle;
  preview picture on the right. Open via Settings → TOOLS → **MODSKIN (LAB)** →
  "Open ModSkin picker".
- `modskin.json` — lab config (searched from exe dir upward, or `MODSKIN_CONFIG`)
- `native/license_core/target/release/pbstealth_license_core.dll` — copied only so the
  copied csproj's `..\native\...` embedded resource path resolves; the original repo
  native build is untouched.

## What it changes (and what it does not)

- **Asset bytes only — stats never touched.** Any `/assets/` request can be mapped:
  weapon models `.glb`, textures `.png/.jpg/.webp/.ktx2`, HUD icons, sounds
  `.mp3/.ogg/.wav`, animations, map files — whatever sits under `/assets/`.
  Game code/data (`bundle/*.js`, `weaponIds`, `data`, `combatProtocol`, packets,
  server responses) is never intercepted, and script-like extensions
  (`.js/.mjs/.cjs/.html/.wasm/.map`) are blocked from mod service on purpose.
  Weapon stats (damage, recoil, rate of fire, spread, ammo) remain exactly those
  of the weapon you are actually holding; only served asset bytes look/sound different.
- `map` keys:
  - **slug** (`[A-Za-z0-9_-]{2,64}`, 2–64 chars) + `.glb` value → weapon model swap
    for `/assets/weapons/models/<slug>.glb` only (picker edits these).
  - **exact/pattern asset path** starting with `assets/` (`*` = any chars,
    `?` = one char) → single file from `mods/`:
    ```json
    "assets/weapons/models/tex/sea3123_zombieslayer/*_diff.png": "onepiece_diff.png",
    "assets/ui/sea3123/icons/weapons/106049.png": "icon_106049.png",
    "assets/*/shot_sound.mp3": "shot.mp3"
    ```
  - **server asset source** — a value starting with `server:` (or `@`) fetches that
    asset from the game server itself instead of a local file, so you can also use
    real server assets as "skins" (works for slug and exact-path rules):
    ```json
    "sea3123_m1887_gsl2015": "server:assets/weapons/models/sea3123_zombieslayer.glb",
    "assets/ui/sea3123/icons/weapons/106049.png": "@assets/ui/sea3123/icons/weapons/106041.png"
    ```
    Fetched once from the same origin and cached in memory.
  - **directory overlay** ending with `/` → value is a folder inside `mods/`;
    requests under that prefix are served from `<folder>/<relative remainder>`
    when the file exists (handy for swapping a whole texture/animation set):
    ```json
    "assets/weapons/models/tex/sea3123_m1887_gsl2015/": "tex/m1887_gsl2015"
    ```
- Only patterns for `*assets/*` are armed on Fetch; unmatched assets are passed
  through with `Fetch.continueRequest` (tiny overhead on asset requests).
- `enabled: false` turns all fulfillment off without changing Fetch patterns
  (toggle live from Settings → TOOLS → MODSKIN (LAB), or the picker checkbox).

## Build / run (from this folder only)

```powershell
cd modskin-lab\PBStealth
dotnet build -c Release -p:DefineConstants=LEGACY_DEFAULT
# exe: bin\Release\net8.0-windows\PBStealth.exe
```

The app finds `modskin-lab\modskin.json` by walking up from the exe folder and logs
`modskin: enabled config=... rules=...` plus one `modskin: <requested> -> <file>`
line per served swap in the PBStealth log. Watch for `modskin:` lines to confirm.

## Notes / limits

- Guard audit (current pin): no asset/model integrity checks; `chams-material` only
  flags xray/overlay-style materials or foreign materials on skinned meshes. This lab
  only swaps bytes at Fetch stage and keeps normal GLB materials + original URLs.
- Texture mapping: if the mod GLB embeds its own textures, no texture rules are needed;
  otherwise add texture path keys to `map` as well.
- Client-side visual only; other players only see it if their own client uses the same mod.
