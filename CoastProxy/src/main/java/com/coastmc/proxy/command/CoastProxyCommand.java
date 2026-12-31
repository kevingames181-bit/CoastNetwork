package com.coastmc.proxy.command;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.bridge.BridgeProtocol;
import com.coastmc.api.model.ServerInfo;
import com.coastmc.proxy.CoastProxyPlugin;
import com.coastmc.proxy.queue.ProxyQueueManager;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.session.SessionManager;
import com.coastmc.proxy.util.ProxyMessages;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.*;

/**
 * /coast network administration command (proxy side).
 * Module reload forwards a RELOAD_MODULE bridge message to every backend;
 * each backend reloads only modules that registered a reload handler.
 */
public final class CoastProxyCommand implements SimpleCommand {
    private final CoastProxyPlugin plugin;
    private final com.velocitypowered.api.proxy.ProxyServer proxy;
    private final ServerRegistry registry;
    private final SessionManager sessions;
    private final ProxyQueueManager queueManager;

    public CoastProxyCommand(CoastProxyPlugin plugin, com.velocitypowered.api.proxy.ProxyServer proxy,
                             ServerRegistry registry, SessionManager sessions, ProxyQueueManager queueManager) {
        this.plugin = plugin;
        this.proxy = proxy;
        this.registry = registry;
        this.sessions = sessions;
        this.queueManager = queueManager;
    }

    private boolean require(CommandSource source, String permission) {
        if (!source.hasPermission(permission)) {
            source.sendMessage(ProxyMessages.error("You do not have permission: " + permission));
            return false;
        }
        return true;
    }

