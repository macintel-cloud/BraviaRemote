package com.will.tvremote.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Simulated television used for the built-in demo mode (and manual UI testing). */
public class DemoClient implements TvClient {
    private boolean power = true;
    private int volume = 24;
    private boolean mute = false;
    private String lastText = "";

    @Override
    public synchronized String getPowerStatus() {
        sleep(30);
        return power ? "ACTIVE" : "STANDBY";
    }

    @Override
    public synchronized boolean setPower(boolean on) {
        sleep(40);
        power = on;
        return true;
    }

    @Override
    public TvClient.SystemInfo getSystemInfo() {
        sleep(30);
        return new TvClient.SystemInfo("KD-55X7000D", "演示电视", "00:11:22:33:44:55", "BRAVIA");
    }

    @Override
    public synchronized TvClient.VolumeInfo getVolume() {
        sleep(25);
        return new TvClient.VolumeInfo(volume, 100, 0, mute);
    }

    @Override
    public synchronized boolean setVolume(int v) {
        sleep(25);
        volume = Math.max(0, Math.min(100, v));
        return true;
    }

    @Override
    public synchronized boolean setMute(boolean m) {
        sleep(25);
        mute = m;
        return true;
    }

    @Override
    public Map<String, String> getRemoteControllerInfo() {
        sleep(40);
        Map<String, String> map = new LinkedHashMap<>();
        for (Key k : Key.values()) map.put(k.primaryName, k.defaultCode);
        return map;
    }

    @Override
    public synchronized boolean sendIrcc(String code) {
        sleep(25);
        if (!power) return true;
        if (Key.VOL_UP.defaultCode.equals(code)) volume = Math.min(100, volume + 1);
        else if (Key.VOL_DOWN.defaultCode.equals(code)) volume = Math.max(0, volume - 1);
        else if (Key.MUTE.defaultCode.equals(code)) mute = !mute;
        else if (Key.POWER.defaultCode.equals(code)) power = false;
        return true;
    }

    @Override
    public List<TvClient.AppInfo> getApps() {
        sleep(80);
        List<TvClient.AppInfo> list = new ArrayList<>();
        list.add(new TvClient.AppInfo("demo://app/youtube", "YouTube", null));
        list.add(new TvClient.AppInfo("demo://app/netflix", "Netflix", null));
        list.add(new TvClient.AppInfo("demo://app/bilibili", "哔哩哔哩", null));
        list.add(new TvClient.AppInfo("demo://app/iqiyi", "爱奇艺", null));
        list.add(new TvClient.AppInfo("demo://app/tencent", "腾讯视频", null));
        list.add(new TvClient.AppInfo("demo://app/youku", "优酷", null));
        list.add(new TvClient.AppInfo("demo://app/mango", "芒果TV", null));
        list.add(new TvClient.AppInfo("demo://app/prime", "Prime Video", null));
        return list;
    }

    @Override
    public boolean launchApp(String uri) {
        sleep(60);
        return true;
    }

    @Override
    public List<TvClient.InputInfo> getInputs() {
        sleep(40);
        List<TvClient.InputInfo> list = new ArrayList<>();
        list.add(new TvClient.InputInfo("extInput:hdmi?port=1", "HDMI 1", true));
        list.add(new TvClient.InputInfo("extInput:hdmi?port=2", "HDMI 2", false));
        list.add(new TvClient.InputInfo("extInput:hdmi?port=3", "HDMI 3", false));
        list.add(new TvClient.InputInfo("extInput:hdmi?port=4", "HDMI 4", false));
        list.add(new TvClient.InputInfo("tv:dvbt", "数字电视", true));
        return list;
    }

    @Override
    public boolean playContent(String uri) {
        sleep(50);
        return true;
    }

    @Override
    public synchronized boolean sendText(String text) {
        sleep(50);
        lastText = text;
        return true;
    }

    public synchronized String lastText() {
        return lastText;
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }
}
