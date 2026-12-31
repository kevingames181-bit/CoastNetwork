package com.coastmc.statistics;

import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.stats.LeaderboardCalculator;
import com.coastmc.api.stats.LeaderboardEntry;
import com.coastmc.api.stats.StatisticsService;
import com.coastmc.api.storage.StorageProvider;
import com.coastmc.api.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Per-gamemode statistics persisted as data/statistics/&lt;gamemode&gt;/&lt;uuid&gt;.yml.
 * One entry per (player, gamemode); games register custom fields with addCustom.
 * All mutations run off the main thread on the storage executor.
 */
public final class StatisticsManager implements StatisticsService {
    static final List<String> KNOWN_FIELDS = List.of(
            "games_played", "games_won", "games_lost", "wins", "losses", "played",
            "eliminations", "kills", "deaths", "best_time", "accuracy", "playtime", "win_rate", "kd");

    private final JavaPlugin plugin;
    private final StorageProvider storage;
    private final Map<String, Map<UUID, StatisticEntry>> cache = new ConcurrentHashMap<>();
    private final Set<String> gamemodes = ConcurrentHashMap.newKeySet();

    public StatisticsManager(JavaPlugin plugin, StorageProvider storage) {
        this.plugin = plugin; this.storage = storage;
        gamemodes.add(plugin.getConfig().getString("default-gamemode", "global"));
        try { gamemodes.addAll(storage.listSections("statistics")); } catch (Exception ignored) {}
    }

    public void registerGamemode(String gamemode) { if (gamemode != null && !gamemode.isBlank()) gamemodes.add(gamemode.toLowerCase(Locale.ROOT)); }
    public Set<String> gamemodes() { return Set.copyOf(gamemodes); }
    public String defaultGamemode() { return plugin.getConfig().getString("default-gamemode", "global"); }

    private String section(String gamemode, UUID uuid) { return "statistics/" + gamemode.toLowerCase(Locale.ROOT) + "/" + uuid; }

    private StatisticEntry loadEntry(UUID uuid, String gamemode) {
        String game = gamemode.toLowerCase(Locale.ROOT);
        registerGamemode(game);
        Map<UUID, StatisticEntry> byPlayer = cache.computeIfAbsent(game, k -> new ConcurrentHashMap<>());
        StatisticEntry hit = byPlayer.get(uuid);
        if (hit != null) return hit;
        Map<String, Object> data = storage.loadSync(section(game, uuid));
        StatisticEntry entry = data.isEmpty() ? new StatisticEntry(uuid, game) : StatisticEntry.fromMap(data);
        entry.setUuid(uuid);
        entry.setGamemode(game);
        byPlayer.put(uuid, entry);
        return entry;
    }

    private void saveEntry(StatisticEntry entry) {
        storage.saveSync(section(entry.getGamemode(), entry.getUuid()), entry.toMap());
    }

    public CompletableFuture<Void> mutatePublic(UUID uuid, String gamemode, Consumer<StatisticEntry> mutator) { return mutate(uuid, gamemode, mutator); }
    private CompletableFuture<Void> mutate(UUID uuid, String gamemode, Consumer<StatisticEntry> mutator) {
        return CompletableFuture.runAsync(() -> {
            StatisticEntry entry = loadEntry(uuid, gamemode);
            synchronized (entry) {
                mutator.accept(entry);
                saveEntry(entry);
            }
        });
    }

    @Override public CompletableFuture<StatisticEntry> get(UUID uuid, String gamemode) {
        return CompletableFuture.supplyAsync(() -> loadEntry(uuid, gamemode));
    }
    /** Synchronous cache access for placeholders/GUI (loads on first use; call off main thread ideally). */
    public StatisticEntry getSync(UUID uuid, String gamemode) { return loadEntry(uuid, gamemode); }
    public Optional<StatisticEntry> cached(UUID uuid, String gamemode) {
        Map<UUID, StatisticEntry> byPlayer = cache.get(gamemode.toLowerCase(Locale.ROOT));
        return byPlayer == null ? Optional.empty() : Optional.ofNullable(byPlayer.get(uuid));
    }

