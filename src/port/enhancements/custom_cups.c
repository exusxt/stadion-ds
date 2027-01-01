// Stadion DS's custom cups, the game side: their trainers and rentals in the ROM's own form, so that the battles, the
// team recommendation, the team helper and the trainer memory read them like any other cup's. Compiled with the game
// code. Who brings what is in custom_cups_data.inc, names and lines are in translation/ds_cups.csv, switches and
// progress in src/port/ds/cups.cpp.
#include "global.h"
#include "game_state.h"
#include "session.h"
#include "jpeg_stream.h"
#include "memory.h"
#include "moves.h"
#include "pokemon.h"
#include "pokemon_stats.h"
#include "gb_data.h"
#include "graphics_textures.h"
#include "sections.h"
#include "variables.h"
#include "fragments/rental_team_selection/rental_team_selection.h"
#include <string.h>

#include "StadionPort.h"
#include "enhancements.h"

#if defined(__ANDROID__) && !defined(VERSION_JP)

// The trainer archive: a file is a big-endian count, then records (PresetTrainerSlot in session.c)
#define FILE_PRIME 2 // the Prime Cup's Poké Ball; the next three its other balls
#define FILE_ROUND2 0x1F
#define RECORD 0x230
#define RECORD_NAME 0x04  // 12 bytes
#define RECORD_TITLE 0x10 // 40 bytes, two lines: the class and the name
#define RECORD_GFX 0x38   // the picture's number, then the computer's skill
#define RECORD_COUNT 0x3A
#define RECORD_MONS 0x3C
#define MON_BYTES 0x54
#define MON_OT 0x3B // in a Pokémon, 11 bytes
#define LAST_SLOT 7

typedef struct CupMon {
    u8 species;
    u8 level;
    u8 moves[4];
} CupMon;

typedef struct CupTrainer {
    const char* id; // CUP_NAME_<id> and CUP_LINE_<id> in ds_cups.csv
    u8 cls;
    CupMon team[2][6]; // for Round 1 and Round 2; the second empty: the first again
} CupTrainer;

typedef struct CupStrength {
    u8 dv; // each of the four, 0-15
    u16 statExp;
} CupStrength;

// A class's picture and name come from a trainer of the loaded ROM that has it.
enum {
    BUG, YOUNGSTER, NERD, SAILOR, JRF, JRM, LASS, MANIAC, SWIMMER, BURGLAR, FIX, HIKER, FISHER, ROCKET, JUDO, GAMBLER,
    COOLF, BIRD, LAB, COOLM, BIKER, ROCKER, JUGGLER, BEAUTY, MEDIUM, TAMER, PSYCHIC, OLDMAN, EXUS
};
static const u8 sClassFrom[][2] = { // file, slot
    { 0, 0 }, { 0, 1 }, { 0, 2 }, { 0, 3 }, { 0, 4 }, { 0, 5 }, { 0, 6 }, { 0, 7 }, { 1, 2 }, { 1, 3 },
    { 1, 4 }, { 1, 5 }, { 1, 7 }, { 2, 1 }, { 2, 2 }, { 2, 3 }, { 2, 4 }, { 2, 5 }, { 2, 6 }, { 2, 7 },
    { 8, 0 }, { 8, 1 }, { 8, 2 }, { 8, 3 }, { 8, 4 }, { 8, 5 }, { 8, 6 }, { 8, 7 }, { 2, 7 }, // Exus: as Cooltrainer
};

#define TRAINER(id, cls, ...) { id, cls, { __VA_ARGS__ } }
#define SAME { { 0 } }
#include "custom_cups_data.inc"
#undef TRAINER
#undef SAME

static const CupTrainer* Trainer(int cup, int division, int slot) {
    if (division < 0 || division > 3 || slot < 0 || slot > LAST_SLOT) return NULL;
    return cup == DS_CUP_ULTRA ? &sUltraTrainers[division][slot]
           : cup == DS_CUP_JUNIOR ? &sJuniorTrainers[division][slot] : NULL;
}

