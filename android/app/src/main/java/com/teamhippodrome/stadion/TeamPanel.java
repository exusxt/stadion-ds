package com.teamhippodrome.stadion;

import android.graphics.Canvas;
import android.graphics.RectF;
import org.json.JSONArray;

// The optional team helper: the order screen, where the own cards keep the plain layout's actions, and the
// recommendation at the switch question.
final class TeamPanel {
    static final int FOE=40; // touch codes 40-45, never sent to the game
    private static final int TEXT=BattlePanel.Board.TEXT, DIM=BattlePanel.Board.DIM,
            GOLD=BattlePanel.Board.GOLD, GREEN=0xff54d68a, WARN=0xffff9269;
    private final BattlePanel.Board board;
    private JSONArray source;
    private String foeKey="", picked="";                 // picked: whom the suggested three are for
    private int selected=-1, stars, lead;
    private TeamHelper.Matchup[][] table;

    TeamPanel(BattlePanel.Board board) { this.board=board; }

    void clear() { source=null; selected=-1; }

    void tap(int code) { selected=selected==code-FOE ? -1 : code-FOE; }

    private static boolean known(int species) { return species>=1 && species<=151; }

    // Runs once per published change (a pick or a new screen), not per frame.
    private boolean load(JSONArray data, Pokedex dex) {
        if (source==data) return table!=null;
        source=data;
        table=null;
        JSONArray helper=data.optJSONArray(9);
        if (helper==null || helper.length()<4) return false;
        JSONArray own=helper.optJSONArray(2), foes=helper.optJSONArray(3);
        int n=own.length(), m=foes.length();
        if (n==0 || n>6 || m==0 || m>6 || n!=data.optJSONArray(1).length()) return false;
        for (int i=0;i<n;i++) if (!known(own.optJSONArray(i).optInt(0))) return false;
        for (int i=0;i<m;i++) if (!known(foes.optJSONArray(i).optInt(1))) return false;
        String key=foes.toString();
        if (!key.equals(foeKey)) { foeKey=key; selected=-1; }
        TeamHelper.Matchup[][] result=new TeamHelper.Matchup[n][m];
        for (int i=0;i<n;i++) {
            JSONArray mon=own.optJSONArray(i), attacks=mon.optJSONArray(2), entry=dex.entries[mon.optInt(0)];
            int[] moves=new int[attacks.length()];
            for (int k=0;k<moves.length;k++) moves[k]=type(attacks.optJSONArray(k));
            for (int f=0;f<m;f++) {
                JSONArray foe=dex.entries[foes.optJSONArray(f).optInt(1)];
                result[i][f]=TeamHelper.rate(dex.index,moves,entry.optInt(2),entry.optInt(3),foe.optInt(2),foe.optInt(3));
            }
        }
        if (helper.optInt(0)==3 && n>3) suggest(helper,own,foes,dex);
        else { picked=""; stars=0; }
        table=result;
        return true;
    }

    // The three that win the most calculated battles, and who of them begins. It takes a moment, so the stars follow.
    private void suggest(JSONArray helper, JSONArray own, JSONArray foes, Pokedex dex) {
        String key=helper.toString();
        if (key.equals(picked)) return;
        picked=key;
        stars=0;
        final Duel.Fighter[] mine=fighters(own,0,1,dex), theirs=fighters(foes,1,2,dex);
        final Duel.Rules rules=new Duel.Rules();
        rules.sleep=helper.optInt(4);
        rules.rechargeOnKnockout=helper.optBoolean(5);
        final DexIndex index=dex.index;
        final int cap=helper.optInt(1);
        TeamPick.background(() -> {
            int[] three=new Duel(index,rules).pick(mine,theirs,cap,100,new double[1]);
            board.post(() -> {
                if (three==null || !key.equals(picked)) return;
                for (int i : three) stars|=1<<i;
                lead=three[0];
                board.invalidate();
            });
        });
    }

