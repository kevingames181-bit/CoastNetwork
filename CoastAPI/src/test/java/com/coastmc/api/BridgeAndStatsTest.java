package com.coastmc.api;

import com.coastmc.api.bridge.BridgeMessage;
import com.coastmc.api.bridge.BridgeMessageType;
import com.coastmc.api.bridge.BridgeProtocol;
import com.coastmc.api.model.StatisticEntry;
import com.coastmc.api.stats.LeaderboardCalculator;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BridgeAndStatsTest {
    @Test void bridgeRoundTrip() {
        BridgeMessage msg = BridgeMessage.of(BridgeMessageType.TRANSFER_REQUEST, "uuid-1", "Steve", "LOBBY", "GROUP");
        BridgeMessage decoded = BridgeProtocol.decode(BridgeProtocol.encode(msg));
        assertEquals(BridgeMessageType.TRANSFER_REQUEST, decoded.type());
        assertEquals(List.of("uuid-1", "Steve", "LOBBY", "GROUP"), decoded.fields());
    }

    @Test void leaderboardSortsWinsDescBestTimeAsc() {
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        StatisticEntry ea = new StatisticEntry(a, "trialx"); ea.setGamesPlayed(10); ea.setGamesWon(7); ea.setBestTimeMillis(5000L);
        StatisticEntry eb = new StatisticEntry(b, "trialx"); eb.setGamesPlayed(10); eb.setGamesWon(9); eb.setBestTimeMillis(3000L);
        StatisticEntry ec = new StatisticEntry(c, "trialx"); ec.setGamesPlayed(1); ec.setGamesWon(0); ec.setBestTimeMillis(9000L);
        var byWins = LeaderboardCalculator.top(List.of(ea, eb, ec), "wins", 10, u -> "p", String::valueOf);
        assertEquals(b, byWins.get(0).uuid());
        assertEquals(a, byWins.get(1).uuid());
        var byTime = LeaderboardCalculator.top(List.of(ea, eb, ec), "best_time", 10, u -> "p", String::valueOf);
        assertEquals(b, byTime.get(0).uuid());
        assertEquals(a, byTime.get(1).uuid());
    }

    @Test void punishmentExpiry() {
        com.coastmc.api.model.Punishment p = new com.coastmc.api.model.Punishment(
                UUID.randomUUID(), "Steve", com.coastmc.api.model.PunishmentType.TEMPBAN, "cheating");
        p.setCreatedAt(1000);
        p.setExpiresAt(2000L);
        assertTrue(p.isActive(1500));
        assertFalse(p.isActive(2000));
        assertFalse(p.isActive(3000));
        p.setRevoked(true);
        assertFalse(p.isActive(1500));
    }
}
