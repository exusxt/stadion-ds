package com.teamhippodrome.stadion;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.Collections;

// Draws a layout of PadKeys and sends what it presses to the game and the launcher as controller 1.
final class TouchPad extends View {
    static native boolean enabled(); // the controller as a tab of the panel
    // The panel beside the game: 0 no or not yet, 1 with a 4:3 picture, 2 with a 16:9 one. Fixed once the game runs.
    static native int split();
    private static native void send(int buttons, int x, int y);

    private static final int EDGE=0xff394657, DIM=0xffa4afbe, WHITE=0xffffffff, GOLD=0xfff0b429;
    private static final String[] ARROWS={"▲","▼","◀","▶"};
    // All that are shown together are one controller.
    static final int MAIN=0, SECOND=1, LINE=2, SMALL=3, MINI=4;
    private static final int[] buttons=new int[5];
    private static int stickX, stickY;

    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private PadKeys keys;
    private final BattlePanel.Board board;
    private final int part, gravity;
    Runnable more; // what the arrows and START do besides
    private int sentX, sentY;
    private float scale=1, left, top;

    // gravity: -1 in the lower left corner, 0 centered, 1 in the lower right corner
    TouchPad(Context ctx, BattlePanel.Board board, PadKeys keys, int part, int gravity) {
        super(ctx);
        this.board=board;
        this.keys=keys;
        this.gravity=gravity;
        this.part=part;
        p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);
    }

    // Other buttons in the same place
    void use(PadKeys next) {
        release();
        keys=next;
        fit(getWidth(),getHeight());
        invalidate();
    }

    private void fit(int w, int h) {
        scale=Math.min(w/(float)keys.width,h/(float)keys.height);
        float restX=w-keys.width*scale, restY=h-keys.height*scale;
        left=gravity<0 ? 0 : gravity>0 ? restX : restX/2;
        top=gravity==0 ? restY/2 : restY;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        fit(w,h);
        // Sliding a thumb in from the edge is not Android's back gesture.
        setSystemGestureExclusionRects(Collections.singletonList(new Rect(0,0,w,h)));
        release();
    }

    @Override protected void onDetachedFromWindow() {
        release();
        super.onDetachedFromWindow();
    }

    void release() {
        keys.clear();
        update();
    }

    private void update() {
        int now=keys.buttons(), x=keys.x(), y=keys.y();
        int before=buttons[part];
        if (now==before && x==sentX && y==sentY) return;
        if ((now&~before)!=0) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        buttons[part]=now;
        if (keys.stickR>0) {
            stickX=x;
            stickY=y;
        }
        sentX=x;
        sentY=y;
        int all=0;
        for (int b : buttons) all|=b;
        send(all&0xffff,stickX,stickY);
        invalidate();
        if (more!=null && (now&~before&(PadKeys.MORE|PadKeys.START))!=0) more.run();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int i=e.getActionIndex();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                keys.clear();
                // falls through
            case MotionEvent.ACTION_POINTER_DOWN:
                keys.down(e.getPointerId(i),(e.getX(i)-left)/scale,(e.getY(i)-top)/scale);
                break;
            case MotionEvent.ACTION_MOVE:
                for (i=0;i<e.getPointerCount();i++)
                    keys.move(e.getPointerId(i),(e.getX(i)-left)/scale,(e.getY(i)-top)/scale);
                break;
            case MotionEvent.ACTION_POINTER_UP: keys.up(e.getPointerId(i)); break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: keys.clear(); break;
        }
        update();
        return true;
    }

    private void text(Canvas c, String s, float x, float y, float size, int color) {
        p.setColor(color);
        p.setTextSize(size);
        c.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
    }

    private void outline(Canvas c, float x, float y, float r, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(color);
        c.drawCircle(x,y,r-1.5f,p);
        p.setStyle(Paint.Style.FILL);
    }

    private void circle(Canvas c, float x, float y, float r, int color, boolean on) {
        // pressed: halfway to white
        p.setColor(on ? 0xff000000|((color>>1&0x7f7f7f)+0x7f7f7f) : board.oled() ? Color.BLACK : color);
        c.drawCircle(x,y,r,p);
        if (board.oled()) outline(c,x,y,r,color);
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(board.oled() ? Color.BLACK : 0xff12161d);
        c.translate(left,top);
        c.scale(scale,scale);
        int on=keys.buttons();
        for (PadKeys.Bar b : keys.bars) {
            board.surface(c,b.x,b.y,b.x+b.w,b.y+b.h,b.button==PadKeys.START ? 0xff8f2f33 : b.button==PadKeys.A ? 0xff2b46a8 : b.button==PadKeys.B ? 0xff1f6e33 : 0xff2a323d,false,(on&b.button)!=0);
            text(c,b.label,b.x+b.w/2f,b.y+b.h/2f,Math.min(b.h*.38f,90),WHITE);
        }
        for (int i=0;i<4;i++) {
            int dx=i==2?-1:i==3?1:0, dy=i==0?-1:i==1?1:0;
            PadKeys.Cross k=keys.dpad;
            if (k!=null) {
                float x=k.x+dx*k.offset, y=k.y+dy*k.offset, r=k.size/2f;
                board.surface(c,x-r,y-r,x+r,y+r,0xff2a323d,false,(on&k.buttons[i])!=0);
                text(c,ARROWS[i],x,y,k.size*.42f,DIM);
            }
            k=keys.c;
            if (k!=null) {
                float x=k.x+dx*k.offset, y=k.y+dy*k.offset;
                circle(c,x,y,k.size/2f,0xffa67c10,(on&k.buttons[i])!=0);
                text(c,ARROWS[i],x,y,k.size*.34f,WHITE);
            }
        }
        if (keys.c!=null) text(c,"C",keys.c.x,keys.c.y,keys.c.size*.36f,GOLD);
        for (PadKeys.Round b : keys.rounds) {
            circle(c,b.x,b.y,b.r,b.button==PadKeys.A ? 0xff2b46a8 : 0xff1f6e33,(on&b.button)!=0);
            text(c,b.label,b.x,b.y,b.r*.68f,WHITE);
        }
        if (keys.stickR==0) return;
        float r=keys.stickR, knob=r*.46f, way=(r-knob)/PadKeys.REACH;
        p.setColor(board.oled() ? Color.BLACK : BattlePanel.Board.CARD);
        c.drawCircle(keys.stickX,keys.stickY,r,p);
        outline(c,keys.stickX,keys.stickY,r,EDGE);
        p.setColor(keys.stickHeld() ? WHITE : DIM);
        c.drawCircle(keys.stickX+keys.x()*way,keys.stickY-keys.y()*way,knob,p);
    }
}
