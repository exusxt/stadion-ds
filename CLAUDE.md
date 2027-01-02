# Stadion DS

Android-only dual-screen fork of [Stadion](https://github.com/team-hippodrome/stadion) (native port of an N64 game), tested on the AYN Thor. The desktop code comes from upstream: keep fork changes small, inside `#ifdef __ANDROID__` where the file is shared, so upstream merges stay easy.

Read only the section you need: `docs/STADION_DS.md` (fork features, diagnostics fields, upstream merge, versioning, release), `docs/BUILDING.md` (toolchain, repository layout, vendored game), `docs/USAGE.md` (launcher and options for players).

## Where the fork's parts live

| Part | Files |
| --- | --- |
| Launcher (upstream file, very long: grep for `gDS.` or `Tr("DS_`) | `src/port/launcher.cpp`; its texts are the `DS_*` rows in `translation/launcher.csv` (eight languages) |
| Lower screen: Battle Panel, Battle Panel Plus, Pokédex, Tools tab | `android/app/src/main/java/com/teamhippodrome/stadion/` (`BattlePanel`, `PanelPlus`, `Pokedex`, `DexIndex`, `PanelTools`, `SwitchConfirmation`, `TeamPanel`, `TeamHelper`, `TeamPick`, `TeamBuilder`, `TeamCreator`, `Duel`, `BattleAdvice`, `BattleHints`; touch controller and one-screen mode: `TouchPad`, `PadKeys`, `PanelLayout`, `SplitPlan`; mini-games: `MiniGames`, `MiniText`) |
| Native side of the lower screen | `src/port/ds/panel.cpp`, `panel.h` (battle, catalog, settings), `pick.cpp` (picking the six, game side in `src/port/enhancements/team_pick.c`), `mini.cpp` (mini-games, game side in `mini_games.c` there), `tools.cpp` (Tools tab); battle data comes from `battle_enhancements.c` and `battle_menus.c` in `src/port/enhancements/` |
| Custom cups (Ultra Cup, Junior Cup) | teams in `src/port/enhancements/custom_cups_data.inc`, texts in `translation/ds_cups.csv`, code in `custom_cups.c` there and `src/port/ds/cups.cpp` |
| HD textures | `src/port/texture_pack.cpp` (upstream loader; `.sds4` format and key described at its top), `src/port/ds/texture_cache.h` (shared 128 MiB cache), `src/port/ds/textures.cpp` (missing-texture capture, counters, preview scaling), `smooth_texture.h`, `changing_texture.h`, `water_texture.h` (Surf) and `effect_keys.inc` (smooth textures, `gDS.Smooth`) |
| Diagnostics (`[ds-audio]`, `[ds-hd]`, `[ds-mem]`) | `src/port/ds/audio_diagnostics.h`, `frame_timing.h`, `session_diagnostics.h`; the export is put together in `src/port/launcher_reliability.cpp` |
| Backup of settings and saves | `src/port/ds/backup.cpp`, `backup.h`; favorites through `StadionActivity.dexFavorites` |
| Setup assistant (recommended settings) | `src/port/ds/assistant.h` (answers to settings), pages in `launcher.cpp` (`Assistant*`), texts `DS_SETUP_*` |
| Update check | `src/port/ds/updates.h`, `ReleaseCheck.java` |
| Fast3D changes | `cmake/StadionDS.cmake` patches a build-tree copy of libultraship |
| HD pack builder | `tools/stadium4x/` (GPLv3; `builder.py`, `effects.py` for the battle effects, chaiNNer workflows) |
| Website (GitHub Pages) | `docs/index.html`, `docs/assets/` |
| Recompa manifest | `recompa.json`; its ROM hashes must match `src/port/rom_check.h` |

Settings are CVars named `gDS.*`.

## Checking without a full build

Fast, from the repository root. CI runs only the first two on pull requests:

```sh
python3 tools/check_port_decls.py
python3 tools/check_rules.py
python3 tools/test_rom_layouts.py
python3 -m unittest discover -s tools -p 'test_launcher_*.py'   # needs clang++ or g++, libultraship and nlohmann-json (nlohmann-json3-dev)
python3 tools/test_ds_effects.py       # needs Pillow
python3 tools/test_ds_backup.py        # needs clang++ or g++ and nlohmann-json
python3 tools/test_ds_team_helper.py   # needs a JDK
python3 tools/test_ds_team_builder.py  # needs a JDK
python3 tools/test_ds_battle_advice.py # needs a JDK
python3 tools/test_ds_touch.py         # needs a JDK
c++ -std=c++17 tools/test_ds_texture_cache.cpp -o /tmp/test-cache && /tmp/test-cache
c++ -std=c++17 -O2 tools/test_ds_smooth_texture.cpp -o /tmp/test-smooth && /tmp/test-smooth
c++ -std=c++17 tools/test_ds_assistant.cpp -o /tmp/test-assistant && /tmp/test-assistant
c++ -std=c++17 tools/test_ds_mini_records.cpp -o /tmp/test-records && /tmp/test-records
```

`tools/text/check_tables.py` already reports 9 errors on v0.1.6. Compare before and after instead of expecting none.

With JDK 21 and the Android SDK (`sdk.dir=` in `android/local.properties`, package versions in `docs/BUILDING.md`):

```sh
android/gradlew -p android :app:compileReleaseJavaWithJavac     # Java only, no native build
```

Native files can be compiled one by one. Configuring also applies every patch in `cmake/StadionDS.cmake` and stops if one no longer fits:

```sh
cmake -S . -B /tmp/ds -G Ninja -DCMAKE_BUILD_TYPE=RelWithDebInfo -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-29 \
  -DANDROID_STL=c++_static -DCMAKE_TOOLCHAIN_FILE="$ANDROID_HOME/ndk/29.0.14206865/build/cmake/android.toolchain.cmake"
ninja -C /tmp/ds CMakeFiles/stadion.dir/src/port/ds/panel.cpp.o  # list others: ninja -C /tmp/ds -t targets all
```

If configuring fails on `stb_image.h` because the network blocks `github.com/.../raw/`, download the URL in `libultraship/cmake/dependencies/common.cmake` from `raw.githubusercontent.com` to `/tmp/ds/_deps/stb/stb_image.h` and configure again. CMake checks its hash.

None of this replaces a test on the device. Say what was checked and what still needs one.

## Rules

- Public texts (README, website, release notes, `recompa.json` descriptions, repository description) do not name the original game. Like upstream, write "an N64 game" or "the game". Links, identifiers, the `game` field in `recompa.json`, and code may keep the name.
- The maintainer builds the APK with `./build.sh` (incremental, signed, lands in `apk/`) and tests it on the AYN Thor. Do not call something tested on the device without that. Publish only an APK that passed there.
- Existing HD packs should keep working without a rebuild. Do not change the `.sds4` format, the texture keys or the ROM version numbers (`PortRomVersion`) unless there is no other way, and say so first.
- The APK file name carries the DS version and the integrated Stadion version and commit, nothing else. `build.sh` derives it from `android/gradle.properties`.
- Vulkan stays in the code but switched off (`STADION_DS_VULKAN`, default `OFF`). OpenGL ES is the renderer.
- Every release also updates `README.md`, `docs/index.html`, `recompa.json` and `CHANGELOG.md`, plus the versions in `android/gradle.properties`.
- Never commit ROMs, saves, extracted textures, packs or signing files.

## Pitfalls

- Never edit `libultraship/` or `hippodrome-utils/` here. They stay at upstream's commits; renderer changes go into `cmake/StadionDS.cmake`.
- `git submodule update` resets the submodules to the recorded commit. If a submodule bump is not committed yet, that silently undoes it. Check `git status` and `git diff --submodule` first.
- The Java package stays `com.teamhippodrome.stadion` although the app ID is `io.github.exusxt.stadionds`. JNI function names depend on it, so a native method needs the same name in Java and C++. A mismatch only shows at run time.
- `PanelPlus.java` option bits must match the enum in `src/port/ds/panel.h`.
- Functions shared by game and port are declared once, in `src/port/StadionPort.h`, never with a local `extern`.
- Editing `game/src` also changes the Japanese build, which compiles generated copies: configure again. If a new global is reported missing, run `tools/gen_jp_symbols.py`.
- The upstream workflows (`release.yml`, `nightly.yml`, `android.yml`) use another key and version scheme. Do not publish this fork with them.
