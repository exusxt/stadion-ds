// The mini-games' records: c++ -std=c++17 tools/test_ds_mini_records.cpp -o /tmp/test-records && /tmp/test-records
#include <algorithm>
#include <cstdio>
#ifndef __ANDROID__
#define __ANDROID__ // panel.h is empty without it
#endif
#include "../src/port/ds/mini_records.h"

static int failed = 0;
static void check(const char* what, int got, int want) {
    if (got != want) { ++failed; std::printf("%s: %d instead of %d\n", what, got, want); }
}
static DsMiniGame at(int game, int phase, int mine, int other, int extra = 0) {
    DsMiniGame g{};
    g.game = game; g.phase = phase; g.human[1] = 1; // the second of the four plays, the rest are CPUs
    g.score[1] = mine; g.score[0] = other; g.extra[1] = extra; g.extra[0] = 99;
    return g;
}

int main() {
    MiniRecords r;
    check("points during the game", r.judge(at(DS_MINI_SUSHI, DS_MINI_PLAY, 900, 0)), 0);
    check("points at the end", r.judge(at(DS_MINI_SUSHI, DS_MINI_RESULT, 1450, 2000)), 1450);
    r.beaten();
    check("fresh", r.isFresh(), 1);

    r.judge(at(DS_MINI_RATTATA, DS_MINI_COUNTDOWN, 0, 0));
    check("fresh is over", r.isFresh(), 0);
    for (int i = 0; i < 450; ++i) check("running", r.judge(at(DS_MINI_RATTATA, DS_MINI_PLAY, 99, 100)), 0);
    auto pause = at(DS_MINI_RATTATA, DS_MINI_PLAY, 99, 100);
    pause.paused = 1;
    for (int i = 0; i < 90; ++i) r.judge(pause);
    check("finish after 15 s, the pause left out", r.judge(at(DS_MINI_RATTATA, DS_MINI_PLAY, 100, 100)), 1500);
    check("once", r.judge(at(DS_MINI_RATTATA, DS_MINI_PLAY, 100, 100)), 0);
    check("not again at the end", r.judge(at(DS_MINI_RATTATA, DS_MINI_RESULT, 100, 100)), 0);

    r.judge(at(DS_MINI_DYNAMO, DS_MINI_HELP, 0, 0));
    for (int i = 0; i < 300; ++i) r.judge(at(DS_MINI_DYNAMO, DS_MINI_PLAY, 90, 90));
    check("full with the last step", r.judge(at(DS_MINI_DYNAMO, DS_MINI_RESULT, 100, 90)), 1000);
    r.judge(at(DS_MINI_DYNAMO, DS_MINI_HELP, 0, 0));
    r.judge(at(DS_MINI_DYNAMO, DS_MINI_PLAY, 90, 90));
    check("lost race", r.judge(at(DS_MINI_DYNAMO, DS_MINI_RESULT, 90, 100)), 0);

    r.judge(at(DS_MINI_METAPOD, DS_MINI_PLAY, 40, 0));
    check("won with", r.judge(at(DS_MINI_METAPOD, DS_MINI_RESULT, 40, 0)), 40);
    check("only then", r.judge(at(DS_MINI_METAPOD, DS_MINI_RESULT, 41, 0)), 0);
    check("lost", r.judge(at(DS_MINI_DROWZEE, DS_MINI_RESULT, 0, 12)), 0);

    check("sequence", r.judge(at(DS_MINI_CLEFAIRY, DS_MINI_PLAY, 80, 100, 6)), 6);
    check("no sequence", r.judge(at(DS_MINI_CLEFAIRY, DS_MINI_PLAY, 80, 100, 0)), 0);

    check("faster is better", MiniRecords::better(DS_MINI_SANDSHREW, 900, 1000), 1);
    check("fewer points are not", MiniRecords::better(DS_MINI_EKANS, 9, 10), 0);
    check("the first always counts", MiniRecords::better(DS_MINI_SANDSHREW, 900, 0), 1);
    if (!failed) std::puts("OK");
    return failed != 0;
}
