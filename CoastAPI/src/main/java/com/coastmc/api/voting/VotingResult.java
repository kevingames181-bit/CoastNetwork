package com.coastmc.api.voting;

import java.util.Map;

public record VotingResult(String sessionId, String winner, int winningVotes, Map<String, Integer> counts, int totalVotes) {}
