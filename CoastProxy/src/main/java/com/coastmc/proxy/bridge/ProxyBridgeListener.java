package com.coastmc.proxy.bridge;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.bridge.BridgeProtocol;
import com.coastmc.api.model.ServerInfo;
import com.coastmc.proxy.queue.ProxyQueueManager;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.util.ProxyMessages;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.*;

/**
 * Proxy side of the backend bridge ({@code coast:main} channel).
 * Every request is attributed to the connected player on the sending backend;
 * transfers/queues are only honoured for that player unless the sender holds
 * the matching staff permission on the proxy.
 */
public final class ProxyBridgeListener {
    private final ProxyServer proxy;
    private final ServerRegistry registry;
    private final ProxyQueueManager queueManager;
    private final com.coastmc.proxy.config.ProxyConfig config;
    private final org.slf4j.Logger logger;

    public ProxyBridgeListener(ProxyServer proxy, ServerRegistry registry, ProxyQueueManager queueManager,
                               com.coastmc.proxy.config.ProxyConfig config, org.slf4j.Logger logger) {
        this.proxy = proxy;
        this.registry = registry;
        this.queueManager = queueManager;
        this.config = config;
        this.logger = logger;
    }

    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().getId().equals("coast:main")) return;
        if (!(event.getSource() instanceof ServerConnection connection)) {
            event.setResult(PluginMessageEvent.ForwardResult.handled());
            return;
        }
        Player sender = connection.getPlayer();
        BridgeMessage message;
        try {
            message = BridgeProtocol.decode(event.getData());
        } catch (Exception ex) {
            logger.warn("[Bridge] Malformed message from " + sender.getUsername() + ": " + ex.getMessage());
            return;
        }
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        try {
            handle(sender, connection, message);
        } catch (Exception ex) {
            logger.warn("[Bridge] Failed handling " + message.type() + " from " + sender.getUsername() + ": " + ex);
        }
    }

    private void handle(Player sender, ServerConnection connection, BridgeMessage message) {
        switch (message.type()) {
            case TRANSFER_REQUEST -> handleTransfer(sender, message);
            case TELEPORT_REQUEST -> {
                String targetUuid = message.field(0);
                String serverName = message.field(1);
                if (sender.hasPermission("coast.staff.teleport")) {
                    proxy.getPlayer(UUID.fromString(targetUuid)).ifPresent(target -> {
                        registry.chooseSpecific(serverName).ifPresent(server ->
                                target.createConnectionRequest(server).connectWithIndication());
                    });
                }
            }
            case QUEUE_JOIN -> {
                String uuidText = message.field(0);
                String group = message.field(2);
                if (isSelfOrStaff(sender, uuidText)) {
                    proxy.getPlayer(UUID.fromString(uuidText)).ifPresent(player -> {
                        if (!queueManager.alreadyThere(player, group)) queueManager.enqueue(player, group);
                    });
                }
            }
            case QUEUE_LEAVE -> queueManager.leave(UUID.fromString(message.field(0)), message.field(1));
            case STATUS_REQUEST -> sendStatusSnapshot(sender, connection);
            case HEARTBEAT -> handleHeartbeat(connection, message);
            case STAFF_CHAT -> relayStaffChat(sender, connection, message);
            case BROADCAST, ALERT -> {
                if (sender.hasPermission("coast.admin.broadcast") || sender.hasPermission("coast.staff.alert")) {
                    Component text = ProxyMessages.prefix().append(message.type() == BridgeMessageType.ALERT
                            ? Component.text("[ALERT] " + message.field(0), NamedTextColor.YELLOW) : Component.text(message.field(0)));
                    boolean skipOrigin = message.field(1).equals("other-servers");
                    for (Player p : proxy.getAllPlayers())
                        if (!skipOrigin || !connection.getServer().getPlayersConnected().contains(p)) p.sendMessage(text);
                }
            }
            case KICK_REQUEST -> {
                String uuidText = message.field(0);
                if (isSelfOrStaff(sender, uuidText) || sender.hasPermission("coast.punish.kick")) {
                    proxy.getPlayer(UUID.fromString(uuidText)).ifPresent(target ->
                            target.disconnect(Component.text(message.field(1))));
                }
            }
            case RELOAD_MODULE -> {
                // Broadcast the reload request to all backends; connected players on each
                // backend dispatch it to that server's registered module reload handler.
                byte[] data = BridgeProtocol.encode(message);
                for (RegisteredServer server : proxy.getAllServers())
                    server.sendPluginMessage(ProxyQueueManager.CHANNEL, data);
            }
            default -> { /* STATUS_SNAPSHOT / QUEUE_POSITION are proxy -> backend only */ }
        }
    }

    private boolean isSelfOrStaff(Player sender, String uuidText) {
        try { return sender.getUniqueId().equals(UUID.fromString(uuidText)) || sender.hasPermission("coast.staff"); }
        catch (Exception e) { return false; }
    }

    private void handleTransfer(Player sender, BridgeMessage message) {
        String targetUuid = message.field(0);
        String target = message.field(2);
        String kind = message.field(3);
        if (!isSelfOrStaff(sender, targetUuid)) return;
        proxy.getPlayer(sender.getUniqueId()).ifPresent(player -> {
            List<String> outcome = queueManager.transferOrQueue(player, target, "GROUP".equalsIgnoreCase(kind));
            if (outcome.contains("queued")) player.sendMessage(ProxyMessages.info("Target is full — you have been queued."));
            else if (outcome.contains("offline")) player.sendMessage(ProxyMessages.error("That server is offline right now."));
            else if (outcome.contains("unavailable")) player.sendMessage(ProxyMessages.error("That server/group is currently unavailable."));
        });
    }

    private void handleHeartbeat(ServerConnection connection, BridgeMessage message) {
        String name = message.field(0).isBlank() ? connection.getServerInfo().getName() : message.field(0);
        int online = parseInt(message.field(1), 0);
        int max = parseInt(message.field(2), 0);
        String host = message.field(3);
        int port = parseInt(message.field(4), 0);
        String group = message.field(5);
        registry.info(name).ifPresentOrElse(info -> {
            info.setOnline(true);
            info.setCachedPlayers(online);
            if (max > 0) info.setCachedMax(max);
        }, () -> registry.registerDynamic(name, group, host, port, max, config.allowDynamicRegistration()));
    }

    private void relayStaffChat(Player sender, ServerConnection connection, BridgeMessage message) {
        String displayName = message.field(0).isBlank() ? sender.getUsername() : message.field(0);
        String text = message.field(1);
        String origin = connection.getServerInfo().getName();
        BridgeMessage relay = BridgeMessage.of(BridgeMessageType.STAFF_CHAT, displayName, text, origin);
        byte[] data = BridgeProtocol.encode(relay);
        for (RegisteredServer server : proxy.getAllServers()) {
            if (server.getServerInfo().getName().equals(origin)) continue;
            server.sendPluginMessage(ProxyQueueManager.CHANNEL, data);
        }
    }

    private void sendStatusSnapshot(Player sender, ServerConnection connection) {
        List<String> fields = new ArrayList<>();
        fields.add(connection.getServerInfo().getName());
        for (ServerInfo info : registry.all()) {
            int players = proxy.getServer(info.getName()).map(s -> s.getPlayersConnected().size()).orElse(info.getCachedPlayers());
            int max = info.getCachedMax() > 0 ? info.getCachedMax() : info.getMaxPlayers();
            fields.add(info.getName() + "=" + info.getGroup() + ":" + players + ":" + max + ":" + info.isMaintenance() + ":" + info.isOnline() + ":" + info.isEnabled());
        }
        // Chunk to stay below the 64-field protocol cap.
        for (int i = 0; i < fields.size(); i += 50) {
            List<String> chunk = new ArrayList<>(fields.subList(i, Math.min(fields.size(), i + 50)));
            if (i == 0) chunk.add(0, ""); // keep first field the requesting server
            BridgeMessage snapshot = new BridgeMessage(BridgeMessageType.STATUS_SNAPSHOT, chunk);
            connection.sendPluginMessage(ProxyQueueManager.CHANNEL, BridgeProtocol.encode(snapshot));
        }
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (Exception e) { return def; }
    }
}
