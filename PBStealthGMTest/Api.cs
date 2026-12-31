using System.Drawing;

namespace PBStealth.Api;

/// <summary>Plugin contract. DLL plugins live in ./plugins and reference PBStealth.exe.</summary>
public interface IPlugin
{
    string Name { get; }
    void Initialize(IHost host);
    void OnFrame(IHost host);
    void Dispose();
}

public interface IHost
{
    Snapshot Snapshot { get; }
    IOverlay Overlay { get; }
    IInput Input { get; }
    IReadOnlyDictionary<string, string> Config { get; }
    void Log(string message);
    string Eval(string js);
}

/// <summary>All coordinates are physical screen pixels.</summary>
public interface IOverlay
{
    void Line(float x1, float y1, float x2, float y2, Color color, float width = 1f);
    void Rect(float x, float y, float w, float h, Color color, float width = 1f, bool fill = false);
    void Circle(float cx, float cy, float r, Color color, float width = 1f, bool fill = false);
    void Text(float x, float y, string text, Color color, float size = 12f);
    void Bar(float x, float y, float w, float h, float percent, Color color);
}

public interface IInput
{
    void MoveRel(int dx, int dy);
    void MoveTo(int x, int y);
    void LeftDown(); void LeftUp();
    void RightDown(); void RightUp();
    void Key(ushort vk, bool down);
    void Tap(ushort vk);
}

public sealed class Snapshot
{
    public bool Ok { get; set; }
    public string Why { get; set; }
    public int W { get; set; }
    public int H { get; set; }
    public float Dpr { get; set; } = 1f;
    public float CamFov { get; set; }
    /// <summary>Physical screen origin of the game viewport (physical px).</summary>
    public float Ox { get; set; }
    public float Oy { get; set; }
    /// <summary>Physical px per CSS px of the game viewport.</summary>
    public float ScaleX { get; set; } = 1f;
    public float ScaleY { get; set; } = 1f;
    public bool LightMatch { get; set; }
    public bool Authoritative { get; set; }
    public Me Me { get; set; }
    public List<Actor> Actors { get; set; } = new();
    /// <summary>Game mouse sensitivity in radians per input pixel (from pb.settings).</summary>
    public float Sens { get; set; } = 0.0025f;
    public bool InvertMouse { get; set; }
    /// <summary>Camera view offset relative to the player yaw/pitch (recoil offset).</summary>
    public float RecoilPitchOffset { get; set; }
    public float RecoilYawOffset { get; set; }
    /// <summary>Absolute camera view angles from cam.matrixWorld (radians).</summary>
    public float ViewPitch { get; set; }
    public float ViewYaw { get; set; }
    /// <summary>Game recoil state in radians (mouse-independent): weapon recoil pitch/yaw + player recoilPitch.</summary>
    public float WeaponRecoilPitch { get; set; }
    public float WeaponRecoilYaw { get; set; }
    public float PlayerRecoilPitch { get; set; }

    /// <summary>Game CSS x -> physical screen x.</summary>
    public float Sx(float gameX) => Ox + gameX * ScaleX;
    public float Sy(float gameY) => Oy + gameY * ScaleY;
}

public sealed class Me
{
    public int? Hp { get; set; }
    public int? MaxHp { get; set; }
    public int? Team { get; set; }
    public bool? Alive { get; set; }
    public float[] Pos { get; set; }
}

public sealed class Actor
{
    public string Name { get; set; }
    public int? Team { get; set; }
    public int? Hp { get; set; }
    public int? MaxHp { get; set; }
    public bool? Alive { get; set; }
    public float X { get; set; }
    public float Y { get; set; }
    public float Z { get; set; }
    public float? Fx { get; set; }   // game-viewport screen x (feet)
    public float? Fy { get; set; }
    public float? Hx { get; set; }   // game-viewport screen x (head)
    public float? Hy { get; set; }
    public bool Visible { get; set; }
    public float Dist { get; set; }
    public string Weapon { get; set; } = "";
    public int[] BoneX { get; set; }   // game-viewport CSS x, 16 bones; int.MinValue = missing
    public int[] BoneY { get; set; }   // game-viewport CSS y
}
