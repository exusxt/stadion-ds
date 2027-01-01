package com.teamhippodrome.stadion;

import android.graphics.Canvas;
import android.graphics.RectF;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONException;

// Picking or registering the six by touch, with a recommendation for the cup (pick.cpp, team_pick.c).
final class TeamPick {
    private static native int[] state();
    private static native byte[] pool();
    private static native void send(int pool, int action, int[] values);
    private static native void create(int pool, int[] moves); // four of each created Pokémon

    private static final int READY=1, LEVELS=3;     // DS_PICK_* in panel.h
    private static final int ADD=1, REMOVE=2, ENTER=3, TEAM=4, BUTTON=5;
    private static final int TEXT=BattlePanel.Board.TEXT, DIM=BattlePanel.Board.DIM, GOLD=BattlePanel.Board.GOLD,
            CARD=BattlePanel.Board.CARD, GREEN=0xff54d68a, WARN=0xffff9269;
    private static final int ALL=0, OWN=1, RENTED=2, CREATED=3, PAGE=12;
    private static final int CASTLE=7, MEWTWO=8, ELITE=8, LEADERS=10;    // rules and rooms, as in panel.h

    private static final class Entry {
        final Duel.Fighter mon=new Duel.Fighter();
        String name;
        int source;
    }

    private static final class Advice { // of one filter; done without a team: there is none
        TeamBuilder.Team team;
        boolean done;
    }

    private interface Rating { TeamBuilder.Team build(boolean[] allowed); }

    // The last cup's calculation: the screen opens again and again with the same Pokémon and opponents.
    private static final class Result {
        String pool;
        Rating rating;
        int[] moves;                             // of the created ones
        Integer[] order;                         // these by how well they do
    }
    private static Result last;

    private final BattlePanel.Board board;
    private int[] state;
    private int loaded;
    private Entry[] entries=new Entry[0];
    private String[] moveNames;
    private int[] moveTypes;
    private int rentals, rule, ball, round, low, high, cap, unique, registering, trainers;
    private int source, page, filter, created;                                   // created: the first of these entries
    private Integer[] order;                                                     // null while they are being created
    private Thread worker;
    private boolean suggesting, wanted;                                          // wanted: the setting is on
    private Advice[] advice=new Advice[4];
    private boolean[][] tired=new boolean[4][];                                  // species left out of the next ones
    private Rating builder;
    private final ArrayList<RectF> places=new ArrayList<>();
    private final ArrayList<Runnable> actions=new ArrayList<>();
    private int pressed=-1;

    TeamPick(BattlePanel.Board board) { this.board=board; }

    boolean active() { return state!=null && loaded==state[0]; }

    // True when something changed.
    boolean poll(Pokedex dex) {
        int[] next=state();
        if (Arrays.equals(next,state)) return false;
        if (next!=null && next[0]!=loaded) {
            if (!load(dex,next[0])) next=null;
            else loaded=next[0];
        }
        cancel();
        state=next;
        return true;
    }

