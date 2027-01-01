package com.teamhippodrome.stadion;

import org.json.JSONArray;

// The command menu's extras: what blocks a move or a switch (always), and the optional advice for this turn.
final class BattleHints {
    static final int PASS=14; // touch code: goes on without a move of one's own choice

    // As DS_LOCK_* in src/port/ds/panel.h
    private static final int BIDE=6, HELD=11;
    // hu_status to Duel's
    private static final int[] STATUS={0,Duel.ASLEEP,Duel.POISONED,Duel.TOXIC_POISON,Duel.PARALYZED,Duel.FROZEN,Duel.BURNED};

    private final BattlePanel.Board board;
    private String key="";
    private Thread worker;
    private int[] rows={};          // the team rows of the options' switches
    private BattleAdvice.Advice advice;

    BattleHints(BattlePanel.Board board) { this.board=board; }

    static int lock(JSONArray data) { return data.optInt(12); }
    static boolean canPass(JSONArray data) { return lock(data)>=BIDE; }
    static boolean blocked(JSONArray move) { return move.optBoolean(8); }
    static boolean usable(JSONArray data, JSONArray move) { return lock(data)==0 && !blocked(move) && move.optInt(1)>0; }

    void clear() {
        if (worker!=null) worker.interrupt();
        worker=null;
        advice=null;
        key="";
    }

    // Once per published change. The result follows a moment later.
    void update(JSONArray data, DexIndex dex, JSONArray[] entries) {
        JSONArray battle=data==null || data.optBoolean(0) ? null : data.optJSONArray(11);
        if (battle==null || battle.length()<10 || dex==null) { clear(); return; }
        final String now=battle.toString();
        if (now.equals(key)) return;
        clear();
        key=now;
        final Duel.Position p=new Duel.Position();
        final Duel.Rules rules=new Duel.Rules();
        final DexIndex chart=new DexIndex();
        if (!read(battle,lock(data)==HELD,p,rules,chart,entries)) return;
        worker=TeamPick.background(() -> {
            Duel duel=new Duel(chart,rules);
            duel.position(p);
            BattleAdvice.Advice found=BattleAdvice.find(duel,duel.options(),Duel.SWITCH);
            board.post(() -> {
                if (!now.equals(key)) return;
                advice=found;
                board.invalidate();
            });
        });
    }

    private static boolean read(JSONArray battle, boolean held, Duel.Position p, Duel.Rules rules, DexIndex chart, JSONArray[] entries) {
        String halves=battle.optString(3);
        JSONArray own=battle.optJSONArray(8), foes=battle.optJSONArray(9);
        int types=DexIndex.TYPES;
        if (halves.length()!=types*types || own.length()==0 || foes.length()==0) return false;
        for (int i=0;i<types*types;i++) chart.chart[i/types][i%types]=(halves.charAt(i)-'0')*5;
        p.replacing=battle.optBoolean(0);
        p.trapped=held;
        rules.sleep=battle.optInt(1);
        rules.rechargeOnKnockout=battle.optBoolean(2);
        p.hiddenCount=battle.optInt(4);
        p.active=p.foeActive=-1;
        p.own=new Duel.Now[own.length()];
        for (int i=0;i<p.own.length;i++) {
            JSONArray f=own.optJSONArray(i);
            p.own[i]=fighter(f,true,entries);
            if (p.own[i]==null) return false;
            if (f.optBoolean(14)) p.active=i;
        }
        Duel.Now[] seen=new Duel.Now[foes.length()];
        Duel.Fighter[] hidden=new Duel.Fighter[foes.length()];
        int n=0, m=0;
        for (int i=0;i<seen.length;i++) {
            JSONArray f=foes.optJSONArray(i);
            Duel.Now x=fighter(f,false,entries);
            if (x==null) return false;
            if (!f.optBoolean(14) && (f.optInt(10) & 32)==0) { hidden[m++]=x.f; continue; }
            if (f.optBoolean(14)) {
                p.foeActive=n;
                x.f.noFreeze=battle.optBoolean(5);
                x.f.second=battle.optInt(6);
                x.f.secondAttack=battle.optBoolean(7);
            }
            seen[n++]=x;
        }
        p.foe=java.util.Arrays.copyOf(seen,n);
        p.hidden=java.util.Arrays.copyOf(hidden,m);
        return p.active>=0 && p.foeActive>=0 && (p.replacing || p.foe[p.foeActive].hp>0);
    }

