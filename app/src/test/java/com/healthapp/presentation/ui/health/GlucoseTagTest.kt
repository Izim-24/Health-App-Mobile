package com.healthapp.presentation.ui.health

import com.healthapp.domain.model.GlucoseContext
import com.healthapp.domain.model.VitalMeasurement
import com.healthapp.domain.model.VitalType
import com.healthapp.domain.usecase.GlucoseLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class GlucoseTagTest {
    private fun v(type: VitalType, value: Double, unit: String, ctx: GlucoseContext?) =
        VitalMeasurement("x", "a", type, value, null, unit, recordedAt = LocalDateTime.of(2026, 11, 28, 7, 0), context = ctx)

    @Test fun mmolFastingIsHigh() {
        assertEquals(GlucoseLevel.HIGH, glucoseLevel(v(VitalType.GLUCOSE, 7.0, "mmol/L", GlucoseContext.FASTING)))
    }

    @Test fun sameNumber_dependsOnContext() {
        assertEquals(GlucoseLevel.HIGH, glucoseLevel(v(VitalType.GLUCOSE, 150.0, "mg/dL", GlucoseContext.FASTING)))
        assertEquals(GlucoseLevel.ELEVATED, glucoseLevel(v(VitalType.GLUCOSE, 150.0, "mg/dL", GlucoseContext.AFTER_MEAL)))
    }

    @Test fun otherVitals_haveNoGlucoseLevel() {
        assertNull(glucoseLevel(v(VitalType.HEART_RATE, 150.0, "bpm", null)))
    }
}
