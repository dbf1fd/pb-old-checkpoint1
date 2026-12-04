#include <windows.h>
#include <shellapi.h>
#include <shellscalingapi.h>

#include <atomic>
#include <chrono>
#include <cstdarg>
#include <cstdio>
#include <string>
#include <thread>
#include <vector>

#include "aim.hpp"
#include "browser.hpp"
#include "cdp.hpp"
#include "frame.hpp"
#include "inject_js.hpp"
#include "json.hpp"
#include "license.hpp"
#include "overlay.hpp"
#include "input.hpp"
#include "vmm.hpp"

#pragma comment(lib, "shell32.lib")
#pragma comment(lib, "shcore.lib")

namespace {

struct Options {
    pbs::BrowserOpts browser;
    pbs::AimConfig aim;
    bool strictLicense = false;
    bool mintLicense = false;
    bool noInject = false;
};

std::wstring Widen(const std::string& s) {
    if (s.empty()) return {};
    int n = MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), nullptr, 0);
    std::wstring w(n, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), int(s.size()), w.data(), n);
    return w;
}

std::string Narrow(const wchar_t* w) {
    if (!w) return {};
    int n = WideCharToMultiByte(CP_UTF8, 0, w, -1, nullptr, 0, nullptr, nullptr);
    if (n <= 1) return {};
    std::string s(size_t(n - 1), '\0');
    WideCharToMultiByte(CP_UTF8, 0, w, -1, s.data(), n - 1, nullptr, nullptr);
    return s;
}

std::string ExeDir() {
    char path[MAX_PATH]{};
    GetModuleFileNameA(nullptr, path, MAX_PATH);
    std::string p = path;
    auto pos = p.find_last_of("\\/");
    return pos == std::string::npos ? "." : p.substr(0, pos);
}

void Log(const char* fmt, ...) {
    char line[1024];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(line, sizeof line, fmt, ap);
    va_end(ap);

    SYSTEMTIME st;
    GetLocalTime(&st);
    char stamp[32];
    snprintf(stamp, sizeof stamp, "[%02d:%02d:%02d]", st.wHour, st.wMinute, st.wSecond);

    OutputDebugStringA((std::string(stamp) + " " + line + "\n").c_str());
    std::string file = ExeDir() + "\\shootingpoint_runtime.log";
    FILE* f = nullptr;
    if (fopen_s(&f, file.c_str(), "a") == 0 && f) {
        fprintf(f, "%s %s\n", stamp, line);
        fclose(f);
    }
}

Options ParseArgs() {
    Options o;
    int argc = 0;
    LPWSTR* argv = CommandLineToArgvW(GetCommandLineW(), &argc);
    if (!argv) return o;
    for (int i = 1; i < argc; i++) {
        std::string a = Narrow(argv[i]);
        auto next = [&](std::string& dst) { if (i + 1 < argc) dst = Narrow(argv[++i]); };
        std::string val;
        if (a == "--url") next(o.browser.url);
        else if (a == "--port") { next(val); if (!val.empty()) o.browser.port = std::atoi(val.c_str()); }
        else if (a == "--profile") next(o.browser.profile);
        else if (a == "--browser") next(o.browser.browserPath);
        else if (a == "--ua") next(o.browser.ua);
        else if (a == "--mobile") o.browser.mobile = true;
        else if (a == "--attach") o.browser.attach = true;
        else if (a == "--no-inject") o.noInject = true;
        else if (a == "--strict-license") o.strictLicense = true;
        else if (a == "--mint-license") o.mintLicense = true;
        else if (a == "--aim") {
            next(val);
            o.aim.enabled = (val == "on" || val == "1" || val == "sendinput");
            if (val == "off") o.aim.enabled = false;
        } else if (a == "--aim-gain") { next(val); if (!val.empty()) o.aim.gain = std::atof(val.c_str()); }
        else if (a == "--aim-hold-rmb") o.aim.holdRmb = true;
    }
    LocalFree(argv);
    return o;
}

// Runtime command channel: writes go through the same Symbol state the page already polls.
bool SetAimState(pbs::Cdp& cdp, bool on) {
    std::string expr =
        "(function(){var s=globalThis[Symbol.for('sffx.state')];if(!s)return 'no-state';"
        "s.aimOn=" + std::string(on ? "true" : "false") + ";return 'ok';})()";
    std::string out, err;
    if (!cdp.Eval(expr, out, &err, 1500)) return false;
    return out == "ok";
}

void HandleConsoleEvent(const pbs::CdpEvent& ev, pbs::FrameStore& store, std::atomic<int>& frameCount) {
    if (ev.method != "Runtime.consoleAPICalled") return;
    const auto* args = ev.params.get("args");
    if (!args || args->kind != mj::Value::Arr || args->arr.size() < 2) return;
    const auto& tag = args->arr[0];
    const auto& payload = args->arr[1];
    if (tag.kind != mj::Value::Str || tag.str != "sffx.frame") return;
    if (payload.kind != mj::Value::Str) return;

    mj::Value v;
    if (!mj::parse(payload.str, v)) return;
    pbs::Frame f;
    if (!pbs::ParseFrame(v, f)) return;
    store.Set(f);
    frameCount++;
}

} // namespace

