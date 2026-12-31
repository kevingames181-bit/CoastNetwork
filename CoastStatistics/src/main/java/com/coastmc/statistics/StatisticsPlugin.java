package com.coastmc.statistics;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.stats.StatisticsService;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Locale;
import java.util.UUID;

/**
 * Statistics service + /stats GUI. Death tracking is opt-in (games normally
 * report eliminations/deaths through the API themselves to avoid double counting).
 */
public final class StatisticsPlugin extends JavaPlugin implements Listener {
    private CoastCorePlugin core;
    private StatisticsManager manager;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new StatisticsManager(this, storage);
        PluginCommand cmd = getCommand("stats");
        var commands = new StatsCommands(this);
        if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        Bukkit.getServicesManager().register(StatisticsService.class, manager, this, ServicePriority.Normal);
        Bukkit.getPluginManager().registerEvents(this, this);
        CoastAPI.placeholders().registerProvider((key, ctx) -> resolveStatPlaceholder(key, ctx == null ? null : ctx.playerUuid()));
        if (core != null) core.bridgeClient().registerReloadHandler("coaststatistics", () -> reloadConfig());
        getLogger().info("CoastStatistics enabled (gamemodes: " + manager.gamemodes() + ").");
    }

    private String resolveStatPlaceholder(String key, UUID uuid) {
        if (uuid == null || key == null || !key.startsWith("stats_")) return null;
        String rest = key.substring("stats_".length());
        String gamemode = manager.defaultGamemode();
        String field = rest;
        // %stats_<gamemode>_<field>%
        int split = rest.indexOf('_');
        if (split > 0) {
            String maybeGame = rest.substring(0, split);
            String maybeField = rest.substring(split + 1);
            if (manager.gamemodes().contains(maybeGame) && StatisticsManager.KNOWN_FIELDS.contains(maybeField.replace('-', '_'))) {
                gamemode = maybeGame;
                field = maybeField;
            }
        }
        var cached = manager.cached(uuid, gamemode);
        if (cached.isEmpty()) return "0";
        StatisticEntry entry = cached.get();
        double value = entry.getValue(field);
        return StatisticsManager.formatValue(field, value);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (!getConfig().getBoolean("track-deaths.enabled", false)) return;
        String world = event.getEntity().getWorld().getName();
        if (!getConfig().getStringList("track-deaths.worlds").contains(world)) return;
        String game = getConfig().getString("track-deaths.gamemode", "global");
        manager.recordDeath(event.getEntity().getUniqueId(), game);
        Player killer = event.getEntity().getKiller();
        if (killer != null) manager.recordElimination(killer.getUniqueId(), game);
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public StatisticsManager manager() { return manager; }
    public CoastCorePlugin core() { return core; }
}
