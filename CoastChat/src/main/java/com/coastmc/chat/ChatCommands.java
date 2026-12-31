package com.coastmc.chat;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class ChatCommands implements CommandExecutor, TabCompleter {
    private final ChatPlugin plugin;
    private final CoastCorePlugin core;
    public ChatCommands(ChatPlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "msg" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /msg <player> <message...></gray>")); return true; }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { sender.sendMessage(ChatUtil.message("<red>Player not found on this server.</red>")); return true; }
                if (!canReceive(sender, p, target)) return true;
                plugin.manager().sendPrivate(p, target, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                return true;
            }
            case "reply", "r" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /reply <message...></gray>")); return true; }
                var targetId = plugin.manager().replyTarget(p.getUniqueId());
                if (targetId.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>No one to reply to.</red>")); return true; }
                Player target = Bukkit.getPlayer(targetId.get());
                if (target == null) { sender.sendMessage(ChatUtil.message("<red>That player is no longer here.</red>")); return true; }
                if (!canReceive(sender, p, target)) return true;
                plugin.manager().sendPrivate(p, target, String.join(" ", args));
                return true;
            }
            case "ignore" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /ignore <player></gray>")); return true; }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { sender.sendMessage(ChatUtil.message("<red>Player not found on this server.</red>")); return true; }
                boolean now = plugin.manager().toggleIgnore(p.getUniqueId(), target.getUniqueId());
                sender.sendMessage(ChatUtil.message("<gray>You are now " + (now ? "ignoring" : "no longer ignoring") + " <#C084FC>" + target.getName() + "</#C084FC>.</gray>"));
                return true;
            }
            case "chat", "globalchat" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                core.profiles().cached(p.getUniqueId()).ifPresent(profile -> {
                    boolean global = cmd.equals("globalchat") ? !profile.getPreferences().isGlobalChat() : !profile.getPreferences().isGlobalChat();
                    profile.getPreferences().setGlobalChat(global);
                    core.profiles().save(profile);
                    p.sendMessage(ChatUtil.message("<gray>Chat channel: <#C084FC>" + (global ? "Global (prefix ! to force)" : "Local") + "</#C084FC></gray>"));
                });
                return true;
            }
        }
        return true;
    }

    private boolean canReceive(CommandSender sender, Player from, Player to) {
        if (plugin.manager().ignores(to.getUniqueId(), from.getUniqueId())) {
            sender.sendMessage(ChatUtil.message("<red>That player is ignoring you.</red>"));
            return false;
        }
        boolean acceptsPm = core.profiles().cached(to.getUniqueId())
                .map(pr -> pr.getPreferences().isPrivateMessages()).orElse(true);
        if (!acceptsPm) {
            sender.sendMessage(ChatUtil.message("<red>That player has private messages disabled.</red>"));
            return false;
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && (command.getName().equalsIgnoreCase("msg") || command.getName().equalsIgnoreCase("ignore"))) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(p.getName());
            return out;
        }
        return List.of();
    }
}
