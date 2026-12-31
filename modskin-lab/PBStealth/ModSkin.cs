using System.Net.Http;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// Experimental modskin lab feature (isolated copy). Fulfils matching asset
/// requests (models, textures, icons, sounds/animations, any /assets/ file)
/// with local bytes from a mods folder. URL is kept identical and no page JS is
/// touched; game code/data (bundle scripts, stats) is never intercepted.
/// Config: modskin.json (found beside the exe, in a parent folder, or via
/// MODSKIN_CONFIG).
///   map entries:
///     "&lt;weapon-slug&gt;": "file.glb"                  -> weapons/models/&lt;slug&gt;.glb only (model swap)
///     "assets/.../x.png": "file.png"                  -> exact asset path (relative after domain)
///     "assets/.../tex/&lt;slug&gt;/*_diff.png": "d.png"   -> * wildcard over the relative path
///     "assets/.../tex/&lt;slug&gt;/": "texdir"             -> directory overlay (serves dir/&lt;relative remainder&gt;)
/// </summary>
public static class ModSkin
{
    public static bool Enabled { get; private set; }
    public static string ConfigPath { get; private set; } = "";
    public static string Folder { get; private set; } = "";
    public static int RuleCount => _rules.Count;

    /// <summary>Fetch patterns armed alongside the guard patterns (Request stage).
    /// All /assets/ files (models, textures, icons, audio, animations, maps);
    /// the handler ignores anything it does not have a rule for, and script-like
    /// extensions are blocked so game code/data is never served from mods.</summary>
    public static readonly string[] Patterns =
    {
        "*assets/*",
    };

    /// <summary>Legacy weapon-model keys are slugs only (no paths, no prefixes).</summary>
    static readonly Regex SlugRx = new("^[A-Za-z0-9_-]{2,64}$");
    static readonly Regex ScriptExtRx = new(@"\.(?:js|mjs|cjs|html?|wasm|map|d\.ts)$", RegexOptions.IgnoreCase | RegexOptions.Compiled);

    sealed class Rule
    {
        public string Kind;      // slug | pattern | dir
        public string Key;       // slug, relative asset pattern, or "assets/.../"
        public string File;      // full path (slug/pattern, local file)
        public string Dir;       // full directory (dir)
        public Regex Rx;         // compiled pattern (pattern)
        public string ContentType;
        public bool Server;      // true: fetch from the game server (same origin) instead of a local file
        public string ServerRel; // "assets/..." path on the server
    }

    sealed class Companion
    {
        public string TargetSlug;
        public string SourceSlug;
        public string TargetId;
        public string SourceId;
    }

    static readonly List<Rule> _rules = new();
    static readonly List<Companion> _companions = new();
    static readonly Dictionary<string, string> _slugItemId = new(StringComparer.OrdinalIgnoreCase);
    static readonly Dictionary<string, string> _sources = new(StringComparer.OrdinalIgnoreCase);
    static readonly HashSet<string> _seenAssetLogged = new(StringComparer.OrdinalIgnoreCase);
    static readonly Dictionary<string, (DateTime mtime, byte[] bytes)> _cache = new();
    static readonly Dictionary<string, byte[]> _serverCache = new(StringComparer.OrdinalIgnoreCase);
    static readonly HttpClient _http = new() { Timeout = TimeSpan.FromSeconds(25) };
    static Action<string> _log;
    static bool _loaded;

    /// <summary>Values like "server:assets/..." or "@assets/..." mean "serve that asset from the game server".</summary>
    static bool TryServerRef(string val, out string rel)
    {
        rel = "";
        string v = (val ?? "").Trim();
        if (v.StartsWith("@", StringComparison.Ordinal)) v = v[1..];
        else if (v.StartsWith("server:", StringComparison.OrdinalIgnoreCase)) v = v["server:".Length..];
        else return false;
        v = v.Replace('\\', '/').TrimStart('/');
        if (!v.StartsWith("assets/", StringComparison.OrdinalIgnoreCase)) return false;
        if (ScriptExtRx.IsMatch(v)) return false;
        rel = v;
        return true;
    }

