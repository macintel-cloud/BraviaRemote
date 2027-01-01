import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * A small stateful fake Sony BRAVIA (IRCC-IP + JSON-RPC) used for end-to-end testing of the
 * Android app from the emulator (reachable as 10.0.2.2). Not part of the APK.
 *
 * Usage: java MockBravia [port]   (default 80, PSK "secret")
 */
public class MockBravia {
    static final String PSK = "secret";
    static volatile boolean power = true;
    static volatile int volume = 22;
    static volatile boolean mute = false;
    static final String[][] APPS = {
            {"com.sony.dtv.youtube", "YouTube", "yt", "FF0000"},
            {"com.sony.dtv.netflix", "Netflix", "nf", "E50914"},
            {"com.sony.dtv.bilibili", "哔哩哔哩", "bl", "FB7299"},
            {"com.sony.dtv.iqiyi", "爱奇艺", "iq", "00BE06"},
            {"com.sony.dtv.tencent", "腾讯视频", "tx", "1E88E5"},
            {"com.sony.dtv.youku", "优酷", "yk", "1B9AF7"},
    };

    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    static void send(HttpExchange ex, int code, String body, String type) throws IOException {
        byte[] b = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(code, b.length);
        OutputStream os = ex.getResponseBody();
        os.write(b);
        os.close();
    }

