package com.healthapp.domain.usecase

import com.healthapp.domain.model.GlucoseContext

enum class GlucoseLevel { LOW, NORMAL, ELEVATED, HIGH }

/**
 * Reads a glucose value against the thresholds for when it was taken (ADA, mg/dL). Reference only, not a diagnosis.
 * Below 70 is low in any context. Fasting / before a meal: under 100 normal, 100–125 elevated, 126+ high.
 * After a meal, at bedtime or unknown: under 140 normal, 140–199 elevated, 200+ high.
 */
object GlucoseCheck {
    private const val MMOL_TO_MG_DL = 18.0

    /**
     * mmol/L values are converted and rounded to whole mg/dL, so readings at the published mmol/L cut-offs land on the
     * same level (11.1 mmol/L = 199.8 → 200 = high); anything else is taken as mg/dL.
     */
    fun toMgDl(value: Double, unit: String): Double =
        if (unit.contains("mmol", ignoreCase = true)) kotlin.math.round(value * MMOL_TO_MG_DL) else value

    fun level(mgDl: Double, context: GlucoseContext?): GlucoseLevel {
        if (mgDl < 70) return GlucoseLevel.LOW
        val (elevated, high) = when (context) {
            GlucoseContext.FASTING, GlucoseContext.BEFORE_MEAL -> 100.0 to 126.0
            else -> 140.0 to 200.0
        }
        return when {
            mgDl >= high -> GlucoseLevel.HIGH
            mgDl >= elevated -> GlucoseLevel.ELEVATED
            else -> GlucoseLevel.NORMAL
        }
    }
}
