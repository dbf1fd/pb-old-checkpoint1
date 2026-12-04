#include "overlay.hpp"

#include <windows.h>
#include <d3d11.h>
#include <dcomp.h>
#include <dxgi1_2.h>

#include <cmath>
#include <cstdio>

#include "imgui.h"
#include "imgui_impl_dx11.h"
#include "imgui_impl_win32.h"

extern IMGUI_IMPL_API LRESULT ImGui_ImplWin32_WndProcHandler(HWND, UINT, WPARAM, LPARAM);

namespace pbs {
namespace {

const wchar_t* kClass = L"PBStealthOverlay";
constexpr int WDA_EXCLUDEFROMCAPTURE_ = 0x00000011;

template <class T>
void Release(T*& p) {
    if (p) { p->Release(); p = nullptr; }
}

} // namespace

static LRESULT CALLBACK OverlayProc(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    if (ImGui_ImplWin32_WndProcHandler(hwnd, msg, wp, lp)) return 1;
    switch (msg) {
        case WM_NCHITTEST: return HTTRANSPARENT;
        case WM_ERASEBKGND: return 1;
        case WM_CLOSE: return 0;
        case WM_DESTROY: return 0;
        default: break;
    }
    return DefWindowProcW(hwnd, msg, wp, lp);
}

bool Overlay::Create(HINSTANCE inst, FrameStore* store) {
    _inst = inst;
    _store = store;

    WNDCLASSEXW wc{};
    wc.cbSize = sizeof wc;
    wc.lpfnWndProc = OverlayProc;
    wc.hInstance = inst;
    wc.hbrBackground = nullptr;
    wc.lpszClassName = kClass;
    wc.hCursor = LoadCursorW(nullptr, IDC_ARROW);
    if (!RegisterClassExW(&wc) && GetLastError() != ERROR_CLASS_ALREADY_EXISTS) return false;

    int x = GetSystemMetrics(SM_XVIRTUALSCREEN);
    int y = GetSystemMetrics(SM_YVIRTUALSCREEN);
    _w = GetSystemMetrics(SM_CXVIRTUALSCREEN);
    _h = GetSystemMetrics(SM_CYVIRTUALSCREEN);
    if (_w <= 0 || _h <= 0) return false;

    DWORD ex = WS_EX_LAYERED | WS_EX_TRANSPARENT | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE |
               WS_EX_TOPMOST | WS_EX_NOREDIRECTIONBITMAP;
    _hwnd = CreateWindowExW(ex, kClass, L"PBStealth", WS_POPUP, x, y, _w, _h, nullptr, nullptr, inst,
                            nullptr);
    if (!_hwnd) return false;

    // Hidden from OBS / PrintWindow / most capture APIs.
    SetWindowDisplayAffinity(_hwnd, WDA_EXCLUDEFROMCAPTURE_);
    ShowWindow(_hwnd, SW_SHOWNOACTIVATE);

    if (!InitD3D()) return false;

    IMGUI_CHECKVERSION();
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();
    io.IniFilename = nullptr;
    io.LogFilename = nullptr;
    io.ConfigFlags |= ImGuiConfigFlags_NoMouseCursorChange;
    ImGui::StyleColorsDark();
    ImGui_ImplWin32_Init(_hwnd);
    ImGui_ImplDX11_Init(static_cast<ID3D11Device*>(_device), static_cast<ID3D11DeviceContext*>(_context));
    _imguiReady = true;
    return true;
}

bool Overlay::InitD3D() {
    ID3D11Device* dev = nullptr;
    ID3D11DeviceContext* ctx = nullptr;
    D3D_FEATURE_LEVEL level{};
    const D3D_FEATURE_LEVEL want[] = {D3D_FEATURE_LEVEL_11_1, D3D_FEATURE_LEVEL_11_0};
    HRESULT hr = D3D11CreateDevice(nullptr, D3D_DRIVER_TYPE_HARDWARE, nullptr,
                                   D3D11_CREATE_DEVICE_BGRA_SUPPORT, want, 2, D3D11_SDK_VERSION, &dev,
                                   &level, &ctx);
    if (FAILED(hr)) {
        hr = D3D11CreateDevice(nullptr, D3D_DRIVER_TYPE_HARDWARE, nullptr,
                               D3D11_CREATE_DEVICE_BGRA_SUPPORT, want + 1, 1, D3D11_SDK_VERSION, &dev,
                               &level, &ctx);
    }
    if (FAILED(hr)) return false;
    _device = dev;
    _context = ctx;

    IDXGIDevice* dxgiDev = nullptr;
    dev->QueryInterface(__uuidof(IDXGIDevice), reinterpret_cast<void**>(&dxgiDev));
    if (!dxgiDev) return false;
    IDXGIAdapter* adapter = nullptr;
    dxgiDev->GetAdapter(&adapter);
    IDXGIFactory2* factory = nullptr;
    if (adapter) adapter->GetParent(__uuidof(IDXGIFactory2), reinterpret_cast<void**>(&factory));

    DXGI_SWAP_CHAIN_DESC1 desc{};
    desc.Width = UINT(_w);
    desc.Height = UINT(_h);
    desc.Format = DXGI_FORMAT_B8G8R8A8_UNORM;
    desc.SampleDesc.Count = 1;
    desc.BufferUsage = DXGI_USAGE_RENDER_TARGET_OUTPUT;
    desc.BufferCount = 2;
    desc.SwapEffect = DXGI_SWAP_EFFECT_FLIP_SEQUENTIAL;
    desc.AlphaMode = DXGI_ALPHA_MODE_PREMULTIPLIED;
    desc.Scaling = DXGI_SCALING_STRETCH;

    IDXGISwapChain1* swap = nullptr;
    hr = factory ? factory->CreateSwapChainForComposition(dev, &desc, nullptr, &swap) : E_FAIL;
    if (!factory) Release(adapter); else { Release(factory); Release(adapter); }
    if (FAILED(hr) || !swap) { Release(dxgiDev); return false; }
    _swap = swap;

    ID3D11Texture2D* back = nullptr;
    swap->GetBuffer(0, __uuidof(ID3D11Texture2D), reinterpret_cast<void**>(&back));
    if (!back) { Release(dxgiDev); return false; }
    ID3D11RenderTargetView* rtv = nullptr;
    dev->CreateRenderTargetView(back, nullptr, &rtv);
    Release(back);
    if (!rtv) { Release(dxgiDev); return false; }
    _rtv = rtv;

    IDCompositionDevice* dcomp = nullptr;
    hr = DCompositionCreateDevice(dxgiDev, __uuidof(IDCompositionDevice),
                                 reinterpret_cast<void**>(&dcomp));
    Release(dxgiDev);
    if (FAILED(hr) || !dcomp) return false;
    _dcompDevice = dcomp;
    IDCompositionTarget* target = nullptr;
    IDCompositionVisual* visual = nullptr;
    dcomp->CreateTargetForHwnd(_hwnd, TRUE, &target);
    dcomp->CreateVisual(&visual);
    if (!target || !visual) return false;
    visual->SetContent(swap);
    target->SetRoot(visual);
    dcomp->Commit();
    _dcompTarget = target;
    _dcompVisual = visual;
    return true;
}

void Overlay::SetViewport(int ox, int oy, double scale) {
    _ox = ox;
    _oy = oy;
    _scale = scale > 0 ? scale : 1.0;
}
void Overlay::SetVisible(bool visible) {
    _visible = visible;
    if (!_hwnd) return;
    ShowWindow(_hwnd, visible ? SW_SHOWNOACTIVATE : SW_HIDE);
}

void Overlay::Stop() { _stop = true; }

void Overlay::Run() {
    while (!_stop) {
        MSG msg;
        while (PeekMessageW(&msg, nullptr, 0, 0, PM_REMOVE)) {
            TranslateMessage(&msg);
            DispatchMessageW(&msg);
        }
        RenderFrame();
        Sleep(8);
    }
    Shutdown();
}

void Overlay::RenderFrame() {
    if (!_imguiReady) return;
    auto* ctx = static_cast<ID3D11DeviceContext*>(_context);
    auto* rtv = static_cast<ID3D11RenderTargetView*>(_rtv);
    ImGui_ImplDX11_NewFrame();
    ImGui_ImplWin32_NewFrame();
    ImGui::NewFrame();

    ImGuiIO& io = ImGui::GetIO();
    io.FontGlobalScale = float(_scale);

    Frame f;
    bool ok = _store && _store->Get(f);

    ImDrawList* dl = ImGui::GetBackgroundDrawList();
    const float ox = float(_ox.load()), oy = float(_oy.load());
    const double scale = _scale.load();
    auto X = [&](double cssX) { return ox + float(cssX * scale); };
    auto Y = [&](double cssY) { return oy + float(cssY * scale); };

    if (cfg.esp && ok && f.ok) {
        const ImU32 enemy = IM_COL32(255, 64, 64, 255);
        const ImU32 team = IM_COL32(64, 220, 128, 255);
        for (const auto& p : f.players) {
            if (!p.alive) continue;
            if (p.fx == 0 && p.fy == 0) continue;
            ImU32 col = p.enemy ? enemy : team;
            float fx = X(p.fx), fy = Y(p.fy), hx = X(p.hx), hy = Y(p.hy);
            float hgt = std::fabs(fy - hy);
            if (hgt < 6) hgt = 6;
            float wid = hgt * 0.45f;
            float left = (fx + hx) * 0.5f - wid * 0.5f;
            float top = (fy < hy ? fy : hy);
            dl->AddRect(ImVec2(left, top), ImVec2(left + wid, top + hgt), col, 0.0f, 0, 1.3f);

            if (cfg.showHp && p.enemy && p.maxHp > 0 && p.hp >= 0) {
                float frac = float(p.hp) / float(p.maxHp);
                dl->AddRectFilled(ImVec2(left - 6, top), ImVec2(left - 3, top + hgt),
                                  IM_COL32(0, 0, 0, 160));
                dl->AddRectFilled(ImVec2(left - 6, top + hgt * (1 - frac)), ImVec2(left - 3, top + hgt),
                                  IM_COL32(0, 255, 0, 220));
            }

            if (p.enemy && (cfg.showName || cfg.showDist)) {
                char line[192];
                if (cfg.showName && cfg.showDist) std::snprintf(line, sizeof line, "%s  %.0fm", p.name.c_str(), p.dist);
                else if (cfg.showName) std::snprintf(line, sizeof line, "%s", p.name.c_str());
                else std::snprintf(line, sizeof line, "%.0fm", p.dist);
                dl->AddText(ImVec2(left, top - 16), col, line);
            }
        }
    }

    if (ok && f.ok)
    {
        bool ringHas = _ringHas.load();
        float cx = ringHas ? X(_ringX.load()) : ox + float(f.w * scale) * 0.5f;
        float cy = ringHas ? Y(_ringY.load()) : oy + float(f.h * scale) * 0.5f;
        if (cfg.drawFov)
        {
            float radius = ringHas ? float(_ringR.load() * scale) : float(_fovPx);
            dl->AddCircle(ImVec2(cx, cy), radius, IM_COL32(255, 255, 255, 90), 96, 1.0f);
        }
        if (cfg.showCross)
        {
            dl->AddLine(ImVec2(cx - 6, cy), ImVec2(cx + 6, cy), IM_COL32(0, 255, 200, 200), 1.2f);
            dl->AddLine(ImVec2(cx, cy - 6), ImVec2(cx, cy + 6), IM_COL32(0, 255, 200, 200), 1.2f);
        }

        bool lockHas = _lockHas.load();
        if (lockHas && cfg.drawLock)
        {
            float lx = X(_lockX.load()), ly = Y(_lockY.load());
            dl->AddCircle(ImVec2(lx, ly), 5.0f, IM_COL32(0, 255, 200, 230), 24, 1.5f);
            dl->AddLine(ImVec2(cx, cy), ImVec2(lx, ly), IM_COL32(0, 255, 200, 80), 1.0f);
        }
    }

    if (cfg.showStatus)
    {
        char status[512];
        {
            std::lock_guard<std::mutex> lk(_statusMutex);
            std::snprintf(status, sizeof status, "shootingpoint_runtime  %s", _status.c_str());
        }
        dl->AddText(ImVec2(ox + 16, oy + 16), IM_COL32(230, 240, 255, 220), status);
    }

    ImGui::Render();
    const float clear[4] = {0, 0, 0, 0};
    ctx->OMSetRenderTargets(1, &rtv, nullptr);
    ctx->ClearRenderTargetView(rtv, clear);
    ImGui_ImplDX11_RenderDrawData(ImGui::GetDrawData());
    auto* swap = static_cast<IDXGISwapChain1*>(_swap);
    swap->Present(1, 0);
    auto* dcomp = static_cast<IDCompositionDevice*>(_dcompDevice);
    if (dcomp) dcomp->Commit();
}

void Overlay::Shutdown() {
    if (_imguiReady) {
        ImGui_ImplDX11_Shutdown();
        ImGui_ImplWin32_Shutdown();
        ImGui::DestroyContext();
        _imguiReady = false;
    }
    Release(reinterpret_cast<IDCompositionVisual*&>(_dcompVisual));
    Release(reinterpret_cast<IDCompositionTarget*&>(_dcompTarget));
    Release(reinterpret_cast<IDCompositionDevice*&>(_dcompDevice));
    Release(reinterpret_cast<ID3D11RenderTargetView*&>(_rtv));
    Release(reinterpret_cast<IDXGISwapChain1*&>(_swap));
    Release(reinterpret_cast<ID3D11DeviceContext*&>(_context));
    Release(reinterpret_cast<ID3D11Device*&>(_device));
    if (_hwnd) { DestroyWindow(_hwnd); _hwnd = nullptr; }
}

} // namespace pbs
