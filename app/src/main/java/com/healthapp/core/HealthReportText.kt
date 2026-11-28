package com.healthapp.core

import android.content.res.Resources
import com.healthapp.R
import com.healthapp.domain.usecase.HealthSummary
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The health part of a report as titled rows, in the app's language. Used by the Reports screen and the PDF so
 * both show the same numbers. Each section says when the period has no data for it.
 */
object HealthReportText {
    enum class Kind { READINGS, BODY, MOOD, MEDS }
    data class Section(val kind: Kind, val title: String, val subtitle: String, val rows: List<Pair<String, String>>)

    /** Stored mood ids are the original Vietnamese labels (see MentalHealthScreen). */
    private val MOOD_LABELS = mapOf(
        "Vui" to R.string.mood_happy, "Bình yên" to R.string.mood_calm, "Mệt" to R.string.mood_tired,
        "Buồn" to R.string.mood_sad, "Căng thẳng" to R.string.mood_stressed
    )

    fun moodLabel(id: String, res: Resources): String = MOOD_LABELS[id]?.let(res::getString) ?: id

    fun sections(h: HealthSummary, res: Resources): List<Section> {
        val locale = res.configuration.locales[0]
        fun one(d: Double) = String.format(locale, "%.1f", d)

        val readings = buildList {
            h.bp?.let {
                add(res.getString(R.string.report_bp_avg) to res.getString(R.string.report_bp_value, it.avgSys, it.avgDia))
                add(res.getString(R.string.report_bp_max) to res.getString(R.string.report_bp_value, it.maxSys, it.maxDia))
                add(res.getString(R.string.report_bp_high) to res.getString(R.string.report_count_of, it.highCount, it.count))
            }
            h.heartRate?.let { add(res.getString(R.string.report_hr_avg) to res.getString(R.string.report_hr_value, it.avg, it.min, it.max)) }
            h.glucose?.let {
                add(res.getString(R.string.report_glucose_avg) to res.getString(R.string.report_glucose_value, it.avgMgDl))
                add(res.getString(R.string.report_glucose_flags) to res.getString(R.string.report_count_of, it.highCount, it.lowCount))
            }
        }
        val readingCount = (h.bp?.count ?: 0) + (h.heartRate?.count ?: 0) + (h.glucose?.count ?: 0)

        val body = buildList {
            h.weight?.let { w ->
                val value = if (w.count < 2) res.getString(R.string.report_weight_single, one(w.lastKg))
                else res.getString(R.string.report_weight_change, one(w.firstKg), one(w.lastKg),
                    (if (w.changeKg > 0.05) "+" else if (w.changeKg < -0.05) "−" else "±") + one(abs(w.changeKg)))
                add(res.getString(R.string.metric_weight) to value)
            }
            h.sleep?.let { s ->
                add(res.getString(R.string.report_sleep_avg) to res.getString(R.string.report_sleep_value,
                    res.getString(R.string.sleep_duration, s.avgMinutes / 60, s.avgMinutes % 60),
                    res.getQuantityString(R.plurals.report_nights, s.nights, s.nights)))
            }
        }

        val mood = h.mood?.let { m ->
            listOf(
                res.getString(R.string.report_mood_top) to moodLabel(m.topMood, res),
                res.getString(R.string.report_stress_avg) to res.getString(R.string.report_stress_value, one(m.avgStress))
            )
        }.orEmpty()

        val meds = h.meds?.let { a ->
            listOf(res.getString(R.string.report_meds_taken) to
                res.getString(R.string.report_meds_value, a.taken, a.scheduled, ((a.rate ?: 0f) * 100).roundToInt()))
        }.orEmpty()

        return listOf(
            Section(Kind.READINGS, res.getString(R.string.report_health_title),
                if (readings.isEmpty()) res.getString(R.string.report_health_none) else res.getQuantityString(R.plurals.report_readings, readingCount, readingCount),
                readings),
            Section(Kind.BODY, res.getString(R.string.report_body_title),
                if (body.isEmpty()) res.getString(R.string.report_body_none) else res.getString(R.string.report_body_sub), body),
            Section(Kind.MOOD, res.getString(R.string.report_mood_title),
                h.mood?.let { res.getQuantityString(R.plurals.report_checkins, it.days, it.days) } ?: res.getString(R.string.report_mood_none), mood),
            Section(Kind.MEDS, res.getString(R.string.report_meds_title),
                if (meds.isEmpty()) res.getString(R.string.report_meds_none) else res.getString(R.string.report_meds_sub), meds)
        )
    }
}
