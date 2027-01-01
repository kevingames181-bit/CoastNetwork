package com.coastmc.proxy.command;

import com.coastmc.proxy.config.ProxyConfig;
import com.coastmc.proxy.queue.ProxyQueueManager;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.util.ProxyMessages;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.*;

/** /hub, /lobby, /server, /ping, /queue on the proxy. */
public final class PlayerProxyCommands {

    private PlayerProxyCommands() {}

    public static SimpleCommand hub(ProxyServerHolder holder) { return new HubCommand(holder); }
    public static SimpleCommand server(ProxyServerHolder holder) { return new ServerCommand(holder); }
    public static SimpleCommand ping() { return new PingCommand(); }
    public static SimpleCommand queue(ProxyServerHolder holder) { return new QueueCommand(holder); }

    public record ProxyServerHolder(com.velocitypowered.api.proxy.ProxyServer proxy, ServerRegistry registry,
                                    ProxyConfig config, ProxyQueueManager queueManager) {}

    private static Player asPlayer(SimpleCommand.Invocation invocation) {
        if (invocation.source() instanceof Player p) return p;
        invocation.source().sendMessage(ProxyMessages.error("This command can only be used in-game."));
        return null;
    }

    static final class HubCommand implements SimpleCommand {
        private final ProxyServerHolder holder;
        HubCommand(ProxyServerHolder holder) { this.holder = holder; }
        @Override public void execute(Invocation invocation) {
            Player player = asPlayer(invocation);
            if (player == null) return;
            if (holder.registry().currentInGroup(player, holder.config().fallbackGroup()).isPresent()) {
                player.sendMessage(ProxyMessages.info("You are already in the lobby."));
                return;
            }
            holder.registry().chooseFallback(holder.config().fallbackGroup()).ifPresentOrElse(server -> {
                player.createConnectionRequest(server).connectWithIndication().whenComplete((ok, err) -> {
                    if (ok == null || !ok) player.sendMessage(ProxyMessages.error("No lobby is available right now."));
                });
            }, () -> player.sendMessage(ProxyMessages.error("No lobby is available right now.")));
        }
        @Override public List<String> suggest(Invocation invocation) { return List.of(); }
    }

    static final class ServerCommand implements SimpleCommand {
        private final ProxyServerHolder holder;
        ServerCommand(ProxyServerHolder holder) { this.holder = holder; }
        @Override public void execute(Invocation invocation) {
            Player player = asPlayer(invocation);
            if (player == null) return;
            String[] args = invocation.arguments();
            if (args.length == 0) {
                StringBuilder sb = new StringBuilder();
                for (String group : holder.registry().groups()) {
                    List<String> names = new ArrayList<>();
                    for (var info : holder.registry().byGroup(group)) names.add(info.getName() + " (" + holder.proxy().getServer(info.getName()).map(s -> s.getPlayersConnected().size()).orElse(0) + "/" + info.getMaxPlayers() + ")");
                    sb.append("\n").append(group).append(": ").append(String.join(", ", names));
                }
                player.sendMessage(ProxyMessages.info("Servers:" + sb));
                return;
            }
            String target = args[0];
            // Exact server wins; otherwise treat the argument as a group.
            if (holder.registry().info(target).isPresent()) {
                holder.proxy().getPlayer(player.getUniqueId()).ifPresent(p ->
                        holder.queueManager().transferOrQueue(p, target, false));
            } else {
                holder.proxy().getPlayer(player.getUniqueId()).ifPresent(p -> {
                    List<String> outcome = holder.queueManager().transferOrQueue(p, target, true);
                    if (outcome.contains("queued")) player.sendMessage(ProxyMessages.info("That group is full — you have been queued."));
                    else if (outcome.contains("offline")) player.sendMessage(ProxyMessages.error(target + " is offline right now."));
                    else if (outcome.contains("unavailable")) player.sendMessage(ProxyMessages.error("Unknown server/group: " + target));
                });
            }
        }
        @Override public List<String> suggest(Invocation invocation) {
            if (invocation.arguments().length > 1) return List.of();
            String prefix = invocation.arguments().length == 1 ? invocation.arguments()[0].toLowerCase(Locale.ROOT) : "";
            List<String> out = new ArrayList<>();
            for (var info : holder.registry().all()) if (info.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(info.getName());
            for (String g : holder.registry().groups()) if (g.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(g);
            return out;
        }
    }

    static final class PingCommand implements SimpleCommand {
        @Override public void execute(Invocation invocation) {
            Player player = asPlayer(invocation);
            if (player == null) return;
            player.sendMessage(ProxyMessages.info("Your ping is " + player.getPing() + "ms."));
        }
        @Override public List<String> suggest(Invocation invocation) { return List.of(); }
    }

    static final class QueueCommand implements SimpleCommand {
        private final ProxyServerHolder holder;
        QueueCommand(ProxyServerHolder holder) { this.holder = holder; }
        @Override public void execute(Invocation invocation) {
            String[] args = invocation.arguments();
            if (args.length == 0) {
                invocation.source().sendMessage(ProxyMessages.info("Usage: /queue <join|leave|status|list> [group]"));
                return;
            }
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "join" -> {
                    Player player = asPlayer(invocation);
                    if (player == null) return;
                    if (args.length < 2) { player.sendMessage(ProxyMessages.error("Usage: /queue join <group>")); return; }
                    if (holder.queueManager().alreadyThere(player, args[1])) return;
                    if (!holder.queueManager().enqueue(player, args[1]))
                        player.sendMessage(ProxyMessages.error("No queue exists for: " + args[1]));
                }
                case "leave" -> {
                    Player player = asPlayer(invocation);
                    if (player == null) return;
                    if (args.length >= 2 && holder.queueManager().leave(player.getUniqueId(), args[1]))
                        player.sendMessage(ProxyMessages.success("Left the " + args[1].toUpperCase(Locale.ROOT) + " queue."));
                    else player.sendMessage(ProxyMessages.error("You are not in that queue."));
                }
                case "status" -> {
                    Player player = asPlayer(invocation);
                    if (player == null) return;
                    if (args.length < 2) { player.sendMessage(ProxyMessages.error("Usage: /queue status <group>")); return; }
                    int pos = holder.queueManager().queues().position(player.getUniqueId(), args[1].toUpperCase(Locale.ROOT));
                    player.sendMessage(pos > 0
                            ? ProxyMessages.info("Queue position for " + args[1].toUpperCase(Locale.ROOT) + ": " + pos)
                            : ProxyMessages.info("You are not queued for " + args[1].toUpperCase(Locale.ROOT) + "."));
                }
                case "list" -> {
                    StringBuilder sb = new StringBuilder();
                    for (ProxyConfig.QueueDef def : holder.config().queues().values())
                        sb.append("\n").append(def.group()).append(": ").append(holder.queueManager().queues().size(def.targetGroup())).append(" waiting");
                    invocation.source().sendMessage(ProxyMessages.info("Queues:" + sb));
                }
                default -> invocation.source().sendMessage(ProxyMessages.error("Unknown subcommand. Try: join, leave, status, list"));
            }
        }
        @Override public List<String> suggest(Invocation invocation) {
            String[] args = invocation.arguments();
            if (args.length <= 1) {
                String prefix = args.length == 1 ? args[0].toLowerCase(Locale.ROOT) : "";
                return List.of("join", "leave", "status", "list").stream().filter(s -> s.startsWith(prefix)).toList();
            }
            if (args.length == 2) {
                String prefix = args[1].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (String g : holder.registry().groups()) if (g.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(g);
                return out;
            }
            return List.of();
        }
    }
}
