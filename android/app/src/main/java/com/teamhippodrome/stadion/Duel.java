package com.teamhippodrome.stadion;

import java.util.Arrays;

// A battle calculation for the suggestions, independent of Android: single Pokémon or teams fight each other many times
// with their real stats, moves and types, and both sides choose sensible moves. It follows the game's default rules, but
// leaves out what rarely decides a battle (PP, Substitute, copied moves, the exact trapping turns), so it is an estimate.
final class Duel implements BattleAdvice.Battle {
    static final class Fighter {
        int species, level, type1, type2, baseSpeed;
        int[] stats = new int[5];          // HP, attack, defense, speed, special
        int[][] moves = {};                // from move()
        boolean noFreeze;                  // Harder vs Mewtwo: it cannot be frozen,
        int second;                        // and in round 2 it acts again, this often out of 256,
        boolean secondAttack;              // with an attack or only with other moves

        Fighter copy() {
            Fighter f = new Fighter();
            f.species = species;
            f.level = level;
            f.type1 = type1;
            f.type2 = type2;
            f.baseSpeed = baseSpeed;
            f.stats = stats;
            f.moves = moves;
            f.noFreeze = noFreeze;
            f.second = second;
            f.secondAttack = secondAttack;
            return f;
        }
    }

    // What the battle rules leave open
    static final class Rules {
        int sleep = 3;                     // the most turns a sleep move costs, 1 to this
        boolean rechargeOnKnockout = true; // Hyper Beam
    }

    private static final int TYPE = 0, POWER = 1, ACCURACY = 2, EFFECT = 3, NUMBER = 4, CHANCE = 5;
    // POWER below 0: -1 the user's level, -2 Psywave, -3 half of the target's HP, else that many HP
    private static final int LEVEL = -1, WAVE = -2, HALF = -3;

    // Effect numbers of the game (EFFECT_* in moves.h)
    private static final int POISON_HIT = 0x02, DRAIN = 0x03, BURN_HIT = 0x04, FREEZE_HIT = 0x05, PARALYZE_HIT = 0x06,
        EXPLODE = 0x07, DREAM_EATER = 0x08, UP = 0x0A, NEVER_MISSES = 0x11, DOWN = 0x12, RAMPAGE = 0x1B, MULTI_HIT = 0x1D,
        FLINCH_HIT = 0x1F, SLEEP = 0x20, POISON_HIT2 = 0x21, BURN_HIT2 = 0x22, FREEZE_HIT2 = 0x23, PARALYZE_HIT2 = 0x24,
        FLINCH_HIT2 = 0x25, KNOCK_OUT = 0x26, CHARGE = 0x27, HALF_HP = 0x28, SPECIAL_DAMAGE = 0x29, TRAP = 0x2A, FLY = 0x2B,
        TWO_HITS = 0x2C, RECOIL = 0x30, CONFUSE = 0x31, UP2 = 0x32, HEAL = 0x38, DOWN2 = 0x3A, LIGHT_SCREEN = 0x40,
        REFLECT = 0x41, POISON = 0x42, PARALYZE = 0x43, DOWN_HIT = 0x44, CONFUSE_HIT = 0x4C, TWINEEDLE = 0x4D, RECHARGE = 0x50,
        SUBSTITUTE = 0x4F, LEECH_SEED = 0x54;
    private static final int KARATE_CHOP = 2, SONICBOOM = 49, SEISMIC_TOSS = 69, RAZOR_LEAF = 75, DRAGON_RAGE = 82, DIG = 91,
        TOXIC = 92, NIGHT_SHADE = 101, PSYWAVE = 149, CRABHAMMER = 152, REST = 156, SLASH = 163;
    // Types as in DexIndex; from Fire on they are special
    private static final int POISON_TYPE = 3, FIRE = 8, GRASS = 10, ELECTRIC = 11, ICE = 13;

    // Status: 0 none. TOXIC_POISON gets worse each turn
    static final int POISONED = 1, TOXIC_POISON = 2, BURNED = 3, FROZEN = 4, PARALYZED = 5, ASLEEP = 6;
    // Stats, and the stages of two more
    private static final int ATTACK = 1, DEFENSE = 2, SPEED = 3, SPECIAL = 4, AIM = 5, EVASION = 6;

    private static final class Side {
        Fighter f;
        int hp, status, sleep, poison, confused;
        int[] charging;                    // the move that comes next turn
        final int[] stages = new int[7];
        boolean reflect, screen, seeded, recharging, flinched, rested;
        // Only in a battle that goes on from a Position:
        int[] pp;                          // what is left per move, null: not counted
        int disabled = -1, disabledFor, substitute;

        void start(Fighter fighter) {
            f = fighter;
            hp = f == null ? 0 : f.stats[0];
            status = sleep = 0;
            rested = false;
            pp = null;
            enter();
        }

        void enter() {
            Arrays.fill(stages, 0);
            confused = 0;
            charging = null;
            reflect = screen = seeded = recharging = flinched = false;
            disabled = -1;
            substitute = 0;
            if (status == TOXIC_POISON) status = POISONED;
        }