    @Override public void execute(Invocation invocation) {
        CommandSource source = invocation.source();
        String[] args = invocation.arguments();
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> help(source);
            case "version" -> source.sendMessage(ProxyMessages.info("CoastProxy 1.0.0 (Velocity 3.x, CoastMC network core)."));
            case "reload" -> {
                if (!require(source, "coast.admin.reload")) return;
                plugin.reloadAll(source);
            }
            case "status" -> {
                if (!require(source, "coast.admin.status")) return;
                Component text = ProxyMessages.info("Players online: " + proxy.getPlayerCount()
                        + " | Servers: " + registry.all().size()
                        + " | Maintenance: " + plugin.config().isMaintenanceEnabled()
                        + " | Active bans loaded: " + plugin.banChecker().knownBans());
                source.sendMessage(text);
            }
            case "servers" -> servers(source);
            case "maintenance" -> maintenance(source, args);
            case "broadcast" -> broadcast(source, args);
            case "send" -> send(source, args);
            case "queue" -> queueInfo(source, args);
            case "module" -> module(source, args);
            default -> {
                source.sendMessage(ProxyMessages.error("Unknown subcommand: " + sub));
                help(source);
            }
        }
    }

    private void help(CommandSource source) {
        String text = String.join("\n",
                "CoastMC proxy commands:",
                "/coast help | version | reload | status | servers",
                "/coast maintenance <on|off|info> [reason]",
                "/coast broadcast <message>",
                "/coast send <player> <server>",
                "/coast queue [group]",
                "/coast module list | info <module> | reload <module>");
        source.sendMessage(ProxyMessages.info(text));
    }

    private void servers(CommandSource source) {
        if (!require(source, "coast.admin.status")) return;
        StringBuilder sb = new StringBuilder();
        for (ServerInfo info : registry.all()) {
            int players = proxy.getServer(info.getName()).map(s -> s.getPlayersConnected().size()).orElse(info.getCachedPlayers());
            sb.append("\n").append(info.getName()).append(" [").append(info.getGroup()).append("] ")
              .append(info.isMaintenance() ? "MAINTENANCE" : info.isEnabled() ? "enabled" : "disabled")
              .append(" ").append(players).append("/").append(info.getMaxPlayers());
        }
        source.sendMessage(ProxyMessages.info("Registered servers:" + sb));
    }

    private void maintenance(CommandSource source, String[] args) {
        if (!require(source, "coast.admin.maintenance")) return;
        if (args.length < 2 || args[1].equalsIgnoreCase("info")) {
            source.sendMessage(ProxyMessages.info("Maintenance: " + (plugin.config().isMaintenanceEnabled() ? "ON" : "OFF")
                    + " — " + plugin.config().maintenanceReason()));
            return;
        }
        boolean on = args[1].equalsIgnoreCase("on");
        String reason = args.length > 2 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : plugin.config().maintenanceReason();
        plugin.config().setMaintenance(on, reason);
        Component msg = ProxyMessages.info("Network maintenance has been " + (on ? "ENABLED" : "DISABLED") + ": " + reason);
        proxy.getAllPlayers().forEach(p -> {
            if (!p.hasPermission(plugin.config().maintenanceBypassPermission())) p.sendMessage(msg);
        });
        source.sendMessage(ProxyMessages.success("Maintenance " + (on ? "enabled" : "disabled") + "."));
    }

    private void broadcast(CommandSource source, String[] args) {
        if (!require(source, "coast.admin.broadcast")) return;
        if (args.length < 2) { source.sendMessage(ProxyMessages.error("Usage: /coast broadcast <message>")); return; }
        String message = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        Component component = ProxyMessages.prefix().append(Component.text(message, NamedTextColor.WHITE));
        proxy.getAllPlayers().forEach(p -> p.sendMessage(component));
        byte[] data = BridgeProtocol.encode(BridgeMessage.of(BridgeMessageType.BROADCAST, message));
        for (RegisteredServer server : proxy.getAllServers()) server.sendPluginMessage(ProxyQueueManager.CHANNEL, data);
        source.sendMessage(ProxyMessages.success("Broadcast sent to " + proxy.getPlayerCount() + " players."));
    }

    private void send(CommandSource source, String[] args) {
        if (!require(source, "coast.admin.send")) return;
        if (args.length < 3) { source.sendMessage(ProxyMessages.error("Usage: /coast send <player> <server>")); return; }
        Optional<Player> target = proxy.getPlayer(args[1]);
        if (target.isEmpty()) { source.sendMessage(ProxyMessages.error("Player not found: " + args[1])); return; }
        Optional<RegisteredServer> server = registry.chooseSpecific(args[2]);
        if (server.isEmpty()) {
            // Try group transfer as fallback
            List<String> outcome = queueManager.transferOrQueue(target.get(), args[2], true);
            source.sendMessage(ProxyMessages.info(outcome.contains("queued") ? "Player queued for " + args[2] : "Unknown server/group: " + args[2]));
            return;
        }
        target.get().createConnectionRequest(server.get()).connectWithIndication().whenComplete((ok, err) ->
                source.sendMessage(ProxyMessages.info(ok != null && ok ? "Sent " + args[1] + " to " + args[2] : "Transfer failed (server may be full/offline).")));
    }

    private void queueInfo(CommandSource source, String[] args) {
        if (!require(source, "coast.admin.status")) return;
        if (args.length >= 2) {
            String group = args[1].toUpperCase(Locale.ROOT);
            source.sendMessage(ProxyMessages.info(group + " queue: " + queueManager.queues().size(group) + " waiting."));
        } else {
            StringBuilder sb = new StringBuilder();
            for (String target : queueManager.queues().targets())
                sb.append("\n").append(target).append(": ").append(queueManager.queues().size(target));
            source.sendMessage(ProxyMessages.info("Queues:" + (sb.isEmpty() ? " (none active)" : sb.toString())));
        }
    }

    private void module(CommandSource source, String[] args) {
        if (args.length < 2) { source.sendMessage(ProxyMessages.error("Usage: /coast module <list|info|reload> [module]")); return; }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> {
                StringBuilder sb = new StringBuilder();
                for (String p : plugin.loadedModules())
                    sb.append("\n").append(p).append(plugin.moduleLoadedOnProxy(p) ? " [proxy-loaded]" : "");
                source.sendMessage(ProxyMessages.info("CoastMC modules known to the proxy:" + sb
                        + "\nPaper modules run on backends and reload via bridge broadcast."));
            }
            case "info" -> {
                if (args.length < 3) { source.sendMessage(ProxyMessages.error("Usage: /coast module info <module>")); return; }
                String mod = args[2];
                source.sendMessage(ProxyMessages.info(mod + ": " + (plugin.moduleLoadedOnProxy(mod)
                        ? "loaded on this proxy" : "runs on backend servers (module reload is broadcast to backends)")));
            }
            case "reload" -> {
                if (!require(source, "coast.admin.reload")) return;
                if (args.length < 3) { source.sendMessage(ProxyMessages.error("Usage: /coast module reload <module>")); return; }
                String mod = args[2];
                if (mod.equalsIgnoreCase("CoastProxy")) {
                    plugin.reloadAll(source);
                    return;
                }
                byte[] data = BridgeProtocol.encode(BridgeMessage.of(BridgeMessageType.RELOAD_MODULE, mod));
                for (RegisteredServer server : proxy.getAllServers()) server.sendPluginMessage(ProxyQueueManager.CHANNEL, data);
                source.sendMessage(ProxyMessages.success("Reload request for " + mod + " broadcast to all backends."));
            }
            default -> source.sendMessage(ProxyMessages.error("Usage: /coast module <list|info|reload> [module]"));
        }
    }

    @Override public List<String> suggest(Invocation invocation) {
        String[] args = invocation.arguments();
        if (args.length <= 1) {
            String prefix = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
            return List.of("help", "version", "reload", "status", "servers", "maintenance", "broadcast", "send", "queue", "module")
                    .stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args[0].equalsIgnoreCase("module") && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("list", "info", "reload").stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args[0].equalsIgnoreCase("module") && args.length == 3 && args[1].equalsIgnoreCase("reload")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            return plugin.loadedModules().stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        if (args[0].equalsIgnoreCase("maintenance") && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return List.of("on", "off", "info").stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args[0].equalsIgnoreCase("send") && args.length == 3) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (ServerInfo info : registry.all()) if (info.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(info.getName());
            return out;
        }
        return List.of();
    }

    @Override public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission("coast.admin.command");
    }
}
