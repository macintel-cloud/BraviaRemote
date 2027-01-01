package com.will.tvremote.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Minimal SSDP discovery for Sony BRAVIA TVs (IRCC service). Pure Java. */
public final class SsdpDiscovery {
    public static final String ST_IRCC = "urn:schemas-sony-com:service:IRCC:1";
    private static final String GROUP = "239.255.255.250";
    private static final int PORT = 1900;

    public static final class Found {
        public final String host;
        public final String location;
        public final String raw;

        Found(String host, String location, String raw) {
            this.host = host;
            this.location = location;
            this.raw = raw;
        }
    }

    private SsdpDiscovery() {
    }

    public static List<Found> search(int timeoutMs) {
        List<Found> results = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            socket.setBroadcast(true);
            String msg = "M-SEARCH * HTTP/1.1\r\n"
                    + "HOST: " + GROUP + ":" + PORT + "\r\n"
                    + "MAN: \"ssdp:discover\"\r\n"
                    + "MX: 2\r\n"
                    + "ST: " + ST_IRCC + "\r\n"
                    + "\r\n";
            byte[] data = msg.getBytes(StandardCharsets.US_ASCII);
            InetAddress group = InetAddress.getByName(GROUP);

            long start = System.currentTimeMillis();
            long end = start + timeoutMs;
            int sends = 0;
            byte[] buf = new byte[4096];

            while (System.currentTimeMillis() < end) {
                long elapsed = System.currentTimeMillis() - start;
                if (sends < 3 && elapsed >= sends * 700L) {
                    socket.send(new DatagramPacket(data, data.length, group, PORT));
                    sends++;
                }
                socket.setSoTimeout(250);
                try {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    socket.receive(p);
                    String raw = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                    Found f = parse(raw, p.getAddress().getHostAddress());
                    if (f != null && seen.add(f.host)) results.add(f);
                } catch (SocketTimeoutException ignored) {
                    // keep waiting until deadline
                } catch (IOException ignored) {
                    break;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (socket != null) socket.close();
        }
        return results;
    }

    static Found parse(String raw, String sourceIp) {
        if (raw == null || raw.length() == 0) return null;
        String lower = raw.toLowerCase(Locale.US);
        if (!lower.startsWith("http/1.1 200") && !lower.contains(" 200 ok")) return null;
        String location = null;
        String unit = null;
        for (String line : raw.split("\r\n")) {
            int idx = line.indexOf(':');
            if (idx <= 0) continue;
            String k = line.substring(0, idx).trim().toLowerCase(Locale.US);
            String v = line.substring(idx + 1).trim();
            if ("location".equals(k)) location = v;
            else if ("x-av-physical-unit-info".equals(k)) unit = v;
        }
        String host = sourceIp;
        if (location != null) {
            try {
                String h = new URL(location).getHost();
                if (h != null && h.length() > 0) host = h;
            } catch (Exception ignored) {
            }
        }
        String name = null;
        if (unit != null) {
            int a = unit.indexOf("pa=\"");
            if (a >= 0) {
                int b = unit.indexOf('"', a + 4);
                if (b > a + 4) name = unit.substring(a + 4, b).trim();
            }
        }
        return new Found(host, location, name == null ? raw : unit);
    }

    public static String friendlyName(Found f) {
        if (f == null) return "";
        String raw = f.raw == null ? "" : f.raw;
        int a = raw.indexOf("pa=\"");
        if (a >= 0) {
            int b = raw.indexOf('"', a + 4);
            if (b > a + 4) return raw.substring(a + 4, b).trim();
        }
        return "";
    }
}
