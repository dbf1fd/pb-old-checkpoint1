namespace PBStealth;

/// <summary>
/// Browser-profile cleanup. Three independent levels:
///   ClearCache   -> disk cache only, keeps login/cookies
///   ClearPrint   -> fake device/MAC fingerprint stored in local/session storage
///   ResetProfile -> whole user-data-dir, fresh identity
/// Close the browser first; open file handles make deletes fail.
/// </summary>
public static class Cleaner
{
    static readonly string[] CacheDirs =
    {
        "Cache", "Code Cache", "GPUCache", "DawnCache", "DawnGraphiteCache",
        "DawnWebGPUCache", "GrShaderCache", "ShaderCache", "GraphiteDawnCache",
        "Service Worker", "CacheStorage", "Media Cache", "ScriptCache", "blob_storage",
    };

    static readonly string[] PrintDirs =
    {
        "Local Storage", "Session Storage", "IndexedDB", "WebStorage", "shared_proto_db",
    };

    static IEnumerable<string> Roots()
    {
        string p = Program.ProfileDir;
        if (string.IsNullOrEmpty(p) || !Directory.Exists(p)) yield break;
        yield return p;
        string def = Path.Combine(p, "Default");
        if (Directory.Exists(def)) yield return def;
    }

    public static string ClearCache() => Purge(CacheDirs, "cache");

    public static string ClearFingerprint() => Purge(PrintDirs, "device fingerprint");

    /// <summary>One-click: cache + fingerprint + whole profile reset.</summary>
    public static string CleanAll()
    {
        var parts = new[] { ClearCache(), ClearFingerprint(), ResetProfile() };
        return string.Join(" | ", parts);
    }

    /// <summary>Delete everything. Falls back to renaming when a handle is still open.</summary>
    public static string ResetProfile()
    {
        string p = Program.ProfileDir;
        if (string.IsNullOrEmpty(p)) return "profile: no profile path";
        if (!Directory.Exists(p))
        {
            try { Directory.CreateDirectory(p); } catch { }
            return "profile: nothing to delete";
        }

        long freed = SizeOf(p);
        ClearAttributes(p);
        if (TryDelete(p))
        {
            try { Directory.CreateDirectory(p); } catch { }
            return $"profile reset: {Human(freed)} freed";
        }

        string old = p + ".old-" + DateTime.Now.ToString("yyyyMMdd-HHmmss");
        ClearAttributes(p);
        try
        {
            Directory.Move(p, old);
            Directory.CreateDirectory(p);
            return $"profile busy, moved to {Path.GetFileName(old)} ({Human(freed)})";
        }
        catch (Exception e)
        {
            return "profile reset failed (close browser first): " + e.Message;
        }
    }

    static string Purge(string[] names, string label)
    {
        var (files, bytes) = (0, 0L);
        var errs = new List<string>();
        foreach (var root in Roots())
        {
            foreach (var name in names)
            {
                string dir = Path.Combine(root, name);
                if (!Directory.Exists(dir)) continue;
                bytes += SizeOf(dir);
                if (TryDelete(dir)) files++;
                else if (TryNukeFiles(dir)) files++;
                else errs.Add(Path.GetFileName(dir));
            }
        }
        if (files == 0 && errs.Count == 0) return label + ": nothing to clear";
        string msg = $"{label}: {files} dir(s), {Human(bytes)} freed";
        if (errs.Count > 0) msg += " — locked: " + string.Join(",", errs);
        return msg;
    }

    static bool TryDelete(string dir)
    {
        for (int i = 0; i < 8; i++)
        {
            try { Directory.Delete(dir, true); return true; }
            catch (DirectoryNotFoundException) { return true; }
            catch (IOException) { Thread.Sleep(250); }
            catch (UnauthorizedAccessException) { ClearAttributes(dir); Thread.Sleep(250); }
        }
        return false;
    }

    static void ClearAttributes(string dir)
    {
        try
        {
            foreach (var d in Directory.EnumerateDirectories(dir, "*", SearchOption.AllDirectories))
                try { File.SetAttributes(d, FileAttributes.Directory); } catch { }
            foreach (var f in Directory.EnumerateFiles(dir, "*", SearchOption.AllDirectories))
                try { File.SetAttributes(f, FileAttributes.Normal); } catch { }
        }
        catch { }
    }

    static bool TryNukeFiles(string dir)
    {
        bool ok = true;
        foreach (var f in Directory.EnumerateFiles(dir, "*", SearchOption.AllDirectories))
        {
            try { File.SetAttributes(f, FileAttributes.Normal); File.Delete(f); }
            catch { ok = false; }
        }
        return ok;
    }

    static long SizeOf(string dir)
    {
        long total = 0;
        try
        {
            foreach (var f in Directory.EnumerateFiles(dir, "*", SearchOption.AllDirectories))
                try { total += new FileInfo(f).Length; } catch { }
        }
        catch { }
        return total;
    }

    static string Human(long b) => b switch
    {
        >= 1L << 30 => (b / (double)(1L << 30)).ToString("0.##") + " GB",
        >= 1L << 20 => (b / (double)(1L << 20)).ToString("0.#") + " MB",
        >= 1L << 10 => (b / (double)(1L << 10)).ToString("0.#") + " KB",
        _ => b + " B",
    };

    /// <summary>Run on a UI-free console path and print the result.</summary>
    public static string Report(string action)
    {
        string msg = action switch
        {
            "cache" => ClearCache(),
            "print" => ClearFingerprint(),
            "profile" => ResetProfile(),
            "all" => CleanAll(),
            _ => "unknown action: " + action,
        };
        Program.Log("clean " + msg);
        return msg;
    }
}
