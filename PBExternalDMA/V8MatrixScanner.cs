using System.Runtime.InteropServices;

namespace PBExternalDMA;

/// <summary>
/// Pure external memory scanner for Three.js / WebGL games (shootingpoint.xyz) running
/// inside a Chromium renderer process. Uses only ReadProcessMemory + VirtualQueryEx
/// (no JS injection, no CDP, no game file edits).
///
/// Three.js Matrix4.elements is a V8 PACKED_DOUBLE_ELEMENTS JS Array (FixedDoubleArray):
/// 16 consecutive IEEE-754 64-bit doubles (128 bytes), 4-byte aligned inside the V8
/// pointer-compression cage.
/// </summary>
public sealed class V8MatrixScanner : IDisposable
{
    readonly AppConfig _cfg;
    readonly Action<string> _log;
    readonly object _lock = new();

    Win32MemorySource _mem;
    int _attachedPid;
    ulong _cageBase;
    ulong _projAddr;
    ulong _viewAddr;
    List<ulong> _actorAddrs = new();
    string _scanStatus = "v8scan: scanning Chrome for Three.js camera...";
    bool _disposed;
    volatile bool _forceRescan;
    readonly Thread _bgThread;

    readonly double[] _proj = new double[16];
    readonly double[] _view = new double[16];
    readonly double[] _matBuf = new double[16];
    readonly byte[] _raw128 = new byte[128];

    public V8MatrixScanner(AppConfig cfg, Action<string> log)
    {
        _cfg = cfg;
        _log = log ?? (_ => { });
        _bgThread = new Thread(BackgroundLoop) { IsBackground = true, Name = "V8MatrixScanner" };
        _bgThread.Start();
    }

    public void RequestRescan()
    {
        _forceRescan = true;
        lock (_lock)
        {
            _projAddr = 0;
            _viewAddr = 0;
            _actorAddrs = new List<ulong>();
            _scanStatus = "v8scan: rescanning...";
        }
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

        double aspect = (double)frame.ViewportWidth / Math.Max(1.0, frame.ViewportHeight);
        if (!ReadMat4(mem, projAddr, _proj) || !ReadMat4(mem, viewAddr, _view) ||
            !LooksLikeProjection(_proj, aspect) || !LooksLikeRigidTransform(_view))
        {
            RequestRescan();
            frame.Status = "v8scan: camera moved/GC, rescanning...";
            return frame;
        }

        // Camera world position from inverse view matrix: pos = -R^T * t
        double camX = -(_view[0] * _view[12] + _view[1] * _view[13] + _view[2] * _view[14]);
        double camY = -(_view[4] * _view[12] + _view[5] * _view[13] + _view[6] * _view[14]);
        double camZ = -(_view[8] * _view[12] + _view[9] * _view[13] + _view[10] * _view[14]);

        // Read live actor world positions and cluster bones within 0.85m horizontally
        var clusters = new List<(double X, double MinY, double MaxY, double Z, double Dist)>();
        foreach (ulong addr in actors)
        {
            if (!ReadMat4(mem, addr, _matBuf) || !LooksLikeActorMatrix(_matBuf)) continue;
            double x = _matBuf[12], y = _matBuf[13], z = _matBuf[14];
            double dx = x - camX, dy = y - camY, dz = z - camZ;
            double dist = Math.Sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 1.6 || (_cfg.MaxDistance > 0 && dist > _cfg.MaxDistance)) continue;

            bool merged = false;
            for (int i = 0; i < clusters.Count; i++)
            {
                var c = clusters[i];
                double hdx = x - c.X, hdz = z - c.Z;
                if (hdx * hdx + hdz * hdz < 0.75 && Math.Abs(y - c.MinY) < 2.2)
                {
                    clusters[i] = ((c.X + x) * 0.5, Math.Min(c.MinY, y), Math.Max(c.MaxY, y), (c.Z + z) * 0.5, Math.Min(c.Dist, dist));
                    merged = true;
                    break;
                }
            }
            if (!merged && clusters.Count < 48)
                clusters.Add((x, y, y, z, dist));
        }

