// Texture packs (texture_pack.h). The .sds4 format, all little-endian:
//   "SDS4", u32 1, u32 the ROM it was built from (PortRomVersion), u32 entry count
//   entries: u64 key, u32 width, u32 height (the original's), u32 offset, u32 length
//   at each offset: a zlib stream of the picture at 4x the original's size, RGBA8
// Key: crc32 (of width and height, u32 each, then the pixels) << 32 | adler32 (of the pixels), over the original as the
// renderer decodes it to RGBA8, with the colour of fully transparent pixels zeroed.
//
// Two kinds of texture are not in a pack under the pixels the game draws, and are traced back to what is:
// - JPEG pictures. The builder decodes them with another decoder than the N64's, so it also stores each 16 x 16 block
//   under crc32(stream, then "JPEG", u32 block number) << 32 | adler32(stream). Port_PackJpeg notes which pixels the
//   game's decoder made of which block. A picture drawn whole (the mode select backgrounds) is put together from them.
// - Recoloured Pokémon (nicknames and trainers change their hue). Port_PackTint* note the pixels before and after, and
//   the same recolouring is then done to the pack's picture.
#include "texture_pack.h"
#include "StadionPort.h"
#include "launcher_files.h"
#include "rom_layouts.h"
#include "rom_version.h"
#include "ds/texture_cache.h"
#ifdef __ANDROID__
#include "ds/smooth_texture.h"
#include "ds/textures.h"
#include "ds/water_texture.h"
#include <SDL3/SDL_system.h>
#include <zlib.h>
#endif

#include <fast/interpreter.h>
#include <libultraship/bridge/consolevariablebridge.h>
#include <ship/core/Context.h>
#include <spdlog/spdlog.h>

#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <future>
#include <mutex>
#include <string>
#include <unordered_map>
#include <unordered_set>
#include <vector>

// stb_image, built into libultraship
extern "C" int stbi_zlib_decode_buffer(char* out, int outSize, const char* in, int inSize);

// the pack names its ROM by this number: a new release goes at the end of the list
static_assert(PORT_ROM_US == 0 && PORT_ROM_FR == 5 && PORT_ROM_JP == 9);

namespace {

constexpr uint32_t kScale = 4;
constexpr uint32_t kMaxSide = 1024, kMaxPixels = 512 * 512; // of an original (the builder's limits)

using Pixels = std::vector<uint8_t>;

uint32_t Crc32(uint32_t crc, const void* data, size_t size) {
    static const auto table = [] {
        std::array<uint32_t, 256> t{};
        for (uint32_t i = 0; i < 256; i++) {
            uint32_t c = i;
            for (int k = 0; k < 8; k++) c = (c >> 1) ^ (c & 1 ? 0xEDB88320u : 0);
            t[i] = c;
        }
        return t;
    }();
    const auto* p = static_cast<const uint8_t*>(data);
    crc = ~crc;
    while (size-- > 0) crc = table[(crc ^ *p++) & 0xff] ^ (crc >> 8);
    return ~crc;
}

uint32_t Adler32(const void* data, size_t size) {
    const auto* p = static_cast<const uint8_t*>(data);
    uint32_t a = 1, b = 0;
    while (size > 0) {
        const size_t n = std::min<size_t>(size, 5552); // (the most before b can overflow)
        for (size_t i = 0; i < n; i++) b += a += *p++;
        a %= 65521, b %= 65521;
        size -= n;
    }
    return b << 16 | a;
}

uint64_t TextureKey(const Pixels& rgba, uint32_t width, uint32_t height) {
    const uint32_t shape[2] = { width, height };
    return (uint64_t)Crc32(Crc32(0, shape, sizeof shape), rgba.data(), rgba.size()) << 32 |
           Adler32(rgba.data(), rgba.size());
}

struct Entry {
    uint64_t key;
    uint32_t width, height, offset, length;
};
static_assert(sizeof(Entry) == 24);

struct Pack {
    std::ifstream file;
    std::unordered_map<uint64_t, Entry> entries;
    int romVersion = 0;

