package com.coastmc.api;

import com.coastmc.api.matchmaking.MatchTicket;
import com.coastmc.api.matchmaking.MatchmakingService;
import com.coastmc.api.model.QueueEntry;
import com.coastmc.api.queue.QueueManager;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QueueAndMatchmakingTest {
    @Test void priorityThenTimeOrdering() {
        QueueManager q = new QueueManager();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        q.enqueue(new QueueEntry(a, "A", "TRIALX", 0, 1000));
        q.enqueue(new QueueEntry(b, "B", "TRIALX", 10, 2000));
        q.enqueue(new QueueEntry(c, "C", "TRIALX", 0, 500));
        assertEquals(1, q.position(b, "TRIALX"));
        assertEquals(2, q.position(c, "TRIALX"));
        assertEquals(3, q.position(a, "TRIALX"));
        assertEquals(b, q.pollNext("TRIALX", 1).orElseThrow().getUuid());
        assertEquals(c, q.pollNext("TRIALX", 1).orElseThrow().getUuid());
        assertTrue(q.pollNext("TRIALX", 0).isEmpty());
    }

    @Test void disconnectRemovesFromAllQueues() {
        QueueManager q = new QueueManager();
        UUID a = UUID.randomUUID();
        q.enqueue(new QueueEntry(a, "A", "LOBBY", 0));
        q.enqueue(new QueueEntry(a, "A", "FFA", 0));
        q.removePlayer(a);
        assertFalse(q.isInAnyQueue(a));
        assertEquals(-1, q.position(a, "LOBBY"));
    }

    @Test void matchFormsAtMinimum() {
        MatchmakingService mm = new MatchmakingService();
        mm.registerGame("trialx", 2, 4);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        mm.enqueue("trialx", a, 0);
        assertTrue(mm.pollReady("trialx").isEmpty());
        mm.enqueue("trialx", b, 0);
        mm.enqueue("trialx", c, 5);
        Optional<MatchTicket> ticket = mm.pollReady("trialx");
        assertTrue(ticket.isPresent());
        assertEquals(3, ticket.get().players().size());
        assertEquals(c, ticket.get().players().get(0)); // priority first
        assertTrue(mm.pollReady("trialx").isEmpty());
    }

    @Test void matchmakingLeave() {
        MatchmakingService mm = new MatchmakingService();
        mm.registerGame("ffa", 2, 8);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        mm.enqueue("ffa", a, 0); mm.enqueue("ffa", b, 0);
        assertTrue(mm.leave("ffa", b));
        assertTrue(mm.pollReady("ffa").isEmpty());
        assertEquals(List.of(a), mm.snapshot("ffa"));
    }
}
