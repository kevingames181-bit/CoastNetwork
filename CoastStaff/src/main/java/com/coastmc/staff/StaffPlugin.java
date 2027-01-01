package com.coastmc.staff;

import com.coastmc.api.CoastAPI;
import com.coastmc.api.punishment.PlayerBannedEvent;
import com.coastmc.core.CoastCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class StaffPlugin extends JavaPlugin {
    private StaffManager manager;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new StaffManager(this, core, storage);
        var commands = new StaffCommands(this);
        for (String name : List.of("staff", "staffchat", "vanish", "freeze", "invsee", "endersee", "tp", "tphere", "tpall", "clearchat", "alert", "stafflist", "staffhistory")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(commands); cmd.setTabCompleter(commands); }
        }
        Bukkit.getPluginManager().registerEvents(new StaffListener(this), this);
        CoastAPI.events().register(PlayerBannedEvent.class, event -> {
            manager.onBanned(event.uuid());
            manager.announceBan(event.uuid());
        });
        if (core != null) {
            core.profiles().registerHideRule((viewer, target) ->
                    manager.isVanished(target.getUniqueId()) && !viewer.equals(target)
                            && !viewer.hasPermission("coast.staff.see-vanished"));
            core.bridgeClient().registerReloadHandler("coaststaff", () -> reloadConfig());
        }
        getLogger().info("CoastStaff enabled.");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    java.util.List<String> names(org.bukkit.command.CommandSender sender, String prefix) { return core.profiles().completeNames(sender, prefix); }
    public StaffManager manager() { return manager; }
}
