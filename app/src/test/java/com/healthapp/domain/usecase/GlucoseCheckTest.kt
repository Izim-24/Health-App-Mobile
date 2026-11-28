package com.healthapp.domain.usecase

import com.healthapp.domain.model.GlucoseContext
import org.junit.Assert.assertEquals
import org.junit.Test

class GlucoseCheckTest {
    @Test fun fastingThresholds() {
        assertEquals(GlucoseLevel.NORMAL, GlucoseCheck.level(99.0, GlucoseContext.FASTING))
        assertEquals(GlucoseLevel.ELEVATED, GlucoseCheck.level(100.0, GlucoseContext.FASTING))
        assertEquals(GlucoseLevel.ELEVATED, GlucoseCheck.level(125.0, GlucoseContext.BEFORE_MEAL))
        assertEquals(GlucoseLevel.HIGH, GlucoseCheck.level(126.0, GlucoseContext.FASTING))
    }

    @Test fun afterMealThresholds() {
        assertEquals(GlucoseLevel.NORMAL, GlucoseCheck.level(139.0, GlucoseContext.AFTER_MEAL))
        assertEquals(GlucoseLevel.ELEVATED, GlucoseCheck.level(140.0, GlucoseContext.AFTER_MEAL))
        assertEquals(GlucoseLevel.HIGH, GlucoseCheck.level(200.0, GlucoseContext.BEDTIME))
    }

    @Test fun lowInAnyContext() {
        GlucoseContext.entries.forEach { assertEquals(it.name, GlucoseLevel.LOW, GlucoseCheck.level(69.0, it)) }
        assertEquals(GlucoseLevel.NORMAL, GlucoseCheck.level(70.0, GlucoseContext.FASTING))
    }

    @Test fun unknownContextUsesRandomThresholds() {
        // 130 would be HIGH fasting, but without a context it is judged like a random reading.
        assertEquals(GlucoseLevel.NORMAL, GlucoseCheck.level(130.0, null))
        assertEquals(GlucoseLevel.HIGH, GlucoseCheck.level(210.0, null))
    }

    @Test fun mmolConverted() {
        assertEquals(126.0, GlucoseCheck.toMgDl(7.0, "mmol/L"), 0.001)
        assertEquals(110.0, GlucoseCheck.toMgDl(110.0, "mg/dL"), 0.001)
        assertEquals(GlucoseLevel.HIGH, GlucoseCheck.level(GlucoseCheck.toMgDl(7.0, "mmol/L"), GlucoseContext.FASTING))
    }

    @Test fun mmolAtThePublishedCutoffs() {
        // Meters show 0.1 mmol/L; 11.1 × 18 = 199.8 must still be "high", like the published ≥ 11.1 mmol/L.
        fun lvl(mmol: Double, c: GlucoseContext) = GlucoseCheck.level(GlucoseCheck.toMgDl(mmol, "mmol/L"), c)
        assertEquals(GlucoseLevel.HIGH, lvl(11.1, GlucoseContext.AFTER_MEAL))
        assertEquals(GlucoseLevel.ELEVATED, lvl(7.8, GlucoseContext.AFTER_MEAL))
        assertEquals(GlucoseLevel.ELEVATED, lvl(5.6, GlucoseContext.FASTING))
        assertEquals(GlucoseLevel.HIGH, lvl(7.0, GlucoseContext.FASTING))
        assertEquals(GlucoseLevel.NORMAL, lvl(3.9, GlucoseContext.FASTING))
    }
}