    public static void Init(Action<string> log)
    {
        _log = log;
        Load();
    }

    public static void Load()
    {
        _rules.Clear();
        _loaded = true;
        string path = FindConfig();
        ConfigPath = path ?? "";
        if (path == null)
        {
            _log?.Invoke("modskin: no modskin.json found (idle)");
            return;
        }
        try
        {
            using var doc = JsonDocument.Parse(File.ReadAllText(path));
            var root = doc.RootElement;
            if (root.TryGetProperty("enabled", out var en) &&
                (en.ValueKind == JsonValueKind.True || en.ValueKind == JsonValueKind.False))
                Enabled = en.GetBoolean();
            string folder = root.TryGetProperty("folder", out var fo) && fo.ValueKind == JsonValueKind.String
                ? fo.GetString() : "mods";
            Folder = Path.IsPathRooted(folder)
                ? folder
                : Path.GetFullPath(Path.Combine(Path.GetDirectoryName(path) ?? ".", folder));
            _sources.Clear();
            if (root.TryGetProperty("sources", out var srcs) && srcs.ValueKind == JsonValueKind.Object)
            {
                foreach (var kv in srcs.EnumerateObject())
                    if (kv.Value.ValueKind == JsonValueKind.String)
                        _sources[kv.Name] = kv.Value.GetString() ?? "";
            }
            if (root.TryGetProperty("map", out var map) && map.ValueKind == JsonValueKind.Object)
            {
                foreach (var kv in map.EnumerateObject())
                {
                    if (kv.Value.ValueKind != JsonValueKind.String) continue;
                    AddRuleFromConfig(kv.Name, kv.Value.GetString() ?? "");
                }
            }
            _log?.Invoke($"modskin: {(Enabled ? "enabled" : "disabled")} config={ConfigPath} folder={Folder} rules={_rules.Count} " +
                         $"(slug={_rules.Count(r => r.Kind == "slug")}, pattern={_rules.Count(r => r.Kind == "pattern")}, dir={_rules.Count(r => r.Kind == "dir")})");
            BuildCompanions();
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: config error: " + e.Message);
        }
    }

    /// <summary>
    /// For server-sourced weapon model mappings (slug -> server:assets/weapons/models/&lt;source&gt;.glb),
    /// automatically also point that weapon's animation set (anim/index.json models) and its
    /// fire/swap sounds (sfx/pb2017.json weapons) at the same source weapon from the server —
    /// so the swapped model moves and sounds like the weapon it was rigged from.
    /// </summary>
    static void BuildCompanions()
    {
        _companions.Clear();
        try
        {
            string cat = Path.Combine(LabRoot, "weapons-catalog.json");
            if (_slugItemId.Count == 0 && File.Exists(cat))
            {
                using var doc = JsonDocument.Parse(File.ReadAllText(cat));
                if (doc.RootElement.TryGetProperty("items", out var items) && items.ValueKind == JsonValueKind.Array)
                {
                    foreach (var it in items.EnumerateArray())
                    {
                        if (it.TryGetProperty("slug", out var s) && it.TryGetProperty("itemId", out var idv) &&
                            s.ValueKind == JsonValueKind.String && idv.ValueKind == JsonValueKind.Number)
                            _slugItemId[s.GetString() ?? ""] = idv.GetInt32().ToString();
                    }
                }
            }
            foreach (var r in _rules)
            {
                if (r.Kind != "slug") continue;
                string srcSlug = null;
                if (r.Server && !string.IsNullOrEmpty(r.ServerRel))
                {
                    const string prefix = "assets/weapons/models/";
                    if (!r.ServerRel.StartsWith(prefix, StringComparison.OrdinalIgnoreCase) ||
                        !r.ServerRel.EndsWith(".glb", StringComparison.OrdinalIgnoreCase)) continue;
                    srcSlug = Path.GetFileNameWithoutExtension(r.ServerRel);
                }
                else if (_sources.TryGetValue(r.Key, out var mappedSrc) && !string.IsNullOrEmpty(mappedSrc))
                {
                    srcSlug = mappedSrc;
                }
                if (string.IsNullOrEmpty(srcSlug) || string.Equals(srcSlug, r.Key, StringComparison.OrdinalIgnoreCase)) continue;
                var c = new Companion { TargetSlug = r.Key, SourceSlug = srcSlug };
                _slugItemId.TryGetValue(r.Key, out c.TargetId);
                _slugItemId.TryGetValue(srcSlug, out c.SourceId);
                _companions.Add(c);
            }
            if (_companions.Count > 0)
                _log?.Invoke("modskin: companions (server anim/sfx follow model): " +
                    string.Join(", ", _companions.ConvertAll(c => $"{c.TargetSlug}->{c.SourceSlug}" + (!string.IsNullOrEmpty(c.TargetId) && !string.IsNullOrEmpty(c.SourceId) ? $" ({c.TargetId}->{c.SourceId})" : ""))));
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: companions error: " + e.Message);
        }
    }

