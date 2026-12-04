#pragma once
#include <windows.h>

#include <atomic>
#include <mutex>
#include <string>

#include "frame.hpp"

namespace pbs {

struct OverlayConfig {
    bool esp = true;
    bool showHp = true;
    bool showName = true;
    bool showDist = true;
    bool drawFov = true;
    bool drawLock = true;
    bool showCross = true;
    bool showStatus = true;
};

class Overlay {
public:
    bool Create(HINSTANCE inst, FrameStore* store);
    void Run();   // pumps messages and renders; returns after Stop()
    void Stop();
    void SetVisible(bool visible);
    void SetViewport(int ox, int oy, double scale);
    void SetFovPx(double px) { _fovPx = px; }
    void SetLock(bool has, double x, double y) { _lockHas = has; _lockX = x; _lockY = y; }
    void SetRing(bool has, double x, double y, double rCss) {
        _ringHas = has; _ringX = x; _ringY = y; _ringR = rCss;
    }
    void SetCross(bool on) { cfg.showCross = on; }
    void SetStatusVisible(bool on) { cfg.showStatus = on; }
    void SetStatus(const std::string& s) {
        std::lock_guard<std::mutex> lk(_statusMutex);
        _status = s;
    }

    OverlayConfig cfg;
    HWND Hwnd() const { return _hwnd; }

private:
    bool InitD3D();
    void RenderFrame();
    void Shutdown();

    HINSTANCE _inst = nullptr;
    FrameStore* _store = nullptr;
    HWND _hwnd = nullptr;
    std::atomic<bool> _stop{false};
    bool _visible = true;
    double _fovPx = 220;
    std::mutex _statusMutex;
    std::string _status = "starting";
    std::atomic<int> _ox{0}, _oy{0};
    std::atomic<double> _scale{1.0};
    std::atomic<bool> _lockHas{false};
    std::atomic<double> _lockX{0}, _lockY{0};
    std::atomic<bool> _ringHas{false};
    std::atomic<double> _ringX{0}, _ringY{0}, _ringR{0};

    // d3d / composition
    void* _device = nullptr;
    void* _context = nullptr;
    void* _swap = nullptr;
    void* _rtv = nullptr;
    void* _dcompDevice = nullptr;
    void* _dcompTarget = nullptr;
    void* _dcompVisual = nullptr;
    bool _imguiReady = false;
    int _w = 0, _h = 0;
};

} // namespace pbs
