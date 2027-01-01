package com.will.tvremote.ui;

/** Colour palette of the remote skin. */
public final class Theme {
    public final String label;
    public final int cardTop, cardBottom;
    public final int btnTop, btnMid, btnBottom;
    public final int ringTop, ringBottom;
    public final int rimLight, rimDark, specular;
    public final int icon, title, gloss;
    public final boolean light;

    private Theme(String label, int cardTop, int cardBottom, int btnTop, int btnMid, int btnBottom,
                  int ringTop, int ringBottom, int rimLight, int rimDark, int specular,
                  int icon, int title, int gloss, boolean light) {
        this.label = label;
        this.cardTop = cardTop;
        this.cardBottom = cardBottom;
        this.btnTop = btnTop;
        this.btnMid = btnMid;
        this.btnBottom = btnBottom;
        this.ringTop = ringTop;
        this.ringBottom = ringBottom;
        this.rimLight = rimLight;
        this.rimDark = rimDark;
        this.specular = specular;
        this.icon = icon;
        this.title = title;
        this.gloss = gloss;
        this.light = light;
    }

    public static final Theme[] ALL = new Theme[]{
            new Theme("深空灰",
                    0xFF55575D, 0xFF2A2B2F,
                    0xFF4D4F56, 0xFF3B3D43, 0xFF2B2C31,
                    0xFF474950, 0xFF2F3136,
                    0x30FFFFFF, 0x59000000, 0x26FFFFFF,
                    0xFFF4F5F7, 0xFFFFFFFF, 0x12FFFFFF, false),
            new Theme("曜石黑",
                    0xFF202226, 0xFF0B0C0E,
                    0xFF303237, 0xFF232529, 0xFF17181B,
                    0xFF292B30, 0xFF151619,
                    0x26FFFFFF, 0x66000000, 0x1FFFFFFF,
                    0xFFF3F4F6, 0xFFFFFFFF, 0x12FFFFFF, false),
            new Theme("银色",
                    0xFFF4F5F7, 0xFFB5B9C0,
                    0xFFFFFFFF, 0xFFE7E9ED, 0xFFC2C6CD,
                    0xFFE7E9ED, 0xFFC5C9D0,
                    0xE6FFFFFF, 0x33000000, 0xB3FFFFFF,
                    0xFF2D3036, 0xFF1E2126, 0x40FFFFFF, true),
            new Theme("金色",
                    0xFFF5E0BC, 0xFFC29A61,
                    0xFFFFF3DB, 0xFFEDD2A2, 0xFFCAA36B,
                    0xFFEBD1A3, 0xFFC8A16A,
                    0xCCFFFFFF, 0x385A3A10, 0x80FFFFFF,
                    0xFF43301A, 0xFF2E1F0E, 0x38FFFFFF, true),
            new Theme("玫瑰金",
                    0xFFF8D5CB, 0xFFBF8679,
                    0xFFFFE8E1, 0xFFF2C8BD, 0xFFCE9B8E,
                    0xFFEEC5BA, 0xFFCB988B,
                    0xCCFFFFFF, 0x3A5A2A22, 0x80FFFFFF,
                    0xFF4A2E28, 0xFF38201B, 0x38FFFFFF, true)
    };

    public static Theme get(int index) {
        if (index < 0 || index >= ALL.length) return ALL[0];
        return ALL[index];
    }
}
