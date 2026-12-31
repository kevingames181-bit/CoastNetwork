package com.coastmc.api.matchmaking;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure matchmaking logic: players enqueue per gamemode; a match ticket is
 * formed once the minimum is reached (taking up to the maximum, highest
 * priority first, then earliest queued). Game servers poll for tickets.
 */
public final class MatchmakingService {
    private record Waiting(UUID uuid, int priority, long queuedAt) implements Comparable<Waiting> {
        @Override public int compareTo(Waiting o) {
            int p = Integer.compare(o.priority, this.priority);
            if (p != 0) return p;
            int t = Long.compare(this.queuedAt, o.queuedAt);
            return t != 0 ? t : this.uuid.compareTo(o.uuid);
        }
    }
    private record GameDef(int min, int max) {}

    private final Map<String, GameDef> games = new ConcurrentHashMap<>();
    private final Map<String, TreeSet<Waiting>> queues = new ConcurrentHashMap<>();

    public void registerGame(String gameId, int minPlayers, int maxPlayers) {
        if (minPlayers < 1 || maxPlayers < minPlayers) throw new IllegalArgumentException("Invalid player bounds for " + gameId);
        games.put(gameId.toLowerCase(Locale.ROOT), new GameDef(minPlayers, maxPlayers));
    }

    public boolean isRegistered(String gameId) { return games.containsKey(gameId.toLowerCase(Locale.ROOT)); }

    public synchronized void enqueue(String gameId, UUID player, int priority) {
        String id = gameId.toLowerCase(Locale.ROOT);
        if (!games.containsKey(id)) throw new IllegalArgumentException("Unregistered game: " + gameId);
        TreeSet<Waiting> q = queues.computeIfAbsent(id, k -> new TreeSet<>());
        q.removeIf(w -> w.uuid().equals(player));
        q.add(new Waiting(player, priority, System.currentTimeMillis()));
    }

    public synchronized boolean leave(String gameId, UUID player) {
        TreeSet<Waiting> q = queues.get(gameId.toLowerCase(Locale.ROOT));
        return q != null && q.removeIf(w -> w.uuid().equals(player));
    }

    public synchronized void removePlayer(UUID player) {
        for (TreeSet<Waiting> q : queues.values()) q.removeIf(w -> w.uuid().equals(player));
    }

    /** Forms a match when enough players are waiting. */
    public synchronized Optional<MatchTicket> pollReady(String gameId) {
        String id = gameId.toLowerCase(Locale.ROOT);
        GameDef def = games.get(id);
        TreeSet<Waiting> q = queues.get(id);
        if (def == null || q == null || q.size() < def.min()) return Optional.empty();
        List<UUID> players = new ArrayList<>();
        while (!q.isEmpty() && players.size() < def.max()) players.add(q.pollFirst().uuid());
        return Optional.of(new MatchTicket(UUID.randomUUID(), id, players, System.currentTimeMillis()));
    }

    public synchronized int queueSize(String gameId) {
        TreeSet<Waiting> q = queues.get(gameId.toLowerCase(Locale.ROOT));
        return q == null ? 0 : q.size();
    }

    public synchronized int position(String gameId, UUID player) {
        TreeSet<Waiting> q = queues.get(gameId.toLowerCase(Locale.ROOT));
        if (q == null) return -1;
        int pos = 1;
        for (Waiting w : q) { if (w.uuid().equals(player)) return pos; pos++; }
        return -1;
    }

    public synchronized List<UUID> snapshot(String gameId) {
        TreeSet<Waiting> q = queues.get(gameId.toLowerCase(Locale.ROOT));
        if (q == null) return List.of();
        List<UUID> out = new ArrayList<>();
        for (Waiting w : q) out.add(w.uuid());
        return out;
    }

    public int minPlayers(String gameId) { GameDef d = games.get(gameId.toLowerCase(Locale.ROOT)); return d == null ? 0 : d.min(); }
    public int maxPlayers(String gameId) { GameDef d = games.get(gameId.toLowerCase(Locale.ROOT)); return d == null ? 0 : d.max(); }
}
