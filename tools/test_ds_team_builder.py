#!/usr/bin/env python3
"""Checks the cup recommendation of the lower screen (TeamBuilder.java) with small made-up cups. Needs a JDK."""
import subprocess
import tempfile
import unittest
from pathlib import Path

from test_ds_team_helper import JAVA, NAMES, chart_rows

MAIN = """
package com.teamhippodrome.stadion;
final class TeamBuilderTest {
    static final int %(names)s;
    static final DexIndex dex = new DexIndex();
    // type, value, accuracy: none, then a move of power 80 per type, a fixed damage and one that rarely hits
    static final int[][] MOVES = new int[18][];
    static int failed;
    static void check(String what, boolean ok) {
        if (!ok) { failed++; System.out.println("FAILED: " + what); }
    }
    static TeamBuilder.Mon mon(int species, int level, int type, int... moves) {
        TeamBuilder.Mon m = new TeamBuilder.Mon();
        m.species = species; m.level = level; m.type1 = m.type2 = type; m.moves = moves;
        TeamBuilder.average(m, new int[]{80, 80, 80, 80, 80});
        return m;
    }
    static TeamBuilder.Mon[][] cup(int... types) { // one trainer per type
        TeamBuilder.Mon[][] foes = new TeamBuilder.Mon[types.length][6];
        for (int t = 0; t < types.length; t++) for (int i = 0; i < 6; i++) foes[t][i] = mon(100 + i, 50, types[t]);
        return foes;
    }
    static TeamBuilder.Team build(TeamBuilder.Mon[] mons, TeamBuilder.Mon[][] foes, int cap, int... without) {
        boolean[] allowed = new boolean[mons.length];
        java.util.Arrays.fill(allowed, true);
        for (int i : without) allowed[i] = false;
        return new TeamBuilder(dex, MOVES, mons, foes, cap, false).build(allowed);
    }
    static boolean has(TeamBuilder.Team t, int member) {
        for (int m : t.members) if (m == member) return true;
        return false;
    }
    public static void main(String[] args) {
        for (int[] row : dex.chart) java.util.Arrays.fill(row, 10);
        int[][] rows = {%(rows)s};
        for (int[] r : rows) dex.chart[r[0]][r[1]] = r[2];
        MOVES[0] = new int[]{0, 0, 0};
        for (int t = 0; t < 15; t++) MOVES[t + 1] = new int[]{t, 80, 255};
        MOVES[16] = new int[]{NORMAL, -1, 255};
        MOVES[17] = new int[]{WATER, 80, 20};

        // One of each type with its own move, against a Fire, a Water and a Ground trainer.
        TeamBuilder.Mon[] types = new TeamBuilder.Mon[15];
        for (int t = 0; t < 15; t++) types[t] = mon(t + 1, 50, t, t + 1);
        TeamBuilder.Team team = build(types, cup(FIRE, WATER, GROUND), 155);
        check("six members", team.members.length == 6);
        check("Water is in", has(team, WATER));
        check("Grass or Electric is in", has(team, GRASS) || has(team, ELECTRIC));
        check("strong against all", team.trainers[0] > TeamBuilder.STRONG && team.trainers[1] > TeamBuilder.STRONG
                && team.trainers[2] > TeamBuilder.STRONG);
        int uses = 0;
        for (int u : team.uses) uses += u;
        check("three used per trainer", uses == 9);
        check("the most used first", team.uses[0] >= team.uses[5]);
        check("its best move", team.bestMoves[0] == team.members[0] + 1 && team.bestMoves[1] == 0);
        check("left out on request", !has(build(types, cup(FIRE, WATER, GROUND), 155, WATER), WATER));

        // One of each species, and the better of two.
        TeamBuilder.Mon[] twice = java.util.Arrays.copyOf(types, 17);
        twice[15] = mon(WATER + 1, 50, WATER, 17);
        twice[16] = mon(WATER + 1, 55, WATER, WATER + 1);
        team = build(twice, cup(FIRE), 155);
        check("the stronger one only", has(team, 16) && !has(team, 15) && !has(team, WATER));

        // Level totals: at most one 55 beside two 50, and none when every three is too much.
        TeamBuilder.Mon[] levels = new TeamBuilder.Mon[12];
        for (int i = 0; i < 12; i++) levels[i] = mon(i + 1, i < 6 ? 30 : 25, NORMAL, 1);
        team = build(levels, cup(NORMAL), 80);
        check("a legal three", team != null);
        int light = 0;
        for (int m : team.members) if (levels[m].level == 25) light++;
        check("enough low levels", light >= 2);
        for (TeamBuilder.Mon m : levels) m.level = 30;
        check("no legal three", build(levels, cup(NORMAL), 80) == null);
        check("no total, no limit", build(levels, cup(NORMAL), 0) != null);

        // Few or useless candidates.
        check("three are enough", build(java.util.Arrays.copyOf(types, 3), cup(FIRE), 0).members.length == 3);
        check("two are not", build(java.util.Arrays.copyOf(types, 2), cup(FIRE), 0) == null);
        check("no trainers", build(types, new TeamBuilder.Mon[0][], 0) == null);
        TeamBuilder.Mon[] harmless = {mon(1, 50, NORMAL), mon(2, 50, NORMAL), mon(3, 50, NORMAL)};
        team = build(harmless, cup(ROCK), 0);
        check("no damaging move", team.trainers[0] == 0 && team.bestMoves[0] == 0);
        TeamBuilder.Mon[] toss = {mon(1, 50, NORMAL, 16), mon(2, 50, NORMAL, 16), mon(3, 50, NORMAL, 16)};
        check("fixed damage ignores types", build(toss, cup(GHOST), 0).trainers[0] > 0);

        // The castle: opponents rise to the highest level, so one high level among low ones does not help.
        TeamBuilder.Mon[] castle = new TeamBuilder.Mon[7];
        for (int i = 0; i < 7; i++) castle[i] = mon(i + 1, i < 6 ? 50 : 100, NORMAL, 1);
        boolean[] every = {true, true, true, true, true, true, true};
        team = new TeamBuilder.Castle(dex, MOVES, castle, cup(NORMAL, NORMAL)).build(every);
        check("no level 100 beside level 50", team.members.length == 6 && !has(team, 6));
        for (int i = 0; i < 6; i++) castle[i] = mon(i + 1, i < 3 ? 100 : 50, NORMAL, 1);
        every[6] = false;
        team = new TeamBuilder.Castle(dex, MOVES, castle, cup(NORMAL, NORMAL)).build(every);
        check("six before three", team != null && team.members.length == 6);
        for (TeamBuilder.Mon m : castle) m.level = 20;
        check("low levels too", new TeamBuilder.Castle(dex, MOVES, castle, cup(NORMAL)).build(every) != null);

        // Mewtwo: all six count, one after the other.
        TeamBuilder.Mon[][] one = {{mon(150, 70, PSYCHIC)}};
        boolean[] all = new boolean[15];
        java.util.Arrays.fill(all, true);
        TeamBuilder six = new TeamBuilder(dex, MOVES, types, one, 0, true);
        team = six.build(all);
        check("all six against one", team.members.length == 6 && team.uses[5] == 1 && has(team, BUG));
        for (int i = 0; i < 6; i++) all[team.members[i]] = i < 3;
        for (int i = 0; i < 15; i++) if (!has(team, i)) all[i] = false;
        check("six beat three", six.build(all).trainers[0] < team.trainers[0]);
        System.exit(failed);
    }
}
"""


class TeamBuilder(unittest.TestCase):
    def test_recommendation(self):
        names = ", ".join(f"{name}={i}" for i, name in enumerate(NAMES))
        with tempfile.TemporaryDirectory() as tmp:
            main = Path(tmp) / "TeamBuilderTest.java"
            main.write_text(MAIN % {"names": names, "rows": chart_rows()}, encoding="utf-8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", tmp, main, JAVA / "DexIndex.java",
                            JAVA / "TeamBuilder.java"], check=True, capture_output=True)
            run = subprocess.run(["java", "-cp", tmp, "com.teamhippodrome.stadion.TeamBuilderTest"],
                                 capture_output=True, text=True)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)


if __name__ == "__main__":
    unittest.main()
