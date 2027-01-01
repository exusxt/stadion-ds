// Picking and registering the six on the lower screen (Stadion DS, Android only; the setting is gDS.Pick).
// rental_navigation.c calls this once per frame of the pick screen (fragment61). It publishes the Pokémon the player
// may pick and the party, and carries out the lower screen's taps with the game's own functions, between two frames
// and only while the list takes buttons. Compiled with the game code.
#ifdef __ANDROID__
#include "fragments/rental_team_selection/rental_team_selection.h"
#include "moves.h"
#include "variables.h"
#include "src/audio_sfx.h"
#include "src/jpeg_stream.h"
#include "src/memory.h"
#include "src/pokemon_stats.h"
#include "pokemon.h"
#include "src/gb_data.h"
#include "src/save_data.h"
#include "src/session.h"
#include "src/text_system.h"
#include <string.h>

#include "StadionPort.h"
#include "enhancements.h"
#include "../ds/panel.h"
#include "../rules/rule_answers.h"

void Rental_MarkMatchingPlayerPikachu(RentalCarouselState* arg0, BattleMon* arg1); // fragment61_2DFB60.c

#define SLOTS 6
#define CASTLE_FILE 0xC   // the first gym's trainers; the Elite Four are room 8
#define CASTLE_RIVAL 9
#define TRAINER_FILE_ROUND2 0x1F
#define TRAINER_SLOT_BYTES 0x230 // PresetTrainerSlot (session.c); a Japanese ROM's is shorter
#define TRAINER_SLOT_BYTES_JP 0x218

static DsPickPool sPool;
static int sLow, sHigh;          // levels of the created ones; sLow 0: only the highest
static u16 sPlace[DS_PICK_MONS]; // the entry's place in its source, in the game's order
static s32 sStale = 1;
static BattleMon sDonor[151];     // by species, for the created ones; species 0: missing

void StadionDsPickReset(void) {
    sStale = 1;
}

void StadionDsPickDonor(const void* from) {
    const RentalRoster* roster = from;
    u32 i;
    memset(sDonor, 0, sizeof sDonor);
    if (roster == NULL || !StadionDsCreating()) return;
    for (i = 0; i < roster->count && i < 256; i++) {
        const int species = roster->pokemon[i].species.id;
        if (species >= 1 && species <= 151) sDonor[species - 1] = roster->pokemon[i];
    }
}

void StadionDsBattleRules(unsigned char* sleep, unsigned char* recharge) {
    *sleep = RULE_IS_FOR(SLP_DURATION, ONE_TO_SEVEN, 1) ? 7 : RULE_IS_FOR(SLP_DURATION, ONE_TO_FOUR, 1) ? 4 : 3;
    *recharge = !RULE_IS_FOR(HB_RECHARGE_ON_KO, NO, 1);
}

static int CompactType(int t) { // the chart's order without the unused Bird type, as in the catalog
    return t <= 5 ? t : (t == 7 || t == 8) ? t - 1 : (t >= 0x14 && t <= 0x1A) ? t - 12 : -1;
}

static void LoadMoves(void) {
    char** names = Text_GetStringTable(0x25);
    int i;
    for (i = 1; i < DS_PICK_MOVES; i++) {
        if (names != NULL) {
            Port_TextToUtf8(Text_GetString(NULL, 0, names, i - 1), sPool.moves[i].name, sizeof sPool.moves[i].name);
        }
        sPool.moves[i].type = CompactType(gMoveData[i - 1].type);
        sPool.moves[i].power = gMoveData[i - 1].power;
        sPool.moves[i].accuracy = gMoveData[i - 1].accuracy;
        sPool.moves[i].effect = gMoveData[i - 1].effect;
    }
}

