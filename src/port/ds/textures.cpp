// Fast3D hands us decoded RGBA8 on the render thread. Replacement dimensions
// affect GPU storage only. N64 UV coordinates and the cache key stay intact.
#include "textures.h"
#include "../StadionPort.h"
#include <libultraship/bridge/consolevariablebridge.h>
#include <zlib.h>
#include <array>
#include <atomic>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <mutex>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>

namespace {
namespace fs = std::filesystem;
struct Entry {
    uint64_t hash;
    uint32_t width, height, offset, bytes;
};
static_assert(sizeof(Entry) == 24);
struct Pack {
    std::ifstream file;
    std::unordered_map<uint64_t, Entry> index;
    bool open(const char* path, int region) {
        file.open(path, std::ios::binary | std::ios::ate);
        const auto size = file.tellg();
        if (size < 16 || size > 0xffffffffLL) return false;
        file.seekg(0);
        std::array<uint32_t,4> h{};
        if (!file.read(reinterpret_cast<char*>(h.data()), 16) || h[0]!=0x34534453 || h[1]!=1 ||
            h[2]>=10 || (region>=0 && h[2]!=uint32_t(region)) || !h[3] || h[3]>200000) return false;
        uint64_t next = 16 + h[3]*sizeof(Entry);
        for (unsigned i=0; i<h[3]; ++i) {
            Entry e{};
            if (!file.read(reinterpret_cast<char*>(&e), sizeof e) || !e.width || !e.height ||
                e.width>1024 || e.height>1024 || e.width*e.height>262144 ||
                next!=e.offset || !e.bytes || e.bytes>compressBound(e.width*e.height*64u) ||
                !index.emplace(e.hash,e).second) return false;
            next += e.bytes;
        }
        return next == uint64_t(size);
    }
};
Pack pack;
// JPEG decoding runs on the game thread. Fast3D consumes tiles on the render thread.
std::mutex jpegLock;
std::unordered_map<uint64_t, uint64_t> jpegKeys;
uint64_t fingerprint(const uint8_t* bytes, unsigned size, uint32_t width, uint32_t height) {
    uint32_t shape[] = {width, height};
    const auto seed = crc32(0, reinterpret_cast<const Bytef*>(shape), sizeof shape);
    return (uint64_t(crc32(seed, bytes, size)) << 32) | adler32(1, bytes, size);
}
// Android reads counters only. The render thread owns the index and file handles.
std::atomic<int> currentRom{-1}, packSize{0}, replacements{0}, recording{0}, saved{0};
fs::path capture;
uint64_t capturedBytes = 0;
std::unordered_set<uint64_t> seen;
std::vector<uint8_t> canonical, compressed, upscaled;
}

// The builder sees the original JPEG, not the game's IDCT, chroma and 5-bit rounding.
// Associate each exact Fast3D pixel key with its compressed image and MCU number.
extern "C" void Port_IndexJpegTiles(const uint8_t* jpeg, size_t length, const uint8_t* tiles, int count) {
    if (packSize.load() <= 0 || !jpeg || !tiles || !length || length > 524288 || count <= 0 || count > 1024) return;
    const auto crc = crc32(0, jpeg, length);
    const auto adler = adler32(1, jpeg, length);
    std::array<uint8_t, 16*16*4> rgba;
    std::lock_guard<std::mutex> guard(jpegLock);
    for (uint32_t t = 0; t < static_cast<uint32_t>(count); ++t) {
        for (int i = 0; i < 256; ++i, tiles += 2) {
            const unsigned v = (tiles[0] << 8) | tiles[1];
            for (int k = 0; k < 3; ++k)
                rgba[4*i+k] = (v & 1) ? ((v >> (11-5*k)) & 31) * 255 / 31 : 0;
            rgba[4*i+3] = (v & 1) ? 255 : 0;
        }
        const auto key = fingerprint(rgba.data(), rgba.size(), 16, 16);
        const uint32_t id[] = {0x4745504a, t}; // "JPEG" then little-endian tile index
        const auto alias = (uint64_t(crc32(crc, reinterpret_cast<const Bytef*>(id), sizeof id)) << 32) | adler;
        if (jpegKeys.size() < 65536) jpegKeys.try_emplace(key, alias);
    }
}

