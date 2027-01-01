package com.will.tvremote.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.will.tvremote.R;
import com.will.tvremote.core.AppBrands;

import java.util.ArrayList;
import java.util.List;

/**
 * The whole remote screen (device tabs + remote card) rendered on a single canvas so the
 * look stays pixel-consistent on every screen size. All sizes are expressed in design
 * units on a 360-wide board and scaled by {@code s}.
 */
public class RemoteView extends View {

    // connection state
    public static final int CONN_OFFLINE = 0, CONN_CONNECTING = 1, CONN_ONLINE = 2;
    // power state
    public static final int POWER_UNKNOWN = 0, POWER_ACTIVE = 1, POWER_STANDBY = 2;

    // actions emitted to the listener
    public static final int A_POWER = 1, A_MODE = 2;
    public static final int A_TILE0 = 10, A_TILE1 = 11, A_TILE2 = 12, A_TILE3 = 13;
    public static final int A_VOL_UP = 20, A_VOL_DOWN = 21, A_CH_UP = 22, A_CH_DOWN = 23;
    public static final int A_MUTE = 24, A_ASTERISK = 25, A_RECALL = 26;
    public static final int A_BACK = 27, A_HOME = 28;
    public static final int A_UP = 29, A_DOWN = 30, A_LEFT = 31, A_RIGHT = 32, A_OK = 33;
    public static final int A_PLAY = 34, A_REW = 35, A_FF = 36;
    public static final int A_MORE = 40, A_KB = 41, A_VOICE = 42, A_INPUTS = 43, A_MENU = 44, A_RETRY = 45;

    public static final int FLAG_REPEAT = 1, FLAG_LONG = 2;

    public interface Listener {
        void onAction(int action, int flags);

        void onTabSelected(int index);

        void onTabLongPress(int index);

        void onAddDevice();
    }

    public static final class Slot {
        public String title = "", uri = "";
        public Bitmap icon;
        public boolean filled = false;

        public Slot() {
        }

        public Slot(String title, String uri, Bitmap icon, boolean filled) {
            this.title = title == null ? "" : title;
            this.uri = uri == null ? "" : uri;
            this.icon = icon;
            this.filled = filled;
        }
    }

    // ------------------------------------------------------------------ geometry constants (design units, 360 wide board)
    private static final float H_STATUS = 36, H_TILES = 68, H_ROCKERS = 172, H_DPAD = 224, H_MEDIA = 42, H_TOOLS = 36;
    private static final float PAD_TOP = 12, PAD_BOTTOM = 12;
    private static final float[] GAP_BASE = {16, 12, 16, 14, 14};
    // status->rockers / rockers->dpad / dpad->tiles / tiles->media / media->tools
    private static final float[] GAP_WEIGHT = {0.8f, 0.6f, 0.9f, 0.8f, 0.8f};

    private static final int K_CIRCLE = 1, K_RECT = 2, K_DPAD = 3, K_VOL = 4, K_CH = 5, K_SCRUB = 6, K_PAD = 7;
    private static final int MISS = Integer.MIN_VALUE;

    private static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private static final class Spot {
        int kind, action;
        float cx, cy, r, rIn;
        float l, t, rt, b;
    }

    // ------------------------------------------------------------------ state
    private final float density;
    private final IconBank icons;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.text.TextPaint textPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path sectorPath = new Path();
    private final Path arrowPath = new Path();

    private Listener listener;

    private Theme theme = Theme.ALL[0];
    private boolean trackpad = false;
    private boolean showMedia = true, showTools = true;
    private boolean hapticsEnabled = true;

    private int conn = CONN_ONLINE;
    private int powerState = POWER_ACTIVE;
    private int volume = -1, volumeMax = 100;
    private boolean muted = false;

    private final List<String> tabNames = new ArrayList<>();
    private int activeTab = 0;

    private final Slot[] slots = {new Slot(), new Slot(), new Slot(), new Slot()};

    // ------------------------------------------------------------------ layout results (px)
    private float s = 1f, ox = 0f, tabsH = 0f, effTabsH = 0f;
    private float tabReveal = 0f; // device-tab drawer: 0 fully hidden above the top edge, 1 fully shown
    private float yStatus, yTiles, yRockers, yDpad = -1, yMedia = -1, yTools = -1;
    private final float[] tileL = new float[4], tileR = new float[4];
    private float tileW, tileTop, tileBot;
    private float rockerVolL, rockerChL, rockerW, rockerH;
    private float dpadCx, dpadCy, dpadR, dpadRIn;
    private float backCx, backCy, homeCx, homeCy, sideR;
    private float padL, padT, padR, padB;
    private final RectF padBack = new RectF(), padHome = new RectF();
    private float medCy, medPlayL, medPlayT, medPlayW, medPlayH, medRewCx, medFfCx, medBtnR, scrubL, scrubT, scrubW, scrubH;
    private final float[] toolCx = new float[5];
    private float toolCy;
    private float bannerL, bannerT, bannerR, bannerB;
    private boolean bannerVisible;
    private final float[] tabL = new float[8], tabR = new float[8];
    private final RectF plusRect = new RectF();
    private final List<Spot> spots = new ArrayList<>();

    // ------------------------------------------------------------------ touch state
    private int pressMode = 0; // 0 none, 1 spot, 2 tab, 3 plus
    private int tabIndex = -1;
    private boolean tabLongFired = false;
    private boolean pressedPlus = false;
    private boolean pressing = false;
    private int pressedAction = 0;
    private Spot pressedSpot = null;
    private boolean longFired = false;
    private float downX, downY, lastX;
    private boolean padActive = false, padSwiped = false, padLongFired = false;
    private float padFx, padFy, padStartX, padStartY;
    private int gestureDir = 0; // 1 up, 2 right, 3 down, 4 left
    private boolean scrubActive = false;
    private float scrubAccum = 0f;
    // device-tab drawer drag state
    private float tabDragStartY = 0f, tabDragStartReveal = 0f;
    private ValueAnimator tabAnim;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable repeatTask = new Runnable() {
        @Override
        public void run() {
            if (pressing && repeatable(pressedAction)) {
                if (listener != null) listener.onAction(pressedAction, FLAG_REPEAT);
                handler.postDelayed(this, 100);
            }
        }
    };

    private final Runnable longPressTask = new Runnable() {
        @Override
        public void run() {
            if (pressMode == 2 && tabIndex >= 0) {
                tabLongFired = true;
                haptic(true);
                invalidate();
                if (listener != null) listener.onTabLongPress(tabIndex);
                return;
            }
            if (pressMode == 1) {
                if (padActive && !padSwiped) {
                    padLongFired = true;
                    haptic(true);
                    invalidate();
                    if (listener != null) listener.onAction(A_OK, FLAG_LONG);
                    return;
                }
                if (pressing && isTile(pressedAction)) {
                    longFired = true;
                    haptic(true);
                    invalidate();
                    if (listener != null) listener.onAction(pressedAction, FLAG_LONG);
                }
            }
        }
    };

    public RemoteView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        icons = new IconBank(context);
        setHapticFeedbackEnabled(true);
        setFocusable(true);
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    // ------------------------------------------------------------------ public setters
    public void setTheme(Theme t) {
        if (t != null && t != theme) {
            theme = t;
            invalidate();
        }
    }

    public void setTrackpad(boolean on) {
        if (trackpad != on) {
            trackpad = on;
            invalidate();
        }
    }

    public boolean isTrackpad() {
        return trackpad;
    }

    public void setShowMedia(boolean on) {
        if (showMedia != on) {
            showMedia = on;
            invalidate();
        }
    }