static void Add(const BattleMon* from, int source, int place) {
    BattleMon mon = *from;
    DsPickMon* m = &sPool.mons[sPool.count]; // (LoadPool leaves room for the created ones)
    int k;
    if (sPool.count >= DS_PICK_MONS - (source > RENTAL_SOURCE_RENTALS ? 0 : DS_PICK_CREATED) || mon.species.id < 1 || mon.species.id > 151) return;
    if (mon.maxHp == 0) Pokemon_PrepareBattleMon(&mon);
    memset(m, 0, sizeof *m);
    m->species = mon.species.id;
    m->level = mon.level;
    m->source = source;
    m->stats[0] = mon.maxHp;
    m->stats[1] = mon.attack;
    m->stats[2] = mon.defense;
    m->stats[3] = mon.speed;
    m->stats[4] = mon.special;
    for (k = 0; k < 4; k++) {
        if (mon.moves[k] > 0 && mon.moves[k] < DS_PICK_MOVES) m->moves[k] = mon.moves[k];
    }
    if (source < RENTAL_SOURCE_RENTALS) Port_TextToUtf8((const char*)mon.nickname, m->name, sizeof m->name);
    sPlace[sPool.count++] = place;
}

static DeckHandle* OpenSource(const RentalCarouselState* c, int source) {
    if (c->gbPort >= 4) return NULL;
    return (source == 0) ? Deck_Open(0x20, c->gbPort, 0, 0) : Deck_Open(0x21, c->gbPort, source - 1, 0);
}

// At the level the list has it at (level_adjustment.c). One that cannot be levelled to the cup's range is greyed out
// there and left out here.
static int ReadMon(const RentalCarouselState* c, DeckHandle* deck, int source, int place, BattleMon* mon) {
    if (Deck_SetCursor(deck, c->sourceEntries[source].unk_02[place]) == 0 || Deck_ReadEntries(mon, 1, deck) != 1) return 0;
    PortEnh_LevelAdjustPick(mon, c->controllerIndex, c->gbPort);
    return mon->level >= sPool.minLevel && mon->level <= sPool.maxLevel;
}

// The trainers ahead, as Team_LoadOpponentPreset picks their file and place. A file starts with its number of trainers.
static void AddTrainers(BinArchive* archive, int f, int first, int last) {
#ifdef VERSION_JP
    const int bytes = TRAINER_SLOT_BYTES_JP;
#else
    const int bytes = TRAINER_SLOT_BYTES;
#endif
    const u8* file;
    int i, k, m, listed;

    if (gSessionContext.inRound2 != 0) f += TRAINER_FILE_ROUND2;
    file = f < archive->num_files ? BinArchive_GetFile(archive, f) : NULL;
    if (file == NULL) return;
    listed = file[0] == 0 && file[1] == 0 && file[2] == 0 ? file[3] : 0;
    for (i = first; i <= last && i < listed && sPool.trainers < DS_PICK_TRAINERS; i++) {
        const u8* trainer = file + 4 + i * bytes;
        const int mons = trainer[0x36] == 0 && trainer[0x37] <= SLOTS ? trainer[0x37] : 0;
        for (k = 0; k < mons; k++) {
            DsPickFoe* foe = &sPool.foes[sPool.trainers][k];
            BattleMon mon;
            Port_BattleMonFromBE(&mon, (const BattleMon*)(trainer + 0x38) + k);
            if (mon.species.id < 1 || mon.species.id > 151 || mon.level == 0) continue;
            foe->species = mon.species.id;
            foe->level = mon.level;
            foe->stats[0] = mon.maxHp;
            foe->stats[1] = mon.attack;
            foe->stats[2] = mon.defense;
            foe->stats[3] = mon.speed;
            foe->stats[4] = mon.special;
            for (m = 0; m < 4; m++) foe->moves[m] = mon.moves[m] < DS_PICK_MOVES ? mon.moves[m] : 0;
        }
        sPool.trainers++;
    }
}

static int RivalSlot(void) { // which of his teams he brings, by the save the player picked
    switch (gSessionContext.gbStarterChoice) {
        case 0x1: return 4;
        case 0x2: return 5;
        case 0x3: return 3;
        case 0x99: return 0;
        case 0xB0: return 2;
        case 0xB1: return 1;
        default: return 6;
    }
}

