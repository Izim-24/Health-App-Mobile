package com.healthapp.presentation.ui.reports

import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.ui.res.pluralStringResource
import com.healthapp.presentation.ui.text.*
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import com.healthapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.content.Intent
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.healthapp.presentation.ui.components.*
import com.healthapp.presentation.ui.theme.Accent
import com.healthapp.presentation.ui.theme.HealthPalette
import com.healthapp.presentation.viewmodel.ReportPeriod
import com.healthapp.presentation.viewmodel.ReportsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(navController: NavController, viewModel: ReportsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(state.pdfFile) {
        val file = state.pdfFile ?: return@LaunchedEffect
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.pdf_chooser)))
        viewModel.pdfConsumed()
    }
    Scaffold(
        containerColor = HealthPalette.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { BackTopBar(stringResource(R.string.link_reports)) { navController.popBackStack() } }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.reports_sub), style = MaterialTheme.typography.bodyMedium, color = HealthPalette.Muted)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(HealthPalette.SurfaceAlt).padding(4.dp).selectableGroup()) {
                ReportPeriod.entries.forEach { period ->
                    val selected = state.period == period
                    Box(
                        Modifier.weight(1f).clip(CircleShape).background(if (selected) HealthPalette.Indigo.strong else Color.Transparent)
                            .heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = { viewModel.select(period) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(stringResource(period.label), style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else HealthPalette.Muted)
                    }
                }
            }
            Text(state.range, style = MaterialTheme.typography.bodySmall, color = HealthPalette.Muted, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            Spacer(Modifier.height(14.dp))
            when {
                state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = HealthPalette.Indigo.strong)
                state.error != null -> Text(state.error!!.resolve(), color = MaterialTheme.colorScheme.error)
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Health first: it is what a doctor asks about.
                    val res = androidx.compose.ui.platform.LocalContext.current.resources
                    com.healthapp.core.HealthReportText.sections(state.health, res).forEach { s ->
                        val (icon, accent) = when (s.kind) {
                            com.healthapp.core.HealthReportText.Kind.READINGS -> Icons.Rounded.MonitorHeart to HealthPalette.Coral
                            com.healthapp.core.HealthReportText.Kind.BODY -> Icons.Rounded.Bedtime to HealthPalette.Violet
                            com.healthapp.core.HealthReportText.Kind.MOOD -> Icons.Rounded.SelfImprovement to HealthPalette.Pink
                            com.healthapp.core.HealthReportText.Kind.MEDS -> Icons.Rounded.Medication to HealthPalette.Indigo
                        }
                        ReportCard(icon, accent, s.title, s.subtitle) { s.rows.forEach { (l, v) -> ReportItem(l, v) } }
                    }
                    ReportCard(Icons.Rounded.LocalFireDepartment, HealthPalette.Orange, stringResource(R.string.section_nutrition),
                        if (state.nutritionDays == 0) stringResource(R.string.no_meals_period) else pluralStringResource(R.plurals.avg_over_days, state.nutritionDays, state.nutritionDays)) {
                        if (state.nutritionDays > 0) {
                            ReportItem(stringResource(R.string.energy), stringResource(R.string.kcal_per_day_v, state.avgCalories))
                            ReportItem(stringResource(R.string.macro_protein), stringResource(R.string.g_per_day_v, state.avgProtein.toString()))
                            ReportItem(stringResource(R.string.macro_carbs), stringResource(R.string.g_per_day_v, state.avgCarbs.toString()))
                            ReportItem(stringResource(R.string.macro_fat), stringResource(R.string.g_per_day_v, state.avgFat.toString()))
                        }
                    }
                    ReportCard(Icons.AutoMirrored.Rounded.DirectionsWalk, HealthPalette.Coral, stringResource(R.string.area_activity),
                        if (state.activityDays == 0) stringResource(R.string.no_activity_period) else pluralStringResource(R.plurals.avg_over_days, state.activityDays, state.activityDays)) {
                        if (state.activityDays > 0) {
                            ReportItem(stringResource(R.string.stat_steps), stringResource(R.string.steps_per_day_v, grouped(state.avgSteps)))
                            ReportItem(stringResource(R.string.total_time), stringResource(R.string.minutes_v, state.totalExerciseMinutes))
                            ReportItem(stringResource(R.string.energy_recorded), stringResource(R.string.kcal_v, state.totalCaloriesBurned))
                        }
                    }
                    ReportCard(Icons.Rounded.WaterDrop, HealthPalette.Sky, stringResource(R.string.stat_water),
                        if (state.waterDays == 0) stringResource(R.string.no_water_period) else pluralStringResource(R.plurals.avg_over_days, state.waterDays, state.waterDays)) {
                        if (state.waterDays > 0) ReportItem(stringResource(R.string.water_amount), stringResource(R.string.ml_per_day_v, state.avgWaterMl))
                    }
                    ReportCard(Icons.Rounded.CheckCircle, HealthPalette.Violet, stringResource(R.string.section_habits),
                        if (state.activeHabits == 0) stringResource(R.string.no_habits_created) else pluralStringResource(R.plurals.tracking_habits, state.activeHabits, state.activeHabits)) {
                        if (state.activeHabits > 0) ReportItem(stringResource(R.string.completions), "${state.completedHabits}")
                    }
                    OutlinedButton(
                        onClick = viewModel::exportPdf, enabled = state.report != null && !state.exporting,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        if (state.exporting) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.PictureAsPdf, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.report_export_pdf))
                    }
                    Text(stringResource(R.string.pdf_note), style = MaterialTheme.typography.bodySmall, color = HealthPalette.Muted)
                    state.exportError?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ReportCard(icon: ImageVector, accent: Accent, title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon, accent)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = HealthPalette.Ink)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = HealthPalette.Muted)
                }
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
fun ReportItem(label: String, value: String) {
    HorizontalDivider(color = HealthPalette.Line, modifier = Modifier.padding(vertical = 4.dp))
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = HealthPalette.Muted)
        Text(value, style = MaterialTheme.typography.titleSmall, color = HealthPalette.Ink)
    }
}