    bool Open(const std::string& path) {
        file.open(std::filesystem::u8path(path), std::ios::binary | std::ios::ate);
        const int64_t size = file ? (int64_t)file.tellg() : -1;
        uint32_t head[4];
        if (size < (int64_t)sizeof head || !file.seekg(0).read(reinterpret_cast<char*>(head), sizeof head) ||
            memcmp(head, "SDS4", 4) != 0 || head[1] != 1 || head[2] >= PORT_ROM_VERSION_COUNT || head[3] == 0 ||
            (uint64_t)head[3] * sizeof(Entry) > (uint64_t)size - sizeof head) {
            return false;
        }
        romVersion = (int)head[2];
        std::vector<Entry> list(head[3]);
        if (!file.read(reinterpret_cast<char*>(list.data()), (std::streamsize)(list.size() * sizeof(Entry)))) return false;
        entries.reserve(list.size());
        for (const Entry& e : list) {
            if (e.width == 0 || e.height == 0 || e.width > kMaxSide || e.height > kMaxSide ||
                e.width * e.height > kMaxPixels || e.length == 0 || (int64_t)e.offset + e.length > size) {
                return false; // cut off, or not a pack
            }
            entries.emplace(e.key, e);
        }
        return true;
    }

    // The entry for a texture of this size, unless it could not be read before (render thread)
    const Entry* Find(uint64_t key, uint32_t width, uint32_t height) const {
        auto it = entries.find(key);
        return it == entries.end() || it->second.width != width || it->second.height != height || mBad.count(key) != 0
                   ? nullptr
                   : &it->second;
    }

    bool Read(const Entry& e, uint8_t* out, size_t size) {
        static std::vector<char> packed;
        packed.resize(e.length);
        file.clear();
        bool ok = false;
        if (file.seekg(e.offset).read(packed.data(), (std::streamsize)packed.size())) {
            const auto start = std::chrono::steady_clock::now();
#ifdef __ANDROID__ // (the system's zlib is much faster than stb_image's)
            uLongf length = size;
            ok = uncompress(out, &length, reinterpret_cast<const Bytef*>(packed.data()), packed.size()) == Z_OK &&
                 length == size;
#else
            ok = stbi_zlib_decode_buffer(reinterpret_cast<char*>(out), (int)size, packed.data(), (int)packed.size()) ==
                 (int)size;
#endif
            const auto elapsed = std::chrono::steady_clock::now() - start;
            DsTextures::stats.decoded(std::chrono::duration_cast<std::chrono::nanoseconds>(elapsed).count(), ok);
        }
        if (!ok && mBad.insert(e.key).second) {
            SPDLOG_WARN("[textures] unreadable picture {:016x} in the texture pack", e.key);
        }
        return ok;
    }

