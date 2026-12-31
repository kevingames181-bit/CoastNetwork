package com.coastmc.queue;

import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public final class QueueCommands implements CommandExecutor, TabCompleter {
    private final QueuePlugin plugin;
    private final CoastCorePlugin core;
    public QueueCommands(QueuePlugin plugin, CoastCorePlugin core) { this.plugin = plugin; this.core = core; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if (cmd.equals("queuemenu")) {
            if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
            new QueueMenu(core, plugin).open(p);
            return true;
        }
        if (!(sender instanceof Player p)) { sender.sendMessage(ChatUtil.message("<red>Player-only.</red>")); return true; }
        if (args.length == 0) { sender.sendMessage(ChatUtil.message("<gray>Usage: /queue <join|leave|status|list> [group]</gray>")); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "join" -> {
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /queue join <group></gray>")); return true; }
                core.bridgeClient().queueJoin(p, args[1]);
                sender.sendMessage(ChatUtil.message("<gray>Queue request sent for <#C084FC>" + args[1].toUpperCase(Locale.ROOT) + "</#C084FC> (the proxy confirms your position).</gray>"));
            }
            case "leave" -> {
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /queue leave <group></gray>")); return true; }
                core.bridgeClient().queueLeave(p, args[1]);
                sender.sendMessage(ChatUtil.message("<green>Left the " + args[1].toUpperCase(Locale.ROOT) + " queue request sent.</green>"));
            }
            case "status" -> {
                var state = core.bridgeClient().queueState(p.getUniqueId());
                if (args.length >= 2) {
                    String group = args[1].toUpperCase(Locale.ROOT);
                    var filtered = state.filter(s -> s.group().equalsIgnoreCase(group));
                    sender.sendMessage(ChatUtil.message(filtered.isPresent()
                            ? "<gray>Queue " + group + ": position <white>" + filtered.get().position() + "/" + filtered.get().size() + "</white></gray>"
                            : "<gray>You are not queued for " + group + ".</gray>"));
                } else {
                    sender.sendMessage(ChatUtil.message(state.isPresent()
                            ? "<gray>Queue " + state.get().group() + ": position <white>" + state.get().position() + "/" + state.get().size() + "</white></gray>"
                            : "<gray>You are not in any queue.</gray>"));
                }
            }
            case "list" -> {
                StringBuilder sb = new StringBuilder();
                for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("queues"))
                    sb.append("\n<gray> ").append(String.valueOf(raw.getOrDefault("group", ""))).append("</gray>");
                sender.sendMessage(ChatUtil.message("<gray>Known queues (live waiting counts are on the proxy via /coast queue):" + sb + "</gray>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Usage: /queue <join|leave|status|list> [group]</gray>"));
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("join", "leave", "status", "list").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Map<String, Object> raw : (List<Map<String, Object>>) (List<?>) plugin.getConfig().getMapList("queues")) {
                String g = String.valueOf(raw.getOrDefault("group", ""));
                if (g.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(g);
            }
            return out;
        }
        return List.of();
    }
}
