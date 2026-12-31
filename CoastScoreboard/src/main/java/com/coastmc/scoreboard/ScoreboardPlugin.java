package com.coastmc.scoreboard;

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
 * Registers sidebar layouts from this module's config.yml into the core
 * ScoreboardManager (the core owns rendering, permission-conditional lines
 * "[perm:node] ..." and " | " animation frames).
 */
public final class ScoreboardPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {
    private CoastCorePlugin core;

    @Override public void onEnable() {
        saveDefaultConfig();
        core = (CoastCorePlugin) Bukkit.getPluginManager().getPlugin("CoastCore");
        if (core == null) {
            getLogger().severe("CoastCore is required but was not found; disabling CoastScoreboard.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        registerLayouts();
        for (String name : List.of("scoreboard", "sidebar")) {
            var cmd = getCommand(name);
            if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        }
        core.bridgeClient().registerReloadHandler("coastscoreboard", this::reloadLayouts);
        getLogger().info("CoastScoreboard enabled (" + core.scoreboards().layoutNames().size() + " layouts).");
    }

    public synchronized void registerLayouts() {
        var layouts = getConfig().getConfigurationSection("layouts");
        if (layouts != null) {
            for (String name : layouts.getKeys(false)) {
                String path = "layouts." + name;
                core.scoreboards().registerLayout(name, new com.coastmc.core.scoreboard.ScoreboardManager.Layout(
                        getConfig().getString(path + ".title", "<#A855F7><bold>CoastMC</bold>"),
                        getConfig().getStringList(path + ".lines"),
                        getConfig().getBoolean(path + ".animated", true)));
            }
        }
        String active = getConfig().getString("active-layout", "default");
        if (active != null && core.scoreboards().layoutNames().contains(active.toLowerCase(Locale.ROOT))) {
            core.scoreboards().setActiveLayout(active);
        }
        core.scoreboards().refreshAll();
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
        boolean now = !profile.getPreferences().isScoreboardVisible();
        profile.getPreferences().setScoreboardVisible(now);
        core.profiles().save(profile);
        core.scoreboards().refresh(player);
        player.sendMessage(ChatUtil.message("<gray>Scoreboard <white>" + (now ? "shown" : "hidden") + "</white>.</gray>"));
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = command.getName().equalsIgnoreCase("sidebar") ? "toggle"
                : (args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "info");
        switch (sub) {
            case "toggle" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                toggle(p);
            }
            case "info" -> {
                if (sender instanceof Player p && args.length == 0) { toggle(p); return true; }
                sender.sendMessage(ChatUtil.message("<gray>Active layout: <#C084FC>" + core.scoreboards().activeLayout() + "</#C084FC></gray>"));
            }
            case "list" -> sender.sendMessage(ChatUtil.message(
                    "<gray>Layouts: <#C084FC>" + String.join(", ", new TreeSet<>(core.scoreboards().layoutNames())) + "</#C084FC></gray>"));
            case "layout" -> {
                if (!sender.hasPermission("coast.scoreboard.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /scoreboard layout <name></gray>")); return true; }
                String name = args[1].toLowerCase(Locale.ROOT);
                if (!core.scoreboards().layoutNames().contains(name)) {
                    sender.sendMessage(ChatUtil.message("<red>Unknown layout: " + name + "</red>")); return true;
                }
                core.scoreboards().setActiveLayout(name);
                core.scoreboards().refreshAll();
                sender.sendMessage(ChatUtil.message("<green>Active scoreboard layout: " + name + "</green>"));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.scoreboard.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                reloadConfig();
                registerLayouts();
                sender.sendMessage(ChatUtil.message("<green>Scoreboard layouts reloaded.</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /scoreboard [toggle|list|layout <name>|reload]</gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("toggle", "list", "layout", "reload").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("layout")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return core.scoreboards().layoutNames().stream().filter(s -> s.startsWith(prefix)).sorted().toList();
        }
        return List.of();
    }
}
