#pragma once
#ifdef __ANDROID__
#ifdef __cplusplus
extern "C" {
#endif
enum { DS_DETAILS = 1, DS_MATCHUP = 2, DS_FOE = 4, DS_ANIMATE = 8, DS_STAGES = 16, DS_TEAM = 32 };
// One immutable, localized catalog per game process. Indexed by National Dex number.
typedef struct {
    char names[152][64], types[15][32];
    unsigned icons[152], audioBase;
    unsigned char stats[152][5], typing[152][2], chart[15][15];
} DsCatalog;
void StadionDsPublishCatalog(const DsCatalog* catalog);
#ifdef VERSION_JP
#define StadionDsLoadCatalog StadionDsLoadCatalogJp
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
#ifdef __cplusplus
}
#endif
#endif
