package com.healthapp.data.repository

import com.healthapp.data.local.dao.WaterLogDao
import com.healthapp.domain.repository.AccountSession
import com.healthapp.domain.repository.ActivityRepository
import com.healthapp.domain.repository.DailyTotalsRepository
import com.healthapp.domain.repository.SleepRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

class DailyTotalsRepositoryImpl @Inject constructor(
    private val session: AccountSession,
    private val sleep: SleepRepository,
    private val activity: ActivityRepository,
    private val water: WaterLogDao
) : DailyTotalsRepository {
    private fun LocalDate.inRange(from: LocalDate, to: LocalDate) = !isBefore(from) && !isAfter(to)
    private fun parse(d: String) = runCatching { LocalDate.parse(d) }.getOrNull()

    override suspend fun sleepMinutesByDate(from: LocalDate, to: LocalDate): Map<LocalDate, Int> =
        sleep.observeSleepRecords(session.getCurrentAccountId()).first()
            .mapNotNull { r -> parse(r.date)?.takeIf { it.inRange(from, to) }?.let { it to r.durationMinutes } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.max() }

    override suspend fun stepsByDate(from: LocalDate, to: LocalDate): Map<LocalDate, Int> =
        activity.observeActivities(session.getCurrentAccountId()).first()
            .mapNotNull { r -> parse(r.date)?.takeIf { it.inRange(from, to) }?.let { it to r.steps } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.filterValues { it > 0 }

    override suspend fun waterMlByDate(from: LocalDate, to: LocalDate): Map<LocalDate, Int> {
        val account = session.getCurrentAccountId()
        return generateSequence(from) { d -> d.plusDays(1).takeIf { !it.isAfter(to) } }
            .associateWith { d -> water.getWaterLogsByDate(account, d.toString()).sumOf { it.amountMl } }
            .filterValues { it > 0 }
    }
}
