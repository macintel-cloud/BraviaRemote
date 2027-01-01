package com.will.tvremote.core;

import java.util.Locale;

/** Visual identity (tile colour + glyph) guessed from an app title, used when no icon bitmap is available. */
public final class AppBrands {
    public static final class Brand {
        public final int bg;
        public final int fg;
        public final String glyph;

        Brand(int bg, int fg, String glyph) {
            this.bg = bg;
            this.fg = fg;
            this.glyph = glyph;
        }
    }

    private AppBrands() {
    }

    public static Brand forApp(String title, String uri) {
        String t = ((title == null ? "" : title) + " " + (uri == null ? "" : uri)).toLowerCase(Locale.ROOT);
        if (t.contains("youtube")) return new Brand(0xFFFFFFFF, 0xFFFF0033, "\u25B6");
        if (t.contains("netflix")) return new Brand(0xFF151515, 0xFFE50914, "N");
        if (t.contains("disney")) return new Brand(0xFF0E1B3A, 0xFFEAF4FF, "D+");
        if (t.contains("prime") || t.contains("amazon")) return new Brand(0xFF00A8E1, 0xFFFFFFFF, "pv");
        if (t.contains("bilibili") || t.contains("b站") || t.contains("哔哩")) return new Brand(0xFFFB7299, 0xFFFFFFFF, "b");
        if (t.contains("iqiyi") || t.contains("爱奇艺") || t.contains("奇异果")) return new Brand(0xFF00BE06, 0xFFFFFFFF, "iQ");
        if (t.contains("tencent") || t.contains("腾讯") || t.contains("极光") || t.contains("newtv")) return new Brand(0xFF1E88E5, 0xFFFFFFFF, "T");
        if (t.contains("youku") || t.contains("优酷")) return new Brand(0xFF1B9AF7, 0xFFFFFFFF, "YK");
        if (t.contains("mango") || t.contains("芒果")) return new Brand(0xFFFF7A00, 0xFFFFFFFF, "M");
        if (t.contains("hbo")) return new Brand(0xFF3B1E8C, 0xFFFFFFFF, "HBO");
        if (t.contains("apple")) return new Brand(0xFF1C1C1E, 0xFFFFFFFF, "tv");
        if (t.contains("spotify")) return new Brand(0xFF1DB954, 0xFF0B1F12, "\u266A");
        if (t.contains("kodi")) return new Brand(0xFF17B2E7, 0xFFFFFFFF, "K");
        if (t.contains("设置") || t.contains("settings")) return new Brand(0xFF4A4F57, 0xFFFFFFFF, "\u2699");
        if (t.contains("华数") || t.contains("wasu")) return new Brand(0xFFE53935, 0xFFFFFFFF, "华");
        if (t.contains("芒果")) return new Brand(0xFFFF7A00, 0xFFFFFFFF, "M");

        int h = title == null ? 0 : Math.abs(title.hashCode());
        float hue = (h % 360);
        int bg = hsv(hue, 0.52f, 0.78f);
        String g = "?";
        String src = title == null ? "" : title.trim();
        if (src.length() > 0) {
            String first = src.substring(0, 1).toUpperCase(Locale.ROOT);
            g = first;
        }
        return new Brand(bg, 0xFFFFFFFF, g);
    }

    public static int hsv(float h, float s, float v) {
        float c = v * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = v - c;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        int ri = Math.round((r + m) * 255f);
        int gi = Math.round((g + m) * 255f);
        int bi = Math.round((b + m) * 255f);
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }
}
