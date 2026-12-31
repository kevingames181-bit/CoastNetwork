package com.coastmc.leaderboards;

import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.stats.LeaderboardCalculator;
import com.coastmc.api.stats.LeaderboardEntry;
import com.coastmc.api.storage.YamlStorageProvider;
import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Computes leaderboards from the real persistent CoastStatistics YAML files.
 * Values are cached and refreshed off-thread; holograms/GUIs/placeholders all
 * read the same snapshot.
 */
public final class LeaderboardManager {
    private final LeaderboardsPlugin plugin;
    private final CoastCorePlugin core;
    private final Map<String, List<LeaderboardEntry>> cache = new ConcurrentHashMap<>();
    private final Set<String> gamemodes = ConcurrentHashMap.newKeySet();

    public LeaderboardManager(LeaderboardsPlugin plugin, CoastCorePlugin core) {
        this.plugin = plugin; this.core = core;
    }

    public String defaultGamemode() { return plugin.getConfig().getString("default-gamemode", "global"); }
    public List<String> fields() { return plugin.getConfig().getStringList("fields"); }
    public Set<String> gamemodes() { return Set.copyOf(gamemodes); }

    public List<LeaderboardEntry> top(String gamemode, String field, int limit) {
        List<LeaderboardEntry> all = cache.getOrDefault(key(gamemode, field), List.of());
        return all.stream().limit(limit).toList();
    }
    public Optional<LeaderboardEntry> entry(String gamemode, String field, int rank) {
        var list = cache.getOrDefault(key(gamemode, field), List.of());
        return rank >= 1 && rank <= list.size() ? Optional.of(list.get(rank - 1)) : Optional.empty();
    }
    private String key(String gamemode, String field) { return gamemode.toLowerCase(Locale.ROOT) + "." + field.toLowerCase(Locale.ROOT).replace('-', '_'); }

    public void refreshAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::refresh);
    }

    public void refresh() {
        Path statisticsRoot = statisticsRoot();
        if (!Files.isDirectory(statisticsRoot)) {
            plugin.getLogger().fine("Leaderboard statistics path not found yet: " + statisticsRoot);
            return;
        }
        YamlStorageProvider storage = new YamlStorageProvider(statisticsRoot);
        try {
            Map<UUID, String> names = loadNames();
            List<String> games = new ArrayList<>();
            try (Stream<Path> stream = Files.list(statisticsRoot)) {
                stream.filter(Files::isDirectory).forEach(p -> games.add(p.getFileName().toString()));
            }
            gamemodes.clear();
            gamemodes.addAll(games);
            if (!games.contains(defaultGamemode())) games.add(defaultGamemode());
            for (String game : games) {
                List<StatisticEntry> entries = new ArrayList<>();
                for (String file : storage.listSections(game)) {
                    try {
                        Map<String, Object> data = storage.loadSync(game + "/" + file);
                        if (data.isEmpty()) continue;
                        entries.add(StatisticEntry.fromMap(data));
                    } catch (Exception ex) {
                        plugin.getLogger().warning("Skipping unreadable statistic " + game + "/" + file + ": " + ex.getMessage());
                    }
                }
                for (String field : fields()) {
                    var top = LeaderboardCalculator.top(entries, field, 100,
                            uuid -> names.getOrDefault(uuid, uuid.toString().substring(0, 8)),
                            value -> formatValue(field, value));
                    cache.put(key(game, field), top);
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("Leaderboard refresh failed: " + ex.getMessage());
        } finally {
            storage.shutdown();
        }
    }

    private Map<UUID, String> loadNames() {
        Map<UUID, String> out = new HashMap<>();
        try {
            for (Map.Entry<String, Object> e : com.coastmc.api.CoastAPI.storage().loadSync("names").entrySet()) {
                try { out.put(UUID.fromString(String.valueOf(e.getValue())), e.getKey()); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return out;
    }

    private Path statisticsRoot() {
        String configured = plugin.getConfig().getString("statistics-path", "../CoastStatistics/data/statistics");
        return plugin.getDataFolder().toPath().resolve(configured).normalize();
    }

    public static String formatValue(String field, double value) {
        String f = field == null ? "" : field.toLowerCase(Locale.ROOT).replace('-', '_');
        if (f.startsWith("best_time")) {
            return value >= Double.MAX_VALUE / 2 ? "—" : com.coastmc.api.util.TimeUtil.formatMillisAsTime((long) value);
        }
        if (f.equals("accuracy")) return String.format(Locale.ROOT, "%.1f%%", value);
        if (f.equals("playtime") || f.equals("playtime_seconds")) return com.coastmc.api.util.TimeUtil.formatPlaytime((long) value);
        if (value == Math.rint(value) && Math.abs(value) < 1_000_000_000) return String.valueOf((long) value);
        return String.format(Locale.ROOT, "%.2f", value);
    }

    /** Placeholder values: leaderboard_<field>_<rank>[_name] with optional gamemode prefix. */
    public String resolvePlaceholder(String key) {
        if (key == null || !key.startsWith("leaderboard_")) return null;
        String rest = key.substring("leaderboard_".length());
        boolean nameOnly = rest.endsWith("_name");
        if (nameOnly) rest = rest.substring(0, rest.length() - 5);
        String gamemode = defaultGamemode();
        String field = rest;
        // Try gamemode_field_rank form
        int first = rest.indexOf('_');
        int last = rest.lastIndexOf('_');
        if (last > first && first > 0) {
            String maybeGame = rest.substring(0, first);
            String maybeField = rest.substring(first + 1, last);
            String maybeRank = rest.substring(last + 1);
            if (maybeRank.matches("\\d+") && (gamemodes.contains(maybeGame) || fields().contains(maybeField))) {
                gamemode = maybeGame;
                field = maybeField;
                rest = maybeField + "_" + maybeRank;
            }
        }
        int underscore = rest.lastIndexOf('_');
        if (underscore < 0) return null;
        String rankText = rest.substring(underscore + 1);
        String fieldName = rest.substring(0, underscore);
        if (!rankText.matches("\\d+")) return null;
        int rank = Integer.parseInt(rankText);
        var entry = entry(gamemode, fieldName, rank);
        if (entry.isEmpty()) return nameOnly ? "—" : "0";
        return nameOnly ? entry.get().name() : entry.get().formatted();
    }
}
