package com.will.tvremote.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.util.SparseArray;

/** Caches tintable vector drawables so RemoteView can draw icons without allocations. */
public final class IconBank {
    private final Context ctx;
    private final SparseArray<Drawable> cache = new SparseArray<>();

    public IconBank(Context context) {
        this.ctx = context.getApplicationContext();
    }

    public Drawable get(int resId) {
        Drawable d = cache.get(resId);
        if (d == null) {
            d = ctx.getDrawable(resId);
            if (d == null) return null;
            d = d.mutate();
            cache.put(resId, d);
        }
        return d;
    }

    public void draw(Canvas canvas, int resId, float cx, float cy, float size, int color) {
        Drawable d = get(resId);
        if (d == null) return;
        int half = Math.round(size / 2f);
        int left = Math.round(cx) - half;
        int top = Math.round(cy) - half;
        d.setBounds(left, top, left + half * 2, top + half * 2);
        d.setTint(color);
        d.draw(canvas);
    }
}