int StadionDsIsPrimeExus(int mode, int division, int slot) {
    return mode == SESSION_MODE_PRIME_CUP && division == 3 && slot == LAST_SLOT && StadionDsCup() == DS_CUP_NONE &&
           StadionDsCupOn(DS_CUP_ULTRA);
}

static const char* Text(const char* kind, const char* id, int upper) {
    char key[40];
    snprintf(key, sizeof key, "%s%s", kind, id);
    return StadionDsCupText(key, upper);
}

const char* StadionDsTrainerName(int cup, int division, int slot) {
    const CupTrainer* t = Trainer(cup, division, slot);
    return t != NULL ? Text("CUP_NAME_", t->id, 1) : NULL;
}

const char* StadionDsTrainerLine(int beaten) {
    const int slot = gSessionContext.roundOrDemoId - 1;
    const int division = gSessionContext.modeSelection;
    const CupTrainer* t;
    if (gSessionContext.mode != SESSION_MODE_PRIME_CUP) return NULL;
    if (StadionDsIsPrimeExus(gSessionContext.mode, division, slot)) {
        return StadionDsCupText(beaten ? "CUP_LINE_EXUS_PRIME_WIN" : "CUP_LINE_EXUS_PRIME", 0);
    }
    t = Trainer(StadionDsCup(), division, slot);
    if (t == NULL) return NULL;
    if (!beaten) return Text("CUP_LINE_", t->id, 0);
    return t->cls == EXUS ? StadionDsCupText("CUP_LINE_EXUS_ULTRA_WIN", 0) : NULL;
}

// ---- trainers ----

static int ReadEntry(int file, u32* at, u32* size) { // a file's place in the ROM, from the archive's list
    const u32 archive = Port_RomToRaw((u32)(uintptr_t)TRAINER_DATA_ROM_START);
    u8 e[0x10];
    if (Port_RomRead(archive + 0x10 + file * 0x10, e, sizeof e) != sizeof e) return 0;
    *at = archive + ((e[0] << 24) | (e[1] << 16) | (e[2] << 8) | e[3]);
    *size = (e[4] << 24) | (e[5] << 16) | (e[6] << 8) | e[7];
    return 1;
}

static int ReadHead(int file, int slot, u8 head[RECORD_MONS]) {
    u32 at, size;
    return ReadEntry(file, &at, &size) && Port_RomRead(at + slot * RECORD, head, RECORD_MONS) == RECORD_MONS;
}

// `text` (the game's encoding) into `room` bytes with its terminator, never cutting a two-byte character
static void PutText(u8* to, int room, const char* text) {
    int n = 0;
    memset(to, 0, room);
    while (text[n] != '\0') {
        const int wide = ((u8)text[n] >= PORT_TEXT_WIDE_FIRST && (u8)text[n] <= PORT_TEXT_WIDE_LAST) ? 2 : 1;
        if (n + wide > room - 1) break;
        n += wide;
    }
    memcpy(to, text, n);
}

static void MakeMon(BattleMon* mon, const CupMon* from, const CupStrength* strength) {
    int i;
    for (i = 0; i < 4; i++) {
        mon->moves[i] = from->moves[i];
        mon->pp[i] = 0;
    }
    mon->hpStatExp = mon->attackStatExp = mon->defenseStatExp = mon->speedStatExp = mon->specialStatExp = strength->statExp;
    mon->dvs = strength->dv * 0x1111;
    mon->level = mon->unk_04 = from->level;
    mon->exp = Pokemon_ExpForLevel(from->species, from->level);
    Pokemon_PrepareBattleMon(mon);
}

// The name and the six into a record. The picture and the skill are the caller's.
static void PutTrainer(u8* record, const CupTrainer* t, int round2, const CupStrength* strength, const char* title) {
    const CupMon* team = t->team[round2 && t->team[1][0].species != 0];
    const char* name = Text("CUP_NAME_", t->id, 1);
    char both[80];
    int i;
    PutText(record + RECORD_NAME, 12, name);
    snprintf(both, sizeof both, "%s\n%s", title, name);
    PutText(record + RECORD_TITLE, 40, both);
    record[RECORD_COUNT] = 0;
    record[RECORD_COUNT + 1] = 6;
    for (i = 0; i < 6; i++) {
        u8* to = record + RECORD_MONS + i * MON_BYTES;
        BattleMon mon, be;
        memset(&mon, 0, sizeof mon);
        Pokemon_CreateDefault(&mon, team[i].species, team[i].level);
        MakeMon(&mon, &team[i], strength);
        Port_BattleMonFromBE(&be, &mon); // a swap: host order to the ROM's
        memcpy(to, &be, MON_BYTES);
        PutText(to + MON_OT, 11, name);
    }
}

