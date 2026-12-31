package com.coastmc.api;

import com.coastmc.api.permission.DurationParser;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class DurationParserTest {
    @Test void parsesUnits() {
        assertEquals(Duration.ofDays(30), DurationParser.parse("30d"));
        assertEquals(Duration.ofHours(12).plusMinutes(30), DurationParser.parse("12h30m"));
        assertEquals(Duration.ofSeconds(45), DurationParser.parse("45s"));
        assertEquals(Duration.ofDays(7), DurationParser.parse("1w"));
        assertEquals(Duration.ofMinutes(5), DurationParser.parse("5m"));
        assertEquals(Duration.ofDays(30), DurationParser.parse("1mo"));
    }
    @Test void permanentTokens() {
        assertNull(DurationParser.parseNullable("perm"));
        assertNull(DurationParser.parseNullable("forever"));
        assertNull(DurationParser.parseNullable(""));
    }
    @Test void rejectsGarbage() {
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parse("abc"));
        assertThrows(IllegalArgumentException.class, () -> DurationParser.parse("0d"));
    }
    @Test void formatsRemaining() {
        long now = 1_000_000_000L;
        assertEquals("Permanent", DurationParser.formatRemaining(null, now));
        assertEquals("2d 0h", DurationParser.formatRemaining(now + Duration.ofDays(2).toMillis(), now));
        assertEquals("Expired", DurationParser.formatRemaining(now - 1, now));
    }
}
