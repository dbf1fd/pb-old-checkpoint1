#include "browser.hpp"

#include <winsock2.h>
#include <ws2tcpip.h>

#include <windows.h>
#include <tlhelp32.h>

#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <vector>

#include "json.hpp"
#include "ws.hpp"

namespace pbs {
namespace {

std::wstring widen(const std::string& s) {
    if (s.empty()) return {};
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), nullptr, 0);
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), w.data(), n);
    return w;
}

std::string narrow(const std::wstring& w) {
    if (w.empty()) return {};
    int n = WideCharToMultiByte(CP_UTF8, 0, w.data(), int(w.size()), nullptr, 0, nullptr, nullptr);
    std::string s(n, '\0');
    WideCharToMultiByte(CP_UTF8, 0, w.data(), int(w.size()), s.data(), n, nullptr, nullptr);
    return s;
}

struct ViewHit {
    HWND hwnd = nullptr;
    int ox = 0, oy = 0;
    double scale = 1;
    int score = INT32_MAX;
};

// Fast, bounded TCP probe. WinHTTP can sit in its connect retry loop for a
// closed port, so gate the HTTP call behind this.
bool TcpOpen(const char* host, uint16_t port, int timeoutMs) {
    static bool wsa = [] {
        WSADATA d{};
        return WSAStartup(MAKEWORD(2, 2), &d) == 0;
    }();
    if (!wsa) return false;

    SOCKET s = socket(AF_INET, SOCK_STREAM, IPPROTO_TCP);
    if (s == INVALID_SOCKET) return false;

    u_long nonblocking = 1;
    ioctlsocket(s, FIONBIO, &nonblocking);

    sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons(port);
    inet_pton(AF_INET, host, &addr.sin_addr);

    bool ok = false;
    if (connect(s, reinterpret_cast<sockaddr*>(&addr), sizeof addr) == 0) ok = true;
    else if (WSAGetLastError() == WSAEWOULDBLOCK) {
        fd_set wr, ex;
        FD_ZERO(&wr);
        FD_ZERO(&ex);
        FD_SET(s, &wr);
        FD_SET(s, &ex);
        timeval tv{timeoutMs / 1000, (timeoutMs % 1000) * 1000};
        int r = select(0, nullptr, &wr, &ex, &tv);
        ok = r > 0 && FD_ISSET(s, &wr);
    }
    closesocket(s);
    return ok;
}

} // namespace

std::string DefaultProfileDir() {
    char buf[MAX_PATH]{};
    DWORD n = GetEnvironmentVariableA("TEMP", buf, MAX_PATH);
    std::string base = n ? std::string(buf, n) : "C:\\Windows\\Temp";
    return base + "\\pbstealth-profile";
}

bool FindBrowser(std::string& out) {
    const char* candidates[] = {
        "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
        "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
        "C:\\Program Files\\BraveSoftware\\Brave-Browser\\Application\\brave.exe",
        "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
        "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
    };
    for (auto* c : candidates) {
        if (GetFileAttributesA(c) != INVALID_FILE_ATTRIBUTES) { out = c; return true; }
    }
    return false;
}

bool LaunchBrowser(const BrowserOpts& o, std::string* err) {
    std::string exe = o.browserPath;
    if (exe.empty() && !FindBrowser(exe)) {
        if (err) *err = "no browser found (use --browser)";
        return false;
    }
    std::string profile = o.profile.empty() ? DefaultProfileDir() : o.profile;
    CreateDirectoryA(profile.c_str(), nullptr);

    std::string ua = o.ua.empty()
        ? "Mozilla/5.0 (Linux; Android 14; SM-S918B) AppleWebKit/537.36 (KHTML, like Gecko) "
          "Chrome/124.0.0.0 Mobile Safari/537.36"
        : o.ua;

    std::string args = "--remote-debugging-port=" + std::to_string(o.port) +
                       " --remote-allow-origins=* --user-data-dir=\"" + profile + "\"" +
                       " --no-first-run --no-default-browser-check"
                       " --disable-blink-features=AutomationControlled";
    if (o.mobile) args += " --touch-events=enabled --user-agent=\"" + ua + "\"";
    args += " --new-window about:blank";

    std::wstring cmd = L"\"" + widen(exe) + L"\" " + widen(args);
    STARTUPINFOW si{};
    si.cb = sizeof si;
    PROCESS_INFORMATION pi{};
    if (!CreateProcessW(nullptr, cmd.data(), nullptr, nullptr, FALSE, 0, nullptr, nullptr, &si, &pi)) {
        if (err) *err = "CreateProcess failed (" + std::to_string(GetLastError()) + ")";
        return false;
    }
    CloseHandle(pi.hThread);
    CloseHandle(pi.hProcess);
    return true;
}

