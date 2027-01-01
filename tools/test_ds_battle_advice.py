#!/usr/bin/env python3
"""Checks the lower screen's battle advice (BattleAdvice.java with Duel.java) in made-up situations. Needs a JDK."""
import subprocess
import tempfile
import unittest
from pathlib import Path

from test_ds_team_helper import JAVA, NAMES, chart_rows

MAIN = """
package com.teamhippodrome.stadion;
import java.util.Arrays;
final class BattleAdviceTest {
    static final int %(names)s;
    static final DexIndex dex = new DexIndex();
    static int failed;
    static final int[] SLAM = Duel.move(163, NORMAL, 70, 255, 0), SURF = Duel.move(57, WATER, 95, 255, 0), BOLT = Duel.move(85, ELECTRIC, 95, 255, 0),
        FLAME = Duel.move(53, FIRE, 95, 255, 0), LEAF = Duel.move(75, GRASS, 55, 255, 0), HYPER = Duel.move(63, NORMAL, 150, 230, 0x50),
        QUICK = Duel.move(98, NORMAL, 40, 255, 0), SPORE = Duel.move(147, GRASS, 0, 255, 0x20), BOOM = Duel.move(153, NORMAL, 170, 255, 0x07),
        DREAM = Duel.move(138, PSYCHIC, 100, 255, 0x08), RECOVER = Duel.move(105, NORMAL, 0, 255, 0x38), EDGE = Duel.move(38, NORMAL, 100, 255, 0x30),
        WEAK = Duel.move(33, NORMAL, 35, 242, 0), SPLASH = Duel.move(150, NORMAL, 0, 255, 0x55), WAVE = Duel.move(86, ELECTRIC, 0, 255, 0x43),
        DIG = Duel.move(91, GROUND, 100, 255, 0x27), TOXIC = Duel.move(92, POISON, 0, 216, 0x42), BLAST = Duel.move(126, FIRE, 95, 128, 0),
        DANCE = Duel.move(14, NORMAL, 0, 255, 0x32), MIND = Duel.move(94, PSYCHIC, 90, 255, 0), BEAM = Duel.move(58, ICE, 95, 255, 0);

    static Duel.Now mon(int species, int type, int speed, int[]... moves) {
        Duel.Now n = new Duel.Now();
        Duel.Fighter f = n.f = new Duel.Fighter();
        f.species = species; f.level = 50; f.type1 = f.type2 = type; f.baseSpeed = 80; f.moves = moves;
        f.stats = new int[]{160, 100, 100, speed, 100};
        n.hp = 160;
        n.pp = new int[moves.length];
        Arrays.fill(n.pp, 10);
        return n;
    }
    static Duel.Position at(Duel.Now[] own, Duel.Now... foe) {
        Duel.Position p = new Duel.Position();
        p.own = own;
        p.foe = foe;
        return p;
    }
    static Duel.Now[] team(Duel.Now... own) { return own; }
    static BattleAdvice.Advice advice;
    static int find(Duel.Position p) {
        Duel d = new Duel(dex, new Duel.Rules());
        d.position(p);
        advice = BattleAdvice.find(d, d.options(), Duel.SWITCH);
        return advice.best < 0 ? -2 : advice.options[advice.best];
    }
    static void is(String what, Duel.Position p, int... wanted) {
        int got = find(p);
        for (int w : wanted) if (w == got) return;
        failed++;
        System.out.println(what + ": " + got + ", expected " + Arrays.toString(wanted) + " " + Arrays.toString(advice.options) + " " + Arrays.toString(advice.values));
    }
    static boolean offered(int option) { return Arrays.stream(advice.options).anyMatch(o -> o == option); }
    static void not(String what, int option) {
        if (!offered(option)) return;
        failed++;
        System.out.println(what);
    }
    static final int S = Duel.SWITCH;

    public static void main(String[] args) {
        for (int[] row : dex.chart) Arrays.fill(row, 10);
        int[][] rows = {%(rows)s};
        for (int[] r : rows) dex.chart[r[0]][r[1]] = r[2];
        Duel.Position p;
        Duel.Now a, b, c;

        is("the strong type", at(team(mon(1, WATER, 100, SLAM, SURF)), mon(2, FIRE, 90, FLAME)), 1);
        is("no effect", at(team(mon(1, NORMAL, 100, SLAM, LEAF)), mon(2, GHOST, 90, WEAK)), 1);

        // A sure knockout beats a stronger move that misses or has to rest.
        b = mon(2, NORMAL, 110, SLAM); b.hp = 25;
        is("the sure knockout", at(team(mon(1, NORMAL, 120, HYPER, SLAM)), b, mon(3, NORMAL, 110, SLAM)), 1);
        // Before the opponent's knockout: only the move that goes first
        a = mon(1, NORMAL, 50, SLAM, QUICK); a.hp = 20;
        b = mon(2, NORMAL, 100, SLAM); b.hp = 15;
        is("first strike", at(team(a), b), 1);

        // PP and Disable
        a = mon(1, WATER, 100, SLAM, SURF); a.pp[1] = 0;
        is("out of PP", at(team(a), mon(2, FIRE, 90, FLAME)), 0);
        a = mon(1, WATER, 100, SLAM, SURF); a.disabled = 1;
        is("disabled", at(team(a), mon(2, FIRE, 90, FLAME)), 0);
        a = mon(1, NORMAL, 100, SLAM); a.pp[0] = 0;
        is("Struggle", at(team(a), mon(2, NORMAL, 90, SLAM)), Duel.WAIT);

        // Status
        b = mon(2, NORMAL, 90, SLAM);
        is("put it to sleep", at(team(mon(1, NORMAL, 100, SLAM, SPORE)), b), 1);
        b = mon(2, NORMAL, 90, SLAM); b.status = Duel.ASLEEP;
        is("it sleeps already", at(team(mon(1, NORMAL, 100, SLAM, SPORE)), b), 0);
        is("Dream Eater", at(team(mon(1, PSYCHIC, 100, WEAK, DREAM)), b), 1);
        b = mon(2, NORMAL, 90, SLAM);
        is("no Dream Eater when awake", at(team(mon(1, PSYCHIC, 100, WEAK, DREAM)), b), 0);
        b = mon(2, NORMAL, 90, SLAM); b.status = Duel.PARALYZED;
        is("paralyzed already", at(team(mon(1, NORMAL, 100, SLAM, WAVE)), b), 0);
        b = mon(2, NORMAL, 90, SLAM); b.substitute = 41;
        is("no status through a doll", at(team(mon(1, NORMAL, 100, SLAM, SPORE)), b), 0);
        a = mon(1, NORMAL, 100, SLAM); a.status = Duel.ASLEEP;
        is("asleep: wait or switch only", at(team(a), mon(2, NORMAL, 90, WEAK)), Duel.WAIT);

        // Own health
        a = mon(1, NORMAL, 100, SLAM, RECOVER); a.hp = 20;
        is("heal", at(team(a), mon(2, NORMAL, 90, WEAK)), 1);
        a = mon(1, NORMAL, 100, EDGE, SLAM); a.hp = 5;
        b = mon(2, NORMAL, 90, SLAM); b.hp = 30;
        is("no recoil at the end", at(team(a), b), 1);
        b = mon(2, NORMAL, 90, SLAM); b.hp = 30;
        is("no explosion without need", at(team(mon(1, NORMAL, 100, BOOM, SLAM)), b), 1);

        // As good as won: nothing that only saves a little health or does nothing
        b = mon(2, NORMAL, 50, WEAK);
        for (int hp : new int[]{160, 150, 140, 120}) {
            a = mon(1, NORMAL, 120, SLAM, RECOVER); a.hp = hp;
            is("no healing with " + hp + " of 160 HP", at(team(a, mon(3, NORMAL, 100, SLAM)), b), 0);
        }
        b = mon(2, NORMAL, 50, WEAK); b.status = Duel.BURNED;
        is("no status move on one that has a status", at(team(mon(1, NORMAL, 120, SPORE, WAVE, SLAM)), b), 2);
        not("a status move is offered although it has a status", 0);
        is("no Thunder Wave on Ground", at(team(mon(1, NORMAL, 120, WAVE, SLAM)), mon(2, GROUND, 50, WEAK)), 1);
        not("Thunder Wave is offered against Ground", 0);
        is("no Toxic on Poison", at(team(mon(1, NORMAL, 120, TOXIC, SLAM)), mon(2, POISON, 50, WEAK)), 1);
        not("Toxic is offered against Poison", 0);
        a = mon(1, NORMAL, 120, DANCE, SLAM); a.stages[1] = 6;
        is("no raising beyond the limit", at(team(a), b), 1);
        a = mon(1, PSYCHIC, 130, MIND, BEAM, RECOVER); a.hp = 150;
        is("the stronger attack when it hardly matters", at(team(a, mon(3, NORMAL, 100, SLAM)), mon(2, PSYCHIC, 33, WEAK)), 1);

        // Charging and recharging opponents
        b = mon(2, GROUND, 90, DIG); b.charging = DIG;
        find(at(team(mon(1, WATER, 100, SURF, RECOVER)), b)); // (only that it can be calculated)
        b = mon(2, NORMAL, 90, HYPER); b.recharging = true;
        a = mon(1, NORMAL, 100, SLAM, SPORE);
        is("a free turn", at(team(a), b), 0, 1);

        // Switching
        a = mon(1, WATER, 100, SLAM);
        c = mon(3, GRASS, 100, LEAF, SLAM);
        b = mon(2, WATER, 110, SURF);
        is("stay in an even matchup", at(team(mon(1, WATER, 100, SLAM), mon(3, NORMAL, 100, SLAM)), b), 0);
        // (Fire is still needed: against the last one it would be given up for a little damage)
        p = at(team(mon(1, FIRE, 90, FLAME), mon(3, ELECTRIC, 120, BOLT)), b);
        p.hidden = new Duel.Fighter[]{mon(5, GRASS, 95, LEAF, SLAM).f};
        p.hiddenCount = 1;
        is("out of a hopeless one", p, S + 1);
        p.trapped = true;
        is("held: a switch is still possible", p, S + 1);
        is("to the immune one", at(team(mon(1, WATER, 90, SURF), mon(3, GROUND, 120, DIG, SLAM)), mon(2, ELECTRIC, 110, BOLT)), S + 1);
        Duel.Now hurt = mon(3, ELECTRIC, 90, BOLT); hurt.hp = 20;
        is("not to one that falls at once", at(team(mon(1, NORMAL, 90, SLAM), hurt), b), 0);
        Duel.Now gone = mon(3, ELECTRIC, 120, BOLT); gone.hp = 0;
        is("never to a fainted one", at(team(mon(1, FIRE, 90, FLAME), gone), b), 0);
        b = mon(2, WATER, 110, SURF); b.hp = 10;
        is("finish it first", at(team(mon(1, FIRE, 120, FLAME), mon(3, ELECTRIC, 120, BOLT)), b), 0);
        gone = mon(1, NORMAL, 100, SLAM); gone.hp = 0;
        p = at(team(gone, mon(3, FIRE, 90, FLAME), mon(4, ELECTRIC, 120, BOLT)), mon(2, WATER, 110, SURF));
        p.replacing = true;
        is("who follows a fainted one", p, S + 2);
        // Both fell at once: judged by those the opponent may still have
        b = mon(2, NORMAL, 100, SLAM); b.hp = 0;
        p = at(team(gone, mon(3, FIRE, 90, FLAME), mon(4, ELECTRIC, 120, BOLT)), b, mon(5, WATER, 110, SURF));
        p.replacing = true;
        is("both fell, a known one is left", p, S + 2);
        p = at(team(gone, mon(3, FIRE, 90, FLAME), mon(4, ELECTRIC, 120, BOLT)), b);
        p.replacing = true;
        p.hidden = new Duel.Fighter[]{mon(5, WATER, 110, SURF).f, mon(6, WATER, 90, SURF).f};
        p.hiddenCount = 1;
        is("both fell, only hidden ones are left", p, S + 2);

        // Once it has switched, the same situation does not send it back.
        Duel.Now x = mon(1, NORMAL, 100, SLAM), y = mon(3, NORMAL, 100, SLAM);
        x.stages[1] = -2;
        p = at(team(x, y), mon(2, NORMAL, 105, SLAM));
        int first = find(p);
        if (first >= S) {
            x.stages[1] = 0;
            p.active = first - S;
            y.hp -= 50;
            is("no way back", p, 0);
        }
        // Opponents that were not out yet, and the same advice each time
        p = at(team(mon(1, WATER, 100, SLAM, SURF), mon(3, GRASS, 100, LEAF)), mon(2, FIRE, 90, FLAME));
        p.hidden = new Duel.Fighter[]{mon(4, GRASS, 90, LEAF).f, mon(5, ROCK, 50, SLAM).f, mon(6, FIRE, 90, FLAME).f};
        p.hiddenCount = 2;
        is("with hidden ones", p, 1);
        double[] once = advice.values;
        find(p);
        if (!Arrays.equals(once, advice.values)) { failed++; System.out.println("not the same again"); }
        System.exit(failed);
    }
}
"""


class BattleAdvice(unittest.TestCase):
    def test_situations(self):
        names = ", ".join(f"{name}={i}" for i, name in enumerate(NAMES))
        with tempfile.TemporaryDirectory() as tmp:
            main = Path(tmp) / "BattleAdviceTest.java"
            main.write_text(MAIN % {"names": names, "rows": chart_rows()}, encoding="utf-8")
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", tmp, main, JAVA / "DexIndex.java", JAVA / "Duel.java",
                            JAVA / "BattleAdvice.java"], check=True, capture_output=True)
            run = subprocess.run(["java", "-cp", tmp, "com.teamhippodrome.stadion.BattleAdviceTest"],
                                 capture_output=True, text=True)
        self.assertEqual(run.returncode, 0, run.stdout + run.stderr[-800:])


if __name__ == "__main__":
    unittest.main()
