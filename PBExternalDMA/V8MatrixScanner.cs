using System.Runtime.InteropServices;

namespace PBExternalDMA;

/// <summary>
/// Pure external memory scanner for Three.js / WebGL games (shootingpoint.xyz) running
/// inside a Chromium renderer process. Uses only ReadProcessMemory + VirtualQueryEx
/// (no JS injection, no CDP, no game file edits).
///
/// Verified live layout in Chromium V8 (64-bit pointer compression cage):
/// - Three.js Matrix4.elements is a V8 FixedDoubleArray: 128 bytes (16 x double), 4-byte aligned.
/// - Three.js PerspectiveCamera allocates consecutive Matrix4.elements spaced by 136 bytes (0x88):
///     projAddr - 408 : camera.matrix             (equals matrixWorld when parent is Scene)
///     projAddr - 272 : camera.matrixWorld        (t = live camera world position, w_m1 == 0)
///     projAddr - 136 : camera.matrixWorldInverse (exact inverse of matrixWorld, inv_m4 == 0)
///     projAddr +   0 : camera.projectionMatrix   (m11 == -1, m15 == 0, m5/m0 == aspect)
/// - Remote player skeletons have 15-40 animated bone Matrix4s (even idle breathing moves
///   bones by >= 1cm). Clustering moving bones (>= 3 bones within 1.0m XZ) isolates real
///   players from stray props/particles and gives exact feet (MinY) and head (MaxY) heights.
/// </summary>
public sealed class V8MatrixScanner : IDisposable
{
    const int MatrixStep = 136; // 8-byte FixedDoubleArray header + 128-byte double[16]

    readonly AppConfig _cfg;
    readonly Action<string> _log;
    readonly object _lock = new();

    Win32MemorySource _mem;
    int _attachedPid;
    ulong _cageBase;
    ulong _projAddr;
    ulong _viewAddr;
    ulong _worldAddr;
    HashSet<ulong> _actorSet = new();
    List<ulong> _actorList = new();
    string _scanStatus = "v8scan: scanning Chrome for exact Three.js camera...";
    bool _disposed;
    volatile bool _forceRescan;
    readonly Thread _bgThread;

    readonly double[] _proj = new double[16];
    readonly double[] _view = new double[16];
    readonly double[] _world = new double[16];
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
            _worldAddr = 0;
            _actorSet.Clear();
            _actorList = new List<ulong>();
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

    struct BoneCluster
    {
        public double SumX, SumZ;
        public double MinY, MaxY;
        public double MinDist;
        public int Count;
        public double AvgX => SumX / Count;
        public double AvgZ => SumZ / Count;
    }