    private boolean load(Pokedex dex, int number) {
        if (worker!=null) worker.interrupt();
        worker=null;
        order=null;
        entries=new Entry[0];
        builder=null;
        advice=new Advice[4];
        tired=new boolean[4][];
        try {
            String text=new String(pool(),StandardCharsets.UTF_8);
            JSONArray root=new JSONArray(text);
            JSONArray mons=root.getJSONArray(0), cup=root.getJSONArray(1), moves=root.getJSONArray(2);
            rentals=root.getInt(3); rule=root.getInt(4); ball=root.getInt(5); round=root.getInt(6);
            low=root.getInt(7); high=root.getInt(8); cap=root.getInt(9); unique=root.getInt(10);
            registering=root.getInt(11);
            wanted=root.getInt(12)!=0;
            int[][] table=new int[moves.length()][];
            moveNames=new String[table.length];
            moveTypes=new int[table.length];
            for (int i=0;i<table.length;i++) {
                JSONArray m=moves.getJSONArray(i);
                moveNames[i]=m.getString(0);
                moveTypes[i]=Math.max(0,m.getInt(1));
                table[i]=Duel.move(i,moveTypes[i],m.getInt(2),m.getInt(3),m.getInt(4));
            }
            Entry[] list=new Entry[mons.length()];
            Duel.Fighter[] candidates=new Duel.Fighter[list.length];
            for (int i=0;i<list.length;i++) {
                JSONArray m=mons.getJSONArray(i);
                Entry e=list[i]=new Entry();
                candidates[i]=e.mon;
                species(e.mon,dex,m.getInt(1),m.getInt(2));
                e.name=m.getString(0).trim();
                if (e.name.isEmpty()) e.name=dex.entries[e.mon.species].optString(0);
                e.source=m.getInt(3);
                fight(e.mon,m.getJSONArray(4),m.getJSONArray(5),table);
            }
            created=0;
            while (created<list.length && list[created].source<=rentals) created++;
            ArrayList<Duel.Fighter[]> foes=new ArrayList<>();
            for (int t=0;t<cup.length();t++) {
                JSONArray team=cup.getJSONArray(t);
                Duel.Fighter[] six=new Duel.Fighter[team.length()];
                for (int f=0;f<six.length;f++) {
                    JSONArray m=team.getJSONArray(f);
                    Duel.Fighter foe=six[f]=new Duel.Fighter();
                    species(foe,dex,m.getInt(0),m.getInt(1));
                    fight(foe,m.getJSONArray(2),m.getJSONArray(3),table);
                    foe.noFreeze=root.getInt(15)!=0;
                    foe.second=root.getInt(16);
                    foe.secondAttack=root.getInt(17)!=0;
                }
                if (six.length>0) foes.add(six);
            }
            entries=list;
            trainers=foes.size();
            source=rentals;
            for (Entry e : list) source=Math.min(source,e.source);
            page=0;
            filter=ALL;
            suggesting=wanted && trainers>0;
            Duel.Rules rules=new Duel.Rules();
            rules.sleep=root.getInt(13);
            rules.rechargeOnKnockout=root.getInt(14)!=0;
            if (suggesting) suggest(dex.index,rules,candidates,foes.toArray(new Duel.Fighter[0][]),text,number);
            return true;
        } catch (JSONException | RuntimeException invalid) {
            android.util.Log.e("StadionDS","Invalid pick data",invalid);
            return false;
        }
    }

    private static void fight(Duel.Fighter mon, JSONArray known, JSONArray stats, int[][] table) throws JSONException {
        int[][] moves=new int[known.length()][];
        int n=0;
        for (int k=0;k<moves.length;k++) if (known.getInt(k)!=0) moves[n++]=table[known.getInt(k)];
        mon.moves=Arrays.copyOf(moves,n);
        for (int k=0;k<5;k++) mon.stats[k]=stats.getInt(k);
    }

    static void species(Duel.Fighter mon, Pokedex dex, int species, int level) throws JSONException {
        mon.species=species;
        mon.level=level;
        mon.type1=dex.entries[species].getInt(2);
        mon.type2=dex.entries[species].getInt(3);
        mon.baseSpeed=dex.entries[species].getJSONArray(4).getInt(3);
    }

