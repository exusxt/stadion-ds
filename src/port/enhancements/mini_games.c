// The mini-games of the Kids Club on the lower screen (Stadion DS, Android only; MiniGames.java).
// Each game's draw function calls StadionDsMiniFrame with its own state, once per picture. What all of them share (wins,
// strength, who plays) comes from minigame_hud, the instructions from the game's own text. Compiled with the game code.
#ifdef __ANDROID__
#include "global.h"
#include "src/fragments/minigame_hud/minigame_hud.h"
#include "src/text_system.h"
#include <string.h>

#include "StadionPort.h"
#include "../ds/panel.h"

// The entries of text file 0x1D with a game's title, its instructions and what its buttons do.
#define LINES 4
#define ACTIONS 2
typedef struct {
    u8 game, title, help[LINES], actions[ACTIONS]; // 0: none
} MiniText;
static const MiniText sTexts[] = {
    { DS_MINI_MAGIKARP, 0x07, { 0x16, 0x17, 0x18 }, { 0x19 } },
    { DS_MINI_CLEFAIRY, 0x08, { 0x1B, 0x1C }, { 0x1D } },
    { DS_MINI_RATTATA, 0x09, { 0x24, 0x25, 0x26 }, { 0x27, 0x19 } },
    { DS_MINI_DROWZEE, 0x0A, { 0x29, 0x2A }, { 0x2B } },
    { DS_MINI_DYNAMO, 0x0B, { 0x2D, 0x2E, 0x2F }, { 0x30 } },
    { DS_MINI_SUSHI, 0x0C, { 0x32, 0x33 }, { 0x34, 0x35 } },
    { DS_MINI_EKANS, 0x0D, { 0x3F, 0x40, 0x41 }, { 0x42, 0x43 } },
    { DS_MINI_METAPOD, 0x0E, { 0x45, 0x46, 0x47, 0x48 }, { 0x49 } },
    { DS_MINI_SANDSHREW, 0x0F, { 0x4B, 0x4C, 0x4D }, { 0x4E } },
};

static int Read(DsMiniText* out, const u8* from, int count) {
    int i, n = 0;
    for (i = 0; i < count; i++) {
        if (from[i] == 0) continue;
#if defined(VERSION_JP)
        StadionDsMiniTextJp(from[i], out[n], sizeof(DsMiniText)); // that ROM has its instructions in its code
#else
        Port_TextToUtf8(Text_GetString(NULL, 0, gMinigameText, from[i]), out[n], sizeof(DsMiniText));
#endif
        n++;
    }
    return n;
}

static void Texts(int game) {
    static const u8 shared[DS_MINI_SHARED] = { 0x5D, 0x13, 0x14, 0x06, 0x05, 0x04, 0x03 };
    static DsMiniTexts texts;
    u32 i;
    memset(&texts, 0, sizeof texts);
    for (i = 0; i < ARRAY_COUNT(sTexts); i++) {
        if (sTexts[i].game != game) continue;
        Read(&texts.title, &sTexts[i].title, 1);
        texts.lines = Read(texts.help, sTexts[i].help, LINES);
        Read(texts.actions, sTexts[i].actions, ACTIONS);
    }
    Read(texts.shared, shared, DS_MINI_SHARED);
    StadionDsPublishMiniTexts(&texts);
}

void StadionDsMiniFrame(int game, int phase, int seconds, const int score[4], const int extra[4]) {
    DsMiniGame now;
    int i;
    if (D_8780FC92 != 0) return; // the game is being left
    now.game = game;
    now.phase = phase;
    now.paused = D_8780FC94 != 0;
    now.seconds = phase == DS_MINI_PLAY ? seconds : -1;
    now.tournament = D_8780FA2A != 0;
    now.goal = D_8780FA3A;
    now.level = D_8780FA38;
    for (i = 0; i < 4; i++) {
        now.human[i] = D_8780FA30[i] == 0;
        now.wins[i] = D_8780FA40[i];
        now.score[i] = score[i];
        now.extra[i] = extra != NULL ? extra[i] : 0;
    }
    StadionDsMiniJudge(&now); // also counts while nobody looks at the panel
    if (!StadionDsVisible()) return;
    if (StadionDsMiniStarts(game)) Texts(game);
    StadionDsPublishMini(&now);
}
#endif
