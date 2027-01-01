#pragma once
// What the setup assistant recommends (launcher: Files & help > Stadion DS > Assistant, and once on a new install).
// Only the answers and the settings they lead to; launcher.cpp asks, shows the list and stores what stays ticked.
#include <functional>
#include <string>
#include <vector>

namespace DsAssistant {
constexpr const char* kPending = "gDS.SetupPending"; // a new install: the assistant opens by itself (Engine.cpp)

enum Device { TwoScreens, OneTouch, OnePad };
enum Difficulty { Easiest, Original, Harder, Hardest };
enum Help { Full, Infos, None };
struct Answers {
    int device = TwoScreens, difficulty = Easiest, help = Full;
};

// One line of the list: settings that are changed together. The first one's value is the one shown.
enum Group { Cups, Panel, Split, Touch, Advice, Team, Pick, Suggest, Create, Matchup, Details, SwitchKo, MewRentals, Mewtwo,
             Castle, OpponentExp, RentalExp, GameInfo };
struct Setting {
    std::string key;
    int value, initial; // recommended; what the setting is when it was never chosen
};
struct Change {
    Group group;
    std::vector<Setting> settings;
    int from = 0;       // the first setting's value now
    bool mixed = false; // the settings are not all at the value the line shows as the present one
    bool on = true;     // ticked
};
using Read = std::function<int(const std::string& key, int initial)>; // CVarGetInteger

// The values of hippodrome-utils' enums used here (launcher.cpp checks them)
constexpr int kMewtwoOff = 0, kMewtwoEasy = 1, kMewtwoHard = 3, kMewtwoKaizo = 5;
constexpr int kCastleOff = 0, kCastleOn = 1, kCastleCup = 2;
constexpr int kExpVanilla = 0, kExpHard = 4, kExpKaizo = 5;

// The lines whose settings differ from what the answers lead to.
inline std::vector<Change> Recommend(const Answers& a, bool hasPad, const Read& read) {
    std::vector<Change> out;
    const auto add = [&](Group group, std::vector<Setting> settings) {
        Change change{ group, std::move(settings) };
        size_t differ = 0;
        for (const Setting& s : change.settings) differ += read(s.key, s.initial) != s.value;
        if (differ == 0) return;
        change.from = read(change.settings[0].key, change.settings[0].initial);
        change.mixed = differ != change.settings.size();
        out.push_back(std::move(change));
    };
    // whatever the answers are
    add(Cups, { { "gDS.UltraCup", 1, 0 }, { "gDS.JuniorCup", 1, 0 } });

    if (a.device != OnePad) add(Panel, { { "gDS.Panel", 1, 1 } });
    add(Split, { { "gDS.Split", a.device == OneTouch, 0 } });
    if (a.device == TwoScreens && !hasPad) add(Touch, { { "gDS.Touch", 1, 0 } });

    if (a.device != OnePad) { // these are on the panel
        const int infos = a.help != None, full = a.help == Full;
        add(Advice, { { "gDS.Advice", full, 0 } });
        add(Team, { { "gDS.Team", full, 0 } });
        add(Pick, { { "gDS.Pick", infos, 0 } });
        add(Suggest, { { "gDS.Suggest", full, 0 } });
        add(Create, { { "gDS.Create", full && a.difficulty != Hardest, 0 } }); // (they would make it easy again)
        add(Matchup, { { "gDS.Matchup", infos, 0 }, { "gDS.Foe", infos, 0 } });
        add(Details, { { "gDS.Details", infos, 0 }, { "gDS.Stages", infos, 0 }, { "gDS.Animate", infos, 0 } });
    }

    const int easiest = a.difficulty == Easiest;
    add(SwitchKo, { { "gEnhancements.KoChoice", easiest, 0 }, { "gEnhancements.KoPreview", easiest, 0 } });
    add(MewRentals, { { "gEnhancements.MewRentals", easiest, 0 } });
    add(Mewtwo, { { "gEnhancements.HarderMewtwo", a.difficulty == Hardest ? kMewtwoKaizo
                    : a.difficulty == Harder ? kMewtwoHard : kMewtwoOff, kMewtwoEasy } });
    const bool castle = a.difficulty == Easiest || a.difficulty == Harder;
    if (!castle || read("gEnhancements.GlcContinues", kCastleOn) != kCastleCup) // (its cup format has continues too)
        add(Castle, { { "gEnhancements.GlcContinues", castle ? kCastleOn : kCastleOff, kCastleOn } });
    // the opponents get at least this much, the rentals at most
    const std::string exp = "gEnhancements.StatExpDifficulty.";
    add(OpponentExp, { { exp + "Opponent.Min.Mode", a.difficulty == Hardest ? kExpKaizo
                         : a.difficulty == Harder ? kExpHard : kExpVanilla, kExpVanilla },
                       { exp + "Opponent.Max.Mode", kExpVanilla, kExpVanilla } });
    add(RentalExp, { { exp + "Rental.Max.Mode", a.difficulty == Hardest ? kExpKaizo : kExpVanilla, kExpVanilla },
                     { exp + "Rental.Min.Mode", kExpVanilla, kExpVanilla } });
    const int game = a.help != None;
    add(GameInfo, { { "gEnhancements.SummaryBars", game, 1 }, { "gEnhancements.TrainerMemory", game, 1 } });
    return out;
}
} // namespace DsAssistant
