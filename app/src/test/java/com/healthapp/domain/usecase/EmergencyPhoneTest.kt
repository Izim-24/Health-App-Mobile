package com.healthapp.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyPhoneTest {
    @Test fun acceptsCommonFormats() {
        listOf("0912345678", "+84 912 345 678", "0912-345-678", "0912.345.678", "115").forEach { assertTrue(it, EmergencyPhone.isValid(it)) }
    }

    @Test fun rejectsLettersTooShortOrTooLong() {
        listOf("", "  ", "12", "09123abc78", "1234567890123456", "++84").forEach { assertFalse(it, EmergencyPhone.isValid(it)) }
    }

    @Test fun dialNumber_keepsPlusAndDigitsOnly() {
        assertEquals("+84912345678", EmergencyPhone.dialNumber("+84 912-345.678"))
        assertNull(EmergencyPhone.dialNumber("abc"))
    }
}
