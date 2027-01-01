// The custom cups' switches, texts and progress (StadionPort.h). The game side, with the trainers and rentals, is in
// src/port/enhancements/custom_cups.c.
#include "../StadionPort.h"
#include "../language_prompt.h"
#include "../rom_version.h"

#include <cstdio>
#include <filesystem>
#include <map>
#include <string>
#include <vector>

#include <libultraship/bridge.h>

extern "C" const char* Port_FlashFilePath(void);

namespace {

int gCup = DS_CUP_NONE;
int gNamed = -1; // StadionDsNameCup

// ---- texts (translation/ds_cups.csv) ----

using Rows = std::map<std::string, std::map<std::string, std::string>>; // id, language

Rows& Texts() {
    static Rows rows = [] {
        Rows all;
        const auto csv = Port::ParseCsv(Port::ArchiveText("translation/ds_cups.csv"));
        for (size_t r = 1; r < csv.size(); ++r)
            for (size_t c = 1; c < csv[r].size() && c < csv[0].size(); ++c) all[csv[r][0]][csv[0][c]] = csv[r][c];
        return all;
    }();
    return rows;
}

const std::string& Cell(const std::string& id, const std::string& lang) {
    Rows& rows = Texts();
    static const std::string none;
    const auto row = rows.find(id);
    if (row == rows.end()) return none;
    const auto cell = row->second.find(lang);
    return cell != row->second.end() && !cell->second.empty() ? cell->second : row->second["en"];
}

// ---- progress: <save>.cups, one line for each cup: its name, the divisions cleared in Round 1 and in Round 2 ----

const char* const kNames[] = { "", "ultra", "junior" };
int gClears[3][2];
bool gLoaded = false;

std::string ProgressPath() {
    return std::string(Port_FlashFilePath()) + ".cups";
}

void Load() {
    if (gLoaded) return;
    gLoaded = true;
    FILE* f = fopen(ProgressPath().c_str(), "r");
    if (f == nullptr) return;
    char name[16];
    int one, two;
    while (fscanf(f, "%15s %d %d", name, &one, &two) == 3) {
        for (int cup = DS_CUP_ULTRA; cup <= DS_CUP_JUNIOR; ++cup) {
            if (std::string(name) != kNames[cup]) continue;
            gClears[cup][0] = one < 0 ? 0 : one > 4 ? 4 : one;
            gClears[cup][1] = two < 0 ? 0 : two > 4 ? 4 : two;
        }
    }
    fclose(f);
}

void Save() { // through a second file, so a power cut never leaves half of it
    const std::string path = ProgressPath(), part = path + ".new";
    FILE* f = fopen(part.c_str(), "w");
    bool ok = f != nullptr;
    for (int cup = DS_CUP_ULTRA; ok && cup <= DS_CUP_JUNIOR; ++cup)
        ok = fprintf(f, "%s %d %d\n", kNames[cup], gClears[cup][0], gClears[cup][1]) > 0;
    if (f != nullptr && fclose(f) != 0) ok = false;
    std::error_code ec;
    if (ok) std::filesystem::rename(std::filesystem::u8path(part), std::filesystem::u8path(path), ec);
    if (!ok || ec) fprintf(stderr, "[ds-cups] could not write %s\n", path.c_str());
}

std::string TeamsPath() {
    return std::string(Port_FlashFilePath()) + ".cupteams";
}

bool Known(int cup) {
    return cup == DS_CUP_ULTRA || cup == DS_CUP_JUNIOR;
}

} // namespace

extern "C" int StadionDsCup(void) {
    return gCup;
}

extern "C" void StadionDsSetCup(int cup) {
    gCup = Known(cup) ? cup : DS_CUP_NONE;
}

extern "C" int StadionDsCupOn(int cup) {
    if (Port::LoadedRomVersion() == PORT_ROM_JP) return 0;
    return cup == DS_CUP_ULTRA    ? CVarGetInteger("gDS.UltraCup", 0) != 0
           : cup == DS_CUP_JUNIOR ? CVarGetInteger("gDS.JuniorCup", 0) != 0
                                  : 0;
}

extern "C" int StadionDsCupMaxLevel(void) {
    return gCup == DS_CUP_ULTRA ? 75 : gCup == DS_CUP_JUNIOR ? 40 : 100;
}

extern "C" int StadionDsTeamGroup(int ruleCategory) {
    return gCup == DS_CUP_NONE ? ruleCategory : DS_TEAM_BANK * 4 + gCup - 1;
}

