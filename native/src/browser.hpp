#pragma once
#include <cstdint>
#include <string>

#include "frame.hpp"

namespace pbs {

struct BrowserOpts {
    std::string url = "https://shootingpoint.xyz/";
    int port = 9222;
    std::string profile;      // empty -> %TEMP%\pbstealth-profile
    std::string browserPath;  // empty -> auto detect
    bool mobile = false;
    std::string ua;
    bool attach = false;
};

bool FindBrowser(std::string& out);
bool LaunchBrowser(const BrowserOpts& opts, std::string* err);
bool WaitForCdp(int port, int timeoutMs);

// Picks the page target and returns its ws path, e.g. "/devtools/page/XXXX".
bool GetPageWsPath(int port, std::string& path, std::string* err);

// Locates the game's on-screen client area for the given frame. Returns false
// when no Chromium window matches the viewport size.
bool FindGameViewport(const Frame& f, int& ox, int& oy, double& scale);

std::string DefaultProfileDir();

} // namespace pbs