static const char* ClassTitle(int cls, u8 head[RECORD_MONS]) {
    if (cls == EXUS) return StadionDsCupText("CUP_CLASS_EXUS", 0);
    head[RECORD_TITLE + 39] = '\0';
    return Port_NameText((const char*)head + RECORD_TITLE);
}

int StadionDsTrainerPortrait(int cup, int division, int slot) {
    const CupTrainer* t = Trainer(cup, division, slot);
    u8 head[RECORD_MONS];
    if (t == NULL || !ReadHead(sClassFrom[t->cls][0], sClassFrom[t->cls][1], head)) return -1;
    return head[RECORD_GFX];
}

void* StadionDsTrainerFile(BinArchive* archive, int number) {
    const int round2 = number >= FILE_ROUND2;
    const int file = number - (round2 ? FILE_ROUND2 : 0), division = file - FILE_PRIME;
    const int cup = StadionDsCup();
    u32 at, size;
    u8* out;
    int i;

    if (division < 0 || division > 3 || (archive->unk_00 & (0x80 | 1)) ||
        archive->unk_04 != Port_RomToRaw((u32)(uintptr_t)TRAINER_DATA_ROM_START)) {
        return NULL;
    }
    if (cup != DS_CUP_NONE) {
        const CupStrength* strength = &(cup == DS_CUP_ULTRA ? sUltraStrength : sJuniorStrength)[division][round2];
        out = main_pool_alloc(4 + (LAST_SLOT + 1) * RECORD, 0);
        if (out == NULL) return NULL;
        memset(out, 0, 4 + (LAST_SLOT + 1) * RECORD);
        for (i = 0; i <= LAST_SLOT; i++) {
            const CupTrainer* t = Trainer(cup, division, i);
            u8 head[RECORD_MONS];
            u8* record = out + i * RECORD;
            // as skilled as the Prime Cup's trainer at this place
            if (ReadHead(number, i, head)) record[RECORD_GFX + 1] = head[RECORD_GFX + 1];
            memset(head, 0, sizeof head);
            if (ReadHead(sClassFrom[t->cls][0], sClassFrom[t->cls][1], head)) record[RECORD_GFX] = head[RECORD_GFX];
            PutTrainer(record, t, round2, strength, ClassTitle(t->cls, head));
        }
        out[3] = LAST_SLOT + 1; // the count; a record's own first 4 bytes belong to the one before it
        return out;
    }
    if (division != 3 || !StadionDsCupOn(DS_CUP_ULTRA) || !ReadEntry(number, &at, &size) ||
        size < LAST_SLOT * RECORD + RECORD_MONS + 6 * MON_BYTES) {
        return NULL;
    }
    out = main_pool_alloc(size, 0);
    if (out == NULL) return NULL;
    if (Port_RomRead(at, out, size) != size) {
        main_pool_try_free(out);
        return NULL;
    }
    PutTrainer(out + LAST_SLOT * RECORD, &sPrimeExus[0], round2, &sPrimeExusStrength[round2],
               StadionDsCupText("CUP_CLASS_EXUS", 0));
    return out;
}

// ---- the banner before a battle ----

#define TITLE_W 200
#define TITLE_H 28
#define TITLE_FONT 4 // gFontContext's 24 pixels high set, which the battle prep screens load

static int TitleColumn(const u8* picture, int x) { // whether anything is in it (IA8: the alpha is the lower half)
    int y;
    for (y = 0; y < TITLE_H; y++) {
        if (picture[y * TITLE_W + x] & 0xF) return 1;
    }
    return 0;
}