extern "C" int StadionDsTeamsFile(void* data, uint32_t size, int write) {
    const std::string path = TeamsPath(), part = path + ".new";
    FILE* f = fopen((write ? part : path).c_str(), write ? "wb" : "rb");
    if (f == nullptr) {
        if (write) fprintf(stderr, "[ds-cups] could not write %s\n", path.c_str());
        return 0;
    }
    bool ok = (write ? fwrite(data, 1, size, f) : fread(data, 1, size, f)) == size;
    if (fclose(f) != 0) ok = false;
    std::error_code ec;
    if (write && ok) std::filesystem::rename(std::filesystem::u8path(part), std::filesystem::u8path(path), ec);
    if (!ok || ec) fprintf(stderr, "[ds-cups] could not %s %s\n", write ? "write" : "read", path.c_str());
    return ok && !ec;
}

extern "C" void StadionDsEraseCups(void) {
    gLoaded = true;
    for (auto& cup : gClears) cup[0] = cup[1] = 0;
    std::error_code ec;
    std::filesystem::remove(std::filesystem::u8path(ProgressPath()), ec);
    std::filesystem::remove(std::filesystem::u8path(TeamsPath()), ec);
}

extern "C" int StadionDsCupClears(int cup, int round2) {
    Load();
    return Known(cup) ? gClears[cup][round2 != 0] : 0;
}

extern "C" void StadionDsSetCupClears(int cup, int round2, int clears) {
    Load();
    if (!Known(cup) || clears > 4 || clears <= gClears[cup][round2 != 0]) return;
    gClears[cup][round2 != 0] = clears;
    Save();
}

extern "C" const char* StadionDsCupText(const char* id, int upper) {
    // kept for the whole run, so the pointers stay valid
    static std::map<std::string, std::string> cache;
    const std::string lang = Port::TextTargetLanguage();
    const std::string key = lang + (upper ? "^" : "|") + id;
    auto it = cache.find(key);
    if (it == cache.end()) {
        const std::string& text = Cell(id, lang);
        it = cache.emplace(key, Port::TextEncode(upper ? Port::TextUpper(text) : text)).first;
    }
    return it->second.c_str();
}

extern "C" const char* StadionDsCupCharacters(void) {
    static std::string all;
    all.clear();
    for (const auto& [id, cells] : Texts())
        if (id.rfind("CUP_NAME_", 0) == 0) all += Port::TextUpper(Cell(id, Port::TextTargetLanguage()));
    return all.c_str();
}

extern "C" const char* StadionDsCupName(int cup) {
    return StadionDsCupText(cup == DS_CUP_JUNIOR ? "CUP_JUNIOR" : "CUP_ULTRA", 1);
}

extern "C" void StadionDsNameCup(int cup) {
    gNamed = cup;
}

extern "C" const char* StadionDsCupTableText(uint32_t table, uint32_t index) {
    // The Prime Cup in the western message tables (as Port_NcTableText's: by mode or rule category)
    static const struct {
        uint32_t table, index;
    } kPrime[] = {
        { 0x0E, 5 },  // Transfer Pak check
        { 0x1A, 69 }, // team entry
        { 0x1B, 5 },  // battle prep
        { 0x1F, 12 }, // victory palace and Transfer Pak select
        { 0x20, 80 }, // rental rules
    };
    const int cup = gNamed >= 0 ? gNamed : gCup;
    if (!Known(cup)) return nullptr;
    for (const auto& slot : kPrime)
        if (slot.table == table && slot.index == index) return StadionDsCupName(cup);
    if (table == 0x20 && gCup != DS_CUP_NONE) { // the rule list's lines about levels and who may enter
        const bool junior = gCup == DS_CUP_JUNIOR;
        switch (index) {
            case 24: return StadionDsCupText(junior ? "CUP_JUNIOR_RULE" : "CUP_ULTRA_RULE", 0);
            case 51:
            case 66: return StadionDsCupText(junior ? "CUP_JUNIOR_RULE_MORE" : "CUP_ULTRA_RULE_MORE", 0);
            case 25: return junior ? StadionDsCupText("CUP_JUNIOR_WHO", 0) : nullptr;
            case 52: return junior ? StadionDsCupText("CUP_JUNIOR_WHO_MORE", 0) : nullptr;
            default: break;
        }
    }
    return nullptr;
}