        double speed() { return f.stats[SPEED] * stage(stages[SPEED]) * (status == PARALYZED ? .25 : 1); }
        boolean is(int type) { return f.type1 == type || f.type2 == type; }
        void hurt(double damage) { hp -= Math.max(1, (int) damage); }
        void heal(double gain) { hp = Math.min(f.stats[0], hp + (int) gain); }
        void raise(int stat, int by) { stages[stat] = Math.max(-6, Math.min(6, stages[stat] + by)); }
    }

    private final DexIndex dex;
    private final Rules rules;
    private final Side[][] sides = new Side[2][6];
    private final int[] out = new int[2];
    private long seed = 1;

    Duel(DexIndex dex, Rules rules) {
        this.dex = dex;
        this.rules = rules;
        for (Side[] side : sides) for (int i = 0; i < 6; i++) side[i] = new Side();
    }

    void seed(long value) { seed = value * 0x9E3779B97F4A7C15L | 1; }

    private double random() { // (java.util.Random is slow for this many)
        seed ^= seed << 13;
        seed ^= seed >>> 7;
        seed ^= seed << 17;
        return (seed >>> 11) * 0x1p-53;
    }

    // A calculation nobody waits for any more ends here.
    private static void stop() {
        if (Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
    }

    private int random(int n) { return (int) (random() * n); }

    // ---- what a move does ----

    // A move as the game's table has it
    static int[] move(int number, int type, int power, int accuracy, int effect) {
        if (effect == HALF_HP) power = HALF;
        else if (effect == SPECIAL_DAMAGE) {
            power = number == SONICBOOM ? -20 : number == DRAGON_RAGE ? -40 : number == PSYWAVE ? WAVE
                    : number == SEISMIC_TOSS || number == NIGHT_SHADE ? LEVEL : 0;
        } else if (power <= 1) power = 0;  // (Counter and Bide too)
        return new int[] { type, power, accuracy, effect, number, chance(effect) };
    }

    private static int chance(int effect) { // out of 256
        switch (effect) {
            case BURN_HIT: case FREEZE_HIT: case PARALYZE_HIT: case FLINCH_HIT: case CONFUSE_HIT: return 26;
            case POISON_HIT: case TWINEEDLE: return 52;
            case BURN_HIT2: case FREEZE_HIT2: case PARALYZE_HIT2: case FLINCH_HIT2: return 77;
            case DOWN_HIT: case DOWN_HIT + 1: case DOWN_HIT + 2: case DOWN_HIT + 3: return 85;
            case POISON_HIT2: return 103;
            default: return 0;
        }
    }

    private static final int[] STRUGGLE = move(165, 0, 50, 255, RECOIL);

    private static double stage(int n) { return n >= 0 ? (2 + n) / 2.0 : 2.0 / (2 - n); }
    private double effectiveness(int type, Side d) { return dex.multiplier(type, d.f.type1, d.f.type2) / 4.0; }
    private static double hits(int effect) { return effect == MULTI_HIT ? 3 : effect == TWO_HITS || effect == TWINEEDLE ? 2 : 1; }
    private static boolean charges(int effect) { return effect == CHARGE || effect == FLY; }

    // One hit at its highest roll, 0 for a move without damage
    private double damage(Side a, Side d, int[] m, boolean critical) {
        int power = m[POWER];
        if (power == 0 || m[EFFECT] == KNOCK_OUT || m[EFFECT] == DREAM_EATER && d.status != ASLEEP) return 0;
        if (power < 0) { // whatever the types
            return power == LEVEL ? a.f.level : power == WAVE ? a.f.level * .75 : power == HALF ? Math.max(1, d.hp / 2) : -power;
        }
        double types = effectiveness(m[TYPE], d);
        if (types == 0) return 0;
        boolean special = m[TYPE] >= FIRE;
        double attack = a.f.stats[special ? SPECIAL : ATTACK], defense = Math.max(1, d.f.stats[special ? SPECIAL : DEFENSE]);
        if (!critical) { // (a critical hit takes the plain stats)
            attack *= stage(a.stages[special ? SPECIAL : ATTACK]);
            defense *= stage(d.stages[special ? SPECIAL : DEFENSE]) * ((special ? d.screen : d.reflect) ? 2 : 1);
            if (!special && a.status == BURNED) attack /= 2;
        }
        if (m[EFFECT] == EXPLODE) defense /= 2;
        double result = (2 * a.f.level * (critical ? 2 : 1) / 5 + 2) * power * attack / defense / 50 + 2;
        return result * (a.is(m[TYPE]) ? 1.5 : 1) * types;
    }

    private static double accuracy(Side a, Side d, int[] m) {
        if (m[EFFECT] == NEVER_MISSES) return 1;
        if (m[EFFECT] == KNOCK_OUT && a.speed() < d.speed()) return 0;
        return Math.min(1, m[ACCURACY] / 255.0 * stage(a.stages[AIM]) * stage(-d.stages[EVASION]));
    }

    private boolean canGet(Side d, int status, int type) {
        if (d.status != 0) return false;
        switch (status) {
            case POISONED: case TOXIC_POISON: return !d.is(POISON_TYPE);
            case PARALYZED: return type != ELECTRIC || effectiveness(type, d) > 0;
            case ASLEEP: case FROZEN: // one of a team at a time
                if (status == FROZEN && (d.f.noFreeze || d.is(ICE))) return false;
                for (Side s : d == sides[0][out[0]] ? sides[0] : sides[1]) {
                    if (s.f != null && s.hp > 0 && s.status == status && !s.rested) return false;
                }
                return true;
            default: return true;
        }
    }

    private void give(Side d, int status) {
        d.status = status;
        d.rested = false;
        if (status == ASLEEP) d.sleep = 1 + random(rules.sleep); // the turn of waking up included
        if (status == TOXIC_POISON) d.poison = 1;
    }

    private void confuse(Side d) { if (d.confused == 0) d.confused = 2 + random(4); }

    // ---- choosing ----

    // How good a move looks now: the share of the target's HP, more for a win, and what a status move is worth
    private double worth(Side a, Side d, int[] m) {
        int effect = m[EFFECT];
        if (d.substitute > 0 && !attacks(m) && !own(effect)) return .01;
        double sure = accuracy(a, d, m), health = a.hp / (double) a.f.stats[0];
        if (effect == KNOCK_OUT) return effectiveness(m[TYPE], d) > 0 ? .9 * sure : 0;
        double expected = damage(a, d, m, false) * (m[POWER] < 0 ? 1 : .925) * hits(effect);
        if (expected > 0) {
            double share = Math.min(1, expected / Math.max(1, d.hp)), result = share * sure;
            if (share >= 1) result += .5 * sure;
            else if (charges(effect) || effect == RECHARGE) result *= .55;
            if (effect == EXPLODE) result -= health > .5 ? .45 : .05;
            if (effect == DRAIN || effect == DREAM_EATER) result += .1 * (1 - health);
            if (effect == RECOIL) result -= .03;
            return result;
        }
        if (effect >= UP && effect < UP + 6 || effect >= UP2 && effect < UP2 + 6) {
            boolean two = effect >= UP2;
            int stat = effect - (two ? UP2 : UP) + 1;
            if (stat == SPEED) return a.speed() < d.speed() && health > .6 ? .3 : 0;
            if (health < .7 || a.stages[stat] >= 2) return 0;
            return stat == ATTACK || stat == SPECIAL ? two ? .4 : .2 : .12;
        }
        if (effect >= DOWN && effect < DOWN + 6 || effect >= DOWN2 && effect < DOWN2 + 6) {
            boolean two = effect >= DOWN2;
            int stat = effect - (two ? DOWN2 : DOWN) + 1;
            if (stat == SPEED) return a.speed() < d.speed() ? .3 * sure : 0;
            return d.stages[stat] > -2 ? (two ? .22 : .12) * sure : 0;
        }
        switch (effect) {
            case SLEEP: return canGet(d, ASLEEP, 0) ? .75 * sure : 0;
            case POISON: return !canGet(d, POISONED, 0) ? 0 : m[NUMBER] != TOXIC ? .25 * sure : 2 * d.hp > d.f.stats[0] ? .4 * sure : 0;
            case PARALYZE: return canGet(d, PARALYZED, m[TYPE]) ? (d.speed() > a.speed() ? .5 : .3) * sure : 0;
            case CONFUSE: return d.confused == 0 ? .35 * sure : 0;
            case LEECH_SEED: return !d.seeded && !d.is(GRASS) ? .35 * sure : 0;
            case HEAL: return health < (m[NUMBER] == REST ? .35 : .45) ? .7 : 0;
            case REFLECT: return a.reflect ? 0 : .25;
            case LIGHT_SCREEN: return a.screen ? 0 : .25;
            case SUBSTITUTE: return a.pp != null && a.substitute <= 0 && health > .7 ? .15 : .02;
            default: return .02;
        }
    }

    private int[] choose(Side a, Side d, double chance, boolean attacks) {
        int[] best = null;
        double top = -2;
        for (int i = 0; i < a.f.moves.length; i++) {
            int[] m = a.f.moves[i];
            if (a.disabled == i || a.pp != null && a.pp[i] <= 0) continue;
            if (!attacks && (m[POWER] != 0 || worth(a, d, m) < .05)) continue;
            double x = worth(a, d, m) + chance * random();
            if (x <= top) continue;
            top = x;
            best = m;
        }
        return best != null || a.pp == null || !attacks ? best : STRUGGLE;
    }

    // ---- a turn ----

    private static boolean own(int effect) { // it works on its user and cannot miss
        return effect >= UP && effect < UP + 6 || effect >= UP2 && effect < UP2 + 6 || effect == HEAL || effect == REFLECT ||
               effect == LIGHT_SCREEN;
    }

    private void act(Side a, Side d, int[] m, boolean first) {
        if (a.hp <= 0 || d.hp <= 0) return;
        if (a.recharging) {
            a.recharging = false;
            return;
        }
        if (a.status == ASLEEP) {
            if (--a.sleep <= 0) a.status = 0;
            return;
        }
        if (a.status == FROZEN || a.flinched) return;
        if (a.confused > 0 && --a.confused > 0 && random() < .5) {
            a.charging = null;
            a.hurt((2 * a.f.level / 5 + 2) * 40.0 * a.f.stats[ATTACK] * stage(a.stages[ATTACK]) /
                   (Math.max(1, a.f.stats[DEFENSE]) * stage(a.stages[DEFENSE])) / 50 + 2);
            return;
        }
        if (a.status == PARALYZED && random() < .25) {
            a.charging = null;
            return;
        }
        if (m == null) return;
        int effect = m[EFFECT];
        if (a.charging == null) spend(a, m);
        if (a.charging == null && charges(effect)) {
            a.charging = m;
            return;
        }
        a.charging = null;
        if (d.charging != null && (d.charging[EFFECT] == FLY || d.charging[NUMBER] == DIG) && effect != NEVER_MISSES && !own(effect)) return;
        if (effect == EXPLODE) a.hp = 0;
        if (!own(effect) && random() >= accuracy(a, d, m)) {
            if (effect == RECHARGE) a.recharging = true;
        } else if (effect == KNOCK_OUT) {
            if (effectiveness(m[TYPE], d) > 0) d.hp = 0;
        } else if (damage(a, d, m, false) > 0) {
            strike(a, d, m, first);
        } else if (m[POWER] == 0) {
            status(a, d, m);
        }
    }

    private static void spend(Side a, int[] m) {
        if (a.pp == null) return;
        for (int i = 0; i < a.pp.length; i++) if (a.f.moves[i] == m) a.pp[i]--;
    }

    private static final int[] MANY = { 2, 2, 2, 3, 3, 3, 4, 5 };

    private void strike(Side a, Side d, int[] m, boolean first) {
        int effect = m[EFFECT], n = m[NUMBER];
        int times = effect == MULTI_HIT ? MANY[random(8)] : (int) hits(effect);
        boolean sharp = n == KARATE_CHOP || n == RAZOR_LEAF || n == CRABHAMMER || n == SLASH;
        double critical = Math.min(255, (a.f.baseSpeed + 76) / 4 * (sharp ? 8 : 1)) / 256.0;
        double total = m[POWER] == WAVE ? 1 + random(Math.max(1, a.f.level * 3 / 2)) : m[POWER] < 0 ? damage(a, d, m, false)
                : times * damage(a, d, m, random() < critical) * (217 + random(39)) / 255;
        if (d.substitute > 0) { // it takes the hit and everything that comes with it
            d.substitute -= Math.max(1, (int) total);
            if (effect == EXPLODE && d.substitute < 0) d.substitute = 0;
            if (effect == RECOIL) a.hurt(total / 4);
            if (effect == RECHARGE && (d.substitute > 0 || rules.rechargeOnKnockout)) a.recharging = true;
            return;
        }
        total = Math.min(d.hp, total);
        d.hurt(total);
        if (effect == DRAIN || effect == DREAM_EATER) a.heal(Math.max(1, total / 2));
        if (effect == RECOIL) a.hurt(total / 4);
        if (effect == RECHARGE && (d.hp > 0 || rules.rechargeOnKnockout)) a.recharging = true;
        if (effect == RAMPAGE && random() < .33) confuse(a);
        if (d.hp <= 0) return;
        if (m[TYPE] == FIRE && d.status == FROZEN) d.status = 0;
        if (effect == TRAP && (first || random() < .5)) d.flinched = true; // (it cannot move while it is held)
        if (random(256) < m[CHANCE]) besides(d, m, first);
    }

    private void besides(Side d, int[] m, boolean first) {
        int effect = m[EFFECT];
        boolean same = d.is(m[TYPE]);
        switch (effect) {
            case POISON_HIT: case POISON_HIT2: case TWINEEDLE: if (canGet(d, POISONED, 0)) give(d, POISONED); break;
            case BURN_HIT: case BURN_HIT2: if (!same && canGet(d, BURNED, 0)) give(d, BURNED); break;
            case FREEZE_HIT: case FREEZE_HIT2: if (!same && canGet(d, FROZEN, 0)) give(d, FROZEN); break;
            case PARALYZE_HIT: case PARALYZE_HIT2: if (!same && canGet(d, PARALYZED, 0)) give(d, PARALYZED); break;
            case FLINCH_HIT: case FLINCH_HIT2: if (first) d.flinched = true; break;
            case CONFUSE_HIT: confuse(d); break;
            default: d.raise(effect - DOWN_HIT + 1, -1); break;
        }
    }

    private void status(Side a, Side d, int[] m) {
        int effect = m[EFFECT], full = a.f.stats[0];
        if (effect == SUBSTITUTE && a.pp != null && a.substitute <= 0 && a.hp > full / 4) {
            a.hp -= full / 4;
            a.substitute = full / 4 + 1;
        }
        if (d.substitute > 0 && !own(effect)) return;
        if (effect >= UP && effect < UP + 6) a.raise(effect - UP + 1, 1);
        else if (effect >= UP2 && effect < UP2 + 6) a.raise(effect - UP2 + 1, 2);
        else if (effect >= DOWN && effect < DOWN + 6) d.raise(effect - DOWN + 1, -1);
        else if (effect >= DOWN2 && effect < DOWN2 + 6) d.raise(effect - DOWN2 + 1, -2);
        else switch (effect) {
            case SLEEP: if (canGet(d, ASLEEP, 0)) give(d, ASLEEP); break;
            case POISON: if (canGet(d, POISONED, 0)) give(d, m[NUMBER] == TOXIC ? TOXIC_POISON : POISONED); break;
            case PARALYZE: if (canGet(d, PARALYZED, m[TYPE])) give(d, PARALYZED); break;
            case CONFUSE: confuse(d); break;
            case LEECH_SEED: if (!d.is(GRASS)) d.seeded = true; break;
            case HEAL:
                if (m[NUMBER] == REST) {
                    a.hp = full;
                    a.status = ASLEEP;
                    a.sleep = 2;
                    a.rested = true;
                } else a.heal(full / 2);
                break;
            case REFLECT: a.reflect = true; break;
            case LIGHT_SCREEN: a.screen = true; break;
            default: break;
        }
    }

    private static void end(Side a, Side d) {
        a.flinched = false;
        if (a.disabled >= 0 && --a.disabledFor <= 0) a.disabled = -1;
        if (a.hp <= 0 || d.hp <= 0) return;
        int full = a.f.stats[0];
        if (a.status == POISONED || a.status == BURNED) a.hurt(full / 16);
        if (a.status == TOXIC_POISON) a.hurt(full / 16 * a.poison++);
        if (a.hp > 0 && a.seeded) {
            a.hurt(full / 16);
            d.heal(full / 16);
        }
    }

    // a is the player's. The computer's choice is a little less sure.
    private void turn(Side a, Side b) {
        turn(a, b, a.charging != null ? a.charging : choose(a, b, .02, true));
    }

    private void turn(Side a, Side b, int[] mine) {
        int[] theirs = b.charging != null ? b.charging : choose(b, a, .1, true);
        double fast = a.speed(), other = b.speed();
        // Quick Attack goes first, Counter last; only the former matters here
        int ahead = (quick(mine) ? 1 : 0) - (quick(theirs) ? 1 : 0);
        if (ahead != 0 ? ahead > 0 : fast != other ? fast > other : random() < .5) {
            act(a, b, mine, true);
            foe(b, a, theirs, false);
        } else {
            foe(b, a, theirs, true);
            act(a, b, mine, false);
        }
        end(a, b);
        end(b, a);
    }

    private static boolean quick(int[] m) { return m != null && m[NUMBER] == 98; }

    private void foe(Side b, Side a, int[] m, boolean first) {
        act(b, a, m, first);
        if (b.f.second > 0 && b.charging == null && random(256) < b.f.second) act(b, a, choose(b, a, .1, b.f.secondAttack), first);
    }

    // ---- fights ----

    // How often a beats b, both alone. dealt: plus a little for the damage it does before it falls
    double alone(Fighter a, Fighter b, int games, boolean dealt) {
        stop();
        double won = 0;
        for (Side[] side : sides) for (int i = 1; i < 3; i++) side[i].start(null);
        out[0] = out[1] = 0;
        Side x = sides[0][0], y = sides[1][0];
        for (int g = 0; g < games; g++) {
            x.start(a);
            y.start(b);
            for (int t = 0; t < 60 && x.hp > 0 && y.hp > 0; t++) turn(x, y);
            if (x.hp > 0 && y.hp <= 0) won++;
            if (dealt) won += .2 * (1 - Math.max(0, y.hp) / (double) b.stats[0]);
        }
        return won / games;
    }

    // How often own beat foe one after the other
    double inTurn(Fighter[] own, Fighter foe, int games) {
        int won = 0;
        for (Side[] side : sides) for (int i = 1; i < 3; i++) side[i].start(null);
        out[0] = out[1] = 0;
        Side x = sides[0][0], y = sides[1][0];
        for (int g = 0; g < games; g++) {
            y.start(foe);
            for (int i = 0; i < own.length && y.hp > 0; i++) {
                x.start(own[i]);
                for (int t = 0; t < 60 && x.hp > 0 && y.hp > 0; t++) turn(x, y);
            }
            if (y.hp <= 0) won++;
        }
        return won / (double) games;
    }

    private double share(Side a, Side d, int[] m) {
        return Math.min(1, damage(a, d, m, false) * hits(m[EFFECT]) / Math.max(1, d.hp)) * accuracy(a, d, m);
    }

    // How well a stands against d as they are, for sending the next one in
    private double match(Side a, Side d) {
        double mine = 0, theirs = 0;
        for (int[] m : a.f.moves) mine = Math.max(mine, share(a, d, m));
        for (int[] m : d.f.moves) theirs = Math.max(theirs, share(d, a, m));
        return mine - theirs + (a.speed() > d.speed() ? .1 : 0);
    }

    // For choosing moves: whether m deals damage, how sure it is, and what makes two moves alternatives to each other
    static boolean attacks(int[] m) { return m[POWER] != 0 || m[EFFECT] == KNOCK_OUT; }
    static int sure(int[] m) { // 0: a move this calculation knows nothing about
        int e = m[EFFECT];
        return own(e) || e >= DOWN && e < DOWN + 6 || e >= DOWN2 && e < DOWN2 + 6 || e == SLEEP || e == POISON || e == PARALYZE ||
               e == CONFUSE || e == LEECH_SEED ? m[ACCURACY] + (m[NUMBER] == TOXIC ? 256 : m[NUMBER] == REST ? -1 : 0) : 0;
    }
    static int kind(int[] m) {
        if (!attacks(m)) return 100 + m[EFFECT];
        int e = m[EFFECT];
        return e == EXPLODE || e == RECHARGE || e == DREAM_EATER || e == KNOCK_OUT ? 100 + e : m[POWER] < 0 ? 99 : m[TYPE];
    }
    static int number(int[] m) { return m[NUMBER]; }

    // The share of d's HP that a's move takes on average, both fresh
    double share(Fighter a, Fighter d, int[] m) {
        Side x = sides[0][0], y = sides[1][0];
        x.start(a);
        y.start(d);
        if (m[EFFECT] == DREAM_EATER) y.status = ASLEEP;
        if (m[EFFECT] == KNOCK_OUT) return accuracy(x, y, m) * (effectiveness(m[TYPE], y) > 0 ? 1 : 0);
        return share(x, y, m) * (charges(m[EFFECT]) || m[EFFECT] == RECHARGE ? .5 : 1);
    }

    // The number of a's strongest move against d, 0 when none does anything
    int strongest(Fighter a, Fighter d) {
        Side x = sides[0][0], y = sides[1][0];
        x.start(a);
        y.start(d);
        int best = 0;
        double top = 0;
        for (int[] m : a.moves) {
            double now = damage(x, y, m, false) * hits(m[EFFECT]) * accuracy(x, y, m) *
                         (charges(m[EFFECT]) || m[EFFECT] == RECHARGE || m[EFFECT] == EXPLODE ? .5 : 1);
            if (now <= top) continue;
            top = now;
            best = m[NUMBER];
        }
        return best;
    }

    // One battle; the first of own begins. true: own wins
    private boolean battle(Fighter[] own, Fighter[] foe, int foeLead) {
        for (int i = 0; i < 3; i++) {
            sides[0][i].start(i < own.length ? own[i] : null);
            sides[1][i].start(i < foe.length ? foe[i] : null);
        }
        out[0] = 0;
        out[1] = foeLead;
        for (int t = 0; t < 150; t++) {
            turn(sides[0][out[0]], sides[1][out[1]]);
            boolean mine = alive(sides[0]), theirs = alive(sides[1]);
            if (!mine || !theirs) return mine;
            for (int s = 0; s < 2; s++) {
                if (sides[s][out[s]].hp > 0) continue;
                Side against = sides[1 - s][out[1 - s]];
                int best = -1;
                double top = 0;
                for (int i = 0; i < 3; i++) {
                    Side next = sides[s][i];
                    if (next.hp <= 0) continue;
                    double x = match(next, against);
                    if (best >= 0 && x <= top) continue;
                    best = i;
                    top = x;
                }
                out[s] = best;
                sides[s][best].enter();
            }
        }
        return false;
    }

    // ---- a battle that goes on from where it is (for BattleAdvice) ----

    // A Pokémon as it stands now. What the player cannot know (how long it sleeps, for example) is drawn anew each game.
    static final class Now {
        Fighter f;
        int hp, status, poison;            // status as above; poison: Toxic's next damage in sixteenths
        int[] pp;                          // null: not counted
        int[] stages = new int[7];         // from ATTACK on
        int substitute, disabled = -1;     // HP of the doll; place of the disabled move
        int[] charging;                    // the move that comes this turn
        boolean confused, seeded, reflect, screen, recharging;
    }

    static final class Position {
        Now[] own, foe;                    // foe: those that were out. Six at most, the fainted ones may be left out
        int active, foeActive;
        Fighter[] hidden = {};             // who else the opponent may have brought,
        int hiddenCount;                   // and how many of them it did
        boolean replacing;                 // the own one fainted and the next one comes in before the turn
        boolean trapped;                   // held by a trapping move: no move, but a switch is possible
    }

    // Options: 0 to 3 a move, from SWITCH on one of own, WAIT when no move can be chosen (asleep, trapped, out of PP).
    static final int SWITCH = 10, WAIT = -1;
    private static final int LONGEST = 100;
    private static final double TURN = .001; // what a turn costs, so that none is given away in a battle as good as won

    private Position at;
    private final int[] size = new int[2];
    private int turns;

    void position(Position p) { at = p; }

    // Whether a move can do nothing, or as good as nothing, as things stand
    private boolean idle(Now a, Now d, int[] m) {
        int effect = m[EFFECT];
        if (attacks(m)) return false;
        if (effect >= UP && effect < UP + 6) return a.stages[effect - UP + 1] >= 6;
        if (effect >= UP2 && effect < UP2 + 6) return a.stages[effect - UP2 + 1] >= 6;
        if (effect >= DOWN && effect < DOWN + 6) return d.substitute > 0 || d.stages[effect - DOWN + 1] <= -6;
        if (effect >= DOWN2 && effect < DOWN2 + 6) return d.substitute > 0 || d.stages[effect - DOWN2 + 1] <= -6;
        switch (effect) {
            case HEAL: // (for less than a sixth it is no use giving up a turn)
                return 6 * a.hp > 5 * a.f.stats[0] && (m[NUMBER] != REST || a.status == 0 || a.hp >= a.f.stats[0]);
            case SLEEP: case POISON: case PARALYZE:
                return d.status != 0 || d.substitute > 0 || effect == POISON && (d.f.type1 == POISON_TYPE || d.f.type2 == POISON_TYPE) ||
                       effect == PARALYZE && m[TYPE] == ELECTRIC && dex.multiplier(ELECTRIC, d.f.type1, d.f.type2) == 0;
            case CONFUSE: return d.confused || d.substitute > 0;
            case LEECH_SEED: return d.seeded || d.substitute > 0 || d.f.type1 == GRASS || d.f.type2 == GRASS;
            case SUBSTITUTE: return a.substitute > 0 || a.hp <= a.f.stats[0] / 4;
            case REFLECT: return a.reflect;
            case LIGHT_SCREEN: return a.screen;
            default: return false;
        }
    }

    int[] options() {
        int[] found = new int[10];
        int n = 0;
        Now me = at.own[at.active];
        if (!at.replacing) {
            boolean able = !at.trapped && me.status != ASLEEP && me.status != FROZEN;
            for (int pass = 0; able && pass < 2 && n == 0; pass++) for (int i = 0; i < me.f.moves.length; i++) {
                if (i == me.disabled || me.f.moves[i][NUMBER] == 0 || me.pp != null && me.pp[i] <= 0 ||
                    pass == 0 && idle(me, at.foe[at.foeActive], me.f.moves[i])) continue;
                found[n++] = i;
            }
            if (n == 0) found[n++] = WAIT;
        }
        for (int i = 0; i < at.own.length; i++) if (i != at.active && at.own[i].hp > 0) found[n++] = SWITCH + i;
        return Arrays.copyOf(found, n);
    }

    private void set(Side s, Now now) {
        s.start(now.f);
        s.hp = now.hp;
        s.status = now.status;
        s.poison = Math.max(1, now.poison);
        if (s.status == ASLEEP) s.sleep = 1 + random(rules.sleep);
        s.pp = now.pp == null ? null : now.pp.clone();
        System.arraycopy(now.stages, 0, s.stages, 0, 7);
        s.confused = now.confused ? 1 + random(4) : 0;
        s.charging = now.charging;
        s.reflect = now.reflect;
        s.screen = now.screen;
        s.seeded = now.seeded;
        s.recharging = now.recharging;
        s.substitute = now.substitute;
        s.disabled = now.disabled;
        s.disabledFor = 1 + random(6);
    }

    private void prepare(int game) { // as it stands
        seed(game + 1); // the same luck for every option
        size[0] = at.own.length;
        size[1] = at.foe.length;
        out[0] = at.active;
        out[1] = at.foeActive;
        for (Side[] side : sides) for (Side s : side) s.start(null);
        for (int i = 0; i < size[0]; i++) set(sides[0][i], at.own[i]);
        for (int i = 0; i < size[1]; i++) set(sides[1][i], at.foe[i]);
        int left = at.hidden.length;
        for (int i = 0, need = Math.min(at.hiddenCount, 6 - size[1]); i < left && need > 0; i++) {
            if (random(left - i) >= need) continue;
            sides[1][size[1]++].start(at.hidden[i]);
            need--;
        }
        turns = 0;
    }

    @Override public double attack(int option) {
        if (option < 0) return 0; // Struggle, or waiting
        int[] m = at.own[at.active].f.moves[option];
        if (!attacks(m)) return Double.NaN;
        prepare(0);
        return worth(sides[0][out[0]], sides[1][out[1]], m);
    }

    private void another() { // any one of the opponent's that still stands
        int n = 0, found = -1;
        for (int i = 0; i < size[1]; i++) if (sides[1][i].hp > 0 && random(++n) == 0) found = i;
        if (found < 0) return;
        out[1] = found;
        sides[1][found].enter();
    }

    @Override public void begin(int game, int option) {
        if ((game & 31) == 0) stop();
        prepare(game);
        if (at.replacing) {
            if (sides[1][out[1]].hp <= 0) another(); // both fell: who comes is not known to either side
            out[0] = option - SWITCH;
            sides[0][out[0]].enter();
        } else {
            sides[0][out[0]].flinched = at.trapped;
            move(option);
        }
    }

    private void move(int option) {
        Side a = sides[0][out[0]], b = sides[1][out[1]];
        if (option >= SWITCH) { // the opponent has chosen its move for the one that leaves
            int[] theirs = b.charging != null ? b.charging : choose(b, a, .1, true);
            out[0] = option - SWITCH;
            a = sides[0][out[0]];
            a.enter();
            foe(b, a, theirs, true);
            end(a, b);
            end(b, a);
        } else if (option >= 0 && a.charging == null) {
            turn(a, b, a.f.moves[option]);
        } else {
            turn(a, b);
        }
        turns++;
        replace();
    }

    private void replace() {
        for (int s = 0; s < 2; s++) {
            if (sides[s][out[s]].hp > 0) continue;
            Side against = sides[1 - s][out[1 - s]];
            int best = -1;
            double top = 0;
            for (int i = 0; i < size[s]; i++) {
                if (sides[s][i].hp <= 0) continue;
                double x = match(sides[s][i], against);
                if (best >= 0 && x <= top) continue;
                best = i;
                top = x;
            }
            if (best < 0) continue;
            out[s] = best;
            sides[s][best].enter();
        }
    }

    @Override public boolean over() { return left(0) <= 0 || left(1) <= 0 || turns >= LONGEST; }
    @Override public void turn() { move(WAIT); }

    // What is left of a team, 1 for all in full health
    private double left(int s) {
        double sum = 0;
        for (int i = 0; i < size[s]; i++) {
            Side x = sides[s][i];
            if (x.hp > 0) sum += (.3 + .7 * x.hp / x.f.stats[0]) * (x.status == 0 ? 1 : x.status == FROZEN || x.status == ASLEEP ? .6 : .85);
        }
        return sum / Math.max(1, size[s]);
    }

    // Winning is what counts. What is left and how long it took tell close options apart.
    @Override public double result() {
        double mine = left(0), theirs = left(1);
        return (mine > 0 && theirs <= 0 ? .8 - TURN * Math.min(turns, 20) : 0) + .1 * (1 + mine - theirs);
    }

    private static boolean alive(Side[] side) { return side[0].hp > 0 || side[1].hp > 0 || side[2].hp > 0; }

    // The threes the opponent may bring: the four that look best against all of own.
    private Fighter[][] threes(Fighter[] foe, Fighter[] own, int cap) {
        int n = foe.length;
        if (n <= 3) return new Fighter[][] { foe };
        double[] good = new double[n];
        for (int i = 0; i < n; i++) {
            for (Fighter o : own) {
                sides[0][0].start(foe[i]);
                sides[1][0].start(o);
                good[i] += match(sides[0][0], sides[1][0]);
            }
        }
        Fighter[][] best = new Fighter[4][];
        double[] values = new double[4];
        int count = 0;
        for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) for (int c = b + 1; c < n; c++) {
            if (cap > 0 && foe[a].level + foe[b].level + foe[c].level > cap) continue;
            double x = good[a] + good[b] + good[c];
            int at = count;
            while (at > 0 && values[at - 1] < x) at--;
            if (at == 4) continue;
            for (int k = Math.min(count, 3); k > at; k--) {
                best[k] = best[k - 1];
                values[k] = values[k - 1];
            }
            best[at] = new Fighter[] { foe[a], foe[b], foe[c] };
            values[at] = x;
            if (count < 4) count++;
        }
        return count == 0 ? new Fighter[][] { Arrays.copyOf(foe, 3) } : Arrays.copyOf(best, count);
    }

