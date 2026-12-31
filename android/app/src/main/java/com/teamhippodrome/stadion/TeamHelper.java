package com.teamhippodrome.stadion;

// Type matchups for picking a team, independent of Android. Multipliers are quarter units (4 = 1x).
final class TeamHelper {
    static final class Matchup {
        int attack, defense, move = -1; // best own move, the opponent's best own type, index of that move
        int verdict;                    // 1 strong, 0 even, -1 weak
    }

    // moves: types of the damaging moves. Types are indices of the Gen I chart.
    static Matchup rate(DexIndex chart, int[] moves, int own1, int own2, int foe1, int foe2) {
        Matchup m = new Matchup();
        for (int i=0; i<moves.length; i++) {
            int q = chart.multiplier(moves[i],foe1,foe2);
            if (m.move<0 || q>m.attack) { m.attack = q; m.move = i; }
        }
        m.defense = Math.max(chart.multiplier(foe1,own1,own2),chart.multiplier(foe2,own1,own2));
        if (m.attack>0 && m.attack>=2*m.defense) m.verdict = 1;
        else if (m.defense>0 && m.defense>=2*m.attack) m.verdict = -1;
        return m;
    }

    // The three that are strong against the most opponents, then with the best balance. Bit mask, 0 for none.
    static int suggest(Matchup[][] table, int[] levels, int cap) {
        int best = 0, bestScore = Integer.MIN_VALUE, n = table.length;
        for (int a=0; a<n; a++) for (int b=a+1; b<n; b++) for (int c=b+1; c<n; c++) {
            if (cap>0 && levels[a]+levels[b]+levels[c]>cap) continue;
            int covered = 0, balance = 0;
            for (int f=0; f<table[a].length; f++) {
                int x = table[a][f].verdict, y = table[b][f].verdict, z = table[c][f].verdict;
                if (x>0 || y>0 || z>0) covered++;
                balance += x+y+z;
            }
            int score = covered*100+balance;
            if (score>bestScore) { bestScore = score; best = 1<<a | 1<<b | 1<<c; }
        }
        return best;
    }
}
