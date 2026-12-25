using System.Runtime.InteropServices;

namespace PBExternalDMA;

/// <summary>
/// Pure external memory scanner for Three.js / WebGL games (shootingpoint.xyz) running
/// inside a Chromium renderer process. Uses only ReadProcessMemory + VirtualQueryEx
/// (no JS injection, no CDP, no game file edits).
///
/// Strategy:
/// 1. Locate Three.js PerspectiveCamera.projectionMatrix (uncompressed 64B Float32Array
///    in PartitionAlloc matching viewport aspect ratio + m[11]==-1 + m[15]==0).
/// 2. Locate paired camera.matrixWorldInverse (orthonormal 3x3 rigid transform near the
///    projectionMatrix, or dynamically changing on camera rotation).
/// 3. Periodically scan private RW pages on a background thread for moving 64B Matrix4
///    actor transforms (bottom row 0,0,0,1; position delta over 250ms), cluster nearby
///    bones into player boxes, and project at 60 FPS on the render loop.
/// </summary>
public sealed class V8MatrixScanner : IDisposable
{
    readonly AppConfig _cfg;
    readonly Action<string> _log;
    readonly object _lock = new();

    Win32MemorySource _mem;
    int _attachedPid;
    ulong _projAddr;
    ulong _viewAddr;
    List<ulong> _actorAddrs = new();
    string _scanStatus = "v8scan: waiting for match...";
    bool _disposed;
    readonly Thread _bgThread;

    readonly float[] _proj = new float[16];
    readonly float[] _view = new float[16];
    readonly float[] _matBuf = new float[16];
    readonly byte[] _raw64 = new byte[64];

    public V8MatrixScanner(AppConfig cfg, Action<string> log)
    {
        _cfg = cfg;
        _log = log ?? (_ => { });
        _bgThread = new Thread(BackgroundLoop) { IsBackground = true, Name = "V8MatrixScanner" };
        _bgThread.Start();
    }

    public void Dispose()
    {
        _disposed = true;
        try { _bgThread.Join(1500); } catch { }
        lock (_lock)
        {
            _mem?.Dispose();
            _mem = null;
        }
    }

    public Frame ReadFrame()
    {
        var frame = BuildViewportFrame();

        Win32MemorySource mem;
        ulong projAddr, viewAddr;
        List<ulong> actors;
        string status;
        int pid;
        lock (_lock)
        {
            mem = _mem;
            projAddr = _projAddr;
            viewAddr = _viewAddr;
            actors = _actorAddrs;
            status = _scanStatus;
            pid = _attachedPid;
        }

        if (mem == null || !mem.IsOpen || projAddr == 0 || viewAddr == 0)
        {
            frame.Status = status;
            return frame;
        }

        if (!ReadMat4(mem, projAddr, _proj) || !ReadMat4(mem, viewAddr, _view) ||
            !LooksLikeProjection(_proj, (float)frame.ViewportWidth / MathF.Max(1f, frame.ViewportHeight)) ||
            !LooksLikeRigidTransform(_view))
        {
            lock (_lock)
            {
                _projAddr = 0;
                _viewAddr = 0;
                _actorAddrs = new List<ulong>();
                _scanStatus = "v8scan: camera moved/GC, rescanning...";
            }
            frame.Status = "v8scan: camera moved/GC, rescanning...";
            return frame;
        }

        // Camera world position from inverse view matrix: pos = -R^T * t
        float camX = -(_view[0] * _view[12] + _view[1] * _view[13] + _view[2] * _view[14]);
        float camY = -(_view[4] * _view[12] + _view[5] * _view[13] + _view[6] * _view[14]);
        float camZ = -(_view[8] * _view[12] + _view[9] * _view[13] + _view[10] * _view[14]);

        // Read live actor world positions and cluster bones within 0.85m horizontally
        var clusters = new List<(float X, float MinY, float MaxY, float Z, float Dist)>();
        foreach (ulong addr in actors)
        {
            if (!ReadMat4(mem, addr, _matBuf) || !LooksLikeActorMatrix(_matBuf)) continue;
            float x = _matBuf[12], y = _matBuf[13], z = _matBuf[14];
            float dx = x - camX, dy = y - camY, dz = z - camZ;
            float dist = MathF.Sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 1.6f || (_cfg.MaxDistance > 0 && dist > _cfg.MaxDistance)) continue;

            bool merged = false;
            for (int i = 0; i < clusters.Count; i++)
            {
                var c = clusters[i];
                float hdx = x - c.X, hdz = z - c.Z;
                if (hdx * hdx + hdz * hdz < 0.75f && MathF.Abs(y - c.MinY) < 2.2f)
                {
                    clusters[i] = ((c.X + x) * 0.5f, MathF.Min(c.MinY, y), MathF.Max(c.MaxY, y), (c.Z + z) * 0.5f, MathF.Min(c.Dist, dist));
                    merged = true;
                    break;
                }
            }
            if (!merged && clusters.Count < 48)
                clusters.Add((x, y, y, z, dist));
        }

