package com.teamhippodrome.stadion;

// What the panel knows by itself about the mini-games. Without Android classes, for the test.
final class MiniText {
    // as DS_MINI_* in panel.h
    static final int MAGIKARP=1, CLEFAIRY=2, RATTATA=3, DROWZEE=5, DYNAMO=6, SUSHI=9, EKANS=13, METAPOD=15, SANDSHREW=16;
    static final int[] GAMES={MAGIKARP,CLEFAIRY,RATTATA,DROWZEE,DYNAMO,SUSHI,EKANS,METAPOD,SANDSHREW};
    private MiniText() {}

    static int species(int game) {
        switch (game) {
            case MAGIKARP: return 129;
            case CLEFAIRY: return 35;
            case RATTATA: return 19;
            case DROWZEE: return 96;
            case DYNAMO: return 25;
            case SUSHI: return 108;
            case EKANS: return 23;
            case METAPOD: return 11;
            default: return 27;
        }
    }
    // '#' points, '¥' money, '%' how far or how much is left
    static char unit(int game) { return game==SUSHI ? '¥' : game==MAGIKARP || game==EKANS ? '#' : '%'; }
    // As mini_records.h counts it
    static String record(int game, int value) {
        if (game==RATTATA || game==DYNAMO || game==SANDSHREW) return String.format("%.2f s",value/100.0);
        if (game==CLEFAIRY) return Integer.toString(value);
        return unit(game)=='%' ? value+" %" : unit(game)=='¥' ? "¥"+value : Integer.toString(value);
    }
    // The percent are what a player has left, not how far one has come.
    static boolean life(int game) { return game==CLEFAIRY || game==DROWZEE || game==METAPOD; }
    // The buttons whose meaning the game's texts name, in their order (mini_games.c). Empty: the stick.
    static String[] keys(int game) {
        switch (game) {
            case CLEFAIRY: return new String[]{"▲ ▼ ◀ ▶"};
            case RATTATA: return new String[]{"A","▲"};
            case DYNAMO: return new String[]{"A / B"};
            case SUSHI: return new String[]{"","A"};
            case EKANS: return new String[]{"◀ ▶",""};
            case SANDSHREW: return new String[]{"L / R"};
            default: return new String[]{"A"};
        }
    }
    // The game breaks its lines for its own screen: the breaks have come as spaces, which Japanese does without.
    static String join(String s) {
        StringBuilder out=new StringBuilder();
        for (int i=0;i<s.length();i++) {
            char ch=s.charAt(i);
            if (ch==' ' && out.length()>0 && (out.charAt(out.length()-1)==' ' || japanese(out.charAt(out.length()-1)))) continue;
            out.append(ch=='\n' ? ' ' : ch);
        }
        return out.toString().trim();
    }
    private static boolean japanese(char ch) { return ch>=0x3000 && ch<0xa000 || ch>=0xff00 && ch<0xfff0; }
}
