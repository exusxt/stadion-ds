#pragma once
// One backup file with all settings and every save in use, to set up a new install (launcher: Comfort).
// JSON: the config as it is, the saves as base64. ROMs and HD packs are not included.
#include <cstdint>
#include <filesystem>
#include <map>
#include <string>
#include <vector>

namespace DsBackup {
constexpr size_t kMaxSize = 16u << 20;

struct Save {
    std::string slot;  // "western", "japanese", "gb1" to "gb4"
    std::string name;  // the file's name; a Game Boy save's tells which cartridge it belongs to
    std::vector<uint8_t> data;
    std::map<std::string, std::vector<uint8_t>> side; // what the enhancements keep beside it, by suffix (".hue")
};
struct Pack {
    std::string created;
    std::string config;                       // JSON text
    std::map<std::string, std::string> carts; // "gb1" to "gb4": the cartridge's header, to recognize its ROM
    std::vector<Save> saves;
    std::vector<uint8_t> pads;                // gamecontrollerdb.txt
    bool hasFavorites = false;
    std::string favorites;
    size_t SaveCount() const { return saves.size(); }
};

// Both work on <directory>/stadion.cfg.json: the caller stores pending settings first.
bool Create(const std::filesystem::path& directory, const std::string& favorites, std::string& exported, std::string& error);
bool Read(const std::filesystem::path& file, Pack& pack, std::string& error);
// Writes the saves to a new folder, then replaces the config: until then no setting has changed. Earlier saves and a copy
// of the earlier config (stadion.cfg.json.backups/) are kept.
bool Restore(const Pack& pack, const std::filesystem::path& directory, std::string& error);
} // namespace DsBackup
