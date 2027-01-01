// The level adjustment's notes (level_adjustment.c publishes them): drawn by ImGui over the game's picture, in the
// game's own 640 x 480 stage coordinates, as the trainer memory's hint is. On the screen where the player picks their
// Pokémon, what happens to the highlighted one; in Event Battle, everything about both parties, a page at a time.
#include "enhancements.h"
#include "overlay.h"

#include <libultraship/libultraship.h>
#include <ship/window/gui/Gui.h>
#include <ship/window/gui/GuiWindow.h>

#include <algorithm>
#include <cfloat>
#include <cstdio>
#include <memory>
#include <string>
#include <vector>

using PortOverlay::Rgba;
using PortOverlay::Str;

namespace {

// under the list (it ends near y 440), left of the trainer memory's hint; in Event Battle under the three choices
constexpr float kX = 20.0f, kWidth = 600.0f, kBottom = 476.0f;
constexpr float kSize = 13.0f, kLine = 15.0f, kPad = 5.0f;
constexpr int kEventLines = 2;
constexpr double kPageSeconds = 3.0;

std::string Format(const char* id, const char* name, int a, int b, const char* text) {
    char out[512];
    const char* format = Str(id); // (port.csv's strings keep their parameters in the English order)
    if (text != nullptr) {
        snprintf(out, sizeof out, format, name, a, text);
    } else {
        snprintf(out, sizeof out, format, name, a, b);
    }
    return out;
}

std::string Line(const PortEnhLevelNote& n) {
    switch (n.status) {
        case PORT_LEVEL_NOTE_CHANGED: return Format("PORT_LEVEL_ADJUST_CHANGED", n.name, n.from, n.level, nullptr);
        case PORT_LEVEL_NOTE_MIN: return Format("PORT_LEVEL_ADJUST_MIN", n.name, n.level, 0, nullptr);
        case PORT_LEVEL_NOTE_MOVES: {
            std::string moves;
            for (int i = 0; i < n.moveCount && i < 4; i++) {
                if (i > 0) moves += ", ";
                moves += Format("PORT_LEVEL_ADJUST_MOVE", n.moves[i], n.moveLevels[i], 0, nullptr);
            }
            return Format("PORT_LEVEL_ADJUST_MOVES", n.name, n.level, 0, moves.c_str());
        }
        default: return "";
    }
}

class LevelNotesWindow : public Ship::GuiWindow {
  public:
    LevelNotesWindow() : GuiWindow("gEnhancements.LevelNotesOverlay", "Level adjustment") {
    }

    void Draw() override {
        PortEnhLevelView v;
        PortEnhMemoryView memory;
        if (!Port_Enh_LevelAdjustmentEnabled() || !Port_Enh_LatestLevels(&v) || v.count <= 0) return;
        const bool hasMemory = Port_Enh_TrainerMemoryEnabled() && Port_Enh_LatestMemory(&memory);
        if (hasMemory && memory.open) return;
        const ImGuiViewport* vp = ImGui::GetMainViewport();
        const float W = vp->Size.x, H = vp->Size.y;
        if (W <= 0 || H <= 0) return;
        const float aspect = Port::AspectSetting() == 1 ? 16.0f / 9.0f : 4.0f / 3.0f;
        const float picW = std::min(W, H * aspect), scale = picW / aspect / 480.0f;
        const float x0 = vp->Pos.x + (W - 640.0f * scale) / 2, y0 = vp->Pos.y + (H - 480.0f * scale) / 2;
        ImDrawList* dl = ImGui::GetForegroundDrawList();
        ImFont* font = Port::CardFont(kSize * scale);
        if (font == nullptr) font = ImGui::GetFont();

        float width = kWidth;
        if (!v.event && hasMemory && memory.hint) {
            const char* hint = Str(PortOverlay::MemoryHintId(memory.hint)); // (its width depends on the language)
            width -= font->CalcTextSizeA(14.0f * scale, FLT_MAX, 0, hint).x / scale + 12.0f + 6.0f;
        }
        std::vector<std::string> lines;
        std::vector<bool> warning;
        int first = 0, last = std::min(v.count, 12);
        if (v.event && last > kEventLines) {
            const int pages = (last + kEventLines - 1) / kEventLines;
            first = (int)(ImGui::GetTime() / kPageSeconds) % pages * kEventLines;
            last = std::min(last, first + kEventLines);
        }
        for (int i = first; i < last; i++) {
            std::string text = Line(v.notes[i]);
            if (v.event) text = std::to_string(v.notes[i].player) + "P  " + text;
            const bool warn = v.notes[i].status != PORT_LEVEL_NOTE_CHANGED;
            // the pick screen's one note may take a second line
            const float room = (width - kPad * 2) * scale;
            const char* p = text.c_str();
            const char* end = p + text.size();
            if (!v.event && font->CalcTextSizeA(kSize * scale, FLT_MAX, 0, p).x > room) {
                const char* cut = font->CalcWordWrapPositionA(scale * kSize / font->FontSize, p, end, room);
                if (cut > p && cut < end) {
                    lines.emplace_back(p, cut);
                    warning.push_back(warn);
                    while (*cut == ' ') cut++;
                    p = cut;
                }
            }
            lines.emplace_back(p, end);
            warning.push_back(warn);
        }
        const float h = kPad * 2 + kLine * lines.size(), y = kBottom - h;
        dl->AddRectFilled(ImVec2(x0 + kX * scale, y0 + y * scale), ImVec2(x0 + (kX + width) * scale, y0 + kBottom * scale),
                          Rgba(0, 0, 0, 0xC0), 4.0f * scale);
        for (size_t i = 0; i < lines.size(); i++) {
            PortOverlay::Text(dl, font, x0 + (kX + kPad) * scale, y0 + (y + kPad + kLine * i) * scale, kSize * scale,
                              (width - kPad * 2) * scale, lines[i].c_str(),
                              warning[i] ? Rgba(0xFF, 0xD0, 0x40, 0xFF) : Rgba(0xFF, 0xFF, 0xFF, 0xFF));
        }
    }

  protected:
    void DrawElement() override {
    }
    void UpdateElement() override {
    }
};

} // namespace

void PortOverlay::InstallLevelNotes(void* gui) {
    auto w = std::make_shared<LevelNotesWindow>();
    static_cast<Ship::Gui*>(gui)->AddGuiWindow(w);
    w->Show();
}
