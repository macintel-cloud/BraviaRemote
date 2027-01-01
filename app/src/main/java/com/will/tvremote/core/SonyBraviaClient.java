package com.will.tvremote.core;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sony BRAVIA IP control client (IRCC-IP + JSON-RPC REST API).
 * Pure Java: only depends on java.net and org.json so it can also be tested on a desktop JVM.
 */
public class SonyBraviaClient implements TvClient {
    public static final int DEFAULT_PORT = 80;

    private final String host;
    private final int port;
    private final String psk;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private int nextId = 1;

    public SonyBraviaClient(String host, String psk) {
        this(host, DEFAULT_PORT, psk, 3000, 4000);
    }

    public SonyBraviaClient(String host, int port, String psk, int connectTimeoutMs, int readTimeoutMs) {
        this.host = host == null ? "" : host.trim();
        this.port = port <= 0 ? DEFAULT_PORT : port;
        this.psk = psk == null ? "" : psk;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
    }

    // ------------------------------------------------------------------ transport

    private String baseUrl() {
        String h = host;
        if (h.contains(":") && !h.startsWith("[")) h = "[" + h + "]";
        return "http://" + h + (port == 80 ? "" : ":" + port);
    }

    private HttpURLConnection open(String path, String method) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(baseUrl() + "/sony/" + path).openConnection();
        c.setConnectTimeout(connectTimeoutMs);
        c.setReadTimeout(readTimeoutMs);
        c.setRequestMethod(method);
        c.setRequestProperty("X-Auth-PSK", psk);
        c.setUseCaches(false);
        c.setInstanceFollowRedirects(false);
        return c;
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        try {
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        } finally {
            try { in.close(); } catch (Exception ignored) { }
        }
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private static void mapNetworkError(IOException e) throws IOException {
        if (e instanceof BraviaException) throw e;
        if (e instanceof SocketTimeoutException) {
            throw new BraviaException(BraviaException.TIMEOUT, "连接电视超时", e);
        }
        if (e instanceof ConnectException || e instanceof NoRouteToHostException || e instanceof UnknownHostException) {
            throw new BraviaException(BraviaException.CONNECTION, "无法连接到电视", e);
        }
        throw new BraviaException(BraviaException.CONNECTION, e.getMessage() == null ? "网络错误" : e.getMessage(), e);
    }

