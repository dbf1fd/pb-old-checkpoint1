using System.Text;

namespace PBExternalDMA;

public sealed class PlayerBox
{
    public float X, Y, W, H;
    public float Health, MaxHealth;
    public float Distance;
    public string Name = "";
    public float AimX, AimY;
    public int Team = -1;
    public bool IsEnemy = true;
}

public sealed class Frame
{
    public List<PlayerBox> Boxes { get; } = new();
    public int ViewportX, ViewportY, ViewportWidth, ViewportHeight;
    public int RawCount;
    public string Status = "";
}

/// <summary>
/// Reads the browser/game actors from DMA memory via configurable pointer chains,
/// signatures and entity layouts. Offsets are target-build specific and must be
/// supplied in config JSON (see README).
/// </summary>
public sealed class GameReader
{
    readonly AppConfig _cfg;
    readonly IMemorySource _mem;
    readonly int _pid;
    readonly Action<string> _log;
    readonly float[] _view = new float[16];
    readonly float[] _proj = new float[16];

    ulong _baseAddr;
    ulong _sigAddr;
    bool _sigScanned;
    long _lastBaseLog;

    public GameReader(AppConfig cfg, IMemorySource mem, int pid, Action<string> log)
    {
        _cfg = cfg;
        _mem = mem;
        _pid = pid;
        _log = log ?? (_ => { });
    }

    public Frame ReadFrame()
    {
        var frame = new Frame
        {
            ViewportX = _cfg.ViewportX,
            ViewportY = _cfg.ViewportY,
            ViewportWidth = _cfg.ViewportWidth,
            ViewportHeight = _cfg.ViewportHeight
        };
        if (frame.ViewportWidth <= 0 || frame.ViewportHeight <= 0)
        {
            if (InputSender.TryGetForegroundClientRect(_cfg.ProcessName, out var rc))
            {
                frame.ViewportX = rc.Left;
                frame.ViewportY = rc.Top;
                frame.ViewportWidth = rc.Width;
                frame.ViewportHeight = rc.Height;
            }
            else
            {
                var vs = SystemInformation.VirtualScreen;
                frame.ViewportX = vs.Left;
                frame.ViewportY = vs.Top;
                frame.ViewportWidth = vs.Width;
                frame.ViewportHeight = vs.Height;
            }
        }

        ulong baseAddr = ResolveBase(out string baseErr);
        if (baseAddr == 0)
        {
            frame.Status = string.IsNullOrEmpty(baseErr) ? "base address not resolved (set ModuleBase/BaseSignature/offsets)" : baseErr;
            return frame;
        }

        bool haveMatrix;
        if (_cfg.SeparateProjection)
        {
            haveMatrix = ReadMatrix(_cfg.ViewMatrixAddress, _cfg.ViewMatrixOffset, _cfg.ViewMatrixChain, _view)
                         && ReadMatrix(_cfg.ProjectionMatrixAddress, _cfg.ProjectionMatrixOffset, _cfg.ProjectionMatrixChain, _proj);
        }
        else
        {
            haveMatrix = ReadMatrix(_cfg.ViewMatrixAddress, _cfg.ViewMatrixOffset, _cfg.ViewMatrixChain, _view);
        }
        if (!haveMatrix)
        {
            frame.Status = "view/projection matrix not readable (check matrix offsets)";
            return frame;
        }

        bool haveLocal = TryReadLocalPos(baseAddr, out float lx, out float ly, out float lz);

        ulong listStart = _cfg.EntityListAddress != 0 ? _cfg.EntityListAddress : unchecked(baseAddr + (ulong)_cfg.EntityListOffset);
        if (!_mem.ResolveChain(listStart, _cfg.EntityListChain, out ulong listAddr))
        {
            frame.Status = "entity list pointer not readable (check EntityListAddress/Offset/Chain)";
            return frame;
        }

        int max = Math.Clamp(_cfg.MaxEntities, 1, 512);
        for (int i = 0; i < max; i++)
        {
            ulong entAddr;
            if (_cfg.EntityListIsPointerArray)
            {
                ulong slot = unchecked(listAddr + (ulong)(i * _cfg.EntityPointerStride));
                if (!_mem.TryReadU64(slot, out entAddr) || entAddr == 0) continue;
            }
            else
            {
                entAddr = unchecked(listAddr + (ulong)(i * _cfg.Entity.Stride));
            }

            var e = _cfg.Entity;
            if (e.ValidOffset >= 0)
            {
                if (!_mem.TryReadI32(unchecked(entAddr + (ulong)e.ValidOffset), out int valid)) continue;
                if (valid != e.ValidValue) continue;
            }
            if (!_mem.TryReadF32(unchecked(entAddr + (ulong)e.PosXOffset), out float x) ||
                !_mem.TryReadF32(unchecked(entAddr + (ulong)e.PosYOffset), out float y) ||
                !_mem.TryReadF32(unchecked(entAddr + (ulong)e.PosZOffset), out float z)) continue;
            if (!IsFinite3(x, y, z) || (x == 0f && z == 0f)) continue;

            int team = 0;
            if (e.TeamOffset >= 0) _mem.TryReadI32(unchecked(entAddr + (ulong)e.TeamOffset), out team);
            if (_cfg.TeamFilter && e.TeamOffset >= 0 && team == _cfg.LocalTeam) continue;

            float hp = 100f, maxHp = 100f;
            if (e.HealthOffset >= 0 && !_mem.TryReadF32(unchecked(entAddr + (ulong)e.HealthOffset), out hp)) continue;
            if (e.MaxHealthOffset >= 0 && _mem.TryReadF32(unchecked(entAddr + (ulong)e.MaxHealthOffset), out float mh) && mh > 0) maxHp = mh;
            if (hp <= 0f && e.HealthOffset >= 0) continue;
            if (maxHp <= 0f) maxHp = 100f;

            float dist = -1f;
            if (haveLocal)
            {
                float dx = x - lx, dy = y - ly, dz = z - lz;
                dist = MathF.Sqrt(dx * dx + dy * dy + dz * dz);
                if (_cfg.MaxDistance > 0 && dist > _cfg.MaxDistance) continue;
            }

            if (!Project(frame, x, y, z, out float fx, out float fy)) continue;
            if (!Project(frame, x, y + _cfg.HeadHeight, z, out float hx, out float hy)) continue;
            float aimH = _cfg.AimBone == "chest" ? _cfg.ChestHeight : _cfg.HeadHeight;
            if (!Project(frame, x, y + aimH, z, out float ax, out float ay)) { ax = hx; ay = hy; }

            float top = MathF.Min(hy, fy);
            float bottom = MathF.Max(hy, fy);
            float h = MathF.Max(8f, bottom - top);
            float w = MathF.Max(4f, h * 0.5f);
            float cx = (fx + hx) * 0.5f;

            string name = "";
            if (e.NameOffset >= 0 && e.NameLength > 0)
            {
                byte[] nb = new byte[Math.Clamp(e.NameLength, 1, 64)];
                if (_mem.TryRead(unchecked(entAddr + (ulong)e.NameOffset), nb))
                {
                    int end = Array.IndexOf(nb, (byte)0);
                    if (end < 0) end = nb.Length;
                    name = Encoding.UTF8.GetString(nb, 0, end).Trim();
                }
            }

            frame.RawCount++;
            frame.Boxes.Add(new PlayerBox
            {
                X = cx - w * 0.5f,
                Y = top,
                W = w,
                H = h,
                Health = hp,
                MaxHealth = maxHp,
                Distance = dist,
                Name = name,
                AimX = ax,
                AimY = ay
            });
        }

        frame.Status = "ok " + frame.Boxes.Count + "/" + frame.RawCount;
        return frame;
    }

