// Standalone host test: c++ -std=c++17 -O2 tools/test_ds_smooth_texture.cpp -o /tmp/test-smooth && /tmp/test-smooth
#include "../src/port/ds/smooth_texture.h"
#include "../src/port/ds/water_texture.h"
#include "../src/port/ds/changing_texture.h"
#undef NDEBUG
#include <cassert>
#include <chrono>
#include <cstdio>

using Pixels = std::vector<uint8_t>;
template <class F> static Pixels Make(int w, int h, F f) {
    Pixels p;
    for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++) p.insert(p.end(), 4, (uint8_t)f(x, y));
    return p;
}
static Pixels Smooth(const Pixels& p, int w, int h) {
    Pixels out((size_t)w * h * 64);
    DsTextures::Smooth(p.data(), w, h, out.data());
    return out;
}

int main() {
    using DsTextures::Repeats;
    for (uint8_t v : Smooth(Make(32, 32, [](int, int) { return 200; }), 32, 32)) assert(v == 200); // brightness stays

    // a ramp keeps its direction, its slope and its ends, and is not treated as repeating
    const Pixels ramp = Make(32, 16, [](int x, int) { return x * 8; });
    assert(!Repeats(ramp.data(), 32, 16, false) && Repeats(ramp.data(), 32, 16, true));
    const Pixels wide = Smooth(ramp, 32, 16);
    for (int x = 1; x < 128; x++) assert(wide[x * 4] >= wide[x * 4 - 4] && wide[x * 4] - wide[x * 4 - 4] <= 3);
    assert(wide[0] < 8 && wide[127 * 4] > 240);
    assert(std::abs(wide[64 * 4] - 125) <= 1 && wide[64 * 4] == wide[(63 * 128 + 64) * 4]); // (centre of 15.625)

    // waves go on across the edges
    const Pixels wave = Make(32, 32, [](int x, int y) {
        return 128 + 60 * std::sin(x * 6.2831853 / 16) + 50 * std::cos(y * 6.2831853 / 32);
    });
    assert(Repeats(wave.data(), 32, 32, false) && Repeats(wave.data(), 32, 32, true));
    const Pixels big = Smooth(wave, 32, 32);
    for (int i = 0; i < 128; i++) {
        assert(std::abs(big[i * 128 * 4] - big[(i * 128 + 127) * 4]) <= 8);
        assert(std::abs(big[i * 4] - big[(127 * 128 + i) * 4]) <= 8);
    }

    DsTextures::Changing changing; // a place redrawn at 30 pictures per second is left alone until it has been quiet
    int64_t now = 1000;
    for (int i = 0; i < 20; i++, now += 33) assert(changing.update(1, i, now) == (i >= 8));
    assert(changing.update(1, 19, now + 4000) && !changing.update(1, 19, now + 6000));
    for (int i = 0; i < 50; i++) assert(!changing.update(2, i, now));          // many palettes in one picture
    for (int i = 0; i < 50; i++) assert(!changing.update(3, i, now += 1000)); // memory reused now and then

    // Surf: as bright as before on average, four equal channels, and the same slope across the edge as elsewhere
    const DsTextures::WaterNoise noise;
    Pixels water(512 * 512 * 4);
    const Pixels foam = Make(32, 32, [](int x, int y) { return 80 + 60 * std::sin(x * 6.2831853 / 16) * std::cos(y * 6.2831853 / 32); });
    const auto began = std::chrono::steady_clock::now();
    DsTextures::Water(foam.data(), noise, water.data());
    printf("water: %.2f ms\n", std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - began).count());
    double mean = 0, seam = 0, inside = 0;
    for (int y = 0; y < 512; y++) {
        for (int x = 0; x < 512; x++) {
            const uint8_t* texel = &water[(y * 512 + x) * 4];
            assert(texel[0] == texel[1] && texel[0] == texel[3]);
            mean += texel[0] / (512.0 * 512);
            (x == 0 ? seam : inside) += std::abs(texel[0] - water[(y * 512 + (x + 511) % 512) * 4]) / (x == 0 ? 512.0 : 512.0 * 511);
            (y == 0 ? seam : inside) += std::abs(texel[0] - water[((y + 511) % 512 * 512 + x) * 4]) / (y == 0 ? 512.0 : 512.0 * 511);
        }
    }
    assert(std::abs(mean - 80) < 6 && seam < inside * 1.5);

    const auto start = std::chrono::steady_clock::now();
    for (int i = 0; i < 20; i++) Smooth(Make(64, 64, [&](int x, int y) { return x * y + i; }), 64, 64);
    printf("64 x 64: %.2f ms\n",
           std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - start).count() / 20);
}
