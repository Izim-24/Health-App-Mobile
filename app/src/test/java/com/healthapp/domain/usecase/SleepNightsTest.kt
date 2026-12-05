package com.healthapp.domain.usecase

import com.healthapp.domain.model.SleepRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class SleepNightsTest {
    private fun night(id: String, date: String, minutes: Int) = SleepRecord(
        id, LocalDateTime.parse("${LocalDate.parse(date).minusDays(1)}T23:00"), LocalDateTime.parse("${date}T07:00"), minutes, null, null, date
    )

    @Test fun sameNightLoggedTwice_countsOnce_longestWins() {
        // Typed by hand (7 h) and imported from a watch (7 h 30) for the same night: 7 h 30, not 14 h 30.
        val byDate = SleepNights.byDate(listOf(night("manual", "2026-11-27", 420), night("hc_1", "2026-11-27", 450)))
        assertEquals(mapOf(LocalDate.of(2026, 11, 27) to 450), byDate)
    }

    @Test fun differentNights_keptApart_badDatesIgnored() {
        val byDate = SleepNights.byDate(listOf(night("a", "2026-11-26", 400), night("b", "2026-11-27", 480),
            night("c", "2026-11-27", 300).copy(date = "not-a-date")))
        assertEquals(mapOf(LocalDate.of(2026, 11, 26) to 400, LocalDate.of(2026, 11, 27) to 480), byDate)
    }
}
