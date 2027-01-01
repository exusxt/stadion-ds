package com.teamhippodrome.stadion;

import android.content.Context;
import android.view.*;

// The panel and its controller. On a screen of its own, the controller covers the panel down to the tabs while its tab
// is open. The battle and the team selection have a line with A, B and START there, and a small controller over them. With one screen (SplitPlan), this lies over the whole activity: the panel and the two halves of the
// controller around the game's picture, which gets its touches through the free space. All are views, so Android hands
// each finger to the one it came down on, and the stick keeps working while another finger taps the panel.
final class PanelLayout extends ViewGroup {
    private final boolean side;
    private BattlePanel.Board board;
    private TouchPad pad, right, line, small, mini;
    private int game;     // the mini-game whose buttons are shown, 0: none
    private boolean menu; // of a mini-game
    private SplitPlan plan;
    private int planWidth, planHeight, cutLeft, cutRight, edge;
    private final int[] bars=new int[4]; // left, top, right, bottom: system bars that do not go away
    private final Runnable keepClear=this::keepClear;
    private boolean overTabs=true; // before the game has started there are no tabs

    // side: one screen, beside the game
    PanelLayout(Context ctx, boolean side) {
        super(ctx);
        this.side=side;
        setWillNotDraw(!side);
    }

    void fill(StadionActivity activity) {
        if (board!=null) return;
        board=new BattlePanel.Board(getContext(),activity,this);
        board.tabPad=!side && TouchPad.enabled();
        addView(board);
        if (board.tabPad) addView(pad=new TouchPad(getContext(),board,PadKeys.full(),TouchPad.MAIN,0));
        if (board.tabPad) {
            addView(line=new TouchPad(getContext(),board,PadKeys.line(),TouchPad.LINE,0));
            addView(small=new TouchPad(getContext(),board,PadKeys.small(),TouchPad.SMALL,0));
            addView(mini=new TouchPad(getContext(),board,PadKeys.mini(MiniText.SUSHI,PadKeys.MINI_BOTH),TouchPad.MINI,0));
            line.setVisibility(GONE);
            small.setVisibility(GONE);
            mini.setVisibility(GONE);
            line.more=()->{ if (!board.startsGame()) show(small,true); };
            small.more=()->show(small,false);
        }
        if (side) addView(right=new TouchPad(getContext(),board,PadKeys.right(),TouchPad.SECOND,1)); // the left half follows the plan
    }

    void empty() {
        removeAllViews();
        board=null;
        pad=right=line=small=mini=null;
        game=0;
        menu=false;
        plan=null;
    }

    private void show(TouchPad part, boolean on) {
        if (on==(part.getVisibility()==VISIBLE)) return;
        board.invalidate(); // it may draw less high
        if (!on) part.release();
        part.setVisibility(on ? VISIBLE : GONE);
    }

    // While a mini-game runs, only its own buttons are there. Its menus are for the arrows and A.
    void showGame(int next, boolean inMenu) {
        if (pad==null) return;
        if (next!=game) {
            game=next;
            if (side) {
                right.use(game==0 ? PadKeys.right() : PadKeys.mini(game,PadKeys.MINI_RIGHT));
                pad.use(left());
            } else if (game!=0) mini.use(PadKeys.mini(game,PadKeys.MINI_BOTH));
        }
        if (!side && inMenu!=menu) show(small,inMenu);
        menu=inMenu;
    }

    private PadKeys left() {
        if (game!=0) return PadKeys.mini(game,plan.beside ? PadKeys.MINI_BESIDE : PadKeys.MINI_BELOW);
        return plan.beside ? PadKeys.leftBeside() : PadKeys.leftBelow();
    }

    // What the buttons over the panel leave of its height above the tabs
    int room() {
        return Pokedex.HEIGHT-(line==null ? 0 : mini.getVisibility()==VISIBLE ? PadKeys.MINI :
                small.getVisibility()==VISIBLE ? PadKeys.SMALL : PadKeys.LINE);
    }

    // on: the controller's tab is open. home: the first tab is. tabs: there are any yet.
    void showPad(boolean on, boolean home, boolean tabs) {
        if (pad==null || side) return;
        show(pad,on);
        show(line,home && game==0);
        show(mini,home && game!=0);
        if (!home || game!=0) show(small,false);
        if (overTabs==tabs) {
            overTabs=!tabs;
            requestLayout();
        }
    }