bool WaitForCdp(int port, int timeoutMs) {
    auto deadline = GetTickCount64() + DWORD(timeoutMs);
    for (;;) {
        bool open = TcpOpen("127.0.0.1", uint16_t(port), 250);
        if (open) {
            std::string body, err;
            if (HttpGet("127.0.0.1", uint16_t(port), "/json/version", body, &err) && !body.empty())
                return true;
        }
        if (GetTickCount64() >= deadline) return false;
        Sleep(250);
    }
}

bool GetPageWsPath(int port, std::string& path, std::string* err) {
    std::string body;
    if (!HttpGet("127.0.0.1", uint16_t(port), "/json/list", body, err)) return false;

    mj::Value root;
    if (!mj::parse(body, root, err) || root.kind != mj::Value::Arr) {
        if (err) *err = "bad /json/list";
        return false;
    }
    const std::string* fallback = nullptr;
    for (auto& t : root.arr) {
        auto* type = t.get("type");
        auto* ws = t.get("webSocketDebuggerUrl");
        if (!ws || ws->kind != mj::Value::Str) continue;
        if (type && type->kind == mj::Value::Str && type->str == "page") {
            std::string url = ws->str;
            auto pos = url.find("/devtools/");
            path = pos == std::string::npos ? url : url.substr(pos);
            return true;
        }
        if (!fallback) {
            static std::string keep;
            keep = ws->str;
            fallback = &keep;
        }
    }
    if (fallback) {
        auto pos = fallback->find("/devtools/");
        path = pos == std::string::npos ? *fallback : fallback->substr(pos);
        return true;
    }
    if (err) *err = "no page target";
    return false;
}

namespace {
struct SearchCtx {
    const Frame* f;
    ViewHit best;
};

BOOL CALLBACK FindViewProc(HWND hwnd, LPARAM lp) {
    auto* ctx = reinterpret_cast<SearchCtx*>(lp);
    if (!IsWindowVisible(hwnd)) return TRUE;

    wchar_t cls[128]{};
    GetClassNameW(hwnd, cls, 128);
    std::wstring classW(cls);
    std::string classA = narrow(classW);
    if (classA != "Chrome_WidgetWin_1" && classA.find("MozillaWindowClass") == std::string::npos)
        return TRUE;

    RECT rc{};
    if (!GetClientRect(hwnd, &rc)) return TRUE;
    int cw = rc.right - rc.left, ch = rc.bottom - rc.top;
    if (cw < 64 || ch < 64) return TRUE;

    double scale = double(cw) / double(ctx->f->w > 0 ? ctx->f->w : 1);
    if (scale < 0.2 || scale > 6.0) return TRUE;
    if (std::fabs(scale - (ctx->f->dpr > 0 ? ctx->f->dpr : 1.0)) > 0.35) return TRUE;

    POINT origin{0, 0};
    ClientToScreen(hwnd, &origin);
    int contentH = int(std::lround(ctx->f->h * scale));
    int topOffset = ch - contentH;
    if (topOffset < 0 || topOffset > 200) return TRUE;

    int score = std::abs(topOffset - 80);  // Chrome tab strip + URL bar is ~80 px
    if (score < ctx->best.score) {
        ctx->best.hwnd = hwnd;
        ctx->best.ox = origin.x;
        ctx->best.oy = origin.y + topOffset;
        ctx->best.scale = scale;
        ctx->best.score = score;
    }
    return TRUE;
}
} // namespace

bool FindGameViewport(const Frame& f, int& ox, int& oy, double& scale) {
    if (f.w <= 0 || f.h <= 0) return false;
    SearchCtx ctx{&f, {}};
    EnumWindows(FindViewProc, reinterpret_cast<LPARAM>(&ctx));
    if (!ctx.best.hwnd) return false;
    ox = ctx.best.ox;
    oy = ctx.best.oy;
    scale = ctx.best.scale;
    return true;
}

} // namespace pbs
