#pragma once
#include <atomic>
#include <mutex>
#include <string>
#include <jni.h>
#include <SDL3/SDL.h>

// Only the launcher thread starts requests and handles dialogs. A Java worker
// publishes one result, even if the player has already started a game.
namespace DsUpdates {
inline std::mutex mutex;
inline std::string result;
inline std::atomic<bool> ready{false};
inline bool busy = false, silent = false;
inline void Complete(std::string value) {
    std::lock_guard<std::mutex> guard(mutex);
    result = std::move(value);
    ready = true;
}

inline void Start(bool automatic) {
    if (busy) {
        if (!automatic) silent = false;
        return;
    }
    busy = true;
    silent = automatic;
    auto* env = static_cast<JNIEnv*>(SDL_GetAndroidJNIEnv());
    auto activity = static_cast<jobject>(SDL_GetAndroidActivity());
    if (!env || !activity) { Complete("-"); return; }
    jclass cls = env->GetObjectClass(activity);
    jmethodID method = env->GetMethodID(cls, "checkDsRelease", "(Z)V");
    if (method) env->CallVoidMethod(activity, method, automatic ? JNI_TRUE : JNI_FALSE);
    if (!method || env->ExceptionCheck()) { env->ExceptionClear(); Complete("-"); }
    env->DeleteLocalRef(cls);
    env->DeleteLocalRef(activity);
}
}
