package com.teamhippodrome.stadion;

import android.app.Presentation;
import android.content.Context;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.LruCache;
import android.view.*;
import org.json.*;
import java.util.Arrays;

final class BattlePanel extends Presentation {
    private static native int setting();
    private static native boolean oledEnabled();
    static native boolean cry(int species);
    static native int[] stats();
    private static native byte[] snapshot();
    private static native byte[] catalog();
    private static native void visible(boolean on);
    private static native void press(int code);
    static native void toLauncher(); // ends the game
    static native boolean running(); // it has got as far as its menus
    private static native int[] icon(int key);
    private static native void timing(long ns, boolean frame);

    static final class Displays implements DisplayManager.DisplayListener {
        private final StadionActivity activity;
        private DisplayManager manager;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable refresh = this::update;
        private BattlePanel panel;
        private PanelLayout side; // beside the game, on devices with one screen
        Displays(StadionActivity activity) { this.activity = activity; }
        static Display second(StadionActivity activity, DisplayManager manager) { // null: one screen
            for (Display d : manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
                if (d.isValid() && d.getState() != Display.STATE_OFF &&
                    d.getDisplayId() != activity.getWindowManager().getDefaultDisplay().getDisplayId()) return d;
            }
            return null;
        }
        void start() {
            if (manager != null) return;
            manager = activity.getSystemService(DisplayManager.class);
            manager.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
            update();
        }
        void stop() {
            if (manager != null) manager.unregisterDisplayListener(this);
            manager = null;
            handler.removeCallbacks(refresh);
            close();
            if (side != null) side.empty(); // its place stays, so the game's picture does not change its size
        }
        private void close() {
            if (panel != null) panel.dismiss();
            panel = null;
        }
        private void update() {
            if (manager == null || activity.isFinishing()) return;
            handler.removeCallbacks(refresh);
            int mode = setting();
            if (mode < 0 || stats()[0] < 0) handler.postDelayed(refresh, 500);
            mode = setting();
            if (mode != 1) { close(); return; }
            if (TouchPad.split() != 0) {
                close();
                if (side == null) side = activity.addPanel();
                side.fill(activity);
                return;
            }
            Display target = second(activity, manager);
            if (target != null && panel != null && panel.isShowing() &&
                target.getDisplayId() == panel.getDisplay().getDisplayId()) return;
            close();
            if (target != null) {
                try {
                    panel = new BattlePanel(activity, target);
                    panel.show();
                } catch (WindowManager.InvalidDisplayException | WindowManager.BadTokenException e) {
                    close();
                }
            }
        }
        public void onDisplayAdded(int id) { update(); }
        public void onDisplayChanged(int id) { update(); }
        public void onDisplayRemoved(int id) { update(); }
    }

