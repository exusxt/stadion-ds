#pragma once
#include <cstdint>
#include <string>
// Called by texture_pack.cpp. textures: entries in the open pack, 0 without one, -1 if it is unreadable.
// Returns whether the replacer is needed without a pack: to record textures, or to smooth all of them.
bool StadionDsStartTextures(const char* root, int region, int textures);
void StadionDsCapture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height);
void StadionDsReplaced();
// A texture of the battle effects, from its key. Without an HD version it is enlarged smoothly (smooth_texture.h).
bool StadionDsIsEffect(uint64_t key);
// Whether the texture being imported is a reflection: the game takes its coordinates from the surface normals, which
// stretches it over the model. Invented detail in an upscaled picture turns into creases and streaks there.
void StadionDsReflection(bool reflection);
bool StadionDsIsReflection();
// Graphics > Smooth textures (gDS.Smooth), read at game start: 0 off, 1 effects and reflections while a pack is active,
// 2 everything without an HD picture, also without a pack.
int StadionDsSmoothing();
// Where the texture being imported comes from, and whether the game draws it with hard texels on purpose.
void StadionDsSource(const void* address, bool point);
// Whether level 2 enlarges this texture: not hard-edged, tiny or changing all the time (DsTextures::Changing).
bool StadionDsSmoothAny(uint64_t key, uint32_t width, uint32_t height);
// What the renderer keeps in GPU textures (window thread), and the memory use for the diagnostics.
void StadionDsGpuTextures(unsigned count, uint64_t bytes);
std::string StadionDsMemory();
// ROM, pack size (-1 unavailable), successful uploads, capture state, new files.
void StadionDsStats(int values[5]);
bool StadionDsScalePreview(uint32_t width, uint32_t height);