    private static Duel.Fighter[] fighters(JSONArray list, int species, int level, Pokedex dex) {
        Duel.Fighter[] out=new Duel.Fighter[list.length()];
        for (int i=0;i<out.length;i++) {
            JSONArray mon=list.optJSONArray(i), stats=mon.optJSONArray(3), rows=mon.optJSONArray(4), entry=dex.entries[mon.optInt(species)];
            Duel.Fighter f=out[i]=new Duel.Fighter();
            f.species=mon.optInt(species);
            f.level=mon.optInt(level);
            f.type1=entry.optInt(2);
            f.type2=entry.optInt(3);
            f.baseSpeed=entry.optJSONArray(4).optInt(3);
            for (int k=0;k<5;k++) f.stats[k]=Math.max(1,stats.optInt(k));
            int[][] moves=new int[4][];
            int n=0;
            for (int k=0;k<4;k++) {
                JSONArray row=rows.optJSONArray(k);
                if (row.optInt(0)!=0) moves[n++]=Duel.move(row.optInt(0),type(row),row.optInt(2),row.optInt(3),row.optInt(4));
            }
            f.moves=java.util.Arrays.copyOf(moves,n);
        }
        return out;
    }

    // The game's move types leave a gap for Steel, the chart does not.
    private static int type(JSONArray move) {
        int t=move.optInt(1);
        t=t>8 ? t-1 : t;
        return t>=0 && t<DexIndex.TYPES ? t : 0;
    }

    private void types(Canvas c, Pokedex dex, JSONArray entry, float x, float y, float w, float size, boolean center) {
        int a=entry.optInt(2), b=entry.optInt(3);
        String second=b==a ? "" : dex.types[b], slash=b==a ? "" : " / ";
        float width=board.measure(dex.types[a]+slash+second,size);
        if (width>w) { size*=w/width; width=w; }
        if (center) x+=(w-width)/2;
        x+=board.label(c,dex.types[a],x,y,w,size,dex.color(a));
        if (b!=a) {
            x+=board.label(c,slash,x,y,w,size,DIM);
            board.label(c,second,x,y,w,size,dex.color(b));
        }
    }

    private static String[] words(int region) {
        switch (region) {
            case 5: return new String[]{"Conseil","fort","faible","faible à","subit","commence"};
            case 6: return new String[]{"Vorschlag","stark","schwach","schwach gegen","erhält","beginnt"};
            case 7: return new String[]{"Sugerencia","fuerte","débil","débil a","recibe","empieza"};
            case 8: return new String[]{"Consiglio","forte","debole","debole a","subisce","inizia"};
            case 9: return new String[]{"おすすめ","有利","不利","弱点","被ダメ","先発"};
            default: return new String[]{"Suggested","strong","weak","weak to","takes","starts"};
        }
    }

    private void header(Canvas c, Pokedex dex, JSONArray foes, String[] words) {
        if (selected<0) {
            board.label(c,"1P",20,34,56,24,GOLD);
            if (stars==0) board.label(c,"STADION  DS",82,34,160,22,TEXT);
            else {
                float x=82+board.label(c,"★ "+words[0],82,34,140,19,GOLD)+20;
                board.label(c,"★1 "+words[5],x,34,380-x,19,GOLD);
            }
            board.label(c,"▲ "+words[1],400,34,95,19,GREEN);
            board.label(c,"▼ "+words[2],508,34,130,19,WARN);
            return;
        }
        JSONArray foe=foes.optJSONArray(selected), entry=dex.entries[foe.optInt(1)];
        float x=20+board.label(c,foe.optString(0),20,34,150,23,TEXT)+16;
        x+=board.label(c,words[3],x,34,120,18,DIM)+12;
        String[] weak=new String[DexIndex.TYPES];
        float total=0;
        for (int t=0;t<weak.length;t++) {
            int q=dex.index.multiplier(t,entry.optInt(2),entry.optInt(3));
            if (q>4) total+=board.measure(weak[t]=dex.types[t]+" "+PanelPlus.matchup(q),19)+12;
        }
        // Up to seven weaknesses share the room before the L button.
        float scale=Math.min(1,(646-x)/Math.max(1,total));
        for (int t=0;t<weak.length;t++)
            if (weak[t]!=null) x+=board.label(c,weak[t],x,34,646,19*scale,dex.color(t))+12*scale;
    }

