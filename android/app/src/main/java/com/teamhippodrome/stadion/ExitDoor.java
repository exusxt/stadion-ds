package com.teamhippodrome.stadion;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.RelativeLayout;

// The way back to the launcher. Usually it is the door at the end of the panel's tabs (Pokedex). This one is on the
// game's picture, for when there are no tabs to be seen: the panel is off, there is no second screen, or another app
// covers it. It shows for a while when the game starts without tabs, and whenever the picture is touched. Without tabs
// the Back key asks too, for devices without a touchscreen.
final class ExitDoor extends View implements Runnable {
    static boolean tabs; // the panel's tabs, with their door, are on a screen (UI thread)

    private static final int START=10000, TOUCH=4000, TICK=500, GRACE=3000;
    private final StadionActivity activity;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable hide=()->setVisibility(GONE);
    private final float unit;
    private boolean alone; // the game runs and there are no tabs
    private int without;   // for how long already: the panel needs a moment to appear
    private AlertDialog question;

    ExitDoor(StadionActivity activity) {
        super(activity);
        this.activity=activity;
        unit=getResources().getDisplayMetrics().density;
        setVisibility(GONE);
        setContentDescription(words(0)[4]);
        setOnClickListener(v->ask());
    }

    RelativeLayout.LayoutParams place() { // the middle above is free of the touch controls (touch_controls.cpp)
        RelativeLayout.LayoutParams at=new RelativeLayout.LayoutParams((int)(56*unit),(int)(48*unit));
        at.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        at.addRule(RelativeLayout.CENTER_HORIZONTAL);
        at.topMargin=(int)(8*unit);
        return at;
    }

    void start() {
        stop();
        post(this);
    }

    void stop() {
        removeCallbacks(this);
        removeCallbacks(hide);
        setVisibility(GONE);
        alone=false;
        without=0;
        if (question!=null) question.dismiss();
        question=null;
    }

    @Override public void run() {
        without=BattlePanel.running() && !tabs ? without+TICK : 0;
        boolean now=without>=GRACE;
        if (now && !alone) show(START);
        alone=now;
        postDelayed(this,TICK);
    }

    private void show(int time) {
        removeCallbacks(hide);
        setVisibility(VISIBLE);
        bringToFront();
        postDelayed(hide,time);
    }

    // split: the tabs are beside the picture
    void touched(MotionEvent e, boolean split) {
        if (e.getActionMasked()==MotionEvent.ACTION_DOWN && !(split && tabs) && BattlePanel.running()) show(TOUCH);
    }

    // true: the key is not for the game
    boolean key(KeyEvent e) {
        if (!alone || e.getKeyCode()!=KeyEvent.KEYCODE_BACK || e.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) return false;
        if (e.getAction()==KeyEvent.ACTION_UP && !e.isCanceled()) ask();
        return true;
    }

    private void ask() {
        if (question!=null && question.isShowing() || activity.isFinishing()) return;
        String[] words=words(BattlePanel.stats()[0]);
        question=new AlertDialog.Builder(activity,android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(words[0]).setMessage(words[1]+"\n"+words[2])
                .setNegativeButton(words[3],null)
                .setPositiveButton(words[4],(d,which)->BattlePanel.toLauncher()).create();
        question.show();
        question.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }

    @Override protected void onDraw(Canvas c) {
        p.setColor(isPressed() ? 0xff374658 : 0xd83a2226);
        c.drawRoundRect(0,0,getWidth(),getHeight(),10*unit,10*unit,p);
        c.translate(getWidth()/2f-unit,getHeight()/2f);
        c.scale(unit,unit);
        draw(c,p,0,0);
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    static void draw(Canvas c, Paint p, float x, float y) {
        p.setColor(0xffff9f93);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        c.drawLines(new float[]{x+2,y-12,x-11,y-12, x-11,y-13.5f,x-11,y+13.5f, x-11,y+12,x+2,y+12,
                x-4,y,x+13,y, x+6,y-7,x+13,y, x+13,y,x+6,y+7},p);
        p.setStyle(Paint.Style.FILL);
    }

    // question, two lines of warning, stay, leave
    static String[] words(int region) {
        String words;
        switch (region) {
            case 5: words="Retour au lanceur ?|Le jeu va se fermer.|Tout ce qui n’est pas sauvegardé sera perdu, même un combat en cours.|Continuer à jouer|Vers le lanceur"; break;
            case 6: words="Zurück zum Launcher?|Das Spiel wird beendet.|Alles seit dem letzten Speichern geht verloren, auch ein laufender Kampf.|Weiterspielen|Zum Launcher"; break;
            case 7: words="¿Volver al lanzador?|El juego se cerrará.|Se perderá todo lo que no se haya guardado, también un combate en curso.|Seguir jugando|Ir al lanzador"; break;
            case 8: words="Tornare al launcher?|Il gioco verrà chiuso.|Tutto ciò che non è stato salvato andrà perso, anche una lotta in corso.|Continua a giocare|Vai al launcher"; break;
            case 9: words="ランチャーに戻りますか？|ゲームを終了します。|セーブしていない内容は、バトル中のものも含めて失われます。|ゲームを続ける|ランチャーへ"; break;
            default: words="Back to the launcher?|The game will close.|Everything since the last save will be lost, including a battle in progress.|Keep playing|To the launcher";
        }
        return words.split("[|]");
    }
}
