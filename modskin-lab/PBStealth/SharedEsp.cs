using System.Net.Http;
using System.Text;
using System.Text.Json;

namespace PBStealth;

/// <summary>
/// Out-of-browser Shared ESP client (runs in native C#, zero browser sockets).
/// Pools PVS-visible enemy positions with teammates or a spectator account in
/// the same room via scripts/shared-esp-relay.mjs.
/// Enable by setting env PBSTEALTH_SHARED_ESP=http://host:8787 (or SharedEsp.RelayUrl).
/// </summary>
internal static class SharedEsp
{
    public sealed class PeerActor
    {
        public string Id = "";
        public string Name = "";
        public int? Team;
        public int Hp = 100;
        public float X, Y, Z;
        public int AgeMs;
    }

    static readonly HttpClient Http = new() { Timeout = TimeSpan.FromMilliseconds(800) };
    static readonly string SenderId = Guid.NewGuid().ToString("N")[..12];
    static readonly object LockObj = new();
    static List<PeerActor> _peers = new();
    static long _lastSync;
    static int _inFlight;

    public static string RelayUrl = (Environment.GetEnvironmentVariable("PBSTEALTH_SHARED_ESP") ?? "").Trim().TrimEnd('/');

    public static bool Enabled => !string.IsNullOrEmpty(RelayUrl);

    public static IReadOnlyList<PeerActor> Peers
    {
        get { lock (LockObj) return _peers; }
    }

    public static void Tick(string roomId, IReadOnlyList<(string Id, string Name, int? Team, int Hp, float X, float Y, float Z)> liveActors)
    {
        if (!Enabled || string.IsNullOrWhiteSpace(roomId)) return;
        long now = Environment.TickCount64;
        if (now - Volatile.Read(ref _lastSync) < 120) return;
        if (Interlocked.CompareExchange(ref _inFlight, 1, 0) != 0) return;
        Volatile.Write(ref _lastSync, now);

        var payload = new
        {
            room = roomId,
            sender = SenderId,
            actors = liveActors.Select(a => new { id = a.Id, name = a.Name, team = a.Team, hp = a.Hp, x = a.X, y = a.Y, z = a.Z }).ToArray()
        };
        string json = JsonSerializer.Serialize(payload);
        _ = Task.Run(async () =>
        {
            try
            {
                using var content = new StringContent(json, Encoding.UTF8, "application/json");
                using var resp = await Http.PostAsync(RelayUrl + "/sync", content).ConfigureAwait(false);
                if (!resp.IsSuccessStatusCode) return;
                string body = await resp.Content.ReadAsStringAsync().ConfigureAwait(false);
                using var doc = JsonDocument.Parse(body);
                if (!doc.RootElement.TryGetProperty("peers", out var arr) || arr.ValueKind != JsonValueKind.Array) return;
                var list = new List<PeerActor>();
                foreach (var el in arr.EnumerateArray())
                {
                    list.Add(new PeerActor
                    {
                        Id = el.TryGetProperty("id", out var idv) ? (idv.GetString() ?? "") : "",
                        Name = el.TryGetProperty("name", out var nm) ? (nm.GetString() ?? "") : "",
                        Team = el.TryGetProperty("team", out var tm) && tm.ValueKind == JsonValueKind.Number ? tm.GetInt32() : null,
                        Hp = el.TryGetProperty("hp", out var hp) && hp.ValueKind == JsonValueKind.Number ? hp.GetInt32() : 100,
                        X = el.TryGetProperty("x", out var xv) ? (float)xv.GetDouble() : 0f,
                        Y = el.TryGetProperty("y", out var yv) ? (float)yv.GetDouble() : 0f,
                        Z = el.TryGetProperty("z", out var zv) ? (float)zv.GetDouble() : 0f,
                        AgeMs = el.TryGetProperty("ageMs", out var ag) && ag.ValueKind == JsonValueKind.Number ? ag.GetInt32() : 0
                    });
                }
                lock (LockObj) _peers = list;
            }
            catch { }
            finally { Volatile.Write(ref _inFlight, 0); }
        });
    }
}