        foreach (var c in clusters)
        {
            double feetY = c.MinY;
            double headY = (c.MaxY - c.MinY > 0.55) ? c.MaxY + 0.18 : feetY + _cfg.HeadHeight;
            double aimY = _cfg.AimBone == "chest" ? (feetY + (headY - feetY) * 0.65) : (headY - 0.12);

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
                Distance = (float)c.Dist,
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
                double aspect = (double)vp.ViewportWidth / Math.Max(1.0, vp.ViewportHeight);

                Win32MemorySource mem;
                ulong projAddr, viewAddr, cageBase;
                lock (_lock) { mem = _mem; projAddr = _projAddr; viewAddr = _viewAddr; cageBase = _cageBase; }

                if (_forceRescan || mem == null || !mem.IsOpen || projAddr == 0 || viewAddr == 0)
                {
                    _forceRescan = false;
                    if (!TryFindCameraAcrossRenderers(aspect, chunkBuf, out var foundMem, out int foundPid, out ulong pAddr, out ulong vAddr))
                    {
                        SetStatus($"v8scan: scanning {_cfg.ProcessName} for Three.js camera (enter a match)...");
                        SleepCancelable(1500);
                        continue;
                    }
                    cageBase = pAddr & 0xFFFF_0000_0000UL;
                    lock (_lock)
                    {
                        if (_mem != null && _mem != foundMem) _mem.Dispose();
                        _mem = foundMem;
                        _attachedPid = foundPid;
                        _cageBase = cageBase;
                        _projAddr = pAddr;
                        _viewAddr = vAddr;
                        _scanStatus = $"v8scan: camera locked pid={foundPid}, scanning moving actors...";
                    }
                    _log($"v8scan: camera locked pid={foundPid} proj=0x{pAddr:X} view=0x{vAddr:X}");
                    mem = foundMem;
                }

                var moving = ScanMovingActors(mem, cageBase, chunkBuf);
                lock (_lock)
                {
                    if (_projAddr != 0 && _viewAddr != 0)
                        _actorAddrs = moving;
                }
                SleepCancelable(1600);
            }
            catch (Exception e)
            {
                SetStatus("v8scan error: " + e.Message);
                SleepCancelable(1500);
            }
        }
    }

    bool TryFindCameraAcrossRenderers(double aspect, byte[] chunkBuf, out Win32MemorySource bestMem, out int bestPid, out ulong projAddr, out ulong viewAddr)
    {
        bestMem = null; bestPid = 0; projAddr = 0; viewAddr = 0;
        var candidates = new List<int>();
        if (_cfg.Pid > 0)
        {
            candidates.Add(_cfg.Pid);
        }
        else
        {
            foreach (var p in Win32MemorySource.ListProcesses(_cfg.ProcessName).Take(5))
                if (p.WorkingSetMb >= 40) candidates.Add(p.Pid);
        }

        foreach (int pid in candidates)
        {
            if (_disposed) return false;
            if (!Win32MemorySource.TryOpen(pid, out var src, out _)) continue;
            var regions = src.EnumeratePrivateRwRegions(256UL * 1024 * 1024);
            var projHits = new List<ulong>();

            foreach (var (rBase, rSize) in regions)
            {
                if (_disposed) { src.Dispose(); return false; }
                for (ulong off = 0; off < rSize; off += (ulong)chunkBuf.Length)
                {
                    int len = (int)Math.Min((ulong)chunkBuf.Length, rSize - off);
                    if (len < 128 || !src.TryReadBytes(rBase + off, chunkBuf, len)) continue;
                    // V8 FixedDoubleArray can be 4-byte aligned (addr % 8 == 0 or 4)
                    for (int b = 0; b <= len - 128; b += 4)
                    {
                        double m11 = BitConverter.ToDouble(chunkBuf, b + 88);
                        if (m11 != -1.0) continue;
                        double m15 = BitConverter.ToDouble(chunkBuf, b + 120);
                        if (m15 != 0.0) continue;
                        if (LooksLikeProjectionBytes(chunkBuf, b, aspect))
                        {
                            projHits.Add(rBase + off + (ulong)b);
                            if (projHits.Count >= 16) break;
                        }
                    }
                    if (projHits.Count >= 16) break;
                }
                if (projHits.Count >= 16) break;
            }

            if (projHits.Count == 0) { src.Dispose(); continue; }

            // Find paired matrixWorldInverse (look for inverse pair A*B ≈ I near projectionMatrix, or non-identity rigid transform)
            byte[] nearBuf = new byte[512 * 1024];
            foreach (ulong pAddr in projHits)
            {
                ulong start = pAddr > 256 * 1024 ? pAddr - 256 * 1024 : pAddr;
                if (!src.TryReadBytes(start, nearBuf, nearBuf.Length)) continue;
                var rigids = new List<(ulong Addr, double[] Mat)>();
                for (int b = 0; b <= nearBuf.Length - 128; b += 4)
                {
                    if (BitConverter.ToDouble(nearBuf, b + 120) != 1.0) continue;
                    if (BitConverter.ToDouble(nearBuf, b + 24) != 0.0 ||
                        BitConverter.ToDouble(nearBuf, b + 56) != 0.0 ||
                        BitConverter.ToDouble(nearBuf, b + 88) != 0.0) continue;
                    double[] mat = new double[16];
                    Buffer.BlockCopy(nearBuf, b, mat, 0, 128);
                    if (!LooksLikeRigidTransform(mat)) continue;
                    bool nonId = Math.Abs(mat[12]) + Math.Abs(mat[13]) + Math.Abs(mat[14]) > 0.05;
                    if (nonId)
                    {
                        rigids.Add((start + (ulong)b, mat));
                        if (rigids.Count >= 64) break;
                    }
                }

                // Prefer exact inverse pair (matrixWorld & matrixWorldInverse): pick the one whose inverse has positive Y (camera world height)
                for (int i = 0; i < rigids.Count; i++)
                {
                    for (int j = i + 1; j < rigids.Count; j++)
                    {
                        if (!AreInverses(rigids[i].Mat, rigids[j].Mat)) continue;
                        // Camera world matrix has Y > 0; its inverse is matrixWorldInverse
                        double yi = rigids[i].Mat[13], yj = rigids[j].Mat[13];
                        ulong chosen = (yi >= yj) ? rigids[j].Addr : rigids[i].Addr;
                        bestMem = src; bestPid = pid; projAddr = pAddr; viewAddr = chosen;
                        return true;
                    }
                }
                if (rigids.Count > 0)
                {
                    bestMem = src; bestPid = pid; projAddr = pAddr; viewAddr = rigids[0].Addr;
                    return true;
                }
            }
            src.Dispose();
        }
        return false;
    }

    List<ulong> ScanMovingActors(Win32MemorySource mem, ulong cageBase, byte[] chunkBuf)
    {
        var snap1 = new List<(ulong Addr, double X, double Y, double Z)>(2048);
        var regions = mem.EnumeratePrivateRwRegions(256UL * 1024 * 1024);
        double[] m = new double[16];

        foreach (var (rBase, rSize) in regions)
        {
            if (_disposed) break;
            // Stay inside the V8 4 GB pointer-compression cage where Three.js JS arrays live
            if (cageBase != 0 && (rBase & 0xFFFF_0000_0000UL) != cageBase) continue;
            for (ulong off = 0; off < rSize; off += (ulong)chunkBuf.Length)
            {
                int len = (int)Math.Min((ulong)chunkBuf.Length, rSize - off);
                if (len < 128 || !mem.TryReadBytes(rBase + off, chunkBuf, len)) continue;
                for (int b = 0; b <= len - 128; b += 4)
                {
                    if (BitConverter.ToDouble(chunkBuf, b + 120) != 1.0) continue;
                    if (BitConverter.ToDouble(chunkBuf, b + 24) != 0.0 ||
                        BitConverter.ToDouble(chunkBuf, b + 56) != 0.0 ||
                        BitConverter.ToDouble(chunkBuf, b + 88) != 0.0) continue;
                    Buffer.BlockCopy(chunkBuf, b, m, 0, 128);
                    if (!LooksLikeActorMatrix(m)) continue;
                    ulong addr = rBase + off + (ulong)b;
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
        double[] m2 = new double[16];
        foreach (var item in snap1)
        {
            if (!ReadMat4(mem, item.Addr, m2) || !LooksLikeActorMatrix(m2)) continue;
            double dx = m2[12] - item.X, dy = m2[13] - item.Y, dz = m2[14] - item.Z;
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > 0.0016 && d2 < 625.0) // moved 4cm..25m in 260ms
            {
                moving.Add(item.Addr);
                if (moving.Count >= 160) break;
            }
        }
        return moving;
    }

    bool ReadMat4(Win32MemorySource mem, ulong addr, double[] dst)
    {
        if (!mem.TryReadBytes(addr, _raw128, 128)) return false;
        Buffer.BlockCopy(_raw128, 0, dst, 0, 128);
        return true;
    }

    static bool LooksLikeProjectionBytes(byte[] buf, int b, double aspect)
    {
        if (BitConverter.ToDouble(buf, b + 8) != 0.0 || BitConverter.ToDouble(buf, b + 16) != 0.0 || BitConverter.ToDouble(buf, b + 24) != 0.0 ||
            BitConverter.ToDouble(buf, b + 32) != 0.0 || BitConverter.ToDouble(buf, b + 48) != 0.0 || BitConverter.ToDouble(buf, b + 56) != 0.0 ||
            BitConverter.ToDouble(buf, b + 64) != 0.0 || BitConverter.ToDouble(buf, b + 72) != 0.0 ||
            BitConverter.ToDouble(buf, b + 96) != 0.0 || BitConverter.ToDouble(buf, b + 104) != 0.0) return false;
        double m0 = BitConverter.ToDouble(buf, b);
        double m5 = BitConverter.ToDouble(buf, b + 40);
        double m10 = BitConverter.ToDouble(buf, b + 80);
        double m14 = BitConverter.ToDouble(buf, b + 112);
        if (!double.IsFinite(m0) || !double.IsFinite(m5) || !double.IsFinite(m10) || !double.IsFinite(m14)) return false;
        if (m0 < 0.25 || m0 > 5.0 || m5 < 0.45 || m5 > 7.0) return false;
        if (m10 > -0.95 || m10 < -1.15) return false;
        if (m14 > -0.005 || m14 < -20.0) return false;
        double ratio = m5 / m0;
        return Math.Abs(ratio - aspect) <= Math.Max(0.22, aspect * 0.15);
    }

    static bool LooksLikeProjection(double[] m, double aspect)
    {
        if (m[11] != -1.0 || m[15] != 0.0) return false;
        if (m[1] != 0 || m[2] != 0 || m[3] != 0 || m[4] != 0 ||
            m[6] != 0 || m[7] != 0 || m[8] != 0 || m[9] != 0 ||
            m[12] != 0 || m[13] != 0) return false;
        if (!double.IsFinite(m[0]) || !double.IsFinite(m[5]) || !double.IsFinite(m[10]) || !double.IsFinite(m[14])) return false;
        if (m[0] < 0.25 || m[0] > 5.0 || m[5] < 0.45 || m[5] > 7.0) return false;
        if (m[10] > -0.95 || m[10] < -1.15) return false;
        if (m[14] > -0.005 || m[14] < -20.0) return false;
        double ratio = m[5] / m[0];
        return Math.Abs(ratio - aspect) <= Math.Max(0.22, aspect * 0.15);
    }

    static bool LooksLikeRigidTransform(double[] m)
    {
        if (m[3] != 0 || m[7] != 0 || m[11] != 0 || m[15] != 1.0) return false;
        for (int i = 0; i < 16; i++) if (!double.IsFinite(m[i])) return false;
        double c0 = m[0] * m[0] + m[1] * m[1] + m[2] * m[2];
        double c1 = m[4] * m[4] + m[5] * m[5] + m[6] * m[6];
        double c2 = m[8] * m[8] + m[9] * m[9] + m[10] * m[10];
        if (Math.Abs(c0 - 1.0) > 0.03 || Math.Abs(c1 - 1.0) > 0.03 || Math.Abs(c2 - 1.0) > 0.03) return false;
        double dot01 = m[0] * m[4] + m[1] * m[5] + m[2] * m[6];
        double dot02 = m[0] * m[8] + m[1] * m[9] + m[2] * m[10];
        if (Math.Abs(dot01) > 0.03 || Math.Abs(dot02) > 0.03) return false;
        return Math.Abs(m[12]) < 5000 && Math.Abs(m[13]) < 5000 && Math.Abs(m[14]) < 5000;
    }

    static bool AreInverses(double[] a, double[] b)
    {
        // Check translation part of A * B ≈ (0, 0, 0)
        double tx = a[0] * b[12] + a[4] * b[13] + a[8] * b[14] + a[12];
        double ty = a[1] * b[12] + a[5] * b[13] + a[9] * b[14] + a[13];
        double tz = a[2] * b[12] + a[6] * b[13] + a[10] * b[14] + a[14];
        return Math.Abs(tx) < 0.05 && Math.Abs(ty) < 0.05 && Math.Abs(tz) < 0.05;
    }

    static bool LooksLikeActorMatrix(double[] m)
    {
        if (m[3] != 0 || m[7] != 0 || m[11] != 0 || m[15] != 1.0) return false;
        double x = m[12], y = m[13], z = m[14];
        if (!double.IsFinite(x) || !double.IsFinite(y) || !double.IsFinite(z)) return false;
        if ((x == 0 && z == 0) || Math.Abs(x) > 1500 || Math.Abs(y) > 400 || Math.Abs(z) > 1500) return false;
        double s0 = m[0] * m[0] + m[1] * m[1] + m[2] * m[2];
        double s1 = m[4] * m[4] + m[5] * m[5] + m[6] * m[6];
        double s2 = m[8] * m[8] + m[9] * m[9] + m[10] * m[10];
        return s0 >= 0.00005 && s0 <= 9.0 && s1 >= 0.00005 && s1 <= 9.0 && s2 >= 0.00005 && s2 <= 9.0;
    }

    bool Project(Frame f, double x, double y, double z, out float sx, out float sy)
    {
        sx = sy = 0;
        double vx = _view[0] * x + _view[4] * y + _view[8] * z + _view[12];
        double vy = _view[1] * x + _view[5] * y + _view[9] * z + _view[13];
        double vz = _view[2] * x + _view[6] * y + _view[10] * z + _view[14];
        double vw = _view[3] * x + _view[7] * y + _view[11] * z + _view[15];

        double cx = _proj[0] * vx + _proj[4] * vy + _proj[8] * vz + _proj[12] * vw;
        double cy = _proj[1] * vx + _proj[5] * vy + _proj[9] * vz + _proj[13] * vw;
        double cw = _proj[3] * vx + _proj[7] * vy + _proj[11] * vz + _proj[15] * vw;
        if (cw <= 0.0001 || !double.IsFinite(cw)) return false;
        double ndcX = cx / cw;
        double ndcY = cy / cw;
        if (!double.IsFinite(ndcX) || !double.IsFinite(ndcY)) return false;
        sx = (float)(f.ViewportX + (ndcX * 0.5 + 0.5) * f.ViewportWidth);
        sy = (float)(f.ViewportY + (1.0 - (ndcY * 0.5 + 0.5)) * f.ViewportHeight);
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