    public void setShowTools(boolean on) {
        if (showTools != on) {
            showTools = on;
            invalidate();
        }
    }

    public void setHapticsEnabled(boolean on) {
        hapticsEnabled = on;
    }

    public void setDeviceTabs(List<String> names, int active) {
        tabNames.clear();
        if (names != null) tabNames.addAll(names);
        activeTab = Math.max(0, Math.min(active, Math.max(0, tabNames.size() - 1)));
        invalidate();
    }

    public void setSlots(Slot[] s4) {
        for (int i = 0; i < 4; i++) {
            Slot src = (s4 != null && i < s4.length && s4[i] != null) ? s4[i] : new Slot();
            slots[i].title = src.title;
            slots[i].uri = src.uri;
            slots[i].icon = src.icon;
            slots[i].filled = src.filled;
        }
        invalidate();
    }

    public void setConn(int state, String msg) {
        if (conn != state || (state != CONN_ONLINE)) {
            conn = state;
            invalidate();
        }
    }

    public void setPowerState(int p) {
        if (powerState != p) {
            powerState = p;
            invalidate();
        }
    }

    public void setVolume(int vol, int max, boolean m) {
        if (volume != vol || volumeMax != max || muted != m) {
            volume = vol;
            volumeMax = max <= 0 ? 100 : max;
            muted = m;
            invalidate();
        }
    }

    public void setVolumeLevel(int vol) {
        if (volume != vol) {
            volume = vol;
            invalidate();
        }
    }

    // ------------------------------------------------------------------ helpers
    private float d(float v) {
        return v * s;
    }

    private float X(float designX) {
        return ox + designX * s;
    }

    private int accent() {
        return theme.light ? 0xFF0E9AB3 : 0xFF35D6E8;
    }

    /**
     * Install a shader for the next fill and reset paint alpha to opaque: Paint.setColor() with a
     * translucent colour also changes the paint's alpha, which would otherwise dim every later shader fill.
     */
    private void shader(Shader sh) {
        paint.setShader(sh);
        paint.setAlpha(255);
    }

    private static int applyAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    private static int mix(int c1, int c2, float t) {
        float r = ((c1 >> 16) & 0xFF) * (1 - t) + ((c2 >> 16) & 0xFF) * t;
        float g = ((c1 >> 8) & 0xFF) * (1 - t) + ((c2 >> 8) & 0xFF) * t;
        float b = (c1 & 0xFF) * (1 - t) + (c2 & 0xFF) * t;
        return 0xFF000000 | (Math.round(r) << 16) | (Math.round(g) << 8) | Math.round(b);
    }

    private static boolean isTile(int a) {
        return a >= A_TILE0 && a <= A_TILE3;
    }

    private static boolean repeatable(int a) {
        return a == A_UP || a == A_DOWN || a == A_LEFT || a == A_RIGHT
                || a == A_VOL_UP || a == A_VOL_DOWN || a == A_CH_UP || a == A_CH_DOWN;
    }

