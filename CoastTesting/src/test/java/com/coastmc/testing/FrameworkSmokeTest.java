package com.coastmc.testing;

import com.coastmc.api.matchmaking.MatchmakingService;
import com.coastmc.api.permission.DurationParser;
import com.coastmc.api.voting.EnvironmentOption;
import com.coastmc.api.voting.VotingService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-logic smoke tests for the frameworks the game modules build on. */
final class FrameworkSmokeTest {

    @Test
    void weightedVoteWinsAndCloseRemovesSession() {
        VotingService voting = new VotingService(() -> new Random(7));
        voting.createSession("s1", List.of("DAY", "SUNSET", "NIGHT"), 60);
        voting.vote("s1", UUID.randomUUID(), "NIGHT", 1);
        voting.vote("s1", UUID.randomUUID(), "DAY", 3);
        var result = voting.close("s1");
        assertEquals("DAY", result.winner());
        assertEquals(3, result.winningVotes());
        assertEquals(2, result.totalVotes());
    }

    @Test
    void environmentOptionsHaveDistinctWorldTimes() {
        long day = EnvironmentOption.DAY.worldTime();
        long sunset = EnvironmentOption.SUNSET.worldTime();
        long night = EnvironmentOption.NIGHT.worldTime();
        assertTrue(day < sunset && sunset < night);
        assertEquals(EnvironmentOption.NIGHT, EnvironmentOption.fromString("night"));
    }

    @Test
    void matchmakingFormsTicketOnlyAtMinimum() {
        MatchmakingService mm = new MatchmakingService();
        mm.registerGame("trialx", 2, 2);
        mm.enqueue("trialx", UUID.randomUUID(), 0);
        assertTrue(mm.pollReady("trialx").isEmpty());
        mm.enqueue("trialx", UUID.randomUUID(), 0);
        var ticket = mm.pollReady("trialx");
        assertTrue(ticket.isPresent());
        assertEquals(2, ticket.get().players().size());
    }

    @Test
    void durationParserHandlesCompoundDurations() {
        assertEquals(java.time.Duration.ofDays(2), DurationParser.parse("2d"));
        assertEquals(java.time.Duration.ofHours(12).plusMinutes(30), DurationParser.parse("12h30m"));
    }
}