        foreach (var c in clusters)
        {
            float feetY = c.MinY;
            float headY = (c.MaxY - c.MinY > 0.55f) ? c.MaxY + 0.18f : feetY + _cfg.HeadHeight;
            float aimY = _cfg.AimBone == "chest" ? (feetY + (headY - feetY) * 0.65f) : (headY - 0.12f);

            if (!Project(frame, c.X, feetY, c.Z, out float fx, out float fy)) continue;
            if (!Project(frame, c.X, headY, c.Z, out float hx, out float hy)) continue;
            if (!Project(frame, c.X, aimY, c.Z, out float ax, out float ay)) { ax = hx; ay = hy; }

            float top = MathF.Min(hy, fy);
            float bottom = MathF.Max(hy, fy);
            float h = MathF.Max(10f, bottom - top);
            if (h > frame.ViewportHeight * 0.95f) continue;
            float w = MathF.Max(5f, h * 0.48f);
            float cx = (fx + hx) * 0.5f;

            frame.RawCount++;
            frame.Boxes.Add(new PlayerBox
            {
                X = cx - w * 0.5f,
                Y = top,
                W = w,
                H = h,
                Health = 100f,
                MaxHealth = 100f,
                Distance = c.Dist,
                Name = "",
                AimX = ax,
                AimY = ay
            });
        }

