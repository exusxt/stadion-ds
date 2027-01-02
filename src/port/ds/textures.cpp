// What Stadion DS adds to texture_pack.cpp on Android: recording of unknown textures, counters and preview scaling.
#include "textures.h"
#include "texture_cache.h"
#include "changing_texture.h"
#include <libultraship/bridge/consolevariablebridge.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <iterator>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <string>
#include <unordered_set>

extern "C" size_t Port_GfxTranslatedBytes(void); // gfx_translate.cpp

namespace {
namespace fs = std::filesystem;
// Android reads counters only. The render thread owns the capture.
std::atomic<int> currentRom{-1}, packSize{0}, replacements{0}, recording{0}, saved{0};
fs::path capture;
uint64_t capturedBytes = 0;
std::unordered_set<uint64_t> seen;
}

extern "C" int StadionDsHasHD(void) {
    return packSize.load() > 0;
}

// Android Fast3D render targets. Keep the CPU copy at native resolution.
bool StadionDsScalePreview(uint32_t w, uint32_t h) {
    const bool card = w == 64 && h == 96;
    const bool battle = w == 76 && h == 76;
    const bool roster = (w == 96 && h == 64) || (w == 128 && (h == 96 || h == 192));
    return (card || battle || roster) && StadionDsHasHD();
}

void StadionDsStats(int values[5]) {
    values[0] = currentRom.load();
    values[1] = packSize.load();
    values[2] = replacements.load();
    values[3] = recording.load();
    values[4] = saved.load();
}

void StadionDsReplaced() { ++replacements; }

static bool reflection = false; // render thread
void StadionDsReflection(bool value) { reflection = value; }
bool StadionDsIsReflection() { return reflection; }

static int smoothing = 0; // set before the render thread starts
int StadionDsSmoothing() { return smoothing; }

static const void* source = nullptr; // render thread
static bool hardTexels = false;
void StadionDsSource(const void* address, bool point) {
    source = address;
    hardTexels = point;
}

bool StadionDsSmoothAny(uint64_t key, uint32_t width, uint32_t height) {
    static DsTextures::Changing changing;
    if (smoothing != 2 || hardTexels || std::min(width, height) < 8 || width * height > 320 * 240) return false;
    const auto now = std::chrono::steady_clock::now().time_since_epoch();
    return !changing.update((uintptr_t)source, key, std::chrono::duration_cast<std::chrono::milliseconds>(now).count());
}

bool StadionDsIsEffect(uint64_t key) {
    static constexpr uint64_t keys[] = {
#include "effect_keys.inc"
    };
    return std::binary_search(std::begin(keys), std::end(keys), key);
}

static std::atomic<unsigned> gpuTextures{0};
static std::atomic<uint64_t> gpuBytes{0};
void StadionDsGpuTextures(unsigned count, uint64_t bytes) {
    gpuTextures = count;
    gpuBytes = bytes;
}

std::string StadionDsMemory() {
    long rss = -1, anon = -1, file = -1, shared = -1;
    std::ifstream status("/proc/self/status");
    for (std::string field; std::getline(status, field);) {
        std::sscanf(field.c_str(), "VmRSS: %ld", &rss);
        std::sscanf(field.c_str(), "RssAnon: %ld", &anon);
        std::sscanf(field.c_str(), "RssFile: %ld", &file);
        std::sscanf(field.c_str(), "RssShmem: %ld", &shared);
    }
    char line[256];
    std::snprintf(line, sizeof line,
                  " mem_rss_kib %ld mem_anon_kib %ld mem_file_kib %ld mem_shared_kib %ld gpu_items %u gpu_kib %llu lists_kib %zu",
                  rss, anon, file, shared, gpuTextures.load(), (unsigned long long)(gpuBytes.load() / 1024),
                  Port_GfxTranslatedBytes() / 1024);
    return line;
}

bool StadionDsStartTextures(const char* root, int region, int textures) {
    DsTextures::stats.reset();
    replacements = saved = recording = 0;
    packSize = textures;
    seen.clear();
    capturedBytes = 0;
    capture.clear();
    smoothing = std::clamp(CVarGetInteger("gDS.Smooth", 1), 0, 2);
    if (CVarGetInteger("gDS.Capture",0)) recording = -1;
    if (root && recording == -1) {
        std::error_code ec;
        capture=fs::path(root)/"Stadium4x-Capture"/std::to_string(region);
        fs::create_directories(capture,ec);
        if(ec) capture.clear();
        else recording = 1;
    }
    currentRom = region;
    return !capture.empty() || smoothing == 2;
}

void StadionDsCapture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height) {
    if (capture.empty()) return;
    const unsigned size=width*height*4;
    if (capturedBytes+size+8 > 512ULL*1024*1024 || seen.size() >= 30000) {
        recording = -2;
        capture.clear();
        return;
    }
    if (!seen.insert(key).second) return;
    const uint32_t shape[]={width,height};
    const auto path=capture/(std::to_string(key)+".rgba");
    std::error_code ec;
    if(fs::exists(path,ec)) return;
    std::ofstream out(path,std::ios::binary);
    out.write(reinterpret_cast<const char*>(shape),8);
    out.write(reinterpret_cast<const char*>(pixels),size);
    out.close();
    capturedBytes += size+8;
    if(!out) { fs::remove(path,ec); capture.clear(); recording = -1; }
    else ++saved;
}
