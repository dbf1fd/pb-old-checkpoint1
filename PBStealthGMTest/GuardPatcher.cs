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
    readonly bool _mobileOnly;
    int _hits;
    int _gatePassed;

    public GuardPatcher(CdpClient cdp, Action<string> log, bool mobileOnly = false)
    {
        _cdp = cdp;
        _log = log;
        _mobileOnly = mobileOnly;
    }

    public async Task EnableAsync()
    {
        _cdp.Event += OnEvent;
        await _cdp.CommandAsync("Fetch.enable", new
        {
            patterns = new[]
            {
                new { urlPattern = "*bundle/*.js*", requestStage = "Response" }
            }
        }).ConfigureAwait(false);
        _log("fetch interception armed (bundle/*.js, active=" + GuardGate.ActiveFile + ")");
        GuardGate.MarkChecking();

        /* fail closed: a page that never loads the guard cannot be verified */
        Task.Run(async () =>
        {
            await Task.Delay(55000);
            if (Volatile.Read(ref _gatePassed) == 1) return;
            _log("guard gate: guard markers not detected within 55s - bypass continuing");
            GuardGate.MarkBypass("not detected");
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

        if (type != "Script")
        {
            await ContinueAsync(reqId).ConfigureAwait(false);
            return;
        }
        if (!GuardGate.TryBundleFile(url, out string fileName))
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

            if (GuardWireShield.IsGuardSource(body))
            {
                /* accept guard by content, not by pinned filename/SHA */
                Volatile.Write(ref _gatePassed, 1);
                string sha = GuardGate.Sha256(body);
                GuardGate.MarkOk(fileName, sha);
                if (_mobileOnly)
                {
                    /* Mobile-only bypass does NOT use window.__pb or debugger:
                       serve slotCore 100% untouched (zero anti-cheat edits). */
                    _log($"mobile-only: guard passed untouched ({fileName} {body.Length} bytes)");
                    await ContinueAsync(reqId).ConfigureAwait(false);
                    return;
                }
                bool pinMatches = GuardGate.Matches(fileName, body);
                var patched = PatchGuard(body, out bool allowPatched);
                if (!pinMatches || patched == null)
                    GuardGate.NotifyChangedAsync(fileName, sha, patched == null ? "patch-miss" : "new-guard", _log);
                if (patched == null)
                {
                    _log($"guard accepted unpatched: {fileName} {body.Length} bytes");
                    await ContinueAsync(reqId).ConfigureAwait(false);
                    return;
                }
                await FulfillAsync(reqId, patched).ConfigureAwait(false);
                _hits++;
                _log($"guard patched: {fileName} {body.Length}->{patched.Length} bytes (#{_hits}) allowlist:{allowPatched}");
                return;
            }

            if (GuardWireShield.TryPatch(body, out string shielded, out string chatVar))
            {
                await FulfillAsync(reqId, shielded).ConfigureAwait(false);
                _log($"guard wire shield: {fileName} +{shielded.Length - body.Length} bytes chat={chatVar}");
                return;
            }

            await ContinueAsync(reqId).ConfigureAwait(false);
        }
        catch (Exception e)
        {
            _log("bundle intercept failed: " + e.Message);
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
        else if (AllowListRe.IsMatch(s))
        {
            s = AllowListRe.Replace(s, "$1__pb.*|$2", 1);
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

        /* Strip both the fallback debugger statement and the module-scope flag
           that enables `new Function("debugger...")` inside `Se()`. `Se()`
           itself is listed in pb.attest, so keeping its body untouched preserves
           the 9097/9098 attestation digest while neutralizing the dynamic trap. */
        s = DynamicDebuggerFlagRe.Replace(s, "$1$2!1");
        s = DebuggerRe.Replace(s, "");

        /* C2xNNprn added the foreign-code watcher (Xt(window) at module scope):
           it instruments timers/rAF/canvas.getContext and reports stack frames
           from <anonymous>/extensions/userscripts. Disable the top-level call
           only - the Xt function itself stays untouched so its pb.attest digest
           is unchanged. */
        s = ForeignWatchRe.Replace(s, "$1void 0$3");
        return s;
    }

    static readonly Regex AllowListRe = new(@"(/\^\(\?:)(?!__pb\.\*\|)([^/]{0,120}(?:__cf|turnstile|gtag|__REACT_DEVTOOLS_))", RegexOptions.Compiled);
    static readonly Regex DynamicDebuggerFlagRe = new(@"(function\s+[A-Za-z_$][\w$]*\s*\(\s*\)\s*\{)\s*debugger\s*;?\s*(\}\s*(?:let|var)\s+[A-Za-z_$][\w$]*\s*=\s*)(?:!0|true)\b", RegexOptions.Compiled);
    static readonly Regex DebuggerRe = new(@"(?<![\w$.])debugger\s*;?", RegexOptions.Compiled);
    static readonly Regex ForeignWatchRe = new(@"(\)\s*;?\s*try\s*\{)([A-Za-z_$][\w$]*)\(\s*window\s*\)(\s*;?\s*\}\s*catch)", RegexOptions.Compiled);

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
