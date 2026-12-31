package com.coastmc.api.queue;

import com.coastmc.api.model.QueueEntry;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

/**
 * Pure, thread-safe queue logic shared by the proxy queue.
 * Ordering: priority descending, then earliest queued first.
 * One entry per player per target group.
 */
public final class QueueManager {
    private final Map<String, TreeSet<QueueEntry>> queues = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> memberships = new ConcurrentHashMap<>();

    public synchronized void enqueue(QueueEntry entry) {
        Objects.requireNonNull(entry);
        TreeSet<QueueEntry> queue = queues.computeIfAbsent(entry.getTargetGroup(), k -> new TreeSet<>());
        queue.removeIf(e -> e.getUuid().equals(entry.getUuid()));
        queue.add(entry);
        memberships.computeIfAbsent(entry.getUuid(), k -> ConcurrentHashMap.newKeySet()).add(entry.getTargetGroup());
    }

    public synchronized boolean remove(UUID uuid, String targetGroup) {
        String target = targetGroup.toUpperCase(Locale.ROOT);
        TreeSet<QueueEntry> queue = queues.get(target);
        boolean removed = queue != null && queue.removeIf(e -> e.getUuid().equals(uuid));
        Set<String> groups = memberships.get(uuid);
        if (groups != null) { groups.remove(target); if (groups.isEmpty()) memberships.remove(uuid); }
        return removed;
    }

    public synchronized void removePlayer(UUID uuid) {
        Set<String> groups = memberships.remove(uuid);
        if (groups == null) return;
        for (String g : groups) {
            TreeSet<QueueEntry> q = queues.get(g);
            if (q != null) q.removeIf(e -> e.getUuid().equals(uuid));
        }
    }

    public synchronized boolean isQueued(UUID uuid, String targetGroup) {
        return position(uuid, targetGroup) > 0;
    }

    /** 1-based position, or -1 when not queued. */
    public synchronized int position(UUID uuid, String targetGroup) {
        TreeSet<QueueEntry> queue = queues.get(targetGroup.toUpperCase(Locale.ROOT));
        if (queue == null) return -1;
        int pos = 1;
        for (QueueEntry e : queue) {
            if (e.getUuid().equals(uuid)) return pos;
            pos++;
        }
        return -1;
    }

    public synchronized Optional<QueueEntry> peek(String targetGroup) {
        TreeSet<QueueEntry> queue = queues.get(targetGroup.toUpperCase(Locale.ROOT));
        return queue == null || queue.isEmpty() ? Optional.empty() : Optional.of(queue.first());
    }

    /**
     * If a slot is available, removes and returns the next player.
     * @param availableSlots number of free slots on the target server right now
     */
    public synchronized Optional<QueueEntry> pollNext(String targetGroup, int availableSlots) {
        if (availableSlots <= 0) return Optional.empty();
        TreeSet<QueueEntry> queue = queues.get(targetGroup.toUpperCase(Locale.ROOT));
        if (queue == null || queue.isEmpty()) return Optional.empty();
        QueueEntry next = queue.pollFirst();
        Set<String> groups = memberships.get(next.getUuid());
        if (groups != null) { groups.remove(next.getTargetGroup()); if (groups.isEmpty()) memberships.remove(next.getUuid()); }
        return Optional.of(next);
    }

    /** Convenience: poll using a live slot supplier (e.g. maxPlayers - currentPlayers). */
    public Optional<QueueEntry> pollNext(String targetGroup, IntSupplier availableSlots) {
        return pollNext(targetGroup, availableSlots.getAsInt());
    }

    public synchronized int size(String targetGroup) {
        TreeSet<QueueEntry> q = queues.get(targetGroup.toUpperCase(Locale.ROOT));
        return q == null ? 0 : q.size();
    }

    public synchronized List<QueueEntry> snapshot(String targetGroup) {
        TreeSet<QueueEntry> q = queues.get(targetGroup.toUpperCase(Locale.ROOT));
        return q == null ? List.of() : List.copyOf(q);
    }

    public synchronized Set<String> targets() { return Set.copyOf(queues.keySet()); }
    public synchronized boolean isInAnyQueue(UUID uuid) { return memberships.containsKey(uuid); }
}
