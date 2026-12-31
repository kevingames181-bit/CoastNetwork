package com.coastmc.api.bridge;

import java.util.List;

public record BridgeMessage(BridgeMessageType type, List<String> fields) {
    public BridgeMessage { fields = fields == null ? List.of() : List.copyOf(fields); }
    public String field(int index) { return index < fields.size() ? fields.get(index) : ""; }
    public static BridgeMessage of(BridgeMessageType type, String... fields) {
        return new BridgeMessage(type, List.of(fields));
    }
}
