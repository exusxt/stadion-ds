# Stadion DS changelog

## 0.3.1

Android versionCode 14 · Stadion base unchanged at v0.2.0 (4fc88f8).

- Add **Smooth textures** under **Graphics**. **Missing effects** is the default and covers the next two points. **All without HD** enlarges every texture that has no HD picture, also without an HD pack; text gets softer and a scene may take a moment longer the first time. **Off** keeps the original pixels. It applies from the next game start.
- With an HD pack, battle effects that the pack does not contain, such as flames and sparks, are enlarged smoothly instead of showing large texels. Existing packs need no rebuild.
- **Surf** has sharp water. Its two small pictures are redrawn with 16 times the resolution and fine foam, which no upscaled pack can offer. This works with every pack, and with **All without HD** also without one. **Off** shows the picture from the pack.
- With an HD pack, the reflections on Voltorb, Magnemite and Magneton no longer show creases and streaks.
- After the display's refresh rate changes, for example while the device's screenshot tool is open, the game returns to its full frame rate by itself. Before, it could stay low until the lid was closed and opened again.
- **Continue** on the lower screen now works when your Pokémon is asleep, frozen, held by a trapping move, holding the opponent or using Bide. Before, it only opened the move list. The game still asks for a move in these cases, so it picks the usable one with the most PP left. Struggle already worked.
- The HD pack builder now finds the textures of the battle effects. Option 4 adds them to an existing project, and only the new pictures are upscaled.

## 0.3.0

🎁 **Happy New Year!** We know, most people give socks. You get two new cups with eight leagues, an assistant that sets everything up for you, and a red door. Unwrapping takes one tap on the APK, and there is no need to keep the receipt: your saves and settings stay where they are.

Android versionCode 13 · Stadion base unchanged at v0.2.0 (4fc88f8).

- Add the **Ultra Cup** (level 75) and the **Junior Cup** (levels 35 to 40, for Pokémon that have evolved once at most) under **Tools → Stadion DS → Extra cups**, both off by default. Each has four leagues with its own trainers, rental Pokémon and lines. They are not available with the Japanese ROM as the main game.
- While the Ultra Cup is on, Pokémon Trainer Exus is also the last opponent of the Prime Cup's Master Ball, with a team of their own.
- Add a setup **Assistant** under **Tools → Stadion DS**. Three questions about your device, the difficulty and the help you want lead to a list of recommended settings. You choose which ones to apply. It opens by itself once on a new install, not after an update or a restored backup.
- Add a way back from the running game to the launcher: the red door at the right end of the lower screen's tabs, also with one screen. It asks first, because the app restarts for this and everything since the last save is lost. Without the panel, the door appears on the game's picture for ten seconds at the start and whenever you touch it, and the Back key asks too.
- **Auto-play** now works on Android: the switch below PLAY starts the game directly the next time. It is off by default. The launcher still appears after the red door, and when the game ended before it reached its menus.

## 0.2.1

Android versionCode 12 · Stadion base unchanged at v0.2.0 (4fc88f8).

- Add **Panel beside the game (one screen)** under **Tools → Stadion DS**, off by default. Once the game runs, the battle panel with Pokédex and type chart stands on the right and a full touch controller around the picture, for devices with one screen and without buttons. The picture keeps its 4:3 or 16:9 shape. Camera cutouts, round corners and Android's edge gestures are taken into account.
- Add a **Controls** tab with a full N64 controller to the lower screen, off by default. It is in front in the menus and gives way to battles and the team selection, which get A, B and START and a small direction pad of their own.
- Show the nine Kids Club mini-games on the panel instead of the overview: the instructions and button meanings in the game's own words, and during the game the time left, everyone's score and, in a tournament, the wins. Your personal record for each mini-game is saved and shown, which the game itself does not do. With the touch controller, only the buttons this mini-game needs are shown, and larger.
- Add **Back up everything** and **Restore everything** under **Tools → Stadion DS → Comfort**: one file with all settings, the Stadium saves of all ROM versions in use, the Game Boy saves and the Pokédex favorites, for example for a new install. ROMs and HD packs are not included. The backup of a single save stays as it was.

## 0.2.0

