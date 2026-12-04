using System.Drawing;
using PBStealth.Api;

namespace PBStealth;

/// <summary>Built-in ESP + aim assist on the layered overlay. Toggle with F8/F9.</summary>
public static class BuiltinEsp
{
    public static bool EspOn = true;
    public static bool AimOn = false;
    public static float AimSmooth = 8f;
    public static float AimFov = 220f;     // physical px from crosshair
    public static float MaxDist = 0f;      // 0 = unlimited

    public static bool ShowBox = true;
    public static bool ShowHp = true;
    public static bool ShowName = true;
    public static bool ShowDist = true;
    public static Color EnemyColor = Color.FromArgb(255, 64, 64);
    public static Color TeamColor = Color.FromArgb(64, 220, 128);

    public static void Render(IHost host, Snapshot s)
    {
        var ov = host.Overlay;
        if (!s.Ok)
        {
            ov.Text(24, 24, "PBStealth: waiting (" + (s.Why ?? "no state") + ")", Color.FromArgb(220, 255, 200, 60), 14);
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
                if (MaxDist > 0 && a.Dist > MaxDist) continue;

                bool enemy = myTeam is null || a.Team is null || a.Team != myTeam;
                var baseCol = enemy ? EnemyColor : TeamColor;
                var col = a.Visible ? baseCol : Color.FromArgb(120, baseCol);

                float fx = s.Sx(a.Fx.Value), fy = s.Sy(a.Fy.Value);
                float hx = s.Sx(a.Hx.Value), hy = s.Sy(a.Hy.Value);
                float hgt = MathF.Abs(fy - hy);
                if (hgt < 6) hgt = 6;
                float wid = hgt * 0.45f;
                float x = (fx + hx) * 0.5f - wid * 0.5f;
                float y = MathF.Min(fy, hy);

                if (ShowBox)
                {
                    ov.Rect(x, y, wid, hgt, col, 1.3f);
                    ov.Line(x, y, x + wid * 0.22f, y, col, 2.2f);
                    ov.Line(x + wid, y, x + wid * 0.78f, y, col, 2.2f);
                    ov.Line(x, y + hgt, x + wid * 0.22f, y + hgt, col, 2.2f);
                    ov.Line(x + wid, y + hgt, x + wid * 0.78f, y + hgt, col, 2.2f);
                }

                if (ShowHp && enemy && a.Hp is int hp && a.MaxHp is int mx && mx > 0)
                    ov.Bar(x - 6, y, 3, hgt, hp / (float)mx, Color.Lime);

                if (enemy && (ShowName || ShowDist))
                {
                    string label = (ShowName ? a.Name : "") + (ShowName && ShowDist ? "  " : "") +
                                   (ShowDist ? $"{a.Dist:F0}m" : "");
                    if (!string.IsNullOrWhiteSpace(label)) ov.Text(x, y - 17, label, col, 12);
                }
                shown++;
                if (enemy) enemies++;
            }
        }

        if (AimOn)
        {
            ov.Circle(cx, cy, AimFov, Color.FromArgb(90, 255, 255, 255), 1f);
            ov.Line(cx - 6, cy, cx + 6, cy, Color.FromArgb(200, 0, 255, 200), 1.2f);
            ov.Line(cx, cy - 6, cx, cy + 6, Color.FromArgb(200, 0, 255, 200), 1.2f);

            Actor best = null;
            float bestScore = float.MaxValue;
            foreach (var a in s.Actors)
            {
                if (a.Alive == false || !a.Visible) continue;
                if (a.Fx is null || a.Fy is null || a.Hx is null || a.Hy is null) continue;
                bool enemy = myTeam is null || a.Team is null || a.Team != myTeam;
                if (!enemy) continue;
                float tx = s.Sx(a.Hx.Value), ty = s.Sy(a.Hy.Value);
                float dx = tx - cx, dy = ty - cy;
                float d = MathF.Sqrt(dx * dx + dy * dy);
                if (d > AimFov) continue;
                float score = d + a.Dist * 0.4f;
                if (score < bestScore) { bestScore = score; best = a; }
            }
            if (best != null && best.Hx is float bhx && best.Hy is float bhy)
            {
                ov.Circle(s.Sx(bhx), s.Sy(bhy), 4, Color.FromArgb(230, 0, 255, 200), 1.5f, true);
            }
        }

        string status = $"PBStealth  ESP:{(EspOn ? "ON" : "off")}  AIM:{(AimOn ? "ON" : "off")}  " +
                        $"actors:{s.Actors.Count}  enemies:{enemies}  view:{s.W}x{s.H} @{s.Dpr:0.##}";
        ov.Text(s.Sx(12), s.Sy(12), status, Color.FromArgb(220, 230, 240, 255), 13);
    }
}