    @Override public CompletableFuture<Void> recordPlayed(UUID uuid, String gamemode) { return mutate(uuid, gamemode, e -> e.setGamesPlayed(e.getGamesPlayed() + 1)); }
    @Override public CompletableFuture<Void> recordWin(UUID uuid, String gamemode) { return mutate(uuid, gamemode, e -> e.setGamesWon(e.getGamesWon() + 1)); }
    @Override public CompletableFuture<Void> recordLoss(UUID uuid, String gamemode) { return mutate(uuid, gamemode, e -> e.setGamesLost(e.getGamesLost() + 1)); }
    @Override public CompletableFuture<Void> recordElimination(UUID uuid, String gamemode) { return mutate(uuid, gamemode, e -> e.setEliminations(e.getEliminations() + 1)); }
    @Override public CompletableFuture<Void> recordDeath(UUID uuid, String gamemode) { return mutate(uuid, gamemode, e -> e.setDeaths(e.getDeaths() + 1)); }
    @Override public CompletableFuture<Void> recordBestTime(UUID uuid, String gamemode, long millis) {
        return mutate(uuid, gamemode, e -> { if (e.getBestTimeMillis() == null || millis < e.getBestTimeMillis()) e.setBestTimeMillis(millis); });
    }
    @Override public CompletableFuture<Void> recordAccuracy(UUID uuid, String gamemode, double accuracy) {
        return mutate(uuid, gamemode, e -> e.setAccuracy(accuracy));
    }
    @Override public CompletableFuture<Void> addCustom(UUID uuid, String gamemode, String key, double value) {
        return mutate(uuid, gamemode, e -> e.getCustom().merge(key, value, Double::sum));
    }
    @Override public CompletableFuture<Void> addPlaytime(UUID uuid, String gamemode, long seconds) {
        return mutate(uuid, gamemode, e -> e.setPlaytimeSeconds(e.getPlaytimeSeconds() + Math.max(0, seconds)));
    }

    @Override public CompletableFuture<Map<String, StatisticEntry>> snapshot(String gamemode) {
        return CompletableFuture.supplyAsync(() -> {
            String game = gamemode.toLowerCase(Locale.ROOT);
            Map<String, StatisticEntry> out = new LinkedHashMap<>();
            for (String file : storage.listSections("statistics/" + game)) {
                try {
                    UUID uuid = UUID.fromString(file);
                    out.put(file, loadEntry(uuid, game));
                } catch (Exception ignored) {}
            }
            return out;
        });
    }

    @Override public CompletableFuture<List<LeaderboardEntry>> top(String gamemode, String field, int limit) {
        return snapshot(gamemode).thenApply(map -> LeaderboardCalculator.top(map.values(), field, limit,
                uuid -> {
                    OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
                    return op != null && op.getName() != null ? op.getName() : shortId(uuid);
                },
                value -> formatValue(field, value)));
    }

    public static String formatValue(String field, double value) {
        if (field == null) return formatNumber(value);
        String f = field.toLowerCase(Locale.ROOT).replace('-', '_');
        if (f.startsWith("best_time")) {
            if (value >= Double.MAX_VALUE / 2) return "—";
            return TimeUtil.formatMillisAsTime((long) value);
        }
        if (f.equals("accuracy") || f.equals("win_rate")) return String.format(Locale.ROOT, "%.1f%%", value <= 1.0 && f.equals("win_rate") ? value * 100 : value);
        if (f.equals("kd") || f.equals("kdr")) return String.format(Locale.ROOT, "%.2f", value);
        if (f.equals("playtime") || f.equals("playtime_seconds")) return TimeUtil.formatPlaytime((long) value);
        return formatNumber(value);
    }

    public static String formatNumber(double value) {
        if (Double.isNaN(value)) return "0";
        if (value == Math.rint(value) && Math.abs(value) < 1_000_000_000) return String.valueOf((long) value);
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private String shortId(UUID uuid) { return uuid.toString().substring(0, 8); }

    public void shutdown() { storage.shutdown(); }
}
