using System.Drawing;
using PBStealth.Api;

namespace PBStealth;

/// <summary>Built-in ESP + aim assist on the layered overlay. Toggle with F8/F9.</summary>
public static class BuiltinEsp
{
    public static bool EspOn = true;
    public static bool AimOn = false;
    public static float AimSmooth = 35f;
    public static float AimFov = 220f;     // physical px from crosshair
    public static string AimFovMode = "deg";   // "deg" | "px"
    public static float AimFovDeg = 8f;        // esp.js-style angular radius (1..180)
    public static float AimFovPx = 220f;
    public static float AimBaseFov = 0f;       // max camera fov seen (unscoped)
    public static float ActiveFov => AimFovMode == "px" ? AimFovPx : AimFovDeg;
    public static float MaxDist = 0f;      // 0 = unlimited
    public static bool AimDrawFov = true;  // draw the FOV circle
    public static bool DrawCrosshair = true; // centre crosshair
    public static bool ShowStatus = true;    // top-left status line
    public static bool AimVisibleOnly = true; // raycast eye -> bone, skip wall locks
    public static bool AimHold = false;    // require the hold key
    public static string AimHoldKey = "None";
    public static float AimPredictMs = 30f;
    public static float AimTrack = 1.0f;
    public static string AimBone = "head";      // head|neck|chest|pelvis|upperarm|forearm|hand|thigh|shin|foot|auto
    public static string AimBlock = "";         // csv of parts never locked
    public static bool AimHideLockIndicator = false; // hide the ESP name/dist label of the locked target
    // two independent boost switches (docs/ITEM_ABILITIES.md option B)
    public static bool ItemReloadOn = false;
    public static float ItemReload = 0.25f;    // reload level, 0..0.9 (UI percent / 100)
    public static bool ItemSwapOn = false;
    public static float ItemSwap = 0.25f;      // swap level, 0..0.9
    // recoil / spread - instance-level shadows only (no prototype/constants).
    // Guard recoil-tamper samples weapon recV via onRecoil, not camera pitch;
    // AssistJs leaves recV/kick untouched, so the feed stays natural.
    public const bool RecoilAssistEnabled = true;
    public const float RecoilAssistMaxLevel = 1.0f;
    public static bool NoRecoilOn = false;
    public static float NoRecoilLevel = 1.0f;  // reduction, 0..1
    public static bool NoSpreadOn = false;
    public static float NoSpreadLevel = 1.0f;  // reduction, 0..1
    // triggerbot: OS-level click (SendInput) while a visible target is under the crosshair
    public static bool TriggerOn = false;
    public static bool TriggerHold = false;     // require the hold key
    public static string TriggerHoldKey = "None";
    // quick knife swap: hold key -> fire -> 3 (knife) -> 1/2 (gun) -> delay -> repeat, mirrors APK FIRE swap
    public static bool KnifeSwapOn = false;
    public static string KnifeSwapKey = "X";
    public static string KnifeSwapGun = "primary";   // primary | secondary
    public static int KnifeSwapDelayMs = 500;

    // Conservative behavior caps to stay under server/P2P anti-cheat behaviour thresholds.
    public const float MaxAimFovDeg = 25f;
    public const float MaxAimFovPx = 450f;
    public const float MinAimSmooth = 4f;
    public const float MaxAimSmooth = 60f;
    public const float MaxAimPredictMs = 80f;
    public const float MaxAimTrack = 1.0f;
    public const float MaxItemReload = 0.85f;
    public const float MaxItemSwap = 0.65f;
    public const float MaxItemReloadMs = 2500f;
    public const float MaxItemSwapMs = 500f;
    public const float MaxNoRecoil = 0.85f;
    public const float MaxNoSpread = 0.60f;
    public const int MinKnifeSwapDelayMs = 350;
    public const int TriggerDownMs = 25;
    public const int TriggerMinGapMs = 75;
    public const int P2PTriggerGapMs = 150;

    public static void ClampSafety()
    {
        AimFovDeg = Math.Clamp(AimFovDeg, 1f, MaxAimFovDeg);
        AimFovPx = Math.Clamp(AimFovPx, 1f, MaxAimFovPx);
        AimSmooth = Math.Clamp(AimSmooth, MinAimSmooth, MaxAimSmooth);
        AimPredictMs = Math.Clamp(AimPredictMs, 0f, MaxAimPredictMs);
        AimTrack = Math.Clamp(AimTrack, 0f, MaxAimTrack);
        ItemReload = Math.Clamp(ItemReload, 0f, MaxItemReload);
        ItemSwap = Math.Clamp(ItemSwap, 0f, MaxItemSwap);
        NoRecoilLevel = Math.Clamp(NoRecoilLevel, 0f, MaxNoRecoil);
        NoSpreadLevel = Math.Clamp(NoSpreadLevel, 0f, MaxNoSpread);
        KnifeSwapDelayMs = Math.Max(KnifeSwapDelayMs, MinKnifeSwapDelayMs);
    }

