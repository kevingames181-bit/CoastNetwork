package com.coastmc.holograms;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class HologramsPlugin extends JavaPlugin {
    private HologramManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        if (!new java.io.File(getDataFolder(), "holograms.yml").exists()) saveResource("holograms.yml", false);
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        manager = new HologramManager(this, core);
        PluginCommand cmd = getCommand("hologram");
        var commands = new HologramCommands(this);
        if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        Bukkit.getScheduler().runTaskLater(this, () -> manager.spawnAll(), 20L);
        long period = Math.max(1, getConfig().getLong("update-seconds", 5));
        Bukkit.getScheduler().runTaskTimer(this, () -> manager.refreshAll(), period * 20L, period * 20L);
        if (core != null) core.bridgeClient().registerReloadHandler("coastholograms", () -> { manager.load(); manager.spawnAll(); });
        getLogger().info("CoastHolograms enabled (" + manager.all().size() + " holograms).");
    }

    public HologramManager manager() { return manager; }
}
