// Personal records in the mini-games (the game itself keeps none). One per game, from whoever plays by hand. Without
// the port's other parts, for tools/test_ds_mini_records.cpp; mini.cpp keeps the values as gDS.Record.Mini<game>.
#pragma once
#include "panel.h"
#include <algorithm>

class MiniRecords {
    int last = 0, ticks = 0;
    bool over = false, fresh = false, done[4]{};

    static bool race(int game) { return game == DS_MINI_RATTATA || game == DS_MINI_DYNAMO || game == DS_MINI_SANDSHREW; }

public:
    // Once per picture, which is also once per step of the game (30 in a second). Returns a result to be proud of, or 0:
    // points or money, hundredths of a second to the finish, the longest sequence without a mistake (Clefairy), or the
    // percent the winner has left (Drowzee, Metapod).
    int judge(const DsMiniGame& now) {
        if (now.game != last || now.phase == DS_MINI_HELP || now.phase == DS_MINI_COUNTDOWN) {
            last = now.game;
            ticks = 0;
            over = fresh = false;
            std::fill(done, done + 4, false);
            if (now.phase != DS_MINI_PLAY) return 0;
        }
        const bool result = now.phase == DS_MINI_RESULT, first = result && !over;
        const int most = *std::max_element(now.score, now.score + 4);
        int best = 0;
        for (int i = 0; i < 4; ++i) {
            if (!now.human[i]) continue;
            int value = 0;
            if (race(now.game)) {
                if (!done[i] && now.score[i] >= 100) {
                    done[i] = true;
                    value = (ticks * 100 + 15) / 30;
                }
            } else if (now.game == DS_MINI_CLEFAIRY) value = now.phase == DS_MINI_PLAY ? now.extra[i] : 0;
            else if (now.game == DS_MINI_DROWZEE || now.game == DS_MINI_METAPOD) value = first && now.score[i] == most ? most : 0;
            else if (result) value = now.score[i];
            if (value > 0 && (best == 0 || better(now.game, value, best))) best = value;
        }
        over |= result;
        if (now.phase == DS_MINI_PLAY && !now.paused) ++ticks;
        return best;
    }
    static bool better(int game, int value, int than) { return than <= 0 || (race(game) ? value < than : value > than); }
    void beaten() { fresh = true; }
    bool isFresh() const { return fresh; } // until the next round
};
