package com.will.tvremote;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.will.tvremote.core.AppBrands;
import com.will.tvremote.core.Key;
import com.will.tvremote.core.TvClient;
import com.will.tvremote.data.DeviceStore;
import com.will.tvremote.model.Device;
import com.will.tvremote.ui.RemoteView;
import com.will.tvremote.ui.Theme;
import com.will.tvremote.ui.Ui;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity implements RemoteView.Listener, RemoteController.Callback {

    private static final int REQ_EDIT_DEVICE = 101;
    private static final int REQ_VOICE = 102;

    private App app;
    private DeviceStore store;
    private RemoteController controller;
    private RemoteView view;

    private TextView snack;
    private Runnable snackHide;
    private boolean editInFlight = false;
    private boolean welcomeShowing = false;
    private boolean playToggle = false;

    private Dialog textDialog;
    private EditText textInput;

    private Dialog appsDialog;
    private LinearLayout appsBody;
    private int appsSlot = 0;

    private Dialog inputsDialog;
    private LinearLayout inputsBody;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = (App) getApplication();
        store = app.store;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        root.setFitsSystemWindows(true);

        view = new RemoteView(this);
        root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        snack = Ui.text(this, "", 13.5f, 0xFFFFFFFF, false);
        snack.setGravity(Gravity.CENTER);
        snack.setPadding(Ui.dp(this, 18), Ui.dp(this, 11), Ui.dp(this, 18), Ui.dp(this, 11));
        snack.setBackground(Ui.round(0xF2282B31, Ui.dp(this, 22)));
        snack.setAlpha(0f);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        slp.bottomMargin = Ui.dp(this, 24);
        root.addView(snack, slp);

        setContentView(root);

        applyPrefs();
        view.setListener(this);

        controller = new RemoteController(app, this);
        controller.load();

        if (controller.devices().isEmpty()) {
            openDeviceEditor(null);
        }
    }

    private void applyPrefs() {
        view.setTheme(Theme.get(store.themeIndex()));
        view.setHapticsEnabled(store.haptics());
        view.setShowMedia(store.showMedia());
        view.setShowTools(store.showTools());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (controller != null) controller.onResume();
        if (controller != null && controller.devices().isEmpty() && !welcomeShowing && !editInFlight) {
            showWelcomeSheet();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (controller != null) controller.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (controller != null) controller.destroy();
    }

    // ------------------------------------------------------------------ controller callbacks
    @Override
    public void onConnection(int state, String message) {
        view.setConn(state, message);
        if (state == RemoteView.CONN_OFFLINE && message != null && message.length() > 0) {
            snack(message);
        }
    }

    @Override
    public void onPower(int powerState) {
        view.setPowerState(powerState);
    }

    @Override
    public void onVolume(int volume, int max, boolean mute) {
        view.setVolume(volume, max, mute);
    }

    @Override
    public void onSlotsOrDevicesChanged() {
        pushUi();
        if (appsDialog != null && appsDialog.isShowing()) populateApps();
        if (inputsDialog != null && inputsDialog.isShowing()) populateInputs();
    }

    @Override
    public void onToast(String message) {
        snack(message);
    }

    @Override
    public void onTextSent(boolean ok, String message) {
        snack(message);
        if (ok && textDialog != null && textDialog.isShowing()) {
            textDialog.dismiss();
        }
    }

    private void pushUi() {
        List<Device> ds = controller.devices();
        List<String> names = new ArrayList<>();
        for (Device d : ds) names.add(d.displayName());
        view.setDeviceTabs(names, controller.currentIndex());
        view.setSlots(controller.slotViews());
    }

    // ------------------------------------------------------------------ remote view listener
    @Override
    public void onAction(int action, int flags) {
        boolean longPress = (flags & RemoteView.FLAG_LONG) != 0;
        switch (action) {
            case RemoteView.A_POWER:
                controller.togglePower();
                return;
            case RemoteView.A_MODE: {
                boolean tp = !view.isTrackpad();
                view.setTrackpad(tp);
                snack(tp ? "触控板模式：轻点确定 · 滑动方向 · 长按选项" : "方向键模式");
                return;
            }
            case RemoteView.A_TILE0:
            case RemoteView.A_TILE1:
            case RemoteView.A_TILE2:
            case RemoteView.A_TILE3: {
                int idx = action - RemoteView.A_TILE0;
                Device cur = controller.current();
                if (longPress || cur == null || idx >= cur.slots.size()) {
                    showAppsDialog(idx);
                } else {
                    controller.launchSlot(idx);
                }
                return;
            }
            case RemoteView.A_VOL_UP:
                controller.volumeStep(1);
                return;
            case RemoteView.A_VOL_DOWN:
                controller.volumeStep(-1);
                return;
            case RemoteView.A_CH_UP:
                controller.sendKey(Key.CH_UP);
                return;
            case RemoteView.A_CH_DOWN:
                controller.sendKey(Key.CH_DOWN);
                return;
            case RemoteView.A_MUTE:
                controller.toggleMute();
                return;
            case RemoteView.A_ASTERISK:
                controller.sendKey(Key.OPTIONS);
                return;
            case RemoteView.A_RECALL:
                controller.sendKey(Key.JUMP);
                return;
            case RemoteView.A_BACK:
                controller.sendKey(Key.BACK);
                return;
            case RemoteView.A_HOME:
                controller.sendKey(Key.HOME);
                return;
            case RemoteView.A_UP:
                controller.sendKey(Key.UP);
                return;
            case RemoteView.A_DOWN:
                controller.sendKey(Key.DOWN);
                return;
            case RemoteView.A_LEFT:
                controller.sendKey(Key.LEFT);
                return;
            case RemoteView.A_RIGHT:
                controller.sendKey(Key.RIGHT);
                return;
            case RemoteView.A_OK:
                controller.sendKey(longPress ? Key.OPTIONS : Key.OK);
                return;
            case RemoteView.A_PLAY:
                controller.sendKey(playToggle ? Key.PLAY : Key.PAUSE);
                playToggle = !playToggle;
                return;
            case RemoteView.A_REW:
                controller.sendKey(Key.REWIND);
                return;
            case RemoteView.A_FF:
                controller.sendKey(Key.FORWARD);
                return;
            case RemoteView.A_MORE:
                showMoreKeysDialog();
                return;
            case RemoteView.A_KB:
                showTextDialog(false);
                return;
            case RemoteView.A_VOICE:
                showTextDialog(true);
                return;
            case RemoteView.A_INPUTS:
                showInputsDialog();
                return;
            case RemoteView.A_MENU:
                showThemeDialog();
                return;
            case RemoteView.A_RETRY:
                if (controller.current() != null) {
                    controller.connect();
                    snack("正在重新连接…");
                } else {
                    openDeviceEditor(null);
                }
                return;
        }
    }

    @Override
    public void onTabSelected(int index) {
        if (index == controller.currentIndex()) return;
        controller.selectDevice(index);
    }

    @Override
    public void onTabLongPress(int index) {
        showDeviceMenu(index);
    }

    @Override
    public void onAddDevice() {
        openDeviceEditor(null);
    }

    // ------------------------------------------------------------------ snackbar
    private void snack(String msg) {
        if (msg == null || msg.length() == 0) return;
        snack.animate().cancel();
        snack.setText(msg);
        snack.setAlpha(0f);
        snack.animate().alpha(1f).setDuration(160).start();
        if (snackHide != null) snack.removeCallbacks(snackHide);
        snackHide = new Runnable() {
            @Override
            public void run() {
                snack.animate().alpha(0f).setDuration(320).start();
            }
        };
        snack.postDelayed(snackHide, 2400);
    }

    // ------------------------------------------------------------------ device management
    private void openDeviceEditor(Device d) {
        editInFlight = true;
        Intent i = new Intent(this, DeviceEditActivity.class);
        if (d != null) i.putExtra(DeviceEditActivity.EXTRA_DEVICE_ID, d.id);
        startActivityForResult(i, REQ_EDIT_DEVICE);
    }

    private void addDemoDevice() {
        List<Device> list = new ArrayList<>(store.devices());
        Device d = new Device();
        d.name = "演示电视";
        d.demo = true;
        d.host = "demo";
        d.psk = "";
        list.add(d);
        store.saveDevices(list);
        store.setCurrentId(d.id);
        controller.reloadDevices();
        snack("已进入演示模式，所有按键均可体验");
    }

    private void deleteDevice(Device dev) {
        List<Device> list = new ArrayList<>(store.devices());
        Device target = null;
        for (Device x : list) {
            if (x.id.equals(dev.id)) {
                target = x;
                break;
            }
        }
        if (target != null) list.remove(target);
        store.saveDevices(list);
        if (dev.id.equals(store.currentId())) {
            store.setCurrentId(list.isEmpty() ? "" : list.get(0).id);
        }
        controller.reloadDevices();
        snack("已删除 " + dev.displayName());
        if (list.isEmpty()) showWelcomeSheet();
    }

    private void showWelcomeSheet() {
        if (welcomeShowing) return;
        welcomeShowing = true;
        LinearLayout body = Ui.col(this);
        body.addView(Ui.text(this, "把手机变成 BRAVIA 遥控器：开关机、方向键、音量频道、播放控制、常用应用一键直达，还能用手机键盘或语音在电视上打字。", 13.5f, Ui.SUB, false));
        body.addView(Ui.vspace(this, 14));
        TextView add = Ui.pillButton(this, "添加电视", true);
        body.addView(add);
        body.addView(Ui.vspace(this, 10));
        TextView demo = Ui.pillButton(this, "先体验演示模式", false);
        body.addView(demo);
        body.addView(Ui.vspace(this, 12));
        TextView tip = Ui.text(this, "电视需与手机连接同一 Wi-Fi，并在电视上开启「IP 控制」。", 12f, Ui.FAINT, false);
        tip.setGravity(Gravity.CENTER_HORIZONTAL);
        body.addView(tip);
        final Dialog d = Ui.sheet(this, "连接你的电视", "Sony BRAVIA · 局域网 IP 控制", body);
        d.setOnDismissListener(di -> welcomeShowing = false);
        add.setOnClickListener(v -> {
            d.dismiss();
            openDeviceEditor(null);
        });
        demo.setOnClickListener(v -> {
            d.dismiss();
            addDemoDevice();
        });
    }

    private void showDeviceMenu(int index) {
        if (index < 0 || index >= controller.devices().size()) return;
        final Device dev = controller.devices().get(index);
        LinearLayout body = Ui.col(this);
        LinearLayout edit = Ui.listRow(this, R.drawable.ic_edit, "编辑设备",
                dev.demo ? "演示电视（无需真实电视）" : dev.host, false);
        LinearLayout del = Ui.listRow(this, R.drawable.ic_delete, "删除设备",
                dev.demo ? "移除演示模式" : "从列表移除「" + dev.displayName() + "」", true);
        body.addView(edit);
        body.addView(Ui.vspace(this, 8));
        body.addView(del);
        final Dialog d = Ui.sheet(this, dev.displayName(),
                index == controller.currentIndex() ? "当前遥控的电视" : "存储的电视", body);
        edit.setOnClickListener(v -> {
            d.dismiss();
            openDeviceEditor(dev);
        });
        del.setOnClickListener(v -> {
            d.dismiss();
            deleteDevice(dev);
        });
    }

    // ------------------------------------------------------------------ theme / settings sheet
    private void showThemeDialog() {
        LinearLayout body = Ui.col(this);
        LinearLayout row = Ui.row(this);
        final FrameLayout[] sws = new FrameLayout[Theme.ALL.length];
        final TextView[] lbls = new TextView[Theme.ALL.length];
        final Runnable refresh = new Runnable() {
            @Override
            public void run() {
                int cur = store.themeIndex();
                for (int i = 0; i < Theme.ALL.length; i++) {
                    Theme t = Theme.ALL[i];
                    boolean sel = i == cur;
                    int size = Ui.dp(MainActivity.this, 50);
                    GradientDrawable g = Ui.gradient(t.cardTop, t.cardBottom, size / 2f);
                    g.setStroke(Ui.dp(MainActivity.this, sel ? 2.5f : 1f), sel ? Ui.ACCENT : 0x40FFFFFF);
                    sws[i].setBackground(g);
                    lbls[i].setTextColor(sel ? Ui.TEXT : Ui.SUB);
                    lbls[i].setTypeface(Ui.tf(sel));
                }
            }
        };
        for (int i = 0; i < Theme.ALL.length; i++) {
            final int idx = i;
            final Theme t = Theme.ALL[i];
            LinearLayout cell = Ui.col(this);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            FrameLayout sw = new FrameLayout(this);
            int size = Ui.dp(this, 50);
            sws[i] = sw;
            View inner = new View(this);
            int isz = Ui.dp(this, 22);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(isz, isz, Gravity.CENTER);
            inner.setLayoutParams(ilp);
            inner.setBackground(Ui.gradient(t.btnTop, t.btnBottom, isz / 2f));
            sw.addView(inner);
            cell.addView(sw, new LinearLayout.LayoutParams(size, size));
            TextView lbl = Ui.text(this, t.label, 11.5f, Ui.SUB, false);
            lbl.setPadding(0, Ui.dp(this, 6), 0, 0);
            lbls[i] = lbl;
            cell.addView(lbl);
            int p = Ui.dp(this, 6);
            cell.setPadding(0, p, 0, p);
            cell.setBackground(Ui.ripple(Ui.round(0x00000000, Ui.dp(this, 14))));
            cell.setClickable(true);
            cell.setOnClickListener(v -> {
                store.setThemeIndex(idx);
                view.setTheme(Theme.get(idx));
                refresh.run();
            });
            row.addView(cell);
        }
        refresh.run();
        body.addView(row);
        body.addView(Ui.vspace(this, 14));

        addSwitchRow(body, "震动反馈", "按键时给出轻微触感", store.haptics(), checked -> {
            store.setHaptics(checked);
            view.setHapticsEnabled(checked);
        });
        addSwitchRow(body, "播放控制栏", "播放 / 暂停、快进快退与进度拖动条", store.showMedia(), checked -> {
            store.setShowMedia(checked);
            view.setShowMedia(checked);
        });
        addSwitchRow(body, "底部工具栏", "更多按键、键盘、语音、输入源与外观入口；关闭后顶部出现齿轮按钮可重新打开", store.showTools(), checked -> {
            store.setShowTools(checked);
            view.setShowTools(checked);
        });

        body.addView(Ui.vspace(this, 10));
        body.addView(Ui.divider(this));
        body.addView(Ui.vspace(this, 10));
        String ver = "0.0.2";
        try {
            String vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (vn != null && !vn.isEmpty()) ver = vn;
        } catch (Exception ignored) {
        }
        body.addView(Ui.text(this, "BRAVIA 遥控 " + ver + "\n通过局域网 IP 控制（IRCC-IP）连接 Sony BRAVIA 电视，无需红外发射器。", 12f, Ui.FAINT, false));
        Ui.sheet(this, "遥控器外观", "选择样式与显示内容，立即生效", body);
    }

    private void addSwitchRow(LinearLayout parent, String title, String sub, boolean checked, java.util.function.Consumer<Boolean> onChange) {
        LinearLayout row = Ui.row(this);
        row.setPadding(0, Ui.dp(this, 5), 0, Ui.dp(this, 5));
        LinearLayout col = Ui.col(this);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(Ui.text(this, title, 14.5f, Ui.TEXT, false));
        col.addView(Ui.text(this, sub, 12f, Ui.FAINT, false));
        row.addView(col);
        Switch sw = new Switch(this);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener((btn, isChecked) -> onChange.accept(isChecked));
        row.addView(sw);
        parent.addView(row);
    }

    // ------------------------------------------------------------------ more keys
    private void showMoreKeysDialog() {
        String[] labels = {"输入源", "电视", "字幕", "信息", "选项", "回看", "退出", "睡眠", "帮助", "红", "绿", "黄", "蓝", "停止", "上一曲", "下一曲"};
        final Key[] keys = {Key.INPUT, Key.TV, Key.SUBTITLE, Key.DISPLAY, Key.OPTIONS, Key.JUMP, Key.EXIT, Key.SLEEP, Key.HELP,
                Key.RED, Key.GREEN, Key.YELLOW, Key.BLUE, Key.STOP, Key.PREV, Key.NEXT};
        int[] colors = {Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT, Ui.TEXT,
                0xFFFF6B6B, 0xFF3DDC97, 0xFFFFD54F, 0xFF64B5F6, Ui.TEXT, Ui.TEXT, Ui.TEXT};

        LinearLayout body = Ui.col(this);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        final Dialog[] holder = new Dialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView b = Ui.gridButton(this, labels[i], colors[i], 13.5f);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / 4), GridLayout.spec(i % 4, 1f));
            lp.width = 0;
            lp.height = Ui.dp(this, 50);
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                controller.sendKey(keys[idx]);
                if (holder[0] != null) holder[0].dismiss();
            });
            grid.addView(b);
        }
        body.addView(grid);
        body.addView(Ui.vspace(this, 10));
        TextView keypad = Ui.pillButton(this, "打开数字键盘", false);
        body.addView(keypad);
        holder[0] = Ui.sheet(this, "更多按键", "电视遥控器上的附加功能键", body);
        keypad.setOnClickListener(v -> {
            holder[0].dismiss();
            showKeypadDialog();
        });
    }

    // ------------------------------------------------------------------ keypad
    private void showKeypadDialog() {
        final StringBuilder typed = new StringBuilder();
        LinearLayout body = Ui.col(this);
        final TextView display = Ui.text(this, "输入频道号，然后点「确定」", 13f, Ui.FAINT, false);
        display.setGravity(Gravity.CENTER_HORIZONTAL);
        display.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 10));
        body.addView(display);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        final Dialog[] holder = new Dialog[1];

        for (int n = 1; n <= 9; n++) {
            final int d = n;
            TextView b = keypadKey(grid, String.valueOf(n), Ui.dp(this, 24), Ui.TEXT);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec((n - 1) / 3), GridLayout.spec((n - 1) % 3, 1f));
            lp.width = 0;
            lp.height = Ui.dp(this, 54);
            lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                controller.sendKey(Key.digit(d));
                if (typed.length() < 4) typed.append(d);
                display.setTextColor(Ui.TEXT);
                display.setText("已输入：" + typed);
            });
            grid.addView(b);
        }
        // bottom row: 0 | 确定 | 删除
        TextView zero = keypadKey(grid, "0", Ui.dp(this, 24), Ui.TEXT);
        GridLayout.LayoutParams zlp = new GridLayout.LayoutParams(GridLayout.spec(3), GridLayout.spec(0, 1f));
        zlp.width = 0;
        zlp.height = Ui.dp(this, 54);
        zlp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
        zero.setLayoutParams(zlp);
        zero.setOnClickListener(v -> {
            controller.sendKey(Key.DIGIT0);
            if (typed.length() < 4) typed.append('0');
            display.setTextColor(Ui.TEXT);
            display.setText("已输入：" + typed);
        });
        grid.addView(zero);

        TextView ok = keypadKey(grid, "确定", Ui.dp(this, 17), Ui.ACCENT);
        GridLayout.LayoutParams olp = new GridLayout.LayoutParams(GridLayout.spec(3), GridLayout.spec(1, 1f));
        olp.width = 0;
        olp.height = Ui.dp(this, 54);
        olp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
        ok.setLayoutParams(olp);
        ok.setOnClickListener(v -> {
            controller.sendKey(Key.ENTER);
            if (holder[0] != null) holder[0].dismiss();
        });
        grid.addView(ok);

        TextView del = keypadKey(grid, "删除", Ui.dp(this, 15), Ui.SUB);
        GridLayout.LayoutParams dlp = new GridLayout.LayoutParams(GridLayout.spec(3), GridLayout.spec(2, 1f));
        dlp.width = 0;
        dlp.height = Ui.dp(this, 54);
        dlp.setMargins(Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5), Ui.dp(this, 5));
        del.setLayoutParams(dlp);
        del.setOnClickListener(v -> {
            if (typed.length() > 0) {
                typed.deleteCharAt(typed.length() - 1);
                display.setTextColor(typed.length() == 0 ? Ui.FAINT : Ui.TEXT);
                display.setText(typed.length() == 0 ? "输入频道号，然后点「确定」" : "已输入：" + typed);
            }
        });
        grid.addView(del);

        body.addView(grid);
        holder[0] = Ui.sheet(this, "数字键盘", "可直接输入频道号或数字", body);
    }

    private TextView keypadKey(GridLayout parent, String label, int sizePx, int color) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizePx);
        b.setTypeface(Ui.tf(true));
        b.setGravity(Gravity.CENTER);
        b.setTextColor(color);
        b.setBackground(Ui.ripple(Ui.round(Ui.PANEL2, Ui.dp(this, 16))));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    // ------------------------------------------------------------------ text / voice input
    private void showTextDialog(boolean voiceFirst) {
        LinearLayout body = Ui.col(this);
        body.addView(Ui.text(this, "先在电视上选中输入框（例如搜索框），再在下面输入文字。点「发送到电视」后，文字会直接出现在电视里。", 12.5f, Ui.SUB, false));
        body.addView(Ui.vspace(this, 12));
        textInput = Ui.edit(this, "输入要发送到电视的文字…");
        textInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        body.addView(textInput);
        body.addView(Ui.vspace(this, 12));
        LinearLayout row = Ui.row(this);
        TextView send = Ui.pillButton(this, "发送到电视", true);
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        send.setLayoutParams(p1);
        TextView voice = Ui.pillButton(this, "语音输入", false);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p2.leftMargin = Ui.dp(this, 10);
        voice.setLayoutParams(p2);
        row.addView(send);
        row.addView(voice);
        body.addView(row);

        textDialog = Ui.sheet(this, "电视键盘", "用手机键盘或语音在电视上打字", body);
        send.setOnClickListener(v -> {
            String t = textInput.getText().toString().trim();
            if (t.length() == 0) {
                snack("请先输入要发送的文字");
                return;
            }
            controller.sendText(t);
        });
        voice.setOnClickListener(v -> startVoice());
        if (voiceFirst) {
            textInput.postDelayed(this::startVoice, 380);
        } else {
            textInput.postDelayed(() -> {
                if (textDialog == null || !textDialog.isShowing()) return;
                textInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(textInput, InputMethodManager.SHOW_IMPLICIT);
            }, 280);
            if (textDialog.getWindow() != null) {
                textDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        }
    }

    private void startVoice() {
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN");
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "说出要输入到电视的文字");
            startActivityForResult(i, REQ_VOICE);
        } catch (ActivityNotFoundException e) {
            snack("此手机没有可用的语音识别服务");
        } catch (Exception e) {
            snack("无法启动语音输入");
        }
    }

    // ------------------------------------------------------------------ inputs sheet
    private void showInputsDialog() {
        inputsBody = Ui.col(this);
        inputsDialog = Ui.sheet(this, "输入源", "切换电视的 HDMI 与电视信号", inputsBody);
        populateInputs();
        controller.refreshInputs();
    }

    private void populateInputs() {
        if (inputsBody == null) return;
        inputsBody.removeAllViews();
        List<TvClient.InputInfo> list = controller.inputs();
        if (list.isEmpty()) {
            inputsBody.addView(Ui.text(this, controller.connection() == RemoteView.CONN_ONLINE
                    ? "正在读取输入源…（部分机型不支持读取，可直接用下方快捷按键）"
                    : "未连接到电视，可直接尝试下方快捷按键", 12.5f, Ui.SUB, false));
            inputsBody.addView(Ui.vspace(this, 10));
        } else {
            for (final TvClient.InputInfo in : list) {
                LinearLayout r = Ui.listRow(this, R.drawable.ic_input, in.title, in.connected ? "已连接" : "未连接", false);
                r.setOnClickListener(v -> {
                    inputsDialog.dismiss();
                    controller.selectInput(in.uri);
                    snack("切换到 " + in.title);
                });
                inputsBody.addView(r);
                inputsBody.addView(Ui.vspace(this, 6));
            }
            inputsBody.addView(Ui.vspace(this, 6));
            TextView h = Ui.text(this, "快捷按键", 12.5f, Ui.FAINT, true);
            inputsBody.addView(h);
            inputsBody.addView(Ui.vspace(this, 6));
        }
        String[] labels = {"电视", "HDMI 1", "HDMI 2", "HDMI 3", "HDMI 4"};
        final Key[] keys = {Key.TV, Key.HDMI1, Key.HDMI2, Key.HDMI3, Key.HDMI4};
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView b = Ui.gridButton(this, labels[i], Ui.TEXT, 13.5f);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / 3), GridLayout.spec(i % 3, 1f));
            lp.width = 0;
            lp.height = Ui.dp(this, 48);
            lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            b.setLayoutParams(lp);
            b.setOnClickListener(v -> {
                inputsDialog.dismiss();
                controller.sendKey(keys[idx]);
            });
            grid.addView(b);
        }
        inputsBody.addView(grid);
    }

    // ------------------------------------------------------------------ apps sheet
    private void showAppsDialog(int slot) {
        appsSlot = slot;
        appsBody = Ui.col(this);
        appsDialog = Ui.sheet(this, "常用应用", "选择要放到第 " + (slot + 1) + " 个快捷位的应用", appsBody);
        populateApps();
        controller.refreshApplications();
    }

    private void populateApps() {
        if (appsBody == null) return;
        appsBody.removeAllViews();
        List<TvClient.AppInfo> list = controller.apps();
        if (list.isEmpty()) {
            boolean online = controller.connection() == RemoteView.CONN_ONLINE;
            if (online) controller.refreshApplications();
            appsBody.addView(Ui.text(this, online ? "正在读取电视上的应用…" : "未连接到电视，无法读取应用列表", 13f, Ui.SUB, false));
            appsBody.addView(Ui.vspace(this, 8));
        } else {
            LinearLayout listCol = Ui.col(this);
            for (final TvClient.AppInfo a : list) {
                LinearLayout row = Ui.row(this);
                int p = Ui.dp(this, 9);
                row.setPadding(p, p, p, p);
                row.setBackground(Ui.ripple(Ui.round(Ui.PANEL2, Ui.dp(this, 14))));
                row.setClickable(true);
                AppBrands.Brand br = AppBrands.forApp(a.title, a.uri);
                String glyph = br.glyph;
                if (glyph.length() > 2) glyph = glyph.substring(0, 1);
                TextView circle = Ui.text(this, glyph, glyph.length() >= 2 ? 12f : 15f, br.fg, true);
                circle.setGravity(Gravity.CENTER);
                circle.setBackground(Ui.circle(br.bg));
                int csz = Ui.dp(this, 34);
                row.addView(circle, new LinearLayout.LayoutParams(csz, csz));
                TextView tt = Ui.text(this, a.title, 14.5f, Ui.TEXT, false);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tlp.leftMargin = Ui.dp(this, 12);
                tt.setLayoutParams(tlp);
                tt.setSingleLine(true);
                tt.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.addView(tt);
                row.setOnClickListener(v -> {
                    controller.setSlot(appsSlot, a);
                    appsDialog.dismiss();
                    snack("已更新快捷位：" + a.title);
                });
                listCol.addView(row);
                listCol.addView(Ui.vspace(this, 6));
            }
            appsBody.addView(Ui.scrollWrap(this, listCol, 400));
        }
        Device cur = controller.current();
        if (cur != null && appsSlot < cur.slots.size()) {
            appsBody.addView(Ui.vspace(this, 10));
            LinearLayout clear = Ui.listRow(this, R.drawable.ic_delete, "清空这个快捷位", "移除第 " + (appsSlot + 1) + " 个快捷方式", true);
            clear.setOnClickListener(v -> {
                controller.setSlot(appsSlot, null);
                appsDialog.dismiss();
                snack("已清空快捷位");
            });
            appsBody.addView(clear);
        }
    }

    // ------------------------------------------------------------------ results
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EDIT_DEVICE) {
            editInFlight = false;
            controller.reloadDevices();
            if (controller.devices().isEmpty()) showWelcomeSheet();
            return;
        }
        if (requestCode == REQ_VOICE) {
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> res = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (res != null && !res.isEmpty()) {
                    String txt = res.get(0) == null ? "" : res.get(0).trim();
                    if (txt.length() > 0) {
                        if (textInput != null) textInput.setText(txt);
                        controller.sendText(txt);
                    }
                }
            }
        }
    }
}
