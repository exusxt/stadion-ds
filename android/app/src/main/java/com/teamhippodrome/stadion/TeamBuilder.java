package com.teamhippodrome.stadion;

import java.util.Arrays;

// Recommends six Pokémon for a cup, independent of Android. The player brings three of them to each battle, so a team
// is as good as its best three legal ones against each trainer. Against Mewtwo all six fight, one after the other.
// Of the opponents only species and level are used.
final class TeamBuilder {
    static final class Mon {
        int species, level, type1, type2;
        int[] stats=new int[5];              // HP, attack, defense, speed, special
        int[] moves=new int[0];              // numbers in the move table
        int[] base;                          // an opponent's, to raise its level
    }
    static final class Team {
        int[] members;                       // indices of the candidates, the most needed first
        int[] uses;                          // per member: the trainers it is one of the best three against
        int[] bestMoves;                     // per member: two moves, 0 for none
        double[] trainers;                   // 0 to 1, .5 is even
        double value;
    }
    static final double STRONG=.65;
    private static final int KEEP=60, KEEP_LOW=30;

    private final DexIndex dex;
    private final int[][] table;             // moves: type, value, accuracy (panel.h)
    private final Mon[] mons;
    private final Mon[][] foes;
    private final int cap;
    private final boolean all;               // all six fight
    private final double[][][] score;        // [candidate][trainer][opponent]
    private final int[][] favorite;

    TeamBuilder(DexIndex dex, int[][] table, Mon[] mons, Mon[][] foes, int cap, boolean all) {
        this.all=all; this.dex=dex; this.table=table; this.mons=mons; this.foes=foes; this.cap=cap;
        score=new double[mons.length][foes.length][];
        favorite=new int[mons.length][2];
        for (int i=0;i<mons.length;i++) rate(i);
    }

    // An opponent as the game would build an average one: medium genes and half of the possible training.
    static void average(Mon m, int[] base) {
        m.base=base;
        for (int k=0;k<5;k++) m.stats[k]=(2*(base[k]+8)+32)*m.level/100+(k==0 ? m.level+10 : 5);
    }

    // In the Gym Leader Castle the opponents rise to the level of the player's highest Pokémon, from 51 on. So a few
    // highest levels are tried, each only with Pokémon up to it.
    static final class Castle {
        private final Mon[] mons;
        private final int[] tops;
        private final TeamBuilder[] builders;

        Castle(DexIndex dex, int[][] table, Mon[] mons, Mon[][] foes) {
            this.mons=mons;
            int[] levels=new int[mons.length];
            for (int i=0;i<levels.length;i++) levels[i]=mons[i].level;
            Arrays.sort(levels);
            int[] found=new int[5];
            int n=0;
            for (int place : new int[]{1,4,7,13,levels.length+1}) {
                int top=place<=levels.length ? Math.max(50,levels[levels.length-place]) : 50;
                if (n==0 || found[n-1]!=top) found[n++]=top;
            }
            tops=Arrays.copyOf(found,n);
            builders=new TeamBuilder[n];
            for (int k=0;k<n;k++) builders[k]=new TeamBuilder(dex,table,mons,tops[k]>50 ? raised(foes,tops[k]) : foes,0,false);
        }

        private static Mon[][] raised(Mon[][] foes, int level) {
            Mon[][] out=new Mon[foes.length][];
            for (int t=0;t<foes.length;t++) {
                out[t]=new Mon[foes[t].length];
                for (int f=0;f<out[t].length;f++) {
                    Mon from=foes[t][f], m=out[t][f]=new Mon();
                    m.species=from.species; m.type1=from.type1; m.type2=from.type2;
                    m.level=level;
                    average(m,from.base);
                }
            }
            return out;
        }

        Team build(boolean[] allowed) {
            Team best=null;
            for (int k=0;k<tops.length;k++) {
                boolean[] fits=allowed.clone();
                for (int i=0;i<fits.length;i++) fits[i]&=mons[i].level<=tops[k];
                Team team=builders[k].build(fits);
                if (team!=null && (best==null || team.members.length>best.members.length ||
                        team.members.length==best.members.length && team.value>best.value)) best=team;
            }
            return best;
        }
    }

    // The share of the target's HP one hit takes away, before accuracy.
    private double hit(Mon a, Mon d, int type, double power) {
        double effect=dex.multiplier(type,d.type1,d.type2)/4.0;
        if (effect==0 || power<=0) return 0;
        boolean special=type>=8;             // fire and later
        int attack=a.stats[special ? 4 : 1], defense=Math.max(1,d.stats[special ? 4 : 2]);
        double damage=(2*a.level/5+2)*power*attack/defense/50+2;
        if (type==a.type1 || type==a.type2) damage*=1.5;
        return Math.min(1,damage*effect*.92/Math.max(1,d.stats[0]));
    }

    private double attack(Mon a, Mon d, int move) {
        int[] m=table[move];
        double share=m[1]>=0 ? hit(a,d,m[0],m[1])
                : Math.min(1,(m[1]==-1 ? a.level : -m[1])/(double)Math.max(1,d.stats[0]));
        return share*Math.min(1,m[2]/255.0);
    }

    // Its moves are unknown: a solid one of its own types, or a plain Normal move.
    private double answer(Mon foe, Mon own) {
        return Math.max(hit(foe,own,0,65),Math.max(hit(foe,own,foe.type1,80),hit(foe,own,foe.type2,80)));
    }