int WINAPI wWinMain(HINSTANCE inst, HINSTANCE, PWSTR, int) {
    SetProcessDpiAwarenessContext(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2);
    SetPriorityClass(GetCurrentProcess(), ABOVE_NORMAL_PRIORITY_CLASS);

    Options opt = ParseArgs();
    std::string exeDir = ExeDir();
    std::string licensePath = exeDir + "\\license.dat";

    if (opt.mintLicense) {
        std::string err;
        bool ok = pbs::MintLicense(licensePath, &err);
        Log("mint-license: %s %s", ok ? "ok" : "failed", err.c_str());
        MessageBoxA(nullptr, ok ? "license.dat written for this machine" : err.c_str(),
                    "shootingpoint_runtime", MB_OK | (ok ? MB_ICONINFORMATION : MB_ICONERROR));
        return ok ? 0 : 1;
    }

    {
        std::string err;
        if (!pbs::VerifyLicense(licensePath, &err)) {
            if (opt.strictLicense) {
                Log("license: %s", err.c_str());
                MessageBoxA(nullptr, ("License check failed:\n\n" + err +
                                      "\n\nRun with --mint-license to bind this machine.")
                                         .c_str(),
                            "shootingpoint_runtime", MB_OK | MB_ICONERROR);
                return 2;
            }
            Log("license: trial mode (%s)", err.c_str());
        } else {
            Log("license: ok (%s)", pbs::MachineId().c_str());
        }
    }

    Log("dma: %s", pbs::DmaStatus());
    Log("aim: %s gain=%.2f", opt.aim.enabled ? "on" : "off", opt.aim.gain);

    if (!opt.browser.attach) {
        std::string err;
        if (!pbs::LaunchBrowser(opt.browser, &err)) {
            Log("browser launch failed: %s", err.c_str());
            return 3;
        }
        Log("browser: launched (port %d)", opt.browser.port);
    }

    Log("cdp: waiting for port %d", opt.browser.port);
    if (!pbs::WaitForCdp(opt.browser.port, 20000)) {
        Log("cdp: port %d never opened", opt.browser.port);
        return 4;
    }
    Log("cdp: port open");

    std::string wsPath, err;
    if (!pbs::GetPageWsPath(opt.browser.port, wsPath, &err)) {
        Log("cdp: %s", err.c_str());
        return 5;
    }

    pbs::Cdp cdp;
    pbs::FrameStore store;
    std::atomic<int> frameCount{0};

    cdp.OnEvent([&](const pbs::CdpEvent& ev) { HandleConsoleEvent(ev, store, frameCount); });

    if (!cdp.Connect("127.0.0.1", uint16_t(opt.browser.port), wsPath, &err)) {
        Log("ws connect failed: %s", err.c_str());
        return 6;
    }
    Log("cdp: connected %s", wsPath.c_str());

    // Runtime.enable is what turns console.debug into Runtime.consoleAPICalled.
    mj::Value ignored;
    if (!cdp.Call("Runtime.enable", "", ignored, &err)) Log("Runtime.enable: %s", err.c_str());
    if (!cdp.Call("Page.enable", "", ignored, &err)) Log("Page.enable: %s", err.c_str());

    if (!opt.noInject) {
        std::string out;
        if (!cdp.Eval(pbs::kInjectJs, out, &err, 4000)) Log("inject: %s", err.c_str());
        else Log("inject: %s", out.c_str());
    }

    pbs::Overlay overlay;
    if (!overlay.Create(inst, &store)) {
        Log("overlay: create failed");
        return 7;
    }
    overlay.SetFovPx(opt.aim.enabled ? 220 : 220);

    pbs::AimController aim(opt.aim);
    std::thread overlayThread([&] { overlay.Run(); });

    std::atomic<bool> running{true};
    bool lastOverlayKey = false, lastAimKey = false, lastPanicKey = false, lastQuitKey = false;
    int fps = 0;
    auto fpsAt = std::chrono::steady_clock::now();
    int fpsBase = 0;

    while (running) {
        bool overlayKey = pbs::KeyDown(VK_INSERT);
        bool aimKey = pbs::KeyDown(VK_F9);
        bool panicKey = pbs::KeyDown(VK_F10);
        bool quitKey = pbs::KeyDown(VK_END);

        if (overlayKey && !lastOverlayKey) {
            static bool vis = true;
            vis = !vis;
            overlay.SetVisible(vis);
            Log("overlay: %s", vis ? "on" : "off");
        }
        if (aimKey && !lastAimKey) {
            aim.Config().enabled = !aim.Config().enabled;
            SetAimState(cdp, aim.Config().enabled);
            Log("aim: %s", aim.Config().enabled ? "ON" : "OFF");
        }
        if (panicKey && !lastPanicKey) {
            aim.Config().enabled = false;
            SetAimState(cdp, false);
            overlay.cfg.esp = false;
            overlay.SetVisible(false);
            Log("panic");
        }
        if (quitKey && !lastQuitKey) { running = false; }
        lastOverlayKey = overlayKey;
        lastAimKey = aimKey;
        lastPanicKey = panicKey;
        lastQuitKey = quitKey;

        pbs::Frame f;
        if (store.Get(f)) {
            aim.Tick(f);
            int ox = 0, oy = 0;
            double scale = 1;
            if (pbs::FindGameViewport(f, ox, oy, scale)) overlay.SetViewport(ox, oy, scale);

            char status[384];
            snprintf(status, sizeof status, "aim:%s  players:%zu  hp:%d  frames:%d%s",
                     aim.Config().enabled ? "on" : "off", f.players.size(), f.meHp, frameCount.load(),
                     f.ok ? "" : "  (page not ready)");
            overlay.SetStatus(status);
        }

        auto now = std::chrono::steady_clock::now();
        if (now - fpsAt >= std::chrono::seconds(1)) {
            fps = frameCount.load() - fpsBase;
            fpsBase = frameCount.load();
            fpsAt = now;
        }

        Sleep(8);
        (void)fps;
    }

    overlay.Stop();
    if (overlayThread.joinable()) overlayThread.join();
    cdp.Close();
    Log("exit");
    return 0;
}
