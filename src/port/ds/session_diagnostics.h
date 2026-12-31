#pragma once

#include <cstdio>
#include <ctime>
#include <fstream>
#include <string>

namespace DsAudio {
inline long long elapsedSeconds() {
    timespec ts{};
    return clock_gettime(CLOCK_BOOTTIME, &ts) == 0 ? ts.tv_sec : -1;
}

inline const char* thermalName(int status) {
    // Android PowerManager.THERMAL_STATUS_* (API 29).
    constexpr const char* names[] = {"none", "light", "moderate", "severe", "critical", "emergency", "shutdown"};
    return status >= 0 && status < 7 ? names[status] : "unknown";
}

inline void readMemory(std::istream& status, long& rss, long& peak) {
    rss = peak = -1;
    std::string field;
    while ((rss < 0 || peak < 0) && std::getline(status, field)) {
        if (std::sscanf(field.c_str(), "VmRSS: %ld", &rss) == 1) continue;
        std::sscanf(field.c_str(), "VmHWM: %ld", &peak);
    }
}

inline void addSession(std::string& line, std::istream& status, long long start, long long now,
                       int thermal, int entries, int uploads) {
    long rss, peak;
    readMemory(status, rss, peak);
    char info[192];
    std::snprintf(info, sizeof info, " session_s %lld rss_kib %ld peak_rss_kib %ld thermal %s hd_entries %d hd_uploads %d",
                  start >= 0 && now >= start ? now - start : -1, rss, peak, thermalName(thermal), entries, uploads);
    line += info;
}
}
