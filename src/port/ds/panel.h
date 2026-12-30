#pragma once
#ifdef __ANDROID__
#ifdef __cplusplus
extern "C" {
#endif
enum { DS_DETAILS = 1, DS_MATCHUP = 2, DS_FOE = 4, DS_ANIMATE = 8, DS_STAGES = 16 };
int StadionDsOptions(void);
void StadionDsInitPanel(void);
int StadionDsVisible(void);
int StadionDsAction(int menu, int member, int koChoice);
unsigned StadionDsSelection(void);
#ifdef __cplusplus
}
#endif
#endif
