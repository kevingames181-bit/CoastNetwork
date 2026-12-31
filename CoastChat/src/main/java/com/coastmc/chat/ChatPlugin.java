package com.coastmc.chat;

import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class ChatPlugin extends JavaPlugin {
    private ChatManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new ChatManager(this, core, storage);
        var commands = new ChatCommands(this, core);
        for (String name : List.of("msg", "reply", "r", "ignore", "chat", "globalchat")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        Bukkit.getPluginManager().registerEvents(new ChatListener(this), this);
        if (core != null) core.bridgeClient().registerReloadHandler("coastchat", () -> reloadConfig());
        getLogger().info("CoastChat enabled.");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public ChatManager manager() { return manager; }
}
