package com.teamhippodrome.stadion;

import java.util.Arrays;

// Chooses the moves of the created Pokémon for a cup, independent of Android: from all that a species can learn, the
// four that win the most calculated battles (Duel) against the opponents ahead.
final class TeamCreator {
    private static final int ATTACKS = 8, SAMPLE = 20, GAMES = 3;

    private final Duel duel;
    private final Duel.Fighter[] foes;
    private final boolean dealt;

    TeamCreator(DexIndex dex, Duel.Rules rules, Duel.Fighter[][] trainers, boolean dealt) {
        this.dealt = dealt;
        duel = new Duel(dex, rules);
        int n = 0;
        for (Duel.Fighter[] t : trainers) n += t.length;
        Duel.Fighter[] all = new Duel.Fighter[n];
        n = 0;
        for (Duel.Fighter[] t : trainers) for (Duel.Fighter f : t) all[n++] = f;
        foes = new Duel.Fighter[Math.min(n, SAMPLE)]; // spread over all trainers
        for (int i = 0; i < foes.length; i++) foes[i] = all[i * n / foes.length];
    }

    private double value(Duel.Fighter mon, int[][] moves) {
        mon.moves = moves;
        duel.seed(7);
        double sum = 0;
        for (Duel.Fighter foe : foes) sum += duel.alone(mon, foe, dealt ? 10 * GAMES : GAMES, true);
        return sum;
    }

    // Sets mon.moves, the most used ones first; none when nothing that it can learn is of any use.
    void choose(Duel.Fighter mon, int[][] known) {
        int[][] useful = useful(mon, known);
        int[][] best = {};
        double top = 0;
        while (best.length < 4) { // one after the other
            int[][] next = null;
            for (int[] m : useful) {
                if (has(best, m)) continue;
                int[][] with = Arrays.copyOf(best, best.length + 1);
                with[best.length] = m;
                double x = value(mon, with);
                if (next != null && x <= top) continue;
                top = x;
                next = with;
            }
            if (next == null) break;
            best = next;
        }
        for (int k = 0; k < best.length - 1; k++) { // then each once more, now that the others are there
            for (int[] m : useful) {
                if (has(best, m)) continue;
                int[][] with = best.clone();
                with[k] = m;
                double x = value(mon, with);
                if (x <= top) continue;
                top = x;
                best = with;
            }
        }
        mon.moves = top > 0 ? best : new int[0][];
    }

    private static boolean has(int[][] moves, int[] m) {
        for (int[] x : moves) if (x == m) return true;
        return false;
    }

    // The attacks that do the most, one of each type and kind, and the best of each kind of other move
    private int[][] useful(Duel.Fighter mon, int[][] known) {
        int n = 0;
        int[][] out = new int[known.length][];
        double[] worth = new double[known.length];
        for (int[] m : known) {
            double x = 0;
            boolean attack = Duel.attacks(m);
            if (attack) for (Duel.Fighter foe : foes) x += duel.share(mon, foe, m);
            else x = Duel.sure(m);
            int same = -1;
            for (int i = 0; i < n; i++) if (Duel.kind(out[i]) == Duel.kind(m)) same = i;
            if (x <= 0 || same >= 0 && worth[same] >= x) continue;
            if (same < 0) same = n++;
            out[same] = m;
            worth[same] = x;
        }
        int attacks = 0;
        for (int i = 0; i < n; i++) if (Duel.attacks(out[i])) attacks++;
        for (; attacks > ATTACKS; attacks--) {
            int least = -1;
            for (int i = 0; i < n; i++) if (Duel.attacks(out[i]) && (least < 0 || worth[i] < worth[least])) least = i;
            out[least] = out[--n];
            worth[least] = worth[n];
        }
        return Arrays.copyOf(out, n);
    }
}
