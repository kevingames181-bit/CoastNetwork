package com.coastmc.tab;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * Registers tab-list header/footer layouts from config.yml into the core
 * TabManager. Rank prefixes/suffixes and sort order come from the
 * RankInfoProvider registered by CoastPermissions (soft dependency).
 */
public final class TabPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {
    private CoastCorePlugin core;
    private final Set<String> layoutNames = new TreeSet<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        if (core == null) {
            getLogger().severe("CoastCore is required but was not found; disabling CoastTab.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        registerLayouts();
        var cmd = getCommand("tablist");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        core.bridgeClient().registerReloadHandler("coasttab", this::reloadLayouts);
        getLogger().info("CoastTab enabled (" + layoutNames.size() + " layouts, rank provider "
                + (core.tab().rankProvider() != null ? "present" : "absent (plain names)") + ").");
    }

    public synchronized void registerLayouts() {
        layoutNames.clear();
        var layouts = getConfig().getConfigurationSection("layouts");
        if (layouts != null) {
            for (String name : layouts.getKeys(false)) {
                String path = "layouts." + name;
                core.tab().registerLayout(name, new com.coastmc.core.tab.TabManager.Layout(
                        getConfig().getStringList(path + ".header"),
                        getConfig().getStringList(path + ".footer")));
                layoutNames.add(name.toLowerCase(Locale.ROOT));
            }
        }
        String active = getConfig().getString("active-layout", "default");
        if (active != null && layoutNames.contains(active.toLowerCase(Locale.ROOT))) {
            core.tab().setActiveLayout(active);
        }
        core.tab().refreshAll();
    }

    private void reloadLayouts() {
        reloadConfig();
        registerLayouts();
    }

    private void toggle(Player player) {
        var profileOpt = core.profiles().cached(player.getUniqueId());
        if (profileOpt.isEmpty()) {
            player.sendMessage(ChatUtil.message("<gray>Your profile is still loading — try again in a moment.</gray>"));
            return;
        }
        var profile = profileOpt.get();
        boolean now = !profile.getPreferences().isTabVisible();
        profile.getPreferences().setTabVisible(now);
        core.profiles().save(profile);
        core.tab().refreshAll();
        player.sendMessage(ChatUtil.message("<gray>Tab list <white>" + (now ? "shown" : "hidden") + "</white>.</gray>"));
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "info";
        switch (sub) {
            case "toggle" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                toggle(p);
            }
            case "info" -> {
                sender.sendMessage(ChatUtil.message("<gray>Active tab layout: <#C084FC>" + core.tab().activeLayout() + "</#C084FC>"
                        + (core.tab().rankProvider() == null ? " <gray>(no rank provider installed)</gray>" : "")));
                if (sender instanceof Player p) toggle(p);
            }
            case "list" -> sender.sendMessage(ChatUtil.message(
                    "<gray>Tab layouts: <#C084FC>" + String.join(", ", layoutNames) + "</#C084FC></gray>"));
            case "layout" -> {
                if (!sender.hasPermission("coast.tab.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /tablist layout <name></gray>")); return true; }
                String name = args[1].toLowerCase(Locale.ROOT);
                if (!layoutNames.contains(name)) { sender.sendMessage(ChatUtil.message("<red>Unknown layout: " + name + "</red>")); return true; }
                core.tab().setActiveLayout(name);
                core.tab().refreshAll();
                sender.sendMessage(ChatUtil.message("<green>Active tab layout: " + name + "</green>"));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.tab.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                reloadConfig();
                registerLayouts();
                sender.sendMessage(ChatUtil.message("<green>Tab layouts reloaded.</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /tablist [toggle|list|layout <name>|reload]</gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("toggle", "list", "layout", "reload").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("layout")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return layoutNames.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