// The six stay for one gym, or for the Elite Four and the rival after them. With Continues in GLC's Cup they stay for
// two gyms, and four trainers wait in the rival's room. The team list comes before the castle's map, so a team that is
// registered is for no gym in particular: it gets the eight gym leaders.
static void AddCastleTrainers(BinArchive* archive) {
    int room = gSessionContext.modeSelection;
    int i;
    if (sPool.registering) {
        for (i = 0; i < 8; i++) AddTrainers(archive, CASTLE_FILE + i, 3, 3);
        sPool.ball = DS_PICK_LEADERS;
        return;
    }
    if (room < 0 || room > CASTLE_RIVAL) return;
    if (PortEnh_GlcCup()) {
        room &= ~1;
        AddTrainers(archive, CASTLE_FILE + room, 0, 3);
        AddTrainers(archive, CASTLE_FILE + room + 1, 0, 3);
    } else {
        if (room < CASTLE_RIVAL) AddTrainers(archive, CASTLE_FILE + room, 0, 3);
        if (room >= CASTLE_RIVAL - 1) AddTrainers(archive, CASTLE_FILE + CASTLE_RIVAL, RivalSlot(), RivalSlot());
    }
    sPool.ball = room;
}

// Harder vs Mewtwo (harder_mewtwo.c): it knows more moves, cannot be frozen and may act twice in round 2.
int StadionDsHarderMewtwo(unsigned char out[DS_PICK_FOE_MOVES], int* skill, int* attack) {
    static const u8 moves[DS_PICK_FOE_MOVES] = { PSYCHIC_M, AMNESIA, RECOVER, BLIZZARD, THUNDERBOLT, SUBMISSION, REFLECT,
                                                 THUNDER_WAVE, EARTHQUAKE };
    static const u16 second[PORT_MEWTWO_TIERS] = { 0, 32, 86, 138, 213, 256 }; // of 256: not skipped
    const int tier = Port_Enh_HarderMewtwo();
    if (tier <= PORT_MEWTWO_OFF || tier >= PORT_MEWTWO_TIERS) return 0;
    memcpy(out, moves, sizeof moves);
    *skill = gSessionContext.inRound2 != 0 ? second[tier] : 0;
    *attack = tier == PORT_MEWTWO_KAIZO;
    return 1;
}

static void LoadTrainers(void) {
    const int ball = gSessionContext.modeSelection;
    BinArchive* archive;

    main_pool_push_state('DSPK');
    archive = BinArchive_Open(TRAINER_DATA_ROM_START, NULL, 1, 0);
    if (archive != NULL) {
        switch (gSessionContext.mode) {
            case SESSION_MODE_NINTENDO_CUP_97: AddTrainers(archive, 6, 0, 7); break;
            case SESSION_MODE_NINTENDO_CUP_98: AddTrainers(archive, 7, 0, 7); break;
            case SESSION_MODE_NINTENDO_CUP_99: AddTrainers(archive, ball + 8, 0, 7); break;
            case SESSION_MODE_PETIT_CUP: AddTrainers(archive, 0, 0, 7); break;
            case SESSION_MODE_PIKA_CUP: AddTrainers(archive, 1, 0, 7); break;
            case SESSION_MODE_PRIME_CUP: AddTrainers(archive, ball + 2, 0, 7); break;
            case SESSION_MODE_GYM_LEADER_CASTLE: AddCastleTrainers(archive); break;
            case SESSION_MODE_VS_MEWTWO: AddTrainers(archive, 0x16, 0, 0); 
                if (sPool.trainers == 1) {
                    sPool.noFreeze = StadionDsHarderMewtwo(sPool.foes[0][0].moves, &sPool.second, &sPool.secondAttack);
                }
                break;
            default: break;
        }
    }
    main_pool_pop_state('DSPK');
}

