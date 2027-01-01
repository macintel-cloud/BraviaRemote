package com.will.tvremote.model;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A saved television. */
public class Device {
    public String id = UUID.randomUUID().toString();
    public String name = "";
    public String host = "";
    public String psk = "";
    public String mac = "";
    public boolean demo = false;
    public List<Slot> slots = new ArrayList<>();

    public static class Slot {
        public String uri = "";
        public String title = "";
        public String iconUrl = "";

        public Slot() {
        }

        public Slot(String uri, String title, String iconUrl) {
            this.uri = uri == null ? "" : uri;
            this.title = title == null ? "" : title;
            this.iconUrl = iconUrl == null ? "" : iconUrl;
        }
    }

    public String displayName() {
        if (name != null && name.length() > 0) return name;
        if (demo) return "演示电视";
        return host == null || host.length() == 0 ? "电视" : host;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name == null ? "" : name);
            o.put("host", host == null ? "" : host);
            o.put("psk", psk == null ? "" : psk);
            o.put("mac", mac == null ? "" : mac);
            o.put("demo", demo);
            JSONArray arr = new JSONArray();
            for (Slot s : slots) {
                JSONObject so = new JSONObject();
                so.put("uri", s.uri);
                so.put("title", s.title);
                so.put("iconUrl", s.iconUrl);
                arr.put(so);
            }
            o.put("slots", arr);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static Device fromJson(JSONObject o) {
        Device d = new Device();
        if (o == null) return d;
        String id = o.optString("id", "");
        if (id.length() > 0) d.id = id;
        d.name = o.optString("name", "");
        d.host = o.optString("host", "");
        d.psk = o.optString("psk", "");
        d.mac = o.optString("mac", "");
        d.demo = o.optBoolean("demo", false);
        JSONArray arr = o.optJSONArray("slots");
        if (arr != null) {
            for (int i = 0; i < arr.length() && d.slots.size() < 4; i++) {
                JSONObject so = arr.optJSONObject(i);
                if (so == null) continue;
                String uri = so.optString("uri", "");
                if (uri.length() == 0) continue;
                d.slots.add(new Slot(uri, so.optString("title", ""), so.optString("iconUrl", "")));
            }
        }
        return d;
    }
}
