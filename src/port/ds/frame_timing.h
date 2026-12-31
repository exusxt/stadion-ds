#pragma once
// Splits the game's graphics task time for the Android diagnostics. Included by
// the build-tree copies of Fast3D (cmake/StadionDS.cmake), so standard headers only.
#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdint>

namespace DsTiming {
using Clock = std::chrono::steady_clock;
inline double since(Clock::time_point t) {
    return std::chrono::duration<double, std::milli>(Clock::now() - t).count();
}

struct Totals {
    unsigned pictures = 0, panelFrames = 0;
    double render = 0, renderMax = 0; // CPU time from the display list to the end of drawing
    double limit = 0;                 // Fast3D's own frame limiter, before the swap
    double swap = 0, swapMax = 0;     // SDL_GL_SwapWindow only
    double panel = 0, panelMax = 0;   // lower display, outside the window thread
};

// Window thread only.
inline Totals totals;
inline double picture = 0;
inline Clock::time_point runEnd{};
// Written by Android's UI thread.
inline std::atomic<int64_t> panelNs{0}, panelMaxNs{0};
inline std::atomic<unsigned> panelFrames{0};

struct Run {
    Clock::time_point start = Clock::now();
    ~Run() {
        picture += since(start);
        runEnd = Clock::now();
    }
};

// The interface and the final copy to the window follow the last display list directly.
inline void rendered() {
    if (runEnd != Clock::time_point{}) picture += since(runEnd);
    ++totals.pictures;
    totals.render += picture;
    totals.renderMax = std::max(totals.renderMax, picture);
    picture = 0;
    runEnd = {};
}
inline void limited(Clock::time_point start) { totals.limit += since(start); }
inline void swapped(Clock::time_point start) {
    const double ms = since(start);
    totals.swap += ms;
    totals.swapMax = std::max(totals.swapMax, ms);
}

inline void panel(int64_t ns, bool frame) {
    if (ns < 0) return;
    panelNs.fetch_add(ns, std::memory_order_relaxed);
    if (frame) panelFrames.fetch_add(1, std::memory_order_relaxed);
    if (ns > panelMaxNs.load(std::memory_order_relaxed)) panelMaxNs.store(ns, std::memory_order_relaxed);
}

inline Totals take() {
    Totals t = totals;
    totals = {};
    t.panel = panelNs.exchange(0, std::memory_order_relaxed) / 1e6;
    t.panelMax = panelMaxNs.exchange(0, std::memory_order_relaxed) / 1e6;
    t.panelFrames = panelFrames.exchange(0, std::memory_order_relaxed);
    return t;
}
}
