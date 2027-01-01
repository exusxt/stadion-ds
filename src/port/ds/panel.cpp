// The presentation reads the same immutable HUD snapshot as the summary bars.
// Only the game thread turns a tap into a button in the current command menu.
#include "panel.h"
#include "port/rom_version.h"
#include "port/Engine.h"
#include <vector>
#include <cstring>
#include "textures.h"
#include "frame_timing.h"
#include "port/enhancements/enhancements.h"
#include <algorithm>
#include <atomic>
#include <chrono>
#include <mutex>
#include <jni.h>
#include <SDL3/SDL_system.h>
#include <libultraship/bridge/consolevariablebridge.h>
#include <nlohmann/json.hpp>

namespace {
using Clock = std::chrono::steady_clock;
std::atomic<bool> visible{false};
std::mutex lock;
struct Tap {
    int code = 0;
    int member = -1;
    bool opened = false;
    bool koChoice = false;
    Clock::time_point deadline{};
} tap;
constexpr unsigned picks[] = {0x4000, 2, 8, 0x8000, 4, 1, 0x20};
}

static std::atomic<int> enabled{-1};
static std::atomic<int> options{0};
static std::atomic<bool> touch{false}; // a tab on the second screen
static std::atomic<int> split{0};      // one screen: 1 with a 4:3 picture, 2 with a 16:9 one
static std::atomic<bool> oled{false};
int StadionDsOled() { return oled.load(); }
void StadionDsSetOled(int on) { oled = on != 0; }
int StadionDsOptions() { return options.load(); }
extern "C" int StadionDsCreating() { // StadionPort.h
    const int all = DS_PICK | DS_SUGGEST | DS_CREATE;
    return (options.load() & all) == all;
}
void StadionDsInitPanel() {
    StadionDsSetOled(CVarGetInteger("gDS.Oled", 0));
    options = (CVarGetInteger("gDS.Details", 0) ? DS_DETAILS : 0) |
              (CVarGetInteger("gDS.Matchup", 0) ? DS_MATCHUP : 0) |
              (CVarGetInteger("gDS.Foe", 0) ? DS_FOE : 0) |
              (CVarGetInteger("gDS.Animate", 0) ? DS_ANIMATE : 0) |
              (CVarGetInteger("gDS.Stages", 0) ? DS_STAGES : 0) |
              (CVarGetInteger("gDS.Team", 0) ? DS_TEAM : 0) |
              (CVarGetInteger("gDS.Pick", 0) ? DS_PICK : 0) |
              (CVarGetInteger("gDS.Suggest", 0) ? DS_SUGGEST : 0) | // these two are only looked at while picking
              (CVarGetInteger("gDS.Create", 0) ? DS_CREATE : 0) |
              (CVarGetInteger("gDS.Advice", 0) ? DS_ADVICE : 0);
    touch = CVarGetInteger("gDS.Touch", 0) != 0;
    enabled = CVarGetInteger("gDS.Panel", 1) != 0;
}
void StadionDsStart() {
    StadionDsInitPanel();
    if (!CVarGetInteger("gDS.Split", 0)) return;
    split = Port::AspectSetting() == 1 ? 2 : 1;
    enabled = 1;
}
int StadionDsTouch() { return StadionDsVisible() && (touch.load() || split.load()); }

// A tap can be over before the game looks: every button stays down for at least this long.
namespace {
constexpr auto kTap = std::chrono::milliseconds(70);
std::mutex padLock;
unsigned padHeld = 0;
Clock::time_point padUntil[16]{};
int padX = 0, padY = 0;
}
unsigned StadionDsPad(int* x, int* y) {
    *x = *y = 0;
    if (!StadionDsTouch()) return 0;
    const auto now = Clock::now();
    std::lock_guard<std::mutex> guard(padLock);
    unsigned pressed = padHeld;
    for (int i = 0; i < 16; ++i) if (now < padUntil[i]) pressed |= 1u << i;
    *x = padX;
    *y = padY;
    return pressed;
}
#define PAD_JNI(name) Java_com_teamhippodrome_stadion_TouchPad_##name
extern "C" JNIEXPORT jboolean JNICALL PAD_JNI(enabled)(JNIEnv*, jclass) { return touch.load(); }
extern "C" JNIEXPORT jint JNICALL PAD_JNI(split)(JNIEnv*, jclass) { return split.load(); }
extern "C" JNIEXPORT void JNICALL PAD_JNI(send)(JNIEnv*, jclass, jint buttons, jint x, jint y) {
    const auto until = Clock::now() + kTap;
    std::lock_guard<std::mutex> guard(padLock);
    for (int i = 0; i < 16; ++i) if ((buttons & ~padHeld) >> i & 1) padUntil[i] = until;
    padHeld = static_cast<unsigned>(buttons) & 0xffff;
    padX = std::clamp<int>(x, -80, 80);
    padY = std::clamp<int>(y, -80, 80);
}
int StadionDsPanelEnabled() { return enabled == 1; }
int StadionDsVisible() { return visible.load() && enabled == 1; }

