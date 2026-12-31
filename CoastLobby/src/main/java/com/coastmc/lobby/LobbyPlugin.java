package com.coastmc.lobby;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public final class LobbyPlugin extends JavaPlugin {
    private LobbyManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new LobbyManager(this, core, storage);
        var admin = new LobbyAdminCommand(this);
        for (String name : java.util.List.of("lobbyadmin", "lobbysetspawn")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(admin); cmd.setTabCompleter(admin); }
        }
        Bukkit.getPluginManager().registerEvents(new LobbyProtectionListener(this), this);
        if (core != null) core.bridgeClient().registerReloadHandler("coastlobby", () -> reloadConfig());
        getLogger().info("CoastLobby enabled (spawn " + (manager.spawn().isPresent() ? "loaded" : "not set — use /lobbyadmin setspawn") + ").");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public LobbyManager manager() { return manager; }

    public java.io.File configFile() { return new File(getDataFolder(), "config.yml"); }
}
