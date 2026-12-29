// Fast3D hands us decoded RGBA8 on the render thread. Replacement dimensions
// affect GPU storage only. N64 UV coordinates and the cache key stay intact.
#include "textures.h"
#include "../StadionPort.h"
#include <libultraship/bridge/consolevariablebridge.h>
#include <zlib.h>
#include <array>
#include <cstring>
#include <atomic>
#include <cstdio>
#include <filesystem>
#include <fstream>
#include <mutex>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <utility>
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
// Keep the index immutable during play so game-side palette matching can
// discard unused combinations. Only the renderer tracks failed reads.
std::unordered_set<uint64_t> failedReads;
// JPEG decoding runs on the game thread. Fast3D consumes tiles on the render thread.
std::mutex jpegLock;
struct JpegSource {
    uint32_t crc, adler;
    uint64_t tile(uint32_t number) const {
        const uint32_t id[] = {0x4745504a, number}; // "JPEG" then little-endian MCU index
        return (uint64_t(crc32(crc, reinterpret_cast<const Bytef*>(id), sizeof id)) << 32) | adler;
    }
};
std::unordered_map<uint64_t, JpegSource> backgrounds;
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

bool readImage(const Entry& e, unsigned width, unsigned height, std::vector<uint8_t>& dest) {
    if (e.width != width || e.height != height || failedReads.count(e.hash)) return false;
    compressed.resize(e.bytes);
    dest.resize(width * height * 64);
    uLongf length = dest.size();
    pack.file.clear();
    if (!pack.file.seekg(e.offset).read(reinterpret_cast<char*>(compressed.data()), e.bytes) ||
        uncompress(dest.data(), &length, compressed.data(), e.bytes) != Z_OK || length != dest.size()) {
        failedReads.insert(e.hash);
        return false;
    }
    return true;
}

// Render-thread only. Keep the two sides of the day/night transition hot.
struct Background {
    uint64_t key = 0;
    std::vector<uint8_t> pixels;
};
std::array<Background, 2> recent;
unsigned nextBackground = 0;

const uint8_t* readBackground(uint64_t key) {
    for (const auto& image : recent)
        if (image.key == key && !image.pixels.empty()) return image.pixels.data();
    JpegSource source;
    {
        std::lock_guard<std::mutex> guard(jpegLock);
        auto it = backgrounds.find(key);
        if (it == backgrounds.end()) return nullptr;
        source = it->second;
    }
    // Area archive entries 1, 2, 18 and 19 use the same streams in all six
    // languages. V1 packs have only the builder's decoded full-image keys.
    static constexpr struct { uint32_t crc, adler; uint64_t full; } areas[] = {
        {0xec0dc6d5, 0x14989ab7, 11240951715409919750ULL},
        {0xf11eca4c, 0xf060dfbb, 11598093735171388539ULL},
        {0xa375f90b, 0x1b214af5, 4996625238772394133ULL},
        {0x80917342, 0x6d8193e5, 2975029053367085999ULL},
    };
    Background image;
    image.key = key;
    for (const auto& area : areas) {
        if (area.crc != source.crc || area.adler != source.adler) continue;
        auto it = pack.index.find(area.full);
        if (it != pack.index.end() && readImage(it->second, 320, 240, image.pixels)) break;
        image.pixels.clear();
    }
    std::vector<uint8_t> tile;
    if (image.pixels.empty()) {
        for (unsigned t = 0; t < 300; ++t) {
            auto it = pack.index.find(source.tile(t));
            if (it == pack.index.end() || !readImage(it->second, 16, 16, tile)) return nullptr;
            if (!t) image.pixels.resize(1280*960*4);
            for (unsigned y = 0; y < 64; ++y)
                std::memcpy(image.pixels.data() + ((t/20*64+y)*1280 + t%20*64)*4, tile.data()+y*256, 256);
        }
    }
    auto& slot = recent[nextBackground++ % recent.size()];
    slot = std::move(image);
    return slot.pixels.data();
}

struct Variant {
    uint64_t original;
    uint32_t adjustment;
    PortAdjustColor adjust;
};
std::mutex variantLock;
std::unordered_map<uint64_t, Variant> variants;

// Only accessed by the renderer. Bound both the memory and the number of small entries.
std::unordered_map<uint64_t, std::vector<uint8_t>> tinted;
size_t tintedBytes = 0;

const uint8_t* readVariant(uint64_t key, unsigned width, unsigned height) {
    auto cached = tinted.find(key);
    if (cached != tinted.end()) return cached->second.data();
    Variant variant;
    {
        std::lock_guard<std::mutex> guard(variantLock);
        auto it = variants.find(key);
        if (it == variants.end()) return nullptr;
        variant = it->second;
    }
    auto base = pack.index.find(variant.original);
    if (base == pack.index.end() || !readImage(base->second, width, height, upscaled)) return nullptr;
    for (size_t i = 0; i < upscaled.size(); i += 4) {
        auto* p = upscaled.data() + i;
        if (!p[3]) continue;
        const uint32_t rgba = (uint32_t(p[0]) << 24) | (p[1] << 16) | (p[2] << 8) | p[3];
        const uint32_t color = variant.adjust(rgba, variant.adjustment);
        p[0] = color >> 24;
        p[1] = color >> 16;
        p[2] = color >> 8;
    }
    if (tintedBytes + upscaled.size() > 8*1024*1024 || tinted.size() >= 512) {
        tinted.clear();
        tintedBytes = 0;
    }
    tintedBytes += upscaled.size();
    return tinted.emplace(key, std::move(upscaled)).first->second.data();
}
}

