# The submodule stays at upstream's pin. Adapt only Android's build-tree copy
# and fail explicitly if Fast3D changes the patched places in a future update.
set(ds_original "${CMAKE_CURRENT_SOURCE_DIR}/libultraship/src/fast/interpreter.cpp")
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${ds_original}")
file(READ "${ds_original}" ds_fast)
# Preserve HD detail when composing trainer cards and Pokémon previews offscreen.
set(ds_rtt "sHiResRtt && w < 320 && scale > 1.0f")
string(FIND "${ds_fast}" "${ds_rtt}" ds_pos)
if(ds_pos EQUAL -1)
  message(FATAL_ERROR "Stadion DS: review Fast3D trainer card render targets")
endif()
string(REPLACE "${ds_rtt}" "(sHiResRtt || StadionDsScalePreview(w, h)) && w < 320 && scale > 1.0f" ds_fast "${ds_fast}")
# Time every picture and the swap for the diagnostics (src/port/ds/frame_timing.h).
function(ds_fast_patch text old new)
  string(FIND "${${text}}" "${old}" ds_pos)
  if(ds_pos EQUAL -1)
    message(FATAL_ERROR "Stadion DS: review the Fast3D patches. Missing:\n${old}")
  endif()
  string(REPLACE "${old}" "${new}" ds_result "${${text}}")
  set(${text} "${ds_result}" PARENT_SCOPE)
endfunction()
# A scrolling texture moves its tile, and often lets its size drift too (the battle's ground and sky did: one picture
# filled the cache with hundreds of copies, 16 times the size with an HD pack). The key holds what the decoders make of
# the tile instead: nothing for IA and I, which never read it, and the trimmed size for RGBA and CI.
string(REGEX MATCHALL "uint32_t tile_w = GetTileSizeFromCoordinates" ds_trims "${ds_fast}")
list(LENGTH ds_trims ds_trim_count)
if(NOT ds_trim_count EQUAL 4) # RGBA16, RGBA32, CI4, CI8
  message(FATAL_ERROR "Stadion DS: review DsDecodedSize, the Fast3D decoders changed")