    /** Execute a JSON-RPC call. Returns the full response object containing "result". */
    public JSONObject rpc(String service, String method, JSONArray params, String version) throws IOException {
        HttpURLConnection c = null;
        try {
            JSONObject req = new JSONObject();
            req.put("method", method);
            req.put("id", nextId++);
            req.put("params", params == null ? new JSONArray() : params);
            req.put("version", version == null ? "1.0" : version);

            c = open(service, "POST");
            byte[] body = req.toString().getBytes(StandardCharsets.UTF_8);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            c.setFixedLengthStreamingMode(body.length);
            OutputStream os = c.getOutputStream();
            os.write(body);
            os.flush();
            os.close();

            int code = c.getResponseCode();
            if (code == 403 || code == 401) {
                throw new BraviaException(BraviaException.AUTH, "预共享密钥不正确，或电视未开启 IP 控制");
            }
            if (code == 404) {
                throw new BraviaException(BraviaException.UNSUPPORTED, "电视不支持该接口");
            }
            if (code < 200 || code >= 300) {
                readAll(c.getErrorStream());
                throw new BraviaException(BraviaException.HTTP, "电视返回错误 (HTTP " + code + ")");
            }
            String text = readAll(c.getInputStream());
            JSONObject resp;
            try {
                resp = new JSONObject(text);
            } catch (Exception pe) {
                throw new BraviaException(BraviaException.BAD_RESPONSE, "电视返回了无法解析的数据");
            }
            if (resp.has("error")) {
                JSONArray err = resp.optJSONArray("error");
                int ec = err != null && err.length() > 0 ? err.optInt(0, -1) : -1;
                throw new BraviaException(BraviaException.TV, tvErrorText(ec));
            }
            return resp;
        } catch (IOException e) {
            mapNetworkError(e);
            return null; // unreachable
        } catch (Exception e) {
            throw new BraviaException(BraviaException.BAD_RESPONSE, "请求构造失败：" + e.getMessage());
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static String tvErrorText(int code) {
        switch (code) {
            case 3: return "电视不支持该操作 (错误 3)";
            case 5: return "电视当前状态无法执行该操作 (错误 5)";
            case 7: return "电视正忙，请稍后再试 (错误 7)";
            case 12: return "电视当前无法切换 (错误 12)";
            case 15: return "电视未开启该功能 (错误 15)";
            case 40005: return "电视拒绝访问该接口 (错误 40005)";
            default: return "电视拒绝了请求 (错误 " + code + ")";
        }
    }

    // ------------------------------------------------------------------ IRCC

    public static String irccEnvelope(String code) {
        return "<?xml version=\"1.0\"?>"
                + "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" "
                + "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">"
                + "<s:Body>"
                + "<u:X_SendIRCC xmlns:u=\"urn:schemas-sony-com:service:IRCC:1\">"
                + "<IRCCCode>" + code + "</IRCCCode>"
                + "</u:X_SendIRCC>"
                + "</s:Body>"
                + "</s:Envelope>";
    }

    @Override
    public boolean sendIrcc(String code) throws IOException {
        HttpURLConnection c = null;
        try {
            c = open("IRCC", "POST");
            byte[] body = irccEnvelope(code).getBytes(StandardCharsets.UTF_8);
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "text/xml; charset=UTF-8");
            c.setRequestProperty("SOAPACTION", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"");
            c.setFixedLengthStreamingMode(body.length);
            OutputStream os = c.getOutputStream();
            os.write(body);
            os.flush();
            os.close();

            int status = c.getResponseCode();
            String text = status >= 400 ? readAll(c.getErrorStream()) : readAll(c.getInputStream());
            if (status == 403 || status == 401) {
                throw new BraviaException(BraviaException.AUTH, "预共享密钥不正确，或电视未开启 IP 控制");
            }
            if (status < 200 || status >= 300) {
                throw new BraviaException(BraviaException.HTTP, "电视返回错误 (HTTP " + status + ")");
            }
            if (text.contains("Fault")) {
                throw new BraviaException(BraviaException.TV, "电视未接受该按键指令");
            }
            return true;
        } catch (IOException e) {
            mapNetworkError(e);
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ------------------------------------------------------------------ system

    @Override
    public SystemInfo getSystemInfo() throws Exception {
        JSONObject r = rpc("system", "getSystemInformation", new JSONArray(), "1.0");
        JSONObject o = firstResultObject(r);
        return new SystemInfo(o.optString("model", ""), o.optString("name", ""),
                o.optString("macAddr", ""), o.optString("product", ""));
    }

    @Override
    public String getPowerStatus() throws Exception {
        JSONObject r = rpc("system", "getPowerStatus", new JSONArray(), "1.0");
        JSONObject o = firstResultObject(r);
        return o.optString("status", "unknown").toUpperCase(java.util.Locale.US);
    }

    @Override
    public boolean setPower(boolean on) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("status", on);
        p.put(a);
        rpc("system", "setPowerStatus", p, "1.0");
        return true;
    }

    @Override
    public Map<String, String> getRemoteControllerInfo() throws Exception {
        JSONObject r = rpc("system", "getRemoteControllerInfo", new JSONArray(), "1.0");
        Map<String, String> map = new LinkedHashMap<>();
        JSONArray res = r.getJSONArray("result");
        Object listObj = res.opt(1);
        if (!(listObj instanceof JSONArray)) throw new BraviaException(BraviaException.BAD_RESPONSE, "遥控器按键表格式异常");
        JSONArray list = (JSONArray) listObj;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            String name = o.optString("name", "");
            String value = o.optString("value", "");
            if (name.length() > 0 && value.length() > 0) map.put(name, value);
        }
        return map;
    }

    // ------------------------------------------------------------------ audio

    @Override
    public VolumeInfo getVolume() throws Exception {
        JSONObject r = rpc("audio", "getVolumeInformation", new JSONArray(), "1.0");
        JSONArray res = r.getJSONArray("result");
        JSONObject pick = null;
        JSONArray list = res.optJSONArray(0);
        if (list != null) {
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null) continue;
                if (pick == null) pick = o;
                if ("speaker".equals(o.optString("target"))) { pick = o; break; }
            }
        }
        if (pick == null) pick = firstResultObject(r);
        return new VolumeInfo(pick.optInt("volume", 0), pick.optInt("maxVolume", 100),
                pick.optInt("minVolume", 0), pick.optBoolean("mute", false));
    }

    @Override
    public boolean setVolume(int volume) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("target", "speaker");
        a.put("volume", String.valueOf(volume));
        p.put(a);
        rpc("audio", "setAudioVolume", p, "1.0");
        return true;
    }

    @Override
    public boolean setMute(boolean mute) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("status", mute);
        p.put(a);
        rpc("audio", "setAudioMute", p, "1.0");
        return true;
    }

    // ------------------------------------------------------------------ apps & text

    @Override
    public List<AppInfo> getApps() throws Exception {
        JSONObject r = rpc("appControl", "getApplicationList", new JSONArray(), "1.0");
        JSONArray arr = r.getJSONArray("result").getJSONArray(0);
        List<AppInfo> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String uri = o.optString("uri", "");
            String title = o.optString("title", "");
            if (uri.length() == 0 || title.length() == 0 || !seen.add(uri)) continue;
            String icon = o.optString("icon", "");
            if (icon.startsWith("/")) icon = baseUrl() + icon;
            if (!icon.startsWith("http")) icon = "";
            out.add(new AppInfo(uri, title, icon));
        }
        return out;
    }

    @Override
    public boolean launchApp(String uri) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("uri", uri);
        p.put(a);
        rpc("appControl", "setActiveApp", p, "1.0");
        return true;
    }

    @Override
    public boolean sendText(String text) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("text", text);
        p.put(a);
        rpc("appControl", "setTextForm", p, "1.0");
        return true;
    }

    // ------------------------------------------------------------------ inputs

    @Override
    public List<InputInfo> getInputs() throws Exception {
        JSONObject r = rpc("avContent", "getCurrentExternalInputsStatus", new JSONArray(), "1.0");
        JSONArray arr = r.getJSONArray("result").getJSONArray(0);
        List<InputInfo> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String uri = o.optString("uri", "");
            String title = o.optString("title", "");
            if (uri.length() == 0) continue;
            if (title.length() == 0) title = uri;
            out.add(new InputInfo(uri, title, o.optBoolean("connection", false)));
        }
        return out;
    }

    @Override
    public boolean playContent(String uri) throws Exception {
        JSONArray p = new JSONArray();
        JSONObject a = new JSONObject();
        a.put("uri", uri);
        p.put(a);
        rpc("avContent", "setPlayContent", p, "1.0");
        return true;
    }

    private static JSONObject firstResultObject(JSONObject r) throws Exception {
        JSONArray res = r.getJSONArray("result");
        Object o = res.opt(0);
        if (o instanceof JSONObject) return (JSONObject) o;
        if (o instanceof JSONArray && ((JSONArray) o).length() > 0) {
            JSONObject inner = ((JSONArray) o).optJSONObject(0);
            if (inner != null) return inner;
        }
        throw new BraviaException(BraviaException.BAD_RESPONSE, "电视返回数据结构异常");
    }

    // ------------------------------------------------------------------ wake on lan

    /** Send a Wake-on-LAN magic packet to the broadcast domain of the TV. */
    public static void sendWakeOnLan(String mac, String hostIp) {
        if (mac == null) return;
        String hex = mac.replaceAll("[^0-9A-Fa-f]", "");
        if (hex.length() != 12) return;
        byte[] macBytes = new byte[6];
        for (int i = 0; i < 6; i++) macBytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        byte[] packet = new byte[102];
        for (int i = 0; i < 6; i++) packet[i] = (byte) 0xFF;
        for (int i = 1; i <= 16; i++) System.arraycopy(macBytes, 0, packet, i * 6, 6);

        String bcast = "255.255.255.255";
        if (hostIp != null && hostIp.matches("\\d+\\.\\d+\\.\\d+\\.\\d+")) {
            int dot = hostIp.lastIndexOf('.');
            bcast = hostIp.substring(0, dot + 1) + "255";
        }
        int[] ports = new int[]{9, 7};
        for (int port : ports) {
            DatagramSocket s = null;
            try {
                s = new DatagramSocket();
                s.setBroadcast(true);
                DatagramPacket p = new DatagramPacket(packet, packet.length, InetAddress.getByName(bcast), port);
                s.send(p);
            } catch (Exception ignored) {
            } finally {
                if (s != null) s.close();
            }
        }
    }

    // ------------------------------------------------------------------ errors

    public static String friendlyMessage(Throwable t) {
        if (t instanceof BraviaException) {
            String m = t.getMessage();
            if (BraviaException.CONNECTION.equals(((BraviaException) t).kind)) {
                return "无法连接电视：请确认手机与电视在同一 Wi-Fi，且电视已开机或已开启远程启动";
            }
            return m == null ? "操作失败" : m;
        }
        if (t instanceof SocketTimeoutException) return "连接电视超时";
        if (t instanceof ConnectException) return "无法连接电视：请检查 IP 地址与网络";
        return t.getMessage() == null ? "操作失败" : t.getMessage();
    }
}
