# Use the upstream Fast3D backend and SDL's system Vulkan loader. Resolve
# cross-compiled shader libraries before libultraship's find_package calls.
include(FetchContent)
set(LUS_ENABLE_VULKAN ON CACHE BOOL "Build the Vulkan rendering backend" FORCE)
set(SDL_VULKAN ON CACHE BOOL "SDL Vulkan support" FORCE)
set(ENABLE_GLSLANG_BINARIES OFF CACHE BOOL "" FORCE)
set(ENABLE_GLSLANG_JS OFF CACHE BOOL "" FORCE)
set(GLSLANG_TESTS OFF CACHE BOOL "" FORCE)
set(GLSLANG_ENABLE_INSTALL OFF CACHE BOOL "" FORCE)
set(ENABLE_OPT OFF CACHE BOOL "" FORCE)
set(ENABLE_HLSL OFF CACHE BOOL "" FORCE)
set(ENABLE_SPVREMAPPER OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF)
FetchContent_Declare(glslang
    URL https://codeload.github.com/KhronosGroup/glslang/tar.gz/refs/tags/15.1.0
    URL_HASH SHA256=4bdcd8cdb330313f0d4deed7be527b0ac1c115ff272e492853a6e98add61b4bc
    OVERRIDE_FIND_PACKAGE)
FetchContent_Declare(VulkanHeaders
    URL https://codeload.github.com/KhronosGroup/Vulkan-Headers/tar.gz/refs/tags/v1.4.304
    URL_HASH SHA256=5e1a06b3f27e7581b55d1dea176fd97ee0a2f299406db2f437c1d2f297ceba5b)
FetchContent_Declare(volk
    URL https://codeload.github.com/zeux/volk/tar.gz/refs/tags/1.4.304
    URL_HASH SHA256=ab3d4a8ccaeb32652259cdd008399504a41792675b0421d90b67729ee274746f
    SOURCE_SUBDIR do-not-build)
FetchContent_MakeAvailable(glslang)
unset(BUILD_SHARED_LIBS) # SDL's Java activity loads libSDL3.so: SDL must stay shared in a clean build
