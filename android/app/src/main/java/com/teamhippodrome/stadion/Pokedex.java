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
            GREEN=0xff54d68a, CARD=0xff1b222d;
    private static final int HOME=0, LIST=1, ENTRY=2, SEARCH=3, TYPES=4;
    private static final int PAGE=12, KEYS=40;
    private final BattlePanel.Board board;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final DexIndex index=new DexIndex();
    final JSONArray[] entries=new JSONArray[152];
    final String[] types=new String[15];
    private final String[] labels;
    private final String[] stats;
    private int screen, page, selected=1, opponent, type, keyboard;
    private static final int COMPARE=5, TOOLS=6, PAD=7;
    private final String padTitle; // null: the controller has no tab
    private final PanelTools tools;
    private final android.content.SharedPreferences prefs;
    private final boolean[] favorite=new boolean[152];
    private boolean defense, follow, favoritesOnly, autoCry;
    private int comparing, lastCry;
    private final String compareLabel, cryLabel;
    private String query="";
    private final ArrayList<RectF> buttons=new ArrayList<>();
    private final ArrayList<Runnable> actions=new ArrayList<>();
    private int pressed=-1;
    private final String[] leave; // question, two lines of warning, stay, leave
    private boolean leaving;      // the question is open

    Pokedex(BattlePanel.Board board, JSONArray root, int region, boolean pad) throws JSONException {
        this.board=board;
        tools=PanelTools.enabled()?new PanelTools(board,region):null;
        prefs=board.getContext().getSharedPreferences("ds-dex",android.content.Context.MODE_PRIVATE);
        for (int i=1;i<=151;i++) favorite[i]=prefs.getBoolean("star"+i,false);
        autoCry=prefs.getBoolean("autoCry",false);
        String[] actionsText;
        String title;
        switch (region) {
            case 5: actionsText=new String[]{"Comparer","Cri"}; break;
            case 6: actionsText=new String[]{"Vergleichen","Ruf"}; break;
            case 7: actionsText=new String[]{"Comparar","Grito"}; break;
            case 8: actionsText=new String[]{"Confronta","Verso"}; break;
            case 9: actionsText=new String[]{"比較","鳴き声"}; break;
            default: actionsText=new String[]{"Compare","Cry"};
        }
        switch (region) {
            case 5: title="Commandes"; break;
            case 6: title="Steuerung"; break;
            case 7: title="Controles"; break;
            case 8: title="Comandi"; break;
            case 9: title="操作"; break;
            default: title="Controls";
        }
        padTitle=board.tabPad ? title : null;
        String words;
        switch (region) {
            case 5: words="Retour au lanceur ?|Le jeu va se fermer.|Tout ce qui n’est pas sauvegardé sera perdu, même un combat en cours.|Continuer à jouer|Vers le lanceur"; break;
            case 6: words="Zurück zum Launcher?|Das Spiel wird beendet.|Alles seit dem letzten Speichern geht verloren, auch ein laufender Kampf.|Weiterspielen|Zum Launcher"; break;
            case 7: words="¿Volver al lanzador?|El juego se cerrará.|Se perderá todo lo que no se haya guardado, también un combate en curso.|Seguir jugando|Ir al lanzador"; break;
            case 8: words="Tornare al launcher?|Il gioco verrà chiuso.|Tutto ciò che non è stato salvato andrà perso, anche una lotta in corso.|Continua a giocare|Vai al launcher"; break;
            case 9: words="ランチャーに戻りますか？|ゲームを終了します。|セーブしていない内容は、バトル中のものも含めて失われます。|ゲームを続ける|ランチャーへ"; break;
            default: words="Back to the launcher?|The game will close.|Everything since the last save will be lost, including a battle in progress.|Keep playing|To the launcher";
        }
        leave=words.split("[|]");
        if (pad) screen=PAD;
        compareLabel=actionsText[0];
        cryLabel=actionsText[1];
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
    boolean leaving() { return leaving; }
    boolean padOpen() { return screen==PAD; }
    // A battle or the team selection begins or ends. The reference tabs stay open.
    boolean follow(boolean playing) {
        if (screen!=(playing ? PAD : HOME)) return false;
        tab(playing ? HOME : PAD);
        return true;
    }
    void opponent(int id) {
        opponent=id>0 && id<=151 ? id : 0;
        if (follow && opponent!=0) selected=opponent;
        syncCry();
    }

    private void syncCry() {
        int wanted=screen==ENTRY ? selected : 0;
        if (wanted==lastCry) return;
        lastCry=wanted;
        BattlePanel.cry(autoCry ? wanted : 0);
    }

    private void card(Canvas c, float x,float y,float w,float h,int color) {
        p.setColor(color);
        c.drawRoundRect(x,y,x+w,y+h,12,12,p);
    }

    private void text(Canvas c,String s,float x,float y,float w,int size,int color) {
        board.label(c,s,x,y,w,size,color);
    }

    void button(Canvas c,float x,float y,float w,float h,String title,boolean active,Runnable action) {
        int n=buttons.size();
        buttons.add(new RectF(x,y,x+w,y+h));
        actions.add(action);
        board.surface(c,x,y,x+w,y+h,CARD,active,n==pressed);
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
            syncCry();
            buttons.clear();
            actions.clear();
        }
    }

    void draw(Canvas c,boolean battle,String pick) {
        buttons.clear();
        actions.clear();
        int tabs=3+(tools!=null?1:0)+(padTitle!=null?1:0), step=(EXIT-14)/tabs, width=step-(tabs==3?14:tabs==4?12:9), x=14;
        button(c,x,542,width,52,pick!=null?pick:labels[battle?1:0],screen==HOME,()->tab(HOME));
        if (padTitle!=null) button(c,x+=step,542,width,52,padTitle,screen==PAD,()->tab(PAD));
        button(c,x+=step,542,width,52,"Pokédex",screen!=HOME && screen!=TYPES && screen!=TOOLS && screen!=PAD,()->{
            tab(LIST);
            if (follow && opponent>0) { selected=opponent; screen=ENTRY; }
        });
        button(c,x+=step,542,width,52,labels[2],screen==TYPES,()->tab(TYPES));
        if (tools!=null) button(c,x+step,542,width,52,tools.title(),screen==TOOLS,()->tab(TOOLS));
        button(c,EXIT,542,52,52,"",false,()->leaving=true);
        door(c,EXIT+25,568);
        switch (screen) {
            case LIST: list(c); break;
            case SEARCH: keyboard(c); break;
            case ENTRY: entry(c); break;
            case TYPES: chart(c); break;
            case COMPARE: comparison(c); break;
            case TOOLS: tools.draw(this,c); break;
        }
    }

    // The way back to the launcher: the door at the end of the tabs, then this question over everything.
    private static final int EXIT=734;

    private void door(Canvas c,float x,float y) {
        p.setColor(0xffff9f93);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        c.drawLines(new float[]{x+2,y-12,x-11,y-12, x-11,y-13.5f,x-11,y+13.5f, x-11,y+12,x+2,y+12,
                x-4,y,x+13,y, x+6,y-7,x+13,y, x+13,y,x+6,y+7},p);
        p.setStyle(Paint.Style.FILL);
    }

    void ask(Canvas c) {
        buttons.clear();
        actions.clear();
        p.setColor(0xc8080a0e);
        c.drawRect(0,0,800,600,p);
        card(c,88,128,624,334,0xff394657);
        card(c,90,130,620,330,board.oled() ? 0xff000000 : CARD);
        door(c,140,184);
        text(c,leave[0],172,184,500,32,TEXT);
        text(c,leave[1],124,240,552,23,TEXT);
        android.text.TextPaint warning=new android.text.TextPaint(p);
        warning.setColor(0xffff9269);
        warning.setTextAlign(Paint.Align.LEFT); // (the buttons leave it centered)
        warning.setTextSize(23);
        c.save();
        c.translate(124,264);
        android.text.StaticLayout.Builder.obtain(leave[2],0,leave[2].length(),warning,552).build().draw(c);
        c.restore();
        button(c,124,364,266,72,leave[3],true,()->leaving=false);
        button(c,410,364,266,72,leave[4],false,()->{
            leaving=false;
            BattlePanel.toLauncher();
        });
        p.setColor(0xffff9f93); // (leaving is the red one)
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        c.drawRoundRect(410,364,676,436,12,12,p);
        p.setStyle(Paint.Style.FILL);
    }

    private void tab(int next) {
        if (comparing!=0) { comparing=0; search(""); }
        screen=next;
    }

    void updateTools(long now) {
        if (screen==TOOLS) tools.update(now);
    }

    private void search(String s) {
        query=s;
        page=0;
        index.search(s, favoritesOnly ? favorite : null, comparing);
        follow=false;
    }

    private void list(Canvas c) {
        button(c,14,10,314,56,query.isEmpty()?labels[3]:"⌕  "+query,false,()->{keyboard=0;screen=SEARCH;});
        button(c,338,10,70,56,favoritesOnly?"★":"☆",favoritesOnly,()->{
            favoritesOnly=!favoritesOnly;
            search(query);
        });
        button(c,418,10,64,56,"×",false,()->search(""));
        if (comparing!=0) button(c,492,10,294,56,entries[comparing].optString(0)+"  ×",true,()->{
            selected=comparing; comparing=0; search(""); screen=ENTRY;
        });
        else if (opponent>0) button(c,492,10,294,56,labels[9]+" · "+entries[opponent].optString(0),follow,()->{
            follow=true; selected=opponent; screen=ENTRY;
        });
        if (index.count==0) text(c,labels[8],28,240,740,26,DIM);
        for (int i=0;i<PAGE && page*PAGE+i<index.count;i++) {
            int id=index.results[page*PAGE+i];
            int x=14+(i%3)*260, y=78+(i/3)*98;
            button(c,x,y,252,89,"",false,()->{selected=id;follow=false;screen=comparing==0?ENTRY:COMPARE;});
            if (favorite[id]) text(c,"★",x+217,y+23,26,21,GOLD);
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

    int color(int t) { return board.typeColor(t<8?t:t+1); }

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
        board.surface(c,14,80,14+330,80+218,CARD,false,false);
        button(c,20,86,66,56,favorite[selected]?"★":"☆",favorite[selected],()->{
            favorite[selected]=!favorite[selected];
            prefs.edit().putBoolean("star"+selected,favorite[selected]).apply();
            index.search(query,favoritesOnly?favorite:null,0);
            page=Math.min(page,Math.max(0,(index.count-1)/PAGE));
        });
        button(c,257,86,80,54,"♪ "+cryLabel,false,()->BattlePanel.cry(selected));
        button(c,257,149,80,54,"Auto",autoCry,()->{
            autoCry=!autoCry;
            prefs.edit().putBoolean("autoCry",autoCry).apply();
            BattlePanel.cry(autoCry?selected:0);
        });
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
        text(c,"GEN 1   /   "+labels[6],16,324,430,18,GOLD);
        button(c,477,298,309,44,compareLabel,false,()->{
            comparing=selected; favoritesOnly=false; search(""); screen=LIST;
        });
        for (int i=0;i<15;i++) cell(c,i,346,60,index.multiplier(i,a,b),false,null);
    }

    private void comparison(Canvas c) {
        button(c,14,10,202,54,"← "+labels[4],false,()->screen=LIST);
        text(c,compareLabel,277,37,240,23,GOLD);
        button(c,584,10,202,54,"×",false,()->{comparing=0;search("");screen=ENTRY;});
        for (int side=0;side<2;side++) {
            int id=side==0?comparing:selected;
            JSONArray mon=entries[id];
            int x=14+side*410, a=mon.optInt(2), b=mon.optInt(3);
            board.surface(c,x,80,x+362,80+118,CARD,false,false);
            board.picture(c,mon.optInt(1),x+5,139,97);
            text(c,mon.optString(0),x+108,118,246,25,TEXT);
            text(c,types[a]+(a==b?"":" / "+types[b]),x+108,161,246,19,color(a));
        }
        for (int i=0;i<5;i++) {
            int a=entries[comparing].optJSONArray(4).optInt(i), b=entries[selected].optJSONArray(4).optInt(i);
            int y=239+i*62;
            text(c,stats[i],366,y,70,22,GOLD);
            text(c,Integer.toString(a),19,y,56,23,a>b?GREEN:TEXT);
            text(c,Integer.toString(b),728,y,56,23,b>a?GREEN:TEXT);
            card(c,79,y-7,255,14,CARD);
            card(c,464,y-7,255,14,CARD);
            card(c,334-a,y-7,a,14,a>b?GREEN:DIM);
            card(c,464,y-7,b,14,b>a?GREEN:DIM);
        }
    }

    private void cell(Canvas c,int i,int top,int step,int q,boolean active,Runnable action) {
        int x=14+(i%5)*156, y=top+(i/5)*step;
        if (action!=null) button(c,x,y,148,step-7,"",active,action);
        else board.surface(c,x,y,x+148,y+step-7,CARD,false,false);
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
