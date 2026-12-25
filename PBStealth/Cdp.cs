using System.Collections.Concurrent;
using System.Net.Http;
using System.Net.WebSockets;
using System.Text;
using System.Text.Json;

namespace PBStealth;

public sealed class CdpTarget
{
    public string Id { get; set; }
    public string Type { get; set; }
    public string Url { get; set; }
    public string Title { get; set; }
    public string WebSocketUrl { get; set; }
}

/// <summary>
/// Minimal raw CDP client. No Runtime.enable / Debugger.enable / Page.enable —
/// only Runtime.evaluate, Fetch.*, Page.navigate (all work without enabling domains).
/// </summary>
public sealed class CdpClient : IDisposable
{
    ClientWebSocket _ws;
    int _nextId;
    readonly ConcurrentDictionary<int, TaskCompletionSource<JsonElement>> _pending = new();
    readonly SemaphoreSlim _send = new(1, 1);
    readonly CancellationTokenSource _cts = new();
    Task _rx;

    public event Action<string, JsonElement> Event;
    public event Action<string> Log;
    public event Action Closed;
    int _closedSignaled;
    public bool Connected => _ws != null && _ws.State == WebSocketState.Open;

    public async Task ConnectAsync(string wsUrl)
    {
        _ws = new ClientWebSocket();
        _ws.Options.KeepAliveInterval = TimeSpan.FromSeconds(10);
        await _ws.ConnectAsync(new Uri(wsUrl), _cts.Token).ConfigureAwait(false);
        _rx = Task.Run(ReceiveLoop);
    }

    public static async Task<List<CdpTarget>> ListTargetsAsync(int port, int timeoutMs = 2000)
    {
        using var http = new HttpClient { Timeout = TimeSpan.FromMilliseconds(timeoutMs) };
        var txt = await http.GetStringAsync($"http://127.0.0.1:{port}/json/list").ConfigureAwait(false);
        var list = new List<CdpTarget>();
        using var doc = JsonDocument.Parse(txt);
        foreach (var e in doc.RootElement.EnumerateArray())
        {
            list.Add(new CdpTarget
            {
                Id = Str(e, "id"),
                Type = Str(e, "type"),
                Url = Str(e, "url"),
                Title = Str(e, "title"),
                WebSocketUrl = Str(e, "webSocketDebuggerUrl"),
            });
        }
        return list;
    }

    static string Str(JsonElement e, string name) =>
        e.TryGetProperty(name, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() : "";

    /// <summary>Sends one protocol command and returns the FULL response message.</summary>
    public async Task<JsonElement> CommandAsync(string method, object parameters = null, int timeoutMs = 5000)
    {
        if (!Connected) throw new InvalidOperationException("CDP not connected");
        int id = Interlocked.Increment(ref _nextId);
        var tcs = new TaskCompletionSource<JsonElement>(TaskCreationOptions.RunContinuationsAsynchronously);
        _pending[id] = tcs;
        var payload = JsonWrite.Value(new Dictionary<string, object>
        {
            ["id"] = id,
            ["method"] = method,
            ["params"] = parameters ?? new { }
        });
        await SendRawAsync(payload).ConfigureAwait(false);
        var completed = await Task.WhenAny(tcs.Task, Task.Delay(timeoutMs)).ConfigureAwait(false);
        if (completed != tcs.Task)
        {
            _pending.TryRemove(id, out _);
            throw new TimeoutException(method);
        }
        return await tcs.Task.ConfigureAwait(false);
    }

    public async Task<string> EvalAsync(string expression, int timeoutMs = 2000)
    {
        var msg = await CommandAsync("Runtime.evaluate", new
        {
            expression,
            returnByValue = true,
            awaitPromise = true,
            silent = true
        }, timeoutMs).ConfigureAwait(false);

        if (msg.TryGetProperty("error", out var err))
            throw new Exception("cdp: " + err.GetRawText());
        if (!msg.TryGetProperty("result", out var cr))
            return null;
        if (cr.TryGetProperty("exceptionDetails", out var ex))
            throw new Exception("js: " + (ex.TryGetProperty("text", out var et) ? et.GetString() : ex.GetRawText()));
        if (cr.TryGetProperty("result", out var rr) && rr.TryGetProperty("value", out var v))
            return v.ValueKind == JsonValueKind.String ? v.GetString() : v.GetRawText();
        return null;
    }

    async Task SendRawAsync(string json)
    {
        var bytes = Encoding.UTF8.GetBytes(json);
        await _send.WaitAsync().ConfigureAwait(false);
        try
        {
            await _ws.SendAsync(bytes, WebSocketMessageType.Text, true, _cts.Token).ConfigureAwait(false);
        }
        finally { _send.Release(); }
    }

    async Task ReceiveLoop()
    {
        var buf = new byte[1 << 20];
        var sb = new StringBuilder();
        try
        {
            while (_ws.State == WebSocketState.Open && !_cts.IsCancellationRequested)
            {
                sb.Clear();
                WebSocketReceiveResult r;
                do
                {
                    r = await _ws.ReceiveAsync(buf, _cts.Token).ConfigureAwait(false);
                    if (r.MessageType == WebSocketMessageType.Close) return;
                    sb.Append(Encoding.UTF8.GetString(buf, 0, r.Count));
                } while (!r.EndOfMessage);
                Dispatch(sb.ToString());
            }
        }
        catch (Exception e)
        {
            if (!_cts.IsCancellationRequested) Log?.Invoke("cdp rx: " + e.Message);
        }
        finally
        {
            if (!_cts.IsCancellationRequested) FireClosed();
        }
    }

    void FireClosed()
    {
        if (Interlocked.Exchange(ref _closedSignaled, 1) != 0) return;
        try { Closed?.Invoke(); } catch { }
    }

    void Dispatch(string json)
    {
        try
        {
            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement.Clone();
            if (root.TryGetProperty("id", out var idEl) && idEl.TryGetInt32(out var id))
            {
                if (_pending.TryRemove(id, out var tcs)) tcs.TrySetResult(root);
                return;
            }
            if (root.TryGetProperty("method", out var m))
            {
                var method = m.GetString();
                var p = root.TryGetProperty("params", out var pp) ? pp : default;
                try { Event?.Invoke(method, p); } catch { }
            }
        }
        catch (Exception e) { Log?.Invoke("cdp parse: " + e.Message); }
    }

    public void Dispose()
    {
        try { _cts.Cancel(); } catch { }
        try { _ws?.Abort(); } catch { }
        try { _ws?.Dispose(); } catch { }
    }
}
