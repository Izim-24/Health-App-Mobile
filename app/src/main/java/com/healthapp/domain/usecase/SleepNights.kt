package com.healthapp.domain.usecase

import com.healthapp.domain.model.SleepRecord
import java.time.LocalDate

/**
 * One night per date (the date you woke up): when the same night is logged more than once – typed by hand and
 * imported from a watch, or sample data on top of real data – the longest record counts instead of the sum.
 */
object SleepNights {
    fun byDate(records: List<SleepRecord>): Map<LocalDate, Int> =
        records.mapNotNull { r -> runCatching { LocalDate.parse(r.date) }.getOrNull()?.let { it to r.durationMinutes } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, minutes) -> minutes.max() }
}
