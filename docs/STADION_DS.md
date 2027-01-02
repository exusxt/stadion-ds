# Stadion DS for Android

Stadion DS installs as `io.github.exusxt.stadionds` alongside Stadion. ROMs, settings and saves are separate. The Java namespace remains unchanged for SDL and JNI. Use the launcher to import copies of your own files.

From v0.1.6, tap **Stadion DS** with the green logo beside **Enhancements** on the launcher home screen. **Files & help → Stadion DS** opens the same settings. Back returns to the screen you came from.

## Touch controller and one screen (v0.2.1)

Two switches under **Tools → Stadion DS**, both off by default.

**Controls tab with an N64 controller** adds a tab to the lower screen with the stick, the directional pad, A, B, C, L, R, Z and START. Several fingers work at once. The tab is in front in the menus. When a battle or the team selection begins, that view comes to the front by itself and ignores taps for 0.4 seconds, and the controller returns afterwards. An open Pokédex, type chart or Tools tab stays open. The first tab has a line with B, A and START. START and the arrows beside it open a small controller over the panel for the pause menu, × closes it. The switch takes effect when a game starts. From the next start of the app, the controller also moves through the launcher.

**Panel beside the game (one screen)** puts the game, the panel and the controller on one screen, also when there is a second one, which is not used then. The launcher keeps the whole screen.

- The panel is on the right with START, R, C, A and B below it for the right thumb. The left thumb gets the stick, directional pad, L and Z, either beside the game or below it, whichever leaves the larger picture.
- The picture keeps the shape set under Graphics (4:3 or 16:9) and is never stretched or cut off, except for one of the game's 240 lines at the top and bottom, where it leaves scraps. Examples: 921 × 690 or 1089 × 612 on 1920 × 1080, 1081 × 810 or 1228 × 690 on a 2400 × 1080 phone with a camera hole.
- Camera cutouts and round corners (Android 12 and later) are kept free. The controller asks Android to leave out the back gesture there. The navigation bar is hidden, and if it stays for three seconds, everything moves out of its way.

The controller acts as controller 1, on top of a connected one. While it is there, Stadion's own on-screen controller stays hidden.

`PadKeys.java` holds the layouts and turns fingers into buttons, `SplitPlan.java` divides the screen, `TouchPad.java` draws, and `PanelLayout.java` places the views. The native side is `StadionDsPad()` in `panel.cpp`, read by `LatchPads()` and the launcher. It holds every button for at least 70 ms, so short taps are not lost. Tested by `tools/test_ds_touch.py`.

### Mini-games

While one of the nine Kids Club games runs, the first tab shows it instead of the overview, in every mode of the panel. Before the start it has the instructions, then the score of all four, the remaining time where the game has a clock, and in a tournament the wins as stars. With a touch controller only the needed buttons are there from the countdown to the end. The pause menu and the result bring the usual ones back.

The texts are the game's own (text file 0x1D), so they follow the ROM and the chosen text language. The Japanese ROM has no such file: it gets them from the `jp` column of `translation/en.csv`. Scores: hits (Magikarp), points (Ekans), money and the multiplier (Lickitung), percent of energy left (Clefairy, Drowzee, Metapod), percent of the way (Rattata, dynamo, Sandshrew).

The game saves no records for these games, so the fork does (`src/port/ds/mini_records.h`, test: `tools/test_ds_mini_records.cpp`): the best result of any human player, one value per game, also while the panel is hidden. They are CVars, `gDS.Record.Mini<number>` with the numbers of `DS_MINI_*`, in `stadion.cfg.json`:

| Games | Value | Better |
| --- | --- | --- |
| Magikarp (1), Lickitung (9), Ekans (13) | points or money at the end | higher |
| Rattata (3), dynamo (6), Sandshrew (16) | hundredths of a second from the start signal to the finish | lower |
| Clefairy (2) | longest sequence repeated without a mistake, 4 to 12 | higher |
| Drowzee (5), Metapod (15) | percent left when winning | higher |

Each game's draw function calls `StadionDsMiniFrame()` (`enhancements/mini_games.c`), `mini.cpp` hands the state over, `MiniGames.java` draws it. `MiniText.java` and `PadKeys.mini()` know which game needs what.

On a device, test every button, two fingers at once (stick and A), a battle with the pause menu, closing and reopening the lid, both picture shapes, and a phone turned to either side.

## Back to the launcher

The red door at the right end of the tabs leads back to the launcher, after a question. The game cannot start twice in one process, so the app restarts itself: `BattlePanel.toLauncher` ends the window loop in `main.cpp` like closing the window does, `StadionActivity.dsRestart` opens `RestartActivity` in a process of its own, and that one ends the old process and starts the app again. Saves are written when the game saves. Everything after that is lost.

Whatever the player sets, there has to be a way back. `ExitDoor` is a second door on the game's picture, above in the middle, with the same question:

| Case | Way back |
| --- | --- |
| Panel on the second screen, in every view, battle, mini-game and with the controller tab | the tabs, and the picture when touched |
| Panel beside the game (one screen), which also overrides a switched-off panel | the tabs |
| Panel off, one screen without the panel beside the game, second screen off or removed | the picture: 10 seconds at the start, 4 seconds after each touch; the Back key |
| Another app covers the second screen | the picture when touched |

