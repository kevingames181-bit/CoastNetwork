package com.coastmc.api.model;

import java.util.Objects;
import java.util.UUID;

/** One player waiting for a server group slot. Higher priority is served first; ties break by queue time. */
public class QueueEntry implements Comparable<QueueEntry> {
    private final UUID uuid;
    private final String name;
    private final String targetGroup;
    private final int priority;
    private final long queuedAtMillis;

    public QueueEntry(UUID uuid, String name, String targetGroup, int priority) {
        this(uuid, name, targetGroup, priority, System.currentTimeMillis());
    }
    public QueueEntry(UUID uuid, String name, String targetGroup, int priority, long queuedAtMillis) {
        this.uuid = Objects.requireNonNull(uuid);
        this.name = name == null ? "" : name;
        this.targetGroup = targetGroup == null ? "" : targetGroup.toUpperCase();
        this.priority = priority;
        this.queuedAtMillis = queuedAtMillis;
    }
    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public String getTargetGroup() { return targetGroup; }
    public int getPriority() { return priority; }
    public long getQueuedAtMillis() { return queuedAtMillis; }
    @Override public int compareTo(QueueEntry o) {
        int byPriority = Integer.compare(o.priority, this.priority);
        if (byPriority != 0) return byPriority;
        int byTime = Long.compare(this.queuedAtMillis, o.queuedAtMillis);
        return byTime != 0 ? byTime : this.uuid.compareTo(o.uuid);
    }
}
