package com.will.tvremote.ui;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.will.tvremote.R;

/** Small programmatic UI kit matching the dark, rounded look of the remote. */
public final class Ui {
    public static final int PANEL = 0xFF1B1D22;
    public static final int PANEL2 = 0xFF25282E;
    public static final int STROKE = 0xFF31353C;
    public static final int TEXT = 0xFFF2F3F5;
    public static final int SUB = 0xFF9AA0A6;
    public static final int FAINT = 0xFF6B7078;
    public static final int ACCENT = 0xFF35D6E8;
    public static final int ACCENT_DEEP = 0xFF0FA8C4;
    public static final int ON_ACCENT = 0xFF04262C;
    public static final int DANGER = 0xFFFF6B6B;
    public static final int SUCCESS = 0xFF3DDC97;

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static int sp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics()));
    }

    public static Typeface tf(boolean medium) {
        return Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL);
    }

    // ------------------------------------------------------------------ drawables
    public static GradientDrawable round(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radius);
        return g;
    }

    public static GradientDrawable circle(int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(fill);
        return g;
    }

    public static GradientDrawable roundStroke(int fill, float radius, int strokeColor, float strokeW) {
        GradientDrawable g = round(fill, radius);
        g.setStroke(Math.max(1, Math.round(strokeW)), strokeColor);
        return g;
    }

    public static GradientDrawable gradient(int top, int bottom, float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(radius);
        return g;
    }

    public static GradientDrawable topRounded(int fill, float rad) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadii(new float[]{rad, rad, rad, rad, 0, 0, 0, 0});
        return g;
    }

    public static Drawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), content, null);
    }

    // ------------------------------------------------------------------ text widgets
    public static TextView text(Context c, CharSequence s, float sizeSp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(tf(medium));
        t.setLineSpacing(sp(c, 3), 1f);
        return t;
    }

    public static EditText edit(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(TEXT);
        e.setHintTextColor(FAINT);
        e.setTextSize(15f);
        e.setTypeface(tf(false));
        e.setBackground(roundStroke(0xFF111316, dp(c, 14), STROKE, dp(c, 1)));
        e.setPadding(dp(c, 16), dp(c, 13), dp(c, 16), dp(c, 13));
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        return e;
    }

    public static EditText numberEdit(Context c, String hint) {
        EditText e = edit(c, hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    public static TextView pillButton(Context c, String label, boolean primary) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(15f);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(tf(true));
        b.setTextColor(primary ? ON_ACCENT : TEXT);
        b.setPadding(dp(c, 18), dp(c, 13), dp(c, 18), dp(c, 13));
        Drawable bg = primary ? gradient(0xFF74E8F3, 0xFF23C2D8, dp(c, 26))
                : roundStroke(PANEL2, dp(c, 26), STROKE, dp(c, 1));
        b.setBackground(ripple(bg));
        b.setClickable(true);
        b.setFocusable(true);
        b.setMinHeight(dp(c, 48));
        return b;
    }

    public static TextView gridButton(Context c, String label, int textColor, float sizeSp) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextSize(sizeSp);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(tf(true));
        b.setTextColor(textColor);
        b.setBackground(ripple(round(PANEL2, dp(c, 14))));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public static View vspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dp)));
        return v;
    }

    public static View hspace(Context c, float dp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, dp), 1));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0xFF252930);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.6f)));
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    /** Rounded tappable list row with an icon. */
    public static LinearLayout listRow(Context c, int iconRes, String title, String subtitle, boolean danger) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = dp(c, 13);
        row.setPadding(p, p, p, p);
        row.setBackground(ripple(round(PANEL2, dp(c, 16))));
        row.setClickable(true);
        row.setFocusable(true);

        ImageView iv = new ImageView(c);
        int sz = dp(c, 22);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(sz, sz);
        iv.setLayoutParams(ilp);
        iv.setImageResource(iconRes);
        iv.setColorFilter(danger ? DANGER : 0xFFD5D9DE);
        row.addView(iv);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = dp(c, 14);
        col.setLayoutParams(clp);
        col.addView(text(c, title, 15f, danger ? 0xFFFF8A8A : TEXT, true));
        if (subtitle != null && subtitle.length() > 0) {
            TextView st = text(c, subtitle, 12.5f, SUB, false);
            st.setPadding(0, dp(c, 2), 0, 0);
            col.addView(st);
        }
        row.addView(col);
        return row;
    }

    public static ScrollView scrollWrap(Context c, View content, float maxHeightDp) {
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        float maxPx = dp(c, maxHeightDp);
        int screenH = c.getResources().getDisplayMetrics().heightPixels;
        if (maxPx > screenH * 0.48f) maxPx = screenH * 0.48f;
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) maxPx));
        return sv;
    }

    public static Dialog sheet(Context c, String title, String subtitle, View body) {
        final Dialog d = new Dialog(c, R.style.DialogTheme);
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(topRounded(PANEL, dp(c, 26)));
        root.setPadding(0, dp(c, 6), 0, dp(c, 14));

        // grabber
        View grab = new View(c);
        grab.setBackground(round(0x33FFFFFF, dp(c, 2)));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(c, 38), dp(c, 4));
        glp.topMargin = dp(c, 8);
        glp.bottomMargin = dp(c, 4);
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(grab, glp);

        LinearLayout header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(c, 20), dp(c, 8), dp(c, 10), dp(c, 10));

        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titles.addView(text(c, title, 18f, TEXT, true));
        if (subtitle != null && subtitle.length() > 0) {
            TextView st = text(c, subtitle, 12.5f, SUB, false);
            st.setPadding(0, dp(c, 4), dp(c, 8), 0);
            titles.addView(st);
        }
        header.addView(titles);

        ImageView close = new ImageView(c);
        int cs = dp(c, 40);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cs, cs);
        close.setLayoutParams(clp);
        int ip = dp(c, 10);
        close.setPadding(ip, ip, ip, ip);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(SUB);
        close.setBackground(ripple(circle(0x14FFFFFF)));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        header.addView(close);
        root.addView(header);

        LinearLayout bodyWrap = new LinearLayout(c);
        bodyWrap.setOrientation(LinearLayout.VERTICAL);
        bodyWrap.setPadding(dp(c, 20), 0, dp(c, 20), dp(c, 6));
        bodyWrap.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(bodyWrap);

        d.setContentView(root);
        d.setCanceledOnTouchOutside(true);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.62f;
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setAttributes(lp);
        }
        return d;
    }
}