    void redraw() {
        for (int i=0;i<getChildCount();i++) getChildAt(i).invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (side) requestApplyInsets();
    }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (side) {
            DisplayCutout cutout=insets.getDisplayCutout();
            int radius=0;
            if (android.os.Build.VERSION.SDK_INT>=31) {
                for (int i=RoundedCorner.POSITION_TOP_LEFT;i<=RoundedCorner.POSITION_BOTTOM_LEFT;i++) {
                    RoundedCorner corner=insets.getRoundedCorner(i);
                    if (corner!=null) radius=Math.max(radius,corner.getRadius());
                }
            }
            // A rectangle three tenths of the radius inside fits into the round corner.
            cutLeft=Math.max(radius*3/10,cutout==null ? 0 : cutout.getSafeInsetLeft());
            cutRight=Math.max(radius*3/10,cutout==null ? 0 : cutout.getSafeInsetRight());
            edge=radius/5;
            plan=null;
            requestLayout();
            // A bar that comes back for a moment only lies over the buttons. SDL hides it again after two seconds.
            removeCallbacks(keepClear);
            postDelayed(keepClear,barsShown(insets) ? 3000 : 0);
        }
        return super.onApplyWindowInsets(insets);
    }

    private static boolean barsShown(WindowInsets insets) {
        return android.os.Build.VERSION.SDK_INT>=30 && (insets.isVisible(WindowInsets.Type.navigationBars()) ||
                insets.isVisible(WindowInsets.Type.statusBars()));
    }

    // A bar that stays gets its own place, so that no button is under it.
    private void keepClear() {
        WindowInsets insets=getRootWindowInsets();
        if (insets==null || android.os.Build.VERSION.SDK_INT<30) return;
        android.graphics.Insets b=insets.getInsets(WindowInsets.Type.navigationBars()|WindowInsets.Type.statusBars());
        int[] now={b.left,b.top,b.right,b.bottom};
        if (java.util.Arrays.equals(now,bars)) return;
        System.arraycopy(now,0,bars,0,4);
        plan=null;
        requestLayout();
    }

    private void plan(int w, int h) {
        if (board==null || w<=0 || h<=0 || (plan!=null && planWidth==w && planHeight==h)) return;
        boolean wide=TouchPad.split()==2;
        plan=new SplitPlan(w-bars[0]-bars[2],h-bars[1]-bars[3],wide ? 16 : 4,wide ? 9 : 3,
                Math.max(0,cutLeft-bars[0]),Math.max(0,cutRight-bars[2]),edge).shift(bars[0],bars[1]);
        planWidth=w;
        planHeight=h;
        invalidate();
        final SplitPlan now=plan;
        post(()->{ // not while the screen is being laid out
            if (plan!=now || board==null) return;
            if (pad!=null) removeView(pad);
            addView(pad=new TouchPad(getContext(),board,left(),TouchPad.MAIN,-1));
            board.activity.placeGame(now.game);
        });
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w=MeasureSpec.getSize(widthSpec), h=MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w,h);
        if (side) plan(w,h);
        for (int i=0;i<getChildCount();i++) {
            View child=getChildAt(i);
            int[] r=place(child,w,h);
            child.measure(MeasureSpec.makeMeasureSpec(Math.max(0,r[2]-r[0]),MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(Math.max(0,r[3]-r[1]),MeasureSpec.EXACTLY));
        }
    }

    // The game leaves scraps in its first and last line, which a television never showed: one of its 240 lines is covered
    // above and below the picture.
    @Override protected void onDraw(android.graphics.Canvas c) {
        if (plan==null) return;
        int[] g=plan.game;
        int line=(g[3]-g[1]+239)/240;
        edgePaint.setColor(android.graphics.Color.BLACK);
        c.drawRect(g[0],g[1],g[2],g[1]+line,edgePaint);
        c.drawRect(g[0],g[3]-line,g[2],g[3],edgePaint);
    }
    private final android.graphics.Paint edgePaint=new android.graphics.Paint();

    private int[] place(View child, int w, int h) {
        if (side) return plan==null ? new int[4] : child==board ? plan.panel : child==right ? plan.right : plan.left;
        int tabs=h*Pokedex.HEIGHT/600;
        if (child==line || child==small || child==mini)
            return new int[]{0,tabs-h*(child==line ? PadKeys.LINE : child==small ? PadKeys.SMALL : PadKeys.MINI)/600,w,tabs};
        return new int[]{0,0,w,child==board || overTabs ? h : tabs};
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i=0;i<getChildCount();i++) {
            int[] at=place(getChildAt(i),r-l,b-t);
            getChildAt(i).layout(at[0],at[1],at[2],at[3]);
        }
    }
}
