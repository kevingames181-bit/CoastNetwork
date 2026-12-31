package com.coastmc.api.voting;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Pure voting logic for gamemode / map / environment / team / modifier votes.
 * Supports weighted votes (permission-based weights are applied by callers),
 * vote changes and deterministic tie-breaking via an injected Random.
 */
public final class VotingService {
    private final Map<String, VotingSession> sessions = new ConcurrentHashMap<>();
    private final Supplier<Random> randomSupplier;

    public VotingService() { this(() -> new Random()); }
    public VotingService(Supplier<Random> randomSupplier) { this.randomSupplier = randomSupplier; }

    public VotingSession createSession(String id, List<String> options, long timeoutSeconds) {
        if (options == null || options.size() < 2) throw new IllegalArgumentException("Voting needs at least two options");
        VotingSession session = new VotingSession(id, List.copyOf(options), timeoutSeconds);
        sessions.put(id, session);
        return session;
    }

    public VotingSession session(String id) { return sessions.get(id); }

    public void vote(String sessionId, UUID player, String option, int weight) {
        VotingSession session = sessions.get(sessionId);
        if (session == null) throw new IllegalArgumentException("No voting session: " + sessionId);
        session.vote(player, option, Math.max(1, weight));
    }

    public boolean isExpired(String sessionId) {
        VotingSession s = sessions.get(sessionId);
        return s != null && s.isExpired(System.currentTimeMillis());
    }

    public VotingResult close(String sessionId) {
        VotingSession session = sessions.remove(sessionId);
        if (session == null) throw new IllegalArgumentException("No voting session: " + sessionId);
        Map<String, Integer> counts = session.countsSnapshot();
        int best = -1;
        for (int v : counts.values()) best = Math.max(best, v);
        List<String> tied = new ArrayList<>();
        // Preserve option order for stable behaviour, then pick randomly among ties (incl. zero-vote case).
        for (String option : session.options()) {
            int v = counts.getOrDefault(option, 0);
            if (v == best) tied.add(option);
        }
        String winner = tied.get(randomSupplier.get().nextInt(tied.size()));
        return new VotingResult(sessionId, winner, counts.getOrDefault(winner, 0), counts, session.voterCount());
    }

    public void cancel(String sessionId) { sessions.remove(sessionId); }
    public Set<String> sessionIds() { return Set.copyOf(sessions.keySet()); }
}
