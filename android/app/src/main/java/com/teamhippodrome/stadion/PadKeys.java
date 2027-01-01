package com.teamhippodrome.stadion;

import java.util.Arrays;

// An N64 controller, or one half of it, on the touch screen: where its buttons are and what the fingers on them press.
// Drawn by TouchPad. Every layout has its own units. Without Android classes, for the test.
final class PadKeys {
    // as CONT_* in the game's headers
    static final int A=0x8000, B=0x4000, Z=0x2000, START=0x1000, UP=0x800, DOWN=0x400, LEFT=0x200, RIGHT=0x100,
            L=0x20, R=0x10, C_UP=8, C_DOWN=4, C_LEFT=2, C_RIGHT=1;
    static final int MORE=0x10000; // not the game's: opens and closes the small controller
    static final int REACH=80; // of an N64 stick

    static final class Bar {
        final int x, y, w, h, button;
        final String label;
        Bar(int x, int y, int w, int h, int button, String label) {
            this.x=x; this.y=y; this.w=w; this.h=h; this.button=button; this.label=label;
        }
    }
    static final class Round {
        final int x, y, r, button;
        final String label;
        Round(int x, int y, int r, int button, String label) {
            this.x=x; this.y=y; this.r=r; this.button=button; this.label=label;
        }
    }
    // Four buttons around a centre: up, down, left, right. Between two of them presses both.
    static final class Cross {
        final int x, y, offset, size;
        final int[] buttons;
        Cross(int x, int y, int offset, int size, int... buttons) {
            this.x=x; this.y=y; this.offset=offset; this.size=size; this.buttons=buttons;
        }
        int at(float px, float py) {
            float dx=px-x, dy=py-y, d=(float)Math.sqrt(dx*dx+dy*dy);
            if (d<offset*.3f || d>offset+size*.65f) return 0;
            int pressed=0;
            if (dy<-.4f*d) pressed|=buttons[0];
            if (dy>.4f*d) pressed|=buttons[1];
            if (dx<-.4f*d) pressed|=buttons[2];
            if (dx>.4f*d) pressed|=buttons[3];
            return pressed;
        }
    }

    final int width, height;
    final Bar[] bars;
    final Round[] rounds;
    final Cross dpad, c;            // null: not on this half
    final int stickX, stickY, stickR; // radius 0: no stick

    private PadKeys(int width, int height, Bar[] bars, Round[] rounds, Cross dpad, Cross c, int x, int y, int r) {
        this.width=width; this.height=height; this.bars=bars; this.rounds=rounds; this.dpad=dpad; this.c=c;
        stickX=x; stickY=y; stickR=r;
    }

    // All of it, as a tab on the second screen
    static PadKeys full() {
        return new PadKeys(800,600,new Bar[]{new Bar(14,14,136,72,L,"L"),new Bar(162,14,136,72,Z,"Z"),
                new Bar(320,14,160,72,START,"START"),new Bar(650,14,136,72,R,"R")},
                new Round[]{new Round(700,492,74,A,"A"),new Round(545,440,60,B,"B")},
                new Cross(160,215,70,64,UP,DOWN,LEFT,RIGHT),new Cross(660,245,74,88,C_UP,C_DOWN,C_LEFT,C_RIGHT),
                170,455,132);
    }
    // A line of buttons below the battle and the team selection on the second screen, and the small controller that
    // START (the game's pause menu) and the arrows open over them
    static final int LINE=62, SMALL=300;
    static PadKeys line() {
        return new PadKeys(800,LINE,new Bar[]{new Bar(14,4,180,54,B,"B   ↶"),new Bar(206,4,230,54,A,"A   ✓"),
                new Bar(448,4,180,54,START,"START"),new Bar(640,4,146,54,MORE,"◀▲▼▶")},new Round[0],null,null,0,0,0);
    }
    static PadKeys small() {
        return new PadKeys(800,SMALL,new Bar[]{new Bar(310,196,180,80,START,"START"),new Bar(310,28,180,80,MORE,"×")},
                new Round[]{new Round(704,128,78,A,"A"),new Round(566,210,64,B,"B")},
                new Cross(155,150,86,84,UP,DOWN,LEFT,RIGHT),null,0,0,0);
    }
    // For the left thumb, beside the game (long screens) or below it
    static PadKeys leftBeside() {
        return new PadKeys(360,1000,new Bar[]{new Bar(10,14,162,84,L,"L"),new Bar(188,14,162,84,Z,"Z")},
                new Round[0],new Cross(180,370,90,84,UP,DOWN,LEFT,RIGHT),null,180,770,160);
    }
    static PadKeys leftBelow() {
        return new PadKeys(1000,360,new Bar[]{new Bar(740,50,236,100,Z,"Z"),new Bar(740,190,236,100,L,"L")},
                new Round[0],new Cross(540,180,90,84,UP,DOWN,LEFT,RIGHT),null,180,180,160);
    }
    // For the right thumb, below the panel
    static final int RIGHT_HEIGHT=440;
    static PadKeys right() {
        return new PadKeys(800,RIGHT_HEIGHT,new Bar[]{new Bar(430,14,166,76,START,"START"),new Bar(620,14,166,76,R,"R")},
                new Round[]{new Round(694,330,84,A,"A"),new Round(520,358,66,B,"B")},
                null,new Cross(250,230,86,100,C_UP,C_DOWN,C_LEFT,C_RIGHT),0,0,0);
    }