unsigned StadionDsSelection() {
    if (!visible.load()) return 0;
    std::lock_guard<std::mutex> guard(lock);
    if (tap.code < 30 || tap.code > 36 || Clock::now() >= tap.deadline) return 0;
    return picks[tap.code - 30];
}

int StadionDsAction(int menu, int member, int koChoice) {
    std::lock_guard<std::mutex> guard(lock);
    if (tap.code == 0 || tap.code >= 30 || Clock::now() >= tap.deadline) return 0;
    if (tap.koChoice != bool(koChoice)) {
        tap = {};
        return 0;
    }
    if (koChoice) {
        // Never translate a stale party tap into B at the question (or vice versa).
        const bool prompt = tap.code == 26 || tap.code == 27;
        const bool party = (tap.code >= 20 && tap.code <= 25) || tap.code == 28;
        int result = ((menu == 0 && prompt) || (menu == 2 && party)) ? tap.code : 0;
        tap = {};
        return result;
    }
    const int wanted = tap.code < 20 ? 1 : 2;
    if (!tap.opened && menu == 0) {
        tap.opened = true;
        tap.member = member;
        return wanted;
    }
    if (tap.opened && menu == 0 && tap.member == member) return 0;
    int result = menu == wanted && (!tap.opened || tap.member == member) ? tap.code : 0;
    tap = {};
    return result;
}

#define DS_JNI(name) Java_com_teamhippodrome_stadion_BattlePanel_##name
static std::atomic<bool> leaving{false};
int StadionDsLeaving() { return leaving.load(); }
extern "C" JNIEXPORT void JNICALL DS_JNI(toLauncher)(JNIEnv*, jclass) { leaving = true; }
void StadionDsRestart() {
    auto* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
    auto activity = static_cast<jobject>(SDL_GetAndroidActivity());
    if (env == nullptr || activity == nullptr) return;
    jclass cls = env->GetObjectClass(activity);
    if (jmethodID method = env->GetMethodID(cls, "dsRestart", "()V")) env->CallVoidMethod(activity, method);
    if (env->ExceptionCheck()) env->ExceptionClear(); // (then the app only closes)
    env->DeleteLocalRef(cls);
    env->DeleteLocalRef(activity);
}
extern "C" JNIEXPORT jboolean JNICALL DS_JNI(oledEnabled)(JNIEnv*, jclass) { return oled.load(); }

namespace {
std::vector<uint8_t> cries[152];
std::mutex previewLock;
std::vector<short> preview;
uint64_t cursor = 0;
int sampleRate = 0;

uint32_t Word(const uint8_t* d) {
    return (uint32_t(d[0])<<24) | (d[1]<<16) | (d[2]<<8) | d[3];
}

// audio_bank_init.c: region 4, sequence 0, one stream per species.
// The raw base already accounts for the ROM release and its relocation.
void LoadCries(uint32_t base) {
    uint8_t h[12];
    auto read = [&](uint32_t at) { return Port_RomRead(at,h,sizeof h)==sizeof h; };
    if (!read(base+16) || Word(h)>=0x2000000) return;
    uint32_t region = base + Word(h);
    if (!read(region) || Word(h+4)>=0x2000000) return;
    uint32_t bank = region + Word(h+4);
    if (!read(bank) || (Word(h)&65535)<151) return;
    for (int id=1; id<=151; ++id) {
        if (!read(bank+4+(id-1)*8)) break;
        uint32_t offset=Word(h), len=Word(h+4);
        if (offset>=0x2000000 || len<12 || len>65536) continue;
        auto& bytes=cries[id];
        bytes.resize(len);
        if (Port_RomRead(bank+offset,bytes.data(),len)!=len || std::memcmp(bytes.data(),"MORT",4))
            bytes.clear();
    }
}
}

