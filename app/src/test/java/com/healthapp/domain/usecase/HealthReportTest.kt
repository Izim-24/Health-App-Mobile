package com.healthapp.domain.usecase

import com.healthapp.domain.model.GlucoseContext
import com.healthapp.domain.model.MoodEntry
import com.healthapp.domain.model.SleepRecord
import com.healthapp.domain.model.VitalMeasurement
import com.healthapp.domain.model.VitalType
import com.healthapp.domain.model.WeightRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class HealthReportTest {
    private val start = LocalDate.of(2026, 11, 23)
    private val end = LocalDate.of(2026, 11, 29)
    private fun at(day: Int, h: Int = 8, m: Int = 0) = LocalDateTime.of(2026, 11, day, h, m)
    private fun bp(day: Int, s: Int, d: Int, h: Int = 8, m: Int = 0) =
        VitalMeasurement("bp$day$h$m", "a", VitalType.BLOOD_PRESSURE, s.toDouble(), d.toDouble(), "mmHg", recordedAt = at(day, h, m))
    private fun hr(day: Int, v: Int) = VitalMeasurement("hr$day$v", "a", VitalType.HEART_RATE, v.toDouble(), null, "bpm", recordedAt = at(day))
    private fun glucose(day: Int, v: Double, unit: String, ctx: GlucoseContext?) =
        VitalMeasurement("g$day$v", "a", VitalType.GLUCOSE, v, null, unit, recordedAt = at(day), context = ctx)
    private fun sleep(day: Int, minutes: Int) = SleepRecord("s$day", at(day - 1, 23), at(day, 7), minutes, null, null, LocalDate.of(2026, 11, day).toString())
    private fun summarize(
        vitals: List<VitalMeasurement> = emptyList(), weights: List<WeightRecord> = emptyList(), sleeps: List<SleepRecord> = emptyList(),
        moods: List<MoodEntry> = emptyList(), adherence: Adherence? = null
    ) = HealthReport.summarize(vitals, weights, sleeps, moods, adherence, start, end)

    @Test fun bpStats() {
        val s = summarize(vitals = listOf(bp(24, 130, 85), bp(25, 150, 95))).bp!!
        assertEquals(2, s.count)
        assertEquals(140, s.avgSys); assertEquals(90, s.avgDia)
        assertEquals(150, s.maxSys); assertEquals(95, s.maxDia)
        assertEquals(1, s.highCount)   // 150/95 is stage 2; 130/85 (stage 1) is not counted
    }

    @Test fun periodBoundsInclusive() {
        val s = summarize(vitals = listOf(bp(29, 120, 80, 23, 59), bp(30, 200, 130, 0, 1), bp(22, 200, 130, 23, 59))).bp!!
        assertEquals(1, s.count)
        assertEquals(120, s.avgSys)
    }

    @Test fun emptyPeriod() {
        val s = summarize()
        listOf(s.bp, s.heartRate, s.glucose, s.weight, s.sleep, s.mood, s.meds).forEach { assertNull(it) }
    }

    @Test fun heartRateRange() {
        val s = summarize(vitals = listOf(hr(24, 60), hr(25, 80), hr(26, 100))).heartRate!!
        assertEquals(RangeStats(3, 80, 60, 100), s)
    }

    @Test fun glucoseInMgDl_withHighAndLow() {
        val s = summarize(vitals = listOf(glucose(24, 7.0, "mmol/L", GlucoseContext.FASTING), glucose(25, 90.0, "mg/dL", GlucoseContext.FASTING),
            glucose(26, 65.0, "mg/dL", null))).glucose!!
        assertEquals(3, s.count)
        assertEquals(94, s.avgMgDl)        // (126 + 90 + 65) / 3 = 93.7
        assertEquals(1, s.highCount)
        assertEquals(1, s.lowCount)
    }

    @Test fun weightChange() {
        val w = summarize(weights = listOf(
            WeightRecord("w2", 67.9, at(28), "2026-11-28"), WeightRecord("w1", 68.4, at(23), "2026-11-23")
        )).weight!!
        assertEquals(68.4, w.firstKg, 0.001)
        assertEquals(67.9, w.lastKg, 0.001)
        assertEquals(-0.5, w.changeKg, 0.001)
        assertEquals(2, w.count)
    }

    @Test fun sleepAverage() {
        assertEquals(SleepStats(2, 450), summarize(sleeps = listOf(sleep(24, 420), sleep(25, 480), sleep(30, 100))).sleep)
    }

    @Test fun moodTopAndStress() {
        val m = summarize(moods = listOf(
            MoodEntry(LocalDate.of(2026, 11, 24), "Mệt", 6, ""), MoodEntry(LocalDate.of(2026, 11, 25), "Vui", 2, ""),
            MoodEntry(LocalDate.of(2026, 11, 26), "Mệt", 7, "")
        )).mood!!
        assertEquals(3, m.days)
        assertEquals("Mệt", m.topMood)
        assertEquals(5.0, m.avgStress, 0.001)
    }

    @Test fun moodTie_newestWins() {
        val m = summarize(moods = listOf(MoodEntry(LocalDate.of(2026, 11, 24), "Mệt", 6, ""), MoodEntry(LocalDate.of(2026, 11, 26), "Vui", 2, ""))).mood!!
        assertEquals("Vui", m.topMood)
    }

    @Test fun medsPassThrough_onlyWhenScheduled() {
        assertEquals(Adherence(5, 6), summarize(adherence = Adherence(5, 6)).meds)
        assertNull(summarize(adherence = Adherence(0, 0)).meds)
    }

    @Test fun averageSteps_ignoresWorkoutOnlyDays() {
        // A day with only a gym session imported has 0 steps; it must not pull the average down.
        assertEquals(7000, HealthReport.averageSteps(listOf(0, 8000, 6000)))
        assertEquals(2, HealthReport.stepDays(listOf(0, 8000, 6000)))
        assertEquals(0, HealthReport.averageSteps(listOf(0, 0)))
        assertEquals(0, HealthReport.averageSteps(emptyList()))
    }

    @Test fun sleep_oneNightPerDate_longestRecordWins() {
        // The same night logged by hand and imported from a watch must count once.
        val twice = listOf(sleep(24, 420), sleep(24, 400).copy(id = "dup"), sleep(25, 480))
        assertEquals(SleepStats(2, 450), summarize(sleeps = twice).sleep)
    }
}