### Auto-play

The switch below PLAY starts the game directly the next time, off by default. Apps are usually ended by swiping them away, so `launcher-session.txt` says `running` while the launcher is open and again once the game has got past its start, and the next start may then skip the launcher. `game` (it ended while starting), `crash` (written by the crash handler), `graphics` and `launcher` (the red door) bring the launcher back. So does a missing ROM or a problem the setup check reports.

On a handheld, test it from a menu and during a battle, with the controller tab, with one screen, with the panel off (touch the upper screen), with Auto-play, and check that the save is intact, that both screens come back and that the app is listed only once under recent apps.

## Optional lower-screen Tools tab (v0.1.6)

In the launcher, open **Stadion DS → Battle Panel Plus** and turn on **Tools tab on lower screen**. The second display must also be enabled. The switch is off by default, keeping the original three tabs at their full width.

After the ROM loads, tap **Tools** beside **Type chart**. The game and battle timers keep running while you use the tab.

- **FPS and RAM** refresh once per second while Tools is open. FPS counts original game frames drawn, excluding interpolation. RAM shows resident app memory in MiB. A dash means no recent sample is available.
- **Export diagnostics** takes a snapshot before opening Android’s file picker. Choose where to save the timestamped text report. The picker may temporarily pause the app and reconnect the lower screen. You can continue the same session.
- **Sound** lets you adjust master, music, effects, voices and Game Boy volume in five-point steps. Toggle sound or background mute and choose Short, Normal or Long delay. The buffer adapts to a new target during playback.
- **OLED** toggles the true-black theme. The launcher and panel share the same saved audio and theme settings.

To hide the tab again, switch it off under **Battle Panel Plus** before the next game.

## Tracking intermittent audio stutter (v0.1.6)

If the sound breaks up, note the local time, scene and **Sound delay** setting. Choose **Tools → Export diagnostics** on the lower display or use **Files & help → Export diagnostics** in the launcher. Save the text file and look for `[ds-audio]` near that time. The report stays local until you share it.

Android logs events only for Stadium playback, excluding GB Tower. An empty stream, excess backlog, a gap of at least 60 ms while playing, a rejected N64 audio buffer or an SDL initialization, device, queue, submission or resume failure can trigger an entry. Loading and app suspension can also cause gaps. No entry does not rule out a device-side glitch.

A `pacing` event means two consecutive one-second windows had fewer than 55 VI ticks per second or at least 10% skipped game frames (minimum two skips). Compare `vi_hz` with `game_fps`, which excludes interpolation. Graphics task times include waiting for presentation. They are not direct GPU timings. A static image alone does not trigger a report.

To compare performance across a lid close, leave the affected scene running for a few seconds, close and reopen the device, then keep playing for at least three seconds before exporting. Look for these events in order.

- `pause` records Android activity suspension and the last complete game timing window, if available.
- `resume` records the return to the foreground. Switching apps or opening a file picker can also produce these events.
- `after_resume` records the first full second of gameplay at normal speed after resuming, even if timing has recovered. Paused time is excluded.

`display_hz` is the Android display rate at the most recent activity transition. `vsync_hz` is the game's smoothed Choreographer estimate (0 if unavailable or stale). The estimate can take time to settle after a mode change. A `display refresh` line records each switch the running game has followed. `gap_avg_ms` and `gap_max_ms` describe intervals between completed original game frames. `jitter_ms` is the mean absolute change between consecutive intervals. These are renderer timings, not measurements of physical panel scanout.

`pacing`, `pause` and `after_resume` also split the time for the same one-second window. Values marked `avg` are per presented picture (`pictures`, including interpolated ones).

- `render_avg_ms` and `render_max_ms` measure the CPU time for drawing a picture, from the game's display list to the finished interface. The GPU works in parallel, so its load appears here only when the driver makes the game wait.
- `limiter_avg_ms` is the deliberate sleep of the renderer's frame limiter before presentation.
- `swap_avg_ms` and `swap_max_ms` measure only the call to `SDL_GL_SwapWindow`. It can include waiting for the GPU, the display or a free picture buffer.
- `panel_frames`, `panel_total_ms` and `panel_max_ms` cover the lower display: pictures drawn, total update time in the window and the longest single step. This work runs on other threads, so it is not part of `gfx_avg_ms`. All three are 0 while the lower display is off.

Only slowdown events (`pacing`) include session context. Compare successive entries from the same run to see whether memory usage grows during long sessions.

- `session_s` counts seconds since native startup, including idle time and device sleep.
- `rss_kib` and `peak_rss_kib` are current and peak resident process memory in KiB. They include shared pages and do not measure total GPU memory. A rising peak alone does not establish a leak.
- `thermal` is Android’s thermal status, not a temperature reading. Unavailable data appears as `unknown` or -1.
- `hd_entries` counts textures in the loaded pack (0 disabled, -1 unavailable). `hd_uploads` counts successful replacements, including repeats. Neither measures cache size.

