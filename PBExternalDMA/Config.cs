using System.Text.Json;

namespace PBExternalDMA;

public sealed class EntityLayout
{
    public long PosXOffset { get; set; } = 32;
    public long PosYOffset { get; set; } = 36;
    public long PosZOffset { get; set; } = 40;
    public long HealthOffset { get; set; } = 16;
    public long MaxHealthOffset { get; set; } = -1;
    public long TeamOffset { get; set; } = 20;
    public long ValidOffset { get; set; } = -1;
    public int ValidValue { get; set; } = 1;
    public long NameOffset { get; set; } = -1;
    public int NameLength { get; set; } = 16;
    public long Stride { get; set; } = 128;
}

public sealed class AppConfig
{
    public string Mode { get; set; } = "esp"; // esp (human aim) | assist (esp + aimbot)
    public string ProcessName { get; set; } = "chrome.exe";
    public int Pid { get; set; } = 0;
    public string[] DmaArgs { get; set; } = new[] { "-device", "fpga" };
    // silent-heap = zero-patch read-only V8 heap reader (recommended); v8scan = raw ReadProcessMemory; memory = static offsets; dma = MemProcFS
    public string Backend { get; set; } = "silent-heap";
    public int CdpPort { get; set; } = 9225;
    public bool ShowTeam { get; set; } = false;
    public string TeamMode { get; set; } = "auto"; // auto | red | blue | all

    // browser/game launch (the DMA reader itself does not launch the game)
    public bool LaunchBrowser { get; set; } = true;
    public string BrowserPath { get; set; } = ""; // empty = auto-detect Chrome/Brave/Edge
    public string GameUrl { get; set; } = "https://shootingpoint.xyz/";
    public string ProfileDir { get; set; } = ""; // empty = %LOCALAPPDATA%\RuntimeCache\external-profile

    // module / base resolution
    public string ModuleName { get; set; } = "";
    public ulong ModuleBase { get; set; } = 0;
    public ulong ModuleSize { get; set; } = 0;
    public string BaseSignature { get; set; } = ""; // e.g. "48 8B 05 ?? ?? ?? ??"
    public long SignatureScanOffset { get; set; } = 0;
    public ulong SignatureScanSize { get; set; } = 0; // 0 = whole module
    public long BaseSigOffset { get; set; } = 0;
    public long[] BaseChain { get; set; } = Array.Empty<long>();

    // entity list
    public ulong EntityListAddress { get; set; } = 0; // 0 = Base + EntityListOffset
    public long EntityListOffset { get; set; } = 0;
    public long[] EntityListChain { get; set; } = Array.Empty<long>(); // each step: read u64 at addr, then + offset; empty = addr is array
    public bool EntityListIsPointerArray { get; set; } = true;
    public long EntityPointerStride { get; set; } = 8;
    public int MaxEntities { get; set; } = 64;

    // view/projection matrices (4x4 float, glMatrix column-major)
    public ulong ViewMatrixAddress { get; set; } = 0;
    public long ViewMatrixOffset { get; set; } = 0;
    public long[] ViewMatrixChain { get; set; } = Array.Empty<long>();
    public bool SeparateProjection { get; set; } = true;
    public ulong ProjectionMatrixAddress { get; set; } = 0;
    public long ProjectionMatrixOffset { get; set; } = 0;
    public long[] ProjectionMatrixChain { get; set; } = Array.Empty<long>();

    // optional local player position (for distance + max distance filter)
    public ulong LocalPosAddress { get; set; } = 0;
    public long LocalPosOffset { get; set; } = 0;
    public long[] LocalPosChain { get; set; } = Array.Empty<long>();

    public EntityLayout Entity { get; set; } = new();
    public int LocalTeam { get; set; } = 0;
    public bool TeamFilter { get; set; } = true;
    public float MaxDistance { get; set; } = 300f;
    public float HeadHeight { get; set; } = 1.63f;
    public float ChestHeight { get; set; } = 1.05f;

    // viewport rectangle on screen; 0 size = primary screen bounds
    public int ViewportX { get; set; } = 0;
    public int ViewportY { get; set; } = 0;
    public int ViewportWidth { get; set; } = 0;
    public int ViewportHeight { get; set; } = 0;

    // overlay drawing
    public bool DrawBox { get; set; } = true;
    public bool DrawHealth { get; set; } = true;
    public bool DrawName { get; set; } = true;
    public bool DrawDistance { get; set; } = true;
    public bool DrawFovCircle { get; set; } = true;
    public bool DrawCrosshair { get; set; } = true;
    public bool HideFromCapture { get; set; } = true;
    public int Fps { get; set; } = 60;

    // aimbot (only applies when Mode = "assist"; no triggerbot)
    public float AimFovPx { get; set; } = 180f;
    public string AimKey { get; set; } = "RButton"; // RButton | LButton | Shift | Control | Alt | None
    public string AimBone { get; set; } = "head"; // head | chest
    public float AimSmooth { get; set; } = 10f;
    public float AimMaxStepPx { get; set; } = 18f;
    public float AimDeadzonePx { get; set; } = 2.5f;
    public float AimJitterPx { get; set; } = 0.35f;

    public static AppConfig Load(string path)
    {
        string json = File.ReadAllText(path);
        var opt = new JsonSerializerOptions { PropertyNameCaseInsensitive = true, ReadCommentHandling = JsonCommentHandling.Skip, AllowTrailingCommas = true };
        var cfg = JsonSerializer.Deserialize<AppConfig>(json, opt) ?? new AppConfig();
        if (string.IsNullOrWhiteSpace(cfg.ProcessName)) cfg.ProcessName = "chrome.exe";
        if (string.IsNullOrWhiteSpace(cfg.ModuleName)) cfg.ModuleName = cfg.ProcessName;
        if (cfg.Entity == null) cfg.Entity = new EntityLayout();
        if (cfg.DmaArgs == null || cfg.DmaArgs.Length == 0) cfg.DmaArgs = new[] { "-device", "fpga" };
        if (cfg.Fps < 10 || cfg.Fps > 240) cfg.Fps = 60;
        if (cfg.AimSmooth < 1f) cfg.AimSmooth = 1f;
        return cfg;
    }
}
