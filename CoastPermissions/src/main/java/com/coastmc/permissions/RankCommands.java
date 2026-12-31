package com.coastmc.permissions;

import com.coastmc.api.permission.DurationParser;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class RankCommands implements CommandExecutor, TabCompleter {
    private final PermissionsPlugin plugin;
    private final PermissionDataManager data;

    public RankCommands(PermissionsPlugin plugin, PermissionDataManager data) { this.plugin = plugin; this.data = data; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "rank" -> rank(sender, args);
            case "ranks" -> {
                if (!sender.hasPermission("coast.perm.groups")) return noPerm(sender);
                StringBuilder sb = new StringBuilder();
                for (var g : data.groups()) sb.append("\n<gray> ").append(g.getName()).append(" (priority ").append(g.getPriority()).append(")</gray>");
                sender.sendMessage(ChatUtil.message("<gray>Groups:" + sb + "</gray>"));
            }
            case "setrank" -> setRank(sender, args);
            case "addperm" -> grant(sender, args);
            case "removeperm" -> revoke(sender, args);
            case "coastperm" -> {
                if (!sender.hasPermission("coast.perm.admin")) return noPerm(sender);
                if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
                    plugin.reloadAll();
                    sender.sendMessage(ChatUtil.message("<green>Permissions reloaded.</green>"));
                } else sender.sendMessage(ChatUtil.message("<gray>Usage: /coastperm reload</gray>"));
            }
        }
        return true;
    }

    private boolean noPerm(CommandSender sender) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }

    private void rank(CommandSender sender, String[] args) {
        OfflinePlayer target;
        if (args.length == 0) {
            if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Specify a player.</red>")); return; }
            target = p;
        } else {
            target = Bukkit.getOfflinePlayerIfCached(args[0]);
            if (target == null || !target.hasPlayedBefore()) {
                sender.sendMessage(ChatUtil.message("<red>Player not found: " + args[0] + "</red>")); return;
            }
        }
        UUID uuid = target.getUniqueId();
        String name = target.getName() == null ? args[0] : target.getName();
        var a = data.loadSync(uuid);
        sender.sendMessage(ChatUtil.message("<gray>" + name + " primary rank: <#C084FC>" + data.primaryGroupName(uuid) + "</#C084FC>"
                + " groups: " + String.join(", ", a.groups)
                + " direct: " + a.direct.size() + " permissions</gray>"));
    }

    @SuppressWarnings("deprecation")
    private OfflinePlayer resolve(CommandSender sender, String name) {
        OfflinePlayer p = Bukkit.getOfflinePlayerIfCached(name);
        if (p != null && p.hasPlayedBefore()) return p;
        // Online fallback by exact name
        Player online = Bukkit.getPlayerExact(name);
        return online;
    }

    private Long expiry(String[] args, int index) {
        if (args.length <= index) return null;
        var duration = DurationParser.parseNullable(args[index]);
        return duration == null ? null : System.currentTimeMillis() + duration.toMillis();
    }

    private void setRank(CommandSender sender, String[] args) {
        if (!sender.hasPermission("coast.perm.setrank")) { noPerm(sender); return; }
        if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /setrank <player> <group> [duration]</gray>")); return; }
        OfflinePlayer target = resolve(sender, args[0]);
        if (target == null) { sender.sendMessage(ChatUtil.message("<red>Player not found.</red>")); return; }
        if (data.group(args[1]).isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown group: " + args[1] + "</red>")); return; }
        Long exp;
        try { exp = expiry(args, 2); } catch (IllegalArgumentException ex) { sender.sendMessage(ChatUtil.message("<red>" + ex.getMessage() + "</red>")); return; }
        data.setGroups(target.getUniqueId(), List.of(args[1]));
        if (exp != null) data.addGroup(target.getUniqueId(), args[1], exp);
        sender.sendMessage(ChatUtil.message("<green>Rank updated for " + target.getName() + ".</green>"));
        if (target.isOnline()) target.getPlayer().sendMessage(ChatUtil.message("<gray>Your rank is now <#C084FC>" + args[1] + "</#C084FC>.</gray>"));
    }

    private void grant(CommandSender sender, String[] args) {
        if (!sender.hasPermission("coast.perm.grant")) { noPerm(sender); return; }
        if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /addperm <player> <node> [duration]</gray>")); return; }
        OfflinePlayer target = resolve(sender, args[0]);
        if (target == null) { sender.sendMessage(ChatUtil.message("<red>Player not found.</red>")); return; }
        Long exp;
        try { exp = expiry(args, 2); } catch (IllegalArgumentException ex) { sender.sendMessage(ChatUtil.message("<red>" + ex.getMessage() + "</red>")); return; }
        data.grant(target.getUniqueId(), args[1], exp);
        sender.sendMessage(ChatUtil.message("<green>Granted " + args[1] + " to " + target.getName() + ".</green>"));
    }

    private void revoke(CommandSender sender, String[] args) {
        if (!sender.hasPermission("coast.perm.revoke")) { noPerm(sender); return; }
        if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /removeperm <player> <node></gray>")); return; }
        OfflinePlayer target = resolve(sender, args[0]);
        if (target == null) { sender.sendMessage(ChatUtil.message("<red>Player not found.</red>")); return; }
        data.revoke(target.getUniqueId(), args[1]);
        sender.sendMessage(ChatUtil.message("<green>Revoked " + args[1] + " from " + target.getName() + ".</green>"));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (args.length == 1 && (cmd.equals("setrank") || cmd.equals("addperm") || cmd.equals("removeperm") || cmd.equals("rank"))) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(p.getName());
            return out;
        }
        if (args.length == 2 && cmd.equals("setrank")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return data.groupNames().stream().filter(g -> g.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args.length == 2 && (cmd.equals("addperm") || cmd.equals("removeperm"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Arrays.stream(PermissionsPlugin.KNOWN_NODES).filter(g -> g.startsWith(prefix)).limit(40).toList();
        }
        if (args.length == 3 && (cmd.equals("setrank") || cmd.equals("addperm"))) return List.of("1d", "7d", "30d", "perm");
        if (args.length == 1 && cmd.equals("coastperm")) return List.of("reload").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
}
