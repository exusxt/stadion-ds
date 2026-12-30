# Stadion DS for Android

Stadion DS installs as `io.github.exusxt.stadionds` alongside Stadion. ROMs, settings and saves are separate. The Java namespace remains unchanged for SDL and JNI. Use the launcher to import copies of your own files.

## Comfort and Pokédex additions (v0.1.5)

Open **Tools → Stadion DS → Comfort** in the Android launcher.

- **Updates** checks the latest stable release on GitHub. Automatic checks are off by default. When enabled, the launcher checks at most once a day. Confirm to open a newer release in your browser. Installation is manual.
- **Backup** exports the selected Stadium save as a 128 KiB `.fla` file. Android pre-fills the editable filename `Stadion-DS_YYYY-MM-DD_HH-mm-ss.fla` using local time. Choose a location outside the app in the Android file picker. To restore, select the matching ROM, pick the backup and confirm. The launcher activates a separate imported copy and keeps the previous save. Game Boy saves are separate.
- **OLED theme** uses a true-black background and outlined cards on the lower screen. Selected controls stay green. The home screen, Pokédex, type chart and battle controls remain visible and interactive without an idle timeout. The theme is off by default and leaves the upper screen unchanged.

In the Pokédex, tap the star on an entry to save a favorite. Use the star filter in the list to search favorites across ROM languages. Tap **Compare** on an entry and select another species to see both sets of base stats. Green highlights the higher value.

Tap the music note for the selected Pokémon's cry from your ROM. **Auto** plays cries when you open entries and is off by default. Check the voice and master volume settings if you hear no sound.

## Second-screen Pokédex (v0.1.4)

Enable the second display under **Tools → Stadion DS** and launch a supported ROM. Once the game has loaded its names, the lower display has three tabs. **Home** becomes **Battle** during team selection and battles. Tap it to return to the original controls. Opening a reference tab does not pause the game or its timers.

- **Pokédex** lists all 151 species with their game icons. Tap the search field, enter part of a name or number on the lower display, then tap **Results**. Use **×** to clear the filter. Try 025, 25 or a localized name. The keyboard includes additional pages for Japanese characters.
- Tap an entry to see its types, base HP, Attack, Defense, Speed and Special, plus incoming damage multipliers for all 15 types. Arrows browse in Pokédex order.
- In a supported battle, tap **Follow VS** to track the active opponent by species even if it has a nickname. Turn it off or browse manually to stop following. The Pokédex shows species data only.
- **Type chart** lets you select a type and switch between attacking and defending. The chart and entries use the original Stadium Gen I data. Optional rule changes and temporary battle effects can produce different live matchups in Battle Panel Plus.

For a device check, try a search outside battle, inspect Electric against Water/Flying (4×) and Ground (0×), then follow a CPU switch. Return to Battle and verify touch targets, switch confirmation and hold-for-details.

## Battle Panel Plus (v0.1.3)

Enable the second display under **Tools → Stadion DS**. Open **Battle Panel Plus** there and choose any combination of the following options before starting a game. All five default to off.

- **Hold for move details** — hold a move until the description appears. Release to dismiss. A short tap still attacks. You can inspect a move at zero PP.
- **Type effectiveness** — during command selection, regular damaging moves show 0× (immune), ¼×, ½×, 1×, 2× or 4× using the current battle rules. This is a type matchup only. Status moves and special damage formulas have no badge.
- **Opponent info** — the header shows the active opponent’s name, types, HP bar and status. No opposing bench, moves or numeric HP are shown.
- **Animate HP bars** — smooth transitions follow the HP values already published by the HUD. A new opponent starts at its own HP.
- **Stat changes** — during command selection, nonzero stages appear under 1P and VS in attack, defense, speed, special, accuracy and evasion order.

On a handheld, test a long press followed by a short tap, switching with two taps, a stat change, a KO and a new opponent. Check the original layout again with all five options disabled.

## Build and test

Follow [Building](BUILDING.md) for JDK 21, SDK 36, NDK 29.0.14206865 and CMake 3.31.6. Initialize the pinned submodules. From the repository root run

