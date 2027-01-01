package com.teamhippodrome.stadion;

// Keep the option bits aligned with src/port/ds/panel.h.
final class PanelPlus {
    static final int DETAILS=1, MATCHUP=2, FOE=4, ANIMATE=8, STAGES=16, TEAM=32, PICK=64, SUGGEST=128, CREATE=256, ADVICE=512;

    static String matchup(int quarters) {
        switch (quarters) {
            case 0: return "0×";
            case 1: return "¼×";
            case 2: return "½×";
            case 4: return "1×";
            case 8: return "2×";
            case 16: return "4×";
            default: return "";
        }
    }

    // Only interpolate between two already published HUD values.
    static final class Bar {
        private String id;
        private float start, target;
        private long since;

        private float value(long now) {
            float t = Math.min(1f, (now-since)/220f);
            return start + (target-start)*t;
        }

        float update(String key, float fraction, long now) {
            if (!key.equals(id)) {
                id = key;
                start = target = fraction;
            } else if (target != fraction) {
                start = value(now);
                target = fraction;
                since = now;
            }
            return value(now);
        }
    }
}
