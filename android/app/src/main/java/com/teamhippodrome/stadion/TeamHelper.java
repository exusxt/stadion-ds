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
        m.verdict = verdict(m.attack,m.defense);
        return m;
    }

    static final int FINE=0, LOW_HP=1, ASLEEP=2, FROZEN=3;

    static int condition(int hp, int max, int status) {
        return status==1 ? ASLEEP : status==5 ? FROZEN : hp*4<=max ? LOW_HP : FINE;
    }

    // After a KO: the row to fight on with, the active one's own unless a reserve is a class better.
    // Classes: 1 strong, 0 even, -1 weak, -2 asleep, frozen or at a quarter of its HP or less.
    static int advise(int[] attack, int[] defense, int[] hp, int[] max, int[] status, int active, boolean raised) {
        int best = -1, bestGrade = 0;
        double bestRatio = 0;
        for (int i=0; i<attack.length; i++) {
            if (i==active || hp[i]<=0) continue;
            int grade = grade(attack[i],defense[i],condition(hp[i],max[i],status[i]));
            double ratio = attack[i]/Math.max(.5,defense[i]) + hp[i]/(double)Math.max(1,max[i])/1000;
            // Never into a bad matchup. Within a class the better ratio wins, then the fuller HP bar.
            if (grade<0 || (best>=0 && (grade<bestGrade || (grade==bestGrade && ratio<=bestRatio)))) continue;
            best = i; bestGrade = grade; bestRatio = ratio;
        }
        int own = grade(attack[active],defense[active],condition(hp[active],max[active],status[active]));
        if (raised && own>-2) own++; // a switch would lose the raised stats
        return best>=0 && bestGrade>own ? best : active;
    }

    private static int grade(int attack, int defense, int condition) {
        return condition!=FINE ? -2 : verdict(attack,defense);
    }

    static int verdict(int attack, int defense) {
        return attack>0 && attack>=2*defense ? 1 : defense>0 && defense>=2*attack ? -1 : 0;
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

    // Who of the suggested three should start: the opponent's first one is not known yet, so the one that does well
    // against the most of the six. -1 for none.
    static int lead(Matchup[][] table, int three) {
        int best = -1;
        double bestScore = 0;
        for (int i=0; i<table.length; i++) {
            if ((three & 1<<i)==0) continue;
            int balance = 0;
            double ratio = 0;
            for (Matchup m : table[i]) {
                balance += m.verdict;
                ratio += m.attack/(double)Math.max(1,m.attack+m.defense);
            }
            double score = balance+ratio/(table[i].length+1); // the ratio only decides a tie
            if (best<0 || score>bestScore) { best = i; bestScore = score; }
        }
        return best;
    }
}