    // All this takes a moment, so it stays off the drawing thread.
    private void suggest(DexIndex index, Duel.Rules rules, Duel.Fighter[] candidates, Duel.Fighter[][] foes, String text, int number) {
        final Advice[] mine=advice;
        final int limit=cap, kind=rule, first=created, count=candidates.length-first;
        final Result known=last!=null && last.pool.equals(text) ? last : null;
        if (known!=null) {
            for (int i=0;i<count;i++) {
                int[][] all=candidates[first+i].moves, four=new int[4][];
                int n=0;
                for (int k=0;k<4;k++) for (int[] m : all) if (Duel.number(m)==known.moves[4*i+k]) four[n++]=m;
                candidates[first+i].moves=Arrays.copyOf(four,n);
            }
            ready(known,number);
            return;
        }
        mine[ALL]=new Advice();
        worker=background(() -> {
            Result made=new Result();
            made.pool=text;
            made.moves=new int[4*count];
            Duel.Fighter[] all=candidates.clone();
            TeamCreator creator=count>0 ? new TeamCreator(index,rules,foes,kind==MEWTWO) : null;
            for (int i=0;i<count;i++) {
                // The screen may be drawing the entry, so the moves are chosen on a copy. The second level of a species
                // takes over the first one's moves, which it can learn as well.
                Duel.Fighter from=candidates[first+i], before=i>0 ? all[first+i-1] : null;
                Duel.Fighter mon=all[first+i]=from.copy();
                if (before!=null && before.species==mon.species) mon.moves=before.moves;
                else creator.choose(mon,from.moves);
                for (int k=0;k<mon.moves.length;k++) made.moves[4*i+k]=Duel.number(mon.moves[k]);
            }
            final java.util.function.IntToDoubleFunction average;
            if (kind==CASTLE) {
                TeamBuilder.Castle castle=new TeamBuilder.Castle(index,rules,all,foes);
                made.rating=castle::build;
                average=castle::average;
            } else {
                TeamBuilder builder=new TeamBuilder(index,rules,all,foes,limit,kind==MEWTWO);
                made.rating=builder::build;
                average=builder::average;
            }
            Integer[] by=new Integer[count];
            int n=0;
            for (int i=0;i<count;i++) if (all[first+i].moves.length>0) by[n++]=first+i;
            made.order=Arrays.copyOf(by,n);
            double[] value=new double[candidates.length];
            for (int i : made.order) value[i]=average.applyAsDouble(i);
            Arrays.sort(made.order,(a,b) -> Double.compare(value[b],value[a]));
            board.post(() -> {
                if (advice!=mine) return; // another screen by now
                for (int i=0;i<count;i++) candidates[first+i].moves=all[first+i].moves;
                last=made;
                ready(made,number);
            });
        });
    }

    private void ready(Result made, int number) {
        builder=made.rating;
        order=made.order;
        if (order.length>0) create(number,made.moves);
        compute(ALL);
        if (filter!=ALL) compute(filter);
    }

    static Thread background(Runnable work) { // behind the game's own threads
        Thread thread=new Thread(() -> {
            try { work.run(); }
            catch (java.util.concurrent.CancellationException late) { } // nobody waits for it any more
        },"ds-team");
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
        return thread;
    }

    private void compute(int which) {
        final Advice result=advice[which]=new Advice();
        final Rating with=builder;
        if (with==null) return;
        final Entry[] list=entries;
        final Advice[] mine=advice;
        final boolean[] allowed=new boolean[list.length];
        for (int i=0;i<list.length;i++) {
            int from=list[i].source<rentals ? OWN : list[i].source==rentals ? RENTED : CREATED;
            allowed[i]=(which==ALL || which==from) && (from!=CREATED || list[i].mon.moves.length>0) &&
                    (tired[which]==null || !tired[which][list[i].mon.species]);
        }
        background(() -> {
            TeamBuilder.Team team=with.build(allowed);
            board.post(() -> {
                if (advice!=mine || mine[which]!=result) return;
                if (team==null && tired[which]!=null) { // nothing left: start over
                    tired[which]=null;
                    compute(which);
                    return;
                }
                result.team=team;
                result.done=true;
                board.invalidate();
            });
        });
    }

    // Another proposal does without the three that the current one relies on most.
    private void another() {
        Advice a=advice[filter];
        if (a==null || a.team==null) return;
        if (tired[filter]==null) tired[filter]=new boolean[152];
        for (int i=0;i<3;i++) tired[filter][entries[a.team.members[i]].mon.species]=true;
        compute(filter);
    }

    // ---- touch ----

    void cancel() { pressed=-1; }
    private int hit(float x, float y) {
        for (int i=0;i<places.size();i++) if (places.get(i).contains(x,y)) return i;
        return -1;
    }
    void start(float x, float y) { pressed=hit(x,y); }
    void move(float x, float y) { if (hit(x,y)!=pressed) cancel(); }
    void finish(float x, float y) {
        int n=pressed;
        cancel();
        if (n<0 || hit(x,y)!=n) return;
        board.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        actions.get(n).run();
    }

    private void send(int action, int... values) { if (state!=null) send(state[0],action,values); }

