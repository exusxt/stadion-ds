package com.teamhippodrome.stadion;

import java.util.Arrays;

// Which move to use now, or whom to send in, independent of Android and of the game's generation: every option is played
// to the end many times from the battle as it stands, and the one that wins most is the advice. The rules, the hidden
// information and what happens after the first turn are the Battle's part (Duel).
final class BattleAdvice {
    interface Battle {
        void begin(int game, int option);  // sets the battle up as it is now and plays the turn with this option
        boolean over();
        void turn();                       // a further turn, both sides choosing for themselves
        double result();                   // 0 to 1
        double attack(int option);         // how good an attack looks by itself, NaN for a move that does no damage
    }

    static final class Advice {
        int[] options;
        double[] values;                   // about how often each one wins
        int best, move;                    // places in options: the advice, and the best one below `firstSwitch`; -1 none
    }

    private static final int[] GAMES = { 100, 500, 2000 };    // of each option, in rounds
    private static final double[] KEEP = { .15, .06, .015 }; // who is this close to the best one gets a further round
    // A switch gives the opponent a free turn and the calculation is an estimate, so it has to be clearly better.
    // That also keeps the advice from going back and forth.
    private static final double SWITCH_BY = .03;
    // The same for a move that does no damage. When the battle is as good as won, every option wins nearly always, and a
    // little health saved would otherwise make healing at almost full health the best move.
    private static final double QUIET_BY = .015;
    private static final double CLOSE = .01; // attacks no further apart: the one that looks best by itself

    // options from firstSwitch on are switches. Call it in the background; it ends with a CancellationException when its
    // thread is interrupted.
    static Advice find(Battle battle, int[] options, int firstSwitch) {
        int n = options.length;
        Advice r = new Advice();
        r.options = options;
        r.values = new double[n];
        r.best = r.move = -1;
        if (n == 0) return r;
        double[] sum = new double[n];
        int[] games = new int[n];
        boolean[] in = new boolean[n];
        Arrays.fill(in, true);
        for (int round = 0; round < GAMES.length; round++) {
            for (int i = 0; i < n; i++) {
                if (!in[i]) continue;
                for (; games[i] < GAMES[round]; games[i]++) {
                    battle.begin(games[i], options[i]);
                    while (!battle.over()) battle.turn();
                    sum[i] += battle.result();
                }
                r.values[i] = sum[i] / games[i];
            }
            double top = 0, move = 0; // the moves are compared with each other too
            for (int i = 0; i < n; i++) {
                top = Math.max(top, r.values[i]);
                if (options[i] < firstSwitch) move = Math.max(move, r.values[i]);
            }
            int left = 0;
            for (int i = 0; i < n; i++) {
                in[i] &= r.values[i] >= (options[i] < firstSwitch ? move : top) - KEEP[round];
                if (in[i]) left++;
            }
            if (left < 2) break;
        }
        int change = -1, attack = -1;
        for (int i = 0; i < n; i++) {
            if (!in[i]) continue;
            if (options[i] < firstSwitch) {
                if (r.move < 0 || r.values[i] > r.values[r.move]) r.move = i;
                if (!Double.isNaN(battle.attack(options[i])) && (attack < 0 || r.values[i] > r.values[attack])) attack = i;
            } else if (change < 0 || r.values[i] > r.values[change]) change = i;
        }
        if (attack >= 0 && r.values[r.move] <= r.values[attack] + QUIET_BY) {
            double close = r.values[attack] - CLOSE, looks = battle.attack(options[attack]);
            r.move = attack;
            for (int i = 0; i < n; i++) {
                if (!in[i] || options[i] >= firstSwitch || r.values[i] < close) continue;
                double x = battle.attack(options[i]);
                if (!(x > looks)) continue; // (NaN is not)
                looks = x;
                r.move = i;
            }
        }
        r.best = r.move < 0 || change >= 0 && r.values[change] > r.values[r.move] + SWITCH_BY ? change : r.move;
        return r;
    }
}
