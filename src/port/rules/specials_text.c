// Sp. Atk and Sp. Def ("130/106", PortRule_ShownSpecialsText) in the places where the Japanese game shows Special. Its
// font's slash is as wide as a kana and has nothing on its left and right, so the numbers go over its sides:
// the second by `lap` pixels, the first by one less, as a digit has less room on its right.
#include <stdlib.h>
#include <string.h>
#include "src/graphics_textures.h"
#include "rules/port_rules.h"

s32 PortText_SpecialsWidth(s32 size, s32 spacing, s32 lap, const char* text) {
    return Font_MeasureTextExtent(size, spacing, "%d", atoi(text)) + Font_MeasureTextExtent(size, spacing, "/") +
           Font_MeasureTextExtent(size, spacing, "%d", atoi(strchr(text, '/') + 1)) - lap * 2 + 1;
}

// Leaves the font at this size and spacing. The caller has begun the text and set its colour.
void PortText_PrintSpecials(s32 x, s32 y, s32 size, s32 spacing, s32 lap, const char* text) {
    s32 sp_atk = atoi(text);
    s32 sp_def = atoi(strchr(text, '/') + 1);

    Font_SetActive(size, spacing);
    Font_Printf(x, y, "%d", sp_atk);
    x += Font_MeasureTextExtent(size, spacing, "%d", sp_atk) - (lap - 1);
    Font_Printf(x, y, "/");
    x += Font_MeasureTextExtent(size, spacing, "/") - lap;
    Font_Printf(x, y, "%d", sp_def);
}
