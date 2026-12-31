package com.coastmc.api.stats;

import java.util.UUID;

public record LeaderboardEntry(int rank, UUID uuid, String name, double value, String formatted) {}
