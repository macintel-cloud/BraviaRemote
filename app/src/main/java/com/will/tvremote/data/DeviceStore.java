package com.will.tvremote.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.will.tvremote.model.Device;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** SharedPreferences backed persistence for devices, caches and UI preferences. */
public class DeviceStore {
    private final SharedPreferences sp;

    public DeviceStore(Context c) {
        sp = c.getSharedPreferences("bravia_store", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ devices
    public List<Device> devices() {
        List<Device> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp.getString("devices", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(Device.fromJson(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void saveDevices(List<Device> list) {
        JSONArray arr = new JSONArray();
        for (Device d : list) arr.put(d.toJson());
        sp.edit().putString("devices", arr.toString()).apply();
    }

    public String currentId() {
        return sp.getString("current", "");
    }

    public void setCurrentId(String id) {
        sp.edit().putString("current", id == null ? "" : id).apply();
    }

    // ------------------------------------------------------------------ ui prefs
    public int themeIndex() {
        return sp.getInt("theme", 0);
    }

    public void setThemeIndex(int v) {
        sp.edit().putInt("theme", v).apply();
    }

    public boolean haptics() {
        return sp.getBoolean("haptics", true);
    }

    public void setHaptics(boolean v) {
        sp.edit().putBoolean("haptics", v).apply();
    }

    public boolean showMedia() {
        return sp.getBoolean("show_media", true);
    }

    public void setShowMedia(boolean v) {
        sp.edit().putBoolean("show_media", v).apply();
    }

    public boolean showTools() {
        return sp.getBoolean("show_tools", true);
    }

    public void setShowTools(boolean v) {
        sp.edit().putBoolean("show_tools", v).apply();
    }

    // ------------------------------------------------------------------ per device cache (model, mac, remote key table)
    public JSONObject cache(String deviceId) {
        try {
            return new JSONObject(sp.getString("cache_" + deviceId, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public void putCache(String deviceId, JSONObject obj) {
        sp.edit().putString("cache_" + deviceId, obj == null ? "{}" : obj.toString()).apply();
    }

    public void removeCache(String deviceId) {
        sp.edit().remove("cache_" + deviceId).apply();
    }
}