endif()
ds_fast_patch(ds_fast "void Interpreter::ImportTextureRgba16(int tile, bool importReplacement) {\n"
"// The size ImportTextureRgba16/Rgba32/Ci4/Ci8 trim an unscaled texture of width x height texels to.
static void DsDecodedSize(uint32_t& width, uint32_t& height, uint32_t tileW, uint32_t tileH, uint32_t maskW,
                          uint32_t maskH, uint32_t cms, uint32_t cmt) {
    const uint32_t loaded = width * height, rendered = tileW * tileH;
    const bool pyramid = rendered > 0 && loaded > rendered && loaded * 8 < rendered * 13;
    const bool wrapS = IsWrappingAxis(maskW, cms, tileW), wrapT = IsWrappingAxis(maskH, cmt, tileH);
    if (maskW != 0 && (1u << maskW) >= tileW && (1u << maskW) < width) width = 1u << maskW;
    if (maskH != 0 && (1u << maskH) >= tileH && (1u << maskH) < height) height = 1u << maskH;
    if (((pyramid && !wrapS) || (cms & G_TX_CLAMP) != 0) && tileW > 0 && tileW < width) width = tileW;
    if (((pyramid && !wrapT) || (cmt & G_TX_CLAMP) != 0) && tileH > 0 && tileH < height) height = tileH;
}

void Interpreter::ImportTextureRgba16(int tile, bool importReplacement) {\n")
ds_fast_patch(ds_fast "            memcpy(bounds, &tt.uls, sizeof bounds); // uls, ult, lrs, lrt\n"
"            memcpy(bounds, &tt.uls, sizeof bounds); // uls, ult, lrs, lrt
            if (lt.tex_flags == 0 && lt.raw_tex_metadata.h_byte_scale == 1 && lt.raw_tex_metadata.v_pixel_scale == 1) {
                bounds[0] = bounds[1] = bounds[2] = bounds[3] = 0;
                if (fmt == G_IM_FMT_RGBA || fmt == G_IM_FMT_CI) {
                    const uint32_t line = GetEffectiveLineSize(lt.line_size_bytes, lt.full_image_line_size_bytes,
                        lt.size_bytes, tt.line_size_bytes * (siz == G_IM_SIZ_32b ? 2 : 1));
                    bounds[0] = line * 2 >> siz; // texels: 4, 8, 16 or 32 bits each
                    bounds[1] = line > 0 ? lt.size_bytes / line : 0;
                    DsDecodedSize(bounds[0], bounds[1], GetTileSizeFromCoordinates(tt.uls, tt.lrs),
                                  GetTileSizeFromCoordinates(tt.ult, tt.lrt), tt.masks, tt.maskt, tt.cms, tt.cmt);
                }
            }\n")
# Reflections (Voltorb, Magnemite) are drawn from the smooth original, not from the HD pack. See texture_pack.cpp.
ds_fast_patch(ds_fast "void Interpreter::ImportTexture(int i, int tile, bool importReplacement) {\n"
"void Interpreter::ImportTexture(int i, int tile, bool importReplacement) {
    StadionDsReflection((mRsp->geometry_mode & G_TEXTURE_GEN) != 0);\n")
ds_fast_patch(ds_fast "    if (!importReplacement) {\n        RttFinishIfPending(origAddr,"
"    {
        const uint8_t* raw = mRdp->loaded_texture[tmemIdex].raw_addr;
        StadionDsSource(raw != nullptr ? raw : origAddr, (mRdp->other_mode_h & (3U << G_MDSFT_TEXTFILT)) == G_TF_POINT);
    }
    if (!importReplacement) {\n        RttFinishIfPending(origAddr,")
set(ds_timing "#include \"${CMAKE_CURRENT_SOURCE_DIR}/src/port/ds/frame_timing.h\"\n")
ds_fast_patch(ds_fast "void Interpreter::Run(Gfx* commands, const std::unordered_map<Mtx*, MtxF>& mtx_replacements) {\n"
              "void Interpreter::Run(Gfx* commands, const std::unordered_map<Mtx*, MtxF>& mtx_replacements) {\n    DsTiming::Run dsTiming;\n")
ds_fast_patch(ds_fast "    mWapi->SwapBuffersBegin();" "    DsTiming::rendered();
    if (static unsigned dsPictures = 0; ++dsPictures % 60 == 0) { // (for the diagnostics)
        uint64_t dsBytes = 0;
        for (const auto& [dsKey, dsTexture] : mTextureCache.map)
            dsBytes += 4ull * dsTexture.uploaded_width * dsTexture.uploaded_height;
        StadionDsGpuTextures(mTextureCache.map.size(), dsBytes);
    }
    mWapi->SwapBuffersBegin();")
# Frames marked with gDPPortMustDraw (StadionPort.h) are never skipped.
ds_fast_patch(ds_fast "        bool invalid = op > 0x07 && op < 0xD3; // not an F3DEX2 opcode"
              "        if (op == 0x00 && ((w0 >> 16) & 0xFF) == 0x54) return true;\n        bool invalid = op > 0x07 && op < 0xD3; // not an F3DEX2 opcode")
set(ds_sdl_original "${CMAKE_CURRENT_SOURCE_DIR}/libultraship/src/fast/backends/gfx_sdl.cpp")
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${ds_sdl_original}")
file(READ "${ds_sdl_original}" ds_sdl)
ds_fast_patch(ds_sdl "    SyncFramerateWithTime();\n    SDL_GL_SwapWindow(mWnd);"
"    const auto dsLimit = DsTiming::Clock::now();
    SyncFramerateWithTime();
    DsTiming::limited(dsLimit);
    const auto dsSwap = DsTiming::Clock::now();
    SDL_GL_SwapWindow(mWnd);
    DsTiming::swapped(dsSwap);")
set(ds_sdl_copy "${CMAKE_CURRENT_BINARY_DIR}/generated/ds_gfx_sdl.cpp")
file(GENERATE OUTPUT "${ds_sdl_copy}" CONTENT "${ds_timing}${ds_sdl}")
set_source_files_properties("${ds_sdl_original}" TARGET_DIRECTORY libultraship PROPERTIES HEADER_FILE_ONLY TRUE)
target_sources(libultraship PRIVATE "${ds_sdl_copy}")
set(ds_copy "${CMAKE_CURRENT_BINARY_DIR}/generated/ds_interpreter.cpp")
file(GENERATE OUTPUT "${ds_copy}" CONTENT "#include \"${CMAKE_CURRENT_SOURCE_DIR}/src/port/ds/textures.h\"\n${ds_timing}${ds_fast}")
set_source_files_properties("${ds_original}" TARGET_DIRECTORY libultraship PROPERTIES HEADER_FILE_ONLY TRUE)
target_sources(libultraship PRIVATE "${ds_copy}")
target_sources(stadion PRIVATE src/port/ds/panel.cpp src/port/ds/backup.cpp src/port/ds/pick.cpp src/port/ds/cups.cpp src/port/ds/mini.cpp src/port/ds/tools.cpp src/port/ds/textures.cpp)
target_link_libraries(stadion PRIVATE z)

# The Vulkan backend, adapted the same way: a new window surface after every
# pause, upright presentation, frame pacing and failures that reach the OpenGL ES fallback.
if(LUS_ENABLE_VULKAN)
  set(ds_vk_original "${CMAKE_CURRENT_SOURCE_DIR}/libultraship/src/fast/backends/gfx_vulkan.cpp")
  set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${ds_vk_original}")
  file(READ "${ds_vk_original}" ds_vk)
  function(ds_vk_patch old new)
    string(FIND "${ds_vk}" "${old}" ds_pos)
    if(ds_pos EQUAL -1)
      message(FATAL_ERROR "Stadion DS: review the Vulkan backend before updating libultraship. Missing:\n${old}")
    endif()
    string(REPLACE "${old}" "${new}" ds_vk "${ds_vk}")
    set(ds_vk "${ds_vk}" PARENT_SCOPE)
  endfunction()
  ds_vk_patch("#include \"fast/backends/resize_keep.h\""
              "#include \"fast/backends/resize_keep.h\"\n#include \"${CMAKE_CURRENT_SOURCE_DIR}/src/port/ds/vulkan_android.h\"")
  # Failures while the device is created must throw, too, not only those after Init().
  ds_vk_patch("    mShaderCache.Open(\"vulkan-spirv\");"
              "    sVkRenderThread = std::this_thread::get_id();\n    StadionDsVk::init();\n    mShaderCache.Open(\"vulkan-spirv\");")
  ds_vk_patch("    if (mDevice == VK_NULL_HANDLE) {
        SPDLOG_CRITICAL(\"Vulkan: the device could not be created (see the errors above)\");
        abort();"
              "    if (mDevice == VK_NULL_HANDLE || !mImGuiInitialized) {
        throw VulkanFatalError(\"The Vulkan device could not be created.\");")
  ds_vk_patch("        throw VulkanSwapchainError(message);"
              "        StadionDsVk::check(result, message);\n        throw VulkanSwapchainError(message);")
  ds_vk_patch("    sci.preTransform = caps.currentTransform;"
              "    sci.preTransform = StadionDsVk::transform(caps);")
  ds_vk_patch("    bool hasDynamicStateExt = false;
    for (const auto& e : devExts) {"
              "    bool hasDynamicStateExt = false;
    for (const auto& e : devExts) {
        if (strcmp(e.extensionName, VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME) == 0) {
            enabledDevExts.push_back(VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME);
            StadionDsVk::displayTiming = true;
        }")
  ds_vk_patch("    // Swapchain housekeeping
"
              "    if (!StadionDsVk::ready(mWindow, mInstance, mDevice, mSurface, mSwapchain, mSwapchainNeedsRecreate,
                            [&] { DestroySwapchainViews(); })) return;
    // Swapchain housekeeping
")
  ds_vk_patch("CreateSwapchain((uint32_t)dw, (uint32_t)dh);"
              "if (!StadionDsVk::createSwapchain([&] { CreateSwapchain((uint32_t)dw, (uint32_t)dh); })) return;")
  # Android reports SUBOPTIMAL for every frame the compositor rotates. The size
  # check in NewFrame already covers real changes.
  ds_vk_patch("    if (acquire == VK_SUBOPTIMAL_KHR) {
        mSwapchainNeedsRecreate = true;"
              "    StadionDsVk::acquired(acquire);
    if (acquire == VK_SUBOPTIMAL_KHR) {")
  ds_vk_patch("    VkResult present = vkQueuePresentKHR(mQueue, &pi);
    if (present == VK_ERROR_OUT_OF_DATE_KHR || present == VK_SUBOPTIMAL_KHR) {"
              "    StadionDsVk::PresentTime presentTime;
    presentTime.attach(pi);
    VkResult present = vkQueuePresentKHR(mQueue, &pi);
    if (present == VK_SUBOPTIMAL_KHR) {
    } else if (present == VK_ERROR_OUT_OF_DATE_KHR) {")
  set(ds_vk_copy "${CMAKE_CURRENT_BINARY_DIR}/generated/ds_gfx_vulkan.cpp")
  file(GENERATE OUTPUT "${ds_vk_copy}" CONTENT "${ds_vk}")
  set_source_files_properties("${ds_vk_original}" TARGET_DIRECTORY libultraship PROPERTIES HEADER_FILE_ONLY TRUE)
  target_sources(libultraship PRIVATE "${ds_vk_copy}")
endif()
