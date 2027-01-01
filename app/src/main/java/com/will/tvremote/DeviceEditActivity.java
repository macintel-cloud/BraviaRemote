package com.will.tvremote;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.will.tvremote.core.BraviaException;
import com.will.tvremote.core.SonyBraviaClient;
import com.will.tvremote.core.SsdpDiscovery;
import com.will.tvremote.core.TvClient;
import com.will.tvremote.data.DeviceStore;
import com.will.tvremote.model.Device;
import com.will.tvremote.ui.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Add / edit a television: SSDP scan, manual host + PSK, connection test, save. */
public class DeviceEditActivity extends Activity {
    public static final String EXTRA_DEVICE_ID = "deviceId";

    private App app;
    private DeviceStore store;
    private Device editing;
    private final Handler main = new Handler(Looper.getMainLooper());

    private EditText nameEdit, ipEdit, pskEdit, macEdit;
    private TextView scanStatus, scanResultsWrapStatus, testResult, titleView;
    private LinearLayout scanResults;
    private TextView scanButton, testButton, saveButton, deleteButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        app = (App) getApplication();
        store = app.store;
        String editId = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_DEVICE_ID);
        if (editId != null && editId.length() > 0) {
            for (Device d : store.devices()) {
                if (d.id.equals(editId)) {
                    editing = d;
                    break;
                }
            }
        }
        buildUi();
        if (editing != null) prefill();
    }

    private void buildUi() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xFF000000);
        page.setFitsSystemWindows(true);

        // header
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        ImageView back = new ImageView(this);
        int bs = Ui.dp(this, 42);
        back.setLayoutParams(new LinearLayout.LayoutParams(bs, bs));
        int bp = Ui.dp(this, 10);
        back.setPadding(bp, bp, bp, bp);
        back.setImageResource(R.drawable.ic_back);
        back.setColorFilter(Ui.TEXT);
        back.setBackground(Ui.ripple(Ui.circle(0x14FFFFFF)));
        back.setOnClickListener(v -> finish());
        header.addView(back);
        titleView = Ui.text(this, editing == null ? "添加电视" : "编辑设备", 19f, Ui.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(this, 6);
        titleView.setLayoutParams(tlp);
        header.addView(titleView);
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout content = Ui.col(this);
        int pad = Ui.dp(this, 20);
        content.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 32));

        // ---------------- auto discovery card
        content.addView(sectionTitle("自动发现"));
        content.addView(Ui.text(this, "确保手机与电视连接在同一个 Wi-Fi，然后扫描局域网中的 BRAVIA 电视。", 12.5f, Ui.SUB, false));
        content.addView(Ui.vspace(this, 10));
        scanButton = Ui.pillButton(this, "扫描局域网中的电视", false);
        content.addView(scanButton);
        content.addView(Ui.vspace(this, 8));
        scanStatus = Ui.text(this, "", 12.5f, Ui.FAINT, false);
        scanStatus.setVisibility(View.GONE);
        content.addView(scanStatus);
        scanResults = Ui.col(this);
        content.addView(scanResults);
        content.addView(Ui.vspace(this, 22));

        // ---------------- parameters
        content.addView(sectionTitle("连接参数"));
        content.addView(fieldLabel("名称"));
        nameEdit = Ui.edit(this, "例如：客厅电视");
        content.addView(nameEdit);
        content.addView(Ui.vspace(this, 14));

        content.addView(fieldLabel("IP 地址"));
        ipEdit = Ui.edit(this, "例如：192.168.2.5");
        ipEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        content.addView(ipEdit);
        content.addView(Ui.vspace(this, 14));

        content.addView(fieldLabel("预共享密钥（PSK）"));
        pskEdit = Ui.edit(this, "在电视「IP 控制」设置中填写的密钥");
        pskEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        pskEdit.setTypeface(Typeface.MONOSPACE);
        content.addView(pskEdit);
        content.addView(Ui.vspace(this, 14));

        content.addView(fieldLabel("MAC 地址（可选，用于 Wake-on-LAN 开机）"));
        macEdit = Ui.edit(this, "例如：00:11:22:33:44:55，连接后会自动获取");
        macEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        content.addView(macEdit);
        content.addView(Ui.vspace(this, 18));

        testButton = Ui.pillButton(this, "测试连接", false);
        content.addView(testButton);
        content.addView(Ui.vspace(this, 8));
        testResult = Ui.text(this, "", 13f, Ui.SUB, false);
        testResult.setVisibility(View.GONE);
        content.addView(testResult);
        content.addView(Ui.vspace(this, 20));

        saveButton = Ui.pillButton(this, editing == null ? "保存并开始使用" : "保存修改", true);
        content.addView(saveButton);

        if (editing != null) {
            content.addView(Ui.vspace(this, 12));
            deleteButton = Ui.pillButton(this, "删除设备", false);
            deleteButton.setTextColor(0xFFFF8A8A);
            content.addView(deleteButton);
        }

        content.addView(Ui.vspace(this, 26));

        // ---------------- help card
        LinearLayout help = Ui.col(this);
        int hp = Ui.dp(this, 16);
        help.setPadding(hp, hp, hp, hp);
        help.setBackground(Ui.roundStroke(0xFF14171B, Ui.dp(this, 18), 0xFF262B32, Ui.dp(this, 1)));
        help.addView(Ui.text(this, "在电视上开启 IP 控制", 14f, Ui.TEXT, true));
        help.addView(Ui.vspace(this, 8));
        TextView steps = Ui.text(this,
                "1. 遥控器按「主菜单」→ 设置 → 网络 → 家庭网络设置 → IP 控制\n"
                        + "2. 将「认证」设为「普通和预共享密钥」\n"
                        + "3. 设置一个「预共享密钥」（如 1234），并记住它\n"
                        + "4. 在同一菜单把「远程启动」设为「开」，待机时也能用本应用开机\n"
                        + "5. 在电视网络设置中查看 IP 地址（一般形如 192.168.2.x）\n\n"
                        + "若电视弹出是否允许连接的提示，请选择「允许」。不同型号菜单名称可能略有差异。",
                12.5f, Ui.SUB, false);
        steps.setLineSpacing(Ui.dp(this, 4), 1f);
        help.addView(steps);
        content.addView(help);

        scroll.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(page);

        scanButton.setOnClickListener(v -> doScan());
        testButton.setOnClickListener(v -> doTest());
        saveButton.setOnClickListener(v -> doSave());
        if (deleteButton != null) deleteButton.setOnClickListener(v -> doDelete());
    }

    private TextView sectionTitle(String s) {
        TextView t = Ui.text(this, s, 15.5f, Ui.TEXT, true);
        t.setPadding(0, 0, 0, Ui.dp(this, 8));
        return t;
    }

    private TextView fieldLabel(String s) {
        TextView t = Ui.text(this, s, 12.5f, Ui.SUB, false);
        t.setPadding(0, 0, 0, Ui.dp(this, 6));
        return t;
    }

    private void prefill() {
        nameEdit.setText(editing.name);
        ipEdit.setText(editing.host);
        pskEdit.setText(editing.psk);
        macEdit.setText(editing.mac);
        titleView.setText("编辑设备");
    }

    // ------------------------------------------------------------------ scan
    private void doScan() {
        scanButton.setEnabled(false);
        scanButton.setAlpha(0.6f);
        scanStatus.setVisibility(View.VISIBLE);
        scanStatus.setTextColor(Ui.SUB);
        scanStatus.setText("正在扫描局域网中的 BRAVIA 电视…");
        scanResults.removeAllViews();
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                WifiManager.MulticastLock lock = null;
                try {
                    WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) {
                        lock = wm.createMulticastLock("bravia_ssdp");
                        lock.setReferenceCounted(false);
                        lock.acquire();
                    }
                } catch (Exception ignored) {
                }
                final List<SsdpDiscovery.Found> found;
                try {
                    found = SsdpDiscovery.search(3600);
                } catch (Exception e) {
                    main.post(() -> scanDone(new ArrayList<>(), true));
                    return;
                } finally {
                    if (lock != null && lock.isHeld()) {
                        try {
                            lock.release();
                        } catch (Exception ignored) {
                        }
                    }
                }
                main.post(() -> scanDone(found, false));
            }
        });
    }

    private void scanDone(final List<SsdpDiscovery.Found> found, boolean error) {
        scanButton.setEnabled(true);
        scanButton.setAlpha(1f);
        scanResults.removeAllViews();
        if (error) {
            scanStatus.setTextColor(0xFFFF9C9C);
            scanStatus.setText("扫描失败，请重试或手动填写 IP 地址。");
            return;
        }
        if (found.isEmpty()) {
            scanStatus.setTextColor(0xFFE6C07B);
            scanStatus.setText("未发现电视。请确认手机与电视在同一 Wi-Fi（未开启 AP 隔离），或直接手动填写 IP。");
            return;
        }
        scanStatus.setTextColor(Ui.SUB);
        scanStatus.setText("发现 " + found.size() + " 台设备，点按即可填入：");
        scanResults.addView(Ui.vspace(this, 8));
        for (final SsdpDiscovery.Found f : found) {
            String name = SsdpDiscovery.friendlyName(f);
            LinearLayout row = Ui.listRow(this, R.drawable.ic_tv, f.host, name.length() > 0 ? name : "Sony BRAVIA（SSDP）", false);
            row.setOnClickListener(v -> {
                ipEdit.setText(f.host);
                if (name.length() > 0 && nameEdit.getText().toString().trim().length() == 0) {
                    nameEdit.setText(shortName(name));
                }
                scanStatus.setTextColor(Ui.SUB);
                scanStatus.setText("已选择 " + f.host + "，请填写电视上设置的预共享密钥，然后点「测试连接」。");
                pskEdit.requestFocus();
                showIme(pskEdit);
            });
            scanResults.addView(row);
            scanResults.addView(Ui.vspace(this, 6));
        }
    }

    private static String shortName(String name) {
        String n = name;
        if (n.toLowerCase(Locale.ROOT).startsWith("bravia")) n = n.substring(6).trim();
        while (n.startsWith("-")) n = n.substring(1).trim();
        if (n.length() > 16) n = n.substring(0, 16);
        return n.length() == 0 ? "BRAVIA" : n;
    }

    // ------------------------------------------------------------------ test connection
    private void doTest() {
        final String ip = ipEdit.getText().toString().trim();
        final String psk = pskEdit.getText().toString();
        if (ip.length() == 0) {
            showResult(false, "请先填写电视的 IP 地址。");
            return;
        }
        hideIme();
        testButton.setEnabled(false);
        testButton.setAlpha(0.6f);
        showResultNeutral("正在连接 " + ip + " …");
        app.io.execute(new Runnable() {
            @Override
            public void run() {
                final SonyBraviaClient c = new SonyBraviaClient(ip, psk);
                try {
                    TvClient.SystemInfo si = c.getSystemInfo();
                    String ps = c.getPowerStatus();
                    TvClient.VolumeInfo vi = c.getVolume();
                    int keys = 0;
                    try {
                        keys = c.getRemoteControllerInfo().size();
                    } catch (Exception ignored) {
                    }
                    final String model = si.model.length() > 0 ? si.model : (si.name.length() > 0 ? si.name : "BRAVIA");
                    String state = "ACTIVE".equalsIgnoreCase(ps) ? "开机中" : ("STANDBY".equalsIgnoreCase(ps) ? "待机" : "未知");
                    final String ok = "连接成功：" + model + " · 状态：" + state
                            + (vi.mute ? " · 已静音" : " · 音量 " + vi.volume + "/" + vi.max)
                            + (keys > 0 ? " · 已读取 " + keys + " 个按键" : "");
                    main.post(() -> {
                        testButton.setEnabled(true);
                        testButton.setAlpha(1f);
                        showResult(true, ok);
                        if (nameEdit.getText().toString().trim().length() == 0) {
                            nameEdit.setText(shortName(model));
                        }
                        if (si.mac != null && si.mac.length() >= 12 && macEdit.getText().toString().trim().length() == 0) {
                            macEdit.setText(si.mac);
                        }
                    });
                } catch (final Exception e) {
                    main.post(() -> {
                        testButton.setEnabled(true);
                        testButton.setAlpha(1f);
                        showResult(false, describe(e));
                    });
                }
            }
        });
    }

    private static String describe(Exception e) {
        if (e instanceof BraviaException) {
            BraviaException be = (BraviaException) e;
            if (BraviaException.AUTH.equals(be.kind)) {
                return "预共享密钥不正确（电视返回 403）。请核对电视「IP 控制」中设置的密钥，或确认认证方式为「普通和预共享密钥」。";
            }
            if (BraviaException.UNSUPPORTED.equals(be.kind)) {
                return "该地址可以访问，但不是 BRAVIA 的 IP 控制接口（404）。请确认填写的是电视的 IP。";
            }
            if (BraviaException.TIMEOUT.equals(be.kind)) {
                return "连接超时：请确认手机与电视在同一 Wi-Fi、IP 地址正确，且电视已开机或已开启「远程启动」。";
            }
            if (BraviaException.CONNECTION.equals(be.kind)) {
                return "无法连接到 " + "该地址：请确认 IP 地址正确、电视已开机，且与手机在同一局域网。";
            }
            if (BraviaException.TV.equals(be.kind)) {
                return "电视拒绝了请求：" + be.getMessage() + "。请确认已在电视上开启「IP 控制」。";
            }
            return be.getMessage() == null ? "连接失败" : be.getMessage();
        }
        String m = e.getMessage();
        return m == null ? "连接失败，请检查网络与参数" : "连接失败：" + m;
    }

    private void showResult(boolean ok, String msg) {
        testResult.setVisibility(View.VISIBLE);
        testResult.setTextColor(ok ? Ui.SUCCESS : 0xFFFF9C9C);
        testResult.setText(msg);
    }

    private void showResultNeutral(String msg) {
        testResult.setVisibility(View.VISIBLE);
        testResult.setTextColor(Ui.SUB);
        testResult.setText(msg);
    }

    // ------------------------------------------------------------------ save / delete
    private boolean looksLikeHost(String s) {
        if (s.length() == 0 || s.length() > 253) return false;
        if (s.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            for (String part : s.split("\\.")) {
                int v;
                try {
                    v = Integer.parseInt(part);
                } catch (Exception e) {
                    return false;
                }
                if (v < 0 || v > 255) return false;
            }
            return true;
        }
        return s.matches("[A-Za-z0-9][A-Za-z0-9.\\-]*");
    }

    private boolean looksLikeMac(String s) {
        if (s.length() == 0) return true;
        return s.replaceAll("[^0-9A-Fa-f]", "").length() == 12;
    }

    private void doSave() {
        String ip = ipEdit.getText().toString().trim();
        String psk = pskEdit.getText().toString().trim();
        String name = nameEdit.getText().toString().trim();
        String mac = macEdit.getText().toString().trim();
        if (!looksLikeHost(ip)) {
            showResult(false, "IP 地址格式不正确，请输入类似 192.168.2.5 的地址。");
            ipEdit.requestFocus();
            return;
        }
        if (psk.length() == 0) {
            showResult(false, "请填写预共享密钥（在电视「IP 控制」中设置的那个密钥）。");
            pskEdit.requestFocus();
            return;
        }
        if (!looksLikeMac(mac)) {
            showResult(false, "MAC 地址格式不正确，应为 00:11:22:33:44:55 这样的 12 位十六进制，或留空。");
            macEdit.requestFocus();
            return;
        }
        List<Device> list = new ArrayList<>(store.devices());
        Device target;
        if (editing != null) {
            target = null;
            for (Device d : list) {
                if (d.id.equals(editing.id)) {
                    target = d;
                    break;
                }
            }
            if (target == null) {
                target = editing;
                list.add(target);
            }
        } else {
            target = new Device();
            list.add(target);
        }
        target.demo = false;
        target.name = name.length() == 0 ? "BRAVIA" : name;
        target.host = ip;
        target.psk = psk;
        target.mac = mac;
        store.saveDevices(list);
        if (editing == null || editing.id.equals(store.currentId()) || !containsId(list, store.currentId())) {
            store.setCurrentId(target.id);
        }
        finish();
    }

    private static boolean containsId(List<Device> list, String id) {
        for (Device d : list) if (d.id.equals(id)) return true;
        return false;
    }

    private void doDelete() {
        if (editing == null) return;
        List<Device> list = new ArrayList<>(store.devices());
        Device target = null;
        for (Device d : list) {
            if (d.id.equals(editing.id)) {
                target = d;
                break;
            }
        }
        if (target != null) list.remove(target);
        store.saveDevices(list);
        if (editing.id.equals(store.currentId())) {
            store.setCurrentId(list.isEmpty() ? "" : list.get(0).id);
        }
        finish();
    }

    // ------------------------------------------------------------------ ime helpers
    private void showIme(View v) {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideIme() {
        View f = getCurrentFocus();
        if (f == null) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        f.clearFocus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
    }
}
