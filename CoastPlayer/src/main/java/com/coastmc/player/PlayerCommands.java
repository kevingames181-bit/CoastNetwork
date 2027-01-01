package com.coastmc.player;

import com.coastmc.api.model.PlayerProfile;
import com.coastmc.api.util.TimeUtil;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.*;

public final class PlayerCommands implements CommandExecutor, TabCompleter {
    private final PlayerPlugin plugin;
    private final CoastCorePlugin core;

    public PlayerCommands(PlayerPlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        switch (cmd) {
            case "settings" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                new PreferencesMenu(core).open(p);
                return true;
            }
            case "coasthelp" -> { help(sender); return true; }
            case "whois" -> { if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /whois <player></gray>")); return true; } whois(sender, args[0]); return true; }
            case "seen" -> { if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /seen <player></gray>")); return true; } seen(sender, args[0]); return true; }
            case "playtime" -> {
                String name = args.length > 0 ? args[0] : (sender instanceof Player p ? p.getName() : "");
                if (name.isBlank()) { sender.sendMessage(ChatUtil.message("<gray>Usage: /playtime [player]</gray>")); return true; }
                core.profiles().byName(name).thenAccept(opt -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (opt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Player not found: " + name + "</red>")); return; }
                    PlayerProfile pr = opt.get();
                    sender.sendMessage(ChatUtil.message("<gray>" + pr.getUsername() + " playtime: <#C084FC>"
                            + TimeUtil.formatPlaytime(pr.getTotalPlaytimeSeconds()) + "</#C084FC></gray>"));
                }));
                return true;
            }
            case "find" -> { if (args.length < 1) { sender.sendMessage(ChatUtil.message("<gray>Usage: /find <player></gray>")); return true; } find(sender, args[0]); return true; }
        }
        return true;
    }

    private void help(CommandSender sender) {
        StringBuilder sb = new StringBuilder("<gray>CoastMC commands (install the matching module to enable each):</gray>");
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (!p.getName().startsWith("Coast")) continue;
            for (String name : p.getDescription().getCommands().keySet())
                sb.append("\n<gray> /").append(name).append(" — ").append(p.getName()).append("</gray>");
        }
        sender.sendMessage(ChatUtil.message(sb.toString()));
    }

    private boolean mayLocate(CommandSender sender) {
        return sender.hasPermission("coast.player.find") || sender.hasPermission("coast.staff.see-vanished");
    }

    private void whois(CommandSender sender, String name) {
        Player online = core.profiles().visiblePlayer(sender, name);
        boolean secret = online == null && Bukkit.getPlayerExact(name) != null;
        core.profiles().byName(name).thenAccept(opt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (opt.isEmpty() && online == null) { sender.sendMessage(ChatUtil.message("<red>Player not found: " + name + "</red>")); return; }
            PlayerProfile pr = opt.orElseGet(() -> new PlayerProfile(online.getUniqueId(), online.getName()));
            String rank = "Default";
            var ranks = core.tab().rankProvider();
            if (ranks != null && online != null) try { rank = ranks.primaryGroup(online); } catch (Exception ignored) {}
            String where = online != null ? "on this server" + (mayLocate(sender) ? " at " + online.getLocation().getBlockX() + ", "
                    + online.getLocation().getBlockY() + ", " + online.getLocation().getBlockZ() : "")
                    : (secret || pr.getCurrentServer().isBlank() ? "offline" : "last on " + pr.getCurrentServer());
            sender.sendMessage(ChatUtil.message("<gray>------ <#C084FC>" + escape(pr.getUsername()) + "</#C084FC> ------"
                    + "\n<gray>UUID: <white>" + pr.getUuid() + "</white></gray>"
                    + "\n<gray>Rank: <white>" + rank + "</white></gray>"
                    + "\n<gray>First login: <white>" + TimeUtil.formatDate(pr.getFirstLogin()) + "</white></gray>"
                    + "\n<gray>Last seen: <white>" + TimeUtil.formatDate(pr.getLastSeen()) + "</white></gray>"
                    + "\n<gray>Playtime: <white>" + TimeUtil.formatPlaytime(pr.getTotalPlaytimeSeconds()) + "</white></gray>"
                    + "\n<gray>Status: <white>" + where + "</white></gray>"
                    + (online != null ? "\n<gray>Ping: <white>" + online.getPing() + "ms</white></gray>" : "")));
        }));
    }

    private void seen(CommandSender sender, String name) {
        Player online = core.profiles().visiblePlayer(sender, name);
        if (online != null) { sender.sendMessage(ChatUtil.message("<gray>" + name + " is currently online.</gray>")); return; }
        core.profiles().byName(name).thenAccept(opt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (opt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Player not found: " + name + "</red>")); return; }
            sender.sendMessage(ChatUtil.message("<gray>" + escape(opt.get().getUsername()) + " was last seen "
                    + TimeUtil.formatDate(opt.get().getLastSeen()) + ".</gray>"));
        }));
    }

    private void find(CommandSender sender, String name) {
        Player online = core.profiles().visiblePlayer(sender, name);
        boolean secret = online == null && Bukkit.getPlayerExact(name) != null;
        if (online != null) {
            var l = online.getLocation();
            sender.sendMessage(ChatUtil.message("<gray>" + name + " is on this server at "
                    + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ() + " in " + l.getWorld().getName() + ".</gray>"));
            return;
        }
        var status = core.bridgeClient().statusSnapshot();
        core.profiles().byName(name).thenAccept(opt -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (opt.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Player not found: " + name + "</red>")); return; }
            String server = secret ? "" : opt.get().getCurrentServer();
            sender.sendMessage(ChatUtil.message("<gray>" + escape(name) + " is not on this server."
                    + (server.isBlank() ? " (offline)" : " Last profile server: " + server + ".")
                    + (status.isEmpty() ? "" : " (proxy snapshot available with " + status.size() + " servers)") + "</gray>"));
        }));
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? core.profiles().completeNames(sender, args[0]) : List.of();
    }
}
