package com.coastmc.punishments;

import com.coastmc.api.punishment.PunishmentService;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class PunishmentsPlugin extends JavaPlugin {
    private PunishmentManager manager;
    private PunishmentCommands commands;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new PunishmentManager(this, storage);
        commands = new PunishmentCommands(this);
        for (String name : List.of("ban", "tempban", "unban", "mute", "tempmute", "unmute", "kick", "warn", "history", "banlist", "punish", "report", "reports")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        Bukkit.getPluginManager().registerEvents(new PunishmentListener(this), this);
        Bukkit.getServicesManager().register(PunishmentService.class, manager, this, ServicePriority.Normal);
        if (core != null) core.bridgeClient().registerReloadHandler("coastpunishments", () -> { reloadConfig(); manager.reloadNames(); });
        getLogger().info("CoastPunishments enabled.");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }

    public CoastCorePlugin core() { return core; }
    public PunishmentManager manager() { return manager; }
    public PunishmentCommands commands() { return commands; }
}