    private double teams(Fighter[] own, Fighter[][] threes, int games) {
        stop();
        int won = 0;
        for (int g = 0; g < games; g++) {
            Fighter[] foe = threes[g % threes.length];
            if (battle(own, foe, random(Math.min(3, foe.length)))) won++;
        }
        return won / (double) games;
    }

    // Which three of own to bring, the one to begin with first; null when no three are allowed.
    // share[0]: how often they win
    int[] pick(Fighter[] own, Fighter[] foe, int cap, int games, double[] share) {
        int n = own.length;
        Fighter[][] threes = threes(foe, own, cap);
        int[] best = null;
        double top = -1;
        for (int a = 0; a < n; a++) for (int b = a + 1; b < n; b++) for (int c = b + 1; c < n; c++) {
            if (cap > 0 && own[a].level + own[b].level + own[c].level > cap) continue;
            for (int lead = 0; lead < 3; lead++) {
                int[] order = lead == 0 ? new int[] { a, b, c } : lead == 1 ? new int[] { b, a, c } : new int[] { c, a, b };
                Fighter[] team = { own[order[0]], own[order[1]], own[order[2]] };
                double x = teams(team, threes, games);
                if (x + .1 > top) x = (x + 3 * teams(team, threes, 3 * games)) / 4; // a closer look at the good ones
                if (x <= top) continue;
                top = x;
                best = order;
            }
        }
        if (best != null) { // measured again: the best of many looks better than it is
            Fighter[] team = { own[best[0]], own[best[1]], own[best[2]] };
            share[0] = teams(team, threes, 8 * games);
        }
        return best;
    }
}