    public static string AimLockId = "";   // preferred target (hysteresis)
    public static long AimLockAt;
    /// <summary>Result of the last AimJs call — the exact point the game aimed at.</summary>
    public static Probe.AimOut LastAim;

    public static bool ShowBox = true;
    public static bool ShowSkeleton = true;
    public static bool ShowTeam = true;    // draw teammates in the ESP (off = enemies only)
    public static bool ShowHp = true;
    public static bool ShowName = true;
    public static bool ShowDist = true;
    public static bool ShowWeapon = true;
    public static Color EnemyColor = Color.FromArgb(255, 64, 64);
    public static Color TeamColor = Color.FromArgb(64, 220, 128);

    static readonly int[][] SkeletonEdges = {
        new[] { 0, 1 }, new[] { 1, 2 }, new[] { 2, 3 },
        new[] { 2, 4 }, new[] { 4, 5 }, new[] { 5, 6 },
        new[] { 2, 7 }, new[] { 7, 8 }, new[] { 8, 9 },
        new[] { 3, 10 }, new[] { 10, 11 }, new[] { 11, 12 },
        new[] { 3, 13 }, new[] { 13, 14 }, new[] { 14, 15 },
    };

    static void DrawSkeleton(Api.IOverlay ov, Snapshot s, Actor a, Color col)
    {
        if (a.BoneX == null || a.BoneY == null) return;
        foreach (var e in SkeletonEdges)
        {
            int i = e[0], j = e[1];
            if (i >= a.BoneX.Length || j >= a.BoneX.Length) continue;
            int xi = a.BoneX[i], yi = a.BoneY[i], xj = a.BoneX[j], yj = a.BoneY[j];
            if (xi == int.MinValue || yi == int.MinValue || xj == int.MinValue || yj == int.MinValue) continue;
            ov.Line(s.Sx(xi), s.Sy(yi), s.Sx(xj), s.Sy(yj), col, 1.6f);
        }
    }

