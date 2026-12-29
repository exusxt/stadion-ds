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
    private static native int[] stats();
    private static native byte[] snapshot();
    private static native void visible(boolean on);
    private static native void press(int code);
    private static native int[] icon(int key);

    static final class Displays implements DisplayManager.DisplayListener {
        private final StadionActivity activity;
        private DisplayManager manager;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable refresh = this::update;
        private BattlePanel panel;
        Displays(StadionActivity activity) { this.activity = activity; }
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
            Display target = null;
            for (Display d : manager.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
                if (d.isValid() && d.getState() != Display.STATE_OFF &&
                    d.getDisplayId() != activity.getWindowManager().getDefaultDisplay().getDisplayId()) {
                    target = d;
                    break;
                }
            }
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

    private BattlePanel(Context ctx, Display display) {
        super(ctx, display);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        setContentView(new Board(getContext()));
    }

    private static final class Board extends View implements Runnable {
        private static final int TEXT=0xffe6e9ee, DIM=0xffa4afbe, CARD=0xff1a1f27, GOLD=0xfff0b429;
        private static final int[] TYPES={0xb7b8a4,0xe56448,0xb6abff,0xd18edb,0xe6bc79,0xcbbb74,
            0xa9ce42,0x998ad2,0xaabbd1,0xff8848,0x67abff,0x80ce68,0xffd452,0xff77a3,
            0x7be2e2,0x957bff,0xaa9587,0xf5ace4,0x8b95a3};
        private static final String[] KEYS={"C▲","C▶","C▼","C◀"}, PICK={"B","C◀","C▲","A","C▼","C▶"};
        private static final String[] STATUS={"","SLP","PSN","TOX","PAR","FRZ","BRN"};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF[] hits = new RectF[37];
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
        private long nextTick;
        private int[] info = {-1,0,0,0,0};

        Board(Context ctx) {
            super(ctx);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            visible(true);
            post(this);
        }
        @Override protected void onDetachedFromWindow() {
            confirmation.clear();
            down = 0;
            removeCallbacks(this);
            visible(false);
            super.onDetachedFromWindow();
        }
        @Override public void run() {
            byte[] next = snapshot();
            if (!Arrays.equals(next, last)) {
                // Never confirm against another roster or a changed battle state.
                confirmation.clear();
                down = 0;
                if (next != null && last == null) info = stats();
                last = next;
                try { data = next == null ? null : new JSONArray(new String(next, java.nio.charset.StandardCharsets.UTF_8)); }
                catch (JSONException invalid) { data = null; }
                invalidate();
            }
            long now = SystemClock.elapsedRealtime();
            if (confirmation.expire(now)) invalidate();
            if (data == null && now >= nextTick) {
                info = stats();
                nextTick = now + 1000;
                invalidate();
            } else if (data != null) nextTick = 0;
            postDelayed(this, data == null ? 180 : 50);
        }
        private void label(Canvas c, String text, float x, float y, float w, float size, int color) {
            p.setTextSize(size);
            p.setColor(color);
            float width = p.measureText(text);
            if (width > w) p.setTextSize(size*w/width);
            c.drawText(text,x,y-(p.descent()+p.ascent())/2,p);
        }
        private void box(Canvas c, RectF b, int action, boolean active) {
            p.setColor(action!=0 && down==action ? 0xff374658 : active ? 0xff193b30 : CARD);
            c.drawRoundRect(b,12,12,p);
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

        @Override protected void onDraw(Canvas c) {
            Arrays.fill(hits,null);
            c.drawColor(0xff12161d);
            c.scale(getWidth()/800f,getHeight()/600f);
            if (data==null) { idle(c); return; }
            boolean pick=data.optBoolean(0);
            JSONArray team=data.optJSONArray(1), moves=data.optJSONArray(2);
            label(c,"1P",20,34,56,24,GOLD);
            label(c,"STADION  DS",82,34,280,22,TEXT);
            if (pick) {
                box(c,new RectF(656,10,784,57),36,false);
                label(c,"L   ↶",688,34,84,24,TEXT);
            }
            int rows=pick ? 3 : Math.max(3,team.length());
            float h=510f/rows;
            for(int i=0;i<team.length();i++) {
                JSONArray a=team.optJSONArray(i);
                float x=16+(pick ? i%2*390 : 0), y=68+(pick ? i/2 : i)*h;
                float mid=y+(h-10)/2, size=Math.min(74,h*.67f);
                int action = a.optInt(7);
                boolean armed = confirmation.armed(action);
                box(c,new RectF(x,y,x+378,y+h-10),action,armed||a.optBoolean(5)||(pick&&a.optBoolean(8)));
                int key=a.optInt(6);
                Bitmap bmp=icons.get(key);
                if (bmp==null && key!=0) {
                    int[] px=icon(key);
                    if (px!=null) icons.put(key,bmp=Bitmap.createBitmap(px,40,40,Bitmap.Config.ARGB_8888));
                }
                if (bmp!=null) c.drawBitmap(bmp,null,new RectF(x+8,mid-size/2,x+8+size,mid+size/2),p);
                label(c,a.optString(0),x+90,mid-15,182,24,TEXT);
                label(c,pick?PICK[i]:"Lv. "+a.optInt(1),x+289,mid-15,78,20,GOLD);
                if (armed) {
                    label(c,switchHint(),x+90,mid+16,274,20,GOLD);
                    continue;
                }
                int hp=a.optInt(2),max=a.optInt(3),status=a.optInt(4);
                float fraction=Math.min(1,hp/(float)Math.max(1,max));
                p.setColor(0xff394657);c.drawRoundRect(x+90,mid+12,x+230,mid+21,4,4,p);
                p.setColor(fraction>.5?0xff45c36a:fraction>.2?GOLD:0xffe5484d);
                c.drawRoundRect(x+90,mid+12,x+90+140*fraction,mid+21,4,4,p);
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
                label(c,choices[0],426,140,336,30,TEXT);
                if (data.optInt(3) == 1) {
                    box(c,new RectF(406,202,784,316),27,true);
                    label(c,"A",428,259,40,28,GOLD);
                    label(c,choices[2],478,259,285,28,TEXT);
                    box(c,new RectF(406,336,784,450),26,false);
                    label(c,"B",428,393,40,28,GOLD);
                    label(c,choices[1],478,393,285,28,TEXT);
                } else {
                    label(c,"←   "+choices[2],428,259,330,28,GOLD);
                    box(c,new RectF(406,336,784,450),28,false);
                    label(c,"L   ↶",428,393,330,28,DIM);
                }
            }
            if (!pick) for(int k=0;k<moves.length();k++) {
                JSONArray a=moves.optJSONArray(k);
                String name=a.optString(0);
                if(name.isEmpty()) continue;
                float y=68+k*127.5f;
                int color=0xff000000|TYPES[Math.min(TYPES.length-1,a.optInt(2))];
                box(c,new RectF(406,y,784,y+117),a.optInt(1)>0?10+k:0,false);
                label(c,KEYS[k],428,y+33,80,21,color);
                label(c,a.optInt(1)+" PP",661,y+33,106,20,DIM);
                label(c,name,428,y+80,336,29,TEXT);
            }
        }
        private int hit(MotionEvent e) {
            for(int i=1;i<hits.length;i++) if(hits[i]!=null && hits[i].contains(
                    e.getX()*800/getWidth(),e.getY()*600/getHeight())) return i;
            return 0;
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch(e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: down=hit(e);break;
                case MotionEvent.ACTION_UP:
                    if (down != 0 && down == hit(e)) {
                        boolean send = confirmation.accept(down, SystemClock.elapsedRealtime());
                        if (down >= 20 && down <= 25) {
                            performHapticFeedback(send ? HapticFeedbackConstants.VIRTUAL_KEY
                                                       : HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        if (send) press(down);
                    } else confirmation.clear();
                    down=0;break;
                case MotionEvent.ACTION_CANCEL: confirmation.clear(); down=0;break;
            }
            invalidate();
            return true;
        }
    }
}
