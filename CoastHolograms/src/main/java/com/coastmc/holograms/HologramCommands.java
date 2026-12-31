package com.coastmc.holograms;

import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class HologramCommands implements CommandExecutor, TabCompleter {
    private final HologramsPlugin plugin;
    public HologramCommands(HologramsPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("coast.holograms.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
        if (args.length == 0) { sender.sendMessage(ChatUtil.message("<gray>Usage: /hologram <create|addline|remove|list|reload> ...</gray>")); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 3) { sender.sendMessage(ChatUtil.message("<gray>Usage: /hologram create <id> <line1> [line2 ...] (';' separates lines in one argument)</gray>")); return true; }
                String rest = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                List<String> lines = List.of(rest.split(";"));
                boolean ok = plugin.manager().create(args[1], p.getLocation().clone().add(0, 2.2, 0), lines);
                sender.sendMessage(ChatUtil.message(ok ? "<green>Hologram created: " + args[1] + ".</green>" : "<red>Invalid hologram id.</red>"));
            }
            case "addline" -> {
                if (args.length < 3) { sender.sendMessage(ChatUtil.message("<gray>Usage: /hologram addline <id> <text></gray>")); return true; }
                var def = plugin.manager().get(args[1]).orElse(null);
                if (def == null) { sender.sendMessage(ChatUtil.message("<red>Unknown hologram.</red>")); return true; }
                List<String> lines = new ArrayList<>(def.lines());
                lines.add(String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
                plugin.manager().create(def.id(), def.location(), lines);
                sender.sendMessage(ChatUtil.message("<green>Line added.</green>"));
            }
            case "remove" -> {
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /hologram remove <id></gray>")); return true; }
                sender.sendMessage(ChatUtil.message(plugin.manager().remove(args[1]) ? "<green>Hologram removed.</green>" : "<red>Unknown hologram.</red>"));
            }
            case "list" -> {
                StringBuilder sb = new StringBuilder();
                for (var def : plugin.manager().all()) sb.append("\n<gray> ").append(def.id()).append("</gray>");
                sender.sendMessage(ChatUtil.message("<gray>Holograms:" + (sb.isEmpty() ? " (none)" : sb) + "</gray>"));
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.manager().load();
                plugin.manager().spawnAll();
                sender.sendMessage(ChatUtil.message("<green>Holograms reloaded (" + plugin.manager().all().size() + ").</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /hologram <create|addline|remove|list|reload> ...</gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("create", "addline", "remove", "list", "reload").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && (args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("addline"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return plugin.manager().all().stream().map(HologramManager.HologramDefinition::id).filter(i -> i.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
