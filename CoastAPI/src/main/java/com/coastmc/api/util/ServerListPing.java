package com.coastmc.api.util;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal Minecraft Server List Ping (protocol 767 handshake + status request).
 * Pure sockets — used by CoastServerManager / the proxy health checker to report
 * real online/max counts for backend servers without any plugin on the target.
 */
public final class ServerListPing {
    public record Status(String versionName, int protocol, int online, int max, String motd) {}

    private ServerListPing() {}

    public static Optional<Status> ping(String host, int port, int timeoutMillis) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            OutputStream out = socket.getOutputStream();

            ByteArrayOutputStream handshake = new ByteArrayOutputStream();
            DataOutputStream hs = new DataOutputStream(handshake);
            hs.writeByte(0x00);
            writeVarInt(hs, 767);
            writeString(hs, host);
            hs.writeShort(port);
            writeVarInt(hs, 1); // next state: status
            hs.flush();
            writeVarInt(out, handshake.size()); out.write(handshake.toByteArray());

            ByteArrayOutputStream request = new ByteArrayOutputStream();
            request.write(0x00);
            writeVarInt(out, request.size()); out.write(request.toByteArray());
            out.flush();

            InputStream in = socket.getInputStream();
            int packetLength = readVarInt(in);
            if (packetLength <= 0 || packetLength > 1_000_000) return Optional.empty();
            byte[] packet = in.readNBytes(packetLength);
            if (packet.length != packetLength) return Optional.empty();

            DataInputStream data = new DataInputStream(new ByteArrayInputStream(packet));
            int packetId = readVarInt(data);
            if (packetId != 0) return Optional.empty();
            String json = readString(data);
            return Optional.of(parse(json));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    static Status parse(String json) {
        String version = group(json, "\"version\"\\s*:\\s*\\{[^}]*\"name\"\\s*:\\s*\"([^\"]*)\"");
        int protocol = intGroup(json, "\"protocol\"\\s*:\\s*(-?\\d+)", 0);
        int online = intGroup(json, "\"online\"\\s*:\\s*(-?\\d+)", 0);
        int max = intGroup(json, "\"max\"\\s*:\\s*(-?\\d+)", 0);
        String motdRaw = group(json, "\"description\"\\s*:\\s*\"([^\"]*)\"");
        String motd = motdRaw == null ? "" : motdRaw.replaceAll("(?i)§[0-9a-fk-or]", "").trim();
        return new Status(version == null ? "" : version, protocol, online, max, motd);
    }

    private static String group(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        return m.find() ? m.group(1) : null;
    }
    private static int intGroup(String json, String regex, int def) {
        String g = group(json, regex);
        if (g == null) return def;
        try { return Integer.parseInt(g); } catch (NumberFormatException e) { return def; }
    }

    private static void writeVarInt(OutputStream out, int value) throws IOException {
        while ((value & 0xFFFFFF80) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value & 0x7F);
    }
    private static String readString(DataInputStream in) throws IOException {
        int length = readVarInt(in);
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) throw new EOFException("Truncated string");
        return new String(bytes, StandardCharsets.UTF_8);
    }
    private static void writeString(DataOutputStream out, String s) throws IOException {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes);
    }
    private static int readVarInt(InputStream in) throws IOException {
        int numRead = 0;
        int result = 0;
        byte read;
        do {
            int b = in.read();
            if (b < 0) throw new EOFException("VarInt EOF");
            read = (byte) b;
            result |= (read & 0x7F) << (7 * numRead);
            numRead++;
            if (numRead > 5) throw new IOException("VarInt too big");
        } while ((read & 0x80) != 0);
        return result;
    }
}