    // ---- drawing ----

    private void area(Canvas c, float x, float y, float w, float h, boolean active, Runnable action) {
        boolean down=false;
        if (action!=null) {
            down=places.size()==pressed;
            places.add(new RectF(x,y,x+w,y+h));
            actions.add(action);
        }
        board.surface(c,x,y,x+w,y+h,CARD,active,down);
    }

    private void center(Canvas c, String s, float x, float y, float w, float size, int color) {
        board.label(c,s,x-Math.min(w,board.measure(s,size))/2,y,w,size,color);
    }

    private void right(Canvas c, String s, float x, float y, float w, float size, int color) {
        board.label(c,s,x-Math.min(w,board.measure(s,size)),y,w,size,color);
    }

    // Without an action it is drawn, but dim.
    private void button(Canvas c, float x, float y, float w, float h, String s, boolean active, int color, Runnable action) {
        area(c,x,y,w,h,active,action);
        center(c,s,x+w/2,y+h/2,w-16,20,action==null && !active ? DIM : active ? GREEN : color);
    }

    private void types(Canvas c, Pokedex dex, Duel.Fighter m, float x, float y, float w) {
        String a=dex.types[m.type1], b=m.type1==m.type2 ? "" : dex.types[m.type2], slash=b.isEmpty() ? "" : " / ";
        float size=Math.min(17,17*w/Math.max(1,board.measure(a+slash+b,17)));
        x+=board.label(c,a,x,y,w,size,dex.color(m.type1));
        x+=board.label(c,slash,x,y,w,size,DIM);
        board.label(c,b,x,y,w,size,dex.color(m.type2));
    }

    // Two rows of two. A created Pokémon's moves are shown, since the player has not seen them anywhere yet.
    private void moves(Canvas c, Pokedex dex, Duel.Fighter m, float x, float y, float row, float w, float size) {
        for (int k=0;k<m.moves.length;k++) {
            int move=Duel.number(m.moves[k]);
            board.label(c,moveNames[move],x+k%2*(w/2),y+k/2*row,w/2-6,size,dex.color(moveTypes[move]));
        }
    }

    static String title(int region) { return words(region)[0]; }

    // 0 title, 1 suggestion, 2 party, 3 box, 4 rentals, 5 done, 6 of six, 7 own and rentals, 8 own only, 9 rentals only,
    // 10 another, 11 take, 12 trainer, 13 strong, 14 close, 15 calculating, 16 no team,
    // 17 in the team, 18 total of three, 19 confirm above, 20 level total too high, 21 select, 22 go on picking,
    // 23 register, 24 round 2, 25 empty box, 26 hard,
    // 27 created, 28 all
    private static String[] words(int region) {
        String s;
        switch (region) {
            case 5: s="Équipe|Conseil|Équipe GB|Boîte|Location|Terminé|sur 6 choisis|Les miens + location|Les miens|Location|Autre proposition|Prendre l’équipe|Dresseur|fort|serré|Calcul en cours …|Pas assez de Pokémon utilisables.|choisi|3 au combat : max.|Choisissez sur l’écran du haut.|Le total des niveaux dépasse la limite.|Valider|Retour|Enregistrer|Round 2|Aucun Pokémon utilisable|difficile|Créés|Tous"; break;
            case 6: s="Teamwahl|Vorschlag|Team|Box|Leihen|Fertig|von 6 gewählt|Eigene + Leihen|Nur eigene|Nur Leihen|Anderer Vorschlag|Team übernehmen|Trainer|stark|knapp|Wird berechnet …|Zu wenige passende Pokémon.|im Team|3 im Kampf: höchstens|Wähle auf dem oberen Bildschirm aus.|Die Levelsumme ist zu hoch.|Auswählen|Zurück|Registrieren|Runde 2|Keine passenden Pokémon|schwer|Erzeugt|Alle"; break;
            case 7: s="Equipo|Consejo|Equipo GB|Caja|Alquiler|Listo|de 6 elegidos|Propios + alquiler|Solo propios|Solo alquiler|Otra propuesta|Usar equipo|Entrenador|fuerte|igualado|Calculando …|Faltan Pokémon permitidos.|en equipo|3 en combate: máx.|Elige en la pantalla superior.|La suma de niveles es demasiado alta.|Elegir|Atrás|Registrar|Ronda 2|Ningún Pokémon permitido|difícil|Creados|Todos"; break;
            case 8: s="Squadra|Consiglio|Squadra GB|Box|Noleggio|Fatto|di 6 scelti|Propri + noleggio|Solo propri|Solo noleggio|Altra proposta|Usa squadra|Allenatore|forte|alla pari|Calcolo in corso …|Pochi Pokémon ammessi.|in squadra|3 in lotta: max|Scegli sullo schermo superiore.|La somma dei livelli è troppo alta.|Scegli|Indietro|Registra|Round 2|Nessun Pokémon ammesso|difficile|Creati|Tutti"; break;
            case 9: s="チーム選択|おすすめ|てもち|ボックス|レンタル|決定|/ 6 ひき|自分 + レンタル|自分のみ|レンタルのみ|別のおすすめ|このチームにする|トレーナー|有利|互角|計算中 …|使えるポケモンが足りません。|選択済み|3びきの合計レベル|上の画面で選んでください。|合計レベルが高すぎます。|決定|戻る|登録|ラウンド2|使えるポケモンがいません|不利|つくる|すべて"; break;
            default: s="Team|Suggestion|Party|Box|Rentals|Done|of 6 picked|Own + rentals|Own only|Rentals only|Another one|Use this team|Trainer|strong|close|Calculating …|Not enough Pokémon qualify.|in team|3 in battle: at most|Choose on the upper screen.|The level total is too high.|Select|Back|Register|Round 2|No Pokémon qualify|hard|Created|All";
        }
        return s.split("[|]");
    }

