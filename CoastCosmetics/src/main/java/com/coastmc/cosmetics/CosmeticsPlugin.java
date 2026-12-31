package com.coastmc.cosmetics;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;

public final class CosmeticsPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {
    private CosmeticManager manager;
    private CosmeticMenus menus;
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        var storage = new com.coastmc.api.storage.YamlStorageProvider(new File(getDataFolder(), "data").toPath());
        manager = new CosmeticManager(this, core, storage);
        menus = new CosmeticMenus(this, core);
        for (String name : List.of("cosmetics", "gadget")) {
            var cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        }
        Bukkit.getPluginManager().registerEvents(new CosmeticsListener(this), this);
        Bukkit.getServicesManager().register(CosmeticService.class, manager, this, ServicePriority.Normal);
        Bukkit.getScheduler().runTaskTimer(this, manager::tickTrails, 10L, 4L);
        if (core != null) core.bridgeClient().registerReloadHandler("coastcosmetics", () -> { reloadConfig(); manager.loadDefinitions(); });
        getLogger().info("CoastCosmetics enabled (" + manager.registry().all().size() + " cosmetics, " + manager.gadgets().size() + " gadgets).");
    }

    @Override public void onDisable() { if (manager != null) manager.shutdown(); }
    public CosmeticManager manager() { return manager; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
        if (command.getName().equalsIgnoreCase("cosmetics")) {
            menus.openCategories(player);
            return true;
        }
        if (args.length < 1) {
            player.sendMessage(ChatUtil.message("<gray>Usage: /gadget <id> — available: "
                    + String.join(", ", manager.gadgets().stream().map(g -> g.id()).toList()) + "</gray>"));
            return true;
        }
        var gadget = manager.gadget(args[0]).orElse(null);
        if (gadget == null) { player.sendMessage(ChatUtil.message("<red>Unknown gadget: " + args[0] + "</red>")); return true; }
        if (!gadget.permission().isBlank() && !player.hasPermission(gadget.permission())) {
            player.sendMessage(ChatUtil.message("<red>Locked gadget.</red>"));
            return true;
        }
        player.getInventory().addItem(manager.gadgetItem(gadget));
        player.sendMessage(ChatUtil.message("<green>Gadget received. Right-click it to use.</green>"));
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("gadget") && args.length == 1) {
            String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
            return manager.gadgets().stream().map(CosmeticManager.Gadget::id)
                    .filter(id -> id.toLowerCase(java.util.Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }
}
