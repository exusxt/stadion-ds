package com.teamhippodrome.stadion;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;

// Bottom-screen reference. Touch targets stay entirely separate from N64 inputs.
final class Pokedex {
    static final int HEIGHT=540;
    private static final int TEXT=0xffe6e9ee, GOLD=0xfff0b429, DIM=0xffa4afbe,
            GREEN=0xff54d68a, CARD=0xff1b222d, ACTIVE=0xff193b30;
    private static final int HOME=0, LIST=1, ENTRY=2, SEARCH=3, TYPES=4;
    private static final int PAGE=12, KEYS=40;
    private final BattlePanel.Board board;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final DexIndex index=new DexIndex();
    private final JSONArray[] entries=new JSONArray[152];
    private final String[] types=new String[15];
    private final String[] labels;
    private final String[] stats;
    private int screen, page, selected=1, opponent, type, keyboard;
    private boolean defense, follow;
    private String query="";
    private final ArrayList<RectF> buttons=new ArrayList<>();
    private final ArrayList<Runnable> actions=new ArrayList<>();
    private int pressed=-1;

    Pokedex(BattlePanel.Board board, JSONArray root, int region) throws JSONException {
        this.board=board;
        JSONArray list=root.getJSONArray(0), names=root.getJSONArray(1), chart=root.getJSONArray(2);
        for (int i=0;i<15;i++) {
            types[i]=names.getString(i);
            JSONArray row=chart.getJSONArray(i);
            for (int j=0;j<15;j++) index.chart[i][j]=row.getInt(j);
        }
        for (int id=1;id<=151;id++) {
            JSONArray a=entries[id]=list.getJSONArray(id);
            index.names[id]=a.getString(0);
            if (a.getInt(2)<0 || a.getInt(2)>=15 || a.getInt(3)<0 || a.getInt(3)>=15 ||
                    a.getJSONArray(4).length()!=5) throw new JSONException("Invalid Pokédex entry");
        }
        index.init();
        // Home, battle, types, search, list, attack, defense, results, no results, follow.
        String ui;
        switch (region) {
            case 5: ui="Accueil|Combat|Types|Nom ou numéro|Liste|Attaque|Défense|Résultats|Aucun résultat|Suivre VS|PV ATQ DÉF VIT SPÉ"; break;
            case 6: ui="Übersicht|Kampf|Typentabelle|Name oder Nummer|Liste|Angriff|Abwehr|Treffer|Keine Treffer|VS folgen|KP ANG VER INI SPE"; break;
            case 7: ui="Inicio|Combate|Tipos|Nombre o número|Lista|Ataque|Defensa|Resultados|Sin resultados|Seguir VS|PS ATQ DEF VEL ESP"; break;
            case 8: ui="Inizio|Lotta|Tipi|Nome o numero|Lista|Attacco|Difesa|Risultati|Nessun risultato|Segui VS|PS ATT DIF VEL SPE"; break;
            case 9: ui="ホーム|バトル|タイプ相性|名前・番号|一覧|攻撃|防御|検索結果|該当なし|相手を追跡|HP 攻撃 防御 素早さ 特殊"; break;
            default: ui="Home|Battle|Type chart|Name or number|List|Attack|Defense|Results|No matches|Follow VS|HP ATK DEF SPE SPC";
        }
        labels=ui.split("[|]");
        stats=labels[10].split(" ");
    }

    boolean open() { return screen!=HOME; }
    void opponent(int id) {
        opponent=id>0 && id<=151 ? id : 0;
        if (follow && opponent!=0) selected=opponent;
    }

    private void card(Canvas c, float x,float y,float w,float h,int color) {
        p.setColor(color);
        c.drawRoundRect(x,y,x+w,y+h,12,12,p);
    }

    private void text(Canvas c,String s,float x,float y,float w,int size,int color) {
        board.label(c,s,x,y,w,size,color);
    }

