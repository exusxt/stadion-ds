package com.teamhippodrome.stadion;

import java.text.Normalizer;
import java.util.Locale;
import java.util.TreeSet;

// Search and Gen I matchup math are independent of Android and of battle state.
final class DexIndex {
    static final int COUNT = 151, TYPES = 15;
    final String[] names = new String[COUNT+1], numbers = new String[COUNT+1];
    final int[] results = new int[COUNT];
    final int[][] chart = new int[TYPES][TYPES];
    int count;
    String keys;

    static String normalize(String s) {
        // Match accented Latin names and punctuation without stripping Japanese voicing.
        String upper = s.toUpperCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (char ch : upper.toCharArray()) {
            if (ch < 256) ch = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD).charAt(0);
            if (Character.isLetterOrDigit(ch) || "♀♂ー".indexOf(ch)>=0) out.append(ch);
        }
        return out.toString();
    }

    void init() {
        TreeSet<Character> extra = new TreeSet<>();
        keys = "1234567890ABCDEFGHIJKLMNOPQRSTUVWXYZ♀♂";
        for (int id=1; id<=COUNT; id++) {
            numbers[id] = String.format(Locale.ROOT,"%03d",id);
            names[id] = normalize(names[id]);
            for (char ch : names[id].toCharArray()) if (keys.indexOf(ch)<0) extra.add(ch);
        }
        if (extra.size()>20) keys = "1234567890";
        for (char ch : extra) keys += ch;
        if (extra.size()>20) keys += "ABCDEFGHIJKLMNOPQRSTUVWXYZ♀♂";
        search("");
    }

    void search(String input) { search(input,null,0); }

    void search(String input, boolean[] favorites, int exclude) {
        String q = normalize(input);
        count = 0;
        for (int id=1; id<=COUNT; id++) {
            if (id==exclude || (favorites!=null && !favorites[id])) continue;
            if (numbers[id].startsWith(q) || Integer.toString(id).startsWith(q) || names[id].contains(q))
                results[count++] = id;
        }
    }

    // Table entries are tenths. Return quarter units including dual weaknesses.
    int multiplier(int attack, int first, int second) {
        return chart[attack][first] * (first==second ? 10 : chart[attack][second]) / 25;
    }
}
