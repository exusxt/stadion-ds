#pragma once

#include "global.h"
#include "src/graphics_textures.h"
#include "src/gfx_buffer.h"
#include "StadionPort.h"

// Keep this helper local to each game version's display list.
static inline void BattlePrep_DrawCardPortrait(u8* portrait) {
#ifdef __ANDROID__
    // Stadium4x stores the two aligned halves. Crop in texture coordinates
    // instead of starting the upload four pixels into each 64-pixel row.
    if (StadionDsHasHD()) {
        for (int half = 0; half < 2; ++half) {
            gDPLoadTextureBlock(gDisplayListHead++, portrait + half * 0x1000, G_IM_FMT_RGBA, G_IM_SIZ_16b,
                                64, 32, 0, G_TX_CLAMP, G_TX_CLAMP, G_TX_NOMASK, G_TX_NOMASK, G_TX_NOLOD, G_TX_NOLOD);
            Gfx_DrawTexturedRectClipped(4, 36 + half * 28, 56, 28, 4 << 5, half ? 0 : 4 << 5, 1024, 1024, 0x200000);
        }
    } else
#endif
    {
        Gfx_DrawTextureRgba16(4, 0x24, 0x38, 0x1C, portrait + 0x208, 0x40, 0x200000);
        Gfx_DrawTextureRgba16(4, 0x40, 0x38, 0x1C, portrait + 0x1008, 0x40, 0x200000);
    }
}
