package com.coastmc.queue;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class QueuePlugin extends JavaPlugin {
    private CoastCorePlugin core;
    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var commands = new QueueCommands(this, core);
        for (String name : java.util.List.of("queue", "queuemenu")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        if (core != null) core.bridgeClient().registerReloadHandler("coastqueue", () -> reloadConfig());
        getLogger().info("CoastQueue (backend) enabled. Note: when connected via CoastProxy, the proxy /queue command takes precedence.");
    }
}