When using HD textures, export from the lower screen during play for a current `[ds-hd]` snapshot. Slowdown events also preserve the counters in the log for later export. Totals reset on pack load. No log line is written per texture.

- `hd_hits`, `hd_misses` and `hit_pct` describe lookups for known replacement candidates, including base textures and component tiles. Reusing an image skips reading and decompressing it. GPU uploads can still occur.
- `cache_kib`, `cache_items` and `hd_evict` show resident decoded pixels, current entry count and cumulative evictions.
- `zlib_calls`, `zlib_total_ms`, `zlib_avg_ms`, `zlib_max_ms` and `zlib_errors` measure decompression only. To compare scenes, subtract totals from two snapshots in the same session.

The report also has a `[ds-mem]` line with the values at export time. Slowdown events include the same fields.

- `mem_rss_kib` is the resident memory. `mem_anon_kib`, `mem_file_kib` and `mem_shared_kib` split it into the app's own data, mapped files and shared pages, which can include graphics memory.
- `gpu_items` and `gpu_kib` cover the textures the renderer keeps for reuse (at most 1,024). The size is calculated from their dimensions.
- `lists_kib` is the converted model data. It grows to about 32 MiB, is released and starts over.

To check for a leak, export twice in the same scene a few minutes apart and compare the lines.

Repeated faults and slowdowns log at most once per type every five seconds. Lifecycle transitions and their comparison samples are exempt. Fault counts include suppressed occurrences within the process. The log shows local time, VI frame, sample rate, submission gap, queued and target milliseconds and playback ratio. A queue value of -1 means unavailable. No audio samples are recorded. The app keeps two files of up to 32 KiB each in its files directory (`audio-events.log` and `audio-events.log.1`). The export includes up to 16 KiB from each.

## Comfort and Pokédex additions (v0.1.5)

Open **Tools → Stadion DS → Comfort** in the Android launcher.

- **Updates** checks the latest stable release on GitHub. Automatic checks are off by default. When enabled, the launcher checks at most once a day. Confirm to open a newer release in your browser. Installation is manual.
- **Backup** exports the selected Stadium save as a 128 KiB `.fla` file. Android pre-fills the editable filename `Stadion-DS_YYYY-MM-DD_HH-mm-ss.fla` using local time. Choose a location outside the app in the Android file picker. To restore, select the matching ROM, pick the backup and confirm. The launcher activates a separate imported copy and keeps the previous save. Game Boy saves are separate.
- **Settings and all saves** (since v0.2.1) puts everything into one `.json` file, for example to move to a new install: all settings, the western and the Japanese Stadium save in use with the files the enhancements keep beside them, the Game Boy saves of the four Transfer Paks, added controller mappings and the Pokédex favorites. ROMs, HD packs, replays and earlier save copies are not included. Restoring works before a ROM is loaded. It replaces the settings, puts the saves in a new `saves/restored-N` folder and closes the app. Earlier saves stay, and the earlier settings are kept in `stadion.cfg.json.backups`. Afterwards load the ROMs and HD packs again. ROMs and packs this install already has stay selected, and a Game Boy save is only joined to its own cartridge: otherwise its player card is off and shows the save's name until you load that ROM. The renderer and window settings of the current install are kept. Code: `src/port/ds/backup.cpp`, test: `tools/test_ds_backup.py`. Settings in `gDS.*` are included without further work. A new file outside the config is not.
- **OLED theme** uses a true-black background and outlined cards on the lower screen. Selected controls stay green. The home screen, Pokédex, type chart and battle controls remain visible and interactive without an idle timeout. The theme is off by default and leaves the upper screen unchanged.

In the Pokédex, tap the star on an entry to save a favorite. Use the star filter in the list to search favorites across ROM languages. Tap **Compare** on an entry and select another species to see both sets of base stats. Green highlights the higher value.

Tap the music note for the selected Pokémon's cry from your ROM. **Auto** plays cries when you open entries and is off by default. Check the voice and master volume settings if you hear no sound.

## Setup assistant

**Tools → Stadion DS → Assistant** asks three questions (device, difficulty, help) and lists the settings it recommends, each with its present and its new value. Untick what should stay. Nothing is stored before **Apply**, and what already fits is not listed. The extra cups (`gDS.UltraCup`, `gDS.JuniorCup`) are recommended with every answer.

On a new install it opens by itself once, before a ROM is loaded (`gDS.SetupPending`, set in `Engine.cpp` with a new configuration). Skip, Apply and B on the first question end that. Opening Language or Tools in between does not: it comes back at the first question. An update never opens it, and restoring a backup clears the mark.

- Device: the second display is found like the one for the battle panel (`StadionActivity.dsSecondScreen`), otherwise a connected controller decides between touch controls and the plain picture. With two screens and no controller it also recommends the **Controls** tab. The 4:3 or 16:9 setting is never changed.
- Difficulty: **Switch after KO**, **Next opponent**, Mew and Mewtwo as rentals, **Harder vs Mewtwo**, the castle's continues and Stat Exp. The opponents' minimum is raised to Hard or Kaizo. "As hard as possible" also limits the rentals' maximum to Kaizo (0) and leaves **Create Pokémon** off.
- Help: the Battle Panel Plus options, the summary bars and the trainer memory. Without a battle panel (one screen with a controller) only the last two are offered.

