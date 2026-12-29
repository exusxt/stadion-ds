# Stadion DS for Android

Stadion DS is an Android fork of [Stadion](https://github.com/team-hippodrome/stadion) for dual-screen handhelds such as the AYN Thor. Use the lower screen for battle controls, or play on one screen with the panel disabled. HD textures are optional.

[![Stadion DS gameplay on the AYN Thor showing both screens](https://i.ytimg.com/vi/eVmzkqltE8s/hqdefault.jpg)](https://youtu.be/eVmzkqltE8s)

[Watch the dual-screen gameplay demo on YouTube](https://youtu.be/eVmzkqltE8s) to see the battle and touch controls in action on the AYN Thor.

## Download v0.1.1

| Download | Use |
| --- | --- |
| [Signed Android APK](https://github.com/exusxt/stadion-ds/releases/download/v0.1.1/Stadion-DS-v0.1.1.apk) | Install on Android 10 or newer (ARM64). |
| [Stadium4x V3 for Windows](https://github.com/exusxt/stadion-ds/releases/download/v0.1.1/Stadion-DS-Builder-Windows-v3.zip) | Build your own HD pack on Windows. |
| [Stadium4x V3 for Linux](https://github.com/exusxt/stadion-ds/releases/download/v0.1.1/Stadion-DS-Builder-Linux-v3.tar.gz) | Build your own HD pack on Linux. |

[Release notes](https://github.com/exusxt/stadion-ds/releases/tag/v0.1.1) · [Android guide](docs/STADION_DS.md) · [Builder guide](tools/stadium4x/README.md)

Install the APK, open Stadion DS and import your own [supported 32 MiB .z64 ROM](docs/USAGE.md#1-verify-your-rom). The separate application ID `io.github.exusxt.stadionds` lets you keep upstream Stadion installed. The two apps have separate saves, settings and imported files.

## What this fork adds

- **Second-screen battle panel.** Pick your team, check HP, status and PP, and choose moves by touch. The panel follows your selection order and the HP shown on the main screen. Tap the same reserve twice within three seconds to switch. A different tap changes the selection. Outside battles, the panel shows a clock, session time, ROM and texture status.
- **Android Enhancements menu.** Open all seven upstream desktop categories from the Android launcher. Swipe to scroll, drag the scrollbar or use the D-pad.
- **Switch after KO.** In single-player trainer battles, when only the CPU needs a replacement and you have a healthy reserve, the game pauses the timers and waits for both choices. Press B to stay or A to open the party menu for a free switch. In that menu B resumes its usual role and L returns to the question.
- **Mew & Mewtwo rentals.** Add both to rental lists at the cup’s rental level. Duplicate, level and total-level rules still apply. Both battle options are independent and off by default under **Enhancements → Quality of Life**.
- **ROM-specific HD textures.** The Fast3D loader supports Stadium4x `.sds4` packs, including boot and title graphics, fonts, menu strips, portraits and JPEG backgrounds. **Tools → Stadion DS** controls the panel (on by default), HD textures and optional capture (both off by default). Changes apply when you start the game.
- **Local Android builds.** The incremental `./build.sh` helper logs to `build.log`, signs the APK with a locally configured key and checks alignment, certificate and application ID. See the [build guide](docs/STADION_DS.md#build-and-test) for development builds without a release key.

## Make and install an HD texture pack

1. Extract the builder on your computer. Install [chaiNNer 0.26.1](https://github.com/chaiNNer-org/chaiNNer/releases/tag/v0.26.1) and its PyTorch dependency. Run `Stadium4x.cmd` on Windows or `bash Stadium4x.sh` on Linux.
2. Choose **1** and select the exact ROM you play on Android. Open the generated project in `C:\Stadium4x` or `~/Stadium4x`. Run each non-empty workflow **01–04** in chaiNNer. Keep the output names, transparency and 4× scale.
3. Choose **3** in the builder and copy the resulting `.sds4` to your device. In the launcher, select the matching ROM first. Open **Tools → Stadion DS → Import .sds4 pack**, select the file, enable HD textures and start the game.

Already have a project? Choose **4** with the original ROM, run only the listed update workflows and rebuild with **3**.

The builder was tested with US, German, French, Spanish and Italian ROMs. Japanese extraction is partial and unverified. Unmatched graphics, including some runtime color variants, keep their original resolution. [Optional capture](tools/stadium4x/README.md) can fill gaps. No ROMs or texture packs are bundled. Legacy `.htc` packs are incompatible.

---

# Upstream Stadion

The following platform list, downloads and credits refer to the original project.

> Stadium - From Latin stadium (“a measure of length, a race course”) (commonly one-eighth of a Roman mile; translated in early English Bibles by furlong), from Ancient Greek στάδιον (**stádion**, “a measure of length, a running track”), especially the track at Olympia, which was one stadium in length.

Stadion is a native PC and Android port of an N64 game, built on a fork of [libultraship](https://github.com/team-hippodrome/libultraship) and our decomp [pokestadium](https://github.com/team-hippodrome/pokestadium). The game is now available to be played on:
- Windows (x64 and ARM64)
- macOS (Apple Silicon)
- Linux (x86_64 AppImage)
- Android (ARM64, Android 10 or newer)

To download the game, please see the [latest release](https://github.com/team-hippodrome/stadion/releases/latest).

> **Note:** You must supply your own big-endian `.z64` ROM (32 MiB): USA 1.0, Rev 1 or Rev 2, Europe (English 1.0 or Rev 1), France, Germany, Spain, Italy or Japan (ポケモンスタジアム２). See the [supported ROM checksums](docs/USAGE.md#1-verify-your-rom). Transfer Pak and Game Boy Tower features also need your own Game Boy ROMs and saves.

<a href="https://quiverlauncher.com/apps/pokemon-stadium-stadion">
  <img src="https://cdn.quiverlauncher.com/v1/badges/pokemon-stadium-stadion/installs.svg" alt="Quiver Launcher installs" height="26" />
</a>

- [**Join our Discord server**](https://discord.com/invite/8EvuQxbxu8)
- [**Report an issue**](https://github.com/team-hippodrome/stadion/issues/new/choose)
- [**Building Instructions**](docs/BUILDING.md)
- [**Setup, settings and troubleshooting**](docs/USAGE.md)

## Features
- Full Transfer Pak support with your own Game Boy ROMs and saves.
- Built-in Game Boy Tower.
- Local multiplayer for up to 4 players, with keyboard and controller mapping.
- Widescreen support.
- High internal resolutions, up to 2160p or your window's full size.
- Anti-aliasing.
- Frame interpolation for smooth motion.
- DirectX 11, OpenGL, Metal and Vulkan renderers.
- A launcher that checks your ROM and save files, imports existing N64 saves and backs them up automatically.
- Restored Content from the Japanese and English versions.
- Harder Vs Mewtwo Fight.
- Continues in the Gym Leader Castle.
- Bug Fixes.
- Trainer Memory: have a record of what moves opponent trainers have used,
- Move Queuing: Press Z during move animations to queue a move.
- Hue editor to change your Pokemon's hue without changing its nickname.
- Move descriptions: Press the D pad to get a description of moves.
- Watch Pokemon Showdown replays in-game.
- Highly Customizable mechanics rules: from gen1 purist to modern Pokemon.

## Acknowledgments
- The [decompilation contributors](https://github.com/michiiik/pokestadium).
- The [libultraship contributors](https://github.com/Kenix3/libultraship).
- [Harbour Masters](https://github.com/HarbourMasters) for the porting framework and tooling used by this project.

---

Part of the [R.A.I.D. (Retro AI Development) Community](https://discord.gg/tCpZzcFwv8)