    bool IsFinite3(float x, float y, float z) =>
        !float.IsNaN(x) && !float.IsNaN(y) && !float.IsNaN(z) &&
        !float.IsInfinity(x) && !float.IsInfinity(y) && !float.IsInfinity(z);

    ulong ResolveBase(out string error)
    {
        error = "";
        if (_baseAddr != 0) return _baseAddr;

        ulong modBase = _cfg.ModuleBase;
        ulong modSize = _cfg.ModuleSize;
        if (modBase == 0)
        {
            if (!LocalProcessInfo.TryModule(_pid, _cfg.ModuleName, out modBase, out ulong localSize))
            {
                error = "module base unknown: set ModuleBase in config or run locally with accessible " + _cfg.ModuleName;
                return 0;
            }
            if (modSize == 0) modSize = localSize;
        }
        if (modSize == 0) modSize = 0x4000000;

        ulong root;
        if (!string.IsNullOrWhiteSpace(_cfg.BaseSignature))
        {
            if (!_sigScanned)
            {
                _sigScanned = true;
                ulong scanStart = unchecked(modBase + (ulong)_cfg.SignatureScanOffset);
                ulong scanSize = _cfg.SignatureScanSize > 0 ? _cfg.SignatureScanSize : modSize;
                _sigAddr = ScanSignature(scanStart, scanSize, _cfg.BaseSignature);
                if (_sigAddr != 0) _sigAddr = unchecked(_sigAddr + (ulong)_cfg.BaseSigOffset);
            }
            if (_sigAddr == 0)
            {
                error = "BaseSignature not found in module memory";
                return 0;
            }
            root = _sigAddr;
        }
        else
        {
            root = modBase;
        }

        if (!_mem.ResolveChain(root, _cfg.BaseChain, out ulong resolved))
        {
            error = "BaseChain pointer not readable";
            return 0;
        }
        _baseAddr = resolved;
        return _baseAddr;
    }