    // Only what a mini-game needs (MiniText), and START. MINI_BOTH is for the second screen, the others take the place of
    // leftBeside, leftBelow and right.
    static final int MINI=290, MINI_BOTH=0, MINI_BESIDE=1, MINI_BELOW=2, MINI_RIGHT=3;
    static PadKeys mini(int game, int half) {
        int left=0, right=A; // a button for each thumb
        String label="";
        boolean stick=game==MiniText.SUSHI || game==MiniText.EKANS, arrows=game==MiniText.CLEFAIRY, both=half==MINI_BOTH;
        switch (game) {
            case MiniText.CLEFAIRY: right=0; break;
            case MiniText.RATTATA: left=UP; label="▲"; break;
            case MiniText.DYNAMO: left=B; label="B"; break;
            case MiniText.SANDSHREW: left=L; label="L"; right=R; break;
            case MiniText.EKANS: right=LEFT|RIGHT; break;
        }
        java.util.ArrayList<Bar> bars=new java.util.ArrayList<>();
        if (half==MINI_BESIDE || half==MINI_BELOW) {
            boolean beside=half==MINI_BESIDE;
            if (left!=0) bars.add(beside ? new Bar(10,570,340,400,left,label) : new Bar(14,60,420,286,left,label));
            Cross dpad=!arrows ? null : beside ? new Cross(180,740,110,110,UP,DOWN,LEFT,RIGHT) : new Cross(190,180,110,110,UP,DOWN,LEFT,RIGHT);
            return new PadKeys(beside ? 360 : 1000,beside ? 1000 : 360,bars.toArray(new Bar[0]),new Round[0],dpad,null,
                    180,beside ? 770 : 180,stick ? 160 : 0);
        }
        int top=both ? 84 : 110, h=both ? 196 : 316, x=both ? stick||left!=0 ? 406 : 14 : 300, w=786-x;
        bars.add(both ? new Bar(620,8,166,62,START,"START") : new Bar(620,14,166,76,START,"START"));
        if (right==(LEFT|RIGHT)) {
            bars.add(new Bar(x,top,w/2-6,h,LEFT,"◀"));
            bars.add(new Bar(x+w/2+6,top,w/2-6,h,RIGHT,"▶"));
        } else if (right!=0) bars.add(new Bar(x,top,w,h,right,right==R ? "R" : "A"));
        if (both && left!=0) bars.add(new Bar(14,top,380,h,left,label));
        return new PadKeys(800,both ? MINI : RIGHT_HEIGHT,bars.toArray(new Bar[0]),new Round[0],
                both && arrows ? new Cross(400,145,92,90,UP,DOWN,LEFT,RIGHT) : null,null,170,145,both && stick ? 130 : 0);
    }

    private static final int FINGERS=10, NONE=-1;
    private final int[] held=new int[FINGERS];
    private int stick=NONE, tiltX, tiltY;

    private static boolean near(float dx, float dy, float r) { return dx*dx+dy*dy<=r*r; }

    int at(float x, float y) {
        for (Round b : rounds) if (near(x-b.x,y-b.y,b.r+8)) return b.button;
        for (Bar b : bars) if (x>=b.x-8 && x<=b.x+b.w+8 && y>=b.y-14 && y<=b.y+b.h+8) return b.button;
        int pressed=c==null ? 0 : c.at(x,y);
        return pressed!=0 || dpad==null ? pressed : dpad.at(x,y);
    }

    // A finger that comes down on the stick moves it until it lifts. Any other can slide from button to button.
    void down(int finger, float x, float y) {
        if (finger<0 || finger>=FINGERS) return;
        if (stick==NONE && stickR>0 && near(x-stickX,y-stickY,stickR+10)) stick=finger;
        move(finger,x,y);
    }

    void move(int finger, float x, float y) {
        if (finger<0 || finger>=FINGERS) return;
        if (finger!=stick) { held[finger]=at(x,y); return; }
        // Full tilt at three quarters of the way, so the thumb need not go to the edge
        float dx=x-stickX, dy=y-stickY, d=(float)Math.sqrt(dx*dx+dy*dy), scale=REACH/Math.max(d,stickR*.75f);
        tiltX=Math.round(dx*scale);
        tiltY=-Math.round(dy*scale);
    }

    void up(int finger) {
        if (finger<0 || finger>=FINGERS) return;
        held[finger]=0;
        if (finger==stick) { stick=NONE; tiltX=tiltY=0; }
    }

    void clear() {
        Arrays.fill(held,0);
        stick=NONE;
        tiltX=tiltY=0;
    }

    int buttons() {
        int all=0;
        for (int b : held) all|=b;
        return all;
    }
    boolean stickHeld() { return stick!=NONE; }
    int x() { return tiltX; } // the game's: right and up are positive
    int y() { return tiltY; }
}
