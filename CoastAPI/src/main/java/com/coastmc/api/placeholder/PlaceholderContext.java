package com.coastmc.api.placeholder;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Values available while resolving a template for one viewer/subject. */
public final class PlaceholderContext {
    private final UUID playerUuid;
    private final Map<String, String> values = new LinkedHashMap<>();

    public PlaceholderContext(UUID playerUuid) { this.playerUuid = playerUuid; }
    public UUID playerUuid() { return playerUuid; }
    public PlaceholderContext put(String key, String value) {
        values.put(key.toLowerCase(Locale.ROOT), value == null ? "" : value);
        return this;
    }
    public String get(String key) { return values.get(key.toLowerCase(Locale.ROOT)); }
    public Map<String, String> values() { return Map.copyOf(values); }
}
