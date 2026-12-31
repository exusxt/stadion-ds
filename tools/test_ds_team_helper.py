#!/usr/bin/env python3
"""Checks the lower screen's team helper (TeamHelper.java) against the game's own type chart. Needs a JDK."""
import re
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "android/app/src/main/java/com/teamhippodrome/stadion"
CHART = ROOT / "game/src/fragments/battle_engine/battle_engine_mechanics.c"
NAMES = "NORMAL FIGHTING FLYING POISON GROUND ROCK BUG GHOST FIRE WATER GRASS ELECTRIC PSYCHIC ICE DRAGON".split()
IDS = [0, 1, 2, 3, 4, 5, 7, 8, 20, 21, 22, 23, 24, 25, 26]

MAIN = """
package com.teamhippodrome.stadion;
final class TeamHelperTest {
    static final int %(names)s;
    static final DexIndex dex = new DexIndex();
    static int failed;
    static void check(String what, int got, int want) {
        if (got != want) { failed++; System.out.println(what + ": " + got + ", expected " + want); }
    }
    static void rate(String what, int[] moves, int a, int b, int x, int y, int attack, int defense, int move, int verdict) {
        TeamHelper.Matchup m = TeamHelper.rate(dex, moves, a, b, x, y);
        check(what + " attack", m.attack, attack);
        check(what + " defense", m.defense, defense);
        check(what + " move", m.move, move);
        check(what + " verdict", m.verdict, verdict);
    }
    static void advise(String what, int[] attack, int[] defense, int[] hp, int[] status, boolean raised, int want) {
        check(what, TeamHelper.advise(attack, defense, hp, new int[]{100, 100, 100}, status, 0, raised), want);
    }
    static TeamHelper.Matchup[][] table(int[][] verdicts) {
        TeamHelper.Matchup[][] t = new TeamHelper.Matchup[verdicts.length][verdicts[0].length];
        for (int i = 0; i < t.length; i++) for (int j = 0; j < t[i].length; j++) {
            t[i][j] = new TeamHelper.Matchup();
            t[i][j].verdict = verdicts[i][j];
        }
        return t;
    }
    public static void main(String[] args) {
        for (int[] row : dex.chart) java.util.Arrays.fill(row, 10);
        int[][] rows = {%(rows)s};
        for (int[] r : rows) dex.chart[r[0]][r[1]] = r[2];
        rate("Charizard - Ivysaur", new int[]{NORMAL, FIRE}, FIRE, FLYING, GRASS, POISON, 8, 4, 1, 1);
        rate("Blastoise - Ivysaur", new int[]{WATER, ICE}, WATER, WATER, GRASS, POISON, 8, 8, 1, 0);
        rate("Charizard - Wartortle", new int[]{FIRE, NORMAL}, FIRE, FLYING, WATER, WATER, 4, 8, 1, -1);
        rate("Electric - Gyarados", new int[]{ELECTRIC}, ELECTRIC, ELECTRIC, WATER, FLYING, 16, 4, 0, 1);
        rate("Electric - Ground", new int[]{ELECTRIC}, ELECTRIC, ELECTRIC, GROUND, GROUND, 0, 8, 0, -1);
        rate("Gen I: Ghost - Psychic", new int[]{GHOST}, GHOST, POISON, PSYCHIC, PSYCHIC, 0, 8, 0, -1);
        rate("Immune defender", new int[]{NORMAL}, FLYING, FLYING, GROUND, GROUND, 4, 0, 0, 1);
        rate("Both immune", new int[]{NORMAL}, NORMAL, NORMAL, GHOST, GHOST, 0, 0, 0, 0);
        rate("No damaging move", new int[]{}, WATER, WATER, NORMAL, NORMAL, 0, 4, -1, -1);
        int[] fifty = {50, 50, 50, 50, 50, 50};
        int[][] v = {{1,0,0,0}, {1,1,0,0}, {0,0,1,0}, {0,0,0,1}, {-1,-1,-1,-1}, {1,0,0,-1}};
        check("coverage", TeamHelper.suggest(table(v), fifty, 0), 2 | 4 | 8);
        check("cap allows 50 50 55", TeamHelper.suggest(table(v), new int[]{50, 55, 50, 50, 50, 50}, 155), 2 | 4 | 8);
        check("cap forbids 55 55 50", TeamHelper.suggest(table(v), new int[]{50, 55, 55, 50, 50, 50}, 155), 1 | 2 | 8);
        check("no legal three", TeamHelper.suggest(table(v), new int[]{60, 60, 60, 60, 60, 60}, 155), 0);
        check("lead", TeamHelper.lead(table(v), 2 | 4 | 8), 1);
        check("lead only among the three", TeamHelper.lead(table(v), 4 | 16 | 32), 2);
        check("no three, no lead", TeamHelper.lead(table(v), 0), -1);
        TeamHelper.Matchup[][] tie = table(new int[][]{{0}, {0}});
        tie[0][0].attack = 4; tie[0][0].defense = 4; tie[1][0].attack = 4; tie[1][0].defense = 3;
        check("lead on a tie", TeamHelper.lead(tie, 3), 1);
        int[] full = {100, 100, 100}, ok = {0, 0, 0};
        advise("strong reserve", new int[]{4, 8, 4}, new int[]{4, 4, 4}, full, ok, false, 1);
        advise("active already strong", new int[]{8, 16, 4}, new int[]{4, 2, 4}, full, ok, false, 0);
        advise("weak to even", new int[]{4, 4, 2}, new int[]{8, 4, 8}, full, ok, false, 1);
        advise("no good reserve", new int[]{4, 2, 0}, new int[]{8, 8, 4}, full, ok, false, 0);
        advise("fainted reserve", new int[]{4, 16, 8}, new int[]{4, 4, 4}, new int[]{100, 0, 100}, ok, false, 2);
        advise("only a fainted one is better", new int[]{4, 16, 4}, new int[]{4, 4, 4}, new int[]{100, 0, 100}, ok, false, 0);
        advise("reserve at a quarter HP", new int[]{4, 16, 4}, new int[]{4, 4, 4}, new int[]{100, 25, 100}, ok, false, 0);
        advise("reserve asleep", new int[]{4, 16, 4}, new int[]{4, 4, 4}, full, new int[]{0, 1, 0}, false, 0);
        advise("active frozen", new int[]{16, 4, 2}, new int[]{2, 4, 8}, full, new int[]{5, 0, 0}, false, 1);
        advise("active low, bad reserves", new int[]{8, 2, 2}, new int[]{4, 8, 8}, new int[]{10, 100, 100}, ok, false, 0);
        advise("raised stats keep an even one", new int[]{4, 8, 4}, new int[]{4, 4, 4}, full, ok, true, 0);
        advise("raised stats, weak", new int[]{4, 8, 4}, new int[]{8, 4, 4}, full, ok, true, 1);
        advise("better ratio", new int[]{4, 8, 16}, new int[]{8, 4, 4}, full, ok, false, 2);
        advise("fuller HP on a tie", new int[]{4, 8, 8}, new int[]{8, 4, 4}, new int[]{100, 60, 90}, ok, false, 2);
        advise("immune reserve", new int[]{4, 4, 8}, new int[]{4, 0, 4}, full, ok, false, 1);
        System.exit(failed);
    }
}
"""


