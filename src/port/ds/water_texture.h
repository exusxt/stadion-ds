#pragma once
// Surf's water in 16 times its size. Its two pictures have 32 x 32 texels and repeat only about five times across the
// wave, so even four times the size leaves them blurred, and no upscaler finds detail in them that is not there. Here
// the game's picture still says where the foam is, and noise that repeats at the edges adds the fine structure: it bends
// the outlines and draws thin threads into the foam.
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <vector>

namespace DsTextures {
constexpr uint32_t kWaterSide = 32, kWaterScale = 16, kWaterSize = kWaterSide * kWaterScale;

class WaterNoise {
    struct Gradients {
        int count;
        std::vector<std::array<float, 2>> at;
        Gradients(int n, uint32_t seed) : count(n), at((size_t)n * n) {
            uint32_t state = seed * 2654435761u + 1;
            for (auto& g : at) {
                state ^= state << 13, state ^= state >> 17, state ^= state << 5;
                const float angle = (state >> 8) * (6.2831853f / (1 << 24));
                g = { std::cos(angle), std::sin(angle) };
            }
        }
        // Perlin noise with `count` cells from 0 to 1, where it starts again
        float operator()(float u, float v) const {
            u *= count, v *= count;
            const float left = std::floor(u), top = std::floor(v), a = u - left, b = v - top;
            auto wrap = [this](int i) { return ((i % count) + count) % count; };
            const int x0 = wrap((int)left), y0 = wrap((int)top);
            const int x1 = x0 + 1 == count ? 0 : x0 + 1, y1 = y0 + 1 == count ? 0 : y0 + 1;
            auto corner = [&](int x, int y, float dx, float dy) {
                const auto& g = at[(size_t)y * count + x];
                return g[0] * dx + g[1] * dy;
            };
            auto ease = [](float t) { return t * t * t * (t * (t * 6 - 15) + 10); };
            const float across = ease(a), down = ease(b);
            const float upper = corner(x0, y0, a, b) * (1 - across) + corner(x1, y0, a - 1, b) * across;
            const float lower = corner(x0, y1, a, b - 1) * (1 - across) + corner(x1, y1, a - 1, b - 1) * across;
            return upper * (1 - down) + lower * down;
        }
    };

  public:
    struct Point {
        float dx, dy, threads; // how far the picture is bent here (in its texels), and the threads (0 on average)
    };
    std::vector<Point> points;

    WaterNoise() : points((size_t)kWaterSize * kWaterSize) { // (tens of milliseconds: made in the background)
        const Gradients bendX(8, 2), bendY(8, 3), wideX(24, 4), wideY(24, 5), fineX(56, 6), fineY(56, 7);
        const Gradients threads[] = { { 12, 13 }, { 27, 28 }, { 61, 62 } };
        constexpr float weights[] = { 0.5f, 0.32f, 0.18f };
        double sum = 0;
        for (uint32_t y = 0; y < kWaterSize; y++) {
            for (uint32_t x = 0; x < kWaterSize; x++) {
                const float u = (x + 0.5f) / kWaterSize, v = (y + 0.5f) / kWaterSize;
                const float u1 = u + 0.05f * bendX(u, v), v1 = v + 0.05f * bendY(u, v);
                const float du = 0.022f * wideX(u1, v1) + 0.009f * fineX(u, v);
                const float dv = 0.022f * wideY(u1, v1) + 0.009f * fineY(u, v);
                float value = 0;
                for (int i = 0; i < 3; i++) {
                    const float ridge = std::max(0.0f, 1 - 2.6f * std::fabs(threads[i](u1 + du, v1 + dv)));
                    value += weights[i] * ridge * ridge * ridge;
                }
                points[(size_t)y * kWaterSize + x] = { du * kWaterSide, dv * kWaterSide, value };
                sum += value;
            }
        }
        const float mean = (float)(sum / points.size());
        for (Point& p : points) p.threads -= mean;
    }
};

// rgba: 32 x 32 texels of an intensity texture (alpha counts). out: 512 x 512 RGBA8, the same in all four channels.
inline void Water(const uint8_t* rgba, const WaterNoise& noise, uint8_t* out) {
    // first smoothly to four times the size (Mitchell-Netravali as in smooth_texture.h, always repeating) ...
    constexpr int side = (int)kWaterSide, scale = 4, wide = side * scale;
    float weights[scale][4];
    for (int phase = 0; phase < scale; phase++) {
        const float t = (phase + 0.5f) / scale + (phase < scale / 2 ? 0.5f : -0.5f);
        for (int i = 0; i < 4; i++) {
            const float x = std::fabs(t - (float)(i - 1));
            weights[phase][i] = x < 1 ? (7 * x * x * x - 12 * x * x + 16.0f / 3) / 6
                                      : (-7.0f / 3 * x * x * x + 12 * x * x - 20 * x + 32.0f / 3) / 6;
        }
    }
    auto source = [](int at, int tap) { return (at / scale + tap - 1 - (at % scale < scale / 2 ? 1 : 0)) & (side - 1); };
    std::vector<float> rows((size_t)side * wide), smooth((size_t)wide * wide);
    for (int y = 0; y < side; y++) {
        for (int x = 0; x < wide; x++) {
            for (int i = 0; i < 4; i++) rows[y * wide + x] += weights[x % scale][i] * rgba[(y * side + source(x, i)) * 4 + 3];
        }
    }
    for (int y = 0; y < wide; y++) {
        for (int i = 0; i < 4; i++) {
            const float weight = weights[y % scale][i], *from = &rows[(size_t)source(y, i) * wide];
            for (int x = 0; x < wide; x++) smooth[y * wide + x] += weight * from[x];
        }
    }
    // ... then bent and threaded to the full size
    constexpr float step = (float)wide / kWaterSize;
    for (uint32_t y = 0; y < kWaterSize; y++) {
        for (uint32_t x = 0; x < kWaterSize; x++) {
            const auto& p = noise.points[(size_t)y * kWaterSize + x];
            const float s = (x + 0.5f) * step - 0.5f + p.dx * scale + wide; // (the bends are far smaller than a repetition)
            const float t = (y + 0.5f) * step - 0.5f + p.dy * scale + wide;
            const int left = (int)s, top = (int)t;
            const float a = s - left, b = t - top;
            const float* upper = &smooth[(size_t)(top & (wide - 1)) * wide];
            const float* lower = &smooth[(size_t)((top + 1) & (wide - 1)) * wide];
            const int x0 = left & (wide - 1), x1 = (left + 1) & (wide - 1);
            const float foam = (upper[x0] * (1 - a) + upper[x1] * a) * (1 - b) + (lower[x0] * (1 - a) + lower[x1] * a) * b;
            const float value = foam * (1 + 1.9f * p.threads) + 25.5f * p.threads;
            const uint8_t texel = (uint8_t)(int)(std::min(std::max(value, 0.0f), 255.0f) + 0.5f);
            for (int c = 0; c < 4; c++) *out++ = texel;
        }
    }
}
} // namespace DsTextures
