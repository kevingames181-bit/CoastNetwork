package com.coastmc.api;

import com.coastmc.api.voting.VotingResult;
import com.coastmc.api.voting.VotingService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VotingTest {
    @Test void weightedWinnerAndVoteChange() {
        VotingService vs = new VotingService(() -> new Random(42));
        vs.createSession("map", List.of("Alpha", "Beta", "Gamma"), 30);
        UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID(), p3 = UUID.randomUUID();
        vs.vote("map", p1, "Alpha", 1);
        vs.vote("map", p2, "Beta", 1);
        vs.vote("map", p3, "Beta", 2); // weighted (e.g. rank permission)
        VotingResult r = vs.close("map");
        assertEquals("Beta", r.winner());
        assertEquals(3, r.winningVotes());
        assertEquals(3, r.totalVotes());
    }

    @Test void voteChangeMovesBallot() {
        VotingService vs = new VotingService(() -> new Random(1));
        vs.createSession("env", List.of("Day", "Night"), 30);
        UUID p1 = UUID.randomUUID();
        vs.vote("env", p1, "Day", 1);
        vs.vote("env", p1, "Night", 1);
        assertEquals(Map.of("Day", 0, "Night", 1), vs.session("env").countsSnapshot());
        assertEquals("Night", vs.close("env").winner());
    }

    @Test void tieBreaksRandomlyAmongTied() {
        VotingService vs = new VotingService(() -> new Random(7));
        vs.createSession("map", List.of("Alpha", "Beta"), 30);
        vs.vote("map", UUID.randomUUID(), "Alpha", 1);
        vs.vote("map", UUID.randomUUID(), "Beta", 1);
        VotingResult r = vs.close("map");
        assertTrue(List.of("Alpha", "Beta").contains(r.winner()));
        assertEquals(1, r.winningVotes());
    }

    @Test void invalidInputsRejected() {
        VotingService vs = new VotingService();
        assertThrows(IllegalArgumentException.class, () -> vs.createSession("x", List.of("Only"), 10));
        vs.createSession("x", List.of("A", "B"), 10);
        assertThrows(IllegalArgumentException.class, () -> vs.vote("x", UUID.randomUUID(), "Nope", 1));
    }
}
