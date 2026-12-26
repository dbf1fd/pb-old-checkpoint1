using System.Runtime.InteropServices;
using System.Text;

namespace PBStealth;

/// <summary>
/// CDP transport over WinHTTP's native WebSocket API (Win8+). Chosen over
/// ClientWebSocket so the whole stack stays on winhttp.dll like the reference.
/// </summary>
internal sealed class WinHttpWs : IDisposable
{
    const int AccessNoProxy = 1;
    const int OptionUpgradeWebSocket = 114;

    // WINHTTP_WEB_SOCKET_BUFFER_TYPE
    const int BufferBinaryMessage = 0;
    const int BufferBinaryFragment = 1;
    const int BufferUtf8Message = 2;
    const int BufferUtf8Fragment = 3;
    const int BufferClose = 4;

    IntPtr _session, _connect, _socket;
    bool _dead;

    [DllImport("winhttp.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    static extern IntPtr WinHttpOpen(string agent, int accessType, string proxy, string bypass, int flags);

    [DllImport("winhttp.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    static extern IntPtr WinHttpConnect(IntPtr session, string server, ushort port, int reserved);

    [DllImport("winhttp.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    static extern IntPtr WinHttpOpenRequest(IntPtr connect, string verb, string path, string version,
        string referer, IntPtr acceptTypes, int flags);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern bool WinHttpSetOption(IntPtr handle, int option, IntPtr buffer, int bufferLength);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern bool WinHttpSetTimeouts(IntPtr handle, int resolve, int connect, int send, int receive);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern bool WinHttpSendRequest(IntPtr request, IntPtr headers, int headersLength,
        IntPtr optional, int optionalLength, int totalLength, IntPtr context);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern bool WinHttpReceiveResponse(IntPtr request, IntPtr reserved);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern IntPtr WinHttpWebSocketCompleteUpgrade(IntPtr request, IntPtr context);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern uint WinHttpWebSocketSend(IntPtr socket, int bufferType, byte[] buffer, int bufferLength);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern uint WinHttpWebSocketReceive(IntPtr socket, byte[] buffer, int bufferLength,
        out int bytesRead, out int bufferType);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern uint WinHttpWebSocketClose(IntPtr socket, ushort status, byte[] reason, int length);

    [DllImport("winhttp.dll", SetLastError = true)]
    static extern bool WinHttpCloseHandle(IntPtr handle);

    public bool Connect(string host, int port, string path, out string error)
    {
        error = "";
        _session = WinHttpOpen("PBStealth/2.0", AccessNoProxy, null, null, 0);
        if (_session == IntPtr.Zero) { error = "WinHttpOpen " + Marshal.GetLastWin32Error(); return false; }
        WinHttpSetTimeouts(_session, 2000, 2000, 3000, 6000);

        _connect = WinHttpConnect(_session, host, (ushort)port, 0);
        if (_connect == IntPtr.Zero) { error = "WinHttpConnect " + Marshal.GetLastWin32Error(); return false; }

        IntPtr request = WinHttpOpenRequest(_connect, "GET", path, null, null, IntPtr.Zero, 0);
        if (request == IntPtr.Zero) { error = "WinHttpOpenRequest " + Marshal.GetLastWin32Error(); return false; }

        if (!WinHttpSetOption(request, OptionUpgradeWebSocket, IntPtr.Zero, 0))
        {
            error = "upgrade option " + Marshal.GetLastWin32Error();
            WinHttpCloseHandle(request);
            return false;
        }
        if (!WinHttpSendRequest(request, IntPtr.Zero, 0, IntPtr.Zero, 0, 0, IntPtr.Zero) ||
            !WinHttpReceiveResponse(request, IntPtr.Zero))
        {
            error = "handshake " + Marshal.GetLastWin32Error();
            WinHttpCloseHandle(request);
            return false;
        }

        _socket = WinHttpWebSocketCompleteUpgrade(request, IntPtr.Zero);
        WinHttpCloseHandle(request);
        if (_socket == IntPtr.Zero) { error = "CompleteUpgrade " + Marshal.GetLastWin32Error(); return false; }
        return true;
    }

    public bool Send(string text)
    {
        if (_socket == IntPtr.Zero || _dead) return false;
        byte[] bytes = Encoding.UTF8.GetBytes(text);
        uint rc = WinHttpWebSocketSend(_socket, BufferUtf8Message, bytes, bytes.Length);
        if (rc != 0) _dead = true;
        return rc == 0;
    }

    /// <summary>Blocking receive of one logical text message.</summary>
    public bool Receive(out string message, out string error)
    {
        message = "";
        error = "";
        if (_socket == IntPtr.Zero) { error = "closed"; return false; }

        var buffer = new byte[64 * 1024];
        var sb = new StringBuilder();
        while (true)
        {
            uint rc = WinHttpWebSocketReceive(_socket, buffer, buffer.Length, out int read, out int type);
            if (rc != 0)
            {
                error = "receive " + rc;
                _dead = true;
                return false;
            }
            switch (type)
            {
                case BufferUtf8Fragment:
                case BufferBinaryFragment:
                    sb.Append(Encoding.UTF8.GetString(buffer, 0, read));
                    break;
                case BufferUtf8Message:
                case BufferBinaryMessage:
                    sb.Append(Encoding.UTF8.GetString(buffer, 0, read));
                    message = sb.ToString();
                    return true;
                case BufferClose:
                    error = "socket closed";
                    _dead = true;
                    return false;
                default:
                    error = "unexpected buffer type " + type;
                    _dead = true;
                    return false;
            }
        }
    }

    public void Dispose()
    {
        _dead = true;
        if (_socket != IntPtr.Zero)
        {
            WinHttpWebSocketClose(_socket, 1000, Array.Empty<byte>(), 0);
            WinHttpCloseHandle(_socket);
            _socket = IntPtr.Zero;
        }
        if (_connect != IntPtr.Zero) { WinHttpCloseHandle(_connect); _connect = IntPtr.Zero; }
        if (_session != IntPtr.Zero) { WinHttpCloseHandle(_session); _session = IntPtr.Zero; }
    }
}
