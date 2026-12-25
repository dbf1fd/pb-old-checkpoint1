using System.Text;

namespace PBStealth;

/// <summary>
/// Fetch-stage guard rewrite over CdpSession. Identical behaviour to the legacy
/// GuardPatcher: only resourceType "Script" and only bundle scripts are
/// rewritten; every other request continues untouched.
/// </summary>
internal sealed class GuardFetchPatcher
{
    readonly CdpSession _cdp;
    readonly Action<string> _log;
    int _hits;
    int _gatePassed;

    /* the game cannot boot without its guard module, so a mismatch serves this
       instead of the real bundle - no login, no lobby, nothing to detect */
    const string BlockStub = "throw new Error('pb-guard: blocked by client gate');";

    public GuardFetchPatcher(CdpSession cdp, Action<string> log)
    {
        _cdp = cdp;
        _log = log;
    }

    public void Enable()
    {
        _cdp.Event += OnEvent;
        _cdp.Call("Fetch.enable", new
        {
            patterns = new[]
            {
                new { urlPattern = "*bundle/*.js*", requestStage = "Response" }
            }
        });
        _log("fetch interception armed (bundle/*.js, active=" + GuardGate.ActiveFile + ")");
        GuardGate.MarkChecking();

        /* a page that never loads the guard is as suspicious as a changed one */
        Task.Run(async () =>
        {
            await Task.Delay(120000);
            if (Volatile.Read(ref _gatePassed) == 1) return;
            _log("guard gate: bundle never arrived within 120s");
            GuardGate.Block("pb-guard (not loaded)", "", _log);
        });
    }

    void OnEvent(CdpEvent ev)
    {
        if (ev.Method != "Fetch.requestPaused") return;
        _ = Task.Run(() => Handle(ev.Params));
    }

    void Handle(System.Text.Json.JsonElement p)
    {
        if (!p.TryGetProperty("requestId", out var rid) || rid.ValueKind != System.Text.Json.JsonValueKind.String)
            return;
        string reqId = rid.GetString();

        string type = p.TryGetProperty("resourceType", out var rt) && rt.ValueKind == System.Text.Json.JsonValueKind.String
            ? rt.GetString()
            : "";
        string url = "";
        try { url = p.GetProperty("request").GetProperty("url").GetString() ?? ""; } catch { }

        if (type != "Script")
        {
            Continue(reqId);
            return;
        }
        if (!GuardGate.TryBundleFile(url, out string fileName))
        {
            Continue(reqId);
            return;
        }
        if (!GuardGate.MatchesFile(fileName))
        {
            /* future guard rename: probe the signed policy once while the gate is open */
            if (!GuardGate.Passed && GuardGate.TryBeginPolicyRefresh())
                GuardPolicy.RefreshSync(_log, 8000);
            if (!GuardGate.MatchesFile(fileName))
            {
                Continue(reqId);
                return;
            }
        }

        try
        {
            var res = _cdp.Call("Fetch.getResponseBody", new { requestId = reqId });
            bool b64 = res.TryGetProperty("base64Encoded", out var b) && b.ValueKind == System.Text.Json.JsonValueKind.True;
            string body = b64
                ? Encoding.UTF8.GetString(Convert.FromBase64String(res.GetProperty("body").GetString()))
                : res.GetProperty("body").GetString();

            /* every launch: is this still the guard build we audited? */
            if (!GuardGate.Matches(fileName, body))
            {
                _log($"guard gate: {fileName} not in active pin {GuardGate.ActiveFile} - refreshing policy");
                for (int attempt = 0; attempt < 2 && !GuardGate.Matches(fileName, body); attempt++)
                    GuardPolicy.RefreshSync(_log, 8000);
            }
            if (!GuardGate.Matches(fileName, body))
            {
                GuardGate.Block(fileName, GuardGate.Sha256(body), _log);
                Fulfill(reqId, BlockStub);
                return;
            }
            Volatile.Write(ref _gatePassed, 1);

            var patched = GuardPatcher.PatchGuard(body, out bool allowPatched);
            if (patched != null) GuardGate.MarkOk(fileName, GuardGate.Sha256(body));
            if (patched == null)
            {
                _log("guard patch: host flag not found, serving original");
                Continue(reqId);
                return;
            }

            _cdp.Call("Fetch.fulfillRequest", new
            {
                requestId = reqId,
                responseCode = 200,
                responseHeaders = new object[]
                {
                    new { name = "Content-Type", value = "text/javascript; charset=utf-8" },
                    new { name = "Cache-Control", value = "no-store" },
                    new { name = "Access-Control-Allow-Origin", value = "*" }
                },
                body = Convert.ToBase64String(Encoding.UTF8.GetBytes(patched))
            }, 8000);

            _hits++;
            _log($"guard patched: {url.Split('/').Last()} {body.Length}->{patched.Length} bytes (#{_hits}) allowlist:{allowPatched}");
        }
        catch (Exception e)
        {
            _log("guard patch failed: " + e.Message);
            GuardGate.Block("pb-guard (verify error)", "", _log);
            Fulfill(reqId, BlockStub);
        }
    }

    void Continue(string reqId)
    {
        try
        {
            _cdp.Call("Fetch.continueResponse", new { requestId = reqId }, 4000);
            return;
        }
        catch { }
        try { _cdp.Call("Fetch.continueRequest", new { requestId = reqId }, 4000); }
        catch (Exception e) { _log("continue failed: " + e.Message); }
    }

    void Fulfill(string reqId, string body)
    {
        _cdp.Call("Fetch.fulfillRequest", new
        {
            requestId = reqId,
            responseCode = 200,
            responseHeaders = new object[]
            {
                new { name = "Content-Type", value = "text/javascript; charset=utf-8" },
                new { name = "Cache-Control", value = "no-store" },
                new { name = "Access-Control-Allow-Origin", value = "*" }
            },
            body = Convert.ToBase64String(Encoding.UTF8.GetBytes(body))
        }, 8000);
    }
}
