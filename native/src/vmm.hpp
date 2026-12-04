#pragma once
// Optional DMA backend. Built only with -DPBS_DMA=ON and a vmmdll drop-in.
#ifdef PBS_DMA
// #include <vmmdll.h>
#endif

namespace pbs {

inline const char* DmaStatus() {
#ifdef PBS_DMA
    return "dma: built";
#else
    return "dma: not built (configure with -DPBS_DMA=ON + vmmdll)";
#endif
}

} // namespace pbs