// Called on the game side before and after the original in-place adjustment.
// Never retain a pointer into the game's reusable model or icon buffers.
extern "C" uint64_t Port_OriginalTextureKey(const void* data, int w, int h, int count, int bytes, uint32_t variant) {
    if (!variant || packSize.load() <= 0 || !data || w <= 0 || h <= 0 || w > 1024 || h > 1024 ||
        count != w*h || count > 32768 || (bytes != 2 && bytes != 4)) return 0;
    thread_local std::vector<uint8_t> rgba;
    rgba.resize(count*4);
    auto* src = static_cast<const uint8_t*>(data);
    for (int i = 0; i < count; ++i, src += bytes) {
        auto* dst = rgba.data() + i*4;
        if (bytes == 2) {
            const unsigned v = (src[0] << 8) | src[1];
            for (int k = 0; k < 3; ++k)
                dst[k] = (v & 1) ? ((v >> (11-5*k)) & 31) * 255 / 31 : 0;
            dst[3] = (v & 1) ? 255 : 0;
        } else if (src[3]) std::memcpy(dst, src, 4);
        else std::memset(dst, 0, 4);
    }
    return fingerprint(rgba.data(), rgba.size(), w, h);
}

extern "C" void Port_IndexColorVariant(uint64_t original, const void* data, int w, int h, int count, int bytes,
                                        uint32_t variant, PortAdjustColor adjust) {
    const auto key = Port_OriginalTextureKey(data, w, h, count, bytes, variant);
    if (!original || !key || original == key || !adjust) return;
    std::lock_guard<std::mutex> guard(variantLock);
    if (variants.size() >= 65536) variants.clear();
    variants.insert_or_assign(key, Variant{original, variant, adjust});
}

// A model may use multiple palettes for one CI texture. Only a decoded
// before/after pair that also exists in the pack can yield a replacement.
static thread_local std::array<uint8_t, 512> originalPalette;
extern "C" int Port_TrackPalette(const void* palette, int colors, uint32_t variant) {
    if (!variant || packSize.load() <= 0 || !palette || colors <= 0 || colors > 256) return 0;
    std::memcpy(originalPalette.data(), palette, colors*2);
    return 1;
}

extern "C" void Port_IndexPaletteTexture(const void* indices, int w, int h, int count, int type,
                                          const void* changed, int colors, uint32_t variant, PortAdjustColor adjust) {
    if (!indices || !changed || w <= 0 || w > 1024 || h <= 0 || h > 1024 || w*h != count || count > 32768 ||
        colors <= 0 || colors > 256 || (type != 0 && type != 1)) return;
    const auto* ci = static_cast<const uint8_t*>(indices);
    const auto* palette = static_cast<const uint8_t*>(changed);
    thread_local std::vector<uint8_t> before, after;
    before.resize(count*2);
    after.resize(count*2);
    for (int i = 0; i < count; ++i) {
        const int index = type ? ci[i] : ((ci[i/2] >> ((i & 1) ? 0 : 4)) & 15);
        if (index >= colors) return;
        std::memcpy(before.data()+2*i, originalPalette.data()+2*index, 2);
        std::memcpy(after.data()+2*i, palette+2*index, 2);
    }
    const auto key = Port_OriginalTextureKey(before.data(), w, h, count, 2, variant);
    if (!key || !std::as_const(pack.index).count(key)) return;
    Port_IndexColorVariant(key, after.data(), w, h, count, 2, variant, adjust);
}

// The builder sees the original JPEG, not the game's IDCT, chroma and 5-bit rounding.
// Associate each exact Fast3D pixel key with its compressed image and MCU number.
extern "C" void Port_IndexJpegTiles(const uint8_t* jpeg, size_t length, const uint8_t* tiles, int count) {
    if (packSize.load() <= 0 || !jpeg || !tiles || !length || length > 524288 || count <= 0 || count > 1024) return;
    const JpegSource source{uint32_t(crc32(0, jpeg, length)), uint32_t(adler32(1, jpeg, length))};
    // AreaSelect_DetileBackground uploads all 20 x 15 MCUs as one image.
    std::vector<uint8_t> linear(count == 300 ? 320 * 240 * 4 : 0);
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
        if (jpegKeys.size() < 65536) jpegKeys.try_emplace(key, source.tile(t));
        if (!linear.empty()) {
            for (unsigned y = 0; y < 16; ++y)
                std::memcpy(linear.data() + ((t/20*16+y)*320 + t%20*16)*4, rgba.data()+y*64, 64);
        }
    }
    if (!linear.empty() && backgrounds.size() < 256)
        backgrounds.insert_or_assign(fingerprint(linear.data(), linear.size(), 320, 240), source);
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
    failedReads.clear();
    recent = {};
    tinted.clear();
    tintedBytes = 0;
    { std::lock_guard<std::mutex> guard(variantLock); variants.clear(); }
    pack = {};
    replacements = saved = 0;
    recording = packSize = 0;
    seen.clear();
    { std::lock_guard<std::mutex> guard(jpegLock); jpegKeys.clear(); backgrounds.clear(); }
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
    if (it != pack.index.end()) {
        if (!readImage(it->second, width, height, upscaled)) return;
        pixels = upscaled.data();
    } else if (width == 320 && height == 240 && !pack.index.empty()) {
        const auto* background = readBackground(key);
        if (!background) return;
        pixels = background;
    } else {
        const auto* variant = pack.index.empty() ? nullptr : readVariant(key, width, height);
        if (!variant) return;
        pixels = variant;
    }
    ++replacements;
    width*=4;
    height*=4;
}
