// The battle rules as settings: the player's rule set and the rules changed from it (gRules.Choice), for the launcher
// and rules.cpp. The battle engine's side is port_rules.h; the tables come from rules.json (tools/gen_rules.py).
#pragma once

#include <cstdint>
#include <span>
#include <string>

namespace Port {

struct RuleSet {
    const char* id;
    const char* name;
    const char* shortName;
    bool preset; // offered as a whole; the others' options can only be picked one by one
    const char* about;
};

struct RuleOption {
    const char* id;
    uint32_t ruleSets; // the rule sets that have it, a bit each
    const char* label;
    const char* detail;
    int firstCondition = 0, conditionCount = 0;
    bool In(int ruleSet) const { return (ruleSets >> ruleSet & 1) != 0; }
};

// how far up the page a rule stands
enum class RuleLevel { Top, Common, Uncommon, Edgecase };

// a rule matters, or an option is there, only while the player has chosen one of these options of another rule
struct RuleCondition {
    int rule;
    uint32_t options; // a bit each
    int alternative;  // all conditions of one alternative have to hold; one alternative is enough
};

struct Rule {
    const char* id;
    const char* title;
    const char* question;
    RuleLevel level;
    int chapter;
    int firstOption, optionCount;
    int firstCondition, conditionCount;
};

// one row that answers several rules at once, each as one rule set does
struct RuleShortcutOption {
    int ruleSet;
    uint32_t ruleSets; // all that answer these rules alike, a bit each
    const char* label;
    const char* detail;
};
struct RuleShortcut {
    const char* title;
    const char* question;
    int after; // the rule it stands below
    int firstRule, ruleCount;
    int firstOption, optionCount;
};

std::span<const RuleSet> RuleSets();
std::span<const Rule> Rules();
std::span<const RuleOption> RuleOptions(int rule);
std::span<const char* const> RuleChapters();
bool RuleActive(int rule); // it matters with what is chosen for the others (rules.json "depends_on")

bool RuleOptionThere(int rule, int option); // it can be chosen, with what is chosen for the others

int RuleChoice(int rule); // the option the player has chosen, or what stands in for it while it is not there
void ChooseRuleOption(int rule, int option);

std::span<const RuleShortcut> RuleShortcuts();
std::span<const RuleShortcutOption> ShortcutOptions(int shortcut);
std::span<const int> ShortcutRules(int shortcut);
bool InShortcut(int rule);         // a shortcut answers it
bool ShortcutActive(int shortcut); // any of its rules matters
int ShortcutChoice(int shortcut);  // the option that its rules match, or -1: a mix
void ChooseShortcut(int shortcut, int option);

void ChooseRuleSet(int ruleSet);

// The player's own mix is kept beside the choice (gRules.Custom), so that trying a rule set does not lose it.
bool CustomRulesKept();
void ChooseCustomRules(); // the mix that was kept; without one, what is chosen now stays
void StartCustomRules();  // what is chosen now takes its place
int ChosenRuleSet(); // the preset that all rules that matter match, or -1: a mix of the player's own
int OwnRuleSet();    // Stadium 1, this game's own
bool RuleChanged(int rule); // it matters, and does not work as in this game's own rule set

// The choice as one line of text: a rule set, then the rules that differ from it ("stadium1 hb.recharge_on_ko=no").
// Reading one skips what this version does not know. PORT_RULES overrides the setting (and is then not saved).
std::string RulesText();
bool ReadRulesText(const std::string& text); // false: not such a text, nothing changed

} // namespace Port
