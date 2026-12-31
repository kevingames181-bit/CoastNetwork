package com.coastmc.ffa;

import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class FFACommands implements CommandExecutor, TabCompleter {
    private final FFAPlugin plugin;
    private final FFAGame game;

    public FFACommands(FFAPlugin plugin, FFAGame game) { this.plugin = plugin; this.game = game; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean voteAlias = command.getName().equalsIgnoreCase("ffavote");
        String sub = voteAlias ? "vote" : (args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "status");
        switch (sub) {
            case "join" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                p.sendMessage(ChatUtil.message("<gray>" + game.join(p) + "</gray>"));
            }
            case "leave" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                p.sendMessage(ChatUtil.message(game.leave(p) ? "<green>Left FFA.</green>" : "<gray>You are not in an FFA session.</gray>"));
            }
            case "status" -> {
                if (sender instanceof Player p) sender.sendMessage(ChatUtil.message(game.statusLine(p)));
                else {
                    var s = game.session();
                    sender.sendMessage(ChatUtil.message("<gray>FFA: " + (s == null ? "no session" : s.state.name() + ", " + s.participants.size() + " players") + "</gray>"));
                }
            }
            case "vote" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                String option;
                if (voteAlias) option = args.length > 0 ? args[0] : "";
                else option = args.length > 1 ? args[1] : "";
                if (option.isBlank()) {
                    sender.sendMessage(ChatUtil.message("<gray>Usage: /ffa vote <" + String.join("|", game.voteOptionIds()) + "></gray>"));
                    return true;
                }
                if (!game.isParticipant(p.getUniqueId())) game.join(p);
                p.sendMessage(ChatUtil.message("<gray>" + game.vote(p, option) + "</gray>"));
            }
            case "skipvote" -> {
                if (!sender.hasPermission("coast.ffa.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (!game.hasActiveVote()) { sender.sendMessage(ChatUtil.message("<gray>No vote is running.</gray>")); return true; }
                game.closeActiveVote();
                sender.sendMessage(ChatUtil.message("<green>Vote closed.</green>"));
            }
            case "stop" -> {
                if (!sender.hasPermission("coast.ffa.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (game.session() == null) { sender.sendMessage(ChatUtil.message("<gray>No session running.</gray>")); return true; }
                game.stopSession();
                sender.sendMessage(ChatUtil.message("<green>FFA session stopped.</green>"));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.ffa.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                plugin.reloadConfig();
                game.reloadFromConfig();
                sender.sendMessage(ChatUtil.message("<green>FFA configuration reloaded.</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /ffa <join|leave|status|vote <option>|skipvote|stop|reload></gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("ffavote") && args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return game.voteOptionIds().stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length == 1) return List.of("join", "leave", "status", "vote", "skipvote", "stop", "reload").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && args[0].equalsIgnoreCase("vote")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return game.voteOptionIds().stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }
}
