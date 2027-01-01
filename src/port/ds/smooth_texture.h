#pragma once
// Enlarges a small texture to four times its size without hard texel edges. Used for battle effects that are missing in
// the HD pack (effect_keys.inc): 32 x 32 texels are often stretched across half the screen.
#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdlib>
#include <vector>

namespace DsTextures {
constexpr uint32_t kSmoothScale = 4;

// Whether a picture continues at the opposite edge, as repeating ones (water, smoke) do. Then the filter has to
// wrap around, or a seam would show at every repetition.
inline bool Repeats(const uint8_t* rgba, uint32_t width, uint32_t height, bool vertical) {
    const uint32_t lines = vertical ? width : height, length = vertical ? height : width;
    if (length < 4) return false;
    uint64_t seam = 0, inside = 0;
    auto difference = [&](uint32_t line, uint32_t a, uint32_t b) {
        const uint8_t* p = rgba + 4 * (size_t)(vertical ? a * width + line : line * width + a);
        const uint8_t* q = rgba + 4 * (size_t)(vertical ? b * width + line : line * width + b);
        return (uint64_t)(std::abs(p[0] - q[0]) + std::abs(p[1] - q[1]) + std::abs(p[2] - q[2]) + std::abs(p[3] - q[3]));
    };
    for (uint32_t line = 0; line < lines; line++) {
        seam += difference(line, length - 1, 0);
        for (uint32_t i = 1; i < length; i++) inside += difference(line, i - 1, i);
    }
    return seam * (length - 1) <= inside * 2;
}

// out: width * 4 x height * 4 RGBA8. Mitchell-Netravali, which neither rings nor shows the texel grid.
inline void Smooth(const uint8_t* rgba, uint32_t width, uint32_t height, uint8_t* out) {
    float weights[kSmoothScale][4];
    for (uint32_t phase = 0; phase < kSmoothScale; phase++) {
        // where the output texel's centre lies between the second and the third of four texels
        float t = (phase + 0.5f) / kSmoothScale - 0.5f;
        if (t < 0) t += 1;
        for (int i = 0; i < 4; i++) {
            const float x = std::fabs(t - (float)(i - 1));
            weights[phase][i] = x < 1 ? (7 * x * x * x - 12 * x * x + 16.0f / 3) / 6
                                      : (-7.0f / 3 * x * x * x + 12 * x * x - 20 * x + 32.0f / 3) / 6;
        }
    }
    auto source = [](uint32_t at, int tap, uint32_t length, bool repeats) {
        int i = (int)(at / kSmoothScale) + tap - 1 - (at % kSmoothScale < kSmoothScale / 2 ? 1 : 0);
        if (repeats) return (uint32_t)((i + (int)length) % (int)length);
        return (uint32_t)(i < 0 ? 0 : i >= (int)length ? (int)length - 1 : i);
    };
    const bool repeatsX = Repeats(rgba, width, height, false), repeatsY = Repeats(rgba, width, height, true);
    const uint32_t wide = width * kSmoothScale, high = height * kSmoothScale;
    std::vector<float> rows((size_t)wide * height * 4);
    for (uint32_t x = 0; x < wide; x++) {
        const float* weight = weights[x % kSmoothScale];
        uint32_t from[4];
        for (int i = 0; i < 4; i++) from[i] = source(x, i, width, repeatsX);
        for (uint32_t y = 0; y < height; y++) {
            const uint8_t* row = rgba + (size_t)y * width * 4;
            float* to = &rows[((size_t)y * wide + x) * 4];
            for (int c = 0; c < 4; c++) {
                to[c] = weight[0] * row[from[0] * 4 + c] + weight[1] * row[from[1] * 4 + c] +
                        weight[2] * row[from[2] * 4 + c] + weight[3] * row[from[3] * 4 + c];
            }
        }
    }
    for (uint32_t y = 0; y < high; y++) {
        const float* weight = weights[y % kSmoothScale];
        const float* from[4];
        for (int i = 0; i < 4; i++) from[i] = &rows[(size_t)source(y, i, height, repeatsY) * wide * 4];
        uint8_t* to = out + (size_t)y * wide * 4;
        for (size_t i = 0; i < (size_t)wide * 4; i++) {
            const float v = weight[0] * from[0][i] + weight[1] * from[1][i] + weight[2] * from[2][i] + weight[3] * from[3][i];
            to[i] = (uint8_t)(int)(std::min(std::max(v, 0.0f), 255.0f) + 0.5f);
        }
    }
}
} // namespace DsTextures