  private:
    std::unordered_set<uint64_t> mBad; // reported already
};

// Set up before the game starts; from then on the entries do not change, and only the render thread reads the file.
Pack gPack;
// Unpacked, assembled and recoloured pictures share 128 MiB (render thread). A picture stays valid until the next insertion.
using DsTextures::Kind;
DsTextures::Cache gCache;
std::atomic<bool> gActive{ false };

// What the game thread notes for the render thread
struct JpegStream {
    uint32_t crc, adler;
    uint64_t BlockKey(uint32_t number) const {
        const uint32_t id[2] = { 0x4745504a, number }; // "JPEG"
        return (uint64_t)Crc32(crc, id, sizeof id) << 32 | adler;
    }
};
struct Tint {
    uint64_t original;
    uint32_t variant;
    PortTintFn tint;
};
std::mutex gNotesLock;
std::unordered_map<uint64_t, uint64_t> gJpegBlocks;     // a decoded block's key: its key in the pack
std::unordered_map<uint64_t, JpegStream> gJpegPictures; // a decoded 320 x 240 picture's key
std::unordered_map<uint64_t, Tint> gTints;              // a recoloured texture's key

template <class Map> typename Map::mapped_type const* Find(const Map& map, uint64_t key) {
    auto it = map.find(key);
    return it == map.end() ? nullptr : &it->second;
}
template <class Map> void Note(Map& map, uint64_t key, const typename Map::mapped_type& value) {
    if (map.size() >= 65536) map.clear(); // (noted again when next loaded)
    map.insert_or_assign(key, value);
}

// N64 texels (big-endian RGBA5551 or RGBA8888) as the renderer decodes them, transparent ones zeroed
void DecodeTexels(const uint8_t* src, size_t count, int bytes, uint8_t* out) {
    for (size_t i = 0; i < count; i++, src += bytes, out += 4) {
        if (bytes == 4) {
            if (src[3] != 0) memcpy(out, src, 4);
            else memset(out, 0, 4);
            continue;
        }
        const unsigned v = src[0] << 8 | src[1];
        if ((v & 1) == 0) {
            memset(out, 0, 4);
            continue;
        }
        out[0] = (v >> 11 & 31) * 255 / 31;
        out[1] = (v >> 6 & 31) * 255 / 31;
        out[2] = (v >> 1 & 31) * 255 / 31;
        out[3] = 255;
    }
}

constexpr size_t PackedBytes(uint32_t width, uint32_t height) { return (size_t)width * height * kScale * kScale * 4; }

const uint8_t* PackPicture(uint64_t key, uint32_t width, uint32_t height) {
    const Entry* e = gPack.Find(key, width, height);
    if (e == nullptr) return nullptr;
    if (const uint8_t* hit = gCache.find(Kind::Pack, key)) return hit;
    const size_t size = PackedBytes(width, height);
    auto image = gCache.allocate(size);
    if (!image || !gPack.Read(*e, image.get(), size)) return nullptr;
    return gCache.insert(Kind::Pack, key, size, std::move(image));
}

const uint8_t* TintedPicture(uint64_t key, const Tint& t, uint32_t width, uint32_t height) {
    const uint8_t* original = PackPicture(t.original, width, height);
    if (original == nullptr) return nullptr;
    // The original is the most recently used now, and the two largest pictures fit the cache together: it stays.
    const size_t size = PackedBytes(width, height);
    auto image = gCache.allocate(size);
    if (!image) return nullptr;
    memcpy(image.get(), original, size);
    for (size_t i = 0; i < size; i += 4) {
        uint8_t* p = &image[i];
        if (p[3] == 0) continue;
        const uint32_t c = t.tint((uint32_t)p[0] << 24 | p[1] << 16 | p[2] << 8 | p[3], t.variant);
        p[0] = c >> 24, p[1] = c >> 16, p[2] = c >> 8;
    }
    return gCache.insert(Kind::Tinted, key, size, std::move(image));
}

#ifdef __ANDROID__
// Battle effects that the pack does not have, or that upscaling spoils
const uint8_t* SmoothPicture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height) {
    static_assert(DsTextures::kSmoothScale == kScale);
    if (const uint8_t* hit = gCache.find(Kind::Smooth, key)) return hit;
    const size_t size = PackedBytes(width, height);
    auto image = gCache.allocate(size);
    if (!image) return nullptr;
    DsTextures::Smooth(pixels, width, height, image.get());
    return gCache.insert(Kind::Smooth, key, size, std::move(image));
}

// Surf's two water pictures (effect archive entry 26, assets 0xB8 and 0xB9) are made larger than any other, from the
// game's own picture even if the pack has them: see ds/water_texture.h
std::shared_future<DsTextures::WaterNoise> gWaterNoise;

const uint8_t* WaterPicture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height) {
    if (key != 0x173A35B910C2A5BBull && key != 0xBD8A948E8E99AA3Full) return nullptr;
    if (width != DsTextures::kWaterSide || height != DsTextures::kWaterSide || !gWaterNoise.valid()) return nullptr;
    if (const uint8_t* hit = gCache.find(Kind::Water, key)) return hit;
    const size_t size = (size_t)DsTextures::kWaterSize * DsTextures::kWaterSize * 4;
    auto image = gCache.allocate(size);
    if (!image) return nullptr;
    DsTextures::Water(pixels, gWaterNoise.get(), image.get());
    return gCache.insert(Kind::Water, key, size, std::move(image));
}
#endif

constexpr uint32_t kBlock = 16, kPictureW = 320, kPictureH = 240;

