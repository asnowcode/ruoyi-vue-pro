package cn.iocoder.yudao.module.personnel.util;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class PersonnelClockTest {

    @Test
    void usesWatAtUtcDateBoundaryAndCompletedBirthdays() {
        Instant instant = Instant.parse("2026-12-08T23:30:00Z");
        PersonnelClock clock = new PersonnelClock(Clock.fixed(instant, ZoneOffset.ofHours(8)));
        assertEquals(LocalDate.of(2026, 12, 9), clock.today());
        assertEquals(LocalDateTime.of(2026, 12, 9, 0, 30), clock.now());
        assertEquals(instant.toEpochMilli(), clock.epochMillis());
        assertEquals(35, clock.ageOn(LocalDate.of(1990, 12, 10), clock.today()));
        assertEquals(36, clock.ageOn(LocalDate.of(1990, 12, 9), clock.today()));
        assertEquals(22, clock.ageOn(LocalDate.of(2000, 2, 29), LocalDate.of(2023, 2, 28)));
        assertNull(clock.ageOn(null, clock.today()));
    }
}
