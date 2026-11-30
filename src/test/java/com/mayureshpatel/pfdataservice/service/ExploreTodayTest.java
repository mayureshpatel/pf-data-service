package com.mayureshpatel.pfdataservice.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("ExploreToday Unit Tests")
class ExploreTodayTest {

    private static ExploreToday at(String instant) {
        return new ExploreToday(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    @Test
    @DisplayName("should use the server's UTC date when the client sends none")
    void resolve_shouldUseTheClockWhenAbsent() {
        ExploreToday today = at("2026-10-25T10:00:00Z");

        LocalDate result = today.resolve(null);

        assertEquals(LocalDate.of(2026, 10, 25), result);
    }

    @Test
    @DisplayName("should accept the client's date one day either side of the server's")
    void resolve_shouldAcceptPlusOrMinusOneDay() {
        ExploreToday today = at("2026-10-25T10:00:00Z");

        assertEquals(LocalDate.of(2026, 10, 24), today.resolve(LocalDate.of(2026, 10, 24)));
        assertEquals(LocalDate.of(2026, 10, 25), today.resolve(LocalDate.of(2026, 10, 25)));
        assertEquals(LocalDate.of(2026, 10, 26), today.resolve(LocalDate.of(2026, 10, 26)));
    }

    @Test
    @DisplayName("should reject a client date more than a day from the server's")
    void resolve_shouldRejectOutsideOneDay() {
        ExploreToday today = at("2026-10-25T10:00:00Z");

        IllegalArgumentException early = assertThrows(IllegalArgumentException.class, () -> today.resolve(LocalDate.of(2026, 10, 23)));
        IllegalArgumentException late = assertThrows(IllegalArgumentException.class, () -> today.resolve(LocalDate.of(2026, 10, 27)));

        assertEquals("The today date 2026-10-23 is not within a day of the server's date 2026-10-25", early.getMessage());
        assertEquals("The today date 2026-10-27 is not within a day of the server's date 2026-10-25", late.getMessage());
    }

    @Test
    @DisplayName("should let a client ahead of the server near midnight see the new month")
    void resolve_shouldHonourAClientAheadNearMidnight() {
        ExploreToday today = at("2026-10-31T23:30:00Z");

        LocalDate server = today.resolve(null);
        LocalDate client = today.resolve(LocalDate.of(2026, 11, 1));

        assertEquals(LocalDate.of(2026, 10, 31), server);
        assertEquals(LocalDate.of(2026, 11, 1), client);
    }

    @Test
    @DisplayName("should let a client behind the server at a month start see the old month")
    void resolve_shouldHonourAClientBehindAtAMonthStart() {
        ExploreToday today = at("2026-11-01T00:30:00Z");

        LocalDate client = today.resolve(LocalDate.of(2026, 10, 31));

        assertEquals(LocalDate.of(2026, 10, 31), client);
    }
}