    private String cup(int region) {
        if (rule==CASTLE) return pick(region,"Gym Leader Castle","Château","Arenaleiter-Burg","Castillo","Castello","ジムリーダーのしろ");
        if (rule==MEWTWO && icons!=null) return pick(region,"Vs. ","VS ","Gegen ","Contra ","Contro ","VS ")+icons.entries[150].optString(0);
        if (rule==0 || rule>6) return title(region);
        // The custom cups are Prime Cups with a highest level of their own.
        if (rule==6 && high==75) return pick(region,"Ultra Cup","Coupe Ultra","Ultra-Cup","Copa Ultra","Coppa Ultra","Ultra Cup");
        if (rule==6 && high==40) return pick(region,"Junior Cup","Coupe Junior","Junior-Cup","Copa Júnior","Coppa Junior","Junior Cup");
        String[] names;
        switch (region) {
            case 5: names=new String[]{"Nintendo Cup 97","Nintendo Cup 98","Coupe Poké","Petite Coupe","Coupe Pika","Coupe Prime"}; break;
            case 6: names=new String[]{"Nintendo-Cup 97","Nintendo-Cup 98","Poké-Cup","Petit-Cup","Pika-Cup","Prime-Cup"}; break;
            case 7: names=new String[]{"Nintendo Cup 97","Nintendo Cup 98","Copa Poké","Copa Petit","Copa Pika","Copa Prime"}; break;
            case 8: names=new String[]{"Nintendo Cup 97","Nintendo Cup 98","Coppa Poké","Coppa Petit","Coppa Pika","Coppa Prime"}; break;
            case 9: names=new String[]{"ニンテンドウカップ97","ニンテンドウカップ98","ニンテンドウカップ99","ファンシーカップ","イエローカップ","ウルトラカップ"}; break;
            default: names=new String[]{"Nintendo Cup 97","Nintendo Cup 98","Poké Cup","Petit Cup","Pika Cup","Prime Cup"};
        }
        // The restored Nintendo Cup '99 shares the Poké Cup's number, but not its lowest level.
        return rule==3 && low==1 && region!=9 ? "Nintendo Cup 99" : names[rule-1];
    }

    private static String pick(int region, String en, String fr, String de, String es, String it, String jp) {
        return region==5 ? fr : region==6 ? de : region==7 ? es : region==8 ? it : region==9 ? jp : en;
    }