    public static void Render(IHost host, Snapshot s)
    {
        var ov = host.Overlay;
        if (Program.FeaturesLocked)
        {
            if (ShowStatus)
                ov.Text(24, 24, I18n.BrandVersion + " — " + I18n.L("ยังไม่ได้ยืนยันคีย์ (กด Insert/F8 เพื่อใส่คีย์)", "NOT ACTIVATED (Insert/F8 to activate)"), Color.FromArgb(255, 90, 90, 255), 16);
            return;
        }
        if (!s.Ok)
        {
            /* the waiting line honours ShowStatus too — previously the toggle
               seemed broken whenever the game state was not ok */
            if (ShowStatus)
                ov.Text(24, 24, I18n.BrandVersion + ": " + I18n.L("กำลังรอเกม", "waiting") + " (" + (s.Why ?? "no state") + ")", Color.FromArgb(220, 255, 200, 60), 14);
            if (ShowStatus && GuardGate.Status.Length > 0)
                ov.Text(24, 46, GuardGate.Status, Color.FromArgb(200, 140, 200, 255), 12);
            return;
        }

        float cx = s.Sx(s.W / 2f), cy = s.Sy(s.H / 2f);
        int? myTeam = s.Me?.Team;
        int shown = 0, enemies = 0;

        if (EspOn)
        {
            foreach (var a in s.Actors)
            {
                if (a.Alive == false) continue;
                if (a.Fx is null || a.Fy is null || a.Hx is null || a.Hy is null) continue;
                

                bool enemy = myTeam is null || a.Team is null || a.Team != myTeam;
                if (!enemy && !ShowTeam) continue;   // teammates hidden
                var baseCol = enemy ? EnemyColor : TeamColor;
                var col = a.Visible ? baseCol : Color.FromArgb(120, baseCol);

                float fx = s.Sx(a.Fx.Value), fy = s.Sy(a.Fy.Value);
                float hx = s.Sx(a.Hx.Value), hy = s.Sy(a.Hy.Value);
                float hgt = MathF.Abs(fy - hy);
                if (hgt < 6) hgt = 6;
                float wid = hgt * 0.45f;
                float x = (fx + hx) * 0.5f - wid * 0.5f;
                float y = MathF.Min(fy, hy);

                if (ShowSkeleton) DrawSkeleton(ov, s, a, col);

                if (ShowBox)
                {
                    ov.Rect(x, y, wid, hgt, col, 1.3f);
                    ov.Line(x, y, x + wid * 0.22f, y, col, 2.2f);
                    ov.Line(x + wid, y, x + wid * 0.78f, y, col, 2.2f);
                    ov.Line(x, y + hgt, x + wid * 0.22f, y + hgt, col, 2.2f);
                    ov.Line(x + wid, y + hgt, x + wid * 0.78f, y + hgt, col, 2.2f);
                }

                bool lockedTarget = AimHideLockIndicator && enemy &&
                                    AimLockId == a.Name;   // AimJs uses name|nick|id too

                if (ShowHp && a.Hp is int hp && a.MaxHp is int mx && mx > 0)
                {
                    ov.Bar(x - 6, y, 3, hgt, hp / (float)mx, Color.Lime);
                    /* numeric hp right above the bar so the value is readable */
                    ov.Text(x - 2, y - 15, hp + "/" + mx, Color.Lime, 10);
                }

                if (enemy && (ShowName || ShowDist) && !lockedTarget)
                {
                    string label = (ShowName ? a.Name : "") + (ShowName && ShowDist ? "  " : "") +
                                   (ShowDist ? $"{a.Dist:F0}m" : "") +
                                   (ShowWeapon && !string.IsNullOrEmpty(a.Weapon) ? "  [" + a.Weapon + "]" : "");
                    if (!string.IsNullOrWhiteSpace(label)) ov.Text(x, y - 17, label, col, 12);
                }
                shown++;
                if (enemy) enemies++;
            }
        }

        if (AimOn)
        {
            var aim = LastAim;
            float axc = aim?.Cx is float acx ? s.Sx(acx) : cx;
            float ayc = aim?.Cy is float acy ? s.Sy(acy) : cy;

            bool full = aim?.Full ?? false;
            float rad;
            if (aim?.Radius is float rr && !full)
            {
                rad = rr * (float)s.ScaleX;
            }
            else if (BuiltinEsp.AimFovMode == "deg")
            {
                if (BuiltinEsp.AimFovDeg >= 175f)
                {
                    full = true;
                    rad = 1f;
                }
                else
                {
                    float baseFov = BuiltinEsp.AimBaseFov > 1f ? BuiltinEsp.AimBaseFov
                                 : (s.CamFov > 1f ? s.CamFov : 70f);
                    double ratio = Math.Tan(Math.Clamp(BuiltinEsp.AimFovDeg, 0.1f, 179f) * Math.PI / 360.0) /
                                   Math.Tan(baseFov * Math.PI / 360.0);
                    rad = (float)(ratio * (s.H / 2.0)) * (float)s.ScaleX;
                }
            }
            else rad = BuiltinEsp.AimFovPx;
            if (AimDrawFov && !full)
                ov.Circle(axc, ayc, Math.Max(1f, rad), Color.FromArgb(90, 255, 255, 255), 1f);
            if (DrawCrosshair)
            {
                ov.Line(axc - 6, ayc, axc + 6, ayc, Color.FromArgb(200, 0, 255, 200), 1.2f);
                ov.Line(axc, ayc - 6, axc, ayc + 6, Color.FromArgb(200, 0, 255, 200), 1.2f);
            }

            /* draw exactly the point AimJs locked, not a second guess.
               AimHideLockIndicator hides the lock visuals too (dot + tracer line),
               not just the ESP name label */
            if (aim != null && aim.Ok && !AimHideLockIndicator && aim.Sx is float sx && aim.Sy is float sy)
            {
                float px = s.Sx(sx), py = s.Sy(sy);
                ov.Circle(px, py, 5, Color.FromArgb(230, 0, 255, 200), 1.5f);
                ov.Line(axc, ayc, px, py, Color.FromArgb(80, 0, 255, 200), 1f);
            }
        }
        else if (DrawCrosshair)
        {
            ov.Line(cx - 6, cy, cx + 6, cy, Color.FromArgb(160, 0, 255, 200), 1.2f);
            ov.Line(cx, cy - 6, cx, cy + 6, Color.FromArgb(160, 0, 255, 200), 1.2f);
        }

        if (ShowStatus)
        {
            string status = $"{I18n.BrandVersion}  ESP:{(EspOn ? "ON" : "off")}  AIM:{(AimOn ? "ON" : "off")}  " +
                            $"actors:{s.Actors.Count}  enemies:{enemies}  view:{s.W}x{s.H} @{s.Dpr:0.##}";
            ov.Text(s.Sx(12), s.Sy(12), status, Color.FromArgb(220, 230, 240, 255), 13);
            if (GuardGate.Status.Length > 0)
                ov.Text(s.Sx(12), s.Sy(30), GuardGate.Status, Color.FromArgb(190, 140, 200, 255), 11);
        }
    }
}
