#include "aim.hpp"

#include <windows.h>

#include <cmath>

#include "input.hpp"

namespace pbs {

void AimController::Tick(const Frame& f) {
    if (!_cfg.enabled || !f.ok || !f.meAlive || !f.aim.has) {
        _carryX = _carryY = 0;
        return;
    }
    if (_cfg.holdRmb && !KeyDown(VK_RBUTTON)) { _carryX = _carryY = 0; return; }

    double dx = f.aim.dx * _cfg.gain;
    double dy = f.aim.dy * _cfg.gain;

    // Clamp to a human-sized step so a bad frame cannot snap the view.
    double mag = std::sqrt(dx * dx + dy * dy);
    if (mag > _cfg.maxStepPx) {
        double k = _cfg.maxStepPx / mag;
        dx *= k;
        dy *= k;
    }
    if (std::fabs(dx) < _cfg.deadzonePx && std::fabs(dy) < _cfg.deadzonePx) return;

    _carryX += dx;
    _carryY += dy;
    int stepX = int(_carryX);
    int stepY = int(_carryY);
    if (!stepX && !stepY) return;
    _carryX -= stepX;
    _carryY -= stepY;
    MoveMouseRel(stepX, stepY);
}

} // namespace pbs
