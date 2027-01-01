package com.teamhippodrome.stadion;

import android.graphics.*;
import android.text.*;
import org.json.*;
import java.util.Arrays;

// The running mini-game on the panel: how it is played, in the game's own words, the time and how everybody does.
final class MiniGames {
    private static native int[] state(); // the fields of DsMiniGame (panel.h), null outside the games
    private static native byte[] texts();

    private static final int GAME=0, PHASE=1, PAUSED=2, SECONDS=3, TOURNAMENT=4, GOAL=5, LEVEL=6, HUMAN=7, WINS=11, SCORE=15, EXTRA=19, RECORD=23, FRESH=24;
    private static final int HELP=0, RESULT=3;
    private static final int TIME=0, TITLE_WINS=1, WEAK=3, BEST=7, NEW=8, SEQUENCE=9; // in the shared texts
    private static final int GREEN=0xff54d68a, RED=0xffe5484d;
    private static final int[] COLORS={0xff7ba0ff,0xff5fd06a,0xffff7a70,0xffe8b83e}; // as the game marks the four

    private final BattlePanel.Board board;
    private int[] now;
    private String title="";
    private String[] help={}, actions={}, shared={};

    MiniGames(BattlePanel.Board board) { this.board=board; }

    boolean active() { return now!=null; }
    boolean helps() { return active() && now[PHASE]==HELP; }
    // The game wants its own buttons. Before it, in its pause menu and after it, it takes the usual ones.
    int playing() { return active() && now[PAUSED]==0 && now[PHASE]!=HELP && now[PHASE]!=RESULT ? now[GAME] : 0; }
    boolean menu() { return active() && !helps() && playing()==0; }

    boolean poll() {
        int[] next=state();
        if (Arrays.equals(now,next)) return false;
        if (next!=null && (now==null || now[GAME]!=next[GAME])) {
            try {
                JSONArray a=new JSONArray(new String(texts(),java.nio.charset.StandardCharsets.UTF_8));
                title=a.getString(0);
                help=strings(a.getJSONArray(1));
                actions=strings(a.getJSONArray(2));
                shared=strings(a.getJSONArray(3));
            } catch (JSONException invalid) { next=null; }
        }
        now=next;
        return true;
    }

    private static String[] strings(JSONArray a) throws JSONException {
        String[] s=new String[a.length()];
        for (int i=0;i<s.length;i++) s[i]=MiniText.join(a.getString(i));
        return s;
    }

    private void right(Canvas c, String s, float x, float y, float w, float size, int color) {
        board.label(c,s,x-Math.min(w,board.measure(s,size)),y,w,size,color);
    }

    // h: of the panel's 600 what is free
    void draw(Canvas c, Pokedex dex, float h) {
        JSONArray mon=dex.entries[MiniText.species(now[GAME])];
        if (mon!=null) board.picture(c,mon.optInt(1),14,46,76);
        boolean clock=now[SECONDS]>=0;
        float room=clock ? 500 : 672;
        if (now[RECORD]>0) {
            boolean fresh=now[FRESH]!=0;
            String word=shared[fresh ? NEW : now[GAME]==MiniText.CLEFAIRY ? SEQUENCE : BEST], value=MiniText.record(now[GAME],now[RECORD]);
            float w=Math.min(200,Math.max(board.measure(word,18),board.measure(value,28))), edge=104+room+(clock ? 0 : 8);
            right(c,word,edge,30,w,18,fresh ? GREEN : BattlePanel.Board.DIM);
            right(c,value,edge,61,w,28,fresh ? GREEN : BattlePanel.Board.GOLD);
            room-=w+18;
        }
        board.label(c,title,104,34,room,30,BattlePanel.Board.TEXT);
        String rule="";
        boolean com=false;
        for (int i=0;i<4;i++) com|=now[HUMAN+i]==0;
        if (now[TOURNAMENT]!=0) rule=shared[TITLE_WINS].replace("#01",Integer.toString(now[GOAL]));
        if (com && now[LEVEL]>=0 && now[LEVEL]<4) rule+=(rule.isEmpty() ? "COM: " : "   ·   COM: ")+shared[WEAK+now[LEVEL]];
        board.label(c,rule,104,69,room,19,BattlePanel.Board.DIM);
        if (clock) {
            right(c,shared[TIME],694,46,80,20,BattlePanel.Board.DIM);
            right(c,Integer.toString(now[SECONDS]),784,46,80,52,now[SECONDS]<=5 ? RED : BattlePanel.Board.GOLD);
        }
        float top=92;
        if (!helps()) {
            float cards=Math.min(146,h-top-10);
            scores(c,top,cards);
            top+=cards+14;
        }
        if (h-top>150) howTo(c,top,h-12);
    }

