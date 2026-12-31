package com.coastmc.player;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class PlayerPlugin extends JavaPlugin {
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var commands = new PlayerCommands(this, core);
        for (String name : List.of("whois", "seen", "find", "playtime", "settings", "coasthelp")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        if (core != null) core.bridgeClient().registerReloadHandler("coastplayer", () -> reloadConfig());
        getLogger().info("CoastPlayer enabled.");
    }
}
