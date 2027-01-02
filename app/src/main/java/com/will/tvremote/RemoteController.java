package com.will.tvremote;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.will.tvremote.core.BraviaException;
import com.will.tvremote.core.DemoClient;
import com.will.tvremote.core.Key;
import com.will.tvremote.core.SonyBraviaClient;
import com.will.tvremote.core.TvClient;
import com.will.tvremote.data.DeviceStore;
import com.will.tvremote.model.Device;
import com.will.tvremote.ui.RemoteView;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Glue between the UI and a TvClient: owns connection state, caches, polling and
 * runs every network call on a background thread, delivering results on the main thread.
 */
public class RemoteController {
    public interface Callback {
        void onConnection(int state, String message);

        void onPower(int powerState);

        void onVolume(int volume, int max, boolean mute);

        void onSlotsOrDevicesChanged();

        void onToast(String message);

        void onTextSent(boolean ok, String message);
    }

    private static final String[] PREFERRED = {"youtube", "netflix", "bilibili", "哔哩", "奇异果", "爱奇艺", "iqiyi",
            "极光", "腾讯", "酷喵", "优酷", "芒果", "prime", "disney", "hbo", "华数"};

    private final App app;
    private final DeviceStore store;
    private final Callback cb;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private final List<Device> devices = new ArrayList<>();
    private int currentIndex = 0;
    private volatile Device current;
    private volatile TvClient client;
    private volatile Map<String, String> remoteInfo = Collections.emptyMap();
    private volatile List<TvClient.AppInfo> apps = Collections.emptyList();
    private volatile List<TvClient.InputInfo> inputs = Collections.emptyList();

    private int conn = RemoteView.CONN_OFFLINE;
    private int power = RemoteView.POWER_UNKNOWN;
    private int volume = -1, volumeMax = 100;
    private boolean mute = false;
    private boolean resumed = false;

    private final Map<String, Bitmap> iconCache = new HashMap<>();
    private final Set<String> iconPending = new HashSet<>();
    private boolean hasSlotsHint = false;

    private Runnable volumeRefreshRunnable;

    public RemoteController(App app, Callback cb) {
        this.app = app;
        this.store = app.store;
        this.cb = cb;
    }

