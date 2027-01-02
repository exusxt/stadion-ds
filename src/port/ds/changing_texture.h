#pragma once
// Finds textures that the game keeps redrawing in memory, such as the Game Boy screen. Enlarging those again for every
// picture would cost time and push everything else out of the cache.
#include <cstdint>
#include <unordered_map>

namespace DsTextures {
class Changing {
    struct Place {
        uint64_t key;
        int64_t time;    // of the last counted change (ms)
        int64_t until;   // treated as changing up to here
        int steps;
    };
    std::unordered_map<uintptr_t, Place> places;

  public:
    static constexpr int64_t kSame = 10, kSoon = 250, kHold = 5000;
    static constexpr int kSteps = 8;

    // key: the content now being imported from that address. Several contents within one picture (palettes, or memory
    // reused while a scene loads) count once. kSteps changes in quick succession make the place a changing one.
    bool update(uintptr_t address, uint64_t key, int64_t now) {
        if (places.size() > 4096) places.clear();
        auto [it, added] = places.try_emplace(address, Place{ key, now, 0, 0 });
        Place& p = it->second;
        if (!added && p.key != key) {
            p.key = key;
            if (now - p.time >= kSame) {
                p.steps = now - p.time <= kSoon ? p.steps + 1 : 0;
                p.time = now;
            }
            if (p.steps >= kSteps || now < p.until) p.until = now + kHold;
        }
        return now < p.until;
    }
};
} // namespace DsTextures
