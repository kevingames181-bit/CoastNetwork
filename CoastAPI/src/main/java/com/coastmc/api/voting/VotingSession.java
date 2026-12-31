package com.coastmc.api.voting;

import java.util.*;

public final class VotingSession {
    private final String id;
    private final List<String> options;
    private final long createdAtMillis;
    private final long timeoutSeconds;
    private final Map<UUID, String> choices = new HashMap<>();
    private final Map<UUID, Integer> weights = new HashMap<>();

    public VotingSession(String id, List<String> options, long timeoutSeconds) {
        this.id = id; this.options = options; this.timeoutSeconds = timeoutSeconds;
        this.createdAtMillis = System.currentTimeMillis();
    }

    public synchronized void vote(UUID player, String option, int weight) {
        if (!options.contains(option)) throw new IllegalArgumentException("Invalid option '" + option + "' for options " + options);
        choices.put(player, option);
        weights.put(player, weight);
    }

    public synchronized Map<String, Integer> countsSnapshot() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String o : options) counts.put(o, 0);
        for (Map.Entry<UUID, String> e : choices.entrySet())
            counts.merge(e.getValue(), weights.getOrDefault(e.getKey(), 1), Integer::sum);
        return counts;
    }

    public synchronized Map<UUID, String> choicesSnapshot() { return Map.copyOf(choices); }
    public synchronized int voterCount() { return choices.size(); }
    public String id() { return id; }
    public List<String> options() { return options; }
    public boolean isExpired(long now) { return timeoutSeconds > 0 && now - createdAtMillis >= timeoutSeconds * 1000L; }
    public long remainingSeconds(long now) {
        if (timeoutSeconds <= 0) return -1;
        return Math.max(0, timeoutSeconds - ((now - createdAtMillis) / 1000));
    }
}
