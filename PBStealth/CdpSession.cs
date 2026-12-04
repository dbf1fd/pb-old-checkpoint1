using System.Collections.Concurrent;
using System.Text.Json;

namespace PBStealth;

internal sealed class CdpEvent
{
    public string Method = "";
    public JsonElement Params;
}

/// <summary>
/// Minimal CDP session over WinHTTP. No domain is enabled except Runtime and
/// Target, which are the two the frame pipeline needs.
/// </summary>
internal sealed class CdpSession : IDisposable
{
    readonly WinHttpWs _ws = new();
    readonly ConcurrentDictionary<int, TaskCompletionSource<JsonElement>> _pending = new();
    readonly object _sendLock = new();
    readonly CancellationTokenSource _cts = new();
    Thread _reader;
    int _nextId;

    public event Action<CdpEvent> Event;
    public event Action<string> Log;

    public bool Connected { get; private set; }
    public int ExecutionContextId { get; private set; }

    public bool Connect(string host, int port, string path, out string error)
    {
        if (!_ws.Connect(host, port, path, out error)) return false;
        _reader = new Thread(ReadLoop) { IsBackground = true, Name = "cdp-rx" };
        _reader.Start();
        Connected = true;
        return true;
    }

    void ReadLoop()
    {
        while (!_cts.IsCancellationRequested)
        {
            if (!_ws.Receive(out string text, out string rxError))
            {
                if (!_cts.IsCancellationRequested) Log?.Invoke("cdp rx: " + rxError);
                return;
            }
            try
            {
                using var doc = JsonDocument.Parse(text);
                var root = doc.RootElement;
                if (root.TryGetProperty("id", out var idEl) && idEl.TryGetInt32(out int id))
                {
                    if (_pending.TryRemove(id, out var tcs)) tcs.TrySetResult(root.Clone());
                    continue;
                }
                if (!root.TryGetProperty("method", out var m)) continue;
                string method = m.GetString() ?? "";
                var p = root.TryGetProperty("params", out var pe) ? pe.Clone() : default;
                TrackContext(method, p);
                Event?.Invoke(new CdpEvent { Method = method, Params = p });
            }
            catch (Exception e) { Log?.Invoke("cdp parse: " + e.Message); }
        }
    }

    void TrackContext(string method, JsonElement p)
    {
        if (method == "Runtime.executionContextCreated" &&
            p.TryGetProperty("context", out var ctx) &&
            ctx.TryGetProperty("id", out var idEl) && idEl.TryGetInt32(out int id))
        {
            ExecutionContextId = id;
        }
    }

    public JsonElement Call(string method, object parameters = null, int timeoutMs = 5000)
    {
        if (!Connected) throw new InvalidOperationException("cdp not connected");
        int id = Interlocked.Increment(ref _nextId);
        var tcs = new TaskCompletionSource<JsonElement>(TaskCreationOptions.RunContinuationsAsynchronously);
        _pending[id] = tcs;

        string payload = JsonSerializer.Serialize(new Dictionary<string, object>
        {
            ["id"] = id,
            ["method"] = method,
            ["params"] = parameters ?? new { }
        });

        lock (_sendLock)
        {
            if (!_ws.Send(payload))
            {
                _pending.TryRemove(id, out _);
                throw new InvalidOperationException("cdp send failed");
            }
        }

        if (!tcs.Task.Wait(timeoutMs))
        {
            _pending.TryRemove(id, out _);
            throw new TimeoutException(method);
        }

        var msg = tcs.Task.Result;
        if (msg.TryGetProperty("error", out var err))
            throw new InvalidOperationException("cdp " + method + ": " + err.GetRawText());
        return msg.TryGetProperty("result", out var result) ? result.Clone() : default;
    }

    /// <summary>Runtime.evaluate with returnByValue; returns the JS result as text.</summary>
    public string Eval(string expression, int timeoutMs = 3000)
    {
        var parameters = new Dictionary<string, object>
        {
            ["expression"] = expression,
            ["returnByValue"] = true,
            ["awaitPromise"] = true,
            ["silent"] = true
        };
        if (ExecutionContextId > 0) parameters["contextId"] = ExecutionContextId;

        var r = Call("Runtime.evaluate", parameters, timeoutMs);

        if (r.TryGetProperty("exceptionDetails", out var ex))
            throw new InvalidOperationException("js: " + (ex.TryGetProperty("text", out var t) ? t.GetString() : ex.GetRawText()));
        if (!r.TryGetProperty("result", out var res)) return null;
        if (!res.TryGetProperty("value", out var v)) return null;
        return v.ValueKind == JsonValueKind.String ? v.GetString() : v.GetRawText();
    }

    public JsonElement CallFunctionOn(string objectId, string functionDeclaration, string argumentsJson = "[]", int timeoutMs = 5000)
    {
        return Call("Runtime.callFunctionOn", new
        {
            objectId,
            functionDeclaration,
            arguments = JsonDocument.Parse(argumentsJson).RootElement.Clone(),
            returnByValue = true,
            awaitPromise = true
        }, timeoutMs);
    }

    public JsonElement QueryObjects(string prototypeObjectId)
    {
        return Call("Runtime.queryObjects", new { prototypeObjectId });
    }

    public void EnableAutoAttach()
    {
        Call("Target.setAutoAttach", new { autoAttach = true, waitForDebuggerOnStart = false, flatten = true });
    }

    public void Dispose()
    {
        _cts.Cancel();
        _ws.Dispose();
        Connected = false;
        foreach (var kv in _pending) kv.Value.TrySetException(new ObjectDisposedException("cdp"));
        _pending.Clear();
    }
}