static void LoadRules(const RentalCarouselState* c) { // Rental_BuildBoxFilterIndex and Rental_CheckTeamLevelCap
    const int rule = gSessionContext.ruleCategory;
    unsigned char sleep, recharge;
    int low = 1, high = 100, cap = 0;
    if (rule == RULE_CATEGORY_NINTENDO_CUP_97) {
        low = 50, high = 55;
    } else if (rule == RULE_CATEGORY_NINTENDO_CUP_98) {
#ifdef VERSION_JP
        high = 30;
#else
        if (Port_NcAvailable()) high = 30;
        else low = 50, high = 55;
#endif
    } else if (rule == RULE_CATEGORY_NINTENDO_CUP_99) {
#ifdef VERSION_JP
        high = 50;
#else
        if (Port_NcIs99()) high = 50;
        else low = 50, high = 55;
#endif
    } else if (rule == RULE_CATEGORY_PETIT_CUP) {
        low = 25, high = 30, cap = 80;
    } else if (rule == RULE_CATEGORY_PIKA_CUP) {
        low = 15, high = 20, cap = 50;
    } else if (rule == RULE_CATEGORY_PRIME_CUP) {
        high = StadionDsCupMaxLevel(); // (the custom cups)
    }
    if (rule == LEVEL_CAP_CUP || rule == RULE_CATEGORY_NINTENDO_CUP_97) cap = 155;
    sPool.unique = rule != RULE_CATEGORY_ANYTHING_GOES;
    sLow = cap ? low : 0; // (the created ones keep to the rules even with the cheat below)
    sHigh = rule == RULE_CATEGORY_GYM_LEADER_CASTLE ? 50 : high; // (the castle rises with the player from there)
    if (PortCheat_EntryFree(c->controllerIndex)) { // cheat: any species and level, the same one again too
        low = 1, high = 100, cap = 0;
        sPool.unique = -1;
    }
    sPool.rule = rule;
    sPool.ball = gSessionContext.modeSelection;
    sPool.round2 = gSessionContext.inRound2 != 0;
    sPool.minLevel = low;
    sPool.maxLevel = high;
    sPool.levelCap = cap;
    StadionDsBattleRules(&sleep, &recharge);
    sPool.sleep = sleep;
    sPool.recharge = recharge;
    sPool.registering = c->registerTeam != 0;
    sPool.suggest = (StadionDsOptions() & DS_SUGGEST) != 0;
}

// ---- created Pokémon ----

// Strong, but possible in the Game Boy games: every DV and stat experience at its highest, and moves that the species
// or the ones before it learn by level-up or from a TM or HM. The lower screen chooses the moves (TeamCreator.java).
// They only live in the picked or registered team, never on a Game Boy save.

// The lowest level a species can have: by evolution, or where the games give it. Below 0: it does not evolve from
// another one.
static const s8 kLowest[151] = {
    -1, 16, 32, -1, 16, 36, -1, 16, 36, -1, 7, 10, -1, 7, 10, -1, 18, 36, -1, 20, -1, 20,
    -1, 22, -1, 1, -1, 22, -1, 16, 16, -1, 16, 16, -1, 1, -1, 1, -1, 1, -1, 22, -1, 21,
    21, -1, 24, -1, 31, -1, 26, -1, 28, -1, 33, -1, 28, -1, 1, -1, 25, 25, -1, 16, 16, -1,
    28, 28, -1, 21, 21, -1, 30, -1, 25, 25, -1, 40, -1, 37, -1, 30, -1, -1, 31, -1, 34, -1,
    38, -1, 1, -1, 25, 25, -1, -1, 26, -1, 28, -1, 30, -1, 1, -1, 28, -30, -30, -1, -1, 35,
    -1, 42, -1, -1, -1, -1, 32, -1, 33, -1, 1, -1, -1, -30, -30, -30, -1, -1, -1, 20, -1, -1,
    -1, 1, 1, 1, -1, -30, 40, -30, 40, -30, -30, -50, -50, -50, -1, 30, 55, -70, -1,
};
#define CREATED_PLACE 254 // and 255 for the higher level: places in the rentals' list that no rental has

static int Before(int species) { // which species it evolves from, 0 none
    return kLowest[species - 1] < 0 ? 0 : (species == JOLTEON || species == FLAREON) ? EEVEE : species - 1;
}

static void Learn(unsigned char* known, int move) {
    if (move > 0 && move < STRUGGLE) known[move / 8] |= 1 << (move % 8);
}

