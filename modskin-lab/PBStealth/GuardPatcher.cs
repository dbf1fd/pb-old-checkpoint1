using System.Text;
using System.Text.RegularExpressions;

namespace PBStealth;

/// <summary>
/// CDP Fetch interception of the pb-guard module. Rewrites the host-flag const
/// initializer to !0 (the same digest-neutral change validated against the
/// shipped guard). Only resourceType=="Script" is rewritten; the guard's own
/// fetch()-based integrity checks (resourceType XHR/Fetch) receive the original.
/// </summary>
public sealed class GuardPatcher
{
    readonly CdpClient _cdp;
    readonly Action<string> _log;
    int _hits;
    int _gatePassed;
    Func<System.Text.Json.JsonElement, Task<bool>> _extraHandler;
    string[] _extraPatterns;

    /// <summary>Adds a handler + request-stage patterns to the same Fetch.enable call (lab: modskin).</summary>
    public void SetExtraHandler(Func<System.Text.Json.JsonElement, Task<bool>> handler, string[] patterns)
    {
        _extraHandler = handler;
        _extraPatterns = patterns;
    }

    public GuardPatcher(CdpClient cdp, Action<string> log)
    {
        _cdp = cdp;
        _log = log;
    }

    public async Task EnableAsync()
    {
        _cdp.Event += OnEvent;
        var pats = new List<object>
        {
            new { urlPattern = "*pb-guard-*.js*", requestStage = "Response" }
        };
        if (_extraPatterns != null)
            foreach (var pat in _extraPatterns)
                pats.Add(new { urlPattern = pat, requestStage = "Request" });
        await _cdp.CommandAsync("Fetch.enable", new
        {
            patterns = pats.ToArray()
        }).ConfigureAwait(false);
        _log("fetch interception armed (pb-guard" + (_extraPatterns != null && _extraPatterns.Length > 0 ? " + modskin" : "") + ")");
        GuardGate.MarkChecking();

        /* fail closed: a page that never loads the guard cannot be verified */
        Task.Run(async () =>
        {
            await Task.Delay(120000);
            if (Volatile.Read(ref _gatePassed) == 1) return;
            _log("guard gate: bundle never arrived within 120s");
            GuardGate.Block("pb-guard (not loaded)", "", _log);
        });
    }

    void OnEvent(string method, System.Text.Json.JsonElement p)
    {
        if (method != "Fetch.requestPaused") return;
        _ = Task.Run(() => HandleAsync(p));
    }

    async Task HandleAsync(System.Text.Json.JsonElement p)
    {
        string reqId = p.TryGetProperty("requestId", out var rid) ? rid.GetString() : null;
        if (reqId == null) return;

        string type = p.TryGetProperty("resourceType", out var rt) ? rt.GetString() : "";
        string url = "";
        try { url = p.GetProperty("request").GetProperty("url").GetString(); } catch { }

        if (_extraHandler != null)
        {
            try { if (await _extraHandler(p).ConfigureAwait(false)) return; }
            catch (Exception e) { _log("extra handler: " + e.Message); }
        }

        if (type != "Script")
        {
            await ContinueAsync(reqId).ConfigureAwait(false);
            return;
        }
        if (!url.Contains("pb-guard-"))
        {
            await ContinueAsync(reqId).ConfigureAwait(false);
            return;
        }

        try
        {
            var msg = await _cdp.CommandAsync("Fetch.getResponseBody", new { requestId = reqId }).ConfigureAwait(false);
            var res = msg.GetProperty("result");
            bool b64 = res.TryGetProperty("base64Encoded", out var b) && b.GetBoolean();
            string body = b64
                ? Encoding.UTF8.GetString(Convert.FromBase64String(res.GetProperty("body").GetString()))
                : res.GetProperty("body").GetString();

            string fileName = url.Split('/').Last().Split('?')[0];
            string sha = GuardGate.Sha256(body);
            if (!GuardGate.Matches(fileName, body))
            {
                _log($"guard gate: {fileName} sha={sha[..12]} not in active pin {GuardGate.ActiveFile} {GuardGate.ActiveSha256[..12]} - refreshing policy");
                for (int attempt = 0; attempt < 2 && !GuardGate.Matches(fileName, body); attempt++)
                    await GuardPolicy.RefreshAsync(_log, 8000).ConfigureAwait(false);
            }
            if (!GuardGate.Matches(fileName, body))
            {
                _log($"guard gate: mismatch {fileName} sha={sha[..12]} len={body.Length} expected={GuardGate.ActiveFile} {GuardGate.ActiveSha256[..12]}");
                GuardGate.Block(fileName, sha, _log);
                await FulfillAsync(reqId, "throw new Error('pb-guard: blocked by client gate');").ConfigureAwait(false);
                return;
            }
            Volatile.Write(ref _gatePassed, 1);

            var patched = PatchGuard(body, out bool allowPatched);
            if (patched == null)
            {
                _log("guard patch: host flag not found, serving original");
                await ContinueAsync(reqId).ConfigureAwait(false);
                return;
            }

            GuardGate.MarkOk(fileName, sha);
            var outB64 = Convert.ToBase64String(Encoding.UTF8.GetBytes(patched));
            await _cdp.CommandAsync("Fetch.fulfillRequest", new
            {
                requestId = reqId,
                responseCode = 200,
                responseHeaders = new object[]
                {
                    new { name = "Content-Type", value = "text/javascript; charset=utf-8" },
                    new { name = "Cache-Control", value = "no-store" },
                    new { name = "Access-Control-Allow-Origin", value = "*" }
                },
                body = outB64
            }).ConfigureAwait(false);

            _hits++;
            _log($"guard patched: {url.Split('/').Last()} {body.Length}->{patched.Length} bytes (#{_hits}) allowlist:{allowPatched}");
        }
        catch (Exception e)
        {
            _log("guard patch failed: " + e.Message);
            await ContinueAsync(reqId).ConfigureAwait(false);
        }
    }