    static void json(HttpExchange ex, int code, String body) throws IOException {
        send(ex, code, body, "application/json; charset=UTF-8");
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 80;
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/image/icon/", ex -> {
            String name = ex.getRequestURI().getPath().substring("/image/icon/".length());
            String hex = "555B66", letter = "?";
            for (String[] a : APPS) {
                if (a[2].equals(name.replace(".png", ""))) {
                    hex = a[3];
                    letter = a[1].substring(0, 1).toUpperCase();
                }
            }
            byte[] png = icon(hex, letter);
            ex.getResponseHeaders().set("Content-Type", "image/png");
            ex.sendResponseHeaders(200, png.length);
            OutputStream os = ex.getResponseBody();
            os.write(png);
            os.close();
        });
        server.createContext("/sony/", ex -> {
            String path = ex.getRequestURI().getPath();
            String psk = ex.getRequestHeaders().getFirst("X-Auth-PSK");
            String body = read(ex.getRequestBody());
            String host = ex.getRequestHeaders().getFirst("Host");
            if (!PSK.equals(psk)) {
                System.out.println("DENY " + path + " (psk=" + psk + ")");
                send(ex, 403, "Not Authorized", "text/plain");
                return;
            }
            if (path.endsWith("/IRCC")) {
                String code = "";
                int a = body.indexOf("<IRCCCode>");
                int b = body.indexOf("</IRCCCode>");
                if (a >= 0 && b > a) code = body.substring(a + 10, b);
                handleIrcc(code);
                System.out.println("IRCC " + code);
                send(ex, 200, "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><u:X_SendIRCCResponse xmlns:u=\"urn:schemas-sony-com:service:IRCC:1\"/></s:Body></s:Envelope>", "text/xml; charset=UTF-8");
                return;
            }
            String method = "";
            try {
                int m = body.indexOf("\"method\"");
                if (m >= 0) {
                    int q1 = body.indexOf('"', m + 8);
                    int q2 = body.indexOf('"', q1 + 1);
                    method = body.substring(q1 + 1, q2);
                }
            } catch (Exception ignored) {
            }
            System.out.println("RPC " + path + " " + method + (body.contains("\"params\":[{") ? " " + body.replaceAll(".*\"params\":", "") : ""));
            String resp;
            switch (method) {
                case "getSystemInformation":
                    resp = "{\"result\":[{\"product\":\"TV\",\"model\":\"KD-55X7000D\",\"name\":\"BRAVIA\",\"macAddr\":\"AC:9B:0A:11:22:33\"}],\"id\":1}";
                    break;
                case "getPowerStatus":
                    resp = "{\"result\":[{\"status\":\"" + (power ? "active" : "standby") + "\"}],\"id\":1}";
                    break;
                case "setPowerStatus":
                    power = body.contains("\"status\":true");
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                case "getVolumeInformation":
                    resp = "{\"result\":[{\"target\":\"speaker\",\"volume\":" + volume + ",\"mute\":" + mute + ",\"maxVolume\":100,\"minVolume\":0}],\"id\":1}";
                    break;
                case "setAudioVolume": {
                    int v = body.indexOf("\"volume\":\"");
                    if (v >= 0) {
                        int s = v + 10, e = body.indexOf('"', s);
                        try {
                            volume = Integer.parseInt(body.substring(s, e));
                        } catch (Exception ignored) {
                        }
                    }
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                }
                case "setAudioMute":
                    mute = body.contains("\"status\":true");
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                case "getRemoteControllerInfo": {
                    StringBuilder sb = new StringBuilder("{\"result\":[{\"bundled\":true,\"type\":\"RM-J1100\"},[");
                    String[][] keys = {{"TvPower", "AAAAAQAAAAEAAAAVAw=="}, {"WakeUp", "AAAAAQAAAAEAAAAuAw=="}, {"PowerOff", "AAAAAQAAAAEAAAAvAw=="},
                            {"Up", "AAAAAQAAAAEAAAB0Aw=="}, {"Down", "AAAAAQAAAAEAAAB1Aw=="}, {"Left", "AAAAAQAAAAEAAAA0Aw=="}, {"Right", "AAAAAQAAAAEAAAAzAw=="},
                            {"Confirm", "AAAAAQAAAAEAAABlAw=="}, {"Home", "AAAAAQAAAAEAAABgAw=="}, {"Return", "AAAAAgAAAJcAAAAjAw=="}, {"VolumeUp", "AAAAAQAAAAEAAAASAw=="},
                            {"VolumeDown", "AAAAAQAAAAEAAAATAw=="}, {"Mute", "AAAAAQAAAAEAAAAUAw=="}, {"ChannelUp", "AAAAAQAAAAEAAAAQAw=="}, {"ChannelDown", "AAAAAQAAAAEAAAARAw=="}};
                    for (int i = 0; i < keys.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append("{\"name\":\"").append(keys[i][0]).append("\",\"value\":\"").append(keys[i][1]).append("\"}");
                    }
                    sb.append("]}],\"id\":1}");
                    resp = sb.toString();
                    break;
                }
                case "getApplicationList": {
                    StringBuilder sb = new StringBuilder("{\"result\":[[");
                    for (int i = 0; i < APPS.length; i++) {
                        if (i > 0) sb.append(',');
                        sb.append("{\"uri\":\"").append(APPS[i][0]).append("\",\"title\":\"").append(APPS[i][1]).append("\",\"icon\":\"http://").append(host).append("/image/icon/").append(APPS[i][2]).append(".png\"}");
                    }
                    sb.append("]],\"id\":1}");
                    resp = sb.toString();
                    break;
                }
                case "getCurrentExternalInputsStatus":
                    resp = "{\"result\":[[{\"uri\":\"extInput:hdmi?port=1\",\"title\":\"HDMI 1\",\"connection\":true},{\"uri\":\"extInput:hdmi?port=2\",\"title\":\"HDMI 2\",\"connection\":false},{\"uri\":\"extInput:hdmi?port=3\",\"title\":\"HDMI 3\",\"connection\":true}]],\"id\":1}";
                    break;
                case "setActiveApp":
                case "setPlayContent":
                case "setTextForm":
                    resp = "{\"result\":[],\"id\":1}";
                    break;
                default:
                    send(ex, 404, "no such method", "text/plain");
                    return;
            }
            json(ex, 200, resp);
        });
        server.start();
        System.out.println("MockBravia listening on 0.0.0.0:" + port + " (psk=" + PSK + ")");
        System.out.flush();
    }

    static void handleIrcc(String code) {
        switch (code) {
            case "AAAAAQAAAAEAAAASAw==":
                volume = Math.min(100, volume + 1);
                break;
            case "AAAAAQAAAAEAAAATAw==":
                volume = Math.max(0, volume - 1);
                break;
            case "AAAAAQAAAAEAAAAUAw==":
                mute = !mute;
                break;
            case "AAAAAQAAAAEAAAAVAw==":
                power = !power;
                break;
            default:
                break;
        }
    }

    static byte[] icon(String hex, String letter) throws IOException {
        BufferedImage img = new BufferedImage(96, 96, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.decode("#" + hex));
        g.fillRoundRect(0, 0, 96, 96, 28, 28);
        g.setColor(Color.WHITE);
        g.setFont(new Font("SansSerif", Font.BOLD, 48));
        int w = g.getFontMetrics().stringWidth(letter);
        g.drawString(letter, (96 - w) / 2, 66);
        g.dispose();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", bos);
        return bos.toByteArray();
    }
}
