package com.healthapp.data.repository

import com.healthapp.domain.model.PeriodReport
import com.healthapp.domain.usecase.Adherence
import com.healthapp.domain.usecase.BpStats
import com.healthapp.domain.usecase.HealthSummary
import com.healthapp.domain.usecase.MoodStats
import com.healthapp.domain.usecase.SleepStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChatContextBuilderTest {
    private val start = LocalDate.of(2026, 11, 22)
    private val end = LocalDate.of(2026, 11, 28)

    @Test fun summarisesPresentData() {
        val report = PeriodReport(start, end, activityDays = 5, avgSteps = 6500, waterDays = 4, avgWaterMl = 1800,
            health = HealthSummary(bp = BpStats(7, 121, 80, 128, 84, 0), sleep = SleepStats(6, 437),
                mood = MoodStats(3, "Căng thẳng", 4.7), meds = Adherence(18, 21)))
        val text = ChatContextBuilder.build(report)
        assertTrue(text, text.contains("2026-11-22 to 2026-11-28"))
        assertTrue(text, text.contains("Blood pressure: avg 121/80 mmHg, highest 128/84, 0 of 7 readings at or above 140/90"))
        assertTrue(text, text.contains("Sleep: avg 7 h 17 min over 6 nights"))
        assertTrue(text, text.contains("Mood: most often stressed; avg stress 4.7/10 over 3 days"))
        assertTrue(text, text.contains("Medication: 18 of 21 scheduled doses taken"))
        assertTrue(text, text.contains("Steps: avg 6500/day over 5 days"))
        assertTrue(text, text.contains("Water: avg 1800 ml/day over 4 days"))
    }

    @Test fun absentData_noLine_emptyReport_isEmpty() {
        val text = ChatContextBuilder.build(PeriodReport(start, end, health = HealthSummary(sleep = SleepStats(2, 400))))
        assertFalse(text.contains("Blood pressure"))
        assertFalse(text.contains("Steps"))
        assertEquals("", ChatContextBuilder.build(PeriodReport(start, end)))
    }

    @Test fun neverLongerThanTheServerAllows() {
        val report = PeriodReport(start, end, health = HealthSummary(mood = MoodStats(3, "x".repeat(5000), 2.0)))
        assertTrue(ChatContextBuilder.build(report).length <= ChatContextBuilder.MAX_CHARS)
    }
}
