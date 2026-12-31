package com.teamhippodrome.stadion;

import java.util.Arrays;

// Recommends six Pokémon for a cup, independent of Android. Every candidate fights every opponent in the battle
// calculation (Duel); the team is the one whose best three do well against each trainer in a row.
final class TeamBuilder {
    static final class Team {
        int[] members;                       // indices of the candidates, the most needed first
        int[] uses;                          // per member: the trainers it is one of the best three against
        int[] bestMoves;                     // per member: two moves, 0 for none
        double[] trainers;                   // how often the best three win, 0 to 1
        double value;
    }

    static final double STRONG = .65, CLOSE = .35; // of the battles won
    private static final int KEEP = 60, KEEP_LOW = 30;
    private static final int FIRST_LOOK = 8, CLOSER = 40; // fights of each pair
    private static final double BEST = .3, EVEN = .45;

    private final Duel duel;
    private final Duel.Fighter[] mons;
    private final Duel.Fighter[][] foes;
    private final int cap;
    private final boolean all;               // Mewtwo: all six fight, one after the other
    private final double[][][] score;        // [candidate][trainer][opponent]
    private final boolean[] closer;

    TeamBuilder(DexIndex dex, Duel.Rules rules, Duel.Fighter[] mons, Duel.Fighter[][] foes, int cap, boolean all) {
        this.mons = mons;
        this.foes = foes;
        this.cap = cap;
        this.all = all;
        duel = new Duel(dex, rules);
        score = new double[mons.length][foes.length][];
        closer = new boolean[mons.length];
        for (int i = 0; i < mons.length; i++) fight(i, FIRST_LOOK);
    }

    private void fight(int i, int games) {
        duel.seed(i + 1); // the same suggestion each time
        for (int t = 0; t < foes.length; t++) {
            double[] row = new double[foes[t].length];
            for (int f = 0; f < row.length; f++) row[f] = duel.alone(mons[i], foes[t][f], games, all);
            score[i][t] = row;
        }
    }

    // In the Gym Leader Castle the opponents rise to the level of the player's highest Pokémon, from 51 on. So a few
    // highest levels are tried, each only with Pokémon up to it.
    static final class Castle {
        private final Duel.Fighter[] mons;
        private final int[] tops = new int[4];
        private final TeamBuilder[] builders = new TeamBuilder[4];
        private int count;

        Castle(DexIndex dex, Duel.Rules rules, Duel.Fighter[] mons, Duel.Fighter[][] foes) {
            this.mons = mons;
            int n = mons.length;
            int[] levels = new int[n];
            for (int i = 0; i < n; i++) levels[i] = Math.max(50, mons[i].level);
            Arrays.sort(levels);
            for (int place : new int[] { 1, 6, 12, n + 1 }) { // and 50 in any case
                int top = place <= n ? levels[n - place] : 50;
                if (count > 0 && tops[count - 1] == top) continue;
                tops[count] = top;
                builders[count++] = new TeamBuilder(dex, rules, mons, top > 50 ? raised(foes, top) : foes, 0, false);
            }
        }

        double average(int i) { return builders[count - 1].average(i); }

        synchronized Team build(boolean[] allowed) {
            Team best = null;
            for (int k = 0; k < count; k++) {
                boolean[] fits = allowed.clone();
                for (int i = 0; i < fits.length; i++) fits[i] &= mons[i].level <= tops[k];
                Team team = builders[k].build(fits);
                if (team != null && (best == null || team.members.length > best.members.length ||
                                     team.members.length == best.members.length && team.value > best.value)) {
                    best = team;
                }
            }
            return best;
        }
    }

    private static Duel.Fighter[][] raised(Duel.Fighter[][] foes, int level) {
        Duel.Fighter[][] out = new Duel.Fighter[foes.length][];
        for (int t = 0; t < foes.length; t++) {
            out[t] = new Duel.Fighter[foes[t].length];
            for (int f = 0; f < out[t].length; f++) {
                Duel.Fighter from = foes[t][f], m = out[t][f] = from.copy();
                m.stats = new int[5];
                m.level = level;
                for (int k = 0; k < 5; k++) { // (a stat grows with the level, but for a fixed part)
                    int fixed = k == 0 ? from.level + 10 : 5;
                    m.stats[k] = (from.stats[k] - fixed) * level / from.level + (k == 0 ? level + 10 : 5);
                }
            }
        }
        return out;
    }