    private void rate(int i) {
        Mon own=mons[i];
        int[] best=new int[table.length];
        for (int t=0;t<foes.length;t++) {
            score[i][t]=new double[foes[t].length];
            for (int f=0;f<foes[t].length;f++) {
                Mon foe=foes[t][f];
                double mine=0;
                int move=0;
                for (int m : own.moves) {
                    double x=attack(own,foe,m);
                    if (x>mine) { mine=x; move=m; }
                }
                best[move]++;
                double theirs=Math.max(.02,answer(foe,own));
                if (own.stats[3]>foe.stats[3]) mine*=1.15;
                else if (own.stats[3]<foe.stats[3]) theirs*=1.15;
                score[i][t][f]=mine/(mine+theirs);
            }
        }
        best[0]=0;
        for (int k=0;k<2;k++) {
            int top=0;
            for (int m : own.moves) if (best[m]>best[top]) top=m;
            favorite[i][k]=top;
            best[top]=0;
        }
    }

    private double average(int i) {
        double sum=0;
        int n=0;
        for (double[] trainer : score[i]) for (double x : trainer) { sum+=x; n++; }
        return n==0 ? 0 : sum/n;
    }

    // The best three against one trainer. Mostly the best answer to each opponent, a little of the second best.
    private double three(int[] team, int t, int[] out) {
        if (all) return together(team,t);
        double best=-1;
        int n=team.length;
        for (int a=0;a<n;a++) for (int b=a+1;b<n;b++) for (int c=b+1;c<n;c++) {
            if (cap>0 && mons[team[a]].level+mons[team[b]].level+mons[team[c]].level>cap) continue;
            double[] x=score[team[a]][t], y=score[team[b]][t], z=score[team[c]][t];
            double sum=0;
            for (int f=0;f<x.length;f++) {
                double top=Math.max(x[f],Math.max(y[f],z[f]));
                double low=Math.min(x[f],Math.min(y[f],z[f]));
                sum+=.85*top+.15*(x[f]+y[f]+z[f]-top-low);
            }
            sum/=Math.max(1,x.length);
            if (sum>best) {
                best=sum;
                if (out!=null) { out[0]=a; out[1]=b; out[2]=c; }
            }
        }
        return best;
    }

    // One after the other: how many of the opponent the team beats in all, 1 is even.
    private double together(int[] team, int t) {
        double sum=0;
        for (int m : team) for (double x : score[m][t]) sum+=x/Math.max(.02,1-x);
        sum/=Math.max(1,foes[t].length);
        return sum/(sum+1);
    }

    private double value(int[] team) {
        if (cap>0) { // no legal three: closer to one is better
            int[] levels=new int[team.length];
            for (int i=0;i<levels.length;i++) levels[i]=mons[team[i]].level;
            Arrays.sort(levels);
            int over=levels[0]+levels[1]+levels[2]-cap;
            if (over>0) return -over;
        }
        double sum=0, worst=1;
        for (int t=0;t<foes.length;t++) {
            double x=three(team,t,null);
            sum+=x;
            worst=Math.min(worst,x);
        }
        return sum+worst;
    }

    // allowed: which candidates may be used. Null when there are not even three.
    Team build(boolean[] allowed) {
        if (foes.length==0) return null;
        Integer[] order=new Integer[mons.length];
        double[] average=new double[mons.length];
        for (int i=0;i<order.length;i++) { order[i]=i; average[i]=average(i); }
        Arrays.sort(order,(a,b)->Double.compare(average[b],average[a]));
        int[] pool=new int[KEEP+KEEP_LOW];
        int n=0, low=0;
        for (int i : order) { // the best ones, and the best ones that leave room below the level total
            if (!allowed[i]) continue;
            boolean light=cap>0 && mons[i].level<=cap/3 && low<KEEP_LOW;
            if (n-low>=KEEP && !light) continue;
            if (n==pool.length) break;
            if (n-low>=KEEP) low++;
            pool[n++]=i;
        }
        int[] team=new int[6];
        int size=0;
        for (int k=0;k<n && size<6;k++) if (free(team,size,-1,pool[k])) team[size++]=pool[k];
        if (size<3) return null;
        team=Arrays.copyOf(team,size);
        double best=value(team);
        for (int round=0;round<30;round++) {
            int place=-1, with=-1;
            double top=best+1e-9;
            for (int s=0;s<size;s++) {
                int old=team[s];
                for (int k=0;k<n;k++) {
                    if (!free(team,size,s,pool[k])) continue;
                    team[s]=pool[k];
                    double x=value(team);
                    if (x>top) { top=x; place=s; with=pool[k]; }
                }
                team[s]=old;
            }
            if (place<0) break;
            team[place]=with;
            best=top;
        }
        return best<0 ? null : result(team);
    }

    private boolean free(int[] team, int size, int except, int candidate) { // one of each species
        for (int i=0;i<size;i++)
            if (i!=except && mons[team[i]].species==mons[candidate].species) return false;
        return except<0 || team[except]!=candidate;
    }

    private Team result(int[] team) {
        int n=team.length;
        int[] uses=new int[n], pick=new int[3];
        Team r=new Team();
        r.trainers=new double[foes.length];
        r.value=value(team);
        for (int t=0;t<foes.length;t++) {
            r.trainers[t]=three(team,t,pick);
            if (all) for (int i=0;i<n;i++) uses[i]++;
            else for (int p : pick) uses[p]++;
        }
        Integer[] order=new Integer[n];
        for (int i=0;i<n;i++) order[i]=i;
        Arrays.sort(order,(a,b)->uses[b]-uses[a]);
        r.members=new int[n];
        r.uses=new int[n];
        r.bestMoves=new int[2*n];
        for (int i=0;i<n;i++) {
            int m=order[i];
            r.members[i]=team[m];
            r.uses[i]=uses[m];
            r.bestMoves[2*i]=favorite[team[m]][0];
            r.bestMoves[2*i+1]=favorite[team[m]][1];
        }
        return r;
    }
}
