package com.healthapp.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.healthapp.R
import com.healthapp.domain.model.EmergencyInfo
import com.healthapp.domain.repository.AccountSession
import com.healthapp.domain.repository.EmergencyRepository
import com.healthapp.domain.repository.MedicationRepository
import com.healthapp.domain.usecase.EmergencyPhone
import com.healthapp.presentation.ui.text.UiText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EmergencyUiState(
    val info: EmergencyInfo = EmergencyInfo(),
    /** Active medications as "name dosage", shown on the card. */
    val medications: List<String> = emptyList(),
    val editing: Boolean = false,
    val error: UiText? = null
) {
    /** (name, number to dial) when the contact's phone is valid. */
    val callContact: Pair<String, String>?
        get() = EmergencyPhone.dialNumber(info.contactPhone)?.let { info.contactName.ifBlank { info.contactPhone } to it }
}

/** The emergency card: what a first responder needs, plus one-tap dialling of 115 or the contact. */
@HiltViewModel
class EmergencyViewModel @Inject constructor(
    private val repo: EmergencyRepository,
    private val medications: MedicationRepository,
    private val session: AccountSession
) : ViewModel() {
    private val mutable = MutableStateFlow(EmergencyUiState())
    val state = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            val info = repo.getEmergency(session.getCurrentAccountId())
            val meds = runCatching { medications.observeMedications().first() }.getOrDefault(emptyList())
                .filter { it.isActive }.map { "${it.name} ${it.dosage}".trim() }
            // An empty card opens straight in edit mode.
            mutable.update { it.copy(info = info, medications = meds, editing = info == EmergencyInfo()) }
        }
    }

    fun startEditing() = mutable.update { it.copy(editing = true, error = null) }
    fun cancelEditing() = mutable.update { it.copy(editing = false, error = null) }

    fun save(draft: EmergencyInfo) {
        val clean = EmergencyInfo(
            draft.bloodType.trim(), draft.allergies.trim(), draft.conditions.trim(), draft.contactName.trim(), draft.contactPhone.trim()
        )
        if (clean.contactPhone.isNotEmpty() && !EmergencyPhone.isValid(clean.contactPhone)) {
            mutable.update { it.copy(error = UiText.Res(R.string.err_emergency_phone), editing = true) }
            return
        }
        viewModelScope.launch {
            repo.saveEmergency(session.getCurrentAccountId(), clean)
            mutable.update { it.copy(info = clean, editing = false, error = null) }
        }
    }
}
