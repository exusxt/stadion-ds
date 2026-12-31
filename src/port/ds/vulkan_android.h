#pragma once
// Android additions to libultraship's Vulkan backend. cmake/StadionDS.cmake
// includes this header in its build-tree copy of gfx_vulkan.cpp.
#include <volk.h>
#include <SDL3/SDL.h>
#include <SDL3/SDL_vulkan.h>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <mutex>
#include <string>
#include "fast/backends/gfx_vulkan.h"

extern "C" int64_t Port_TakePresentTime(void); // pacing_android.cpp

namespace StadionDsVk {
// Closing the lid or switching apps destroys the window's Surface. SDL blocks
// the window thread until a new one exists, then reports the foreground event.
inline std::atomic<bool> foreground{false};
inline bool lost = false;      // window thread only, as everything below
inline int skippedFrames = 0;  // in a row, without a usable surface
inline bool displayTiming = false;

struct SurfaceLost : Fast::VulkanSwapchainError {
    using Fast::VulkanSwapchainError::VulkanSwapchainError;
};

inline bool SDLCALL watch(void*, SDL_Event* event) {
    if (event->type == SDL_EVENT_DID_ENTER_FOREGROUND) foreground = true;
    return true;
}

inline void init() {
    static std::once_flag once;
    std::call_once(once, [] { SDL_AddEventWatch(watch, nullptr); });
    foreground = false;
}

inline bool isLost(VkResult result) {
    return result == VK_ERROR_SURFACE_LOST_KHR || result == VK_ERROR_NATIVE_WINDOW_IN_USE_KHR;
}

inline void check(VkResult result, const std::string& message) {
    if (isLost(result)) throw SurfaceLost(message);
}

// False: no frame now. The lost surface comes back with the next foreground
// event. The sleep keeps callers without other pacing from spinning.
inline bool skip() {
    lost = true;
    if (++skippedFrames > 300) throw Fast::VulkanSwapchainError("The Android window surface was lost and did not return.");
    SDL_Delay(10);
    return false;
}

template <typename DestroyViews>
bool ready(SDL_Window* window, VkInstance instance, VkDevice device, VkSurfaceKHR& surface, VkSwapchainKHR& swapchain,
           bool& recreate, DestroyViews destroyViews) {
    if (!foreground.exchange(false)) return lost ? skip() : true;
    // The window allows one producer at a time: release the old surface first.
    vkDeviceWaitIdle(device);
    destroyViews();
    if (swapchain != VK_NULL_HANDLE) vkDestroySwapchainKHR(device, swapchain, nullptr);
    swapchain = VK_NULL_HANDLE;
    if (surface != VK_NULL_HANDLE) vkDestroySurfaceKHR(instance, surface, nullptr);
    surface = VK_NULL_HANDLE;
    if (!SDL_Vulkan_CreateSurface(window, instance, nullptr, &surface)) {
        throw Fast::VulkanSwapchainError(std::string("The Android window surface could not be restored: ") + SDL_GetError());
    }
    lost = false;
    recreate = true;
    fprintf(stderr, "[ds-vulkan] window surface restored\n");
    return true;
}

template <typename Create>
bool createSwapchain(Create create) {
    try {
        create();
        return true;
    } catch (const SurfaceLost&) {
        return skip();
    }
}

inline void acquired(VkResult result) {
    if (isLost(result)) skip();
    else if (result == VK_SUCCESS || result == VK_SUBOPTIMAL_KHR) skippedFrames = 0;
}

// Let the compositor rotate. The backend draws upright pictures, while
// currentTransform would promise the driver one that is already rotated.
inline VkSurfaceTransformFlagBitsKHR transform(const VkSurfaceCapabilitiesKHR& caps) {
    return (caps.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR) ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR
                                                                              : caps.currentTransform;
}

// The counterpart of eglPresentationTimeANDROID in pacing_android.cpp.
struct PresentTime {
    VkPresentTimeGOOGLE time{};
    VkPresentTimesInfoGOOGLE info{VK_STRUCTURE_TYPE_PRESENT_TIMES_INFO_GOOGLE};
    void attach(VkPresentInfoKHR& present) {
        static uint32_t id = 0;
        const int64_t at = Port_TakePresentTime();
        if (!displayTiming || at <= 0) return;
        time.presentID = ++id;
        time.desiredPresentTime = static_cast<uint64_t>(at);
        info.swapchainCount = 1;
        info.pTimes = &time;
        present.pNext = &info;
    }
};
}
