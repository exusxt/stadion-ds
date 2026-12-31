// The pick screen's Pokémon and party on their way to the lower screen, and its taps on the way back (panel.h).
#include "panel.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <chrono>
#include <mutex>
#include <string>
#include <jni.h>
#include <nlohmann/json.hpp>

namespace {
using Clock = std::chrono::steady_clock;
using Json = nlohmann::json;
std::mutex lock;
std::string pool;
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
        mons.push_back({m.name, m.species, m.level, m.source, m.moves, m.stats});
    }
    for (int i = 0; i < p->trainers; ++i) {
        Json team = Json::array();
        for (const auto& mon : p->foes[i]) if (mon[0]) team.push_back(Json::array({mon[0], mon[1]}));
        foes.push_back(team);
    }
    for (const auto& m : p->moves) moves.push_back({m.name, m.type, m.value, m.accuracy});
    auto bytes = Json({mons, foes, moves, p->rentals, p->rule, p->ball, p->round2, p->minLevel, p->maxLevel,
                       p->levelCap, p->unique, p->registering, p->suggest}).dump(-1, ' ', false, Json::error_handler_t::replace);
    std::lock_guard<std::mutex> guard(lock);
    pool.swap(bytes);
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