To recommend a new setting, add it to `Recommend()` in `src/port/ds/assistant.h` and name its line in `AssistantLabel()` in `launcher.cpp`. Test: `tools/test_ds_assistant.cpp`. On the device, check the first start of a new install, a restored backup, B on every page and the list with touch and buttons.

## Second-screen Pokédex (v0.1.4)

Enable the second display under **Tools → Stadion DS** and launch a supported ROM. Once the game has loaded its names, the lower display has three tabs by default. **Home** becomes **Battle** during team selection and battles. Tap it to return to the original controls. Opening a reference tab does not pause the game or its timers.

- **Pokédex** lists all 151 species with their game icons. Tap the search field, enter part of a name or number on the lower display, then tap **Results**. Use **×** to clear the filter. Try 025, 25 or a localized name. The keyboard includes additional pages for Japanese characters.
- Tap an entry to see its types, base HP, Attack, Defense, Speed and Special, plus incoming damage multipliers for all 15 types. Arrows browse in Pokédex order.
- In a supported battle, tap **Follow VS** to track the active opponent by species even if it has a nickname. Turn it off or browse manually to stop following. The Pokédex shows species data only.
- **Type chart** lets you select a type and switch between attacking and defending. The chart and entries use the original Stadium Gen I data. Optional rule changes and temporary battle effects can produce different live matchups in Battle Panel Plus.

For a device check, try a search outside battle, inspect Electric against Water/Flying (4×) and Ground (0×), then follow a CPU switch. Return to Battle and verify touch targets, switch confirmation and hold-for-details.

## Battle Panel Plus (v0.1.3)

Enable the second display under **Tools → Stadion DS**. Open **Battle Panel Plus** there and choose any combination of the following options before starting a game. All of them default to off.

- **Hold for move details** — hold a move until the description appears. Release to dismiss. A short tap still attacks. You can inspect a move at zero PP.
- **Type effectiveness** — during command selection, regular damaging moves show 0× (immune), ¼×, ½×, 1×, 2× or 4× using the current battle rules. This is a type matchup only. Status moves and special damage formulas have no badge.
- **Opponent info** — the header shows the active opponent’s name, types, HP bar and status. No opposing bench, moves or numeric HP are shown.
- **Animate HP bars** — smooth transitions follow the HP values already published by the HUD. A new opponent starts at its own HP.
- **Stat changes** — during command selection, nonzero stages appear under 1P and VS in attack, defense, speed, special, accuracy and evasion order.
- **Battle advice** (v0.2.0) — see below.
- **Team helper** (v0.1.8) — see below.
- **Team building** (v0.1.9) — see below.

On a handheld, test a long press followed by a short tap, switching with two taps, a stat change, a KO and a new opponent. Check the original layout again with all options disabled.

### Battle advice (v0.2.0)

With **Battle advice** on, a gold frame and ★ mark the best choice while you give your order in a battle against the CPU: a move, or the Pokémon to switch to. If a switch is better, the best move still has a pale ☆. After one of yours fainted, ★ shows who should follow. If both fainted at once, nobody knows yet whom the opponent sends in, so any it may still have counts. It is only a hint. The question after a KO of the opponent stays with the team helper.

- Every usable move and every possible switch is played to the end up to 2000 times from the battle as it stands. The one that wins most is the advice. Only when two are close, what is left of both teams decides, and how long it takes. Of attacks that are as good as equal, the one that looks strongest by itself is taken.
- A move that does no damage has to be clearly better than the best attack. Moves that can do nothing now, such as a status move on an opponent that has a status already, and healing above five sixths of the HP are left out while there is another choice.
- HP, status, PP, stat changes, confusion, Leech Seed, Substitute, Reflect, Light Screen, Disable, charging, recharging and trapping count, and so do the active type rules. A switch gives the opponent a free turn, which counts too, and it has to be clearly better, so the advice does not go back and forth.
- As for the team helper's three, the opponent's moves and stats go into the calculation but are never shown. Which Pokémon it has brought, what it chooses this turn and how long sleep, confusion or Disable last are not used.
- The simulation is simplified. The opponent does not switch, and Counter, Bide, Metronome, Mirror Move, Mimic, Transform, Haze, Mist, Focus Energy and Disable as your own move count as doing nothing, so they are never recommended.
- There is no advice while your Pokémon is locked into an attack, in battles between two players and in tag battles.

Measured with the real trainers of all cups and the castle and random rental teams, three against three, in the same simplified model, so as a comparison and not as a promise for the game: always the strongest move won 48 % of 1476 battles, the move that looks best in itself 53 %, the advice 64 %. It switched in about one of 23 turns.

`BattleAdvice.java` compares the options and knows nothing about the game's rules. Those are in `Duel.java`. `BattleHints.java` reads what `BattleAdvice()` in `battle_enhancements.c` publishes. Tested by `tools/test_ds_battle_advice.py`.

