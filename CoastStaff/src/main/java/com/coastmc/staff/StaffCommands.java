package com.coastmc.staff;

import com.coastmc.api.storage.YamlMaps;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public final class StaffCommands implements CommandExecutor, TabCompleter {
    private final StaffPlugin plugin;
    public StaffCommands(StaffPlugin plugin) { this.plugin = plugin; }

    private boolean deny(CommandSender sender) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
    private Player target(CommandSender sender, String name) {
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) sender.sendMessage(ChatUtil.message("<red>Player not found (must be on this server): " + name + "</red>"));
        return p;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "staff" -> {
                if (args.length > 0 && args[0].equalsIgnoreCase("list")) return staffList(sender);
                if (!sender.hasPermission("coast.staff.staffmode")) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (plugin.manager().inStaffMode(p.getUniqueId())) {
                    plugin.manager().exitStaffMode(p);
                    sender.sendMessage(ChatUtil.message("<gray>You left staff mode.</gray>"));
                    plugin.manager().log("staffmode-exit", p.getName(), p.getName(), "");
                } else {
                    plugin.manager().enterStaffMode(p);
                    sender.sendMessage(ChatUtil.message("<gray>Staff mode enabled. Right-click the exit item to leave.</gray>"));
                    plugin.manager().log("staffmode-enter", p.getName(), p.getName(), "");
                }
                return true;
            }
            case "staffchat" -> {
                if (!sender.hasPermission("coast.staffchat")) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Console cannot use staffchat (no live audience).</red>")); return true; }
                if (args.length < 1) {
                    boolean now = plugin.manager().toggleStaffChat(p);
                    p.sendMessage(ChatUtil.message(now
                            ? "<gray>Staff chat: <green>ON</green>. Start a message with <white>!</white> to send it to public chat.</gray>"
                            : "<gray>Staff chat: <red>OFF</red>. Start a message with <white>#</white> to send it to staff chat.</gray>"));
                    return true;
                }
                plugin.manager().staffChat(p, String.join(" ", args));
                return true;
            }
            case "vanish" -> {
                if (!sender.hasPermission("coast.staff.vanish")) return deny(sender);
                Player target = sender instanceof Player p ? p : null;
                if (args.length > 0 && !(target != null && target.getName().equalsIgnoreCase(args[0]))) {
                    if (!sender.hasPermission("coast.staff.vanish.others")) return deny(sender);
                    target = target(sender, args[0]);
                    if (target == null) return true;
                }
                if (target == null) { sender.sendMessage(ChatUtil.message("<red>Specify a player.</red>")); return true; }
                boolean now = plugin.manager().toggleVanish(target);
                sender.sendMessage(ChatUtil.message("<gray>Vanish for " + target.getName() + ": " + (now ? "<green>ON</green>" : "<red>OFF</red>") + "</gray>"));
                plugin.manager().log("vanish", sender.getName(), target.getName(), now ? "on" : "off");
                return true;
            }
            case "freeze" -> {
                if (!sender.hasPermission("coast.staff.freeze")) return deny(sender);
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /freeze <player></gray>")); return true; }
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { unfreezeElsewhere(sender, args[0]); return true; }
                boolean now = plugin.manager().toggleFreeze(target);
                sender.sendMessage(ChatUtil.message("<gray>" + target.getName() + (now ? " frozen." : " unfrozen.") + "</gray>"));
                target.sendMessage(ChatUtil.message(now ? "<red>You have been frozen by staff.</red>" : "<green>You have been unfrozen.</green>"));
                plugin.manager().log("freeze", sender.getName(), target.getName(), now ? "on" : "off");
                return true;
            }
            case "invsee", "endersee" -> {
                String perm = cmd.equals("invsee") ? "coast.staff.invsee" : "coast.staff.endersee";
                if (!sender.hasPermission(perm)) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /" + cmd + " <player></gray>")); return true; }
                Player target = target(sender, args[0]);
                if (target == null) return true;
                List<ItemStack> snapshot = new ArrayList<>();
                if (cmd.equals("invsee")) {
                    snapshot.addAll(Arrays.asList(target.getInventory().getContents()));
                } else {
                    snapshot.addAll(Arrays.asList(target.getEnderChest().getContents()));
                }
                new InvSeeMenu(target.getName(), cmd.equals("endersee"), snapshot).open(p);
                plugin.manager().log(cmd, p.getName(), target.getName(), "");
                return true;
            }
            case "tp" -> {
                if (!sender.hasPermission("coast.staff.teleport")) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length == 1) {
                    Player t = target(sender, args[0]); if (t != null) p.teleport(t.getLocation());
                } else if (args.length >= 2) {
                    Player a = target(sender, args[0]); Player b = target(sender, args[1]);
                    if (a != null && b != null) { a.teleport(b.getLocation()); plugin.manager().log("tp", p.getName(), a.getName(), "to " + b.getName()); }
                }
                return true;
            }
            case "tphere" -> {
                if (!sender.hasPermission("coast.staff.teleport")) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /tphere <player></gray>")); return true; }
                Player t = target(sender, args[0]);
                if (t != null) { t.teleport(p.getLocation()); plugin.manager().log("tphere", p.getName(), t.getName(), ""); }
                return true;
            }
            case "tpall" -> {
                if (!sender.hasPermission("coast.staff.tpall")) return deny(sender);
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                for (Player other : Bukkit.getOnlinePlayers()) if (!other.equals(p)) other.teleport(p.getLocation());
                sender.sendMessage(ChatUtil.message("<green>Teleported all players on this server to you.</green>"));
                plugin.manager().log("tpall", p.getName(), "", "");
                return true;
            }
            case "clearchat" -> {
                if (!sender.hasPermission("coast.staff.clearchat")) return deny(sender);
                Component blank = Component.newline();
                Component hundred = Component.empty();
                boolean first = true;
                for (int i = 0; i < 100; i++) { if (!first) hundred = hundred.append(blank); first = false; }
                for (Player p : Bukkit.getOnlinePlayers()) p.sendMessage(hundred);
                sender.sendMessage(ChatUtil.message("<gray>Chat cleared on this server.</gray>"));
                plugin.manager().log("clearchat", sender.getName(), "", "");
                return true;
            }
            case "alert" -> {
                if (!sender.hasPermission("coast.staff.alert")) return deny(sender);
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /alert <message></gray>")); return true; }
                if (sender instanceof Player p) plugin.manager().alert(p, String.join(" ", args));
                else {
                    Component line = ChatUtil.prefix().append(Component.text("[ALERT] " + String.join(" ", args)));
                    Bukkit.getOnlinePlayers().forEach(pl -> pl.sendMessage(line));
                }
                return true;
            }
            case "stafflist" -> { return staffList(sender); }
            case "staffhistory" -> {
                if (!sender.hasPermission("coast.staff.staffhistory")) return deny(sender);
                if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /staffhistory <player></gray>")); return true; }
                var entries = plugin.manager().historyFor(args[0]);
                if (entries.isEmpty()) { sender.sendMessage(ChatUtil.message("<gray>No staff actions recorded for " + args[0] + ".</gray>")); return true; }
                StringBuilder sb = new StringBuilder();
                for (var e : entries.stream().limit(20).toList())
                    sb.append("\n<gray>[").append(com.coastmc.api.util.TimeUtil.formatDate(YamlMaps.getLong(e, "time", 0))).append("] ")
                      .append(YamlMaps.getString(e, "actor", "")).append(" -> ").append(YamlMaps.getString(e, "action", ""))
                      .append(" ").append(YamlMaps.getString(e, "detail", "")).append("</gray>");
                sender.sendMessage(ChatUtil.message("<gray>Staff history for " + args[0] + ":" + sb + "</gray>"));
                return true;
            }
        }
        return true;
    }

    private void unfreezeElsewhere(CommandSender sender, String name) {
        plugin.manager().unfreezeElsewhere(name).thenAccept(done -> {
            sender.sendMessage(ChatUtil.message(done ? "<gray>" + name + " unfrozen.</gray>"
                    : "<red>" + name + " is not on this server and not frozen.</red>"));
            if (done) plugin.manager().log("freeze", sender.getName(), name, "off");
        });
    }

    private boolean staffList(CommandSender sender) {
        if (!sender.hasPermission("coast.staff.stafflist")) return deny(sender);
        StringBuilder sb = new StringBuilder();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean isStaff = p.hasPermission("coast.staff") || p.hasPermission("coast.staffchat");
            if (!isStaff) continue;
            if (plugin.manager().isVanished(p.getUniqueId()) && !sender.hasPermission("coast.staff.see-vanished") && !sender.equals(p)) continue;
            sb.append("\n<gray> ").append(p.getName())
              .append(plugin.manager().isVanished(p.getUniqueId()) ? " <dark_gray>(vanished)</dark_gray>" : "")
              .append(plugin.manager().inStaffMode(p.getUniqueId()) ? " <lavender>[staff-mode]</lavender>" : "")
              .append("</gray>");
        }
        sender.sendMessage(ChatUtil.message("<gray>Staff online on this server:" + (sb.isEmpty() ? " none" : sb) + "</gray>"));
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = plugin.names(sender, args[0]);
            if (command.getName().equalsIgnoreCase("staff") && "list".startsWith(args[0].toLowerCase(Locale.ROOT))) out.add("list");
            return out;
        }
        if (args.length == 2 && command.getName().equalsIgnoreCase("tp")) return plugin.names(sender, args[1]);
        return List.of();
    }
}
