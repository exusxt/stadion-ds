#pragma once
#include <cstdint>
void StadionDsTexture(const uint8_t*& pixels, uint32_t& width, uint32_t& height);
void StadionDsStartTextures(const char* root, int region);
bool StadionDsCheckPack(const char* path, int region);
// ROM, pack size (-1 unavailable), successful uploads, capture state, new files.
void StadionDsStats(int values[5]);
