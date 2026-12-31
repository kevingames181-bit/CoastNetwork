package com.coastmc.servermanager;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerManagerPlugin extends JavaPlugin {
    private ServerRegistryManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        if (!getDataFolder().exists()) saveResource("servers.yml", false);
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        manager = new ServerRegistryManager(this);
        manager.load();
        PluginCommand cmd = getCommand("servermanager");
        var executor = new ServerManagerCommand(this);
        if (cmd != null) { cmd.setExecutor(executor); cmd.setTabCompleter(executor); }
        long period = Math.max(2, getConfig().getLong("health.ping-seconds", 15));
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, manager::pingAllAsync, 20L, period * 20L);
        if (core != null) core.bridgeClient().registerReloadHandler("coastservermanager", () -> { reloadConfig(); manager.load(); });
        getLogger().info("CoastServerManager enabled (" + manager.all().size() + " servers mirrored).");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public ServerRegistryManager manager() { return manager; }
}
