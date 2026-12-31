package com.coastmc.core.command;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/** /coastcore administration on backend servers. */
public final class CoastCoreCommand implements CommandExecutor, TabCompleter {
    private final CoastCorePlugin plugin;

    public CoastCoreCommand(CoastCorePlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "help" -> sender.sendMessage(ChatUtil.message(
                    "<gray>/coastcore <reload|status|info|version|maps></gray>"));
            case "version", "info" -> sender.sendMessage(ChatUtil.message("<gray>CoastCore 1.0.0 for Paper 1.21.11 (Java 21).</gray>"));
            case "reload" -> {
                if (!sender.hasPermission("coastcore.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                plugin.reloadAllConfigs();
                sender.sendMessage(ChatUtil.message("<green>CoastCore configs reloaded.</green>"));
            }
            case "status" -> {
                if (!sender.hasPermission("coastcore.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                sender.sendMessage(ChatUtil.message("<gray>Server <#C084FC>" + plugin.profiles().serverName() + "</#C084FC> ("
                        + plugin.profiles().serverType() + ") online=" + Bukkit.getOnlinePlayers().size()
                        + " holograms=" + plugin.holograms().all().size()
                        + " npcs=" + plugin.npcs().all().size() + "</gray>"));
            }
            case "maps" -> {
                if (!sender.hasPermission("coastcore.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                for (String game : List.of("trialx", "bridge", "ffa", "global")) {
                    var names = plugin.maps().registry().mapNames(game);
                    if (!names.isEmpty()) sender.sendMessage(ChatUtil.message("<gray>" + game + ": " + String.join(", ", names) + "</gray>"));
                }
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /coastcore <reload|status|info|version|maps></gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("help", "reload", "status", "info", "version", "maps").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(java.util.Locale.ROOT))).toList();
        return List.of();
    }
}
