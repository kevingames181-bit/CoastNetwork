package com.coastmc.npc;

import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class NpcCommands implements CommandExecutor, TabCompleter {
    private final NpcPlugin plugin;
    public NpcCommands(NpcPlugin plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("coast.npc.admin")) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }
        if (args.length == 0) { sender.sendMessage(ChatUtil.message("<gray>Usage: /npc <create|remove|list|setaction|reload> ...</gray>")); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
                if (args.length < 3) { sender.sendMessage(ChatUtil.message("<gray>Usage: /npc create <id> <name> [skin] [COMMAND:cmd|GROUP:X|MESSAGE:text]</gray>")); return true; }
                String skin = args.length > 3 ? args[3] : "";
                List<String> actions = args.length > 4 ? List.of(args[4]) : List.of("MESSAGE:<gray>Hello!</gray>");
                boolean ok = plugin.manager().create(args[1], args[2], skin, p.getLocation(), actions);
                sender.sendMessage(ChatUtil.message(ok ? "<green>NPC created (id: " + args[1] + ").</green>" : "<red>Invalid NPC id.</red>"));
            }
            case "setaction" -> {
                if (args.length < 3) { sender.sendMessage(ChatUtil.message("<gray>Usage: /npc setaction <id> <action></gray>")); return true; }
                var def = plugin.manager().get(args[1]).orElse(null);
                if (def == null) { sender.sendMessage(ChatUtil.message("<red>Unknown NPC.</red>")); return true; }
                String action = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                plugin.manager().create(def.id(), def.name(), def.skin(), def.location(), List.of(action));
                sender.sendMessage(ChatUtil.message("<green>Action set for " + def.id() + ": " + action + "</green>"));
            }
            case "remove" -> {
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /npc remove <id></gray>")); return true; }
                sender.sendMessage(ChatUtil.message(plugin.manager().remove(args[1]) ? "<green>NPC removed.</green>" : "<red>Unknown NPC.</red>"));
            }
            case "list" -> {
                StringBuilder sb = new StringBuilder();
                for (var def : plugin.manager().all())
                    sb.append("\n<gray> ").append(def.id()).append(" — ").append(def.name()).append("</gray>");
                sender.sendMessage(ChatUtil.message("<gray>NPCs:" + (sb.isEmpty() ? " (none)" : sb) + "</gray>"));
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.manager().load();
                plugin.manager().spawnAll();
                sender.sendMessage(ChatUtil.message("<green>NPCs reloaded (" + plugin.manager().all().size() + ").</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /npc <create|remove|list|setaction|reload> ...</gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("create", "remove", "list", "setaction", "reload").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && (args[0].equalsIgnoreCase("remove") || args[0].equalsIgnoreCase("setaction"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return plugin.manager().all().stream().map(NpcManager.NpcDefinition::id).filter(i -> i.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
