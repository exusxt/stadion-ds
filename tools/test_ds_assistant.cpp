// What the setup assistant recommends: c++ -std=c++17 tools/test_ds_assistant.cpp -o /tmp/test-assistant && /tmp/test-assistant
#undef NDEBUG
#include "../src/port/ds/assistant.h"
#include <cassert>
#include <cstdio>
#include <map>
using namespace DsAssistant;

static std::map<std::string, int> settings;
static int Get(const std::string& key, int initial) {
    const auto it = settings.find(key);
    return it == settings.end() ? initial : it->second;
}
static const Change* Find(const std::vector<Change>& changes, Group group) {
    for (const Change& c : changes)
        if (c.group == group) return &c;
    return nullptr;
}
static void Apply(const std::vector<Change>& changes) {
    for (const Change& c : changes)
        for (const Setting& s : c.settings) settings[s.key] = s.value;
}

int main() {
    const std::string exp = "gEnhancements.StatExpDifficulty.";
    for (int device = TwoScreens; device <= OnePad; device++)
        for (int difficulty = Easiest; difficulty <= Hardest; difficulty++)
            for (int help = Full; help <= None; help++)
                for (int pad = 0; pad < 2; pad++) {
                    const Answers a{ device, difficulty, help };
                    settings.clear();
                    const auto changes = Recommend(a, pad, Get);
                    assert(Find(changes, Cups)); // recommended with every answer
                    assert(changes.size() <= 20); // two columns of ten
                    Apply(changes);
                    assert(Recommend(a, pad, Get).empty()); // nothing is left to change
                    assert(Get("gDS.Split", 0) == (device == OneTouch));
                    assert(Get("gDS.Touch", 0) == (device == TwoScreens && !pad));
                    assert(Get("gDS.Advice", 0) == (device != OnePad && help == Full));
                    assert(Get("gDS.Create", 0) == (device != OnePad && help == Full && difficulty != Hardest));
                    // from any answers to any others
                    for (int other = 0; other < 36; other++) {
                        const Answers b{ other / 12, other / 3 % 4, other % 3 };
                        settings.clear();
                        Apply(Recommend(b, pad, Get));
                        const auto again = Recommend(a, pad, Get);
                        assert(again.size() <= 20 && !Find(again, Cups));
                        Apply(again);
                        assert(Recommend(a, pad, Get).empty());
                    }
                }

    settings.clear();
    auto hard = Recommend({ TwoScreens, Hardest, None }, true, Get);
    Apply(hard);
    assert(Find(hard, Mewtwo)->from == kMewtwoEasy && Get("gEnhancements.HarderMewtwo", -1) == kMewtwoKaizo);
    assert(Get(exp + "Opponent.Min.Mode", -1) == kExpKaizo && Get(exp + "Rental.Max.Mode", -1) == kExpKaizo);
    assert(!Find(hard, Advice)); // off already: not in the list

    settings = { { "gEnhancements.GlcContinues", kCastleCup }, { "gDS.Foe", 1 } };
    const auto easy = Recommend({ TwoScreens, Easiest, Full }, true, Get);
    assert(!Find(easy, Castle)); // the cup format stays
    assert(Find(easy, Matchup)->mixed && !Find(easy, Advice)->mixed);
    assert(Find(Recommend({ TwoScreens, Hardest, Full }, true, Get), Castle)->from == kCastleCup);
    puts("ok");
}