Android versionCode 11 · Based on [Stadion v0.2.0](https://github.com/team-hippodrome/stadion/releases/tag/v0.2.0) (4fc88f8).

- Update the Stadion base to v0.2.0. It adds **Level adjustment** under **Enhancements → Gameplay**, on by default: Game Boy Pokémon outside a cup's level range are levelled up or down when you pick them, in the cups and in Event Battle. Those that cannot be levelled down are greyed out with the reason. Your save is never changed.
- Moves brought back from Gold, Silver and Crystal no longer count as illegal in battle (also from Stadion v0.2.0).
- Show and rate your own Pokémon at their adjusted level in **Team building** and **Team recommendation** on the lower screen.
- Add optional **Battle advice** under **Battle Panel Plus**, off by default. In battles against the CPU, ★ marks the move that is worth most this turn, or the Pokémon to switch to when that is clearly better, also after one of yours fainted. It simulates the rest of the battle from the current HP, status, PP, stat changes and blocked moves.
- Show on the lower screen which move is blocked, for example by Disable. It is struck through and cannot be tapped. The same goes for all moves when your Pokémon cannot choose one: asleep, frozen, held by a trapping move, recharging or locked into its attack. The reason is shown, and where the turn needs a confirmation, **Continue** or **Struggle** gives it.
- Use Struggle by touch. Before, this needed the buttons.
- After Mimic or Transform, name the moves on the lower screen that the buttons really use.

## 0.1.10

Android versionCode 10 · Stadion base unchanged at v0.1.1 + 114 commits (ad7dfaa).

- Recommend six Pokémon in the Gym Leader Castle too: for the gym you chose, and for the Elite Four together with the rival, in both rounds. A team you register there is rated against the eight gym leaders.
- Recommend six Pokémon against Mewtwo, where all six fight.
- Make the recommendation optional: turn on **Team recommendation** below **Team building**. It is off by default, also after an update from 0.1.9. Picking by touch works without it.
- Rate the suggestions by simulated battles against the trainers ahead, with their real moves and stats, instead of a comparison of types and stats. This covers every cup, ball and round, the castle and Mewtwo. Trainers you are likely to lose to are now marked as hard.
- Suggest the three of the team helper with the same simulation and mark who should start (★1). ▲ and ▼ still compare types.
- Add **Create Pokémon** below **Team recommendation**, off by default. It adds strong Pokémon that fit the cup to the list and the suggestion, with the highest regular stats and moves their species can learn at that level. The cup's species, level and level total rules apply. Mew and Mewtwo need the **Mew & Mewtwo** rental option and a cup that allows them. Game Boy saves are not changed.

## 0.1.9

Android versionCode 9 · Stadion base unchanged at v0.1.1 + 114 commits (ad7dfaa).

- Add optional team building on the lower screen. Turn on **Team building** under **Battle Panel Plus**. When you enter or register a team, you can pick and remove your six Pokémon by touch, from the rentals and from the party and boxes of a loaded Game Boy save. The buttons work as before. It defaults to off.
- Recommend six Pokémon for each cup and ball, for both rounds, within the cup's rules. Use your own Pokémon, rentals or both, ask for another suggestion, or take the whole team with one tap.

## 0.1.8

Android versionCode 8 · Stadion base unchanged at v0.1.1 + 114 commits (ad7dfaa).

- Add an optional team helper. Turn on **Team helper** under **Battle Panel Plus**. Before a battle against the CPU the lower screen shows both teams with their types, which opponents each of your Pokémon is strong or weak against, and a suggested three. Tap an opponent to see its weaknesses and your best move types against it. It defaults to off.
- Recommend staying in or switching to one of your reserves after a KO, with the reason. This needs the team helper plus **Switch after KO** and **Next opponent** under **Enhancements → Quality of Life**. It is only a hint, and you can still pick any answer.

## 0.1.7

Android versionCode 7 · Stadion base unchanged at v0.1.1 + 114 commits (ad7dfaa).

- Take ROMs from the Recompa app: automatically when Recompa opens Stadion DS and the place is still empty, or with the launcher's Recompa buttons when Recompa is installed. This covers the game ROM and the optional ROMs for restored content. The file picker works as before.
- Describe the optional ROMs for restored content in the Recompa manifest.
- Play the confirm sound when you keep your Pokémon after a KO.

## 0.1.6

Android versionCode 6 · Based on [Stadion v0.1.1 plus 114 commits](https://github.com/team-hippodrome/stadion/compare/v0.1.1...ad7dfaa).

- Update the Stadion base to ad7dfaa. It adds the upstream loader for Stadium4x packs, corrections for stale render textures and Portuguese text improvements.
- Keep one GPU texture for a scrolling texture instead of one per position and tile size. The copies kept adding up while a scene stood still, such as the switch question after a knockout, and each one was uploaded again.
- Add memory values to the diagnostics export.
- Move the HD texture switch and pack import from **Tools → Stadion DS** to the upstream setting under **Graphics → HD textures**. Existing packs and settings carry over, with one pack per ROM version. Texture capture stays under **Tools → Stadion DS**.
- Reuse decoded HD textures, assembled backgrounds and color variants in a shared 128 MiB cache. Diagnostics include cache hits, evictions and decompression times.
- Add an optional lower-screen Tools tab for live FPS and RAM, diagnostics export, audio controls and the OLED theme. Enable it in Battle Panel Plus. It defaults to off.
- Use existing HD portraits for pre-battle, results and Gym Leader Castle cards. Render battle thumbnails and team previews at display scale when an HD pack is loaded.
- Load complete Kids Club pause graphics from existing packs to avoid missing edge tiles. No pack rebuild is required.
- Show the Stadion DS icon and name in the Android launcher and add a direct settings button beside Enhancements. Files & help still offers the same settings.
- Record Android pause and resume events with before-and-after frame timing, reported display rate and measured VSync estimates.
- Include recent audio anomalies and sustained game timing problems in the Android diagnostics export. Sustained slowdowns include session duration, current and peak process memory, Android thermal status and HD texture counters. Logging is automatic, rate-limited and records no audio samples.
- Split the graphics task time in the diagnostics into rendering, frame limiter and the wait in `SDL_GL_SwapWindow`. Record the update time of the lower display separately.
- Fix the flickering team selection with the upstream Fast3D fix for skipped frames. Always draw the frames that repaint its panels, even while catching up. This replaces the forced full redraw with HD packs.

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

- The Japanese ROM now supplies 152 icons, 2,503 model images and 39 JPEGs directly. Some Japanese menus and the final model bank remain unsupported.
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