static void Learnable(int species, int level, unsigned char* known) {
    for (; species != 0; species = Before(species)) {
        const SpeciesData* data = &gSpeciesData[species - 1];
        u8 lists[2][0x20]; // Red and Blue's, Yellow's: ten levels, then their moves
        int i, k;
        Battle_DmaLoadSpeciesLearnsets(species - 1, (SpeciesLearnsetBuffer*)lists[0], (SpeciesLearnsetBuffer*)lists[1]);
        for (k = 0; k < 2; k++) {
            for (i = 0; i < 10; i++) {
                if (lists[k][i] != 0 && lists[k][i] <= level) Learn(known, lists[k][10 + i]);
            }
        }
        for (i = 0; i < 55; i++) {
            if (data->tmHmLearnset[i / 8] >> (i % 8) & 1) Learn(known, Move_GetIdFromTableIndex(i));
        }
        for (i = 0; i < 4 && Before(species) == 0; i++) Learn(known, data->startingMoves[i]);
    }
}

static int MakeMon(int species, int level, const unsigned char* moves, BattleMon* mon) {
    int i;
    *mon = sDonor[(species == MEWTWO ? MEW : species) - 1];
    if (mon->species.id == 0) return 0;
    if (species == MEWTWO) {
        const char* name = JP_INTL(D_8006FF00[MEWTWO - 1].name, TeamSelection_GetTextFromSetA(MEWTWO));
        mon->species.id = MEWTWO;
        mon->species.unk_01 = RGBY_MEWTWO;
        memset(mon->nickname, 0, sizeof mon->nickname);
        strncpy((char*)mon->nickname, name, 10);
    }
    mon->type1 = gSpeciesData[species - 1].type1;
    mon->type2 = gSpeciesData[species - 1].type2;
    for (i = 0; i < 4; i++) {
        mon->moves[i] = moves[i];
        mon->pp[i] = moves[i] != 0 ? 0xC0 : 0; // three PP Ups
    }
    mon->hpStatExp = mon->attackStatExp = mon->defenseStatExp = mon->speedStatExp = mon->specialStatExp = 0xFFFF;
    mon->dvs = 0xFFFF;
    mon->level = mon->unk_04 = level;
    mon->exp = Pokemon_ExpForLevel(species, level);
    Pokemon_PrepareBattleMon(mon);
    return 1;
}

static int CupFlag(void) { // Rental_BuildBoxFilterIndex
    switch (gSessionContext.ruleCategory) {
        case RULE_CATEGORY_NINTENDO_CUP_97: return 1;
        case RULE_CATEGORY_NINTENDO_CUP_98: return JP_INTL(2, Port_NcAvailable() ? 2 : 1);
        case RULE_CATEGORY_NINTENDO_CUP_99: return JP_INTL(4, Port_NcIs99() ? 4 : 1);
        case RULE_CATEGORY_PETIT_CUP: return 8;
        case RULE_CATEGORY_PIKA_CUP: return 0x10;
        default: return 0x20;
    }
}

// With a level total each species comes twice, at the lowest and at the highest level.
static void LoadCreated(void) {
    static const unsigned char none[4];
    int species, k;
    sPool.created = sPool.count;
    if (!StadionDsCreating() || sPool.trainers == 0) return;
    for (species = 1; species <= 151; species++) {
        const int lowest = kLowest[species - 1] < 0 ? -kLowest[species - 1] : kLowest[species - 1];
        const int low = sLow > lowest ? sLow : lowest;
        if (!(gSpeciesEligibilityFlags(species) & CupFlag()) || !StadionDsCupTakes(species)) continue;
        if ((species == MEW || species == MEWTWO) && !Port_MewRentalsEnabled()) continue;
        for (k = 0; k < 2; k++) {
            const int level = k ? sHigh : low, before = sPool.count;
            BattleMon mon;
            if (level > sHigh || (!k && (sLow == 0 || low == sHigh)) || lowest > level) continue;
            if (!MakeMon(species, level, none, &mon)) continue;
            Add(&mon, RENTAL_SOURCE_RENTALS + 1, CREATED_PLACE + k);
            if (sPool.count > before) Learnable(species, level, sPool.learn[before - sPool.created]);
        }
    }
}

static int BuildCreated(int entry, BattleMon* mon) {
    const unsigned char* learn = sPool.learn[entry - sPool.created];
    unsigned char moves[4];
    int i;
    if (!StadionDsCreatedMoves(entry - sPool.created, moves) || moves[0] == 0) return 0;
    for (i = 0; i < 4; i++) {
        if (moves[i] != 0 && (moves[i] >= DS_PICK_MOVES || !(learn[moves[i] / 8] >> (moves[i] % 8) & 1))) return 0;
    }
    return MakeMon(sPool.mons[entry].species, sPool.mons[entry].level, moves, mon);
}

