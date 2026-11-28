package com.healthapp.domain.usecase

import java.time.LocalDate
import java.time.YearMonth

/** One day of the habit month view: habits done that day out of those that existed then. */
data class DayCell(val date: LocalDate, val done: Int, val possible: Int, val future: Boolean)

object HabitCalendar {
    /** Every day of [month]; a habit counts as possible from the day it was created. */
    fun month(month: YearMonth, habits: List<HabitHistory>, today: LocalDate): List<DayCell> =
        (1..month.lengthOfMonth()).map { d ->
            val date = month.atDay(d)
            val existing = habits.filter { !it.createdOn.isAfter(date) }
            DayCell(date, existing.count { date in it.completedOn }, existing.size, date.isAfter(today))
        }

    /** Empty cells before day 1 in a Monday-first week grid. */
    fun leadingBlanks(month: YearMonth): Int = month.atDay(1).dayOfWeek.value - 1
}