    // The part of the castle that the team is for.
    private String room(int region) {
        if (trainers==0) return "";
        if (ball==ELITE) return pick(region,"Elite Four + rival","Conseil 4 + rival","Top Vier + Rivale","Alto Mando + rival",
                "Superquattro + rivale","してんのう + ライバル");
        String gym=pick(region,"Gym ","Arène ","Arena ","Gimnasio ","Palestra ","ジム ");
        if (ball==LEADERS) return gym+"1–8";
        return gym+(ball+1)+(trainers>4 ? " + "+(ball+2) : "");
    }

    private String ball(int region) {
        if (rule==CASTLE) return room(region);
        if ((rule!=3 && rule!=6) || ball<0 || ball>3 || trainers==0) return "";
        String[] names;
        switch (region) {
            case 5: names=new String[]{"Poké Ball","Super Ball","Hyper Ball","Master Ball"}; break;
            case 6: names=new String[]{"Pokéball","Superball","Hyperball","Meisterball"}; break;
            case 7: names=new String[]{"Poké Ball","Super Ball","Ultra Ball","Master Ball"}; break;
            case 8: names=new String[]{"Poké Ball","Mega Ball","Ultra Ball","Master Ball"}; break;
            case 9: names=new String[]{"モンスターボール","スーパーボール","ハイパーボール","マスターボール"}; break;
            default: names=new String[]{"Poké Ball","Great Ball","Ultra Ball","Master Ball"};
        }
        return names[ball];
    }

    private int picked() {
        int n=0;
        for (int i=3;i<9;i++) if (state[i]>=0) n++;
        return n;
    }

    private boolean taken(int entry) {
        for (int i=3;i<9;i++) if (state[i]==entry) return true;
        return false;
    }

    private boolean blocked(int entry) {
        if (unique<0) return false;
        if (taken(entry)) return true;
        for (int i=3;i<9 && unique==1;i++)
            if (state[i]>=0 && entries[state[i]].mon.species==entries[entry].mon.species) return true;
        return false;
    }

    private int slot(int entry) {
        for (int i=8;i>=3;i--) if (state[i]==entry) return i-3;
        return -1;
    }

    private boolean has(int wanted) {
        for (Entry e : entries) if (e.source==wanted) return true;
        return false;
    }

    private int nextBox() { // the next one with usable Pokémon, 0 for none
        int from=source>0 && source<rentals && !suggesting ? source : 0;
        for (int k=1;k<rentals;k++) {
            int box=(from+k-1)%(rentals-1)+1;
            if (has(box)) return box;
        }
        return 0;
    }

    private void show(int next) {
        suggesting=false;
        source=next;
        page=0;
    }

    void draw(Canvas c, Pokedex dex, int region) {
        icons=dex;
        places.clear();
        actions.clear();
        String[] w=words(region);
        float x=16+board.label(c,"1P",16,30,40,24,GOLD)+14;
        x+=board.label(c,cup(region),x,30,190,24,TEXT)+12;
        x+=board.label(c,ball(region)+(round!=0 ? "  "+w[24] : ""),x,30,190,20,GOLD)+14;
        String rules="Lv. "+low+"–"+high+(cap>0 ? "    "+w[18]+" "+cap : "");
        board.label(c,rules,x,30,Math.max(60,(registering!=0 ? 650 : 784)-x),18,DIM);
        if (registering!=0) right(c,w[23],784,30,130,19,GREEN);
        if (state[1]>READY) { question(c,w); return; }
        int box=nextBox();
        boolean inBox=!suggesting && source>0 && source<rentals;
        boolean creating=created<entries.length;
        float wide=creating ? 147.2f : wanted ? 186 : 250.7f, step=wide+8, left=16;
        if (wanted) {
            button(c,left,62,wide,42,"★ "+w[1],suggesting,GOLD,trainers>0 ? () -> suggesting=true : null);
            left+=step;
        }
        button(c,left,62,wide,42,w[2],!suggesting && source==0,TEXT,has(0) ? () -> show(0) : null);
        button(c,left+step,62,wide,42,w[3]+(inBox ? " "+source : "")+(box>0 ? "  ▸" : ""),inBox,TEXT,box>0 ? () -> show(box) : null);
        button(c,left+2*step,62,wide,42,w[4],!suggesting && source==rentals,TEXT,has(rentals) ? () -> show(rentals) : null);
        if (creating) button(c,left+3*step,62,wide,42,w[27],!suggesting && source>rentals,TEXT,() -> show(rentals+1));
        if (suggesting) advice(c,dex,w);
        else list(c,dex,w);
    }

