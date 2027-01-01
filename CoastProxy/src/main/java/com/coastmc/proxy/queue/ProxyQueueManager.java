package com.coastmc.proxy.queue;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.bridge.BridgeProtocol;
import com.coastmc.api.model.QueueEntry;
import com.coastmc.api.queue.QueueManager;
import com.coastmc.proxy.config.ProxyConfig;
import com.coastmc.proxy.server.ServerRegistry;
import com.coastmc.proxy.util.ProxyMessages;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Live proxy queue: when a target group has a free slot the next queued player
 * (priority order from the API QueueManager) is connected automatically and
 * notified of their position while they wait.
 */
public final class ProxyQueueManager {
    public static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.create("coast", "main");

    private final ProxyServer proxy;
    private final ProxyConfig config;
    private final ServerRegistry registry;
    private final QueueManager queues = new QueueManager();
    private final AtomicBoolean ticking = new AtomicBoolean(false);
    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    private static final long RETRY_MILLIS = 15_000;
    private static final int MAX_TRIES = 3;
    private record Attempt(int tries, long nextAt) {}

    public ProxyQueueManager(ProxyServer proxy, ProxyConfig config, ServerRegistry registry) {
        this.proxy = proxy;
        this.config = config;
        this.registry = registry;
    }

    public QueueManager queues() { return queues; }

    public int priorityFor(Player player, String group) {
        int best = 0;
        var defOpt = config.queue(group);
        if (defOpt.isPresent()) {
            for (Map.Entry<String, Integer> e : defOpt.get().priorities().entrySet())
                if (player.hasPermission(e.getKey())) best = Math.max(best, e.getValue());
        }
        return best;
    }

    public synchronized boolean enqueue(Player player, String targetGroup) {
        String group = targetGroup.toUpperCase(Locale.ROOT);
        if (!config.queueEnabled()) return false;
        Optional<ProxyConfig.QueueDef> def = config.queue(group);
        if (def.isEmpty() || !def.get().enabled()) return false;
        String target = def.get().targetGroup();
        attempts.remove(attemptKey(player.getUniqueId(), target));
        queues.enqueue(new QueueEntry(player.getUniqueId(), player.getUsername(), target, priorityFor(player, group)));
        player.sendMessage(ProxyMessages.info("You are queued for " + target + " (position " + queues.position(player.getUniqueId(), target) + ")."));
        return true;
    }

    public boolean leave(UUID uuid, String group) { return queues.remove(uuid, group.toUpperCase(Locale.ROOT)); }

    public synchronized void tick() {
        if (!ticking.compareAndSet(false, true)) return;
        try {
            for (ProxyConfig.QueueDef def : config.queues().values()) {
                if (!def.enabled()) continue;
                String target = def.targetGroup();
                if (queues.size(target) == 0) continue;
                Optional<RegisteredServer> server = registry.chooseInGroup(target);
                if (server.isEmpty()) { notifyPositions(target); continue; }
                ServerInfo info = server.get().getServerInfo();
                com.coastmc.api.model.ServerInfo model = registry.info(info.getName()).orElse(null);
                int capacity = model != null && model.getCachedMax() > 0 ? model.getCachedMax() : model != null ? model.getMaxPlayers() : 0;
                int available = capacity <= 0 ? queues.size(target) : Math.max(0, capacity - server.get().getPlayersConnected().size());
                long now = System.currentTimeMillis();
                for (QueueEntry entry : queues.snapshot(target)) {
                    if (available <= 0) break;
                    Optional<Player> player = proxy.getPlayer(entry.getUuid());
                    if (player.isEmpty()) { queues.remove(entry.getUuid(), target); continue; }
                    String key = attemptKey(entry.getUuid(), target);
                    Attempt last = attempts.get(key);
                    if (last != null && now < last.nextAt()) continue;
                    int tries = last == null ? 1 : last.tries() + 1;
                    attempts.put(key, new Attempt(tries, now + RETRY_MILLIS));
                    final RegisteredServer destination = server.get();
                    destination.sendPluginMessage(CHANNEL, BridgeProtocol.encode(BridgeMessage.of(
                            BridgeMessageType.QUEUE_POSITION, entry.getUuid().toString(), target, "0", "0")));
                    player.get().createConnectionRequest(destination).connectWithIndication().whenComplete((ok, err) -> {
                        if (ok != null && ok || tries >= MAX_TRIES) {
                            queues.remove(entry.getUuid(), target);
                            attempts.remove(key);
                        }
                        if (ok == null || !ok) player.get().sendMessage(ProxyMessages.info(tries < MAX_TRIES
                                ? "Could not join " + target + " yet, trying again in " + RETRY_MILLIS / 1000 + " seconds."
                                : "Could not join " + target + ", so you left the queue."));
                    });
                    // Do not poll-remove yet: removal happens on successful connection above,
                    // and the player keeps their position if the connection fails.
                    break;
                }
                notifyPositions(target);
            }
        } finally {
            ticking.set(false);
        }
    }

    private static String attemptKey(UUID uuid, String target) { return uuid + ":" + target; }

    public void forget(UUID uuid) {
        queues.removePlayer(uuid);
        attempts.keySet().removeIf(key -> key.startsWith(uuid.toString()));
    }

    public boolean alreadyThere(Player player, String group) {
        Optional<RegisteredServer> current = registry.currentInGroup(player, group);
        current.ifPresent(server -> player.sendMessage(ProxyMessages.info("You are already on " + server.getServerInfo().getName() + ".")));
        return current.isPresent();
    }

    private void notifyPositions(String target) {
        for (QueueEntry entry : queues.snapshot(target)) {
            proxy.getPlayer(entry.getUuid()).ifPresent(player -> {
                int pos = queues.position(entry.getUuid(), target);
                int size = queues.size(target);
                player.sendActionBar(ProxyMessages.accent("Queue " + target + ": " + pos + "/" + size));
                player.getCurrentServer().ifPresent(conn -> conn.sendPluginMessage(CHANNEL,
                        BridgeProtocol.encode(BridgeMessage.of(BridgeMessageType.QUEUE_POSITION,
                                entry.getUuid().toString(), target, String.valueOf(pos), String.valueOf(size)))));
            });
        }
    }

    /** Tries an immediate transfer; queues the player when the target group is currently full. */
    public List<String> transferOrQueue(Player player, String serverOrGroup, boolean isGroup) {
        if (isGroup) {
            String group = serverOrGroup.toUpperCase(Locale.ROOT);
            if (alreadyThere(player, group)) return List.of();
            if (registry.isGroupOffline(group)) return List.of("offline");
            Optional<RegisteredServer> chosen = registry.chooseInGroup(group);
            String groupName = group;
            if (chosen.isPresent()) {
                List<String> result = new ArrayList<>();
                player.createConnectionRequest(chosen.get()).connectWithIndication().whenComplete((ok, err) -> {
                    if (ok != null && ok) queues.remove(player.getUniqueId(), groupName);
                    else if (!enqueue(player, groupName)) result.add("unavailable");
                });
                return List.of();
            }
            if (enqueue(player, groupName)) return List.of("queued");
            return List.of("unavailable");
        }
        Optional<RegisteredServer> server = registry.chooseSpecific(serverOrGroup);
        if (server.isEmpty()) return List.of("unavailable");
        player.createConnectionRequest(server.get()).connectWithIndication();
        return List.of();
    }
}
