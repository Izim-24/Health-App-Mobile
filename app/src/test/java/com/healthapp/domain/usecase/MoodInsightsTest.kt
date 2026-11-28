package com.healthapp.domain.usecase

import com.healthapp.domain.model.MoodEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MoodInsightsTest {
    private val today = LocalDate.of(2026, 11, 28)
    private fun d(daysAgo: Int): LocalDate = today.minusDays(daysAgo.toLong())
    private fun mood(daysAgo: Int, mood: String, stress: Int) = MoodEntry(d(daysAgo), mood, stress, "")

    @Test fun shortSleepPattern_detected() {
        val moods = (1..3).map { mood(it, "Mệt", 7) } + (4..6).map { mood(it, "Vui", 2) }
        val sleep = (1..3).associate { d(it) to 300 } + (4..6).associate { d(it) to 450 }
        val insight = MoodInsights.insights(moods, sleep, emptyMap(), today).single()
        assertEquals(MoodInsight(MoodInsightKind.SHORT_SLEEP, daysA = 3, daysB = 3, negativePctA = 100, negativePctB = 0, stressA = 7.0, stressB = 2.0), insight)
    }

    @Test fun tooFewDaysInAGroup_noInsight() {
        val moods = (1..2).map { mood(it, "Mệt", 7) } + (4..6).map { mood(it, "Vui", 2) }
        val sleep = (1..2).associate { d(it) to 300 } + (4..6).associate { d(it) to 450 }
        assertTrue(MoodInsights.insights(moods, sleep, emptyMap(), today).isEmpty())
    }

    @Test fun smallDifference_noInsight() {
        // Short nights: 1 of 3 negative (33 %), stress 4; long nights: 1 of 4 negative (25 %), stress 3.5.
        val moods = listOf(mood(1, "Mệt", 4), mood(2, "Vui", 4), mood(3, "Bình yên", 4),
            mood(4, "Buồn", 4), mood(5, "Vui", 3), mood(6, "Vui", 3), mood(7, "Vui", 4))
        val sleep = (1..3).associate { d(it) to 300 } + (4..7).associate { d(it) to 450 }
        assertTrue(MoodInsights.insights(moods, sleep, emptyMap(), today).isEmpty())
    }

    @Test fun betterAfterShortSleep_isNotReported() {
        val moods = (1..3).map { mood(it, "Vui", 1) } + (4..6).map { mood(it, "Căng thẳng", 8) }
        val sleep = (1..3).associate { d(it) to 300 } + (4..6).associate { d(it) to 450 }
        assertTrue(MoodInsights.insights(moods, sleep, emptyMap(), today).isEmpty())
    }

    @Test fun entriesOlderThan30Days_ignored() {
        val moods = (40..42).map { mood(it, "Mệt", 7) } + (43..45).map { mood(it, "Vui", 2) }
        val sleep = (40..42).associate { d(it) to 300 } + (43..45).associate { d(it) to 450 }
        assertTrue(MoodInsights.insights(moods, sleep, emptyMap(), today).isEmpty())
    }

    @Test fun lowActivityPattern_byStress() {
        // Same negative share (0 %), but stress 6 on quiet days vs 3 on active days (difference ≥ 1.5).
        val moods = (1..3).map { mood(it, "Bình yên", 6) } + (4..6).map { mood(it, "Vui", 3) }
        val steps = (1..3).associate { d(it) to 2500 } + (4..6).associate { d(it) to 9000 }
        val insight = MoodInsights.insights(moods, emptyMap(), steps, today).single()
        assertEquals(MoodInsightKind.LOW_ACTIVITY, insight.kind)
        assertEquals(6.0, insight.stressA, 0.001)
        assertEquals(3.0, insight.stressB, 0.001)
    }

    @Test fun daysWithoutSleepOrSteps_areNotInAnyGroup() {
        val moods = (1..6).map { mood(it, "Mệt", 7) }
        assertTrue(MoodInsights.insights(moods, emptyMap(), emptyMap(), today).isEmpty())
    }
}