const uint8_t* JpegPicture(uint64_t key, const JpegStream& stream) {
    // Packs from before the builder stored blocks (its version 4) have the four mode select backgrounds only as a
    // whole, under the builder's own decoding of them; every release has the same four streams.
    static constexpr struct {
        uint32_t crc, adler;
        uint64_t key;
    } kWhole[] = { { 0xEC0DC6D5, 0x14989AB7, 11240951715409919750ull },
                   { 0xF11ECA4C, 0xF060DFBB, 11598093735171388539ull },
                   { 0xA375F90B, 0x1B214AF5, 4996625238772394133ull },
                   { 0x80917342, 0x6D8193E5, 2975029053367085999ull } };
    for (const auto& w : kWhole) {
        if (w.crc != stream.crc || w.adler != stream.adler) continue;
        if (const uint8_t* whole = PackPicture(w.key, kPictureW, kPictureH)) return whole;
    }
    constexpr uint32_t across = kPictureW / kBlock, blocks = across * (kPictureH / kBlock);
    constexpr size_t row = kPictureW * kScale * 4, blockRow = kBlock * kScale * 4;
    std::array<const Entry*, blocks> entries; // all of them, before anything is pushed out of the cache
    for (uint32_t n = 0; n < blocks; n++) {
        if ((entries[n] = gPack.Find(stream.BlockKey(n), kBlock, kBlock)) == nullptr) return nullptr;
    }
    const size_t size = PackedBytes(kPictureW, kPictureH);
    auto image = gCache.allocate(size);
    if (!image) return nullptr;
    static Pixels unpacked(PackedBytes(kBlock, kBlock));
    for (uint32_t n = 0; n < blocks; n++) {
        const uint8_t* block = gCache.find(Kind::Pack, entries[n]->key);
        if (block == nullptr) { // (kept as part of the whole picture only)
            DsTextures::stats.misses.fetch_add(1, std::memory_order_relaxed);
            if (!gPack.Read(*entries[n], unpacked.data(), unpacked.size())) return nullptr;
            block = unpacked.data();
        }
        uint8_t* to = image.get() + n / across * kBlock * kScale * row + n % across * blockRow;
        for (uint32_t y = 0; y < kBlock * kScale; y++) memcpy(to + y * row, block + y * blockRow, blockRow);
    }
    return gCache.insert(Kind::Background, key, size, std::move(image));
}

// The renderer's hook (gfx_set_texture_replacer): a decoded texture on its way to the graphics API
bool Replace(const uint8_t** pixels, uint32_t* width, uint32_t* height) {
    const uint32_t w = *width, h = *height;
    if (w == 0 || h == 0 || w > kMaxSide || h > kMaxSide || w * h > kMaxPixels) return false;
    static Pixels original;
    original.assign(*pixels, *pixels + (size_t)w * h * 4);
    for (size_t i = 0; i < original.size(); i += 4) { // (the renderer gave these their neighbours' colour)
        if (original[i + 3] == 0) memset(&original[i], 0, 4);
    }
    const uint64_t key = TextureKey(original, w, h);
#ifdef __ANDROID__
    StadionDsCapture(key, *pixels, w, h);
#endif
#ifdef __ANDROID__
    const bool smoothAny = StadionDsSmoothAny(key, w, h);
    if (!gActive && !smoothAny) return false; // (capturing without a pack)
#else
    if (!gActive) return false;
#endif
    const char* how = "pack";
    const uint8_t* found = nullptr;
#ifdef __ANDROID__
    if (const uint8_t* water = WaterPicture(key, *pixels, w, h)) {
        StadionDsReplaced();
        *pixels = water;
        *width = *height = DsTextures::kWaterSize;
        return true;
    }
    if (StadionDsIsReflection()) { // never from the pack
        if (StadionDsSmoothing() == 0) return false;
        found = SmoothPicture(key, *pixels, w, h), how = "smooth";
    }
#endif
    if (found == nullptr) found = PackPicture(key, w, h);
    if (found == nullptr && ((found = gCache.find(Kind::Background, key)) != nullptr ||
                             (found = gCache.find(Kind::Tinted, key)) != nullptr)) {
        how = "made";
    }
    if (found == nullptr) {
        uint64_t block = 0;
        JpegStream stream{};
        Tint tint{};
        {
            std::lock_guard<std::mutex> lock(gNotesLock);
            if (const uint64_t* b = w == kBlock && h == kBlock ? Find(gJpegBlocks, key) : nullptr) block = *b;
            else if (const JpegStream* s = w == kPictureW && h == kPictureH ? Find(gJpegPictures, key) : nullptr) stream = *s;
            else if (const Tint* t = Find(gTints, key)) tint = *t;
        }
        if (block != 0) {
            found = PackPicture(block, w, h), how = "jpeg";
        } else if (stream.crc != 0) {
            found = JpegPicture(key, stream), how = "jpeg";
        } else if (tint.tint != nullptr) {
            found = TintedPicture(key, tint, w, h), how = "tint";
        }
    }
#ifdef __ANDROID__
    if (found == nullptr && (smoothAny || (StadionDsSmoothing() != 0 && StadionDsIsEffect(key))))
        found = SmoothPicture(key, *pixels, w, h), how = "smooth";
#endif
    static const bool trace = getenv("PORT_TRACE_TEXTURE_PACK") != nullptr; // debug: every texture and how it was found
    if (trace) fprintf(stderr, "[textures] %s %016llx %ux%u\n", found ? how : "none", (unsigned long long)key, w, h);
    if (found == nullptr) return false;
#ifdef __ANDROID__
    StadionDsReplaced();
#endif
    *pixels = found;
    *width = w * kScale;
    *height = h * kScale;
    return true;
}

