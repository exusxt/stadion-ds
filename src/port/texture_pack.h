// HD texture packs in the Stadium4x format (.sds4), as made by the Stadium4x builder of the Stadion DS fork
// (github.com/exusxt/stadion-ds, tools/stadium4x): the player exports the textures of their own ROM, upscales them
// 4x and builds the pack. The game-side hooks are in StadionPort.h ("Texture packs").
#pragma once

#include <string>

namespace Port {

struct TexturePackInfo {
    int textures = 0;
    int romVersion = 0; // PortRomVersion the pack was built from. Entries are found by content, so it is only for show.
};
// Whether the file is a pack this can read, and what is in it
bool ReadTexturePackInfo(const std::string& path, TexturePackInfo& info);
// The settings' names: whether packs are on, and the file for a ROM release (PortRomVersion; one for all but on Android)
#ifdef __ANDROID__
inline constexpr const char* kTexturePackEnabledVar = "gDS.HD";
#else
inline constexpr const char* kTexturePackEnabledVar = "gPort.TexturePack.Enabled";
#endif
std::string TexturePackFileVar(int romVersion);
// Opens the pack in the settings (kTexturePackEnabledVar and TexturePackFileVar, launcher > Graphics; PORT_TEXTURE_PACK=<file>
// overrides both, empty: none) and has the renderer look every texture up in it. Before the game starts.
void StartTexturePack();

} // namespace Port
