package com.coastmc.npc;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class NpcPlugin extends JavaPlugin {
    private NpcManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        if (!new java.io.File(getDataFolder(), "npcs.yml").exists()) saveResource("npcs.yml", false);
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        manager = new NpcManager(this, core);
        PluginCommand cmd = getCommand("npc");
        var commands = new NpcCommands(this);
        if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        Bukkit.getPluginManager().registerEvents(new NpcListener(manager), this);
        Bukkit.getScheduler().runTaskLater(this, () -> manager.spawnAll(), 20L);
        if (core != null) core.bridgeClient().registerReloadHandler("coastnpc", () -> { manager.load(); manager.spawnAll(); });
        getLogger().info("CoastNPC enabled (" + manager.all().size() + " NPCs).");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public NpcManager manager() { return manager; }
}