    static void AddRuleFromConfig(string rawKey, string value)
    {
        string key = (rawKey ?? "").Trim();
        string val = (value ?? "").Trim();
        if (key.Length == 0 || val.Length == 0) return;

        // 1) legacy slug -> weapon model .glb only (local file or server asset)
        if (SlugRx.IsMatch(key) && (val.EndsWith(".glb", StringComparison.OrdinalIgnoreCase) || TryServerRef(val, out _)))
        {
            if (TryServerRef(val, out string srel))
            {
                if (!srel.EndsWith(".glb", StringComparison.OrdinalIgnoreCase)) { _log?.Invoke($"modskin: slug '{key}' needs a .glb server asset (got {srel})"); return; }
                _rules.Add(new Rule { Kind = "slug", Key = key, Server = true, ServerRel = srel, ContentType = GuessContentType(srel) });
                return;
            }
            string full = ResolveFile(val);
            if (full == null) { _log?.Invoke($"modskin: missing file {val} for '{key}'"); return; }
            _rules.Add(new Rule { Kind = "slug", Key = key, File = full, ContentType = GuessContentType(full) });
            return;
        }

        // 2) asset-relative key: normalize to start with assets/
        string rel = key.Replace('\\', '/').TrimStart('/');
        if (!rel.StartsWith("assets/", StringComparison.OrdinalIgnoreCase))
        {
            if (rel.StartsWith("weapons/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("avatar/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("ui/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("maps/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("pc3123/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("audio/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("sounds/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("sfx/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("fx/", StringComparison.OrdinalIgnoreCase) ||
                rel.StartsWith("animations/", StringComparison.OrdinalIgnoreCase))
                rel = "assets/" + rel;
            else
            {
                _log?.Invoke($"modskin: ignoring key '{key}' (slug or assets/... path only)");
                return;
            }
        }

        // 3) directory overlay: key ends with '/' and value is a folder
        if (rel.EndsWith("/"))
        {
            string dir = Path.IsPathRooted(val) ? val : Path.GetFullPath(Path.Combine(Folder, val));
            if (!Directory.Exists(dir))
            {
                _log?.Invoke($"modskin: ignoring dir rule '{key}' (missing folder {dir})");
                return;
            }
            _rules.Add(new Rule { Kind = "dir", Key = rel, Dir = dir, ContentType = "application/octet-stream" });
            return;
        }

        // 4) pattern / exact asset path (single file target: local file or server asset)
        bool serverSrc = TryServerRef(val, out string serverRel);
        string target = serverSrc ? null : ResolveFile(val);
        if (!serverSrc && target == null)
        {
            _log?.Invoke($"modskin: missing file {val} for '{key}'");
            return;
        }
        if (ScriptExtRx.IsMatch(rel) || (!serverSrc && ScriptExtRx.IsMatch(target)))
        {
            _log?.Invoke($"modskin: ignoring rule '{key}' (script-like files are never served)");
            return;
        }
        if (serverSrc && rel.EndsWith("*"))
        {
            _log?.Invoke($"modskin: ignoring wildcard rule '{key}' with a server asset source (map one exact path)");
            return;
        }
        bool wildcard = rel.Contains('*') || rel.Contains('?');
        Regex rx = null;
        if (wildcard)
        {
            string pat = "^" + Regex.Escape(rel).Replace("\\*", ".*").Replace("\\?", ".") + "$";
            rx = new Regex(pat, RegexOptions.IgnoreCase | RegexOptions.Compiled);
        }
        _rules.Add(new Rule
        {
            Kind = "pattern",
            Key = rel,
            File = serverSrc ? null : target,
            Server = serverSrc,
            ServerRel = serverSrc ? serverRel : null,
            Rx = rx ?? new Regex("^" + Regex.Escape(rel) + "$", RegexOptions.IgnoreCase | RegexOptions.Compiled),
            ContentType = GuessContentType(serverSrc ? serverRel : target),
        });
    }

    static string ResolveFile(string val)
    {
        string full = Path.IsPathRooted(val) ? val : Path.GetFullPath(Path.Combine(Folder, val));
        return File.Exists(full) ? full : null;
    }

    static string FindConfig()
    {
        var env = Environment.GetEnvironmentVariable("MODSKIN_CONFIG");
        if (!string.IsNullOrEmpty(env) && File.Exists(env)) return env;
        var dir = AppContext.BaseDirectory;
        for (int i = 0; i < 10 && !string.IsNullOrEmpty(dir); i++)
        {
            var p = Path.Combine(dir, "modskin.json");
            if (File.Exists(p)) return p;
            dir = Directory.GetParent(dir)?.FullName;
        }
        return null;
    }

    public static void SetEnabled(bool on)
    {
        if (!_loaded) Load();
        Enabled = on;
        Save();
        _log?.Invoke("modskin: " + (on ? "enabled" : "disabled"));
    }

    public static void Save()
    {
        if (string.IsNullOrEmpty(ConfigPath)) return;
        try
        {
            var map = new Dictionary<string, string>();
            foreach (var r in _rules)
            {
                if (r.Kind == "dir")
                {
                    map[r.Key] = !string.IsNullOrEmpty(Folder) && r.Dir.StartsWith(Folder, StringComparison.OrdinalIgnoreCase)
                        ? Path.GetRelativePath(Folder, r.Dir).Replace('\\', '/')
                        : r.Dir;
                }
                else if (r.Server)
                {
                    map[r.Key] = "server:" + r.ServerRel;
                }
                else
                {
                    map[r.Key] = !string.IsNullOrEmpty(Folder) && r.File.StartsWith(Folder, StringComparison.OrdinalIgnoreCase)
                        ? Path.GetRelativePath(Folder, r.File).Replace('\\', '/')
                        : r.File;
                }
            }
            var d = new Dictionary<string, object>
            {
                ["enabled"] = Enabled,
                ["folder"] = Folder,
                ["map"] = map,
            };
            if (_sources.Count > 0)
            {
                var srcOut = new Dictionary<string, string>();
                foreach (var r in _rules)
                    if (r.Kind == "slug" && _sources.TryGetValue(r.Key, out var s) && !string.IsNullOrEmpty(s))
                        srcOut[r.Key] = s;
                if (srcOut.Count > 0) d["sources"] = srcOut;
            }
            File.WriteAllText(ConfigPath, JsonSerializer.Serialize(d, new JsonSerializerOptions { WriteIndented = true }));
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: save error: " + e.Message);
        }
    }

    static string GuessContentType(string file)
    {
        switch (Path.GetExtension(file).ToLowerInvariant())
        {
            case ".glb": return "model/gltf-binary";
            case ".gltf": return "model/gltf+json";
            case ".png": return "image/png";
            case ".jpg":
            case ".jpeg": return "image/jpeg";
            case ".webp": return "image/webp";
            case ".ktx2": return "image/ktx2";
            case ".dds": return "image/vnd-ms.dds";
            case ".basis": return "application/octet-stream";
            case ".mp3": return "audio/mpeg";
            case ".ogg": return "audio/ogg";
            case ".wav": return "audio/wav";
            case ".m4a": return "audio/mp4";
            case ".aac": return "audio/aac";
            case ".flac": return "audio/flac";
            case ".mp4": return "video/mp4";
            case ".webm": return "video/webm";
            case ".json": return "application/json";
            case ".bin": return "application/octet-stream";
            default: return "application/octet-stream";
        }
    }

    /// <summary>
    /// Called by GuardPatcher for every Fetch.requestPaused. Returns true when
    /// this request was fulfilled from a mod (or deliberately handled here).
    /// </summary>
    public static async Task<bool> TryHandleAsync(CdpClient cdp, JsonElement p)
    {
        if (!_loaded) Load();
        string reqId = p.TryGetProperty("requestId", out var rid) ? rid.GetString() : null;
        if (reqId == null) return false;
        string url = "";
        try { url = p.GetProperty("request").GetProperty("url").GetString() ?? ""; } catch { }
        if (url.Length == 0) return false;

        string pathOnly = url;
        int q = pathOnly.IndexOf('?');
        if (q >= 0) pathOnly = pathOnly[..q];
        try { pathOnly = Uri.UnescapeDataString(pathOnly); } catch { }
        pathOnly = pathOnly.Replace('\\', '/');
        int a = pathOnly.IndexOf("/assets/", StringComparison.OrdinalIgnoreCase);
        if (a < 0) return false;
        string rel = "assets/" + pathOnly[(a + "/assets/".Length)..];
        if (ScriptExtRx.IsMatch(rel)) return false;

        bool isWeaponGlb = rel.StartsWith("assets/weapons/models/", StringComparison.OrdinalIgnoreCase) &&
                           rel.EndsWith(".glb", StringComparison.OrdinalIgnoreCase) &&
                           rel.IndexOf('/', "assets/weapons/models/".Length) < 0;
        string slug = isWeaponGlb ? Path.GetFileNameWithoutExtension(rel) : "";
        if (isWeaponGlb) _log?.Invoke($"modskin: seen request {Path.GetFileName(rel)} (slug {slug})");
        else if (rel.Contains("/anim", StringComparison.OrdinalIgnoreCase) ||
                 rel.Contains("/sfx", StringComparison.OrdinalIgnoreCase) ||
                 rel.EndsWith(".wav", StringComparison.OrdinalIgnoreCase) ||
                 rel.EndsWith(".mp3", StringComparison.OrdinalIgnoreCase) ||
                 rel.EndsWith(".ogg", StringComparison.OrdinalIgnoreCase))
        {
            // discovery aid for animation/sound rules (logged once per unique path per session)
            if (_seenAssetLogged.Add(rel)) _log?.Invoke($"modskin: seen asset {rel}");
        }

        // Server companions: when a weapon model is served from another weapon's server asset,
        // also patch the server's anim index + sound table so animations/sounds come from that source.
        if (Enabled && _companions.Count > 0)
        {
            if (string.Equals(rel, "assets/weapons/anim/index.json", StringComparison.OrdinalIgnoreCase))
            {
                if (await TryPatchAnimIndexAsync(cdp, reqId, url).ConfigureAwait(false)) return true;
            }
            else if (string.Equals(rel, "assets/weapons/sfx/pb2017.json", StringComparison.OrdinalIgnoreCase))
            {
                if (await TryPatchSfxTableAsync(cdp, reqId, url).ConfigureAwait(false)) return true;
            }
        }

        if (!Enabled || _rules.Count == 0)
        {
            if (isWeaponGlb) _log?.Invoke($"modskin: no swap for {slug} (enabled={Enabled}, rules={_rules.Count})");
            return false;
        }

        Rule hit = null;
        string targetPath = null;
        Rule serverHit = null;
        foreach (var r in _rules)
        {
            if (r.Kind == "slug")
            {
                if (isWeaponGlb && string.Equals(r.Key, slug, StringComparison.OrdinalIgnoreCase))
                {
                    hit = r; targetPath = r.File; break;
                }
            }
            else if (r.Kind == "pattern")
            {
                if (r.Rx != null && r.Rx.IsMatch(rel))
                {
                    hit = r; targetPath = r.File; break;
                }
            }
            else if (r.Kind == "dir")
            {
                if (rel.StartsWith(r.Key, StringComparison.OrdinalIgnoreCase))
                {
                    string rest = rel[r.Key.Length..];
                    if (rest.Length == 0 || rest.Contains("..")) continue;
                    string candidate = Path.Combine(r.Dir, rest.Replace('/', Path.DirectorySeparatorChar));
                    if (File.Exists(candidate))
                    {
                        hit = r; targetPath = candidate; break;
                    }
                }
            }
        }
        if (hit == null)
        {
            if (isWeaponGlb) _log?.Invoke($"modskin: no rule for slug '{slug}'");
            return false;
        }
        if (hit.Server) serverHit = hit;

        try
        {
            byte[] bytes = serverHit != null
                ? await FetchServerAssetAsync(url, serverHit.ServerRel).ConfigureAwait(false)
                : ReadCached(targetPath);
            if (bytes == null || bytes.Length == 0)
            {
                _log?.Invoke($"modskin: server asset fetch failed for {serverHit?.ServerRel} — falling back to original request");
                return false;
            }
            string ct = GrabContentType(hit, targetPath);
            var headers = new object[]
            {
                new { name = "Content-Type", value = ct },
                new { name = "Access-Control-Allow-Origin", value = "*" },
                new { name = "Cache-Control", value = "no-store" },
            };
            await cdp.CommandAsync("Fetch.fulfillRequest", new
            {
                requestId = reqId,
                responseCode = 200,
                responseHeaders = headers,
                body = Convert.ToBase64String(bytes),
            }, 8000).ConfigureAwait(false);
            string src = serverHit != null ? ("server:" + serverHit.ServerRel) : Path.GetFileName(targetPath);
            _log?.Invoke($"modskin: {rel} -> {src} ({bytes.Length} B) [{hit.Key}] (asset only)");
            return true;
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: fulfill error: " + e.Message);
            return false;
        }
    }

    /// <summary>Patch anim/index.json: models[targetSlug] = models[sourceSlug] so the held weapon plays the source weapon's server animation set.</summary>
    static async Task<bool> TryPatchAnimIndexAsync(CdpClient cdp, string reqId, string requestUrl)
    {
        try
        {
            byte[] bytes = await FetchServerAssetAsync(requestUrl, "assets/weapons/anim/index.json").ConfigureAwait(false);
            if (bytes == null || bytes.Length == 0) return false;
            if (JsonNode.Parse(bytes) is not JsonObject root) return false;
            if (root["models"] is not JsonObject models) return false;
            bool changed = false;
            var notes = new List<string>();
            foreach (var c in _companions)
            {
                if (!models.TryGetPropertyValue(c.SourceSlug, out var src) || src == null) continue;
                models[c.TargetSlug] = JsonNode.Parse(src.ToJsonString());
                changed = true;
                notes.Add($"{c.TargetSlug}->{c.SourceSlug}");
            }
            if (!changed) return false;
            byte[] outBytes = Encoding.UTF8.GetBytes(root.ToJsonString());
            await FulfillBytesAsync(cdp, reqId, outBytes, "application/json").ConfigureAwait(false);
            _log?.Invoke($"modskin: patched anim index (server anims): {string.Join(", ", notes)}");
            return true;
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: anim index patch error: " + e.Message);
            return false;
        }
    }

    /// <summary>Patch sfx/pb2017.json: weapons[targetItemId] = weapons[sourceItemId] so fire/swap sounds use the source weapon's server sounds.</summary>
    static async Task<bool> TryPatchSfxTableAsync(CdpClient cdp, string reqId, string requestUrl)
    {
        try
        {
            byte[] bytes = await FetchServerAssetAsync(requestUrl, "assets/weapons/sfx/pb2017.json").ConfigureAwait(false);
            if (bytes == null || bytes.Length == 0) return false;
            if (JsonNode.Parse(bytes) is not JsonObject root) return false;
            if (root["weapons"] is not JsonObject weapons) return false;
            bool changed = false;
            var notes = new List<string>();
            foreach (var c in _companions)
            {
                if (string.IsNullOrEmpty(c.TargetId) || string.IsNullOrEmpty(c.SourceId)) continue;
                if (!weapons.TryGetPropertyValue(c.SourceId, out var src) || src == null) continue;
                weapons[c.TargetId] = JsonNode.Parse(src.ToJsonString());
                changed = true;
                notes.Add($"{c.TargetId}->{c.SourceId}");
            }
            if (!changed) return false;
            byte[] outBytes = Encoding.UTF8.GetBytes(root.ToJsonString());
            await FulfillBytesAsync(cdp, reqId, outBytes, "application/json").ConfigureAwait(false);
            _log?.Invoke($"modskin: patched sfx pb2017 (server sounds): {string.Join(", ", notes)}");
            return true;
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: sfx table patch error: " + e.Message);
            return false;
        }
    }

    static async Task FulfillBytesAsync(CdpClient cdp, string reqId, byte[] bytes, string contentType)
    {
        var headers = new object[]
        {
            new { name = "Content-Type", value = contentType },
            new { name = "Access-Control-Allow-Origin", value = "*" },
            new { name = "Cache-Control", value = "no-store" },
        };
        await cdp.CommandAsync("Fetch.fulfillRequest", new
        {
            requestId = reqId,
            responseCode = 200,
            responseHeaders = headers,
            body = Convert.ToBase64String(bytes),
        }, 8000).ConfigureAwait(false);
    }

    /// <summary>Fetch an existing asset from the game server (same origin as the paused request), cached in memory.</summary>
    static async Task<byte[]> FetchServerAssetAsync(string requestUrl, string serverRel)
    {
        string origin;
        try
        {
            var u = new Uri(requestUrl);
            origin = u.GetLeftPart(UriPartial.Authority);
        }
        catch { return null; }
        string full = origin.TrimEnd('/') + "/" + serverRel.TrimStart('/');
        lock (_serverCache)
        {
            if (_serverCache.TryGetValue(full, out var cached)) return cached;
        }
        try
        {
            using var req = new HttpRequestMessage(HttpMethod.Get, full);
            req.Headers.TryAddWithoutValidation("Accept", "*/*");
            req.Headers.TryAddWithoutValidation("User-Agent", "Mozilla/5.0");
            using var res = await _http.SendAsync(req).ConfigureAwait(false);
            if (!res.IsSuccessStatusCode) return null;
            var b = await res.Content.ReadAsByteArrayAsync().ConfigureAwait(false);
            lock (_serverCache) { _serverCache[full] = b; }
            return b;
        }
        catch (Exception e)
        {
            _log?.Invoke("modskin: server fetch error: " + e.Message);
            return null;
        }
    }

    static string GrabContentType(Rule r, string targetPath)
    {
        if (r.Kind == "dir") return GuessContentType(targetPath);
        if (r.Server) return GuessContentType(r.ServerRel);
        return r.ContentType ?? GuessContentType(targetPath);
    }

    // ---------- picker helpers (ModSkinForm.cs) ----------

    /// <summary>Folder that holds modskin.json / weapons-catalog.json / mods / preview.</summary>
    public static string LabRoot
    {
        get
        {
            if (!string.IsNullOrEmpty(ConfigPath)) return Path.GetDirectoryName(ConfigPath) ?? "";
            var dir = AppContext.BaseDirectory;
            for (int i = 0; i < 10 && !string.IsNullOrEmpty(dir); i++)
            {
                if (File.Exists(Path.Combine(dir, "modskin.json"))) return dir;
                dir = Directory.GetParent(dir)?.FullName;
            }
            return AppContext.BaseDirectory;
        }
    }

    public static void Reload()
    {
        bool wasEnabled = Enabled;
        Load();
        if (!File.Exists(FindConfig() ?? "")) Enabled = wasEnabled;
    }

    public static List<string> ListModFiles()
    {
        var list = new List<string>();
        try
        {
            if (!string.IsNullOrEmpty(Folder) && Directory.Exists(Folder))
                foreach (var f in Directory.GetFiles(Folder, "*.glb"))
                {
                    string name = Path.GetFileName(f);
                    if (!name.StartsWith("ref_", StringComparison.OrdinalIgnoreCase)) list.Add(name);
                }
        }
        catch { }
        list.Sort(StringComparer.OrdinalIgnoreCase);
        return list;
    }

    public static List<KeyValuePair<string, string>> ListRules()
    {
        var list = new List<KeyValuePair<string, string>>();
        foreach (var r in _rules)
        {
            string shown;
            if (r.Kind == "dir")
                shown = !string.IsNullOrEmpty(Folder) && r.Dir.StartsWith(Folder, StringComparison.OrdinalIgnoreCase)
                    ? Path.GetRelativePath(Folder, r.Dir).Replace('\\', '/') : r.Dir;
            else if (r.Server)
                shown = "server:" + r.ServerRel;
            else
                shown = !string.IsNullOrEmpty(Folder) && r.File != null && r.File.StartsWith(Folder, StringComparison.OrdinalIgnoreCase)
                    ? Path.GetRelativePath(Folder, r.File).Replace('\\', '/') : r.File;
            list.Add(new KeyValuePair<string, string>(r.Key, shown));
        }
        return list;
    }

    public static string MappingFor(string key)
    {
        foreach (var r in _rules)
            if (r.Kind == "slug" && string.Equals(r.Key, key, StringComparison.OrdinalIgnoreCase))
            {
                if (r.Server) return "server:" + r.ServerRel;
                string rel = !string.IsNullOrEmpty(Folder) && r.File != null && r.File.StartsWith(Folder, StringComparison.OrdinalIgnoreCase)
                    ? Path.GetRelativePath(Folder, r.File).Replace('\\', '/')
                    : r.File;
                return rel;
            }
        return null;
    }

    /// <summary>Set/replace one weapon-model (slug) mapping and persist modskin.json (applies live).</summary>
    public static bool ApplyMapping(string key, string modFileName)
    {
        if (string.IsNullOrEmpty(key) || string.IsNullOrEmpty(modFileName)) return false;
        if (!SlugRx.IsMatch(key))
        {
            _log?.Invoke($"modskin: invalid key '{key}' (slug only, e.g. sea3123_zombieslayer)");
            return false;
        }
        if (!modFileName.EndsWith(".glb", StringComparison.OrdinalIgnoreCase) && !TryServerRef(modFileName, out _))
        {
            _log?.Invoke($"modskin: model mapping needs a .glb file (got {modFileName})");
            return false;
        }
        if (TryServerRef(modFileName, out string serverRel))
        {
            if (!serverRel.EndsWith(".glb", StringComparison.OrdinalIgnoreCase))
            {
                _log?.Invoke($"modskin: model mapping needs a .glb server asset (got {serverRel})");
                return false;
            }
            _rules.RemoveAll(r => r.Kind == "slug" && string.Equals(r.Key, key, StringComparison.OrdinalIgnoreCase));
            _rules.Add(new Rule { Kind = "slug", Key = key, Server = true, ServerRel = serverRel, ContentType = GuessContentType(serverRel) });
            Save();
            BuildCompanions();
            _log?.Invoke($"modskin: mapped '{key}' -> server:{serverRel}");
            return true;
        }
        string full = ResolveFile(modFileName);
        if (full == null)
        {
            _log?.Invoke($"modskin: cannot map '{key}' -> missing {modFileName}");
            return false;
        }
        _rules.RemoveAll(r => r.Kind == "slug" && string.Equals(r.Key, key, StringComparison.OrdinalIgnoreCase));
        _rules.Add(new Rule { Kind = "slug", Key = key, File = full, ContentType = GuessContentType(full) });
        Save();
        BuildCompanions();
        _log?.Invoke($"modskin: mapped '{key}' -> {Path.GetFileName(full)}");
        return true;
    }

    public static bool RemoveKey(string key)
    {
        int n = _rules.RemoveAll(r => string.Equals(r.Key, key, StringComparison.OrdinalIgnoreCase));
        if (n > 0) { Save(); BuildCompanions(); }
        return n > 0;
    }

    static byte[] ReadCached(string path)
    {
        var mtime = File.GetLastWriteTimeUtc(path);
        lock (_cache)
        {
            if (_cache.TryGetValue(path, out var c) && c.mtime == mtime) return c.bytes;
            var b = File.ReadAllBytes(path);
            _cache[path] = (mtime, b);
            return b;
        }
    }
}
