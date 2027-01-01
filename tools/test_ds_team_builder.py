#!/usr/bin/env python3
"""Checks the cup recommendation of the lower screen (Duel.java, TeamBuilder.java, TeamCreator.java) with small made-up cups. Needs a JDK."""
import subprocess
import tempfile
import unittest
from pathlib import Path

from test_ds_team_helper import JAVA, NAMES, chart_rows

MAIN = """
package com.teamhippodrome.stadion;
import java.util.Arrays;
final class TeamBuilderTest {
    static final int %(names)s;
    static final DexIndex dex = new DexIndex();
    static final Duel.Rules RULES = new Duel.Rules();
    // power 80 per type, then moves as in the game's table: number, type, power, accuracy, effect
    static final int[][] HIT = new int[15][];
    static int failed;
    static void check(String what, boolean ok) {
        if (!ok) { failed++; System.out.println("FAILED: " + what); }
    }
    static Duel.Fighter mon(int species, int level, int type, int stat, int[]... moves) {
        Duel.Fighter m = new Duel.Fighter();
        m.species = species; m.level = level; m.type1 = m.type2 = type; m.moves = moves; m.baseSpeed = 80;
        m.stats = new int[]{2 * stat, stat, stat, stat, stat};
        return m;
    }
    static Duel.Fighter mon(int species, int level, int type, int[]... moves) { return mon(species, level, type, 2 * level, moves); }
    static Duel.Fighter[][] cup(int... types) { // one trainer per type
        Duel.Fighter[][] foes = new Duel.Fighter[types.length][6];
        for (int t = 0; t < types.length; t++) for (int i = 0; i < 6; i++) foes[t][i] = mon(100 + i, 50, types[t], HIT[types[t]]);
        return foes;
    }
    static TeamBuilder.Team build(Duel.Fighter[] mons, Duel.Fighter[][] foes, int cap, int... without) {
        boolean[] allowed = new boolean[mons.length];
        Arrays.fill(allowed, true);
        for (int i : without) allowed[i] = false;
        return new TeamBuilder(dex, RULES, mons, foes, cap, false).build(allowed);
    }
    static boolean has(TeamBuilder.Team t, int member) {
        for (int m : t.members) if (m == member) return true;
        return false;
    }
    static double duel(Duel.Rules rules, Duel.Fighter a, Duel.Fighter b) {
        Duel d = new Duel(dex, rules);
        d.seed(1);
        return d.alone(a, b, 2000, false);
    }
    static boolean about(double x, double want) { return Math.abs(x - want) < .06; }

    static void duels() {
        int[] hyper = Duel.move(63, NORMAL, 150, 255, 0x50), sleep = Duel.move(147, GRASS, 0, 255, 0x20),
              toss = Duel.move(69, FIGHTING, 1, 255, 0x29), fissure = Duel.move(90, GROUND, 1, 76, 0x26),
              wave = Duel.move(86, ELECTRIC, 0, 255, 0x43), recover = Duel.move(105, NORMAL, 0, 255, 0x38),
              boom = Duel.move(153, NORMAL, 170, 255, 0x07);
        Duel.Fighter a = mon(1, 50, NORMAL, HIT[NORMAL]), same = mon(2, 50, NORMAL, HIT[NORMAL]);
        check("equals", about(duel(RULES, a, same), .5));
        check("type advantage", duel(RULES, mon(1, 50, WATER, HIT[WATER]), mon(2, 50, FIRE, HIT[FIRE])) > .95);
        check("no effect", duel(RULES, a, mon(2, 50, GHOST, HIT[GHOST])) == 0);
        check("Seismic Toss hits all", duel(RULES, mon(1, 50, NORMAL, toss), mon(2, 50, GHOST)) == 1);
        check("sleep helps", duel(RULES, mon(1, 50, NORMAL, HIT[NORMAL], sleep), same) > .6);
        Duel.Rules seven = new Duel.Rules();
        seven.sleep = 7;
        check("longer sleep helps more", duel(seven, mon(1, 50, NORMAL, 80, HIT[NORMAL], sleep), same) >
                duel(RULES, mon(1, 50, NORMAL, 80, HIT[NORMAL], sleep), same) + .03);
        check("the faster one with a sure knockout", about(duel(RULES, mon(1, 50, GROUND, 101, fissure), mon(2, 50, NORMAL)), 1));
        check("the slower one never", duel(RULES, mon(1, 50, GROUND, 99, fissure), mon(2, 50, NORMAL, HIT[NORMAL])) == 0);
        check("Thunder Wave spares Ground", new Duel(dex, RULES).strongest(mon(1, 50, ELECTRIC, wave), a) == 0);
        check("healing outlasts", duel(RULES, mon(1, 50, NORMAL, 110, HIT[NORMAL], recover), same) > .6);
        check("fainting is no win", duel(RULES, mon(1, 50, NORMAL, boom), same) == 0);

        // Hyper Beam against two in a row: the pause after a knockout is a battle rule.
        Duel.Rules free = new Duel.Rules();
        free.rechargeOnKnockout = false;
        Duel.Fighter[] own = {mon(1, 50, NORMAL, 95, hyper), mon(3, 50, NORMAL, 95, hyper), mon(4, 50, NORMAL, 95, hyper)};
        Duel.Fighter[] foe = {mon(5, 50, NORMAL, HIT[NORMAL]), mon(6, 50, NORMAL, HIT[NORMAL]), mon(7, 50, NORMAL, HIT[NORMAL])};
        double[] with = new double[1], without = new double[1];
        new Duel(dex, RULES).pick(own, foe, 0, 200, with);
        new Duel(dex, free).pick(own, foe, 0, 200, without);
        check("no pause is better", without[0] > with[0]);

        // Three of six: within the level total, and the best start first.
        Duel.Fighter[] six = {mon(1, 55, WATER, HIT[WATER]), mon(2, 55, WATER, HIT[WATER]), mon(3, 50, NORMAL, HIT[NORMAL]),
            mon(4, 50, GRASS, HIT[GRASS]), mon(5, 50, WATER, HIT[WATER]), mon(6, 50, NORMAL)};
        double[] share = new double[1];
        int[] three = new Duel(dex, RULES).pick(six, cup(FIRE)[0], 155, 60, share);
        int total = 0;
        for (int i : three) total += six[i].level;
        check("a legal three", three.length == 3 && total <= 155);
        check("Water against Fire", six[three[0]].type1 == WATER && share[0] > .9);
        check("no legal three", new Duel(dex, RULES).pick(six, cup(FIRE)[0], 100, 10, share) == null);
    }

    static void created() {
        // Out of everything a Water type can learn: its own attack, one for Grass, and none that does nothing.
        int[] splash = Duel.move(150, NORMAL, 0, 255, 0x55), growl = Duel.move(45, NORMAL, 0, 255, 0x12),
              weak = Duel.move(145, WATER, 20, 255, 0x46);
        int[][] known = {splash, growl, weak, HIT[WATER], HIT[NORMAL], HIT[ICE], HIT[DRAGON]};
        Duel.Fighter mon = mon(1, 50, WATER);
        new TeamCreator(dex, RULES, cup(GRASS, FIRE, WATER), false).choose(mon, known);
        java.util.List<int[]> got = Arrays.asList(mon.moves);
        check("four moves at most", got.size() > 1 && got.size() <= 4);
        check("own type and against Grass", got.contains(HIT[WATER]) && got.contains(HIT[ICE]));
        check("no useless move", !got.contains(splash) && !got.contains(weak));
        Duel.Fighter useless = mon(2, 50, WATER);
        new TeamCreator(dex, RULES, cup(GRASS), false).choose(useless, new int[][]{splash});
        check("nothing to do", useless.moves.length == 0);
    }

    public static void main(String[] args) {
        for (int[] row : dex.chart) Arrays.fill(row, 10);
        int[][] rows = {%(rows)s};
        for (int[] r : rows) dex.chart[r[0]][r[1]] = r[2];
        for (int t = 0; t < 15; t++) HIT[t] = Duel.move(200 + t, t, 80, 255, 0);
        duels();
        created();

        // One of each type with its own move, against a Fire, a Water and a Ground trainer.
        Duel.Fighter[] types = new Duel.Fighter[15];
        for (int t = 0; t < 15; t++) types[t] = mon(t + 1, 50, t, HIT[t]);
        TeamBuilder.Team team = build(types, cup(FIRE, WATER, GROUND), 155);
        check("six members", team.members.length == 6);
        check("Water is in", has(team, WATER));
        check("Grass is in", has(team, GRASS));
        check("strong against Ground", team.trainers[2] > TeamBuilder.STRONG);
        int uses = 0;
        for (int u : team.uses) uses += u;
        check("three used per trainer", uses == 9);
        check("the most used first", team.uses[0] >= team.uses[5]);
        check("its best move", team.bestMoves[0] == 200 + team.members[0] && team.bestMoves[1] == 0);
        check("left out on request", !has(build(types, cup(FIRE, WATER, GROUND), 155, WATER), WATER));
        check("the same again", Arrays.equals(team.members, build(types, cup(FIRE, WATER, GROUND), 155).members));

        // One of each species, and the better of two.
        Duel.Fighter[] twice = Arrays.copyOf(types, 17);
        twice[15] = mon(WATER + 1, 50, WATER, Duel.move(1, WATER, 80, 50, 0));
        twice[16] = mon(WATER + 1, 55, WATER, HIT[WATER]);
        Duel.Fighter[][] strong = cup(FIRE); // (else both always win)
        for (Duel.Fighter f : strong[0]) f.stats = new int[]{400, 160, 160, 160, 160};
        team = build(twice, strong, 155);
        check("the stronger one only", has(team, 16) && !has(team, 15) && !has(team, WATER));

        // Level totals: at most one 30 beside two 25, and none when every three is too much.
        Duel.Fighter[] levels = new Duel.Fighter[12];
        for (int i = 0; i < 12; i++) levels[i] = mon(i + 1, i < 6 ? 30 : 25, NORMAL, HIT[NORMAL]);
        team = build(levels, cup(NORMAL), 80);
        check("a legal three", team != null);
        int light = 0;
        for (int m : team.members) if (levels[m].level == 25) light++;
        check("enough low levels", light >= 2);
        for (Duel.Fighter m : levels) m.level = 30;
        check("no legal three", build(levels, cup(NORMAL), 80) == null);
        check("no total, no limit", build(levels, cup(NORMAL), 0) != null);

        // Few or useless candidates.
        check("three are enough", build(Arrays.copyOf(types, 3), cup(FIRE), 0).members.length == 3);
        check("two are not", build(Arrays.copyOf(types, 2), cup(FIRE), 0) == null);
        check("no trainers", build(types, new Duel.Fighter[0][], 0) == null);
        Duel.Fighter[] harmless = {mon(1, 50, NORMAL), mon(2, 50, NORMAL), mon(3, 50, NORMAL)};
        team = build(harmless, cup(ROCK), 0);
        check("no damaging move", team.trainers[0] == 0 && team.bestMoves[0] == 0);

        // The castle: opponents rise to the highest level, so one high level among low ones does not help.
        Duel.Fighter[] castle = new Duel.Fighter[7];
        for (int i = 0; i < 7; i++) castle[i] = mon(i + 1, i < 6 ? 50 : 100, NORMAL, HIT[NORMAL]);
        boolean[] every = {true, true, true, true, true, true, true};
        team = new TeamBuilder.Castle(dex, RULES, castle, cup(NORMAL, NORMAL)).build(every);
        check("no level 100 beside level 50", team.members.length == 6 && !has(team, 6));
        for (int i = 0; i < 6; i++) castle[i] = mon(i + 1, i < 3 ? 100 : 50, NORMAL, HIT[NORMAL]);
        every[6] = false;
        team = new TeamBuilder.Castle(dex, RULES, castle, cup(NORMAL, NORMAL)).build(every);
        check("six before three", team != null && team.members.length == 6);
        for (Duel.Fighter m : castle) m.level = 20;
        check("low levels too", new TeamBuilder.Castle(dex, RULES, castle, cup(NORMAL)).build(every) != null);

        // Mewtwo: all six count, one after the other.
        Duel.Fighter[][] one = {{mon(150, 70, PSYCHIC, 200, HIT[PSYCHIC])}};
        one[0][0].stats[0] = 900;
        boolean[] all = new boolean[15];
        Arrays.fill(all, true);
        TeamBuilder six = new TeamBuilder(dex, RULES, types, one, 0, true);
        team = six.build(all);
        check("all six against one", team.members.length == 6 && team.uses[5] == 1 && has(team, BUG));
        for (int i = 0; i < 15; i++) all[i] = false;
        for (int i = 0; i < 3; i++) all[team.members[i]] = true;
        check("six beat three", six.build(all).trainers[0] <= team.trainers[0]);

        Thread.currentThread().interrupt();
        boolean ended = false;
        try { build(types, cup(FIRE), 0); }
        catch (java.util.concurrent.CancellationException late) { ended = true; }
        check("ends when nobody waits", ended);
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
                            JAVA / "TeamBuilder.java", JAVA / "TeamCreator.java", JAVA / "Duel.java", JAVA / "BattleAdvice.java"], check=True, capture_output=True)
            run = subprocess.run(["java", "-cp", tmp, "com.teamhippodrome.stadion.TeamBuilderTest"],
                                 capture_output=True, text=True)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr)


if __name__ == "__main__":
    unittest.main()
