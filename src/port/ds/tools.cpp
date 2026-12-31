#include "tools.h"
#include "panel.h"
#include "audio_diagnostics.h"
#include "session_diagnostics.h"
#include "port/Engine.h"
#include "port/launcher_reliability.h"
#include "port/sound_settings.h"
#include <jni.h>
#include <libultraship/bridge/consolevariablebridge.h>
#include <chrono>
#include <utility>

namespace {
std::string directory, requestedRenderer, activeRenderer, tag;
std::atomic<bool> enabled{false};
constexpr const char* keys[] = {"gSound.Master", "gSound.Music", "gSound.Effects", "gSound.Voices",
    "gSound.GameBoy", "gSound.On", "gSound.MuteInBackground", "gSound.Delay", "gDS.Oled"};
constexpr int count = sizeof(keys) / sizeof(keys[0]);
std::atomic<int> pending[count]{};
std::atomic<bool> dirty{false};
}

void DsTools::configure(std::string root, std::string requested, std::string active) {
    directory = std::move(root);
    requestedRenderer = std::move(requested);
    activeRenderer = std::move(active);
    tag = activeRenderer == "Vulkan" ? " renderer vulkan" : " renderer gles";
    enabled = CVarGetInteger("gDS.Tools", 0) != 0;
}

const std::string& DsTools::rendererTag() { return tag; }

// Only the window thread may change CVars. A pending value is encoded as value + 1.
void DsTools::pump() {
    if (!dirty.exchange(false)) return;
    for (int i = 0; i < count; ++i) {
        const int change = pending[i].exchange(0);
        if (change) CVarSetInteger(keys[i], change - 1);
    }
    Port::ApplySoundSettings();
    StadionDsSetOled(CVarGetInteger("gDS.Oled", 0));
    CVarSave();
}

#define TOOL(name) Java_com_teamhippodrome_stadion_PanelTools_##name
extern "C" JNIEXPORT jboolean JNICALL TOOL(enabled)(JNIEnv*, jclass) { return enabled.load(); }

extern "C" JNIEXPORT void JNICALL TOOL(change)(JNIEnv*, jclass, jint key, jint value) {
    if (!enabled || key < 0 || key >= count || value < 0 || value > (key < 5 ? 100 : key == 7 ? 2 : 1)) return;
    pending[key] = value + 1;
    dirty = true;
}

extern "C" JNIEXPORT jintArray JNICALL TOOL(settings)(JNIEnv* env, jclass) {
    const auto s = Port::GetSoundSettings();
    jint values[count] = {s.master, s.music, s.effects, s.voices, s.gameBoy, s.on, s.muteInBackground,
                          s.delay, StadionDsOled()};
    for (int i = 0; i < count; ++i) {
        int change = pending[i].load();
        if (change) values[i] = change - 1;
    }
    auto data = env->NewIntArray(count);
    if (data) env->SetIntArrayRegion(data, 0, count, values);
    return data;
}

// Called on Android's worker pool, only while the Tools tab is visible.
extern "C" JNIEXPORT jintArray JNICALL TOOL(metrics)(JNIEnv* env, jclass) {
    const auto now = std::chrono::steady_clock::now().time_since_epoch();
    const auto ns = std::chrono::duration_cast<std::chrono::nanoseconds>(now).count();
    int fps = -1;
    {
        std::lock_guard<std::mutex> guard(DsAudio::snapshotLock);
        const auto& w = DsAudio::latest;
        if (w.seconds && ns - static_cast<int64_t>(w.endNs) < 2000000000LL)
            fps = static_cast<int>(w.drawn / w.seconds + 0.5);
    }
    std::ifstream status("/proc/self/status");
    long rss, peak;
    DsAudio::readMemory(status, rss, peak);
    jint values[] = {fps, rss < 0 ? -1 : static_cast<int>(rss / 1024)};
    auto data = env->NewIntArray(2);
    if (data) env->SetIntArrayRegion(data, 0, 2, values);
    return data;
}

extern "C" JNIEXPORT jbyteArray JNICALL TOOL(report)(JNIEnv* env, jclass) {
    if (!enabled) return nullptr;
    try {
        auto body = Port::LauncherDiagnosticText(std::filesystem::u8path(directory), PORT_BUILD_VERSION,
                                                 requestedRenderer, activeRenderer);
        auto data = env->NewByteArray(body.size());
        if (data) env->SetByteArrayRegion(data, 0, body.size(), reinterpret_cast<const jbyte*>(body.data()));
        return data;
    } catch (...) {
        return nullptr;
    }
}
