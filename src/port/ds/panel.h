#pragma once
#ifdef __ANDROID__
#ifdef __cplusplus
extern "C" {
#endif
void StadionDsInitPanel(void);
int StadionDsVisible(void);
int StadionDsAction(int menu, int member, int koChoice);
unsigned StadionDsSelection(void);
#ifdef __cplusplus
}
#endif
#endif
