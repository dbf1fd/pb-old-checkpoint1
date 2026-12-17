# Guard / bundle audit - 2026-12-17

Audited live site via Brave CDP (page https://shootingpoint.xyz/, lobby + fetched
active match chunk). Results supersede the pre-update assumptions.

## Live bundles

| item | live value | sha256 |
|---|---|---|
| guard | pb-guard-BcmuzLal.js (50,326 bytes) | b22be3df3262ef337c5f10d740a6aceb4aa3669a43f840d49ffd9707b3efd864 |
| index | index-BYBNuqtz.js | 5c09e7e8c2307fe72bb130f08c7cc61be466c604f42d84f72d7c1121b05983b4 |
| main | main-Bk1LjqRy.js (659,998 bytes) | aff675df49d8493de0b81617e964c3535ce1a9ea18bc4c5f0af78ca02515fad9 |
| PbHud | PbHud-DXB0Ysyu.js | (name from boot chunk) |
| collisionGroups | collisionGroups-qmmtO7_l.js (W = -65535 unchanged) | 1609a6bf5e2736e4c04765643331dcfd539bb9305bac50e440379b9f462161db |

Old GuardGate pin pb-guard-CUv-jBdl.js / c11a72ce...d19bc was stale
(two guard revisions behind: old dump was pb-guard-DPmxlZ0S.js). GuardGate.cs
and README pin updated to the live guard.

## Guard changes (new checks)

New exported checks vs previous dump: makeHeapBait, armStoreTrap,
symbolGlobals, AUTOMATION_STRONG, STORE_TRAP_MIN_READS, TOOL_SYMBOL.

- heap bait: fake actor Proxy/accessor maps (slots 1..7); reading/listing them
  trips "heap probe: bait maps read". ESP/aim iterate only real zmInst.actors.
- attest store trap: installs a hidden "frame" getter on the pb.attest Map;
  >=20 reads or any write trips "attest probe". Mobile only calls attest.entries();
  nothing reads/writes attest.frame.
- symbolGlobals: flags new/tool symbols on window (tool pattern sffx.|pb.pmap.|pb.ui.|sf.p$).
  We add no symbols.
- toolTraces: flags globals matching old cheat menu names, DOM ids
  __pb_esp, pbm, pbm-mini, localStorage keys pb_silent_v1, pb_chams.
  Mobile uses none of these; PC __pb is allowed because GuardPatcher forces the
  host/debug flag (w0=!0) and the patched global allowlist allows __pb.*.
- automation / CDP: checks webdriver/automation globals, html attributes,
  navigator.webdriver/getter. Brave launched by PBStealth has navigator.webdriver
  = false and no automation keys/attributes (verified live); it only attaches CDP
  Fetch + Page.navigate, no Runtime/Target/Debugger domain.
- Prior checks (patchedNatives, protoTamper, unknownGlobals, chams, recoil, etc.)
  are unchanged.

## GuardPatcher compatibility (PC)

Tested against live guard: allowlist needle (?:\d+|__cf.*| present; host-flag
const pattern matches (const w0=typeof location!==c(308)&&d0(location[c(356)]));
no debugger; literal to strip (same as old guard; probe only pauses when
DevTools Debugger is enabled, which the PC path never enables). Live PC log shows
guard patched: pb-guard-BcmuzLal.js 50326->50289 bytes allowlist:True.
No function body listed in pb.attest is modified.

## Match bundle changes that affect mobile hooks

- Wrapper class renamed Ys -> to and still attested; still holds .ws.
- Weapon controller renamed J1 -> BS and IS NO LONGER in pb.attest - the old
  attested-prototype hook can never find it. v3.7 captures it through the
  attested wrapper (to.ws), which is why v3.3-v3.6 failed on the updated bundle.
- Offline adapter is now DS (attested, same onFire/onHit/update API, lacks
  setBaseFov/cameraShake/dispose); the v3.7 filter still selects only the real
  wrapper to.
- Match state class RT (addActor+update) and player class u1 (updateCamera)
  remain attested.
- BS still has syncCamera/aimRay/kick/updateCrosshair/reloadTimeOf/changeTimeOf/
  itemFx/recoilPitch/recoilYaw/spreadNow/xhCur etc.; pbWeapons() still returns
  weapons.ws.
- OCC_GROUPS = -65535 still matches collisionGroups export W.

## Hardening follow-up

- v3.8 APK removes the temporary external pbdiag.log diagnostics.
- content.js APPROVED bundle names updated to live index/guard/main/hud.
- Do not add window globals, DOM ids, storage keys pb_silent_v1/pb_chams,
  heap/attest-frame probes, or automation flags. Keep mobile prototype hooks
  one-shot and restored immediately.
