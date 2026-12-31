using System.Drawing;
using PBStealth.Api;

namespace Example;

public sealed class ExamplePlugin : IPlugin
{
    public string Name => "ExampleOverlay";

    public void Initialize(IHost host)
    {
        host.Log("ExamplePlugin initialized; F8 settings, Insert overlay, F9 aim, F10 panic, End quit");
    }

    public void OnFrame(IHost host)
    {
        var s = host.Snapshot;
        if (!s.Ok) return;

        float cx = s.Sx(s.W / 2f);
        float cy = s.Sy(s.H / 2f);

        host.Overlay.Text(s.Sx(12), s.Sy(36), "plugin: alive", Color.Cyan, 12);
        host.Overlay.Circle(cx, cy, 70, Color.FromArgb(120, 0, 255, 255), 1.5f);
    }

    public void Dispose() { }
}