    // How well a candidate does on average
    double average(int i) {
        double sum = 0;
        int n = 0;
        for (double[] trainer : score[i]) {
            for (double x : trainer) {
                sum += x;
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }

    // The best three against one trainer: the best answer to each opponent counts, and more so how the three do in
    // general, since the player cannot always choose who meets whom.
    private double three(int[] team, int t) {
        double best = -1;
        int n = team.length;
        for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) for (int c = b + 1; c < n; c++) {
            if (cap > 0 && mons[team[a]].level + mons[team[b]].level + mons[team[c]].level > cap) continue;
            double[] x = score[team[a]][t], y = score[team[b]][t], z = score[team[c]][t];
            double sum = 0;
            for (int f = 0; f < x.length; f++) {
                sum += BEST * Math.max(x[f], Math.max(y[f], z[f])) + (1 - BEST) * (x[f] + y[f] + z[f]) / 3;
            }
            best = Math.max(best, sum / Math.max(1, x.length));
        }
        return best;
    }

    private double value(int[] team) {
        if (cap > 0) { // no legal three: closer to one is better
            int[] levels = new int[team.length];
            for (int i = 0; i < levels.length; i++) levels[i] = mons[team[i]].level;
            Arrays.sort(levels);
            int over = levels[0] + levels[1] + levels[2] - cap;
            if (over > 0) return -over;
        }
        double sum = 0; // every trainer has to be beaten in a row, so the hard ones count most
        for (int t = 0; t < foes.length; t++) sum -= Math.log(1 + Math.exp((EVEN - three(team, t)) * 7));
        return Math.exp(sum / foes.length);
    }

    // allowed: which candidates may be used. Null when there are not even three.
    synchronized Team build(boolean[] allowed) {
        if (foes.length == 0) return null;
        for (int i : pool(allowed)) {
            if (closer[i]) continue;
            closer[i] = true;
            fight(i, CLOSER);
        }
        int[] pool = pool(allowed);
        int n = pool.length, size = 0;
        int[] team = new int[6];
        for (int k = 0; k < n && size < 6; k++) if (free(team, size, -1, pool[k])) team[size++] = pool[k];
        if (size < 3) return null;
        team = Arrays.copyOf(team, size);
        if (all) return together(team);
        double best = value(team);
        for (int round = 0; round < 30; round++) {
            int place = -1, with = -1;
            double top = best + 1e-9;
            for (int s = 0; s < size; s++) {
                int old = team[s];
                for (int k = 0; k < n; k++) {
                    if (!free(team, size, s, pool[k])) continue;
                    team[s] = pool[k];
                    double x = value(team);
                    if (x > top) {
                        top = x;
                        place = s;
                        with = pool[k];
                    }
                }
                team[s] = old;
            }
            if (place < 0) break;
            team[place] = with;
            best = top;
        }
        return best < 0 ? null : result(team, best);
    }

    // The best ones, and the best ones that leave room below the level total
    private int[] pool(boolean[] allowed) {
        Integer[] order = new Integer[mons.length];
        double[] average = new double[mons.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
            average[i] = average(i);
        }
        Arrays.sort(order, (a, b) -> Double.compare(average[b], average[a]));
        int[] pool = new int[KEEP + KEEP_LOW];
        int n = 0, low = 0;
        for (int i : order) {
            if (!allowed[i]) continue;
            boolean light = cap > 0 && mons[i].level <= cap / 3 && low < KEEP_LOW;
            if (n - low >= KEEP && !light) continue;
            if (n == pool.length) break;
            if (n - low >= KEEP) low++;
            pool[n++] = i;
        }
        return Arrays.copyOf(pool, n);
    }

    private boolean free(int[] team, int size, int except, int candidate) { // one of each species
        for (int i = 0; i < size; i++) {
            if (i != except && mons[team[i]].species == mons[candidate].species) return false;
        }
        return except < 0 || team[except] != candidate;
    }

    private Duel.Fighter[] fighters(int[] team) {
        Duel.Fighter[] own = new Duel.Fighter[team.length];
        for (int i = 0; i < own.length; i++) own[i] = mons[team[i]];
        return own;
    }

    private Team together(int[] team) {
        Duel.Fighter[] own = fighters(team);
        Team r = new Team();
        duel.seed(1);
        r.trainers = new double[] { duel.inTurn(own, foes[0][0], 400) };
        r.value = r.trainers[0];
        r.members = team;
        r.uses = new int[team.length];
        Arrays.fill(r.uses, 1);
        r.bestMoves = new int[2 * team.length];
        for (int i = 0; i < team.length; i++) moves(own[i], r.bestMoves, 2 * i);
        return r;
    }

    private Team result(int[] team, double value) {
        int n = team.length;
        int[] uses = new int[n];
        Duel.Fighter[] own = fighters(team);
        Team r = new Team();
        r.value = value;
        r.trainers = new double[foes.length];
        for (int t = 0; t < foes.length; t++) {
            double[] share = new double[1];
            duel.seed(t + 1);
            int[] three = duel.pick(own, foes[t], cap, 24, share);
            r.trainers[t] = share[0];
            if (three != null) for (int p : three) uses[p]++;
        }
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> uses[b] - uses[a]);
        r.members = new int[n];
        r.uses = new int[n];
        r.bestMoves = new int[2 * n];
        for (int i = 0; i < n; i++) {
            r.members[i] = team[order[i]];
            r.uses[i] = uses[order[i]];
            moves(own[order[i]], r.bestMoves, 2 * i);
        }
        return r;
    }

    // The two moves that are the strongest one most often
    private void moves(Duel.Fighter own, int[] out, int at) {
        int[] best = new int[256];
        for (Duel.Fighter[] trainer : foes) for (Duel.Fighter foe : trainer) best[duel.strongest(own, foe)]++;
        best[0] = 0;
        for (int k = 0; k < 2; k++) {
            int top = 0;
            for (int m = 1; m < best.length; m++) if (best[m] > best[top]) top = m;
            out[at + k] = top;
            best[top] = 0;
        }
    }
}
