#pragma once

// Included by both versions of the game, after matrix.h and StadionPort.h.
// Use the game's 8-bit path for HD art to retain gradients and fractional alpha.
#ifdef __ANDROID__
static uint32_t DsAdjustColor(uint32_t rgba, uint32_t variant) {
    arg1_func_80010CA8 adjustment;
    adjustment.raw = variant;
    return Color_AdjustRGBA8(rgba, adjustment);
}

#define DS_BEFORE(data, w, h, count, bytes, variant) \
    uint64_t dsBase = Port_OriginalTextureKey(data, w, h, count, bytes, variant)
#define DS_AFTER(data, w, h, count, bytes, variant) \
    do { \
        if (dsBase) Port_IndexColorVariant(dsBase, data, w, h, count, bytes, variant, DsAdjustColor); \
    } while (0)
#else
#define DS_BEFORE(...) ((void)0)
#define DS_AFTER(...) ((void)0)
#endif