    async Task FulfillAsync(string reqId, string js)
    {
        try
        {
            await _cdp.CommandAsync("Fetch.fulfillRequest", new
            {
                requestId = reqId,
                responseCode = 200,
                responseHeaders = new object[]
                {
                    new { name = "Content-Type", value = "text/javascript; charset=utf-8" },
                    new { name = "Cache-Control", value = "no-store" },
                    new { name = "Access-Control-Allow-Origin", value = "*" }
                },
                body = Convert.ToBase64String(Encoding.UTF8.GetBytes(js))
            }, 8000).ConfigureAwait(false);
        }
        catch (Exception e) { _log("guard block fulfill failed: " + e.Message); }
    }

    async Task ContinueAsync(string reqId)
    {
        try
        {
            var m = await _cdp.CommandAsync("Fetch.continueResponse", new { requestId = reqId }, 4000).ConfigureAwait(false);
            if (!m.TryGetProperty("error", out _)) return;
        }
        catch { }
        try
        {
            var m = await _cdp.CommandAsync("Fetch.continueRequest", new { requestId = reqId }, 4000).ConfigureAwait(false);
            if (m.TryGetProperty("error", out var err)) _log("continue error: " + err.GetRawText());
        }
        catch (Exception e) { _log("continue failed: " + e.Message); }
    }

    static readonly Regex[] FlagPatterns =
    {
        new(@"const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\[\s*[^\]]*\+\s*[""']me[""']\s*\]", RegexOptions.Compiled),
        new(@"const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==[^;,]{0,160}?location\s*\.\s*hostname", RegexOptions.Compiled),
        new(@"const\s+([A-Za-z_$][\w$]*)\s*=\s*typeof\s+location\s*!==\s*[A-Za-z_$][\w$]*\(\d+\)\s*&&\s*[A-Za-z_$][\w$]*\(location\[[A-Za-z_$][\w$]*\(\d+\)\]\)", RegexOptions.Compiled),
    };

    /// <summary>
    /// Digest-neutral source edits:
    /// 1. GLOBAL_ALLOW regex: add __pb.* so the host-flag-exposed debug globals
    ///    (__pb, __pbR, __pbAttest, ...) are not counted as unknown globals.
    /// 2. host-flag const -> !0 so the game publishes window.__pb.
    /// 3. strip the `debugger` probe - `xe()` is not in pb.attest.
    /// No pb.attest-listed function body is rewritten, so 9097 digests hold.
    /// Null if the host flag was not found.
    /// </summary>
    public static string PatchGuard(string src, out bool allowPatched)
    {
        allowPatched = false;
        string s = src;

        const string allowNeedle = "(?:\\d+|__cf.*|";
        if (s.Contains(allowNeedle))
        {
            s = s.Replace(allowNeedle, "(?:__pb.*|\\d+|__cf.*|");
            allowPatched = true;
        }
        string flagPatched = null;
        foreach (var re in FlagPatterns)
        {
            var m = re.Match(s);
            if (!m.Success) continue;
            int eq = s.IndexOf('=', m.Index);
            if (eq < 0) continue;
            int end = ExprEnd(s, eq);
            if (end <= eq) continue;
            var candidate = s[..(eq + 1)] + "!0" + s[end..];
            if (candidate.Length == s.Length) continue;
            flagPatched = candidate;
            break;
        }
        if (flagPatched == null) return null;   // host flag not found - same semantics as before
        s = flagPatched;   // publish window.__pb - the ESP/aim probes depend on it

        /* Only the devtools debugger probe is stripped. The 9007 self-report
           kill was removed on purpose: the reporter class is never
           constructed in this build, so the kill bought nothing - while
           `_x` IS listed in the bundle's own pb.attest manifest, and the
           9098 digest hashes function source, so rewriting its body
           guaranteed an attestation mismatch on every challenge. */
        s = DebuggerRe.Replace(s, "");

        /* C2xNNprn added the foreign-code watcher (Xt(window) at module scope):
           it instruments timers/rAF/canvas.getContext and reports stack frames
           from <anonymous>/extensions/userscripts. Disable the top-level call
           only - the Xt function itself stays untouched so its pb.attest digest
           is unchanged. */
        s = ForeignWatchRe.Replace(s, "$1void 0$3");
        return s;
    }

    static readonly Regex DebuggerRe = new(@"(?<![\w$.])debugger\s*;?", RegexOptions.Compiled);
    static readonly Regex ForeignWatchRe = new(@"(\)try\{)([A-Za-z_$][\w$]*)\(window\)(\}catch)", RegexOptions.Compiled);

    public static string PatchHostFlag(string src) => PatchGuard(src, out _);

    static int ExprEnd(string src, int eq)
    {
        int depth = 0;
        char quote = '\0';
        for (int i = eq + 1; i < src.Length; i++)
        {
            char ch = src[i];
            if (quote != '\0')
            {
                if (ch == '\\') i++;
                else if (ch == quote) quote = '\0';
                continue;
            }
            if (ch == '"' || ch == '\'' || ch == '`') { quote = ch; continue; }
            if (ch == '(' || ch == '[' || ch == '{') depth++;
            else if (ch == ')' || ch == ']' || ch == '}') depth--;
            else if (depth == 0 && (ch == ',' || ch == ';')) return i;
        }
        return src.Length;
    }
}
