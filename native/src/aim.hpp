#pragma once
#include "frame.hpp"

namespace pbs {

struct AimConfig {
    bool enabled = false;
    double gain = 1.0;        // multiplier on the px delta the page computed
    double maxStepPx = 180;   // clamp per tick, keeps the move human-sized
    bool holdRmb = false;     // only aim while RMB is held
    double deadzonePx = 1.5;
};

class AimController {
public:
    explicit AimController(AimConfig cfg) : _cfg(cfg) {}
    void Tick(const Frame& f);
    AimConfig& Config() { return _cfg; }

private:
    AimConfig _cfg;
    double _carryX = 0, _carryY = 0;
};

} // namespace pbs
