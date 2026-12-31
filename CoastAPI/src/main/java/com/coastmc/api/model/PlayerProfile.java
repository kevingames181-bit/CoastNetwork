package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/**
 * Persistent network player profile. UUID is the permanent identifier;
 * usernames are display data only and may change.
 */
public class PlayerProfile {
    private final UUID uuid;
    private String username;
    private long firstLogin;
    private long lastLogin;
    private long lastSeen;
    private long totalPlaytimeSeconds;
    private String currentServer = "";
    private PlayerPreferences preferences = new PlayerPreferences();
    private final Map<String, String> selectedCosmetics = new LinkedHashMap<>();
    private final Map<String, Object> custom = new LinkedHashMap<>();
    private String lastIpHash = "";

    public PlayerProfile(UUID uuid, String username) {
        this.uuid = Objects.requireNonNull(uuid);
        this.username = username == null ? "" : username;
        long now = System.currentTimeMillis();
        this.firstLogin = now;
        this.lastLogin = now;
        this.lastSeen = now;
    }

    public UUID getUuid() { return uuid; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username == null ? "" : username; }
    public long getFirstLogin() { return firstLogin; }
    public void setFirstLogin(long v) { this.firstLogin = v; }
    public long getLastLogin() { return lastLogin; }
    public void setLastLogin(long v) { this.lastLogin = v; }
    public long getLastSeen() { return lastSeen; }
    public void setLastSeen(long v) { this.lastSeen = v; }
    public long getTotalPlaytimeSeconds() { return totalPlaytimeSeconds; }
    public void setTotalPlaytimeSeconds(long v) { this.totalPlaytimeSeconds = Math.max(0, v); }
    public void addPlaytimeSeconds(long v) { this.totalPlaytimeSeconds += Math.max(0, v); }
    public String getCurrentServer() { return currentServer; }
    public void setCurrentServer(String v) { this.currentServer = v == null ? "" : v; }
    public PlayerPreferences getPreferences() { return preferences; }
    public void setPreferences(PlayerPreferences p) { this.preferences = p == null ? new PlayerPreferences() : p; }
    public Map<String, String> getSelectedCosmetics() { return selectedCosmetics; }
    public Map<String, Object> getCustom() { return custom; }
    public String getLastIpHash() { return lastIpHash; }
    public void setLastIpHash(String v) { this.lastIpHash = v == null ? "" : v; }

    public boolean isOnlineNow() { return lastSeen > 0 && (System.currentTimeMillis() - lastSeen) < 60_000; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uuid", uuid.toString());
        m.put("username", username);
        m.put("first-login", firstLogin);
        m.put("last-login", lastLogin);
        m.put("last-seen", lastSeen);
        m.put("playtime-seconds", totalPlaytimeSeconds);
        m.put("current-server", currentServer);
        m.put("preferences", preferences.toMap());
        m.put("cosmetics", new LinkedHashMap<>(selectedCosmetics));
        m.put("custom", new LinkedHashMap<>(custom));
        m.put("last-ip-hash", lastIpHash);
        return m;
    }

    public static PlayerProfile fromMap(Map<String, Object> m) {
        UUID id = UUID.fromString(YamlMaps.getString(m, "uuid", ""));
        PlayerProfile p = new PlayerProfile(id, YamlMaps.getString(m, "username", ""));
        p.firstLogin = YamlMaps.getLong(m, "first-login", p.firstLogin);
        p.lastLogin = YamlMaps.getLong(m, "last-login", p.lastLogin);
        p.lastSeen = YamlMaps.getLong(m, "last-seen", p.lastSeen);
        p.totalPlaytimeSeconds = YamlMaps.getLong(m, "playtime-seconds", 0);
        p.currentServer = YamlMaps.getString(m, "current-server", "");
        p.preferences = PlayerPreferences.fromMap(YamlMaps.getMap(m, "preferences"));
        for (Map.Entry<String, Object> e : YamlMaps.getMap(m, "cosmetics").entrySet())
            p.selectedCosmetics.put(e.getKey(), String.valueOf(e.getValue()));
        p.custom.putAll(YamlMaps.getMap(m, "custom"));
        p.lastIpHash = YamlMaps.getString(m, "last-ip-hash", "");
        return p;
    }
}
