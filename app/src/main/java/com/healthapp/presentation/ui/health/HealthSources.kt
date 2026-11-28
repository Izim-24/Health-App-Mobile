package com.healthapp.presentation.ui.health

/** Apps that commonly write to Health Connect, by package name. */
private val KNOWN_APPS = mapOf(
    "com.sec.android.app.shealth" to "Samsung Health",
    "com.google.android.apps.fitness" to "Google Fit",
    "com.fitbit.FitbitMobile" to "Fitbit",
    "com.garmin.android.apps.connectmobile" to "Garmin Connect",
    "com.mi.health" to "Mi Fitness",
    "com.xiaomi.wearable" to "Mi Fitness",
    "com.huawei.health" to "Huawei Health",
    "jp.co.omron.healthcare.omron_connect" to "OMRON connect",
    "com.withings.wiscale2" to "Withings",
    "com.zepp.health" to "Zepp",
    "com.huami.watch.hmwatchmanager" to "Zepp"
)

private const val OWN_PACKAGE = "com.healthapp"

private fun originPackage(source: String?): String? =
    source?.takeIf { it.startsWith("HEALTH_CONNECT:") }?.substringAfter(':')?.takeIf { it.isNotBlank() }

/**
 * The well-known app that wrote an imported reading, from its `source` ("HEALTH_CONNECT:<package>"); null otherwise,
 * and the UI then shows plain "Health Connect". A fixed list instead of PackageManager: Android 11+ hides other apps
 * unless declared, and this stays testable.
 */
fun hcAppName(source: String?): String? = originPackage(source)?.let { KNOWN_APPS[it] }

/** Written by this app's debug sample-data tool (shown as sample data, in the UI language). */
fun isOwnSample(source: String?): Boolean = originPackage(source) == OWN_PACKAGE

/** One page of the reading history: newest first, optionally one [VitalType], and whether older ones remain. */
data class VitalPage(val items: List<com.healthapp.domain.model.VitalMeasurement>, val hasMore: Boolean)

/**
 * Hourly heart-rate imports can fill the newest [limit] slots, hiding an older typed reading (which then can't be
 * seen or deleted); the type filter and "show more" keep every reading reachable.
 */
fun vitalHistory(
    vitals: List<com.healthapp.domain.model.VitalMeasurement>, type: com.healthapp.domain.model.VitalType?, limit: Int
): VitalPage {
    val matching = vitals.filter { type == null || it.type == type }.sortedByDescending { it.recordedAt }
    return VitalPage(matching.take(limit), matching.size > limit)
}

/** How a glucose reading compares with the thresholds for when it was taken; null for other vitals. */
fun glucoseLevel(m: com.healthapp.domain.model.VitalMeasurement): com.healthapp.domain.usecase.GlucoseLevel? =
    if (m.type != com.healthapp.domain.model.VitalType.GLUCOSE) null
    else com.healthapp.domain.usecase.GlucoseCheck.level(com.healthapp.domain.usecase.GlucoseCheck.toMgDl(m.value, m.unit), m.context)
