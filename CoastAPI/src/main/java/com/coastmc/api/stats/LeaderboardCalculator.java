package com.coastmc.api.stats;

import com.coastmc.api.model.StatisticEntry;

import java.util.*;
import java.util.function.Function;

/** Pure leaderboard computation from persistent statistic entries. */
public final class LeaderboardCalculator {
    private LeaderboardCalculator() {}

    public static List<LeaderboardEntry> top(Collection<StatisticEntry> entries, String field, int limit,
                                             Function<UUID, String> nameResolver,
                                             Function<Double, String> formatter) {
        if (entries == null || entries.isEmpty() || limit <= 0) return List.of();
        boolean ascending = field != null && field.toLowerCase(Locale.ROOT).replace('-', '_').startsWith("best_time");
        List<StatisticEntry> sorted = new ArrayList<>(entries);
        sorted.sort((x, y) -> {
            double vx = x.getValue(field);
            double vy = y.getValue(field);
            int cmp = ascending ? Double.compare(vx, vy) : Double.compare(vy, vx);
            if (cmp != 0) return cmp;
            return Long.compare(x.getGamesWon(), y.getGamesWon());
        });
        List<LeaderboardEntry> out = new ArrayList<>();
        int rank = 1;
        for (StatisticEntry e : sorted) {
            if (out.size() >= limit) break;
            // Skip entries that never played (best-time sorts them last via Double.MAX_VALUE anyway)
            if (e.getGamesPlayed() == 0 && !ascending) continue;
            double value = e.getValue(field);
            if (ascending && value >= Double.MAX_VALUE / 2) continue;
            String name = nameResolver == null ? "" : nameResolver.apply(e.getUuid());
            String formatted = formatter == null ? String.valueOf(value) : formatter.apply(value);
            out.add(new LeaderboardEntry(rank++, e.getUuid(), name == null ? "" : name, value, formatted));
        }
        return out;
    }
}
