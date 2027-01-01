package com.teamhippodrome.stadion;

// One screen for the game, the panel and the controller. The panel is on the right with the right thumb's buttons
// below. The left thumb gets the stick either beside the game or below it, whichever leaves the larger picture:
// for 4:3 beside on a long phone and below on other screens, for 16:9 below nearly everywhere. Without Android classes, for the test.
final class SplitPlan {
    // left, top, right, bottom in pixels
    final int[] game, panel, left, right;
    final boolean beside;

    // ratioX, ratioY: the shape of the game's picture, which is never changed
    // edgeLeft, edgeRight, edge: what a camera cutout and round corners take at the sides, and at the top and bottom
    SplitPlan(int w, int h, int ratioX, int ratioY, int edgeLeft, int edgeRight, int edge) {
        int inner=h-2*edge;
        int column=Math.min(Math.round(inner*800f/(600+PadKeys.RIGHT_HEIGHT)),Math.round(w*.45f));
        int end=w-edgeRight, split=end-column, room=split-edgeLeft, thumb=Math.round(h*.36f);
        int besideWidth=Math.min(room-thumb,h*ratioX/ratioY), belowWidth=Math.min(room,(h-thumb)*ratioX/ratioY);
        beside=besideWidth>belowWidth;
        int gw=beside ? besideWidth : belowWidth, gh=gw*ratioY/ratioX, x, y;
        if (beside) {
            left=new int[]{edgeLeft,edge,edgeLeft+thumb,h-edge};
            x=edgeLeft+thumb+(room-thumb-gw)/2;
            y=(h-gh)/2;
        } else {
            int below=Math.min(h-gh,Math.round(room*.36f)+edge); // what the stick really needs
            left=new int[]{edgeLeft,h-below,split,h-edge};
            x=edgeLeft+(room-gw)/2;
            y=(h-below-gh)/2;
        }
        game=new int[]{x,y,x+gw,y+gh};
        int height=Math.min(inner,column*3/4);
        panel=new int[]{split,edge,end,edge+height};
        right=new int[]{split,edge+height,end,h-edge};
    }

    // for a screen that does not begin at the corner
    SplitPlan shift(int dx, int dy) {
        for (int[] r : new int[][]{game,panel,left,right})
            for (int i=0;i<4;i++) r[i]+=i%2==0 ? dx : dy;
        return this;
    }
}