const void* StadionDsCupTitle(const void* like) {
    static u8 pictures[2][TITLE_W * TITLE_H] __attribute__((aligned(16))); // one each: textures are known by address
    u8* picture = pictures[StadionDsCup() == DS_CUP_JUNIOR];
    const u8* text = (const u8*)StadionDsCupName(StadionDsCup());
    const u8* p;
    const FontSet* set;
    int code, x, y, left = 0, right = 0, width = 0;

    if (gFontContext == NULL || gFontContext->unk_00[TITLE_FONT].texture == NULL) return like;
    set = &gFontContext->unk_00[TITLE_FONT];
    for (p = text; (code = Font_NextCode(&p)) != 0;) width += Font_CodeAdvance((FontSet*)set, TITLE_FONT, code) - 2;
    // where the Prime Cup's name starts, or in the middle if that one is
    while (left < TITLE_W && !TitleColumn(like, left)) left++;
    while (right < TITLE_W - left && !TitleColumn(like, TITLE_W - 1 - right)) right++;
    x = (left - right < 8 && right - left < 8) ? (TITLE_W - width) / 2 : left;
    if (x + width > TITLE_W) x = TITLE_W - width;
    if (x < 0) x = 0;
    memset(picture, 0, TITLE_W * TITLE_H);
    for (p = text; (code = Font_NextCode(&p)) != 0;) {
        const u8* glyph;
        int stride, drawn, height, advance, gx;
        if (code & FONT_WIDE_CODE) {
            PortTextGlyph wide;
            if (!Port_TextGlyph(code & 0xFFFF, set->height, &wide)) continue;
            glyph = wide.tex;
            stride = wide.tex_width;
            drawn = wide.draw_width;
            height = wide.height;
            advance = wide.advance;
        } else {
            glyph = set->texture + Font_MapGlyphCode(code & 0xFF) * set->width * set->height;
            stride = set->width;
            advance = drawn = Font_CodeAdvance((FontSet*)set, TITLE_FONT, code);
            height = set->height;
        }
        for (y = 0; y < height && y < TITLE_H; y++) {
            u8* row = picture + ((TITLE_H - height > 0 ? (TITLE_H - height) / 2 : 0) + y) * TITLE_W;
            for (gx = 0; gx < drawn && gx < stride && x + gx < TITLE_W; gx++) {
                const u8 texel = glyph[y * stride + gx];
                if (x + gx >= 0 && (texel & 0xF) > (row[x + gx] & 0xF)) row[x + gx] = texel;
            }
        }
        x += advance - 2;
    }
    return picture;
}

// ---- rentals and rules ----

static const CupMon* Rentals(int* count) {
    const int cup = StadionDsCup();
    *count = cup == DS_CUP_ULTRA ? ARRAY_COUNT(sUltraRentals) : cup == DS_CUP_JUNIOR ? ARRAY_COUNT(sJuniorRentals) : 0;
    return cup == DS_CUP_ULTRA ? sUltraRentals : sJuniorRentals;
}

int StadionDsCupTakes(int species) {
    int i, count;
    const CupMon* list = Rentals(&count);
    if (StadionDsCup() != DS_CUP_JUNIOR) return 1; // (the Ultra Cup: all that the Prime Cup takes)
    for (i = 0; i < count; i++) {
        if (list[i].species == species) return 1;
    }
    return 0;
}

// The Prime Cup's rentals (host order) become the custom cup's, each from the one of its species.
void StadionDsCupRentals(void* from) {
    RentalRoster* roster = from;
    static BattleMon made[151];
    int i, count, n = 0;
    u32 k;
    const CupMon* list = Rentals(&count);
    if (roster == NULL || count == 0 || roster->count > ARRAY_COUNT(made)) return;
    for (i = 0; i < count && n < (int)roster->count; i++) {
        for (k = 0; k < roster->count && roster->pokemon[k].species.id != list[i].species; k++) {}
        if (k == roster->count) continue;
        made[n] = roster->pokemon[k];
        MakeMon(&made[n++], &list[i], &sRentalStrength);
    }
    memcpy(roster->pokemon, made, n * sizeof made[0]);
    roster->count = n;
    PortEnh_StatExpRentals(roster->pokemon, n); // as Rental_LoadRosterFile did for the ROM's
}
#endif