```sh
(cd android && ./gradlew --max-workers=4 assembleDebug)
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

Repeat without clean for incremental builds. Gradle uses its own native build directory. The first run downloads dependencies. Keep the same signing key between installs.

From the Android home page select **Enhancements** below Graphics and Sound. This opens the same seven categories as the desktop launcher. Swipe up or down on the list, use the D-pad or drag the scrollbar. Gestures starting on a custom Stat Exp slider adjust its value.

During battle, tap a reserve Pokémon twice within three seconds to switch. A different reserve becomes the new selection. Moves and pre-battle team selection still take one tap.

**Enhancements → Quality of Life → Mew & Mewtwo** is off by default. It adds just the missing pair to each rental list at the cup’s rental level. Duplicate, level and total level checks remain in effect. Leave the separate Enter any Pokémon cheat off to keep those checks.

**Enhancements → Quality of Life → Switch after KO** is off by default. In single-player trainer battles the option offers a free switch when only the CPU needs to replace a fainted Pokémon and you have a healthy reserve. The battle and selection timers pause while you decide. The game waits for both choices. Choose B to stay or A to open the normal party menu. There B selects slot 3 in larger parties and L returns to the question. The usual two-tap confirmation applies on the lower screen. The separate Shift battle rule remains available when this option is off.

**Next opponent** is optional and requires **Switch after KO**. Once the CPU commits to a replacement, both screens show its species before you choose. If a custom AI rule makes the CPU wait for your decision, the prompt appears without a preview. Turning off Switch after KO also clears Next opponent.

Open **Tools → Stadion DS**. The second display is on by default. HD textures and recording are off. Settings apply at game start.

- Test a single player battle against the CPU with summary bars both on and off. Check the six picks, L undo, four moves, PP, switches, status and HP timing against the top HUD. Try closing and reopening the lid. The first available Android presentation display shows the panel for player one. Outside supported battle screens the panel shows a clock, elapsed session time and ROM, HD and capture status. The pack size counts indexed keys. Replacements count successful GPU upload substitutions, including repeats. New files counts successful capture writes in this run.
- Follow the [Stadium4x guide](../tools/stadium4x/README.md) to build a pack for the exact ROM. Test with and without a pack, including a different region. Import copies the file into private app storage. Old HTC packs are incompatible.
- Optional capture records original Fast3D uploads before replacement. New files are limited to 512 MiB and 30,000 distinct keys per run. Recording uses synchronous storage and can cause stutter. A German capture can be copied with

```sh
adb pull /sdcard/Android/data/io.github.exusxt.stadionds/files/Stadium4x-Capture/6
```

The ROM exporter uses Stadion segment tables and archive indices plus Stadium4x geometry, with explicit German offsets and localized menu ordering. The upstream decomp media exporter needs a matching decomp build and has gaps for dynamic menus and scene models. A decoded image does not guarantee a Fast3D match. Capture adds exact rendered crops, palette variants and dynamic textures for visited scenes. V3 indexes menu and portrait strips against full images. extra.json describes decompressed bank sizes, offsets, formats, dimensions, expected Fast3D keys and localized slots, plus per-version fragment bases. Only fixed localized slots in unique international banks bypass the key check. Font banks follow Font_LoadSet and Font_LoadAuxTexture (144 cells with widths internationally, 256 without widths in Japan). V4 also reads the Japanese icon and model directories and PRESJPEG streams. The final model bank and some Japanese menus remain unsupported. No completeness guarantee is possible from a single playthrough.

## Android versioning

Edit `android/gradle.properties`. For each DS release, set `stadionDsVersion` to the GitHub release version without the leading v and increase `stadionDsVersionCode`. When integrating upstream, record the upstream release and the short upstream commit in `stadionBaseVersion` and `stadionBaseCommit`. The current base is [108 commits after v0.1.1](https://github.com/team-hippodrome/stadion/compare/v0.1.1...14c3af7).

Android shows `<DS version>+stadion.<base version>.g<commit>`. The local signing script derives the filename from the signed manifest. GitHub tags use only the DS version. Existing release assets keep their original names.

## Integration and upstream updates

The Android-only CMake adapter generates a build-tree copy of Fast3D's interpreter at configure time. Review UploadTimed and TextureUploadScope after a libultraship change. DS hashes width and height in little endian and decoded RGBA8 with transparent RGB zeroed. The high word is CRC32 of dimensions followed by pixels, the low word Adler32 of pixels. SDS4 v1 stores a magic, version, ROM enum and count followed by 24-byte entries (64-bit key and 32-bit original width, height, absolute offset and length) and independent zlib-compressed 4× RGBA8 images. The updated builder also indexes JPEG tiles by compressed stream and row-major MCU number. The Android decoder associates each decoded 16×16 tile with this alternate key. Direct RGBA matches take priority, including user captures. A failed lookup falls back to original pixels. To update an international project run builder option 4 and the listed update workflows (06–09) before rebuilding with option 3. Preserve enum ordering or bump the format version.

Keep origin pointing at exusxt/stadion-ds and upstream at team-hippodrome/stadion. Start from a clean, committed fork branch. Review changes in a temporary branch before merging back.

```sh
git fetch upstream
git switch -c sync/stadion-update main
git merge upstream/main
git submodule update --init --recursive
python3 tools/check_port_decls.py
python3 tools/check_rules.py
python3 tools/test_rom_layouts.py
python3 tools/test_launcher_text.py
python3 tools/test_launcher_directory.py
```

Review ROM tables and hashes, HUD structures, input hooks, SDL activity lifecycle and Fast3D. Rebuild and repeat the device checks. Keep game sources and submodules at upstream revisions.

Upstream workflows are retained. checks.yml runs source checks. android.yml is reusable and derives its version code from commit time. launcher.yml includes Android debug builds. build.yml, release.yml and nightly.yml cover multiple platforms. update-libultraship.yml can propose dependency upgrades. Avoid stock publication jobs for this fork. The upstream signing scripts expect the original certificate. Use a separate fork key and Android-only publishing process before a public release.

## Recompa releases

Keep the root [recompa.json](../recompa.json) in sync with the playable dumps in
[src/port/rom_check.h](../src/port/rom_check.h). Each accepted entry is an alternative
for one required ROM. Check the manifest before publishing from the repository root.

```sh
pipx run check-jsonschema --schemafile https://recompa.app/schema/recompa.json recompa.json
```

Release builds include the file as `assets/recompa.json`. Sign with the same Stadion DS
release key and publish a regular GitHub release with the APK. For easier metadata
updates, also attach the root file alongside the APK in the release command or run
`gh release upload "$TAG" recompa.json` with the published tag. Keep the GitHub topic
`recompa` on the fork. The Android file picker handles the prepared .z64 file.

## HD regression checks

Use a pack built from the same ROM, with recording off. Check the mode selection background with normal, Doduo and Dodrio Tower progress and during the night transition. The renderer matches the linear 320×240 upload against decoded JPEG tiles. It reuses the full 4× image or assembles all 300 HD tiles. Incomplete sets fall back to the original.

Compare two differently colored Pokémon of the same species in team selection and battle. The game reports keys before and after modifying model textures, palettes and icons. The renderer applies the game's RGBA8 adjustment to the HD base and retains alpha. Exact replacements have priority. The cache holds two backgrounds and up to 8 MiB of tinted images and resets when a pack starts. Check again with HD disabled and after switching ROMs.
