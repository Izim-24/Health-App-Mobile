package com.healthapp.presentation.ui.emergency

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.healthapp.R
import com.healthapp.domain.model.EmergencyInfo
import com.healthapp.presentation.ui.components.AppCard
import com.healthapp.presentation.ui.components.BackTopBar
import com.healthapp.presentation.ui.components.IconBadge
import com.healthapp.presentation.ui.components.PrimaryButton
import com.healthapp.presentation.ui.components.SoftButton
import com.healthapp.presentation.ui.text.resolve
import com.healthapp.presentation.ui.theme.HealthPalette
import com.healthapp.presentation.viewmodel.EmergencyViewModel

/** Opens the dialer with [number] filled in; the user still presses call (no CALL_PHONE permission, never auto-dial). */
fun dialIntent(number: String) = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))

@Composable
fun EmergencyScreen(navController: NavController, viewModel: EmergencyViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    fun dial(number: String) = runCatching { context.startActivity(dialIntent(number)) }

    Scaffold(
        containerColor = HealthPalette.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { BackTopBar(stringResource(R.string.emergency_title)) { navController.popBackStack() } }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.emergency_sub), style = MaterialTheme.typography.bodySmall, color = HealthPalette.Muted)
            PrimaryButton(stringResource(R.string.emergency_call_115), { dial(EMERGENCY_NUMBER) }, icon = Icons.Rounded.Call, color = HealthPalette.Coral.strong)
            state.callContact?.let { (name, number) ->
                SoftButton(stringResource(R.string.emergency_call_contact, name), { dial(number) }, HealthPalette.Coral,
                    Modifier.fillMaxWidth(), icon = Icons.Rounded.Call)
            }
            if (state.editing) EmergencyForm(state.info, state.error?.resolve(), onSave = viewModel::save, onCancel = viewModel::cancelEditing)
            else EmergencyCard(state.info, state.medications, onEdit = viewModel::startEditing)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EmergencyCard(info: EmergencyInfo, medications: List<String>, onEdit: () -> Unit) {
    val none = stringResource(R.string.emergency_not_set)
    AppCard(Modifier.fillMaxWidth(), color = HealthPalette.Coral.soft) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.MedicalInformation, HealthPalette.Coral)
                Spacer(Modifier.padding(start = 12.dp))
                Text(stringResource(R.string.emergency_card_title), style = MaterialTheme.typography.titleLarge,
                    color = HealthPalette.Ink, modifier = Modifier.semantics { heading() })
            }
            Field(stringResource(R.string.emergency_blood_type), info.bloodType.ifBlank { none })
            Field(stringResource(R.string.emergency_allergies), info.allergies.ifBlank { none })
            Field(stringResource(R.string.emergency_conditions), info.conditions.ifBlank { none })
            Field(stringResource(R.string.emergency_medications), medications.joinToString(", ").ifBlank { none })
            Field(stringResource(R.string.emergency_contact),
                listOf(info.contactName, info.contactPhone).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { none })
            TextButton(onClick = onEdit) {
                androidx.compose.material3.Icon(Icons.Rounded.Edit, null)
                Spacer(Modifier.padding(start = 6.dp))
                Text(stringResource(R.string.emergency_edit))
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = HealthPalette.Muted)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = HealthPalette.Ink)
    }
}

@Composable
private fun EmergencyForm(info: EmergencyInfo, error: String?, onSave: (EmergencyInfo) -> Unit, onCancel: () -> Unit) {
    var blood by remember(info) { mutableStateOf(info.bloodType) }
    var allergies by remember(info) { mutableStateOf(info.allergies) }
    var conditions by remember(info) { mutableStateOf(info.conditions) }
    var name by remember(info) { mutableStateOf(info.contactName) }
    var phone by remember(info) { mutableStateOf(info.contactPhone) }
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FormField(blood, R.string.emergency_blood_type, R.string.emergency_blood_hint) { blood = it }
            FormField(allergies, R.string.emergency_allergies, R.string.emergency_allergies_hint) { allergies = it }
            FormField(conditions, R.string.emergency_conditions, R.string.emergency_conditions_hint) { conditions = it }
            FormField(name, R.string.emergency_contact_name) { name = it }
            FormField(phone, R.string.emergency_contact_phone, keyboard = KeyboardType.Phone) { phone = it }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            PrimaryButton(stringResource(R.string.emergency_save), { onSave(EmergencyInfo(blood, allergies, conditions, name, phone)) })
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

@Composable
private fun FormField(value: String, label: Int, hint: Int? = null, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, { onChange(it.take(200)) }, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) },
        placeholder = hint?.let { { Text(stringResource(it)) } }, shape = MaterialTheme.shapes.medium,
        singleLine = keyboard == KeyboardType.Phone, keyboardOptions = KeyboardOptions(keyboardType = keyboard)
    )

/** Vietnam's ambulance number. */
const val EMERGENCY_NUMBER = "115"
