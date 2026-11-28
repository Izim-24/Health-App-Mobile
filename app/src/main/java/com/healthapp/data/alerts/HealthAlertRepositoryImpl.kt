package com.healthapp.data.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.gson.Gson
import com.healthapp.R
import com.healthapp.core.AppLocale
import com.healthapp.domain.model.VitalType
import com.healthapp.domain.repository.AccountSession
import com.healthapp.domain.repository.HealthAlertRepository
import com.healthapp.domain.repository.ProfileRepository
import com.healthapp.domain.repository.VitalRepository
import com.healthapp.domain.usecase.ActivityState
import com.healthapp.domain.usecase.AlertKind
import com.healthapp.domain.usecase.AlertLevel
import com.healthapp.domain.usecase.BpReading
import com.healthapp.domain.usecase.HealthCalculations
import com.healthapp.domain.usecase.HrSample
import com.healthapp.domain.usecase.StepSample
import com.healthapp.domain.usecase.VitalAlert
import com.healthapp.domain.usecase.VitalAlerts
import com.healthapp.presentation.ui.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns [VitalAlerts] results into notifications. Keeps the last 20 alerts and, for real data, when each
 * kind was last sent (SharedPreferences), so repeated Health Connect syncs of the same hours don't re-notify.
 * The simulator's cooldown lives in memory only and is reset per scenario.
 */