**Blocked moves** are always shown, without a switch. A move under Disable is struck through and marked as blocked. When no move can be chosen, all are gray and the reason stands below: asleep, frozen, held by a trapping move, holding the opponent, Bide, no moves left, recharging, a rampage such as Thrash, Rage, or the second turn of a move such as Fly. Gray moves cannot be tapped, but still show their details on a long press. In the first six cases the turn needs a confirmation, which **Continue** (or **Struggle**) gives. Except without moves left, the game still waits for a move there; Continue picks the usable one with the most PP. In the others the game goes on by itself and a switch is not possible either. How long it lasts is not shown, as the game does not say.

On a handheld, test the advice with a clear best move, a bad matchup and a fainted Pokémon. Then let the opponent use Disable, a sleep move and Wrap, use up all PP, and use Hyper Beam, Thrash, Fly and Rage. The turn must always go on by touch.

### Team helper (v0.1.8)

When you pick your Pokémon for a battle against the CPU, the opponent's team appears above your own cards. Your cards keep their touch action and L still takes the picks back.

- ▲ lists the opponents a Pokémon is strong against, ▼ those it is weak against. The value compares the best type multiplier among your damaging moves with the best multiplier of the opponent's own types against you. At least twice as good is strong, at most half as good is weak.
- ★ marks the three to bring, within the cup's level limit. Since v0.1.10 they are the ones that win the most simulated battles (see [How a team is rated](#how-a-team-is-rated)), so they need not be the ones with the most ▲. The stars appear a moment after the cards. Without a choice of three there are none.
- **★1** (since v0.1.10) marks who of the three should start in these battles. The opponent's first Pokémon is not known, so it is a random one of its three. The Pokémon you pick first starts the battle. The order of the other two does not matter, as you choose freely after a KO.
- Tap an opponent to see its weaknesses and, on each of your cards, the move with the best type multiplier. Tap it again to go back.

▲, ▼ and the weaknesses use the original Gen I chart: optional type rules are only loaded when the battle starts. Stats, move power, accuracy and same-type bonus do not count. Status moves, special damage formulas and Dream Eater are left out. The opponent's moves and stats go into the simulation but are never shown, and neither are its three picks. With two human players the panel shows no teams, as before.

**After a KO:** with **Switch after KO** and its **Next opponent** option on, the switch question also recommends staying in or switching to one of your reserves. The recommended card gets a gold frame and the recommended answer is green. This is only a hint: nothing is preselected or blocked, and you can pick any answer and any healthy reserve as before.

- Each Pokémon is strong, even or weak against the announced one, by the same comparison as above. Here the active type rules count, and moves without PP do not. A Pokémon that is asleep, frozen or at a quarter of its HP or less ranks below weak.
- A switch is recommended only to a reserve that is at least even and a class better than the active Pokémon. Raised stats lift the active one by a class, because switching loses them. Fainted Pokémon are never suggested.
- Only the announced species' types are used. Without the announcement there is no recommendation.

The type comparison is in `TeamHelper.java` (tested by `tools/test_ds_team_helper.py`), the drawing in `TeamPanel.java`.

### Team building (v0.1.9)

On the screen where you pick your six, for a battle or to register a team, the lower screen shows the party, the rentals and, with a Game Boy save loaded, your own party and boxes. Tap a Pokémon to pick it and a slot to empty it. Only Pokémon the cup allows are listed. Since v0.2.0, with **Level adjustment** on (**Enhancements → Gameplay**, on by default), your own Pokémon appear at the level they would enter the cup with, and the suggestion is calculated with that level. Those that cannot be levelled down are left out; the upper screen shows them greyed out with the reason. The upper screen follows, and the buttons keep working. Its questions, such as the final confirmation, can be answered with A and B on the lower screen. This is for player 1 only.

**Suggestion** has its own switch since v0.1.10: **Team recommendation** below **Team building**. It is off by default and only works while **Team building** is on. Without it the lower screen just picks, without stars or ratings. It recommends six for the Poké, Petit, Pika and Prime Cup by ball, for the Gym Leader Castle and for Vs. Mewtwo (both since v0.1.10), in both rounds. Free Battle has no suggestion.

In the castle you pick a new team for every gym, so the suggestion is for the gym you chose on the map. The Elite Four and the rival (**R**) are fought with the same six, so they are rated together. The rival's team depends on the Game Boy save you picked, as in the game. With **Continues in the Gym Leader Castle** set to **Cup** it covers both gyms of the pair. The team list for registering opens before the map, so a registered team is rated against the eight gym leaders. From level 51 the castle's opponents rise to your highest level, and the rating accounts for that. Against Mewtwo all six fight, so they are rated by what they achieve one after the other. The **Harder Vs Mewtwo Fight** option counts: its extra moves, that it cannot be frozen, and its second action in round 2.

- **5 / 8** means the Pokémon is one of the best three against five of the eight trainers.
- A trainer number is green (strong) if your best three win at least 65 % of the simulated battles, gold (close) from 35 %, and orange (hard) below.
- The opponents' teams, moves and stats are used for the calculation but never shown.
- **Another one** leaves out the three most used Pokémon of the current suggestion.

#### How a team is rated