    private void haptic(boolean strong) {
        if (hapticsEnabled && isHapticFeedbackEnabled()) {
            performHapticFeedback(strong ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    // ------------------------------------------------------------------ layout
    private void computeLayout() {
        int W = getWidth(), H = getHeight();
        s = 1f;
        ox = 0f;
        spots.clear();
        yDpad = yMedia = yTools = -1;
        if (W <= 0 || H <= 0) return;

        tabsH = Math.max(46f * density, Math.min(58f * density, H * 0.072f));
        effTabsH = tabsH * Math.max(0f, Math.min(1f, tabReveal));

        float[] hs = {H_STATUS, H_ROCKERS, H_DPAD, H_TILES, H_MEDIA, H_TOOLS};
        boolean[] vis = {true, true, true, true, showMedia, showTools};
        float availW = W, availH = H - effTabsH;
        float fixed = PAD_TOP + PAD_BOTTOM, baseGaps = 0;
        for (int i = 0; i < 6; i++) if (vis[i]) fixed += hs[i];
        float weightSum = 0;
        for (int i = 0; i < 5; i++) {
            if (vis[i] && anyVisibleAfter(vis, i + 1)) {
                baseGaps += GAP_BASE[i];
                weightSum += GAP_WEIGHT[i];
            }
        }
        float totalBase = fixed + baseGaps;
        s = Math.min(availW / 360f, availH / totalBase);
        float extra = Math.max(0f, availH - totalBase * s);
        ox = (W - 360f * s) / 2f;

        float y = effTabsH + PAD_TOP * s;
        int prev = -1;
        int slotIdx = 0;
        for (int i = 0; i < 6; i++) {
            if (!vis[i]) continue;
            if (prev >= 0) {
                if (GAP_WEIGHT[prev] > 0 && weightSum > 0) {
                    y += GAP_BASE[prev] * s + extra * (GAP_WEIGHT[prev] / weightSum);
                }
            }
            switch (i) {
                case 0: yStatus = y; break;
                case 1: yRockers = y; break;
                case 2: yDpad = y; break;
                case 3: yTiles = y; break;
                case 4: yMedia = y; break;
                default: yTools = y; break;
            }
            y += hs[i] * s;
            prev = i;
            slotIdx++;
        }

        // status row buttons (power / mode switch + settings fallback when the tools row is hidden)
        float statusCy = yStatus + 36f * s;
        addCircle(A_MODE, X(264f), statusCy, 23f * s);
        addCircle(A_POWER, X(325f), statusCy, 31f * s);
        if (!showTools) addCircle(A_MENU, X(207f), statusCy, 23f * s);

        // tiles
        tileW = ((316f - 30f) / 4f) * s;
        tileTop = yTiles;
        tileBot = yTiles + H_TILES * s;
        for (int i = 0; i < 4; i++) {
            tileL[i] = X(22f) + i * (tileW + 10f * s);
            tileR[i] = tileL[i] + tileW;
            addRect(K_RECT, A_TILE0 + i, tileL[i], tileTop, tileR[i], tileBot);
        }

        // rockers & the three round buttons
        rockerW = 58f * s;
        rockerH = H_ROCKERS * s;
        rockerVolL = X(22f);
        rockerChL = X(338f) - rockerW;
        addRect(K_VOL, 0, rockerVolL, yRockers, rockerVolL + rockerW, yRockers + rockerH);
        addRect(K_CH, 0, rockerChL, yRockers, rockerChL + rockerW, yRockers + rockerH);
        float cyMid = yRockers + 56f * s;
        addCircle(A_MUTE, X(118f), cyMid, 24f * s);
        addCircle(A_ASTERISK, X(180f), cyMid, 24f * s);
        addCircle(A_RECALL, X(242f), cyMid, 24f * s);
        // 返回 / 主页 放在三圆键正下方，间距拉大防误触
        float cyLow = yRockers + 138f * s;
        addCircle(A_BACK, X(140f), cyLow, 30f * s);
        addCircle(A_HOME, X(220f), cyLow, 30f * s);

        // centre block
        if (trackpad) {
            padL = X(26f);
            padR = X(334f);
            padT = yDpad;
            padB = yDpad + H_DPAD * s;
            Spot sp = new Spot();
            sp.kind = K_PAD;
            sp.l = padL; sp.t = padT; sp.rt = padR; sp.b = padB;
            spots.add(sp);
        } else {
            dpadCx = X(180f);
            dpadR = 112f * s;
            dpadRIn = 43f * s;
            dpadCy = yDpad + dpadR;
            Spot sp = new Spot();
            sp.kind = K_DPAD;
            sp.cx = dpadCx; sp.cy = dpadCy; sp.r = dpadR; sp.rIn = dpadRIn;
            spots.add(sp);
        }

        // media row
        if (showMedia) {
            medCy = yMedia + 21f * s;
            medPlayW = 64f * s;
            medPlayH = 42f * s;
            medPlayL = X(52f);
            medPlayT = medCy - medPlayH / 2f;
            addRect(K_RECT, A_PLAY, medPlayL, medPlayT, medPlayL + medPlayW, medPlayT + medPlayH);
            medBtnR = 19f * s;
            medRewCx = X(143f);
            medFfCx = X(283f);
            addCircle(A_REW, medRewCx, medCy, medBtnR * 1.25f);
            addCircle(A_FF, medFfCx, medCy, medBtnR * 1.25f);
            scrubL = X(166f);
            scrubW = 88f * s;
            scrubH = 24f * s;
            scrubT = medCy - scrubH / 2f;
            addRect(K_SCRUB, 0, scrubL, scrubT, scrubL + scrubW, scrubT + scrubH);
        }

        // tools row
        if (showTools) {
            toolCy = yTools + 18f * s;
            for (int i = 0; i < 5; i++) {
                toolCx[i] = X(36f + i * 72f);
                addCircle(A_MORE + i, toolCx[i], toolCy, 26f * s);
            }
        }

        // retry banner
        bannerVisible = conn != CONN_ONLINE;
        if (bannerVisible) {
            bannerL = X(180f - 122f);
            bannerR = X(180f + 122f);
            bannerT = yTiles + (H_TILES * s - 34f * s) / 2f;
            bannerB = bannerT + 34f * s;
            addRect(K_RECT, A_RETRY, bannerL, bannerT, bannerR, bannerB);
        }
    }

    private static boolean anyVisibleAfter(boolean[] vis, int from) {
        for (int i = from; i < vis.length; i++) if (vis[i]) return true;
        return false;
    }

    private Spot addCircle(int action, float cx, float cy, float r) {
        Spot sp = new Spot();
        sp.kind = K_CIRCLE;
        sp.action = action;
        sp.cx = cx; sp.cy = cy; sp.r = r;
        spots.add(sp);
        return sp;
    }

    private Spot addRect(int kind, int action, float l, float t, float r, float b) {
        Spot sp = new Spot();
        sp.kind = kind;
        sp.action = action;
        sp.l = l; sp.t = t; sp.rt = r; sp.b = b;
        spots.add(sp);
        return sp;
    }

    // ------------------------------------------------------------------ drawing
    @Override
    protected void onDraw(Canvas canvas) {
        int W = getWidth(), H = getHeight();
        if (W == 0 || H == 0) return;
        canvas.drawColor(0xFF000000);
        computeLayout();

        drawTabs(canvas, W);

        float cardTop = effTabsH;
        float rad = 26f * s;
        path.reset();
        path.addRoundRect(new RectF(-2f * s, cardTop, W + 2f * s, H + rad),
                new float[]{rad, rad, rad, rad, 0, 0, 0, 0}, Path.Direction.CW);
        paint.setStyle(Paint.Style.FILL);
        shader(new LinearGradient(0, cardTop, 0, H, theme.cardTop, theme.cardBottom, Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        shader(new LinearGradient(0, cardTop, 0, cardTop + 170f * s,
                theme.gloss, theme.gloss & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        shader(null);

        drawStatusRow(canvas);
        if (tabReveal < 0.05f) drawTabHandle(canvas);
        drawTiles(canvas);
        drawRockersAndCircles(canvas);
        if (trackpad) drawTrackpad(canvas);
        else drawDpad(canvas);
        if (showMedia) drawMedia(canvas);
        if (showTools) drawTools(canvas);
        drawBanner(canvas);
    }

    /** Subtle grabber at the top edge hinting that the device tabs can be pulled down. */
    private void drawTabHandle(Canvas c) {
        float w = 34f * s, h = 3.6f * s;
        float cx = X(180f), cy = 9f * s;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(applyAlpha(theme.icon, 0.30f));
        c.drawRoundRect(new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f), h / 2f, h / 2f, paint);
    }

    private void drawTabs(Canvas c, int W) {
        if (tabReveal <= 0.001f) return;
        c.save();
        c.translate(0, effTabsH - tabsH);
        // strip behind the device tabs follows the active skin (tinted dark for dark skins, soft light for light ones)
        int stripTop = theme.light ? mix(theme.cardTop, 0xFFFFFFFF, 0.30f) : mix(theme.cardBottom, 0xFF000000, 0.42f);
        int stripBot = theme.light ? mix(theme.cardBottom, 0xFFFFFFFF, 0.14f) : mix(theme.cardBottom, 0xFF000000, 0.66f);
        shader(new LinearGradient(0, 0, 0, tabsH, stripTop, stripBot, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        // extend a little below the strip so the card's rounded top corners reveal the strip colour, not black
        c.drawRect(0, 0, W, tabsH + 30f * s, paint);
        shader(null);

        int activeCol = theme.title;
        int idleCol = applyAlpha(theme.title, 0.46f);
        float plusArea = 48f * density;
        plusRect.set(W - plusArea, 0, W, tabsH);
        float px = W - 27f * density, py = tabsH / 2f - 1f * density, pr = 15f * density;
        int plusColor = pressedPlus ? activeCol : applyAlpha(theme.title, 0.74f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.4f * density);
        paint.setColor(plusColor);
        c.drawCircle(px, py, pr, paint);
        paint.setStyle(Paint.Style.FILL);
        icons.draw(c, R.drawable.ic_add, px, py, 17f * density, plusColor);

        int n = Math.min(tabNames.size(), 8);
        if (n == 0) {
            c.restore();
            return;
        }
        float avail = W - plusArea;
        float tabW = Math.min(100f * density, avail / n);
        float cy = tabsH / 2f - 1f * density;
        for (int i = 0; i < n; i++) {
            tabL[i] = i * tabW;
            tabR[i] = tabL[i] + tabW;
            float cx = (tabL[i] + tabR[i]) / 2f;
            boolean active = i == activeTab;
            int col = active ? activeCol : idleCol;
            icons.draw(c, R.drawable.ic_tv, cx, cy - 8.5f * density, 17f * density, col);
            textPaint.setLetterSpacing(0f);
            textPaint.setTypeface(active ? MEDIUM : REGULAR);
            textPaint.setTextSize(11.5f * density);
            textPaint.setColor(col);
            String name = fitText(textPaint, tabNames.get(i), tabW - 10f * density);
            float tw = textPaint.measureText(name);
            c.drawText(name, cx - tw / 2f, cy + 17f * density, textPaint);
            if (active) {
                float uw = Math.min(44f * density, Math.max(22f * density, tw + 10f * density));
                paint.setColor(activeCol);
                float uy = tabsH - 8.5f * density;
                c.drawRoundRect(new RectF(cx - uw / 2f, uy, cx + uw / 2f, uy + 3f * density),
                        1.5f * density, 1.5f * density, paint);
            }
        }
        c.restore();
    }

    private void drawStatusRow(Canvas c) {
        float cy = yStatus + 36f * s;
        drawLed(c, X(34f), cy, 7f * s);
        int modeColor = trackpad ? accent() : applyAlpha(theme.icon, 0.86f);
        if (!showTools) {
            drawRoundButton(c, X(207f), cy, 21f * s, R.drawable.ic_settings, A_MENU, 20f * s, applyAlpha(theme.icon, 0.86f));
        }
        drawRoundButton(c, X(264f), cy, 21f * s, R.drawable.ic_swap, A_MODE, 21f * s, modeColor);
        drawRoundButton(c, X(325f), cy, 28f * s, R.drawable.ic_power, A_POWER, 30f * s, applyAlpha(theme.icon, 0.95f));
    }

    private void drawLed(Canvas c, float cx, float cy, float r) {
        int col;
        if (conn != CONN_ONLINE) col = 0xFF63686F;
        else if (powerState == POWER_STANDBY) col = 0xFFFFB648;
        else col = 0xFF35D6E8;
        // glow
        shader(new RadialGradient(cx, cy, r * 3.4f,
                new int[]{applyAlpha(col, 0.50f), applyAlpha(col, 0.16f), applyAlpha(col, 0f)},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r * 3.4f, paint);
        // body
        shader(new RadialGradient(cx - r * 0.35f, cy - r * 0.35f, r * 0.2f,
                new int[]{mix(col, 0xFFFFFFFF, 0.55f), col, mix(col, 0xFF000000, 0.28f)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, paint);
        shader(null);
        // specular
        paint.setColor(0xCCFFFFFF);
        c.drawCircle(cx - r * 0.3f, cy - r * 0.32f, r * 0.26f, paint);
    }

    private void drawTiles(Canvas c) {
        float rad = 15f * s;
        for (int i = 0; i < 4; i++) {
            RectF r = new RectF(tileL[i], tileTop, tileR[i], tileBot);
            Slot slot = slots[i];
            int action = A_TILE0 + i;
            boolean pressed = pressing && pressedAction == action;
            float inset = pressed ? 1.6f * s : 0f;

            shader(null);
            paint.setColor(0x38000000);
            c.drawRoundRect(new RectF(r.left + 0.5f * s, r.top + 1.8f * s, r.right + 0.5f * s, r.bottom + 1.8f * s), rad, rad, paint);

            RectF rr = new RectF(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset);
            c.save();
            path.reset();
            path.addRoundRect(rr, rad, rad, Path.Direction.CW);
            c.clipPath(path);

            if (slot.filled) {
                if (slot.icon != null) {
                    shader(new LinearGradient(0, rr.top, 0, rr.bottom,
                            new int[]{theme.btnTop, theme.btnMid, theme.btnBottom},
                            new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
                    c.drawRect(rr, paint);
                    shader(null);
                    float pad = 9f * s;
                    float bw = slot.icon.getWidth(), bh = slot.icon.getHeight();
                    float scale = Math.min((rr.width() - 2 * pad) / bw, (rr.height() - 2 * pad) / bh);
                    if (scale > 0) {
                        float dw = bw * scale, dh = bh * scale;
                        float left = rr.left + (rr.width() - dw) / 2f, top = rr.top + (rr.height() - dh) / 2f;
                        c.drawBitmap(slot.icon, null, new RectF(left, top, left + dw, top + dh), paint);
                    }
                } else {
                    AppBrands.Brand b = AppBrands.forApp(slot.title, slot.uri);
                    shader(new LinearGradient(0, rr.top, 0, rr.bottom,
                            mix(b.bg, 0xFFFFFFFF, 0.14f), b.bg, Shader.TileMode.CLAMP));
                    c.drawRect(rr, paint);
                    shader(null);
                    String g = b.glyph;
                    float size = g.length() >= 3 ? 15f : (g.length() == 2 ? 20f : 25f);
                    drawTextCenter(c, g, rr.centerX(), rr.centerY(), size, BOLD, b.fg, 0f);
                }
            } else {
                paint.setColor(theme.light ? 0x14000000 : 0x16FFFFFF);
                c.drawRect(rr, paint);
                icons.draw(c, R.drawable.ic_add, rr.centerX(), rr.centerY(), 22f * s, applyAlpha(theme.icon, 0.45f));
            }

            if (pressed) {
                paint.setColor(0x33000000);
                c.drawRect(rr, paint);
            }
            c.restore();

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * s);
            paint.setColor(slot.filled ? 0x22FFFFFF : (theme.light ? 0x26000000 : 0x30FFFFFF));
            c.drawRoundRect(new RectF(rr.left + 0.5f * s, rr.top + 0.5f * s, rr.right - 0.5f * s, rr.bottom - 0.5f * s), rad, rad, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawRockersAndCircles(Canvas c) {
        drawRocker(c, rockerVolL, yRockers, rockerW, rockerH, true);
        drawRocker(c, rockerChL, yRockers, rockerW, rockerH, false);
        float cyMid = yRockers + 56f * s;
        boolean off = muted || volume == 0;
        drawRoundButton(c, X(118f), cyMid, 22f * s,
                R.drawable.ic_volume_mute, A_MUTE, 27f * s,
                muted ? accent() : applyAlpha(theme.icon, 0.92f));
        drawRoundButton(c, X(180f), cyMid, 22f * s, R.drawable.ic_asterisk, A_ASTERISK, 20f * s, applyAlpha(theme.icon, 0.92f));
        drawRoundButton(c, X(242f), cyMid, 22f * s, R.drawable.ic_replay, A_RECALL, 20f * s, applyAlpha(theme.icon, 0.92f));
        float cyLow = yRockers + 138f * s;
        drawRoundButton(c, X(140f), cyLow, 28f * s, R.drawable.ic_back, A_BACK, 29f * s, applyAlpha(theme.icon, 0.94f));
        drawRoundButton(c, X(220f), cyLow, 28f * s, R.drawable.ic_home, A_HOME, 28f * s, applyAlpha(theme.icon, 0.94f));
    }

    private void drawRoundButton(Canvas c, float cx, float cy, float r, int iconRes, int action, float iconSize, int iconColor) {
        boolean pressed = pressing && pressedAction == action;
        float rr = pressed ? r * 0.965f : r;
        // drop shadow
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawCircle(cx, cy + d(1.4f), rr + d(0.8f), paint);
        // body
        shader(new LinearGradient(0, cy - rr, 0, cy + rr,
                new int[]{theme.btnTop, theme.btnMid, theme.btnBottom}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr, paint);
        shader(null);
        if (pressed) {
            paint.setColor(0x2E000000);
            c.drawCircle(cx, cy, rr, paint);
        }
        // specular arc
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.1f * s);
        paint.setColor(theme.specular);
        float a = 2.4f * s;
        c.drawArc(new RectF(cx - rr + a, cy - rr + a, cx + rr - a, cy + rr - a), 200, 140, false, paint);
        // rim
        shader(new LinearGradient(0, cy - rr, 0, cy + rr, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr - 0.55f * s, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        icons.draw(c, iconRes, cx, cy, iconSize, iconColor);
    }

    private void drawRocker(Canvas c, float l, float top, float w, float h, boolean isVol) {
        RectF r = new RectF(l, top, l + w, top + h);
        float rad = w / 2f;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawRoundRect(new RectF(l + 0.6f * s, top + 1.6f * s, l + w + 0.6f * s, top + h + 1.6f * s), rad, rad, paint);

        shader(new LinearGradient(l, top, l + w, top,
                new int[]{theme.btnBottom, theme.btnTop, theme.btnMid, theme.btnBottom},
                new float[]{0f, 0.32f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, paint);
        shader(null);

        if (isVol && volume >= 0 && volumeMax > 0) {
            float pct = Math.max(0f, Math.min(1f, volume / (float) volumeMax));
            if (pct > 0.01f) {
                c.save();
                path.reset();
                path.addRoundRect(r, rad, rad, Path.Direction.CW);
                c.clipPath(path);
                float fy = r.bottom - h * pct;
                paint.setColor(muted ? 0x26FFFFFF : 0x4035D6E8);
                c.drawRect(l, fy, l + w, r.bottom, paint);
                paint.setColor(muted ? 0x66FFFFFF : 0xD04FE3F4);
                c.drawRect(l, fy - 1f * s, l + w, fy + 1f * s, paint);
                c.restore();
            }
        }

        int pa = 0;
        if (pressing) {
            if (isVol) pa = (pressedAction == A_VOL_UP || pressedAction == A_VOL_DOWN) ? pressedAction : 0;
            else pa = (pressedAction == A_CH_UP || pressedAction == A_CH_DOWN) ? pressedAction : 0;
        }
        if (pa != 0) {
            boolean up = pa == A_VOL_UP || pa == A_CH_UP;
            c.save();
            path.reset();
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
            c.clipPath(path);
            paint.setColor(theme.light ? 0x14000000 : 0x1FFFFFFF);
            if (up) c.drawRect(l, top, l + w, top + h / 2f, paint);
            else c.drawRect(l, top + h / 2f, l + w, top + h, paint);
            c.restore();
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * s);
        shader(new LinearGradient(l, top, l + w, top,
                new int[]{theme.rimLight, theme.rimDark, theme.rimLight}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(l + 0.55f * s, top + 0.55f * s, l + w - 0.55f * s, top + h - 0.55f * s), rad, rad, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);

        float cx = l + w / 2f;
        float topCy = top + h * 0.155f, botCy = top + h * 0.845f, midCy = top + h * 0.5f;
        int gcol = applyAlpha(theme.icon, 0.9f);
        if (isVol) {
            icons.draw(c, R.drawable.ic_add, cx, topCy, 19f * s, gcol);
            boolean off = muted || volume == 0;
            if (off) {
                icons.draw(c, R.drawable.ic_volume_mute, cx, midCy, 22f * s, muted ? accent() : gcol);
            } else {
                icons.draw(c, R.drawable.ic_volume_on, cx, midCy, 19f * s, gcol);
            }
            icons.draw(c, R.drawable.ic_remove, cx, botCy, 19f * s, gcol);
        } else {
            icons.draw(c, R.drawable.ic_chevron_up, cx, topCy, 21f * s, gcol);
            drawTextCenter(c, "CH", cx, midCy, 11.5f, MEDIUM, applyAlpha(theme.icon, 0.86f), 0.12f);
            icons.draw(c, R.drawable.ic_chevron_down, cx, botCy, 21f * s, gcol);
        }
    }

    private void drawDpad(Canvas c) {
        float cx = dpadCx, cy = dpadCy, rad = dpadR, ri = dpadRIn;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x2E000000);
        c.drawCircle(cx, cy + 1.6f * s, rad + 1.2f * s, paint);

        shader(new LinearGradient(0, cy - rad, 0, cy + rad, theme.ringTop, theme.ringBottom, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad, paint);
        shader(null);

        if (pressing) {
            float a0 = -1;
            if (pressedAction == A_UP) a0 = 225;
            else if (pressedAction == A_RIGHT) a0 = 315;
            else if (pressedAction == A_DOWN) a0 = 45;
            else if (pressedAction == A_LEFT) a0 = 135;
            if (a0 >= 0) {
                buildSector(cx, cy, ri + 1.5f * s, rad - 1.5f * s, a0, 90f);
                paint.setColor(theme.light ? 0x16000000 : 0x1FFFFFFF);
                c.drawPath(sectorPath, paint);
            }
        }

        // diagonal separators
        float inner = ri + 1.4f * s, outer = rad - 1.4f * s;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.2f * s);
        paint.setColor(theme.light ? 0x26000000 : 0x66000000);
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(45 + i * 90);
            float cs = (float) Math.cos(ang), sn = (float) Math.sin(ang);
            c.drawLine(cx + cs * inner, cy + sn * inner, cx + cs * outer, cy + sn * outer, paint);
        }
        // outer rim
        shader(new LinearGradient(0, cy - rad, 0, cy + rad, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad - 0.6f * s, paint);
        shader(null);
        paint.setColor(theme.light ? 0x33000000 : 0x73000000);
        c.drawCircle(cx, cy, ri + 0.8f * s, paint);
        paint.setStyle(Paint.Style.FILL);

        // arrows
        float rm = (ri + rad) / 2f - 1f * s;
        int arrowCol = applyAlpha(theme.icon, 0.78f);
        for (int i = 0; i < 4; i++) {
            int act = i == 0 ? A_UP : i == 1 ? A_RIGHT : i == 2 ? A_DOWN : A_LEFT;
            boolean on = pressing && pressedAction == act;
            int col = on ? (theme.light ? theme.icon : 0xFFFFFFFF) : arrowCol;
            drawArrow(c, cx, cy, rm, i, 9.5f * s, 6.4f * s, col);
        }

        // OK button
        boolean okPressed = pressing && pressedAction == A_OK;
        float rr = okPressed ? ri * 0.965f : ri;
        shader(null);
        paint.setColor(0x40000000);
        c.drawCircle(cx, cy + 1.2f * s, rr + 1.2f * s, paint);
        shader(new LinearGradient(0, cy - rr, 0, cy + rr,
                new int[]{theme.btnTop, theme.btnMid, theme.btnBottom}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr, paint);
        shader(null);
        if (okPressed) {
            paint.setColor(0x2E000000);
            c.drawCircle(cx, cy, rr, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.1f * s);
        paint.setColor(theme.specular);
        float a = 2.6f * s;
        c.drawArc(new RectF(cx - rr + a, cy - rr + a, cx + rr - a, cy + rr - a), 200, 140, false, paint);
        shader(new LinearGradient(0, cy - rr, 0, cy + rr, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rr - 0.55f * s, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        drawTextCenter(c, "OK", cx, cy, 20f, BOLD, applyAlpha(theme.icon, 0.96f), 0.08f);
    }

    private void buildSector(float cx, float cy, float rIn, float rOut, float start, float sweep) {
        sectorPath.reset();
        RectF o = new RectF(cx - rOut, cy - rOut, cx + rOut, cy + rOut);
        RectF i = new RectF(cx - rIn, cy - rIn, cx + rIn, cy + rIn);
        sectorPath.arcTo(o, start, sweep, true);
        sectorPath.arcTo(i, start + sweep, -sweep, false);
        sectorPath.close();
    }

    private void drawArrow(Canvas c, float cx, float cy, float rm, int dir, float halfLen, float halfW, int color) {
        arrowPath.reset();
        arrowPath.moveTo(0, -halfLen);
        arrowPath.lineTo(halfW, halfLen * 0.62f);
        arrowPath.lineTo(-halfW, halfLen * 0.62f);
        arrowPath.close();
        float px = cx, py = cy;
        if (dir == 0) py = cy - rm;
        else if (dir == 1) px = cx + rm;
        else if (dir == 2) py = cy + rm;
        else px = cx - rm;
        c.save();
        c.translate(px, py);
        c.rotate(dir * 90f);
        shader(null);
        paint.setStyle(Paint.Style.FILL_AND_STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(Math.max(1.5f, 1.8f * s));
        paint.setColor(color);
        c.drawPath(arrowPath, paint);
        paint.setStyle(Paint.Style.FILL);
        c.restore();
    }

    private void drawTrackpad(Canvas c) {
        RectF r = new RectF(padL, padT, padR, padB);
        float rad = 24f * s;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawRoundRect(new RectF(padL, padT + 1.6f * s, padR, padB + 1.6f * s), rad, rad, paint);

        shader(new LinearGradient(0, padT, 0, padB, theme.btnMid, theme.btnBottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, paint);
        shader(null);

        c.save();
        path.reset();
        path.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.clipPath(path);
        shader(new LinearGradient(0, padT, 0, padT + (padB - padT) * 0.5f,
                theme.light ? 0x2EFFFFFF : 0x16FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(padL, padT, padR, padT + (padB - padT) * 0.5f, paint);
        shader(null);
        if (padActive) {
            paint.setColor(0x22FFFFFF);
            c.drawCircle(padFx, padFy, 24f * s, paint);
            paint.setColor(0x55FFFFFF);
            c.drawCircle(padFx, padFy, 13f * s, paint);
        }
        c.restore();

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * s);
        shader(new LinearGradient(0, padT, 0, padB, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(padL + 0.5f * s, padT + 0.5f * s, padR - 0.5f * s, padB - 0.5f * s), rad, rad, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);

        // edge hints
        int hintCol = applyAlpha(theme.icon, 0.34f);
        int hotCol = accent();
        float cx = (padL + padR) / 2f, cy = (padT + padB) / 2f;
        float off = 24f * s;
        float hs = 22f * s;
        icons.draw(c, R.drawable.ic_chevron_up, cx, padT + off, hs, gestureDir == 1 ? hotCol : hintCol);
        icons.draw(c, R.drawable.ic_chevron_down, cx, padB - off, hs, gestureDir == 3 ? hotCol : hintCol);
        drawChevronRot(c, padL + off, cy, hs, gestureDir == 4 ? hotCol : hintCol, -90f);
        drawChevronRot(c, padR - off, cy, hs, gestureDir == 2 ? hotCol : hintCol, 90f);
        // centre dot
        paint.setColor(applyAlpha(theme.icon, 0.30f));
        c.drawCircle(cx, cy, 2.4f * s, paint);

        // 返回 / 主页已移到上方三圆键下方，这里不再重复绘制
    }

    private void drawChevronRot(Canvas c, float x, float y, float size, int color, float deg) {
        c.save();
        c.rotate(deg, x, y);
        icons.draw(c, R.drawable.ic_chevron_up, x, y, size, color);
        c.restore();
    }

    private void drawMiniRect(Canvas c, RectF r, int iconRes, int action) {
        boolean pressed = pressing && pressedAction == action;
        float rad = 12f * s;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawRoundRect(new RectF(r.left, r.top + 1.2f * s, r.right, r.bottom + 1.2f * s), rad, rad, paint);
        shader(new LinearGradient(0, r.top, 0, r.bottom, theme.btnTop, theme.btnBottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, paint);
        shader(null);
        if (pressed) {
            paint.setColor(0x2E000000);
            c.drawRoundRect(r, rad, rad, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * s);
        shader(new LinearGradient(0, r.top, 0, r.bottom, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(r.left + 0.55f * s, r.top + 0.55f * s, r.right - 0.55f * s, r.bottom - 0.55f * s), rad, rad, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        icons.draw(c, iconRes, r.centerX(), r.centerY(), 21f * s, applyAlpha(theme.icon, 0.92f));
    }

    private void drawMedia(Canvas c) {
        // play / pause pill
        RectF pill = new RectF(medPlayL, medPlayT, medPlayL + medPlayW, medPlayT + medPlayH);
        boolean pp = pressing && pressedAction == A_PLAY;
        drawPillBody(c, pill, pp);
        int icol = applyAlpha(theme.icon, 0.94f);
        icons.draw(c, R.drawable.ic_play_arrow, pill.centerX() - 11f * s, medCy, 19f * s, icol);
        icons.draw(c, R.drawable.ic_pause, pill.centerX() + 11f * s, medCy, 19f * s, icol);

        drawRoundButton(c, medRewCx, medCy, medBtnR, R.drawable.ic_rewind, A_REW, 19f * s, applyAlpha(theme.icon, 0.92f));
        drawRoundButton(c, medFfCx, medCy, medBtnR, R.drawable.ic_fast_forward, A_FF, 19f * s, applyAlpha(theme.icon, 0.92f));

        // scrubber (YouTube-style striped bar)
        RectF sc = new RectF(scrubL, scrubT, scrubL + scrubW, scrubT + scrubH);
        float rad = scrubH / 2f;
        c.save();
        path.reset();
        path.addRoundRect(sc, rad, rad, Path.Direction.CW);
        c.clipPath(path);
        shader(new LinearGradient(sc.left, 0, sc.right, 0, 0xFFEAFBFE, 0xFF8FE2EE, Shader.TileMode.CLAMP));
        c.drawRect(sc, paint);
        shader(null);
        paint.setColor(0xFF35C3DD);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(6.5f * s);
        float step = 15f * s;
        float sh = sc.height();
        for (float x = sc.left - sh - step; x < sc.right + sh + step; x += step) {
            c.drawLine(x, sc.bottom + 2f * s, x + sh, sc.top - 2f * s, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (scrubActive) {
            paint.setColor(0x40FFFFFF);
            c.drawRect(sc, paint);
        }
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * s);
        paint.setColor(theme.light ? 0x40000000 : 0x40FFFFFF);
        c.drawRoundRect(new RectF(sc.left + 0.5f * s, sc.top + 0.5f * s, sc.right - 0.5f * s, sc.bottom - 0.5f * s), rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawPillBody(Canvas c, RectF r, boolean pressed) {
        float rad = r.height() / 2f;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        c.drawRoundRect(new RectF(r.left + 0.6f * s, r.top + 1.5f * s, r.right + 0.6f * s, r.bottom + 1.5f * s), rad, rad, paint);
        shader(new LinearGradient(0, r.top, 0, r.bottom, theme.btnTop, theme.btnBottom, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, paint);
        shader(null);
        if (pressed) {
            paint.setColor(0x2E000000);
            c.drawRoundRect(r, rad, rad, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * s);
        shader(new LinearGradient(0, r.top, 0, r.bottom, theme.rimLight, theme.rimDark, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(r.left + 0.55f * s, r.top + 0.55f * s, r.right - 0.55f * s, r.bottom - 0.55f * s), rad, rad, paint);
        shader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawTools(Canvas c) {
        int[] res = {R.drawable.ic_grid, R.drawable.ic_keyboard, R.drawable.ic_mic, R.drawable.ic_input, R.drawable.ic_menu};
        for (int i = 0; i < 5; i++) {
            int act = A_MORE + i;
            boolean pressed = pressing && pressedAction == act;
            if (pressed) {
                paint.setColor(theme.light ? 0x1C000000 : 0x22FFFFFF);
                c.drawCircle(toolCx[i], toolCy, 19f * s, paint);
            }
            icons.draw(c, res[i], toolCx[i], toolCy, 24f * s, applyAlpha(theme.icon, pressed ? 1f : 0.82f));
        }
    }

    private void drawBanner(Canvas c) {
        if (!bannerVisible) return;
        boolean retry = conn == CONN_OFFLINE;
        String msg = retry ? "未连接电视 · 点此重试" : "正在连接电视…";
        int col = retry ? 0xFFFF9C9C : 0xFFD5D9DE;
        RectF pill = new RectF(bannerL, bannerT, bannerR, bannerB);
        float rad = (bannerB - bannerT) / 2f;
        shader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xF21D1F24);
        c.drawRoundRect(pill, rad, rad, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * s);
        paint.setColor(retry ? 0x55FF7A7A : 0x33FFFFFF);
        c.drawRoundRect(new RectF(pill.left + 0.5f * s, pill.top + 0.5f * s, pill.right - 0.5f * s, pill.bottom - 0.5f * s), rad, rad, paint);
        paint.setStyle(Paint.Style.FILL);

        textPaint.setLetterSpacing(0.02f);
        textPaint.setTypeface(MEDIUM);
        textPaint.setTextSize(12.5f * s);
        float tw = textPaint.measureText(msg);
        float iconSize = 15f * s;
        float total = iconSize + 8f * s + tw;
        float startX = pill.centerX() - total / 2f;
        icons.draw(c, retry ? R.drawable.ic_refresh : R.drawable.ic_wifi, startX + iconSize / 2f, pill.centerY(), iconSize, col);
        float baseline = pill.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f;
        c.drawText(msg, startX + iconSize + 8f * s, baseline, textPaint);
        textPaint.setLetterSpacing(0f);
    }

    private void drawTextCenter(Canvas c, String text, float cx, float cy, float sizeDesign, Typeface tf, int color, float letterSpacing) {
        textPaint.setLetterSpacing(letterSpacing);
        textPaint.setTypeface(tf);
        textPaint.setTextSize(sizeDesign * s);
        textPaint.setColor(color);
        float w = textPaint.measureText(text);
        float baseline = cy - (textPaint.ascent() + textPaint.descent()) / 2f;
        c.drawText(text, cx - w / 2f, baseline, textPaint);
        textPaint.setLetterSpacing(0f);
    }

    private static String fitText(Paint p, String text, float maxW) {
        if (text == null) return "";
        if (p.measureText(text) <= maxW) return text;
        String ell = "…";
        for (int len = text.length() - 1; len > 0; len--) {
            String t = text.substring(0, len) + ell;
            if (p.measureText(t) <= maxW) return t;
        }
        return ell;
    }

    // ------------------------------------------------------------------ hit testing
    private int actionAt(Spot sp, float x, float y) {
        switch (sp.kind) {
            case K_CIRCLE: {
                float dx = x - sp.cx, dy = y - sp.cy;
                return dx * dx + dy * dy <= sp.r * sp.r ? sp.action : MISS;
            }
            case K_RECT:
                return x >= sp.l && x <= sp.rt && y >= sp.t && y <= sp.b ? sp.action : MISS;
            case K_DPAD: {
                float dx = x - sp.cx, dy = y - sp.cy;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > sp.r) return MISS;
                if (dist <= sp.rIn) return A_OK;
                if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? A_RIGHT : A_LEFT;
                return dy > 0 ? A_DOWN : A_UP;
            }
            case K_VOL: {
                if (x < sp.l || x > sp.rt || y < sp.t || y > sp.b) return MISS;
                return y < (sp.t + sp.b) / 2f ? A_VOL_UP : A_VOL_DOWN;
            }
            case K_CH: {
                if (x < sp.l || x > sp.rt || y < sp.t || y > sp.b) return MISS;
                return y < (sp.t + sp.b) / 2f ? A_CH_UP : A_CH_DOWN;
            }
            case K_SCRUB:
                return x >= sp.l && x <= sp.rt && y >= sp.t - 6f * s && y <= sp.b + 6f * s ? 0 : MISS;
            case K_PAD:
                return x >= sp.l && x <= sp.rt && y >= sp.t && y <= sp.b ? 0 : MISS;
        }
        return MISS;
    }

    private boolean insideSpot(Spot sp, float x, float y) {
        if (sp == null) return false;
        if (sp.kind == K_CIRCLE) {
            float dx = x - sp.cx, dy = y - sp.cy;
            return dx * dx + dy * dy <= sp.r * sp.r * 1.1f;
        }
        if (sp.kind == K_DPAD) {
            float dx = x - sp.cx, dy = y - sp.cy;
            return dx * dx + dy * dy <= sp.r * sp.r * 1.21f;
        }
        float m = 8f * s;
        return x >= sp.l - m && x <= sp.rt + m && y >= sp.t - m && y <= sp.b + m;
    }

    // ------------------------------------------------------------------ touch
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                handleDown(x, y);
                return true;
            case MotionEvent.ACTION_MOVE:
                handleMove(x, y);
                return true;
            case MotionEvent.ACTION_UP:
                handleUp(x, y);
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (pressMode == 6 || pressMode == 7) {
                    pressMode = 0;
                    animateTabs(tabReveal > 0.5f ? 1f : 0f);
                } else {
                    resetAll();
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void handleDown(float x, float y) {
        resetAll();
        if (tabReveal > 0.92f && y < effTabsH) {
            tabDragStartY = y;
            tabDragStartReveal = tabReveal;
            int n = Math.min(tabNames.size(), 8);
            for (int i = 0; i < n; i++) {
                if (x >= tabL[i] && x <= tabR[i] && tabR[i] > 0) {
                    pressMode = 2;
                    tabIndex = i;
                    tabLongFired = false;
                    haptic(false);
                    invalidate();
                    handler.postDelayed(longPressTask, 460);
                    return;
                }
            }
            if (plusRect.contains(x, y)) {
                pressMode = 3;
                pressedPlus = true;
                haptic(false);
                invalidate();
                return;
            }
            // empty part of the shown strip: allow dragging it back up to hide
            pressMode = 6;
            tabIndex = -1;
            tabDragStartY = y;
            tabDragStartReveal = tabReveal;
            return;
        }
        Spot hitSpot = null;
        int action = 0;
        boolean any = false;
        for (int i = spots.size() - 1; i >= 0; i--) {
            Spot sp = spots.get(i);
            int a = actionAt(sp, x, y);
            if (a != MISS) {
                hitSpot = sp;
                action = a;
                any = true;
                break;
            }
        }
        if (!any) {
            // empty top band: pull down to reveal the hidden device tabs
            if (tabReveal < 0.05f && y < 64f * s) {
                pressMode = 7;
                tabDragStartY = y;
                downX = x;
                downY = y;
            }
            return;
        }
        pressMode = 1;
        pressedSpot = hitSpot;
        downX = x;
        downY = y;
        lastX = x;
        if (hitSpot.kind == K_PAD) {
            padActive = true;
            padSwiped = false;
            padLongFired = false;
            padFx = padStartX = x;
            padFy = padStartY = y;
            gestureDir = 0;
            haptic(false);
            invalidate();
            handler.postDelayed(longPressTask, 480);
            return;
        }
        if (hitSpot.kind == K_SCRUB) {
            scrubActive = true;
            scrubAccum = 0f;
            haptic(false);
            invalidate();
            return;
        }
        if (action == 0) return;
        pressing = true;
        pressedAction = action;
        longFired = false;
        haptic(false);
        invalidate();
        if (tabReveal < 0.05f && y < 64f * s && (action == A_MODE || action == A_POWER || action == A_MENU)) {
            // top-edge buttons while the device drawer is hidden: defer the press so that a
            // downward pull becomes a drawer reveal instead of firing (e.g.) the power key
            pressMode = 8;
            return;
        }
        if (repeatable(action)) {
            handler.postDelayed(repeatTask, 430);
        }
        if (isTile(action)) {
            handler.postDelayed(longPressTask, 480);
        } else {
            if (listener != null) listener.onAction(action, 0);
        }
    }

    private void handleMove(float x, float y) {
        if (pressMode == 8) {
            // deferred top-edge button: a downward pull takes over, otherwise it stays a normal press
            if (y - downY > 18f * density) {
                pressing = false;
                pressedAction = 0;
                pressedSpot = null;
                pressMode = 7;
                tabDragStartY = downY;
                invalidate();
                handleMove(x, y);
            }
            return;
        }
        if (pressMode == 7) {
            // pulling the device-tab drawer down from the top edge
            float dy = y - tabDragStartY;
            float slop = 4f * density;
            if (dy > slop) {
                float r = Math.min(1f, (dy - slop) / (tabsH * 0.8f));
                if (tabReveal <= 0f && r > 0f) haptic(false);
                if (r != tabReveal) {
                    tabReveal = r;
                    invalidate();
                }
            }
            return;
        }
        if (pressMode == 6) {
            // dragging the shown drawer back up
            float dy = tabDragStartY - y;
            float r = Math.max(0f, Math.min(1f, tabDragStartReveal - dy / (tabsH * 0.8f)));
            if (r != tabReveal) {
                tabReveal = r;
                invalidate();
            }
            return;
        }
        if (pressMode == 2 || pressMode == 3) {
            // dragging the shown strip upwards turns it into a close-drag
            if (tabDragStartY - y > 14f * density) {
                handler.removeCallbacks(longPressTask);
                pressMode = 6;
                tabIndex = -1;
                tabLongFired = false;
                pressedPlus = false;
                tabDragStartReveal = tabReveal;
                handleMove(x, y);
                return;
            }
        }
        if (pressMode != 1 || pressedSpot == null) return;
        if (pressedSpot.kind == K_PAD && padActive) {
            padFx = x;
            padFy = y;
            float dx = x - padStartX, dy = y - padStartY;
            if (!padSwiped && Math.hypot(dx, dy) > 22f * s) {
                padSwiped = true;
                if (Math.abs(dx) > Math.abs(dy)) {
                    gestureDir = dx > 0 ? 2 : 4;
                    haptic(false);
                    if (listener != null) listener.onAction(dx > 0 ? A_RIGHT : A_LEFT, 0);
                } else {
                    gestureDir = dy > 0 ? 3 : 1;
                    haptic(false);
                    if (listener != null) listener.onAction(dy > 0 ? A_DOWN : A_UP, 0);
                }
            }
            invalidate();
            return;
        }
        if (pressedSpot.kind == K_SCRUB && scrubActive) {
            float dx = x - lastX;
            lastX = x;
            scrubAccum += dx;
            float step = Math.max(10f * s, 14f);
            while (scrubAccum > step) {
                scrubAccum -= step;
                haptic(false);
                if (listener != null) listener.onAction(A_FF, 0);
            }
            while (scrubAccum < -step) {
                scrubAccum += step;
                haptic(false);
                if (listener != null) listener.onAction(A_REW, 0);
            }
            return;
        }
        if (!pressing) return;
        if (pressedSpot.kind == K_DPAD) {
            float dx = x - pressedSpot.cx, dy = y - pressedSpot.cy;
            float dist = (float) Math.hypot(dx, dy);
            int na = 0;
            if (dist > pressedSpot.r * 1.15f) na = 0; // drifted outside: keep current
            else if (dist > pressedSpot.rIn + 4f * s) {
                na = Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? A_RIGHT : A_LEFT) : (dy > 0 ? A_DOWN : A_UP);
            }
            if (na != 0 && na != pressedAction) {
                pressedAction = na;
                handler.removeCallbacks(repeatTask);
                handler.postDelayed(repeatTask, 180);
                haptic(false);
                invalidate();
            }
            return;
        }
        if (pressedSpot.kind == K_VOL || pressedSpot.kind == K_CH) {
            int a = actionAt(pressedSpot, x, y);
            if (a != MISS && a != 0 && a != pressedAction) {
                boolean wasRepeatable = repeatable(pressedAction);
                pressedAction = a;
                handler.removeCallbacks(repeatTask);
                handler.postDelayed(repeatTask, wasRepeatable ? 240 : 430);
                haptic(false);
                invalidate();
            }
            return;
        }
        if (!insideSpot(pressedSpot, x, y)) {
            // finger slid off a normal button: cancel press
            handler.removeCallbacks(repeatTask);
            handler.removeCallbacks(longPressTask);
            pressing = false;
            pressedAction = 0;
            invalidate();
        }
    }

    private void handleUp(float x, float y) {
        if (pressMode == 6) {
            pressMode = 0;
            tabIndex = -1;
            tabLongFired = false;
            pressedPlus = false;
            invalidate();
            animateTabs(tabReveal > 0.5f ? 1f : 0f);
            return;
        }
        if (pressMode == 7) {
            pressMode = 0;
            invalidate();
            animateTabs(tabReveal > 0.3f ? 1f : 0f);
            return;
        }
        if (pressMode == 2) {
            int t = tabIndex;
            boolean longFiredTab = tabLongFired;
            pressMode = 0;
            tabIndex = -1;
            handler.removeCallbacks(longPressTask);
            invalidate();
            if (!longFiredTab && t >= 0) {
                if (listener != null) listener.onTabSelected(t);
                animateTabs(0f); // picking a device tucks the drawer back up
            }
            return;
        }
        if (pressMode == 3) {
            pressMode = 0;
            pressedPlus = false;
            invalidate();
            if (listener != null) listener.onAddDevice();
            animateTabs(0f);
            return;
        }
        if (pressMode == 8) {
            int act = pressedAction;
            Spot sp = pressedSpot;
            pressMode = 0;
            pressing = false;
            pressedAction = 0;
            pressedSpot = null;
            invalidate();
            if (sp != null && insideSpot(sp, x, y) && listener != null) listener.onAction(act, 0);
            return;
        }
        if (pressMode != 1) return;
        pressMode = 0;

        if (padActive) {
            boolean tap = !padSwiped && !padLongFired;
            padActive = false;
            padSwiped = false;
            padLongFired = false;
            gestureDir = 0;
            handler.removeCallbacks(longPressTask);
            invalidate();
            if (tap && listener != null) listener.onAction(A_OK, 0);
            pressedSpot = null;
            return;
        }
        if (scrubActive) {
            scrubActive = false;
            scrubAccum = 0f;
            pressedSpot = null;
            invalidate();
            return;
        }

        int act = pressedAction;
        boolean wasPressing = pressing;
        boolean tileLong = longFired;
        Spot sp = pressedSpot;
        handler.removeCallbacks(repeatTask);
        handler.removeCallbacks(longPressTask);
        pressing = false;
        pressedAction = 0;
        pressedSpot = null;
        invalidate();

        if (wasPressing && isTile(act) && !tileLong && sp != null && insideSpot(sp, x, y)) {
            if (listener != null) listener.onAction(act, 0);
        }
    }

    private void resetAll() {
        handler.removeCallbacks(repeatTask);
        handler.removeCallbacks(longPressTask);
        pressMode = 0;
        tabIndex = -1;
        tabLongFired = false;
        pressedPlus = false;
        pressing = false;
        pressedAction = 0;
        pressedSpot = null;
        longFired = false;
        padActive = false;
        padSwiped = false;
        padLongFired = false;
        gestureDir = 0;
        scrubActive = false;
        scrubAccum = 0f;
        invalidate();
    }

    private void animateTabs(float target) {
        if (tabAnim != null) tabAnim.cancel();
        if (Math.abs(tabReveal - target) < 0.001f) {
            tabReveal = target;
            invalidate();
            return;
        }
        tabAnim = ValueAnimator.ofFloat(tabReveal, target);
        tabAnim.setDuration(190);
        tabAnim.setInterpolator(new DecelerateInterpolator());
        tabAnim.addUpdateListener(a -> {
            tabReveal = (float) a.getAnimatedValue();
            invalidate();
        });
        tabAnim.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (tabAnim != null) tabAnim.cancel();
        handler.removeCallbacksAndMessages(null);
    }
}
