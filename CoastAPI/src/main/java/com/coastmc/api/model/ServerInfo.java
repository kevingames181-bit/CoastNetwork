package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.LinkedHashMap;
import java.util.Map;

/** One backend server known to the network registry. */
public class ServerInfo {
    private String name;
    private String group = "LOBBY";
    private String host = "127.0.0.1";
    private int port = 25565;
    private int maxPlayers = 100;
    private int weight = 1;
    private boolean enabled = true;
    private boolean maintenance = false;
    private transient volatile boolean onlineKnown = false;
    private transient volatile boolean online = false;
    private transient volatile int cachedPlayers = 0;
    private transient volatile int cachedMax = 0;
    private transient volatile long lastPingAt = 0;

    public ServerInfo(String name) { this.name = name; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getGroup() { return group; }
    public void setGroup(String v) { this.group = v == null ? "LOBBY" : v.toUpperCase(); }
    public String getHost() { return host; }
    public void setHost(String v) { this.host = v; }
    public int getPort() { return port; }
    public void setPort(int v) { this.port = v; }
    public int getMaxPlayers() { return maxPlayers; }
    public void setMaxPlayers(int v) { this.maxPlayers = Math.max(0, v); }
    public int getWeight() { return weight; }
    public void setWeight(int v) { this.weight = Math.max(1, v); }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { this.enabled = v; }
    public boolean isMaintenance() { return maintenance; }
    public void setMaintenance(boolean v) { this.maintenance = v; }
    public boolean isOnlineKnown() { return onlineKnown; }
    public boolean isOnline() { return online; }
    public void setOnline(boolean v) { this.online = v; this.onlineKnown = true; this.lastPingAt = System.currentTimeMillis(); }
    public int getCachedPlayers() { return cachedPlayers; }
    public void setCachedPlayers(int v) { this.cachedPlayers = v; }
    public int getCachedMax() { return cachedMax; }
    public void setCachedMax(int v) { this.cachedMax = v; }
    public long getLastPingAt() { return lastPingAt; }
    public boolean isAvailable() { return enabled && !maintenance && onlineKnown && online && cachedPlayers < maxPlayers; }
    public double loadRatio() { return maxPlayers <= 0 ? 1.0 : (double) cachedPlayers / (double) maxPlayers; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("group", group);
        m.put("host", host);
        m.put("port", port);
        m.put("max-players", maxPlayers);
        m.put("weight", weight);
        m.put("enabled", enabled);
        m.put("maintenance", maintenance);
        return m;
    }

    public static ServerInfo fromMap(String name, Map<String, Object> m) {
        ServerInfo s = new ServerInfo(name);
        s.group = YamlMaps.getString(m, "group", "LOBBY");
        s.host = YamlMaps.getString(m, "host", "127.0.0.1");
        s.port = YamlMaps.getInt(m, "port", 25565);
        s.maxPlayers = YamlMaps.getInt(m, "max-players", 100);
        s.weight = YamlMaps.getInt(m, "weight", 1);
        s.enabled = YamlMaps.getBoolean(m, "enabled", true);
        s.maintenance = YamlMaps.getBoolean(m, "maintenance", false);
        return s;
    }
}