`Duel.java` simulates battles with the real level, stats, types and moves of both sides. It knows the usual rules: accuracy, critical hits, same-type bonus, status conditions, stat changes, healing, recoil, charging, recharging, trapping and fixed damage. Both sides choose sensible moves. The rules for sleep and for Hyper Beam after a knockout follow your battle rules, the others are the default ones. PP, Substitute, Transform, copied moves and the CPU's exact decisions are left out, so the result is an estimate, not a promise.

Every Pokémon of yours fights every opponent on its own. `TeamBuilder.java` looks for the six whose best three do well against each trainer, within the cup's level total. The hard trainers count most, because all have to be beaten in a row. The trainer numbers then come from full battles of three against three. The calculation runs in the background and usually takes a few seconds at most.

#### Create Pokémon (v0.1.10)

**Create Pokémon** below **Team recommendation** adds a **Created** list and filter. It is off by default and needs the other two switches. There is one entry per species that the cup allows, or two when a level total applies: at the lowest and at the highest level.

- Moves: the four that win the most simulated battles against the trainers ahead, out of those the species and the ones it evolves from learn by level-up up to that level (Red, Blue and Yellow) or from a TM or HM. The lists come from your ROM.
- Stats: every DV and all stat experience at the maximum, three PP Ups.
- Rules: the cup's species, level range and level total apply, and so does the level at which a species evolves or can first be caught. In the castle they are at level 50, since the opponents rise from 51 on. Mew and Mewtwo also need **Mew & Mewtwo** on. **Enter any Pokémon** does not loosen these rules.
- The game treats them like rentals. They exist in the picked team, a registered team and a saved challenge, never on a Game Boy save.

The game side is in `LoadCreated` (`team_pick.c`), the choice of moves in `TeamCreator.java`.

#### Files and tests

The game side is in `src/port/enhancements/team_pick.c`, the hand-over in `src/port/ds/pick.cpp`, the rating in `TeamBuilder.java` and `Duel.java` (tested by `tools/test_ds_team_builder.py`) and the drawing in `TeamPick.java`.

On a handheld, test picking, removing and taking a suggestion, both with rentals and with a Game Boy save, registering a team, Start with fewer than six, a level total that is too high, a Pokémon that **Level adjustment** changes (the level on both screens and in battle) and one it cannot, and the same with **Better rental navigation** off. With **Create Pokémon** on, check that the moves and level on the lower screen match the card and the battle, also after registering the team and after resuming a saved challenge.

### Custom cups (Extra cups)

Two cups of this fork's own, each with a switch on the launcher page **Extra cups**, both off by default and off with the Japanese version:

- **Ultra Cup** (`gDS.UltraCup`): all at level 75, 149 rentals, four balls, last opponent Exus. While it is on, Exus also takes the place of the last trainer of the Prime Cup's Master Ball, in both rounds, with a level 100 team.
- **Junior Cup** (`gDS.JuniorCup`): species up to their first evolution (129), rentals at level 40, opponents at 35, 37, 38 and 40, four balls, last opponent Finn. No Mew or Mewtwo.

How it works: both run as the Prime Cup (mode and rule category 6) with a variant, `StadionDsCup()`. Cup selection sets it, `Session_SetMode` and leaving the Stadium clear it. So every `mode == 6` applies to them too; where they must differ, the code asks `StadionDsCup()` (marked `PORT:`). Elsewhere than in the western Android build the functions are empty macros in `StadionPort.h`.

| What | Where |
| --- | --- |
| Trainers, teams, rentals, strengths: **edit teams here** | `src/port/enhancements/custom_cups_data.inc` |
| Cup names, trainer names and lines, rules, in eight languages: **edit texts here** | `translation/ds_cups.csv` |
| Trainer files and rentals in the ROM's own form, banner title | `src/port/enhancements/custom_cups.c` |
| Switches, texts, progress | `src/port/ds/cups.cpp` |
| Cup selection (six places without the Nintendo Cups, nine with them) | `stadium_select.c` |
| Progress, lines before the battle and after the last one | `battle_prep_394120.c` |

The trainers come from the hook in `BinArchive_GetFile`, so the recommendation, the team helper and the trainer memory read the same data as the battle. Pictures and class names are taken from trainers in the player's ROM. Progress is in `<save>.cups`, apart from the Prime Cup's. Each custom cup also has its own ten registered teams, in `<save>.cupteams` (bank `DS_TEAM_BANK` in `save_data.c`). Both files are part of the backup, and erasing the save in the game's options erases them. An interrupted cup is remembered in the game's own continue record (`SESSION_CONTINUE_DS`). Custom cups do not write to the Hall of Fame, the GB Tower unlock or the Prime Cup's medals.

On the device, check: names and medals in cup selection with and without the Nintendo Cups, the banner before a battle, the speech box, interrupting and continuing, registering a team in each custom cup (it must not show up in the Prime Cup, and the other way round) and picking it again after a restart, Exus in the Prime Cup, and the normal cups with both switches off.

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

Open **Tools → Stadion DS**. The second display is on by default and texture recording is off. HD textures are under **Graphics → HD textures**, off until you add a pack; **Smooth textures** below it is on for missing effects. Settings apply at game start.

