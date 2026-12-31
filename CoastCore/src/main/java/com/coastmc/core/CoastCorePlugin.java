package com.coastmc.core;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.minigame.MapRegistry;
import com.coastmc.api.permission.PermissionService;
import com.coastmc.api.placeholder.PlaceholderContext;
import com.coastmc.api.profile.ProfileService;
import com.coastmc.api.storage.YamlStorageProvider;
import com.coastmc.core.bridge.BridgeClient;
import com.coastmc.core.command.CoastCoreCommand;
import com.coastmc.core.config.CoastConfigManager;
import com.coastmc.core.gui.MenuManager;
import com.coastmc.core.hologram.HologramManager;
import com.coastmc.core.map.MapCommand;
import com.coastmc.core.map.MapManager;
import com.coastmc.core.npc.NpcManager;
import com.coastmc.core.profile.ProfileListener;
import com.coastmc.core.profile.ProfileManager;
import com.coastmc.core.scoreboard.ScoreboardManager;
import com.coastmc.core.tab.TabManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * CoastCore: the shared Paper backend core loaded on every CoastMC server.
 * Owns profiles, scoreboard/tab rendering, the GUI framework, holograms, NPCs,
 * maps and the proxy bridge client; feature modules plug into these services.
 */
public final class CoastCorePlugin extends JavaPlugin {
    private static CoastCorePlugin instance;

    private CoastConfigManager configManager;
    private ProfileManager profiles;
    private ScoreboardManager scoreboards;
    private TabManager tab;
    private MenuManager menus;
    private HologramManager holograms;
    private NpcManager npcs;
    private MapManager maps;
    private BridgeClient bridge;
    private int playtimeTick = 0;

    public static CoastCorePlugin instance() { return instance; }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        configManager = new CoastConfigManager(this);
        configManager.ensureDefaults("config.yml", "messages.yml", "scoreboard.yml", "tablist.yml");

        YamlStorageProvider storage = new YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        CoastAPI.initialize(storage);

        profiles = new ProfileManager(this);
        scoreboards = new ScoreboardManager(this);
        scoreboards.loadDefaults();
        tab = new TabManager(this);
        tab.loadDefaults();
        menus = new MenuManager(this);
        holograms = new HologramManager(this);
        npcs = new NpcManager(this);
        maps = new MapManager();
        maps.load();
        bridge = new BridgeClient(this);

        registerBuiltinPlaceholders();

        Bukkit.getPluginManager().registerEvents(new ProfileListener(this), this);
        Bukkit.getPluginManager().registerEvents(menus, this);
        Bukkit.getPluginManager().registerEvents(npcs, this);
        Bukkit.getPluginManager().registerEvents(new com.coastmc.core.profile.PlayerQuitCleanupListener(this), this);

        registerCommand("coastcore", new CoastCoreCommand(this));
        registerCommand("map", new MapCommand(this, maps));

        var services = Bukkit.getServicesManager();
        services.register(ProfileService.class, profiles, this, ServicePriority.Normal);
        services.register(MapRegistry.class, maps.registry(), this, ServicePriority.Normal);
        services.register(PlaceholderServiceFacade.class, new PlaceholderServiceFacade(this), this, ServicePriority.Normal);

        bridge.registerChannels();
        bridge.registerReloadHandler("coastcore", this::reloadAllConfigs);

        // Load world-bound content after the server has finished starting worlds.
        Bukkit.getScheduler().runTask(this, () -> {
            holograms.load();
            npcs.load();
        });

