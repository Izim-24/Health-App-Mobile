package com.healthapp.presentation.viewmodel

import com.healthapp.domain.model.DoseLog
import com.healthapp.domain.model.DoseStatus
import com.healthapp.domain.model.EmergencyInfo
import com.healthapp.domain.model.Medication
import com.healthapp.domain.repository.AccountSession
import com.healthapp.domain.repository.EmergencyRepository
import com.healthapp.domain.repository.MedicationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private class FakeEmergency(var stored: EmergencyInfo = EmergencyInfo()) : EmergencyRepository {
    var saves = 0
    override suspend fun getEmergency(accountId: String) = stored
    override suspend fun saveEmergency(accountId: String, info: EmergencyInfo) { stored = info; saves++ }
}

private class FakeMedList(private val meds: List<Medication>) : MedicationRepository {
    override suspend fun observeMedications(): Flow<List<Medication>> = flowOf(meds)
    override suspend fun observeLogs(from: LocalDate, to: LocalDate): Flow<List<DoseLog>> = flowOf(emptyList())
    override suspend fun getMedication(id: String): Medication? = null
    override suspend fun save(medication: Medication) = Result.success(Unit)
    override suspend fun setActive(medication: Medication, active: Boolean) = Result.success(Unit)
    override suspend fun delete(medication: Medication) = Result.success(Unit)
    override suspend fun logDose(medicationId: String, date: LocalDate, time: LocalTime, status: DoseStatus?) = Result.success(Unit)
}

class EmergencyViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val session = object : AccountSession { override suspend fun getCurrentAccountId() = "acc" }
    private fun med(name: String, active: Boolean) =
        Medication("m$name", name, "500 mg", times = listOf(LocalTime.of(8, 0)), startDate = LocalDate.of(2026, 11, 1),
            isActive = active, createdAt = LocalDateTime.of(2026, 11, 1, 8, 0))

    @Test fun loads_cardAndActiveMedicationsOnly() {
        val vm = EmergencyViewModel(FakeEmergency(EmergencyInfo(bloodType = "O+")), FakeMedList(listOf(med("Metformin", true), med("Old", false))), session)
        assertEquals("O+", vm.state.value.info.bloodType)
        assertEquals(listOf("Metformin 500 mg"), vm.state.value.medications)
    }

    @Test fun invalidPhone_showsError_notSaved() {
        val repo = FakeEmergency()
        val vm = EmergencyViewModel(repo, FakeMedList(emptyList()), session)
        vm.save(EmergencyInfo(contactName = "Mẹ", contactPhone = "09ab"))
        assertNotNull(vm.state.value.error)
        assertEquals(0, repo.saves)
        assertTrue(vm.state.value.editing)
    }

    @Test fun validCard_savedTrimmed_leavesEditMode() {
        val repo = FakeEmergency()
        val vm = EmergencyViewModel(repo, FakeMedList(emptyList()), session)
        vm.startEditing()
        vm.save(EmergencyInfo(bloodType = " A+ ", contactName = " Mẹ ", contactPhone = " 0912 345 678 "))
        assertNull(vm.state.value.error)
        assertEquals(EmergencyInfo(bloodType = "A+", contactName = "Mẹ", contactPhone = "0912 345 678"), repo.stored)
        assertFalse(vm.state.value.editing)
    }

    @Test fun phoneWithoutName_isAllowed_emptyPhoneToo() {
        val repo = FakeEmergency()
        val vm = EmergencyViewModel(repo, FakeMedList(emptyList()), session)
        vm.save(EmergencyInfo(allergies = "Penicillin"))
        assertEquals(1, repo.saves)
        assertNull(vm.state.value.callContact)   // nothing to call
    }

    @Test fun callContact_onlyWithValidPhone() {
        val vm = EmergencyViewModel(FakeEmergency(EmergencyInfo(contactName = "Mẹ", contactPhone = "+84 912 345 678")), FakeMedList(emptyList()), session)
        assertEquals("Mẹ" to "+84912345678", vm.state.value.callContact)
    }
}