def chart_rows():
    """The game's type chart as Java rows of attacker, defender and tenths."""
    source = CHART.read_text(encoding="utf-8")
    body = re.search(r"u8 sTypeEffects\[\] = \{(.*?)\};", source, re.S).group(1)
    data = [int(n, 0) for n in body.replace("\n", " ").split(",") if n.strip()]
    data = data[:data.index(0xFF)]
    return ",".join("{%d,%d,%d}" % (IDS.index(data[i]), IDS.index(data[i + 1]), data[i + 2])
                    for i in range(0, len(data), 3))


class TeamHelper(unittest.TestCase):
    def test_ratings(self):
        rows = chart_rows()
        names = ", ".join(f"{name}={i}" for i, name in enumerate(NAMES))
        with tempfile.TemporaryDirectory() as tmp:
            main = Path(tmp) / "TeamHelperTest.java"
            main.write_text(MAIN % {"names": names, "rows": rows}, encoding="utf-8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", tmp, main, JAVA / "DexIndex.java",
                            JAVA / "TeamHelper.java"], check=True, capture_output=True)
            run = subprocess.run(["java", "-cp", tmp, "com.teamhippodrome.stadion.TeamHelperTest"],
                                 capture_output=True, text=True)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)


if __name__ == "__main__":
    unittest.main()
