# Stadion DS changelog

## 0.1.5

Android versionCode 5 · Stadion base unchanged at v0.1.1 + 108 commits (14c3af7).

- Check for stable Stadion DS releases manually or opt into daily checks at launcher startup.
- Optionally show the CPU’s next Pokémon on both screens before deciding whether to switch after a KO.
- Back up the active Stadium save and restore a validated copy without overwriting the previous save.
- Choose an optional true-black OLED theme for the entire lower screen, including the Pokédex and battle controls.
- Star Pokédex favorites, compare two Pokémon's base stats and play original cries from the loaded ROM manually or automatically.

## 0.1.4

Android versionCode 4 · Stadion base unchanged at v0.1.1 + 108 commits (14c3af7).

- Browse all 151 Pokémon on the lower screen. Search by localized name or number with a touch keyboard, check base stats and defensive matchups, or follow the visible opponent in battle.
- Explore the original 15-type Stadium chart from either the attacking or defending side.
- Use the Stadion DS website mark for the adaptive Android launcher icon, including round and themed icons.

## 0.1.3

Android versionCode 3 · Stadion base unchanged at v0.1.1 + 108 commits (14c3af7).

- Battle Panel Plus adds five independent options under **Tools → Stadion DS → Battle Panel Plus**, all off by default.
- Hold a move for its ROM description, type, base power and accuracy. Release to dismiss without attacking.
- See type matchups and stat stages during command selection, the active opponent’s name, types, HP bar and status, and animated HP bars on the lower display.

## 0.1.2

Android versionCode 2 · Based on [Stadion v0.1.1 plus 108 commits](https://github.com/team-hippodrome/stadion/compare/v0.1.1...14c3af7).

### HD textures

- The mode selection screen now loads all four island backgrounds in HD, including the night transition and the GB Tower upgrades. Existing packs can supply a complete image or all 300 JPEG tiles.
- Pokémon models, palettes and party icons now use the game's color adjustments on their HD textures. This preserves trainer and nickname color variations without requiring a separate capture for each one.
- The renderer caches two backgrounds and up to 8 MiB of recolored images. Exact pack entries take priority. Missing replacements fall back to the original graphics.

### Stadium4x Builder V4

- The Japanese Pokémon Stadium 2 ROM now supplies 152 icons, 2,503 model images and 39 JPEGs directly. Some Japanese menus and the final model bank remain unsupported.
- Existing Japanese projects can use option 4 and run only the listed update workflows. International packs that already contain the base artwork can be reused without another upscale.

### Android releases

- Stadion DS now has its own version number. The Android version name and locally signed APK filename also identify the upstream version and commit.
- Release APKs now include the Recompa catalog manifest. Version 0.1.1 provides it as a separate release asset.

## 0.1.1

First public Android release · versionCode 1

- Install alongside Stadion with separate app data, settings and saves.
- Use the second display for team selection, battle actions, HP, PP and status. Tap the same reserve twice to confirm a switch.
- Access all seven Enhancements categories from the Android launcher. Optional settings add Mew and Mewtwo rentals and a switch prompt after knocking out an opponent.
- Import ROM-specific SDS4 packs built with Stadium4x V3 and chaiNNer on Windows or Linux. Optional recording captures additional textures on the device.