    private void button(Canvas c,float x,float y,float w,float h,String title,boolean active,Runnable action) {
        int n=buttons.size();
        buttons.add(new RectF(x,y,x+w,y+h));
        actions.add(action);
        card(c,x,y,w,h,n==pressed?0xff374658:active?ACTIVE:CARD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(active?GREEN:TEXT);
        p.setTextSize(21);
        if (p.measureText(title)>w-16) p.setTextSize(21*(w-16)/p.measureText(title));
        c.drawText(title,x+w/2,y+h/2-(p.ascent()+p.descent())/2,p);
    }

    private int hit(float x,float y) {
        for (int i=0;i<buttons.size();i++) if (buttons.get(i).contains(x,y)) return i;
        return -1;
    }

    void cancel() { pressed=-1; }
    void start(float x,float y) { pressed=hit(x,y); }
    void move(float x,float y) { if (hit(x,y)!=pressed) cancel(); }
    void finish(float x,float y) {
        int n=pressed;
        cancel();
        if (n>=0 && hit(x,y)==n) {
            actions.get(n).run();
            buttons.clear();
            actions.clear();
        }
    }

    void draw(Canvas c,boolean battle) {
        buttons.clear();
        actions.clear();
        button(c,14,542,248,52,labels[battle?1:0],screen==HOME,()->screen=HOME);
        button(c,276,542,248,52,"Pokédex",screen!=HOME && screen!=TYPES,()->{
            if (follow && opponent>0) { selected=opponent; screen=ENTRY; }
            else screen=LIST;
        });
        button(c,538,542,248,52,labels[2],screen==TYPES,()->screen=TYPES);
        switch (screen) {
            case LIST: list(c); break;
            case SEARCH: keyboard(c); break;
            case ENTRY: entry(c); break;
            case TYPES: chart(c); break;
        }
    }

    private void search(String s) {
        query=s;
        page=0;
        index.search(s);
        follow=false;
    }

    private void list(Canvas c) {
        button(c,14,10,395,56,query.isEmpty()?labels[3]:"⌕  "+query,false,()->{keyboard=0;screen=SEARCH;});
        button(c,418,10,64,56,"×",false,()->search(""));
        if (opponent>0) button(c,492,10,294,56,labels[9]+" · "+entries[opponent].optString(0),follow,()->{
            follow=true; selected=opponent; screen=ENTRY;
        });
        if (index.count==0) text(c,labels[8],28,240,740,26,DIM);
        for (int i=0;i<PAGE && page*PAGE+i<index.count;i++) {
            int id=index.results[page*PAGE+i];
            int x=14+(i%3)*260, y=78+(i/3)*98;
            button(c,x,y,252,89,"",false,()->{selected=id;follow=false;screen=ENTRY;});
            board.picture(c,entries[id].optInt(1),x+6,y+44,68);
            text(c,"#"+index.numbers[id],x+80,y+24,154,17,GOLD);
            text(c,entries[id].optString(0),x+80,y+58,164,22,TEXT);
        }
        int pages=Math.max(1,(index.count+PAGE-1)/PAGE);
        button(c,14,472,140,56,"◀",false,()->page=(page+pages-1)%pages);
        text(c,labels[7]+"  "+index.count+"      "+(page+1)+" / "+pages,246,500,390,21,DIM);
        button(c,646,472,140,56,"▶",false,()->page=(page+1)%pages);
    }

    private void keyboard(Canvas c) {
        text(c,query.isEmpty()?labels[3]:query+"_",20,40,430,26,TEXT);
        button(c,470,10,148,60,"⌫",false,()->{if (!query.isEmpty()) search(query.substring(0,query.length()-1));});
        button(c,630,10,156,60,"×",false,()->search(""));
        for (int i=0;i<KEYS && keyboard*KEYS+i<index.keys.length();i++) {
            String key=String.valueOf(index.keys.charAt(keyboard*KEYS+i));
            button(c,14+i%10*78,86+i/10*85,70,76,key,false,()->{if(query.length()<20) search(query+key);});
        }
        int pages=(index.keys.length()+KEYS-1)/KEYS;
        if (pages>1) button(c,14,437,175,84,(keyboard+1)+" / "+pages+"  ▶",false,()->keyboard=(keyboard+1)%pages);
        button(c,201,437,585,84,labels[7]+"  ·  "+index.count+"   →",true,()->screen=LIST);
    }

    private int color(int t) { return board.typeColor(t<8?t:t+1); }

    private void entry(Canvas c) {
        JSONArray mon=entries[selected], values=mon.optJSONArray(4);
        int a=mon.optInt(2), b=mon.optInt(3);
        button(c,14,10,134,54,"← "+labels[4],false,()->screen=LIST);
        button(c,158,10,82,54,"◀",false,()->{follow=false;selected=selected==1?151:selected-1;});
        text(c,"#"+index.numbers[selected]+"  "+mon.optString(0),256,37,266,25,TEXT);
        button(c,536,10,82,54,"▶",false,()->{follow=false;selected=selected%151+1;});
        if (opponent>0 || follow) button(c,628,10,158,54,labels[9],follow,()->{
            follow=!follow; if (follow && opponent>0) selected=opponent;
        });
        card(c,14,80,330,218,CARD);
        board.picture(c,mon.optInt(1),105,164,148);
        text(c,types[a],40,263,132,22,color(a));
        if (b!=a) text(c,types[b],186,263,144,22,color(b));
        for (int i=0;i<5;i++) {
            int y=101+i*43, value=values.optInt(i);
            text(c,stats[i],368,y,77,20,DIM);
            card(c,454,y-6,265,12,CARD);
            card(c,454,y-6,265*value/255f,12,GREEN);
            text(c,Integer.toString(value),732,y,55,21,TEXT);
        }
        text(c,"GEN 1   /   "+labels[6],16,324,750,18,GOLD);
        for (int i=0;i<15;i++) cell(c,i,346,60,index.multiplier(i,a,b),false,null);
    }

    private void cell(Canvas c,int i,int top,int step,int q,boolean active,Runnable action) {
        int x=14+(i%5)*156, y=top+(i/5)*step;
        if (action!=null) button(c,x,y,148,step-7,"",active,action);
        else card(c,x,y,148,step-7,CARD);
        text(c,types[i],x+8,y+(step-7)/2f,85,18,color(i));
        text(c,PanelPlus.matchup(q),x+98,y+(step-7)/2f,45,19,q>4?GREEN:q<4?0xffff9269:DIM);
    }

    private void chart(Canvas c) {
        text(c,"GEN 1   /   "+labels[2],16,39,352,24,GOLD);
        button(c,378,10,194,58,labels[5],!defense,()->defense=false);
        button(c,582,10,204,58,labels[6],defense,()->defense=true);
        text(c,defense?"VS   →   "+types[type]:types[type]+"   →   VS",20,112,760,29,color(type));
        for (int i=0;i<15;i++) {
            int t=i;
            int q=defense?index.multiplier(t,type,type):index.multiplier(type,t,t);
            cell(c,t,158,125,q,t==type,()->type=t);
        }
    }
}
