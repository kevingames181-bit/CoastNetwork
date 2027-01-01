package com.coastmc.core.bridge;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.bridge.BridgeProtocol;
import com.coastmc.core.CoastCorePlugin;
import com.coastmc.core.util.ChatUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.messaging.Messenger;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Backend side of the coast:main bridge channel. Sends transfers/queue/status
 * requests to CoastProxy and dispatches incoming messages (broadcasts, staff
 * chat relay, queue positions, status snapshots, module reloads) to handlers
 * registered by other CoastMC modules.
 */
public final class BridgeClient implements PluginMessageListener {
    public record ServerStatus(String name, String group, int players, int max, boolean maintenance, boolean online, boolean enabled) {}
    public record QueueState(String group, int position, int size, long atMillis) {}
    public record Incoming(Player player, BridgeMessage message) {}

    private final CoastCorePlugin plugin;
    private final Map<BridgeMessageType, List<Consumer<Incoming>>> handlers = new ConcurrentHashMap<>();
    private final Map<String, Runnable> reloadHandlers = new ConcurrentHashMap<>();
    private final Map<String, ServerStatus> statusCache = new ConcurrentHashMap<>();
    private final Map<UUID, QueueState> queueStates = new ConcurrentHashMap<>();
    private volatile long statusAt = 0;

    public BridgeClient(CoastCorePlugin plugin) { this.plugin = plugin; }