@Singleton
class HealthAlertRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: AccountSession,
    private val profiles: ProfileRepository,
    private val vitals: VitalRepository,
    private val emergency: com.healthapp.domain.repository.EmergencyRepository
) : HealthAlertRepository {

    /** Gson-friendly copy of a [VitalAlert] (kept by R8). */
    class Stored(
        val kind: String = "", val at: String = "", val value: Int = 0, val secondary: Int? = null,
        val state: String? = null, val simulated: Boolean = false
    )

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val mutex = Mutex()
    private val recentFlow = MutableStateFlow(loadRecent())
    private val simulatedSent = mutableSetOf<AlertKind>()

    override val recent: Flow<List<VitalAlert>> = recentFlow.asStateFlow()

    override suspend fun check(
        hr: List<HrSample>, steps: List<StepSample>, bp: List<BpReading>,
        now: LocalDateTime, notify: Boolean, simulated: Boolean, sessions: List<com.healthapp.domain.usecase.ExerciseWindow>
    ): List<VitalAlert> = mutex.withLock {
        val accountId = session.getCurrentAccountId()
        val age = profiles.getProfile(accountId)?.dateOfBirth
            ?.let { runCatching { HealthCalculations.ageOn(LocalDate.parse(it), now.toLocalDate()) }.getOrNull() }
        // Acute BP rules look only at the readings passed in (a typed reading is handled by checkManual);
        // the 7-day trend also uses stored readings (real data only).
        val acuteBp = VitalAlerts.bpAlerts(bp, now).filter { it.kind != AlertKind.BP_SUSTAINED }
        val trendBp = if (simulated) emptyList() else VitalAlerts.bpAlerts(
            (bp + storedBp(accountId, now)).distinctBy { Triple(it.at, it.systolic, it.diastolic) }, now
        ).filter { it.kind == AlertKind.BP_SUSTAINED }
        val candidates = VitalAlerts.heartAlerts(hr, steps, age, now, sessions) + acuteBp + trendBp

        val due: List<VitalAlert>
        if (simulated) {
            // Once per kind per scenario run; stamped with the real clock so the list never shows future times.
            due = VitalAlerts.simulatedDue(candidates, simulatedSent).map { it.copy(simulated = true, at = LocalDateTime.now()) }
            simulatedSent += due.map { it.kind }
        } else {
            val lastSent = loadLastSent(KEY_SENT)
            val lastAt = loadLastSent(KEY_AT)
            due = VitalAlerts.dueAlerts(candidates, lastSent, now, lastAt)
            saveTimes(KEY_SENT, due.associate { it.kind to now })
            saveTimes(KEY_AT, due.associate { it.kind to it.at })
        }
        if (due.isEmpty()) return@withLock due
        record(due)
        // Old readings (e.g. a sync after hours offline) are listed in the app, not pushed as if happening now.
        if (notify) {
            val toPost = due.filter { simulated || VitalAlerts.isFresh(it, now) }
            // Urgent alerts offer to dial 115 and the emergency contact (the dialer opens; the user presses call).
            val contact = if (toPost.none { it.level == AlertLevel.URGENT }) null else runCatching {
                emergency.getEmergency(accountId).let { e ->
                    com.healthapp.domain.usecase.EmergencyPhone.dialNumber(e.contactPhone)?.let { n -> e.contactName.ifBlank { e.contactPhone } to n }
                }
            }.getOrNull()
            toPost.forEach { post(it, contact) }
        }
        due
    }

    override suspend fun checkManual(hr: HrSample?, bp: BpReading?): List<VitalAlert> = mutex.withLock {
        val now = LocalDateTime.now()
        val alerts = listOfNotNull(hr?.let { VitalAlerts.singleHeartReading(it) }) +
            (bp?.let { VitalAlerts.bpAlerts(listOf(it), now).filter { a -> a.kind != AlertKind.BP_SUSTAINED } } ?: emptyList())
        if (alerts.isNotEmpty()) record(alerts)
        alerts
    }

    private fun record(alerts: List<VitalAlert>) {
        val updated = (alerts.sortedByDescending { it.level } + recentFlow.value).take(MAX_RECENT)
        recentFlow.value = updated
        saveRecent(updated)
    }

    override fun resetSimulation() = simulatedSent.clear()

    override suspend fun clearRecent() = mutex.withLock {
        recentFlow.value = emptyList()
        prefs.edit().remove(KEY_RECENT).apply()
    }

    private suspend fun storedBp(accountId: String, now: LocalDateTime): List<BpReading> =
        runCatching { vitals.since(accountId, VitalType.BLOOD_PRESSURE, now.minusDays(7)) }.getOrDefault(emptyList())
            .filter { it.secondaryValue != null }
            .map { BpReading(it.recordedAt, it.value.toInt(), it.secondaryValue!!.toInt()) }

    private fun post(alert: VitalAlert, contact: Pair<String, String>?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val res = AppLocale.localized(context)
        val title = res.getString(titleRes(alert.kind))
        val body = res.getString(bodyRes(alert.kind), alert.value, alert.secondary ?: 0)
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_ROUTE, ROUTE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        // Simulated alerts get their own ids so they never replace a pending real alert.
        val id = (if (alert.simulated) SIMULATED_BASE else NOTIFICATION_BASE) + alert.kind.ordinal
        val pending = PendingIntent.getActivity(context, id, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (alert.simulated) res.getString(R.string.alert_sim_prefix, title) else title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(if (alert.level == AlertLevel.URGENT) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setSubText(res.getString(R.string.alert_not_diagnosis))
            .apply {
                if (alert.level == AlertLevel.URGENT) {
                    addAction(0, res.getString(R.string.emergency_call_115), dial(id * 10 + 1, "115"))
                    contact?.let { (name, number) -> addAction(0, res.getString(R.string.emergency_call_contact, name), dial(id * 10 + 2, number)) }
                }
            }
            // Health readings stay off the lock screen: there it only says that an alert arrived.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_foreground)
                    .setContentTitle(res.getString(R.string.channel_health_alerts))
                    .setContentText(res.getString(R.string.alert_locked_text))
                    .build()
            )
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun dial(requestCode: Int, number: String): PendingIntent = PendingIntent.getActivity(
        context, requestCode,
        Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun loadRecent(): List<VitalAlert> = runCatching {
        // An array type, not a TypeToken: R8 strips the generic signature of anonymous TypeToken subclasses.
        gson.fromJson(prefs.getString(KEY_RECENT, null) ?: return emptyList(), Array<Stored>::class.java).mapNotNull { s ->
            runCatching {
                VitalAlert(AlertKind.valueOf(s.kind), LocalDateTime.parse(s.at), s.value, s.secondary,
                    s.state?.let { ActivityState.valueOf(it) }, s.simulated)
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    private fun saveRecent(list: List<VitalAlert>) {
        val stored = list.map { Stored(it.kind.name, it.at.toString(), it.value, it.secondary, it.state?.name, it.simulated) }
        prefs.edit().putString(KEY_RECENT, gson.toJson(stored)).apply()
    }

    /** [prefix] KEY_SENT = when each kind was last notified; KEY_AT = time of the reading it reported. */
    private fun loadLastSent(prefix: String): Map<AlertKind, LocalDateTime> = AlertKind.entries.mapNotNull { k ->
        prefs.getString(prefix + k.name, null)?.let { runCatching { k to LocalDateTime.parse(it) }.getOrNull() }
    }.toMap()

    private fun saveTimes(prefix: String, map: Map<AlertKind, LocalDateTime>) {
        if (map.isEmpty()) return
        val edit = prefs.edit()
        map.forEach { (k, t) -> edit.putString(prefix + k.name, t.toString()) }
        edit.apply()
    }

    companion object {
        const val CHANNEL_ID = "health_alerts"
        const val ROUTE = "health_alerts"
        private const val PREFS = "health_alerts"
        private const val KEY_RECENT = "recent"
        private const val KEY_SENT = "sent_"
        private const val KEY_AT = "at_"
        private const val SIMULATED_BASE = 7400
        private const val MAX_RECENT = 20
        private const val NOTIFICATION_BASE = 7300

        fun ensureChannel(context: Context) {
            val res = AppLocale.localized(context)
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, res.getString(R.string.channel_health_alerts), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = res.getString(R.string.channel_health_alerts_desc)
                }
            )
        }

        fun titleRes(kind: AlertKind): Int = when (kind) {
            AlertKind.REST_TACHY -> R.string.alert_title_rest_tachy
            AlertKind.REST_TACHY_SEVERE -> R.string.alert_title_rest_tachy_severe
            AlertKind.REST_BRADY -> R.string.alert_title_rest_brady
            AlertKind.OVER_EXERTION -> R.string.alert_title_over_exertion
            AlertKind.ABOVE_MAX_HR -> R.string.alert_title_above_max_hr
            AlertKind.BP_CRISIS -> R.string.alert_title_bp_crisis
            AlertKind.BP_HIGH -> R.string.alert_title_bp_high
            AlertKind.BP_SUSTAINED -> R.string.alert_title_bp_sustained
        }

        /** Every body takes (value, secondary); HR bodies that don't need the second number ignore it. */
        fun bodyRes(kind: AlertKind): Int = when (kind) {
            AlertKind.REST_TACHY -> R.string.alert_body_rest_tachy
            AlertKind.REST_TACHY_SEVERE -> R.string.alert_body_rest_tachy_severe
            AlertKind.REST_BRADY -> R.string.alert_body_rest_brady
            AlertKind.OVER_EXERTION -> R.string.alert_body_over_exertion
            AlertKind.ABOVE_MAX_HR -> R.string.alert_body_above_max_hr
            AlertKind.BP_CRISIS -> R.string.alert_body_bp_crisis
            AlertKind.BP_HIGH -> R.string.alert_body_bp_high
            AlertKind.BP_SUSTAINED -> R.string.alert_body_bp_sustained
        }
    }
}