extern "C" int Port_OrderSelectNeedsRedraw(void) {
    return packSize.load() > 0;
}

void StadionDsStats(int values[5]) {
    values[0] = currentRom.load();
    values[1] = packSize.load();
    values[2] = replacements.load();
    values[3] = recording.load();
    values[4] = saved.load();
}

bool StadionDsCheckPack(const char* path, int region) { return Pack{}.open(path, region); }

void StadionDsStartTextures(const char* root, int region) {
    pack = {};
    replacements = saved = 0;
    recording = packSize = 0;
    seen.clear();
    { std::lock_guard<std::mutex> guard(jpegLock); jpegKeys.clear(); }
    capturedBytes = 0;
    capture.clear();
    if (CVarGetInteger("gDS.HD",0) && !pack.open(CVarGetString(("gDS.Pack"+std::to_string(region)).c_str(),""),region)) {
        pack = {};
        packSize = -1;
        std::fprintf(stderr,"[DS] Texture pack unavailable or for another ROM; using original graphics.\n");
    }
    if (!pack.index.empty()) packSize = static_cast<int>(pack.index.size());
    if (CVarGetInteger("gDS.Capture",0)) recording = -1;
    if (root && recording == -1) {
        std::error_code ec;
        capture=fs::path(root)/"Stadium4x-Capture"/std::to_string(region);
        fs::create_directories(capture,ec);
        if(ec) capture.clear();
        else recording = 1;
    }
    currentRom = region;
}

void StadionDsTexture(const uint8_t*& pixels, uint32_t& width, uint32_t& height) {
    if ((pack.index.empty() && capture.empty()) || !pixels || !width || !height ||
        width>1024 || height>1024 || width*height>262144) return;
    const unsigned size=width*height*4;
    canonical.assign(pixels,pixels+size);
    // Fast3D bleeds neighbour colours into transparent texels for bilinear filtering.
    for(unsigned i=0;i<size;i+=4) if(!canonical[i+3]) canonical[i]=canonical[i+1]=canonical[i+2]=0;
    uint32_t shape[]={width,height};
    const uint64_t key=fingerprint(canonical.data(),size,width,height);
    if (!capture.empty() && (capturedBytes+size+8 > 512ULL*1024*1024 || seen.size() >= 30000)) {
        recording = -2;
        capture.clear();
    }
    if (!capture.empty() && seen.insert(key).second) {
        const auto path=capture/(std::to_string(key)+".rgba");
        std::error_code ec;
        if(!fs::exists(path,ec)) {
            std::ofstream out(path,std::ios::binary);
            out.write(reinterpret_cast<const char*>(shape),8);
            out.write(reinterpret_cast<const char*>(pixels),size);
            out.close();
            capturedBytes += size+8;
            if(!out) { fs::remove(path,ec); capture.clear(); recording = -1; }
            else ++saved;
        }
    }
    auto it=pack.index.find(key);
    if (it == pack.index.end() && width == 16 && height == 16 && !pack.index.empty()) {
        std::lock_guard<std::mutex> guard(jpegLock);
        auto alias = jpegKeys.find(key);
        if (alias != jpegKeys.end()) it = pack.index.find(alias->second);
    }
    if(it==pack.index.end()) return;
    const auto& e=it->second;
    if(e.width!=width || e.height!=height) return;
    compressed.resize(e.bytes);
    upscaled.resize(size*16);
    uLongf length=upscaled.size();
    pack.file.clear();
    if(!pack.file.seekg(e.offset).read(reinterpret_cast<char*>(compressed.data()),e.bytes) ||
       uncompress(upscaled.data(),&length,compressed.data(),e.bytes)!=Z_OK || length!=upscaled.size()) {
        pack.index.erase(it);
        return;
    }
    ++replacements;
    pixels=upscaled.data();
    width*=4;
    height*=4;
}
