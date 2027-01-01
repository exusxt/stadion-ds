#!/usr/bin/env python3
"""Checks the touch controller's layouts (PadKeys.java) and the split screen (SplitPlan.java). Needs a JDK."""
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/teamhippodrome/stadion"

MAIN = """
package com.teamhippodrome.stadion;
final class TouchTest {
    static int failed;
    static void check(String what, boolean ok) { if (!ok) { failed++; System.out.println(what); } }

    // Every button is hit at its centre and only it, and all are there.
    static void layout(String name, int all, PadKeys... halves) {
        int seen = 0;
        for (PadKeys k : halves) {
            for (PadKeys.Bar b : k.bars) { check(name + " " + b.label, k.at(b.x + b.w / 2f, b.y + b.h / 2f) == b.button); seen |= b.button;
                check(name + " inside", b.x >= 0 && b.y >= 0 && b.x + b.w <= k.width && b.y + b.h <= k.height); }
            for (PadKeys.Round b : k.rounds) { check(name + " " + b.label, k.at(b.x, b.y) == b.button); seen |= b.button;
                check(name + " inside", b.x - b.r >= 0 && b.y - b.r >= 0 && b.x + b.r <= k.width && b.y + b.r <= k.height); }
            for (PadKeys.Cross c : new PadKeys.Cross[]{k.dpad, k.c}) {
                if (c == null) continue;
                int[][] to = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
                for (int i = 0; i < 4; i++) {
                    // the whole button as it is drawn: no other button (or the stick) takes a part of it
                    for (int part = 0; part < 9; part++) {
                        float x = c.x + to[i][0] * c.offset + (part % 3 - 1) * c.size * .3f, y = c.y + to[i][1] * c.offset + (part / 3 - 1) * c.size * .3f;
                        check(name + " cross " + i + "." + part, (k.at(x, y) & c.buttons[i]) != 0);
                        k.clear(); k.down(0, x, y);
                        check(name + " stick over cross", !k.stickHeld());
                        k.clear();
                    }
                    check(name + " straight", k.at(c.x + to[i][0] * c.offset, c.y + to[i][1] * c.offset) == c.buttons[i]);
                    seen |= c.buttons[i];
                }
                int reach = c.offset + c.size / 2;
                check(name + " inside", c.x >= reach && c.y >= reach && c.x + reach <= k.width && c.y + reach <= k.height);
            }
            if (k.stickR == 0) continue;
            check(name + " stick inside", k.stickX >= k.stickR && k.stickY >= k.stickR && k.stickX + k.stickR <= k.width && k.stickY + k.stickR <= k.height);
            k.down(3, k.stickX, k.stickY);
            check(name + " rest", k.stickHeld() && k.x() == 0 && k.y() == 0);
            k.move(3, k.stickX + 5000, k.stickY);
            check(name + " right", k.x() == 80 && k.y() == 0 && k.buttons() == 0);
            k.move(3, k.stickX, k.stickY - k.stickR);
            check(name + " up", k.x() == 0 && k.y() == 80);
            k.up(3);
            check(name + " released", !k.stickHeld() && k.y() == 0);
        }
        check(name + " complete", seen == all);
    }

    static void plan(String name, int w, int h, int left, int right, int edge) {
        for (int wide = 0; wide < 2; wide++) {
            int rx = wide == 1 ? 16 : 4, ry = wide == 1 ? 9 : 3;
            SplitPlan p = new SplitPlan(w, h, rx, ry, left, right, edge);
            int gw = p.game[2] - p.game[0], gh = p.game[3] - p.game[1];
            System.err.println(name + (wide == 1 ? " 16:9" : " 4:3") + "  game " + gw + "x" + gh + (p.beside ? " beside" : " below"));
            check(name + " shape", Math.abs(gw * ry - gh * rx) <= rx);
            check(name + " size", gw * 10 >= w * 4);
            int[][] all = {p.game, p.panel, p.left, p.right};
            for (int i = 0; i < 4; i++) {
                check(name + " on screen " + i, all[i][0] >= 0 && all[i][1] >= 0 && all[i][2] <= w && all[i][3] <= h);
                check(name + " clear of the edge " + i, all[i][0] >= left && all[i][2] <= w - right);
                for (int j = 0; j < i; j++)
                    check(name + " overlap " + i + j, all[i][0] >= all[j][2] || all[j][0] >= all[i][2] || all[i][1] >= all[j][3] || all[j][1] >= all[i][3]);
            }
            int[] before = p.game.clone();
            p.shift(5, 7);
            check(name + " shifted", p.game[0] == before[0] + 5 && p.game[1] == before[1] + 7 && p.game[2] == before[2] + 5 && p.game[3] == before[3] + 7);
            int pw = p.panel[2] - p.panel[0], ph = p.panel[3] - p.panel[1];
            check(name + " panel", Math.abs(pw * 3 - ph * 4) <= 4);
            PadKeys k = p.beside ? PadKeys.leftBeside() : PadKeys.leftBelow();
            float scale = Math.min((p.left[2] - p.left[0]) / (float) k.width, (p.left[3] - p.left[1]) / (float) k.height);
            check(name + " stick " + scale * k.stickR * 2 / h, scale * k.stickR * 2 >= h * .2f);
            check(name + " height of the right half", (p.right[3] - p.right[1]) * 800 >= (p.right[2] - p.right[0]) * 435);
        }
    }

    public static void main(String[] args) {
        layout("full", 0xff3f, PadKeys.full());
        layout("beside", 0xff3f, PadKeys.leftBeside(), PadKeys.right());
        layout("below", 0xff3f, PadKeys.leftBelow(), PadKeys.right());
        layout("line", 0x1d000, PadKeys.line());
        layout("small", 0x1df00, PadKeys.small());
        for (int game : MiniText.GAMES) {
            int all = PadKeys.START | (game == MiniText.CLEFAIRY ? 0xf00 : game == MiniText.EKANS ? PadKeys.LEFT | PadKeys.RIGHT
                    : game == MiniText.SANDSHREW ? PadKeys.L | PadKeys.R : game == MiniText.DYNAMO ? PadKeys.A | PadKeys.B
                    : game == MiniText.RATTATA ? PadKeys.A | PadKeys.UP : PadKeys.A);
            layout("mini " + game, all, PadKeys.mini(game, PadKeys.MINI_BOTH));
            for (int half : new int[]{PadKeys.MINI_BESIDE, PadKeys.MINI_BELOW})
                layout("mini " + game + "." + half, all, PadKeys.mini(game, half), PadKeys.mini(game, PadKeys.MINI_RIGHT));
            boolean stick = PadKeys.mini(game, PadKeys.MINI_BOTH).stickR > 0;
            check("stick of " + game, stick == (game == MiniText.SUSHI || game == MiniText.EKANS));
            check("signs of " + game, java.util.Arrays.asList(MiniText.keys(game)).contains("") == stick);
        }
        java.util.Locale.setDefault(java.util.Locale.GERMANY);
        check("records", MiniText.record(MiniText.RATTATA, 1234).equals("12,34 s") && MiniText.record(MiniText.SUSHI, 1450).equals("¥1450")
                && MiniText.record(MiniText.CLEFAIRY, 8).equals("8") && MiniText.record(MiniText.METAPOD, 40).equals("40 %")
                && MiniText.record(MiniText.EKANS, 21).equals("21"));
        check("joined", MiniText.join("Aボタンで 寿司を食べよう。").equals("Aボタンで寿司を食べよう。")
                && MiniText.join("A버튼을 눌러  먹자 ").equals("A버튼을 눌러 먹자"));
        PadKeys k = PadKeys.full();
        k.down(0, k.stickX, k.stickY);
        k.down(1, 700, 492);
        k.down(2, 545, 440);
        check("stick, A and B", k.stickHeld() && k.buttons() == (PadKeys.A | PadKeys.B));
        k.up(1);
        check("B stays", k.buttons() == PadKeys.B);
        k.move(0, 700, 492);
        check("the stick's finger presses nothing", k.buttons() == PadKeys.B);
        k.clear();
        check("cleared", k.buttons() == 0 && !k.stickHeld());
        k.down(0, k.dpad.x + 50, k.dpad.y - 50);
        check("diagonal", k.buttons() == (PadKeys.UP | PadKeys.RIGHT));
        plan("1920x1080", 1920, 1080, 0, 0, 0);
        plan("phone 2688x1216", 2688, 1216, 36, 36, 24);
        plan("phone 2400x1080, hole left", 2400, 1080, 110, 30, 20);
        plan("phone 3120x1440, hole right", 3120, 1440, 42, 130, 28);
        plan("phone 2520x1080", 2520, 1080, 30, 30, 20);
        plan("handheld 1280x720", 1280, 720, 0, 0, 0);
        plan("tablet 2560x1600", 2560, 1600, 0, 0, 0);
        plan("tablet 2048x1536", 2048, 1536, 0, 0, 0);
        plan("foldable 2208x1840", 2208, 1840, 0, 0, 0);
        System.exit(failed == 0 ? 0 : 1);
    }
}
"""


class TouchTest(unittest.TestCase):
    def test_touch(self):
        with tempfile.TemporaryDirectory() as folder:
            main = Path(folder, "TouchTest.java")
            main.write_text(MAIN, encoding="utf-8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", folder, str(main),
                            str(JAVA / "PadKeys.java"), str(JAVA / "SplitPlan.java"), str(JAVA / "MiniText.java")], check=True)
            run = subprocess.run(["java", "-cp", folder, "com.teamhippodrome.stadion.TouchTest"],
                                 capture_output=True, text=True)
            print(run.stderr, end="")
            self.assertEqual(run.returncode, 0, run.stdout)


if __name__ == "__main__":
    unittest.main()
