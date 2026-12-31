#pragma once

#include <cmath>
#include <atomic>
#include <mutex>
#include <cstdio>
#include <cstdint>
#include <ctime>
#include <filesystem>
#include <fstream>
#include <string>
#include "frame_timing.h"

namespace DsAudio {
// Each limiter belongs to one producer thread.
struct Limit {
    uint64_t next = 0;
    unsigned count = 0;
    bool allow(uint64_t now) {
        ++count;
        if (now < next) return false;
        next = now + 5000000000ULL;
        return true;
    }
};

// The renderer publishes one complete sample per second. Activity callbacks
// only copy it, so neither the UI nor the logger touches live frame counters.
struct Window {
    uint64_t tick = 0, endNs = 0;
    unsigned drawn = 0, skipped = 0, slowWindows = 0, gaps = 0;
    double seconds = 0, hz = 0, work = 0, worst = 0, lag = 0;
    double sumGap = 0, maxGap = 0, variation = 0, vsync = 0;
    DsTiming::Totals t;

    void format(char* line, size_t capacity, const char* event, float displayHz) const {
        std::snprintf(line, capacity, "[ds-audio] %s display_hz %.2f vsync_hz %.2f VI %llu vi_hz %.1f "
                      "game_fps %.1f skipped %u gfx_avg_ms %.1f gfx_max_ms %.1f lag_ms %.1f slow_windows %u "
                      "gap_avg_ms %.2f gap_max_ms %.2f jitter_ms %.2f "
                      "pictures %u render_avg_ms %.2f render_max_ms %.2f limiter_avg_ms %.2f swap_avg_ms %.2f "
                      "swap_max_ms %.2f panel_frames %u panel_total_ms %.1f panel_max_ms %.1f",
                      event, displayHz, vsync, (unsigned long long)tick, hz, seconds ? drawn / seconds : 0,
                      skipped, drawn + skipped ? work / (drawn + skipped) : 0, worst, lag, slowWindows,
                      gaps ? sumGap / gaps : 0, maxGap, gaps > 1 ? variation / (gaps - 1) : 0,
                      t.pictures, t.pictures ? t.render / t.pictures : 0, t.renderMax,
                      t.pictures ? t.limit / t.pictures : 0, t.pictures ? t.swap / t.pictures : 0, t.swapMax,
                      t.panelFrames, t.panel, t.panelMax);
    }
};

inline std::mutex snapshotLock;
inline Window latest;
inline float refreshHz = 0;
inline std::atomic<unsigned> generation{0}; // odd while paused, even while running

inline bool lifecycle(bool resumed, float hz, char* line, size_t capacity) {
    std::lock_guard<std::mutex> guard(snapshotLock);
    refreshHz = hz;
    const unsigned current = generation.load();
    if (resumed == (current % 2 == 0)) return false; // ignore initial startup and duplicate callbacks
    generation.store(current + 1);
    if (resumed) {
        std::snprintf(line, capacity, "[ds-audio] resume display_hz %.2f", hz);
    } else if (latest.seconds) {
        latest.format(line, capacity, "pause", hz);
    } else {
        std::snprintf(line, capacity, "[ds-audio] pause display_hz %.2f", hz);
    }
    latest = {};
    return true;
}

struct FrameHealth {
    uint64_t start = 0, firstTick = 0, last = 0, lastDraw = 0;
    unsigned epoch = 0;
    bool afterResume = false;
    double previousGap = 0;
    Window w;
    Limit limit;

    bool sample(uint64_t now, uint64_t tick, bool skip, double taskMs, double lagMs,
                char* line, size_t capacity, double (*measureHz)() = nullptr) {
        const unsigned current = generation.load(std::memory_order_relaxed);
        if (current % 2) return false;
        if (epoch != current || !last || now - last > 1000000000ULL || tick < firstTick) {
            if (epoch != current) afterResume = true;
            epoch = current;
            start = last = now;
            lastDraw = skip ? 0 : now;
            firstTick = tick;
            w = {};
            DsTiming::take();
            return false;
        }
        last = now;
        ++(skip ? w.skipped : w.drawn);
        if (!skip) {
            if (lastDraw) {
                const double gap = (now - lastDraw) / 1e6;
                if (w.gaps++) w.variation += std::abs(gap - previousGap);
                w.sumGap += gap;
                if (gap > w.maxGap) w.maxGap = gap;
                previousGap = gap;
            }
            lastDraw = now;
        }
        w.work += taskMs;
        if (taskMs > w.worst) w.worst = taskMs;
        if (now - start < 1000000000ULL) return false;
        w.seconds = (now - start) / 1e9;
        w.tick = tick;
        w.endNs = now;
        w.lag = lagMs;
        w.t = DsTiming::take();
        w.hz = (tick - firstTick) / w.seconds;
        w.vsync = measureHz ? measureHz() : 0;
        const bool slow = w.hz < 55 || (w.skipped >= 2 && w.skipped * 10 >= w.drawn + w.skipped);
        w.slowWindows = slow ? w.slowWindows + 1 : 0;
        const bool report = afterResume || (w.slowWindows >= 2 && limit.allow(now));
        {
            std::lock_guard<std::mutex> guard(snapshotLock);
            if (generation.load() != epoch) return false;
            latest = w;
            if (report) w.format(line, capacity, afterResume ? "after_resume" : "pacing", refreshHz);
        }
        afterResume = false;
        start = now;
        firstTick = tick;
        const unsigned consecutive = w.slowWindows;
        w = {};
        w.slowWindows = consecutive;
        return report;
    }
};

// Called only by the existing Android logcat forwarding thread.
inline void append(const std::string& root, const std::string& line) {
    if (root.empty() || line.size() > 1536 || line.rfind("[ds-audio] ", 0) != 0) return;
    namespace fs = std::filesystem;
    const auto path = fs::path(root) / "audio-events.log";
    std::error_code ec;
    auto size = fs::file_size(path, ec);
    if (!ec && size + line.size() + 32 > 32768) {
        fs::rename(path, path.string() + ".1", ec);
        if (ec) return;
    }
    const auto now = std::time(nullptr);
    std::tm local{};
    char stamp[32] = {};
    if (localtime_r(&now, &local)) std::strftime(stamp, sizeof stamp, "%Y-%m-%d %H:%M:%S", &local);
    std::ofstream(path, std::ios::app) << stamp << ' ' << line << '\n';
}
}