        long scoreboardTicks = Math.max(1, getConfig().getLong("scoreboard.refresh-ticks", 20));
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            try { scoreboards.refreshAll(); } catch (Exception ex) { getLogger().warning("Scoreboard refresh failed: " + ex.getMessage()); }
        }, 20L, scoreboardTicks);

        long tabTicks = Math.max(1, getConfig().getLong("tab.refresh-ticks", 100));
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            try { tab.refreshAll(); } catch (Exception ex) { getLogger().warning("Tab refresh failed: " + ex.getMessage()); }
        }, 40L, tabTicks);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            playtimeTick++;
            profiles.tickPlaytime(playtimeTick);
        }, 1200L, 1200L);

        Bukkit.getScheduler().runTaskTimer(this, holograms::refreshAll, 60L, 60L);
        Bukkit.getScheduler().runTaskTimer(this, holograms::refreshVisibility, 40L, 40L);

        long heartbeatSeconds = Math.max(5, getConfig().getLong("bridge.heartbeat-seconds", 15));
        Bukkit.getScheduler().runTaskTimer(this, bridge::sendHeartbeat, heartbeatSeconds * 20L, heartbeatSeconds * 20L);

        // Ask the proxy for a server snapshot shortly after players arrive.
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            Bukkit.getOnlinePlayers().stream().findFirst().ifPresent(p -> {
                if (bridge.statusAgeMillis() > 60_000) bridge.requestStatus(p);
            });
        }, 200L, 1200L);

        getLogger().info("CoastCore enabled on " + profiles.serverName() + " (" + profiles.serverType() + ").");
    }

    private void registerCommand(String name, org.bukkit.command.CommandExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("Command '" + name + "' is not declared in plugin.yml");
            return;
        }
        command.setExecutor(executor);
        if (executor instanceof org.bukkit.command.TabCompleter completer) command.setTabCompleter(completer);
    }

    private void registerBuiltinPlaceholders() {
        CoastAPI.placeholders().registerProvider((key, ctx) -> {
            Player player = ctx == null || ctx.playerUuid() == null ? null : Bukkit.getPlayer(ctx.playerUuid());
            return switch (key) {
                case "player_name" -> player == null ? "" : player.getName();
                case "player_uuid" -> ctx == null || ctx.playerUuid() == null ? "" : ctx.playerUuid().toString();
                case "player_ping" -> player == null ? "0" : String.valueOf(player.getPing());
                case "player_server", "server_name" -> profiles.serverName();
                case "server_online" -> String.valueOf(Bukkit.getOnlinePlayers().size());
                case "server_max" -> String.valueOf(Bukkit.getMaxPlayers());
                case "server_type", "gamemode_name" -> profiles.serverType().toLowerCase(java.util.Locale.ROOT);
                case "gamemode_players" -> String.valueOf(Bukkit.getOnlinePlayers().size());
                case "network_online" -> {
                    var snapshot = bridge.statusSnapshot();
                    yield snapshot.isEmpty() ? String.valueOf(Bukkit.getOnlinePlayers().size())
                            : String.valueOf(snapshot.values().stream().mapToInt(BridgeClient.ServerStatus::players).sum());
                }
                case "network_servers" -> {
                    var snapshot = bridge.statusSnapshot();
                    yield String.valueOf(snapshot.isEmpty() ? 1 : snapshot.size());
                }
                case "player_playtime" -> {
                    if (player == null) yield "";
                    var profile = profiles.cached(player.getUniqueId()).orElse(null);
                    yield profile == null ? "0s" : com.coastmc.api.util.TimeUtil.formatPlaytime(profile.getTotalPlaytimeSeconds());
                }
                case "player_rank", "rank_name" -> {
                    if (player == null) yield "";
                    var ranks = tab.rankProvider();
                    yield ranks == null ? "Default" : safeRank(ranks, player);
                }
                case "player_prefix", "rank_prefix" -> {
                    if (player == null) yield "";
                    var ranks = tab.rankProvider();
                    yield ranks == null ? "" : safePrefix(ranks, player);
                }
                case "player_suffix", "rank_suffix" -> {
                    if (player == null) yield "";
                    var ranks = tab.rankProvider();
                    yield ranks == null ? "" : safeSuffix(ranks, player);
                }
                default -> null;
            };
        });
    }

    private String safeRank(com.coastmc.core.api.RankInfoProvider ranks, Player player) {
        try { String v = ranks.primaryGroup(player); return v == null ? "" : v; } catch (Exception e) { return ""; }
    }
    private String safePrefix(com.coastmc.core.api.RankInfoProvider ranks, Player player) {
        try { String v = ranks.prefix(player); return v == null ? "" : v; } catch (Exception e) { return ""; }
    }
    private String safeSuffix(com.coastmc.core.api.RankInfoProvider ranks, Player player) {
        try { String v = ranks.suffix(player); return v == null ? "" : v; } catch (Exception e) { return ""; }
    }

    /** Placeholder values for scoreboard/tab/holograms: builtins plus per-call extras, %-expanded. */
    public Map<String, String> placeholderValues(Player player, Map<String, String> extra) {
        Map<String, String> values = new HashMap<>();
        if (extra != null) values.putAll(extra);
        Integer online = null;
        // Resolve through the unified placeholder service by building a probe context.
        PlaceholderContext ctx = new PlaceholderContext(player == null ? null : player.getUniqueId());
        for (Map.Entry<String, String> e : values.entrySet()) ctx.put(e.getKey(), e.getValue());
        values.put("player_name", player == null ? "" : player.getName());
        values.put("player_uuid", player == null ? "" : player.getUniqueId().toString());
        values.put("player_ping", player == null ? "0" : String.valueOf(player.getPing()));
        values.put("server_name", profiles.serverName());
        values.put("player_server", profiles.serverName());
        values.put("server_online", String.valueOf(Bukkit.getOnlinePlayers().size()));
        values.put("server_max", String.valueOf(Bukkit.getMaxPlayers()));
        values.put("gamemode_name", profiles.serverType().toLowerCase(java.util.Locale.ROOT));
        values.put("gamemode_players", String.valueOf(Bukkit.getOnlinePlayers().size()));
        var snapshot = bridge.statusSnapshot();
        values.put("network_online", String.valueOf(snapshot.isEmpty() ? Bukkit.getOnlinePlayers().size()
                : snapshot.values().stream().mapToInt(BridgeClient.ServerStatus::players).sum()));
        values.put("network_servers", String.valueOf(Math.max(1, snapshot.size())));
        if (player != null) {
            profiles.cached(player.getUniqueId()).ifPresent(profile -> {
                values.put("player_playtime", com.coastmc.api.util.TimeUtil.formatPlaytime(profile.getTotalPlaytimeSeconds()));
                values.put("player_first_join", com.coastmc.api.util.TimeUtil.formatDate(profile.getFirstLogin()));
            });
            var ranks = tab.rankProvider();
            if (ranks != null) {
                values.put("player_rank", safeRank(ranks, player));
                values.put("rank_name", safeRank(ranks, player));
                values.put("player_prefix", safePrefix(ranks, player));
                values.put("rank_prefix", safePrefix(ranks, player));
                values.put("player_suffix", safeSuffix(ranks, player));
                values.put("rank_suffix", safeSuffix(ranks, player));
            } else {
                values.put("player_rank", "Default");
                values.put("rank_name", "Default");
                values.put("player_prefix", "");
                values.put("rank_prefix", "");
                values.put("player_suffix", "");
                values.put("rank_suffix", "");
            }
        }
        if (player != null) {
            for (String key : java.util.List.of("player_name", "player_uuid", "player_ping", "player_server", "server_name",
                    "server_online", "server_max", "gamemode_name", "gamemode_players", "network_online", "network_servers",
                    "player_playtime", "player_rank", "rank_name", "player_prefix", "rank_prefix", "player_suffix", "rank_suffix")) {
                String resolved = CoastAPI.placeholders().resolve("%" + key + "%", ctx);
                if (resolved != null && !resolved.startsWith("%")) values.put(key, resolved);
            }
        }
        return values;
    }

    public String resolve(String template, Player player) {
        return CoastAPI.placeholders().resolve(template, new PlaceholderContext(player == null ? null : player.getUniqueId()));
    }

    public synchronized void reloadAllConfigs() {
        reloadConfig();
        configManager.reloadAll();
        scoreboards.loadDefaults();
        tab.loadDefaults();
        scoreboards.refreshAll();
        tab.refreshAll();
        holograms.load();
        npcs.load();
        maps.load();
        getLogger().info("CoastCore configurations reloaded.");
    }

    @Override
    public void onDisable() {
        try { profiles.saveAllSync(); } catch (Exception ignored) {}
        try { holograms.shutdown(); } catch (Exception ignored) {}
        try { npcs.shutdown(); } catch (Exception ignored) {}
        try { bridge.unregisterChannels(); } catch (Exception ignored) {}
        Bukkit.getScheduler().cancelTasks(this);
        try { CoastAPI.storage().shutdown(); } catch (Exception ignored) {}
        instance = null;
        getLogger().info("CoastCore disabled.");
    }

    public CoastConfigManager configManager() { return configManager; }
    public ProfileManager profiles() { return profiles; }
    public ScoreboardManager scoreboards() { return scoreboards; }
    public TabManager tab() { return tab; }
    public MenuManager menus() { return menus; }
    public HologramManager holograms() { return holograms; }
    public NpcManager npcs() { return npcs; }
    public MapManager maps() { return maps; }
    public BridgeClient bridgeClient() { return bridge; }
}