bool PackableTexture(const void* texels, int w, int h, int count) {
    return texels != nullptr && w > 0 && h > 0 && w <= (int)kMaxSide && h <= (int)kMaxSide && w * h == count &&
           count <= (int)kMaxPixels;
}

uint64_t TexelsKey(const uint8_t* texels, int w, int h, int bytes) {
    static thread_local Pixels rgba;
    rgba.resize((size_t)w * h * 4);
    DecodeTexels(texels, (size_t)w * h, bytes, rgba.data());
    return TextureKey(rgba, w, h);
}

} // namespace

extern "C" {

uint64_t Port_PackTintBegin(const void* texels, int w, int h, int count, int bytes) {
    if (!gActive || !PackableTexture(texels, w, h, count) || (bytes != 2 && bytes != 4)) return 0;
    const uint64_t key = TexelsKey(static_cast<const uint8_t*>(texels), w, h, bytes);
    return gPack.entries.count(key) != 0 ? key : 0;
}

void Port_PackTintEnd(uint64_t original, const void* texels, int w, int h, int bytes, uint32_t variant, PortTintFn tint) {
    if (original == 0) return;
    const uint64_t key = TexelsKey(static_cast<const uint8_t*>(texels), w, h, bytes);
    if (key == original) return;
    std::lock_guard<std::mutex> lock(gNotesLock);
    Note(gTints, key, Tint{ original, variant, tint });
}

static thread_local uint8_t sPaletteBefore[256 * 2];

int Port_PackPaletteBegin(const void* palette, int colors) {
    if (!gActive || palette == nullptr || colors <= 0 || colors > 256) return 0;
    memcpy(sPaletteBefore, palette, (size_t)colors * 2);
    return 1;
}

void Port_PackPaletteEnd(const void* indices, int w, int h, int count, int siz, const void* palette, int colors,
                         uint32_t variant, PortTintFn tint) {
    if (!PackableTexture(indices, w, h, count) || siz < 0 || siz > 1) return;
    const auto* ci = static_cast<const uint8_t*>(indices);
    const auto* after = static_cast<const uint8_t*>(palette);
    static thread_local Pixels texels[2]; // with the palette as it was, and as it is
    for (Pixels& t : texels) t.resize((size_t)count * 2);
    for (int i = 0; i < count; i++) {
        const int c = siz == 1 ? ci[i] : ci[i / 2] >> (i & 1 ? 0 : 4) & 15;
        if (c >= colors) return; // drawn with another palette
        memcpy(&texels[0][i * 2], &sPaletteBefore[c * 2], 2);
        memcpy(&texels[1][i * 2], &after[c * 2], 2);
    }
    Port_PackTintEnd(Port_PackTintBegin(texels[0].data(), w, h, count, 2), texels[1].data(), w, h, 2, variant, tint);
}

void Port_PackJpeg(const uint8_t* jpeg, const void* blocks, int count) {
    if (!gActive || jpeg == nullptr || blocks == nullptr || count <= 0) return;
    // the stream's end, found as Jpeg_ParseStreamMarkers does
    const uint8_t* end = jpeg;
    for (;;) {
        if (*end++ != 0xFF) continue;
        const uint8_t marker = *end++;
        if (marker == 0xD9) break;
        if (marker != 0 && !(marker >= 0xD0 && marker <= 0xD8)) end += end[0] << 8 | end[1];
    }
    const size_t length = (size_t)(end - jpeg);
    const JpegStream stream{ Crc32(0, jpeg, length), Adler32(jpeg, length) };
    constexpr uint32_t across = kPictureW / kBlock;
    const bool whole = count == (int)(across * (kPictureH / kBlock));
    if (!whole && gPack.entries.count(stream.BlockKey(0)) == 0) return;

    Pixels picture(whole ? (size_t)kPictureW * kPictureH * 4 : 0), block((size_t)kBlock * kBlock * 4);
    const auto* texels = static_cast<const uint8_t*>(blocks);
    std::lock_guard<std::mutex> lock(gNotesLock);
    for (uint32_t n = 0; n < (uint32_t)count; n++, texels += kBlock * kBlock * 2) {
        DecodeTexels(texels, kBlock * kBlock, 2, block.data());
        Note(gJpegBlocks, TextureKey(block, kBlock, kBlock), stream.BlockKey(n));
        for (uint32_t y = 0; whole && y < kBlock; y++) {
            memcpy(&picture[((n / across * kBlock + y) * kPictureW + n % across * kBlock) * 4], &block[y * kBlock * 4],
                   kBlock * 4);
        }
    }
    if (whole) Note(gJpegPictures, TextureKey(picture, kPictureW, kPictureH), stream);
}

} // extern "C"