extern "C" JNIEXPORT jboolean JNICALL DS_JNI(cry)(JNIEnv*, jclass, jint id) {
    std::vector<short> pcm;
    int rate=0;
    if (id!=0) {
        if (id<1 || id>151 || cries[id].empty()) return false;
        const auto& bytes=cries[id];
        rate=Word(bytes.data()+4)&65535;
        if (rate<8000 || rate>48000) return false;
        pcm.resize(160*512);
        int n=StadionDsDecodeCry(bytes.data(),bytes.size(),pcm.data(),pcm.size());
        if (!n) return false;
        pcm.resize(n);
    }
    std::lock_guard<std::mutex> guard(previewLock);
    preview.swap(pcm);
    cursor=0;
    sampleRate=rate;
    return true;
}

const void* StadionDsMixCry(const void* data, unsigned bytes, int frequency, int gain) {
    std::unique_lock<std::mutex> guard(previewLock,std::try_to_lock);
    if (!guard || preview.empty() || frequency<=0) return data;
    // Mix into a host copy. Neither the game buffer nor its audio timing changes.
    static thread_local std::vector<short> mixed;
    mixed.resize(bytes/2);
    std::memcpy(mixed.data(),data,bytes);
    for (size_t i=0; i+1<mixed.size(); i+=2) {
        size_t pos=cursor/frequency;
        if (pos>=preview.size()) { preview.clear(); break; }
        int sample=(int(preview[pos])*gain)/65536;
        for (size_t ch=i; ch<=i+1; ++ch)
            mixed[ch]=static_cast<short>(std::clamp(mixed[ch]+sample,-32768,32767));
        cursor+=sampleRate;
    }
    return mixed.data();
}

static std::string catalog;
void StadionDsPublishCatalog(const DsCatalog* dex) {
    using Json = nlohmann::json;
    Json entries = Json::array({nullptr});
    for (int id = 1; id <= 151; ++id) {
        entries.push_back({dex->names[id], dex->icons[id], dex->typing[id][0],
                           dex->typing[id][1], dex->stats[id]});
    }
    Json types = Json::array();
    for (const auto& name : dex->types) types.push_back(name);
    auto bytes = Json({entries, types, dex->chart}).dump(-1, ' ', false, Json::error_handler_t::replace);
    std::lock_guard<std::mutex> guard(lock);
    LoadCries(dex->audioBase);
    catalog.swap(bytes);
}

static std::atomic<bool> running{false};
void StadionDsBooted() { running = true; }
int StadionDsRunning() { return running.load(); }
extern "C" JNIEXPORT jboolean JNICALL DS_JNI(running)(JNIEnv*, jclass) { return StadionDsRunning() != 0; }

extern "C" JNIEXPORT jbyteArray JNICALL DS_JNI(catalog)(JNIEnv* env, jclass) {
    std::lock_guard<std::mutex> guard(lock);
    if (catalog.empty()) return nullptr;
    auto result = env->NewByteArray(catalog.size());
    if (result) env->SetByteArrayRegion(result, 0, catalog.size(), reinterpret_cast<const jbyte*>(catalog.data()));
    return result;
}

extern "C" JNIEXPORT jintArray JNICALL DS_JNI(stats)(JNIEnv* env, jclass) {
    jint values[5];
    StadionDsStats(values);
    auto result = env->NewIntArray(5);
    if (result) env->SetIntArrayRegion(result, 0, 5, values);
    return result;
}
extern "C" JNIEXPORT void JNICALL DS_JNI(timing)(JNIEnv*, jclass, jlong ns, jboolean frame) { DsTiming::panel(ns, frame); }
extern "C" JNIEXPORT jint JNICALL DS_JNI(setting)(JNIEnv*, jclass) { return enabled.load(); }
extern "C" JNIEXPORT void JNICALL DS_JNI(visible)(JNIEnv*, jclass, jboolean on) {
    std::lock_guard<std::mutex> guard(lock);
    tap = {};
    visible = on;
}