static void LoadPool(const RentalCarouselState* c) {
    BattleMon mon;
    int source, i;

    memset(&sPool, 0, sizeof sPool);
    sPool.rentals = RENTAL_SOURCE_RENTALS;
    LoadRules(c);
    LoadMoves();
    for (source = 0; source < RENTAL_SOURCE_RENTALS; source++) {
        const int count = c->sourceEntries[source].unk_00;
        DeckHandle* deck = count > 0 ? OpenSource(c, source) : NULL;
        if (deck == NULL) continue;
        for (i = 0; i < count; i++) {
            if (ReadMon(c, deck, source, i, &mon)) Add(&mon, source, i);
        }
        Deck_CloseAndFlush(deck);
    }
    if (c->rentalRoster != NULL) {
        for (i = 0; i < (int)c->rentalRoster->count && i < 256; i++) {
            Add(&c->rentalRoster->pokemon[i], RENTAL_SOURCE_RENTALS, i);
        }
    }
    LoadTrainers();
    LoadCreated();
    StadionDsPublishPool(&sPool);
}

// A slot as Rental_FillPageFromRoster fills it, the picture included.
static int BuildSlot(RentalCarouselState* c, int entry, unk_D_838067F0_0168_0000* slot) {
    int source, place;
    if (entry < 0 || entry >= sPool.count) return 0;
    source = sPool.mons[entry].source;
    place = sPlace[entry];
    memset(slot, 0, sizeof *slot);
    if (source < RENTAL_SOURCE_RENTALS) {
        DeckHandle* deck = OpenSource(c, source);
        int read;
        if (deck == NULL) return 0;
        read = ReadMon(c, deck, source, place, &slot->unk_004);
        Deck_CloseAndFlush(deck);
        if (!read) return 0;
    } else if (source > RENTAL_SOURCE_RENTALS) {
        if (!BuildCreated(entry, &slot->unk_004)) return 0;
        source = RENTAL_SOURCE_RENTALS; // to the game it is a rental
        Pokemon_SetDisplayNameFromOt(&slot->unk_004);
    } else {
        slot->unk_004 = c->rentalRoster->pokemon[place];
        Pokemon_SetDisplayNameFromOt(&slot->unk_004);
    }
    if (slot->unk_004.species.id != sPool.mons[entry].species) return 0;
    PokeIcon_LoadModelTextureForMon(slot->unk_058, 0, &slot->unk_004);
    slot->unk_000 = c->gbPort;
    slot->unk_001 = source;
    slot->unk_002 = place;
    slot->unk_003 = slot->unk_004.species.id;
    slot->unk_004.rentalSlot = place;
    slot->unk_004.rentalInfo = (c->gbPort * 0x10) | source;
    Rental_MarkMatchingPlayerPikachu(c, &slot->unk_004);
    return 1;
}

// As Rental_CarouselConfirmDialogTick once the player has confirmed the card.
static int Assign(RentalCarouselState* c, int entry) {
    static unk_D_838067F0_0168_0000 slot;
    if (!BuildSlot(c, entry, &slot) || !Rental_CanAddMonToTeam(c->teamTray, &slot) ||
        !Rental_AssignMonToSlot(c->teamTray, &slot)) {
        return 0;
    }
    c->redrawFrames = 2;
    c->state = RENTAL_CAROUSEL_SETTLED;
    return 1;
}

static void Clear(RentalTeamTray* t) {
    int i;
    for (i = 0; i < SLOTS; i++) {
        t->slots[i].raw = 0;
        t->slots[i].unk_004.species.id = 0;
    }
    t->pokemonCount = 0;
    t->targetCount = SLOTS;
    t->column = 0;
    t->row = 0;
}

static int EntryOf(const unk_D_838067F0_0168_0000* slot) {
    int i;
    if (slot->unk_004.species.id == 0) return -1;
    for (i = 0; i < sPool.count; i++) {
        const int source = sPool.mons[i].source;
        if ((source > RENTAL_SOURCE_RENTALS ? RENTAL_SOURCE_RENTALS : source) == slot->unk_001 && sPlace[i] == slot->unk_002 &&
            sPool.mons[i].species == slot->unk_004.species.id) return i;
    }
    return -1;
}