    private BattlePanel(StadionActivity ctx, Display display) {
        super(ctx, display);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        PanelLayout content = new PanelLayout(getContext(),false);
        content.fill(ctx);
        setContentView(content);
        // The work for one lower-screen picture: laying out and recording it, then the render thread's part.
        getWindow().addOnFrameMetricsAvailableListener((window, m, dropped) -> timing(
            m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) + m.getMetric(FrameMetrics.DRAW_DURATION) +
            m.getMetric(FrameMetrics.SYNC_DURATION) + m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION) +
            m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION), true), new Handler(Looper.getMainLooper()));
    }

    static final class Board extends View implements Runnable {
        static final int TEXT=0xffe6e9ee, DIM=0xffa4afbe, CARD=0xff1a1f27, GOLD=0xfff0b429;
        private static final int[] TYPES={0xb7b8a4,0xe56448,0xb6abff,0xd18edb,0xe6bc79,0xcbbb74,
            0xa9ce42,0x998ad2,0xaabbd1,0xff8848,0x67abff,0x80ce68,0xffd452,0xff77a3,
            0x7be2e2,0x957bff,0xaa9587,0xf5ace4,0x8b95a3};
        private static final String[] KEYS={"C▲","C▶","C▼","C◀"};
        static final String[] PICK={"B","C◀","C▲","A","C▼","C▶"};
        private static final String[] STATUS={"","SLP","PSN","TOX","PAR","FRZ","BRN"};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF[] hits = new RectF[TeamPanel.FOE+6];
        private final LruCache<Integer,Bitmap> icons = new LruCache<>(32);
        private byte[] last;
        private JSONArray data;
        private int down;
        private final SwitchConfirmation confirmation = new SwitchConfirmation();

        private String switchHint() {
            switch (info[0]) {
                case 5: return "Toucher à nouveau pour changer";
                case 6: return "Zum Wechseln erneut tippen";
                case 7: return "Toca otra vez para cambiar";
                case 8: return "Tocca di nuovo per cambiare";
                case 9: return "もう一度タップして交代";
                default: return "Tap again to switch";
            }
        }
        private static final String[] ROM = {"US 1.0","US 1.1","US 1.2","EU 1.0","EU 1.1","FR","DE","ES","IT","JP"};
        private static final long started = SystemClock.elapsedRealtime();
        private long nextTick, nextCatalog;
        private Pokedex dex;
        private final TeamPanel team = new TeamPanel(this);
        private final TeamPick pick = new TeamPick(this);
        private final MiniGames mini = new MiniGames(this);
        private final BattleHints hints = new BattleHints(this);
        private boolean dexTouch, pickTouch, oled;
        private final PanelLayout layout;
        boolean tabPad;          // the controller has a tab here
        private boolean playing; // a battle or the team selection is on the panel
        private long quiet;
        boolean oled() { return oled; }
        // what the tabs, and the line of buttons above them, leave for the battle
        private int room() { return Pokedex.HEIGHT-(tabPad ? PadKeys.LINE : 0); }

        // In the menus the controller is in front. Battles and the team selection come to the front by themselves, and
        // for a moment take no taps, which were still meant for the controller.
        private void followGame(long now) {
            layout.showGame(mini.playing(),mini.menu());
            if (!tabPad) return;
            boolean next=data!=null || picking() || mini.active();
            if (next!=playing) {
                playing=next;
                if (dex!=null && dex.follow(next)) {
                    quiet=now+400;
                    cancelTouch();
                    confirmation.clear();
                    invalidate();
                }
            }
            boolean asking=dex!=null && dex.leaving(); // the question is below the controller
            layout.showPad(dex==null ? data==null : dex.padOpen() && !asking,dex!=null && !dex.open() && !asking,dex!=null);
        }

        // START goes on from a mini-game's instructions, so no pause menu follows.
        boolean startsGame() { return mini.helps(); }

        private boolean picking() { return data==null && dex!=null && pick.active(); }

        int typeColor(int type) { return 0xff000000 | TYPES[type]; }

        void picture(Canvas c, int key, float left, float mid, float size) {
            Bitmap bmp=icons.get(key);
            if (bmp==null && key!=0) {
                int[] px=icon(key);
                if (px!=null) icons.put(key,bmp=Bitmap.createBitmap(px,40,40,Bitmap.Config.ARGB_8888));
            }
            if (bmp!=null) c.drawBitmap(bmp,null,new RectF(left,mid-size/2,left+size,mid+size/2),p);
        }
        private int[] info = {-1,0,0,0,0};

        final StadionActivity activity;
        Board(Context ctx, StadionActivity activity, PanelLayout layout) {
            super(ctx);
            this.layout=layout;
            this.activity=activity;
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            visible(true);
            post(this);
        }
        @Override protected void onDetachedFromWindow() {
            ExitDoor.tabs=false;
            confirmation.clear();
            cancelTouch();
            removeCallbacks(this);
            hints.clear();
            cry(0);
            visible(false);
            super.onDetachedFromWindow();
        }
        @Override public void run() {
            long start = System.nanoTime();
            poll();
            timing(System.nanoTime() - start, false);
        }
        private void poll() {
            byte[] next = snapshot();
            if (!Arrays.equals(next, last)) {
                // Never confirm against another roster or a changed battle state.
                confirmation.clear();
                cancelTouch();
                if (next != null && last == null) info = stats();
                last = next;
                try { data = next == null ? null : new JSONArray(new String(next, java.nio.charset.StandardCharsets.UTF_8)); }
                catch (JSONException invalid) { data = null; }
                if (data == null || !data.optBoolean(0)) team.clear();
                if (data == null || data.optBoolean(0)) Arrays.fill(bars,null);
                invalidate();
            }
            long now = SystemClock.elapsedRealtime();
            boolean theme = oledEnabled();
            if (oled != theme) {
                oled = theme;
                invalidate();
                layout.redraw();
            }
            if (dex==null && now>=nextCatalog) {
                nextCatalog=now+1000;
                byte[] bytes=catalog();
                if (bytes!=null) {
                    info=stats();
                    try {
                        dex=new Pokedex(this,new JSONArray(new String(bytes,java.nio.charset.StandardCharsets.UTF_8)),info[0],tabPad && data==null);
                        ExitDoor.tabs=true;
                        cancelTouch();
                        confirmation.clear();
                        invalidate();
                    } catch (JSONException invalid) {
                        android.util.Log.e("StadionDS","Invalid Pokédex data",invalid);
                        nextCatalog=Long.MAX_VALUE;
                    }
                }
            }
            hints.update(data,dex==null?null:dex.index,dex==null?null:dex.entries);
            if (dex!=null) {
                dex.opponent(data==null?0:data.optInt(7));
                dex.updateTools(now);
            }
            if (dex!=null && pick.poll(dex) && data==null) invalidate();
            if (dex!=null && mini.poll()) invalidate();
            followGame(now);
            if (confirmation.expire(now)) invalidate();
            if (data == null && now >= nextTick) {
                info = stats();
                nextTick = now + 1000;
                invalidate();
            } else if (data != null) nextTick = 0;
            postDelayed(this, mini.active() ? 100 : data == null && !pick.active() ? 180 : 50);
        }
        float label(Canvas c, String text, float x, float y, float w, float size, int color) {
            p.setTextSize(size);
            p.setColor(color);
            float width = p.measureText(text);
            if (width > w) p.setTextSize(size*w/width);
            c.drawText(text,x,y-(p.descent()+p.ascent())/2,p);
            return Math.min(width,w);
        }
        void surface(Canvas c, float left, float top, float right, float bottom,
                     int normal, boolean active, boolean pressed) {
            int fill = pressed ? 0xff374658 : active ? 0xff193b30 : normal;
            if (oled) fill = pressed ? 0xff203446 : active ? 0xff062117 : Color.BLACK;
            p.setColor(fill);
            c.drawRoundRect(left,top,right,bottom,12,12,p);
            if (oled) {
                float width = p.getStrokeWidth();
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.5f);
                p.setColor(pressed ? 0xff89b9e8 : active ? 0xff45c36a : 0xff394657);
                c.drawRoundRect(left,top,right,bottom,12,12,p);
                p.setStyle(Paint.Style.FILL);
                p.setStrokeWidth(width);
            }
        }
        float measure(String text, float size) {
            p.setTextSize(size);
            return p.measureText(text);
        }
        void ring(Canvas c, RectF b, int color) {
            float width = p.getStrokeWidth();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.5f);
            p.setColor(color);
            c.drawRoundRect(b,12,12,p);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeWidth(width);
        }
        void box(Canvas c, RectF b, int action, boolean active) {
            surface(c,b.left,b.top,b.right,b.bottom,CARD,active,action!=0 && down==action);
            if (action>0) hits[action]=b;
        }
        private void idle(Canvas c) {
            int green = 0xff54d68a, warn = 0xffff9269;
            int id = info[0], count = info[1], rec = info[3];
            boolean de = id == 6 || (id < 0 && "de".equals(java.util.Locale.getDefault().getLanguage()));
            String off = de ? "Aus" : "Off";
            String clock = android.text.format.DateFormat.getTimeFormat(getContext()).format(new java.util.Date());
            long seconds = (SystemClock.elapsedRealtime() - started) / 1000;
            String elapsed = String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
            // Two stacked screens and a stadium oval, drawn at display resolution.
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6);
            p.setColor(green);
            c.drawRoundRect(42,44,124,91,11,11,p);
            c.drawOval(62,56,104,79,p);
            p.setColor(GOLD);
            c.drawRoundRect(42,104,124,135,9,9,p);
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Typeface.create("sans-serif-black",Typeface.ITALIC));
            label(c,"STADION",146,87,278,62,TEXT);
            label(c,"DS",431,87,100,62,GOLD);
            p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            label(c,clock,568,84,190,43,TEXT);
            p.setColor(0xff303a46);
            c.drawRect(40,170,760,172,p);
            label(c,id<0 ? "Launcher" : "ROM   /   "+(id<ROM.length ? ROM[id] : "?"),42,216,307,28,green);
            label(c,(de?"Sitzung   ":"Session   ")+elapsed,464,216,292,26,DIM);
            box(c,new RectF(40,266,760,404),0,false);
            box(c,new RectF(40,424,760,562),0,false);
            label(c,de?"HD-Texturen":"HD textures",68,307,350,28,TEXT);
            label(c,id<0 ? "—" : count<0 ? (de?"Kein Paket":"No pack") : count==0 ? off :
                    count+(de?" Einträge":" entries"),68,362,322,30,count<0?warn:DIM);
            label(c,de?"Ersetzungen":"Replacements",442,307,285,26,DIM);
            label(c,id<0?"—":Integer.toString(info[2]),442,362,285,40,info[2]>0?green:TEXT);
            label(c,de?"Aufnahme":"Capture",68,465,320,28,TEXT);
            label(c,id<0?"—":rec==-2?"Limit":rec<0?(de?"Fehler":"Error"):rec==0?off:(de?"Aktiv":"On"),
                    68,520,320,30,rec<0?warn:rec>0?GOLD:DIM);
            label(c,de?"Neue Dateien":"New files",442,465,285,26,DIM);
            label(c,id<0?"—":Integer.toString(info[4]),442,520,285,40,TEXT);
        }

        private final PanelPlus.Bar[] bars = new PanelPlus.Bar[7];
        private int detail = -1;
        private final Runnable inspect = () -> {
            if (down < 10 || down > 13) return;
            detail = down - 10;
            confirmation.clear();
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            invalidate();
        };

        private void cancelTouch() {
            removeCallbacks(inspect);
            detail = -1;
            down = 0;
        }

        private boolean option(int flag) {
            return data != null && !data.optBoolean(0) && (data.optInt(4) & flag) != 0;
        }

        private void health(Canvas c, int slot, JSONArray card, int hp, int max, float x, float y, float width) {
            float goal = Math.min(1,hp/(float)Math.max(1,max)), shown = goal;
            if (option(PanelPlus.ANIMATE)) {
                if (bars[slot] == null) bars[slot] = new PanelPlus.Bar();
                String key = card.optString(0)+"/"+card.optInt(6)+"/"+max;
                shown = bars[slot].update(key,goal,SystemClock.uptimeMillis());
                if (Math.abs(shown-goal) > .0001f) postInvalidateOnAnimation();
            }
            meter(c,x,y,width,shown,life(shown));
        }
        static int life(float left) { return left>.5?0xff45c36a:left>.2?GOLD:0xffe5484d; }
        void meter(Canvas c, float x, float y, float width, float shown, int color) {
            p.setColor(0xff394657);
            c.drawRoundRect(x,y,x+width,y+9,4,4,p);
            p.setColor(color);
            c.drawRoundRect(x,y,x+width*shown,y+9,4,4,p);
        }
        // The Control Stick, as a sign
        void stick(Canvas c, float x, float y) {
            p.setColor(DIM);
            c.drawCircle(x,y,16,p);
            p.setColor(TEXT);
            c.drawCircle(x,y,9,p);
        }

        private String stages(int side) {
            if (!option(PanelPlus.STAGES)) return "";
            JSONArray values = data.optJSONArray(6).optJSONArray(side);
            String[] names = info[0]==6 ? new String[]{"ANG","VER","INI","SPE","GEN","FLU"}
                                      : new String[]{"ATK","DEF","SPE","SPC","ACC","EVA"};
            StringBuilder result = new StringBuilder();
            for (int i=0;i<6;i++) {
                int n = values.optInt(i);
                if (n != 0) result.append(names[i]).append(n>0?"+":"").append(n).append("  ");
            }
            return result.toString();
        }

        private float header(Canvas c) {
            JSONArray foe = data.optJSONArray(5);
            label(c,"1P",20,34,56,24,GOLD);
            if (option(PanelPlus.FOE) && foe.length()>0) {
                String type = foe.optString(4);
                if (!foe.optString(5).isEmpty()) type += " / "+foe.optString(5);
                label(c,"VS",82,34,42,19,DIM);
                label(c,foe.optString(0),130,34,187,23,TEXT);
                label(c,type,326,34,190,19,GOLD);
                health(c,6,foe,foe.optInt(1),foe.optInt(2),528,29,181);
                int status = foe.optInt(3);
                if (status>0 && status<STATUS.length) label(c,STATUS[status],720,34,62,18,GOLD);
            } else {
                bars[6] = null;
                label(c,"STADION  DS",82,34,280,22,TEXT);
            }
            String own = stages(0), other = stages(1);
            if (own.isEmpty() && other.isEmpty()) return 68;
            if (!own.isEmpty()) label(c,"1P   "+own,20,73,370,19,0xff54d68a);
            if (!other.isEmpty()) label(c,"VS   "+other,414,73,365,19,GOLD);
            return 101;
        }

        private void description(Canvas c, JSONArray move) {
            c.drawColor(0xb0000000);
            box(c,new RectF(44,76,756,524),0,false);
            label(c,move.optString(0),76,131,447,34,TEXT);
            label(c,move.optString(4),535,131,189,25,GOLD);
            int power = move.optInt(5);
            String[] fields;
            switch (info[0]) {
                case 5: fields = new String[]{"Puissance","Précision"}; break;
                case 6: fields = new String[]{"Stärke","Genauigkeit"}; break;
                case 7: fields = new String[]{"Potencia","Precisión"}; break;
                case 8: fields = new String[]{"Potenza","Precisione"}; break;
                case 9: fields = new String[]{"威力","命中率"}; break;
                default: fields = new String[]{"Power","Accuracy"};
            }
            label(c,fields[0]+"  "+(power>=2?power:"—"),76,201,275,24,DIM);
            label(c,fields[1]+"  "+move.optInt(6)+"%",376,201,350,24,DIM);
            android.text.TextPaint text = new android.text.TextPaint(p);
            text.setColor(TEXT);
            String body = move.optString(7).replace('\n',' ');
            android.text.StaticLayout layout;
            int size = 27;
            do {
                text.setTextSize(size--);
                layout = android.text.StaticLayout.Builder.obtain(body,0,body.length(),text,644).build();
            } while (layout.getHeight()>240 && size>12);
            c.save();
            c.translate(76,248);
            layout.draw(c);
            c.restore();
        }

        @Override protected void onDraw(Canvas c) {
            Arrays.fill(hits,null);
            c.drawColor(oled ? Color.BLACK : 0xff12161d);
            c.scale(getWidth()/800f,getHeight()/600f);
            c.save();
            content(c);
            c.restore();
            if (dex!=null && dex.leaving()) dex.ask(c);
        }
        private void content(Canvas c) {
            if (dex!=null) {
                dex.draw(c,data!=null,picking()?TeamPick.title(info[0]):null);
                if (dex.open()) return;
                if (data==null && !picking() && mini.active()) {
                    c.clipRect(0,0,800,layout.room());
                    mini.draw(c,dex,layout.room());
                    return;
                }
                c.clipRect(0,0,800,room());
                c.scale(1,room()/600f);
            }
            if (picking()) { pick.draw(c,dex,info[0]); return; }
            if (data==null) { idle(c); return; }
            boolean pick=data.optBoolean(0);
            if (pick && dex!=null && team.draw(c,data,dex,info[0])) return;
            JSONArray team=data.optJSONArray(1), moves=data.optJSONArray(2);
            float top = header(c);
            if (pick) {
                box(c,new RectF(656,10,784,57),36,false);
                label(c,"L   ↶",688,34,84,24,TEXT);
            }
            int rows=pick ? 3 : Math.max(3,team.length());
            float h=(578-top)/rows;
            int advised=!pick && data.optInt(3)!=0 ? TeamPanel.advised(data) : -1;
            int change=pick || data.optInt(3)!=0 ? -1 : hints.change();
            for(int i=0;i<team.length();i++) {
                JSONArray a=team.optJSONArray(i);
                float x=16+(pick ? i%2*390 : 0), y=top+(pick ? i/2 : i)*h;
                float mid=y+(h-10)/2, size=Math.min(74,h*.67f);
                int action = a.optInt(7);
                boolean armed = confirmation.armed(action);
                box(c,new RectF(x,y,x+378,y+h-10),action,armed||a.optBoolean(5)||(pick&&a.optBoolean(8)));
                if (i==advised || i==change) ring(c,new RectF(x,y,x+378,y+h-10),GOLD);
                picture(c,a.optInt(6),x+8,mid,size);
                label(c,a.optString(0),x+90,mid-15,i==change?152:182,24,TEXT);
                if (i==change) label(c,"★",x+254,mid-15,30,24,GOLD);
                label(c,pick?PICK[i]:"Lv. "+a.optInt(1),x+289,mid-15,78,20,GOLD);
                if (armed) {
                    label(c,switchHint(),x+90,mid+16,274,20,GOLD);
                    continue;
                }
                int hp=a.optInt(2),max=a.optInt(3),status=a.optInt(4);
                health(c,i,a,hp,max,x+90,mid+12,140);
                label(c,hp+"/"+max+(status>0&&status<STATUS.length?" "+STATUS[status]:""),x+239,mid+16,128,19,DIM);
            }
            if (data.optInt(3) != 0) {
                String[] choices;
                switch (info[0]) {
                    case 5: choices = new String[]{"Changer de Pokémon ?", "Continuer", "Changer"}; break;
                    case 6: choices = new String[]{"Pokémon wechseln?", "Weiterkämpfen", "Wechseln"}; break;
                    case 7: choices = new String[]{"¿Cambiar Pokémon?", "Continuar", "Cambiar"}; break;
                    case 8: choices = new String[]{"Cambiare Pokémon?", "Continua", "Cambia"}; break;
                    case 9: choices = new String[]{"ポケモンを変えますか？", "続ける", "交代"}; break;
                    default: choices = new String[]{"Switch Pokémon?", "Stay in", "Switch"}; break;
                }
                if (data.optInt(3)==3) {
                    label(c,"…",426,140,336,30,DIM);
                    return;
                }
                String incoming=data.optString(8);
                if (!incoming.isEmpty()) {
                    String prefix;
                    switch (info[0]) {
                        case 5: prefix="Adversaire : "; break;
                        case 6: prefix="Gegner bringt "; break;
                        case 7: prefix="Rival envía a "; break;
                        case 8: prefix="Avversario: "; break;
                        case 9: prefix="あいてのつぎは "; break;
                        default: prefix="Opponent sends out ";
                    }
                    label(c,prefix+incoming,426,121,336,25,GOLD);
                }
                label(c,choices[0],426,incoming.isEmpty()?140:164,336,30,TEXT);
                if (data.optInt(3) == 1) {
                    // Only the highlight follows the advice. Both answers always work.
                    boolean stay=advised>=0 && team.optJSONArray(advised).optBoolean(5);
                    box(c,new RectF(406,202,784,316),27,!stay);
                    label(c,"A",428,259,40,28,GOLD);
                    label(c,choices[2],478,259,285,28,TEXT);
                    box(c,new RectF(406,336,784,450),26,stay);
                    label(c,"B",428,393,40,28,GOLD);
                    label(c,choices[1],478,393,285,28,TEXT);
                } else {
                    label(c,"←   "+choices[2],428,259,330,28,GOLD);
                    box(c,new RectF(406,336,784,450),28,false);
                    label(c,"L   ↶",428,393,330,28,DIM);
                }
                if (advised>=0) this.team.advice(c,data,advised,info[0],choices[1],choices[2]);
            }
            if (!pick && moves.length()>0) moves(c,moves,top,change);
            if (detail>=0 && detail<moves.length()) description(c,moves.optJSONArray(detail));
        }
        private void moves(Canvas c, JSONArray moves, float top, int change) {
            int lock=BattleHints.lock(data), best=lock==0 ? hints.move() : -1;
            boolean pass=BattleHints.canPass(data);
            float step=(578-top)/(lock==0 ? 4 : 4.9f), line=step<115 ? 27 : 33;
            for(int k=0;k<moves.length();k++) {
                JSONArray a=moves.optJSONArray(k);
                String name=a.optString(0).trim();
                if(name.isEmpty()) continue;
                float y=top+k*step;
                boolean usable=BattleHints.usable(data,a), blocked=BattleHints.blocked(a);
                int color=usable ? 0xff000000|TYPES[Math.min(TYPES.length-1,a.optInt(2))] : 0xff5b6675;
                RectF b=new RectF(406,y,784,y+step-10);
                box(c,b,usable || option(PanelPlus.DETAILS)?10+k:0,false);
                label(c,KEYS[k],428,y+line,60,21,color);
                // The best move keeps a pale star when a switch is better still.
                if (k==best && usable) {
                    if (change<0) ring(c,b,GOLD);
                    label(c,change<0?"★":"☆",500,y+line,34,24,change<0?GOLD:DIM);
                }
                if (blocked) label(c,BattleHints.disabled(info[0]),500,y+line,150,20,0xffff9269);
                else if (option(PanelPlus.MATCHUP)) {
                    int q=a.optInt(3,-1);
                    label(c,PanelPlus.matchup(q),545,y+line,96,23,q>4?0xff54d68a:q<4?0xffff9269:DIM);
                }
                label(c,a.optInt(1)+" PP",661,y+line,106,20,usable?DIM:a.optInt(1)==0?0xffff9269:0xff5b6675);
                float below=y+(step<115 ? step-35 : 80);
                float width=label(c,name,428,below,336,step<115?25:29,usable?TEXT:0xff7b8696);
                if (blocked) { // struck through
                    p.setColor(0xffff9269);
                    c.drawRect(424,below-1.5f,432+width,below+1.5f,p);
                }
            }
            if (lock==0) return;
            float y=top+4*step;
            if (pass) box(c,new RectF(406,y,784,578),BattleHints.PASS,true);
            String reason=BattleHints.reason(info[0],lock);
            float mid=(y+578)/2;
            label(c,reason,428,mid,pass?206:336,21,GOLD);
            if (pass) label(c,"▶  "+BattleHints.pass(info[0],lock),646,mid,122,22,TEXT);
        }

        private int hit(MotionEvent e) {
            for(int i=1;i<hits.length;i++) if(hits[i]!=null && hits[i].contains(
                    e.getX()*800/getWidth(),e.getY()*600/getHeight()*(dex==null?1f:600f/room()))) return i;
            return 0;
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            // Route the entire gesture to one surface, even if it crosses the tab bar.
            float x=e.getX()*800/getWidth(), y=e.getY()*600/getHeight();
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) {
                if (SystemClock.elapsedRealtime()<quiet) return false;
                dexTouch=dex!=null && (dex.leaving() || dex.open() || y>=Pokedex.HEIGHT);
                pickTouch=!dexTouch && picking();
                if (dexTouch || pickTouch) {
                    cancelTouch();
                    confirmation.clear();
                }
            }
            if (dexTouch) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dex.start(x,y); break;
                    case MotionEvent.ACTION_MOVE: dex.move(x,y); break;
                    case MotionEvent.ACTION_UP: dex.finish(x,y); dexTouch=false; break;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL: dex.cancel(); break;
                }
                invalidate();
                return true;
            }
            if (pickTouch) {
                y*=600f/room();
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: pick.start(x,y); break;
                    case MotionEvent.ACTION_MOVE: pick.move(x,y); break;
                    case MotionEvent.ACTION_UP: pick.finish(x,y); pickTouch=false; break;
                    case MotionEvent.ACTION_POINTER_DOWN:
                    case MotionEvent.ACTION_CANCEL: pick.cancel(); break;
                }
                invalidate();
                return true;
            }
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down=hit(e);
                    if (down>=10 && down<=13 && option(PanelPlus.DETAILS))
                        postDelayed(inspect, ViewConfiguration.getLongPressTimeout());
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (down != hit(e)) { cancelTouch(); confirmation.clear(); }
                    break;
                case MotionEvent.ACTION_UP:
                    if (down>=TeamPanel.FOE) {
                        if (down==hit(e)) team.tap(down);
                    } else if (detail<0 && down != 0 && down == hit(e) &&
                            (down<10 || down>13 || BattleHints.usable(data,data.optJSONArray(2).optJSONArray(down-10)))) {
                        boolean send = confirmation.accept(down, SystemClock.elapsedRealtime());
                        if (down >= 20 && down <= 25) {
                            performHapticFeedback(send ? HapticFeedbackConstants.VIRTUAL_KEY
                                                       : HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        if (send) press(down);
                    } else confirmation.clear();
                    cancelTouch();break;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL: confirmation.clear(); cancelTouch();break;
            }
            invalidate();
            return true;
        }
    }
}
