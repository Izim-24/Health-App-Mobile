package com.healthapp.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Exports written before DB v7 have no glucose context or emergency fields; they must still restore. */
class LegacyExportParsingTest {
    @Test fun v6ExportWithoutNewFields_parsesWithNulls() {
        val json = """{"format":"healthapp-export-v1",
            "profile":{"id":"p","accountId":"a","fullName":"A","dateOfBirth":"1990-01-01","gender":"MALE","height":170,"weight":65.0,
              "activityLevel":"SEDENTARY","targetCalories":2000,"targetProtein":100.0,"targetCarbs":250.0,"targetFat":60.0,
              "createdAt":"2026-11-01T08:00","updatedAt":"2026-11-01T08:00"},
            "vitals":[{"id":"v","accountId":"a","type":"GLUCOSE","value":98.0,"unit":"mg/dL","source":"MANUAL","recordedAt":"2026-11-02T07:00"}]}"""
        val file = DataManagementRepositoryImpl.READER.fromJson(json, BackupFile::class.java)
        assertEquals("A", file.profile!!.fullName)
        assertNull(file.profile!!.bloodType)
        assertNull(file.profile!!.emergencyPhone)
        assertEquals(98.0, file.vitals!!.single().value, 0.0)
        assertNull(file.vitals!!.single().context)
    }

    private fun profile(blood: String?, phone: String?) = com.healthapp.data.local.entity.UserProfileEntity(
        "p", "a", "A", "1990-01-01", "MALE", 170, 65.0, "SEDENTARY", 2000, 100.0, 250.0, 60.0,
        java.time.LocalDateTime.of(2026, 11, 1, 8, 0), java.time.LocalDateTime.of(2026, 11, 1, 8, 0),
        bloodType = blood, emergencyName = phone?.let { "Lan" }, emergencyPhone = phone
    )

    @Test fun restoringAnOldExport_keepsTheEmergencyCardOnThePhone() {
        val restored = DataManagementRepositoryImpl.keepEmergencyCard(profile(null, null), profile("O+", "0912345678"))
        assertEquals("O+", restored.bloodType)
        assertEquals("Lan", restored.emergencyName)
        assertEquals("0912345678", restored.emergencyPhone)
    }

    @Test fun exportWithACard_winsOverThePhone() {
        val restored = DataManagementRepositoryImpl.keepEmergencyCard(profile("A+", "0987654321"), profile("O+", "0912345678"))
        assertEquals("A+", restored.bloodType)
        assertEquals("0987654321", restored.emergencyPhone)
    }
}
