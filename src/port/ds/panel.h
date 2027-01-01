#pragma once
#ifdef __ANDROID__
#ifdef __cplusplus
extern "C" {
#endif
enum { DS_DETAILS = 1, DS_MATCHUP = 2, DS_FOE = 4, DS_ANIMATE = 8, DS_STAGES = 16, DS_TEAM = 32, DS_PICK = 64, DS_SUGGEST = 128, DS_CREATE = 256 };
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
void StadionDsPickFrame(void* carousel);
void StadionDsPickRemove(void* tray, int slot);
int StadionDsPickCanEnter(void* tray);
void StadionDsPickEnter(void* carousel);
#ifdef __cplusplus
}
#endif
#endif