    // As fighter() in panel.cpp writes it
    private static Duel.Now fighter(JSONArray a, boolean own, JSONArray[] entries) {
        int species=a.optInt(0);
        if (species<1 || species>151 || a.optInt(1)==0) return null;
        Duel.Now now=new Duel.Now();
        Duel.Fighter f=now.f=new Duel.Fighter();
        f.species=species;
        f.level=a.optInt(1);
        f.type1=a.optJSONArray(2).optInt(0);
        f.type2=a.optJSONArray(2).optInt(1);
        f.baseSpeed=entries[species].optJSONArray(4).optInt(3);
        for (int k=0;k<5;k++) f.stats[k]=Math.max(1,a.optJSONArray(3).optInt(k));
        now.hp=Math.min(a.optInt(4),f.stats[0]);
        int status=a.optInt(5);
        now.status=status>0 && status<STATUS.length ? STATUS[status] : 0;
        now.poison=a.optInt(6);
        JSONArray rows=a.optJSONArray(8);
        int n=rows.length();
        while (n>0 && rows.optJSONArray(n-1).optInt(0)==0) n--;
        f.moves=new int[n][]; // (an empty place in between stays one: the options are places)
        if (own) now.pp=new int[n];
        for (int k=0;k<n;k++) {
            JSONArray m=rows.optJSONArray(k);
            f.moves[k]=Duel.move(m.optInt(0),m.optInt(1),m.optInt(2),m.optInt(3),m.optInt(4));
            if (own) now.pp[k]=k<4 && m.optInt(0)!=0 ? a.optJSONArray(7).optInt(k) : 0;
            if (m.optInt(0)!=0 && m.optInt(0)==a.optInt(13)) now.charging=f.moves[k];
        }
        for (int k=0;k<6;k++) now.stages[k+1]=a.optJSONArray(9).optInt(k);
        int flags=a.optInt(10);
        now.confused=(flags & 1)!=0;
        now.seeded=(flags & 2)!=0;
        now.reflect=(flags & 4)!=0;
        now.screen=(flags & 8)!=0;
        now.recharging=(flags & 16)!=0;
        now.disabled=a.optInt(11)-1;
        now.substitute=a.optInt(12);
        return now;
    }

    // The place of the best move, -1 for none
    int move() { return advice==null || advice.move<0 ? -1 : advice.options[advice.move]; }
    // The team row to send in, -1 when staying is better
    int change() { return advice==null || advice.best<0 || advice.options[advice.best]<Duel.SWITCH ? -1 : advice.options[advice.best]-Duel.SWITCH; }

    // ---- texts ----

    static String disabled(int region) {
        switch (region) {
            case 5: return "bloquée";
            case 6: return "blockiert";
            case 7: return "bloqueado";
            case 8: return "bloccata";
            case 9: return "つかえない";
            default: return "disabled";
        }
    }

    // Recharging, rampage, charging, Rage, Bide without a menu, Bide, holding, asleep, frozen, no moves left, held
    static String reason(int region, int lock) {
        String[] t;
        switch (region) {
            case 5: t=new String[]{"Doit se reposer","Continue d’attaquer","Attaque préparée","Continue d’attaquer","Patiente","Patiente","Tient l’adversaire","Endormi","Gelé","Plus d’attaque disponible","Pris au piège"}; break;
            case 6: t=new String[]{"Muss sich erholen","Greift weiter an","Attacke läuft","Greift weiter an","Wartet ab","Wartet ab","Hält den Gegner fest","Schläft","Eingefroren","Keine Attacke mehr einsetzbar","Wird festgehalten"}; break;
            case 7: t=new String[]{"Debe descansar","Sigue atacando","Ataque en curso","Sigue atacando","Espera","Espera","Retiene al rival","Dormido","Congelado","No quedan movimientos","Atrapado"}; break;
            case 8: t=new String[]{"Deve riposare","Continua ad attaccare","Attacco in corso","Continua ad attaccare","Attende","Attende","Trattiene il nemico","Addormentato","Congelato","Nessuna mossa disponibile","Intrappolato"}; break;
            case 9: t=new String[]{"はんどうで うごけない","こうげきを つづける","わざの とちゅう","こうげきを つづける","がまんしている","がまんしている","あいてを しめつけている","ねむっている","こおっている","だせる わざが ない","しめつけられている"}; break;
            default: t=new String[]{"Must recharge","Keeps attacking","Attack under way","Keeps attacking","Biding its time","Biding its time","Holding the opponent","Asleep","Frozen","No moves left","Held by the opponent"}; break;
        }
        return lock>0 && lock<=t.length ? t[lock-1] : "";
    }

    static String pass(int region, int lock) {
        boolean struggle=lock==10;
        switch (region) {
            case 5: return struggle ? "Lutte" : "Continuer";
            case 6: return struggle ? "Verzweifler" : "Weiter";
            case 7: return struggle ? "Combate" : "Continuar";
            case 8: return struggle ? "Scontro" : "Continua";
            case 9: return struggle ? "わるあがき" : "つづける";
            default: return struggle ? "Struggle" : "Continue";
        }
    }
}
