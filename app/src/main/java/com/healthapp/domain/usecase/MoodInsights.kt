package com.healthapp.domain.usecase

import com.healthapp.domain.model.MoodEntry
import java.time.LocalDate
import kotlin.math.roundToInt

enum class MoodInsightKind { SHORT_SLEEP, LOW_ACTIVITY }

/**
 * Group A (short sleep / few steps) compared with group B (enough sleep / active days): the share of days with a
 * negative mood and the average stress (0–10) in each.
 */
data class MoodInsight(
    val kind: MoodInsightKind, val daysA: Int, val daysB: Int,
    val negativePctA: Int, val negativePctB: Int, val stressA: Double, val stressB: Double
)

/**
 * Patterns between mood check-ins and sleep or activity over the last [WINDOW_DAYS] days. A pattern is reported only
 * when both groups have at least [MIN_DAYS] check-ins and group A is clearly worse: [MIN_PCT_DIFF] more percentage
 * points of negative-mood days, or average stress higher by [MIN_STRESS_DIFF]. An observation, not a cause.
 */
object MoodInsights {
    const val WINDOW_DAYS = 30
    const val MIN_DAYS = 3
    const val MIN_PCT_DIFF = 20
    const val MIN_STRESS_DIFF = 1.5
    const val SHORT_SLEEP_MIN = 360    // < 6 h
    const val ENOUGH_SLEEP_MIN = 420   // ≥ 7 h
    const val FEW_STEPS = 4000
    const val ACTIVE_STEPS = 7000

    /** Stored mood ids (original Vietnamese labels) that count as a negative mood. */
    val NEGATIVE_MOODS = setOf("Mệt", "Buồn", "Căng thẳng")

    /** [sleepMinutesByDate]: the night that ended on that date. [stepsByDate]: total steps that day. */
    fun insights(
        moods: List<MoodEntry>, sleepMinutesByDate: Map<LocalDate, Int>, stepsByDate: Map<LocalDate, Int>, today: LocalDate
    ): List<MoodInsight> {
        val recent = moods.filter { !it.date.isAfter(today) && it.date.isAfter(today.minusDays(WINDOW_DAYS.toLong())) }
        fun compare(kind: MoodInsightKind, byDate: Map<LocalDate, Int>, isA: (Int) -> Boolean, isB: (Int) -> Boolean): MoodInsight? {
            val a = recent.filter { e -> byDate[e.date]?.let(isA) == true }
            val b = recent.filter { e -> byDate[e.date]?.let(isB) == true }
            if (a.size < MIN_DAYS || b.size < MIN_DAYS) return null
            fun pct(g: List<MoodEntry>) = (g.count { it.mood in NEGATIVE_MOODS } * 100.0 / g.size).roundToInt()
            fun stress(g: List<MoodEntry>) = g.map { it.stress }.average()
            val insight = MoodInsight(kind, a.size, b.size, pct(a), pct(b), stress(a), stress(b))
            val worse = insight.negativePctA - insight.negativePctB >= MIN_PCT_DIFF || insight.stressA - insight.stressB >= MIN_STRESS_DIFF
            return insight.takeIf { worse }
        }
        return listOfNotNull(
            compare(MoodInsightKind.SHORT_SLEEP, sleepMinutesByDate, { it < SHORT_SLEEP_MIN }, { it >= ENOUGH_SLEEP_MIN }),
            compare(MoodInsightKind.LOW_ACTIVITY, stepsByDate, { it < FEW_STEPS }, { it >= ACTIVE_STEPS })
        )
    }
}