    // ------------------------------------------------------------------ devices
    public void load() {
        devices.clear();
        devices.addAll(store.devices());
        currentIndex = 0;
        String cid = store.currentId();
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i).id.equals(cid)) currentIndex = i;
        }
        if (devices.isEmpty()) {
            current = null;
            cb.onSlotsOrDevicesChanged();
            return;
        }
        current = devices.get(currentIndex);
        cb.onSlotsOrDevicesChanged();
        connect();
    }

    public List<Device> devices() {
        return devices;
    }

    public int currentIndex() {
        return currentIndex;
    }

    public Device current() {
        return current;
    }

    public int connection() {
        return conn;
    }

    public int power() {
        return power;
    }

    public List<TvClient.AppInfo> apps() {
        return apps;
    }

    public List<TvClient.InputInfo> inputs() {
        return inputs;
    }

    public void selectDevice(int index) {
        if (index < 0 || index >= devices.size() || index == currentIndex) return;
        currentIndex = index;
        current = devices.get(index);
        store.setCurrentId(current.id);
        resetState();
        cb.onSlotsOrDevicesChanged();
        connect();
    }

    /** Called after DeviceEditActivity saved / deleted a device. */
    public void reloadDevices() {
        devices.clear();
        devices.addAll(store.devices());
        String cid = store.currentId();
        currentIndex = 0;
        for (int i = 0; i < devices.size(); i++) {
            if (devices.get(i).id.equals(cid)) currentIndex = i;
        }
        if (devices.isEmpty()) {
            current = null;
            client = null;
            cb.onSlotsOrDevicesChanged();
            return;
        }
        current = devices.get(currentIndex);
        resetState();
        cb.onSlotsOrDevicesChanged();
        connect();
    }

    private void resetState() {
        power = RemoteView.POWER_UNKNOWN;
        volume = -1;
        volumeMax = 100;
        mute = false;
        apps = Collections.emptyList();
        inputs = Collections.emptyList();
        hasSlotsHint = false;
        cb.onPower(power);
        cb.onVolume(volume, volumeMax, mute);
    }

    private void persistDevices() {
        store.saveDevices(devices);
    }

    // ------------------------------------------------------------------ connection
    public void connect() {
        final Device dev = current;
        if (dev == null) return;
        final TvClient c = dev.demo ? new DemoClient() : new SonyBraviaClient(dev.host, dev.psk);
        client = c;
        remoteInfo = loadRemoteCache(dev);
        setConn(RemoteView.CONN_CONNECTING, null);

        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    TvClient.SystemInfo si = c.getSystemInfo();
                    final String ps = c.getPowerStatus();
                    // A TV in standby answers system/power queries but rejects audio queries with
                    // "40005 Display Is Turned off". Treat that as "online, volume unknown" instead
                    // of a failed connection so the power key can still wake the TV.
                    TvClient.VolumeInfo volTmp;
                    try {
                        volTmp = c.getVolume();
                    } catch (Exception ignored) {
                        volTmp = null;
                    }
                    final TvClient.VolumeInfo vi = volTmp;
                    saveSystemCache(dev, si);
                    Map<String, String> ri = null;
                    try {
                        ri = c.getRemoteControllerInfo();
                    } catch (Exception ignored) {
                    }
                    final Map<String, String> fri = ri;
                    List<TvClient.AppInfo> fa = null;
                    try {
                        fa = c.getApps();
                    } catch (Exception ignored) {
                    }
                    List<TvClient.InputInfo> fi = null;
                    try {
                        fi = c.getInputs();
                    } catch (Exception ignored) {
                    }
                    final List<TvClient.AppInfo> fapps = fa;
                    final List<TvClient.InputInfo> finputs = fi;
                    final TvClient.SystemInfo fsi = si;

                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            if (fri != null && !fri.isEmpty()) {
                                remoteInfo = fri;
                                saveRemoteCache(dev, fri);
                            }
                            if (fapps != null) {
                                apps = fapps;
                                if (dev.slots.isEmpty()) autoFillSlots(dev, fapps);
                            }
                            if (finputs != null) inputs = finputs;
                            if (vi != null) {
                                volume = vi.volume;
                                volumeMax = vi.max <= 0 ? 100 : vi.max;
                                mute = vi.mute;
                            } else {
                                volume = -1;
                                volumeMax = 100;
                                mute = false;
                            }
                            cb.onVolume(volume, volumeMax, mute);
                            power = parsePower(ps);
                            cb.onPower(power);
                            boolean changed = false;
                            if (!dev.demo && fsi.mac != null && fsi.mac.length() >= 12 && !fsi.mac.equalsIgnoreCase(dev.mac)) {
                                dev.mac = fsi.mac;
                                changed = true;
                            }
                            if (changed) persistDevices();
                            ensureIcons(dev);
                            setConn(RemoteView.CONN_ONLINE, null);
                            cb.onSlotsOrDevicesChanged();
                            startPolling();
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            ensureIcons(dev);
                            setConn(RemoteView.CONN_OFFLINE, SonyBraviaClient.friendlyMessage(e));
                        }
                    });
                }
            }
        });
    }

    private void setConn(int state, String msg) {
        conn = state;
        cb.onConnection(state, msg);
    }

    public void onResume() {
        resumed = true;
        if (current == null) return;
        if (conn == RemoteView.CONN_OFFLINE || client == null) {
            connect();
        } else {
            refreshVolume();
            startPolling();
        }
    }

    public void onPause() {
        resumed = false;
        main.removeCallbacks(pollTask);
        if (volumeRefreshRunnable != null) main.removeCallbacks(volumeRefreshRunnable);
    }

    public void destroy() {
        resumed = false;
        main.removeCallbacksAndMessages(null);
        exec.shutdownNow();
    }

    private static int parsePower(String status) {
        if (status == null) return RemoteView.POWER_UNKNOWN;
        String s = status.toUpperCase();
        if (s.equals("ACTIVE")) return RemoteView.POWER_ACTIVE;
        if (s.equals("STANDBY")) return RemoteView.POWER_STANDBY;
        return RemoteView.POWER_UNKNOWN;
    }

    // ------------------------------------------------------------------ polling
    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            final Device dev = current;
            final TvClient c = client;
            if (!resumed || dev == null || c == null || conn != RemoteView.CONN_ONLINE) return;
            exec.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        final String st = c.getPowerStatus();
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (dev != current) return;
                                int p = parsePower(st);
                                if (p != power) {
                                    power = p;
                                    cb.onPower(power);
                                    if (p == RemoteView.POWER_ACTIVE) refreshVolume();
                                }
                            }
                        });
                    } catch (Exception e) {
                        main.post(new Runnable() {
                            @Override
                            public void run() {
                                if (dev != current || conn != RemoteView.CONN_ONLINE) return;
                                setConn(RemoteView.CONN_OFFLINE, null);
                            }
                        });
                    }
                }
            });
            main.postDelayed(this, 5000);
        }
    };

    private void startPolling() {
        main.removeCallbacks(pollTask);
        if (resumed) main.postDelayed(pollTask, 5000);
    }

    // ------------------------------------------------------------------ volume
    public void volumeStep(int dir) {
        int max = volumeMax <= 0 ? 100 : volumeMax;
        if (volume >= 0) {
            volume = Math.max(0, Math.min(max, volume + dir));
            cb.onVolume(volume, max, mute);
        }
        sendKey(dir > 0 ? Key.VOL_UP : Key.VOL_DOWN);
        scheduleVolumeRefresh();
    }

    public void toggleMute() {
        if (conn != RemoteView.CONN_ONLINE) {
            cb.onToast("尚未连接到电视");
            return;
        }
        mute = !mute;
        cb.onVolume(volume < 0 ? 0 : volume, volumeMax <= 0 ? 100 : volumeMax, mute);
        sendKey(Key.MUTE);
        scheduleVolumeRefresh();
    }

    private void scheduleVolumeRefresh() {
        if (volumeRefreshRunnable != null) main.removeCallbacks(volumeRefreshRunnable);
        volumeRefreshRunnable = new Runnable() {
            @Override
            public void run() {
                refreshVolume();
            }
        };
        main.postDelayed(volumeRefreshRunnable, 750);
    }

    public void refreshVolume() {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null) return;
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final TvClient.VolumeInfo v = c.getVolume();
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            volume = v.volume;
                            volumeMax = v.max <= 0 ? 100 : v.max;
                            mute = v.mute;
                            cb.onVolume(volume, volumeMax, mute);
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    // ------------------------------------------------------------------ keys
    public void sendKey(final Key key) {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null) return;
        if (conn == RemoteView.CONN_OFFLINE) {
            cb.onToast("尚未连接到电视");
            return;
        }
        final String code = key.code(remoteInfo);
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    c.sendIrcc(code);
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            cb.onToast("发送失败：" + SonyBraviaClient.friendlyMessage(e));
                        }
                    });
                }
            }
        });
    }

    public void togglePower() {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null) return;
        if (conn == RemoteView.CONN_OFFLINE) {
            connect();
            return;
        }
        final boolean wasActive = power == RemoteView.POWER_ACTIVE;
        if (wasActive) {
            power = RemoteView.POWER_STANDBY;
            cb.onPower(power);
        } else {
            cb.onToast("正在唤醒电视…");
        }
        exec.execute(new Runnable() {
            @Override
            public void run() {
                if (wasActive) {
                    boolean ok = false;
                    try {
                        ok = c.setPower(false);
                    } catch (Exception ignored) {
                    }
                    if (!ok) {
                        try {
                            c.sendIrcc(Key.POWER.code(remoteInfo));
                        } catch (Exception ignored) {
                        }
                    }
                    return;
                }
                if (dev.demo) {
                    try {
                        c.setPower(true);
                    } catch (Exception ignored) {
                    }
                    postPower(c, dev, RemoteView.POWER_ACTIVE, null);
                    return;
                }
                if (dev.mac != null && dev.mac.replaceAll("[^0-9A-Fa-f]", "").length() == 12) {
                    SonyBraviaClient.sendWakeOnLan(dev.mac, dev.host);
                }
                try {
                    c.sendIrcc(Key.POWER_ON.code(remoteInfo));
                } catch (Exception ignored) {
                }
                try {
                    c.setPower(true);
                } catch (Exception ignored) {
                }
                String st = null;
                for (int i = 0; i < 14; i++) {
                    SystemClock.sleep(900);
                    try {
                        st = c.getPowerStatus();
                    } catch (Exception e) {
                        st = null;
                    }
                    if ("ACTIVE".equalsIgnoreCase(st)) break;
                }
                int p = parsePower(st);
                postPower(c, dev, p == RemoteView.POWER_ACTIVE ? RemoteView.POWER_ACTIVE : RemoteView.POWER_STANDBY,
                        p == RemoteView.POWER_ACTIVE ? null : "未能唤醒电视：请在电视上开启「远程启动」，或确认已连接 Wi-Fi");
            }
        });
    }

    private void postPower(final TvClient c, final Device dev, final int p, final String toast) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (dev != current) return;
                power = p;
                cb.onPower(power);
                if (toast != null) cb.onToast(toast);
                if (p == RemoteView.POWER_ACTIVE) refreshVolume();
            }
        });
    }

    // ------------------------------------------------------------------ apps / inputs / text
    public void launchApp(final String uri) {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null || uri == null || uri.length() == 0) return;
        if (conn == RemoteView.CONN_OFFLINE) {
            cb.onToast("尚未连接到电视");
            return;
        }
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    c.launchApp(uri);
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            cb.onToast("无法打开应用：" + SonyBraviaClient.friendlyMessage(e));
                        }
                    });
                }
            }
        });
    }

    public void selectInput(final String uri) {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null || uri == null) return;
        if (conn == RemoteView.CONN_OFFLINE) {
            cb.onToast("尚未连接到电视");
            return;
        }
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    c.playContent(uri);
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            cb.onToast("切换输入源失败：" + SonyBraviaClient.friendlyMessage(e));
                        }
                    });
                }
            }
        });
    }

    public void sendText(final String text) {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null) {
            cb.onTextSent(false, "尚未连接到电视");
            return;
        }
        if (conn == RemoteView.CONN_OFFLINE) {
            cb.onTextSent(false, "尚未连接到电视");
            return;
        }
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    c.sendText(text);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev == current) cb.onTextSent(true, "已发送到电视");
                        }
                    });
                } catch (final Exception e) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev == current) cb.onTextSent(false, "发送失败：" + SonyBraviaClient.friendlyMessage(e));
                        }
                    });
                }
            }
        });
    }

    public void refreshApplications() {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null || conn != RemoteView.CONN_ONLINE) return;
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<TvClient.AppInfo> list = c.getApps();
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            apps = list;
                            cb.onSlotsOrDevicesChanged();
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    public void refreshInputs() {
        final Device dev = current;
        final TvClient c = client;
        if (dev == null || c == null || conn != RemoteView.CONN_ONLINE) return;
        exec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<TvClient.InputInfo> list = c.getInputs();
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            if (dev != current) return;
                            inputs = list;
                            cb.onSlotsOrDevicesChanged();
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    // ------------------------------------------------------------------ slots (quick launch tiles)
    public RemoteView.Slot[] slotViews() {
        RemoteView.Slot[] out = new RemoteView.Slot[4];
        Device d = current;
        for (int i = 0; i < 4; i++) out[i] = new RemoteView.Slot();
        if (d == null) return out;
        for (int i = 0; i < 4 && i < d.slots.size(); i++) {
            Device.Slot sl = d.slots.get(i);
            out[i].uri = sl.uri;
            out[i].title = sl.title;
            out[i].filled = sl.uri != null && sl.uri.length() > 0;
            if (out[i].filled && sl.iconUrl != null && sl.iconUrl.length() > 0) {
                out[i].icon = iconCache.get(iconKey(d, sl.iconUrl));
            }
        }
        return out;
    }

    public void launchSlot(int index) {
        Device d = current;
        if (d == null || index < 0 || index >= d.slots.size()) return;
        launchApp(d.slots.get(index).uri);
    }

    /** Replace (or clear when app == null) quick launch slot. index in [0..3]. */
    public void setSlot(int index, TvClient.AppInfo app) {
        Device d = current;
        if (d == null || index < 0 || index >= 4) return;
        if (app == null) {
            if (index < d.slots.size()) d.slots.remove(index);
        } else {
            Device.Slot ns = new Device.Slot(app.uri, app.title, app.iconUrl);
            if (index < d.slots.size()) d.slots.set(index, ns);
            else if (index == d.slots.size()) d.slots.add(ns);
        }
        persistDevices();
        ensureIcons(d);
        cb.onSlotsOrDevicesChanged();
    }

    private void autoFillSlots(Device d, List<TvClient.AppInfo> list) {
        List<TvClient.AppInfo> chosen = new ArrayList<>();
        for (String kw : PREFERRED) {
            for (TvClient.AppInfo a : list) {
                if (chosen.size() >= 4) break;
                if (chosen.contains(a)) continue;
                String t = (a.title + " " + a.uri).toLowerCase();
                if (t.contains(kw)) chosen.add(a);
            }
            if (chosen.size() >= 4) break;
        }
        for (TvClient.AppInfo a : list) {
            if (chosen.size() >= 4) break;
            if (!chosen.contains(a)) chosen.add(a);
        }
        d.slots.clear();
        for (TvClient.AppInfo a : chosen) d.slots.add(new Device.Slot(a.uri, a.title, a.iconUrl));
        persistDevices();
    }

    private static String iconKey(Device d, String url) {
        return d.id + "|" + url;
    }

    private void ensureIcons(final Device d) {
        for (Device.Slot s : d.slots) {
            if (s.iconUrl == null || s.iconUrl.length() == 0) continue;
            final String key = iconKey(d, s.iconUrl);
            if (iconCache.containsKey(key) || iconPending.contains(key)) continue;
            iconPending.add(key);
            final String url = s.iconUrl;
            app.io.execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap b = downloadBitmap(url);
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            iconPending.remove(key);
                            if (b != null) {
                                iconCache.put(key, b);
                                if (d == current) cb.onSlotsOrDevicesChanged();
                            }
                        }
                    });
                }
            });
        }
    }

    private static Bitmap downloadBitmap(String urlStr) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(urlStr);
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(4500);
            if (c.getResponseCode() != 200) return null;
            InputStream in = c.getInputStream();
            Bitmap b = BitmapFactory.decodeStream(in);
            in.close();
            if (b == null) return null;
            int max = Math.max(b.getWidth(), b.getHeight());
            if (max > 256) {
                float sc = 256f / max;
                Bitmap nb = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * sc), Math.round(b.getHeight() * sc), true);
                if (nb != b) b.recycle();
                b = nb;
            }
            b = stripWhiteBackdrop(b);
            return b;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /**
     * Removes a solid white/off-white backdrop from an app icon by flood-filling from the borders.
     * Only white regions connected to the edge become transparent, so white artwork enclosed by the
     * logo (e.g. a play triangle inside a red badge) is preserved.
     */
    private static Bitmap stripWhiteBackdrop(Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        int n = w * h;
        int[] px = new int[n];
        src.getPixels(px, 0, w, 0, 0, w, h);
        boolean[] bg = new boolean[n];
        int[] queue = new int[n];
        int head = 0, tail = 0;
        for (int x = 0; x < w; x++) {
            int t = x, b0 = (h - 1) * w + x;
            if (!bg[t] && isBackdrop(px[t])) { bg[t] = true; queue[tail++] = t; }
            if (!bg[b0] && isBackdrop(px[b0])) { bg[b0] = true; queue[tail++] = b0; }
        }
        for (int y = 0; y < h; y++) {
            int l = y * w, r = l + w - 1;
            if (!bg[l] && isBackdrop(px[l])) { bg[l] = true; queue[tail++] = l; }
            if (!bg[r] && isBackdrop(px[r])) { bg[r] = true; queue[tail++] = r; }
        }
        while (head < tail) {
            int p = queue[head++];
            int x = p % w, y = p / w;
            if (x > 0) { int q = p - 1; if (!bg[q] && isFringe(px[q])) { bg[q] = true; queue[tail++] = q; } }
            if (x < w - 1) { int q = p + 1; if (!bg[q] && isFringe(px[q])) { bg[q] = true; queue[tail++] = q; } }
            if (y > 0) { int q = p - w; if (!bg[q] && isFringe(px[q])) { bg[q] = true; queue[tail++] = q; } }
            if (y < h - 1) { int q = p + w; if (!bg[q] && isFringe(px[q])) { bg[q] = true; queue[tail++] = q; } }
        }
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (bg[i] && (px[i] >>> 24) != 0) {
                px[i] = px[i] & 0x00FFFFFF;
                any = true;
            }
        }
        if (!any) return src;
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
    }

    private static boolean isBackdrop(int c) {
        int a = (c >>> 24) & 0xFF;
        if (a < 24) return true; // already transparent
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int mn = Math.min(r, Math.min(g, b));
        int mx = Math.max(r, Math.max(g, b));
        return mn >= 225 && (mx - mn) <= 22;
    }

    /** Slightly looser rule used while spreading from the border, to swallow the pale anti-aliased halo of a white backdrop. */
    private static boolean isFringe(int c) {
        int a = (c >>> 24) & 0xFF;
        if (a < 24) return true;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int mn = Math.min(r, Math.min(g, b));
        int mx = Math.max(r, Math.max(g, b));
        return mn >= 190 && (mx - mn) <= 46;
    }

    // ------------------------------------------------------------------ key table cache
    private Map<String, String> loadRemoteCache(Device d) {
        Map<String, String> map = new HashMap<>();
        try {
            JSONObject cache = store.cache(d.id);
            JSONObject remote = cache.optJSONObject("remote");
            if (remote != null) {
                java.util.Iterator<String> it = remote.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    map.put(k, remote.optString(k, ""));
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    private void saveRemoteCache(Device d, Map<String, String> map) {
        try {
            JSONObject cache = store.cache(d.id);
            JSONObject remote = new JSONObject();
            for (Map.Entry<String, String> e : map.entrySet()) remote.put(e.getKey(), e.getValue());
            cache.put("remote", remote);
            store.putCache(d.id, cache);
        } catch (Exception ignored) {
        }
    }

    private void saveSystemCache(Device d, TvClient.SystemInfo si) {
        try {
            JSONObject cache = store.cache(d.id);
            cache.put("model", si.model == null ? "" : si.model);
            cache.put("mac", si.mac == null ? "" : si.mac);
            cache.put("sysName", si.name == null ? "" : si.name);
            store.putCache(d.id, cache);
        } catch (Exception ignored) {
        }
    }
}