    private void tray(Canvas c, float y) {
        int hover=picked();
        for (int i=0;i<6;i++) {
            int entry=state[3+i], place=i;
            float x=16+i*129.2f;
            area(c,x,y,122,84,false,entry<0 || state[1]>READY ? null : () -> send(REMOVE,place,entry));
            if (entry>=0) {
                board.picture(c,dexIcon(entry),x+33,y+30,54);
                center(c,entries[entry].name,x+61,y+69,110,17,TEXT);
                if (state[1]<=READY) center(c,"×",x+107,y+14,20,20,DIM);
            } else {
                if (i==hover && state[1]<=READY) board.ring(c,new RectF(x,y,x+122,y+84),GOLD);
                center(c,i==hover ? "+" : Integer.toString(i+1),x+61,y+42,60,i==hover ? 34 : 22,i==hover ? GOLD : DIM);
            }
        }
    }

    private Pokedex icons;
    private int dexIcon(int entry) { return icons.entries[entries[entry].mon.species].optInt(1); }

    private void list(Canvas c, Pokedex dex, String[] w) {
        icons=dex;
        tray(c,114);
        int[] shown=new int[entries.length];
        int count=0;
        if (source>rentals) {
            if (order!=null) for (int i : order) shown[count++]=i; // the best ones first
        } else for (int i=0;i<entries.length;i++) if (entries[i].source==source) shown[count++]=i;
        int pages=Math.max(1,(count+PAGE-1)/PAGE);
        page=Math.min(page,pages-1);
        boolean[] star=new boolean[entries.length];
        Advice a=advice[filter];
        if (a!=null && a.team!=null) for (int m : a.team.members) star[m]=true;
        int picked=picked();
        if (count==0) center(c,w[source>rentals && order==null ? 15 : 25],400,360,700,24,DIM);
        for (int i=0;i<PAGE && page*PAGE+i<count;i++) {
            int entry=shown[page*PAGE+i];
            Entry e=entries[entry];
            float x=16+i%3*258.6f, y=208+i/3*83;
            boolean mine=taken(entry) && unique>=0, blocked=!mine && blocked(entry);
            area(c,x,y,251,76,mine,mine ? () -> send(REMOVE,slot(entry),entry)
                    : blocked || picked==6 ? null : () -> send(ADD,entry));
            board.picture(c,dexIcon(entry),x+8,y+38,58);
            board.label(c,e.name,x+(source>rentals ? 70 : 76),y+22,source>rentals ? 90 : 130,21,blocked ? DIM : TEXT);
            if (source>rentals) {
                moves(c,dex,e.mon,x+70,y+45,18,174,14);
                right(c,"Lv. "+e.mon.level,x+212,y+22,50,14,DIM);
            } else {
                types(c,dex,e.mon,x+76,y+52,115);
                right(c,"Lv. "+e.mon.level,x+240,y+52,50,16,DIM);
            }
            if (blocked && source<=rentals) right(c,w[17],x+240,y+22,60,15,DIM);
            else if (star[entry]) center(c,"★",x+229,y+22,30,21,GOLD);
        }
        button(c,16,546,90,46,"◀",false,TEXT,pages>1 ? () -> page=(page+pages-1)%pages : null);
        button(c,114,546,90,46,"▶",false,TEXT,pages>1 ? () -> page=(page+1)%pages : null);
        board.label(c,(page+1)+" / "+pages,226,569,100,19,DIM);
        board.label(c,picked+" "+w[6],330,569,214,19,TEXT);
        button(c,560,546,224,46,w[5],state[2]!=0,TEXT,state[2]!=0 ? () -> send(ENTER) : null);
    }

