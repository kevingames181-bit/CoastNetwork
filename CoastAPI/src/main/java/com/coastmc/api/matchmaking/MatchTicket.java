package com.coastmc.api.matchmaking;

import java.util.List;
import java.util.UUID;

/** A formed match ready to be assigned to an arena instance. */
public record MatchTicket(UUID id, String gameId, List<UUID> players, long createdAtMillis) {
    public MatchTicket { players = List.copyOf(players); }
}
