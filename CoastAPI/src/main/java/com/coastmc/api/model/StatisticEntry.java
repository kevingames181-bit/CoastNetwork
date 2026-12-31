package com.coastmc.api.model;

import com.coastmc.api.storage.YamlMaps;

import java.util.*;

/** Persistent per-gamemode statistics for one player. */
public class StatisticEntry {
    private UUID uuid;
    private String gamemode = "global";
    private long gamesPlayed;
    private long gamesWon;
    private long gamesLost;
    private long eliminations;
    private long deaths;
    private Long bestTimeMillis;
    private double accuracy;
    private long playtimeSeconds;
    private final Map<String, Double> custom = new LinkedHashMap<>();
    private final Map<String, Long> customLong = new LinkedHashMap<>();

    public StatisticEntry() {}
    public StatisticEntry(UUID uuid, String gamemode) { this.uuid = uuid; this.gamemode = gamemode; }

    public UUID getUuid() { return uuid; }
    public void setUuid(UUID v) { this.uuid = v; }
    public String getGamemode() { return gamemode; }
    public void setGamemode(String v) { this.gamemode = v; }
    public long getGamesPlayed() { return gamesPlayed; }
    public void setGamesPlayed(long v) { this.gamesPlayed = v; }
    public long getGamesWon() { return gamesWon; }
    public void setGamesWon(long v) { this.gamesWon = v; }
    public long getGamesLost() { return gamesLost; }
    public void setGamesLost(long v) { this.gamesLost = v; }
    public long getEliminations() { return eliminations; }
    public void setEliminations(long v) { this.eliminations = v; }
    public long getDeaths() { return deaths; }
    public void setDeaths(long v) { this.deaths = v; }
    public Long getBestTimeMillis() { return bestTimeMillis; }
    public void setBestTimeMillis(Long v) { this.bestTimeMillis = v; }
    public double getAccuracy() { return accuracy; }
    public void setAccuracy(double v) { this.accuracy = v; }
    public long getPlaytimeSeconds() { return playtimeSeconds; }
    public void setPlaytimeSeconds(long v) { this.playtimeSeconds = v; }
    public Map<String, Double> getCustom() { return custom; }
    public Map<String, Long> getCustomLong() { return customLong; }

    public double winRate() { return gamesPlayed == 0 ? 0.0 : (double) gamesWon / (double) gamesPlayed; }
    public double kdRatio() { return deaths == 0 ? (double) eliminations : (double) eliminations / (double) deaths; }

    public double getValue(String field) {
        if (field == null) return 0;
        switch (field.toLowerCase(Locale.ROOT).replace('-', '_')) {
            case "games_played": case "played": return gamesPlayed;
            case "games_won": case "wins": case "won": return gamesWon;
            case "games_lost": case "losses": case "lost": return gamesLost;
            case "eliminations": case "kills": return eliminations;
            case "deaths": return deaths;
            case "best_time": case "besttime": return bestTimeMillis == null ? Double.MAX_VALUE : bestTimeMillis;
            case "accuracy": return accuracy;
            case "playtime": case "playtime_seconds": return playtimeSeconds;
            case "win_rate": return winRate();
            case "kd": case "kdr": return kdRatio();
            default:
                Double d = custom.get(field);
                if (d != null) return d;
                Long l = customLong.get(field);
                return l == null ? 0 : l;
        }
    }
    public boolean isAscendingField(String field) {
        return field != null && field.toLowerCase(Locale.ROOT).replace('-', '_').startsWith("best_time");
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uuid", uuid == null ? "" : uuid.toString());
        m.put("gamemode", gamemode);
        m.put("games-played", gamesPlayed);
        m.put("games-won", gamesWon);
        m.put("games-lost", gamesLost);
        m.put("eliminations", eliminations);
        m.put("deaths", deaths);
        if (bestTimeMillis != null) m.put("best-time-millis", bestTimeMillis);
        m.put("accuracy", accuracy);
        m.put("playtime-seconds", playtimeSeconds);
        m.put("custom", new LinkedHashMap<>(custom));
        m.put("custom-long", new LinkedHashMap<>(customLong));
        return m;
    }

    public static StatisticEntry fromMap(Map<String, Object> m) {
        StatisticEntry e = new StatisticEntry();
        String u = YamlMaps.getString(m, "uuid", "");
        e.uuid = u.isBlank() ? null : UUID.fromString(u);
        e.gamemode = YamlMaps.getString(m, "gamemode", "global");
        e.gamesPlayed = YamlMaps.getLong(m, "games-played", 0);
        e.gamesWon = YamlMaps.getLong(m, "games-won", 0);
        e.gamesLost = YamlMaps.getLong(m, "games-lost", 0);
        e.eliminations = YamlMaps.getLong(m, "eliminations", 0);
        e.deaths = YamlMaps.getLong(m, "deaths", 0);
        Object bt = m.get("best-time-millis");
        e.bestTimeMillis = bt == null ? null : YamlMaps.getLong(m, "best-time-millis", 0);
        e.accuracy = YamlMaps.getDouble(m, "accuracy", 0);
        e.playtimeSeconds = YamlMaps.getLong(m, "playtime-seconds", 0);
        for (Map.Entry<String, Object> en : YamlMaps.getMap(m, "custom").entrySet())
            e.custom.put(en.getKey(), YamlMaps.getDouble(Map.of(en.getKey(), en.getValue()), en.getKey(), 0));
        for (Map.Entry<String, Object> en : YamlMaps.getMap(m, "custom-long").entrySet())
            e.customLong.put(en.getKey(), YamlMaps.getLong(Map.of(en.getKey(), en.getValue()), en.getKey(), 0));
        return e;
    }
}
