package com.coastmc.servermanager;

import com.coastmc.api.model.ServerInfo;
import com.coastmc.core.util.ChatUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.*;

public final class ServerManagerCommand implements CommandExecutor, TabCompleter {
    private final ServerManagerPlugin plugin;
    public ServerManagerCommand(ServerManagerPlugin plugin) { this.plugin = plugin; }

    private boolean deny(CommandSender sender) { sender.sendMessage(ChatUtil.message("<red>No permission.</red>")); return true; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { sender.sendMessage(ChatUtil.message("<gray>Usage: /servermanager <list|info|register|unregister|start|stop|restart|status|reload> ...</gray>")); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                if (!sender.hasPermission("coast.servermanager.list")) return deny(sender);
                StringBuilder sb = new StringBuilder();
                for (ServerInfo info : plugin.manager().all()) {
                    var ping = plugin.manager().ping(info.getName());
                    String status = info.isMaintenance() ? "<yellow>MAINTENANCE</yellow>"
                            : ping.map(p -> p.reachable() ? "<green>ONLINE</green> <gray>" + p.online() + "/" + p.max() + "</gray>" : "<red>OFFLINE</red>")
                            .orElse("<gray>unknown</gray>");
                    sb.append("\n<gray> ").append(info.getName()).append(" [").append(info.getGroup()).append("] ").append(status).append("</gray>");
                }
                sender.sendMessage(ChatUtil.message("<gray>Servers:" + (sb.isEmpty() ? " (none registered)" : sb) + "</gray>"));
            }
            case "info", "status" -> {
                if (!sender.hasPermission("coast.servermanager.info")) return deny(sender);
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /servermanager info <server></gray>")); return true; }
                var found = plugin.manager().get(args[1]);
                if (found.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown server: " + args[1] + "</red>")); return true; }
                var info = found.get();
                var ping = plugin.manager().ping(args[1]);
                sender.sendMessage(ChatUtil.message("<gray>" + info.getName() + " [" + info.getGroup() + "] " + info.getHost() + ":" + info.getPort()
                        + "\n<gray>Enabled: " + info.isEnabled() + " Maintenance: " + info.isMaintenance()
                        + " Max: " + info.getMaxPlayers()
                        + " Ping: " + ping.map(p -> p.reachable() ? p.online() + "/" + p.max() + " (" + p.version() + ")" : "unreachable").orElse("not checked yet")
                        + " Managed process: " + plugin.manager().processAlive(info.getName()) + "</gray>"));
            }
            case "register" -> {
                if (!sender.hasPermission("coast.servermanager.register")) return deny(sender);
                if (args.length < 5) { sender.sendMessage(ChatUtil.message("<gray>Usage: /servermanager register <name> <group> <host> <port> [max]</gray>")); return true; }
                ServerInfo info = new ServerInfo(args[1]);
                info.setGroup(args[2]);
                info.setHost(args[3]);
                try { info.setPort(Integer.parseInt(args[4])); } catch (NumberFormatException ex) { sender.sendMessage(ChatUtil.message("<red>Invalid port.</red>")); return true; }
                if (args.length > 5) { try { info.setMaxPlayers(Integer.parseInt(args[5])); } catch (NumberFormatException ignored) {} }
                boolean ok = plugin.manager().register(info);
                sender.sendMessage(ChatUtil.message(ok ? "<green>Registered " + info.getName() + " (mirror updated; also add it to the proxy servers.yml).</green>" : "<red>Invalid server name (letters, digits, _ or -).</red>"));
            }
            case "unregister" -> {
                if (!sender.hasPermission("coast.servermanager.unregister")) return deny(sender);
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /servermanager unregister <server></gray>")); return true; }
                sender.sendMessage(ChatUtil.message(plugin.manager().unregister(args[1]) ? "<green>Unregistered.</green>" : "<red>Unknown server.</red>"));
            }
            case "start", "stop", "restart" -> {
                String perm = "coast.servermanager." + sub;
                if (!sender.hasPermission(perm)) return deny(sender);
                if (args.length < 2) { sender.sendMessage(ChatUtil.message("<gray>Usage: /servermanager " + sub + " <server></gray>")); return true; }
                var found = plugin.manager().get(args[1]);
                if (found.isEmpty()) { sender.sendMessage(ChatUtil.message("<red>Unknown server: " + args[1] + "</red>")); return true; }
                ServerInfo info = found.get();
                BukkitAsync.run(() -> {
                    String result = switch (sub) {
                        case "start" -> plugin.manager().start(info);
                        case "stop" -> plugin.manager().stop(info);
                        default -> plugin.manager().restart(info);
                    };
                    org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> sender.sendMessage(ChatUtil.message("<gray>" + escape(result) + "</gray>")));
                });
                sender.sendMessage(ChatUtil.message("<gray>Working...</gray>"));
            }
            case "reload" -> {
                if (!sender.hasPermission("coast.servermanager.status")) return deny(sender);
                plugin.reloadConfig();
                plugin.manager().load();
                sender.sendMessage(ChatUtil.message("<green>Server registry reloaded (" + plugin.manager().all().size() + " servers).</green>"));
            }
            default -> sender.sendMessage(ChatUtil.message("<gray>Unknown subcommand.</gray>"));
        }
        return true;
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("list", "info", "register", "unregister", "start", "stop", "restart", "status", "reload")
                .stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && !args[0].equalsIgnoreCase("register")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (ServerInfo info : plugin.manager().all()) if (info.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(info.getName());
            return out;
        }
        return List.of();
    }
}