    private void scores(Canvas c, float top, float h) {
        int best=0, worst=Integer.MAX_VALUE;
        for (int i=0;i<4;i++) {
            best=Math.max(best,now[SCORE+i]);
            worst=Math.min(worst,now[SCORE+i]);
        }
        char unit=MiniText.unit(now[GAME]);
        for (int i=0;i<4;i++) {
            float x=14+i*196, mid=top+h/2;
            int score=now[SCORE+i];
            boolean human=now[HUMAN+i]!=0;
            RectF b=new RectF(x,top,x+184,top+h);
            board.surface(c,b.left,b.top,b.right,b.bottom,BattlePanel.Board.CARD,human,false);
            if (score==best && best>worst) board.ring(c,b,BattlePanel.Board.GOLD);
            board.label(c,human ? (i+1)+"P" : "COM",x+14,top+26,70,21,COLORS[i]);
            // the plates of the same kind in a row
            if (unit=='¥' && now[EXTRA+i]>1 && now[PHASE]!=RESULT) right(c,"×"+now[EXTRA+i],x+170,top+26,70,24,BattlePanel.Board.GOLD);
            String value=unit=='%' ? score+" %" : unit=='#' ? Integer.toString(score) : unit+Integer.toString(score);
            board.label(c,value,x+14,mid+4,156,38,BattlePanel.Board.TEXT);
            if (unit=='%') board.meter(c,x+14,mid+31,156,score/100f,
                    MiniText.life(now[GAME]) ? BattlePanel.Board.life(score/100f) : GREEN);
            if (now[TOURNAMENT]!=0) {
                StringBuilder wins=new StringBuilder();
                for (int n=0;n<now[GOAL] && n<9;n++) wins.append(n<now[WINS+i] ? '★' : '☆');
                board.label(c,wins.toString(),x+14,top+h-19,156,20,BattlePanel.Board.GOLD);
            }
        }
    }

    private void howTo(Canvas c, float top, float bottom) {
        board.surface(c,14,top,786,bottom,BattlePanel.Board.CARD,false,false);
        // what the buttons do
        String[] keys=MiniText.keys(now[GAME]);
        float x=32, y=bottom-38;
        for (int i=0;i<keys.length;i++) {
            float w=Math.max(48,board.measure(keys[i],23)+28);
            board.surface(c,x,y-24,x+w,y+24,0xff2b46a8,false,false);
            if (keys[i].isEmpty()) board.stick(c,x+w/2,y);
            else board.label(c,keys[i],x+(w-board.measure(keys[i],23))/2,y,w,23,BattlePanel.Board.TEXT);
            x+=w+12;
            x+=board.label(c,actions[i],x,y,(786-32)/2f-w-26,23,BattlePanel.Board.TEXT)+34;
        }
        StringBuilder all=new StringBuilder();
        for (String line : help) all.append(all.length()==0 ? "" : "\n").append(line);
        float room=bottom-76-(top+18);
        TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        text.setColor(BattlePanel.Board.TEXT);
        StaticLayout layout;
        int size=31;
        do {
            text.setTextSize(size--);
            layout=StaticLayout.Builder.obtain(all,0,all.length(),text,736).setLineSpacing(4,1).build();
        } while (layout.getHeight()>room && size>12);
        c.save();
        c.translate(32,top+18);
        layout.draw(c);
        c.restore();
    }
}