extern "C" JNIEXPORT void JNICALL DS_JNI(press)(JNIEnv*, jclass, jint code) {
    PortEnhBattleView v;
    if (!StadionDsVisible() || !Port_Enh_LatestBattle(&v) || v.viewer != 0) return;
    if (v.dsKoChoice == 3) return; // CPU still deciding
    const bool party = v.dsKoChoice != 1 && code >= 20 && code <= 25;
    const bool command = v.dsKoChoice == 1 ? code == 26 || code == 27
                       : v.dsKoChoice == 2 ? code == 28 : code >= 10 && code <= 14;
    if (!v.orderSelect && !v.dsKoChoice) {
        if (code == 14 && v.dsLock < DS_LOCK_BIDE) return; // only when there is no move to choose
        if (code >= 10 && code <= 13 && (v.dsLock || v.dsBlocked[code - 10])) return;
        if (party && v.dsStuck) return;
    }
    if (v.orderSelect ? (code < 30 || code > 36) : !(party || command)) return;
    std::lock_guard<std::mutex> guard(lock);
    tap = {code, -1, false, bool(v.dsKoChoice), Clock::now() + std::chrono::milliseconds(v.orderSelect ? 110 : 350)};
}

extern "C" JNIEXPORT jintArray JNICALL DS_JNI(icon)(JNIEnv* env, jclass, jint key) {
    const auto* rgba = Port_Enh_CardIcon(static_cast<uint32_t>(key));
    if (!rgba) return nullptr;
    constexpr int n = PORT_ENH_ICON * PORT_ENH_ICON;
    jint pixels[n];
    for (int i = 0; i < n; ++i, rgba += 4) {
        pixels[i] = static_cast<jint>((uint32_t(rgba[3]) << 24) | (rgba[0] << 16) | (rgba[1] << 8) | rgba[2]);
    }
    auto result = env->NewIntArray(n);
    if (result) env->SetIntArrayRegion(result, 0, n, pixels);
    return result;
}