    boolean draw(Canvas c, JSONArray data, Pokedex dex, int region) {
        if (!load(data,dex)) return false;
        JSONArray team=data.optJSONArray(1), own=data.optJSONArray(9).optJSONArray(2), foes=data.optJSONArray(9).optJSONArray(3);
        String[] words=words(region);
        header(c,dex,foes,words);
        board.box(c,new RectF(656,10,784,57),36,false);
        board.label(c,"L   ↶",688,34,84,24,TEXT);
        for (int f=0;f<foes.length();f++) {
            JSONArray foe=foes.optJSONArray(f), entry=dex.entries[foe.optInt(1)];
            float x=16+f*129.2f;
            RectF cell=new RectF(x,68,x+122,180);
            board.box(c,cell,FOE+f,false);
            if (f==selected) board.ring(c,cell,GOLD);
            board.picture(c,entry.optInt(1),x+34,97,54);
            float width=Math.min(110,board.measure(foe.optString(0),18));
            board.label(c,foe.optString(0),x+61-width/2,138,110,18,TEXT);
            types(c,dex,entry,x+5,162,112,16,true);
        }
        for (int i=0;i<team.length();i++) {
            JSONArray card=team.optJSONArray(i), entry=dex.entries[own.optJSONArray(i).optInt(0)];
            float x=16+i%2*390, y=190+i/2*131;
            board.box(c,new RectF(x,y,x+378,y+121),card.optInt(7),card.optBoolean(8));
            board.picture(c,card.optInt(6),x+10,y+60,70);
            board.label(c,card.optString(0),x+92,y+25,185,24,TEXT);
            if ((stars & 1<<i)!=0) board.label(c,i==lead ? "★1" : "★",x+282,y+25,38,24,GOLD);
            board.label(c,BattlePanel.Board.PICK[i],x+324,y+25,44,20,GOLD);
            types(c,dex,entry,x+92,y+54,250,18,false);
            if (selected<0) overview(c,dex,foes,table[i],x+92,y+91);
            else matchup(c,dex,own.optJSONArray(i).optJSONArray(2),table[i][selected],words[4],x,y+91);
        }
        return true;
    }

    private void overview(Canvas c, Pokedex dex, JSONArray foes, TeamHelper.Matchup[] row, float x, float y) {
        for (int verdict=1;verdict>=-1;verdict-=2) {
            boolean any=false;
            for (int f=0;f<row.length;f++) {
                if (row[f].verdict!=verdict) continue;
                if (!any) x+=board.label(c,verdict>0?"▲":"▼",x,y,30,19,verdict>0?GREEN:WARN)+5;
                any=true;
                board.picture(c,dex.entries[foes.optJSONArray(f).optInt(1)].optInt(1),x,y,34);
                x+=36;
            }
            if (any) x+=10;
        }
    }

    private void matchup(Canvas c, Pokedex dex, JSONArray attacks, TeamHelper.Matchup m, String takes, float x, float y) {
        float left=x+92;
        if (m.move>=0) {
            JSONArray move=attacks.optJSONArray(m.move);
            left+=board.label(c,move.optString(0),left,y,130,19,dex.color(type(move)))+8;
            board.label(c,PanelPlus.matchup(m.attack),left,y,34,22,m.attack>4?GREEN:m.attack<4?WARN:DIM);
        } else board.label(c,"—",left,y,34,22,DIM);
        board.label(c,takes,x+266,y,50,17,DIM);
        board.label(c,PanelPlus.matchup(m.defense),x+320,y,30,22,m.defense>4?WARN:m.defense<4?GREEN:DIM);
        if (m.verdict!=0) board.label(c,m.verdict>0?"▲":"▼",x+352,y,22,19,m.verdict>0?GREEN:WARN);
    }