    public Frame ReadFrame()
    {
        var frame = BuildViewportFrame();

        Win32MemorySource mem;
        ulong projAddr, viewAddr, worldAddr;
        List<ulong> actors;
        string status;
        int pid;
        lock (_lock)
        {
            mem = _mem;
            projAddr = _projAddr;
            viewAddr = _viewAddr;
            worldAddr = _worldAddr;
            actors = _actorList;
            status = _scanStatus;
            pid = _attachedPid;
        }

        if (mem == null || !mem.IsOpen || projAddr == 0 || viewAddr == 0 || worldAddr == 0)
        {
            frame.Status = status;
            return frame;
        }

        double aspect = (double)frame.ViewportWidth / Math.Max(1.0, frame.ViewportHeight);
        if (!ReadMat4(mem, projAddr, _proj) || !ReadMat4(mem, viewAddr, _view) || !ReadMat4(mem, worldAddr, _world) ||
            !LooksLikeProjection(_proj, aspect) || !LooksLikeRigidTransform(_view) || !AreInverses(_world, _view))
        {
            RequestRescan();
            frame.Status = "v8scan: camera moved/GC, rescanning...";
            return frame;
        }

        double camX = _world[12], camY = _world[13], camZ = _world[14];

        // Cluster live skeleton bones by (X, Z) within 0.95m and Y within 2.2m
        var clusters = new List<BoneCluster>(32);
        foreach (ulong addr in actors)
        {
            if (!ReadMat4(mem, addr, _matBuf) || !LooksLikeActorMatrix(_matBuf)) continue;
            double x = _matBuf[12], y = _matBuf[13], z = _matBuf[14];
            double dx = x - camX, dy = y - camY, dz = z - camZ;
            double dist = Math.Sqrt(dx * dx + dy * dy + dz * dz);
            // Exclude local player's own viewmodel / first-person arms (within 1.35m of camera)
            if (dist < 1.35 || (_cfg.MaxDistance > 0 && dist > _cfg.MaxDistance)) continue;

            int match = -1;
            for (int i = 0; i < clusters.Count; i++)
            {
                var c = clusters[i];
                double hdx = x - c.AvgX, hdz = z - c.AvgZ;
                if (hdx * hdx + hdz * hdz < 0.90 && Math.Abs(y - c.MinY) < 2.2 && Math.Abs(y - c.MaxY) < 2.2)
                {
                    match = i;
                    break;
                }
            }
            if (match >= 0)
            {
                var c = clusters[match];
                c.SumX += x;
                c.SumZ += z;
                if (y < c.MinY) c.MinY = y;
                if (y > c.MaxY) c.MaxY = y;
                if (dist < c.MinDist) c.MinDist = dist;
                c.Count++;
                clusters[match] = c;
            }
            else if (clusters.Count < 48)
            {
                clusters.Add(new BoneCluster { SumX = x, SumZ = z, MinY = y, MaxY = y, MinDist = dist, Count = 1 });
            }
        }

        foreach (var c in clusters)
        {
            // Real player skeletons have >= 3 animated bones; filters out single bullets/particles/props
            if (c.Count < 3) continue;

            double px = c.AvgX, pz = c.AvgZ;
            double spanY = c.MaxY - c.MinY;
            double feetY = spanY >= 0.70 ? c.MinY : Math.Max(c.MaxY - _cfg.HeadHeight, c.MinY - 0.85);
            double headY = spanY >= 0.70 ? c.MaxY + 0.16 : feetY + _cfg.HeadHeight;
            double aimY = _cfg.AimBone == "chest"
                ? (feetY + (headY - feetY) * 0.66)
                : (headY - 0.14);

            if (!Project(frame, px, feetY, pz, out float fx, out float fy)) continue;
            if (!Project(frame, px, headY, pz, out float hx, out float hy)) continue;
            if (!Project(frame, px, aimY, pz, out float ax, out float ay)) { ax = hx; ay = hy; }

            float top = MathF.Min(hy, fy);
            float bottom = MathF.Max(hy, fy);
            float h = MathF.Max(10f, bottom - top);
            if (h > frame.ViewportHeight * 0.92f) continue;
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
                Distance = (float)c.MinDist,
                Name = "",
                AimX = ax,
                AimY = ay
            });
        }

        frame.Status = $"ok v8scan pid={pid} players={frame.Boxes.Count} bones={actors.Count} cam=({camX:F1},{camY:F1},{camZ:F1})";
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
                    if (!TryFindExactCamera(aspect, chunkBuf, out var foundMem, out int foundPid, out ulong pAddr, out ulong vAddr, out ulong wAddr))
                    {
                        SetStatus($"v8scan: scanning {_cfg.ProcessName} for live FPS camera (enter a match)...");
                        SleepCancelable(1400);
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
                        _worldAddr = wAddr;
                        _actorSet.Clear();
                        _actorList = new List<ulong>();
                        _scanStatus = $"v8scan: camera locked pid={foundPid}, scanning skeletons...";
                    }
                    _log($"v8scan: exact FPS camera locked pid={foundPid} proj=0x{pAddr:X} view=0x{vAddr:X} world=0x{wAddr:X}");
                    mem = foundMem;
                }

                // Scan for moving skeleton bones across full V8 cage and merge into persistent set
                var freshMoving = ScanMovingBones(mem, cageBase, chunkBuf);
                lock (_lock)
                {
                    if (_projAddr != 0 && _viewAddr != 0)
                    {
                        // Prune GC'd / invalid addresses from existing set
                        double[] chk = new double[16];
                        _actorSet.RemoveWhere(a => !ReadMat4Local(mem, a, chk) || !LooksLikeActorMatrix(chk));
                        foreach (ulong a in freshMoving)
                        {
                            if (_actorSet.Count >= 900) break;
                            _actorSet.Add(a);
                        }
                        _actorList = _actorSet.ToList();
                    }
                }
                SleepCancelable(1400);
            }
            catch (Exception e)
            {
                SetStatus("v8scan error: " + e.Message);
                SleepCancelable(1400);
            }
        }
    }

    /// <summary>
    /// Finds the EXACT Three.js PerspectiveCamera instance using its fixed 136-byte
    /// constructor sequence: [matrix, matrixWorld, matrixWorldInverse, projectionMatrix].
    /// Excludes shadow/cubemap cameras (aspect == 1) and viewmodel cameras (camWorld == 0).
    /// </summary>
    bool TryFindExactCamera(double aspect, byte[] chunkBuf, out Win32MemorySource bestMem, out int bestPid, out ulong projAddr, out ulong viewAddr, out ulong worldAddr)
    {
        bestMem = null; bestPid = 0; projAddr = 0; viewAddr = 0; worldAddr = 0;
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

        double[] mMat = new double[16], mWorld = new double[16], mInv = new double[16];
        byte[] camBlock = new byte[MatrixStep * 3 + 128];

        foreach (int pid in candidates)
        {
            if (_disposed) return false;
            if (!Win32MemorySource.TryOpen(pid, out var src, out _)) continue;
            var regions = src.EnumeratePrivateRwRegions(256UL * 1024 * 1024);

            foreach (var (rBase, rSize) in regions)
            {
                if (_disposed) { src.Dispose(); return false; }
                for (ulong off = 0; off < rSize; off += (ulong)chunkBuf.Length)
                {
                    int len = (int)Math.Min((ulong)chunkBuf.Length, rSize - off);
                    if (len < 128 || !src.TryReadBytes(rBase + off, chunkBuf, len)) continue;
                    for (int b = 0; b <= len - 128; b += 4)
                    {
                        if (BitConverter.ToDouble(chunkBuf, b + 88) != -1.0 || BitConverter.ToDouble(chunkBuf, b + 120) != 0.0) continue;
                        if (!LooksLikeProjectionBytes(chunkBuf, b, aspect)) continue;

                        ulong pAddr = rBase + off + (ulong)b;
                        if (pAddr < (ulong)(MatrixStep * 3)) continue;
                        ulong start = pAddr - (ulong)(MatrixStep * 3);
                        if (!src.TryReadBytes(start, camBlock, camBlock.Length)) continue;

                        Buffer.BlockCopy(camBlock, 0, mMat, 0, 128);
                        Buffer.BlockCopy(camBlock, MatrixStep, mWorld, 0, 128);
                        Buffer.BlockCopy(camBlock, MatrixStep * 2, mInv, 0, 128);

                        if (!LooksLikeRigidTransform(mWorld) || !LooksLikeRigidTransform(mInv)) continue;
                        if (!AreInverses(mWorld, mInv)) continue;
                        if (!Eq16(mMat, mWorld, 1e-3)) continue;

                        // FPS camera must be non-origin (excludes viewmodel camera at 0,0,0) and zero roll
                        double worldMag = Math.Abs(mWorld[12]) + Math.Abs(mWorld[13]) + Math.Abs(mWorld[14]);
                        if (worldMag < 0.05) continue;
                        if (Math.Abs(mWorld[1]) > 0.02 || Math.Abs(mInv[4]) > 0.02) continue;

                        bestMem = src;
                        bestPid = pid;
                        projAddr = pAddr;
                        viewAddr = pAddr - (ulong)MatrixStep;
                        worldAddr = pAddr - (ulong)(MatrixStep * 2);
                        return true;
                    }
                }
            }
            src.Dispose();
        }
        return false;
    }

    List<ulong> ScanMovingBones(Win32MemorySource mem, ulong cageBase, byte[] chunkBuf)
    {
        var snap1 = new List<(ulong Addr, double X, double Y, double Z)>(8192);
        var regions = mem.EnumeratePrivateRwRegions(256UL * 1024 * 1024);
        double[] m = new double[16];

        foreach (var (rBase, rSize) in regions)
        {
            if (_disposed) break;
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
                    double x = BitConverter.ToDouble(chunkBuf, b + 96);
                    double y = BitConverter.ToDouble(chunkBuf, b + 104);
                    double z = BitConverter.ToDouble(chunkBuf, b + 112);
                    if (!double.IsFinite(x) || !double.IsFinite(y) || !double.IsFinite(z)) continue;
                    if ((x == 0 && z == 0) || Math.Abs(x) > 400 || Math.Abs(y) > 120 || Math.Abs(z) > 400) continue;
                    Buffer.BlockCopy(chunkBuf, b, m, 0, 128);
                    if (!LooksLikeActorMatrix(m)) continue;
                    ulong addr = rBase + off + (ulong)b;
                    if (addr == _viewAddr || addr == _projAddr || addr == _worldAddr || addr == _projAddr - (ulong)(MatrixStep * 3)) continue;
                    snap1.Add((addr, x, y, z));
                    if (snap1.Count >= 45000) break;
                }
                if (snap1.Count >= 45000) break;
            }
            if (snap1.Count >= 45000) break;
        }

        SleepCancelable(360);
        if (_disposed) return new List<ulong>();

        var moving = new List<ulong>();
        double[] m2 = new double[16];
        foreach (var item in snap1)
        {
            if (!ReadMat4Local(mem, item.Addr, m2) || !LooksLikeActorMatrix(m2)) continue;
            double dx = m2[12] - item.X, dy = m2[13] - item.Y, dz = m2[14] - item.Z;
            double d2 = dx * dx + dy * dy + dz * dz;
            // >= 8mm catches even standing players' idle breathing/weapon sway; < 25m filters teleports/GC reuse
            if (d2 > 0.000064 && d2 < 625.0)
            {
                moving.Add(item.Addr);
                if (moving.Count >= 600) break;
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

    static bool ReadMat4Local(Win32MemorySource mem, ulong addr, double[] dst)
    {
        byte[] tmp = new byte[128];
        if (!mem.TryReadBytes(addr, tmp, 128)) return false;
        Buffer.BlockCopy(tmp, 0, dst, 0, 128);
        return true;
    }

    static bool Eq16(double[] a, double[] b, double eps)
    {
        for (int i = 0; i < 16; i++) if (Math.Abs(a[i] - b[i]) > eps) return false;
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
        if ((x == 0 && z == 0) || Math.Abs(x) > 400 || Math.Abs(y) > 120 || Math.Abs(z) > 400) return false;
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