namespace Port {

bool ReadTexturePackInfo(const std::string& path, TexturePackInfo& info) {
    Pack pack;
    if (!pack.Open(path)) return false;
    info.textures = (int)pack.entries.size();
    info.romVersion = pack.romVersion;
    return true;
}

// Stadion DS on Android keeps a pack for each ROM release, under the names its first versions used.
std::string TexturePackFileVar(int romVersion) {
#ifdef __ANDROID__
    return "gDS.Pack" + std::to_string(romVersion);
#else
    (void)romVersion;
    return "gPort.TexturePack.File";
#endif
}

void StartTexturePack() {
    const char* env = getenv("PORT_TEXTURE_PACK");
    std::string path;
    if (env != nullptr) {
        path = env;
    } else if (CVarGetInteger(kTexturePackEnabledVar, 0) != 0) {
        path = ResolveLauncherPath(CVarGetString(TexturePackFileVar(LoadedRomVersion()).c_str(), ""),
                                   std::filesystem::u8path(Ship::Context::GetAppDirectoryPath()));
    }
    bool replace = false;
    if (!path.empty()) {
        if (gPack.Open(path)
#ifdef __ANDROID__ // (a pack belongs to one ROM release)
            && gPack.romVersion == LoadedRomVersion()
#endif
        ) {
            SPDLOG_INFO("[textures] {} textures in {}", gPack.entries.size(), path);
            gActive = replace = true;
        } else {
            gPack.entries.clear();
            SPDLOG_ERROR("[textures] cannot read the texture pack {}: playing with the game's own textures", path);
        }
    }
#ifdef __ANDROID__
    replace |= StadionDsStartTextures(SDL_GetAndroidExternalStoragePath(), LoadedRomVersion(),
                                      gActive ? (int)gPack.entries.size() : path.empty() ? 0 : -1);
    if (StadionDsSmoothing() == 2 || (StadionDsSmoothing() == 1 && gActive)) {
        gWaterNoise = std::async(std::launch::async, [] { return DsTextures::WaterNoise(); }).share();
    }
#endif
    if (replace) gfx_set_texture_replacer(Replace);
}

} // namespace Port
