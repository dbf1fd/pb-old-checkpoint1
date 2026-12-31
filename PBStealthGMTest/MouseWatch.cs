using System.Runtime.InteropServices;

namespace PBStealth;

/// <summary>
/// Live state of the five mouse buttons from physical input. A low-level mouse
/// hook tracks all five and ignores injected events, so macro clicks do not
/// masquerade as the user holding the bind key (for example swap key = LMB).
/// The hook is passive: it never consumes or alters an event.
/// </summary>
internal static class MouseWatch
{
    const int WH_MOUSE_LL = 14;
    const int WM_LBUTTONDOWN = 0x0201, WM_LBUTTONUP = 0x0202;
    const int WM_RBUTTONDOWN = 0x0204, WM_RBUTTONUP = 0x0205;
    const int WM_MBUTTONDOWN = 0x0207, WM_MBUTTONUP = 0x0208;
    const int WM_XBUTTONDOWN = 0x020B, WM_XBUTTONUP = 0x020C;

    delegate IntPtr HookProc(int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("user32.dll", SetLastError = true)]
    static extern IntPtr SetWindowsHookEx(int idHook, HookProc lpfn, IntPtr hMod, uint dwThreadId);

    [DllImport("user32.dll")]
    static extern bool UnhookWindowsHookEx(IntPtr hhk);

    [DllImport("user32.dll")]
    static extern IntPtr CallNextHookEx(IntPtr hhk, int nCode, IntPtr wParam, IntPtr lParam);

    [DllImport("kernel32.dll")]
    static extern IntPtr GetModuleHandle(string lpModuleName);

    [DllImport("user32.dll")]
    static extern int GetMessage(out MSG lpMsg, IntPtr hWnd, uint wMsgFilterMin, uint wMsgFilterMax);

    [DllImport("user32.dll")]
    static extern bool TranslateMessage(ref MSG lpMsg);

    [DllImport("user32.dll")]
    static extern IntPtr DispatchMessage(ref MSG lpMsg);

    [StructLayout(LayoutKind.Sequential)]
    struct MSG { public IntPtr hwnd; public uint message; public IntPtr wParam; public IntPtr lParam; public uint time; public int x; public int y; }

    // index: 0 = left, 1 = right, 2 = middle, 3 = X1, 4 = X2
    static readonly bool[] _down = new bool[5];
    static HookProc _proc;             // keep the delegate alive
    static bool _started;

    /// <summary>vk 0x01..0x06 -> button index; -1 when not a mouse button.</summary>
    public static int IndexForVk(int vk) => vk switch
    {
        0x01 => 0, 0x02 => 1, 0x04 => 2, 0x05 => 3, 0x06 => 4, _ => -1,
    };

    public static bool IsDown(int index) =>
        index >= 0 && index < _down.Length && Volatile.Read(ref _down[index]);

    public static void Start()
    {
        if (_started) return;
        _started = true;
        var t = new Thread(() =>
        {
            _proc = Hook;
            _handle = SetWindowsHookEx(WH_MOUSE_LL, _proc, GetModuleHandle(null), 0);
            if (_handle == IntPtr.Zero)
                Program.Log("mouse hook: install failed, err " + Marshal.GetLastWin32Error());
            else
                Program.Log("mouse hook: physical buttons tracked");
            while (GetMessage(out var msg, IntPtr.Zero, 0, 0) > 0)
            {
                TranslateMessage(ref msg);
                DispatchMessage(ref msg);
            }
        })
        { IsBackground = true, Name = "pbs-mouse" };
        t.SetApartmentState(ApartmentState.STA);
        t.Start();
    }

    static IntPtr _handle;

    static IntPtr Hook(int nCode, IntPtr wParam, IntPtr lParam)
    {
        if (nCode >= 0)
        {
            /* MSLLHOOKSTRUCT.flags @ offset 12; bit 0 = LLMHF_INJECTED */
            if ((Marshal.ReadInt32(lParam, 12) & 0x01) != 0)
                return CallNextHookEx(_handle, nCode, wParam, lParam);
            int msg = (int)wParam;
            switch (msg)
            {
                case WM_LBUTTONDOWN: _down[0] = true; break;
                case WM_LBUTTONUP: _down[0] = false; break;
                case WM_RBUTTONDOWN: _down[1] = true; break;
                case WM_RBUTTONUP: _down[1] = false; break;
                case WM_MBUTTONDOWN: _down[2] = true; break;
                case WM_MBUTTONUP: _down[2] = false; break;
                case WM_XBUTTONDOWN:
                {
                    int btn = (int)((long)Marshal.ReadInt32(lParam, 8) >> 16);
                    _down[btn == 1 ? 3 : 4] = true;
                    break;
                }
                case WM_XBUTTONUP:
                {
                    int btn = (int)((long)Marshal.ReadInt32(lParam, 8) >> 16);
                    _down[btn == 1 ? 3 : 4] = false;
                    break;
                }
            }
        }
        return CallNextHookEx(_handle, nCode, wParam, lParam);
    }
}
