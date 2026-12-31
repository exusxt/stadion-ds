#pragma once
#include <string>

namespace DsTools {
void init();
void configure(std::string root, std::string requested, std::string active);
void pump();
const std::string& rendererTag(); // " renderer <name>" for the log, set before the game starts
}
