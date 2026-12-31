package com.teamhippodrome.stadion;

import android.graphics.Canvas;
import android.graphics.RectF;
import org.json.JSONArray;

// The optional team helper on the order screen. The own cards keep the plain layout's actions.
final class TeamPanel {
    static final int FOE=40; // touch codes 40-45, never sent to the game
    private static final int TEXT=BattlePanel.Board.TEXT, DIM=BattlePanel.Board.DIM,
            GOLD=BattlePanel.Board.GOLD, GREEN=0xff54d68a, WARN=0xffff9269;
    private final BattlePanel.Board board;
    private JSONArray source;
    private String foeKey="";
    private int selected=-1, stars;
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
        int[] levels=new int[n];
        TeamHelper.Matchup[][] result=new TeamHelper.Matchup[n][m];
        for (int i=0;i<n;i++) {
            JSONArray mon=own.optJSONArray(i), attacks=mon.optJSONArray(2), entry=dex.entries[mon.optInt(0)];
            levels[i]=mon.optInt(1);
            int[] moves=new int[attacks.length()];
            for (int k=0;k<moves.length;k++) moves[k]=type(attacks.optJSONArray(k));
            for (int f=0;f<m;f++) {
                JSONArray foe=dex.entries[foes.optJSONArray(f).optInt(1)];
                result[i][f]=TeamHelper.rate(dex.index,moves,entry.optInt(2),entry.optInt(3),foe.optInt(2),foe.optInt(3));
            }
        }
        stars=helper.optInt(0)==3 && n>3 ? TeamHelper.suggest(result,levels,helper.optInt(1)) : 0;
        table=result;
        return true;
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
            case 5: return new String[]{"Conseil","fort","faible","faible à","subit"};
            case 6: return new String[]{"Vorschlag","stark","schwach","schwach gegen","erhält"};
            case 7: return new String[]{"Sugerencia","fuerte","débil","débil a","recibe"};
            case 8: return new String[]{"Consiglio","forte","debole","debole a","subisce"};
            case 9: return new String[]{"おすすめ","有利","不利","弱点","被ダメ"};
            default: return new String[]{"Suggested","strong","weak","weak to","takes"};
        }
    }

    private void header(Canvas c, Pokedex dex, JSONArray foes, String[] words) {
        if (selected<0) {
            board.label(c,"1P",20,34,56,24,GOLD);
            board.label(c,"STADION  DS",82,34,160,22,TEXT);
            if (stars!=0) board.label(c,"★ "+words[0],262,34,125,19,GOLD);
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
            if ((stars & 1<<i)!=0) board.label(c,"★",x+288,y+25,30,24,GOLD);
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
}
