package com.coastmc.trialx;

import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class TrialXCommands implements CommandExecutor, TabCompleter {
    private final TrialXPlugin plugin;
    private final TrialXGame game;

    public TrialXCommands(TrialXPlugin plugin, TrialXGame game) { this.plugin = plugin; this.game = game; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "status";
        switch (sub) {
            case "join" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                String result;
                if (game.current() != null) result = game.joinAsSpectator(p);
                else result = game.enqueue(p);
                p.sendMessage(ChatUtil.message("<gray>" + result + "</gray>"));
            }
            case "leave" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                boolean left = game.leave(p);
                p.sendMessage(ChatUtil.message(left ? "<green>Left the TrialX queue/match.</green>" : "<gray>You were not queued or in a match.</gray>"));
            }
            case "status" -> {
                if (sender instanceof Player p) sender.sendMessage(ChatUtil.message(game.statusLine(p)));
                else sender.sendMessage(ChatUtil.message("<gray>TrialX queue: " + game.queueSize() + " waiting; match: " + (game.current() == null ? "none" : game.current().state.name()) + "</gray>"));
            }
            case "skipvote" -> {
                if (!sender.hasPermission("coast.trialx.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (!game.hasActiveVote()) { sender.sendMessage(ChatUtil.message("<gray>No vote is running.</gray>")); return true; }
                game.closeActiveVote();
                sender.sendMessage(ChatUtil.message("<green>Vote closed.</green>"));
            }
            case "forcestart" -> {
                if (!sender.hasPermission("coast.trialx.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                sender.sendMessage(ChatUtil.message(game.forceStart()
                        ? "<green>Match force-started from the queue.</green>"
                        : "<red>Need at least 2 queued online players (current queue: " + game.queueSize() + ").</red>"));
            }
            case "stop" -> {
                if (!sender.hasPermission("coast.trialx.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                if (game.current() == null) { sender.sendMessage(ChatUtil.message("<gray>No match running.</gray>")); return true; }
                game.stopMatch();
                sender.sendMessage(ChatUtil.message("<green>Match stopped.</green>"));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.trialx.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
                plugin.reloadConfig();
                game.reloadFromConfig();
                sender.sendMessage(ChatUtil.message("<green>TrialX configuration reloaded.</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /trialx <join|leave|status|skipvote|forcestart|stop|reload></gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("join", "leave", "status", "skipvote", "forcestart", "stop", "reload").stream()
                .filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
