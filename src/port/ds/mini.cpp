// The running mini-game on its way from enhancements/mini_games.c to the lower screen (MiniGames.java).
#include "panel.h"
#include "mini_records.h"
#include "../language_prompt.h"
#include <libultraship/bridge/consolevariablebridge.h>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <map>
#include <mutex>
#include <string>
#include <jni.h>
#include <nlohmann/json.hpp>

namespace {
using Clock = std::chrono::steady_clock;
using Json = nlohmann::json;
std::mutex lock;
std::string texts;
int textsOf = 0;
DsMiniGame state{};
Clock::time_point published{};
bool shown = false;
MiniRecords records;               // game thread
std::atomic<int> unsaved[DS_MINI_SANDSHREW + 1];

std::string RecordKey(int game) { return "gDS.Record.Mini" + std::to_string(game); }

// A game publishes with every picture, also while it is paused. Its end says nothing.
bool Current() { return shown && Clock::now() - published < std::chrono::seconds(1); }
}

void StadionDsMiniJudge(DsMiniGame* now) {
    const int value = records.judge(*now), waiting = unsaved[now->game];
    now->record = waiting ? waiting : CVarGetInteger(RecordKey(now->game).c_str(), 0);
    if (value > 0 && MiniRecords::better(now->game, value, now->record)) {
        unsaved[now->game] = now->record = value;
        records.beaten();
    }
    now->fresh = records.isFresh();
}

// Like DsTools::pump, and called beside it: only the window thread changes CVars.
void StadionDsSaveMiniRecords() {
    bool changed = false;
    for (int game = 0; game <= DS_MINI_SANDSHREW; ++game) {
        int value = unsaved[game];
        if (!value) continue;
        CVarSetInteger(RecordKey(game).c_str(), value);
        unsaved[game].compare_exchange_strong(value, 0); // the setting is there before the waiting value goes
        changed = true;
    }
    if (changed) CVarSave();
}

// The texts are read again after a break, so they follow a change of the text language.
int StadionDsMiniStarts(int game) {
    std::lock_guard<std::mutex> guard(lock);
    const bool starts = textsOf != game || !Current();
    textsOf = game;
    return starts;
}

void StadionDsPublishMiniTexts(const DsMiniTexts* t) {
    Json help = Json::array(), shared = Json::array();
    for (int i = 0; i < t->lines; ++i) help.push_back(t->help[i]);
    for (const auto& s : t->shared) shared.push_back(s);
    const auto language = Port::TextTargetLanguage();
    for (const char* id : {"DS_RECORD", "DS_RECORD_NEW", "DS_RECORD_SEQUENCE"}) shared.push_back(Port::PortText(id, language));
    auto bytes = Json({t->title, help, Json::array({t->actions[0], t->actions[1]}), shared})
                     .dump(-1, ' ', false, Json::error_handler_t::replace);
    std::lock_guard<std::mutex> guard(lock);
    texts.swap(bytes);
}

void StadionDsPublishMini(const DsMiniGame* next) {
    std::lock_guard<std::mutex> guard(lock);
    state = *next;
    published = Clock::now();
    shown = true;
}

void StadionDsMiniTextJp(int index, char* out, int size) {
    static const auto cells = [] { // game thread only, and read once
        std::map<int, std::string> found;
        const auto rows = Port::ParseCsv(Port::ArchiveText("translation/en.csv"));
        size_t column = 0;
        while (!rows.empty() && column < rows[0].size() && rows[0][column] != "jp") ++column;
        for (const auto& row : rows) {
            int entry;
            if (row.size() > column && std::sscanf(row[0].c_str(), "T1D_%3d", &entry) == 1) found[entry] = row[column];
        }
        return found;
    }();
    const auto cell = cells.find(index);
    std::snprintf(out, static_cast<size_t>(size), "%s", cell == cells.end() ? "" : cell->second.c_str());
}

#define MINI_JNI(name) Java_com_teamhippodrome_stadion_MiniGames_##name

// The fields of DsMiniGame in their order, or null outside the games
extern "C" JNIEXPORT jintArray JNICALL MINI_JNI(state)(JNIEnv* env, jclass) {
    static_assert(sizeof(DsMiniGame) == 25 * sizeof(jint));
    DsMiniGame now;
    {
        std::lock_guard<std::mutex> guard(lock);
        if (!Current() || !StadionDsVisible()) return nullptr;
        now = state;
    }
    auto result = env->NewIntArray(25);
    if (result) env->SetIntArrayRegion(result, 0, 25, reinterpret_cast<const jint*>(&now));
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL MINI_JNI(texts)(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(lock);
    auto result = env->NewByteArray(static_cast<jsize>(texts.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(texts.size()),
                                        reinterpret_cast<const jbyte*>(texts.data()));
    return result;
}