static void Tap(RentalCarouselState* c, int action, const int* values) {
    RentalTeamTray* t = c->teamTray;
    int i, done = 0;
    switch (action) {
        case DS_PICK_ADD:
            if (t->pokemonCount < SLOTS) done = Assign(c, values[0]);
            Audio_PlaySoundEffectById(done ? SFX_MENU_CONFIRM : SFX_MENU_ERROR);
            break;
        case DS_PICK_REMOVE:
            // the slot and what the player saw in it: a second tap must not take the next one
            if (values[0] >= 0 && values[0] < SLOTS && EntryOf(&t->slots[values[0]]) == values[1]) {
                StadionDsPickRemove(t, values[0]);
            }
            break;
        case DS_PICK_ENTER:
            StadionDsPickEnter(c);
            break;
        case DS_PICK_TEAM:
            Clear(t);
            for (i = 0; i < SLOTS; i++) {
                t->state = RENTAL_TRAY_PICKING; // (each pick asks for the next slot)
                done |= Assign(c, values[i]);
            }
            if (!done || t->state == RENTAL_TRAY_PICKING) { // the last ones could not be read: go on picking
                c->state = RENTAL_CAROUSEL_SETTLED;
                t->state = RENTAL_TRAY_OPEN_SLOT;
            }
            t->redrawFrames = 4;
            Audio_PlaySoundEffectById(done ? SFX_MENU_CONFIRM : SFX_MENU_ERROR);
            break;
    }
}

static int Screen(const RentalCarouselState* c, const RentalTeamTray* t) {
    switch (t->state) {
        case RENTAL_TRAY_PICKING:
            return c->state == RENTAL_CAROUSEL_INPUT ? DS_PICK_READY : DS_PICK_BUSY;
        case RENTAL_TRAY_CONFIRM:
        case RENTAL_TRAY_CONFIRM_REGISTER:
            return DS_PICK_CONFIRM;
        case RENTAL_TRAY_LEVEL_CAP:
            return DS_PICK_LEVELS;
        case RENTAL_TRAY_SAVED:
        case RENTAL_TRAY_SAVE_FAILED:
            return DS_PICK_NOTICE;
        case RENTAL_TRAY_GRID:
        case RENTAL_TRAY_SLOT_CARD:
        case RENTAL_TRAY_OPEN_SLOT_CARD:
        case RENTAL_TRAY_CURSOR_COLUMN:
        case RENTAL_TRAY_CURSOR_ROW:
            return DS_PICK_REVIEW;
        default:
            return DS_PICK_BUSY;
    }
}

void StadionDsPickFrame(void* carousel) {
    RentalCarouselState* c = carousel;
    RentalTeamTray* t = c->teamTray;
    DsPickState state;
    int values[SLOTS], action, i;

    // Player 1 only, whose controller the lower screen belongs to. The registered teams' list (its own screen) leaves
    // this one hidden.
    if (!(StadionDsOptions() & DS_PICK) || !StadionDsVisible() || t == NULL || c->controllerIndex != 0 ||
        c->state == 0 || c->state == RENTAL_CAROUSEL_NOT_YET_IN || c->state == RENTAL_CAROUSEL_HIDDEN ||
        c->state == RENTAL_CAROUSEL_SLIDE_OUT || t->state == RENTAL_TRAY_HIDDEN || t->state == RENTAL_TRAY_SLIDE_OUT) {
        StadionDsPickEnd();
        return;
    }
    if (sStale) {
        if (c->state != RENTAL_CAROUSEL_INPUT) return;
        LoadPool(c);
        sStale = 0;
    }
    if (Screen(c, t) == DS_PICK_READY && (action = StadionDsTakePick(values)) != 0) Tap(c, action, values);
    state.screen = Screen(c, t);
    state.canEnter = StadionDsPickCanEnter(t);
    for (i = 0; i < SLOTS; i++) state.team[i] = EntryOf(&t->slots[i]);
    StadionDsPublishPick(&state);
}
#endif
