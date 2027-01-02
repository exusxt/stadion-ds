#pragma once

#include <array>
#include <atomic>
#include <cstdio>
#include <cstdint>
#include <list>
#include <memory>
#include <new>
#include <utility>
#include <string>
#include <unordered_map>

namespace DsTextures {
// Only the renderer owns pixels. The diagnostics worker reads cumulative
// counters without blocking uploads or retaining pointers into the cache.
struct Counters {
    std::atomic<uint64_t> hits{0}, misses{0}, evictions{0}, bytes{0}, entries{0};
    std::atomic<uint64_t> decodes{0}, ns{0}, peakNs{0}, failures{0};

    void reset() {
        hits = misses = evictions = bytes = entries = decodes = ns = peakNs = failures = 0;
    }
    void decoded(uint64_t duration, bool ok) {
        ns.fetch_add(duration, std::memory_order_relaxed);
        if (duration > peakNs.load(std::memory_order_relaxed)) peakNs.store(duration, std::memory_order_relaxed);
        if (!ok) failures.fetch_add(1, std::memory_order_relaxed);
        decodes.fetch_add(1, std::memory_order_relaxed);
    }
    std::string summary() const {
        const auto h = hits.load(), m = misses.load(), n = decodes.load();
        if (!h && !m) return {};
        const double total = ns.load() / 1e6;
        char line[384];
        std::snprintf(line, sizeof line,
            " hd_hits %llu hd_misses %llu hit_pct %.1f hd_evict %llu cache_kib %llu cache_items %llu"
            " zlib_calls %llu zlib_total_ms %.3f zlib_avg_ms %.3f zlib_max_ms %.3f zlib_errors %llu",
            (unsigned long long)h, (unsigned long long)m, 100.0*h/(h+m),
            (unsigned long long)evictions.load(), (unsigned long long)(bytes.load()/1024),
            (unsigned long long)entries.load(), (unsigned long long)n, total, n ? total/n : 0,
            peakNs.load()/1e6, (unsigned long long)failures.load());
        return line;
    }
};
inline Counters stats;

enum class Kind { Pack, Background, Tinted, Smooth, Water };
using Pixels = std::unique_ptr<uint8_t[]>;

// A single LRU budget across all decoded images. A pixel pointer is borrowed
// until the next insertion, matching Fast3D's synchronous UploadTexture call.
class Cache {
    struct Image {
        Kind kind;
        uint64_t key;
        size_t size;
        Pixels pixels;
    };
    using List = std::list<Image>;
    List lru;
    std::array<std::unordered_map<uint64_t, List::iterator>, 5> index;
    size_t used = 0;
    static constexpr size_t budget = 128u * 1024 * 1024;
    static constexpr size_t maxItems = 32768; // also bound overhead for tiny images
public:
    void clear() {
        for (auto& table : index) table.clear();
        lru.clear();
        used = 0;
        stats.reset();
    }

    const uint8_t* find(Kind kind, uint64_t key) {
        auto& table = index[static_cast<size_t>(kind)];
        auto it = table.find(key);
        if (it == table.end()) return nullptr;
        lru.splice(lru.begin(), lru, it->second);
        stats.hits.fetch_add(1, std::memory_order_relaxed);
        return it->second->pixels.get();
    }

    // Only count misses for known replacement candidates, never unmatched ROM pixels.
    Pixels allocate(size_t size) {
        stats.misses.fetch_add(1, std::memory_order_relaxed);
        if (!size || size > budget) return {};
        while (used + size > budget || lru.size() >= maxItems) {
            const auto& old = lru.back();
            used -= old.size;
            index[static_cast<size_t>(old.kind)].erase(old.key);
            lru.pop_back();
            stats.evictions.fetch_add(1, std::memory_order_relaxed);
        }
        publish();
        return Pixels(new (std::nothrow) uint8_t[size]);
    }

    const uint8_t* insert(Kind kind, uint64_t key, size_t size, Pixels pixels) {
        lru.push_front({kind, key, size, std::move(pixels)});
        index[static_cast<size_t>(kind)].emplace(key, lru.begin());
        used += size;
        publish();
        return lru.front().pixels.get();
    }
private:
    void publish() const {
        stats.bytes.store(used, std::memory_order_relaxed);
        stats.entries.store(lru.size(), std::memory_order_relaxed);
    }
};
}
