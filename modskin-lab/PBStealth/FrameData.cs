using System.Text.Json;

namespace PBStealth;

internal sealed class FramePlayer
{
    public string Name = "";
    public int? Team;
    public int? Hp;
    public int? MaxHp;
    public bool Alive = true;
    public bool Enemy;
    public float Fx, Fy, Hx, Hy;
    public float Dist;
}

internal sealed class FrameAim
{
    public bool Has;
    public string Id = "";
    public float Dx, Dy;   // screen px the view must move
    public float Ex, Ey;   // target head on the game viewport
}

/// <summary>One parsed "sffx.frame" line.</summary>
internal sealed class FrameData
{
    public bool Ok;
    public string Why = "waiting";
    public int W, H;
    public float Dpr = 1;
    public float CamFov;
    public bool MeAlive;
    public int? MeTeam;
    public int? MeHp;
    public List<FramePlayer> Players = new();
    public FrameAim Aim = new();
    public long ReceivedAt = Environment.TickCount64;

    public static bool TryParse(string json, out FrameData frame)
    {
        frame = new FrameData();
        try
        {
            using var doc = JsonDocument.Parse(json);
            var r = doc.RootElement;
            frame.Ok = r.TryGetProperty("ok", out var ok) && ok.ValueKind == JsonValueKind.True;
            if (r.TryGetProperty("why", out var why) && why.ValueKind == JsonValueKind.String)
                frame.Why = why.GetString() ?? "";
            frame.W = GetInt(r, "w") ?? 0;
            frame.H = GetInt(r, "h") ?? 0;
            frame.Dpr = GetFloat(r, "dpr") ?? 1;
            frame.CamFov = GetFloat(r, "cf") ?? 0;

            if (r.TryGetProperty("me", out var me) && me.ValueKind == JsonValueKind.Object)
            {
                frame.MeAlive = !(me.TryGetProperty("alive", out var al) && al.ValueKind == JsonValueKind.False);
                frame.MeTeam = GetInt(me, "team");
                frame.MeHp = GetInt(me, "hp");
            }

            if (r.TryGetProperty("players", out var ps) && ps.ValueKind == JsonValueKind.Array)
            {
                foreach (var p in ps.EnumerateArray())
                {
                    var fp = new FramePlayer
                    {
                        Name = GetString(p, "n"),
                        Team = GetInt(p, "t"),
                        Hp = GetInt(p, "hp"),
                        MaxHp = GetInt(p, "mx"),
                        Alive = !(p.TryGetProperty("al", out var a) && a.ValueKind == JsonValueKind.False),
                        Enemy = p.TryGetProperty("en", out var en) && en.ValueKind == JsonValueKind.True,
                        Fx = GetFloat(p, "fx") ?? 0,
                        Fy = GetFloat(p, "fy") ?? 0,
                        Hx = GetFloat(p, "hx") ?? 0,
                        Hy = GetFloat(p, "hy") ?? 0,
                        Dist = GetFloat(p, "d") ?? 0
                    };
                    frame.Players.Add(fp);
                }
            }

            if (r.TryGetProperty("aim", out var aim) && aim.ValueKind == JsonValueKind.Object)
            {
                frame.Aim.Has = aim.TryGetProperty("has", out var h) && h.ValueKind == JsonValueKind.True;
                frame.Aim.Id = GetString(aim, "id");
                frame.Aim.Dx = GetFloat(aim, "dx") ?? 0;
                frame.Aim.Dy = GetFloat(aim, "dy") ?? 0;
                frame.Aim.Ex = GetFloat(aim, "ex") ?? 0;
                frame.Aim.Ey = GetFloat(aim, "ey") ?? 0;
            }
            return true;
        }
        catch (Exception e)
        {
            LastError = e.Message + " @ " + e.StackTrace?.Split('\n').FirstOrDefault();
            return false;
        }
    }

    public static string LastError = "";

    static string GetString(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";

    static int? GetInt(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.Number && v.TryGetInt32(out int i) ? i : null;

    static float? GetFloat(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.Number ? (float)v.GetDouble() : null;
}

/// <summary>Latest frame shared by the CDP thread, overlay and aim loop.</summary>
internal sealed class FrameStore
{
    readonly object _lock = new();
    FrameData _latest;
    long _seq;

    public void Set(FrameData f) { lock (_lock) { _latest = f; _seq++; } }

    public bool Get(out FrameData f, out long seq)
    {
        lock (_lock)
        {
            f = _latest;
            seq = _seq;
            return _latest != null;
        }
    }

    public long Seq { get { lock (_lock) return _seq; } }
}
