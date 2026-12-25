using System.Collections.Concurrent;
using System.Net.Http;
using System.Net.WebSockets;
using System.Text;
using System.Text.Json;

namespace PBExternalDMA;

/// <summary>
/// Minimal zero-patch CDP client over .NET ClientWebSocket.
/// Deliberately NEVER enables Fetch, Debugger, or Runtime domains so:
///   - zero game bundles are modified (100% genuine pb.attest 9097/9098 digests);
///   - slotCore's Se() debugger probe runs at 0ms;
///   - slotCore's Be() console.table(j0) timing probe runs at <0.1ms.
/// </summary>
public sealed class SilentCdpClient : IDisposable
{
    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromSeconds(2) };

    ClientWebSocket _ws;
    CancellationTokenSource _cts;
    Thread _rxThread;
    readonly ConcurrentDictionary<int, TaskCompletionSource<JsonElement>> _pending = new();
    readonly SemaphoreSlim _sendLock = new(1, 1);
    int _nextId;

    public bool Connected => _ws != null && _ws.State == WebSocketState.Open;
    public string TargetUrl { get; private set; } = "";
    public int ConnectedPort { get; private set; }

    public static bool TryFindPageTarget(int[] ports, string urlContains, out int port, out string wsUrl, out string pageUrl)
    {
        port = 0; wsUrl = ""; pageUrl = "";
        foreach (int p in ports)
        {
            if (p <= 0) continue;
            try
            {
                string json = Http.GetStringAsync($"http://127.0.0.1:{p}/json/list").GetAwaiter().GetResult();
                using var doc = JsonDocument.Parse(json);
                if (doc.RootElement.ValueKind != JsonValueKind.Array) continue;
                string fallbackWs = "", fallbackUrl = "";
                foreach (var el in doc.RootElement.EnumerateArray())
                {
                    string type = el.TryGetProperty("type", out var tp) ? tp.GetString() ?? "" : "";
                    if (type != "page") continue;
                    string u = el.TryGetProperty("url", out var ue) ? ue.GetString() ?? "" : "";
                    string ws = el.TryGetProperty("webSocketDebuggerUrl", out var wse) ? wse.GetString() ?? "" : "";
                    if (string.IsNullOrEmpty(ws)) continue;
                    if (!string.IsNullOrEmpty(urlContains) && u.Contains(urlContains, StringComparison.OrdinalIgnoreCase))
                    {
                        port = p; wsUrl = ws; pageUrl = u;
                        return true;
                    }
                    if (string.IsNullOrEmpty(fallbackWs) && u.StartsWith("http", StringComparison.OrdinalIgnoreCase))
                    {
                        fallbackWs = ws; fallbackUrl = u;
                    }
                }
                if (!string.IsNullOrEmpty(fallbackWs))
                {
                    port = p; wsUrl = fallbackWs; pageUrl = fallbackUrl;
                    return true;
                }
            }
            catch { }
        }
        return false;
    }

    public bool Connect(string wsUrl, int port, string targetUrl, out string error)
    {
        error = "";
        Close();
        try
        {
            _cts = new CancellationTokenSource();
            _ws = new ClientWebSocket();
            _ws.ConnectAsync(new Uri(wsUrl), _cts.Token).GetAwaiter().GetResult();
            ConnectedPort = port;
            TargetUrl = targetUrl;
            _rxThread = new Thread(ReceiveLoop) { IsBackground = true, Name = "SilentCdpRx" };
            _rxThread.Start();
            return true;
        }
        catch (Exception e)
        {
            error = e.Message;
            Close();
            return false;
        }
    }

    void ReceiveLoop()
    {
        byte[] buf = new byte[64 * 1024];
        var ms = new MemoryStream();
        try
        {
            while (_ws != null && _ws.State == WebSocketState.Open && !_cts.IsCancellationRequested)
            {
                ms.SetLength(0);
                WebSocketReceiveResult res;
                do
                {
                    res = _ws.ReceiveAsync(new ArraySegment<byte>(buf), _cts.Token).GetAwaiter().GetResult();
                    if (res.MessageType == WebSocketMessageType.Close) return;
                    if (res.Count > 0) ms.Write(buf, 0, res.Count);
                } while (!res.EndOfMessage);

                if (ms.Length == 0) continue;
                try
                {
                    using var doc = JsonDocument.Parse(ms.GetBuffer().AsMemory(0, (int)ms.Length));
                    var root = doc.RootElement;
                    if (root.TryGetProperty("id", out var idEl) && idEl.TryGetInt32(out int id))
                    {
                        if (_pending.TryRemove(id, out var tcs))
                            tcs.TrySetResult(root.Clone());
                    }
                }
                catch { }
            }
        }
        catch { }
        finally
        {
            foreach (var kv in _pending)
                if (_pending.TryRemove(kv.Key, out var tcs))
                    tcs.TrySetException(new IOException("CDP websocket closed"));
        }
    }

    public JsonElement Call(string method, object parameters = null, int timeoutMs = 4000)
    {
        if (!Connected) throw new InvalidOperationException("CDP not connected");
        int id = Interlocked.Increment(ref _nextId);
        var tcs = new TaskCompletionSource<JsonElement>(TaskCreationOptions.RunContinuationsAsynchronously);
        _pending[id] = tcs;

        var payload = JsonSerializer.SerializeToUtf8Bytes(new Dictionary<string, object>
        {
            ["id"] = id,
            ["method"] = method,
            ["params"] = parameters ?? new { }
        });

        _sendLock.Wait();
        try
        {
            _ws.SendAsync(new ArraySegment<byte>(payload), WebSocketMessageType.Text, true, _cts.Token).GetAwaiter().GetResult();
        }
        finally { _sendLock.Release(); }

        if (!tcs.Task.Wait(timeoutMs))
        {
            _pending.TryRemove(id, out _);
            throw new TimeoutException("CDP timeout: " + method);
        }

        var msg = tcs.Task.Result;
        if (msg.TryGetProperty("error", out var err))
            throw new InvalidOperationException("CDP " + method + ": " + err.GetRawText());
        return msg.TryGetProperty("result", out var result) ? result.Clone() : default;
    }

    public void ReleaseObject(string objectId)
    {
        if (string.IsNullOrEmpty(objectId) || !Connected) return;
        try { Call("Runtime.releaseObject", new { objectId }, 800); } catch { }
    }

    public void Close()
    {
        try { _cts?.Cancel(); } catch { }
        try { _ws?.Abort(); } catch { }
        try { _ws?.Dispose(); } catch { }
        _ws = null;
        try { _cts?.Dispose(); } catch { }
        _cts = null;
    }

    public void Dispose() => Close();
}