- Test a single player battle against the CPU with summary bars both on and off. Check the six picks, L undo, four moves, PP, switches, status and HP timing against the top HUD. Try closing and reopening the lid. The first available Android presentation display shows the panel for player one. Outside supported battle screens the panel shows a clock, elapsed session time and ROM, HD and capture status. The pack size counts indexed keys. Replacements count successful GPU upload substitutions, including repeats. New files counts successful capture writes in this run.
- Follow the [Stadium4x guide](../tools/stadium4x/README.md) to build a pack for the exact ROM. Test with and without a pack, including a different region. Import copies the file into private app storage. Old HTC packs are incompatible.
- Optional capture records original Fast3D uploads before replacement. New files are limited to 512 MiB and 30,000 distinct keys per run. Recording uses synchronous storage and can cause stutter. A German capture can be copied with

```sh
adb pull /sdcard/Android/data/io.github.exusxt.stadionds/files/Stadium4x-Capture/6
```

The ROM exporter uses Stadion segment tables and archive indices plus Stadium4x geometry, with explicit German offsets and localized menu ordering. The upstream decomp media exporter needs a matching decomp build and has gaps for dynamic menus and scene models. `effects.py` walks the resource tables of the battle effect archive, with the formats the battle engine uses for each asset, and the display lists in it. A decoded image does not guarantee a Fast3D match. Capture adds exact rendered crops, palette variants and dynamic textures for visited scenes. V3 indexes menu and portrait strips against full images. extra.json describes decompressed bank sizes, offsets, formats, dimensions, expected Fast3D keys and localized slots, plus per-version fragment bases. Only fixed localized slots in unique international banks bypass the key check. Font banks follow Font_LoadSet and Font_LoadAuxTexture (144 cells with widths internationally, 256 without widths in Japan). V4 also reads the Japanese icon and model directories and PRESJPEG streams. The final model bank and some Japanese menus remain unsupported. No completeness guarantee is possible from a single playthrough.

## Android versioning

