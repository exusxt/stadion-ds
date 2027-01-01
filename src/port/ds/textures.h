#pragma once
#include <cstdint>
#include <string>
// Called by texture_pack.cpp. textures: entries in the open pack, 0 without one, -1 if it is unreadable.
// Returns whether textures are being recorded.
bool StadionDsStartTextures(const char* root, int region, int textures);
void StadionDsCapture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height);
void StadionDsReplaced();
// A texture of the battle effects, from its key. Without an HD version it is enlarged smoothly (smooth_texture.h).
bool StadionDsIsEffect(uint64_t key);
// Whether the texture being imported is a reflection: the game takes its coordinates from the surface normals, which
// stretches it over the model. Invented detail in an upscaled picture turns into creases and streaks there.
void StadionDsReflection(bool reflection);
bool StadionDsIsReflection();
// What the renderer keeps in GPU textures (window thread), and the memory use for the diagnostics.
void StadionDsGpuTextures(unsigned count, uint64_t bytes);
std::string StadionDsMemory();
// ROM, pack size (-1 unavailable), successful uploads, capture state, new files.
void StadionDsStats(int values[5]);
bool StadionDsScalePreview(uint32_t width, uint32_t height);
