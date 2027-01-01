#pragma once
#ifdef __ANDROID__
#ifdef __cplusplus
extern "C" {
#endif
enum { DS_DETAILS = 1, DS_MATCHUP = 2, DS_FOE = 4, DS_ANIMATE = 8, DS_STAGES = 16, DS_TEAM = 32, DS_PICK = 64, DS_SUGGEST = 128, DS_CREATE = 256, DS_ADVICE = 512 };
// What keeps the own active Pokémon from choosing freely. Up to DS_LOCK_BIDE_ON the turn goes on without the menu.
enum { DS_LOCK_NONE, DS_LOCK_RECHARGE, DS_LOCK_RAMPAGE, DS_LOCK_CHARGE, DS_LOCK_RAGE, DS_LOCK_BIDE_ON, DS_LOCK_BIDE, DS_LOCK_HOLDING,
       DS_LOCK_ASLEEP, DS_LOCK_FROZEN, DS_LOCK_NO_MOVES, DS_LOCK_HELD };
// A Pokémon as it stands in the battle, for the advice (BattleAdvice.java)
enum { DS_IS_CONFUSED = 1, DS_IS_SEEDED = 2, DS_IS_REFLECT = 4, DS_IS_SCREEN = 8, DS_IS_RECHARGING = 16, DS_WAS_OUT = 32 };
enum { DS_FIGHTER_MOVES = 9 };
typedef struct {
    unsigned char species, level, types[2], status, poison; // types as in DsCatalog, status a hu_status
    unsigned char disabled, substitute, charging, flags;    // disabled: the slot + 1; charging: the move
    unsigned char pp[4], moves[DS_FIGHTER_MOVES][5];        // number, type, power, accuracy, effect
    signed char stages[6];
    unsigned short hp, stats[5];
} DsFighter;

// One immutable, localized catalog per game process. Indexed by National Dex number.
typedef struct {
    char names[152][64], types[15][32];
    unsigned icons[152], audioBase;
    unsigned char stats[152][5], typing[152][2], chart[15][15];
} DsCatalog;
void StadionDsPublishCatalog(const DsCatalog* catalog);
#ifdef VERSION_JP
#define StadionDsLoadCatalog StadionDsLoadCatalogJp
#define StadionDsPickReset StadionDsPickResetJp
#define StadionDsPickFrame StadionDsPickFrameJp
#define StadionDsPickRemove StadionDsPickRemoveJp
#define StadionDsPickEnter StadionDsPickEnterJp
#define StadionDsPickCanEnter StadionDsPickCanEnterJp
#define StadionDsPickDonor StadionDsPickDonorJp
#define StadionDsBattleRules StadionDsBattleRulesJp
#define StadionDsHarderMewtwo StadionDsHarderMewtwoJp
#define StadionDsMiniFrame StadionDsMiniFrameJp
#endif
void StadionDsLoadCatalog(void);
int StadionDsOptions(void);
void StadionDsInitPanel(void);
void StadionDsSetOled(int on);
int StadionDsOled(void);
int StadionDsDecodeCry(const unsigned char* data, int length, short* samples, int capacity);
const void* StadionDsMixCry(const void* data, unsigned bytes, int frequency, int gain);
int StadionDsPanelEnabled(void);
int StadionDsVisible(void);
// ---- the controller on the panel (TouchPad.java) ----
void StadionDsStart(void); // the game starts: the settings of this run
void StadionDsBooted(void); // the game has got past its start, also without the panel: from here on there is a way
int StadionDsRunning(void); // back to the launcher
int StadionDsLeaving(void); // the panel asked for the launcher: the game ends, the app starts again
void StadionDsRestart(void);
int StadionDsTouch(void);  // it is there, so the overlay of touch_controls.cpp is not needed
unsigned StadionDsPad(int* x, int* y); // the CONT_* bits it holds and its stick
int StadionDsAction(int menu, int member, int koChoice);
unsigned StadionDsSelection(void);

// ---- picking or registering the six (pick.cpp, enhancements/team_pick.c, TeamPick.java) ----
enum { DS_PICK_CREATED = 302, DS_PICK_MONS = 448 + DS_PICK_CREATED, DS_PICK_MOVES = 166, DS_PICK_TRAINERS = 8, DS_PICK_LEADERS = 10, DS_PICK_FOE_MOVES = 9 };
typedef struct {
    char name[64];                          // a nickname, empty for the species' name
    unsigned char species, level, source;   // source: 0 party, 1.. the boxes, `rentals` of the pool
    unsigned char moves[4];
    unsigned short stats[5];                // HP, attack, defense, speed, special
} DsPickMon;
typedef struct { // only for the rating: the player never sees its moves and stats
    unsigned char species, level, moves[DS_PICK_FOE_MOVES];
    unsigned short stats[5];
} DsPickFoe;
typedef struct {
    int count, rentals;                     // rentals: the source number of the rental Pokémon
    DsPickMon mons[DS_PICK_MONS];
    int rule, ball, round2;                 // SessionContext's cup and division (the castle's room, or DS_PICK_LEADERS)
    int minLevel, maxLevel, levelCap;       // cap: the total of the three in battle, 0 none
    int unique;                             // 1 one of each species, 0 not the same Pokémon twice, -1 anything
    int registering;
    int created;                            // the first created Pokémon; they are the last ones
    unsigned char learn[DS_PICK_CREATED][21]; // which moves each of them can know, a bit each
    int suggest;                            // the recommendation is wanted
    int trainers;                           // 0: no cup, no recommendation
    DsPickFoe foes[DS_PICK_TRAINERS][6];
    int noFreeze, second, secondAttack;     // Harder vs Mewtwo; second: of 256
    int sleep, recharge;                    // battle rules: the most turns asleep, Hyper Beam after a knockout
    struct { char name[48]; short type, power, accuracy, effect; } moves[DS_PICK_MOVES];
} DsPickPool;
enum { DS_PICK_BUSY, DS_PICK_READY, DS_PICK_CONFIRM, DS_PICK_LEVELS, DS_PICK_NOTICE, DS_PICK_REVIEW };
typedef struct {
    int screen;                             // DS_PICK_*
    int team[6];                            // entries of the pool, -1 for an empty place
    int canEnter;
} DsPickState;
enum { DS_PICK_ADD = 1, DS_PICK_REMOVE, DS_PICK_ENTER, DS_PICK_TEAM, DS_PICK_BUTTON };
// The game thread publishes and takes the taps. A tap is dropped after half a second or with its pool.
void StadionDsPublishPool(const DsPickPool* pool);
void StadionDsPublishPick(const DsPickState* state);
void StadionDsPickEnd(void);
int StadionDsTakePick(int values[6]);
unsigned StadionDsPickButtons(void);
// Called by rental_navigation.c, and what it offers in return.
void StadionDsPickReset(void);
void StadionDsPickDonor(const void* roster); // Round 2's Prime Cup rentals: names and trainer of the created Pokémon
int StadionDsCreatedMoves(int created, unsigned char moves[4]); // what the lower screen chose, 0: nothing yet
void StadionDsBattleRules(unsigned char* sleep, unsigned char* recharge); // as DsPickPool's
int StadionDsHarderMewtwo(unsigned char moves[DS_PICK_FOE_MOVES], int* second, int* secondAttack); // 0: it is off
void StadionDsPickFrame(void* carousel);
void StadionDsPickRemove(void* tray, int slot);
int StadionDsPickCanEnter(void* tray);
void StadionDsPickEnter(void* carousel);

// ---- the mini-games (mini.cpp, enhancements/mini_games.c, MiniGames.java) ----
// the numbers of minigame_dispatch.c
enum { DS_MINI_MAGIKARP = 1, DS_MINI_CLEFAIRY, DS_MINI_RATTATA, DS_MINI_DROWZEE = 5, DS_MINI_DYNAMO, DS_MINI_SUSHI = 9,
       DS_MINI_EKANS = 13, DS_MINI_METAPOD = 15, DS_MINI_SANDSHREW };
enum { DS_MINI_HELP, DS_MINI_COUNTDOWN, DS_MINI_PLAY, DS_MINI_RESULT };
typedef struct {
    int game, phase, paused, seconds;       // seconds: left, -1 without a clock
    int tournament, goal, level;            // goal: wins for the title; level: 0 weak to 3 hyper
    int human[4], wins[4];
    int score[4];                           // points, money or percent, by game
    int extra[4];                           // Sushi: the multiplier of the plates in a row; Clefairy: see its game
    int record, fresh;                      // mini_records.h, 0: none yet; fresh: set in this round
} DsMiniGame;
typedef char DsMiniText[384];
enum { DS_MINI_SHARED = 7 };                // time, wins for the title, start, the four strengths; mini.cpp adds its own
typedef struct {
    DsMiniText title, help[4], actions[2], shared[DS_MINI_SHARED];
    int lines;
} DsMiniTexts;
void StadionDsMiniFrame(int game, int phase, int seconds, const int score[4], const int extra[4]); // by the games
void StadionDsMiniJudge(DsMiniGame* state); // keeps a new record and fills in the last two fields
void StadionDsSaveMiniRecords(void);        // window thread
int StadionDsMiniStarts(int game);          // its texts are not there yet
void StadionDsPublishMiniTexts(const DsMiniTexts* texts);
void StadionDsPublishMini(const DsMiniGame* state);
void StadionDsMiniTextJp(int index, char* out, int size); // text file 0x1D's entry in Japanese (translation/en.csv)
#ifdef __cplusplus
}
#endif
#endif
