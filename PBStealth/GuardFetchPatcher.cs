using System.Text;

namespace PBStealth;

/// <summary>
/// Fetch-stage guard rewrite over CdpSession. Identical behaviour to the legacy
/// GuardPatcher: only resourceType "Script" and only *pb-guard-* URLs are
/// rewritten; every other request continues untouched.
/// </summary>
internal sealed class GuardFetchPatcher
{
    readonly CdpSession _cdp;
    readonly Action<string> _log;
    int _hits;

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
            patterns = new[] { new { urlPattern = "*pb-guard-*.js*", requestStage = "Response" } }
        });
        _log("fetch interception armed (pb-guard)");
        GuardGate.MarkChecking();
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

        if (type != "Script" || !url.Contains("pb-guard-"))
        {
            Continue(reqId);
            return;
        }

        try
        {
            var res = _cdp.Call("Fetch.getResponseBody", new { requestId = reqId });
            bool b64 = res.TryGetProperty("base64Encoded", out var b) && b.ValueKind == System.Text.Json.JsonValueKind.True;
            string body = b64
                ? Encoding.UTF8.GetString(Convert.FromBase64String(res.GetProperty("body").GetString()))
                : res.GetProperty("body").GetString();

            string fileName = url.Split('/').Last().Split('?')[0];

            /* every launch: is this still the guard build we audited? */
            if (!GuardGate.Matches(fileName, body))
            {
                GuardGate.Block(fileName, GuardGate.Sha256(body), _log);
                Continue(reqId);
                return;
            }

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
            Continue(reqId);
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
}
