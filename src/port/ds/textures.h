#pragma once
#include <cstdint>
#include <string>
// Called by texture_pack.cpp. textures: entries in the open pack, 0 without one, -1 if it is unreadable.
// Returns whether textures are being recorded.
bool StadionDsStartTextures(const char* root, int region, int textures);
void StadionDsCapture(uint64_t key, const uint8_t* pixels, uint32_t width, uint32_t height);
void StadionDsReplaced();
// What the renderer keeps in GPU textures (window thread), and the memory use for the diagnostics.
void StadionDsGpuTextures(unsigned count, uint64_t bytes);
std::string StadionDsMemory();
// ROM, pack size (-1 unavailable), successful uploads, capture state, new files.
void StadionDsStats(int values[5]);
bool StadionDsScalePreview(uint32_t width, uint32_t height);