    // low HP, asleep, frozen, stats raised, nothing better
    private static String[] reasons(int region) {
        switch (region) {
            case 5: return new String[]{"PV faibles","endormi","gelé","stats augmentées","aucun meilleur choix"};
            case 6: return new String[]{"wenig KP","schläft","eingefroren","Statuswerte erhöht","kein Wechsel ist besser"};
            case 7: return new String[]{"pocos PS","dormido","congelado","características subidas","ningún cambio mejor"};
            case 8: return new String[]{"pochi PS","addormentato","congelato","statistiche aumentate","nessun cambio migliore"};
            case 9: return new String[]{"HPが少ない","ねむり","こおり","能力アップ中","交代は不要"};
            default: return new String[]{"low HP","asleep","frozen","stats raised","no better switch"};
        }
    }

    // The switch question with an announced opponent: the recommended team row, -1 without advice.
    static int advised(JSONArray data) {
        JSONArray advice=data.optJSONArray(10), team=data.optJSONArray(1);
        return advice==null || advice.length()==0 || advice.length()!=team.length() || active(team)<0 ? -1
                : advise(team,advice,advice.optJSONArray(active(team)).optBoolean(4));
    }

    private static int active(JSONArray team) {
        for (int i=0;i<team.length();i++) if (team.optJSONArray(i).optBoolean(5)) return i;
        return -1;
    }

    private static int advise(JSONArray team, JSONArray advice, boolean raised) {
        int n=team.length();
        int[] attack=new int[n], defense=new int[n], hp=new int[n], max=new int[n], status=new int[n];
        for (int i=0;i<n;i++) {
            attack[i]=advice.optJSONArray(i).optInt(0);
            defense[i]=advice.optJSONArray(i).optInt(1);
            hp[i]=team.optJSONArray(i).optInt(2);
            max[i]=team.optJSONArray(i).optInt(3);
            status[i]=team.optJSONArray(i).optInt(4);
        }
        return TeamHelper.advise(attack,defense,hp,max,status,active(team),raised);
    }

    void advice(Canvas c, JSONArray data, int row, int region, String stay, String change) {
        JSONArray team=data.optJSONArray(1), advice=data.optJSONArray(10);
        int active=active(team);
        String[] reasons=reasons(region);
        String name=team.optJSONArray(active).optString(0);
        board.box(c,new RectF(406,466,784,578),0,false);
        board.label(c,"★ "+(row==active ? stay : change+": "+team.optJSONArray(row).optString(0)),424,488,344,23,GOLD);
        numbers(c,advice.optJSONArray(row),region,424,522);
        if (row==active) {
            boolean raised=advice.optJSONArray(active).optBoolean(4) && advise(team,advice,false)!=active;
            board.label(c,reasons[raised ? 3 : 4],424,555,344,18,DIM);
            return;
        }
        JSONArray card=team.optJSONArray(active);
        int condition=TeamHelper.condition(card.optInt(2),card.optInt(3),card.optInt(4));
        float x=424+board.label(c,name+"  ",424,555,150,18,DIM);
        if (condition!=TeamHelper.FINE) board.label(c,reasons[condition-1],x,555,768-x,18,WARN);
        else {
            JSONArray mine=advice.optJSONArray(active);
            x+=board.label(c,PanelPlus.matchup(mine.optInt(0)),x,555,40,18,DIM)+14;
            x+=board.label(c,words(region)[4],x,555,80,17,DIM)+8;
            board.label(c,PanelPlus.matchup(mine.optInt(1)),x,555,40,18,mine.optInt(1)>4?WARN:DIM);
        }
    }

    private void numbers(Canvas c, JSONArray a, int region, float x, float y) {
        int attack=a.optInt(0), defense=a.optInt(1);
        String move=a.optString(2);
        x+=board.label(c,move.isEmpty() ? "—" : move,x,y,190,20,move.isEmpty() ? DIM : board.typeColor(a.optInt(3)))+8;
        if (!move.isEmpty()) board.label(c,PanelPlus.matchup(attack),x,y,40,21,attack>4?GREEN:attack<4?WARN:DIM);
        board.label(c,words(region)[4],672,y,54,17,DIM);
        board.label(c,PanelPlus.matchup(defense),734,y,36,21,defense>4?WARN:defense<4?GREEN:DIM);
    }
}
