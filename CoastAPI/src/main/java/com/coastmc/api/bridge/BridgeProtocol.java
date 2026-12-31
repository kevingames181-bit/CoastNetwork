package com.coastmc.api.bridge;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Binary framing for {@link BridgeMessage}: type name, field count, then UTF-8 fields.
 * Hard field-size cap prevents oversized plugin messages from breaking the channel
 * (Velocity/Bukkit plugin messages are limited to 32766 bytes by the protocol).
 */
public final class BridgeProtocol {
    public static final String CHANNEL = "coast:main";
    private static final int MAX_FIELD_BYTES = 8_000;
    private static final int MAX_FIELDS = 64;

    private BridgeProtocol() {}

    public static byte[] encode(BridgeMessage message) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(baos);
            out.writeUTF(message.type().name());
            out.writeInt(message.fields().size());
            for (String field : message.fields()) {
                byte[] bytes = (field == null ? "" : field).getBytes(StandardCharsets.UTF_8);
                if (bytes.length > MAX_FIELD_BYTES)
                    bytes = java.util.Arrays.copyOf(bytes, MAX_FIELD_BYTES);
                out.writeInt(bytes.length);
                out.write(bytes);
            }
            out.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Bridge encode failed", e);
        }
    }

    public static BridgeMessage decode(byte[] data) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            BridgeMessageType type = BridgeMessageType.valueOf(in.readUTF());
            int count = in.readInt();
            if (count < 0 || count > MAX_FIELDS) throw new IOException("Invalid field count: " + count);
            List<String> fields = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int len = in.readInt();
                if (len < 0 || len > 100_000) throw new IOException("Invalid field length: " + len);
                byte[] bytes = in.readNBytes(len);
                if (bytes.length != len) throw new IOException("Truncated bridge message");
                fields.add(new String(bytes, StandardCharsets.UTF_8));
            }
            return new BridgeMessage(type, fields);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Malformed bridge message", e);
        }
    }
}
