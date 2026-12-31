package com.coastmc.api.stats;

import com.coastmc.api.model.StatisticEntry;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface StatisticsService {
    CompletableFuture<StatisticEntry> get(UUID uuid, String gamemode);
    CompletableFuture<Void> recordPlayed(UUID uuid, String gamemode);
    CompletableFuture<Void> recordWin(UUID uuid, String gamemode);
    CompletableFuture<Void> recordLoss(UUID uuid, String gamemode);
    CompletableFuture<Void> recordElimination(UUID uuid, String gamemode);
    CompletableFuture<Void> recordDeath(UUID uuid, String gamemode);
    CompletableFuture<Void> recordBestTime(UUID uuid, String gamemode, long millis);
    CompletableFuture<Void> recordAccuracy(UUID uuid, String gamemode, double accuracy);
    CompletableFuture<Void> addCustom(UUID uuid, String gamemode, String key, double value);
    CompletableFuture<Void> addPlaytime(UUID uuid, String gamemode, long seconds);
    CompletableFuture<List<LeaderboardEntry>> top(String gamemode, String field, int limit);
    CompletableFuture<Map<String, StatisticEntry>> snapshot(String gamemode);
}
