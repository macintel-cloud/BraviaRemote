package com.will.tvremote.core;

import java.util.List;
import java.util.Map;

/** Transport abstraction for a controllable TV. All methods are blocking. */
public interface TvClient {
    String getPowerStatus() throws Exception;

    boolean setPower(boolean on) throws Exception;

    SystemInfo getSystemInfo() throws Exception;

    VolumeInfo getVolume() throws Exception;

    boolean setVolume(int volume) throws Exception;

    boolean setMute(boolean mute) throws Exception;

    Map<String, String> getRemoteControllerInfo() throws Exception;

    boolean sendIrcc(String code) throws Exception;

    List<AppInfo> getApps() throws Exception;

    boolean launchApp(String uri) throws Exception;

    List<InputInfo> getInputs() throws Exception;

    boolean playContent(String uri) throws Exception;

    boolean sendText(String text) throws Exception;

    final class SystemInfo {
        public final String model, name, mac, product;

        public SystemInfo(String model, String name, String mac, String product) {
            this.model = model;
            this.name = name;
            this.mac = mac;
            this.product = product;
        }
    }

    final class VolumeInfo {
        public final int volume, max, min;
        public final boolean mute;

        public VolumeInfo(int volume, int max, int min, boolean mute) {
            this.volume = volume;
            this.max = max;
            this.min = min;
            this.mute = mute;
        }
    }

    final class AppInfo {
        public final String uri, title, iconUrl;

        public AppInfo(String uri, String title, String iconUrl) {
            this.uri = uri;
            this.title = title;
            this.iconUrl = iconUrl;
        }
    }

    final class InputInfo {
        public final String uri, title;
        public final boolean connected;

        public InputInfo(String uri, String title, boolean connected) {
            this.uri = uri;
            this.title = title;
            this.connected = connected;
        }
    }
}