extern "C" JNIEXPORT jbyteArray JNICALL DS_JNI(snapshot)(JNIEnv* env, jclass) {
    PortEnhBattleView v;
    if (!StadionDsVisible() || !Port_Enh_LatestBattle(&v) || v.viewer != 0) return nullptr;
    nlohmann::json team = nlohmann::json::array(), moves = nlohmann::json::array();
    nlohmann::json advice = nlohmann::json::array(); // per team row: attack, defense, best move, its type, stats raised
    const auto& side = v.sides[0];
    // Summary cards follow the original roster. In battle the switch buttons
    // follow pokemonPicked instead. Keep card indices for all data and actions.
    int cards[HU_SIDE_MAX], count = 0;
    for (int i = 0; i < side.count; ++i) {
        if (v.orderSelect || (side.cards[i].flags & HU_CARD_F_PICKED)) cards[count++] = i;
    }
    if (!v.orderSelect) {
        std::sort(cards, cards + count, [&](int a, int b) {
            // Unmapped cards (e.g. tag teams) retain their relative order.
            const int x = v.dsParty[a] ? v.dsParty[a] : HU_SIDE_MAX + 1;
            const int y = v.dsParty[b] ? v.dsParty[b] : HU_SIDE_MAX + 1;
            return x == y ? a < b : x < y;
        });
    }
    for (int row = 0; row < count; ++row) {
        const int i = cards[row];
        const auto& c = side.cards[i];
        const bool active = c.flags & HU_CARD_F_ACTIVE;
        int action = v.orderSelect ? 30 + i : (!active && c.hp && v.dsParty[i] ? 19 + v.dsParty[i] : 0);
        if (v.dsKoChoice == 1 || v.dsKoChoice == 3 || (!v.orderSelect && v.dsStuck)) action = 0;
        team.push_back({v.names[0][i], c.level, c.hp, c.max_hp, c.status, active,
                        v.iconKey[0][i], action, bool(c.flags & HU_CARD_F_PICKED)});
        if (v.dsAdvice) {
            advice.push_back({v.dsAttack[i], v.dsDefense[i], v.dsBestMove[i], v.dsBestType[i], active && v.dsRaised});
        }
        if (active && !v.orderSelect && !v.dsKoChoice) {
            for (int k = 0; k < 4; ++k)
                moves.push_back({v.dsMoveName[k][0] ? v.dsMoveName[k] : v.moves[0][i][k], v.dsPP[k],
                                 v.dsMoveName[k][0] ? v.dsMoveType[k] : v.moveTypes[0][i][k],
                                 v.dsQuarter[k], v.dsType[k], v.dsPower[k], v.dsAccuracy[k], v.dsDescription[k], bool(v.dsBlocked[k])});
        }
    }
    nlohmann::json foe = nlohmann::json::array();
    int species = 0;
    if (!v.orderSelect) {
        for (int i = 0; i < v.sides[1].count; ++i) {
            const auto& c = v.sides[1].cards[i];
            if (!(c.flags & HU_CARD_F_ACTIVE)) continue;
            species = c.species;
            if (!(v.dsOptions & DS_FOE)) break;
            foe = {v.names[1][i], c.hp, c.max_hp, c.status, v.dsFoeTypes[0], v.dsFoeTypes[1], i};
            break;
        }
    }
    // Team helper: [how many to pick, level cap, own [species, level, damaging moves, stats, moves],
    // opponent [name, species, level, stats, moves], turns asleep, Hyper Beam recharges]
    nlohmann::json helper = nlohmann::json::array();
    if (v.orderSelect && v.dsTeam) {
        nlohmann::json own = nlohmann::json::array(), foes = nlohmann::json::array();
        for (int i = 0; i < side.count; ++i) {
            nlohmann::json attacks = nlohmann::json::array();
            for (int k = 0; k < 4; ++k)
                if (v.dsDamaging[i][k]) attacks.push_back(nlohmann::json::array({v.moves[0][i][k], v.moveTypes[0][i][k]}));
            own.push_back(nlohmann::json::array({side.cards[i].species, side.cards[i].level, attacks, v.dsStats[0][i], v.dsMoveData[0][i]}));
        }
        for (int i = 0; i < v.sides[1].count; ++i)
            foes.push_back(nlohmann::json::array({v.names[1][i], v.sides[1].cards[i].species, v.dsLevels[i],
                                                  v.dsStats[1][i], v.dsMoveData[1][i]}));
        helper = nlohmann::json::array({side.brought, v.dsLevelCap, own, foes, v.dsSleep, bool(v.dsRecharge)});
    }
    // Advice: [replacing, turns asleep, Hyper Beam recharges, type chart, opponents not out yet, it cannot be frozen,
    // second action of 256, which may attack, own in the order of the team, opponents]
    nlohmann::json battle = nlohmann::json::array();
    if (v.dsAdvise && !v.orderSelect) {
        nlohmann::json own = nlohmann::json::array(), foes = nlohmann::json::array();
        auto fighter = [](const DsFighter& f, bool active) {
            return nlohmann::json::array({f.species, f.level, f.types, f.stats, f.hp, f.status, f.poison, f.pp, f.moves, f.stages,
                                          f.flags, f.disabled, f.substitute, f.charging, active});
        };
        for (int row = 0; row < count; ++row)
            own.push_back(fighter(v.dsFighters[0][cards[row]], side.cards[cards[row]].flags & HU_CARD_F_ACTIVE));
        for (int i = 0; i < v.sides[1].count; ++i)
            if (v.dsFighters[1][i].species) foes.push_back(fighter(v.dsFighters[1][i], v.sides[1].cards[i].flags & HU_CARD_F_ACTIVE));
        battle = nlohmann::json::array({bool(v.dsReplacing), v.dsSleep, bool(v.dsRecharge), v.dsChart, v.dsHidden, bool(v.dsNoFreeze),
                                        v.dsSecond, bool(v.dsSecondAttack), own, foes});
    }
    const auto data = nlohmann::json({bool(v.orderSelect), team, moves, v.dsKoChoice,
                                      v.dsOptions, foe, v.dsStages, species, v.dsIncoming, helper, advice, battle,
                                      v.dsLock}).dump(
        -1, ' ', false, nlohmann::json::error_handler_t::replace);
    auto result = env->NewByteArray(static_cast<jsize>(data.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(data.size()),
                                        reinterpret_cast<const jbyte*>(data.data()));
    return result;
}
