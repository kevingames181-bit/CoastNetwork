package com.coastmc.api.minigame;

import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/**
 * A registered map/arena template. Spawns are stored as "x,y,z,yaw,pitch" strings
 * relative to the arena origin so maps can be registered from YAML / admin commands
 * without recompiling. Administrators never need Java changes to add a map.
 */
public class MapInfo {
    private String name;
    private String gamemode;
    private String displayName;
    private String previewMaterial = "PAPER";
    private final List<String> spawns = new ArrayList<>();
    private String spectatorSpawn = "0,80,0,0,0";
    private String lobbySpawn = "0,80,0,0,0";
    private String boundaryMin = "-32,0,-32";
    private String boundaryMax = "32,80,32";
    private boolean enabled = true;
    private final Map<String, Object> settings = new LinkedHashMap<>();

    public MapInfo(String name, String gamemode) { this.name = name; this.gamemode = gamemode; this.displayName = name; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public String getGamemode() { return gamemode; }
    public void setGamemode(String v) { this.gamemode = v; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String v) { this.displayName = v; }
    public String getPreviewMaterial() { return previewMaterial; }
    public void setPreviewMaterial(String v) { this.previewMaterial = v; }
    public List<String> getSpawns() { return spawns; }
    public String getSpectatorSpawn() { return spectatorSpawn; }
    public void setSpectatorSpawn(String v) { this.spectatorSpawn = v; }
    public String getLobbySpawn() { return lobbySpawn; }
    public void setLobbySpawn(String v) { this.lobbySpawn = v; }
    public String getBoundaryMin() { return boundaryMin; }
    public void setBoundaryMin(String v) { this.boundaryMin = v; }
    public String getBoundaryMax() { return boundaryMax; }
    public void setBoundaryMax(String v) { this.boundaryMax = v; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { this.enabled = v; }
    public Map<String, Object> getSettings() { return settings; }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("gamemode", gamemode);
        m.put("display-name", displayName);
        m.put("preview-material", previewMaterial);
        m.put("spawns", new ArrayList<>(spawns));
        m.put("spectator-spawn", spectatorSpawn);
        m.put("lobby-spawn", lobbySpawn);
        m.put("boundary-min", boundaryMin);
        m.put("boundary-max", boundaryMax);
        m.put("enabled", enabled);
        m.put("settings", new LinkedHashMap<>(settings));
        return m;
    }

    public static MapInfo fromMap(String name, Map<String, Object> m) {
        MapInfo info = new MapInfo(name, YamlMaps.getString(m, "gamemode", "global"));
        info.displayName = YamlMaps.getString(m, "display-name", name);
        info.previewMaterial = YamlMaps.getString(m, "preview-material", "PAPER");
        info.spawns.addAll(YamlMaps.getStringList(m, "spawns"));
        info.spectatorSpawn = YamlMaps.getString(m, "spectator-spawn", info.spectatorSpawn);
        info.lobbySpawn = YamlMaps.getString(m, "lobby-spawn", info.lobbySpawn);
        info.boundaryMin = YamlMaps.getString(m, "boundary-min", info.boundaryMin);
        info.boundaryMax = YamlMaps.getString(m, "boundary-max", info.boundaryMax);
        info.enabled = YamlMaps.getBoolean(m, "enabled", true);
        info.settings.putAll(YamlMaps.getMap(m, "settings"));
        return info;
    }
}
