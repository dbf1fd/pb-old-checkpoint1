// pbs_overlay.dll — C ABI around the ImGui + D3D11 + DirectComposition overlay so
// the managed bootstrap can drive it without any NuGet GPU stack.
#include <windows.h>

#include <atomic>
#include <memory>
#include <mutex>
#include <string>
#include <thread>

#include "frame.hpp"
#include "json.hpp"
#include "overlay.hpp"

namespace {

struct Host {
    std::mutex lock;
    pbs::FrameStore store;
    pbs::Overlay overlay;
    std::thread thread;
    std::atomic<bool> running{false};
};

Host& host() {
    static Host h;
    return h;
}

} // namespace

extern "C" {

__declspec(dllexport) int pbs_overlay_start(void) {
    Host& h = host();
    std::lock_guard<std::mutex> lk(h.lock);
    if (h.running) return 1;

    bool ready = false;
    h.running = true;
    h.thread = std::thread([&h, &ready] {
        HINSTANCE inst = GetModuleHandleW(nullptr);
        if (!h.overlay.Create(inst, &h.store)) {
            h.running = false;
            return;
        }
        ready = true;
        h.overlay.Run();
    });

    for (int i = 0; i < 300 && !ready && h.running; i++) Sleep(10);
    return ready ? 1 : 0;
}

__declspec(dllexport) void pbs_overlay_frame(const char* json) {
    if (!json) return;
    pbs::Frame f;
    mj::Value v;
    if (!mj::parse(json, v)) return;
    if (!pbs::ParseFrame(v, f)) return;
    host().store.Set(f);
}

__declspec(dllexport) void pbs_overlay_viewport(int ox, int oy, double scale) {
    host().overlay.SetViewport(ox, oy, scale);
}

__declspec(dllexport) void pbs_overlay_show(int on) { host().overlay.SetVisible(on != 0); }

__declspec(dllexport) void pbs_overlay_fov(double px) { host().overlay.SetFovPx(px); }

__declspec(dllexport) void pbs_overlay_flags(int esp, int hp, int name, int dist, int fovCircle,
                                             int lockRing) {
    auto& c = host().overlay.cfg;
    c.esp = esp != 0;
    c.showHp = hp != 0;
    c.showName = name != 0;
    c.showDist = dist != 0;
    c.drawFov = fovCircle != 0;
    c.drawLock = lockRing != 0;
}

__declspec(dllexport) void pbs_overlay_lock(int has, double x, double y) {
    host().overlay.SetLock(has != 0, x, y);
}

__declspec(dllexport) void pbs_overlay_ring(int has, double cx, double cy, double radiusCss) {
    host().overlay.SetRing(has != 0, cx, cy, radiusCss);
}

__declspec(dllexport) void pbs_overlay_cross(int on) {
    host().overlay.SetCross(on != 0);
}

__declspec(dllexport) void pbs_overlay_status_visible(int on) {
    host().overlay.SetStatusVisible(on != 0);
}

__declspec(dllexport) void pbs_overlay_status(const char* text) {
    host().overlay.SetStatus(text ? text : "");
}

__declspec(dllexport) void pbs_overlay_stop(void) {
    Host& h = host();
    {
        std::lock_guard<std::mutex> lk(h.lock);
        if (!h.running) return;
        h.overlay.Stop();
    }
    if (h.thread.joinable()) h.thread.join();
    h.running = false;
}

__declspec(dllexport) const char* pbs_overlay_version(void) { return "pbs_overlay 1.0"; }

} // extern "C"
