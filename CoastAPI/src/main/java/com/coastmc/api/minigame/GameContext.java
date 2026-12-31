package com.coastmc.api.minigame;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-match attribute bag passed through the {@link Minigame} lifecycle. */
public final class GameContext {
    private final String gameId;
    private final Map<String, Object> attributes = new ConcurrentHashMap<>();

    public GameContext(String gameId) { this.gameId = gameId; }
    public String gameId() { return gameId; }
    public void set(String key, Object value) { attributes.put(key, value); }
    public Object get(String key) { return attributes.get(key); }
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Class<T> type) {
        Object v = attributes.get(key);
        return type.isInstance(v) ? (T) v : null;
    }
    public Map<String, Object> attributes() { return Map.copyOf(attributes); }
}
