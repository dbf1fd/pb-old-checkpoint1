using System.Drawing;
using System.Reflection;
using PBStealth.Api;

namespace PBStealth;

public sealed class FrameOverlay : IOverlay
{
    public readonly List<Shape> Shapes = new();

    public void Line(float x1, float y1, float x2, float y2, Color color, float width = 1f)
        => Shapes.Add(new Shape { Kind = ShapeKind.Line, X = x1, Y = y1, X2 = x2, Y2 = y2, Color = color, Width = width });

    public void Rect(float x, float y, float w, float h, Color color, float width = 1f, bool fill = false)
        => Shapes.Add(new Shape { Kind = ShapeKind.Rect, X = x, Y = y, W = w, H = h, Color = color, Width = width, Fill = fill });

    public void Circle(float cx, float cy, float r, Color color, float width = 1f, bool fill = false)
        => Shapes.Add(new Shape { Kind = ShapeKind.Circle, X = cx, Y = cy, R = r, Color = color, Width = width, Fill = fill });

    public void Text(float x, float y, string text, Color color, float size = 12f)
        => Shapes.Add(new Shape { Kind = ShapeKind.Text, X = x, Y = y, Text = text, Color = color, Size = size });

    public void Bar(float x, float y, float w, float h, float percent, Color color)
        => Shapes.Add(new Shape { Kind = ShapeKind.Bar, X = x, Y = y, W = w, H = h, Pct = percent, Color = color });
}

public sealed class Host : IHost
{
    readonly Func<string, string> _eval;
    public Snapshot Snapshot { get; set; }
    public IOverlay Overlay { get; }
    public IInput Input { get; }
    public IReadOnlyDictionary<string, string> Config { get; }
    readonly Action<string> _log;

    public Host(Func<string, string> eval, IOverlay overlay, IInput input,
                IReadOnlyDictionary<string, string> config, Action<string> log)
    {
        _eval = eval;
        Overlay = overlay;
        Input = input;
        Config = config;
        _log = log;
    }

    public void Log(string message) => _log("[plugin] " + message);
    public string Eval(string js)
    {
        try { return _eval(js); }
        catch (Exception e) { _log("[plugin] eval failed: " + e.Message); return null; }
    }
}

public sealed class PluginManager
{
    readonly List<IPlugin> _plugins = new();
    readonly Action<string> _log;

    public IReadOnlyList<IPlugin> Plugins => _plugins;

    public PluginManager(Action<string> log) { _log = log; }

    public void LoadAll(string dir)
    {
        if (!Directory.Exists(dir))
        {
            Directory.CreateDirectory(dir);
            return;
        }
        foreach (var path in Directory.GetFiles(dir, "*.dll", SearchOption.TopDirectoryOnly))
        {
            try
            {
                var asm = Assembly.LoadFrom(path);
                foreach (var t in asm.GetTypes())
                {
                    if (!typeof(IPlugin).IsAssignableFrom(t) || t.IsAbstract || t.IsInterface) continue;
                    if (Activator.CreateInstance(t) is not IPlugin p) continue;
                    _plugins.Add(p);
                    _log($"plugin loaded: {p.Name} ({Path.GetFileName(path)})");
                }
            }
            catch (Exception e)
            {
                _log($"plugin failed {Path.GetFileName(path)}: {e.Message}");
            }
        }
    }

    public void Init(Host host)
    {
        foreach (var p in _plugins)
        {
            try { p.Initialize(host); }
            catch (Exception e) { _log($"plugin init failed {p.Name}: {e.Message}"); }
        }
    }

    public void Frame(Host host)
    {
        foreach (var p in _plugins)
        {
            try { p.OnFrame(host); }
            catch (Exception e) { _log($"plugin frame failed {p.Name}: {e.Message}"); }
        }
    }

    public void Dispose()
    {
        foreach (var p in _plugins)
        {
            try { p.Dispose(); } catch { }
        }
        _plugins.Clear();
    }
}
