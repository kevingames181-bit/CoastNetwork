package com.coastmc.leaderboards;

import com.coastmc.api.CoastAPI;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class LeaderboardsPlugin extends JavaPlugin {
    private CoastCorePlugin core;
    private LeaderboardManager manager;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        manager = new LeaderboardManager(this, core);
        PluginCommand cmd = getCommand("leaderboard");
        var commands = new LeaderboardCommands(this);
        if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        CoastAPI.placeholders().registerProvider((key, ctx) -> manager.resolvePlaceholder(key));
        manager.refreshAsync();
        long period = Math.max(10, getConfig().getLong("refresh-seconds", 60));
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, manager::refresh, period * 20L, period * 20L);
        if (core != null) core.bridgeClient().registerReloadHandler("coastleaderboards", () -> { reloadConfig(); manager.refreshAsync(); });
        getLogger().info("CoastLeaderboards enabled.");
    }

    public LeaderboardManager manager() { return manager; }
    public CoastCorePlugin core() { return core; }
}