    private static int chance(double won) { return won>=TeamBuilder.STRONG ? 0 : won>=TeamBuilder.CLOSE ? 1 : 2; }

    private void advice(Canvas c, Pokedex dex, String[] w) {
        icons=dex;
        boolean creating=created<entries.length;
        for (int i=0;i<(creating ? 4 : 3);i++) {
            int which=i;
            float step=creating ? 194 : 258.6f;
            button(c,16+i*step,112,step-7.6f,38,creating && i==ALL ? w[28] : w[i==CREATED ? 27 : 7+i],filter==i,TEXT,() -> {
                filter=which;
                if (advice[which]==null) compute(which);
            });
        }
        Advice a=advice[filter];
        if (a==null || a.team==null) {
            center(c,a!=null && a.done ? w[16] : w[15],400,330,700,24,DIM);
            return;
        }
        TeamBuilder.Team team=a.team;
        for (int i=0;i<team.members.length;i++) {
            Entry e=entries[team.members[i]];
            float x=16+i%2*388, y=160+i/2*106;
            area(c,x,y,380,98,false,null);
            board.picture(c,dexIcon(team.members[i]),x+10,y+49,72);
            board.label(c,e.name,x+94,y+22,150,23,TEXT);
            boolean rented=e.source==rentals, made=e.source>rentals;
            right(c,(made ? w[27] : rented ? w[4] : e.source==0 ? w[2] : w[3]+" "+e.source)+"  Lv. "+e.mon.level,
                    x+368,y+22,118,17,made ? GOLD : rented ? DIM : GREEN);
            if (made) moves(c,dex,e.mon,x+94,y+49,28,276,17);
            else types(c,dex,e.mon,x+94,y+49,270);
            float left=x+94;
            for (int k=0;k<2 && !made;k++) {
                int move=team.bestMoves[2*i+k];
                if (move!=0) left+=board.label(c,moveNames[move],left,y+77,Math.min(118,x+290-left),17,dex.color(moveTypes[move]))+12;
            }
            if (rule!=MEWTWO && !made) right(c,"▲ "+team.uses[i]+" / "+trainers,x+368,y+77,70,20,GREEN);
        }
        int[] count=new int[3], word={13,14,26}, color={GREEN,GOLD,WARN};
        for (double t : team.trainers) count[chance(t)]++;
        if (rule==MEWTWO) {
            int n=chance(team.trainers[0]);
            center(c,dex.entries[150].optString(0)+": "+w[word[n]],400,508,700,20,color[n]);
        } else {
            board.label(c,w[12],16,508,84,18,DIM);
            for (int t=0;t<trainers;t++) {
                int n=chance(team.trainers[t]);
                float x=104+t*44;
                board.surface(c,x,488,x+38,528,CARD,n==0,false);
                board.ring(c,new RectF(x,488,x+38,528),color[n]);
                boolean rival=rule==CASTLE && ball==ELITE && trainers==5 && t==4;
                center(c,rival ? "R" : Integer.toString(t+1),x+19,508,30,20,color[n]);
            }
            float left=118+trainers*44;
            for (int n=0;n<3;n++) if (count[n]>0) left+=board.label(c,w[word[n]]+" "+count[n],left,508,92,18,color[n])+14;
        }
        button(c,16,546,376,46,w[10],false,TEXT,this::another);
        int[] six=new int[6];
        Arrays.fill(six,-1);
        System.arraycopy(team.members,0,six,0,team.members.length);
        button(c,404,546,380,46,w[11],true,TEXT,() -> { show(source); send(TEAM,six); });
    }

    // The game asks something on the upper screen. Its cursor is moved with the control pad as always.
    private void question(Canvas c, String[] w) {
        if (icons!=null) tray(c,114);
        area(c,16,214,768,200,false,null);
        if (state[1]==LEVELS) center(c,w[20],400,280,720,26,WARN);
        center(c,w[19],400,state[1]==LEVELS ? 344 : 314,720,26,TEXT);
        button(c,16,430,376,90,"B   "+w[22],false,TEXT,() -> send(BUTTON,0));
        button(c,408,430,376,90,"A   "+w[21],true,TEXT,() -> send(BUTTON,1));
    }
}