        frame.Status = $"ok v8scan pid={pid} targets={frame.Boxes.Count}/{actors.Count}";
        return frame;
    }

    void BackgroundLoop()
    {
        byte[] chunkBuf = new byte[4 * 1024 * 1024];
        while (!_disposed)
        {
            try
            {
                var vp = BuildViewportFrame();
                float aspect = (float)vp.ViewportWidth / MathF.Max(1f, vp.ViewportHeight);

                Win32MemorySource mem;
                ulong projAddr, viewAddr;
                lock (_lock) { mem = _mem; projAddr = _projAddr; viewAddr = _viewAddr; }

                // 1. Find renderer PID & camera matrices if not locked
                if (mem == null || !mem.IsOpen || projAddr == 0 || viewAddr == 0)
                {
                    if (!TryFindCameraAcrossRenderers(aspect, chunkBuf, out var foundMem, out int foundPid, out ulong pAddr, out ulong vAddr))
                    {
                        SetStatus($"v8scan: scanning {_cfg.ProcessName} for Three.js camera (enter a match)...");
                        SleepCancelable(1500);
                        continue;
                    }
                    lock (_lock)
                    {
                        if (_mem != null && _mem != foundMem) _mem.Dispose();
                        _mem = foundMem;
                        _attachedPid = foundPid;
                        _projAddr = pAddr;
                        _viewAddr = vAddr;
                        _scanStatus = $"v8scan: camera locked pid={foundPid}, scanning moving actors...";
                    }
                    _log($"v8scan: camera locked pid={foundPid} proj=0x{pAddr:X} view=0x{vAddr:X}");
                    mem = foundMem;
                }

                // 2. Refresh moving actor Matrix4 list (2-pass delta scan over 260ms)
                var moving = ScanMovingActors(mem, chunkBuf);
                lock (_lock)
                {
                    if (_projAddr != 0 && _viewAddr != 0)
                        _actorAddrs = moving;
                }
                SleepCancelable(1800);
            }
            catch (Exception e)
            {
                SetStatus("v8scan error: " + e.Message);
                SleepCancelable(1500);
            }
        }
    }

    bool TryFindCameraAcrossRenderers(float aspect, byte[] chunkBuf, out Win32MemorySource bestMem, out int bestPid, out ulong projAddr, out ulong viewAddr)
    {
        bestMem = null; bestPid = 0; projAddr = 0; viewAddr = 0;
        var candidates = new List<int>();
        if (_cfg.Pid > 0)
        {
            candidates.Add(_cfg.Pid);
        }
        else
        {
            foreach (var p in Win32MemorySource.ListProcesses(_cfg.ProcessName).Take(4))
                if (p.WorkingSetMb >= 40) candidates.Add(p.Pid);
        }

        foreach (int pid in candidates)
        {
            if (_disposed) return false;
            if (!Win32MemorySource.TryOpen(pid, out var src, out _)) continue;
            var regions = src.EnumeratePrivateRwRegions();
            var projHits = new List<ulong>();

            foreach (var (rBase, rSize) in regions)
            {
                if (_disposed) { src.Dispose(); return false; }
                for (ulong off = 0; off < rSize; off += (ulong)chunkBuf.Length)
                {
                    int len = (int)Math.Min((ulong)chunkBuf.Length, rSize - off);
                    if (len < 64 || !src.TryReadBytes(rBase + off, chunkBuf, len)) continue;
                    var floats = MemoryMarshal.Cast<byte, float>(chunkBuf.AsSpan(0, len));
                    for (int i = 0; i <= floats.Length - 16; i += 4)
                    {
                        if (floats[i + 11] != -1.0f || floats[i + 15] != 0.0f) continue;
                        if (LooksLikeProjection(floats.Slice(i, 16), aspect))
                        {
                            projHits.Add(rBase + off + (ulong)(i * 4));
                            if (projHits.Count >= 24) break;
                        }
                    }
                    if (projHits.Count >= 24) break;
                }
                if (projHits.Count >= 24) break;
            }

            if (projHits.Count == 0) { src.Dispose(); continue; }

            // Look for paired matrixWorldInverse within +/- 128 KB of each projectionMatrix hit
            byte[] nearBuf = new byte[256 * 1024];
            foreach (ulong pAddr in projHits)
            {
                ulong start = pAddr > 128 * 1024 ? pAddr - 128 * 1024 : pAddr;
                if (!src.TryReadBytes(start, nearBuf, nearBuf.Length)) continue;
                var floats = MemoryMarshal.Cast<byte, float>(nearBuf.AsSpan());
                ulong fallbackView = 0;
                for (int i = 0; i <= floats.Length - 16; i += 4)
                {
                    ulong cand = start + (ulong)(i * 4);
                    if (cand == pAddr) continue;
                    if (floats[i + 3] != 0f || floats[i + 7] != 0f || floats[i + 11] != 0f || floats[i + 15] != 1.0f) continue;
                    if (!LooksLikeRigidTransform(floats.Slice(i, 16))) continue;
                    // Prefer non-identity camera transform (player in-game)
                    bool nonIdentity = MathF.Abs(floats[i + 12]) + MathF.Abs(floats[i + 13]) + MathF.Abs(floats[i + 14]) > 0.05f;
                    if (nonIdentity)
                    {
                        bestMem = src; bestPid = pid; projAddr = pAddr; viewAddr = cand;
                        return true;
                    }
                    if (fallbackView == 0) fallbackView = cand;
                }
                if (fallbackView != 0)
                {
                    bestMem = src; bestPid = pid; projAddr = pAddr; viewAddr = fallbackView;
                    return true;
                }
            }
            src.Dispose();
        }
        return false;
    }

    List<ulong> ScanMovingActors(Win32MemorySource mem, byte[] chunkBuf)
    {
        var snap1 = new List<(ulong Addr, float X, float Y, float Z)>(2048);
        var regions = mem.EnumeratePrivateRwRegions();
        foreach (var (rBase, rSize) in regions)
        {
            if (_disposed) break;
            for (ulong off = 0; off < rSize; off += (ulong)chunkBuf.Length)
            {
                int len = (int)Math.Min((ulong)chunkBuf.Length, rSize - off);
                if (len < 64 || !mem.TryReadBytes(rBase + off, chunkBuf, len)) continue;
                var floats = MemoryMarshal.Cast<byte, float>(chunkBuf.AsSpan(0, len));
                for (int i = 0; i <= floats.Length - 16; i += 4)
                {
                    if (floats[i + 3] != 0f || floats[i + 7] != 0f || floats[i + 11] != 0f || floats[i + 15] != 1.0f) continue;
                    var m = floats.Slice(i, 16);
                    if (!LooksLikeActorMatrix(m)) continue;
                    ulong addr = rBase + off + (ulong)(i * 4);
                    if (addr == _viewAddr || addr == _projAddr) continue;
                    snap1.Add((addr, m[12], m[13], m[14]));
                    if (snap1.Count >= 6000) break;
                }
                if (snap1.Count >= 6000) break;
            }
            if (snap1.Count >= 6000) break;
        }

        SleepCancelable(260);
        if (_disposed) return new List<ulong>();

        var moving = new List<ulong>();
        float[] m2 = new float[16];
        foreach (var item in snap1)
        {
            if (!ReadMat4(mem, item.Addr, m2) || !LooksLikeActorMatrix(m2)) continue;
            float dx = m2[12] - item.X, dy = m2[13] - item.Y, dz = m2[14] - item.Z;
            float d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > 0.0016f && d2 < 625f) // moved between 4cm and 25m in 260ms
            {
                moving.Add(item.Addr);
                if (moving.Count >= 160) break;
            }
        }
        return moving;
    }

    bool ReadMat4(Win32MemorySource mem, ulong addr, float[] dst)
    {
        if (!mem.TryReadBytes(addr, _raw64, 64)) return false;
        Buffer.BlockCopy(_raw64, 0, dst, 0, 64);
        return true;
    }

    static bool LooksLikeProjection(ReadOnlySpan<float> m, float aspect)
    {
        if (m[11] != -1.0f || m[15] != 0.0f) return false;
        if (m[1] != 0f || m[2] != 0f || m[3] != 0f || m[4] != 0f ||
            m[6] != 0f || m[7] != 0f || m[8] != 0f || m[9] != 0f ||
            m[12] != 0f || m[13] != 0f) return false;
        float m0 = m[0], m5 = m[5], m10 = m[10], m14 = m[14];
        if (!float.IsFinite(m0) || !float.IsFinite(m5) || !float.IsFinite(m10) || !float.IsFinite(m14)) return false;
        if (m0 < 0.25f || m0 > 5.0f || m5 < 0.45f || m5 > 7.0f) return false;
        if (m10 > -0.98f || m10 < -1.15f) return false;
        if (m14 > -0.005f || m14 < -20.0f) return false;
        float ratio = m5 / m0;
        return MathF.Abs(ratio - aspect) <= MathF.Max(0.18f, aspect * 0.12f);
    }

    static bool LooksLikeRigidTransform(ReadOnlySpan<float> m)
    {
        if (m[3] != 0f || m[7] != 0f || m[11] != 0f || m[15] != 1.0f) return false;
        for (int i = 0; i < 16; i++) if (!float.IsFinite(m[i])) return false;
        float c0 = m[0] * m[0] + m[1] * m[1] + m[2] * m[2];
        float c1 = m[4] * m[4] + m[5] * m[5] + m[6] * m[6];
        float c2 = m[8] * m[8] + m[9] * m[9] + m[10] * m[10];
        if (MathF.Abs(c0 - 1f) > 0.03f || MathF.Abs(c1 - 1f) > 0.03f || MathF.Abs(c2 - 1f) > 0.03f) return false;
        float dot01 = m[0] * m[4] + m[1] * m[5] + m[2] * m[6];
        float dot02 = m[0] * m[8] + m[1] * m[9] + m[2] * m[10];
        if (MathF.Abs(dot01) > 0.03f || MathF.Abs(dot02) > 0.03f) return false;
        return MathF.Abs(m[12]) < 5000f && MathF.Abs(m[13]) < 5000f && MathF.Abs(m[14]) < 5000f;
    }

    static bool LooksLikeActorMatrix(ReadOnlySpan<float> m)
    {
        if (m[3] != 0f || m[7] != 0f || m[11] != 0f || m[15] != 1.0f) return false;
        float x = m[12], y = m[13], z = m[14];
        if (!float.IsFinite(x) || !float.IsFinite(y) || !float.IsFinite(z)) return false;
        if ((x == 0f && z == 0f) || MathF.Abs(x) > 1500f || MathF.Abs(y) > 400f || MathF.Abs(z) > 1500f) return false;
        float s0 = m[0] * m[0] + m[1] * m[1] + m[2] * m[2];
        float s1 = m[4] * m[4] + m[5] * m[5] + m[6] * m[6];
        float s2 = m[8] * m[8] + m[9] * m[9] + m[10] * m[10];
        return s0 >= 0.00005f && s0 <= 9f && s1 >= 0.00005f && s1 <= 9f && s2 >= 0.00005f && s2 <= 9f;
    }

    bool Project(Frame f, float x, float y, float z, out float sx, out float sy)
    {
        sx = sy = 0;
        float vx = _view[0] * x + _view[4] * y + _view[8] * z + _view[12];
        float vy = _view[1] * x + _view[5] * y + _view[9] * z + _view[13];
        float vz = _view[2] * x + _view[6] * y + _view[10] * z + _view[14];
        float vw = _view[3] * x + _view[7] * y + _view[11] * z + _view[15];

        float cx = _proj[0] * vx + _proj[4] * vy + _proj[8] * vz + _proj[12] * vw;
        float cy = _proj[1] * vx + _proj[5] * vy + _proj[9] * vz + _proj[13] * vw;
        float cw = _proj[3] * vx + _proj[7] * vy + _proj[11] * vz + _proj[15] * vw;
        if (cw <= 0.0001f || !float.IsFinite(cw)) return false;
        float ndcX = cx / cw;
        float ndcY = cy / cw;
        if (!float.IsFinite(ndcX) || !float.IsFinite(ndcY)) return false;
        sx = f.ViewportX + (ndcX * 0.5f + 0.5f) * f.ViewportWidth;
        sy = f.ViewportY + (1f - (ndcY * 0.5f + 0.5f)) * f.ViewportHeight;
        return float.IsFinite(sx) && float.IsFinite(sy);
    }

    Frame BuildViewportFrame()
    {
        var f = new Frame
        {
            ViewportX = _cfg.ViewportX,
            ViewportY = _cfg.ViewportY,
            ViewportWidth = _cfg.ViewportWidth,
            ViewportHeight = _cfg.ViewportHeight
        };
        if (f.ViewportWidth <= 0 || f.ViewportHeight <= 0)
        {
            if (InputSender.TryGetForegroundClientRect(_cfg.ProcessName, out var rc))
            {
                f.ViewportX = rc.Left; f.ViewportY = rc.Top;
                f.ViewportWidth = rc.Width; f.ViewportHeight = rc.Height;
            }
            else
            {
                var vs = SystemInformation.VirtualScreen;
                f.ViewportX = vs.Left; f.ViewportY = vs.Top;
                f.ViewportWidth = vs.Width; f.ViewportHeight = vs.Height;
            }
        }
        return f;
    }

    void SetStatus(string s) { lock (_lock) _scanStatus = s; }

    void SleepCancelable(int ms)
    {
        int step = 50;
        for (int t = 0; t < ms && !_disposed; t += step) Thread.Sleep(step);
    }
}
