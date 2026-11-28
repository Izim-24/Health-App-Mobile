package com.healthapp.data.repository

import com.healthapp.domain.model.PeriodReport
import java.util.Locale

/**
 * The 7-day summary sent with a chat question when the user switched "use my data" on. Model-facing English
 * "key: value" lines with averages only: never the name, notes or single readings. Empty when there is no data.
 */
object ChatContextBuilder {
    /** Same limit as the backend (server/index.mjs MAX_CONTEXT). */
    const val MAX_CHARS = 1500

    private val MOODS = mapOf("Vui" to "happy", "Bình yên" to "calm", "Mệt" to "tired", "Buồn" to "sad", "Căng thẳng" to "stressed")

    fun build(report: PeriodReport): String {
        val h = report.health
        fun f1(d: Double) = String.format(Locale.US, "%.1f", d)
        val lines = listOfNotNull(
            h.bp?.let { "Blood pressure: avg ${it.avgSys}/${it.avgDia} mmHg, highest ${it.maxSys}/${it.maxDia}, ${it.highCount} of ${it.count} readings at or above 140/90" },
            h.heartRate?.let { "Heart rate: avg ${it.avg} bpm (range ${it.min}-${it.max}), ${it.count} readings" },
            h.glucose?.let { "Glucose: avg ${it.avgMgDl} mg/dL, ${it.highCount} high and ${it.lowCount} low of ${it.count} readings" },
            h.weight?.let { if (it.count < 2) "Weight: ${f1(it.lastKg)} kg" else "Weight: ${f1(it.firstKg)} -> ${f1(it.lastKg)} kg" },
            h.sleep?.let { "Sleep: avg ${it.avgMinutes / 60} h ${it.avgMinutes % 60} min over ${it.nights} nights" },
            h.mood?.let { "Mood: most often ${MOODS[it.topMood] ?: it.topMood}; avg stress ${f1(it.avgStress)}/10 over ${it.days} days" },
            h.meds?.let { "Medication: ${it.taken} of ${it.scheduled} scheduled doses taken" },
            report.avgSteps.takeIf { it > 0 }?.let { "Steps: avg $it/day over ${report.activityDays} days" },
            report.avgWaterMl.takeIf { report.waterDays > 0 }?.let { "Water: avg $it ml/day over ${report.waterDays} days" },
            report.avgCalories.takeIf { report.nutritionDays > 0 }?.let { "Food: avg $it kcal/day over ${report.nutritionDays} logged days" }
        )
        if (lines.isEmpty()) return ""
        return ("Period: ${report.start} to ${report.end}\n" + lines.joinToString("\n")).take(MAX_CHARS)
    }
}