    public void registerChannels() {
        Messenger messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, BridgeProtocol.CHANNEL);
        messenger.registerIncomingPluginChannel(plugin, BridgeProtocol.CHANNEL, this);
    }

    public void unregisterChannels() {
        try { Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, BridgeProtocol.CHANNEL); } catch (Exception ignored) {}
        try { Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin, BridgeProtocol.CHANNEL); } catch (Exception ignored) {}
    }

    public void registerHandler(BridgeMessageType type, Consumer<Incoming> handler) {
        handlers.computeIfAbsent(type, k -> new CopyOnWriteArrayList<Consumer<Incoming>>()).add(handler);
    }

    public void registerReloadHandler(String module, Runnable handler) { reloadHandlers.put(module.toLowerCase(Locale.ROOT), handler); }

    public boolean send(Player player, BridgeMessage message) {
        if (player == null || !player.isOnline()) return false;
        try {
            player.sendPluginMessage(plugin, BridgeProtocol.CHANNEL, BridgeProtocol.encode(message));
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public void transfer(Player player, String target, boolean isGroup) {
        boolean sent = send(player, BridgeMessage.of(BridgeMessageType.TRANSFER_REQUEST,
                player.getUniqueId().toString(), player.getName(), target, isGroup ? "GROUP" : "SERVER"));
        if (!sent) player.sendMessage(ChatUtil.message("<gray>The proxy bridge is unavailable right now.</gray>"));
    }

    public void queueJoin(Player player, String group) {
        send(player, BridgeMessage.of(BridgeMessageType.QUEUE_JOIN, player.getUniqueId().toString(), player.getName(), group.toUpperCase(Locale.ROOT)));
    }
    public void queueLeave(Player player, String group) {
        send(player, BridgeMessage.of(BridgeMessageType.QUEUE_LEAVE, player.getUniqueId().toString(), group.toUpperCase(Locale.ROOT)));
    }
    public void requestStatus(Player player) {
        send(player, BridgeMessage.of(BridgeMessageType.STATUS_REQUEST, plugin.profiles().serverName()));
    }
    public void staffChat(Player player, String message) {
        send(player, BridgeMessage.of(BridgeMessageType.STAFF_CHAT, player.getName(), message));
    }
    public void kickRequest(Player player, UUID target, String reason) {
        send(player, BridgeMessage.of(BridgeMessageType.KICK_REQUEST, target.toString(), reason));
    }

    /** Periodic heartbeat so the proxy registry sees this backend even with zero players connected via it. */
    public void sendHeartbeat() {
        Player any = Bukkit.getOnlinePlayers().stream().findFirst().orElse(null);
        if (any == null) return;
        String name = plugin.profiles().serverName();
        String group = plugin.getConfig().getString("server.group", plugin.profiles().serverType());
        int port = plugin.getConfig().getInt("server.port", 0);
        String host = plugin.getConfig().getString("server.host", "127.0.0.1");
        send(any, BridgeMessage.of(BridgeMessageType.HEARTBEAT,
                name, String.valueOf(Bukkit.getOnlinePlayers().size()), String.valueOf(Bukkit.getMaxPlayers()),
                host, String.valueOf(port), group == null ? "" : group.toUpperCase(Locale.ROOT)));
    }

    public Map<String, ServerStatus> statusSnapshot() { return Map.copyOf(statusCache); }
    public long statusAgeMillis() { return statusAt == 0 ? Long.MAX_VALUE : System.currentTimeMillis() - statusAt; }
    public Optional<QueueState> queueState(UUID uuid) { return Optional.ofNullable(queueStates.get(uuid)); }

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, @NotNull byte[] message) {
        if (!BridgeProtocol.CHANNEL.equals(channel)) return;
        BridgeMessage decoded;
        try { decoded = BridgeProtocol.decode(message); }
        catch (Exception ex) {
            plugin.getLogger().warning("Malformed bridge message from proxy: " + ex.getMessage());
            return;
        }
        Incoming incoming = new Incoming(player, decoded);
        // Built-in handling first (always safe), then module handlers.
        switch (decoded.type()) {
            case BROADCAST -> player.sendMessage(ChatUtil.prefix().append(Component.text(decoded.field(0), NamedTextColor.WHITE)));
            case ALERT -> player.sendMessage(ChatUtil.prefix().append(Component.text(decoded.field(0), NamedTextColor.YELLOW)));
            case STATUS_SNAPSHOT -> handleStatus(decoded);
            case QUEUE_POSITION -> handleQueuePosition(player, decoded);
            case STAFF_CHAT -> handleStaffChat(decoded);
            case RELOAD_MODULE -> handleReload(decoded);
            default -> {}
        }
        for (Consumer<Incoming> handler : handlers.getOrDefault(decoded.type(), List.of())) {
            try { handler.accept(incoming); }
            catch (Exception ex) { plugin.getLogger().warning("Bridge handler failed for " + decoded.type() + ": " + ex.getMessage()); }
        }
    }

    private void handleStatus(BridgeMessage message) {
        for (String field : message.fields()) {
            if (field == null || !field.contains("=") || !field.contains(":")) continue;
            try {
                String name = field.substring(0, field.indexOf('='));
                String[] parts = field.substring(field.indexOf('=') + 1).split(":");
                // group:players:max:maintenance:online:enabled
                statusCache.put(name, new ServerStatus(name, parts[0],
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                        Boolean.parseBoolean(parts[3]), Boolean.parseBoolean(parts[4]), Boolean.parseBoolean(parts[5])));
            } catch (Exception ignored) {}
        }
        statusAt = System.currentTimeMillis();
    }

    private void handleQueuePosition(Player player, BridgeMessage message) {
        try {
            UUID uuid = UUID.fromString(message.field(0));
            QueueState state = new QueueState(message.field(1), Integer.parseInt(message.field(2)), Integer.parseInt(message.field(3)), System.currentTimeMillis());
            queueStates.put(uuid, state);
            if (state.position() > 0)
                player.sendActionBar(ChatUtil.parse("<gray>Queue <lavender>" + state.group() + "</lavender>: position " + state.position() + "/" + state.size() + "</gray>"));
        } catch (Exception ignored) {}
    }

    private void handleStaffChat(BridgeMessage message) {
        Component line = ChatUtil.parse("<gray>[Staff]</gray> <#C084FC>" + escape(message.field(0)) + "</#C084FC><gray>: </gray>")
                .append(Component.text(message.field(1)));
        for (Player staff : Bukkit.getOnlinePlayers()) if (receivesStaffChat(staff)) staff.sendMessage(line);
    }

    public boolean receivesStaffChat(Player player) {
        if (!player.hasPermission("coast.staffchat")) return false;
        return player.hasPermission("coast.staffchat.receive.default") || plugin.profiles().cached(player.getUniqueId())
                .map(p -> p.getPreferences().isStaffChatSpy()).orElse(false);
    }

    private void handleReload(BridgeMessage message) {
        String module = message.field(0).trim().toLowerCase(Locale.ROOT);
        if (module.isEmpty() || module.equals("coastcore")) {
            plugin.reloadAllConfigs();
            return;
        }
        Runnable handler = reloadHandlers.get(module);
        if (handler != null) {
            try { handler.run(); }
            catch (Exception ex) { plugin.getLogger().warning("Module reload failed for " + module + ": " + ex.getMessage()); }
        }
    }

    private String escape(String s) { return s == null ? "" : s.replace("<", "").replace(">", ""); }

    public void clearPlayer(UUID uuid) { queueStates.remove(uuid); }
}
