// The combo button (hippodrome-utils docs/specs/COMBO_BUTTON.md), for controllers with four face buttons and no C
// buttons. Map: in the battle's move and Pokémon menus, LZ held makes the face buttons the C buttons, by position, and Z
// R (in the order queue's copies of the menus Z keeps cancelling the order); in a Pokémon menu for more than three, where
// A and B pick party members, L is B, R is A and Start is L. The menus show the buttons that press their icons
// meanwhile. Guard: in a battle the C buttons work only while LZ is held. With either, LZ is never Z in a battle.
//
// Cont_ReadInputs feeds each controller through PortEnh_ComboButtons (PortEnh_ControllerButtons, analog_to_digital.c);
// the battle says every frame where each controller is (PortEnh_ComboPickMenu, PortEnh_ComboQueueMenu,
// PortEnh_ComboBattleFrame). The mapping itself is hippodrome-utils' combo_button.h. Compiled with the game code.
#include <stdio.h>

#include "global.h"
#include "variables.h"
#include "src/controller.h"
#include "src/ui_graphics.h"
#include "fragments/battle_engine/battle_engine.h"

#include "StadionPort.h"
#include "enhancements.h"
#include "battle_enhancements.h"

#include <hippodrome/combo_button.h>

static hu_combo sCombo[MAXCONTROLLERS];

static void SetContext(s32 port, hu_combo_context context) {
    if (port >= 0 && port < MAXCONTROLLERS) {
        hu_combo_set_context(&sCombo[port], context);
    }
}

u16 PortEnh_ComboButtons(s32 index, u16 buttons, s32 lz, s32 lz_is_z) {
    const hu_combo_mode mode = (hu_combo_mode)Port_ComboMode();
    const unsigned face = Port_FaceButtons(index);
    const s32 context = hu_combo_context_now(&sCombo[index]);
    bool held = lz != 0;
    u16 out;

    buttons = hu_combo_steady(&sCombo[index], mode, buttons, &held);
    if (!hu_combo_lz_claimed(&sCombo[index], mode, held) && held && lz_is_z) {
        buttons |= BTN_Z;
    }
    out = hu_combo_update(&sCombo[index], mode, buttons, face, held);
    if (Port_Enh_Log() && context != HU_COMBO_CTX_NONE && (out != buttons || face != 0 || held)) {
        fprintf(stderr, "[combo] pad %d context %d lz %d face %x: 0x%04x -> 0x%04x\n", (int)index + 1, (int)context,
                (int)held, face, buttons, out);
    }
    return out;
}

void PortEnh_ComboPickMenu(struct ActivePokemon* a, int switching) {
    BattleSessionTeams* teams = a->sessionTeams;
    s32 i;

    if (Port_ComboMode() == HU_COMBO_OFF || PortEnh_BattleIsDemo()) {
        return;
    }
    if (!switching) { // the controller that chose Fight picks the move
        SetContext((s32)(a->state.controller - gControllers), HU_COMBO_CTX_PICK);
        return;
    }
    for (i = 0; i < teams->tagTeamSize && i < 2; i++) { // both trainers of a team, each from their own party
        SetContext(teams->tagTeamMember[i]->controllerPort, teams->tagTeamMember[i]->numberOfPokemonBrought > 3
                                                                ? HU_COMBO_CTX_PICK_WIDE
                                                                : HU_COMBO_CTX_PICK);
    }
}

void PortEnh_ComboQueueMenu(struct ActivePokemon* a, s32 wide) {
    SetContext((s32)(a->state.controller - gControllers), wide ? HU_COMBO_CTX_QUEUE_PICK_WIDE : HU_COMBO_CTX_QUEUE_PICK);
}

void PortEnh_ComboBattleFrame(void) {
    s32 port;
    if (Port_ComboMode() == HU_COMBO_OFF || PortEnh_BattleIsDemo()) {
        return;
    }
    for (port = 0; port < MAXCONTROLLERS; port++) {
        SetContext(port, HU_COMBO_CTX_BATTLE); // (a pick menu's context set this frame wins)
    }
}

// ---- the menus' icons ----

#define GLYPH_W 32 // the glyphs' textures: twice the icons' 16 x 14 (RGBA32, within TMEM), drawn at their size
#define GLYPH_H 28

int PortEnh_ComboIcon(int port, uint16_t button, int wide, int x, int y, int h) {
    static u8 sGlyphs[HU_GLYPH_COUNT][GLYPH_W * GLYPH_H * 4];
    static u8 sReady[HU_GLYPH_COUNT];
    hu_glyph g;

    if (port < 0 || port >= MAXCONTROLLERS || !hu_combo_active(&sCombo[port])) {
        return 0;
    }
    g = hu_combo_glyph_for((hu_glyph_style)Port_Enh_ComboGlyphs(), button, wide != 0);
    if (g == HU_GLYPH_NONE) {
        return 0;
    }
    if (!sReady[g]) {
        hu_combo_glyph_render(g, GLYPH_W, GLYPH_H, sGlyphs[g]);
        sReady[g] = 1;
    }
    y -= (GLYPH_H / 2 - h) / 2; // the A / B icons are 12 high: centred on theirs
    gDPPipeSync(gDisplayListHead++);
    gDPSetCycleType(gDisplayListHead++, G_CYC_1CYCLE);
    gDPSetRenderMode(gDisplayListHead++, G_RM_XLU_SURF, G_RM_XLU_SURF2);
    gDPSetCombineMode(gDisplayListHead++, G_CC_DECALRGBA, G_CC_DECALRGBA);
    gDPLoadTextureBlock(gDisplayListHead++, sGlyphs[g], G_IM_FMT_RGBA, G_IM_SIZ_32b, GLYPH_W, GLYPH_H, 0,
                        G_TX_NOMIRROR | G_TX_CLAMP, G_TX_NOMIRROR | G_TX_CLAMP, G_TX_NOMASK, G_TX_NOMASK, G_TX_NOLOD,
                        G_TX_NOLOD);
    gSPTextureRectangle(gDisplayListHead++, x * 4, y * 4, (x + GLYPH_W / 2) * 4, (y + GLYPH_H / 2) * 4,
                        G_TX_RENDERTILE, 0, 0, 2 << 10, 2 << 10);
    gSPDisplayList(gDisplayListHead++, gUiMaskedTextureDL); // the icons' own state again, for the ones after this
    return 1;
}
