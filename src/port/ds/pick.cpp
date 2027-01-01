// The pick screen's Pokémon and party on their way to the lower screen, and its taps on the way back (panel.h).
#include "panel.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <mutex>
#include <string>
#include <vector>
#include <jni.h>
#include <nlohmann/json.hpp>

namespace {
using Clock = std::chrono::steady_clock;
using Json = nlohmann::json;
std::mutex lock;
std::string pool;
std::vector<std::array<unsigned char, 4>> created; // the moves of the created Pokémon
int generation = 0;
DsPickState state{};
Clock::time_point published{};
bool shown = false;
struct {
    int action = 0;
    std::array<int, 6> values{};
    Clock::time_point deadline{};
} tap;
std::atomic<unsigned> buttons{0};
std::atomic<Clock::rep> buttonsUntil{0};

// The screen publishes every frame. A reset of the game ends it without a word.
bool Current() { return shown && Clock::now() - published < std::chrono::seconds(1); }
}

void StadionDsPublishPool(const DsPickPool* p) {
    Json mons = Json::array(), foes = Json::array(), moves = Json::array();
    for (int i = 0; i < p->count; ++i) {
        const auto& m = p->mons[i];
        Json known = m.moves;
        if (i >= p->created) { // all that it can learn
            known = Json::array();
            for (int move = 1; move < DS_PICK_MOVES; ++move) {
                if (p->learn[i - p->created][move / 8] >> (move % 8) & 1) known.push_back(move);
            }
        }
        mons.push_back({m.name, m.species, m.level, m.source, known, m.stats});
    }
    for (int i = 0; i < p->trainers; ++i) {
        Json team = Json::array();
        for (const auto& mon : p->foes[i]) if (mon.species) team.push_back(Json::array({mon.species, mon.level, mon.moves, mon.stats}));
        foes.push_back(team);
    }
    for (const auto& m : p->moves) moves.push_back({m.name, m.type, m.power, m.accuracy, m.effect});
    auto bytes = Json({mons, foes, moves, p->rentals, p->rule, p->ball, p->round2, p->minLevel, p->maxLevel,
                       p->levelCap, p->unique, p->registering, p->suggest,
                       p->sleep, p->recharge, p->noFreeze, p->second, p->secondAttack}).dump(-1, ' ', false, Json::error_handler_t::replace);
    std::lock_guard<std::mutex> guard(lock);
    pool.swap(bytes);
    created.clear();
    ++generation;
    tap = {};
}

void StadionDsPublishPick(const DsPickState* next) {
    std::lock_guard<std::mutex> guard(lock);
    state = *next;
    published = Clock::now();
    shown = true;
}

void StadionDsPickEnd() {
    std::lock_guard<std::mutex> guard(lock);
    shown = false;
    tap = {};
}

int StadionDsTakePick(int values[6]) {
    std::lock_guard<std::mutex> guard(lock);
    if (!tap.action) return 0;
    const int action = Clock::now() < tap.deadline ? tap.action : 0;
    std::copy(tap.values.begin(), tap.values.end(), values);
    tap = {};
    return action;
}

unsigned StadionDsPickButtons() {
    const unsigned held = buttons.load();
    return held && Clock::now().time_since_epoch().count() < buttonsUntil.load() ? held : 0;
}

int StadionDsCreatedMoves(int index, unsigned char moves[4]) {
    std::lock_guard<std::mutex> guard(lock);
    if (index < 0 || index >= static_cast<int>(created.size())) return 0;
    std::copy(created[index].begin(), created[index].end(), moves);
    return 1;
}

#define PICK_JNI(name) Java_com_teamhippodrome_stadion_TeamPick_##name

// {pool, screen, may enter, six entries}, or null outside the pick screen
extern "C" JNIEXPORT jintArray JNICALL PICK_JNI(state)(JNIEnv* env, jclass) {
    jint values[9];
    {
        std::lock_guard<std::mutex> guard(lock);
        if (!Current() || !StadionDsVisible()) return nullptr;
        values[0] = generation;
        values[1] = state.screen;
        values[2] = state.canEnter;
        std::copy(state.team, state.team + 6, values + 3);
    }
    auto result = env->NewIntArray(9);
    if (result) env->SetIntArrayRegion(result, 0, 9, values);
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL PICK_JNI(pool)(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(lock);
    auto result = env->NewByteArray(static_cast<jsize>(pool.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(pool.size()),
                                        reinterpret_cast<const jbyte*>(pool.data()));
    return result;
}

extern "C" JNIEXPORT void JNICALL PICK_JNI(send)(JNIEnv* env, jclass, jint from, jint action, jintArray given) {
    std::array<int, 6> values;
    values.fill(-1);
    if (given) env->GetIntArrayRegion(given, 0, std::min<jsize>(6, env->GetArrayLength(given)), values.data());
    std::lock_guard<std::mutex> guard(lock);
    if (!Current() || from != generation) return;
    if (action == DS_PICK_BUTTON) {
        // The game's own questions are answered with its buttons, A or B.
        if (state.screen <= DS_PICK_READY) return;
        buttonsUntil = (Clock::now() + std::chrono::milliseconds(110)).time_since_epoch().count();
        buttons = values[0] ? 0x8000 : 0x4000;
    } else if (state.screen <= DS_PICK_READY && action >= DS_PICK_ADD && action <= DS_PICK_TEAM) {
        // Taken as soon as the list accepts buttons again.
        tap.action = action;
        tap.values = values;
        tap.deadline = Clock::now() + std::chrono::milliseconds(500);
    }
}

extern "C" JNIEXPORT void JNICALL PICK_JNI(create)(JNIEnv* env, jclass, jint from, jintArray given) {
    std::vector<jint> values(given ? env->GetArrayLength(given) : 0);
    if (!values.empty()) env->GetIntArrayRegion(given, 0, static_cast<jsize>(values.size()), values.data());
    std::vector<std::array<unsigned char, 4>> next(values.size() / 4);
    for (size_t i = 0; i < next.size() * 4; ++i) next[i / 4][i % 4] = static_cast<unsigned char>(values[i]);
    std::lock_guard<std::mutex> guard(lock);
    if (from == generation) created.swap(next);
}
