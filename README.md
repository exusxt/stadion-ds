# <img src="docs/assets/mark.svg" width="40" height="40" alt="" align="absmiddle"> Stadion DS for Android

<a href="https://quiverlauncher.com/apps/pokemon-stadium-stadion-dual"><img src="https://cdn.quiverlauncher.com/v1/badges/pokemon-stadium-stadion-dual/installs.svg" alt="Stadion Dual on Quiver Launcher" width="211" height="26" align="middle"></a>&nbsp;&nbsp;<a href="https://recompa.app/port/pokemon-stadium-recomp/"><img src="https://recompa.app/badge-en.svg" alt="Stadion DS on Recompa" width="116" height="36" align="middle"></a>

[Project website](https://exusxt.github.io/stadion-ds/)

Stadion DS is an Android fork of [Stadion](https://github.com/team-hippodrome/stadion), a native port of an N64 game, for dual-screen handhelds such as the AYN Thor. Use the lower screen for battle controls, the Pokédex and the type chart, or play on one screen with the panel beside the game or turned off. HD textures are optional. Its sister project for the sequel is [Diaulos DS](https://github.com/exusxt/diaulos-ds).

⭐ **Giving us a star on GitHub?** Please give one to [Stadion by Team Hippodrome](https://github.com/team-hippodrome/stadion) too. Without it, Stadion DS most likely wouldn't exist.

> [!IMPORTANT]
> **Playing on a single screen?** Stadion DS is designed for dual-screen handhelds such as the AYN Thor. Since v0.2.1 it can also put the panel and a touch controller beside the game, but this has not been tested on phones yet. If you don't need the panel, we recommend [the original Stadion project](https://github.com/team-hippodrome/stadion).

### Dual-screen devices

| Device | Android | Status |
| --- | --- | --- |
| AYN Thor | 13 | Tested |
| Retroid Pocket Duo | 16 | Not tested yet |
| Retroid Pocket Duo Lite Plus | 16 | Not tested yet |
| Retroid Pocket Duo Lite | 15 | Not tested yet |
| AYANEO Pocket DS | 13 | Not tested yet |
| Anbernic RG DDS | 16 | Not tested yet |
| Anbernic RG DS | 14 | Not tested yet, HD textures may be too demanding |
| ONEXSUGAR Sugar 1 | n/a | Not tested yet |

Other dual-screen devices with Android 10 or newer may work too. Tried one? Please [open an issue](https://github.com/exusxt/stadion-ds/issues/new/choose) with your device, whether the lower screen and touch work, and how it runs. If something goes wrong, attach the report from **Files & help → Export diagnostics**. Please don't upload any ROMs.

[![Stadion DS gameplay on the AYN Thor showing both screens](https://i.ytimg.com/vi/eVmzkqltE8s/hqdefault.jpg)](https://youtu.be/eVmzkqltE8s)

[Watch the dual-screen gameplay demo on YouTube](https://youtu.be/eVmzkqltE8s) to see the battle and touch controls in action on the AYN Thor.

## Download v0.3.1

Get Stadion DS through Quiver Launcher or Recompa, or use the signed APK below.

| | [Quiver Launcher](https://quiverlauncher.com/apps/pokemon-stadium-stadion-dual) | [Recompa](https://recompa.app/port/pokemon-stadium-recomp/) |
| --- | --- | --- |
| **Find it** | Search for **Stadion Dual** | Open the [game’s page](https://recompa.app/port/pokemon-stadium-recomp/) and choose **Stadion DS** |
| **What it does** | Installs, updates and starts Stadion DS | Installs, updates and starts Stadion DS |
| **Your ROM** | Add it in the Stadion DS launcher | Add it in the Stadion DS launcher |

| Download | Use |
| --- | --- |
| [Signed Android APK](https://github.com/exusxt/stadion-ds/releases/download/v0.3.1/Stadion-DS-v0.3.1_Stadion-v0.2.0-4fc88f8.apk) | Install on Android 10 or newer (ARM64). |
| [Stadium4x Builder V4 for Windows](https://github.com/exusxt/stadion-ds/releases/download/v0.3.1/Stadion-DS-Builder-Windows-v4.zip) | Build your own HD pack on Windows. |
| [Stadium4x Builder V4 for Linux](https://github.com/exusxt/stadion-ds/releases/download/v0.3.1/Stadion-DS-Builder-Linux-v4.tar.gz) | Build your own HD pack on Linux. |

[Release notes](https://github.com/exusxt/stadion-ds/releases/tag/v0.3.1) · [Changelog](CHANGELOG.md) · [Android guide](docs/STADION_DS.md) · [Builder guide](tools/stadium4x/README.md)

Install the APK, open Stadion DS and import your own [supported 32 MiB .z64 ROM](docs/USAGE.md#1-verify-your-rom). The separate application ID `io.github.exusxt.stadionds` lets you keep upstream Stadion installed. The two apps have separate saves, settings and imported files.

**Updating Stadion DS?** Install the signed APK over your existing copy to keep your saves and settings. Existing HD packs for the same ROM still work. The V4 builders now also cover the battle effects, see below.

## What’s new in v0.3.1

- **Surf with real foam.** Surf's water is redrawn at 16 times its resolution with fine foam, where HD packs offer four times. It works with every HD pack, old or new, and with **All without HD** also without one.
- **Smooth battle effects.** Effects that your HD pack does not contain, such as flames and sparks, are enlarged smoothly instead of showing large pixels. This needs no new pack.
- **Smooth textures, your choice.** Under **Graphics → Smooth textures**, **Missing effects** is the default. **All without HD** smooths every texture that has no HD picture, even without an HD pack. Text gets softer, and a scene may take a moment longer the first time. **Off** keeps the original pixels. It applies from the next game start.
- **Battle effects in your HD pack.** The builder now finds the effect textures too, 160 more with the USA 1.0 ROM. Use the new builder with your existing project: run option 4 and the workflow it lists, then rebuild with option 3. Only the new pictures are upscaled.
- **Clean reflections.** With an HD pack, the highlights on Voltorb, Magnemite and Magneton no longer show creases.
- **Full frame rate again.** After the display's refresh rate changes, for example while the device's screenshot tool is open, the game no longer stays slow until you close the lid.
- **Continue picks a move.** When your Pokémon is asleep, frozen, held or using Bide, the game still waits for a move. **Continue** on the lower screen now picks the usable one with the most PP.

## Added in v0.3.0

Much more to play, and much easier to set up.

### Two new cups

| | Ultra Cup | Junior Cup |
| --- | --- | --- |
| **Your Pokémon** | Up to level 75 | Up to level 40 |
| **Opponents** | Level 75 | Level 35 to 40 |
| **Rentals** | 149 Pokémon at level 75 | 129 that have evolved once at most, at level 40 |
| **Leagues** | Four, from Poké Ball to Master Ball | Four, from Poké Ball to Master Ball |
| **Trainers** | New ones with their own teams and lines | New ones with their own teams and lines |

![Cup selection with the Junior Cup at the bottom left and the Ultra Cup at the bottom right, beside the Prime Cup](docs/assets/cups/selection.jpg)

*Screenshot from the AYN Thor, with the German ROM and an HD pack.*

- **Your own progress and teams.** Both cups keep their own medals and registered teams, apart from the Prime Cup.
- **A rival who comes back.** While the Ultra Cup is on, Pokémon Trainer Exus is the last opponent there and of the Prime Cup's Master Ball.
- **On the lower screen too.** Team recommendation, team helper and battle advice work in both cups.

Turn them on under **Tools → Stadion DS → Extra cups**. Both are off by default. They are not available with the Japanese ROM as the main game.

### Easier to use

- **Assistant.** Answer three questions about your device, the difficulty and the help you want, and get a list of recommended settings. You choose which ones to apply. It opens by itself on a new install. After an update, find it under **Tools → Stadion DS → Assistant**.
- **Back to the launcher.** Tap the red door at the end of the tabs to change a setting or the ROM without closing the app yourself. It asks first, because everything since your last save is lost. Without the panel, touch the game's picture to see the door.
- **Auto-play.** Turn it on below **PLAY** and the app starts straight into the game. The red door brings you back to the launcher. It is off by default.

| How hard should it be? | How much help do you want? |
| --- | --- |
| ![Assistant asking for the difficulty, from as easy to as hard as possible](docs/assets/easy/level.png) | ![Assistant asking for the help you want: full help, only info or no help](docs/assets/easy/help.png) |

| The red door | It asks first |
| --- | --- |
| ![Lower screen with the touch controller and the red door button at the end of the tabs](docs/assets/easy/door.png) | ![Question before going back to the launcher, with the buttons to keep playing or leave](docs/assets/easy/question.png) |

| Or touch the picture | Auto-play |
| --- | --- |
| ![Red door button at the top of the game's picture](docs/assets/easy/door-picture.jpg) | ![Launcher with the Auto-play switch below the PLAY button](docs/assets/easy/auto-play.png) |

*Screenshots from the AYN Thor, in German.*

See the guides to the [cups](docs/STADION_DS.md#custom-cups-extra-cups), the [assistant](docs/STADION_DS.md#setup-assistant) and the [way back to the launcher](docs/STADION_DS.md#back-to-the-launcher) for details.

## Added in v0.2.1

- **Play by touch.** A full N64 controller on the lower screen, with stick, directional pad and every button. It is in front in the menus and gives way to battles and the team selection. Turn on **Tools → Stadion DS → Controls tab with an N64 controller**. It is off by default.
- **One-screen mode.** The battle panel with Pokédex and type chart moves beside the game, with the touch controller around the picture. This makes Stadion DS playable on devices with one screen and without buttons, such as phones. Turn on **Tools → Stadion DS → Panel beside the game (one screen)**. It is off by default. So far it has only been tested on the AYN Thor.
- **Mini-games on the panel.** See the instructions, the time left and everyone's score for all nine Kids Club mini-games. The touch controller shows only the buttons you need, and larger.
- **Personal records.** Stadion DS now saves your best result in each mini-game, which the game itself does not do.
- **One backup for everything.** **Back up everything** puts your settings, records, Stadium saves, Game Boy saves and Pokédex favorites in one file, and **Restore everything** brings them back after a new install. ROMs and HD packs are not included.

| Touch controller | A mini-game |
| --- | --- |
| ![Lower screen with a full N64 touch controller](docs/assets/touch/controls.png) | ![Illustration of the lower screen in a mini-game with scores, record, stick and a large A button](docs/assets/touch/mini-game.png) |

| One screen | On a phone |
| --- | --- |
| ![Illustration of the one-screen mode with a mini-game on the left and the panel on the right](docs/assets/touch/one-screen.png) | ![Layout sketch of the one-screen mode on a phone with a placeholder for the game picture](docs/assets/touch/phone.png) |

*The controller is a screenshot from the AYN Thor. The other images are illustrations with sample data. The panel is in German. The phone is a layout sketch with a placeholder for the game's picture.*

See the [touch and one-screen guide](docs/STADION_DS.md#touch-controller-and-one-screen-v021) for details.

## Added in v0.2.0

Updated to [Stadion v0.2.0](https://github.com/team-hippodrome/stadion/releases/tag/v0.2.0).

- **Level adjustment.** Your Game Boy Pokémon can enter a cup even if their level is outside its range. They are levelled up or down when you pick them, in the cups and in Event Battle. If one cannot be levelled down, it is greyed out and the game tells you why. Your save is never changed. It is on by default under **Enhancements → Gameplay**.
- **Moves from Gold, Silver and Crystal are legal.** Moves brought back by trading are no longer marked in pink in battle.
- **On the lower screen too.** **Team building** and **Team recommendation** show and rate your Pokémon at their adjusted level.
- **Battle advice.** During a battle against the CPU, ★ on the lower screen marks the move that is worth most right now, or the Pokémon to switch to when that is clearly better. It plays the rest of the battle many times from where it stands, with the current HP, status, PP and stat changes. Turn it on under **Battle Panel Plus → Battle advice**. It is off by default and only a hint.
- **Blocked moves.** If a move is blocked, for example by Disable, the lower screen strikes it through and it can no longer be tapped. It also shows why your Pokémon cannot choose a move, such as when it is asleep or held. This is always on.

| The best move | Time to switch | A blocked move |
| --- | --- | --- |
| ![Illustration of the lower screen in battle with a star on Surf](docs/assets/battle-advice/move.png) | ![Illustration of the lower screen in battle recommending a switch to Charizard](docs/assets/battle-advice/switch.png) | ![Illustration of the lower screen in battle with Surf struck through as blocked](docs/assets/battle-advice/disabled.png) |

*Illustrations with sample data, with the panel in German.*

See the [battle advice guide](docs/STADION_DS.md#battle-advice-v020) for what it knows and how it decides.

## Added in v0.1.10

- **Recommendations for every challenge.** Besides the cups, Stadion DS now recommends six Pokémon for each gym of the Gym Leader Castle, for the Elite Four together with the rival, and against Mewtwo, in both rounds.
- **A much better rating.** Suggestions now come from simulated battles against the trainers ahead, with their real moves and stats. Green, gold and orange trainer numbers show who is easy, close or hard.
- **Create Pokémon.** Let Stadion DS make strong Pokémon that fit the cup, with moves they can really learn and the highest regular stats. The cup's species and level rules still apply, and your Game Boy save is never changed.
- **Who should start.** The three that the team helper suggests before a battle now come from the same simulation, and **★1** marks the one to begin with.
- **Its own switch.** Under **Battle Panel Plus**, turn on **Team building**, then **Team recommendation** and, if you like, **Create Pokémon**. All are off by default.

> **Updating from v0.1.9?** The recommendation now has its own switch. Turn on **Team recommendation** once to get it back.

| Pick your six | Get a recommended team | Or let Stadion DS create them |
| --- | --- | --- |
| ![Illustration of the team building screen with rentals and three picked Pokémon](docs/assets/team-building/pick.png) | ![Illustration of six recommended Pokémon for the Poké Cup](docs/assets/team-building/suggestion.png) | ![Illustration of six created Pokémon with their moves](docs/assets/team-building/created.png) |

*Illustrations with sample data, with the panel in German.*

[See team building on the project website](https://exusxt.github.io/stadion-ds/#team-building). See the [team building guide](docs/STADION_DS.md#team-building-v019) for how teams are rated.

## Added in v0.1.9

- **Team building on the lower screen.** When you enter or register a team, pick and remove your six Pokémon by touch. Choose from the rentals and, with a Game Boy save loaded, from your own party and boxes. Only Pokémon the cup allows are listed, and the buttons work as before.
- **A recommended team for each cup.** Use your own Pokémon, rentals or both, ask for another suggestion, or take the whole team with one tap.

## Added in v0.1.8

- **Team helper.** Before a battle against the CPU, the lower screen shows both teams with their types. ▲ and ▼ mark the opponents each of your Pokémon is strong or weak against, and ★ suggests three. Tap an opponent to see its weaknesses. Turn it on under **Battle Panel Plus → Team helper**.
- **Advice after a KO.** The switch question recommends staying in or switching to one of your reserves, with the reason. This needs the team helper plus **Switch after KO** and **Next opponent** under **Enhancements → Quality of Life**. It is only a hint, and you can still pick any answer.

| Compare both teams | Tap an opponent | Advice after a KO |
| --- | --- | --- |
| ![Illustration of the team helper with both teams and three suggested Pokémon](docs/assets/team-helper/overview.png) | ![Illustration of the team helper showing the weaknesses of a tapped opponent](docs/assets/team-helper/opponent.png) | ![Illustration of the switch question recommending Blastoise](docs/assets/team-helper/switch.png) |

*Illustrations with sample data, with the panel in German.*

[See the team helper on the project website](https://exusxt.github.io/stadion-ds/#team-helper). See the [team helper guide](docs/STADION_DS.md#team-helper-v018) for how matchups are rated.

## Added in v0.1.7

- **ROMs from Recompa.** When Recompa opens Stadion DS with a prepared ROM, the launcher takes it if none is set yet. This also covers the optional ROMs for **Enhancements → Restored content**. A ROM you chose is never replaced, and the file picker works as before. This is built in but not active yet, because the Recompa catalog doesn't list the ROMs for Stadion DS so far. See the [technical details](docs/STADION_DS.md#rom-handover).
- **Confirm sound after a KO.** Keeping your Pokémon at the switch question now plays the menu sound, just like switching.

## Added in v0.1.6

- **Stable memory during long battles.** A scrolling battle texture was stored again and again, for example while the switch question waited after a knockout. It now stays in memory once.
- **HD textures moved to Graphics.** Add, switch and enable packs under **Graphics → HD textures**, with one pack per ROM version. Existing packs and settings carry over.
- **Smoother HD packs.** Decoded textures, backgrounds and color variants share a 128 MiB cache. HD portraits now also appear on pre-battle, results and Gym Leader Castle cards.
- **Optional Tools tab.** Turn it on in **Battle Panel Plus** to see live FPS and RAM, export diagnostics and adjust sound on the lower screen.
- **No more flickering team selection**, with or without an HD pack.
- **Newer Stadion base** (ad7dfaa), 6 commits after the one in v0.1.5.

See the [Android guide](docs/STADION_DS.md) for the Tools tab and diagnostics.

## Added in v0.1.5

The screenshots below show v0.1.5 on an AYN Thor with German selected.

| Pokédex entry | Side-by-side comparison | Favorites filter |
| --- | --- | --- |
| ![Charizard with the cry and Auto buttons beside its icon](docs/assets/thor/entry.png) | ![Charizard and Caterpie with higher base stats in green](docs/assets/thor/compare.png) | ![Starred Pokémon only](docs/assets/thor/favorites.png) |

1. Open **Pokédex** on the lower screen and tap a Pokémon. Tap **♪ Cry** (*♪ Ruf*) beside the portrait to hear it once. **Auto** plays the cry as you browse entries, even during battle. If it sounds quiet, check the voice and master volume.
2. Tap **☆** on an entry to save it. Tap the star beside the search field to show only favorites. Tap it again to see all Pokémon.
3. Tap **Compare** (*Vergleichen*) and pick a second Pokémon. Green marks the higher base stat in each row.

[Open the illustrated Thor guide](https://exusxt.github.io/stadion-ds/#thor-guide) for the numbered controls, type chart and OLED theme.

### Back up before switching saves

<img src="docs/assets/thor/comfort.png" width="640" alt="Comfort menu with update checks, OLED theme and both save buttons">

In **Tools → Stadion DS → Comfort**, check the active ROM and save. Choose **Back up save** (left) and keep the suggested name, for example `Stadion-DS_2026-12-30_17-56-14.fla`. Save it outside the app. To restore, select the matching ROM, choose **Restore save** (right), pick the file and confirm. The previous N64 save is kept. Game Boy saves are separate.

To move everything to a new install, choose **Back up everything** in the same menu and save the `.json` file outside the app. After the new install, choose **Restore everything** and pick that file. Stadion DS then closes. Open it again and add your ROMs and HD packs, as these are not in the backup.

This menu also offers manual GitHub update checks, optional daily checks at startup and a true-black OLED theme. The lower screen stays interactive in both themes.

Under **Enhancements → Quality of Life**, enable **Switch after KO** to unlock **Next opponent**. Once the CPU chooses a replacement, both screens show its species. Press **A** to switch or **B** to stay. No preview is available when a custom rule makes the CPU choose after you.

## Pokédex and launcher basics

### Second-screen Pokédex and type chart

Enable the second display under **Tools → Stadion DS** and launch your ROM. Once the game loads the Pokémon names, three tabs appear on the lower screen.

- **Home / Battle** returns to the dashboard or touch controls. **The game and battle timers keep running while you browse.**
- **Pokédex** lists all 151 Pokémon with their in-game icons. Tap the search field, enter part of a localized name or a number such as `25` or `025` on the lower-screen keyboard, then tap **Results**. Tap **×** to clear the filter.
- **Type chart** lets you select any of the 15 original types. Choose **Attack** to see how that type fares against each defender, or **Defense** to check incoming attacks.

Open an entry to see its types, base HP, Attack, Defense, Speed and Special, plus defensive matchups for both types combined. For example, Electric deals 4× damage against Water/Flying. The Pokédex and chart use the original Stadium Gen I rules. Battle Panel Plus reflects the active battle rules, so custom settings can change its multipliers.

During a supported CPU battle, tap **Follow VS** to track the active opponent by species, even if it has a nickname. Tap again or browse manually to stop following.

### Android launcher icon

The app now uses the green dual-screen icon from the [project website](https://exusxt.github.io/stadion-ds/#pokedex). It adapts to launcher shapes and supports themed icons.

## Battle Panel Plus

Enable the second display under **Tools → Stadion DS**, then open **Battle Panel Plus** before starting the game. All options are **off by default**. Choose any combination or leave them off to keep the original layout.

| Option | On the lower screen |
| --- | --- |
| **Move details** | Hold a move to see its type, base power, accuracy and description from your ROM, even at zero PP. Release to close the details without attacking. A short tap still selects a usable move. |
| **Type effectiveness** | During command selection, regular damaging moves show 0× (immune), ¼×, ½×, 1×, 2× or 4× under the current battle rules. Status moves and moves with special damage formulas have no badge. |
| **Opponent info** | See the active opponent’s name, types, HP bar and status. The panel keeps the opponent’s moves, reserves and exact HP hidden. |
| **Animated HP bars** | HP bars move smoothly as the main screen shows damage or healing. Switching Pokémon resets the bar to the new Pokémon’s HP. |
| **Stat changes** | During command selection, 1P and VS show boosts and drops in Attack, Defense, Speed, Special, Accuracy and Evasion. Only changed stats appear. |
| **Team building** | Pick and remove your six by touch when you enter or register a team. |
| **Team recommendation** | Get a recommended team for each cup, ball and round, the Gym Leader Castle and Mewtwo. Needs **Team building**. |
| **Create Pokémon** | Adds strong Pokémon made for the cup, with moves they can learn. Needs **Team recommendation**. |
| **Battle advice** | In a battle against the CPU, see which move is worth most this turn and when to switch to whom. |
| **Team helper** | Before a battle against the CPU, compare both teams by type and see a suggested three and who should start. After a KO, get a recommendation to stay in or switch. |

All options were tested on the AYN Thor. [Explore Battle Panel Plus on the project website](https://exusxt.github.io/stadion-ds/#plus).

## HD textures and release details

- **HD mode selection.** All four island backgrounds support HD replacements, including the night transition and GB Tower upgrades. The renderer can load a complete image or assemble it from 300 HD tiles.
- **Pokémon colors.** Models, palettes and party icons now use the game's color adjustments on HD artwork. Pokémon of the same species can retain different colors based on their nicknames and trainers.
- **Texture caching.** Decoded textures, assembled backgrounds and recolored images share a 128 MiB cache. Exact pack entries take priority over generated variants.
- **Stadium4x Builder V4.** The builder extracts 152 Pokémon icons, 2,503 model images and 39 JPEGs directly from the Japanese ROM.
- **Independent versioning.** Stadion DS v0.3.1 (Android versionCode 14) is based on [Stadion v0.2.0](https://github.com/team-hippodrome/stadion/releases/tag/v0.2.0) (4fc88f8). The APK filename and Android version name include the upstream version and commit.
- **Recompa integration.** The APK includes the [Recompa manifest](https://github.com/exusxt/stadion-ds/releases/download/v0.3.1/recompa.json). The separate download is for catalog updates. Players only need the APK and their own ROM.

## What this fork adds

- **Second-screen battle panel.** Pick your team, check HP, status and PP, and choose moves by touch. The panel follows your selection order and the HP shown on the main screen. Tap the same reserve twice within three seconds to switch. A different tap changes the selection. Outside battles, the panel shows a clock, session time, ROM and texture status.
- **Android Enhancements menu.** Open all seven upstream desktop categories from the Android launcher. Swipe to scroll, drag the scrollbar or use the D-pad.
- **Switch after KO.** In single-player trainer battles, when only the CPU needs a replacement and you have a healthy reserve, the game pauses the timers and waits for both choices. Press B to stay or A to open the party menu for a free switch. In that menu B resumes its usual role and L returns to the question.
- **Mew & Mewtwo rentals.** Add both to rental lists at the cup’s rental level. Duplicate, level and total-level rules still apply. Both battle options are independent and off by default under **Enhancements → Quality of Life**.
- **ROM-specific HD textures.** The Fast3D loader supports Stadium4x `.sds4` packs, including boot and title graphics, fonts, menu strips, portraits and JPEG backgrounds. **Graphics → HD textures** adds and switches packs. **Tools → Stadion DS** controls the panel (on by default) and optional capture (off by default). Changes apply when you start the game.
- **Local Android builds.** The incremental `./build.sh` helper logs to `build.log`, signs the APK with a locally configured key and checks alignment, certificate and application ID. See the [build guide](docs/STADION_DS.md#build-and-test) for development builds without a release key.

## Make and install an HD texture pack

1. Extract the builder on your computer. Install [chaiNNer 0.26.1](https://github.com/chaiNNer-org/chaiNNer/releases/tag/v0.26.1) and its PyTorch dependency. Run `Stadium4x.cmd` on Windows or `bash Stadium4x.sh` on Linux.
2. Choose **1** and select the exact ROM you play on Android. Open the generated project in `C:\Stadium4x` or `~/Stadium4x`. Run each non-empty workflow **01–04** in chaiNNer. Keep the output names, transparency and 4× scale.
3. Choose **3** in the builder and copy the resulting `.sds4` to your device. In the launcher, select the matching ROM first. Open **Graphics → HD textures → Add**, select the file and start the game.

**Updating an existing project to V4?** Choose **4** with the original ROM, run only the listed update workflows and rebuild with **3**. This adds the new artwork to existing Japanese projects.

ROM extraction was tested with US, German, French, Spanish, Italian and Japanese dumps. Some Japanese menus and the final Japanese model bank remain unsupported. Unmatched graphics keep their original resolution. [Optional capture](tools/stadium4x/README.md) can fill gaps. No ROMs or texture packs are bundled. Legacy `.htc` packs are incompatible.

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
- HD texture packs built from your own ROM with [Stadium4x](docs/USAGE.md#hd-texture-packs).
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
