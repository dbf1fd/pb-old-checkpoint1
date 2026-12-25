using System.Diagnostics;
using System.Runtime.InteropServices;

namespace PBExternalDMA;

public static class InputSender
{
    [StructLayout(LayoutKind.Sequential)]
    struct MOUSEINPUT
    {
        public int dx;
        public int dy;
        public uint mouseData;
        public uint dwFlags;
        public uint time;
        public IntPtr dwExtraInfo;
    }

    [StructLayout(LayoutKind.Sequential)]
    struct INPUT
    {
        public uint type;
        public MOUSEINPUT mi;
    }

    [DllImport("user32.dll", SetLastError = true)]
    static extern uint SendInput(uint nInputs, INPUT[] pInputs, int cbSize);

    [DllImport("user32.dll")]
    static extern short GetAsyncKeyState(int vKey);

    [DllImport("user32.dll")]
    static extern IntPtr GetForegroundWindow();

    [DllImport("user32.dll")]
    static extern uint GetWindowThreadProcessId(IntPtr hWnd, out uint lpdwProcessId);

    [StructLayout(LayoutKind.Sequential)]
    struct RECT { public int Left, Top, Right, Bottom; }

    [StructLayout(LayoutKind.Sequential)]
    struct POINT { public int X, Y; }

    delegate bool EnumChildProc(IntPtr hWnd, IntPtr lParam);

    [DllImport("user32.dll")]
    static extern bool EnumChildWindows(IntPtr hWndParent, EnumChildProc lpEnumFunc, IntPtr lParam);

    [DllImport("user32.dll", CharSet = CharSet.Auto)]
    static extern int GetClassName(IntPtr hWnd, System.Text.StringBuilder lpClassName, int nMaxCount);

    [DllImport("user32.dll")]
    static extern bool GetWindowRect(IntPtr hWnd, out RECT lpRect);

    [DllImport("user32.dll")]
    static extern bool GetClientRect(IntPtr hWnd, out RECT lpRect);

    [DllImport("user32.dll")]
    static extern bool ClientToScreen(IntPtr hWnd, ref POINT lpPoint);

    const uint INPUT_MOUSE = 0;
    const uint MOUSEEVENTF_MOVE = 0x0001;

    static readonly int InputSize = Marshal.SizeOf<INPUT>();

    public static bool IsKeyDown(string name)
    {
        int vk = Vk(name);
        return vk != 0 && (GetAsyncKeyState(vk) & 0x8000) != 0;
    }

    public static int Vk(string name)
    {
        if (string.IsNullOrWhiteSpace(name)) return 0;
        switch (name.Trim().ToLowerInvariant())
        {
            case "none": case "off": return 0;
            case "lbutton": return 0x01;
            case "rbutton": return 0x02;
            case "mbutton": return 0x04;
            case "shift": return 0x10;
            case "control": case "ctrl": return 0x11;
            case "alt": return 0x12;
            case "space": return 0x20;
            case "tab": return 0x09;
            case "insert": return 0x2D;
            case "delete": return 0x2E;
            case "end": return 0x23;
            case "home": return 0x24;
            case "f1": case "f2": case "f3": case "f4": case "f5": case "f6":
            case "f7": case "f8": case "f9": case "f10": case "f11": case "f12":
                return 0x6F + int.Parse(name.Substring(1));
            default:
                if (name.Length == 1)
                {
                    char c = char.ToUpperInvariant(name[0]);
                    if (c >= 'A' && c <= 'Z') return c;
                    if (c >= '0' && c <= '9') return c;
                }
                return 0;
        }
    }

    public static void MoveRelative(int dx, int dy)
    {
        if (dx == 0 && dy == 0) return;
        var inp = new INPUT[1];
        inp[0].type = INPUT_MOUSE;
        inp[0].mi.dx = dx;
        inp[0].mi.dy = dy;
        inp[0].mi.dwFlags = MOUSEEVENTF_MOVE;
        SendInput(1, inp, InputSize);
    }

    public static bool TryGetForegroundClientRect(string processName, out Rectangle rect)
    {
        rect = Rectangle.Empty;
        try
        {
            IntPtr h = GetForegroundWindow();
            if (h == IntPtr.Zero) return false;
            GetWindowThreadProcessId(h, out uint pid);
            if (pid == 0) return false;
            using var p = Process.GetProcessById((int)pid);
            string want = (processName ?? "").Trim();
            if (want.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) want = want[..^4];
            if (!string.Equals(p.ProcessName, want, StringComparison.OrdinalIgnoreCase)) return false;
            // Prefer Chrome/Brave content child HWND (excludes tab/address bar in windowed mode)
            Rectangle bestChild = Rectangle.Empty;
            var clsBuf = new System.Text.StringBuilder(128);
            EnumChildWindows(h, (ch, _) =>
            {
                clsBuf.Clear();
                GetClassName(ch, clsBuf, clsBuf.Capacity);
                string cls = clsBuf.ToString();
                if (cls == "Chrome_RenderWidgetHostHWND" || cls == "Intermediate D3D Window")
                {
                    if (GetWindowRect(ch, out RECT cwr))
                    {
                        int cw = cwr.Right - cwr.Left, chh = cwr.Bottom - cwr.Top;
                        if (cw >= 300 && chh >= 200 && cw * chh > bestChild.Width * bestChild.Height)
                            bestChild = new Rectangle(cwr.Left, cwr.Top, cw, chh);
                    }
                }
                return true;
            }, IntPtr.Zero);
            if (!bestChild.IsEmpty)
            {
                rect = bestChild;
                return true;
            }
            if (!GetClientRect(h, out RECT rc)) return false;
            int w = rc.Right - rc.Left, ht = rc.Bottom - rc.Top;
            if (w < 200 || ht < 200) return false;
            var pt = new POINT { X = rc.Left, Y = rc.Top };
            if (!ClientToScreen(h, ref pt)) return false;
            rect = new Rectangle(pt.X, pt.Y, w, ht);
            return true;
        }
        catch { return false; }
    }

    public static bool IsForegroundProcess(string processName)
    {
        try
        {
            IntPtr h = GetForegroundWindow();
            if (h == IntPtr.Zero) return false;
            GetWindowThreadProcessId(h, out uint pid);
            if (pid == 0) return false;
            using var p = Process.GetProcessById((int)pid);
            string want = (processName ?? "").Trim();
            if (want.EndsWith(".exe", StringComparison.OrdinalIgnoreCase)) want = want[..^4];
            return string.Equals(p.ProcessName, want, StringComparison.OrdinalIgnoreCase);
        }
        catch { return false; }
    }
}
