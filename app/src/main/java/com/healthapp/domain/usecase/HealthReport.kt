package com.healthapp.domain.usecase

import com.healthapp.domain.model.MoodEntry
import com.healthapp.domain.model.SleepRecord
import com.healthapp.domain.model.VitalMeasurement
import com.healthapp.domain.model.VitalType
import com.healthapp.domain.model.WeightRecord
import java.time.LocalDate
import kotlin.math.roundToInt

data class BpStats(val count: Int, val avgSys: Int, val avgDia: Int, val maxSys: Int, val maxDia: Int, val highCount: Int)
data class RangeStats(val count: Int, val avg: Int, val min: Int, val max: Int)
data class GlucoseStats(val count: Int, val avgMgDl: Int, val highCount: Int, val lowCount: Int)
data class WeightChange(val firstKg: Double, val lastKg: Double, val count: Int) {
    val changeKg: Double get() = lastKg - firstKg
}
data class SleepStats(val nights: Int, val avgMinutes: Int)
/** [topMood] is the stored mood id (the original Vietnamese label). */
data class MoodStats(val days: Int, val topMood: String, val avgStress: Double)

/** Health part of a period report; each part is null when the period has no data for it. */
data class HealthSummary(
    val bp: BpStats? = null,
    val heartRate: RangeStats? = null,
    val glucose: GlucoseStats? = null,
    val weight: WeightChange? = null,
    val sleep: SleepStats? = null,
    val mood: MoodStats? = null,
    val meds: Adherence? = null
)

/** Summarises the readings that fall in [start]..[end] (whole days, both inclusive) for reports and the AI chat. */
object HealthReport {
    /** Days that have steps; a day with only an imported workout (0 steps) is not a step day. */
    fun stepDays(dailyTotals: Collection<Int>): Int = dailyTotals.count { it > 0 }

    /** Average steps over [stepDays], 0 when there are none. */
    fun averageSteps(dailyTotals: Collection<Int>): Int =
        dailyTotals.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt() ?: 0

    fun summarize(
        vitals: List<VitalMeasurement>, weights: List<WeightRecord>, sleeps: List<SleepRecord>,
        moods: List<MoodEntry>, adherence: Adherence?, start: LocalDate, end: LocalDate
    ): HealthSummary {
        fun inPeriod(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
        val inRange = vitals.filter { inPeriod(it.recordedAt.toLocalDate()) }

        val bp = inRange.filter { it.type == VitalType.BLOOD_PRESSURE && it.secondaryValue != null }.takeIf { it.isNotEmpty() }?.let { r ->
            val sys = r.map { it.value.roundToInt() }
            val dia = r.map { it.secondaryValue!!.roundToInt() }
            val high = sys.indices.count { HealthScore.bpCategory(sys[it], dia[it]).let { c -> c == BpCategory.STAGE_2 || c == BpCategory.CRISIS } }
            BpStats(r.size, sys.average().roundToInt(), dia.average().roundToInt(), sys.max(), dia.max(), high)
        }
        val heart = inRange.filter { it.type == VitalType.HEART_RATE }.map { it.value.roundToInt() }.takeIf { it.isNotEmpty() }
            ?.let { RangeStats(it.size, it.average().roundToInt(), it.min(), it.max()) }
        val glucose = inRange.filter { it.type == VitalType.GLUCOSE }.takeIf { it.isNotEmpty() }?.let { r ->
            val levels = r.map { GlucoseCheck.toMgDl(it.value, it.unit) to it.context }
            GlucoseStats(
                r.size, levels.map { it.first }.average().roundToInt(),
                levels.count { (v, c) -> GlucoseCheck.level(v, c) == GlucoseLevel.HIGH },
                levels.count { (v, c) -> GlucoseCheck.level(v, c) == GlucoseLevel.LOW }
            )
        }
        val weight = weights.filter { inPeriod(it.recordedAt.toLocalDate()) }.sortedBy { it.recordedAt }.takeIf { it.isNotEmpty() }
            ?.let { WeightChange(it.first().weight, it.last().weight, it.size) }
        // One night per date (the longest record): a night logged by hand and imported from a watch counts once.
        val sleep = sleeps.filter { s -> runCatching { LocalDate.parse(s.date) }.getOrNull()?.let(::inPeriod) == true }
            .groupBy { it.date }.values.map { night -> night.maxOf { it.durationMinutes } }.takeIf { it.isNotEmpty() }
            ?.let { SleepStats(it.size, it.average().roundToInt()) }
        val mood = moods.filter { inPeriod(it.date) }.takeIf { it.isNotEmpty() }?.let { m ->
            val counts = m.groupingBy { it.mood }.eachCount()
            val best = counts.values.max()
            // Ties go to the mood logged most recently.
            val top = m.sortedByDescending { it.date }.first { counts[it.mood] == best }.mood
            MoodStats(m.size, top, m.map { it.stress }.average())
        }
        return HealthSummary(bp, heart, glucose, weight, sleep, mood, adherence?.takeIf { it.scheduled > 0 })
    }
}