    bool ReadMatrix(ulong absolute, long offset, long[] chain, float[] dst)
    {
        ulong start = absolute != 0 ? absolute : unchecked(ResolveBase(out _) + (ulong)offset);
        if (start == 0) return false;
        if (!_mem.ResolveChain(start, chain, out ulong addr)) return false;
        return _mem.TryReadF32Array(addr, dst);
    }

    bool TryReadLocalPos(ulong baseAddr, out float x, out float y, out float z)
    {
        x = y = z = 0;
        ulong start = _cfg.LocalPosAddress != 0 ? _cfg.LocalPosAddress : (baseAddr == 0 ? 0 : unchecked(baseAddr + (ulong)_cfg.LocalPosOffset));
        if (start == 0) return false;
        if (!_mem.ResolveChain(start, _cfg.LocalPosChain, out ulong addr)) return false;
        return _mem.TryReadF32(addr, out x)
            && _mem.TryReadF32(unchecked(addr + 4), out y)
            && _mem.TryReadF32(unchecked(addr + 8), out z);
    }

    bool Project(Frame f, float x, float y, float z, out float sx, out float sy)
    {
        sx = sy = 0;
        float cx, cy, cz, cw;
        if (_cfg.SeparateProjection)
        {
            Transform(_view, x, y, z, 1f, out float vx, out float vy, out float vz, out float vw);
            Transform(_proj, vx, vy, vz, vw, out cx, out cy, out cz, out cw);
        }
        else
        {
            Transform(_view, x, y, z, 1f, out cx, out cy, out cz, out cw);
        }
        if (cw <= 0.0001f || float.IsNaN(cw) || float.IsInfinity(cw)) return false;
        float ndcX = cx / cw;
        float ndcY = cy / cw;
        if (float.IsNaN(ndcX) || float.IsNaN(ndcY)) return false;
        sx = f.ViewportX + (ndcX * 0.5f + 0.5f) * f.ViewportWidth;
        sy = f.ViewportY + (1f - (ndcY * 0.5f + 0.5f)) * f.ViewportHeight;
        return !float.IsInfinity(sx) && !float.IsInfinity(sy);
    }

    // glMatrix column-major multiply: out[row] = sum_col m[col*4+row] * v[col]
    static void Transform(float[] m, float x, float y, float z, float w, out float ox, out float oy, out float oz, out float ow)
    {
        ox = m[0] * x + m[4] * y + m[8] * z + m[12] * w;
        oy = m[1] * x + m[5] * y + m[9] * z + m[13] * w;
        oz = m[2] * x + m[6] * y + m[10] * z + m[14] * w;
        ow = m[3] * x + m[7] * y + m[11] * z + m[15] * w;
    }

    ulong ScanSignature(ulong start, ulong size, string patternText)
    {
        byte[] pat;
        bool[] mask;
        if (!ParsePattern(patternText, out pat, out mask)) return 0;
        const int chunk = 1024 * 1024;
        byte[] buf = new byte[chunk + pat.Length];
        ulong end = unchecked(start + size);
        for (ulong addr = start; addr < end;)
        {
            int want = (int)Math.Min((ulong)buf.Length, end - addr);
            if (want < pat.Length) break;
            Span<byte> span = buf.AsSpan(0, want);
            if (!_mem.TryRead(addr, span)) { addr += (ulong)chunk; continue; }
            int limit = want - pat.Length;
            for (int i = 0; i <= limit; i++)
            {
                bool ok = true;
                for (int j = 0; j < pat.Length; j++)
                {
                    if (mask[j] && buf[i + j] != pat[j]) { ok = false; break; }
                }
                if (ok) return unchecked(addr + (ulong)i);
            }
            ulong step = (ulong)Math.Max(1, want - pat.Length + 1);
            addr += step;
        }
        return 0;
    }

    static bool ParsePattern(string text, out byte[] pat, out bool[] mask)
    {
        pat = null;
        mask = null;
        var parts = text.Split(new[] { ' ', '\t', '\r', '\n' }, StringSplitOptions.RemoveEmptyEntries);
        var bytes = new List<byte>();
        var masks = new List<bool>();
        foreach (var p in parts)
        {
            if (p == "?" || p == "??")
            {
                bytes.Add(0);
                masks.Add(false);
            }
            else if (byte.TryParse(p, System.Globalization.NumberStyles.HexNumber, null, out byte b))
            {
                bytes.Add(b);
                masks.Add(true);
            }
            else return false;
        }
        if (bytes.Count == 0) return false;
        pat = bytes.ToArray();
        mask = masks.ToArray();
        return true;
    }
}
