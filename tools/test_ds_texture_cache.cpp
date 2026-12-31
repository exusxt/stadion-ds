// Standalone host test: c++ -std=c++17 tools/test_ds_texture_cache.cpp -o /tmp/test-cache
#include "../src/port/ds/texture_cache.h"
#include <cassert>

int main() {
    using namespace DsTextures;
    Cache cache;
    constexpr size_t size = 16u * 1024 * 1024;
    auto put = [&](Kind kind, uint64_t key) {
        auto pixels = cache.allocate(size);
        assert(pixels);
        pixels[0] = static_cast<uint8_t>(key);
        cache.insert(kind, key, size, std::move(pixels));
    };
    for (unsigned i = 0; i < 8; ++i) put(Kind::Pack, i);
    assert(stats.bytes == 128u * 1024 * 1024);
    assert(cache.find(Kind::Pack, 0)[0] == 0);
    put(Kind::Tinted, 0);
    assert(!cache.find(Kind::Pack, 1));
    assert(cache.find(Kind::Pack, 0) != cache.find(Kind::Tinted, 0));
    put(Kind::Background, 0);
    assert(!cache.find(Kind::Pack, 2));
    assert(stats.entries == 8 && stats.evictions == 2);
    assert(!cache.allocate(size * 9));
    stats.decoded(1000000, true);
    stats.decoded(3000000, false);
    assert(stats.summary().find("zlib_avg_ms 2.000 zlib_max_ms 3.000 zlib_errors 1") != std::string::npos);
    cache.clear();
    assert(stats.summary().empty() && !cache.find(Kind::Pack, 0));
}