Edit `android/gradle.properties`. For each DS release, set `stadionDsVersion` to the GitHub release version without the leading v and increase `stadionDsVersionCode`. When integrating upstream, record the upstream release and the short upstream commit in `stadionBaseVersion` and `stadionBaseCommit`. The current base is [v0.2.0](https://github.com/team-hippodrome/stadion/releases/tag/v0.2.0) (4fc88f8).

Android shows `<DS version>+stadion.<base version>.g<commit>`. The local signing script derives the filename from the signed manifest. GitHub tags use only the DS version. Existing release assets keep their original names.

## Integration and upstream updates

The Android-only CMake adapter generates a build-tree copy of Fast3D's interpreter at configure time. Review its patches after a libultraship change. HD packs use the upstream loader (`src/port/texture_pack.cpp`) through `gfx_set_texture_replacer`. Stadion DS adds the shared cache, a pack for each ROM version, texture capture and counters. The settings keep their earlier names on Android (`gDS.HD`, `gDS.Pack<version>`). The loader hashes width and height in little endian and decoded RGBA8 with transparent RGB zeroed. The high word is CRC32 of dimensions followed by pixels, the low word Adler32 of pixels. SDS4 v1 stores a magic, version, ROM enum and count followed by 24-byte entries (64-bit key and 32-bit original width, height, absolute offset and length) and independent zlib-compressed 4× RGBA8 images. The updated builder also indexes JPEG tiles by compressed stream and row-major MCU number. The Android decoder associates each decoded 16×16 tile with this alternate key. Direct RGBA matches take priority, including user captures. A failed lookup falls back to original pixels, except for battle effects (`src/port/ds/effect_keys.inc`, printed by `tools/stadium4x/effects.py <rom>`): with a pack active they are enlarged once by a Mitchell filter (`smooth_texture.h`) and kept in the shared cache. Reflections (drawn with `G_TEXTURE_GEN`, as on Voltorb and Magnemite) always take that route, even if the pack has them, because detail invented by the upscaler shows up as creases on the model. Surf's two water pictures are special (`water_texture.h`): 32×32 texels repeat only about five times across the wave, so 4× stays blurred. They are redrawn at 16× (512×512) from the original plus repeating noise, also instead of a pack's picture. The noise is made once in the background at game start. That is level 1 of `gDS.Smooth` (**Graphics → Smooth textures**), the default. Level 0 smooths nothing, and reflections show the original. Level 2 also enlarges every other texture without an HD picture, with or without a pack, except those the game draws with point filtering, those with a side under 8 texels and those that keep changing at the same address, such as the Game Boy screen (`changing_texture.h`). To update an international project run builder option 4 and the listed update workflows (06–09) before rebuilding with option 3. Preserve enum ordering or bump the format version.

Android adds the existing website icon (`docs/assets/icon.png`) to the resource archive as `stadion_ds.png` using the packer’s `--add` option. Keep this entry and the `LauncherBrand` calls when merging launcher changes. The upstream icon stays in place for other platforms.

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

Upstream workflows are retained. checks.yml runs source checks. android.yml is reusable and derives its version code from commit time. launcher.yml includes Android debug builds. build.yml, release.yml and nightly.yml cover multiple platforms. update-libultraship.yml can propose dependency upgrades. Do not publish this fork with them. The upstream signing scripts expect the original certificate. Use stadion-ds-release.yml instead.

## GitHub release build

`stadion-ds-release.yml` runs by hand only. Use it after the local build has passed on the Thor.

1. Set the version and version code in `android/gradle.properties`, add the `## <version>` section to CHANGELOG.md and push both to main.
2. Open **Actions → Stadion DS Release → Run workflow** on main and tick the box that confirms the local test.
3. The workflow runs `build.sh` for the signed APK, packages both Stadium4x builders and creates a **draft** release with these files and recompa.json. The version code comes from `android/gradle.properties`, as in a local build.
4. Install the APK from the draft over the existing app and check it on the Thor. It comes from the same source as the local build but is not byte-identical.
5. Edit the text if needed and publish the draft. GitHub creates the tag at that point.

It needs two repository secrets: `STADION_DS_KEYSTORE_BASE64` (`base64 -w0 signierung/release.p12`) and `STADION_DS_KEYSTORE_PASSWORD` (the content of `signierung/password`). The build stops if the certificate differs from the one of the published APKs. The names differ from the upstream ones on purpose, so that the upstream workflows cannot sign with this key.

The two model files come from the v0.1.6 Linux builder and are checked by hash. Keep that release asset. Change `BUILDER_VERSION` in the workflow when the builder version changes.

## Recompa releases

Keep the root [recompa.json](../recompa.json) in sync with the playable dumps in
[src/port/rom_check.h](../src/port/rom_check.h). Each accepted entry is an alternative
for one required ROM. The two optional assets are the extra ROMs for **Enhancements → Restored
content**; their hashes come from the same table. Check the manifest before publishing from the repository root.

```sh
pipx run check-jsonschema --schemafile https://recompa.app/schema/recompa.json recompa.json
```

Release builds include the file as `assets/recompa.json`. Sign with the same Stadion DS
release key and publish a regular GitHub release with the APK. For easier metadata
updates, also attach the root file alongside the APK in the release command or run
`gh release upload "$TAG" recompa.json` with the published tag. Keep the GitHub topic
`recompa` on the fork. The Android file picker handles the prepared .z64 file.

### ROM handover

The app uses [recompa-sdk](https://github.com/kalasyan/recompa-sdk) 0.1.0 (Apache-2.0, from JitPack). When Recompa opens
Stadion DS with prepared ROMs, the launcher imports the game ROM if no valid one is set yet, and the extra ROMs for
restored content where the loaded ROM has a use for them and that place is empty. A ROM you chose is never replaced. With
Recompa installed, the launcher also shows **Pick with Recompa** on the home page and **Recompa** beside each empty extra
ROM. All ways use the asset ids from recompa.json and the same copy and SHA-1 check as the file picker. Without Recompa
the launcher is unchanged.

Recompa only sends files to apps in its catalog that are signed with the key it knows. Before that, test opening from
Recompa with the stand-in app **Recompa-Test**. It is never part of a normal build. Build its APK and install it from the
device's file manager:

```sh
android/gradlew -p android -PrecompaTest :recompa-test:assembleDebug
# android/recompa-test/build/outputs/apk/debug/recompa-test-debug.apk
```

Saves are not touched by these steps. To start without a valid ROM, choose any other file, such as a picture, with
**Change ROM**.

1. Without a valid ROM, send a game ROM. Stadion DS opens with it loaded.
2. Send a different game ROM. The first one stays.
3. Send the optional ROMs with the game ROM. Those the loaded ROM can use appear under **Enhancements → Restored content**.
4. Send other optional ROMs. The ones already set stay.
5. Without a valid ROM, send a file that isn't a supported ROM. Nothing is taken and **Load ROM** still works.

The handover needs the asset ids above in the catalog. Since 2026-12-31 Stadion DS is listed as a version of
[pokemon-stadium-recomp](https://recompa.app/port/pokemon-stadium-recomp/), without assets of its own. Recompa therefore uses
that port's single manual asset `game`, sends nothing when it opens the app and answers `unknown_asset` to the buttons.
The launcher then asks you to load the ROM yourself. Once the entry has the assets from recompa.json, update the
notes about this in the README and on the website.

## HD regression checks

Use a pack built from the same ROM, with recording off. Check the mode selection background with normal, Doduo and Dodrio Tower progress and during the night transition. The renderer matches the linear 320×240 upload against decoded JPEG tiles. It reuses the full 4× image or assembles all 300 HD tiles. Incomplete sets fall back to the original.

Compare two differently colored Pokémon of the same species in team selection and battle. The game reports keys before and after modifying model textures, palettes and icons. The renderer applies the game's RGBA8 adjustment to the HD base and retains alpha. Exact replacements have priority. Regular textures, assembled backgrounds and tinted images share a 128 MiB least-recently-used cache of decoded RGBA pixels. It fills on demand, holds at most 32,768 entries and resets when a pack starts. The index, temporary buffers and GPU allocations are separate. Existing packs work unchanged. Check again with HD disabled and after switching ROMs.
