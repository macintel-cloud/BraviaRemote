package com.will.tvremote.core;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Desktop protocol tests: runs SonyBraviaClient against a local mock BRAVIA HTTP server.
 * Not part of the APK.
 */
public class ProtocolTest {
    static int passed = 0, failed = 0;

    static void check(String name, boolean cond) {
        if (cond) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
        }
    }

    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(code, b.length);
        OutputStream os = ex.getResponseBody();
        os.write(b);
        os.close();
    }

    static final String PSK = "secret";

    public static void main(String[] args) throws Exception {
        final AtomicReference<String> powerStatus = new AtomicReference<>("active");
        final AtomicReference<String> lastIrccBody = new AtomicReference<>("");
        final AtomicReference<String> lastSoapAction = new AtomicReference<>("");
        final AtomicReference<String> lastRpcBody = new AtomicReference<>("");
        final AtomicInteger irccCount = new AtomicInteger();
        final AtomicReference<String> lastPath = new AtomicReference<>("");

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final int port = server.getAddress().getPort();
        server.createContext("/sony/", ex -> {
            String path = ex.getRequestURI().getPath();
            lastPath.set(path);
            String psk = ex.getRequestHeaders().getFirst("X-Auth-PSK");
            String body = read(ex.getRequestBody());
            if (!PSK.equals(psk)) {
                send(ex, 403, "Not Authorized");
                return;
            }
            if (path.endsWith("/IRCC")) {
                irccCount.incrementAndGet();
                lastIrccBody.set(body);
                lastSoapAction.set(ex.getRequestHeaders().getFirst("SOAPACTION"));
                send(ex, 200, "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><u:X_SendIRCCResponse xmlns:u=\"urn:schemas-sony-com:service:IRCC:1\"/></s:Body></s:Envelope>");
                return;
            }
            lastRpcBody.set(body);
            String method = "";
            try {
                method = new JSONObject(body).optString("method", "");
            } catch (Exception ignored) {
            }
            String resp = null;
            switch (method) {
                case "getSystemInformation":
                    resp = "{\"result\":[{\"product\":\"TV\",\"model\":\"KD-55X7000D\",\"name\":\"BRAVIA\",\"macAddr\":\"AC:9B:0A:11:22:33\"}],\"id\":1}";
                    break;
                case "getPowerStatus":
                    if ("ERROR".equals(powerStatus.get())) {
                        resp = "{\"error\":[5,\"Display Is Turned off\"],\"id\":1}";
                    } else {
                        resp = "{\"result\":[{\"status\":\"" + powerStatus.get() + "\"}],\"id\":1}";
                    }
                    break;
                case "setPowerStatus":
                    powerStatus.set(body.contains("\"status\":true") ? "active" : "standby");
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                case "getVolumeInformation":
                    resp = "{\"result\":[[{\"target\":\"headphone\",\"volume\":10,\"mute\":false,\"maxVolume\":100,\"minVolume\":0},{\"target\":\"speaker\",\"volume\":22,\"mute\":false,\"maxVolume\":100,\"minVolume\":0}]],\"id\":1}";
                    break;
                case "setAudioVolume":
                case "setAudioMute":
                case "setActiveApp":
                case "setTextForm":
                case "setPlayContent":
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                case "getRemoteControllerInfo":
                    resp = "{\"result\":[{\"bundled\":true,\"type\":\"RM-J1100\"},[{\"name\":\"TvPower\",\"value\":\"CUSTOM_POWER\"},{\"name\":\"Up\",\"value\":\"CUSTOM_UP\"},{\"name\":\"Confirm\",\"value\":\"AAAAAQAAAAEAAABlAw==\"}]],\"id\":1}";
                    break;
                case "getApplicationList":
                    resp = "{\"result\":[[{\"uri\":\"com.sony.dtv.youtube\",\"title\":\"YouTube\",\"icon\":\"/image/icon/yt.png\"},{\"uri\":\"com.sony.dtv.netflix\",\"title\":\"Netflix\",\"icon\":\"http://127.0.0.1/image/nf.png\"},{\"uri\":\"\",\"title\":\"Broken\"},{\"uri\":\"x\",\"title\":\"\"},{\"uri\":\"com.sony.dtv.youtube\",\"title\":\"YouTube dup\",\"icon\":\"/dup.png\"}]],\"id\":1}";
                    break;
                case "getCurrentExternalInputsStatus":
                    resp = "{\"result\":[[{\"uri\":\"extInput:hdmi?port=1\",\"title\":\"HDMI 1\",\"connection\":true},{\"uri\":\"extInput:hdmi?port=2\",\"title\":\"HDMI 2\"}]],\"id\":1}";
                    break;
                default:
                    send(ex, 404, "not found");
                    return;
            }
            send(ex, 200, resp);
        });
        server.start();

        System.out.println("Mock BRAVIA on 127.0.0.1:" + port);
        try {
            SonyBraviaClient c = new SonyBraviaClient("127.0.0.1", port, PSK, 2000, 2500);

            System.out.println("[system]");
            TvClient.SystemInfo si = c.getSystemInfo();
            check("model parsed", "KD-55X7000D".equals(si.model));
            check("mac parsed", "AC:9B:0A:11:22:33".equals(si.mac));
            check("psa header on json rpc", lastPath.get().equals("/sony/system") && lastRpcBody.get().contains("getSystemInformation"));
            check("power ACTIVE", "ACTIVE".equals(c.getPowerStatus()));

            System.out.println("[power]");
            check("setPower(false) -> STANDBY", c.setPower(false) && "STANDBY".equals(c.getPowerStatus()));
            check("setPower(true) -> ACTIVE", c.setPower(true) && "ACTIVE".equals(c.getPowerStatus()));

            System.out.println("[remote info / key resolution]");
            Map<String, String> info = c.getRemoteControllerInfo();
            check("remote info size 3", info.size() == 3);
            check("remote info parsed TvPower", "CUSTOM_POWER".equals(info.get("TvPower")));
            check("Key.POWER resolves from TV table", "CUSTOM_POWER".equals(Key.POWER.code(info)));
            check("Key.UP resolves from TV table", "CUSTOM_UP".equals(Key.UP.code(info)));
            check("Key.OK uses primary name (Confirm)", Key.OK.code(info).equals("AAAAAQAAAAEAAABlAw=="));
            check("Key.HOME falls back to default", Key.HOME.code(info).equals(Key.HOME.defaultCode));
            check("Key.HOME alias-free default", "AAAAAQAAAAEAAABgAw==".equals(Key.HOME.defaultCode));

            System.out.println("[ircc]");
            boolean ok = c.sendIrcc(Key.UP.code(info));
            check("sendIrcc ok", ok);
            check("IRCC path", "/sony/IRCC".equals(lastPath.get()));
            check("SOAPACTION header", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"".equals(lastSoapAction.get()));
            check("IRCC envelope contains code", lastIrccBody.get().contains("<IRCCCode>CUSTOM_UP</IRCCCode>"));
            check("IRCC envelope well-formed", lastIrccBody.get().startsWith("<?xml") && lastIrccBody.get().contains("X_SendIRCC") && lastIrccBody.get().contains("</s:Envelope>"));
            check("IRCC count 1", irccCount.get() == 1);

            System.out.println("[volume]");
            TvClient.VolumeInfo v = c.getVolume();
            check("picks speaker target", v.volume == 22 && v.max == 100 && !v.mute);
            c.setVolume(35);
            check("setAudioVolume body", lastRpcBody.get().contains("\"method\":\"setAudioVolume\"") && lastRpcBody.get().contains("\"volume\":\"35\"") && lastRpcBody.get().contains("\"target\":\"speaker\""));
            c.setMute(true);
            check("setAudioMute body", lastRpcBody.get().contains("\"method\":\"setAudioMute\"") && lastRpcBody.get().contains("\"status\":true"));
            check("volume RPC goes to /sony/audio", "/sony/audio".equals(lastPath.get()));

            System.out.println("[apps]");
            List<TvClient.AppInfo> apps = c.getApps();
            check("apps parsed 2 unique valid", apps.size() == 2);
            check("relative icon resolved", apps.get(0).iconUrl.equals("http://127.0.0.1:" + port + "/image/icon/yt.png"));
            check("absolute icon kept", apps.get(1).iconUrl.equals("http://127.0.0.1/image/nf.png"));
            check("launchApp ok", c.launchApp("com.sony.dtv.youtube") && lastRpcBody.get().contains("setActiveApp") && lastRpcBody.get().contains("\"uri\":\"com.sony.dtv.youtube\"") && "/sony/appControl".equals(lastPath.get()));
            check("sendText ok", c.sendText("你好 BRAVIA") && lastRpcBody.get().contains("setTextForm") && lastRpcBody.get().contains("你好 BRAVIA"));

            System.out.println("[inputs]");
            List<TvClient.InputInfo> inputs = c.getInputs();
            check("inputs parsed 2", inputs.size() == 2);
            check("input connection flags", inputs.get(0).connected && !inputs.get(1).connected);
            check("playContent ok", c.playContent("extInput:hdmi?port=2") && lastRpcBody.get().contains("setPlayContent") && "/sony/avContent".equals(lastPath.get()));
            c.getInputs();
            check("inputs RPC goes to /sony/avContent", "/sony/avContent".equals(lastPath.get()));

            System.out.println("[errors]");
            powerStatus.set("ERROR");
            try {
                c.getPowerStatus();
                check("tv error throws", false);
            } catch (Exception e) {
                check("tv error throws BraviaException TV", e instanceof BraviaException && BraviaException.TV.equals(((BraviaException) e).kind));
                check("tv error message mentions code 5", e.getMessage() != null && e.getMessage().contains("5"));
                check("friendly message non-empty", SonyBraviaClient.friendlyMessage(e).length() > 0);
            }
            powerStatus.set("active");

            try {
                c.rpc("unknown", "whatever", new JSONArray(), "1.0");
                check("404 throws UNSUPPORTED", false);
            } catch (Exception e) {
                check("404 throws UNSUPPORTED", e instanceof BraviaException && BraviaException.UNSUPPORTED.equals(((BraviaException) e).kind));
            }

            SonyBraviaClient bad = new SonyBraviaClient("127.0.0.1", port, "wrong-key", 2000, 2500);
            try {
                bad.getSystemInfo();
                check("403 (rpc) throws AUTH", false);
            } catch (Exception e) {
                check("403 (rpc) throws AUTH", e instanceof BraviaException && BraviaException.AUTH.equals(((BraviaException) e).kind));
                check("AUTH message hints PSK", e.getMessage() != null && e.getMessage().contains("预共享密钥"));
            }
            try {
                bad.sendIrcc(Key.HOME.defaultCode);
                check("403 (ircc) throws AUTH", false);
            } catch (Exception e) {
                check("403 (ircc) throws AUTH", e instanceof BraviaException && BraviaException.AUTH.equals(((BraviaException) e).kind));
            }

            SonyBraviaClient down = new SonyBraviaClient("127.0.0.1", 1, PSK, 600, 600);
            try {
                down.getSystemInfo();
                check("refused throws CONNECTION", false);
            } catch (Exception e) {
                check("refused throws CONNECTION", e instanceof BraviaException && BraviaException.CONNECTION.equals(((BraviaException) e).kind));
                check("friendly CONNECTION message", SonyBraviaClient.friendlyMessage(e).contains("无法连接电视"));
            }

            System.out.println("[wol]");
            SonyBraviaClient.sendWakeOnLan("AC:9B:0A:11:22:33", "127.0.0.1"); // must not throw
            SonyBraviaClient.sendWakeOnLan("bad-mac", "127.0.0.1");
            check("wol tolerates invalid input", true);

            System.out.println("[demo client]");
            DemoClient demo = new DemoClient();
            check("demo starts active", "ACTIVE".equals(demo.getPowerStatus()));
            int vol0 = demo.getVolume().volume;
            demo.sendIrcc(Key.VOL_UP.defaultCode);
            check("demo vol up", demo.getVolume().volume == vol0 + 1);
            demo.sendIrcc(Key.MUTE.defaultCode);
            check("demo mute toggles", demo.getVolume().mute);
            check("demo apps >= 4", demo.getApps().size() >= 4);
            check("demo text stored", demo.sendText("hello") && "hello".equals(demo.lastText()));

            System.out.println("[ssdp parse]");
            String ssdp = "HTTP/1.1 200 OK\r\nCACHE-CONTROL: max-age=1800\r\nEXT:\r\nLOCATION: http://192.168.2.5:52323/upnp/control/IRCC\r\nSERVER: Linux/3.0 UPnP/1.0 Sony-BDP/2.0\r\nST: urn:schemas-sony-com:service:IRCC:1\r\nUSN: uuid:abc::urn:schemas-sony-com:service:IRCC:1\r\nX-AV-Physical-Unit-Info: pa=\"BRAVIA KDL-55X7000D\";\r\n\r\n";
            SsdpDiscovery.Found f = SsdpDiscovery.parse(ssdp, "192.168.2.5");
            check("ssdp parse host from LOCATION", f != null && "192.168.2.5".equals(f.host));
            check("ssdp friendly name", f != null && "BRAVIA KDL-55X7000D".equals(SsdpDiscovery.friendlyName(f)));
            check("ssdp ignores non-200", SsdpDiscovery.parse("HTTP/1.1 404 Not Found\r\n\r\n", "1.2.3.4") == null);

            System.out.println("[brands]");
            AppBrands.Brand yt = AppBrands.forApp("YouTube", "x");
            check("brand youtube", yt.glyph.equals("\u25B6") && yt.bg == 0xFFFFFFFF);
            AppBrands.Brand unk = AppBrands.forApp("某未知应用", "x");
            check("brand fallback non-null", unk != null && unk.glyph.length() > 0);
            check("brand fallback opaque", (unk.bg >>> 24) == 0xFF);

            System.out.println("[key table]");
            int badLen = 0;
            for (Key k : Key.values()) {
                byte[] raw = Base64.getDecoder().decode(k.defaultCode);
                if (raw.length != 13) {
                    badLen++;
                    System.out.println("    unexpected code length " + k + " -> " + raw.length + " bytes");
                }
            }
            check("all default IRCC codes decode to 13 bytes", badLen == 0);
            check("distinct default codes", distinctDefaults() == Key.values().length);
        } finally {
            server.stop(0);
        }

        System.out.println();
        System.out.println("RESULT passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    static int distinctDefaults() {
        java.util.HashSet<String> set = new java.util.HashSet<>();
        for (Key k : Key.values()) set.add(k.defaultCode);
        return set.size();
    }
}
